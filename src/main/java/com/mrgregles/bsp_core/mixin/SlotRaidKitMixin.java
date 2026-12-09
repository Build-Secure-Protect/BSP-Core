package com.mrgregles.bsp_core.mixin;

import com.mrgregles.bsp_core.raid.RaidMark;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Raid kit gear (the KIT mark) goes into no container slot but the player's own inventory: chests, ender chests, crafting grids
 * (the inventory's own 2x2 one too), furnaces and every other plain slot refuse it. Slots of other mods that decide for themselves
 * are covered by {@code RaidKitGuard}'s sweep of the open screen.
 */
@Mixin(Slot.class)
public abstract class SlotRaidKitMixin {
    @Shadow
    @Final
    public Container container;

    @Inject(method = "mayPlace", at = @At("HEAD"), cancellable = true)
    private void bspCore$noRaidKitGear(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (!(container instanceof Inventory) && RaidMark.isKitItem(stack)) {
            cir.setReturnValue(false);
        }
    }
}
