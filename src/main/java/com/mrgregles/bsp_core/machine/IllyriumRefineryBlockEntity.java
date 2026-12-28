package com.mrgregles.bsp_core.machine;

import com.mrgregles.bsp_core.BSPConfig;
import com.mrgregles.bsp_core.material.FilterItem;
import com.mrgregles.bsp_core.registry.ModBlockEntities;
import com.mrgregles.bsp_core.registry.ModBlocks;
import com.mrgregles.bsp_core.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Illyrium Refinery controller. Dirty Illyrium Dust plus water, through a filter, becomes Pure
 * Illyrium Dust. Each dust uses the top filter of the loaded stack once; a spent filter is consumed.
 */
public class IllyriumRefineryBlockEntity extends MultiblockControllerBlockEntity {
    private static final int IN = 0, WATER = 1, FILTER = 2, OUT = 3, FIRST_MODULE = 5;
    /** Refining Yield Module slots. They come after the RF slot so refineries saved with five slots keep every item where it was. */
    public static final int MODULE_SLOTS = 3;
    private static final List<Slot> LAYOUT = List.of(
            new Slot(Role.INPUT, 44, 22), new Slot(Role.FUEL, 44, 58), new Slot(Role.UPGRADE, 80, 58), new Slot(Role.OUTPUT, 120, 34), new Slot(Role.RF, 152, 60),
            new Slot(Role.UPGRADE, 0, 0), new Slot(Role.UPGRADE, 0, 0), new Slot(Role.UPGRADE, 0, 0));
    // bottom: casing floor with the Illyrium Core in the centre and the controller in the middle of the front edge.
    // middle: glass tank with casing behind, Item Hatch on the left, Refinery Pump on the right (as seen from the front). top: glass tank cap.
    private static final String[][] PATTERN = {
            {"CCC", "COC", "CXC"},
            {" C ", "HGU", "   "},
            {"   ", " G ", "   "}};

    public IllyriumRefineryBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.ILLYRIUM_REFINERY.get(), pos, state, LAYOUT, Fluids.WATER);
        setSideMode(0, com.mrgregles.bsp_core.coin.CoinFactoryBlockEntity.SideMode.BOTH); // the single Item Hatch
    }

    @Override
    protected String[][] pattern() {
        return PATTERN;
    }

    @Nullable
    @Override
    protected Block blockFor(char c) {
        return c == 'C' ? ModBlocks.ILLYRIUM_CASING.get() : c == 'G' ? ModBlocks.ILLYRIUM_GLASS.get()
                : c == 'U' ? ModBlocks.REFINERY_PUMP.get() : c == 'H' ? ModBlocks.ITEM_HATCH.get() : c == 'O' ? ModBlocks.ILLYRIUM_CORE.get() : null;
    }

    @Override
    protected boolean isItemPort(Block block) {
        return block == ModBlocks.ITEM_HATCH.get();
    }

    @Override
    public String itemPortKey(int i) {
        return "gui.bsp_core.port.hatch";
    }

    @Override
    public String fluidPortKey() {
        return "gui.bsp_core.port.pump";
    }

    @Override
    protected boolean hidesParts() {
        return true;
    }

    @Override
    public boolean takesPlasmaPort() {
        return true;
    }

    @Override
    protected int tankCapacity() {
        return BSPConfig.REFINERY_TANK.get();
    }

    @Override
    protected Fluid fluid() {
        return Fluids.WATER;
    }

    @Override
    protected boolean isItemValid(int slot, ItemStack stack) {
        return switch (slot) {
            case IN -> stack.is(ModItems.DIRTY_ILLYRIUM_DUST.get());
            case WATER -> stack.is(Items.WATER_BUCKET);
            case FILTER -> stack.getItem() instanceof FilterItem;
            case 5, 6, 7 -> stack.is(ModItems.REFINING_YIELD_MODULE.get());
            default -> false;
        };
    }

    /** Refining Yield Modules fitted, 0 to 3. */
    public int modules() {
        return countFitted(FIRST_MODULE, MODULE_SLOTS, ModItems.REFINING_YIELD_MODULE.get());
    }

    /** The fewest modules fitted since the current job started; -1 while no job is under way. Saved with the refinery. */
    private int jobModules = -1;

    /** The modules that count for the current job: the fewest fitted at any point since it started. */
    public int countedModules() {
        int now = modules();
        return jobModules < 0 ? now : Math.min(jobModules, now);
    }

    /** Chance of a second Pure Illyrium Dust for a job with the counted modules, 0 to 1. */
    public double secondDustChance() {
        return Math.min(1.0, BSPConfig.REFINERY_MODULE_CHANCE.get() * countedModules());
    }

    /** Notes the modules fitted as a job starts (progress still 0) and forgets them once no job is under way. */
    @Override
    public void serverTick(net.minecraft.server.level.ServerLevel level) {
        int was = jobModules;
        if (progress == 0) {
            jobModules = -1;
        }
        int before = progress;
        super.serverTick(level);
        if (before == 0 && progress > 0) {
            jobModules = modules();
        } else if (progress > 0 && jobModules >= 0) {
            jobModules = Math.min(jobModules, modules()); // the fewest fitted at any point in the job (audit YM-A, Y1)
        }
        if (jobModules != was) {
            sendData(); // the screen's status line reads the count on the client (Y5)
        }
    }

    @Override
    protected void saveAdditional(net.minecraft.nbt.CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putInt("JobModules", jobModules);
    }

    /** A refinery saved before the module slots loads with five slots: keep the layout's size and every item in its slot. */
    @Override
    public void load(net.minecraft.nbt.CompoundTag tag) {
        super.load(tag);
        jobModules = tag.contains("JobModules") ? tag.getInt("JobModules") : -1;
        keepLayoutSize();
    }

    /** The filter stands apart from the modules, as the RF slot does from both. */
    @Override
    public int upgradeGapsBefore(int upgradeIndex) {
        return upgradeIndex >= 1 ? 1 : 0;
    }

    @Override
    public List<java.util.Map.Entry<String, Integer>> upgradeCaptions() {
        return List.of(java.util.Map.entry("gui.bsp_core.hud.filter", 0), java.util.Map.entry("gui.bsp_core.hud.modules", 1),
                java.util.Map.entry("gui.bsp_core.hud.rf", 1 + MODULE_SLOTS));
    }

    @Override
    public net.minecraft.network.chat.Component statusLine() {
        return net.minecraft.network.chat.Component.translatable("gui.bsp_core.refinery.status", Math.round(secondDustChance() * 100));
    }

    /** Pure dust waiting in the output slot. Used by the renderer for the drawer pile. */
    public int outputCount() {
        return items.getStackInSlot(OUT).getCount();
    }

    /** The filter currently loaded, or EMPTY. Used by the renderer. */
    public ItemStack filterStack() {
        return items.getStackInSlot(FILTER);
    }

    private ItemStack result() {
        return new ItemStack(ModItems.PURE_ILLYRIUM_DUST.get());
    }

    /** The most a job can make: room for a second dust is needed whenever a module could give one, so it is never lost. */
    private ItemStack mostOut() {
        return new ItemStack(ModItems.PURE_ILLYRIUM_DUST.get(), secondDustChance() > 0 ? 2 : 1);
    }

    @Override
    protected boolean canWork() {
        dropSpentFilter();
        ItemStack filter = items.getStackInSlot(FILTER);
        return items.getStackInSlot(IN).is(ModItems.DIRTY_ILLYRIUM_DUST.get())
                && filter.getItem() instanceof FilterItem f && f.usesLeft(filter) > 0
                && tank.getFluidAmount() >= BSPConfig.REFINERY_WATER.get()
                && fits(OUT, mostOut());
    }

    @Override
    public int workTime() {
        return BSPConfig.REFINERY_TICKS.get();
    }

    @Override
    protected void finishJob() {
        drain(BSPConfig.REFINERY_WATER.get());
        ItemStack in = items.getStackInSlot(IN);
        items.setStackInSlot(IN, in.copyWithCount(in.getCount() - 1));
        spendFilter();
        boolean second = level != null && level.random.nextDouble() < secondDustChance();
        addOutput(OUT, second ? mostOut() : result());
    }

    /** One refinement's wear on the loaded filters: the top filter wears; a spent one leaves the stack and the next starts fresh. */
    public void spendFilter() {
        ItemStack filter = items.getStackInSlot(FILTER);
        if (filter.getItem() instanceof FilterItem f) {
            items.setStackInSlot(FILTER, f.spendTop(filter));
        }
    }

    /** Takes off a top filter already past its uses (its uses were lowered in the config), so the filters behind it carry on. */
    public void dropSpentFilter() {
        ItemStack filter = items.getStackInSlot(FILTER);
        if (filter.getItem() instanceof FilterItem f) {
            ItemStack left = f.withoutSpentTop(filter);
            if (left != filter) {
                items.setStackInSlot(FILTER, left);
            }
        }
    }

    /** The filter slot takes a whole stack of filters (up to the tier's stack size), not one like other upgrade slots. */
    @Override
    protected int slotCapacity(int slot) {
        return slot == FILTER ? 64 : super.slotCapacity(slot);
    }

    @Override
    protected void refill() {
        fillFrom(WATER, new ItemStack(Items.WATER_BUCKET), bucket(), 1000);
    }

    @Override
    public List<Need> missing(int fluidMb, boolean burning) {
        List<Need> out = new java.util.ArrayList<>();
        if (!isFormed()) {
            out.add(need(ModBlocks.ILLYRIUM_CASING.get(), "need.bsp_core.structure"));
        }
        if (!items.getStackInSlot(IN).is(ModItems.DIRTY_ILLYRIUM_DUST.get())) {
            out.add(need(ModItems.DIRTY_ILLYRIUM_DUST.get(), "need.bsp_core.dirty_dust"));
        }
        ItemStack filter = items.getStackInSlot(FILTER);
        if (!(filter.getItem() instanceof FilterItem f) || f.usesLeft(filter) <= 0) {
            out.add(need(ModItems.FILTERS.get(FilterItem.Tier.IRON).get(), "need.bsp_core.filter"));
        }
        if (fluidMb < BSPConfig.REFINERY_WATER.get()) {
            out.add(need(Items.WATER_BUCKET, "need.bsp_core.water"));
        }
        if (!fits(OUT, mostOut())) {
            out.add(need(ModItems.PURE_ILLYRIUM_DUST.get(), "need.bsp_core.output_full"));
        }
        return out;
    }

    @Override
    public ItemStack slotIcon(int slot) {
        if (isRfSlot(slot)) {
            return new ItemStack(ModItems.RF_UPGRADES.get(0).get());
        }
        return switch (slot) {
            case IN -> new ItemStack(ModItems.DIRTY_ILLYRIUM_DUST.get());
            case WATER -> new ItemStack(Items.WATER_BUCKET);
            case FILTER -> new ItemStack(ModItems.FILTERS.get(FilterItem.Tier.IRON).get());
            case 5, 6, 7 -> new ItemStack(ModItems.REFINING_YIELD_MODULE.get());
            default -> new ItemStack(ModItems.PURE_ILLYRIUM_DUST.get());
        };
    }

    @Override
    public net.minecraft.network.chat.Component slotHint(int slot) {
        if (isRfSlot(slot)) {
            return net.minecraft.network.chat.Component.translatable("hint.bsp_core.rf");
        }
        return net.minecraft.network.chat.Component.translatable(switch (slot) {
            case IN -> "hint.bsp_core.dirty_dust";
            case WATER -> "hint.bsp_core.water";
            case FILTER -> "hint.bsp_core.filter";
            case 5, 6, 7 -> "hint.bsp_core.refining_module";
            default -> "hint.bsp_core.out_pure";
        });
    }

    @Override
    public String titleKey() {
        return "block.bsp_core.illyrium_refinery";
    }
}
