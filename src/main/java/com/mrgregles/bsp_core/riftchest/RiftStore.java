package com.mrgregles.bsp_core.riftchest;

import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.ItemHandlerHelper;

import java.util.ArrayList;
import java.util.List;

/**
 * One team's Rift Chest store (vault note "Team Ender Chest - Brief"): 27 slots and a row of 9 more per Slot Upgrade (up to 54),
 * the tanks and the upgrade tiers. A plain record: who may change it, and where it is kept (the network's database or this world), is
 * {@link RiftStores}'s business. Slots past {@link #slots()} stay empty.
 */
public final class RiftStore {
    public static final int BASE_SLOTS = 27, ROW = 9, MAX_SLOT_TIER = 3, MAX_SLOTS = BASE_SLOTS + ROW * MAX_SLOT_TIER;

    public final NonNullList<ItemStack> items = NonNullList.withSize(MAX_SLOTS, ItemStack.EMPTY);
    public int slotTier, tankTier, capTier;
    /** The tanks as saved data: their rules come with the Tank Upgrades (task EC-6); kept and carried untouched until then. */
    public ListTag tanks = new ListTag();
    /** The last {@link #LOG_MAX} puts and takes, oldest first (Q10). */
    public final List<LogLine> log = new ArrayList<>();
    public static final int LOG_MAX = 100;

    /** What a line of the log records: a player putting in or taking out, or a raid spilling a stack. */
    public enum Kind { PUT, TAKE, SPILL, PIPE }

    /** One line of the log: when, who, what kind of item (count 1) and how many. */
    public record LogLine(long ms, String who, ItemStack item, int count, Kind kind) {}

    /** Adds a line; its item is kept as the bare item (no contents or names), so the log stays small whatever goes through the store. */
    public void addLog(LogLine line) {
        log.add(new LogLine(line.ms(), line.who(), new ItemStack(line.item().getItem()), line.count(), line.kind()));
        while (log.size() > LOG_MAX) {
            log.remove(0);
        }
    }

    /** The slots this store has now: 27, 36, 45 or 54. */
    public int slots() {
        return BASE_SLOTS + ROW * Math.max(0, Math.min(MAX_SLOT_TIER, slotTier));
    }

    public boolean isEmpty() {
        return items.stream().allMatch(ItemStack::isEmpty) && tanks.isEmpty();
    }

    /**
     * Puts as much of {@code stack} as fits, the way a hopper would: onto stacks of the same item first, then into empty slots, within
     * {@link #slots()}. Returns what is left; {@code stack} itself is not changed. With {@code simulate} nothing is changed.
     */
    public ItemStack insert(ItemStack stack, boolean simulate) {
        if (stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        int left = stack.getCount(), n = slots();
        for (int pass = 0; pass < 2 && left > 0; pass++) {
            for (int i = 0; i < n && left > 0; i++) {
                ItemStack there = items.get(i);
                if (pass == 0 && !there.isEmpty() && ItemHandlerHelper.canItemStacksStack(there, stack)) {
                    int move = Math.min(left, there.getMaxStackSize() - there.getCount());
                    if (move > 0) {
                        if (!simulate) {
                            there.grow(move);
                        }
                        left -= move;
                    }
                } else if (pass == 1 && there.isEmpty()) {
                    int move = Math.min(left, stack.getMaxStackSize());
                    if (!simulate) {
                        items.set(i, stack.copyWithCount(move));
                    }
                    left -= move;
                }
            }
        }
        return left == 0 ? ItemStack.EMPTY : stack.copyWithCount(left);
    }

    /** Every item in the store, copies, in slot order. */
    public List<ItemStack> contents() {
        List<ItemStack> out = new ArrayList<>();
        for (ItemStack s : items) {
            if (!s.isEmpty()) {
                out.add(s.copy());
            }
        }
        return out;
    }

    public RiftStore copy() {
        return load(save());
    }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putInt("SlotTier", slotTier);
        t.putInt("TankTier", tankTier);
        t.putInt("CapTier", capTier);
        t.put("Items", itemsTag());
        t.put("Tanks", tanks.copy());
        ListTag lines = new ListTag();
        for (LogLine l : log) {
            CompoundTag e = new CompoundTag();
            e.putLong("T", l.ms());
            e.putString("W", l.who());
            e.put("I", l.item().copyWithCount(1).save(new CompoundTag()));
            e.putInt("N", l.count());
            e.putByte("K", (byte) l.kind().ordinal());
            lines.add(e);
        }
        t.put("Log", lines);
        return t;
    }

    /** The items alone, as the database keeps them: one compound per stack with its slot. */
    public ListTag itemsTag() {
        ListTag list = new ListTag();
        for (int i = 0; i < MAX_SLOTS; i++) {
            ItemStack s = items.get(i);
            if (!s.isEmpty()) {
                CompoundTag e = s.save(new CompoundTag());
                e.putByte("Slot", (byte) i);
                list.add(e);
            }
        }
        return list;
    }

    public void loadItems(ListTag list) {
        for (int i = 0; i < MAX_SLOTS; i++) {
            items.set(i, ItemStack.EMPTY);
        }
        for (Tag tag : list) {
            if (tag instanceof CompoundTag e) {
                int slot = e.getByte("Slot") & 0xFF;
                ItemStack s = ItemStack.of(e);
                if (slot < MAX_SLOTS && !s.isEmpty()) {
                    items.set(slot, s);
                }
            }
        }
    }

    public static RiftStore load(CompoundTag t) {
        RiftStore s = new RiftStore();
        s.slotTier = t.getInt("SlotTier");
        s.tankTier = t.getInt("TankTier");
        s.capTier = t.getInt("CapTier");
        s.loadItems(t.getList("Items", Tag.TAG_COMPOUND));
        s.tanks = t.getList("Tanks", Tag.TAG_COMPOUND).copy();
        Kind[] kinds = Kind.values();
        for (Tag tag : t.getList("Log", Tag.TAG_COMPOUND)) {
            CompoundTag e = (CompoundTag) tag;
            ItemStack item = ItemStack.of(e.getCompound("I"));
            if (!item.isEmpty()) {
                s.log.add(new LogLine(e.getLong("T"), e.getString("W"), item, e.getInt("N"), kinds[Math.min(kinds.length - 1, e.getByte("K") & 0xFF)]));
            }
        }
        return s;
    }
}
