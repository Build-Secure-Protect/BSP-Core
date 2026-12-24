package com.mrgregles.bsp_core.gametest;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.relocation.Backups;
import com.mrgregles.bsp_core.relocation.BlockMover;
import com.mrgregles.bsp_core.relocation.Box;
import com.mrgregles.bsp_core.relocation.Freeze;
import com.mrgregles.bsp_core.relocation.Restorer;
import com.mrgregles.bsp_core.gametest.RiftPipeGameTests.R;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.util.UUID;

/**
 * GameTests for Refined Storage in a base move (task RL-5a, {@code RefinedStorageHandler}), against the pack's own Refined Storage
 * ({@code -PwithPipes=<the pack's mods folder>}; without it they pass as skipped). A creative controller, a cable and a 1k storage
 * block holding 40 diamonds, placed as a player would: moved, the network at the landing still lists the diamonds from the same
 * storage, with the block's settings, and nothing of it is left at the old place; a restore brings it all back. Also a move stopped
 * after the blocks were built at the landing and before the handler ran: the restore keeps the old place's data.
 */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class RelocationRsGameTests {
    private static final String EMPTY = "empty";
    private static final String BATCH = "relocation_rs";
    private static final Vec3i EAST = new Vec3i(12, 0, 0);
    private static final BlockPos CONTROLLER = new BlockPos(2, 2, 2), CABLE = new BlockPos(3, 2, 2), STORAGE = new BlockPos(4, 2, 2);
    private static final BlockPos MIN = new BlockPos(1, 1, 1), MAX = new BlockPos(5, 3, 3);

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new GameTestAssertException(what);
        }
    }

    private static Object api() {
        return R.callStatic(R.cls("com.refinedmods.refinedstorage.apiimpl.API"), "instance");
    }

    private static Object node(GameTestHelper h, BlockPos abs) {
        return R.call(R.call(api(), "getNetworkNodeManager", h.getLevel()), "getNode", abs);
    }

    private static Object network(GameTestHelper h, BlockPos abs) {
        return R.call(R.call(api(), "getNetworkManager", h.getLevel()), "getNetwork", abs);
    }

    private static int diamonds(Object network) {
        int n = 0;
        for (Object s : RiftPipeGameTests.rsList(network, "getItemStorageCache")) {
            if (((ItemStack) s).is(Items.DIAMOND)) {
                n += ((ItemStack) s).getCount();
            }
        }
        return n;
    }

    /** What the base holds, read at {@code shift} from the built place (0 for the old place, EAST for the landing). */
    private record Base(UUID storage, int priority) {}

    private static Base build(GameTestHelper h) {
        ServerPlayer p = MockPlayers.serverPlayer(h, GameType.CREATIVE);
        BlockPos c = h.absolutePos(CONTROLLER);
        h.getLevel().setBlockAndUpdate(c, RiftPipeGameTests.block("refinedstorage:creative_controller").defaultBlockState());
        RiftPipeGameTests.placeAs(h, p, "refinedstorage:cable", h.absolutePos(CABLE), c);
        RiftPipeGameTests.placeAs(h, p, "refinedstorage:1k_storage_block", h.absolutePos(STORAGE), h.absolutePos(CABLE));
        Object storage = node(h, h.absolutePos(STORAGE));
        R.call(storage, "setPriority", 7);
        return new Base((UUID) R.call(storage, "getStorageId"), 7);
    }

    /** The network at {@code controller} (absolute) lists the 40 diamonds of the storage block at {@code storage}, with its settings. */
    private static void standsAt(GameTestHelper h, Base b, BlockPos controller, BlockPos storage, String where) {
        Object net = network(h, controller);
        check(net != null, "a network at the controller " + where);
        check(diamonds(net) == 40, "the network " + where + " lists 40 diamonds, got " + diamonds(net));
        Object s = node(h, storage);
        check(s != null && b.storage().equals(R.call(s, "getStorageId")), "the storage block " + where + " has the same storage");
        check((Integer) R.call(s, "getPriority") == b.priority(), "and keeps its priority");
    }

    /** Nothing of Refined Storage is kept at {@code controller}, {@code cable}, {@code storage} (absolute). */
    private static void goneFrom(GameTestHelper h, BlockPos controller, BlockPos cable, BlockPos storage, String where) {
        check(network(h, controller) == null, "no network is left " + where);
        check(node(h, cable) == null && node(h, storage) == null, "no node is left " + where);
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 600)
    public static void relocation_refined_storage_keeps_its_items_and_comes_back(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_refined_storage_keeps_its_items_and_comes_back", "refinedstorage")) {
            return;
        }
        MinecraftServer server = h.getLevel().getServer();
        Base b = build(h);
        BlockPos c = h.absolutePos(CONTROLLER), cb = h.absolutePos(CABLE), s = h.absolutePos(STORAGE);
        BlockPos c2 = c.offset(EAST), cb2 = cb.offset(EAST), s2 = s.offset(EAST);
        Object perform = R.enumValue("com.refinedmods.refinedstorage.api.util.Action", "PERFORM");
        BlockMover[] m = new BlockMover[1];
        Restorer[] r = new Restorer[1];
        h.startSequence()
                .thenWaitUntil(() -> {
                    Object net = network(h, c);
                    check(net != null && (Boolean) R.call(net, "canRun"), "the network runs");
                    if (diamonds(net) < 40) {
                        R.call(net, "insertItem", new ItemStack(Items.DIAMOND), 40 - diamonds(net), perform);
                    }
                    check(diamonds(net) == 40, "40 diamonds go in");
                })
                .thenExecute(() -> {
                    standsAt(h, b, c, s, "before the move");
                    m[0] = BlockMover.start(h.getLevel(), Box.of(h.getLevel().dimension(), h.absolutePos(MIN), h.absolutePos(MAX)), EAST, 8, "gametest", null);
                })
                .thenWaitUntil(() -> {
                    check(m[0].finished(), "still moving");
                    check(m[0].phase() == BlockMover.Phase.DONE && m[0].handlerErrors().isEmpty(), "the move finished: " + m[0].handlerErrors());
                    standsAt(h, b, c2, s2, "at the landing");
                })
                .thenExecute(() -> {
                    goneFrom(h, c, cb, s, "at the old place");
                    h.assertBlockPresent(Blocks.AIR, STORAGE);
                    try {
                        r[0] = Restorer.start(server, m[0].id, 8, "gametest", null);
                    } catch (IOException e) {
                        throw new GameTestAssertException("backup unreadable: " + e);
                    }
                })
                .thenWaitUntil(() -> {
                    check(r[0] != null && r[0].finished(), "still restoring");
                    check(r[0].phase() == Restorer.Phase.DONE && r[0].report().kept == 0, "the restore put everything back");
                    standsAt(h, b, c, s, "back at the old place");
                })
                .thenExecute(() -> {
                    goneFrom(h, c2, cb2, s2, "at the landing");
                    Backups.forget(server, m[0].id);
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 600)
    public static void relocation_refined_storage_stopped_before_its_handler_keeps_its_items_home(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_refined_storage_stopped_before_its_handler_keeps_its_items_home", "refinedstorage")) {
            return;
        }
        MinecraftServer server = h.getLevel().getServer();
        Base b = build(h);
        BlockPos c = h.absolutePos(CONTROLLER), cb = h.absolutePos(CABLE), s = h.absolutePos(STORAGE);
        BlockPos c2 = c.offset(EAST), cb2 = cb.offset(EAST), s2 = s.offset(EAST);
        Object perform = R.enumValue("com.refinedmods.refinedstorage.api.util.Action", "PERFORM");
        BlockMover[] m = new BlockMover[1];
        Restorer[] r = new Restorer[1];
        h.startSequence()
                .thenWaitUntil(() -> {
                    Object net = network(h, c);
                    check(net != null && (Boolean) R.call(net, "canRun"), "the network runs");
                    if (diamonds(net) < 40) {
                        R.call(net, "insertItem", new ItemStack(Items.DIAMOND), 40 - diamonds(net), perform);
                    }
                    check(diamonds(net) == 40, "40 diamonds go in");
                })
                .thenExecute(() -> {
                    m[0] = BlockMover.start(h.getLevel(), Box.of(h.getLevel().dimension(), h.absolutePos(MIN), h.absolutePos(MAX)), EAST, 8, "gametest", null);
                    m[0].haltAt(BlockMover.Phase.PLACE, 32, false); // the storage block is position 23: all three are built at the landing
                })
                .thenWaitUntil(() -> check(m[0].halted(), "still moving"))
                .thenExecute(() -> {
                    Object fresh = node(h, s2);
                    check(fresh != null && !b.storage().equals(R.call(fresh, "getStorageId")), "the landing's storage block made itself an empty node");
                    check(node(h, s) != null && network(h, c) != null, "the old place's data was left alone");
                    Freeze.release(m[0].id);
                    Backups.startupCheck(server, m[0].id::equals);
                    try {
                        r[0] = Restorer.start(server, m[0].id, 8, "gametest", null);
                    } catch (IOException e) {
                        throw new GameTestAssertException("backup unreadable: " + e);
                    }
                })
                .thenWaitUntil(() -> {
                    check(r[0] != null && r[0].finished(), "still restoring");
                    check(r[0].phase() == Restorer.Phase.DONE, "the restore finished");
                    standsAt(h, b, c, s, "back at the old place");
                })
                .thenExecute(() -> {
                    goneFrom(h, c2, cb2, s2, "at the landing");
                    Backups.forget(server, m[0].id);
                })
                .thenSucceed();
    }

    /** Where a wireless grid finds its network when it is used; null when it finds none. */
    private static BlockPos finds(GameTestHelper h, ItemStack grid) {
        BlockPos[] at = new BlockPos[1];
        java.util.function.Consumer<Object> found = net -> at[0] = (BlockPos) R.call(net, "getPosition"), none = why -> { };
        R.call(grid.getItem(), "applyNetwork", h.getLevel().getServer(), grid, found, none);
        return at[0];
    }

    private static ItemStack link(ServerPlayer p, String item, BlockPos to) {
        ItemStack stack = new ItemStack(RiftPipeGameTests.item(item));
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, stack);
        stack.useOn(new net.minecraft.world.item.context.UseOnContext(p, net.minecraft.world.InteractionHand.MAIN_HAND,
                new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(to), net.minecraft.core.Direction.UP, to, false)));
        ItemStack linked = p.getMainHandItem().copy();
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        check(linked.hasTag(), item + " is linked");
        return linked;
    }

    private static BlockPos receiver(ItemStack card) {
        return (BlockPos) R.callStatic(R.cls("com.refinedmods.refinedstorage.item.NetworkCardItem"), "getReceiver", card);
    }

    /**
     * Wireless grids and Network Cards that were nowhere near the base find it after a move and after it is put back; one linked to a
     * network built later at the old place stays with that one.
     */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 600)
    public static void relocation_wireless_grids_and_cards_find_the_base(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_wireless_grids_and_cards_find_the_base", "refinedstorage")) {
            return;
        }
        MinecraftServer server = h.getLevel().getServer();
        build(h);
        ServerPlayer p = MockPlayers.serverPlayer(h, GameType.CREATIVE);
        BlockPos c = h.absolutePos(CONTROLLER), c2 = c.offset(EAST), rec = h.absolutePos(new BlockPos(2, 2, 3)), chest = new BlockPos(4, 1, 3);
        RiftPipeGameTests.placeAs(h, p, "refinedstorage:network_receiver", rec, c);
        h.setBlock(chest, Blocks.CHEST);
        ItemStack[] item = new ItemStack[6]; // kept away: grid, second grid (never used at the landing), card; then those linked later
        BlockMover[] m = new BlockMover[1];
        Restorer[] r = new Restorer[1];
        h.startSequence()
                .thenWaitUntil(() -> check(network(h, c) != null && (Boolean) R.call(network(h, c), "canRun"), "the network runs"))
                .thenExecute(() -> {
                    item[0] = link(p, "refinedstorage:wireless_grid", c);
                    item[1] = item[0].copy();
                    item[2] = link(p, "refinedstorage:network_card", rec);
                    ((net.minecraft.world.Container) h.getBlockEntity(chest)).setItem(0, item[0].copy());
                    check(c.equals(finds(h, item[0])) && rec.equals(receiver(item[2])), "they find it before the move");
                    m[0] = BlockMover.start(h.getLevel(), Box.of(h.getLevel().dimension(), h.absolutePos(MIN), h.absolutePos(MAX)), EAST, 8, "gametest", null);
                })
                .thenWaitUntil(() -> {
                    check(m[0].finished(), "still moving");
                    check(m[0].phase() == BlockMover.Phase.DONE && m[0].handlerErrors().isEmpty(), "the move finished: " + m[0].handlerErrors());
                    check(network(h, c2) != null, "a network at the landing");
                })
                .thenExecute(() -> {
                    check(c2.equals(finds(h, item[0])), "a wireless grid kept elsewhere finds the base: " + finds(h, item[0]));
                    check(rec.offset(EAST).equals(receiver(item[2])), "a Network Card kept elsewhere names the receiver's new place: " + receiver(item[2]));
                    ItemStack inside = ((net.minecraft.world.Container) h.getBlockEntity(chest.offset(EAST))).getItem(0);
                    check(c2.equals(finds(h, inside)), "one in the base's own chest finds it too: " + finds(h, inside));
                    h.getLevel().setBlockAndUpdate(c, RiftPipeGameTests.block("refinedstorage:creative_controller").defaultBlockState()); // someone else's
                })
                .thenWaitUntil(() -> check(network(h, c) != null, "a new network at the old place"))
                .thenExecute(() -> {
                    item[3] = link(p, "refinedstorage:wireless_grid", c);
                    check(c.equals(finds(h, item[3])), "a grid linked to the new network stays with it: " + finds(h, item[3]));
                    check(c2.equals(finds(h, item[0])) && c2.equals(finds(h, item[1].copy())), "the base's still find the base");
                    h.getLevel().setBlockAndUpdate(c, Blocks.AIR.defaultBlockState());
                    try {
                        r[0] = Restorer.start(server, m[0].id, 8, "gametest", null);
                    } catch (IOException e) {
                        throw new GameTestAssertException("backup unreadable: " + e);
                    }
                })
                .thenWaitUntil(() -> {
                    check(r[0] != null && r[0].finished() && r[0].phase() == Restorer.Phase.DONE, "still restoring");
                    check(network(h, c) != null, "the network is home");
                })
                .thenExecute(() -> {
                    check(c.equals(finds(h, item[0])), "a grid used at the landing comes home: " + finds(h, item[0]));
                    check(c.equals(finds(h, item[1])), "one never used there too: " + finds(h, item[1]));
                    check(rec.equals(receiver(item[2])), "and the card: " + receiver(item[2]));
                    Backups.forget(server, m[0].id);
                })
                .thenSucceed();
    }
}
