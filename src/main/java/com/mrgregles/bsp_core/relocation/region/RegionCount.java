package com.mrgregles.bsp_core.relocation.region;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * One core's count of its region (RL-7): every block that is not air (Q28: water and lava count), walked a column at a time over
 * ticks, and the pylons standing near the surface (Q67). Kept up to date after the walk by every block change inside the region
 * ({@link RegionCounts#changed}): a change in a column already walked moves the count by one; a later column is still to be walked.
 */
public final class RegionCount {
    public final BlockPos core;
    public final Direction facing;
    public final Region region;
    private final BlockPos min, max;
    private final long volume, surface;
    private int column;
    private long count;
    private boolean waiting;
    private final Set<BlockPos> pylons = new LinkedHashSet<>();

    RegionCount(BlockPos core, Direction facing, Region region) {
        this.core = core.immutable();
        this.facing = facing;
        this.region = region;
        BlockPos[] b = region.bounds(core, facing);
        this.min = b[0];
        this.max = b[1];
        this.volume = region.volume();
        this.surface = region.surface();
    }

    public long volume() {
        return volume;
    }

    public long surface() {
        return surface;
    }

    /** Whether every column has been walked. */
    public boolean complete() {
        return column >= region.nx() * region.nz();
    }

    /** Whether the walk is waiting on an unloaded part of the region. */
    public boolean waiting() {
        return waiting && !complete();
    }

    /** Blocks counted so far (all of them once {@link #complete()}). */
    public long count() {
        return count;
    }

    boolean holds(BlockPos p) {
        return p.getX() >= min.getX() && p.getX() <= max.getX() && p.getY() >= min.getY() && p.getY() <= max.getY()
                && p.getZ() >= min.getZ() && p.getZ() <= max.getZ() && region.contains(core, facing, p);
    }

    private boolean walked(BlockPos p) {
        int[] c = region.cell(core, facing, p);
        return c[0] * region.nz() + c[2] < column;
    }

    /** Walks whole columns until about {@code budget} cells are read; returns the cells read. */
    int step(ServerLevel level, int budget) {
        int used = 0, total = region.nx() * region.nz();
        waiting = false;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        while (column < total && used < budget) {
            int i = column / region.nz(), k = column % region.nz();
            int[] r = region.run(i, k);
            if (r != null) {
                BlockPos foot = region.world(core, facing, i, r[0], k);
                if (!level.isLoaded(foot)) {
                    waiting = true;
                    return Math.max(used, 1);
                }
                for (int j = r[0]; j <= r[1]; j++) {
                    BlockPos p = region.world(core, facing, i, j, k);
                    m.set(p);
                    BlockState s = level.getBlockState(m);
                    if (!s.isAir()) {
                        count++;
                    }
                    if (s.getBlock() instanceof TeleportPylonBlock) {
                        notePylon(level, p);
                    }
                }
                used += r[1] - r[0] + 1;
            }
            column++;
            used++;
        }
        return used;
    }

    private void notePylon(ServerLevel level, BlockPos p) {
        boolean bottom = level.getBlockState(p).getBlock() instanceof TeleportPylonBlock && !(level.getBlockState(p.below()).getBlock() instanceof TeleportPylonBlock);
        if (bottom && region.nearSurface(core, facing, p)) {
            pylons.add(p.immutable());
        } else {
            pylons.remove(p);
        }
    }

    /** A block changed at {@code pos} inside the region. */
    void changed(ServerLevel level, BlockPos pos, BlockState old, BlockState now) {
        if (!walked(pos)) {
            return; // the walk will read it when it gets there
        }
        count += (now.isAir() ? 0 : 1) - (old.isAir() ? 0 : 1);
        if (old.getBlock() instanceof TeleportPylonBlock || now.getBlock() instanceof TeleportPylonBlock) {
            for (BlockPos p : new BlockPos[]{pos, pos.above()}) {
                if (holds(p) && walked(p)) {
                    notePylon(level, p);
                }
            }
        }
    }

    // ---- the pylon rule (Q67) and readout (Q31)

    /** Pylons needed: one per 256 blocks of surface, at least 4. */
    public int pylonsNeeded() {
        return (int) Math.max(4, (surface + 255) / 256); // as Region.pylonsNeeded(), from the surface worked out once
    }

    public List<BlockPos> pylons() {
        return new ArrayList<>(pylons);
    }

    public int pylonsStanding() {
        return pylons.size();
    }

    /** Pylons that can fall before the jump cancels: standing minus needed (negative when short). */
    public int canLose() {
        return pylonsStanding() - pylonsNeeded();
    }

    /** The quarters round the core, seen from above, with no pylon: 0 = north-west, 1 = north-east, 2 = south-west, 3 = south-east. */
    public List<Integer> emptyQuarters() {
        boolean[] has = new boolean[4];
        for (BlockPos p : pylons) {
            has[quarter(p)] = true;
        }
        List<Integer> out = new ArrayList<>();
        for (int q = 0; q < 4; q++) {
            if (!has[q]) {
                out.add(q);
            }
        }
        return out;
    }

    int quarter(BlockPos p) {
        return (p.getX() >= core.getX() ? 1 : 0) + (p.getZ() >= core.getZ() ? 2 : 0);
    }

    /** Whether the pylons are enough: as many as needed and one in each quarter. */
    public boolean pylonsOk() {
        return canLose() >= 0 && emptyQuarters().isEmpty();
    }
}
