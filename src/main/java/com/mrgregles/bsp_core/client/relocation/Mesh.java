package com.mrgregles.bsp_core.client.relocation;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.client.StoredMeshes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * A moving or lit piece of a Base Teleporter block (RL-13b2), built once with {@link Geo} and drawn by a renderer each frame under its
 * pose: solid parts lit by the world (entity cutout), glowing ones full bright through the opaque beacon beam type (it writes depth), glass,
 * plasma and holograms through the see-through beacon beam type. Coordinates are pixels.
 *
 * <p>Each piece moves as a whole, so in the world it is kept on the graphics card ({@link StoredMeshes#queuePiece}) and only its place
 * is sent. Under a shader pack, and outside the world's block entity pass, its faces are sent each frame.
 */
public final class Mesh {
    private record Q(float[][] p, float[][] uv, Vector3f n, Geo.Tex tex) {}

    private static final RenderType SOLID = RenderType.entityCutout(InventoryMenu.BLOCK_ATLAS), GLOW = RenderType.beaconBeam(InventoryMenu.BLOCK_ATLAS, false),
            SEE = RenderType.beaconBeam(InventoryMenu.BLOCK_ATLAS, true);
    private static final Map<String, ResourceLocation> NAMES = new java.util.concurrent.ConcurrentHashMap<>();

    private final List<Q> solid = new ArrayList<>(), glow = new ArrayList<>(), see = new ArrayList<>();
    /** Its textures from outside the machine's own set, some of which are animated. */
    private final java.util.Set<String> animated = new java.util.HashSet<>();
    private boolean changing;

    /** Like {@link #of}, for a see-through shape with too many forms to keep each one on the graphics card (a reservoir's plasma). */
    public static Mesh changing(Consumer<Geo> build) {
        Mesh m = of(build);
        m.changing = true;
        return m;
    }

    public static Mesh of(Consumer<Geo> build) {
        Mesh m = new Mesh();
        Geo g = new Geo((p, uv, n, tex) -> {
            Q q = new Q(p, uv, new Vector3f(n), tex);
            (tex.glass() ? m.see : tex.glow() ? m.glow : m.solid).add(q);
            if (tex.texture().contains(":")) {
                m.animated.add(tex.texture());
            }
        });
        build.accept(g);
        return m;
    }

    /**
     * The sprite named {@code name}, looked up in the atlas each draw: the atlas object outlives a resource reload while its sprites
     * do not (RL-16 U7), so no sprite is kept. The names are kept, which is what costs.
     */
    static TextureAtlasSprite sprite(TextureAtlas atlas, String name) {
        return atlas.getSprite(NAMES.computeIfAbsent(name, n -> n.contains(":") ? new ResourceLocation(n) : new ResourceLocation(BSPCore.MODID, "block/relocation/" + n)));
    }

    /** A piece as drawn close by, and a lighter form of the same shape for afar and for a shader pack's shadows ({@link com.mrgregles.bsp_core.client.Detail}). */
    public record Pair(Mesh near, Mesh far) {
        /** {@code build} is told whether to make the far form. */
        public static Pair of(java.util.function.BiConsumer<Geo, Boolean> build) {
            return new Pair(Mesh.of(g -> build.accept(g, false)), Mesh.of(g -> build.accept(g, true)));
        }

        public Mesh at(boolean full) {
            return full ? near : far;
        }
    }

    private static final Matrix4f STILL = new Matrix4f();
    private static final Matrix3f STILL_NORMAL = new Matrix3f();
    private static final int FULL_LIGHT = 0xF000F0, SEE_ALPHA = 150;

    /** Draws it, see-through parts at {@code alpha} times their own strength (nothing at 0 or less). */
    public void draw(PoseStack pose, MultiBufferSource buffers, int light, float alpha) {
        if (!StoredMeshes.usable()) {
            Matrix4f m = pose.last().pose();
            Matrix3f nm = pose.last().normal();
            put(buffers, SOLID, solid, m, nm, 255, light);
            put(buffers, GLOW, glow, m, nm, 255, FULL_LIGHT);
            if (StoredMeshes.inWorldPass()) {
                seeLast(pose, alpha);
            } else {
                put(buffers, SEE, see, m, nm, seeAlpha(alpha), FULL_LIGHT);
            }
            return;
        }
        if (!animated.isEmpty()) {
            // Embeddium stops the animation of a texture nobody asks for in a frame, and a kept mesh does not ask by itself
            TextureAtlas atlas = Minecraft.getInstance().getModelManager().getAtlas(InventoryMenu.BLOCK_ATLAS);
            animated.forEach(name -> sprite(atlas, name));
        }
        if (changing) {
            seeLast(pose, alpha);
            return;
        }
        if (!solid.isEmpty()) {
            StoredMeshes.queuePiece(this, SOLID, false, light, pose, 1, b -> put(b, SOLID, solid, STILL, STILL_NORMAL, 255, light));
        }
        if (!glow.isEmpty()) {
            StoredMeshes.queuePiece(this, GLOW, false, FULL_LIGHT, pose, 1, b -> put(b, GLOW, glow, STILL, STILL_NORMAL, 255, FULL_LIGHT));
        }
        if (!see.isEmpty() && alpha > 0) {
            StoredMeshes.queuePiece(this, SEE, true, FULL_LIGHT, pose, Math.min(alpha, 255f / SEE_ALPHA), b -> put(b, SEE, see, STILL, STILL_NORMAL, SEE_ALPHA, FULL_LIGHT));
        }
    }

    /** The see-through faces, after everything solid. */
    private void seeLast(PoseStack pose, float alpha) {
        if (!see.isEmpty() && alpha > 0) {
            Matrix4f m = new Matrix4f(pose.last().pose());
            Matrix3f nm = new Matrix3f(pose.last().normal());
            StoredMeshes.last(SEE, b -> put(b, SEE, see, m, nm, seeAlpha(alpha), FULL_LIGHT));
        }
    }

    public void draw(PoseStack pose, MultiBufferSource buffers, int light) {
        draw(pose, buffers, light, 1);
    }

    private static int seeAlpha(float alpha) {
        return Math.max(0, Math.min(255, Math.round(SEE_ALPHA * alpha)));
    }

    private static void put(MultiBufferSource buffers, RenderType layer, List<Q> quads, Matrix4f m, Matrix3f nm, int alpha, int light) {
        if (quads.isEmpty() || alpha <= 0) {
            return;
        }
        VertexConsumer vc = buffers.getBuffer(layer);
        TextureAtlas atlas = Minecraft.getInstance().getModelManager().getAtlas(InventoryMenu.BLOCK_ATLAS);
        String name = null;
        TextureAtlasSprite s = null;
        for (Q q : quads) {
            if (!q.tex.texture().equals(name)) { // looked up once for a run of faces, not for each face
                name = q.tex.texture();
                s = sprite(atlas, name);
            }
            int rgb = q.tex.tint(), r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
            for (int i = 0; i < 4; i++) {
                float[] p = q.p[i];
                vc.vertex(m, p[0] / 16f, p[1] / 16f, p[2] / 16f).color(r, g, b, alpha).uv(s.getU(clamp(q.uv[i][0])), s.getV(clamp(q.uv[i][1])));
                if (layer == SOLID) {
                    vc.overlayCoords(OverlayTexture.NO_OVERLAY);
                }
                vc.uv2(light).normal(nm, q.n.x, q.n.y, q.n.z).endVertex();
            }
        }
    }

    private static float clamp(float v) {
        return Math.max(0, Math.min(16, v));
    }
}
