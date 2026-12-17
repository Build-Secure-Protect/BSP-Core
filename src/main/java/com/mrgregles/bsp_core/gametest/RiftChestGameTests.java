package com.mrgregles.bsp_core.gametest;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.admin.SeasonData;
import com.mrgregles.bsp_core.raid.RaidMark;
import com.mrgregles.bsp_core.riftchest.LocalRiftBackend;
import com.mrgregles.bsp_core.riftchest.RiftInbox;
import com.mrgregles.bsp_core.riftchest.RiftRules;
import com.mrgregles.bsp_core.riftchest.RiftStore;
import com.mrgregles.bsp_core.riftchest.RiftStores;
import com.mrgregles.bsp_core.team.Teams;
import net.minecraft.ChatFormatting;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.GameType;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.UUID;
import java.util.function.Consumer;

/**
 * GameTests for the Rift Chest's store (vault note "Team Ender Chest - Brief", task EC-1): one store per team, none without a team;
 * forbidden items refused; a row of slots per Slot Upgrade; a store held open on another server queues piped items until it is free,
 * and the queue takes no more than its stacks; a disbanded team's store waits for the leader's next team, then goes to the leader as
 * items owed; a season reset empties the stores. Each test has its own batch and an in-memory backend: the backend and the stores held
 * here are global, and tests in one batch run side by side.
 */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class RiftChestGameTests {
    private static final String EMPTY = "empty";

    static String name(String prefix) {
        String n = prefix + " " + Long.toString(System.nanoTime() % 1_000_000_000L, 36);
        return n.substring(0, Math.min(16, n.length()));
    }

    private static Item item(String id) {
        return ForgeRegistries.ITEMS.getValue(new ResourceLocation(BSPCore.MODID, id));
    }

    /** Opens synchronously (the in-memory backend answers at once). */
    static RiftStores.Opened open(MinecraftServer server, ServerPlayer p) {
        RiftStores.Opened[] got = {null};
        RiftStores.open(server, p.getUUID(), p.getGameProfile().getName(), o -> got[0] = o);
        if (got[0] == null) {
            throw new IllegalStateException("the open did not answer at once");
        }
        return got[0];
    }

    static int count(RiftStore s, Item item) {
        return s.contents().stream().filter(x -> x.is(item)).mapToInt(ItemStack::getCount).sum();
    }

    static void disbandIfIn(ServerPlayer p) {
        if (Teams.teamOf(p.server, p.getUUID()) != null) {
            Teams.disband(p);
        }
    }

    /** Runs {@code body} with an in-memory backend; the teams of {@code players} are disbanded before the backend is put back. */
    private static void withBackend(LocalRiftBackend b, Consumer<LocalRiftBackend> body, ServerPlayer... players) {
        RiftStores.useBackend(b);
        try {
            body.accept(b);
        } finally {
            for (ServerPlayer p : players) {
                disbandIfIn(p);
            }
            RiftStores.forgetAllForTest();
            RiftStores.useBackend(null);
        }
    }

    @GameTest(template = EMPTY, batch = "rift_a")
    public void rift_members_share_one_store_and_no_team_has_none(GameTestHelper h) {
        ServerPlayer lead = MockPlayers.serverPlayer(h, GameType.SURVIVAL), mate = MockPlayers.serverPlayer(h, GameType.SURVIVAL),
                loner = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        MinecraftServer server = lead.server;
        withBackend(LocalRiftBackend.inMemory(), b -> {
            h.assertTrue(Teams.create(lead, name("Rift"), ChatFormatting.AQUA).ok(), "the team is made");
            h.assertTrue(Teams.invite(lead, mate).ok() && Teams.accept(mate).ok(), "the teammate joins");
            UUID team = Teams.teamOf(server, lead.getUUID()).id;
            RiftStores.Opened a = open(server, lead);
            h.assertTrue(a.answer() == RiftStores.Answer.OPENED && team.equals(a.team()), "the leader opens the team's store, got " + a.answer());
            h.assertTrue(RiftStores.offer(server, team, new ItemStack(Items.DIAMOND, 5), false).isEmpty(), "five diamonds go in");
            RiftStores.Opened m = open(server, mate);
            h.assertTrue(m.store() == a.store() && count(m.store(), Items.DIAMOND) == 5, "the teammate sees the same store with the diamonds");
            h.assertTrue(open(server, loner).answer() == RiftStores.Answer.NO_TEAM, "a player with no team has no store");
            RiftStores.viewerLeft(server, team, lead.getUUID());
            h.assertTrue(RiftStores.live(team) != null, "the store stays held while a teammate looks at it");
            RiftStores.viewerLeft(server, team, mate.getUUID());
            h.assertTrue(RiftStores.live(team) == null, "the last viewer gone, the store is written and let go");
            RiftStores.Opened again = open(server, mate);
            h.assertTrue(again.answer() == RiftStores.Answer.OPENED && count(again.store(), Items.DIAMOND) == 5, "opened again, the diamonds were kept");
            RiftStores.viewerLeft(server, team, mate.getUUID());
        }, lead, mate);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "rift_b")
    public void rift_store_refuses_totems_coins_and_kit_gear(GameTestHelper h) {
        String[] refused = {"shatter_totem", "decoy_totem", "copper_shatter_coin", "gold_shatter_coin", "diamond_shatter_coin", "netherite_shatter_coin", "illyrium_shatter_coin"};
        for (String id : refused) {
            h.assertTrue(item(id) != Items.AIR && !RiftRules.allowed(new ItemStack(item(id))), id + " is refused");
        }
        h.assertTrue(!RiftRules.allowed(RaidMark.mark(new ItemStack(Items.IRON_SWORD), "rift_test")), "raid kit gear is refused");
        h.assertTrue(RiftRules.allowed(new ItemStack(Items.DIRT)), "dirt goes in");
        ItemStack box = new ItemStack(Items.SHULKER_BOX);
        net.minecraft.nbt.CompoundTag inner = new ItemStack(item("copper_shatter_coin")).save(new net.minecraft.nbt.CompoundTag());
        inner.putByte("Slot", (byte) 0);
        net.minecraft.nbt.ListTag items = new net.minecraft.nbt.ListTag();
        items.add(inner);
        box.getOrCreateTagElement("BlockEntityTag").put("Items", items);
        h.assertTrue(!RiftRules.allowed(box), "a shulker box holding a coin is refused");
        ItemStack coin = new ItemStack(item("gold_shatter_coin"), 3);
        h.assertTrue(RiftStores.offer(h.getLevel().getServer(), UUID.randomUUID(), coin, false).getCount() == 3, "a piped coin comes back whole");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "rift_c")
    public void rift_store_grows_a_row_per_slot_upgrade(GameTestHelper h) {
        RiftStore s = new RiftStore();
        for (int i = 0; i < 27; i++) {
            h.assertTrue(s.insert(new ItemStack(Items.COBBLESTONE, 64), false).isEmpty(), "stack " + (i + 1) + " of 27 fits");
        }
        h.assertTrue(s.insert(new ItemStack(Items.COBBLESTONE, 64), false).getCount() == 64, "a 28th stack has no room in 27 slots");
        h.assertTrue(s.insert(new ItemStack(Items.STONE, 1), true).getCount() == 1, "nothing else fits either");
        s.slotTier = 1;
        h.assertTrue(s.slots() == 36, "Slot Upgrade I gives 36 slots");
        for (int i = 0; i < 9; i++) {
            h.assertTrue(s.insert(new ItemStack(Items.COBBLESTONE, 64), false).isEmpty(), "row stack " + (i + 1) + " fits");
        }
        h.assertTrue(s.insert(new ItemStack(Items.COBBLESTONE, 1), false).getCount() == 1, "36 full slots take no more");
        s.slotTier = 3;
        h.assertTrue(s.slots() == 54, "Slot Upgrade III gives 54 slots");
        RiftStore back = RiftStore.load(s.save());
        h.assertTrue(back.slotTier == 3 && count(back, Items.COBBLESTONE) == 36 * 64, "the store and its tier survive saving");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "rift_d")
    public void rift_store_held_elsewhere_queues_piped_items_until_free(GameTestHelper h) {
        ServerPlayer lead = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        MinecraftServer server = lead.server;
        withBackend(LocalRiftBackend.inMemory(), b -> {
            h.assertTrue(Teams.create(lead, name("Queue"), ChatFormatting.GOLD).ok(), "the team is made");
            UUID team = Teams.teamOf(server, lead.getUUID()).id;
            UUID alex = UUID.randomUUID();
            b.holdElsewhere(team, "moongrove", alex, "Alex");
            RiftStores.Opened o = open(server, lead);
            h.assertTrue(o.answer() == RiftStores.Answer.IN_USE && o.heldBy() != null && o.heldBy().server().equals("moongrove")
                    && o.heldBy().playerName().equals("Alex"), "the store is in use on Moongrove by Alex, got " + o.answer());
            h.assertTrue(RiftStores.offer(server, team, new ItemStack(Items.IRON_INGOT, 64), false).isEmpty(), "piped iron is taken into the queue");
            RiftStores.deliverAll(server);
            h.assertTrue(RiftInbox.get(server).stackCount(team) == 1, "the iron waits while Moongrove holds the store");
            b.release(team, "moongrove");
            RiftStores.deliverAll(server);
            h.assertTrue(RiftInbox.get(server).stackCount(team) == 0, "once free, the iron is delivered");
            RiftStores.Opened now = open(server, lead);
            h.assertTrue(now.answer() == RiftStores.Answer.OPENED && count(now.store(), Items.IRON_INGOT) == 64, "the store holds the 64 iron");
            RiftStores.viewerLeft(server, team, lead.getUUID());
        }, lead);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "rift_e")
    public void rift_queue_takes_no_more_than_its_stacks(GameTestHelper h) {
        ServerPlayer lead = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        MinecraftServer server = lead.server;
        withBackend(LocalRiftBackend.inMemory(), b -> {
            h.assertTrue(Teams.create(lead, name("Full"), ChatFormatting.RED).ok(), "the team is made");
            UUID team = Teams.teamOf(server, lead.getUUID()).id;
            b.holdElsewhere(team, "moongrove", null, "");
            try {
                for (int i = 0; i < 27; i++) {
                    h.assertTrue(RiftStores.offer(server, team, new ItemStack(Items.SAND, 64), false).isEmpty(), "queued stack " + (i + 1));
                }
                h.assertTrue(RiftStores.offer(server, team, new ItemStack(Items.SAND, 64), true).getCount() == 64, "a full queue offers no room");
                h.assertTrue(RiftStores.offer(server, team, new ItemStack(Items.SAND, 10), false).getCount() == 10, "a full queue takes nothing more");
            } finally {
                b.release(team, "moongrove");
                RiftStores.deliverAll(server); // the sand goes into the test store, not left in this world's queue
            }
            h.assertTrue(RiftInbox.get(server).stackCount(team) == 0, "the queue is delivered once free");
        }, lead);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "rift_f")
    public void rift_disbanded_store_waits_for_the_leaders_next_team(GameTestHelper h) {
        ServerPlayer lead = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        MinecraftServer server = lead.server;
        withBackend(LocalRiftBackend.inMemory(), b -> {
            h.assertTrue(Teams.create(lead, name("Old"), ChatFormatting.BLUE).ok(), "the first team is made");
            UUID first = Teams.teamOf(server, lead.getUUID()).id;
            open(server, lead);
            RiftStores.offer(server, first, new ItemStack(Items.EMERALD, 12), false);
            RiftStores.viewerLeft(server, first, lead.getUUID());
            h.assertTrue(Teams.disband(lead).ok(), "the team is disbanded");
            h.assertTrue(Teams.create(lead, name("New"), ChatFormatting.GREEN).ok(), "the leader makes a new team");
            UUID second = Teams.teamOf(server, lead.getUUID()).id;
            RiftStores.Opened o = open(server, lead);
            h.assertTrue(!second.equals(first) && o.answer() == RiftStores.Answer.OPENED && count(o.store(), Items.EMERALD) == 12,
                    "the new team has the old team's emeralds");
            RiftStores.viewerLeft(server, second, lead.getUUID());
        }, lead);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "rift_g")
    public void rift_disbanded_store_goes_to_the_leader_after_the_wait(GameTestHelper h) {
        ServerPlayer lead = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        MinecraftServer server = lead.server;
        SeasonData season = SeasonData.get(server);
        try {
            withBackend(LocalRiftBackend.inMemory(), b -> {
                h.assertTrue(Teams.create(lead, name("Gone"), ChatFormatting.YELLOW).ok(), "the team is made");
                UUID team = Teams.teamOf(server, lead.getUUID()).id;
                open(server, lead);
                RiftStores.offer(server, team, new ItemStack(Items.GOLD_INGOT, 20), false);
                RiftStores.viewerLeft(server, team, lead.getUUID());
                h.assertTrue(Teams.disband(lead).ok(), "the team is disbanded");
                RiftStores.sweep(server, System.currentTimeMillis() + 29L * 86_400_000L);
                h.assertTrue(!season.pendingItems.containsKey(lead.getUUID()), "29 days on, the store still waits");
                RiftStores.sweep(server, System.currentTimeMillis() + 31L * 86_400_000L);
                int gold = season.pendingItems.getOrDefault(lead.getUUID(), java.util.List.of()).stream().filter(s -> s.is(Items.GOLD_INGOT)).mapToInt(ItemStack::getCount).sum();
                h.assertTrue(gold == 20, "31 days on, the 20 gold are owed to the old leader, got " + gold);
            }, lead);
        } finally {
            season.pendingItems.remove(lead.getUUID());
        }
        h.succeed();
    }

    /** EC-2: each core comes from its recipe, one at a time, from exactly the agreed parts. */
    @GameTest(template = EMPTY, batch = "rift_i")
    public void dimensional_and_teleport_cores_craft_from_their_recipes(GameTestHelper h) {
        var level = h.getLevel();
        java.util.Map<String, java.util.Map<Item, Integer>> want = java.util.Map.of(
                "dimensional_core", java.util.Map.of(item("illyrium_ingot"), 4, Items.ENDER_EYE, 4, item("illyrium_processor"), 1),
                "teleport_core", java.util.Map.of(item("charged_magnatite_ingot"), 4, item("charged_resonance_crystal"), 2, Items.SHULKER_SHELL, 2, item("dimensional_core"), 1));
        for (var e : want.entrySet()) {
            var recipe = level.getRecipeManager().byKey(new ResourceLocation(BSPCore.MODID, e.getKey())).orElse(null);
            h.assertTrue(recipe != null, "the " + e.getKey() + " recipe loads");
            ItemStack out = recipe.getResultItem(level.registryAccess());
            h.assertTrue(out.is(item(e.getKey())) && out.getCount() == 1, e.getKey() + " gives one");
            java.util.Map<Item, Integer> got = new java.util.HashMap<>();
            for (var ing : recipe.getIngredients()) {
                if (!ing.isEmpty()) {
                    ItemStack[] options = ing.getItems();
                    h.assertTrue(options.length == 1, "each part of " + e.getKey() + " is one item");
                    got.merge(options[0].getItem(), 1, Integer::sum);
                }
            }
            h.assertTrue(got.equals(e.getValue()), e.getKey() + " takes " + e.getValue() + ", got " + got);
        }
        h.succeed();
    }

    // ------------------------------------------------------------------ EC-3: the block, its screen, Slot Upgrades, the raid spill

    private static net.minecraft.core.BlockPos placeChest(GameTestHelper h, ServerPlayer owner) {
        net.minecraft.core.BlockPos rel = new net.minecraft.core.BlockPos(2, 1, 2), abs = h.absolutePos(rel);
        h.setBlock(rel, com.mrgregles.bsp_core.registry.ModBlocks.RIFT_CHEST.get());
        owner.setPos(abs.getX() + 0.5, abs.getY(), abs.getZ() - 1.5);
        com.mrgregles.bsp_core.registry.ModBlocks.RIFT_CHEST.get().setPlacedBy(h.getLevel(), abs, h.getLevel().getBlockState(abs), owner, ItemStack.EMPTY);
        return abs;
    }

    @GameTest(template = EMPTY, batch = "rift_j")
    public void rift_chest_offers_nothing_to_pipes_or_comparators(GameTestHelper h) {
        net.minecraft.core.BlockPos rel = new net.minecraft.core.BlockPos(2, 2, 2);
        h.setBlock(rel, com.mrgregles.bsp_core.registry.ModBlocks.RIFT_CHEST.get());
        var be = h.getBlockEntity(rel);
        h.assertTrue(be instanceof com.mrgregles.bsp_core.riftchest.RiftChestBlockEntity, "the chest has its block entity");
        for (net.minecraft.core.Direction d : net.minecraft.core.Direction.values()) {
            h.assertFalse(be.getCapability(net.minecraftforge.common.capabilities.ForgeCapabilities.ITEM_HANDLER, d).isPresent(), "no item handler on " + d);
            h.assertFalse(be.getCapability(net.minecraftforge.common.capabilities.ForgeCapabilities.FLUID_HANDLER, d).isPresent(), "no fluid handler on " + d);
        }
        h.assertFalse(be.getCapability(net.minecraftforge.common.capabilities.ForgeCapabilities.ITEM_HANDLER, null).isPresent(), "no item handler at all");
        h.assertFalse(h.getLevel().getBlockState(h.absolutePos(rel)).hasAnalogOutputSignal(), "comparators read nothing");
        h.setBlock(rel.below(), net.minecraft.world.level.block.Blocks.HOPPER);
        h.assertTrue(net.minecraft.world.level.block.entity.HopperBlockEntity.getContainerAt(h.getLevel(), h.absolutePos(rel)) == null, "a hopper finds no container in it");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "rift_k", timeoutTicks = 100)
    public void rift_chest_screen_shows_the_live_store_and_refuses_forbidden_items(GameTestHelper h) {
        ServerPlayer lead = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        MinecraftServer server = lead.server;
        withBackend(LocalRiftBackend.inMemory(), b -> {
            h.assertTrue(Teams.create(lead, name("Screen"), ChatFormatting.AQUA).ok(), "the team is made");
            UUID team = Teams.teamOf(server, lead.getUUID()).id;
            net.minecraft.core.BlockPos pos = placeChest(h, lead);
            com.mrgregles.bsp_core.riftchest.RiftChestBlock.openFor(lead, pos);
            h.assertTrue(lead.containerMenu instanceof com.mrgregles.bsp_core.riftchest.RiftChestMenu, "the chest's screen opens");
            var menu = (com.mrgregles.bsp_core.riftchest.RiftChestMenu) lead.containerMenu;
            h.assertTrue(menu.rows() == 3 && team.equals(menu.team()), "27 slots of the team's store");
            menu.getSlot(0).set(new ItemStack(Items.REDSTONE, 40));
            h.assertTrue(count(RiftStores.live(team), Items.REDSTONE) == 40, "what goes in a slot is in the team's live store");
            h.assertFalse(menu.getSlot(1).mayPlace(new ItemStack(item("gold_shatter_coin"))), "a coin may not go in a slot");
            int invSlot = 27 + 5;
            menu.getSlot(invSlot).set(new ItemStack(item("shatter_totem")));
            menu.quickMoveStack(lead, invSlot);
            h.assertTrue(menu.getSlot(invSlot).getItem().is(item("shatter_totem")), "a shift-clicked totem stays in the inventory");
            menu.getSlot(invSlot).set(ItemStack.EMPTY);
            h.assertTrue(menu.stillValid(lead), "the screen is valid while near and on the team");
            lead.closeContainer();
            h.assertTrue(RiftStores.live(team) == null, "closing the last screen writes and lets go of the store");
        }, lead);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "rift_l", timeoutTicks = 100)
    public void rift_slot_upgrades_go_in_order(GameTestHelper h) {
        ServerPlayer lead = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        MinecraftServer server = lead.server;
        withBackend(LocalRiftBackend.inMemory(), b -> {
            h.assertTrue(Teams.create(lead, name("Slots"), ChatFormatting.AQUA).ok(), "the team is made");
            UUID team = Teams.teamOf(server, lead.getUUID()).id;
            net.minecraft.core.BlockPos pos = placeChest(h, lead);
            var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
            lead.setItemInHand(hand, new ItemStack(com.mrgregles.bsp_core.registry.ModItems.RIFT_SLOT_UPGRADES.get(1).get()));
            h.assertTrue(com.mrgregles.bsp_core.riftchest.RiftUpgrades.tryApply(lead, hand, pos), "the click is the upgrade's");
            h.assertTrue(lead.getInventory().countItem(com.mrgregles.bsp_core.registry.ModItems.RIFT_SLOT_UPGRADES.get(1).get()) == 1, "Slot Upgrade II before I is given back");
            lead.getInventory().clearContent();
            lead.setItemInHand(hand, new ItemStack(com.mrgregles.bsp_core.registry.ModItems.RIFT_SLOT_UPGRADES.get(0).get()));
            com.mrgregles.bsp_core.riftchest.RiftUpgrades.tryApply(lead, hand, pos);
            h.assertTrue(lead.getItemInHand(hand).isEmpty(), "Slot Upgrade I is used up");
            RiftStores.Opened o = open(server, lead);
            h.assertTrue(o.store().slotTier == 1 && o.store().slots() == 36, "the store has 36 slots, got " + o.store().slots());
            RiftStores.viewerLeft(server, team, lead.getUUID());
        }, lead);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "rift_m", timeoutTicks = 100)
    public void rift_chest_broken_in_a_steal_spills_a_stack_three_at_most(GameTestHelper h) {
        ServerPlayer lead = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        MinecraftServer server = lead.server;
        try {
            withBackend(LocalRiftBackend.inMemory(), b -> {
                h.assertTrue(Teams.create(lead, name("Spill"), ChatFormatting.RED).ok(), "the team is made");
                UUID team = Teams.teamOf(server, lead.getUUID()).id;
                open(server, lead);
                for (Item it : new Item[] {Items.APPLE, Items.BREAD, Items.CARROT, Items.POTATO, Items.BEETROOT}) {
                    RiftStores.offer(server, team, new ItemStack(it, 10), false);
                }
                RiftStores.viewerLeft(server, team, lead.getUUID());
                net.minecraft.core.BlockPos at = h.absolutePos(new net.minecraft.core.BlockPos(2, 2, 2));
                com.mrgregles.bsp_core.riftchest.RiftSpill.chestBroken(h.getLevel(), at, team);
                h.assertTrue(food(h, at) == 0, "with no steal running nothing spills");
                var steal = new com.mrgregles.bsp_core.api.BspTotems.Steal(net.minecraft.core.GlobalPos.of(h.getLevel().dimension(), at.above(5)), UUID.randomUUID(), "thief", 0.5f);
                com.mrgregles.bsp_core.riftchest.RiftSpill.stealProbe = (s, id) -> id.equals(team) ? java.util.Optional.of(steal) : java.util.Optional.empty();
                for (int i = 0; i < 4; i++) {
                    com.mrgregles.bsp_core.riftchest.RiftSpill.chestBroken(h.getLevel(), at, team);
                }
                h.assertTrue(food(h, at) == 30, "four chests broken in one steal spill three stacks, got " + food(h, at));
                RiftStores.Opened o = open(server, lead);
                h.assertTrue(o.store().contents().size() == 2, "two stacks are left in the store");
                h.assertTrue(o.store().log.stream().filter(l -> l.kind() == RiftStore.Kind.SPILL).count() == 3, "the log has the three spilled stacks");
                RiftStores.viewerLeft(server, team, lead.getUUID());
                for (var e : h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(at).inflate(3))) {
                    e.discard();
                }
            }, lead);
        } finally {
            com.mrgregles.bsp_core.riftchest.RiftSpill.stealProbe = null;
            com.mrgregles.bsp_core.riftchest.RiftSpill.forgetForTest();
        }
        h.succeed();
    }

    private static int food(GameTestHelper h, net.minecraft.core.BlockPos at) {
        int n = 0;
        for (var e : h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(at).inflate(3))) {
            ItemStack s = e.getItem();
            if (s.is(Items.APPLE) || s.is(Items.BREAD) || s.is(Items.CARROT) || s.is(Items.POTATO) || s.is(Items.BEETROOT)) {
                n += s.getCount();
            }
        }
        return n;
    }

    // ------------------------------------------------------------------ EC-4: the log

    @GameTest(template = EMPTY, batch = "rift_n", timeoutTicks = 100)
    public void rift_log_records_puts_and_takes_from_the_screen(GameTestHelper h) {
        ServerPlayer lead = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        MinecraftServer server = lead.server;
        withBackend(LocalRiftBackend.inMemory(), b -> {
            h.assertTrue(Teams.create(lead, name("Log"), ChatFormatting.AQUA).ok(), "the team is made");
            UUID team = Teams.teamOf(server, lead.getUUID()).id;
            net.minecraft.core.BlockPos pos = placeChest(h, lead);
            com.mrgregles.bsp_core.riftchest.RiftChestBlock.openFor(lead, pos);
            var menu = (com.mrgregles.bsp_core.riftchest.RiftChestMenu) lead.containerMenu;
            int invSlot = 27 + 3;
            menu.getSlot(invSlot).set(new ItemStack(Items.QUARTZ, 24));
            menu.clicked(invSlot, 0, net.minecraft.world.inventory.ClickType.QUICK_MOVE, lead);
            RiftStore live = RiftStores.live(team);
            RiftStore.LogLine put = live.log.get(live.log.size() - 1);
            h.assertTrue(put.kind() == RiftStore.Kind.PUT && put.item().is(Items.QUARTZ) && put.count() == 24 && put.who().equals(lead.getGameProfile().getName()),
                    "shift-clicking 24 quartz in logs one put by the player, got " + put);
            int storeSlot = -1;
            for (int i = 0; i < 27; i++) {
                if (menu.getSlot(i).getItem().is(Items.QUARTZ)) {
                    storeSlot = i;
                }
            }
            menu.clicked(storeSlot, 0, net.minecraft.world.inventory.ClickType.QUICK_MOVE, lead);
            RiftStore.LogLine take = live.log.get(live.log.size() - 1);
            h.assertTrue(take.kind() == RiftStore.Kind.TAKE && take.count() == 24, "shift-clicking it back out logs one take of 24, got " + take);
            h.assertTrue(menu.clickMenuButton(lead, com.mrgregles.bsp_core.riftchest.RiftChestMenu.BUTTON_LOG) && menu.logOpen(), "the LOG key opens the log view");
            menu.clicked(-999, 0, net.minecraft.world.inventory.ClickType.PICKUP, lead);
            h.assertTrue(live.log.size() == 2, "a click that moves nothing logs nothing");
            lead.closeContainer();
        }, lead);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "rift_o")
    public void rift_log_keeps_the_last_hundred_and_survives_saving(GameTestHelper h) {
        RiftStore s = new RiftStore();
        for (int i = 0; i < 105; i++) {
            s.addLog(new RiftStore.LogLine(1000L + i, "p" + i, new ItemStack(Items.STICK), i + 1, i % 2 == 0 ? RiftStore.Kind.PUT : RiftStore.Kind.TAKE));
        }
        h.assertTrue(s.log.size() == RiftStore.LOG_MAX && s.log.get(0).who().equals("p5"), "the oldest five are dropped, got " + s.log.size() + " from " + s.log.get(0).who());
        RiftStore back = RiftStore.load(s.save());
        RiftStore.LogLine last = back.log.get(back.log.size() - 1);
        h.assertTrue(back.log.size() == 100 && last.who().equals("p104") && last.count() == 105 && last.ms() == 1104L && last.kind() == RiftStore.Kind.PUT
                && last.item().is(Items.STICK), "the log survives saving, got " + last);
        h.succeed();
    }

    // ------------------------------------------------------------------ EC-5: item ports

    private static void place(GameTestHelper h, net.minecraft.core.BlockPos abs, net.minecraft.world.level.block.Block block, ServerPlayer by) {
        h.getLevel().setBlockAndUpdate(abs, block.defaultBlockState());
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.level.BlockEvent.EntityPlaceEvent(
                net.minecraftforge.common.util.BlockSnapshot.create(h.getLevel().dimension(), h.getLevel(), abs), h.getLevel().getBlockState(abs.below()), by));
    }

    private static net.minecraftforge.items.IItemHandler port(com.mrgregles.bsp_core.riftchest.RiftChestBlockEntity chest, net.minecraft.core.Direction face) {
        return chest.getCapability(net.minecraftforge.common.capabilities.ForgeCapabilities.ITEM_HANDLER, face).orElse(null);
    }

    @GameTest(template = EMPTY, batch = "rift_p", timeoutTicks = 100)
    public void rift_item_port_takes_only_a_teammates_pipe_and_gives_nothing(GameTestHelper h) {
        ServerPlayer lead = MockPlayers.serverPlayer(h, GameType.SURVIVAL), outsider = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        MinecraftServer server = lead.server;
        withBackend(LocalRiftBackend.inMemory(), b -> {
            h.assertTrue(Teams.create(lead, name("Ports"), ChatFormatting.AQUA).ok(), "the team is made");
            UUID team = Teams.teamOf(server, lead.getUUID()).id;
            net.minecraft.core.BlockPos pos = placeChest(h, lead);
            var chest = (com.mrgregles.bsp_core.riftchest.RiftChestBlockEntity) h.getLevel().getBlockEntity(pos);
            var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
            for (net.minecraft.core.Direction face : new net.minecraft.core.Direction[] {net.minecraft.core.Direction.WEST, net.minecraft.core.Direction.EAST}) {
                lead.setItemInHand(hand, new ItemStack(com.mrgregles.bsp_core.registry.ModItems.RIFT_ITEM_ADAPTER.get()));
                h.assertTrue(com.mrgregles.bsp_core.riftchest.RiftPorts.tryUse(lead, hand, pos, face), "the adapter fits on " + face);
            }
            h.assertTrue(port(chest, net.minecraft.core.Direction.NORTH) == null && port(chest, net.minecraft.core.Direction.UP) == null, "faces without a port offer nothing");
            place(h, pos.west(), net.minecraft.world.level.block.Blocks.HOPPER, lead);
            place(h, pos.east(), net.minecraft.world.level.block.Blocks.HOPPER, outsider);
            open(server, lead);
            var west = port(chest, net.minecraft.core.Direction.WEST);
            h.assertTrue(west != null && west.getSlots() == 1 && west.getStackInSlot(0).isEmpty(), "the port shows one empty slot");
            h.assertTrue(west.insertItem(0, new ItemStack(Items.IRON_INGOT, 32), true).isEmpty(), "a teammate's pipe may put iron in (simulated)");
            west.insertItem(0, new ItemStack(Items.IRON_INGOT, 32), false);
            west.insertItem(0, new ItemStack(Items.IRON_INGOT, 32), false);
            RiftStore live = RiftStores.live(team);
            h.assertTrue(count(live, Items.IRON_INGOT) == 64, "64 iron came in through the port");
            RiftStore.LogLine last = live.log.get(live.log.size() - 1);
            h.assertTrue(last.kind() == RiftStore.Kind.PIPE && last.count() == 64 && last.who().equals(Teams.nameOf(server, lead.getUUID())),
                    "one pipe line of 64 by the teammate, got " + last);
            h.assertTrue(west.extractItem(0, 64, false).isEmpty(), "nothing comes out of the port");
            h.assertTrue(!west.isItemValid(0, new ItemStack(item("gold_shatter_coin"))) && west.insertItem(0, new ItemStack(item("gold_shatter_coin")), false).getCount() == 1,
                    "a coin is refused at the port");
            var east = port(chest, net.minecraft.core.Direction.EAST);
            h.assertTrue(!east.isItemValid(0, new ItemStack(Items.DIRT)) && east.insertItem(0, new ItemStack(Items.DIRT, 5), false).getCount() == 5,
                    "the pipe of a player off the team is refused");
            h.getLevel().setBlockAndUpdate(pos.west(), net.minecraft.world.level.block.Blocks.DROPPER.defaultBlockState()); // swapped with no player placing it
            h.assertTrue(west.insertItem(0, new ItemStack(Items.DIRT, 5), false).getCount() == 5, "a block swapped since it was placed is refused");
            RiftStores.viewerLeft(server, team, lead.getUUID());
        }, lead);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "rift_q", timeoutTicks = 100)
    public void rift_ports_go_on_the_sides_and_come_back(GameTestHelper h) {
        ServerPlayer lead = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        withBackend(LocalRiftBackend.inMemory(), b -> {
            h.assertTrue(Teams.create(lead, name("Fit"), ChatFormatting.AQUA).ok(), "the team is made");
            net.minecraft.core.BlockPos pos = placeChest(h, lead);
            var chest = (com.mrgregles.bsp_core.riftchest.RiftChestBlockEntity) h.getLevel().getBlockEntity(pos);
            var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
            lead.setItemInHand(hand, new ItemStack(com.mrgregles.bsp_core.registry.ModItems.RIFT_ITEM_ADAPTER.get(), 2));
            com.mrgregles.bsp_core.riftchest.RiftPorts.tryUse(lead, hand, pos, net.minecraft.core.Direction.UP);
            h.assertTrue(chest.port(net.minecraft.core.Direction.UP) == com.mrgregles.bsp_core.riftchest.RiftPorts.Kind.NONE && lead.getItemInHand(hand).getCount() == 2,
                    "no port on the top, and the adapter is kept");
            com.mrgregles.bsp_core.riftchest.RiftPorts.tryUse(lead, hand, pos, net.minecraft.core.Direction.DOWN);
            h.assertTrue(chest.port(net.minecraft.core.Direction.DOWN) == com.mrgregles.bsp_core.riftchest.RiftPorts.Kind.ITEM && lead.getItemInHand(hand).getCount() == 1,
                    "a port fits on the bottom");
            lead.setItemInHand(hand, ItemStack.EMPTY);
            lead.setShiftKeyDown(true);
            com.mrgregles.bsp_core.riftchest.RiftPorts.tryUse(lead, hand, pos, net.minecraft.core.Direction.DOWN);
            lead.setShiftKeyDown(false);
            h.assertTrue(chest.port(net.minecraft.core.Direction.DOWN) == com.mrgregles.bsp_core.riftchest.RiftPorts.Kind.NONE
                    && lead.getInventory().countItem(com.mrgregles.bsp_core.registry.ModItems.RIFT_ITEM_ADAPTER.get()) == 1, "sneak-clicking takes the port back");
            lead.setItemInHand(hand, new ItemStack(com.mrgregles.bsp_core.registry.ModItems.RIFT_ITEM_ADAPTER.get()));
            com.mrgregles.bsp_core.riftchest.RiftPorts.tryUse(lead, hand, pos, net.minecraft.core.Direction.SOUTH);
            h.getLevel().destroyBlock(pos, false);
            long adapters = h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(pos).inflate(2)).stream()
                    .filter(e -> e.getItem().is(com.mrgregles.bsp_core.registry.ModItems.RIFT_ITEM_ADAPTER.get())).count();
            h.assertTrue(adapters == 1, "breaking the chest drops its fitted adapter");
            for (var e : h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(pos).inflate(2))) {
                e.discard();
            }
        }, lead);
        h.succeed();
    }

    // ------------------------------------------------------------------ audit fixes

    @GameTest(template = EMPTY, batch = "rift_r")
    public void rift_store_is_kept_through_a_failed_write(GameTestHelper h) {
        ServerPlayer lead = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        MinecraftServer server = lead.server;
        withBackend(LocalRiftBackend.inMemory(), b -> {
            h.assertTrue(Teams.create(lead, name("Blip"), ChatFormatting.AQUA).ok(), "the team is made");
            UUID team = Teams.teamOf(server, lead.getUUID()).id;
            open(server, lead);
            RiftStores.offer(server, team, new ItemStack(Items.DIAMOND, 9), false);
            b.failWrites = 1;
            RiftStores.viewerLeft(server, team, lead.getUUID());
            h.assertTrue(RiftStores.live(team) != null && count(RiftStores.live(team), Items.DIAMOND) == 9, "a failed write keeps the store here with its diamonds");
            RiftStores.secondTick(server, System.currentTimeMillis() + 2000);
            h.assertTrue(RiftStores.live(team) == null, "the next second it is written and let go");
            RiftStores.Opened o = open(server, lead);
            h.assertTrue(count(o.store(), Items.DIAMOND) == 9, "the diamonds were kept");
            RiftStores.viewerLeft(server, team, lead.getUUID());
        }, lead);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "rift_s")
    public void rift_two_screens_of_one_player_are_counted_apart(GameTestHelper h) {
        ServerPlayer lead = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        MinecraftServer server = lead.server;
        withBackend(LocalRiftBackend.inMemory(), b -> {
            h.assertTrue(Teams.create(lead, name("Twice"), ChatFormatting.AQUA).ok(), "the team is made");
            UUID team = Teams.teamOf(server, lead.getUUID()).id;
            open(server, lead);
            open(server, lead);
            RiftStores.viewerLeft(server, team, lead.getUUID());
            h.assertTrue(RiftStores.live(team) != null, "one of two screens closed: the store stays held");
            RiftStores.viewerLeft(server, team, lead.getUUID());
            h.assertTrue(RiftStores.live(team) == null, "both closed: let go");
        }, lead);
        h.succeed();
    }

    // ------------------------------------------------------------------ EC-6: tanks

    static void use(ServerPlayer p, net.minecraft.core.BlockPos pos, java.util.List<net.minecraftforge.registries.RegistryObject<Item>> line, int tier) {
        var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
        p.setItemInHand(hand, new ItemStack(line.get(tier - 1).get()));
        com.mrgregles.bsp_core.riftchest.RiftUpgrades.tryApply(p, hand, pos);
        p.getInventory().clearContent();
    }

    @GameTest(template = EMPTY, batch = "rift_t", timeoutTicks = 100)
    public void rift_tank_and_capacity_upgrades_go_in_order(GameTestHelper h) {
        ServerPlayer lead = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        MinecraftServer server = lead.server;
        withBackend(LocalRiftBackend.inMemory(), b -> {
            h.assertTrue(Teams.create(lead, name("Tanks"), ChatFormatting.AQUA).ok(), "the team is made");
            UUID team = Teams.teamOf(server, lead.getUUID()).id;
            net.minecraft.core.BlockPos pos = placeChest(h, lead);
            var tanks = com.mrgregles.bsp_core.registry.ModItems.RIFT_TANK_UPGRADES;
            var caps = com.mrgregles.bsp_core.registry.ModItems.RIFT_CAPACITY_UPGRADES;
            use(lead, pos, caps, 1);
            use(lead, pos, tanks, 2);
            RiftStores.Opened o = open(server, lead);
            h.assertTrue(o.store().tanks.isEmpty() && o.store().capTier == 0, "no capacity without a tank, no Tank Upgrade II before I");
            RiftStores.viewerLeft(server, team, lead.getUUID());
            use(lead, pos, tanks, 1);
            use(lead, pos, caps, 1);
            o = open(server, lead);
            h.assertTrue(o.store().tanks.size() == 1 && o.store().tanks.get(0).getCapacity() == 64_000, "one tank of 64 buckets, got " + o.store().tanks.size());
            RiftStores.viewerLeft(server, team, lead.getUUID());
            use(lead, pos, caps, 2);
            use(lead, pos, caps, 3);
            use(lead, pos, tanks, 2);
            use(lead, pos, tanks, 3);
            o = open(server, lead);
            h.assertTrue(o.store().tanks.size() == 3 && o.store().tanks.stream().allMatch(x -> x.getCapacity() == 256_000), "three tanks of 256 buckets");
            RiftStore back = RiftStore.load(o.store().save());
            h.assertTrue(back.tanks.size() == 3 && back.tanks.get(2).getCapacity() == 256_000, "tanks and sizes survive saving");
            RiftStores.viewerLeft(server, team, lead.getUUID());
        }, lead);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "rift_u", timeoutTicks = 100)
    public void rift_bucket_slots_pour_in_and_out_and_lock_keeps_the_fluid(GameTestHelper h) {
        ServerPlayer lead = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        MinecraftServer server = lead.server;
        withBackend(LocalRiftBackend.inMemory(), b -> {
            h.assertTrue(Teams.create(lead, name("Pour"), ChatFormatting.AQUA).ok(), "the team is made");
            UUID team = Teams.teamOf(server, lead.getUUID()).id;
            net.minecraft.core.BlockPos pos = placeChest(h, lead);
            use(lead, pos, com.mrgregles.bsp_core.registry.ModItems.RIFT_TANK_UPGRADES, 1);
            use(lead, pos, com.mrgregles.bsp_core.registry.ModItems.RIFT_TANK_UPGRADES, 2);
            com.mrgregles.bsp_core.riftchest.RiftChestBlock.openFor(lead, pos);
            var menu = (com.mrgregles.bsp_core.riftchest.RiftChestMenu) lead.containerMenu;
            h.assertTrue(menu.tanks() == 2, "the screen has two tanks");
            int b0 = menu.rows() * 9, b1 = b0 + 1;
            h.assertTrue(menu.getSlot(b0).getMaxStackSize(new ItemStack(Items.BUCKET, 16)) == 1, "a bucket slot holds one container, not a stack");
            RiftStore live = RiftStores.live(team);
            menu.getSlot(b0).set(new ItemStack(Items.WATER_BUCKET));
            h.assertTrue(live.tanks.get(0).getFluidAmount() == 1000 && menu.getSlot(b0).getItem().is(Items.BUCKET), "IN: a water bucket empties into tank 1");
            menu.getSlot(b1).set(new ItemStack(Items.LAVA_BUCKET));
            h.assertTrue(live.tanks.get(1).getFluid().getFluid().isSame(net.minecraft.world.level.material.Fluids.LAVA), "tank 2 holds lava beside tank 1's water");
            menu.clickMenuButton(lead, com.mrgregles.bsp_core.riftchest.RiftChestMenu.BUTTON_LOCK);
            menu.clickMenuButton(lead, com.mrgregles.bsp_core.riftchest.RiftChestMenu.BUTTON_OUT);
            h.assertTrue(live.tanks.get(0).isEmpty() && menu.getSlot(b0).getItem().is(Items.WATER_BUCKET), "switched to OUT, the empty bucket waiting in the slot fills from tank 1");
            menu.getSlot(b0).set(new ItemStack(Items.WATER_BUCKET));
            h.assertTrue(live.tanks.get(0).isEmpty() && menu.getSlot(b0).getItem().is(Items.WATER_BUCKET), "OUT leaves a full bucket alone");
            menu.getSlot(b0).set(ItemStack.EMPTY);
            menu.clickMenuButton(lead, com.mrgregles.bsp_core.riftchest.RiftChestMenu.BUTTON_OUT);
            menu.getSlot(b0).set(new ItemStack(Items.LAVA_BUCKET));
            h.assertTrue(live.tanks.get(0).isEmpty() && menu.getSlot(b0).getItem().is(Items.LAVA_BUCKET), "a locked empty water tank refuses lava");
            RiftStore back = RiftStore.load(live.save());
            h.assertTrue(back.tanks.get(0).locked() && back.tanks.get(1).getFluidAmount() == 1000, "LOCK and the lava survive saving");
            lead.closeContainer();
            h.assertTrue(lead.getInventory().countItem(Items.LAVA_BUCKET) == 1, "the bucket slot's container goes back to the player");
        }, lead);
        h.succeed();
    }

    // ------------------------------------------------------------------ EC-7: the Fluid Adapter and plasma

    private static net.minecraftforge.fluids.capability.IFluidHandler fluidPort(com.mrgregles.bsp_core.riftchest.RiftChestBlockEntity chest, net.minecraft.core.Direction face) {
        return chest.getCapability(net.minecraftforge.common.capabilities.ForgeCapabilities.FLUID_HANDLER, face).orElse(null);
    }

    static void fit(ServerPlayer p, net.minecraft.core.BlockPos pos, net.minecraft.core.Direction face, Item adapter) {
        var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
        p.setItemInHand(hand, new ItemStack(adapter));
        com.mrgregles.bsp_core.riftchest.RiftPorts.tryUse(p, hand, pos, face);
        p.setItemInHand(hand, ItemStack.EMPTY);
    }

    private static net.minecraftforge.fluids.FluidStack fluid(net.minecraft.world.level.material.Fluid f, int mB) {
        return new net.minecraftforge.fluids.FluidStack(f, mB);
    }

    private static net.minecraftforge.fluids.FluidStack plasma(int mB) {
        return fluid(com.mrgregles.bsp_core.plasma.ModFluids.WAVE_PLASMA.get(), mB);
    }

    /** Levels by power: {@code level} on the first power a Power Cell may hold. */
    private static int[] cellPower(int level) {
        int[] out = new int[com.mrgregles.bsp_core.totem.TotemUpgrades.Buff.values().length];
        out[com.mrgregles.bsp_core.plasma.PlasmaItems.CELL_POWERS[0].ordinal()] = level;
        return out;
    }

    @GameTest(template = EMPTY, batch = "rift_v", timeoutTicks = 100)
    public void rift_fluid_port_takes_a_teammates_pipe_through_its_filters_and_gives_nothing(GameTestHelper h) {
        ServerPlayer lead = MockPlayers.serverPlayer(h, GameType.SURVIVAL), outsider = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        MinecraftServer server = lead.server;
        var W = net.minecraft.core.Direction.WEST;
        var water = net.minecraft.world.level.material.Fluids.WATER;
        var lava = net.minecraft.world.level.material.Fluids.LAVA;
        withBackend(LocalRiftBackend.inMemory(), b -> {
            h.assertTrue(Teams.create(lead, name("Fluids"), ChatFormatting.AQUA).ok(), "the team is made");
            UUID team = Teams.teamOf(server, lead.getUUID()).id;
            net.minecraft.core.BlockPos pos = placeChest(h, lead);
            var chest = (com.mrgregles.bsp_core.riftchest.RiftChestBlockEntity) h.getLevel().getBlockEntity(pos);
            use(lead, pos, com.mrgregles.bsp_core.registry.ModItems.RIFT_TANK_UPGRADES, 1);
            use(lead, pos, com.mrgregles.bsp_core.registry.ModItems.RIFT_TANK_UPGRADES, 2);
            fit(lead, pos, W, com.mrgregles.bsp_core.registry.ModItems.RIFT_FLUID_ADAPTER.get());
            fit(lead, pos, net.minecraft.core.Direction.EAST, com.mrgregles.bsp_core.registry.ModItems.RIFT_FLUID_ADAPTER.get());
            fit(lead, pos, net.minecraft.core.Direction.SOUTH, com.mrgregles.bsp_core.registry.ModItems.RIFT_ITEM_ADAPTER.get());
            h.assertTrue(chest.port(W) == com.mrgregles.bsp_core.riftchest.RiftPorts.Kind.FLUID, "a Fluid Adapter fits on the side");
            h.assertTrue(fluidPort(chest, net.minecraft.core.Direction.SOUTH) == null && fluidPort(chest, net.minecraft.core.Direction.UP) == null
                    && fluidPort(chest, net.minecraft.core.Direction.NORTH) == null, "faces without a Fluid Adapter offer no fluid handler");
            h.assertTrue(port(chest, W) == null, "a Fluid Adapter offers no item handler");
            place(h, pos.west(), net.minecraft.world.level.block.Blocks.GLASS, lead);
            place(h, pos.east(), net.minecraft.world.level.block.Blocks.GLASS, outsider);
            open(server, lead);
            RiftStore live = RiftStores.live(team);
            var west = fluidPort(chest, W);
            h.assertTrue(west.getTanks() == 1 && west.getFluidInTank(0).isEmpty(), "the port shows one empty tank");
            h.assertTrue(west.fill(fluid(water, 1000), net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.SIMULATE) == 1000
                    && live.tanks.get(0).isEmpty(), "a simulated fill takes 1000 and moves nothing");
            west.fill(fluid(water, 3000), net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
            h.assertTrue(live.tanks.get(0).getFluidAmount() == 3000 && live.tanks.get(0).getFluid().getFluid().isSame(water), "a teammate's pipe fills tank 1 with water");
            h.assertTrue(west.getFluidInTank(0).isEmpty(), "the port still shows nothing of the store");
            h.assertTrue(west.drain(1000, net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE).isEmpty()
                    && west.drain(fluid(water, 1000), net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE).isEmpty()
                    && live.tanks.get(0).getFluidAmount() == 3000, "nothing drains out of the port");
            h.assertTrue(west.fill(plasma(1000), net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE) == 0
                    && !west.isFluidValid(0, plasma(1000)), "a pipe never brings Wave Plasma");
            var east = fluidPort(chest, net.minecraft.core.Direction.EAST);
            h.assertTrue(east.fill(fluid(water, 1000), net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE) == 0
                    && !east.isFluidValid(0, fluid(water, 1)), "the pipe of a player off the team is refused");
            // the filters, set through the adapter's screen: a lava bucket carried onto cell 1, then cell 0 to water
            var menu = new com.mrgregles.bsp_core.riftchest.RiftFilterMenu(0, lead.getInventory(), pos, W);
            menu.setCarried(new ItemStack(Items.WATER_BUCKET));
            h.assertTrue(menu.clickMenuButton(lead, 0) && chest.filter(W, 0) == water, "a water bucket sets cell 0 to water");
            h.assertTrue(west.fill(fluid(lava, 1000), net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE) == 0
                    && !west.isFluidValid(0, fluid(lava, 1)), "set to water, the adapter refuses lava");
            h.assertTrue(west.fill(fluid(net.minecraft.world.level.material.Fluids.FLOWING_WATER, 500), net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE) == 500,
                    "flowing water counts as water");
            menu.setCarried(new ItemStack(Items.LAVA_BUCKET));
            menu.clickMenuButton(lead, 1);
            h.assertTrue(west.fill(fluid(lava, 1000), net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE) == 1000
                    && live.tanks.get(1).getFluid().getFluid().isSame(lava), "lava set in cell 1 goes to tank 2");
            menu.setCarried(new ItemStack(Items.BUCKET));
            h.assertTrue(!menu.clickMenuButton(lead, 1) && chest.filter(W, 1) == lava, "an empty bucket changes nothing");
            menu.setCarried(ItemStack.EMPTY);
            menu.clickMenuButton(lead, 0);
            menu.clickMenuButton(lead, 1);
            h.assertTrue(chest.filter(W, 0) == null && chest.filter(W, 1) == null, "an empty hand clears a cell");
            var outsiderMenu = new com.mrgregles.bsp_core.riftchest.RiftFilterMenu(0, outsider.getInventory(), pos, W);
            outsiderMenu.setCarried(new ItemStack(Items.LAVA_BUCKET));
            h.assertTrue(!outsiderMenu.clickMenuButton(outsider, 2) && chest.filter(W, 2) == null, "a player off the team cannot set a filter");
            menu.setCarried(new ItemStack(Items.WATER_BUCKET));
            menu.clickMenuButton(lead, 5);
            var saved = chest.saveWithoutMetadata();
            var back = new com.mrgregles.bsp_core.riftchest.RiftChestBlockEntity(pos, chest.getBlockState());
            back.load(saved);
            h.assertTrue(back.filter(W, 5) == water, "filters survive saving");
            lead.setShiftKeyDown(true);
            com.mrgregles.bsp_core.riftchest.RiftPorts.tryUse(lead, net.minecraft.world.InteractionHand.MAIN_HAND, pos, W);
            lead.setShiftKeyDown(false);
            h.assertTrue(chest.port(W) == com.mrgregles.bsp_core.riftchest.RiftPorts.Kind.NONE
                    && lead.getInventory().countItem(com.mrgregles.bsp_core.registry.ModItems.RIFT_FLUID_ADAPTER.get()) == 1 && chest.filter(W, 5) == null,
                    "sneak-clicking gives the Fluid Adapter back and forgets its filters");
            RiftStores.viewerLeft(server, team, lead.getUUID());
        }, lead);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "rift_jade", timeoutTicks = 100)
    public void rift_jade_shows_the_store_only_to_its_team(GameTestHelper h) {
        ServerPlayer lead = MockPlayers.serverPlayer(h, GameType.SURVIVAL), outsider = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        MinecraftServer server = lead.server;
        var W = net.minecraft.core.Direction.WEST;
        var water = net.minecraft.world.level.material.Fluids.WATER;
        withBackend(LocalRiftBackend.inMemory(), b -> {
            String teamName = name("Jade");
            h.assertTrue(Teams.create(lead, teamName, ChatFormatting.AQUA).ok(), "the team is made");
            h.assertTrue(Teams.create(outsider, name("Other"), ChatFormatting.RED).ok(), "the outsider is on a team of their own");
            UUID team = Teams.teamOf(server, lead.getUUID()).id;
            net.minecraft.core.BlockPos pos = placeChest(h, lead);
            var chest = (com.mrgregles.bsp_core.riftchest.RiftChestBlockEntity) h.getLevel().getBlockEntity(pos);
            var mine = jade(chest, lead, null);
            h.assertTrue(teamName.equals(mine.getString(RJ.TEAM)) && mine.getBoolean(RJ.MINE), "the team's own member sees the team and that it is theirs");
            h.assertTrue(mine.getBoolean(RJ.UNSEEN) && !mine.contains(RJ.SLOTS), "a store this server has not read says so, without asking the database");
            h.assertTrue(!jade(chest, outsider, null).contains(RJ.UNSEEN), "another team's player is not told whether the store was read here");
            use(lead, pos, com.mrgregles.bsp_core.registry.ModItems.RIFT_TANK_UPGRADES, 1);
            use(lead, pos, com.mrgregles.bsp_core.registry.ModItems.RIFT_TANK_UPGRADES, 2);
            fit(lead, pos, W, com.mrgregles.bsp_core.registry.ModItems.RIFT_FLUID_ADAPTER.get());
            var menu = new com.mrgregles.bsp_core.riftchest.RiftFilterMenu(0, lead.getInventory(), pos, W);
            menu.setCarried(new ItemStack(Items.WATER_BUCKET));
            menu.clickMenuButton(lead, 2);
            open(server, lead);
            RiftStore live = RiftStores.live(team);
            live.tanks.get(0).fill(fluid(water, 2000), net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
            live.tanks.get(1).fill(fluid(water, 1000), net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
            live.tanks.get(1).setLocked(true);
            live.tanks.get(1).drain(1000, net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
            mine = jade(chest, lead, W);
            var tanks = com.mrgregles.bsp_core.riftchest.RiftJade.tanks(mine);
            h.assertTrue(mine.getInt(RJ.SLOTS) == 27 && !mine.contains(RJ.UNSEEN) && !mine.contains(RJ.STALE), "a store held here shows its slots, not marked as old");
            h.assertTrue(tanks.size() == 2 && "minecraft:water".equals(tanks.getCompound(0).getString("F")) && tanks.getCompound(0).getInt("A") == 2000
                    && tanks.getCompound(0).getInt("C") == 32_000, "a tank shows its fluid, amount and size");
            h.assertTrue(tanks.getCompound(1).getInt("A") == 0 && tanks.getCompound(1).getBoolean("L") && "minecraft:water".equals(tanks.getCompound(1).getString("LF")),
                    "a locked empty tank says what it is locked to");
            var filters = mine.getList(RJ.FILTERS, net.minecraft.nbt.Tag.TAG_STRING);
            h.assertTrue("FLUID".equals(mine.getString(RJ.PORT)) && filters.size() == 1 && "minecraft:water".equals(filters.getString(0)),
                    "the Fluid Adapter looked at shows its filters to the team");
            var theirs = jade(chest, outsider, W);
            h.assertTrue(teamName.equals(theirs.getString(RJ.TEAM)) && "FLUID".equals(theirs.getString(RJ.PORT)), "anyone sees the chest's team and the port looked at");
            h.assertTrue(!theirs.contains(RJ.MINE) && !theirs.contains(RJ.SLOTS) && !theirs.contains(RJ.TANKS) && !theirs.contains(RJ.FILTERS),
                    "a player of another team sees nothing of the store, its tanks or filters");
            RiftStores.viewerLeft(server, team, lead.getUUID());
            mine = jade(chest, lead, null);
            h.assertTrue(mine.getInt(RJ.SLOTS) == 27 && mine.getBoolean(RJ.STALE) && com.mrgregles.bsp_core.riftchest.RiftJade.tanks(mine).getCompound(0).getInt("A") == 2000,
                    "once let go, the store shows as this server last saw it, marked so");
            // items queued here while another server holds the store: the team is told, the other team is not
            b.holdElsewhere(team, "moongrove", null, "Alex");
            h.assertTrue(RiftStores.offer(server, team, new ItemStack(Items.IRON_INGOT, 4), false).isEmpty(), "piped iron is queued");
            h.assertTrue(jade(chest, lead, null).getBoolean(RJ.QUEUED), "the team sees that items wait here");
            h.assertTrue(!jade(chest, outsider, null).contains(RJ.QUEUED), "another team's player does not");
            b.release(team, "moongrove");
            RiftStores.deliverAll(server);
            h.assertTrue(RiftInbox.get(server).stackCount(team) == 0 && !jade(chest, lead, null).contains(RJ.QUEUED), "delivered, nothing waits");
            Teams.disband(lead);
            h.assertTrue(Teams.create(lead, name("Again"), ChatFormatting.AQUA).ok(), "the old leader makes a new team");
            var gone = jade(chest, lead, null);
            h.assertTrue(gone.getBoolean(RJ.NO_TEAM) && !gone.contains(RJ.TEAM) && !gone.contains(RJ.MINE) && !gone.contains(RJ.SLOTS),
                    "a chest whose team is gone says it has none and shows no store, even to its old leader's new team");
        }, lead, outsider);
        h.succeed();
    }

    /** Short name for the Jade data keys. */
    private static final class RJ {
        static final String TEAM = com.mrgregles.bsp_core.riftchest.RiftJade.TEAM, NO_TEAM = com.mrgregles.bsp_core.riftchest.RiftJade.NO_TEAM,
                MINE = com.mrgregles.bsp_core.riftchest.RiftJade.MINE, SLOTS = com.mrgregles.bsp_core.riftchest.RiftJade.SLOTS,
                UNSEEN = com.mrgregles.bsp_core.riftchest.RiftJade.UNSEEN, STALE = com.mrgregles.bsp_core.riftchest.RiftJade.STALE,
                TANKS = com.mrgregles.bsp_core.riftchest.RiftJade.TANKS, QUEUED = com.mrgregles.bsp_core.riftchest.RiftJade.QUEUED,
                PORT = com.mrgregles.bsp_core.riftchest.RiftJade.PORT, FILTERS = com.mrgregles.bsp_core.riftchest.RiftJade.FILTERS;
    }

    private static net.minecraft.nbt.CompoundTag jade(com.mrgregles.bsp_core.riftchest.RiftChestBlockEntity chest, ServerPlayer viewer, @javax.annotation.Nullable net.minecraft.core.Direction side) {
        return com.mrgregles.bsp_core.riftchest.RiftJade.data(chest, viewer.getUUID(), side);
    }

    @GameTest(template = EMPTY, batch = "rift_w", timeoutTicks = 100)
    public void rift_fluids_and_plasma_wait_while_the_store_is_held_elsewhere(GameTestHelper h) {
        ServerPlayer lead = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        MinecraftServer server = lead.server;
        var W = net.minecraft.core.Direction.WEST;
        var water = net.minecraft.world.level.material.Fluids.WATER;
        withBackend(LocalRiftBackend.inMemory(), b -> {
            h.assertTrue(Teams.create(lead, name("Queue"), ChatFormatting.AQUA).ok(), "the team is made");
            UUID team = Teams.teamOf(server, lead.getUUID()).id;
            net.minecraft.core.BlockPos pos = placeChest(h, lead);
            var chest = (com.mrgregles.bsp_core.riftchest.RiftChestBlockEntity) h.getLevel().getBlockEntity(pos);
            for (int t = 1; t <= 3; t++) {
                use(lead, pos, com.mrgregles.bsp_core.registry.ModItems.RIFT_TANK_UPGRADES, t);
            }
            fit(lead, pos, W, com.mrgregles.bsp_core.registry.ModItems.RIFT_FLUID_ADAPTER.get());
            place(h, pos.west(), com.mrgregles.bsp_core.registry.ModBlocks.TOTEM_CABLES.get(com.mrgregles.bsp_core.projector.TotemCableBlock.Kind.TETRIUM).get(), lead);
            b.holdElsewhere(team, "moongrove", null, "Alex");
            RiftInbox inbox = RiftInbox.get(server);
            var west = fluidPort(chest, W);
            h.assertTrue(west.fill(fluid(water, 40_000), net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE) == 32_000,
                    "32 buckets of water wait on this server, no more");
            h.assertTrue(west.fill(fluid(net.minecraft.world.level.material.Fluids.LAVA, 1000), net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE) == 1000,
                    "another fluid waits beside it");
            h.assertTrue(chest.accepts(pos.west(), chest.getBlockState(), net.minecraft.core.Direction.EAST), "the teammate's cable on the Fluid Adapter is accepted");
            h.assertTrue(chest.wanted() == 32_000, "plasma room is the queue's 32 buckets, got " + chest.wanted());
            chest.feed(pos.west(), cellPower(2), 0, 0, 5000, new com.mrgregles.bsp_core.plasma.PlasmaAccess(), null);
            h.assertTrue(inbox.plasmaWaiting(team) == 5000 && inbox.waiting(team), "5000 mB of plasma wait in the queue");
            h.assertTrue(chest.wanted() == 27_000, "the queue wants only the rest of its 32 buckets, got " + chest.wanted());
            RiftStores.deliverAll(server);
            h.assertTrue(inbox.fluids(team).size() == 2 && inbox.plasmaWaiting(team) == 5000, "held elsewhere: everything keeps waiting");
            b.release(team, "moongrove");
            RiftStores.deliverAll(server);
            h.assertTrue(!inbox.waiting(team), "free again: the queue is delivered and empty");
            RiftStores.Opened o = open(server, lead);
            RiftStore s = o.store();
            h.assertTrue(s.tanks.get(0).getFluidAmount() == 32_000 && s.tanks.get(1).getFluidAmount() == 1000, "water in tank 1, lava in tank 2");
            h.assertTrue(s.tanks.get(2).holdsPlasma() && s.tanks.get(2).getFluidAmount() == 5000, "plasma in tank 3, got " + s.tanks.get(2).getFluid().getAmount());
            h.assertTrue(s.tanks.get(2).plasmaPowers()[com.mrgregles.bsp_core.plasma.PlasmaItems.CELL_POWERS[0].ordinal()] == 2, "the plasma keeps its power through the queue");
            RiftStores.viewerLeft(server, team, lead.getUUID());
        }, lead);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "rift_x", timeoutTicks = 100)
    public void rift_plasma_goes_out_only_into_a_power_cell(GameTestHelper h) {
        ServerPlayer lead = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        MinecraftServer server = lead.server;
        var W = net.minecraft.core.Direction.WEST;
        withBackend(LocalRiftBackend.inMemory(), b -> {
            h.assertTrue(Teams.create(lead, name("Cells"), ChatFormatting.AQUA).ok(), "the team is made");
            UUID team = Teams.teamOf(server, lead.getUUID()).id;
            net.minecraft.core.BlockPos pos = placeChest(h, lead);
            var chest = (com.mrgregles.bsp_core.riftchest.RiftChestBlockEntity) h.getLevel().getBlockEntity(pos);
            h.assertTrue(!(chest instanceof com.mrgregles.bsp_core.plasma.PlasmaNetwork.Reservoir), "the chest is no plasma source for any run");
            use(lead, pos, com.mrgregles.bsp_core.registry.ModItems.RIFT_TANK_UPGRADES, 1);
            use(lead, pos, com.mrgregles.bsp_core.registry.ModItems.RIFT_TANK_UPGRADES, 2);
            fit(lead, pos, W, com.mrgregles.bsp_core.registry.ModItems.RIFT_FLUID_ADAPTER.get());
            fit(lead, pos, net.minecraft.core.Direction.EAST, com.mrgregles.bsp_core.registry.ModItems.RIFT_ITEM_ADAPTER.get());
            Block cable = com.mrgregles.bsp_core.registry.ModBlocks.TOTEM_CABLES.get(com.mrgregles.bsp_core.projector.TotemCableBlock.Kind.TETRIUM).get();
            place(h, pos.west(), cable, lead);
            place(h, pos.east(), cable, lead);
            h.assertTrue(com.mrgregles.bsp_core.projector.TotemCableBlock.joins(h.getLevel(), pos.west(), net.minecraft.core.Direction.EAST)
                    && !com.mrgregles.bsp_core.projector.TotemCableBlock.joins(h.getLevel(), pos.east(), W), "a cable joins the Fluid Adapter, not the Item Adapter");
            h.assertTrue(!chest.accepts(pos.east(), chest.getBlockState(), W), "plasma never comes in through an Item Adapter");
            com.mrgregles.bsp_core.riftchest.RiftChestBlock.openFor(lead, pos);
            var menu = (com.mrgregles.bsp_core.riftchest.RiftChestMenu) lead.containerMenu;
            RiftStore live = RiftStores.live(team);
            chest.feed(pos.west(), cellPower(3), 0, 0, 10_000, new com.mrgregles.bsp_core.plasma.PlasmaAccess(), null);
            var tank = live.tanks.get(0);
            h.assertTrue(tank.holdsPlasma() && tank.getFluidAmount() == 10_000, "plasma fed through the Fluid Adapter fills tank 1, got " + tank.getFluidAmount());
            h.assertTrue(tank.drain(1000, net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE).isEmpty()
                    && tank.drain(plasma(1000), net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE).isEmpty() && tank.getFluidAmount() == 10_000,
                    "no drain takes plasma out of the tank");
            RiftStores.offerFluid(server, team, fluid(net.minecraft.world.level.material.Fluids.WATER, 1000), false);
            h.assertTrue(live.tanks.get(1).getFluidAmount() == 1000 && tank.getFluidAmount() == 10_000, "water goes past the plasma tank to tank 2");
            int b0 = menu.rows() * 9;
            menu.clickMenuButton(lead, com.mrgregles.bsp_core.riftchest.RiftChestMenu.BUTTON_OUT);
            menu.getSlot(b0).set(new ItemStack(Items.BUCKET));
            h.assertTrue(menu.getSlot(b0).getItem().is(Items.BUCKET) && tank.getFluidAmount() == 10_000, "OUT: an empty bucket takes no plasma");
            menu.getSlot(b0).set(ItemStack.EMPTY);
            ItemStack cell = new ItemStack(item("power_cell_1"));
            int cap = com.mrgregles.bsp_core.plasma.PlasmaItems.capacity(cell);
            menu.getSlot(b0).set(cell);
            ItemStack charged = menu.getSlot(b0).getItem();
            h.assertTrue(com.mrgregles.bsp_core.plasma.PlasmaItems.stored(charged) == Math.min(cap, 10_000) && tank.getFluidAmount() == 10_000 - Math.min(cap, 10_000),
                    "OUT: a Power Cell is charged from the plasma tank, got " + com.mrgregles.bsp_core.plasma.PlasmaItems.stored(charged));
            h.assertTrue(com.mrgregles.bsp_core.plasma.PlasmaItems.powerCount(charged) == 0, "the cell gets the plasma only, no powers stamped");
            RiftStore back = RiftStore.load(live.save());
            h.assertTrue(back.tanks.get(0).holdsPlasma() && back.tanks.get(0).getFluidAmount() == tank.getFluidAmount()
                    && back.tanks.get(0).plasmaPowers()[com.mrgregles.bsp_core.plasma.PlasmaItems.CELL_POWERS[0].ordinal()] == 3, "plasma and its powers survive saving");
            lead.closeContainer();
            h.assertTrue(lead.getInventory().countItem(item("power_cell_1")) == 1, "the cell goes back to the player");
        }, lead);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "rift_y", timeoutTicks = 900)
    public void rift_plasma_cable_run_fills_a_fluid_adapter(GameTestHelper h) {
        ServerPlayer lead = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        MinecraftServer server = lead.server;
        LocalRiftBackend b = LocalRiftBackend.inMemory();
        RiftStores.useBackend(b);
        UUID team;
        try {
            h.assertTrue(Teams.create(lead, name("Run"), ChatFormatting.AQUA).ok(), "the team is made");
            team = Teams.teamOf(server, lead.getUUID()).id;
            // an extractor under a totem, an interface, two cables, then the chest with a Fluid Adapter on its west face
            net.minecraft.core.BlockPos start = new net.minecraft.core.BlockPos(1, 1, 1);
            h.setBlock(start, com.mrgregles.bsp_core.registry.ModBlocks.PLASMA_EXTRACTOR.get());
            h.setBlock(start.above(), com.mrgregles.bsp_core.registry.ModBlocks.SHATTER_TOTEM.get());
            var totem = (com.mrgregles.bsp_core.totem.ShatterTotemBlockEntity) h.getBlockEntity(start.above());
            totem.setOwner(new com.mrgregles.bsp_core.totem.TotemOwner(lead.getUUID(), lead.getGameProfile().getName()));
            h.setBlock(start.east(), com.mrgregles.bsp_core.registry.ModBlocks.PLASMA_INTERFACE.get());
            Block cable = com.mrgregles.bsp_core.registry.ModBlocks.TOTEM_CABLES.get(com.mrgregles.bsp_core.projector.TotemCableBlock.Kind.TETRIUM).get();
            h.setBlock(start.east(2), cable);
            h.setBlock(start.east(3), cable);
            net.minecraft.core.BlockPos rel = start.east(4), pos = h.absolutePos(rel);
            h.setBlock(rel, com.mrgregles.bsp_core.registry.ModBlocks.RIFT_CHEST.get());
            lead.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() - 1.5);
            com.mrgregles.bsp_core.registry.ModBlocks.RIFT_CHEST.get().setPlacedBy(h.getLevel(), pos, h.getLevel().getBlockState(pos), lead, ItemStack.EMPTY);
            use(lead, pos, com.mrgregles.bsp_core.registry.ModItems.RIFT_TANK_UPGRADES, 1);
            fit(lead, pos, net.minecraft.core.Direction.WEST, com.mrgregles.bsp_core.registry.ModItems.RIFT_FLUID_ADAPTER.get()); // the cable already there counts as the fitter's
            open(server, lead);
        } catch (RuntimeException e) {
            RiftStores.forgetAllForTest();
            RiftStores.useBackend(null);
            throw e;
        }
        UUID id = team;
        Runnable done = () -> {
            RiftStores.viewerLeft(server, id, lead.getUUID());
            disbandIfIn(lead);
            RiftStores.forgetAllForTest();
            RiftStores.useBackend(null);
        };
        poll(h, 700, () -> RiftStores.live(id) != null && RiftStores.live(id).tanks.get(0).getFluidAmount() > 0, () -> {
            try {
                var tank = RiftStores.live(id).tanks.get(0);
                h.assertTrue(tank.holdsPlasma(), "the run's plasma fills tank 1");
            } finally {
                done.run();
            }
            h.succeed();
        }, () -> {
            done.run();
            h.fail("no plasma reached the chest through its Fluid Adapter");
        });
    }

    @GameTest(template = EMPTY, batch = "rift_z", timeoutTicks = 100)
    public void rift_fluid_port_needs_a_cable_and_room_and_its_own_kind(GameTestHelper h) {
        ServerPlayer lead = MockPlayers.serverPlayer(h, GameType.SURVIVAL), outsider = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        MinecraftServer server = lead.server;
        var W = net.minecraft.core.Direction.WEST;
        var E = net.minecraft.core.Direction.EAST;
        var water = net.minecraft.world.level.material.Fluids.WATER;
        var exec = net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;
        withBackend(LocalRiftBackend.inMemory(), b -> {
            h.assertTrue(Teams.create(lead, name("Rules"), ChatFormatting.AQUA).ok(), "the team is made");
            UUID team = Teams.teamOf(server, lead.getUUID()).id;
            net.minecraft.core.BlockPos pos = placeChest(h, lead);
            var chest = (com.mrgregles.bsp_core.riftchest.RiftChestBlockEntity) h.getLevel().getBlockEntity(pos);
            fit(lead, pos, W, com.mrgregles.bsp_core.registry.ModItems.RIFT_FLUID_ADAPTER.get());
            fit(lead, pos, E, com.mrgregles.bsp_core.registry.ModItems.RIFT_FLUID_ADAPTER.get());
            place(h, pos.west(), com.mrgregles.bsp_core.registry.ModBlocks.TOTEM_CABLES.get(com.mrgregles.bsp_core.projector.TotemCableBlock.Kind.TETRIUM).get(), lead);
            place(h, pos.east(), com.mrgregles.bsp_core.registry.ModBlocks.PLASMA_INTERFACE.get(), lead);
            h.assertTrue(chest.accepts(pos.west(), chest.getBlockState(), E), "a teammate's cable on the Fluid Adapter is accepted");
            h.assertTrue(!chest.accepts(pos.east(), chest.getBlockState(), W), "a Plasma Interface pressed against the Fluid Adapter feeds nothing: only a cable does");
            // a store seen with no tanks: while held elsewhere, nothing queues for it
            open(server, lead);
            RiftStores.viewerLeft(server, team, lead.getUUID());
            b.holdElsewhere(team, "moongrove", null, "Alex");
            var west = fluidPort(chest, W);
            h.assertTrue(west.fill(fluid(water, 1000), exec) == 0 && chest.wanted() == 0, "a store with no tank queues no fluid and wants no plasma");
            b.release(team, "moongrove");
            // a fluid handler kept past a refit to an Item Adapter takes nothing
            lead.setShiftKeyDown(true);
            com.mrgregles.bsp_core.riftchest.RiftPorts.tryUse(lead, net.minecraft.world.InteractionHand.MAIN_HAND, pos, W);
            lead.setShiftKeyDown(false);
            lead.getInventory().clearContent();
            fit(lead, pos, W, com.mrgregles.bsp_core.registry.ModItems.RIFT_ITEM_ADAPTER.get());
            h.assertTrue(chest.port(W) == com.mrgregles.bsp_core.riftchest.RiftPorts.Kind.ITEM && !west.isFluidValid(0, fluid(water, 1)) && west.fill(fluid(water, 1000), exec) == 0,
                    "the old fluid handler refuses once the face holds an Item Adapter");
            // a player off the team clicking a Fluid Adapter is not stopped there: the click goes on to open their own store
            outsider.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            h.assertTrue(!com.mrgregles.bsp_core.riftchest.RiftPorts.tryUse(outsider, net.minecraft.world.InteractionHand.MAIN_HAND, pos, E), "an outsider's click on a Fluid Adapter is not the port's");
            h.getLevel().setBlockAndUpdate(pos.east(), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
        }, lead);
        h.succeed();
    }

    static void poll(GameTestHelper h, int ticks, java.util.function.BooleanSupplier ok, Runnable then, Runnable fail) {
        if (ok.getAsBoolean()) {
            then.run();
        } else if (ticks <= 0) {
            fail.run();
        } else {
            h.runAfterDelay(1, () -> poll(h, ticks - 1, ok, then, fail));
        }
    }

    // ------------------------------------------------------------------ the line audit (2026-12-17)

    /** A backend whose writes wait until the test answers them, counting renewals: a write still under way when the next second comes. */
    private static final class SlowWrites implements com.mrgregles.bsp_core.riftchest.RiftBackend {
        final LocalRiftBackend inner = LocalRiftBackend.inMemory();
        final java.util.List<Runnable> pending = new java.util.ArrayList<>();
        int renewals;

        @Override
        public void take(UUID team, String server, @javax.annotation.Nullable UUID player, String playerName, int leaseSeconds, boolean create, Consumer<Take> then) {
            inner.take(team, server, player, playerName, leaseSeconds, create, then);
        }

        @Override
        public void renew(UUID team, String server, int leaseSeconds, Consumer<Boolean> then) {
            renewals++;
            inner.renew(team, server, leaseSeconds, then);
        }

        @Override
        public void write(UUID team, String server, RiftStore copy, Consumer<Written> then) {
            pending.add(() -> inner.write(team, server, copy, then));
        }

        @Override
        public void release(UUID team, String server) {
            inner.release(team, server);
        }

        @Override
        public void freeze(UUID team, UUID leader, int keepDays, long nowMs) {
            inner.freeze(team, leader, keepDays, nowMs);
        }

        @Override
        public void reclaim(UUID leader, UUID newTeam, Consumer<Boolean> then) {
            inner.reclaim(leader, newTeam, then);
        }

        @Override
        public void takeDue(long nowMs, Consumer<java.util.List<Frozen>> then) {
            inner.takeDue(nowMs, then);
        }

        @Override
        public void list(@javax.annotation.Nullable UUID team, Consumer<java.util.List<Listed>> then) {
            inner.list(team, then);
        }

        @Override
        public void takeForStaff(UUID team, String server, int leaseSeconds, boolean create, int graceSeconds, Consumer<Take> then) {
            inner.takeForStaff(team, server, leaseSeconds, create, graceSeconds, then);
        }

        @Override
        public void writeOwing(UUID team, String server, RiftStore copy, UUID player, java.util.List<String> owed, Consumer<Written> then) {
            pending.add(() -> inner.writeOwing(team, server, copy, player, owed, then));
        }

        @Override
        public void seasonReset() {
            inner.seasonReset();
        }

        void answerAll() {
            while (!pending.isEmpty()) {
                pending.remove(0).run();
            }
        }
    }

    @GameTest(template = EMPTY, batch = "rift_audit_a")
    public void rift_hold_is_renewed_while_a_write_is_under_way(GameTestHelper h) {
        ServerPlayer lead = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        MinecraftServer server = lead.server;
        SlowWrites b = new SlowWrites();
        RiftStores.useBackend(b);
        try {
            h.assertTrue(Teams.create(lead, name("Renew"), ChatFormatting.AQUA).ok(), "the team is made");
            UUID team = Teams.teamOf(server, lead.getUUID()).id;
            open(server, lead);
            long renewDue = System.currentTimeMillis() + 60_000L / 3 + 1_000L; // past the renew time for the default 60 s hold
            RiftStores.offer(server, team, new ItemStack(Items.IRON_INGOT, 5), false);
            RiftStores.secondTick(server, renewDue);
            h.assertTrue(!b.pending.isEmpty(), "a write is under way (a pipe changed the store)");
            h.assertTrue(b.renewals == 1, "the hold is renewed though a write is under way, got " + b.renewals);
            b.answerAll();
            RiftStores.offer(server, team, new ItemStack(Items.IRON_INGOT, 5), false);
            RiftStores.secondTick(server, renewDue + 60_000L / 3 + 1_000L);
            h.assertTrue(b.renewals == 2, "and again at the next renew time, got " + b.renewals);
            b.answerAll();
            RiftStores.viewerLeft(server, team, lead.getUUID());
            b.answerAll();
        } finally {
            disbandIfIn(lead);
            b.answerAll();
            RiftStores.forgetAllForTest();
            RiftStores.useBackend(null);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "rift_audit_b")
    public void rift_hold_past_its_time_is_its_holders_until_another_server_takes_it(GameTestHelper h) {
        UUID team = UUID.randomUUID();
        LocalRiftBackend b = LocalRiftBackend.inMemory();
        com.mrgregles.bsp_core.riftchest.RiftBackend.Written[] w = {null};
        Boolean[] renewed = {null};
        b.take(team, "here", null, "", 60, true, t -> h.assertTrue(t.store() != null, "this server takes the store"));
        RiftStore s = new RiftStore();
        s.insert(new ItemStack(Items.DIAMOND, 3), false);
        b.expireForTest(team); // a database outage or a stall longer than the hold
        b.write(team, "here", s, x -> w[0] = x);
        h.assertTrue(w[0] == com.mrgregles.bsp_core.riftchest.RiftBackend.Written.OK, "a hold past its time that nobody took is still written, got " + w[0]);
        b.expireForTest(team);
        b.renew(team, "here", 60, x -> renewed[0] = x);
        h.assertTrue(Boolean.TRUE.equals(renewed[0]), "and renewed");
        b.expireForTest(team);
        b.take(team, "there", null, "", 60, true, t -> h.assertTrue(t.store() != null, "another server takes the expired hold"));
        b.write(team, "here", s, x -> w[0] = x);
        b.renew(team, "here", 60, x -> renewed[0] = x);
        h.assertTrue(w[0] == com.mrgregles.bsp_core.riftchest.RiftBackend.Written.LOST && Boolean.FALSE.equals(renewed[0]),
                "once another server took it, this server's write and renewal are refused");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "rift_audit_c")
    public void rift_disband_writes_an_open_store_and_reclaim_waits_for_a_hold(GameTestHelper h) {
        ServerPlayer lead = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        MinecraftServer server = lead.server;
        withBackend(LocalRiftBackend.inMemory(), b -> {
            // a store changed a moment before the disband (not yet written) arrives whole at the leader's next team
            h.assertTrue(Teams.create(lead, name("Open"), ChatFormatting.BLUE).ok(), "the first team is made");
            UUID first = Teams.teamOf(server, lead.getUUID()).id;
            open(server, lead);
            RiftStores.offer(server, first, new ItemStack(Items.EMERALD, 12), false);
            h.assertTrue(Teams.disband(lead).ok(), "the team is disbanded with its store open and unwritten");
            h.assertTrue(Teams.create(lead, name("Next"), ChatFormatting.GREEN).ok(), "the leader makes a new team");
            UUID second = Teams.teamOf(server, lead.getUUID()).id;
            RiftStores.Opened o = open(server, lead);
            h.assertTrue(o.answer() == RiftStores.Answer.OPENED && count(o.store(), Items.EMERALD) == 12, "the new team has the 12 emeralds put in just before");
            RiftStores.viewerLeft(server, second, lead.getUUID());
            // another server holding the waiting store in time: the new team takes it over only once that hold ends
            h.assertTrue(Teams.disband(lead).ok(), "disbanded again");
            b.holdElsewhere(second, "other", null, "Someone");
            h.assertTrue(Teams.create(lead, name("Third"), ChatFormatting.RED).ok(), "a third team");
            h.assertTrue(b.waitingForTest(second), "while another server holds it, the store keeps waiting");
            b.release(second, "other");
            RiftStores.secondTick(server, System.currentTimeMillis() + 6_000L);
            h.assertTrue(!b.waitingForTest(second), "once it is let go, the next try gives it to the new team");
            UUID third = Teams.teamOf(server, lead.getUUID()).id;
            RiftStores.Opened o3 = open(server, lead);
            h.assertTrue(count(o3.store(), Items.EMERALD) == 12, "the third team has the emeralds");
            RiftStores.viewerLeft(server, third, lead.getUUID());
        }, lead);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "rift_audit_d")
    public void rift_store_refuses_forbidden_items_kept_in_a_backpack(GameTestHelper h) {
        ItemStack coin = new ItemStack(item("gold_shatter_coin"));
        ItemStack pack = RaidStorageGameTests.standIn("rift_audit_coin", new ItemStack(Items.BREAD, 3), coin);
        ItemStack clean = RaidStorageGameTests.standIn("rift_audit_clean", new ItemStack(Items.BREAD, 3));
        ItemStack kit = new ItemStack(Items.IRON_SWORD);
        try {
            h.assertTrue(!RiftRules.allowed(pack), "a storage item keeping a Shatter Coin in the world is refused");
            h.assertTrue(RiftRules.allowed(clean), "one keeping only bread is taken");
            ItemStack nested = new ItemStack(Items.SHULKER_BOX);
            net.minecraft.nbt.ListTag items = new net.minecraft.nbt.ListTag();
            net.minecraft.nbt.CompoundTag inner = pack.save(new net.minecraft.nbt.CompoundTag());
            inner.putByte("Slot", (byte) 0);
            items.add(inner);
            nested.getOrCreateTagElement("BlockEntityTag").put("Items", items);
            h.assertTrue(!RiftRules.allowed(nested), "the same storage item inside a shulker box is refused too");
            h.assertTrue(RiftRules.allowed(kit), "a plain sword is taken");
        } finally {
            RaidStorageGameTests.forget("rift_audit_coin", "rift_audit_clean");
        }
        h.succeed();
    }

    // ------------------------------------------------------------------ EC-11: the staff api (BspRiftChest)

    private static com.mrgregles.bsp_core.api.BspRiftChest.Answer[] answerBox() {
        return new com.mrgregles.bsp_core.api.BspRiftChest.Answer[1];
    }

    private static com.mrgregles.bsp_core.api.BspRiftChest.Detail detail(MinecraftServer server, UUID team) {
        com.mrgregles.bsp_core.api.BspRiftChest.Detail[] d = {null};
        com.mrgregles.bsp_core.api.BspRiftChest.store(server, team, x -> d[0] = x);
        return d[0];
    }

    @GameTest(template = EMPTY, batch = "rift_staff_a")
    public void rift_staff_lists_and_reads_every_store(GameTestHelper h) {
        ServerPlayer lead = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        MinecraftServer server = lead.server;
        withBackend(LocalRiftBackend.inMemory(), b -> {
            String name = name("Panel");
            h.assertTrue(Teams.create(lead, name, ChatFormatting.AQUA).ok(), "the team is made");
            UUID team = Teams.teamOf(server, lead.getUUID()).id;
            net.minecraft.core.BlockPos pos = placeChest(h, lead);
            use(lead, pos, com.mrgregles.bsp_core.registry.ModItems.RIFT_TANK_UPGRADES, 1);
            open(server, lead);
            RiftStores.offer(server, team, new ItemStack(Items.IRON_INGOT, 20), false);
            RiftStores.offer(server, team, new ItemStack(Items.DIAMOND, 3), false);
            RiftStores.offerFluid(server, team, new net.minecraftforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.WATER, 2000), false);
            // open here: the panel sees it as it is now, and who has it open
            java.util.List<com.mrgregles.bsp_core.api.BspRiftChest.Summary>[] all = new java.util.List[1];
            com.mrgregles.bsp_core.api.BspRiftChest.stores(server, x -> all[0] = x);
            var mine = all[0].stream().filter(s -> s.team().equals(team)).findFirst().orElse(null);
            h.assertTrue(mine != null && mine.teamName().equals(name) && mine.used() == 2 && mine.slots() == 27, "the list shows the team's store: " + mine);
            h.assertTrue(mine.openBy() != null && mine.openBy().playerName().equals(Teams.nameOf(server, lead.getUUID())), "and who has it open: " + mine.openBy());
            h.assertTrue(mine.tanks().size() == 1 && mine.tanks().get(0).fluid().equals("minecraft:water") && mine.tanks().get(0).mB() == 2000
                    && mine.tanks().get(0).capacityMb() == 32_000, "and its tank: " + mine.tanks());
            RiftStores.viewerLeft(server, team, lead.getUUID());
            var d = detail(server, team);
            h.assertTrue(d != null && d.slots().size() == 27 && d.slots().get(0).is(Items.IRON_INGOT) && d.slots().get(0).getCount() == 20
                    && d.slots().get(1).is(Items.DIAMOND) && d.tankTier() == 1 && d.summary().openBy() == null, "the store in full, nobody in it now");
            h.assertTrue(d.summary().stamp() != 0 && d.summary().stamp() != com.mrgregles.bsp_core.api.BspRiftChest.emptyStamp(), "it carries the store's own stamp");
            h.assertTrue(detail(server, UUID.randomUUID()) == null, "a team with no store has none to show");
        }, lead);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "rift_staff_b")
    public void rift_staff_change_is_refused_while_open_or_stale(GameTestHelper h) {
        ServerPlayer lead = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        MinecraftServer server = lead.server;
        withBackend(LocalRiftBackend.inMemory(), b -> {
            h.assertTrue(Teams.create(lead, name("Stale"), ChatFormatting.AQUA).ok(), "the team is made");
            UUID team = Teams.teamOf(server, lead.getUUID()).id;
            open(server, lead);
            RiftStores.offer(server, team, new ItemStack(Items.IRON_INGOT, 4), false);
            long stamp = detail(server, team).summary().stamp();
            var a = answerBox();
            com.mrgregles.bsp_core.api.BspRiftChest.put(server, team, stamp, java.util.List.of(new ItemStack(Items.APPLE, 5)), "Mod (panel)", x -> a[0] = x);
            h.assertTrue(!a[0].ok() && a[0].key().equals("in_use") && a[0].openBy() != null && a[0].openBy().playerName().equals(Teams.nameOf(server, lead.getUUID())),
                    "refused while a player has it open here, naming them: " + a[0]);
            RiftStores.viewerLeft(server, team, lead.getUUID());
            stamp = detail(server, team).summary().stamp();
            open(server, lead);
            RiftStores.offer(server, team, new ItemStack(Items.IRON_INGOT, 1), false); // a player changes it after the panel read it
            RiftStores.viewerLeft(server, team, lead.getUUID());
            com.mrgregles.bsp_core.api.BspRiftChest.put(server, team, stamp, java.util.List.of(new ItemStack(Items.APPLE, 5)), "Mod (panel)", x -> a[0] = x);
            h.assertTrue(!a[0].ok() && a[0].key().equals("stale") && a[0].stamp() != stamp, "refused as stale after a change, with the new stamp: " + a[0]);
            long fresh = a[0].stamp();
            b.holdElsewhere(team, "moongrove", null, "Alex");
            com.mrgregles.bsp_core.api.BspRiftChest.put(server, team, fresh, java.util.List.of(new ItemStack(Items.APPLE, 5)), "Mod (panel)", x -> a[0] = x);
            h.assertTrue(!a[0].ok() && a[0].key().equals("in_use") && a[0].openBy().server().equals("moongrove") && a[0].openBy().playerName().equals("Alex"),
                    "refused while open on another server, naming it: " + a[0]);
            b.release(team, "moongrove");
            com.mrgregles.bsp_core.api.BspRiftChest.put(server, team, fresh, java.util.List.of(new ItemStack(Items.APPLE, 5)), "Mod (panel)", x -> a[0] = x);
            h.assertTrue(a[0].ok() && a[0].key().equals("put") && a[0].stamp() != fresh, "with the stamp read and nobody in it, the change is made: " + a[0]);
            h.assertTrue(detail(server, team).summary().stamp() == a[0].stamp(), "the answer's stamp is the store's now");
        }, lead);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "rift_staff_c")
    public void rift_staff_puts_and_takes_items_with_staff_log_lines(GameTestHelper h) {
        ServerPlayer lead = MockPlayers.serverPlayer(h, GameType.SURVIVAL), target = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        MinecraftServer server = lead.server;
        SeasonData season = SeasonData.get(server);
        try {
            withBackend(LocalRiftBackend.inMemory(), b -> {
                h.assertTrue(Teams.create(lead, name("Return"), ChatFormatting.AQUA).ok(), "the team is made");
                UUID team = Teams.teamOf(server, lead.getUUID()).id;
                var a = answerBox();
                // a team that never opened its store: the empty stamp gives it items
                com.mrgregles.bsp_core.api.BspRiftChest.put(server, team, com.mrgregles.bsp_core.api.BspRiftChest.emptyStamp(),
                        java.util.List.of(new ItemStack(Items.APPLE, 5), new ItemStack(Items.BREAD, 2)), "Mod (panel)", x -> a[0] = x);
                h.assertTrue(a[0].ok() && a[0].key().equals("put"), "items go back to a team with no store yet: " + a[0]);
                var d = detail(server, team);
                h.assertTrue(d.slots().get(0).is(Items.APPLE) && d.slots().get(0).getCount() == 5 && d.slots().get(1).is(Items.BREAD), "the apples and bread are there");
                var last = d.log().get(d.log().size() - 1);
                h.assertTrue(last.kind().equals("STAFF_PUT") && last.who().equals("Mod (panel)") && last.item().is(Items.BREAD) && last.count() == 2,
                        "each put has a staff line in the log: " + last);
                com.mrgregles.bsp_core.api.BspRiftChest.put(server, team, d.summary().stamp(), java.util.List.of(new ItemStack(Items.DIRT), new ItemStack(item("gold_shatter_coin"))),
                        "Mod (panel)", x -> a[0] = x);
                h.assertTrue(!a[0].ok() && a[0].key().equals("refused_item") && a[0].row() == 1, "a Shatter Coin is refused, by its row: " + a[0]);
                java.util.List<ItemStack> lots = new java.util.ArrayList<>();
                for (int i = 0; i < 26; i++) {
                    lots.add(new ItemStack(Items.STONE, 64));
                }
                lots.add(new ItemStack(Items.COBBLESTONE, 10));
                com.mrgregles.bsp_core.api.BspRiftChest.put(server, team, d.summary().stamp(), lots, "Mod (panel)", x -> a[0] = x);
                h.assertTrue(!a[0].ok() && a[0].key().equals("no_room") && a[0].fit() == 25 * 64 && a[0].stamp() == d.summary().stamp(),
                        "27 stacks into 25 free slots: nothing goes in, and it says how many would fit: " + a[0]);
                h.assertTrue(detail(server, team).slots().get(2).isEmpty(), "nothing half done");
                // two apples to a player, then the bread deleted
                com.mrgregles.bsp_core.api.BspRiftChest.take(server, team, d.summary().stamp(), 0, 2, target.getUUID(), "Mod (panel)", x -> a[0] = x);
                h.assertTrue(a[0].ok() && a[0].key().equals("taken"), "two apples taken for a player: " + a[0]);
                int owed = season.pendingItems.getOrDefault(target.getUUID(), java.util.List.of()).stream().filter(s -> s.is(Items.APPLE)).mapToInt(ItemStack::getCount).sum();
                h.assertTrue(owed == 2, "the player is owed the two apples, got " + owed);
                d = detail(server, team);
                h.assertTrue(d.slots().get(0).getCount() == 3 && d.log().get(d.log().size() - 1).kind().equals("STAFF_TAKE"), "three apples left, a staff take line");
                com.mrgregles.bsp_core.api.BspRiftChest.take(server, team, d.summary().stamp(), 1, 0, null, "Mod (panel)", x -> a[0] = x);
                h.assertTrue(a[0].ok() && a[0].key().equals("deleted") && detail(server, team).slots().get(1).isEmpty(), "the bread is deleted: " + a[0]);
                long st = a[0].stamp();
                com.mrgregles.bsp_core.api.BspRiftChest.take(server, team, st, 1, 0, null, "Mod (panel)", x -> a[0] = x);
                h.assertTrue(!a[0].ok() && a[0].key().equals("empty_slot"), "an empty slot: " + a[0]);
                com.mrgregles.bsp_core.api.BspRiftChest.take(server, team, st, 27, 1, null, "Mod (panel)", x -> a[0] = x);
                h.assertTrue(!a[0].ok() && a[0].key().equals("bad_slot"), "a slot the store does not have: " + a[0]);
            }, lead);
        } finally {
            season.pendingItems.remove(target.getUUID());
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "rift_staff_d")
    public void rift_staff_sets_tanks_and_upgrades(GameTestHelper h) {
        ServerPlayer lead = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        MinecraftServer server = lead.server;
        var water = net.minecraft.world.level.material.Fluids.WATER;
        withBackend(LocalRiftBackend.inMemory(), b -> {
            h.assertTrue(Teams.create(lead, name("Tanks"), ChatFormatting.AQUA).ok(), "the team is made");
            UUID team = Teams.teamOf(server, lead.getUUID()).id;
            var a = answerBox();
            long st = com.mrgregles.bsp_core.api.BspRiftChest.emptyStamp();
            com.mrgregles.bsp_core.api.BspRiftChest.setUpgrades(server, team, st, 0, 0, 1, "Mod", x -> a[0] = x);
            h.assertTrue(!a[0].ok() && a[0].key().equals("bad_tier"), "a Capacity Upgrade with no tank: " + a[0]);
            com.mrgregles.bsp_core.api.BspRiftChest.setUpgrades(server, team, st, 1, 2, 1, "Mod", x -> a[0] = x);
            h.assertTrue(a[0].ok() && a[0].key().equals("upgrades_set"), "upgrades set: " + a[0]);
            var d = detail(server, team);
            h.assertTrue(d.slotTier() == 1 && d.slots().size() == 36 && d.summary().tanks().size() == 2 && d.summary().tanks().get(0).capacityMb() == 64_000,
                    "36 slots and two tanks of 64 buckets: " + d.summary());
            com.mrgregles.bsp_core.api.BspRiftChest.setTank(server, team, a[0].stamp(), 1, water, 5000, "Mod", x -> a[0] = x);
            h.assertTrue(a[0].ok() && detail(server, team).summary().tanks().get(1).mB() == 5000, "tank 2 set to 5 buckets of water: " + a[0]);
            long s2 = a[0].stamp();
            com.mrgregles.bsp_core.api.BspRiftChest.setTank(server, team, s2, 0, water, 70_000, "Mod", x -> a[0] = x);
            h.assertTrue(!a[0].ok() && a[0].key().equals("too_much"), "over the tank's size: " + a[0]);
            com.mrgregles.bsp_core.api.BspRiftChest.setTank(server, team, s2, 0, com.mrgregles.bsp_core.plasma.ModFluids.WAVE_PLASMA.get(), 1000, "Mod", x -> a[0] = x);
            h.assertTrue(!a[0].ok() && a[0].key().equals("plasma"), "plasma is never set by hand: " + a[0]);
            com.mrgregles.bsp_core.api.BspRiftChest.setTank(server, team, s2, 3, water, 1000, "Mod", x -> a[0] = x);
            h.assertTrue(!a[0].ok() && a[0].key().equals("no_tank"), "a tank the store does not have: " + a[0]);
            com.mrgregles.bsp_core.api.BspRiftChest.setUpgrades(server, team, s2, 1, 1, 1, "Mod", x -> a[0] = x);
            h.assertTrue(!a[0].ok() && a[0].key().equals("tank_not_empty") && a[0].row() == 1, "tank 2 holds water: " + a[0]);
            com.mrgregles.bsp_core.api.BspRiftChest.setUpgrades(server, team, s2, 1, 2, 0, "Mod", x -> a[0] = x);
            h.assertTrue(a[0].ok(), "32 buckets still hold its 5: " + a[0]);
            java.util.List<ItemStack> lots = new java.util.ArrayList<>();
            for (int i = 0; i < 28; i++) {
                lots.add(new ItemStack(Items.STONE, 64));
            }
            com.mrgregles.bsp_core.api.BspRiftChest.put(server, team, a[0].stamp(), lots, "Mod", x -> a[0] = x);
            h.assertTrue(a[0].ok(), "28 stacks fill into the fourth row");
            com.mrgregles.bsp_core.api.BspRiftChest.setUpgrades(server, team, a[0].stamp(), 0, 2, 0, "Mod", x -> a[0] = x);
            h.assertTrue(!a[0].ok() && a[0].key().equals("items_in_rows") && a[0].row() == 27, "a filled slot in the row it would cut off: " + a[0]);
            com.mrgregles.bsp_core.api.BspRiftChest.setTank(server, team, a[0].stamp(), 1, null, 0, "Mod", x -> a[0] = x);
            h.assertTrue(a[0].ok() && detail(server, team).summary().tanks().get(1).mB() == 0, "tank 2 emptied: " + a[0]);
            var log = detail(server, team).log();
            h.assertTrue(log.stream().anyMatch(l -> l.kind().equals("STAFF_TAKE") && l.item().is(Items.WATER_BUCKET) && l.count() == 5),
                    "the emptied water is a staff line of 5 buckets");
        }, lead);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "rift_staff_e")
    public void rift_staff_take_owes_nothing_unless_written_and_holds_past_their_time_refuse(GameTestHelper h) {
        ServerPlayer lead = MockPlayers.serverPlayer(h, GameType.SURVIVAL), target = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        MinecraftServer server = lead.server;
        SeasonData season = SeasonData.get(server);
        try {
            withBackend(LocalRiftBackend.inMemory(), b -> {
                h.assertTrue(Teams.create(lead, name("Owed"), ChatFormatting.AQUA).ok(), "the team is made");
                UUID team = Teams.teamOf(server, lead.getUUID()).id;
                var a = answerBox();
                com.mrgregles.bsp_core.api.BspRiftChest.put(server, team, com.mrgregles.bsp_core.api.BspRiftChest.emptyStamp(), java.util.List.of(new ItemStack(Items.APPLE, 5)), "Mod", x -> a[0] = x);
                long s1 = a[0].stamp();
                b.failWrites = 1;
                com.mrgregles.bsp_core.api.BspRiftChest.take(server, team, s1, 0, 2, target.getUUID(), "Mod", x -> a[0] = x);
                h.assertTrue(!a[0].ok() && a[0].key().equals("unreachable") && a[0].stamp() == s1, "a failed write answers unreachable with the stamp: " + a[0]);
                h.assertTrue(!season.pendingItems.containsKey(target.getUUID()) && detail(server, team).slots().get(0).getCount() == 5,
                        "nothing is owed and the store keeps its five apples");
                com.mrgregles.bsp_core.api.BspRiftChest.put(server, team, s1, java.util.List.of(new ItemStack(item("gold_shatter_coin"))), "Mod", x -> a[0] = x);
                h.assertTrue(!a[0].ok() && a[0].key().equals("refused_item") && a[0].stamp() == s1, "a refusal before reading keeps the stamp given: " + a[0]);
                com.mrgregles.bsp_core.api.BspRiftChest.setUpgrades(server, team, s1, 9, 0, 0, "Mod", x -> a[0] = x);
                h.assertTrue(!a[0].ok() && a[0].key().equals("bad_tier") && a[0].stamp() == s1, "so does bad_tier: " + a[0]);
                // another server's hold run out a minute ago (it may only have lost the database): still in use, and listed so
                b.holdElsewhere(team, "moongrove", null, "Alex");
                b.expireForTest(team, 60_000L);
                com.mrgregles.bsp_core.api.BspRiftChest.put(server, team, s1, java.util.List.of(new ItemStack(Items.BREAD)), "Mod", x -> a[0] = x);
                h.assertTrue(!a[0].ok() && a[0].key().equals("in_use") && a[0].openBy().server().equals("moongrove") && a[0].stamp() == s1,
                        "a hold a minute past its time still refuses a staff change: " + a[0]);
                java.util.List<com.mrgregles.bsp_core.api.BspRiftChest.Summary>[] all = new java.util.List[1];
                com.mrgregles.bsp_core.api.BspRiftChest.stores(server, x -> all[0] = x);
                h.assertTrue(all[0].stream().anyMatch(s -> s.team().equals(team) && s.openBy() != null && s.openBy().server().equals("moongrove")), "and the list names it");
                b.expireForTest(team, 400_000L);
                com.mrgregles.bsp_core.api.BspRiftChest.take(server, team, s1, 0, 2, target.getUUID(), "Mod", x -> a[0] = x);
                h.assertTrue(a[0].ok() && a[0].key().equals("taken"), "a hold long past its time no longer does: " + a[0]);
                int owed = season.pendingItems.getOrDefault(target.getUUID(), java.util.List.of()).stream().filter(s -> s.is(Items.APPLE)).mapToInt(ItemStack::getCount).sum();
                h.assertTrue(owed == 2, "the written take owes the two apples, got " + owed);
                // a flowing fluid is kept as its source
                com.mrgregles.bsp_core.api.BspRiftChest.setUpgrades(server, team, a[0].stamp(), 0, 1, 0, "Mod", x -> a[0] = x);
                com.mrgregles.bsp_core.api.BspRiftChest.setTank(server, team, a[0].stamp(), 0, net.minecraft.world.level.material.Fluids.FLOWING_WATER, 1000, "Mod", x -> a[0] = x);
                h.assertTrue(a[0].ok() && detail(server, team).summary().tanks().get(0).fluid().equals("minecraft:water"), "flowing water is kept as water: " + a[0]);
            }, lead);
        } finally {
            season.pendingItems.remove(target.getUUID());
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "rift_staff_f")
    public void rift_staff_change_waiting_behind_a_take_is_answered_on_a_reset(GameTestHelper h) {
        ServerPlayer lead = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        MinecraftServer server = lead.server;
        SlowWrites b = new SlowWrites();
        RiftStores.useBackend(b);
        try {
            h.assertTrue(Teams.create(lead, name("Waits"), ChatFormatting.AQUA).ok(), "the team is made");
            UUID team = Teams.teamOf(server, lead.getUUID()).id;
            var first = answerBox();
            var second = answerBox();
            long empty = com.mrgregles.bsp_core.api.BspRiftChest.emptyStamp();
            com.mrgregles.bsp_core.api.BspRiftChest.put(server, team, empty, java.util.List.of(new ItemStack(Items.APPLE)), "Mod", x -> first[0] = x);
            h.assertTrue(first[0] == null && !b.pending.isEmpty(), "the first change is being written");
            com.mrgregles.bsp_core.api.BspRiftChest.put(server, team, empty, java.util.List.of(new ItemStack(Items.BREAD)), "Mod", x -> second[0] = x);
            h.assertTrue(second[0] == null, "the second waits behind it");
            RiftStores.seasonReset(server);
            h.assertTrue(second[0] != null && second[0].key().equals("unreachable") && second[0].stamp() == empty, "a reset answers the waiting change: " + second[0]);
        } finally {
            b.answerAll();
            disbandIfIn(lead);
            RiftStores.forgetAllForTest();
            RiftStores.useBackend(null);
        }
        h.succeed();
    }

    // ------------------------------------------------------------------ EC-10: JEI and EMI information pages

    @GameTest(template = EMPTY, batch = "rift_info")
    public void rift_info_pages_name_real_items_and_have_text(GameTestHelper h) {
        var lang = net.minecraft.locale.Language.getInstance();
        java.util.Set<String> shown = new java.util.HashSet<>();
        for (var page : com.mrgregles.bsp_core.compat.BspProcesses.INFO) {
            h.assertTrue(lang.has(page.getKey()), "the page " + page.getKey() + " has its text");
            for (String id : page.getValue()) {
                h.assertTrue(item(id) != null && item(id) != Items.AIR, page.getKey() + " names an item that exists: " + id);
                shown.add(id);
            }
        }
        for (String id : java.util.List.of("rift_chest", "rift_item_adapter", "rift_fluid_adapter", "rift_slot_upgrade_1", "rift_slot_upgrade_2",
                "rift_slot_upgrade_3", "rift_tank_upgrade_1", "rift_tank_upgrade_2", "rift_tank_upgrade_3", "rift_capacity_upgrade_1",
                "rift_capacity_upgrade_2", "rift_capacity_upgrade_3", "dimensional_core", "teleport_core")) {
            h.assertTrue(shown.contains(id), "JEI and EMI show an information page on " + id);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "rift_h")
    public void rift_season_reset_empties_the_stores(GameTestHelper h) {
        ServerPlayer lead = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        MinecraftServer server = lead.server;
        withBackend(LocalRiftBackend.inMemory(), b -> {
            h.assertTrue(Teams.create(lead, name("Season"), ChatFormatting.LIGHT_PURPLE).ok(), "the team is made");
            UUID team = Teams.teamOf(server, lead.getUUID()).id;
            open(server, lead);
            RiftStores.offer(server, team, new ItemStack(Items.LAPIS_LAZULI, 30), false);
            RiftStores.viewerLeft(server, team, lead.getUUID());
            RiftStores.seasonReset(server);
            RiftStores.Opened o = open(server, lead);
            h.assertTrue(o.answer() == RiftStores.Answer.OPENED && o.store().contents().isEmpty(), "after the reset the team's store is empty");
            RiftStores.viewerLeft(server, team, lead.getUUID());
        }, lead);
        h.succeed();
    }
}
