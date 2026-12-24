package com.mrgregles.bsp_core.relocation;

import it.unimi.dsi.fastutil.bytes.ByteArrayList;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Updates the blocks on the faces of some boxes against their outside neighbours, a budget of face positions per call. Inside a
 * box nothing is updated: every block there was written with its neighbours and already matches them.
 *
 * <p>For each face position and each outward side, the outside block reshapes against the block now on the face and is told it
 * changed; on a box whose own blocks are new ({@code inward}), the face block also reshapes against its outside neighbour and is
 * told about it.
 */
final class FaceWaker {
    private record Side(Box box, boolean inward, @Nullable Capture was, @Nullable java.util.function.Predicate<BlockPos> shape) {
        /** Whether {@code q} went with the move: in the box, and in the shape when the move had one (RL-16 S13). */
        boolean inside(BlockPos q) {
            return box.contains(q) && (shape == null || shape.test(q));
        }
    }

    private final ServerLevel level;
    private final List<Side> sides = new ArrayList<>();
    private final LongArrayList faces = new LongArrayList();
    private final ByteArrayList which = new ByteArrayList();
    private int cursor;

    FaceWaker(ServerLevel level) {
        this.level = level;
    }

    /**
     * Adds the faces of {@code box}. {@code was}, when given, is what stood in the box before (the outside block is told which
     * block it lost); otherwise it is told the position held air.
     */
    FaceWaker add(Box box, boolean inward, @Nullable Capture was) {
        return add(box, inward, was, null);
    }

    /**
     * As {@link #add(Box, boolean, Capture)} for a move of only the positions {@code shape} holds (RL-16 S13): the faces are the moved
     * positions with a neighbour that did not move, inside the box as well as on its sides.
     */
    FaceWaker add(Box box, boolean inward, @Nullable Capture was, @Nullable java.util.function.Predicate<BlockPos> shape) {
        byte k = (byte) sides.size();
        Side side = new Side(box, inward, was, shape);
        sides.add(side);
        if (shape != null) {
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(), q = new BlockPos.MutableBlockPos();
            BlockPos lo = box.min(), hi = box.max();
            for (int y = lo.getY(); y <= hi.getY(); y++) {
                for (int z = lo.getZ(); z <= hi.getZ(); z++) {
                    for (int x = lo.getX(); x <= hi.getX(); x++) {
                        p.set(x, y, z);
                        if (!shape.test(p)) {
                            continue;
                        }
                        for (Direction d : Direction.values()) {
                            q.setWithOffset(p, d);
                            if (!side.inside(q)) {
                                faces.add(p.asLong());
                                which.add(k);
                                break;
                            }
                        }
                    }
                }
            }
            return this;
        }
        BlockPos min = box.min();
        BlockPos max = box.max();
        for (int y = min.getY(); y <= max.getY(); y++) {
            boolean yFace = y == min.getY() || y == max.getY();
            for (int z = min.getZ(); z <= max.getZ(); z++) {
                boolean zFace = z == min.getZ() || z == max.getZ();
                for (int x = min.getX(); x <= max.getX(); x++) {
                    if (yFace || zFace || x == min.getX() || x == max.getX()) {
                        faces.add(BlockPos.asLong(x, y, z));
                        which.add(k);
                    } else {
                        x = max.getX() - 1;
                    }
                }
            }
        }
        return this;
    }

    int size() {
        return faces.size();
    }

    boolean done() {
        return cursor >= faces.size();
    }

    /** Wakes up to {@code max} face positions; returns how many. */
    int run(int max) {
        int n = 0;
        while (n < max && cursor < faces.size()) {
            int k = cursor++;
            n++;
            Side side = sides.get(which.getByte(k));
            BlockPos pos = BlockPos.of(faces.getLong(k));
            for (Direction d : Direction.values()) {
                BlockPos q = pos.relative(d);
                if (side.inside(q)) {
                    continue;
                }
                BlockState here = level.getBlockState(pos);
                BlockState there = level.getBlockState(q);
                level.neighborShapeChanged(d.getOpposite(), here, q, pos, Block.UPDATE_CLIENTS, 511);
                Block was = side.was() == null ? Blocks.AIR
                        : side.was().state(side.box().index(pos.getX(), pos.getY(), pos.getZ())).getBlock();
                level.neighborChanged(q, was, pos);
                if (side.inward()) {
                    level.neighborShapeChanged(d, level.getBlockState(q), pos, q, Block.UPDATE_CLIENTS, 511);
                    level.neighborChanged(pos, there.getBlock(), q);
                }
            }
        }
        return n;
    }
}
