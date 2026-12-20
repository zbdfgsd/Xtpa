package dev.xtpa.state;

import dev.xtpa.util.Keys;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Очереди запросов (живут только во время работы сервера):
 * - входящие TPA-запросы (ключ — получатель);
 * - запросы телепорта на координаты (ключ — отправитель).
 */
public final class Requests {

    /** Сколько живёт TPA-запрос. */
    public static final long TPA_TTL_MS = 60_000L;

    private static final Map<String, TpaRequest> TPA = new ConcurrentHashMap<>();
    private static final Map<String, CoordRequest> COORDS = new ConcurrentHashMap<>();

    /** Входящий запрос «позвать меня к тебе». */
    public record TpaRequest(String senderDisplay, String senderKey, long expiresAt) {
        public boolean expired() {
            return System.currentTimeMillis() > expiresAt;
        }
    }

    /** Запрос телепорта на координаты (ждёт одобрения админа). */
    public record CoordRequest(String requesterDisplay, String requesterKey, String dimension,
                               double x, double y, double z, String time) {
    }

    private Requests() {
    }

    // --- TPA ---

    public static TpaRequest getTpa(String targetKey) {
        return TPA.get(targetKey);
    }

    public static void putTpa(String targetKey, TpaRequest request) {
        TPA.put(targetKey, request);
    }

    public static void removeTpa(String targetKey) {
        TPA.remove(targetKey);
    }

    // --- Координаты ---

    public static CoordRequest getCoord(String requesterKey) {
        return COORDS.get(requesterKey);
    }

    public static void putCoord(String requesterKey, CoordRequest request) {
        COORDS.put(requesterKey, request);
    }

    public static void removeCoord(String requesterKey) {
        COORDS.remove(requesterKey);
    }

    /** Все ожидающие запросы координат (для меню админа). */
    public static List<CoordRequest> allCoords() {
        List<CoordRequest> list = new ArrayList<>(COORDS.values());
        list.sort(Comparator.comparing(CoordRequest::requesterDisplay, String.CASE_INSENSITIVE_ORDER));
        return list;
    }

    // --- Очистка ---

    public static void onLogout(String key) {
        TPA.remove(key); // были получателем
        TPA.entrySet().removeIf(e -> e.getValue().senderKey().equals(key)); // были отправителем
        COORDS.remove(key); // свой запрос координат
    }

    public static void clearAll() {
        TPA.clear();
        COORDS.clear();
    }

    public static String key(String name) {
        return Keys.of(name);
    }
}
