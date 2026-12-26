package com.mrgregles.bsp_core.gametest;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.relocation.BlockMover;
import com.mrgregles.bsp_core.relocation.Box;
import com.mrgregles.bsp_core.relocation.ExactCopy;
import com.mrgregles.bsp_core.relocation.Mask;
import com.mrgregles.bsp_core.relocation.RelocationHandlers;
import com.mrgregles.bsp_core.relocation.SpawnPoints;
import com.mrgregles.bsp_core.relocation.region.Region;
import com.mrgregles.bsp_core.relocation.region.Shape;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Vec3i;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.animal.Bee;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.GlowItemFrame;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.decoration.LeashFenceKnotEntity;
import net.minecraft.world.entity.decoration.Painting;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.entity.vehicle.ChestBoat;
import net.minecraft.world.entity.vehicle.MinecartChest;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.piston.PistonHeadBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

import javax.annotation.Nullable;

/**
 * Completion Plan RL-A3: every vanilla kind a base can hold, moved and restored through the exact-copy harness ({@link ExactMoves}):
 * machines at work, storage and looks, redstone with ticks and block events in flight, blocks with parts and levels, villagers, bees
 * and their points of interest, entities of every sort, items that point at a place, players' spawn points, light and heightmaps,
 * another world, and a shaped region. Each base sits in x 1-9, y 1-6, z 1-9 of the test, lands 12 east (or in the Nether), and both
 * places are walled in barrier.
 */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class RelocationExactVanillaGameTests {
    private static final String EMPTY = "empty";
    private static final String BATCH = "relocation_move";
    private static final Vec3i EAST = new Vec3i(12, 0, 0);
    private static final UUID OWNER = UUID.fromString("00000000-0000-0000-0000-00000000a3a3");

    private static void roof(GameTestHelper h) {
        for (int x = 0; x <= 23; x++) {
            for (int z = 0; z <= 23; z++) {
                h.setBlock(new BlockPos(x, 9, z), Blocks.BARRIER);
            }
        }
    }

    private static Box base(GameTestHelper h) {
        return Box.of(h.getLevel().dimension(), h.absolutePos(new BlockPos(1, 1, 1)), h.absolutePos(new BlockPos(9, 6, 9)));
    }

    /** Walls and records both places, then lays a stone floor (y 1) over the base. */
    private static ExactMoves.Plan plan(GameTestHelper h) {
        roof(h);
        ExactMoves.Plan p = ExactMoves.plan(h.getLevel(), base(h), EAST);
        for (int x = 1; x <= 9; x++) {
            for (int z = 1; z <= 9; z++) {
                h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
            }
        }
        return p;
    }

    private static void set(GameTestHelper h, int x, int y, int z, BlockState s) {
        h.setBlock(new BlockPos(x, y, z), s);
    }

    private static void set(GameTestHelper h, int x, int y, int z, Block b) {
        h.setBlock(new BlockPos(x, y, z), b);
    }

    @SuppressWarnings("unchecked")
    private static <T extends BlockEntity> T be(GameTestHelper h, int x, int y, int z) {
        return (T) h.getBlockEntity(new BlockPos(x, y, z));
    }

    private static <T extends Mob> T mob(GameTestHelper h, EntityType<T> type, int x, int y, int z) {
        T m = h.spawn(type, new BlockPos(x, y, z));
        m.setNoAi(true);
        m.setYRot(0);
        return m;
    }

    private static void edit(BlockEntity be, java.util.function.Consumer<CompoundTag> change) {
        CompoundTag t = be.saveWithoutMetadata();
        change.accept(t);
        be.load(t);
        be.setChanged();
    }

    /** The usual exact test with {@code stop} null; RL-A7c: else the move stops there and is restored (what a finished move does at its landing is not checked). */
    private static void go(GameTestHelper h, ExactMoves.Plan p, @Nullable ExactMoves.Stop stop, int idle, @Nullable Runnable justBefore, int budget,
                           @Nullable java.util.function.Consumer<ExactMoves.Move> afterMove) {
        go(h, p, stop, idle, justBefore, budget, afterMove, null);
    }

    private static void go(GameTestHelper h, ExactMoves.Plan p, @Nullable ExactMoves.Stop stop, int idle, @Nullable Runnable justBefore, int budget,
                           @Nullable java.util.function.Consumer<ExactMoves.Move> afterMove, @Nullable Runnable afterRestore) {
        if (stop == null) {
            ExactMoves.moveAndRestore(h, p, idle, justBefore, budget, afterMove, afterRestore);
        } else {
            ExactMoves.stopAndRestore(h, p, idle, justBefore, budget, stop, afterRestore);
        }
    }

    /** A shell of wool two blocks out round {@code box}, which no vibration crosses; the returned task puts back what stood there. */
    private static Runnable wool(ServerLevel level, Box box) {
        java.util.Map<BlockPos, BlockState> was = new java.util.LinkedHashMap<>();
        BlockPos lo = box.min().offset(-2, -2, -2), hi = box.max().offset(2, 2, 2);
        for (BlockPos q : BlockPos.betweenClosed(lo, hi)) {
            if (q.getX() == lo.getX() || q.getX() == hi.getX() || q.getY() == lo.getY() || q.getY() == hi.getY() || q.getZ() == lo.getZ()
                    || q.getZ() == hi.getZ()) {
                was.put(q.immutable(), level.getBlockState(q));
                level.setBlock(q, Blocks.WHITE_WOOL.defaultBlockState(), 2);
            }
        }
        return () -> was.forEach((q, st) -> level.setBlock(q, st, 2));
    }

    private static ItemStack compassTo(ServerLevel level, BlockPos lodestone) {
        ItemStack compass = new ItemStack(Items.COMPASS);
        CompoundTag t = compass.getOrCreateTag();
        t.put("LodestonePos", NbtUtils.writeBlockPos(lodestone));
        t.putString("LodestoneDimension", level.dimension().location().toString());
        t.putBoolean("LodestoneTracked", true);
        return compass;
    }

    private static void bed(GameTestHelper h, int x, int z) {
        set(h, x, 2, z + 1, Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.NORTH).setValue(BedBlock.PART, BedPart.FOOT));
        set(h, x, 2, z, Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.NORTH).setValue(BedBlock.PART, BedPart.HEAD));
    }

    // ---- machines at work: furnaces, a hopper chain, brewing, campfires, a beehive with bees, a beacon with its powers, a conduit

    private static void machines(GameTestHelper h) {
        set(h, 2, 2, 2, Blocks.FURNACE);
        ((Container) be(h, 2, 2, 2)).setItem(0, new ItemStack(Items.RAW_IRON, 8));
        ((Container) be(h, 2, 2, 2)).setItem(1, new ItemStack(Items.COAL, 4));
        set(h, 3, 2, 2, Blocks.BLAST_FURNACE);
        ((Container) be(h, 3, 2, 2)).setItem(0, new ItemStack(Items.RAW_GOLD, 8));
        ((Container) be(h, 3, 2, 2)).setItem(1, new ItemStack(Items.COAL, 4));
        set(h, 4, 2, 2, Blocks.SMOKER);
        ((Container) be(h, 4, 2, 2)).setItem(0, new ItemStack(Items.CHICKEN, 8));
        ((Container) be(h, 4, 2, 2)).setItem(1, new ItemStack(Items.COAL, 4));
        set(h, 6, 2, 2, Blocks.CHEST);
        set(h, 6, 3, 2, Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.DOWN));
        set(h, 6, 4, 2, Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.DOWN));
        ((Container) be(h, 6, 4, 2)).setItem(0, new ItemStack(Items.COBBLESTONE, 40));
        set(h, 8, 2, 2, Blocks.BREWING_STAND);
        BrewingStandBlockEntity brew = be(h, 8, 2, 2);
        ItemStack water = net.minecraft.world.item.alchemy.PotionUtils.setPotion(new ItemStack(Items.POTION), net.minecraft.world.item.alchemy.Potions.WATER);
        brew.setItem(0, water.copy());
        brew.setItem(2, water.copy());
        brew.setItem(3, new ItemStack(Items.NETHER_WART));
        brew.setItem(4, new ItemStack(Items.BLAZE_POWDER, 5));
        set(h, 2, 2, 4, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true));
        ((CampfireBlockEntity) be(h, 2, 2, 4)).placeFood(null, new ItemStack(Items.MUTTON), 600);
        set(h, 3, 2, 4, Blocks.SOUL_CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true));
        ((CampfireBlockEntity) be(h, 3, 2, 4)).placeFood(null, new ItemStack(Items.SALMON), 600);
        // a beehive with two bees inside that know their flower; the flower on grass
        set(h, 5, 1, 6, Blocks.GRASS_BLOCK);
        set(h, 5, 2, 6, Blocks.POPPY);
        set(h, 5, 2, 4, Blocks.BEEHIVE);
        BeehiveBlockEntity hive = be(h, 5, 2, 4);
        for (int i = 0; i < 2; i++) {
            Bee bee = EntityType.BEE.create(h.getLevel());
            bee.setSavedFlowerPos(h.absolutePos(new BlockPos(5, 2, 6)));
            hive.addOccupant(bee, i == 0);
        }
        // a beacon on a one-level pyramid with its powers chosen (it is under the roof, so it shines for nobody)
        for (int x = 2; x <= 4; x++) {
            for (int z = 6; z <= 8; z++) {
                set(h, x, 2, z, Blocks.IRON_BLOCK);
            }
        }
        set(h, 3, 3, 7, Blocks.BEACON);
        edit(be(h, 3, 3, 7), t -> t.putInt("Primary", MobEffect.getId(MobEffects.MOVEMENT_SPEED)));
        set(h, 7, 2, 7, Blocks.CONDUIT.defaultBlockState().setValue(ConduitBlock.WATERLOGGED, false));
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 300)
    public static void relocation_exact_vanilla_machines_at_work(GameTestHelper h) {
        ExactMoves.Plan p = plan(h);
        machines(h);
        ExactMoves.moveAndRestore(h, p, 30, null, 0, null);
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void relocation_exact_vanilla_machines_through_a_normal_move(GameTestHelper h) {
        ExactMoves.Plan p = plan(h);
        machines(h);
        ExactMoves.moveAndRestore(h, p, 30, null, 32, null);
    }

    /** RL-A7c: the machines at work, the move stopped partway through placing and restored. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void relocation_exact_vanilla_machines_stopped_partway_through_place(GameTestHelper h) {
        ExactMoves.Plan p = plan(h);
        machines(h);
        ExactMoves.stopAndRestore(h, p, 30, null, 0, ExactMoves.Stop.PARTWAY_THROUGH_PLACE, null);
    }

    /** RL-A7c: the machines at work, the move throwing partway through placing (an error) and restored. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void relocation_exact_vanilla_machines_stopped_by_an_error(GameTestHelper h) {
        ExactMoves.Plan p = plan(h);
        machines(h);
        ExactMoves.stopAndRestore(h, p, 30, null, 0, ExactMoves.Stop.AN_ERROR_PARTWAY_THROUGH_PLACE, null);
    }

    // ---- storage and looks

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 300)
    public static void relocation_exact_vanilla_storage_and_looks(GameTestHelper h) {
        relocation_exact_vanilla_storage_and_looks(h, null);
    }

    /** RL-A7c: the same base, the move stopped (once cleared) and restored. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void relocation_exact_vanilla_storage_stopped_once_cleared(GameTestHelper h) {
        relocation_exact_vanilla_storage_and_looks(h, ExactMoves.Stop.ONCE_CLEARED);
    }

    private static void relocation_exact_vanilla_storage_and_looks(GameTestHelper h, @Nullable ExactMoves.Stop stop) {
        ExactMoves.Plan p = plan(h);
        ServerLevel level = h.getLevel();
        set(h, 2, 2, 2, Blocks.TRAPPED_CHEST);
        ((Container) be(h, 2, 2, 2)).setItem(4, new ItemStack(Items.GOLD_INGOT, 9));
        set(h, 3, 2, 2, Blocks.SHULKER_BOX);
        ShulkerBoxBlockEntity shulker = be(h, 3, 2, 2);
        shulker.setItem(0, new ItemStack(Items.DIAMOND_PICKAXE));
        shulker.setCustomName(Component.literal("Tools"));
        set(h, 4, 2, 2, Blocks.DISPENSER);
        ((Container) be(h, 4, 2, 2)).setItem(1, new ItemStack(Items.ARROW, 30));
        set(h, 5, 2, 2, Blocks.DROPPER);
        ((Container) be(h, 5, 2, 2)).setItem(8, new ItemStack(Items.BONE, 3));
        set(h, 6, 2, 2, Blocks.LECTERN);
        ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
        CompoundTag bt = book.getOrCreateTag();
        bt.putString("title", "Base");
        bt.putString("author", "BSP");
        ListTag pages = new ListTag();
        for (String s : new String[]{"one", "two", "three"}) {
            pages.add(StringTag.valueOf(Component.Serializer.toJson(Component.literal(s))));
        }
        bt.put("pages", pages);
        bt.putBoolean("resolved", true);
        LecternBlock.tryPlaceBook(null, level, h.absolutePos(new BlockPos(6, 2, 2)), h.getBlockState(new BlockPos(6, 2, 2)), book);
        edit(be(h, 6, 2, 2), t -> t.putInt("Page", 1));
        set(h, 7, 2, 2, Blocks.CHISELED_BOOKSHELF);
        ChiseledBookShelfBlockEntity shelf = be(h, 7, 2, 2);
        shelf.setItem(0, new ItemStack(Items.BOOK));
        shelf.setItem(4, new ItemStack(Items.ENCHANTED_BOOK));
        set(h, 8, 2, 2, Blocks.DECORATED_POT);
        edit(be(h, 8, 2, 2), t -> {
            ListTag sherds = new ListTag();
            for (String s : new String[]{"minecraft:brick", "minecraft:arms_up_pottery_sherd", "minecraft:brick", "minecraft:skull_pottery_sherd"}) {
                sherds.add(StringTag.valueOf(s));
            }
            t.put("sherds", sherds);
        });
        set(h, 2, 3, 4, Blocks.OAK_HANGING_SIGN);
        SignBlockEntity hanging = be(h, 2, 3, 4);
        hanging.setText(new SignText().setMessage(0, Component.literal("Hanging")).setColor(net.minecraft.world.item.DyeColor.RED), true);
        hanging.setText(new SignText().setMessage(2, Component.literal("Back")), false);
        hanging.setWaxed(true);
        set(h, 3, 2, 4, Blocks.RED_BANNER);
        edit(be(h, 3, 2, 4), t -> {
            ListTag patterns = new ListTag();
            CompoundTag a = new CompoundTag();
            a.putString("Pattern", "cre");
            a.putInt("Color", 15);
            patterns.add(a);
            t.put("Patterns", patterns);
            t.putString("CustomName", "{\"text\":\"Flag\"}");
        });
        set(h, 4, 2, 4, Blocks.CREEPER_HEAD);
        set(h, 5, 2, 4, Blocks.ENCHANTING_TABLE);
        ((EnchantmentTableBlockEntity) be(h, 5, 2, 4)).setCustomName(Component.literal("Study"));
        set(h, 6, 2, 4, Blocks.SPAWNER);
        ((SpawnerBlockEntity) be(h, 6, 2, 4)).setEntityId(EntityType.ZOMBIE, level.random);
        set(h, 7, 2, 4, Blocks.SUSPICIOUS_SAND);
        edit(be(h, 7, 2, 4), t -> t.put("item", new ItemStack(Items.EMERALD).save(new CompoundTag())));
        set(h, 8, 2, 4, Blocks.JUKEBOX);
        ((JukeboxBlockEntity) be(h, 8, 2, 4)).setFirstItem(new ItemStack(Items.MUSIC_DISC_STAL));
        set(h, 2, 2, 6, Blocks.ENDER_CHEST);
        set(h, 3, 2, 6, Blocks.BARREL);
        ((BarrelBlockEntity) be(h, 3, 2, 6)).setCustomName(Component.literal("Seeds"));
        set(h, 4, 2, 6, Blocks.POTTED_POPPY);
        set(h, 5, 2, 6, Blocks.SCULK_SENSOR);
        set(h, 6, 2, 6, Blocks.CALIBRATED_SCULK_SENSOR);
        set(h, 7, 2, 6, Blocks.SCULK_CATALYST);
        set(h, 8, 2, 6, Blocks.SCULK_SHRIEKER);
        set(h, 2, 2, 8, Blocks.BELL);
        set(h, 3, 2, 8, Blocks.ANVIL);
        set(h, 4, 2, 8, Blocks.CARTOGRAPHY_TABLE);
        // RL-A7c: stopped, the places are held for a while, and the calibrated sensor hears 16 blocks out: a mob landing in the test next
        // door was noted in it (in the runs with the pack mods, where more tests stand round this one). Wool round both places together
        // keeps out what other tests do, and keeps in whatever this move and its restore do at either place (put back at the end: part
        // of it lies outside the test's own area)
        Runnable unwrap = stop == null ? null : wool(level, new Box(p.from.dimension(), p.from.min(), p.to.max()));
        go(h, p, stop, 5, null, 0, null, unwrap); // no end portal frame: it never moves (Q51)
    }

    // ---- redstone: power, delays, a comparator's output, observers, pistons extended and mid-move, block events in flight

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 300)
    public static void relocation_exact_vanilla_redstone(GameTestHelper h) {
        relocation_exact_vanilla_redstone(h, null);
    }

    /** RL-A7c: the same base, the move stopped (once captured) and restored. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void relocation_exact_vanilla_redstone_stopped_once_captured(GameTestHelper h) {
        relocation_exact_vanilla_redstone(h, ExactMoves.Stop.ONCE_CAPTURED);
    }

    private static void relocation_exact_vanilla_redstone(GameTestHelper h, @Nullable ExactMoves.Stop stop) {
        ExactMoves.Plan p = plan(h);
        set(h, 2, 2, 2, Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.FLOOR).setValue(LeverBlock.POWERED, true));
        set(h, 3, 2, 2, Blocks.REDSTONE_WIRE);
        set(h, 4, 2, 2, Blocks.REPEATER.defaultBlockState().setValue(RepeaterBlock.FACING, Direction.WEST).setValue(RepeaterBlock.DELAY, 3));
        set(h, 5, 2, 2, Blocks.REDSTONE_LAMP);
        set(h, 2, 2, 4, Blocks.CHEST);
        ((Container) be(h, 2, 2, 4)).setItem(0, new ItemStack(Items.STONE, 64));
        set(h, 3, 2, 4, Blocks.COMPARATOR.defaultBlockState().setValue(ComparatorBlock.FACING, Direction.WEST));
        set(h, 4, 2, 4, Blocks.REDSTONE_WIRE);
        set(h, 6, 2, 4, Blocks.DAYLIGHT_DETECTOR);
        set(h, 7, 2, 4, Blocks.TARGET);
        set(h, 8, 2, 4, Blocks.NOTE_BLOCK.defaultBlockState().setValue(NoteBlock.NOTE, 7));
        set(h, 2, 2, 6, Blocks.OBSERVER.defaultBlockState().setValue(ObserverBlock.FACING, Direction.EAST));
        set(h, 4, 2, 6, Blocks.STONE_BUTTON.defaultBlockState().setValue(ButtonBlock.FACE, AttachFace.FLOOR).setValue(ButtonBlock.POWERED, true));
        h.getLevel().scheduleTick(h.absolutePos(new BlockPos(4, 2, 6)), Blocks.STONE_BUTTON, 20);
        set(h, 6, 2, 6, Blocks.REDSTONE_TORCH);
        // a sticky piston standing extended with its head, powered from below
        set(h, 2, 1, 8, Blocks.REDSTONE_BLOCK);
        set(h, 2, 2, 8, Blocks.STICKY_PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.EAST).setValue(PistonBaseBlock.EXTENDED, true));
        set(h, 3, 2, 8, Blocks.PISTON_HEAD.defaultBlockState().setValue(PistonHeadBlock.FACING, Direction.EAST).setValue(PistonHeadBlock.TYPE, PistonType.STICKY));
        // a piston pushing as the box is read, one told to push in that very tick, and the note block played then
        set(h, 5, 2, 8, Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.EAST));
        set(h, 6, 2, 8, Blocks.OAK_PLANKS);
        set(h, 7, 3, 6, Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.SOUTH));
        set(h, 7, 3, 7, Blocks.OAK_PLANKS);
        h.runAtTickTime(29, () -> set(h, 5, 2, 7, Blocks.REDSTONE_BLOCK));
        go(h, p, stop, 30, () -> {
            set(h, 7, 4, 6, Blocks.REDSTONE_BLOCK);
            set(h, 8, 2, 5, Blocks.REDSTONE_BLOCK);
        }, 0, null);
    }

    // ---- blocks with parts or levels

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 300)
    public static void relocation_exact_vanilla_parts_and_levels(GameTestHelper h) {
        relocation_exact_vanilla_parts_and_levels(h, null);
    }

    /** RL-A7c: the same base, the move stopped (partway through clear) and restored. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void relocation_exact_vanilla_parts_and_levels_stopped_partway_through_clear(GameTestHelper h) {
        relocation_exact_vanilla_parts_and_levels(h, ExactMoves.Stop.PARTWAY_THROUGH_CLEAR);
    }

    private static void relocation_exact_vanilla_parts_and_levels(GameTestHelper h, @Nullable ExactMoves.Stop stop) {
        ExactMoves.Plan p = plan(h);
        set(h, 2, 2, 2, Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 1));
        set(h, 3, 2, 2, Blocks.LAVA_CAULDRON);
        set(h, 4, 2, 2, Blocks.POWDER_SNOW_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3));
        set(h, 5, 2, 2, Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 3).setValue(CandleBlock.LIT, true));
        set(h, 6, 2, 2, Blocks.TURTLE_EGG.defaultBlockState().setValue(TurtleEggBlock.EGGS, 3).setValue(TurtleEggBlock.HATCH, 1));
        set(h, 8, 2, 2, Blocks.CHIPPED_ANVIL);
        // a closed pool: a water source and a waterlogged slab with sea pickles beside it, walled so nothing flows
        for (int[] s : new int[][]{{7, 2}, {6, 3}, {8, 3}, {6, 4}, {8, 4}, {7, 5}}) {
            set(h, s[0], 2, s[1], Blocks.STONE);
        }
        set(h, 7, 2, 3, Blocks.WATER);
        set(h, 7, 2, 4, Blocks.SEA_PICKLE.defaultBlockState().setValue(SeaPickleBlock.PICKLES, 4).setValue(SeaPickleBlock.WATERLOGGED, true));
        set(h, 2, 2, 3, Blocks.RESPAWN_ANCHOR.defaultBlockState().setValue(RespawnAnchorBlock.CHARGE, 3));
        set(h, 3, 2, 3, Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, 5));
        set(h, 5, 2, 3, Blocks.AMETHYST_CLUSTER);
        set(h, 2, 2, 4, Blocks.TALL_GRASS.defaultBlockState().setValue(DoublePlantBlock.HALF, DoubleBlockHalf.LOWER));
        set(h, 2, 3, 4, Blocks.TALL_GRASS.defaultBlockState().setValue(DoublePlantBlock.HALF, DoubleBlockHalf.UPPER));
        set(h, 3, 2, 4, Blocks.SUNFLOWER.defaultBlockState().setValue(DoublePlantBlock.HALF, DoubleBlockHalf.LOWER));
        set(h, 3, 3, 4, Blocks.SUNFLOWER.defaultBlockState().setValue(DoublePlantBlock.HALF, DoubleBlockHalf.UPPER));
        set(h, 4, 2, 4, Blocks.BIG_DRIPLEAF_STEM);
        set(h, 4, 3, 4, Blocks.BIG_DRIPLEAF);
        set(h, 5, 2, 4, Blocks.PITCHER_PLANT.defaultBlockState().setValue(DoublePlantBlock.HALF, DoubleBlockHalf.LOWER));
        set(h, 5, 3, 4, Blocks.PITCHER_PLANT.defaultBlockState().setValue(DoublePlantBlock.HALF, DoubleBlockHalf.UPPER));
        for (int age = 0; age <= 6; age++) {
            set(h, 2 + age, 1, 6, Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE, age));
            set(h, 2 + age, 2, 6, Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, age));
        }
        for (int x = 2; x <= 5; x++) {
            set(h, x, 1, 8, Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE, 7));
        }
        set(h, 2, 2, 8, Blocks.CARROTS.defaultBlockState().setValue(CarrotBlock.AGE, 3));
        set(h, 3, 2, 8, Blocks.POTATOES.defaultBlockState().setValue(PotatoBlock.AGE, 5));
        set(h, 4, 2, 8, Blocks.BEETROOTS.defaultBlockState().setValue(BeetrootBlock.AGE, 2));
        set(h, 5, 2, 8, Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 7));
        set(h, 6, 1, 8, Blocks.GRASS_BLOCK);
        set(h, 6, 2, 8, Blocks.SWEET_BERRY_BUSH.defaultBlockState().setValue(SweetBerryBushBlock.AGE, 2));
        set(h, 7, 1, 8, Blocks.GRASS_BLOCK);
        set(h, 7, 2, 8, Blocks.OAK_SAPLING.defaultBlockState().setValue(SaplingBlock.STAGE, 1));
        set(h, 8, 2, 8, Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER).setValue(DoorBlock.OPEN, true));
        set(h, 8, 3, 8, Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER).setValue(DoorBlock.OPEN, true));
        set(h, 8, 2, 6, Blocks.SCAFFOLDING);
        go(h, p, stop, 5, null, 0, null);
    }

    // ---- villagers, bees, a turtle and an allay, with the places they remember and the points of interest they hold

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 300)
    public static void relocation_exact_vanilla_mobs_remember_their_places(GameTestHelper h) {
        relocation_exact_vanilla_mobs_remember_their_places(h, null);
    }

    /** RL-A7c: the same base, the move stopped (once the entities went) and restored. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void relocation_exact_vanilla_mobs_stopped_once_the_entities_went(GameTestHelper h) {
        relocation_exact_vanilla_mobs_remember_their_places(h, ExactMoves.Stop.ONCE_THE_ENTITIES_WENT);
    }

    /** RL-A7c: the same base, the move stopped once the old place was cleared: the points of interest the mobs hold went with it. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void relocation_exact_vanilla_mobs_stopped_once_cleared(GameTestHelper h) {
        relocation_exact_vanilla_mobs_remember_their_places(h, ExactMoves.Stop.ONCE_CLEARED);
    }

    private static void relocation_exact_vanilla_mobs_remember_their_places(GameTestHelper h, @Nullable ExactMoves.Stop stop) {
        ExactMoves.Plan p = plan(h);
        ServerLevel level = h.getLevel();
        set(h, 3, 2, 2, Blocks.LECTERN);
        bed(h, 5, 2);
        set(h, 7, 2, 2, Blocks.BELL);
        BlockPos lectern = h.absolutePos(new BlockPos(3, 2, 2)), bedHead = h.absolutePos(new BlockPos(5, 2, 2)), bell = h.absolutePos(new BlockPos(7, 2, 2));
        Villager v = mob(h, EntityType.VILLAGER, 4, 2, 5);
        v.setVillagerData(v.getVillagerData().setProfession(VillagerProfession.LIBRARIAN).setLevel(2));
        v.getBrain().setMemory(MemoryModuleType.JOB_SITE, GlobalPos.of(level.dimension(), lectern));
        v.getBrain().setMemory(MemoryModuleType.HOME, GlobalPos.of(level.dimension(), bedHead));
        v.getBrain().setMemory(MemoryModuleType.MEETING_POINT, GlobalPos.of(level.dimension(), bell));
        level.getPoiManager().take(t -> t.is(PoiTypes.LIBRARIAN), (t, pos) -> pos.equals(lectern), lectern, 1);
        level.getPoiManager().take(t -> t.is(PoiTypes.HOME), (t, pos) -> pos.equals(bedHead), bedHead, 1);
        level.getPoiManager().take(t -> t.is(PoiTypes.MEETING), (t, pos) -> pos.equals(bell), bell, 1);
        set(h, 8, 2, 7, Blocks.BEEHIVE);
        set(h, 6, 1, 8, Blocks.GRASS_BLOCK);
        set(h, 6, 2, 8, Blocks.DANDELION);
        Bee bee = mob(h, EntityType.BEE, 7, 2, 5);
        bee.setSavedFlowerPos(h.absolutePos(new BlockPos(6, 2, 8)));
        CompoundTag bt = new CompoundTag();
        bee.saveWithoutId(bt);
        bt.put("HivePos", NbtUtils.writeBlockPos(h.absolutePos(new BlockPos(8, 2, 7))));
        bee.load(bt);
        var turtle = mob(h, EntityType.TURTLE, 2, 2, 7);
        CompoundTag tt = new CompoundTag();
        turtle.saveWithoutId(tt);
        BlockPos home = h.absolutePos(new BlockPos(2, 2, 8));
        tt.putInt("HomePosX", home.getX());
        tt.putInt("HomePosY", home.getY());
        tt.putInt("HomePosZ", home.getZ());
        turtle.load(tt);
        set(h, 4, 2, 8, Blocks.NOTE_BLOCK);
        var allay = mob(h, EntityType.ALLAY, 4, 3, 7);
        allay.getBrain().setMemory(MemoryModuleType.LIKED_NOTEBLOCK_POSITION, GlobalPos.of(level.dimension(), h.absolutePos(new BlockPos(4, 2, 8))));
        go(h, p, stop, 5, null, 0, null);
    }

    // ---- entities: carts, boats, frames, a painting, a stand, a leash, a sitting pet, riders, and things that stand for a build

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 300)
    public static void relocation_exact_vanilla_entities(GameTestHelper h) {
        relocation_exact_vanilla_entities(h, null);
    }

    /** RL-A7c: the same base, the move stopped (once placed) and restored. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void relocation_exact_vanilla_entities_stopped_once_placed(GameTestHelper h) {
        relocation_exact_vanilla_entities(h, ExactMoves.Stop.ONCE_PLACED);
    }

    /** RL-A7c: the same base, the move stopped (partway through clear) and restored. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void relocation_exact_vanilla_entities_stopped_partway_through_clear(GameTestHelper h) {
        relocation_exact_vanilla_entities(h, ExactMoves.Stop.PARTWAY_THROUGH_CLEAR);
    }

    private static void relocation_exact_vanilla_entities(GameTestHelper h, @Nullable ExactMoves.Stop stop) {
        ExactMoves.Plan p = plan(h);
        ServerLevel level = h.getLevel();
        MinecartChest cart = h.spawn(EntityType.CHEST_MINECART, new BlockPos(2, 2, 2));
        cart.setItem(3, new ItemStack(Items.REDSTONE, 20));
        h.spawn(EntityType.HOPPER_MINECART, new BlockPos(3, 2, 2));
        Entity furnaceCart = h.spawn(EntityType.FURNACE_MINECART, new BlockPos(4, 2, 2));
        CompoundTag ft = new CompoundTag();
        furnaceCart.saveWithoutId(ft);
        // RL-A7c: stopped, the places are held for a while and living things go on living there (fuel burns, a chicken's egg comes
        // nearer, carts roll to a stop): the stopped variants keep still things, so what differs is the restore's doing
        ft.putShort("Fuel", (short) (stop == null ? 3600 : 0));
        furnaceCart.load(ft);
        Boat boat = h.spawn(EntityType.BOAT, new BlockPos(6, 2, 2));
        boat.setVariant(Boat.Type.BIRCH);
        (stop == null ? mob(h, EntityType.CHICKEN, 6, 2, 2) : mob(h, EntityType.PIG, 6, 2, 2)).startRiding(boat, true);
        ChestBoat chestBoat = h.spawn(EntityType.CHEST_BOAT, new BlockPos(8, 2, 2));
        chestBoat.setItem(0, new ItemStack(Items.APPLE, 5));
        // a planks wall along z 9 for a painting and frames
        for (int x = 2; x <= 8; x++) {
            for (int y = 2; y <= 5; y++) {
                set(h, x, y, 9, Blocks.OAK_PLANKS);
            }
        }
        Painting.create(level, h.absolutePos(new BlockPos(3, 3, 8)), Direction.NORTH).ifPresent(level::addFreshEntity);
        GlowItemFrame glow = new GlowItemFrame(level, h.absolutePos(new BlockPos(6, 3, 8)), Direction.NORTH);
        glow.setItem(new ItemStack(Items.CLOCK), false);
        glow.setRotation(3);
        level.addFreshEntity(glow);
        ItemFrame frame = new ItemFrame(level, h.absolutePos(new BlockPos(7, 2, 8)), Direction.NORTH);
        frame.setItem(new ItemStack(Items.MAP), false);
        level.addFreshEntity(frame);
        ArmorStand stand = h.spawn(EntityType.ARMOR_STAND, new BlockPos(2, 2, 5));
        CompoundTag st = new CompoundTag();
        stand.saveWithoutId(st);
        st.putBoolean("ShowArms", true);
        st.putBoolean("Small", true);
        stand.load(st);
        stand.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.TRIDENT));
        set(h, 4, 2, 5, Blocks.OAK_FENCE);
        Horse horse = mob(h, EntityType.HORSE, 4, 2, 6);
        horse.setTamed(true);
        horse.setOwnerUUID(OWNER);
        horse.equipSaddle(null);
        LeashFenceKnotEntity knot = LeashFenceKnotEntity.getOrCreateKnot(level, h.absolutePos(new BlockPos(4, 2, 5)));
        horse.setLeashedTo(knot, true);
        Wolf wolf = mob(h, EntityType.WOLF, 6, 2, 5);
        wolf.setTame(true);
        wolf.setOwnerUUID(OWNER);
        wolf.setOrderedToSit(true);
        wolf.setInSittingPose(true);
        wolf.setCollarColor(net.minecraft.world.item.DyeColor.LIME);
        var zombie = mob(h, EntityType.ZOMBIE, 8, 2, 5);
        zombie.setCustomName(Component.literal("Guard"));
        zombie.setPersistenceRequired();
        zombie.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
        var spider = mob(h, EntityType.SPIDER, 2, 2, 7);
        mob(h, EntityType.SKELETON, 2, 2, 7).startRiding(spider, true);
        Entity crystal = h.spawn(EntityType.END_CRYSTAL, new BlockPos(4, 2, 7));
        ((net.minecraft.world.entity.boss.enderdragon.EndCrystal) crystal).setShowBottom(false);
        Entity text = h.spawn(EntityType.TEXT_DISPLAY, new BlockPos(5, 4, 7));
        CompoundTag tx = new CompoundTag();
        text.saveWithoutId(tx);
        tx.putString("text", "{\"text\":\"Welcome\"}");
        text.load(tx);
        h.spawn(EntityType.BLOCK_DISPLAY, new BlockPos(6, 4, 7));
        h.spawn(EntityType.ITEM_DISPLAY, new BlockPos(7, 4, 7));
        h.spawn(EntityType.INTERACTION, new BlockPos(8, 2, 7));
        h.spawn(EntityType.MARKER, new BlockPos(8, 4, 7));
        go(h, p, stop, stop == null ? 5 : 60, null, 0, null);
    }

    // ---- items that point at a place: lodestone compasses in a chest, a shulker box inside it, a frame, a stand's hand; one points out

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 300)
    public static void relocation_exact_vanilla_compasses_follow_their_lodestone(GameTestHelper h) {
        relocation_exact_vanilla_compasses_follow_their_lodestone(h, null);
    }

    /** RL-A7c: the same base, the move stopped (once the entities went) and restored. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void relocation_exact_vanilla_compasses_stopped_once_the_entities_went(GameTestHelper h) {
        relocation_exact_vanilla_compasses_follow_their_lodestone(h, ExactMoves.Stop.ONCE_THE_ENTITIES_WENT);
    }

    private static void relocation_exact_vanilla_compasses_follow_their_lodestone(GameTestHelper h, @Nullable ExactMoves.Stop stop) {
        ExactMoves.Plan p = plan(h);
        ServerLevel level = h.getLevel();
        set(h, 2, 2, 2, Blocks.LODESTONE);
        BlockPos lodestone = h.absolutePos(new BlockPos(2, 2, 2));
        set(h, 11, 2, 5, Blocks.LODESTONE); // between the two places: stays, and so do compasses pointing at it
        BlockPos outside = h.absolutePos(new BlockPos(11, 2, 5));
        set(h, 3, 2, 2, Blocks.CHEST);
        Container chest = (Container) be(h, 3, 2, 2);
        chest.setItem(0, compassTo(level, lodestone));
        chest.setItem(1, compassTo(level, outside));
        ItemStack shulker = new ItemStack(Items.SHULKER_BOX);
        CompoundTag inner = new CompoundTag();
        ListTag items = new ListTag();
        CompoundTag slot = compassTo(level, lodestone).save(new CompoundTag());
        slot.putByte("Slot", (byte) 0);
        items.add(slot);
        inner.put("Items", items);
        shulker.getOrCreateTag().put("BlockEntityTag", inner);
        chest.setItem(2, shulker);
        for (int x = 4; x <= 6; x++) {
            set(h, x, 2, 9, Blocks.OAK_PLANKS);
        }
        ItemFrame frame = new ItemFrame(level, h.absolutePos(new BlockPos(5, 2, 8)), Direction.NORTH);
        frame.setItem(compassTo(level, lodestone), false);
        level.addFreshEntity(frame);
        ArmorStand stand = h.spawn(EntityType.ARMOR_STAND, new BlockPos(7, 2, 5));
        stand.setItemSlot(EquipmentSlot.MAINHAND, compassTo(level, lodestone));
        go(h, p, stop, 5, null, 0, m -> {
            // and the item itself now points at the lodestone's new place, which is a lodestone
            BlockPos to = lodestone.offset(EAST);
            CompoundTag tag = ((Container) h.getLevel().getBlockEntity(h.absolutePos(new BlockPos(3, 2, 2)).offset(EAST))).getItem(0).getTag();
            if (tag == null || !NbtUtils.readBlockPos(tag.getCompound("LodestonePos")).equals(to) || !h.getLevel().getBlockState(to).is(Blocks.LODESTONE)) {
                throw new GameTestAssertException("the compass in the chest does not point at the moved lodestone: " + tag);
            }
        });
    }

    // ---- players' spawn points follow their bed (online at the move; away, when they join)

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 300)
    public static void relocation_exact_vanilla_spawn_points_follow_the_bed(GameTestHelper h) {
        relocation_exact_vanilla_spawn_points_follow_the_bed(h, null);
    }

    /** RL-A7c: the same base, the move stopped (once cleared) and restored. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void relocation_exact_vanilla_spawn_points_stopped_once_cleared(GameTestHelper h) {
        relocation_exact_vanilla_spawn_points_follow_the_bed(h, ExactMoves.Stop.ONCE_CLEARED);
    }

    private static void relocation_exact_vanilla_spawn_points_follow_the_bed(GameTestHelper h, @Nullable ExactMoves.Stop stop) {
        ExactMoves.Plan p = plan(h);
        ServerLevel level = h.getLevel();
        bed(h, 4, 4);
        set(h, 7, 2, 4, Blocks.RESPAWN_ANCHOR.defaultBlockState().setValue(RespawnAnchorBlock.CHARGE, 2));
        BlockPos head = h.absolutePos(new BlockPos(4, 2, 4)), anchor = h.absolutePos(new BlockPos(7, 2, 4));
        var away = net.minecraftforge.common.util.FakePlayerFactory.get(level, new com.mojang.authlib.GameProfile(UUID.randomUUID(), "bsp_a3_away"));
        var keeps = net.minecraftforge.common.util.FakePlayerFactory.get(level, new com.mojang.authlib.GameProfile(UUID.randomUUID(), "bsp_a3_keeps"));
        away.setRespawnPosition(level.dimension(), head, 90f, false, false);
        keeps.setRespawnPosition(level.dimension(), anchor, 0f, false, false);
        go(h, p, stop, 5, null, 0, m -> {
            // the fake players are not in the player list: what the move did for online players runs here as at a join
            SpawnPoints.atLogin(away);
            if (!head.offset(EAST).equals(away.getRespawnPosition()) || away.getRespawnAngle() != 90f) {
                throw new GameTestAssertException("the bed's spawn point did not follow: " + away.getRespawnPosition());
            }
            SpawnPoints.atLogin(keeps);
            if (!anchor.offset(EAST).equals(keeps.getRespawnPosition())) {
                throw new GameTestAssertException("the anchor's spawn point did not follow: " + keeps.getRespawnPosition());
            }
            // RL-A9i (A2.5): someone whose spawn point was not in the base as it went is not taken along by where the bed stood
            var stranger = net.minecraftforge.common.util.FakePlayerFactory.get(level, new com.mojang.authlib.GameProfile(UUID.randomUUID(), "bsp_a9i_other"));
            stranger.setRespawnPosition(level.dimension(), head, 0f, false, false);
            SpawnPoints.atLogin(stranger);
            if (!head.equals(stranger.getRespawnPosition())) {
                throw new GameTestAssertException("a stranger's spawn point followed the base: " + stranger.getRespawnPosition());
            }
            stranger.setRespawnPosition(level.dimension(), null, 0f, false, false);
        }, () -> {
            // after the restore, a join takes them home again
            SpawnPoints.atLogin(away);
            if (stop != null && stop.phase() == BlockMover.Phase.DONE) { // FR-7: rolled back and undone: the base is at the landing
                BlockPos want = level.getBlockState(head.offset(EAST)).getBlock() instanceof BedBlock ? head.offset(EAST) : head; // no bed, nowhere to go
                if (!want.equals(away.getRespawnPosition())) {
                    throw new GameTestAssertException("after the undo the spawn point is not at the landing: " + away.getRespawnPosition());
                }
                return;
            }
            if (!head.equals(away.getRespawnPosition())) {
                throw new GameTestAssertException("after the restore the spawn point did not come home: " + away.getRespawnPosition());
            }
            var stranger = net.minecraftforge.common.util.FakePlayerFactory.get(level, new com.mojang.authlib.GameProfile(UUID.randomUUID(), "bsp_a9i_other2"));
            stranger.setRespawnPosition(level.dimension(), head.offset(EAST), 0f, false, false);
            SpawnPoints.atLogin(stranger);
            if (!head.offset(EAST).equals(stranger.getRespawnPosition())) {
                throw new GameTestAssertException("a stranger's spawn point came home with the restore: " + stranger.getRespawnPosition());
            }
            stranger.setRespawnPosition(level.dimension(), null, 0f, false, false);
        });
    }

    // ---- light and heightmaps settle at the landing as they stood

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 300)
    public static void relocation_exact_vanilla_light_and_heightmaps(GameTestHelper h) {
        light_and_heightmaps(h, null);
    }

    /** RL-A7c: the same base, the move stopped partway through placing: once restored, the light at home is as it was. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void relocation_exact_vanilla_light_and_heightmaps_stopped_partway_through_place(GameTestHelper h) {
        light_and_heightmaps(h, ExactMoves.Stop.PARTWAY_THROUGH_PLACE);
    }

    private static void light_and_heightmaps(GameTestHelper h, @Nullable ExactMoves.Stop stop) {
        ExactMoves.Plan p = plan(h);
        ServerLevel level = h.getLevel();
        // barrier lets light through: a second wall of stone keeps the test world's light out of both places (put back at the end:
        // part of it lies outside the test's own area)
        java.util.Map<BlockPos, BlockState> wall = new java.util.LinkedHashMap<>();
        for (Box b : new Box[]{p.from, p.to}) {
            BlockPos lo = b.min().offset(-2, -2, -2), hi = b.max().offset(2, 2, 2);
            for (BlockPos q : BlockPos.betweenClosed(lo, hi)) {
                if (Math.max(Math.max(Math.max(lo.getX() - q.getX() + 2, q.getX() - hi.getX() + 2), Math.max(lo.getY() - q.getY() + 2, q.getY() - hi.getY() + 2)),
                        Math.max(lo.getZ() - q.getZ() + 2, q.getZ() - hi.getZ() + 2)) == 2) {
                    wall.putIfAbsent(q.immutable(), level.getBlockState(q));
                    level.setBlock(q, Blocks.STONE.defaultBlockState(), 2);
                }
            }
        }
        set(h, 3, 2, 3, Blocks.GLOWSTONE);
        set(h, 6, 2, 6, Blocks.TORCH);
        set(h, 8, 4, 2, Blocks.LANTERN);
        set(h, 2, 2, 8, Blocks.REDSTONE_LAMP.defaultBlockState().setValue(RedstoneLampBlock.LIT, true));
        set(h, 2, 1, 8, Blocks.REDSTONE_BLOCK);
        for (int x = 4; x <= 8; x++) {
            set(h, x, 5, 4, Blocks.STONE); // a slab of roof inside the base
        }
        java.util.Map<String, Integer>[] before = new java.util.Map[1];
        ExactMoves.Move[] m = new ExactMoves.Move[1];
        if (stop != null) {
            ExactMoves.Restore[] r = new ExactMoves.Restore[1];
            boolean raided = stop.phase() == BlockMover.Phase.DONE; // FR-7: raided at the landing and rolled back
            com.mrgregles.bsp_core.relocation.Restorer[] back = new com.mrgregles.bsp_core.relocation.Restorer[1];
            h.startSequence()
                    .thenIdle(20)
                    .thenExecute(() -> {
                        before[0] = light(level, p.from);
                        m[0] = raided ? p.move() : p.moveStopped(ExactMoves.STOPPED_BUDGET, stop.phase(), stop.positions(), stop.throwsInstead());
                    })
                    .thenWaitUntil(() -> {
                        if (raided) {
                            m[0].assertExact();
                        } else {
                            m[0].assertStopped();
                        }
                    })
                    .thenIdle(20)
                    .thenExecute(() -> {
                        if (!raided) {
                            r[0] = m[0].restartAndRestore();
                            return;
                        }
                        if (stop.positions() == 2) { // FR-9: home by a restore first
                            try {
                                r[0] = null;
                                back[0] = com.mrgregles.bsp_core.relocation.Restorer.start(level.getServer(), m[0].mover.id, 64, "gametest exact", null);
                            } catch (java.io.IOException e) {
                                throw new GameTestAssertException("the restore did not start: " + e);
                            }
                        }
                    })
                    .thenWaitUntil(() -> {
                        if (raided && stop.positions() == 2 && back[0].phase() != com.mrgregles.bsp_core.relocation.Restorer.Phase.DONE) {
                            throw new GameTestAssertException("still restoring");
                        }
                    })
                    .thenExecute(() -> {
                        if (!raided) {
                            return;
                        }
                        ExactMoves.raid(p, stop.positions());
                        try {
                            back[0] = com.mrgregles.bsp_core.relocation.Restorer.rollback(level.getServer(), m[0].mover.id, 64, "gametest exact", stop.positions() == 2, null);
                        } catch (java.io.IOException e) {
                            throw new GameTestAssertException("the rollback did not start: " + e);
                        }
                    })
                    .thenWaitUntil(() -> {
                        if (raided) {
                            if (back[0] == null || back[0].phase() != com.mrgregles.bsp_core.relocation.Restorer.Phase.DONE) {
                                throw new GameTestAssertException("still rolling back");
                            }
                            return;
                        }
                        if (r[0] == null) {
                            throw new GameTestAssertException("the restore never started");
                        }
                        r[0].assertBack();
                    })
                    .thenIdle(20)
                    .thenExecute(() -> {
                        java.util.Map<String, Integer> after = light(level, p.from);
                        if (!after.equals(before[0])) {
                            java.util.List<String> d = new java.util.ArrayList<>();
                            before[0].forEach((k, v) -> {
                                if (!v.equals(after.get(k))) {
                                    d.add(k + " " + v + " -> " + after.get(k));
                                }
                            });
                            throw new GameTestAssertException("block light differs at home after the restore (" + d.size() + "): " + ExactCopy.summary(d, 10));
                        }
                        heightmaps(level, p.to);
                        heightmaps(level, p.from);
                        m[0].forget();
                        wall.forEach((q, s) -> level.setBlock(q, s, 2));
                    })
                    .thenSucceed();
            return;
        }
        h.startSequence()
                .thenIdle(20)
                .thenExecute(() -> {
                    before[0] = light(level, p.from);
                    m[0] = p.move();
                })
                .thenWaitUntil(() -> m[0].assertExact())
                .thenIdle(20)
                .thenExecute(() -> {
                    java.util.Map<String, Integer> after = light(level, p.to);
                    if (!after.equals(before[0])) {
                        java.util.List<String> d = new java.util.ArrayList<>();
                        before[0].forEach((k, v) -> {
                            if (!v.equals(after.get(k))) {
                                d.add(k + " " + v + " -> " + after.get(k));
                            }
                        });
                        throw new GameTestAssertException("block light differs at the landing (" + d.size() + "): " + ExactCopy.summary(d, 10));
                    }
                    heightmaps(level, p.to);
                    heightmaps(level, p.from);
                    m[0].forget();
                    wall.forEach((q, s) -> level.setBlock(q, s, 2));
                })
                .thenSucceed();
    }

    private static java.util.Map<String, Integer> light(ServerLevel level, Box box) {
        java.util.Map<String, Integer> out = new java.util.TreeMap<>();
        for (BlockPos q : BlockPos.betweenClosed(box.min(), box.max())) {
            out.put((q.getX() - box.min().getX()) + "," + (q.getY() - box.min().getY()) + "," + (q.getZ() - box.min().getZ()),
                    level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, q));
        }
        return out;
    }

    /** Each heightmap of each column of {@code box} agrees with the blocks (the move writes blocks straight into the chunk). */
    private static void heightmaps(ServerLevel level, Box box) {
        for (int x = box.min().getX(); x <= box.max().getX(); x++) {
            for (int z = box.min().getZ(); z <= box.max().getZ(); z++) {
                var chunk = level.getChunk(x >> 4, z >> 4);
                for (var type : new net.minecraft.world.level.levelgen.Heightmap.Types[]{net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING,
                        net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE}) {
                    int stored = chunk.getHeight(type, x & 15, z & 15);
                    int y = level.getMaxBuildHeight() - 1;
                    while (y >= level.getMinBuildHeight() && !type.isOpaque().test(chunk.getBlockState(new BlockPos(x, y, z)))) {
                        y--;
                    }
                    if (stored != y) {
                        throw new GameTestAssertException(type + " at " + x + "," + z + " is " + stored + ", the blocks say " + y);
                    }
                }
            }
        }
    }

    // ---- another world: the Nether, high above its roof, and back

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void relocation_exact_vanilla_to_the_nether_and_back(GameTestHelper h) {
        relocation_exact_vanilla_to_the_nether_and_back(h, null);
    }

    /** RL-A7f: the Nether base, the move stopped (once captured) and restored: a crash between worlds. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 600)
    public static void relocation_exact_vanilla_to_the_nether_stopped_once_captured(GameTestHelper h) {
        relocation_exact_vanilla_to_the_nether_and_back(h, ExactMoves.Stop.ONCE_CAPTURED);
    }

    /** RL-A7f: the Nether base, the move stopped (partway through place) and restored: a crash between worlds. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 600)
    public static void relocation_exact_vanilla_to_the_nether_stopped_partway_through_place(GameTestHelper h) {
        relocation_exact_vanilla_to_the_nether_and_back(h, ExactMoves.Stop.PARTWAY_THROUGH_PLACE);
    }

    /** RL-A7f: the Nether base, the move stopped (once placed) and restored: a crash between worlds. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 600)
    public static void relocation_exact_vanilla_to_the_nether_stopped_once_placed(GameTestHelper h) {
        relocation_exact_vanilla_to_the_nether_and_back(h, ExactMoves.Stop.ONCE_PLACED);
    }

    /** RL-A7f: the Nether base, the move stopped (once the entities went) and restored: a crash between worlds. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 600)
    public static void relocation_exact_vanilla_to_the_nether_stopped_once_the_entities_went(GameTestHelper h) {
        relocation_exact_vanilla_to_the_nether_and_back(h, ExactMoves.Stop.ONCE_THE_ENTITIES_WENT);
    }

    /** RL-A7f: the Nether base, the move stopped (partway through clear) and restored: a crash between worlds. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 600)
    public static void relocation_exact_vanilla_to_the_nether_stopped_partway_through_clear(GameTestHelper h) {
        relocation_exact_vanilla_to_the_nether_and_back(h, ExactMoves.Stop.PARTWAY_THROUGH_CLEAR);
    }

    /** RL-A7f: the Nether base, the move stopped (once cleared) and restored: a crash between worlds. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 600)
    public static void relocation_exact_vanilla_to_the_nether_stopped_once_cleared(GameTestHelper h) {
        relocation_exact_vanilla_to_the_nether_and_back(h, ExactMoves.Stop.ONCE_CLEARED);
    }

    /** RL-A7f: the Nether base, the move stopped (an error partway through place) and restored: a crash between worlds. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 600)
    public static void relocation_exact_vanilla_to_the_nether_stopped_by_an_error(GameTestHelper h) {
        relocation_exact_vanilla_to_the_nether_and_back(h, ExactMoves.Stop.AN_ERROR_PARTWAY_THROUGH_PLACE);
    }

    private static void relocation_exact_vanilla_to_the_nether_and_back(GameTestHelper h, @Nullable ExactMoves.Stop stop) {
        roof(h);
        ServerLevel level = h.getLevel(), nether = level.getServer().getLevel(Level.NETHER);
        Box from = base(h);
        Vec3i up = new Vec3i(0, 200 - from.min().getY(), 0);
        ExactMoves.Plan p = ExactMoves.plan(level, from, nether, up, null);
        for (int x = 1; x <= 9; x++) {
            for (int z = 1; z <= 9; z++) {
                set(h, x, 1, z, Blocks.STONE);
            }
        }
        for (int[] s : new int[][]{{4, 2}, {3, 3}, {5, 3}, {4, 4}}) {
            set(h, s[0], 2, s[1], Blocks.STONE);
        }
        set(h, 4, 2, 3, Blocks.WATER);
        bed(h, 7, 2);
        set(h, 2, 2, 6, Blocks.CHEST);
        ((Container) be(h, 2, 2, 6)).setItem(0, new ItemStack(Items.NETHERITE_INGOT, 2));
        set(h, 4, 1, 6, Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE, 7));
        set(h, 4, 2, 6, Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 4));
        set(h, 6, 2, 6, Blocks.FURNACE);
        ((Container) be(h, 6, 2, 6)).setItem(0, new ItemStack(Items.RAW_COPPER, 5));
        ((Container) be(h, 6, 2, 6)).setItem(1, new ItemStack(Items.COAL, 2));
        Villager v = mob(h, EntityType.VILLAGER, 5, 2, 8);
        v.getBrain().setMemory(MemoryModuleType.HOME, GlobalPos.of(level.dimension(), h.absolutePos(new BlockPos(7, 2, 2))));
        level.getPoiManager().take(t -> t.is(PoiTypes.HOME), (t, pos) -> pos.equals(h.absolutePos(new BlockPos(7, 2, 2))), h.absolutePos(new BlockPos(7, 2, 2)), 1);
        go(h, p, stop, 10, null, 0, null);
    }

    // ---- RL-A7f: crashes between worlds (S11, G14)

    private static void ensure(boolean ok, String what) {
        if (!ok) {
            throw new GameTestAssertException(what);
        }
    }

    /** The base walled and recorded, landing high above the Nether's roof, with a stone floor. */
    private static ExactMoves.Plan netherPlan(GameTestHelper h) {
        roof(h);
        ServerLevel level = h.getLevel(), nether = level.getServer().getLevel(Level.NETHER);
        Box from = base(h);
        ExactMoves.Plan p = ExactMoves.plan(level, from, nether, new Vec3i(0, 200 - from.min().getY(), 0), null);
        for (int x = 1; x <= 9; x++) {
            for (int z = 1; z <= 9; z++) {
                set(h, x, 1, z, Blocks.STONE);
            }
        }
        return p;
    }

    /**
     * RL-A7f, S11: a move to the Nether stopped once its entities went, and the server died hard: the home chunk had been saved before
     * the pig left, so after the restart the pig stands at home and in the Nether at once (two worlds may each hold an entity of one
     * id), and the Nether one has wandered off the landing. The restore keeps the home one and discards the other, wherever it is: one
     * pig, at home, as it stood.
     */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 600)
    public static void relocation_a_crash_between_worlds_keeps_the_home_copy_of_an_entity(GameTestHelper h) {
        ExactMoves.Plan p = netherPlan(h);
        ServerLevel level = h.getLevel(), nether = level.getServer().getLevel(Level.NETHER);
        var pig = mob(h, EntityType.PIG, 5, 2, 5);
        UUID id = pig.getUUID();
        CompoundTag[] saved = new CompoundTag[1];
        ExactMoves.Move[] m = new ExactMoves.Move[1];
        ExactMoves.Restore[] r = new ExactMoves.Restore[1];
        h.startSequence()
                .thenWaitUntil(() -> ensure(p.ready(), "loading both places"))
                .thenExecute(p::settleLanding)
                .thenIdle(5)
                .thenExecute(() -> {
                    saved[0] = pig.saveWithoutId(new CompoundTag());
                    saved[0].putString("id", String.valueOf(net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES.getKey(pig.getType())));
                    m[0] = p.moveStopped(ExactMoves.STOPPED_BUDGET, ExactMoves.Stop.ONCE_THE_ENTITIES_WENT.phase(), 0, false);
                })
                .thenWaitUntil(() -> {
                    ensure(m[0] != null, "the move never started");
                    m[0].assertStopped();
                })
                .thenExecute(() -> {
                    Entity away = nether.getEntity(id);
                    ensure(away != null && level.getEntity(id) == null, "the pig went to the Nether");
                    // while the places wait, it wanders off the landing (the restore's entity step looks only inside the landing)
                    away.setNoGravity(true);
                    away.teleportTo(away.getX() + 9, away.getY() + 1, away.getZ());
                    Entity copy = EntityType.loadEntityRecursive(saved[0], level, e -> e);
                    ensure(copy != null && level.addFreshEntity(copy), "a copy of the pig stands at home again");
                    ensure(level.getEntity(id) != null && nether.getEntity(id) != null, "the pig stands in both worlds");
                    r[0] = m[0].restartAndRestore();
                })
                .thenWaitUntil(() -> {
                    ensure(r[0] != null, "the restore never started");
                    r[0].assertBack(); // the old place is the base (the pig as it stood), the landing as before (no pig)
                })
                .thenExecute(() -> {
                    ensure(nether.getEntity(id) == null, "the landing's copy is gone");
                    ensure(level.getEntity(id) != null, "the pig stands at home");
                    m[0].forget();
                })
                .thenSucceed();
    }

    /**
     * RL-A7f, G14: a move to the Nether stopped once its entities went; what it never carried stays where it is through the restore: an
     * item lying on the base (items stay by rule) stays at home, once, and a mob that came to the landing while the places were held
     * stays at the landing. The carried pig comes home, and the old place is the base.
     */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 600)
    public static void relocation_a_crash_between_worlds_leaves_what_was_not_carried(GameTestHelper h) {
        ExactMoves.Plan p = netherPlan(h);
        ServerLevel level = h.getLevel(), nether = level.getServer().getLevel(Level.NETHER);
        var pig = mob(h, EntityType.PIG, 3, 2, 3);
        UUID pigId = pig.getUUID();
        BlockPos itemAt = h.absolutePos(new BlockPos(6, 2, 6));
        net.minecraft.world.entity.item.ItemEntity item = new net.minecraft.world.entity.item.ItemEntity(level, itemAt.getX() + .5, itemAt.getY(),
                itemAt.getZ() + .5, new ItemStack(Items.EMERALD, 3), 0, 0, 0);
        item.setNoGravity(true);
        item.setNeverPickUp();
        item.setUnlimitedLifetime(); // still: no age, no pick-up, no fall, so where it lies is the move's doing alone
        level.addFreshEntity(item);
        UUID itemId = item.getUUID();
        UUID[] cowId = new UUID[1];
        ExactMoves.Move[] m = new ExactMoves.Move[1];
        ExactMoves.Restore[] r = new ExactMoves.Restore[1];
        h.startSequence()
                .thenWaitUntil(() -> ensure(p.ready(), "loading both places"))
                .thenExecute(p::settleLanding)
                .thenIdle(5)
                .thenExecute(() -> m[0] = p.moveStopped(ExactMoves.STOPPED_BUDGET, ExactMoves.Stop.ONCE_THE_ENTITIES_WENT.phase(), 0, false))
                .thenWaitUntil(() -> {
                    ensure(m[0] != null, "the move never started");
                    m[0].assertStopped();
                })
                .thenExecute(() -> {
                    ensure(nether.getEntity(pigId) != null, "the pig went to the Nether");
                    ensure(level.getEntity(itemId) != null && nether.getEntity(itemId) == null, "the item stayed at home");
                    // a cow comes to the landing while the places are held
                    BlockPos at = h.absolutePos(new BlockPos(7, 2, 7)).offset(p.offset);
                    var cow = EntityType.COW.create(nether);
                    ensure(cow != null, "a cow");
                    cow.moveTo(at.getX() + .5, at.getY(), at.getZ() + .5, 0, 0);
                    cow.setNoAi(true);
                    nether.addFreshEntity(cow);
                    cowId[0] = cow.getUUID();
                    r[0] = m[0].restartAndRestore();
                })
                .thenWaitUntil(() -> {
                    ensure(r[0] != null && r[0].restorer.finished(), "restoring");
                    ensure(r[0].restorer.phase() == com.mrgregles.bsp_core.relocation.Restorer.Phase.DONE && r[0].home != null, "the restore did not finish");
                })
                .thenExecute(() -> {
                    ExactMoves.check("the old place differs from the base", ExactMoves.withWhereabouts(level.getServer(), ExactCopy.diff(m[0].base, r[0].home)));
                    java.util.List<String> landing = new java.util.ArrayList<>(ExactCopy.diff(m[0].landingBefore, r[0].landingAfter));
                    landing.removeIf(l -> l.contains(cowId[0].toString()));
                    ExactMoves.check("the landing differs from before the move, the cow aside", landing);
                    ensure(level.getEntity(pigId) != null && nether.getEntity(pigId) == null, "the carried pig came home");
                    var stays = level.getEntity(itemId);
                    ensure(stays != null && stays.blockPosition().equals(itemAt) && nether.getEntity(itemId) == null, "the item lies at home, once");
                    var cow = nether.getEntity(cowId[0]);
                    ensure(cow != null && !cow.isRemoved() && level.getEntity(cowId[0]) == null, "the cow stays at the landing, never brought home");
                    cow.discard();
                    stays.discard();
                    m[0].forget();
                })
                .thenSucceed();
    }

    // ---- a shaped region: a sphere's cells go, the corners of its box stay

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 300)
    public static void relocation_exact_vanilla_a_sphere_moves_its_cells_only(GameTestHelper h) {
        relocation_exact_vanilla_a_sphere_moves_its_cells_only(h, null);
    }

    /** RL-A7c: the same base, the move stopped (partway through clear) and restored. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void relocation_exact_vanilla_a_sphere_stopped_partway_through_clear(GameTestHelper h) {
        relocation_exact_vanilla_a_sphere_moves_its_cells_only(h, ExactMoves.Stop.PARTWAY_THROUGH_CLEAR);
    }

    private static void relocation_exact_vanilla_a_sphere_moves_its_cells_only(GameTestHelper h, @Nullable ExactMoves.Stop stop) {
        roof(h);
        ServerLevel level = h.getLevel();
        Box from = base(h);
        // a sphere 9 wide round the base's middle, from a core standing at its centre facing north (the core itself is just a block here)
        BlockPos core = h.absolutePos(new BlockPos(5, 3, 5));
        Mask mask = new Mask(new Region(Shape.SPHERE, 9, 9, 9, 0, 0, 0), core, Direction.NORTH);
        ExactMoves.Plan p = ExactMoves.plan(level, from, level, EAST, mask);
        for (int x = 1; x <= 9; x++) {
            for (int z = 1; z <= 9; z++) {
                for (int y = 1; y <= 4; y++) {
                    set(h, x, y, z, y == 4 ? Blocks.OAK_PLANKS : Blocks.STONE);
                }
            }
        }
        set(h, 5, 5, 5, Blocks.CHEST);
        ((Container) be(h, 5, 5, 5)).setItem(0, new ItemStack(Items.EMERALD, 3));
        go(h, p, stop, 5, null, 0, m -> {
            // the box's corner, outside the sphere, stayed
            if (!level.getBlockState(from.min()).is(Blocks.STONE) || !level.getBlockState(from.min().offset(EAST)).isAir()) {
                throw new GameTestAssertException("a corner outside the sphere moved");
            }
        });
    }

    // ---- what never moves

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 100)
    public static void relocation_operator_blocks_and_the_never_list_refuse(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        for (String id : new String[]{"minecraft:command_block", "minecraft:chain_command_block", "minecraft:repeating_command_block",
                "minecraft:structure_block", "minecraft:jigsaw", "lootr:lootr_chest", "mffs:projector", "wormhole:portal_stabilizer",
                "createteleporters:teleporter", "allthemodium:teleport_pad", "bsp_core:admin_rack", "xycraft_machines:valve"}) {
            if (!RelocationHandlers.neverMoved(new ResourceLocation(id))) {
                throw new GameTestAssertException(id + " is not on the never-moved list");
            }
        }
        for (String id : new String[]{"minecraft:chest", "allthemodium:allthemodium_block", "bsp_core:shatter_totem"}) {
            if (RelocationHandlers.neverMoved(new ResourceLocation(id))) {
                throw new GameTestAssertException(id + " should move");
            }
        }
        for (String ns : new String[]{"cabletiers", "extrastorage", "rsrequestify", "evolvedmekanism", "deepresonance", "voltaic", "nuclearscience"}) {
            if (!RelocationHandlers.oneWorldOnly(ns)) {
                throw new GameTestAssertException(ns + " may not go to another world yet");
            }
        }
        h.setBlock(new BlockPos(3, 2, 3), Blocks.COMMAND_BLOCK);
        Box box = Box.of(level.dimension(), h.absolutePos(new BlockPos(2, 2, 2)), h.absolutePos(new BlockPos(4, 4, 4)));
        String why = BlockMover.refusal(level, box, EAST);
        if (why == null || !why.contains("command_block")) {
            throw new GameTestAssertException("a box with a command block was not refused: " + why);
        }
        // Q51: blocks no one can break never move: bedrock, a barrier, an end portal frame (BSP-Core's admin blocks have their own refusal)
        for (net.minecraft.world.level.block.Block b : new net.minecraft.world.level.block.Block[]{Blocks.BEDROCK, Blocks.BARRIER, Blocks.END_PORTAL_FRAME}) {
            h.setBlock(new BlockPos(3, 2, 3), b);
            String w = BlockMover.refusal(level, box, EAST);
            if (w == null || !w.contains("cannot be broken")) {
                throw new GameTestAssertException("a box with " + b + " was not refused as unbreakable: " + w);
            }
        }
        if (RelocationHandlers.unbreakable(com.mrgregles.bsp_core.registry.ModBlocks.SHATTER_TOTEM.get().defaultBlockState())
                || RelocationHandlers.unbreakable(Blocks.OBSIDIAN.defaultBlockState()) || RelocationHandlers.unbreakable(Blocks.NETHER_PORTAL.defaultBlockState())
                || RelocationHandlers.unbreakable(Blocks.MOVING_PISTON.defaultBlockState())) {
            throw new GameTestAssertException("a totem, obsidian, a nether portal and a moving piston are not unbreakable");
        }
        // a shaped move: an unbreakable block in the box but outside the shape does not refuse
        h.setBlock(new BlockPos(3, 2, 3), Blocks.BEDROCK);
        Mask none = new Mask(new Region(Shape.SPHERE, 1, 1, 1, 0, 0, 0), h.absolutePos(new BlockPos(3, 4, 3)), Direction.NORTH);
        if (none.test(h.absolutePos(new BlockPos(3, 2, 3)))) {
            throw new GameTestAssertException("the test's small sphere should leave the bedrock out");
        }
        if (RelocationHandlers.refusal(level, box, box.offset(EAST), none) != null) {
            throw new GameTestAssertException("a block outside the move's shape refused it");
        }
        h.setBlock(new BlockPos(3, 2, 3), Blocks.AIR);
        h.succeed();
    }

    // ---- rails, TNT, a lit nether portal, leaves, ice and infested stone

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 300)
    public static void relocation_exact_vanilla_rails_portal_and_the_rest(GameTestHelper h) {
        relocation_exact_vanilla_rails_portal_and_the_rest(h, null);
    }

    /** RL-A7c: the same base, the move stopped (once captured) and restored. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void relocation_exact_vanilla_rails_portal_and_the_rest_stopped_once_captured(GameTestHelper h) {
        relocation_exact_vanilla_rails_portal_and_the_rest(h, ExactMoves.Stop.ONCE_CAPTURED);
    }

    private static void relocation_exact_vanilla_rails_portal_and_the_rest(GameTestHelper h, @Nullable ExactMoves.Stop stop) {
        ExactMoves.Plan p = plan(h);
        set(h, 2, 2, 2, Blocks.RAIL.defaultBlockState().setValue(RailBlock.SHAPE, RailShape.SOUTH_EAST));
        set(h, 3, 2, 2, Blocks.POWERED_RAIL.defaultBlockState().setValue(PoweredRailBlock.SHAPE, RailShape.EAST_WEST).setValue(PoweredRailBlock.POWERED, true));
        set(h, 3, 1, 2, Blocks.REDSTONE_BLOCK);
        set(h, 4, 2, 2, Blocks.DETECTOR_RAIL.defaultBlockState().setValue(DetectorRailBlock.SHAPE, RailShape.EAST_WEST));
        set(h, 5, 2, 2, Blocks.ACTIVATOR_RAIL.defaultBlockState().setValue(PoweredRailBlock.SHAPE, RailShape.ASCENDING_EAST));
        set(h, 6, 2, 2, Blocks.STONE);
        set(h, 6, 3, 2, Blocks.SAND);
        set(h, 8, 2, 2, Blocks.TNT);
        set(h, 2, 2, 4, Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true).setValue(LeavesBlock.DISTANCE, 7));
        set(h, 3, 2, 4, Blocks.OAK_LOG);
        set(h, 3, 3, 4, Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.DISTANCE, 1));
        set(h, 4, 2, 4, Blocks.ICE);
        set(h, 5, 2, 4, Blocks.FROSTED_ICE.defaultBlockState().setValue(FrostedIceBlock.AGE, 2));
        set(h, 6, 2, 4, Blocks.PACKED_ICE);
        set(h, 7, 2, 4, Blocks.INFESTED_STONE);
        set(h, 8, 2, 4, Blocks.HONEY_BLOCK);
        // a small lit nether portal: obsidian frame 4 wide, 5 high along x, at z 7
        for (int x = 2; x <= 5; x++) {
            set(h, x, 2, 7, Blocks.OBSIDIAN);
            set(h, x, 6, 7, Blocks.OBSIDIAN);
        }
        for (int y = 3; y <= 5; y++) {
            set(h, 2, y, 7, Blocks.OBSIDIAN);
            set(h, 5, y, 7, Blocks.OBSIDIAN);
            for (int x = 3; x <= 4; x++) {
                set(h, x, y, 7, Blocks.NETHER_PORTAL.defaultBlockState().setValue(NetherPortalBlock.AXIS, Direction.Axis.X));
            }
        }
        // the landing has ticks of its own queued (terrain: falling sand, flowing lava): they must not act on the base (gap G18), and
        // a restore gives them back with the landing
        go(h, p, stop, 5, () -> {
            h.getLevel().scheduleTick(h.absolutePos(new BlockPos(6, 3, 2)).offset(EAST), Blocks.SAND, 5);
            h.getLevel().scheduleTick(h.absolutePos(new BlockPos(7, 3, 3)).offset(EAST), net.minecraft.world.level.material.Fluids.LAVA, 30);
        }, 0, null);
    }

    // ---- FR-7: the same bases, raided at the landing, rolled back from the backup alone, and that undone

    @GameTest(template = EMPTY, batch = BATCH + "_rollback", timeoutTicks = 1200)
    public static void relocation_exact_vanilla_storage_and_looks_rolled_back(GameTestHelper h) {
        relocation_exact_vanilla_storage_and_looks(h, ExactMoves.Stop.ROLLED_BACK);
    }

    @GameTest(template = EMPTY, batch = BATCH + "_rollback", timeoutTicks = 1200)
    public static void relocation_exact_vanilla_storage_and_looks_rolled_back_at_home(GameTestHelper h) {
        relocation_exact_vanilla_storage_and_looks(h, ExactMoves.Stop.ROLLED_BACK_AT_HOME);
    }

    @GameTest(template = EMPTY, batch = BATCH + "_rollback", timeoutTicks = 1200)
    public static void relocation_exact_vanilla_storage_and_looks_rolled_back_the_other_half(GameTestHelper h) {
        relocation_exact_vanilla_storage_and_looks(h, ExactMoves.Stop.ROLLED_BACK_THE_OTHER_HALF);
    }

    @GameTest(template = EMPTY, batch = BATCH + "_rollback", timeoutTicks = 1200)
    public static void relocation_exact_vanilla_redstone_rolled_back(GameTestHelper h) {
        relocation_exact_vanilla_redstone(h, ExactMoves.Stop.ROLLED_BACK);
    }

    @GameTest(template = EMPTY, batch = BATCH + "_rollback", timeoutTicks = 1200)
    public static void relocation_exact_vanilla_redstone_rolled_back_at_home(GameTestHelper h) {
        relocation_exact_vanilla_redstone(h, ExactMoves.Stop.ROLLED_BACK_AT_HOME);
    }

    @GameTest(template = EMPTY, batch = BATCH + "_rollback", timeoutTicks = 1200)
    public static void relocation_exact_vanilla_redstone_rolled_back_the_other_half(GameTestHelper h) {
        relocation_exact_vanilla_redstone(h, ExactMoves.Stop.ROLLED_BACK_THE_OTHER_HALF);
    }

    @GameTest(template = EMPTY, batch = BATCH + "_rollback", timeoutTicks = 1200)
    public static void relocation_exact_vanilla_parts_and_levels_rolled_back(GameTestHelper h) {
        relocation_exact_vanilla_parts_and_levels(h, ExactMoves.Stop.ROLLED_BACK);
    }

    @GameTest(template = EMPTY, batch = BATCH + "_rollback", timeoutTicks = 1200)
    public static void relocation_exact_vanilla_parts_and_levels_rolled_back_at_home(GameTestHelper h) {
        relocation_exact_vanilla_parts_and_levels(h, ExactMoves.Stop.ROLLED_BACK_AT_HOME);
    }

    @GameTest(template = EMPTY, batch = BATCH + "_rollback", timeoutTicks = 1200)
    public static void relocation_exact_vanilla_parts_and_levels_rolled_back_the_other_half(GameTestHelper h) {
        relocation_exact_vanilla_parts_and_levels(h, ExactMoves.Stop.ROLLED_BACK_THE_OTHER_HALF);
    }

    @GameTest(template = EMPTY, batch = BATCH + "_rollback", timeoutTicks = 1200)
    public static void relocation_exact_vanilla_mobs_remember_their_places_rolled_back(GameTestHelper h) {
        relocation_exact_vanilla_mobs_remember_their_places(h, ExactMoves.Stop.ROLLED_BACK);
    }

    @GameTest(template = EMPTY, batch = BATCH + "_rollback", timeoutTicks = 1200)
    public static void relocation_exact_vanilla_mobs_remember_their_places_rolled_back_at_home(GameTestHelper h) {
        relocation_exact_vanilla_mobs_remember_their_places(h, ExactMoves.Stop.ROLLED_BACK_AT_HOME);
    }

    @GameTest(template = EMPTY, batch = BATCH + "_rollback", timeoutTicks = 1200)
    public static void relocation_exact_vanilla_mobs_remember_their_places_rolled_back_the_other_half(GameTestHelper h) {
        relocation_exact_vanilla_mobs_remember_their_places(h, ExactMoves.Stop.ROLLED_BACK_THE_OTHER_HALF);
    }

    @GameTest(template = EMPTY, batch = BATCH + "_rollback", timeoutTicks = 1200)
    public static void relocation_exact_vanilla_entities_rolled_back(GameTestHelper h) {
        relocation_exact_vanilla_entities(h, ExactMoves.Stop.ROLLED_BACK);
    }

    @GameTest(template = EMPTY, batch = BATCH + "_rollback", timeoutTicks = 1200)
    public static void relocation_exact_vanilla_entities_rolled_back_at_home(GameTestHelper h) {
        relocation_exact_vanilla_entities(h, ExactMoves.Stop.ROLLED_BACK_AT_HOME);
    }

    @GameTest(template = EMPTY, batch = BATCH + "_rollback", timeoutTicks = 1200)
    public static void relocation_exact_vanilla_entities_rolled_back_the_other_half(GameTestHelper h) {
        relocation_exact_vanilla_entities(h, ExactMoves.Stop.ROLLED_BACK_THE_OTHER_HALF);
    }

    @GameTest(template = EMPTY, batch = BATCH + "_rollback", timeoutTicks = 1200)
    public static void relocation_exact_vanilla_compasses_follow_their_lodestone_rolled_back(GameTestHelper h) {
        relocation_exact_vanilla_compasses_follow_their_lodestone(h, ExactMoves.Stop.ROLLED_BACK);
    }

    @GameTest(template = EMPTY, batch = BATCH + "_rollback", timeoutTicks = 1200)
    public static void relocation_exact_vanilla_compasses_follow_their_lodestone_rolled_back_at_home(GameTestHelper h) {
        relocation_exact_vanilla_compasses_follow_their_lodestone(h, ExactMoves.Stop.ROLLED_BACK_AT_HOME);
    }

    @GameTest(template = EMPTY, batch = BATCH + "_rollback", timeoutTicks = 1200)
    public static void relocation_exact_vanilla_compasses_follow_their_lodestone_rolled_back_the_other_half(GameTestHelper h) {
        relocation_exact_vanilla_compasses_follow_their_lodestone(h, ExactMoves.Stop.ROLLED_BACK_THE_OTHER_HALF);
    }

    @GameTest(template = EMPTY, batch = BATCH + "_rollback", timeoutTicks = 1200)
    public static void relocation_exact_vanilla_spawn_points_follow_the_bed_rolled_back(GameTestHelper h) {
        relocation_exact_vanilla_spawn_points_follow_the_bed(h, ExactMoves.Stop.ROLLED_BACK);
    }

    @GameTest(template = EMPTY, batch = BATCH + "_rollback", timeoutTicks = 1200)
    public static void relocation_exact_vanilla_spawn_points_follow_the_bed_rolled_back_at_home(GameTestHelper h) {
        relocation_exact_vanilla_spawn_points_follow_the_bed(h, ExactMoves.Stop.ROLLED_BACK_AT_HOME);
    }

    @GameTest(template = EMPTY, batch = BATCH + "_rollback", timeoutTicks = 1200)
    public static void relocation_exact_vanilla_spawn_points_follow_the_bed_rolled_back_the_other_half(GameTestHelper h) {
        relocation_exact_vanilla_spawn_points_follow_the_bed(h, ExactMoves.Stop.ROLLED_BACK_THE_OTHER_HALF);
    }

    @GameTest(template = EMPTY, batch = BATCH + "_rollback", timeoutTicks = 1200)
    public static void relocation_exact_vanilla_light_and_heightmaps_rolled_back(GameTestHelper h) {
        light_and_heightmaps(h, ExactMoves.Stop.ROLLED_BACK);
    }

    @GameTest(template = EMPTY, batch = BATCH + "_rollback", timeoutTicks = 1200)
    public static void relocation_exact_vanilla_light_and_heightmaps_rolled_back_at_home(GameTestHelper h) {
        light_and_heightmaps(h, ExactMoves.Stop.ROLLED_BACK_AT_HOME);
    }

    @GameTest(template = EMPTY, batch = BATCH + "_rollback", timeoutTicks = 1200)
    public static void relocation_exact_vanilla_light_and_heightmaps_rolled_back_the_other_half(GameTestHelper h) {
        light_and_heightmaps(h, ExactMoves.Stop.ROLLED_BACK_THE_OTHER_HALF);
    }

    @GameTest(template = EMPTY, batch = BATCH + "_rollback", timeoutTicks = 1200)
    public static void relocation_exact_vanilla_to_the_nether_and_back_rolled_back(GameTestHelper h) {
        relocation_exact_vanilla_to_the_nether_and_back(h, ExactMoves.Stop.ROLLED_BACK);
    }

    @GameTest(template = EMPTY, batch = BATCH + "_rollback", timeoutTicks = 1200)
    public static void relocation_exact_vanilla_to_the_nether_and_back_rolled_back_at_home(GameTestHelper h) {
        relocation_exact_vanilla_to_the_nether_and_back(h, ExactMoves.Stop.ROLLED_BACK_AT_HOME);
    }

    @GameTest(template = EMPTY, batch = BATCH + "_rollback", timeoutTicks = 1200)
    public static void relocation_exact_vanilla_to_the_nether_and_back_rolled_back_the_other_half(GameTestHelper h) {
        relocation_exact_vanilla_to_the_nether_and_back(h, ExactMoves.Stop.ROLLED_BACK_THE_OTHER_HALF);
    }

    @GameTest(template = EMPTY, batch = BATCH + "_rollback", timeoutTicks = 1200)
    public static void relocation_exact_vanilla_a_sphere_moves_its_cells_only_rolled_back(GameTestHelper h) {
        relocation_exact_vanilla_a_sphere_moves_its_cells_only(h, ExactMoves.Stop.ROLLED_BACK);
    }

    @GameTest(template = EMPTY, batch = BATCH + "_rollback", timeoutTicks = 1200)
    public static void relocation_exact_vanilla_a_sphere_moves_its_cells_only_rolled_back_at_home(GameTestHelper h) {
        relocation_exact_vanilla_a_sphere_moves_its_cells_only(h, ExactMoves.Stop.ROLLED_BACK_AT_HOME);
    }

    @GameTest(template = EMPTY, batch = BATCH + "_rollback", timeoutTicks = 1200)
    public static void relocation_exact_vanilla_a_sphere_moves_its_cells_only_rolled_back_the_other_half(GameTestHelper h) {
        relocation_exact_vanilla_a_sphere_moves_its_cells_only(h, ExactMoves.Stop.ROLLED_BACK_THE_OTHER_HALF);
    }

    @GameTest(template = EMPTY, batch = BATCH + "_rollback", timeoutTicks = 1200)
    public static void relocation_exact_vanilla_rails_portal_and_the_rest_rolled_back(GameTestHelper h) {
        relocation_exact_vanilla_rails_portal_and_the_rest(h, ExactMoves.Stop.ROLLED_BACK);
    }

    @GameTest(template = EMPTY, batch = BATCH + "_rollback", timeoutTicks = 1200)
    public static void relocation_exact_vanilla_rails_portal_and_the_rest_rolled_back_at_home(GameTestHelper h) {
        relocation_exact_vanilla_rails_portal_and_the_rest(h, ExactMoves.Stop.ROLLED_BACK_AT_HOME);
    }

    @GameTest(template = EMPTY, batch = BATCH + "_rollback", timeoutTicks = 1200)
    public static void relocation_exact_vanilla_rails_portal_and_the_rest_rolled_back_the_other_half(GameTestHelper h) {
        relocation_exact_vanilla_rails_portal_and_the_rest(h, ExactMoves.Stop.ROLLED_BACK_THE_OTHER_HALF);
    }
}
