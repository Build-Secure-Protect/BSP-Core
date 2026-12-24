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
 * GameTests for storage controllers in a base move (task RL-5f), against the pack's Sophisticated Storage and Functional Storage
 * ({@code -PwithStorage=<the pack's mods folder>}; without it they pass as skipped): a controller and its storage moved together, the
 * controller at the landing still reaches the storage's items, and what goes in through it lands in that storage.
 */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class RelocationStorageGameTests {
    private static final String EMPTY = "empty";
    private static final String BATCH = "relocation_storage";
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

    private static IItemHandler items(GameTestHelper h, BlockPos rel) {
        BlockEntity be = h.getBlockEntity(rel);
        check(be != null, "a block entity at " + rel);
        return be.getCapability(ForgeCapabilities.ITEM_HANDLER, Direction.UP).orElseThrow(() -> new GameTestAssertException("no items at " + rel));
    }

    private static int diamonds(IItemHandler h) {
        int n = 0;
        for (int i = 0; i < h.getSlots(); i++) {
            if (h.getStackInSlot(i).is(Items.DIAMOND)) {
                n += h.getStackInSlot(i).getCount();
            }
        }
        return n;
    }

    private static void put(IItemHandler h, int count) {
        ItemStack left = new ItemStack(Items.DIAMOND, count);
        for (int i = 0; i < h.getSlots() && !left.isEmpty(); i++) {
            left = h.insertItem(i, left, false);
        }
        check(left.isEmpty(), "all " + count + " diamonds go in");
    }

    /** Moves the controller and storage, then checks the controller at the landing reaches the storage's 32 diamonds and feeds it. */
    private static void moveAndCheck(GameTestHelper h, BlockPos controller, BlockPos storage) {
        BlockMover[] m = new BlockMover[1];
        h.startSequence()
                .thenWaitUntil(() -> check(diamonds(items(h, controller)) == 32, "the controller reaches the 32 diamonds: " + diamonds(items(h, controller))))
                .thenExecute(() -> m[0] = move(h, new BlockPos(1, 2, 2), new BlockPos(5, 3, 4)))
                .thenWaitUntil(() -> moved(m[0]))
                .thenWaitUntil(() -> check(diamonds(items(h, controller.offset(EAST))) == 32,
                        "the controller at the landing reaches the 32 diamonds: " + diamonds(items(h, controller.offset(EAST)))))
                .thenExecute(() -> {
                    put(items(h, controller.offset(EAST)), 8);
                    check(diamonds(items(h, storage.offset(EAST))) == 40, "what goes in through it lands in the storage at the landing: "
                            + diamonds(items(h, storage.offset(EAST))));
                    h.assertBlockPresent(Blocks.AIR, storage);
                    Backups.forget(h.getLevel().getServer(), m[0].id);
                })
                .thenSucceed();
    }

    private static void floor(GameTestHelper h) {
        for (int x = 1; x <= 5; x++) {
            for (int z = 2; z <= 4; z++) {
                h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
            }
        }
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 300)
    public static void relocation_sophisticated_controller_keeps_its_storage(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_sophisticated_controller_keeps_its_storage", "sophisticatedstorage")) {
            return;
        }
        floor(h);
        ServerPlayer p = MockPlayers.serverPlayer(h, GameType.CREATIVE);
        BlockPos controller = new BlockPos(2, 2, 3), barrel = controller.east();
        RiftPipeGameTests.placeAs(h, p, "sophisticatedstorage:controller", h.absolutePos(controller), h.absolutePos(controller.below()));
        RiftPipeGameTests.placeAs(h, p, "sophisticatedstorage:barrel", h.absolutePos(barrel), h.absolutePos(barrel.below()));
        put(items(h, barrel), 32);
        moveAndCheck(h, controller, barrel);
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 300)
    public static void relocation_functional_controller_keeps_its_drawer(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_functional_controller_keeps_its_drawer", "functionalstorage")) {
            return;
        }
        floor(h);
        BlockPos controller = new BlockPos(2, 2, 3), drawer = controller.east();
        h.setBlock(controller, RiftPipeGameTests.block("functionalstorage:storage_controller"));
        h.setBlock(drawer, RiftPipeGameTests.block("functionalstorage:oak_1"));
        Object add = R.enumValue("com.buuz135.functionalstorage.item.LinkingToolItem$ActionMode", "ADD");
        R.call(h.getBlockEntity(controller), "addConnectedDrawers", add, new BlockPos[] {h.absolutePos(drawer)});
        put(items(h, drawer), 32);
        moveAndCheck(h, controller, drawer);
    }
}
