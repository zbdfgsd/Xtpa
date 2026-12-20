package dev.xtpa.service;

import dev.xtpa.data.WorldData;
import com.mojang.authlib.GameProfile;
import dev.xtpa.state.AdminSessions;
import dev.xtpa.state.Requests;
import dev.xtpa.state.Requests.CoordRequest;
import dev.xtpa.state.Requests.TpaRequest;
import dev.xtpa.util.Keys;
import dev.xtpa.util.ModConfig;
import dev.xtpa.util.Msg;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.server.players.ServerOpListEntry;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Вся игровая логика: дома, TPA, запросы на координаты, пароли.
 */
public final class Teleports {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    private Teleports() {
    }

    // ---------- Вспомогательные ----------

    public static MinecraftServer server(ServerPlayer player) {
        return player.serverLevel().getServer();
    }

    /** Поиск игрока онлайн относительно известного сервера. */
    public static ServerPlayer findOnline(MinecraftServer server, String name) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (p.getName().getString().equalsIgnoreCase(name)) {
                return p;
            }
        }
        return null;
    }

    private static boolean teleport(ServerPlayer player, String dimensionId,
                                    double x, double y, double z, float yaw, float pitch) {
        MinecraftServer server = server(player);
        ServerLevel level = server.getLevel(ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(dimensionId)));
        if (level == null) {
            Msg.send(player, "§cИзмерение недоступно: " + dimensionId);
            return false;
        }
        player.teleportTo(level, x, y, z, yaw, pitch);
        return true;
    }

    private static String dimOf(ServerPlayer player) {
        return player.serverLevel().dimension().location().toString();
    }

    /** Админ: активная сессия /password или постоянные права мод-админа (/xtpaop). */
    public static boolean isAdmin(ServerPlayer player) {
        return isAdmin(server(player), player.getName().getString());
    }

    public static boolean isAdmin(MinecraftServer server, String name) {
        return AdminSessions.isAdmin(Keys.of(name)) || WorldData.get(server).isModOp(name);
    }

    /** Уведомить всех админов (сессия или мод-админ) о запросе координат. */
    private static int notifyAdmins(ServerPlayer requester) {
        String name = requester.getName().getString();
        CoordRequest req = Requests.getCoord(Keys.of(name));
        if (req == null) {
            return 0;
        }
        String text = "§e📡 Запрос ТП от §f" + name + "§e: §f" + Msg.coords(req.x(), req.y(), req.z())
                + " §7(" + Msg.dimLabel(req.dimension()) + ")";
        int notified = 0;
        for (ServerPlayer admin : server(requester).getPlayerList().getPlayers()) {
            if (!isAdmin(server(requester), admin.getName().getString())) {
                continue;
            }
            Msg.sendWithButtons(admin, text,
                    Msg.button("✅ Одобрить", "/approve " + name, ChatFormatting.GREEN),
                    Msg.button("❌ Отклонить", "/reject " + name, ChatFormatting.RED));
            notified++;
        }
        return notified;
    }

    // ---------- Дома ----------

    public static void setHome(ServerPlayer player) {
        WorldData data = WorldData.get(server(player));
        String dim = dimOf(player);
        data.setHome(player.getName().getString(),
                new WorldData.Home(dim, player.getX(), player.getY(), player.getZ(),
                        player.getYRot(), player.getXRot()));
        Msg.send(player, "§a⌂ Дом сохранён: §f" + Msg.coords(player.getX(), player.getY(), player.getZ())
                + " §7(" + Msg.dimLabel(dim) + ")");
    }

    public static boolean home(ServerPlayer player) {
        WorldData data = WorldData.get(server(player));
        WorldData.Home home = data.getHome(player.getName().getString());
        if (home == null) {
            Msg.send(player, "§cДом ещё не установлен. Напишите: /sethome");
            return false;
        }
        if (teleport(player, home.dimension(), home.x(), home.y(), home.z(), home.yaw(), home.pitch())) {
            Msg.send(player, "§a⌂ Телепорт домой: §f" + Msg.coords(home.x(), home.y(), home.z())
                    + " §7(" + Msg.dimLabel(home.dimension()) + ")");
            return true;
        }
        return false;
    }

    // ---------- TPA ----------

    /** Отправить запрос «позвать меня к тебе». */
    public static boolean sendTpa(ServerPlayer sender, String targetName) {
        MinecraftServer server = server(sender);
        ServerPlayer target = findOnline(server, targetName);
        if (target == null) {
            Msg.send(sender, "§cИгрок не в сети: " + targetName);
            return false;
        }
        if (target == sender) {
            Msg.send(sender, "§cНельзя отправить запрос самому себе");
            return false;
        }

        String targetKey = Keys.of(target.getName().getString());
        String senderKey = Keys.of(sender.getName().getString());
        TpaRequest existing = Requests.getTpa(targetKey);
        if (existing != null && !existing.expired() && !existing.senderKey().equals(senderKey)) {
            Msg.send(sender, "§cУ игрока «" + target.getName().getString()
                    + "» уже есть входящий запрос — подождите немного");
            return false;
        }

        Requests.putTpa(targetKey, new TpaRequest(sender.getName().getString(), senderKey,
                System.currentTimeMillis() + Requests.TPA_TTL_MS));

        Msg.send(sender, "§e📨 Запрос отправлен: §f" + target.getName().getString() + " §e(ждите 60 сек)");
        Msg.sendWithButtons(target,
                "§e📨 §f" + sender.getName().getString() + " §echочет телепортироваться к вам:",
                Msg.button("✅ Принять", "/tpaccept", ChatFormatting.GREEN),
                Msg.button("❌ Отклонить", "/tpdeny", ChatFormatting.RED));
        return true;
    }

    /** Принять входящий TPA: отправитель телепортируется ко мне. */
    public static boolean acceptTpa(ServerPlayer target) {
        String targetKey = Keys.of(target.getName().getString());
        TpaRequest request = Requests.getTpa(targetKey);
        if (request == null) {
            Msg.send(target, "§cВходящих TPA-запросов нет");
            return false;
        }
        Requests.removeTpa(targetKey);
        if (request.expired()) {
            Msg.send(target, "§cЗапрос устарел (60 сек)");
            return false;
        }
        ServerPlayer sender = findOnline(server(target), request.senderDisplay());
        if (sender == null) {
            Msg.send(target, "§cИгрок вышел — запрос отменён");
            return false;
        }
        sender.teleportTo(target.serverLevel(), target.getX(), target.getY(), target.getZ(),
                sender.getYRot(), sender.getXRot());
        Msg.send(target, "§a✅ Запрос принят: §f" + request.senderDisplay() + " §ateleпортировался к вам");
        Msg.send(sender, "§a✅ Вас телепортировали к §f" + target.getName().getString());
        return true;
    }

    /** Отклонить входящий TPA. */
    public static boolean denyTpa(ServerPlayer target) {
        String targetKey = Keys.of(target.getName().getString());
        TpaRequest request = Requests.getTpa(targetKey);
        if (request == null) {
            Msg.send(target, "§cВходящих TPA-запросов нет");
            return false;
        }
        Requests.removeTpa(targetKey);
        Msg.send(target, "§eЗапрос от §f" + request.senderDisplay() + " §eотклонён");
        ServerPlayer sender = findOnline(server(target), request.senderDisplay());
        if (sender != null) {
            Msg.send(sender, "§cВаш TPA-запрос отклонил(а) §f" + target.getName().getString());
        }
        return true;
    }

    // ---------- Запрос координат (игрок → админ) ----------

    public static void requestCoords(ServerPlayer player, double x, double y, double z) {
        String name = player.getName().getString();
        String dim = dimOf(player);
        Requests.putCoord(Keys.of(name), new CoordRequest(name, Keys.of(name), dim, x, y, z,
                LocalTime.now().format(TIME)));

        Msg.send(player, "§e📡 Запрос отправлен: §f" + Msg.coords(x, y, z)
                + " §7(" + Msg.dimLabel(dim) + ") §e— ждём одобрения админа");
        int notified = notifyAdmins(player);
        if (notified == 0) {
            Msg.send(player, "§7Админов онлайн нет. Запрос сохранён — одобрить позже: §f/approve " + name);
        }
    }

    /** Одобрить запрос координат (только админ). */
    public static boolean approveCoord(ServerPlayer admin, String requesterName) {
        String key = Keys.of(requesterName);
        CoordRequest request = Requests.getCoord(key);
        if (request == null) {
            Msg.send(admin, "§cНет запроса от игрока " + requesterName);
            return false;
        }
        ServerPlayer requester = findOnline(server(admin), request.requesterDisplay());
        if (requester == null) {
            Requests.removeCoord(key);
            Msg.send(admin, "§cИгрок не в сети — запрос удалён");
            return false;
        }
        Requests.removeCoord(key);
        if (teleport(requester, request.dimension(), request.x(), request.y(), request.z(),
                requester.getYRot(), requester.getXRot())) {
            Msg.send(admin, "§a✅ Запрос одобрен: §f" + request.requesterDisplay());
            Msg.send(requester, "§a✅ Админ одобрил ваш телепорт: §f" + Msg.coords(request.x(), request.y(), request.z())
                    + " §7(" + Msg.dimLabel(request.dimension()) + ")");
        }
        return true;
    }

    /** Отклонить запрос координат (только админ). */
    public static boolean rejectCoord(ServerPlayer admin, String requesterName) {
        String key = Keys.of(requesterName);
        CoordRequest request = Requests.getCoord(key);
        if (request == null) {
            Msg.send(admin, "§cНет запроса от игрока " + requesterName);
            return false;
        }
        Requests.removeCoord(key);
        Msg.send(admin, "§eЗапрос от §f" + request.requesterDisplay() + " §eотклонён");
        ServerPlayer requester = findOnline(server(admin), request.requesterDisplay());
        if (requester != null) {
            Msg.send(requester, "§cАдмин отклонил ваш запрос на телепорт ("
                    + Msg.coords(request.x(), request.y(), request.z()) + ")");
        }
        return true;
    }

    // ---------- Прямой телепорт игрока админом ----------

    /** Админ сам телепортирует игрока на координаты (в измерении игрока). */
    public static boolean tpto(ServerPlayer admin, String targetName, double x, double y, double z) {
        ServerPlayer target = findOnline(server(admin), targetName);
        if (target == null) {
            Msg.send(admin, "§cИгрок не в сети: " + targetName);
            return false;
        }
        String dim = dimOf(target);
        if (!teleport(target, dim, x, y, z, target.getYRot(), target.getXRot())) {
            return false;
        }
        Msg.send(admin, "§a➤ §f" + target.getName().getString() + " §ateleпортирован на §f"
                + Msg.coords(x, y, z) + " §7(" + Msg.dimLabel(dim) + ")");
        if (target != admin) {
            Msg.send(target, "§aАдмин телепортировал вас: §f" + Msg.coords(x, y, z)
                    + " §7(" + Msg.dimLabel(dim) + ")");
        }
        return true;
    }

    // ---------- Ванильные op-права: «как при читах», но без читов ----------

    /**
     * Выдать op-права уровня 4: работают ВСЕ ванильные команды
     * (/gamemode, /time, /give, /tp, /summon...), даже когда читы в мире
     * выключены (права берутся из ops.json, флаг читов их не проверяет).
     * Запись помечается как выданная модом — при выходе забирается.
     */
    public static void grantOpAccess(ServerPlayer player) {
        PlayerList list = server(player).getPlayerList();
        GameProfile profile = player.getGameProfile();
        if (list.isOp(profile)) {
            return; // уже op (в т.ч. выдан кем-то другим) — не трогаем
        }
        list.getOps().add(new ServerOpListEntry(profile, 4, true));
        list.sendPlayerPermissionLevel(player);
        AdminSessions.markAutoOp(player.getUUID());
    }

    /** Снять op-права у онлайн-игрока (для /xtpadeop). */
    public static void revokeOpAccess(ServerPlayer player) {
        PlayerList list = server(player).getPlayerList();
        AdminSessions.takeAutoOp(player.getUUID());
        if (list.isOp(player.getGameProfile())) {
            list.deop(player.getGameProfile());
        }
    }

    // ---------- Пароль ----------

    /**
     * /password <пароль> — верный общий пароль (config/xtpa.properties)
     * включает админ-режим и op-права до выхода игрока.
     */
    public static void enterPassword(ServerPlayer player, String password) {
        String name = player.getName().getString();
        if (!password.equals(ModConfig.adminPassword())) {
            Msg.send(player, "§c❌ Неверный пароль");
            return;
        }

        AdminSessions.grant(Keys.of(name));
        grantOpAccess(player);
        Msg.send(player, "§a✅ Админ-режим включён. §fВанильные команды работают как при читах"
                + " (§f/gamemode, /time, /give, /tp, /summon§a), плюс команды мода:"
                + " §f/approve, /reject, /tpto, /requests, /xtpagm");
    }
}
