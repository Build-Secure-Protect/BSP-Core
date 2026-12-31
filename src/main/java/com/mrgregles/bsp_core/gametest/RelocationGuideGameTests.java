package com.mrgregles.bsp_core.gametest;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.network.RelocationViewPacket;
import com.mrgregles.bsp_core.registry.ModBlocks;
import com.mrgregles.bsp_core.relocation.machine.CoreStructure;
import com.mrgregles.bsp_core.relocation.machine.CoreStructures;
import com.mrgregles.bsp_core.relocation.machine.ExampleMachines;
import com.mrgregles.bsp_core.relocation.machine.ExampleMachines.Demo;
import com.mrgregles.bsp_core.relocation.machine.InputPortBlock;
import com.mrgregles.bsp_core.relocation.machine.PartKind;
import com.mrgregles.bsp_core.relocation.machine.RelocationCoreBlockEntity;
import com.mrgregles.bsp_core.relocation.region.RegionCount;
import com.mrgregles.bsp_core.relocation.region.RegionCounts;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundCustomPayloadPacket;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/** GameTests for the Base Teleporter's Assembly Guides: what they show is built and judged by the real rules, and the core opens one while it is unfinished. */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class RelocationGuideGameTests {
    private static final String EMPTY = "empty", BATCH = "relocation_guide";

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new GameTestAssertException(what);
        }
    }

    private static List<BlockPos> build(GameTestHelper h, BlockPos core, Demo demo, boolean optional) {
        List<BlockPos> all = new ArrayList<>();
        for (ExampleMachines.Step s : ExampleMachines.steps(demo)) {
            if (s.optional() && !optional) {
                continue;
            }
            for (ExampleMachines.Part p : s.parts()) {
                BlockPos at = core.offset(p.rel());
                check(!all.contains(at), "two parts in one place: " + p.rel());
                h.setBlock(at, p.state());
                all.add(at);
            }
        }
        return all;
    }

    private static void tower(GameTestHelper h, boolean optional) {
        BlockPos c = new BlockPos(4, 3, 4), abs = h.absolutePos(c);
        List<BlockPos> all = build(h, c, Demo.TOWER, optional);
        h.succeedWhen(() -> {
            CoreStructure s = CoreStructures.get(h.getLevel(), abs);
            check(s != null, "the core has finished its walk");
            for (BlockPos p : all) {
                PartKind k = PartKind.of(h.getBlockState(p));
                check(k == null || k == PartKind.CORE || k == PartKind.FRAME || s.nodes().containsKey(h.absolutePos(p)), "joins the core: " + h.getBlockState(p) + " at " + p.subtract(c));
            }
            check(s.mirrored(h.getLevel()), "earns the mirrored bonus");
            check(s.anchorsAllSides(h.getLevel()), "earns the anchors bonus");
            check(s.ports(h.getLevel(), InputPortBlock.Type.ENERGY) == 1 && s.ports(h.getLevel(), InputPortBlock.Type.PLASMA) == 1, "a port for energy and one for plasma");
            check(h.getBlockState(c.above().north()).isAir(), "the core's screen is free to click");
            check(!ExampleMachines.unfinished(h.getLevel(), abs), "nothing a jump needs is missing");
            for (ExampleMachines.Step step : ExampleMachines.steps(Demo.TOWER)) {
                for (ExampleMachines.Part p : step.parts()) {
                    check(step.optional() && !optional || h.getBlockState(c.offset(p.rel())) == p.state(), "stands in the world as the guide draws it: " + p.state() + ", not " + h.getBlockState(c.offset(p.rel())));
                }
            }
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 100)
    public static void relocation_guide_tower_is_a_working_machine(GameTestHelper h) {
        tower(h, false);
    }

    @GameTest(template = EMPTY, batch = BATCH + "_2", timeoutTicks = 100)
    public static void relocation_guide_tower_keeps_its_bonuses_with_the_optional_parts(GameTestHelper h) {
        tower(h, true);
    }

    @GameTest(template = EMPTY, batch = BATCH + "_3", timeoutTicks = 200)
    public static void relocation_guide_pylons_hold_the_region_shown(GameTestHelper h) {
        BlockPos c = new BlockPos(8, 2, 9), abs = h.absolutePos(c);
        build(h, c, Demo.REGION, true);
        ((RelocationCoreBlockEntity) h.getBlockEntity(c)).setRegion(ExampleMachines.REGION);
        h.succeedWhen(() -> {
            RegionCount n = RegionCounts.get(h.getLevel(), abs);
            check(n != null && n.complete(), "the region is counted");
            check(n.pylonsNeeded() == 4 && n.pylonsStanding() == 4 && n.emptyQuarters().isEmpty(), "as many pylons as needed, one in each quarter: " + n.pylonsStanding() + " of " + n.pylonsNeeded() + ", empty " + n.emptyQuarters());
            for (ExampleMachines.Step s : ExampleMachines.steps(Demo.REGION)) {
                for (ExampleMachines.Part p : s.parts()) {
                    check(ExampleMachines.REGION.contains(BlockPos.ZERO, Direction.NORTH, p.rel()) != s.key().equals("beacon"), "the base is inside the region, the beacon outside: " + s.key() + " " + p.rel());
                }
            }
        });
    }

    @GameTest(template = EMPTY, batch = BATCH + "_4", timeoutTicks = 100)
    public static void relocation_guide_panels_make_one_screen(GameTestHelper h) {
        BlockPos c = new BlockPos(4, 2, 4);
        build(h, c, Demo.PANELS, true);
        h.succeedWhen(() -> {
            int[] r = ((RelocationCoreBlockEntity) h.getBlockEntity(c)).screenRect();
            check(java.util.Arrays.equals(r, new int[]{-1, 0, 1, 2}), "a screen three wide and three high: " + java.util.Arrays.toString(r));
        });
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public static void relocation_guide_every_block_opens_one_that_shows_it(GameTestHelper h) {
        for (var b : ModBlocks.RELOCATION_BLOCKS) {
            shows(b.get());
        }
        shows(ModBlocks.TELEPORT_PYLON.get());
        shows(ModBlocks.LANDING_BEACON.get());
        check(ExampleMachines.of(Blocks.STONE) == null, "stone opens none");
        h.succeed();
    }

    /** A book and an Ender Pearl make the Base Teleporter Guide, and the book it names is there. */
    @GameTest(template = EMPTY, batch = BATCH)
    public static void relocation_guide_book_is_crafted(GameTestHelper h) {
        if (!net.minecraftforge.fml.ModList.get().isLoaded("patchouli")) {
            h.succeed();
            return;
        }
        var grid = new net.minecraft.world.inventory.TransientCraftingContainer(new net.minecraft.world.inventory.AbstractContainerMenu(null, -1) {
            @Override
            public net.minecraft.world.item.ItemStack quickMoveStack(net.minecraft.world.entity.player.Player p, int slot) {
                return net.minecraft.world.item.ItemStack.EMPTY;
            }

            @Override
            public boolean stillValid(net.minecraft.world.entity.player.Player p) {
                return true;
            }
        }, 2, 2);
        grid.setItem(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BOOK));
        grid.setItem(1, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ENDER_PEARL));
        var made = h.getLevel().getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING, grid, h.getLevel())
                .map(r -> r.assemble(grid, h.getLevel().registryAccess())).orElse(net.minecraft.world.item.ItemStack.EMPTY);
        check(made.hasTag() && "bsp_core:teleporter_guide".equals(made.getTag().getString("patchouli:book")), "the guide is crafted: " + made + " " + made.getTag());
        check(BSPCore.class.getResource("/data/bsp_core/patchouli_books/teleporter_guide/book.json") != null, "the book it opens is in the mod");
        h.succeed();
    }

    /** Every information page of a Base Teleporter block or chip names the guide and what it is crafted from. */
    @GameTest(template = EMPTY, batch = BATCH)
    public static void relocation_recipe_pages_name_the_guide(GameTestHelper h) throws java.io.IOException {
        com.google.gson.JsonObject lang;
        try (var in = new java.io.InputStreamReader(BSPCore.class.getResourceAsStream("/assets/bsp_core/lang/en_us.json"), java.nio.charset.StandardCharsets.UTF_8)) {
            lang = com.google.gson.JsonParser.parseReader(in).getAsJsonObject();
        }
        for (String page : java.util.List.of("core", "parts", "input_port", "armour", "chips")) {
            namesGuide(lang, "relocation_" + page);
        }
        namesGuide(lang, "teleport_pylon");
        namesGuide(lang, "landing_beacon");
        h.succeed();
    }

    private static void namesGuide(com.google.gson.JsonObject lang, String page) {
        String text = lang.get("jei.bsp_core.info." + page).getAsString();
        check(text.contains("Base Teleporter Guide") && text.contains("a Book and an Ender Pearl"), "the page names the guide and its recipe: " + page);
    }

    private static void shows(net.minecraft.world.level.block.Block block) {
        Demo d = ExampleMachines.of(block);
        check(d != null, "opens a guide: " + block);
        check(ExampleMachines.steps(d).stream().flatMap(s -> s.parts().stream()).anyMatch(p -> p.state().is(block)), "the guide it opens shows it: " + block);
    }

    /** The view in a packet to the player, or null when it is another packet. */
    @javax.annotation.Nullable
    private static CompoundTag view(Object packet) {
        if (!(packet instanceof ClientboundCustomPayloadPacket p) || !RelocationTestTeams.ours(packet)) {
            return null;
        }
        FriendlyByteBuf buf = new FriendlyByteBuf(p.getData().copy());
        buf.readUnsignedByte();
        return RelocationViewPacket.decode(buf).data();
    }

    /** Sneaking and right-clicking shows how to build an unfinished machine, to anyone and without taking it; a finished one opens as always. */
    @GameTest(template = EMPTY, batch = BATCH + "_5", timeoutTicks = 200)
    public static void relocation_guide_opens_from_an_unfinished_core(GameTestHelper h) {
        var player = RelocationTestTeams.wired(h);
        BlockPos c = new BlockPos(4, 2, 4), abs = h.absolutePos(c);
        for (ExampleMachines.Part p : ExampleMachines.steps(Demo.TOWER).get(0).parts()) {
            h.setBlock(c.offset(p.rel()), p.state());
        }
        RelocationCoreBlockEntity be = (RelocationCoreBlockEntity) h.getBlockEntity(c);
        player.player().setPos(Vec3.atCenterOf(abs.north(2)));
        Runnable click = () -> {
            player.sent();
            h.getLevel().getBlockState(abs.above()).use(h.getLevel(), player.player(), net.minecraft.world.InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(abs.above()), Direction.NORTH, abs.above(), false));
        };
        h.runAfterDelay(10, () -> {
            player.player().setShiftKeyDown(true);
            click.run();
            var views = player.sent().stream().map(RelocationGuideGameTests::view).filter(java.util.Objects::nonNull).toList();
            check(views.size() == 1 && views.get(0).getBoolean("Guide") && !views.get(0).getBoolean("Open"), "the guide opens, not the screen: " + views);
            check(be.owner() == null, "looking at the guide does not take the core");
            build(h, c, Demo.TOWER, false);
        });
        h.runAfterDelay(30, () -> {
            click.run();
            var views = player.sent().stream().map(RelocationGuideGameTests::view).filter(java.util.Objects::nonNull).toList();
            check(views.size() == 1 && views.get(0).getBoolean("Open") && !views.get(0).getBoolean("Guide"), "a finished machine opens its screen: " + views.size());
            h.succeed();
        });
    }

    /** The guide is offered while any one of the parts a jump needs is missing, and a plain click always opens the core's own screen. */
    @GameTest(template = EMPTY, batch = BATCH + "_6", timeoutTicks = 500)
    public static void relocation_guide_is_offered_while_a_part_is_missing(GameTestHelper h) {
        var player = RelocationTestTeams.wired(h);
        BlockPos c = new BlockPos(4, 2, 4), abs = h.absolutePos(c);
        for (ExampleMachines.Part p : ExampleMachines.steps(Demo.TOWER).get(0).parts()) {
            h.setBlock(c.offset(p.rel()), p.state());
        }
        player.player().setPos(Vec3.atCenterOf(abs.north(2)));
        h.runAfterDelay(10, () -> {
            player.sent();
            h.getLevel().getBlockState(abs).use(h.getLevel(), player.player(), net.minecraft.world.InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(abs), Direction.NORTH, abs, false));
            var views = player.sent().stream().map(RelocationGuideGameTests::view).filter(java.util.Objects::nonNull).toList();
            check(views.size() == 1 && views.get(0).getBoolean("Open"), "a plain click on an unfinished core opens its screen: " + views);
            build(h, c, Demo.TOWER, false);
        });
        var needed = new java.util.ArrayList<java.util.List<ExampleMachines.Part>>();
        for (ExampleMachines.Step s : ExampleMachines.steps(Demo.TOWER)) {
            switch (s.key()) {
                case "anchors", "cells", "reservoirs" -> needed.add(s.parts());
                case "ports" -> s.parts().forEach(p -> needed.add(java.util.List.of(p)));
                default -> {
                }
            }
        }
        check(needed.size() == 5, "five kinds of part are needed: " + needed.size());
        for (int i = 0; i < needed.size(); i++) {
            var parts = needed.get(i);
            h.runAfterDelay(40 + i * 60L, () -> {
                check(!ExampleMachines.unfinished(h.getLevel(), abs), "the whole machine is finished before " + parts);
                parts.forEach(p -> h.setBlock(c.offset(p.rel()), net.minecraft.world.level.block.Blocks.AIR));
            });
            h.runAfterDelay(70 + i * 60L, () -> {
                check(ExampleMachines.unfinished(h.getLevel(), abs), "without " + parts + " it is unfinished");
                parts.forEach(p -> h.setBlock(c.offset(p.rel()), p.state()));
            });
        }
        // the plasma port joins through the energy port, so taking that one out loses both: here it is set to plasma instead
        long last = 40 + needed.size() * 60L;
        BlockPos energy = c.offset(0, 1, 1);
        h.runAfterDelay(last, () -> {
            var port = h.getBlockState(energy);
            var type = com.mrgregles.bsp_core.relocation.machine.InputPortBlock.TYPE;
            check(port.getValue(type) == com.mrgregles.bsp_core.relocation.machine.InputPortBlock.Type.ENERGY, "the energy port stands there: " + port);
            h.setBlock(energy, port.setValue(type, com.mrgregles.bsp_core.relocation.machine.InputPortBlock.Type.PLASMA));
        });
        h.runAfterDelay(last + 30, () -> {
            check(ExampleMachines.unfinished(h.getLevel(), abs), "with two plasma ports and none for energy it is unfinished");
            h.succeed();
        });
    }
}
