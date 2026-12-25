package com.mrgregles.bsp_core.plasma;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

/**
 * The Plasma Network Scanner: right-click anything on a plasma line, or a machine the line drives, to open the network map from there.
 * It acts before the block does, so a machine's own screen does not open; sneak to use the block as usual.
 */
public class PlasmaScannerItem extends Item {
    public PlasmaScannerItem() {
        super(new Item.Properties().stacksTo(1));
    }

    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext ctx) {
        if (ctx.getPlayer() == null || ctx.getPlayer().isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        if (ctx.getPlayer() instanceof ServerPlayer player) {
            PlasmaLines.Found found = PlasmaLines.scan(player, ctx.getClickedPos(), true);
            if (found != PlasmaLines.Found.SHOWN) {
                player.displayClientMessage(Component.translatable("message.bsp_core.plasma_network_scanner." + (found == PlasmaLines.Found.NONE ? "none" : "not_yours")).withStyle(ChatFormatting.RED), true);
            }
        }
        return InteractionResult.sidedSuccess(ctx.getLevel().isClientSide);
    }

    /** Whether the player holds one, in either hand: what lets an open map ask for fresh figures. */
    public static boolean held(ServerPlayer player) {
        return player.getMainHandItem().getItem() instanceof PlasmaScannerItem || player.getOffhandItem().getItem() instanceof PlasmaScannerItem;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.bsp_core.plasma_network_scanner").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.bsp_core.plasma_network_scanner.sneak").withStyle(ChatFormatting.DARK_GRAY));
    }
}
