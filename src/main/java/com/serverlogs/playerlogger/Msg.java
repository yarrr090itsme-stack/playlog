package com.serverlogs.playerlogger;

/** Mod texts: English by default, Russian when language=ru_ru. */
public final class Msg {
    private static volatile boolean ru = false;

    private Msg() {}

    public static void setLanguage(String language) {
        ru = language != null && language.toLowerCase().startsWith("ru");
    }

    public static boolean ru() {
        return ru;
    }

    /** Msg.t("English text", "Русский текст") */
    public static String t(String en, String russian) {
        return ru ? russian : en;
    }
}
