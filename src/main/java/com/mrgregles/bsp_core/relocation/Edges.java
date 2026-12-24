package com.mrgregles.bsp_core.relocation;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * RL-A9j: what a handler needs to see whether the move being asked about ({@link RelocationHandlers#goes}) would cut one of its mod's
 * machines or networks in two at the edge of what goes. Only loaded chunks are read.
 */
public final class Edges {
    private Edges() {}

    /** The refusal's words for something cut at {@code at}. */
    public static String cut(String what, BlockPos at) {
        return "The " + what + " at " + at.toShortString() + " is cut by the edge of the box: move all of it or none.";
    }

    /** The block entity at {@code pos}, or null (also when its chunk is not loaded). */
    @Nullable
    public static BlockEntity at(ServerLevel level, BlockPos pos) {
        LevelChunk c = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        return c == null ? null : c.getBlockEntity(pos);
    }

    /** The block entities of {@code type} in {@code box} that go with the move being asked about. */
    public static List<BlockEntity> going(ServerLevel level, Box box, Class<?> type) {
        List<BlockEntity> out = new ArrayList<>();
        for (int cx = box.minChunkX(); cx <= box.maxChunkX(); cx++) {
            for (int cz = box.minChunkZ(); cz <= box.maxChunkZ(); cz++) {
                for (BlockEntity be : List.copyOf(level.getChunk(cx, cz).getBlockEntities().values())) {
                    if (type.isInstance(be) && RelocationHandlers.goes(box, be.getBlockPos())) {
                        out.add(be);
                    }
                }
            }
        }
        return out;
    }

    /** The positions touching {@code pos} that stay: beside it, or also at its edges and corners ({@code corners}). */
    public static List<BlockPos> staying(Box box, BlockPos pos, boolean corners) {
        List<BlockPos> out = new ArrayList<>();
        for (int x = -1; x <= 1; x++) {
            for (int y = -1; y <= 1; y++) {
                for (int z = -1; z <= 1; z++) {
                    int n = Math.abs(x) + Math.abs(y) + Math.abs(z);
                    if (n == 0 || n > 1 && !corners) {
                        continue;
                    }
                    BlockPos p = pos.offset(x, y, z);
                    if (!RelocationHandlers.goes(box, p)) {
                        out.add(p);
                    }
                }
            }
        }
        return out;
    }
}
