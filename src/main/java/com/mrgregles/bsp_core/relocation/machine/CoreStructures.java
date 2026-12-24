package com.mrgregles.bsp_core.relocation.machine;

import com.mrgregles.bsp_core.BSPConfig;
import com.mrgregles.bsp_core.BSPCore;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Every loaded Relocation Core's walk over its machine (RL-6). A core walks again when it loads, when a part is placed or broken next to
 * its machine, when a chunk its last walk missed is loaded, and when a team changes (not every second); the cores walking share
 * {@code relocation.walkPerTick} blocks a server tick evenly. A change during a walk starts another once that one is done, so a machine
 * changed over and over still finishes its walks; until then the last finished walk stands ({@link #last}; RL-A9h). Kept in memory
 * only: nothing to save, a core walks again after a restart.
 */
@Mod.EventBusSubscriber(modid = BSPCore.MODID)
public final class CoreStructures {
    /** A core's walks: the last finished one, the one going on, and whether to walk again after it. */
    private static final class Walks {
        @Nullable
        CoreStructure done, now;
        boolean again;

        boolean near(BlockPos pos) {
            if (holds(pos)) {
                return true;
            }
            for (Direction d : Direction.values()) {
                if (holds(pos.relative(d))) {
                    return true;
                }
            }
            return false;
        }

        private boolean holds(BlockPos pos) {
            return done != null && done.contains(pos) || now != null && now.contains(pos);
        }
    }

    private static final Map<ResourceKey<Level>, Map<BlockPos, Walks>> BY_LEVEL = new HashMap<>();

    /** For a test: blocks walked a tick in place of the setting's (0: the setting's); a setting below its own least is put right by its file's watcher. */
    public static int walkPerTickForTest;

    private CoreStructures() {}

    private static Map<BlockPos, Walks> of(Level level) {
        return BY_LEVEL.computeIfAbsent(level.dimension(), k -> new LinkedHashMap<>());
    }

    /** The core whose lower half is at {@code core} walks its machine again. */
    public static void dirty(Level level, BlockPos core) {
        if (level instanceof ServerLevel sl && sl.getBlockState(core).getBlock() instanceof RelocationCoreBlock) {
            BlockPos base = RelocationCoreBlock.base(sl.getBlockState(core), core).immutable();
            Walks w = of(level).computeIfAbsent(base, k -> new Walks());
            if (w.now == null) {
                w.now = new CoreStructure(sl, base);
            } else {
                w.again = true;
            }
        }
    }

    public static void forget(Level level, BlockPos core) {
        if (!level.isClientSide) {
            of(level).remove(core);
        }
    }

    /** A part was placed or broken at {@code pos}: every core whose machine holds it or a block beside it walks again. */
    public static void touched(Level level, BlockPos pos) {
        if (!(level instanceof ServerLevel sl)) {
            return;
        }
        BlockState here = sl.getBlockState(pos);
        if (here.getBlock() instanceof RelocationCoreBlock && here.getValue(RelocationCoreBlock.HALF) == DoubleBlockHalf.LOWER) {
            dirty(sl, pos);
        }
        for (BlockPos core : cores(level)) {
            Walks w = of(level).get(core);
            if (w != null && !core.equals(pos) && w.near(pos)) {
                dirty(sl, core);
            }
        }
    }

    /** The cores loaded in {@code level} (lower halves). */
    public static java.util.List<BlockPos> cores(Level level) {
        return new java.util.ArrayList<>(of(level).keySet());
    }

    /** The walk of the core at {@code core} (lower half) over its machine as it stands now; null while it walks or if there is none. */
    @Nullable
    public static CoreStructure get(Level level, BlockPos core) {
        Walks w = of(level).get(core);
        return w != null && w.now == null ? w.done : null;
    }

    /** The last finished walk of the core at {@code core}, even while it walks again; null before its first one is done. */
    @Nullable
    public static CoreStructure last(Level level, BlockPos core) {
        Walks w = of(level).get(core);
        return w == null ? null : w.done;
    }

    /** The core a joined part belongs to: the one nearest along its walk; when two are equally near, none. */
    @Nullable
    public static BlockPos owner(Level level, BlockPos part) {
        BlockPos best = null;
        int bestDist = Integer.MAX_VALUE;
        boolean tie = false;
        for (Walks w : of(level).values()) {
            CoreStructure s = w.done;
            CoreStructure.Node n = s != null ? s.nodes().get(part) : null;
            if (n == null) {
                continue;
            }
            if (n.kind() == PartKind.CORE) {
                return s.core;
            }
            if (n.dist() < bestDist) {
                best = s.core;
                bestDist = n.dist();
                tie = false;
            } else if (n.dist() == bestDist) {
                tie = true;
            }
        }
        return tie ? null : best;
    }

    private record Walking(ServerLevel level, Walks walks) {}

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) {
            return;
        }
        java.util.List<Walking> walking = new java.util.ArrayList<>();
        boolean look = e.getServer().getTickCount() % 10 == 0;
        for (ServerLevel level : e.getServer().getAllLevels()) {
            Map<BlockPos, Walks> map = BY_LEVEL.get(level.dimension());
            if (map == null) {
                continue;
            }
            if (look) {
                for (Map.Entry<BlockPos, Walks> w : java.util.List.copyOf(map.entrySet())) {
                    if (w.getValue().now == null && w.getValue().done != null && w.getValue().done.moreToSee(level)) {
                        dirty(level, w.getKey());
                    }
                }
            }
            for (Walks w : map.values()) {
                if (w.now != null) {
                    walking.add(new Walking(level, w));
                }
            }
        }
        int budget = walkPerTickForTest > 0 ? walkPerTickForTest : BSPConfig.getOr(BSPConfig.RELOCATION_WALK_PER_TICK, 4096);
        while (budget > 0 && !walking.isEmpty()) { // an even share each; what the short walks leave goes round again
            int share = Math.max(1, budget / walking.size());
            for (Walking w : java.util.List.copyOf(walking)) {
                if (budget <= 0) {
                    break;
                }
                CoreStructure s = w.walks.now;
                budget -= Math.max(1, s.step(w.level, Math.min(share, budget)));
                if (s.complete()) {
                    walking.remove(w);
                    finished(w.level, w.walks, s);
                }
            }
        }
    }

    private static void finished(ServerLevel level, Walks w, CoreStructure s) {
        w.done = s;
        w.now = w.again ? new CoreStructure(level, s.core) : null;
        w.again = false;
        if (level.getBlockEntity(s.core) instanceof RelocationCoreBlockEntity be) {
            level.sendBlockUpdated(s.core, be.getBlockState(), be.getBlockState(), 2); // the public screen's size may have changed
        }
    }

    /** Someone joined or left a team: which parts join a core may have changed (RL-A9h). */
    @SubscribeEvent
    public static void teamChanged(com.mrgregles.bsp_core.api.event.TeamEvent e) {
        if (e instanceof com.mrgregles.bsp_core.api.event.TeamEvent.Joined || e instanceof com.mrgregles.bsp_core.api.event.TeamEvent.Left) {
            for (ServerLevel level : e.getServer().getAllLevels()) {
                cores(level).forEach(c -> dirty(level, c));
            }
        }
    }

    @SubscribeEvent
    public static void stopped(ServerStoppedEvent e) {
        BY_LEVEL.clear();
        walkPerTickForTest = 0;
    }
}
