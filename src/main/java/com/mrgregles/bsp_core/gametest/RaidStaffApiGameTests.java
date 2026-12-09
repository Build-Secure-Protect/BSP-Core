package com.mrgregles.bsp_core.gametest;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.api.BspBank;
import com.mrgregles.bsp_core.api.BspKits;
import com.mrgregles.bsp_core.api.BspRaidKits;
import com.mrgregles.bsp_core.api.event.RaidKitEvent;
import com.mrgregles.bsp_core.raid.RaidKit;
import com.mrgregles.bsp_core.raid.RaidKits;
import com.mrgregles.bsp_core.raid.RaidMark;
import com.mrgregles.bsp_core.raid.RaidPack;
import com.mrgregles.bsp_core.registry.ModItems;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/**
 * GameTests for the raid kit staff api (Region Guard request RG-C19): making, changing and deleting raid kits and extraction packs
 * with stamps and the staff member's name, the base slots for the network, the events, and a player's gear read, cancelled with or
 * without a refund, and given free. Batch {@code raid_staff}. These run without network storage: a player not on this server is read
 * from this server's copy. Every kit, pack, setting and gear row a test makes goes in a {@code finally}.
 */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class RaidStaffApiGameTests {
    private static final String EMPTY = "empty", BATCH = "raid_staff", BY = "Mod (panel)";

    private static MinecraftServer server(GameTestHelper h) {
        return h.getLevel().getServer();
    }

    private static String freshId(String prefix) {
        String id = (prefix + "_" + Long.toString(System.nanoTime() % 1_000_000_000L, 36)).toLowerCase(Locale.ROOT);
        return id.substring(0, Math.min(24, id.length()));
    }

    private static BspKits.ItemRow row(String item, int count) {
        return new BspKits.ItemRow(item, count, "");
    }

    private static ServerPlayer player(GameTestHelper h, long pieces) {
        ServerPlayer p = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        long have = BspBank.balance(server(h), p.getUUID());
        if (have > 0) {
            BspBank.charge(server(h), p.getUUID(), have, "test", "empty the account", ok -> {});
        }
        if (pieces > 0) {
            BspBank.credit(server(h), p.getUUID(), pieces, "test", "start", ok -> {});
        }
        return p;
    }

    /** A kit made through the staff api, filled and switched on, priced as asked. */
    private static BspRaidKits.KitDetail kit(GameTestHelper h, String prefix, long price, String currency, BspKits.ItemRow... items) {
        MinecraftServer server = server(h);
        String id = freshId(prefix);
        BspRaidKits.Answer a = BspRaidKits.createKit(server, id, prefix, BY);
        h.assertTrue(a.ok(), "created " + id + ": " + a);
        a = BspRaidKits.setKitItems(server, id, List.of(items), a.edited(), BY);
        h.assertTrue(a.ok(), "filled: " + a);
        a = BspRaidKits.setKit(server, id, "price", Long.toString(price), a.edited(), BY);
        h.assertTrue(a.ok(), "priced: " + a);
        a = BspRaidKits.setKit(server, id, "currency", currency, a.edited(), BY);
        h.assertTrue(a.ok(), "currency: " + a);
        a = BspRaidKits.setKitEnabled(server, id, true, a.edited(), BY);
        h.assertTrue(a.ok(), "switched on: " + a);
        return BspRaidKits.kitDetail(server, id).orElseThrow();
    }

    private static BspRaidKits.PackDetail pack(GameTestHelper h, String prefix, int slots, long price) {
        MinecraftServer server = server(h);
        String id = freshId(prefix);
        BspRaidKits.Answer a = BspRaidKits.createPack(server, id, prefix, BY);
        h.assertTrue(a.ok(), "created " + id + ": " + a);
        a = BspRaidKits.setPack(server, id, "slots", Integer.toString(slots), a.edited(), BY);
        h.assertTrue(a.ok(), "slots: " + a);
        a = BspRaidKits.setPack(server, id, "price", Long.toString(price), a.edited(), BY);
        h.assertTrue(a.ok(), "priced: " + a);
        a = BspRaidKits.setPackEnabled(server, id, true, a.edited(), BY);
        h.assertTrue(a.ok(), "switched on: " + a);
        return BspRaidKits.packDetail(server, id).orElseThrow();
    }

    private static BspRaidKits.Answer cancel(MinecraftServer server, UUID player, RaidKitEvent.Part part, long bought, boolean refund) {
        AtomicReference<BspRaidKits.Answer> out = new AtomicReference<>();
        BspRaidKits.cancel(server, player, part, bought, refund, BY, out::set);
        return out.get();
    }

    private static BspRaidKits.Answer give(MinecraftServer server, UUID player, RaidKitEvent.Part part, String id, long bought) {
        AtomicReference<BspRaidKits.Answer> out = new AtomicReference<>();
        BspRaidKits.give(server, player, part, id, bought, BY, out::set);
        return out.get();
    }

    private static BspRaidKits.Waiting waiting(MinecraftServer server, UUID player) {
        AtomicReference<BspRaidKits.Waiting> out = new AtomicReference<>();
        BspRaidKits.waitingOf(server, player, (w, fresh) -> out.set(w));
        return out.get();
    }

    private static RaidKits.Outcome buyKit(ServerPlayer p, String id) {
        AtomicReference<RaidKits.Outcome> out = new AtomicReference<>();
        RaidKits.buyKit(p, id, out::set);
        return out.get();
    }

    private static void cleanup(MinecraftServer server, List<UUID> players, String... ids) {
        for (String id : ids) {
            RaidKits.deleteKit(server, id, -1);
            RaidKits.deletePack(server, id, -1);
        }
        for (UUID p : players) {
            RaidKits.forget(server, p);
        }
    }

    // ------------------------------------------------------------------ kits

    @GameTest(template = EMPTY, batch = BATCH)
    public void raid_staff_kit_is_created_off_and_empty_and_named_by_the_rules(GameTestHelper h) {
        MinecraftServer server = server(h);
        String id = freshId("Staff"), other = freshId("staffpack");
        try {
            BspRaidKits.Answer a = BspRaidKits.createKit(server, id.toUpperCase(Locale.ROOT), "Breacher", BY);
            h.assertTrue(a.ok() && a.key().equals("created") && a.id().equals(id) && a.edited() > 0, "created, kept lower-case: " + a);
            BspRaidKits.KitDetail d = BspRaidKits.kitDetail(server, id).orElseThrow();
            h.assertTrue(!d.enabled() && d.items().isEmpty() && d.price() == 0 && d.currency().equals("pieces") && d.edited() == a.edited()
                    && d.icon().item().isEmpty() && d.missing() == 0, "off, empty, free in pieces: " + d);
            h.assertTrue(BspRaidKits.kitDetails(server).stream().anyMatch(k -> k.id().equals(id)), "listed whole");
            h.assertTrue(BspRaidKits.kits(server).stream().anyMatch(k -> k.id().equals(id) && !k.enabled()), "and in the plain list");
            h.assertTrue(BspRaidKits.createKit(server, id, "Again", BY).key().equals("taken"), "the id is taken");
            h.assertTrue(BspRaidKits.createPack(server, id, "Clash", BY).key().equals("taken"), "kits and packs share ids");
            h.assertTrue(BspRaidKits.createKit(server, "a", "Short", BY).key().equals("bad_id"), "a one-letter id is refused");
            h.assertTrue(BspRaidKits.createKit(server, "bad-id", "Dash", BY).key().equals("bad_id"), "a dash is refused");
            h.assertTrue(BspRaidKits.createKit(server, other, "", BY).key().equals("bad_value"), "an empty name is refused");
            h.assertTrue(BspRaidKits.createKit(server, other, "x".repeat(25), BY).key().equals("bad_value"), "25 characters is too long");
            h.assertTrue(BspRaidKits.createKit(server, other, "§cRed", BY).ok()
                    && !BspRaidKits.kitDetail(server, other).orElseThrow().name().contains("§"), "colour codes are cleaned out");
        } finally {
            cleanup(server, List.of(), id, other);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void raid_staff_kit_fields_change_with_the_stamp_and_refuse_bad_values(GameTestHelper h) {
        MinecraftServer server = server(h);
        String id = freshId("fields");
        try {
            long st = BspRaidKits.createKit(server, id, "Fields", BY).edited();
            BspRaidKits.Answer a = BspRaidKits.setKit(server, id, "name", "Vanguard", st, BY);
            h.assertTrue(a.ok() && a.key().equals("saved") && a.edited() > st, "renamed, the stamp moves: " + a);
            h.assertTrue(BspRaidKits.setKit(server, id, "name", "Again", st, BY).key().equals("stale"), "the old stamp is stale");
            BspRaidKits.Answer stale = BspRaidKits.setKit(server, id, "price", "5", st, BY);
            h.assertTrue(stale.key().equals("stale") && stale.edited() == a.edited(), "a stale answer carries the stamp now: " + stale);
            st = a.edited();
            st = BspRaidKits.setKit(server, id, "description", "Light armour and a bow", st, BY).edited();
            st = BspRaidKits.setKit(server, id, "price", "750", st, BY).edited();
            h.assertTrue(BspRaidKits.setKit(server, id, "currency", "COINS", st, BY).ok(), "currency in any case");
            BspRaidKits.KitDetail d = BspRaidKits.kitDetail(server, id).orElseThrow();
            h.assertTrue(d.name().equals("Vanguard") && d.description().equals("Light armour and a bow") && d.price() == 750 && d.currency().equals("coins"),
                    "every field saved: " + d);
            st = d.edited();
            h.assertTrue(BspRaidKits.setKit(server, id, "slots", "3", st, BY).key().equals("bad_field"), "a pack field on a kit");
            h.assertTrue(BspRaidKits.setKit(server, id, "price", "-1", st, BY).key().equals("bad_value"), "a negative price");
            h.assertTrue(BspRaidKits.setKit(server, id, "price", "lots", st, BY).key().equals("bad_value"), "a price that is not a number");
            h.assertTrue(BspRaidKits.setKit(server, id, "price", "3000000000", st, BY).key().equals("bad_value"), "too many coins");
            h.assertTrue(BspRaidKits.setKit(server, id, "currency", "gold", st, BY).key().equals("bad_value"), "an unknown currency");
            h.assertTrue(BspRaidKits.setKit(server, id, "description", "d".repeat(81), st, BY).key().equals("bad_value"), "81 characters of description");
            h.assertTrue(BspRaidKits.setKit(server, "no_such_kit", "name", "X", st, BY).key().equals("no_kit"), "no such kit");
            h.assertTrue(BspRaidKits.kitDetail(server, id).orElseThrow().edited() == st, "refusals change nothing");
        } finally {
            cleanup(server, List.of(), id);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void raid_staff_kit_items_follow_the_raid_kit_rules_and_name_the_bad_row(GameTestHelper h) {
        MinecraftServer server = server(h);
        String id = freshId("items");
        try {
            long st = BspRaidKits.createKit(server, id, "Items", BY).edited();
            h.assertTrue(BspRaidKits.setKitEnabled(server, id, true, st, BY).key().equals("no_items"), "an empty kit can't be switched on");
            BspRaidKits.Answer bad = BspRaidKits.setKitItems(server, id, List.of(row("minecraft:iron_sword", 1), row("bsp_core:shatter_totem", 1)), st, BY);
            h.assertTrue(bad.key().equals("bad_item") && bad.row() == 1, "a totem refused at row 1: " + bad);
            String marked = RaidMark.mark(new ItemStack(Items.APPLE), "other").getTag().toString();
            bad = BspRaidKits.setKitItems(server, id, List.of(new BspKits.ItemRow("minecraft:apple", 1, marked)), st, BY);
            h.assertTrue(bad.key().equals("bad_item") && bad.row() == 0, "gear carrying the KIT mark refused: " + bad);
            bad = BspRaidKits.setKitItems(server, id, List.of(row("minecraft:bread", 1), row("minecraft:no_such_item", 1)), st, BY);
            h.assertTrue(bad.key().equals("bad_item") && bad.row() == 1, "an unknown item refused at row 1: " + bad);
            bad = BspRaidKits.setKitItems(server, id, List.of(row("minecraft:iron_sword", 2)), st, BY);
            h.assertTrue(bad.key().equals("bad_item") && bad.row() == 0, "two swords in one stack refused: " + bad);
            bad = BspRaidKits.setKitItems(server, id, List.of(row(ModItems.STORE_CREDIT.getId().toString(), 1)), st, BY);
            h.assertTrue(bad.key().equals("bad_item"), "store credit refused: " + bad);
            List<BspKits.ItemRow> many = new ArrayList<>();
            for (int i = 0; i <= com.mrgregles.bsp_core.kit.Kits.maxItems(); i++) {
                many.add(row("minecraft:stick", 1));
            }
            h.assertTrue(BspRaidKits.setKitItems(server, id, many, st, BY).key().equals("too_many_items"), "one stack too many");
            BspRaidKits.Answer ok = BspRaidKits.setKitItems(server, id, List.of(row("minecraft:iron_sword", 1), row("minecraft:arrow", 32)), st, BY);
            h.assertTrue(ok.ok(), "a good list saved: " + ok);
            BspRaidKits.KitDetail d = BspRaidKits.kitDetail(server, id).orElseThrow();
            h.assertTrue(d.items().size() == 2 && d.items().get(1).item().equals("minecraft:arrow") && d.items().get(1).count() == 32, "in slot order: " + d.items());
            st = BspRaidKits.setKitEnabled(server, id, true, ok.edited(), BY).edited();
            h.assertTrue(BspRaidKits.kitDetail(server, id).orElseThrow().enabled(), "now it switches on");
            h.assertTrue(BspRaidKits.setKitItems(server, id, List.of(), st, BY).key().equals("no_items"), "a kit that is on can't be emptied");
            BspRaidKits.Answer icon = BspRaidKits.setKitIcon(server, id, row("minecraft:shield", 5), st, BY);
            h.assertTrue(icon.ok() && BspRaidKits.kitDetail(server, id).orElseThrow().icon().item().equals("minecraft:shield")
                    && BspRaidKits.kitDetail(server, id).orElseThrow().icon().count() == 1, "an icon of one shield: " + icon);
            h.assertTrue(BspRaidKits.setKitIcon(server, id, row("bsp_core:shatter_totem", 1), icon.edited(), BY).row() == -1, "a totem icon refused, row -1");
            BspRaidKits.Answer clear = BspRaidKits.setKitIcon(server, id, null, icon.edited(), BY);
            h.assertTrue(clear.ok() && BspRaidKits.kitDetail(server, id).orElseThrow().icon().item().isEmpty(), "the icon cleared: " + clear);
            h.assertTrue(BspRaidKits.kits(server).stream().anyMatch(k -> k.id().equals(id) && k.icon().is(Items.IRON_SWORD)), "the first item shows");
        } finally {
            cleanup(server, List.of(), id);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void raid_staff_kit_delete_names_the_stamp_and_bought_gear_still_waits(GameTestHelper h) {
        MinecraftServer server = server(h);
        BspRaidKits.KitDetail k = kit(h, "doomed", 100, "pieces", row("minecraft:iron_axe", 1));
        ServerPlayer p = player(h, 500);
        try {
            h.assertTrue(buyKit(p, k.id()).ok(), "bought");
            h.assertTrue(BspRaidKits.deleteKit(server, k.id(), k.edited() - 1, BY).key().equals("stale"), "an old stamp is stale");
            h.assertTrue(BspRaidKits.kitDetail(server, k.id()).isPresent(), "still there");
            BspRaidKits.Answer a = BspRaidKits.deleteKit(server, k.id(), k.edited(), BY);
            h.assertTrue(a.ok() && a.key().equals("deleted") && a.edited() == 0, "deleted: " + a);
            h.assertTrue(BspRaidKits.kitDetail(server, k.id()).isEmpty(), "gone");
            h.assertTrue(BspRaidKits.deleteKit(server, k.id(), k.edited(), BY).key().equals("no_kit"), "deleting again: no kit");
            h.assertTrue(BspRaidKits.waiting(p).orElseThrow().kitId().equals(k.id()), "the bought one still waits as it was bought");
        } finally {
            cleanup(server, List.of(p.getUUID()), k.id());
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void raid_staff_kit_with_items_this_server_cant_read_is_left_alone(GameTestHelper h) {
        MinecraftServer server = server(h);
        String id = freshId("modded");
        try {
            // a kit saved on a server with a mod this one lacks: one item reads as nothing here
            CompoundTag t = new CompoundTag();
            t.putString("Id", id);
            t.putString("Name", "Modded");
            ListTag items = new ListTag();
            items.add(new ItemStack(Items.IRON_SWORD).save(new CompoundTag()));
            CompoundTag missing = new CompoundTag();
            missing.putString("id", "othermod:laser");
            missing.putByte("Count", (byte) 1);
            items.add(missing);
            t.put("Items", items);
            t.putBoolean("Enabled", true);
            t.putLong("Edited", 5);
            RaidKit k = RaidKit.load(t);
            h.assertTrue(k.missing == 1, "one item missing here");
            RaidKits.Outcome saved = RaidKits.saveKit(server, k, true);
            h.assertTrue(saved.ok(), "kept as read: " + saved.key());
            BspRaidKits.KitDetail d = BspRaidKits.kitDetail(server, id).orElseThrow();
            h.assertTrue(d.missing() == 1 && d.items().size() == 1, "the detail says one is missing: " + d);
            h.assertTrue(BspRaidKits.setKit(server, id, "price", "10", d.edited(), BY).key().equals("missing_items"), "not changed here");
            h.assertTrue(give(server, UUID.randomUUID(), RaidKitEvent.Part.KIT, id, 0).key().equals("missing_items"), "not given here");
            h.assertTrue(BspRaidKits.deleteKit(server, id, d.edited(), BY).ok(), "but it can be deleted");
        } finally {
            cleanup(server, List.of(), id);
        }
        h.succeed();
    }

    // ------------------------------------------------------------------ packs

    @GameTest(template = EMPTY, batch = BATCH)
    public void raid_staff_pack_is_created_off_and_changed_within_its_slot_range(GameTestHelper h) {
        MinecraftServer server = server(h);
        String id = freshId("pack");
        try {
            BspRaidKits.Answer a = BspRaidKits.createPack(server, id, "Duffel", BY);
            h.assertTrue(a.ok() && a.key().equals("created"), "created: " + a);
            BspRaidKits.PackDetail d = BspRaidKits.packDetail(server, id).orElseThrow();
            h.assertTrue(!d.enabled() && d.slots() == 27 && d.price() == 0 && d.edited() == a.edited(), "off, 27 slots, free: " + d);
            long st = a.edited();
            h.assertTrue(BspRaidKits.setPack(server, id, "slots", "13", st, BY).key().equals("bad_value"), "13 is below a pack");
            h.assertTrue(BspRaidKits.setPack(server, id, "slots", "65", st, BY).key().equals("bad_value"), "65 is above");
            h.assertTrue(BspRaidKits.setPack(server, id, "price", "-5", st, BY).key().equals("bad_value"), "a negative price");
            h.assertTrue(BspRaidKits.setPack(server, id, "currency", "coins", st, BY).key().equals("bad_field"), "packs cost pieces only");
            st = BspRaidKits.setPack(server, id, "slots", "14", st, BY).edited();
            st = BspRaidKits.setPack(server, id, "slots", "64", st, BY).edited();
            st = BspRaidKits.setPack(server, id, "price", "1200", st, BY).edited();
            BspRaidKits.Answer named = BspRaidKits.setPack(server, id, "name", "Big Duffel", st, BY);
            h.assertTrue(named.ok(), "renamed: " + named);
            h.assertTrue(BspRaidKits.setPack(server, id, "name", "Old", st, BY).key().equals("stale"), "the old stamp is stale");
            st = BspRaidKits.setPackEnabled(server, id, true, named.edited(), BY).edited();
            d = BspRaidKits.packDetail(server, id).orElseThrow();
            h.assertTrue(d.enabled() && d.slots() == 64 && d.price() == 1200 && d.name().equals("Big Duffel") && d.edited() == st, "every change saved: " + d);
            h.assertTrue(BspRaidKits.packs(server).stream().anyMatch(pi -> pi.id().equals(id) && pi.slots() == 64 && pi.enabled()), "listed for the arena too");
            h.assertTrue(BspRaidKits.deletePack(server, id, st - 1, BY).key().equals("stale"), "delete names the stamp");
            h.assertTrue(BspRaidKits.deletePack(server, id, st, BY).ok() && BspRaidKits.packDetail(server, id).isEmpty(), "deleted");
            h.assertTrue(BspRaidKits.deletePack(server, id, st, BY).key().equals("no_pack"), "deleting again: no pack");
        } finally {
            cleanup(server, List.of(), id);
        }
        h.succeed();
    }

    // ------------------------------------------------------------------ settings and events

    @GameTest(template = EMPTY, batch = BATCH)
    public void raid_staff_base_slots_are_set_for_the_network_and_put_back_to_the_config(GameTestHelper h) {
        MinecraftServer server = server(h);
        List<RaidKitEvent.SettingsChanged> seen = new ArrayList<>();
        Consumer<RaidKitEvent.SettingsChanged> listener = seen::add;
        MinecraftForge.EVENT_BUS.addListener(net.minecraftforge.eventbus.api.EventPriority.NORMAL, false, RaidKitEvent.SettingsChanged.class, listener);
        BspRaidKits.Settings start = BspRaidKits.settings(server);
        try {
            h.assertTrue(start.fromConfig() && start.baseSlots() == start.configBaseSlots() && BspRaidKits.baseSlots() == start.configBaseSlots(),
                    "the config's number to begin with: " + start);
            h.assertTrue(start.maxKits() == RaidKits.MAX_KITS && start.minPackSlots() == 14 && start.maxPackSlots() == 64, "and the limits: " + start);
            BspRaidKits.Answer a = BspRaidKits.setBaseSlots(server, 20, start.edited(), BY);
            h.assertTrue(a.ok() && a.edited() > start.edited(), "set to 20: " + a);
            BspRaidKits.Settings now = BspRaidKits.settings(server);
            h.assertTrue(!now.fromConfig() && now.baseSlots() == 20 && BspRaidKits.baseSlots() == 20 && RaidKits.baseSlots() == 20,
                    "the arena and the shops read 20 at once: " + now);
            h.assertTrue(seen.size() == 1 && seen.get(0).getBy().equals(BY) && !seen.get(0).isHeard(), "one event, by the staff member: " + seen.size());
            h.assertTrue(BspRaidKits.setBaseSlots(server, 30, start.edited(), BY).key().equals("stale"), "the old stamp is stale");
            h.assertTrue(BspRaidKits.setBaseSlots(server, 65, a.edited(), BY).key().equals("bad_value"), "65 is too many");
            h.assertTrue(BspRaidKits.setBaseSlots(server, -2, a.edited(), BY).key().equals("bad_value"), "-2 means nothing");
            h.assertTrue(BspRaidKits.setBaseSlots(server, 0, a.edited(), BY).ok() && BspRaidKits.baseSlots() == 0, "0 is allowed");
            CompoundTag lists = TagParser.parseTag(RaidKits.listsSnbt(server));
            h.assertTrue(lists.getInt("BaseSlots") == 0, "the number goes with the network's lists: " + lists.getInt("BaseSlots"));
            // another server sets 17: read here, the number follows and the event says it was heard
            seen.clear();
            lists.putInt("BaseSlots", 17);
            lists.putLong("SettingsEdited", lists.getLong("SettingsEdited") + 5);
            RaidKits.applyNetworkLists(server, lists.toString());
            h.assertTrue(BspRaidKits.baseSlots() == 17 && seen.size() == 1 && seen.get(0).isHeard(), "heard from the network: " + BspRaidKits.baseSlots());
            BspRaidKits.Answer back = BspRaidKits.setBaseSlots(server, -1, BspRaidKits.settings(server).edited(), BY);
            h.assertTrue(back.ok() && BspRaidKits.settings(server).fromConfig() && BspRaidKits.baseSlots() == start.configBaseSlots(),
                    "-1 puts it back on the config: " + BspRaidKits.settings(server));
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
            throw new IllegalStateException(e);
        } finally {
            MinecraftForge.EVENT_BUS.unregister(listener);
            BspRaidKits.Settings s = BspRaidKits.settings(server);
            if (!s.fromConfig()) {
                BspRaidKits.setBaseSlots(server, -1, s.edited(), BY);
            }
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void raid_staff_list_events_tell_of_changes_here_and_heard_from_the_network(GameTestHelper h) {
        MinecraftServer server = server(h);
        List<RaidKitEvent.ListChanged> seen = new ArrayList<>();
        Consumer<RaidKitEvent.ListChanged> listener = seen::add;
        MinecraftForge.EVENT_BUS.addListener(net.minecraftforge.eventbus.api.EventPriority.NORMAL, false, RaidKitEvent.ListChanged.class, listener);
        String kit = freshId("evkit"), pack = freshId("evpack"), far = freshId("evfar");
        try {
            long ks = BspRaidKits.createKit(server, kit, "Events", BY).edited();
            BspRaidKits.setKit(server, kit, "price", "9", ks, BY);
            long ps = BspRaidKits.createPack(server, pack, "Events", BY).edited();
            BspRaidKits.deletePack(server, pack, ps, BY);
            List<String> got = seen.stream().map(e -> e.getPart() + " " + e.getId() + " " + e.getChange() + " " + e.getBy() + " " + e.isHeard()).toList();
            h.assertTrue(got.equals(List.of("KIT " + kit + " CREATED " + BY + " false", "KIT " + kit + " EDITED " + BY + " false",
                    "PACK " + pack + " CREATED " + BY + " false", "PACK " + pack + " DELETED " + BY + " false")), "each change here: " + got);
            // an admin in the KITS tab is named too
            seen.clear();
            RaidKit draft = RaidKits.kit(server, kit).copy();
            draft.description = "From the tab";
            h.assertTrue(RaidKits.saveKit(server, draft, false, "AdminName").ok() && seen.size() == 1 && seen.get(0).getBy().equals("AdminName"),
                    "the tab's save names the admin");
            // the network's lists: the kit edited there, a kit made there, the pack list unchanged
            seen.clear();
            CompoundTag lists = TagParser.parseTag(RaidKits.listsSnbt(server));
            ListTag kits = lists.getList("Kits", 10);
            for (int i = 0; i < kits.size(); i++) {
                CompoundTag k = kits.getCompound(i);
                if (k.getString("Id").equals(kit)) {
                    k.putString("Name", "Renamed");
                    k.putLong("Edited", k.getLong("Edited") + 10);
                }
            }
            RaidKit made = new RaidKit(far, "Far", 1);
            made.enabled = false;
            made.edited = 7;
            kits.add(made.save());
            RaidKits.applyNetworkLists(server, lists.toString());
            got = seen.stream().map(e -> e.getId() + " " + e.getChange() + " " + e.isHeard() + " '" + e.getBy() + "'").sorted().toList();
            List<String> want = new ArrayList<>(List.of(kit + " EDITED true ''", far + " CREATED true ''"));
            want.sort(null);
            h.assertTrue(got.equals(want), "heard: " + got);
            seen.clear();
            lists = TagParser.parseTag(RaidKits.listsSnbt(server));
            kits = lists.getList("Kits", 10);
            kits.removeIf(x -> ((CompoundTag) x).getString("Id").equals(far));
            RaidKits.applyNetworkLists(server, lists.toString());
            h.assertTrue(seen.size() == 1 && seen.get(0).getId().equals(far) && seen.get(0).getChange() == RaidKitEvent.ListChanged.Change.DELETED
                    && seen.get(0).isHeard(), "a delete heard: " + seen.size());
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
            throw new IllegalStateException(e);
        } finally {
            MinecraftForge.EVENT_BUS.unregister(listener);
            cleanup(server, List.of(), kit, pack, far);
        }
        h.succeed();
    }

    // ------------------------------------------------------------------ players' gear

    @GameTest(template = EMPTY, batch = BATCH)
    public void raid_staff_reads_a_players_gear_with_prices_stamps_and_items(GameTestHelper h) {
        MinecraftServer server = server(h);
        BspRaidKits.KitDetail k = kit(h, "readkit", 250, "pieces", row("minecraft:bow", 1), row("minecraft:arrow", 16));
        BspRaidKits.PackDetail pk = pack(h, "readpack", 30, 100);
        ServerPlayer p = player(h, 1_000);
        try {
            h.assertTrue(waiting(server, p.getUUID()) == BspRaidKits.Waiting.NONE, "nothing waits yet");
            h.assertTrue(buyKit(p, k.id()).ok(), "kit bought");
            AtomicReference<RaidKits.Outcome> o = new AtomicReference<>();
            RaidKits.buyPack(p, pk.id(), o::set);
            h.assertTrue(o.get().ok(), "pack bought");
            AtomicReference<Boolean> fresh = new AtomicReference<>();
            AtomicReference<BspRaidKits.Waiting> got = new AtomicReference<>();
            BspRaidKits.waitingOf(server, p.getUUID(), (w, f) -> {
                got.set(w);
                fresh.set(f);
            });
            BspRaidKits.Waiting w = got.get();
            h.assertTrue(w.hasKit() && w.kitId().equals(k.id()) && w.kitPrice() == 250 && w.kitCurrency().equals("pieces") && w.kitBoughtMs() > 0
                    && w.kitItems().size() == 2 && w.kitItems().get(1).count() == 16, "the kit: " + w);
            h.assertTrue(w.hasPack() && w.packSlots() == 30 && w.packPrice() == 100 && w.packBoughtMs() > 0, "the pack: " + w);
            h.assertTrue(Boolean.FALSE.equals(fresh.get()), "without network storage the answer is this server's copy");
        } finally {
            cleanup(server, List.of(p.getUUID()), k.id(), pk.id());
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void raid_staff_cancel_with_or_without_a_refund_names_the_bought_stamp(GameTestHelper h) {
        MinecraftServer server = server(h);
        BspRaidKits.KitDetail k = kit(h, "cankit", 400, "pieces", row("minecraft:iron_sword", 1));
        BspRaidKits.PackDetail pk = pack(h, "canpack", 20, 150);
        ServerPlayer p = player(h, 1_000);
        List<RaidKitEvent.Cancelled> seen = new ArrayList<>();
        Consumer<RaidKitEvent.Cancelled> listener = seen::add;
        MinecraftForge.EVENT_BUS.addListener(net.minecraftforge.eventbus.api.EventPriority.NORMAL, false, RaidKitEvent.Cancelled.class, listener);
        try {
            h.assertTrue(cancel(server, p.getUUID(), RaidKitEvent.Part.KIT, 0, true).key().equals("nothing"), "nothing to cancel");
            h.assertTrue(buyKit(p, k.id()).ok(), "kit bought");
            AtomicReference<RaidKits.Outcome> o = new AtomicReference<>();
            RaidKits.buyPack(p, pk.id(), o::set);
            h.assertTrue(o.get().ok() && BspBank.balance(server, p.getUUID()) == 450, "both bought: " + BspBank.balance(server, p.getUUID()));
            BspRaidKits.Waiting w = waiting(server, p.getUUID());
            h.assertTrue(cancel(server, p.getUUID(), RaidKitEvent.Part.KIT, w.kitBoughtMs() - 1, true).key().equals("stale"), "an old stamp is stale");
            BspRaidKits.Answer a = cancel(server, p.getUUID(), RaidKitEvent.Part.KIT, w.kitBoughtMs(), true);
            h.assertTrue(a.ok() && a.key().equals("cancelled") && a.id().equals(k.id()) && a.refunded() == 400 && a.refundCurrency().equals("pieces")
                    && a.edited() == 0, "cancelled with a refund: " + a);
            h.assertTrue(BspBank.balance(server, p.getUUID()) == 850, "400 paid back: " + BspBank.balance(server, p.getUUID()));
            BspRaidKits.Answer b = cancel(server, p.getUUID(), RaidKitEvent.Part.PACK, w.packBoughtMs(), false);
            h.assertTrue(b.ok() && b.refunded() == 0 && b.refundCurrency().isEmpty(), "the pack with no refund: " + b);
            h.assertTrue(BspBank.balance(server, p.getUUID()) == 850, "nothing paid back for it");
            h.assertTrue(BspRaidKits.waiting(p).isEmpty(), "nothing waits");
            h.assertTrue(seen.size() == 2 && seen.stream().allMatch(e -> e.isStaff() && e.getBy().equals(BY)), "two staff cancels told: " + seen.size());
            h.assertTrue(seen.get(0).getPart() == RaidKitEvent.Part.KIT && seen.get(1).getPart() == RaidKitEvent.Part.PACK, "kit, then pack");
        } finally {
            MinecraftForge.EVENT_BUS.unregister(listener);
            cleanup(server, List.of(p.getUUID()), k.id(), pk.id());
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void raid_staff_cancel_of_a_coin_kit_owes_the_coins_until_the_settle(GameTestHelper h) {
        MinecraftServer server = server(h);
        BspRaidKits.KitDetail k = kit(h, "coinkit", 6, "coins", row("minecraft:bread", 4));
        ServerPlayer p = player(h, 0);
        try {
            com.mrgregles.bsp_core.api.BspCoins.give(p, 10);
            int before = com.mrgregles.bsp_core.api.BspCoins.worth(p);
            h.assertTrue(buyKit(p, k.id()).ok(), "bought with coins");
            BspRaidKits.Answer a = cancel(server, p.getUUID(), RaidKitEvent.Part.KIT, waiting(server, p.getUUID()).kitBoughtMs(), true);
            h.assertTrue(a.ok() && a.refunded() == 6 && a.refundCurrency().equals("coins"), "6 coins paid back: " + a);
            // a mock player is not in the player list: owed, then handed over at the settle
            h.assertTrue(waiting(server, p.getUUID()).owedCoins() == 6, "owed: " + waiting(server, p.getUUID()));
            RaidKits.onSettle(p);
            h.assertTrue(com.mrgregles.bsp_core.api.BspCoins.worth(p) == before, "handed over: " + com.mrgregles.bsp_core.api.BspCoins.worth(p));
        } finally {
            cleanup(server, List.of(p.getUUID()), k.id());
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void raid_staff_gift_is_free_replaces_with_a_refund_and_pays_nothing_back_later(GameTestHelper h) {
        MinecraftServer server = server(h);
        BspRaidKits.KitDetail bought = kit(h, "paidkit", 300, "pieces", row("minecraft:iron_helmet", 1));
        BspRaidKits.KitDetail gift = kit(h, "giftkit", 900, "pieces", row("minecraft:diamond_sword", 1), row("minecraft:golden_apple", 2));
        ServerPlayer p = player(h, 1_000);
        List<RaidKitEvent.Bought> seen = new ArrayList<>();
        Consumer<RaidKitEvent.Bought> listener = seen::add;
        MinecraftForge.EVENT_BUS.addListener(net.minecraftforge.eventbus.api.EventPriority.NORMAL, false, RaidKitEvent.Bought.class, listener);
        try {
            h.assertTrue(buyKit(p, bought.id()).ok() && BspBank.balance(server, p.getUUID()) == 700, "a kit bought for 300");
            seen.clear();
            long at = waiting(server, p.getUUID()).kitBoughtMs();
            h.assertTrue(give(server, p.getUUID(), RaidKitEvent.Part.KIT, gift.id(), 0).key().equals("stale"), "0 says nothing waits: stale");
            BspRaidKits.Answer a = give(server, p.getUUID(), RaidKitEvent.Part.KIT, gift.id(), at);
            h.assertTrue(a.ok() && a.key().equals("given") && a.id().equals(gift.id()) && a.edited() > at && a.refunded() == 300, "given over it: " + a);
            h.assertTrue(BspBank.balance(server, p.getUUID()) == 1_000, "the bought one paid back, the gift free: " + BspBank.balance(server, p.getUUID()));
            BspRaidKits.Waiting w = waiting(server, p.getUUID());
            h.assertTrue(w.kitId().equals(gift.id()) && w.kitPrice() == 0 && w.kitItems().size() == 2 && w.kitBoughtMs() == a.edited(), "the gift waits: " + w);
            h.assertTrue(seen.size() == 1 && seen.get(0).isStaff() && seen.get(0).getBy().equals(BY) && seen.get(0).getId().equals(gift.id()), "a staff Bought");
            // the admin changes the kit afterwards: the gift keeps its items
            BspRaidKits.setKitItems(server, gift.id(), List.of(row("minecraft:stick", 1)), gift.edited(), BY);
            h.assertTrue(BspRaidKits.waiting(p).orElseThrow().kitItems().size() == 2, "the gift keeps the items it was given with");
            BspRaidKits.Answer c = cancel(server, p.getUUID(), RaidKitEvent.Part.KIT, w.kitBoughtMs(), true);
            h.assertTrue(c.ok() && c.refunded() == 0 && BspBank.balance(server, p.getUUID()) == 1_000, "a gift cancelled pays nothing back: " + c);
        } finally {
            MinecraftForge.EVENT_BUS.unregister(listener);
            cleanup(server, List.of(p.getUUID()), bought.id(), gift.id());
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void raid_staff_gift_of_a_switched_off_kit_or_a_pack_and_what_cant_be_given(GameTestHelper h) {
        MinecraftServer server = server(h);
        BspRaidKits.KitDetail off = kit(h, "offkit", 50, "pieces", row("minecraft:shield", 1));
        BspRaidKits.PackDetail pk = pack(h, "giftpack", 40, 500);
        String empty = freshId("emptykit");
        UUID away = UUID.randomUUID(); // a player who is not on this server
        try {
            long st = BspRaidKits.setKitEnabled(server, off.id(), false, off.edited(), BY).edited();
            h.assertTrue(st > 0, "switched off");
            BspRaidKits.Answer a = give(server, away, RaidKitEvent.Part.KIT, off.id(), 0);
            h.assertTrue(a.ok(), "a switched-off kit can be given, to a player who is away: " + a);
            BspRaidKits.Answer b = give(server, away, RaidKitEvent.Part.PACK, pk.id(), 0);
            h.assertTrue(b.ok() && b.refunded() == 0, "a pack: " + b);
            BspRaidKits.Waiting w = waiting(server, away);
            h.assertTrue(w.kitId().equals(off.id()) && w.packId().equals(pk.id()) && w.packSlots() == 40 && w.packPrice() == 0, "both wait: " + w);
            BspRaidKits.createKit(server, empty, "Empty", BY);
            h.assertTrue(give(server, away, RaidKitEvent.Part.KIT, empty, w.kitBoughtMs()).key().equals("no_items"), "an empty kit can't be given");
            h.assertTrue(give(server, away, RaidKitEvent.Part.KIT, "no_such_kit", w.kitBoughtMs()).key().equals("no_kit"), "no such kit");
            h.assertTrue(give(server, away, RaidKitEvent.Part.PACK, "no_such_pack", w.packBoughtMs()).key().equals("no_pack"), "no such pack");
            h.assertTrue(give(server, away, RaidKitEvent.Part.PACK, off.id(), w.packBoughtMs()).key().equals("no_pack"), "a kit's id is no pack");
            BspRaidKits.Answer c = cancel(server, away, RaidKitEvent.Part.PACK, w.packBoughtMs(), true);
            h.assertTrue(c.ok() && c.id().equals(pk.id()) && c.refunded() == 0, "the free pack cancelled: " + c);
        } finally {
            cleanup(server, List.of(away), off.id(), pk.id(), empty);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void raid_staff_actions_wait_while_the_player_is_buying(GameTestHelper h) {
        MinecraftServer server = server(h);
        BspRaidKits.KitDetail k = kit(h, "busykit", 10, "pieces", row("minecraft:apple", 1));
        UUID away = UUID.randomUUID();
        try {
            RaidKits.markBusyForTest(away, true);
            h.assertTrue(give(server, away, RaidKitEvent.Part.KIT, k.id(), 0).key().equals("busy"), "a gift waits for the purchase");
            h.assertTrue(cancel(server, away, RaidKitEvent.Part.KIT, 1, true).key().equals("busy"), "so does a cancel");
            RaidKits.markBusyForTest(away, false);
            h.assertTrue(give(server, away, RaidKitEvent.Part.KIT, k.id(), 0).ok(), "then it goes through");
        } finally {
            RaidKits.markBusyForTest(away, false);
            cleanup(server, List.of(away), k.id());
        }
        h.succeed();
    }
}
