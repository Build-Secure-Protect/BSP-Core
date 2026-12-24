package com.mrgregles.bsp_core.mixin.compat;

import com.mrgregles.bsp_core.relocation.Freeze;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A Create contraption (bearing, piston, pulley, gantry, cart) cannot pick up a block from a place a move holds: it is unmovable. Only with Create. */
@Pseudo
@Mixin(targets = "com.simibubi.create.content.contraptions.Contraption", remap = false)
public abstract class FrozenContraptionMixin {
    @Inject(method = "movementAllowed", at = @At("HEAD"), cancellable = true, require = 0)
    private void bsp_core$heldBlockStays(BlockState state, Level level, BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (Freeze.guards(level, pos)) {
            cir.setReturnValue(false);
        }
    }
}
