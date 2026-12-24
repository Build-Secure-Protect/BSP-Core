package com.mrgregles.bsp_core.relocation.compat;

import com.mrgregles.bsp_core.relocation.Box;
import com.mrgregles.bsp_core.relocation.Edges;
import com.mrgregles.bsp_core.relocation.RelocationHandler;
import com.mrgregles.bsp_core.relocation.RelocationHandlers;
import com.mrgregles.bsp_core.relocation.Shift;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

/**
 * Mekanism in a relocation (RL-5c), by reflection.
 *
 * <p>Checked against Mekanism 10.4.16 with real moves: multiblocks (Dynamic Tank) re-form at the landing and take their contents
 * back from Mekanism's own cache, keyed by the structure's id that every block carries; universal cables form their network again.
 * Two things needed help:
 * <ul>
 *   <li><b>Bounding blocks</b> (the Digital Miner's, and every other machine bigger than one block) save their machine as an absolute
 *   position ({@code main}): rewritten when it is inside the box, or at the landing they named the old place and the machine's extra
 *   blocks did nothing.</li>
 *   <li><b>A multiblock's contents</b> reach its cache only on its master's tick, and only when they changed; when the move lifts the
 *   structure (which takes it apart, as breaking a block does) a change made since that tick would be lost. {@link #beforeRemove}
 *   saves it to the cache first.</li>
 * </ul>
 */
public final class MekanismHandler implements RelocationHandler {
    private final Class<?> multiblockTile;
    private final Method getMultiblock, getManager, isFormed, handleDirty;
    // RL-A9j
    private final Class<?> bounding;
    private final Method knowsMain, mainPos, getBounds, minPos, maxPos;

    public MekanismHandler() {
        try {
            multiblockTile = Class.forName("mekanism.common.tile.prefab.TileEntityMultiblock");
            getMultiblock = multiblockTile.getMethod("getMultiblock");
            getManager = multiblockTile.getMethod("getManager");
            Class<?> data = Class.forName("mekanism.common.lib.multiblock.MultiblockData");
            isFormed = data.getMethod("isFormed");
            bounding = Class.forName("mekanism.common.tile.TileEntityBoundingBlock");
            knowsMain = bounding.getMethod("hasReceivedCoords");
            mainPos = bounding.getMethod("getMainPos");
            getBounds = data.getMethod("getBounds");
            Class<?> cuboid = Class.forName("mekanism.common.lib.math.voxel.VoxelCuboid");
            minPos = cuboid.getMethod("getMinPos");
            maxPos = cuboid.getMethod("getMaxPos");
            handleDirty = Class.forName("mekanism.common.lib.multiblock.MultiblockManager").getMethod("handleDirtyMultiblock", data);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Mekanism is not the version BSP-Core's relocation knows (10.4)", e);
        }
    }

    @Override
    public String name() {
        return "Mekanism";
    }

    private static Object call(Method m, Object on, Object... args) {
        try {
            return m.invoke(on, args);
        } catch (InvocationTargetException e) {
            throw e.getCause() instanceof RuntimeException r ? r : new IllegalStateException(e.getCause());
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The machine a bounding block belongs to, or null. */
    @javax.annotation.Nullable
    private BlockPos main(@javax.annotation.Nullable BlockEntity be) {
        return bounding.isInstance(be) && (Boolean) call(knowsMain, be) ? (BlockPos) call(mainPos, be) : null;
    }

    /** The multiblock a block is part of while it is formed, or null. */
    @javax.annotation.Nullable
    private Object formed(@javax.annotation.Nullable BlockEntity be) {
        Object m = multiblockTile.isInstance(be) ? call(getMultiblock, be) : null;
        return m != null && (Boolean) call(isFormed, m) ? m : null;
    }

    /** RL-A9j (review A4.4): a machine bigger than one block, or a formed multiblock, cut by the edge refuses. */
    @Override
    public String refusal(ServerLevel level, Box from, Box to) {
        java.util.Set<Object> whole = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        for (BlockEntity be : Edges.going(level, from, BlockEntity.class)) {
            var id = net.minecraftforge.registries.ForgeRegistries.BLOCK_ENTITY_TYPES.getKey(be.getType());
            if (id == null || !(id.getNamespace().startsWith("mekanism") || id.getNamespace().equals("evolvedmekanism"))) {
                continue;
            }
            BlockPos at = be.getBlockPos(), main = main(be);
            if (main != null && !RelocationHandlers.goes(from, main)) {
                return Edges.cut("Mekanism machine", at);
            }
            Object m = formed(be);
            if (m != null && whole.add(m) && !goesWhole(from, m)) {
                return Edges.cut("Mekanism multiblock", at);
            }
            for (BlockPos p : Edges.staying(from, at, true)) {
                BlockEntity other = Edges.at(level, p);
                BlockPos its = main(other);
                if (its != null && RelocationHandlers.goes(from, its)) {
                    return Edges.cut("Mekanism machine", its);
                }
                Object o = formed(other);
                if (o != null && holds(o, at)) {
                    return Edges.cut("Mekanism multiblock", at);
                }
            }
        }
        return null;
    }

    private boolean goesWhole(Box from, Object multiblock) {
        Object b = call(getBounds, multiblock);
        for (BlockPos p : BlockPos.betweenClosed((BlockPos) call(minPos, b), (BlockPos) call(maxPos, b))) {
            if (!RelocationHandlers.goes(from, p)) {
                return false;
            }
        }
        return true;
    }

    private boolean holds(Object multiblock, BlockPos p) {
        Object b = call(getBounds, multiblock);
        return new net.minecraft.world.level.levelgen.structure.BoundingBox(p).intersects(
                net.minecraft.world.level.levelgen.structure.BoundingBox.fromCorners((BlockPos) call(minPos, b), (BlockPos) call(maxPos, b)));
    }

    @Override
    public void beforeRemove(ServerLevel level, BlockPos pos, BlockEntity be) {
        if (multiblockTile.isInstance(be)) {
            Object multiblock = call(getMultiblock, be);
            if (multiblock != null && (Boolean) call(isFormed, multiblock)) {
                call(handleDirty, call(getManager, be), multiblock); // what it holds now goes to its cache before it is taken apart
            }
        }
    }

    @Override
    public void rewrite(ServerLevel level, BlockState state, CompoundTag tag, Shift shift) {
        if (tag.getString("id").startsWith("mekanism") && tag.getBoolean("receivedCoords")) {
            shift.xyzPos(tag, "main"); // a bounding block's machine
        }
    }
}
