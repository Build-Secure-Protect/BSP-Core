package com.mrgregles.bsp_core.gametest;

import com.mojang.authlib.GameProfile;
import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.gametest.RiftPipeGameTests.R;
import com.mrgregles.bsp_core.relocation.Backups;
import com.mrgregles.bsp_core.relocation.BlockMover;
import com.mrgregles.bsp_core.relocation.Box;
import com.mrgregles.bsp_core.relocation.Restorer;
import com.mrgregles.bsp_core.relocation.RollbackPreview;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Owner, 2026-12-26: a block that only leads to shared storage goes with a base and comes back on the channel it had; what is in that
 * storage is not touched by a jump, a restore or a rollback. Against the pack's own mods ({@code -PwithStorage}, {@code -PwithPipes},
 * {@code -PwithMore} with CodeChickenLib and EnderStorage); without them they pass as skipped.
 */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public final class RelocationSharedRollbackGameTests {
    private static final Vec3i EAST = new Vec3i(12, 0, 0);
    private static final BlockPos BROKEN = new BlockPos(3, 2, 3), STANDS = new BlockPos(5, 2, 3);

    private RelocationSharedRollbackGameTests() {}

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new GameTestAssertException(what);
        }
    }

    private static BlockEntity at(GameTestHelper h, BlockPos p) {
        BlockEntity be = h.getBlockEntity(p);
        check(be != null, "a block entity at " + p.toShortString());
        return be;
    }

    private static int items(BlockEntity be) {
        var c = be.getCapability(ForgeCapabilities.ITEM_HANDLER).orElseThrow(() -> new GameTestAssertException("no items in " + be));
        int n = 0;
        for (int i = 0; i < c.getSlots(); i++) {
            n += c.getStackInSlot(i).getCount();
        }
        return n;
    }

    private static void more(BlockEntity be, int n) {
        var c = be.getCapability(ForgeCapabilities.ITEM_HANDLER).orElseThrow(() -> new GameTestAssertException("no items in " + be));
        check(net.minecraftforge.items.ItemHandlerHelper.insertItem(c, new ItemStack(Items.DIAMOND, n), false).isEmpty(), "room for " + n);
    }

    /**
     * Two blocks on one channel jump with 10 in it; 5 more go in since, one block is broken. A restore and a rollback each bring both home
     * on the channel, with 15 in it. {@code channel} reads the channel, {@code in} how much is in it, {@code fill} adds 5.
     */
    private static void run(GameTestHelper h, String id, Consumer<BlockEntity> set, Function<BlockEntity, String> channel, Function<BlockEntity, Long> in,
                            Consumer<BlockEntity> fill, boolean rollback) {
        RelocationTestTeams.roof(h);
        for (BlockPos p : new BlockPos[] {BROKEN, STANDS}) {
            h.setBlock(p, RiftPipeGameTests.block(id));
            set.accept(at(h, p));
        }
        BlockMover[] m = new BlockMover[1];
        Restorer[] r = new Restorer[1];
        RollbackPreview[] p = new RollbackPreview[1];
        String[] on = new String[1];
        long[] now = new long[1];
        h.startSequence().thenIdle(3).thenExecute(() -> {
            fill.accept(at(h, BROKEN));
            on[0] = channel.apply(at(h, BROKEN));
            m[0] = BlockMover.start(h.getLevel(), Box.of(h.getLevel().dimension(), h.absolutePos(new BlockPos(1, 1, 1)), h.absolutePos(new BlockPos(7, 5, 7))), EAST, 64, "gametest", null);
        }).thenWaitUntil(() -> check(m[0] != null && m[0].finished(), "still moving")).thenIdle(2).thenExecute(() -> {
            check(m[0].phase() == BlockMover.Phase.DONE && m[0].handlerErrors().isEmpty(), "moved: " + m[0].refusal() + m[0].handlerErrors());
            for (BlockPos q : new BlockPos[] {BROKEN, STANDS}) {
                check(channel.apply(at(h, q.offset(EAST))).equals(on[0]), "landed on its channel: " + channel.apply(at(h, q.offset(EAST))) + ", was " + on[0]);
            }
            fill.accept(at(h, BROKEN.offset(EAST)));
            now[0] = in.apply(at(h, STANDS.offset(EAST)));
            check(now[0] > 0, "both lead to the same storage");
            if (rollback) {
                h.setBlock(BROKEN.offset(EAST), Blocks.AIR);
            }
            RollbackPreview.start(h.getLevel().getServer(), m[0].id, false, x -> p[0] = x);
        }).thenWaitUntil(() -> check(p[0] != null, "no preview yet")).thenExecute(() -> {
            check(p[0].possible() && p[0].linked == 2 && p[0].notCovered.isEmpty(), "the preview counts them as shared: " + p[0].linked + p[0].lines());
            try {
                r[0] = rollback ? Restorer.rollback(h.getLevel().getServer(), m[0].id, 64, "gametest", false, null)
                        : Restorer.start(h.getLevel().getServer(), m[0].id, 64, "gametest", null);
            } catch (IOException e) {
                throw new GameTestAssertException("backup unreadable: " + e);
            }
        }).thenWaitUntil(() -> check(r[0] != null && r[0].finished(), "still running")).thenIdle(2).thenExecute(() -> {
            check(r[0].phase() == Restorer.Phase.DONE && r[0].handlerErrors().isEmpty(), "back: " + r[0].gaveUp() + r[0].handlerErrors());
            for (BlockPos q : new BlockPos[] {BROKEN, STANDS}) {
                check(channel.apply(at(h, q)).equals(on[0]), "home on its channel: " + channel.apply(at(h, q)) + ", was " + on[0]);
                check(in.apply(at(h, q)) == now[0], "what is in it stays as it is now: " + in.apply(at(h, q)) + ", not " + now[0]);
                h.setBlock(q, Blocks.AIR);
            }
            Backups.forget(h.getLevel().getServer(), m[0].id);
        }).thenSucceed();
    }

    private static void drawer(GameTestHelper h, boolean rollback) {
        if (RiftPipeGameTests.skipped(h, "relocation_an_ender_drawer_keeps_its_channel", "functionalstorage")) {
            return;
        }
        String f = UUID.randomUUID().toString();
        run(h, "functionalstorage:ender_drawer", be -> R.call(be, "setFrequency", f), be -> (String) R.call(be, "getFrequency"),
                be -> (long) items(be), be -> more(be, 5), rollback);
    }

    @GameTest(template = "empty", batch = "relocation_shared", timeoutTicks = 600)
    public static void relocation_rollback_keeps_an_ender_drawers_channel(GameTestHelper h) {
        drawer(h, true);
    }

    @GameTest(template = "empty", batch = "relocation_shared", timeoutTicks = 600)
    public static void relocation_restore_keeps_an_ender_drawers_channel(GameTestHelper h) {
        drawer(h, false);
    }

    private static void cell(GameTestHelper h, boolean rollback) {
        if (RiftPipeGameTests.skipped(h, "relocation_an_ender_cell_keeps_its_channel", "powah")) {
            return;
        }
        GameProfile owner = new GameProfile(UUID.randomUUID(), "Tester");
        run(h, "powah:ender_cell_basic", be -> {
            R.call(be, "setOwner", owner);
            R.call(R.call(be, "getChannel"), "set", 2);
        }, be -> R.call(R.call(be, "getChannel"), "get") + " of " + ((GameProfile) R.call(be, "getOwner")).getId(),
                be -> (Long) R.call(R.call(be, "getEnergy"), "getStored"), be -> {
                    Object e = R.call(be, "getEnergy");
                    R.call(e, "setCapacity", 10_000L);
                    R.call(e, "setStored", (Long) R.call(e, "getStored") + 500L);
                    R.call(be, "setEnergy", e);
                }, rollback);
    }

    @GameTest(template = "empty", batch = "relocation_shared", timeoutTicks = 600)
    public static void relocation_rollback_keeps_an_ender_cells_channel(GameTestHelper h) {
        cell(h, true);
    }

    @GameTest(template = "empty", batch = "relocation_shared", timeoutTicks = 600)
    public static void relocation_restore_keeps_an_ender_cells_channel(GameTestHelper h) {
        cell(h, false);
    }

    private static void enderStorage(GameTestHelper h, boolean rollback) {
        if (RiftPipeGameTests.skipped(h, "relocation_an_ender_storage_chest_keeps_its_channel", "enderstorage")) {
            return;
        }
        Object f = R.callStatic(R.cls("codechicken.enderstorage.api.Frequency"), "fromString", "red", rollback ? "blue" : "lime", "green");
        run(h, "enderstorage:ender_chest", be -> R.call(be, "setFreq", f), be -> R.call(be, "getFrequency").toString(), be -> (long) items(be), be -> more(be, 5), rollback);
    }

    @GameTest(template = "empty", batch = "relocation_shared", timeoutTicks = 600)
    public static void relocation_rollback_keeps_an_ender_storage_channel(GameTestHelper h) {
        enderStorage(h, true);
    }

    @GameTest(template = "empty", batch = "relocation_shared", timeoutTicks = 600)
    public static void relocation_restore_keeps_an_ender_storage_channel(GameTestHelper h) {
        enderStorage(h, false);
    }
}
