package com.mrgregles.bsp_core.client.relocation;

import com.mrgregles.bsp_core.client.relocation.Geo.Tex;

import static com.mrgregles.bsp_core.client.relocation.PartShapes.*;

/**
 * The moving and lit pieces of the Base Teleporter (RL-13b2), each built round its own pivot (pixels), from the approved mock-up. The
 * renderers turn them each frame ({@code client/relocation/*Renderer}); item icons draw them still in place ({@link PartShapes}).
 */
public final class MovingParts {
    /** The core's void: Wave Plasma's moving skin in violet, full bright. */
    static final Tex VOID = new Tex("bsp_core:block/plasma_still", 0x7A4FD8, true, false);
    /** The energy cell's core: the moving skin in red-orange, full bright. */
    static final Tex ENERGY = new Tex("bsp_core:block/plasma_still", 0xFF7A3A, true, false);
    /** Wave Plasma itself, see-through and full bright. */
    static final Tex PLASMA = new Tex("bsp_core:block/plasma_still", 0xFFFFFF, true, true);
    static final Tex HALO = new Tex("glass", 0xB58CFF, true, true), HOLO = new Tex("glass", 0x19D3B0, true, true);

    private MovingParts() {}

    /** One of the core's three geared rings (0 outer to 2 inner), standing in the x-y plane round (0, 0, 0). */
    public static void coreRing(Geo g, int i) {
        float r = 5.6f - i * 1.2f;
        g.ring('z', 0, 0, 0, r, .55f, 32, i == 1 ? IRON : STEEL);
        for (int k = 0; k < 20; k++) {
            double a = k / 20.0 * Math.PI * 2;
            g.push().translate((float) Math.cos(a) * (r + .6f), (float) Math.sin(a) * (r + .6f), 0).rotate((float) a, 0, 0, 1);
            g.box(-.25f, -.25f, -.65f, .25f, .25f, .65f, STEEL);
            g.pop();
        }
        for (int s : new int[]{-1, 1}) {
            g.cylAlong('x', s * r, 0, 0, .5f, 1.4f, 8, COPPER);
        }
    }

    /** A ring of the core from afar: its hoop alone, in fewer pieces. */
    public static void coreRingFar(Geo g, int i) {
        g.ring('z', 0, 0, 0, 5.6f - i * 1.2f, .55f, 14, i == 1 ? IRON : STEEL);
    }

    public static void coreOrb(Geo g, boolean far) {
        g.sphere(0, 0, 0, 2.8f, far ? 6 : 10, far ? 10 : 16, VOID);
    }

    public static void coreHalo(Geo g, boolean far) {
        g.sphere(0, 0, 0, 3.4f, far ? 6 : 8, far ? 10 : 14, HALO);
    }

    /** The cell's energy core: a turning octahedron (its rings are {@link #cellRing}). */
    public static void cellCore(Geo g) {
        g.octa(0, 0, 0, 3.2f, 1, ENERGY);
    }

    public static void cellRing(Geo g, boolean red, boolean far) {
        g.ring('y', 0, 0, 0, 4.4f, .3f, far ? 12 : 24, red ? RED : ORANGE);
    }

    /** The anchor's gyro: a heavy disc with weights round its rim, half glowing. */
    public static void gyro(Geo g, boolean far) {
        int seg = far ? 14 : 32;
        g.cyl(0, -.8f, 0, 5.4f, 1.6f, seg, IRON);
        g.cyl(0, -.9f, 0, 4.2f, 1.8f, seg, MID);
        for (int i = 0; i < 8; i++) {
            double a = i / 8.0 * Math.PI * 2;
            float x = (float) Math.cos(a) * 4.9f, z = (float) Math.sin(a) * 4.9f;
            g.box(x - .7f, -1.2f, z - .7f, x + .7f, 1.2f, z + .7f, i % 2 == 1 ? TQ : HULL);
        }
    }

    /** A see-through bright band over one of the coil's rings: its alpha makes the pulse. */
    public static void coilPulse(Geo g, boolean far) {
        g.ring('y', 0, 0, 0, 5.2f, .8f, far ? 14 : 28, new Tex("glow", 0xE6D2FF, true, true));
    }

    /** A see-through bright band over the one on an input port's pipe, in the frame of {@link PartShapes#toFace}: its alpha makes the pulse. */
    public static void portPulse(Geo g, net.minecraft.core.Direction side, boolean energy, boolean far) {
        g.push();
        PartShapes.toFace(g, side);
        g.ring('z', 0, 0, -2.4f, 1.9f, .5f, far ? 8 : 16, new Tex("glow", energy ? 0xFFD0A8 : 0xC8EAFF, true, true));
        g.pop();
    }

    /** The pylon's floating cap: a stretched crystal and a gold ring. */
    public static void pylonCap(Geo g, boolean far) {
        g.octa(0, 0, 0, 2, 1.6f, TQ);
        g.ring('y', 0, 0, 0, 2.8f, .35f, far ? 10 : 20, GOLD);
    }

    public static void pylonBeam(Geo g) {
        g.cyl(0, 0, 0, .5f, 12, 10, new Tex("glow", 0x19D3B0, true, true));
    }

    /** The landing pad's hologram: a see-through cube with bright edges and an arrow pointing down, {@code s} pixels a side. */
    public static void hologram(Geo g, float s) {
        float h = s / 2;
        g.box(-h, -h, -h, h, h, h, HOLO);
        float e = .15f;
        for (int i = 0; i < 4; i++) {
            float a = (i & 1) == 0 ? -h : h, b = (i & 2) == 0 ? -h : h;
            g.box(a - e, -h, b - e, a + e, h, b + e, TQ);
            g.box(-h, a - e, b - e, h, a + e, b + e, TQ);
            g.box(a - e, b - e, -h, a + e, b + e, h, TQ);
        }
        g.push().rotate((float) Math.PI, 1, 0, 0);
        g.cone(0, -s / 4.4f, 0, s / 4, 0, s / 2.2f, 4, TQ, 0);
        g.pop();
    }

    /**
     * A glass chip standing in the bay (centre of its foot at the origin): the chip's own picture on both faces, see-through and faintly
     * glowing, a gold contact edge at the foot.
     */
    public static void chip(Geo g, String item) {
        Tex face = new Tex(item, 0xFFFFFF, true, true), edge = new Tex("glass", 0x9FE6D8, true, true);
        float w = 1.8f, y0 = 0, y1 = 5, d = .2f;
        float[] a = {-w, y0, -d}, b = {w, y0, -d}, c = {w, y1, -d}, e = {-w, y1, -d};
        float[] a2 = {-w, y0, d}, b2 = {w, y0, d}, c2 = {w, y1, d}, e2 = {-w, y1, d};
        float[][] uv = {{16, 16}, {0, 16}, {0, 0}, {16, 0}};
        g.quad(b, a, e, c, uv, face); // north face
        g.quad(a2, b2, c2, e2, new float[][]{{0, 16}, {16, 16}, {16, 0}, {0, 0}}, face); // south face
        g.face(a, a2, e2, e, edge);
        g.face(b2, b, c, c2, edge);
        g.face(e, e2, c2, c, edge);
        g.box(-1.9f, -.25f, -.28f, 1.9f, .25f, .28f, GOLD);
    }
}
