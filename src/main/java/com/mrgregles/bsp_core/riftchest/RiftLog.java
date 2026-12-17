package com.mrgregles.bsp_core.riftchest;

import com.mrgregles.bsp_core.network.BSPNetwork;
import com.mrgregles.bsp_core.network.RiftLogPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The Rift Chest's log (Q10): what a click on the screen changed in the store, as one line per kind of item that went in or came out,
 * and the log sent to the teammates on this server who have the LOG view open.
 */
public final class RiftLog {
    private RiftLog() {}

    /** A copy of the store's first {@code slots} slots, before a click. */
    static List<ItemStack> snapshot(RiftStore store, int slots) {
        List<ItemStack> out = new ArrayList<>(slots);
        for (int i = 0; i < slots; i++) {
            out.add(store.items.get(i).copy());
        }
        return out;
    }

    private record Delta(ItemStack kind, int[] n) {}

    /** Logs the change from {@code before} to the store now, by {@code who}: true when anything changed. */
    static boolean record(RiftStore store, List<ItemStack> before, String who, long now) {
        List<Delta> deltas = new ArrayList<>();
        for (int i = 0; i < before.size(); i++) {
            add(deltas, before.get(i), -1);
            add(deltas, store.items.get(i), 1);
        }
        boolean any = false;
        for (Delta d : deltas) {
            if (d.n[0] != 0) {
                store.addLog(new RiftStore.LogLine(now, who, d.kind, Math.abs(d.n[0]), d.n[0] > 0 ? RiftStore.Kind.PUT : RiftStore.Kind.TAKE));
                any = true;
            }
        }
        return any;
    }

    private static void add(List<Delta> deltas, ItemStack s, int sign) {
        if (s.isEmpty()) {
            return;
        }
        for (Delta d : deltas) {
            if (ItemStack.isSameItemSameTags(d.kind, s)) {
                d.n[0] += sign * s.getCount();
                return;
            }
        }
        deltas.add(new Delta(s.copyWithCount(1), new int[] {sign * s.getCount()}));
    }

    /**
     * Logs items a pipe delivered, by the player whose pipe it was ("" when they waited in the queue): onto the last line when that is
     * the same pipe and item within a minute, so a busy pipe fills one line rather than the whole log.
     */
    static void pipe(RiftStore store, ItemStack item, int count, String who, long now) {
        if (count <= 0) {
            return;
        }
        if (!store.log.isEmpty()) {
            RiftStore.LogLine last = store.log.get(store.log.size() - 1);
            if (last.kind() == RiftStore.Kind.PIPE && last.who().equals(who) && now - last.ms() < 60_000L && last.item().is(item.getItem())) {
                store.log.set(store.log.size() - 1, new RiftStore.LogLine(now, who, last.item(), last.count() + count, RiftStore.Kind.PIPE));
                return;
            }
        }
        store.addLog(new RiftStore.LogLine(now, who, item.copyWithCount(1), count, RiftStore.Kind.PIPE));
    }

    /** Sends the team's log to every player here with its LOG view open. */
    static void sendToWatchers(MinecraftServer server, UUID team, RiftStore store) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (p.containerMenu instanceof RiftChestMenu m && team.equals(m.team()) && m.logOpen()) {
                send(p, store);
            }
        }
    }

    /** Sends the team's tanks to every player here with the team's Rift Chest screen open. */
    static void sendTanks(MinecraftServer server, UUID team, RiftStore store) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (p.containerMenu instanceof RiftChestMenu m && team.equals(m.team())) {
                BSPNetwork.sendTo(p, com.mrgregles.bsp_core.network.RiftTanksPacket.of(store));
            }
        }
    }

    static void send(ServerPlayer p, RiftStore store) {
        BSPNetwork.sendTo(p, RiftLogPacket.of(store.log, System.currentTimeMillis()));
    }
}
