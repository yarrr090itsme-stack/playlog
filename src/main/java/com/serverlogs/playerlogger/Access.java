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
 * Кто может пользоваться /plog.
 * MODER — смотреть логи, инвентари, эндер-сундуки.
 * ADMIN — всё то же + /plog clear и выдача/снятие прав (/plog access).
 * Операторы сервера (op) уровня 2 — модеры, уровня 3-4 и консоль — админы, без записи в список.
 * Список хранится в config/playlog-access.txt.
 */
public final class Access {
    public enum Role { MODER, ADMIN }

    public record Entry(Role role, String name, UUID uuid) {}

    private static final Predicate<CommandSourceStack> OP_MODER = Commands.hasPermission(Commands.LEVEL_GAMEMASTERS);
    private static final Predicate<CommandSourceStack> OP_ADMIN = Commands.hasPermission(Commands.LEVEL_ADMINS);

    /** ключ — ник в нижнем регистре */
    private static final Map<String, Entry> entries = new LinkedHashMap<>();
    private static Path file;

    private Access() {}

    // ---------- проверки для команд ----------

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
        // запись по нику без UUID (добавляли, когда игрок был офлайн)
        return byName != null && byName.uuid() == null ? byName.role() : null;
    }

    // ---------- изменение списка ----------

    /** При входе игрока: привязываем к записи по нику его UUID, чтобы смена ника не давала/не отнимала права. */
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
        if (uuid != null) entries.values().removeIf(e -> uuid.equals(e.uuid())); // старый ник того же игрока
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

    // ---------- файл ----------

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
                    PlayerLogger.LOGGER.warn("playlog-access: неизвестная роль '{}'", p[0]);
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
            PlayerLogger.LOGGER.error("Не удалось прочитать {}", path, e);
        }
    }

    private static void save() {
        if (file == null) return;
        StringBuilder sb = new StringBuilder();
        sb.append("# Доступ к командам /plog. Формат: роль ник [uuid]\n");
        sb.append("# moder - смотреть логи и инвентари; admin - ещё /plog clear и выдача прав\n");
        sb.append("# Удобнее менять командами: /plog access add <ник> moder|admin, /plog access remove <ник>\n");
        for (Entry e : entries.values()) {
            sb.append(e.role().name().toLowerCase(Locale.ROOT)).append(' ').append(e.name());
            if (e.uuid() != null) sb.append(' ').append(e.uuid());
            sb.append('\n');
        }
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, sb.toString(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            PlayerLogger.LOGGER.error("Не удалось сохранить {}", file, e);
        }
    }
}
