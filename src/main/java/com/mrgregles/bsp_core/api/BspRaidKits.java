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
 *
 * <p>Staff tools (BSP-Server Utilities' staff panel, Region Guard request RG-C19, since {@link #VERSION} 2) do what admins do in the admin
 * panel's KITS tab: read the kits and packs whole ({@link #kitDetails}, {@link #packDetails}), change them ({@link #createKit},
 * {@link #setKit}, {@link #setKitItems}, {@link #setKitIcon}, {@link #setKitEnabled}, {@link #deleteKit}, and the same for packs), read
 * and set the base slots ({@link #settings}, {@link #setBaseSlots}), and act on a player's gear ({@link #waitingOf}, {@link #cancel},
 * {@link #give}). Every change names the stamp it read (a kit's or pack's {@code edited}, the settings' {@code edited}, the half's
 * {@code boughtMs}) and is refused as {@code stale} when that moved since, and names the staff member ({@code by}) for BSP-Core's log.
 * {@code RaidKitEvent.ListChanged} and {@code SettingsChanged} tell of every change to the lists, here or on another server.
 */
public final class BspRaidKits {
    private BspRaidKits() {}

    /**
     * 1 (BSP-Core 1.30.0): waiting, take, putBack, isKitItem, removeKitItems, kits, packs, and {@code RaidKitEvent.Bought}/{@code Cancelled}.
     * 2 (BSP-Core 1.31.0): the staff api (see the class), {@code RaidKitEvent.ListChanged}/{@code SettingsChanged}, {@code Bought}/{@code Cancelled}
     * {@code isStaff}/{@code getBy}, and {@link #baseSlots} following the network's number set by staff.
     * 3 (BSP-Core 1.31.1): {@link #removeKitItems} also empties kit gear stored in the Sophisticated Backpacks and Dank Storage
     * danks the player carries (contents kept in the world's saved data, not the item), nested ones included. No signature changed.
     */
    public static final int VERSION = 3;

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
     * chest and Curios (the Holo Grid's inventory is the player's own), and since {@link #VERSION} 3 the stored slots holding kit gear in
     * every Sophisticated Backpack and dank carried in any of those (backpacks in backpacks or in shulker boxes included). Returns how
     * many stacks went, stored ones counted.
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

    /**
     * The stacks a raider gets out without a pack, as the shop shows it: the network's number when staff set one
     * ({@link #setBaseSlots}), otherwise BSP-Core's config ({@code raidKits.baseSlots}). Cheap; safe to ask at every gate.
     */
    public static int baseSlots() {
        return RaidKits.baseSlots();
    }

    // ================================================================== staff tools (VERSION 2, RG-C19)

    /** Fields {@link #setKit} takes. Items, icon and the switch have their own calls. */
    public static final List<String> KIT_FIELDS = List.of("name", "description", "price", "currency");

    /** Fields {@link #setPack} takes. The switch has its own call. */
    public static final List<String> PACK_FIELDS = List.of("name", "slots", "price");

    /**
     * A raid kit whole, for staff tools. {@code icon} is the icon as set ({@code item} "" when none: the shop shows the first item).
     * {@code currency} is {@code "pieces"} or {@code "coins"}. {@code created} and {@code edited} are epoch ms; {@code edited} is the stamp
     * a change names. {@code missing} is how many saved items this server could not resolve (a mod not loaded here); they are not in
     * {@code items}, and the kit can't be changed or given here.
     */
    public record KitDetail(String id, String name, String description, BspKits.ItemRow icon, List<BspKits.ItemRow> items, long price,
                            String currency, boolean enabled, long created, long edited, int missing) {}

    /** An extraction pack whole: {@code slots} 14 to 64, the price in pieces, and its stamps as {@link KitDetail}'s. */
    public record PackDetail(String id, String name, int slots, long price, boolean enabled, long created, long edited) {}

    /**
     * The raid kit settings. {@code baseSlots} is the number in use: the network's when staff set one ({@code fromConfig} false),
     * otherwise this server's config ({@code configBaseSlots}). {@code edited} is the stamp {@link #setBaseSlots} names (0 before the
     * first change). The rest are fixed limits: the most kits and packs, stacks in a kit, and a pack's slots.
     */
    public record Settings(int baseSlots, boolean fromConfig, int configBaseSlots, long edited, int maxKits, int maxPacks, int maxItems,
                           int minPackSlots, int maxPackSlots) {}

    /**
     * What a change came to. {@code key} is {@code created}, {@code saved}, {@code deleted}, {@code cancelled} or {@code given} when
     * {@code ok}; otherwise why not:
     * {@code stale} (it changed since the stamp was read: read it again), {@code no_kit}, {@code no_pack}, {@code bad_id}, {@code taken}
     * (a kit or pack has the id), {@code bad_field}, {@code bad_value}, {@code bad_item} (see {@code row}), {@code too_many_items},
     * {@code no_items} (a kit switched on or given needs items), {@code missing_items} (the kit holds items from a mod this server does
     * not have: change or give it on a server that has the mod, or delete it), {@code too_large}, {@code too_many_kits},
     * {@code too_many_packs}; for a player's gear also {@code nothing} (nothing waits), {@code busy} (the player is buying or
     * cancelling now), {@code loading} (the player is here and their gear is not read yet) and {@code network} (the database could not
     * be read).
     * <p>{@code id} is the kit or pack. {@code edited} is its stamp now (after a refusal too; 0 when there is none or it was deleted);
     * for a player's gear, the half's {@code boughtMs} now (0 when none waits). {@code row} is, for {@code bad_item}, the item row (from
     * 0) that broke a rule, -1 for the icon and every other answer. {@code refunded} is what a cancel or a replaced gift paid back, in
     * {@code refundCurrency} ({@code "pieces"} or {@code "coins"}; "" when nothing was).
     */
    public record Answer(boolean ok, String key, String id, long edited, int row, long refunded, String refundCurrency) {
        static Answer no(String key, String id, long edited) {
            return new Answer(false, key, id, edited, -1, 0, "");
        }

        static Answer done(String key, String id, long edited) {
            return new Answer(true, key, id, edited, -1, 0, "");
        }
    }

    /**
     * A player's waiting gear for staff tools. Without a kit, {@code kitId}/{@code kitName}/{@code kitCurrency} are "", {@code kitItems}
     * empty and the numbers 0; the same for a pack. Prices are what was paid (0 for a staff gift); {@code kitBoughtMs} and
     * {@code packBoughtMs} are the stamps {@link #cancel} and {@link #give} name. {@code owedCoins} (copper-coin units) and
     * {@code owedPieces} are refunds waiting for the player's next login.
     */
    public record Waiting(String kitId, String kitName, List<BspKits.ItemRow> kitItems, long kitPrice, String kitCurrency, long kitBoughtMs,
                          String packId, String packName, int packSlots, long packPrice, long packBoughtMs, long owedCoins, long owedPieces) {
        public static final Waiting NONE = new Waiting("", "", List.of(), 0, "", 0, "", "", 0, 0, 0, 0, 0);

        public boolean hasKit() {
            return !kitId.isEmpty();
        }

        public boolean hasPack() {
            return !packId.isEmpty();
        }
    }

    // ------------------------------------------------------------------ reading

    private static KitDetail detailOf(RaidKit k) {
        List<BspKits.ItemRow> items = new ArrayList<>(k.items.size());
        for (ItemStack s : k.items) {
            items.add(BspKits.row(s));
        }
        return new KitDetail(k.id, k.name, k.description, BspKits.row(k.icon), List.copyOf(items), k.price, k.coins ? "coins" : "pieces", k.enabled,
                k.createdMs, k.edited, k.missing);
    }

    private static PackDetail detailOf(RaidPack p) {
        return new PackDetail(p.id, p.name, p.slots, p.price, p.enabled, p.createdMs, p.edited);
    }

    /** Every raid kit whole, in the order they were made. */
    public static List<KitDetail> kitDetails(MinecraftServer server) {
        List<KitDetail> out = new ArrayList<>();
        for (RaidKit k : RaidKits.kits(server)) {
            out.add(detailOf(k));
        }
        return out;
    }

    public static Optional<KitDetail> kitDetail(MinecraftServer server, String id) {
        RaidKit k = RaidKits.kit(server, key(id));
        return k == null ? Optional.empty() : Optional.of(detailOf(k));
    }

    /** Every extraction pack whole, fewest slots first. */
    public static List<PackDetail> packDetails(MinecraftServer server) {
        List<PackDetail> out = new ArrayList<>();
        for (RaidPack p : RaidKits.packs(server)) {
            out.add(detailOf(p));
        }
        return out;
    }

    public static Optional<PackDetail> packDetail(MinecraftServer server, String id) {
        RaidPack p = RaidKits.pack(server, key(id));
        return p == null ? Optional.empty() : Optional.of(detailOf(p));
    }

    public static Settings settings(MinecraftServer server) {
        com.mrgregles.bsp_core.raid.RaidLedger l = com.mrgregles.bsp_core.raid.RaidLedger.get(server);
        return new Settings(RaidKits.baseSlots(), l.baseSlots() < 0, RaidKits.configBaseSlots(), l.settingsEdited(), RaidKits.MAX_KITS,
                RaidKits.MAX_PACKS, com.mrgregles.bsp_core.kit.Kits.maxItems(), RaidPack.MIN_SLOTS, RaidPack.MAX_SLOTS);
    }

    // ------------------------------------------------------------------ changing the lists

    private static String key(String id) {
        return id == null ? "" : id.toLowerCase(java.util.Locale.ROOT);
    }

    private static void log(String by, String what, String id, String detail) {
        com.mrgregles.bsp_core.BSPCore.LOGGER.info("BSP-Core raid kits: {} {} {}{}", com.mrgregles.bsp_core.shop.ShopRules.clean(by), what, id,
                detail.isEmpty() ? "" : " (" + detail + ")");
    }

    @javax.annotation.Nullable
    private static String cleanName(String text) {
        String n = com.mrgregles.bsp_core.shop.ShopRules.clean(text).trim();
        return n.isEmpty() || n.length() > RaidKit.NAME_MAX ? null : n;
    }

    /** The answer key for a refusal of the raid kit rules, and the item row it names (-1: none or the icon). */
    private static Answer refused(RaidKits.Outcome o, RaidKit draft, @javax.annotation.Nullable RaidKit now) {
        String id = draft.id;
        long edited = now == null ? 0 : now.edited;
        switch (o.key()) {
            case "stale":
                return Answer.no("stale", id, edited);
            case "id_taken":
                return Answer.no("taken", id, edited);
            case "too_many_kits":
            case "too_many_items":
            case "no_items":
                return Answer.no(o.key(), id, edited);
            case "too_big":
                return Answer.no("too_large", id, edited);
            case "bad_icon":
                return new Answer(false, "bad_item", id, edited, -1, 0, "");
            case "empty_item":
            case "marked_item":
            case "money_item":
            case "bad_item":
                for (int i = 0; i < draft.items.size(); i++) {
                    if (RaidKits.itemRefused(draft.items.get(i))) {
                        return new Answer(false, "bad_item", id, edited, i, 0, "");
                    }
                }
                return new Answer(false, "bad_item", id, edited, -1, 0, "");
            default:
                return Answer.no("bad_value", id, edited);
        }
    }

    private static Answer refusedPack(RaidKits.Outcome o, RaidPack draft, @javax.annotation.Nullable RaidPack now) {
        long edited = now == null ? 0 : now.edited;
        return switch (o.key()) {
            case "stale" -> Answer.no("stale", draft.id, edited);
            case "id_taken" -> Answer.no("taken", draft.id, edited);
            case "too_many_packs" -> Answer.no("too_many_packs", draft.id, edited);
            default -> Answer.no("bad_value", draft.id, edited);
        };
    }

    /** Saves a changed copy of a kit through the raid kit rules. */
    private static Answer saveKit(MinecraftServer server, RaidKit draft, boolean isNew, String by, String what, String detail) {
        RaidKits.Outcome o = RaidKits.saveKit(server, draft, isNew, by == null ? "" : by);
        RaidKit now = RaidKits.kit(server, draft.id);
        if (!o.ok()) {
            return refused(o, draft, now);
        }
        log(by, what, draft.id, detail);
        return Answer.done(isNew ? "created" : "saved", draft.id, now.edited);
    }

    private static Answer savePack(MinecraftServer server, RaidPack draft, boolean isNew, String by, String what, String detail) {
        RaidKits.Outcome o = RaidKits.savePack(server, draft, isNew, by == null ? "" : by);
        RaidPack now = RaidKits.pack(server, draft.id);
        if (!o.ok()) {
            return refusedPack(o, draft, now);
        }
        log(by, what, draft.id, detail);
        return Answer.done(isNew ? "created" : "saved", draft.id, now.edited);
    }

    /** The kit to change when it exists, still carries {@code edited} and holds only items this server reads; else why not in {@code why[0]}. */
    @javax.annotation.Nullable
    private static RaidKit editableKit(MinecraftServer server, String id, long edited, Answer[] why) {
        RaidKit k = RaidKits.kit(server, key(id));
        if (k == null) {
            why[0] = Answer.no("no_kit", key(id), 0);
            return null;
        }
        if (k.edited != edited) {
            why[0] = Answer.no("stale", k.id, k.edited);
            return null;
        }
        if (k.missing > 0) {
            why[0] = Answer.no("missing_items", k.id, k.edited);
            return null;
        }
        return k;
    }

    @javax.annotation.Nullable
    private static RaidPack editablePack(MinecraftServer server, String id, long edited, Answer[] why) {
        RaidPack p = RaidKits.pack(server, key(id));
        if (p == null) {
            why[0] = Answer.no("no_pack", key(id), 0);
            return null;
        }
        if (p.edited != edited) {
            why[0] = Answer.no("stale", p.id, p.edited);
            return null;
        }
        return p;
    }

    /**
     * Makes a raid kit, switched off and with no items, priced 0 in pieces, so players see nothing until staff fill it and turn it on.
     * {@code id} is 2 to 24 of {@code a-z 0-9 _} (any case, kept lower-case) that no kit or pack uses; {@code name} is cleaned (control
     * characters and colour codes become spaces) and must be 1 to 24 characters. {@code by} is the staff member's name, for BSP-Core's log.
     */
    public static Answer createKit(MinecraftServer server, String id, String name, String by) {
        String k = key(id);
        if (!RaidKit.ID.matcher(k).matches()) {
            return Answer.no("bad_id", k, 0);
        }
        String n = cleanName(name);
        if (n == null) {
            return Answer.no("bad_value", k, 0);
        }
        RaidKit draft = new RaidKit(k, n, RaidKits.clock.getAsLong());
        draft.enabled = false;
        return saveKit(server, draft, true, by, "created the raid kit", n);
    }

    /**
     * Changes one setting of a raid kit that still carries {@code edited}: {@code name} (1 to 24 characters after cleaning),
     * {@code description} (up to 80 after cleaning), {@code price} (a whole number from 0; in coins at most 2,147,483,647 copper-coin
     * units), {@code currency} ({@code pieces} or {@code coins}). Gear already bought keeps what it was bought with.
     */
    public static Answer setKit(MinecraftServer server, String id, String field, String value, long edited, String by) {
        Answer[] why = new Answer[1];
        RaidKit k = editableKit(server, id, edited, why);
        if (k == null) {
            return why[0];
        }
        if (field == null || !KIT_FIELDS.contains(field)) {
            return Answer.no("bad_field", k.id, k.edited);
        }
        String v = value == null ? "" : value;
        RaidKit draft = k.copy();
        switch (field) {
            case "name" -> {
                String n = cleanName(v);
                if (n == null) {
                    return Answer.no("bad_value", k.id, k.edited);
                }
                draft.name = n;
            }
            case "description" -> {
                String d = com.mrgregles.bsp_core.shop.ShopRules.clean(v).trim();
                if (d.length() > RaidKit.DESCRIPTION_MAX) {
                    return Answer.no("bad_value", k.id, k.edited);
                }
                draft.description = d;
            }
            case "price" -> {
                long p;
                try {
                    p = Long.parseLong(v.trim());
                } catch (NumberFormatException e) {
                    return Answer.no("bad_value", k.id, k.edited);
                }
                if (p < 0) {
                    return Answer.no("bad_value", k.id, k.edited);
                }
                draft.price = p;
            }
            default -> { // currency
                String c = v.trim().toLowerCase(java.util.Locale.ROOT);
                if (!c.equals("pieces") && !c.equals("coins")) {
                    return Answer.no("bad_value", k.id, k.edited);
                }
                draft.coins = c.equals("coins");
            }
        }
        return saveKit(server, draft, false, by, "set the " + field + " of", field.equals("price") ? v.trim() : field.equals("currency") ? v.trim() : "");
    }

    /**
     * Replaces a raid kit's items, in slot order (up to {@link Settings#maxItems}): each row an item id, a count from 1 to its stack
     * size, and its data as SNBT ("" for none). Shatter Coins, store credit, totems, gear carrying the KIT mark, InventorySync
     * placeholders and rows that are not an item refuse the whole change ({@code bad_item}, naming the row). An empty list is taken
     * for a switched-off kit only.
     */
    public static Answer setKitItems(MinecraftServer server, String id, List<BspKits.ItemRow> items, long edited, String by) {
        Answer[] why = new Answer[1];
        RaidKit k = editableKit(server, id, edited, why);
        if (k == null) {
            return why[0];
        }
        if (items == null) {
            return Answer.no("bad_value", k.id, k.edited);
        }
        if (items.size() > com.mrgregles.bsp_core.kit.Kits.maxItems()) {
            return Answer.no("too_many_items", k.id, k.edited);
        }
        List<ItemStack> stacks = new ArrayList<>(items.size());
        for (int i = 0; i < items.size(); i++) {
            ItemStack s = BspKits.stackOf(items.get(i));
            if (s == null || RaidKits.itemRefused(s)) {
                return new Answer(false, "bad_item", k.id, k.edited, i, 0, "");
            }
            stacks.add(s);
        }
        RaidKit draft = k.copy();
        draft.items.clear();
        draft.items.addAll(stacks);
        return saveKit(server, draft, false, by, "set the items of", stacks.size() + " stacks");
    }

    /**
     * Sets a raid kit's icon from a row (count 1 is used; data up to {@link BspKits#ICON_SNBT_MAX} characters), or clears it with
     * {@code null} or an empty item id (the first item shows). The icon follows the item rules of {@link #setKitItems}.
     */
    public static Answer setKitIcon(MinecraftServer server, String id, @javax.annotation.Nullable BspKits.ItemRow icon, long edited, String by) {
        Answer[] why = new Answer[1];
        RaidKit k = editableKit(server, id, edited, why);
        if (k == null) {
            return why[0];
        }
        ItemStack s = ItemStack.EMPTY;
        if (icon != null && icon.item() != null && !icon.item().isEmpty()) {
            String nbt = icon.nbt() == null ? "" : icon.nbt();
            s = nbt.length() > BspKits.ICON_SNBT_MAX ? null : BspKits.stackOf(new BspKits.ItemRow(icon.item(), 1, nbt));
            if (s == null || RaidKits.itemRefused(s)) {
                return new Answer(false, "bad_item", k.id, k.edited, -1, 0, "");
            }
        }
        RaidKit draft = k.copy();
        draft.icon = s;
        return saveKit(server, draft, false, by, s.isEmpty() ? "cleared the icon of" : "set the icon of", "");
    }

    /** Turns a raid kit on or off in the shops (on needs items: {@code no_items}). Gear already bought waits either way. */
    public static Answer setKitEnabled(MinecraftServer server, String id, boolean on, long edited, String by) {
        Answer[] why = new Answer[1];
        RaidKit k = editableKit(server, id, edited, why);
        if (k == null) {
            return why[0];
        }
        RaidKit draft = k.copy();
        draft.enabled = on;
        return saveKit(server, draft, false, by, on ? "turned on" : "turned off", "");
    }

    /** Deletes a raid kit that still carries {@code edited}. Gear already bought with it still waits and is handed out as bought. */
    public static Answer deleteKit(MinecraftServer server, String id, long edited, String by) {
        RaidKit k = RaidKits.kit(server, key(id));
        if (k == null) {
            return Answer.no("no_kit", key(id), 0);
        }
        RaidKits.Outcome o = RaidKits.deleteKit(server, k.id, edited, by == null ? "" : by);
        if (!o.ok()) {
            return Answer.no(o.key().equals("stale") ? "stale" : "no_kit", k.id, k.edited);
        }
        log(by, "deleted the raid kit", k.id, k.name);
        return Answer.done("deleted", k.id, 0);
    }

    /**
     * Makes an extraction pack, switched off, 27 slots, priced 0, by the id and name rules of {@link #createKit} (kits and packs share
     * ids).
     */
    public static Answer createPack(MinecraftServer server, String id, String name, String by) {
        String k = key(id);
        if (!RaidKit.ID.matcher(k).matches()) {
            return Answer.no("bad_id", k, 0);
        }
        String n = cleanName(name);
        if (n == null) {
            return Answer.no("bad_value", k, 0);
        }
        RaidPack draft = new RaidPack(k, n, RaidKits.clock.getAsLong());
        draft.enabled = false;
        return savePack(server, draft, true, by, "created the pack", n);
    }

    /**
     * Changes one setting of a pack that still carries {@code edited}: {@code name} (1 to 24 characters after cleaning), {@code slots}
     * ({@link Settings#minPackSlots} to {@link Settings#maxPackSlots}), {@code price} (pieces, a whole number from 0).
     */
    public static Answer setPack(MinecraftServer server, String id, String field, String value, long edited, String by) {
        Answer[] why = new Answer[1];
        RaidPack p = editablePack(server, id, edited, why);
        if (p == null) {
            return why[0];
        }
        if (field == null || !PACK_FIELDS.contains(field)) {
            return Answer.no("bad_field", p.id, p.edited);
        }
        String v = value == null ? "" : value.trim();
        RaidPack draft = p.copy();
        if (field.equals("name")) {
            String n = cleanName(v);
            if (n == null) {
                return Answer.no("bad_value", p.id, p.edited);
            }
            draft.name = n;
        } else {
            long x;
            try {
                x = Long.parseLong(v);
            } catch (NumberFormatException e) {
                return Answer.no("bad_value", p.id, p.edited);
            }
            if (field.equals("slots")) {
                if (x < RaidPack.MIN_SLOTS || x > RaidPack.MAX_SLOTS) {
                    return Answer.no("bad_value", p.id, p.edited);
                }
                draft.slots = (int) x;
            } else {
                if (x < 0) {
                    return Answer.no("bad_value", p.id, p.edited);
                }
                draft.price = x;
            }
        }
        return savePack(server, draft, false, by, "set the " + field + " of", field.equals("name") ? "" : v);
    }

    /** Turns a pack on or off in the shops. Packs already bought wait either way. */
    public static Answer setPackEnabled(MinecraftServer server, String id, boolean on, long edited, String by) {
        Answer[] why = new Answer[1];
        RaidPack p = editablePack(server, id, edited, why);
        if (p == null) {
            return why[0];
        }
        RaidPack draft = p.copy();
        draft.enabled = on;
        return savePack(server, draft, false, by, on ? "turned on the pack" : "turned off the pack", "");
    }

    /** Deletes a pack that still carries {@code edited}. Packs already bought still wait. */
    public static Answer deletePack(MinecraftServer server, String id, long edited, String by) {
        RaidPack p = RaidKits.pack(server, key(id));
        if (p == null) {
            return Answer.no("no_pack", key(id), 0);
        }
        RaidKits.Outcome o = RaidKits.deletePack(server, p.id, edited, by == null ? "" : by);
        if (!o.ok()) {
            return Answer.no(o.key().equals("stale") ? "stale" : "no_pack", p.id, p.edited);
        }
        log(by, "deleted the pack", p.id, p.name);
        return Answer.done("deleted", p.id, 0);
    }

    /**
     * Sets the base slots for the whole network ({@code slots} 0 to 64), or with -1 puts each server back on its own config, when the
     * settings still carry {@code edited} ({@link Settings#edited}). Region Guard's gates, the shops and every server follow at once.
     * {@code id} in the answer is "", {@code edited} the settings' new stamp.
     */
    public static Answer setBaseSlots(MinecraftServer server, int slots, long edited, String by) {
        RaidKits.Outcome o = RaidKits.setBaseSlots(server, slots, edited, by == null ? "" : by);
        long now = com.mrgregles.bsp_core.raid.RaidLedger.get(server).settingsEdited();
        if (!o.ok()) {
            return Answer.no(o.key(), "", now);
        }
        log(by, "set the raid base slots to", slots < 0 ? "the config" : Integer.toString(slots), "");
        return Answer.done("saved", "", now);
    }

    // ------------------------------------------------------------------ players' gear

    private static Waiting waitingOf(RaidGear g) {
        if (g == null) {
            return Waiting.NONE;
        }
        List<BspKits.ItemRow> items = new ArrayList<>(g.kitItems.size());
        for (ItemStack s : g.kitItems) {
            items.add(BspKits.row(s));
        }
        boolean kit = g.hasKit(), pack = g.hasPack();
        return new Waiting(g.kitId, g.kitName, List.copyOf(items), kit ? g.kitPrice : 0, kit ? (g.kitCoins ? "coins" : "pieces") : "",
                kit ? g.kitBoughtMs : 0, g.packId, g.packName, pack ? g.packSlots : 0, pack ? g.packPrice : 0, pack ? g.packBoughtMs : 0,
                g.owedCoins, g.owedPieces);
    }

    /**
     * Any player's waiting gear, online or not, on any server, handed to {@code then} on the server thread. With network storage it is
     * read from the database first ({@code fresh} true); without it, or when the read fails, it is this server's copy ({@code fresh}
     * false), which is current for players who were last here.
     */
    public static void waitingOf(MinecraftServer server, UUID player, java.util.function.BiConsumer<Waiting, Boolean> then) {
        if (!com.mrgregles.bsp_core.storage.NetworkStorage.enabled()) {
            then.accept(waitingOf(com.mrgregles.bsp_core.raid.RaidLedger.get(server).gear(player)), false);
            return;
        }
        com.mrgregles.bsp_core.storage.NetworkStorage.raidGearFetch(player, row -> {
            if (row == null) {
                then.accept(waitingOf(com.mrgregles.bsp_core.raid.RaidLedger.get(server).gear(player)), false);
                return;
            }
            RaidGear g = null;
            if (!row.isEmpty()) {
                try {
                    g = RaidGear.load(net.minecraft.nbt.TagParser.parseTag(row));
                } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
                    then.accept(waitingOf(com.mrgregles.bsp_core.raid.RaidLedger.get(server).gear(player)), false);
                    return;
                }
            }
            then.accept(waitingOf(g), true);
        });
    }

    private static Answer answer(RaidKits.StaffOutcome o, String id) {
        return new Answer(o.ok(), o.key(), id, o.boughtMs(), -1, o.refunded(), o.refunded() > 0 ? (o.refundCoins() ? "coins" : "pieces") : "");
    }

    /**
     * Cancels the player's waiting kit ({@code part} KIT) or pack (PACK), online or not, on any server, when its bought stamp is still
     * {@code boughtMs} ({@link Waiting#kitBoughtMs}/{@link Waiting#packBoughtMs}). With {@code refund} it is paid back in full (pieces to
     * the bank; coins to the player here, otherwise at their next login), without it nothing is. A player here is told in chat.
     * {@code then} gets the answer on the server thread ({@code id} is the kit or pack cancelled).
     */
    public static void cancel(MinecraftServer server, UUID player, com.mrgregles.bsp_core.api.event.RaidKitEvent.Part part, long boughtMs,
                              boolean refund, String by, java.util.function.Consumer<Answer> then) {
        RaidKits.staffCancel(server, player, part, boughtMs, refund, by == null ? "" : by, o -> {
            if (o.ok()) {
                log(by, refund ? "cancelled, with a refund," : "cancelled, with no refund,", o.id(), "of " + player
                        + (o.refunded() > 0 ? ", paid back " + o.refunded() + (o.refundCoins() ? " in coins" : " pieces") : ""));
            }
            then.accept(answer(o, o.ok() ? o.id() : ""));
        });
    }

    /**
     * Gives the player raid kit ({@code part} KIT) or pack (PACK) {@code id} free, online or not, on any server, when what waits for
     * them still carries {@code boughtMs} (0 when nothing waits). A kit or pack already waiting is paid back in full and replaced. A
     * switched-off one may be given; a kit needs items ({@code no_items}). The kit's items are copied as they are now; a later cancel
     * pays nothing back. A player here is told in chat. {@code then} gets the answer on the server thread.
     */
    public static void give(MinecraftServer server, UUID player, com.mrgregles.bsp_core.api.event.RaidKitEvent.Part part, String id, long boughtMs,
                            String by, java.util.function.Consumer<Answer> then) {
        String k = key(id);
        RaidKits.staffGive(server, player, part, k, boughtMs, by == null ? "" : by, o -> {
            if (o.ok()) {
                log(by, "gave", k, "to " + player + (o.refunded() > 0 ? ", paid back the one waiting: " + o.refunded() + (o.refundCoins() ? " in coins" : " pieces") : ""));
            }
            then.accept(answer(o, k));
        });
    }
}
