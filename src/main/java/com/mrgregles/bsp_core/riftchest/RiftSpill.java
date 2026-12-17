package com.mrgregles.bsp_core.riftchest;

import com.mrgregles.bsp_core.api.BspTotems;
import com.mrgregles.bsp_core.team.Team;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Q66: a team's Rift Chest broken while a steal runs on one of that team's totems spills one random stack of the team's store where it
 * stood, at most three per steal. Fluids never spill. The steal is the one on this server (a steal needs its thief there).
 */
public final class RiftSpill {
    private RiftSpill() {}

    public static final int PER_CHEST = 1, PER_STEAL = 3;
    /** Stacks spilled for each running steal (its totem and thief), forgotten an hour after the first. */
    private static final Map<String, int[]> SPILLED = new HashMap<>();
    private static final Map<String, Long> FIRST = new HashMap<>();

    /** Public for the tests. */
    public static void chestBroken(ServerLevel level, BlockPos pos, UUID teamId) {
        MinecraftServer server = level.getServer();
        Optional<BspTotems.Steal> steal = stealOn(server, teamId);
        if (steal.isEmpty()) {
            return;
        }
        long now = System.currentTimeMillis();
        FIRST.entrySet().removeIf(e -> {
            if (now - e.getValue() > 3_600_000L) {
                SPILLED.remove(e.getKey());
                return true;
            }
            return false;
        });
        String key = steal.get().where() + "|" + steal.get().thief();
        int[] count = SPILLED.computeIfAbsent(key, k -> new int[1]);
        FIRST.putIfAbsent(key, now);
        if (count[0] >= PER_STEAL) {
            return;
        }
        count[0] += PER_CHEST; // counted at once, so a second chest broken before the store answers cannot spill past the cap
        List<ItemStack> spilled = new ArrayList<>();
        RiftStores.modify(server, teamId, store -> {
            List<Integer> full = new ArrayList<>();
            for (int i = 0; i < store.slots(); i++) {
                if (!store.items.get(i).isEmpty()) {
                    full.add(i);
                }
            }
            if (full.isEmpty()) {
                return false;
            }
            int slot = full.get(level.random.nextInt(full.size()));
            ItemStack out = store.items.get(slot).copy();
            spilled.add(out);
            store.items.set(slot, ItemStack.EMPTY);
            store.addLog(new RiftStore.LogLine(System.currentTimeMillis(), "", out.copyWithCount(1), out.getCount(), RiftStore.Kind.SPILL));
            return true;
        }, ok -> {
            if (ok) {
                for (ItemStack s : spilled) {
                    Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, s);
                }
            } else {
                count[0] -= PER_CHEST; // nothing came out (empty, held elsewhere, unreachable): the chest does not use up the steal's share
            }
        });
    }

    /** Test seam: what steal runs on a team's totems (null: read the totems). Restore it in a {@code finally}. */
    @javax.annotation.Nullable
    public static java.util.function.BiFunction<MinecraftServer, UUID, Optional<BspTotems.Steal>> stealProbe;

    /** A steal running on this server on a totem of any member of the team. */
    static Optional<BspTotems.Steal> stealOn(MinecraftServer server, UUID teamId) {
        if (stealProbe != null) {
            return stealProbe.apply(server, teamId);
        }
        Team team = com.mrgregles.bsp_core.team.TeamLedger.get(server).team(teamId);
        if (team == null) {
            return Optional.empty();
        }
        for (UUID member : team.members().keySet()) {
            Optional<BspTotems.Steal> s = BspTotems.beingStolen(server, member);
            if (s.isPresent()) {
                return s;
            }
        }
        return Optional.empty();
    }

    /** Test seam: forgets the spill counts. */
    public static void forgetForTest() {
        SPILLED.clear();
        FIRST.clear();
    }
}
