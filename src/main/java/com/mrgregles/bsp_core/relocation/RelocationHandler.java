package com.mrgregles.bsp_core.relocation;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;

/**
 * What one mod's blocks need when a relocation moves them ({@link RelocationHandlers}). The move engine copies blocks and block
 * entity data as they stand and runs no block's own place or removal code, so anything a mod keeps by position outside the block
 * (ledgers, network rows, chunk holds, links to other blocks) is this handler's to move.
 */
public interface RelocationHandler {
    /** A short name for the log. */
    String name();

    /** Why the blocks in {@code from} may not move to {@code to} now, in words for the player or admin; null when they may. */
    @Nullable
    default String refusal(ServerLevel level, Box from, Box to) {
        return null;
    }

    /**
     * The engine is about to take the block entity {@code be} out of {@code pos} (its block moves, or the restore swaps it). Its own
     * removal code runs next ({@code setRemoved}): a mod that deletes data kept elsewhere when its block is removed can say here that
     * this is not a removal (the data then follows in {@link #moved}).
     */
    default void beforeRemove(ServerLevel level, net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.entity.BlockEntity be) {
    }

    /**
     * The saved data of a block entity about to load {@code shift.offset()} away (a copy: change it freely). Positions in it that went
     * with the move ({@link Shift#covers}) are written as they are now; others stay. Not called for data put back from a backup.
     */
    default void rewrite(ServerLevel level, BlockState state, CompoundTag tag, Shift shift) {
    }

    /**
     * The blocks {@code shift} covers now stand at their new place, block entities loaded: what is kept by position follows them.
     * Called once at the end of a move's building tick and once at the end of a restore's putting back; must be safe to call again
     * for blocks it already moved (an interrupted restore is run again).
     */
    default void moved(ServerLevel level, Shift shift) {
    }

    /**
     * RL-A7e: what this handler noted in memory as the blocks of {@code from} were lifted out ({@link #beforeRemove}) and gives them
     * at their landing in {@link #moved}: kept in the move's journal, so a restore of a move that stopped before the landing was built
     * (a server that died) can give it back at home ({@link #restoreNote}). Null: nothing.
     */
    @javax.annotation.Nullable
    default CompoundTag note(ServerLevel level, Box from) {
        return null;
    }

    /**
     * RL-A7e: a restore of a move that stopped before its landing was built has put {@code home}'s blocks back (block entities loaded):
     * what this handler noted as they were lifted ({@link #note}) is given back to them. Must be safe to call again (an interrupted
     * restore is run again).
     */
    default void restoreNote(ServerLevel level, Box home, CompoundTag note) {
    }

    /** RL-A9i: an admin forgot a stopped move of {@code from}'s blocks: what {@link #note} would tell of them is dropped. */
    default void forgotten(net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> world, Box from) {
    }
}
