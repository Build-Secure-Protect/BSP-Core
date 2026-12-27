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
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * GameTests for XNet in a base move (task RL-5g, {@code XNetHandler}), against the pack's XNet ({@code -PwithPipes=<the pack's mods
 * folder>}; without it they pass as skipped): a controller with an item channel taking cobblestone from one chest into another through
 * two connectors, moved whole, still moves cobblestone at the landing; a wireless router refuses the move.
 */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class RelocationXNetGameTests {
    private static final String EMPTY = "empty";
    private static final String BATCH = "relocation_xnet";
    private static final Vec3i EAST = new Vec3i(12, 0, 0);

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new GameTestAssertException(what);
        }
    }

    private static int cobble(GameTestHelper h, BlockPos rel) {
        Container c = (Container) h.getBlockEntity(rel);
        int n = 0;
        for (int i = 0; i < c.getContainerSize(); i++) {
            if (c.getItem(i).is(Items.COBBLESTONE)) {
                n += c.getItem(i).getCount();
            }
        }
        return n;
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_xnet_channel_still_moves_items(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_xnet_channel_still_moves_items", "xnet")) {
            return;
        }
        ServerPlayer p = MockPlayers.serverPlayer(h, GameType.CREATIVE);
        BlockPos chestA = new BlockPos(2, 2, 3), connector = chestA.east(), chestB = connector.south(), controller = connector.east();
        h.setBlock(chestA, Blocks.CHEST);
        h.setBlock(chestB, Blocks.CHEST);
        ((Container) h.getBlockEntity(chestA)).setItem(0, new ItemStack(Items.COBBLESTONE, 16));
        RiftPipeGameTests.placeAs(h, p, "xnet:connector_red", h.absolutePos(connector), h.absolutePos(chestA));
        RiftPipeGameTests.placeAs(h, p, "xnet:controller", h.absolutePos(controller), h.absolutePos(connector));
        BlockEntity c = h.getBlockEntity(controller);
        c.getCapability(ForgeCapabilities.ENERGY, null).ifPresent(e -> e.receiveEnergy(Integer.MAX_VALUE, false));
        R.call(c, "createChannel", 0, "xnet.item");
        RiftPipeGameTests.xnetConnector(c, h.absolutePos(chestA), Direction.EAST, true);
        RiftPipeGameTests.xnetConnector(c, h.absolutePos(chestB), Direction.NORTH, false);
        R.call(c, "markAsDirty");
        BlockMover[] m = new BlockMover[1];
        int[] had = new int[1];
        h.startSequence()
                .thenWaitUntil(() -> check(cobble(h, chestA) == 0 && cobble(h, chestB) == 16, "the channel moves the 16 cobblestone: " + cobble(h, chestB)))
                .thenExecute(() -> m[0] = BlockMover.start(h.getLevel(), Box.of(h.getLevel().dimension(), h.absolutePos(new BlockPos(1, 2, 2)),
                        h.absolutePos(new BlockPos(5, 3, 5))), EAST, 16, "gametest", null))
                .thenWaitUntil(() -> {
                    check(m[0].finished(), "still moving");
                    check(m[0].phase() == BlockMover.Phase.DONE && m[0].handlerErrors().isEmpty(), "the move finished: " + m[0].handlerErrors());
                })
                .thenExecute(() -> {
                    had[0] = cobble(h, chestB.offset(EAST));
                    ((Container) h.getBlockEntity(chestA.offset(EAST))).setItem(0, new ItemStack(Items.COBBLESTONE, 8));
                })
                .thenWaitUntil(() -> check(cobble(h, chestB.offset(EAST)) == had[0] + 8 && cobble(h, chestA.offset(EAST)) == 0,
                        "the channel at the landing moves the 8 more: " + cobble(h, chestB.offset(EAST)) + " of " + (had[0] + 8)))
                .thenExecute(() -> {
                    h.assertBlockPresent(Blocks.AIR, connector);
                    Backups.forget(h.getLevel().getServer(), m[0].id);
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 100)
    public static void relocation_xnet_refuses_a_wireless_router(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_xnet_refuses_a_wireless_router", "xnet")) {
            return;
        }
        h.setBlock(new BlockPos(3, 2, 3), RiftPipeGameTests.block("xnet:wireless_router"));
        String why = BlockMover.refusal(h.getLevel(), Box.of(h.getLevel().dimension(), h.absolutePos(new BlockPos(2, 1, 2)),
                h.absolutePos(new BlockPos(4, 3, 4))), EAST);
        check(why != null && why.contains("Wireless Router"), "a wireless router refuses the move: " + why);
        h.succeed();
    }
}
