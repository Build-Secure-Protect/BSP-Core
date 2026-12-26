package com.mrgregles.bsp_core.relocation.compat;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

/** Small reflection helpers for the RL-5l handlers: a call that unwraps the mod's own exception, and a field made readable. */
final class Reflect {
    private Reflect() {}

    static Object call(Method m, Object on, Object... args) {
        try {
            return m.invoke(on, args);
        } catch (InvocationTargetException e) {
            throw e.getCause() instanceof RuntimeException r ? r : new IllegalStateException(e.getCause());
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    static Field field(Class<?> c, String name) throws NoSuchFieldException {
        Field f = c.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    static Object get(Field f, Object on) {
        try {
            return f.get(on);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    // ---- FR-7: what the handlers save of a place for a full rollback

    static boolean in(com.mrgregles.bsp_core.relocation.Box box, java.util.function.Predicate<net.minecraft.core.BlockPos> inside, net.minecraft.core.BlockPos p) {
        return box.contains(p) && inside.test(p);
    }

    /** The block entities standing in the place, in a list of their own. */
    static java.util.List<net.minecraft.world.level.block.entity.BlockEntity> standing(net.minecraft.server.level.ServerLevel level,
            com.mrgregles.bsp_core.relocation.Box box, java.util.function.Predicate<net.minecraft.core.BlockPos> inside) {
        java.util.List<net.minecraft.world.level.block.entity.BlockEntity> out = new java.util.ArrayList<>();
        for (int cx = box.minChunkX(); cx <= box.maxChunkX(); cx++) {
            for (int cz = box.minChunkZ(); cz <= box.maxChunkZ(); cz++) {
                for (var be : level.getChunk(cx, cz).getBlockEntities().values()) {
                    if (in(box, inside, be.getBlockPos())) {
                        out.add(be);
                    }
                }
            }
        }
        return out;
    }

    static net.minecraft.nbt.CompoundTag rows(net.minecraft.nbt.ListTag rows) {
        net.minecraft.nbt.CompoundTag out = new net.minecraft.nbt.CompoundTag();
        out.put("Rows", rows);
        return out;
    }

    static java.util.List<net.minecraft.nbt.CompoundTag> rows(net.minecraft.nbt.CompoundTag saved) {
        return saved.getList("Rows", net.minecraft.nbt.Tag.TAG_COMPOUND).stream().map(t -> (net.minecraft.nbt.CompoundTag) t).toList();
    }

    static net.minecraft.nbt.CompoundTag at(net.minecraft.core.BlockPos p) {
        net.minecraft.nbt.CompoundTag t = new net.minecraft.nbt.CompoundTag();
        t.putLong("Pos", p.asLong());
        return t;
    }

    static net.minecraft.core.BlockPos at(net.minecraft.nbt.CompoundTag row) {
        return net.minecraft.core.BlockPos.of(row.getLong("Pos"));
    }
}
