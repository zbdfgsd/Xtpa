package dev.xtpa.util;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.ResolvableProfile;
import com.mojang.authlib.GameProfile;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Небольшие утилиты для чата и предметов (кнопки в инвентаре).
 */
public final class Msg {

    public static final String PREFIX = "§8[ТП]§r ";

    private Msg() {
    }

    /** Отправить сообщение игроку (только ему). */
    public static void send(net.minecraft.server.level.ServerPlayer player, String text) {
        sendComp(player, Component.literal(PREFIX + text));
    }

    /** Отправить готовый компонент игроку. */
    public static void sendComp(net.minecraft.server.level.ServerPlayer player, Component component) {
        player.displayClientMessage(component, false);
    }

    /** Кликабельная кнопка в чате: при клике выполняется команда. */
    public static Component button(String label, String command, ChatFormatting color) {
        return Component.literal("[" + label + "]")
                .withStyle(style -> style
                        .withColor(color)
                        .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, command))
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                                Component.literal("Нажмите: " + command))));
    }

    /** Сообщение с кнопкой(ами) в конце. */
    public static void sendWithButtons(net.minecraft.server.level.ServerPlayer player, String text, Component... buttons) {
        MutableComponent msg = Component.literal(PREFIX + text);
        for (Component b : buttons) {
            msg.append(Component.literal(" "));
            msg.append(b);
        }
        sendComp(player, msg);
    }

    /** Предмет с названием и подсказками (lore). */
    public static ItemStack item(ItemLike type, String name, String... lore) {
        ItemStack stack = new ItemStack(type);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        if (lore.length > 0) {
            List<Component> lines = new ArrayList<>(lore.length);
            for (String line : lore) {
                lines.add(Component.literal(line));
            }
            stack.set(DataComponents.LORE, new ItemLore(lines));
        }
        return stack;
    }

    /** Голова игрока (для списков в меню). */
    public static ItemStack head(String ownerName, UUID ownerUuid, String name, String... lore) {
        ItemStack stack = item(Items.PLAYER_HEAD, name, lore);
        if (ownerUuid != null) {
            stack.set(DataComponents.PROFILE, new ResolvableProfile(new GameProfile(ownerUuid, ownerName)));
        }
        return stack;
    }

    /** Красивый вывод координат: 100 / 64.5 */
    public static String fmt(double v) {
        long l = (long) v;
        if (v == l) {
            return String.valueOf(l);
        }
        return String.format(java.util.Locale.ROOT, "%.1f", v);
    }

    public static String coords(double x, double y, double z) {
        return fmt(x) + " " + fmt(y) + " " + fmt(z);
    }

    /** Короткое название измерения. */
    public static String dimLabel(String dimId) {
        String shortId = dimId.substring(dimId.indexOf(':') + 1);
        return switch (shortId) {
            case "overworld" -> "Верхний мир";
            case "the_nether" -> "Незер";
            case "the_end" -> "Энд";
            default -> shortId;
        };
    }
}
