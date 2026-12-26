package com.mrgregles.bsp_core.gametest;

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
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * GameTest for AE2's spatial storage cells in a full rollback (FR-10), against the pack's own mod ({@code -PwithPipes}; without it it
 * passes as skipped): what is inside the base's cells goes back too, and that of a cell inside one.
 */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public final class RelocationSpatialRollbackGameTests {
    private static final Vec3i EAST = new Vec3i(12, 0, 0);
    private static final BlockPos CHEST = new BlockPos(3, 2, 3);

    private RelocationSpatialRollbackGameTests() {}

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new GameTestAssertException(what);
        }
    }

    @SuppressWarnings("unchecked")
    private static ServerLevel world(GameTestHelper h) {
        return h.getLevel().getServer().getLevel((ResourceKey<Level>) R.getStatic(R.cls("appeng.spatial.SpatialStorageDimensionIds"), "WORLD_ID"));
    }

    private static Object plot(BlockPos size) {
        return R.call(R.getStatic(R.cls("appeng.spatial.SpatialStoragePlotManager"), "INSTANCE"), "allocatePlot", size, 1);
    }

    private static ItemStack cell(Object plot) {
        ItemStack s = new ItemStack(RiftPipeGameTests.item("ae2:spatial_storage_cell_16"));
        R.call(s.getItem(), "setStoredDimension", s, R.call(plot, "getId"), R.call(plot, "getSize"));
        return s;
    }

    private static Container chest(ServerLevel level, BlockPos at) {
        check(level.getBlockEntity(at) instanceof Container, "a chest at " + at.toShortString());
        return (Container) level.getBlockEntity(at);
    }

    private static Container chest(ServerLevel level, BlockPos at, ItemStack in) {
        level.setBlock(at, Blocks.CHEST.defaultBlockState(), 3);
        chest(level, at).setItem(0, in);
        return chest(level, at);
    }

    private static Map<BlockPos, String> picture(ServerLevel w, BlockPos... plots) {
        Map<BlockPos, String> out = new HashMap<>();
        for (BlockPos o : plots) {
            for (BlockPos p : BlockPos.betweenClosed(o, o.offset(5, 5, 5))) {
                BlockEntity be = w.getBlockEntity(p);
                out.put(p.immutable(), w.getBlockState(p) + (be == null ? "" : " " + be.saveWithFullMetadata()));
            }
        }
        return out;
    }

    private static void same(Map<BlockPos, String> was, Map<BlockPos, String> now, String when) {
        was.forEach((p, w) -> check(w.equals(now.get(p)), when + ", at " + p.toShortString() + " in the cell: " + now.get(p) + ", was " + w));
    }

    private static List<Cow> cows(ServerLevel w, BlockPos o) {
        return w.getEntitiesOfClass(Cow.class, new AABB(o, o.offset(6, 6, 6)), Entity::isAlive);
    }

    private static void keep(ServerLevel w, boolean on, BlockPos... plots) {
        for (BlockPos o : plots) {
            w.setChunkForced(o.getX() >> 4, o.getZ() >> 4, on);
        }
    }

    private static void in(ServerLevel w, BlockPos... plots) {
        for (BlockPos o : plots) {
            check(w.areEntitiesLoaded(ChunkPos.asLong(o)) && w.isPositionEntityTicking(o), "the cells' places are not in yet");
        }
    }

    private static Restorer run(MinecraftServer server, String id, boolean undo) {
        try {
            return undo ? Restorer.undo(server, id, 8, "gametest", false, null) : Restorer.rollback(server, id, 8, "gametest", false, null);
        } catch (IOException e) {
            throw new GameTestAssertException("backup unreadable: " + e);
        }
    }

    private static void ran(Restorer r) {
        check(r != null && r.finished(), "still running");
        check(r.phase() == Restorer.Phase.DONE && r.handlerErrors().isEmpty(), "it finished: " + r.gaveUp() + " " + r.handlerErrors());
    }

    @GameTest(template = "empty", batch = "relocation_spatial", timeoutTicks = 3000)
    public static void relocation_rollback_brings_spatial_cells_back(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_rollback_brings_spatial_cells_back", "ae2")) {
            return;
        }
        RelocationTestTeams.roof(h);
        ServerLevel w = world(h), level = h.getLevel();
        MinecraftServer server = level.getServer();
        Object one = plot(new BlockPos(6, 6, 6)), two = plot(new BlockPos(6, 6, 6));
        BlockPos a = (BlockPos) R.call(one, "getOrigin"), b = (BlockPos) R.call(two, "getOrigin");
        BlockPos chestA = a.offset(1, 1, 1), inner = a.offset(3, 1, 1), stone = a.offset(1, 0, 3), added = a.offset(4, 0, 4), chestB = b.offset(2, 1, 2);
        keep(w, true, a, b);
        Map<BlockPos, String> before = new HashMap<>(), looted = new HashMap<>();
        BlockMover[] m = new BlockMover[1];
        Restorer[] r = new Restorer[1];
        RollbackPreview[] p = new RollbackPreview[1];
        ItemStack[] taken = new ItemStack[1];
        h.startSequence().thenWaitUntil(() -> in(w, a, b)).thenExecute(() -> {
            chest(w, chestA, new ItemStack(Items.DIAMOND, 40));
            chest(w, inner, cell(two)); // a cell in the cell
            chest(w, chestB, new ItemStack(Items.EMERALD, 20));
            w.setBlock(stone, Blocks.STONE.defaultBlockState(), 3);
            Cow cow = EntityType.COW.create(w);
            cow.setNoAi(true);
            cow.setPersistenceRequired();
            cow.setNoGravity(true);
            cow.setPos(Vec3.atBottomCenterOf(a.offset(3, 2, 3)));
            w.addFreshEntity(cow);
            chest(level, h.absolutePos(CHEST), cell(one));
        }).thenIdle(3).thenExecute(() -> {
            before.putAll(picture(w, a, b));
            keep(w, false, a, b); // nobody is near them when the base goes
        }).thenIdle(20).thenExecute(() -> m[0] = BlockMover.start(level, Box.of(level.dimension(), h.absolutePos(new BlockPos(1, 1, 1)), h.absolutePos(new BlockPos(7, 5, 7))), EAST, 8, "gametest", null))
        .thenWaitUntil(() -> {
            check(m[0] != null && m[0].finished(), "still moving");
            check(m[0].phase() == BlockMover.Phase.DONE && m[0].handlerErrors().isEmpty(), "the move finished: " + m[0].refusal() + " " + m[0].handlerErrors());
        }).thenExecute(() -> keep(w, true, a, b)).thenWaitUntil(() -> in(w, a, b)).thenExecute(() -> {
            same(before, picture(w, a, b), "after the jump");
            taken[0] = chest(level, h.absolutePos(CHEST.offset(EAST))).removeItemNoUpdate(0);
            check(((int) R.call(taken[0].getItem(), "getAllocatedPlotId", taken[0])) == (int) R.call(one, "getId"), "the cell leads to its place after the jump");
            chest(w, chestA).setItem(0, new ItemStack(Items.DIAMOND, 5));
            chest(w, inner).setItem(0, ItemStack.EMPTY);
            chest(w, chestB).setItem(0, ItemStack.EMPTY);
            w.setBlock(stone, Blocks.AIR.defaultBlockState(), 3);
            w.setBlock(added, Blocks.GOLD_BLOCK.defaultBlockState(), 3);
            cows(w, a).forEach(Entity::discard);
        }).thenIdle(3).thenExecute(() -> {
            looted.putAll(picture(w, a, b));
            keep(w, false, a, b);
            RollbackPreview.start(server, m[0].id, false, x -> p[0] = x);
        }).thenWaitUntil(() -> check(p[0] != null, "no preview yet")).thenExecute(() -> {
            String said = String.join(" ", p[0].lines());
            check(p[0].possible() && said.contains(String.format("SP-%04d", (int) R.call(one, "getId"))) && said.contains(String.format("SP-%04d", (int) R.call(two, "getId"))), "each cell is named: " + said);
            check(p[0].itemsBack.getOrDefault("minecraft:diamond", 0L) == 35 && p[0].itemsBack.getOrDefault("minecraft:emerald", 0L) == 20, "what is in them is counted once: " + p[0].itemsBack);
            r[0] = run(server, m[0].id, false);
        }).thenWaitUntil(() -> ran(r[0])).thenExecute(() -> keep(w, true, a, b)).thenWaitUntil(() -> in(w, a, b)).thenExecute(() -> {
            same(before, picture(w, a, b), "rolled back");
            check(cows(w, a).size() == 1, "one cow is back: " + cows(w, a).size());
            check(!chest(level, h.absolutePos(CHEST)).getItem(0).isEmpty(), "the cell is home");
            keep(w, false, a, b);
            r[0] = run(server, m[0].id, true);
        }).thenWaitUntil(() -> ran(r[0])).thenExecute(() -> keep(w, true, a, b)).thenWaitUntil(() -> in(w, a, b)).thenExecute(() -> {
            same(looted, picture(w, a, b), "undone");
            check(cows(w, a).isEmpty(), "undone: no cow");
            chest(w, chestA).clearContent();
            keep(w, false, a, b);
            Backups.forget(server, m[0].id);
        }).thenSucceed();
    }
}
