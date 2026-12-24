package com.mrgregles.bsp_core.relocation;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;

/**
 * A box of whole blocks in one world, corners included. Positions inside are numbered from 0 to {@link #volume()} - 1, bottom layer
 * first, then by z, then by x, so counting up walks the box from the bottom and counting down from the top.
 */
public record Box(ResourceKey<Level> dimension, BlockPos min, BlockPos max) {

    public Box {
        min = min.immutable();
        max = max.immutable();
    }

    /** The box with corners {@code a} and {@code b}, in any order. */
    public static Box of(ResourceKey<Level> dimension, BlockPos a, BlockPos b) {
        return new Box(dimension,
                new BlockPos(Math.min(a.getX(), b.getX()), Math.min(a.getY(), b.getY()), Math.min(a.getZ(), b.getZ())),
                new BlockPos(Math.max(a.getX(), b.getX()), Math.max(a.getY(), b.getY()), Math.max(a.getZ(), b.getZ())));
    }

    public int sizeX() {
        return max.getX() - min.getX() + 1;
    }

    public int sizeY() {
        return max.getY() - min.getY() + 1;
    }

    public int sizeZ() {
        return max.getZ() - min.getZ() + 1;
    }

    public long volume() {
        return (long) sizeX() * sizeY() * sizeZ();
    }

    public boolean contains(int x, int y, int z) {
        return x >= min.getX() && x <= max.getX() && y >= min.getY() && y <= max.getY() && z >= min.getZ() && z <= max.getZ();
    }

    public boolean contains(BlockPos pos) {
        return contains(pos.getX(), pos.getY(), pos.getZ());
    }

    public boolean contains(ResourceKey<Level> dim, BlockPos pos) {
        return dimension.equals(dim) && contains(pos);
    }

    public boolean intersects(Box other) {
        return dimension.equals(other.dimension)
                && min.getX() <= other.max.getX() && max.getX() >= other.min.getX()
                && min.getY() <= other.max.getY() && max.getY() >= other.min.getY()
                && min.getZ() <= other.max.getZ() && max.getZ() >= other.min.getZ();
    }

    public Box offset(Vec3i by) {
        return new Box(dimension, min.offset(by), max.offset(by));
    }

    /** The number of {@code (x, y, z)}, which must be inside. */
    public int index(int x, int y, int z) {
        return ((y - min.getY()) * sizeZ() + (z - min.getZ())) * sizeX() + (x - min.getX());
    }

    /** Sets {@code into} to the position numbered {@code index} and returns it. */
    public BlockPos.MutableBlockPos pos(int index, BlockPos.MutableBlockPos into) {
        int sx = sizeX();
        int sz = sizeZ();
        int x = index % sx;
        int rest = index / sx;
        int z = rest % sz;
        int y = rest / sz;
        return into.set(min.getX() + x, min.getY() + y, min.getZ() + z);
    }

    public AABB aabb() {
        return new AABB(min.getX(), min.getY(), min.getZ(), max.getX() + 1, max.getY() + 1, max.getZ() + 1);
    }

    public BoundingBox boundingBox() {
        return new BoundingBox(min.getX(), min.getY(), min.getZ(), max.getX(), max.getY(), max.getZ());
    }

    public int minChunkX() {
        return min.getX() >> 4;
    }

    public int maxChunkX() {
        return max.getX() >> 4;
    }

    public int minChunkZ() {
        return min.getZ() >> 4;
    }

    public int maxChunkZ() {
        return max.getZ() >> 4;
    }

    @Override
    public String toString() {
        return dimension.location() + " " + min.toShortString() + " to " + max.toShortString();
    }
}
