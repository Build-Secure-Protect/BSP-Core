package com.mrgregles.bsp_core.gametest;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.compat.SophisticatedBackpacksCompat;
import com.mrgregles.bsp_core.gametest.RiftPipeGameTests.R;
import com.mrgregles.bsp_core.relocation.Backups;
import com.mrgregles.bsp_core.relocation.BlockMover;
import com.mrgregles.bsp_core.relocation.Box;
import com.mrgregles.bsp_core.relocation.Restorer;
import com.mrgregles.bsp_core.relocation.RollbackPreview;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.items.IItemHandler;

import java.io.IOException;
import java.util.Optional;
import java.util.UUID;

/**
 * GameTests for Sophisticated Backpacks in a full rollback (FR-6c), against the pack's own ({@code -PwithStorage}; without it they pass
 * as skipped). A backpack's items are in the world's data under the id on its item, placed or not.
 */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class RelocationBackpackRollbackGameTests {
    private static final String EMPTY = "empty";
    private static final String BATCH = "relocation_backpack_rollback";
    private static final Vec3i EAST = new Vec3i(12, 0, 0);
    private static final BlockPos CONTROLLER = new BlockPos(2, 2, 2), PACK = new BlockPos(3, 2, 2), OTHER = new BlockPos(5, 2, 3), CHEST = new BlockPos(2, 1, 3),
            FAR = new BlockPos(8, 2, 7);
    private static final BlockPos MIN = new BlockPos(1, 1, 1), MAX = new BlockPos(5, 3, 3);

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new GameTestAssertException(what);
        }
    }

    private static IItemHandler items(GameTestHelper h, BlockPos rel) {
        BlockEntity be = h.getBlockEntity(rel);
        check(be != null, "a block entity at " + rel.toShortString());
        return be.getCapability(ForgeCapabilities.ITEM_HANDLER, Direction.UP).orElseThrow(() -> new GameTestAssertException("no items at " + rel.toShortString()));
    }

    private static int in(GameTestHelper h, BlockPos rel, Item item) {
        IItemHandler s = items(h, rel);
        int n = 0;
        for (int i = 0; i < s.getSlots(); i++) {
            n += s.getStackInSlot(i).is(item) ? s.getStackInSlot(i).getCount() : 0;
        }
        return n;
    }

    private static void put(GameTestHelper h, BlockPos rel, ItemStack stack) {
        IItemHandler s = items(h, rel);
        for (int i = 0; i < s.getSlots() && !stack.isEmpty(); i++) {
            stack = s.insertItem(i, stack, false);
        }
        check(stack.isEmpty(), "everything goes into " + rel.toShortString());
    }

    private static void take(GameTestHelper h, BlockPos rel, Item item, int count) {
        IItemHandler s = items(h, rel);
        for (int i = 0; i < s.getSlots() && count > 0; i++) {
            if (s.getStackInSlot(i).is(item)) {
                count -= s.extractItem(i, count, false).getCount();
            }
        }
        check(count == 0, "enough to take at " + rel.toShortString());
    }

    /** A backpack with an id and {@code holds} in it. */
    private static ItemStack pack(ItemStack... holds) {
        check(SophisticatedBackpacksCompat.present(), "the mod's slots are reached"); // looks them up: the first slots() of a run finds none otherwise
        ItemStack s = new ItemStack(RiftPipeGameTests.item("sophisticatedbackpacks:backpack"));
        s.getOrCreateTag().putUUID(SophisticatedBackpacksCompat.CONTENTS_UUID, UUID.randomUUID());
        for (int i = 0; i < holds.length; i++) {
            SophisticatedBackpacksCompat.slots(s).setStackInSlot(i, holds[i]);
        }
        return s;
    }

    private static UUID id(ItemStack pack) {
        return SophisticatedBackpacksCompat.contentsUuid(pack).orElse(null);
    }

    /** What the mod keeps under {@code id}, or null. */
    private static CompoundTag store(UUID id) {
        Object all = R.callStatic(R.cls("net.p3pp3rf1y.sophisticatedbackpacks.backpack.BackpackStorage"), "get");
        return id == null ? null : (CompoundTag) ((Optional<?>) R.call(all, "getBackpackContents", id)).orElse(null);
    }

    private static int in(ItemStack pack, Item item) {
        IItemHandler s = SophisticatedBackpacksCompat.slots(pack);
        if (s == null || store(id(pack)) == null) {
            return -1;
        }
        int n = 0;
        for (int i = 0; i < s.getSlots(); i++) {
            n += s.getStackInSlot(i).is(item) ? s.getStackInSlot(i).getCount() : 0;
        }
        return n;
    }

    private static void place(GameTestHelper h, ItemStack pack, BlockPos rel) {
        h.setBlock(rel.below(), Blocks.STONE);
        h.setBlock(rel, RiftPipeGameTests.block("sophisticatedbackpacks:backpack"));
        R.call(h.getBlockEntity(rel), "setBackpack", pack);
    }

    /** The backpack placed at {@code rel}, as the item it is. */
    private static ItemStack placed(GameTestHelper h, BlockPos rel) {
        check(h.getBlockEntity(rel) != null, "a backpack at " + rel.toShortString());
        return (ItemStack) R.call(R.call(h.getBlockEntity(rel), "getBackpackWrapper"), "getBackpack");
    }

    private static ItemStack taken(GameTestHelper h, BlockPos rel) {
        ItemStack s = placed(h, rel).copy();
        h.getLevel().removeBlock(h.absolutePos(rel), false);
        h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(h.absolutePos(rel)).inflate(2)).forEach(ItemEntity::discard);
        return s;
    }

    private static ItemStack inChest(GameTestHelper h, BlockPos chest) {
        check(h.getBlockEntity(chest) instanceof Container, "a chest at " + chest.toShortString());
        return ((Container) h.getBlockEntity(chest)).getItem(4);
    }

    private static void chest(GameTestHelper h, ItemStack holds) {
        h.setBlock(CHEST, Blocks.CHEST);
        ((Container) h.getBlockEntity(CHEST)).setItem(4, holds);
    }

    private static Restorer run(GameTestHelper h, String id, boolean undo) {
        try {
            MinecraftServer server = h.getLevel().getServer();
            return undo ? Restorer.undo(server, id, 8, "gametest", false, null) : Restorer.rollback(server, id, 8, "gametest", false, null);
        } catch (IOException e) {
            throw new GameTestAssertException("backup unreadable: " + e);
        }
    }

    private static void ran(Restorer r) {
        check(r != null && r.finished(), "still running");
        check(r.phase() == Restorer.Phase.DONE && r.handlerErrors().isEmpty(), "it finished: " + r.gaveUp() + " " + r.handlerErrors());
    }

    private static BlockMover jump(GameTestHelper h) {
        return BlockMover.start(h.getLevel(), Box.of(h.getLevel().dimension(), h.absolutePos(MIN), h.absolutePos(MAX)), EAST, 8, "gametest", null);
    }

    private static void jumped(BlockMover m) {
        check(m != null && m.finished(), "still moving");
        check(m.phase() == BlockMover.Phase.DONE && m.handlerErrors().isEmpty(), "the move finished: " + m.refusal() + " " + m.handlerErrors());
    }

    private static ItemStack link(GameTestHelper h, ItemStack linker, BlockPos rel) {
        Object result = R.callStatic(R.cls("net.p3pp3rf1y.sophisticatedcore.linkedstorage.LinkedStorageService"), "linkWithResult", h.getLevel(), UUID.randomUUID(), linker, h.getBlockEntity(rel));
        check(result.toString().equals("SUCCESS"), "linked: " + result);
        return linker;
    }

    private static void asBefore(GameTestHelper h, String when) {
        check(in(h, PACK, Items.DIAMOND) == 40, when + ": 40 diamonds in the placed backpack, got " + in(h, PACK, Items.DIAMOND));
        check(in(h, CONTROLLER, Items.DIAMOND) == 40, when + ": the controller reaches them once, got " + in(h, CONTROLLER, Items.DIAMOND));
        check(in(h, OTHER, Items.EMERALD) == 30, when + ": 30 emeralds in the other one, got " + in(h, OTHER, Items.EMERALD));
        ItemStack chest = inChest(h, CHEST);
        check(in(chest, Items.GOLD_INGOT) == 25, when + ": 25 gold in the backpack in the chest, got " + in(chest, Items.GOLD_INGOT));
        ItemStack inner = SophisticatedBackpacksCompat.slots(chest).getStackInSlot(1);
        check(in(inner, Items.LAPIS_LAZULI) == 7, when + ": 7 lapis in the backpack in that one, got " + in(inner, Items.LAPIS_LAZULI));
    }

    @GameTest(template = EMPTY, batch = BATCH + "_1", timeoutTicks = 1200)
    public static void relocation_rollback_brings_backpack_contents_back(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_rollback_brings_backpack_contents_back", "sophisticatedbackpacks", "sophisticatedstorage")) {
            return;
        }
        RelocationTestTeams.roof(h);
        place(h, pack(new ItemStack(Items.DIAMOND, 40)), PACK);
        h.setBlock(CONTROLLER.below(), Blocks.STONE);
        h.setBlock(CONTROLLER, RiftPipeGameTests.block("sophisticatedstorage:controller")); // last: it counts a backpack's slots as it joins
        place(h, pack(new ItemStack(Items.EMERALD, 30)), OTHER);
        chest(h, pack(new ItemStack(Items.GOLD_INGOT, 25), pack(new ItemStack(Items.LAPIS_LAZULI, 7))));
        BlockMover[] m = new BlockMover[1];
        Restorer[] r = new Restorer[1];
        ItemStack[] mine = new ItemStack[2];
        RollbackPreview[] p = new RollbackPreview[1];
        h.startSequence().thenIdle(2).thenExecute(() -> R.call(h.getBlockEntity(PACK), "tryToAddToController")).thenWaitUntil(() -> asBefore(h, "built")).thenExecute(() -> m[0] = jump(h)).thenWaitUntil(() -> jumped(m[0])).thenExecute(() -> {
            take(h, PACK.offset(EAST), Items.DIAMOND, 30);
            store(id(placed(h, PACK.offset(EAST)))).putString("Since", "the jump");
            mine[0] = taken(h, OTHER.offset(EAST)); // a player has them now, and uses them
            SophisticatedBackpacksCompat.slots(mine[0]).extractItem(0, 25, false);
            mine[1] = inChest(h, CHEST.offset(EAST)).copy();
            ((Container) h.getBlockEntity(CHEST.offset(EAST))).setItem(4, ItemStack.EMPTY);
            SophisticatedBackpacksCompat.slots(mine[1]).extractItem(0, 22, false);
            SophisticatedBackpacksCompat.slots(SophisticatedBackpacksCompat.slots(mine[1]).getStackInSlot(1)).extractItem(0, 6, false);
            RollbackPreview.start(h.getLevel().getServer(), m[0].id, false, x -> p[0] = x);
        }).thenWaitUntil(() -> check(p[0] != null, "no preview yet")).thenExecute(() -> {
            check(p[0].possible() && p[0].notCovered.isEmpty(), "backpacks are covered: " + p[0].lines());
            check(p[0].itemsBack.equals(java.util.Map.of("minecraft:diamond", 30L, "minecraft:emerald", 30L, "minecraft:gold_ingot", 25L, "minecraft:lapis_lazuli", 7L,
                    "sophisticatedbackpacks:backpack", 3L)), "what is in them is counted, and no pictures of items: " + p[0].itemsBack);
            r[0] = run(h, m[0].id, false);
        }).thenWaitUntil(() -> ran(r[0])).thenWaitUntil(() -> asBefore(h, "rolled back")).thenExecute(() -> {
            check(!store(id(placed(h, PACK))).contains("Since"), "nothing added since is left in it");
            take(h, PACK, Items.DIAMOND, 1); // used again: what is kept and what the controller reaches follow
            check(in(h, PACK, Items.DIAMOND) == 39 && in(h, CONTROLLER, Items.DIAMOND) == 39 && in(placed(h, PACK).copy(), Items.DIAMOND) == 39, "39 left everywhere, got "
                    + in(h, PACK, Items.DIAMOND) + ", " + in(h, CONTROLLER, Items.DIAMOND) + " and " + in(placed(h, PACK).copy(), Items.DIAMOND));
            check(in(mine[0], Items.EMERALD) == 5 && in(mine[1], Items.GOLD_INGOT) == 3, "the taken ones keep what is in them, " + in(mine[0], Items.EMERALD) + " and " + in(mine[1], Items.GOLD_INGOT));
            check(in(SophisticatedBackpacksCompat.slots(mine[1]).getStackInSlot(1), Items.LAPIS_LAZULI) == 1, "and so does the one inside");
            check(!id(mine[0]).equals(id(placed(h, OTHER))) && !id(mine[1]).equals(id(inChest(h, CHEST))), "the ones that came back share nothing with them");
            r[0] = run(h, m[0].id, true);
        }).thenWaitUntil(() -> ran(r[0])).thenExecute(() -> {
            check(in(h, PACK.offset(EAST), Items.DIAMOND) == 10, "undone: 10 diamonds in the backpack, got " + in(h, PACK.offset(EAST), Items.DIAMOND));
            h.assertBlockPresent(Blocks.AIR, OTHER.offset(EAST));
            check(inChest(h, CHEST.offset(EAST)).isEmpty(), "undone: none in the chest");
            check(in(mine[0], Items.EMERALD) == 5 && in(mine[1], Items.GOLD_INGOT) == 3, "the taken ones are left alone");
            r[0] = run(h, m[0].id, false);
        }).thenWaitUntil(() -> ran(r[0])).thenWaitUntil(() -> asBefore(h, "rolled back again")).thenExecute(() -> Backups.forget(h.getLevel().getServer(), m[0].id)).thenSucceed();
    }

    /** A backpack with an id and nothing kept for it yet, taken and filled since: the one that comes back has an id of its own. Stopped and run again, the same one. */
    @GameTest(template = EMPTY, batch = BATCH + "_2", timeoutTicks = 1200)
    public static void relocation_rollback_shares_no_unused_backpack(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_rollback_shares_no_unused_backpack", "sophisticatedbackpacks")) {
            return;
        }
        RelocationTestTeams.roof(h);
        chest(h, pack());
        place(h, pack(new ItemStack(Items.DIAMOND, 9)), PACK);
        BlockMover[] m = new BlockMover[1];
        Restorer[] r = new Restorer[1];
        ItemStack[] mine = new ItemStack[2];
        UUID[] first = new UUID[2];
        h.startSequence().thenExecute(() -> {
            check(store(id(inChest(h, CHEST))) == null, "nothing is kept for the one in the chest yet");
            m[0] = jump(h);
        }).thenWaitUntil(() -> jumped(m[0])).thenExecute(() -> {
            mine[0] = inChest(h, CHEST.offset(EAST)).copy();
            ((Container) h.getBlockEntity(CHEST.offset(EAST))).setItem(4, ItemStack.EMPTY);
            SophisticatedBackpacksCompat.slots(mine[0]).setStackInSlot(0, new ItemStack(Items.COAL, 11));
            mine[1] = taken(h, PACK.offset(EAST));
            Restorer.failAtForTest = Restorer.Phase.WAKE;
            r[0] = run(h, m[0].id, false);
        }).thenWaitUntil(() -> check(r[0] != null && r[0].finished(), "still running")).thenExecute(() -> {
            check(r[0].phase() == Restorer.Phase.FAILED, "it stopped partway");
            first[0] = id(inChest(h, CHEST));
            first[1] = id(placed(h, PACK));
            r[0] = run(h, m[0].id, false);
        }).thenWaitUntil(() -> ran(r[0])).thenExecute(() -> {
            UUID a = id(inChest(h, CHEST)), b = id(placed(h, PACK));
            check(a != null && a.equals(first[0]) && b != null && b.equals(first[1]), "the same new ids both times");
            check(!a.equals(id(mine[0])) && !b.equals(id(mine[1])), "not the taken ones' ids");
            check(in(h, PACK, Items.DIAMOND) == 9 && in(mine[0], Items.COAL) == 11 && in(inChest(h, CHEST), Items.COAL) <= 0, "each has its own");
            Backups.forget(h.getLevel().getServer(), m[0].id);
        }).thenSucceed();
    }

    /** Linked backpacks share one content with other places: it is never rolled back, and the block comes home as it stands. */
    @GameTest(template = EMPTY, batch = BATCH + "_3", timeoutTicks = 1200)
    public static void relocation_rollback_leaves_linked_backpacks_as_they_are(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_rollback_leaves_linked_backpacks_as_they_are", "sophisticatedbackpacks")) {
            return;
        }
        RelocationTestTeams.roof(h);
        place(h, pack(new ItemStack(Items.DIAMOND, 20)), PACK);
        place(h, pack(new ItemStack(Items.EMERALD, 10)), OTHER);
        place(h, pack(), FAR);
        ItemStack linker = new ItemStack(RiftPipeGameTests.item("sophisticatedcore:ender_linker"), 4);
        link(h, link(h, linker, PACK), FAR);
        BlockMover[] m = new BlockMover[1];
        Restorer[] r = new Restorer[1];
        RollbackPreview[] p = new RollbackPreview[1];
        h.startSequence().thenWaitUntil(() -> check(in(h, FAR, Items.DIAMOND) == 20, "linked")).thenExecute(() -> m[0] = jump(h)).thenWaitUntil(() -> jumped(m[0])).thenExecute(() -> {
            take(h, FAR, Items.DIAMOND, 5);
            link(h, new ItemStack(linker.getItem()), OTHER.offset(EAST));
            take(h, OTHER.offset(EAST), Items.EMERALD, 4);
            RollbackPreview.start(h.getLevel().getServer(), m[0].id, false, x -> p[0] = x);
        }).thenWaitUntil(() -> check(p[0] != null, "no preview yet")).thenExecute(() -> {
            check(p[0].linked == 2 && p[0].notCovered.isEmpty(), "the preview names them: " + p[0].lines());
            r[0] = run(h, m[0].id, false);
        }).thenWaitUntil(() -> ran(r[0])).thenExecute(() -> {
            check(in(h, PACK, Items.DIAMOND) == 15 && in(h, FAR, Items.DIAMOND) == 15, "both show the 15 there are, " + in(h, PACK, Items.DIAMOND) + " and " + in(h, FAR, Items.DIAMOND));
            check(in(h, OTHER, Items.EMERALD) == 6 && R.call(h.getBlockEntity(OTHER), "getLinkedStorageEndpointData") != null, "the one linked since is still linked, with 6, got " + in(h, OTHER, Items.EMERALD));
            r[0] = run(h, m[0].id, true);
        }).thenWaitUntil(() -> ran(r[0])).thenExecute(() -> {
            check(in(h, PACK.offset(EAST), Items.DIAMOND) == 15 && in(h, OTHER.offset(EAST), Items.EMERALD) == 6, "undone: the same at the landing");
            Backups.forget(h.getLevel().getServer(), m[0].id);
        }).thenSucceed();
    }

    /** FR-7: backpacks nobody had used before the jump, filled at the landing and left in the base, come home empty; an undo fills them again. */
    @GameTest(template = EMPTY, batch = BATCH + "_4", timeoutTicks = 1200)
    public static void relocation_rollback_empties_a_backpack_first_used_since(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_rollback_empties_a_backpack_first_used_since", "sophisticatedbackpacks")) {
            return;
        }
        RelocationTestTeams.roof(h);
        chest(h, pack());
        place(h, pack(), PACK);
        BlockMover[] m = new BlockMover[1];
        Restorer[] r = new Restorer[1];
        h.startSequence().thenExecute(() -> {
            check(store(id(inChest(h, CHEST))) == null, "nothing is kept for the one in the chest yet");
            m[0] = jump(h);
        }).thenWaitUntil(() -> jumped(m[0])).thenExecute(() -> {
            SophisticatedBackpacksCompat.slots(inChest(h, CHEST.offset(EAST))).setStackInSlot(0, new ItemStack(Items.COAL, 11));
            put(h, PACK.offset(EAST), new ItemStack(Items.DIAMOND, 13));
            check(in(inChest(h, CHEST.offset(EAST)), Items.COAL) == 11, "11 coal in the one in the chest");
            r[0] = run(h, m[0].id, false);
        }).thenWaitUntil(() -> ran(r[0])).thenExecute(() -> {
            check(in(inChest(h, CHEST), Items.COAL) <= 0, "rolled back: the one in the chest is empty, got " + in(inChest(h, CHEST), Items.COAL));
            check(in(h, PACK, Items.DIAMOND) == 0, "rolled back: the placed one is empty, got " + in(h, PACK, Items.DIAMOND));
            put(h, PACK, new ItemStack(Items.EMERALD, 2)); // and it still works
            check(in(h, PACK, Items.EMERALD) == 2 && in(placed(h, PACK).copy(), Items.EMERALD) == 2, "it takes items again");
            r[0] = run(h, m[0].id, true);
        }).thenWaitUntil(() -> ran(r[0])).thenExecute(() -> {
            check(in(inChest(h, CHEST.offset(EAST)), Items.COAL) == 11 && in(h, PACK.offset(EAST), Items.DIAMOND) == 13 && in(h, PACK.offset(EAST), Items.EMERALD) == 0,
                    "undone: 11 coal and 13 diamonds, got " + in(inChest(h, CHEST.offset(EAST)), Items.COAL) + " and " + in(h, PACK.offset(EAST), Items.DIAMOND));
            Backups.forget(h.getLevel().getServer(), m[0].id);
        }).thenSucceed();
    }
}
