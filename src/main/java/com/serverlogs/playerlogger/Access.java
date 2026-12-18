package com.serverlogs.playerlogger;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.level.ServerPlayer;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Who may use /plog.
 * MODER: view logs, inventories and ender chests.
 * ADMIN: the same, plus /plog clear, /plog language and managing access (/plog access).
 * Server operators of level 2 count as moderators, level 3-4 and the console as admins, without being listed.
 * The list is stored in config/playlog-access.txt.
 */
public final class Access {
    public enum Role { MODER, ADMIN }

    public record Entry(Role role, String name, UUID uuid) {}

    private static final Predicate<CommandSourceStack> OP_MODER = Commands.hasPermission(Commands.LEVEL_GAMEMASTERS);
    private static final Predicate<CommandSourceStack> OP_ADMIN = Commands.hasPermission(Commands.LEVEL_ADMINS);

    /** key: player name in lower case */
    private static final Map<String, Entry> entries = new LinkedHashMap<>();
    private static Path file;

    private Access() {}

    // ---------- checks used by commands ----------

    public static boolean isModer(CommandSourceStack src) {
        if (OP_MODER.test(src)) return true;
        ServerPlayer p = src.getPlayer();
        return p != null && roleOf(p) != null;
    }

    public static boolean isAdmin(CommandSourceStack src) {
        if (OP_ADMIN.test(src)) return true;
        ServerPlayer p = src.getPlayer();
        return p != null && roleOf(p) == Role.ADMIN;
    }

    private static synchronized Role roleOf(ServerPlayer p) {
        UUID id = p.getUUID();
        for (Entry e : entries.values()) {
            if (id.equals(e.uuid())) return e.role();
        }
        Entry byName = entries.get(p.getScoreboardName().toLowerCase(Locale.ROOT));
        // entry by name without UUID (added while the player was offline)
        return byName != null && byName.uuid() == null ? byName.role() : null;
    }

    // ---------- changing the list ----------

    /** On join: bind the player's UUID to a name-only entry, so a name change neither grants nor removes access. */
    public static synchronized void onJoin(ServerPlayer p) {
        String key = p.getScoreboardName().toLowerCase(Locale.ROOT);
        Entry e = entries.get(key);
        if (e != null && e.uuid() == null) {
            entries.put(key, new Entry(e.role(), p.getScoreboardName(), p.getUUID()));
            save();
        }
    }

    public static synchronized void set(String name, UUID uuid, Role role) {
        String key = name.toLowerCase(Locale.ROOT);
        if (uuid != null) entries.values().removeIf(e -> uuid.equals(e.uuid())); // old name of the same player
        entries.put(key, new Entry(role, name, uuid));
        save();
    }

    public static synchronized boolean remove(String name, UUID uuid) {
        boolean removed = entries.remove(name.toLowerCase(Locale.ROOT)) != null;
        if (uuid != null) removed |= entries.values().removeIf(e -> uuid.equals(e.uuid()));
        if (removed) save();
        return removed;
    }

    public static synchronized List<Entry> list() {
        return new ArrayList<>(entries.values());
    }

    // ---------- file ----------

    public static synchronized void load(Path path) {
        file = path;
        entries.clear();
        if (!Files.exists(path)) {
            save();
            return;
        }
        try {
            for (String line : Files.readAllLines(path, StandardCharsets.UTF_8)) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) continue;
                String[] p = line.split("\\s+");
                if (p.length < 2) continue;
                Role role;
                try {
                    role = Role.valueOf(p[0].toUpperCase(Locale.ROOT));
                } catch (IllegalArgumentException ex) {
                    PlayerLogger.LOGGER.warn("playlog-access: unknown role '{}'", p[0]);
                    continue;
                }
                UUID uuid = null;
                if (p.length > 2) {
                    try {
                        uuid = UUID.fromString(p[2]);
                    } catch (IllegalArgumentException ignored) {
                    }
                }
                entries.put(p[1].toLowerCase(Locale.ROOT), new Entry(role, p[1], uuid));
            }
        } catch (IOException e) {
            PlayerLogger.LOGGER.error("PlayLog: could not read {}", path, e);
        }
    }

    private static void save() {
        if (file == null) return;
        StringBuilder sb = new StringBuilder();
        sb.append("# Access to /plog commands. Format: role name [uuid]\n");
        sb.append("# moder - view logs and inventories; admin - also /plog clear and managing access\n");
        sb.append("# Easier to change in game: /plog access add <name> moder|admin, /plog access remove <name>\n");
        for (Entry e : entries.values()) {
            sb.append(e.role().name().toLowerCase(Locale.ROOT)).append(' ').append(e.name());
            if (e.uuid() != null) sb.append(' ').append(e.uuid());
            sb.append('\n');
        }
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, sb.toString(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            PlayerLogger.LOGGER.error("PlayLog: could not save {}", file, e);
        }
    }
}
