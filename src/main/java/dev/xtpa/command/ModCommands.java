package dev.xtpa.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.arguments.StringArgumentType;
import dev.xtpa.data.WorldData;
import dev.xtpa.gui.GuiController;
import dev.xtpa.gui.GuiController.View;
import dev.xtpa.service.Teleports;
import dev.xtpa.state.AdminSessions;
import dev.xtpa.state.Requests;
import dev.xtpa.util.Keys;
import dev.xtpa.util.Msg;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.Set;
import java.util.TreeSet;

/**
 * Регистрация всех команд мода.
 *
 * Для всех:
 *   /sethome, /home, /tpa <ник>, /tpaccept (таacept), /tpdeny,
 *   /tpreq <x> <y> <z>, /password <пароль>, /admin set <ник> <пароль>, /menu
 *
 * Для админа (после /password):
 *   /approve <ник>, /reject <ник>, /tpto <ник> <x> <y> <z>, /requests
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
        registerMenu(dispatcher);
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

    // ---------- Пароль и /admin set ----------

    private static void registerPassword(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("password")
                .then(Commands.argument("password", StringArgumentType.word()).executes(ctx -> {
                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                    String pass = StringArgumentType.getString(ctx, "password");
                    Teleports.enterPassword(player, pass);
                    return 1;
                })));

        dispatcher.register(Commands.literal("admin")
                .then(Commands.literal("set")
                        .then(playerArg("player")
                                .then(Commands.argument("password", StringArgumentType.word())
                                        .executes(ctx -> {
                                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                                            String target = StringArgumentType.getString(ctx, "player");
                                            String pass = StringArgumentType.getString(ctx, "password");
                                            Teleports.startAdminSet(player, target, pass);
                                            return 1;
                                        })))));
    }

    // ---------- Меню ----------

    private static void registerMenu(CommandDispatcher<CommandSourceStack> dispatcher) {
        Command<CommandSourceStack> menuCmd = ctx -> {
            GuiController.open(ctx.getSource().getPlayerOrException(), View.MAIN);
            return 1;
        };
        dispatcher.register(Commands.literal("menu").executes(menuCmd));
        dispatcher.register(Commands.literal("gui").executes(menuCmd));

        dispatcher.register(Commands.literal("requests").executes(ctx -> {
            ServerPlayer player = ctx.getSource().getPlayerOrException();
            if (!requireAdmin(ctx.getSource(), player)) {
                return 0;
            }
            GuiController.open(player, View.REQUESTS);
            return 1;
        }));
    }

    // ---------- Общие помощники ----------

    private static boolean requireAdmin(CommandSourceStack source, ServerPlayer player) {
        if (AdminSessions.isAdmin(Keys.of(player.getName().getString()))) {
            return true;
        }
        source.sendFailure(Component.literal(
                "Нужен админ-пароль: /password " + WorldData.DEFAULT_PASSWORD
                        + " (пароль по умолчанию; смена: /admin set <ник> <пароль>)"));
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
