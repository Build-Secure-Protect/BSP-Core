package com.mrgregles.bsp_core.relocation.compat;

import com.mrgregles.bsp_core.relocation.RelocationHandler;
import com.mrgregles.bsp_core.relocation.Shift;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/**
 * Nuclear Science's chunk loader (RL-A9k, wider sweep). It keeps nine chunks loaded, each ticket in the name of a place 16 blocks from
 * the next (itself in the middle), so its tickets cannot be told by the place that owns them ({@link ForgeChunkTicketsHandler} leaves
 * this mod's alone). It asks for them as it is placed and lets them go as it is broken; a move does neither, so {@link #moved} has the
 * mod let the old place's go and ask for the new place's. A move stopped before that never touched them. Reflection only.
 */
public final class NuclearScienceHandler implements RelocationHandler {
    static final String MOD = "nuclearscience";
    private final Class<?> loader;
    private final Method update;

    public NuclearScienceHandler() {
        try {
            loader = Class.forName("nuclearscience.common.tile.TileChunkloader");
            update = loader.getDeclaredMethod("updateChunks", boolean.class, Level.class, BlockPos.class);
            update.setAccessible(true);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Nuclear Science is not the version BSP-Core's relocation knows (0.9)", e);
        }
    }

    @Override
    public String name() {
        return "Nuclear Science chunk loaders";
    }

    @Override
    public void moved(ServerLevel level, Shift shift) {
        ServerLevel there = shift.otherWorld() ? level.getServer().getLevel(shift.toDimension()) : level;
        if (there == null || !shift.carries()) {
            return;
        }
        List<BlockPos> now = new ArrayList<>();
        var to = shift.to();
        for (int cx = to.minChunkX(); cx <= to.maxChunkX(); cx++) {
            for (int cz = to.minChunkZ(); cz <= to.maxChunkZ(); cz++) {
                LevelChunk chunk = there.getChunk(cx, cz);
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    if (loader.isInstance(be) && shift.covers(be.getBlockPos().subtract(shift.offset()))) {
                        now.add(be.getBlockPos().immutable());
                    }
                }
            }
        }
        try {
            for (BlockPos p : now) {
                update.invoke(null, false, level, p.subtract(shift.offset()));
            }
            for (BlockPos p : now) { // after all were let go: two loaders may share a ticket
                update.invoke(null, true, there, p);
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** FR-7: a chunk loader put back from the backup asks for its chunks, as one that moved does. */
    @Override
    public net.minecraft.nbt.CompoundTag outside(ServerLevel level, com.mrgregles.bsp_core.relocation.Box box, java.util.function.Predicate<BlockPos> inside, List<net.minecraft.nbt.Tag> data) {
        return Reflect.standing(level, box, inside).stream().anyMatch(loader::isInstance) ? new net.minecraft.nbt.CompoundTag() : null;
    }

    @Override
    public void outsideBack(ServerLevel level, com.mrgregles.bsp_core.relocation.Box box, java.util.function.Predicate<BlockPos> inside, net.minecraft.nbt.CompoundTag saved,
                            @javax.annotation.Nullable Shift shift) {
        if (shift != null) {
            moved(level, shift);
        }
    }
}
