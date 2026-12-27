package com.mrgregles.bsp_core.gametest;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.relocation.Backups;
import com.mrgregles.bsp_core.relocation.Box;
import com.mrgregles.bsp_core.relocation.Freeze;
import com.mrgregles.bsp_core.relocation.RelocationJournal;
import com.mrgregles.bsp_core.relocation.Restorer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Completion Plan RL-A9e: crash safety (review RL-A8 A1.4, A2.3, A2.6, A2.8, A2.9). A finished move or restore says so in its journal
 * only once both worlds are saved; a crash before that leaves it to restore; a restore that cannot start, or is cancelled before it
 * changed anything, lets go and keeps its backup; a restore that fails partway puts back the block events it took.
 */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class RelocationCrashGameTests {
    private static final String EMPTY = "empty";
    private static final String BATCH = "relocation_crash";
    private static final Vec3i EAST = new Vec3i(12, 0, 0);

    private static void ensure(boolean ok, String what) {
        if (!ok) {
            throw new GameTestAssertException(what);
        }
    }

    private static void roof(GameTestHelper h) {
        for (int x = 0; x <= 23; x++) {
            for (int z = 0; z <= 23; z++) {
                h.setBlock(new BlockPos(x, 9, z), Blocks.BARRIER);
            }
        }
    }

    /** A small base (a stone floor, a chest of diamonds, a note block) walled in, landing 12 east. */
    private static ExactMoves.Plan base(GameTestHelper h) {
        roof(h);
        Box from = Box.of(h.getLevel().dimension(), h.absolutePos(new BlockPos(1, 1, 1)), h.absolutePos(new BlockPos(9, 6, 9)));
        ExactMoves.Plan p = ExactMoves.plan(h.getLevel(), from, EAST);
        for (int x = 1; x <= 9; x++) {
            for (int z = 1; z <= 9; z++) {
                h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
            }
        }
        h.setBlock(new BlockPos(4, 2, 4), Blocks.CHEST);
        ((Container) h.getBlockEntity(new BlockPos(4, 2, 4))).setItem(0, new ItemStack(Items.DIAMOND, 12));
        h.setBlock(new BlockPos(6, 2, 6), Blocks.NOTE_BLOCK);
        return p;
    }

    private static void saveBoth(ExactMoves.Plan p) {
        p.level.save(null, false, false);
        if (p.toLevel != p.level) {
            p.toLevel.save(null, false, false);
        }
    }

    /**
     * RL-A9e (A1.4) and its loose end: a finished move's journal says DONE on disk only once every changed chunk of both places is saved.
     * Both are saved just before the move, so the autosave right after it skips them (Minecraft saves a chunk at most every ten
     * seconds): the journal must not say DONE yet. Once they are saved it does.
     */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400000)
    public static void relocation_a_finished_move_says_done_only_once_saved(GameTestHelper h) {
        ExactMoves.Plan p = base(h);
        var server = h.getLevel().getServer();
        ExactMoves.Move[] m = new ExactMoves.Move[1];
        ExactMoves.Restore[] r = new ExactMoves.Restore[1];
        long[] movedAt = new long[1];
        h.startSequence()
                .thenWaitUntil(() -> ensure(p.ready(), "loading both places"))
                .thenExecute(p::settleLanding)
                .thenIdle(2)
                .thenExecute(() -> {
                    saveBoth(p);
                    movedAt[0] = System.currentTimeMillis();
                    m[0] = p.move();
                })
                .thenWaitUntil(() -> {
                    ensure(m[0] != null, "the move never started");
                    m[0].assertExact();
                })
                .thenExecute(() -> {
                    String id = m[0].mover.id;
                    ensure(Backups.journalOnDisk(server, id).state == RelocationJournal.State.CLEARED, "before a save the journal on disk is not DONE");
                    ensure(Backups.journal(server, id).state == RelocationJournal.State.DONE && Backups.awaitingSave(id), "while the server runs the move reads as DONE");
                    saveBoth(p); // an autosave now
                })
                .thenIdle(3)
                .thenExecute(() -> {
                    String id = m[0].mover.id;
                    if (p.level.getChunkAt(p.to.min()).isUnsaved()) { // skipped, as it was saved less than ten seconds before (a busy machine may have saved it by now)
                        ensure(Backups.journalOnDisk(server, id).state == RelocationJournal.State.CLEARED, "the journal says DONE though the landing's chunk is not saved");
                    }
                })
                .thenWaitUntil(() -> ensure(System.currentTimeMillis() - movedAt[0] > 10500, "ten seconds"))
                .thenExecute(() -> saveBoth(p))
                .thenWaitUntil(() -> ensure(!Backups.awaitingSave(m[0].mover.id), "once saved the journal is finished"))
                .thenExecute(() -> {
                    ensure(Backups.journalOnDisk(server, m[0].mover.id).state == RelocationJournal.State.DONE, "once saved the journal says DONE");
                    r[0] = m[0].restore();
                })
                .thenWaitUntil(() -> {
                    ensure(r[0] != null, "the restore never started");
                    r[0].assertExact();
                })
                .thenExecute(() -> m[0].forget())
                .thenSucceed();
    }

    /**
     * RL-A9e (A2.8): a restore that fails partway puts the block events it had taken from the landing's queue back into it; run again, it
     * brings home the scheduled tick of a block the first run had already brought home.
     */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_a_restore_that_fails_partway_keeps_the_landings_block_events(GameTestHelper h) {
        ExactMoves.Plan p = base(h);
        var server = h.getLevel().getServer();
        BlockPos note = h.absolutePos(new BlockPos(18, 2, 6)); // the note block at the landing
        ExactMoves.Move[] m = new ExactMoves.Move[1];
        Restorer[] r = new Restorer[2];
        int[] queued = {-1, -1};
        h.startSequence()
                .thenWaitUntil(() -> ensure(p.ready(), "loading both places"))
                .thenExecute(p::settleLanding)
                .thenIdle(2)
                .thenExecute(() -> m[0] = p.move())
                .thenWaitUntil(() -> {
                    ensure(m[0] != null, "the move never started");
                    m[0].assertExact();
                })
                .thenExecute(() -> {
                    try {
                        // it reads the landing with a note waiting to play there, then throws; looked at in that same tick
                        r[0] = Restorer.start(server, m[0].mover.id, 64, "gametest", x -> queued[1] = notes(p, note)).allAtOnce(x -> {
                            p.toLevel.blockEvent(note, Blocks.NOTE_BLOCK, 0, 0);
                            p.toLevel.scheduleTick(note, Blocks.NOTE_BLOCK, 5000);
                            queued[0] = notes(p, note);
                            Restorer.failAtForTest = Restorer.Phase.ENTITIES;
                        });
                    } catch (java.io.IOException e) {
                        throw new GameTestAssertException("the restore could not start: " + e);
                    }
                })
                .thenWaitUntil(() -> ensure(r[0] != null && r[0].finished(), "restoring"))
                .thenExecute(() -> {
                    Restorer.failAtForTest = null;
                    ensure(r[0].phase() == Restorer.Phase.FAILED, "the restore failed partway: " + r[0].phase());
                    try {
                        r[1] = Restorer.start(server, m[0].mover.id, 64, "gametest", null); // run again, so the places are let go
                    } catch (java.io.IOException e) {
                        throw new GameTestAssertException("the second restore could not start: " + e);
                    }
                    ensure(queued[0] == 1 && queued[1] == 1, "the note was queued at the landing (" + queued[0] + ") and is again after the failure (" + queued[1] + ")");
                })
                .thenWaitUntil(() -> ensure(r[1] != null && r[1].phase() == Restorer.Phase.DONE, "restoring again"))
                .thenExecute(() -> ensure(p.level.getBlockTicks().hasScheduledTick(note.subtract(EAST), Blocks.NOTE_BLOCK)
                        && !p.toLevel.getBlockTicks().hasScheduledTick(note, Blocks.NOTE_BLOCK), "the note block's scheduled tick is home, not at the landing"))
                .thenExecute(() -> m[0].forget())
                .thenSucceed();
    }

    private static final net.minecraft.server.level.TicketType<Integer> LOADED_ONLY =
            net.minecraft.server.level.TicketType.create("bsp_core_gametest_loaded", Integer::compare);

    /**
     * RL-A9e (A1.5): a chunk that is loaded but does not tick yet keeps its saved scheduled ticks to itself, so a move or a restore waits
     * until it ticks. A far chunk is written with a tick, unloaded, and loaded again one step short of ticking.
     */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 2400)
    public static void relocation_a_loaded_chunk_that_does_not_tick_yet_is_waited_for(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        var cp = new net.minecraft.world.level.ChunkPos(h.absolutePos(BlockPos.ZERO).offset(6400, 0, 0));
        BlockPos at = cp.getBlockAt(8, 100, 8);
        Box box = Box.of(level.dimension(), at.offset(-2, 0, -2), at.offset(2, 2, 2));
        var chunks = level.getChunkSource();
        long[] began = new long[1];
        var hold = new com.mrgregles.bsp_core.relocation.ChunkHold[]{new com.mrgregles.bsp_core.relocation.ChunkHold(level)};
        hold[0].add(box);
        // a busy server puts unloading off, and a chunk wanted again before then comes back as it is, its ticks still queued: only this event says it went
        boolean[] gone = new boolean[1];
        java.util.function.Consumer<net.minecraftforge.event.level.ChunkEvent.Unload> unloaded = e -> gone[0] |= e.getLevel() == level && e.getChunk().getPos().equals(cp);
        h.startSequence()
                .thenWaitUntil(() -> ensure(hold[0].ready(), "loading the far chunk"))
                .thenExecute(() -> {
                    // no block of new land: were it there already (stone, in a mountain), nothing would change, and the chunk and its tick not be saved
                    level.setBlock(at, Blocks.DIAMOND_BLOCK.defaultBlockState(), 2);
                    level.scheduleTick(at, Blocks.DIAMOND_BLOCK, 100_000);
                    ensure(level.getChunkAt(at).isUnsaved(), "the chunk is to be saved");
                    began[0] = level.getGameTime();
                    net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(net.minecraftforge.eventbus.api.EventPriority.NORMAL, false,
                            net.minecraftforge.event.level.ChunkEvent.Unload.class, unloaded);
                    hold[0].release();
                })
                .thenWaitUntil(() -> ensure(gone[0] && chunks.getChunkNow(cp.x, cp.z) == null && !level.areEntitiesLoaded(cp.toLong()), "unloading it"))
                .thenExecute(() -> {
                    net.minecraftforge.common.MinecraftForge.EVENT_BUS.unregister(unloaded);
                    chunks.addRegionTicket(LOADED_ONLY, cp, 0, 1);
                }) // full, not ticking
                .thenWaitUntil(() -> ensure(chunks.getChunkNow(cp.x, cp.z) != null && level.areEntitiesLoaded(cp.toLong()), "loading it again"))
                .thenIdle(5)
                .thenExecute(() -> {
                    ensure(!level.shouldTickBlocksAt(cp.toLong()) && level.getBlockState(at).is(Blocks.DIAMOND_BLOCK), "it is loaded and does not tick");
                    ensure(!queued(level, at), "its saved tick is not in the queue yet");
                    hold[0] = new com.mrgregles.bsp_core.relocation.ChunkHold(level);
                    hold[0].add(box);
                    ensure(!hold[0].ready(), "a move waits for it");
                })
                .thenWaitUntil(() -> ensure(hold[0].ready(), "it ticks"))
                .thenExecute(() -> {
                    ensure(queued(level, at), "once a move reads it, the saved tick is there (saved: " + level.getBlockTicks().hasScheduledTick(at, Blocks.DIAMOND_BLOCK)
                            + ", scheduled at " + began[0] + ", now " + level.getGameTime() + ", block " + level.getBlockState(at) + ")");
                    level.setBlock(at, Blocks.AIR.defaultBlockState(), 2);
                    hold[0].release();
                    chunks.removeRegionTicket(LOADED_ONLY, cp, 0, 1);
                })
                .thenSucceed();
    }

    /** Whether a tick waits at {@code at} in its chunk's queue, which a move reads ({@code hasScheduledTick} also says yes to one still only saved). */
    private static boolean queued(ServerLevel level, BlockPos at) {
        return level.getChunkAt(at).getBlockTicks() instanceof net.minecraft.world.ticks.LevelChunkTicks<net.minecraft.world.level.block.Block> t
                && t.getAll().anyMatch(x -> x.pos().equals(at));
    }

    private static int notes(ExactMoves.Plan p, BlockPos at) {
        return com.mrgregles.bsp_core.relocation.BlockEvents.peek(p.toLevel, p.to, at::equals).size();
    }

    /**
     * RL-A9e (A1.4): a hard crash after a move, before the world was saved: the journal on disk is unfinished, so the start-up check
     * holds both places (as for any move that did not finish) and a restore puts the base back exactly.
     */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_a_crash_before_the_save_leaves_the_move_to_restore(GameTestHelper h) {
        ExactMoves.Plan p = base(h);
        ExactMoves.Move[] m = new ExactMoves.Move[1];
        ExactMoves.Restore[] r = new ExactMoves.Restore[1];
        h.startSequence()
                .thenWaitUntil(() -> ensure(p.ready(), "loading both places"))
                .thenExecute(p::settleLanding)
                .thenIdle(2)
                .thenExecute(() -> m[0] = p.move())
                .thenWaitUntil(() -> {
                    ensure(m[0] != null, "the move never started");
                    m[0].assertExact();
                })
                .thenExecute(() -> {
                    Backups.forgetAwaiting(m[0].mover.id); // the server died: what waited for a save is gone
                    r[0] = m[0].restartAndRestore(); // the start-up check holds the move (unfinished on disk), then it is restored
                })
                .thenWaitUntil(() -> {
                    ensure(r[0] != null, "the restore never started");
                    r[0].assertBack();
                })
                .thenExecute(() -> m[0].forget())
                .thenSucceed();
    }

    /** RL-A9e (A2.6): a restore whose journal cannot be written never starts: the places are let go, the move still reads as DONE. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_a_restore_that_cannot_start_lets_go(GameTestHelper h) {
        ExactMoves.Plan p = base(h);
        var server = h.getLevel().getServer();
        ExactMoves.Move[] m = new ExactMoves.Move[1];
        ExactMoves.Restore[] r = new ExactMoves.Restore[1];
        h.startSequence()
                .thenWaitUntil(() -> ensure(p.ready(), "loading both places"))
                .thenExecute(p::settleLanding)
                .thenIdle(2)
                .thenExecute(() -> m[0] = p.move())
                .thenWaitUntil(() -> {
                    ensure(m[0] != null, "the move never started");
                    m[0].assertExact();
                })
                .thenExecute(() -> {
                    String id = m[0].mover.id;
                    Restorer.failJournalForTest = true;
                    boolean refused = false;
                    try {
                        m[0].restore();
                    } catch (GameTestAssertException e) {
                        refused = true;
                    }
                    Restorer.failJournalForTest = false;
                    ensure(refused, "the restore started though its journal could not be written");
                    ensure(!Freeze.holds(id), "a restore that never started left the places held");
                    ensure(Backups.journal(server, id).state == RelocationJournal.State.DONE, "the move still reads as DONE: " + Backups.journal(server, id).state);
                    r[0] = m[0].restore(); // and a restore after that works
                })
                .thenWaitUntil(() -> {
                    ensure(r[0] != null, "the restore never started");
                    r[0].assertExact();
                })
                .thenExecute(() -> m[0].forget())
                .thenSucceed();
    }

    /** RL-A9e (A2.9): a restore cancelled while it waits for its chunks changes nothing: the move reads as DONE and is not held. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_a_restore_cancelled_before_it_changed_anything_keeps_its_backup(GameTestHelper h) {
        ExactMoves.Plan p = base(h);
        var server = h.getLevel().getServer();
        ExactMoves.Move[] m = new ExactMoves.Move[1];
        ExactMoves.Restore[] r = new ExactMoves.Restore[1];
        h.startSequence()
                .thenWaitUntil(() -> ensure(p.ready(), "loading both places"))
                .thenExecute(p::settleLanding)
                .thenIdle(2)
                .thenExecute(() -> m[0] = p.move())
                .thenWaitUntil(() -> {
                    ensure(m[0] != null, "the move never started");
                    m[0].assertExact();
                })
                .thenExecute(() -> {
                    String id = m[0].mover.id;
                    m[0].restore(); // starts, waiting for its chunks this tick
                    ensure(Restorer.cancelWaiting(id), "the waiting restore could not be cancelled");
                    var j = Backups.journal(server, id);
                    ensure(j != null && j.state == RelocationJournal.State.DONE, "the cancelled restore left the move " + (j == null ? null : j.state));
                    ensure(!Freeze.holds(id), "the cancelled restore left the places held");
                    r[0] = m[0].restore();
                })
                .thenWaitUntil(() -> {
                    ensure(r[0] != null, "the restore never started");
                    r[0].assertExact();
                })
                .thenExecute(() -> m[0].forget())
                .thenSucceed();
    }
}
