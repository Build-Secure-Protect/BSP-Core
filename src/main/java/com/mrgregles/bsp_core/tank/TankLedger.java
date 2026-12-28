package com.mrgregles.bsp_core.tank;

import com.mrgregles.bsp_core.BSPCore;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Plasma remembered for tanks that have come apart. Break one block and the tank goes dormant here; put it back, or rebuild any box
 * that overlaps the old one, and the plasma comes back (as much as fits). The entry is forgotten when the last block of the old shell
 * is gone. Kept per dimension in {@code data/bsp_core_tanks.dat}.
 */
public class TankLedger extends SavedData {
    private static final String DATA_NAME = BSPCore.MODID + "_tanks";

    /** A dormant tank: its box, what it held, and how many of its shell blocks still stand. */
    public static final class Entry {
        public BlockPos min;
        public int w, h, d, remaining;
        /** What it held, pool by pool. An entry saved before the pools reads as plain plasma. */
        public TankPools pools = new TankPools();
        /** Who fed it. */
        public com.mrgregles.bsp_core.plasma.PlasmaAccess fedBy = new com.mrgregles.bsp_core.plasma.PlasmaAccess();
        /** The Anchor its plasma carried (its totem, who owned and could edit it), or null. */
        @javax.annotation.Nullable
        public com.mrgregles.bsp_core.plasma.Anchor anchor;

        boolean onShell(BlockPos p) {
            int x = p.getX() - min.getX(), y = p.getY() - min.getY(), z = p.getZ() - min.getZ();
            if (x < 0 || y < 0 || z < 0 || x >= w || y >= h || z >= d) {
                return false;
            }
            return x == 0 || y == 0 || z == 0 || x == w - 1 || y == h - 1 || z == d - 1;
        }

        /** Its shell's positions, a missing block's too. */
        List<BlockPos> shell() {
            return TankStructure.shell(min, w, h, d);
        }

        boolean overlaps(BlockPos omin, int ow, int oh, int od) {
            return min.getX() < omin.getX() + ow && omin.getX() < min.getX() + w && min.getY() < omin.getY() + oh && omin.getY() < min.getY() + h
                    && min.getZ() < omin.getZ() + od && omin.getZ() < min.getZ() + d;
        }
    }

    private final List<Entry> entries = new ArrayList<>();

    public static TankLedger get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(TankLedger::load, TankLedger::new, DATA_NAME);
    }

    /** A tank came apart: remember its plasma, every pool of it. */
    public void remember(BlockPos min, int w, int h, int d, TankPools pools, int remaining) {
        remember(min, w, h, d, pools, new com.mrgregles.bsp_core.plasma.PlasmaAccess(), remaining);
    }

    /** A tank came apart: remember its plasma, every pool of it, and who fed it. */
    public void remember(BlockPos min, int w, int h, int d, TankPools pools, com.mrgregles.bsp_core.plasma.PlasmaAccess fedBy, int remaining) {
        remember(min, w, h, d, pools, fedBy, null, remaining);
    }

    /** A tank came apart: remember its plasma, every pool of it, who fed it and the totem whose Anchor it carried. */
    public void remember(BlockPos min, int w, int h, int d, TankPools pools, com.mrgregles.bsp_core.plasma.PlasmaAccess fedBy,
                         @javax.annotation.Nullable com.mrgregles.bsp_core.plasma.Anchor anchor, int remaining) {
        Entry e = new Entry();
        e.anchor = anchor;
        e.min = min.immutable();
        e.w = w;
        e.h = h;
        e.d = d;
        e.pools = pools.copy();
        e.fedBy = fedBy.copy();
        e.remaining = remaining;
        entries.add(e);
        setDirty();
    }

    /** A tank formed over {@code min..dims}: the plasma of every dormant tank it overlaps, which are then forgotten. */
    public TankPools take(BlockPos min, int w, int h, int d) {
        return take(min, w, h, d, null);
    }

    /** {@link #take(BlockPos, int, int, int)}, adding who fed each dormant tank to {@code fedBy} (may be null). */
    public TankPools take(BlockPos min, int w, int h, int d, @javax.annotation.Nullable com.mrgregles.bsp_core.plasma.PlasmaAccess fedBy) {
        return take(min, w, h, d, fedBy, null);
    }

    /**
     * {@link #take(BlockPos, int, int, int, com.mrgregles.bsp_core.plasma.PlasmaAccess)}, putting the first dormant tank's Anchor totem
     * found in {@code anchor} (may be null) as an {@link Entry} with only {@code anchor} set.
     */
    public TankPools take(BlockPos min, int w, int h, int d, @javax.annotation.Nullable com.mrgregles.bsp_core.plasma.PlasmaAccess fedBy,
                          @javax.annotation.Nullable java.util.concurrent.atomic.AtomicReference<Entry> anchor) {
        TankPools sum = new TankPools();
        for (Iterator<Entry> it = entries.iterator(); it.hasNext(); ) {
            Entry e = it.next();
            if (e.overlaps(min, w, h, d)) {
                sum.merge(e.pools);
                if (fedBy != null) {
                    fedBy.addAll(e.fedBy);
                }
                if (anchor != null && anchor.get() == null && e.anchor != null) {
                    Entry found = new Entry();
                    found.anchor = e.anchor;
                    anchor.set(found);
                }
                it.remove();
                setDirty();
            }
        }
        return sum;
    }

    /** A tank block was broken while not part of a formed tank: a dormant tank it belonged to has one block fewer, and is forgotten with its last. */
    public void blockBroken(BlockPos pos) {
        for (Iterator<Entry> it = entries.iterator(); it.hasNext(); ) {
            Entry e = it.next();
            if (e.onShell(pos)) {
                e.remaining--;
                setDirty();
                if (e.remaining <= 0) {
                    it.remove();
                }
            }
        }
    }

    public static TankLedger load(CompoundTag tag) {
        TankLedger ledger = new TankLedger();
        for (Tag t : tag.getList("Tanks", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            Entry e = new Entry();
            e.min = BlockPos.of(c.getLong("Min"));
            e.w = c.getInt("W");
            e.h = c.getInt("H");
            e.d = c.getInt("D");
            e.fedBy = com.mrgregles.bsp_core.plasma.PlasmaAccess.load(c, "FedBy");
            e.anchor = com.mrgregles.bsp_core.plasma.Anchor.load(c, "Anchor");
            if (c.contains("Pools")) {
                e.pools.load(c.getCompound("Pools"));
            } else {
                e.pools = TankPools.plainOf(Math.max(0, c.getLong("Stored")));
            }
            e.remaining = c.getInt("Remaining");
            ledger.entries.add(e);
        }
        return ledger;
    }

    /**
     * RL-A9i (review A3.1): the corner of a dormant tank some of whose standing blocks {@code goes} takes and some it leaves, or null: a
     * relocation moves all of one or none, so its plasma is never left behind or parted from its blocks.
     */
    @javax.annotation.Nullable
    public BlockPos cutBy(ServerLevel level, java.util.function.Predicate<BlockPos> goes) {
        for (Entry e : entries) {
            boolean in = false, out = false;
            List<BlockPos> shell = e.shell();
            if (shell.stream().noneMatch(goes)) {
                continue;
            }
            for (BlockPos p : shell) {
                if (level.getBlockState(p).getBlock() instanceof TankBlock) {
                    in |= goes.test(p);
                    out |= !goes.test(p);
                }
            }
            if (in && out) {
                return e.min;
            }
        }
        return null;
    }

    /**
     * Dormant tanks whose standing shell blocks went with a relocation (now at their new place in {@code there}) follow it, and the
     * Anchor totem their plasma carried follows a moved totem. One that went to another world leaves this world's list for that one's.
     * Returns how many tanks moved.
     */
    public int relocate(com.mrgregles.bsp_core.relocation.Shift shift, ServerLevel there) {
        int n = 0;
        TankLedger other = get(there);
        for (Iterator<Entry> it = entries.iterator(); it.hasNext(); ) {
            Entry e = it.next();
            if (e.shell().stream().anyMatch(p -> shift.covers(p) && there.getBlockState(shift.apply(p)).getBlock() instanceof TankBlock)) {
                e.min = shift.apply(e.min);
                n++;
                if (other != this) {
                    it.remove();
                    other.entries.add(e);
                    other.setDirty();
                }
            }
            if (e.anchor != null && shift.covers(e.anchor.totem())) {
                e.anchor = new com.mrgregles.bsp_core.plasma.Anchor(shift.apply(e.anchor.totem()), e.anchor.owner(), e.anchor.editors());
                setDirty();
            }
        }
        if (n > 0) {
            setDirty();
        }
        return n;
    }

    /** FR-7: the dormant tanks with a block of their shell at a place {@code in} names, as saved data. */
    public CompoundTag at(java.util.function.Predicate<BlockPos> in) {
        TankLedger part = new TankLedger();
        entries.stream().filter(e -> e.shell().stream().anyMatch(in)).forEach(part.entries::add);
        return part.save(new CompoundTag());
    }

    /**
     * FR-7: the dormant tanks at the places {@code in} names are those {@link #at} gave, and no others: a tank that stands formed again
     * holds its plasma itself, so what was remembered as it came apart goes.
     */
    public void back(java.util.function.Predicate<BlockPos> in, CompoundTag saved) {
        entries.removeIf(e -> e.shell().stream().anyMatch(in));
        entries.addAll(load(saved).entries);
        setDirty();
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        for (Entry e : entries) {
            CompoundTag c = new CompoundTag();
            c.putLong("Min", e.min.asLong());
            c.putInt("W", e.w);
            c.putInt("H", e.h);
            c.putInt("D", e.d);
            CompoundTag pools = new CompoundTag();
            e.pools.save(pools);
            c.put("Pools", pools);
            e.fedBy.save(c, "FedBy");
            com.mrgregles.bsp_core.plasma.Anchor.save(c, "Anchor", e.anchor);
            c.putInt("Remaining", e.remaining);
            list.add(c);
        }
        tag.put("Tanks", list);
        return tag;
    }
}
