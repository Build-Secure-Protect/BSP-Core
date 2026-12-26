package com.mrgregles.bsp_core.relocation.compat;

import com.mrgregles.bsp_core.relocation.RelocationHandler;
import com.mrgregles.bsp_core.relocation.Shift;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.capabilities.Capability;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/**
 * Voltaic's radiation (Electrodynamics, Nuclear Science, Ballistix) in a move (Completion Plan RL-A5, sweep finding): a radioactive
 * block (raw uranium or thorium ore and the like) adds a permanent radiation source at its position to the world's radiation manager
 * (a world capability) as it is placed and takes it away as it is broken. A move runs neither, so the source stayed at the old place
 * (still harming whoever stood there) and the moved block gave none. {@link #moved} takes every permanent source standing where blocks
 * went and adds it again at the new place (in the landing's world), with the same strength. So go the sources that
 * run out (a machine's, and what fades after one), each with what is left of it (RL-A9k). Reflection only.
 */
public final class VoltaicRadiationHandler implements RelocationHandler {
    private final Capability<?> manager;
    private final Method permanent, add, remove, amount, strength, distance, temporary, ticks, location, linger, combine;
    private final Constructor<?> source;
    private final Running temporaries, fading;

    public VoltaicRadiationHandler() {
        try {
            manager = (Capability<?>) Class.forName("voltaic.registers.VoltaicCapabilities").getField("CAPABILITY_RADIATIONMANAGER").get(null);
            Class<?> mgr = Class.forName("voltaic.api.radiation.util.IRadiationManager");
            Class<?> src = Class.forName("voltaic.api.radiation.SimpleRadiationSource");
            permanent = mgr.getMethod("getPermanentSources", Level.class);
            add = mgr.getMethod("addRadiationSource", src, Level.class);
            remove = mgr.getMethod("removeRadiationSource", BlockPos.class, boolean.class, Level.class);
            amount = src.getMethod("amount");
            strength = src.getMethod("strength");
            distance = src.getMethod("distance");
            temporary = src.getMethod("isTemporary");
            ticks = src.getMethod("ticks");
            location = src.getMethod("location");
            linger = src.getMethod("shouldLinger");
            combine = src.getMethod("shouldCombine");
            temporaries = new Running("temporarySources", "voltaic.api.radiation.util.IRadiationManager$TemporaryRadiationSource",
                    new String[]{"ticks", "strength", "radiation", "leaveFading", "distance"}, int.class, double.class, double.class, boolean.class, int.class, BlockPos.class);
            fading = new Running("fadingSources", "voltaic.api.radiation.util.IRadiationManager$FadingRadiationSource",
                    new String[]{"distance", "strength", "radiation"}, int.class, double.class, double.class, BlockPos.class);
            source = src.getConstructor(double.class, double.class, int.class, boolean.class, int.class, BlockPos.class, boolean.class, boolean.class);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Voltaic is not the version BSP-Core's relocation knows (1.2)", e);
        }
    }

    @Override
    public String name() {
        return "Voltaic radiation";
    }

    /**
     * Permanent sources where blocks went pass to the new place. A restore of a move stopped before the handlers ran ({@link
     * Shift#carries} false) only drops the landing's (the old place's never left).
     */
    @Override
    public void moved(ServerLevel level, Shift shift) {
        try {
            Object here = level.getCapability(manager).orElse(null);
            if (here == null) {
                return;
            }
            List<Object> going = new ArrayList<>();
            for (Object s : (List<?>) permanent.invoke(here, level)) {
                if (shift.covers((BlockPos) location.invoke(s))) {
                    going.add(s);
                }
            }
            ServerLevel to = shift.otherWorld() ? level.getServer().getLevel(shift.toDimension()) : level;
            Object there = to == null ? null : to.getCapability(manager).orElse(null);
            for (Object s : going) {
                BlockPos at = (BlockPos) location.invoke(s);
                remove.invoke(here, at, false, level); // false: no fading trace left behind, as nothing broke
                if (shift.carries() && there != null) {
                    add.invoke(there, source.newInstance(amount.invoke(s), strength.invoke(s), distance.invoke(s), temporary.invoke(s), ticks.invoke(s),
                            shift.apply(at), linger.invoke(s), combine.invoke(s)), to);
                }
            }
            temporaries.move(here, there, shift);
            fading.move(here, there, shift);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The manager's map of one kind of source that runs out: by position, each source naming its position itself too. */
    private static final class Running {
        private final java.lang.reflect.Field map;
        private final java.lang.reflect.Field[] parts;
        private final Constructor<?> make;

        Running(String map, String type, String[] parts, Class<?>... args) throws ReflectiveOperationException {
            this.map = Class.forName("voltaic.api.radiation.RadiationManager").getDeclaredField(map);
            this.map.setAccessible(true);
            Class<?> c = Class.forName(type);
            this.parts = new java.lang.reflect.Field[parts.length];
            for (int i = 0; i < parts.length; i++) {
                this.parts[i] = c.getField(parts[i]);
            }
            make = c.getConstructor(args);
        }

        @SuppressWarnings("unchecked")
        void move(Object here, Object there, Shift shift) throws ReflectiveOperationException {
            java.util.Map<BlockPos, Object> old = (java.util.Map<BlockPos, Object>) map.get(here);
            for (BlockPos at : old.keySet().stream().filter(shift::covers).toList()) {
                Object s = old.remove(at);
                if (shift.carries() && there != null) {
                    Object[] v = new Object[parts.length + 1];
                    for (int i = 0; i < parts.length; i++) {
                        v[i] = parts[i].get(s);
                    }
                    v[parts.length] = shift.apply(at);
                    ((java.util.Map<BlockPos, Object>) map.get(there)).put(shift.apply(at), make.newInstance(v));
                }
            }
        }
    }

    /** The permanent sources in the place. */
    private List<Object> here(Object on, ServerLevel level, com.mrgregles.bsp_core.relocation.Box box, java.util.function.Predicate<BlockPos> inside)
            throws ReflectiveOperationException {
        List<Object> out = new ArrayList<>();
        for (Object s : (List<?>) permanent.invoke(on, level)) {
            if (Reflect.in(box, inside, (BlockPos) location.invoke(s))) {
                out.add(s);
            }
        }
        return out;
    }

    /** FR-7: a radioactive block broken at the landing took its source with it. Sources that run out are left as they are. */
    @Override
    public net.minecraft.nbt.CompoundTag outside(ServerLevel level, com.mrgregles.bsp_core.relocation.Box box, java.util.function.Predicate<BlockPos> inside, List<net.minecraft.nbt.Tag> data) {
        try {
            net.minecraft.nbt.ListTag rows = new net.minecraft.nbt.ListTag();
            Object on = level.getCapability(manager).orElse(null);
            for (Object s : on == null ? List.of() : here(on, level, box, inside)) {
                net.minecraft.nbt.CompoundTag t = Reflect.at((BlockPos) location.invoke(s));
                t.putDouble("Amount", (Double) amount.invoke(s));
                t.putDouble("Strength", (Double) strength.invoke(s));
                t.putInt("Distance", (Integer) distance.invoke(s));
                t.putBoolean("Temporary", (Boolean) temporary.invoke(s));
                t.putInt("Ticks", (Integer) ticks.invoke(s));
                t.putBoolean("Linger", (Boolean) linger.invoke(s));
                t.putBoolean("Combine", (Boolean) combine.invoke(s));
                rows.add(t);
            }
            return Reflect.rows(rows);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public void outsideBack(ServerLevel level, com.mrgregles.bsp_core.relocation.Box box, java.util.function.Predicate<BlockPos> inside, net.minecraft.nbt.CompoundTag saved,
                            @javax.annotation.Nullable Shift shift) {
        try {
            Object on = level.getCapability(manager).orElse(null);
            if (on == null) {
                return;
            }
            for (Object s : here(on, level, box, inside)) {
                remove.invoke(on, location.invoke(s), false, level);
            }
            for (net.minecraft.nbt.CompoundTag t : Reflect.rows(saved)) {
                add.invoke(on, source.newInstance(t.getDouble("Amount"), t.getDouble("Strength"), t.getInt("Distance"), t.getBoolean("Temporary"),
                        t.getInt("Ticks"), Reflect.at(t), t.getBoolean("Linger"), t.getBoolean("Combine")), level);
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }
}
