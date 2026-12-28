package com.mrgregles.bsp_core.plasma;

import com.mrgregles.bsp_core.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/**
 * An injector built into a machine: it serves the machine's block in front of it, so the machine finds and counts it like any injector
 * ({@link PlasmaBoost#rate}). Outside a finished machine it takes no plasma.
 */
public class PlasmaPortBlockEntity extends PlasmaInjectorBlockEntity {
    public PlasmaPortBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.PLASMA_PORT.get(), pos, state);
    }

    @Override
    public BlockPos target() {
        BlockState state = getBlockState();
        return state.hasProperty(PlasmaPortBlock.FACING) ? worldPosition.relative(state.getValue(PlasmaPortBlock.FACING).getOpposite()) : worldPosition;
    }

    @Override
    public boolean accepts(BlockPos from, BlockState state, Direction d) {
        return PlasmaPortBlock.joins(state, d);
    }

    @Override
    public int wanted() {
        return PlasmaPortBlock.inMachine(getBlockState()) ? super.wanted() : 0;
    }

    @Override
    public int steadyNeed() {
        return PlasmaPortBlock.inMachine(getBlockState()) ? super.steadyNeed() : -1;
    }
}
