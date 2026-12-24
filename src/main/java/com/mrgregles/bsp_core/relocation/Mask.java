package com.mrgregles.bsp_core.relocation;

import com.mrgregles.bsp_core.relocation.region.Region;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

import javax.annotation.Nullable;

/**
 * Which positions of a move's box go (RL-9b): those inside a Base Teleporter's region, a shape round its core. A move without one
 * takes the whole box. Written into the journal so a restore puts back the same positions.
 */
public record Mask(Region region, BlockPos core, Direction facing) {
    public boolean test(BlockPos pos) {
        return region.contains(core, facing, pos);
    }

    public boolean testLong(long pos) {
        return test(BlockPos.of(pos));
    }

    /** For the journal: "SHAPE a b c right up back x y z facing". */
    public String encode() {
        return region.shape().name() + " " + region.a() + " " + region.b() + " " + region.c() + " " + region.right() + " " + region.up() + " " + region.back()
                + " " + core.getX() + " " + core.getY() + " " + core.getZ() + " " + facing.getName();
    }

    @Nullable
    public static Mask decode(@Nullable String s) {
        if (s == null || s.isBlank()) {
            return null;
        }
        String[] p = s.trim().split(" ");
        Direction f = Direction.byName(p[10]);
        return new Mask(new Region(com.mrgregles.bsp_core.relocation.region.Shape.valueOf(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2]), Integer.parseInt(p[3]),
                Integer.parseInt(p[4]), Integer.parseInt(p[5]), Integer.parseInt(p[6])), new BlockPos(Integer.parseInt(p[7]), Integer.parseInt(p[8]), Integer.parseInt(p[9])),
                f == null ? Direction.NORTH : f);
    }
}
