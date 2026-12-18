package com.serverlogs.playerlogger;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.io.Reader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Readable names of items, blocks and mobs ("Chest", "Diamond", "Zombie") instead of minecraft:chest.
 *
 * A server has no translations other than English, so for other languages:
 *  - the vanilla translation is downloaded once from Mojang's official servers
 *    (the same way the client gets it) and cached in config/playlog-lang/;
 *  - translations of other mods are read from their jars (assets/<mod>/lang/<lang>.json);
 *  - without a translation the English name is used, and without that the id (mod:item).
 */
public final class Names {
    private static final Map<String, String> lang = new ConcurrentHashMap<>();
    private static final Pattern ARG = Pattern.compile("%(?:(\\d+)\\$)?([sd%])");

    private Names() {}

    // ---------- loading translations ----------

    public static void load(String language, Path cacheDir) {
        lang.clear(); // when the language is changed in game
        if (language.equalsIgnoreCase("en_us")) return; // English is built into the server
        String code = language.toLowerCase();
        loadFromMods(code); // mods: right away
        Thread t = new Thread(() -> loadVanilla(code, cacheDir), "PlayLog-Lang");
        t.setDaemon(true);
        t.start();
    }

    private static void loadFromMods(String code) {
        int count = 0;
        for (ModContainer mod : FabricLoader.getInstance().getAllMods()) {
            for (Path root : mod.getRootPaths()) {
                Path assets = root.resolve("assets");
                if (!Files.isDirectory(assets)) continue;
                try (Stream<Path> namespaces = Files.list(assets)) {
                    for (Path ns : (Iterable<Path>) namespaces::iterator) {
                        Path file = ns.resolve("lang").resolve(code + ".json");
                        if (Files.isRegularFile(file)) {
                            try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                                count += putAll(JsonParser.parseReader(r).getAsJsonObject(), false);
                            }
                        }
                    }
                } catch (Exception e) {
                    PlayerLogger.LOGGER.debug("PlayLog: could not read translations of mod {}", mod.getMetadata().getId(), e);
                }
            }
        }
        if (count > 0) PlayerLogger.LOGGER.info("PlayLog: loaded {} {} translation lines from mods", count, code);
    }

    private static void loadVanilla(String code, Path cacheDir) {
        String mcVersion = FabricLoader.getInstance().getModContainer("minecraft")
                .map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse("unknown");
        Path cache = cacheDir.resolve(mcVersion + "-" + code + ".json");
        try {
            if (!Files.isRegularFile(cache)) {
                PlayerLogger.LOGGER.info("PlayLog: downloading the {} translation for Minecraft {} from Mojang's servers...", code, mcVersion);
                HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15))
                        .followRedirects(HttpClient.Redirect.NORMAL).build();
                JsonObject manifest = getJson(http, "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json");
                String versionUrl = null;
                for (JsonElement v : manifest.getAsJsonArray("versions")) {
                    if (v.getAsJsonObject().get("id").getAsString().equals(mcVersion)) {
                        versionUrl = v.getAsJsonObject().get("url").getAsString();
                    }
                }
                if (versionUrl == null) throw new IllegalStateException("version " + mcVersion + " not found");
                String indexUrl = getJson(http, versionUrl).getAsJsonObject("assetIndex").get("url").getAsString();
                JsonObject obj = getJson(http, indexUrl).getAsJsonObject("objects")
                        .getAsJsonObject("minecraft/lang/" + code + ".json");
                if (obj == null) throw new IllegalStateException("language " + code + " not found");
                String hash = obj.get("hash").getAsString();
                String body = getString(http, "https://resources.download.minecraft.net/" + hash.substring(0, 2) + "/" + hash);
                JsonParser.parseString(body).getAsJsonObject(); // check that it is valid JSON
                Files.createDirectories(cacheDir);
                Files.writeString(cache, body, StandardCharsets.UTF_8);
            }
            try (Reader r = Files.newBufferedReader(cache, StandardCharsets.UTF_8)) {
                // vanilla lines do not overwrite mod lines with the same key
                int n = putAll(JsonParser.parseReader(r).getAsJsonObject(), true);
                PlayerLogger.LOGGER.info("PlayLog: {} translation loaded ({} lines)", code, n);
            }
        } catch (Exception e) {
            PlayerLogger.LOGGER.warn("PlayLog: could not get the {} translation ({}). Names will be in English.",
                    code, e.toString());
        }
    }

    private static int putAll(JsonObject json, boolean keepExisting) {
        int n = 0;
        for (Map.Entry<String, JsonElement> e : json.entrySet()) {
            if (!e.getValue().isJsonPrimitive()) continue;
            if (keepExisting) lang.putIfAbsent(e.getKey(), e.getValue().getAsString());
            else lang.put(e.getKey(), e.getValue().getAsString());
            n++;
        }
        return n;
    }

    private static JsonObject getJson(HttpClient http, String url) throws Exception {
        return JsonParser.parseString(getString(http, url)).getAsJsonObject();
    }

    private static String getString(HttpClient http, String url) throws Exception {
        HttpResponse<String> resp = http.send(HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(30)).header("User-Agent", "PlayLog-mod").GET().build(),
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (resp.statusCode() != 200) throw new IllegalStateException("HTTP " + resp.statusCode() + " " + url);
        return resp.body();
    }

    // ---------- names ----------

    /** Text of a component in the chosen language (with arguments filled in, e.g. in death messages). */
    public static String text(Component c) {
        StringBuilder sb = new StringBuilder();
        if (c.getContents() instanceof TranslatableContents tc) {
            String format = lang.get(tc.getKey());
            if (format == null) format = Language.getInstance().getOrDefault(tc.getKey(),
                    tc.getFallback() != null ? tc.getFallback() : tc.getKey());
            sb.append(format(format, tc.getArgs()));
        } else {
            // only the component itself, without children (added below)
            sb.append(c.plainCopy().getString());
        }
        for (Component sib : c.getSiblings()) sb.append(text(sib));
        return sb.toString();
    }

    private static String format(String format, Object[] args) {
        Matcher m = ARG.matcher(format);
        StringBuilder sb = new StringBuilder();
        int next = 0;
        while (m.find()) {
            String rep;
            if ("%".equals(m.group(2))) {
                rep = "%";
            } else {
                int idx = m.group(1) != null ? Integer.parseInt(m.group(1)) - 1 : next++;
                Object a = idx >= 0 && idx < args.length ? args[idx] : "";
                rep = a instanceof Component ac ? text(ac) : String.valueOf(a);
            }
            m.appendReplacement(sb, Matcher.quoteReplacement(rep));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    public static String item(ItemStack stack) {
        String base = text(stack.getItemName());
        Component custom = stack.get(DataComponents.CUSTOM_NAME);
        return custom != null ? base + " \"" + custom.getString() + "\"" : base;
    }

    public static String block(BlockState state) {
        return text(state.getBlock().getName());
    }

    public static String entity(Entity e) {
        if (e instanceof Player p) return p.getScoreboardName();
        String type = text(e.getType().getDescription());
        return e.hasCustomName() ? type + " \"" + e.getName().getString() + "\"" : type;
    }

    public static String entityType(Entity e) {
        return text(e.getType().getDescription());
    }

    public static String dimension(ResourceKey<Level> dim) {
        Identifier id = dim.identifier();
        if (id.getNamespace().equals("minecraft")) {
            switch (id.getPath()) {
                case "overworld": return Msg.t("Overworld", "Обычный мир");
                case "the_nether": return Msg.t("Nether", "Незер");
                case "the_end": return Msg.t("End", "Энд");
                default: break;
            }
        }
        return id.getPath();
    }
}
