package com.mrgregles.bsp_core.api;

import com.mrgregles.bsp_core.riftchest.RiftBackend;
import com.mrgregles.bsp_core.riftchest.RiftStaff;
import com.mrgregles.bsp_core.riftchest.RiftStore;
import com.mrgregles.bsp_core.riftchest.RiftStores;
import com.mrgregles.bsp_core.riftchest.RiftTank;
import com.mrgregles.bsp_core.team.Team;
import com.mrgregles.bsp_core.team.TeamLedger;
import com.mrgregles.bsp_core.team.Teams;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * The teams' Rift Chest stores for staff tools (BSP-Server Utilities' staff panel; task EC-11). Read every team's store, then change one:
 * put items back, take items out (to a player, or deleted), set a tank, set the upgrades. <b>Server thread only</b> (hand a web
 * request's call over with {@code server.execute(...)}); every callback runs on the server thread. <b>No permission is checked here</b>:
 * the caller decides who may, and passes who did it in {@code by} (at most 64 characters, e.g. {@code "Name (panel)"}). Each change
 * shows in the team's LOG as an amber staff line and in BSP-Core's log.
 * <p>
 * A change is refused while anyone has the store open, on any server ({@code in_use}, with who), and names the {@link Summary#stamp}
 * the caller read: if the store changed since, it is refused ({@code stale}) and the caller reads it again. Guard the calls
 * ({@code NoClassDefFoundError}, {@code NoSuchMethodError}) to keep working with an older BSP-Core; check {@link #VERSION} first.
 */
public final class BspRiftChest {
    private BspRiftChest() {}

    /** 1: the first version (BSP-Core after 1.32.0). */
    public static final int VERSION = 1;

    /** Who has a store open: a server id and the player there ("" when nobody: a short delivery). */
    public record OpenBy(String server, String playerName) {}

    /**
     * A tank: its fluid's registry id ("" when empty), amount and size in mB, LOCK and the fluid it keeps ("" when none), whether it holds
     * Wave Plasma, and whether its bucket slot is set to OUT.
     */
    public record Tank(String fluid, int mB, int capacityMb, boolean locked, String lockedFluid, boolean plasma, boolean out) {}

    /**
     * A team's store at a glance: the team's name ("" for a disbanded team whose store waits), the slots used and the slots it has, its
     * tanks, who has it open (null: nobody), and for a waiting store its old leader, their name and when the wait ends (epoch ms; 0 when
     * not waiting). {@code stamp} names this store as read: pass it to a change.
     */
    public record Summary(UUID team, String teamName, int used, int slots, List<Tank> tanks, @Nullable OpenBy openBy,
                          @Nullable UUID waitingFor, String waitingForName, long waitEndsMs, long stamp) {}

    /** A log line, oldest first: when (epoch ms), who, the item (one), how many, and the kind: PUT, TAKE, SPILL, PIPE, STAFF_PUT, STAFF_TAKE. */
    public record LogLine(long ms, String who, ItemStack item, int count, String kind) {}

    /**
     * One store in full: the summary, every slot it has in order (empty stacks for empty slots; copies, with their NBT), the Slot, Tank
     * and Capacity Upgrade tiers (0 to 3), and its log (the last 100 lines).
     */
    public record Detail(Summary summary, List<ItemStack> slots, int slotTier, int tankTier, int capacityTier, List<LogLine> log) {}

    /**
     * A change's answer. {@code key}: what was done ({@code put}, {@code taken}, {@code deleted}, {@code tank_set}, {@code upgrades_set})
     * or why not ({@code in_use}, {@code busy}, {@code stale}, {@code unreachable}, {@code lost}, {@code refused_item}, {@code no_room},
     * {@code bad_slot}, {@code empty_slot}, {@code no_tank}, {@code plasma}, {@code too_much}, {@code locked}, {@code bad_tier},
     * {@code items_in_rows}, {@code tank_not_empty}, {@code tank_too_full}). {@code stamp}: one to pass next: the store's stamp after the
     * change, its stamp now after a refusal that read it, else the stamp given. {@code fit}: for {@code no_room}, how many items would
     * have gone in. {@code row}: the item, slot or tank the answer is about (-1 for none). {@code openBy}: who holds it, for {@code in_use}.
     */
    public record Answer(boolean ok, String key, long stamp, int fit, int row, @Nullable OpenBy openBy) {}

    private static Answer answer(RiftStores.StaffAnswer a) {
        RiftBackend.Holder h = a.heldBy();
        return new Answer(a.ok(), a.key(), a.stamp(), a.fit(), a.row(), h == null ? null : new OpenBy(h.server(), h.playerName()));
    }

    private static Summary summary(MinecraftServer server, RiftBackend.Listed l) {
        RiftStore s = l.store();
        Team team = TeamLedger.get(server).team(l.team());
        int used = 0;
        for (int i = 0; i < s.slots(); i++) {
            used += s.items.get(i).isEmpty() ? 0 : 1;
        }
        List<Tank> tanks = new ArrayList<>();
        for (RiftTank t : s.tanks) {
            Fluid locked = t.lockedFluid();
            tanks.add(new Tank(t.getFluid().isEmpty() ? "" : String.valueOf(ForgeRegistries.FLUIDS.getKey(t.getFluid().getFluid())), t.getFluidAmount(),
                    t.getCapacity(), t.locked(), locked == null ? "" : String.valueOf(ForgeRegistries.FLUIDS.getKey(locked)), t.holdsPlasma(), t.out()));
        }
        RiftBackend.Holder h = l.heldBy();
        return new Summary(l.team(), team == null ? "" : team.name, used, s.slots(), List.copyOf(tanks), h == null ? null : new OpenBy(h.server(), h.playerName()),
                l.waitingFor(), l.waitingFor() == null ? "" : Teams.nameOf(server, l.waitingFor()), l.waitEndsMs(), RiftStores.stampOf(s));
    }

    /** Every team's store, teams first by name, waiting stores after; null when the records cannot be reached. */
    public static void stores(MinecraftServer server, Consumer<List<Summary>> then) {
        RiftStores.staffList(server, null, rows -> {
            if (rows == null) {
                then.accept(null);
                return;
            }
            List<Summary> out = new ArrayList<>();
            for (RiftBackend.Listed l : rows) {
                out.add(summary(server, l));
            }
            out.sort((a, b) -> a.teamName().isEmpty() != b.teamName().isEmpty() ? (a.teamName().isEmpty() ? 1 : -1) : a.teamName().compareToIgnoreCase(b.teamName()));
            then.accept(List.copyOf(out));
        });
    }

    /** The stamp of a team's store that was never opened (no row yet): pass it to {@link #put} to give such a team items. */
    public static long emptyStamp() {
        return RiftStores.stampOf(new RiftStore());
    }

    /** One team's store in full; null when it has none (see {@link #emptyStamp}) or the records cannot be reached. */
    public static void store(MinecraftServer server, UUID team, Consumer<Detail> then) {
        RiftStores.staffList(server, team, rows -> {
            if (rows == null || rows.isEmpty()) {
                then.accept(null);
                return;
            }
            RiftBackend.Listed l = rows.get(0);
            RiftStore s = l.store();
            List<ItemStack> slots = new ArrayList<>();
            for (int i = 0; i < s.slots(); i++) {
                slots.add(s.items.get(i).copy());
            }
            List<LogLine> log = new ArrayList<>();
            for (RiftStore.LogLine x : s.log) {
                log.add(new LogLine(x.ms(), x.who(), x.item().copy(), x.count(), x.kind().name()));
            }
            then.accept(new Detail(summary(server, l), List.copyOf(slots), s.slotTier, s.tankTier, s.capTier, List.copyOf(log)));
        });
    }

    /** Puts {@code items} into the store: all or none; the same items a player could put in. */
    public static void put(MinecraftServer server, UUID team, long stamp, List<ItemStack> items, String by, Consumer<Answer> then) {
        RiftStaff.put(server, team, stamp, List.copyOf(items), by, a -> then.accept(answer(a)));
    }

    /**
     * Takes {@code count} items (at most what the slot holds; all, when 0 or less) out of {@code slot} (from 0). With {@code toPlayer} they
     * become that player's items owed, delivered at their next login on any server, in the same write as the store ({@code taken}); with
     * null they are deleted ({@code deleted}).
     */
    public static void take(MinecraftServer server, UUID team, long stamp, int slot, int count, @Nullable UUID toPlayer, String by, Consumer<Answer> then) {
        RiftStaff.take(server, team, stamp, slot, count, toPlayer, by, a -> then.accept(answer(a)));
    }

    /**
     * Sets tank {@code tank} (from 0) to {@code mB} of {@code fluid}, or empties it with a null fluid or {@code mB} of 0. Wave Plasma is
     * never set by hand; a tank holding it can be emptied.
     */
    public static void setTank(MinecraftServer server, UUID team, long stamp, int tank, @Nullable Fluid fluid, int mB, String by, Consumer<Answer> then) {
        RiftStaff.setTank(server, team, stamp, tank, fluid, mB, by, a -> then.accept(answer(a)));
    }

    /**
     * Sets the Slot, Tank and Capacity Upgrade tiers (0 to 3 each; a Capacity tier needs a tank). Lowering one is refused while it
     * would cut off filled slots, remove a tank holding fluid, or leave a tank over its size.
     */
    public static void setUpgrades(MinecraftServer server, UUID team, long stamp, int slotTier, int tankTier, int capacityTier, String by, Consumer<Answer> then) {
        RiftStaff.setUpgrades(server, team, stamp, slotTier, tankTier, capacityTier, by, a -> then.accept(answer(a)));
    }
}
