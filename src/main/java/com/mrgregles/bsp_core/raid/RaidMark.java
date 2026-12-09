package com.mrgregles.bsp_core.raid;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;

/**
 * The KIT mark: every stack a raid kit hands out carries {@code BspRaidKit: {kit: "<raid kit id>"}} in its tag. Marked stacks never
 * stack with unmarked ones (their tags differ), and every BSP-Core sink refuses them. Reads the stack's tag only, so every call here
 * is safe on the client and on any thread that owns the stack.
 */
public final class RaidMark {
    private RaidMark() {}

    /** The key in the stack's tag. */
    public static final String TAG = "BspRaidKit";
    /** The raid kit's id inside the mark. */
    public static final String KIT = "kit";
    /** How deep {@link #isKitItem} looks into tags for a marked stack held inside another (a shulker box, a bundle). */
    private static final int MAX_DEPTH = 8;

    /** Marks {@code stack} (in place) as handed out by raid kit {@code kitId}; returns it. */
    public static ItemStack mark(ItemStack stack, String kitId) {
        if (!stack.isEmpty()) {
            CompoundTag m = new CompoundTag();
            m.putString(KIT, kitId);
            stack.getOrCreateTag().put(TAG, m);
        }
        return stack;
    }

    /** True when the stack itself carries the mark. */
    public static boolean isMarked(ItemStack stack) {
        CompoundTag t = stack.isEmpty() ? null : stack.getTag();
        return t != null && t.contains(TAG, Tag.TAG_COMPOUND);
    }

    /** The raid kit id a marked stack came from; "" for an unmarked stack. */
    public static String kitOf(ItemStack stack) {
        return isMarked(stack) ? stack.getTag().getCompound(TAG).getString(KIT) : "";
    }

    /**
     * True when the stack is marked, or holds a marked stack anywhere in its tag (the items of a shulker box, a bundle, or any
     * container item that keeps its contents in its tag).
     */
    public static boolean isKitItem(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        CompoundTag t = stack.getTag();
        return t != null && holds(t, 0);
    }

    private static boolean holds(CompoundTag t, int depth) {
        if (t.contains(TAG, Tag.TAG_COMPOUND)) {
            return true;
        }
        if (depth >= MAX_DEPTH) {
            return false;
        }
        for (String key : t.getAllKeys()) {
            Tag v = t.get(key);
            if (v instanceof CompoundTag c && holds(c, depth + 1)) {
                return true;
            }
            if (v instanceof ListTag l && l.getElementType() == Tag.TAG_COMPOUND) {
                for (int i = 0; i < l.size(); i++) {
                    if (holds(l.getCompound(i), depth + 1)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** A copy of {@code stack} without the mark (the stack itself when it carries none). */
    public static ItemStack unmarked(ItemStack stack) {
        if (!isMarked(stack)) {
            return stack;
        }
        ItemStack s = stack.copy();
        s.getTag().remove(TAG);
        if (s.getTag().isEmpty()) {
            s.setTag(null);
        }
        return s;
    }
}
