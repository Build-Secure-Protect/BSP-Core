package com.mrgregles.bsp_core.gametest;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.gametest.RiftPipeGameTests.R;
import com.mrgregles.bsp_core.relocation.Box;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.Collection;

/**
 * GameTests for links between other mods' machines after a jump (docs/TESTING.md, relocation parts 58 and 59): Nuclear Science teleporters
 * and Ballistix silos. Both need {@code -PwithPipes -PwithMore} with the mods named; without them they pass as skipped.
 */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class RelocationFarLinksGameTests {
    private static final String EMPTY = "empty";
    private static final Vec3i EAST = new Vec3i(12, 0, 0);

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new GameTestAssertException(what);
        }
    }

    private static ExactMoves.Plan plan(GameTestHelper h) {
        ExactMoves.Plan p = ExactMoves.plan(h.getLevel(), Box.of(h.getLevel().dimension(), h.absolutePos(new BlockPos(1, 1, 1)), h.absolutePos(new BlockPos(9, 6, 9))), EAST);
        for (int x = 1; x <= 9; x++) {
            for (int z = 1; z <= 9; z++) {
                h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
            }
        }
        return p;
    }

    private static void lead(GameTestHelper h, BlockPos from, BlockPos toAbs) {
        Object be = h.getBlockEntity(from);
        R.call(R.get(be, "destination"), "setValue", toAbs);
        R.call(R.get(be, "dimension"), "setValue", h.getLevel().dimension().location());
    }

    private static BlockPos leads(ServerLevel level, BlockPos abs) {
        return (BlockPos) R.call(R.get(level.getBlockEntity(abs), "destination"), "getValue");
    }

    /** Inside the base one teleporter leads to the other, before and after; one outside that led into the base still leads to the old spot. */
    @GameTest(template = EMPTY, batch = "relocation_links_nuclear", timeoutTicks = 800)
    public static void relocation_nuclear_science_teleporters_lead_where_they_should(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_nuclear_science_teleporters_lead_where_they_should", "nuclearscience")) {
            return;
        }
        ServerLevel level = h.getLevel();
        ExactMoves.Plan plan = plan(h);
        BlockPos a = new BlockPos(3, 2, 3), b = new BlockPos(6, 2, 6), unset = new BlockPos(3, 2, 7), outside = new BlockPos(11, 2, 5);
        for (BlockPos p : new BlockPos[]{a, b, unset, outside}) {
            h.setBlock(p, RiftPipeGameTests.block("nuclearscience:teleporter"));
        }
        BlockPos at = h.absolutePos(b), out = h.absolutePos(outside), none = leads(level, h.absolutePos(unset));
        lead(h, a, at);
        lead(h, outside, at);
        ExactMoves.moveOrStop(h, plan, null, 5, null, 0, m -> {
            check(at.offset(EAST).equals(leads(level, h.absolutePos(a).offset(EAST))), "the one inside leads to the other's landing: " + leads(level, h.absolutePos(a).offset(EAST)));
            check(at.equals(leads(level, out)), "the one outside leads to the old spot: " + leads(level, out));
            check(((ResourceLocation) R.call(R.get(level.getBlockEntity(h.absolutePos(a).offset(EAST)), "dimension"), "getValue")).equals(level.dimension().location()), "in this world");
            BlockPos still = leads(level, h.absolutePos(unset).offset(EAST));
            check(still.equals(none) || still.equals(h.absolutePos(unset).offset(EAST)), "one set to nothing leads nowhere: " + none + " then " + still);
        }, () -> {
            check(at.equals(leads(level, h.absolutePos(a))) && at.equals(leads(level, out)), "both lead home after the restore");
            h.setBlock(outside, Blocks.AIR);
        });
    }

    private static Collection<?> silos(ServerLevel level, int frequency) {
        Capability<?> registry = (Capability<?>) R.getStatic(R.cls("ballistix.registers.BallistixCapabilities"), "SILO_REGISTRY");
        Object list = level.getServer().overworld().getCapability(registry).orElseThrow(IllegalStateException::new);
        return (Collection<?>) R.call(list, "getSilosForFrequency", frequency);
    }

    /** The list a laser designator reads names a silo at its landing, not at the old place, and at home again after a restore. */
    @GameTest(template = EMPTY, batch = "relocation_links_ballistix", timeoutTicks = 800)
    public static void relocation_a_ballistix_silo_is_found_at_the_landing(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_a_ballistix_silo_is_found_at_the_landing", "ballistix")) {
            return;
        }
        ServerLevel level = h.getLevel();
        ExactMoves.Plan plan = plan(h);
        BlockPos silo = new BlockPos(5, 2, 5), at = h.absolutePos(silo);
        h.setBlock(silo, RiftPipeGameTests.block("ballistix:vls"));
        int frequency = 4711;
        ExactMoves.moveOrStop(h, plan, null, 5, () -> {
            R.call(R.get(h.getBlockEntity(silo), "frequency"), "setValue", frequency);
            check(silos(level, frequency).contains(at), "the silo is on the list: " + silos(level, frequency));
        }, 0, m -> check(silos(level, frequency).contains(at.offset(EAST)) && !silos(level, frequency).contains(at),
                "the list names the landing only: " + silos(level, frequency)), () -> {
            check(silos(level, frequency).contains(at) && !silos(level, frequency).contains(at.offset(EAST)), "and home again: " + silos(level, frequency));
            h.setBlock(silo, Blocks.AIR);
        });
    }

    /**
     * Ballistix's list names no world. With a silo at the same coordinates in the Nether, the entry stays when the overworld's jumps away
     * or is broken, and goes with the last of them.
     */
    @GameTest(template = EMPTY, batch = "relocation_links_ballistix_worlds", timeoutTicks = 1600)
    public static void relocation_a_silo_in_another_world_stays_on_ballistixs_list(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_a_silo_in_another_world_stays_on_ballistixs_list", "ballistix")) {
            return;
        }
        ServerLevel level = h.getLevel(), nether = level.getServer().getLevel(net.minecraft.world.level.Level.NETHER);
        int up = 235 - h.absolutePos(BlockPos.ZERO).getY(); // high up: a height both worlds have
        ExactMoves.Plan plan = ExactMoves.plan(level, Box.of(level.dimension(), h.absolutePos(new BlockPos(1, up + 1, 1)), h.absolutePos(new BlockPos(9, up + 6, 9))), EAST);
        BlockPos silo = new BlockPos(5, up + 2, 5), at = h.absolutePos(silo), landing = at.offset(EAST);
        var block = RiftPipeGameTests.block("ballistix:vls").defaultBlockState();
        int frequency = 4712;
        var hold = new com.mrgregles.bsp_core.relocation.ChunkHold(nether);
        hold.add(new Box(nether.dimension(), at, at));
        ExactMoves.Move[] m = new ExactMoves.Move[1];
        ExactMoves.Restore[] r = new ExactMoves.Restore[1];
        h.startSequence()
                .thenWaitUntil(() -> check(plan.ready() && hold.ready(), "loading the places"))
                .thenExecute(plan::settleLanding)
                .thenExecute(() -> {
                    level.setBlockAndUpdate(at, block);
                    nether.setBlockAndUpdate(at, block);
                })
                .thenIdle(5)
                .thenExecute(() -> {
                    R.call(R.get(level.getBlockEntity(at), "frequency"), "setValue", frequency);
                    R.call(R.get(nether.getBlockEntity(at), "frequency"), "setValue", frequency);
                    check(silos(level, frequency).contains(at), "both are on the list, as one: " + silos(level, frequency));
                    m[0] = plan.move();
                })
                .thenWaitUntil(() -> check(m[0] != null && m[0].mover.finished(), "moving"))
                .thenExecute(() -> {
                    check(silos(level, frequency).contains(at) && silos(level, frequency).contains(landing), "after the jump, the Nether's and the landed one: " + silos(level, frequency));
                    r[0] = m[0].restore();
                })
                .thenWaitUntil(() -> check(r[0] != null && r[0].restorer.finished(), "restoring"))
                .thenExecute(() -> {
                    check(silos(level, frequency).contains(at) && !silos(level, frequency).contains(landing), "home again: " + silos(level, frequency));
                    level.setBlockAndUpdate(at, Blocks.AIR.defaultBlockState());
                    check(silos(level, frequency).contains(at), "the overworld's broken, the Nether's stays: " + silos(level, frequency));
                    nether.setBlockAndUpdate(at, Blocks.AIR.defaultBlockState());
                    check(!silos(level, frequency).contains(at), "both broken, none left: " + silos(level, frequency));
                    hold.release();
                    m[0].forget();
                })
                .thenSucceed();
    }

    private static Object offThread(java.util.function.Supplier<Object> ask) {
        try { // the server thread waits here, as one that is stopping: it hands out no chunks
            return java.util.concurrent.CompletableFuture.supplyAsync(ask).get(5, java.util.concurrent.TimeUnit.SECONDS);
        } catch (java.util.concurrent.TimeoutException e) {
            throw new GameTestAssertException("MFFS waits for the server thread");
        } catch (Exception e) {
            throw new GameTestAssertException("MFFS failed off the server thread: " + e);
        }
    }

    /** MFFS answers a world generation thread (a mob of new land) without waiting for the server thread, and with the right answer. */
    @GameTest(template = EMPTY, batch = "relocation_links_mffs", timeoutTicks = 200)
    public static void mffs_answers_off_the_server_thread_without_waiting(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "mffs_answers_off_the_server_thread_without_waiting", "mffs")) {
            return;
        }
        BlockPos matrix = new BlockPos(5, 2, 5), power = new BlockPos(5, 2, 6);
        h.setBlock(matrix, RiftPipeGameTests.block("mffs:interdiction_matrix"));
        Object be = h.getBlockEntity(matrix);
        java.lang.invoke.MethodHandle nearest;
        try { // by its exact types: listing the class's methods would load the client's classes
            nearest = java.lang.invoke.MethodHandles.lookup().findStatic(R.cls("dev.su5ed.mffs.util.Fortron"), "getNearestInterdictionMatrix",
                    java.lang.invoke.MethodType.methodType(R.cls("dev.su5ed.mffs.api.security.InterdictionMatrix"), net.minecraft.world.level.Level.class, BlockPos.class));
        } catch (ReflectiveOperationException e) {
            throw new GameTestAssertException("MFFS is not the version known: " + e);
        }
        java.util.function.Supplier<Object> asASpawnDoes = () -> {
            try {
                return String.valueOf((Object) nearest.invoke((net.minecraft.world.level.Level) h.getLevel(), h.absolutePos(matrix)));
            } catch (Throwable e) {
                throw new IllegalStateException(e);
            }
        };
        h.startSequence()
                .thenIdle(5)
                .thenExecute(() -> {
                    check(Boolean.FALSE.equals(offThread(() -> R.call(be, "isActive"))), "unpowered, it is off");
                    check("null".equals(offThread(asASpawnDoes)), "no matrix that is on is near");
                    h.setBlock(power, Blocks.REDSTONE_BLOCK);
                })
                .thenIdle(5)
                .thenExecute(() -> {
                    check(Boolean.TRUE.equals(R.call(be, "isActive")), "powered, it is on for the server thread");
                    check(Boolean.TRUE.equals(offThread(() -> R.call(be, "isActive"))), "and off it");
                    offThread(asASpawnDoes);
                    h.setBlock(power, Blocks.AIR);
                    h.setBlock(matrix, Blocks.AIR);
                })
                .thenSucceed();
    }

    /** The exact copy leaves out Zero Core's wish to be drawn again (event 1 0 on an Extreme Reactors part), and nothing else that waits. */
    @GameTest(template = EMPTY, batch = "relocation_links_zerocore", timeoutTicks = 100)
    public static void relocation_the_exact_copy_leaves_out_a_redraw_only(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_the_exact_copy_leaves_out_a_redraw_only", "bigreactors")) {
            return;
        }
        ServerLevel level = h.getLevel();
        BlockPos port = h.absolutePos(new BlockPos(5, 2, 5)), note = port.east(2);
        var block = RiftPipeGameTests.block("bigreactors:basic_turbinefluidport_forge_active");
        level.setBlockAndUpdate(port, block.defaultBlockState());
        level.setBlockAndUpdate(note, Blocks.NOTE_BLOCK.defaultBlockState());
        Box box = Box.of(level.dimension(), port.offset(-1, -1, -1), note.offset(1, 1, 1));
        h.runAfterDelay(5, () -> {
            java.util.function.LongSupplier waiting = () -> com.mrgregles.bsp_core.relocation.ExactCopy.take(level, box, null).entries.keySet().stream()
                    .filter(k -> k.startsWith("event ")).count();
            check(waiting.getAsLong() == 0, "none at the start: " + waiting.getAsLong());
            level.blockEvent(port, block, 1, 0);
            check(waiting.getAsLong() == 0, "a redraw is left out: " + waiting.getAsLong());
            level.blockEvent(port, block, 2, 0);
            level.blockEvent(note, Blocks.NOTE_BLOCK, 1, 0);
            check(waiting.getAsLong() == 2, "another event of the port's, and another block's, are seen: " + waiting.getAsLong());
            h.setBlock(new BlockPos(5, 2, 5), Blocks.AIR);
            h.setBlock(new BlockPos(7, 2, 5), Blocks.AIR);
            h.succeed();
        });
    }
}
