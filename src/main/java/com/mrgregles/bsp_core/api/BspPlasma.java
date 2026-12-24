package com.mrgregles.bsp_core.api;

import com.mrgregles.bsp_core.plasma.PlasmaItems;
import com.mrgregles.bsp_core.raid.RaidMark;
import com.mrgregles.bsp_core.registry.ModItems;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * The Wave Plasma in Power Cells and Plasma Batteries, as items (BSP-Weapons request WP-R7): what a stack holds and can hold, and taking
 * plasma out of it. Nothing here reaches plasma in blocks, cables or the network, nor reads or stamps the powers an item carries.
 *
 * <p>{@link #isContainer}, {@link #stored}, {@link #capacity} and every simulated call leave the stack exactly as it was (a stack without
 * a tag still has none), so they are safe on the client too. Change a stack only on the side that owns it, which for a real inventory is
 * the server. Gate new calls on {@link #VERSION}.
 *
 * <pre>{@code
 * if (BspPlasma.drain(cell, 8000, true) == 8000) { BspPlasma.drain(cell, 8000, false); }   // all of it or nothing
 * }</pre>
 */
public final class BspPlasma {
    private BspPlasma() {}

    /** 1: isContainer, stored, capacity, drain, fill, containers. */
    public static final int VERSION = 1;

    /** A Power Cell or a Plasma Battery, of any tier, charged or not. */
    public static boolean isContainer(ItemStack stack) {
        return PlasmaItems.isChargeable(stack);
    }

    /** mB of Wave Plasma in it; 0 for anything else. Changes nothing. */
    public static int stored(ItemStack stack) {
        // PlasmaItems.stored puts an empty tag on a stack that has none, so it is only asked about a stack with a tag
        return isContainer(stack) && stack.hasTag() ? Math.max(0, PlasmaItems.stored(stack)) : 0;
    }

    /** mB it can hold, by the server's config (which clients are sent); 0 for anything else. */
    public static int capacity(ItemStack stack) {
        return PlasmaItems.capacity(stack);
    }

    /**
     * Takes up to {@code mB} out and returns what came. With {@code simulate} nothing changes. The powers stamped in and every other tag
     * stay as they are, also when the last mB goes. 0, and nothing changed, for an amount of 0 or less, a stack that is no container, a
     * stack of more than one, and raid kit gear ({@link BspRaidKits#isKitItem}).
     */
    public static int drain(ItemStack stack, int mB, boolean simulate) {
        if (mB <= 0 || stack.getCount() != 1 || RaidMark.isKitItem(stack)) {
            return 0;
        }
        int stored = stored(stack), out = Math.min(mB, stored);
        if (out > 0 && !simulate) {
            PlasmaItems.setStored(stack, stored - out);
        }
        return out;
    }

    /**
     * Puts up to {@code mB} in and returns what fitted. With {@code simulate} nothing changes. Stamps no power. For recipe pages and
     * tests: unlike {@link #drain} it does not refuse raid kit gear. 0, and nothing changed, for an amount of 0 or less, a stack that
     * is no container and a stack of more than one.
     */
    public static int fill(ItemStack stack, int mB, boolean simulate) {
        if (mB <= 0 || stack.getCount() != 1) {
            return 0;
        }
        int stored = stored(stack), in = Math.min(mB, capacity(stack) - stored);
        if (in > 0 && !simulate) {
            PlasmaItems.setStored(stack, stored + in);
        }
        return in;
    }

    /** One empty stack of every container, cells first, by tier; fresh stacks each call. For recipe pages and tests, once items are registered. */
    public static List<ItemStack> containers() {
        List<ItemStack> out = new ArrayList<>();
        add(out, PlasmaItems::isCell);
        add(out, PlasmaItems::isBattery);
        return out;
    }

    /** The items are registered tier by tier, so their order there is the order here. */
    private static void add(List<ItemStack> out, Predicate<ItemStack> kind) {
        ModItems.PROJECTOR_ITEMS.stream().map(item -> new ItemStack(item.get())).filter(kind).forEach(out::add);
    }
}
