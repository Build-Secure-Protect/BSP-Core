package com.mrgregles.bsp_core.mixin.compat;

import com.mrgregles.bsp_core.relocation.Freeze;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Integrated Tunnels' world fluid importer takes no fluid out of a place a move holds. Only with Integrated Tunnels. */
@Pseudo
@Mixin(targets = "org.cyclops.integratedtunnels.core.FluidHandlerBlock", remap = false)
public abstract class FrozenTunnelsFluidMixin {
    @Shadow(remap = false) @Final private Level world;
    @Shadow(remap = false) @Final private BlockPos blockPos;

    @Inject(method = "drain(ILnet/minecraftforge/fluids/capability/IFluidHandler$FluidAction;)Lnet/minecraftforge/fluids/FluidStack;",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void bsp_core$heldFluidStays(int amount, IFluidHandler.FluidAction action, CallbackInfoReturnable<FluidStack> cir) {
        if (Freeze.guards(world, blockPos)) {
            cir.setReturnValue(FluidStack.EMPTY);
        }
    }
}
