package com.mrgregles.bsp_core.client.relocation;

import com.mrgregles.bsp_core.client.relocation.Geo.Tex;
import com.mrgregles.bsp_core.relocation.machine.PartJoins;
import net.minecraft.core.Direction;

import java.util.ArrayList;
import java.util.List;

/**
 * The still parts of each Base Teleporter block (RL-13b1), ported from the approved mock-up ({@code tools/preview/relocation_round1c.html}):
 * the shared casing ({@link #skin}) drawn only on sides with nothing machine-like next to them, and each part's own body. What moves or
 * lights by state (the core's rings and void orb, the cell's energy core, the gyro, the pylon's cap, the pad's hologram, the bay's chips,
 * the trigger's lit channels, the reservoir's plasma) is drawn by renderers (RL-13b2). Coordinates are pixels; a model is built facing
 * north and turned.
 */
public final class PartShapes {
    // the mock-up's colours, a touch lighter to make up for the world's lighting
    static final Tex HULL = Tex.of("panel").tint(0x353B49), HULL2 = Tex.of("panel").tint(0x434A5B), PLATE = Tex.of("panel").tint(0x58627A),
            DARK = Tex.of("panel").tint(0x17191F), MID = Tex.of("brushed").tint(0x6C7486), TRIM = Tex.of("brushed").tint(0xA4AAB6),
            STEEL = Tex.of("brushed").tint(0x8C95A6), IRON = Tex.of("brushed").tint(0xC4C9D2), COPPER = Tex.of("brushed").tint(0xC87A3C),
            GOLD = Tex.of("brushed").tint(0xFFD23A), CERAMIC = Tex.of("brushed").tint(0xE8E2D0), STONE = Tex.of("panel").tint(0x7A7A7A),
            STONE2 = Tex.of("panel").tint(0x8A8A8A), RS_OFF = Tex.of("panel").tint(0x6A1A14), LED_OFF = Tex.of("panel").tint(0x1A4A41);
    static final Tex TQ = Tex.glow(0x19D3B0), VIO = Tex.glow(0xB58CFF), ION = Tex.glow(0x4FB8FF), ORANGE = Tex.glow(0xF9801D),
            RED = Tex.glow(0xFF3B2F), RS = Tex.glow(0xFF2A1A), GLASS = Tex.glass(0x9FC5D8);

    private PartShapes() {}

    /** The sides in the model's frame: a model built facing north and turned {@code q} quarters clockwise sees world side d.rot(q). */
    public record Joins(int bits, int q, int extra, boolean item) {
        public Joins(int bits, int q) {
            this(bits, q, 0, false);
        }

        int code(Direction model) {
            Direction world = model;
            if (model.getAxis().isHorizontal()) {
                for (int i = 0; i < q; i++) {
                    world = world.getClockWise();
                }
            }
            return PartJoins.side(bits, world);
        }

        boolean n(Direction d) {
            return code(d) != PartJoins.NONE;
        }

        boolean same(Direction d) {
            return code(d) == PartJoins.SAME;
        }
    }

    static final Direction N = Direction.NORTH, S = Direction.SOUTH, W = Direction.WEST, E = Direction.EAST, U = Direction.UP, D = Direction.DOWN;

    static void bolt(Geo g, float x, float y, float z, char axis) {
        if (axis == 'y') {
            g.cone(x, y - .15f, z, .32f, .32f, .3f, 6, IRON, 0);
        } else {
            g.cylAlong(axis, x, y, z, .32f, .3f, 6, IRON);
        }
    }

    /** The shared casing: a plinth and a turquoise line at the foot, a cornice at the top, posts on outer corners, rim plates on top. */
    static void skin(Geo g, Joins n, float h) {
        record Side(Direction d, float[] f, float[] t) {}
        List<Side> sides = List.of(new Side(N, new float[]{0, 0, -.2f}, new float[]{16, 0, 1.6f}), new Side(S, new float[]{0, 0, 14.4f}, new float[]{16, 0, 16.2f}),
                new Side(W, new float[]{-.2f, 0, 0}, new float[]{1.6f, 0, 16}), new Side(E, new float[]{14.4f, 0, 0}, new float[]{16.2f, 0, 16}));
        for (Side s : sides) {
            if (n.n(s.d)) {
                continue;
            }
            float[] a = s.f.clone(), b = s.t.clone();
            if (!n.n(D)) {
                a[1] = 0;
                b[1] = 2.2f;
                g.box(a, b, HULL);
                float[] l = a.clone(), m = b.clone();
                l[1] = 2.2f;
                m[1] = 2.6f;
                switch (s.d) {
                    case NORTH -> { l[2] -= .15f; m[2] = l[2] + .5f; }
                    case SOUTH -> { m[2] += .15f; l[2] = m[2] - .5f; }
                    case WEST -> { l[0] -= .15f; m[0] = l[0] + .5f; }
                    default -> { m[0] += .15f; l[0] = m[0] - .5f; }
                }
                g.box(l, m, TQ);
            }
            if (!n.n(U)) {
                a[1] = h - 2.2f;
                b[1] = h;
                g.box(a, b, HULL);
            }
        }
        float[][] posts = {{0, 0}, {14.2f, 0}, {0, 14.2f}, {14.2f, 14.2f}};
        Direction[][] pd = {{W, N}, {E, N}, {W, S}, {E, S}};
        for (int i = 0; i < 4; i++) {
            if (n.n(pd[i][0]) || n.n(pd[i][1])) {
                continue;
            }
            float x = posts[i][0], z = posts[i][1];
            g.box(x - .1f, 0, z - .1f, x + 1.9f, h, z + 1.9f, HULL2);
            for (float y = 4; y < h - 2; y += 4) {
                bolt(g, x + .9f, y, z < 8 ? -.25f : 16.25f, 'z');
            }
        }
        if (!n.n(U)) {
            if (!n.n(N)) g.box(1.6f, h - .6f, 1.6f, 14.4f, h, 2.6f, PLATE);
            if (!n.n(S)) g.box(1.6f, h - .6f, 13.4f, 14.4f, h, 14.4f, PLATE);
            if (!n.n(W)) g.box(1.6f, h - .6f, 1.6f, 2.6f, h, 14.4f, PLATE);
            if (!n.n(E)) g.box(13.4f, h - .6f, 1.6f, 14.4f, h, 14.4f, PLATE);
        }
    }

    // ------------------------------------------------------------------ the parts

    /** The Containment Engine (core A, without the cogs), 1 wide and 2 high, its front (the monitor) to the north. */
    public static void core(Geo g, Joins n) {
        skin(g, n, 32);
        g.box(1.6f, 2.2f, 1.6f, 14.4f, 3.4f, 14.4f, PLATE);
        for (float[] c : new float[][]{{2.8f, 2.8f}, {13.2f, 2.8f}, {2.8f, 13.2f}, {13.2f, 13.2f}}) { // struts holding up the chamber floor
            g.cyl(c[0], 3.4f, c[1], .5f, 7, 8, STEEL);
            g.cyl(c[0], 3.4f, c[1], 1, .8f, 8, HULL2);
            g.box(c[0] - 1.2f, 9.8f, c[1] - 1.2f, c[0] + 1.2f, 11.4f, c[1] + 1.2f, HULL2);
        }
        g.box(1.6f, 12.6f, 1.6f, 14.4f, 15, 14.4f, HULL2);
        for (int i = 0; i < 12; i++) {
            g.box(2.5f + i * .95f, 13, 1.3f, 3 + i * .95f, 14.6f, 1.6f, DARK);
        }
        for (float[] c : new float[][]{{2.4f, 2.4f}, {13.6f, 2.4f}, {2.4f, 13.6f}, {13.6f, 13.6f}}) { // pillars with piston bands
            g.cyl(c[0], 15, c[1], 1, 14, 8, HULL2);
            g.cyl(c[0], 18, c[1], 1.2f, 1.6f, 8, STEEL);
            g.cyl(c[0], 25, c[1], 1.2f, 1.6f, 8, STEEL);
        }
        g.cyl(8, 15, 8, 4.6f, 13, 28, GLASS); // the containment glass; the void orb inside is the renderer's
        for (float y : new float[]{16, 21.5f, 27}) {
            g.ring('y', 8, y, 8, 4.75f, .45f, 28, STEEL);
        }
        g.box(1.6f, 28, 1.6f, 14.4f, 29.4f, 14.4f, HULL2);
        g.cone(8, 29.4f, 8, 3, 1.4f, 2, 8, STEEL, 0);
        for (int i = 0; i < 6; i++) {
            g.box(4 + i * 1.6f, 29.4f, 4, 4.8f + i * 1.6f, 30.8f, 12, PLATE);
        }
        g.cyl(8, 31.2f, 8, 1, .6f, 12, VIO);
        for (float s : new float[]{2.4f, 13.6f}) {
            g.tube(new float[]{s, 14, 1.3f}, new float[]{s, 28, 1.4f}, .35f, 8, COPPER);
        }
        // the monitor on its stalk: the public screen is drawn on its face (RelocationCoreRenderer)
        g.box(3, 6.9f, -1, 13, 12.1f, 0, HULL2);
        g.box(3.6f, 7.4f, -1.15f, 12.4f, 11.6f, -1, DARK);
        g.tube(new float[]{8, 6.2f, 1.2f}, new float[]{8, 7.2f, -.1f}, .4f, 8, STEEL);
        if (n.item()) { // in the world these turn (RelocationCoreRenderer)
            for (int i = 0; i < 3; i++) {
                g.push().translate(8, 7, 8).rotate((float) (i * Math.PI / 3), 0, 1, 0);
                MovingParts.coreRing(g, i);
                g.pop();
            }
            g.push().translate(8, 21.5f, 8);
            MovingParts.coreOrb(g, false);
            g.pop();
        }
    }

    /** Core Cube (cell A): glass on the outer sides onto the energy core, port rings, struts; joined cells link through energy bridges. */
    public static void cell(Geo g, Joins n) {
        skin(g, n, 16);
        if (!n.n(N)) g.box(2, 2.6f, 1.4f, 14, 13.8f, 1.8f, GLASS);
        if (!n.n(S)) g.box(2, 2.6f, 14.2f, 14, 13.8f, 14.6f, GLASS);
        if (!n.n(W)) g.box(1.4f, 2.6f, 2, 1.8f, 13.8f, 14, GLASS);
        if (!n.n(E)) g.box(14.2f, 2.6f, 2, 14.6f, 13.8f, 14, GLASS);
        if (!n.n(W)) {
            g.ring('x', 1.2f, 8, 8, 2, .45f, 16, ION);
            g.cylAlong('x', 1.2f, 8, 8, 1.5f, .4f, 12, DARK);
        }
        if (!n.n(E)) {
            g.ring('x', 14.8f, 8, 8, 2, .45f, 16, ORANGE);
            g.cylAlong('x', 14.8f, 8, 8, 1.5f, .4f, 12, DARK);
        }
        for (float[] c : new float[][]{{3, 3}, {13, 3}, {3, 13}, {13, 13}}) {
            g.cyl(c[0], 2.6f, c[1], .7f, 11.2f, 8, STEEL);
        }
        for (Direction d : Direction.values()) {
            if (n.same(d)) {
                g.tube(new float[]{8, 8, 8}, new float[]{8 + d.getStepX() * 8, 8 + d.getStepY() * 8, 8 + d.getStepZ() * 8}, .9f, 8, RED);
            }
        }
        if (!n.n(U)) {
            for (int i = 0; i < 4; i++) {
                g.box(3.5f + i * 2.4f, 15.4f, 4, 4.7f + i * 2.4f, 16.2f, 12, STEEL);
            }
        }
        if (n.item()) {
            g.push().translate(8, 8, 8);
            MovingParts.cellCore(g);
            MovingParts.cellRing(g, true, false);
            g.pop();
        }
    }

    /** Hex Plated (reservoir C): a true honeycomb of raised hexagons on the outer sides, a column of glass portholes onto the plasma. */
    public static void reservoir(Geo g, Joins n) {
        skin(g, n, 16);
        final float w = 2, r = (float) (w / Math.sqrt(3)), v = 16f / 9;
        for (Direction face : new Direction[]{N, S, W, E}) {
            if (n.n(face)) {
                continue;
            }
            boolean zFace = face.getAxis() == Direction.Axis.Z;
            // the open extent along the face, in world terms, then into the face's own left-to-right frame
            float lo = n.n(zFace ? W : N) ? 0 : 2.2f, hi = n.n(zFace ? E : S) ? 16 : 13.8f;
            boolean mirrored = face == N || face == E; // the face frame runs against the world axis
            float flo = mirrored ? 16 - hi : lo, fhi = mirrored ? 16 - lo : hi;
            g.push();
            g.orientToFace(face);
            float vlo = n.same(D) ? 0 : 2.6f, vhi = n.same(U) ? 16 : 13.4f; // joined tanks carry the window and the honeycomb on
            g.box(flo, vlo, -1.65f, fhi, vhi, -1.35f, GLASS);
            g.pop();
            for (int row = 0; row < 9; row++) {
                float y = (row + .5f) * v;
                if (y < (n.same(D) ? 0 : 4) || y > (n.same(U) ? 16 : 12)) {
                    continue;
                }
                for (int c = 0; c < 9; c++) {
                    float u = (row % 2 == 1 ? 0 : w / 2) + c * w;
                    if (u < flo + .6f || u > fhi - .6f) {
                        continue;
                    }
                    if (Math.abs(u - 8) <= 1.01f) {
                        g.push();
                        g.orientToFace(face);
                        g.ring('z', u, y, -1.15f, r * .82f, .16f, 6, STEEL);
                        g.pop();
                        continue;
                    }
                    g.hexStud(face, u, y, r * .9f, .9f, -1.4f, (row * 3 + c) % 4 != 0 ? PLATE : HULL2);
                    g.hexStud(face, u, y, r * .55f, .25f, -.5f, TRIM);
                }
            }
        }
        if (!n.n(U) && !n.same(E) && !n.same(S)) {
            g.ring('y', 8, 16.2f, 8, 2.4f, .5f, 20, TQ);
        }
    }

    /** The sides an input port has a flange on when nothing machine-like is there (up has the dial instead). */
    static final Direction[] PORT_SIDES = {N, S, W, E, D};
    private static final int[] PORT_COLOURS = {0x4A5160, 0xFF7A2A, 0x4FB8FF};
    /** Energy is a plain glow: the plasma skin is blue, and tinted orange it turns olive. */
    private static final Tex[] PORT_FILLS = {null, Tex.glow(0xFF7A2A), new Tex(MovingParts.PLASMA.texture(), 0xFFFFFF, true, false)};

    /** Moves the frame to the middle of a face, x to the right and y up as seen from outside, z out of it, 0 at the block's edge. */
    static void toFace(Geo g, Direction face) {
        switch (face) {
            case UP -> g.translate(8, 16, 8).rotate((float) (-Math.PI / 2), 1, 0, 0);
            case DOWN -> g.translate(8, 0, 8).rotate((float) (Math.PI / 2), 1, 0, 0);
            default -> {
                g.orientToFace(face);
                g.translate(8, 8, 0);
            }
        }
    }

    /**
     * Glass Manifold (input port C): bolted square flanges on the outer sides, each with a copper pipe to a glass chamber in the middle
     * that fills with energy or plasma, and a dial on top whose pointer turns to the type set ({@code extra}: 0 none, 1 energy, 2 plasma).
     */
    public static void port(Geo g, Joins n) {
        int type = Math.min(n.extra(), 2);
        Tex band = type == 0 ? Tex.of("panel").tint(PORT_COLOURS[0]) : Tex.glow(PORT_COLOURS[type]), fill = PORT_FILLS[type];
        skin(g, n, 16);
        for (float[] c : new float[][]{{3, 3}, {13, 3}, {3, 13}, {13, 13}}) {
            g.cyl(c[0], 2.2f, c[1], .6f, 11.6f, 8, STEEL);
        }
        g.box(1.6f, 2.2f, 1.6f, 14.4f, 3.2f, 14.4f, PLATE);
        g.box(1.6f, 13, 1.6f, 14.4f, 14.2f, 14.4f, PLATE);
        g.cyl(8, 3.2f, 8, 4.2f, 1, 20, HULL2);
        g.cyl(8, 12, 8, 4.2f, 1, 20, HULL2);
        if (fill != null) {
            g.cyl(8, 4.2f, 8, 3, 7.8f, 20, fill);
        }
        g.cyl(8, 4.2f, 8, 3.5f, 7.8f, 20, GLASS);
        for (float y : new float[]{5.6f, 10.6f}) {
            g.ring('y', 8, y, 8, 3.6f, .3f, 20, STEEL);
        }
        for (Direction face : PORT_SIDES) {
            if (n.n(face)) {
                continue;
            }
            g.push();
            toFace(g, face);
            g.box(-3.2f, -3.2f, -1.6f, 3.2f, 3.2f, -.2f, HULL2);
            g.box(-2.4f, -2.4f, -.2f, 2.4f, 2.4f, -.05f, DARK);
            if (fill != null) {
                g.box(-1.8f, -1.8f, -.06f, 1.8f, 1.8f, type == 1 ? -.02f : 0, fill);
                if (type == 1) { // a bright middle
                    g.box(-1.1f, -1.1f, -.03f, 1.1f, 1.1f, 0, Tex.glow(0xFFB070));
                }
            }
            for (float x : new float[]{-2.7f, 2.7f}) {
                for (float y : new float[]{-2.7f, 2.7f}) {
                    bolt(g, x, y, -.1f, 'z');
                }
            }
            g.cylAlong('z', 0, 0, -3.1f, 1.6f, 3.2f, 14, COPPER);
            g.ring('z', 0, 0, -2.4f, 1.9f, .35f, 16, band);
            g.pop();
        }
        if (!n.n(U)) {
            g.push();
            toFace(g, U);
            g.cylAlong('z', 0, 0, -.9f, 5, 1.4f, 24, HULL2);
            g.cylAlong('z', 0, 0, -.1f, 4.4f, .3f, 24, DARK);
            Tex off = Tex.of("panel").tint(0x5D6474);
            boltSign(g, -2.4f, 1.6f, .1f, .5f, type == 1 ? Tex.glow(PORT_COLOURS[1]) : off);
            dropSign(g, 2.4f, 1.6f, .1f, .5f, type == 2 ? Tex.glow(PORT_COLOURS[2]) : off);
            g.push().translate(0, 0, .3f).rotate(type == 1 ? .95f : type == 2 ? -.95f : 0, 0, 0, 1);
            g.box(-.45f, -.6f, 0, .45f, 1.9f, .5f, IRON);
            g.cylAlong('z', 0, 0, .2f, 1.1f, .7f, 14, STEEL);
            g.pop();
            g.pop();
        }
    }

    private static void sign(Geo g, float x, float y, float z, float k, Tex t, float[][] p, int[][] quads) {
        for (int[] q : quads) {
            float[][] v = new float[4][];
            for (int i = 0; i < 4; i++) {
                v[i] = new float[]{x + p[q[i]][0] * k, y + p[q[i]][1] * k, z};
            }
            g.face(v[0], v[1], v[2], v[3], t);
        }
    }

    /** A flat lightning bolt, seen from +z. */
    private static void boltSign(Geo g, float x, float y, float z, float k, Tex t) {
        sign(g, x, y, z, k, t, new float[][]{{.6f, 3}, {-1.7f, -.3f}, {-.2f, -.3f}, {-.8f, -3}, {1.7f, .5f}, {.2f, .5f}}, new int[][]{{0, 1, 2, 5}, {2, 3, 4, 5}});
    }

    /** A flat drop, seen from +z. */
    private static void dropSign(Geo g, float x, float y, float z, float k, Tex t) {
        sign(g, x, y, z, k, t, new float[][]{{0, 3}, {-1.2f, 1}, {-1.9f, -.9f}, {-1.2f, -2.3f}, {0, -2.8f}, {1.2f, -2.3f}, {1.9f, -.9f}, {1.2f, 1}},
                new int[][]{{0, 1, 2, 3}, {0, 3, 4, 5}, {0, 5, 6, 7}});
    }

    /** Carved Conductor (trigger C) in the machine casing: a wire notch at the foot of each outer side, channels up to a lamp. */
    public static void trigger(Geo g, Joins n) {
        int rows = (n.extra() + 2) / 3;
        skin(g, n, 16);
        g.box(1.6f, 2.2f, 1.6f, 14.4f, 13.8f, 14.4f, HULL2);
        for (Direction face : new Direction[]{N, S, W, E}) {
            if (n.n(face)) {
                continue;
            }
            g.push();
            g.orientToFace(face);
            g.box(6.5f, 0, -2, 9.5f, 2.2f, -1, DARK);
            if (rows > 0) {
                g.box(7.2f, 0, -2.05f, 8.8f, .25f, -1.2f, RS);
            }
            for (int i = 0; i < 5; i++) {
                float y = 3 + i * 2.1f;
                Tex lit = i < rows ? RS : RS_OFF;
                g.box(7.3f, y, -1.9f, 8.7f, y + 1.7f, -1.3f, lit);
                if (i % 2 == 1) {
                    g.box(4, y + .6f, -1.9f, 12, y + 1.1f, -1.3f, lit);
                }
            }
            g.pop();
        }
        if (!n.n(U)) {
            g.box(5, 14.6f, 5, 11, 16.4f, 11, rows >= 5 ? RS : RS_OFF);
            for (float[] c : new float[][]{{4.4f, 4.4f}, {11.6f, 4.4f}, {4.4f, 11.6f}, {11.6f, 11.6f}}) {
                g.cyl(c[0], 14, c[1], .4f, 2.6f, 6, IRON);
            }
        }
    }

    static final float BAY_LO = 8, BAY_HI = 15;

    static float baySlope(float z) {
        return BAY_LO + (BAY_HI - BAY_LO) * z / 16;
    }

    /** The four chip slots' centres, one per upgrade family (RL-13b2 stands the chips in them). */
    static final float[][] BAY_SLOTS = {{5, 5}, {11, 5}, {5, 11}, {11, 11}};

    /** The Upgrade Bay: B's slope (8 at the front to 15 at the back), C's lit back wall, four upright slots cut through the slant. */
    public static void bay(Geo g, Joins n) {
        float lo = BAY_LO, hi = BAY_HI;
        // the body: a wedge across the whole block
        float[] a = {0, 0, 0}, b = {16, 0, 0}, c = {16, 0, 16}, d = {0, 0, 16}, ft = {0, lo, 0}, fr = {16, lo, 0}, bt = {0, hi, 16}, br = {16, hi, 16};
        g.face(b, a, ft, fr, HULL); // front
        g.face(d, c, br, bt, HULL); // back
        g.face(a, d, bt, ft, HULL); // west
        g.face(c, b, fr, br, HULL); // east
        g.face(a, b, c, d, HULL); // bottom
        g.face(ft, bt, br, fr, HULL); // the slope
        skin(g, new Joins(n.bits() | (PartJoins.PART << (Direction.UP.ordinal() * 2)), n.q(), n.extra(), n.item()), 16);
        g.box(n.n(W) ? 0 : .8f, 0, 13, n.n(E) ? 16 : 15.2f, 16, 16, HULL2);
        for (float y = 3; y < 15; y += 2.4f) {
            g.box(n.n(W) ? 0 : 1.4f, y, 16, n.n(E) ? 16 : 14.6f, y + .8f, 16.3f, TQ);
        }
        float len = (float) Math.hypot(16, hi - lo);
        g.push().translate(0, lo, 0).rotate((float) Math.atan2(hi - lo, 16), -1, 0, 0);
        g.box(n.n(W) ? 0 : 1, 0, .4f, n.n(E) ? 16 : 15, .4f, len - .6f, PLATE);
        g.pop();
        for (float[] s : BAY_SLOTS) {
            float x = s[0], z = s[1], y = baySlope(z);
            g.box(x - 2, y - 3.4f, z - .55f, x + 2, y + .45f, z + .55f, DARK);
            g.box(x - 2.3f, y + .15f, z - .9f, x + 2.3f, y + .6f, z - .55f, STEEL);
            g.box(x - 2.3f, y + .15f, z + .55f, x + 2.3f, y + .6f, z + .9f, STEEL);
        }
        if (!n.n(N)) {
            for (float x : new float[]{3, 8, 13}) {
                bolt(g, x, lo - 1.2f, -.25f, 'z');
            }
        }
    }

    /** Gyro (anchor B): braces on the outer sides, a shaft with copper collars; joined anchors share one drive belt. */
    public static void anchor(Geo g, Joins n) {
        skin(g, n, 16);
        float[][][] braces = {{{1.6f, 3, 1}, {14.4f, 13, 1}}, {{1.6f, 3, 15}, {14.4f, 13, 15}}, {{1, 3, 1.6f}, {1, 13, 14.4f}}, {{15, 3, 1.6f}, {15, 13, 14.4f}}};
        Direction[] bd = {N, S, W, E};
        for (int i = 0; i < 4; i++) {
            if (n.n(bd[i])) {
                continue;
            }
            float[] p = braces[i][0], q = braces[i][1];
            g.tube(p, q, .3f, 6, MID);
            g.tube(new float[]{p[0], q[1], p[2]}, new float[]{q[0], p[1], q[2]}, .3f, 6, MID);
        }
        g.cyl(8, 2.2f, 8, 1.2f, 11, 10, TRIM);
        g.cyl(8, 2.6f, 8, 2.2f, 1, 14, COPPER);
        g.cyl(8, 11.8f, 8, 2.2f, 1, 14, COPPER);
        for (Direction d : new Direction[]{E, W}) {
            if (n.same(d)) {
                g.tube(new float[]{8, 12.6f, 8}, new float[]{d == E ? 16 : 0, 12.6f, 8}, .7f, 8, DARK);
                g.cyl(8, 12.2f, 8, 1.6f, .8f, 12, STEEL);
            }
        }
        if (!n.n(U)) {
            g.cyl(8, 13.8f, 8, 2.6f, 2.2f, 14, HULL2);
        }
        if (n.item()) {
            g.push().translate(8, 7.6f, 8);
            MovingParts.gyro(g, false);
            g.pop();
        }
    }

    /** Stacked Rings (coil B): five copper-wound violet rings round a ceramic stack; copper bus bars to its neighbours. */
    public static void coil(Geo g, Joins n) {
        skin(g, n, 16);
        g.cyl(8, 2.2f, 8, 2.4f, 11.6f, 12, HULL2);
        for (int i = 0; i < 5; i++) {
            g.cyl(8, 3 + i * 2.3f, 8, 3, .5f, 14, CERAMIC);
        }
        for (int i = 0; i < 5; i++) {
            float y = 4 + i * 2.2f;
            g.ring('y', 8, y, 8, 5.2f, .7f, 28, VIO);
            for (int k = 0; k < 14; k++) {
                double a = k / 14.0 * Math.PI * 2;
                g.push().translate(8 + (float) Math.cos(a) * 5.2f, y, 8 + (float) Math.sin(a) * 5.2f).rotate((float) -a, 0, 1, 0);
                g.box(-.2f, -.85f, -.85f, .2f, .85f, .85f, COPPER);
                g.pop();
            }
        }
        for (Direction d : new Direction[]{E, W, S, N}) {
            if (n.n(d)) {
                g.tube(new float[]{8 + d.getStepX() * 2.4f, 3, 8 + d.getStepZ() * 2.4f}, new float[]{8 + d.getStepX() * 8, 3, 8 + d.getStepZ() * 8}, .6f, 8, COPPER);
            }
        }
        if (!n.n(U)) {
            g.box(1.6f, 14.2f, 1.6f, 14.4f, 15.2f, 14.4f, PLATE);
            g.cyl(8, 15.2f, 8, 1.4f, .8f, 12, VIO);
        }
    }

    /** Needle (pylon A): a stone foot with fins under the lowest; stacked pylons make one taller needle (the cap is the renderer's). */
    public static void pylon(Geo g, Joins n) {
        boolean below = n.same(D), above = n.same(U);
        if (!below) {
            g.box(1, 0, 1, 15, 2, 15, STONE);
            g.box(2, 2, 2, 14, 3.4f, 14, STONE2);
            for (float[] c : new float[][]{{2, 2}, {12, 2}, {2, 12}, {12, 12}}) {
                g.box(c[0], 3.4f, c[1], c[0] + 2, 5, c[1] + 2, HULL2);
                bolt(g, c[0] + 1, 5.1f, c[1] + 1, 'y');
            }
            g.box(4, 3.4f, 4, 12, 6, 12, HULL);
            for (int i = 0; i < 4; i++) {
                double a = i * Math.PI / 2;
                g.push().translate(8 + (float) Math.cos(a) * 3.3f, 10.5f, 8 + (float) Math.sin(a) * 3.3f).rotate((float) -a, 0, 1, 0);
                g.box(-.4f, -4.5f, -1.5f, .4f, 4.5f, 1.5f, PLATE);
                g.pop();
            }
        }
        float y0 = below ? 0 : 6;
        g.cone(8, y0, 8, below ? 1.8f : 2.8f, above ? 1.8f : 1.3f, 16 - y0, 6, HULL, 0);
        for (float y = y0 + 3; y < 16; y += 4) {
            g.ring('y', 8, y, 8, 2.2f, .3f, 16, GOLD);
        }
        for (int i = 0; i < 3; i++) {
            double a = i / 3.0 * Math.PI * 2;
            g.tube(new float[]{8 + (float) Math.cos(a) * 2.2f, y0, 8 + (float) Math.sin(a) * 2.2f}, new float[]{8 + (float) Math.cos(a) * 1.9f, 16, 8 + (float) Math.sin(a) * 1.9f}, .25f, 6, TQ);
        }
        if (n.item()) {
            g.push().translate(8, 14.6f, 8).scale(.5f);
            MovingParts.pylonCap(g, false);
            g.pop();
        }
    }

    /** Landing Pad (beacon C): pads placed together join into one bigger pad with rim lights on the outside only. */
    public static void beacon(Geo g, Joins n) {
        float x0 = n.same(W) ? 0 : .4f, z0 = n.same(N) ? 0 : .4f, x1 = n.same(E) ? 16 : 15.6f, z1 = n.same(S) ? 16 : 15.6f;
        g.box(x0, 0, z0, x1, 1, z1, HULL2);
        g.box(x0 + (n.same(W) ? 0 : .6f), 1, z0 + (n.same(N) ? 0 : .6f), x1 - (n.same(E) ? 0 : .6f), 1.5f, z1 - (n.same(S) ? 0 : .6f), HULL);
        Direction[] sides = {N, S, W, E};
        float[][][] rim = {{{1, .8f}, {15, .8f}}, {{1, 15.2f}, {15, 15.2f}}, {{.8f, 1}, {.8f, 15}}, {{15.2f, 1}, {15.2f, 15}}};
        for (int s = 0; s < 4; s++) {
            if (n.same(sides[s])) {
                continue;
            }
            for (int i = 0; i < 4; i++) {
                float x = rim[s][0][0] + (rim[s][1][0] - rim[s][0][0]) * (i + .5f) / 4, z = rim[s][0][1] + (rim[s][1][1] - rim[s][0][1]) * (i + .5f) / 4;
                g.box(x - .4f, 1.5f, z - .4f, x + .4f, 2, z + .4f, TQ);
            }
        }
        for (int i = 0; i < 4; i++) { // arrows pointing out from the middle
            double a = i / 4.0 * Math.PI * 2;
            float cx = 8 + (float) Math.cos(a) * 4, cz = 8 + (float) Math.sin(a) * 4, ox = (float) Math.cos(a), oz = (float) Math.sin(a);
            float[] tip = {cx + ox * .9f, 1.55f, cz + oz * .9f}, l = {cx - ox * .9f - oz * .9f, 1.55f, cz - oz * .9f + ox * .9f}, r = {cx - ox * .9f + oz * .9f, 1.55f, cz - oz * .9f - ox * .9f};
            g.quad(tip, r, l, l, new float[][]{{8, 0}, {16, 16}, {0, 16}, {0, 16}}, TQ);
            g.quad(tip, l, r, r, new float[][]{{8, 0}, {0, 16}, {16, 16}, {16, 16}}, TQ);
        }
        if (!n.same(W) && !n.same(N)) { // the hologram's projector: a lone pad's middle, or the corner a 2 by 2 pad shares
            boolean big = n.same(E) && n.same(S);
            g.cyl(big ? 16 : 8, 1.5f, big ? 16 : 8, 1.4f, 1, 12, MID);
        }
    }

    /** Square Duct (conduit A): a duct with flanged ends to every neighbour, a junction box where three or more lines meet. */
    public static void conduit(Geo g, Joins n) {
        List<Direction> k = new ArrayList<>();
        for (Direction d : Direction.values()) {
            if (n.n(d)) {
                k.add(d);
            }
        }
        boolean alone = k.isEmpty();
        if (alone) {
            k = List.of(W, E);
        }
        if (k.size() > 2) {
            g.box(3.5f, 3.5f, 3.5f, 12.5f, 12.5f, 12.5f, HULL);
            g.box(4, 12.5f, 4, 12, 13.1f, 12, PLATE);
            for (float[] c : new float[][]{{4.6f, 4.6f}, {11.4f, 4.6f}, {4.6f, 11.4f}, {11.4f, 11.4f}}) {
                bolt(g, c[0], 13.25f, c[1], 'y');
            }
            g.box(6.5f, 13.1f, 7, 9.5f, 13.4f, 9, TQ);
        } else {
            g.box(5, 5, 5, 11, 11, 11, HULL2);
        }
        for (Direction d : k) {
            int[] v = {d.getStepX(), d.getStepY(), d.getStepZ()};
            float[] a = {5, 5, 5}, b = {11, 11, 11};
            for (int i = 0; i < 3; i++) {
                if (v[i] > 0) { a[i] = 11; b[i] = 16; }
                if (v[i] < 0) { a[i] = 0; b[i] = 5; }
            }
            g.box(a, b, HULL2);
            if (v[1] == 0) { // the turquoise data stripe along the top of the run
                float[] s0 = a.clone(), e0 = b.clone();
                s0[1] = 10.9f;
                e0[1] = 11.3f;
                if (v[0] != 0) { s0[2] = 7; e0[2] = 9; } else { s0[0] = 7; e0[0] = 9; }
                g.box(s0, e0, TQ);
            }
            int ax = v[0] != 0 ? 0 : v[1] != 0 ? 1 : 2;
            float mid = v[ax] > 0 ? 13.5f : 2.5f, end = v[ax] > 0 ? 16 : 0;
            int in = v[ax] > 0 ? -1 : 1;
            float[] cf = {4.4f, 4.4f, 4.4f}, ct = {11.6f, 11.6f, 11.6f};
            cf[ax] = mid - .6f;
            ct[ax] = mid + .6f;
            g.box(cf, ct, PLATE);
            boolean duct = !alone && n.same(d);
            float[] ff = duct ? new float[]{4.7f, 4.7f, 4.7f} : new float[]{3.4f, 3.4f, 3.4f}, ftt = duct ? new float[]{11.3f, 11.3f, 11.3f} : new float[]{12.6f, 12.6f, 12.6f};
            ff[ax] = end + (in > 0 ? 0 : -1);
            ftt[ax] = end + (in > 0 ? 1 : 0);
            g.box(ff, ftt, duct ? STEEL : HULL);
            if (!duct) {
                int[] o = ax == 0 ? new int[]{1, 2} : ax == 1 ? new int[]{0, 2} : new int[]{0, 1};
                for (float[] pq : new float[][]{{4, 4}, {12, 4}, {4, 12}, {12, 12}}) {
                    float[] c = new float[3];
                    c[o[0]] = pq[0];
                    c[o[1]] = pq[1];
                    c[ax] = end + (in > 0 ? 1.1f : -1.1f);
                    bolt(g, c[0], c[1], c[2], ax == 0 ? 'x' : ax == 2 ? 'z' : 'y');
                }
                if (alone) { // an open, lit port waiting for a connection
                    float[] of = {5.5f, 5.5f, 5.5f}, ot = {10.5f, 10.5f, 10.5f}, lf = {7, 7, 7}, lt = {9, 9, 9};
                    of[ax] = end + (in > 0 ? -.1f : -.9f);
                    ot[ax] = end + (in > 0 ? .9f : .1f);
                    lf[ax] = end + (in > 0 ? -.2f : -1);
                    lt[ax] = end + (in > 0 ? 1 : .2f);
                    g.box(of, ot, DARK);
                    g.box(lf, lt, TQ);
                }
            }
        }
    }

    /** The Display Panel: the casing round a dark glass face on each outer side (the core's renderer draws the public screen over them). */
    public static void display(Geo g, Joins n) {
        skin(g, n, 16);
        g.box(1.6f, 2.2f, 1.6f, 14.4f, 13.8f, 14.4f, HULL2);
        for (Direction face : new Direction[]{N, S, W, E}) {
            if (n.n(face)) {
                continue;
            }
            float l = n.n(face.getClockWise()) ? 0 : 1.6f, r = n.n(face.getCounterClockWise()) ? 16 : 14.4f; // left and right seen from outside
            g.push();
            g.orientToFace(face);
            g.box(l, n.n(D) ? 0 : 2.6f, -1.7f, r, n.n(U) ? 16 : 13.4f, -1.5f, DARK);
            g.box(l, n.n(D) ? 0 : 2.6f, -1.75f, r, n.n(D) ? .3f : 2.9f, -1.65f, TQ);
            g.pop();
        }
    }

    private static void tri(Geo g, float[] a, float[] b, float[] c, Tex t) {
        // a flat triangle, textured by its two longest axes
        float[] n = {(b[1] - a[1]) * (c[2] - a[2]) - (b[2] - a[2]) * (c[1] - a[1]), (b[2] - a[2]) * (c[0] - a[0]) - (b[0] - a[0]) * (c[2] - a[2]), (b[0] - a[0]) * (c[1] - a[1]) - (b[1] - a[1]) * (c[0] - a[0])};
        int drop = Math.abs(n[0]) >= Math.abs(n[1]) && Math.abs(n[0]) >= Math.abs(n[2]) ? 0 : Math.abs(n[1]) >= Math.abs(n[2]) ? 1 : 2;
        int u = drop == 0 ? 2 : 0, v = drop == 1 ? 2 : 1;
        float[][] uv = {{a[u], 16 - a[v]}, {b[u], 16 - b[v]}, {c[u], 16 - c[v]}, {c[u], 16 - c[v]}};
        g.quad(a, b, c, c, uv, t);
    }

    /**
     * Relocation Armour (RL-13c), built with its high side to the north: a slope, an inner corner (high to the north and east), an outer
     * corner (high only at the north-east), or a plain block; half high as a skirt on the ground. {@code n.extra()} is the shape's
     * ordinal times two, plus one when low.
     */
    public static void armour(Geo g, Joins n) {
        int shape = n.extra() >> 1;
        float h = (n.extra() & 1) == 1 ? 8 : 16;
        Tex skin = PLATE, back = HULL;
        float[] a = {0, 0, 0}, b = {16, 0, 0}, c = {16, 0, 16}, d = {0, 0, 16};
        float[] na = {0, h, 0}, nb = {16, h, 0}, nc = {16, h, 16}, nd = {0, h, 16};
        g.face(a, b, c, d, back); // bottom
        switch (shape) {
            case 1 -> { // slope
                g.face(b, a, na, nb, back);
                g.face(na, d, c, nb, skin);
                tri(g, a, d, na, skin);
                tri(g, c, b, nb, skin);
                g.box(0, 0, 15.2f, 16, .6f, 16.1f, TQ);
                float tilt = (float) Math.atan2(h, 16);
                for (float x : new float[]{3, 8, 13}) {
                    g.push().translate(x, h / 2, 8).rotate(tilt, 1, 0, 0);
                    bolt(g, 0, .15f, 0, 'y');
                    g.pop();
                }
            }
            case 2 -> { // inner corner: high along the north and the east
                g.face(b, a, na, nb, back);
                g.face(c, b, nb, nc, back);
                tri(g, d, c, nc, skin);
                tri(g, a, d, na, skin);
                tri(g, na, d, nb, skin);
                tri(g, nb, d, nc, skin);
                g.box(-.1f, 0, 15, 1, .6f, 16.1f, TQ);
            }
            case 3 -> { // outer corner: high only at the north-east
                tri(g, b, a, nb, skin);
                tri(g, c, b, nb, skin);
                tri(g, a, d, nb, skin);
                tri(g, nb, d, c, skin);
                g.box(-.1f, 0, 0, .8f, .6f, 16, TQ);
                g.box(0, 0, 15.2f, 16, .6f, 16.1f, TQ);
            }
            default -> { // a plain block with glowing top edges
                g.box(0, 0, 0, 16, h, 16, skin);
                g.box(0, h - .6f, -.1f, 16, h + .1f, .8f, TQ);
                g.box(0, h - .6f, 15.2f, 16, h + .1f, 16.1f, TQ);
                g.box(-.1f, h - .6f, 0, .8f, h + .1f, 16, TQ);
                g.box(15.2f, h - .6f, 0, 16.1f, h + .1f, 16, TQ);
            }
        }
    }

    /** The Relocation Frame: a girder cube; braces cross each outer side. */
    public static void frame(Geo g, Joins n) {
        for (int i = 0; i < 4; i++) { // the twelve edges
            float x = (i & 1) == 0 ? 0 : 14, z = (i & 2) == 0 ? 0 : 14;
            g.box(x, 0, z, x + 2, 16, z + 2, HULL2);
            g.box(0, x, z, 16, x + 2, z + 2, (i & 1) == 0 ? HULL2 : HULL);
            g.box(z, x, 0, z + 2, x + 2, 16, HULL);
        }
        for (Direction face : new Direction[]{N, S, W, E}) {
            if (n.n(face)) {
                continue;
            }
            g.push();
            g.orientToFace(face);
            g.tube(new float[]{2, 2, -1}, new float[]{14, 14, -1}, .5f, 6, STEEL);
            g.tube(new float[]{14, 2, -1}, new float[]{2, 14, -1}, .5f, 6, STEEL);
            g.pop();
        }
    }
}
