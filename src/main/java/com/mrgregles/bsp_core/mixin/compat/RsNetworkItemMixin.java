package com.mrgregles.bsp_core.mixin.compat;

import com.mrgregles.bsp_core.relocation.MovedLinks;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.Consumer;

/** Refined Storage's wireless grids and monitors (its add-ons' too) find a network that moved with its base. Only with Refined Storage. */
@Pseudo
@Mixin(targets = "com.refinedmods.refinedstorage.item.NetworkItem", remap = false)
public abstract class RsNetworkItemMixin {
    @Inject(method = "applyNetwork", at = @At("HEAD"), require = 0)
    private void bsp_core$findTheMovedNetwork(MinecraftServer server, ItemStack stack, Consumer<?> onNetwork, Consumer<?> onError, CallbackInfo ci) {
        MovedLinks.follow(stack);
    }

    @Inject(method = {"useOn", "m_6225_"}, at = @At("RETURN"), require = 0)
    private void bsp_core$linked(UseOnContext context, CallbackInfoReturnable<InteractionResult> cir) {
        if (!context.getLevel().isClientSide && cir.getReturnValue() == InteractionResult.SUCCESS) {
            MovedLinks.linked(context.getItemInHand());
        }
    }
}
