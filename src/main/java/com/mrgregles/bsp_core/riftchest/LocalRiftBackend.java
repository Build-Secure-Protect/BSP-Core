package com.mrgregles.bsp_core.riftchest;

import com.mrgregles.bsp_core.BSPCore;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.server.ServerLifecycleHooks;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * The Rift Chest stores kept in this world (single player, LAN, a server off the network, the GameTest world). Holds are kept in
 * memory, by this world's clock; {@link #holdElsewhere} lets a test play another server holding a store.
 */
public final class LocalRiftBackend implements RiftBackend {
    private record Lease(Holder holder, long untilMs) {}

    private final Map<UUID, Lease> leases = new HashMap<>();
    @Nullable
    private final Data memory;

    public LocalRiftBackend() {
        this.memory = null;
    }

    private LocalRiftBackend(Data memory) {
        this.memory = memory;
    }

    /** Test seam: a backend whose stores live only in memory, apart from this world's. */
    public static LocalRiftBackend inMemory() {
        return new LocalRiftBackend(new Data());
    }

    /** Test seam: another server holds {@code team}'s store open for a minute. */
    public void holdElsewhere(UUID team, String server, @Nullable UUID player, String name) {
        leases.put(team, new Lease(new Holder(server, player, name), System.currentTimeMillis() + 60_000L));
    }

    /** Test seam: {@code team}'s hold, whoever has it, is past its time (as after a database outage or a stall). */
    public void expireForTest(UUID team) {
        expireForTest(team, 1_000L);
    }

    /** Test seam: {@code team}'s hold ran out {@code msAgo} milliseconds ago. */
    public void expireForTest(UUID team, long msAgo) {
        Lease l = leases.get(team);
        if (l != null) {
            leases.put(team, new Lease(l.holder, System.currentTimeMillis() - msAgo));
        }
    }

    /** Test seam: {@code team}'s store waits for its old leader's next team (disbanded, not yet reclaimed or taken out). */
    public boolean waitingForTest(UUID team) {
        return data().frozen.containsKey(team);
    }

    private Data data() {
        if (memory != null) {
            return memory;
        }
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) {
            throw new IllegalStateException("no server");
        }
        return server.overworld().getDataStorage().computeIfAbsent(Data::load, Data::new, Data.NAME);
    }

    private boolean heldElsewhere(UUID team, String server, long now) {
        Lease l = leases.get(team);
        return l != null && l.untilMs >= now && !l.holder.server().equals(server);
    }

    @Override
    public void take(UUID team, String server, @Nullable UUID player, String playerName, int leaseSeconds, boolean create, Consumer<Take> then) {
        long now = System.currentTimeMillis();
        if (heldElsewhere(team, server, now)) {
            then.accept(new Take(null, leases.get(team).holder));
            return;
        }
        Data d = data();
        RiftStore s = d.stores.get(team);
        if (s == null && !create) {
            then.accept(Take.UNREACHABLE);
            return;
        }
        if (s == null) {
            s = new RiftStore();
            d.stores.put(team, s);
            d.setDirty();
        }
        leases.put(team, new Lease(new Holder(server, player, playerName), now + leaseSeconds * 1000L));
        then.accept(new Take(s.copy(), null));
    }

    @Override
    public void takeForStaff(UUID team, String server, int leaseSeconds, boolean create, int graceSeconds, Consumer<Take> then) {
        Lease l = leases.get(team);
        if (l != null && !l.holder.server().equals(server) && l.untilMs >= System.currentTimeMillis() - graceSeconds * 1000L) {
            then.accept(new Take(null, l.holder)); // another server's hold, in time or only a little past it
            return;
        }
        take(team, server, null, "", leaseSeconds, create, then);
    }

    @Override
    public void writeOwing(UUID team, String server, RiftStore copy, UUID player, List<String> owed, Consumer<Written> then) {
        write(team, server, copy, w -> {
            if (w == Written.OK) {
                com.mrgregles.bsp_core.storage.NetworkStorage.addPending(player, owed); // this world's records: kept with the store's write
            }
            then.accept(w);
        });
    }

    /** Test seam: the next {@code n} writes fail as a database error would. */
    public int failWrites;

    @Override
    public void renew(UUID team, String server, int leaseSeconds, Consumer<Boolean> then) {
        Lease l = leases.get(team);
        if (l != null && l.holder.server().equals(server)) { // past its time is still ours while no other server took it
            leases.put(team, new Lease(l.holder, System.currentTimeMillis() + leaseSeconds * 1000L));
            then.accept(true);
        } else {
            then.accept(false);
        }
    }

    @Override
    public void write(UUID team, String server, RiftStore copy, Consumer<Written> then) {
        if (failWrites > 0) {
            failWrites--;
            then.accept(Written.FAILED);
            return;
        }
        Lease l = leases.get(team);
        Data d = data();
        if (l == null || !l.holder.server().equals(server) || !d.stores.containsKey(team)) {
            then.accept(Written.LOST);
            return;
        }
        leases.put(team, new Lease(l.holder, System.currentTimeMillis() + RiftStores.leaseSeconds() * 1000L)); // a write renews the hold, as in MySQL
        d.stores.put(team, copy.copy());
        d.setDirty();
        then.accept(Written.OK);
    }

    @Override
    public void release(UUID team, String server) {
        Lease l = leases.get(team);
        if (l != null && l.holder.server().equals(server)) {
            leases.remove(team);
        }
    }

    @Override
    public void freeze(UUID team, UUID leader, int keepDays, long nowMs) {
        Data d = data();
        d.stores.computeIfAbsent(team, k -> new RiftStore());
        d.frozen.put(team, new Data.Wait(leader, nowMs + keepDays * 86_400_000L));
        d.setDirty();
    }

    @Override
    public void reclaim(UUID leader, UUID newTeam, Consumer<Boolean> then) {
        Data d = data();
        UUID newest = null;
        long until = Long.MIN_VALUE;
        for (var e : d.frozen.entrySet()) {
            if (e.getValue().leader().equals(leader) && e.getValue().untilMs() > until) {
                newest = e.getKey();
                until = e.getValue().untilMs();
            }
        }
        Lease held = newest == null ? null : leases.get(newest);
        if (held != null && held.untilMs >= System.currentTimeMillis()) {
            then.accept(false); // its holder's last write lands first
            return;
        }
        if (newest != null) {
            d.frozen.remove(newest);
            RiftStore s = d.stores.remove(newest);
            d.stores.put(newTeam, s == null ? new RiftStore() : s);
            leases.remove(newest);
            d.setDirty();
        }
        then.accept(true);
    }

    @Override
    public void takeDue(long nowMs, Consumer<List<Frozen>> then) {
        Data d = data();
        List<Frozen> due = new ArrayList<>();
        for (var e : new ArrayList<>(d.frozen.entrySet())) {
            UUID team = e.getKey();
            Lease l = leases.get(team);
            if (e.getValue().untilMs() <= nowMs && (l == null || l.untilMs < System.currentTimeMillis())) {
                d.frozen.remove(team);
                RiftStore s = d.stores.remove(team);
                due.add(new Frozen(team, e.getValue().leader(), s == null ? new RiftStore() : s));
            }
        }
        if (!due.isEmpty()) {
            d.setDirty();
        }
        then.accept(due);
    }

    @Override
    public void list(@Nullable UUID team, Consumer<List<Listed>> then) {
        Data d = data();
        List<Listed> out = new ArrayList<>();
        long now = System.currentTimeMillis();
        for (var e : d.stores.entrySet()) {
            if (team != null && !team.equals(e.getKey())) {
                continue;
            }
            Lease l = leases.get(e.getKey());
            Data.Wait w = d.frozen.get(e.getKey());
            out.add(new Listed(e.getKey(), e.getValue().copy(), l == null || l.untilMs < now - 300_000L ? null : l.holder, w == null ? null : w.leader(), w == null ? 0 : w.untilMs()));
        }
        then.accept(out);
    }

    @Override
    public void seasonReset() {
        Data d = data();
        d.stores.clear();
        d.frozen.clear();
        leases.clear();
        d.setDirty();
    }

    /** This world's stores and the disbanded teams' waits, saved with the overworld. */
    static final class Data extends SavedData {
        static final String NAME = BSPCore.MODID + "_rift_stores";

        record Wait(UUID leader, long untilMs) {}

        final Map<UUID, RiftStore> stores = new HashMap<>();
        final Map<UUID, Wait> frozen = new HashMap<>();

        @Override
        public CompoundTag save(CompoundTag tag) {
            ListTag list = new ListTag();
            stores.forEach((team, store) -> {
                CompoundTag e = store.save();
                e.putUUID("Team", team);
                Wait w = frozen.get(team);
                if (w != null) {
                    e.putUUID("FrozenLeader", w.leader());
                    e.putLong("FrozenUntil", w.untilMs());
                }
                list.add(e);
            });
            tag.put("Stores", list);
            return tag;
        }

        static Data load(CompoundTag tag) {
            Data d = new Data();
            for (Tag t : tag.getList("Stores", Tag.TAG_COMPOUND)) {
                CompoundTag e = (CompoundTag) t;
                UUID team = e.getUUID("Team");
                d.stores.put(team, RiftStore.load(e));
                if (e.hasUUID("FrozenLeader")) {
                    d.frozen.put(team, new Wait(e.getUUID("FrozenLeader"), e.getLong("FrozenUntil")));
                }
            }
            return d;
        }
    }
}
