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

    /** Keeps this server's hold for {@code leaseSeconds} more; {@code then} gets false when it no longer holds the store (null: no answer). */
    void renew(UUID team, String server, int leaseSeconds, Consumer<Boolean> then);

    /** Writes the store, only while this server still holds it and its row is there. */
    void write(UUID team, String server, RiftStore copy, Consumer<Written> then);

    /** Lets go of this server's hold. */
    void release(UUID team, String server);

    /** The team was disbanded: its store (made if it had none) waits {@code keepDays} under its old leader. */
    void freeze(UUID team, UUID leader, int keepDays, long nowMs);

    /** The leader made a new team: their newest waiting store becomes that team's. */
    void reclaim(UUID leader, UUID newTeam);

    /** Takes out the waiting stores whose wait is over (none held open anywhere), at most a few at a time. */
    void takeDue(long nowMs, Consumer<List<Frozen>> then);

    /** A season reset: this world's own records go (the database's are cleared in the reset's own transaction). */
    void seasonReset();
}
