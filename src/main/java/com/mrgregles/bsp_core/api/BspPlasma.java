package com.mrgregles.bsp_core.api;

import com.mrgregles.bsp_core.plasma.PlasmaItems;
import com.mrgregles.bsp_core.raid.RaidMark;
import com.mrgregles.bsp_core.registry.ModItems;
import com.mrgregles.bsp_core.totem.TotemUpgrades;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * The Wave Plasma in Power Cells and Plasma Batteries, as items (BSP-Weapons requests WP-R7 and WP-R10): what a stack holds and can hold,
 * taking plasma out of it, and the powers stamped into it. Nothing here reaches plasma in blocks, cables or the network.
 *
 * <p>{@link #isContainer}, {@link #stored}, {@link #capacity}, {@link #power} and every simulated call leave the stack exactly as it was (a stack without
 * a tag still has none), so they are safe on the client too. Change a stack only on the side that owns it, which for a real inventory is
 * the server. Gate new calls on {@link #VERSION}.
 *
 * <pre>{@code
 * if (BspPlasma.drain(cell, 8000, true) == 8000) { BspPlasma.drain(cell, 8000, false); }   // all of it or nothing
 * }</pre>
 */
public final class BspPlasma {
    private BspPlasma() {}

    /** 1: isContainer, stored, capacity, drain, fill, containers. 2: power, stamp. */
    public static final int VERSION = 2;

    /** A Power Cell or a Plasma Battery, of any tier, charged or not. */
    public static boolean isContainer(ItemStack stack) {
        return PlasmaItems.isChargeable(stack);
    }

    /** mB of Wave Plasma in it; 0 for anything else. Changes nothing. */
    public static int stored(ItemStack stack) {
        return isContainer(stack) ? Math.max(0, PlasmaItems.stored(stack)) : 0;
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

    /**
     * The level of {@code buff} stamped into it (since VERSION 2); 0 for a power it does not have, a power that item may not hold, a null
     * power and anything that is no container. Changes nothing.
     */
    public static int power(ItemStack stack, @Nullable TotemUpgrades.Buff buff) {
        return buff == null || !isContainer(stack) ? 0 : Math.max(0, PlasmaItems.powers(stack)[buff.ordinal()]);
    }

    /**
     * Sets the level of {@code buff} in it, 0 to take the power off, and returns whether it now has that level (since VERSION 2). For
     * recipe pages and tests: it costs no plasma. False, and nothing changed, for a stack that is no container, a stack of more than one,
     * a null power, a power that item may not hold, a level under 0 or over {@link TotemUpgrades.Buff#maxLevel()}, and one power more
     * than the item has room for by the server's config.
     */
    public static boolean stamp(ItemStack stack, @Nullable TotemUpgrades.Buff buff, int level) {
        if (buff == null || !isContainer(stack) || stack.getCount() != 1 || level < 0 || level > buff.maxLevel()
                || !List.of(PlasmaItems.allowed(stack)).contains(buff)) {
            return false;
        }
        int now = power(stack, buff);
        if (now == 0 && level > 0 && PlasmaItems.powerCount(stack) >= PlasmaItems.maxPowers(stack)) {
            return false;
        }
        if (now != level) {
            PlasmaItems.setPower(stack, buff, level);
        }
        return true;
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
