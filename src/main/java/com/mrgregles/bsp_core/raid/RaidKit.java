package com.mrgregles.bsp_core.raid;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * One raid kit: the gear a player buys at a Raid Kit Shop to take into their next extraction raid. An id, a name, a line of
 * description, an icon, up to {@link com.mrgregles.bsp_core.kit.Kits#maxItems()} stacks, a price in Shatter Pieces from the bank or
 * in Shatter Coins from the inventory, and on/off. Kept apart from normal kits and never redeemable as one. Saved with the same tag
 * keys a {@link com.mrgregles.bsp_core.kit.Kit} uses for the fields both have (the KITS tab's editor reads it as a kit), plus
 * {@code Coins}.
 */
public final class RaidKit {
    public static final Pattern ID = Pattern.compile("[a-z0-9_]{2,24}");
    public static final int NAME_MAX = 24, DESCRIPTION_MAX = 80;

    public final String id;
    public String name;
    public String description = "";
    /** The icon; empty means the first item. */
    public ItemStack icon = ItemStack.EMPTY;
    /** The stacks, in slot order, never empty entries, never marked (the mark is added when a raid hands them out). */
    public final List<ItemStack> items = new ArrayList<>();
    /** The price: Shatter Pieces, or with {@link #coins} copper-coin units of Shatter Coins; 0 is free. */
    public long price;
    public boolean coins;
    public boolean enabled = true;
    public final long createdMs;
    /** Epoch ms of the last save, moved on by every save. */
    public long edited;
    /** Items a server could not resolve when it read the kit (a mod missing there). */
    public int missing;

    public RaidKit(String id, String name, long createdMs) {
        this.id = id;
        this.name = name;
        this.createdMs = createdMs;
    }

    public ItemStack iconOrFirst() {
        if (!icon.isEmpty()) {
            return icon;
        }
        return items.isEmpty() ? ItemStack.EMPTY : items.get(0);
    }

    public List<ItemStack> copies() {
        List<ItemStack> out = new ArrayList<>(items.size());
        for (ItemStack s : items) {
            out.add(s.copy());
        }
        return out;
    }

    public RaidKit copy() {
        RaidKit k = new RaidKit(id, name, createdMs);
        k.description = description;
        k.icon = icon.copy();
        k.items.addAll(copies());
        k.price = price;
        k.coins = coins;
        k.enabled = enabled;
        k.edited = edited;
        k.missing = missing;
        return k;
    }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putString("Id", id);
        t.putString("Name", name);
        t.putString("Description", description);
        if (!icon.isEmpty()) {
            t.put("Icon", icon.save(new CompoundTag()));
        }
        ListTag list = new ListTag();
        for (ItemStack s : items) {
            list.add(s.save(new CompoundTag()));
        }
        t.put("Items", list);
        t.putLong("Price", price);
        t.putBoolean("Coins", coins);
        t.putBoolean("Enabled", enabled);
        t.putLong("Created", createdMs);
        t.putLong("Edited", edited);
        return t;
    }

    public static RaidKit load(CompoundTag t) {
        RaidKit k = new RaidKit(t.getString("Id"), t.getString("Name"), t.getLong("Created"));
        k.description = t.getString("Description");
        if (t.contains("Icon")) {
            k.icon = RaidMark.unmarked(ItemStack.of(t.getCompound("Icon")));
        }
        for (Tag x : t.getList("Items", Tag.TAG_COMPOUND)) {
            ItemStack s = ItemStack.of((CompoundTag) x);
            if (s.isEmpty()) {
                k.missing++;
            } else {
                k.items.add(RaidMark.unmarked(s));
            }
        }
        k.price = Math.max(0, t.getLong("Price"));
        k.coins = t.getBoolean("Coins");
        k.enabled = !t.contains("Enabled") || t.getBoolean("Enabled");
        k.edited = t.getLong("Edited");
        return k;
    }
}
