package dev.xtpa;

import dev.xtpa.command.ModCommands;
import dev.xtpa.state.AdminSessions;
import dev.xtpa.state.Requests;
import dev.xtpa.util.Keys;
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
        NeoForge.EVENT_BUS.addListener(XtpaMod::onPlayerLogout);
        NeoForge.EVENT_BUS.addListener(XtpaMod::onServerStopping);
    }

    private static void onRegisterCommands(RegisterCommandsEvent event) {
        ModCommands.register(event.getDispatcher());
    }

    private static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            String key = Keys.of(player.getName().getString());
            AdminSessions.onLogout(key);
            Requests.onLogout(key);
        }
    }

    private static void onServerStopping(ServerStoppingEvent event) {
        AdminSessions.clearAll();
        Requests.clearAll();
    }
}
