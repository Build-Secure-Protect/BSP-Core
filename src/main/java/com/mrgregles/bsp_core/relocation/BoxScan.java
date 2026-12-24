package com.mrgregles.bsp_core.relocation;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

import javax.annotation.Nullable;
import java.util.function.Predicate;

/** Looks for blocks in a box quickly: a chunk section whose palette has no match is skipped whole ({@code maybeHas}). */
public final class BoxScan {
    private BoxScan() {}

    /** Every position in {@code box} whose block matches, in no set order. The box's chunks must be loaded. */
    public static java.util.List<BlockPos> all(ServerLevel level, Box box, Predicate<BlockState> match) {
        java.util.List<BlockPos> out = new java.util.ArrayList<>();
        scan(level, box, match, p -> {
            out.add(p);
            return false;
        });
        return out;
    }

    /** The first position in {@code box} whose block matches, or null. The box's chunks must be loaded. */
    @Nullable
    public static BlockPos find(ServerLevel level, Box box, Predicate<BlockState> match) {
        BlockPos[] first = new BlockPos[1];
        scan(level, box, match, p -> {
            first[0] = p;
            return true;
        });
        return first[0];
    }

    /** The first position in {@code box} whose block matches and which {@code where} accepts (a shaped move's cells), or null. */
    @javax.annotation.Nullable
    public static BlockPos find(ServerLevel level, Box box, Predicate<BlockState> match, Predicate<BlockPos> where) {
        BlockPos[] first = new BlockPos[1];
        scan(level, box, match, p -> {
            if (!where.test(p)) {
                return false;
            }
            first[0] = p;
            return true;
        });
        return first[0];
    }

    /** Calls {@code found} with each matching position until it returns true. */
    private static void scan(ServerLevel level, Box box, Predicate<BlockState> match, Predicate<BlockPos> found) {
        BlockPos min = box.min(), max = box.max();
        for (int cx = box.minChunkX(); cx <= box.maxChunkX(); cx++) {
            for (int cz = box.minChunkZ(); cz <= box.maxChunkZ(); cz++) {
                LevelChunk chunk = level.getChunk(cx, cz);
                for (int y = min.getY(); y <= max.getY(); y = ((y >> 4) + 1) << 4) {
                    LevelChunkSection section = chunk.getSection(chunk.getSectionIndex(y));
                    if (section.hasOnlyAir() || !section.maybeHas(match)) {
                        continue;
                    }
                    int y1 = Math.min(max.getY(), y | 15);
                    for (int yy = y; yy <= y1; yy++) {
                        for (int z = Math.max(min.getZ(), cz << 4); z <= Math.min(max.getZ(), (cz << 4) + 15); z++) {
                            for (int x = Math.max(min.getX(), cx << 4); x <= Math.min(max.getX(), (cx << 4) + 15); x++) {
                                if (match.test(section.getBlockState(x & 15, yy & 15, z & 15)) && found.test(new BlockPos(x, yy, z))) {
                                    return;
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
