package com.mrgregles.bsp_core.relocation.machine;

import com.mrgregles.bsp_core.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

import javax.annotation.Nullable;

/**
 * What touches each side of a Base Teleporter block, for its joined look (RL-13b): {@link #NONE}, {@link #PART} (another part or a
 * core) or {@link #SAME} (the same kind of block). Two bits per side in {@link Direction} order. The casing is drawn only on sides with
 * nothing machine-like next to them, so placed parts share one shell; same-kind neighbours also join inside (one plasma body, a
 * shared shaft, joined ducts, one landing pad, a taller pylon). For a core the sides are its lower half's and up is above its top.
 */
public final class PartJoins {
    public static final int NONE = 0, PART = 1, SAME = 2;

    private PartJoins() {}

    /** The block's join kind: its {@link PartKind}, or the pylon or beacon (they join only their own kind), or null. */
    @Nullable
    private static Object kind(BlockState s) {
        PartKind k = PartKind.of(s);
        if (k != null) {
            return k;
        }
        Block b = s.getBlock();
        return b == ModBlocks.TELEPORT_PYLON.get() || b == ModBlocks.LANDING_BEACON.get() ? b : null;
    }

    public static int of(BlockGetter level, BlockPos pos) {
        BlockState self = level.getBlockState(pos);
        Object mine = kind(self);
        boolean core = self.getBlock() instanceof RelocationCoreBlock;
        if (core && self.getValue(RelocationCoreBlock.HALF) == DoubleBlockHalf.UPPER) {
            pos = pos.below();
        }
        int out = 0;
        for (Direction d : Direction.values()) {
            BlockPos at = core && d == Direction.UP ? pos.above(2) : pos.relative(d);
            Object other = kind(level.getBlockState(at));
            int code = other == null ? NONE : other == mine ? SAME : (mine instanceof PartKind && other instanceof PartKind) ? PART : NONE;
            out |= code << (d.ordinal() * 2);
        }
        return out;
    }

    public static int side(int joins, Direction d) {
        return (joins >> (d.ordinal() * 2)) & 3;
    }

    /** Something machine-like is on that side: the casing is not drawn there. */
    public static boolean joined(int joins, Direction d) {
        return side(joins, d) != NONE;
    }
}
