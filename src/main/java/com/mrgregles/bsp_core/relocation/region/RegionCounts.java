package com.mrgregles.bsp_core.relocation.region;

import com.mrgregles.bsp_core.BSPConfig;
import com.mrgregles.bsp_core.BSPCore;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Every loaded Relocation Core's region count (RL-7): started when the core loads or its region is changed, walked
 * {@code relocation.countPerTick} cells a server tick shared by all cores, then kept up to date from every block change
 * ({@link #changed}, called from {@code LevelChunk.setBlockState}). In memory only.
 */
@Mod.EventBusSubscriber(modid = BSPCore.MODID)
public final class RegionCounts {
    private static final Map<ResourceKey<Level>, Map<BlockPos, RegionCount>> BY_LEVEL = new HashMap<>();

    private RegionCounts() {}

    private static Map<BlockPos, RegionCount> of(Level level) {
        return BY_LEVEL.computeIfAbsent(level.dimension(), k -> new LinkedHashMap<>());
    }

    /** Starts a fresh count of the region of the core at {@code core} (lower half). */
    public static void start(Level level, BlockPos core, Direction facing, Region region) {
        if (!level.isClientSide) {
            of(level).put(core.immutable(), new RegionCount(core, facing, region));
        }
    }

    public static void forget(Level level, BlockPos core) {
        if (!level.isClientSide) {
            of(level).remove(core);
        }
    }

    /** The count of the core at {@code core} (finished or not), or null. */
    @Nullable
    public static RegionCount get(Level level, BlockPos core) {
        return of(level).get(core);
    }

    /** A block changed at {@code pos} (server side): every region holding it updates its count and pylons. */
    public static void changed(Level level, BlockPos pos, BlockState old, BlockState now) {
        if (!(level instanceof ServerLevel sl)) {
            return;
        }
        Map<BlockPos, RegionCount> map = BY_LEVEL.get(level.dimension());
        if (map == null || map.isEmpty()) {
            return;
        }
        for (RegionCount c : map.values()) {
            if (c.holds(pos)) {
                c.changed(sl, pos, old, now);
            }
        }
    }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) {
            return;
        }
        int budget = BSPConfig.getOr(BSPConfig.RELOCATION_COUNT_PER_TICK, 32768);
        for (ServerLevel level : e.getServer().getAllLevels()) {
            Map<BlockPos, RegionCount> map = BY_LEVEL.get(level.dimension());
            if (map == null) {
                continue;
            }
            for (RegionCount c : map.values()) {
                if (budget <= 0) {
                    return;
                }
                if (!c.complete()) {
                    budget -= c.step(level, budget);
                }
            }
        }
    }

    @SubscribeEvent
    public static void stopped(ServerStoppedEvent e) {
        BY_LEVEL.clear();
    }
}
