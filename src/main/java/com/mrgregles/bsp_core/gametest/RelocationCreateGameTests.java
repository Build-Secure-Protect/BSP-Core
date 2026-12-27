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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * GameTests for Create in a base move (task RL-5b, {@code CreateHandler}), against the pack's own Create ({@code -PwithPipes=<the
 * pack's mods folder>}; without it they pass as skipped): a two-block fluid tank arrives formed with its water; a creative motor's
 * shaft line keeps turning at the landing; a train track in the box refuses the move.
 */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class RelocationCreateGameTests {
    private static final String EMPTY = "empty";
    private static final String BATCH = "relocation_create";
    private static final Vec3i EAST = new Vec3i(12, 0, 0);

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new GameTestAssertException(what);
        }
    }

    private static BlockMover move(GameTestHelper h, BlockPos min, BlockPos max) {
        return BlockMover.start(h.getLevel(), Box.of(h.getLevel().dimension(), h.absolutePos(min), h.absolutePos(max)), EAST, 8, "gametest", null);
    }

    private static void moved(BlockMover m) {
        check(m != null && m.finished(), "still moving");
        check(m.phase() == BlockMover.Phase.DONE && m.handlerErrors().isEmpty(), "the move finished: " + (m.refusal() != null ? m.refusal() : m.handlerErrors()));
    }

    private static IFluidHandler tank(GameTestHelper h, BlockPos rel) {
        BlockEntity be = h.getBlockEntity(rel);
        check(be != null, "a tank at " + rel);
        return be.getCapability(ForgeCapabilities.FLUID_HANDLER).orElseThrow(() -> new GameTestAssertException("no fluid handler at " + rel));
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_create_tank_arrives_formed_with_its_fluid(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_create_tank_arrives_formed_with_its_fluid", "create")) {
            return;
        }
        BlockPos low = new BlockPos(3, 2, 3), high = low.above();
        h.setBlock(low, RiftPipeGameTests.block("create:fluid_tank"));
        h.setBlock(high, RiftPipeGameTests.block("create:fluid_tank"));
        BlockMover[] m = new BlockMover[1];
        int[] capacity = new int[1];
        h.startSequence()
                .thenWaitUntil(() -> check(tank(h, high).getTankCapacity(0) > tank(h, low).getTankCapacity(0) / 2 && tank(h, low).getTankCapacity(0) >= 16_000,
                        "the two tanks join: capacity " + tank(h, low).getTankCapacity(0)))
                .thenExecute(() -> {
                    capacity[0] = tank(h, low).getTankCapacity(0);
                    check(tank(h, low).fill(new FluidStack(Fluids.WATER, 8_000), IFluidHandler.FluidAction.EXECUTE) == 8_000, "8 buckets go in");
                    m[0] = move(h, new BlockPos(2, 1, 2), new BlockPos(4, 4, 4));
                })
                .thenWaitUntil(() -> moved(m[0]))
                .thenIdle(60) // past a tick of the tanks at the landing, where a tank that thinks it moved takes itself apart
                .thenExecute(() -> {
                    for (BlockPos rel : new BlockPos[] {low.offset(EAST), high.offset(EAST)}) {
                        IFluidHandler t = tank(h, rel);
                        check(t.getTankCapacity(0) == capacity[0], "the tank at the landing is whole: capacity " + t.getTankCapacity(0) + ", was " + capacity[0]);
                        check(t.getFluidInTank(0).getAmount() == 8_000 && t.getFluidInTank(0).getFluid().isSame(Fluids.WATER),
                                "and holds the 8 buckets: " + t.getFluidInTank(0).getAmount());
                    }
                    h.assertBlockPresent(Blocks.AIR, low);
                    Backups.forget(h.getLevel().getServer(), m[0].id);
                })
                .thenSucceed();
    }

    private static float speed(GameTestHelper h, BlockPos rel) {
        BlockEntity be = h.getBlockEntity(rel);
        check(be != null, "a kinetic block at " + rel);
        return (Float) R.call(be, "getSpeed");
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_create_shafts_keep_turning(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_create_shafts_keep_turning", "create")) {
            return;
        }
        BlockPos motor = new BlockPos(2, 2, 3), a = motor.east(), b = motor.east(2);
        BlockState m0 = RiftPipeGameTests.block("create:creative_motor").defaultBlockState();
        h.setBlock(motor, m0.hasProperty(BlockStateProperties.FACING) ? m0.setValue(BlockStateProperties.FACING, Direction.EAST) : m0);
        BlockState shaft = RiftPipeGameTests.block("create:shaft").defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.X);
        h.setBlock(a, shaft);
        h.setBlock(b, shaft);
        BlockMover[] m = new BlockMover[1];
        float[] before = new float[1];
        h.startSequence()
                .thenWaitUntil(() -> check(speed(h, b) != 0, "the shafts turn"))
                .thenExecute(() -> {
                    before[0] = speed(h, b);
                    m[0] = move(h, new BlockPos(1, 1, 2), new BlockPos(5, 3, 4));
                })
                .thenWaitUntil(() -> moved(m[0]))
                .thenIdle(100) // past Create's own check of where each block's rotation comes from (every 60 ticks by default)
                .thenExecute(() -> {
                    check(speed(h, a.offset(EAST)) == before[0] && speed(h, b.offset(EAST)) == before[0],
                            "the shafts at the landing still turn at " + before[0] + ": " + speed(h, a.offset(EAST)) + ", " + speed(h, b.offset(EAST)));
                    Backups.forget(h.getLevel().getServer(), m[0].id);
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 100)
    public static void relocation_create_refuses_trains(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_create_refuses_trains", "create")) {
            return;
        }
        h.setBlock(new BlockPos(3, 2, 3), RiftPipeGameTests.block("create:track"));
        String why = BlockMover.refusal(h.getLevel(), Box.of(h.getLevel().dimension(), h.absolutePos(new BlockPos(2, 1, 2)),
                h.absolutePos(new BlockPos(4, 3, 4))), EAST);
        check(why != null && why.contains("trains or logistics"), "a train track refuses the move: " + why);
        h.succeed();
    }
}
