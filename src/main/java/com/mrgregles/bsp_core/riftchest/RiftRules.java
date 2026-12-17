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

    /** Containers inside containers are looked into this deep. */
    private static final int MAX_DEPTH = 8;

    public static boolean allowed(ItemStack stack) {
        net.minecraft.server.MinecraftServer server = net.minecraftforge.server.ServerLifecycleHooks.getCurrentServer();
        // storage that keeps its contents in the world (backpacks, danks) is opened on the server thread only; the server decides
        net.minecraft.server.level.ServerLevel level = server != null && server.isSameThread() ? server.overworld() : null;
        return !stack.isEmpty() && !forbidden(stack, 0, level);
    }

    /**
     * The item, or any item inside it, is refused: items saved in its tag (a shulker box, a bundle, a backpack's upgrades) and, on the
     * server, what a Sophisticated Backpack or a dank keeps in the world, as raid kit checks see them.
     */
    private static boolean forbidden(ItemStack stack, int depth, @javax.annotation.Nullable net.minecraft.server.level.ServerLevel level) {
        if (stack.isEmpty()) {
            return false;
        }
        if (stack.is(FORBIDDEN) || RaidMark.isKitItem(stack)) {
            return true;
        }
        if (depth >= MAX_DEPTH) {
            return false;
        }
        java.util.List<ItemStack> inner = new java.util.ArrayList<>();
        if (stack.getTag() != null) {
            inner.addAll(com.mrgregles.bsp_core.raid.RaidStorage.itemsInTag(stack.getTag()));
        }
        if (level != null) {
            inner.addAll(com.mrgregles.bsp_core.raid.RaidStorage.storedIn(stack, level));
        }
        for (ItemStack in : inner) {
            if (forbidden(in, depth + 1, level)) {
                return true;
            }
        }
        return false;
    }
}
