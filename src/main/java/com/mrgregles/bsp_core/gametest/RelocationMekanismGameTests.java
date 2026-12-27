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
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/**
 * GameTests for Mekanism in a base move (task RL-5c). Mekanism is loaded in every dev run; without it they pass as skipped. A formed
 * Dynamic Tank arrives formed with its water; universal cables form their network again at the landing; a Digital Miner's bounding
 * blocks know their miner at the landing.
 */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class RelocationMekanismGameTests {
    private static final String EMPTY = "empty";
    private static final String BATCH = "relocation_mekanism";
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

    private static int water(GameTestHelper h, BlockPos rel) {
        BlockEntity be = h.getBlockEntity(rel);
        check(be != null, "a block entity at " + rel);
        IFluidHandler t = be.getCapability(ForgeCapabilities.FLUID_HANDLER, Direction.NORTH).orElse(null);
        if (t == null) {
            return -1;
        }
        int n = 0;
        for (int i = 0; i < t.getTanks(); i++) {
            if (t.getFluidInTank(i).getFluid().isSame(Fluids.WATER)) {
                n += t.getFluidInTank(i).getAmount();
            }
        }
        return n;
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_mekanism_dynamic_tank_arrives_formed_with_its_water(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_mekanism_dynamic_tank_arrives_formed_with_its_water", "mekanism")) {
            return;
        }
        BlockPos o = new BlockPos(2, 2, 2), valve = o.offset(1, 1, 0); // the middle of the north face
        for (int x = 0; x < 3; x++) {
            for (int y = 0; y < 3; y++) {
                for (int z = 0; z < 3; z++) {
                    if (x == 1 && y == 1 && z == 1) {
                        continue;
                    }
                    BlockPos p = o.offset(x, y, z);
                    h.setBlock(p, RiftPipeGameTests.block(p.equals(valve) ? "mekanism:dynamic_valve" : "mekanism:dynamic_tank"));
                }
            }
        }
        BlockMover[] m = new BlockMover[1];
        Object[] cacheId = new Object[1];
        h.startSequence()
                .thenWaitUntil(() -> check(water(h, valve) >= 0 && (Boolean) R.call(R.call(h.getBlockEntity(valve), "getMultiblock"), "isFormed"), "the tank forms"))
                .thenExecute(() -> {
                    IFluidHandler t = h.getBlockEntity(valve).getCapability(ForgeCapabilities.FLUID_HANDLER, Direction.NORTH).orElseThrow(IllegalStateException::new);
                    check(t.fill(new FluidStack(Fluids.WATER, 10_000), IFluidHandler.FluidAction.EXECUTE) == 10_000, "10 buckets go in");
                })
                .thenExecute(() -> { // in the same tick: the handler saves what the tank holds before the move takes it apart
                    cacheId[0] = R.call(h.getBlockEntity(valve), "getCacheID");
                    m[0] = move(h, new BlockPos(1, 1, 1), new BlockPos(5, 5, 5));
                })
                .thenWaitUntil(() -> moved(m[0]))
                .thenWaitUntil(() -> check(water(h, valve.offset(EAST)) == 10_000, "the tank at the landing is formed with 10 buckets: " + water(h, valve.offset(EAST))
                        + " (formed " + R.call(R.call(h.getBlockEntity(valve.offset(EAST)), "getMultiblock"), "isFormed") + ", cache id "
                        + R.call(h.getBlockEntity(valve.offset(EAST)), "getCacheID") + ", before " + cacheId[0] + ")"))
                .thenIdle(40)
                .thenExecute(() -> {
                    check(water(h, valve.offset(EAST)) == 10_000, "and keeps them: " + water(h, valve.offset(EAST)));
                    h.assertBlockPresent(Blocks.AIR, valve);
                    Backups.forget(h.getLevel().getServer(), m[0].id);
                })
                .thenSucceed();
    }

    @org.jetbrains.annotations.Nullable
    private static Object network(GameTestHelper h, BlockPos rel) {
        BlockEntity be = h.getBlockEntity(rel);
        check(be != null, "a cable at " + rel);
        return R.call(R.call(be, "getTransmitter"), "getTransmitterNetwork");
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_mekanism_cables_form_their_network(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_mekanism_cables_form_their_network", "mekanism")) {
            return;
        }
        BlockPos[] cables = {new BlockPos(2, 2, 3), new BlockPos(3, 2, 3), new BlockPos(4, 2, 3)};
        for (BlockPos c : cables) {
            h.setBlock(c, RiftPipeGameTests.block("mekanism:basic_universal_cable"));
        }
        BlockMover[] m = new BlockMover[1];
        h.startSequence()
                .thenWaitUntil(() -> {
                    Object net = network(h, cables[0]);
                    check(net != null && (Integer) R.call(net, "transmittersSize") == 3, "the three cables form one network");
                })
                .thenExecute(() -> m[0] = move(h, new BlockPos(1, 1, 2), new BlockPos(5, 3, 4)))
                .thenWaitUntil(() -> moved(m[0]))
                .thenWaitUntil(() -> {
                    Object net = network(h, cables[0].offset(EAST));
                    check(net != null && (Integer) R.call(net, "transmittersSize") == 3, "the cables at the landing form one network of three: "
                            + (net == null ? "none" : R.call(net, "transmittersSize")));
                    for (BlockPos c : cables) {
                        check(network(h, c.offset(EAST)) == net, "every cable is in it");
                    }
                })
                .thenExecute(() -> Backups.forget(h.getLevel().getServer(), m[0].id))
                .thenSucceed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 300)
    public static void relocation_mekanism_bounding_blocks_know_their_machine(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_mekanism_bounding_blocks_know_their_machine", "mekanism")) {
            return;
        }
        for (int x = 1; x <= 7; x++) {
            for (int z = 1; z <= 7; z++) {
                h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
            }
        }
        BlockPos miner = new BlockPos(4, 2, 4);
        h.setBlock(miner, RiftPipeGameTests.block("mekanism:digital_miner"));
        // Mekanism makes the bounding blocks in setPlacedBy, which also looks the placer up in a profile cache the test server lacks
        Object bounds = R.callStatic(R.cls("mekanism.common.block.attribute.Attribute"), "get", h.getBlockState(miner).getBlock(),
                R.cls("mekanism.common.block.attribute.AttributeHasBounding"));
        R.call(bounds, "placeBoundingBlocks", h.getLevel(), h.absolutePos(miner), h.getBlockState(miner));
        List<BlockPos> bounding = new ArrayList<>();
        for (int x = 2; x <= 6; x++) {
            for (int y = 2; y <= 5; y++) {
                for (int z = 2; z <= 6; z++) {
                    BlockEntity be = h.getBlockEntity(new BlockPos(x, y, z));
                    if (be != null && be.getClass().getSimpleName().contains("Bounding")) {
                        bounding.add(new BlockPos(x, y, z));
                    }
                }
            }
        }
        check(h.getBlockEntity(miner) != null && !bounding.isEmpty(), "a Digital Miner with its bounding blocks: " + bounding.size());
        BlockMover m = move(h, new BlockPos(1, 2, 1), new BlockPos(7, 6, 7));
        h.succeedWhen(() -> {
            moved(m);
            BlockEntity main = h.getBlockEntity(miner.offset(EAST));
            check(main != null, "the miner arrived");
            for (BlockPos b : bounding) {
                Object tile = R.call(h.getBlockEntity(b.offset(EAST)), "getMainTile");
                check(tile == main, "the bounding block at " + b.offset(EAST) + " knows the miner at the landing, not " + R.call(h.getBlockEntity(b.offset(EAST)), "getMainPos"));
            }
            Backups.forget(h.getLevel().getServer(), m.id);
        });
    }
}
