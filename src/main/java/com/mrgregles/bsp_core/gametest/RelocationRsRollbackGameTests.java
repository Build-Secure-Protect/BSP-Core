package com.mrgregles.bsp_core.gametest;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.gametest.RiftPipeGameTests.R;
import com.mrgregles.bsp_core.relocation.Backups;
import com.mrgregles.bsp_core.relocation.BlockMover;
import com.mrgregles.bsp_core.relocation.Box;
import com.mrgregles.bsp_core.relocation.Restorer;
import com.mrgregles.bsp_core.relocation.RollbackPreview;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.items.IItemHandlerModifiable;

import java.io.IOException;
import java.util.UUID;

/**
 * GameTests for Refined Storage in a full rollback (FR-6a), against the pack's own ({@code -PwithPipes}; without it they pass as
 * skipped). A creative controller, a cable, a 1k storage block, a disk drive with a disk in it, and a chest with another disk.
 */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class RelocationRsRollbackGameTests {
    private static final String EMPTY = "empty";
    private static final String BATCH = "relocation_rs_rollback";
    private static final Vec3i EAST = new Vec3i(12, 0, 0);
    private static final BlockPos CONTROLLER = new BlockPos(2, 2, 2), CABLE = new BlockPos(3, 2, 2), STORAGE = new BlockPos(4, 2, 2),
            DRIVE = new BlockPos(3, 2, 3), CHEST = new BlockPos(2, 1, 3);
    private static final BlockPos MIN = new BlockPos(1, 1, 1), MAX = new BlockPos(5, 3, 3);

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new GameTestAssertException(what);
        }
    }

    private static Object api() {
        return R.callStatic(R.cls("com.refinedmods.refinedstorage.apiimpl.API"), "instance");
    }

    private static Object perform() {
        return R.enumValue("com.refinedmods.refinedstorage.api.util.Action", "PERFORM");
    }

    private static Object disks(GameTestHelper h) {
        return R.call(api(), "getStorageDiskManager", h.getLevel());
    }

    private static Object node(GameTestHelper h, BlockPos rel) {
        return R.call(R.call(api(), "getNetworkNodeManager", h.getLevel()), "getNode", h.absolutePos(rel));
    }

    private static Object network(GameTestHelper h, BlockPos rel) {
        return R.call(R.call(api(), "getNetworkManager", h.getLevel()), "getNetwork", h.absolutePos(rel));
    }

    /** How many of {@code item} the store {@code id} holds; -1 when there is no such store. */
    private static int in(GameTestHelper h, UUID id, Item item) {
        Object disk = id == null ? null : R.call(disks(h), "get", id);
        if (disk == null) {
            return -1;
        }
        int n = 0;
        for (Object s : (java.util.Collection<?>) R.call(disk, "getStacks")) {
            n += ((ItemStack) s).is(item) ? ((ItemStack) s).getCount() : 0;
        }
        return n;
    }

    /** What the network at {@code controller} lists of {@code item}; -1 without a network. */
    private static int lists(GameTestHelper h, BlockPos controller, Item item) {
        Object net = network(h, controller);
        if (net == null) {
            return -1;
        }
        int n = 0;
        for (Object s : RiftPipeGameTests.rsList(net, "getItemStorageCache")) {
            n += ((ItemStack) s).is(item) ? ((ItemStack) s).getCount() : 0;
        }
        return n;
    }

    private static void put(GameTestHelper h, UUID id, Item item, int count) {
        R.call(R.call(disks(h), "get", id), "insert", new ItemStack(item), count, perform());
    }

    private static void take(GameTestHelper h, UUID id, Item item, int count) {
        R.call(R.call(disks(h), "get", id), "extract", new ItemStack(item), count, 1, perform());
    }

    /** A 1k disk with {@code count} of {@code item} on it. */
    private static ItemStack disk(GameTestHelper h, Item item, int count) {
        UUID id = UUID.randomUUID();
        R.call(disks(h), "set", id, R.call(api(), "createDefaultItemDisk", h.getLevel(), 1000, null));
        put(h, id, item, count);
        ItemStack s = new ItemStack(RiftPipeGameTests.item("refinedstorage:1k_storage_disk"));
        s.getOrCreateTag().putUUID("Id", id);
        return s;
    }

    private static UUID id(ItemStack disk) {
        return disk.getTag() != null && disk.getTag().hasUUID("Id") ? disk.getTag().getUUID("Id") : null;
    }

    private static IItemHandlerModifiable slots(GameTestHelper h, BlockPos drive) {
        Object n = node(h, drive);
        check(n != null, "a disk drive at " + drive.toShortString());
        return (IItemHandlerModifiable) R.call(n, "getDisks");
    }

    private static ItemStack inChest(GameTestHelper h, BlockPos chest) {
        check(h.getBlockEntity(chest) instanceof Container, "a chest at " + chest.toShortString());
        return ((Container) h.getBlockEntity(chest)).getItem(4);
    }

    private static UUID store(GameTestHelper h, BlockPos storage) {
        Object n = node(h, storage);
        return n == null ? null : (UUID) R.call(n, "getStorageId");
    }

    private static void build(GameTestHelper h) {
        ServerPlayer p = MockPlayers.serverPlayer(h, GameType.CREATIVE);
        BlockPos c = h.absolutePos(CONTROLLER), cable = h.absolutePos(CABLE);
        h.getLevel().setBlockAndUpdate(c, RiftPipeGameTests.block("refinedstorage:creative_controller").defaultBlockState());
        RiftPipeGameTests.placeAs(h, p, "refinedstorage:cable", cable, c);
        RiftPipeGameTests.placeAs(h, p, "refinedstorage:1k_storage_block", h.absolutePos(STORAGE), cable);
        RiftPipeGameTests.placeAs(h, p, "refinedstorage:disk_drive", h.absolutePos(DRIVE), cable);
        R.call(node(h, STORAGE), "setPriority", 7);
        put(h, store(h, STORAGE), Items.DIAMOND, 40);
        slots(h, DRIVE).setStackInSlot(0, disk(h, Items.EMERALD, 25));
        h.setBlock(CHEST, Blocks.CHEST);
        ((Container) h.getBlockEntity(CHEST)).setItem(4, disk(h, Items.GOLD_INGOT, 7));
    }

    /** The base as it was before the jump, at the old place; the stores may have new ids. */
    private static void asBefore(GameTestHelper h, String when) {
        Object s = node(h, STORAGE);
        check(s != null, when + ": a storage block's node at home");
        check((Integer) R.call(s, "getPriority") == 7, when + ": the storage block has its priority, " + R.call(s, "getPriority"));
        check(in(h, store(h, STORAGE), Items.DIAMOND) == 40, when + ": 40 diamonds in the storage block, got " + in(h, store(h, STORAGE), Items.DIAMOND));
        UUID a = id(slots(h, DRIVE).getStackInSlot(0)), b = id(inChest(h, CHEST));
        check(in(h, a, Items.EMERALD) == 25, when + ": 25 emeralds on the disk in the drive, got " + in(h, a, Items.EMERALD));
        check(in(h, b, Items.GOLD_INGOT) == 7, when + ": 7 gold on the disk in the chest, got " + in(h, b, Items.GOLD_INGOT));
        check(lists(h, CONTROLLER, Items.DIAMOND) == 40 && lists(h, CONTROLLER, Items.EMERALD) == 25, when + ": the network lists them, "
                + lists(h, CONTROLLER, Items.DIAMOND) + " and " + lists(h, CONTROLLER, Items.EMERALD));
        nothingAt(h, EAST, when);
    }

    private static void nothingAt(GameTestHelper h, Vec3i by, String when) {
        check(network(h, CONTROLLER.offset(by)) == null, when + ": no network where the base is not");
        for (BlockPos p : new BlockPos[] {CONTROLLER, CABLE, STORAGE, DRIVE}) {
            check(node(h, p.offset(by)) == null, when + ": no node left at " + p.offset(by).toShortString());
        }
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
        check(m.phase() == BlockMover.Phase.DONE && m.handlerErrors().isEmpty(), "the move finished: " + m.handlerErrors());
    }

    private static void ready(GameTestHelper h) {
        Object net = network(h, CONTROLLER);
        check(net != null && (Boolean) R.call(net, "canRun") && lists(h, CONTROLLER, Items.DIAMOND) == 40 && lists(h, CONTROLLER, Items.EMERALD) == 25, "the network runs");
    }

    @GameTest(template = EMPTY, batch = BATCH + "_1", timeoutTicks = 1200)
    public static void relocation_rollback_brings_refined_storage_contents_back(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_rollback_brings_refined_storage_contents_back", "refinedstorage")) {
            return;
        }
        RelocationTestTeams.roof(h);
        build(h);
        BlockMover[] m = new BlockMover[1];
        Restorer[] r = new Restorer[1];
        ItemStack[] taken = new ItemStack[1];
        UUID[] block = new UUID[1];
        RollbackPreview[] p = new RollbackPreview[1];
        h.startSequence().thenWaitUntil(() -> ready(h)).thenExecute(() -> m[0] = jump(h)).thenWaitUntil(() -> jumped(m[0])).thenExecute(() -> {
            taken[0] = slots(h, DRIVE.offset(EAST)).getStackInSlot(0).copy(); // a player has it now, and uses it
            slots(h, DRIVE.offset(EAST)).setStackInSlot(0, ItemStack.EMPTY);
            take(h, id(taken[0]), Items.EMERALD, 5);
            take(h, id(inChest(h, CHEST.offset(EAST))), Items.GOLD_INGOT, 7);
            block[0] = store(h, STORAGE.offset(EAST));
            take(h, block[0], Items.DIAMOND, 30);
            h.getLevel().removeBlock(h.absolutePos(STORAGE.offset(EAST)), false); // broken: its store goes on in the item
            check(node(h, STORAGE.offset(EAST)) == null, "the storage block is gone");
            RollbackPreview.start(h.getLevel().getServer(), m[0].id, false, x -> p[0] = x);
        }).thenWaitUntil(() -> check(p[0] != null, "no preview yet")).thenExecute(() -> {
            check(p[0].possible() && p[0].notCovered.isEmpty(), "Refined Storage is covered: " + p[0].lines());
            check(p[0].itemsBack.getOrDefault("minecraft:diamond", 0L) == 40 && p[0].itemsBack.getOrDefault("minecraft:emerald", 0L) == 25
                    && p[0].itemsBack.getOrDefault("minecraft:gold_ingot", 0L) == 7, "what is in the stores is counted: " + p[0].itemsBack);
            check(in(h, block[0], Items.DIAMOND) == 10, "a preview changes nothing");
            r[0] = run(h, m[0].id, false);
        }).thenWaitUntil(() -> ran(r[0])).thenWaitUntil(() -> asBefore(h, "rolled back")).thenExecute(() -> {
            check(in(h, id(taken[0]), Items.EMERALD) == 20, "the disk that was taken keeps what is on it, got " + in(h, id(taken[0]), Items.EMERALD));
            check(!id(taken[0]).equals(id(slots(h, DRIVE).getStackInSlot(0))), "and shares nothing with the one that came back");
            check(in(h, block[0], Items.DIAMOND) == 10 && !block[0].equals(store(h, STORAGE)), "nor does the broken storage block's item");
            r[0] = run(h, m[0].id, true);
        }).thenWaitUntil(() -> ran(r[0])).thenWaitUntil(() -> {
            check(lists(h, CONTROLLER.offset(EAST), Items.DIAMOND) == 0, "undone: the network at the landing lists nothing, got " + lists(h, CONTROLLER.offset(EAST), Items.DIAMOND));
        }).thenExecute(() -> {
            check(node(h, STORAGE.offset(EAST)) == null && slots(h, DRIVE.offset(EAST)).getStackInSlot(0).isEmpty(), "undone: the storage block is broken and the drive empty");
            check(in(h, id(inChest(h, CHEST.offset(EAST))), Items.GOLD_INGOT) == 0, "undone: the disk in the chest is empty");
            check(in(h, id(taken[0]), Items.EMERALD) == 20, "the taken disk is left alone");
            nothingAt(h, Vec3i.ZERO, "undone");
            r[0] = run(h, m[0].id, false);
        }).thenWaitUntil(() -> ran(r[0])).thenWaitUntil(() -> asBefore(h, "rolled back again"))
                .thenExecute(() -> Backups.forget(h.getLevel().getServer(), m[0].id)).thenSucceed();
    }

    /** A disk taken from the base after a rollback is not shared by the one an undo puts back; one the rollback took away is the same again. */
    @GameTest(template = EMPTY, batch = BATCH + "_2", timeoutTicks = 1200)
    public static void relocation_undo_shares_no_disk(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_undo_shares_no_disk", "refinedstorage")) {
            return;
        }
        RelocationTestTeams.roof(h);
        build(h);
        BlockMover[] m = new BlockMover[1];
        Restorer[] r = new Restorer[1];
        ItemStack[] taken = new ItemStack[1];
        UUID[] added = new UUID[1];
        h.startSequence().thenWaitUntil(() -> ready(h)).thenExecute(() -> m[0] = jump(h)).thenWaitUntil(() -> jumped(m[0])).thenExecute(() -> {
            ItemStack more = disk(h, Items.LAPIS_LAZULI, 9);
            added[0] = id(more);
            slots(h, DRIVE.offset(EAST)).setStackInSlot(1, more);
            r[0] = run(h, m[0].id, false);
        }).thenWaitUntil(() -> ran(r[0])).thenWaitUntil(() -> asBefore(h, "rolled back")).thenExecute(() -> {
            check(slots(h, DRIVE).getStackInSlot(1).isEmpty(), "the disk put in since is gone");
            taken[0] = slots(h, DRIVE).getStackInSlot(0).copy();
            slots(h, DRIVE).setStackInSlot(0, ItemStack.EMPTY);
            take(h, id(taken[0]), Items.EMERALD, 24);
            r[0] = run(h, m[0].id, true);
        }).thenWaitUntil(() -> ran(r[0])).thenExecute(() -> {
            var d = slots(h, DRIVE.offset(EAST));
            check(in(h, id(d.getStackInSlot(0)), Items.EMERALD) == 25, "undone: the disk has its 25 emeralds, got " + in(h, id(d.getStackInSlot(0)), Items.EMERALD));
            check(in(h, id(taken[0]), Items.EMERALD) == 1 && !id(taken[0]).equals(id(d.getStackInSlot(0))), "the one taken from home keeps its own");
            check(added[0].equals(id(d.getStackInSlot(1))) && in(h, added[0], Items.LAPIS_LAZULI) == 9, "the disk the rollback took away is back, the same one");
            Backups.forget(h.getLevel().getServer(), m[0].id);
        }).thenSucceed();
    }

    /** Stopped partway and run again, it ends the same: one store for each disk, none shared with a taken one. */
    @GameTest(template = EMPTY, batch = BATCH + "_3", timeoutTicks = 1200)
    public static void relocation_rollback_of_refined_storage_goes_on_after_a_stop(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_rollback_of_refined_storage_goes_on_after_a_stop", "refinedstorage")) {
            return;
        }
        RelocationTestTeams.roof(h);
        build(h);
        BlockMover[] m = new BlockMover[1];
        Restorer[] r = new Restorer[1];
        ItemStack[] taken = new ItemStack[1];
        UUID[] first = new UUID[1];
        h.startSequence().thenWaitUntil(() -> ready(h)).thenExecute(() -> m[0] = jump(h)).thenWaitUntil(() -> jumped(m[0])).thenExecute(() -> {
            taken[0] = slots(h, DRIVE.offset(EAST)).getStackInSlot(0).copy();
            slots(h, DRIVE.offset(EAST)).setStackInSlot(0, ItemStack.EMPTY);
            Restorer.failAtForTest = Restorer.Phase.WAKE;
            r[0] = run(h, m[0].id, false);
        }).thenWaitUntil(() -> check(r[0].finished(), "still running")).thenExecute(() -> {
            check(r[0].phase() == Restorer.Phase.FAILED, "it stopped partway");
            first[0] = id(slots(h, DRIVE).getStackInSlot(0));
            r[0] = run(h, m[0].id, false);
        }).thenWaitUntil(() -> ran(r[0])).thenWaitUntil(() -> asBefore(h, "run again")).thenExecute(() -> {
            UUID now = id(slots(h, DRIVE).getStackInSlot(0));
            check(now.equals(first[0]) && !now.equals(id(taken[0])), "the same new store both times");
            Backups.forget(h.getLevel().getServer(), m[0].id);
        }).thenSucceed();
    }

    /** A placed portable grid holds its disk itself: it reads the disk again; a wireless grid finds a controller that was broken. */
    @GameTest(template = EMPTY, batch = BATCH + "_5", timeoutTicks = 1200)
    public static void relocation_rollback_reaches_portable_and_wireless_grids(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_rollback_reaches_portable_and_wireless_grids", "refinedstorage")) {
            return;
        }
        RelocationTestTeams.roof(h);
        build(h);
        BlockPos at = new BlockPos(4, 1, 3);
        h.setBlock(at.below(), Blocks.STONE);
        h.getLevel().setBlockAndUpdate(h.absolutePos(at), RiftPipeGameTests.block("refinedstorage:portable_grid").defaultBlockState());
        ItemStack inGrid = disk(h, Items.COAL, 12);
        ((IItemHandlerModifiable) R.get(h.getBlockEntity(at), "disk")).setStackInSlot(0, inGrid);
        BlockMover[] m = new BlockMover[1];
        Restorer[] r = new Restorer[1];
        ItemStack[] grid = new ItemStack[1];
        h.startSequence().thenWaitUntil(() -> ready(h)).thenExecute(() -> {
            grid[0] = RelocationRsGameTests.link(MockPlayers.serverPlayer(h, GameType.CREATIVE), "refinedstorage:wireless_grid", h.absolutePos(CONTROLLER));
            m[0] = jump(h);
        }).thenWaitUntil(() -> jumped(m[0])).thenExecute(() -> {
            check(h.absolutePos(CONTROLLER.offset(EAST)).equals(RelocationRsGameTests.finds(h, grid[0])), "the wireless grid finds the base at the landing");
            take(h, id(inGrid), Items.COAL, 12);
            h.getLevel().removeBlock(h.absolutePos(CONTROLLER.offset(EAST)), false);
            r[0] = run(h, m[0].id, false);
        }).thenWaitUntil(() -> ran(r[0])).thenWaitUntil(() -> asBefore(h, "rolled back")).thenExecute(() -> {
            int n = 0;
            for (Object s : (java.util.Collection<?>) R.call(R.get(h.getBlockEntity(at), "storage"), "getStacks")) {
                n += ((ItemStack) s).is(Items.COAL) ? ((ItemStack) s).getCount() : 0;
            }
            check(n == 12, "the portable grid has its 12 coal, got " + n);
            check(h.absolutePos(CONTROLLER).equals(RelocationRsGameTests.finds(h, grid[0])), "the wireless grid finds it at home: " + RelocationRsGameTests.finds(h, grid[0]));
            Backups.forget(h.getLevel().getServer(), m[0].id);
        }).thenSucceed();
    }

    /** A backup from before the stores were kept: the preview says so, and nothing of them is touched. */
    @GameTest(template = EMPTY, batch = BATCH + "_4", timeoutTicks = 1500)
    public static void relocation_preview_names_an_old_backup_without_stores(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_preview_names_an_old_backup_without_stores", "refinedstorage")) {
            return;
        }
        RelocationTestTeams.roof(h);
        build(h);
        BlockMover[] m = new BlockMover[1];
        RollbackPreview[] p = new RollbackPreview[1];
        h.startSequence().thenWaitUntil(() -> ready(h)).thenExecute(() -> m[0] = jump(h)).thenWaitUntil(() -> jumped(m[0])).thenExecute(() -> {
            try {
                java.nio.file.Files.deleteIfExists(Backups.dir(h.getLevel().getServer(), m[0].id).resolve("outside.nbt.gz"));
            } catch (IOException e) {
                throw new GameTestAssertException(e.toString());
            }
            RollbackPreview.start(h.getLevel().getServer(), m[0].id, false, x -> p[0] = x);
        }).thenWaitUntil(() -> check(p[0] != null, "no preview yet")).thenExecute(() -> {
            check(p[0].notCovered.containsKey("refinedstorage:disk_drive") && p[0].notCovered.containsKey("refinedstorage:1k_storage_block"), "not covered: " + p[0].notCovered);
            Backups.forget(h.getLevel().getServer(), m[0].id);
        }).thenSucceed();
    }
}
