package dev.xtpa.state;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Сессии администраторов (после ввода пароля) и отложенные
 * подтверждения команды /admin set.
 */
public final class AdminSessions {

    /** Сколько живёт подтверждение /admin set. */
    public static final long PENDING_TTL_MS = 60_000L;

    private static final Set<String> ADMINS = ConcurrentHashMap.newKeySet();
    private static final Map<String, PendingAdminSet> PENDING = new ConcurrentHashMap<>();

    /** Отложенное действие: смена пароля игрока, ждёт подтверждения /password. */
    public record PendingAdminSet(String targetKey, String targetDisplay, String newPassword, long expiresAt) {
        public boolean expired() {
            return System.currentTimeMillis() > expiresAt;
        }
    }

    private AdminSessions() {
    }

    public static boolean isAdmin(String key) {
        return ADMINS.contains(key);
    }

    public static void grant(String key) {
        ADMINS.add(key);
    }

    public static void putPending(String executorKey, PendingAdminSet pending) {
        PENDING.put(executorKey, pending);
    }

    /** Забрать подтверждение (null, если нет или истекло). */
    public static PendingAdminSet takePending(String executorKey) {
        PendingAdminSet pending = PENDING.remove(executorKey);
        if (pending == null || pending.expired()) {
            return null;
        }
        return pending;
    }

    public static void onLogout(String key) {
        ADMINS.remove(key);
        PENDING.remove(key);
    }

    public static void clearAll() {
        ADMINS.clear();
        PENDING.clear();
    }
}
