package com.mrgregles.bsp_core.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mrgregles.bsp_core.BSPCore;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import java.util.function.Consumer;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * Builds machines out of textured boxes at render time, in model pixels (16 per block), mirroring
 * the kit used for the approved concept renders so the in-game machines match them. Materials are
 * tiles of {@code machine_atlas.png}; glow materials ignore world light.
 */
public final class MachineKit {
    /** Tile origin in atlas pixels (64 px atlas) and whether the material glows. */
    public enum Mat {
        HULL(0, 0, false), HULL2(16, 0, false), PANEL(32, 0, false), MID(48, 0, false), TRIM(0, 16, false),
        VIOLET(16, 16, true), TURQ(32, 16, true), ORANGE(48, 16, true);

        final int ox, oy;
        final boolean glow;

        Mat(int ox, int oy, boolean glow) {
            this.ox = ox;
            this.oy = oy;
            this.glow = glow;
        }
    }

    private static final ResourceLocation ATLAS = new ResourceLocation(BSPCore.MODID, "block/machine_atlas");
    /**
     * The shared buffer source. The cutout buffer is asked for again on every box: it is not one of the
     * renderer's fixed buffers, so drawing glass or an item in between closes it, and a consumer kept
     * from before would write into the wrong batch or into a buffer that is no longer open.
     */
    private final MultiBufferSource buffers;
    private final TextureAtlasSprite sprite;
    private PoseStack pose;
    private final int light;

    public MachineKit(PoseStack pose, MultiBufferSource buffers, int light) {
        this.pose = pose;
        this.light = light;
        this.buffers = buffers;
        this.sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(ATLAS);
    }

    // ------------------------------------------------------------------ still parts kept ready (StoredMeshes)

    /**
     * The still boxes asked for since {@link #still()} or {@link #part()}, as numbers: a box is its matrix (only when it differs from
     * the one before), corners, colour and light. Their fingerprint names the stored mesh, so whatever a box depends on, a change
     * makes a new mesh by itself. Two lists: a machine's own, and that of a part turning as a whole. Render thread only.
     */
    private static final class Notes {
        float[] n = new float[4096];
        int size;
        final Matrix4f matrix = new Matrix4f();

        void add(float v) {
            if (size == n.length) {
                n = java.util.Arrays.copyOf(n, size * 2);
            }
            n[size++] = v;
        }

        void start() {
            size = 0;
            matrix.zero();
        }

        long fingerprint() {
            long h = 0x9E3779B97F4A7C15L;
            for (int i = 0; i < size; i++) {
                h = (h ^ Float.floatToRawIntBits(n[i])) * 0xFF51AFD7ED558CCDL;
                h ^= h >>> 32;
            }
            return h;
        }
    }

    private static final Notes MACHINE = new Notes(), PART = new Notes();
    private static final int MATRIX = 0, BOX = 1;
    /** Where boxes are noted; null: every box is drawn at once, as with a shader pack on or outside the world. */
    @javax.annotation.Nullable
    private Notes notes;
    /** The machine's own place, and that of the turning part, as the camera sees them; {@link #pose} is then only what lies within. */
    private PoseStack place, partPlace, within;

    /**
     * From here on still boxes ({@link #box}, {@link #glow} and what is made of them) are kept ready, and only {@link #live} ones are
     * sent each frame. Returns the pose to turn and shift parts with from now on; {@link #finish} ends it.
     */
    public PoseStack still() {
        return still(false);
    }

    /** {@code glass}: the machine draws {@link #translucent} parts, so its still parts must be on screen before them. */
    public PoseStack still(boolean glass) {
        this.glass = glass;
        place = pose;
        if (StoredMeshes.usable()) {
            notes = MACHINE;
            notes.start();
            pose = new PoseStack();
        }
        return pose;
    }

    /** A part that moves as a whole, at the current pose: kept ready by itself and drawn where it is now. Returns its own pose; {@link #endPart} ends it. */
    public PoseStack part() {
        if (notes == null) {
            return pose;
        }
        partPlace = new PoseStack();
        partPlace.last().pose().set(place.last().pose()).mul(pose.last().pose());
        within = pose;
        notes = PART;
        notes.start();
        pose = new PoseStack();
        return pose;
    }

    /** Ends {@link #part} and returns the pose from before it. */
    public PoseStack endPart() {
        if (notes != null) {
            draw(notes, partPlace);
            notes = MACHINE;
            pose = within;
        }
        return pose;
    }

    /** Draws what {@link #still} kept and takes the machine's own pose off the stack it came on. */
    public void finish() {
        if (notes != null) {
            draw(notes, place);
            notes = null;
            for (Runnable g : held) {
                g.run();
            }
            held.clear();
        }
        place.popPose();
    }

    private void draw(Notes kept, PoseStack at) {
        if (kept.size > 0) {
            Consumer<MultiBufferSource> boxes = into -> replay(kept, into.getBuffer(RenderType.cutout()));
            if (glass) {
                StoredMeshes.drawByContent(kept.fingerprint(), at, boxes);
            } else {
                StoredMeshes.queueByContent(kept.fingerprint(), at, boxes);
            }
        }
    }

    private void replay(Notes kept, VertexConsumer vc) {
        Matrix4f m = new Matrix4f();
        Matrix3f nm = new Matrix3f();
        float[] n = kept.n;
        for (int i = 0; i < kept.size; ) {
            if (n[i++] == MATRIX) {
                m.set(n[i], n[i + 1], n[i + 2], n[i + 3], n[i + 4], n[i + 5], n[i + 6], n[i + 7], n[i + 8], n[i + 9], n[i + 10], n[i + 11], n[i + 12], n[i + 13], n[i + 14], n[i + 15]);
                i += 16;
            } else {
                quads(vc, m, nm, n[i], n[i + 1], n[i + 2], n[i + 3], n[i + 4], n[i + 5], Mat.values()[(int) n[i + 6]],
                        (int) n[i + 7] << 16 | (int) n[i + 8], (int) n[i + 9] << 16 | (int) n[i + 10], n[i + 11] != 0);
                i += 12;
            }
        }
    }

    private void note(float x0, float y0, float z0, float x1, float y1, float z1, Mat mat, int rgb, int lightmap, boolean flat) {
        Matrix4f m = pose.last().pose();
        if (!m.equals(notes.matrix)) {
            notes.matrix.set(m);
            notes.add(MATRIX);
            notes.add(m.m00()); notes.add(m.m01()); notes.add(m.m02()); notes.add(m.m03());
            notes.add(m.m10()); notes.add(m.m11()); notes.add(m.m12()); notes.add(m.m13());
            notes.add(m.m20()); notes.add(m.m21()); notes.add(m.m22()); notes.add(m.m23());
            notes.add(m.m30()); notes.add(m.m31()); notes.add(m.m32()); notes.add(m.m33());
        }
        notes.add(BOX);
        notes.add(x0); notes.add(y0); notes.add(z0); notes.add(x1); notes.add(y1); notes.add(z1);
        notes.add(mat.ordinal());
        // colour and light in halves: a float holds 24 bits exactly
        notes.add(rgb >>> 16); notes.add(rgb & 0xFFFF); notes.add(lightmap >>> 16); notes.add(lightmap & 0xFFFF);
        notes.add(flat ? 1 : 0);
    }

    /** The current pose as the camera sees it. */
    private Matrix4f seen() {
        return notes == null ? pose.last().pose() : new Matrix4f((notes == PART ? partPlace : place).last().pose()).mul(pose.last().pose());
    }

    private boolean live, glass;

    /** A box that moves by itself: sent every frame. */
    public void liveBox(float x0, float y0, float z0, float x1, float y1, float z1, Mat mat) {
        live = true;
        box(x0, y0, z0, x1, y1, z1, mat);
        live = false;
    }

    /** A glow that moves or pulses: sent every frame. */
    public void live(float x0, float y0, float z0, float x1, float y1, float z1, int rgb, float k) {
        live = true;
        glow(x0, y0, z0, x1, y1, z1, rgb, k);
        live = false;
    }

    /** {@link #glowWalls} that move or pulse. */
    public void liveWalls(float x0, float y0, float z0, float x1, float y1, float z1, float t, int rgb, float k) {
        live = true;
        glowWalls(x0, y0, z0, x1, y1, z1, t, rgb, k);
        live = false;
    }

    /** {@link #corners} that pulse. */
    public void liveCorners(float x0, float y0, float z0, float x1, float y1, float z1, int rgb, float k) {
        live = true;
        corners(x0, y0, z0, x1, y1, z1, rgb, k);
        live = false;
    }

    public void box(float x0, float y0, float z0, float x1, float y1, float z1, Mat mat) {
        quads(x0, y0, z0, x1, y1, z1, mat, 0xFFFFFF, mat.glow ? LightTexture.FULL_BRIGHT : light);
    }

    /** A glowing box in an arbitrary colour at a brightness of 0..1. */
    public void glow(float x0, float y0, float z0, float x1, float y1, float z1, int rgb, float k) {
        int r = Math.min(255, Math.round(((rgb >> 16) & 0xFF) * k)), g = Math.min(255, Math.round(((rgb >> 8) & 0xFF) * k)), b = Math.min(255, Math.round((rgb & 0xFF) * k));
        quads(x0, y0, z0, x1, y1, z1, Mat.VIOLET, (r << 16) | (g << 8) | b, LightTexture.FULL_BRIGHT, true);
    }

    private static final net.minecraft.resources.ResourceLocation WHITE = new net.minecraft.resources.ResourceLocation("minecraft", "textures/misc/white.png");

    /**
     * A see-through box (glass, water). Uses the beacon-beam layer, which blends but does not write
     * depth, so parts of the machine drawn after the glass still show through it.
     */
    public void translucent(MultiBufferSource buffers, float x0, float y0, float z0, float x1, float y1, float z1, int rgb, float alpha) {
        if (notes != null) { // over the still parts, which only go on screen at the end
            held.add(new Glass(buffers, seen(), new Matrix3f(pose.last().normal()), x0, y0, z0, x1, y1, z1, rgb, alpha));
        } else {
            translucent(buffers, pose.last().pose(), pose.last().normal(), x0, y0, z0, x1, y1, z1, rgb, alpha);
        }
    }

    /** A box of Wave Plasma, in its own moving texture as in the cables. A machine that draws one passes {@code true} to {@link #still(boolean)}. */
    public void plasma(MultiBufferSource buffers, float x0, float y0, float z0, float x1, float y1, float z1) {
        PoseStack at = new PoseStack();
        at.last().pose().set(seen());
        at.last().normal().set(pose.last().normal());
        Runnable draw = () -> PlasmaRender.box(PlasmaRender.buffer(buffers), at, PlasmaRender.sprite(), x0, y0, z0, x1, y1, z1, 250, 240);
        if (notes != null) {
            held.add(draw);
        } else {
            draw.run();
        }
    }

    private record Glass(MultiBufferSource buffers, Matrix4f at, Matrix3f normal, float x0, float y0, float z0, float x1, float y1, float z1, int rgb, float alpha) implements Runnable {
        @Override
        public void run() {
            translucent(buffers, at, normal, x0, y0, z0, x1, y1, z1, rgb, alpha);
        }
    }

    /** See-through parts waiting for {@link #finish}. */
    private final java.util.List<Runnable> held = new java.util.ArrayList<>(0);

    private static void translucent(MultiBufferSource buffers, Matrix4f m, Matrix3f nm, float x0, float y0, float z0, float x1, float y1, float z1, int rgb, float alpha) {
        StoredMeshes.beforeGlass();
        VertexConsumer tv = buffers.getBuffer(RenderType.beaconBeam(WHITE, true));
        int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF, a = Math.round(alpha * 255);
        glass(tv, m, nm, x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0, 0, 0, -1, r, g, b, a);
        glass(tv, m, nm, x1, y0, z1, x1, y1, z1, x0, y1, z1, x0, y0, z1, 0, 0, 1, r, g, b, a);
        glass(tv, m, nm, x0, y0, z1, x0, y1, z1, x0, y1, z0, x0, y0, z0, -1, 0, 0, r, g, b, a);
        glass(tv, m, nm, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1, 1, 0, 0, r, g, b, a);
        glass(tv, m, nm, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, 0, 1, 0, r, g, b, a);
        glass(tv, m, nm, x0, y0, z1, x0, y0, z0, x1, y0, z0, x1, y0, z1, 0, -1, 0, r, g, b, a);
    }

    /** One face of a see-through box: its four corners in order and its normal. */
    private static void glass(VertexConsumer tv, Matrix4f m, Matrix3f nm, float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz,
                              float dx, float dy, float dz, float nx, float ny, float nz, int r, int g, int b, int a) {
        tv.vertex(m, ax, ay, az).color(r, g, b, a).uv(0.5f, 0.5f).uv2(LightTexture.FULL_BRIGHT).normal(nm, nx, ny, nz).endVertex();
        tv.vertex(m, bx, by, bz).color(r, g, b, a).uv(0.5f, 0.5f).uv2(LightTexture.FULL_BRIGHT).normal(nm, nx, ny, nz).endVertex();
        tv.vertex(m, cx, cy, cz).color(r, g, b, a).uv(0.5f, 0.5f).uv2(LightTexture.FULL_BRIGHT).normal(nm, nx, ny, nz).endVertex();
        tv.vertex(m, dx, dy, dz).color(r, g, b, a).uv(0.5f, 0.5f).uv2(LightTexture.FULL_BRIGHT).normal(nm, nx, ny, nz).endVertex();
    }

    public void walls(float x0, float y0, float z0, float x1, float y1, float z1, float t, Mat mat) {
        box(x0, y0, z0, x1, y1, z0 + t, mat);
        box(x0, y0, z1 - t, x1, y1, z1, mat);
        box(x0, y0, z0 + t, x0 + t, y1, z1 - t, mat);
        box(x1 - t, y0, z0 + t, x1, y1, z1 - t, mat);
    }

    public void glowWalls(float x0, float y0, float z0, float x1, float y1, float z1, float t, int rgb, float k) {
        glow(x0, y0, z0, x1, y1, z0 + t, rgb, k);
        glow(x0, y0, z1 - t, x1, y1, z1, rgb, k);
        glow(x0, y0, z0 + t, x0 + t, y1, z1 - t, rgb, k);
        glow(x1 - t, y0, z0 + t, x1, y1, z1 - t, rgb, k);
    }

    /** Raised plates on the four sides of a box, to break up flat faces. */
    public void plates(float x0, float y0, float z0, float x1, float y1, float z1, float inset, Mat mat) {
        float e = 0.45f;
        box(x0 + inset, y0 + inset, z0 - e, x1 - inset, y1 - inset, z0, mat);
        box(x0 + inset, y0 + inset, z1, x1 - inset, y1 - inset, z1 + e, mat);
        box(x0 - e, y0 + inset, z0 + inset, x0, y1 - inset, z1 - inset, mat);
        box(x1, y0 + inset, z0 + inset, x1 + e, y1 - inset, z1 - inset, mat);
    }

    /** Glowing strips on the four vertical corners of a box. */
    public void corners(float x0, float y0, float z0, float x1, float y1, float z1, int rgb, float k) {
        float e = 0.35f, w = 0.9f;
        float[][] at = {{x0 - e, z0 - e}, {x1 - w + e, z0 - e}, {x0 - e, z1 - w + e}, {x1 - w + e, z1 - w + e}};
        for (float[] c : at) {
            glow(c[0], y0, c[1], c[0] + w, y1, c[1] + w, rgb, k);
        }
    }

    private void quads(float x0, float y0, float z0, float x1, float y1, float z1, Mat mat, int rgb, int lightmap) {
        quads(x0, y0, z0, x1, y1, z1, mat, rgb, lightmap, false);
    }

    /**
     * The six faces of a box, each wearing a window of its tile as big as the face (in pixels, 1 to 16), or for a glow ({@code flat})
     * a single texel. Built without any arrays: a machine draws a few hundred of these every frame.
     */
    private void quads(float x0, float y0, float z0, float x1, float y1, float z1, Mat mat, int rgb, int lightmap, boolean flat) {
        if (notes != null && !live) {
            note(x0, y0, z0, x1, y1, z1, mat, rgb, lightmap, flat);
            return;
        }
        quads(buffers.getBuffer(RenderType.cutout()), seen(), pose.last().normal(), x0, y0, z0, x1, y1, z1, mat, rgb, lightmap, flat);
    }

    private void quads(VertexConsumer vc, Matrix4f m, Matrix3f nm, float x0, float y0, float z0, float x1, float y1, float z1, Mat mat, int rgb, int lightmap, boolean flat) {
        int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
        float w = x1 - x0, h = y1 - y0, d = z1 - z0;
        face(vc, m, nm, x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0, 0, 0, -1, w, h, mat, r, g, b, lightmap, flat);
        face(vc, m, nm, x1, y0, z1, x1, y1, z1, x0, y1, z1, x0, y0, z1, 0, 0, 1, w, h, mat, r, g, b, lightmap, flat);
        face(vc, m, nm, x0, y0, z1, x0, y1, z1, x0, y1, z0, x0, y0, z0, -1, 0, 0, d, h, mat, r, g, b, lightmap, flat);
        face(vc, m, nm, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1, 1, 0, 0, d, h, mat, r, g, b, lightmap, flat);
        face(vc, m, nm, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, 0, 1, 0, w, d, mat, r, g, b, lightmap, flat);
        face(vc, m, nm, x0, y0, z1, x0, y0, z0, x1, y0, z0, x1, y0, z1, 0, -1, 0, w, d, mat, r, g, b, lightmap, flat);
    }

    /** One face: its four corners in order, its normal, and its size in pixels for the texture window. */
    private void face(VertexConsumer vc, Matrix4f m, Matrix3f nm, float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz,
                      float dx, float dy, float dz, float nx, float ny, float nz, float sizeU, float sizeV, Mat mat, int r, int g, int b, int light, boolean flat) {
        float off = flat ? 7 : 0;
        float fw = flat ? 1 : Math.min(16f, Math.max(1f, sizeU)), fh = flat ? 1 : Math.min(16f, Math.max(1f, sizeV));
        float u0 = sprite.getU((mat.ox + off) / 4f), u1 = sprite.getU((mat.ox + off + fw) / 4f);
        float v0 = sprite.getV((mat.oy + off) / 4f), v1 = sprite.getV((mat.oy + off + fh) / 4f);
        vc.vertex(m, ax, ay, az).color(r, g, b, 255).uv(u0, v1).uv2(light).normal(nm, nx, ny, nz).endVertex();
        vc.vertex(m, bx, by, bz).color(r, g, b, 255).uv(u0, v0).uv2(light).normal(nm, nx, ny, nz).endVertex();
        vc.vertex(m, cx, cy, cz).color(r, g, b, 255).uv(u1, v0).uv2(light).normal(nm, nx, ny, nz).endVertex();
        vc.vertex(m, dx, dy, dz).color(r, g, b, 255).uv(u1, v1).uv2(light).normal(nm, nx, ny, nz).endVertex();
    }
}
