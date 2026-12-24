package com.mrgregles.bsp_core.machine;

import com.mrgregles.bsp_core.BSPConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

/**
 * The Illyrium yield modules (vault note "Illyrium Yield - 2026-12-19"). The Alloy Yield Module fits an Illyrium Crucible's three
 * module slots, each adding Illyrium Nuggets to every alloy job; the Refining Yield Module fits an Illyrium Refinery's three module
 * slots, each adding a chance of a second Pure Illyrium Dust per job.
 */
public class IllyriumYieldModuleItem extends Item {
    public enum Kind { ALLOY, REFINING }

    private final Kind kind;

    public IllyriumYieldModuleItem(Kind kind) {
        super(new Item.Properties().stacksTo(16));
        this.kind = kind;
    }

    public Kind kind() {
        return kind;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        String key = kind == Kind.ALLOY ? "item.bsp_core.alloy_yield_module" : "item.bsp_core.refining_yield_module";
        Object amount = kind == Kind.ALLOY ? nuggetsPerModule() : Math.round(chancePerModule() * 100);
        tooltip.add(Component.translatable(key + ".tip", amount).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable(key + ".tip2").withStyle(ChatFormatting.GRAY));
    }

    /** Extra Illyrium Nuggets per alloy job for each Alloy Yield Module (the config's default where it is not loaded, as in the main menu). */
    public static int nuggetsPerModule() {
        try {
            return BSPConfig.ICRUC_PER_MODULE.get();
        } catch (IllegalStateException notLoaded) {
            return BSPConfig.ICRUC_PER_MODULE.getDefault();
        }
    }

    /** Chance of a second Pure Illyrium Dust per job for each Refining Yield Module. */
    public static double chancePerModule() {
        try {
            return BSPConfig.REFINERY_MODULE_CHANCE.get();
        } catch (IllegalStateException notLoaded) {
            return BSPConfig.REFINERY_MODULE_CHANCE.getDefault();
        }
    }
}
