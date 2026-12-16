package com.mrgregles.bsp_core.gametest;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.machine.IllyriumRefineryBlockEntity;
import com.mrgregles.bsp_core.material.FilterItem;
import com.mrgregles.bsp_core.registry.ModBlocks;
import com.mrgregles.bsp_core.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.items.ItemHandlerHelper;

/**
 * GameTests for stacking refinery filters (vault note "Diamond Filter Stacking - Brief"): Iron, Diamond, Netherite and Illyrium
 * Filters stack to 16, 12, 8 and 4; a stack in the Illyrium Refinery wears its top filter only, and a spent one leaves the stack with
 * the next fresh; a worn filter never stacks with another filter, even one worn the same, and a stack whose worn filter is spent stacks
 * with fresh ones again; a top filter already past its uses (the config lowered) comes off so the rest carry on.
 */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class FilterGameTests {
    private static final String EMPTY = "empty", BATCH = "filters";

    private static FilterItem filter(FilterItem.Tier tier) {
        return ModItems.FILTERS.get(tier).get();
    }

    private static int used(ItemStack s) {
        return s.hasTag() ? s.getTag().getInt("Used") : 0;
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void filters_stack_to_16_12_8_and_4(GameTestHelper h) {
        int[] want = {16, 12, 8, 4};
        for (FilterItem.Tier tier : FilterItem.Tier.values()) {
            int size = new ItemStack(filter(tier)).getMaxStackSize();
            h.assertTrue(size == want[tier.ordinal()], tier + " filters stack to " + want[tier.ordinal()] + ", not " + size);
        }
        h.succeed();
    }

    /** Twelve Diamond Filters go into the Refinery's filter slot together; each refinement wears the top one, and a spent one leaves the stack. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 100)
    public void a_stack_in_the_refinery_wears_only_its_top_filter(GameTestHelper h) {
        BlockPos p = new BlockPos(2, 1, 2);
        h.setBlock(p, ModBlocks.ILLYRIUM_REFINERY.get());
        IllyriumRefineryBlockEntity r = (IllyriumRefineryBlockEntity) h.getBlockEntity(p);
        FilterItem diamond = filter(FilterItem.Tier.DIAMOND);
        int uses = diamond.maxUses();
        ItemStack left = r.getItems().insertItem(2, new ItemStack(diamond, 12), false);
        h.assertTrue(left.isEmpty(), "all twelve filters fit the filter slot, " + left.getCount() + " left over");
        for (int i = 0; i < uses - 1; i++) {
            r.spendFilter();
        }
        ItemStack s = r.filterStack();
        h.assertTrue(s.getCount() == 12 && diamond.usesLeft(s) == 1, "one use from spent the stack is still 12, top filter at "
                + diamond.usesLeft(s) + " of " + uses + ", count " + s.getCount());
        r.spendFilter();
        s = r.filterStack();
        h.assertTrue(s.getCount() == 11 && used(s) == 0 && !s.hasTag(), "a spent top filter leaves 11 fresh filters, got " + s.getCount() + " used " + used(s));
        for (int i = 0; i < uses * 11 - 1; i++) {
            r.spendFilter();
        }
        s = r.filterStack();
        h.assertTrue(s.getCount() == 1 && diamond.usesLeft(s) == 1, "one use left on the last filter, got count " + s.getCount() + " left " + diamond.usesLeft(s));
        r.spendFilter();
        h.assertTrue(r.filterStack().isEmpty(), "twelve filters refine " + uses * 12 + " dust and are gone");
        h.succeed();
    }

    /** The same rule for the Illyrium Filter, straight on the item: four filters, each worn to the end in turn. */
    @GameTest(template = EMPTY, batch = BATCH)
    public void an_illyrium_stack_wears_one_filter_at_a_time(GameTestHelper h) {
        FilterItem ill = filter(FilterItem.Tier.ILLYRIUM);
        ItemStack s = new ItemStack(ill, 4);
        ItemStack before = s.copy();
        ItemStack worn = ill.spendTop(s);
        h.assertTrue(ItemStack.matches(s, before), "spendTop leaves the stack it was given alone");
        h.assertTrue(worn.getCount() == 4 && used(worn) == 1, "the first use wears the top filter only");
        s = worn;
        int n = 1;
        while (!s.isEmpty() && n < ill.maxUses() * 4 + 10) {
            s = ill.spendTop(s);
            n++;
        }
        h.assertTrue(n == ill.maxUses() * 4, "four Illyrium Filters refine " + ill.maxUses() * 4 + " dust, got " + n);
        h.succeed();
    }

    /** Two filters worn the same amount must not merge: the stack would count one of them as fresh. */
    @GameTest(template = EMPTY, batch = BATCH)
    public void worn_filters_never_stack_with_another_filter(GameTestHelper h) {
        FilterItem diamond = filter(FilterItem.Tier.DIAMOND);
        ItemStack fresh = new ItemStack(diamond, 3);
        ItemStack worn = diamond.spendTop(new ItemStack(diamond, 2));
        h.assertTrue(!ItemHandlerHelper.canItemStacksStack(fresh, worn), "a worn filter does not stack with fresh ones");
        ItemStack a = new ItemStack(diamond), b = new ItemStack(diamond);
        for (int i = 0; i < diamond.maxUses() - 1; i++) {
            a = diamond.spendTop(a);
            b = diamond.spendTop(b);
        }
        h.assertTrue(used(a) == used(b) && !ItemHandlerHelper.canItemStacksStack(a, b), "two filters worn the same amount still do not stack");
        ItemStack next = worn;
        while (next.getCount() == 2) {
            next = diamond.spendTop(next);
        }
        h.assertTrue(next.getCount() == 1 && ItemHandlerHelper.canItemStacksStack(fresh, next), "once the worn one is spent, the fresh one left stacks with new filters");
        ItemStack old = new ItemStack(diamond); // a worn filter from before the mark: wear only
        old.getOrCreateTag().putInt("Used", 5);
        ItemStack old2 = old.copy();
        diamond.inventoryTick(old, h.getLevel(), null, 0, false);
        diamond.inventoryTick(old2, h.getLevel(), null, 0, false);
        h.assertTrue(!ItemHandlerHelper.canItemStacksStack(old, old2), "older worn filters get a mark of their own in an inventory");
        h.succeed();
    }

    /** The uses lowered in the config under a worn stack: the spent top filter comes off and the rest carry on. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 100)
    public void a_top_filter_past_its_uses_comes_off_so_the_rest_carry_on(GameTestHelper h) {
        BlockPos p = new BlockPos(2, 1, 2);
        h.setBlock(p, ModBlocks.ILLYRIUM_REFINERY.get());
        IllyriumRefineryBlockEntity r = (IllyriumRefineryBlockEntity) h.getBlockEntity(p);
        FilterItem diamond = filter(FilterItem.Tier.DIAMOND);
        ItemStack over = new ItemStack(diamond, 12);
        over.getOrCreateTag().putInt("Used", diamond.maxUses() + 30);
        r.getItems().setStackInSlot(2, over);
        r.dropSpentFilter();
        ItemStack s = r.filterStack();
        h.assertTrue(s.getCount() == 11 && !s.hasTag() && diamond.usesLeft(s) == diamond.maxUses(), "11 fresh filters left, got " + s.getCount() + " with " + diamond.usesLeft(s) + " uses");
        r.dropSpentFilter();
        h.assertTrue(r.filterStack().getCount() == 11, "a top filter with uses left stays");
        h.succeed();
    }
}
