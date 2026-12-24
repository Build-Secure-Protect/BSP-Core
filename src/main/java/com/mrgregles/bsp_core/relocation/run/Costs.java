package com.mrgregles.bsp_core.relocation.run;

import com.mrgregles.bsp_core.BSPConfig;

/** What a jump costs and how long it charges (Q33, Q36, Q38, Q41); every number comes from the settings (Q74). */
public final class Costs {
    private Costs() {}

    /** FE for {@code counted} blocks; twice between worlds. */
    public static long energy(long counted, boolean otherWorld) {
        return counted * BSPConfig.getOr(BSPConfig.RELOCATION_FE_PER_BLOCK, 1000) * (otherWorld ? 2 : 1);
    }

    /** mB of Wave Plasma for {@code counted} blocks; twice between worlds. */
    public static long plasma(long counted, boolean otherWorld) {
        return counted * BSPConfig.getOr(BSPConfig.RELOCATION_MB_PER_BLOCK, 10) * (otherWorld ? 2 : 1);
    }

    /** Stability Anchors needed: one per {@code blocksPerAnchor} counted blocks, at least one. Anchors are never used up. */
    public static int anchors(long counted) {
        long per = BSPConfig.getOr(BSPConfig.RELOCATION_BLOCKS_PER_ANCHOR, 5000);
        return (int) Math.max(1, (counted + per - 1) / per);
    }

    /**
     * Seconds the charge takes: base plus so much per 1,000 blocks, at most the max; each Warp Coil cuts 10% of what is left and a
     * mirrored layout 15% (Q38); never below the floor.
     */
    public static double chargeSeconds(long counted, int coils, boolean mirrored) {
        double s = Math.min(BSPConfig.getOr(BSPConfig.RELOCATION_CHARGE_MAX, 300.0),
                BSPConfig.getOr(BSPConfig.RELOCATION_CHARGE_BASE, 30.0) + counted / 1000.0 * BSPConfig.getOr(BSPConfig.RELOCATION_CHARGE_PER_THOUSAND, 1.0));
        s *= Math.pow(.9, coils);
        if (mirrored) {
            s *= .85;
        }
        return Math.max(BSPConfig.getOr(BSPConfig.RELOCATION_CHARGE_FLOOR, 15.0), s);
    }

    /**
     * Q31, Q38: blocks broken when the pylons fall below need: 3% of the counted blocks times how far the charge got, cut by the
     * best Shock Dampener (I 25%, II 50%, III 75%) and by a further 25% with Stability Anchors on all four sides of the core.
     */
    public static int damage(long counted, double progress, int dampener, boolean anchorsAllSides) {
        double n = counted * .03 * Math.max(0, Math.min(1, progress)) * (1 - .25 * Math.max(0, Math.min(3, dampener)));
        if (anchorsAllSides) {
            n *= .75;
        }
        return (int) Math.floor(n + 1e-9);
    }
}
