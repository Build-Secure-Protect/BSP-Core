package com.mrgregles.bsp_core.client;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.raid.RaidMark;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** One amber line under every raid kit item (the KIT mark), drawn from the stack's own tag: "Raid kit: can't be extracted". */
@Mod.EventBusSubscriber(modid = BSPCore.MODID, value = Dist.CLIENT)
public final class RaidKitTooltip {
    private static final int AMBER = 0xF2B544;

    private RaidKitTooltip() {}

    @SubscribeEvent
    public static void onTooltip(ItemTooltipEvent event) {
        if (RaidMark.isKitItem(event.getItemStack())) {
            event.getToolTip().add(Component.translatable("tooltip.bsp_core.raid_kit").withStyle(s -> s.withColor(AMBER)));
        }
    }
}
