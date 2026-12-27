package com.mrgregles.bsp_core.compat;

import com.mrgregles.bsp_core.BSPCore;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.core.GlobalPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fml.ModList;

import javax.annotation.Nullable;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/**
 * World positions of blocks aboard a BSP-Mobile construct (BSP-Mobile request M-R1). Such a block stands in Valkyrien Skies'
 * shipyard, millions of blocks from where it is drawn, so every distance round a totem or a Projector is measured between world
 * positions from here. BSP-Mobile's {@code MobilePositions} is found by name: nothing of it is compiled against, and without
 * BSP-Mobile (or for anything not aboard) every call hands back the position it was given.
 *
 * <p>A position from here is for measuring, and for telling a player or an admin where something is. The block itself is still at its own position: that one goes to
 * {@code getBlockEntity}, the ledgers and anything that is remembered.
 */
public final class BspMobileBridge {
    public static final String MOD_ID = "bsp_mobile", POSITIONS = "com.mrgregles.bsp_mobile.api.MobilePositions";

    /** The two calls of {@code MobilePositions} used here. */
    public record Positions(MethodHandle point, MethodHandle block) {}

    /** BSP-Mobile's calls; null without it. Set once at the first question, when the mod list is complete. */
    private static final class Real {
        @Nullable
        static final Positions FOUND = ModList.get() != null && ModList.get().isLoaded(MOD_ID) ? find(POSITIONS) : null;
    }

    /** The GameTests' own stand-in for BSP-Mobile; null in play. */
    @Nullable
    private static volatile Positions standIn;
    private static volatile boolean failed;

    private BspMobileBridge() {}

    /** The projection calls of the class with this name, or null (and a log line) when it does not have them. */
    @Nullable
    public static Positions find(String className) {
        try {
            Class<?> c = Class.forName(className);
            MethodHandles.Lookup l = MethodHandles.publicLookup();
            return new Positions(l.findStatic(c, "toWorld", MethodType.methodType(Vec3.class, Level.class, Vec3.class)),
                    l.findStatic(c, "toWorld", MethodType.methodType(BlockPos.class, Level.class, BlockPos.class)));
        } catch (ReflectiveOperationException | LinkageError e) {
            BSPCore.LOGGER.error("BSP-Mobile is installed, but {} does not have the calls BSP-Core knows: totems aboard a construct are measured from the wrong place", className, e);
            return null;
        }
    }

    /** For the GameTests, which run without BSP-Mobile: answers in its place. Null takes it away again. */
    public static void standIn(@Nullable Positions positions) {
        standIn = positions;
    }

    @Nullable
    private static Positions positions() {
        Positions s = standIn;
        return s != null ? s : Real.FOUND;
    }

    /** Whether anything can be aboard a construct at all: BSP-Mobile answers. */
    public static boolean present() {
        return positions() != null;
    }

    /** The world position of a point; {@code pos} itself when it is not aboard a construct. */
    public static Vec3 world(@Nullable Level level, Vec3 pos) {
        Positions p = positions();
        if (p == null || level == null) {
            return pos;
        }
        try {
            return (Vec3) p.point.invokeExact(level, pos);
        } catch (Throwable t) {
            failed(t);
            return pos;
        }
    }

    /** The world block a block is drawn at; {@code pos} itself when it is not aboard a construct. */
    public static BlockPos world(@Nullable Level level, BlockPos pos) {
        Positions p = positions();
        if (p == null || level == null) {
            return pos;
        }
        try {
            return (BlockPos) p.block.invokeExact(level, pos);
        } catch (Throwable t) {
            failed(t);
            return pos;
        }
    }

    /** The place in the world a remembered block is drawn at, for a message or a list; {@code pos} itself when it is not aboard a construct. */
    public static GlobalPos world(MinecraftServer server, GlobalPos pos) {
        BlockPos at = world(server.getLevel(pos.dimension()), pos.pos());
        return at.equals(pos.pos()) ? pos : GlobalPos.of(pos.dimension(), at);
    }

    /** The world position of a block's centre. */
    public static Vec3 centre(@Nullable Level level, BlockPos pos) {
        return world(level, Vec3.atCenterOf(pos));
    }

    /** The world position of an entity. */
    public static Vec3 position(Entity entity) {
        return world(entity.level(), entity.position());
    }

    /** The squared distance in the world between an entity and the centre of a block in its level. */
    public static double distanceToSqr(Entity entity, BlockPos pos) {
        return position(entity).distanceToSqr(centre(entity.level(), pos));
    }

    private static void failed(Throwable t) {
        if (!failed) {
            failed = true; // once: this is asked many times a second
            BSPCore.LOGGER.error("BSP-Mobile could not say where a block aboard a construct is; its own position is used", t);
        }
    }
}
