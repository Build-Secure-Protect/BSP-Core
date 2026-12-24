package com.mrgregles.bsp_core.mixin;

import com.mrgregles.bsp_core.relocation.Freeze;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;

/** RL-A9d (loose end): a waterlogged block in a place a move holds gives no water, as {@link FrozenGiveMixin} for fluid sources. */
@Mixin(SimpleWaterloggedBlock.class)
public interface FrozenWaterloggedMixin {
    /**
     * @author BSP-Core
     * @reason Mixin cannot inject into an interface's method: this is Minecraft's own, with the guard before it.
     */
    @Overwrite
    default ItemStack pickupBlock(LevelAccessor level, BlockPos pos, BlockState state) {
        if (Freeze.guards(level, pos) || !state.getValue(BlockStateProperties.WATERLOGGED)) {
            return ItemStack.EMPTY;
        }
        level.setBlock(pos, state.setValue(BlockStateProperties.WATERLOGGED, false), 3);
        if (!state.canSurvive(level, pos)) {
            level.destroyBlock(pos, true);
        }
        return new ItemStack(Items.WATER_BUCKET);
    }
}
