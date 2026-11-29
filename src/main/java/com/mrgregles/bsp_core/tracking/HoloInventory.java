package com.mrgregles.bsp_core.tracking;

import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;

/**
 * The Holo Grid's INVENTORY box (vault note "Holo Grid Inventory Box - Brief", look 2A): the player's own inventory screen, 176 x 166 GUI
 * pixels as Minecraft draws it, fitted into a box. Where it lands and which slot is under the mouse, kept apart from the drawing so a
 * GameTest can check them. The box works on the player's own inventory menu (container id 0), so it needs no packet of BSP-Core's.
 */
public final class HoloInventory {
    /** The inventory screen's own size. */
    public static final int W = 176, H = 166;

    private HoloInventory() {}

    /**
     * Where the panel lands in a box: {x, y, scale}. Scales of 1 or more are whole (items stay crisp); a smaller box shrinks it to fit,
     * down to a third.
     */
    public static float[] place(int x, int y, int w, int h) {
        float k = Math.min(w / (float) W, h / (float) H);
        k = k >= 1 ? (float) Math.floor(k) : Math.max(1 / 3f, k);
        float pw = W * k, ph = H * k;
        return new float[] {x + Math.round((w - pw) / 2), y + Math.round((h - ph) / 2), k};
    }

    /** The menu slot under a point given in the panel's own pixels (as Minecraft finds it: the slot's 18 x 18 frame), or -1. */
    public static int slotAt(AbstractContainerMenu menu, double lx, double ly) {
        for (int i = 0; i < menu.slots.size(); i++) {
            Slot s = menu.slots.get(i);
            if (s.isActive() && lx >= s.x - 1 && lx < s.x + 17 && ly >= s.y - 1 && ly < s.y + 17) {
                return i;
            }
        }
        return -1;
    }

    /** Whether the point (panel pixels) is on the panel at all. */
    public static boolean onPanel(double lx, double ly) {
        return lx >= 0 && lx < W && ly >= 0 && ly < H;
    }
}
