package com.mrgregles.bsp_core.mixin;

import com.mrgregles.bsp_core.relocation.Freeze;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * RL-16 S9: a fluid may not spread into a place a move holds. Spreading drops what it washes away before it changes the block, so
 * the block guard alone would leave a copy behind.
 */
@Mixin(FlowingFluid.class)
public abstract class FrozenFluidMixin {
    @Inject(method = "canSpreadTo", at = @At("HEAD"), cancellable = true)
    private void bsp_core$frozen(BlockGetter level, BlockPos from, BlockState fromState, Direction dir, BlockPos to, BlockState toState, FluidState toFluid,
                                 Fluid fluid, CallbackInfoReturnable<Boolean> cir) {
        if (level instanceof LevelAccessor l && Freeze.guards(l, to)) {
            l.scheduleTick(from, fluid, 10); // it tries again once the move lets go, so the fluid still settles
            cir.setReturnValue(false);
        }
    }
}
