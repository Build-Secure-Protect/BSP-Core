package com.mrgregles.bsp_core.raid;

import net.minecraft.nbt.CompoundTag;

/**
 * One extraction pack: how many stacks a player may get out of their next raid ({@link #MIN_SLOTS} to {@link #MAX_SLOTS}, whole stacks
 * of any size), for a price in Shatter Pieces only. Region Guard applies the allowance; BSP-Core only sells it.
 */
public final class RaidPack {
    public static final int MIN_SLOTS = 14, MAX_SLOTS = 64;

    public final String id;
    public String name;
    public int slots = 27;
    /** Shatter Pieces from the bank; 0 is free. */
    public long price;
    public boolean enabled = true;
    public final long createdMs;
    public long edited;

    public RaidPack(String id, String name, long createdMs) {
        this.id = id;
        this.name = name;
        this.createdMs = createdMs;
    }

    public RaidPack copy() {
        RaidPack p = new RaidPack(id, name, createdMs);
        p.slots = slots;
        p.price = price;
        p.enabled = enabled;
        p.edited = edited;
        return p;
    }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putString("Id", id);
        t.putString("Name", name);
        t.putInt("Slots", slots);
        t.putLong("Price", price);
        t.putBoolean("Enabled", enabled);
        t.putLong("Created", createdMs);
        t.putLong("Edited", edited);
        return t;
    }

    public static RaidPack load(CompoundTag t) {
        RaidPack p = new RaidPack(t.getString("Id"), t.getString("Name"), t.getLong("Created"));
        p.slots = t.getInt("Slots");
        p.price = Math.max(0, t.getLong("Price"));
        p.enabled = !t.contains("Enabled") || t.getBoolean("Enabled");
        p.edited = t.getLong("Edited");
        return p;
    }
}
