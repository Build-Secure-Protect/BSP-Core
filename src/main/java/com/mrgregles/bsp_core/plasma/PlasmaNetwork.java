package com.mrgregles.bsp_core.plasma;

import com.mrgregles.bsp_core.BSPConfig;
import com.mrgregles.bsp_core.projector.TotemCableBlock;
import com.mrgregles.bsp_core.totem.TotemUpgrades.Buff;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The work an interface group does once a second, run by its master block:
 * <ol>
 *   <li>find the group (touching interfaces, lowest position first, up to the limit; the rest are refused),</li>
 *   <li>claim the extractor extractors the group touches and add up their flow and powers,</li>
 *   <li>follow the cables from every member to the projectors on them, counting repeaters,</li>
 *   <li>move plasma from the extractors to each projector: a repeater passes {@code plasma.repeaterPressure} of it.</li>
 * </ol>
 * Cables are followed every second. Where a chunk is loaded the blocks are read; where it is not, the walk goes on through what it
 * last saw there (its run memory, saved with the block that owns the network), so a run through chunks nobody holds keeps working and
 * no chunk is ever loaded by the walk. Nothing on a run can change while its chunk is unloaded, and a loaded block is read again
 * every second, so a cut is seen as soon as its chunk is loaded.
 */
public final class PlasmaNetwork {
    public static final int SEARCH_LIMIT = 900;
    /** Where the last walk stopped at the limit with more of the run behind: the map shows it. */
    private final Set<BlockPos> cutAt = new HashSet<>();

    /** A receiver (projector or charger) reached by cable: how many repeaters are between it and the group, whether the run is within reach, and the last cable before it. */
    public record Found(BlockPos projector, int repeaters, boolean inReach, @javax.annotation.Nullable BlockPos via, int cap) {
    }

    /** Something a group draws plasma from each second: an extractor under a totem, or a Tank Port giving out of its tank. */
    public interface Reservoir {
        int flow();

        int tank();

        int drain(int mB);

        boolean claim(BlockPos by);

        PlasmaAccess access();

        int[] offered();

        /** Whether everything this reservoir gives is a Mob Chamber power's plasma (a Tank Extractor set to a mob pool). */
        default boolean sendsMob() {
            return false;
        }

        /** Takes up to {@code mB} like {@link #drain(int)}; what of it was a Mob Chamber power's plasma is added to {@code mob} ({@link MobPlasma}). */
        default int drain(int mB, long[][] mob) {
            return drain(mB);
        }

        @javax.annotation.Nullable
        BlockPos totemPos();

        int cloak();

        /**
         * The totem whose Anchor travels with this reservoir's plasma, in its own world, with who owned and could edit it: an extractor
         * under a totem names its own; a source that got it through a link or a tank passes it on.
         */
        @javax.annotation.Nullable
        default Anchor anchor() {
            return null;
        }
    }

    private final net.minecraft.world.level.block.entity.BlockEntity home;
    @javax.annotation.Nullable
    private final PlasmaInterfaceBlockEntity iface;
    /** Set for a network that pushes from one reservoir out of one block (a Tank Port) instead of an interface group. */
    @javax.annotation.Nullable
    private final Reservoir source;
    private java.util.function.Predicate<BlockPos> receiverFilter = p -> true;
    private final Map<BlockPos, Found> routes = new LinkedHashMap<>();
    /** The cable or repeater each searched node was reached from, so a delivering run can be walked back and lit. */
    private final Map<BlockPos, BlockPos> parents = new HashMap<>();
    private final Set<BlockPos> cables = new HashSet<>();
    // what the last tick worked out, for the interface screen
    private List<BlockPos> clusterAll = List.of();
    private final Map<BlockPos, Integer> extractorFlow = new HashMap<>(), lastFlow = new HashMap<>(), lastDelivered = new HashMap<>();
    /** Set once this network has walked its run, so a group member that is no longer the master may forget its memory. */
    private boolean walked;
    /**
     * Set for a block saved before the run memory existed (no "Run" tag): its first walk reads unloaded chunks as the old full cable
     * check did, once, so a remote run it fed before the update is remembered. Every later walk, and every block saved since, loads nothing.
     */
    private boolean firstWalkLoads;
    // worked out each second by the master, read by screens
    private List<BlockPos> members = List.of();
    private int supply, cloak;
    private final int[] offered = new int[Buff.values().length];
    private PlasmaAccess access = new PlasmaAccess();
    private Anchor anchor;
    /** The Anchor the group passed on last second, kept on a tie. */
    private Anchor lastAnchor;

    PlasmaNetwork(PlasmaInterfaceBlockEntity home) {
        this.home = home;
        this.iface = home;
        this.source = null;
    }

    /** A network that pushes one reservoir's plasma out of {@code home} into the runs leaving it: a Tank Port. */
    public PlasmaNetwork(net.minecraft.world.level.block.entity.BlockEntity home, Reservoir source) {
        this.home = home;
        this.iface = null;
        this.source = source;
    }

    /** Receivers the search may feed; a tank uses it to keep from feeding its own ports. */
    public void receiverFilter(java.util.function.Predicate<BlockPos> filter) {
        receiverFilter = filter;
    }

    /** mB/t delivered to every receiver together, from the last tick. */
    public int lastDeliveredTotal() {
        int sum = 0;
        for (int v : lastDelivered.values()) {
            sum += v;
        }
        return sum;
    }

    public static int maxBlocks() {
        return BSPConfig.getOr(BSPConfig.INTERFACE_MAX, 12);
    }

    public static double pressurePerRepeater() {
        return BSPConfig.getOr(BSPConfig.REPEATER_PRESSURE, 0.9);
    }

    /** Fraction of the plasma that reaches a projector behind {@code repeaters} repeaters. */
    public static double pressure(int repeaters) {
        return Math.pow(pressurePerRepeater(), repeaters);
    }

    // ------------------------------------------------------------------ the group

    private static boolean isInterface(ServerLevel sl, BlockPos p) {
        return sl.isLoaded(p) && sl.getBlockState(p).getBlock() instanceof PlasmaInterfaceBlock;
    }

    /** Every interface touching {@code start}, directly or through others, lowest position first. */
    static List<BlockPos> cluster(ServerLevel sl, BlockPos start) {
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        queue.add(start.immutable());
        seen.add(start.immutable());
        while (!queue.isEmpty() && seen.size() < 4 * maxBlocks() + 16) {
            BlockPos p = queue.poll();
            for (Direction d : Direction.values()) {
                BlockPos n = p.relative(d);
                if (isInterface(sl, n) && seen.add(n)) {
                    queue.add(n);
                }
            }
        }
        List<BlockPos> out = new ArrayList<>(seen);
        out.sort((a, b) -> Long.compare(a.asLong(), b.asLong()));
        return out;
    }

    /** The members of the group that contains {@code master}: a search from the master that stops at the limit. */
    static List<BlockPos> membersFrom(ServerLevel sl, BlockPos master) {
        List<BlockPos> out = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        queue.add(master);
        seen.add(master);
        while (!queue.isEmpty() && out.size() < maxBlocks()) {
            BlockPos p = queue.poll();
            out.add(p);
            List<BlockPos> next = new ArrayList<>();
            for (Direction d : Direction.values()) {
                BlockPos n = p.relative(d);
                if (isInterface(sl, n) && seen.add(n)) {
                    next.add(n);
                }
            }
            next.sort((a, b) -> Long.compare(a.asLong(), b.asLong()));
            queue.addAll(next);
        }
        return out;
    }

    private static void mark(ServerLevel sl, BlockPos p, boolean refused) {
        BlockState st = sl.getBlockState(p);
        if (st.getBlock() instanceof PlasmaInterfaceBlock && st.getValue(PlasmaInterfaceBlock.REFUSED) != refused) {
            sl.setBlock(p, st.setValue(PlasmaInterfaceBlock.REFUSED, refused), 3);
        }
    }

    // ------------------------------------------------------------------ the cables

    private record Node(BlockPos pos, int run, int reach, int repeaters, int cap) {
    }

    /** What each block on a run may carry in total, over every run through it: an interface face, a cable kind, a valve. */
    private final Map<BlockPos, Integer> nodeCap = new HashMap<>();

    /**
     * Max-min fair shares of {@code rate} between runs, where no block carries more than its cap over all the runs through it.
     * Every run grows at the same speed until a block it uses is full, and the runs through that block stop; the rest go on.
     */
    public static double[] allocate(int rate, List<List<BlockPos>> paths, Map<BlockPos, Integer> caps) {
        return allocate(rate, paths, caps, null, null);
    }

    /**
     * The shares when each run has a need ({@code null}: no end to any): first every run grows evenly up to its need, so what one does
     * not need goes to those that want more; then what is left over is spread evenly on top, as far as the blocks carry it. A share
     * above its need is plasma to spare. {@code first} holds the needs met before all others: the machines', with 0 for storage.
     */
    public static double[] allocate(int rate, List<List<BlockPos>> paths, Map<BlockPos, Integer> caps, @javax.annotation.Nullable double[] first, @javax.annotation.Nullable double[] needs) {
        double[] share = new double[paths.size()];
        Map<BlockPos, Double> used = new HashMap<>();
        double left = rate;
        if (first != null) {
            left = grow(left, share, used, paths, caps, first);
        }
        if (needs != null) {
            left = grow(left, share, used, paths, caps, needs);
        }
        grow(left, share, used, paths, caps, null);
        return share;
    }

    /** What the runs get of {@code rate} toward their needs, with nothing on top. */
    private static double[] met(int rate, List<List<BlockPos>> paths, Map<BlockPos, Integer> caps, double[] first, double[] needs) {
        double[] share = new double[paths.size()];
        Map<BlockPos, Double> used = new HashMap<>();
        grow(grow(rate, share, used, paths, caps, first), share, used, paths, caps, needs);
        return share;
    }

    /** Grows {@code share} evenly until {@code left} is gone, a block on the run is full or the run has its need; returns what is left. */
    private static double grow(double left, double[] share, Map<BlockPos, Double> used, List<List<BlockPos>> paths, Map<BlockPos, Integer> caps, @javax.annotation.Nullable double[] needs) {
        int n = paths.size();
        boolean[] done = new boolean[n];
        for (int round = 0; round < n + 2; round++) {
            int active = 0;
            for (int i = 0; i < n; i++) {
                if (!done[i]) {
                    done[i] = needs != null && share[i] >= needs[i] - 1e-6 || full(paths.get(i), used, caps);
                    active += done[i] ? 0 : 1;
                }
            }
            if (active == 0 || left <= 1e-9) {
                break;
            }
            // how many growing runs pass each block, and so the smallest step before some block fills or some need is met
            Map<BlockPos, Integer> through = new HashMap<>();
            double step = left / active;
            for (int i = 0; i < n; i++) {
                if (!done[i]) {
                    if (needs != null) {
                        step = Math.min(step, needs[i] - share[i]);
                    }
                    for (BlockPos q : paths.get(i)) {
                        through.merge(q, 1, Integer::sum);
                    }
                }
            }
            for (Map.Entry<BlockPos, Integer> e : through.entrySet()) {
                int cap = caps.getOrDefault(e.getKey(), Integer.MAX_VALUE);
                if (cap != Integer.MAX_VALUE) {
                    step = Math.min(step, Math.max(0, cap - used.getOrDefault(e.getKey(), 0.0)) / e.getValue());
                }
            }
            for (int i = 0; i < n; i++) {
                if (!done[i]) {
                    share[i] += step;
                    left -= step;
                    for (BlockPos q : paths.get(i)) {
                        used.merge(q, step, Double::sum);
                    }
                }
            }
        }
        return left;
    }

    private static boolean full(List<BlockPos> path, Map<BlockPos, Double> used, Map<BlockPos, Integer> caps) {
        for (BlockPos q : path) {
            int cap = caps.getOrDefault(q, Integer.MAX_VALUE);
            if (cap != Integer.MAX_VALUE && used.getOrDefault(q, 0.0) >= cap - 1e-6) {
                return true;
            }
        }
        return false;
    }

    /** A share in whole mB: a figure a rounding error short of a whole one is that whole one. */
    private static int whole(double share) {
        return (int) Math.floor(share + 1e-6);
    }

    /** Whether moving in direction {@code d} enters a valve through one of its ends. A shut valve is still seen (so it shows in the view) but nothing passes it. */
    private static boolean valveEntered(BlockState st, Direction d) {
        return st.getBlock() instanceof PlasmaValveBlock && PlasmaValveBlock.joins(st, d);
    }

    private static int valveCap(ServerLevel sl, BlockPos p) {
        return sl.getBlockEntity(p) instanceof PlasmaValveBlockEntity v ? (v.open() ? v.limit() : 0) : Integer.MAX_VALUE;
    }

    /** Whether moving in direction {@code d} enters the repeater through its back (its input side). */
    private static boolean repeaterEntered(BlockState st, Direction d) {
        return st.getBlock() instanceof PlasmaRepeaterBlock && PlasmaRepeaterBlock.input(st) == d.getOpposite();
    }

    // ------------------------------------------------------------------ the run memory

    /** What a position on the run is: a face of the group (an interface, or the block a port pushes from), a cable, a repeater, a valve. */
    static final byte FACE = 0, CABLE = 1, REPEATER = 2, VALVE = 3;

    /**
     * What the walk last saw at a position it went through: the block, what it takes to walk it while its chunk is not loaded (a cable's
     * reach and throughput, a repeater's front, a valve's cap, 0 when shut), and which of its six sides lead on: {@code enter} into the
     * next cable, repeater or valve, {@code feeds} into a receiver that accepts from that side (bits by {@link Direction#ordinal()}).
     * {@code stamp} is the {@link RunChanges} count of its chunk when it was read: the memory is trusted only while that is unchanged.
     */
    record Seen(byte kind, int reach, int throughput, byte out, int cap, byte enter, byte feeds, int stamp) {
        Seen withSides(byte enter, byte feeds) {
            return new Seen(kind, reach, throughput, out, cap, enter, feeds, stamp);
        }
    }

    /** What one side of a position leads to: a receiver ({@code target} null) or the node it enters. */
    private record Step(@javax.annotation.Nullable Seen target) {
    }

    private static final Step FEEDS = new Step(null);

    /** The run as the walk last saw it, read only where a chunk is not loaded. Saved with the owning block entity. */
    private Map<BlockPos, Seen> memory = new HashMap<>();
    /** The kind of every node the last walk went through, for the tick (which must not read an unloaded chunk). */
    private final Map<BlockPos, Byte> kinds = new HashMap<>();
    /** The world's run change counts, for the walk under way. */
    private RunChanges changes;

    /** Whether what is remembered at {@code p} still holds: nothing on a run in its chunk has changed since it was read. */
    private boolean fresh(Seen s, BlockPos p) {
        return s.stamp == changes.count(p);
    }

    /** The node at {@code p}, read from the world, if entering it by moving in direction {@code d} is allowed. */
    @javax.annotation.Nullable
    private Seen live(ServerLevel sl, BlockState st, BlockPos p, Direction d) {
        int stamp = changes.count(p);
        if (st.getBlock() instanceof TotemCableBlock cable) {
            return new Seen(CABLE, cable.kind.reach(), cable.kind.throughput(), (byte) 0, 0, (byte) 0, (byte) 0, stamp);
        }
        if (repeaterEntered(st, d)) {
            return new Seen(REPEATER, 0, 0, (byte) PlasmaRepeaterBlock.output(st).ordinal(), 0, (byte) 0, (byte) 0, stamp);
        }
        if (valveEntered(st, d)) {
            return new Seen(VALVE, 0, 0, (byte) 0, valveCap(sl, p), (byte) 0, (byte) 0, stamp);
        }
        return null;
    }

    private static boolean receives(ServerLevel sl, BlockPos from, BlockState st, BlockPos p, Direction d) {
        return sl.getBlockEntity(p) instanceof PlasmaReceiver r && r.accepts(from, st, d);
    }

    /**
     * What lies on side {@code d} of {@code from}: null for nothing, {@link #FEEDS} for a receiver, else the node entered. Read from the
     * world when both blocks are loaded; else from what {@code fromOld} (the memory of {@code from}) says, checking the side that is loaded
     * still agrees. Never reads an unloaded position. A group face checks for a cable, repeater or valve before a receiver, a node the
     * other way round, as the search always has.
     */
    @javax.annotation.Nullable
    private Step step(ServerLevel sl, BlockPos from, boolean fromLoaded, @javax.annotation.Nullable Seen fromOld, BlockPos p, Direction d, boolean face) {
        boolean pLoaded = firstWalkLoads || sl.isLoaded(p);
        if (fromLoaded && pLoaded) {
            if (!TotemCableBlock.passes(sl, from, p, d)) {
                return null; // an end set to Input, Off, or the wrong colour
            }
            BlockState st = sl.getBlockState(p);
            if (!face && receives(sl, from, st, p, d)) {
                return FEEDS;
            }
            Seen t = live(sl, st, p, d);
            if (t != null) {
                return new Step(t);
            }
            return face && receives(sl, from, st, p, d) ? FEEDS : null;
        }
        int bit = 1 << d.ordinal();
        boolean entered = fromOld != null && (fromOld.enter & bit) != 0, fed = fromOld != null && (fromOld.feeds & bit) != 0;
        if (!entered && !fed) {
            return null; // nothing known past here: a run nobody has walked while it was loaded
        }
        if (fromLoaded && !TotemCableBlock.end(sl, from, d).out()) {
            return null; // the loaded side's end was shut since
        }
        if (pLoaded) { // the far block is loaded and this one is not: it must still be what it was
            if (!TotemCableBlock.end(sl, p, d.getOpposite()).in()) {
                return null;
            }
            BlockState st = sl.getBlockState(p);
            if (fed) {
                return receives(sl, from, st, p, d) ? FEEDS : null;
            }
            Seen t = live(sl, st, p, d);
            return t == null ? null : new Step(t);
        }
        if (fed) {
            return FEEDS;
        }
        Seen t = memory.get(p);
        return t == null || t.kind == FACE || !fresh(t, p) ? null : new Step(t); // a chunk changed since it was read is not walked blind
    }

    /** {@code mask} with side {@code d} set. */
    private static byte with(byte mask, Direction d) {
        return (byte) (mask | (1 << d.ordinal()));
    }

    /** Projectors on the cables leaving the group, walked through loaded chunks from the world and through unloaded ones from memory. */
    private Map<BlockPos, Found> findProjectors(ServerLevel sl, List<BlockPos> group) {
        Map<BlockPos, Found> found = new LinkedHashMap<>();
        Set<BlockPos> seen = new HashSet<>(group);
        ArrayDeque<Node> queue = new ArrayDeque<>();
        Map<BlockPos, Seen> saw = new HashMap<>(); // the memory this walk leaves
        parents.clear();
        cables.clear();
        nodeCap.clear();
        kinds.clear();
        changes = RunChanges.get(sl);
        int sideMax = BSPConfig.getOr(BSPConfig.INTERFACE_SIDE_MAX, 1000); // one face of the group sends at most this into its run
        for (BlockPos m : group) {
            Seen old = memory.get(m);
            if (old != null && old.kind != FACE) {
                old = null; // it was a cable or such when remembered: its sides say nothing about the face
            }
            byte enter = 0, feeds = 0;
            for (Direction d : Direction.values()) {
                BlockPos p = m.relative(d).immutable();
                Step s = step(sl, m, true, old, p, d, true);
                if (s == null) {
                    continue;
                }
                if (s.target == null) {
                    feeds = with(feeds, d);
                    if (receiverFilter.test(p)) {
                        found.putIfAbsent(p, new Found(p, 0, true, null, sideMax));
                        nodeCap.put(p, sideMax); // fed straight from a face: the face's worth
                    }
                    continue;
                }
                enter = with(enter, d);
                if (!seen.add(p)) {
                    continue;
                }
                Seen t = s.target;
                enqueue(saw, p, t);
                parents.put(p, m);
                if (t.kind == CABLE) {
                    int cap = Math.min(sideMax, t.throughput);
                    queue.add(new Node(p, 1, t.reach, 0, cap));
                    nodeCap.put(p, cap);
                } else if (t.kind == REPEATER) {
                    queue.add(new Node(p, 0, Integer.MAX_VALUE, 1, sideMax));
                    nodeCap.put(p, sideMax);
                } else {
                    nodeCap.put(p, Math.min(sideMax, t.cap));
                    if (t.cap > 0) {
                        queue.add(new Node(p, 1, Integer.MAX_VALUE, 0, Math.min(sideMax, t.cap)));
                    }
                }
            }
            if (enter != 0 || feeds != 0) {
                saw.put(m.immutable(), new Seen(FACE, 0, 0, (byte) 0, 0, enter, feeds, 0));
            }
        }
        while (!queue.isEmpty() && seen.size() < SEARCH_LIMIT) {
            Node n = queue.poll();
            Seen self = saw.get(n.pos);
            boolean loaded = firstWalkLoads || sl.isLoaded(n.pos);
            Seen old = memory.get(n.pos);
            if (old != null && (old.kind != self.kind || (!loaded && !fresh(old, n.pos)))) {
                old = null; // a different block was remembered here, or its chunk changed since: none of its sides are known
            }
            byte enter = 0, feeds = 0;
            for (Direction d : Direction.values()) {
                if (self.kind == REPEATER && d.ordinal() != self.out) {
                    continue; // a repeater only passes plasma out of its front
                }
                BlockPos p = n.pos.relative(d).immutable();
                Step s = step(sl, n.pos, loaded, old, p, d, false);
                if (s == null) {
                    continue;
                }
                if (s.target == null) {
                    feeds = with(feeds, d);
                    if (receiverFilter.test(p)) {
                        Found f = new Found(p, n.repeaters, n.run <= n.reach, n.pos, n.cap);
                        Found was = found.get(p);
                        if (was == null || (f.inReach && !was.inReach) || (f.inReach == was.inReach && f.repeaters < was.repeaters)) {
                            found.put(p, f);
                        }
                    }
                    continue;
                }
                enter = with(enter, d);
                if (!seen.add(p)) {
                    continue;
                }
                Seen t = s.target;
                enqueue(saw, p, t);
                parents.put(p, n.pos);
                if (t.kind == CABLE) {
                    queue.add(new Node(p, n.run + 1, Math.min(n.reach, t.reach), n.repeaters, Math.min(n.cap, t.throughput))); // held to its weakest cable
                    nodeCap.put(p, t.throughput);
                } else if (t.kind == REPEATER) {
                    // a fresh run starts after a repeater within reach; what stands behind one that is not is walked for the map only
                    queue.add(new Node(p, 0, n.run <= n.reach ? Integer.MAX_VALUE : -1, n.repeaters + 1, n.cap));
                } else {
                    nodeCap.put(p, t.cap); // a valve counts as one cable of the run and caps what passes; shut, the run ends here
                    if (t.cap > 0) {
                        queue.add(new Node(p, n.run + 1, n.reach, n.repeaters, Math.min(n.cap, t.cap)));
                    }
                }
            }
            saw.put(n.pos, self.withSides(enter, feeds));
        }
        cutAt.clear();
        for (Node n : queue) { // left over: the limit was reached. One with nothing new behind it is only an end
            Seen self = saw.get(n.pos), old = memory.get(n.pos);
            boolean loaded = sl.isLoaded(n.pos);
            if (old != null && (old.kind != self.kind || (!loaded && !fresh(old, n.pos)))) {
                old = null;
            }
            for (Direction d : Direction.values()) {
                BlockPos p = n.pos.relative(d);
                if (self.kind == REPEATER && d.ordinal() != self.out || seen.contains(p) || found.containsKey(p)) {
                    continue;
                }
                Step s = step(sl, n.pos, loaded, old, p, d, false);
                if (s != null && (s.target != null || receiverFilter.test(p))) {
                    BlockPos at = n.pos;
                    while (saw.get(at) != null && saw.get(at).kind == VALVE && parents.get(at) != null) {
                        at = parents.get(at); // a valve's mark means shut: the cable before it is marked
                    }
                    cutAt.add(at);
                    break;
                }
            }
        }
        walked = true;
        if (firstWalkLoads) {
            firstWalkLoads = false;
            home.setChanged(); // saved with its "Run" tag from now on, so it never loads again
        }
        if (!saw.equals(memory)) {
            memory = saw;
            home.setChanged();
        }
        longWays(found);
        return found;
    }

    /** The run of a receiver that only a longer way than the shortest brings within reach, from the receiver back to the group. */
    private final Map<BlockPos, List<BlockPos>> longWay = new HashMap<>();

    /**
     * The walk judges reach by the shortest way, which may lead through a weak cable that a slightly longer way goes round. Each receiver
     * it left out of reach is looked for again: over the cables of at least a certain reach, no further than that reach, for every reach
     * there is; first from the group, then from the repeaters found so, one repeater further each time.
     */
    private void longWays(Map<BlockPos, Found> found) {
        longWay.clear();
        Set<BlockPos> left = new HashSet<>();
        found.forEach((p, f) -> {
            if (!f.inReach) {
                left.add(p);
            }
        });
        if (left.isEmpty()) {
            return;
        }
        java.util.TreeSet<Integer> reaches = new java.util.TreeSet<>(java.util.Comparator.reverseOrder());
        reaches.add(Integer.MAX_VALUE); // valves alone
        Map<BlockPos, List<BlockPos>> sources = new LinkedHashMap<>(); // where a run starts, with its way back to the group
        memory.forEach((p, t) -> {
            if (t.kind == CABLE) {
                reaches.add(t.reach);
            } else if (t.kind == FACE) {
                sources.put(p, List.of());
            }
        });
        Set<BlockPos> repeatersDone = new HashSet<>();
        for (int repeaters = 0; !sources.isEmpty() && !left.isEmpty(); repeaters++) {
            Map<BlockPos, List<BlockPos>> next = new LinkedHashMap<>(), ways = new LinkedHashMap<>();
            for (int reach : reaches) {
                Map<BlockPos, BlockPos> from = new HashMap<>();
                ArrayDeque<Node> queue = new ArrayDeque<>();
                for (BlockPos p : sources.keySet()) {
                    from.put(p, p);
                    queue.add(new Node(p, 0, reach, repeaters, 0));
                }
                while (!queue.isEmpty()) {
                    Node n = queue.poll();
                    Seen self = memory.get(n.pos);
                    for (Direction d : Direction.values()) {
                        BlockPos p = n.pos.relative(d);
                        int bit = 1 << d.ordinal();
                        if ((self.feeds & bit) != 0 && left.contains(p)) {
                            shorter(ways, p, way(p, n.pos, from, sources));
                        }
                        Seen t = (self.enter & bit) == 0 || from.containsKey(p) ? null : memory.get(p);
                        if (t == null || t.kind == FACE) {
                            continue;
                        }
                        if (t.kind == REPEATER) {
                            if (!repeatersDone.contains(p)) {
                                shorter(next, p, way(p, n.pos, from, sources));
                            }
                        } else if (n.run < reach && (t.kind == CABLE ? t.reach >= reach : t.cap > 0)) {
                            from.put(p, n.pos);
                            queue.add(new Node(p, n.run + 1, reach, repeaters, 0));
                        }
                    }
                }
            }
            for (Map.Entry<BlockPos, List<BlockPos>> e : ways.entrySet()) {
                List<BlockPos> way = e.getValue();
                int cap = Integer.MAX_VALUE;
                for (BlockPos c : way.subList(1, way.size())) {
                    cap = Math.min(cap, nodeCap.getOrDefault(c, Integer.MAX_VALUE));
                }
                found.put(e.getKey(), new Found(e.getKey(), repeaters, true, way.get(1), cap));
                longWay.put(e.getKey(), way);
                left.remove(e.getKey());
            }
            repeatersDone.addAll(next.keySet());
            sources.clear();
            sources.putAll(next);
        }
    }

    private static void shorter(Map<BlockPos, List<BlockPos>> ways, BlockPos p, List<BlockPos> way) {
        ways.merge(p.immutable(), way, (a, b) -> b.size() < a.size() ? b : a);
    }

    /** {@code end}, then the blocks from {@code last} back to where the run began, then that repeater's own way back to the group. */
    private static List<BlockPos> way(BlockPos end, BlockPos last, Map<BlockPos, BlockPos> from, Map<BlockPos, List<BlockPos>> sources) {
        List<BlockPos> out = new ArrayList<>();
        out.add(end.immutable());
        BlockPos c = last;
        for (; !from.get(c).equals(c); c = from.get(c)) {
            out.add(c);
        }
        out.addAll(sources.get(c)); // begins with the repeater itself; empty for a face of the group
        return out;
    }

    /** Records a node the walk reached; until it is walked itself it keeps the sides it had before (a walk cut short by the limit). */
    private void enqueue(Map<BlockPos, Seen> saw, BlockPos p, Seen t) {
        Seen old = memory.get(p);
        saw.put(p, old != null && old.kind == t.kind && old.stamp == t.stamp ? t.withSides(old.enter, old.feeds) : t);
        cables.add(p);
        kinds.put(p, t.kind);
    }

    /** Saves the run memory into {@code tag} (under "Run"), with the owning block entity. */
    public void save(net.minecraft.nbt.CompoundTag tag) {
        int n = memory.size(), i = 0;
        long[] pos = new long[n];
        int[] flags = new int[n], a = new int[n], b = new int[n], v = new int[n];
        // in place order (x, then y, then z), not the map's: the same run saves the same arrays wherever it stands (a moved base, RL-A6e)
        List<Map.Entry<BlockPos, Seen>> entries = new ArrayList<>(memory.entrySet());
        entries.sort(Map.Entry.comparingByKey(java.util.Comparator.<BlockPos>comparingInt(BlockPos::getX).thenComparingInt(BlockPos::getY).thenComparingInt(BlockPos::getZ)));
        for (Map.Entry<BlockPos, Seen> e : entries) {
            Seen s = e.getValue();
            pos[i] = e.getKey().asLong();
            flags[i] = (s.kind & 3) | ((s.out & 7) << 2) | ((s.enter & 63) << 5) | ((s.feeds & 63) << 11);
            a[i] = s.reach;
            b[i] = s.kind == VALVE ? s.cap : s.throughput;
            v[i] = s.stamp;
            i++;
        }
        net.minecraft.nbt.CompoundTag run = new net.minecraft.nbt.CompoundTag();
        run.putLongArray("P", pos);
        run.putIntArray("F", flags);
        run.putIntArray("A", a);
        run.putIntArray("B", b);
        run.putIntArray("V", v);
        tag.put("Run", run); // written even when empty: a tag without it is a block saved before the run memory
    }

    /** Reads what {@link #save} wrote; a block saved before the run memory existed starts with none and walks once with loading. */
    public void load(net.minecraft.nbt.CompoundTag tag) {
        memory = new HashMap<>();
        firstWalkLoads = !tag.contains("Run");
        if (firstWalkLoads) {
            return;
        }
        net.minecraft.nbt.CompoundTag run = tag.getCompound("Run");
        long[] pos = run.getLongArray("P");
        int[] flags = run.getIntArray("F"), a = run.getIntArray("A"), b = run.getIntArray("B"), v = run.getIntArray("V");
        for (int i = 0; i < pos.length && i < flags.length && i < a.length && i < b.length && i < v.length && i < SEARCH_LIMIT; i++) {
            byte kind = (byte) (flags[i] & 3);
            memory.put(BlockPos.of(pos[i]), new Seen(kind, a[i], kind == VALVE ? 0 : b[i], (byte) ((flags[i] >> 2) & 7), kind == VALVE ? b[i] : 0,
                    (byte) ((flags[i] >> 5) & 63), (byte) ((flags[i] >> 11) & 63), v[i]));
        }
    }

    /** How many positions the run memory holds (for tests and the admin view). */
    public int remembered() {
        return memory.size();
    }

    // ------------------------------------------------------------------ the tick

    public void tick(ServerLevel sl) {
        BlockPos here = home.getBlockPos();
        List<Reservoir> extractors = new ArrayList<>();
        BlockPos master = here;
        supply = 0;
        cloak = 0;
        java.util.Arrays.fill(offered, 0);
        access = new PlasmaAccess();
        anchor = null;
        extractorFlow.clear();
        if (source != null) { // a port: one reservoir, one member, no group to work out
            members = List.of(here);
            clusterAll = members;
            extractors.add(source);
            supply = source.flow();
            anchor = source.anchor();
            access.addAll(source.access()); // who the plasma's powers know: a tank's feeders, a Tank Extractor's placer
            int[] o = source.offered(); // a tank passes on the powers its plasma still carries
            for (int i = 0; i < o.length && i < offered.length; i++) {
                offered[i] = Math.max(offered[i], o[i]);
            }
        } else if (iface != null) {
            List<BlockPos> cluster = cluster(sl, here);
            master = cluster.get(0);
            iface.setMaster(master);
            if (!master.equals(here)) {
                if (firstWalkLoads) { // the master walks for the group: a member saved before the run memory never needs the loading walk
                    firstWalkLoads = false;
                    home.setChanged();
                }
                silence(sl);
                // the master does the work for everyone; once it has walked, what this one remembered from its own time as master goes
                if (!memory.isEmpty() && sl.getBlockEntity(master) instanceof PlasmaInterfaceBlockEntity m && m.network().walked) {
                    memory = new HashMap<>();
                    home.setChanged();
                }
                return;
            }
            if (memory.isEmpty()) { // a new master (a lower interface was added) takes over the run memory of the one before
                for (BlockPos p : cluster) {
                    if (!p.equals(here) && sl.getBlockEntity(p) instanceof PlasmaInterfaceBlockEntity o && !o.network().memory.isEmpty()) {
                        memory = new HashMap<>(o.network().memory);
                        break;
                    }
                }
            }
            members = membersFrom(sl, master);
            clusterAll = cluster;
            Set<BlockPos> memberSet = new HashSet<>(members);
            for (BlockPos p : cluster) {
                mark(sl, p, !memberSet.contains(p));
            }
        }
        // extractors: claim every extractor a member touches; an extractor another group holds makes that member show its seam
        Set<BlockPos> extractorSet = new HashSet<>();
        List<Anchor> anchors = new ArrayList<>();
        List<Integer> anchorLevels = new ArrayList<>();
        for (BlockPos m : source != null ? List.<BlockPos>of() : members) {
            boolean foreign = false;
            for (Direction d : Direction.values()) {
                BlockPos p = m.relative(d);
                if (sl.isLoaded(p) && sl.getBlockEntity(p) instanceof PlasmaExtractorBlockEntity extractor && extractorSet.add(p)) {
                    if (!extractor.claim(master)) {
                        foreign = true;
                        continue;
                    }
                    extractors.add(extractor);
                    extractorFlow.put(p.immutable(), extractor.flow());
                    supply += extractor.flow();
                    cloak += extractor.cloak();
                    access.addAll(extractor.access());
                    int[] o = extractor.offered();
                    for (int i = 0; i < o.length; i++) {
                        offered[i] = Math.max(offered[i], o[i]);
                    }
                    Anchor a = extractor.anchor();
                    if (a != null) {
                        anchors.add(a);
                        anchorLevels.add(o[Buff.ANCHOR.ordinal()]);
                    }
                }
            }
            if (foreign) {
                mark(sl, m, true);
            }
        }
        if (source == null) {
            // several totems on one group: the Anchor whose editors are everyone the group's plasma knows, if there is one
            anchor = Anchor.pick(anchors, anchorLevels, access.editors, lastAnchor);
            lastAnchor = anchor;
        }
        for (BlockPos m : members) {
            if (sl.getBlockEntity(m) instanceof PlasmaInterfaceBlockEntity be) {
                be.setLit(supply > 0);
            }
        }
        // projectors
        Map<BlockPos, Found> now = findProjectors(sl, members);
        routes.clear();
        routes.putAll(now);
        Map<BlockPos, Integer> flow = new HashMap<>();
        Map<BlockPos, BlockPos> next = new HashMap<>(); // the node after each one on a delivering run, toward the receiver
        Map<BlockPos, BlockPos> before = new HashMap<>(); // and the one before it, toward the interface
        lastDelivered.clear();
        got.clear();
        runs.clear();
        spares.clear();
        fullUp.clear();
        pushed = unused = 0;
        Map<BlockPos, Integer> valveIn = new HashMap<>(), valveOut = new HashMap<>();
        Map<BlockPos, Double> small = new HashMap<>(); // what shares under 1 mB/t add up to in each block they pass
        if (!extractors.isEmpty()) {
            // by need: every run gets what its far end can use, evenly where there is too little, and no more than its cables and valves
            // allow. What nobody needs is spread on top, so the cables still read all that comes down them
            List<Found> live = new ArrayList<>();
            for (Found f : routes.values()) {
                if (f.inReach && sl.isLoaded(f.projector) && sl.getBlockEntity(f.projector) instanceof PlasmaReceiver) {
                    live.add(f);
                }
            }
            int stock = 0;
            boolean mobOnly = true;
            for (Reservoir extractor : extractors) {
                stock += extractor.tank();
                mobOnly &= extractor.sendsMob();
            }
            // what the extractors push each tick: their flow, or, with nothing feeding them, what is left in them for a while
            int rate = supply > 0 ? supply : Math.min(stock / 20, BSPConfig.getOr(BSPConfig.PROJECTOR_NEED, 100));
            pushed = rate;
            double taken = 0; // mB/t leaving the sources that some receiver has a use for
            // every run's path back to the interface, so blocks shared by several runs (a trunk, a face) are held to their cap over all of them
            List<List<BlockPos>> paths = new ArrayList<>();
            for (Found f : live) {
                List<BlockPos> path = new ArrayList<>();
                path.add(f.projector);
                for (BlockPos c = f.via; c != null; c = parents.get(c)) {
                    path.add(c);
                }
                paths.add(longWay.getOrDefault(f.projector, path));
            }
            double[] needs = new double[live.size()], first = new double[needs.length]; // first: the machines', before any storage
            boolean reads = false;
            for (int i = 0; i < needs.length; i++) {
                PlasmaReceiver r = (PlasmaReceiver) sl.getBlockEntity(live.get(i).projector);
                needs[i] = Math.ceil(Math.max(0, mobOnly ? r.wantedMob() : r.wanted()) / 20.0 / pressure(live.get(i).repeaters));
                first[i] = r.storesPlasma() ? 0 : needs[i];
                reads |= r.readsPressure();
            }
            paths = spread(rate, live, paths, first, needs);
            double[] shareD = allocate(rate, paths, nodeCap, first, needs), even = reads ? allocate(rate, paths, nodeCap) : shareD;
            Map<BlockPos, Double> load = new HashMap<>(); // what goes toward the needs alone: plasma spread on top fills cables too, and holds nobody back
            double[] toward = met(rate, paths, nodeCap, first, needs);
            for (int i = 0; i < toward.length; i++) {
                for (BlockPos c : paths.get(i).subList(1, paths.get(i).size())) {
                    load.merge(c, toward[i], Double::sum);
                }
            }
            load.forEach((c, mB) -> {
                if (mB >= nodeCap.getOrDefault(c, Integer.MAX_VALUE) - 1e-6) {
                    fullUp.add(c);
                }
            });
            int[] share = new int[live.size()];
            for (int i = 0; i < share.length; i++) {
                share[i] = whole(shareD[i]);
            }
            for (int i = 0; i < live.size(); i++) {
                Found f = live.get(i);
                PlasmaReceiver projector = (PlasmaReceiver) sl.getBlockEntity(f.projector);
                double k = pressure(f.repeaters);
                // the share this run would get with its own valves wide open: what shows at a valve's inlet
                int offer = share[i];
                boolean hasValve = false;
                for (BlockPos c : paths.get(i)) {
                    if (kinds.get(c) != null && kinds.get(c) == VALVE) {
                        hasValve = true;
                        break;
                    }
                }
                if (hasValve) {
                    Map<BlockPos, Integer> opened = new HashMap<>(nodeCap);
                    for (BlockPos c : paths.get(i)) {
                        if (kinds.get(c) != null && kinds.get(c) == VALVE) {
                            opened.put(c, Integer.MAX_VALUE);
                        }
                    }
                    offer = whole(allocate(rate, paths, opened, first, needs)[i]);
                }
                int room = mobOnly ? projector.wantedMob() : projector.wanted();
                int arriveMax = (int) Math.floor(share[i] * k) * 20; // mB that may arrive this second
                boolean trickle = arriveMax == 0 && projector.takesTrickle();
                if (trickle) {
                    arriveMax = whole(shareD[i] * k * 20); // under 1 mB/t: so many mB a second
                }
                // a run that carries only mob powers' plasma asks for the room a receiver keeps for it
                int want = (int) Math.ceil(Math.min(room, arriveMax) / k), took = 0;
                long[][] mob = MobPlasma.empty(); // the Mob Chamber powers' plasma among what was taken, by amount
                for (Reservoir extractor : extractors) {
                    took += extractor.drain(want - took, mob);
                    if (took >= want) {
                        break;
                    }
                }
                int moved = (int) Math.floor(took * k); // mB that actually went into the receiver this second
                long[][] mobMoved = MobPlasma.scaled(mob, k);
                // extractors met the demand: the run is at its share; extractors ran short: only what got through
                int pressure = took >= want ? (int) Math.floor(share[i] * k) : moved / 20;
                if (trickle && moved > 0 && !projector.readsPressure()) {
                    pressure = 1; // the least a screen or the map can say
                }
                int reading = projector.readsPressure() && took >= want ? Math.max(pressure, (int) Math.floor(whole(even[i]) * k)) : pressure;
                // mob powers go by amount beside the list, never in it: a little of them must not label the rest
                projector.feed(master, MobPlasma.withoutMob(this.offered), f.repeaters, reading, moved, access.copy(), anchor, mobMoved);
                lastDelivered.put(f.projector, pressure);
                // walked back from the receiver: every cable carries the plasma really passing it. The figure rises by the repeater's
                // loss each time a repeater is passed (toward the interface), so the cables leaving the interface add up to the extractors'
                // supply. A valve shows what it was offered in its inlet window, but the cables before it carry only what it passes.
                double base = took >= want && !trickle ? share[i] : moved / 20.0 / k, offerBase = took >= want ? offer : base;
                int uses = Math.min(pressure, (int) Math.ceil(room / 20.0));
                got.put(f.projector, new Got(uses, pressure - uses));
                double usesUp = Math.min(base, Math.ceil(room / 20.0) / k); // the same before the repeaters' loss
                // not in whole mB/t: what rounding drops was sent all the same, and is lost on the way, not left over
                taken += Math.min(took >= want && !trickle ? shareD[i] : base, Math.ceil(room / 20.0) / k);
                int passed = 0;
                runs.put(f.projector, List.copyOf(paths.get(i).subList(1, paths.get(i).size())));
                List<BlockPos> path = paths.get(i); // from the receiver back to the group
                for (int j = 1; j < path.size(); j++) {
                    BlockPos c = path.get(j), child = path.get(j - 1);
                    int carry = (int) Math.floor(base * pressure(f.repeaters - passed));
                    Byte kind = kinds.get(c); // never read from the world: a run may pass through chunks that are not loaded
                    if (kind != null && kind == VALVE) {
                        valveOut.merge(c, carry, Integer::sum);
                        valveIn.merge(c, (int) Math.floor(offerBase * pressure(f.repeaters - passed)), Integer::sum);
                    }
                    if (trickle && moved > 0) {
                        small.merge(c, base * pressure(f.repeaters - passed), Double::sum);
                        next.put(c, child);
                        before.put(c, j + 1 < path.size() ? path.get(j + 1) : parents.get(c));
                    } else if (carry > 0) {
                        flow.merge(c, carry, Integer::sum);
                        spares.merge(c, whole((base - usesUp) * pressure(f.repeaters - passed)), Integer::sum);
                        next.put(c, child);
                        before.put(c, j + 1 < path.size() ? path.get(j + 1) : parents.get(c));
                    }
                    if (kind != null && kind == REPEATER) {
                        passed++; // before this repeater the run carried a tenth more
                    }
                }
            }
            small.forEach((c, mB) -> { // shown in whole mB/t, and never as nothing
                int shown = Math.max(1, whole(mB));
                flow.merge(c, shown, Integer::sum);
                if (kinds.getOrDefault(c, CABLE) == VALVE) {
                    valveIn.merge(c, shown, Math::max); // the offer may be in it already
                    valveOut.merge(c, shown, Integer::sum);
                }
            });
            unused = Math.max(0, whole(rate - taken));
        }
        lastFlow.clear();
        lastFlow.putAll(flow);
        // tell every cable and repeater on the search what it carries and which way, so they can show it
        told.removeAll(cables);
        silence(sl); // cut off since the last walk
        told.addAll(cables);
        tickedAt = sl.getGameTime();
        PlasmaLines.put(sl, here, this);
        for (BlockPos c : cables) {
            int f = flow.getOrDefault(c, 0);
            if (!sl.isLoaded(c)) {
                continue;
            }
            if (sl.getBlockEntity(c) instanceof com.mrgregles.bsp_core.projector.PlasmaCableBlockEntity cable) {
                BlockPos from = before.getOrDefault(c, parents.get(c)), to = next.get(c);
                cable.report(here, f, from == null ? null : Direction.fromDelta(from.getX() - c.getX(), from.getY() - c.getY(), from.getZ() - c.getZ()),
                        to == null ? null : Direction.fromDelta(to.getX() - c.getX(), to.getY() - c.getY(), to.getZ() - c.getZ()));
            } else if (sl.getBlockEntity(c) instanceof PlasmaRepeaterBlockEntity repeater) {
                repeater.report(here, f);
            } else if (sl.getBlockEntity(c) instanceof PlasmaValveBlockEntity valve) {
                BlockPos from = parents.get(c);
                valve.report(here, valveIn.getOrDefault(c, 0), valveOut.getOrDefault(c, 0),
                        from == null ? null : Direction.fromDelta(from.getX() - c.getX(), from.getY() - c.getY(), from.getZ() - c.getZ()), access.copy());
            }
        }
    }

    /** Every cable, repeater and valve this network last spoke to. */
    private final Set<BlockPos> told = new HashSet<>();

    /** Takes back what this network said to the blocks it last spoke to: it was broken, has nothing to give, or was cut off from them. */
    public void silence(ServerLevel sl) {
        BlockPos here = home.getBlockPos();
        for (BlockPos c : told) {
            if (!sl.isLoaded(c)) {
                continue;
            }
            net.minecraft.world.level.block.entity.BlockEntity be = sl.getBlockEntity(c);
            if (be instanceof com.mrgregles.bsp_core.projector.PlasmaCableBlockEntity cable) {
                cable.report(here, 0, null, null);
            } else if (be instanceof PlasmaRepeaterBlockEntity repeater) {
                repeater.report(here, 0);
            } else if (be instanceof PlasmaValveBlockEntity valve) {
                valve.report(here, 0, 0, null, null);
            }
        }
        told.clear();
        PlasmaLines.remove(sl, here, this);
    }

    // ------------------------------------------------------------------ loops

    /** What the last spread was worked out for, and its answer: nothing is worked out again while none of it changes. */
    private List<List<BlockPos>> spreadFor = List.of(), spreadPaths = List.of();
    private Map<BlockPos, Integer> spreadCaps = Map.of();
    private int[] spreadNeeds = new int[0];
    private int spreadRate = -1;
    private boolean spreadDone;
    /** Most detours tried in one second; a big network goes on from there the next second. */
    private static final int SPREAD_TRIES = 48;

    /**
     * Where a run loops, a receiver may be reached more than one way. The walk gives each its shortest, which can crowd one side of a
     * loop while the other has room. This moves receivers short of their need over to a way round with room, as long as that raises
     * the smallest shares. A receiver behind a valve keeps its path, none is led through a valve, and the number of repeaters stays the
     * same, so throttled branches and what a power is worth do not change. Each way stays within reach of its weakest cable.
     */
    private List<List<BlockPos>> spread(int rate, List<Found> live, List<List<BlockPos>> shortest, double[] first, double[] needs) {
        if (!shortest.equals(spreadFor) || !nodeCap.equals(spreadCaps)) {
            spreadRate = rate;
            spreadFor = shortest;
            spreadCaps = new HashMap<>(nodeCap);
            spreadPaths = new ArrayList<>(shortest);
            spreadNeeds = new int[0];
            spreadDone = false;
        }
        // the ways found so far still stand when only the figures change; a supply or a need that merely wavers is not worth another look
        int[] rough = new int[needs.length];
        for (int i = 0; i < rough.length; i++) {
            rough[i] = (int) Math.ceil(Math.min(needs[i], 2000) / 50);
        }
        if (Math.abs(rate - spreadRate) * 20 > spreadRate || !java.util.Arrays.equals(rough, spreadNeeds)) {
            spreadRate = rate;
            spreadNeeds = rough;
            spreadDone = false;
        }
        for (int tries = 0; !spreadDone && tries < SPREAD_TRIES; ) {
            double[] share = met(rate, spreadPaths, nodeCap, first, needs);
            double most = 0, sum = 0;
            Map<BlockPos, Double> load = new HashMap<>();
            for (int i = 0; i < share.length; i++) {
                most = Math.max(most, share[i]);
                sum += share[i];
                for (BlockPos q : spreadPaths.get(i)) {
                    load.merge(q, share[i], Double::sum);
                }
            }
            boolean supplyLeft = sum < rate - 1;
            List<Integer> poorest = new ArrayList<>();
            for (int i = 0; i < share.length; i++) {
                if (share[i] < needs[i] - 1 && (supplyLeft || share[i] < most - 1) && !hasKind(spreadPaths.get(i), VALVE)) {
                    poorest.add(i);
                }
            }
            poorest.sort(java.util.Comparator.comparingDouble(i -> share[i]));
            Map<BlockPos, Integer> runs = runsThrough();
            // of the poorest few that have another way, the shortest detour goes first
            boolean moved = false;
            Map<Integer, List<BlockPos>> detours = new LinkedHashMap<>();
            for (int i : poorest) {
                if (tries++ >= SPREAD_TRIES) {
                    break;
                }
                List<BlockPos> other = detour(live.get(i), spreadPaths.get(i), runs, load, share[i]);
                if (other != null) {
                    detours.put(i, other);
                }
            }
            List<Integer> order = new ArrayList<>(detours.keySet());
            order.sort(java.util.Comparator.<Integer>comparingDouble(i -> Math.floor(share[i])).thenComparingInt(i -> detours.get(i).size()));
            for (int i : order) {
                List<List<BlockPos>> trial = new ArrayList<>(spreadPaths);
                trial.set(i, detours.get(i));
                if (fairer(met(rate, trial, nodeCap, first, needs), share)) {
                    spreadPaths = trial;
                    moved = true;
                    break;
                }
            }
            if (!moved) {
                spreadDone = true;
            }
        }
        return spreadPaths;
    }

    /** How many runs pass each block, the way they go now. */
    private Map<BlockPos, Integer> runsThrough() {
        Map<BlockPos, Integer> runs = new HashMap<>();
        for (List<BlockPos> path : spreadPaths) {
            for (BlockPos q : path) {
                runs.merge(q, 1, Integer::sum);
            }
        }
        return runs;
    }

    private boolean hasKind(List<BlockPos> path, byte kind) {
        for (BlockPos q : path) {
            Byte k = kinds.get(q);
            if (k != null && k == kind) {
                return true;
            }
        }
        return false;
    }

    /** Whether {@code a} is the fairer split: with both sorted, the first figure that differs is the larger one. */
    private static boolean fairer(double[] a, double[] b) {
        double[] x = a.clone(), y = b.clone();
        java.util.Arrays.sort(x);
        java.util.Arrays.sort(y);
        for (int i = 0; i < x.length; i++) {
            if (Math.abs(x[i] - y[i]) > 1e-6) {
                return x[i] > y[i];
            }
        }
        return false;
    }

    /** The shortest other way to a receiver on which every block has room for more than its {@code share}, receiver first; null for none. */
    @javax.annotation.Nullable
    private List<BlockPos> detour(Found f, List<BlockPos> path, Map<BlockPos, Integer> runs, Map<BlockPos, Double> load, double share) {
        Set<BlockPos> own = new HashSet<>(path);
        Map<BlockPos, BlockPos> from = new HashMap<>();
        ArrayDeque<Node> queue = new ArrayDeque<>();
        for (BlockPos m : members) {
            Seen face = memory.get(m);
            if (face != null && face.kind == FACE) {
                from.put(m, m);
                queue.add(new Node(m, 0, Integer.MAX_VALUE, 0, 0));
            }
        }
        while (!queue.isEmpty()) {
            Node n = queue.poll();
            Seen self = memory.get(n.pos);
            for (Direction d : Direction.values()) {
                BlockPos p = n.pos.relative(d);
                int bit = 1 << d.ordinal();
                if ((self.feeds & bit) != 0 && self.kind != FACE && p.equals(f.projector) && n.repeaters == f.repeaters && n.run <= n.reach) {
                    List<BlockPos> out = new ArrayList<>();
                    out.add(f.projector);
                    for (BlockPos c = n.pos; !from.get(c).equals(c); c = from.get(c)) {
                        out.add(c);
                    }
                    return out.equals(path) ? null : out;
                }
                if ((self.enter & bit) == 0 || from.containsKey(p)) {
                    continue;
                }
                Seen t = memory.get(p);
                if (t == null || t.kind == FACE || t.kind == VALVE || t.kind == REPEATER && n.run > n.reach) {
                    continue;
                }
                int others = runs.getOrDefault(p, 0) - (own.contains(p) ? 1 : 0);
                int cap = nodeCap.getOrDefault(p, Integer.MAX_VALUE);
                double room = cap - (load.getOrDefault(p, 0.0) - (own.contains(p) ? share : 0)); // what the others leave: they may need little
                if (Math.max(cap / (double) (others + 1), room) <= share + 1e-6) {
                    continue; // as crowded as where it is
                }
                from.put(p, n.pos);
                queue.add(t.kind == REPEATER ? new Node(p, 0, Integer.MAX_VALUE, n.repeaters + 1, 0) : new Node(p, n.run + 1, Math.min(n.reach, t.reach), n.repeaters, 0));
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ read by screens

    /** The map of this network alone. */
    public com.mrgregles.bsp_core.network.InterfaceViewPacket view(ServerLevel sl) {
        return PlasmaLines.build(sl, List.of(this), home.getBlockPos(), false, false);
    }

    /** What one receiver got last second, in mB/t where it stands: what it took of it, and what it could have had on top. */
    private record Got(int used, int spare) {
    }

    private final Map<BlockPos, Got> got = new HashMap<>();
    /** Each fed receiver's run back to the group, without the receiver itself; and per block on them the flow nothing behind it takes. */
    private final Map<BlockPos, List<BlockPos>> runs = new HashMap<>();
    private final Map<BlockPos, Integer> spares = new HashMap<>();
    /** The blocks that carry all they can toward what the machines and stores behind them need. */
    private final Set<BlockPos> fullUp = new HashSet<>();
    private int pushed, unused;
    private long tickedAt = Long.MIN_VALUE;

    /** Whether it still works: ticked within the last seconds, by a block that is still there. */
    boolean running(long now) {
        return !home.isRemoved() && tickedAt != Long.MIN_VALUE && now - tickedAt <= SourceSums.FRESH && now >= tickedAt;
    }

    boolean holds(BlockPos p) {
        return cables.contains(p) || routes.containsKey(p) || extractorFlow.containsKey(p) || clusterAll.contains(p) || home.getBlockPos().equals(p);
    }

    /** Whether the two share a cable or a receiver. */
    boolean touches(PlasmaNetwork o) {
        return !java.util.Collections.disjoint(cables, o.cables) || !java.util.Collections.disjoint(routes.keySet(), o.routes.keySet());
    }

    Set<BlockPos> receivers() {
        return routes.keySet();
    }

    Map<BlockPos, List<BlockPos>> runs() {
        return runs;
    }

    /** mB/t the sources push into the runs. */
    int pushed() {
        return pushed;
    }

    /** mB/t of that no receiver takes: nobody needs it, or it can't get to those that do. */
    int unused() {
        return unused;
    }

    int cloak() {
        return cloak;
    }

    int sources() {
        return source != null ? 1 : extractorFlow.size();
    }

    int interfaces() {
        return source != null ? 0 : members.size();
    }

    boolean mayUse(net.minecraft.world.entity.player.Player player) {
        return access.users.isEmpty() || access.users.contains(player.getUUID()) || com.mrgregles.bsp_core.admin.Admins.isAdmin(player);
    }

    /** Every block of the network for the map, from the last tick. */
    List<com.mrgregles.bsp_core.network.InterfaceViewPacket.Entry> entries(ServerLevel sl) {
        List<com.mrgregles.bsp_core.network.InterfaceViewPacket.Entry> out = new ArrayList<>();
        if (source != null) {
            out.add(entry(home.getBlockPos(), com.mrgregles.bsp_core.network.InterfaceViewPacket.EXTRACTOR, pushed, 0, false));
        } else {
            Set<BlockPos> memberSet = new HashSet<>(members);
            for (BlockPos p : clusterAll) {
                out.add(entry(p, memberSet.contains(p) ? com.mrgregles.bsp_core.network.InterfaceViewPacket.INTERFACE : com.mrgregles.bsp_core.network.InterfaceViewPacket.REFUSED, 0, 0, false));
            }
            extractorFlow.forEach((p, f) -> out.add(entry(p, com.mrgregles.bsp_core.network.InterfaceViewPacket.EXTRACTOR, f, 0, false)));
        }
        for (BlockPos c : cables) {
            byte kind = kinds.getOrDefault(c, CABLE);
            out.add(entry(c, kind == VALVE ? com.mrgregles.bsp_core.network.InterfaceViewPacket.VALVE : kind == REPEATER ? com.mrgregles.bsp_core.network.InterfaceViewPacket.REPEATER
                    : com.mrgregles.bsp_core.network.InterfaceViewPacket.CABLE, lastFlow.getOrDefault(c, 0), spares.getOrDefault(c, 0), kind == VALVE ? nodeCap.getOrDefault(c, 0) <= 0 : cutAt.contains(c), fullUp.contains(c)));
        }
        for (Found f : routes.values()) {
            Got g = got.getOrDefault(f.projector, new Got(0, 0));
            int need = sl.isLoaded(f.projector) && sl.getBlockEntity(f.projector) instanceof PlasmaReceiver r ? r.steadyNeed() : -1;
            if (need > g.used && ((PlasmaReceiver) sl.getBlockEntity(f.projector)).wanted() <= 0) {
                need = g.used; // full and at rest, as a base with no projector on it: it lacks nothing
            }
            out.add(new com.mrgregles.bsp_core.network.InterfaceViewPacket.Entry(f.projector, com.mrgregles.bsp_core.network.InterfaceViewPacket.RECEIVER, g.used, g.spare, 0, need, !f.inReach, false));
        }
        return out;
    }

    private static com.mrgregles.bsp_core.network.InterfaceViewPacket.Entry entry(BlockPos p, int kind, int flow, int spare, boolean off) {
        return entry(p, kind, flow, spare, off, false);
    }

    private static com.mrgregles.bsp_core.network.InterfaceViewPacket.Entry entry(BlockPos p, int kind, int flow, int spare, boolean off, boolean full) {
        return new com.mrgregles.bsp_core.network.InterfaceViewPacket.Entry(p, kind, flow, spare, 0, -1, off, full);
    }

    public List<BlockPos> members() {
        return members;
    }

    public int supply() {
        return supply;
    }

    public int[] offered() {
        return offered;
    }

    public PlasmaAccess access() {
        return access;
    }
}
