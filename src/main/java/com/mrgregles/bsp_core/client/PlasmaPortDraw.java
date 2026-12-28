package com.mrgregles.bsp_core.client;

import com.mrgregles.bsp_core.client.MachineKit.Mat;
import com.mrgregles.bsp_core.machine.MultiblockControllerBlockEntity;
import com.mrgregles.bsp_core.plasma.PlasmaBoost;
import com.mrgregles.bsp_core.plasma.PlasmaPortBlockEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;

import javax.annotation.Nullable;

/**
 * The Plasma Port of a finished machine, in the machine's own 48-unit space (its back face is z 48): a violet socket low in the middle of
 * the back, and an upright glass gauge on either side of it. The plasma in the gauges stands as high as the rate, full at the top of the
 * speed curve; the violet band marks the curve's first point (300 mB/t, twice the speed, with the default config).
 */
final class PlasmaPortDraw {
    private static final int GLASS = 0xBFE3FF;

    private PlasmaPortDraw() {}

    /** The port to draw on this machine, or null. */
    @Nullable
    static PlasmaPortBlockEntity of(MultiblockControllerBlockEntity machine) {
        return machine.plasmaPort();
    }

    /**
     * @param deep on a deck 6 high with room behind the machine (the Illyrium Crucible and Refinery): the port gets a housing of its own;
     *             otherwise it sits flat on the back wall (the Magnetic Centrifuge)
     */
    static void draw(MachineKit k, MultiBufferSource buffers, @Nullable PlasmaPortBlockEntity port, float t, boolean deep, boolean full) {
        if (port == null) {
            return;
        }
        int rate = port.shownRate();
        float q = deep ? 9 : 11, h = 1.9f, z0 = deep ? 42.5f : 47.6f, z1 = deep ? 46.6f : 49.6f, y0 = deep ? 7 : 3.6f, y1 = deep ? 15.2f : 13;
        float face = deep ? 47.6f : 48;
        if (deep) {
            k.box(24 - q - h - 1, 6, 41, 24 + q + h + 1, 7, 47.4f, Mat.HULL);
            k.box(19, 3, 40, 29, 13.6f, 47.6f, Mat.HULL);
            k.box(21.6f, 6, 33.6f, 26.4f, 9.4f, 40, Mat.HULL2); // the feed into the machine
        }
        // the socket: a dark collar, a violet rim, and the plasma behind it
        float s = 3.2f, r = s + 0.8f, f0 = face + 0.7f, f1 = face + 1.3f;
        k.box(24 - s - 1.6f, 8 - s - 1.6f, face, 24 + s + 1.6f, 8 + s + 1.6f, f0, Mat.HULL);
        k.box(24 - r, 8 - r, f0, 24 + r, 8 - s, f1, Mat.VIOLET);
        k.box(24 - r, 8 + s, f0, 24 + r, 8 + r, f1, Mat.VIOLET);
        k.box(24 - r, 8 - s, f0, 24 - s, 8 + s, f1, Mat.VIOLET);
        k.box(24 + s, 8 - s, f0, 24 + r, 8 + s, f1, Mat.VIOLET);
        if (rate > 0) {
            k.plasma(buffers, 24 - s, 8 - s, f0, 24 + s, 8 + s, face + 0.9f);
        }
        // the gauges
        int top = Math.max(1, PlasmaBoost.topRate());
        float level = Mth.clamp(rate / (float) top, 0, 1), mark = y0 + (y1 - y0) * Mth.clamp(PlasmaBoost.markRate() / (float) top, 0, 1);
        for (float x : new float[]{24 - q, 24 + q}) {
            k.box(x - h - 0.4f, y0 - 0.6f, z0 - 0.3f, x + h + 0.4f, y0, z1 + 0.3f, Mat.TRIM);
            k.box(x - h - 0.4f, y1, z0 - 0.3f, x + h + 0.4f, y1 + 0.6f, z1 + 0.3f, Mat.TRIM);
            if (level > 0) {
                float breathe = level < 1 ? 0.15f * Mth.sin(t * 4) : 0;
                k.plasma(buffers, x - h + 0.3f, y0, z0 + 0.3f, x + h - 0.3f, y0 + Math.max(0.3f, (y1 - y0) * level + breathe), z1 - 0.3f);
            }
            if (full) {
                k.walls(x - h - 0.3f, mark - 0.25f, z0 - 0.2f, x + h + 0.3f, mark + 0.25f, z1 + 0.2f, 0.4f, Mat.VIOLET);
            }
            k.translucent(buffers, x - h, y0, z0, x + h, y1, z1, GLASS, 0.2f);
        }
    }
}
