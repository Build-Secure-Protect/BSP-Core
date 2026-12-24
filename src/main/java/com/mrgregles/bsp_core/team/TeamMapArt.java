package com.mrgregles.bsp_core.team;

/**
 * Team Map's marker art (look B in the mock-ups, vault note "Team Map - Brief"), drawn into plain ARGB pixel arrays so it needs no
 * game client and GameTests can check it. The client turns these into textures for JourneyMap ({@code compat/journeymap/TeamMapMarkers}).
 * <ul>
 * <li>{@link #body}: {@link #W} x {@link #W} pixels, square and centred on the ring so it turns in place on a turning map. The player's face (their skin's face with the hat layer on top, three pixels
 * to one) clipped to a circle round ({@link #C}, {@link #C}), a dark edge, a ring in the team's colour (solid for a teammate,
 * dashed for an ally; a dark colour gets a light outline so it still shows), and under it a small down-arrow when they are under
 * cover, where the face is also greyed.</li>
 * <li>{@link #notch}: {@link #W} x {@link #W} pixels, a white notch with a dark outline above the ring's top. The client tints it in
 * the team's colour and turns it round the same centre to the way the player faces.</li>
 * </ul>
 */
public final class TeamMapArt {
    private TeamMapArt() {}

    /** Width and height of both images, and the ring's centre (in both). */
    public static final int W = 58, H = 58, C = 29;
    static final double FACE_R = 12.0, EDGE_R = 13.25, RING_R = 16.0, OUTLINE_R = 17.0;
    static final int DARK = 0xFF141414, ARROW = 0xFFDADADA, LIGHT = 0xFFDADADA;
    /** Dashes of an ally's ring: {@link #DASH} degrees drawn out of every {@link #DASH_EVERY}. */
    static final int DASH = 22, DASH_EVERY = 36;

    /**
     * The marker's body. {@code face} is the 8 x 8 face as ARGB, row by row (see {@link #face}); {@code rgb} the team's colour
     * {@code 0xRRGGBB}.
     */
    public static int[] body(int[] face, int rgb, boolean ally, boolean underground) {
        int[] out = new int[W * H];
        int ring = 0xFF000000 | (rgb & 0xFFFFFF), ringEdge = shade(ring, 0.62), outline = dark(rgb) ? LIGHT : DARK;
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                double dx = x + 0.5 - C, dy = y + 0.5 - C, r = Math.sqrt(dx * dx + dy * dy);
                int p = 0;
                if (r <= FACE_R) {
                    int fx = Math.min(7, Math.max(0, (x - (C - 12)) / 3)), fy = Math.min(7, Math.max(0, (y - (C - 12)) / 3));
                    int f = face[fy * 8 + fx];
                    p = underground ? grey(f) : f;
                    if ((p >>> 24) < 0xFF) {
                        p = over(p, DARK);
                    }
                } else if (r <= EDGE_R) {
                    p = DARK;
                } else if (r <= OUTLINE_R && (!ally || dash(dx, dy))) {
                    p = r <= RING_R - 1.0 ? ring : r <= RING_R ? ringEdge : outline;
                }
                out[y * W + x] = p;
            }
        }
        if (underground) {
            arrow(out);
        }
        return out;
    }

    /** Whether a team colour is too dark to show against the map's dark outlines (black, dark blue, dark grey). */
    public static boolean dark(int rgb) {
        int r = rgb >> 16 & 0xFF, g = rgb >> 8 & 0xFF, b = rgb & 0xFF;
        return 0.299 * r + 0.587 * g + 0.114 * b < 70;
    }

    /** The colour to tint the notch and write the name in: the team colour, lifted when it is {@link #dark}. */
    public static int readable(int rgb) {
        if (!dark(rgb)) {
            return rgb & 0xFFFFFF;
        }
        int r = rgb >> 16 & 0xFF, g = rgb >> 8 & 0xFF, b = rgb & 0xFF;
        return (r + (255 - r) / 2) << 16 | (g + (255 - g) / 2) << 8 | (b + (255 - b) / 2);
    }

    /** The heading notch, pointing up (north) before it is turned. */
    public static int[] notch() {
        int[] out = new int[W * W];
        // a triangle from C - 21.5 (the tip) to a base across C - 14.5 (the ring's outer edge is at C - 17), outlined
        for (int y = 0; y < W; y++) {
            for (int x = 0; x < W; x++) {
                double px = x + 0.5, py = y + 0.5;
                if (inTriangle(px, py, 0.0)) {
                    out[y * W + x] = inTriangle(px, py, 1.1) ? 0xFFFFFFFF : DARK;
                }
            }
        }
        return out;
    }

    /** The face as 8 x 8 ARGB from a skin: {@code skin} gives ARGB at a skin pixel (64 x 64 layout times {@code scale}). */
    public static int[] face(java.util.function.IntBinaryOperator skin, int scale) {
        int[] out = new int[64];
        for (int y = 0; y < 8; y++) {
            for (int x = 0; x < 8; x++) {
                int base = skin.applyAsInt((8 + x) * scale, (8 + y) * scale) | 0xFF000000;
                int hat = skin.applyAsInt((40 + x) * scale, (8 + y) * scale);
                out[y * 8 + x] = over(hat, base);
            }
        }
        return out;
    }

    /** The colour in grey (by brightness), a little darker, keeping its alpha. */
    public static int grey(int argb) {
        int r = argb >> 16 & 0xFF, g = argb >> 8 & 0xFF, b = argb & 0xFF;
        int l = (int) Math.round((0.299 * r + 0.587 * g + 0.114 * b) * 0.8);
        return argb & 0xFF000000 | l << 16 | l << 8 | l;
    }

    private static boolean dash(double dx, double dy) {
        double a = Math.toDegrees(Math.atan2(dy, dx)) + 360.0 + DASH / 2.0;
        return a % DASH_EVERY < DASH;
    }

    private static boolean inTriangle(double px, double py, double inset) {
        double tipY = C - 21.5 + inset * 1.9, baseY = C - 14.5 - inset, half = 5.5 - inset * 1.6;
        if (py < tipY || py > baseY || half <= 0) {
            return false;
        }
        double t = (py - tipY) / (baseY - tipY);
        return Math.abs(px - C) <= half * t;
    }

    private static void arrow(int[] out) {
        // a small down-arrow under the ring (whose outer edge is at C + 17): rows 42 to 49, outlined
        int top = C + 20, rows = 7;
        for (int i = 0; i <= rows; i++) {
            int y = top + i, half = rows - i;
            for (int x = C - half - 1; x <= C + half; x++) {
                boolean edge = x == C - half - 1 || x == C + half || i == 0 || i == rows;
                if (y < H && x >= 0 && x < W) {
                    out[y * W + x] = edge ? DARK : ARROW;
                }
            }
        }
    }

    /** {@code top} drawn over {@code under} by its alpha. */
    static int over(int top, int under) {
        int a = top >>> 24;
        if (a == 0xFF) {
            return top;
        }
        if (a == 0) {
            return under;
        }
        int ua = under >>> 24;
        int oa = a + ua * (255 - a) / 255;
        int r = mix(top >> 16 & 0xFF, under >> 16 & 0xFF, a, ua, oa);
        int g = mix(top >> 8 & 0xFF, under >> 8 & 0xFF, a, ua, oa);
        int b = mix(top & 0xFF, under & 0xFF, a, ua, oa);
        return oa << 24 | r << 16 | g << 8 | b;
    }

    private static int mix(int t, int u, int a, int ua, int oa) {
        return oa == 0 ? 0 : (t * a + u * ua * (255 - a) / 255) / oa;
    }

    private static int shade(int argb, double k) {
        int r = (int) ((argb >> 16 & 0xFF) * k), g = (int) ((argb >> 8 & 0xFF) * k), b = (int) ((argb & 0xFF) * k);
        return argb & 0xFF000000 | r << 16 | g << 8 | b;
    }
}
