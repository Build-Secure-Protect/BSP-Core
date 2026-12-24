package com.mrgregles.bsp_core.mixin;

import com.mrgregles.bsp_core.relocation.Freeze;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Completion Plan RL-A2 gap G15: block entities in a place a move or a restore holds do not tick until it lets go. A machine moved to
 * the landing would otherwise work on through the move's ticks while the scheduled ticks beside it wait for the wake, and arrive
 * ahead of its own redstone; at the old place nothing may act on what the move is reading.
 */
@Mixin(targets = "net.minecraft.world.level.chunk.LevelChunk$BoundTickingBlockEntity")
public abstract class FrozenBlockEntityMixin {
    @Shadow
    @Final
    private BlockEntity blockEntity;

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void bsp_core$frozenBlockEntity(CallbackInfo ci) {
        BlockEntity be = blockEntity;
        if (be != null && be.getLevel() != null && Freeze.isFrozen(be.getLevel(), be.getBlockPos())) {
            ci.cancel();
        }
    }
}
