package dev.xtpa.state;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Сессии администраторов: включаются командой /password &lt;пароль&gt;
 * (общий пароль из config/xtpa.properties) и живут до выхода игрока
 * или остановки сервера.
 *
 * Постоянные права мод-админа (аналог /op) хранятся в WorldData.modOps.
 */
public final class AdminSessions {

    private static final Set<String> ADMINS = ConcurrentHashMap.newKeySet();

    private AdminSessions() {
    }

    public static boolean isAdmin(String key) {
        return ADMINS.contains(key);
    }

    public static void grant(String key) {
        ADMINS.add(key);
    }

    public static void onLogout(String key) {
        ADMINS.remove(key);
    }

    public static void clearAll() {
        ADMINS.clear();
    }
}
