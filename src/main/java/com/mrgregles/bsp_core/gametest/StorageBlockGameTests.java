package com.mrgregles.bsp_core.gametest;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.machine.IllyriumCrucibleBlockEntity;
import com.mrgregles.bsp_core.machine.MagneticCentrifugeBlockEntity;
import com.mrgregles.bsp_core.machine.TetriumCrucibleBlockEntity;
import com.mrgregles.bsp_core.registry.ModBlocks;
import com.mrgregles.bsp_core.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Map;

/**
 * GameTests for the storage blocks (vault note "Storage Blocks - Brief"): nine of each material craft into its block and the
 * block crafts back into nine; the machines refuse the blocks; the blocks carry the agreed tags and light; the melting
 * recipes give nine items' worth and the Raw Illyrium and Dirty Illyrium blocks never melt; the Block of Magnatite pulls
 * dropped items within 5 blocks and leaves the rest alone, and a pasted one that missed its first tick arms one on a random tick.
 */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class StorageBlockGameTests {
    private static final String EMPTY = "empty";

    /** Block id to the item nine of which make it. */
    private static final Map<String, String> PARTS = Map.of(
            "tetrium_block", "tetrium_ingot", "illyrium_block", "illyrium_ingot", "magnatite_block", "magnatite_ingot",
            "raw_tetrium_block", "raw_tetrium", "raw_illyrium_block", "raw_illyrium", "raw_magnatite_block", "raw_magnatite",
            "dirty_illyrium_block", "dirty_illyrium_ingot", "tetrium_slag_block", "tetrium_slag", "carbon_block", "carbon_dust");

    private static Item item(String id) {
        return ForgeRegistries.ITEMS.getValue(new ResourceLocation(BSPCore.MODID, id));
    }

    @GameTest(template = EMPTY)
    public void storage_blocks_craft_from_nine_and_back(GameTestHelper h) {
        var level = h.getLevel();
        var recipes = level.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING);
        h.assertTrue(PARTS.size() == ModBlocks.STORAGE_BLOCKS.size(), "a part for every storage block");
        for (var e : PARTS.entrySet()) {
            Item block = item(e.getKey()), part = item(e.getValue());
            h.assertTrue(block != Items.AIR && part != Items.AIR, "registered: " + e);
            boolean up = false, down = false;
            for (var r : recipes) {
                ItemStack out = r.getResultItem(level.registryAccess());
                var in = r.getIngredients().stream().filter(i -> !i.isEmpty()).toList();
                if (out.is(block) && out.getCount() == 1 && in.size() == 9 && in.stream().allMatch(i -> i.test(new ItemStack(part)))) {
                    up = true;
                }
                if (out.is(part) && out.getCount() == 9 && in.size() == 1 && in.get(0).test(new ItemStack(block))) {
                    down = true;
                }
            }
            h.assertTrue(up, "nine " + e.getValue() + " craft one " + e.getKey());
            h.assertTrue(down, "one " + e.getKey() + " crafts back into nine " + e.getValue());
        }
        h.succeed();
    }

    /** The machines take inputs by the bsp_core:*_ores tags; the blocks are on none of them, nor in the ore list the viewer pages read. */
    @GameTest(template = EMPTY)
    public void machines_refuse_storage_blocks(GameTestHelper h) {
        for (var it : ModItems.STORAGE_ITEMS) {
            ItemStack stack = new ItemStack(it.get());
            h.assertFalse(stack.is(TetriumCrucibleBlockEntity.TETRIUM_ORES), it.getId() + " is not a Tetrium Crucible input");
            h.assertFalse(stack.is(IllyriumCrucibleBlockEntity.ILLYRIUM_ORES), it.getId() + " is not an Illyrium Crucible input");
            h.assertFalse(stack.is(MagneticCentrifugeBlockEntity.MAGNATITE_ORES), it.getId() + " is not a Magnetic Centrifuge input");
            h.assertFalse(ModItems.ORE_ITEMS.contains(it), it.getId() + " stays out of the ore list");
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void storage_blocks_tags_and_light(GameTestHelper h) {
        for (var b : ModBlocks.STORAGE_BLOCKS) {
            var state = b.get().defaultBlockState();
            String id = b.getId().getPath();
            boolean ingot = id.equals("tetrium_block") || id.equals("illyrium_block") || id.equals("magnatite_block");
            h.assertTrue(state.is(BlockTags.MINEABLE_WITH_PICKAXE), id + " is mined with a pickaxe");
            h.assertTrue(state.requiresCorrectToolForDrops(), id + " needs the right tool");
            h.assertTrue(state.is(id.equals("illyrium_block") ? BlockTags.NEEDS_DIAMOND_TOOL : BlockTags.NEEDS_IRON_TOOL), id + ": tool tier");
            h.assertTrue(state.is(BlockTags.BEACON_BASE_BLOCKS) == ingot, id + (ingot ? " is" : " is not") + " a beacon base");
            h.assertTrue(state.getLightEmission() == (id.equals("illyrium_block") ? 6 : 0), id + " light " + state.getLightEmission());
            h.assertTrue(b.get().defaultDestroyTime() == 5.0F, id + " has iron-block strength");
        }
        h.succeed();
    }

    /** Read from the recipe files, so it holds without Tinkers or Thermal loaded. */
    @GameTest(template = EMPTY)
    public void storage_blocks_melt_to_nine_items_worth(GameTestHelper h) {
        var resources = h.getLevel().getServer().getResourceManager();
        Map<String, Integer> want = Map.of("tetrium_block", 810, "illyrium_block", 810, "magnatite_block", 810, "raw_tetrium_block", 360, "raw_magnatite_block", 270);
        for (String kind : new String[] {"tinkers_melting", "thermal_crucible"}) {
            for (var e : want.entrySet()) {
                var file = new ResourceLocation(BSPCore.MODID, "recipes/molten/" + kind + "_" + e.getKey() + ".json");
                var res = resources.getResource(file);
                h.assertTrue(res.isPresent(), "missing " + file);
                try (var reader = res.get().openAsReader()) {
                    var result = com.google.gson.JsonParser.parseReader(reader).getAsJsonObject().get("result");
                    int mb = (result.isJsonArray() ? result.getAsJsonArray().get(0) : result).getAsJsonObject().get("amount").getAsInt();
                    h.assertTrue(mb == e.getValue(), file + " melts to " + mb + " mB, want " + e.getValue());
                } catch (java.io.IOException ex) {
                    h.fail(file + ": " + ex);
                }
            }
            for (String never : new String[] {"raw_illyrium_block", "dirty_illyrium_block", "tetrium_slag_block", "carbon_block"}) {
                h.assertFalse(resources.getResource(new ResourceLocation(BSPCore.MODID, "recipes/molten/" + kind + "_" + never + ".json")).isPresent(), never + " never melts");
            }
        }
        h.succeed();
    }

    /** A block written without onPlace (as some world editors do) has no pull tick; its first random tick arms one, and a second does not add another. */
    @GameTest(template = EMPTY)
    public void magnatite_block_without_a_tick_arms_one_on_a_random_tick(GameTestHelper h) {
        BlockPos rel = new BlockPos(4, 2, 4), abs = h.absolutePos(rel);
        var level = h.getLevel();
        var block = ModBlocks.MAGNATITE_BLOCK.get();
        h.setBlock(rel, block);
        level.getBlockTicks().clearArea(new net.minecraft.world.level.levelgen.structure.BoundingBox(abs));
        h.assertFalse(level.getBlockTicks().hasScheduledTick(abs, block), "a pasted block starts without a tick");
        h.assertTrue(block.isRandomlyTicking(block.defaultBlockState()), "the block takes random ticks");
        block.randomTick(block.defaultBlockState(), level, abs, level.random);
        h.assertTrue(level.getBlockTicks().hasScheduledTick(abs, block), "the random tick armed the pull");
        block.randomTick(block.defaultBlockState(), level, abs, level.random);
        h.assertTrue(level.getBlockTicks().hasScheduledTick(abs, block), "still armed after a second random tick");
        h.succeed();
    }

    private static ItemEntity drop(GameTestHelper h, double x, double z, boolean pinned) {
        Vec3 at = h.absoluteVec(new Vec3(x, 2.05, z));
        ItemEntity item = new ItemEntity(h.getLevel(), at.x, at.y, at.z, new ItemStack(Items.COBBLESTONE));
        item.setDeltaMovement(Vec3.ZERO);
        item.setNeverPickUp();
        item.setUnlimitedLifetime();
        if (pinned) {
            item.getPersistentData().putBoolean("PreventRemoteMovement", true);
        }
        h.getLevel().addFreshEntity(item);
        return item;
    }

    /** A cobblestone item 4 blocks out is pulled most of the way in; one 7 blocks out, and one marked PreventRemoteMovement, stay put. */
    @GameTest(template = EMPTY, timeoutTicks = 200)
    public void magnatite_block_pulls_items_within_five_blocks(GameTestHelper h) {
        for (int x = 0; x < 24; x++) {
            for (int z = 4; z < 17; z++) {
                h.setBlock(new BlockPos(x, 1, z), Blocks.SMOOTH_STONE);
                h.setBlock(new BlockPos(x, 8, z), Blocks.BARRIER);
            }
        }
        BlockPos magnet = new BlockPos(3, 2, 10);
        h.setBlock(magnet, ModBlocks.MAGNATITE_BLOCK.get());
        Vec3 centre = h.absoluteVec(Vec3.atCenterOf(magnet));
        ItemEntity near = drop(h, 7.5, 10.5, false), far = drop(h, 10.5, 10.5, false), pinned = drop(h, 3.5, 14.5, true);
        double nearStart = near.position().distanceTo(centre), farStart = far.position().distanceTo(centre), pinnedStart = pinned.position().distanceTo(centre);
        h.runAfterDelay(100, () -> {
            double nearNow = near.position().distanceTo(centre), farNow = far.position().distanceTo(centre), pinnedNow = pinned.position().distanceTo(centre);
            h.assertTrue(nearNow < nearStart - 1.5, "the item 4 blocks out was pulled in: " + String.format("%.2f -> %.2f", nearStart, nearNow));
            h.assertTrue(Math.abs(farNow - farStart) < 0.05, "the item 7 blocks out stayed: " + String.format("%.2f -> %.2f", farStart, farNow));
            h.assertTrue(Math.abs(pinnedNow - pinnedStart) < 0.05, "the PreventRemoteMovement item stayed: " + String.format("%.2f -> %.2f", pinnedStart, pinnedNow));
            h.succeed();
        });
    }
}
