package com.mrgregles.bsp_core.gametest;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.gametest.RiftPipeGameTests.R;
import com.mrgregles.bsp_core.relocation.Backups;
import com.mrgregles.bsp_core.relocation.BlockMover;
import com.mrgregles.bsp_core.relocation.Box;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.items.IItemHandler;

/**
 * Real-move checks (task RL-5j) for the mods the survey expected to move as they are, against the pack's own jars ({@code -PwithPipes=<the
 * pack's mods folder>}; without it they pass as skipped): energy still flows at the landing through Powah cables, Thermal energy ducts
 * and a Flux Networks plug and point, from a Powah creative cell into a Powah cell; an Industrial Foregoing Black Hole Unit keeps its
 * items. Each first proves the flow before the move.
 */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class RelocationMachineGameTests {
    private static final String EMPTY = "empty";
    private static final String BATCH = "relocation_machines";
    private static final Vec3i EAST = new Vec3i(12, 0, 0);
    private static final BlockPos SOURCE = new BlockPos(2, 2, 3), A = SOURCE.east(), B = SOURCE.east(2), SINK = SOURCE.east(3);

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new GameTestAssertException(what);
        }
    }

    private static int energy(GameTestHelper h, BlockPos rel) {
        BlockEntity be = h.getBlockEntity(rel);
        check(be != null, "a block entity at " + rel);
        return be.getCapability(ForgeCapabilities.ENERGY, Direction.UP).map(e -> e.getEnergyStored()).orElse(-1);
    }

    /** The creative cell feeds the cell four blocks east through whatever stands between; the base is moved; it still does. */
    private static void movesAndStillFeeds(GameTestHelper h) {
        BlockMover[] m = new BlockMover[1];
        int[] at = new int[1];
        h.startSequence()
                .thenWaitUntil(() -> check(energy(h, SINK) > 0, "energy flows before the move"))
                .thenExecute(() -> m[0] = BlockMover.start(h.getLevel(), Box.of(h.getLevel().dimension(), h.absolutePos(new BlockPos(1, 2, 2)),
                        h.absolutePos(new BlockPos(6, 3, 4))), EAST, 16, "gametest", null))
                .thenWaitUntil(() -> {
                    check(m[0].finished(), "still moving");
                    check(m[0].phase() == BlockMover.Phase.DONE && m[0].handlerErrors().isEmpty(), "the move finished: "
                            + (m[0].refusal() != null ? m[0].refusal() : m[0].handlerErrors()));
                })
                .thenExecute(() -> at[0] = energy(h, SINK.offset(EAST)))
                .thenWaitUntil(() -> check(energy(h, SINK.offset(EAST)) > at[0], "energy still flows at the landing: " + at[0] + " then " + energy(h, SINK.offset(EAST))))
                .thenExecute(() -> {
                    h.assertBlockPresent(Blocks.AIR, A);
                    Backups.forget(h.getLevel().getServer(), m[0].id);
                })
                .thenSucceed();
    }

    private static void cells(GameTestHelper h) {
        h.setBlock(SOURCE, RiftPipeGameTests.block("powah:energy_cell_creative"));
        h.setBlock(SINK, RiftPipeGameTests.block("powah:energy_cell_basic"));
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void relocation_powah_cables_keep_feeding(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_powah_cables_keep_feeding", "powah")) {
            return;
        }
        cells(h);
        ServerPlayer p = MockPlayers.serverPlayer(h, GameType.CREATIVE);
        RiftPipeGameTests.placeAs(h, p, "powah:energy_cable_basic", h.absolutePos(A), h.absolutePos(SOURCE));
        RiftPipeGameTests.placeAs(h, p, "powah:energy_cable_basic", h.absolutePos(B), h.absolutePos(A));
        movesAndStillFeeds(h);
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void relocation_thermal_ducts_keep_feeding(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_thermal_ducts_keep_feeding", "thermal_dynamics", "powah")) {
            return;
        }
        cells(h);
        ServerPlayer p = MockPlayers.serverPlayer(h, GameType.CREATIVE);
        RiftPipeGameTests.placeAs(h, p, "thermal:energy_duct", h.absolutePos(A), h.absolutePos(SOURCE));
        RiftPipeGameTests.placeAs(h, p, "thermal:energy_duct", h.absolutePos(B), h.absolutePos(A));
        movesAndStillFeeds(h);
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void relocation_flux_plug_and_point_keep_feeding(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_flux_plug_and_point_keep_feeding", "fluxnetworks", "powah")) {
            return;
        }
        cells(h);
        ServerPlayer p = MockPlayers.serverPlayer(h, GameType.CREATIVE);
        RiftPipeGameTests.placeAs(h, p, "fluxnetworks:flux_plug", h.absolutePos(A), h.absolutePos(SOURCE));
        RiftPipeGameTests.placeAs(h, p, "fluxnetworks:flux_point", h.absolutePos(B), h.absolutePos(SINK));
        Object data = R.callStatic(R.cls("sonar.fluxnetworks.common.connection.FluxNetworkData"), "getInstance");
        Object network = R.call(data, "createNetwork", p, "relocation test", 0xFF8800,
                R.enumValue("sonar.fluxnetworks.api.network.SecurityLevel", "PUBLIC"), "");
        check(network != null, "a Flux network is made");
        check((Boolean) R.call(h.getBlockEntity(A), "connect", network) && (Boolean) R.call(h.getBlockEntity(B), "connect", network), "plug and point join it");
        movesAndStillFeeds(h);
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 900) // the move may wait 600 for its chunks
    public static void relocation_industrial_foregoing_black_hole_keeps_its_items(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_industrial_foregoing_black_hole_keeps_its_items", "industrialforegoing")) {
            return;
        }
        BlockPos unit = new BlockPos(3, 2, 3);
        h.setBlock(unit, RiftPipeGameTests.block("industrialforegoing:simple_black_hole_unit"));
        IItemHandler in = h.getBlockEntity(unit).getCapability(ForgeCapabilities.ITEM_HANDLER, Direction.UP).orElseThrow(IllegalStateException::new);
        int put = 0;
        for (int i = 0; i < 16; i++) {
            ItemStack left = in.insertItem(0, new ItemStack(Items.COBBLESTONE, 64), false);
            put += 64 - left.getCount();
        }
        check(put == 1024, "1024 cobblestone go in: " + put);
        BlockMover m = BlockMover.start(h.getLevel(), Box.of(h.getLevel().dimension(), h.absolutePos(new BlockPos(2, 2, 2)),
                h.absolutePos(new BlockPos(4, 3, 4))), EAST, 16, "gametest", null);
        h.succeedWhen(() -> {
            check(m.finished() && m.phase() == BlockMover.Phase.DONE, "the move finished");
            IItemHandler out = h.getBlockEntity(unit.offset(EAST)).getCapability(ForgeCapabilities.ITEM_HANDLER, Direction.UP).orElseThrow(IllegalStateException::new);
            int n = 0;
            for (int i = 0; i < out.getSlots(); i++) {
                if (out.getStackInSlot(i).is(Items.COBBLESTONE)) {
                    n += out.getStackInSlot(i).getCount();
                }
            }
            check(n == 1024, "the unit at the landing holds the 1024: " + n);
            Backups.forget(h.getLevel().getServer(), m.id);
        });
    }

    // ------------------------------------------------------------------ what is in Thermal's ducts

    private static long inDucts(GameTestHelper h, BlockPos rel, boolean fluid) {
        Object grid = R.call(h.getBlockEntity(rel), "getGrid");
        return grid == null ? -1 : fluid ? (Integer) R.call(grid, "getFluidAmount") : (Long) R.call(grid, "getEnergy");
    }

    /** Four energy ducts in a row (z 3) and four fluid ducts (z 5), filled with odd amounts. */
    private static void filledDucts(GameTestHelper h) {
        ServerPlayer p = MockPlayers.serverPlayer(h, GameType.CREATIVE);
        for (int x = 2; x <= 5; x++) {
            for (int z : new int[] {3, 5}) {
                BlockPos at = new BlockPos(x, 2, z);
                h.setBlock(at.below(), Blocks.STONE);
                RiftPipeGameTests.placeAs(h, p, z == 3 ? "thermal:energy_duct" : "thermal:fluid_duct", h.absolutePos(at),
                        h.absolutePos(x == 2 ? at.below() : at.west()));
            }
        }
    }

    private static void fill(GameTestHelper h) {
        BlockPos e = new BlockPos(2, 2, 3), f = new BlockPos(2, 2, 5);
        check(R.call(h.getBlockEntity(e), "getGrid") == R.call(h.getBlockEntity(e.east(3)), "getGrid"), "the energy ducts are one");
        check(R.call(h.getBlockEntity(f), "getGrid") == R.call(h.getBlockEntity(f.east(3)), "getGrid"), "the fluid ducts are one");
        R.call(R.call(h.getBlockEntity(e), "getGrid"), "setEnergy", 9003L);
        R.call(R.call(h.getBlockEntity(f), "getGrid"), "setFluid", new net.minecraftforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.WATER, 3003));
    }

    private static void holds(GameTestHelper h, Vec3i o, String where) {
        long e = inDucts(h, new BlockPos(2, 2, 3).offset(o), false), f = inDucts(h, new BlockPos(2, 2, 5).offset(o), true);
        check(e == 9003 && f == 3003, "the ducts hold 9003 energy and 3003 mB " + where + ": " + e + " and " + f);
    }

    private static Box ducts(GameTestHelper h, int lastX) {
        return Box.of(h.getLevel().dimension(), h.absolutePos(new BlockPos(1, 1, 1)), h.absolutePos(new BlockPos(lastX, 3, 7)));
    }

    private static com.mrgregles.bsp_core.relocation.Restorer restore(GameTestHelper h, BlockMover m) {
        try {
            return com.mrgregles.bsp_core.relocation.Restorer.start(h.getLevel().getServer(), m.id, 16, "gametest", null);
        } catch (java.io.IOException e) {
            throw new GameTestAssertException("backup unreadable: " + e);
        }
    }

    /** Energy and fluid in Thermal's ducts go along, to the last unit, and come back with a restore. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_thermal_ducts_keep_what_is_in_them(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_thermal_ducts_keep_what_is_in_them", "thermal_dynamics")) {
            return;
        }
        filledDucts(h);
        BlockMover[] m = new BlockMover[1];
        com.mrgregles.bsp_core.relocation.Restorer[] r = new com.mrgregles.bsp_core.relocation.Restorer[1];
        h.startSequence().thenIdle(5)
                .thenExecute(() -> {
                    fill(h);
                    m[0] = BlockMover.start(h.getLevel(), ducts(h, 6), EAST, 16, "gametest", null);
                })
                .thenWaitUntil(() -> check(m[0].finished() && m[0].phase() == BlockMover.Phase.DONE && m[0].handlerErrors().isEmpty(), "the move finished"))
                .thenExecute(() -> holds(h, EAST, "at the landing"))
                .thenIdle(5)
                .thenExecute(() -> {
                    holds(h, EAST, "a little later");
                    r[0] = restore(h, m[0]);
                })
                .thenWaitUntil(() -> check(r[0].finished() && r[0].phase() == com.mrgregles.bsp_core.relocation.Restorer.Phase.DONE, "still restoring"))
                .thenExecute(() -> {
                    holds(h, Vec3i.ZERO, "back home");
                    Backups.forget(h.getLevel().getServer(), m[0].id);
                })
                .thenSucceed();
    }

    /** The move stops partway through building the landing: put back, the ducts hold what they held, no more and no less. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_thermal_ducts_of_a_stopped_move_keep_what_is_in_them(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_thermal_ducts_of_a_stopped_move_keep_what_is_in_them", "thermal_dynamics")) {
            return;
        }
        filledDucts(h);
        BlockMover[] m = new BlockMover[1];
        com.mrgregles.bsp_core.relocation.Restorer[] r = new com.mrgregles.bsp_core.relocation.Restorer[1];
        h.startSequence().thenIdle(5)
                .thenExecute(() -> {
                    fill(h);
                    m[0] = BlockMover.start(h.getLevel(), ducts(h, 6), EAST, 8, "gametest", null);
                    m[0].haltAt(BlockMover.Phase.PLACE, 64, false);
                })
                .thenWaitUntil(() -> check(m[0].halted(), "still moving"))
                .thenExecute(() -> {
                    com.mrgregles.bsp_core.relocation.Freeze.release(m[0].id);
                    Backups.startupCheck(h.getLevel().getServer(), m[0].id::equals);
                    r[0] = restore(h, m[0]);
                })
                .thenWaitUntil(() -> check(r[0].finished() && r[0].phase() == com.mrgregles.bsp_core.relocation.Restorer.Phase.DONE, "still restoring"))
                .thenExecute(() -> {
                    holds(h, Vec3i.ZERO, "back home");
                    Backups.forget(h.getLevel().getServer(), m[0].id);
                })
                .thenSucceed();
    }

    /** Ducts cut by the edge: what goes and what stays each keep their share, and nothing is made or lost. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_thermal_ducts_cut_by_the_edge_share_what_is_in_them(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_thermal_ducts_cut_by_the_edge_share_what_is_in_them", "thermal_dynamics")) {
            return;
        }
        filledDucts(h);
        BlockMover[] m = new BlockMover[1];
        h.startSequence().thenIdle(5)
                .thenExecute(() -> {
                    fill(h);
                    m[0] = BlockMover.start(h.getLevel(), ducts(h, 4), EAST, 16, "gametest", null); // three of four go
                })
                .thenWaitUntil(() -> check(m[0].finished() && m[0].phase() == BlockMover.Phase.DONE && m[0].handlerErrors().isEmpty(), "the move finished"))
                .thenExecute(() -> {
                    for (boolean fluid : new boolean[] {false, true}) {
                        int z = fluid ? 5 : 3, all = fluid ? 3003 : 9003;
                        long gone = inDucts(h, new BlockPos(2, 2, z).offset(EAST), fluid), stayed = inDucts(h, new BlockPos(5, 2, z), fluid);
                        check(gone + stayed == all && Math.abs(gone - all * 3L / 4) <= 3, "three quarters go: " + gone + " and " + stayed + " of " + all);
                    }
                    Backups.forget(h.getLevel().getServer(), m[0].id);
                })
                .thenSucceed();
    }
}
