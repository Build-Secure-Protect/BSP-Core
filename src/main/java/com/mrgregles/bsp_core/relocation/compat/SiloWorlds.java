package com.mrgregles.bsp_core.relocation.compat;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.lang.reflect.Method;

/**
 * Ballistix keeps one list of silos for all worlds and names no world in it, so silos at the same coordinates in two worlds share an
 * entry. It may go only when no other world has a silo there on that frequency. A world where the place is not loaded is not asked: a silo
 * puts itself on the list as it loads. Reflection only.
 */
public final class SiloWorlds {
    private static Method frequency;

    private SiloWorlds() {}

    /** Whether a world other than {@code but} has a loaded silo or control panel at {@code pos} on {@code wanted}. */
    public static boolean elsewhere(MinecraftServer server, ResourceKey<Level> but, BlockPos pos, int wanted) {
        for (ServerLevel level : server.getAllLevels()) {
            if (level.dimension().equals(but)) {
                continue;
            }
            var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
            BlockEntity be = chunk == null ? null : chunk.getBlockEntity(pos);
            if (be != null && Integer.valueOf(wanted).equals(frequencyOf(be))) {
                return true;
            }
        }
        return false;
    }

    /** The frequency of a silo or control panel, or null for any other block entity. */
    private static Integer frequencyOf(BlockEntity be) {
        try {
            if (frequency == null) {
                frequency = Class.forName("ballistix.api.silo.ILauncherControlPanel").getMethod("getFrequency");
            }
            return frequency.getDeclaringClass().isInstance(be) ? (Integer) frequency.invoke(be) : null;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Ballistix is not the version BSP-Core knows (1.2)", e);
        }
    }
}
