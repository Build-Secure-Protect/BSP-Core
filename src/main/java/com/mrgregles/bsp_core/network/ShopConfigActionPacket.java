package com.mrgregles.bsp_core.network;

import com.mrgregles.bsp_core.admin.Admins;
import com.mrgregles.bsp_core.shop.Shop;
import com.mrgregles.bsp_core.shop.ShopConfigMenu;
import com.mrgregles.bsp_core.shop.ShopItem;
import com.mrgregles.bsp_core.shop.ShopOpener;
import com.mrgregles.bsp_core.shop.ShopRules;
import com.mrgregles.bsp_core.shop.Shops;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

/**
 * Client → server: an edit on the configurator. The server checks the admin, applies it through
 * {@link #apply}, saves the shop and answers with a {@link ShopConfigDataPacket}.
 */
public record ShopConfigActionPacket(Action action, String a, String b, int i, int j) {
    public enum Action { SELECT, CREATE, DELETE, SET, ADD_HAND, ADD_ITEM, SET_ITEM, REMOVE_ITEM, MOVE_ITEM, TEST, OPEN_SHOP, REFILL_ITEM }

    public static void encode(ShopConfigActionPacket m, FriendlyByteBuf buf) {
        buf.writeEnum(m.action);
        buf.writeUtf(m.a, 128);
        buf.writeUtf(m.b, 128);
        buf.writeVarInt(m.i);
        buf.writeVarInt(m.j);
    }

    public static ShopConfigActionPacket decode(FriendlyByteBuf buf) {
        return new ShopConfigActionPacket(buf.readEnum(Action.class), buf.readUtf(128), buf.readUtf(128), buf.readVarInt(), buf.readVarInt());
    }

    public static void handle(ShopConfigActionPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer player = ctx.get().getSender();
        if (player != null && player.containerMenu instanceof ShopConfigMenu menu) {
            ctx.get().enqueueWork(() -> run(player, menu, msg));
        }
        ctx.get().setPacketHandled(true);
    }

    private static void run(ServerPlayer player, ShopConfigMenu menu, ShopConfigActionPacket msg) {
        MinecraftServer server = player.server;
        boolean admin = Admins.isAdmin(player);
        String selected = menu.shop == null ? "" : menu.shop.id;
        switch (msg.action) {
            case SELECT -> selected = msg.a;
            case TEST, OPEN_SHOP -> {
                Shop s = Shops.ledger(server).shop(msg.a);
                if (s != null) {
                    ShopOpener.open(player, s, null, false, null, msg.action == Action.TEST);
                }
                return;
            }
            default -> {
                if (!admin) {
                    sync(player, menu, selected, "read_only", null);
                    return;
                }
                String key = apply(server, player, msg, selected);
                if (msg.action == Action.CREATE && key.equals("created")) {
                    selected = msg.a.toLowerCase(Locale.ROOT);
                } else if (msg.action == Action.DELETE) {
                    selected = "";
                }
                sync(player, menu, selected, key, new String[]{msg.a});
                return;
            }
        }
        sync(player, menu, selected, "", null);
    }

    /** Applies an edit to the selected shop and saves it; returns the message key. Pure enough for a game test. */
    public static String apply(MinecraftServer server, @Nullable ServerPlayer player, ShopConfigActionPacket msg, String selected) {
        if (msg.action == Action.CREATE) {
            Shop.Kind kind;
            try {
                kind = Shop.Kind.valueOf(msg.b.toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                kind = Shop.Kind.SHOP;
            }
            return Shops.create(server, msg.a, msg.a.replace('_', ' '), kind) == null ? "bad_id" : "created";
        }
        Shop shop = Shops.ledger(server).shop(selected);
        if (shop == null) {
            return "no_shop";
        }
        switch (msg.action) {
            case DELETE -> {
                Shops.delete(server, shop.id);
                return "deleted";
            }
            case SET -> {
                String v = msg.b;
                try {
                    switch (msg.a) {
                        case "name" -> {
                            if (ShopRules.clean(v).length() > Shop.NAME_MAX) {
                                return "too_long";
                            }
                            String name = ShopRules.name(v); // control characters and colour codes become spaces
                            shop.name = name == null ? shop.name : name;
                        }
                        case "kind" -> {
                            Shop.Kind kind = Shop.Kind.valueOf(v.toUpperCase(Locale.ROOT));
                            if (kind != Shop.Kind.ROTATING && shop.all().stream().anyMatch(ShopItem::refillsEachRotation)) {
                                return "rotation_cards"; // those rules would never refill again
                            }
                            shop.kind = kind;
                        }
                        case "parent" -> {
                            String key = Shops.setParent(server, shop, v); // its section card moves with it; a section made a top shop starts off
                            if (!key.equals("saved")) {
                                return key;
                            }
                        }
                        case "enabled" -> {
                            if (Shops.top(server, shop) != shop || !shop.parent.isEmpty()) {
                                return "not_top"; // a section follows its top shop; one whose parent is gone has its parent cleared first
                            }
                            shop.enabled = Boolean.parseBoolean(v);
                        }
                        case "remote" -> shop.remote = Boolean.parseBoolean(v);
                        case "buyonly" -> shop.buyOnly = Boolean.parseBoolean(v);
                        case "style" -> shop.style = v.trim();
                        case "columns" -> shop.columns = Integer.parseInt(v.trim()) < Shop.MIN_COLUMNS ? 0 : Math.min(Shop.MAX_COLUMNS, Integer.parseInt(v.trim()));
                        case "rows" -> shop.rows = Math.max(2, Math.min(3, Integer.parseInt(v.trim())));
                        case "slots" -> shop.displaySlots = Math.max(1, Integer.parseInt(v.trim()));
                        case "rotateat" -> {
                            var at = v.trim().equalsIgnoreCase("none") ? com.mrgregles.bsp_core.shop.Refill.NEVER : com.mrgregles.bsp_core.shop.Refill.parse(v);
                            if (at == null || !at.fixedTime() && at.kind() != com.mrgregles.bsp_core.shop.Refill.Kind.NEVER) {
                                return "bad_value"; // a fixed time (day 06:00, monday 00:00) or none
                            }
                            shop.rotateAt = at.fixedTime() ? at : com.mrgregles.bsp_core.shop.Refill.NEVER;
                            shop.rotateSince = Shops.now(); // the draw on show stays until the next change time
                        }
                        case "norepeat" -> shop.noRepeat = Boolean.parseBoolean(v);
                        case "broadcast" -> shop.broadcast = Boolean.parseBoolean(v);
                        case "interval" -> shop.intervalMs = Math.max(1, Long.parseLong(v.trim())) * 3_600_000L;
                        case "offer" -> shop.offerPercent = Math.max(0, Math.min(99, Integer.parseInt(v.trim())));
                        case "hoursmode" -> shop.hours = new com.mrgregles.bsp_core.shop.OpenHours(com.mrgregles.bsp_core.shop.OpenHours.Mode.valueOf(v.toUpperCase(Locale.ROOT)), shop.hours.openMin(), shop.hours.closeMin());
                        case "hoursopen" -> shop.hours = new com.mrgregles.bsp_core.shop.OpenHours(shop.hours.mode(), clock(v, shop.hours.mode()), shop.hours.closeMin());
                        case "hoursclose" -> shop.hours = new com.mrgregles.bsp_core.shop.OpenHours(shop.hours.mode(), shop.hours.openMin(), clock(v, shop.hours.mode()));
                        case "offerhours" -> shop.offerEndMs = Long.parseLong(v.trim()) <= 0 ? 0 : System.currentTimeMillis() + Long.parseLong(v.trim()) * 3_600_000L;
                        default -> {
                            return "bad_field";
                        }
                    }
                } catch (IllegalArgumentException e) {
                    return "bad_value";
                }
            }
            case ADD_HAND -> {
                if (player == null || player.getMainHandItem().isEmpty()) {
                    return "hold_item";
                }
                if (com.mrgregles.bsp_core.compat.InventorySyncPlaceholders.is(player.getMainHandItem())) {
                    return "placeholder";
                }
                if (com.mrgregles.bsp_core.raid.RaidMark.isKitItem(player.getMainHandItem())) {
                    return "raid_item";
                }
                ShopItem it = new ShopItem();
                it.stack = player.getMainHandItem().copy();
                place(server, shop, it, msg.i);
            }
            case ADD_ITEM -> {
                Item item = ForgeRegistries.ITEMS.getValue(ResourceLocation.tryParse(msg.a));
                if (item == null) {
                    return "bad_item";
                }
                ShopItem it = new ShopItem();
                it.stack = new ItemStack(item, 1);
                it.stack.setCount(Math.max(1, Math.min(it.stack.getMaxStackSize(), msg.j)));
                place(server, shop, it, msg.i);
            }
            case SET_ITEM -> {
                ShopItem it = shop.item(msg.i);
                if (it == null) {
                    return "no_item";
                }
                String v = msg.b;
                long buyWas = it.buy, sellWas = it.sell;
                int currencyWas = it.currency;
                if (msg.a.endsWith("refill") || msg.a.equals("restock")) {
                    var rule = com.mrgregles.bsp_core.shop.Refill.parse(v);
                    if (rule != null && rule.kind() == com.mrgregles.bsp_core.shop.Refill.Kind.ROTATION && shop.kind != Shop.Kind.ROTATING) {
                        return "rotation_only";
                    }
                }
                try {
                    switch (msg.a) {
                        case "buy" -> it.buy = Long.parseLong(v.trim());
                        case "sell" -> it.sell = Long.parseLong(v.trim());
                        case "currency" -> it.currency = Math.max(-1, Math.min(4, Integer.parseInt(v.trim())));
                        case "stockglobal" -> it.stockGlobal = limit(v);
                        case "stockplayer" -> it.stockPlayer = limit(v);
                        case "restock", "stockrefill" -> it.stockRefill = refill(v, false);
                        case "stockplayerrefill" -> it.stockPlayerRefill = refill(v, true);
                        case "sellglobal" -> it.sellGlobal = limit(v);
                        case "sellplayer" -> it.sellPlayer = limit(v);
                        case "sellrefill" -> it.sellRefill = refill(v, false);
                        case "sellplayerrefill" -> it.sellPlayerRefill = refill(v, true);
                        case "count" -> it.stack.setCount(Math.max(1, Math.min(it.stack.getMaxStackSize(), Integer.parseInt(v.trim())))); // a lot never more than a stack of the item
                        case "instant" -> it.instant = Boolean.parseBoolean(v);
                        case "hidden" -> it.hidden = Boolean.parseBoolean(v);
                        case "section" -> it.section = v.trim().toLowerCase(Locale.ROOT);
                        case "note" -> it.setNote(v);
                        case "match" -> it.matchItem = v.trim().equalsIgnoreCase("item");
                        case "weight" -> it.weight = Math.max(0, Math.min(100, Integer.parseInt(v.trim())));
                        default -> {
                            return "bad_field";
                        }
                    }
                } catch (NumberFormatException e) {
                    return "bad_value";
                }
                if (PRICED.contains(msg.a) && ShopRules.prices(it) != null) { // never a coin price over 10,000 coins (also when the currency changes): a typo must not pay out billions
                    it.buy = buyWas;
                    it.sell = sellWas;
                    it.currency = currencyWas;
                    return "bad_price";
                }
                if (COUNTING.contains(msg.a)) { // a limit, a refill rule, the lot size or the match rule: the card's counts start again (a price or a note leaves them)
                    Shops.resetCounts(server, shop, msg.i, msg.i);
                }
            }
            case REFILL_ITEM -> {
                if (shop.item(msg.i) == null) {
                    return "no_item";
                }
                Shops.resetCounts(server, shop, msg.i, msg.i);
                return "refilled";
            }
            case REMOVE_ITEM -> {
                List<ShopItem> before = shop.all();
                if (!shop.remove(msg.i)) {
                    return "no_item";
                }
                Shops.resetCounts(server, shop, msg.i, before.size()); // the cards after it moved up a place
                Shops.cardsMoved(server, shop, before);
            }
            case MOVE_ITEM -> {
                List<ShopItem> before = shop.all(), all = new ArrayList<>(before);
                if (msg.i < 0 || msg.i >= all.size() || msg.j < 0 || msg.j >= all.size()) {
                    return "no_item";
                }
                ShopItem moved = all.remove(msg.i);
                all.add(msg.j, moved);
                shop.pages.clear();
                shop.pages.add(new ArrayList<>());
                all.forEach(shop::add);
                Shops.resetCounts(server, shop, Math.min(msg.i, msg.j), Math.max(msg.i, msg.j)); // every card between moved
                Shops.cardsMoved(server, shop, before);
            }
            default -> {
                return "";
            }
        }
        Shops.save(server, shop);
        return "saved";
    }

    /** The card fields the price cap is checked on: a price, or the currency it is paid in (a card from before the cap still takes its other changes). */
    private static final java.util.Set<String> PRICED = java.util.Set.of("buy", "sell", "currency");

    /** The card fields whose change starts the card's counts again: what is counted, how much, and when it refills. */
    private static final java.util.Set<String> COUNTING = java.util.Set.of("stockglobal", "stockplayer", "restock", "stockrefill", "stockplayerrefill",
            "sellglobal", "sellplayer", "sellrefill", "sellplayerrefill", "count", "match");

    /** "hh:mm" on the clock, or ticks in game time. */
    static int clock(String v, com.mrgregles.bsp_core.shop.OpenHours.Mode mode) {
        String[] p = v.trim().split(":");
        if (mode == com.mrgregles.bsp_core.shop.OpenHours.Mode.GAME) {
            return Math.max(0, Math.min(23999, Integer.parseInt(p[0])));
        }
        return Math.max(0, Math.min(1439, Integer.parseInt(p[0]) * 60 + (p.length > 1 ? Integer.parseInt(p[1]) : 0)));
    }

    /** Puts a new item at {@code index} (shifting the rest, whose counts start again) or at the end when the index is past the end. */
    public static void place(MinecraftServer server, Shop shop, ShopItem it, int index) {
        List<ShopItem> before = shop.all(), all = new ArrayList<>(before);
        int at = Math.max(0, Math.min(index, all.size()));
        all.add(at, it);
        shop.pages.clear();
        shop.pages.add(new ArrayList<>());
        all.forEach(shop::add);
        if (at < before.size()) {
            Shops.resetCounts(server, shop, at, before.size());
            Shops.cardsMoved(server, shop, before);
        }
    }

    /** Sends the list and the selected shop. */
    public static void sync(ServerPlayer player, ShopConfigMenu menu, String selected, String key, @Nullable String[] args) {
        var ledger = Shops.ledger(player.server);
        List<ShopConfigMenu.Summary> list = new ArrayList<>();
        for (Shop s : ledger.all().values()) {
            list.add(new ShopConfigMenu.Summary(s.id, s.name, s.kind, s.all().size(), s.remote, s.parent, !Shops.off(player.server, s)));
        }
        Shop s = ledger.shop(selected);
        menu.shop = s;
        int n = s == null ? 0 : s.all().size();
        int[] stockLeft = new int[n], sellLeft = new int[n];
        long now = Shops.now();
        for (int i = 0; i < n; i++) {
            stockLeft[i] = Shops.everyoneLeft(player.server, s, i, false, now);
            sellLeft[i] = Shops.everyoneLeft(player.server, s, i, true, now);
        }
        BSPNetwork.sendTo(player, new ShopConfigDataPacket(list, s == null ? null : s.save(), stockLeft, sellLeft, key, args == null ? new String[0] : args));
    }

    /** A limit in lots: "none" (or empty, or any negative) for no limit. */
    private static int limit(String v) {
        String t = v.trim().toLowerCase(Locale.ROOT);
        return t.isEmpty() || t.equals("none") ? -1 : Math.max(-1, Integer.parseInt(t));
    }

    /** A refill rule from the Workbench or a test; SAME is only for the per-player rules. A bad one is a bad value. */
    private static com.mrgregles.bsp_core.shop.Refill refill(String v, boolean perPlayer) {
        var r = com.mrgregles.bsp_core.shop.Refill.parse(v);
        if (r == null || !perPlayer && r.kind() == com.mrgregles.bsp_core.shop.Refill.Kind.SAME) {
            throw new NumberFormatException(v);
        }
        return r;
    }
}
