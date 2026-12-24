package com.mrgregles.bsp_core.mixin.compat;

import com.mrgregles.bsp_core.relocation.MovedLinks;
import net.minecraft.core.GlobalPos;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** An AE2 wireless terminal just linked stays with that access point, whatever stood there before. Only with AE2. */
@Pseudo
@Mixin(targets = "appeng.items.tools.powered.WirelessTerminalItem$LinkableHandler", remap = false)
public abstract class Ae2TerminalLinkMixin {
    @Inject(method = "link", at = @At("RETURN"), require = 0)
    private void bsp_core$linked(ItemStack stack, GlobalPos to, CallbackInfo ci) {
        MovedLinks.linked(stack);
    }
}
