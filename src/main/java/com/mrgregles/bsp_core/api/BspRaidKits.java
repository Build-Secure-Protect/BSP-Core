package com.mrgregles.bsp_core.api;

import com.mrgregles.bsp_core.raid.RaidGear;
import com.mrgregles.bsp_core.raid.RaidKit;
import com.mrgregles.bsp_core.raid.RaidKitGuard;
import com.mrgregles.bsp_core.raid.RaidKits;
import com.mrgregles.bsp_core.raid.RaidMark;
import com.mrgregles.bsp_core.raid.RaidPack;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Raid kits and extraction packs for an arena mod's extraction raids (BSP Region Guard request RG-C18). Players buy one raid kit (the
 * items they take in) and one extraction pack (how many stacks they may get out) at a Raid Kit Shop; both wait for their next raid on
 * any arena and follow them across the network. The arena mod reads the waiting gear ({@link #waiting}), uses it up at the raid's
 * start ({@link #take}), puts it back when a raider could not be brought in ({@link #putBack}), and removes the kit's gear at every
 * exit ({@link #removeKitItems}). Every stack {@link #take} hands out carries the KIT mark, tag key {@link #MARK_TAG}; BSP-Core's own
 * sinks refuse marked stacks, and BSP-Core itself removes them whenever the player leaves a server and at every login.
 *
 * <p>Server thread only, except {@link #isKitItem}, which reads the stack's tag only and is safe on the client.
 * {@link #take} and {@link #removeKitItems} need no connection and are safe inside {@code PlayerLoggedOutEvent}. Gate new calls on
 * {@link #VERSION}.
 */
public final class BspRaidKits {
    private BspRaidKits() {}

    /** 1: waiting, take, putBack, isKitItem, removeKitItems, kits, packs, and {@code RaidKitEvent.Bought}/{@code Cancelled}. */
    public static final int VERSION = 1;

    /** The KIT mark's key in a stack's tag: {@code BspRaidKit: {kit: "<raid kit id>"}}. */
    public static final String MARK_TAG = RaidMark.TAG;

    /**
     * A player's waiting gear. {@code kitId}/{@code kitName} are "" and {@code kitItems} empty without a kit; {@code packId}/{@code
     * packName} are "" and {@code packSlots} 0 without a pack. {@code kitItems} are copies, without the mark (they are handed out
     * marked by {@link #take}). {@code packSlots} is 14 to 64 as the pack was bought.
     */
    public record Loadout(String kitId, String kitName, List<ItemStack> kitItems, String packId, String packName, int packSlots) {
        public boolean hasKit() {
            return !kitId.isEmpty();
        }

        public boolean hasPack() {
            return !packId.isEmpty();
        }
    }

    /**
     * What {@link #take} used up. {@code markedItems} are fresh copies carrying the KIT mark, for the raid to hand out. {@code receipt}
     * is the waiting gear as it was: pass the whole record to {@link #putBack} unchanged. {@link #EMPTY} when nothing waited.
     */
    public record Taken(String kitId, String kitName, List<ItemStack> markedItems, String packId, String packName, int packSlots, CompoundTag receipt) {
        public static final Taken EMPTY = new Taken("", "", List.of(), "", "", 0, new CompoundTag());

        public boolean isEmpty() {
            return kitId.isEmpty() && packId.isEmpty();
        }
    }

    /** A raid kit as the admin set it. {@code currency} is {@code "pieces"} (the bank) or {@code "coins"} (copper-coin units). */
    public record RaidKitInfo(String id, String name, String description, ItemStack icon, List<ItemStack> items, long price, String currency, boolean enabled) {}

    /** An extraction pack as the admin set it: {@code slots} 14 to 64, the price in pieces. */
    public record PackInfo(String id, String name, int slots, long price, boolean enabled) {}

    /**
     * The player's waiting gear, from memory (cheap enough to ask every second). Empty when nothing waits, and also while their row is
     * still being read from the network just after they joined.
     */
    public static Optional<Loadout> waiting(ServerPlayer player) {
        RaidGear g = RaidKits.waiting(player.server, player.getUUID());
        if (g == null) {
            return Optional.empty();
        }
        return Optional.of(new Loadout(g.kitId, g.kitName, List.copyOf(g.kitCopies()), g.packId, g.packName, g.hasPack() ? g.packSlots : 0));
    }

    /**
     * Uses up the player's waiting kit and pack together, all or nothing, and returns them: the kit's items as fresh marked copies,
     * the pack's slots. {@link Taken#EMPTY} when nothing waits (or the player's row is not known yet). Nothing is paid back.
     */
    public static Taken take(ServerPlayer player) {
        RaidKits.Taken t = RaidKits.take(player);
        if (t == null) {
            return Taken.EMPTY;
        }
        RaidGear g = t.gear();
        return new Taken(g.kitId, g.kitName, List.copyOf(t.marked()), g.packId, g.packName, g.hasPack() ? g.packSlots : 0, g.save());
    }

    /**
     * Returns what {@link #take} used up to the player's waiting gear, unchanged; works for a player who is not on this server. A kit or
     * pack the player bought again meanwhile stays, and the one coming back is paid back instead. An empty {@code taken} does nothing.
     */
    public static void putBack(MinecraftServer server, UUID player, Taken taken) {
        if (taken == null || taken.isEmpty()) {
            return;
        }
        RaidKits.putBack(server, player, RaidGear.load(taken.receipt()));
    }

    /** True for a stack carrying the KIT mark, or holding one in its tag (a shulker box, a bundle). Safe on the client. */
    public static boolean isKitItem(ItemStack stack) {
        return RaidMark.isKitItem(stack);
    }

    /**
     * Removes every marked stack from the player, with no refund: inventory, armour, offhand, cursor, the 2x2 crafting grid, the ender
     * chest and Curios (the Holo Grid's inventory is the player's own). Returns how many stacks went.
     */
    public static int removeKitItems(ServerPlayer player) {
        return RaidKitGuard.removeKitItems(player);
    }

    /** Every raid kit, switched off ones included (read only). */
    public static List<RaidKitInfo> kits(MinecraftServer server) {
        List<RaidKitInfo> out = new ArrayList<>();
        for (RaidKit k : RaidKits.kits(server)) {
            out.add(new RaidKitInfo(k.id, k.name, k.description, k.iconOrFirst().copy(), List.copyOf(k.copies()), k.price, k.coins ? "coins" : "pieces", k.enabled));
        }
        return out;
    }

    /** Every extraction pack, fewest slots first, switched off ones included (read only). */
    public static List<PackInfo> packs(MinecraftServer server) {
        List<PackInfo> out = new ArrayList<>();
        for (RaidPack p : RaidKits.packs(server)) {
            out.add(new PackInfo(p.id, p.name, p.slots, p.price, p.enabled));
        }
        return out;
    }

    /** The stacks a raider gets out without a pack, as BSP-Core's config ({@code raidKits.baseSlots}) and the shop show it. */
    public static int baseSlots() {
        return RaidKits.baseSlots();
    }
}
