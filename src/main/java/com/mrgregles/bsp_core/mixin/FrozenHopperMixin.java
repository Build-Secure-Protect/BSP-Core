package com.mrgregles.bsp_core.mixin;

import com.mrgregles.bsp_core.relocation.Freeze;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Container;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * RL-A9d (review A1.3): a hopper, hopper minecart or dropper outside finds no container in a place a move holds (it would take from a
 * held landing, and a stopped move's restore put the backup's contents back: a copy).
 */
@Mixin(HopperBlockEntity.class)
public abstract class FrozenHopperMixin {
    @Inject(method = "getContainerAt(Lnet/minecraft/world/level/Level;DDD)Lnet/minecraft/world/Container;", at = @At("HEAD"), cancellable = true)
    private static void bsp_core$frozenContainer(Level level, double x, double y, double z, CallbackInfoReturnable<Container> cir) {
        if (Freeze.guards(level, BlockPos.containing(x, y, z))) {
            cir.setReturnValue(null);
        }
    }
}
