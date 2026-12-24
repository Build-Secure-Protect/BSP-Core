package com.mrgregles.bsp_core.gametest;

import com.mrgregles.bsp_core.relocation.Backups;
import com.mrgregles.bsp_core.relocation.BlockMover;
import com.mrgregles.bsp_core.relocation.Box;
import com.mrgregles.bsp_core.relocation.ExactCopy;
import com.mrgregles.bsp_core.relocation.Mask;
import com.mrgregles.bsp_core.relocation.Restorer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.server.level.ServerLevel;

import javax.annotation.Nullable;
import java.util.List;
import java.util.function.Predicate;

/**
 * The exact-copy harness for GameTests (Completion Plan RL-A2), on {@link ExactCopy}. A test takes a {@link Plan} before it builds
 * (so records an earlier run left in the test world are not counted), builds its base, then:
 * <pre>
 *   Move m = plan.move();            // the whole move in one tick (BlockMover.allAtOnce), recorded just before and just after
 *   ... thenWaitUntil(m::assertExact) // the landing is the base exactly; the old place holds nothing
 *   Restore r = m.restore();         // the whole restore in one tick, recorded just before and just after
 *   ... thenWaitUntil(r::assertExact) // the old place is exactly what stood at the landing; the landing is as it was before the move
 * </pre>
 * Any difference fails, naming the first entries that differ. Nothing ticks between a record and the work it checks, so a machine
 * mid-job must arrive exactly as it left.
 */
final class ExactMoves {
    private ExactMoves() {}

    /**
     * Walls both places off (barrier, one block outside each box, {@link #shell}) and records them, before the test builds anything.
     * The wall keeps the test world out and gives both places the same surroundings, so the wake's updates across the faces meet the
     * same neighbours at both places. Fluids still flowing at a face get a fresh tick from those updates (by design): keep them off the faces.
     */
    static Plan plan(ServerLevel level, Box from, ServerLevel toLevel, Vec3i offset, @Nullable Mask mask) {
        return plan(level, from, toLevel, offset, mask, true);
    }

    /** As above; {@code walled} false leaves the boxes open (a test of links from outside). */
    static Plan plan(ServerLevel level, Box from, ServerLevel toLevel, Vec3i offset, @Nullable Mask mask, boolean walled) {
        if (walled) {
            shell(level, from);
            shell(toLevel, BlockMover.landing(from, toLevel, offset));
        }
        return new Plan(level, from, toLevel, offset, mask);
    }

    /** Barrier on every position one block outside {@code box}. */
    static void shell(ServerLevel level, Box box) {
        BlockPos lo = box.min().offset(-1, -1, -1), hi = box.max().offset(1, 1, 1);
        for (BlockPos p : BlockPos.betweenClosed(lo, hi)) {
            if (!box.contains(p)) {
                level.setBlock(p, net.minecraft.world.level.block.Blocks.BARRIER.defaultBlockState(), 2);
            }
        }
    }

    static Plan plan(ServerLevel level, Box from, Vec3i offset) {
        return plan(level, from, level, offset, null);
    }

    static final class Plan {
        final ServerLevel level, toLevel;
        final Box from, to;
        final Vec3i offset;
        @Nullable
        final Mask mask;
        final Predicate<BlockPos> fromIn, toIn;
        final com.mrgregles.bsp_core.relocation.ChunkHold[] holds;

        void release() {
            for (com.mrgregles.bsp_core.relocation.ChunkHold c : holds) {
                c.release();
            }
        }

        /** Records and entities left in the world before this test (at either place: the move carries them): never counted. */
        final ExactCopy.Snapshot fromBaseline;
        ExactCopy.Snapshot toBaseline;

        /** Whether both places, their entities too, are loaded. */
        boolean ready() {
            return holds[0].ready() && holds[1].ready();
        }

        /**
         * Records the landing again once it is loaded: a landing far away (another world) loads its saved entities after the plan was
         * made, and those (left by earlier runs) are the world's, never the test's, which builds only at the old place.
         */
        void settleLanding() {
            toBaseline = ExactCopy.take(toLevel, to, toIn);
        }

        private Plan(ServerLevel level, Box from, ServerLevel toLevel, Vec3i offset, @Nullable Mask mask) {
            this.level = level;
            this.toLevel = toLevel;
            this.from = from;
            this.offset = offset;
            this.mask = mask;
            this.to = BlockMover.landing(from, toLevel, offset);
            this.fromIn = mask == null ? null : mask::test;
            BlockPos back = BlockPos.ZERO.subtract(new BlockPos(offset));
            this.toIn = mask == null ? null : p -> mask.test(p.offset(back));
            // both places stay loaded for the test, as with a player standing there: a landing far from everyone (another world)
            // would otherwise start unloading as the move lets go of it, and its entities could not be looked up
            this.holds = new com.mrgregles.bsp_core.relocation.ChunkHold[]{new com.mrgregles.bsp_core.relocation.ChunkHold(level),
                    new com.mrgregles.bsp_core.relocation.ChunkHold(toLevel)};
            holds[0].add(from);
            holds[1].add(to);
            this.fromBaseline = ExactCopy.take(level, from, fromIn);
            this.toBaseline = ExactCopy.take(toLevel, to, toIn);
        }

        ExactCopy.Snapshot from() {
            return ExactCopy.take(level, from, fromIn).minusBaseline(fromBaseline).minusBaseline(toBaseline);
        }

        /**
         * RL-A9b (review A7.7): saved-data records already at either place before the test (left by an earlier test there or an earlier
         * run). The baselines take them out of every record, so a record this test's move fails to carry would be hidden behind one:
         * a test with any fails, naming them.
         */
        void assertNoLeftRecords() {
            List<String> left = new java.util.ArrayList<>();
            for (ExactCopy.Snapshot b : new ExactCopy.Snapshot[]{fromBaseline, toBaseline}) {
                b.entries.forEach((k, v) -> {
                    if (k.startsWith("record ")) {
                        left.add(k + " = " + v);
                    }
                });
            }
            check("records were left at the empty places before this test (by an earlier test or run), which would hide this test's own", left);
        }

        /** RL-A9b (review A7.1): the dropped items and experience orbs lying in either place (a move or a restore never drops anything). */
        java.util.Map<java.util.UUID, String> loose() {
            java.util.Map<java.util.UUID, String> out = new java.util.LinkedHashMap<>();
            for (Object[] place : new Object[][]{{level, from}, {toLevel, to}}) {
                ServerLevel l = (ServerLevel) place[0];
                Box b = (Box) place[1];
                for (net.minecraft.world.entity.Entity e : l.getEntities((net.minecraft.world.entity.Entity) null, b.aabb().inflate(1),
                        x -> x instanceof net.minecraft.world.entity.item.ItemEntity || x instanceof net.minecraft.world.entity.ExperienceOrb)) {
                    BlockPos rel = e.blockPosition().subtract(b.min());
                    String what = e instanceof net.minecraft.world.entity.item.ItemEntity i ? i.getItem().toString() : "experience " + ((net.minecraft.world.entity.ExperienceOrb) e).getValue();
                    out.put(e.getUUID(), (b == from ? "at the old place " : "at the landing ") + rel.toShortString() + ": " + what);
                }
            }
            return out;
        }

        /** RL-A9c (review A7.2): the records of both places as saved on disk now, against memory (empty: every change will survive a restart). */
        List<String> unsaved() {
            List<String> out = new java.util.ArrayList<>(ExactCopy.unsaved(level, from, fromIn));
            for (String l : ExactCopy.unsaved(toLevel, to, toIn)) {
                if (!out.contains(l)) {
                    out.add(l);
                }
            }
            return out;
        }

        /**
         * What lies loose now that was not in {@code before}, looked at in tick {@code since}. An item or orb older than that drifted in
         * from elsewhere (an earlier test's, in the caves under the floor) and is no drop of this move's.
         */
        List<String> dropped(java.util.Collection<java.util.UUID> before, long since) {
            List<String> out = new java.util.ArrayList<>();
            long most = level.getGameTime() - since + 2; // the age of one dropped in that very tick, and a little
            loose().forEach((id, what) -> {
                net.minecraft.world.entity.Entity e = level.getEntity(id) != null ? level.getEntity(id) : toLevel.getEntity(id);
                int age = e == null ? 0 : e.saveWithoutId(new net.minecraft.nbt.CompoundTag()).getShort("Age");
                if (!before.contains(id) && age <= most) {
                    out.add(what + " (" + age + " ticks old, looking for " + most + ")");
                }
            });
            return out;
        }

        ExactCopy.Snapshot to() {
            return ExactCopy.take(toLevel, to, toIn).minusBaseline(toBaseline).minusBaseline(fromBaseline);
        }

        /** The whole move in one tick. */
        Move move() {
            return new Move(this, 0);
        }

        /** The move as a jump runs it, {@code budget} positions a tick, recorded as it reads and when it is done. */
        Move moveNormally(int budget) {
            return new Move(this, budget);
        }

        /**
         * RL-A7b: the move as a jump runs it, stopped in {@code phase} once {@code positions} of it are done, as a server that died would
         * leave it ({@link BlockMover#haltAt}), or throwing there with {@code throwsInstead}. Recorded as it reads.
         */
        Move moveStopped(int budget, BlockMover.Phase phase, int positions, boolean throwsInstead) {
            Move m = new Move(this, Math.max(1, budget));
            m.mover.haltAt(phase, positions, throwsInstead);
            return m;
        }
    }

    static final class Move {
        final Plan plan;
        final BlockMover mover;
        ExactCopy.Snapshot base, landingBefore, landing, oldPlace;
        /** RL-A9b: the items and orbs lying in either place as the move read the box. */
        java.util.Set<java.util.UUID> looseBefore = java.util.Set.of();
        long looseSince;

        /** {@code budget} 0: all at once. */
        private Move(Plan plan, int budget) {
            this.plan = plan;
            BlockMover m = BlockMover.start(plan.level, plan.from, plan.toLevel, plan.offset, plan.mask, Math.max(1, budget), "gametest exact", x -> {
                if (x.phase() == BlockMover.Phase.DONE) {
                    landing = plan.to();
                    oldPlace = plan.from();
                }
            });
            java.util.function.Consumer<BlockMover> before = x -> {
                base = plan.from();
                landingBefore = plan.to();
                looseBefore = plan.loose().keySet();
                looseSince = plan.level.getGameTime();
                // RL-A9c: every world's data saved now, so what is marked changed after this is the move's own doing
                plan.level.getServer().getAllLevels().forEach(l -> l.getDataStorage().save());
            };
            this.mover = budget <= 0 ? m.allAtOnce(before) : m.beforeRead(before);
            this.budget = budget;
        }

        final int budget;

        /** Throws until the move is done; then fails on any difference. */
        void assertExact() {
            if (!mover.finished()) {
                throw new GameTestAssertException("still moving (" + mover.phase() + ")");
            }
            if (mover.phase() != BlockMover.Phase.DONE || landing == null) {
                throw new GameTestAssertException("the move did not finish: " + mover.phase() + (mover.refusal() == null ? "" : " " + mover.refusal()));
            }
            plan.assertNoLeftRecords();
            check("the landing differs from the base", withWhereabouts(plan.level.getServer(), ExactCopy.diff(base, landing)));
            check("the old place still holds", withWhereabouts(plan.level.getServer(), ExactCopy.leftovers(oldPlace)));
            check("the move dropped items or experience", plan.dropped(looseBefore, looseSince));
            check("the move changed saved data without marking it to be saved", plan.unsaved());
        }

        /** Restores the same way the move ran (all at once, or with its budget). */
        Restore restore() {
            return new Restore(this);
        }

        /** RL-A7b: throws until a stopped move has stopped; then both places must be held and the base recorded. */
        void assertStopped() {
            if (!mover.halted() && mover.phase() != BlockMover.Phase.FAILED) {
                throw new GameTestAssertException("still moving (" + mover.phase() + ")");
            }
            if (base == null) {
                throw new GameTestAssertException("the base was never recorded");
            }
            if (!com.mrgregles.bsp_core.relocation.Freeze.holds(mover.id)) {
                throw new GameTestAssertException("a stopped move must leave both places held");
            }
        }

        /** RL-A7b: a restart (the old server's hold is gone, the start-up check holds both places again from the journal), then a restore. */
        Restore restartAndRestore() {
            String id = mover.id;
            com.mrgregles.bsp_core.relocation.Freeze.release(id);
            var waiting = Backups.startupCheck(plan.level.getServer(), id::equals);
            if (waiting.size() != 1 || !com.mrgregles.bsp_core.relocation.Freeze.holds(id)) {
                throw new GameTestAssertException("the start-up check did not hold the unfinished move again (" + waiting.size() + ")");
            }
            return new Restore(this);
        }

        /** Deletes the move's backup (run/world is kept between runs). */
        void forget() {
            Backups.forget(plan.level.getServer(), mover.id);
            plan.release();
        }
    }

    static final class Restore {
        final Move move;
        final Restorer restorer;
        ExactCopy.Snapshot landingThen, home, landingAfter;
        /** RL-A9b: the items and orbs lying in either place as the restore started (and as the move read the box). */
        java.util.Set<java.util.UUID> looseBefore = java.util.Set.of();
        long looseSince;

        private Restore(Move move) {
            this.move = move;
            Plan p = move.plan;
            Restorer r;
            try {
                r = Restorer.start(p.level.getServer(), move.mover.id, Math.max(1, move.budget), "gametest exact", x -> {
                    if (x.phase() == Restorer.Phase.DONE) {
                        home = p.from();
                        landingAfter = p.to();
                    }
                });
            } catch (java.io.IOException e) {
                throw new GameTestAssertException("the restore could not start: " + e);
            }
            java.util.function.Consumer<Restorer> before = x -> {
                landingThen = p.to();
                java.util.Set<java.util.UUID> l = new java.util.HashSet<>(move.looseBefore);
                l.addAll(p.loose().keySet());
                looseBefore = l;
                looseSince = p.level.getGameTime();
                p.level.getServer().getAllLevels().forEach(lv -> lv.getDataStorage().save()); // RL-A9c, as at the move
            };
            this.restorer = move.budget <= 0 ? r.allAtOnce(before) : r.beforeStart(before);
        }

        void assertExact() {
            if (!restorer.finished()) {
                throw new GameTestAssertException("still restoring (" + restorer.phase() + ")");
            }
            if (restorer.phase() != Restorer.Phase.DONE || home == null) {
                throw new GameTestAssertException("the restore did not finish: " + restorer.phase());
            }
            p().assertNoLeftRecords();
            check("the old place differs from what stood at the landing", withWhereabouts(p().level.getServer(), ExactCopy.diff(landingThen, home)));
            check("the landing differs from before the move", withWhereabouts(p().level.getServer(), ExactCopy.diff(move.landingBefore, landingAfter)));
            check("the restore dropped items or experience", p().dropped(looseBefore, looseSince));
            check("the restore changed saved data without marking it to be saved", p().unsaved());
        }

        /**
         * RL-A7b: for a move that stopped before it finished: the old place is the base exactly, the landing is exactly what it was before
         * the move, nothing was kept, the journal says RESTORED, both places are let go and a second restore is refused.
         */
        void assertBack() {
            if (!restorer.finished()) {
                throw new GameTestAssertException("still restoring (" + restorer.phase() + ")");
            }
            if (restorer.phase() != Restorer.Phase.DONE || home == null) {
                throw new GameTestAssertException("the restore did not finish: " + restorer.phase());
            }
            var server = p().level.getServer();
            p().assertNoLeftRecords();
            // RL-A9d: a block entity whose copy stood at the landing comes home as it stood there (what a pipe took stays taken)
            check("the old place differs from the base", withWhereabouts(server, ExactCopy.diff(ExactCopy.expectedAfterStoppedRestore(move.base, landingThen), home)));
            check("the landing differs from before the move", withWhereabouts(server, ExactCopy.diff(move.landingBefore, landingAfter)));
            check("the stopped move or its restore dropped items or experience", p().dropped(move.looseBefore, move.looseSince));
            check("the stopped move or its restore changed saved data without marking it to be saved", p().unsaved());
            String id = move.mover.id;
            if (restorer.report().kept != 0) {
                throw new GameTestAssertException(restorer.report().kept + " positions kept as they were, expected none");
            }
            var j = Backups.journal(server, id);
            if (j == null || j.state != com.mrgregles.bsp_core.relocation.RelocationJournal.State.RESTORED) {
                throw new GameTestAssertException("the journal does not say RESTORED: " + (j == null ? null : j.state));
            }
            if (com.mrgregles.bsp_core.relocation.Freeze.holds(id)) {
                throw new GameTestAssertException("the restore did not let go of the places");
            }
            String again = Restorer.refusal(server, id);
            if (again == null || !again.contains("already restored")) {
                throw new GameTestAssertException("a second restore was not refused: " + again);
            }
        }

        private Plan p() {
            return move.plan;
        }
    }

    /** For an entity a record misses, where it is now (in which world, or nowhere): first in the list, so the message shows it. */
    static List<String> withWhereabouts(net.minecraft.server.MinecraftServer server, List<String> lines) {
        java.util.LinkedHashSet<String> ids = new java.util.LinkedHashSet<>();
        for (String l : lines) {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("entity ([0-9a-f-]{36}) type").matcher(l);
            if (m.find()) {
                ids.add(m.group(1));
            }
        }
        if (ids.isEmpty()) {
            return lines;
        }
        List<String> out = new java.util.ArrayList<>();
        for (String id : ids) {
            String where = "nowhere";
            for (ServerLevel l : server.getAllLevels()) {
                net.minecraft.world.entity.Entity e = l.getEntity(java.util.UUID.fromString(id));
                if (e != null) {
                    where = l.dimension().location() + " " + e.blockPosition().toShortString() + (e.isRemoved() ? " (removed: " + e.getRemovalReason() + ")" : "");
                }
            }
            out.add("entity " + id + " is now " + where);
        }
        out.addAll(lines);
        return out;
    }

    static void check(String what, List<String> lines) {
        if (!lines.isEmpty()) {
            throw new GameTestAssertException(what + " (" + lines.size() + "): " + ExactCopy.summary(lines, 8));
        }
    }

    /**
     * The usual exact test: waits {@code idle} ticks (machines at work), runs {@code justBefore} in the move's own tick (null: nothing),
     * moves ({@code budget} 0: all at once), checks, restores the same way, checks, forgets the backup, succeeds.
     */
    static void moveAndRestore(net.minecraft.gametest.framework.GameTestHelper h, Plan plan, int idle, @Nullable Runnable justBefore, int budget,
                               @Nullable java.util.function.Consumer<Move> afterMove) {
        moveAndRestore(h, plan, idle, justBefore, budget, afterMove, null);
    }

    /** As above; {@code afterRestore} runs once the restore is checked. */
    static void moveAndRestore(net.minecraft.gametest.framework.GameTestHelper h, Plan plan, int idle, @Nullable Runnable justBefore, int budget,
                               @Nullable java.util.function.Consumer<Move> afterMove, @Nullable Runnable afterRestore) {
        Move[] m = new Move[1];
        Restore[] r = new Restore[1];
        h.startSequence()
                .thenWaitUntil(() -> {
                    if (!plan.ready()) {
                        throw new net.minecraft.gametest.framework.GameTestAssertException("loading both places");
                    }
                })
                .thenExecute(plan::settleLanding)
                .thenIdle(Math.max(1, idle))
                .thenExecute(() -> {
                    if (justBefore != null) {
                        justBefore.run();
                    }
                    try { // a move refused or failing as it starts fails this test, never the test server
                        m[0] = budget <= 0 ? plan.move() : plan.moveNormally(budget);
                    } catch (RuntimeException e) {
                        throw new net.minecraft.gametest.framework.GameTestAssertException("the move did not start: " + e.getMessage());
                    }
                })
                .thenWaitUntil(() -> {
                    if (m[0] == null) { // a step before failed: fail here, never crash the test server on a null
                        throw new net.minecraft.gametest.framework.GameTestAssertException("the move never started");
                    }
                    m[0].assertExact();
                })
                .thenExecute(() -> {
                    if (afterMove != null) {
                        afterMove.accept(m[0]);
                    }
                    r[0] = m[0].restore();
                })
                .thenWaitUntil(() -> {
                    if (r[0] == null) {
                        throw new net.minecraft.gametest.framework.GameTestAssertException("the restore never started");
                    }
                    r[0].assertExact();
                })
                .thenExecute(() -> {
                    if (afterRestore != null) {
                        afterRestore.run();
                    }
                    m[0].forget();
                })
                .thenSucceed();
    }

    /**
     * RL-A7c: where a stopped move stops, as {@link Plan#moveStopped} takes it. The eighth place, a move that finished, is the usual
     * {@link #moveAndRestore}.
     */
    record Stop(BlockMover.Phase phase, int positions, boolean throwsInstead) {
        /** The backup is written and nothing placed yet. */
        static final Stop ONCE_CAPTURED = new Stop(BlockMover.Phase.PLACE, 0, false);
        static final Stop PARTWAY_THROUGH_PLACE = new Stop(BlockMover.Phase.PLACE, 200, false);
        /** The landing is placed, the entities not yet gone. */
        static final Stop ONCE_PLACED = new Stop(BlockMover.Phase.ENTITIES, 0, false);
        /** The entities went, the old place not yet cleared. */
        static final Stop ONCE_THE_ENTITIES_WENT = new Stop(BlockMover.Phase.CLEAR, 0, false);
        static final Stop PARTWAY_THROUGH_CLEAR = new Stop(BlockMover.Phase.CLEAR, 200, false);
        /** The old place is cleared, the neighbours not yet woken. */
        static final Stop ONCE_CLEARED = new Stop(BlockMover.Phase.WAKE, 0, false);
        /** The move threw partway through placing (an error, not a dead server). */
        static final Stop AN_ERROR_PARTWAY_THROUGH_PLACE = new Stop(BlockMover.Phase.PLACE, 200, true);
    }

    /**
     * RL-A7e: {@link #moveAndRestore} with {@code stop} null, else {@link #stopAndRestore} (what a finished move does at its landing,
     * {@code afterMove}, is not checked then).
     */
    static void moveOrStop(net.minecraft.gametest.framework.GameTestHelper h, Plan plan, @Nullable Stop stop, int idle, @Nullable Runnable justBefore,
                           int budget, @Nullable java.util.function.Consumer<Move> afterMove) {
        moveOrStop(h, plan, stop, idle, justBefore, budget, afterMove, null);
    }

    static void moveOrStop(net.minecraft.gametest.framework.GameTestHelper h, Plan plan, @Nullable Stop stop, int idle, @Nullable Runnable justBefore,
                           int budget, @Nullable java.util.function.Consumer<Move> afterMove, @Nullable Runnable afterRestore) {
        if (stop == null) {
            moveAndRestore(h, plan, idle, justBefore, budget, afterMove, afterRestore);
        } else {
            stopAndRestore(h, plan, idle, justBefore, budget, stop, afterRestore);
        }
    }

    /** The budget a stopped move and its restore run at when the test gives none: a jump's pace. */
    static final int STOPPED_BUDGET = 64;

    /**
     * RL-A7c: as {@link #moveAndRestore}, but the move stops at {@code stop} as a dead server would leave it; the places wait held for
     * 20 ticks, a restart holds them again from the journal, and the restore must put the old place back exactly as the base was and the
     * landing exactly as it was before the move ({@link Restore#assertBack}). {@code budget} 0: {@link #STOPPED_BUDGET}.
     */
    static void stopAndRestore(net.minecraft.gametest.framework.GameTestHelper h, Plan plan, int idle, @Nullable Runnable justBefore, int budget,
                               Stop stop, @Nullable Runnable afterRestore) {
        Move[] m = new Move[1];
        Restore[] r = new Restore[1];
        h.startSequence()
                .thenWaitUntil(() -> {
                    if (!plan.ready()) {
                        throw new net.minecraft.gametest.framework.GameTestAssertException("loading both places");
                    }
                })
                .thenExecute(plan::settleLanding)
                .thenIdle(Math.max(1, idle))
                .thenExecute(() -> {
                    if (justBefore != null) {
                        justBefore.run();
                    }
                    try {
                        m[0] = plan.moveStopped(budget <= 0 ? STOPPED_BUDGET : budget, stop.phase(), stop.positions(), stop.throwsInstead());
                    } catch (RuntimeException e) {
                        throw new net.minecraft.gametest.framework.GameTestAssertException("the move did not start: " + e.getMessage());
                    }
                })
                .thenWaitUntil(() -> {
                    if (m[0] == null) {
                        throw new net.minecraft.gametest.framework.GameTestAssertException("the move never started");
                    }
                    m[0].assertStopped();
                })
                .thenIdle(20) // the places wait, held, as they would until an admin acts
                .thenExecute(() -> r[0] = m[0].restartAndRestore())
                .thenWaitUntil(() -> {
                    if (r[0] == null) {
                        throw new net.minecraft.gametest.framework.GameTestAssertException("the restore never started");
                    }
                    r[0].assertBack();
                })
                .thenExecute(() -> {
                    if (afterRestore != null) {
                        afterRestore.run();
                    }
                    m[0].forget();
                })
                .thenSucceed();
    }

    /**
     * RL-A9c (review A7.3): the twin test. {@code twin} holds a base built the same as the one at {@code plan.from}, never moved; both
     * wait {@code idle} ticks (machines at work), the base moves in one tick, both live on {@code after} ticks, then the landing must
     * hold what the twin holds: every block, block entity's data, contents and whether it ticks (a machine reset, emptied or left
     * without its ticker in its first ticks at the landing shows here, which no record taken in the move's own tick can see).
     * Entities are left out (their ids differ between the two). Then the move is restored and forgotten.
     */
    static void moveAndCompareWithTwin(net.minecraft.gametest.framework.GameTestHelper h, Plan plan, Box twin, int idle, int after) {
        shell(plan.level, twin);
        Move[] m = new Move[1];
        Restore[] r = new Restore[1];
        h.startSequence()
                .thenWaitUntil(() -> {
                    if (!plan.ready()) {
                        throw new GameTestAssertException("loading both places");
                    }
                })
                .thenExecute(plan::settleLanding)
                .thenIdle(Math.max(1, idle))
                .thenExecute(() -> m[0] = plan.move())
                .thenWaitUntil(() -> {
                    if (m[0] == null) {
                        throw new GameTestAssertException("the move never started");
                    }
                    m[0].assertExact();
                })
                .thenIdle(Math.max(1, after))
                .thenExecute(() -> {
                    List<String> d = twinDiff(ExactCopy.take(plan.toLevel, plan.to, plan.toIn), ExactCopy.take(plan.level, twin, null));
                    check("after " + after + " ticks the landing differs from the twin that never moved", d);
                    r[0] = m[0].restore();
                })
                .thenWaitUntil(() -> {
                    if (r[0] == null) {
                        throw new GameTestAssertException("the restore never started");
                    }
                    if (!r[0].restorer.finished()) {
                        throw new GameTestAssertException("still restoring");
                    }
                })
                .thenExecute(() -> m[0].forget())
                .thenSucceed();
    }

    /** The blocks, block entities and contents of two records, each relative to its own box. */
    static List<String> twinDiff(ExactCopy.Snapshot moved, ExactCopy.Snapshot twin) {
        java.util.TreeMap<String, String> a = new java.util.TreeMap<>(), b = new java.util.TreeMap<>();
        moved.entries.forEach((k, v) -> {
            if (k.startsWith("block ") || k.startsWith("be ") || k.startsWith("cap ")) {
                a.put(k, v);
            }
        });
        twin.entries.forEach((k, v) -> {
            if (k.startsWith("block ") || k.startsWith("be ") || k.startsWith("cap ")) {
                b.put(k, v);
            }
        });
        List<String> out = new java.util.ArrayList<>();
        a.forEach((k, v) -> {
            String w = b.get(k);
            if (w == null) {
                out.add("only at the landing: " + k + " = " + v);
            } else if (!w.equals(v)) {
                out.add("differs: " + k + ": twin " + w + ", landing " + v);
            }
        });
        b.forEach((k, v) -> {
            if (!a.containsKey(k)) {
                out.add("only in the twin: " + k + " = " + v);
            }
        });
        return out;
    }

    /**
     * RL-A9c (review A7.6): the open-walled hold. The places are not walled (pass a plan made with {@code walled} false); the move stops
     * at {@code stop}, {@code actor} acts from outside while the places wait (as a player, a mob or a machine nearby would), the places
     * wait {@code hold} ticks more, and the restore must still give back the base and the landing exactly ({@link Restore#assertBack});
     * then {@code verify} checks what the actor's doing left outside the places (where the restore puts nothing back), or null.
     */
    static void stopActAndRestore(net.minecraft.gametest.framework.GameTestHelper h, Plan plan, int idle, @Nullable Runnable justBefore, Stop stop,
                                  Runnable actor, int hold, @Nullable Runnable verify) {
        Move[] m = new Move[1];
        Restore[] r = new Restore[1];
        h.startSequence()
                .thenWaitUntil(() -> {
                    if (!plan.ready()) {
                        throw new GameTestAssertException("loading both places");
                    }
                })
                .thenExecute(plan::settleLanding)
                .thenIdle(Math.max(1, idle))
                .thenExecute(() -> {
                    if (justBefore != null) {
                        justBefore.run();
                    }
                    m[0] = plan.moveStopped(STOPPED_BUDGET, stop.phase(), stop.positions(), stop.throwsInstead());
                })
                .thenWaitUntil(() -> {
                    if (m[0] == null) {
                        throw new GameTestAssertException("the move never started");
                    }
                    m[0].assertStopped();
                })
                .thenExecute(actor)
                .thenIdle(Math.max(1, hold))
                .thenExecute(() -> r[0] = m[0].restartAndRestore())
                .thenWaitUntil(() -> {
                    if (r[0] == null) {
                        throw new GameTestAssertException("the restore never started");
                    }
                    r[0].assertBack();
                })
                .thenExecute(() -> {
                    if (verify != null) {
                        verify.run();
                    }
                    m[0].forget();
                })
                .thenSucceed();
    }
}
