package com.mrgregles.bsp_core.mixin;

import com.mrgregles.bsp_core.relocation.Freeze;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * RL-16 S9: blocks in a place a move holds do not tick. Leaves decaying, sand falling and the like drop or spawn their copy before
 * the block changes. A scheduled tick comes again each tick until the place is let go; random ticks are skipped.
 */
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class FrozenTickMixin {
    @Shadow
    public abstract net.minecraft.world.level.block.Block getBlock();

    @Inject(method = "randomTick", at = @At("HEAD"), cancellable = true)
    private void bsp_core$frozenRandom(ServerLevel level, BlockPos pos, RandomSource random, CallbackInfo ci) {
        if (Freeze.guards(level, pos)) {
            ci.cancel();
        }
    }

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void bsp_core$frozenScheduled(ServerLevel level, BlockPos pos, RandomSource random, CallbackInfo ci) {
        if (Freeze.guards(level, pos)) {
            level.scheduleTick(pos, getBlock(), 1); // again next tick: it runs as soon as the place is let go (RL-A2 G15)
            ci.cancel();
        }
    }
}
