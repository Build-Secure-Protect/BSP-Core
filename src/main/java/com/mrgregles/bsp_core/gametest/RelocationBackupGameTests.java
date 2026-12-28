package com.mrgregles.bsp_core.gametest;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.relocation.Backups;
import com.mrgregles.bsp_core.relocation.BlockMover;
import com.mrgregles.bsp_core.relocation.Box;
import com.mrgregles.bsp_core.relocation.Capture;
import com.mrgregles.bsp_core.relocation.Freeze;
import com.mrgregles.bsp_core.relocation.RelocationJournal;
import com.mrgregles.bsp_core.relocation.Restorer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * GameTests for the backups, journal and restore of base moves (vault note "Base Relocation - Brief", task RL-2). The engine is
 * stopped after each phase and partway through the long ones, the way a server that died would leave it; the start-up check then
 * freezes both places, and a restore read from the backup files alone puts the base back whole with nothing doubled. Also: a
 * restore after a finished move, builds and takings after a move are kept, a failed backup write changes nothing, a running move
 * can't be restored, and old backups are deleted.
 */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class RelocationBackupGameTests {
    private static final String EMPTY = "empty";
    private static final String BATCH = "relocation_backup";
    static final Vec3i EAST = new Vec3i(12, 0, 0);
    /** The base: x 1..6, y 1..5, z 1..6 (180 positions); landing 12 east. */
    private static final BlockPos MIN = new BlockPos(1, 1, 1);
    private static final BlockPos MAX = new BlockPos(6, 5, 6);
    static final BlockPos CHEST = new BlockPos(2, 2, 2);
    static final BlockPos FURNACE = new BlockPos(4, 2, 2);
    static final BlockPos DOOR = new BlockPos(2, 2, 5);
    static final BlockPos PILLAR = new BlockPos(5, 3, 5);
    private static final BlockPos GLOW = new BlockPos(3, 4, 3);
    /** A grass plant at the landing before the move (under the base's floor), on dirt. */
    private static final BlockPos GRASS_AT_LANDING = new BlockPos(18, 1, 6);
    static final int BUDGET = 16;

    /** The blocks of both places before the move, by absolute position. */
    record Before(Box from, Box to, Map<BlockPos, BlockState> states, String pigTag) {}


    static Before build(GameTestHelper h) {
        // a barrier roof at the top of the test space: in a world where the test sits under ground, gravel above would fall in
        for (int x = 0; x <= 23; x++) {
            for (int z = 0; z <= 23; z++) {
                h.setBlock(new BlockPos(x, 9, z), Blocks.BARRIER);
            }
        }
        BlockState stone = Blocks.STONE.defaultBlockState();
        for (int x = 1; x <= 6; x++) {
            for (int z = 1; z <= 6; z++) {
                h.setBlock(new BlockPos(x, 1, z), stone);
            }
        }
        h.setBlock(CHEST, Blocks.CHEST.defaultBlockState());
        Container chest = (Container) h.getBlockEntity(CHEST);
        chest.setItem(0, new ItemStack(Items.DIAMOND, 20));
        chest.setItem(5, new ItemStack(Items.IRON_INGOT, 5));
        h.setBlock(FURNACE, Blocks.FURNACE.defaultBlockState());
        Container furnace = (Container) h.getBlockEntity(FURNACE);
        furnace.setItem(0, new ItemStack(Items.IRON_ORE, 8));
        furnace.setItem(2, new ItemStack(Items.IRON_INGOT, 3)); // no fuel: it must not light and change its own state
        BlockState door = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.NORTH);
        h.setBlock(DOOR, door.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
        h.setBlock(DOOR.above(), door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        for (int y = 2; y <= 4; y++) {
            h.setBlock(new BlockPos(5, y, 5), Blocks.OAK_PLANKS.defaultBlockState());
        }
        h.setBlock(GLOW, Blocks.GLOWSTONE.defaultBlockState());
        h.setBlock(GRASS_AT_LANDING.below(), Blocks.DIRT.defaultBlockState());
        h.setBlock(GRASS_AT_LANDING, Blocks.GRASS.defaultBlockState());
        Pig pig = h.spawn(EntityType.PIG, new BlockPos(3, 2, 4));
        pig.setNoAi(true);
        pig.setPersistenceRequired();
        // only this run's pig counts: a test world keeps what earlier runs left there (their pigs load back after the area is cleared)
        String pigTag = "bsp_relocation_" + UUID.randomUUID();
        pig.addTag(pigTag);
        ServerLevel level = h.getLevel();
        Box from = Box.of(level.dimension(), h.absolutePos(MIN), h.absolutePos(MAX));
        Box to = from.offset(EAST);
        Map<BlockPos, BlockState> states = new HashMap<>();
        for (Box b : new Box[] {from, to}) {
            for (BlockPos p : BlockPos.betweenClosed(b.min(), b.max())) {
                states.put(p.immutable(), level.getBlockState(p));
            }
        }
        return new Before(from, to, states, pigTag);
    }

    private static MinecraftServer server(GameTestHelper h) {
        return h.getLevel().getServer();
    }

    static int count(Container c, net.minecraft.world.item.Item item) {
        int n = 0;
        for (int i = 0; i < c.getContainerSize(); i++) {
            if (c.getItem(i).is(item)) {
                n += c.getItem(i).getCount();
            }
        }
        return n;
    }

    /** Both places and a block round them: inside the test's own cleared space, never the world's terrain beside it. */
    private static AABB area(Before b) {
        return b.from.aabb().minmax(b.to.aabb()).inflate(1);
    }

    /** Items on the ground in {@code area} dropped since the test began (one a failed earlier run left there is older). */
    static List<ItemEntity> newDrops(GameTestHelper h, AABB area) {
        return h.getLevel().getEntitiesOfClass(ItemEntity.class, area, e -> e.getAge() <= h.getTick());
    }

    /** What the base of {@link #build} and a raid on it are made of and drop. */
    private static final java.util.Set<net.minecraft.world.item.Item> OURS = java.util.Set.of(Items.STONE, Items.COBBLESTONE, Items.CHEST, Items.FURNACE, Items.OAK_DOOR,
            Items.OAK_PLANKS, Items.GLOWSTONE, Items.GLOWSTONE_DUST, Items.DIRT, Items.GRASS, Items.WHEAT_SEEDS, Items.IRON_BLOCK, Items.DIAMOND, Items.IRON_INGOT,
            Items.IRON_ORE, Items.RAW_IRON, Items.EMERALD);

    /**
     * {@link #newDrops} without what can't be this base's: the blocks other tests left at this place (a button, a dripleaf) may drop as
     * the place is cleared for this one, and in a chunk that does not tick yet such an item passes for a new one. Those are logged.
     */
    private static List<ItemEntity> ourDrops(GameTestHelper h, AABB area) {
        return newDrops(h, area).stream().filter(e -> {
            if (!OURS.contains(e.getItem().getItem())) {
                com.mrgregles.bsp_core.BSPCore.LOGGER.info("GameTest: a leftover {} lies at {} (age {}, there for {} ticks): not this test's", e.getItem(), e.blockPosition().toShortString(), e.getAge(), e.tickCount);
                return false;
            }
            return true;
        }).toList();
    }

    /** Both places exactly as before the move, the chest and furnace full, one pig at the old place, nothing on the ground. */
    static void assertAsBefore(GameTestHelper h, Before b) {
        ServerLevel level = h.getLevel();
        for (var e : b.states.entrySet()) {
            BlockState now = level.getBlockState(e.getKey());
            if (now != e.getValue()) {
                throw new GameTestAssertException("at " + e.getKey().toShortString() + " " + now + ", was " + e.getValue());
            }
        }
        Container chest = (Container) h.getBlockEntity(CHEST);
        if (count(chest, Items.DIAMOND) != 20 || count(chest, Items.IRON_INGOT) != 5) {
            throw new GameTestAssertException("chest holds " + count(chest, Items.DIAMOND) + " diamonds and " + count(chest, Items.IRON_INGOT) + " iron");
        }
        Container furnace = (Container) h.getBlockEntity(FURNACE);
        if (furnace.getItem(0).getCount() != 8 || furnace.getItem(2).getCount() != 3) {
            throw new GameTestAssertException("furnace holds " + furnace.getItem(0) + " and " + furnace.getItem(2));
        }
        for (BlockPos p : BlockPos.betweenClosed(b.to.min(), b.to.max())) {
            if (level.getBlockEntity(p) != null) {
                throw new GameTestAssertException("a block entity is left at the landing: " + p.toShortString());
            }
        }
        List<Pig> pigs = level.getEntitiesOfClass(Pig.class, area(b), p -> p.getTags().contains(b.pigTag));
        if (pigs.size() != 1 || !b.from.contains(pigs.get(0).blockPosition())) {
            throw new GameTestAssertException(pigs.size() + " pigs, expected 1 at the old place: " + pigs.stream().map(p -> p.blockPosition().toShortString()
                    + " age " + p.tickCount + " id " + p.getUUID().toString().substring(0, 8)).toList() + ", old place " + b.from + ", test at " + h.absolutePos(BlockPos.ZERO).toShortString());
        }
        List<ItemEntity> drops = ourDrops(h, area(b));
        if (!drops.isEmpty()) {
            throw new GameTestAssertException("items on the ground: " + drops.get(0).getItem() + " at " + drops.get(0).blockPosition().toShortString()
                    + " age " + drops.get(0).getAge() + ", old place " + b.from + ", test at " + h.absolutePos(BlockPos.ZERO).toShortString());
        }
    }

    /**
     * Moves the base, stopping as a dead server would in {@code phase} after {@code positions} (or throwing there), or letting it
     * finish when {@code phase} is null; simulates a restart (the freeze is lost, the start-up check runs), restores from the files,
     * and checks both places are as before.
     */
    private static void stopAndRestore(GameTestHelper h, BlockMover.Phase phase, int positions, boolean throwsInstead) {
        Before b = build(h);
        MinecraftServer server = server(h);
        BlockMover m = BlockMover.start(h.getLevel(), b.from, EAST, BUDGET, "gametest", null);
        if (phase != null) {
            m.haltAt(phase, positions, throwsInstead);
        }
        Restorer[] r = new Restorer[1];
        h.startSequence()
                .thenWaitUntil(() -> {
                    if (!m.finished() && !m.halted()) {
                        throw new GameTestAssertException("still moving (" + m.phase() + ")");
                    }
                })
                .thenExecute(() -> {
                    String id = m.id;
                    if (phase == null) {
                        if (m.phase() != BlockMover.Phase.DONE || Freeze.holds(id)) {
                            throw new GameTestAssertException("the move did not finish cleanly: " + m.phase());
                        }
                    } else {
                        if (throwsInstead && (!m.waitsForRestore() || m.phase() != BlockMover.Phase.FAILED)) {
                            throw new GameTestAssertException("a move that threw after the backup should wait for a restore");
                        }
                        if (!Freeze.holds(id) || !Freeze.isFrozen(h.getLevel(), b.from.min()) || !Freeze.isFrozen(h.getLevel(), b.to.min())) {
                            throw new GameTestAssertException("a stopped move must leave both places frozen");
                        }
                        // a restart: the freeze is gone with the old server; the start-up check puts it back from the journal
                        Freeze.release(id);
                        List<RelocationJournal> waiting = Backups.startupCheck(server, id::equals);
                        if (waiting.size() != 1 || !Freeze.holds(id)) {
                            throw new GameTestAssertException("the start-up check did not freeze the unfinished move (" + waiting.size() + ")");
                        }
                        if (throwsInstead && waiting.get(0).error == null) {
                            throw new GameTestAssertException("the journal does not keep the error");
                        }
                        if (BlockMover.refusal(h.getLevel(), b.from, new Vec3i(0, 0, -30)) == null) {
                            throw new GameTestAssertException("a new move of a frozen place was not refused");
                        }
                    }
                    try {
                        r[0] = Restorer.start(server, id, BUDGET, "gametest", null);
                    } catch (IOException e) {
                        throw new GameTestAssertException("backup unreadable: " + e);
                    }
                })
                .thenWaitUntil(() -> {
                    if (!r[0].finished()) {
                        throw new GameTestAssertException("still restoring (" + r[0].phase() + ")");
                    }
                })
                .thenExecute(() -> {
                    String id = m.id;
                    if (r[0].phase() != Restorer.Phase.DONE) {
                        throw new GameTestAssertException("the restore failed");
                    }
                    assertAsBefore(h, b);
                    if (r[0].report().kept != 0) {
                        throw new GameTestAssertException(r[0].report().kept + " positions kept, expected none");
                    }
                    RelocationJournal j = Backups.journal(server, id);
                    if (j == null || j.state != RelocationJournal.State.RESTORED || j.restore == null) {
                        throw new GameTestAssertException("journal not RESTORED: " + (j == null ? null : j.state));
                    }
                    if (Freeze.holds(id)) {
                        throw new GameTestAssertException("the restore did not let go");
                    }
                    String again = Restorer.refusal(server, id);
                    if (again == null || !again.contains("already restored")) {
                        throw new GameTestAssertException("a second restore was not refused: " + again);
                    }
                    Backups.forget(server, id);
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void relocation_restore_after_captured(GameTestHelper h) {
        stopAndRestore(h, BlockMover.Phase.PLACE, 0, false);
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void relocation_restore_partway_through_place(GameTestHelper h) {
        stopAndRestore(h, BlockMover.Phase.PLACE, 96, false);
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void relocation_restore_after_placed(GameTestHelper h) {
        stopAndRestore(h, BlockMover.Phase.ENTITIES, 0, false);
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void relocation_restore_after_entities(GameTestHelper h) {
        stopAndRestore(h, BlockMover.Phase.CLEAR, 0, false);
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void relocation_restore_partway_through_clear(GameTestHelper h) {
        stopAndRestore(h, BlockMover.Phase.CLEAR, 96, false);
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void relocation_restore_after_cleared(GameTestHelper h) {
        stopAndRestore(h, BlockMover.Phase.WAKE, 0, false);
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void relocation_restore_after_done(GameTestHelper h) {
        stopAndRestore(h, null, 0, false);
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void relocation_restore_after_an_error(GameTestHelper h) {
        stopAndRestore(h, BlockMover.Phase.PLACE, 96, true);
    }

    /**
     * After a finished move: a block built at the landing and one at the old place, a block changed and one mined at the landing, and
     * diamonds taken from the landing's chest all stay so; nothing taken comes back.
     */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_restore_keeps_later_changes(GameTestHelper h) {
        Before b = build(h);
        MinecraftServer server = server(h);
        BlockMover m = BlockMover.start(h.getLevel(), b.from, EAST, BUDGET, "gametest", null);
        BlockPos gold = new BlockPos(17, 5, 5); // air in the move
        BlockPos changed = PILLAR.offset(EAST); // the moved planks, swapped for iron
        BlockPos chestThere = CHEST.offset(EAST);
        Restorer[] r = new Restorer[1];
        h.startSequence()
                .thenWaitUntil(() -> {
                    if (!m.finished()) {
                        throw new GameTestAssertException("still moving");
                    }
                })
                .thenExecute(() -> {
                    h.setBlock(gold, Blocks.GOLD_BLOCK);
                    h.setBlock(changed, Blocks.IRON_BLOCK);
                    h.setBlock(PILLAR.below().offset(EAST), Blocks.AIR); // mined: the landing is back to what stood there before
                    h.setBlock(GLOW, Blocks.COBBLESTONE); // built at the old place
                    Container c = (Container) h.getBlockEntity(chestThere);
                    c.removeItem(0, 10);
                    for (BlockPos half : new BlockPos[] {DOOR.offset(EAST), DOOR.above().offset(EAST)}) { // opened: a change of state, not of block
                        h.setBlock(half, h.getBlockState(half).setValue(DoorBlock.OPEN, true));
                    }
                    try {
                        r[0] = Restorer.start(server, m.id, BUDGET, "gametest", null);
                    } catch (IOException e) {
                        throw new GameTestAssertException("backup unreadable: " + e);
                    }
                })
                .thenWaitUntil(() -> {
                    if (!r[0].finished()) {
                        throw new GameTestAssertException("still restoring");
                    }
                })
                .thenExecute(() -> {
                    // RL-A3: after a finished move the region at the landing is the base: what stands there now comes home as it stands
                    h.assertBlockPresent(Blocks.GOLD_BLOCK, gold.subtract(EAST));
                    h.assertBlockPresent(Blocks.AIR, gold);
                    h.assertBlockPresent(Blocks.IRON_BLOCK, PILLAR); // the planks swapped for iron at the landing: the iron comes home
                    h.assertBlockPresent(Blocks.AIR, changed);
                    h.assertBlockPresent(Blocks.COBBLESTONE, GLOW);
                    h.assertBlockPresent(Blocks.GLOWSTONE, GLOW.offset(EAST)); // stays where it is, the old place is built over
                    h.assertBlockPresent(Blocks.AIR, chestThere);
                    Container c = (Container) h.getBlockEntity(CHEST);
                    if (count(c, Items.DIAMOND) != 10 || count(c, Items.IRON_INGOT) != 5) {
                        throw new GameTestAssertException("chest came back with " + count(c, Items.DIAMOND) + " diamonds, expected the 10 left");
                    }
                    h.assertBlockPresent(Blocks.AIR, PILLAR.below()); // mined at the landing: not put back
                    for (BlockPos half : new BlockPos[] {DOOR, DOOR.above()}) {
                        h.assertBlockProperty(half, DoorBlock.OPEN, true); // the opened door came back, as it was left
                        h.assertBlockPresent(Blocks.AIR, half.offset(EAST));
                    }
                    h.assertBlockPresent(Blocks.OAK_PLANKS, PILLAR.above());
                    h.assertBlockPresent(Blocks.FURNACE, FURNACE);
                    h.assertBlockPresent(Blocks.GRASS, GRASS_AT_LANDING);
                    if (r[0].report().kept != 2) { // the spot built over at the old place, and the block mined at the landing
                        throw new GameTestAssertException(r[0].report().kept + " positions kept, expected 2");
                    }
                    List<ItemEntity> drops = ourDrops(h, area(b));
                    if (!drops.isEmpty()) {
                        throw new GameTestAssertException("items on the ground: " + drops.get(0).getItem());
                    }
                    Backups.forget(server, m.id);
                })
                .thenSucceed();
    }

    /** A backup that can't be written stops the move before anything changes. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public static void relocation_failed_backup_changes_nothing(GameTestHelper h) {
        Before b = build(h);
        MinecraftServer server = server(h);
        BlockMover m = BlockMover.start(h.getLevel(), b.from, EAST, BUDGET, "gametest", null);
        m.failBackupForTest();
        h.succeedWhen(() -> {
            if (!m.finished()) {
                throw new GameTestAssertException("still moving");
            }
            if (m.phase() != BlockMover.Phase.FAILED || m.waitsForRestore() || Freeze.holds(m.id)) {
                throw new GameTestAssertException("expected a clean failure, got " + m.phase() + " waiting " + m.waitsForRestore());
            }
            assertAsBefore(h, b);
            RelocationJournal j = Backups.journal(server, m.id);
            if (j == null || j.state != RelocationJournal.State.FAILED || j.state.changed()) {
                throw new GameTestAssertException("journal should say FAILED: " + (j == null ? null : j.state));
            }
            if (Restorer.refusal(server, m.id) == null) {
                throw new GameTestAssertException("a move that changed nothing should not be restorable");
            }
            Backups.forget(server, m.id);
        });
    }

    /** FR-1: a backup that does not read back as it was written stops the move before anything changes. */
    private static void badBackup(GameTestHelper h, String who, String file, java.util.function.Consumer<java.nio.file.Path> spoil) {
        Before b = build(h);
        MinecraftServer server = server(h);
        boolean[] hit = new boolean[1];
        BlockMover.SPOIL_FOR_TEST.put(who, p -> {
            if (p.getFileName().toString().equals(file)) {
                hit[0] = true;
                spoil.accept(p);
            }
        });
        BlockMover m = BlockMover.start(h.getLevel(), b.from, EAST, BUDGET, who, null);
        h.succeedWhen(() -> {
            if (!m.finished()) {
                throw new GameTestAssertException("still moving");
            }
            if (!hit[0] || !m.backupFailed() || m.phase() != BlockMover.Phase.FAILED || m.waitsForRestore() || Freeze.holds(m.id)) {
                throw new GameTestAssertException("expected a clean stop: spoiled " + hit[0] + ", " + m.phase() + ", waiting " + m.waitsForRestore());
            }
            assertAsBefore(h, b);
            RelocationJournal j = Backups.journal(server, m.id);
            if (j == null || j.state != RelocationJournal.State.FAILED) {
                throw new GameTestAssertException("journal should say FAILED: " + (j == null ? null : j.state));
            }
            Backups.forget(server, m.id);
        });
    }

    private static void rewrite(java.nio.file.Path p, java.util.function.UnaryOperator<byte[]> change) {
        try {
            java.nio.file.Files.write(p, change.apply(java.nio.file.Files.readAllBytes(p)));
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void relocation_a_damaged_backup_changes_nothing(GameTestHelper h) {
        badBackup(h, "gametest damaged", Backups.ORIGIN, p -> rewrite(p, all -> {
            byte[] sound = unzipped(all);
            for (int i = all.length / 2; i < all.length; i++) {
                byte[] damaged = all.clone();
                damaged[i] ^= 0x55;
                if (!java.util.Arrays.equals(sound, unzipped(damaged))) {
                    return damaged;
                }
            } // now and then a changed byte still unpacks to the very same: that backup is as good as before, and the move rightly goes on
            throw new GameTestAssertException("no byte whose damage shows");
        }));
    }

    /** What a gzipped file holds; null when it cannot be read. */
    private static byte[] unzipped(byte[] file) {
        try (var in = new java.util.zip.GZIPInputStream(new java.io.ByteArrayInputStream(file))) {
            return in.readAllBytes();
        } catch (java.io.IOException e) {
            return null;
        }
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void relocation_a_backup_cut_short_changes_nothing(GameTestHelper h) {
        badBackup(h, "gametest short", Backups.LANDING, p -> rewrite(p, all -> java.util.Arrays.copyOf(all, all.length - 20)));
    }

    /** FR-3: the copies of the mobs are checked before anything moves too. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void relocation_a_damaged_copy_of_the_mobs_changes_nothing(GameTestHelper h) {
        badBackup(h, "gametest mobs", Backups.MOBS, p -> rewrite(p, all -> java.util.Arrays.copyOf(all, all.length / 2)));
    }

    /** A sound file that holds something else (an older one left in its place). */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void relocation_a_backup_of_something_else_changes_nothing(GameTestHelper h) {
        badBackup(h, "gametest other", Backups.ORIGIN, p -> {
            try (java.io.OutputStream out = java.nio.file.Files.newOutputStream(p)) {
                net.minecraft.nbt.NbtIo.writeCompressed(new net.minecraft.nbt.CompoundTag(), out);
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        });
    }

    /** The backup files hold the box and the landing as they stood. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void relocation_backup_files_hold_both_places(GameTestHelper h) {
        Before b = build(h);
        MinecraftServer server = server(h);
        BlockMover m = BlockMover.start(h.getLevel(), b.from, EAST, BUDGET, "gametest", null);
        boolean[] saved = new boolean[1];
        h.succeedWhen(() -> {
            if (!m.finished()) {
                throw new GameTestAssertException("still moving");
            }
            try {
                Capture origin = Backups.readBox(server, m.id, Backups.ORIGIN, b.from);
                Capture landing = Backups.readBox(server, m.id, Backups.LANDING, b.to);
                BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
                for (int i = 0; i < b.from.volume(); i++) {
                    b.from.pos(i, at);
                    if (origin.state(i) != b.states.get(at.immutable())) {
                        throw new GameTestAssertException("origin backup differs at " + at.toShortString());
                    }
                    b.to.pos(i, at);
                    if (landing.state(i) != b.states.get(at.immutable())) {
                        throw new GameTestAssertException("landing backup differs at " + at.toShortString());
                    }
                }
                if (origin.blockEntityCount() != 2 || landing.blockEntityCount() != 0) {
                    throw new GameTestAssertException(origin.blockEntityCount() + " block entities in the origin backup, expected 2");
                }
            } catch (IOException e) {
                throw new GameTestAssertException("backup unreadable: " + e);
            }
            if (!saved[0]) { // RL-A9e: the journal says DONE once the world is saved and written
                saved[0] = true;
                h.getLevel().save(null, true, false);
            }
            if (Backups.awaitingSave(m.id)) {
                throw new GameTestAssertException("the journal waits for the world to be written");
            }
            RelocationJournal j = Backups.journal(server, m.id);
            if (j == null || j.state != RelocationJournal.State.DONE || j.blockEntities != 2 || j.entities != 1 || j.topBlocks.isEmpty()) {
                throw new GameTestAssertException("journal wrong: " + (j == null ? null : j.state + " " + j.blockEntities + " " + j.entities));
            }
            List<RelocationJournal.State> steps = j.steps.stream().map(s -> s.state).toList();
            if (!steps.equals(List.of(RelocationJournal.State.CAPTURING, RelocationJournal.State.CAPTURED, RelocationJournal.State.PLACED,
                    RelocationJournal.State.ENTITIES, RelocationJournal.State.CLEARED, RelocationJournal.State.DONE))) {
                throw new GameTestAssertException("steps " + steps);
            }
            Backups.forget(server, m.id);
        });
    }

    /** A running move can't be restored, and no other move may take its places. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_running_move_refuses_restore(GameTestHelper h) {
        Before b = build(h);
        MinecraftServer server = server(h);
        BlockMover m = BlockMover.start(h.getLevel(), b.from, EAST, 2, "gametest", null);
        h.startSequence()
                .thenWaitUntil(() -> {
                    if (m.phase() != BlockMover.Phase.PLACE) {
                        throw new GameTestAssertException("not placing yet");
                    }
                })
                .thenExecute(() -> {
                    String why = Restorer.refusal(server, m.id);
                    if (why == null || !why.contains("still running")) {
                        throw new GameTestAssertException("restore of a running move not refused: " + why);
                    }
                    Box beside = Box.of(b.to.dimension(), b.to.min().offset(0, 0, 3), b.to.max().offset(0, 0, 3));
                    if (BlockMover.refusal(h.getLevel(), beside, new Vec3i(-12, 0, 0)) == null) {
                        throw new GameTestAssertException("a move into a held place was not refused");
                    }
                })
                .thenWaitUntil(() -> {
                    if (!m.finished()) {
                        throw new GameTestAssertException("still moving");
                    }
                })
                .thenExecute(() -> Backups.forget(server, m.id))
                .thenSucceed();
    }

    static void fakeJournal(Path root, String id, RelocationJournal.State state, long updated) throws IOException {
        Path dir = root.resolve(id);
        Files.createDirectories(dir);
        String json = "{\"version\":1,\"id\":\"" + id + "\",\"dimension\":\"bsp_core:nowhere\",\"min\":[0,0,0],\"max\":[3,3,3],\"offset\":[10,0,0],"
                + "\"who\":\"gametest\",\"started\":" + updated + ",\"state\":\"" + state + "\",\"updated\":" + updated + ",\"steps\":[]}";
        Files.writeString(dir.resolve(Backups.JOURNAL), json, StandardCharsets.UTF_8);
    }

    /** Finished backups past the keep time go; unfinished ones and new ones stay; a journal stopped mid-write is marked failed. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 100)
    public static void relocation_old_backups_are_deleted(GameTestHelper h) {
        MinecraftServer server = server(h);
        Path root = Backups.root(server);
        String tag = "zz-test-" + UUID.randomUUID().toString().substring(0, 8);
        long now = System.currentTimeMillis();
        long old = now - 20 * 86_400_000L;
        try {
            fakeJournal(root, tag + "-olddone", RelocationJournal.State.DONE, old);
            fakeJournal(root, tag + "-oldrestored", RelocationJournal.State.RESTORED, old);
            fakeJournal(root, tag + "-oldcleared", RelocationJournal.State.CLEARED, old);
            fakeJournal(root, tag + "-newdone", RelocationJournal.State.DONE, now - 86_400_000L);
            fakeJournal(root, tag + "-capturing", RelocationJournal.State.CAPTURING, now);
        } catch (IOException e) {
            throw new GameTestAssertException("could not write the test journals: " + e);
        }
        Backups.prune(server, now, 14);
        try {
            if (Files.exists(root.resolve(tag + "-olddone")) || Files.exists(root.resolve(tag + "-oldrestored"))) {
                throw new GameTestAssertException("old finished backups were not deleted");
            }
            if (!Files.exists(root.resolve(tag + "-oldcleared")) || !Files.exists(root.resolve(tag + "-newdone"))) {
                throw new GameTestAssertException("an unfinished or a new backup was deleted");
            }
            List<RelocationJournal> waiting = Backups.startupCheck(server, id -> id.startsWith(tag));
            if (waiting.size() != 1 || !waiting.get(0).id.equals(tag + "-oldcleared") || !Freeze.holds(tag + "-oldcleared")) {
                throw new GameTestAssertException("start-up check froze " + waiting.size() + " moves, expected the old unfinished one");
            }
            RelocationJournal capturing = Backups.journal(server, tag + "-capturing");
            if (capturing == null || capturing.state != RelocationJournal.State.FAILED) {
                throw new GameTestAssertException("a journal stopped mid-write should be marked FAILED: " + (capturing == null ? null : capturing.state));
            }
        } finally {
            for (String s : new String[] {"-olddone", "-oldrestored", "-oldcleared", "-newdone", "-capturing"}) {
                Backups.forget(server, tag + s);
            }
        }
        h.succeed();
    }

    /**
     * RL-15b: the staff panel's api lists a move's backup with its owner, both boxes, counts and commonest blocks; only admins may
     * restore or forget through it; a restore shows as restored, and forgetting takes the backup off the list.
     */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_staff_api_lists_and_manages_backups(GameTestHelper h) {
        Before b = build(h);
        MinecraftServer server = server(h);
        java.util.UUID owner = java.util.UUID.randomUUID();
        BlockMover m = BlockMover.start(h.getLevel(), b.from, EAST, BUDGET, "gametest", null).owner(owner);
        var staff = MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        String[] ended = {null};
        h.startSequence()
                .thenWaitUntil(() -> {
                    if (!m.finished()) {
                        throw new GameTestAssertException("still moving");
                    }
                })
                .thenExecute(() -> {
                    var list = com.mrgregles.bsp_core.api.BspRelocation.backups(server);
                    var bk = list.stream().filter(x -> x.id().equals(m.id)).findFirst().orElse(null);
                    if (bk == null || !owner.equals(bk.owner()) || bk.unfinished() || bk.restored() || !"DONE".equals(bk.state())) {
                        throw new GameTestAssertException("the backup is listed, finished, with its owner: " + bk);
                    }
                    if (!bk.fromMin().equals(b.from.min()) || !bk.toMin().equals(b.from.min().offset(EAST)) || !bk.fromWorld().equals(h.getLevel().dimension().location().toString())) {
                        throw new GameTestAssertException("both boxes and the world: " + bk);
                    }
                    if (bk.blocks() <= 0 || bk.blockEntities() < 2 || bk.topBlocks().isEmpty()) {
                        throw new GameTestAssertException("its counts and commonest blocks: " + bk);
                    }
                    if (!com.mrgregles.bsp_core.api.BspRelocation.restore(staff, m.id, null).startsWith("Only admins")
                            || !com.mrgregles.bsp_core.api.BspRelocation.forget(staff, m.id, true).startsWith("Only admins")) {
                        throw new GameTestAssertException("someone not an admin may not restore or forget");
                    }
                    var r = com.mrgregles.bsp_core.api.BspRelocation.restore(server, m.id, "Tester (panel)", line -> ended[0] = line);
                    if (!r.ok()) {
                        throw new GameTestAssertException("an admin's restore starts: " + r.message());
                    }
                })
                .thenWaitUntil(() -> {
                    if (ended[0] == null) {
                        throw new GameTestAssertException("still restoring");
                    }
                })
                .thenExecute(() -> {
                    var bk = com.mrgregles.bsp_core.api.BspRelocation.backup(server, m.id);
                    if (bk == null || !bk.restored() || !ended[0].startsWith("Restored")) {
                        throw new GameTestAssertException("the restore shows: " + ended[0] + " / " + bk);
                    }
                    var f = com.mrgregles.bsp_core.api.BspRelocation.forget(server, m.id, false, "Tester (panel)");
                    if (!f.ok() || com.mrgregles.bsp_core.api.BspRelocation.backup(server, m.id) != null) {
                        throw new GameTestAssertException("forgetting takes it off the list: " + f.message());
                    }
                })
                .thenSucceed();
    }

    /**
     * RL-16 S9 and S11: a stopped move's places refuse every change (a block set by code, water flowing in from beside them); then, as
     * if a hard crash had lost the pig from the landing's saved chunk, the restore makes it again at the old place from the backup's
     * copy, and both places are as before.
     */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_frozen_places_refuse_changes_and_a_crash_restore_remakes_lost_entities(GameTestHelper h) {
        Before b = build(h);
        MinecraftServer server = server(h);
        BlockMover m = BlockMover.start(h.getLevel(), b.from, EAST, BUDGET, "gametest", null);
        m.haltAt(BlockMover.Phase.CLEAR, 0, false); // after the entities went, before the old place is cleared
        BlockPos inside = MIN.offset(0, 4, 0), water = inside.west();
        Restorer[] r = new Restorer[1];
        h.startSequence()
                .thenWaitUntil(() -> {
                    if (!m.halted()) {
                        throw new GameTestAssertException("still moving (" + m.phase() + ")");
                    }
                })
                .thenExecute(() -> {
                    BlockState was = h.getBlockState(inside);
                    boolean set = h.getLevel().setBlock(h.absolutePos(inside), Blocks.GOLD_BLOCK.defaultBlockState(), 3);
                    if (set || !h.getBlockState(inside).equals(was)) {
                        throw new GameTestAssertException("a frozen place took a block set by code");
                    }
                    h.setBlock(water, Blocks.WATER); // beside the box: it may not flow in
                })
                .thenIdle(30)
                .thenExecute(() -> {
                    if (h.getBlockState(inside).is(Blocks.WATER)) {
                        throw new GameTestAssertException("water flowed into a frozen place");
                    }
                    h.setBlock(water, Blocks.AIR);
                    // a hard crash: the landing's entity chunk was never saved with the pig in it
                    for (Pig pig : h.getLevel().getEntitiesOfClass(Pig.class, area(b), p -> p.getTags().contains(b.pigTag))) {
                        pig.discard();
                    }
                    // ... and the server died with nothing noted: a crash notes no death (RL-A9d: a death noted while held is never undone)
                    var j = Backups.journal(server, m.id);
                    if (j != null && j.destroyedIds != null) {
                        j.destroyedIds = null;
                        try {
                            Backups.writeJournal(server, j);
                        } catch (IOException e) {
                            throw new GameTestAssertException("journal unwritable: " + e);
                        }
                    }
                    Freeze.release(m.id);
                    Backups.startupCheck(server, m.id::equals);
                    try {
                        r[0] = Restorer.start(server, m.id, BUDGET, "gametest", null);
                    } catch (IOException e) {
                        throw new GameTestAssertException("backup unreadable: " + e);
                    }
                })
                .thenWaitUntil(() -> {
                    if (!r[0].finished()) {
                        throw new GameTestAssertException("still restoring");
                    }
                })
                .thenExecute(() -> {
                    for (int dy = 4; dy <= 5; dy++) { // the water's trail beside the box, if any
                        h.setBlock(water.atY(dy), Blocks.AIR);
                    }
                    assertAsBefore(h, b);
                    Backups.forget(server, m.id);
                })
                .thenSucceed();
    }

    /** RL-A6b, RL-16 S14: a restore brings home only what the move carried; a cow that walked onto the landing since stays there. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_a_restore_leaves_strangers_at_the_landing(GameTestHelper h) {
        Before b = build(h);
        MinecraftServer server = server(h);
        BlockMover m = BlockMover.start(h.getLevel(), b.from, EAST, BUDGET, "gametest", null);
        Restorer[] r = new Restorer[1];
        String cowTag = "bsp_relocation_cow_" + UUID.randomUUID();
        h.startSequence()
                .thenWaitUntil(() -> {
                    if (!m.finished()) {
                        throw new GameTestAssertException("still moving (" + m.phase() + ")");
                    }
                })
                .thenExecute(() -> {
                    net.minecraft.world.entity.animal.Cow cow = h.spawn(EntityType.COW, new BlockPos(3, 2, 3).offset(EAST));
                    cow.setNoAi(true);
                    cow.addTag(cowTag);
                    try {
                        r[0] = Restorer.start(server, m.id, BUDGET, "gametest", null);
                    } catch (IOException e) {
                        throw new GameTestAssertException("backup unreadable: " + e);
                    }
                })
                .thenWaitUntil(() -> {
                    if (r[0] == null || !r[0].finished()) {
                        throw new GameTestAssertException("still restoring");
                    }
                })
                .thenExecute(() -> {
                    var cows = h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.animal.Cow.class, area(b), c -> c.getTags().contains(cowTag));
                    if (cows.size() != 1 || !b.to.aabb().inflate(1).contains(cows.get(0).position())) {
                        throw new GameTestAssertException("the stranger cow stays at the landing: " + cows.stream().map(c -> c.blockPosition().toShortString()).toList());
                    }
                    var pigs = h.getLevel().getEntitiesOfClass(Pig.class, area(b), p -> p.getTags().contains(b.pigTag));
                    if (pigs.size() != 1 || !b.from.aabb().inflate(1).contains(pigs.get(0).position())) {
                        throw new GameTestAssertException("the pig came home, once");
                    }
                    cows.forEach(c -> c.discard());
                    Backups.forget(server, m.id);
                })
                .thenSucceed();
    }

    /** RL-A6b, RL-16 S12: a block entity that will not load at the landing is noted, and the restore brings it home from the backup. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_a_block_entity_that_fails_to_load_comes_home_from_the_backup(GameTestHelper h) {
        Before b = build(h);
        MinecraftServer server = server(h);
        BlockMover m = BlockMover.start(h.getLevel(), b.from, EAST, BUDGET, "gametest", null);
        m.spoilDataForTest(h.absolutePos(CHEST));
        Restorer[] r = new Restorer[1];
        h.startSequence()
                .thenWaitUntil(() -> {
                    if (!m.finished()) {
                        throw new GameTestAssertException("still moving (" + m.phase() + ")");
                    }
                })
                .thenExecute(() -> {
                    RelocationJournal j = Backups.journal(server, m.id);
                    if (j == null || j.failedBlockEntities == null || j.failedBlockEntities.size() != 1) {
                        throw new GameTestAssertException("the journal notes the block entity that did not load: " + (j == null ? null : j.failedBlockEntities));
                    }
                    try {
                        r[0] = Restorer.start(server, m.id, BUDGET, "gametest", null);
                    } catch (IOException e) {
                        throw new GameTestAssertException("backup unreadable: " + e);
                    }
                })
                .thenWaitUntil(() -> {
                    if (r[0] == null || !r[0].finished()) {
                        throw new GameTestAssertException("still restoring");
                    }
                })
                .thenExecute(() -> {
                    if (!(h.getBlockEntity(CHEST) instanceof Container c) || count(c, Items.DIAMOND) != 20 || count(c, Items.IRON_INGOT) != 5) {
                        throw new GameTestAssertException("the chest came home with its 20 diamonds and 5 iron from the backup");
                    }
                    Backups.forget(server, m.id);
                })
                .thenSucceed();
    }

    /**
     * RL-A9e (review A2.4): the block entity that did not load at the landing comes home from the backup even after something there made
     * an empty one in its place (any lookup of the spot does: a hopper beside it, a click, a comparator).
     */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_a_block_entity_that_failed_to_load_comes_home_from_the_backup_even_once_touched(GameTestHelper h) {
        Before b = build(h);
        MinecraftServer server = server(h);
        BlockMover m = BlockMover.start(h.getLevel(), b.from, EAST, BUDGET, "gametest", null);
        m.spoilDataForTest(h.absolutePos(CHEST));
        Restorer[] r = new Restorer[1];
        h.startSequence()
                .thenWaitUntil(() -> {
                    if (!m.finished()) {
                        throw new GameTestAssertException("still moving (" + m.phase() + ")");
                    }
                })
                .thenExecute(() -> {
                    // something asks for the block entity at the landing: an empty one is made there
                    h.getLevel().getBlockEntity(h.absolutePos(CHEST).offset(EAST));
                    try {
                        r[0] = Restorer.start(server, m.id, BUDGET, "gametest", null);
                    } catch (IOException e) {
                        throw new GameTestAssertException("backup unreadable: " + e);
                    }
                })
                .thenWaitUntil(() -> {
                    if (r[0] == null || !r[0].finished()) {
                        throw new GameTestAssertException("still restoring");
                    }
                })
                .thenExecute(() -> {
                    if (!(h.getBlockEntity(CHEST) instanceof Container c) || count(c, Items.DIAMOND) != 20 || count(c, Items.IRON_INGOT) != 5) {
                        throw new GameTestAssertException("the chest came home with its 20 diamonds and 5 iron from the backup, not empty");
                    }
                    Backups.forget(server, m.id);
                })
                .thenSucceed();
    }

    /**
     * RL-A6b, RL-16 S9: while a stopped move holds its places, an enderman there may not take blocks, a projectile hitting a held block
     * stops with no effect, and held blocks get no random ticks (a decaying leaf stays); the same leaf outside decays.
     */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_held_places_stop_endermen_projectiles_and_random_ticks(GameTestHelper h) {
        BlockState leaf = Blocks.OAK_LEAVES.defaultBlockState().setValue(net.minecraft.world.level.block.LeavesBlock.DISTANCE, 7)
                .setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, false);
        BlockPos heldLeaf = new BlockPos(3, 4, 5), freeLeaf = new BlockPos(3, 4, 8);
        Before b = build(h);
        h.setBlock(heldLeaf, leaf);
        h.setBlock(freeLeaf, leaf);
        MinecraftServer server = server(h);
        BlockMover m = BlockMover.start(h.getLevel(), b.from, EAST, BUDGET, "gametest", null);
        m.haltAt(BlockMover.Phase.CLEAR, 0, false); // the old place still stands, held
        Restorer[] r = new Restorer[1];
        h.startSequence()
                .thenWaitUntil(() -> {
                    if (!m.halted()) {
                        throw new GameTestAssertException("still moving (" + m.phase() + ")");
                    }
                })
                .thenExecute(() -> {
                    ServerLevel level = h.getLevel();
                    net.minecraft.world.entity.monster.EnderMan man = h.spawn(EntityType.ENDERMAN, new BlockPos(3, 2, 3));
                    man.setNoAi(true);
                    boolean grief = net.minecraftforge.event.ForgeEventFactory.getMobGriefingEvent(level, man);
                    man.discard();
                    java.util.List<String> wrong = new java.util.ArrayList<>(); // every part's failure at once (a mutation run proves each)
                    if (grief) {
                        wrong.add("an enderman in a held place may grief");
                    }
                    net.minecraft.world.entity.projectile.Arrow arrow = new net.minecraft.world.entity.projectile.Arrow(level, 0, 0, 0);
                    BlockPos target = h.absolutePos(PILLAR);
                    var hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(target), Direction.UP, target, false);
                    var event = new net.minecraftforge.event.entity.ProjectileImpactEvent(arrow, hit);
                    net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(event);
                    if (event.getImpactResult() != net.minecraftforge.event.entity.ProjectileImpactEvent.ImpactResult.STOP_AT_CURRENT_NO_DAMAGE) {
                        wrong.add("a projectile hitting a held block went on: " + event.getImpactResult());
                    }
                    level.getBlockState(h.absolutePos(heldLeaf)).randomTick(level, h.absolutePos(heldLeaf), level.random);
                    level.getBlockState(h.absolutePos(freeLeaf)).randomTick(level, h.absolutePos(freeLeaf), level.random);
                    if (!h.getBlockState(heldLeaf).is(Blocks.OAK_LEAVES)) {
                        wrong.add("a held leaf decayed");
                    }
                    if (!h.getBlockState(freeLeaf).isAir()) {
                        wrong.add("the free leaf should decay (the check's control): " + h.getBlockState(freeLeaf));
                    }
                    if (!wrong.isEmpty()) {
                        throw new GameTestAssertException(String.join("; ", wrong));
                    }
                    h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new AABB(h.absolutePos(freeLeaf)).inflate(2)).forEach(e -> e.discard());
                    Freeze.release(m.id);
                    Backups.startupCheck(server, m.id::equals);
                    try {
                        r[0] = Restorer.start(server, m.id, BUDGET, "gametest", null);
                    } catch (IOException e) {
                        throw new GameTestAssertException("backup unreadable: " + e);
                    }
                })
                .thenWaitUntil(() -> {
                    if (r[0] == null || !r[0].finished()) {
                        throw new GameTestAssertException("still restoring");
                    }
                })
                .thenExecute(() -> {
                    h.setBlock(heldLeaf, Blocks.AIR);
                    Backups.forget(server, m.id);
                })
                .thenSucceed();
    }

    // ---- RL-A6e: keepDays, forget with confirm, the join message, command ranks, the api's isFrozen

    /** A journal at a real place: {@code min} to {@code max} in {@code dim}, started and last changed at {@code time}. */
    private static void journalAt(Path root, String id, RelocationJournal.State state, long time, String dim, BlockPos min, BlockPos max) throws IOException {
        Path dir = root.resolve(id);
        Files.createDirectories(dir);
        String json = "{\"version\":1,\"id\":\"" + id + "\",\"dimension\":\"" + dim + "\",\"min\":[" + min.getX() + "," + min.getY() + "," + min.getZ()
                + "],\"max\":[" + max.getX() + "," + max.getY() + "," + max.getZ() + "],\"offset\":[40,0,0],\"who\":\"gametest\",\"started\":" + time
                + ",\"state\":\"" + state + "\",\"updated\":" + time + ",\"steps\":[]}";
        Files.writeString(dir.resolve(Backups.JOURNAL), json, StandardCharsets.UTF_8);
    }

    /** RL-A6e, Q54, Q74: the start-up prune keeps finished backups for keepDays: with 5, a 10-day-old one goes and a 3-day-old one stays. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 40)
    public static void relocation_the_keep_days_setting_reaches_the_prune(GameTestHelper h) {
        MinecraftServer server = server(h);
        Path root = Backups.root(server);
        String tag = "zz-keep-" + UUID.randomUUID().toString().substring(0, 8);
        long now = System.currentTimeMillis();
        int was = com.mrgregles.bsp_core.BSPConfig.RELOCATION_KEEP_DAYS.get();
        try {
            fakeJournal(root, tag + "-ten", RelocationJournal.State.DONE, now - 10 * 86_400_000L);
            fakeJournal(root, tag + "-three", RelocationJournal.State.DONE, now - 3 * 86_400_000L);
            com.mrgregles.bsp_core.BSPConfig.RELOCATION_KEEP_DAYS.set(5);
            Backups.pruneOld(server, now);
            if (Files.exists(root.resolve(tag + "-ten")) || !Files.exists(root.resolve(tag + "-three"))) {
                throw new GameTestAssertException("with keepDays 5 the 10-day-old backup goes and the 3-day-old one stays");
            }
        } catch (IOException e) {
            throw new GameTestAssertException("could not write the test journals: " + e);
        } finally {
            com.mrgregles.bsp_core.BSPConfig.RELOCATION_KEEP_DAYS.set(was);
            Backups.forget(server, tag + "-ten");
            Backups.forget(server, tag + "-three");
        }
        h.succeed();
    }

    /** RL-A6e, RL-2: forgetting a move that did not finish needs confirm; without it the backup stays. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 40)
    public static void relocation_forgetting_an_unfinished_move_needs_confirm(GameTestHelper h) {
        MinecraftServer server = server(h);
        Path root = Backups.root(server);
        String id = "zz-forget-" + UUID.randomUUID().toString().substring(0, 8);
        try {
            fakeJournal(root, id, RelocationJournal.State.CLEARED, System.currentTimeMillis());
            var no = com.mrgregles.bsp_core.relocation.BackupActions.forget(server, id, false);
            if (no.ok() || !Files.exists(root.resolve(id))) {
                throw new GameTestAssertException("without confirm an unfinished move is kept: " + no.message());
            }
            // RL-A9e (review A2.7): and the warning says the base may now stand at both places
            if (!no.message().contains("both places") || !no.message().contains("restoring puts it right")) {
                throw new GameTestAssertException("the warning says the landing was built and copies may stand at both places: " + no.message());
            }
            var yes = com.mrgregles.bsp_core.relocation.BackupActions.forget(server, id, true);
            if (!yes.ok() || Files.exists(root.resolve(id))) {
                throw new GameTestAssertException("with confirm it goes: " + yes.message());
            }
        } catch (IOException e) {
            throw new GameTestAssertException("could not write the test journal: " + e);
        } finally {
            Backups.forget(server, id);
        }
        h.succeed();
    }

    /** RL-A6e, Q54: an admin who joins is told of moves that did not finish; a player who is not an admin is not. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 40)
    public static void relocation_admins_hear_of_unfinished_moves_when_they_join(GameTestHelper h) {
        MinecraftServer server = server(h);
        String id = "zz-join-" + UUID.randomUUID().toString().substring(0, 8);
        var player = RelocationTestTeams.wired(h);
        var realAdmins = com.mrgregles.bsp_core.admin.Admins.adminSource;
        java.util.function.Predicate<Object> names = x -> x instanceof net.minecraft.network.protocol.game.ClientboundSystemChatPacket p && p.content().getString().contains(id);
        try {
            // started an hour from now: newest, so it is among the first five told
            fakeJournal(Backups.root(server), id, RelocationJournal.State.CLEARED, System.currentTimeMillis() + 3_600_000L);
            player.sent();
            Backups.onLogin(new net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent(player.player()));
            if (player.sent().stream().anyMatch(names)) {
                throw new GameTestAssertException("a player who is not an admin is told nothing");
            }
            com.mrgregles.bsp_core.admin.Admins.adminSource = p -> p == player.player();
            Backups.onLogin(new net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent(player.player()));
            if (player.sent().stream().noneMatch(names)) {
                throw new GameTestAssertException("an admin is told the move " + id + " did not finish");
            }
        } catch (IOException e) {
            throw new GameTestAssertException("could not write the test journal: " + e);
        } finally {
            com.mrgregles.bsp_core.admin.Admins.adminSource = realAdmins;
            Backups.forget(server, id);
        }
        h.succeed();
    }

    /** RL-A6e, Q54, RL-2: /bsp relocation list and info are for staff; restore, forget and test for admins only. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 40)
    public static void relocation_staff_commands_ask_for_the_right_rank(GameTestHelper h) {
        var player = MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        var src = player.createCommandSourceStack();
        var bsp = server(h).getCommands().getDispatcher().getRoot().getChild("bsp");
        var reloc = bsp == null ? null : bsp.getChild("relocation");
        if (reloc == null) {
            throw new GameTestAssertException("/bsp relocation is registered");
        }
        var realAdmins = com.mrgregles.bsp_core.admin.Admins.adminSource;
        var mods = com.mrgregles.bsp_core.BSPConfig.MODERATORS.get();
        java.util.function.Function<String, Boolean> may = n -> reloc.getChild(n).canUse(src);
        try {
            if (reloc.canUse(src)) {
                throw new GameTestAssertException("a player who is not staff cannot use /bsp relocation");
            }
            com.mrgregles.bsp_core.BSPConfig.MODERATORS.set(List.of(player.getGameProfile().getName()));
            if (!reloc.canUse(src) || !may.apply("list") || !may.apply("info")) {
                throw new GameTestAssertException("a moderator may list and look");
            }
            if (may.apply("restore") || may.apply("forget") || may.apply("test")) {
                throw new GameTestAssertException("a moderator may not restore, forget or test");
            }
            com.mrgregles.bsp_core.BSPConfig.MODERATORS.set(mods);
            com.mrgregles.bsp_core.admin.Admins.adminSource = p -> p == player;
            if (!reloc.canUse(src) || !may.apply("restore") || !may.apply("forget") || !may.apply("test")) {
                throw new GameTestAssertException("an admin may restore, forget and test");
            }
        } finally {
            com.mrgregles.bsp_core.admin.Admins.adminSource = realAdmins;
            com.mrgregles.bsp_core.BSPConfig.MODERATORS.set(mods);
        }
        h.succeed();
    }

    /** RL-A6e, RL-5i, RL-15b: the api's version is 4, and isFrozen says where a move that did not finish holds a place. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 40)
    public static void relocation_the_api_says_where_places_are_frozen(GameTestHelper h) {
        if (com.mrgregles.bsp_core.api.BspRelocation.VERSION != 5) {
            throw new GameTestAssertException("the api is version 5: " + com.mrgregles.bsp_core.api.BspRelocation.VERSION);
        }
        MinecraftServer server = server(h);
        String id = "zz-frozen-" + UUID.randomUUID().toString().substring(0, 8);
        BlockPos min = h.absolutePos(new BlockPos(20, 30, 20)), max = h.absolutePos(new BlockPos(21, 31, 21)); // up in the air, out of everyone's way
        try {
            journalAt(Backups.root(server), id, RelocationJournal.State.CLEARED, System.currentTimeMillis(), h.getLevel().dimension().location().toString(), min, max);
            Backups.startupCheck(server, x -> x.equals(id));
            if (!com.mrgregles.bsp_core.api.BspRelocation.isFrozen(h.getLevel(), min) || com.mrgregles.bsp_core.api.BspRelocation.isFrozen(h.getLevel(), max.above())) {
                throw new GameTestAssertException("the held place is frozen, the block above it is not");
            }
            Backups.forget(server, id);
            if (com.mrgregles.bsp_core.api.BspRelocation.isFrozen(h.getLevel(), min)) {
                throw new GameTestAssertException("forgotten, the place is free");
            }
        } catch (IOException e) {
            throw new GameTestAssertException("could not write the test journal: " + e);
        } finally {
            Backups.forget(server, id);
        }
        h.succeed();
    }
}
