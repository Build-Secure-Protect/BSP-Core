package com.mrgregles.bsp_core.client.relocation;

import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraftforge.client.model.pipeline.QuadBakingVertexConsumer;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.function.Function;

/**
 * Builds baked quads for the Base Teleporter's models in code (RL-13b), from the same shapes as the approved mock-up
 * ({@code tools/preview/relocation_round1c.html}): boxes, cylinders and cones of any number of sides, rings, tubes between two points,
 * hexagonal studs and raw quads, in pixels (0 to 16 a block), under a transform stack. Each shape takes a {@link Tex} (a texture and
 * a tint); glowing ones are full bright and unshaded; glass goes to the translucent list.
 */
public final class Geo {
    /** A texture of the set (see gen_relocation_assets.py, {@code block/relocation/}) and a tint; {@code glow} is full bright. */
    public record Tex(String texture, int tint, boolean glow, boolean glass) {
        public static Tex of(String texture) {
            return new Tex(texture, 0xFFFFFF, false, false);
        }

        public Tex tint(int rgb) {
            return new Tex(texture, rgb, glow, glass);
        }

        public static Tex glow(int rgb) {
            return new Tex("glow", rgb, true, false);
        }

        public static Tex glass(int rgb) {
            return new Tex("glass", rgb, false, true);
        }
    }

    /** Where finished quads go: corners in pixels after the transform, uvs in pixels of the texture, the unit normal. */
    public interface Sink {
        void quad(float[][] p, float[][] uv, Vector3f n, Tex tex);
    }

    public final List<BakedQuad> solid = new ArrayList<>(), glass = new ArrayList<>();
    private final Sink sink;
    private final Deque<Matrix4f> stack = new ArrayDeque<>();
    private Matrix4f m = new Matrix4f();
    /** Only quads whose centre (in pixels, after the transform) passes this are kept: splits a two-block model into its halves. */
    public java.util.function.Predicate<float[]> keep = c -> true;

    /** Bakes into {@link #solid} and {@link #glass}, with the textures {@code sprites} gives. */
    public Geo(Function<String, TextureAtlasSprite> sprites) {
        this.sink = (p, uv, n, tex) -> bake(sprites, p, uv, n, tex);
    }

    public Geo(Sink sink) {
        this.sink = sink;
    }

    public Geo push() {
        stack.push(new Matrix4f(m));
        return this;
    }

    public Geo pop() {
        m = stack.pop();
        return this;
    }

    public Geo translate(float x, float y, float z) {
        m.translate(x, y, z);
        return this;
    }

    public Geo scale(float k) {
        m.scale(k);
        return this;
    }

    /** Turns about an axis through the current origin, in radians. */
    public Geo rotate(float angle, float ax, float ay, float az) {
        m.rotate(angle, ax, ay, az);
        return this;
    }

    // ------------------------------------------------------------------ the one primitive

    /**
     * One quad, corners in order round the face (counter-clockwise seen from the front), each with its uv in pixels of the texture.
     * Drawn once: a quad seen from behind is culled, as in any block model; shapes give both faces where it matters.
     */
    public void quad(float[] a, float[] b, float[] c, float[] d, float[][] uv, Tex tex) {
        float[][] p = {xf(a), xf(b), xf(c), xf(d)};
        if (!keep.test(new float[]{(p[0][0] + p[1][0] + p[2][0] + p[3][0]) / 4, (p[0][1] + p[1][1] + p[2][1] + p[3][1]) / 4, (p[0][2] + p[1][2] + p[2][2] + p[3][2]) / 4})) {
            return;
        }
        Vector3f n = new Vector3f(p[1][0] - p[0][0], p[1][1] - p[0][1], p[1][2] - p[0][2])
                .cross(p[3][0] - p[0][0], p[3][1] - p[0][1], p[3][2] - p[0][2]);
        if (n.lengthSquared() < 1e-12f) {
            n = new Vector3f(p[2][0] - p[1][0], p[2][1] - p[1][1], p[2][2] - p[1][2]).cross(p[0][0] - p[1][0], p[0][1] - p[1][1], p[0][2] - p[1][2]);
        }
        if (n.lengthSquared() < 1e-12f) {
            return;
        }
        n.normalize();
        sink.quad(p, uv, n, tex);
    }

    private void bake(Function<String, TextureAtlasSprite> sprites, float[][] p, float[][] uv, Vector3f n, Tex tex) {
        TextureAtlasSprite sprite = sprites.apply(tex.texture());
        var baker = new QuadBakingVertexConsumer.Buffered();
        baker.setSprite(sprite);
        baker.setDirection(Direction.getNearest(n.x, n.y, n.z));
        baker.setShade(!tex.glow());
        baker.setHasAmbientOcclusion(false);
        baker.setTintIndex(-1);
        int r = (tex.tint() >> 16) & 0xFF, g = (tex.tint() >> 8) & 0xFF, bl = tex.tint() & 0xFF, alpha = tex.glass() ? 150 : 255;
        for (int i = 0; i < 4; i++) {
            baker.vertex(p[i][0] / 16f, p[i][1] / 16f, p[i][2] / 16f);
            baker.color(r, g, bl, alpha);
            baker.uv(sprite.getU(clamp(uv[i][0])), sprite.getV(clamp(uv[i][1])));
            baker.overlayCoords(0, 10);
            if (tex.glow()) {
                baker.uv2(0xF0, 0xF0);
            } else {
                baker.uv2(0, 0);
            }
            baker.normal(n.x, n.y, n.z);
            baker.endVertex();
        }
        (tex.glass() ? glass : solid).add(baker.getQuad());
    }

    private static float clamp(float v) {
        return Math.max(0, Math.min(16, v));
    }

    private float[] xf(float[] q) {
        Vector4f v = m.transform(new Vector4f(q[0], q[1], q[2], 1));
        return new float[]{v.x, v.y, v.z};
    }

    /** A flat quad with the texture laid over its own extent: u along a to b, v along b to c. */
    public void face(float[] a, float[] b, float[] c, float[] d, Tex tex) {
        float w = dist(a, b), h = dist(b, c);
        float u0 = span(w), v0 = span(h);
        float u1 = u0 + Math.min(16, w), v1 = v0 + Math.min(16, h);
        quad(a, b, c, d, new float[][]{{u0, v1}, {u1, v1}, {u1, v0}, {u0, v0}}, tex);
    }

    private static float span(float len) {
        return len >= 16 ? 0 : (16 - len) / 2;
    }

    private static float dist(float[] a, float[] b) {
        float x = a[0] - b[0], y = a[1] - b[1], z = a[2] - b[2];
        return (float) Math.sqrt(x * x + y * y + z * z);
    }

    // ------------------------------------------------------------------ shapes

    /** A box from (x0, y0, z0) to (x1, y1, z1), all six faces. */
    public void box(float x0, float y0, float z0, float x1, float y1, float z1, Tex t) {
        float[] a = {x0, y0, z0}, b = {x1, y0, z0}, c = {x1, y1, z0}, d = {x0, y1, z0};
        float[] e = {x0, y0, z1}, f = {x1, y0, z1}, g = {x1, y1, z1}, h = {x0, y1, z1};
        face(b, a, d, c, t); // north (z0), seen from -z
        face(e, f, g, h, t); // south
        face(a, e, h, d, t); // west
        face(f, b, c, g, t); // east
        face(d, h, g, c, t); // up
        face(a, b, f, e, t); // down
    }

    public void box(float[] from, float[] to, Tex t) {
        box(Math.min(from[0], to[0]), Math.min(from[1], to[1]), Math.min(from[2], to[2]), Math.max(from[0], to[0]), Math.max(from[1], to[1]), Math.max(from[2], to[2]), t);
    }

    /** A frustum standing on (x, y, z): bottom radius r0, top r1, h high, {@code seg} sides, both caps. */
    public void cone(float x, float y, float z, float r0, float r1, float h, int seg, Tex t, float phase) {
        prism(x, y, z, r0, r1, h, seg, t, phase, true);
    }

    /** As {@link #cone}; {@code bottom} false leaves out the bottom cap (a stud on a face never shows it). Caps are fans of quads. */
    public void prism(float x, float y, float z, float r0, float r1, float h, int seg, Tex t, float phase, boolean bottom) {
        float[] cs = new float[seg + 1], sn = new float[seg + 1];
        for (int i = 0; i <= seg; i++) {
            double a = phase + i * Math.PI * 2 / seg;
            cs[i] = (float) Math.cos(a);
            sn[i] = (float) Math.sin(a);
        }
        for (int i = 0; i < seg; i++) {
            float[] b0 = {x + cs[i] * r0, y, z + sn[i] * r0}, b1 = {x + cs[i + 1] * r0, y, z + sn[i + 1] * r0};
            float[] t0 = {x + cs[i] * r1, y + h, z + sn[i] * r1}, t1 = {x + cs[i + 1] * r1, y + h, z + sn[i + 1] * r1};
            face(b1, b0, t0, t1, t);
        }
        if (r1 > 0) {
            fan(x, y + h, z, r1, cs, sn, seg, t, true);
        }
        if (r0 > 0 && bottom) {
            fan(x, y, z, r0, cs, sn, seg, t, false);
        }
    }

    /** A flat polygon cap as a fan of quads: seen from above when {@code up}, from below otherwise. */
    private void fan(float x, float y, float z, float r, float[] cs, float[] sn, int seg, Tex t, boolean up) {
        float[][] v = new float[seg][], uv = new float[seg][];
        float k = Math.min(8, r);
        for (int i = 0; i < seg; i++) {
            int j = up ? (seg - i) % seg : i; // from above the corners must run with falling angle
            v[i] = new float[]{x + cs[j] * r, y, z + sn[j] * r};
            uv[i] = new float[]{8 + cs[j] * k, 8 + sn[j] * k};
        }
        for (int i = 1; i + 1 < seg; i += 2) {
            int c = Math.min(i + 2, seg - 1);
            quad(v[0], v[i], v[i + 1], v[c], new float[][]{uv[0], uv[i], uv[i + 1], uv[c]}, t);
        }
    }

    public void cyl(float x, float y, float z, float r, float h, int seg, Tex t) {
        cone(x, y, z, r, r, h, seg, t, 0);
    }

    /** A cylinder along x or z (axis 'x' or 'z') centred on (x, y, z), {@code len} long. */
    public void cylAlong(char axis, float x, float y, float z, float r, float len, int seg, Tex t) {
        push().translate(x, y, z).rotate((float) (Math.PI / 2), axis == 'x' ? 0 : 1, 0, axis == 'x' ? 1 : 0);
        if (axis == 'x') {
            rotate((float) Math.PI, 0, 0, 1);
        }
        cyl(0, -len / 2, 0, r, len, seg, t);
        pop();
    }

    /** A tube of radius r from point a to point b. */
    public void tube(float[] a, float[] b, float r, int seg, Tex t) {
        float dx = b[0] - a[0], dy = b[1] - a[1], dz = b[2] - a[2];
        float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1e-4f) {
            return;
        }
        Vector3f dir = new Vector3f(dx, dy, dz).div(len), up = new Vector3f(0, 1, 0);
        push().translate(a[0], a[1], a[2]);
        Vector3f axis = new Vector3f(up).cross(dir);
        float angle = (float) Math.acos(Math.max(-1, Math.min(1, up.dot(dir))));
        if (axis.lengthSquared() > 1e-8f) {
            axis.normalize();
            rotate(angle, axis.x, axis.y, axis.z);
        } else if (dir.y < 0) {
            rotate((float) Math.PI, 1, 0, 0);
        }
        cyl(0, 0, 0, r, len, seg, t);
        pop();
    }

    /**
     * A ring of radius R, tube radius r, round (x, y, z) in the plane square to {@code axis} ('y': flat, 'x' or 'z': standing), as
     * {@code seg} straight pieces with a four-sided section.
     */
    public void ring(char axis, float x, float y, float z, float R, float r, int seg, Tex t) {
        push().translate(x, y, z);
        if (axis == 'x') {
            rotate((float) (Math.PI / 2), 0, 0, 1);
        } else if (axis == 'z') {
            rotate((float) (Math.PI / 2), 1, 0, 0);
        }
        for (int i = 0; i < seg; i++) {
            double a0 = i * Math.PI * 2 / seg, a1 = (i + 1) * Math.PI * 2 / seg;
            float[][] p0 = section(a0, R, r), p1 = section(a1, R, r);
            for (int k = 0; k < 4; k++) {
                int k1 = (k + 1) % 4;
                face(p0[k], p0[k1], p1[k1], p1[k], t);
            }
        }
        pop();
    }

    private static float[][] section(double a, float R, float r) {
        float c = (float) Math.cos(a), s = (float) Math.sin(a);
        float[][] out = new float[4][];
        float[][] off = {{-r, -r}, {r, -r}, {r, r}, {-r, r}}; // (radial, height)
        for (int k = 0; k < 4; k++) {
            float rr = R + off[k][0];
            out[k] = new float[]{c * rr, off[k][1], s * rr};
        }
        return out;
    }

    /**
     * A hexagonal stud on a face: centre (u, v) in the face plane at depth {@code at} (pixels from the block's edge along the face's
     * outward normal), radius r (centre to corner), standing {@code h} out. {@code face} is the block side it is on.
     */
    public void hexStud(Direction face, float u, float v, float r, float h, float at, Tex t) {
        push();
        orientToFace(face);
        // now x = along the face (u), y = up the face (v), z = out of the face; the face's plane is z = at
        translate(u, v, at);
        rotate((float) (Math.PI / 2), 1, 0, 0);
        prism(0, 0, 0, r, r, h, 6, t, (float) (Math.PI / 6), false);
        pop();
    }

    /**
     * Turns the frame so x runs along a side face (left to right seen from outside), y up and z out of it, with the origin at the
     * face's bottom-left seen from outside at the block's edge (z = 0 is the block's edge and positive z goes outward).
     */
    public void orientToFace(Direction face) {
        switch (face) {
            case NORTH -> translate(16, 0, 0).rotate((float) Math.PI, 0, 1, 0);
            case SOUTH -> translate(0, 0, 16);
            case WEST -> translate(0, 0, 0).rotate((float) (-Math.PI / 2), 0, 1, 0);
            case EAST -> translate(16, 0, 16).rotate((float) (Math.PI / 2), 0, 1, 0);
            default -> {
            }
        }
    }

    /** A sphere of radius r round (x, y, z), {@code lat} bands of {@code lon} quads. */
    public void sphere(float x, float y, float z, float r, int lat, int lon, Tex t) {
        for (int i = 0; i < lat; i++) {
            double t0 = Math.PI * i / lat, t1 = Math.PI * (i + 1) / lat;
            for (int j = 0; j < lon; j++) {
                double p0 = 2 * Math.PI * j / lon, p1 = 2 * Math.PI * (j + 1) / lon;
                float[] a = sp(x, y, z, r, t0, p0), b = sp(x, y, z, r, t0, p1), c = sp(x, y, z, r, t1, p1), d = sp(x, y, z, r, t1, p0);
                float u0 = 16f * j / lon, u1 = 16f * (j + 1) / lon, v0 = 16f * i / lat, v1 = 16f * (i + 1) / lat;
                quad(a, d, c, b, new float[][]{{u0, v0}, {u0, v1}, {u1, v1}, {u1, v0}}, t); // outward
            }
        }
    }

    private static float[] sp(float x, float y, float z, float r, double theta, double phi) {
        return new float[]{x + (float) (r * Math.sin(theta) * Math.cos(phi)), y + (float) (r * Math.cos(theta)), z - (float) (r * Math.sin(theta) * Math.sin(phi))};
    }

    /** An octahedron of radius r round (x, y, z), stretched {@code sy} times up and down. */
    public void octa(float x, float y, float z, float r, float sy, Tex t) {
        float[] top = {x, y + r * sy, z}, bot = {x, y - r * sy, z};
        float[][] ring = {{x + r, y, z}, {x, y, z - r}, {x - r, y, z}, {x, y, z + r}}; // counter-clockwise seen from above
        for (int i = 0; i < 4; i++) {
            float[] a = ring[i], b = ring[(i + 1) % 4];
            quad(a, b, top, top, new float[][]{{0, 16}, {16, 16}, {8, 0}, {8, 0}}, t);
            quad(b, a, bot, bot, new float[][]{{16, 0}, {0, 0}, {8, 16}, {8, 16}}, t);
        }
    }

    /** Turns the whole frame about the block's vertical axis by a quarter turns (clockwise seen from above). */
    public Geo turn(int quarters) {
        translate(8, 0, 8).rotate((float) (-quarters * Math.PI / 2), 0, 1, 0).translate(-8, 0, -8);
        return this;
    }
}
