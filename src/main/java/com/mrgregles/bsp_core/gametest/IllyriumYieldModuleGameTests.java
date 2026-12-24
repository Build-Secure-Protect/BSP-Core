package com.mrgregles.bsp_core.gametest;

import com.mrgregles.bsp_core.BSPConfig;
import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.machine.IllyriumCrucibleBlockEntity;
import com.mrgregles.bsp_core.machine.IllyriumRefineryBlockEntity;
import com.mrgregles.bsp_core.machine.MachineBlock;
import com.mrgregles.bsp_core.machine.MachineBlockEntity;
import com.mrgregles.bsp_core.machine.MachineMenu;
import com.mrgregles.bsp_core.machine.MultiblockControllerBlockEntity;
import com.mrgregles.bsp_core.registry.ModBlocks;
import com.mrgregles.bsp_core.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * GameTests for the Illyrium yield modules (vault note "Illyrium Yield - 2026-12-19"): Alloy Yield Modules in an Illyrium Crucible
 * add a nugget each to the alloy (3 to 6), Refining Yield Modules give the Refinery a chance of a second Pure Dust, only the modules
 * fitted all through a job count, a job with a chance of a second dust waits for room for it, the slots sit where the screens show them,
 * and machines saved before the module slots load with every item in place. Batch {@code yield_config}: these tests shorten job
 * times in the config and put them back.
 */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class IllyriumYieldModuleGameTests {
    private static final String EMPTY = "empty", BATCH = "yield_config";

    private static <T extends MultiblockControllerBlockEntity> T build(GameTestHelper h, BlockPos at, Block controller, Fluid fluid) {
        h.setBlock(at, controller.defaultBlockState().setValue(MachineBlock.FACING, Direction.NORTH));
        @SuppressWarnings("unchecked")
        T c = (T) h.getBlockEntity(at);
        for (var part : c.parts()) {
            h.getLevel().setBlockAndUpdate(part.pos(), part.block().defaultBlockState());
        }
        c.getCapability(ForgeCapabilities.FLUID_HANDLER, null).orElseThrow(IllegalStateException::new)
                .fill(new FluidStack(fluid, 8000), IFluidHandler.FluidAction.EXECUTE);
        return c;
    }

    private static void fit(MachineBlockEntity m, int modules, net.minecraft.world.item.Item module) {
        for (int i = 0; i < 3; i++) {
            m.getItems().setStackInSlot(5 + i, i < modules ? new ItemStack(module) : ItemStack.EMPTY);
        }
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void alloy_modules_fit_only_their_slots_and_add_a_nugget_each(GameTestHelper h) {
        BlockPos p = new BlockPos(3, 1, 3);
        h.setBlock(p, ModBlocks.ILLYRIUM_CRUCIBLE.get().defaultBlockState().setValue(MachineBlock.FACING, Direction.NORTH));
        IllyriumCrucibleBlockEntity c = (IllyriumCrucibleBlockEntity) h.getBlockEntity(p);
        ItemStack alloy = new ItemStack(ModItems.ALLOY_YIELD_MODULE.get()), refining = new ItemStack(ModItems.REFINING_YIELD_MODULE.get());
        h.assertTrue(c.getItems().getSlots() == 8 && IllyriumCrucibleBlockEntity.MODULE_SLOTS == 3, "eight slots: five as before, three for modules");
        h.assertTrue(c.getItems().isItemValid(5, alloy) && c.getItems().isItemValid(7, alloy), "an Alloy Yield Module fits the module slots");
        h.assertFalse(c.getItems().isItemValid(5, refining) || c.getItems().isItemValid(0, alloy), "a Refining module does not, nor does an Alloy module go in an input");
        int base = BSPConfig.ICRUC_NUGGETS_OUT.get(), per = BSPConfig.ICRUC_PER_MODULE.get();
        h.assertTrue(BSPConfig.ICRUC_PER_MODULE.getDefault() == 1, "one nugget per module by default");
        for (int n = 0; n <= 3; n++) {
            fit(c, n, ModItems.ALLOY_YIELD_MODULE.get());
            h.assertTrue(c.modules() == n && c.alloyNuggets() == base + per * n, n + " modules: " + c.alloyNuggets() + " nuggets");
        }
        h.assertTrue(base != 3 || c.alloyNuggets() == 6, "with the defaults, three modules make 3 nuggets into 6");
        // the UPGRADES row: three touching module slots, then the RF slot after its gap
        h.assertTrue(MachineMenu.upgradeX(c, 0, 3) == MachineMenu.UP_X && MachineMenu.upgradeX(c, 2, 3) == MachineMenu.UP_X + 2 * MachineMenu.UP_STEP
                && MachineMenu.upgradeX(c, 3, 3) == MachineMenu.rfX(3), "modules at 196, 214, 232; RF after the gap");
        h.succeed();
    }

    /** Runs {@code body} each tick; on any failure puts the config back first (Forge saves every set to the test world's file). */
    private static void eachTick(GameTestHelper h, Runnable restore, Runnable body) {
        h.onEachTick(() -> {
            try {
                body.run();
            } catch (RuntimeException | Error e) {
                restore.run();
                throw e;
            }
        });
        h.runAtTickTime(290, restore);
    }

    /**
     * A job counts the fewest modules fitted at any point while it runs: one added mid-job does not count, and one taken out mid-job
     * still costs the job if it is put back before the end.
     */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 300)
    public void an_alloy_job_counts_the_fewest_modules_fitted_while_it_ran(GameTestHelper h) {
        int ticks = BSPConfig.ICRUC_ALLOY_TICKS.get();
        Runnable restore = () -> BSPConfig.ICRUC_ALLOY_TICKS.set(ticks);
        BSPConfig.ICRUC_ALLOY_TICKS.set(20);
        IllyriumCrucibleBlockEntity c = build(h, new BlockPos(3, 1, 3), ModBlocks.ILLYRIUM_CRUCIBLE.get(), Fluids.LAVA);
        int base = BSPConfig.ICRUC_NUGGETS_OUT.get(), per = BSPConfig.ICRUC_PER_MODULE.get();
        int[] step = {0};
        eachTick(h, restore, () -> {
            int progress = c.data.get(0);
            ItemStack out = c.getItems().getStackInSlot(3);
            if (step[0] == 0 && c.isFormed()) {
                fit(c, 1, ModItems.ALLOY_YIELD_MODULE.get());
                c.getItems().setStackInSlot(0, new ItemStack(ModItems.PURE_ILLYRIUM_DUST.get(), 3));
                c.getItems().setStackInSlot(1, new ItemStack(ModItems.TETRIUM_DUST.get(), 3));
                step[0] = 1;
            } else if (step[0] == 1 && progress >= 8) {
                fit(c, 3, ModItems.ALLOY_YIELD_MODULE.get()); // added mid-job: does not count for this job
                step[0] = 2;
            } else if (step[0] == 2 && out.getCount() > 0) {
                h.assertTrue(out.getCount() == base + per, "modules added mid-job did not count: " + out.getCount() + ", want " + (base + per));
                step[0] = 3;
            } else if (step[0] == 3 && progress >= 6) {
                fit(c, 1, ModItems.ALLOY_YIELD_MODULE.get()); // the second job started with three; two out for a moment
                step[0] = 4;
            } else if (step[0] == 4 && progress >= 12) {
                fit(c, 3, ModItems.ALLOY_YIELD_MODULE.get()); // and back before the end
                step[0] = 5;
            } else if (step[0] == 5 && out.getCount() > base + per) {
                h.assertTrue(out.getCount() == 2 * (base + per), "modules out for a moment cost the job: " + out.getCount() + ", want " + 2 * (base + per));
                step[0] = 6;
            } else if (step[0] == 6 && c.getItems().getStackInSlot(0).isEmpty()) {
                h.assertTrue(out.getCount() == 2 * (base + per) + base + 3 * per, "three modules all through the third job: " + out.getCount());
                restore.run();
                h.succeed();
            }
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 300)
    public void refining_modules_give_a_second_dust_and_wait_for_room(GameTestHelper h) {
        int ticks = BSPConfig.REFINERY_TICKS.get();
        double chance = BSPConfig.REFINERY_MODULE_CHANCE.get();
        Runnable restore = () -> {
            BSPConfig.REFINERY_TICKS.set(ticks);
            BSPConfig.REFINERY_MODULE_CHANCE.set(chance);
        };
        IllyriumRefineryBlockEntity r = build(h, new BlockPos(3, 1, 3), ModBlocks.ILLYRIUM_REFINERY.get(), Fluids.WATER);
        ItemStack refining = new ItemStack(ModItems.REFINING_YIELD_MODULE.get());
        h.assertTrue(r.getItems().getSlots() == 8 && r.getItems().isItemValid(6, refining) && !r.getItems().isItemValid(6, new ItemStack(ModItems.ALLOY_YIELD_MODULE.get())),
                "a Refining Yield Module fits the refinery's module slots");
        // the UPGRADES row: filter, gap, three modules, gap, RF
        h.assertTrue(MachineMenu.upgradeX(r, 0, 4) == MachineMenu.UP_X && MachineMenu.upgradeX(r, 1, 4) == MachineMenu.UP_X + MachineMenu.UP_STEP + MachineMenu.RF_GAP
                && MachineMenu.upgradeX(r, 4, 4) == MachineMenu.rfX(4) + MachineMenu.RF_GAP, "filter, gap, modules, gap, RF");
        BSPConfig.REFINERY_TICKS.set(20);
        BSPConfig.REFINERY_MODULE_CHANCE.set(1.0 / 3.0); // three modules: always a second dust, so the test is certain
        int[] step = {0};
        eachTick(h, restore, () -> {
            int progress = r.data.get(0);
            ItemStack out = r.getItems().getStackInSlot(3);
            if (step[0] == 0 && r.isFormed()) {
                r.getItems().setStackInSlot(2, new ItemStack(ModItems.FILTERS.get(com.mrgregles.bsp_core.material.FilterItem.Tier.DIAMOND).get()));
                fit(r, 0, ModItems.REFINING_YIELD_MODULE.get());
                r.getItems().setStackInSlot(0, new ItemStack(ModItems.DIRTY_ILLYRIUM_DUST.get(), 2));
                step[0] = 1;
            } else if (step[0] == 1 && progress >= 8) {
                fit(r, 3, ModItems.REFINING_YIELD_MODULE.get()); // added mid-job: does not count for this job
                step[0] = 2;
            } else if (step[0] == 2 && out.getCount() > 0) {
                h.assertTrue(out.getCount() == 1, "modules added mid-job gave no second dust, got " + out.getCount());
                step[0] = 3;
            } else if (step[0] == 3 && r.getItems().getStackInSlot(0).isEmpty()) {
                h.assertTrue(Math.abs(r.secondDustChance() - 1.0) < 1e-9 && out.getCount() == 3, "with three modules all through, one Dirty Dust gave two: " + out.getCount());
                // a full output with room for one: the job waits instead of losing the second dust
                r.getItems().setStackInSlot(3, new ItemStack(ModItems.PURE_ILLYRIUM_DUST.get(), 63));
                r.getItems().setStackInSlot(0, new ItemStack(ModItems.DIRTY_ILLYRIUM_DUST.get(), 1));
                step[0] = 4;
            } else if (step[0] >= 4 && step[0] < 44) {
                step[0]++;
                if (step[0] == 44) {
                    h.assertTrue(r.getItems().getStackInSlot(0).getCount() == 1 && r.getItems().getStackInSlot(3).getCount() == 63, "with room for one dust only, the job waits");
                    BSPConfig.REFINERY_MODULE_CHANCE.set(0.0);
                }
            } else if (step[0] == 44 && r.getItems().getStackInSlot(0).isEmpty()) {
                h.assertTrue(r.getItems().getStackInSlot(3).getCount() == 64, "with no chance of a second dust, modules or not, the job fills the last space");
                restore.run();
                h.succeed();
            }
        });
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void machines_saved_before_the_module_slots_keep_their_items(GameTestHelper h) {
        BlockPos p = new BlockPos(3, 1, 3), q = new BlockPos(3, 1, 8);
        h.setBlock(p, ModBlocks.ILLYRIUM_CRUCIBLE.get().defaultBlockState().setValue(MachineBlock.FACING, Direction.NORTH));
        h.setBlock(q, ModBlocks.ILLYRIUM_REFINERY.get().defaultBlockState().setValue(MachineBlock.FACING, Direction.NORTH));
        for (BlockPos at : new BlockPos[]{p, q}) {
            MachineBlockEntity m = (MachineBlockEntity) h.getBlockEntity(at);
            m.getItems().setStackInSlot(0, at == p ? new ItemStack(ModItems.PURE_ILLYRIUM_DUST.get(), 5) : new ItemStack(ModItems.DIRTY_ILLYRIUM_DUST.get(), 5));
            CompoundTag tag = m.saveWithoutMetadata();
            CompoundTag items = tag.getCompound("Items");
            ListTag list = items.getList("Items", 10);
            list.removeIf(t -> ((CompoundTag) t).getInt("Slot") >= 5);
            items.putInt("Size", 5); // as saved before the module slots
            m.load(tag);
            h.assertTrue(m.getItems().getSlots() == 8 && m.getItems().getStackInSlot(0).getCount() == 5, at + ": eight slots after loading a five-slot save, the input kept");
        }
        h.succeed();
    }
}
