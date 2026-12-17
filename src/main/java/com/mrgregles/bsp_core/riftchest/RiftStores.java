package com.mrgregles.bsp_core.riftchest;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.BSPConfig;
import com.mrgregles.bsp_core.storage.NetworkStorage;
import com.mrgregles.bsp_core.team.Team;
import com.mrgregles.bsp_core.team.Teams;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.server.ServerLifecycleHooks;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * The Rift Chest stores in use on this server (vault note "Team Ender Chest - Brief", task EC-1). One store per team for the whole
 * network; one server at a time holds it open. Here a held store is one live object that every viewer on this server shares; changes
 * are written a second after they stop, renewed while in use and let go when the last viewer leaves. Items piped in while another server
 * holds the store wait in this server's {@link RiftInbox} and are delivered every few seconds once it is free. A disbanded team's store
 * waits for its old leader's next team, then goes to the old leader as items owed. Everything here runs on the server thread.
 */
@Mod.EventBusSubscriber(modid = BSPCore.MODID)
public final class RiftStores {
    private RiftStores() {}

    public static final LocalRiftBackend LOCAL = new LocalRiftBackend();
    private static final RiftBackend NETWORK = new NetworkRiftBackend();
    @Nullable
    private static RiftBackend override;

    /** How {@link #open} went: the store (this server holds it), no team, held open on another server, or the store cannot be reached. */
    public enum Answer { OPENED, NO_TEAM, IN_USE, UNREACHABLE }

    public record Opened(Answer answer, @Nullable UUID team, @Nullable RiftStore store, @Nullable RiftBackend.Holder heldBy) {}

    /** A store this server holds, shared by its viewers here. */
    static final class Live {
        final UUID team;
        final RiftStore store;
        /** One entry per open screen, so a player with two screens open (a double click) is counted twice. */
        final List<UUID> viewers = new ArrayList<>();
        long lastTouchMs, dirtySinceMs = -1, renewAtMs;
        boolean writing;
        /** Pipes or cables changed a tank: the viewers' tank column is sent again at the next second. */
        boolean tanksChanged;
        /** A pipe line went into the log: viewers with LOG open get it again at the next second (pipes put items in every tick). */
        boolean logChanged;

        Live(UUID team, RiftStore store, long now) {
            this.team = team;
            this.store = store;
            this.lastTouchMs = now;
            this.renewAtMs = now + renewMs();
        }
    }

    private static final Map<UUID, Live> LIVE = new HashMap<>();
    /** Teams with a take under way (an open or a delivery), and what waits for it to end. */
    private static final Map<UUID, List<Runnable>> BUSY = new HashMap<>();
    private static int ticks;

    /** Closes every Rift Chest screen of the team on this server (the store was lost, changed shape, or a season ended). */
    public static BiConsumer<MinecraftServer, UUID> closeScreens = (server, team) -> {
        for (var p : server.getPlayerList().getPlayers()) {
            if (p.containerMenu instanceof RiftChestMenu m && team.equals(m.team())) {
                p.closeContainer();
            }
        }
    };

    /** When each team's store was last found held open on another server: the chest's middle light shows it for a while after. */
    private static final Map<UUID, Long> HELD_ELSEWHERE = new HashMap<>();
    /**
     * The tanks of each team's store as this server last saw them (held, delivered to or changed here): piped fluids and plasma queue
     * only while the store, as last seen, has room for them. A store never seen here queues up to the cap.
     */
    private static final Map<UUID, RiftStore> KNOWN = new HashMap<>();
    /** Teams whose last delivery moved nothing (the store full, or no tank for what waits): tried again after {@link #QUIET_MS}. */
    private static final Map<UUID, Long> QUIET_UNTIL = new HashMap<>();
    private static final long QUIET_MS = 60_000L;

    private static void remember(UUID team, RiftStore store) {
        KNOWN.put(team, store.tanksOnly());
    }
    private static final long ELSEWHERE_SHOWN_MS = 30_000L;

    /** Test seam: the backend to use (null: the database on a network server, else this world). Restore it in a {@code finally}. */
    public static void useBackend(@Nullable RiftBackend b) {
        override = b;
    }

    static RiftBackend backend() {
        return override != null ? override : NetworkStorage.countsWanted() ? NETWORK : LOCAL;
    }

    static String serverId() {
        String id = BSPConfig.getOr(BSPConfig.STORAGE_SERVER_ID, "");
        return id == null || id.isBlank() ? "local" : id;
    }

    static int leaseSeconds() {
        return BSPConfig.getOr(BSPConfig.RIFT_LEASE_SECONDS, 60);
    }

    static long renewMs() {
        return leaseSeconds() * 1000L / 3;
    }

    static long idleMs() {
        return BSPConfig.getOr(BSPConfig.RIFT_IDLE_MINUTES, 5) * 60_000L;
    }

    static int inboxStacks() {
        return BSPConfig.getOr(BSPConfig.RIFT_INBOX_STACKS, 27);
    }

    /** mB of each fluid (and of plasma) this server keeps waiting for a team (Q64: 32 buckets). */
    static int inboxMb() {
        return BSPConfig.getOr(BSPConfig.RIFT_INBOX_BUCKETS, 32) * 1000;
    }

    static int keepDays() {
        return BSPConfig.getOr(BSPConfig.RIFT_KEEP_DAYS, 30);
    }

    // ------------------------------------------------------------------ opening and viewers

    /**
     * Opens the store of {@code player}'s team for them: at once when this server already holds it, else after the hold is taken. A
     * team of one has its store too; a player with no team has none (Q61).
     */
    public static void open(MinecraftServer server, UUID player, String name, Consumer<Opened> then) {
        Team team = Teams.teamOf(server, player);
        if (team == null) {
            then.accept(new Opened(Answer.NO_TEAM, null, null, null));
            return;
        }
        UUID id = team.id;
        Live live = LIVE.get(id);
        if (live != null) {
            live.viewers.add(player);
            live.lastTouchMs = System.currentTimeMillis();
            then.accept(new Opened(Answer.OPENED, id, live.store, null));
            return;
        }
        if (BUSY.containsKey(id)) {
            BUSY.get(id).add(() -> open(server, player, name, then));
            return;
        }
        BUSY.put(id, new ArrayList<>());
        backend().take(id, serverId(), player, name, leaseSeconds(), true, take -> {
            if (take.store() != null) {
                Live l = new Live(id, take.store(), System.currentTimeMillis());
                l.viewers.add(player);
                LIVE.put(id, l);
                QUIET_UNTIL.remove(id);
                takeInbox(server, l);
                then.accept(new Opened(Answer.OPENED, id, l.store, null));
            } else {
                if (take.heldBy() != null) {
                    HELD_ELSEWHERE.put(id, System.currentTimeMillis());
                }
                then.accept(new Opened(take.unreachable() ? Answer.UNREACHABLE : Answer.IN_USE, id, null, take.heldBy()));
            }
            notBusy(id);
        });
    }

    private static void notBusy(UUID team) {
        List<Runnable> waiting = BUSY.remove(team);
        if (waiting != null) {
            waiting.forEach(Runnable::run);
        }
    }

    /** Whether someone has the team's store open: a viewer on this server, or another server found holding it lately (the chest's middle light). */
    public static boolean openAnywhere(UUID team) {
        Live l = LIVE.get(team);
        if (l != null && !l.viewers.isEmpty()) {
            return true;
        }
        Long seen = HELD_ELSEWHERE.get(team);
        return seen != null && System.currentTimeMillis() - seen < ELSEWHERE_SHOWN_MS;
    }

    /**
     * Changes the team's store without opening a screen (a Slot Upgrade, a raid spill): at once when this server holds it, else under a
     * short hold, written and let go. {@code change} answers whether it changed anything; {@code done} gets whether the change was made
     * and kept (false when the store is held elsewhere, cannot be reached, or the write failed).
     */
    public static void modify(MinecraftServer server, UUID team, java.util.function.Predicate<RiftStore> change, Consumer<Boolean> done) {
        Live l = LIVE.get(team);
        if (l != null) {
            boolean changedIt = change.test(l.store);
            if (changedIt) {
                changed(team);
            }
            done.accept(changedIt);
            return;
        }
        if (BUSY.containsKey(team)) {
            BUSY.get(team).add(() -> modify(server, team, change, done));
            return;
        }
        BUSY.put(team, new ArrayList<>());
        RiftBackend b = backend();
        b.take(team, serverId(), null, "", leaseSeconds(), true, take -> {
            RiftStore store = take.store();
            if (store == null) {
                if (take.heldBy() != null) {
                    HELD_ELSEWHERE.put(team, System.currentTimeMillis());
                }
                notBusy(team);
                done.accept(false);
                return;
            }
            if (!change.test(store)) {
                remember(team, store);
                b.release(team, serverId());
                notBusy(team);
                done.accept(false);
                return;
            }
            b.write(team, serverId(), store, written -> {
                if (written == RiftBackend.Written.OK) {
                    remember(team, store);
                }
                b.release(team, serverId());
                notBusy(team);
                done.accept(written == RiftBackend.Written.OK);
            });
        });
    }

    // ------------------------------------------------------------------ staff tools (EC-11, api/BspRiftChest)

    /**
     * A staff change's answer: {@code key} (what was done, or why not), the store's stamp after it (or as it is now, after a refusal),
     * how many items would have fitted ({@code no_room}), the row a refusal is about (an item, a slot, a tank; -1 for none) and who holds
     * the store when it is in use.
     */
    public record StaffAnswer(boolean ok, String key, long stamp, int fit, int row, @Nullable RiftBackend.Holder heldBy) {
        public static StaffAnswer done(String key) {
            return new StaffAnswer(true, key, 0, 0, -1, null);
        }

        public static StaffAnswer no(String key) {
            return new StaffAnswer(false, key, 0, 0, -1, null);
        }

        public StaffAnswer row(int row) {
            return new StaffAnswer(ok, key, stamp, fit, row, heldBy);
        }

        public StaffAnswer fit(int fit) {
            return new StaffAnswer(ok, key, stamp, fit, row, heldBy);
        }

        StaffAnswer stamp(long stamp) {
            return new StaffAnswer(ok, key, stamp, fit, row, heldBy);
        }
    }

    /**
     * A store's stamp: a hash of everything it holds (slots, tanks, upgrades, log). Any change moves it; a staff edit naming an older
     * stamp is refused, so a panel never writes over a change it has not seen.
     */
    public static long stampOf(RiftStore store) {
        try {
            // hashed as saved and read back, so a store fresh from the database and one just changed here give the same stamp
            byte[] h = java.security.MessageDigest.getInstance("SHA-1").digest(store.copy().save().toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
            long v = 0;
            for (int i = 0; i < 8; i++) {
                v = v << 8 | (h[i] & 0xFF);
            }
            return v & Long.MAX_VALUE;
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Who has a store open on this server, as a holder: this server and the first viewer. */
    private static RiftBackend.Holder heldHere(MinecraftServer server, Live l) {
        UUID who = l.viewers.isEmpty() ? null : l.viewers.get(0);
        return new RiftBackend.Holder(serverId(), who, who == null ? "" : Teams.nameOf(server, who));
    }

    /** Every store, or {@code team}'s, for staff tools: a store held on this server is shown as it is here (newer than its last write). Null when unreachable. */
    public static void staffList(MinecraftServer server, @Nullable UUID team, Consumer<List<RiftBackend.Listed>> then) {
        backend().list(team, rows -> {
            if (rows == null) {
                then.accept(null);
                return;
            }
            List<RiftBackend.Listed> out = new ArrayList<>();
            for (RiftBackend.Listed r : rows) {
                Live l = LIVE.get(r.team());
                out.add(l == null ? r : new RiftBackend.Listed(r.team(), l.store.copy(), heldHere(server, l), r.waitingFor(), r.waitEndsMs()));
            }
            then.accept(out);
        });
    }

    /** Items a staff change takes out for a player: owed to them in the same write as the store's (both land or neither). */
    public record StaffOwed(UUID player, List<ItemStack> items) {}

    /** How long past its time another server's hold still refuses a staff change: that server may only be cut off from the database. */
    static final int STAFF_GRACE_SECONDS = 300;

    /** Staff changes waiting behind another take of the same team: answered {@code unreachable} if a season reset or a stop drops them. */
    private record StaffWait(long stamp, Consumer<StaffAnswer> done) {}
    private static final Map<UUID, List<StaffWait>> STAFF_WAITING = new HashMap<>();

    /** Answers every waiting staff change {@code unreachable} (the takes they waited behind are being dropped). */
    private static void dropStaffWaiting() {
        List<StaffWait> all = new ArrayList<>();
        STAFF_WAITING.values().forEach(all::addAll);
        STAFF_WAITING.clear();
        for (StaffWait w : all) {
            w.done().accept(StaffAnswer.no("unreachable").stamp(w.stamp()));
        }
    }

    public static void staffEdit(MinecraftServer server, UUID team, long stamp, java.util.function.Function<RiftStore, StaffAnswer> change, Consumer<StaffAnswer> done) {
        staffEdit(server, team, stamp, change, null, done);
    }

    /**
     * A staff change to {@code team}'s store (79, 84): refused while anyone has it open (here, or on another server whose hold is in time
     * or less than {@link #STAFF_GRACE_SECONDS} past it: {@code in_use} with who), while this server is letting it go ({@code busy}: try
     * again in a second), or when its stamp is not {@code stamp} ({@code stale}). Otherwise {@code change} runs on the store under a short
     * hold; a refusal it answers changes nothing, a change is written (with {@code owing}'s items owed in the same write) and only then
     * answered. A refusal made without reading the store answers {@code stamp} as it was given. {@code done} runs on the server thread.
     */
    public static void staffEdit(MinecraftServer server, UUID team, long stamp, java.util.function.Function<RiftStore, StaffAnswer> change,
                                 @Nullable java.util.function.Supplier<StaffOwed> owing, Consumer<StaffAnswer> done) {
        Live l = LIVE.get(team);
        if (l != null) {
            StaffAnswer a = l.viewers.isEmpty() ? StaffAnswer.no("busy") : new StaffAnswer(false, "in_use", 0, 0, -1, heldHere(server, l));
            done.accept(a.stamp(stampOf(l.store)));
            return;
        }
        if (BUSY.containsKey(team)) {
            StaffWait w = new StaffWait(stamp, done);
            STAFF_WAITING.computeIfAbsent(team, k -> new ArrayList<>()).add(w);
            BUSY.get(team).add(() -> {
                List<StaffWait> waiting = STAFF_WAITING.get(team);
                if (waiting != null && waiting.remove(w)) {
                    if (waiting.isEmpty()) {
                        STAFF_WAITING.remove(team);
                    }
                    staffEdit(server, team, stamp, change, owing, done);
                }
            });
            return;
        }
        BUSY.put(team, new ArrayList<>());
        RiftBackend b = backend();
        boolean exists = com.mrgregles.bsp_core.team.TeamLedger.get(server).team(team) != null;
        b.takeForStaff(team, serverId(), leaseSeconds(), exists, STAFF_GRACE_SECONDS, take -> {
            RiftStore store = take.store();
            if (store == null) {
                notBusy(team);
                done.accept((take.heldBy() != null ? new StaffAnswer(false, "in_use", 0, 0, -1, take.heldBy()) : StaffAnswer.no("unreachable")).stamp(stamp));
                return;
            }
            long now = stampOf(store);
            StaffAnswer a = now != stamp ? StaffAnswer.no("stale") : change.apply(store);
            if (!a.ok()) {
                remember(team, store);
                b.release(team, serverId());
                notBusy(team);
                done.accept(a.stamp(now));
                return;
            }
            StaffOwed owed = owing == null ? null : owing.get();
            Consumer<RiftBackend.Written> written = w -> {
                b.release(team, serverId());
                notBusy(team);
                if (w == RiftBackend.Written.OK) {
                    remember(team, store);
                    done.accept(a.stamp(stampOf(store)));
                } else {
                    done.accept(StaffAnswer.no(w == RiftBackend.Written.LOST ? "lost" : "unreachable").stamp(now));
                }
            };
            if (owed != null && !owed.items().isEmpty()) {
                List<String> snbt = new ArrayList<>();
                for (ItemStack s : owed.items()) {
                    snbt.add(s.save(new CompoundTag()).toString());
                }
                b.writeOwing(team, serverId(), store, owed.player(), snbt, written);
            } else {
                b.write(team, serverId(), store, written);
            }
        });
    }

    /** The store of {@code team} if this server holds it now. */
    @Nullable
    public static RiftStore live(UUID team) {
        Live l = LIVE.get(team);
        return l == null ? null : l.store;
    }

    /**
     * The store of {@code team} as this server knows it without asking the database: the live one while held here, else the tiers and
     * tanks last seen here (items not kept). Null when this server has not seen it. Read only (the Jade lines): never change it.
     */
    @Nullable
    static RiftStore seen(UUID team) {
        RiftStore live = live(team);
        return live != null ? live : KNOWN.get(team);
    }

    /** A viewer did something: their screen stays open. */
    public static void touch(UUID team, UUID player) {
        Live l = LIVE.get(team);
        if (l != null && l.viewers.contains(player)) {
            l.lastTouchMs = System.currentTimeMillis();
        }
    }

    /** The store changed: it is written a second after the changes stop. */
    public static void changed(UUID team) {
        Live l = LIVE.get(team);
        if (l != null && l.dirtySinceMs < 0) {
            l.dirtySinceMs = System.currentTimeMillis();
        }
    }

    /** A viewer closed their screen (or left): once nobody here looks at it, the store is written and let go. */
    public static void viewerLeft(MinecraftServer server, UUID team, UUID player) {
        Live l = LIVE.get(team);
        if (l != null) {
            l.viewers.remove(player);
            if (l.viewers.isEmpty()) {
                settle(server, l);
            }
        }
    }

    // ------------------------------------------------------------------ pipes

    /**
     * Piped items for a team's store (the Item Adapter, task EC-5): straight into the store while this server holds it, else queued for
     * delivery. Returns what is left (forbidden items, or no room). {@code stack} is not changed.
     */
    public static ItemStack offer(MinecraftServer server, UUID team, ItemStack stack, boolean simulate) {
        return offer(server, team, stack, simulate, null);
    }

    /** As {@link #offer(MinecraftServer, UUID, ItemStack, boolean)}, logging what goes straight in as piped by {@code by} (a port's pipe). */
    public static ItemStack offer(MinecraftServer server, UUID team, ItemStack stack, boolean simulate, @Nullable String by) {
        if (stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        if (!RiftRules.allowed(stack)) {
            return stack;
        }
        Live l = LIVE.get(team);
        if (l != null) {
            ItemStack left = l.store.insert(stack, simulate);
            if (!simulate && left.getCount() < stack.getCount()) {
                if (by != null) {
                    RiftLog.pipe(l.store, stack, stack.getCount() - left.getCount(), by, System.currentTimeMillis());
                    l.logChanged = true;
                }
                changed(team);
            }
            return left;
        }
        return RiftInbox.get(server).add(team, stack, inboxStacks(), simulate);
    }

    /**
     * Piped fluid for a team's store (the Fluid Adapter, task EC-7): straight into its tanks while this server holds it, else queued (up
     * to {@link #inboxMb()} of each fluid). Plasma never comes in this way. Returns the mB taken.
     */
    public static int offerFluid(MinecraftServer server, UUID team, net.minecraftforge.fluids.FluidStack fluid, boolean simulate) {
        if (fluid.isEmpty() || RiftTank.isPlasma(fluid)) {
            return 0;
        }
        if (fluid.getFluid() instanceof net.minecraft.world.level.material.FlowingFluid flowing && flowing.getSource() != fluid.getFluid()) {
            fluid = new net.minecraftforge.fluids.FluidStack(flowing.getSource(), fluid.getAmount(), fluid.getTag()); // flowing water is kept as water
        }
        Live l = LIVE.get(team);
        if (l != null) {
            int took = l.store.fill(fluid, simulate);
            if (!simulate && took > 0) {
                l.tanksChanged = true;
                changed(team);
            }
            return took;
        }
        int cap = inboxMb();
        RiftStore known = KNOWN.get(team);
        if (known != null) { // no more waits than the store, as last seen, has room for
            cap = Math.min(cap, known.fill(new net.minecraftforge.fluids.FluidStack(fluid, Integer.MAX_VALUE), true));
        }
        return RiftInbox.get(server).addFluid(team, fluid, cap, simulate);
    }

    /** mB of plasma a Plasma Cable may bring the team's store this second: room in its plasma tank while held here, else room in the queue. */
    public static int plasmaRoom(MinecraftServer server, UUID team) {
        Live l = LIVE.get(team);
        if (l != null) {
            return l.store.plasmaRoom();
        }
        RiftInbox inbox = RiftInbox.get(server);
        int room = inbox.plasmaRoom(team, inboxMb());
        RiftStore known = KNOWN.get(team);
        return known == null ? room : Math.min(room, Math.max(0, known.plasmaRoom() - inbox.plasmaWaiting(team)));
    }

    /** Plasma from a Plasma Cable on a Fluid Adapter (Q17), with its powers: into the store held here, else queued. Returns the mB taken. */
    public static int offerPlasma(MinecraftServer server, UUID team, int mB, @Nullable int[] offered, @Nullable long[][] mob) {
        if (mB <= 0) {
            return 0;
        }
        Live l = LIVE.get(team);
        if (l != null) {
            int took = l.store.addPlasma(mB, offered, mob);
            if (took > 0) {
                l.tanksChanged = true;
                changed(team);
            }
            return took;
        }
        int room = plasmaRoom(server, team);
        if (room < mB) {
            mob = mob == null || room <= 0 ? null : com.mrgregles.bsp_core.plasma.MobPlasma.scaled(mob, room / (double) mB);
            mB = room;
        }
        return mB <= 0 ? 0 : RiftInbox.get(server).addPlasma(team, mB, offered, mob, inboxMb());
    }

    /** Fluids and plasma waiting for {@code team} moved into {@code store}: what each took, to come off the queue once kept. */
    private record FluidsMoved(List<net.minecraftforge.fluids.FluidStack> sent, int[] taken, int plasma) {
        boolean any() {
            return plasma > 0 || java.util.Arrays.stream(taken).anyMatch(n -> n > 0);
        }
    }

    private static FluidsMoved moveFluids(RiftInbox inbox, UUID team, RiftStore store) {
        List<net.minecraftforge.fluids.FluidStack> sent = inbox.fluids(team);
        int[] taken = new int[sent.size()];
        for (int i = 0; i < sent.size(); i++) {
            taken[i] = store.fill(sent.get(i), false);
        }
        RiftInbox.Taken p = inbox.peekPlasma(team, Math.min(inbox.plasmaWaiting(team), store.plasmaRoom()));
        int plasma = p.mB() > 0 ? store.addPlasma(p.mB(), p.offered(), p.mob()) : 0;
        return new FluidsMoved(sent, taken, plasma);
    }

    private static void fluidsDelivered(RiftInbox inbox, UUID team, FluidsMoved m) {
        inbox.deliveredFluids(team, m.sent(), m.taken());
        inbox.deliveredPlasma(team, m.plasma());
    }

    /** Moves what waits in the inbox straight into a store this server holds. */
    private static void takeInbox(MinecraftServer server, Live l) {
        RiftInbox inbox = RiftInbox.get(server);
        if (!inbox.waiting(l.team)) {
            return;
        }
        List<ItemStack> waiting = inbox.lockForDelivery(l.team);
        int[] taken = new int[waiting.size()];
        boolean any = false;
        long now = System.currentTimeMillis();
        for (int i = 0; i < waiting.size(); i++) {
            taken[i] = waiting.get(i).getCount() - l.store.insert(waiting.get(i), false).getCount();
            RiftLog.pipe(l.store, waiting.get(i), taken[i], "", now);
            any |= taken[i] > 0;
        }
        if (!any) {
            inbox.unlock(l.team); // a full store: nothing written for it every 5 s
        } else {
            inbox.delivered(l.team, taken);
            l.logChanged = true;
        }
        FluidsMoved fm = moveFluids(inbox, l.team, l.store);
        if (fm.any()) {
            fluidsDelivered(inbox, l.team, fm);
            l.tanksChanged = true;
        }
        if (any || fm.any()) {
            changed(l.team);
        }
    }

    /** Delivers every team's waiting items whose store is free: public for the tests. */
    public static void deliverAll(MinecraftServer server) {
        RiftInbox inbox = RiftInbox.get(server);
        long now = System.currentTimeMillis();
        for (UUID team : inbox.teams()) {
            Live l = LIVE.get(team);
            if (l != null) {
                takeInbox(server, l);
            } else if (!BUSY.containsKey(team) && now >= QUIET_UNTIL.getOrDefault(team, 0L)) {
                deliver(server, team);
            }
        }
    }

    private static void deliver(MinecraftServer server, UUID team) {
        BUSY.put(team, new ArrayList<>());
        RiftBackend b = backend();
        // a team that still exists gets its store made if it has none; a gone team's items only go to a store that is there (one waiting
        // for its old leader), never to a new one nobody could open
        boolean exists = com.mrgregles.bsp_core.team.TeamLedger.get(server).team(team) != null;
        b.take(team, serverId(), null, "", leaseSeconds(), exists, take -> {
            RiftStore store = take.store();
            if (store == null) {
                if (take.heldBy() != null) {
                    HELD_ELSEWHERE.put(team, System.currentTimeMillis());
                } else if (!exists) {
                    QUIET_UNTIL.put(team, System.currentTimeMillis() + QUIET_MS); // a gone team with no store waiting: asked again a minute later, not every 5 s
                }
                notBusy(team); // held elsewhere or unreachable: the items keep waiting
                return;
            }
            RiftInbox inbox = RiftInbox.get(server);
            List<ItemStack> waiting = inbox.lockForDelivery(team);
            int[] taken = new int[waiting.size()];
            boolean any = false;
            long now = System.currentTimeMillis();
            for (int i = 0; i < waiting.size(); i++) {
                taken[i] = waiting.get(i).getCount() - store.insert(waiting.get(i), false).getCount();
                RiftLog.pipe(store, waiting.get(i), taken[i], "", now);
                any |= taken[i] > 0;
            }
            FluidsMoved fm = moveFluids(inbox, team, store);
            any |= fm.any();
            if (!any) {
                remember(team, store);
                QUIET_UNTIL.put(team, System.currentTimeMillis() + QUIET_MS); // nothing fits: no hold taken for it every 5 s
                inbox.unlock(team);
                b.release(team, serverId());
                notBusy(team);
                return;
            }
            b.write(team, serverId(), store, written -> {
                if (written == RiftBackend.Written.OK) {
                    inbox.delivered(team, taken);
                    fluidsDelivered(inbox, team, fm);
                    remember(team, store);
                    QUIET_UNTIL.remove(team);
                } else {
                    inbox.unlock(team);
                }
                b.release(team, serverId());
                notBusy(team);
            });
        });
    }

    // ------------------------------------------------------------------ writing and letting go

    /** Writes a held store; once nobody here looks at it and nothing is left to write, lets it go. */
    private static void settle(MinecraftServer server, Live l) {
        if (l.writing) {
            return; // the write's answer settles it again
        }
        if (LIVE.get(l.team) != l) {
            return; // forgotten meanwhile (a season reset, a stop): a newer store of the team is not this one's to let go
        }
        if (l.dirtySinceMs < 0) {
            if (l.viewers.isEmpty()) {
                remember(l.team, l.store);
                backend().release(l.team, serverId());
                LIVE.remove(l.team);
            }
            return;
        }
        RiftBackend b = backend();
        l.writing = true;
        l.dirtySinceMs = -1;
        b.write(l.team, serverId(), l.store.copy(), written -> {
            l.writing = false;
            if (written == RiftBackend.Written.LOST) {
                lost(server, l);
                return;
            }
            if (written == RiftBackend.Written.FAILED && l.dirtySinceMs < 0) {
                l.dirtySinceMs = System.currentTimeMillis(); // kept here and written again next second: nothing is dropped over a database blip
            }
            if (l.viewers.isEmpty() && written == RiftBackend.Written.OK) {
                settle(server, l);
            }
        });
    }

    /** The hold was lost (a server stalled past it): this server's copy may be out of date, so it is dropped and its screens closed. */
    private static void lost(MinecraftServer server, Live l) {
        BSPCore.LOGGER.error("BSP-Core: this server lost its hold on Rift Chest store {}; its screens here are closed and changes since the last save are not kept", l.team);
        if (LIVE.get(l.team) == l) {
            LIVE.remove(l.team);
            KNOWN.remove(l.team); // out of date: the next delivery reads it again
        }
        closeScreens.accept(server, l.team);
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || ++ticks % 20 != 0) {
            return;
        }
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) {
            return;
        }
        secondTick(server, System.currentTimeMillis());
        if (ticks % 100 == 0) {
            deliverAll(server);
        }
        if (ticks % 12_000 == 0) {
            sweep(server, System.currentTimeMillis());
        }
    }

    /** Once a second: idle screens close, changes are written, holds in use are renewed. Public for the tests. */
    public static void secondTick(MinecraftServer server, long now) {
        for (var e : new ArrayList<>(RECLAIMS.entrySet())) {
            if (now >= e.getValue().nextMs()) {
                RECLAIMS.remove(e.getKey());
                reclaim(e.getKey(), e.getValue().leader(), e.getValue().tries());
            }
        }
        for (Live l : new ArrayList<>(LIVE.values())) {
            if (l.tanksChanged) {
                l.tanksChanged = false;
                RiftLog.sendTanks(server, l.team, l.store);
            }
            if (l.logChanged) {
                l.logChanged = false;
                RiftLog.sendToWatchers(server, l.team, l.store);
            }
            // renewed first and even while a write runs: a store changed every second (a pipe feeding it) starts a write every second
            if (LIVE.get(l.team) == l && now >= l.renewAtMs) {
                l.renewAtMs = now + renewMs();
                backend().renew(l.team, serverId(), leaseSeconds(), held -> {
                    if (Boolean.FALSE.equals(held) && LIVE.get(l.team) == l) {
                        lost(server, l); // another server holds it now: this copy must not be served or written
                    }
                });
            }
            if (l.writing) {
                continue;
            }
            if (!l.viewers.isEmpty() && now - l.lastTouchMs > idleMs()) {
                l.viewers.clear();
                closeScreens.accept(server, l.team);
            }
            if (l.viewers.isEmpty() || (l.dirtySinceMs >= 0 && now - l.dirtySinceMs >= 1000)) {
                settle(server, l);
            }
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity().getServer() == null) {
            return;
        }
        for (Live l : new ArrayList<>(LIVE.values())) {
            if (l.viewers.removeIf(v -> v.equals(event.getEntity().getUUID())) && l.viewers.isEmpty()) {
                settle(event.getEntity().getServer(), l);
            }
        }
    }

    /** Before the database's work is finished for the stop: every held store written and let go (HIGH, so it is queued first). */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onServerStopping(ServerStoppingEvent event) {
        RiftBackend b = backend();
        for (Live l : new ArrayList<>(LIVE.values())) {
            if (l.dirtySinceMs >= 0 || l.writing) {
                b.write(l.team, serverId(), l.store.copy(), written -> {});
            }
            b.release(l.team, serverId());
        }
        LIVE.clear();
        dropStaffWaiting(); // staff changes waiting on the takes dropped here are answered, never left hanging
        BUSY.clear();
    }

    // ------------------------------------------------------------------ teams, waits and seasons

    /**
     * Called by {@link Teams} as a team is disbanded: its store waits for the leader's next team (Q62). A store open here is closed and
     * written first; the storage thread keeps that order, so the waiting store is the last one seen here.
     */
    public static void teamDisbanded(MinecraftServer server, UUID team, UUID leader) {
        Live l = LIVE.get(team);
        if (l != null) {
            closeScreens.accept(server, team);
            l.viewers.clear();
            settle(server, l);
        }
        backend().freeze(team, leader, keepDays(), System.currentTimeMillis());
    }

    /** Called by {@link Teams} as a team is made: the leader's waiting store, if any, becomes its store (tried again while a server still holds it). */
    public static void teamCreated(MinecraftServer server, UUID team, UUID leader) {
        reclaim(team, leader, 0);
    }

    /** Waiting reclaims: the new team, its leader, the tries so far and when to try next. */
    private record Reclaim(UUID leader, int tries, long nextMs) {}
    private static final Map<UUID, Reclaim> RECLAIMS = new HashMap<>();
    /** Every 5 s for three minutes, well past a hold's time; after that the store keeps waiting and goes to the leader at the end of its wait. */
    private static final int RECLAIM_TRIES = 36;

    private static void reclaim(UUID team, UUID leader, int tries) {
        backend().reclaim(leader, team, done -> {
            if (Boolean.TRUE.equals(done)) {
                RECLAIMS.remove(team);
            } else if (tries + 1 >= RECLAIM_TRIES) {
                RECLAIMS.remove(team);
                BSPCore.LOGGER.warn("Rift Chest: leader {}'s waiting store could not be given to their new team {}; it waits for them as before", leader, team);
            } else {
                RECLAIMS.put(team, new Reclaim(leader, tries + 1, System.currentTimeMillis() + 5_000L));
            }
        });
    }

    /** Disbanded teams' stores past their wait: items to the old leader as items owed, fluids lost. Public for the tests (any clock). */
    public static void sweep(MinecraftServer server, long nowMs) {
        backend().takeDue(nowMs, due -> {
            for (RiftBackend.Frozen f : due) {
                List<String> owed = new ArrayList<>();
                for (ItemStack s : f.store().contents()) {
                    owed.add(s.save(new CompoundTag()).toString());
                }
                if (!owed.isEmpty()) {
                    NetworkStorage.addPending(f.leader(), owed);
                }
                BSPCore.LOGGER.info("Rift Chest: disbanded team {}'s store went to its old leader {} ({} stack(s){})", f.team(), f.leader(), owed.size(),
                        f.store().tanks.stream().allMatch(x -> x.getFluid().isEmpty()) ? "" : "; its fluids are gone");
            }
        });
    }

    /** A season reset on this server: every store here closed and forgotten, the inbox emptied, this world's records cleared. */
    public static void seasonReset(MinecraftServer server) {
        for (UUID team : new ArrayList<>(LIVE.keySet())) {
            closeScreens.accept(server, team);
        }
        LIVE.clear();
        dropStaffWaiting(); // staff changes waiting on the takes dropped here are answered, never left hanging
        BUSY.clear();
        HELD_ELSEWHERE.clear();
        KNOWN.clear();
        QUIET_UNTIL.clear();
        RECLAIMS.clear();
        RiftInbox.get(server).clear();
        backend().seasonReset();
    }

    /** Test seam: forgets every store held here without writing (after a test swapped the backend). */
    public static void forgetAllForTest() {
        RECLAIMS.clear();
        LIVE.clear();
        STAFF_WAITING.clear();
        BUSY.clear();
        KNOWN.clear();
        QUIET_UNTIL.clear();
    }
}
