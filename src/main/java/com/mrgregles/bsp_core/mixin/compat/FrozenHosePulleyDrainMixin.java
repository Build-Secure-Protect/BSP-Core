package com.mrgregles.bsp_core.mixin.compat;

import com.mrgregles.bsp_core.relocation.PumpHold;
import it.unimi.dsi.fastutil.PriorityQueue;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Create's hose pulley takes no fluid out of a place a move holds; it waits there. Only with Create. */
@Pseudo
@Mixin(targets = "com.simibubi.create.content.fluids.transfer.FluidDrainingBehaviour", remap = false)
public abstract class FrozenHosePulleyDrainMixin {
    @Shadow(remap = false)
    PriorityQueue<?> queue;

    @Inject(method = "pullNext", at = @At(value = "INVOKE", remap = false,
            target = "Lcom/simibubi/create/content/fluids/transfer/FluidManipulationBehaviour$BlockPosEntry;pos()Lnet/minecraft/core/BlockPos;", ordinal = 0),
            cancellable = true, require = 0)
    private void bsp_core$heldPlaceGivesNothing(BlockPos root, boolean simulate, CallbackInfoReturnable<Boolean> cir) {
        if (PumpHold.nextIsHeld(this, queue)) {
            cir.setReturnValue(false);
        }
    }
}
