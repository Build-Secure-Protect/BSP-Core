package com.mrgregles.bsp_core.gametest;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.gametest.RiftPipeGameTests.R;
import com.mrgregles.bsp_core.relocation.Backups;
import com.mrgregles.bsp_core.relocation.BlockMover;
import com.mrgregles.bsp_core.relocation.Box;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * GameTests for Ender IO in a base move (task RL-5e, {@code EnderIoHandler}), against the pack's Ender IO ({@code -PwithPipes=<the
 * pack's mods folder>}; without it they pass as skipped): two energy conduits moved away from a third that stays: the two form their
 * graph at the landing and the one left behind is alone (no graph node left at the old place); a named travel anchor keeps its name at
 * the landing and the old place is no travel target any more.
 */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class RelocationEnderIoGameTests {
    private static final String EMPTY = "empty";
    private static final String BATCH = "relocation_enderio";
    private static final Vec3i EAST = new Vec3i(12, 0, 0);

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new GameTestAssertException(what);
        }
    }

    private static BlockMover move(GameTestHelper h, BlockPos min, BlockPos max) {
        return BlockMover.start(h.getLevel(), Box.of(h.getLevel().dimension(), h.absolutePos(min), h.absolutePos(max)), EAST, 16, "gametest", null);
    }

    private static void moved(BlockMover m) {
        check(m != null && m.finished(), "still moving");
        check(m.phase() == BlockMover.Phase.DONE && m.handlerErrors().isEmpty(), "the move finished: " + (m.refusal() != null ? m.refusal() : m.handlerErrors()));
    }

    /** How many conduit nodes are in the graph of the conduit at {@code rel}. */
    private static int graph(GameTestHelper h, BlockPos rel) {
        BlockEntity be = h.getBlockEntity(rel);
        check(be != null, "a conduit at " + rel);
        Object bundle = R.call(be, "getBundle");
        Object type = ((List<?>) R.call(bundle, "getTypes")).get(0);
        Object graph = R.call(R.call(bundle, "getNodeFor", type), "getGraph");
        return graph == null ? 0 : ((Collection<?>) R.call(graph, "getObjects")).size();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_ender_io_conduits_leave_no_ghosts(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_ender_io_conduits_leave_no_ghosts", "enderio")) {
            return;
        }
        for (int x = 1; x <= 5; x++) {
            h.setBlock(new BlockPos(x, 1, 3), Blocks.STONE);
        }
        ServerPlayer p = MockPlayers.serverPlayer(h, GameType.CREATIVE);
        BlockPos a = new BlockPos(2, 2, 3), b = a.east(), c = a.east(2);
        for (BlockPos q : new BlockPos[] {a, b, c}) {
            RiftPipeGameTests.placeAs(h, p, "enderio:energy_conduit", h.absolutePos(q), h.absolutePos(q.below()));
        }
        BlockMover[] m = new BlockMover[1];
        h.startSequence()
                .thenWaitUntil(() -> check(graph(h, a) == 3, "the three conduits join: " + graph(h, a)))
                .thenExecute(() -> m[0] = move(h, new BlockPos(1, 2, 2), new BlockPos(3, 3, 4))) // a and b go, c stays
                .thenWaitUntil(() -> moved(m[0]))
                .thenWaitUntil(() -> {
                    check(graph(h, a.offset(EAST)) == 2 && graph(h, b.offset(EAST)) == 2, "the two moved conduits join at the landing: " + graph(h, a.offset(EAST)));
                    check(graph(h, c) == 1, "the conduit left behind is alone, not joined to the old place: " + graph(h, c));
                })
                .thenExecute(() -> {
                    h.assertBlockPresent(Blocks.AIR, a);
                    Backups.forget(h.getLevel().getServer(), m[0].id);
                })
                .thenSucceed();
    }

    private static Optional<?> target(GameTestHelper h, BlockPos abs) {
        Object data = R.callStatic(R.cls("com.enderio.base.common.travel.TravelSavedData"), "getTravelData", h.getLevel());
        return (Optional<?>) R.call(data, "getTravelTarget", abs);
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public static void relocation_ender_io_travel_anchor_keeps_its_name(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_ender_io_travel_anchor_keeps_its_name", "enderio")) {
            return;
        }
        BlockPos anchor = new BlockPos(3, 2, 3);
        h.setBlock(anchor, RiftPipeGameTests.block("enderio:travel_anchor"));
        R.call(h.getBlockEntity(anchor), "setName", "Home");
        check(target(h, h.absolutePos(anchor)).map(t -> "Home".equals(R.call(t, "getName"))).orElse(false), "the anchor is a travel target named Home");
        BlockMover m = move(h, new BlockPos(2, 1, 2), new BlockPos(4, 3, 4));
        h.succeedWhen(() -> {
            moved(m);
            Optional<?> there = target(h, h.absolutePos(anchor.offset(EAST)));
            check(there.map(t -> "Home".equals(R.call(t, "getName"))).orElse(false), "the landing's anchor is the travel target named Home");
            check(target(h, h.absolutePos(anchor)).isEmpty(), "the old place is no travel target any more");
            Backups.forget(h.getLevel().getServer(), m.id);
        });
    }

    /**
     * RL-A5: a lit powered light (hung on an Integrated Dynamics battery, which feeds it) with its light nodes spread round it, moved and restored exactly: the
     * nodes name their light by position, so they follow it (the sweep leaves the lights out: a node with no light crashed a test
     * server). Both places walled; nothing may throw as the nodes land.
     */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 600)
    public static void relocation_ender_io_lit_light_and_its_nodes_move_exactly(GameTestHelper h) {
        relocation_ender_io_lit_light_and_its_nodes_move_exactly(h, null);
    }

    /** RL-A7e: the same, the move stopped (once placed) and restored. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 800)
    public static void relocation_ender_io_lit_light_and_its_nodes_stopped_once_placed(GameTestHelper h) {
        relocation_ender_io_lit_light_and_its_nodes_move_exactly(h, ExactMoves.Stop.ONCE_PLACED);
    }

    private static void relocation_ender_io_lit_light_and_its_nodes_move_exactly(GameTestHelper h, @javax.annotation.Nullable ExactMoves.Stop stop) {
        if (RiftPipeGameTests.skipped(h, "relocation_ender_io_lit_light_and_its_nodes_move_exactly", "enderio", "integrateddynamics")) {
            return;
        }
        for (int x = 0; x <= 23; x++) {
            for (int z = 0; z <= 23; z++) {
                h.setBlock(new BlockPos(x, 9, z), Blocks.BARRIER);
            }
        }
        Box base = Box.of(h.getLevel().dimension(), h.absolutePos(new BlockPos(1, 1, 1)), h.absolutePos(new BlockPos(9, 6, 9)));
        ExactMoves.Plan plan = ExactMoves.plan(h.getLevel(), base, EAST);
        for (int x = 1; x <= 9; x++) {
            for (int z = 1; z <= 9; z++) {
                h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
            }
        }
        BlockPos light = new BlockPos(5, 3, 5), cell = light.south(); // on the cell's side, as a player hangs it on a wall
        h.setBlock(cell, RiftPipeGameTests.block("integrateddynamics:energy_battery")); // a full block that gives energy; not a relocation energy cell: that one feeds only its core (RL-A9h, Q-F)
        h.runAfterDelay(3, () -> { // it takes energy from its first tick on
            var energy = h.getBlockEntity(cell).getCapability(net.minecraftforge.common.capabilities.ForgeCapabilities.ENERGY, net.minecraft.core.Direction.SOUTH)
                    .orElseThrow(() -> new GameTestAssertException("the energy cell takes energy"));
            for (int i = 0; i < 100; i++) {
                energy.receiveEnergy(100_000, false);
            }
            check(energy.getEnergyStored() > 0, "the energy cell is charged");
        });
        RiftPipeGameTests.placeAs(h, MockPlayers.serverPlayer(h, GameType.CREATIVE), "enderio:powered_light", h.absolutePos(light), h.absolutePos(cell));
        check(h.getBlockState(light).is(RiftPipeGameTests.block("enderio:powered_light")), "the light hangs on the cell: " + h.getBlockState(light));
        ExactMoves.moveOrStop(h, plan, stop, 40, () -> {
            int nodes = nodes(h, BlockPos.ZERO);
            check(nodes > 0, "the light is lit and has spread its nodes before the move: " + nodes + " (" + h.getBlockState(light)
                    + ", active " + R.get(h.getBlockEntity(light), "active") + ")");
        }, 0, m -> check(nodes(h, new BlockPos(EAST.getX(), 0, 0)) > 0 && nodes(h, BlockPos.ZERO) == 0,
                "the nodes stand at the landing, none at the old place"));
    }

    /** RL-A9f (review A1.6): light nodes standing alone in their 16-block section (which then counts as only air) are taken with the box. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 40)
    public static void relocation_ender_io_light_nodes_alone_in_their_section_are_taken(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_ender_io_light_nodes_alone_in_their_section_are_taken", "enderio")) {
            return;
        }
        BlockPos at = new BlockPos(h.absolutePos(new BlockPos(8, 0, 8)).getX(), 200, h.absolutePos(new BlockPos(8, 0, 8)).getZ()); // nothing else up here
        var chunk = h.getLevel().getChunkAt(at);
        var section = chunk.getSection(chunk.getSectionIndex(at.getY()));
        check(section.hasOnlyAir(), "nothing else stands in the section");
        var node = RiftPipeGameTests.block("enderio:light_node").defaultBlockState();
        section.setBlockState(at.getX() & 15, at.getY() & 15, at.getZ() & 15, node);
        try {
            check(section.hasOnlyAir(), "a section of a light node still counts as only air");
            var c = com.mrgregles.bsp_core.relocation.Capture.take(h.getLevel(), Box.of(h.getLevel().dimension(), at.offset(-1, -1, -1), at.offset(1, 1, 1)));
            check(c.state(13) == node, "the node in the middle is taken: " + c.state(13));
        } finally {
            chunk.removeBlockEntity(at);
            section.setBlockState(at.getX() & 15, at.getY() & 15, at.getZ() & 15, Blocks.AIR.defaultBlockState());
        }
        h.succeed();
    }

    /** Light nodes in the base's box, moved by {@code by}. */
    private static int nodes(GameTestHelper h, BlockPos by) {
        int n = 0;
        net.minecraft.world.level.block.Block node = RiftPipeGameTests.block("enderio:light_node");
        for (BlockPos p : BlockPos.betweenClosed(new BlockPos(1, 2, 1).offset(by), new BlockPos(9, 6, 9).offset(by))) {
            n += h.getBlockState(p).is(node) ? 1 : 0;
        }
        return n;
    }
}
