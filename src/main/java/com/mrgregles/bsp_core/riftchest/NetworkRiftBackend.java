package com.mrgregles.bsp_core.riftchest;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.storage.NetworkStorage;
import net.minecraft.nbt.TagParser;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * The Rift Chest stores in the network's database (tables {@code rift_stores} and {@code rift_leases}): one store per team for the whole
 * network, held open by one server at a time. The store goes as SNBT, made and read on the server thread; the hold's times are the
 * database's. The server's own id is {@code storage.serverId}, which {@link NetworkStorage} adds.
 */
public final class NetworkRiftBackend implements RiftBackend {
    @Nullable
    static RiftStore parse(String data) {
        if (data == null || data.isEmpty()) {
            return new RiftStore();
        }
        try {
            return RiftStore.load(TagParser.parseTag(data));
        } catch (Exception e) {
            BSPCore.LOGGER.error("BSP-Core: a Rift Chest store could not be read; it stays as it is in the database: {}", e.toString());
            return null;
        }
    }

    @Override
    public void take(UUID team, String server, @Nullable UUID player, String playerName, int leaseSeconds, boolean create, Consumer<Take> then) {
        NetworkStorage.riftTake(team, player == null ? "" : player.toString(), playerName, leaseSeconds, create ? new RiftStore().save().toString() : null, row -> {
            if (row == null || row[3] != null && ((String) row[3]).isEmpty() && !create) {
                if (row != null && row[0] != null) {
                    NetworkStorage.riftRelease(team); // a delivery for a team with no store: nothing to hold
                }
                then.accept(Take.UNREACHABLE);
                return;
            }
            if (row[3] == null) {
                UUID who = null;
                try {
                    who = ((String) row[1]).isEmpty() ? null : UUID.fromString((String) row[1]);
                } catch (IllegalArgumentException ignored) {
                    // not a player
                }
                then.accept(new Take(null, new Holder((String) row[0], who, (String) row[2])));
                return;
            }
            RiftStore s = parse((String) row[3]);
            if (s == null) { // unreadable: never written over, never handed out
                NetworkStorage.riftRelease(team);
                then.accept(Take.UNREACHABLE);
                return;
            }
            then.accept(new Take(s, null));
        });
    }

    @Override
    public void takeForStaff(UUID team, String server, int leaseSeconds, boolean create, int graceSeconds, Consumer<Take> then) {
        UUID player = null;
        String playerName = "";
        NetworkStorage.riftTake(team, player == null ? "" : player.toString(), playerName, leaseSeconds, create ? new RiftStore().save().toString() : null, graceSeconds, row -> {
            if (row == null || row[3] != null && ((String) row[3]).isEmpty() && !create) {
                if (row != null && row[0] != null) {
                    NetworkStorage.riftRelease(team); // a delivery for a team with no store: nothing to hold
                }
                then.accept(Take.UNREACHABLE);
                return;
            }
            if (row[3] == null) {
                UUID who = null;
                try {
                    who = ((String) row[1]).isEmpty() ? null : UUID.fromString((String) row[1]);
                } catch (IllegalArgumentException ignored) {
                    // not a player
                }
                then.accept(new Take(null, new Holder((String) row[0], who, (String) row[2])));
                return;
            }
            RiftStore s = parse((String) row[3]);
            if (s == null) { // unreadable: never written over, never handed out
                NetworkStorage.riftRelease(team);
                then.accept(Take.UNREACHABLE);
                return;
            }
            then.accept(new Take(s, null));
        });
    }

    @Override
    public void renew(UUID team, String server, int leaseSeconds, Consumer<Boolean> then) {
        NetworkStorage.riftRenew(team, leaseSeconds, then);
    }

    @Override
    public void write(UUID team, String server, RiftStore copy, Consumer<Written> then) {
        NetworkStorage.riftWrite(team, copy.save().toString(), then);
    }

    @Override
    public void list(@Nullable UUID team, Consumer<List<Listed>> then) {
        NetworkStorage.riftList(team, rows -> {
            if (rows == null) {
                then.accept(null);
                return;
            }
            List<Listed> out = new ArrayList<>();
            for (String[] r : rows) {
                RiftStore s = parse(r[1]);
                if (s == null) {
                    continue; // unreadable: left as it is, never shown as empty
                }
                UUID leader = null;
                try {
                    leader = r[2] == null ? null : UUID.fromString(r[2]);
                } catch (IllegalArgumentException ignored) {
                    // not a leader
                }
                out.add(new Listed(UUID.fromString(r[0]), s, r[4] == null ? null : new Holder(r[4], null, r[5] == null ? "" : r[5]), leader,
                        leader == null ? 0 : Long.parseLong(r[3]) * 1000L));
            }
            then.accept(out);
        });
    }

    @Override
    public void writeOwing(UUID team, String server, RiftStore copy, UUID player, List<String> owed, Consumer<Written> then) {
        NetworkStorage.riftWrite(team, copy.save().toString(), player, owed, then);
    }

    @Override
    public void release(UUID team, String server) {
        NetworkStorage.riftRelease(team);
    }

    @Override
    public void freeze(UUID team, UUID leader, int keepDays, long nowMs) {
        NetworkStorage.riftFreeze(team, leader, keepDays, new RiftStore().save().toString());
    }

    @Override
    public void reclaim(UUID leader, UUID newTeam, Consumer<Boolean> then) {
        NetworkStorage.riftReclaim(leader, newTeam, then);
    }

    @Override
    public void takeDue(long nowMs, Consumer<List<Frozen>> then) {
        NetworkStorage.riftTakeDue(rows -> {
            List<Frozen> due = new ArrayList<>();
            for (String[] r : rows) {
                RiftStore s = parse(r[2]);
                try {
                    due.add(new Frozen(UUID.fromString(r[0]), UUID.fromString(r[1]), s == null ? new RiftStore() : s));
                } catch (IllegalArgumentException e) {
                    BSPCore.LOGGER.error("BSP-Core: a disbanded team's Rift Chest store had a bad id: {}", String.join(", ", r[0], r[1]));
                }
                if (s == null) {
                    BSPCore.LOGGER.error("BSP-Core: the Rift Chest store of disbanded team {} could not be read and is gone; it held: {}", r[0], r[2]);
                }
            }
            then.accept(due);
        });
    }

    @Override
    public void seasonReset() {
        // the database's stores and holds are cleared in the season reset's own transaction (MySqlStore.clearRows)
    }
}
