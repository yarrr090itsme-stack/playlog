package com.serverlogs.playerlogger;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Что игрок взял из контейнера и что положил.
 * Когда игрок открывает контейнер (после клика по нему), запоминаем его содержимое,
 * а когда окно закрывается — сравниваем и пишем разницу в chests.log.
 */
public final class ContainerTracker {
    private record Pending(String where, int tick) {}

    private record Session(AbstractContainerMenu menu, String where, List<ItemStack> before) {}

    private static final Map<UUID, Pending> pending = new HashMap<>();
    private static final Map<UUID, Session> sessions = new HashMap<>();

    private ContainerTracker() {}

    /** Игрок кликнул по контейнеру — окно, если откроется, относится к нему. */
    static void clicked(Player player, String where, int tick) {
        pending.put(player.getUUID(), new Pending(where, tick));
    }

    static void tick(MinecraftServer server) {
        int now = server.getTickCount();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            UUID id = p.getUUID();
            AbstractContainerMenu menu = p.containerMenu;
            Session s = sessions.get(id);
            if (s != null && s.menu() != menu) {
                sessions.remove(id);
                finish(p, s);
                s = null;
            }
            if (s == null && menu != p.inventoryMenu) {
                Pending pd = pending.remove(id);
                if (pd != null && now - pd.tick() <= 10) {
                    sessions.put(id, new Session(menu, pd.where(), snapshot(menu, p)));
                }
            }
        }
    }

    static void onDisconnect(ServerPlayer p) {
        pending.remove(p.getUUID());
        Session s = sessions.remove(p.getUUID());
        if (s != null) finish(p, s);
    }

    static void clear() {
        pending.clear();
        sessions.clear();
    }

    // ---------- сравнение ----------

    /** Копии предметов из слотов контейнера (без слотов инвентаря самого игрока). */
    private static List<ItemStack> snapshot(AbstractContainerMenu menu, Player p) {
        List<ItemStack> items = new ArrayList<>();
        for (Slot slot : menu.slots) {
            if (slot.container == p.getInventory()) continue;
            ItemStack st = slot.getItem();
            if (!st.isEmpty()) items.add(st.copy());
        }
        return items;
    }

    private static void finish(Player p, Session s) {
        List<ItemStack> after = snapshot(s.menu(), p);
        List<ItemStack> kinds = new ArrayList<>();
        List<Integer> diff = new ArrayList<>();
        count(after, kinds, diff, 1);
        count(s.before(), kinds, diff, -1);

        List<String> taken = new ArrayList<>();
        List<String> put = new ArrayList<>();
        for (int i = 0; i < kinds.size(); i++) {
            int d = diff.get(i);
            if (d < 0) taken.add(describe(kinds.get(i), -d));
            else if (d > 0) put.add(describe(kinds.get(i), d));
        }
        // where = «Сундук» — 10 64 -5, Обычный мир
        String name = p.getScoreboardName();
        int dash = s.where().indexOf(" — ");
        String what = dash < 0 ? s.where() : s.where().substring(0, dash);
        String place = dash < 0 ? "" : s.where().substring(dash);
        if (!taken.isEmpty()) {
            PlayerLogger.logLine(LogStore.CHESTS, name + Msg.t(" took from ", " взял из ") + what + ": " + String.join(", ", taken) + place);
        }
        if (!put.isEmpty()) {
            PlayerLogger.logLine(LogStore.CHESTS, name + Msg.t(" put into ", " положил в ") + what + ": " + String.join(", ", put) + place);
        }
    }

    /** «32 Алмаз, 5 Железный слиток» — одинаковые предметы складываются. */
    static String itemsText(List<ItemStack> stacks) {
        List<ItemStack> kinds = new ArrayList<>();
        List<Integer> counts = new ArrayList<>();
        count(stacks, kinds, counts, 1);
        List<String> parts = new ArrayList<>();
        for (int i = 0; i < kinds.size(); i++) parts.add(describe(kinds.get(i), counts.get(i)));
        return String.join(", ", parts);
    }

    private static void count(List<ItemStack> stacks, List<ItemStack> kinds, List<Integer> diff, int sign) {
        outer:
        for (ItemStack st : stacks) {
            for (int i = 0; i < kinds.size(); i++) {
                if (ItemStack.isSameItemSameComponents(kinds.get(i), st)) {
                    diff.set(i, diff.get(i) + sign * st.getCount());
                    continue outer;
                }
            }
            kinds.add(st);
            diff.add(sign * st.getCount());
        }
    }

    private static String describe(ItemStack st, int count) {
        return count + " " + Names.item(st);
    }
}
