package com.mrgregles.bsp_core.machine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;

/**
 * Render boxes for block entities whose drawing reaches past their own block. A box is the space the renderer really draws in:
 * the game skips the renderer when the box is out of view, and Entity Culling (in the pack) skips it when the box is hidden behind
 * blocks, so a box too small makes parts vanish at the screen's edge and a box too big draws what nobody can see.
 */
public final class RenderBoxes {
    private RenderBoxes() {}

    /**
     * A box given in a block's own model frame, in blocks, as its renderer draws it facing north (front toward -z, +x east), turned
     * to {@code facing} about the block's centre the way the renderers turn (north 0, east -90, south 180, west 90 degrees about +y),
     * and placed at {@code pos}.
     */
    public static AABB turned(BlockPos pos, Direction facing, double x0, double y0, double z0, double x1, double y1, double z1) {
        double ax0, az0, ax1, az1;
        switch (facing) {
            case SOUTH -> {
                ax0 = 1 - x1; ax1 = 1 - x0; az0 = 1 - z1; az1 = 1 - z0;
            }
            case EAST -> {
                ax0 = 1 - z1; ax1 = 1 - z0; az0 = x0; az1 = x1;
            }
            case WEST -> {
                ax0 = z0; ax1 = z1; az0 = 1 - x1; az1 = 1 - x0;
            }
            default -> {
                ax0 = x0; ax1 = x1; az0 = z0; az1 = z1;
            }
        }
        return new AABB(pos.getX() + ax0, pos.getY() + y0, pos.getZ() + az0, pos.getX() + ax1, pos.getY() + y1, pos.getZ() + az1);
    }
}
