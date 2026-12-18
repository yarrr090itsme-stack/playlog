package com.serverlogs.playerlogger;

import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/** Settings from config/playlog.properties (created on first start). */
public final class Config {
    public int retentionHours = 48;
    public boolean fullClear = true;
    public int positionIntervalSeconds = 10;
    public boolean logMobKills = true;
    public boolean logHostileMobKills = false;
    public String language = "en_us";

    private Path file;

    public static Config load(Path file) {
        Config c = new Config();
        c.file = file;
        Properties p = new Properties();
        try {
            if (Files.exists(file)) {
                try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                    p.load(r);
                }
            }
            c.retentionHours = Math.max(1, intOf(p, "clear_every_hours", intOf(p, "retention_hours", c.retentionHours)));
            c.fullClear = !"rolling".equalsIgnoreCase(p.getProperty("clear_mode", "full").trim());
            c.positionIntervalSeconds = Math.max(1, intOf(p, "position_interval_seconds", c.positionIntervalSeconds));
            c.logMobKills = Boolean.parseBoolean(p.getProperty("log_mob_kills", String.valueOf(c.logMobKills)));
            c.logHostileMobKills = Boolean.parseBoolean(p.getProperty("log_hostile_mob_kills", String.valueOf(c.logHostileMobKills)));
            c.language = p.getProperty("language", c.language).trim().toLowerCase();
        } catch (Exception e) {
            PlayerLogger.LOGGER.warn("PlayLog: could not read {}, using defaults", file, e);
        }
        c.save();
        return c;
    }

    public void save() {
        try {
            Files.createDirectories(file.getParent());
            try (Writer w = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                w.write("# PlayLog settings\n");
                w.write("# Language of the mod: en_us = English, ru_ru = Russian.\n");
                w.write("# Can also be changed in game: /plog language ru_ru\n");
                w.write("language=" + language + "\n");
                w.write("# How often (in hours) logs are cleared (48 = 2 days)\n");
                w.write("clear_every_hours=" + retentionHours + "\n");
                w.write("# full    = every clear_every_hours ALL logs are deleted at once\n");
                w.write("# rolling = only entries older than clear_every_hours are deleted\n");
                w.write("clear_mode=" + (fullClear ? "full" : "rolling") + "\n");
                w.write("# How often (in seconds) to record every player's position\n");
                w.write("position_interval_seconds=" + positionIntervalSeconds + "\n");
                w.write("# Log players killing mobs (animals, villagers, pets)\n");
                w.write("log_mob_kills=" + logMobKills + "\n");
                w.write("# Also log killing hostile mobs (zombies, skeletons...) - lots of spam\n");
                w.write("log_hostile_mob_kills=" + logHostileMobKills + "\n");
            }
        } catch (Exception e) {
            PlayerLogger.LOGGER.warn("PlayLog: could not write {}", file, e);
        }
    }

    private static int intOf(Properties p, String key, int def) {
        try {
            return Integer.parseInt(p.getProperty(key, String.valueOf(def)).trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }
}
