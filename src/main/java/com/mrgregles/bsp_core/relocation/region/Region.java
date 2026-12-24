package com.mrgregles.bsp_core.relocation.region;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;

/**
 * A Base Teleporter's region (RL-7, Q26/Q68): a shape, its sizes, and an offset of its centre from the core, all in the core's own
 * frame (right, up, back from the way it faces), so the region turns with the core.
 *
 * <p>Inside, the region is a grid of {@code nx} by {@code ny} by {@code nz} cells (across, up, along) centred on the core plus the
 * offset; a cell's centre sits at {@code i + 0.5 - n / 2} on each axis. Every shape is convex, so each column (one cell across and
 * along) holds one unbroken run of cells, {@link #run}; volume, surface and the walks all go column by column.
 */
public record Region(Shape shape, int a, int b, int c, int right, int up, int back) {
    private static final double ROOT3 = Math.sqrt(3);

    public static Region defaults() {
        return new Region(Shape.BOX, 16, 16, 16, 0, 7, 0);
    }

    /** Cells across (the core's right). */
    public int nx() {
        return switch (shape) {
            case BOX -> a;
            case CYLINDER_V, CYLINDER_H, SPHERE -> a;
            case HEX_V, HEX_H -> (int) Math.round(a * 2 / ROOT3);
        };
    }

    /** Cells up. */
    public int ny() {
        return switch (shape) {
            case BOX -> b;
            case CYLINDER_V, HEX_V -> b;
            case CYLINDER_H, SPHERE, HEX_H -> a;
        };
    }

    /** Cells along (the core's facing). */
    public int nz() {
        return switch (shape) {
            case BOX -> c;
            case CYLINDER_V, SPHERE, HEX_V -> a;
            case CYLINDER_H, HEX_H -> b;
        };
    }

    private static double at(int i, int n) {
        return i + .5 - n / 2.0;
    }

    /** The run of cells up column ({@code i}, {@code k}) holds, as {lowest, highest}, or null when it holds none. */
    public int[] run(int i, int k) {
        int ny = ny();
        double u = at(i, nx()), w = at(k, nz()), r = a / 2.0, half;
        switch (shape) {
            case BOX -> half = Double.MAX_VALUE;
            case CYLINDER_V -> half = u * u + w * w <= r * r ? Double.MAX_VALUE : -1;
            case HEX_V -> half = Math.abs(w) <= r && Math.abs(w) / 2 + Math.abs(u) * ROOT3 / 2 <= r ? Double.MAX_VALUE : -1;
            case SPHERE -> half = r * r - u * u - w * w >= 0 ? Math.sqrt(r * r - u * u - w * w) : -1;
            case CYLINDER_H -> half = r * r - u * u >= 0 ? Math.sqrt(r * r - u * u) : -1;
            case HEX_H -> half = Math.min(r, a - ROOT3 * Math.abs(u));
            default -> half = -1;
        }
        if (half < 0) {
            return null;
        }
        // cells whose centre v = j + .5 - ny/2 has |v| <= half
        int lo = (int) Math.ceil(ny / 2.0 - .5 - half - 1e-9), hi = (int) Math.floor(ny / 2.0 - .5 + half + 1e-9);
        lo = Math.max(0, lo);
        hi = Math.min(ny - 1, hi);
        return lo > hi ? null : new int[]{lo, hi};
    }

    /** Whether cell ({@code i}, {@code j}, {@code k}) is inside. */
    public boolean inside(int i, int j, int k) {
        if (i < 0 || k < 0 || j < 0 || i >= nx() || j >= ny() || k >= nz()) {
            return false;
        }
        int[] r = run(i, k);
        return r != null && j >= r[0] && j <= r[1];
    }

    /** Cells inside. */
    public long volume() {
        long v = 0;
        for (int i = 0; i < nx(); i++) {
            for (int k = 0; k < nz(); k++) {
                int[] r = run(i, k);
                v += r == null ? 0 : r[1] - r[0] + 1;
            }
        }
        return v;
    }

    /** Cells inside with a side open to the outside (the outer layer): the surface the pylon rule counts (Q67). */
    public long surface() {
        long s = 0;
        for (int i = 0; i < nx(); i++) {
            for (int k = 0; k < nz(); k++) {
                int[] r = run(i, k);
                if (r == null) {
                    continue;
                }
                // a cell is inner when its column's run goes on above and below it and every side column's run covers it
                int lo = r[0] + 1, hi = r[1] - 1;
                for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                    int[] n = (i + d[0] < 0 || k + d[1] < 0 || i + d[0] >= nx() || k + d[1] >= nz()) ? null : run(i + d[0], k + d[1]);
                    if (n == null) {
                        lo = 1;
                        hi = 0;
                        break;
                    }
                    lo = Math.max(lo, n[0]);
                    hi = Math.min(hi, n[1]);
                }
                s += (r[1] - r[0] + 1) - Math.max(0, hi - lo + 1);
            }
        }
        return s;
    }

    /** Q67: pylons needed, one per 256 blocks of surface, at least 4. */
    public int pylonsNeeded() {
        return (int) Math.max(4, (surface() + 255) / 256);
    }

    /** The largest side of the grid (Q29 caps it). */
    public int longestSide() {
        return Math.max(nx(), Math.max(ny(), nz()));
    }

    // ---- the core's frame: right, up and back from the way the core faces
    private static Direction right(Direction facing) {
        return facing.getClockWise();
    }

    /** The world position of cell ({@code i}, {@code j}, {@code k}) for a core at {@code core} facing {@code facing}. */
    public BlockPos world(BlockPos core, Direction facing, int i, int j, int k) {
        int x = right + i - nx() / 2, y = up + j - ny() / 2, z = back + k - nz() / 2;
        Direction r = right(facing), bk = facing.getOpposite();
        return core.offset(r.getStepX() * x + bk.getStepX() * z, y, r.getStepZ() * x + bk.getStepZ() * z);
    }

    /** The cell holding {@code pos}, as {i, j, k} (maybe outside the grid). */
    public int[] cell(BlockPos core, Direction facing, BlockPos pos) {
        int dx = pos.getX() - core.getX(), dy = pos.getY() - core.getY(), dz = pos.getZ() - core.getZ();
        Direction r = right(facing), bk = facing.getOpposite();
        int x = dx * r.getStepX() + dz * r.getStepZ(), z = dx * bk.getStepX() + dz * bk.getStepZ();
        return new int[]{x - right + nx() / 2, dy - up + ny() / 2, z - back + nz() / 2};
    }

    public boolean contains(BlockPos core, Direction facing, BlockPos pos) {
        int[] c = cell(core, facing, pos);
        return inside(c[0], c[1], c[2]);
    }

    /**
     * Q67: whether {@code pos} stands within one block inside the outer surface: inside, and two steps along some axis leave the
     * region.
     */
    public boolean nearSurface(BlockPos core, Direction facing, BlockPos pos) {
        int[] c = cell(core, facing, pos);
        if (!inside(c[0], c[1], c[2])) {
            return false;
        }
        for (int s = 1; s <= 2; s++) {
            if (!inside(c[0] + s, c[1], c[2]) || !inside(c[0] - s, c[1], c[2]) || !inside(c[0], c[1] + s, c[2]) || !inside(c[0], c[1] - s, c[2])
                    || !inside(c[0], c[1], c[2] + s) || !inside(c[0], c[1], c[2] - s)) {
                return true;
            }
        }
        return false;
    }

    /** The smallest and largest world corners of the grid, as {min, max}. */
    public BlockPos[] bounds(BlockPos core, Direction facing) {
        BlockPos p = world(core, facing, 0, 0, 0), q = world(core, facing, nx() - 1, ny() - 1, nz() - 1);
        return new BlockPos[]{new BlockPos(Math.min(p.getX(), q.getX()), Math.min(p.getY(), q.getY()), Math.min(p.getZ(), q.getZ())),
                new BlockPos(Math.max(p.getX(), q.getX()), Math.max(p.getY(), q.getY()), Math.max(p.getZ(), q.getZ()))};
    }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putString("Shape", shape.name());
        t.putIntArray("Size", new int[]{a, b, c});
        t.putIntArray("Offset", new int[]{right, up, back});
        return t;
    }

    public static Region load(CompoundTag t) {
        if (!t.contains("Shape")) {
            return defaults();
        }
        Shape s;
        try {
            s = Shape.valueOf(t.getString("Shape"));
        } catch (IllegalArgumentException e) {
            s = Shape.BOX;
        }
        int[] z = t.getIntArray("Size"), o = t.getIntArray("Offset");
        if (z.length != 3 || o.length != 3) {
            return defaults();
        }
        return new Region(s, z[0], z[1], z[2], o[0], o[1], o[2]);
    }
}
