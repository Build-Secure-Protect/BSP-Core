package com.mrgregles.bsp_core.gametest;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.registry.ModBlocks;
import com.mrgregles.bsp_core.relocation.machine.RelocationCoreBlock;
import com.mrgregles.bsp_core.relocation.machine.RelocationCoreBlockEntity;
import com.mrgregles.bsp_core.relocation.region.Region;
import com.mrgregles.bsp_core.relocation.region.RegionCheck;
import com.mrgregles.bsp_core.relocation.region.RegionCount;
import com.mrgregles.bsp_core.relocation.region.RegionCounts;
import com.mrgregles.bsp_core.relocation.region.Shape;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/**
 * GameTests for a Base Teleporter's region (RL-7): the shapes against numbers worked out cell by cell (tools: an independent
 * three-dimensional count), the block count and its updates, the pylon rule (Q67) and readout (Q31), and the core or a part outside
 * its own region (Q27).
 */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class RelocationRegionGameTests {
    private static final String EMPTY = "empty";
    private static final String BATCH = "relocation_region";

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new GameTestAssertException(what);
        }
    }

    private static RelocationCoreBlockEntity core(GameTestHelper h, BlockPos rel, Region region) {
        var state = ModBlocks.RELOCATION_CORE.get().defaultBlockState().setValue(RelocationCoreBlock.FACING, Direction.NORTH);
        h.setBlock(rel, state.setValue(RelocationCoreBlock.HALF, DoubleBlockHalf.LOWER));
        h.setBlock(rel.above(), state.setValue(RelocationCoreBlock.HALF, DoubleBlockHalf.UPPER));
        RelocationCoreBlockEntity be = (RelocationCoreBlockEntity) h.getBlockEntity(rel);
        be.setRegion(region);
        return be;
    }

    private static RegionCount counted(GameTestHelper h, BlockPos rel) {
        RegionCount c = RegionCounts.get(h.getLevel(), h.absolutePos(rel));
        check(c != null && c.complete(), "the region has been counted");
        return c;
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 40)
    public static void relocation_region_shapes_match_known_numbers(GameTestHelper h) {
        // {shape, a, b, c, volume, surface}: worked out cell by cell with a separate three-dimensional count
        Object[][] cases = {{Shape.BOX, 4, 3, 5, 60L, 54L}, {Shape.CYLINDER_V, 4, 3, 0, 36L, 32L}, {Shape.SPHERE, 5, 0, 0, 81L, 54L},
                {Shape.HEX_V, 4, 1, 0, 16L, 16L}, {Shape.HEX_H, 6, 2, 0, 68L, 68L}, {Shape.CYLINDER_H, 6, 3, 0, 96L, 80L},
                {Shape.BOX, 32, 32, 32, 32768L, 5768L}, {Shape.SPHERE, 32, 0, 0, 17256L, 2568L}};
        for (Object[] c : cases) {
            Region r = new Region((Shape) c[0], (int) c[1], (int) c[2], (int) c[3], 0, 0, 0);
            check(r.volume() == (long) c[4], c[0] + " " + c[1] + " volume " + r.volume() + ", expected " + c[4]);
            check(r.surface() == (long) c[5], c[0] + " " + c[1] + " surface " + r.surface() + ", expected " + c[5]);
        }
        // a horizontal shape lies along the core's facing: a 1-wide, 1-high, 5-long box behind a core facing east runs west
        Region bar = new Region(Shape.BOX, 1, 1, 5, 0, 0, 2);
        BlockPos o = new BlockPos(100, 64, 100);
        check(bar.contains(o, Direction.EAST, o) && bar.contains(o, Direction.EAST, o.west(4)) && !bar.contains(o, Direction.EAST, o.west(5))
                && !bar.contains(o, Direction.EAST, o.east()), "the box runs back from the way the core faces");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 40)
    public static void relocation_pylons_needed_for_a_box_and_a_sphere(GameTestHelper h) {
        check(new Region(Shape.BOX, 32, 32, 32, 0, 0, 0).pylonsNeeded() == 23, "a 32 box: 5,768 surface blocks, 23 pylons");
        check(new Region(Shape.SPHERE, 32, 0, 0, 0, 0, 0).pylonsNeeded() == 11, "a 32 sphere: 2,568 surface blocks, 11 pylons");
        check(new Region(Shape.BOX, 8, 8, 8, 0, 0, 0).pylonsNeeded() == 4, "a small region still needs 4");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 100)
    public static void relocation_region_count_matches_and_updates(GameTestHelper h) {
        BlockPos c = new BlockPos(2, 2, 2);
        core(h, c, new Region(Shape.BOX, 5, 4, 5, 0, 2, 0)); // x and z 0 to 4, y 2 to 5
        for (int x = 0; x < 5; x++) {
            h.setBlock(new BlockPos(x, 2, 0), Blocks.STONE);
        }
        h.setBlock(new BlockPos(6, 2, 2), Blocks.STONE); // outside
        h.startSequence()
                .thenWaitUntil(() -> check(counted(h, c).count() == 7, "the core's 2 blocks and 5 stones: " + counted(h, c).count()))
                .thenExecute(() -> {
                    h.setBlock(new BlockPos(1, 4, 1), Blocks.OAK_PLANKS);
                    h.setBlock(new BlockPos(0, 2, 0), Blocks.AIR);
                    h.setBlock(new BlockPos(7, 2, 2), Blocks.STONE);
                })
                .thenExecute(() -> check(counted(h, c).count() == 7, "one placed and one broken inside, one outside: " + counted(h, c).count()))
                .thenExecute(() -> h.setBlock(new BlockPos(3, 5, 3), Blocks.STONE))
                .thenExecute(() -> check(counted(h, c).count() == 8, "one more placed: " + counted(h, c).count()))
                .thenSucceed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 100)
    public static void relocation_pylons_standing_needed_and_can_lose(GameTestHelper h) {
        BlockPos c = new BlockPos(4, 2, 4);
        core(h, c, new Region(Shape.BOX, 8, 8, 8, 0, 4, 0)); // 0 to 7 on every axis from y 2
        for (BlockPos p : List.of(new BlockPos(0, 2, 0), new BlockPos(7, 2, 0), new BlockPos(0, 2, 7), new BlockPos(7, 2, 7), new BlockPos(7, 2, 3))) {
            h.setBlock(p, ModBlocks.TELEPORT_PYLON.get());
        }
        h.setBlock(new BlockPos(7, 3, 3), ModBlocks.TELEPORT_PYLON.get()); // stacked on one: counts once
        h.setBlock(new BlockPos(3, 5, 3), ModBlocks.TELEPORT_PYLON.get()); // deep inside: does not count
        h.setBlock(new BlockPos(9, 2, 0), ModBlocks.TELEPORT_PYLON.get()); // outside: does not count
        h.startSequence()
                .thenWaitUntil(() -> {
                    RegionCount r = counted(h, c);
                    check(r.pylonsStanding() == 5, "five pylons stand near the surface: " + r.pylonsStanding());
                    check(r.pylonsNeeded() == 4 && r.canLose() == 1, "needed 4, can lose 1: " + r.pylonsNeeded() + ", " + r.canLose());
                    check(r.pylonsOk(), "enough, one in each quarter");
                })
                .thenExecute(() -> {
                    h.setBlock(new BlockPos(0, 2, 7), Blocks.AIR);
                    h.setBlock(new BlockPos(0, 2, 0), Blocks.AIR);
                })
                .thenExecute(() -> {
                    RegionCount r = counted(h, c);
                    check(r.pylonsStanding() == 3 && r.canLose() == -1, "two broken: 3 stand, one short: " + r.pylonsStanding());
                    check(r.emptyQuarters().size() == 2 && !r.pylonsOk(), "the two west quarters are empty: " + r.emptyQuarters());
                    check(RegionCheck.check(h.getLevel(), h.absolutePos(c)).stream().anyMatch(p -> p.kind() == RegionCheck.Kind.PYLONS_SHORT), "the check says pylons are short");
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 100)
    public static void relocation_core_and_parts_must_be_inside(GameTestHelper h) {
        BlockPos c = new BlockPos(2, 2, 2);
        RelocationCoreBlockEntity be = core(h, c, new Region(Shape.BOX, 5, 4, 5, 0, 2, 0));
        h.setBlock(new BlockPos(3, 2, 2), ModBlocks.RELOCATION_CONDUIT.get());
        h.setBlock(new BlockPos(4, 2, 2), ModBlocks.RELOCATION_CONDUIT.get());
        h.setBlock(new BlockPos(5, 2, 2), ModBlocks.RELOCATION_ENERGY_CELL.get()); // x 5: outside the box
        java.util.UUID owner = java.util.UUID.randomUUID();
        be.setOwner(owner);
        for (int x = 3; x <= 5; x++) {
            ((com.mrgregles.bsp_core.relocation.machine.PartBlockEntity) h.getBlockEntity(new BlockPos(x, 2, 2))).setPlacer(owner);
        }
        h.startSequence()
                .thenWaitUntil(() -> {
                    List<RegionCheck.Problem> p = RegionCheck.check(h.getLevel(), h.absolutePos(c));
                    check(p.stream().noneMatch(x -> x.kind() == RegionCheck.Kind.WALKING), "the machine is walked");
                    check(p.contains(new RegionCheck.Problem(RegionCheck.Kind.PARTS_OUTSIDE, 1)), "one part outside: " + p);
                    check(p.stream().noneMatch(x -> x.kind() == RegionCheck.Kind.CORE_OUTSIDE), "the core is inside");
                })
                .thenExecute(() -> be.setRegion(new Region(Shape.BOX, 5, 4, 5, 20, 2, 0)))
                .thenExecute(() -> check(RegionCheck.check(h.getLevel(), h.absolutePos(c)).stream().anyMatch(x -> x.kind() == RegionCheck.Kind.CORE_OUTSIDE),
                        "a region moved off the core refuses (Q27)"))
                .thenSucceed();
    }

    // ---- RL-A6e: offsets and lying shapes, pylons for round shapes, fluids counted

    /** RL-A6e, Q68, RL-7: the right, up and back offsets turn with the core, and the lying shapes run along the way it faces. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 20)
    public static void relocation_offsets_and_lying_shapes_turn_with_the_core(GameTestHelper h) {
        BlockPos o = new BlockPos(100, 64, 100);
        Region one = new Region(Shape.BOX, 1, 1, 1, 3, 1, 2); // one cell: 3 right, 1 up, 2 back
        Object[][] cases = {{Direction.NORTH, new BlockPos(3, 1, 2)}, {Direction.EAST, new BlockPos(-2, 1, 3)},
                {Direction.SOUTH, new BlockPos(-3, 1, -2)}, {Direction.WEST, new BlockPos(2, 1, -3)}};
        for (Object[] c : cases) {
            Direction f = (Direction) c[0];
            BlockPos at = o.offset((BlockPos) c[1]);
            check(one.contains(o, f, at) && !one.contains(o, f, o) && one.volume() == 1, "facing " + f + " the cell is at " + c[1]);
        }
        Region cyl = new Region(Shape.CYLINDER_H, 3, 7, 0, 0, 0, 0), hex = new Region(Shape.HEX_H, 6, 5, 0, 0, 0, 0);
        check(cyl.contains(o, Direction.EAST, o.east(3)) && cyl.contains(o, Direction.EAST, o.west(3)) && !cyl.contains(o, Direction.EAST, o.north(3)),
                "a lying cylinder, 7 long, runs east-west for a core facing east");
        check(cyl.contains(o, Direction.NORTH, o.north(3)) && cyl.contains(o, Direction.NORTH, o.south(3)) && !cyl.contains(o, Direction.NORTH, o.east(3)),
                "and north-south for a core facing north");
        check(hex.contains(o, Direction.EAST, o.east(2)) && hex.contains(o, Direction.EAST, o.west(2)) && !hex.contains(o, Direction.EAST, o.east(3)),
                "a lying hexagon, 5 long, runs along the facing");
        check(hex.contains(o, Direction.SOUTH, o.south(2)) && !hex.contains(o, Direction.SOUTH, o.south(3)), "for any facing");
        h.succeed();
    }

    /** The outer layer counted cell by cell: an inside cell with a neighbour (of six) outside. */
    private static long outerLayer(Region r) {
        long n = 0;
        for (int i = 0; i < r.nx(); i++) {
            for (int j = 0; j < r.ny(); j++) {
                for (int k = 0; k < r.nz(); k++) {
                    if (r.inside(i, j, k) && (!r.inside(i + 1, j, k) || !r.inside(i - 1, j, k) || !r.inside(i, j + 1, k) || !r.inside(i, j - 1, k)
                            || !r.inside(i, j, k + 1) || !r.inside(i, j, k - 1))) {
                        n++;
                    }
                }
            }
        }
        return n;
    }

    /** RL-A6e, Q67: cylinders and hexagons, standing and lying, need one pylon per 256 blocks of their outer layer. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 20)
    public static void relocation_pylons_needed_for_cylinders_and_hexagons(GameTestHelper h) {
        for (Shape s : new Shape[]{Shape.CYLINDER_V, Shape.CYLINDER_H, Shape.HEX_V, Shape.HEX_H}) {
            Region r = new Region(s, 40, 40, 0, 0, 0, 0);
            long outer = outerLayer(r);
            check(r.surface() == outer, s + ": surface " + r.surface() + ", counted cell by cell " + outer);
            int want = (int) Math.max(4, (outer + 255) / 256);
            check(want > 4 && r.pylonsNeeded() == want, s + ": " + outer + " outer blocks need " + want + " pylons: " + r.pylonsNeeded());
        }
        h.succeed();
    }

    /** RL-A6e, Q67: in round shapes a pylon counts in the outer two layers only; one deeper does not. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 100)
    public static void relocation_round_shapes_count_pylons_in_their_outer_two_layers(GameTestHelper h) {
        BlockPos o = new BlockPos(100, 64, 100);
        Region ball = new Region(Shape.SPHERE, 9, 0, 0, 0, 0, 0), can = new Region(Shape.CYLINDER_V, 9, 9, 0, 0, 0, 0);
        for (Region r : new Region[]{ball, can}) {
            check(r.nearSurface(o, Direction.NORTH, r.world(o, Direction.NORTH, 8, 4, 4)), r.shape() + ": the outer layer");
            check(r.nearSurface(o, Direction.NORTH, r.world(o, Direction.NORTH, 7, 4, 4)), r.shape() + ": the second layer");
            check(!r.nearSurface(o, Direction.NORTH, r.world(o, Direction.NORTH, 6, 4, 4)), r.shape() + ": not the third");
            check(!r.nearSurface(o, Direction.NORTH, r.world(o, Direction.NORTH, 4, 4, 4)), r.shape() + ": not the middle");
        }
        check(can.nearSurface(o, Direction.NORTH, can.world(o, Direction.NORTH, 4, 8, 4)) && !can.nearSurface(o, Direction.NORTH, can.world(o, Direction.NORTH, 4, 6, 4)),
                "a cylinder's top layer counts, two below it does not");
        BlockPos c = new BlockPos(5, 5, 5); // the sphere 1 to 9 round it
        RelocationCoreBlockEntity be = core(h, c, ball);
        BlockPos abs = h.absolutePos(c);
        BlockPos outer = ball.world(abs, Direction.NORTH, 8, 4, 4), deep = ball.world(abs, Direction.NORTH, 6, 4, 2);
        h.getLevel().setBlock(outer, ModBlocks.TELEPORT_PYLON.get().defaultBlockState(), 3);
        h.getLevel().setBlock(deep, ModBlocks.TELEPORT_PYLON.get().defaultBlockState(), 3);
        h.succeedWhen(() -> {
            check(ball.contains(abs, Direction.NORTH, deep) && !ball.nearSurface(abs, Direction.NORTH, deep), "the deep pylon is inside, three layers in");
            check(counted(h, c).pylonsStanding() == 1, "only the pylon in the outer layers counts: " + counted(h, c).pylonsStanding());
        });
    }

    /** RL-A6e, Q28: water and lava in the region are counted blocks. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 100)
    public static void relocation_water_and_lava_are_counted(GameTestHelper h) {
        BlockPos c = new BlockPos(2, 2, 2);
        core(h, c, new Region(Shape.BOX, 5, 4, 5, 0, 2, 0)); // x and z 0 to 4, y 2 to 5
        BlockPos water = new BlockPos(0, 4, 0), lava = new BlockPos(4, 4, 4);
        h.startSequence()
                .thenWaitUntil(() -> check(counted(h, c).count() == 2, "the core's 2 blocks: " + counted(h, c).count()))
                .thenExecute(() -> {
                    h.setBlock(water, Blocks.WATER);
                    h.setBlock(lava, Blocks.LAVA);
                    long n = counted(h, c).count(); // before either flows (water waits 5 ticks, lava 30)
                    h.setBlock(water, Blocks.AIR);
                    h.setBlock(lava, Blocks.AIR);
                    check(n == 4, "a water and a lava source count: " + n);
                })
                .thenSucceed();
    }

    /** RL-A9h: a part someone else placed beside the machine, outside the region, holds nothing up; nor does one nobody placed; the owner's own does. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public static void relocation_a_strangers_part_outside_the_region_is_no_problem(GameTestHelper h) {
        BlockPos c = new BlockPos(2, 2, 2), edge = new BlockPos(4, 2, 2), out = new BlockPos(5, 2, 2);
        java.util.UUID owner = java.util.UUID.randomUUID();
        RelocationCoreBlockEntity be = core(h, c, new Region(Shape.BOX, 5, 4, 5, 0, 2, 0));
        be.setOwner(owner);
        for (BlockPos p : new BlockPos[]{new BlockPos(3, 2, 2), edge, out}) {
            h.setBlock(p, ModBlocks.RELOCATION_CONDUIT.get());
            ((com.mrgregles.bsp_core.relocation.machine.PartBlockEntity) h.getBlockEntity(p)).setPlacer(owner);
        }
        java.util.function.Function<Boolean, Runnable> outside = want -> () -> {
            List<RegionCheck.Problem> p = RegionCheck.check(h.getLevel(), h.absolutePos(c));
            check(p.stream().noneMatch(x -> x.kind() == RegionCheck.Kind.WALKING), "the machine is walked");
            check(p.stream().anyMatch(x -> x.kind() == RegionCheck.Kind.PARTS_OUTSIDE) == want, "a part outside counts: " + want + ": " + p);
        };
        h.startSequence()
                .thenWaitUntil(outside.apply(true))
                .thenExecute(() -> ((com.mrgregles.bsp_core.relocation.machine.PartBlockEntity) h.getBlockEntity(out)).setPlacer(java.util.UUID.randomUUID()))
                .thenWaitUntil(outside.apply(false))
                .thenExecute(() -> ((com.mrgregles.bsp_core.relocation.machine.PartBlockEntity) h.getBlockEntity(out)).setPlacer(null))
                .thenWaitUntil(outside.apply(false))
                .thenSucceed();
    }
}
