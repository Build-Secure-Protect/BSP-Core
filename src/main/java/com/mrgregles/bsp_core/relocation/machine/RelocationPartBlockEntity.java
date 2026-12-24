package com.mrgregles.bsp_core.relocation.machine;

import com.mrgregles.bsp_core.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * Holds only who placed it, and lets a renderer draw the moving parts of a Stability Anchor (its gyro), a Warp Coil (its pulsing rings) and a
 * Teleport Pylon (its floating cap and beam) (RL-13b2). It never ticks.
 */
public class RelocationPartBlockEntity extends PartBlockEntity {
    public RelocationPartBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.RELOCATION_PART.get(), pos, state);
    }

    @Override
    public AABB getRenderBoundingBox() {
        // the pylon's cap and beam stand above it; the anchor's gyro and the coil's rings keep to their block
        return new AABB(worldPosition).expandTowards(0, getBlockState().is(com.mrgregles.bsp_core.registry.ModBlocks.TELEPORT_PYLON.get()) ? 1.2 : 0, 0);
    }
}
