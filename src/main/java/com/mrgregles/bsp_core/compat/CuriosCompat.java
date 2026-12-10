package com.mrgregles.bsp_core.compat;

import com.mrgregles.bsp_core.BSPCore;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.items.IItemHandlerModifiable;

import javax.annotation.Nullable;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Curios (optional, by reflection) for the raid kit rules: a player's live Curios slot handlers, worn and cosmetic. The methods are
 * read once from Curios' public interfaces, so a non-public implementation class can still be called. Nothing runs without Curios.
 */
public final class CuriosCompat {
    private CuriosCompat() {}

    private static boolean looked;
    @Nullable private static Method inventory, curios, stacks, cosmetics;

    private static synchronized boolean ready() {
        if (!looked) {
            looked = true;
            if (ModList.get().isLoaded("curios")) {
                try {
                    Method inv = Class.forName("top.theillusivec4.curios.api.CuriosApi").getMethod("getCuriosInventory", LivingEntity.class);
                    Method map = Class.forName("top.theillusivec4.curios.api.type.capability.ICuriosItemHandler").getMethod("getCurios");
                    Class<?> stacksApi = Class.forName("top.theillusivec4.curios.api.type.inventory.ICurioStacksHandler");
                    Method worn = stacksApi.getMethod("getStacks");
                    Method cosmetic = null;
                    try {
                        cosmetic = stacksApi.getMethod("getCosmeticStacks");
                    } catch (NoSuchMethodException e) {
                        // an older Curios without cosmetic slots: the worn ones are still checked
                    }
                    inventory = inv;
                    curios = map;
                    cosmetics = cosmetic;
                    stacks = worn;
                } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                    BSPCore.LOGGER.warn("Curios is loaded but its slots could not be found ({}); raid kit gear in Curios slots is not checked", e.toString());
                }
            }
        }
        return stacks != null;
    }

    /** The entity's Curios slot handlers (worn, then cosmetic), live; empty without Curios or on a failure (logged). */
    public static List<IItemHandlerModifiable> handlers(LivingEntity entity) {
        List<IItemHandlerModifiable> out = new ArrayList<>();
        if (!ready()) {
            return out;
        }
        try {
            Object handler = ((LazyOptional<?>) inventory.invoke(null, entity)).orElse(null);
            if (handler == null) {
                return out;
            }
            for (Object slotType : ((Map<?, ?>) curios.invoke(handler)).values()) {
                for (Method getter : cosmetics == null ? new Method[] {stacks} : new Method[] {stacks, cosmetics}) {
                    if (getter.invoke(slotType) instanceof IItemHandlerModifiable items) {
                        out.add(items);
                    }
                }
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            BSPCore.LOGGER.warn("Curios: the slots of {} could not be read: {}", entity.getName().getString(), e.toString());
        }
        return out;
    }
}
