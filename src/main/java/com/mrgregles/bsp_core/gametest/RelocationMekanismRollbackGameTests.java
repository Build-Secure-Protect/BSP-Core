package com.mrgregles.bsp_core.gametest;

import com.mrgregles.bsp_core.BSPCore;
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
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.util.Optional;
import java.util.UUID;

/**
 * GameTests for Mekanism in a full rollback (FR-6d). A multiblock's contents are in the mod's own list by an id all its blocks have, a new
 * one each time it forms; a packed personal chest's are in a list per owner; a QIO drive's are on the drive.
 */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class RelocationMekanismRollbackGameTests {
    private static final String EMPTY = "empty";
    private static final String BATCH = "relocation_mekanism_rollback";
    private static final Vec3i EAST = new Vec3i(12, 0, 0);
    private static final BlockPos TANK = new BlockPos(2, 2, 2), VALVE = TANK.offset(1, 1, 0), CHEST = new BlockPos(6, 2, 1), PERSONAL = new BlockPos(6, 2, 3),
            DRIVES = new BlockPos(6, 2, 5), PORTER = new BlockPos(6, 4, 2);
    private static final BlockPos MIN = new BlockPos(1, 1, 1), MAX = new BlockPos(6, 4, 6);
    private static final UUID OWNER = UUID.fromString("5d8d2f0e-3a55-4c1b-9a61-0a4b7a1f6d01");

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new GameTestAssertException(what);
        }
    }

    private static BlockEntity at(GameTestHelper h, BlockPos rel) {
        BlockEntity be = h.getBlockEntity(rel);
        check(be != null, "a block entity at " + rel.toShortString());
        return be;
    }

    private static void tank(GameTestHelper h, BlockPos o) {
        for (BlockPos p : BlockPos.betweenClosed(o, o.offset(2, 2, 2))) {
            if (!p.equals(o.offset(1, 1, 1))) {
                h.setBlock(p.immutable(), RiftPipeGameTests.block(p.equals(o.offset(1, 1, 0)) ? "mekanism:dynamic_valve" : "mekanism:dynamic_tank"));
            }
        }
    }

    private static boolean formed(GameTestHelper h, BlockPos valve) {
        return h.getBlockEntity(valve) != null && (Boolean) R.call(R.call(at(h, valve), "getMultiblock"), "isFormed");
    }

    private static IFluidHandler fluid(GameTestHelper h, BlockPos valve) {
        return at(h, valve).getCapability(ForgeCapabilities.FLUID_HANDLER, Direction.NORTH).orElseThrow(() -> new GameTestAssertException("no tank at " + valve.toShortString()));
    }

    private static int water(GameTestHelper h, BlockPos valve) {
        return formed(h, valve) ? fluid(h, valve).getFluidInTank(0).getAmount() : -1;
    }

    private static void fill(GameTestHelper h, BlockPos valve, int mb) {
        check(fluid(h, valve).fill(new FluidStack(Fluids.WATER, mb), IFluidHandler.FluidAction.EXECUTE) == mb, "the water goes in");
    }

    private static void drain(GameTestHelper h, BlockPos valve, int mb) {
        check(fluid(h, valve).drain(mb, IFluidHandler.FluidAction.EXECUTE).getAmount() == mb, "the water comes out");
    }

    /** A packed personal chest of {@link #OWNER} with {@code holds} in its first slot. */
    private static ItemStack packed(ItemStack holds) {
        ItemStack s = new ItemStack(RiftPipeGameTests.item("mekanism:personal_chest"));
        R.callStatic(R.cls("mekanism.common.util.ItemDataUtils"), "setUUID", s, "owner", OWNER);
        R.call(stored(s), "setStackInSlot", 0, holds);
        return s;
    }

    private static Object stored(ItemStack chest) {
        return ((Optional<?>) R.callStatic(R.cls("mekanism.common.lib.inventory.personalstorage.PersonalStorageManager"), "getInventoryFor", chest)).orElseThrow();
    }

    private static UUID id(ItemStack chest) {
        return (UUID) R.callStatic(R.cls("mekanism.common.util.ItemDataUtils"), "getUniqueID", chest, "personalStorageId");
    }

    private static int slot(Object inventory, Item item) {
        ItemStack s = (ItemStack) R.call(inventory, "getStackInSlot", 0);
        return s.is(item) ? s.getCount() : 0;
    }

    private static void slot(Object inventory, ItemStack stack) {
        R.call(inventory, "setStackInSlot", 0, stack);
    }

    private static ItemStack inChest(GameTestHelper h, BlockPos chest) {
        return ((Container) at(h, chest)).getItem(4);
    }

    private static Object frequency(GameTestHelper h, BlockPos rel, String type) {
        return R.call(at(h, rel), "getFrequency", R.getStatic(R.cls("mekanism.common.lib.frequency.FrequencyType"), type));
    }

    private static void frequency(GameTestHelper h, BlockPos rel, String type, String name) {
        try {
            Object identity = R.cls("mekanism.common.lib.frequency.Frequency$FrequencyIdentity").getConstructor(Object.class, boolean.class).newInstance(name, true);
            R.call(at(h, rel), "setFrequency", R.getStatic(R.cls("mekanism.common.lib.frequency.FrequencyType"), type), identity, OWNER);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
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
        return BlockMover.start(h.getLevel(), Box.of(h.getLevel().dimension(), h.absolutePos(MIN), h.absolutePos(MAX)), EAST, 16, "gametest", null);
    }

    private static void jumped(BlockMover m) {
        check(m != null && m.finished(), "still moving");
        check(m.phase() == BlockMover.Phase.DONE && m.handlerErrors().isEmpty(), "the move finished: " + m.refusal() + " " + m.handlerErrors());
    }

    private static void asBefore(GameTestHelper h, String when) {
        check(water(h, VALVE) == 10_000, when + ": the tank is formed with 10 buckets, got " + water(h, VALVE));
        check(slot(stored(inChest(h, CHEST)), Items.DIAMOND) == 30, when + ": 30 diamonds in the packed chest, got " + slot(stored(inChest(h, CHEST)), Items.DIAMOND));
        Object stays = stored(((Container) at(h, CHEST)).getItem(5));
        check(slot(stays, Items.GOLD_INGOT) == 12 && ((ItemStack) R.call(stays, "getStackInSlot", 3)).isEmpty(), when + ": 12 gold and nothing else in the one nobody took");
        check(slot(at(h, PERSONAL), Items.EMERALD) == 20, when + ": 20 emeralds in the placed one, got " + slot(at(h, PERSONAL), Items.EMERALD));
    }

    @GameTest(template = EMPTY, batch = BATCH + "_1", timeoutTicks = 1500)
    public static void relocation_rollback_brings_mekanism_contents_back(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_rollback_brings_mekanism_contents_back", "mekanism")) {
            return;
        }
        RelocationTestTeams.roof(h);
        tank(h, TANK);
        h.setBlock(CHEST, Blocks.CHEST);
        ((Container) at(h, CHEST)).setItem(4, packed(new ItemStack(Items.DIAMOND, 30)));
        ((Container) at(h, CHEST)).setItem(5, packed(new ItemStack(Items.GOLD_INGOT, 12)));
        h.setBlock(PERSONAL, RiftPipeGameTests.block("mekanism:personal_chest"));
        slot(at(h, PERSONAL), new ItemStack(Items.EMERALD, 20));
        BlockMover[] m = new BlockMover[1];
        Restorer[] r = new Restorer[1];
        ItemStack[] mine = new ItemStack[1];
        RollbackPreview[] p = new RollbackPreview[1];
        h.startSequence().thenWaitUntil(() -> check(formed(h, VALVE), "the tank forms")).thenIdle(5).thenExecute(() -> {
            fill(h, VALVE, 10_000); // in the jump's own tick: Mekanism has not put it in its list yet
            m[0] = jump(h);
        }).thenWaitUntil(() -> jumped(m[0])).thenWaitUntil(() -> check(water(h, VALVE.offset(EAST)) == 10_000, "it landed with its water")).thenIdle(5).thenExecute(() -> {
            drain(h, VALVE.offset(EAST), 7_000);
            mine[0] = inChest(h, CHEST.offset(EAST)).copy(); // a player has it now, and uses it
            ((Container) at(h, CHEST.offset(EAST))).setItem(4, ItemStack.EMPTY);
            slot(stored(mine[0]), new ItemStack(Items.DIAMOND, 4));
            Object stays = stored(((Container) at(h, CHEST.offset(EAST))).getItem(5)); // left there, with other things in it
            slot(stays, ItemStack.EMPTY);
            R.call(stays, "setStackInSlot", 3, new ItemStack(Items.IRON_INGOT, 9));
            slot(at(h, PERSONAL.offset(EAST)), new ItemStack(Items.EMERALD, 1));
            RollbackPreview.start(h.getLevel().getServer(), m[0].id, false, x -> p[0] = x);
        }).thenWaitUntil(() -> check(p[0] != null, "no preview yet")).thenExecute(() -> {
            check(p[0].possible() && p[0].notCovered.isEmpty(), "Mekanism is covered: " + p[0].lines());
            check(p[0].itemsBack.getOrDefault("minecraft:diamond", 0L) == 30 && p[0].itemsBack.getOrDefault("minecraft:emerald", 0L) == 19, "what is in them is counted: " + p[0].itemsBack);
            r[0] = run(h, m[0].id, false);
        }).thenWaitUntil(() -> ran(r[0])).thenWaitUntil(() -> asBefore(h, "rolled back")).thenIdle(20).thenExecute(() -> {
            asBefore(h, "a second later");
            check(slot(stored(mine[0]), Items.DIAMOND) == 4 && !id(mine[0]).equals(id(inChest(h, CHEST))), "the taken one keeps its own and shares nothing");
            r[0] = run(h, m[0].id, true);
        }).thenWaitUntil(() -> ran(r[0])).thenWaitUntil(() -> {
            check(water(h, VALVE.offset(EAST)) == 3_000, "undone: 3 buckets in the tank, got " + water(h, VALVE.offset(EAST)));
            check(slot(at(h, PERSONAL.offset(EAST)), Items.EMERALD) == 1 && inChest(h, CHEST.offset(EAST)).isEmpty(), "undone: the chests as they were left");
        }).thenExecute(() -> {
            check(slot(stored(mine[0]), Items.DIAMOND) == 4, "the taken one is left alone");
            Object stays = stored(((Container) at(h, CHEST.offset(EAST))).getItem(5));
            check(slot(stays, Items.GOLD_INGOT) == 0 && ((ItemStack) R.call(stays, "getStackInSlot", 3)).getCount() == 9, "undone: the one nobody took has the 9 iron again");
            r[0] = run(h, m[0].id, false);
        }).thenWaitUntil(() -> ran(r[0])).thenWaitUntil(() -> asBefore(h, "rolled back again")).thenExecute(() -> Backups.forget(h.getLevel().getServer(), m[0].id)).thenSucceed();
    }

    /** A tank taken apart at the landing, a packed chest placed there (Mekanism drops its stored contents then); the rollback stops partway and is run again. */
    @GameTest(template = EMPTY, batch = BATCH + "_2", timeoutTicks = 1500)
    public static void relocation_rollback_rebuilds_a_broken_mekanism_tank(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_rollback_rebuilds_a_broken_mekanism_tank", "mekanism")) {
            return;
        }
        RelocationTestTeams.roof(h);
        tank(h, TANK);
        h.setBlock(CHEST, Blocks.CHEST);
        ((Container) at(h, CHEST)).setItem(4, packed(new ItemStack(Items.DIAMOND, 30)));
        BlockMover[] m = new BlockMover[1];
        Restorer[] r = new Restorer[1];
        UUID[] first = new UUID[1];
        h.startSequence().thenWaitUntil(() -> check(formed(h, VALVE), "the tank forms")).thenIdle(5).thenExecute(() -> {
            fill(h, VALVE, 10_000);
            m[0] = jump(h);
        }).thenWaitUntil(() -> jumped(m[0])).thenWaitUntil(() -> check(water(h, VALVE.offset(EAST)) == 10_000, "it landed with its water")).thenIdle(5).thenExecute(() -> {
            for (BlockPos p : BlockPos.betweenClosed(TANK, TANK.offset(2, 2, 2))) {
                h.setBlock(p.immutable().offset(EAST), Blocks.AIR);
            }
            R.callStatic(R.cls("mekanism.common.lib.inventory.personalstorage.PersonalStorageManager"), "deleteInventory", inChest(h, CHEST.offset(EAST)));
            ((Container) at(h, CHEST.offset(EAST))).setItem(4, ItemStack.EMPTY);
            Restorer.failAtForTest = Restorer.Phase.WAKE;
            r[0] = run(h, m[0].id, false);
        }).thenWaitUntil(() -> check(r[0] != null && r[0].finished(), "still running")).thenExecute(() -> {
            check(r[0].phase() == Restorer.Phase.FAILED, "it stopped partway");
            first[0] = id(inChest(h, CHEST));
            r[0] = run(h, m[0].id, false);
        }).thenWaitUntil(() -> ran(r[0])).thenWaitUntil(() -> {
            check(water(h, VALVE) == 10_000, "the tank is formed again with 10 buckets, got " + water(h, VALVE));
            check(slot(stored(inChest(h, CHEST)), Items.DIAMOND) == 30, "30 diamonds in the packed chest, got " + slot(stored(inChest(h, CHEST)), Items.DIAMOND));
            check(first[0] != null && first[0].equals(id(inChest(h, CHEST))), "the same id both times");
        }).thenExecute(() -> Backups.forget(h.getLevel().getServer(), m[0].id)).thenSucceed();
    }

    /** A QIO drive has its items with it; what is on an Entangloporter's frequency belongs to every block on it, and is left as it is. */
    @GameTest(template = EMPTY, batch = BATCH + "_3", timeoutTicks = 1500)
    public static void relocation_rollback_of_qio_drives_and_entangloporters(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_rollback_of_qio_drives_and_entangloporters", "mekanism")) {
            return;
        }
        RelocationTestTeams.roof(h);
        h.setBlock(DRIVES, RiftPipeGameTests.block("mekanism:qio_drive_array"));
        slot(at(h, DRIVES), new ItemStack(RiftPipeGameTests.item("mekanism:qio_drive_base")));
        h.setBlock(PORTER, RiftPipeGameTests.block("mekanism:quantum_entangloporter"));
        String name = "bsp " + h.absolutePos(BlockPos.ZERO).toShortString();
        BlockMover[] m = new BlockMover[1];
        Restorer[] r = new Restorer[1];
        RollbackPreview[] p = new RollbackPreview[1];
        h.startSequence().thenIdle(2).thenExecute(() -> {
            frequency(h, DRIVES, "QIO", name);
            frequency(h, PORTER, "INVENTORY", name);
        }).thenWaitUntil(() -> check(frequency(h, DRIVES, "QIO") != null && (Long) R.call(frequency(h, DRIVES, "QIO"), "getTotalItemCountCapacity") > 0, "the drive is on")).thenExecute(() -> {
            check(((ItemStack) R.call(frequency(h, DRIVES, "QIO"), "addItem", new ItemStack(Items.COAL, 50))).isEmpty(), "50 coal go in");
            R.call(R.get(frequency(h, PORTER, "INVENTORY"), "storedFluid"), "setStack", new FluidStack(Fluids.WATER, 900));
            m[0] = jump(h);
        }).thenWaitUntil(() -> jumped(m[0])).thenWaitUntil(() -> coal(h, DRIVES.offset(EAST), 50, "landed")).thenExecute(() -> {
            R.call(frequency(h, DRIVES.offset(EAST), "QIO"), "removeItem", new ItemStack(Items.COAL), 35);
            R.call(R.get(frequency(h, PORTER.offset(EAST), "INVENTORY"), "storedFluid"), "setStack", new FluidStack(Fluids.WATER, 200));
            RollbackPreview.start(h.getLevel().getServer(), m[0].id, false, x -> p[0] = x);
        }).thenWaitUntil(() -> check(p[0] != null, "no preview yet")).thenExecute(() -> {
            check(p[0].linked == 1 && p[0].notCovered.isEmpty(), "the preview names the Entangloporter: " + p[0].lines());
            r[0] = run(h, m[0].id, false);
        }).thenWaitUntil(() -> ran(r[0])).thenWaitUntil(() -> coal(h, DRIVES, 50, "rolled back")).thenExecute(() -> {
            porter(h, PORTER, "rolled back");
            r[0] = run(h, m[0].id, true);
        }).thenWaitUntil(() -> ran(r[0])).thenWaitUntil(() -> coal(h, DRIVES.offset(EAST), 15, "undone")).thenExecute(() -> {
            porter(h, PORTER.offset(EAST), "undone");
            Backups.forget(h.getLevel().getServer(), m[0].id);
        }).thenSucceed();
    }

    /** Evolved Mekanism's larger personal chests keep their packed contents in a list of their own. That mod is in no dev run: checked with its jar added by hand. */
    @GameTest(template = EMPTY, batch = BATCH + "_4", timeoutTicks = 1500)
    public static void relocation_rollback_brings_a_larger_personal_chest_back(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_rollback_brings_a_larger_personal_chest_back", "evolvedmekanism")) {
            return;
        }
        RelocationTestTeams.roof(h);
        ItemStack chest = new ItemStack(RiftPipeGameTests.item("evolvedmekanism:advanced_personal_chest"));
        R.callStatic(R.cls("mekanism.common.util.ItemDataUtils"), "setUUID", chest, "owner", OWNER);
        slot(larger(chest), new ItemStack(Items.DIAMOND, 30));
        h.setBlock(CHEST, Blocks.CHEST);
        ((Container) at(h, CHEST)).setItem(4, chest);
        BlockMover[] m = new BlockMover[1];
        Restorer[] r = new Restorer[1];
        ItemStack[] mine = new ItemStack[1];
        h.startSequence().thenExecute(() -> m[0] = jump(h)).thenWaitUntil(() -> jumped(m[0])).thenExecute(() -> {
            mine[0] = inChest(h, CHEST.offset(EAST)).copy();
            ((Container) at(h, CHEST.offset(EAST))).setItem(4, ItemStack.EMPTY);
            slot(larger(mine[0]), new ItemStack(Items.DIAMOND, 4));
            r[0] = run(h, m[0].id, false);
        }).thenWaitUntil(() -> ran(r[0])).thenExecute(() -> {
            check(slot(larger(inChest(h, CHEST)), Items.DIAMOND) == 30, "30 diamonds are back, got " + slot(larger(inChest(h, CHEST)), Items.DIAMOND));
            check(slot(larger(mine[0]), Items.DIAMOND) == 4 && !id(mine[0]).equals(id(inChest(h, CHEST))), "the taken one keeps its own");
            Backups.forget(h.getLevel().getServer(), m[0].id);
        }).thenSucceed();
    }

    private static Object larger(ItemStack chest) {
        return ((Optional<?>) R.callStatic(R.cls("fr.iglee42.evolvedmekanism.inventory.personalstorage.TieredPersonalStorageManager"), "getInventoryFor", chest)).orElseThrow();
    }

    private static void coal(GameTestHelper h, BlockPos drives, long want, String when) {
        Object f = frequency(h, drives, "QIO");
        long n = f == null ? -1 : (Long) R.call(f, "getStored", new ItemStack(Items.COAL));
        check(n == want, when + ": " + want + " coal on the drive, got " + n);
    }

    private static void porter(GameTestHelper h, BlockPos rel, String when) {
        Object f = frequency(h, rel, "INVENTORY");
        check(f != null && ((FluidStack) R.call(R.get(f, "storedFluid"), "getFluid")).getAmount() == 200, when + ": the frequency keeps the 200 mB it has now");
    }
}
