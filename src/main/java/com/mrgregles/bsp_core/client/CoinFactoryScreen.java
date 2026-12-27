package com.mrgregles.bsp_core.client;

import com.mrgregles.bsp_core.BSPConfig;
import com.mrgregles.bsp_core.coin.CoinFactoryBlockEntity;
import com.mrgregles.bsp_core.coin.CoinFactoryMenu;
import com.mrgregles.bsp_core.coin.CoinTier;
import com.mrgregles.bsp_core.registry.ModItems;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Shatter Coin Factory screen, "Floor Plan" layout: the machine seen from above. Each lane is one
 * slice, in the same left-to-right order as the blocks seen from the front: blank slot at the back
 * (top), a bar that fills toward the front as the coin is pressed, coin tray at the front (bottom),
 * then one pip per Motivator. A lane framed red needs a blank or RF, orange has a full tray. Under
 * the lanes: the shared RF gauge with its intake, the power switch and the owner line.
 */
public class CoinFactoryScreen extends AbstractContainerScreen<CoinFactoryMenu> implements ScreenFit.Fitted {
    private static final int BG = 0xF010151C, SLOT_BG = 0xFF0C0E12, DIM = 0xFF2A2F3A, GHOST = 0xA010151C;
    private static final int TQ = 0xFF19D3B0, IN = 0xFF3A8BFF, OUT = 0xFFFF8A3A, VIO = 0xFFB58CFF, BAD = 0xFFD63B2F, GOLD = 0xFFFFD23A, MUTED = 0x9AA3B5;
    private static final int LANE_TOP = 20, LANE_BOTTOM = 102, BAR_TOP = 50, BAR_H = 22, HELD_Y = 53, PIP_Y = 95, GAUGE_X = 14, GAUGE_Y = 108, POWER_X = 274, POWER_Y = 104, POWER_W = 38, POWER_H = 16;
    /** 0 = off, 1 = on; eased toward the real state every frame so the knob slides. */
    private float powerAnim = -1f;
    /** Operator-only demo switch, in the free space left of the player inventory. */
    private static final int DEMO_X = 10, DEMO_Y = CoinFactoryMenu.INV_Y + 2;

    public CoinFactoryScreen(CoinFactoryMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = CoinFactoryMenu.WIDTH;
        this.imageHeight = CoinFactoryMenu.INV_Y + 82;
        this.inventoryLabelX = CoinFactoryMenu.INV_X;
        this.inventoryLabelY = CoinFactoryMenu.INV_Y - 11;
    }

    private static boolean over(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private int laneLeft(int lane) {
        return CoinFactoryMenu.laneX(lane, menu.sliceCount()) - 6;
    }

    private boolean anyBlocked() {
        for (int i = 0; i < menu.sliceCount(); i++) {
            if (menu.state(i) != CoinFactoryBlockEntity.STATE_PRESSING) {
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (over(mx, my, leftPos + POWER_X, topPos + POWER_Y, POWER_W, POWER_H)) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, CoinFactoryMenu.BTN_POWER);
            return true;
        }
        if (OperatorDemo.over(mx, my, leftPos + DEMO_X, topPos + DEMO_Y)) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, CoinFactoryMenu.BTN_DEMO);
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        int x = leftPos, y = topPos, n = menu.sliceCount();
        g.fill(x - 1, y - 1, x + imageWidth + 1, y + imageHeight + 1, TQ);
        g.fill(x, y, x + imageWidth, y + imageHeight, BG);

        // lanes
        for (int i = 0; i < n; i++) {
            int lx = x + laneLeft(i), sx = lx + 6, state = menu.state(i);
            boolean re = menu.repressing(i); // a re-press shows in violet: its frame and its bar
            int frame = state == CoinFactoryBlockEntity.STATE_TRAY_FULL ? OUT : state == CoinFactoryBlockEntity.STATE_PRESSING ? (re ? VIO : DIM) : BAD;
            g.fill(lx, y + LANE_TOP, lx + 28, y + LANE_BOTTOM, frame);
            g.fill(lx + 1, y + LANE_TOP + 1, lx + 27, y + LANE_BOTTOM - 1, SLOT_BG);
            // the press: the coin it holds, with its edge filling round it; an empty bar when it holds none
            CoinTier tier = menu.jobTier(i);
            if (tier == null) {
                g.fill(sx + 4, y + BAR_TOP, sx + 12, y + BAR_TOP + BAR_H, DIM);
            } else {
                float p = Mth.clamp(menu.progress(i), 0, 1);
                ring(g, sx - 2, y + HELD_Y - 2, p, p >= 1f ? OUT : re ? VIO : TQ);
                ItemStack coin = new ItemStack(re || p >= 0.5f ? tier.coin() : ModItems.BLANKS.get(tier).get());
                g.renderFakeItem(coin, sx, y + HELD_Y);
                g.renderItemDecorations(font, coin, sx, y + HELD_Y, "1");
            }
            for (int k = 0; k < CoinFactoryBlockEntity.MOTIVATOR_CELLS; k++) {
                g.fill(sx + k * 6, y + PIP_Y, sx + k * 6 + 4, y + PIP_Y + 4, k < menu.motivators(i) ? VIO : DIM);
            }
        }

        // slots: blue blanks, orange trays, with a faint blank in empty blank slots
        for (int i = 0; i < menu.slots.size(); i++) {
            Slot slot = menu.slots.get(i);
            int edge = i >= n * 2 ? 0xFF3A3F4B : i % 2 == 0 ? IN : OUT;
            g.fill(x + slot.x - 1, y + slot.y - 1, x + slot.x + 17, y + slot.y + 17, edge);
            g.fill(x + slot.x, y + slot.y, x + slot.x + 16, y + slot.y + 16, SLOT_BG);
            if (i < n * 2 && i % 2 == 0 && !slot.hasItem()) {
                g.renderFakeItem(new ItemStack(ModItems.BLANKS.get(CoinTier.COPPER).get()), x + slot.x, y + slot.y);
                g.fill(RenderType.guiGhostRecipeOverlay(), x + slot.x, y + slot.y, x + slot.x + 16, y + slot.y + 16, GHOST);
            }
        }

        // shared RF gauge
        int lit = Math.round(12 * Mth.clamp(menu.energy() / (float) menu.energyCapacity(), 0, 1));
        for (int i = 0; i < 12; i++) {
            g.fill(x + GAUGE_X + 30 + i * 9, y + GAUGE_Y - 1, x + GAUGE_X + 37 + i * 9, y + GAUGE_Y + 7, i < lit ? GOLD : DIM);
        }

        // power switch
        float target = menu.enabled() ? 1f : 0f;
        powerAnim = powerAnim < 0 ? target : powerAnim + (target - powerAnim) * Math.min(1f, 0.35f * (1f + partialTick));
        int px = x + POWER_X, py = y + POWER_Y, colour = powerAnim > 0.5f ? TQ : BAD;
        g.fill(px - 1, py - 1, px + POWER_W + 1, py + POWER_H + 1, colour);
        g.fill(px, py, px + POWER_W, py + POWER_H, SLOT_BG);
        g.fill(px + 4, py + 6, px + POWER_W - 4, py + POWER_H - 6, DIM);
        g.fill(px + 4, py + 6, px + 4 + Math.round((POWER_W - 8) * powerAnim), py + POWER_H - 6, colour);
        int kx = px + 2 + Math.round((POWER_W - 16) * powerAnim);
        g.fill(kx, py + 2, kx + 12, py + POWER_H - 2, 0xFFC9CED8);
        g.fill(kx + 1, py + 3, kx + 11, py + POWER_H - 3, 0xFF8A909C);
        g.fill(kx + 5, py + 4, kx + 7, py + POWER_H - 4, colour);
        OperatorDemo.draw(g, font, x + DEMO_X, y + DEMO_Y, menu.getFactory() != null && menu.getFactory().isDemo(), mouseX, mouseY);
    }

    /** A 20 px square edge, 2 px thick, filled clockwise from the middle of its top to {@code p}. */
    private static void ring(GuiGraphics g, int x, int y, float p, int colour) {
        g.fill(x, y, x + 20, y + 20, DIM);
        int left = Math.round(80 * p), n = Math.min(left, 10);
        g.fill(x + 10, y, x + 10 + n, y + 2, colour);
        n = Mth.clamp(left - 10, 0, 20);
        g.fill(x + 18, y, x + 20, y + n, colour);
        n = Mth.clamp(left - 30, 0, 20);
        g.fill(x + 20 - n, y + 18, x + 20, y + 20, colour);
        n = Mth.clamp(left - 50, 0, 20);
        g.fill(x, y + 20 - n, x + 2, y + 20, colour);
        n = Mth.clamp(left - 70, 0, 10);
        g.fill(x, y, x + n, y + 2, colour);
        g.fill(x + 2, y + 2, x + 18, y + 18, SLOT_BG);
    }

    private void small(GuiGraphics g, Component text, int x, int y, int colour) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(0.75f, 0.75f, 1f);
        g.drawString(font, text, 0, 0, colour, false);
        g.pose().popPose();
    }

    /** {@link #small}, shrunk further when wider than {@code maxW} (a long owner name with the team's part of the summary). */
    private void small(GuiGraphics g, Component text, int x, int y, int maxW, int colour) {
        float scale = Math.min(0.75f, (float) maxW / Math.max(1, font.width(text)));
        g.pose().pushPose();
        g.pose().translate(x, y + (6 - 8 * scale) / 2f, 0);
        g.pose().scale(scale, scale, 1f);
        g.drawString(font, text, 0, 0, colour, false);
        g.pose().popPose();
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        int n = menu.sliceCount();
        g.drawString(font, title.getString().toUpperCase(Locale.ROOT), 10, 8, TQ & 0xFFFFFF, false);
        String state = !menu.enabled() ? "off" : anyBlocked() ? "attention" : "working";
        Component st = Component.translatable("gui.bsp_core.hud." + state);
        g.drawString(font, st, imageWidth - 10 - font.width(st), 8, state.equals("working") ? TQ & 0xFFFFFF : 0xFF6B5C, false);

        int motivators = 0, plasma = 0, held = 0;
        for (int i = 0; i < n; i++) {
            held += menu.jobTier(i) == null ? 0 : 1;
            String num = String.valueOf(i + 1);
            g.drawString(font, num, laneLeft(i) + 14 - font.width(num) / 2, LANE_TOP + 2, MUTED, false);
            motivators += menu.motivators(i);
            plasma += menu.plasmaRate(i);
        }

        if (held > 0) {
            int from = 10 + font.width(title.getString().toUpperCase(Locale.ROOT)) + 8, to = imageWidth - 10 - font.width(st) - 6;
            small(g, Component.translatable(held == 1 ? "gui.bsp_core.factory.held_one" : "gui.bsp_core.factory.held", held), from, 9, to - from, GOLD & 0xFFFFFF);
        }

        g.drawString(font, Component.translatable("gui.bsp_core.hud.rf"), GAUGE_X, GAUGE_Y, MUTED, false);
        // plasma arriving at the slices' injectors: one cell per 100 mB/t, beside the RF gauge
        // (the RF intake is in the RF gauge's tooltip: the row has no room for it beside the plasma cells and the power label)
        int ION = 0xFF4CB2FA, px = GAUGE_X + 144;
        Component plasmaLabel = Component.translatable("gui.bsp_core.factory.plasma_label");
        g.drawString(font, plasmaLabel, px, GAUGE_Y, plasma > 0 ? ION & 0xFFFFFF : MUTED, false);
        int lit = Math.min(6, Math.round(plasma / 100f)), cx = px + font.width(plasmaLabel) + 4;
        for (int i = 0; i < 6; i++) {
            g.fill(cx + i * 7, GAUGE_Y - 1, cx + 5 + i * 7, GAUGE_Y + 7, i < lit ? ION : DIM); // ends clear of the POWER label
        }
        Component power = Component.translatable("gui.bsp_core.hud.power");
        small(g, power, POWER_X - 4 - Math.round(font.width(power) * 0.75f), POWER_Y + 5, MUTED);

        CoinFactoryBlockEntity factory = menu.getFactory();
        String owner = factory == null || factory.getOwnerName().isEmpty() ? "-" : factory.getOwnerName();
        int team = menu.ownerTeamSize();
        small(g, team > 1
                ? Component.translatable("gui.bsp_core.factory.summary_team", owner, n, CoinFactoryBlockEntity.MAX_SLICES, menu.ownedCount(), menu.ownerCap(), team, motivators)
                : Component.translatable("gui.bsp_core.factory.summary", owner, n, CoinFactoryBlockEntity.MAX_SLICES, menu.ownedCount(), menu.ownerCap(), motivators),
                GAUGE_X, GAUGE_Y + 14, imageWidth - 2 * GAUGE_X, MUTED);
        g.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, MUTED, false);
    }

    private List<Component> laneTip(int lane) {
        List<Component> tip = new ArrayList<>();
        tip.add(Component.translatable("gui.bsp_core.factory.lane", lane + 1));
        CoinTier tier = menu.jobTier(lane);
        if (tier != null) {
            tip.add(Component.translatable("gui.bsp_core.factory." + (menu.progress(lane) >= 1f ? "held_done" : menu.repressing(lane) ? "held_repress" : "held_making"),
                    Component.translatable("tier.bsp_core." + tier.key)).withStyle(net.minecraft.ChatFormatting.YELLOW));
        }
        switch (menu.state(lane)) {
            case CoinFactoryBlockEntity.STATE_NEEDS_BLANK -> tip.add(Component.translatable("gui.bsp_core.factory.need.blank"));
            case CoinFactoryBlockEntity.STATE_NEEDS_RF -> tip.add(Component.translatable("gui.bsp_core.factory.need.rf_short"));
            case CoinFactoryBlockEntity.STATE_TRAY_FULL -> tip.add(Component.translatable("gui.bsp_core.factory.need.output"));
            case CoinFactoryBlockEntity.STATE_REDSTONE -> tip.add(Component.translatable("gui.bsp_core.factory.redstone"));
            case CoinFactoryBlockEntity.STATE_OVER_CAP -> tip.add(Component.translatable("gui.bsp_core.factory.over_cap"));
            case CoinFactoryBlockEntity.STATE_TRAY_OTHER_TEAM -> tip.add(Component.translatable("gui.bsp_core.factory.need.output_team"));
            case CoinFactoryBlockEntity.STATE_COIN_DONE -> tip.add(Component.translatable("gui.bsp_core.factory.coin_done"));
            default -> {
                if (tier != null && menu.repressing(lane)) {
                    tip.add(Component.translatable("gui.bsp_core.factory.left", duration(menu.remainingSeconds(lane))));
                    tip.add(Component.translatable("gui.bsp_core.factory.repress_note").withStyle(net.minecraft.ChatFormatting.GRAY));
                } else if (tier != null) {
                    tip.add(Component.translatable("gui.bsp_core.factory.left", duration(menu.remainingSeconds(lane))));
                } else {
                    tip.add(Component.translatable("gui.bsp_core.factory.starting"));
                }
            }
        }
        if (tier != null) {
            tip.add(Component.literal(Math.round(menu.progress(lane) * 100) + "%"));
        }
        int m = menu.motivators(lane);
        Number cut = BSPConfig.levelValue(BSPConfig.getOr(BSPConfig.FACTORY_MOTIVATOR_REDUCTIONS, List.<Number>of()), m, (Number) 0.0);
        tip.add(Component.translatable("gui.bsp_core.factory.motivators", m, Math.round(cut.doubleValue() * 100)));
        int pr = menu.plasmaRate(lane);
        if (pr > 0) {
            tip.add(Component.translatable("gui.bsp_core.factory.plasma", pr, String.format("%.1f", menu.plasmaFactor(lane))));
        }
        return tip;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        super.render(g, mouseX, mouseY, partialTick);
        renderTooltip(g, mouseX, mouseY);
        int x = leftPos, y = topPos;
        if (hoveredSlot == null || (!hoveredSlot.hasItem() && menu.getCarried().isEmpty())) {
            for (int i = 0; i < menu.sliceCount(); i++) {
                if (over(mouseX, mouseY, x + laneLeft(i), y + LANE_TOP, 28, LANE_BOTTOM - LANE_TOP)) {
                    List<Component> tip = laneTip(i);
                    if (hoveredSlot != null) {
                        int index = menu.slots.indexOf(hoveredSlot);
                        tip.add(Component.translatable(index % 2 == 0 ? "gui.bsp_core.factory.slot.input" : "gui.bsp_core.factory.slot.output"));
                    }
                    g.renderComponentTooltip(font, tip, mouseX, mouseY);
                }
            }
        }
        if (over(mouseX, mouseY, x + GAUGE_X, y + GAUGE_Y - 2, 140, 11)) {
            g.renderComponentTooltip(font, List.of(Component.translatable("gui.bsp_core.factory.energy",
                    String.format("%,d", menu.energy()), String.format("%,d", menu.energyCapacity())),
                    Component.translatable("gui.bsp_core.factory.intake", String.format("%,d", menu.intake()), menu.cables())), mouseX, mouseY);
        }
        if (over(mouseX, mouseY, x + POWER_X, y + POWER_Y, POWER_W, POWER_H)) {
            g.renderTooltip(font, Component.translatable("gui.bsp_core.hud.power_tip"), mouseX, mouseY);
        }
        if (OperatorDemo.over(mouseX, mouseY, x + DEMO_X, y + DEMO_Y)) {
            g.renderTooltip(font, Component.translatable("gui.bsp_core.demo.tip"), mouseX, mouseY);
        }
    }

    public static String duration(long seconds) {
        long d = seconds / 86400, h = (seconds % 86400) / 3600, m = (seconds % 3600) / 60, s = seconds % 60;
        if (d > 0) return d + "d " + h + "h " + m + "m";
        if (h > 0) return h + "h " + m + "m " + s + "s";
        return m + "m " + s + "s";
    }

    @Override
    public int panelWidth() {
        return imageWidth;
    }

    @Override
    public int panelHeight() {
        return imageHeight;
    }
}
