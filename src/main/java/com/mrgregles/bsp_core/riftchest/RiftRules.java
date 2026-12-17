package com.mrgregles.bsp_core.riftchest;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.raid.RaidMark;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** What a Rift Chest refuses at every way in (hand, screen, pipes): the items of the {@code bsp_core:no_rift_chest} tag and raid kit gear. */
public final class RiftRules {
    private RiftRules() {}

    /** Shatter Totems, Decoy Totems and every Shatter Coin by default (the Safety Deposit Box's list). */
    public static final TagKey<Item> FORBIDDEN = ItemTags.create(new ResourceLocation(BSPCore.MODID, "no_rift_chest"));

    public static boolean allowed(ItemStack stack) {
        return !stack.isEmpty() && !forbidden(stack, 0);
    }

    /** The item, or any item inside it (a shulker box, a bundle), is refused. */
    private static boolean forbidden(ItemStack stack, int depth) {
        if (stack.isEmpty()) {
            return false;
        }
        if (stack.is(FORBIDDEN) || RaidMark.isKitItem(stack)) {
            return true;
        }
        net.minecraft.nbt.CompoundTag tag = stack.getTag();
        if (tag == null || depth >= 4) {
            return false;
        }
        java.util.List<net.minecraft.nbt.ListTag> inner = new java.util.ArrayList<>();
        if (tag.contains("BlockEntityTag", net.minecraft.nbt.Tag.TAG_COMPOUND)) {
            inner.add(tag.getCompound("BlockEntityTag").getList("Items", net.minecraft.nbt.Tag.TAG_COMPOUND));
        }
        inner.add(tag.getList("Items", net.minecraft.nbt.Tag.TAG_COMPOUND));
        for (net.minecraft.nbt.ListTag list : inner) {
            for (net.minecraft.nbt.Tag t : list) {
                if (t instanceof net.minecraft.nbt.CompoundTag c && forbidden(ItemStack.of(c), depth + 1)) {
                    return true;
                }
            }
        }
        return false;
    }
}
