package com.mrgregles.bsp_core.mixin.compat;

import com.mrgregles.bsp_core.relocation.MovedLinks;
import net.minecraft.core.GlobalPos;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** AE2's wireless terminals (its add-ons' too) find a Wireless Access Point that moved with its base. Only with AE2. */
@Pseudo
@Mixin(targets = "appeng.items.tools.powered.WirelessTerminalItem", remap = false)
public abstract class Ae2TerminalMixin {
    @Inject(method = "getLinkedPosition", at = @At("HEAD"), require = 0)
    private void bsp_core$findTheMovedAccessPoint(ItemStack stack, CallbackInfoReturnable<GlobalPos> cir) {
        MovedLinks.follow(stack);
    }
}
