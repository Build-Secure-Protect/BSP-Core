package com.mrgregles.bsp_core.client;

import com.mrgregles.bsp_core.network.BSPNetwork;
import com.mrgregles.bsp_core.network.RaidShopActionPacket;
import com.mrgregles.bsp_core.network.RaidShopPacket;
import com.mrgregles.bsp_core.raid.RaidGear;
import com.mrgregles.bsp_core.raid.RaidKit;
import com.mrgregles.bsp_core.raid.RaidPack;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The Raid Kit Shop's screen, the owner's pick 19A in BSP-Core's own style: a line of what waits for the player's next raid, one card
 * per raid kit (its items, price, BUY or BOUGHT · CANCEL), a strip of extraction packs below (NONE first), and the player's pieces and
 * coins. BUY asks once more, with the warning that raid kit gear is only for raids and leaving the server during one loses it and what
 * it cost. It only sells: signing up for a raid is at the arena's Raid Gate.
 */
public class RaidShopScreen extends Screen implements ScreenFit.Fitted {
    private static final int W = 360, H = 292, KIT_W = 112, KIT_H = 112, KITS = 3, PACK_W = 83, PACK_H = 64, PACKS = 4;
    private static final int BG = 0xF010151C, SLOT = 0xFF0C0E12, DIM = 0xFF2A2F3A, TQ = 0xFF19D3B0, GOLD = 0xFFFFD23A, AMBER = 0xFFF2B544, BAD = 0xFFD63B2F,
            MUTED = 0x9AA3B5, HINT = 0x6F7788, TEXT = 0xE6EAF2, HOVER = 0xFF1B2A30, OK = 0x58F29A;
    private static final long NOTE_MS = 6000;

    private record Hit(int x, int y, int w, int h, Runnable run) {}

    private final List<Hit> hits = new ArrayList<>();
    private final List<RaidKit> kits = new ArrayList<>();
    private final List<RaidPack> packs = new ArrayList<>();
    private RaidGear gear = new RaidGear();
    private boolean loading;
    private long pieces, coins;
    private int baseSlots = 13, kitPage, packPage;
    private Component note = Component.empty();
    private boolean noteOk = true;
    private long noteUntil;
    /** BUY was clicked: the kit or pack waiting for CONFIRM, or null. */
    @Nullable
    private RaidKit askKit;
    @Nullable
    private RaidPack askPack;
    @Nullable
    private ItemStack hoverStack;

    private RaidShopScreen() {
        super(Component.translatable("block.bsp_core.raid_kit_shop"));
    }

    public static void receive(RaidShopPacket msg) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof RaidShopScreen s) {
            s.take(msg);
        } else if (msg.open()) {
            RaidShopScreen s = new RaidShopScreen();
            s.take(msg);
            mc.setScreen(s);
        }
    }

    private void take(RaidShopPacket msg) {
        kits.clear();
        for (CompoundTag t : msg.kits()) {
            kits.add(RaidKit.load(t));
        }
        packs.clear();
        for (CompoundTag t : msg.packs()) {
            packs.add(RaidPack.load(t));
        }
        gear = RaidGear.load(msg.gear());
        loading = msg.gear().getBoolean("Loading");
        pieces = msg.pieces();
        coins = msg.coins();
        baseSlots = msg.baseSlots();
        if (!msg.note().getString().isEmpty()) {
            note = msg.note();
            noteOk = msg.ok();
            noteUntil = System.currentTimeMillis() + NOTE_MS;
        }
        // a confirm panel open on a kit or pack shows it as it stands now, and closes if it went
        if (askKit != null) {
            String id = askKit.id;
            askKit = kits.stream().filter(k -> k.id.equals(id)).findFirst().orElse(null);
        }
        if (askPack != null) {
            String id = askPack.id;
            askPack = packs.stream().filter(p -> p.id.equals(id)).findFirst().orElse(null);
        }
        kitPage = Math.min(kitPage, Math.max(0, (kits.size() - 1) / KITS));
        packPage = Math.min(packPage, Math.max(0, packs.size() / PACKS));
    }

    @Override
    public int panelWidth() {
        return W;
    }

    @Override
    public int panelHeight() {
        return H;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void removed() {
        BSPNetwork.CHANNEL.sendToServer(new RaidShopActionPacket(RaidShopActionPacket.Action.CLOSE, ""));
        super.removed();
    }

    private void send(RaidShopActionPacket.Action action, String id) {
        BSPNetwork.CHANNEL.sendToServer(new RaidShopActionPacket(action, id));
    }

    // ------------------------------------------------------------------ input

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button == 0) {
            for (int i = hits.size() - 1; i >= 0; i--) {
                Hit h = hits.get(i);
                if (mx >= h.x && mx < h.x + h.w && my >= h.y && my < h.y + h.h) {
                    h.run.run();
                    return true;
                }
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE && (askKit != null || askPack != null)) {
            askKit = null;
            askPack = null;
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    // ------------------------------------------------------------------ drawing helpers

    private static Component tr(String key, Object... args) {
        return Component.translatable("gui.bsp_core.raid." + key, args);
    }

    private static boolean over(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private void small(GuiGraphics g, Component text, int x, int y, int colour) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(0.75f, 0.75f, 1f);
        g.drawString(font, text, 0, 0, colour, false);
        g.pose().popPose();
    }

    private int smallWidth(Component text) {
        return Math.round(font.width(text) * 0.75f);
    }

    private void box(GuiGraphics g, int x, int y, int w, int h, int edge, int fill) {
        g.fill(x, y, x + w, y + h, edge);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, fill);
    }

    /** A key: an outlined box (filled with {@code colour} when {@code lit}), its label centred and fitted. */
    private void key(GuiGraphics g, int x, int y, int w, int h, Component label, boolean enabled, boolean lit, int colour, int mx, int my, Runnable run) {
        boolean hover = enabled && over(mx, my, x, y, w, h);
        box(g, x, y, w, h, enabled ? colour : DIM, lit ? colour : hover ? HOVER : SLOT);
        int c = lit ? 0x05070A : enabled ? colour & 0xFFFFFF : 0x4C5361;
        String s = label.getString();
        int tw = Math.min(font.width(s), w - 6);
        CashMachine.fit(g, font, s, x + (w - tw) / 2, y + (h - 8) / 2, w - 6, c);
        if (enabled) {
            hits.add(new Hit(x, y, w, h, run));
        }
    }

    private void slot(GuiGraphics g, int x, int y, ItemStack stack, int mx, int my) {
        box(g, x, y, 18, 18, DIM, SLOT);
        if (!stack.isEmpty()) {
            g.renderItem(stack, x + 1, y + 1);
            g.renderItemDecorations(font, stack, x + 1, y + 1);
            if (over(mx, my, x, y, 18, 18)) {
                hoverStack = stack;
            }
        }
    }

    private static String number(long n) {
        return String.format(Locale.ROOT, "%,d", n);
    }

    private static Component price(long price, boolean coins) {
        return price <= 0 ? tr("free") : coins ? tr("price_coins", number(price)) : tr("price_pieces", number(price));
    }

    // ------------------------------------------------------------------ drawing

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        renderBackground(g);
        hits.clear();
        hoverStack = null;
        int x = (width - W) / 2, y = (height - H) / 2;
        box(g, x - 1, y - 1, W + 2, H + 2, TQ, BG);
        g.drawString(font, tr("title"), x + 8, y + 7, TQ & 0xFFFFFF, false);
        waitingLine(g, x, y);
        if (askKit != null || askPack != null) {
            confirm(g, x, y, mx, my);
        } else {
            kitCards(g, x, y, mx, my);
            packStrip(g, x, y, mx, my);
            small(g, tr("you_have"), x + 8, y + 250, HINT);
            Component bal = tr("balance", number(pieces), number(coins));
            CashMachine.fit(g, font, bal.getString(), x + 8, y + 260, 290, TEXT);
            if (System.currentTimeMillis() < noteUntil) {
                CashMachine.fit(g, font, note.getString(), x + 8, y + 276, 290, noteOk ? OK : 0xFF8F86);
            }
        }
        key(g, x + W - 52, y + H - 22, 44, 14, tr("close"), true, false, MUTED | 0xFF000000, mx, my, this::onClose);
        super.render(g, mx, my, partial);
        if (hoverStack != null) {
            List<Component> lines = new ArrayList<>(getTooltipFromItem(Minecraft.getInstance(), hoverStack));
            lines.add(Component.translatable("tooltip.bsp_core.raid_kit").withStyle(s -> s.withColor(AMBER & 0xFFFFFF)));
            g.renderTooltip(font, lines, java.util.Optional.empty(), mx, my);
        }
    }

    private void waitingLine(GuiGraphics g, int x, int y) {
        box(g, x + 8, y + 20, W - 16, 14, 0xFF3A3320, SLOT);
        Component line;
        if (loading) {
            line = tr("waiting_loading");
        } else if (!gear.hasKit() && !gear.hasPack()) {
            line = tr("waiting_none");
        } else {
            String k = gear.hasKit() ? gear.kitName.toUpperCase(Locale.ROOT) : tr("no_kit").getString();
            String p = gear.hasPack() ? gear.packName.toUpperCase(Locale.ROOT) : tr("no_pack").getString();
            line = tr("waiting", k, p);
        }
        String s = CashMachine.cut(font, line.getString(), Math.round((W - 24) / 0.75f));
        small(g, Component.literal(s), x + 12, y + 24, gear.hasKit() || gear.hasPack() ? AMBER & 0xFFFFFF : MUTED);
    }

    private void kitCards(GuiGraphics g, int x, int y, int mx, int my) {
        int pages = Math.max(1, (kits.size() + KITS - 1) / KITS);
        if (kits.isEmpty()) {
            box(g, x + 8, y + 40, W - 16, KIT_H, DIM, SLOT);
            small(g, tr("no_kits"), x + 14, y + 46, MUTED);
        }
        for (int i = 0; i < KITS; i++) {
            int index = kitPage * KITS + i;
            if (index >= kits.size()) {
                break;
            }
            RaidKit k = kits.get(index);
            int cx = x + 8 + i * (KIT_W + 4), cy = y + 40;
            boolean bought = gear.kitId.equals(k.id);
            box(g, cx, cy, KIT_W, KIT_H, bought ? TQ : DIM, SLOT);
            g.drawString(font, CashMachine.cut(font, k.name.toUpperCase(Locale.ROOT), KIT_W - 8), cx + 4, cy + 4, bought ? AMBER & 0xFFFFFF : TEXT, false);
            for (int s = 0; s < Math.min(8, k.items.size()); s++) {
                ItemStack stack = s == 7 && k.items.size() > 8 ? ItemStack.EMPTY : k.items.get(s);
                slot(g, cx + 4 + (s % 4) * 18, cy + 16 + (s / 4) * 18, stack, mx, my);
                if (s == 7 && k.items.size() > 8) {
                    small(g, Component.literal("+" + (k.items.size() - 7)), cx + 4 + 3 * 18 + 4, cy + 16 + 18 + 6, MUTED);
                }
            }
            CashMachine.fit(g, font, price(k.price, k.coins).getString(), cx + 4, cy + 58, KIT_W - 8, k.coins ? GOLD & 0xFFFFFF : TEXT);
            small(g, tr("stacks", k.items.size()), cx + 4, cy + 70, HINT);
            if (!k.description.isEmpty()) {
                small(g, Component.literal(CashMachine.cut(font, k.description, Math.round((KIT_W - 8) / 0.75f))), cx + 4, cy + 79, MUTED);
            }
            if (bought) {
                key(g, cx + 4, cy + 93, KIT_W - 8, 14, tr("bought_cancel"), !loading, true, TQ, mx, my, () -> send(RaidShopActionPacket.Action.CANCEL_KIT, ""));
            } else {
                key(g, cx + 4, cy + 93, KIT_W - 8, 14, tr("buy"), !loading, false, TQ, mx, my, () -> askKit = k);
            }
        }
        if (pages > 1) {
            small(g, Component.literal((kitPage + 1) + " / " + pages), x + W - 84, y + 9, MUTED);
            key(g, x + W - 64, y + 5, 14, 12, Component.literal("◀"), kitPage > 0, false, TQ, mx, my, () -> kitPage--);
            key(g, x + W - 46, y + 5, 14, 12, Component.literal("▶"), kitPage < pages - 1, false, TQ, mx, my, () -> kitPage++);
        }
    }

    private void packStrip(GuiGraphics g, int x, int y, int mx, int my) {
        small(g, tr("packs_title"), x + 8, y + 160, HINT);
        // NONE first, then the packs, four cards a page
        List<RaidPack> cards = new ArrayList<>();
        cards.add(null);
        cards.addAll(packs);
        int pages = Math.max(1, (cards.size() + PACKS - 1) / PACKS);
        packPage = Math.min(packPage, pages - 1);
        for (int i = 0; i < PACKS; i++) {
            int index = packPage * PACKS + i;
            if (index >= cards.size()) {
                break;
            }
            RaidPack p = cards.get(index);
            int cx = x + 8 + i * (PACK_W + 4), cy = y + 172;
            boolean bought = p != null && gear.packId.equals(p.id), none = p == null;
            box(g, cx, cy, PACK_W, PACK_H, bought ? GOLD : DIM, SLOT);
            small(g, Component.literal(CashMachine.cut(font, none ? tr("none").getString() : p.name.toUpperCase(Locale.ROOT), Math.round((PACK_W - 8) / 0.75f))), cx + 4, cy + 4,
                    TEXT);
            g.pose().pushPose();
            g.pose().translate(cx + 4, cy + 13, 0);
            g.pose().scale(2f, 2f, 1f);
            g.drawString(font, Integer.toString(none ? baseSlots : p.slots), 0, 0, none ? MUTED : GOLD & 0xFFFFFF, false);
            g.pose().popPose();
            Component sub = tr("slots_price", none ? tr("free").getString() : price(p.price, false).getString());
            small(g, Component.literal(CashMachine.cut(font, sub.getString(), Math.round((PACK_W - 8) / 0.75f))), cx + 4, cy + 32, HINT);
            if (none) {
                small(g, tr(gear.hasPack() ? "none_hint" : "none_now"), cx + 4, cy + 49, gear.hasPack() ? HINT : MUTED);
            } else if (bought) {
                key(g, cx + 4, cy + 45, PACK_W - 8, 14, tr("bought_cancel"), !loading, true, GOLD, mx, my, () -> send(RaidShopActionPacket.Action.CANCEL_PACK, ""));
            } else {
                key(g, cx + 4, cy + 45, PACK_W - 8, 14, tr("buy"), !loading, false, TQ, mx, my, () -> askPack = p);
            }
        }
        if (pages > 1) {
            key(g, x + W - 46, y + 157, 14, 12, Component.literal("◀"), packPage > 0, false, TQ, mx, my, () -> packPage--);
            key(g, x + W - 28, y + 157, 14, 12, Component.literal("▶"), packPage < pages - 1, false, TQ, mx, my, () -> packPage++);
        }
    }

    /** BUY asked once more: what it costs, what is paid back, and the warning about leaving the server during the raid. */
    private void confirm(GuiGraphics g, int x, int y, int mx, int my) {
        int bx = x + 8, by = y + 44, bw = W - 16, bh = 190;
        box(g, bx, by, bw, bh, AMBER, SLOT);
        boolean isKit = askKit != null;
        String name = isKit ? askKit.name : askPack.name;
        Component cost = isKit ? price(askKit.price, askKit.coins) : price(askPack.price, false);
        g.drawString(font, CashMachine.cut(font, tr(isKit ? "ask_kit" : "ask_pack", name.toUpperCase(Locale.ROOT)).getString(), bw - 16), bx + 8, by + 8, AMBER & 0xFFFFFF, false);
        g.drawString(font, CashMachine.cut(font, tr("ask_cost", cost.getString()).getString(), bw - 16), bx + 8, by + 22, TEXT, false);
        int ty = by + 38;
        if (isKit) {
            for (int s = 0; s < Math.min(18, askKit.items.size()); s++) {
                slot(g, bx + 8 + (s % 9) * 18, ty + (s / 9) * 18, askKit.items.get(s), mx, my);
            }
            ty += askKit.items.size() > 9 ? 40 : 22;
        } else {
            ty += CashMachine.smallWrap(g, font, tr("ask_pack_what", askPack.slots, baseSlots), bx + 8, ty, bw - 16, MUTED) + 4;
        }
        if (isKit && gear.hasKit()) {
            ty += CashMachine.smallWrap(g, font, tr("ask_replaces", gear.kitName.toUpperCase(Locale.ROOT)), bx + 8, ty, bw - 16, MUTED) + 3;
        } else if (!isKit && gear.hasPack()) {
            ty += CashMachine.smallWrap(g, font, tr("ask_replaces", gear.packName.toUpperCase(Locale.ROOT)), bx + 8, ty, bw - 16, MUTED) + 3;
        }
        // the warning (owner's rule): the gear is only for raids; leaving the server during one loses it, with no refund
        box(g, bx + 6, ty + 2, bw - 12, 42, BAD, 0xFF1A0E10);
        CashMachine.smallWrap(g, font, tr(isKit ? "warn_kit" : "warn_pack"), bx + 11, ty + 7, bw - 22, 0xFF8F86);
        int ky = by + bh - 22;
        key(g, bx + 8, ky, 100, 16, tr("confirm"), !loading, true, TQ, mx, my, () -> {
            if (askKit != null) {
                send(RaidShopActionPacket.Action.BUY_KIT, askKit.id);
            } else if (askPack != null) {
                send(RaidShopActionPacket.Action.BUY_PACK, askPack.id);
            }
            askKit = null;
            askPack = null;
        });
        key(g, bx + 114, ky, 70, 16, tr("back"), true, false, MUTED | 0xFF000000, mx, my, () -> {
            askKit = null;
            askPack = null;
        });
        CashMachine.fit(g, font, tr("balance", number(pieces), number(coins)).getString(), bx + 192, ky + 4, bw - 200, MUTED);
    }
}
