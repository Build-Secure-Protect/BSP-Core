package com.mrgregles.bsp_core.gametest;

import com.mrgregles.bsp_core.BSPCore;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * RL-13a: every Base Teleporter recipe (the owner's approved table, 2026-12-19, the armour's with its block in RL-13c) loads, takes exactly the agreed parts, gives the
 * agreed count, and crafts in a real crafting grid, where it is the only recipe that matches (no clash with any other loaded recipe,
 * the pack's mods included in a {@code -PwithPipes} run).
 */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class RelocationRecipeGameTests {
    private static final String EMPTY = "empty";

    /** name -> "count; part xN, part xN, ..." with parts as registry ids (bsp_core: may be left out); a tag part is written #tag. */
    private static final Map<String, String> WANT = new LinkedHashMap<>();

    static {
        WANT.put("relocation_core", "1; charged_magnatite_ingot x2, teleport_core x1, illyrium_processor x2, machine_chassis x1, reinforced_casing x2, magnet_core x1");
        WANT.put("relocation_energy_cell", "1; tetrium_plate x4, minecraft:redstone_block x2, copper_tetrium_coil x2, machine_chassis x1");
        WANT.put("relocation_plasma_reservoir", "1; tetrium_plate x4, illyrium_glass x4, tank_casing x1");
        WANT.put("relocation_input_port", "1; tetrium_ingot x1, #forge:ingots/steel x4, #forge:ingots/bronze x4"); // or, with no such metals about, iron and copper
        WANT.put("stability_anchor", "1; tetrium_plate x2, magnet_core x1, charged_magnatite_ingot x2, machine_chassis x1, minecraft:obsidian x3");
        WANT.put("warp_coil", "1; copper_tetrium_coil x4, charged_resonance_crystal x2, minecraft:ender_pearl x2, machine_chassis x1");
        WANT.put("relocation_trigger", "1; tetrium_plate x4, minecraft:redstone x3, basic_control_circuit x1, minecraft:comparator x1");
        WANT.put("upgrade_bay", "1; illyrium_glass x3, illyrium_processor x2, machine_chassis x1, tetrium_plate x2, circuit_substrate x1");
        WANT.put("display_panel", "4; tetrium_plate x4, illyrium_glass x4, basic_control_circuit x1");
        WANT.put("relocation_conduit", "8; tetrium_plate x6, copper_tetrium_coil x2, minecraft:redstone x1");
        WANT.put("relocation_frame", "8; tetrium_plate x4, minecraft:iron_bars x4");
        WANT.put("teleport_pylon", "2; minecraft:end_rod x1, tetrium_plate x4, resonance_crystal x1, magnatite_ingot x1");
        WANT.put("relocation_armour", "8; tetrium_plate x3, slag_brick x3");
        WANT.put("landing_beacon", "1; illyrium_glass x2, minecraft:ender_eye x1, tetrium_plate x5, dimensional_core x1");
        String chip = "illyrium_glass x1, circuit_substrate x1, illyrium_processor x1, ";
        WANT.put("range_upgrade", "1; " + chip + "minecraft:ender_eye x1, charged_resonance_crystal x1");
        WANT.put("overwrite_upgrade", "1; " + chip + "blast_charge x1, minecraft:diamond x1");
        WANT.put("allegiance_filter", "1; " + chip + "#minecraft:banners x1, minecraft:lead x1");
        WANT.put("shock_dampener_1", "1; " + chip + "minecraft:slime_block x1");
        WANT.put("shock_dampener_2", "1; shock_dampener_1 x1, magnet_core x1, charged_magnatite_ingot x2");
        WANT.put("shock_dampener_3", "1; shock_dampener_2 x1, dimensional_core x1, reinforced_casing x2");
    }

    private static ResourceLocation id(String s) {
        return s.contains(":") ? new ResourceLocation(s) : new ResourceLocation(BSPCore.MODID, s);
    }

    /** The items of an item tag. */
    private static ItemStack[] tagged(String tag) {
        return net.minecraft.world.item.crafting.Ingredient.of(net.minecraft.tags.ItemTags.create(new ResourceLocation(tag))).getItems().clone();
    }

    private static boolean same(ItemStack[] a, ItemStack[] b) {
        java.util.function.Function<ItemStack[], java.util.Set<Item>> items = s -> java.util.Arrays.stream(s).map(ItemStack::getItem).collect(java.util.stream.Collectors.toSet());
        return items.apply(a).equals(items.apply(b));
    }

    private static TransientCraftingContainer grid() {
        AbstractContainerMenu menu = new AbstractContainerMenu(null, -1) {
            @Override
            public ItemStack quickMoveStack(Player player, int slot) {
                return ItemStack.EMPTY;
            }

            @Override
            public boolean stillValid(Player player) {
                return true;
            }
        };
        return new TransientCraftingContainer(menu, 3, 3);
    }

    @GameTest(template = EMPTY, batch = "relocation_recipes")
    public static void relocation_every_part_and_chip_crafts_from_its_agreed_recipe(GameTestHelper h) {
        var level = h.getLevel();
        var manager = level.getRecipeManager();
        boolean metals = java.util.stream.Stream.of("steel", "bronze").allMatch(m -> BuiltInRegistries.ITEM.getTag(net.minecraft.tags.ItemTags.create(new ResourceLocation("forge:ingots/" + m))).filter(t -> t.size() > 0).isPresent());
        for (var e : WANT.entrySet()) {
            String name = e.getKey();
            String[] spec = (metals ? e.getValue() : e.getValue().replace("ingots/steel", "ingots/iron").replace("ingots/bronze", "ingots/copper")).split(";\\s*", 2);
            var recipe = manager.byKey(id(name)).orElse(null);
            h.assertTrue(recipe instanceof CraftingRecipe, "the " + name + " recipe loads as a crafting recipe");
            ItemStack out = recipe.getResultItem(level.registryAccess());
            h.assertTrue(out.is(BuiltInRegistries.ITEM.get(id(name))) && out.getCount() == Integer.parseInt(spec[0]), name + " gives " + spec[0] + ", got " + out);
            // exactly the agreed parts
            Map<String, Integer> want = new HashMap<>(), got = new HashMap<>();
            for (String part : spec[1].split(",\\s*")) {
                String[] p = part.split(" x");
                want.merge(p[0].startsWith("#") ? p[0] : id(p[0]).toString(), Integer.parseInt(p[1]), Integer::sum);
            }
            for (var ing : recipe.getIngredients()) {
                if (ing.isEmpty()) {
                    continue;
                }
                ItemStack[] options = ing.getItems();
                String key = want.keySet().stream().filter(k -> k.startsWith("#") && same(tagged(k.substring(1)), options)).findFirst()
                        .orElse(BuiltInRegistries.ITEM.getKey(options[0].getItem()).toString());
                got.merge(key, 1, Integer::sum);
            }
            h.assertTrue(got.equals(want), name + " takes " + want + ", got " + got);
            // crafts in a real grid, and nothing else matches the same grid
            TransientCraftingContainer grid = grid();
            var ings = recipe.getIngredients();
            int width = recipe instanceof ShapedRecipe s ? s.getWidth() : 3;
            for (int i = 0; i < ings.size(); i++) {
                ItemStack[] options = ings.get(i).getItems();
                if (options.length > 0) {
                    grid.setItem((i / width) * 3 + i % width, options[0].copy());
                }
            }
            List<CraftingRecipe> matches = manager.getRecipesFor(RecipeType.CRAFTING, grid, level);
            h.assertTrue(matches.size() == 1 && matches.get(0).getId().equals(id(name)),
                    name + "'s grid matches only its own recipe, got " + matches.stream().map(r -> r.getId().toString()).toList());
            ItemStack made = matches.get(0).assemble(grid, level.registryAccess());
            Item wantItem = BuiltInRegistries.ITEM.get(id(name));
            h.assertTrue(made.is(wantItem) && made.getCount() == Integer.parseInt(spec[0]), name + " is made from its grid");
        }
        h.succeed();
    }
}
