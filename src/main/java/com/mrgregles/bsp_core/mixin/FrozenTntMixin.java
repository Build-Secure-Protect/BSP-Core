package com.mrgregles.bsp_core.mixin;

import com.mrgregles.bsp_core.relocation.Freeze;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.TntBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** RL-A9d (review A1.1): TNT in a place a move holds is not set off (by redstone, fire or anything): it would light, then stay. */
@Mixin(TntBlock.class)
public abstract class FrozenTntMixin {
    @Inject(method = "explode(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/LivingEntity;)V", at = @At("HEAD"), cancellable = true)
    private static void bsp_core$frozenTnt(Level level, BlockPos pos, LivingEntity by, CallbackInfo ci) {
        if (Freeze.guards(level, pos)) {
            ci.cancel();
        }
    }
}
