package com.mrgregles.bsp_core.client;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.fml.ModList;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/**
 * Culling for block entities that draw past their own block.
 *
 * <p>The game draws a block entity only while the 16-block chunk section it stands in is on screen, unless its renderer's
 * {@code shouldRenderOffScreen} says otherwise. A machine whose drawing reaches into the next section (a tank's far side, a
 * centrifuge's top layers, a factory's back) would vanish while part of it is still in view, so {@link #leavesSection} asks for the
 * other list exactly when the render box leaves the section. The pack's Entity Culling never hides a block entity in that list,
 * but it still works out for every block entity whether it is hidden behind blocks; {@link #hidden} reads that answer, so the
 * renderer's {@code shouldRender} can skip it itself. Without Entity Culling nothing is hidden behind blocks, as in plain Minecraft.
 */
public final class Culling {
    private Culling() {}

    /** Entity Culling's {@code Cullable.isCulled} and {@code isForcedVisible}, which it mixes into every block entity; null without it. */
    private static final MethodHandle CULLED, FORCED;

    static {
        MethodHandle culled = null, forced = null;
        if (ModList.get() != null && ModList.get().isLoaded("entityculling")) {
            try {
                Class<?> c = Class.forName("dev.tr7zw.entityculling.versionless.access.Cullable");
                MethodHandles.Lookup l = MethodHandles.publicLookup();
                culled = l.findVirtual(c, "isCulled", MethodType.methodType(boolean.class)).asType(MethodType.methodType(boolean.class, Object.class));
                forced = l.findVirtual(c, "isForcedVisible", MethodType.methodType(boolean.class)).asType(MethodType.methodType(boolean.class, Object.class));
            } catch (ReflectiveOperationException | LinkageError e) {
                culled = null;
                forced = null;
            }
        }
        CULLED = culled;
        FORCED = forced;
    }

    /** Whether the render box reaches outside the chunk section the block entity stands in. */
    public static boolean leavesSection(BlockEntity be) {
        AABB b = be.getRenderBoundingBox();
        BlockPos p = be.getBlockPos();
        int sx = SectionPos.blockToSectionCoord(p.getX()), sy = SectionPos.blockToSectionCoord(p.getY()), sz = SectionPos.blockToSectionCoord(p.getZ());
        return SectionPos.blockToSectionCoord(Mth.floor(b.minX)) != sx || SectionPos.blockToSectionCoord(Mth.ceil(b.maxX) - 1) != sx
                || SectionPos.blockToSectionCoord(Mth.floor(b.minY)) != sy || SectionPos.blockToSectionCoord(Mth.ceil(b.maxY) - 1) != sy
                || SectionPos.blockToSectionCoord(Mth.floor(b.minZ)) != sz || SectionPos.blockToSectionCoord(Mth.ceil(b.maxZ) - 1) != sz;
    }

    /** Whether Entity Culling (when installed) has found this block entity hidden behind blocks. */
    public static boolean hidden(BlockEntity be) {
        if (CULLED == null) {
            return false;
        }
        try {
            return (boolean) CULLED.invokeExact((Object) be) && !(boolean) FORCED.invokeExact((Object) be);
        } catch (Throwable t) {
            return false;
        }
    }
}
