package dev.xtpa.state;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Сессии администраторов: включаются командой /password &lt;пароль&gt;
 * (общий пароль из config/xtpa.properties) и живут до выхода игрока
 * или остановки сервера.
 *
 * Постоянные права мод-админа (аналог /op) хранятся в WorldData.modOps.
 *
 * AUTO_OPS — игроки, которым мод сам выдал ванильные op-права
 * (уровень 4): при выходе op забирается, если игрок не мод-админ.
 */
public final class AdminSessions {

    private static final Set<String> ADMINS = ConcurrentHashMap.newKeySet();
    private static final Set<UUID> AUTO_OPS = ConcurrentHashMap.newKeySet();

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

    /** Отметить, что op выдан этим модом (заберём при выходе). */
    public static void markAutoOp(UUID uuid) {
        AUTO_OPS.add(uuid);
    }

    /** Забрать пометку. true — op был выдан этим модом. */
    public static boolean takeAutoOp(UUID uuid) {
        return AUTO_OPS.remove(uuid);
    }

    public static void clearAll() {
        ADMINS.clear();
        AUTO_OPS.clear();
    }
}
