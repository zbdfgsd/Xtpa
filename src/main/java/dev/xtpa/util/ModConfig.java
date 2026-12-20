package dev.xtpa.util;

import net.neoforged.fml.loading.FMLPaths;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Конфиг мода — файл config/xtpa.properties в папке сервера.
 * Пароль админки один для всех игроков; меняется правкой файла
 * (применяется сразу, перезапуск не нужен).
 */
public final class ModConfig {

    /** Пароль по умолчанию (записывается в файл при первом запуске). */
    public static final String DEFAULT_PASSWORD = "1";

    private ModConfig() {
    }

    /** Файл конфигурации мода. */
    public static Path file() {
        return FMLPaths.CONFIGDIR.get().resolve("xtpa.properties");
    }

    /** Текущий пароль админки; создаёт файл со значением по умолчанию, если его нет. */
    public static String adminPassword() {
        Path path = file();
        try {
            if (!Files.exists(path)) {
                Files.createDirectories(path.getParent());
                Files.writeString(path,
                        "# Xtpa — настройки мода\n"
                                + "# password: общий пароль админки для всех игроков.\n"
                                + "# Вводится командой /password <значение>.\n"
                                + "# Меняйте строку ниже — применяется сразу, перезапуск не нужен.\n"
                                + "password=" + DEFAULT_PASSWORD + "\n",
                        StandardCharsets.UTF_8);
            }
            for (String line : Files.readAllLines(path, StandardCharsets.UTF_8)) {
                String trimmed = line.trim();
                if (trimmed.startsWith("password=")) {
                    String value = trimmed.substring("password=".length()).trim();
                    if (!value.isEmpty()) {
                        return value;
                    }
                }
            }
        } catch (IOException ignored) {
            // Файл недоступен — работаем с паролем по умолчанию.
        }
        return DEFAULT_PASSWORD;
    }
}
