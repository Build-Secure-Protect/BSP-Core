package com.mrgregles.bsp_core.client;

import com.mrgregles.bsp_core.network.RelocationSettingsEditPacket;
import com.mrgregles.bsp_core.network.RelocationSettingsPacket;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The BASE TELEPORTER page of the admin panel's SETTINGS tab (RL-14b, layout B picked 2026-12-19): a rail of six sections (size,
 * costs, charge, range, after a jump, servers and mods), one section at a time with a help line under each number. − and + step a
 * number (shift for bigger steps); gold is the default, violet a change. Changes wait in a draft until SAVE, which goes to every
 * server; DEFAULTS fills in the defaults. Moderators see it all with the keys greyed out. Drawn by {@link AdminScreen}.
 */
public final class RelocationAdminTab {
    interface Host {
        Font font();

        void addWidget(EditBox box);

        void send(RelocationSettingsEditPacket packet);

        /** Gives the screen's focus to {@code box}, so typing goes into it. */
        void focus(EditBox box);
    }

    private static final int W = 344, RAIL_X = 10, RAIL_Y = 44, RAIL_W = 82, RAIL_H = 15, DX = 102, ROW_Y = 60, ROW_H = 25, BOX_W = 48;
    private static final int DIM = 0xFF2A2F3A, SLOT = 0xFF0C0E12, VIO = 0xFFB58CFF, TQ = 0xFF19D3B0, GOLD = 0xFFFFD23A, OK = 0xFF58F29A, BAD = 0xFFD63B2F,
            MUTED = 0x9AA3B5, TEXT = 0xE6EAF2, OFF = 0x6B7385, HOVER = 0xFF2A2140, FILL = 0xFF2A2140;

    /** A number: its key (as the server's), unit, step, shift step, smallest, largest. */
    private record Num(String key, String unit, double step, double big, double min, double max) {}

    private static final Num[][] SECTIONS = {
            {new Num("maxBlocks", "", 10_000, 100_000, 1, 100_000_000), new Num("maxSide", " blocks", 16, 64, 4, 1024)},
            {new Num("fePerBlock", " FE", 100, 1000, 0, 1_000_000), new Num("mbPerBlock", " mB", 1, 10, 0, 1_000_000), new Num("blocksPerAnchor", "", 500, 5000, 1, 100_000_000)},
            {new Num("chargeBase", " s", 5, 30, 0, 3600), new Num("chargePerThousand", " s", 1, 10, 0, 3600), new Num("chargeMax", " s", 30, 300, 1, 36000),
                    new Num("chargeFloor", " s", 5, 30, 0, 3600)},
            {new Num("baseRange", " blocks", 100, 1000, 1, 1_000_000), new Num("rangePerUpgrade", " blocks", 100, 1000, 0, 1_000_000), new Num("rangeCap", " blocks", 500, 5000, 1, 10_000_000)},
            {new Num("cooldownMinutes", " min", 5, 60, 0, 43_200), new Num("keepDays", " days", 1, 7, 1, 3650)},
            {}};
    private static final String[] SECTION_KEYS = {"size", "costs", "charge", "range", "after", "lists"};
    private static final String SERVERS = "disabledServers", NOT_SAFE = "notSafeYet";

    private final Host host;
    @Nullable
    private RelocationSettingsPacket got;
    private CompoundTag draft = new CompoundTag();
    private int section;
    private boolean visible;
    /** The list a typed id goes into, or null when the add box is closed. */
    @Nullable
    private String adding;
    @Nullable
    private EditBox box;

    private record Hit(int x, int y, int w, int h, Runnable run) {}

    private final List<Hit> hits = new ArrayList<>();

    RelocationAdminTab(Host host) {
        this.host = host;
    }

    void init(int left, int top) {
        box = new EditBox(host.font(), left + DX + 4, top + 150, 150, 10, Component.empty());
        box.setMaxLength(64);
        box.setBordered(false);
        box.visible = false;
        host.addWidget(box);
    }

    void setVisible(boolean on) {
        visible = on;
        if (!on) {
            close();
        }
    }

    void refresh() {
        host.send(new RelocationSettingsEditPacket(null));
    }

    /** Asks for the page only when it has nothing yet: a window resize keeps the admin's unsaved changes (RL-16 U11). */
    void refreshIfEmpty() {
        if (got == null) {
            refresh();
        }
    }

    void take(RelocationSettingsPacket msg) {
        boolean keep = got != null && dirty() && !msg.ok(); // a refused save keeps the admin's draft
        got = msg;
        if (!keep) {
            draft = msg.values().copy();
        }
    }

    private boolean dirty() {
        return got != null && !got.values().equals(draft);
    }

    private boolean edit() {
        return got != null && got.canEdit();
    }

    private static Component tr(String key, Object... args) {
        return Component.translatable("gui.bsp_core.admin.reloc." + key, args);
    }

    private static boolean over(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private void small(GuiGraphics g, Component text, int x, int y, int colour) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(0.75f, 0.75f, 1f);
        g.drawString(host.font(), text, 0, 0, colour, false);
        g.pose().popPose();
    }

    /** Small text shrunk further when wider than {@code maxW} (RL-16: nothing runs past its place). */
    private void smallFit(GuiGraphics g, Component text, int x, int y, int maxW, int colour) {
        float k = Math.min(0.75f, maxW / (float) Math.max(1, host.font().width(text)));
        g.pose().pushPose();
        g.pose().translate(x, y + (0.75f - k) * 4, 0);
        g.pose().scale(k, k, 1f);
        g.drawString(host.font(), text, 0, 0, colour, false);
        g.pose().popPose();
    }

    private int sw(Component text) {
        return Math.round(host.font().width(text) * 0.75f);
    }

    private void key(GuiGraphics g, int x, int y, int w, int h, Component label, boolean on, int col, int mx, int my, Runnable run) {
        boolean hover = on && over(mx, my, x, y, w, h);
        g.fill(x, y, x + w, y + h, on ? col : DIM);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, hover ? HOVER : SLOT);
        small(g, label, x + w / 2 - sw(label) / 2, y + (h - 6) / 2, on ? col & 0xFFFFFF : OFF);
        if (on) {
            hits.add(new Hit(x, y, w, h, run));
        }
    }

    private static String number(double v, String unit) {
        return (v == Math.rint(v) ? String.format(Locale.ROOT, "%,d", (long) v) : String.format(Locale.ROOT, "%,.1f", v)) + unit;
    }

    private void step(Num n, int sign) {
        double s = Screen.hasShiftDown() ? n.big() : n.step();
        double v = Math.max(n.min(), Math.min(n.max(), draft.getDouble(n.key()) + sign * s));
        draft.putDouble(n.key(), v);
    }

    private List<String> list(String key) {
        List<String> out = new ArrayList<>();
        ListTag l = draft.getList(key, Tag.TAG_STRING);
        for (int i = 0; i < l.size(); i++) {
            out.add(l.getString(i));
        }
        return out;
    }

    private void setList(String key, List<String> values) {
        ListTag l = new ListTag();
        values.forEach(v -> l.add(StringTag.valueOf(v)));
        draft.put(key, l);
    }

    private void close() {
        adding = null;
        if (box != null) {
            box.setValue("");
            box.setFocused(false);
            box.visible = false;
        }
    }

    private void add() {
        if (adding == null || box == null) {
            return;
        }
        String v = box.getValue().trim();
        if (!v.isEmpty()) {
            List<String> l = list(adding);
            if (!l.contains(v)) {
                l.add(adding.equals(NOT_SAFE) ? v.toLowerCase(Locale.ROOT) : v);
                setList(adding, l);
            }
        }
        close();
    }

    void render(GuiGraphics g, int x, int y, int mx, int my) {
        hits.clear();
        if (got == null) {
            small(g, tr("loading"), x + RAIL_X, y + RAIL_Y, MUTED);
            return;
        }
        boolean edit = edit();
        for (int i = 0; i < SECTION_KEYS.length; i++) {
            int ry = y + RAIL_Y + i * (RAIL_H + 3), idx = i;
            boolean on = i == section;
            g.fill(x + RAIL_X, ry, x + RAIL_X + RAIL_W, ry + RAIL_H, on ? VIO : DIM);
            g.fill(x + RAIL_X + 1, ry + 1, x + RAIL_X + RAIL_W - 1, ry + RAIL_H - 1, on ? FILL : over(mx, my, x + RAIL_X, ry, RAIL_W, RAIL_H) ? HOVER : SLOT);
            small(g, tr("section." + SECTION_KEYS[i]), x + RAIL_X + 5, ry + 5, on ? VIO & 0xFFFFFF : TEXT);
            hits.add(new Hit(x + RAIL_X, ry, RAIL_W, RAIL_H, () -> {
                section = idx;
                close();
            }));
        }
        smallFit(g, tr("every_server"), x + RAIL_X, y + 160, RAIL_W, MUTED);
        g.fill(x + DX - 6, y + RAIL_Y, x + DX - 5, y + 196, DIM);
        g.drawString(host.font(), tr("title." + SECTION_KEYS[section]), x + DX, y + RAIL_Y, VIO & 0xFFFFFF, false);
        if (section < 5) {
            Num[] nums = SECTIONS[section];
            for (int i = 0; i < nums.length; i++) {
                Num n = nums[i];
                int ry = y + ROW_Y + i * ROW_H;
                g.drawString(host.font(), tr(n.key()), x + DX, ry + 2, TEXT, false);
                small(g, tr(n.key() + ".help"), x + DX, ry + 13, MUTED);
                int sx = x + W - 10 - (12 + 1 + BOX_W + 1 + 12);
                key(g, sx, ry, 12, 11, Component.literal("−"), edit, TQ, mx, my, () -> step(n, -1));
                g.fill(sx + 13, ry, sx + 13 + BOX_W, ry + 11, DIM);
                g.fill(sx + 14, ry + 1, sx + 12 + BOX_W, ry + 10, SLOT);
                double v = draft.getDouble(n.key());
                Component val = Component.literal(number(v, n.unit()));
                boolean def = got.defaults().getDouble(n.key()) == v;
                smallFit(g, val, sx + 13 + BOX_W / 2 - Math.min(BOX_W - 2, sw(val)) / 2, ry + 3, BOX_W - 2, (def ? GOLD : VIO) & 0xFFFFFF);
                key(g, sx + 14 + BOX_W, ry, 12, 11, Component.literal("+"), edit, TQ, mx, my, () -> step(n, 1));
            }
        } else {
            listRow(g, x + DX, y + ROW_Y, SERVERS, edit, mx, my);
            listRow(g, x + DX, y + ROW_Y + 44, NOT_SAFE, edit, mx, my);
            if (adding != null) {
                smallFit(g, tr(adding.equals(SERVERS) ? "type_server" : "type_id"), x + DX, y + 140, W - 10 - DX, MUTED);
                g.fill(x + DX, y + 148, x + DX + 158, y + 160, DIM);
                g.fill(x + DX + 1, y + 149, x + DX + 157, y + 159, SLOT);
                key(g, x + DX + 162, y + 148, 30, 12, tr("add"), true, TQ, mx, my, this::add);
            }
        }
        // the answer, DEFAULTS and SAVE
        if (!got.message().isEmpty()) {
            String[] parts = got.message().split("\\|", 2);
            Component msg = parts[0].startsWith("gui.") ? Component.translatable(parts[0], parts.length > 1 ? parts[1] : "") : Component.literal(got.message());
            smallFit(g, msg, x + DX, y + 178, W - 10 - 64 - 4 - 58 - 4 - DX, (got.ok() ? OK : BAD) & 0xFFFFFF);
        }
        key(g, x + W - 10 - 64 - 4 - 58, y + 186, 58, 16, tr("defaults"), edit, MUTED | 0xFF000000, mx, my, () -> {
            CompoundTag d = got.defaults().copy();
            draft = d;
        });
        boolean canSave = edit && dirty();
        key(g, x + W - 10 - 64, y + 186, 64, 16, tr(dirty() ? "save" : "saved"), canSave, OK, mx, my, () -> host.send(new RelocationSettingsEditPacket(draft.copy())));
    }

    /** A list as chips, each with × to take it out, then + ADD. */
    private void listRow(GuiGraphics g, int x, int y, String key, boolean edit, int mx, int my) {
        small(g, tr(key), x, y, TQ & 0xFFFFFF);
        int cx = x, cy = y + 10;
        List<String> l = list(key);
        if (l.isEmpty()) {
            small(g, tr("none"), cx, cy + 3, MUTED);
            cx += sw(tr("none")) + 8;
        }
        for (String v : l) {
            Component c = Component.literal(v + "  ×");
            int w = sw(c) + 8;
            if (cx + w > x + 230) {
                cx = x;
                cy += 14;
            }
            key(g, cx, cy, w, 12, c, edit, DIM | 0xFF000000, mx, my, () -> {
                List<String> now = list(key);
                now.remove(v);
                setList(key, now);
            });
            if (!edit) {
                small(g, c, cx + 4, cy + 3, TEXT);
            }
            cx += w + 4;
        }
        Component a = tr("add_more");
        key(g, cx, cy, sw(a) + 8, 12, a, edit, TQ, mx, my, () -> {
            adding = key;
            if (box != null) {
                box.setValue("");
                box.visible = true;
                box.setFocused(true);
                host.focus(box); // the screen's focus too: typing reaches only the focused element (RL-16 U11)
            }
        });
    }

    boolean mouseClicked(double mx, double my, int button) {
        for (Hit h : List.copyOf(hits)) {
            if (over(mx, my, h.x(), h.y(), h.w(), h.h())) {
                h.run().run();
                return true;
            }
        }
        return false;
    }

    boolean keyPressed(int key, int scan, int mods) {
        if (box != null && box.isFocused()) {
            if (key == 257 || key == 335) {
                add();
                return true;
            }
            if (key == 256) {
                close();
                return true;
            }
        }
        return false;
    }
}
