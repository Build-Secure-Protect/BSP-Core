package com.mrgregles.bsp_core.raid;

import com.mrgregles.bsp_core.BSPConfig;
import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.api.BspBank;
import com.mrgregles.bsp_core.api.BspCoins;
import com.mrgregles.bsp_core.api.event.RaidKitEvent;
import com.mrgregles.bsp_core.registry.ModItems;
import com.mrgregles.bsp_core.storage.NetworkStorage;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.MinecraftForge;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

/**
 * The rules of raid kits and extraction packs (Region Guard request RG-C18): the admin's lists, buying, replacing and cancelling with
 * refunds, handing the gear to a raid ({@link #take}) and back ({@link #putBack}), and the logins and resets. Each player has at most
 * one raid kit and one pack waiting; buying another replaces the waiting one and pays it back in full; CANCEL pays back in full.
 * Pieces go through the bank (works offline); coins come from and go back into the inventory, and coins owed to a player who is
 * away are handed over at their next login on any server. Server thread only.
 */
public final class RaidKits {
    private RaidKits() {}

    /** The most raid kits and packs the lists hold (the shop's packet stays well under the game's limit). */
    public static final int MAX_KITS = 48, MAX_PACKS = 24;

    /** The bank's log names purchases and refunds as from or to this. */
    static final String SHOP = "Raid Kit Shop";

    /** The clock buys and saves are stamped with (GameTests swap it). */
    public static LongSupplier clock = System::currentTimeMillis;

    /** What an action came to: ok, a key ({@code message.bsp_core.raid.<key>}) and its message. */
    public record Outcome(boolean ok, String key, @Nullable Component message) {
        static Outcome done(String key, Object... args) {
            return new Outcome(true, key, Component.translatable("message.bsp_core.raid." + key, args).withStyle(ChatFormatting.GREEN));
        }

        static Outcome fail(String key, Object... args) {
            return new Outcome(false, key, Component.translatable("message.bsp_core.raid." + key, args).withStyle(ChatFormatting.RED));
        }
    }

    public static boolean enabled() {
        return BSPConfig.getOr(BSPConfig.RAID_KITS_ENABLED, true);
    }

    /** The stacks a raider gets out without a pack, as the shop shows it: the network's number set by staff, else this server's config. */
    public static int baseSlots() {
        MinecraftServer server = net.minecraftforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server != null && server.isSameThread()) {
            int set = RaidLedger.get(server).baseSlots();
            if (set >= 0) {
                return set;
            }
        }
        return configBaseSlots();
    }

    /** This server's config number for the base slots ({@code raidKits.baseSlots}). */
    public static int configBaseSlots() {
        return BSPConfig.getOr(BSPConfig.RAID_KITS_BASE_SLOTS, 13);
    }

    static long now() {
        return clock.getAsLong();
    }

    // ------------------------------------------------------------------ the lists

    public static List<RaidKit> kits(MinecraftServer server) {
        return new ArrayList<>(RaidLedger.get(server).kits());
    }

    public static List<RaidPack> packs(MinecraftServer server) {
        List<RaidPack> out = new ArrayList<>(RaidLedger.get(server).packs());
        out.sort(java.util.Comparator.comparingInt((RaidPack p) -> p.slots).thenComparing(p -> p.id));
        return out;
    }

    @Nullable
    public static RaidKit kit(MinecraftServer server, String id) {
        return RaidLedger.get(server).kit(id);
    }

    @Nullable
    public static RaidPack pack(MinecraftServer server, String id) {
        return RaidLedger.get(server).pack(id);
    }

    /** The message key of what is wrong with one of a raid kit's items, or null when it may be in one. */
    @Nullable
    static String itemProblem(ItemStack s) {
        if (s.isEmpty()) {
            return "empty_item";
        }
        if (RaidMark.isKitItem(s)) {
            return "marked_item"; // gear handed out by a raid kit never makes another kit
        }
        // money and keys of BSP-Core never go into a raid: Shatter Coins (their stamps ride on them), store credit, totems
        if (s.getItem() instanceof com.mrgregles.bsp_core.coin.ShatterCoinItem || s.is(ModItems.STORE_CREDIT.get()) || s.is(ModItems.SHATTER_TOTEM.get())
                || s.is(ModItems.DECOY_TOTEM.get()) || s.is(ModItems.TOTEM_CORE.get())) {
            return "money_item";
        }
        if (s.hasTag()) {
            String t = s.getTag().toString();
            if (t.contains("_shatter_coin") || t.contains("bsp_core:store_credit") || t.contains("bsp_core:shatter_totem") || t.contains("bsp_core:decoy_totem")
                    || t.contains("bsp_core:totem_core")) {
                return "money_item";
            }
        }
        // the rules of normal kits (InventorySync placeholders and the like)
        com.mrgregles.bsp_core.kit.Kit probe = new com.mrgregles.bsp_core.kit.Kit("probe", "probe", 0);
        probe.items.add(s);
        return com.mrgregles.bsp_core.kit.Kits.badItem(probe) >= 0 || com.mrgregles.bsp_core.compat.InventorySyncPlaceholders.is(s) ? "bad_item" : null;
    }

    /** True when the stack may not be in a raid kit (the item rules of {@link #check}). */
    public static boolean itemRefused(ItemStack s) {
        return itemProblem(s) != null;
    }

    /** Null when the raid kit may be saved, otherwise why not. */
    @Nullable
    public static Outcome check(RaidKit kit) {
        if (!RaidKit.ID.matcher(kit.id).matches()) {
            return Outcome.fail("bad_id");
        }
        String name = kit.name.trim();
        if (name.isEmpty() || name.length() > RaidKit.NAME_MAX) {
            return Outcome.fail("bad_name", RaidKit.NAME_MAX);
        }
        if (kit.description.length() > RaidKit.DESCRIPTION_MAX) {
            return Outcome.fail("bad_description", RaidKit.DESCRIPTION_MAX);
        }
        if (kit.items.isEmpty() && kit.enabled) {
            return Outcome.fail("no_items"); // a switched-off kit may wait empty while staff fill it
        }
        int max = com.mrgregles.bsp_core.kit.Kits.maxItems();
        if (kit.items.size() > max) {
            return Outcome.fail("too_many_items", max);
        }
        for (ItemStack s : kit.items) {
            String why = itemProblem(s);
            if (why != null) {
                return Outcome.fail(why, s.getHoverName());
            }
        }
        if (!kit.icon.isEmpty() && itemProblem(kit.icon) != null) {
            return Outcome.fail("bad_icon");
        }
        if (kit.price < 0 || (kit.coins && kit.price > Integer.MAX_VALUE)) {
            return Outcome.fail("bad_price");
        }
        int size = kit.save().toString().length();
        if (size > 30_000) {
            return Outcome.fail("too_big");
        }
        return null;
    }

    @Nullable
    public static Outcome check(RaidPack pack) {
        if (!RaidKit.ID.matcher(pack.id).matches()) {
            return Outcome.fail("bad_id");
        }
        String name = pack.name.trim();
        if (name.isEmpty() || name.length() > RaidKit.NAME_MAX) {
            return Outcome.fail("bad_name", RaidKit.NAME_MAX);
        }
        if (pack.slots < RaidPack.MIN_SLOTS || pack.slots > RaidPack.MAX_SLOTS) {
            return Outcome.fail("bad_slots", RaidPack.MIN_SLOTS, RaidPack.MAX_SLOTS);
        }
        if (pack.price < 0) {
            return Outcome.fail("bad_price");
        }
        return null;
    }

    static long nextStamp(long previous) {
        return Math.max(System.currentTimeMillis(), previous + 1);
    }

    /**
     * Saves a raid kit. A new one must have an id nobody uses; a changed one names the stamp it was read at ({@code kit.edited}) and is
     * refused as {@code stale} when it moved since. Gear already bought keeps the items it was bought with.
     */
    public static Outcome saveKit(MinecraftServer server, RaidKit kit, boolean isNew) {
        return saveKit(server, kit, isNew, "");
    }

    /** As {@link #saveKit(MinecraftServer, RaidKit, boolean)}; {@code by} (the admin or staff member) goes with the change's event. */
    public static Outcome saveKit(MinecraftServer server, RaidKit kit, boolean isNew, String by) {
        RaidLedger ledger = RaidLedger.get(server);
        RaidKit old = ledger.kit(kit.id);
        if (isNew && (old != null || ledger.pack(kit.id) != null)) {
            return Outcome.fail("id_taken", kit.id);
        }
        if (isNew && ledger.kits().size() >= MAX_KITS) {
            return Outcome.fail("too_many_kits", MAX_KITS);
        }
        if (!isNew && (old == null || old.edited != kit.edited)) {
            return Outcome.fail("stale");
        }
        Outcome why = check(kit);
        if (why != null) {
            return why;
        }
        RaidKit save = kit.copy();
        save.name = save.name.trim();
        save.description = save.description.trim();
        save.edited = nextStamp(old == null ? save.edited : Math.max(old.edited, save.edited));
        ledger.putKit(save);
        listsChanged(server);
        posted(new RaidKitEvent.ListChanged(server, RaidKitEvent.Part.KIT, save.id, save.name, old == null ? RaidKitEvent.ListChanged.Change.CREATED
                : RaidKitEvent.ListChanged.Change.EDITED, by, false));
        return Outcome.done("saved", save.name);
    }

    public static Outcome savePack(MinecraftServer server, RaidPack pack, boolean isNew) {
        return savePack(server, pack, isNew, "");
    }

    public static Outcome savePack(MinecraftServer server, RaidPack pack, boolean isNew, String by) {
        RaidLedger ledger = RaidLedger.get(server);
        RaidPack old = ledger.pack(pack.id);
        if (isNew && (old != null || ledger.kit(pack.id) != null)) {
            return Outcome.fail("id_taken", pack.id);
        }
        if (isNew && ledger.packs().size() >= MAX_PACKS) {
            return Outcome.fail("too_many_packs", MAX_PACKS);
        }
        if (!isNew && (old == null || old.edited != pack.edited)) {
            return Outcome.fail("stale");
        }
        Outcome why = check(pack);
        if (why != null) {
            return why;
        }
        RaidPack save = pack.copy();
        save.name = save.name.trim();
        save.edited = nextStamp(old == null ? save.edited : Math.max(old.edited, save.edited));
        ledger.putPack(save);
        listsChanged(server);
        posted(new RaidKitEvent.ListChanged(server, RaidKitEvent.Part.PACK, save.id, save.name, old == null ? RaidKitEvent.ListChanged.Change.CREATED
                : RaidKitEvent.ListChanged.Change.EDITED, by, false));
        return Outcome.done("saved", save.name);
    }

    /** Deletes a raid kit; {@code stamp} below 0 skips the stamp check. Gear already bought waits and is handed out as bought. */
    public static Outcome deleteKit(MinecraftServer server, String id, long stamp) {
        return deleteKit(server, id, stamp, "");
    }

    public static Outcome deleteKit(MinecraftServer server, String id, long stamp, String by) {
        RaidLedger ledger = RaidLedger.get(server);
        RaidKit k = ledger.kit(id);
        if (k == null) {
            return Outcome.fail("no_kit", id);
        }
        if (stamp >= 0 && k.edited != stamp) {
            return Outcome.fail("stale");
        }
        ledger.removeKit(id);
        listsChanged(server);
        posted(new RaidKitEvent.ListChanged(server, RaidKitEvent.Part.KIT, k.id, k.name, RaidKitEvent.ListChanged.Change.DELETED, by, false));
        return Outcome.done("deleted", k.name);
    }

    public static Outcome deletePack(MinecraftServer server, String id, long stamp) {
        return deletePack(server, id, stamp, "");
    }

    public static Outcome deletePack(MinecraftServer server, String id, long stamp, String by) {
        RaidLedger ledger = RaidLedger.get(server);
        RaidPack p = ledger.pack(id);
        if (p == null) {
            return Outcome.fail("no_pack", id);
        }
        if (stamp >= 0 && p.edited != stamp) {
            return Outcome.fail("stale");
        }
        ledger.removePack(id);
        listsChanged(server);
        posted(new RaidKitEvent.ListChanged(server, RaidKitEvent.Part.PACK, p.id, p.name, RaidKitEvent.ListChanged.Change.DELETED, by, false));
        return Outcome.done("deleted", p.name);
    }

    /**
     * Sets the network's base slots ({@code slots} 0 to 64, or -1 to use each server's config again) when the settings still carry
     * {@code stamp}; {@code stale} otherwise. Every server, Region Guard's gates and the shops follow at once.
     */
    public static Outcome setBaseSlots(MinecraftServer server, int slots, long stamp, String by) {
        RaidLedger ledger = RaidLedger.get(server);
        if (ledger.settingsEdited() != stamp) {
            return Outcome.fail("stale");
        }
        if (slots < -1 || slots > 64) {
            return Outcome.fail("bad_value");
        }
        ledger.setBaseSlots(slots, nextStamp(ledger.settingsEdited()));
        listsChanged(server);
        posted(new RaidKitEvent.SettingsChanged(server, by, false));
        return Outcome.done("saved", slots);
    }

    /** Posts a list or settings event; a listener's failure is logged and never undoes the change. */
    private static void posted(net.minecraftforge.eventbus.api.Event event) {
        try {
            MinecraftForge.EVENT_BUS.post(event);
        } catch (RuntimeException e) {
            BSPCore.LOGGER.error("BSP-Core raid kits: a listener of {} failed: {}", event.getClass().getSimpleName(), e.toString());
        }
    }

    /** The lists changed here: the network's copy, the shops' fronts and open shop screens follow. */
    static void listsChanged(MinecraftServer server) {
        NetworkStorage.raidListsWrite(RaidLedger.get(server).listsTag().toString());
        listsApplied(server);
    }

    /** The lists changed (here or on another server): shop fronts and open screens. */
    static void listsApplied(MinecraftServer server) {
        RaidShop.listsChanged(server);
    }

    /** Puts the network's lists in place of this server's (the server thread). */
    public static void applyNetworkLists(MinecraftServer server, String snbt) {
        try {
            CompoundTag t = TagParser.parseTag(snbt);
            RaidLedger ledger = RaidLedger.get(server);
            if (t.equals(ledger.listsTag())) {
                return;
            }
            Map<String, RaidKit> oldKits = new HashMap<>();
            Map<String, RaidPack> oldPacks = new HashMap<>();
            ledger.kits().forEach(k -> oldKits.put(k.id, k));
            ledger.packs().forEach(p -> oldPacks.put(p.id, p));
            int oldBase = ledger.baseSlots();
            long oldSettings = ledger.settingsEdited();
            ledger.applyLists(t);
            listsApplied(server);
            // what changed on another server, for staff tools here
            for (RaidKit k : ledger.kits()) {
                RaidKit was = oldKits.remove(k.id);
                if (was == null || was.edited != k.edited) {
                    posted(new RaidKitEvent.ListChanged(server, RaidKitEvent.Part.KIT, k.id, k.name, was == null ? RaidKitEvent.ListChanged.Change.CREATED
                            : RaidKitEvent.ListChanged.Change.EDITED, "", true));
                }
            }
            oldKits.values().forEach(k -> posted(new RaidKitEvent.ListChanged(server, RaidKitEvent.Part.KIT, k.id, k.name,
                    RaidKitEvent.ListChanged.Change.DELETED, "", true)));
            for (RaidPack p : ledger.packs()) {
                RaidPack was = oldPacks.remove(p.id);
                if (was == null || was.edited != p.edited) {
                    posted(new RaidKitEvent.ListChanged(server, RaidKitEvent.Part.PACK, p.id, p.name, was == null ? RaidKitEvent.ListChanged.Change.CREATED
                            : RaidKitEvent.ListChanged.Change.EDITED, "", true));
                }
            }
            oldPacks.values().forEach(p -> posted(new RaidKitEvent.ListChanged(server, RaidKitEvent.Part.PACK, p.id, p.name,
                    RaidKitEvent.ListChanged.Change.DELETED, "", true)));
            if (oldBase != ledger.baseSlots() || oldSettings != ledger.settingsEdited()) {
                posted(new RaidKitEvent.SettingsChanged(server, "", true));
            }
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException | RuntimeException e) {
            BSPCore.LOGGER.error("BSP-Core raid kits: the network's raid kit lists could not be read: {}", e.toString());
        }
    }

    /** This server's lists as the network keeps them, for a first upload. */
    public static String listsSnbt(MinecraftServer server) {
        return RaidLedger.get(server).listsTag().toString();
    }

    // ------------------------------------------------------------------ a player's waiting gear

    /** Players whose row the network has answered for since their login here (always true without network storage). */
    private static final Set<UUID> LOADED = new HashSet<>();
    /** A count that moves on with every change of a player's gear here, and the mark each player's gear was last changed at. */
    private static long mark;
    private static final Map<UUID, Long> CHANGED_HERE = new HashMap<>();
    /** Purchases and cancels waiting for the bank, by player: one at a time. */
    private static final Map<UUID, Long> BUSY = new HashMap<>();
    private static final long BUSY_MS = 60_000;

    /** Whether the player's waiting gear is known here: without network storage always; on a network once their row was read. */
    public static boolean ready(UUID player) {
        return !NetworkStorage.enabled() && !NetworkStorage.down() || LOADED.contains(player);
    }

    /** The player's waiting gear as known here (a copy), or null when nothing waits or it is not known yet. */
    @Nullable
    public static RaidGear waiting(MinecraftServer server, UUID player) {
        if (!ready(player)) {
            return null;
        }
        RaidGear g = RaidLedger.get(server).gear(player);
        return g == null || !g.hasKit() && !g.hasPack() ? null : g.copy();
    }

    private static RaidGear gearOrNew(MinecraftServer server, UUID player) {
        RaidGear g = RaidLedger.get(server).gear(player);
        return g == null ? new RaidGear() : g.copy();
    }

    /** Stores the player's gear here and on the network, and refreshes their open shop screen. */
    static void store(MinecraftServer server, UUID player, RaidGear gear) {
        RaidLedger.get(server).putGear(player, gear);
        CHANGED_HERE.put(player, ++mark);
        NetworkStorage.raidGearWrite(player, gear.isEmpty() ? null : gear.save().toString(), gear.kitId, gear.packId);
        ServerPlayer online = server.getPlayerList().getPlayer(player);
        if (online != null) {
            RaidShop.refresh(online);
        }
    }

    /** The mark now: a database read started now is older than any change of gear made here after it. */
    public static long mark() {
        return mark;
    }

    /** Applies a player's row read from the network (the server thread); a change made here since the read started is kept. */
    public static void applyNetworkGear(MinecraftServer server, UUID player, @Nullable String snbt, long asked) {
        Long at = CHANGED_HERE.get(player);
        boolean noRow = snbt == null || snbt.isEmpty();
        if (noRow && !NetworkStorage.migratedHere() && RaidLedger.get(server).gear(player) != null) {
            at = Long.MAX_VALUE; // this server's records are not in the database yet: its own copy stands until /bsp storage migrate
        }
        if (at == null || at <= asked) {
            RaidGear g = null;
            if (snbt != null && !snbt.isEmpty()) {
                try {
                    g = RaidGear.load(TagParser.parseTag(snbt));
                } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
                    BSPCore.LOGGER.error("BSP-Core raid kits: the raid gear of {} could not be read: {}", player, e.toString());
                    return;
                }
            }
            RaidLedger.get(server).putGear(player, g);
        }
        ServerPlayer online = server.getPlayerList().getPlayer(player);
        if (online != null) {
            LOADED.add(player);
            payOwedCoins(online);
            RaidShop.refresh(online);
        }
    }

    /** A player joined: on a network their row is read before anything is bought, taken or shown. */
    public static void onLogin(ServerPlayer player) {
        UUID id = player.getUUID();
        LOADED.remove(id);
        if (NetworkStorage.enabled()) {
            NetworkStorage.raidGearRead(player.server, id, mark);
        }
    }

    /** Players here whose row is not read yet (a read that failed): read again. Called every 30 seconds. */
    static void retryReads(MinecraftServer server) {
        if (!NetworkStorage.enabled()) {
            return;
        }
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (!LOADED.contains(p.getUUID())) {
                NetworkStorage.raidGearRead(server, p.getUUID(), mark);
            }
        }
    }

    public static void onLogout(ServerPlayer player) {
        RaidShop.forget(player.getUUID());
        LOADED.remove(player.getUUID());
        BUSY.remove(player.getUUID());
    }

    /** The login settled (the inventory restored): coins owed to the player are handed over. */
    public static void onSettle(ServerPlayer player) {
        payOwedCoins(player);
    }

    private static void payOwedCoins(ServerPlayer player) {
        if (!ready(player.getUUID()) || !com.mrgregles.bsp_core.admin.LoginSettle.canReceive(player) || NetworkStorage.down()) {
            return;
        }
        RaidGear g = RaidLedger.get(player.server).gear(player.getUUID());
        if (g == null || g.owedCoins <= 0 && g.owedPieces <= 0) {
            return;
        }
        long coins = g.owedCoins, pieces = g.owedPieces;
        RaidGear next = g.copy();
        next.owedCoins = 0;
        next.owedPieces = 0;
        store(player.server, player.getUUID(), next);
        if (coins > 0) {
            BspCoins.give(player, (int) Math.min(Integer.MAX_VALUE, coins));
            player.displayClientMessage(Component.translatable("message.bsp_core.raid.owed_coins", coins).withStyle(ChatFormatting.GOLD), false);
        }
        if (pieces > 0) {
            refund(player.server, player.getUUID(), next, pieces, false, "Owed refund"); // a second failure keeps it owed again
        }
    }

    // ------------------------------------------------------------------ paying and paying back

    /** Takes the price: nothing when free, coins from the inventory at once, pieces from the bank ({@code then} on the server thread). */
    private static void pay(ServerPlayer player, long price, boolean coins, String what, Consumer<Boolean> then) {
        if (price <= 0) {
            then.accept(true);
        } else if (coins) {
            then.accept(BspCoins.pay(player, (int) Math.min(Integer.MAX_VALUE, price)));
        } else {
            BspBank.charge(player.server, player.getUUID(), price, SHOP, what, then);
        }
    }

    /**
     * Pays back a price: pieces into the bank (works offline); coins into the inventory of a player here and settled (what doesn't
     * fit drops at their feet), otherwise owed in {@code gear} and handed over at their next login.
     */
    private static void refund(MinecraftServer server, UUID player, RaidGear gear, long price, boolean coins, String what) {
        if (price <= 0) {
            return;
        }
        if (!coins) {
            BspBank.credit(server, player, price, SHOP, what + " (refund)", ok -> {
                if (!ok) {
                    // kept as owed and paid at their next login on any server, as coins are
                    BSPCore.LOGGER.error("BSP-Core raid kits: the refund of {} pieces for {} to {} did not land in the bank; it is owed", price, what, player);
                    RaidGear owe = gearOrNew(server, player);
                    owe.owedPieces += price;
                    store(server, player, owe);
                }
            });
            return;
        }
        ServerPlayer online = server.getPlayerList().getPlayer(player);
        if (online != null && !online.hasDisconnected() && com.mrgregles.bsp_core.admin.LoginSettle.canReceive(online)) {
            BspCoins.give(online, (int) Math.min(Integer.MAX_VALUE, price));
        } else {
            gear.owedCoins += price;
        }
    }

    /** GameTests only: marks the player as in the middle of a purchase, or not. */
    public static void markBusyForTest(UUID player, boolean busy) {
        if (busy) {
            BUSY.put(player, System.currentTimeMillis());
        } else {
            BUSY.remove(player);
        }
    }

    private static boolean busy(UUID player) {
        Long since = BUSY.get(player);
        return since != null && System.currentTimeMillis() - since < BUSY_MS;
    }

    /** Why the player can't buy or cancel now, or null when they can. */
    @Nullable
    private static Outcome cannotTrade(ServerPlayer player) {
        if (!enabled()) {
            return Outcome.fail("off");
        }
        if (NetworkStorage.down()) {
            return Outcome.fail("network");
        }
        if (!ready(player.getUUID())) {
            return Outcome.fail("loading");
        }
        if (busy(player.getUUID())) {
            return Outcome.fail("busy");
        }
        return null;
    }

    static String price(long price, boolean coins) {
        return price <= 0 ? Component.translatable("gui.bsp_core.raid.free").getString() : coins ? price + " in coins" : BspBank.format(price);
    }

    /**
     * Buys raid kit {@code id} for the player's next raid: its price is taken, a kit already waiting is paid back and replaced. The
     * items wait as they are now; an admin's later edits change only later purchases. {@code then} gets the outcome on the server thread.
     */
    public static void buyKit(ServerPlayer player, String id, Consumer<Outcome> then) {
        Outcome no = cannotTrade(player);
        if (no != null) {
            then.accept(no);
            return;
        }
        MinecraftServer server = player.server;
        RaidKit live = kit(server, id);
        if (live == null || !live.enabled) {
            then.accept(Outcome.fail("no_kit", id));
            return;
        }
        RaidGear now = RaidLedger.get(server).gear(player.getUUID());
        if (now != null && now.kitId.equals(id)) {
            then.accept(Outcome.fail("already", live.name));
            return;
        }
        RaidKit k = live.copy();
        UUID uuid = player.getUUID();
        BUSY.put(uuid, System.currentTimeMillis());
        pay(player, k.price, k.coins, k.name, paid -> {
            BUSY.remove(uuid);
            if (!paid) {
                then.accept(k.coins ? Outcome.fail("short_coins", k.name, k.price, BspCoins.worth(player))
                        : Outcome.fail("short_pieces", k.name, BspBank.format(k.price), BspBank.format(BspBank.balance(server, uuid))));
                return;
            }
            if (player.hasDisconnected()) {
                RaidGear back = gearOrNew(server, uuid);
                refund(server, uuid, back, k.price, k.coins, k.name);
                store(server, uuid, back);
                then.accept(Outcome.fail("gone"));
                return;
            }
            RaidGear g = gearOrNew(server, uuid);
            if (g.hasKit()) {
                refund(server, uuid, g, g.kitPrice, g.kitCoins, g.kitName);
            }
            g.setKit(k, now());
            store(server, uuid, g);
            MinecraftForge.EVENT_BUS.post(new RaidKitEvent.Bought(server, uuid, RaidKitEvent.Part.KIT, k.id, k.name));
            then.accept(Outcome.done("bought_kit", k.name, price(k.price, k.coins)));
        });
    }

    /** Buys extraction pack {@code id} (pieces only); a pack already waiting is paid back and replaced. */
    public static void buyPack(ServerPlayer player, String id, Consumer<Outcome> then) {
        Outcome no = cannotTrade(player);
        if (no != null) {
            then.accept(no);
            return;
        }
        MinecraftServer server = player.server;
        RaidPack live = pack(server, id);
        if (live == null || !live.enabled) {
            then.accept(Outcome.fail("no_pack", id));
            return;
        }
        RaidGear now = RaidLedger.get(server).gear(player.getUUID());
        if (now != null && now.packId.equals(id)) {
            then.accept(Outcome.fail("already", live.name));
            return;
        }
        RaidPack p = live.copy();
        UUID uuid = player.getUUID();
        BUSY.put(uuid, System.currentTimeMillis());
        pay(player, p.price, false, p.name, paid -> {
            BUSY.remove(uuid);
            if (!paid) {
                then.accept(Outcome.fail("short_pieces", p.name, BspBank.format(p.price), BspBank.format(BspBank.balance(server, uuid))));
                return;
            }
            if (player.hasDisconnected()) {
                RaidGear back = gearOrNew(server, uuid);
                refund(server, uuid, back, p.price, false, p.name);
                store(server, uuid, back);
                then.accept(Outcome.fail("gone"));
                return;
            }
            RaidGear g = gearOrNew(server, uuid);
            if (g.hasPack()) {
                refund(server, uuid, g, g.packPrice, false, g.packName);
            }
            g.setPack(p, now());
            store(server, uuid, g);
            MinecraftForge.EVENT_BUS.post(new RaidKitEvent.Bought(server, uuid, RaidKitEvent.Part.PACK, p.id, p.name));
            then.accept(Outcome.done("bought_pack", p.name, p.slots, price(p.price, false)));
        });
    }

    /** CANCEL: the waiting raid kit is paid back in full and goes. */
    public static Outcome cancelKit(ServerPlayer player) {
        Outcome no = cannotTrade(player);
        if (no != null) {
            return no;
        }
        MinecraftServer server = player.server;
        RaidGear g = gearOrNew(server, player.getUUID());
        if (!g.hasKit()) {
            return Outcome.fail("nothing");
        }
        String id = g.kitId, name = g.kitName;
        refund(server, player.getUUID(), g, g.kitPrice, g.kitCoins, name);
        g.clearKit();
        store(server, player.getUUID(), g);
        MinecraftForge.EVENT_BUS.post(new RaidKitEvent.Cancelled(server, player.getUUID(), RaidKitEvent.Part.KIT, id, name));
        return Outcome.done("cancelled", name);
    }

    /** CANCEL: the waiting pack is paid back in full and goes. */
    public static Outcome cancelPack(ServerPlayer player) {
        Outcome no = cannotTrade(player);
        if (no != null) {
            return no;
        }
        MinecraftServer server = player.server;
        RaidGear g = gearOrNew(server, player.getUUID());
        if (!g.hasPack()) {
            return Outcome.fail("nothing");
        }
        String id = g.packId, name = g.packName;
        refund(server, player.getUUID(), g, g.packPrice, false, name);
        g.clearPack();
        store(server, player.getUUID(), g);
        MinecraftForge.EVENT_BUS.post(new RaidKitEvent.Cancelled(server, player.getUUID(), RaidKitEvent.Part.PACK, id, name));
        return Outcome.done("cancelled", name);
    }

    // ------------------------------------------------------------------ the raid

    /** What {@link #take} handed over: the waiting gear as it was (to put back unchanged), and fresh marked copies of the kit's items. */
    public record Taken(RaidGear gear, List<ItemStack> marked) {}

    /**
     * Uses up the player's waiting kit and pack together, all or nothing: both leave the waiting gear (coins owed stay), and the kit's
     * items come back as fresh copies carrying the KIT mark. Null when nothing waits or the player's gear is not known here yet. Needs
     * no connection: safe inside {@code PlayerLoggedOutEvent}.
     */
    @Nullable
    public static Taken take(ServerPlayer player) {
        UUID uuid = player.getUUID();
        if (!ready(uuid)) {
            BSPCore.LOGGER.warn("BSP-Core raid kits: the raid gear of {} was asked for before the network answered; nothing was handed out",
                    player.getGameProfile().getName());
            return null;
        }
        MinecraftServer server = player.server;
        RaidGear g = RaidLedger.get(server).gear(uuid);
        if (g == null || !g.hasKit() && !g.hasPack()) {
            return null;
        }
        RaidGear was = g.copy();
        was.owedCoins = 0;
        was.owedPieces = 0;
        List<ItemStack> marked = new ArrayList<>();
        for (ItemStack s : was.kitCopies()) {
            marked.add(RaidMark.mark(s, was.kitId));
        }
        RaidGear left = g.copy();
        left.clearKit();
        left.clearPack();
        store(server, uuid, left);
        return new Taken(was, marked);
    }

    /**
     * Returns gear from {@link #take} to waiting, unchanged. A half the player has bought again since stays as bought, and the half
     * coming back is paid back instead. Works for a player who is not here (their row is written).
     */
    public static void putBack(MinecraftServer server, UUID player, RaidGear back) {
        if (NetworkStorage.enabled() && server.getPlayerList().getPlayer(player) == null) {
            // not here: this server's copy of their gear may be old, so the network's row is read first
            NetworkStorage.raidGearFetch(player, row -> {
                if (row != null) {
                    applyNetworkGear(server, player, row, mark);
                } else {
                    BSPCore.LOGGER.warn("BSP-Core raid kits: putting back the raid gear of {} from this server's copy (the network could not be read)", player);
                }
                putBackNow(server, player, back);
            });
            return;
        }
        putBackNow(server, player, back);
    }

    private static void putBackNow(MinecraftServer server, UUID player, RaidGear back) {
        RaidGear g = gearOrNew(server, player);
        // the same gear back twice (a repeated call) changes nothing and pays nothing
        boolean sameKit = back.hasKit() && g.kitId.equals(back.kitId) && g.kitBoughtMs == back.kitBoughtMs;
        boolean samePack = back.hasPack() && g.packId.equals(back.packId) && g.packBoughtMs == back.packBoughtMs;
        if (back.hasKit() && !sameKit) {
            if (g.hasKit()) {
                refund(server, player, g, back.kitPrice, back.kitCoins, back.kitName);
            } else {
                g.kitId = back.kitId;
                g.kitName = back.kitName;
                g.kitItems.clear();
                g.kitItems.addAll(back.kitCopies());
                g.kitPrice = back.kitPrice;
                g.kitCoins = back.kitCoins;
                g.kitBoughtMs = back.kitBoughtMs;
            }
        }
        if (back.hasPack() && !samePack) {
            if (g.hasPack()) {
                refund(server, player, g, back.packPrice, false, back.packName);
            } else {
                g.packId = back.packId;
                g.packName = back.packName;
                g.packSlots = back.packSlots;
                g.packPrice = back.packPrice;
                g.packBoughtMs = back.packBoughtMs;
            }
        }
        store(server, player, g);
    }

    // ------------------------------------------------------------------ staff (RG-C19)

    /**
     * What a staff action on a player's gear came to. {@code key} is {@code cancelled} or {@code given} when {@code ok}; otherwise
     * {@code nothing}, {@code stale}, {@code no_kit}, {@code no_pack}, {@code no_items}, {@code missing_items}, {@code busy},
     * {@code loading} or {@code network}. {@code boughtMs} is the half's stamp now (0 when none waits); {@code refunded} what was paid
     * back, in coins when {@code refundCoins}.
     */
    public record StaffOutcome(boolean ok, String key, String id, long boughtMs, long refunded, boolean refundCoins) {
        static StaffOutcome no(String key, long boughtMs) {
            return new StaffOutcome(false, key, "", boughtMs, 0, false);
        }
    }

    private static long boughtOf(RaidGear g, boolean kit) {
        return kit ? (g.hasKit() ? g.kitBoughtMs : 0) : (g.hasPack() ? g.packBoughtMs : 0);
    }

    /**
     * Runs {@code then} once the player's gear is known here, with null; or with why not ({@code network}, {@code loading}). A player
     * here is known once their row was read; a player who is not here has the network's row read first (their gear may have changed
     * on another server).
     */
    private static void withGear(MinecraftServer server, UUID player, Consumer<String> then) {
        if (NetworkStorage.down()) {
            then.accept("network");
            return;
        }
        if (server.getPlayerList().getPlayer(player) != null || !NetworkStorage.enabled()) {
            then.accept(ready(player) ? null : "loading");
            return;
        }
        long asked = mark;
        NetworkStorage.raidGearFetch(player, row -> {
            if (row == null) {
                then.accept("network");
                return;
            }
            applyNetworkGear(server, player, row, asked);
            then.accept(null);
        });
    }

    /** Tells a player who is here, settled, what staff did to their gear. */
    private static void tell(MinecraftServer server, UUID player, Component line) {
        ServerPlayer online = server.getPlayerList().getPlayer(player);
        if (online != null && !online.hasDisconnected()) {
            online.displayClientMessage(line, false);
        }
    }

    /**
     * Staff cancel the player's waiting kit or pack when its bought stamp is still {@code boughtMs}: paid back in full with
     * {@code refund} (pieces to the bank, coins to the player here or owed), otherwise nothing paid back. {@code then} on the server thread.
     */
    public static void staffCancel(MinecraftServer server, UUID player, RaidKitEvent.Part part, long boughtMs, boolean refund, String by,
                                   Consumer<StaffOutcome> then) {
        if (busy(player)) {
            then.accept(StaffOutcome.no("busy", 0));
            return;
        }
        boolean kit = part == RaidKitEvent.Part.KIT;
        withGear(server, player, why -> {
            if (why != null) {
                then.accept(StaffOutcome.no(why, 0));
                return;
            }
            RaidGear g = gearOrNew(server, player);
            long at = boughtOf(g, kit);
            if (at == 0) {
                then.accept(StaffOutcome.no("nothing", 0));
                return;
            }
            if (at != boughtMs) {
                then.accept(StaffOutcome.no("stale", at));
                return;
            }
            String id = kit ? g.kitId : g.packId, name = kit ? g.kitName : g.packName;
            long price = kit ? g.kitPrice : g.packPrice;
            boolean coins = kit && g.kitCoins;
            long paid = refund ? Math.max(0, price) : 0;
            if (paid > 0) {
                refund(server, player, g, paid, coins, name);
            }
            if (kit) {
                g.clearKit();
            } else {
                g.clearPack();
            }
            store(server, player, g);
            MinecraftForge.EVENT_BUS.post(new RaidKitEvent.Cancelled(server, player, part, id, name, by));
            tell(server, player, Component.translatable(kit ? "message.bsp_core.raid.staff_cancelled_kit" : "message.bsp_core.raid.staff_cancelled_pack", name)
                    .withStyle(ChatFormatting.GOLD));
            if (paid > 0) {
                tell(server, player, Component.translatable("message.bsp_core.raid.staff_paid_back", name, price(paid, coins)).withStyle(ChatFormatting.GOLD));
            }
            then.accept(new StaffOutcome(true, "cancelled", id, 0, paid, coins && paid > 0));
        });
    }

    /**
     * Staff give the player raid kit or pack {@code id} free, when what waits for them still carries {@code boughtMs} (0: nothing
     * waits). One waiting already is paid back in full and replaced. A switched-off kit or pack may be given; a kit with no items, or
     * with items this server cannot read, may not. The kit's items are copied as they are now. {@code then} on the server thread.
     */
    public static void staffGive(MinecraftServer server, UUID player, RaidKitEvent.Part part, String id, long boughtMs, String by,
                                 Consumer<StaffOutcome> then) {
        boolean kit = part == RaidKitEvent.Part.KIT;
        String why0 = giftProblem(server, kit, id);
        if (why0 != null) {
            then.accept(StaffOutcome.no(why0, 0));
            return;
        }
        if (busy(player)) {
            then.accept(StaffOutcome.no("busy", 0));
            return;
        }
        withGear(server, player, why -> {
            if (why != null) {
                then.accept(StaffOutcome.no(why, 0));
                return;
            }
            String gone = giftProblem(server, kit, id); // the kit may have changed while the row was read
            if (gone != null) {
                then.accept(StaffOutcome.no(gone, 0));
                return;
            }
            RaidGear g = gearOrNew(server, player);
            long at = boughtOf(g, kit);
            if (at != boughtMs) {
                then.accept(StaffOutcome.no("stale", at));
                return;
            }
            long paid = 0;
            boolean coins = false;
            if (at != 0) {
                String oldName = kit ? g.kitName : g.packName;
                paid = Math.max(0, kit ? g.kitPrice : g.packPrice);
                coins = kit && g.kitCoins;
                if (paid > 0) {
                    refund(server, player, g, paid, coins, oldName);
                    tell(server, player, Component.translatable("message.bsp_core.raid.staff_paid_back", oldName, price(paid, coins))
                            .withStyle(ChatFormatting.GOLD));
                }
            }
            long stamp = Math.max(now(), at + 1);
            String name;
            if (kit) {
                RaidKit k = RaidLedger.get(server).kit(id);
                g.setKit(k, stamp);
                g.kitPrice = 0;
                g.kitCoins = false;
                name = k.name;
            } else {
                RaidPack p = RaidLedger.get(server).pack(id);
                g.setPack(p, stamp);
                g.packPrice = 0;
                name = p.name;
            }
            store(server, player, g);
            MinecraftForge.EVENT_BUS.post(new RaidKitEvent.Bought(server, player, part, id, name, by));
            tell(server, player, Component.translatable(kit ? "message.bsp_core.raid.staff_gave_kit" : "message.bsp_core.raid.staff_gave_pack", name)
                    .withStyle(ChatFormatting.GOLD));
            then.accept(new StaffOutcome(true, "given", id, stamp, paid, coins && paid > 0));
        });
    }

    /** Why kit or pack {@code id} can't be given, or null when it can. */
    @Nullable
    private static String giftProblem(MinecraftServer server, boolean kit, String id) {
        if (kit) {
            RaidKit k = id == null ? null : RaidLedger.get(server).kit(id);
            if (k == null) {
                return "no_kit";
            }
            if (k.missing > 0) {
                return "missing_items";
            }
            return k.items.isEmpty() ? "no_items" : null;
        }
        return id == null || RaidLedger.get(server).pack(id) == null ? "no_pack" : null;
    }

    // ------------------------------------------------------------------ resets

    /** A season reset: every player's waiting gear goes, with no refund (the bank and every coin were reset with it). */
    public static int seasonReset(MinecraftServer server) {
        CHANGED_HERE.clear();
        int n = RaidLedger.get(server).clearAllGear();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            RaidShop.refresh(p);
        }
        return n;
    }

    /** A player reset: their waiting gear goes, with no refund (their bank account goes with it). The database row is the reset's. */
    public static void forget(MinecraftServer server, UUID player) {
        RaidLedger.get(server).putGear(player, null);
        CHANGED_HERE.put(player, ++mark);
    }
}
