package com.mrgregles.bsp_core.client;

import com.mrgregles.bsp_core.network.BSPNetwork;
import com.mrgregles.bsp_core.network.RelocationActionPacket;
import com.mrgregles.bsp_core.relocation.region.Region;
import com.mrgregles.bsp_core.relocation.region.Shape;
import com.mrgregles.bsp_core.relocation.screen.CoreActions.Action;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * The Relocation Core's screen (RL-11, the round 2 pick: B, "Rail and map", with the large charge bar): tabs down the left (REGION,
 * NEEDS, LANDING, UPGRADES, STATUS), the view in the middle, a map of the region from above on the right with the core and its pylons,
 * the keys under it in groups (the view's own, then START and CANCEL, then CLOSE), and the charge bar across the foot. The server
 * sends the view ({@code CoreView}); the screen asks again once a second and sends every change as an action.
 */
public class RelocationCoreScreen extends Screen {
    private static final int W = 384, H = 246;
    private static final int BG = 0xF010151C, SLOT = 0xFF0C0E12, DIM = 0xFF2A2F3A, TQ = 0xFF19D3B0, VIO = 0xFFB58CFF, GOLD = 0xFFFFD23A, BAD = 0xFFFF6B5C,
            OK = 0xFF8FE04A, ION = 0xFF4FB8FF, RED = 0xFFFF3B2F, MUTED = 0x9AA3B5, TEXT = 0xE8EAF0;
    private static final String[] TABS = {"region", "needs", "landing", "upgrades", "status"};
    private static int tab;
    /** The first beacon shown on LANDING (seven fit; the wheel scrolls). */
    private int beaconScroll;
    @Nullable
    private static CompoundTag view;
    private final BlockPos pos;
    private int ticks;
    private final List<Hit> hits = new ArrayList<>();
    @Nullable
    private int[] footprint;
    private String footprintKey = "";

    private record Hit(int x, int y, int w, int h, Runnable run) {}

    private RelocationCoreScreen(BlockPos pos) {
        super(Component.translatable("block.bsp_core.relocation_core"));
        this.pos = pos;
    }

    public static void receive(BlockPos pos, CompoundTag data) {
        Minecraft mc = Minecraft.getInstance();
        if (data.getBoolean("Guide")) { // sneak + right-click on an unfinished machine
            mc.setScreen(new AssemblyGuideScreen(AssemblyGuide.teleporter(com.mrgregles.bsp_core.relocation.machine.ExampleMachines.Demo.TOWER)));
            return;
        }
        boolean open = mc.screen instanceof RelocationCoreScreen s && s.pos.equals(pos);
        if (!open && !data.getBoolean("Open")) {
            return; // an answer to a screen already closed: it does not open again (RL-16 U4)
        }
        view = data;
        if (!open) {
            mc.setScreen(new RelocationCoreScreen(pos));
        }
    }

    private void act(Action a, int x, int y) {
        BSPNetwork.CHANNEL.sendToServer(new RelocationActionPacket(pos, a.ordinal(), x, y));
    }

    @Override
    public void tick() {
        if (++ticks % 20 == 0) {
            act(Action.REFRESH, 0, 0);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private int left() {
        return (width - W) / 2;
    }

    private int top() {
        return (height - H) / 2;
    }

    private static Component tr(String key, Object... args) {
        return Component.translatable("gui.bsp_core.relocation." + key, args);
    }

    private static String num(long n) {
        return String.format(java.util.Locale.ROOT, "%,d", n);
    }

    private static String time(double seconds) {
        int s = (int) Math.ceil(seconds);
        return (s / 60) + ":" + String.format(java.util.Locale.ROOT, "%02d", s % 60);
    }

    // ------------------------------------------------------------------ drawing helpers

    private void key(GuiGraphics g, int x, int y, int w, int h, Component label, boolean enabled, boolean on, int mx, int my, Runnable run) {
        boolean hover = enabled && mx >= x && my >= y && mx < x + w && my < y + h;
        CashMachine.key(g, font, x, y, w, h, label.getString(), enabled, hover, on);
        if (enabled) {
            hits.add(new Hit(x, y, w, h, run));
        }
    }

    private int line(GuiGraphics g, Component label, String value, int x, int y, int w, int colour) {
        CashMachine.fit(g, font, label.getString(), x, y, w - 4 - font.width(value), MUTED);
        CashMachine.fitRight(g, font, value, x + w, y, w / 2, colour);
        return y + 11;
    }

    private void bar(GuiGraphics g, int x, int y, int w, long have, long need, int colour) {
        g.fill(x, y, x + w, y + 5, SLOT);
        long max = Math.max(1, Math.max(have, need));
        g.fill(x, y, x + (int) (w * Math.min(1, have / (double) max)), y + 5, colour);
        int n = x + (int) (w * Math.min(1, need / (double) max));
        g.fill(n, y - 1, n + 1, y + 6, GOLD);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        renderBackground(g);
        hits.clear();
        int x = left(), y = top();
        g.fill(x, y, x + W, y + H, BG);
        g.renderOutline(x, y, W, H, TQ);
        CompoundTag v = view == null ? new CompoundTag() : view;
        String state = v.getString("State");
        g.drawString(font, title, x + 8, y + 7, TQ, false);
        Component right = "CHARGING".equals(state) ? tr("charging_left", time(v.getInt("TicksLeft") / 20.0)) : tr("team_only");
        CashMachine.fitRight(g, font, right.getString(), x + W - 8, y + 7, 180, "CHARGING".equals(state) ? VIO : MUTED);
        // rail
        for (int i = 0; i < TABS.length; i++) {
            final int t = i;
            key(g, x + 8, y + 22 + i * 20, 70, 16, tr("tab." + TABS[i]), true, tab == i, mx, my, () -> tab = t);
        }
        // the view
        int cx = x + 86, cy = y + 22, cw = 180;
        switch (tab) {
            case 0 -> region(g, v, cx, cy, cw, mx, my);
            case 1 -> needs(g, v, cx, cy, cw);
            case 2 -> landing(g, v, cx, cy, cw, mx, my);
            case 3 -> upgrades(g, v, cx, cy, cw);
            default -> status(g, v, cx, cy, cw, mx, my);
        }
        // map and keys
        int rx = x + W - 106, ry = y + 22;
        map(g, v, rx, ry, 98);
        int ky = ry + 104;
        if (tab == 0 || tab == 2) {
            key(g, rx, ky, 98, 14, tr("outline"), true, false, mx, my, () -> outline(v));
            ky += 16;
        }
        if (tab == 2) {
            key(g, rx, ky, 98, 14, tr("check"), v.getInt("Target") >= 0, false, mx, my, () -> act(Action.CHECK, 0, 0));
            ky += 16;
            key(g, rx, ky, 98, 14, tr("take_beacon", v.getInt("Held")), v.getInt("Held") > 0, false, mx, my, () -> act(Action.TAKE_BEACON, 0, 0));
            ky += 16;
        }
        ky += 6; // a gap: the main actions are their own group
        boolean idle = "IDLE".equals(state);
        key(g, rx, ky, 48, 14, tr("start"), idle && v.getInt("Cooldown") == 0, false, mx, my, () -> act(Action.START, 0, 0));
        key(g, rx + 50, ky, 48, 14, tr("cancel"), "CHARGING".equals(state) || "CHECKING".equals(state), false, mx, my, () -> act(Action.CANCEL, 0, 0));
        key(g, rx, y + H - 50, 98, 14, tr("close"), true, false, mx, my, this::onClose);
        chargeBar(g, v, x + 8, y + H - 34, W - 16);
        super.render(g, mx, my, pt);
    }

    private void region(GuiGraphics g, CompoundTag v, int x, int y, int w, int mx, int my) {
        Region r = Region.load(v.getCompound("Region"));
        g.drawString(font, tr("shape"), x, y, MUTED, false);
        Shape[] shapes = Shape.values();
        for (int i = 0; i < shapes.length; i++) {
            final int s = i;
            key(g, x + (i % 3) * 60, y + 10 + (i / 3) * 15, 58, 13, tr("shape." + shapes[i].name().toLowerCase(java.util.Locale.ROOT)), true, r.shape() == shapes[i], mx, my,
                    () -> act(Action.SHAPE, s, 0));
        }
        int yy = y + 44;
        String[] sizes = switch (r.shape()) {
            case BOX -> new String[]{"width", "height", "depth"};
            case SPHERE -> new String[]{"diameter"};
            case CYLINDER_V, CYLINDER_H -> new String[]{"diameter", "length"};
            case HEX_V, HEX_H -> new String[]{"across", "length"};
        };
        int[] sv = {r.a(), r.b(), r.c()};
        for (int i = 0; i < sizes.length; i++) {
            yy = stepper(g, tr("size." + sizes[i]), String.valueOf(sv[i]), x, yy, w, mx, my, Action.SIZE, i);
        }
        int[] ov = {r.right(), r.up(), r.back()};
        String[] offs = {"right", "up", "back"};
        for (int i = 0; i < 3; i++) {
            yy = stepper(g, tr("offset." + offs[i]), (ov[i] > 0 ? "+" : "") + ov[i], x, yy, w, mx, my, Action.OFFSET, i);
        }
        yy += 3;
        String blocks = v.getBoolean("Counting") ? tr(v.getBoolean("Waiting") ? "counting_unloaded" : "counting").getString()
                : num(v.getLong("Counted")) + " / " + num(v.getInt("MaxBlocks"));
        yy = line(g, tr("blocks"), blocks, x, yy, w, TEXT);
        int canLose = v.getInt("CanLose");
        yy = line(g, tr("pylons"), v.getInt("Standing") + " / " + v.getInt("Needed"), x, yy, w, canLose >= 0 ? OK : BAD);
        yy = line(g, tr("can_lose"), canLose >= 0 ? String.valueOf(canLose) : tr("short", -canLose).getString(), x, yy, w, canLose >= 0 ? TEXT : BAD);
        problems(g, v.getList("RegionProblems", Tag.TAG_COMPOUND), "problem.", x, yy, w);
    }

    private int stepper(GuiGraphics g, Component label, String value, int x, int y, int w, int mx, int my, Action a, int which) {
        CashMachine.fit(g, font, label.getString(), x, y + 2, w - 70, MUTED);
        key(g, x + w - 66, y, 14, 12, Component.literal("-"), true, false, mx, my, () -> act(a, which, hasShiftDown() ? -8 : -1));
        CashMachine.fitRight(g, font, value, x + w - 18, y + 2, 34, TEXT);
        key(g, x + w - 14, y, 14, 12, Component.literal("+"), true, false, mx, my, () -> act(a, which, hasShiftDown() ? 8 : 1));
        return y + 14;
    }

    private int problems(GuiGraphics g, ListTag list, String prefix, int x, int y, int w) {
        for (int i = 0; i < list.size() && y < top() + H - 44; i++) {
            CompoundTag p = list.getCompound(i);
            y += CashMachine.wrap(g, font, tr(prefix + p.getString("K").toLowerCase(java.util.Locale.ROOT), num(p.getLong("V"))), x, y, w, BAD & 0xFFFFFF) + 1;
        }
        return y;
    }

    private void needs(GuiGraphics g, CompoundTag v, int x, int y, int w) {
        if (v.getBoolean("Walking")) {
            g.drawString(font, tr("walking"), x, y, MUTED, false);
            return;
        }
        int yy = line(g, tr("energy"), num(v.getLong("FE") / 1000) + "k / " + num(v.getLong("FENeed") / 1000) + "k FE", x, y, w, v.getLong("FE") >= v.getLong("FENeed") ? OK : BAD);
        bar(g, x, yy, w, v.getLong("FE"), v.getLong("FENeed"), RED);
        yy = line(g, tr("plasma"), num(v.getLong("MB")) + " / " + num(v.getLong("MBNeed")) + " mB", x, yy + 8, w, v.getLong("MB") >= v.getLong("MBNeed") ? OK : BAD);
        bar(g, x, yy, w, v.getLong("MB"), v.getLong("MBNeed"), ION);
        yy += 8;
        boolean noFE = v.getInt("PortsFE") == 0, noMB = v.getInt("PortsMB") == 0;
        if (noFE || noMB) { // nothing else lets cables into the machine
            yy += CashMachine.wrap(g, font, tr(noFE && noMB ? "no_ports" : noFE ? "no_port.energy" : "no_port.plasma"), x, yy, w, GOLD & 0xFFFFFF) + 3;
        }
        double anchors = v.getDouble("Anchors");
        yy = line(g, tr("anchors"), (anchors == Math.floor(anchors) ? String.valueOf((long) anchors) : String.valueOf(anchors)) + " / " + v.getInt("AnchorsNeed"), x, yy, w,
                anchors >= v.getInt("AnchorsNeed") ? OK : BAD);
        yy = line(g, tr("charge_time"), time(v.getDouble("Seconds")) + "  (" + tr("coils", v.getInt("Coils")).getString() + ")", x, yy, w, VIO & 0xFFFFFF);
        if (v.getBoolean("OtherWorld")) {
            yy += CashMachine.wrap(g, font, tr("other_world"), x, yy, w, GOLD & 0xFFFFFF) + 2;
        }
        yy += 4;
        g.drawString(font, tr("bonuses"), x, yy, TQ, false);
        yy += 11;
        yy = line(g, tr("bonus.mirrored"), tr(v.getBoolean("Mirrored") ? "on" : "off").getString(), x, yy, w, v.getBoolean("Mirrored") ? OK : MUTED);
        yy = line(g, tr("bonus.all_sides"), tr(v.getBoolean("AllSides") ? "on" : "off").getString(), x, yy, w, v.getBoolean("AllSides") ? OK : MUTED);
        line(g, tr("bonus.far"), String.valueOf(v.getInt("Far")), x, yy, w, v.getInt("Far") > 0 ? GOLD : MUTED);
    }

    private void landing(GuiGraphics g, CompoundTag v, int x, int y, int w, int mx, int my) {
        g.drawString(font, tr("beacons", num(v.getInt("Range"))), x, y, MUTED, false);
        ListTag beacons = v.getList("Beacons", Tag.TAG_COMPOUND);
        int yy = y + 11;
        if (beacons.isEmpty()) {
            yy += CashMachine.wrap(g, font, tr("no_beacons"), x, yy, w, MUTED) + 2;
        }
        beaconScroll = Math.max(0, Math.min(beaconScroll, beacons.size() - 7));
        if (beaconScroll > 0) {
            g.drawString(font, "\u25B2", x + w - 6, y, MUTED, false);
        }
        for (int i = beaconScroll; i < beacons.size() && i < beaconScroll + 7; i++) {
            CompoundTag b = beacons.getCompound(i);
            final int idx = i, place = Long.hashCode(b.getLong("Pos"));
            boolean on = v.getInt("Target") == i, far = b.getInt("Dist") > v.getInt("Range");
            String world = ResourceLocation.tryParse(b.getString("World")) == null ? "" : ResourceLocation.tryParse(b.getString("World")).getPath();
            if (on) {
                g.renderOutline(x - 2, yy - 2, w + 4, 12, TQ);
            }
            CashMachine.fit(g, font, b.getString("Name"), x, yy, w - 70, far ? MUTED : TEXT);
            CashMachine.fitRight(g, font, num(b.getInt("Dist")) + " m" + ("overworld".equals(world) ? "" : " " + world), x + w, yy, 68, far ? BAD : TEXT);
            hits.add(new Hit(x - 2, yy - 2, w + 4, 12, () -> act(Action.TARGET, idx, place)));
            yy += 13;
        }
        yy += 4;
        CompoundTag l = v.getCompound("Landing");
        if (v.getInt("Target") < 0) {
            CashMachine.wrap(g, font, tr("pick_beacon"), x, yy, w, MUTED);
        } else if (!l.contains("Done") || !l.getBoolean("Done")) {
            g.drawString(font, tr("landing_checking"), x, yy, MUTED, false);
        } else if (l.getList("Problems", Tag.TAG_COMPOUND).isEmpty()) {
            g.drawString(font, tr("landing_clear"), x, yy, OK, false);
            yy += 12;
        } else {
            yy = problems(g, l.getList("Problems", Tag.TAG_COMPOUND), "landing.", x, yy, w);
        }
        if (l.getBoolean("OutsideOwnClaim")) { // RL-14: claims stay where they are
            CashMachine.wrap(g, font, tr("outside_claim"), x, yy + 2, w, GOLD & 0xFFFFFF);
        }
    }

    private void upgrades(GuiGraphics g, CompoundTag v, int x, int y, int w) {
        ListTag bays = v.getList("Bays", Tag.TAG_COMPOUND);
        String[] fam = {"RANGE", "OVERWRITE", "ALLEGIANCE", "SHOCK"};
        int yy = y;
        if (bays.isEmpty()) {
            yy += CashMachine.wrap(g, font, tr("no_bays"), x, yy, w, MUTED) + 4;
        }
        for (int i = 0; i < bays.size() && i < 6; i++) {
            CompoundTag b = bays.getCompound(i);
            g.drawString(font, tr("bay", i + 1), x, yy + 5, MUTED, false);
            for (int k = 0; k < 4; k++) {
                int sx = x + 52 + k * 20;
                g.fill(sx, yy, sx + 18, yy + 18, SLOT);
                Item it = b.getString(fam[k]).isEmpty() ? null : ForgeRegistries.ITEMS.getValue(ResourceLocation.tryParse(b.getString(fam[k])));
                g.renderOutline(sx, yy, 18, 18, it == null ? DIM : TQ);
                if (it != null) {
                    g.renderItem(new ItemStack(it), sx + 1, yy + 1);
                }
            }
            yy += 21;
        }
        yy += 4;
        yy = line(g, tr("range"), num(v.getInt("Range")) + " (" + tr("range_ups", v.getInt("RangeUps")).getString() + ")", x, yy, w, TEXT);
        yy = line(g, tr("overwrite"), tr(v.getBoolean("Overwrite") ? "fitted" : "none").getString(), x, yy, w, v.getBoolean("Overwrite") ? OK : MUTED);
        yy = line(g, tr("allegiance"), tr(v.getBoolean("Allegiance") ? "fitted" : "none").getString(), x, yy, w, v.getBoolean("Allegiance") ? OK : MUTED);
        line(g, tr("shock"), v.getInt("Shock") == 0 ? tr("none").getString() : "I".repeat(v.getInt("Shock")), x, yy, w, v.getInt("Shock") > 0 ? OK : MUTED);
    }

    private void status(GuiGraphics g, CompoundTag v, int x, int y, int w, int mx, int my) {
        String state = v.getString("State");
        int yy = line(g, tr("state"), tr("state." + state.toLowerCase(java.util.Locale.ROOT)).getString(), x, y, w, "CHARGING".equals(state) ? VIO : TQ);
        if (v.getInt("Cooldown") > 0) {
            yy = line(g, tr("cooldown"), time(v.getInt("Cooldown")), x, yy, w, GOLD);
        }
        if (v.contains("Last")) {
            CompoundTag l = v.getCompound("Last");
            yy += CashMachine.wrap(g, font, tr("why." + l.getString("K").toLowerCase(java.util.Locale.ROOT), num(l.getLong("V"))), x, yy, w, BAD & 0xFFFFFF) + 3;
            if (v.contains("Detail")) { // which block or mod stopped it
                yy += CashMachine.wrap(g, font, Component.literal(v.getString("Detail")), x, yy, w, BAD & 0xFFFFFF) + 3;
            }
        }
        if (v.contains("Back")) {
            CompoundTag b = v.getCompound("Back");
            yy += CashMachine.wrap(g, font, tr("given_back", num(b.getLong("FE")), num(b.getLong("OfFE")), num(b.getLong("MB")), num(b.getLong("OfMB"))), x, yy, w, TQ & 0xFFFFFF) + 3;
        }
        if (v.contains("MoveErrors")) {
            yy += CashMachine.wrap(g, font, tr("move_errors", v.getString("MoveErrors"), v.getString("MoveBackup")), x, yy, w, BAD & 0xFFFFFF) + 3;
        }
        yy += 4;
        g.drawString(font, tr("triggers", v.getInt("Triggers")), x, yy, TQ, false);
        yy += 12;
        key(g, x, yy, 58, 13, tr("pulse"), true, !v.getBoolean("LevelMode"), mx, my, () -> act(Action.MODE, 0, 0));
        key(g, x + 60, yy, 58, 13, tr("level"), true, v.getBoolean("LevelMode"), mx, my, () -> act(Action.MODE, 1, 0));
        yy += 16;
        if (v.getBoolean("LevelMode")) {
            yy = stepper(g, tr("strength"), String.valueOf(v.getInt("Level")), x, yy, w, mx, my, Action.LEVEL, 0);
        }
        key(g, x, yy, 58, 13, tr("any"), true, !v.getBoolean("All"), mx, my, () -> act(Action.ANY_ALL, 0, 0));
        key(g, x + 60, yy, 58, 13, tr("all"), true, v.getBoolean("All"), mx, my, () -> act(Action.ANY_ALL, 1, 0));
        yy += 16;
        key(g, x, yy, 118, 13, tr("cancel_on_loss"), true, v.getBoolean("Loss"), mx, my, () -> act(Action.LOSS, 0, 0));
    }

    /** The large charge bar (round 2): the phase, time left and percent; idle, READY or NOT READY and how long a charge would take. */
    private void chargeBar(GuiGraphics g, CompoundTag v, int x, int y, int w) {
        String state = v.getString("State");
        double p = "CHARGING".equals(state) ? v.getDouble("Progress") : 0;
        boolean ready = v.getList("RegionProblems", Tag.TAG_COMPOUND).isEmpty() && v.getLong("FE") >= v.getLong("FENeed") && v.getLong("MB") >= v.getLong("MBNeed")
                && v.getDouble("Anchors") >= v.getInt("AnchorsNeed") && v.getInt("Cooldown") == 0 && v.getInt("Target") >= 0
                && v.getCompound("Landing").getBoolean("Done") && v.getCompound("Landing").getList("Problems", Tag.TAG_COMPOUND).isEmpty();
        String phase = "CHARGING".equals(state) ? (p < .5 ? "phase.charging" : p < .85 ? "phase.anchoring" : "phase.jumping")
                : "MOVING".equals(state) ? "phase.moving" : "CHECKING".equals(state) ? "phase.checking" : ready ? "phase.ready" : "phase.not_ready";
        g.drawString(font, tr("charge"), x, y, MUTED, false);
        g.drawString(font, tr(phase), x + 70, y, "CHARGING".equals(state) ? VIO : ready ? TQ : BAD, false);
        String t = "CHARGING".equals(state) ? tr("left", time(v.getInt("TicksLeft") / 20.0)).getString() : tr("to_charge", time(v.getDouble("Seconds"))).getString();
        CashMachine.fitRight(g, font, t + "   " + Math.round(p * 100) + "%", x + w, y, 200, TEXT);
        int by = y + 11;
        g.fill(x, by, x + w, by + 12, SLOT);
        g.renderOutline(x - 1, by - 1, w + 2, 14, DIM);
        int fill = (int) (w * p);
        for (int i = 0; i < fill; i++) {
            float f = i / (float) Math.max(1, w);
            int c = 0xFF000000 | ((int) (0x4F + (0xB5 - 0x4F) * f) << 16) | ((int) (0xB8 + (0x8C - 0xB8) * f) << 8) | 0xFF;
            g.fill(x + i, by, x + i + 1, by + 12, c);
        }
        for (double mark : new double[]{.5, .85}) {
            int mxk = x + (int) (w * mark);
            g.fill(mxk, by - 2, mxk + 1, by + 14, GOLD);
        }
    }

    /** The region from above: the footprint, the core in the middle, each pylon lit, and the quarters with none tinted red. */
    private void map(GuiGraphics g, CompoundTag v, int x, int y, int size) {
        g.fill(x, y, x + size, y + size, SLOT);
        g.renderOutline(x, y, size, size, DIM);
        if (!v.contains("Region")) {
            return;
        }
        Region r = Region.load(v.getCompound("Region"));
        Direction facing = Direction.byName(v.getString("Facing"));
        if (facing == null) {
            facing = Direction.NORTH;
        }
        // RL-16 U6: each axis to its own length (no stretching), and each cell's quarter as the server counts it: in the world, at the core
        int cx = Math.min(r.nx(), 48), cz = Math.min(r.nz(), 48), cell = Math.max(1, (size - 4) / Math.max(cx, cz));
        String key = r.save().toString() + facing;
        if (footprint == null || !key.equals(footprintKey)) {
            footprint = new int[cx * cz];
            for (int a = 0; a < cx; a++) {
                for (int b = 0; b < cz; b++) {
                    int i = a * r.nx() / cx, k = b * r.nz() / cz;
                    int[] run = r.run(i, k);
                    if (run != null) {
                        BlockPos w = r.world(BlockPos.ZERO, facing, i, run[0], k);
                        footprint[a * cz + b] = 1 + (w.getX() >= 0 ? 1 : 0) + (w.getZ() >= 0 ? 2 : 0);
                    }
                }
            }
            footprintKey = key;
        }
        int ox = x + (size - cx * cell) / 2, oy = y + (size - cz * cell) / 2, maxX = ox + cx * cell - 1, maxZ = oy + cz * cell - 1;
        int[] empty = v.getIntArray("Empty");
        for (int a = 0; a < cx; a++) {
            for (int b = 0; b < cz; b++) {
                int f = footprint[a * cz + b];
                if (f > 0) {
                    boolean bad = false;
                    for (int e : empty) {
                        bad |= e == f - 1;
                    }
                    g.fill(ox + a * cell, oy + b * cell, ox + (a + 1) * cell, oy + (b + 1) * cell, bad ? 0xFF3A1A1A : 0xFF1B2A2A);
                }
            }
        }
        // the core: its cell in the grid
        int[] cc = r.cell(BlockPos.ZERO, facing, BlockPos.ZERO);
        int cxp = ox + cc[0] * cx / Math.max(1, r.nx()) * cell, czp = oy + cc[2] * cz / Math.max(1, r.nz()) * cell;
        g.fill(cxp - 1, czp - 1, cxp + Math.max(3, cell) + 1, czp + Math.max(3, cell) + 1, VIO);
        for (long l : v.getLongArray("Pylons")) {
            int[] pc = r.cell(pos, facing, BlockPos.of(l));
            int px = Math.max(ox, Math.min(maxX - 1, ox + pc[0] * cx / Math.max(1, r.nx()) * cell));
            int pz = Math.max(oy, Math.min(maxZ - 1, oy + pc[2] * cz / Math.max(1, r.nz()) * cell));
            g.fill(px, pz, px + Math.max(2, cell), pz + Math.max(2, cell), TQ);
        }
    }

    /** Shows the region, its pylons and the landing's blocked spots in the world for a minute. */
    private void outline(CompoundTag v) {
        Direction facing = Direction.byName(v.getString("Facing"));
        CompoundTag l = v.getCompound("Landing");
        RelocationOutline.show(pos, Region.load(v.getCompound("Region")), facing == null ? Direction.NORTH : facing, v.getLongArray("Pylons"),
                l.getLongArray("Blocked"), l.contains("Beacon") ? BlockPos.of(l.getLong("Beacon")) : null, l.getString("World"));
        onClose();
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        if (tab == 2) {
            beaconScroll = Math.max(0, beaconScroll - (int) Math.signum(delta));
            return true;
        }
        return super.mouseScrolled(mx, my, delta);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button == 0) {
            for (Hit h : List.copyOf(hits)) {
                if (mx >= h.x && my >= h.y && mx < h.x + h.w && my < h.y + h.h) {
                    h.run.run();
                    return true;
                }
            }
        }
        return super.mouseClicked(mx, my, button);
    }
}
