package com.mrgregles.bsp_core.relocation;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.ticks.LevelChunkTicks;
import net.minecraft.world.ticks.ScheduledTick;
import net.minecraft.world.ticks.TickContainerAccess;
import net.minecraft.world.ticks.TickPriority;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Everything in a box at one moment: block states, block entity data ({@code saveWithFullMetadata}) and the scheduled block and
 * fluid ticks with the time each had left. {@link #take} reads it all in one tick, so nothing in the box can change between reading
 * one block and the next (a hopper moving an item from a chest already read into one not read yet would copy that item).
 *
 * <p>The block entities are then lifted out of the world in the same tick ({@link #lift}): their data lives only here until the
 * landing gets it, so no pipe, hopper or player can take from the old copy while the move runs.
 */
public final class Capture {
    /** A scheduled tick and the game ticks it had left when the box was read. */
    public record Tick<T>(T type, BlockPos pos, long left, TickPriority priority, long subTickOrder) {}

    private static final Comparator<Tick<?>> ORDER = Comparator.<Tick<?>>comparingLong(Tick::left)
            .thenComparing(Tick::priority).thenComparingLong(Tick::subTickOrder);

    public final Box box;
    public final long gameTime;
    /** One state per position of the box, by {@link Box#index}; null is air. */
    final BlockState[] states;
    /** Block entity data by position number, with the old position still in it. */
    final Int2ObjectOpenHashMap<CompoundTag> blockEntities = new Int2ObjectOpenHashMap<>();
    final List<Tick<Block>> blockTicks = new ArrayList<>();
    final List<Tick<Fluid>> fluidTicks = new ArrayList<>();
    int nonAir;

    Capture(Box box, long gameTime) {
        this(box, gameTime, box.volume());
    }

    /** {@code positions}: how many block states it can hold (0 for ticks only). */
    private Capture(Box box, long gameTime, long positions) {
        this.box = box;
        this.gameTime = gameTime;
        if (positions > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("box too big: " + positions);
        }
        this.states = new BlockState[(int) positions];
    }

    public BlockState state(int index) {
        BlockState s = states[index];
        return s == null ? Blocks.AIR.defaultBlockState() : s;
    }

    /** Block entity data saved at position {@code index}, or null. */
    @javax.annotation.Nullable
    public CompoundTag blockEntity(int index) {
        return blockEntities.get(index);
    }

    public int nonAir() {
        return nonAir;
    }

    public int blockEntityCount() {
        return blockEntities.size();
    }

    public int scheduledTicks() {
        return blockTicks.size() + fluidTicks.size();
    }

    /** Reads every block, block entity and scheduled tick in {@code box}; the box's chunks must be loaded. */
    public static Capture take(ServerLevel level, Box box) {
        Capture c = new Capture(box, level.getGameTime());
        IntArrayList withEntity = new IntArrayList();
        BlockPos min = box.min();
        BlockPos max = box.max();
        for (int cx = box.minChunkX(); cx <= box.maxChunkX(); cx++) {
            for (int cz = box.minChunkZ(); cz <= box.maxChunkZ(); cz++) {
                LevelChunk chunk = level.getChunk(cx, cz);
                int x0 = Math.max(min.getX(), cx << 4);
                int x1 = Math.min(max.getX(), (cx << 4) + 15);
                int z0 = Math.max(min.getZ(), cz << 4);
                int z1 = Math.min(max.getZ(), (cz << 4) + 15);
                for (int y = min.getY(); y <= max.getY(); y++) {
                    LevelChunkSection section = chunk.getSection(chunk.getSectionIndex(y));
                    // RL-A9f (review A1.6): a section of air-like blocks only (Ender IO's light nodes) counts as air, yet has some to take
                    if (section.hasOnlyAir() && !section.maybeHas(BlockState::hasBlockEntity)) {
                        continue;
                    }
                    for (int z = z0; z <= z1; z++) {
                        for (int x = x0; x <= x1; x++) {
                            BlockState s = section.getBlockState(x & 15, y & 15, z & 15);
                            if (RawBlocks.empty(s)) {
                                continue;
                            }
                            int i = box.index(x, y, z);
                            c.states[i] = s;
                            c.nonAir += s.isAir() ? 0 : 1; // an air-like block with data (a light node) goes, but is not counted
                            if (s.hasBlockEntity()) {
                                withEntity.add(i);
                            }
                        }
                    }
                }
                c.takeTicks(chunk.getBlockTicks(), c.blockTicks);
                c.takeTicks(chunk.getFluidTicks(), c.fluidTicks);
            }
        }
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int k = 0; k < withEntity.size(); k++) {
            int i = withEntity.getInt(k);
            BlockEntity be = level.getBlockEntity(box.pos(i, at));
            if (be != null) {
                c.blockEntities.put(i, be.saveWithFullMetadata());
            }
        }
        c.blockTicks.sort(ORDER);
        c.fluidTicks.sort(ORDER);
        return c;
    }

    private <T> void takeTicks(TickContainerAccess<T> container, List<Tick<T>> into) {
        if (container instanceof LevelChunkTicks<T> ticks) {
            ticks.getAll().filter(t -> box.contains(t.pos())).forEach(t -> into.add(
                    new Tick<>(t.type(), t.pos().immutable(), t.triggerTick() - gameTime, t.priority(), t.subTickOrder())));
        }
    }

    /**
     * Takes what was read out of the old place: the scheduled ticks are cleared, and each block entity is removed (without dropping
     * anything) and its block set to air. The rest of the old blocks stay until the landing is built, then are cleared.
     */
    void lift(ServerLevel level, @javax.annotation.Nullable Mask mask) {
        level.getBlockTicks().clearArea(box.boundingBox());
        level.getFluidTicks().clearArea(box.boundingBox());
        if (mask != null) {
            // the box's ticks are cleared as a whole: the ones outside the region stay where they were
            long now = level.getGameTime();
            for (Tick<net.minecraft.world.level.block.Block> t : blockTicks) {
                if (!mask.test(t.pos())) {
                    queueBlockTick(level, t, t.pos(), now);
                }
            }
            for (Tick<net.minecraft.world.level.material.Fluid> t : fluidTicks) {
                if (!mask.test(t.pos())) {
                    queueFluidTick(level, t, t.pos(), now);
                }
            }
        }
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        BlockState air = Blocks.AIR.defaultBlockState();
        for (int i : blockEntities.keySet()) {
            box.pos(i, at);
            BlockPos pos = at.immutable();
            if (mask == null || mask.test(pos)) {
                RawBlocks.set(level, RawBlocks.chunk(level, pos), pos, air);
            }
        }
    }

    /**
     * The scheduled block and fluid ticks in {@code box} as they stand now, with the time each has left (a restore brings a block home
     * from the landing with the ticks it has there). The box's chunks must be loaded.
     */
    static void ticksIn(ServerLevel level, Box box, List<Tick<Block>> blocks, List<Tick<Fluid>> fluids) {
        Capture c = new Capture(box, level.getGameTime(), 0);
        for (int cx = box.minChunkX(); cx <= box.maxChunkX(); cx++) {
            for (int cz = box.minChunkZ(); cz <= box.maxChunkZ(); cz++) {
                LevelChunk chunk = level.getChunk(cx, cz);
                c.takeTicks(chunk.getBlockTicks(), blocks);
                c.takeTicks(chunk.getFluidTicks(), fluids);
            }
        }
        blocks.sort(ORDER);
        fluids.sort(ORDER);
    }

    /**
     * Clears the scheduled ticks of {@code c}'s box in {@code level}, keeping those outside {@code inside} (null: clears all): a landing's
     * ticks, read with it ({@code c}), before the move builds over it.
     */
    static void clearTicks(ServerLevel level, Capture c, @javax.annotation.Nullable java.util.function.Predicate<BlockPos> inside) {
        level.getBlockTicks().clearArea(c.box.boundingBox());
        level.getFluidTicks().clearArea(c.box.boundingBox());
        if (inside != null) {
            long now = level.getGameTime();
            for (Tick<Block> t : c.blockTicks) {
                if (!inside.test(t.pos())) {
                    queueBlockTick(level, t, t.pos(), now);
                }
            }
            for (Tick<Fluid> t : c.fluidTicks) {
                if (!inside.test(t.pos())) {
                    queueFluidTick(level, t, t.pos(), now);
                }
            }
        }
    }

    /**
     * Queues {@code t} at {@code at} with the time it had left. A chunk's ticks are saved with it, but queueing one does not mark the chunk
     * as changed: had the world been saved since the last block was set, the tick would be lost with the next restart (2026-12-24).
     */
    static void queueBlockTick(ServerLevel level, Tick<Block> t, BlockPos at, long now) {
        level.getBlockTicks().schedule(reschedule(t, at, now, level.nextSubTickCount()));
        toBeSaved(level, at);
    }

    /** {@link #queueBlockTick} for a fluid. */
    static void queueFluidTick(ServerLevel level, Tick<Fluid> t, BlockPos at, long now) {
        level.getFluidTicks().schedule(reschedule(t, at, now, level.nextSubTickCount()));
        toBeSaved(level, at);
    }

    /** Marks the chunk of {@code pos} as changed, so the next save writes it. */
    static void toBeSaved(ServerLevel level, BlockPos pos) {
        RawBlocks.chunk(level, pos).setUnsaved(true);
    }

    /** Same order as when read, with the remaining times measured from {@code now}. */
    static <T> ScheduledTick<T> reschedule(Tick<T> t, BlockPos pos, long now, long subTick) {
        return new ScheduledTick<>(t.type(), pos, now + Math.max(1, t.left()), t.priority(), subTick);
    }
}
