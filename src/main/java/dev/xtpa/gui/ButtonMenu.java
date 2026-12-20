package dev.xtpa.gui;

import dev.xtpa.state.Requests.CoordRequest;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.SimpleContainer;
import net.minecraft.server.level.ServerPlayer;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

/**
 * Серверное меню-«кнопки» на 54 слота.
 *
 * Клиент видит обычный сундук 6x9 (MenuType.GENERIC_9x6) — мод на клиент
 * не нужен. Все клики по слотам 0..53 перехватываются и превращаются
 * в действия, предметы из меню забрать нельзя.
 */
public final class ButtonMenu extends AbstractContainerMenu {

    public static final int SIZE = 54;

    private final SimpleContainer gui = new SimpleContainer(SIZE);
    private final Set<Slot> guiSlots = Collections.newSetFromMap(new IdentityHashMap<>());
    private final ServerPlayer owner;

    private GuiController.View view = GuiController.View.MAIN;
    private List<String> playerTargets = List.of();
    private List<CoordRequest> coordRequests = List.of();

    public ButtonMenu(int containerId, Inventory playerInventory, ServerPlayer owner) {
        super(MenuType.GENERIC_9x6, containerId);
        this.owner = owner;

        // 54 слота меню
        for (int i = 0; i < SIZE; i++) {
            Slot slot = addSlot(new Slot(gui, i, 8 + (i % 9) * 18, 18 + (i / 9) * 18));
            guiSlots.add(slot);
        }
        // Инвентарь игрока (основной + быстрый доступ)
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInventory, 9 + row * 9 + col, 8 + col * 18, 138 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInventory, col, 8 + col * 18, 196));
        }
    }

    public SimpleContainer gui() {
        return gui;
    }

    public ServerPlayer owner() {
        return owner;
    }

    public GuiController.View view() {
        return view;
    }

    public void setView(GuiController.View view) {
        this.view = view;
    }

    public List<String> playerTargets() {
        return playerTargets;
    }

    public void setPlayerTargets(List<String> playerTargets) {
        this.playerTargets = playerTargets;
    }

    public List<CoordRequest> coordRequests() {
        return coordRequests;
    }

    public void setCoordRequests(List<CoordRequest> coordRequests) {
        this.coordRequests = coordRequests;
    }

    // ---------- Перехват кликов ----------

    @Override
    public void clicked(int slotId, int button, ClickType clickType, Player player) {
        if (slotId >= 0 && slotId < SIZE) {
            // Клики по кнопкам-предметам: действие, но никакого перемещения предметов
            if (clickType == ClickType.PICKUP) {
                GuiController.click(this, slotId, button);
            }
            return;
        }
        // Shift-клик не переносит предметы в/из меню
        if (clickType == ClickType.QUICK_MOVE) {
            return;
        }
        super.clicked(slotId, button, clickType, player);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        return true; // меню работает в любой точке мира
    }

    @Override
    public boolean canDragTo(Slot slot) {
        return !guiSlots.contains(slot) && super.canDragTo(slot);
    }

    @Override
    public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) {
        return !guiSlots.contains(slot) && super.canTakeItemForPickAll(stack, slot);
    }
}
