package com.mrgregles.bsp_core.mixin.compat;

import com.mrgregles.bsp_core.relocation.Freeze;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** RFTools' Builder moves, copies and swaps no block from or to a place a move holds. Only with RFTools Builder. */
@Pseudo
@Mixin(targets = "mcjty.rftoolsbuilder.modules.builder.blocks.BuilderTileEntity", remap = false)
public abstract class FrozenBuilderMixin {
    @Inject(method = "moveBlock", at = @At("HEAD"), cancellable = true, require = 0)
    private void bsp_core$heldMove(Level from, BlockPos a, Level to, BlockPos b, @Coerce Object rotate, CallbackInfo ci) {
        if (Freeze.guards(from, a) || Freeze.guards(to, b)) {
            ci.cancel();
        }
    }

    @Inject(method = {"copyBlock", "swapBlock"}, at = @At("HEAD"), cancellable = true, require = 0)
    private void bsp_core$heldCopy(Level from, BlockPos a, Level to, BlockPos b, CallbackInfo ci) {
        if (Freeze.guards(from, a) || Freeze.guards(to, b)) {
            ci.cancel();
        }
    }
}
