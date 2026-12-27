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
import net.minecraft.world.level.BlockGetter;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.Optional;

/**
 * GameTests for the last mods checked by a real move (task RL-5l3), against the pack's own mods
 * ({@code -PwithPipes=<the pack's mods folder>}; without it they pass as skipped): an Integrated Dynamics cable network, an Extreme
 * Reactors reactor and a Create Crafts &amp; Additions modular accumulator are whole at the landing.
 */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class RelocationRestGameTests {
    private static final String EMPTY = "empty";
    private static final String BATCH = "relocation_rest";
    private static final Vec3i EAST = new Vec3i(12, 0, 0);

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new GameTestAssertException(what);
        }
    }

    private static BlockMover move(GameTestHelper h, BlockPos min, BlockPos max) {
        return BlockMover.start(h.getLevel(), Box.of(h.getLevel().dimension(), h.absolutePos(min), h.absolutePos(max)), EAST, 32, "gametest", null);
    }

    private static void done(BlockMover m) {
        check(m.finished() && m.phase() == BlockMover.Phase.DONE && m.handlerErrors().isEmpty(), "the move finished: " + m.handlerErrors());
    }

    private static net.minecraft.server.level.ServerPlayer player;

    /** Placed as a creative player would, against the block below it. */
    private static void place(GameTestHelper h, BlockPos rel, String id) {
        if (player == null || player.level() != h.getLevel()) {
            player = MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.CREATIVE);
        }
        RiftPipeGameTests.placeAs(h, player, id, h.absolutePos(rel), h.absolutePos(rel.below()));
    }

    /**
     * Both parts name the same controller, one of the two, which is 2 high (read from their saved data: the accumulator's class
     * cannot be reflected on without ComputerCraft).
     */
    private static void accumulator(GameTestHelper h, BlockPos low, BlockPos high, String where) {
        var lowBe = h.getBlockEntity(low);
        var highBe = h.getBlockEntity(high);
        check(lowBe != null && highBe != null, "both accumulator parts stand " + where + ": " + h.getLevel().getBlockState(h.absolutePos(low)) + " / " + h.getLevel().getBlockState(h.absolutePos(high)));
        net.minecraft.nbt.CompoundTag a = lowBe.saveWithoutMetadata(), b = highBe.saveWithoutMetadata();
        BlockPos ca = a.contains("Controller") ? net.minecraft.nbt.NbtUtils.readBlockPos(a.getCompound("Controller")) : h.absolutePos(low);
        BlockPos cb = b.contains("Controller") ? net.minecraft.nbt.NbtUtils.readBlockPos(b.getCompound("Controller")) : h.absolutePos(high);
        check(ca.equals(cb) && (ca.equals(h.absolutePos(low)) || ca.equals(h.absolutePos(high))), "both parts name one controller " + where + ": " + ca + " / " + cb);
        net.minecraft.nbt.CompoundTag c = ca.equals(h.absolutePos(low)) ? a : b;
        check(c.getInt("Height") == 2, "the accumulator is 2 high " + where + ": " + c);
    }

    private static Object idNetwork(GameTestHelper h, BlockPos rel) {
        for (Direction side : Direction.values()) {
            LazyOptional<?> n = (LazyOptional<?>) R.callStatic(R.cls("org.cyclops.integrateddynamics.core.helper.NetworkHelpers"), "getNetwork",
                    (BlockGetter) h.getLevel(), h.absolutePos(rel), side);
            Object net = n.resolve().orElse(null);
            if (net != null) {
                return net;
            }
        }
        return null;
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_integrated_dynamics_network_rejoins(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_integrated_dynamics_network_rejoins", "integrateddynamics")) {
            return;
        }
        BlockPos a = new BlockPos(2, 2, 3), b = new BlockPos(3, 2, 3), store = new BlockPos(4, 2, 3);
        h.setBlock(a, RiftPipeGameTests.block("integrateddynamics:cable"));
        h.setBlock(b, RiftPipeGameTests.block("integrateddynamics:cable"));
        h.setBlock(store, RiftPipeGameTests.block("integrateddynamics:variablestore"));
        BlockMover[] m = new BlockMover[1];
        h.startSequence()
                .thenWaitUntil(() -> check(idNetwork(h, a) != null && idNetwork(h, a) == idNetwork(h, store), "one network before the move: " + h.getLevel().getBlockState(h.absolutePos(a)) + " " + idNetwork(h, a) + " / "
                        + h.getLevel().getBlockState(h.absolutePos(store)) + " " + idNetwork(h, store)))
                .thenExecute(() -> m[0] = move(h, new BlockPos(2, 2, 2), new BlockPos(4, 3, 4)))
                .thenWaitUntil(() -> done(m[0]))
                .thenWaitUntil(() -> {
                    Object na = idNetwork(h, a.offset(EAST)), ns = idNetwork(h, store.offset(EAST));
                    check(na != null && na == ns && na == idNetwork(h, b.offset(EAST)), "one network at the landing: " + na + " / " + ns);
                })
                .thenExecute(() -> Backups.forget(h.getLevel().getServer(), m[0].id))
                .thenSucceed();
    }

    private static boolean reactorAssembled(GameTestHelper h, BlockPos rel) {
        Optional<?> c = (Optional<?>) R.call(h.getBlockEntity(rel), "getMultiblockController");
        return c.isPresent() && Boolean.TRUE.equals(R.call(c.get(), "isAssembled"));
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_extreme_reactor_stays_assembled(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_extreme_reactor_stays_assembled", "bigreactors")) {
            return;
        }
        BlockPos controller = new BlockPos(3, 3, 2);
        for (int x = 2; x <= 4; x++) {
            for (int y = 2; y <= 4; y++) {
                for (int z = 2; z <= 4; z++) {
                    BlockPos p = new BlockPos(x, y, z);
                    String id = x == 3 && z == 3 && y == 3 ? "bigreactors:basic_reactorfuelrod"
                            : x == 3 && z == 3 && y == 4 ? "bigreactors:basic_reactorcontrolrod"
                            : p.equals(controller) ? "bigreactors:basic_reactorcontroller"
                            : p.equals(new BlockPos(3, 3, 4)) ? "bigreactors:basic_reactorpowertapfe_passive"
                            : "bigreactors:basic_reactorcasing";
                    place(h, p, id);
                }
            }
        }
        BlockMover[] m = new BlockMover[1];
        h.startSequence()
                .thenWaitUntil(() -> check(reactorAssembled(h, controller), "the reactor assembles"))
                .thenExecute(() -> m[0] = move(h, new BlockPos(1, 1, 1), new BlockPos(5, 5, 5)))
                .thenWaitUntil(() -> done(m[0]))
                .thenWaitUntil(() -> check(reactorAssembled(h, controller.offset(EAST)), "the reactor is assembled at the landing"))
                .thenExecute(() -> Backups.forget(h.getLevel().getServer(), m[0].id))
                .thenSucceed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_modular_accumulator_stays_whole(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_modular_accumulator_stays_whole", "createaddition")) {
            return;
        }
        BlockPos low = new BlockPos(3, 2, 3), high = low.above();
        h.setBlock(low, RiftPipeGameTests.block("createaddition:modular_accumulator"));
        h.setBlock(high, RiftPipeGameTests.block("createaddition:modular_accumulator"));
        BlockMover[] m = new BlockMover[1];
        h.startSequence()
                .thenWaitUntil(() -> accumulator(h, low, high, "before the move"))
                .thenExecute(() -> m[0] = move(h, new BlockPos(2, 2, 2), new BlockPos(4, 3, 4)))
                .thenWaitUntil(() -> done(m[0]))
                .thenIdle(5)
                .thenExecute(() -> {
                    accumulator(h, low.offset(EAST), high.offset(EAST), "at the landing");
                    Backups.forget(h.getLevel().getServer(), m[0].id);
                })
                .thenSucceed();
    }
}
