package com.mrgregles.bsp_core.mixin;

import com.mrgregles.bsp_core.relocation.Freeze;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.PowderSnowBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** RL-A9d (review A1.1): a fluid source or powder snow in a place a move holds gives nothing to a bucket, a dispenser or a pump (it would give, then stay). */
@Mixin({LiquidBlock.class, PowderSnowBlock.class})
public abstract class FrozenGiveMixin {
    @Inject(method = "pickupBlock", at = @At("HEAD"), cancellable = true)
    private void bsp_core$frozenPickup(LevelAccessor level, BlockPos pos, BlockState state, CallbackInfoReturnable<ItemStack> cir) {
        if (Freeze.guards(level, pos)) {
            cir.setReturnValue(ItemStack.EMPTY);
        }
    }
}
