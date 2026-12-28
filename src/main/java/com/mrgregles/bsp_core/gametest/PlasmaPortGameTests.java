package com.mrgregles.bsp_core.gametest;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.machine.MachineBlock;
import com.mrgregles.bsp_core.machine.MultiblockControllerBlockEntity;
import com.mrgregles.bsp_core.machine.StructurePartBlock;
import com.mrgregles.bsp_core.plasma.PlasmaBoost;
import com.mrgregles.bsp_core.plasma.PlasmaInjectorBlock;
import com.mrgregles.bsp_core.plasma.PlasmaInjectorBlockEntity;
import com.mrgregles.bsp_core.plasma.PlasmaPortBlock;
import com.mrgregles.bsp_core.plasma.PlasmaPortBlockEntity;
import com.mrgregles.bsp_core.projector.TotemCableBlock;
import com.mrgregles.bsp_core.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** GameTests for the Plasma Port: where a machine takes it, what it gives the machine, and that it does nothing anywhere else. */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class PlasmaPortGameTests {
    private static final String EMPTY = PlasmaNetworkGameTests.EMPTY, BATCH = PlasmaNetworkGameTests.BATCH;
    private static final List<Supplier<? extends Block>> MACHINES = List.of(ModBlocks.ILLYRIUM_CRUCIBLE, ModBlocks.ILLYRIUM_REFINERY, ModBlocks.MAGNETIC_CENTRIFUGE);

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new GameTestAssertException(what);
        }
    }

    /** The whole machine, its casings included. */
    private static MultiblockControllerBlockEntity build(GameTestHelper h, BlockPos at, Block controller, Direction facing) {
        h.setBlock(at, controller.defaultBlockState().setValue(MachineBlock.FACING, facing));
        MultiblockControllerBlockEntity c = (MultiblockControllerBlockEntity) h.getBlockEntity(at);
        for (var part : c.parts()) {
            h.getLevel().setBlockAndUpdate(part.pos(), part.block().defaultBlockState());
        }
        return c;
    }

    private static void port(GameTestHelper h, BlockPos abs, Direction socket) {
        h.getLevel().setBlockAndUpdate(abs, ModBlocks.PLASMA_PORT.get().defaultBlockState().setValue(PlasmaPortBlock.FACING, socket));
    }

    /** A 500 mB/t totem and a cable to the back of a machine whose controller stands at (10, 1, 6) facing north; the last cable is at (10, 1, 9). */
    private static void line(GameTestHelper h, int output) {
        PlasmaNetworkGameTests.source(h, new BlockPos(5, 1, 11), Direction.EAST, output, "plasma_port");
        for (BlockPos p : List.of(new BlockPos(7, 1, 11), new BlockPos(8, 1, 11), new BlockPos(9, 1, 11), new BlockPos(10, 1, 11), new BlockPos(10, 1, 10), new BlockPos(10, 1, 9))) {
            h.setBlock(p, PlasmaNetworkGameTests.cable(TotemCableBlock.Kind.ILLYRIUM));
        }
    }

    private static void eachWay(GameTestHelper h, java.util.function.BiConsumer<MultiblockControllerBlockEntity, Direction> then) {
        int i = 0;
        for (var machine : MACHINES) {
            for (Direction facing : Direction.Plane.HORIZONTAL) {
                then.accept(build(h, new BlockPos(3 + 5 * (i % 4), 1, 3 + 6 * (i / 4)), machine.get(), facing), facing);
                i++;
            }
        }
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void a_plasma_port_takes_the_place_of_the_casing_at_the_back(GameTestHelper h) {
        List<MultiblockControllerBlockEntity> all = new ArrayList<>();
        eachWay(h, (c, facing) -> {
            BlockPos back = c.getBlockPos().relative(facing.getOpposite(), 2);
            check(back.equals(c.plasmaPortPos()), "the port goes two behind the controller");
            check(c.parts().stream().anyMatch(p -> p.pos().equals(back) && (p.block() == ModBlocks.ILLYRIUM_CASING.get() || p.block() == ModBlocks.CENTRIFUGE_CASING.get())), "a casing's place");
            port(h, back, facing); // the wrong way round: the machine turns it
            check(c.missingParts().isEmpty(), "nothing missing with a port at the back of " + c.getBlockState());
            all.add(c);
        });
        h.succeedWhen(() -> {
            for (var c : all) {
                BlockState st = h.getLevel().getBlockState(c.plasmaPortPos());
                Direction facing = c.getBlockState().getValue(MachineBlock.FACING);
                check(c.isFormed(), "formed with a port: " + c.getBlockState());
                check(st.getValue(StructurePartBlock.FORMED) && st.getValue(PlasmaPortBlock.FACING) == facing.getOpposite(), "hidden, and its socket outward: " + st + " on " + c.getBlockState());
                check(c.plasmaPort() != null, "the machine finds its port");
            }
        });
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public static void a_plasma_port_fits_no_other_place(GameTestHelper h) {
        for (var machine : List.of(ModBlocks.ILLYRIUM_CRUCIBLE.get(), ModBlocks.TOTEM_FORGE.get())) {
            var c = build(h, new BlockPos(5, 1, 5), machine, Direction.NORTH);
            for (var part : c.parts()) {
                if (!part.pos().equals(c.plasmaPortPos())) {
                    check(!c.fits(part, ModBlocks.PLASMA_PORT.get().defaultBlockState()), "a port does not fit at " + part + " of " + machine);
                }
            }
        }
        h.succeed();
    }

    /** Machines built before the port existed keep their casing, and a port put in while the machine runs is taken in within a second. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public static void a_plasma_port_can_be_fitted_to_a_working_machine_and_taken_out(GameTestHelper h) {
        var c = build(h, new BlockPos(10, 1, 6), ModBlocks.ILLYRIUM_REFINERY.get(), Direction.NORTH);
        BlockPos at = c.plasmaPortPos();
        int[] step = {0};
        h.onEachTick(() -> {
            BlockState st = h.getLevel().getBlockState(at);
            if (step[0] == 0 && c.isFormed()) {
                check(c.plasmaPort() == null, "no port yet");
                port(h, at, Direction.EAST);
                step[0] = 1;
            } else if (step[0] == 1 && PlasmaPortBlock.inMachine(st)) {
                check(c.isFormed() && st.getValue(PlasmaPortBlock.FACING) == Direction.SOUTH, "taken in, turned outward: " + st);
                h.getLevel().setBlockAndUpdate(c.getBlockPos(), Blocks.AIR.defaultBlockState());
                step[0] = 2;
            } else if (step[0] == 2) {
                check(!PlasmaPortBlock.inMachine(st), "the controller is gone: the port is a block again");
                h.succeed();
            }
        });
    }

    private static void speeds(GameTestHelper h, Block machine) {
        line(h, 3);
        var c = build(h, new BlockPos(10, 1, 6), machine, Direction.NORTH);
        port(h, c.plasmaPortPos(), Direction.WEST);
        h.succeedWhen(() -> {
            check(c.plasmaRate() >= 450, "about 500 mB/t through the port, got " + c.plasmaRate());
            check(Math.abs(c.plasmaFactor() - PlasmaBoost.factor(c.plasmaRate())) < 1e-9 && c.plasmaFactor() > 2.5, "the injector's own curve: x" + c.plasmaFactor());
            var served = c.plasmaPort().served(h.getLevel());
            check(served.block() == machine && !served.refused() && !served.unformed(), "Jade names the machine: " + served);
            check(c.plasmaPort().steadyNeed() == PlasmaBoost.topRate(), "the map says what it can use");
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 900)
    public static void a_plasma_port_speeds_an_illyrium_crucible(GameTestHelper h) {
        speeds(h, ModBlocks.ILLYRIUM_CRUCIBLE.get());
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 900)
    public static void a_plasma_port_speeds_an_illyrium_refinery(GameTestHelper h) {
        speeds(h, ModBlocks.ILLYRIUM_REFINERY.get());
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 900)
    public static void a_plasma_port_speeds_a_magnetic_centrifuge(GameTestHelper h) {
        speeds(h, ModBlocks.MAGNETIC_CENTRIFUGE.get());
    }

    /** The port and an injector add up, and never pass the top of the curve. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 900)
    public static void a_plasma_port_and_an_injector_add_up_to_the_top_speed_and_no_more(GameTestHelper h) {
        line(h, 3);
        var c = build(h, new BlockPos(10, 1, 6), ModBlocks.ILLYRIUM_CRUCIBLE.get(), Direction.NORTH);
        port(h, c.plasmaPortPos(), Direction.SOUTH);
        BlockPos inj = new BlockPos(12, 1, 8); // against the corner casing, fed by a branch of the same run
        h.setBlock(inj, ModBlocks.PLASMA_INJECTOR.get().defaultBlockState().setValue(PlasmaInjectorBlock.FACING, Direction.WEST));
        for (BlockPos p : List.of(new BlockPos(11, 1, 10), new BlockPos(12, 1, 10), new BlockPos(13, 1, 10), new BlockPos(13, 1, 9), new BlockPos(13, 1, 8))) {
            h.setBlock(p, PlasmaNetworkGameTests.cable(TotemCableBlock.Kind.ILLYRIUM));
        }
        h.succeedWhen(() -> {
            int a = c.plasmaPort() == null ? 0 : c.plasmaPort().rate(), b = ((PlasmaInjectorBlockEntity) h.getBlockEntity(inj)).rate();
            check(a > 100 && b > 100, "both are fed: port " + a + ", injector " + b);
            check(Math.abs(c.plasmaRate() - a - b) <= 20, "the machine counts both: " + c.plasmaRate() + " from " + a + " and " + b);
            check(PlasmaBoost.factor(2 * PlasmaBoost.topRate()) == PlasmaBoost.factor(PlasmaBoost.topRate()) && c.plasmaFactor() <= PlasmaBoost.factor(PlasmaBoost.topRate()), "never past the top speed");
        });
    }

    /** Only the socket takes a cable, and a port outside a finished machine takes no plasma and speeds nothing. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 900)
    public static void a_plasma_port_on_its_own_takes_no_plasma(GameTestHelper h) {
        line(h, 3);
        BlockPos alone = new BlockPos(10, 1, 8), fed = new BlockPos(11, 1, 10);
        h.setBlock(alone.east(), PlasmaNetworkGameTests.cable(TotemCableBlock.Kind.ILLYRIUM)); // before the port, so that it looks for a side when the port comes
        port(h, h.absolutePos(alone), Direction.SOUTH);
        h.setBlock(alone.north(), Blocks.FURNACE);
        h.setBlock(fed, ModBlocks.PLASMA_INJECTOR.get().defaultBlockState().setValue(PlasmaInjectorBlock.FACING, Direction.EAST)); // shows that the run is live
        h.succeedWhen(() -> {
            h.assertBlockProperty(alone.south(), TotemCableBlock.SIDES[Direction.NORTH.get3DDataValue()], true);
            h.assertBlockProperty(alone.east(), TotemCableBlock.SIDES[Direction.WEST.get3DDataValue()], false);
            check(((PlasmaInjectorBlockEntity) h.getBlockEntity(fed)).rate() >= 450, "the run is live, all of it for the injector");
            check(((PlasmaPortBlockEntity) h.getBlockEntity(alone)).rate() == 0, "nothing for a port that is part of no machine");
        });
    }

    @GameTest(template = EMPTY)
    public static void a_plasma_port_is_made_from_an_injector_and_a_casing(GameTestHelper h) {
        var recipe = h.getLevel().getRecipeManager().byKey(new net.minecraft.resources.ResourceLocation(BSPCore.MODID, "plasma_port")).orElseThrow();
        check(recipe.getResultItem(h.getLevel().registryAccess()).is(ModBlocks.PLASMA_PORT.get().asItem()) && recipe.getResultItem(h.getLevel().registryAccess()).getCount() == 1, "one port");
        check(recipe.getIngredients().size() == 2 && recipe.getIngredients().stream().anyMatch(i -> i.test(new ItemStack(ModBlocks.PLASMA_INJECTOR.get())))
                && recipe.getIngredients().stream().anyMatch(i -> i.test(new ItemStack(ModBlocks.ILLYRIUM_CASING.get()))), "one injector and one casing");
        h.succeed();
    }

    private static boolean cut(GameTestHelper h, com.mrgregles.bsp_core.relocation.Box box) {
        String why = new com.mrgregles.bsp_core.relocation.compat.BspCoreHandler().refusal(h.getLevel(), box, box);
        return why != null && why.contains("cut by the edge");
    }

    /** A box round the port that leaves its machine out cuts the machine. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void a_jump_that_takes_the_port_without_its_machine_is_refused(GameTestHelper h) {
        var c = build(h, new BlockPos(10, 1, 6), ModBlocks.MAGNETIC_CENTRIFUGE.get(), Direction.NORTH);
        port(h, c.plasmaPortPos(), Direction.SOUTH);
        h.succeedWhen(() -> {
            check(c.plasmaPort() != null, "formed with its port");
            BlockPos at = c.plasmaPortPos();
            var alone = com.mrgregles.bsp_core.relocation.Box.of(h.getLevel().dimension(), at, at);
            var whole = com.mrgregles.bsp_core.relocation.Box.of(h.getLevel().dimension(), at.offset(-3, -1, -4), at.offset(3, 3, 3));
            check(cut(h, alone), "the port without its machine is refused");
            check(!cut(h, whole), "with its machine it goes");
        });
    }

    /** The Tank Glass in a plasma block, such as an injector's barrel, is drawn see-through: in the cutout layer it would be a solid sheet that hides the plasma. */
    @GameTest(template = EMPTY)
    public static void plasma_glass_is_drawn_see_through(GameTestHelper h) {
        for (String model : List.of("block/plasma_injector", "block/projector_base", "block/plasma_valve", "item/plasma_injector")) {
            try (var in = PlasmaPortGameTests.class.getResourceAsStream("/assets/bsp_core/models/" + model + ".json")) {
                check(in != null, "no model " + model);
                String type = com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject().get("render_type").getAsString();
                check(type.equals("minecraft:translucent"), model + " is drawn as " + type);
            } catch (java.io.IOException e) {
                throw new GameTestAssertException(model + ": " + e);
            }
        }
        h.succeed();
    }
}
