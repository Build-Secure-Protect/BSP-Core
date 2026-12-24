package com.mrgregles.bsp_core.mixin;

import com.mrgregles.bsp_core.relocation.Freeze;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** RL-A9d (review A1.1): a block in a place a move holds is not destroyed (it would drop, then stay, since the freeze refuses the change). */
@Mixin(Level.class)
public abstract class FrozenDestroyMixin {
    @Inject(method = "destroyBlock(Lnet/minecraft/core/BlockPos;ZLnet/minecraft/world/entity/Entity;I)Z", at = @At("HEAD"), cancellable = true)
    private void bsp_core$frozenDestroy(BlockPos pos, boolean drop, Entity by, int recursion, CallbackInfoReturnable<Boolean> cir) {
        if (Freeze.guards((Level) (Object) this, pos)) {
            cir.setReturnValue(false);
        }
    }
}
