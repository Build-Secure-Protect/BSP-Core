package com.mrgregles.bsp_core.mixin.compat;

import com.mrgregles.bsp_core.relocation.compat.SiloWorlds;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A Ballistix silo broken or set to another frequency leaves the list alone while another world's silo shares its entry. Only with Ballistix. */
@Pseudo
@Mixin(targets = "ballistix.api.silo.SiloRegistry", remap = false)
public abstract class BallistixSiloMixin {
    @Inject(method = "unregisterSilo", at = @At("HEAD"), cancellable = true, require = 0)
    private static void bsp_core$keepAnotherWorldsSilo(int frequency, @Coerce Object panel, CallbackInfo ci) {
        if (panel instanceof BlockEntity be && be.getLevel() instanceof ServerLevel level
                && SiloWorlds.elsewhere(level.getServer(), level.dimension(), be.getBlockPos(), frequency)) {
            ci.cancel();
        }
    }
}
