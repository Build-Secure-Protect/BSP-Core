package com.mrgregles.bsp_core.client;

import com.mrgregles.bsp_core.network.BSPNetwork;
import com.mrgregles.bsp_core.network.InputPortSetPacket;
import com.mrgregles.bsp_core.relocation.machine.InputPortBlock.Type;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.List;
import java.util.Locale;

/**
 * The Relocation Input Port's screen: the path from cable to port to machine drawn left to right, the two keys that set what the port
 * takes under it, and how full the machine is of it. Asks for fresh numbers twice a second while it is open.
 */
public class InputPortScreen extends Screen {
    private static final int W = 240, H = 134, BOX_W = 66, BOX_H = 52, GAP = 13;
    private static final int BG = 0xF010151C, SLOT = 0xFF0C0E12, DIM = 0xFF2A2F3A, TQ = 0xFF19D3B0, MUTED = 0x9AA3B5, TEXT = 0xE8EAF0, BAD = 0xFF6B5C;
    private static final int ENERGY = 0xFFFF9A4A, PLASMA = 0xFF4FB8FF;
    /** The bolt, the drop and the dash of a port not set, one row a string. */
    private static final String[] BOLT = {"....##.", "...##..", "..##...", ".#####.", "...##..", "..##...", ".##....", ".#....."},
            DROP = {"...#...", "...#...", "..###..", ".#####.", "#######", "#######", ".#####.", "..###.."},
            DASH = {".......", ".......", ".......", "#######", "#######", ".......", ".......", "......."};

    private final BlockPos pos;
    private CompoundTag view;
    private int ticks;

    private InputPortScreen(BlockPos pos, CompoundTag view) {
        super(Component.translatable("block.bsp_core.relocation_input_port"));
        this.pos = pos;
        this.view = view;
    }

    public static void receive(BlockPos pos, CompoundTag data) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof InputPortScreen s && s.pos.equals(pos)) {
            s.view = data;
        } else if (data.getBoolean("Open")) { // an answer to a screen already closed does not open it again
            mc.setScreen(new InputPortScreen(pos, data));
        }
    }

    private static Component tr(String key, Object... args) {
        return Component.translatable("gui.bsp_core.input_port." + key, args);
    }

    private static String num(long n) {
        return String.format(Locale.ROOT, "%,d", n);
    }

    private Type type() {
        int i = view.getInt("Type");
        return i > 0 && i < Type.values().length ? Type.values()[i] : Type.NONE;
    }

    private int left() {
        return (width - W) / 2;
    }

    private int top() {
        return (height - H) / 2;
    }

    @Override
    public void tick() {
        if (++ticks % 10 == 0) {
            BSPNetwork.CHANNEL.sendToServer(new InputPortSetPacket(pos, 0));
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** Where the key for {@code t} is: x, y, width, height. */
    private int[] keyAt(Type t) {
        return new int[]{left() + 8 + (t == Type.PLASMA ? 114 : 0), top() + 84, 110, 14};
    }

    private int[] closeAt() {
        return new int[]{left() + W - 20, top() + 5, 12, 11};
    }

    private static boolean in(int[] r, double x, double y) {
        return x >= r[0] && y >= r[1] && x < r[0] + r[2] && y < r[1] + r[3];
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        renderBackground(g);
        int x = left(), y = top();
        g.fill(x, y, x + W, y + H, BG);
        g.renderOutline(x, y, W, H, TQ);
        g.drawString(font, title, x + 8, y + 8, TQ, false);
        int[] c = closeAt();
        CashMachine.key(g, font, c[0], c[1], c[2], c[3], "x", true, in(c, mx, my));

        Type type = type();
        boolean set = type != Type.NONE, energy = type == Type.ENERGY, joined = view.getBoolean("Joined");
        int colour = energy ? ENERGY : set ? PLASMA : DIM, count = view.getInt("Count");
        long have = view.getLong("Have"), room = view.getLong("Room");
        int pct = room <= 0 ? 0 : (int) Math.min(100, have * 100 / room);
        // the path: cable, port, machine
        int bx = x + 8, by = y + 22;
        g.fill(bx + BOX_W, by + BOX_H / 2 - 1, bx + BOX_W + GAP, by + BOX_H / 2 + 1, colour);
        g.fill(bx + 2 * BOX_W + GAP, by + BOX_H / 2 - 1, bx + 2 * (BOX_W + GAP), by + BOX_H / 2 + 1, set && joined && count > 0 ? colour : DIM);
        box(g, bx, by, DIM, tr(energy ? "cable.energy" : set ? "cable.plasma" : "cable.none"), null, set ? TEXT : MUTED, energy ? BOLT : set ? DROP : DASH, set ? colour : 0xFF9AA3B5);
        box(g, bx + BOX_W + GAP, by, set ? colour : DIM, tr("port"), set ? rate(energy) : tr("shut"), set ? colour : MUTED, null, 0);
        box(g, bx + 2 * (BOX_W + GAP), by, DIM, !set || !joined || count == 0 ? tr("machine") : tr(energy ? "cells" : "reservoirs", count),
                !set || !joined || count == 0 ? null : Component.literal(pct + "%"), set && count > 0 ? TEXT : MUTED, null, 0);
        for (Type t : new Type[]{Type.ENERGY, Type.PLASMA}) {
            int[] k = keyAt(t);
            CashMachine.key(g, font, k[0], k[1], k[2], k[3], tr(t.getSerializedName()).getString(), true, in(k, mx, my), type == t);
        }
        int ty = y + 107;
        if (!joined) {
            CashMachine.wrap(g, font, tr("not_joined"), x + 8, ty, W - 16, BAD);
        } else if (!set) {
            CashMachine.wrap(g, font, tr("choose"), x + 8, ty, W - 16, MUTED);
        } else if (count == 0) {
            CashMachine.wrap(g, font, tr(energy ? "no_cells" : "no_reservoirs"), x + 8, ty, W - 16, BAD);
        } else {
            g.fill(x + 8, ty, x + W - 8, ty + 6, SLOT);
            g.fill(x + 8, ty, x + 8 + (int) ((W - 16) * Math.min(1, have / (double) Math.max(1, room))), ty + 6, colour);
            CashMachine.fit(g, font, num(have), x + 8, ty + 11, 100, TEXT);
            CashMachine.fitRight(g, font, tr(energy ? "of_fe" : "of_mb", num(room)).getString(), x + W - 8, ty + 11, 118, MUTED);
        }
        super.render(g, mx, my, pt);
    }

    private Component rate(boolean energy) {
        return tr(energy ? "rate_fe" : "rate_mb", num(view.getInt("Rate")));
    }

    /** One step of the path: an outlined box with an icon (or none), a name and a second line under it, all centred. */
    private void box(GuiGraphics g, int x, int y, int edge, Component name, @javax.annotation.Nullable Component under, int colour, @javax.annotation.Nullable String[] icon, int iconColour) {
        g.fill(x, y, x + BOX_W, y + BOX_H, SLOT);
        g.renderOutline(x, y, BOX_W, BOX_H, edge);
        List<FormattedCharSequence> lines = CashMachine.lines(font, name, BOX_W - 6);
        int h = (icon == null ? 0 : 20) + lines.size() * 10 + (under == null ? 0 : 10), ty = y + (BOX_H - h) / 2 + 1;
        if (icon != null) {
            for (int r = 0; r < icon.length; r++) {
                for (int c = 0; c < icon[r].length(); c++) {
                    if (icon[r].charAt(c) == '#') {
                        int px = x + BOX_W / 2 - 7 + c * 2, py = ty + r * 2;
                        g.fill(px, py, px + 2, py + 2, iconColour);
                    }
                }
            }
            ty += 20;
        }
        for (FormattedCharSequence line : lines) {
            g.drawString(font, line, x + (BOX_W - font.width(line)) / 2, ty, colour, false);
            ty += 10;
        }
        if (under != null) {
            String s = under.getString();
            int w = Math.min(font.width(s), BOX_W - 6);
            CashMachine.fit(g, font, s, x + (BOX_W - w) / 2, ty, BOX_W - 6, colour);
        }
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button == 0) {
            if (in(closeAt(), mx, my)) {
                click();
                onClose();
                return true;
            }
            for (Type t : new Type[]{Type.ENERGY, Type.PLASMA}) {
                if (in(keyAt(t), mx, my)) {
                    click();
                    BSPNetwork.CHANNEL.sendToServer(new InputPortSetPacket(pos, t.ordinal()));
                    return true;
                }
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    private static void click() {
        Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1f));
    }
}
