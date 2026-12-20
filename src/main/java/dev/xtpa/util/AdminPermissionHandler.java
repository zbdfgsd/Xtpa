package dev.xtpa.util;

import dev.xtpa.data.WorldData;
import dev.xtpa.state.AdminSessions;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.server.permission.handler.IPermissionHandler;
import net.neoforged.neoforge.server.permission.nodes.PermissionDynamicContext;
import net.neoforged.neoforge.server.permission.nodes.PermissionNode;

import java.util.Set;
import java.util.UUID;

/**
 * Обёртка над стандартным обработчиком прав NeoForge.
 *
 * Для админов Xtpa (сессия /password или право мод-админа /xtpaop) любые
 * Boolean-узлы PermissionAPI считаются разрешёнными — это открывает
 * «функции модов», которые проверяют свои права через PermissionAPI.
 *
 * Команды модов и так уже покрыты op-правами уровня 4 (моды ограничивают
 * команды ванильными уровнями прав). Собственные системы некоторых модов
 * (claim-защита, рейтинги, конфиг-списки) настраиваются в их конфигах.
 */
public final class AdminPermissionHandler implements IPermissionHandler {

    private final IPermissionHandler delegate;

    public AdminPermissionHandler(IPermissionHandler delegate) {
        this.delegate = delegate;
    }

    @Override
    public ResourceLocation getIdentifier() {
        return delegate.getIdentifier();
    }

    @Override
    public Set<PermissionNode<?>> getRegisteredNodes() {
        return delegate.getRegisteredNodes();
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T getPermission(ServerPlayer player, PermissionNode<T> node,
                               PermissionDynamicContext<?>... contexts) {
        if (Boolean.class.equals(node.getType().typeToken()) && isAdmin(player)) {
            return (T) Boolean.TRUE;
        }
        return delegate.getPermission(player, node, contexts);
    }

    @Override
    public <T> T getOfflinePermission(UUID uuid, PermissionNode<T> node,
                                      PermissionDynamicContext<?>... contexts) {
        return delegate.getOfflinePermission(uuid, node, contexts);
    }

    private static boolean isAdmin(ServerPlayer player) {
        String name = player.getName().getString();
        return AdminSessions.isAdmin(Keys.of(name))
                || WorldData.get(player.serverLevel().getServer()).isModOp(name);
    }
}
