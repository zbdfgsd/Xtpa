package dev.xtpa;

import dev.xtpa.command.ModCommands;
import dev.xtpa.data.WorldData;
import dev.xtpa.service.Teleports;
import dev.xtpa.state.AdminSessions;
import dev.xtpa.state.Requests;
import dev.xtpa.util.AdminPermissionHandler;
import dev.xtpa.util.Keys;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.server.permission.PermissionAPI;
import net.neoforged.neoforge.server.permission.handler.IPermissionHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Field;

/**
 * Главный класс мода Xtpa.
 * Только серверная логика: клиентский мод игрокам ставить не нужно.
 */
@Mod(XtpaMod.MOD_ID)
public final class XtpaMod {

    public static final String MOD_ID = "xtpa";

    private static final Logger LOGGER = LoggerFactory.getLogger("Xtpa");

    public XtpaMod(IEventBus modBus, ModContainer container) {
        NeoForge.EVENT_BUS.addListener(XtpaMod::onRegisterCommands);
        NeoForge.EVENT_BUS.addListener(XtpaMod::onPlayerLogin);
        NeoForge.EVENT_BUS.addListener(XtpaMod::onPlayerLogout);
        NeoForge.EVENT_BUS.addListener(XtpaMod::onServerStarted);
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

    /**
     * Старт сервера: подменяем обработчик прав NeoForge на обёртку —
     * админам Xtpa разрешены все Boolean-узлы PermissionAPI (функции модов).
     */
    private static void onServerStarted(ServerStartedEvent event) {
        try {
            PermissionAPI.initializePermissionAPI();
            Field field = PermissionAPI.class.getDeclaredField("activeHandler");
            field.setAccessible(true);
            Object current = field.get(null);
            if (current instanceof AdminPermissionHandler) {
                return; // уже установлен (повторный старт мира)
            }
            if (current instanceof IPermissionHandler handler) {
                field.set(null, new AdminPermissionHandler(handler));
                LOGGER.info("Права NeoForge: админы Xtpa получают доступ ко всем Boolean-узлам PermissionAPI");
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOGGER.warn("Не удалось установить обработчик прав Xtpa — останется стандартный", e);
        }
    }

    private static void onServerStopping(ServerStoppingEvent event) {
        AdminSessions.clearAll();
        Requests.clearAll();
    }
}
