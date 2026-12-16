package com.mrgregles.bsp_core.material;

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
 * A refinery filter. Each refinement of one Pure Illyrium Dust uses it once; when its uses run out
 * it is consumed. Uses per tier come from {@code refinery.filterUses}, so wear is stored in NBT
 * rather than as vanilla durability.
 *
 * <p>Filters stack (Iron 16, Diamond 12, Netherite 8, Illyrium 4). The wear on a stack is the wear of
 * its top filter: the Refinery wears the top one, and when it is spent the stack is one smaller and
 * the next filter starts fresh. A worn stack also carries a {@code Worn} mark of its own, so it never
 * stacks with any other filter, worn or not.
 */
public class FilterItem extends Item {
    public enum Tier {
        IRON(16), DIAMOND(12), NETHERITE(8), ILLYRIUM(4);

        /** How many filters of this tier stack in one slot. */
        public final int stackSize;

        Tier(int stackSize) {
            this.stackSize = stackSize;
        }
    }

    private static final String TAG_USED = "Used", TAG_WORN = "Worn";
    public final Tier tier;

    public FilterItem(Tier tier) {
        super(new Properties().stacksTo(tier.stackSize));
        this.tier = tier;
    }

    public int maxUses() {
        return BSPConfig.levelValue(BSPConfig.getOr(BSPConfig.FILTER_USES, List.of()), tier.ordinal() + 1, 1);
    }

    public int usesLeft(ItemStack stack) {
        int used = stack.hasTag() ? stack.getTag().getInt(TAG_USED) : 0;
        return Math.max(0, maxUses() - used);
    }

    /**
     * One refinement with the top filter of {@code stack}. Returns what is left: the same stack with its top filter worn once more, or,
     * when the top filter is spent, one filter fewer with the next one fresh (EMPTY after the last). {@code stack} is not changed.
     */
    public ItemStack spendTop(ItemStack stack) {
        ItemStack left = stack.copy();
        int used = used(left) + 1;
        if (used < maxUses()) {
            left.getOrCreateTag().putInt(TAG_USED, used);
            markWorn(left);
            return left;
        }
        return dropTop(left);
    }

    /**
     * {@code stack} with a top filter already past its uses taken off (the uses were lowered in the config while it was worn), so the
     * filters behind it are not stuck; the same stack when its top filter still has uses. {@code stack} is not changed.
     */
    public ItemStack withoutSpentTop(ItemStack stack) {
        return used(stack) > 0 && used(stack) >= maxUses() ? dropTop(stack.copy()) : stack;
    }

    private static int used(ItemStack stack) {
        return stack.hasTag() ? stack.getTag().getInt(TAG_USED) : 0;
    }

    /** One filter fewer, the next one fresh: no wear and no mark, so it stacks with new filters again. Changes {@code left}. */
    private static ItemStack dropTop(ItemStack left) {
        left.shrink(1);
        if (left.isEmpty()) {
            return ItemStack.EMPTY;
        }
        left.removeTagKey(TAG_USED);
        left.removeTagKey(TAG_WORN);
        if (left.hasTag() && left.getTag().isEmpty()) {
            left.setTag(null);
        }
        return left;
    }

    /** Gives a worn stack a mark of its own, so it never merges with another stack (two filters worn the same would otherwise stack). */
    private static void markWorn(ItemStack stack) {
        if (!stack.getOrCreateTag().contains(TAG_WORN)) {
            stack.getTag().putLong(TAG_WORN, java.util.concurrent.ThreadLocalRandom.current().nextLong());
        }
    }

    /** A worn filter made before stacks had the mark gets one as soon as it is in a player's inventory. */
    @Override
    public void inventoryTick(ItemStack stack, Level level, net.minecraft.world.entity.Entity holder, int slot, boolean selected) {
        if (!level.isClientSide && used(stack) > 0 && !stack.getTag().contains(TAG_WORN)) {
            markWorn(stack);
        }
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return usesLeft(stack) < maxUses();
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return Math.round(13f * usesLeft(stack) / Math.max(1, maxUses()));
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return 0x19D3B0;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.bsp_core.filter", usesLeft(stack), maxUses()).withStyle(ChatFormatting.GRAY));
        if (stack.getCount() > 1) {
            tooltip.add(Component.translatable("tooltip.bsp_core.filter_stack", stack.getCount() - 1).withStyle(ChatFormatting.GRAY));
        }
    }
}
