package com.mrgregles.bsp_core.relocation;

import com.mrgregles.bsp_core.BSPCore;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * Moves everything in a box by an offset in the same world, over several ticks (vault note "Base Relocation - Brief", task RL-1).
 *
 * <p>The order of a move:
 * <ol>
 *   <li>Both boxes are frozen ({@link Freeze}) and their chunks, with one block around, held from the start; the move waits until
 *   they are all loaded, so the server thread never loads or makes a chunk itself.</li>
 *   <li><b>READ</b> (one tick): every block, block entity and scheduled tick is read ({@link Capture#take}), the box and the landing
 *   are written to the move's backup with its journal ({@link Backups}), and only then are the block entities and the scheduled
 *   ticks lifted out of the old place, so nothing there can change or be taken while the move runs.</li>
 *   <li><b>PLACE</b>: the landing is built from the bottom up, a budget of positions per tick, each block written straight into its
 *   chunk ({@link RawBlocks}) and its block entity loaded from the saved data with the new position.</li>
 *   <li><b>ENTITIES</b> (one tick): mobs, players, item frames, paintings, armour stands, minecarts and boats inside go by the same
 *   offset (with whatever rides them); dropped items, experience and arrows stay. They go before the old blocks are cleared, so
 *   nothing falls and no frame loses its wall.</li>
 *   <li><b>CLEAR</b>: the old place is set to air from the top down, the same budget per tick, without drops.</li>
 *   <li><b>WAKE</b>: scheduled ticks go back with the time they had left, each moved block entity is marked changed, and the blocks
 *   on the faces of both boxes are updated against their outside neighbours (only there: inside, every block already matches its
 *   neighbours). Light is checked for every block that changed as it is written.</li>
 * </ol>
 * The journal is moved on after each phase. If the move stops with an error after the backup is written, both places stay frozen
 * for an admin to restore ({@link Restorer}); a server that stops mid-move finishes it first.
 *
 * <p>Server thread only. Vanilla blocks only so far; other mods' blocks need the handlers of RL-3 and RL-5.
 */
@Mod.EventBusSubscriber(modid = BSPCore.MODID)
public final class BlockMover {
    public enum Phase { READ, PLACE, ENTITIES, CLEAR, WAKE, DONE, FAILED }

    /** Largest box side and volume the engine takes. */
    public static final int MAX_SIDE = 256;
    public static final long MAX_VOLUME = 128L * 128 * 128;

    /** Ticks a move waits for its chunks to load before it gives up (nothing has changed by then). */
    static final int MAX_WAIT_TICKS = 600;
    @Nullable
    private FarPlaces places;

    private static final List<BlockMover> RUNNING = new ArrayList<>();

    /** Time and work, per phase and overall. */
    public static final class Stats {
        public final EnumMap<Phase, long[]> nanosAndTicks = new EnumMap<>(Phase.class);
        public long readNanos;
        /** Time to write the backup files (in the READ tick), and their size. */
        public long backupNanos;
        public long backupBytes;
        /** The slowest whole server tick of the move (everything the server did in it, this move included). */
        public long maxServerTickNanos;
        public long maxTickNanos;
        public Phase maxTickPhase;
        public long totalNanos;
        public int ticks;
        /** Most positions handled in one tick of PLACE, CLEAR or WAKE. */
        public int maxPerTick;
        public int positions, blocks, blockEntities, scheduledTicks, entities, faces;
        public int failedBlockEntities;
        /** Ticks spent waiting for the chunks to load, before READ (not counted in {@link #ticks}). */
        public int waitTicks;
        public long startTick, endTick;

        void record(Phase phase, long nanos, int handled) {
            long[] nt = nanosAndTicks.computeIfAbsent(phase, p -> new long[2]);
            nt[0] += nanos;
            nt[1]++;
            ticks++;
            totalNanos += nanos;
            if (nanos > maxTickNanos) {
                maxTickNanos = nanos;
                maxTickPhase = phase;
            }
            if (phase == Phase.PLACE || phase == Phase.CLEAR || phase == Phase.WAKE) {
                maxPerTick = Math.max(maxPerTick, handled);
            }
        }

        public static String ms(long nanos) {
            return String.format(Locale.ROOT, "%.1f ms", nanos / 1_000_000.0);
        }

        public String summary() {
            StringBuilder b = new StringBuilder();
            b.append(positions).append(" positions (").append(blocks).append(" blocks, ").append(blockEntities).append(" block entities, ")
                    .append(scheduledTicks).append(" scheduled ticks, ").append(entities).append(" entities) in ").append(ticks)
                    .append(" ticks (").append(endTick - startTick).append(" game ticks, ").append(waitTicks)
                    .append(" waiting for chunks). Read ").append(ms(readNanos)).append(" (backup ").append(ms(backupNanos)).append(", ")
                    .append(backupBytes / 1024).append(" KiB)")
                    .append(", slowest tick ").append(ms(maxTickNanos)).append(" (").append(maxTickPhase).append("), all ")
                    .append(ms(totalNanos)).append(", at most ").append(maxPerTick).append(" positions in a tick; slowest whole server tick ")
                    .append(ms(maxServerTickNanos)).append('.');
            for (var e : nanosAndTicks.entrySet()) {
                b.append(' ').append(e.getKey()).append(' ').append(ms(e.getValue()[0])).append('/').append(e.getValue()[1]).append('t');
            }
            if (failedBlockEntities > 0) {
                b.append(" ").append(failedBlockEntities).append(" block entities did not load (data kept).");
            }
            return b.toString();
        }
    }

    public final ServerLevel level;
    /** The world the blocks land in: the box's own, or another (RL-9b). */
    public final ServerLevel toLevel;
    /** The positions that go, or null for the whole box (RL-9b). */
    @Nullable
    public final Mask mask;
    /** With the Allegiance Filter (Q48): the core's owner; only they, their team and the team's pets go. Null: everyone goes. */
    @Nullable
    public final java.util.UUID allegiance;
    public final Box from;
    public final Box to;
    public final BlockPos offset;
    public final int budget;
    public final Stats stats = new Stats();
    /** The move's id: its backup folder and its hold on both places. */
    public final String id;
    public final String who;
    @Nullable
    private final Consumer<BlockMover> onDone;
    private final ChunkHold chunks, toChunks;
    @Nullable
    private RelocationJournal journal;
    /** Whose base this is, for the backup's journal (RL-15b). */
    @Nullable
    private java.util.UUID owner;

    /** Names the base's owner in the backup (a core's jump); call right after {@link #start}. */
    public BlockMover owner(@Nullable java.util.UUID owner) {
        this.owner = owner;
        return this;
    }
    private Phase phase = Phase.READ;
    /** Set when the move failed after changing the world: both places stay frozen for a restore. */
    private boolean waitsForRestore;
    /** Test hook: where to stop as if the server had died, or to throw ({@link #haltAt}). */
    @Nullable
    private Phase haltPhase;
    private int haltPositions;
    private boolean haltThrows;
    private boolean halted;
    /** Test hook: the backup write fails. */
    private boolean failBackup;
    private boolean backupFailed;
    /** Test hook: what the next move started by this name does to each backup file between its writing and its check. */
    public static final java.util.Map<String, java.util.function.Consumer<java.nio.file.Path>> SPOIL_FOR_TEST = new java.util.concurrent.ConcurrentHashMap<>();
    /** The exact-copy audit (RL-A2): the whole move runs in one tick, after {@link #beforeRead}. */
    private boolean allAtOnce;
    @Nullable
    private Consumer<BlockMover> beforeRead;
    /** Why the handlers stopped the move in its read tick (nothing changed), or null. */
    @Nullable
    private String refusal;
    /** The handlers' errors after building ({@link RelocationHandlers#moved}): the move went on; they are in the journal and the log. */
    private List<String> handlerErrors = List.of();
    private final Shift shift;
    private Capture capture;
    private int cursor;
    private final List<BlockPos> landed = new ArrayList<>();
    /** RL-A3 G3: tickets taken at the box's points of interest, read with the box. */
    private java.util.Map<BlockPos, Integer> poiClaims = java.util.Map.of();
    /** RL-A3 G9: block events that were queued in the box, queued again at the landing as the move lets go. */
    private List<net.minecraft.world.level.BlockEventData> events = List.of();
    /** Block entity data that would not load at the landing, by position number (kept for the backups of RL-2). */
    private final Int2ObjectOpenHashMap<CompoundTag> failed = new Int2ObjectOpenHashMap<>();
    @Nullable
    private FaceWaker waker, fromWaker;

    private BlockMover(ServerLevel level, Box from, ServerLevel toLevel, Vec3i offset, @Nullable Mask mask, @Nullable java.util.UUID allegiance, int budget,
                       String who, @Nullable Consumer<BlockMover> onDone) {
        this.level = level;
        this.allegiance = allegiance;
        this.toLevel = toLevel;
        this.mask = mask;
        this.from = from;
        this.offset = new BlockPos(offset);
        this.to = landing(from, toLevel, offset);
        this.budget = Math.max(1, budget);
        this.who = who;
        this.onDone = onDone;
        this.id = Backups.newId(level.getServer(), k -> runningId(k) != null || Restorer.runningId(k) != null);
        this.chunks = new ChunkHold(level);
        this.toChunks = new ChunkHold(toLevel);
        this.shift = new Shift(from, this.offset, mask == null ? null : mask::testLong, true, false, toLevel.dimension());
    }

    /** The landing box: {@code from} moved by {@code offset}, in {@code toLevel}. */
    public static Box landing(Box from, ServerLevel toLevel, Vec3i offset) {
        return new Box(toLevel.dimension(), from.min().offset(offset), from.max().offset(offset));
    }

    /** Whether the block at {@code pos} (in the box) goes. */
    private boolean goes(BlockPos pos) {
        return mask == null || mask.test(pos);
    }

    public Phase phase() {
        return phase;
    }

    public boolean finished() {
        return phase == Phase.DONE || phase == Phase.FAILED;
    }

    /** Whether the move failed after changing the world, leaving both places frozen for a restore. */
    public boolean waitsForRestore() {
        return waitsForRestore;
    }

    /** Test hook (RL-A6b, RL-16 S12): the block entity from {@code at} (absolute, in the box) will not load at the landing. */
    public void spoilDataForTest(BlockPos at) {
        spoil = at.immutable();
    }

    @Nullable
    private BlockPos spoil;

    /** Test hook: the backup write fails, as a full disk would make it. */
    /** The move ended with nothing changed because its backup could not be written, or did not read back as written. */
    public boolean backupFailed() {
        return backupFailed;
    }

    public void failBackupForTest() {
        failBackup = true;
    }

    /** Whether the test hook stopped the move ({@link #haltAt}). */
    /** Why the handlers stopped the move before anything changed, or null. */
    @Nullable
    public String refusal() {
        return refusal;
    }

    /** Errors the handlers hit as the blocks were lifted and after building (the move went on). */
    public List<String> handlerErrors() {
        return handlerErrors;
    }

    public boolean halted() {
        return halted;
    }

    /** The journal as the move last wrote it (null before READ). */
    @Nullable
    public RelocationJournal journal() {
        return journal;
    }

    /**
     * Test hook: once the move is in {@code phase} with at least {@code positions} of it done (0: as it enters the phase), it stops
     * the way a server that died would leave it (its chunks let go, the journal as last written, both places still frozen), or with
     * {@code throwsInstead} it throws there, as a bug would.
     */
    public void haltAt(Phase phase, int positions, boolean throwsInstead) {
        this.haltPhase = phase;
        this.haltPositions = positions;
        this.haltThrows = throwsInstead;
    }

    /** Why a move of {@code from} by {@code offset} can't start, or null. Checks sizes, height and overlaps only. */
    @Nullable
    public static String refusal(ServerLevel level, Box from, Vec3i offset) {
        return refusal(level, from, level, offset);
    }

    /** As {@link #refusal(ServerLevel, Box, Vec3i)}, landing in {@code toLevel} (RL-9b: another world). */
    @Nullable
    public static String refusal(ServerLevel level, Box from, ServerLevel toLevel, Vec3i offset) {
        return refusal(level, from, toLevel, offset, null);
    }

    /** As {@link #refusal(ServerLevel, Box, ServerLevel, Vec3i)}, for a move of only the positions {@code mask} holds (RL-16 S5). */
    @Nullable
    public static String refusal(ServerLevel level, Box from, ServerLevel toLevel, Vec3i offset, @Nullable Mask mask) {
        if (!from.dimension().equals(level.dimension())) {
            return "The box is in another world.";
        }
        if (from.sizeX() > MAX_SIDE || from.sizeY() > MAX_SIDE || from.sizeZ() > MAX_SIDE || from.volume() > MAX_VOLUME) {
            return "The box is too big (at most " + MAX_SIDE + " a side and " + MAX_VOLUME + " blocks).";
        }
        boolean same = toLevel == level;
        if (offset.equals(Vec3i.ZERO) && same) {
            return "The offset is zero.";
        }
        Box to = landing(from, toLevel, offset);
        if (level.isOutsideBuildHeight(from.min().getY()) || level.isOutsideBuildHeight(from.max().getY())
                || toLevel.isOutsideBuildHeight(to.min().getY()) || toLevel.isOutsideBuildHeight(to.max().getY())) {
            return "The box or its landing is outside the world's height.";
        }
        if (same && from.intersects(to)) {
            return "The landing overlaps the box.";
        }
        if (Freeze.overlapsHeld(from) || Freeze.overlapsHeld(to)) {
            return "Another move, or a move waiting for a restore, holds part of the box or the landing.";
        }
        if (loaded(level, from) && loaded(toLevel, to)) {
            return RelocationHandlers.refusal(level, from, to, mask); // asked again in the read tick, once every chunk is there
        }
        return null;
    }

    /** Whether every chunk of {@code box} is loaded now. */
    static boolean loaded(ServerLevel level, Box box) {
        for (int cx = box.minChunkX(); cx <= box.maxChunkX(); cx++) {
            for (int cz = box.minChunkZ(); cz <= box.maxChunkZ(); cz++) {
                if (level.getChunkSource().getChunkNow(cx, cz) == null) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * Starts a move; it runs on the following server ticks, {@code budget} positions a tick. Throws if {@link #refusal} has a reason.
     * The landing is overwritten as it stands: callers check it is clear first.
     */
    public static BlockMover start(ServerLevel level, Box from, Vec3i offset, int budget, String who, @Nullable Consumer<BlockMover> onDone) {
        return start(level, from, level, offset, null, budget, who, onDone);
    }

    /** As the other {@code start}, landing in {@code toLevel} and moving only the positions {@code mask} holds (null: all; RL-9b). */
    public static BlockMover start(ServerLevel level, Box from, ServerLevel toLevel, Vec3i offset, @Nullable Mask mask, int budget, String who,
                                   @Nullable Consumer<BlockMover> onDone) {
        return start(level, from, toLevel, offset, mask, null, budget, who, onDone);
    }

    /** As the other {@code start}, with the Allegiance Filter for {@code allegiance} (the core's owner; null: no filter; RL-10). */
    public static BlockMover start(ServerLevel level, Box from, ServerLevel toLevel, Vec3i offset, @Nullable Mask mask, @Nullable java.util.UUID allegiance,
                                   int budget, String who, @Nullable Consumer<BlockMover> onDone) {
        String why = refusal(level, from, toLevel, offset, mask);
        if (why != null) {
            throw new IllegalStateException(why);
        }
        com.mrgregles.bsp_core.relocation.run.RelocationRuns.stopInside(level, from, mask == null ? null : mask::test);
        BlockMover m = new BlockMover(level, from, toLevel, offset, mask, allegiance, budget, who, onDone);
        m.chunks.add(from);
        m.toChunks.add(m.to);
        Freeze.hold(m.id, from);
        Freeze.hold(m.id, m.to);
        m.stats.startTick = level.getGameTime();
        m.stats.positions = (int) from.volume();
        RUNNING.add(m);
        return m;
    }

    /** FR-6g: whether the rooms either place leads to are in too; asked again as each comes in, and in the tick the move reads. */
    private boolean rooms() {
        if (!FarPlaces.any()) {
            return true;
        }
        if (places == null) {
            places = new FarPlaces(level.getServer());
        }
        return places.ready() && places.want(level, from, mask == null ? null : mask::test, null)
                && places.want(toLevel, to, mask == null ? null : p -> mask.test(p.subtract(offset)), null);
    }

    private void letGo() {
        if (places != null) {
            places.release();
        }
        chunks.release();
        toChunks.release();
        if (!waitsForRestore && !halted) {
            Freeze.release(id);
        }
        RUNNING.remove(this);
    }

    /**
     * For the exact-copy audit (Completion Plan RL-A2): once the chunks are in, {@code before} runs and then the whole move, read to
     * wake, in that same tick, ignoring the budget. Nothing in the world ticks between the two, so a record taken in {@code before}
     * and one taken when the move is done ({@code onDone}) can be compared exactly. Call it right after {@link #start}.
     */
    public BlockMover allAtOnce(@Nullable Consumer<BlockMover> before) {
        allAtOnce = true;
        beforeRead = before;
        return this;
    }

    /** For the exact-copy audit: {@code before} runs in the tick the move reads the box, just before it reads (the budget kept). */
    public BlockMover beforeRead(@Nullable Consumer<BlockMover> before) {
        beforeRead = before;
        return this;
    }

    /** Positions done in the phase the move is in (for the test hook). */
    private int doneInPhase() {
        return switch (phase) {
            case PLACE -> cursor;
            case CLEAR -> stats.positions - 1 - cursor;
            default -> 0;
        };
    }

    /** One tick of work. */
    void tick() {
        if (phase == Phase.READ && !(chunks.ready() && toChunks.ready() && rooms())) {
            if (++stats.waitTicks > MAX_WAIT_TICKS) {
                BSPCore.LOGGER.error("BSP-Core relocation: the chunks of {} and its landing did not load in {} ticks; nothing was moved", from, MAX_WAIT_TICKS);
                phase = Phase.FAILED;
                end();
            }
            return;
        }
        if (haltPhase == phase && !haltThrows && doneInPhase() >= haltPositions) {
            halt();
            return;
        }
        if (phase == Phase.READ && beforeRead != null) {
            Consumer<BlockMover> before = beforeRead;
            beforeRead = null;
            try {
                before.accept(this);
            } catch (RuntimeException e) { // the audit's hook never takes the server down
                BSPCore.LOGGER.error("BSP-Core relocation: the hook before reading {} failed", from, e);
            }
        }
        if (allAtOnce && phase == Phase.READ) {
            try {
                read();
            } catch (RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core relocation: the move of {} by {} failed in READ", from, offset.toShortString(), e);
                fail(e);
            }
            runRest();
            return;
        }
        Phase was = phase;
        long t0 = System.nanoTime();
        int handled = 0;
        try {
            if (haltPhase == phase && haltThrows && doneInPhase() >= haltPositions) {
                throw new IllegalStateException("test hook: the move throws in " + phase);
            }
            switch (phase) {
                case READ -> read();
                case PLACE -> handled = place(budget);
                case ENTITIES -> moveEntities();
                case CLEAR -> handled = clear(budget);
                case WAKE -> handled = wake(budget);
                default -> {
                }
            }
        } catch (RuntimeException e) {
            BSPCore.LOGGER.error("BSP-Core relocation: the move of {} by {} failed in {} at position {}", from, offset.toShortString(), was, cursor, e);
            fail(e);
        }
        long dt = System.nanoTime() - t0;
        stats.record(was, dt, handled);
        // the server writes a tick's time just before the end-of-tick event this runs in: that plus this move's own work
        var server = level.getServer();
        stats.maxServerTickNanos = Math.max(stats.maxServerTickNanos, server.tickTimes[server.getTickCount() % 100] + dt);
        if (was == Phase.READ) {
            stats.readNanos = dt;
        }
        if (finished()) {
            end();
        }
    }

    /** Stops here as a server that died would (test hook): the chunks go, the journal and the freeze stay. */
    private void halt() {
        halted = true;
        stats.endTick = level.getGameTime();
        letGo();
        BSPCore.LOGGER.info("BSP-Core relocation: test hook stopped the move {} in {} after {} positions", id, phase, doneInPhase());
        if (onDone != null) {
            onDone.accept(this);
        }
    }

    /**
     * The move stopped on an error. Before the backup is on disk nothing has changed and the move just ends; after it, both places
     * stay frozen and the journal keeps the last step reached, with the error, for a restore.
     */
    private void fail(Throwable e) {
        phase = Phase.FAILED;
        if (journal != null && journal.state.changed()) {
            waitsForRestore = true;
            journal.error = String.valueOf(e);
            Backups.writeJournalOrLog(level.getServer(), journal);
            BSPCore.LOGGER.error("BSP-Core relocation: the move {} stopped after {}; both places stay frozen until an admin runs"
                    + " /bsp relocation restore {}", id, journal.state, id);
        }
    }

    /** Runs the rest of the move at once, ignoring the budget (server stopping). */
    void finishNow() {
        if (phase == Phase.READ) {
            phase = Phase.FAILED; // nothing has changed yet
        }
        runRest();
    }

    /** Runs whatever is left of the move at once, then ends it. */
    private void runRest() {
        while (!finished()) {
            Phase was = phase;
            try {
                switch (phase) {
                    case READ -> read();
                    case PLACE -> place(Integer.MAX_VALUE);
                    case ENTITIES -> moveEntities();
                    case CLEAR -> clear(Integer.MAX_VALUE);
                    case WAKE -> wake(Integer.MAX_VALUE);
                    default -> {
                    }
                }
            } catch (RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core relocation: finishing the move of {} by {} failed in {}", from, offset.toShortString(), was, e);
                fail(e);
            }
        }
        end();
    }

    private void end() {
        stats.endTick = level.getGameTime();
        letGo();
        BSPCore.LOGGER.info("BSP-Core relocation: {} {} {} by {}: {}", id, phase == Phase.DONE ? "moved" : "FAILED moving", from, offset.toShortString(), stats.summary());
        if (onDone != null) {
            onDone.accept(this);
        }
    }

    /**
     * Reads the box and the landing, writes both to the backup with the journal, then lifts the block entities and ticks out of the
     * old place. If the backup can't be written the move ends here with nothing changed.
     */
    private void read() {
        // RL-16 S9: a menu open on a block of the box is closed, so it cannot act on a block entity the move has lifted
        closeScreens(level, from, toLevel, to);
        refusal = RelocationHandlers.refusal(level, from, to, mask);
        if (refusal != null) {
            BSPCore.LOGGER.warn("BSP-Core relocation: the move of {} by {} did not start: {}", from, offset.toShortString(), refusal);
            phase = Phase.FAILED;
            return;
        }
        capture = Capture.take(level, from);
        Capture landing = Capture.take(toLevel, to);
        stats.blocks = capture.nonAir();
        stats.blockEntities = capture.blockEntityCount();
        stats.scheduledTicks = capture.scheduledTicks();
        RelocationJournal j = new RelocationJournal();
        j.id = id;
        j.dimension = from.dimension().location().toString();
        j.min = RelocationJournal.xyz(from.min());
        j.max = RelocationJournal.xyz(from.max());
        j.offset = RelocationJournal.xyz(offset);
        j.toDimension = toLevel == level ? null : toLevel.dimension().location().toString();
        j.mask = mask == null ? null : mask.encode();
        j.who = who;
        j.owner = owner == null ? null : owner.toString();
        j.started = System.currentTimeMillis();
        j.positions = stats.positions;
        j.blocks = stats.blocks;
        j.blockEntities = stats.blockEntities;
        j.scheduledTicks = stats.scheduledTicks;
        j.topBlocks = Backups.topBlocks(capture, 10);
        // RL-A7c: the claims and the queued events go in the journal too: the move holds them in memory only, and a restore of a move
        // that stopped (a server that died) takes them again at home. Read now, taken from the queue once the backup is written.
        j.poiClaims = PoiClaims.encode(PoiClaims.read(level, from, mask == null ? null : mask::test));
        j.blockEvents = BlockEvents.encode(BlockEvents.peek(level, from, this::goes));
        j.step(RelocationJournal.State.CAPTURING, null);
        Backups.forgetAwaiting(id); // RL-A9e: a new move with this id: nothing of an earlier one waits for a save
        var server = level.getServer();
        long t0 = System.nanoTime();
        try {
            Backups.writeJournal(server, j);
            journal = j;
            if (failBackup) {
                throw new java.io.IOException("test hook: the backup write fails");
            }
            var dir = Backups.dir(server, id);
            var spoil = SPOIL_FOR_TEST.remove(who);
            CompoundTag mobs = copies(level, from, mask == null ? null : mask::test, allegiance);
            stats.backupBytes = Backups.writeNbt(dir.resolve(Backups.ORIGIN), Backups.encode(capture), spoil)
                    + Backups.writeNbt(dir.resolve(Backups.LANDING), Backups.encode(landing), spoil)
                    + Backups.writeNbt(dir.resolve(Backups.MOBS), mobs, spoil)
                    + Backups.writeNbt(dir.resolve(Backups.OUTSIDE), Outside.both(Outside.take(level, from, mask == null ? null : mask::test, capture, mobs),
                            Outside.take(toLevel, to, mask == null ? null : p -> mask.test(p.subtract(offset)), landing, null)), spoil);
            j.step(RelocationJournal.State.CAPTURED, null);
            Backups.writeJournal(server, j);
            Backups.force(dir.resolve(Backups.JOURNAL));
        } catch (java.io.IOException | RuntimeException e) {
            BSPCore.LOGGER.error("BSP-Core relocation: the backup of {} could not be written and checked; nothing was moved", from, e);
            j.error = String.valueOf(e);
            j.step(RelocationJournal.State.FAILED, "the backup could not be written and checked; nothing was changed");
            backupFailed = true;
            Backups.writeJournalOrLog(server, j);
            phase = Phase.FAILED;
            return;
        } finally {
            stats.backupNanos = System.nanoTime() - t0;
        }
        for (ServerPlayer p : level.players()) {
            if (from.contains(p.blockPosition()) && goes(p.blockPosition())) {
                stood.put(p.getUUID(), p.position());
            }
        }
        poiClaims = PoiClaims.read(level, from, mask == null ? null : mask::test);
        events = BlockEvents.take(level, from, this::goes);
        RelocationHandlers.heard(); // an earlier restore's or move's: not this one's
        capture.lift(level, mask);
        // RL-A7e: what the handlers noted as the blocks were lifted goes in the journal too (they hold it in memory only)
        java.util.Map<String, String> notes = RelocationHandlers.notes(level, from);
        if (!notes.isEmpty() && journal != null) {
            journal.handlerNotes = notes;
            Backups.writeJournalOrLog(level.getServer(), journal);
        }
        handlerErrors = RelocationHandlers.heard(); // the move goes on; told with what fails at the landing
        // RL-A3 G18: ticks the landing had queued belong to what the move replaces there; left, one could act on a moved block of
        // the same kind (a terrain sand tick making the base's sand fall). They are in the landing's backup.
        Capture.clearTicks(toLevel, landing, mask == null ? null : p -> mask.test(p.subtract(offset)));
        cursor = 0;
        phase = Phase.PLACE;
    }

    /** Closes the screens open on a block of either place, and those that reach from anywhere, as a move or a restore starts its work. */
    static void closeScreens(ServerLevel level, Box from, ServerLevel toLevel, Box to) {
        for (ServerPlayer p : List.copyOf(level.getServer().getPlayerList().getPlayers())) {
            if (p.containerMenu != p.inventoryMenu && (p.level() == level && from.aabb().inflate(8).contains(p.position())
                    || p.level() == toLevel && to.aabb().inflate(8).contains(p.position()) || reachesFar(p))) {
                p.closeContainer();
            }
        }
    }

    /**
     * RL-A9 (review A7.10): whether the menu {@code p} has open may work on blocks however far away they are: another mod's (a wireless
     * terminal, a remote), or one opened from the Holo Grid. Minecraft's own close by distance.
     */
    private static boolean reachesFar(ServerPlayer p) {
        if (com.mrgregles.bsp_core.tracking.RemoteOperate.stillValid(p, p.containerMenu) != null) {
            return true;
        }
        net.minecraft.resources.ResourceLocation type;
        try {
            type = net.minecraft.core.registries.BuiltInRegistries.MENU.getKey(p.containerMenu.getType());
        } catch (UnsupportedOperationException e) { // a menu with no type
            return true;
        }
        return type == null || !type.getNamespace().equals("minecraft");
    }

    /** Moves the journal on (logging, not throwing, if it can't be written: the move must go on). */
    private void step(RelocationJournal.State state) {
        step(state, null);
    }

    private void step(RelocationJournal.State state, @Nullable String note) {
        if (journal != null) {
            journal.step(state, note);
            journal.entities = stats.entities;
            Backups.writeJournalOrLog(level.getServer(), journal);
        }
    }

    private int place(int max) {
        int volume = stats.positions;
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        BlockPos.MutableBlockPos dst = new BlockPos.MutableBlockPos();
        int n = 0;
        while (n < max && cursor < volume) {
            int i = cursor++;
            n++;
            from.pos(i, at);
            if (!goes(at)) {
                continue; // outside the region: neither taken nor placed
            }
            dst.setWithOffset(at, offset);
            LevelChunk chunk = toLevel.getChunk(dst.getX() >> 4, dst.getZ() >> 4);
            BlockState state = capture.state(i);
            CompoundTag tag = capture.blockEntities.get(i);
            if (tag == null) {
                RawBlocks.set(toLevel, chunk, dst, state);
                continue;
            }
            BlockPos pos = dst.immutable();
            RawBlocks.set(toLevel, chunk, pos, state);
            CompoundTag moved = tag.copy();
            moved.putInt("x", pos.getX());
            moved.putInt("y", pos.getY());
            moved.putInt("z", pos.getZ());
            RelocationHandlers.rewrite(toLevel, state, moved, shift);
            if (spoil != null && spoil.equals(at)) {
                moved.putString("id", "bsp_core:spoiled_for_test"); // a type no one registered: it cannot load
            }
            BlockEntity be = BlockEntity.loadStatic(pos, state, moved);
            if (be == null) {
                failed.put(i, tag);
                stats.failedBlockEntities++;
                if (journal != null) {
                    journal.failedBlockEntities.add(i); // written with the next step: a restore takes the data from the backup
                }
                BSPCore.LOGGER.error("BSP-Core relocation: the block entity {} at {} did not load at {}; its data is kept", tag.getString("id"),
                        at.toShortString(), pos.toShortString());
                continue;
            }
            chunk.addAndRegisterBlockEntity(be);
            landed.add(pos);
        }
        if (cursor >= volume) {
            // everything stands at the landing: what the mods keep by position follows, in the tick the journal says PLACED
            PoiClaims.apply(toLevel, poiClaims, p -> p.offset(offset)); // RL-A3 G3
            journal.spawns = SpawnPoints.moved(level.getServer(), shift); // RL-A3 G4
            List<String> errors = new ArrayList<>(RelocationHandlers.heard(handlerErrors)); // with what stood at the landing
            errors.addAll(RelocationHandlers.moved(level, shift));
            handlerErrors = errors;
            phase = Phase.ENTITIES;
            step(RelocationJournal.State.PLACED, handlerErrors.isEmpty() ? null : RelocationJournal.ERRORS + String.join("; ", handlerErrors));
        }
        handlerErrors = RelocationHandlers.heard(handlerErrors);
        return n;
    }

    private static final String SEMIBLOCK = "me.desht.pneumaticcraft.common.entity.semiblock.AbstractSemiblockEntity";

    /** Whether an entity goes with the blocks (brief question 47): living things, frames, paintings, carts and boats. */
    public static boolean goes(Entity e) {
        return e instanceof LivingEntity || e instanceof HangingEntity || e instanceof AbstractMinecart || e instanceof Boat
                // RL-A3 G2: things that stand for a block or a build: end crystals, display and interaction entities, markers
                || e instanceof net.minecraft.world.entity.boss.enderdragon.EndCrystal || e instanceof net.minecraft.world.entity.Display
                || e instanceof net.minecraft.world.entity.Interaction || e instanceof net.minecraft.world.entity.Marker
                || MOD_BUILDS.get(e.getClass()) != null;
    }

    /**
     * RL-A9k (gap G2): the pack mods' entities that stand for a block or a build, by class (its subclasses too), so no mod is needed:
     * glue, seats (whoever sits on one goes by it), sparks, frames and gadgets on a block, a balloon on its string, vehicles.
     */
    private static final java.util.Set<String> MOD_BUILD_CLASSES = java.util.Set.of(
            "com.simibubi.create.content.contraptions.glue.SuperGlueEntity",
            "com.simibubi.create.content.contraptions.actors.seat.SeatEntity",
            "rbasamoyai.createbigcannons.cannon_control.carriage.CannonCarriageEntity",
            "vazkii.botania.common.entity.SparkBaseEntity",
            "vazkii.botania.common.entity.MagicLandmineEntity", // owner, 2026-12-23: these two go along
            "org.violetmoon.quark.addons.oddities.entity.TotemOfHoldingEntity",
            SEMIBLOCK,
            "mekanism.additions.common.entity.EntityBalloon",
            "org.violetmoon.quark.content.building.entity.Stool",
            "org.violetmoon.quark.content.tools.entity.SkullPike",
            "xyz.apex.forge.apexcore.core.entity.SeatEntity",
            "lilypuree.decorative_blocks.entity.DummyEntityForSitting",
            "immersive_aircraft.entity.VehicleEntity");
    /** The class of {@link #MOD_BUILD_CLASSES} an entity's class is or extends, or null. */
    private static final ClassValue<String> MOD_BUILDS = new ClassValue<>() {
        @Override
        protected String computeValue(Class<?> type) {
            for (Class<?> c = type; c != null; c = c.getSuperclass()) {
                if (MOD_BUILD_CLASSES.contains(c.getName())) {
                    return c.getName();
                }
            }
            return null;
        }
    };

    /**
     * RL-A9k: an entity that takes its block's position only as it is added to the world (PneumaticCraft's frames and gadgets, which it
     * also lists by position) is made again {@code offset} away, itself in all it saves; one that can't be made stays as it is.
     */
    private static boolean remake(ServerLevel level, Entity e, BlockPos offset, Shift shift) {
        CompoundTag tag = new CompoundTag();
        if (!e.saveAsPassenger(tag)) {
            return false;
        }
        net.minecraft.nbt.ListTag pos = new net.minecraft.nbt.ListTag();
        pos.add(net.minecraft.nbt.DoubleTag.valueOf(e.getX() + offset.getX()));
        pos.add(net.minecraft.nbt.DoubleTag.valueOf(e.getY() + offset.getY()));
        pos.add(net.minecraft.nbt.DoubleTag.valueOf(e.getZ() + offset.getZ()));
        tag.put("Pos", pos);
        PositionRewrite.all(tag, shift, NOT_FOLLOWED);
        Entity copy = net.minecraft.world.entity.EntityType.loadEntityRecursive(tag, level, x -> x);
        if (copy == null) {
            BSPCore.LOGGER.error("BSP-Core relocation: {} at {} could not be made at the landing; it stays", e.getType(), e.blockPosition().toShortString());
            return false;
        }
        e.discard();
        if (!level.addFreshEntity(copy)) {
            BSPCore.LOGGER.error("BSP-Core relocation: {} was refused at {}; its data: {}", e.getType(), copy.blockPosition().toShortString(), tag);
        }
        return true;
    }

    /**
     * What {@link #follow} leaves alone: where the entity itself is. A hanging entity's block ({@code Tile}) is among them: it was set as
     * the entity was put at the landing (RL-A9f, review A1.8: between worlds, where the two places' coordinates may overlap, it was
     * moved a second time).
     */
    private static final java.util.Set<String> NOT_FOLLOWED = java.util.Set.of("Pos", "Motion", "UUID", "Passengers", "Rotation", "TileX", "TileY", "TileZ");

    /**
     * RL-A3 G3: positions a moved entity keeps that name the moved place (memories, a bee's hive and flower, a turtle's home, a frame's
     * block, a lodestone compass it holds) follow it; its riders too. Players keep theirs ({@link SpawnPoints} moves their spawn).
     */
    static void follow(Entity e, Shift shift) {
        java.util.List<Entity> all = new ArrayList<>();
        all.add(e);
        e.getIndirectPassengers().forEach(all::add);
        for (Entity x : all) {
            if (x instanceof net.minecraft.world.entity.player.Player) {
                continue;
            }
            CompoundTag tag = new CompoundTag();
            try {
                x.saveWithoutId(tag);
                if (PositionRewrite.all(tag, shift, NOT_FOLLOWED)) {
                    x.load(tag);
                }
            } catch (RuntimeException ex) {
                BSPCore.LOGGER.warn("BSP-Core relocation: the positions kept by {} could not follow the move: {}", x, ex.toString());
            }
        }
    }

    /** Where each player in the box stood as the move read it. */
    private final java.util.Map<java.util.UUID, Vec3> stood = new java.util.HashMap<>();

    /**
     * RL-A9f (review A1.2): a player who fell into the hole a lifted block left (a barrel they stood on) between the lift and the
     * entities' move would land inside that block: they are put where they stood ({@code spot}, at the landing) if there is room.
     */
    public static boolean unstick(ServerPlayer p, ServerLevel in, Vec3 spot) {
        if (in.noCollision(p, p.getBoundingBox()) || !in.noCollision(p, p.getDimensions(p.getPose()).makeBoundingBox(spot))) {
            return false;
        }
        p.teleportTo(in, spot.x, spot.y, spot.z, p.getYRot(), p.getXRot());
        return true;
    }

    private void moveEntities() {
        EntityRecord record = new EntityRecord();
        stats.entities = moveEntities(level, from, offset, toLevel, mask == null ? null : mask::test, allegiance, null, record);
        stood.forEach((who, at) -> {
            ServerPlayer p = record.ids.contains(who) ? level.getServer().getPlayerList().getPlayer(who) : null;
            if (p != null && !p.isSpectator() && p.getVehicle() == null) {
                unstick(p, toLevel, at.add(offset.getX(), offset.getY(), offset.getZ()));
            }
        });
        AwayLedger.get(level.getServer()).shift(from, this::goes, offset, toLevel, allegiance == null ? null
                : u -> u.equals(allegiance) || com.mrgregles.bsp_core.api.BspTeams.sameTeam(level.getServer(), allegiance, u)); // FR-8
        if (journal != null) {
            journal.entityIds = record.ids.stream().map(java.util.UUID::toString).toList();
            try { // the copies are on disk in this tick, before any chunk is saved with the entities gone
                CompoundTag t = new CompoundTag();
                t.put("Entities", record.tags);
                Backups.writeNbt(Backups.dir(level.getServer(), id).resolve(Backups.ENTITIES), t, null);
            } catch (java.io.IOException e) {
                BSPCore.LOGGER.error("BSP-Core relocation: the entities of {} could not be written to its backup: {}", id, e.toString());
            }
        }
        cursor = stats.positions - 1;
        phase = Phase.CLEAR;
        step(RelocationJournal.State.ENTITIES);
    }

    /**
     * Moves the entities that go ({@link #goes}) standing in {@code box} (hanging ones by the block they hang on) by {@code offset},
     * with whatever rides them. Returns how many moved.
     */
    static int moveEntities(ServerLevel level, Box box, BlockPos offset) {
        return moveEntities(level, box, offset, level, null);
    }

    /**
     * As above, into {@code dst} (the same world or another, RL-9b), and only those standing where {@code inside} says (null: anywhere
     * in the box). Between worlds every entity goes on its own: riders get off first.
     */
    static int moveEntities(ServerLevel level, Box box, BlockPos offset, ServerLevel dst, @Nullable java.util.function.Predicate<BlockPos> inside) {
        return moveEntities(level, box, offset, dst, inside, null);
    }

    /**
     * Q48: whether {@code e} goes past the Allegiance Filter of a core owned by {@code owner}. People and animals do only when they are
     * the owner, a teammate, or a pet one of them tamed; things (frames, paintings, armour stands, carts, boats) always go with their
     * blocks.
     */
    public static boolean allowedBy(net.minecraft.server.MinecraftServer server, java.util.UUID owner, Entity e) {
        if (!(e instanceof LivingEntity) || e instanceof net.minecraft.world.entity.decoration.ArmorStand) {
            return true;
        }
        java.util.UUID who = e instanceof net.minecraft.world.entity.player.Player p ? p.getUUID()
                : e instanceof net.minecraft.world.entity.OwnableEntity o ? o.getOwnerUUID() : null;
        return who != null && (who.equals(owner) || com.mrgregles.bsp_core.api.BspTeams.sameTeam(server, owner, who));
    }

    /** Q48: someone the filter left behind gets 10 seconds of Slow Falling (the floor under them just went). */
    public static void leaveBehind(Entity e) {
        if (e instanceof LivingEntity l) {
            l.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.SLOW_FALLING, 200));
        }
    }

    /** The entities a move carried: every id (riders too) and a saved copy of each (players are never copied). */
    static final class EntityRecord {
        final List<java.util.UUID> ids = new ArrayList<>();
        final net.minecraft.nbt.ListTag tags = new net.minecraft.nbt.ListTag();
    }

    /**
     * FR-3: a saved copy of everything that goes ({@link #goes}, {@link #allowedBy}) in {@code box} as it is now, riders within what they
     * ride, each with its world; never a player.
     */
    static CompoundTag copies(ServerLevel level, Box box, @Nullable java.util.function.Predicate<BlockPos> inside, @Nullable java.util.UUID allegiance) {
        net.minecraft.nbt.ListTag list = new net.minecraft.nbt.ListTag();
        for (Entity e : level.getEntities((Entity) null, box.aabb().inflate(1), x -> x.isAlive() && !x.isPassenger() && goes(x))) {
            BlockPos at = e instanceof HangingEntity h ? h.getPos() : e.blockPosition();
            if (box.contains(at) && (inside == null || inside.test(at)) && (allegiance == null || allowedBy(level.getServer(), allegiance, e))) {
                copy(level, e, allegiance, list);
            }
        }
        CompoundTag t = new CompoundTag();
        t.put("Entities", list);
        return t;
    }

    /** Adds a saved copy of {@code e} to {@code list}, without riders {@code allegiance} would leave behind. */
    static void copy(ServerLevel level, Entity e, @Nullable java.util.UUID allegiance, net.minecraft.nbt.ListTag list) {
        CompoundTag tag = new CompoundTag();
        if (e instanceof net.minecraft.world.entity.player.Player || !e.saveAsPassenger(tag)) {
            return;
        }
        if (allegiance != null) {
            java.util.Set<java.util.UUID> strangers = new java.util.HashSet<>();
            for (Entity rider : e.getIndirectPassengers()) {
                if (!allowedBy(level.getServer(), allegiance, rider)) {
                    strangers.add(rider.getUUID());
                }
            }
            dropRiders(tag, strangers);
        }
        tag.putString("bsp_core:world", level.dimension().location().toString());
        list.add(tag);
    }

    private static void dropRiders(CompoundTag tag, java.util.Set<java.util.UUID> who) {
        net.minecraft.nbt.ListTag riders = tag.getList("Passengers", net.minecraft.nbt.Tag.TAG_COMPOUND);
        riders.removeIf(r -> r instanceof CompoundTag c && c.hasUUID("UUID") && who.contains(c.getUUID("UUID")));
        riders.forEach(r -> dropRiders((CompoundTag) r, who));
    }

    static int moveEntities(ServerLevel level, Box box, BlockPos offset, ServerLevel dst, @Nullable java.util.function.Predicate<BlockPos> inside,
                            @Nullable java.util.UUID allegiance) {
        return moveEntities(level, box, offset, dst, inside, allegiance, null, null);
    }

    /** As above; {@code only} picks which entities may go (null: all that go), {@code record} notes what went (RL-16 S11, S14). */
    static int moveEntities(ServerLevel level, Box box, BlockPos offset, ServerLevel dst, @Nullable java.util.function.Predicate<BlockPos> inside,
                            @Nullable java.util.UUID allegiance, @Nullable java.util.function.Predicate<Entity> only, @Nullable EntityRecord record) {
        int moved = 0;
        boolean other = dst != level;
        Shift shift = new Shift(box, offset, inside == null ? null : l -> inside.test(BlockPos.of(l)), true, false, dst.dimension());
        List<Entity> list = level.getEntities((Entity) null, box.aabb().inflate(1), e -> e.isAlive() && (other || !e.isPassenger()) && goes(e));
        for (Entity e : list) {
            BlockPos at = e instanceof HangingEntity h ? h.getPos() : e.blockPosition();
            if (!box.contains(at) || (inside != null && !inside.test(at)) || (only != null && !only.test(e))) {
                continue;
            }
            if (allegiance != null && !allowedBy(level.getServer(), allegiance, e)) {
                leaveBehind(e);
                for (Entity rider : e.getIndirectPassengers()) {
                    leaveBehind(rider);
                }
                continue;
            }
            if (allegiance != null) {
                List<Entity> riders = new ArrayList<>();
                e.getIndirectPassengers().forEach(riders::add);
                for (Entity rider : riders) {
                    if (!allowedBy(level.getServer(), allegiance, rider)) {
                        rider.stopRiding(); // a stranger on the team's horse gets off and stays
                        leaveBehind(rider);
                    }
                }
            }
            if (record != null) {
                record.ids.add(e.getUUID());
                e.getIndirectPassengers().forEach(r -> record.ids.add(r.getUUID()));
                CompoundTag copy = new CompoundTag();
                if (!(e instanceof ServerPlayer) && e.saveAsPassenger(copy)) {
                    record.tags.add(copy);
                }
            }
            if (other) {
                e.stopRiding();
                e.ejectPassengers();
                Vec3 p = e instanceof HangingEntity h ? Vec3.atCenterOf(h.getPos().offset(offset)) : e.position().add(offset.getX(), offset.getY(), offset.getZ());
                if (e instanceof ServerPlayer sp) {
                    sp.teleportTo(dst, p.x, p.y, p.z, sp.getYRot(), sp.getXRot());
                } else {
                    float yRot = e.getYRot(), xRot = e.getXRot();
                    Entity there = e.changeDimension(dst, new net.minecraftforge.common.util.ITeleporter() {
                        @Override
                        public net.minecraft.world.level.portal.PortalInfo getPortalInfo(Entity entity, ServerLevel destWorld,
                                                                                         java.util.function.Function<ServerLevel, net.minecraft.world.level.portal.PortalInfo> defaultPortalInfo) {
                            return new net.minecraft.world.level.portal.PortalInfo(p, Vec3.ZERO, yRot, xRot);
                        }

                        @Override
                        public boolean playTeleportSound(ServerPlayer player, ServerLevel sourceWorld, ServerLevel destWorld) {
                            return false;
                        }
                    });
                    if (there != null) {
                        there.resetFallDistance();
                        follow(there, shift);
                    }
                }
                moved++;
                continue;
            }
            if (e instanceof HangingEntity h) {
                BlockPos np = h.getPos().offset(offset);
                // hanging entities send no movement to players: take them off the trackers and put them back at the new place
                level.getChunkSource().removeEntity(h);
                h.setPos(np.getX() + 0.5, np.getY() + 0.5, np.getZ() + 0.5);
                follow(h, shift);
                level.getChunkSource().addEntity(h);
            } else if (SEMIBLOCK.equals(MOD_BUILDS.get(e.getClass()))) {
                if (!remake(level, e, offset, shift)) {
                    continue;
                }
            } else {
                double x = e.getX() + offset.getX();
                double y = e.getY() + offset.getY();
                double z = e.getZ() + offset.getZ();
                if (e instanceof ServerPlayer p) {
                    p.teleportTo(level, x, y, z, p.getYRot(), p.getXRot());
                } else {
                    e.teleportTo(x, y, z);
                }
                e.setDeltaMovement(Vec3.ZERO);
                e.resetFallDistance();
                follow(e, shift);
            }
            moved++;
        }
        return moved;
    }

    private int clear(int max) {
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        BlockState air = Blocks.AIR.defaultBlockState();
        int n = 0;
        while (n < max && cursor >= 0) {
            from.pos(cursor--, at);
            n++;
            if (goes(at)) {
                RawBlocks.set(level, level.getChunk(at.getX() >> 4, at.getZ() >> 4), at, air);
            }
        }
        if (cursor < 0) {
            phase = Phase.WAKE;
            step(RelocationJournal.State.CLEARED);
        }
        return n;
    }

    private int wake(int max) {
        if (waker == null) {
            for (BlockPos pos : landed) {
                BlockEntity be = toLevel.getBlockEntity(pos);
                if (be != null) {
                    RawBlocks.changed(be);
                }
            }
            // both ways across the landing's faces; outward only from the old place (its blocks are air now)
            // with a shape, the faces are where moved positions meet ones that stayed (RL-16 S13)
            java.util.function.Predicate<BlockPos> fromShape = mask == null ? null : mask::test;
            java.util.function.Predicate<BlockPos> toShape = mask == null ? null : p -> mask.test(p.subtract(offset));
            if (toLevel == level) {
                waker = new FaceWaker(level).add(to, true, null, toShape).add(from, false, capture, fromShape);
            } else {
                waker = new FaceWaker(toLevel).add(to, true, null, toShape);
                fromWaker = new FaceWaker(level).add(from, false, capture, fromShape);
            }
            stats.faces = waker.size() + (fromWaker == null ? 0 : fromWaker.size());
            return 0;
        }
        int n = waker.run(max);
        if (fromWaker != null) {
            n += fromWaker.run(max);
        }
        if (waker.done() && (fromWaker == null || fromWaker.done())) {
            scheduleTicks();
            phase = Phase.DONE;
            if (journal != null) { // RL-A9e: the journal says DONE once both worlds are saved (until then a crash leaves it unfinished)
                journal.entities = stats.entities;
                Backups.writeJournalOrLog(level.getServer(), journal);
                Backups.finishWhenSaved(journal, RelocationJournal.State.DONE, level, toLevel);
            }
        }
        return n;
    }

    /**
     * The scheduled ticks read with the box, at the landing with the time each had left: in the tick the move lets go, so none comes
     * due while the place is still held (RL-A2 G15).
     */
    private void scheduleTicks() {
        BlockEvents.put(toLevel, events, offset); // RL-A3 G9
        long toNow = toLevel.getGameTime();
        for (Capture.Tick<Block> t : capture.blockTicks) {
            if (goes(t.pos())) {
                Capture.queueBlockTick(toLevel, t, t.pos().offset(offset), toNow);
            }
        }
        for (Capture.Tick<net.minecraft.world.level.material.Fluid> t : capture.fluidTicks) {
            if (goes(t.pos())) {
                Capture.queueFluidTick(toLevel, t, t.pos().offset(offset), toNow);
            }
        }
    }

    /** Moves in progress (tests). */
    public static List<BlockMover> running() {
        return List.copyOf(RUNNING);
    }

    /** The running move with this id, or null. */
    @Nullable
    public static BlockMover runningId(String id) {
        for (BlockMover m : RUNNING) {
            if (m.id.equals(id)) {
                return m;
            }
        }
        return null;
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || RUNNING.isEmpty()) {
            return;
        }
        for (BlockMover m : List.copyOf(RUNNING)) {
            com.mrgregles.bsp_core.relocation.Freeze.asWork(m.id, m::tick); // its own held places only (RL-A9d)
        }
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        for (BlockMover m : List.copyOf(RUNNING)) {
            BSPCore.LOGGER.warn("BSP-Core relocation: the server is stopping during the move of {}; finishing it now", m.from);
            com.mrgregles.bsp_core.relocation.Freeze.asWork(m.id, m::finishNow);
        }
    }
}
