package com.mrgregles.bsp_core.api.event;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraftforge.eventbus.api.Event;

import javax.annotation.Nullable;
import java.util.function.LongPredicate;

/**
 * Posted on the Forge bus ({@code MinecraftForge.EVENT_BUS}) on the server thread when a base relocation moves a box of blocks by an
 * offset within one world, or when an admin's restore puts one back. For mods that keep data about their blocks by position outside
 * the blocks (portal rows, shop rows, chunk tickets): BSP-Core copies each block and its block entity data as they stand and runs no
 * block's own place or removal code, so such data must follow the blocks from {@link Moved}. Blocks of the BSP sister mods are refused
 * until the mod says it handles them ({@code BspRelocation.handlesBlocksOf}).
 */
public abstract class RelocationEvent extends Event {
    private final MinecraftServer server;
    private final ResourceKey<Level> dimension;
    private ResourceKey<Level> toDimension;
    private final BlockPos min, max, offset;

    protected RelocationEvent(MinecraftServer server, ResourceKey<Level> dimension, BlockPos min, BlockPos max, BlockPos offset) {
        this.server = server;
        this.dimension = dimension;
        this.toDimension = dimension;
        this.min = min;
        this.max = max;
        this.offset = offset;
    }

    public MinecraftServer getServer() {
        return server;
    }

    /** The world the blocks leave (and, within one world, both places' world). */
    public ResourceKey<Level> getDimension() {
        return dimension;
    }

    /** The world the blocks land in: {@link #getDimension()} unless the move crosses to another world (since VERSION 2). */
    public ResourceKey<Level> getToDimension() {
        return toDimension;
    }

    /** Sets the landing's world (BSP-Core, when it posts the event). */
    public RelocationEvent landingIn(ResourceKey<Level> to) {
        this.toDimension = to;
        return this;
    }

    /** The lowest corner of the box the blocks leave (inclusive). */
    public BlockPos getMin() {
        return min;
    }

    /** The highest corner of the box the blocks leave (inclusive). */
    public BlockPos getMax() {
        return max;
    }

    /** How far the blocks go: a block at {@code p} goes to {@code p.offset(getOffset())}. */
    public BlockPos getOffset() {
        return offset;
    }

    /** Whether {@code pos} is inside the box the blocks leave. */
    public boolean contains(BlockPos pos) {
        return pos.getX() >= min.getX() && pos.getX() <= max.getX() && pos.getY() >= min.getY() && pos.getY() <= max.getY()
                && pos.getZ() >= min.getZ() && pos.getZ() <= max.getZ();
    }

    /**
     * Before a move starts (and again in the tick it reads the box): {@link #refuse} with a reason the admin or player reads, and the
     * move does not happen. Nothing has changed yet.
     */
    public static class Check extends RelocationEvent {
        @Nullable
        private String refusal;
        private LongPredicate goes = p -> true;

        public Check(MinecraftServer server, ResourceKey<Level> dimension, BlockPos min, BlockPos max, BlockPos offset) {
            super(server, dimension, min, max, offset);
        }

        /** Which positions of the box go (BSP-Core, when it posts the event). */
        public Check shaped(LongPredicate goes) {
            this.goes = goes;
            return this;
        }

        /**
         * Whether the block at {@code pos} goes with the move: a Base Teleporter's region may be a sphere, a cylinder or another shape
         * inside the box, and what stands in the box beside it stays. Only while the event is posted (since VERSION 4).
         */
        public boolean goes(BlockPos pos) {
            return contains(pos) && goes.test(pos.asLong());
        }

        /** Stops the move; the first reason given is the one shown. */
        public void refuse(String why) {
            if (refusal == null) {
                refusal = why;
            }
        }

        @Nullable
        public String getRefusal() {
            return refusal;
        }
    }

    /**
     * The blocks now stand at their new place, block entities loaded (their {@code onLoad} has run there and {@code setRemoved} at
     * the old place). Move what you keep by position for the positions {@link #isMoved} says went, from {@code p} to
     * {@code p.offset(getOffset())}. Must be safe to receive twice for the same blocks (an interrupted restore is run again): look
     * at what you hold, not at what you did before.
     */
    public static class Moved extends RelocationEvent {
        private final LongPredicate moved;
        private final boolean restore, replace;

        public Moved(MinecraftServer server, ResourceKey<Level> dimension, BlockPos min, BlockPos max, BlockPos offset, LongPredicate moved,
                     boolean restore, boolean replace) {
            super(server, dimension, min, max, offset);
            this.moved = moved;
            this.restore = restore;
            this.replace = replace;
        }

        /** Whether the block that stood at {@code pos} (an old position) went with the move. A restore can leave some behind. */
        public boolean isMoved(BlockPos pos) {
            return contains(pos) && moved.test(pos.asLong());
        }

        /** True when an admin's restore puts a move back (the blocks go from the landing to where they stood). */
        public boolean isRestore() {
            return restore;
        }

        /**
         * When your block registered itself at its new position as it loaded, which entry wins: true, the one kept at the old position
         * (the real one; drop the new one); false, the new position's (only for a restore of a move stopped before this event was
         * posted for it: the old entries never left, and what the landing made is to be dropped).
         */
        public boolean oldEntryWins() {
            return replace;
        }
    }
}
