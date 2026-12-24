package com.mrgregles.bsp_core.client;

import com.mrgregles.bsp_core.BSPClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fml.ModList;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/**
 * How much of a machine to draw. Near the player ({@link BSPClientConfig#machineDetailDistance}, 24 blocks unless changed) a
 * machine is drawn in full; further off only its outside, without the small moving parts inside that nobody can make out from
 * there. A shader pack (Oculus, in the pack) draws every block entity a second time from the sun for its shadows: that pass gets the
 * outside only too, wherever the machine is, since a shadow shows no workings.
 */
public final class Detail {
    private Detail() {}

    /** Oculus's {@code IrisApi.getInstance().isRenderingShadowPass()}, or null without Oculus. */
    private static final Object IRIS;
    private static final MethodHandle SHADOW_PASS;

    static {
        Object iris = null;
        MethodHandle shadow = null;
        if (ModList.get() != null && ModList.get().isLoaded("oculus")) {
            try {
                Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                MethodHandles.Lookup l = MethodHandles.publicLookup();
                iris = l.findStatic(api, "getInstance", MethodType.methodType(api)).invoke();
                shadow = l.findVirtual(api, "isRenderingShadowPass", MethodType.methodType(boolean.class)).asType(MethodType.methodType(boolean.class, Object.class));
            } catch (Throwable t) {
                iris = null;
                shadow = null;
            }
        }
        IRIS = iris;
        SHADOW_PASS = shadow;
    }

    /** Whether a shader pack is drawing its shadow pass right now. */
    public static boolean shadowPass() {
        if (SHADOW_PASS == null) {
            return false;
        }
        try {
            return (boolean) SHADOW_PASS.invokeExact(IRIS);
        } catch (Throwable t) {
            return false;
        }
    }

    /** Whether to draw {@code be} in full: not in a shadow pass, and the camera within the detail distance of its render box. */
    public static boolean full(BlockEntity be) {
        if (shadowPass()) {
            return false;
        }
        Vec3 c = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        AABB b = be.getRenderBoundingBox();
        double dx = Math.max(0, Math.max(b.minX - c.x, c.x - b.maxX)), dy = Math.max(0, Math.max(b.minY - c.y, c.y - b.maxY)), dz = Math.max(0, Math.max(b.minZ - c.z, c.z - b.maxZ));
        int d = BSPClientConfig.machineDetailDistance();
        return dx * dx + dy * dy + dz * dz < (double) d * d;
    }
}
