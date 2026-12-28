package com.mrgregles.bsp_core.relocation.run;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.relocation.machine.CoreStructure;
import com.mrgregles.bsp_core.relocation.machine.CoreStructures;
import com.mrgregles.bsp_core.relocation.machine.PartKind;
import com.mrgregles.bsp_core.relocation.machine.RelocationCoreBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Every core's jump (RL-9) and its Relocation Triggers (Q56, Q73). A trigger reads the redstone around it; the core's settings say
 * PULSE (a signal turning on) or LEVEL (at or above a strength), and ANY (one trigger is enough) or ALL (every LEVEL trigger on at
 * once, every PULSE trigger pulsed within the same 2 seconds). A charge a trigger started is cancelled, with no damage, when the
 * signal goes and the core says so. In memory only: a restart ends a charge, and the core, which saved what the charge paid, gives
 * all of it back when it loads again.
 */
@Mod.EventBusSubscriber(modid = BSPCore.MODID)
public final class RelocationRuns {
    /** ALL with PULSE triggers: every one must pulse within this many ticks. */
    public static final int PULSE_WINDOW = 40;

    private static final Map<GlobalPos, RelocationRun> RUNS = new LinkedHashMap<>();
    /** Per trigger: its last signal, and when it last turned on. */
    private static final Map<GlobalPos, int[]> SIGNAL = new HashMap<>();
    private static final Map<GlobalPos, long[]> PULSED = new HashMap<>();
    /** Per core: until when a signal waits for its machine to be read ({@link #beingRead}). */
    private static final Map<GlobalPos, Long> WAITING = new HashMap<>();
    /** Per core: whether its trigger condition held last tick (LEVEL fires as it becomes true). */
    private static final Map<GlobalPos, Boolean> HELD = new HashMap<>();

    private RelocationRuns() {}

    /** The run of the core at {@code core}, made when first asked for. */
    public static RelocationRun of(ServerLevel level, BlockPos core) {
        return RUNS.computeIfAbsent(GlobalPos.of(level.dimension(), core.immutable()), g -> new RelocationRun(level, core));
    }

    /** A player (or, with null, a trigger) starts a jump to {@code to}: null when it began, else why not. */
    @Nullable
    public static RelocationRun.Reason start(ServerLevel level, BlockPos core, @Nullable ServerPlayer player, @Nullable GlobalPos to) {
        return of(level, core).start(player, to);
    }

    /** A player cancels: half back, no damage. */
    public static void cancel(ServerLevel level, BlockPos core) {
        RelocationRun r = RUNS.get(GlobalPos.of(level.dimension(), core));
        if (r != null && (r.state() == RelocationRun.State.CHECKING || r.state() == RelocationRun.State.CHARGING)) {
            r.cancel(new RelocationRun.Reason(RelocationRun.Why.CANCELLED, 0), false, null);
        }
    }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) {
            return;
        }
        for (ServerLevel level : e.getServer().getAllLevels()) {
            for (BlockPos core : CoreStructures.cores(level)) {
                triggers(level, core);
            }
        }
        for (RelocationRun r : RUNS.values().toArray(RelocationRun[]::new)) {
            r.tick();
        }
        RUNS.values().removeIf(r -> r.state() == RelocationRun.State.IDLE && r.last() == null && !r.level.isLoaded(r.core));
    }

    private static void triggers(ServerLevel level, BlockPos core) {
        CoreStructure s = CoreStructures.last(level, core);
        if (s == null || !(level.getBlockEntity(core) instanceof RelocationCoreBlockEntity be)) {
            return;
        }
        if (be.paidFE > 0 || be.paidMB > 0) {
            of(level, core).refundAfterRestart();
        }
        List<BlockPos> triggers = s.parts(level, PartKind.TRIGGER);
        if (triggers.isEmpty()) {
            return;
        }
        long now = level.getGameTime();
        int on = 0, pulsedLately = 0;
        boolean rose = false, fresh = false;
        for (BlockPos t : triggers) {
            GlobalPos g = GlobalPos.of(level.dimension(), t);
            int signal = level.getBestNeighborSignal(t);
            fresh |= !SIGNAL.containsKey(g);
            int[] last = SIGNAL.computeIfAbsent(g, k -> new int[]{signal});
            if (signal > 0 && last[0] == 0) {
                rose = true;
                PULSED.put(g, new long[]{now});
            }
            last[0] = signal;
            if (be.levelMode ? signal >= be.triggerLevel : signal > 0) {
                on++;
            }
            long[] p = PULSED.get(g);
            if (p != null && now - p[0] <= PULSE_WINDOW) {
                pulsedLately++;
            }
        }
        GlobalPos key = GlobalPos.of(level.dimension(), core);
        boolean condition = be.levelMode ? (be.allTriggers ? on == triggers.size() : on > 0) : (be.allTriggers ? pulsedLately == triggers.size() : rose);
        boolean was = HELD.getOrDefault(key, false);
        HELD.put(key, condition);
        RelocationRun run = of(level, core);
        // review A5.8: a level already there when a trigger is first seen (after a restart, or its chunk loading) is not a signal turning on
        boolean turnedOn = condition && !was && !(be.levelMode && fresh);
        // a signal that comes while the machine is walked or its region counted again waits for that: refused, it would be lost
        Long until = WAITING.remove(key);
        if (until != null && run.state() == RelocationRun.State.IDLE && (condition || !be.levelMode)) {
            turnedOn = true;
        } else {
            until = null;
        }
        if (turnedOn && run.state() == RelocationRun.State.IDLE && !run.triedLately() && beingRead(level, core) && (until == null || now < until)) {
            WAITING.put(key, until == null ? now + RelocationRun.WALK_WAIT : until);
            return;
        }
        if (turnedOn && be.levelMode && run.state() == RelocationRun.State.IDLE && run.triedLately()) {
            HELD.put(key, false); // a start was tried less than a second ago: a level still on then starts it
        } else if (turnedOn && run.state() == RelocationRun.State.IDLE && !run.triedLately() && operatorOnline(level, be.owner())) {
            if (!be.levelMode && be.allTriggers) {
                triggers.forEach(t -> PULSED.remove(GlobalPos.of(level.dimension(), t)));
            }
            run.start(null, be.target);
        }
        // Q56: a trigger's charge stops when its signal goes, if the core says so; a pulse always goes, so only LEVEL holds a signal (RL-16)
        boolean signalNow = be.allTriggers ? on == triggers.size() : on > 0;
        if (be.cancelOnLoss && be.levelMode && run.byTrigger() && !signalNow
                && (run.state() == RelocationRun.State.CHARGING || run.state() == RelocationRun.State.CHECKING)) {
            run.cancel(new RelocationRun.Reason(RelocationRun.Why.SIGNAL_LOST, 0), false, null);
        }
    }

    /** Whether the core's machine is walked again, or its region counted: over in a moment, unless part of the region isn't loaded. */
    private static boolean beingRead(ServerLevel level, BlockPos core) {
        var c = com.mrgregles.bsp_core.relocation.region.RegionCounts.get(level, core);
        return CoreStructures.get(level, core) == null || c != null && !c.complete() && !c.waiting();
    }

    /**
     * Review A5.5: a move or a restore is about to take {@code box} (with {@code mask}, only what it holds): a core in it that is checking
     * or charging stops as on a cancel, half back, instead of landing with its whole payment due.
     */
    public static void stopInside(ServerLevel level, com.mrgregles.bsp_core.relocation.Box box, @Nullable java.util.function.Predicate<BlockPos> mask) {
        for (RelocationRun r : RUNS.values().toArray(RelocationRun[]::new)) {
            if (r.level == level && (r.state() == RelocationRun.State.CHECKING || r.state() == RelocationRun.State.CHARGING)
                    && box.contains(r.core) && (mask == null || mask.test(r.core))) {
                r.cancel(new RelocationRun.Reason(RelocationRun.Why.CANCELLED, 0), false, null);
            }
        }
    }

    /** GameTests: a restart's empty memory of what triggers read. */
    public static void forgetSignalsForTest() {
        SIGNAL.clear();
        PULSED.clear();
        HELD.clear();
        WAITING.clear();
    }

    /** GameTests: owners whose team counts as online (the test server's mock players are in no player list). */
    public static final java.util.Set<java.util.UUID> ONLINE_FOR_TESTS = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /**
     * RL-16 S10: a trigger starts a charge only while someone who may use the core (its owner, a teammate with Machines access, an
     * admin) is online, so redstone from outside cannot spend an absent team's energy.
     */
    static boolean operatorOnline(ServerLevel level, @javax.annotation.Nullable java.util.UUID owner) {
        if (owner != null && ONLINE_FOR_TESTS.contains(owner)) {
            return true;
        }
        for (net.minecraft.server.level.ServerPlayer p : level.getServer().getPlayerList().getPlayers()) {
            if (RelocationRun.mayOperate(level.getServer(), p, owner)) {
                return true;
            }
        }
        return false;
    }

    @SubscribeEvent
    public static void stopped(ServerStoppedEvent e) {
        RUNS.clear();
        SIGNAL.clear();
        PULSED.clear();
        HELD.clear();
        WAITING.clear();
    }
}
