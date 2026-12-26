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
    private final Class<?> mutable, block;
    private final Method byId, uid, add, remove, read, write, standsFor, sync;
    private final java.lang.reflect.Field held, heldId;
    private final java.lang.reflect.Constructor<?> proxy;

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
            byId = m.getMethod("getWaystoneById", java.util.UUID.class);
            uid = waystone.getMethod("getWaystoneUid");
            add = m.getMethod("addWaystone", waystone);
            remove = m.getMethod("removeWaystone", waystone);
            Class<?> record = Class.forName("net.blay09.mods.waystones.core.Waystone");
            read = record.getMethod("read", net.minecraft.nbt.CompoundTag.class);
            write = record.getMethod("write", waystone, net.minecraft.nbt.CompoundTag.class);
            block = Class.forName("net.blay09.mods.waystones.block.entity.WaystoneBlockEntityBase");
            standsFor = block.getMethod("getWaystone");
            sync = block.getMethod("sync");
            held = Reflect.field(block, "waystone");
            heldId = Reflect.field(block, "waystoneUid");
            proxy = Class.forName("net.blay09.mods.waystones.core.WaystoneProxy").getConstructor(MinecraftServer.class, java.util.UUID.class);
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

    private List<?> here(Object records, ServerLevel level, com.mrgregles.bsp_core.relocation.Box box, java.util.function.Predicate<BlockPos> inside) {
        return ((Stream<?>) call(waystones, records)).filter(w -> level.dimension().equals(call(dimension, w))
                && Reflect.in(box, inside, (BlockPos) call(pos, w))).toList();
    }

    /** FR-7: a waystone broken at the landing has no record any more, and its block made a nameless new one as it was put back. */
    @Override
    public net.minecraft.nbt.CompoundTag outside(ServerLevel level, com.mrgregles.bsp_core.relocation.Box box, java.util.function.Predicate<BlockPos> inside, List<net.minecraft.nbt.Tag> data) {
        net.minecraft.nbt.ListTag rows = new net.minecraft.nbt.ListTag(), blocks = new net.minecraft.nbt.ListTag();
        for (Object w : here(call(manager, null, level.getServer()), level, box, inside)) {
            rows.add((net.minecraft.nbt.CompoundTag) call(write, null, w, new net.minecraft.nbt.CompoundTag()));
        }
        for (var be : Reflect.standing(level, box, inside)) {
            Object id = block.isInstance(be) ? call(uid, call(standsFor, be)) : null;
            if (id != null) {
                net.minecraft.nbt.CompoundTag t = Reflect.at(be.getBlockPos());
                t.putUUID("Waystone", (java.util.UUID) id);
                blocks.add(t);
            }
        }
        net.minecraft.nbt.CompoundTag out = Reflect.rows(rows);
        out.put("Blocks", blocks);
        return out;
    }

    @Override
    public void outsideBack(ServerLevel level, com.mrgregles.bsp_core.relocation.Box box, java.util.function.Predicate<BlockPos> inside, net.minecraft.nbt.CompoundTag saved,
                            @javax.annotation.Nullable Shift shift) {
        Object records = call(manager, null, level.getServer());
        here(records, level, box, inside).forEach(w -> call(remove, records, w));
        Reflect.rows(saved).forEach(t -> call(add, records, call(read, null, t)));
        for (net.minecraft.nbt.Tag raw : saved.getList("Blocks", net.minecraft.nbt.Tag.TAG_COMPOUND)) {
            net.minecraft.nbt.CompoundTag t = (net.minecraft.nbt.CompoundTag) raw;
            java.util.UUID id = t.getUUID("Waystone");
            var be = level.getBlockEntity(Reflect.at(t));
            if (block.isInstance(be) && ((java.util.Optional<?>) call(byId, records, id)).isPresent()) {
                try {
                    held.set(be, proxy.newInstance(level.getServer(), id));
                    heldId.set(be, id);
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException(e);
                }
                be.setChanged();
                call(sync, be);
            }
        }
    }
}
