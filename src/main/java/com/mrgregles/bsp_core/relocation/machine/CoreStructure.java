package com.mrgregles.bsp_core.relocation.machine;

import com.mrgregles.bsp_core.BSPConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What one Relocation Core has joined (RL-6, Q37/Q38): a walk out from both halves of the core over the parts that join it, done a
 * share at a time ({@link #step}); each joined part with its distance along conduits (0 for a part touching the core or banked onto
 * one that does). Totals are read live from the parts it owns ({@link CoreStructures#owner}): a part two cores reach belongs to the
 * nearer, a tie to neither. A part placed by someone outside the core's team does not join, nor carry the walk on (RL-A9h, Q-D). A
 * part more than {@code relocation.farConduit} conduit blocks out counts for half.
 */
public final class CoreStructure {
    /** A joined block: its kind and its distance along conduits. */
    public record Node(PartKind kind, int dist) {}

    private record Step(BlockPos pos, PartKind kind, int dist) {}

    public final BlockPos core;
    private final Map<BlockPos, Node> nodes = new LinkedHashMap<>();
    private final ArrayDeque<Step> queue = new ArrayDeque<>();
    private boolean complete, begun;
    /** Chunks beside a joined block that were not loaded: the walk is done again once one is (RL-A9h). */
    private final it.unimi.dsi.fastutil.longs.LongSet missing = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
    /** Whose parts join: the core's owner (null: nobody's core, only parts nobody placed), and what is known of the placers met. */
    @javax.annotation.Nullable
    private java.util.UUID owner;
    private final Map<java.util.UUID, Boolean> joins = new java.util.HashMap<>();

    CoreStructure(ServerLevel level, BlockPos core) {
        this.core = core.immutable();
        start(core.immutable());
        BlockState up = level.getBlockState(core.above());
        if (up.getBlock() instanceof RelocationCoreBlock) {
            start(core.above().immutable());
        }
    }

    private void start(BlockPos p) {
        nodes.put(p, new Node(PartKind.CORE, 0));
        queue.addFirst(new Step(p, PartKind.CORE, 0));
    }

    /** Whether the part at {@code p} may join: placed by the core's owner or a teammate, or by nobody. */
    private boolean ours(ServerLevel level, BlockPos p) {
        java.util.UUID placer = level.getBlockEntity(p) instanceof PartBlockEntity part ? part.placer() : null;
        return placer == null || owner != null && joins.computeIfAbsent(placer, u -> u.equals(owner) || com.mrgregles.bsp_core.api.BspTeams.sameTeam(level.getServer(), owner, u));
    }

    /** Whether a chunk the walk missed is loaded now. */
    boolean moreToSee(ServerLevel level) {
        for (long c : missing) {
            if (level.getChunkSource().getChunkNow(net.minecraft.world.level.ChunkPos.getX(c), net.minecraft.world.level.ChunkPos.getZ(c)) != null) {
                return true;
            }
        }
        return false;
    }

    /** Walks up to {@code budget} blocks; returns how many it used. */
    int step(ServerLevel level, int budget) {
        int used = 0;
        if (!begun) {
            begun = true;
            owner = level.getBlockEntity(core) instanceof RelocationCoreBlockEntity be ? be.owner() : null;
        }
        while (!queue.isEmpty() && used < budget) {
            Step s = queue.pollFirst();
            used++;
            Node now = nodes.get(s.pos);
            if (now == null || now.dist < s.dist) {
                continue; // a shorter way here was found after this was queued
            }
            for (Direction d : Direction.values()) {
                BlockPos n = s.pos.relative(d);
                if (!level.isLoaded(n)) {
                    missing.add(net.minecraft.world.level.ChunkPos.asLong(n));
                    continue;
                }
                PartKind k = PartKind.of(level.getBlockState(n));
                if (k == null || k == PartKind.CORE || k == PartKind.FRAME || !ours(level, n)) {
                    continue;
                }
                int nd;
                boolean spreads;
                if (s.kind == PartKind.CORE) {
                    if (k == PartKind.CONDUIT) {
                        nd = 1;
                        spreads = true;
                    } else {
                        nd = 0;
                        spreads = k.banks() || k == PartKind.DISPLAY || k == PartKind.PORT;
                    }
                } else if (s.kind == PartKind.CONDUIT) {
                    if (k == PartKind.CONDUIT) {
                        nd = s.dist + 1;
                    } else if (k.banks() || k == PartKind.PORT) {
                        nd = s.dist;
                    } else {
                        continue;
                    }
                    spreads = true;
                } else if (s.kind.joinsOnto(k)) {
                    nd = s.dist;
                    spreads = true;
                } else {
                    continue;
                }
                Node had = nodes.get(n);
                if (had != null && had.dist <= nd) {
                    continue;
                }
                BlockPos at = n.immutable();
                nodes.put(at, new Node(k, nd));
                if (spreads) {
                    Step next = new Step(at, k, nd);
                    if (nd == s.dist) {
                        queue.addFirst(next);
                    } else {
                        queue.addLast(next);
                    }
                }
            }
        }
        if (queue.isEmpty()) {
            complete = true;
        }
        return used;
    }

    /** Whether the walk has finished. */
    public boolean complete() {
        return complete;
    }

    /** Whether the walk met an unloaded chunk next to a joined block (the totals may then miss parts). */
    public boolean partial() {
        return !missing.isEmpty();
    }

    public Map<BlockPos, Node> nodes() {
        return Collections.unmodifiableMap(nodes);
    }

    public boolean contains(BlockPos pos) {
        return nodes.containsKey(pos);
    }

    /** The joined parts of {@code kind} this core owns. */
    public List<BlockPos> parts(ServerLevel level, PartKind kind) {
        List<BlockPos> out = new ArrayList<>();
        for (Map.Entry<BlockPos, Node> e : nodes.entrySet()) {
            // the last finished walk is used while a new one goes on: a part gone since does not count
            if (e.getValue().kind == kind && core.equals(CoreStructures.owner(level, e.getKey())) && (!level.isLoaded(e.getKey()) || PartKind.of(level.getBlockState(e.getKey())) == kind)) {
                out.add(e.getKey());
            }
        }
        return out;
    }

    /** 1, or a half for a part joined through more than {@code relocation.farConduit} conduit blocks (Q38). */
    public double weight(BlockPos part) {
        Node n = nodes.get(part);
        return n != null && n.dist > BSPConfig.getOr(BSPConfig.RELOCATION_FAR_CONDUIT, 32) ? .5 : 1;
    }

    /** FE the joined cells hold, a far cell's counted for half. */
    public long energy(ServerLevel level) {
        long sum = 0;
        for (BlockPos p : parts(level, PartKind.CELL)) {
            if (level.getBlockEntity(p) instanceof EnergyCellBlockEntity c) {
                sum += (long) (c.getEnergyStored() * weight(p));
            }
        }
        return sum;
    }

    public long energyCapacity(ServerLevel level) {
        long sum = 0;
        for (BlockPos p : parts(level, PartKind.CELL)) {
            if (level.getBlockEntity(p) instanceof EnergyCellBlockEntity c) {
                sum += (long) (c.getMaxEnergyStored() * weight(p));
            }
        }
        return sum;
    }

    /** mB the joined reservoirs hold, a far one's counted for half. */
    public long plasma(ServerLevel level) {
        long sum = 0;
        for (BlockPos p : parts(level, PartKind.RESERVOIR)) {
            if (level.getBlockEntity(p) instanceof PlasmaReservoirBlockEntity r) {
                sum += (long) (r.stored() * weight(p));
            }
        }
        return sum;
    }

    public long plasmaCapacity(ServerLevel level) {
        long sum = 0;
        for (BlockPos p : parts(level, PartKind.RESERVOIR)) {
            if (level.getBlockEntity(p) instanceof PlasmaReservoirBlockEntity r) {
                sum += (long) (r.capacity() * weight(p));
            }
        }
        return sum;
    }

    /** How many of the core's input ports are set to {@code type}. */
    public int ports(ServerLevel level, InputPortBlock.Type type) {
        int n = 0;
        for (BlockPos p : parts(level, PartKind.PORT)) {
            if (InputPortBlock.type(level.getBlockState(p)) == type) {
                n++;
            }
        }
        return n;
    }

    /** Stability anchors, a far one counted as half. */
    public double anchors(ServerLevel level) {
        double sum = 0;
        for (BlockPos p : parts(level, PartKind.ANCHOR)) {
            sum += weight(p);
        }
        return sum;
    }

    /** How many of this core's bays hold a chip of {@code family} (RL-8: Range Upgrades add up, one per bay, Q70/Q76). */
    public int bays(ServerLevel level, UpgradeChipItem.Family family) {
        int n = 0;
        for (BlockPos p : parts(level, PartKind.BAY)) {
            if (level.getBlockEntity(p) instanceof UpgradeBayBlockEntity b && !b.slot(family).isEmpty()) {
                n++;
            }
        }
        return n;
    }

    /** The highest tier of {@code family} in this core's bays (0 for none): a family counts by its best chip (Q71). */
    public int highestTier(ServerLevel level, UpgradeChipItem.Family family) {
        int best = 0;
        for (BlockPos p : parts(level, PartKind.BAY)) {
            if (level.getBlockEntity(p) instanceof UpgradeBayBlockEntity b && b.slot(family).getItem() instanceof UpgradeChipItem c) {
                best = Math.max(best, c.tier());
            }
        }
        return best;
    }

    public int coils(ServerLevel level) {
        return parts(level, PartKind.COIL).size();
    }

    /**
     * Q38: the parts (cells, reservoirs, anchors, bays, coils, triggers) are mirrored left-right and front-back around the core: for
     * each, the same kind stands at the mirrored place both ways. Input ports do not count. A core with no parts is not.
     */
    public boolean mirrored(ServerLevel level) {
        Set<String> set = new HashSet<>();
        for (PartKind k : List.of(PartKind.CELL, PartKind.RESERVOIR, PartKind.ANCHOR, PartKind.BAY, PartKind.COIL, PartKind.TRIGGER)) {
            for (BlockPos p : parts(level, k)) {
                set.add(key(k, p.getX() - core.getX(), p.getY() - core.getY(), p.getZ() - core.getZ()));
            }
        }
        if (set.isEmpty()) {
            return false;
        }
        for (String s : set) {
            String[] a = s.split(",");
            int dx = Integer.parseInt(a[1]), dy = Integer.parseInt(a[2]), dz = Integer.parseInt(a[3]);
            if (!set.contains(a[0] + "," + (-dx) + "," + dy + "," + dz) || !set.contains(a[0] + "," + dx + "," + dy + "," + (-dz))) {
                return false;
            }
        }
        return true;
    }

    private static String key(PartKind k, int dx, int dy, int dz) {
        return k.name() + "," + dx + "," + dy + "," + dz;
    }

    /** Q38: a joined anchor on each of the core's four sides (in the quarter that side faces). */
    public boolean anchorsAllSides(ServerLevel level) {
        boolean e = false, w = false, s = false, n = false;
        for (BlockPos p : parts(level, PartKind.ANCHOR)) {
            int dx = p.getX() - core.getX(), dz = p.getZ() - core.getZ();
            e |= dx > 0 && Math.abs(dz) <= dx;
            w |= dx < 0 && Math.abs(dz) <= -dx;
            s |= dz > 0 && Math.abs(dx) <= dz;
            n |= dz < 0 && Math.abs(dx) <= -dz;
        }
        return e && w && s && n;
    }
}
