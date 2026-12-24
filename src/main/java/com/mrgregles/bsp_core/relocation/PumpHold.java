package com.mrgregles.bsp_core.relocation;

import it.unimi.dsi.fastutil.PriorityQueue;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/**
 * Create's hose pulley against a place a move holds: it takes or gives a block of fluid and never looks whether the block changed, so a
 * held place (which refuses the change) is one it has to wait at. By reflection: Create may not be there.
 */
public final class PumpHold {
    private PumpHold() {}

    /** Whether the next block the pulley's {@code behaviour} would take, the first of its {@code queue}, is in a held place. */
    public static boolean nextIsHeld(Object behaviour, PriorityQueue<?> queue) {
        if (queue == null || queue.isEmpty()) {
            return false;
        }
        try {
            Object entry = queue.first();
            BlockPos pos = (BlockPos) entry.getClass().getMethod("pos").invoke(entry);
            Level level = (Level) behaviour.getClass().getMethod("getWorld").invoke(behaviour);
            return level != null && Freeze.guards(level, pos);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Create's hose pulley is not the version BSP-Core knows", e);
        }
    }

    /** The answer "nothing can be poured here" of the pulley's {@code behaviour}. */
    public static Object blocking(Object behaviour) {
        try {
            Class<?> type = Class.forName("com.simibubi.create.content.fluids.transfer.FluidFillingBehaviour$SpaceType", true, behaviour.getClass().getClassLoader());
            for (Object o : type.getEnumConstants()) {
                if (((Enum<?>) o).name().equals("BLOCKING")) {
                    return o;
                }
            }
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException("Create's hose pulley is not the version BSP-Core knows", e);
        }
        throw new IllegalStateException("Create's hose pulley has no BLOCKING space");
    }
}
