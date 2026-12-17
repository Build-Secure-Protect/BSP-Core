package com.mrgregles.bsp_core.client;

import com.mrgregles.bsp_core.network.RiftLogPacket;
import com.mrgregles.bsp_core.riftchest.RiftChestMenu;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

import java.util.List;

/**
 * The Rift Chest's screen, look A (Tank Column) of the mock-ups (tools/preview/rift_chest_concepts.html): a dark panel with the team's
 * store (27 to 54 slots) and the inventory below, as a vanilla chest's, and a key column on the right: ITEMS and LOG, then the log's
 * page keys. The LOG view takes the store's place: one line per put, take or spill, newest first, with who and how long ago. With
 * tanks, a column per tank stands between the store and the keys. Drawn in code, no texture; text fitted with the Cash Machine helpers.
 */
public class RiftChestScreen extends AbstractContainerScreen<RiftChestMenu> {
    static final int EDGE = 0xFF2E353D, PANEL = 0xFF1B1F24, HI = 0xFF3A434D, SLOT = 0xFF0F1215, SLOT_HI = 0xFF2A3139, INK = 0xFFE7EAEE,
            DIM = 0xFF8D97A3, TQ = 0xFF19D3B0, TQ_INK = 0xFF06231E, AMBER = 0xFFF2B544, RED = 0xFFE0473A;
    /** The key column: left edge, key size, gap between keys of one group. */
    static final int KEY_W = 38, KEY_H = 14, KEY_GAP = 3, LINE_H = 10, ICON = 9;
    /** A log line's age column ("now", "23h", "365d") and the most its name may take, in pixels. */
    static final int AGE_W = 24, NAME_W = 44;
    private static final Component ITEMS = Component.translatable("gui.bsp_core.rift.items"), LOG = Component.translatable("gui.bsp_core.rift.log"),
            EMPTY_LOG = Component.translatable("gui.bsp_core.rift.log_empty");

    private static List<RiftLogPacket.Line> log = List.of();
    private static List<com.mrgregles.bsp_core.network.RiftTanksPacket.Tank> tanks = List.of();
    private boolean showLog;
    private int page;

    public RiftChestScreen(RiftChestMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        this.imageWidth = keysX() + KEY_W + 6;
        this.imageHeight = RiftChestMenu.imageHeight(menu.rows());
        this.inventoryLabelY = RiftChestMenu.inventoryY(menu.rows()) - 11;
        log = List.of();
        tanks = List.of();
    }

    /** The key column: right of the store, or right of the tanks when the store has any. */
    private int keysX() {
        return menu.tanks() > 0 ? RiftChestMenu.tankX(menu.tanks()) + 2 : 180;
    }

    /** The server's tanks for this screen. */
    public static void receiveTanks(List<com.mrgregles.bsp_core.network.RiftTanksPacket.Tank> list) {
        tanks = List.copyOf(list);
    }

    private int iconY() {
        return RiftChestMenu.tankY() + RiftChestMenu.tankHeight(menu.rows()) + 24;
    }

    /** One tank: its gauge filled with the fluid's own texture and tint, a pale rim on its level, quarter marks; the IN/OUT and LOCK icons under its slot. */
    private void drawTank(GuiGraphics g, int i) {
        int x = leftPos + RiftChestMenu.tankX(i), y = topPos + RiftChestMenu.tankY(), h = RiftChestMenu.tankHeight(menu.rows());
        g.fill(x, y, x + 18, y + h, SLOT);
        var t = i < tanks.size() ? tanks.get(i) : null;
        if (t != null && !t.fluid().isEmpty() && t.capacity() > 0) {
            int f = (int) Math.min(h - 2, (long) (h - 2) * t.fluid().getAmount() / t.capacity());
            var ext = net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions.of(t.fluid().getFluid());
            var sprite = Minecraft.getInstance().getTextureAtlas(net.minecraft.world.inventory.InventoryMenu.BLOCK_ATLAS).apply(ext.getStillTexture(t.fluid()));
            int tint = ext.getTintColor(t.fluid());
            com.mojang.blaze3d.systems.RenderSystem.setShaderColor(((tint >> 16) & 0xFF) / 255f, ((tint >> 8) & 0xFF) / 255f, (tint & 0xFF) / 255f, 1f);
            for (int dy = 0; dy < f; dy += 16) {
                int part = Math.min(16, f - dy);
                g.enableScissor(x + 1, y + h - 1 - dy - part, x + 17, y + h - 1 - dy);
                g.blit(x + 1, y + h - 1 - dy - 16, 0, 16, 16, sprite);
                g.disableScissor();
            }
            com.mojang.blaze3d.systems.RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
            g.fill(x + 1, y + h - 1 - f, x + 17, y + h - f, 0x60FFFFFF);
        }
        for (int q = 1; q < 4; q++) {
            g.fill(x + 14, y + h * q / 4, x + 17, y + h * q / 4 + 1, EDGE);
        }
        int iy = topPos + iconY();
        boolean out = t != null && t.out(), locked = t != null && t.locked();
        g.fill(x, iy, x + ICON, iy + ICON, HI); // IN/OUT: an arrow up into the tank above (teal) or down out of it (amber)
        int c = out ? AMBER : TQ;
        g.fill(x + 4, iy + 2, x + 5, iy + 7, c);
        if (!out) {
            g.fill(x + 3, iy + 3, x + 6, iy + 4, c);
            g.fill(x + 2, iy + 4, x + 7, iy + 5, c);
        } else {
            g.fill(x + 3, iy + 5, x + 6, iy + 6, c);
            g.fill(x + 2, iy + 4, x + 7, iy + 5, c);
        }
        int lx = x + ICON; // LOCK: a padlock, amber when on; the two icons together are the tank's width
        g.fill(lx, iy, lx + ICON, iy + ICON, HI);
        int lc = locked ? AMBER : DIM;
        g.fill(lx + 2, iy + 4, lx + 7, iy + 8, lc);
        g.fill(lx + 3, iy + 2, lx + 4, iy + 4, lc);
        g.fill(lx + 5, iy + 2, lx + 6, iy + 4, lc);
        g.fill(lx + 3, iy + 1, lx + 6, iy + 2, lc);
    }

    @Override
    protected void renderTooltip(GuiGraphics g, int mx, int my) {
        if (menu.getCarried().isEmpty()) {
            for (int i = 0; i < menu.tanks(); i++) {
                int x = leftPos + RiftChestMenu.tankX(i), y = topPos + RiftChestMenu.tankY(), h = RiftChestMenu.tankHeight(menu.rows()), iy = topPos + iconY();
                var t = i < tanks.size() ? tanks.get(i) : null;
                if (t != null && over(mx, my, x, y, 18, h)) {
                    java.util.List<Component> lines = new java.util.ArrayList<>();
                    if (t.fluid().isEmpty()) {
                        var lf = t.lockedFluid().isEmpty() ? null : net.minecraftforge.registries.ForgeRegistries.FLUIDS.getValue(new net.minecraft.resources.ResourceLocation(t.lockedFluid()));
                        lines.add(lf == null ? Component.translatable("gui.bsp_core.rift.tank_empty") : lf.getFluidType().getDescription());
                    } else {
                        lines.add(t.fluid().getDisplayName());
                    }
                    lines.add(Component.translatable("gui.bsp_core.rift.tank_amount", String.format(java.util.Locale.ROOT, "%,d", t.fluid().getAmount()), String.format(java.util.Locale.ROOT, "%,d", t.capacity()))
                            .withStyle(net.minecraft.ChatFormatting.GRAY));
                    g.renderComponentTooltip(font, lines, mx, my);
                    return;
                }
                if (t != null && over(mx, my, x, iy, ICON, ICON)) {
                    boolean plasma = com.mrgregles.bsp_core.riftchest.RiftTank.isPlasma(t.fluid()) || "bsp_core:wave_plasma".equals(t.lockedFluid()); // a locked plasma tank run dry too
                    g.renderTooltip(font, font.split(Component.translatable(t.out() ? plasma ? "gui.bsp_core.rift.tank_out_plasma" : "gui.bsp_core.rift.tank_out"
                            : plasma ? "gui.bsp_core.rift.tank_in_plasma" : "gui.bsp_core.rift.tank_in"), 180), mx, my);
                    return;
                }
                if (t != null && over(mx, my, x + ICON, iy, ICON, ICON)) {
                    g.renderTooltip(font, font.split(Component.translatable(t.locked() ? "gui.bsp_core.rift.tank_lock_on" : "gui.bsp_core.rift.tank_lock_off"), 180), mx, my);
                    return;
                }
            }
        }
        super.renderTooltip(g, mx, my);
    }

    /** The server's log for this screen (newest last as sent). */
    public static void receiveLog(List<RiftLogPacket.Line> lines) {
        log = List.copyOf(lines);
    }

    private int linesPerPage() {
        return Math.max(1, menu.rows() * 18 / LINE_H);
    }

    private int pages() {
        return Math.max(1, (log.size() + linesPerPage() - 1) / linesPerPage());
    }

    private int keyY(int i) {
        return RiftChestMenu.SLOT_Y - 1 + i * (KEY_H + KEY_GAP);
    }

    /** The page keys sit apart from ITEMS and LOG: they do a different job. */
    private int pageKeysY() {
        return keyY(2) + 6;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        renderBackground(g);
        super.render(g, mouseX, mouseY, partial);
        renderTooltip(g, mouseX, mouseY);
    }

    private void key(GuiGraphics g, int x, int y, int w, Component label, boolean on, boolean live) {
        g.fill(x, y, x + w, y + KEY_H, on ? TQ : live ? HI : SLOT);
        int tw = font.width(label);
        g.drawString(font, label, x + (w - tw) / 2, y + 3, on ? TQ_INK : live ? INK : DIM, false);
    }

    @Override
    protected void renderBg(GuiGraphics g, float partial, int mouseX, int mouseY) {
        int x = leftPos, y = topPos, w = imageWidth, h = imageHeight;
        g.fill(x, y, x + w, y + h, EDGE);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, PANEL);
        g.fill(x + 1, y + 1, x + w - 1, y + 2, HI);
        g.fill(x + 7, y + 13, x + 7 + 162, y + 14, TQ); // a teal rule under the title, the store's colour
        for (Slot s : menu.slots) {
            if (!s.isActive()) {
                continue;
            }
            int sx = x + s.x - 1, sy = y + s.y - 1;
            g.fill(sx, sy, sx + 18, sy + 18, SLOT);
            g.fill(sx + 1, sy + 17, sx + 18, sy + 18, SLOT_HI);
            g.fill(sx + 17, sy + 1, sx + 18, sy + 17, SLOT_HI);
        }
        for (int i = 0; i < menu.tanks(); i++) {
            drawTank(g, i);
        }
        int kx = x + keysX();
        key(g, kx, y + keyY(0), KEY_W, ITEMS, !showLog, true);
        key(g, kx, y + keyY(1), KEY_W, LOG, showLog, true);
        if (showLog) {
            int py = y + pageKeysY(), half = (KEY_W - KEY_GAP) / 2;
            key(g, kx, py, half, Component.literal("▲"), false, page > 0);
            key(g, kx + half + KEY_GAP, py, half, Component.literal("▼"), false, page < pages() - 1);
            CashMachine.fit(g, font, (page + 1) + " / " + pages(), kx, py + KEY_H + 3, KEY_W, DIM);
            drawLog(g, x + 7, y + RiftChestMenu.SLOT_Y - 1, 162, menu.rows() * 18);
        }
    }

    /** The log, newest first, a page at a time: sign, the item's icon at half size, how many and what, then who and how long ago. */
    private void drawLog(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, SLOT);
        if (log.isEmpty()) {
            CashMachine.wrap(g, font, EMPTY_LOG, x + 4, y + 4, w - 8, DIM);
            return;
        }
        int per = linesPerPage();
        for (int i = 0; i < per; i++) {
            int idx = log.size() - 1 - (page * per + i);
            if (idx < 0) {
                break;
            }
            RiftLogPacket.Line l = log.get(idx);
            int ly = y + 1 + i * LINE_H;
            boolean staff = l.kind() == 4 || l.kind() == 5; // a staff tool's change: amber, named as staff
            String sign = l.kind() == 1 || l.kind() == 5 ? "-" : l.kind() == 2 ? "!" : "+";
            g.drawString(font, sign, x + 2, ly + 1, staff || l.kind() == 1 ? AMBER : l.kind() == 2 ? RED : TQ, false);
            g.pose().pushPose();
            g.pose().translate(x + 9, ly, 0);
            g.pose().scale(0.5f, 0.5f, 1f);
            g.renderItem(l.item(), 0, 0);
            g.pose().popPose();
            String what = l.count() + " " + l.item().getHoverName().getString();
            String by = l.kind() == 2 ? Component.translatable("gui.bsp_core.rift.log_raid").getString()
                    : l.kind() == 3 ? (l.who().isEmpty() ? Component.translatable("gui.bsp_core.rift.log_pipe_any").getString()
                    : Component.translatable("gui.bsp_core.rift.log_pipe", l.who()).getString())
                    : staff ? Component.translatable("gui.bsp_core.rift.log_staff", l.who()).getString() : l.who();
            // the age in a column of its own at the right; the name and the item cut with "..." rather than shrunk, so they stay readable
            int ageRight = x + w - 2, nameRight = ageRight - AGE_W - 4;
            CashMachine.fitRight(g, font, age(l.ageSeconds()), ageRight, ly + 1, AGE_W, DIM);
            String name = CashMachine.cut(font, by, NAME_W);
            int nameLeft = nameRight - font.width(name);
            g.drawString(font, name, nameLeft, ly + 1, staff ? AMBER : DIM, false);
            g.drawString(font, CashMachine.cut(font, what, nameLeft - 4 - (x + 19)), x + 19, ly + 1, INK, false);
        }
    }

    static String age(long s) {
        return s < 60 ? Component.translatable("gui.bsp_core.rift.age_now").getString()
                : s < 3600 ? Component.translatable("gui.bsp_core.rift.age_m", s / 60).getString()
                : s < 86_400 ? Component.translatable("gui.bsp_core.rift.age_h", s / 3600).getString()
                : Component.translatable("gui.bsp_core.rift.age_d", s / 86_400).getString();
    }

    private static boolean over(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        for (int i = 0; i < menu.tanks() && button == 0; i++) {
            int tx = leftPos + RiftChestMenu.tankX(i), iy = topPos + iconY();
            int id = over(mx, my, tx, iy, ICON, ICON) ? RiftChestMenu.BUTTON_OUT + i : over(mx, my, tx + ICON, iy, ICON, ICON) ? RiftChestMenu.BUTTON_LOCK + i : -1;
            if (id >= 0 && Minecraft.getInstance().gameMode != null) {
                Minecraft.getInstance().gameMode.handleInventoryButtonClick(menu.containerId, id);
                return true;
            }
        }
        int x = leftPos + keysX();
        if (button == 0 && over(mx, my, x, topPos + keyY(0), KEY_W, KEY_H) && showLog) {
            setView(false);
            return true;
        }
        if (button == 0 && over(mx, my, x, topPos + keyY(1), KEY_W, KEY_H) && !showLog) {
            setView(true);
            return true;
        }
        if (button == 0 && showLog) {
            int py = topPos + pageKeysY(), half = (KEY_W - KEY_GAP) / 2;
            if (over(mx, my, x, py, half, KEY_H) && page > 0) {
                page--;
                return true;
            }
            if (over(mx, my, x + half + KEY_GAP, py, half, KEY_H) && page < pages() - 1) {
                page++;
                return true;
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    private void setView(boolean toLog) {
        showLog = toLog;
        page = 0;
        menu.showLog(toLog);
        Minecraft mc = Minecraft.getInstance();
        if (mc.gameMode != null) {
            mc.gameMode.handleInventoryButtonClick(menu.containerId, toLog ? RiftChestMenu.BUTTON_LOG : RiftChestMenu.BUTTON_ITEMS);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        String team = menu.teamName();
        Component head = team.isEmpty() ? title : Component.translatable("gui.bsp_core.rift.title", title, team);
        CashMachine.fit(g, font, head.getString(), 8, 4, 162, INK);
        g.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, DIM, false);
    }
}
