package com.mrgregles.bsp_core.client;

import com.mrgregles.bsp_core.BSPConfig;
import com.mrgregles.bsp_core.network.BSPNetwork;
import com.mrgregles.bsp_core.network.VaultAccessPacket;
import com.mrgregles.bsp_core.network.VaultAccessViewPacket;
import com.mrgregles.bsp_core.registry.ModItems;
import com.mrgregles.bsp_core.vault.CoinVaultBlockEntity;
import com.mrgregles.bsp_core.vault.CoinVaultMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Locale;

/**
 * Coin Vault screen, "Tabbed Vault" layout in the Holo HUD style with a gold accent.
 * <ul>
 *   <li><b>Storage</b>: the 27 coin slots of one vault block, arrows to page through a joined
 *       vault, and the interest strip with its Redeem button.</li>
 *   <li><b>Access</b>: the owner's team with its switch on the left, the players added by name on the right.</li>
 *   <li><b>Security</b>: the lock level and the alarm, each bought with a specific coin.</li>
 * </ul>
 * A player without access gets the locked view instead: what picking the lock takes, and the button to start.
 */
public class CoinVaultScreen extends AbstractContainerScreen<CoinVaultMenu> implements ScreenFit.Fitted {
    private static final int BG = 0xF010151C, SLOT_BG = 0xFF0C0E12, DIM = 0xFF2A2F3A, GOLD = 0xFFFFD23A, TQ = 0xFF19D3B0, BAD = 0xFFD63B2F, MUTED = 0x9AA3B5,
            TEXT = 0xE6EAF2, HOVER = 0xFF3A3210;
    private static final int X0 = CoinVaultMenu.SLOT_X, RIGHT = X0 + 162, TAB_Y = 20, TAB_W = 39, TAB_H = 13, TAB_GAP = 2, BODY_Y = 37,
            STRIP_Y = 107, BTN_X = RIGHT - 50, BTN_W = 50, BTN_H = 18;
    private static final String[] TABS = {"storage", "access", "security", "interest"};
    /** The INTEREST tab's columns: XP, Tetrium, Illyrium. */
    private static final int[] COLS = {X0 + 50, X0 + 86, X0 + 128};
    /** The Access tab: two boxes side by side, five names each, or four and a key to the next ones. */
    private static final int BOX_W = 79, BOX_H = 68, BOX2 = X0 + 83, NAMES_Y = BODY_Y + 17, NAME_H = 10, SW_X = X0 + 53, SW_Y = BODY_Y + 3, SW_W = 22, SW_H = 10;
    @Nullable
    private EditBox nameBox;
    private int teamPage, namePage;
    /** The server's answer to the last thing done on the Access tab. */
    @Nullable
    private Component note;
    private boolean noteBad;

    public CoinVaultScreen(CoinVaultMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = CoinVaultMenu.WIDTH;
        this.imageHeight = menu.locked() ? CoinVaultMenu.LOCKED_HEIGHT : CoinVaultMenu.HEIGHT;
        this.inventoryLabelX = X0;
        this.inventoryLabelY = CoinVaultMenu.INV_Y - 11;
    }

    @Override
    protected void init() {
        super.init();
        if (!menu.locked()) {
            nameBox = new EditBox(font, leftPos + X0 + 4, topPos + STRIP_Y + 5, 100, 10, tr("add_hint"));
            nameBox.setMaxLength(16);
            nameBox.setBordered(false);
            nameBox.setHint(tr("add_hint").withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
            addRenderableWidget(nameBox);
            setTab(menu.tab);
        }
    }

    // ------------------------------------------------------------------ state

    @Nullable
    private CoinVaultBlockEntity vault() {
        return menu.vault();
    }

    private boolean manager() {
        return vault() != null && vault().mayManage(minecraft.player);
    }

    private boolean owner() {
        return vault() != null && vault().isOwner(minecraft.player);
    }

    private boolean canAfford(@Nullable ItemStack cost) {
        return cost != null && (minecraft.player.isCreative() || minecraft.player.getInventory().countItem(cost.getItem()) >= cost.getCount());
    }

    private boolean anyDue() {
        return menu.dueXp() + menu.dueTetrium() + menu.dueIllyrium() + menu.duePrizes() > 0;
    }

    private static boolean over(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private void press(int id) {
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
    }

    private static String clock(int seconds) {
        return String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
    }

    private static int pickSeconds(int lock) {
        return BSPConfig.getOr(BSPConfig.VAULT_LOCKPICK_SECONDS, 120) + lock * BSPConfig.getOr(BSPConfig.VAULT_LOCK_LEVEL_SECONDS, 60);
    }

    private void setTab(int tab) {
        menu.tab = tab;
        note = null;
        if (nameBox != null) {
            nameBox.setVisible(tab == CoinVaultMenu.TAB_ACCESS && manager());
            nameBox.setFocused(false);
        }
    }

    private void addName() {
        if (nameBox != null && !nameBox.getValue().isBlank()) {
            BSPNetwork.CHANNEL.sendToServer(new VaultAccessPacket(nameBox.getValue().trim()));
        }
    }

    /** What the server says about the owner's team and who is online, and its answer to a name or the switch. */
    public static void receive(VaultAccessViewPacket msg) {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.screen instanceof CoinVaultScreen s && s.menu.containerId == msg.menu()) {
            s.menu.access = msg;
            if (msg.note() != null) {
                s.note = msg.note();
                s.noteBad = msg.bad();
                if (!msg.bad() && s.nameBox != null) {
                    s.nameBox.setValue("");
                }
            }
        }
    }

    private boolean hasTeam() {
        return menu.access != null && !menu.access.team().isEmpty();
    }

    /** How many of {@code n} names one page shows: five, or four beside the key when there are more. */
    private static int perPage(int n) {
        return n > 5 ? 4 : 5;
    }

    private static int page(int page, int n) {
        return page * perPage(n) < n ? page : 0;
    }

    // ------------------------------------------------------------------ input

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int x = leftPos, y = topPos;
        CoinVaultBlockEntity v = vault();
        if (menu.locked()) {
            if (menu.pickState() == 0 && over(mx, my, x + 38, y + 92, 120, BTN_H)) {
                press(CoinVaultMenu.BTN_PICK);
                return true;
            }
            return super.mouseClicked(mx, my, button);
        }
        for (int i = 0; i < TABS.length; i++) {
            if (over(mx, my, x + X0 + i * (TAB_W + TAB_GAP), y + TAB_Y, TAB_W, TAB_H)) {
                setTab(i);
                return true;
            }
        }
        if (menu.tab == CoinVaultMenu.TAB_ACCESS && v != null) {
            int mates = menu.access == null ? 0 : menu.access.mates().size(), names = v.accessList().size();
            if (mates > 5 && over(mx, my, x + X0 + 2, y + NAMES_Y + 40, BOX_W - 4, NAME_H)) {
                teamPage = page(teamPage + 1, mates);
                return true;
            }
            if (names > 5 && over(mx, my, x + BOX2 + 2, y + NAMES_Y + 40, BOX_W - 4, NAME_H)) {
                namePage = page(namePage + 1, names);
                return true;
            }
        }
        if (menu.tab == CoinVaultMenu.TAB_STORAGE) {
            if (menu.pages() > 1 && over(mx, my, x + X0, y + BODY_Y, 12, 10)) {
                press(CoinVaultMenu.BTN_PREV);
                return true;
            }
            if (menu.pages() > 1 && over(mx, my, x + RIGHT - 12, y + BODY_Y, 12, 10)) {
                press(CoinVaultMenu.BTN_NEXT);
                return true;
            }
            if (owner() && anyDue() && over(mx, my, x + BTN_X, y + STRIP_Y, BTN_W, BTN_H)) {
                press(CoinVaultMenu.BTN_REDEEM);
                return true;
            }
        } else if (menu.tab == CoinVaultMenu.TAB_INTEREST) {
            if (owner() && anyDue() && over(mx, my, x + BTN_X, y + STRIP_Y, BTN_W, BTN_H)) {
                press(CoinVaultMenu.BTN_REDEEM);
                return true;
            }
        } else if (menu.tab == CoinVaultMenu.TAB_ACCESS && v != null && manager()) {
            int n = v.accessList().size(), first = page(namePage, n) * perPage(n);
            for (int i = first; i < Math.min(n, first + perPage(n)); i++) {
                if (over(mx, my, x + BOX2 + BOX_W - 12, y + NAMES_Y - 1 + (i - first) * NAME_H, 11, NAME_H)) {
                    note = null;
                    press(CoinVaultMenu.BTN_REMOVE + i);
                    return true;
                }
            }
            if (hasTeam() && over(mx, my, x + SW_X, y + SW_Y, SW_W, SW_H)) {
                press(CoinVaultMenu.BTN_TEAM);
                return true;
            }
            if (over(mx, my, x + BTN_X, y + STRIP_Y, BTN_W, BTN_H)) {
                addName();
                return true;
            }
        } else if (menu.tab == CoinVaultMenu.TAB_SECURITY && v != null && manager()) {
            if (over(mx, my, x + BTN_X, y + BODY_Y + 6, BTN_W, BTN_H) && canAfford(CoinVaultBlockEntity.lockCost(v.lockLevel()))) {
                press(CoinVaultMenu.BTN_LOCK);
                return true;
            }
            if (over(mx, my, x + BTN_X, y + BODY_Y + 34, BTN_W, BTN_H) && canAfford(CoinVaultBlockEntity.alarmCost(v.alarmLevel()))) {
                press(CoinVaultMenu.BTN_ALARM);
                return true;
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (nameBox != null && nameBox.isFocused() && key != 256) {
            if (key == 257 || key == 335) {
                addName();
                return true;
            }
            nameBox.keyPressed(key, scan, mods);
            return true; // typing a name must not trigger the inventory key
        }
        return super.keyPressed(key, scan, mods);
    }

    // ------------------------------------------------------------------ drawing

    private void small(GuiGraphics g, Component text, int x, int y, int colour) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(0.75f, 0.75f, 1f);
        g.drawString(font, text, 0, 0, colour, false);
        g.pose().popPose();
    }

    private static net.minecraft.network.chat.MutableComponent tr(String key, Object... args) {
        return Component.translatable("gui.bsp_core.vault." + key, args);
    }

    private void button(GuiGraphics g, int x, int y, int w, Component label, boolean enabled, int mouseX, int mouseY) {
        boolean hover = enabled && over(mouseX, mouseY, x, y, w, BTN_H);
        g.fill(x, y, x + w, y + BTN_H, enabled ? GOLD : DIM);
        g.fill(x + 1, y + 1, x + w - 1, y + BTN_H - 1, hover ? HOVER : SLOT_BG);
        g.drawString(font, label, x + w / 2 - font.width(label) / 2, y + 5, enabled ? GOLD & 0xFFFFFF : 0x6B7385, false);
    }

    /** Small text shrunk further to fit {@code max} pixels, as the cash machine screens do. */
    private void fit(GuiGraphics g, Component text, int x, int y, int colour, int max) {
        int w = font.width(text);
        float k = w <= 0 ? 0.75f : Math.max(0.5f, Math.min(0.75f, max / (float) w));
        g.pose().pushPose();
        g.pose().translate(x, y + Math.round((0.75f - k) * 4), 0);
        g.pose().scale(k, k, 1f);
        g.drawString(font, text, 0, 0, colour, false);
        g.pose().popPose();
    }

    /** A number with its decimals only when it has some: 2, 1.5, 0.67. */
    private static String num(double d) {
        if (Math.abs(d - Math.rint(d)) < 1e-6) {
            return Long.toString(Math.round(d));
        }
        if (Math.abs(d * 10 - Math.rint(d * 10)) < 1e-6) {
            return String.format(Locale.ROOT, "%.1f", d);
        }
        return String.format(Locale.ROOT, "%.2f", d);
    }

    /** The interest steps for the ladder: the coin value where each starts (0 first) and its multiplier, from the server's config. */
    private record Ladder(int[] at, double[] mult) {
        int current(int value) {
            int c = 0;
            for (int i = 0; i < at.length; i++) {
                if (value >= at[i]) {
                    c = i;
                }
            }
            return c;
        }
    }

    private static Ladder ladder() {
        List<? extends Integer> steps = BSPConfig.getOr(BSPConfig.VAULT_STEP_VALUES, List.of(32, 128, 512));
        List<? extends Number> mults = BSPConfig.getOr(BSPConfig.VAULT_STEP_MULTIPLIERS, List.of(1.5, 2.0, 3.0));
        // in step order, as the server's multiplier() reads them; at most five steps fit beside x1
        List<int[]> order = new java.util.ArrayList<>();
        for (int i = 0; i < Math.min(steps.size(), mults.size()); i++) {
            order.add(new int[]{steps.get(i), i});
        }
        order.sort(java.util.Comparator.comparingInt(o -> o[0]));
        int n = Math.min(5, order.size());
        int[] at = new int[n + 1];
        double[] mult = new double[n + 1];
        mult[0] = 1.0;
        for (int i = 0; i < n; i++) {
            at[i + 1] = order.get(i)[0];
            mult[i + 1] = mults.get(order.get(i)[1]).doubleValue();
        }
        return new Ladder(at, mult);
    }

    private static int segW(int n) {
        return (162 - 2 * (n - 1)) / n;
    }

    /** The most prize pips that fit left of Redeem; more waiting than that shows as a count. */
    private static final int MAX_PIPS = 7;

    private void pips(GuiGraphics g, int x, int y, int lit, int max) {
        for (int i = 0; i < max; i++) {
            g.fill(x + i * 9, y, x + i * 9 + 7, y + 7, i < lit ? GOLD : DIM);
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        super.render(g, mouseX, mouseY, partialTick);
        renderTooltip(g, mouseX, mouseY);
        if (!menu.locked() && menu.tab == CoinVaultMenu.TAB_ACCESS && hasTeam() && over(mouseX, mouseY, leftPos + X0, topPos + BODY_Y, SW_X - X0 - 2, 15)) {
            g.renderComponentTooltip(font, List.of(Component.literal(menu.access.team()), tr(menu.access.letIn() ? "team_tip_on" : "team_tip_off").withStyle(net.minecraft.ChatFormatting.GRAY)), mouseX, mouseY);
        }
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        int x = leftPos, y = topPos;
        g.fill(x - 1, y - 1, x + imageWidth + 1, y + imageHeight + 1, GOLD);
        g.fill(x, y, x + imageWidth, y + imageHeight, BG);
        CoinVaultBlockEntity v = vault();
        if (menu.locked()) {
            if (menu.pickState() == 1) {
                float done = 1f - menu.pickLeft() / (float) menu.pickTotal();
                g.fill(x + X0, y + 96, x + RIGHT, y + 104, DIM);
                g.fill(x + X0, y + 96, x + X0 + Math.round(162 * Mth.clamp(done, 0, 1)), y + 104, GOLD);
            } else {
                button(g, x + 38, y + 92, 120, tr(menu.pickState() == 2 ? "busy" : "pick"), menu.pickState() == 0, mouseX, mouseY);
            }
            pips(g, x + X0 + 40, y + 41, v == null ? 0 : v.lockLevel(), CoinVaultBlockEntity.MAX_LOCK);
            return;
        }
        // tabs
        for (int i = 0; i < TABS.length; i++) {
            int tx = x + X0 + i * (TAB_W + TAB_GAP);
            boolean on = menu.tab == i;
            g.fill(tx, y + TAB_Y, tx + TAB_W, y + TAB_Y + TAB_H, on ? GOLD : DIM);
            g.fill(tx + 1, y + TAB_Y + 1, tx + TAB_W - 1, y + TAB_Y + TAB_H - (on ? 0 : 1), on ? BG : SLOT_BG);
        }
        // slots: vault slots gold-edged on the Storage tab, player inventory always
        for (int i = 0; i < menu.slots.size(); i++) {
            Slot slot = menu.slots.get(i);
            if (!slot.isActive()) {
                continue;
            }
            g.fill(x + slot.x - 1, y + slot.y - 1, x + slot.x + 17, y + slot.y + 17, i < CoinVaultBlockEntity.SLOTS ? 0xFF6B5A1E : 0xFF3A3F4B);
            g.fill(x + slot.x, y + slot.y, x + slot.x + 16, y + slot.y + 16, SLOT_BG);
        }
        if (menu.tab == CoinVaultMenu.TAB_STORAGE) {
            // interest: how full it is against its cap
            g.fill(x + X0, y + STRIP_Y + 20, x + BTN_X - 6, y + STRIP_Y + 23, DIM);
            g.fill(x + X0, y + STRIP_Y + 20, x + X0 + Math.round((BTN_X - 6 - X0) * Mth.clamp(menu.fill(), 0, 1)), y + STRIP_Y + 23, menu.fill() >= 1f ? BAD : GOLD);
            button(g, x + BTN_X, y + STRIP_Y, BTN_W, tr("redeem"), owner() && anyDue(), mouseX, mouseY);
        } else if (menu.tab == CoinVaultMenu.TAB_INTEREST) {
            Ladder l = ladder();
            int n = l.at().length, w = segW(n), cur = l.current(menu.totalValue());
            for (int i = 0; i < n; i++) {
                int sx = x + X0 + i * (w + 2);
                g.fill(sx, y + 48, sx + w, y + 59, i == cur ? GOLD : DIM);
                g.fill(sx + 1, y + 49, sx + w - 1, y + 58, i == cur ? HOVER : SLOT_BG);
            }
            g.fill(x + X0, y + 79, x + RIGHT, y + 80, DIM);
            int most = BSPConfig.getOr(BSPConfig.VAULT_PRIZE_MAX_WAITING, 6);
            if (most <= MAX_PIPS) {
                for (int i = 0; i < most; i++) {
                    int px = x + COLS[0] + i * 8;
                    g.fill(px, y + 110, px + 6, y + 116, i < menu.duePrizes() ? TQ : DIM);
                    if (i >= menu.duePrizes()) {
                        g.fill(px + 1, y + 111, px + 5, y + 115, SLOT_BG);
                    }
                }
            }
            button(g, x + BTN_X, y + STRIP_Y, BTN_W, tr("redeem"), owner() && anyDue(), mouseX, mouseY);
        } else if (menu.tab == CoinVaultMenu.TAB_ACCESS && v != null) {
            for (int bx : new int[]{X0, BOX2}) {
                g.fill(x + bx, y + BODY_Y, x + bx + BOX_W, y + BODY_Y + BOX_H, DIM);
                g.fill(x + bx + 1, y + BODY_Y + 1, x + bx + BOX_W - 1, y + BODY_Y + BOX_H - 1, SLOT_BG);
            }
            if (hasTeam()) {
                boolean on = menu.access.letIn();
                int sx = x + SW_X, sy = y + SW_Y, knob = on ? sx + SW_W - 11 : sx + 1;
                g.fill(sx, sy, sx + SW_W, sy + SW_H, on ? TQ : 0xFF3A4150);
                g.fill(sx + 1, sy + 1, sx + SW_W - 1, sy + SW_H - 1, on ? 0xFF0F5B4D : DIM);
                g.fill(knob, sy + 1, knob + 10, sy + SW_H - 1, on ? TQ : manager() ? 0xFF9AA3B5 : 0xFF555C6B);
            }
            if (manager()) {
                g.fill(x + X0, y + STRIP_Y, x + X0 + 108, y + STRIP_Y + BTN_H, DIM);
                g.fill(x + X0 + 1, y + STRIP_Y + 1, x + X0 + 107, y + STRIP_Y + BTN_H - 1, SLOT_BG);
                button(g, x + BTN_X, y + STRIP_Y, BTN_W, tr("add"), nameBox != null && !nameBox.getValue().isBlank(), mouseX, mouseY);
            }
        } else if (menu.tab == CoinVaultMenu.TAB_SECURITY && v != null) {
            pips(g, x + X0 + 34, y + BODY_Y + 4, v.lockLevel(), CoinVaultBlockEntity.MAX_LOCK);
            pips(g, x + X0 + 34, y + BODY_Y + 36, v.alarmLevel(), CoinVaultBlockEntity.MAX_ALARM);
            ItemStack lock = CoinVaultBlockEntity.lockCost(v.lockLevel()), alarm = CoinVaultBlockEntity.alarmCost(v.alarmLevel());
            button(g, x + BTN_X, y + BODY_Y + 6, BTN_W, tr(lock == null ? "max" : "upgrade"), manager() && canAfford(lock), mouseX, mouseY);
            button(g, x + BTN_X, y + BODY_Y + 34, BTN_W, tr(alarm == null ? "fitted" : "fit"), manager() && canAfford(alarm), mouseX, mouseY);
        }
    }

    /** Draws "icon x n" for a price, right-aligned to end at {@code right}. */
    private void price(GuiGraphics g, @Nullable ItemStack cost, int right, int y) {
        if (cost == null) {
            return;
        }
        boolean free = minecraft.player.isCreative();
        String text = free ? tr("free").getString() : "x" + cost.getCount();
        int w = font.width(text);
        g.drawString(font, text, right - w, y + 4, free ? TQ & 0xFFFFFF : canAfford(cost) ? TEXT : BAD & 0xFFFFFF, false);
        if (!free) {
            g.renderItem(cost, right - w - 18, y);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        CoinVaultBlockEntity v = vault();
        g.drawString(font, title.getString().toUpperCase(Locale.ROOT), 10, 8, GOLD & 0xFFFFFF, false);
        if (v != null) {
            Component own = tr("owner", v.getOwnerName());
            small(g, own, imageWidth - 10 - Math.round(font.width(own) * 0.75f), 10, MUTED);
        }
        if (menu.locked()) {
            g.drawString(font, tr("locked"), X0, 24, BAD & 0xFFFFFF, false);
            g.drawString(font, tr("lock"), X0, 41, TEXT, false);
            int lock = v == null ? 0 : v.lockLevel();
            g.drawString(font, tr("pick_time", clock(pickSeconds(lock))), X0, 54, TEXT, false);
            small(g, tr("share", Math.round(BSPConfig.getOr(BSPConfig.VAULT_LOCKPICK_SHARE, 0.25) * 100)), X0, 68, MUTED);
            small(g, tr("stay", BSPConfig.getOr(BSPConfig.VAULT_LOCKPICK_RADIUS, 4)), X0, 77, MUTED);
            if (menu.pickState() == 1) {
                Component left = tr("picking", clock(menu.pickLeft()));
                g.drawString(font, left, imageWidth / 2 - font.width(left) / 2, 108, GOLD & 0xFFFFFF, false);
            }
            return;
        }
        for (int i = 0; i < TABS.length; i++) {
            Component label = tr("tab." + TABS[i]);
            float k = Math.min(0.75f, (TAB_W - 4) / (float) Math.max(1, font.width(label)));
            g.pose().pushPose();
            g.pose().translate(X0 + i * (TAB_W + TAB_GAP) + TAB_W / 2f - font.width(label) * k / 2f, TAB_Y + 4 + Math.round((0.75f - k) * 4), 0);
            g.pose().scale(k, k, 1f);
            g.drawString(font, label, 0, 0, menu.tab == i ? GOLD & 0xFFFFFF : MUTED, false);
            g.pose().popPose();
        }
        if (menu.tab != CoinVaultMenu.TAB_ACCESS) { // the answer to a name or the switch stands there
            g.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, MUTED, false);
        }
        if (menu.tab == CoinVaultMenu.TAB_STORAGE) {
            Component page = tr("page", menu.page() + 1, menu.pages());
            small(g, page, (X0 + RIGHT) / 2 - Math.round(font.width(page) * 0.375f), BODY_Y + 2, MUTED);
            if (menu.pages() > 1) {
                g.drawString(font, "<", X0 + 3, BODY_Y, GOLD & 0xFFFFFF, false);
                g.drawString(font, ">", RIGHT - 9, BODY_Y, GOLD & 0xFFFFFF, false);
            }
            small(g, tr("interest", menu.dueXp()), X0, STRIP_Y, anyDue() ? GOLD & 0xFFFFFF : MUTED);
            Component due = menu.duePrizes() > 0 ? tr("due_prizes", menu.dueTetrium(), menu.dueIllyrium(), menu.duePrizes()) : tr("due", menu.dueTetrium(), menu.dueIllyrium());
            fit(g, due, X0, STRIP_Y + 10, anyDue() ? GOLD & 0xFFFFFF : MUTED, BTN_X - 6 - X0);
        } else if (menu.tab == CoinVaultMenu.TAB_INTEREST) {
            interestLabels(g);
        } else if (menu.tab == CoinVaultMenu.TAB_ACCESS && v != null) {
            accessLabels(g, v);
        } else if (menu.tab == CoinVaultMenu.TAB_SECURITY && v != null) {
            ItemStack lock = CoinVaultBlockEntity.lockCost(v.lockLevel()), alarm = CoinVaultBlockEntity.alarmCost(v.alarmLevel());
            g.drawString(font, tr("lock"), X0, BODY_Y + 4, TEXT, false);
            small(g, tr("pick_time", clock(pickSeconds(v.lockLevel()))), X0, BODY_Y + 16, MUTED);
            if (lock != null) {
                small(g, tr("next", clock(pickSeconds(v.lockLevel() + 1))), X0, BODY_Y + 24, MUTED);
            }
            price(g, lock, BTN_X - 4, BODY_Y + 7);
            g.drawString(font, tr("alarm"), X0, BODY_Y + 36, TEXT, false);
            small(g, tr(v.alarmLevel() > 0 ? "alarm_on" : "alarm_off"), X0, BODY_Y + 48, MUTED);
            price(g, alarm, BTN_X - 4, BODY_Y + 35);
            small(g, tr("share", Math.round(BSPConfig.getOr(BSPConfig.VAULT_LOCKPICK_SHARE, 0.25) * 100)), X0, BODY_Y + 62, MUTED);
            small(g, tr("illyrium_rule", BSPConfig.getOr(BSPConfig.VAULT_ILLYRIUM_SAFE, 3)), X0, BODY_Y + 71, MUTED);
            small(g, tr(manager() ? "break_rule" : "access_owner_only"), X0, BODY_Y + 80, MUTED);
        }
    }

    /** The ACCESS tab's words: the team, the added players, and the server's last answer. */
    private void accessLabels(GuiGraphics g, CoinVaultBlockEntity v) {
        VaultAccessViewPacket a = menu.access;
        boolean on = a != null && a.letIn();
        small(g, tr("team"), X0 + 4, BODY_Y + 5, on ? TQ & 0xFFFFFF : MUTED);
        if (a != null) {
            int n = a.mates().size(), first = page(teamPage, n) * perPage(n);
            if (n == 0) {
                List<net.minecraft.util.FormattedCharSequence> lines = font.split(tr(hasTeam() ? "team_alone" : owner() ? "team_yours_none" : "team_owner_none"), Math.round((BOX_W - 8) / 0.75f));
                for (int i = 0; i < lines.size(); i++) {
                    g.pose().pushPose();
                    g.pose().translate(X0 + 4, NAMES_Y + i * 8, 0);
                    g.pose().scale(0.75f, 0.75f, 1f);
                    g.drawString(font, lines.get(i), 0, 0, MUTED, false);
                    g.pose().popPose();
                }
            }
            for (int i = first; i < Math.min(n, first + perPage(n)); i++) {
                VaultAccessViewPacket.Mate m = a.mates().get(i);
                person(g, m.name(), m.online(), on, X0 + 4, NAMES_Y + (i - first) * NAME_H, BOX_W - 14);
            }
            more(g, n, first, X0);
        }
        List<CoinVaultBlockEntity.Access> list = v.accessList();
        int n = list.size(), first = page(namePage, n) * perPage(n);
        small(g, tr("access_head", n, CoinVaultBlockEntity.MAX_ACCESS), BOX2 + 4, BODY_Y + 5, MUTED);
        for (int i = first; i < Math.min(n, first + perPage(n)); i++) {
            int ny = NAMES_Y + (i - first) * NAME_H;
            person(g, list.get(i).name(), a != null && a.online().contains(list.get(i).id()), true, BOX2 + 4, ny, BOX_W - 24);
            if (manager()) {
                g.drawString(font, "x", BOX2 + BOX_W - 9, ny - 1, 0xFF6B5C, false);
            }
        }
        if (n == 0) {
            small(g, tr("access_none"), BOX2 + 4, NAMES_Y, MUTED);
        }
        more(g, n, first, BOX2);
        Component line = note != null ? note : tr(!manager() ? "access_owner_only" : on ? "team_can" : "online_dot");
        fit(g, line, X0, STRIP_Y + (manager() ? 22 : 6), note == null ? MUTED : noteBad ? 0xFF6B5C : TQ & 0xFFFFFF, RIGHT - X0);
    }

    /** A name with its dot: green while online. {@code in}: whether they may open the vault. */
    private void person(GuiGraphics g, String name, boolean online, boolean in, int x, int y, int max) {
        g.fill(x, y + 1, x + 4, y + 5, online ? in ? TQ : 0xFF0F5B4D : 0xFF555C6B);
        fit(g, Component.literal(name), x + 7, y, !in ? 0x6B7385 : online ? TEXT : MUTED, max);
    }

    /** The key under a list of more than five names. */
    private void more(GuiGraphics g, int n, int first, int x) {
        if (n > 5) {
            int left = n - first - perPage(n);
            Component c = left > 0 ? tr("more", left) : tr("back");
            small(g, c, x + BOX_W - 5 - Math.round(font.width(c) * 0.75f), NAMES_Y + 41, GOLD & 0xFFFFFF);
        }
    }

    /** The INTEREST tab's words: the hoard and its step, the rates and what waits, and the prize rolls. */
    private void interestLabels(GuiGraphics g) {
        int value = menu.totalValue();
        small(g, tr("hoard"), X0, BODY_Y + 2, MUTED);
        Component worth = tr("hoard_value", value);
        small(g, worth, RIGHT - Math.round(font.width(worth) * 0.75f), BODY_Y + 2, TEXT);
        Ladder l = ladder();
        int n = l.at().length, w = segW(n), cur = l.current(value);
        for (int i = 0; i < n; i++) {
            int sx = X0 + i * (w + 2);
            Component m = Component.literal("×" + num(l.mult()[i]));
            fit(g, m, sx + w / 2 - Math.min(w - 4, Math.round(font.width(m) * 0.75f)) / 2, 51, i == cur ? GOLD & 0xFFFFFF : MUTED, w - 4);
            small(g, Component.literal(Integer.toString(l.at()[i])), sx, 62, i == cur ? TEXT : 0x6B7385);
        }
        fit(g, cur + 1 < n ? tr("next_step", l.at()[cur + 1] - value, num(l.mult()[cur + 1])) : tr("top_step", num(l.mult()[cur])), X0, 71, MUTED, 162);
        String[] heads = {"col.xp", "col.tetrium", "col.illyrium"};
        double[] rates = menu.dailyRates();
        int[] waiting = {menu.dueXp(), menu.dueTetrium(), menu.dueIllyrium()};
        for (int i = 0; i < 3; i++) {
            small(g, tr(heads[i]), COLS[i], 83, MUTED);
            small(g, Component.literal(num(rates[i])), COLS[i], 91, TEXT);
            small(g, Component.literal(Integer.toString(waiting[i])), COLS[i], 99, waiting[i] > 0 ? GOLD & 0xFFFFFF : MUTED);
        }
        small(g, tr("a_day"), X0, 91, MUTED);
        small(g, tr("waiting"), X0, 99, MUTED);
        small(g, tr("prize_rolls"), X0, 110, MUTED);
        int most = BSPConfig.getOr(BSPConfig.VAULT_PRIZE_MAX_WAITING, 6);
        if (most > MAX_PIPS) {
            small(g, tr("prize_count", menu.duePrizes(), most), COLS[0], 110, menu.duePrizes() > 0 ? TQ & 0xFFFFFF : MUTED);
        }
        int minutes = menu.nextRollMinutes();
        Component line = switch (menu.prizeState()) {
            case com.mrgregles.bsp_core.vault.VaultLedger.PRIZE_EARNING -> tr("prize_next", String.format(Locale.ROOT, "%d:%02d", Math.max(0, minutes) / 60, Math.max(0, minutes) % 60));
            case com.mrgregles.bsp_core.vault.VaultLedger.PRIZE_SHORT -> tr("prize_short", Math.max(0, BSPConfig.getOr(BSPConfig.VAULT_PRIZE_MIN_VALUE, 32) - menu.networkValue()));
            case com.mrgregles.bsp_core.vault.VaultLedger.PRIZE_ELSEWHERE -> tr("prize_elsewhere");
            case com.mrgregles.bsp_core.vault.VaultLedger.PRIZE_FULL -> tr("prize_full", most);
            case com.mrgregles.bsp_core.vault.VaultLedger.PRIZE_NETWORK -> tr("prize_network");
            default -> tr("prize_off");
        };
        fit(g, line, X0, 119, menu.prizeState() == com.mrgregles.bsp_core.vault.VaultLedger.PRIZE_EARNING ? TQ & 0xFFFFFF : MUTED, BTN_X - 4 - X0);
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
