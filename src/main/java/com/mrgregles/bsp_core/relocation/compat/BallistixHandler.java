package com.mrgregles.bsp_core.relocation.compat;

import com.mrgregles.bsp_core.relocation.RelocationHandler;
import com.mrgregles.bsp_core.relocation.Shift;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.common.capabilities.Capability;

import java.lang.reflect.Field;
import java.util.Map;
import java.util.Set;

/**
 * Ballistix's list of launch silos (RL-A9k, wider sweep): a map from frequency to positions, kept once for the server on the overworld
 * and read by the laser designator. A silo adds itself as it loads and takes itself off only when it is broken, so a move left the old
 * place on the list. {@link #moved} moves the entry along. The list names no world: a position is the base's when it stands where its
 * blocks went, and stays on the list too while another world has a silo there ({@link SiloWorlds}). Reflection only.
 */
public final class BallistixHandler implements RelocationHandler {
    private final Capability<?> registry;
    private final Field silos;

    public BallistixHandler() {
        try {
            registry = (Capability<?>) Class.forName("ballistix.registers.BallistixCapabilities").getField("SILO_REGISTRY").get(null);
            silos = Class.forName("ballistix.api.capability.CapabilitySiloRegistry").getDeclaredField("siloMap");
            silos.setAccessible(true);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Ballistix is not the version BSP-Core's relocation knows (1.2)", e);
        }
    }

    @Override
    public String name() {
        return "Ballistix silos";
    }

    @Override
    @SuppressWarnings("unchecked")
    public void moved(ServerLevel level, Shift shift) {
        Object list = level.getServer().overworld().getCapability(registry).orElse(null);
        if (list == null) {
            return;
        }
        try {
            for (Map.Entry<Integer, Set<BlockPos>> of : ((Map<Integer, Set<BlockPos>>) silos.get(list)).entrySet()) {
                Set<BlockPos> at = of.getValue();
                for (BlockPos pos : at.stream().filter(shift::covers).toList()) {
                    if (!SiloWorlds.elsewhere(level.getServer(), shift.from().dimension(), pos, of.getKey())) {
                        at.remove(pos);
                    }
                    if (shift.carries()) {
                        at.add(shift.apply(pos));
                    }
                }
            }
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }
}
