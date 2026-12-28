package com.mrgregles.bsp_core.relocation;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.ticks.LevelChunkTicks;
import net.minecraft.world.ticks.ScheduledTick;
import net.minecraft.world.ticks.TickContainerAccess;

/**
 * Takes scheduled block and fluid ticks out of an area, instead of {@code LevelTicks.clearArea}. With the mod Canary (0.3.3) that call
 * throws, or leaves ticks behind, once a chunk has run some of the ticks due at one time (found with the whole pack, 2026-12-28): its
 * {@code LevelChunkTicks.removeIf} counts from the start of an array whose first entries are gone. Here each chunk's ticks are taken
 * out one by one, as the game itself does, and those outside the area are put back unchanged: same time, priority and order.
 */
public final class WaitingTicks {
    private WaitingTicks() {}

    /** Drops every scheduled block and fluid tick in {@code area}. A chunk that is not loaded is left alone. */
    public static void clear(ServerLevel level, BoundingBox area) {
        clearBlocks(level, area);
        clearFluids(level, area);
    }

    public static void clearBlocks(ServerLevel level, BoundingBox area) {
        for (LevelChunk chunk : chunks(level, area)) {
            clear(chunk.getBlockTicks(), area);
        }
    }

    public static void clearFluids(ServerLevel level, BoundingBox area) {
        for (LevelChunk chunk : chunks(level, area)) {
            clear(chunk.getFluidTicks(), area);
        }
    }

    public static void clearBlock(ServerLevel level, BlockPos at) {
        clearBlocks(level, new BoundingBox(at));
    }

    public static void clearFluid(ServerLevel level, BlockPos at) {
        clearFluids(level, new BoundingBox(at));
    }

    private static List<LevelChunk> chunks(ServerLevel level, BoundingBox area) {
        List<LevelChunk> out = new ArrayList<>();
        for (int cx = area.minX() >> 4; cx <= area.maxX() >> 4; cx++) {
            for (int cz = area.minZ() >> 4; cz <= area.maxZ() >> 4; cz++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
                if (chunk != null) {
                    out.add(chunk);
                }
            }
        }
        return out;
    }

    private static <T> void clear(TickContainerAccess<T> container, BoundingBox area) {
        if (!(container instanceof LevelChunkTicks<T> ticks) || ticks.getAll().noneMatch(t -> area.isInside(t.pos()))) {
            return;
        }
        List<ScheduledTick<T>> keep = new ArrayList<>();
        while (ticks.peek() != null) { // Canary's poll fails on an empty one
            ScheduledTick<T> t = ticks.poll();
            if (t != null && !area.isInside(t.pos())) {
                keep.add(t);
            }
        }
        keep.forEach(ticks::schedule);
    }
}
