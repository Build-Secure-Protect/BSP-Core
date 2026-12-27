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

    /**
     * FR-6: what this mod keeps of {@code box} (the positions {@code inside}) outside its blocks, for a full rollback; null when it keeps
     * nothing there. {@code data} is the saved data of the place's block entities and mobs, which may name stores kept by id: those go in
     * a list {@code Stores}, each a tag with its id at {@code Id} ({@link Outside}). Throw when it can't be read: the move is then called off.
     */
    @Nullable
    default CompoundTag outside(ServerLevel level, Box box, java.util.function.Predicate<net.minecraft.core.BlockPos> inside, java.util.List<net.minecraft.nbt.Tag> data) {
        return null;
    }

    /**
     * FR-6: the blocks of {@code box} stand again as a copy has them; what {@link #outside} gave with that copy takes the place of what is
     * kept now, and entries for blocks that are not there any more go. {@code shift} covers what did not come home with {@link #moved}
     * and stands here from the copy alone; it is null at the place the base left. A store whose id was taken along by someone has a new id here already. Must be safe to call again.
     */
    default void outsideBack(ServerLevel level, Box box, java.util.function.Predicate<net.minecraft.core.BlockPos> inside, CompoundTag saved, @Nullable Shift shift) {
    }

    /**
     * A rollback or its undo is done with {@code box}, where it may have taken blocks away that a copy knows nothing of: entries kept for
     * places there with none of this mod's blocks on them any more go. Called whether or not the base had anything of this mod.
     */
    default void tidy(ServerLevel level, Box box, java.util.function.Predicate<net.minecraft.core.BlockPos> inside) {
    }

    /**
     * FR-6: whether the block entity of this saved data shares what is in it with blocks elsewhere (a linked storage). A rollback never
     * takes such contents back: the block comes home as it stands.
     */
    default boolean shared(CompoundTag tag) {
        return false;
    }

    /**
     * FR-6e: what in {@code data} names contents this mod keeps by something else than an id (a dank's frequency). A dank may be in
     * another mod's store, so {@link Outside#take} goes on while there is a new one.
     */
    default void outsideNames(net.minecraft.nbt.Tag data, java.util.function.Consumer<Object> found) {
    }

    /**
     * FR-6e: saved data that names every contents {@link #outsideBack} would write over with {@code saved}, though nothing in the place
     * may name them now; null when they all have ids. The copy an undo uses has to have those too.
     */
    @Nullable
    default net.minecraft.nbt.Tag outsideOver(CompoundTag saved) {
        return null;
    }

    /** FR-6e: what staff should know before {@code saved} is put back, a sentence for the preview; or null. */
    @Nullable
    default String outsideWarning(CompoundTag saved) {
        return null;
    }

    /**
     * FR-6g: whether blocks of this mod lead to places elsewhere that {@link #outside} reads whole (a machine's room). Such a place has to
     * be in memory with its mobs: while {@code wanted} is given, {@link #outside} only adds those it comes across to it, and reads the
     * ones that are in to find more.
     */
    default boolean hasPlaces() {
        return false;
    }

    default void asking(@Nullable java.util.Set<Box> wanted) {
    }

    /** FR-6: the mods (their ids) whose blocks {@link #outside} covers. */
    default java.util.List<String> outsideMods() {
        return java.util.List.of();
    }

    /** RL-A9i: an admin forgot a stopped move of {@code from}'s blocks: what {@link #note} would tell of them is dropped. */
    default void forgotten(net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> world, Box from) {
    }
}
