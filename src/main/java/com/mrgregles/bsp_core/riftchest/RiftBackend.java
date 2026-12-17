package com.mrgregles.bsp_core.riftchest;

import javax.annotation.Nullable;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Where the Rift Chest stores are kept: the network's database ({@link NetworkRiftBackend}) or this world ({@link LocalRiftBackend}).
 * Every answer comes back on the server thread. A store is held open by one server at a time (its lease); only that server writes it.
 */
public interface RiftBackend {
    /** Who holds a store open: a server, and the player there (none for a short pipe delivery). */
    record Holder(String server, @Nullable UUID player, String playerName) {}

    /** The answer to {@link #take}: the store (this server holds it now), or who holds it, or that it cannot be reached. */
    record Take(@Nullable RiftStore store, @Nullable Holder heldBy) {
        public static final Take UNREACHABLE = new Take(null, null);

        public boolean unreachable() {
            return store == null && heldBy == null;
        }
    }

    /** A disbanded team's store whose wait is over, taken out of the records: its items go to the old leader. */
    record Frozen(UUID team, UUID leader, RiftStore store) {}

    /** How a write went: kept; refused because this server no longer holds the store (or its row is gone); or failed (the database). */
    enum Written { OK, LOST, FAILED }

    /**
     * Holds the team's store open for this server for {@code leaseSeconds} unless another server holds it, and reads it. With
     * {@code create} a team with no store gets an empty one; without it (a queue delivery) a missing store answers as unreachable.
     */
    void take(UUID team, String server, @Nullable UUID player, String playerName, int leaseSeconds, boolean create, Consumer<Take> then);

    /** Keeps this server's hold for {@code leaseSeconds} more, even past its time while no other server took it; {@code then} gets false when it no longer holds the store (null: no answer). */
    void renew(UUID team, String server, int leaseSeconds, Consumer<Boolean> then);

    /** Writes the store, only while this server still holds it (no other server took it) and its row is there; renews the hold. */
    void write(UUID team, String server, RiftStore copy, Consumer<Written> then);

    /**
     * A take for a staff change: as {@link #take}, but another server's hold still counts until {@code graceSeconds} past its time (its
     * server may only be cut off from the database, with players in the store).
     */
    void takeForStaff(UUID team, String server, int leaseSeconds, boolean create, int graceSeconds, Consumer<Take> then);

    /** As {@link #write}, and {@code owed} (SNBT stacks) becomes {@code player}'s items owed together with it: both or neither. */
    void writeOwing(UUID team, String server, RiftStore copy, UUID player, List<String> owed, Consumer<Written> then);

    /** Lets go of this server's hold. */
    void release(UUID team, String server);

    /** The team was disbanded: its store (made if it had none) waits {@code keepDays} under its old leader. */
    void freeze(UUID team, UUID leader, int keepDays, long nowMs);

    /** The leader made a new team: their newest waiting store becomes that team's. {@code then}: true when done or none waits, false while a server still holds it in time (try again). */
    void reclaim(UUID leader, UUID newTeam, Consumer<Boolean> then);

    /** Takes out the waiting stores whose wait is over (none held open anywhere), at most a few at a time. */
    void takeDue(long nowMs, Consumer<List<Frozen>> then);

    /**
     * A store as staff tools see it, read without a hold: who holds it now (null: nobody), and for a disbanded team's waiting store its
     * old leader and when the wait ends (epoch ms; 0 when not waiting).
     */
    record Listed(UUID team, RiftStore store, @Nullable Holder heldBy, @Nullable UUID waitingFor, long waitEndsMs) {}

    /** Every store, or only {@code team}'s; {@code then} gets null when the records cannot be reached. */
    void list(@Nullable UUID team, Consumer<List<Listed>> then);

    /** A season reset: this world's own records go (the database's are cleared in the reset's own transaction). */
    void seasonReset();
}
