package com.mrgregles.bsp_core.raid;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * One player's raid gear waiting for their next raid: at most one raid kit (its items as they were when bought, and what was paid)
 * and at most one extraction pack, either or both of them missing. Also the coins the player is owed back but could not be handed
 * while they were away (paid at their next login on any server). Follows the player across the network with its row.
 */
public final class RaidGear {
    // the kit: "" when none waits
    public String kitId = "", kitName = "";
    public final List<ItemStack> kitItems = new ArrayList<>();
    public long kitPrice;
    public boolean kitCoins;
    public long kitBoughtMs;
    // the pack: "" when none waits
    public String packId = "", packName = "";
    public int packSlots;
    public long packPrice;
    public long packBoughtMs;
    /** Copper-coin units owed back to the player, handed over at their next login. */
    public long owedCoins;
    /** Pieces owed back whose refund did not reach the bank, paid at their next login. */
    public long owedPieces;

    public boolean hasKit() {
        return !kitId.isEmpty();
    }

    public boolean hasPack() {
        return !packId.isEmpty();
    }

    /** Nothing waits and nothing is owed: the row can go. */
    public boolean isEmpty() {
        return !hasKit() && !hasPack() && owedCoins <= 0 && owedPieces <= 0;
    }

    public void clearKit() {
        kitId = "";
        kitName = "";
        kitItems.clear();
        kitPrice = 0;
        kitCoins = false;
        kitBoughtMs = 0;
    }

    public void clearPack() {
        packId = "";
        packName = "";
        packSlots = 0;
        packPrice = 0;
        packBoughtMs = 0;
    }

    public void setKit(RaidKit kit, long now) {
        kitId = kit.id;
        kitName = kit.name;
        kitItems.clear();
        kitItems.addAll(kit.copies());
        kitPrice = kit.price;
        kitCoins = kit.coins;
        kitBoughtMs = now;
    }

    public void setPack(RaidPack pack, long now) {
        packId = pack.id;
        packName = pack.name;
        packSlots = pack.slots;
        packPrice = pack.price;
        packBoughtMs = now;
    }

    public List<ItemStack> kitCopies() {
        List<ItemStack> out = new ArrayList<>(kitItems.size());
        for (ItemStack s : kitItems) {
            out.add(s.copy());
        }
        return out;
    }

    public RaidGear copy() {
        return load(save());
    }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        if (hasKit()) {
            CompoundTag k = new CompoundTag();
            k.putString("Id", kitId);
            k.putString("Name", kitName);
            ListTag list = new ListTag();
            for (ItemStack s : kitItems) {
                list.add(s.save(new CompoundTag()));
            }
            k.put("Items", list);
            k.putLong("Price", kitPrice);
            k.putBoolean("Coins", kitCoins);
            k.putLong("Bought", kitBoughtMs);
            t.put("Kit", k);
        }
        if (hasPack()) {
            CompoundTag p = new CompoundTag();
            p.putString("Id", packId);
            p.putString("Name", packName);
            p.putInt("Slots", packSlots);
            p.putLong("Price", packPrice);
            p.putLong("Bought", packBoughtMs);
            t.put("Pack", p);
        }
        if (owedCoins > 0) {
            t.putLong("OwedCoins", owedCoins);
        }
        if (owedPieces > 0) {
            t.putLong("OwedPieces", owedPieces);
        }
        return t;
    }

    public static RaidGear load(CompoundTag t) {
        RaidGear g = new RaidGear();
        if (t.contains("Kit", Tag.TAG_COMPOUND)) {
            CompoundTag k = t.getCompound("Kit");
            g.kitId = k.getString("Id");
            g.kitName = k.getString("Name");
            for (Tag x : k.getList("Items", Tag.TAG_COMPOUND)) {
                ItemStack s = ItemStack.of((CompoundTag) x);
                if (!s.isEmpty()) {
                    g.kitItems.add(RaidMark.unmarked(s));
                }
            }
            g.kitPrice = Math.max(0, k.getLong("Price"));
            g.kitCoins = k.getBoolean("Coins");
            g.kitBoughtMs = k.getLong("Bought");
        }
        if (t.contains("Pack", Tag.TAG_COMPOUND)) {
            CompoundTag p = t.getCompound("Pack");
            g.packId = p.getString("Id");
            g.packName = p.getString("Name");
            g.packSlots = p.getInt("Slots");
            g.packPrice = Math.max(0, p.getLong("Price"));
            g.packBoughtMs = p.getLong("Bought");
        }
        g.owedCoins = Math.max(0, t.getLong("OwedCoins"));
        g.owedPieces = Math.max(0, t.getLong("OwedPieces"));
        return g;
    }
}
