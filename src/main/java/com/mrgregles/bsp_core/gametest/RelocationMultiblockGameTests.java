package com.mrgregles.bsp_core.gametest;

import com.mrgregles.bsp_core.BSPConfig;
import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.registry.ModBlocks;
import com.mrgregles.bsp_core.registry.ModItems;
import com.mrgregles.bsp_core.relocation.machine.CoreStructure;
import com.mrgregles.bsp_core.relocation.machine.CoreStructures;
import com.mrgregles.bsp_core.relocation.machine.PartKind;
import com.mrgregles.bsp_core.relocation.machine.PlasmaReservoirBlockEntity;
import com.mrgregles.bsp_core.relocation.machine.RelocationCoreBlock;
import com.mrgregles.bsp_core.relocation.machine.UpgradeBayBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/**
 * GameTests for the Base Teleporter's multiblock (RL-6): which parts join a Relocation Core (Q37), the layout bonuses (Q38), far parts,
 * two cores reaching one part, the storage blocks and the Upgrade Bay's slots.
 */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class RelocationMultiblockGameTests {
    private static final String EMPTY = "empty";
    private static final String BATCH = "relocation_machine";

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new GameTestAssertException(what);
        }
    }

    /** A core standing at {@code rel} (lower half), both halves. */
    private static void core(GameTestHelper h, BlockPos rel) {
        var state = ModBlocks.RELOCATION_CORE.get().defaultBlockState().setValue(RelocationCoreBlock.FACING, Direction.NORTH);
        h.setBlock(rel, state.setValue(RelocationCoreBlock.HALF, DoubleBlockHalf.LOWER));
        h.setBlock(rel.above(), state.setValue(RelocationCoreBlock.HALF, DoubleBlockHalf.UPPER));
    }

    private static void line(GameTestHelper h, Block block, BlockPos from, int dx, int dz, int count) {
        for (int i = 0; i < count; i++) {
            h.setBlock(from.offset(dx * i, 0, dz * i), block);
        }
    }

    private static CoreStructure walked(GameTestHelper h, BlockPos rel) {
        CoreStructure s = CoreStructures.get(h.getLevel(), h.absolutePos(rel));
        check(s != null, "the core at " + rel + " has finished its walk");
        return s;
    }

    /** Whether the core's parts are exactly these (test-relative) places. */
    private static boolean same(GameTestHelper h, List<BlockPos> abs, BlockPos... rel) {
        return new java.util.HashSet<>(abs).equals(java.util.Arrays.stream(rel).map(h::absolutePos).collect(java.util.stream.Collectors.toSet()));
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 100)
    public static void relocation_cells_join_through_a_conduit(GameTestHelper h) {
        BlockPos c = new BlockPos(2, 2, 2);
        core(h, c);
        line(h, ModBlocks.RELOCATION_CONDUIT.get(), new BlockPos(3, 2, 2), 1, 0, 3);
        h.setBlock(new BlockPos(6, 2, 2), ModBlocks.RELOCATION_ENERGY_CELL.get());
        h.setBlock(new BlockPos(2, 2, 6), ModBlocks.RELOCATION_ENERGY_CELL.get()); // alone
        h.succeedWhen(() -> {
            CoreStructure s = walked(h, c);
            check(same(h, s.parts(h.getLevel(), PartKind.CELL), new BlockPos(6, 2, 2)), "only the cell on the conduit line joins: " + s.parts(h.getLevel(), PartKind.CELL));
            check(s.energyCapacity(h.getLevel()) == 10_000_000L, "one cell's room: " + s.energyCapacity(h.getLevel()));
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 100)
    public static void relocation_cells_touching_bank_up(GameTestHelper h) {
        BlockPos c = new BlockPos(2, 2, 2);
        core(h, c);
        line(h, ModBlocks.RELOCATION_ENERGY_CELL.get(), new BlockPos(3, 2, 2), 1, 0, 3);
        h.setBlock(new BlockPos(5, 3, 2), ModBlocks.RELOCATION_ENERGY_CELL.get());
        h.succeedWhen(() -> {
            CoreStructure s = walked(h, c);
            check(s.parts(h.getLevel(), PartKind.CELL).size() == 4, "four banked cells join: " + s.parts(h.getLevel(), PartKind.CELL).size());
            check(s.energyCapacity(h.getLevel()) == 40_000_000L, "four cells' room");
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 100)
    public static void relocation_coils_must_touch_the_core(GameTestHelper h) {
        BlockPos c = new BlockPos(2, 2, 2);
        core(h, c);
        h.setBlock(new BlockPos(3, 2, 2), ModBlocks.WARP_COIL.get()); // touches the lower half
        h.setBlock(new BlockPos(2, 3, 3), ModBlocks.WARP_COIL.get()); // touches the upper half
        h.setBlock(new BlockPos(1, 2, 2), ModBlocks.RELOCATION_CONDUIT.get());
        h.setBlock(new BlockPos(0, 2, 2), ModBlocks.WARP_COIL.get()); // on a conduit only
        h.setBlock(new BlockPos(4, 2, 2), ModBlocks.WARP_COIL.get()); // touching a joined coil only
        h.setBlock(new BlockPos(2, 2, 1), ModBlocks.RELOCATION_TRIGGER.get());
        h.succeedWhen(() -> {
            CoreStructure s = walked(h, c);
            check(s.coils(h.getLevel()) == 2, "the two coils touching the core count: " + s.coils(h.getLevel()));
            check(s.parts(h.getLevel(), PartKind.TRIGGER).size() == 1, "the trigger touching the core joins");
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public static void relocation_a_mirrored_layout_gets_the_bonus(GameTestHelper h) {
        BlockPos c = new BlockPos(4, 2, 4);
        core(h, c);
        for (Direction d : Direction.Plane.HORIZONTAL) {
            h.setBlock(c.relative(d), ModBlocks.RELOCATION_ENERGY_CELL.get());
        }
        h.startSequence()
                .thenWaitUntil(() -> check(walked(h, c).mirrored(h.getLevel()), "cells on all four sides are mirrored"))
                .thenExecute(() -> h.setBlock(c.east(2), ModBlocks.RELOCATION_ENERGY_CELL.get()))
                .thenWaitUntil(() -> {
                    CoreStructure s = walked(h, c);
                    check(s.parts(h.getLevel(), PartKind.CELL).size() == 5, "the fifth cell banked on");
                    check(!s.mirrored(h.getLevel()), "an extra cell on one side breaks the mirror");
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 100)
    public static void relocation_anchors_on_all_four_sides(GameTestHelper h) {
        BlockPos c = new BlockPos(4, 2, 4);
        core(h, c);
        h.setBlock(c.east(), ModBlocks.STABILITY_ANCHOR.get());
        h.setBlock(c.west(), ModBlocks.STABILITY_ANCHOR.get());
        h.setBlock(c.north(), ModBlocks.STABILITY_ANCHOR.get());
        h.setBlock(c.south(), ModBlocks.RELOCATION_CONDUIT.get());
        h.setBlock(c.south(2), ModBlocks.STABILITY_ANCHOR.get());
        h.succeedWhen(() -> {
            CoreStructure s = walked(h, c);
            check(s.anchors(h.getLevel()) == 4, "four anchors: " + s.anchors(h.getLevel()));
            check(s.anchorsAllSides(h.getLevel()), "an anchor on each side");
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public static void relocation_breaking_a_conduit_drops_the_parts_behind_it(GameTestHelper h) {
        BlockPos c = new BlockPos(2, 2, 2);
        core(h, c);
        line(h, ModBlocks.RELOCATION_CONDUIT.get(), new BlockPos(3, 2, 2), 1, 0, 3);
        h.setBlock(new BlockPos(6, 2, 2), ModBlocks.RELOCATION_PLASMA_RESERVOIR.get());
        h.setBlock(new BlockPos(3, 2, 3), ModBlocks.RELOCATION_PLASMA_RESERVOIR.get());
        h.startSequence()
                .thenWaitUntil(() -> check(walked(h, c).parts(h.getLevel(), PartKind.RESERVOIR).size() == 2, "both reservoirs joined"))
                .thenExecute(() -> h.setBlock(new BlockPos(4, 2, 2), Blocks.AIR))
                .thenWaitUntil(() -> {
                    List<BlockPos> left = walked(h, c).parts(h.getLevel(), PartKind.RESERVOIR);
                    check(same(h, left, new BlockPos(3, 2, 3)), "only the reservoir before the break stays: " + left);
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 100)
    public static void relocation_two_cores_the_nearer_owns_a_part(GameTestHelper h) {
        BlockPos a = new BlockPos(1, 2, 2), b = new BlockPos(9, 2, 2);
        core(h, a);
        core(h, b);
        line(h, ModBlocks.RELOCATION_CONDUIT.get(), new BlockPos(2, 2, 2), 1, 0, 7);
        h.setBlock(new BlockPos(3, 2, 3), ModBlocks.RELOCATION_ENERGY_CELL.get()); // 2 conduits from A, 6 from B
        h.setBlock(new BlockPos(5, 2, 3), ModBlocks.RELOCATION_ENERGY_CELL.get()); // 4 from each: a tie
        h.succeedWhen(() -> {
            CoreStructure sa = walked(h, a), sb = walked(h, b);
            check(same(h, sa.parts(h.getLevel(), PartKind.CELL), new BlockPos(3, 2, 3)), "A owns the nearer cell: " + sa.parts(h.getLevel(), PartKind.CELL));
            check(sb.parts(h.getLevel(), PartKind.CELL).isEmpty(), "B owns neither");
            check(CoreStructures.owner(h.getLevel(), h.absolutePos(new BlockPos(5, 2, 3))) == null, "the tied cell belongs to no core");
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 100)
    public static void relocation_cells_and_reservoirs_store(GameTestHelper h) {
        BlockPos c = new BlockPos(2, 2, 2);
        core(h, c);
        h.setBlock(new BlockPos(3, 2, 2), ModBlocks.RELOCATION_ENERGY_CELL.get());
        h.setBlock(new BlockPos(1, 2, 2), ModBlocks.RELOCATION_PLASMA_RESERVOIR.get());
        IEnergyStorage cell = (IEnergyStorage) h.getBlockEntity(new BlockPos(3, 2, 2));
        check(cell.receiveEnergy(2_500_000, false) == 2_500_000, "the cell stores FE");
        PlasmaReservoirBlockEntity res = (PlasmaReservoirBlockEntity) h.getBlockEntity(new BlockPos(1, 2, 2));
        check(res.capacity() == 100_000 && res.fill(30_000) == 30_000, "the reservoir stores plasma");
        h.succeedWhen(() -> {
            CoreStructure s = walked(h, c);
            check(s.energy(h.getLevel()) == 2_500_000L, "the core sees the cell's FE: " + s.energy(h.getLevel()));
            check(s.plasma(h.getLevel()) == 30_000L, "the core sees the reservoir's plasma: " + s.plasma(h.getLevel()));
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 60)
    public static void relocation_upgrade_bay_holds_one_chip_of_each_kind(GameTestHelper h) {
        h.setBlock(new BlockPos(2, 2, 2), ModBlocks.UPGRADE_BAY.get());
        UpgradeBayBlockEntity bay = (UpgradeBayBlockEntity) h.getBlockEntity(new BlockPos(2, 2, 2));
        ItemStack range = new ItemStack(ModItems.UPGRADE_CHIPS.get(0).get(), 2), over = new ItemStack(ModItems.UPGRADE_CHIPS.get(1).get());
        check(bay.insert(range), "a Range chip goes in");
        check(!bay.insert(range), "a second Range chip does not (one per bay)");
        check(bay.insert(over), "an Overwrite chip goes in beside it");
        check(bay.chips().size() == 2, "two chips in the bay");
        check(bay.takeLast().is(ModItems.UPGRADE_CHIPS.get(1).get()), "the last one comes out first");
        check(bay.chips().size() == 1, "one chip left");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "relocation_machine_far", timeoutTicks = 100)
    public static void relocation_far_parts_count_half(GameTestHelper h) {
        int was = BSPConfig.RELOCATION_FAR_CONDUIT.get();
        BSPConfig.RELOCATION_FAR_CONDUIT.set(3);
        BlockPos c = new BlockPos(2, 2, 2);
        core(h, c);
        line(h, ModBlocks.RELOCATION_CONDUIT.get(), new BlockPos(3, 2, 2), 1, 0, 5); // conduits 1 to 5 out
        h.setBlock(new BlockPos(8, 2, 2), ModBlocks.RELOCATION_ENERGY_CELL.get()); // after 5 conduits: far
        h.setBlock(new BlockPos(4, 2, 3), ModBlocks.RELOCATION_ENERGY_CELL.get()); // after 2: near
        h.setBlock(new BlockPos(7, 2, 3), ModBlocks.STABILITY_ANCHOR.get()); // after 5: far
        h.startSequence()
                .thenWaitUntil(() -> walked(h, c))
                .thenExecute(() -> {
                    try {
                        CoreStructure s = walked(h, c);
                        check(s.energyCapacity(h.getLevel()) == 15_000_000L, "a near cell and half a far one: " + s.energyCapacity(h.getLevel()));
                        check(s.anchors(h.getLevel()) == .5, "a far anchor is half an anchor: " + s.anchors(h.getLevel()));
                    } finally {
                        BSPConfig.RELOCATION_FAR_CONDUIT.set(was);
                    }
                })
                .thenSucceed();
    }

    /** RL-13b1: what each side of a Base Teleporter block touches, for its joined look. */
    @GameTest(template = EMPTY, batch = BATCH)
    public static void relocation_parts_know_what_touches_each_side(GameTestHelper h) {
        var core = com.mrgregles.bsp_core.registry.ModBlocks.RELOCATION_CORE.get().defaultBlockState();
        BlockPos c = new BlockPos(3, 1, 3);
        h.setBlock(c, core.setValue(com.mrgregles.bsp_core.relocation.machine.RelocationCoreBlock.HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER));
        h.setBlock(c.above(), core.setValue(com.mrgregles.bsp_core.relocation.machine.RelocationCoreBlock.HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER));
        h.setBlock(c.west(), com.mrgregles.bsp_core.registry.ModBlocks.RELOCATION_ENERGY_CELL.get());
        h.setBlock(c.west(2), com.mrgregles.bsp_core.registry.ModBlocks.RELOCATION_ENERGY_CELL.get());
        h.setBlock(c.north(), com.mrgregles.bsp_core.registry.ModBlocks.RELOCATION_CONDUIT.get());
        h.setBlock(c.above(2), com.mrgregles.bsp_core.registry.ModBlocks.RELOCATION_FRAME.get());
        h.setBlock(c.east(), com.mrgregles.bsp_core.registry.ModBlocks.TELEPORT_PYLON.get());
        h.setBlock(c.east().above(), com.mrgregles.bsp_core.registry.ModBlocks.TELEPORT_PYLON.get());
        var level = h.getLevel();
        int CORE = com.mrgregles.bsp_core.relocation.machine.PartJoins.of(level, h.absolutePos(c));
        int UPPER = com.mrgregles.bsp_core.relocation.machine.PartJoins.of(level, h.absolutePos(c.above()));
        int CELL = com.mrgregles.bsp_core.relocation.machine.PartJoins.of(level, h.absolutePos(c.west()));
        int PYLON = com.mrgregles.bsp_core.relocation.machine.PartJoins.of(level, h.absolutePos(c.east()));
        java.util.function.BiFunction<Integer, Direction, Integer> side = com.mrgregles.bsp_core.relocation.machine.PartJoins::side;
        int NONE = com.mrgregles.bsp_core.relocation.machine.PartJoins.NONE, PART = com.mrgregles.bsp_core.relocation.machine.PartJoins.PART, SAME = com.mrgregles.bsp_core.relocation.machine.PartJoins.SAME;
        h.assertTrue(side.apply(CORE, Direction.WEST) == PART && side.apply(CORE, Direction.NORTH) == PART, "the core touches the cell and the conduit");
        h.assertTrue(side.apply(CORE, Direction.UP) == PART, "up for the core is above its top half: the frame");
        h.assertTrue(side.apply(CORE, Direction.EAST) == NONE && side.apply(CORE, Direction.SOUTH) == NONE, "a pylon is not a machine part; air is nothing");
        h.assertTrue(UPPER == CORE, "both halves of the core read the same");
        h.assertTrue(side.apply(CELL, Direction.WEST) == SAME && side.apply(CELL, Direction.EAST) == PART, "a cell joins its own kind and touches the core");
        h.assertTrue(side.apply(PYLON, Direction.UP) == SAME && side.apply(PYLON, Direction.WEST) == NONE, "pylons join only pylons");
        h.succeed();
    }

    /** RL-13b2: the trigger shows the signal it gets; anchors, coils and pylons carry the block entity their renderer needs; a reservoir tells clients how full it is. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 60)
    public static void relocation_parts_show_their_state_to_clients(GameTestHelper h) {
        BlockPos t = new BlockPos(2, 1, 2);
        h.setBlock(t, com.mrgregles.bsp_core.registry.ModBlocks.RELOCATION_TRIGGER.get());
        h.setBlock(new BlockPos(5, 1, 2), com.mrgregles.bsp_core.registry.ModBlocks.STABILITY_ANCHOR.get());
        h.setBlock(new BlockPos(5, 1, 4), com.mrgregles.bsp_core.registry.ModBlocks.WARP_COIL.get());
        h.setBlock(new BlockPos(5, 1, 6), com.mrgregles.bsp_core.registry.ModBlocks.TELEPORT_PYLON.get());
        h.setBlock(new BlockPos(2, 1, 6), com.mrgregles.bsp_core.registry.ModBlocks.RELOCATION_PLASMA_RESERVOIR.get());
        var power = com.mrgregles.bsp_core.relocation.machine.TriggerBlock.POWER;
        h.startSequence()
                .thenExecute(() -> {
                    h.assertTrue(h.getBlockState(t).getValue(power) == 0, "an unpowered trigger shows nothing");
                    h.setBlock(t.east(), net.minecraft.world.level.block.Blocks.REDSTONE_BLOCK);
                })
                .thenWaitUntil(() -> h.assertTrue(h.getBlockState(t).getValue(power) == 15, "a redstone block next to it lights it fully"))
                .thenExecute(() -> h.setBlock(t.east(), net.minecraft.world.level.block.Blocks.AIR))
                .thenWaitUntil(() -> h.assertTrue(h.getBlockState(t).getValue(power) == 0, "and it goes dark when the signal goes"))
                .thenExecute(() -> {
                    for (BlockPos p : new BlockPos[]{new BlockPos(5, 1, 2), new BlockPos(5, 1, 4), new BlockPos(5, 1, 6)}) {
                        h.assertTrue(h.getBlockEntity(p) instanceof com.mrgregles.bsp_core.relocation.machine.RelocationPartBlockEntity, "a renderer block entity at " + p);
                    }
                    var res = (com.mrgregles.bsp_core.relocation.machine.PlasmaReservoirBlockEntity) h.getBlockEntity(new BlockPos(2, 1, 6));
                    res.fill(25_000);
                    h.assertTrue(res.getUpdateTag().getInt("Plasma") == 25_000 && Math.abs(res.fullness() - .25f) < .001f, "clients are told the reservoir is a quarter full");
                })
                .thenSucceed();
    }

    /** RL-13c: Relocation Armour shapes itself from the parts beside it, and hears a part placed on its diagonal. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 60)
    public static void relocation_armour_shapes_itself_from_the_parts_beside_it(GameTestHelper h) {
        var armour = (com.mrgregles.bsp_core.relocation.machine.RelocationArmourBlock) com.mrgregles.bsp_core.registry.ModBlocks.RELOCATION_ARMOUR.get();
        var cell = com.mrgregles.bsp_core.registry.ModBlocks.RELOCATION_ENERGY_CELL.get();
        var SHAPE = com.mrgregles.bsp_core.relocation.machine.RelocationArmourBlock.SHAPE;
        var FACING = com.mrgregles.bsp_core.relocation.machine.RelocationArmourBlock.FACING;
        var LOW = com.mrgregles.bsp_core.relocation.machine.RelocationArmourBlock.LOW;
        java.util.function.Consumer<BlockPos> place = p -> h.setBlock(p, armour.shapeFor(h.getLevel(), h.absolutePos(p), armour.defaultBlockState()));
        BlockPos a = new BlockPos(2, 1, 2), x = new BlockPos(3, 1, 2), y = new BlockPos(3, 1, 3), top = new BlockPos(2, 2, 2);
        h.setBlock(a, cell);
        place.accept(x);
        place.accept(y);
        var sx = h.getBlockState(x);
        h.assertTrue(sx.getValue(SHAPE) == com.mrgregles.bsp_core.relocation.machine.RelocationArmourBlock.Shape.SLOPE && sx.getValue(FACING) == Direction.WEST && sx.getValue(LOW),
                "beside one part on the ground: a low slope rising to it, got " + sx);
        var sy = h.getBlockState(y);
        h.assertTrue(sy.getValue(SHAPE) == com.mrgregles.bsp_core.relocation.machine.RelocationArmourBlock.Shape.OUTER && sy.getValue(FACING) == Direction.WEST,
                "a part only on its diagonal: an outer corner, got " + sy);
        double topY = sx.getShape(h.getLevel(), h.absolutePos(x)).max(Direction.Axis.Y);
        h.assertTrue(topY > .4 && topY <= .5 + 1e-6, "a low slope stands no more than half a block high (its steps take the height at their middles), got " + topY);
        h.setBlock(new BlockPos(4, 1, 4), cell); // a second diagonal: the corner hears it though it touches no side
        h.assertTrue(h.getBlockState(y).getValue(FACING) == Direction.EAST, "the outer corner turns to the part placed on its other diagonal");
        h.setBlock(y, cell); // now x has parts west and south
        var sx2 = h.getBlockState(x);
        h.assertTrue(sx2.getValue(SHAPE) == com.mrgregles.bsp_core.relocation.machine.RelocationArmourBlock.Shape.INNER && sx2.getValue(FACING) == Direction.SOUTH,
                "parts on two sides that meet: an inner corner, got " + sx2);
        place.accept(top);
        var st = h.getBlockState(top);
        h.assertTrue(st.getValue(SHAPE) == com.mrgregles.bsp_core.relocation.machine.RelocationArmourBlock.Shape.BLOCK && !st.getValue(LOW), "on top of a part with nothing beside it: a full block, got " + st);
        h.succeed();
    }

    // ---- RL-A6e: what joins, and the bonuses on the screen

    /** RL-A6e, Q37, Q71, RL-13c: a Frame and Armour join nothing (a cell behind them stays out); a bay joins through a conduit. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 100)
    public static void relocation_frames_and_armour_join_nothing_a_bay_joins_through_a_conduit(GameTestHelper h) {
        BlockPos c = new BlockPos(4, 2, 4);
        core(h, c);
        h.setBlock(c.north(), ModBlocks.RELOCATION_FRAME.get());
        h.setBlock(c.north(2), ModBlocks.RELOCATION_ENERGY_CELL.get());
        h.setBlock(c.south(), ModBlocks.RELOCATION_ARMOUR.get());
        h.setBlock(c.south(2), ModBlocks.RELOCATION_ENERGY_CELL.get());
        h.setBlock(c.east(), ModBlocks.RELOCATION_CONDUIT.get());
        h.setBlock(c.east(2), ModBlocks.UPGRADE_BAY.get());
        h.succeedWhen(() -> {
            CoreStructure s = walked(h, c);
            check(s.parts(h.getLevel(), PartKind.CELL).isEmpty(), "cells behind a Frame or Armour are not joined: " + s.parts(h.getLevel(), PartKind.CELL));
            check(same(h, s.parts(h.getLevel(), PartKind.BAY), c.east(2)), "the bay joins through the conduit");
        });
    }

    /** RL-A6e, Q38: the screen's view says which layout bonuses are on, and its charge time takes the mirror's cut. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 100)
    public static void relocation_the_screen_view_shows_the_layout_bonuses(GameTestHelper h) {
        BlockPos c = new BlockPos(4, 2, 4);
        core(h, c);
        for (Direction d : Direction.Plane.HORIZONTAL) {
            h.setBlock(c.relative(d), ModBlocks.STABILITY_ANCHOR.get());
        }
        BlockPos abs = h.absolutePos(c);
        h.startSequence()
                .thenWaitUntil(() -> {
                    var v = com.mrgregles.bsp_core.relocation.screen.CoreView.build(h.getLevel(), abs);
                    check(!v.getBoolean("Counting") && !v.getBoolean("Walking"), "walked and counted");
                    check(v.getBoolean("Mirrored") && v.getBoolean("AllSides"), "anchors on four sides: mirrored and all sides: " + v);
                    check(Math.abs(v.getDouble("Seconds") - com.mrgregles.bsp_core.relocation.run.Costs.chargeSeconds(v.getLong("Counted"), 0, true)) < 1e-9,
                            "the time takes the mirror's cut");
                })
                .thenExecute(() -> h.setBlock(c.east(), Blocks.AIR))
                .thenWaitUntil(() -> {
                    var v = com.mrgregles.bsp_core.relocation.screen.CoreView.build(h.getLevel(), abs);
                    check(!v.getBoolean("Counting") && !v.getBoolean("Walking") && !v.getBoolean("Mirrored") && !v.getBoolean("AllSides"),
                            "one anchor gone: neither bonus: " + v);
                    check(Math.abs(v.getDouble("Seconds") - com.mrgregles.bsp_core.relocation.run.Costs.chargeSeconds(v.getLong("Counted"), 0, false)) < 1e-9,
                            "and no cut");
                })
                .thenSucceed();
    }

    private static com.mrgregles.bsp_core.relocation.machine.PartBlockEntity part(GameTestHelper h, BlockPos rel) {
        return (com.mrgregles.bsp_core.relocation.machine.PartBlockEntity) h.getBlockEntity(rel);
    }

    private static com.mrgregles.bsp_core.relocation.machine.RelocationCoreBlockEntity coreAt(GameTestHelper h, BlockPos rel) {
        return (com.mrgregles.bsp_core.relocation.machine.RelocationCoreBlockEntity) h.getBlockEntity(rel);
    }

    /** RL-A9h, Q-D: a part joins the cores of its placer's team only: a stranger's core takes no part of a machine and carries no walk through it. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public static void relocation_parts_join_only_their_own_teams_cores(GameTestHelper h) {
        var owner = MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        var other = MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        BlockPos a = new BlockPos(2, 2, 2), b = new BlockPos(6, 2, 2), conduit = new BlockPos(3, 2, 2), near = new BlockPos(4, 2, 2), far = new BlockPos(5, 2, 2);
        core(h, a);
        core(h, b);
        coreAt(h, a).setOwner(owner.getUUID());
        coreAt(h, b).setOwner(other.getUUID());
        h.setBlock(conduit, ModBlocks.RELOCATION_CONDUIT.get());
        h.setBlock(near, ModBlocks.RELOCATION_ENERGY_CELL.get());
        h.setBlock(far, ModBlocks.RELOCATION_ENERGY_CELL.get()); // touches B, and banks onto the cell on A's conduit
        for (BlockPos p : new BlockPos[]{conduit, near, far}) {
            part(h, p).setPlacer(owner.getUUID());
        }
        h.startSequence()
                .thenWaitUntil(() -> {
                    check(same(h, walked(h, a).parts(h.getLevel(), PartKind.CELL), near, far), "A keeps both its cells: " + walked(h, a).parts(h.getLevel(), PartKind.CELL));
                    check(walked(h, b).parts(h.getLevel(), PartKind.CELL).isEmpty(), "B joins none: " + walked(h, b).parts(h.getLevel(), PartKind.CELL));
                })
                .thenExecute(() -> RelocationTestTeams.team(h, owner, other))
                .thenWaitUntil(() -> check(!walked(h, b).parts(h.getLevel(), PartKind.CELL).isEmpty(), "once they are one team, the core touching a cell joins it"))
                .thenExecute(() -> {
                    RelocationTestTeams.disband(owner);
                    coreAt(h, a).setOwner(java.util.UUID.randomUUID()); // as a stranger's core set where the owner's stood
                })
                .thenWaitUntil(() -> check(walked(h, a).nodes().size() == 2, "a stranger's core joins nothing of the machine: " + walked(h, a).nodes()))
                .thenSucceed();
    }

    /** RL-A9h: placing a part by hand notes who placed it. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 40)
    public static void relocation_a_placed_part_knows_its_placer(GameTestHelper h) {
        var player = MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        int x = 1;
        for (Block b : new Block[]{ModBlocks.RELOCATION_CONDUIT.get(), ModBlocks.RELOCATION_TRIGGER.get(), ModBlocks.DISPLAY_PANEL.get(), ModBlocks.STABILITY_ANCHOR.get(),
                ModBlocks.WARP_COIL.get(), ModBlocks.RELOCATION_ENERGY_CELL.get(), ModBlocks.RELOCATION_PLASMA_RESERVOIR.get(), ModBlocks.UPGRADE_BAY.get()}) {
            BlockPos p = new BlockPos(x, 2, 2);
            x += 2;
            h.setBlock(p, b);
            b.setPlacedBy(h.getLevel(), h.absolutePos(p), h.getBlockState(p), player, new ItemStack(b));
            check(player.getUUID().equals(part(h, p).placer()), b + " knows its placer");
            check(!part(h, p).getUpdateTag().contains("Placer"), b + " does not tell clients");
        }
        h.succeed();
    }

    /** RL-A9h: an Upgrade Bay's chips are for whoever may operate the core it is joined to. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 100)
    public static void relocation_an_upgrade_bays_chips_are_its_teams(GameTestHelper h) {
        var owner = MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        var stranger = MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        BlockPos c = new BlockPos(2, 2, 2), at = new BlockPos(3, 2, 2), lone = new BlockPos(7, 2, 7);
        core(h, c);
        coreAt(h, c).setOwner(owner.getUUID());
        for (BlockPos p : new BlockPos[]{at, lone}) {
            h.setBlock(p, ModBlocks.UPGRADE_BAY.get());
            part(h, p).setPlacer(owner.getUUID());
            ((UpgradeBayBlockEntity) h.getBlockEntity(p)).insert(new ItemStack(ModItems.UPGRADE_CHIPS.get(0).get()));
        }
        java.util.function.BiConsumer<net.minecraft.server.level.ServerPlayer, BlockPos> use = (p, bay) -> h.getBlockState(bay).use(h.getLevel(), p, net.minecraft.world.InteractionHand.MAIN_HAND,
                new net.minecraft.world.phys.BlockHitResult(h.absolutePos(bay).getCenter(), Direction.UP, h.absolutePos(bay), false));
        java.util.function.ToIntFunction<BlockPos> chips = p -> ((UpgradeBayBlockEntity) h.getBlockEntity(p)).chips().size();
        h.startSequence()
                .thenWaitUntil(() -> check(h.absolutePos(c).equals(CoreStructures.owner(h.getLevel(), h.absolutePos(at))), "the bay is joined"))
                .thenExecute(() -> {
                    use.accept(stranger, at);
                    use.accept(stranger, lone);
                    check(chips.applyAsInt(at) == 1 && chips.applyAsInt(lone) == 1 && stranger.getInventory().isEmpty(), "a stranger takes no chip, joined or not");
                    stranger.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(ModItems.UPGRADE_CHIPS.get(1).get()));
                    use.accept(stranger, at);
                    check(chips.applyAsInt(at) == 1 && !stranger.getMainHandItem().isEmpty(), "nor puts one in");
                    use.accept(owner, at);
                    owner.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                    use.accept(owner, lone);
                    check(chips.applyAsInt(at) == 0 && chips.applyAsInt(lone) == 0, "the owner takes them");
                })
                .thenSucceed();
    }

    /** RL-A9h: while a machine is walked again its last walk stands, a machine changed every tick still finishes its walks, and a jump waits for the walk (own batch: walkPerTick set to 3). */
    @GameTest(template = EMPTY, batch = "relocation_machine_walks", timeoutTicks = 200)
    public static void relocation_a_machine_changed_all_the_time_still_finishes_its_walks(GameTestHelper h) {
        BlockPos c = new BlockPos(2, 2, 2), anchor = new BlockPos(13, 2, 2);
        core(h, c);
        line(h, ModBlocks.RELOCATION_CONDUIT.get(), new BlockPos(3, 2, 2), 1, 0, 10);
        h.setBlock(anchor, ModBlocks.STABILITY_ANCHOR.get());
        CoreStructure[] first = new CoreStructure[1];
        h.startSequence()
                .thenWaitUntil(() -> first[0] = walked(h, c))
                .thenExecute(() -> com.mrgregles.bsp_core.relocation.machine.CoreStructures.walkPerTickForTest = 3)
                .thenExecuteFor(40, () -> {
                    CoreStructures.touched(h.getLevel(), h.absolutePos(new BlockPos(3, 2, 2)));
                    check(CoreStructures.get(h.getLevel(), h.absolutePos(c)) == null, "it is being walked");
                    CoreStructure s = CoreStructures.last(h.getLevel(), h.absolutePos(c));
                    check(s != null && s.anchors(h.getLevel()) == 1, "the last finished walk stands");
                })
                .thenExecute(() -> {
                    com.mrgregles.bsp_core.relocation.machine.CoreStructures.walkPerTickForTest = 0;
                    check(CoreStructures.last(h.getLevel(), h.absolutePos(c)) != first[0], "newer walks were finished meanwhile");
                    h.setBlock(anchor, Blocks.AIR);
                    CoreStructure s = CoreStructures.last(h.getLevel(), h.absolutePos(c));
                    check(s != null && s.anchors(h.getLevel()) == 0, "a part broken since the last walk does not count");
                })
                .thenSucceed();
    }

    /** RL-A9h: the cores walking share the budget: one with a long conduit line does not hold up another (own batch: walkPerTick set to 10). */
    @GameTest(template = EMPTY, batch = "relocation_machine_share", timeoutTicks = 200)
    public static void relocation_a_long_walk_does_not_hold_up_another_cores(GameTestHelper h) {
        BlockPos big = new BlockPos(2, 2, 2), small = new BlockPos(20, 2, 20);
        core(h, big);
        for (int z = 1; z <= 15; z++) {
            line(h, ModBlocks.RELOCATION_CONDUIT.get(), new BlockPos(3, 2, z), 1, 0, 15);
        }
        core(h, small);
        com.mrgregles.bsp_core.relocation.machine.CoreStructures.walkPerTickForTest = 10;
        CoreStructures.forget(h.getLevel(), h.absolutePos(big));
        CoreStructures.forget(h.getLevel(), h.absolutePos(small));
        CoreStructures.dirty(h.getLevel(), h.absolutePos(big));
        CoreStructures.dirty(h.getLevel(), h.absolutePos(small));
        h.startSequence()
                .thenIdle(5)
                .thenExecute(() -> {
                    com.mrgregles.bsp_core.relocation.machine.CoreStructures.walkPerTickForTest = 0;
                    CoreStructure done = CoreStructures.get(h.getLevel(), h.absolutePos(big));
                    check(done == null, "the long walk (225 conduits, 10 a tick) goes on: " + (done == null ? "" : done.nodes().size() + " walked, partial " + done.partial()));
                    check(CoreStructures.get(h.getLevel(), h.absolutePos(small)) != null, "the short one is done");
                })
                .thenSucceed();
    }

    /** RL-A9h: a walk that met an unloaded chunk is done again once that chunk is loaded. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public static void relocation_a_walk_goes_on_when_a_chunk_loads(GameTestHelper h) {
        var level = h.getLevel();
        BlockPos o = h.absolutePos(BlockPos.ZERO);
        net.minecraft.world.level.ChunkPos cp = new net.minecraft.world.level.ChunkPos((o.getX() >> 4) + 400, (o.getZ() >> 4) + 400);
        BlockPos c = new BlockPos(cp.getMaxBlockX(), 100, cp.getMinBlockZ() + 8), cell = c.east();
        var type = net.minecraft.server.level.TicketType.create("bsp_core_gametest_walk", java.util.Comparator.comparingLong(net.minecraft.world.level.ChunkPos::toLong));
        level.getChunkSource().addRegionTicket(type, cp, 0, cp); // that chunk only: its neighbours are not whole
        level.getChunk(cp.x, cp.z);
        var next = new net.minecraft.world.level.ChunkPos(cell);
        h.startSequence()
                .thenExecute(() -> {
                    check(!level.isLoaded(cell), "the next chunk is not loaded");
                    var state = ModBlocks.RELOCATION_CORE.get().defaultBlockState().setValue(RelocationCoreBlock.FACING, Direction.NORTH);
                    level.setBlock(c, state.setValue(RelocationCoreBlock.HALF, DoubleBlockHalf.LOWER), 2 | 16);
                    level.setBlock(c.above(), state.setValue(RelocationCoreBlock.HALF, DoubleBlockHalf.UPPER), 2 | 16);
                })
                .thenWaitUntil(() -> check(!level.isLoaded(cell), "setting the core loaded the next chunk for a moment"))
                .thenExecute(() -> CoreStructures.dirty(level, c))
                .thenWaitUntil(() -> {
                    CoreStructure s = CoreStructures.get(level, c);
                    check(s != null && s.partial() && s.nodes().size() == 2, "walked, the next chunk missing: " + (s == null ? "no walk, last " + CoreStructures.last(level, c) : s.partial() + " " + s.nodes()) + " " + level.getBlockState(c) + " next loaded " + level.isLoaded(cell));
                })
                .thenExecute(() -> {
                    level.getChunkSource().addRegionTicket(type, next, 0, next);
                    var chunk = level.getChunk(next.x, next.z);
                    // set with no block told, as a chunk loading with the cell in it
                    chunk.getSection(chunk.getSectionIndex(cell.getY())).setBlockState(cell.getX() & 15, cell.getY() & 15, cell.getZ() & 15, ModBlocks.RELOCATION_ENERGY_CELL.get().defaultBlockState());
                })
                .thenWaitUntil(() -> {
                    CoreStructure s = CoreStructures.get(level, c);
                    check(s != null && s.contains(cell), "walked again, the cell joined");
                })
                .thenExecute(() -> {
                    level.setBlock(cell, Blocks.AIR.defaultBlockState(), 2 | 16);
                    level.setBlock(c.above(), Blocks.AIR.defaultBlockState(), 2 | 16);
                    level.setBlock(c, Blocks.AIR.defaultBlockState(), 2 | 16);
                    level.getChunkSource().removeRegionTicket(type, cp, 0, cp);
                    level.getChunkSource().removeRegionTicket(type, next, 0, next);
                })
                .thenSucceed();
    }

    /** Part 56: no piston pushes a conduit, panel or trigger; an empty cell's item stacks with a new one; a full one's says what it holds. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 60)
    public static void relocation_parts_stay_put_and_their_items_say_what_they_hold(GameTestHelper h) {
        BlockPos at = new BlockPos(3, 2, 3);
        for (var b : java.util.List.of(ModBlocks.RELOCATION_CONDUIT, ModBlocks.DISPLAY_PANEL, ModBlocks.RELOCATION_TRIGGER)) {
            h.setBlock(at, b.get());
            check(!net.minecraft.world.level.block.piston.PistonBaseBlock.isPushable(h.getBlockState(at), h.getLevel(), h.absolutePos(at), Direction.EAST, true, Direction.EAST),
                    "no piston pushes " + b.getId());
        }
        for (var b : java.util.List.of(ModBlocks.RELOCATION_ENERGY_CELL, ModBlocks.RELOCATION_PLASMA_RESERVOIR)) {
            h.setBlock(at, Blocks.AIR);
            h.setBlock(at, b.get());
            var empty = Block.getDrops(h.getBlockState(at), h.getLevel(), h.absolutePos(at), h.getBlockEntity(at)).get(0);
            check(net.minecraft.world.item.ItemStack.isSameItemSameTags(empty, new net.minecraft.world.item.ItemStack(b.get())), "an empty one stacks with a new one: " + b.getId());
            int lines = empty.getTooltipLines(null, net.minecraft.world.item.TooltipFlag.NORMAL).size();
            if (h.getBlockEntity(at) instanceof PlasmaReservoirBlockEntity r) {
                r.fill(4_321);
            } else {
                ((IEnergyStorage) h.getBlockEntity(at)).receiveEnergy(4_321, false);
            }
            var full = Block.getDrops(h.getBlockState(at), h.getLevel(), h.absolutePos(at), h.getBlockEntity(at)).get(0).getTooltipLines(null, net.minecraft.world.item.TooltipFlag.NORMAL);
            check(full.size() == lines + 1 && full.stream().anyMatch(l -> l.toString().contains("4,321") || l.toString().contains("4321")), "a full one says what it holds: " + full);
        }
        h.succeed();
    }

    /** RL-A9h, Q-E, Q-F: a broken cell or reservoir keeps what it holds on its item and gives it back placed; an empty one's item is plain; a cable takes nothing out of a cell. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 40)
    public static void relocation_a_broken_cell_or_reservoir_keeps_what_it_holds(GameTestHelper h) {
        BlockPos cell = new BlockPos(3, 2, 2), res = new BlockPos(5, 2, 2);
        h.setBlock(cell, ModBlocks.RELOCATION_ENERGY_CELL.get());
        h.setBlock(res, ModBlocks.RELOCATION_PLASMA_RESERVOIR.get());
        for (BlockPos p : new BlockPos[]{cell, res}) {
            var plain = Block.getDrops(h.getBlockState(p), h.getLevel(), h.absolutePos(p), h.getBlockEntity(p));
            check(plain.size() == 1 && !plain.get(0).hasTag(), "an empty one drops a plain item: " + plain);
        }
        ((IEnergyStorage) h.getBlockEntity(cell)).receiveEnergy(1_234_567, false);
        check(!h.getBlockEntity(cell).getCapability(ForgeCapabilities.ENERGY, Direction.UP).isPresent(), "a cable finds nothing to take out");
        ((PlasmaReservoirBlockEntity) h.getBlockEntity(res)).fill(4_321);
        BlockPos cell2 = new BlockPos(3, 2, 5), res2 = new BlockPos(5, 2, 5);
        for (BlockPos[] p : new BlockPos[][]{{cell, cell2}, {res, res2}}) {
            var full = Block.getDrops(h.getBlockState(p[0]), h.getLevel(), h.absolutePos(p[0]), h.getBlockEntity(p[0]));
            check(full.size() == 1, "one item: " + full);
            h.setBlock(p[1], h.getBlockState(p[0]).getBlock());
            net.minecraft.world.item.BlockItem.updateCustomBlockEntityTag(h.getLevel(), null, h.absolutePos(p[1]), full.get(0));
        }
        check(((com.mrgregles.bsp_core.relocation.machine.EnergyCellBlockEntity) h.getBlockEntity(cell2)).getEnergyStored() == 1_234_567, "the cell placed again holds its FE");
        check(((PlasmaReservoirBlockEntity) h.getBlockEntity(res2)).stored() == 4_321, "and the reservoir its plasma");
        h.succeed();
    }

    /** RL-A9h: the core drops itself once, for the right tool only, whichever half is broken. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 60)
    public static void relocation_the_core_drops_for_the_right_tool_from_either_half(GameTestHelper h) {
        var survival = MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        var creative = MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.CREATIVE);
        BlockPos c = new BlockPos(4, 2, 4);
        survival.setPos(h.absolutePos(new BlockPos(4, 2, 6)).getCenter());
        creative.setPos(survival.position());
        var area = new net.minecraft.world.phys.AABB(h.absolutePos(c)).inflate(3);
        for (BlockPos half : new BlockPos[]{c, c.above()}) {
            for (int kind = 0; kind < 3; kind++) {
                core(h, c);
                var who = kind == 0 ? creative : survival;
                survival.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, kind == 2 ? new ItemStack(net.minecraft.world.item.Items.DIAMOND_PICKAXE) : ItemStack.EMPTY);
                who.gameMode.destroyBlock(h.absolutePos(half));
                check(h.getBlockState(c).isAir() && h.getBlockState(c.above()).isAir(), "both halves are gone");
                var drops = h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, area);
                int want = kind == 2 ? 1 : 0;
                check(drops.size() == want, (half == c ? "lower" : "upper") + " half, " + new String[]{"creative", "bare hand", "diamond pickaxe"}[kind] + ": " + want + " dropped, not " + drops);
                drops.forEach(net.minecraft.world.entity.Entity::discard);
            }
        }
        h.succeed();
    }

    /** No piston moves a BSP-Core block that holds data, whatever another mod lets pistons do (Quark lets them move block entities). */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 40)
    public static void no_piston_moves_a_block_of_ours_that_holds_data(GameTestHelper h) {
        BlockPos at = h.absolutePos(new BlockPos(3, 2, 3));
        java.util.List<String> moved = new java.util.ArrayList<>();
        int seen = 0;
        for (var block : ModBlocks.BLOCKS.getEntries()) {
            var state = block.get().defaultBlockState();
            if (state.hasBlockEntity()) {
                seen++;
                if (net.minecraft.world.level.block.piston.PistonBaseBlock.isPushable(state, h.getLevel(), at, Direction.EAST, true, Direction.EAST)) {
                    moved.add(block.getId().getPath());
                }
            }
        }
        check(seen > 40, "blocks with data looked at: " + seen);
        check(moved.isEmpty(), "a piston moves " + moved);
        h.succeed();
    }
}
