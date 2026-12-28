package com.mrgregles.bsp_core.relocation;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.lighting.LightEngine;

import javax.annotation.Nullable;

/**
 * Writes a block straight into its chunk, the way {@code LevelChunk.setBlockState} does, but without the block's own reaction to
 * being placed or removed ({@code onPlace}, {@code onRemove}): no drops, no TNT going off, no rail or redstone reshaping against
 * neighbours that have not arrived yet, no neighbour or shape updates. What the chunk itself needs is kept: heightmaps, light,
 * the section's empty flag, the change sent to players watching the chunk, points of interest (beds, workstations), and the chunk
 * marked for saving. A block entity standing at the position is taken away first, without dropping its contents.
 *
 * <p>The move engine uses this so a base is copied as it stands, then woken once at the end ({@link BlockMover}).
 */
public final class RawBlocks {
    private static final Heightmap.Types[] HEIGHTMAPS = {
            Heightmap.Types.MOTION_BLOCKING, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Heightmap.Types.OCEAN_FLOOR, Heightmap.Types.WORLD_SURFACE};

    private RawBlocks() {}

    /**
     * Whether {@code s} is nothing to move: air with no block entity. Some mods' blocks count as air yet hold data (Ender IO's light
     * nodes, which name their light): those go with a base like any block (RL-A5).
     */
    public static boolean empty(BlockState s) {
        return s.isAir() && !s.hasBlockEntity();
    }

    /** Puts {@code state} at {@code pos} (in {@code chunk}); returns the block that was there, or null when nothing changed. */
    @Nullable
    public static BlockState set(ServerLevel level, LevelChunk chunk, BlockPos pos, BlockState state) {
        int y = pos.getY();
        LevelChunkSection section = chunk.getSection(chunk.getSectionIndex(y));
        boolean wasEmpty = section.hasOnlyAir(); // a section of air-like blocks only (light nodes too) counts as empty
        int x = pos.getX() & 15;
        int z = pos.getZ() & 15;
        BlockState current = section.getBlockState(x, y & 15, z);
        if (current == state) {
            return null;
        }
        boolean hadBlockEntity = current.hasBlockEntity();
        if (hadBlockEntity) {
            net.minecraft.world.level.block.entity.BlockEntity be = chunk.getBlockEntities().get(pos);
            if (be != null) {
                RelocationHandlers.beforeRemove(level, pos.immutable(), be); // a mod that deletes data on removal is told this is a move
            }
        }
        BlockState old = section.setBlockState(x, y & 15, z, state);
        if (hadBlockEntity) {
            // RL-A9d: the block entity goes once its block has: a mod whose block entity updates its own block as it is removed (Create's
            // Redstone Link) would otherwise find the old block still there, and break it with drops while the move carries it too
            chunk.removeBlockEntity(pos);
        }
        for (Heightmap.Types type : HEIGHTMAPS) {
            chunk.getOrCreateHeightmapUnprimed(type).update(x, y, z, state);
        }
        boolean nowEmpty = section.hasOnlyAir();
        if (wasEmpty != nowEmpty) {
            level.getChunkSource().getLightEngine().updateSectionStatus(pos, nowEmpty);
        }
        if (LightEngine.hasDifferentLightProperties(chunk, pos, old, state)) {
            chunk.getSkyLightSources().update(chunk, x, y, z);
            level.getChunkSource().getLightEngine().checkBlock(pos);
        }
        chunk.setUnsaved(true);
        level.getChunkSource().blockChanged(pos);
        level.onBlockStateChange(pos, old, state);
        return old;
    }

    public static LevelChunk chunk(ServerLevel level, BlockPos pos) {
        return level.getChunk(pos.getX() >> 4, pos.getZ() >> 4);
    }

    /**
     * {@code be}, just given its data, is to be saved with its chunk and read again by comparators beside it. Chisels & Bits reads a
     * block's bits on another thread, and told of a change before they are in it counts none and takes the block away: it isn't told.
     */
    static void changed(net.minecraft.world.level.block.entity.BlockEntity be) {
        net.minecraft.resources.ResourceLocation type = net.minecraftforge.registries.ForgeRegistries.BLOCK_ENTITY_TYPES.getKey(be.getType());
        if (type != null && type.getNamespace().equals("chiselsandbits") && be.getLevel() != null) {
            be.getLevel().blockEntityChanged(be.getBlockPos());
            be.getLevel().updateNeighbourForOutputSignal(be.getBlockPos(), be.getBlockState().getBlock());
        } else {
            be.setChanged();
        }
    }
}
