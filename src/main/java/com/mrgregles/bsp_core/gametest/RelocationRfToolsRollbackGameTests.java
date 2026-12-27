package com.mrgregles.bsp_core.gametest;

import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraft.core.GlobalPos;
import java.util.Set;
import java.util.List;
import java.util.HashSet;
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
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.items.IItemHandler;

import java.io.IOException;
import java.util.UUID;

/**
 * GameTests for RFTools in a full rollback (FR-6f), against the pack's own RFTools Storage and Power ({@code -PwithPipes}; without them
 * they pass as skipped). A storage module's items are in the world's data under the module's id; Dimensional Cells share one energy per
 * network, which also lists its cells by position.
 */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class RelocationRfToolsRollbackGameTests {
    private static final String EMPTY = "empty";
    private static final String BATCH = "relocation_rftools_rollback";
    private static final Vec3i EAST = new Vec3i(12, 0, 0);
    private static final BlockPos MIN = new BlockPos(1, 1, 1), MAX = new BlockPos(5, 4, 3);
    private static final BlockPos STORAGE = new BlockPos(2, 2, 2), CHEST = new BlockPos(4, 2, 2), POWER = new BlockPos(2, 2, 2), A = new BlockPos(3, 2, 2), B = new BlockPos(3, 3, 2),
            C = new BlockPos(5, 2, 2), FAR = new BlockPos(8, 2, 7), LATER = new BlockPos(8, 2, 4);
    private static final int SLOTS = 100;

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new GameTestAssertException(what);
        }
    }

    private static ItemStack inChest(GameTestHelper h, BlockPos chest, int slot) {
        check(h.getBlockEntity(chest) instanceof Container, "a chest at " + chest.toShortString());
        return ((Container) h.getBlockEntity(chest)).getItem(slot);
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

    private static Object holder(GameTestHelper h) {
        return R.callStatic(R.cls("mcjty.rftoolsstorage.storage.StorageHolder"), "get", h.getLevel());
    }

    /** A storage module with an id. */
    private static ItemStack module() {
        ItemStack s = new ItemStack(RiftPipeGameTests.item("rftoolsstorage:storage_module0"));
        s.getOrCreateTag().putUUID("uuid", UUID.randomUUID());
        return s;
    }

    @SuppressWarnings("unchecked")
    private static List<ItemStack> stacks(GameTestHelper h, ItemStack module) {
        return (List<ItemStack>) R.call(R.call(holder(h), "getOrCreateStorageEntry", module.getTag().getUUID("uuid"), SLOTS, ""), "getStacks");
    }

    private static ItemStack module(GameTestHelper h, Item item, int count) {
        ItemStack s = module();
        stacks(h, s).set(3, new ItemStack(item, count));
        return s;
    }

    /** How many of {@code item} the mod keeps for {@code module}; -1 when it keeps nothing for it at all. */
    private static int in(GameTestHelper h, ItemStack module, Item item) {
        check(module.hasTag() && module.getTag().hasUUID("uuid"), "a module: " + module);
        if (R.call(holder(h), "getStorageEntry", module.getTag().getUUID("uuid")) == null) {
            return -1;
        }
        return stacks(h, module).stream().filter(s -> s.is(item)).mapToInt(ItemStack::getCount).sum();
    }

    private static IItemHandlerModifiable cards(GameTestHelper h, BlockPos storage) {
        check(h.getBlockEntity(storage) != null, "a storage at " + storage.toShortString());
        return (IItemHandlerModifiable) R.get(h.getBlockEntity(storage), "cardHandler");
    }

    /** How many of {@code item} the storage at {@code rel} itself shows. */
    private static int shown(GameTestHelper h, BlockPos rel, Item item) {
        check(h.getBlockEntity(rel) != null, "a storage at " + rel.toShortString());
        IItemHandler s = h.getBlockEntity(rel).getCapability(net.minecraftforge.common.capabilities.ForgeCapabilities.ITEM_HANDLER, net.minecraft.core.Direction.UP).orElseThrow(() -> new GameTestAssertException("no items at " + rel.toShortString()));
        int n = 0;
        for (int i = 0; i < s.getSlots(); i++) {
            n += s.getStackInSlot(i).is(item) ? s.getStackInSlot(i).getCount() : 0;
        }
        return n;
    }

    private static void modulesAsBefore(GameTestHelper h, String when) {
        check(shown(h, STORAGE, Items.DIAMOND) == 40 && shown(h, STORAGE, Items.DIRT) == 0, when + ": 40 diamonds in the storage, got " + shown(h, STORAGE, Items.DIAMOND) + " and dirt " + shown(h, STORAGE, Items.DIRT));
        check(in(h, inChest(h, CHEST, 4), Items.GOLD_INGOT) == 25, when + ": 25 gold in the module in the chest, got " + in(h, inChest(h, CHEST, 4), Items.GOLD_INGOT));
        check(in(h, inChest(h, CHEST, 5), Items.COAL) <= 0, when + ": nothing in the unused module, got " + in(h, inChest(h, CHEST, 5), Items.COAL));
        check(in(h, inChest(h, CHEST, 6), Items.COAL) <= 0, when + ": nor in the other one, got " + in(h, inChest(h, CHEST, 6), Items.COAL));
    }

    @GameTest(template = EMPTY, batch = BATCH + "_1", timeoutTicks = 1200)
    public static void relocation_rollback_brings_rftools_modules_back(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_rollback_brings_rftools_modules_back", "rftoolsstorage")) {
            return;
        }
        RelocationTestTeams.roof(h);
        h.setBlock(STORAGE, RiftPipeGameTests.block("rftoolsstorage:modular_storage"));
        cards(h, STORAGE).setStackInSlot(0, module(h, Items.DIAMOND, 40));
        h.setBlock(CHEST, Blocks.CHEST);
        Container chest = (Container) h.getBlockEntity(CHEST);
        chest.setItem(4, module(h, Items.GOLD_INGOT, 25));
        chest.setItem(5, module()); // never opened: the mod keeps nothing for it yet
        chest.setItem(6, module());
        BlockMover[] m = new BlockMover[1];
        Restorer[] r = new Restorer[1];
        ItemStack[] mine = new ItemStack[2];
        RollbackPreview[] p = new RollbackPreview[1];
        h.startSequence().thenIdle(2).thenExecute(() -> {
            modulesAsBefore(h, "built");
            m[0] = jump(h);
        }).thenWaitUntil(() -> jumped(m[0])).thenExecute(() -> {
            Container there = (Container) h.getBlockEntity(CHEST.offset(EAST));
            List<ItemStack> s = stacks(h, cards(h, STORAGE.offset(EAST)).getStackInSlot(0));
            s.set(3, new ItemStack(Items.DIAMOND, 10));
            s.set(4, new ItemStack(Items.DIRT, 9));
            mine[0] = there.removeItemNoUpdate(4); // a player has them now, and uses them
            stacks(h, mine[0]).set(3, new ItemStack(Items.GOLD_INGOT, 3));
            mine[1] = there.removeItemNoUpdate(5);
            stacks(h, mine[1]).set(0, new ItemStack(Items.COAL, 11));
            stacks(h, there.getItem(6)).set(0, new ItemStack(Items.COAL, 6)); // first used at the landing, and left there
            RollbackPreview.start(h.getLevel().getServer(), m[0].id, false, x -> p[0] = x);
        }).thenWaitUntil(() -> check(p[0] != null, "no preview yet")).thenExecute(() -> {
            check(p[0].possible() && p[0].notCovered.isEmpty(), "modules are covered: " + p[0].lines());
            check(p[0].itemsBack.getOrDefault("minecraft:diamond", 0L) == 30 && p[0].itemsBack.getOrDefault("minecraft:gold_ingot", 0L) == 25, "what is in them is counted: " + p[0].itemsBack);
            r[0] = run(h, m[0].id, false);
        }).thenWaitUntil(() -> ran(r[0])).thenExecute(() -> {
            modulesAsBefore(h, "rolled back");
            check(in(h, mine[0], Items.GOLD_INGOT) == 3 && in(h, mine[1], Items.COAL) == 11, "the taken ones keep what is in them, " + in(h, mine[0], Items.GOLD_INGOT) + " and " + in(h, mine[1], Items.COAL));
            check(!mine[0].getTag().getUUID("uuid").equals(inChest(h, CHEST, 4).getTag().getUUID("uuid")) && !mine[1].getTag().getUUID("uuid").equals(inChest(h, CHEST, 5).getTag().getUUID("uuid")),
                    "the ones that came back share nothing with them");
            r[0] = run(h, m[0].id, true);
        }).thenWaitUntil(() -> ran(r[0])).thenExecute(() -> {
            check(shown(h, STORAGE.offset(EAST), Items.DIAMOND) == 10 && shown(h, STORAGE.offset(EAST), Items.DIRT) == 9, "undone: 10 diamonds and the dirt, got " + shown(h, STORAGE.offset(EAST), Items.DIAMOND));
            check(inChest(h, CHEST.offset(EAST), 4).isEmpty() && inChest(h, CHEST.offset(EAST), 5).isEmpty(), "undone: the taken ones are not in the chest");
            check(in(h, inChest(h, CHEST.offset(EAST), 6), Items.COAL) == 6, "undone: 6 coal in the one used there, got " + in(h, inChest(h, CHEST.offset(EAST), 6), Items.COAL));
            check(in(h, mine[0], Items.GOLD_INGOT) == 3 && in(h, mine[1], Items.COAL) == 11, "the taken ones are left alone");
            r[0] = run(h, m[0].id, false);
        }).thenWaitUntil(() -> ran(r[0])).thenExecute(() -> {
            modulesAsBefore(h, "rolled back again");
            Backups.forget(h.getLevel().getServer(), m[0].id);
        }).thenSucceed();
    }

    private static Object network(GameTestHelper h, int id) {
        return R.call(R.callStatic(R.cls("mcjty.rftoolspower.modules.dimensionalcell.DimensionalCellNetwork"), "get", h.getLevel()), "getOrCreateNetwork", id);
    }

    private static int energy(GameTestHelper h, int id) {
        return (Integer) R.call(network(h, id), "getEnergy");
    }

    /** A cell at {@code rel} in {@code card}'s network (a new one when the card has none yet); returns the network's id. */
    private static int cell(GameTestHelper h, BlockPos rel, String block, ItemStack card) {
        h.setBlock(rel, RiftPipeGameTests.block("rftoolspower:" + block));
        ((IItemHandlerModifiable) R.get(h.getBlockEntity(rel), "items")).setStackInSlot(0, card);
        int id = (Integer) R.call(h.getBlockEntity(rel), "getNetworkId");
        check(id > 0, "the cell has a network: " + id);
        return id;
    }

    private static void cells(GameTestHelper h, int id, int simple, String when, BlockPos... at) {
        Set<GlobalPos> want = new HashSet<>();
        for (BlockPos p : at) {
            want.add(GlobalPos.of(h.getLevel().dimension(), h.absolutePos(p)));
        }
        Object n = network(h, id);
        check(want.equals(R.call(n, "getBlocks")), when + ": network " + id + " lists its cells, " + R.call(n, "getBlocks") + " for " + want);
        check((Integer) R.call(n, "getSimpleBlockCount") == simple, when + ": " + simple + " simple ones, got " + R.call(n, "getSimpleBlockCount"));
    }

    private static long power(GameTestHelper h, BlockPos rel) {
        check(h.getBlockEntity(rel) != null, "a Power Cell at " + rel.toShortString());
        return (Long) R.call(h.getBlockEntity(rel), "getLocalEnergy");
    }

    @GameTest(template = EMPTY, batch = BATCH + "_2", timeoutTicks = 1200)
    public static void relocation_rollback_brings_rftools_energy_back(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_rollback_brings_rftools_energy_back", "rftoolspower")) {
            return;
        }
        RelocationTestTeams.roof(h);
        h.setBlock(POWER, RiftPipeGameTests.block("rftoolspower:cell1"));
        R.call(h.getBlockEntity(POWER), "setLocalEnergy", 5000L);
        ItemStack card = new ItemStack(RiftPipeGameTests.item("rftoolspower:powercell_card")), other = card.copy();
        int own = cell(h, A, "dimensionalcell", card), mixed = cell(h, C, "dimensionalcell", other);
        check(cell(h, B, "dimensionalcell_simple", card.copy()) == own && cell(h, FAR, "dimensionalcell", other.copy()) == mixed && own != mixed, "two networks");
        R.call(network(h, own), "setEnergy", 9000);
        R.call(network(h, mixed), "setEnergy", 7000);
        BlockPos a = A.offset(EAST), b = B.offset(EAST), c = C.offset(EAST);
        BlockMover[] m = new BlockMover[1];
        Restorer[] r = new Restorer[1];
        RollbackPreview[] p = new RollbackPreview[1];
        int[] left = new int[1];
        h.startSequence().thenIdle(2).thenExecute(() -> {
            cells(h, own, 1, "built", A, B);
            cells(h, mixed, 0, "built", C, FAR);
            m[0] = jump(h);
        }).thenWaitUntil(() -> jumped(m[0])).thenExecute(() -> {
            cells(h, own, 1, "at the landing", a, b);
            cells(h, mixed, 0, "at the landing", c, FAR);
            check(energy(h, own) == 9000 && energy(h, mixed) == 7000, "a jump leaves the energy alone");
            R.call(h.getBlockEntity(POWER.offset(EAST)), "setLocalEnergy", 100L);
            R.call(network(h, own), "setEnergy", 2000);
            R.call(network(h, mixed), "setEnergy", 3000);
            h.getLevel().removeBlock(h.absolutePos(b), false); // it takes its part of the energy along
            check(cell(h, b.above(), "dimensionalcell", card.copy()) == own, "one more was put there");
            check(cell(h, LATER, "dimensionalcell", card.copy()) == own, "and one elsewhere, that stays"); // an undo needs the energy all the same
            left[0] = energy(h, own);
            check(left[0] > 0 && left[0] < 2000, "some is left: " + left[0]);
            RollbackPreview.start(h.getLevel().getServer(), m[0].id, false, x -> p[0] = x);
        }).thenWaitUntil(() -> check(p[0] != null, "no preview yet")).thenExecute(() -> {
            check(p[0].possible() && p[0].notCovered.isEmpty(), "cells are covered: " + p[0].lines());
            String said = String.join(" ", p[0].lines());
            check(said.contains("Dimensional Cell network " + mixed + " ") && !said.contains("network " + own + " "), "the preview names the network with cells elsewhere, and only that one: " + said);
            r[0] = run(h, m[0].id, false);
        }).thenWaitUntil(() -> ran(r[0])).thenExecute(() -> {
            cells(h, own, 1, "rolled back", A, B, LATER);
            cells(h, mixed, 0, "rolled back", C, FAR);
            check(energy(h, own) == 9000, "rolled back: 9000 in the base's own network, got " + energy(h, own));
            check(energy(h, mixed) == 3000, "rolled back: the shared network as it stands, 3000, got " + energy(h, mixed));
            check(power(h, POWER) == 5000, "rolled back: 5000 in the Power Cell, got " + power(h, POWER));
            r[0] = run(h, m[0].id, true);
        }).thenWaitUntil(() -> ran(r[0])).thenExecute(() -> {
            cells(h, own, 0, "undone", a, b.above(), LATER);
            cells(h, mixed, 0, "undone", c, FAR);
            check(energy(h, own) == left[0] && energy(h, mixed) == 3000, "undone: " + left[0] + " and 3000, got " + energy(h, own) + " and " + energy(h, mixed));
            check(power(h, POWER.offset(EAST)) == 100, "undone: 100 in the Power Cell, got " + power(h, POWER.offset(EAST)));
            Backups.forget(h.getLevel().getServer(), m[0].id);
        }).thenSucceed();
    }

    /** A base without any cell: those put down since at the landing and at the old place go with a rollback, and so do their places in the lists. */
    @GameTest(template = EMPTY, batch = BATCH + "_3", timeoutTicks = 1200)
    public static void relocation_rollback_leaves_no_rftools_cell_listed_that_is_gone(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_rollback_leaves_no_rftools_cell_listed_that_is_gone", "rftoolspower")) {
            return;
        }
        RelocationTestTeams.roof(h);
        h.setBlock(CHEST, Blocks.CHEST);
        BlockPos there = A.offset(EAST);
        BlockMover[] m = new BlockMover[1];
        Restorer[] r = new Restorer[1];
        int[] id = new int[2];
        h.startSequence().thenIdle(2).thenExecute(() -> m[0] = jump(h)).thenWaitUntil(() -> jumped(m[0])).thenExecute(() -> {
            id[0] = cell(h, there, "dimensionalcell", new ItemStack(RiftPipeGameTests.item("rftoolspower:powercell_card")));
            ItemStack card = new ItemStack(RiftPipeGameTests.item("rftoolspower:powercell_card"));
            id[1] = cell(h, A, "dimensionalcell", card);
            check(cell(h, LATER, "dimensionalcell", card.copy()) == id[1] && id[0] != id[1], "two networks");
            cells(h, id[0], 0, "put down", there);
            cells(h, id[1], 0, "put down", A, LATER);
            try {
                r[0] = Restorer.rollback(h.getLevel().getServer(), m[0].id, 8, "gametest", true, null);
            } catch (IOException e) {
                throw new GameTestAssertException("backup unreadable: " + e);
            }
        }).thenWaitUntil(() -> ran(r[0])).thenExecute(() -> {
            check(h.getBlockState(there).isAir() && h.getBlockState(A).isAir(), "both are gone");
            cells(h, id[0], 0, "rolled back");
            cells(h, id[1], 0, "rolled back", LATER);
            r[0] = run(h, m[0].id, true);
        }).thenWaitUntil(() -> ran(r[0])).thenExecute(() -> {
            cells(h, id[0], 0, "undone", there);
            cells(h, id[1], 0, "undone", A, LATER);
            Backups.forget(h.getLevel().getServer(), m[0].id);
        }).thenSucceed();
    }
}
