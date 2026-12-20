package dev.xtpa.util;

import java.util.Locale;

/**
 * Нормализация ников: все ключи храним в нижнем регистре.
 */
public final class Keys {

    private Keys() {
    }

    public static String of(String playerName) {
        return playerName.toLowerCase(Locale.ROOT);
    }
}
