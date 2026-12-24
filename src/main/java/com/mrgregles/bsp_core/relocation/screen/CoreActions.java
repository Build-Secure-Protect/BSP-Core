package com.mrgregles.bsp_core.relocation.screen;

import com.mrgregles.bsp_core.relocation.landing.BeaconLedger;
import com.mrgregles.bsp_core.relocation.landing.LandingChecks;
import com.mrgregles.bsp_core.relocation.machine.RelocationCoreBlockEntity;
import com.mrgregles.bsp_core.relocation.region.Region;
import com.mrgregles.bsp_core.relocation.region.Shape;
import com.mrgregles.bsp_core.relocation.run.RelocationRun;
import com.mrgregles.bsp_core.relocation.run.RelocationRuns;
import com.mrgregles.bsp_core.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.List;

/**
 * What the core's screen can do (RL-11), checked on the server whatever the client sent: only someone who may operate the core
 * (Q57), within 8 blocks of it. The region can't change while a jump is checking or charging.
 */
public final class CoreActions {
    public enum Action { REFRESH, SHAPE, SIZE, OFFSET, TARGET, CHECK, START, CANCEL, MODE, LEVEL, ANY_ALL, LOSS, TAKE_BEACON }

    private CoreActions() {}

    /** RL-16 S14: a core starts at most one landing check a second from its screen (each may read and hold many chunks). */
    private static final java.util.Map<net.minecraft.core.GlobalPos, Long> LAST_CHECK = new java.util.concurrent.ConcurrentHashMap<>();

    private static boolean checkAllowed(ServerLevel level, net.minecraft.core.BlockPos core) {
        net.minecraft.core.GlobalPos key = net.minecraft.core.GlobalPos.of(level.dimension(), core);
        long now = level.getGameTime();
        Long last = LAST_CHECK.get(key);
        if (last != null && now - last < 20 && now >= last) {
            return false;
        }
        LAST_CHECK.put(key, now);
        return true;
    }

    /** Whether {@code player} may use the core at {@code core} from where they stand. */
    public static boolean may(ServerPlayer player, BlockPos core) {
        return player.level() instanceof ServerLevel sl && sl.getBlockEntity(core) instanceof RelocationCoreBlockEntity be
                && player.distanceToSqr(core.getCenter()) <= 8 * 8 && RelocationRun.mayOperate(sl.getServer(), player, be.owner());
    }

    /**
     * Applies {@code action} ({@code a}, {@code b}: which size or offset and by how much, which beacon, which shape). Returns a refusal
     * from a start, or null.
     */
    @Nullable
    public static RelocationRun.Reason apply(ServerPlayer player, BlockPos core, Action action, int a, int b) {
        if (!may(player, core) || !(player.level() instanceof ServerLevel level) || !(level.getBlockEntity(core) instanceof RelocationCoreBlockEntity be)) {
            return null;
        }
        RelocationRun run = RelocationRuns.of(level, core);
        boolean busy = run.state() != RelocationRun.State.IDLE;
        Region r = be.region();
        switch (action) {
            case SHAPE -> {
                if (!busy && a >= 0 && a < Shape.values().length) {
                    be.setRegion(new Region(Shape.values()[a], r.a(), r.b(), r.c(), r.right(), r.up(), r.back()));
                }
            }
            case SIZE -> {
                if (!busy) {
                    int[] z = {r.a(), r.b(), r.c()};
                    if (a >= 0 && a < 3) {
                        z[a] += Math.max(-64, Math.min(64, b));
                        be.setRegion(new Region(r.shape(), z[0], z[1], z[2], r.right(), r.up(), r.back()));
                    }
                }
            }
            case OFFSET -> {
                if (!busy) {
                    int[] o = {r.right(), r.up(), r.back()};
                    if (a >= 0 && a < 3) {
                        o[a] += Math.max(-64, Math.min(64, b));
                        be.setRegion(new Region(r.shape(), r.a(), r.b(), r.c(), o[0], o[1], o[2]));
                    }
                }
            }
            case TARGET -> {
                List<BeaconLedger.Beacon> list = LandingChecks.beacons(level, core);
                // RL-16 U12: the pick names the beacon's place; a list changed since the screen's last look still finds it
                if (!busy && b != 0 && (a < 0 || a >= list.size() || Long.hashCode(list.get(a).where().pos().asLong()) != b)) {
                    a = -1;
                    for (int k = 0; k < list.size(); k++) {
                        if (Long.hashCode(list.get(k).where().pos().asLong()) == b) {
                            a = k;
                            break;
                        }
                    }
                }
                if (!busy && a >= 0 && a < list.size()) {
                    be.target = list.get(a).where();
                    be.setChanged();
                    if (checkAllowed(level, core)) {
                        LandingChecks.start(level, core, be.target);
                    }
                }
            }
            case CHECK -> {
                if (be.target != null && !busy && checkAllowed(level, core)) {
                    LandingChecks.start(level, core, be.target);
                }
            }
            case START -> {
                if (run.triedLately()) { // review A5.4: a start reads as much as a check
                    return new RelocationRun.Reason(RelocationRun.Why.BUSY, 0);
                }
                return RelocationRuns.start(level, core, player, be.target);
            }
            case CANCEL -> RelocationRuns.cancel(level, core);
            case MODE -> {
                be.levelMode = a == 1; // a choice, not a toggle (RL-16 U5)
                be.setChanged();
            }
            case LEVEL -> {
                be.triggerLevel = Math.max(1, Math.min(15, be.triggerLevel + (b < 0 ? -1 : 1)));
                be.setChanged();
            }
            case ANY_ALL -> {
                be.allTriggers = a == 1;
                be.setChanged();
            }
            case LOSS -> {
                be.cancelOnLoss = !be.cancelOnLoss;
                be.setChanged();
            }
            case TAKE_BEACON -> {
                if (com.mrgregles.bsp_core.relocation.run.RelocationOwners.takeHeld(level.getServer(), be)) {
                    player.getInventory().placeItemBackInInventory(new ItemStack(ModBlocks.LANDING_BEACON.get()));
                }
            }
            default -> {
            }
        }
        return null;
    }
}
