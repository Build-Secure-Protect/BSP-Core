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
 * page keys. The LOG view takes the store's place: one line per put, take or spill, newest first, with who and how long ago. The tank
 * column joins with the tanks (task EC-6). Drawn in code, no texture; text fitted with the Cash Machine helpers.
 */
public class RiftChestScreen extends AbstractContainerScreen<RiftChestMenu> {
    static final int EDGE = 0xFF2E353D, PANEL = 0xFF1B1F24, HI = 0xFF3A434D, SLOT = 0xFF0F1215, SLOT_HI = 0xFF2A3139, INK = 0xFFE7EAEE,
            DIM = 0xFF8D97A3, TQ = 0xFF19D3B0, TQ_INK = 0xFF06231E, AMBER = 0xFFF2B544, RED = 0xFFE0473A;
    /** The key column: left edge, key size, gap between keys of one group. */
    static final int KEYS_X = 180, KEY_W = 38, KEY_H = 14, KEY_GAP = 3, LINE_H = 10;
    private static final Component ITEMS = Component.translatable("gui.bsp_core.rift.items"), LOG = Component.translatable("gui.bsp_core.rift.log"),
            EMPTY_LOG = Component.translatable("gui.bsp_core.rift.log_empty");

    private static List<RiftLogPacket.Line> log = List.of();
    private boolean showLog;
    private int page;

    public RiftChestScreen(RiftChestMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        this.imageWidth = KEYS_X + KEY_W + 6;
        this.imageHeight = RiftChestMenu.imageHeight(menu.rows());
        this.inventoryLabelY = RiftChestMenu.inventoryY(menu.rows()) - 11;
        log = List.of();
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
        key(g, x + KEYS_X, y + keyY(0), KEY_W, ITEMS, !showLog, true);
        key(g, x + KEYS_X, y + keyY(1), KEY_W, LOG, showLog, true);
        if (showLog) {
            int py = y + pageKeysY(), half = (KEY_W - KEY_GAP) / 2;
            key(g, x + KEYS_X, py, half, Component.literal("▲"), false, page > 0);
            key(g, x + KEYS_X + half + KEY_GAP, py, half, Component.literal("▼"), false, page < pages() - 1);
            CashMachine.fit(g, font, (page + 1) + " / " + pages(), x + KEYS_X, py + KEY_H + 3, KEY_W, DIM);
            drawLog(g, x + 7, y + RiftChestMenu.SLOT_Y - 1, 162, menu.rows() * 18);
        }
    }

    /** The log, newest first, a page at a time: sign, the item's icon at half size, how many and what, then who and how long ago. */
    private void drawLog(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, SLOT);
        if (log.isEmpty()) {
            g.drawWordWrap(font, EMPTY_LOG, x + 4, y + 4, w - 8, DIM);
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
            String sign = l.kind() == 1 ? "-" : l.kind() == 2 ? "!" : "+";
            g.drawString(font, sign, x + 2, ly + 1, l.kind() == 1 ? AMBER : l.kind() == 2 ? RED : TQ, false);
            g.pose().pushPose();
            g.pose().translate(x + 9, ly, 0);
            g.pose().scale(0.5f, 0.5f, 1f);
            g.renderItem(l.item(), 0, 0);
            g.pose().popPose();
            String what = l.count() + " " + l.item().getHoverName().getString();
            String by = l.kind() == 2 ? Component.translatable("gui.bsp_core.rift.log_raid").getString()
                    : l.kind() == 3 ? (l.who().isEmpty() ? Component.translatable("gui.bsp_core.rift.log_pipe_any").getString()
                    : Component.translatable("gui.bsp_core.rift.log_pipe", l.who()).getString()) : l.who();
            String who = by + " · " + age(l.ageSeconds());
            int whoW = Math.min(font.width(who), 64);
            CashMachine.fit(g, font, what, x + 19, ly + 1, w - 19 - whoW - 6, INK);
            CashMachine.fit(g, font, who, x + w - 2 - whoW, ly + 1, whoW, DIM);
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
        int x = leftPos + KEYS_X;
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
