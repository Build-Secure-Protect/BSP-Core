package com.mrgregles.bsp_core.mixin.compat;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * MFFS asks whether an Interdiction Matrix is on whenever a mob spawns, also for the mobs of new land, which spawn on a world generation
 * thread. Its answer looks for redstone, so that thread waits for the server thread to hand it a chunk, and a server that is stopping
 * never does: the stop hangs. Off the server thread the answer is the block's own on or off, which MFFS sets every tick from the same
 * question. Only with MFFS.
 */
@Pseudo
@Mixin(targets = "dev.su5ed.mffs.blockentity.FortronBlockEntity", remap = false)
public abstract class MffsThreadMixin {
    @Inject(method = "isActive", at = @At("HEAD"), cancellable = true, require = 0)
    private void bsp_core$neverWaitForTheServer(CallbackInfoReturnable<Boolean> cir) {
        BlockEntity self = (BlockEntity) (Object) this;
        if (self.getLevel() instanceof ServerLevel level && !level.getServer().isSameThread()) {
            var state = self.getBlockState();
            cir.setReturnValue(state.getBlock().getStateDefinition().getProperty("active") instanceof BooleanProperty on && state.getValue(on));
        }
    }
}
