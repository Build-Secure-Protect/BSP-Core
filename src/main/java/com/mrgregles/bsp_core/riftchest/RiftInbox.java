package com.mrgregles.bsp_core.riftchest;

import com.mrgregles.bsp_core.BSPCore;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.items.ItemHandlerHelper;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Items, fluids and plasma piped into a team's Rift Chest on this server while the store is not open here (another server holds it, or it
 * is between reads): queued, saved with the overworld, and delivered by {@link RiftStores} every few seconds. While a delivery is under
 * way its first stacks are locked: new items only join stacks after them, so the delivery can take off exactly what it wrote. Fluids and
 * plasma are amounts: a delivery takes off what it wrote, and what came in meanwhile stays. Each fluid waits up to a cap (Q64: 32
 * buckets), at most {@link #FLUID_KINDS} fluids a team; plasma keeps its powers ({@link com.mrgregles.bsp_core.plasma.PlasmaStore}).
 */
public final class RiftInbox extends SavedData {
    private static final String NAME = BSPCore.MODID + "_rift_inbox";

    private final Map<UUID, List<ItemStack>> queued = new HashMap<>();
    private final Map<UUID, Integer> locked = new HashMap<>();
    private final Map<UUID, List<net.minecraftforge.fluids.FluidStack>> fluids = new HashMap<>();
    private final Map<UUID, com.mrgregles.bsp_core.plasma.PlasmaStore> plasma = new HashMap<>();
    /** Kinds of fluid that may wait for one team: no store has more tanks. */
    public static final int FLUID_KINDS = RiftStore.MAX_TANK_TIER;

    public static RiftInbox get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(RiftInbox::load, RiftInbox::new, NAME);
    }

    /** Queues as much of {@code stack} as fits in {@code maxStacks} stacks; returns what is left. {@code stack} is not changed. */
    public ItemStack add(UUID team, ItemStack stack, int maxStacks, boolean simulate) {
        List<ItemStack> q = queued.computeIfAbsent(team, k -> new ArrayList<>());
        int left = stack.getCount(), from = locked.getOrDefault(team, 0);
        for (int i = from; i < q.size() && left > 0; i++) {
            ItemStack there = q.get(i);
            if (ItemHandlerHelper.canItemStacksStack(there, stack)) {
                int move = Math.min(left, there.getMaxStackSize() - there.getCount());
                if (move > 0 && !simulate) {
                    there.grow(move);
                }
                left -= Math.max(0, move);
            }
        }
        int room = maxStacks - q.size();
        while (left > 0 && room > 0) {
            int move = Math.min(left, stack.getMaxStackSize());
            if (!simulate) {
                q.add(stack.copyWithCount(move));
            }
            left -= move;
            room--;
        }
        if (q.isEmpty()) {
            queued.remove(team);
        }
        if (!simulate && left < stack.getCount()) {
            setDirty();
        }
        return left == 0 ? ItemStack.EMPTY : stack.copyWithCount(left);
    }

    /** The teams with items, fluids or plasma waiting. */
    public List<UUID> teams() {
        java.util.Set<UUID> all = new java.util.LinkedHashSet<>(queued.keySet());
        all.addAll(fluids.keySet());
        all.addAll(plasma.keySet());
        return new ArrayList<>(all);
    }

    /** Whether anything waits for the team (the chest's right light). */
    public boolean waiting(UUID team) {
        return queued.containsKey(team) || fluids.containsKey(team) || plasma.containsKey(team);
    }

    // ------------------------------------------------------------------ fluids and plasma

    /** Queues up to {@code capMb} of {@code fluid} for the team (counting what already waits); returns the mB taken. */
    public int addFluid(UUID team, net.minecraftforge.fluids.FluidStack fluid, int capMb, boolean simulate) {
        if (fluid.isEmpty()) {
            return 0;
        }
        List<net.minecraftforge.fluids.FluidStack> q = fluids.getOrDefault(team, List.of());
        net.minecraftforge.fluids.FluidStack there = q.stream().filter(f -> f.isFluidEqual(fluid)).findFirst().orElse(null);
        if (there == null && q.size() >= FLUID_KINDS) {
            return 0;
        }
        int took = Math.max(0, Math.min(fluid.getAmount(), capMb - (there == null ? 0 : there.getAmount())));
        if (took > 0 && !simulate) {
            if (there == null) {
                fluids.computeIfAbsent(team, k -> new ArrayList<>()).add(new net.minecraftforge.fluids.FluidStack(fluid, took));
            } else {
                there.grow(took);
            }
            setDirty();
        }
        return took;
    }

    /** Copies of the waiting fluids. */
    public List<net.minecraftforge.fluids.FluidStack> fluids(UUID team) {
        return fluids.getOrDefault(team, List.of()).stream().map(net.minecraftforge.fluids.FluidStack::copy).toList();
    }

    /** A delivery wrote {@code taken[i]} mB of {@code sent.get(i)}: that much comes off (what came in meanwhile stays). */
    void deliveredFluids(UUID team, List<net.minecraftforge.fluids.FluidStack> sent, int[] taken) {
        List<net.minecraftforge.fluids.FluidStack> q = fluids.get(team);
        if (q == null) {
            return;
        }
        for (int i = 0; i < sent.size() && i < taken.length; i++) {
            for (net.minecraftforge.fluids.FluidStack f : q) {
                if (f.isFluidEqual(sent.get(i))) {
                    f.shrink(Math.min(f.getAmount(), taken[i]));
                    break;
                }
            }
        }
        q.removeIf(net.minecraftforge.fluids.FluidStack::isEmpty);
        if (q.isEmpty()) {
            fluids.remove(team);
        }
        setDirty();
    }

    /** Queues up to {@code mB} of plasma carrying {@code offered} and {@code mob} (may be null), within {@code capMb} waiting; returns the mB taken. */
    public int addPlasma(UUID team, int mB, @javax.annotation.Nullable int[] offered, @javax.annotation.Nullable long[][] mob, int capMb) {
        int took = Math.max(0, Math.min(mB, plasmaRoom(team, capMb)));
        if (took > 0) {
            com.mrgregles.bsp_core.plasma.PlasmaStore p = plasma.computeIfAbsent(team, k -> new com.mrgregles.bsp_core.plasma.PlasmaStore(() -> Long.MAX_VALUE));
            took = (int) p.add(took, offered, mob == null ? null : took >= mB ? mob : com.mrgregles.bsp_core.plasma.MobPlasma.scaled(mob, took / (double) mB));
            setDirty();
        }
        return took;
    }

    public int plasmaRoom(UUID team, int capMb) {
        com.mrgregles.bsp_core.plasma.PlasmaStore p = plasma.get(team);
        return (int) Math.max(0, capMb - (p == null ? 0 : p.stored()));
    }

    public int plasmaWaiting(UUID team) {
        com.mrgregles.bsp_core.plasma.PlasmaStore p = plasma.get(team);
        return p == null ? 0 : (int) p.stored();
    }

    /**
     * A copy of up to {@code mB} of the waiting plasma, as {@link Taken}: the powers it carries and its Mob Chamber share. Nothing leaves
     * the queue until {@link #deliveredPlasma}.
     */
    Taken peekPlasma(UUID team, int mB) {
        com.mrgregles.bsp_core.plasma.PlasmaStore p = plasma.get(team);
        if (p == null || mB <= 0) {
            return new Taken(0, null, null);
        }
        com.mrgregles.bsp_core.plasma.PlasmaStore copy = new com.mrgregles.bsp_core.plasma.PlasmaStore(() -> Long.MAX_VALUE);
        CompoundTag t = new CompoundTag();
        p.save(t, "P");
        copy.load(t, "P");
        int[] offered = copy.offered();
        long[][] mob = com.mrgregles.bsp_core.plasma.MobPlasma.empty();
        int took = (int) copy.drain(mB, mob);
        return new Taken(took, offered, mob);
    }

    /** Plasma taken from the queue: how much, the powers it carries, its Mob Chamber share by amount. */
    record Taken(int mB, @javax.annotation.Nullable int[] offered, @javax.annotation.Nullable long[][] mob) {}

    /** A delivery wrote {@code mB} of plasma: that much comes off. */
    void deliveredPlasma(UUID team, int mB) {
        com.mrgregles.bsp_core.plasma.PlasmaStore p = plasma.get(team);
        if (p == null || mB <= 0) {
            return;
        }
        p.drain(mB);
        if (p.stored() <= 0) {
            plasma.remove(team);
        }
        setDirty();
    }

    public List<ItemStack> view(UUID team) {
        return queued.getOrDefault(team, List.of()).stream().map(ItemStack::copy).toList();
    }

    public int stackCount(UUID team) {
        return queued.getOrDefault(team, List.of()).size();
    }

    /** Copies of the waiting stacks, which stay locked until {@link #delivered} or {@link #unlock}. */
    List<ItemStack> lockForDelivery(UUID team) {
        List<ItemStack> q = queued.getOrDefault(team, List.of());
        locked.put(team, q.size());
        return q.stream().map(ItemStack::copy).toList();
    }

    /** The delivery was written: {@code taken.get(i)} items come off locked stack i. */
    void delivered(UUID team, int[] taken) {
        List<ItemStack> q = queued.get(team);
        locked.remove(team);
        if (q == null) {
            return;
        }
        for (int i = 0; i < taken.length && i < q.size(); i++) {
            q.get(i).shrink(taken[i]);
        }
        q.removeIf(ItemStack::isEmpty);
        if (q.isEmpty()) {
            queued.remove(team);
        }
        setDirty();
    }

    void unlock(UUID team) {
        locked.remove(team);
    }

    void clear() {
        queued.clear();
        locked.clear();
        fluids.clear();
        plasma.clear();
        setDirty();
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        queued.forEach((team, stacks) -> {
            CompoundTag e = new CompoundTag();
            e.putUUID("Team", team);
            ListTag items = new ListTag();
            for (ItemStack s : stacks) {
                items.add(s.save(new CompoundTag()));
            }
            e.put("Items", items);
            list.add(e);
        });
        tag.put("Teams", list);
        ListTag fl = new ListTag();
        fluids.forEach((team, stacks) -> {
            CompoundTag e = new CompoundTag();
            e.putUUID("Team", team);
            ListTag l = new ListTag();
            for (net.minecraftforge.fluids.FluidStack f : stacks) {
                l.add(f.writeToNBT(new CompoundTag()));
            }
            e.put("Fluids", l);
            fl.add(e);
        });
        tag.put("Fluids", fl);
        ListTag pl = new ListTag();
        plasma.forEach((team, p) -> {
            CompoundTag e = new CompoundTag();
            e.putUUID("Team", team);
            p.save(e, "Plasma");
            pl.add(e);
        });
        tag.put("Plasma", pl);
        return tag;
    }

    static RiftInbox load(CompoundTag tag) {
        RiftInbox box = new RiftInbox();
        for (Tag t : tag.getList("Teams", Tag.TAG_COMPOUND)) {
            CompoundTag e = (CompoundTag) t;
            List<ItemStack> stacks = new ArrayList<>();
            for (Tag i : e.getList("Items", Tag.TAG_COMPOUND)) {
                ItemStack s = ItemStack.of((CompoundTag) i);
                if (!s.isEmpty()) {
                    stacks.add(s);
                }
            }
            if (!stacks.isEmpty()) {
                box.queued.put(e.getUUID("Team"), stacks);
            }
        }
        for (Tag t : tag.getList("Fluids", Tag.TAG_COMPOUND)) {
            CompoundTag e = (CompoundTag) t;
            List<net.minecraftforge.fluids.FluidStack> stacks = new ArrayList<>();
            for (Tag f : e.getList("Fluids", Tag.TAG_COMPOUND)) {
                net.minecraftforge.fluids.FluidStack fs = net.minecraftforge.fluids.FluidStack.loadFluidStackFromNBT((CompoundTag) f);
                if (!fs.isEmpty()) {
                    stacks.add(fs);
                }
            }
            if (!stacks.isEmpty()) {
                box.fluids.put(e.getUUID("Team"), stacks);
            }
        }
        for (Tag t : tag.getList("Plasma", Tag.TAG_COMPOUND)) {
            CompoundTag e = (CompoundTag) t;
            com.mrgregles.bsp_core.plasma.PlasmaStore p = new com.mrgregles.bsp_core.plasma.PlasmaStore(() -> Long.MAX_VALUE);
            p.load(e, "Plasma");
            if (p.stored() > 0) {
                box.plasma.put(e.getUUID("Team"), p);
            }
        }
        return box;
    }
}
