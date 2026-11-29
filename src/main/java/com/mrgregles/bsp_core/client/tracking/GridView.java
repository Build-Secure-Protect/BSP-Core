package com.mrgregles.bsp_core.client.tracking;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.mrgregles.bsp_core.client.tracking.Hud.*;

/**
 * Draws a Holo Grid page into any rectangle: the Holo Grid's VIEW mode, the popout and the pinned box. The grid stretches to fill the
 * rectangle; in the popout (owner decision MT25), when the rectangle is more than twice as wide or tall as the page's own shape, the boxes
 * re-stack in reading order instead, as a row or a column.
 */
public final class GridView {
    /** A box and where it is drawn. */
    public record Placed(GridModel.Box box, int x, int y, int w, int h) {
        public boolean contains(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    /** BSP-Core's map's view (when JourneyMap's map is not shown), kept per box and host: the same box can be in two hosts at two sizes. */
    @SuppressWarnings("unchecked")
    private static final Map<GridModel.Box, MapView.State>[] MAPS = new Map[] {new java.util.WeakHashMap<>(), new java.util.WeakHashMap<>(), new java.util.WeakHashMap<>()};

    private GridView() {}

    public static MapView.State map(JourneyMapView.Host host, GridModel.Box b) {
        return MAPS[host.ordinal()].computeIfAbsent(b, k -> new MapView.State());
    }

    /** The map box of this page whose BSP-Core map takes every key now (its waypoint editor or manager is open), or null. */
    public static GridModel.Box mapTyping(JourneyMapView.Host host, GridModel.Page page) {
        for (GridModel.Box b : page.boxes) {
            if (b.src.equals("map") && !JourneyMapView.shown(host, b) && MapView.takesKeys(map(host, b))) {
                return b;
            }
        }
        return null;
    }

    /** Where each box of the page goes in the rectangle; {@code flex} allows re-stacking (the popout). */
    public static List<Placed> layout(GridModel.Page page, int x, int y, int w, int h, boolean flex) {
        List<Placed> out = new ArrayList<>();
        double k = (w / (double) h) / (page.cols / (double) page.rows);
        if (!flex || (k <= 2 && k >= 0.5) || page.boxes.isEmpty()) {
            double cw = w / (double) page.cols, ch = h / (double) page.rows;
            for (GridModel.Box b : page.boxes) {
                int bx = x + (int) Math.round(b.x * cw), by = y + (int) Math.round(b.y * ch);
                int bw = x + (int) Math.round((b.x + b.w) * cw) - bx, bh = y + (int) Math.round((b.y + b.h) * ch) - by;
                out.add(new Placed(b, bx + 1, by + 1, bw - 2, bh - 2));
            }
            return out;
        }
        boolean tall = k < 0.5;
        List<GridModel.Box> order = new ArrayList<>(page.boxes);
        order.sort((a, b) -> a.y != b.y ? Integer.compare(a.y, b.y) : Integer.compare(a.x, b.x));
        double total = order.stream().mapToDouble(b -> Math.max(2, tall ? b.h : b.w)).sum(), pos = 0;
        for (GridModel.Box b : order) {
            double share = Math.max(2, tall ? b.h : b.w) / total;
            if (tall) {
                int by = y + (int) Math.round(pos * h), bh = (int) Math.round(share * h);
                out.add(new Placed(b, x + 1, by + 1, w - 2, bh - 2));
            } else {
                int bx = x + (int) Math.round(pos * w), bw = (int) Math.round(share * w);
                out.add(new Placed(b, bx + 1, y + 1, bw - 2, h - 2));
            }
            pos += share;
        }
        return out;
    }

    /** Draws one box's content. {@code tools}: the map's keys are shown (it can be used here). */
    public static void drawBox(GuiGraphics g, Placed p, int mx, int my, boolean tools) {
        GridModel.Box b = p.box();
        boolean hover = p.contains(mx, my);
        if (b.src.equals("map")) {
            rect(g, p.x(), p.y(), p.w(), p.h(), BLACK);
            // JourneyMap's own full map, drawn by JourneyMap; BSP-Core's map only without JourneyMap
            if (!JourneyMapView.draw(g, b, p.x(), p.y(), p.w(), p.h(), tools ? mx : -1, tools ? my : -1)) {
                MapView.draw(g, p.x(), p.y(), p.w(), p.h(), map(JourneyMapView.host(), b), tools, mx, my);
            }
            outline(g, p.x() - 1, p.y() - 1, p.w() + 2, p.h() + 2, hover && tools ? TQ : DIM);
            return;
        }
        if (b.src.equals("all")) {
            allTags(g, p.x(), p.y(), p.w(), p.h());
            outline(g, p.x() - 1, p.y() - 1, p.w() + 2, p.h() + 2, DIM);
            return;
        }
        if (b.src.equals(CURIOS)) {
            // the player's Curios slots (pick 3A): a picture; a click opens Curios' own screen
            boolean live = tools && JourneyMapView.host() == JourneyMapView.Host.SCREEN;
            CuriosBox.draw(g, b, p.x(), p.y(), p.w(), p.h(), mx, my, live);
            outline(g, p.x() - 1, p.y() - 1, p.w() + 2, p.h() + 2, live && hover ? TQ : DIM);
            return;
        }
        if (b.src.equals(INVENTORY)) {
            // the player's own inventory (pick 2A): live only in the Holo Grid screen
            rect(g, p.x(), p.y(), p.w(), p.h(), BLACK);
            boolean live = tools && JourneyMapView.host() == JourneyMapView.Host.SCREEN;
            InventoryBox.draw(g, p.x(), p.y(), p.w(), p.h(), mx, my, live);
            outline(g, p.x() - 1, p.y() - 1, p.w() + 2, p.h() + 2, live && hover ? TQ : DIM);
            return;
        }
        String id = b.tagId();
        CompoundTag tag = id == null ? null : tag(id);
        if (tag == null) {
            rect(g, p.x(), p.y(), p.w(), p.h(), 0xC010151C);
            outline(g, p.x(), p.y(), p.w(), p.h(), DIM);
            String s = tr(id == null ? "gui.bsp_core.tracking.box_empty" : "gui.bsp_core.tracking.tag_again").getString();
            small(g, fitSmall(s, p.w() - 6), p.x() + p.w() / 2f - Math.min(smallWidth(s), p.w() - 6) / 2, p.y() + p.h() / 2f - 3, MUTED);
            return;
        }
        CompoundTag reading = ClientTracking.smoothed(id);
        rect(g, p.x(), p.y(), p.w(), p.h(), BLACK);
        // the machine's own screen, read-only (owner decision MS2), its part only, with the status footer under it when the box has room (pick 1C)
        boolean foot = p.h() >= 44 && p.w() >= 48;
        float[] panel = RealScreens.draw(g, id, reading, p.x(), p.y(), p.w(), p.h(), foot ? FOOT : 0);
        if (panel != null) {
            if (foot) {
                footer(g, tag, reading, panel);
            }
            // an operable box is edged turquoise, brighter under the mouse
            if (reading.getBoolean("op")) {
                outline(g, p.x() - 1, p.y() - 1, p.w() + 2, p.h() + 2, hover && tools ? FG : TQ);
            }
            dropHint(g, p, tag, reading, hover && tools);
            return;
        }
        ModPanels.draw(g, p.x(), p.y(), p.w(), p.h(), tag, reading, reading.getBoolean("op"), hover && tools);
        dropHint(g, p, tag, reading, hover && tools);
    }

    /** With a stack held from the INVENTORY box over a machine box it may go into: the box lit turquoise and what dropping does. */
    private static void dropHint(GuiGraphics g, Placed p, CompoundTag tag, CompoundTag reading, boolean hover) {
        ItemStack held = InventoryBox.carried();
        if (!hover || held.isEmpty() || JourneyMapView.host() != JourneyMapView.Host.SCREEN || !InventoryBox.usable()
                || !InventoryBox.mayDrop(ClientTracking.reading(p.box().tagId()))) {
            return;
        }
        g.pose().pushPose();
        g.pose().translate(0, 0, 300);
        rect(g, p.x(), p.y(), p.w(), p.h(), 0x2819D3B0);
        String s = fitSmall(tr("gui.bsp_core.tracking.drop_hint", held.getCount(), held.getHoverName().getString(), tagName(tag)).getString(), p.w() - 8);
        float sw = smallWidth(s);
        int bw = (int) sw + 8, bx = p.x() + (p.w() - bw) / 2, by = p.y() + p.h() / 2 - 5;
        rect(g, bx, by, bw, 10, 0xE005070A);
        small(g, s, bx + 4, by + 2.5f, TQ);
        g.pose().popPose();
    }

    /** A box's source for the player's own inventory. */
    public static final String INVENTORY = "inventory";
    /** A box's source for the player's Curios slots. */
    public static final String CURIOS = "curios";

    /** The status footer's height under a machine's own screen. */
    static final int FOOT = 10;

    /**
     * The status footer under a machine's own screen (owner pick 1C), as wide as the machine's panel, on the line where its inventory part
     * was cut: the tag's name, how busy it is when the reading says, and CLICK TO OPERATE when it may be operated. What does not fit is
     * left out, the busy count first.
     */
    private static void footer(GuiGraphics g, CompoundTag tag, CompoundTag reading, float[] panel) {
        int x = Math.round(panel[0]), y = Math.round(panel[1] + panel[3]), w = Math.round(panel[2]);
        rect(g, x, y, w, FOOT, 0xFF1C222C);
        rect(g, x, y, w, 1, 0xFF39414F);
        rect(g, x, y + FOOT - 1, w, 1, BLACK);
        for (int rx : new int[] {x + 2, x + w - 4}) {
            rect(g, rx, y + 4, 2, 2, 0xFF9AA0AB);
            rect(g, rx + 1, y + 5, 1, 1, 0xFF3A3F48);
        }
        float left = x + 6, right = x + w - 6, ty = y + 2.5f;
        if (reading.getBoolean("op")) {
            String op = tr("gui.bsp_core.tracking.foot.operate").getString();
            float ow = smallWidth(op);
            if (right - ow >= left + 24) {
                small(g, op, right - ow, ty, TQ);
                right -= ow + 6;
            }
        }
        String name = fitSmall(tagName(tag), right - left);
        small(g, name, left, ty, FG);
        CompoundTag xr = reading.getCompound("x");
        String busy = null;
        boolean working = false;
        if (xr.contains("procs", Tag.TAG_LIST)) {
            ListTag procs = xr.getList("procs", Tag.TAG_INT);
            int n = 0;
            for (int i = 0; i < procs.size(); i++) {
                if (procs.getInt(i) > 0) {
                    n++;
                }
            }
            busy = tr("gui.bsp_core.tracking.foot.busy", n, procs.size()).getString();
            working = n > 0;
        } else if (xr.contains("active")) {
            working = xr.getBoolean("active");
            busy = tr(working ? "gui.bsp_core.tracking.foot.running" : "gui.bsp_core.tracking.foot.idle").getString();
        }
        float bx = left + smallWidth(name) + 5;
        if (busy != null && bx + smallWidth(busy) <= right) {
            small(g, busy, bx, ty, working ? GREEN : MUTED);
        }
    }

    /** One line per tag: its lamp, its name, and a bar when its reading has a progress. */
    private static void allTags(GuiGraphics g, int x, int y, int w, int h) {
        rect(g, x, y, w, h, BG);
        rect(g, x, y, w, 10, 0xFF0D1218);
        small(g, tr("gui.bsp_core.tracking.all_tags").getString(), x + 4, y + 2, TQ);
        ListTag tags = ClientTracking.view().getList("tags", Tag.TAG_COMPOUND);
        for (int i = 0; i < tags.size(); i++) {
            int ry = y + 13 + i * 10;
            if (ry + 9 > y + h) {
                break;
            }
            CompoundTag t = tags.getCompound(i);
            CompoundTag r = ClientTracking.smoothed(t.getString("id"));
            lamp(g, x + 6, ry + 4, 2, r.getByte("st") == 0 && r.contains("block") ? TQ : OFF, true);
            small(g, fitSmall(tagName(t), w * 0.5f), x + 11, ry + 1, FG);
            if (w > 110) {
                CompoundTag xr = r.getCompound("x");
                float f = xr.contains("progress") ? xr.getFloat("progress") : xr.getList("procs", Tag.TAG_INT).isEmpty() ? -1
                        : xr.getList("procs", Tag.TAG_INT).getInt(0) / 100f;
                if (r.contains("feMax") && f < 0 && r.getLong("feMax") > 0) {
                    bar(g, x + (int) (w * 0.55), ry + 2, (int) (w * 0.45) - 6, 5, r.getLong("fe") / (float) r.getLong("feMax"), GOLD);
                } else if (f >= 0) {
                    bar(g, x + (int) (w * 0.55), ry + 2, (int) (w * 0.45) - 6, 5, f, TQ);
                }
            }
        }
    }

    /** The view's tag with this id, or null. */
    public static CompoundTag tag(String id) {
        ListTag tags = ClientTracking.view().getList("tags", Tag.TAG_COMPOUND);
        for (int i = 0; i < tags.size(); i++) {
            if (tags.getCompound(i).getString("id").equals(id)) {
                return tags.getCompound(i);
            }
        }
        return null;
    }
}
