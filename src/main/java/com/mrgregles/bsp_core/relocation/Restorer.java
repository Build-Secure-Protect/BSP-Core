package com.mrgregles.bsp_core.relocation;

import com.mrgregles.bsp_core.BSPCore;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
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
    @Nullable
    private final Mask mask;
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

    private Restorer(ServerLevel level, ServerLevel toLevel, RelocationJournal journal, Capture origin, Capture landingBefore, int budget, String who,
                     @Nullable Consumer<Restorer> onDone) {
        this.id = journal.id;
        this.level = level;
        this.toLevel = toLevel;
        this.mask = journal.mask();
        this.journal = journal;
        this.from = journal.from();
        this.offset = journal.offset();
        this.to = journal.to();
        this.origin = origin;
        this.landingBefore = landingBefore;
        this.budget = Math.max(1, budget);
        this.onDone = onDone;
        this.chunks = new ChunkHold(level);
        this.toChunks = new ChunkHold(toLevel);
        Mask shape = this.mask;
        BlockPos by = this.offset;
        // RL-A9i (review A3.6): a shaped move's own positions only: a block bound since to one standing beside the shape stays bound to it
        this.back = new Shift(to, BlockPos.ZERO.subtract(offset), shape == null ? null : l -> shape.test(BlockPos.of(l).subtract(by)), true, true, level.dimension());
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
        report.who = who;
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
        RelocationJournal j = Backups.journal(server, id);
        ServerLevel level = level(server, j);
        ServerLevel toLevel = server.getLevel(j.to().dimension());
        Box from = j.from();
        if (toLevel != null) {
            com.mrgregles.bsp_core.relocation.run.RelocationRuns.stopInside(toLevel, j.to(), null);
        }
        Capture origin = Backups.readBox(server, id, Backups.ORIGIN, from);
        Capture before = Backups.readBox(server, id, Backups.LANDING, j.to());
        Restorer r = new Restorer(level, toLevel, j, origin, before, budget, who, onDone);
        Object pending = Backups.settle(j); // RL-A9e
        r.stateBefore = j.state;
        boolean wasHeld = Freeze.holds(id);
        Freeze.hold(id, r.from);
        Freeze.hold(id, r.to);
        r.chunks.add(r.from);
        r.toChunks.add(r.to);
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
            if (!wasHeld) {
                Freeze.release(id);
            }
            Backups.unsettle(id, pending);
            throw e;
        }
        RUNNING.add(r);
        return r;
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
            if (!chunks.ready() || !toChunks.ready()) {
                if (++waitTicks > BlockMover.MAX_WAIT_TICKS) {
                    BSPCore.LOGGER.error("BSP-Core relocation: the chunks for restoring {} did not load in {} ticks; nothing was changed", id, BlockMover.MAX_WAIT_TICKS);
                    giveUp("the chunks did not load");
                }
                return;
            }
            phase = Phase.ORIGIN;
            BlockMover.closeScreens(level, from, toLevel, to);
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

    private void step(int max) {
        if (failAtForTest != null && failAtForTest == phase) {
            failAtForTest = null;
            throw new IllegalStateException("test hook: the restore throws in " + phase);
        }
        switch (phase) {
            case ORIGIN -> origin(max);
            case ENTITIES -> {
                if (entitiesMoved) {
                    // RL-16 S14: only what the move carried comes back (a backup from before keeps the old way: everything there)
                    java.util.Set<java.util.UUID> ids = journal.entityIds == null ? null
                            : journal.entityIds.stream().map(java.util.UUID::fromString).collect(java.util.stream.Collectors.toSet());
                    if (ids != null && wholesale) {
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
                if (wholesale && journal.poiClaims != null) {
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
        journal.step(stateBefore, "the restore did not start: " + why);
        Backups.writeJournalOrLog(level.getServer(), journal);
        phase = Phase.FAILED;
        chunks.release();
        toChunks.release();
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
        chunks.release();
        toChunks.release();
        if (phase == Phase.DONE) {
            Freeze.release(id);
        }
        RUNNING.remove(this);
        BSPCore.LOGGER.info("BSP-Core relocation: {} {}: {} put back from the backup, {} moved back from the landing, {} entities, {} landing"
                        + " positions given back, {} kept as they are", phase == Phase.DONE ? "restored" : "FAILED restoring", id, report.putBack,
                report.movedBack, report.entities, report.landingCleared, report.kept);
        if (onDone != null) {
            onDone.accept(this);
        }
    }

    private static boolean free(BlockState s) {
        return RawBlocks.empty(s) || s.canBeReplaced() && !s.hasBlockEntity();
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
                if (placedAll && !RawBlocks.empty(l) && l != lb && free(level.getBlockState(here))) {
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
            if (!free(level.getBlockState(here))) {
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
            Shift backHome = new Shift(to, BlockPos.ZERO.subtract(offset), home::contains, placedAll, true, level.dimension());
            java.util.Map<BlockPos, Integer> claimsHome = new java.util.LinkedHashMap<>();
            landingClaims.forEach((p, taken) -> {
                BlockPos h = p.subtract(offset);
                if (from.contains(h) && fromLanding.get(from.index(h.getX(), h.getY(), h.getZ()))) {
                    claimsHome.put(p, taken);
                }
            });
            PoiClaims.apply(level, claimsHome, p -> p.subtract(offset)); // RL-A3 G3
            journal.spawnsBack = SpawnPoints.moved(level.getServer(), backHome); // RL-A3 G4
            List<String> errors = new ArrayList<>(RelocationHandlers.moved(toLevel, backHome));
            if (wholesale && !placedAll && journal.handlerNotes != null) {
                // RL-A7e: stopped before its landing was built, the move's handlers never gave what they noted as the blocks were lifted
                // (a loader's chunk tickets, a network's start) to anything: it goes back to the blocks at home
                errors.addAll(RelocationHandlers.restoreNotes(level, from, journal.handlerNotes));
            }
            handlerErrors = errors;
            if (!errors.isEmpty()) {
                journal.step(RelocationJournal.State.RESTORING, "handler errors: " + String.join("; ", errors));
                Backups.writeJournalOrLog(level.getServer(), journal);
            }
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

    private void landing(int max) {
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        int n = 0;
        while (n < max && cursor < landingReset.size()) {
            int i = landingReset.getInt(cursor++);
            n++;
            to.pos(i, at);
            put(toLevel, at.immutable(), landingBefore.state(i), landingBefore.blockEntity(i), null);
            givenBack.set(i);
            report.landingCleared++;
        }
        if (cursor >= landingReset.size()) {
            phase = Phase.WAKE;
        }
    }

    private void wake(int max) {
        if (waker == null) {
            java.util.function.Predicate<BlockPos> fromShape = mask == null ? null : mask::test;
            java.util.function.Predicate<BlockPos> toShape = mask == null ? null : p -> mask.test(p.subtract(offset));
            if (toLevel == level) {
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
            Backups.finishWhenSaved(journal, RelocationJournal.State.RESTORED, level, toLevel);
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
        if (wholesale && journal.blockEvents != null) {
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
        for (Capture.Tick<Block> t : landingBefore.blockTicks) {
            int i = to.index(t.pos().getX(), t.pos().getY(), t.pos().getZ());
            if (givenBack.get(i) || toLevel.getBlockState(t.pos()) == landingBefore.state(i)) { // the landing as it was there
                Capture.queueBlockTick(toLevel, t, t.pos(), toNow);
            }
        }
        for (Capture.Tick<Fluid> t : landingBefore.fluidTicks) {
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
    private void put(BlockPos pos, BlockState state, @Nullable CompoundTag tag, @Nullable Shift shift) {
        put(level, pos, state, tag, shift);
    }

    private void put(ServerLevel in, BlockPos pos, BlockState state, @Nullable CompoundTag tag, @Nullable Shift shift) {
        LevelChunk chunk = RawBlocks.chunk(in, pos);
        RawBlocks.set(in, chunk, pos, state);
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
