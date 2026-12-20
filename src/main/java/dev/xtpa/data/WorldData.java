package dev.xtpa.data;

import dev.xtpa.util.Keys;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.Map;

/**
 * Данные мира (файл data/xtpa.dat): пароли игроков и точки домов.
 * Ключи — нижний регистр ника (см. Keys).
 */
public final class WorldData extends SavedData {

    public static final String FILE_ID = "xtpa";
    /** Пароль по умолчанию у всех игроков. */
    public static final String DEFAULT_PASSWORD = "z123";

    private static final Factory<WorldData> FACTORY = new Factory<>(WorldData::new, WorldData::load);

    private final Map<String, String> passwords = new HashMap<>();
    private final Map<String, Home> homes = new HashMap<>();

    /** Точка дома. */
    public record Home(String dimension, double x, double y, double z, float yaw, float pitch) {
    }

    public static WorldData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, FILE_ID);
    }

    public static WorldData load(CompoundTag tag, HolderLookup.Provider registries) {
        WorldData data = new WorldData();

        CompoundTag passwordsTag = tag.getCompound("passwords");
        for (String key : passwordsTag.getAllKeys()) {
            data.passwords.put(key, passwordsTag.getString(key));
        }

        CompoundTag homesTag = tag.getCompound("homes");
        for (String key : homesTag.getAllKeys()) {
            CompoundTag homeTag = homesTag.getCompound(key);
            data.homes.put(key, new Home(
                    homeTag.getString("dim"),
                    homeTag.getDouble("x"),
                    homeTag.getDouble("y"),
                    homeTag.getDouble("z"),
                    homeTag.getFloat("yaw"),
                    homeTag.getFloat("pitch")));
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        CompoundTag passwordsTag = new CompoundTag();
        passwords.forEach(passwordsTag::putString);
        tag.put("passwords", passwordsTag);

        CompoundTag homesTag = new CompoundTag();
        homes.forEach((key, home) -> {
            CompoundTag homeTag = new CompoundTag();
            homeTag.putString("dim", home.dimension());
            homeTag.putDouble("x", home.x());
            homeTag.putDouble("y", home.y());
            homeTag.putDouble("z", home.z());
            homeTag.putFloat("yaw", home.yaw());
            homeTag.putFloat("pitch", home.pitch());
            homesTag.put(key, homeTag);
        });
        tag.put("homes", homesTag);
        return tag;
    }

    // --- Пароли ---

    public String getPassword(String playerName) {
        return passwords.getOrDefault(Keys.of(playerName), DEFAULT_PASSWORD);
    }

    public boolean hasCustomPassword(String playerName) {
        return passwords.containsKey(Keys.of(playerName));
    }

    public void setPassword(String playerName, String password) {
        passwords.put(Keys.of(playerName), password);
        setDirty();
    }

    // --- Дома ---

    public Home getHome(String playerName) {
        return homes.get(Keys.of(playerName));
    }

    public void setHome(String playerName, Home home) {
        homes.put(Keys.of(playerName), home);
        setDirty();
    }
}
