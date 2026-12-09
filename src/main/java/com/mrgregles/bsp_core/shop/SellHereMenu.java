package com.mrgregles.bsp_core.shop;

import com.mrgregles.bsp_core.bank.Bank;
import com.mrgregles.bsp_core.registry.ModMenus;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.items.SlotItemHandler;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * "Sell here": a 14-slot grid the player drops items into. Closing it, or the Sell now key, sells
 * every full lot the shop buys at its sell prices, up to each card's sell limit (a rotating shop
 * buys only what is on show), and hands everything else back. Each card's sale is its own line in
 * the bank log.
 */
public class SellHereMenu extends AbstractContainerMenu {
    public static final int GRID = 14, WIDTH = 300, SLOT_X = 24, SLOT_Y = 40, INV_X = 24, INV_Y = 132, HEIGHT = INV_Y + 82;
    public final String shopId;
    @Nullable
    public final BlockPos at;
    public final boolean remote;
    @Nullable
    public final OpenHours hours;
    /** The grid takes anything but a Shatter Totem (no shop buys one, and a totem must never wait in a box when its holder logs out). */
    public final ItemStackHandler grid = new ItemStackHandler(GRID) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return !com.mrgregles.bsp_core.totem.TotemInventories.isTotem(stack) && !com.mrgregles.bsp_core.raid.RaidMark.isKitItem(stack);
        }
    };
    /** Client: the total the grid would fetch, kept up to date by the server. */
    public long total;
    public int lots;
    /** After a sale: true when a sell limit kept some full lots back. */
    public boolean capped;
    public String name = "";
    private final java.util.UUID player;
    /** The player using the box, for the cards' requirements. */
    private final Player user;

    public SellHereMenu(int id, Inventory inv, String shopId, @Nullable BlockPos at, boolean remote, @Nullable OpenHours hours) {
        super(ModMenus.SELL_HERE.get(), id);
        this.shopId = shopId;
        this.at = at;
        this.remote = remote;
        this.hours = hours;
        this.player = inv.player.getUUID();
        this.user = inv.player;
        for (int i = 0; i < GRID; i++) {
            addSlot(new SlotItemHandler(grid, i, SLOT_X + 1 + (i % 7) * 18, SLOT_Y + 1 + (i / 7) * 18));
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inv, col + row * 9 + 9, INV_X + 1 + col * 18, INV_Y + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inv, col, INV_X + 1 + col * 18, INV_Y + 58));
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem(), original = stack.copy();
        if (index < GRID ? !moveItemStackTo(stack, GRID, slots.size(), true) : !moveItemStackTo(stack, 0, GRID, false)) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            slot.set(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        return original;
    }

    @Override
    public boolean stillValid(Player player) {
        return at == null || player.distanceToSqr(at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5) < 64;
    }

    /** What the grid would fetch now: {lots, pieces}; coin-priced items are not sold here, and each card counts only up to its sell limit. */
    public long[] quote(MinecraftServer server, Shop shop, long now) {
        long lots = 0, pieces = 0;
        Map<Integer, Integer> room = new HashMap<>();
        List<Integer> shown = shown(server, shop, now);
        for (int i = 0; i < GRID; i++) {
            ItemStack s = grid.getStackInSlot(i);
            int index = s.isEmpty() ? -1 : match(shop, s, shown, user);
            if (index >= 0) {
                int n = take(server, shop, index, s.getCount() / shop.item(index).stack.getCount(), room, now);
                lots += n;
                pieces += n * Shops.price(shop, shop.item(index), false, now);
            }
        }
        return new long[]{lots, pieces};
    }

    /** The cards this shop buys from now: a rotating shop's draw, or null for every card. */
    @Nullable
    private static List<Integer> shown(MinecraftServer server, Shop shop, long now) {
        return shop.kind == Shop.Kind.ROTATING ? Shops.visible(server, shop, now) : null;
    }

    /** How many of {@code want} lots card {@code index} still takes, counting what earlier slots of the grid used. */
    private int take(MinecraftServer server, Shop shop, int index, int want, Map<Integer, Integer> room, long now) {
        int left = room.computeIfAbsent(index, k -> Shops.sellLeft(server, shop, k, player, now));
        int n = left < 0 ? want : Math.min(want, left);
        if (left >= 0) {
            room.put(index, left - n);
        }
        return n;
    }

    /** The index of the card this stack sells to, or -1. */
    private static int match(Shop shop, ItemStack s, @Nullable List<Integer> shown, Player user) {
        if (shop.buyOnly || com.mrgregles.bsp_core.compat.InventorySyncPlaceholders.is(s)) { // a placeholder is handed back
            return -1;
        }
        List<ShopItem> all = shop.all();
        for (int i = 0; i < all.size(); i++) { // exact cards first, then those that match by item (Shops.sells keeps that order too)
            ShopItem it = all.get(i);
            if (!it.matchItem && it.sellable() && it.currency < 0 && (shown == null || shown.contains(i)) && Shops.sells(shop, i, s) && Shops.lock(shop, i, user) == null) {
                return i;
            }
        }
        for (int i = 0; i < all.size(); i++) {
            ShopItem it = all.get(i);
            if (it.matchItem && it.sellable() && it.currency < 0 && (shown == null || shown.contains(i)) && Shops.sells(shop, i, s) && Shops.lock(shop, i, user) == null) {
                return i;
            }
        }
        return -1;
    }

    /** Sells the grid's full lots up to the sell limits and hands the rest back (see the two-argument form). */
    public void sellAll(ServerPlayer player) {
        sellAll(player, () -> {});
    }

    /**
     * Sells the grid's full lots up to the sell limits and hands the rest back, then runs {@code done}.
     * On a server alone the pieces are paid at once, one bank credit a card. On a network (counts held in
     * the database) everything goes back to the inventory first and each card's lots are then sold
     * from it as a Sell would, so nothing waits in the grid for the database's answer.
     */
    public void sellAll(ServerPlayer player, Runnable done) {
        Shop shop = Shops.ledger(player.server).shop(shopId);
        long now = Shops.now();
        if (shop != null && Shops.sharedCounts()) {
            sellThroughInventory(player, shop, now, done);
            return;
        }
        long paid = 0;
        int lots = 0;
        boolean held = false;
        Map<Integer, long[]> perCard = new java.util.LinkedHashMap<>(); // index -> {items, pieces}: one bank line a card, for the shop report
        if (shop != null && !Shops.off(player.server, shop) && (hours == null || hours.isOpen(player.level()))) {
            Map<Integer, Integer> room = new HashMap<>();
            List<Integer> shown = shown(player.server, shop, now);
            for (int i = 0; i < GRID; i++) {
                ItemStack s = grid.getStackInSlot(i);
                int index = s.isEmpty() ? -1 : match(shop, s, shown, user);
                if (index < 0) {
                    continue;
                }
                ShopItem it = shop.item(index);
                int want = s.getCount() / it.stack.getCount();
                int n = take(player.server, shop, index, want, room, now);
                held |= n < want;
                if (n <= 0) {
                    continue;
                }
                s.shrink(n * it.stack.getCount());
                grid.setStackInSlot(i, s);
                Shops.hold(player.server, shop, index, player.getUUID(), true, n, now, got -> {}); // this server's counts: taken at once
                paid += n * Shops.price(shop, it, false, now);
                lots += n;
                long[] c = perCard.computeIfAbsent(index, k -> new long[2]);
                c[0] += (long) n * it.stack.getCount();
                c[1] += n * Shops.price(shop, it, false, now);
            }
        }
        for (int i = 0; i < GRID; i++) {
            ItemStack s = grid.getStackInSlot(i);
            if (!s.isEmpty()) {
                if (!player.getInventory().add(s)) {
                    player.drop(s, false);
                }
                grid.setStackInSlot(i, ItemStack.EMPTY);
            }
        }
        if (shop != null) {
            for (var e : perCard.entrySet()) {
                ShopItem it = shop.item(e.getKey());
                if (e.getValue()[1] > 0) {
                    Bank.give(player.server, player.getUUID(), e.getValue()[1], com.mrgregles.bsp_core.bank.BankTransaction.Type.SOLD, shop.name,
                            e.getValue()[0] + " " + it.stack.getHoverName().getString(), shop.id, Shops.itemId(it), r -> {});
                }
            }
        }
        this.lots = lots;
        this.total = paid;
        this.capped = held;
        done.run();
    }

    private void sellThroughInventory(ServerPlayer player, Shop shop, long now, Runnable done) {
        Map<Integer, Integer> wanted = new java.util.LinkedHashMap<>();
        boolean open = !Shops.off(player.server, shop) && (hours == null || hours.isOpen(player.level()));
        List<Integer> shown = shown(player.server, shop, now);
        for (int i = 0; i < GRID; i++) {
            ItemStack s = grid.getStackInSlot(i);
            int index = s.isEmpty() || !open ? -1 : match(shop, s, shown, user);
            if (index >= 0) {
                wanted.merge(index, s.getCount() / shop.item(index).stack.getCount(), Integer::sum);
            }
            if (!s.isEmpty()) {
                if (!player.getInventory().add(s)) {
                    player.drop(s, false);
                }
                grid.setStackInSlot(i, ItemStack.EMPTY);
            }
        }
        this.lots = 0;
        this.total = 0;
        this.capped = false;
        sellNext(player, shop, List.copyOf(wanted.entrySet()), 0, done);
    }

    private void sellNext(ServerPlayer player, Shop shop, List<Map.Entry<Integer, Integer>> cards, int at, Runnable done) {
        if (at >= cards.size()) {
            done.run();
            return;
        }
        var card = cards.get(at);
        if (card.getValue() <= 0) {
            sellNext(player, shop, cards, at + 1, done);
            return;
        }
        Shops.sell(player.server, player, shop, card.getKey(), card.getValue(), false, o -> {
            if (o.ok()) {
                lots += o.lots();
                total += o.amount();
            }
            capped |= o.key().equals("sold_capped") || o.key().equals("sell_full") || o.key().equals("counts_unreachable");
            sellNext(player, shop, cards, o.key().equals("gone") ? cards.size() : at + 1, done); // they left: no more cards
        });
    }

    /**
     * The player is logging out (or changing server) with the box open. Minecraft saves them before it
     * closes the box, so the box is settled now, before the save: alone, it sells as closing would; on a
     * network, where a sale waits for the database, everything goes back to the inventory unsold.
     */
    public void leaving(ServerPlayer player) {
        Shop shop = Shops.ledger(player.server).shop(shopId);
        if (shop != null && !Shops.sharedCounts()) {
            sellAll(player);
            return;
        }
        for (int i = 0; i < GRID; i++) {
            ItemStack s = grid.getStackInSlot(i);
            if (!s.isEmpty()) {
                if (!player.getInventory().add(s)) {
                    player.drop(s, false);
                }
                grid.setStackInSlot(i, ItemStack.EMPTY);
            }
        }
    }

    /** True when this box's shop is off now, or gone: closing it hands every item back. */
    public boolean closedForChanges(MinecraftServer server) {
        Shop shop = Shops.ledger(server).shop(shopId);
        return shop == null || Shops.off(server, shop);
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        if (player instanceof ServerPlayer sp) {
            sellAll(sp, () -> {
                if (lots > 0) {
                    sp.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.bsp_core.shop.sold_all", lots, Bank.format(total), Bank.format(Bank.pieces(sp.server, sp.getUUID()))).withStyle(net.minecraft.ChatFormatting.GOLD), false);
                }
                if (capped) {
                    sp.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.bsp_core.shop.sell_here_capped").withStyle(net.minecraft.ChatFormatting.YELLOW), false);
                }
            });
        }
    }
}
