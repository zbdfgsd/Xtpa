package dev.xtpa;

import dev.xtpa.command.ModCommands;
import dev.xtpa.data.WorldData;
import dev.xtpa.service.Teleports;
import dev.xtpa.state.AdminSessions;
import dev.xtpa.state.Requests;
import dev.xtpa.util.Keys;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

/**
 * Главный класс мода Xtpa.
 * Только серверная логика: клиентский мод игрокам ставить не нужно.
 */
@Mod(XtpaMod.MOD_ID)
public final class XtpaMod {

    public static final String MOD_ID = "xtpa";

    public XtpaMod(IEventBus modBus, ModContainer container) {
        NeoForge.EVENT_BUS.addListener(XtpaMod::onRegisterCommands);
        NeoForge.EVENT_BUS.addListener(XtpaMod::onPlayerLogin);
        NeoForge.EVENT_BUS.addListener(XtpaMod::onPlayerLogout);
        NeoForge.EVENT_BUS.addListener(XtpaMod::onServerStopping);
    }

    private static void onRegisterCommands(RegisterCommandsEvent event) {
        ModCommands.register(event.getDispatcher());
    }

    private static void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            MinecraftServer server = player.serverLevel().getServer();
            WorldData data = WorldData.get(server);
            String name = player.getName().getString();
            if (data.isModOp(name)) {
                // Мод-админам (/xtpaop) восстанавливаем op-права после перезапуска
                Teleports.grantOpAccess(player);
            } else if (data.takePendingOpRevoke(name)) {
                // /xtpadeop, сделанный пока игрок был офлайн
                server.getPlayerList().deop(player.getGameProfile());
            }
        }
    }

    private static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            String name = player.getName().getString();
            String key = Keys.of(name);
            AdminSessions.onLogout(key);
            Requests.onLogout(key);

            MinecraftServer server = player.serverLevel().getServer();
            // Временный op (выданный через /password) забираем;
            // мод-админы (/xtpaop) остаются op навсегда.
            if (AdminSessions.takeAutoOp(player.getUUID()) && !WorldData.get(server).isModOp(name)) {
                server.getPlayerList().deop(player.getGameProfile());
            }
        }
    }

    private static void onServerStopping(ServerStoppingEvent event) {
        AdminSessions.clearAll();
        Requests.clearAll();
    }
}
