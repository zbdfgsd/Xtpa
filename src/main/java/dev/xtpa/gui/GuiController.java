package dev.xtpa.gui;

import dev.xtpa.data.WorldData;
import dev.xtpa.service.Teleports;
import dev.xtpa.state.AdminSessions;
import dev.xtpa.state.Requests;
import dev.xtpa.state.Requests.CoordRequest;
import dev.xtpa.state.Requests.TpaRequest;
import dev.xtpa.util.Keys;
import dev.xtpa.util.Msg;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * Отрисовка и обработка нажатий в меню-кнопках.
 *
 * Экраны:
 *  - MAIN: дом, поставить дом, TPA, запрос координат, входящий TPA, запросы (админ);
 *  - PLAYERS: список онлайн-игроков, клик — отправить TPA;
 *  - REQUESTS: запросы координат, ЛКМ — одобрить, ПКМ — отклонить.
 */
public final class GuiController {

    /** Слоты-кнопки со списками (игроки / запросы) на экранах PLAYERS и REQUESTS. */
    private static final int[] LIST_SLOTS = {
            10, 11, 12, 13, 14, 15, 16,
            19, 20, 21, 22, 23, 24, 25,
            28, 29, 30, 31, 32, 33, 34,
            37, 38, 39, 40, 41, 42, 43
    };

    private static final int[] BORDER_TOP = {0, 1, 2, 3, 5, 6, 7, 8};

    public enum View {
        MAIN, PLAYERS, REQUESTS
    }

    private GuiController() {
    }

    // ---------- Открытие / обновление ----------

    public static void open(ServerPlayer player, View view) {
        player.openMenu(new SimpleMenuProvider(
                (containerId, inventory, p) -> {
                    ButtonMenu menu = new ButtonMenu(containerId, inventory, player);
                    render(menu, view);
                    return menu;
                },
                Component.literal(title(view))));
        if (player.containerMenu instanceof ButtonMenu menu) {
            menu.sendAllDataToRemote();
        }
    }

    /** Перерисовать все открытые меню (после изменения запросов). */
    public static void refreshOpen(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (player.containerMenu instanceof ButtonMenu menu) {
                render(menu, menu.view());
                menu.sendAllDataToRemote();
            }
        }
    }

    private static String title(View view) {
        return switch (view) {
            case MAIN -> "Телепорт-меню";
            case PLAYERS -> "TPA — кому отправить запрос";
            case REQUESTS -> "Запросы на координаты";
        };
    }

    public static void render(ButtonMenu menu, View view) {
        menu.setView(view);
        SimpleContainer c = menu.gui();
        for (int i = 0; i < ButtonMenu.SIZE; i++) {
            c.setItem(i, ItemStack.EMPTY);
        }
        switch (view) {
            case MAIN -> renderMain(menu);
            case PLAYERS -> renderPlayers(menu);
            case REQUESTS -> renderRequests(menu);
        }
    }

    // ---------- MAIN ----------

    private static void renderMain(ButtonMenu menu) {
        SimpleContainer c = menu.gui();
        ServerPlayer p = menu.owner();
        String name = p.getName().getString();

        ItemStack pane = Msg.item(Items.GRAY_STAINED_GLASS_PANE, " ");
        for (int i : BORDER_TOP) {
            c.setItem(i, pane.copy());
        }

        // Статус
        WorldData data = WorldData.get(Teleports.server(p));
        boolean admin = AdminSessions.isAdmin(Keys.of(name));
        boolean homeSet = data.getHome(name) != null;
        c.setItem(4, Msg.head(name, p.getUUID(), "§b" + name,
                "§7Статус: " + (admin ? "§aАдмин ✅" : "§fИгрок"),
                "§7Дом: " + (homeSet ? "§aустановлен" : "§cне установлен"),
                "§7Пароль: " + (data.hasCustomPassword(name) ? "§fизменён" : "§7по умолчанию (z123)"),
                "",
                "§8Меню открывается: §f/menu"));

        // Основные кнопки
        c.setItem(10, Msg.item(Items.LODESTONE, "§a⌂ Телепорт домой",
                "§7Клик — выполнить /home", "§7Точка дома: /sethome"));
        c.setItem(11, Msg.item(Items.RESPAWN_ANCHOR, "§e⚓ Поставить дом",
                "§7Клик — выполнить /sethome", "§7Сохранит текущую позицию"));
        c.setItem(12, Msg.item(Items.ENDER_PEARL, "§b➤ TPA к игроку",
                "§7Клик — выбрать игрока из списка", "§7Или: /tpa <ник>"));
        c.setItem(13, Msg.item(Items.COMPASS, "§d⌖ Запрос на координаты",
                "§7Клик — подсказка в чат", "§7Или: /tpreq <x> <y> <z>",
                "§7Админ одобрит телепорт"));

        // Входящий TPA
        TpaRequest incoming = Requests.getTpa(Keys.of(name));
        if (incoming != null && !incoming.expired()) {
            long left = Math.max(0, (incoming.expiresAt() - System.currentTimeMillis()) / 1000);
            c.setItem(14, Msg.head(incoming.senderDisplay(), null, "§6Входящий TPA от §f" + incoming.senderDisplay(),
                    "§aЛКМ — принять (игрок ко мне)",
                    "§cПКМ — отклонить",
                    "§8Осталось: §f" + left + " §8сек"));
        } else {
            c.setItem(14, Msg.item(Items.GRAY_STAINED_GLASS_PANE, "§7Входящий TPA: §fнет"));
        }

        // Запросы координат (админ)
        if (admin) {
            c.setItem(16, Msg.item(Items.BOOK, "§6☰ Запросы на координаты",
                    "§7Ждут одобрения: §f" + Requests.allCoords().size(),
                    "§7Клик — открыть список",
                    "§aЛКМ одобрить / §cПКМ отклонить"));
        } else {
            c.setItem(16, Msg.item(Items.BARRIER, "§c🔒 Запросы закрыты",
                    "§7Нужен админ-пароль:",
                    "§f/password z123",
                    "§7(пароль по умолчанию)"));
        }

        c.setItem(49, Msg.item(Items.BARRIER, "§c✖ Закрыть"));
    }

    // ---------- PLAYERS ----------

    private static void renderPlayers(ButtonMenu menu) {
        SimpleContainer c = menu.gui();
        ServerPlayer p = menu.owner();

        c.setItem(4, Msg.item(Items.PAPER, "§7Клик по голове — отправить TPA",
                "§7Ожидание ответа: 60 секунд",
                "§7Или: /tpa <ник>"));

        List<String> targets = Teleports.server(p).getPlayerList().getPlayers().stream()
                .filter(other -> other != p)
                .map(other -> other.getName().getString())
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .limit(LIST_SLOTS.length)
                .toList();
        menu.setPlayerTargets(targets);

        if (targets.isEmpty()) {
            c.setItem(13, Msg.item(Items.GRAY_STAINED_GLASS_PANE, "§7Других игроков онлайн нет"));
        } else {
            for (int i = 0; i < targets.size(); i++) {
                String target = targets.get(i);
                ServerPlayer online = Teleports.findOnline(Teleports.server(p), target);
                c.setItem(LIST_SLOTS[i], Msg.head(target, online != null ? online.getUUID() : null,
                        "§b" + target,
                        "§7Клик — отправить TPA",
                        "§7Игроку придёт кнопка «Принять»"));
            }
        }

        c.setItem(49, Msg.item(Items.ARROW, "§e⬅ Назад"));
    }

    // ---------- REQUESTS ----------

    private static void renderRequests(ButtonMenu menu) {
        SimpleContainer c = menu.gui();

        List<CoordRequest> list = Requests.allCoords();
        menu.setCoordRequests(list);

        c.setItem(4, Msg.item(Items.PAPER, "§6Запросов: §f" + list.size(),
                "§7ЛКМ по запросу — одобрить",
                "§7ПКМ по запросу — отклонить",
                "§7Одобрение сразу телепортирует игрока"));

        for (int i = 0; i < Math.min(list.size(), LIST_SLOTS.length); i++) {
            CoordRequest r = list.get(i);
            c.setItem(LIST_SLOTS[i], Msg.item(Items.PAPER,
                    "§fЗапрос: §b" + r.requesterDisplay(),
                    "§7Координаты: §f" + Msg.coords(r.x(), r.y(), r.z()),
                    "§7Измерение: §f" + Msg.dimLabel(r.dimension()),
                    "§7Время: §f" + r.time(),
                    "",
                    "§a✔ ЛКМ — одобрить",
                    "§c✘ ПКМ — отклонить"));
        }

        c.setItem(45, Msg.item(Items.LIME_CONCRETE, "§a✔ Одобрить все",
                "§7Клик — одобрить все запросы сразу"));
        c.setItem(46, Msg.item(Items.RED_CONCRETE, "§c✘ Отклонить все",
                "§7Клик — отклонить все запросы"));
        c.setItem(49, Msg.item(Items.ARROW, "§e⬅ Назад"));
    }

    // ---------- Клики ----------

    public static void click(ButtonMenu menu, int slot, int button) {
        switch (menu.view()) {
            case MAIN -> clickMain(menu, slot, button);
            case PLAYERS -> clickPlayers(menu, slot, button);
            case REQUESTS -> clickRequests(menu, slot, button);
        }
    }

    private static void clickMain(ButtonMenu menu, int slot, int button) {
        ServerPlayer p = menu.owner();
        switch (slot) {
            case 4 -> {
                WorldData data = WorldData.get(Teleports.server(p));
                String name = p.getName().getString();
                boolean admin = AdminSessions.isAdmin(Keys.of(name));
                Msg.send(p, "§7Статус: " + (admin ? "§aАдмин ✅" : "§fИгрок")
                        + " §8| §7Дом: " + (data.getHome(name) != null ? "§aда" : "§cнет")
                        + " §8| §7Пароль: " + (data.hasCustomPassword(name) ? "§fизменён" : "§7z123"));
            }
            case 10 -> {
                Teleports.home(p);
                p.closeContainer();
            }
            case 11 -> {
                Teleports.setHome(p);
                render(menu, View.MAIN);
                menu.sendAllDataToRemote();
            }
            case 12 -> open(p, View.PLAYERS);
            case 13 -> Msg.send(p, "§eПример: §f/tpreq 100 64 100 §e— запрос на телепорт, "
                    + "админ одобрит кнопкой в чате или в §f/menu");
            case 14 -> {
                TpaRequest incoming = Requests.getTpa(Keys.of(p.getName().getString()));
                if (incoming == null) {
                    Msg.send(p, "§7Входящих TPA-запросов нет");
                    render(menu, View.MAIN);
                    menu.sendAllDataToRemote();
                    return;
                }
                if (button == 0) {
                    Teleports.acceptTpa(p);
                    p.closeContainer();
                } else {
                    Teleports.denyTpa(p);
                    render(menu, View.MAIN);
                    menu.sendAllDataToRemote();
                }
            }
            case 16 -> {
                if (AdminSessions.isAdmin(Keys.of(p.getName().getString()))) {
                    open(p, View.REQUESTS);
                } else {
                    Msg.send(p, "§cНужен админ-пароль: §f/password z123 §c(по умолчанию)");
                }
            }
            case 49 -> p.closeContainer();
            default -> {
            }
        }
    }

    private static void clickPlayers(ButtonMenu menu, int slot, int button) {
        ServerPlayer p = menu.owner();
        if (slot == 49) {
            open(p, View.MAIN);
            return;
        }
        if (slot == 4) {
            Msg.send(p, "§7Выберите игрока: клик по голове отправит ему TPA-запрос");
            return;
        }
        int index = listIndex(slot);
        if (index >= 0 && button == 0 && index < menu.playerTargets().size()) {
            String target = menu.playerTargets().get(index);
            if (Teleports.sendTpa(p, target)) {
                p.closeContainer();
            }
        }
    }

    private static void clickRequests(ButtonMenu menu, int slot, int button) {
        ServerPlayer p = menu.owner();
        if (!AdminSessions.isAdmin(Keys.of(p.getName().getString()))) {
            Msg.send(p, "§cАдмин-режим неактивен: /password z123");
            p.closeContainer();
            return;
        }
        if (slot == 49) {
            open(p, View.MAIN);
            return;
        }
        if (slot == 4) {
            Msg.send(p, "§7ЛКМ — одобрить запрос, ПКМ — отклонить. Список обновляется автоматически.");
            return;
        }
        if (slot == 45) { // одобрить все
            List<CoordRequest> all = List.copyOf(menu.coordRequests());
            if (all.isEmpty()) {
                Msg.send(p, "§7Запросов нет");
                return;
            }
            for (CoordRequest r : all) {
                Teleports.approveCoord(p, r.requesterDisplay());
            }
            render(menu, View.REQUESTS);
            menu.sendAllDataToRemote();
            return;
        }
        if (slot == 46) { // отклонить все
            List<CoordRequest> all = List.copyOf(menu.coordRequests());
            if (all.isEmpty()) {
                Msg.send(p, "§7Запросов нет");
                return;
            }
            for (CoordRequest r : all) {
                Teleports.rejectCoord(p, r.requesterDisplay());
            }
            render(menu, View.REQUESTS);
            menu.sendAllDataToRemote();
            return;
        }
        int index = listIndex(slot);
        if (index >= 0 && index < menu.coordRequests().size()) {
            CoordRequest request = menu.coordRequests().get(index);
            if (button == 0) {
                Teleports.approveCoord(p, request.requesterDisplay());
            } else {
                Teleports.rejectCoord(p, request.requesterDisplay());
            }
            render(menu, View.REQUESTS);
            menu.sendAllDataToRemote();
        }
    }

    private static int listIndex(int slot) {
        for (int i = 0; i < LIST_SLOTS.length; i++) {
            if (LIST_SLOTS[i] == slot) {
                return i;
            }
        }
        return -1;
    }
}
