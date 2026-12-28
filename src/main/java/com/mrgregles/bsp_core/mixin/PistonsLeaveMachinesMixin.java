package com.mrgregles.bsp_core.mixin;

import com.mrgregles.bsp_core.BSPCore;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * No piston pushes or pulls a BSP-Core block that holds data (a machine, a cable, a part), as in the plain game. Quark's "Pistons Move
 * Tile Entities" lets pistons do so with every block not on its list (found with the whole pack, 2026-12-28).
 */
@Mixin(PistonBaseBlock.class)
public abstract class PistonsLeaveMachinesMixin {
    @Inject(method = "isPushable", at = @At("HEAD"), cancellable = true)
    private static void bsp_core$leaveMachines(BlockState state, Level level, BlockPos pos, Direction push, boolean destroy, Direction facing, CallbackInfoReturnable<Boolean> cir) {
        if (state.hasBlockEntity() && BuiltInRegistries.BLOCK.getKey(state.getBlock()).getNamespace().equals(BSPCore.MODID)) {
            cir.setReturnValue(false);
        }
    }
}
