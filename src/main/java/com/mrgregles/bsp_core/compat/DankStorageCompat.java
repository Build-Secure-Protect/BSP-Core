package com.mrgregles.bsp_core.compat;

import com.mrgregles.bsp_core.BSPCore;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.fml.ModList;

import javax.annotation.Nullable;
import java.lang.reflect.Method;

/**
 * Dank Storage (optional, by reflection; BSP-Core never loads one of its classes directly). A dank keeps its contents in the world's
 * saved data under a frequency, one inventory object per frequency that every open screen shares, so a change made through it is what
 * the player sees. A dank slot can hold far more than 64. The methods are looked up once.
 */
public final class DankStorageCompat {
    private DankStorageCompat() {}

    public static final String MOD_ID = "dankstorage";
    private static final int INVALID = -1;

    private static boolean looked;
    @Nullable private static Class<?> dankItem;
    @Nullable private static Method getFrequency;
    @Nullable private static Method getBagInventory;
    @Nullable private static Method size;
    @Nullable private static Method getItem;
    @Nullable private static Method setItem;

    /** True when the mod is loaded and every method used here was found. */
    public static boolean present() {
        lookUp();
        return setItem != null;
    }

    private static synchronized void lookUp() {
        if (looked) {
            return;
        }
        looked = true;
        if (!ModList.get().isLoaded(MOD_ID)) {
            return;
        }
        try {
            Class<?> item = Class.forName("tfar.dankstorage.item.CDankItem");
            Class<?> utils = Class.forName("tfar.dankstorage.utils.CommonUtils");
            Class<?> inv = Class.forName("tfar.dankstorage.inventory.DankInterface");
            Method freq = utils.getMethod("getFrequency", ItemStack.class);
            Method bag = utils.getMethod("getBagInventory", ItemStack.class, Level.class);
            Method sz = inv.getMethod("getContainerSizeDank");
            Method get = inv.getMethod("getItemDank", int.class);
            Method set = inv.getMethod("setItemDank", int.class, ItemStack.class);
            dankItem = item;
            getFrequency = freq;
            getBagInventory = bag;
            size = sz;
            getItem = get;
            setItem = set;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            BSPCore.LOGGER.warn("Dank Storage is loaded but its inventory could not be found ({}); raid kit gear in danks is not checked", e.toString());
        }
    }

    /** True for a dank item (false without the mod). */
    public static boolean isDank(ItemStack stack) {
        return present() && !stack.isEmpty() && dankItem.isInstance(stack.getItem());
    }

    /** A dank's frequency, or -1 when it has none yet (it has never stored anything) or it is no dank. */
    public static int frequency(ItemStack stack) {
        if (!isDank(stack)) {
            return INVALID;
        }
        try {
            return getFrequency.invoke(null, stack) instanceof Integer f ? f : INVALID;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return INVALID;
        }
    }

    /** The live contents of a dank with a frequency, or null. */
    @Nullable
    public static Slots slots(ItemStack stack, Level level) {
        if (frequency(stack) == INVALID) {
            return null;
        }
        try {
            Object inv = getBagInventory.invoke(null, stack, level);
            return inv == null ? null : new Slots(inv);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            BSPCore.LOGGER.warn("Dank Storage: the contents of dank {} could not be read: {}", frequency(stack), e.toString());
            return null;
        }
    }

    /** One dank's live inventory. */
    public static final class Slots {
        private final Object inv;

        private Slots(Object inv) {
            this.inv = inv;
        }

        public int size() {
            try {
                return size.invoke(inv) instanceof Integer n ? n : 0;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                return 0;
            }
        }

        public ItemStack get(int slot) {
            try {
                return getItem.invoke(inv, slot) instanceof ItemStack s ? s : ItemStack.EMPTY;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                return ItemStack.EMPTY;
            }
        }

        /** Empties the whole slot (however many it held). */
        public void clear(int slot) {
            set(slot, ItemStack.EMPTY);
        }

        /** Puts a stack in a slot (any count the dank allows); the dank saves its data itself on the change. Read it back to know. */
        public void set(int slot, ItemStack stack) {
            try {
                setItem.invoke(inv, slot, stack);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                BSPCore.LOGGER.warn("Dank Storage: a slot could not be changed: {}", e.toString());
            }
        }
    }
}
