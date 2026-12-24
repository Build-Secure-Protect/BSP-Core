package com.mrgregles.bsp_core.relocation.machine;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/**
 * A Relocation Trigger. {@link #POWER} is the redstone it receives, for its look only (RL-13b2): its channels light up the faces one
 * row per three strengths and the lamp at the top at full. The core reads the signal itself ({@link com.mrgregles.bsp_core.relocation.run.RelocationRuns}).
 */
public class TriggerBlock extends RelocationPartEntityBlock {
    public static final IntegerProperty POWER = BlockStateProperties.POWER;

    public TriggerBlock() {
        super(PartKind.TRIGGER, com.mrgregles.bsp_core.registry.ModBlockEntities.RELOCATION_LINK);
        registerDefaultState(stateDefinition.any().setValue(POWER, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(POWER);
    }

    @Override
    public void neighborChanged(BlockState state, Level level, BlockPos pos, Block from, BlockPos fromPos, boolean moving) {
        super.neighborChanged(state, level, pos, from, fromPos, moving);
        update(state, level, pos);
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moving) {
        super.onPlace(state, level, pos, old, moving);
        update(state, level, pos);
    }

    private static void update(BlockState state, Level level, BlockPos pos) {
        if (level.isClientSide) {
            return;
        }
        int power = level.getBestNeighborSignal(pos);
        if (power != state.getValue(POWER)) {
            level.setBlock(pos, state.setValue(POWER, power), 2);
        }
    }
}
