package com.mrgregles.bsp_core.mixin;

import com.mrgregles.bsp_core.relocation.Freeze;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * RL-A9f (review A1.2): mobs and things in a place a move or a restore holds wait as its machines do. The move lifts the block entities
 * out ticks before it takes the entities: living on in between, a villager found its workstation gone and forgot it, a frame hung on a
 * chest popped, a mob on a barrel fell into the hole. Players go on (their own client moves them).
 */
@Mixin(ServerLevel.class)
public abstract class FrozenEntityMixin {
    @Inject(method = "tickNonPassenger", at = @At("HEAD"), cancellable = true)
    private void bsp_core$frozenEntity(Entity entity, CallbackInfo ci) {
        if (Freeze.holdsStill(entity)) {
            entity.setOldPosAndRot();
            ci.cancel();
        }
    }
}
