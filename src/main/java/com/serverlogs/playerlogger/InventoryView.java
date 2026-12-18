package com.serverlogs.playerlogger;

import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;

/**
 * Shows a player's inventory or ender chest in a normal chest window.
 * It is a read-only snapshot: items in the window cannot be taken or moved.
 * Works with the vanilla client: players don't need the mod.
 */
public final class InventoryView {
    private InventoryView() {}

    /** 9x5 window layout: 3 rows of main inventory, the hotbar row, a row with armor and offhand. */
    public static void showInventory(CommandSourceStack src, ServerPlayer target) {
        Inventory inv = target.getInventory();
        SimpleContainer view = new SimpleContainer(45);
        for (int i = 9; i < 36; i++) view.setItem(i - 9, inv.getItem(i).copy()); // main inventory
        for (int i = 0; i < 9; i++) view.setItem(27 + i, inv.getItem(i).copy());  // hotbar
        view.setItem(36, inv.getItem(39).copy()); // helmet
        view.setItem(37, inv.getItem(38).copy()); // chestplate
        view.setItem(38, inv.getItem(37).copy()); // leggings
        view.setItem(39, inv.getItem(36).copy()); // boots
        view.setItem(41, inv.getItem(40).copy()); // offhand
        open(src, target, view, 5, Msg.t("Inventory of ", "Инвентарь ") + target.getScoreboardName()
                + Msg.t(" (armor and offhand at the bottom)", " (броня, 2-я рука внизу)"));
    }

    public static void showEnderChest(CommandSourceStack src, ServerPlayer target) {
        Container ender = target.getEnderChestInventory();
        SimpleContainer view = new SimpleContainer(27);
        for (int i = 0; i < Math.min(27, ender.getContainerSize()); i++) view.setItem(i, ender.getItem(i).copy());
        open(src, target, view, 3, Msg.t("Ender chest of ", "Эндер-сундук ") + target.getScoreboardName());
    }

    private static void open(CommandSourceStack src, ServerPlayer target, SimpleContainer view, int rows, String title) {
        if (src.getEntity() instanceof ServerPlayer viewer) {
            MenuType<?> type = rows == 3 ? MenuType.GENERIC_9x3 : MenuType.GENERIC_9x5;
            viewer.openMenu(new SimpleMenuProvider(
                    (id, playerInv, p) -> new ReadOnlyMenu(type, id, playerInv, view, rows),
                    Component.literal(title)));
        } else {
            // the server console cannot open a window, so print a list
            printList(src, view, title);
        }
    }

    private static void printList(CommandSourceStack src, SimpleContainer view, String title) {
        src.sendSuccess(() -> Component.literal("=== " + title + " ===").withStyle(ChatFormatting.GOLD), false);
        boolean any = false;
        for (int i = 0; i < view.getContainerSize(); i++) {
            ItemStack s = view.getItem(i);
            if (s.isEmpty()) continue;
            any = true;
            String line = s.getCount() + " x " + s.getHoverName().getString()
                    + " (" + BuiltInRegistries.ITEM.getKey(s.getItem()) + ")";
            src.sendSuccess(() -> Component.literal(line), false);
        }
        if (!any) src.sendSuccess(() -> Component.literal(Msg.t("empty", "пусто")).withStyle(ChatFormatting.GRAY), false);
    }

    /** Chest window where nothing can be taken or put in. */
    private static final class ReadOnlyMenu extends ChestMenu {
        ReadOnlyMenu(MenuType<?> type, int id, Inventory playerInv, Container view, int rows) {
            super(type, id, playerInv, view, rows);
        }

        @Override
        public void clicked(int slot, int button, ContainerInput input, Player player) {
            // ignore all clicks: the server re-sends the correct contents to the client
        }

        @Override
        public ItemStack quickMoveStack(Player player, int slot) {
            return ItemStack.EMPTY;
        }

        @Override
        public boolean stillValid(Player player) {
            return true;
        }
    }
}
