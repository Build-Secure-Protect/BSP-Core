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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * GameTests for Applied Energistics 2 and Extended AE in a base move (task RL-5d), against the pack's own jars ({@code -PwithPipes=<the
 * pack's mods folder>}; without it they pass as skipped): an ME Drive with a cell of 40 diamonds, powered by a creative energy cell,
 * still lists the diamonds in its grid at the landing; an Extended AE wireless connector moved away from its partner (which stays)
 * is still connected to it.
 */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class RelocationAe2GameTests {
    private static final String EMPTY = "empty";
    private static final String BATCH = "relocation_ae2";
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

    /** The grid's storage of the block entity at {@code rel}, or null while it has no grid. */
    private static Object storage(GameTestHelper h, BlockPos rel) {
        BlockEntity be = h.getBlockEntity(rel);
        check(be != null, "an AE2 block at " + rel);
        Object grid = R.call(R.call(be, "getMainNode"), "getGrid");
        return grid == null ? null : R.call(R.call(grid, "getStorageService"), "getInventory");
    }

    private static long diamonds(Object storage) {
        Object key = R.callStatic(R.cls("appeng.api.stacks.AEItemKey"), "of", new ItemStack(Items.DIAMOND));
        return (Long) R.call(R.call(storage, "getAvailableStacks"), "get", key);
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_ae2_drive_keeps_its_items(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_ae2_drive_keeps_its_items", "ae2")) {
            return;
        }
        BlockPos cell = new BlockPos(2, 2, 3), drive = cell.east();
        h.setBlock(cell, RiftPipeGameTests.block("ae2:creative_energy_cell"));
        h.setBlock(drive, RiftPipeGameTests.block("ae2:drive"));
        var slots = h.getBlockEntity(drive).getCapability(ForgeCapabilities.ITEM_HANDLER, Direction.UP).orElseThrow(IllegalStateException::new);
        check(slots.insertItem(0, new ItemStack(RiftPipeGameTests.item("ae2:item_storage_cell_1k")), false).isEmpty(), "the cell goes in the drive");
        BlockMover[] m = new BlockMover[1];
        h.startSequence()
                .thenWaitUntil(() -> {
                    Object s = storage(h, drive);
                    check(s != null, "the drive is on a grid");
                    if (diamonds(s) < 40) {
                        Object key = R.callStatic(R.cls("appeng.api.stacks.AEItemKey"), "of", new ItemStack(Items.DIAMOND));
                        R.call(s, "insert", key, 40L - diamonds(s), R.enumValue("appeng.api.config.Actionable", "MODULATE"),
                                R.callStatic(R.cls("appeng.api.networking.security.IActionSource"), "empty"));
                    }
                    check(diamonds(s) == 40, "40 diamonds go in: " + diamonds(s));
                })
                .thenExecute(() -> m[0] = move(h, new BlockPos(1, 1, 2), new BlockPos(4, 3, 4)))
                .thenWaitUntil(() -> moved(m[0]))
                .thenWaitUntil(() -> {
                    Object s = storage(h, drive.offset(EAST));
                    check(s != null && diamonds(s) == 40, "the drive at the landing lists 40 diamonds: " + (s == null ? "no grid" : diamonds(s)));
                })
                .thenExecute(() -> {
                    h.assertBlockPresent(Blocks.AIR, drive);
                    Backups.forget(h.getLevel().getServer(), m[0].id);
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_extended_ae_wireless_stays_connected(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_extended_ae_wireless_stays_connected", "ae2", "expatternprovider")) {
            return;
        }
        BlockPos a = new BlockPos(3, 2, 3), b = new BlockPos(3, 2, 9);
        for (BlockPos p : new BlockPos[] {a, b}) {
            h.setBlock(p.west(), RiftPipeGameTests.block("ae2:creative_energy_cell"));
            h.setBlock(p, RiftPipeGameTests.block("expatternprovider:wireless_connect"));
        }
        BlockMover[] m = new BlockMover[1];
        h.startSequence()
                .thenIdle(5) // both are on their grids (AE2 readies its nodes a tick after they load)
                .thenExecute(() -> {
                    long freq = (Long) R.call(h.getBlockEntity(a), "getNewFreq");
                    R.call(h.getBlockEntity(a), "setFrequency", freq);
                    R.call(h.getBlockEntity(b), "setFrequency", freq);
                })
                .thenWaitUntil(() -> check(h.absolutePos(b).equals(R.call(h.getBlockEntity(a), "getOtherSide")), "the two connectors link"))
                .thenExecute(() -> m[0] = move(h, new BlockPos(1, 1, 2), new BlockPos(4, 3, 4)))
                .thenWaitUntil(() -> moved(m[0]))
                .thenWaitUntil(() -> {
                    check(h.absolutePos(b).equals(R.call(h.getBlockEntity(a.offset(EAST)), "getOtherSide")), "the moved connector still links to the one that stayed");
                    check(h.absolutePos(a.offset(EAST)).equals(R.call(h.getBlockEntity(b), "getOtherSide")), "and that one to the moved one");
                })
                .thenExecute(() -> Backups.forget(h.getLevel().getServer(), m[0].id))
                .thenSucceed();
    }

    private static ItemStack terminal(String item, net.minecraft.core.GlobalPos to) {
        ItemStack t = new ItemStack(RiftPipeGameTests.item(item));
        R.call(R.getStatic(R.cls("appeng.items.tools.powered.WirelessTerminalItem"), "LINKABLE_HANDLER"), "link", t, to);
        check(to.equals(R.call(t.getItem(), "getLinkedPosition", t)), item + " is linked");
        return t;
    }

    /** The grid a terminal reaches, as AE2 asks when it is opened; null when it reaches none. */
    private static Object reaches(GameTestHelper h, ItemStack terminal) {
        return R.call(terminal.getItem(), "getLinkedGrid", terminal, h.getLevel(), MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.CREATIVE));
    }

    /** What the add-on says of a terminal's grid, for a failure's message. */
    private static String status(GameTestHelper h, ItemStack terminal) {
        try {
            var m = Class.forName("de.mari_023.ae2wtlib.terminal.ItemWT").getDeclaredMethod("getLinkedGrid", ItemStack.class, net.minecraft.world.level.Level.class);
            m.setAccessible(true);
            return m.invoke(terminal.getItem(), terminal, h.getLevel()) + " " + terminal.getTag();
        } catch (ReflectiveOperationException e) {
            return e.toString();
        }
    }

    private static Object grid(GameTestHelper h, BlockPos rel) {
        BlockEntity be = h.getBlockEntity(rel);
        check(be != null, "an AE2 block at " + rel);
        return R.call(R.call(be, "getMainNode"), "getGrid");
    }

    /**
     * Wireless terminals kept nowhere near the base reach its grid after a move and after it is put back; one linked to an access point
     * built later at the old place stays with that one.
     */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_ae2_wireless_terminals_find_the_base(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_ae2_wireless_terminals_find_the_base", "ae2")) {
            return;
        }
        BlockPos cell = new BlockPos(2, 2, 3), point = cell.east(), chest = new BlockPos(2, 1, 4);
        BlockPos landed = point.offset(EAST);
        net.minecraft.core.GlobalPos home = net.minecraft.core.GlobalPos.of(h.getLevel().dimension(), h.absolutePos(point));
        h.setBlock(cell, RiftPipeGameTests.block("ae2:creative_energy_cell"));
        h.setBlock(point, RiftPipeGameTests.block("ae2:wireless_access_point"));
        for (BlockPos store : new BlockPos[] {point.south(), point.below()}) { // an access point joins at its back alone; the add-on asks for a powered network
            h.setBlock(store, RiftPipeGameTests.block("ae2:dense_energy_cell"));
            R.call(h.getBlockEntity(store), "injectAEPower", 100_000.0, R.getStatic(R.cls("appeng.api.config.Actionable"), "MODULATE"));
        }
        h.setBlock(chest, Blocks.CHEST);
        String addon = net.minecraftforge.fml.ModList.get().isLoaded("ae2wtlib") ? "ae2wtlib:wireless_pattern_encoding_terminal" : "ae2:wireless_crafting_terminal";
        ItemStack[] t = {terminal("ae2:wireless_terminal", home), terminal(addon, home), null};
        ItemStack unused = t[0].copy();
        ((net.minecraft.world.Container) h.getBlockEntity(chest)).setItem(0, t[0].copy());
        BlockMover[] m = new BlockMover[1];
        com.mrgregles.bsp_core.relocation.Restorer[] r = new com.mrgregles.bsp_core.relocation.Restorer[1];
        h.startSequence()
                .thenWaitUntil(() -> check(grid(h, point) != null && reaches(h, t[0]) == grid(h, point), "it reaches the grid before the move"))
                .thenWaitUntil(() -> {
                    ItemStack one = terminal(addon, home);
                    check(reaches(h, one) == grid(h, point), addon + " reaches it before the move: " + status(h, one));
                })
                .thenExecute(() -> m[0] = move(h, new BlockPos(1, 1, 2), new BlockPos(4, 3, 4)))
                .thenWaitUntil(() -> moved(m[0]))
                .thenWaitUntil(() -> check(grid(h, landed) != null, "the access point at the landing is on a grid"))
                .thenWaitUntil(() -> check(reaches(h, t[1]) == grid(h, landed), addon + " reaches the base: " + status(h, t[1]))) // the add-on asks for power too, which comes a moment later
                .thenExecute(() -> {
                    check(reaches(h, t[0]) == grid(h, landed), "a terminal kept elsewhere reaches the base");
                    ItemStack inside = ((net.minecraft.world.Container) h.getBlockEntity(chest.offset(EAST))).getItem(0);
                    check(reaches(h, inside) == grid(h, landed), "and one in the base's own chest");
                    h.setBlock(point, RiftPipeGameTests.block("ae2:wireless_access_point")); // someone else's
                })
                .thenWaitUntil(() -> check(grid(h, point) != null, "a new access point at the old place"))
                .thenExecute(() -> {
                    t[2] = terminal("ae2:wireless_terminal", home);
                    check(reaches(h, t[2]) == grid(h, point), "a terminal linked to the new one stays with it");
                    check(reaches(h, t[0]) == grid(h, landed) && reaches(h, unused.copy()) == grid(h, landed), "the base's still reach the base");
                    h.setBlock(point, Blocks.AIR);
                    try {
                        r[0] = com.mrgregles.bsp_core.relocation.Restorer.start(h.getLevel().getServer(), m[0].id, 16, "gametest", null);
                    } catch (java.io.IOException e) {
                        throw new GameTestAssertException("backup unreadable: " + e);
                    }
                })
                .thenWaitUntil(() -> {
                    check(r[0] != null && r[0].finished() && r[0].phase() == com.mrgregles.bsp_core.relocation.Restorer.Phase.DONE, "still restoring");
                    check(grid(h, point) != null, "the access point is home and on a grid");
                })
                .thenExecute(() -> {
                    check(reaches(h, t[0]) == grid(h, point) && reaches(h, t[1]) == grid(h, point), "terminals used at the landing come home");
                    check(reaches(h, unused) == grid(h, point), "one never used there too");
                    Backups.forget(h.getLevel().getServer(), m[0].id);
                })
                .thenSucceed();
    }
}
