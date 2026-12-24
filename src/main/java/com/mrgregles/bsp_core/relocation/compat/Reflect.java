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
}
