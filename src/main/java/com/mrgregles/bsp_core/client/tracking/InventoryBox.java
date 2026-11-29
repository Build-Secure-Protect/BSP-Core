package com.mrgregles.bsp_core.client.tracking;

import com.mojang.datafixers.util.Pair;
import com.mrgregles.bsp_core.tracking.HoloInventory;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.nbt.CompoundTag;
import com.mrgregles.bsp_core.network.BSPNetwork;
import com.mrgregles.bsp_core.network.TrackerActionPacket;

import java.util.ArrayList;
import java.util.List;

/**
 * The Holo Grid's INVENTORY box (owner pick 2A, "Minecraft's own panel"): the player's inventory screen as Minecraft draws it (armour,
 * model following the mouse, offhand, 2 x 2 crafting, 36 slots; no recipe book), fitted into a box ({@link HoloInventory#place}). In the
 * Holo Grid screen it works like the E screen for the player's own items: pick up, place, split, shift-click, drag to spread, double-click
 * to gather, number keys and the offhand key to swap. A click outside the box never drops anything, and nothing is thrown. In the popout
 * and the pinned box it is a picture.
 *
 * <p>A stack held on the cursor goes into a machine by a click on the machine's box, or by letting go over it after picking it up
 * ({@link #dropOn}). With Remote Control, a powered transmitter in range and its Inventory Link the server puts it in as a hopper above the
 * machine would; otherwise the box greys out under the lock plate naming what is missing, and the stack goes back to its slot (owner
 * decisions 6 and 7, look 2A).
 *
 * <p>It works on the player's own inventory menu (container id 0) through Minecraft's own clicks, as the E screen does, and only while
 * that menu is the open one. Leaving the Holo Grid with an item on the cursor or in the crafting grid sends Minecraft's own close for it,
 * so the server puts them back into the inventory ({@link #leaving}).
 */
public final class InventoryBox {
    private static final ResourceLocation TEXTURE = new ResourceLocation("minecraft", "textures/gui/container/inventory.png");
    private static final long DOUBLE_CLICK_MS = 250;

    /** A press with an item on the cursor: the slots it is spread over, the button, and where the panel was. */
    private static boolean dragging;
    private static int dragButton;
    private static final List<Integer> DRAG = new ArrayList<>();
    private static float[] dragPlace;
    private static int lastSlot = -1, lastButton = -1;
    private static long lastMs;
    /** The slot the cursor's stack was last picked up from, and whether this press picked it up (a drag out onto a machine box drops it). */
    private static int origin = -1;
    private static boolean pickedThisPress;
    /** A refused drop: why ("link", "range", "remote") and until when the box shows the lock plate. */
    private static String lockReason;
    private static long lockUntil;
    private static final long LOCK_MS = 2500;

    private InventoryBox() {}

    private static LocalPlayer player() {
        return Minecraft.getInstance().player;
    }

    /** Whether the box can move items now: the player's own inventory menu is the open one (not a machine's, not in spectator). */
    public static boolean usable() {
        LocalPlayer p = player();
        return p != null && p.containerMenu == p.inventoryMenu && !p.isSpectator() && Minecraft.getInstance().gameMode != null;
    }

    /** What the player holds on the cursor in their own inventory menu (empty when none). */
    public static ItemStack carried() {
        LocalPlayer p = player();
        return p == null ? ItemStack.EMPTY : p.inventoryMenu.getCarried();
    }

    // ------------------------------------------------------------------ drawing

    /** Draws the box; {@code live} (the Holo Grid screen, nothing over it) adds the slot under the mouse and the model's gaze. */
    public static void draw(GuiGraphics g, int x, int y, int w, int h, int mx, int my, boolean live) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null) {
            return;
        }
        float[] pl = HoloInventory.place(x, y, w, h);
        double lx = (mx - pl[0]) / pl[2], ly = (my - pl[1]) / pl[2];
        InventoryMenu menu = p.inventoryMenu;
        // a box smaller than the panel at its smallest shows only what fits
        boolean clip = !Popout.drawing; // the popout draws off-screen at its own size, where the game window's scissor would be wrong
        if (clip) {
            g.enableScissor(x, y, x + w, y + h);
        } else {
            g.flush();
            Popout.scissor(x, y, w, h);
        }
        try {
            g.pose().pushPose();
            g.pose().translate(pl[0], pl[1], 0);
            g.pose().scale(pl[2], pl[2], 1);
            g.blit(TEXTURE, 0, 0, 0, 0, HoloInventory.W, HoloInventory.H);
            // the model as the E screen draws it; looking straight ahead when not followed
            float gx = live && HoloInventory.onPanel(lx, ly) ? (float) (51 - lx) : 0, gy = live && HoloInventory.onPanel(lx, ly) ? (float) (25 - ly) : 0;
            InventoryScreen.renderEntityInInventoryFollowsMouse(g, 51, 75, 30, gx, gy, p);
            int hover = live ? HoloInventory.slotAt(menu, lx, ly) : -1;
            for (int i = 0; i < menu.slots.size(); i++) {
                Slot s = menu.slots.get(i);
                if (!s.isActive()) {
                    continue;
                }
                ItemStack st = s.getItem();
                if (st.isEmpty()) {
                    Pair<ResourceLocation, ResourceLocation> icon = s.getNoItemIcon();
                    if (icon != null) {
                        TextureAtlasSprite sprite = mc.getTextureAtlas(icon.getFirst()).apply(icon.getSecond());
                        g.blit(s.x, s.y, 0, 16, 16, sprite);
                    }
                } else {
                    g.renderItem(st, s.x, s.y, s.x + s.y * HoloInventory.W);
                    g.renderItemDecorations(mc.font, st, s.x, s.y);
                }
                if (i == hover || (dragging && DRAG.contains(i))) {
                    AbstractContainerScreen.renderSlotHighlight(g, s.x, s.y, 0);
                }
            }
            if (lockReason != null && Util.getMillis() < lockUntil) {
                // the refused drop: the panel greys out under the steel lock plate, saying what is missing
                g.pose().pushPose();
                g.pose().translate(0, 0, 300);
                g.fill(0, 0, HoloInventory.W, HoloInventory.H, 0xB01E2024);
                String k = "gui.bsp_core.tracking.lock." + lockReason;
                LinkCover.draw(g, 13, 50, 150, 64, Hud.tr(k).getString(), new String[] {Hud.tr(k + "1").getString(), Hud.tr(k + "2").getString()});
                g.pose().popPose();
            }
            g.pose().popPose();
        } finally {
            if (clip) {
                g.disableScissor();
            } else {
                g.flush();
                com.mojang.blaze3d.systems.RenderSystem.disableScissor();
            }
        }
    }

    /** The cursor's item, over everything else (the Holo Grid screen draws it last). */
    public static void drawCarried(GuiGraphics g, int mx, int my) {
        ItemStack st = carried();
        if (st.isEmpty()) {
            return;
        }
        g.pose().pushPose();
        g.pose().translate(0, 0, 600);
        g.renderItem(st, mx - 8, my - 8);
        g.renderItemDecorations(Minecraft.getInstance().font, st, mx - 8, my - 8);
        g.pose().popPose();
    }

    /** The tooltip of the item under the mouse in the box, when nothing is on the cursor. */
    public static void drawTooltip(GuiGraphics g, GridView.Placed p, int mx, int my) {
        LocalPlayer pl = player();
        if (pl == null || !carried().isEmpty()) {
            return;
        }
        int i = slotAt(p, mx, my);
        if (i >= 0 && pl.inventoryMenu.slots.get(i).hasItem()) {
            g.pose().pushPose();
            g.pose().translate(0, 0, 500);
            g.renderTooltip(Minecraft.getInstance().font, pl.inventoryMenu.slots.get(i).getItem(), mx, my);
            g.pose().popPose();
        }
    }

    private static int slotAt(GridView.Placed p, double mx, double my) {
        LocalPlayer pl = player();
        if (pl == null) {
            return -1;
        }
        float[] place = HoloInventory.place(p.x(), p.y(), p.w(), p.h());
        return HoloInventory.slotAt(pl.inventoryMenu, (mx - place[0]) / place[2], (my - place[1]) / place[2]);
    }

    // ------------------------------------------------------------------ input (the Holo Grid screen only)

    private static void click(int slot, int button, ClickType type) {
        Minecraft mc = Minecraft.getInstance();
        mc.gameMode.handleInventoryMouseClick(mc.player.inventoryMenu.containerId, slot, button, type, mc.player);
    }

    /** A press on the box. Always taken (true): a press on the panel's empty parts does nothing. */
    public static boolean pressed(GridView.Placed p, double mx, double my, int button) {
        Minecraft mc = Minecraft.getInstance();
        boolean pick = mc.options.keyPickItem.matchesMouse(button);
        if (!usable() || (button != 0 && button != 1 && !pick)) {
            return true; // as the E screen: only the left and right buttons, and the pick-block button in creative
        }
        LocalPlayer pl = player();
        int slot = slotAt(p, mx, my);
        long now = Util.getMillis();
        boolean twice = slot >= 0 && slot == lastSlot && button == lastButton && now - lastMs < DOUBLE_CLICK_MS;
        lastSlot = slot;
        lastButton = button;
        lastMs = now;
        if (slot < 0) {
            return true;
        }
        ItemStack held = carried();
        if (pick) {
            if (pl.getAbilities().instabuild && held.isEmpty() && pl.inventoryMenu.slots.get(slot).hasItem()) {
                click(slot, 2, ClickType.CLONE);
            }
            return true;
        }
        if (held.isEmpty()) {
            boolean shift = Screen.hasShiftDown();
            click(slot, button, shift ? ClickType.QUICK_MOVE : ClickType.PICKUP);
            if (!shift) {
                origin = slot;
                pickedThisPress = !carried().isEmpty();
            }
            return true;
        }
        if (twice && button == 0) {
            click(slot, 0, ClickType.PICKUP_ALL); // the second click of a double click gathers the same items onto the cursor
            lastMs = 0; // a third click is a click again, as in Minecraft's own screens
            return true;
        }
        dragging = true;
        dragButton = button;
        DRAG.clear();
        DRAG.add(slot);
        dragPlace = HoloInventory.place(p.x(), p.y(), p.w(), p.h());
        return true;
    }

    public static boolean dragging() {
        return dragging;
    }

    /** Whether the press now ending picked a stack up from the box (let go over a machine box, it is dropped there); forgets it. */
    public static boolean takePickedThisPress() {
        boolean was = pickedThisPress;
        pickedThisPress = false;
        return was && !carried().isEmpty();
    }

    /**
     * The cursor's stack dropped on a machine box. Without Remote Control, out of a powered transmitter's range, or without its Inventory
     * Link (as the box's reading says), the box shows the lock and the stack goes back; otherwise the server puts it in (and says why not,
     * should something have changed since the reading).
     */
    public static void dropOn(GridView.Placed box) {
        String id = box.box().tagId();
        if (id == null || !usable() || carried().isEmpty()) {
            return;
        }
        if (!ClientTracking.view().getBoolean("drops")) {
            return; // a server without drops (an older BSP-Core): nothing happens and the stack stays on the cursor
        }
        CompoundTag reading = ClientTracking.reading(id);
        String reason = !ClientTracking.view().getBoolean("remote") ? "remote" : !reading.getBoolean("op") ? "range" : !reading.getBoolean("link") ? "link" : null;
        if (reason != null) {
            refused(reason);
            return;
        }
        BSPNetwork.CHANNEL.sendToServer(new TrackerActionPacket(TrackerActionPacket.INSERT, id, "", new CompoundTag()));
    }

    /** Whether the cursor's stack may go into this machine box now (for the hint over it). */
    static boolean mayDrop(CompoundTag reading) {
        return ClientTracking.view().getBoolean("drops") && ClientTracking.view().getBoolean("remote") && reading.getBoolean("op") && reading.getBoolean("link");
    }

    /** The lock plate for a while, and the stack back into the slot it came from (or wherever it fits, as when the E screen closes). */
    private static void refused(String reason) {
        lockReason = reason;
        lockUntil = Util.getMillis() + LOCK_MS;
        LocalPlayer p = player();
        if (origin >= 0 && origin < p.inventoryMenu.slots.size() && !p.inventoryMenu.slots.get(origin).hasItem()
                && p.inventoryMenu.slots.get(origin).mayPlace(carried())) {
            click(origin, 0, ClickType.PICKUP);
        } else {
            Minecraft.getInstance().getConnection().send(new ServerboundContainerClosePacket(p.inventoryMenu.containerId));
        }
    }

    /** The mouse moved with the button down after a press with an item held: each slot it crosses that can take a share joins the spread. */
    public static void dragged(double mx, double my) {
        LocalPlayer pl = player();
        if (!dragging || pl == null || !usable()) {
            return;
        }
        AbstractContainerMenu menu = pl.inventoryMenu;
        int slot = HoloInventory.slotAt(menu, (mx - dragPlace[0]) / dragPlace[2], (my - dragPlace[1]) / dragPlace[2]);
        ItemStack held = menu.getCarried();
        if (slot < 0 || DRAG.contains(slot) || held.isEmpty()) {
            return;
        }
        Slot s = menu.slots.get(slot);
        if (AbstractContainerMenu.canItemQuickReplace(s, held, true) && s.mayPlace(held) && menu.canDragTo(s)
                && (dragButton == 1 || DRAG.size() < held.getCount())) {
            DRAG.add(slot);
        }
    }

    /** The button let go after a press with an item held: spread over the slots crossed, or one click on the slot pressed. */
    public static boolean released(int button) {
        if (!dragging) {
            return false;
        }
        if (button != dragButton) {
            return true; // another button let go during the spread: the spread goes on
        }
        dragging = false;
        if (usable() && !carried().isEmpty()) {
            if (DRAG.size() > 1 && (dragButton == 0 || dragButton == 1)) {
                click(AbstractContainerMenu.SLOT_CLICKED_OUTSIDE, AbstractContainerMenu.getQuickcraftMask(0, dragButton), ClickType.QUICK_CRAFT);
                for (int s : DRAG) {
                    click(s, AbstractContainerMenu.getQuickcraftMask(1, dragButton), ClickType.QUICK_CRAFT);
                }
                click(AbstractContainerMenu.SLOT_CLICKED_OUTSIDE, AbstractContainerMenu.getQuickcraftMask(2, dragButton), ClickType.QUICK_CRAFT);
            } else {
                click(DRAG.get(0), dragButton, ClickType.PICKUP);
            }
        }
        DRAG.clear();
        return true;
    }

    /** A number key (or the offhand key) over a slot with nothing on the cursor swaps that slot with the hotbar slot (or the offhand). */
    public static boolean key(GridView.Placed p, double mx, double my, int key, int scan) {
        if (!usable() || !carried().isEmpty()) {
            return false;
        }
        int slot = slotAt(p, mx, my);
        if (slot < 0) {
            return false;
        }
        var o = Minecraft.getInstance().options;
        if (o.keySwapOffhand.matches(key, scan)) {
            click(slot, 40, ClickType.SWAP);
            return true;
        }
        for (int i = 0; i < 9; i++) {
            if (o.keyHotbarSlots[i].matches(key, scan)) {
                click(slot, i, ClickType.SWAP);
                return true;
            }
        }
        return false;
    }

    /**
     * Before the Holo Grid hands over (it closes, another screen opens, a machine is operated): an item on the cursor or in the crafting
     * grid goes back into the inventory, through Minecraft's own close of the inventory menu, as when the E screen closes.
     */
    public static void leaving() {
        dragging = false;
        DRAG.clear();
        pickedThisPress = false;
        origin = -1;
        lastSlot = -1;
        lastMs = 0;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || p.containerMenu != p.inventoryMenu || mc.getConnection() == null) {
            return;
        }
        boolean holds = !p.inventoryMenu.getCarried().isEmpty() || !p.inventoryMenu.getCraftSlots().isEmpty();
        if (holds) {
            mc.getConnection().send(new ServerboundContainerClosePacket(p.inventoryMenu.containerId));
        }
    }
}
