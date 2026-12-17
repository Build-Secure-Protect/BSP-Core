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
 * Items piped into a team's Rift Chest on this server while the store is not open here (another server holds it, or it is between
 * reads): queued, saved with the overworld, and delivered by {@link RiftStores} every few seconds. While a delivery is under way its
 * first stacks are locked: new items only join stacks after them, so the delivery can take off exactly what it wrote.
 */
public final class RiftInbox extends SavedData {
    private static final String NAME = BSPCore.MODID + "_rift_inbox";

    private final Map<UUID, List<ItemStack>> queued = new HashMap<>();
    private final Map<UUID, Integer> locked = new HashMap<>();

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

    /** The teams with items waiting. */
    public List<UUID> teams() {
        return new ArrayList<>(queued.keySet());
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
        return box;
    }
}
