package com.mrgregles.bsp_core.gametest;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.api.BspBank;
import com.mrgregles.bsp_core.api.BspCoins;
import com.mrgregles.bsp_core.api.BspRaidKits;
import com.mrgregles.bsp_core.raid.RaidGear;
import com.mrgregles.bsp_core.raid.RaidKit;
import com.mrgregles.bsp_core.raid.RaidKitGuard;
import com.mrgregles.bsp_core.raid.RaidKits;
import com.mrgregles.bsp_core.raid.RaidLedger;
import com.mrgregles.bsp_core.raid.RaidMark;
import com.mrgregles.bsp_core.raid.RaidPack;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicReference;

/**
 * GameTests for raid kits and extraction packs (Region Guard request RG-C18): buying, replacing and cancelling with refunds in pieces
 * and coins, {@code take} all or nothing with the KIT mark, {@code putBack}, the admin's lists, the KIT mark's sinks, removal across
 * the player's inventories, and the resets. Batch {@code raid_kits}. Mock players are not in the server's player list, so coins paid
 * back to them are owed and handed over at their settle. Every kit, pack and gear row a test makes goes in a {@code finally}.
 */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class RaidKitGameTests {
    private static final String EMPTY = "empty", BATCH = "raid_kits";

    private static MinecraftServer server(GameTestHelper h) {
        return h.getLevel().getServer();
    }

    private static String freshId(String prefix) {
        String id = (prefix + "_" + Long.toString(System.nanoTime() % 1_000_000_000L, 36)).toLowerCase(Locale.ROOT);
        return id.substring(0, Math.min(24, id.length()));
    }

    private static RaidKit kit(GameTestHelper h, String prefix, long price, boolean coins, ItemStack... items) {
        RaidKit k = new RaidKit(freshId(prefix), prefix.toUpperCase(Locale.ROOT), System.currentTimeMillis());
        for (ItemStack s : items) {
            k.items.add(s);
        }
        k.price = price;
        k.coins = coins;
        RaidKits.Outcome o = RaidKits.saveKit(server(h), k, true);
        h.assertTrue(o.ok(), "kit " + k.id + " saved: " + o.key());
        return RaidKits.kit(server(h), k.id);
    }

    private static RaidPack pack(GameTestHelper h, String prefix, int slots, long price) {
        RaidPack p = new RaidPack(freshId(prefix), prefix.toUpperCase(Locale.ROOT), System.currentTimeMillis());
        p.slots = slots;
        p.price = price;
        RaidKits.Outcome o = RaidKits.savePack(server(h), p, true);
        h.assertTrue(o.ok(), "pack " + p.id + " saved: " + o.key());
        return RaidKits.pack(server(h), p.id);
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
        h.assertTrue(BspBank.balance(server(h), p.getUUID()) == pieces, "starts with " + pieces + " pieces: " + BspBank.balance(server(h), p.getUUID()));
        return p;
    }

    private static RaidKits.Outcome buyKit(ServerPlayer p, String id) {
        AtomicReference<RaidKits.Outcome> out = new AtomicReference<>();
        RaidKits.buyKit(p, id, out::set);
        return out.get();
    }

    private static RaidKits.Outcome buyPack(ServerPlayer p, String id) {
        AtomicReference<RaidKits.Outcome> out = new AtomicReference<>();
        RaidKits.buyPack(p, id, out::set);
        return out.get();
    }

    private static void cleanup(MinecraftServer server, ServerPlayer p, String... ids) {
        for (String id : ids) {
            RaidKits.deleteKit(server, id, -1);
            RaidKits.deletePack(server, id, -1);
        }
        if (p != null) {
            RaidKits.forget(server, p.getUUID());
        }
    }

    // ------------------------------------------------------------------ buying

    @GameTest(template = EMPTY, batch = BATCH)
    public void raid_kit_bought_with_pieces_waits_with_its_items_and_is_charged(GameTestHelper h) {
        MinecraftServer server = server(h);
        RaidKit k = kit(h, "raider", 400, false, new ItemStack(Items.IRON_SWORD), new ItemStack(Items.ARROW, 32));
        ServerPlayer p = player(h, 1_000);
        try {
            RaidKits.Outcome o = buyKit(p, k.id);
            h.assertTrue(o != null && o.ok(), "bought: " + (o == null ? "no answer" : o.key()));
            h.assertTrue(BspBank.balance(server, p.getUUID()) == 600, "400 pieces taken: " + BspBank.balance(server, p.getUUID()));
            var w = BspRaidKits.waiting(p).orElseThrow();
            h.assertTrue(w.kitId().equals(k.id) && w.kitItems().size() == 2 && !w.hasPack() && w.packSlots() == 0, "waiting: " + w);
            h.assertTrue(w.kitItems().stream().noneMatch(RaidMark::isKitItem), "waiting items carry no mark yet");
            h.assertTrue(buyKit(p, k.id).key().equals("already"), "the same kit twice is refused");
            h.assertTrue(BspBank.balance(server, p.getUUID()) == 600, "and costs nothing");
        } finally {
            cleanup(server, p, k.id);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void raid_kit_bought_again_replaces_the_waiting_one_and_pays_it_back(GameTestHelper h) {
        MinecraftServer server = server(h);
        RaidKit a = kit(h, "scav", 300, false, new ItemStack(Items.LEATHER_HELMET));
        RaidKit b = kit(h, "vanguard", 500, false, new ItemStack(Items.DIAMOND_SWORD));
        ServerPlayer p = player(h, 1_000);
        try {
            h.assertTrue(buyKit(p, a.id).ok(), "first kit");
            h.assertTrue(BspBank.balance(server, p.getUUID()) == 700, "300 taken");
            h.assertTrue(buyKit(p, b.id).ok(), "second kit");
            h.assertTrue(BspBank.balance(server, p.getUUID()) == 500, "500 taken, 300 paid back: " + BspBank.balance(server, p.getUUID()));
            h.assertTrue(BspRaidKits.waiting(p).orElseThrow().kitId().equals(b.id), "only the second waits");
        } finally {
            cleanup(server, p, a.id, b.id);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void raid_kit_cancel_pays_back_in_full_and_short_money_is_refused(GameTestHelper h) {
        MinecraftServer server = server(h);
        RaidKit k = kit(h, "dear", 900, false, new ItemStack(Items.SHIELD));
        ServerPlayer p = player(h, 500);
        try {
            RaidKits.Outcome short_ = buyKit(p, k.id);
            h.assertTrue(!short_.ok() && short_.key().equals("short_pieces") && BspBank.balance(server, p.getUUID()) == 500, "500 can't pay 900: " + short_.key());
            h.assertTrue(BspRaidKits.waiting(p).isEmpty(), "nothing waits");
            BspBank.credit(server, p.getUUID(), 500, "test", "more", ok -> {});
            h.assertTrue(buyKit(p, k.id).ok() && BspBank.balance(server, p.getUUID()) == 100, "bought with 1000");
            RaidKits.Outcome c = RaidKits.cancelKit(p);
            h.assertTrue(c.ok() && BspBank.balance(server, p.getUUID()) == 1_000, "cancel pays all 900 back: " + BspBank.balance(server, p.getUUID()));
            h.assertTrue(BspRaidKits.waiting(p).isEmpty(), "nothing waits after cancel");
            h.assertTrue(RaidKits.cancelKit(p).key().equals("nothing"), "nothing more to cancel");
        } finally {
            cleanup(server, p, k.id);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void raid_kit_in_coins_takes_coins_and_pays_them_back(GameTestHelper h) {
        MinecraftServer server = server(h);
        RaidKit k = kit(h, "coinkit", 8, true, new ItemStack(Items.BREAD, 4));
        ServerPlayer p = player(h, 0);
        try {
            BspCoins.give(p, 20);
            int before = BspCoins.worth(p);
            h.assertTrue(before >= 20, "carries coins: " + before);
            h.assertTrue(buyKit(p, k.id).ok() && BspCoins.worth(p) == before - 8, "8 copper taken: " + BspCoins.worth(p));
            RaidKits.Outcome c = RaidKits.cancelKit(p);
            // a mock player is not in the player list: the coins are owed and handed over at the settle
            h.assertTrue(c.ok() && RaidLedger.get(server).gear(p.getUUID()).owedCoins == 8, "owed 8 coins");
            RaidKits.onSettle(p);
            h.assertTrue(BspCoins.worth(p) == before, "paid back at the settle: " + BspCoins.worth(p));
            h.assertTrue(RaidLedger.get(server).gear(p.getUUID()) == null, "nothing left owed or waiting");
            p.getInventory().clearContent();
            h.assertTrue(buyKit(p, k.id).key().equals("short_coins"), "no coins carried: refused");
        } finally {
            cleanup(server, p, k.id);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void raid_pack_bought_replaced_and_cancelled_with_refunds(GameTestHelper h) {
        MinecraftServer server = server(h);
        RaidPack small = pack(h, "satchel", 27, 300);
        RaidPack big = pack(h, "duffel", 45, 650);
        ServerPlayer p = player(h, 2_000);
        try {
            h.assertTrue(buyPack(p, small.id).ok() && BspBank.balance(server, p.getUUID()) == 1_700, "satchel bought");
            var w = BspRaidKits.waiting(p).orElseThrow();
            h.assertTrue(w.packId().equals(small.id) && w.packSlots() == 27 && !w.hasKit(), "a pack and no kit: " + w);
            h.assertTrue(buyPack(p, big.id).ok() && BspBank.balance(server, p.getUUID()) == 1_350, "duffel replaces it, satchel paid back: " + BspBank.balance(server, p.getUUID()));
            h.assertTrue(BspRaidKits.waiting(p).orElseThrow().packSlots() == 45, "45 slots wait");
            h.assertTrue(RaidKits.cancelPack(p).ok() && BspBank.balance(server, p.getUUID()) == 2_000, "cancel pays 650 back");
        } finally {
            cleanup(server, p, small.id, big.id);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void raid_kit_free_and_switched_off_ones(GameTestHelper h) {
        MinecraftServer server = server(h);
        RaidKit free = kit(h, "freebie", 0, false, new ItemStack(Items.STONE_SWORD));
        ServerPlayer p = player(h, 0);
        try {
            h.assertTrue(buyKit(p, free.id).ok(), "a free kit with no money");
            RaidKit off = free.copy();
            off.enabled = false;
            h.assertTrue(RaidKits.saveKit(server, off, false).ok(), "switched off");
            RaidKits.cancelKit(p);
            h.assertTrue(buyKit(p, free.id).key().equals("no_kit"), "a switched-off kit is not for sale");
        } finally {
            cleanup(server, p, free.id);
        }
        h.succeed();
    }

    // ------------------------------------------------------------------ the raid

    @GameTest(template = EMPTY, batch = BATCH)
    public void raid_take_uses_up_kit_and_pack_together_with_marked_items(GameTestHelper h) {
        MinecraftServer server = server(h);
        RaidKit k = kit(h, "taken", 100, false, new ItemStack(Items.IRON_CHESTPLATE), new ItemStack(Items.GOLDEN_APPLE, 3));
        RaidPack pk = pack(h, "takepack", 30, 100);
        ServerPlayer p = player(h, 500);
        try {
            h.assertTrue(BspRaidKits.take(p).isEmpty(), "nothing waits: an empty Taken");
            h.assertTrue(buyKit(p, k.id).ok() && buyPack(p, pk.id).ok(), "both bought");
            BspRaidKits.Taken t = BspRaidKits.take(p);
            h.assertTrue(t.kitId().equals(k.id) && t.packId().equals(pk.id) && t.packSlots() == 30 && t.markedItems().size() == 2, "both taken: " + t);
            h.assertTrue(t.markedItems().stream().allMatch(s -> RaidMark.isMarked(s) && RaidMark.kitOf(s).equals(k.id)), "every item carries the mark of its kit");
            h.assertTrue(t.markedItems().get(1).getCount() == 3 && t.markedItems().get(1).is(Items.GOLDEN_APPLE), "counts kept");
            h.assertTrue(BspRaidKits.waiting(p).isEmpty() && BspRaidKits.take(p).isEmpty(), "used up: nothing waits, a second take is empty");
            h.assertTrue(BspBank.balance(server, p.getUUID()) == 300, "nothing paid back by the take");
            // a raider who could not be brought in gets it back unchanged
            BspRaidKits.putBack(server, p.getUUID(), t);
            var w = BspRaidKits.waiting(p).orElseThrow();
            h.assertTrue(w.kitId().equals(k.id) && w.packId().equals(pk.id) && w.packSlots() == 30 && w.kitItems().size() == 2, "put back: " + w);
            h.assertTrue(w.kitItems().stream().noneMatch(RaidMark::isKitItem), "waiting items unmarked again");
        } finally {
            cleanup(server, p, k.id, pk.id);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void raid_put_back_over_a_new_purchase_pays_the_old_one_back(GameTestHelper h) {
        MinecraftServer server = server(h);
        RaidKit a = kit(h, "oldkit", 200, false, new ItemStack(Items.BOW));
        RaidKit b = kit(h, "newkit", 300, false, new ItemStack(Items.CROSSBOW));
        ServerPlayer p = player(h, 1_000);
        try {
            h.assertTrue(buyKit(p, a.id).ok(), "a bought");
            BspRaidKits.Taken t = BspRaidKits.take(p);
            h.assertTrue(buyKit(p, b.id).ok() && BspBank.balance(server, p.getUUID()) == 500, "b bought after the take");
            BspRaidKits.putBack(server, p.getUUID(), t);
            h.assertTrue(BspRaidKits.waiting(p).orElseThrow().kitId().equals(b.id), "b stays");
            h.assertTrue(BspBank.balance(server, p.getUUID()) == 700, "a paid back instead: " + BspBank.balance(server, p.getUUID()));
        } finally {
            cleanup(server, p, a.id, b.id);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void raid_put_back_twice_changes_nothing_and_pays_nothing(GameTestHelper h) {
        MinecraftServer server = server(h);
        RaidKit k = kit(h, "twice", 200, false, new ItemStack(Items.BOW));
        RaidPack pk = pack(h, "twicepack", 20, 100);
        ServerPlayer p = player(h, 1_000);
        try {
            h.assertTrue(buyKit(p, k.id).ok() && buyPack(p, pk.id).ok() && BspBank.balance(server, p.getUUID()) == 700, "both bought");
            BspRaidKits.Taken t = BspRaidKits.take(p);
            BspRaidKits.putBack(server, p.getUUID(), t);
            BspRaidKits.putBack(server, p.getUUID(), t);
            var w = BspRaidKits.waiting(p).orElseThrow();
            h.assertTrue(w.kitId().equals(k.id) && w.packId().equals(pk.id), "waiting once");
            h.assertTrue(BspBank.balance(server, p.getUUID()) == 700, "a repeated put back pays nothing: " + BspBank.balance(server, p.getUUID()));
        } finally {
            cleanup(server, p, k.id, pk.id);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void raid_kit_bought_keeps_its_items_when_the_admin_edits_or_deletes_it(GameTestHelper h) {
        MinecraftServer server = server(h);
        RaidKit k = kit(h, "snap", 0, false, new ItemStack(Items.IRON_SWORD));
        ServerPlayer p = player(h, 0);
        try {
            h.assertTrue(buyKit(p, k.id).ok(), "bought");
            RaidKit edit = k.copy();
            edit.items.clear();
            edit.items.add(new ItemStack(Items.WOODEN_SWORD));
            h.assertTrue(RaidKits.saveKit(server, edit, false).ok(), "edited");
            h.assertTrue(RaidKits.saveKit(server, edit, false).key().equals("stale"), "a save from the old stamp is stale");
            h.assertTrue(BspRaidKits.waiting(p).orElseThrow().kitItems().get(0).is(Items.IRON_SWORD), "the bought items stay");
            h.assertTrue(RaidKits.deleteKit(server, k.id, -1).ok(), "deleted");
            BspRaidKits.Taken t = BspRaidKits.take(p);
            h.assertTrue(t.kitId().equals(k.id) && t.markedItems().get(0).is(Items.IRON_SWORD), "handed out as bought");
        } finally {
            cleanup(server, p, k.id);
        }
        h.succeed();
    }

    // ------------------------------------------------------------------ the admin's lists

    @GameTest(template = EMPTY, batch = BATCH)
    public void raid_kit_lists_refuse_bad_kits_and_packs(GameTestHelper h) {
        MinecraftServer server = server(h);
        String id = freshId("check");
        try {
            RaidKit coins = new RaidKit(id, "Coins", 0);
            coins.items.add(new ItemStack(com.mrgregles.bsp_core.registry.ModItems.SHATTER_TOTEM.get()));
            h.assertTrue(RaidKits.saveKit(server, coins, true).key().equals("money_item"), "no totems in a raid kit");
            RaidKit marked = new RaidKit(id, "Marked", 0);
            marked.items.add(RaidMark.mark(new ItemStack(Items.APPLE), "other"));
            h.assertTrue(RaidKits.saveKit(server, marked, true).key().equals("marked_item"), "no marked gear in a raid kit");
            RaidKit none = new RaidKit(id, "Empty", 0);
            h.assertTrue(RaidKits.saveKit(server, none, true).key().equals("no_items"), "a raid kit needs items");
            RaidPack small = new RaidPack(id, "Small", 0);
            small.slots = 13;
            h.assertTrue(RaidKits.savePack(server, small, true).key().equals("bad_slots"), "13 slots is below a pack");
            small.slots = 65;
            h.assertTrue(RaidKits.savePack(server, small, true).key().equals("bad_slots"), "65 is above");
            small.slots = 64;
            h.assertTrue(RaidKits.savePack(server, small, true).ok(), "64 is fine");
            RaidKit clash = new RaidKit(id, "Clash", 0);
            clash.items.add(new ItemStack(Items.APPLE));
            h.assertTrue(RaidKits.saveKit(server, clash, true).key().equals("id_taken"), "a kit can't take a pack's id");
            h.assertTrue(BspRaidKits.packs(server).stream().anyMatch(pi -> pi.id().equals(id) && pi.slots() == 64), "listed by the api");
        } finally {
            cleanup(server, null, id);
        }
        h.succeed();
    }

    // ------------------------------------------------------------------ the KIT mark

    @GameTest(template = EMPTY, batch = BATCH)
    public void raid_mark_is_read_from_the_tag_alone_and_inside_containers(GameTestHelper h) {
        ItemStack plain = new ItemStack(Items.IRON_SWORD);
        ItemStack marked = RaidMark.mark(new ItemStack(Items.IRON_SWORD), "raider");
        h.assertTrue(!BspRaidKits.isKitItem(plain) && BspRaidKits.isKitItem(marked), "marked or not");
        h.assertTrue(marked.getTag().getCompound(BspRaidKits.MARK_TAG).getString("kit").equals("raider"), "the tag key and its kit");
        h.assertTrue(!ItemStack.isSameItemSameTags(plain, marked), "never stacks with an unmarked one");
        // a shulker box holding a marked stack counts too
        ItemStack box = new ItemStack(Items.SHULKER_BOX);
        CompoundTag inner = marked.save(new CompoundTag());
        inner.putByte("Slot", (byte) 0);
        ListTag list = new ListTag();
        list.add(inner);
        CompoundTag bet = new CompoundTag();
        bet.put("Items", list);
        box.getOrCreateTag().put("BlockEntityTag", bet);
        h.assertTrue(BspRaidKits.isKitItem(box) && !RaidMark.isMarked(box), "a box holding kit gear");
        h.assertTrue(!BspRaidKits.isKitItem(ItemStack.EMPTY), "empty");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void raid_kit_items_are_removed_from_every_inventory(GameTestHelper h) {
        ServerPlayer p = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        p.getInventory().setItem(0, RaidMark.mark(new ItemStack(Items.IRON_SWORD), "k"));
        p.getInventory().setItem(5, new ItemStack(Items.APPLE, 5));
        p.getInventory().setItem(20, RaidMark.mark(new ItemStack(Items.ARROW, 16), "k"));
        p.setItemSlot(EquipmentSlot.HEAD, RaidMark.mark(new ItemStack(Items.IRON_HELMET), "k"));
        p.setItemSlot(EquipmentSlot.OFFHAND, RaidMark.mark(new ItemStack(Items.SHIELD), "k"));
        p.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.LEATHER_BOOTS));
        p.getEnderChestInventory().setItem(3, RaidMark.mark(new ItemStack(Items.GOLDEN_APPLE), "k"));
        p.getEnderChestInventory().setItem(4, new ItemStack(Items.DIAMOND));
        p.inventoryMenu.getCraftSlots().setItem(1, RaidMark.mark(new ItemStack(Items.STICK), "k"));
        p.containerMenu.setCarried(RaidMark.mark(new ItemStack(Items.BREAD), "k"));
        int n = BspRaidKits.removeKitItems(p);
        h.assertTrue(n == 7, "7 marked stacks went: " + n);
        h.assertTrue(p.getInventory().getItem(5).is(Items.APPLE) && p.getItemBySlot(EquipmentSlot.FEET).is(Items.LEATHER_BOOTS)
                && p.getEnderChestInventory().getItem(4).is(Items.DIAMOND), "their own things stay");
        h.assertTrue(p.getInventory().getItem(0).isEmpty() && p.getItemBySlot(EquipmentSlot.HEAD).isEmpty() && p.getItemBySlot(EquipmentSlot.OFFHAND).isEmpty()
                && p.getEnderChestInventory().getItem(3).isEmpty() && p.inventoryMenu.getCraftSlots().getItem(1).isEmpty() && p.containerMenu.getCarried().isEmpty(),
                "inventory, armour, offhand, ender chest, crafting grid and cursor emptied of kit gear");
        h.assertTrue(BspRaidKits.removeKitItems(p) == 0, "nothing left");
        // the login settle does the same
        p.getInventory().setItem(2, RaidMark.mark(new ItemStack(Items.IRON_AXE), "k"));
        RaidKitGuard.onSettle(p);
        h.assertTrue(p.getInventory().getItem(2).isEmpty(), "the settle removes restored kit gear");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void raid_kit_gear_goes_into_no_container_or_crafting_slot(GameTestHelper h) {
        ServerPlayer p = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        ItemStack gear = RaidMark.mark(new ItemStack(Items.IRON_INGOT, 4), "k");
        SimpleContainer chest = new SimpleContainer(27);
        h.assertTrue(!new Slot(chest, 0, 0, 0).mayPlace(gear) && new Slot(chest, 0, 0, 0).mayPlace(new ItemStack(Items.IRON_INGOT)), "a chest slot refuses kit gear only");
        h.assertTrue(new Slot(p.getInventory(), 0, 0, 0).mayPlace(gear), "the player's own inventory takes it");
        // gear already in an open container's slot is handed back
        ChestMenu menu = ChestMenu.threeRows(1, p.getInventory(), chest);
        chest.setItem(4, gear.copy());
        p.containerMenu = menu;
        try {
            RaidKitGuard.ejectFromForeignSlots(p);
            h.assertTrue(chest.getItem(4).isEmpty(), "taken out of the chest");
            h.assertTrue(p.getInventory().contains(gear), "and given back to the player");
        } finally {
            p.containerMenu = p.inventoryMenu;
        }
        // a crafting result made from kit gear carries the mark
        TransientCraftingContainer grid = new TransientCraftingContainer(p.inventoryMenu, 2, 2);
        grid.setItem(0, RaidMark.mark(new ItemStack(Items.IRON_INGOT), "k"));
        ItemStack result = new ItemStack(Items.IRON_NUGGET, 9);
        MinecraftForge.EVENT_BUS.post(new PlayerEvent.ItemCraftedEvent(p, result, grid));
        h.assertTrue(RaidMark.isMarked(result) && RaidMark.kitOf(result).equals("k"), "the crafted nuggets are kit gear too");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void raid_kit_gear_is_refused_by_every_sink(GameTestHelper h) {
        MinecraftServer server = server(h);
        ItemStack apple = new ItemStack(Items.APPLE, 4);
        ItemStack gear = RaidMark.mark(new ItemStack(Items.APPLE, 4), "k");
        h.assertTrue(com.mrgregles.bsp_core.market.Market.refused(gear) && !com.mrgregles.bsp_core.market.Market.refused(apple),
                "trades, the Trade Post, the market and buy orders (Market.refused)");
        h.assertTrue(!com.mrgregles.bsp_core.bank.DepositBox.allowed(gear) && com.mrgregles.bsp_core.bank.DepositBox.allowed(apple), "the safety deposit box");
        // a shop that buys apples
        String shopId = freshId("rkshop");
        com.mrgregles.bsp_core.shop.Shop shop = ShopTestKit.on(server, shopId, "Raid sink test", com.mrgregles.bsp_core.shop.Shop.Kind.SHOP);
        try {
            var card = new com.mrgregles.bsp_core.shop.ShopItem();
            card.stack = new ItemStack(Items.APPLE);
            card.sell = 2;
            card.matchItem = true;
            int at = shop.add(card);
            com.mrgregles.bsp_core.shop.Shops.save(server, shop);
            h.assertTrue(com.mrgregles.bsp_core.shop.Shops.sells(shop, at, apple) && !com.mrgregles.bsp_core.shop.Shops.sells(shop, at, gear), "shops that buy");
        } finally {
            com.mrgregles.bsp_core.shop.Shops.delete(server, shopId);
        }
        BlockPos pos = h.absolutePos(new BlockPos(1, 2, 1));
        var crucible = new com.mrgregles.bsp_core.machine.TetriumCrucibleBlockEntity(pos, com.mrgregles.bsp_core.registry.ModBlocks.TETRIUM_CRUCIBLE.get().defaultBlockState());
        boolean anySlot = false;
        for (int i = 0; i < crucible.getItems().getSlots(); i++) {
            anySlot |= crucible.getItems().isItemValid(i, RaidMark.mark(new ItemStack(Items.LAVA_BUCKET), "k"))
                    || crucible.getItems().isItemValid(i, RaidMark.mark(new ItemStack(Items.COAL), "k"));
        }
        h.assertTrue(!anySlot, "machines");
        var lead = new com.mrgregles.bsp_core.shield.LeadLinedChestBlockEntity(pos, com.mrgregles.bsp_core.registry.ModBlocks.LEAD_LINED_CHEST.get().defaultBlockState());
        h.assertTrue(!lead.items().isItemValid(0, gear) && lead.items().isItemValid(0, apple), "the Lead-Lined Chest");
        com.mrgregles.bsp_core.kit.Kit k = new com.mrgregles.bsp_core.kit.Kit("rk_probe", "probe", 0);
        k.items.add(gear);
        h.assertTrue(com.mrgregles.bsp_core.kit.Kits.badItem(k) == 0, "normal kits (FROM INVENTORY, FROM HAND, the kit api)");
        h.succeed();
    }

    // ------------------------------------------------------------------ resets

    @GameTest(template = EMPTY, batch = BATCH)
    public void raid_gear_is_forgotten_by_a_player_reset_with_no_refund(GameTestHelper h) {
        MinecraftServer server = server(h);
        RaidKit k = kit(h, "resetkit", 100, false, new ItemStack(Items.APPLE));
        ServerPlayer p = player(h, 500);
        try {
            h.assertTrue(buyKit(p, k.id).ok(), "bought");
            RaidKits.forget(server, p.getUUID());
            h.assertTrue(BspRaidKits.waiting(p).isEmpty() && BspBank.balance(server, p.getUUID()) == 400, "gone, nothing paid back (the reset takes the account too)");
        } finally {
            cleanup(server, p, k.id);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void raid_gear_saves_and_loads_unchanged(GameTestHelper h) {
        RaidGear g = new RaidGear();
        RaidKit k = new RaidKit("roundtrip", "Round", 0);
        k.items.add(new ItemStack(Items.DIAMOND_SWORD));
        k.price = 77;
        k.coins = true;
        g.setKit(k, 1234L);
        RaidPack pk = new RaidPack("rtpack", "Pack", 0);
        pk.slots = 40;
        pk.price = 9;
        g.setPack(pk, 5678L);
        g.owedCoins = 3;
        RaidGear back = RaidGear.load(g.save());
        h.assertTrue(back.kitId.equals("roundtrip") && back.kitCoins && back.kitPrice == 77 && back.kitItems.get(0).is(Items.DIAMOND_SWORD) && back.kitBoughtMs == 1234L,
                "the kit half");
        h.assertTrue(back.packId.equals("rtpack") && back.packSlots == 40 && back.packPrice == 9 && back.owedCoins == 3, "the pack half and owed coins");
        h.assertTrue(List.of(RaidKit.load(k.save()).coins, RaidPack.load(pk.save()).slots == 40).equals(List.of(true, true)), "kits and packs too");
        h.succeed();
    }
}
