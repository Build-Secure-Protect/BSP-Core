package com.mrgregles.bsp_core.relocation;

import com.mrgregles.bsp_core.BSPCore;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.material.Fluid;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.io.IOException;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.function.Consumer;

/**
 * Puts a moved base back where it stood, from its backup ({@link Backups}), however far the move got: after a crash, after an error,
 * or after a move that finished. It goes by what the world holds now, never by what the move had in memory, so it is safe to run
 * again if it is itself stopped.
 *
 * <p>For each position of the box, with {@code b} the block the backup has there, {@code lb} what stood at the landing before the
 * move, and the old place and the landing as they are now:
 * <ul>
 *   <li>"Holds {@code b}" means the same block, with its block entity if it has one; its state may have changed (a cable joined
 *   its network, a door was opened).</li>
 *   <li>The old place still holds {@code b} (the move never got to it): it stays; a copy at the landing goes back to {@code lb}. A
 *   block entity found at both places is left alone at both (the move lifted every block entity out of the old place before it
 *   built anything, so one standing there now was put there since).</li>
 *   <li>The old place is free (air, a fluid, snow...) and the landing holds {@code b}: the block comes back from the landing as it
 *   stands there, a block entity with its data as it stands now (so whatever was taken from a chest after the move stays taken), and the landing gets
 *   {@code lb}.</li>
 *   <li>The old place is free and the landing still has {@code lb}, and the journal says the landing was not finished (the move never
 *   built there): {@code b} comes from the backup. Once the landing was finished, {@code lb} there means the block was taken.</li>
 *   <li>Anything else (someone built at the old place, or changed or took the landing's copy, after the move): left as it is, and
 *   listed. Putting the backup there would make a second copy.</li>
 * </ul>
 * Entities go back from the landing if the move had moved them. Both places are frozen while it runs. Server thread only.
 */
@Mod.EventBusSubscriber(modid = BSPCore.MODID)
public final class Restorer {
    public enum Phase { WAIT, ORIGIN, ENTITIES, LANDING, WAKE, DONE, FAILED }

    private static final List<Restorer> RUNNING = new ArrayList<>();
    private static final int KEPT_LISTED = 50;

    public final String id;
    public final ServerLevel level;
    /** Where the landing is: the box's own world, or another (RL-9b). */
    public final ServerLevel toLevel;
    /** The positions of {@link #from} that go, or null for all. */
    @Nullable
    private final java.util.function.Predicate<BlockPos> mask;
    public final Box from;
    public final Box to;
    public final BlockPos offset;
    /**
     * RL-A2 (gap G16): blocks brought home as they stand at the landing, by position number in {@link #from}; they bring the landing's
     * scheduled ticks ({@link #landingBlockTicks}, read as the restore starts) instead of the ones the backup holds from the move.
     */
    private final java.util.BitSet fromLanding = new java.util.BitSet();
    /** RL-A3 G18: landing positions given back what stood there before the move; they get its scheduled ticks back too. */
    private final java.util.BitSet givenBack = new java.util.BitSet();
    private List<String> handlerErrors = List.of();
    @Nullable
    private List<Capture.Tick<Block>> landingBlockTicks;
    @Nullable
    private List<Capture.Tick<Fluid>> landingFluidTicks;
    /** RL-A3 G3, G9: the landing's point-of-interest claims and queued block events, read as the restore starts. */
    private java.util.Map<BlockPos, Integer> landingClaims = java.util.Map.of();
    private List<net.minecraft.world.level.BlockEventData> landingEvents = List.of();
    /** The exact-copy audit (RL-A2): the whole restore runs in one tick, after {@link #beforeStart}. */
    private boolean allAtOnce;
    @Nullable
    private Consumer<Restorer> beforeStart;
    private final int budget;
    private final RelocationJournal journal;
    /** RL-A9e: whether the landing's queued block events went back into a queue (home or the landing). */
    private boolean eventsQueued;
    /** RL-A9e: the journal's state before this restore began (where a restore that never started goes back to). */
    private RelocationJournal.State stateBefore;
    /** Test hook: the next restore's first journal write fails. */
    public static boolean failJournalForTest;
    private final RelocationJournal.Restore report = new RelocationJournal.Restore();
    private final Capture origin;
    private final Capture landingBefore;
    private final boolean entitiesMoved;
    /** Whether the journal shows the landing was fully built: then a landing position back to what stood there before was taken. */
    private final boolean placedAll;
    /**
     * RL-16 S11: the move did not finish (a crash or an error), so both places were frozen from its start and nobody changed them;
     * after a hard crash the saved chunks of the two places may even be from different moments. Both places are put back exactly as
     * the backup has them, and the entities from their saved copies where they are missing.
     */
    private final boolean wholesale;
    private final ChunkHold chunks, toChunks;
    @Nullable
    private final Consumer<Restorer> onDone;
    private Phase phase = Phase.WAIT;
    private int cursor;
    private int waitTicks;
    /** Landing positions (by position number) to give back what stood there before the move. */
    private final IntArrayList landingReset = new IntArrayList();
    /** Old-place positions that got their block back (their scheduled ticks go back too). */
    private final BitSet restored = new BitSet();
    /**
     * Landing positions (as longs) whose block stands at the old place again, moved back now or by an earlier run: what the mods keep by
     * position comes home with them ({@link RelocationHandlers#moved}). A block entity found at both places is not among them.
     */
    private final it.unimi.dsi.fastutil.longs.LongOpenHashSet home = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
    /** Rewrites positions in the data of block entities moved back from the landing. */
    private final Shift back;
    @Nullable
    private FaceWaker waker, toWaker;

    /** FR-2: a full rollback, not a restore: everything comes from the backup, whatever stands at the landing now. */
    private final boolean rollback;
    /**
     * FR-4: this undoes a rollback. It is a rollback the other way round: {@link #from} is the landing, {@link #to} the old place, and
     * the copies are the ones saved as the rollback began.
     */
    private final boolean undo;
    /** FR-9: the base is home already ({@link RelocationJournal.Rollback#inPlace}): {@link #from} and {@link #to} are the same place. */
    private final boolean inPlace;
    /** FR-4: what stood at the landing before the jump: not something built there since the rollback. */
    @Nullable
    private Capture ground;
    /** FR-4: the old place before the jump: which blocks are the base's own. */
    @Nullable
    private Capture base;
    /** FR-4: the chunks of mobs that stood outside both places as the rollback began. */
    private final java.util.Map<ServerLevel, ChunkHold> far = new java.util.HashMap<>();
    /** FR-3: the copies of the mobs and things that went with the base; null when the backup has none (made before they were kept). */
    @Nullable
    private net.minecraft.nbt.ListTag mobs;
    /** The ids in {@link #mobs}, riders too. */
    private final java.util.Set<java.util.UUID> mobIds = new java.util.HashSet<>();
    /** FR-6: what the mods kept outside the blocks, with the copies this one uses; null when the backup has none (made before it was kept). */
    @Nullable
    private CompoundTag outside;
    /** FR-6: for an undo, the stores the rollback put back: one of them not in the base any more was taken since. */
    private java.util.Set<java.util.UUID> putBackStores = java.util.Set.of();
    /** Why this one gave up before it changed anything, or null. */
    @Nullable
    private String gaveUp;
    /** FR-2: what stands in the way of a rollback: places built over, or totems that are not the base's (up to {@link #KEPT_LISTED}). */
    private final List<BlockPos> inTheWay = new ArrayList<>();

    private Restorer(ServerLevel level, ServerLevel toLevel, RelocationJournal journal, Capture origin, Capture landingBefore, int budget, String who,
                     @Nullable Consumer<Restorer> onDone) {
        this.id = journal.id;
        this.level = level;
        this.toLevel = toLevel;
        this.journal = journal;
        this.undo = journal.rollback != null && journal.rollback.undoing;
        this.inPlace = inPlace(journal);
        BlockPos by0 = inPlace ? BlockPos.ZERO : journal.offset();
        this.from = undo ? stands(journal) : journal.from();
        this.offset = undo ? BlockPos.ZERO.subtract(by0) : by0;
        this.to = undo ? journal.from() : stands(journal);
        Mask region = journal.mask();
        BlockPos there = by0;
        this.mask = region == null ? null : undo ? p -> region.test(p.subtract(there)) : region::test;
        this.origin = origin;
        this.landingBefore = landingBefore;
        this.budget = Math.max(1, budget);
        this.onDone = onDone;
        this.chunks = new ChunkHold(level);
        this.toChunks = new ChunkHold(toLevel);
        java.util.function.Predicate<BlockPos> shape = this.mask;
        BlockPos by = this.offset;
        // RL-A9i (review A3.6): a shaped move's own positions only: a block bound since to one standing beside the shape stays bound to it
        this.back = new Shift(to, BlockPos.ZERO.subtract(offset), shape == null ? null : l -> shape.test(BlockPos.of(l).subtract(by)), true, !undo, level.dimension());
        boolean moved = false;
        boolean placed = false;
        for (RelocationJournal.Step s : journal.steps) {
            moved |= s.state == RelocationJournal.State.ENTITIES || s.state == RelocationJournal.State.CLEARED || s.state == RelocationJournal.State.DONE;
            placed |= s.state == RelocationJournal.State.PLACED || moved;
        }
        this.entitiesMoved = moved;
        this.placedAll = placed;
        boolean done = false;
        for (RelocationJournal.Step s : journal.steps) {
            done |= s.state == RelocationJournal.State.DONE;
        }
        done |= journal.state == RelocationJournal.State.DONE; // finished in this run, its journal waiting for a save (RL-A9e)
        this.wholesale = !done;
        this.rollback = journal.rollback != null && !wholesale;
        report.who = who;
    }

    private static boolean inPlace(RelocationJournal j) {
        return j.rollback != null && j.rollback.inPlace;
    }

    /** Where the base a rollback works on stands: the landing, or its old place when a restore brought it home before. */
    private static Box stands(RelocationJournal j) {
        return inPlace(j) ? j.from() : j.to();
    }

    /** FR-9: whether a plain restore brought the base home, so a rollback works on it there. */
    private static boolean home(RelocationJournal j) {
        return j.state == RelocationJournal.State.RESTORED && !j.rolledBack();
    }

    private static RelocationJournal.Rollback wanted(RelocationJournal j) {
        RelocationJournal.Rollback r = new RelocationJournal.Rollback();
        r.inPlace = home(j);
        r.before = r.inPlace ? j.restore : null;
        return r;
    }

    /** The handlers' errors as the blocks came home ({@link RelocationHandlers#moved}): the restore went on; they are in the journal. */
    public List<String> handlerErrors() {
        return handlerErrors;
    }

    public Phase phase() {
        return phase;
    }

    public boolean finished() {
        return phase == Phase.DONE || phase == Phase.FAILED;
    }

    /** What the restore did (filled in as it runs). */
    public RelocationJournal.Restore report() {
        return report;
    }

    /** Why it ended without changing anything (a rollback refused by what stands there now, chunks that did not load), or null. */
    @Nullable
    public String gaveUp() {
        return gaveUp;
    }

    /** The places that made a rollback give up (up to 50). */
    public List<BlockPos> inTheWay() {
        return List.copyOf(inTheWay);
    }

    /**
     * FR-2: why {@code id} can't be rolled back in full now, or null. What stands at the two places is looked at once their chunks are
     * loaded ({@link #gaveUp}).
     */
    @Nullable
    public static String rollbackRefusal(MinecraftServer server, String id) {
        RelocationJournal j = Backups.journal(server, id);
        boolean home = j != null && home(j);
        if (j != null && j.rolledBack()) {
            return "The move " + id + " is already rolled back.";
        }
        if (home && j.steps.stream().noneMatch(s -> s.state == RelocationJournal.State.DONE)) {
            return "The move " + id + " never finished: its restore put everything back as the backup has it.";
        }
        String why = home ? busy(server, j) : refusal(server, id);
        if (why != null) {
            return why;
        }
        if (j.state.unfinished()) {
            return j.rollback != null && j.rollback.undoing ? "The undo of the rollback of " + id + " stopped partway: run the undo again."
                    : j.rollback != null ? null // stopped partway: it goes on
                    : "The move " + id + " did not finish (" + j.state + "): restore it, which puts both places back from the backup.";
        }
        for (RelocationJournal o : Backups.list(server)) { // newest first
            if (o.started < j.started || o.id.equals(id)) {
                break;
            }
            if (o.state.changed() && (touches(o, j.from()) || !home && touches(o, j.to()))) {
                return "A newer move (" + o.id + ") changed one of these places since: roll that one back first.";
            }
        }
        return null;
    }

    /** FR-4: why the rollback of {@code id} can't be undone now, or null. */
    @Nullable
    public static String undoRefusal(MinecraftServer server, String id) {
        RelocationJournal j = Backups.journal(server, id);
        if (j == null) {
            return "No backup called " + id + ".";
        }
        boolean stopped = j.state == RelocationJournal.State.RESTORING && j.rollback != null && j.rollback.undoing;
        if (!stopped && (!j.rolledBack() || !j.rollback.undoSaved)) {
            return "The move " + id + " is not rolled back: there is nothing to undo.";
        }
        String why = busy(server, j);
        if (why != null || stopped) {
            return why;
        }
        for (String name : new String[] {Backups.UNDO_ORIGIN, Backups.UNDO_LANDING, Backups.UNDO_ENTITIES}) {
            if (!java.nio.file.Files.exists(Backups.dir(server, id).resolve(name))) {
                return "The undo copy of " + id + " is not complete (" + name + " is missing).";
            }
        }
        for (RelocationJournal o : Backups.list(server)) {
            boolean since = o.state.changed() && o.started >= j.rollback.at
                    || o.state == RelocationJournal.State.RESTORED && o.restore != null && o.restore.at >= j.rollback.at
                    || o.rollback != null && Math.max(o.rollback.at, o.rollback.undoAt) >= j.rollback.at;
            if (!o.id.equals(id) && since && (touches(o, j.from()) || touches(o, stands(j)))) {
                return "Another move (" + o.id + ") changed one of these places since the rollback: put that one back first.";
            }
        }
        return null;
    }

    /**
     * FR-4: starts undoing the rollback of {@code id}: both places as they were when it began, the base at the landing again and the move
     * a finished one that can be rolled back again. Saves both places first, refuses and goes on after a stop as {@link #rollback} does.
     */
    public static Restorer undo(MinecraftServer server, String id, int budget, String who, boolean replace, @Nullable Consumer<Restorer> onDone)
            throws IOException {
        String why = undoRefusal(server, id);
        if (why != null) {
            throw new IllegalStateException(why);
        }
        return start(server, id, budget, who, j -> {
            j.rollback.undoing = true;
            j.rollback.undoWho = who;
            j.rollback.undoAt = System.currentTimeMillis();
            j.rollback.undoReplace = replace;
            j.rollback.redoSaved = false;
        }, onDone);
    }

    private static boolean touches(RelocationJournal o, Box box) {
        return o.from().intersects(box) || o.to().intersects(box);
    }

    /**
     * FR-2: starts putting the base back exactly as the backup has it, with what stood at the landing before. Both places are saved as
     * they are now first; if that fails, or something was built at the old place and {@code replace} is false, nothing changes and
     * {@link #gaveUp} says why. A Shatter Totem comes home as it stands now, and one taken since stays away: there is only ever one.
     */
    public static Restorer rollback(MinecraftServer server, String id, int budget, String who, boolean replace, @Nullable Consumer<Restorer> onDone)
            throws IOException {
        String why = rollbackRefusal(server, id);
        if (why != null) {
            throw new IllegalStateException(why);
        }
        RelocationJournal.Rollback wanted = wanted(Backups.journal(server, id));
        wanted.who = who;
        wanted.at = System.currentTimeMillis();
        wanted.replace = replace;
        return start(server, id, budget, who, j -> j.rollback = wanted, onDone);
    }

    /** Why {@code id} can't be restored now, or null. */
    @Nullable
    public static String refusal(MinecraftServer server, String id) {
        RelocationJournal j = Backups.journal(server, id);
        if (j == null) {
            return "No backup called " + id + ".";
        }
        if (j.state == RelocationJournal.State.RESTORED) {
            return "The move " + id + " is already restored.";
        }
        if (!j.state.changed()) {
            return "The move " + id + " changed nothing (" + j.state + "): there is nothing to restore.";
        }
        return busy(server, j);
    }

    /** Why nothing can be done with the two places of {@code j} now, or null. */
    @Nullable
    private static String busy(MinecraftServer server, RelocationJournal j) {
        String id = j.id;
        if (BlockMover.runningId(id) != null) {
            return "The move " + id + " is still running.";
        }
        if (runningId(id) != null) {
            return "The move " + id + " is being restored already.";
        }
        if (level(server, j) == null || server.getLevel(j.to().dimension()) == null) {
            return "The world " + j.dimension + " is not loaded.";
        }
        String other = Freeze.heldByOther(j.from(), id);
        if (other == null) {
            other = Freeze.heldByOther(j.to(), id);
        }
        if (other != null) {
            return "Another move (" + other + ") holds part of these places; wait for it to finish, or restore it first.";
        }
        return null;
    }

    @Nullable
    private static ServerLevel level(MinecraftServer server, RelocationJournal j) {
        return server.getLevel(ResourceKey.create(Registries.DIMENSION, new net.minecraft.resources.ResourceLocation(j.dimension)));
    }

    /**
     * Starts restoring {@code id}, {@code budget} positions a tick; both places are frozen until it ends. Throws
     * {@link IllegalStateException} with the reason when {@link #refusal} has one, and {@link IOException} if a backup file can't be read.
     */
    public static Restorer start(MinecraftServer server, String id, int budget, String who, @Nullable Consumer<Restorer> onDone) throws IOException {
        String why = refusal(server, id);
        if (why != null) {
            throw new IllegalStateException(why);
        }
        return start(server, id, budget, who, j -> j.rollback = null, onDone);
    }

    private static Restorer start(MinecraftServer server, String id, int budget, String who, Consumer<RelocationJournal> as,
                                  @Nullable Consumer<Restorer> onDone) throws IOException {
        RelocationJournal j = Backups.journal(server, id);
        if (j.state != RelocationJournal.State.RESTORING) {
            as.accept(j); // one that stopped partway goes on as it was, also when it is a plain restore that is asked for
        }
        ServerLevel level = level(server, j);
        ServerLevel toLevel = server.getLevel(stands(j).dimension());
        Box from = j.from();
        if (toLevel != null) {
            com.mrgregles.bsp_core.relocation.run.RelocationRuns.stopInside(toLevel, stands(j), null);
            if (j.rollback != null) {
                com.mrgregles.bsp_core.relocation.run.RelocationRuns.stopInside(level, from, null);
            }
        }
        Restorer r = open(server, j, budget, who, onDone);
        Object pending = Backups.settle(j); // RL-A9e
        r.stateBefore = j.state;
        boolean wasHeld = Freeze.holds(id);
        Freeze.hold(id, r.from);
        Freeze.hold(id, r.to);
        r.chunks.add(r.from);
        r.toChunks.add(r.to);
        r.holdFar();
        j.step(RelocationJournal.State.RESTORING, "by " + who);
        j.error = null;
        try {
            if (failJournalForTest) {
                failJournalForTest = false;
                throw new java.io.IOException("test hook: the journal write fails");
            }
            Backups.writeJournal(server, j);
        } catch (java.io.IOException | RuntimeException e) {
            // RL-A9e (review A2.6): it never starts: the chunks and the places are let go again (a stopped move's stay held)
            r.chunks.release();
            r.toChunks.release();
            r.far.values().forEach(ChunkHold::release);
            if (!wasHeld) {
                Freeze.release(id);
            }
            Backups.unsettle(id, pending);
            throw e;
        }
        RUNNING.add(r);
        return r;
    }

    /** The restore, rollback or undo {@code j} asks for, its copies read; nothing is started. */
    private static Restorer open(MinecraftServer server, RelocationJournal j, int budget, String who, @Nullable Consumer<Restorer> onDone) throws IOException {
        String id = j.id;
        boolean undo = j.rollback != null && j.rollback.undoing;
        ServerLevel level = level(server, j);
        ServerLevel toLevel = server.getLevel(stands(j).dimension());
        Capture origin = Backups.readBox(server, id, undo ? Backups.UNDO_ORIGIN : Backups.ORIGIN, j.from());
        Capture before = inPlace(j) && !undo ? origin : Backups.readBox(server, id, undo ? Backups.UNDO_LANDING : Backups.LANDING, stands(j));
        Restorer r = undo ? new Restorer(toLevel, level, j, before, origin, budget, who, onDone) : new Restorer(level, toLevel, j, origin, before, budget, who, onDone);
        if (undo) {
            r.base = Backups.readBox(server, id, Backups.ORIGIN, j.from());
            r.ground = r.inPlace ? r.base : Backups.readBox(server, id, Backups.LANDING, j.to());
            if (j.rollback.paidVaults != null) {
                for (int[] p : j.rollback.paidVaults) {
                    CompoundTag vault = (p[0] == 1 ? before : origin).blockEntity(p[1]);
                    if (vault != null) {
                        vault.remove("Items"); // their owner has the coins already
                    }
                }
            }
        }
        if (r.rollback) {
            r.readMobs();
            java.nio.file.Path dir = Backups.dir(server, id), kept = dir.resolve(undo ? Backups.UNDO_OUTSIDE : Backups.OUTSIDE);
            if (java.nio.file.Files.exists(kept)) {
                r.outside = Backups.readNbt(kept);
                if (undo && java.nio.file.Files.exists(dir.resolve(Backups.OUTSIDE))) {
                    r.putBackStores = Outside.stores(Backups.readNbt(dir.resolve(Backups.OUTSIDE)));
                }
            }
        }
        return r;
    }

    // FR-5: looking at the two places for a preview; nothing is held, written or changed

    /** What a rollback of {@code id} (or undoing it) would work with, its chunks asked for: {@link #lookDone} lets them go again. */
    static Restorer look(MinecraftServer server, String id, boolean undo) throws IOException {
        RelocationJournal j = Backups.journal(server, id);
        if (undo) {
            j.rollback.undoing = true;
        } else {
            j.rollback = wanted(j);
        }
        Restorer r = open(server, j, 1, "preview", null);
        r.chunks.add(r.from);
        r.toChunks.add(r.to);
        return r;
    }

    boolean lookReady() {
        return chunks.ready() && toChunks.ready() && rooms();
    }

    @Nullable
    private FarPlaces places;

    /** FR-6g: whether the rooms either place leads to, and those of the copy, are in too. */
    private boolean rooms() {
        if (outside == null || !FarPlaces.any()) {
            return true;
        }
        if (places == null) {
            places = new FarPlaces(level.getServer());
        }
        return places.ready() && places.want(level, from, this::inShape, Outside.over(kept(false), null))
                && places.want(toLevel, to, p -> inShape(p.subtract(offset)), Outside.over(kept(true), null));
    }

    private void letRoomsGo() {
        if (places != null) {
            places.release();
        }
    }

    void lookDone() {
        letRoomsGo();
        chunks.release();
        toChunks.release();
    }

    /** Hands {@code p} the copy and the base as it stands, position by position. */
    void compare(RollbackPreview p) {
        Capture now = Capture.take(toLevel, to);
        if (outside != null) {
            p.kept(kept(true), Outside.take(toLevel, to, q -> inShape(q.subtract(offset)), now, Outside.over(kept(true), null)));
            p.warnings.addAll(Outside.warnings(kept(true)));
        }
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int i = 0; i < (int) from.volume(); i++) {
            from.pos(i, at);
            if (inShape(at)) {
                BlockState s = now.state(i);
                p.block(origin.state(i), origin.blockEntity(i), s, now.blockEntity(i), !undo && s.is(landingBefore.state(i).getBlock()) && !RawBlocks.empty(s)
                        && !s.is(origin.state(i).getBlock()));
            }
        }
    }

    /** The copy of what the mods keep for the place the base goes to ({@code home}), or for the one it leaves; empty when there is none. */
    private CompoundTag kept(boolean home) {
        return outside == null ? new CompoundTag() : outside.getCompound(home != undo ? Outside.ORIGIN : Outside.LANDING);
    }

    /** FR-6: whether the copy holds what this mod's blocks keep elsewhere. */
    boolean covers(String mod) {
        return outside != null && RelocationHandlers.all().stream().anyMatch(h -> h.outsideMods().contains(mod));
    }

    /**
     * FR-6: a store (a disk) of the copy that is not in the two places now was taken by someone, or lies about as an item: the one that
     * comes back gets a store of its own with what the copy has, so the two never share one. The same new id each time it is run.
     */
    private void ownStores() throws IOException {
        if (outside == null) {
            return;
        }
        java.nio.file.Path now = Backups.dir(level.getServer(), id).resolve(undo ? Backups.REDO_OUTSIDE : Backups.UNDO_OUTSIDE);
        java.util.Set<java.util.UUID> here = Outside.stores(Backups.readNbt(now));
        java.util.Map<java.util.UUID, java.util.UUID> fresh = new java.util.HashMap<>();
        for (java.util.UUID u : Outside.stores(outside)) {
            if (!here.contains(u) && (!undo || putBackStores.contains(u))) { // else the rollback itself took it away: nobody has it
                fresh.put(u, java.util.UUID.nameUUIDFromBytes((id + " " + (undo ? journal.rollback.undoAt : journal.rollback.at) + " " + u)
                        .getBytes(java.nio.charset.StandardCharsets.UTF_8)));
            }
        }
        renamed.putAll(fresh);
        Outside.rename(outside, fresh);
        origin.blockEntities.values().forEach(t -> Outside.rename(t, fresh));
        landingBefore.blockEntities.values().forEach(t -> Outside.rename(t, fresh));
        Outside.rename(mobs, fresh);
    }

    int playersInBase() {
        return toLevel.getEntitiesOfClass(net.minecraft.server.level.ServerPlayer.class, to.aabb(), p -> inShape(p.blockPosition().subtract(offset))).size();
    }

    boolean isInPlace() {
        return inPlace;
    }

    int mobCount() {
        return mobs == null ? 0 : mobs.size();
    }

    /** Whether it is a full rollback, or the undo of one, rather than a plain restore. */
    boolean isRollback() {
        return rollback && !undo;
    }

    boolean isUndo() {
        return undo;
    }

    /**
     * For the exact-copy audit (Completion Plan RL-A2): once the chunks are in, {@code before} runs and then the whole restore in that
     * same tick, so records taken in {@code before} and in {@code onDone} compare exactly. Call it right after {@link #start}.
     */
    public Restorer allAtOnce(@Nullable Consumer<Restorer> before) {
        allAtOnce = true;
        beforeStart = before;
        return this;
    }

    /** For the exact-copy audit: {@code before} runs in the tick the restore starts its work, before it changes anything (budget kept). */
    public Restorer beforeStart(@Nullable Consumer<Restorer> before) {
        beforeStart = before;
        return this;
    }

    void tick() {
        if (phase == Phase.WAIT) {
            if (!chunks.ready() || !toChunks.ready() || !far.values().stream().allMatch(ChunkHold::ready) || rollback && !rooms()) {
                if (++waitTicks > BlockMover.MAX_WAIT_TICKS) {
                    BSPCore.LOGGER.error("BSP-Core relocation: the chunks for restoring {} did not load in {} ticks; nothing was changed", id, BlockMover.MAX_WAIT_TICKS);
                    giveUp("the chunks did not load");
                }
                return;
            }
            BlockMover.closeScreens(level, from, toLevel, to);
            if (rollback && !(undo ? journal.rollback.redoSaved : journal.rollback.undoSaved)) {
                String why = beginRollback();
                if (why != null) {
                    giveUp(why);
                    return;
                }
            }
            if (places != null) {
                places.boxes().forEach(b -> Freeze.hold(id, b)); // nobody works in a room between its copy and what is put back
            }
            phase = Phase.ORIGIN;
            if (beforeStart != null) {
                Consumer<Restorer> before = beforeStart;
                beforeStart = null;
                before.accept(this);
            }
            if (allAtOnce) {
                finishNow();
                return;
            }
        }
        try {
            step(budget);
        } catch (RuntimeException e) {
            BSPCore.LOGGER.error("BSP-Core relocation: restoring {} failed in {} at position {}", id, phase, cursor, e);
            fail(e);
        }
        if (finished()) {
            end();
        }
    }

    /** Test hook: the next restore throws as it reaches this phase (an error partway). */
    @Nullable
    public static Phase failAtForTest;

    private final java.util.Map<java.util.UUID, java.util.UUID> renamed = new java.util.HashMap<>();

    /** The contents that came back under a new id, as what has the old one may still be about (FR-6). */
    public java.util.Map<java.util.UUID, java.util.UUID> renamed() {
        return renamed;
    }

    private void step(int max) {
        if (failAtForTest != null && failAtForTest == phase) {
            failAtForTest = null;
            throw new IllegalStateException("test hook: the restore throws in " + phase);
        }
        switch (phase) {
            case ORIGIN -> origin(max);
            case ENTITIES -> {
                if (rollback && mobs != null) {
                    mobsBack();
                } else if (entitiesMoved) {
                    // RL-16 S14: only what the move carried comes back (a backup from before keeps the old way: everything there)
                    java.util.Set<java.util.UUID> ids = journal.entityIds == null ? null
                            : journal.entityIds.stream().map(java.util.UUID::fromString).collect(java.util.stream.Collectors.toSet());
                    if (ids != null && (wholesale || rollback)) {
                        for (java.util.UUID u : ids) { // a copy in each place after a crash: the landing's goes
                            net.minecraft.world.entity.Entity home = level.getEntity(u), away = toLevel.getEntity(u);
                            if (home != null && away != null && home != away) {
                                away.discard();
                            }
                        }
                    }
                    report.entities = BlockMover.moveEntities(toLevel, to, BlockPos.ZERO.subtract(offset), level,
                            mask == null ? null : p -> mask.test(p.subtract(offset)), null, ids == null ? null : e -> ids.contains(e.getUUID()), null);
                    if (ids != null && wholesale) {
                        report.entities += remake(ids);
                    }
                }
                if (entitiesMoved) { // FR-8
                    AwayLedger.get(level.getServer()).shift(to, p -> inShape(p.subtract(offset)), BlockPos.ZERO.subtract(offset), level, null);
                }
                if (undo) {
                    if (journal.rollback.undoClaims != null) {
                        PoiClaims.topUp(level, journal.rollback.undoClaims);
                    }
                } else if ((wholesale || mobs != null) && journal.poiClaims != null) {
                    // RL-A7c: a mob that went to the landing let go of its bed and workstation at home as it left; the claims the backup
                    // read come back now the mobs are home (topped up only: a claim never let go is not taken twice)
                    PoiClaims.topUp(level, journal.poiClaims);
                }
                cursor = 0;
                phase = Phase.LANDING;
            }
            case LANDING -> landing(max);
            case WAKE -> wake(max);
            default -> {
            }
        }
    }

    /** FR-3: the copies taken with the blocks; a backup from before has those taken as they left the old place. */
    private void readMobs() throws IOException {
        if (undo) {
            java.nio.file.Path dir = Backups.dir(level.getServer(), id);
            mobs = Backups.readNbt(dir.resolve(Backups.UNDO_ENTITIES)).getList("Entities", net.minecraft.nbt.Tag.TAG_COMPOUND);
            mobs.forEach(t -> ids((CompoundTag) t));
            for (String name : new String[] {Backups.MOBS, Backups.ENTITIES}) { // what the rollback made again goes, if it was dead by then
                if (java.nio.file.Files.exists(dir.resolve(name))) {
                    Backups.readNbt(dir.resolve(name)).getList("Entities", net.minecraft.nbt.Tag.TAG_COMPOUND).forEach(t -> ids((CompoundTag) t));
                    mobs.addAll(AwayLedger.get(level.getServer()).met(mobIds)); // FR-8: out of reach then, met since
                    return;
                }
            }
            return;
        }
        for (String name : new String[] {Backups.MOBS, Backups.ENTITIES}) {
            java.nio.file.Path p = Backups.dir(level.getServer(), id).resolve(name);
            if (java.nio.file.Files.exists(p)) {
                mobs = Backups.readNbt(p).getList("Entities", net.minecraft.nbt.Tag.TAG_COMPOUND);
                mobs.forEach(t -> ids((CompoundTag) t));
                return;
            }
        }
    }

    /** The world a copy of a mob was taken in: an undo puts each back where it stood, in the base or not. */
    private ServerLevel worldOf(CompoundTag tag) {
        net.minecraft.resources.ResourceLocation w = undo ? net.minecraft.resources.ResourceLocation.tryParse(tag.getString("bsp_core:world")) : null;
        ServerLevel in = w == null ? null : level.getServer().getLevel(ResourceKey.create(Registries.DIMENSION, w));
        return in == null ? level : in;
    }

    private void holdFar() {
        for (int k = 0; undo && mobs != null && k < mobs.size(); k++) {
            net.minecraft.nbt.ListTag pos = mobs.getCompound(k).getList("Pos", net.minecraft.nbt.Tag.TAG_DOUBLE);
            BlockPos p = BlockPos.containing(pos.getDouble(0), pos.getDouble(1), pos.getDouble(2));
            ServerLevel in = worldOf(mobs.getCompound(k));
            if (!from.contains(in.dimension(), p) && !to.contains(in.dimension(), p)) {
                far.computeIfAbsent(in, ChunkHold::new).add(new Box(in.dimension(), p, p));
            }
        }
    }

    private void ids(CompoundTag tag) {
        if (tag.hasUUID("UUID")) {
            mobIds.add(tag.getUUID("UUID"));
        }
        tag.getList("Passengers", net.minecraft.nbt.Tag.TAG_COMPOUND).forEach(t -> ids((CompoundTag) t));
    }

    /** FR-3: the living copies of the base's mobs, wherever in the loaded worlds they are now. */
    private List<net.minecraft.world.entity.Entity> alive() {
        List<net.minecraft.world.entity.Entity> out = new ArrayList<>();
        for (ServerLevel in : level.getServer().getAllLevels()) {
            for (java.util.UUID u : mobIds) {
                net.minecraft.world.entity.Entity e = in.getEntity(u);
                if (e != null && !(e instanceof net.minecraft.world.entity.player.Player)) {
                    out.add(e);
                }
            }
        }
        return out;
    }

    /** FR-3: what goes with blocks at either place now, and the base's mobs that are elsewhere. */
    private CompoundTag undoEntities() {
        CompoundTag t = BlockMover.copies(level, from, mask == null ? null : mask, null);
        net.minecraft.nbt.ListTag list = t.getList("Entities", net.minecraft.nbt.Tag.TAG_COMPOUND);
        java.util.function.Predicate<BlockPos> toShape = p -> inShape(p.subtract(offset));
        if (!inPlace) list.addAll(BlockMover.copies(toLevel, to, toShape, null).getList("Entities", net.minecraft.nbt.Tag.TAG_COMPOUND));
        java.util.Set<java.util.UUID> have = new java.util.HashSet<>();
        list.forEach(c -> have.add(((CompoundTag) c).getUUID("UUID")));
        for (net.minecraft.world.entity.Entity e : alive()) {
            if (!e.isPassenger() && have.add(e.getUUID())) {
                BlockMover.copy((ServerLevel) e.level(), e, null, list);
            }
        }
        return t;
    }

    /**
     * FR-3: the base's mobs, frames, carts and the like as the backup has them, the dead ones too; whoever is still alive makes way for
     * its copy. Players in the base come home to a safe spot and keep all they have. Everyone else at the landing stays there.
     */
    private void mobsBack() {
        java.util.function.Predicate<BlockPos> toShape = p -> inShape(p.subtract(offset));
        for (ServerPlayer p : List.copyOf(toLevel.players())) {
            if (to.contains(p.blockPosition()) && toShape.test(p.blockPosition())) {
                p.stopRiding();
                if (p.isSleeping()) {
                    p.stopSleeping();
                }
                putSafely(level, p, p.position().subtract(offset.getX(), offset.getY(), offset.getZ()));
                report.entities++;
            }
        }
        AwayLedger away = AwayLedger.get(level.getServer());
        List<net.minecraft.world.entity.Entity> alive = alive();
        java.util.Set<java.util.UUID> met = new java.util.HashSet<>();
        alive.forEach(e -> met.add(e.getUUID()));
        for (net.minecraft.world.entity.Entity e : alive) {
            e.stopRiding();
            e.ejectPassengers();
            // not destroyed: a chest cart spills nothing, nothing counts it as a death
            e.remove(net.minecraft.world.entity.Entity.RemovalReason.CHANGED_DIMENSION);
        }
        for (int k = 0; k < mobs.size(); k++) {
            CompoundTag tag = mobs.getCompound(k).copy();
            ServerLevel in = worldOf(tag);
            tag.remove("bsp_core:world");
            net.minecraft.world.entity.Entity e = net.minecraft.world.entity.EntityType.loadEntityRecursive(tag, in, x -> x);
            if (e != null && !undo) {
                away.madeAgain(e, id + " " + journal.rollback.at, met);
            }
            if (e != null && in.tryAddFreshEntityWithPassengers(e)) {
                report.entities++;
            } else {
                BSPCore.LOGGER.error("BSP-Core relocation: rolling back {}: {} could not be put back; its data: {}", id, tag.getString("id"), tag);
                handlerErrors = new ArrayList<>(handlerErrors);
                handlerErrors.add("the " + tag.getString("id") + " could not be put back");
            }
        }
        if (!undo && !inPlace && journal.entityIds != null) { // carried, but not in the base yet as it was read (it walked in): home as it is
            java.util.Set<String> carried = new java.util.HashSet<>(journal.entityIds);
            report.entities += BlockMover.moveEntities(toLevel, to, BlockPos.ZERO.subtract(offset), level, toShape, null,
                    e -> !(e instanceof ServerPlayer) && !mobIds.contains(e.getUUID()) && carried.contains(e.getUUID().toString()), null);
        }
        if (undo) { // the knots a rollback took home (FR-7): the game saves none, each leashed mob ties itself another where it is
            toLevel.getEntitiesOfClass(net.minecraft.world.entity.decoration.LeashFenceKnotEntity.class, to.aabb().inflate(1),
                    e -> to.contains(e.getPos()) && toShape.test(e.getPos())).forEach(net.minecraft.world.entity.Entity::discard);
        }
        // whoever stood at the old place is not left inside a wall; whoever stays at the landing does not fall to their death
        for (net.minecraft.world.entity.LivingEntity e : level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, from.aabb())) {
            if (!mobIds.contains(e.getUUID()) && !e.isSpectator() && !e.isPassenger() && !level.noCollision(e, e.getBoundingBox())) {
                putSafely(level, e, e.position());
            }
        }
        if (!inPlace) {
            toLevel.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, to.aabb().inflate(1, 3, 1)).forEach(BlockMover::leaveBehind);
        }
    }

    /** Puts {@code e} at {@code want} in {@code level}, or at the nearest spot with room, ground under it and no lava. */
    static void putSafely(ServerLevel level, net.minecraft.world.entity.LivingEntity e, net.minecraft.world.phys.Vec3 want) {
        net.minecraft.world.phys.Vec3 spot = want;
        if (!e.isSpectator() && !safe(level, e, want)) {
            BlockPos c = BlockPos.containing(want);
            spot = BlockPos.betweenClosedStream(c.offset(-8, -8, -8), c.offset(8, 8, 8)).map(BlockPos::immutable)
                    .sorted(java.util.Comparator.comparingDouble(p -> p.distToCenterSqr(want))).map(net.minecraft.world.phys.Vec3::atBottomCenterOf)
                    .filter(v -> safe(level, e, v)).findFirst()
                    .orElseGet(() -> net.minecraft.world.phys.Vec3.atBottomCenterOf(level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, c)));
        }
        if (e instanceof ServerPlayer p) {
            p.teleportTo(level, spot.x, spot.y, spot.z, p.getYRot(), p.getXRot());
        } else {
            e.teleportTo(spot.x, spot.y, spot.z);
        }
        e.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
        e.resetFallDistance();
    }

    private static boolean safe(ServerLevel level, net.minecraft.world.entity.LivingEntity e, net.minecraft.world.phys.Vec3 at) {
        net.minecraft.world.phys.AABB box = e.getDimensions(e.getPose()).makeBoundingBox(at);
        return at.y > level.getMinBuildHeight() && level.noCollision(e, box)
                && level.getBlockStates(box).noneMatch(s -> s.getFluidState().is(net.minecraft.tags.FluidTags.LAVA) || s.is(net.minecraft.tags.BlockTags.FIRE))
                && !level.noCollision(e, box.expandTowards(0, -2, 0));
    }

    /** RL-16 S11: makes again, from the backup's copies, the carried entities found in neither place (lost to a hard crash). */
    private int remake(java.util.Set<java.util.UUID> ids) {
        CompoundTag file;
        try {
            java.nio.file.Path p = Backups.dir(level.getServer(), id).resolve(Backups.ENTITIES);
            if (!java.nio.file.Files.exists(p)) {
                return 0;
            }
            file = Backups.readNbt(p);
        } catch (java.io.IOException e) {
            BSPCore.LOGGER.error("BSP-Core relocation: the entities of {} could not be read from its backup: {}", id, e.toString());
            return 0;
        }
        int n = 0;
        net.minecraft.nbt.ListTag tags = file.getList("Entities", net.minecraft.nbt.Tag.TAG_COMPOUND);
        for (int k = 0; k < tags.size(); k++) {
            CompoundTag t = tags.getCompound(k);
            if (!t.hasUUID("UUID") || level.getEntity(t.getUUID("UUID")) != null || toLevel.getEntity(t.getUUID("UUID")) != null) {
                continue;
            }
            if (journal.destroyedIds != null && journal.destroyedIds.contains(t.getUUID("UUID").toString())) {
                continue; // RL-A9d: killed or removed while the places were held, not lost to a crash
            }
            net.minecraft.world.entity.Entity e = net.minecraft.world.entity.EntityType.loadEntityRecursive(t, level, x -> x);
            if (e != null && level.tryAddFreshEntityWithPassengers(e)) {
                n++;
            }
        }
        return n;
    }

    /** Runs the rest at once (server stopping). */
    void finishNow() {
        if (phase == Phase.WAIT) {
            phase = Phase.FAILED; // nothing changed; the journal still says RESTORING, so it is frozen again at start-up
            end();
            return;
        }
        while (!finished()) {
            try {
                step(Integer.MAX_VALUE);
            } catch (RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core relocation: finishing the restore of {} failed in {}", id, phase, e);
                fail(e);
            }
        }
        end();
    }

    private void fail(Throwable e) {
        if (!eventsQueued && !landingEvents.isEmpty()) {
            // RL-A9e (review A2.8): the landing's queued block events were taken out of the queue as the restore read the landing:
            // they go back there, so a restore run again (or none) loses none
            BlockEvents.put(toLevel, landingEvents, BlockPos.ZERO);
            eventsQueued = true;
        }
        phase = Phase.FAILED;
        journal.error = String.valueOf(e);
        Backups.writeJournalOrLog(level.getServer(), journal);
    }

    /**
     * RL-A9e (review A2.9): a restore that changed nothing yet (still waiting for its chunks) gives up: the journal goes back to where it
     * was (a finished move is no longer held for good, a stopped one still waits for its restore), the chunks are let go.
     */
    private void giveUp(String why) {
        gaveUp = why;
        if (rollback) {
            if (undo) { // it changed nothing: the move is a rolled back one still
                journal.rollback.undoing = false;
            } else { // or a finished one
                journal.rollback = null;
            }
            for (String name : undo ? new String[] {Backups.REDO_ORIGIN, Backups.REDO_LANDING, Backups.REDO_ENTITIES, Backups.REDO_OUTSIDE}
                    : new String[] {Backups.UNDO_ORIGIN, Backups.UNDO_LANDING, Backups.UNDO_ENTITIES, Backups.UNDO_OUTSIDE}) {
                try {
                    java.nio.file.Files.deleteIfExists(Backups.dir(level.getServer(), id).resolve(name));
                } catch (IOException e) {
                    BSPCore.LOGGER.warn("BSP-Core relocation: {} of {} could not be deleted: {}", name, id, e.toString());
                }
            }
        }
        journal.step(stateBefore, "the restore did not start: " + why);
        Backups.writeJournalOrLog(level.getServer(), journal);
        phase = Phase.FAILED;
        letRoomsGo();
        chunks.release();
        toChunks.release();
        far.values().forEach(ChunkHold::release);
        if (!stateBefore.unfinished()) {
            Freeze.release(id);
        }
        RUNNING.remove(this);
        BSPCore.LOGGER.warn("BSP-Core relocation: the restore of {} did not start ({}); its backup is kept", id, why);
        if (onDone != null) {
            onDone.accept(this);
        }
    }

    /** Cancels the restore of {@code id} if it has changed nothing yet (it waits for its chunks); returns whether it did. */
    public static boolean cancelWaiting(String id) {
        Restorer r = runningId(id);
        if (r == null || r.phase != Phase.WAIT) {
            return false;
        }
        r.giveUp("cancelled");
        return true;
    }

    private void end() {
        letRoomsGo();
        chunks.release();
        toChunks.release();
        far.values().forEach(ChunkHold::release);
        if (phase == Phase.DONE) {
            Freeze.release(id);
        }
        RUNNING.remove(this);
        BSPCore.LOGGER.info("BSP-Core relocation: {} {}: {} put back from the backup, {} moved back from the landing, {} entities, {} landing"
                        + " positions given back, {} kept as they are", (phase == Phase.DONE ? undo ? "undone the rollback of" : rollback ? "rolled back" : "restored"
                        : undo ? "FAILED undoing the rollback of" : rollback ? "FAILED rolling back" : "FAILED restoring") + " (by " + report.who + ")", id, report.putBack,
                report.movedBack, report.entities, report.landingCleared, report.kept);
        if (onDone != null) {
            onDone.accept(this);
        }
    }

    /** A totem that is not the base's is never taken away with the blocks round it: why it can't go on, or null. */
    @Nullable
    String foreignTotems() {
        inTheWay.clear();
        com.mrgregles.bsp_core.data.TotemLedger.get(level.getServer()).allPlaced().forEach((owner, all) -> {
            for (net.minecraft.core.GlobalPos p : all) {
                BlockPos home = p.pos().subtract(offset);
                boolean atOld = !inPlace && p.dimension().equals(from.dimension()) && from.contains(p.pos()) && inShape(p.pos());
                boolean another = p.dimension().equals(to.dimension()) && to.contains(p.pos()) && inShape(home) && !owner.equals(totemOwner(index(home)));
                if (atOld || another) {
                    inTheWay.add(p.pos());
                }
            }
        });
        if (!inTheWay.isEmpty()) {
            return "a Shatter Totem that did not go with the base stands in the way: " + places();
        }
        return null;
    }

    /** What was built where the base goes since it left. */
    List<BlockPos> builtSince() {
        List<BlockPos> built = new ArrayList<>();
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int i = 0; i < (int) from.volume(); i++) {
            from.pos(i, at);
            if (inShape(at) && !open(level.getBlockState(at)) && !(inPlace && level.getBlockState(at).is(origin.state(i).getBlock())) && (ground == null || !level.getBlockState(at).is(ground.state(i).getBlock()))) {
                built.add(at.immutable());
            }
        }
        return built;
    }
    /**
     * FR-2: looks at both places, saves them as they are now and takes away what was built at the old place, all in one tick. Returns why
     * the rollback can't go on, with nothing changed, or null.
     */
    @Nullable
    private String beginRollback() {
        MinecraftServer server = level.getServer();
        String way = foreignTotems();
        if (way != null) {
            return way;
        }
        List<BlockPos> built = builtSince();
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        if (!built.isEmpty() && !(undo ? journal.rollback.undoReplace : journal.rollback.replace)) {
            inTheWay.addAll(built.subList(0, Math.min(KEPT_LISTED, built.size())));
            return built.size() + " blocks were " + (inPlace ? "put in the base" : "built at the " + (undo ? "landing" : "old place")) + " since: " + places();
        }
        try {
            java.nio.file.Path dir = Backups.dir(server, id);
            Consumer<java.nio.file.Path> spoil = BlockMover.SPOIL_FOR_TEST.remove("rollback " + id);
            Capture mine = Capture.take(level, from), other = Capture.take(toLevel, to);
            // both by the move's own old place and landing, whichever way round this one goes
            Backups.writeNbt(dir.resolve(undo ? Backups.REDO_ORIGIN : Backups.UNDO_ORIGIN), Backups.encode(undo ? other : mine), spoil);
            Backups.writeNbt(dir.resolve(undo ? Backups.REDO_LANDING : Backups.UNDO_LANDING), Backups.encode(undo ? mine : other), spoil);
            CompoundTag entities = undoEntities();
            Backups.writeNbt(dir.resolve(undo ? Backups.REDO_ENTITIES : Backups.UNDO_ENTITIES), entities, spoil);
            CompoundTag old = Outside.take(level, from, this::inShape, mine, Outside.over(kept(false), null));
            CompoundTag base = Outside.take(toLevel, to, p -> inShape(p.subtract(offset)), other, Outside.over(kept(true), entities));
            Backups.writeNbt(dir.resolve(undo ? Backups.REDO_OUTSIDE : Backups.UNDO_OUTSIDE), undo ? Outside.both(base, old) : Outside.both(old, base), spoil);
            if (undo) {
                journal.rollback.redoSaved = true;
            } else {
                journal.rollback.undoClaims = PoiClaims.encode(PoiClaims.read(toLevel, to, p -> inShape(p.subtract(offset))));
                journal.rollback.undoSaved = true;
                journal.rollback.paidVaults = new ArrayList<>(); // on disk before any is paid
                for (BlockPos p : built) {
                    payout(level, p, 0, from.index(p.getX(), p.getY(), p.getZ()));
                }
                for (int i = 0; i < (int) to.volume(); i++) {
                    to.pos(i, at);
                    if (inShape(at.subtract(offset)) && added(i, toLevel.getBlockState(at))) {
                        payout(toLevel, at, 1, i);
                    }
                }
            }
            Backups.writeJournal(server, journal);
            Backups.force(dir.resolve(Backups.JOURNAL));
        } catch (IOException | RuntimeException e) {
            BSPCore.LOGGER.error("BSP-Core relocation: the undo copy for rolling back {} could not be written and checked; nothing was changed", id, e);
            return "both places could not be saved as they are now (see the server log)";
        }
        built.forEach(p -> takeAway(level, p));
        return null;
    }

    private String places() {
        StringBuilder b = new StringBuilder();
        for (int k = 0; k < inTheWay.size() && k < 8; k++) {
            b.append(k > 0 ? "; " : "").append(inTheWay.get(k).toShortString());
        }
        return b.append(inTheWay.size() > 8 ? "; ..." : "").toString();
    }

    private boolean inShape(BlockPos home) {
        return mask == null || mask.test(home);
    }

    private int index(BlockPos home) {
        return from.index(home.getX(), home.getY(), home.getZ());
    }

    /** Whose totem the backup has at position {@code i}: null when there is none, or it has no owner. */
    @Nullable
    private java.util.UUID totemOwner(int i) {
        CompoundTag tag = origin.blockEntity(i);
        return tag != null && totem(origin.state(i)) && BlockEntity.loadStatic(BlockPos.ZERO, origin.state(i), tag)
                instanceof com.mrgregles.bsp_core.totem.ShatterTotemBlockEntity t ? t.getOwner().map(com.mrgregles.bsp_core.totem.TotemOwner::uuid).orElse(null) : null;
    }

    private static boolean totem(BlockState s) {
        return com.mrgregles.bsp_core.api.BspTotems.isTotem(s);
    }

    /** While a block is taken away for a rollback: what it would drop is in the undo copy, so nothing is spawned. */
    private static boolean takingAway;

    /** Notes a vault about to be taken away: its owner is given the coins, so an undo must not bring them back too. */
    private void payout(ServerLevel in, BlockPos pos, int landing, int index) {
        if (in.getBlockEntity(pos) instanceof com.mrgregles.bsp_core.vault.CoinVaultBlockEntity vault && vault.getOwner() != null) {
            journal.rollback.paidVaults.add(new int[] {landing, index});
        }
    }

    /** Whether {@code now}, at position {@code i} of {@link #to}, was put there since. */
    private boolean added(int i, BlockState now) {
        return !RawBlocks.empty(now) && !now.is(origin.state(i).getBlock()) && !now.is(landingBefore.state(i).getBlock());
    }

    /**
     * Takes away a block that is not the base's. One of BSP-Core's own goes the way a broken one does, so its records go too. Another
     * mod's is only lifted out: its own clean-up could delete storage the base's block still uses.
     */
    static void takeAway(ServerLevel in, BlockPos pos) {
        BlockState s = in.getBlockState(pos);
        ResourceKey<Block> key = s.getBlockHolder().unwrapKey().orElse(null);
        if (key != null && key.location().getNamespace().equals(BSPCore.MODID)) {
            takingAway = true;
            try {
                in.setBlock(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(),
                        Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
            } finally {
                takingAway = false;
            }
        } else {
            RawBlocks.set(in, RawBlocks.chunk(in, pos), pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
        }
    }

    @SubscribeEvent
    public static void onJoin(net.minecraftforge.event.entity.EntityJoinLevelEvent event) {
        if (takingAway && (event.getEntity() instanceof net.minecraft.world.entity.item.ItemEntity
                || event.getEntity() instanceof net.minecraft.world.entity.ExperienceOrb)) {
            event.setCanceled(true);
        }
    }

    /** FR-2: one position of the old place, from the backup alone. */
    private void rollBack(int i, BlockPos here, BlockPos there, BlockState b) {
        boolean stood = !inPlace || holds(here, b);
        if (!inPlace) {
            landingReset.add(i); // after the entities came home, as for a stopped move
        }
        if (totem(b)) {
            var ledger = com.mrgregles.bsp_core.data.TotemLedger.get(level.getServer());
            if (ledger.ownerAt(net.minecraft.core.GlobalPos.of(level.dimension(), here)) != null && holds(here, b)) {
                restored.set(i); // home already: this rollback stopped after its records came home
                return;
            }
            boolean failed = !undo && journal.failedBlockEntities != null && journal.failedBlockEntities.contains(i);
            if (holds(toLevel, there, b) && !failed) { // as it stands now: its upgrades and its records belong together
                put(here, toLevel.getBlockState(there), toLevel.getBlockEntity(there).saveWithFullMetadata(), back);
                fromLanding.set(i);
                report.movedBack++;
                home.add(there.asLong());
                restored.set(i);
                return;
            }
            if (ledger.ownerAt(net.minecraft.core.GlobalPos.of(toLevel.dimension(), there)) == null) {
                keep(here); // taken since: its owner or a thief has it, and there is only ever one
                return;
            }
        }
        CompoundTag data = origin.blockEntity(i);
        if (b.is(com.mrgregles.bsp_core.registry.ModBlocks.TOTEM_FORGE.get()) && data != null) {
            BlockEntity now = toLevel.getBlockEntity(there);
            if (now instanceof com.mrgregles.bsp_core.machine.TotemForgeBlockEntity forge) {
                boolean failed = !undo && journal.failedBlockEntities != null && journal.failedBlockEntities.contains(i);
                if (!failed && (data.hasUUID("Pourer") || forge.pourer() != null)) { // as it stands now, like a totem: there is only one in it
                    CompoundTag stands = forge.saveWithFullMetadata();
                    stands.putBoolean("Formed", data.getBoolean("Formed")); // its frame is as in the copy again, though it was broken since
                    put(here, b, stands, back);
                    fromLanding.set(i);
                    report.movedBack++;
                    home.add(there.asLong());
                    restored.set(i);
                    return;
                }
            } else if (level.getBlockEntity(here) instanceof com.mrgregles.bsp_core.machine.TotemForgeBlockEntity) {
                restored.set(i); // home already: this rollback stopped after the landing was given back
                return;
            } else if (base == null || base.state(i).is(b.getBlock())) { // broken since (one an earlier rollback took away has its totem still)
                data = pourOrNone(b, data, there);
            }
        }
        if (data != null && b.hasBlockEntity()) {
            boolean failed = !undo && journal.failedBlockEntities != null && journal.failedBlockEntities.contains(i);
            if (holds(toLevel, there, b)) {
                CompoundTag now = toLevel.getBlockEntity(there).saveWithFullMetadata();
                if (!failed && (Outside.shared(data) || Outside.shared(now))) { // as it stands now: what is in it is not the base's alone
                    put(here, toLevel.getBlockState(there), now, back);
                    fromLanding.set(i);
                    report.movedBack++;
                    home.add(there.asLong());
                    restored.set(i);
                    return;
                }
            } else if (!(undo ? journal.rollback.undoReplace : journal.rollback.replace) && holds(here, b)
                    && (Outside.shared(data) || Outside.shared(level.getBlockEntity(here).saveWithFullMetadata()))) {
                restored.set(i); // home already: nothing stood here as it began, so this rollback put it here before it stopped
                return;
            }
        }
        BlockState now = inPlace ? level.getBlockState(here) : b;
        if (!now.is(b.getBlock()) && now.getBlock().builtInRegistryHolder().key().location().getNamespace().equals(BSPCore.MODID)) {
            takeAway(level, here); // undone at home: a block the rollback put here leaves our lists again
        }
        put(here, b, data, null);
        report.putBack++;
        restored.set(i);
        if (totem(b) || stood && !RawBlocks.empty(b) && toLevel.getBlockState(there).is(b.getBlock())) {
            home.add(there.asLong()); // still the base's own there: its records come home; those of a block put there since do not
        }
    }

    /** FR-2: nothing waiting at either place goes on: the backup's scheduled ticks and events take their place. */
    private void dropWaiting(ServerLevel in, List<Capture.Tick<Block>> blocks, List<Capture.Tick<Fluid>> fluids, java.util.function.Predicate<BlockPos> shape) {
        for (Capture.Tick<Block> t : blocks) {
            if (shape.test(t.pos())) {
                in.getBlockTicks().clearArea(new net.minecraft.world.level.levelgen.structure.BoundingBox(t.pos()));
                Capture.toBeSaved(in, t.pos());
            }
        }
        for (Capture.Tick<Fluid> t : fluids) {
            if (shape.test(t.pos())) {
                in.getFluidTicks().clearArea(new net.minecraft.world.level.levelgen.structure.BoundingBox(t.pos()));
                Capture.toBeSaved(in, t.pos());
            }
        }
        blocks.clear();
        fluids.clear();
    }

    private static boolean free(BlockState s) {
        return RawBlocks.empty(s) || s.canBeReplaced() && !s.hasBlockEntity();
    }

    /** Whether the base's block may come home here without asking: nothing was built in the way. */
    private static boolean open(BlockState s) {
        return free(s) || fellIn(s);
    }

    /** Sand or gravel, which falls into the hole a base leaves: ground, so it is replaced without asking (a rollback has it in the undo copy). */
    private static boolean fellIn(BlockState s) {
        return s.getBlock() instanceof net.minecraft.world.level.block.Fallable && !s.hasBlockEntity()
                && (s.is(net.minecraftforge.common.Tags.Blocks.SAND) || s.is(net.minecraftforge.common.Tags.Blocks.GRAVEL));
    }

    /**
     * Whether {@code pos} holds the block of {@code state}, with its block entity if it has one. Its state may differ: a cable that
     * joined its network, a fence that joined a neighbour, a door someone opened is still the block that moved.
     */
    private boolean holds(BlockPos pos, BlockState state) {
        return holds(level, pos, state);
    }

    private static boolean holds(ServerLevel in, BlockPos pos, BlockState state) {
        // RL-16 S12: look for the block entity without making one (getBlockEntity would make an empty one and count it)
        return in.getBlockState(pos).is(state.getBlock()) && (!state.hasBlockEntity()
                || in.getChunkAt(pos).getBlockEntity(pos, net.minecraft.world.level.chunk.LevelChunk.EntityCreationType.CHECK) != null);
    }

    private void keep(BlockPos pos) {
        report.kept++;
        if (report.keptAt.size() < KEPT_LISTED) {
            report.keptAt.add(RelocationJournal.xyz(pos));
        }
    }

    private void origin(int max) {
        if (landingBlockTicks == null) {
            landingBlockTicks = new java.util.ArrayList<>();
            landingFluidTicks = new java.util.ArrayList<>();
            Capture.ticksIn(toLevel, to, landingBlockTicks, landingFluidTicks);
            java.util.function.Predicate<BlockPos> toShape = mask == null ? null : p -> mask.test(p.subtract(offset));
            landingClaims = PoiClaims.read(toLevel, to, toShape);
            landingEvents = BlockEvents.take(toLevel, to, p -> toShape == null || toShape.test(p));
            if (rollback) {
                try {
                    ownStores();
                } catch (IOException e) {
                    throw new java.io.UncheckedIOException("the stores kept with the undo copy could not be read", e);
                }
                landingEvents = List.of();
                dropWaiting(toLevel, landingBlockTicks, landingFluidTicks, p -> inShape(p.subtract(offset)));
                BlockEvents.take(level, from, this::inShape);
                List<Capture.Tick<Block>> blocksHome = new ArrayList<>();
                List<Capture.Tick<Fluid>> fluidsHome = new ArrayList<>();
                Capture.ticksIn(level, from, blocksHome, fluidsHome);
                dropWaiting(level, blocksHome, fluidsHome, this::inShape);
            }
        }
        int volume = (int) from.volume();
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        int n = 0;
        while (n < max && cursor < volume) {
            int i = cursor++;
            n++;
            from.pos(i, at);
            if (mask != null && !mask.test(at)) {
                continue; // outside the region: it never moved
            }
            BlockPos here = at.immutable();
            BlockPos there = here.offset(offset);
            BlockState b = origin.state(i);
            BlockState lb = landingBefore.state(i);
            if (rollback) {
                rollBack(i, here, there, b);
                continue;
            }
            if (wholesale) {
                // RL-A7b: the landing is given back after the entities came home (LANDING): given back now, whatever stands on the
                // base at the landing (a mob, a player, an armour stand) would fall as its floor went, and come home lower, inside a block
                landingReset.add(i);
                CompoundTag data = origin.blockEntity(i);
                Shift rewrite = null;
                if (b.hasBlockEntity() && holds(toLevel, there, b)) {
                    // RL-A9d (review A1.3, A2.2): the landing still holds its copy: it comes home as it stands there now, not from the
                    // backup, so what a pipe or a machine took out of it (or put in) while the places waited is not made twice (or lost)
                    BlockEntity atLanding = toLevel.getBlockEntity(there);
                    if (atLanding != null) {
                        data = atLanding.saveWithFullMetadata();
                        rewrite = back;
                    }
                }
                put(here, b, data, rewrite);
                report.putBack++;
                home.add(there.asLong());
                restored.set(i);
                continue;
            }
            BlockState l = toLevel.getBlockState(there);
            if (RawBlocks.empty(b)) {
                if (placedAll && !RawBlocks.empty(l) && l != lb && open(level.getBlockState(here))) {
                    // RL-A3: after a finished move the region at the landing is the base: what stands there now comes home
                    bringHome(i, here, there, l, lb);
                    restored.set(i);
                    continue;
                }
                // the move only wrote air at the landing: give back what stood there (grass, snow)
                if (RawBlocks.empty(l) && !RawBlocks.empty(lb)) {
                    landingReset.add(i);
                }
                continue;
            }
            boolean landingHolds = holds(toLevel, there, b);
            if (holds(here, b)) {
                if (landingHolds && b.hasBlockEntity()) {
                    keep(there); // someone put this block entity at the old place since: both stay
                    continue;
                } else if (landingHolds && l != lb) {
                    landingReset.add(i); // a copy: the old place still has the block
                }
                home.add(there.asLong()); // never moved, or moved back by an earlier run that stopped
                continue;
            }
            if (!open(level.getBlockState(here))) {
                keep(here); // built over since the move: the base's block stays at the landing, if it is there
                continue;
            }
            // RL-A9e (review A2.4): from the backup even if something has since made an empty block entity there (a lookup does)
            if (b.hasBlockEntity() && journal.failedBlockEntities != null && journal.failedBlockEntities.contains(i)
                    && toLevel.getBlockState(there).is(b.getBlock())) {
                // RL-16 S12: its block entity never loaded at the landing: the block comes home with the backup's data
                put(toLevel, there, lb, landingBefore.blockEntity(i), null);
                givenBack.set(i);
                put(here, b, origin.blockEntity(i), null);
                report.movedBack++;
                home.add(there.asLong());
                restored.set(i);
                continue;
            }
            if (landingHolds) {
                CompoundTag data = null;
                if (b.hasBlockEntity()) {
                    BlockEntity be = toLevel.getBlockEntity(there);
                    data = be == null ? null : be.saveWithFullMetadata();
                    // out of the landing in the same step, so it is never in two places
                    put(toLevel, there, lb, landingBefore.blockEntity(i), null);
                givenBack.set(i);
                } else if (l != lb) {
                    landingReset.add(i);
                }
                put(here, l, data, back); // as it stands at the landing
                fromLanding.set(i);
                report.movedBack++;
                home.add(there.asLong());
            } else if (l == lb && !placedAll) {
                put(here, b, origin.blockEntity(i), null); // the move never built it at the landing
                report.putBack++;
            } else if (placedAll && !RawBlocks.empty(l) && l != lb) {
                // RL-A3: changed since the move (a piston pushed, a sapling grew): it comes home as it stands, as the move took it
                bringHome(i, here, there, l, lb);
            } else {
                keep(there); // the landing's copy was taken since it was built
                continue;
            }
            restored.set(i);
        }
        if (cursor >= volume) {
            // what the mods keep by position goes home with the blocks: from the landing when the move's handlers had moved it there,
            // else the old place's entries never left and any the landing's block entities made as they loaded are dropped
            Shift backHome = new Shift(to, BlockPos.ZERO.subtract(offset), home::contains, placedAll, !undo, level.dimension());
            java.util.Map<BlockPos, Integer> claimsHome = new java.util.LinkedHashMap<>();
            landingClaims.forEach((p, taken) -> {
                BlockPos h = p.subtract(offset);
                if (from.contains(h) && (rollback ? home.contains(p.asLong()) : fromLanding.get(from.index(h.getX(), h.getY(), h.getZ())))) {
                    claimsHome.put(p, taken);
                }
            });
            if (mobs == null) { // else the claims come back as the backup has them, with the mobs
                PoiClaims.apply(level, claimsHome, p -> p.subtract(offset)); // RL-A3 G3
            }
            if (inPlace) {
                // FR-9: spawn points name the base's own place already
            } else if (rollback) {
                // FR-3: also to a bed or anchor that was broken at the landing: it stands at home again
                java.util.List<String> before = undo ? journal.spawns : journal.spawnsBack;
                java.util.List<String> went = new ArrayList<>(SpawnPoints.moved(level.getServer(), new Shift(to, BlockPos.ZERO.subtract(offset), l -> {
                    BlockPos h = BlockPos.of(l).subtract(offset);
                    // undone (FR-7): to a bed the raid had broken too; its copy at home goes
                    return from.contains(h) && inShape(h) && (SpawnPoints.spawnBlock(origin.state(index(h)))
                            || undo && SpawnPoints.spawnBlock(toLevel.getBlockState(BlockPos.of(l))));
                }, placedAll, !undo, level.dimension())));
                if (before != null) { // an earlier run of this rollback that stopped; or whose went with the jump
                    before.stream().filter(u -> !went.contains(u)).forEach(went::add);
                }
                if (undo) {
                    journal.spawns = went;
                    journal.spawnsBack = null;
                } else {
                    journal.spawnsBack = went;
                }
            } else {
                journal.spawnsBack = SpawnPoints.moved(level.getServer(), backHome); // RL-A3 G4
            }
            List<String> errors = inPlace ? new ArrayList<>() : new ArrayList<>(RelocationHandlers.moved(toLevel, backHome)); // in place: the records are home
            if (rollback && outside != null) {
                errors.addAll(Outside.back(level, from, this::inShape, kept(true),
                        new Shift(to, BlockPos.ZERO.subtract(offset), l -> !home.contains(l) && inShape(BlockPos.of(l).subtract(offset)), placedAll, !undo, level.dimension())));
            }
            if (rollback) {
                errors.addAll(RelocationHandlers.tidy(level, from, this::inShape));
            }
            if (wholesale && !placedAll && journal.handlerNotes != null) {
                // RL-A7e: stopped before its landing was built, the move's handlers never gave what they noted as the blocks were lifted
                // (a loader's chunk tickets, a network's start) to anything: it goes back to the blocks at home
                errors.addAll(RelocationHandlers.restoreNotes(level, from, journal.handlerNotes));
            }
            if (rollback) {
                // a block broken at the landing lost its row in our own lists, and one emptied there is listed with what it held
                for (int i = 0; i < volume; i++) {
                    if (restored.get(i) && !fromLanding.get(i) && origin.blockEntity(i) != null) {
                        try {
                            BlockPos p = from.pos(i, at).immutable();
                            com.mrgregles.bsp_core.relocation.compat.BspCoreHandler.listAgain(level, p);
                            if (("core " + (undo ? p.offset(offset) : p).toShortString()).equals(journal.who)
                                    && level.getBlockEntity(p) instanceof com.mrgregles.bsp_core.relocation.machine.RelocationCoreBlockEntity core) {
                                if (!undo) {
                                    com.mrgregles.bsp_core.relocation.run.RelocationOwners.endCooldown(level.getServer(), core, to); // FR-3
                                } else if (core.cooldownUntil > level.getServer().overworld().getGameTime()) {
                                    com.mrgregles.bsp_core.relocation.run.RelocationOwners.startCooldown(level.getServer(), core, core.cooldownUntil, from);
                                }
                            }
                        } catch (RuntimeException e) {
                            BSPCore.LOGGER.error("BSP-Core relocation: rolling back {}: the block at {} is not in its list", id, at.toShortString(), e);
                            errors.add("listing " + at.toShortString() + ": " + e);
                        }
                    }
                }
            }
            errors.addAll(0, handlerErrors);
            handlerErrors = errors;
            noteErrors();
            cursor = 0;
            phase = Phase.ENTITIES;
        }
    }

    /** Brings what stands at {@code there} home to {@code here} as it stands, and gives the landing back what stood there before. */
    private void bringHome(int i, BlockPos here, BlockPos there, BlockState l, BlockState lb) {
        CompoundTag data = null;
        if (l.hasBlockEntity()) {
            BlockEntity be = toLevel.getBlockEntity(there);
            data = be == null ? null : be.saveWithFullMetadata();
        }
        put(toLevel, there, lb, landingBefore.blockEntity(i), null);
                givenBack.set(i); // out of the landing in the same step, so it is never in two places
        put(here, l, data, back);
        fromLanding.set(i);
        report.movedBack++;
        home.add(there.asLong());
    }

    private int noted;

    /** Writes the errors since the last call into the move's record. */
    private void noteErrors() {
        handlerErrors = RelocationHandlers.heard(handlerErrors);
        if (handlerErrors.size() > noted) {
            journal.step(RelocationJournal.State.RESTORING, RelocationJournal.ERRORS + String.join("; ", handlerErrors.subList(noted, handlerErrors.size())));
            Backups.writeJournalOrLog(level.getServer(), journal);
            noted = handlerErrors.size();
        }
    }

    private void landing(int max) {
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        int n = 0;
        while (n < max && cursor < landingReset.size()) {
            int i = landingReset.getInt(cursor++);
            n++;
            to.pos(i, at);
            if (rollback) {
                BlockState now = toLevel.getBlockState(at);
                if (added(i, now)) {
                    takeAway(toLevel, at.immutable()); // put there since
                }
            }
            put(toLevel, at.immutable(), landingBefore.state(i), landingBefore.blockEntity(i), null);
            if (undo && landingBefore.blockEntity(i) != null) { // a build the rollback replaced stands again
                com.mrgregles.bsp_core.relocation.compat.BspCoreHandler.listAgain(toLevel, at.immutable());
            }
            givenBack.set(i);
            report.landingCleared++;
        }
        if (cursor >= landingReset.size()) {
            if (rollback && !inPlace) {
                java.util.function.Predicate<BlockPos> there = p -> inShape(p.subtract(offset));
                List<String> errors = outside == null ? new ArrayList<>() : new ArrayList<>(Outside.back(toLevel, to, there, kept(false), null));
                errors.addAll(RelocationHandlers.tidy(toLevel, to, there));
                if (!errors.isEmpty()) {
                    handlerErrors = new ArrayList<>(handlerErrors);
                    handlerErrors.addAll(errors);
                }
            }
            noteErrors();
            phase = Phase.WAKE;
        }
    }

    private void wake(int max) {
        if (waker == null) {
            java.util.function.Predicate<BlockPos> fromShape = mask == null ? null : mask;
            java.util.function.Predicate<BlockPos> toShape = mask == null ? null : p -> mask.test(p.subtract(offset));
            if (inPlace) {
                waker = new FaceWaker(level).add(from, true, null, fromShape);
            } else if (toLevel == level) {
                waker = new FaceWaker(level).add(from, true, null, fromShape).add(to, true, null, toShape);
            } else {
                waker = new FaceWaker(level).add(from, true, null, fromShape);
                toWaker = new FaceWaker(toLevel).add(to, true, null, toShape);
            }
            return;
        }
        waker.run(max);
        if (toWaker != null) {
            toWaker.run(max);
        }
        if (waker.done() && (toWaker == null || toWaker.done())) {
            scheduleTicks();
            phase = Phase.DONE;
            journal.restore = report;
            report.at = System.currentTimeMillis();
            // RL-A9e: the journal says RESTORED once both worlds are saved (until then a crash leaves it RESTORING: run again)
            Backups.writeJournalOrLog(level.getServer(), journal);
            if (undo) {
                AwayLedger.get(level.getServer()).forget(mobIds);
                journal.restore = inPlace ? journal.rollback.before : null; // a finished move again, its base at the landing; or a restored one
                Backups.writeJournalOrLog(level.getServer(), journal);
                Backups.finishWhenSaved(journal, inPlace ? RelocationJournal.State.RESTORED : RelocationJournal.State.DONE, toLevel, level);
            } else {
                Backups.finishWhenSaved(journal, RelocationJournal.State.RESTORED, level, toLevel);
            }
        }
    }

    /**
     * Whether what waits at the landing's {@code there} belongs to the block at {@code here}: it came home now, or an earlier run of this
     * restore brought it home before it failed (then its block stands here and no longer there; review A2.8).
     */
    private boolean cameHome(BlockPos here, BlockPos there, java.util.function.Predicate<BlockState> its) {
        return from.contains(here) && (mask == null || mask.test(here)) && (fromLanding.get(from.index(here.getX(), here.getY(), here.getZ()))
                || !its.test(toLevel.getBlockState(there)) && its.test(level.getBlockState(here)));
    }

    /**
     * The scheduled ticks of what came home, with the time each had left: in the tick the restore lets go, so none comes due while the
     * place is still held (RL-A2 G15).
     */
    private void scheduleTicks() {
        if ((wholesale || rollback && !undo) && journal.blockEvents != null) {
            // RL-A7c: the move took the old place's queued events out of the queue as it read the box and stopped before it queued
            // them at the landing: they are queued at home again, from the journal
            BlockEvents.putBack(level, journal.blockEvents);
        }
        // RL-A3 G9: a queued block event comes home with its block, else it stays queued at the landing
        java.util.List<net.minecraft.world.level.BlockEventData> stay = new java.util.ArrayList<>();
        for (net.minecraft.world.level.BlockEventData e : landingEvents) {
            BlockPos h = e.pos().subtract(offset);
            if (cameHome(h, e.pos(), x -> x.is(e.block()))) {
                level.blockEvent(h, e.block(), e.paramA(), e.paramB());
            } else {
                stay.add(e);
            }
        }
        BlockEvents.put(toLevel, stay, BlockPos.ZERO);
        eventsQueued = true;
        long toNow = toLevel.getGameTime();
        for (Capture.Tick<Block> t : inPlace ? List.<Capture.Tick<Block>>of() : landingBefore.blockTicks) {
            int i = to.index(t.pos().getX(), t.pos().getY(), t.pos().getZ());
            if (givenBack.get(i) || toLevel.getBlockState(t.pos()) == landingBefore.state(i)) { // the landing as it was there
                Capture.queueBlockTick(toLevel, t, t.pos(), toNow);
            }
        }
        for (Capture.Tick<Fluid> t : inPlace ? List.<Capture.Tick<Fluid>>of() : landingBefore.fluidTicks) {
            int i = to.index(t.pos().getX(), t.pos().getY(), t.pos().getZ());
            if (givenBack.get(i) || toLevel.getBlockState(t.pos()) == landingBefore.state(i)) {
                Capture.queueFluidTick(toLevel, t, t.pos(), toNow);
            }
        }
        long now = level.getGameTime();
        // a block put back from the backup gets the backup's ticks; one brought home from the landing gets its ticks there
        for (Capture.Tick<Block> t : origin.blockTicks) {
            int i = from.index(t.pos().getX(), t.pos().getY(), t.pos().getZ());
            if (restored.get(i) && !fromLanding.get(i)) {
                Capture.queueBlockTick(level, t, t.pos(), now);
            }
        }
        for (Capture.Tick<Fluid> t : origin.fluidTicks) {
            int i = from.index(t.pos().getX(), t.pos().getY(), t.pos().getZ());
            if (restored.get(i) && !fromLanding.get(i)) {
                Capture.queueFluidTick(level, t, t.pos(), now);
            }
        }
        for (Capture.Tick<Block> t : landingBlockTicks) {
            BlockPos home = t.pos().subtract(offset);
            if (cameHome(home, t.pos(), x -> x.is(t.type()))) {
                toLevel.getBlockTicks().clearArea(new net.minecraft.world.level.levelgen.structure.BoundingBox(t.pos()));
                Capture.toBeSaved(toLevel, t.pos());
                Capture.queueBlockTick(level, t, home, now);
            }
        }
        for (Capture.Tick<Fluid> t : landingFluidTicks) {
            BlockPos home = t.pos().subtract(offset);
            if (cameHome(home, t.pos(), x -> x.getFluidState().is(t.type()))) {
                toLevel.getFluidTicks().clearArea(new net.minecraft.world.level.levelgen.structure.BoundingBox(t.pos()));
                Capture.toBeSaved(toLevel, t.pos());
                Capture.queueFluidTick(level, t, home, now);
            }
        }
    }

    /**
     * Writes {@code state} at {@code pos} with the block entity {@code tag} (its position rewritten, and the positions in it by the
     * handlers when {@code shift} is given: data moved back from the landing), or none.
     */
    /** A forge broken since: its pour is back only if no totem can have come out of it, and its pourer has not begun another. */
    private CompoundTag pourOrNone(BlockState state, CompoundTag data, BlockPos there) {
        return pourOrNone(toLevel, state, data, there, undo ? journal.rollback.at : journal.started);
    }

    /** {@code there}: where the forge stood, {@code saved}: when its data was read. */
    static CompoundTag pourOrNone(ServerLevel toLevel, BlockState state, CompoundTag data, BlockPos there, long saved) {
        java.util.OptionalLong set = com.mrgregles.bsp_core.machine.TotemForgeBlockEntity.earliestSet(data, saved);
        if (set.isEmpty()) {
            return data;
        }
        var claim = com.mrgregles.bsp_core.machine.TotemForgeLedger.get(toLevel.getServer()).pourOf(data.getUUID("Pourer"));
        boolean elsewhere = claim.isPresent() && !claim.get().equals(net.minecraft.core.GlobalPos.of(toLevel.dimension(), there));
        return System.currentTimeMillis() >= set.getAsLong() || elsewhere
                ? com.mrgregles.bsp_core.machine.TotemForgeBlockEntity.withoutPour(state, data) : data;
    }

    private void put(BlockPos pos, BlockState state, @Nullable CompoundTag tag, @Nullable Shift shift) {
        put(level, pos, state, tag, shift);
    }

    private void put(ServerLevel in, BlockPos pos, BlockState state, @Nullable CompoundTag tag, @Nullable Shift shift) {
        LevelChunk chunk = RawBlocks.chunk(in, pos);
        if (inPlace && state.hasBlockEntity()) { // the same block with other data: the old one is lifted out first, as a jump lifts it
            RawBlocks.set(in, chunk, pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
        }
        RawBlocks.set(in, chunk, pos, state);
        handlerErrors = RelocationHandlers.heard(handlerErrors); // a mod that failed as its block was lifted here
        if (!state.hasBlockEntity() && chunk.getBlockEntities().containsKey(pos)) {
            in.removeBlockEntity(pos); // FR-7: one a mod's broken block left behind (Ender IO's painted stairs)
        }
        if (tag == null || !state.hasBlockEntity()) {
            return;
        }
        CompoundTag moved = tag.copy();
        moved.putInt("x", pos.getX());
        moved.putInt("y", pos.getY());
        moved.putInt("z", pos.getZ());
        if (shift != null) {
            RelocationHandlers.rewrite(in, state, moved, shift);
        }
        BlockEntity be = BlockEntity.loadStatic(pos, state, moved);
        if (be == null) {
            BSPCore.LOGGER.error("BSP-Core relocation: restoring {}: the block entity {} did not load at {}", id, tag.getString("id"), pos.toShortString());
            handlerErrors = new ArrayList<>(handlerErrors);
            handlerErrors.add("what was in the " + tag.getString("id") + " at " + pos.toShortString());
            return;
        }
        chunk.addAndRegisterBlockEntity(be);
        be.setChanged();
    }

    /** The journal this restore writes (its own copy in memory). */
    RelocationJournal journal() {
        return journal;
    }

    /** The running restore of {@code id}, or null. */
    @Nullable
    public static Restorer runningId(String id) {
        for (Restorer r : RUNNING) {
            if (r.id.equals(id)) {
                return r;
            }
        }
        return null;
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || RUNNING.isEmpty()) {
            return;
        }
        for (Restorer r : List.copyOf(RUNNING)) {
            com.mrgregles.bsp_core.relocation.Freeze.asWork(r.id, r::tick); // its own held places only (RL-A9d)
        }
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        for (Restorer r : List.copyOf(RUNNING)) {
            BSPCore.LOGGER.warn("BSP-Core relocation: the server is stopping during the restore of {}; finishing it now", r.id);
            com.mrgregles.bsp_core.relocation.Freeze.asWork(r.id, r::finishNow);
        }
    }
}
