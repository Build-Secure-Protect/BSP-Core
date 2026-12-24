package com.mrgregles.bsp_core.mixin.compat;

import com.mrgregles.bsp_core.relocation.Freeze;
import com.mrgregles.bsp_core.relocation.PumpHold;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Create's hose pulley pours no fluid into a place a move holds (it would be lost): the place is as solid to it. Only with Create. */
@Pseudo
@Mixin(targets = "com.simibubi.create.content.fluids.transfer.FluidFillingBehaviour", remap = false)
public abstract class FrozenHosePulleyFillMixin {
    @Inject(method = "getAtPos", at = @At("HEAD"), cancellable = true, require = 0)
    private void bsp_core$heldPlaceTakesNothing(Level level, BlockPos pos, Fluid fluid, CallbackInfoReturnable<Object> cir) {
        if (Freeze.guards(level, pos)) {
            cir.setReturnValue(PumpHold.blocking(this));
        }
    }
}
