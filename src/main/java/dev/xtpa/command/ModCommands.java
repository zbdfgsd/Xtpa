package dev.xtpa.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.arguments.StringArgumentType;
import dev.xtpa.data.WorldData;
import dev.xtpa.service.Teleports;
import dev.xtpa.state.AdminSessions;
import dev.xtpa.state.Requests;
import dev.xtpa.util.Keys;
import dev.xtpa.util.ModConfig;
import dev.xtpa.util.Msg;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;

import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * Регистрация всех команд мода.
 *
 * Для всех (без пароля и подтверждений):
 *   /sethome, /home, /tpa <ник>, /tpaccept (таacept), /tpdeny,
 *   /tpreq <x> <y> <z>, /password <пароль>
 *
 * Для админа (сессия /password или право мод-админа):
 *   /approve <ник>, /reject <ник>, /tpto <ник> <x> <y> <z>,
 *   /requests (список в чате), /xtpagm [ник] (выживание ↔ креатив)
 *
 * Мод-админ (аналог /op, права хранятся в мире):
 *   /xtpaop <ник> — выдать, /xtpadeop <ник> — снять
 */
public final class ModCommands {

    private static final SimpleCommandExceptionType BAD_COORD =
            new SimpleCommandExceptionType(Component.literal("Неверная координата (пример: 100, ~ или ~5)"));

    private ModCommands() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        registerHome(dispatcher);
        registerTpa(dispatcher);
        registerCoords(dispatcher);
        registerPassword(dispatcher);
        registerModOp(dispatcher);
        registerRequests(dispatcher);
        registerGameMode(dispatcher);
    }

    // ---------- Дом ----------

    private static void registerHome(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("sethome").executes(ctx -> {
            Teleports.setHome(ctx.getSource().getPlayerOrException());
            return 1;
        }));

        dispatcher.register(Commands.literal("home").executes(ctx -> {
            ServerPlayer player = ctx.getSource().getPlayerOrException();
            return Teleports.home(player) ? 1 : 0;
        }));
    }

    // ---------- TPA ----------

    private static void registerTpa(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("tpa")
                .then(playerArg("player").executes(ctx -> {
                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                    String target = StringArgumentType.getString(ctx, "player");
                    return Teleports.sendTpa(player, target) ? 1 : 0;
                })));

        Command<CommandSourceStack> acceptCmd = ctx -> {
            ServerPlayer player = ctx.getSource().getPlayerOrException();
            return Teleports.acceptTpa(player) ? 1 : 0;
        };
        dispatcher.register(Commands.literal("tpaccept").executes(acceptCmd));
        // вариант с опечаткой из ТЗ и расширенный — тоже работают
        dispatcher.register(Commands.literal("tpaacept").executes(acceptCmd));
        dispatcher.register(Commands.literal("tpaaccept").executes(acceptCmd));

        Command<CommandSourceStack> denyCmd = ctx -> {
            ServerPlayer player = ctx.getSource().getPlayerOrException();
            return Teleports.denyTpa(player) ? 1 : 0;
        };
        dispatcher.register(Commands.literal("tpdeny").executes(denyCmd));
        dispatcher.register(Commands.literal("tpadeny").executes(denyCmd));
    }

    // ---------- Координаты: запрос, одобрение, прямой тп ----------

    private static void registerCoords(CommandDispatcher<CommandSourceStack> dispatcher) {
        // Игрок: запрос на телепорт (админ одобряет)
        for (String root : new String[]{"tpreq", "tpcoords"}) {
            dispatcher.register(Commands.literal(root)
                    .then(coordArg("x")
                            .then(coordArg("y")
                                    .then(coordArg("z").executes(ctx -> {
                                        ServerPlayer player = ctx.getSource().getPlayerOrException();
                                        double x = resolveCoord(ctx.getSource(), "x",
                                                StringArgumentType.getString(ctx, "x"));
                                        double y = resolveCoord(ctx.getSource(), "y",
                                                StringArgumentType.getString(ctx, "y"));
                                        double z = resolveCoord(ctx.getSource(), "z",
                                                StringArgumentType.getString(ctx, "z"));
                                        Teleports.requestCoords(player, x, y, z);
                                        return 1;
                                    })))));
        }

        // Админ: одобрить / отклонить запрос
        dispatcher.register(Commands.literal("approve")
                .then(pendingArg("player").executes(ctx -> {
                    ServerPlayer admin = ctx.getSource().getPlayerOrException();
                    if (!requireAdmin(ctx.getSource(), admin)) {
                        return 0;
                    }
                    String name = StringArgumentType.getString(ctx, "player");
                    return Teleports.approveCoord(admin, name) ? 1 : 0;
                })));

        dispatcher.register(Commands.literal("reject")
                .then(pendingArg("player").executes(ctx -> {
                    ServerPlayer admin = ctx.getSource().getPlayerOrException();
                    if (!requireAdmin(ctx.getSource(), admin)) {
                        return 0;
                    }
                    String name = StringArgumentType.getString(ctx, "player");
                    return Teleports.rejectCoord(admin, name) ? 1 : 0;
                })));

        // Админ: сам телепортировать игрока на координаты
        dispatcher.register(Commands.literal("tpto")
                .then(playerArg("player")
                        .then(coordArg("x")
                                .then(coordArg("y")
                                        .then(coordArg("z").executes(ctx -> {
                                            ServerPlayer admin = ctx.getSource().getPlayerOrException();
                                            if (!requireAdmin(ctx.getSource(), admin)) {
                                                return 0;
                                            }
                                            String name = StringArgumentType.getString(ctx, "player");
                                            double x = resolveCoord(ctx.getSource(), "x",
                                                    StringArgumentType.getString(ctx, "x"));
                                            double y = resolveCoord(ctx.getSource(), "y",
                                                    StringArgumentType.getString(ctx, "y"));
                                            double z = resolveCoord(ctx.getSource(), "z",
                                                    StringArgumentType.getString(ctx, "z"));
                                            return Teleports.tpto(admin, name, x, y, z) ? 1 : 0;
                                        }))))));
    }

    // ---------- Пароль (общий, из config/xtpa.properties) ----------

    private static void registerPassword(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("password")
                .then(Commands.argument("password", StringArgumentType.word()).executes(ctx -> {
                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                    String pass = StringArgumentType.getString(ctx, "password");
                    Teleports.enterPassword(player, pass);
                    return 1;
                })));
    }

    // ---------- Мод-админ: аналог /op ----------

    private static void registerModOp(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("xtpaop")
                .then(modTargetArg("player").executes(ctx -> {
                    CommandSourceStack source = ctx.getSource();
                    ServerPlayer admin = source.getPlayerOrException();
                    if (!canGrant(source, admin)) {
                        source.sendFailure(Component.literal(
                                "Нужен админ-пароль (/password) или право op (уровень 2+)"));
                        return 0;
                    }
                    String target = StringArgumentType.getString(ctx, "player");
                    if (!WorldData.get(source.getServer()).addModOp(target)) {
                        Msg.send(admin, "§e" + target + " — уже имеет права мод-админа");
                        return 0;
                    }
                    Msg.send(admin, "§a✅ " + target + " — права мод-админа выданы (аналог /op): "
                            + "переживают перезапуск + op-права ванильных команд (уровень 4)");
                    ServerPlayer online = Teleports.findOnline(source.getServer(), target);
                    if (online != null) {
                        Teleports.grantOpAccess(online);
                        Msg.send(online, "§aВам выданы права админа мода Xtpa и op-права команд");
                    }
                    return 1;
                })));

        dispatcher.register(Commands.literal("xtpadeop")
                .then(modTargetArg("player").executes(ctx -> {
                    CommandSourceStack source = ctx.getSource();
                    ServerPlayer admin = source.getPlayerOrException();
                    if (!canGrant(source, admin)) {
                        source.sendFailure(Component.literal(
                                "Нужен админ-пароль (/password) или право op (уровень 2+)"));
                        return 0;
                    }
                    String target = StringArgumentType.getString(ctx, "player");
                    if (!WorldData.get(source.getServer()).removeModOp(target)) {
                        Msg.send(admin, "§e" + target + " — не имеет прав мод-админа");
                        return 0;
                    }
                    ServerPlayer online = Teleports.findOnline(source.getServer(), target);
                    if (online != null) {
                        Teleports.revokeOpAccess(online);
                        Msg.send(admin, "§eПрава мод-админа сняты с §f" + target + " §e(и op-права сняты)");
                    } else {
                        WorldData.get(source.getServer()).addPendingOpRevoke(target);
                        Msg.send(admin, "§eПрава мод-админа сняты с §f" + target
                                + " §e(op-права снимутся при его входе)");
                    }
                    return 1;
                })));    }

    /** Выдавать права может админ (сессия) или op уровня 2+. */
    private static boolean canGrant(CommandSourceStack source, ServerPlayer player) {
        return AdminSessions.isAdmin(Keys.of(player.getName().getString())) || source.hasPermission(2);
    }

    // ---------- Запросы (список в чате) ----------

    private static void registerRequests(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("requests").executes(ctx -> {
            CommandSourceStack source = ctx.getSource();
            ServerPlayer player = source.getPlayerOrException();
            if (!requireAdmin(source, player)) {
                return 0;
            }
            List<Requests.CoordRequest> list = Requests.allCoords();
            if (list.isEmpty()) {
                Msg.send(player, "§7Запросов на координаты нет");
                return 1;
            }
            Msg.send(player, "§eЗапросов: §f" + list.size());
            for (Requests.CoordRequest r : list) {
                Msg.sendWithButtons(player,
                        "§b" + r.requesterDisplay() + " §7→ §f" + Msg.coords(r.x(), r.y(), r.z())
                                + " §7(" + Msg.dimLabel(r.dimension()) + ", " + r.time() + ")",
                        Msg.button("✅ Одобрить", "/approve " + r.requesterDisplay(), ChatFormatting.GREEN),
                        Msg.button("❌ Отклонить", "/reject " + r.requesterDisplay(), ChatFormatting.RED));
            }
            return list.size();
        }));
    }

    // ---------- Режим игры: выживание ↔ креатив (работает и с выключенными читами) ----------

    private static void registerGameMode(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("xtpagm")
                .executes(ctx -> {
                    CommandSourceStack source = ctx.getSource();
                    ServerPlayer admin = source.getPlayerOrException();
                    if (!requireAdmin(source, admin)) {
                        return 0;
                    }
                    return toggleGameMode(admin, admin) ? 1 : 0;
                })
                .then(playerArg("player").executes(ctx -> {
                    CommandSourceStack source = ctx.getSource();
                    ServerPlayer admin = source.getPlayerOrException();
                    if (!requireAdmin(source, admin)) {
                        return 0;
                    }
                    String name = StringArgumentType.getString(ctx, "player");
                    ServerPlayer target = Teleports.findOnline(source.getServer(), name);
                    if (target == null) {
                        Msg.send(admin, "§cИгрок не в сети: " + name);
                        return 0;
                    }
                    return toggleGameMode(admin, target) ? 1 : 0;
                })));
    }

    /** Переключить цель между выживанием и креативом. */
    private static boolean toggleGameMode(ServerPlayer actor, ServerPlayer target) {
        GameType current = target.gameMode.getGameModeForPlayer();
        GameType next = current == GameType.CREATIVE ? GameType.SURVIVAL : GameType.CREATIVE;
        if (!target.setGameMode(next)) {
            Msg.send(actor, "§cНе удалось сменить режим игры");
            return false;
        }
        String label = next == GameType.CREATIVE ? "креатив" : "выживание";
        Msg.send(actor, "§aРежим §f" + target.getName().getString() + " §a→ §f" + label);
        if (target != actor) {
            Msg.send(target, "§aВаш режим игры: §f" + label);
        }
        return true;
    }

    // ---------- Общие помощники ----------

    private static boolean requireAdmin(CommandSourceStack source, ServerPlayer player) {
        if (Teleports.isAdmin(player)) {
            return true;
        }
        source.sendFailure(Component.literal(
                "Нужен админ-пароль: /password " + ModConfig.adminPassword()
                        + " (пароль один для всех; меняется в config/xtpa.properties)"));
        return false;
    }

    private static RequiredArgumentBuilder<CommandSourceStack, String> playerArg(String name) {
        return RequiredArgumentBuilder.<CommandSourceStack, String>argument(name, StringArgumentType.word())
                .suggests((ctx, builder) -> {
                    Set<String> names = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
                    for (ServerPlayer p : ctx.getSource().getServer().getPlayerList().getPlayers()) {
                        names.add(p.getName().getString());
                    }
                    return SharedSuggestionProvider.suggest(names, builder);
                });
    }

    /** Подсказки для /xtpaop, /xtpadeop: онлайн-игроки + текущие мод-админы. */
    private static RequiredArgumentBuilder<CommandSourceStack, String> modTargetArg(String name) {
        return RequiredArgumentBuilder.<CommandSourceStack, String>argument(name, StringArgumentType.word())
                .suggests((ctx, builder) -> {
                    Set<String> names = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
                    for (ServerPlayer p : ctx.getSource().getServer().getPlayerList().getPlayers()) {
                        names.add(p.getName().getString());
                    }
                    names.addAll(WorldData.get(ctx.getSource().getServer()).modOps());
                    return SharedSuggestionProvider.suggest(names, builder);
                });
    }

    private static RequiredArgumentBuilder<CommandSourceStack, String> pendingArg(String name) {
        return RequiredArgumentBuilder.<CommandSourceStack, String>argument(name, StringArgumentType.word())
                .suggests((ctx, builder) -> {
                    Set<String> names = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
                    for (Requests.CoordRequest request : Requests.allCoords()) {
                        names.add(request.requesterDisplay());
                    }
                    return SharedSuggestionProvider.suggest(names, builder);
                });
    }

    private static RequiredArgumentBuilder<CommandSourceStack, String> coordArg(String name) {
        return RequiredArgumentBuilder.<CommandSourceStack, String>argument(name, StringArgumentType.word())
                .suggests((ctx, builder) -> builder.suggest("~").buildFuture());
    }

    /** Разбор координаты с поддержкой ~ (относительно игрока). */
    private static double resolveCoord(CommandSourceStack source, String axis, String raw)
            throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        double base = switch (axis) {
            case "x" -> player.getX();
            case "y" -> player.getY();
            default -> player.getZ();
        };
        try {
            if (raw.equals("~")) {
                return base;
            }
            if (raw.startsWith("~")) {
                return base + Double.parseDouble(raw.substring(1));
            }
            return Double.parseDouble(raw);
        } catch (NumberFormatException e) {
            throw BAD_COORD.create();
        }
    }
}
