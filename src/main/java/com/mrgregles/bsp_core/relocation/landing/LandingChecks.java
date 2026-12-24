package com.mrgregles.bsp_core.relocation.landing;

import com.mrgregles.bsp_core.BSPConfig;
import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.relocation.machine.CoreStructures;
import com.mrgregles.bsp_core.relocation.machine.RelocationCoreBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The landing checks running on this server (RL-8), one per core, stepped each tick with {@code relocation.countPerTick} blocks shared
 * among them. The core's screen starts one (RL-11), and so does the charge before it begins (RL-9). In memory only.
 */
@Mod.EventBusSubscriber(modid = BSPCore.MODID)
public final class LandingChecks {
    private static final Map<GlobalPos, LandingCheck> CHECKS = new LinkedHashMap<>();

    private LandingChecks() {}

    /** Starts a fresh check of the core at {@code core} landing on {@code beacon}; null when there is no core there. */
    @Nullable
    public static LandingCheck start(ServerLevel level, BlockPos core, GlobalPos beacon) {
        if (!(level.getBlockEntity(core) instanceof RelocationCoreBlockEntity be)) {
            return null;
        }
        GlobalPos key = GlobalPos.of(level.dimension(), core.immutable());
        LandingCheck old = CHECKS.remove(key);
        if (old != null) {
            old.cancel();
        }
        LandingCheck c = new LandingCheck(level, core, be.region(), be.facing(), be.owner(), CoreStructures.get(level, core), beacon);
        CHECKS.put(key, c);
        return c;
    }

    /** The last check of the core at {@code core}, running or done. */
    @Nullable
    public static LandingCheck get(ServerLevel level, BlockPos core) {
        return CHECKS.get(GlobalPos.of(level.dimension(), core));
    }

    /** The beacons a core may land on: its owner's and their team's, in worlds where totems may stand. */
    public static List<BeaconLedger.Beacon> beacons(ServerLevel level, BlockPos core) {
        List<BeaconLedger.Beacon> out = new ArrayList<>();
        if (level.getBlockEntity(core) instanceof RelocationCoreBlockEntity be && be.owner() != null) {
            for (BeaconLedger.Beacon b : BeaconLedger.get(level.getServer()).forOwner(level.getServer(), be.owner())) {
                if (BSPConfig.isDimensionAllowed(b.where().dimension().location())) {
                    out.add(b);
                }
            }
        }
        return out;
    }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) {
            return;
        }
        int budget = BSPConfig.getOr(BSPConfig.RELOCATION_COUNT_PER_TICK, 32768);
        for (LandingCheck c : CHECKS.values()) {
            if (budget <= 0) {
                return;
            }
            if (!c.done()) {
                budget -= c.step(budget);
            }
        }
    }

    @SubscribeEvent
    public static void stopped(ServerStoppedEvent e) {
        CHECKS.values().forEach(LandingCheck::cancel);
        CHECKS.clear();
    }
}
