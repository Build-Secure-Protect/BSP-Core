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
    /** The tanks the Tank Upgrades added (0 to 3), each {@link #tankCapacity()} mB. */
    public final List<RiftTank> tanks = new ArrayList<>();
    public static final int MAX_TANK_TIER = 3, MAX_CAP_TIER = 3, BASE_TANK_MB = 32_000;

    /** Each tank's size: 32 buckets, doubled by each Capacity Upgrade (64, 128, 256). */
    public int tankCapacity() {
        return BASE_TANK_MB << Math.max(0, Math.min(MAX_CAP_TIER, capTier));
    }

    /** One tank per Tank Upgrade, each sized by the Capacity Upgrades: called after a tier changes and after loading. */
    public void fitTanks() {
        int n = Math.max(0, Math.min(MAX_TANK_TIER, tankTier));
        while (tanks.size() < n) {
            tanks.add(new RiftTank(tankCapacity()));
        }
        for (RiftTank t : tanks) {
            t.setCapacity(tankCapacity());
        }
    }

    /**
     * Fills from {@code fluid} as pipes would (task EC-7): the tank already holding it first, then the first empty tank that may take
     * it (a locked tank takes only its own fluid). Plasma never comes in this way ({@link #addPlasma}). Returns the mB taken.
     */
    public int fill(net.minecraftforge.fluids.FluidStack fluid, boolean simulate) {
        var action = simulate ? net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.SIMULATE : net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;
        for (RiftTank t : tanks) {
            if (!t.getFluid().isEmpty() && t.getFluid().isFluidEqual(fluid)) {
                return t.fill(fluid, action);
            }
        }
        for (RiftTank t : tanks) {
            if (t.getFluid().isEmpty() && t.isFluidValid(fluid)) {
                return t.fill(fluid, action);
            }
        }
        return 0;
    }

    /** mB of plasma the store could take now: room in the tank holding plasma, else in the first empty tank that may take it. */
    public int plasmaRoom() {
        for (RiftTank t : tanks) {
            if (t.holdsPlasma()) {
                return t.plasmaRoom();
            }
        }
        for (RiftTank t : tanks) {
            if (t.getFluid().isEmpty() && t.plasmaRoom() > 0) {
                return t.plasmaRoom();
            }
        }
        return 0;
    }

    /** Plasma from a Plasma Cable on a Fluid Adapter (Q17): into the tank holding plasma, else the first empty tank that may take it. */
    public int addPlasma(int mB, @javax.annotation.Nullable int[] offered, @javax.annotation.Nullable long[][] mob) {
        for (RiftTank t : tanks) {
            if (t.holdsPlasma()) {
                return t.addPlasma(mB, offered, mob);
            }
        }
        for (RiftTank t : tanks) {
            if (t.getFluid().isEmpty() && t.plasmaRoom() > 0) {
                return t.addPlasma(mB, offered, mob);
            }
        }
        return 0;
    }

    /** The last {@link #LOG_MAX} puts and takes, oldest first (Q10). */
    public final List<LogLine> log = new ArrayList<>();
    public static final int LOG_MAX = 100;

    /** What a line of the log records: a player putting in or taking out, or a raid spilling a stack. */
    /** What a log line records; new kinds go last (saved and sent by their order). STAFF_PUT and STAFF_TAKE: a staff tool's change (EC-11). */
    public enum Kind { PUT, TAKE, SPILL, PIPE, STAFF_PUT, STAFF_TAKE }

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
        return items.stream().allMatch(ItemStack::isEmpty) && tanks.stream().allMatch(t -> t.getFluid().isEmpty());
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

    /** A copy of the tanks and tiers alone (no items, no log): what a server remembers of a store it does not hold. */
    public RiftStore tanksOnly() {
        RiftStore s = new RiftStore();
        s.slotTier = slotTier;
        s.tankTier = tankTier;
        s.capTier = capTier;
        s.fitTanks();
        for (int i = 0; i < tanks.size() && i < s.tanks.size(); i++) {
            s.tanks.get(i).load(tanks.get(i).save());
        }
        return s;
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
        ListTag tl = new ListTag();
        for (RiftTank tank : tanks) {
            tl.add(tank.save());
        }
        t.put("Tanks", tl);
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
        s.fitTanks();
        ListTag tl = t.getList("Tanks", Tag.TAG_COMPOUND);
        for (int i = 0; i < s.tanks.size() && i < tl.size(); i++) {
            s.tanks.get(i).load(tl.getCompound(i));
            s.tanks.get(i).setCapacity(s.tankCapacity());
            s.tanks.get(i).cutTo(s.tankCapacity()); // never more than the tank holds, whatever the saved data says
        }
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
