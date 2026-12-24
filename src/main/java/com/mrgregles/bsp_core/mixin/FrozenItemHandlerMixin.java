package com.mrgregles.bsp_core.mixin;

import com.mrgregles.bsp_core.relocation.Freeze;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.VanillaInventoryCodeHooks;
import org.apache.commons.lang3.tuple.Pair;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;

/** RL-A9d (review A1.3): Forge's hopper and dropper hooks find no item handler in a place a move holds (as {@link FrozenHopperMixin}). */
@Mixin(value = VanillaInventoryCodeHooks.class, remap = false)
public abstract class FrozenItemHandlerMixin {
    @Inject(method = "getItemHandler(Lnet/minecraft/world/level/Level;DDDLnet/minecraft/core/Direction;)Ljava/util/Optional;", at = @At("HEAD"), cancellable = true)
    private static void bsp_core$frozenHandler(Level level, double x, double y, double z, Direction side, CallbackInfoReturnable<Optional<Pair<IItemHandler, Object>>> cir) {
        if (Freeze.guards(level, BlockPos.containing(x, y, z))) {
            cir.setReturnValue(Optional.empty());
        }
    }
}
