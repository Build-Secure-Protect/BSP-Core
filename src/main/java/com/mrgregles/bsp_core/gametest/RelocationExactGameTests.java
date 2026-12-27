package com.mrgregles.bsp_core.gametest;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.relocation.BlockMover;
import com.mrgregles.bsp_core.relocation.Box;
import com.mrgregles.bsp_core.relocation.ExactCopy;
import com.mrgregles.bsp_core.relocation.landing.BeaconLedger;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.RepeaterBlock;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

/**
 * The exact-copy harness itself (Completion Plan RL-A2): a record of a box ({@link ExactCopy}) is the same twice running, the same for
 * the same build at another place, and names every kind of change (block, block data, contents, scheduled tick, point of interest,
 * entity, saved-data record, a position left pointing at the wrong place); and a mixed vanilla base moved and restored through
 * {@link ExactMoves} arrives exactly as it left and comes back exactly.
 */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class RelocationExactGameTests {
    private static final String EMPTY = "empty";
    private static final String BATCH = "relocation_move";
    private static final Vec3i EAST = new Vec3i(12, 0, 0);
    private static final UUID PLACER = UUID.fromString("00000000-0000-0000-0000-00000000a2a2");

    private static void roof(GameTestHelper h) {
        for (int x = 0; x <= 23; x++) {
            for (int z = 0; z <= 23; z++) {
                h.setBlock(new BlockPos(x, 9, z), Blocks.BARRIER);
            }
        }
    }

    private static Box box(GameTestHelper h, BlockPos relMin, BlockPos relMax) {
        return Box.of(h.getLevel().dimension(), h.absolutePos(relMin), h.absolutePos(relMax));
    }

    private static void floor(GameTestHelper h, int dx, int x1, int z1) {
        for (int x = 1; x <= x1; x++) {
            for (int z = 1; z <= z1; z++) {
                h.setBlock(new BlockPos(x + dx, 1, z), Blocks.STONE);
            }
        }
    }

    private static ItemStack compassTo(ServerLevel level, BlockPos lodestone) {
        ItemStack compass = new ItemStack(Items.COMPASS);
        CompoundTag t = compass.getOrCreateTag();
        t.put("LodestonePos", NbtUtils.writeBlockPos(lodestone));
        t.putString("LodestoneDimension", level.dimension().location().toString());
        t.putBoolean("LodestoneTracked", true);
        return compass;
    }

    /** The self-check's build at {@code dx} east: a chest with a compass to its own lodestone, a sign, a repeater with a tick, a bed, a pig, a beacon record. */
    private static void selfCheckBuild(GameTestHelper h, int dx) {
        ServerLevel level = h.getLevel();
        floor(h, dx, 7, 7);
        BlockPos lodestone = new BlockPos(2 + dx, 2, 2);
        h.setBlock(lodestone, Blocks.LODESTONE);
        BlockPos chest = new BlockPos(3 + dx, 2, 2);
        h.setBlock(chest, Blocks.CHEST);
        Container c = (Container) h.getBlockEntity(chest);
        c.setItem(0, new ItemStack(Items.DIAMOND, 10));
        c.setItem(1, compassTo(level, h.absolutePos(lodestone)));
        BlockPos sign = new BlockPos(4 + dx, 2, 2);
        h.setBlock(sign, Blocks.OAK_SIGN);
        ((SignBlockEntity) h.getBlockEntity(sign)).setText(new SignText().setMessage(0, Component.literal("Exact")), true);
        BlockPos repeater = new BlockPos(5 + dx, 2, 2);
        h.setBlock(repeater, Blocks.REPEATER.defaultBlockState().setValue(RepeaterBlock.FACING, Direction.EAST));
        level.scheduleTick(h.absolutePos(repeater), Blocks.REPEATER, 7);
        h.setBlock(new BlockPos(2 + dx, 2, 5), Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.NORTH).setValue(BedBlock.PART, BedPart.FOOT));
        h.setBlock(new BlockPos(2 + dx, 2, 4), Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.NORTH).setValue(BedBlock.PART, BedPart.HEAD));
        Pig pig = h.spawn(EntityType.PIG, new BlockPos(5 + dx, 2, 5));
        pig.setNoAi(true);
        pig.setYRot(0);
        BeaconLedger.get(level.getServer()).put(level.dimension(), h.absolutePos(new BlockPos(6 + dx, 2, 6)), "Exact", PLACER);
    }

    private static void expect(List<String> lines, String marker, String what) {
        if (lines.stream().noneMatch(l -> l.contains(marker))) {
            throw new GameTestAssertException("the record did not see " + what + " (" + marker + "): " + ExactCopy.summary(lines, 12));
        }
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 100)
    public static void relocation_exact_copy_sees_what_changes(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        roof(h);
        Box a = box(h, new BlockPos(1, 1, 1), new BlockPos(7, 5, 7));
        Box b = a.offset(EAST);
        ExactMoves.shell(level, a); // the test world's water or sand must not reach in
        ExactMoves.shell(level, b);
        ExactCopy.Snapshot baseA = ExactCopy.take(level, a), baseB = ExactCopy.take(level, b);
        selfCheckBuild(h, 0);
        selfCheckBuild(h, 12);
        try {
            ExactCopy.Snapshot a1 = ExactCopy.take(level, a).minusBaseline(baseA), a2 = ExactCopy.take(level, a).minusBaseline(baseA);
            ExactMoves.check("the same box read twice differs", ExactCopy.diff(a1, a2));
            if (a1.size() < 20) {
                throw new GameTestAssertException("the record holds only " + a1.size() + " entries: " + a1.entries.keySet());
            }
            for (String kind : List.of("block @", "be @", "cap @", "tick block @", "poi @", "entity ", "record ")) {
                if (a1.entries.keySet().stream().noneMatch(k -> k.startsWith(kind))) {
                    throw new GameTestAssertException("the record has no '" + kind + "' entry: " + a1.entries.keySet());
                }
            }
            // the same build elsewhere reads the same, positions inside each box made relative (entities differ by UUID only)
            ExactCopy.Snapshot b0 = ExactCopy.take(level, b).minusBaseline(baseB);
            a1.entries.keySet().removeIf(k -> k.startsWith("entity "));
            ExactCopy.Snapshot bNoMobs = ExactCopy.take(level, b).minusBaseline(baseB);
            bNoMobs.entries.keySet().removeIf(k -> k.startsWith("entity "));
            ExactMoves.check("the same build at another place reads differently", ExactCopy.diff(a1, bNoMobs));
            // one change of each kind at the second place
            h.setBlock(new BlockPos(17, 2, 2), Blocks.REPEATER.defaultBlockState().setValue(RepeaterBlock.FACING, Direction.EAST).setValue(RepeaterBlock.DELAY, 3));
            Container chest = (Container) h.getBlockEntity(new BlockPos(15, 2, 2));
            chest.setItem(0, new ItemStack(Items.DIAMOND, 9));
            chest.setItem(1, compassTo(level, h.absolutePos(new BlockPos(2, 2, 2)))); // to the first place's lodestone
            ((SignBlockEntity) h.getBlockEntity(new BlockPos(16, 2, 2))).setText(new SignText().setMessage(0, Component.literal("Changed")), true);
            level.scheduleTick(h.absolutePos(new BlockPos(14, 2, 2)), Blocks.LODESTONE, 5);
            level.getPoiManager().take(p -> p.is(PoiTypes.HOME), (p, pos) -> pos.equals(h.absolutePos(new BlockPos(14, 2, 4))), h.absolutePos(new BlockPos(14, 2, 4)), 1);
            level.getEntitiesOfClass(Pig.class, b.aabb()).forEach(p -> p.setCustomName(Component.literal("Changed")));
            BeaconLedger.get(level.getServer()).put(level.dimension(), h.absolutePos(new BlockPos(18, 2, 6)), "Changed", PLACER);
            List<String> lines = ExactCopy.diff(b0, ExactCopy.take(level, b).minusBaseline(baseB));
            expect(lines, "block @(4,1,1)", "a block state");
            expect(lines, "be @(2,1,1).Items[0].Count", "a block entity's data");
            expect(lines, "cap @(2,1,1) item[0]", "a block entity's contents");
            expect(lines, "be @(2,1,1).Items[1].tag.LodestonePos", "a position left pointing elsewhere");
            expect(lines, "be @(3,1,1)", "a sign's text");
            expect(lines, "tick block @(1,1,1)", "a scheduled tick");
            expect(lines, "poi @(1,1,3)", "a point of interest taken");
            expect(lines, "CustomName", "an entity's data");
            expect(lines, "record minecraft:overworld/bsp_core_landing_beacons", "a saved-data record");
        } finally {
            BeaconLedger ledger = BeaconLedger.get(level.getServer());
            ledger.remove(level.dimension(), h.absolutePos(new BlockPos(6, 2, 6)));
            ledger.remove(level.dimension(), h.absolutePos(new BlockPos(18, 2, 6)));
        }
        h.succeed();
    }

    /** A vanilla base with machines at work, redstone in flight, a bed, crops, a frame, a stand and a cow, in x 1-9, y 1-6, z 1-9. */
    private static void mixedBase(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        floor(h, 0, 9, 9);
        BlockState left = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.SOUTH).setValue(ChestBlock.TYPE, ChestType.LEFT);
        BlockState right = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.SOUTH).setValue(ChestBlock.TYPE, ChestType.RIGHT);
        h.setBlock(new BlockPos(3, 2, 2), left);
        h.setBlock(new BlockPos(2, 2, 2), right);
        Container chest = (Container) h.getBlockEntity(new BlockPos(3, 2, 2));
        chest.setItem(0, new ItemStack(Items.DIAMOND, 64));
        chest.setItem(26, new ItemStack(Items.IRON_INGOT, 17).setHoverName(Component.literal("Named iron")));
        ((Container) h.getBlockEntity(new BlockPos(2, 2, 2))).setItem(5, new ItemStack(Items.ENCHANTED_BOOK));
        h.setBlock(new BlockPos(4, 2, 2), Blocks.BARREL);
        ((Container) h.getBlockEntity(new BlockPos(4, 2, 2))).setItem(3, new ItemStack(Items.EMERALD, 12));
        h.setBlock(new BlockPos(5, 2, 2), Blocks.FURNACE);
        Container furnace = (Container) h.getBlockEntity(new BlockPos(5, 2, 2));
        furnace.setItem(0, new ItemStack(Items.RAW_IRON, 8));
        furnace.setItem(1, new ItemStack(Items.COAL, 4));
        h.setBlock(new BlockPos(5, 3, 2), Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.DOWN));
        ((Container) h.getBlockEntity(new BlockPos(5, 3, 2))).setItem(0, new ItemStack(Items.RAW_IRON, 20));
        h.setBlock(new BlockPos(7, 2, 2), Blocks.BREWING_STAND);
        BrewingStandBlockEntity brewing = (BrewingStandBlockEntity) h.getBlockEntity(new BlockPos(7, 2, 2));
        ItemStack water = net.minecraft.world.item.alchemy.PotionUtils.setPotion(new ItemStack(Items.POTION), net.minecraft.world.item.alchemy.Potions.WATER);
        brewing.setItem(0, water.copy());
        brewing.setItem(1, water.copy());
        brewing.setItem(3, new ItemStack(Items.NETHER_WART));
        brewing.setItem(4, new ItemStack(Items.BLAZE_POWDER, 3));
        h.setBlock(new BlockPos(8, 2, 2), Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true));
        ((CampfireBlockEntity) h.getBlockEntity(new BlockPos(8, 2, 2))).placeFood(null, new ItemStack(Items.BEEF), 600);
        BlockPos sign = new BlockPos(2, 2, 4);
        h.setBlock(sign, Blocks.OAK_SIGN);
        SignBlockEntity s = (SignBlockEntity) h.getBlockEntity(sign);
        s.setText(new SignText().setMessage(0, Component.literal("Front")), true);
        s.setText(new SignText().setMessage(1, Component.literal("Back")).setHasGlowingText(true), false);
        s.setWaxed(true);
        h.setBlock(new BlockPos(3, 2, 4), Blocks.WHITE_BANNER);
        h.setBlock(new BlockPos(4, 2, 4), Blocks.LECTERN);
        ItemStack book = new ItemStack(Items.WRITABLE_BOOK);
        LecternBlock.tryPlaceBook(null, level, h.absolutePos(new BlockPos(4, 2, 4)), h.getBlockState(new BlockPos(4, 2, 4)), book);
        h.setBlock(new BlockPos(5, 2, 4), Blocks.JUKEBOX);
        ((JukeboxBlockEntity) h.getBlockEntity(new BlockPos(5, 2, 4))).setFirstItem(new ItemStack(Items.MUSIC_DISC_CAT));
        h.setBlock(new BlockPos(7, 2, 4), Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 2));
        h.setBlock(new BlockPos(6, 2, 4), Blocks.STONE_SLAB.defaultBlockState().setValue(net.minecraft.world.level.block.SlabBlock.TYPE, SlabType.BOTTOM)
                .setValue(net.minecraft.world.level.block.SlabBlock.WATERLOGGED, true));
        // stone on its open sides: a waterlogged slab spreads water, and water reaching the box's faces gets a fresh tick when the wake
        // updates the faces (by design), which the exact record would rightly count
        h.setBlock(new BlockPos(6, 2, 3), Blocks.STONE);
        h.setBlock(new BlockPos(6, 2, 5), Blocks.STONE);
        h.setBlock(new BlockPos(8, 2, 5), Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.NORTH).setValue(BedBlock.PART, BedPart.FOOT));
        h.setBlock(new BlockPos(8, 2, 4), Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.NORTH).setValue(BedBlock.PART, BedPart.HEAD));
        h.setBlock(new BlockPos(2, 2, 7), Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.FLOOR).setValue(LeverBlock.FACING, Direction.EAST));
        h.setBlock(new BlockPos(3, 2, 7), Blocks.REDSTONE_WIRE);
        h.setBlock(new BlockPos(4, 2, 7), Blocks.REPEATER.defaultBlockState().setValue(RepeaterBlock.FACING, Direction.WEST).setValue(RepeaterBlock.DELAY, 4));
        h.setBlock(new BlockPos(5, 2, 7), Blocks.REDSTONE_LAMP);
        h.setBlock(new BlockPos(7, 2, 7), Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
        h.setBlock(new BlockPos(7, 3, 7), Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        // off the box's faces: the wake updates the faces' shapes, and wheat in the test area's dark would pop wherever it is updated
        h.setBlock(new BlockPos(3, 1, 8), Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE, 7));
        h.setBlock(new BlockPos(3, 2, 8), Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 3));
        h.setBlock(new BlockPos(9, 2, 9), Blocks.OAK_PLANKS);
        ItemFrame frame = new ItemFrame(level, h.absolutePos(new BlockPos(8, 2, 9)), Direction.WEST);
        frame.setItem(new ItemStack(Items.GOLDEN_APPLE), false);
        level.addFreshEntity(frame);
        ArmorStand stand = h.spawn(EntityType.ARMOR_STAND, new BlockPos(5, 2, 8));
        stand.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
        Cow cow = h.spawn(EntityType.COW, new BlockPos(3, 2, 6));
        cow.setNoAi(true);
        cow.setCustomName(Component.literal("Exact Cow"));
    }

    /**
     * RL-A9b (review A7.7): a saved-data record left at an empty place before a test (by an earlier test there, or an earlier run)
     * would hide one the test's move fails to carry: the harness refuses to compare with one there, naming it.
     */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 40)
    public static void relocation_exact_harness_refuses_records_left_at_an_empty_place(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos at = h.absolutePos(new BlockPos(4, 2, 4));
        java.util.UUID owner = java.util.UUID.randomUUID();
        var ledger = com.mrgregles.bsp_core.tracking.TransmitterLedger.get(level.getServer());
        ledger.add(level, at, owner); // a row naming a place in the box, with no block there: what a failed move leaves behind
        try {
            ExactMoves.Plan plan = ExactMoves.plan(level, box(h, new BlockPos(1, 1, 1), new BlockPos(9, 6, 9)), EAST);
            boolean refused = false;
            try {
                plan.assertNoLeftRecords();
            } catch (net.minecraft.gametest.framework.GameTestAssertException e) {
                refused = e.getMessage().contains("bsp_core_transmitters");
            }
            plan.release();
            if (!refused) {
                throw new net.minecraft.gametest.framework.GameTestAssertException("the harness compared with a record left at the empty place");
            }
            ExactMoves.Plan clean = null;
            ledger.remove(level, at);
            clean = ExactMoves.plan(level, box(h, new BlockPos(1, 1, 1), new BlockPos(9, 6, 9)), EAST);
            clean.assertNoLeftRecords(); // and with the place clean it compares
            clean.release();
        } finally {
            ledger.remove(level, at);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_exact_copy_moves_and_restores_a_vanilla_base(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        roof(h);
        ExactMoves.Plan plan = ExactMoves.plan(level, box(h, new BlockPos(1, 1, 1), new BlockPos(9, 6, 9)), EAST);
        mixedBase(h);
        ExactMoves.Move[] move = new ExactMoves.Move[1];
        ExactMoves.Restore[] restore = new ExactMoves.Restore[1];
        h.startSequence()
                .thenIdle(30) // the furnace, brewing stand, campfire and hopper are at work
                .thenExecute(() -> h.setBlock(new BlockPos(2, 2, 7), h.getBlockState(new BlockPos(2, 2, 7)).cycle(LeverBlock.POWERED)))
                .thenExecute(() -> move[0] = plan.move()) // the repeater's tick is in flight
                .thenWaitUntil(() -> move[0].assertExact())
                .thenExecute(() -> restore[0] = move[0].restore())
                .thenWaitUntil(() -> restore[0].assertExact())
                .thenExecute(() -> move[0].forget())
                .thenSucceed();
    }

    /**
     * The same base through the move a jump runs (64 positions a tick, about 30 ticks) and a restore the same way: machines in a held
     * place wait with their scheduled ticks (gap G15), so the base still arrives and comes back exactly.
     */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_exact_copy_through_a_normal_move_and_restore(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        roof(h);
        ExactMoves.Plan plan = ExactMoves.plan(level, box(h, new BlockPos(1, 1, 1), new BlockPos(9, 6, 9)), EAST);
        mixedBase(h);
        ExactMoves.Move[] move = new ExactMoves.Move[1];
        ExactMoves.Restore[] restore = new ExactMoves.Restore[1];
        h.startSequence()
                .thenIdle(30)
                .thenExecute(() -> h.setBlock(new BlockPos(2, 2, 7), h.getBlockState(new BlockPos(2, 2, 7)).cycle(LeverBlock.POWERED)))
                .thenExecute(() -> move[0] = plan.moveNormally(64))
                .thenWaitUntil(() -> move[0].assertExact())
                .thenExecute(() -> {
                    if (move[0].mover.stats.ticks < 10) {
                        throw new GameTestAssertException("the move took only " + move[0].mover.stats.ticks + " ticks: not a test of the budget");
                    }
                    restore[0] = move[0].restore();
                })
                .thenWaitUntil(() -> restore[0].assertExact())
                .thenExecute(() -> move[0].forget())
                .thenSucceed();
    }

    // ---- RL-A7b: restores of a move that stopped partway, through the exact harness

    /**
     * The mixed vanilla base moved as a jump runs it (64 positions a tick), stopped in {@code phase} after {@code positions} as a server
     * that died would (or throwing there), a restart (the start-up check holds both places again), then a restore at the same pace: the
     * old place must be the base exactly and the landing exactly what it was.
     */
    private static void stoppedAndBack(GameTestHelper h, BlockMover.Phase phase, int positions, boolean throwsInstead) {
        ServerLevel level = h.getLevel();
        roof(h);
        ExactMoves.Plan plan = ExactMoves.plan(level, box(h, new BlockPos(1, 1, 1), new BlockPos(9, 6, 9)), EAST);
        mixedBase(h);
        ExactMoves.Move[] move = new ExactMoves.Move[1];
        ExactMoves.Restore[] restore = new ExactMoves.Restore[1];
        h.startSequence()
                .thenIdle(30) // the furnace, brewing stand, campfire and hopper are at work
                .thenExecute(() -> h.setBlock(new BlockPos(2, 2, 7), h.getBlockState(new BlockPos(2, 2, 7)).cycle(LeverBlock.POWERED)))
                .thenExecute(() -> move[0] = plan.moveStopped(64, phase, positions, throwsInstead)) // the repeater's tick is in flight
                .thenWaitUntil(() -> move[0].assertStopped())
                .thenIdle(20) // the places wait, held, as they would until an admin acts
                .thenExecute(() -> restore[0] = move[0].restartAndRestore())
                .thenWaitUntil(() -> restore[0].assertBack())
                .thenExecute(() -> move[0].forget())
                .thenSucceed();
    }

    /** RL-A7b: stopped with the backup written, before anything was placed (CAPTURED). */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void relocation_exact_back_after_a_stop_once_captured(GameTestHelper h) {
        stoppedAndBack(h, BlockMover.Phase.PLACE, 0, false);
    }

    /** RL-A7b: stopped partway through placing the landing. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void relocation_exact_back_after_a_stop_partway_through_place(GameTestHelper h) {
        stoppedAndBack(h, BlockMover.Phase.PLACE, 200, false);
    }

    /** RL-A7b: stopped with the landing placed, before the entities went (PLACED). */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void relocation_exact_back_after_a_stop_once_placed(GameTestHelper h) {
        stoppedAndBack(h, BlockMover.Phase.ENTITIES, 0, false);
    }

    /** RL-A7b: stopped after the entities went, before the old place was cleared (ENTITIES). */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void relocation_exact_back_after_a_stop_once_the_entities_went(GameTestHelper h) {
        stoppedAndBack(h, BlockMover.Phase.CLEAR, 0, false);
    }

    /** RL-A7b: stopped partway through clearing the old place. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void relocation_exact_back_after_a_stop_partway_through_clear(GameTestHelper h) {
        stoppedAndBack(h, BlockMover.Phase.CLEAR, 200, false);
    }

    /** RL-A7b: stopped with the old place cleared, before the neighbours were woken (CLEARED). */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void relocation_exact_back_after_a_stop_once_cleared(GameTestHelper h) {
        stoppedAndBack(h, BlockMover.Phase.WAKE, 0, false);
    }

    /** RL-A7b: the move threw partway through placing (an error, not a dead server): it waits for a restore the same way. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void relocation_exact_back_after_an_error_partway_through_place(GameTestHelper h) {
        stoppedAndBack(h, BlockMover.Phase.PLACE, 200, true);
    }

    private static void rolledBack(GameTestHelper h, int budget, int half) {
        roof(h);
        ExactMoves.Plan plan = ExactMoves.plan(h.getLevel(), box(h, new BlockPos(1, 1, 1), new BlockPos(9, 6, 9)), EAST);
        mixedBase(h);
        ExactMoves.raidAndRollBack(h, plan, 30, () -> h.setBlock(new BlockPos(2, 2, 7), h.getBlockState(new BlockPos(2, 2, 7)).cycle(LeverBlock.POWERED)), budget, half, null);
    }

    /** FR-7: the mixed vanilla base raided at the landing, rolled back at a jump's pace and undone. */
    @GameTest(template = EMPTY, batch = BATCH + "_rollback", timeoutTicks = 1200)
    public static void relocation_exact_back_after_a_raid_by_a_rollback(GameTestHelper h) {
        rolledBack(h, 64, 0);
    }

    /** FR-9: home by a restore, raided there, rolled back there and undone. */
    @GameTest(template = EMPTY, batch = BATCH + "_rollback", timeoutTicks = 1200)
    public static void relocation_exact_back_after_a_raid_at_home_by_a_rollback(GameTestHelper h) {
        rolledBack(h, 64, 2);
    }

    @GameTest(template = EMPTY, batch = BATCH + "_rollback", timeoutTicks = 1200)
    public static void relocation_exact_back_after_a_raid_by_a_rollback_the_other_half(GameTestHelper h) {
        rolledBack(h, 64, 1);
    }
}
