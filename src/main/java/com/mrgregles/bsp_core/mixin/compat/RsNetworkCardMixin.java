package com.mrgregles.bsp_core.mixin.compat;

import com.mrgregles.bsp_core.relocation.MovedLinks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A Refined Storage Network Card finds a Network Receiver that moved with its base. Only with Refined Storage. */
@Pseudo
@Mixin(targets = "com.refinedmods.refinedstorage.item.NetworkCardItem", remap = false)
public abstract class RsNetworkCardMixin {
    @Inject(method = "getReceiver", at = @At("HEAD"), require = 0)
    private static void bsp_core$findTheMovedReceiver(ItemStack stack, CallbackInfoReturnable<BlockPos> cir) {
        MovedLinks.follow(stack);
    }

    @Inject(method = {"useOn", "m_6225_"}, at = @At("RETURN"), require = 0)
    private void bsp_core$linked(UseOnContext context, CallbackInfoReturnable<InteractionResult> cir) {
        if (!context.getLevel().isClientSide && cir.getReturnValue() == InteractionResult.SUCCESS) {
            MovedLinks.linked(context.getItemInHand());
        }
    }
}
