package com.mrgregles.bsp_core.relocation.machine;

import net.minecraft.world.item.Item;

/**
 * A glass upgrade chip for an Upgrade Bay (RL-0: the bay's glass chips). One family per bay slot: Range (each adds 500 blocks, Q70/Q76:
 * one per bay, so a long reach needs more bays), Overwrite, Allegiance Filter, Shock Dampener I to III. What they do is RL-9.
 */
public class UpgradeChipItem extends Item {
    public enum Family { RANGE, OVERWRITE, ALLEGIANCE, SHOCK }

    private final Family family;
    private final int tier;

    public UpgradeChipItem(Family family, int tier) {
        super(new Item.Properties().stacksTo(16));
        this.family = family;
        this.tier = tier;
    }

    @Override
    public void appendHoverText(net.minecraft.world.item.ItemStack stack, @javax.annotation.Nullable net.minecraft.world.level.Level level,
                                java.util.List<net.minecraft.network.chat.Component> tooltip, net.minecraft.world.item.TooltipFlag flag) {
        tooltip.add(net.minecraft.network.chat.Component.translatable("tooltip." + getDescriptionId().substring("item.".length())).withStyle(net.minecraft.ChatFormatting.GRAY));
    }

    public Family family() {
        return family;
    }

    public int tier() {
        return tier;
    }
}
