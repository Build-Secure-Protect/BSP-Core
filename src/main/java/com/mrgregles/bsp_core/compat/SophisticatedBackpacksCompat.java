package com.mrgregles.bsp_core.compat;

import com.mrgregles.bsp_core.BSPCore;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.items.IItemHandlerModifiable;

import javax.annotation.Nullable;
import java.lang.reflect.Method;
import java.util.Optional;
import java.util.UUID;

/**
 * Sophisticated Backpacks (optional, by reflection; BSP-Core never loads one of its classes directly). A backpack keeps its contents
 * in the world's saved data under the {@code contentsUuid} in its tag, not in the item. A backpack in use keeps its slots in memory in
 * its wrapper and writes them back over the saved contents at its next change, so its slots are changed only through that wrapper:
 * the stack's own wrapper capability, then its inventory handler, whose changes are saved at once. The methods are looked up once.
 */
public final class SophisticatedBackpacksCompat {
    private SophisticatedBackpacksCompat() {}

    public static final String MOD_ID = "sophisticatedbackpacks";
    /** The key of a backpack's contents id in its tag. */
    public static final String CONTENTS_UUID = "contentsUuid";

    private static boolean looked;
    @Nullable private static Capability<?> wrapperCap;
    @Nullable private static Method inventoryHandler;
    @Nullable private static Method upgradeHandler;

    /** True when the mod is loaded and its wrapper capability and inventory handler were found. */
    public static boolean present() {
        lookUp();
        return wrapperCap != null && inventoryHandler != null;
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
            Object cap = Class.forName("net.p3pp3rf1y.sophisticatedbackpacks.api.CapabilityBackpackWrapper").getMethod("getCapabilityInstance").invoke(null);
            Class<?> wrapper = Class.forName("net.p3pp3rf1y.sophisticatedcore.api.IStorageWrapper");
            Method handler = wrapper.getMethod("getInventoryHandler");
            Method upgrades = wrapper.getMethod("getUpgradeHandler");
            if (cap instanceof Capability<?> c) {
                wrapperCap = c;
                inventoryHandler = handler;
                upgradeHandler = upgrades;
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            BSPCore.LOGGER.warn("Sophisticated Backpacks is loaded but its backpack wrapper could not be found ({}); raid kit gear in backpacks is not checked", e.toString());
        }
    }

    /** The contents id of a backpack stack that has stored anything; empty for any other stack (works without the mod). */
    public static Optional<UUID> contentsUuid(ItemStack stack) {
        CompoundTag tag = stack.isEmpty() ? null : stack.getTag();
        return tag != null && tag.hasUUID(CONTENTS_UUID) ? Optional.of(tag.getUUID(CONTENTS_UUID)) : Optional.empty();
    }

    /** The live slots of a backpack stack (its wrapper's inventory handler), or null when it is no backpack or the mod is absent. */
    @Nullable
    public static IItemHandlerModifiable slots(ItemStack stack) {
        return handler(stack, inventoryHandler);
    }

    /**
     * The live upgrade slots of a backpack stack (its wrapper's upgrade handler), or null. Upgrades keep real items in their own tags
     * (a crafting grid, a furnace's input and fuel), saved with the backpack's contents.
     */
    @Nullable
    public static IItemHandlerModifiable upgradeSlots(ItemStack stack) {
        return handler(stack, upgradeHandler);
    }

    @Nullable
    private static IItemHandlerModifiable handler(ItemStack stack, @Nullable Method getter) {
        if (!present() || getter == null || contentsUuid(stack).isEmpty()) {
            return null;
        }
        try {
            Optional<?> wrapper = stack.getCapability(wrapperCap).resolve();
            Object handler = wrapper.isPresent() ? getter.invoke(wrapper.get()) : null;
            return handler instanceof IItemHandlerModifiable m ? m : null;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            BSPCore.LOGGER.warn("Sophisticated Backpacks: the slots of backpack {} could not be read: {}", contentsUuid(stack).orElse(null), e.toString());
            return null;
        }
    }
}
