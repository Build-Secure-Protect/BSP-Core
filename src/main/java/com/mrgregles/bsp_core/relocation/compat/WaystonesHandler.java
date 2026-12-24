package com.mrgregles.bsp_core.relocation.compat;

import com.mrgregles.bsp_core.relocation.RelocationHandler;
import com.mrgregles.bsp_core.relocation.Shift;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.List;
import java.util.stream.Stream;

/**
 * Waystones in a relocation (RL-5h), by reflection.
 *
 * <p>Each waystone has a record in {@code WaystoneManager} (world saved data), found by the waystone's id, which its block carries;
 * the record holds where the waystone stands, and that is where players are teleported. The block's {@code onRemove} deletes the
 * record; nothing moves it. Moved, the waystone at the landing kept its id and name but its record named the old place.
 * {@link #moved} sets each record standing where blocks went to its new position (Waystones' own {@code setPos}).
 */
public final class WaystonesHandler implements RelocationHandler {
    private final Method manager, waystones, dimension, pos, setPos;
    private final Class<?> mutable;

    public WaystonesHandler() {
        try {
            Class<?> m = Class.forName("net.blay09.mods.waystones.core.WaystoneManager");
            Class<?> waystone = Class.forName("net.blay09.mods.waystones.api.IWaystone");
            mutable = Class.forName("net.blay09.mods.waystones.api.IMutableWaystone");
            manager = m.getMethod("get", MinecraftServer.class);
            waystones = m.getMethod("getWaystones");
            dimension = waystone.getMethod("getDimension");
            pos = waystone.getMethod("getPos");
            setPos = mutable.getMethod("setPos", BlockPos.class);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Waystones is not the version BSP-Core's relocation knows (14.1)", e);
        }
    }

    @Override
    public String name() {
        return "Waystones";
    }

    private static Object call(Method m, Object on, Object... args) {
        try {
            return m.invoke(on, args);
        } catch (InvocationTargetException e) {
            throw e.getCause() instanceof RuntimeException r ? r : new IllegalStateException(e.getCause());
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public void moved(ServerLevel level, Shift shift) {
        Object records = call(manager, null, level.getServer());
        List<?> all = ((Stream<?>) call(waystones, records)).toList();
        boolean changed = false;
        for (Object w : all) {
            if (!mutable.isInstance(w) || !shift.from().dimension().equals((ResourceKey<?>) call(dimension, w))) {
                continue;
            }
            BlockPos at = (BlockPos) call(pos, w);
            if (shift.covers(at)) {
                call(setPos, w, shift.apply(at)); // where players are teleported
                changed = true;
            }
        }
        if (changed && records instanceof SavedData data) {
            data.setDirty();
        }
    }
}
