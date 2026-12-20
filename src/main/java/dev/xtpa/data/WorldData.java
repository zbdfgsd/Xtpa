package dev.xtpa.data;

import dev.xtpa.util.Keys;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * Данные мира (файл data/xtpa.dat): точки домов и права мод-админа
 * (аналог /op, выдаются командой /xtpaop).
 * Ключи — нижний регистр ника (см. Keys).
 */
public final class WorldData extends SavedData {

    public static final String FILE_ID = "xtpa";

    private static final Factory<WorldData> FACTORY = new Factory<>(WorldData::new, WorldData::load);

    private final Map<String, Home> homes = new HashMap<>();
    private final Set<String> modOps = new java.util.HashSet<>();
    /** Игроки, у которых нужно снять op при следующем входе (/xtpadeop в офлайне). */
    private final Set<String> pendingOpRevokes = new java.util.HashSet<>();

    /** Точка дома. */
    public record Home(String dimension, double x, double y, double z, float yaw, float pitch) {
    }

    public static WorldData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, FILE_ID);
    }

    public static WorldData load(CompoundTag tag, HolderLookup.Provider registries) {
        WorldData data = new WorldData();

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

        for (Tag entry : tag.getList("modOps", Tag.TAG_STRING)) {
            data.modOps.add(entry.getAsString());
        }
        for (Tag entry : tag.getList("pendingOpRevokes", Tag.TAG_STRING)) {
            data.pendingOpRevokes.add(entry.getAsString());
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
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

        ListTag modOpsTag = new ListTag();
        modOps.forEach(key -> modOpsTag.add(StringTag.valueOf(key)));
        tag.put("modOps", modOpsTag);

        ListTag revokesTag = new ListTag();
        pendingOpRevokes.forEach(key -> revokesTag.add(StringTag.valueOf(key)));
        tag.put("pendingOpRevokes", revokesTag);
        return tag;
    }

    // --- Дома ---

    public Home getHome(String playerName) {
        return homes.get(Keys.of(playerName));
    }

    public void setHome(String playerName, Home home) {
        homes.put(Keys.of(playerName), home);
        setDirty();
    }

    // --- Мод-админы (аналог /op) ---

    public boolean isModOp(String playerName) {
        return modOps.contains(Keys.of(playerName));
    }

    /** Выдать постоянные права мод-админа. false — уже есть. */
    public boolean addModOp(String playerName) {
        boolean added = modOps.add(Keys.of(playerName));
        if (added) {
            setDirty();
        }
        return added;
    }

    /** Снять права мод-админа. false — прав не было. */
    public boolean removeModOp(String playerName) {
        boolean removed = modOps.remove(Keys.of(playerName));
        if (removed) {
            setDirty();
        }
        return removed;
    }

    /** Все ключи мод-админов (для подсказок). */
    public Set<String> modOps() {
        return Set.copyOf(modOps);
    }

    // --- Отложенный снятие op ---

    /** Запомнить: снять op игроку при следующем входе. */
    public void addPendingOpRevoke(String playerName) {
        if (pendingOpRevokes.add(Keys.of(playerName))) {
            setDirty();
        }
    }

    /** Забрать отметку о снятии op (true — была). */
    public boolean takePendingOpRevoke(String playerName) {
        boolean removed = pendingOpRevokes.remove(Keys.of(playerName));
        if (removed) {
            setDirty();
        }
        return removed;
    }
}
