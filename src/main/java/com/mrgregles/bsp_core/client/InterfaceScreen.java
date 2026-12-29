package com.mrgregles.bsp_core.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.mrgregles.bsp_core.network.BSPNetwork;
import com.mrgregles.bsp_core.network.ChunkActionPacket;
import com.mrgregles.bsp_core.network.InterfaceViewPacket;
import com.mrgregles.bsp_core.network.InterfaceViewPacket.Entry;
import com.mrgregles.bsp_core.plasma.PlasmaInjectorBlock;
import com.mrgregles.bsp_core.plasma.PlasmaInterfaceBlockEntity;
import com.mrgregles.bsp_core.projector.TotemCableBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The plasma network map, opened at a Plasma Interface or with the Plasma Network Scanner: the whole line in 3D as it stands, its
 * cables coloured by whether they bring enough (blue), more than is used (violet) or too little (red). Drag to turn; click a block
 * for its figures.
 */
public class InterfaceScreen extends Screen implements ScreenFit.Fitted {
    private static final int BG = 0xF010151C, TQ = 0xFF19D3B0, SLOT_BG = 0xFF0C0E12, DIM = 0xFF2A2F3A, MUTED = 0x9AA3B5, TEXT = 0xE6EAF2, GOLD = 0xFFFFD23A;
    private static final int BAD = 0xFF6B5C, OK = 0x4FB8FF, SPARE = 0xC79BFF, FED = 0x19D3B0, IDLE = 0x5B6474;
    private static final int W = 380, H = 214, VIEW_X = 10, VIEW_Y = 22, VIEW_W = 210, VIEW_H = 164, LIST_X = 230, COL_W = W - LIST_X - 10, RESET_W = 64;
    private static final int BOX_Y = 89, BOX_H = 58;
    @Nullable
    private static InterfaceViewPacket view;
    private final BlockPos pos;
    private final boolean scan;
    private float yaw = -32, pitch = 28, zoom = 1f, panX, panY;
    private int ticks;
    private double dragged;
    @Nullable
    private BlockPos picked;
    /** Where each block's middle was drawn last, and how near the viewer: what a click is matched against. */
    private final List<Spot> spots = new ArrayList<>();
    private float blockSize = 1;

    private record Spot(BlockPos pos, float x, float y, float depth) {
    }

    /** {@code rank}: which goes first where two would cover each other, the lowest. {@code gives}: a source's mB/t, 0 for any other block. */
    private record Label(float x, float y, String text, int colour, int rank, int gives) {
    }

    public InterfaceScreen(BlockPos pos, boolean scan) {
        super(tr("title"));
        this.pos = pos;
        this.scan = scan;
    }

    public static void receive(InterfaceViewPacket msg) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof InterfaceScreen s && s.pos.equals(msg.pos()) && s.scan == msg.scan()) {
            view = msg;
            if (msg.blocks().isEmpty()) {
                s.onClose(); // nothing runs there any more
            }
        } else if (msg.open()) { // a refresh that comes in after the map was closed does not open it again
            view = msg;
            mc.setScreen(new InterfaceScreen(msg.pos(), msg.scan()));
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void tick() {
        if (minecraft == null || minecraft.level == null || (scan ? minecraft.level.getBlockState(pos).isAir() : !(minecraft.level.getBlockEntity(pos) instanceof PlasmaInterfaceBlockEntity))) {
            onClose();
        } else if (++ticks % 20 == 0) {
            BSPNetwork.CHANNEL.sendToServer(new ChunkActionPacket(pos, scan ? ChunkActionPacket.SCAN : ChunkActionPacket.VIEW, 0, 0));
        }
    }

    // ------------------------------------------------------------------ the mouse

    /** Left-drag turns, right-drag (or shift-drag) pans, the wheel zooms, a click picks a block, the button under the view puts it back. */
    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        dragged += Math.abs(dx) + Math.abs(dy);
        if (button == 1 || hasShiftDown()) {
            panX += (float) dx;
            panY += (float) dy;
        } else {
            yaw += (float) dx * 0.8f;
            pitch = Mth.clamp(pitch + (float) dy * 0.5f, -10f, 80f);
        }
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        zoom = Mth.clamp(zoom * (float) Math.pow(1.15, delta), 0.25f, 8f);
        return true;
    }

    private boolean overReset(double mx, double my) {
        int x = left() + VIEW_X, y = top() + VIEW_Y + VIEW_H + 4;
        return mx >= x && mx < x + RESET_W && my >= y && my < y + 12;
    }

    private boolean overView(double mx, double my) {
        int x = left() + VIEW_X, y = top() + VIEW_Y;
        return mx >= x && mx < x + VIEW_W && my >= y && my < y + VIEW_H;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        dragged = 0;
        if (overReset(mx, my)) {
            zoom = 1f;
            panX = 0;
            panY = 0;
            yaw = -32;
            pitch = 28;
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (button == 0 && dragged < 3 && overView(mx, my)) {
            picked = under(mx, my);
            return true;
        }
        return super.mouseReleased(mx, my, button);
    }

    /** The block drawn under the mouse: of those whose middle is near it, the one closest to the viewer. */
    @Nullable
    private BlockPos under(double mx, double my) {
        float reach = Math.max(4f, blockSize * 0.6f);
        Spot best = null;
        for (Spot s : spots) {
            if (Mth.square(s.x - mx) + Mth.square(s.y - my) <= reach * reach && (best == null || s.depth > best.depth)) {
                best = s;
            }
        }
        return best == null ? null : best.pos;
    }

    // ------------------------------------------------------------------ text

    private int left() {
        return (width - W) / 2;
    }

    private int top() {
        return (height - H) / 2;
    }

    private void small(GuiGraphics g, Component text, int x, int y, int colour) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(0.75f, 0.75f, 1f);
        g.drawString(font, text, 0, 0, colour, false);
        g.pose().popPose();
    }

    /** Small text on one line, squeezed to {@code w} where a long block name or language needs it. */
    private void fitted(GuiGraphics g, Component text, int x, int y, int w, int colour) {
        float s = Math.min(0.75f, w / (float) Math.max(1, font.width(text)));
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(s, s, 1f);
        g.drawString(font, text, 0, 0, colour, false);
        g.pose().popPose();
    }

    private static Component tr(String key, Object... args) {
        return Component.translatable("gui.bsp_core.interface." + key, args);
    }

    /** Whether the network goes on behind this cable or repeater but is not followed there: it has too many blocks. */
    private static boolean cut(Entry e) {
        return e.off() && (e.kind() == InterfaceViewPacket.CABLE || e.kind() == InterfaceViewPacket.REPEATER);
    }

    private static int colour(Entry e) {
        return cut(e) || e.missing() > 0 ? BAD : e.spare() > 0 ? SPARE : e.flow() > 0 ? OK : IDLE;
    }

    /** "600, 100 spare", "300, 200 short", "1000 full, 200 short", "500", or a dash for a cable that carries nothing. */
    private static String figure(Entry e) {
        if (e.missing() > 0) {
            return tr(e.full() ? "label.full" : "label.short", e.flow(), e.missing()).getString();
        }
        return e.flow() <= 0 ? "-" : e.spare() > 0 ? tr("label.spare", e.flow(), e.spare()).getString() : String.valueOf(e.flow());
    }

    // ------------------------------------------------------------------ the 3D view

    /** The cables that carry a label: one for each stretch between two forks, on the cable that brings the most into it. */
    @Nullable
    private InterfaceViewPacket speakersFor;
    private Set<BlockPos> speakers = Set.of();
    private Map<BlockPos, Entry> byPos = Map.of();

    private static Set<BlockPos> stretches(InterfaceViewPacket v) {
        Map<BlockPos, Entry> cables = new HashMap<>();
        for (Entry e : v.blocks()) {
            if (e.kind() == InterfaceViewPacket.CABLE) {
                cables.put(e.pos(), e);
            }
        }
        Set<BlockPos> forks = new HashSet<>();
        for (BlockPos p : cables.keySet()) {
            int n = 0;
            for (Direction d : Direction.values()) {
                n += cables.containsKey(p.relative(d)) ? 1 : 0;
            }
            if (n > 2) {
                forks.add(p);
            }
        }
        Set<BlockPos> seen = new HashSet<>(forks), out = new HashSet<>();
        for (BlockPos start : cables.keySet()) {
            if (!seen.add(start)) {
                continue;
            }
            int most = -1;
            List<BlockPos> best = new ArrayList<>();
            ArrayDeque<BlockPos> queue = new ArrayDeque<>(List.of(start));
            while (!queue.isEmpty()) {
                BlockPos p = queue.poll();
                int f = cables.get(p).flow();
                if (f > most) {
                    most = f;
                    best.clear();
                }
                if (f == most) {
                    best.add(p);
                }
                for (Direction d : Direction.values()) {
                    BlockPos n = p.relative(d);
                    if (cables.containsKey(n) && seen.add(n)) {
                        queue.add(n);
                    }
                }
            }
            // of the cables that bring the most, the one nearest their middle
            double cx = 0, cy = 0, cz = 0;
            for (BlockPos p : best) {
                cx += p.getX() / (double) best.size();
                cy += p.getY() / (double) best.size();
                cz += p.getZ() / (double) best.size();
            }
            BlockPos at = best.get(0);
            double near = Double.MAX_VALUE;
            for (BlockPos p : best) {
                double d = Mth.square(p.getX() - cx) + Mth.square(p.getY() - cy) + Mth.square(p.getZ() - cz);
                if (d < near) {
                    near = d;
                    at = p;
                }
            }
            out.add(at);
        }
        return out;
    }

    /** A box in one colour, each side lit a little differently so it reads as solid. */
    private static void box(VertexConsumer vc, Matrix4f m, float x0, float y0, float z0, float x1, float y1, float z1, int c) {
        quad(vc, m, c, 1f, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0);
        quad(vc, m, c, 0.5f, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1);
        quad(vc, m, c, 0.8f, x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0);
        quad(vc, m, c, 0.8f, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1);
        quad(vc, m, c, 0.65f, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0);
        quad(vc, m, c, 0.65f, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1);
    }

    private static void quad(VertexConsumer vc, Matrix4f m, int c, float k, float... p) {
        int r = (int) ((c >> 16 & 255) * k), g = (int) ((c >> 8 & 255) * k), b = (int) ((c & 255) * k);
        for (int i = 0; i < 12; i += 3) {
            vc.vertex(m, p[i], p[i + 1], p[i + 2]).color(r, g, b, 255).endVertex();
        }
    }

    /** A cable as a plain pipe in the colour of what it carries, with an arm on every side it joins. */
    private static void cable(VertexConsumer vc, Matrix4f m, BlockState state, int c) {
        float a = 5 / 16f, b = 11 / 16f;
        box(vc, m, a, a, a, b, b, b, c);
        for (Direction d : Direction.values()) {
            var side = TotemCableBlock.SIDES[d.get3DDataValue()];
            if (!state.hasProperty(side) || !state.getValue(side)) {
                continue;
            }
            float t = 6 / 16f, u = 10 / 16f;
            box(vc, m, d.getStepX() == 0 ? t : d.getStepX() < 0 ? 0 : b, d.getStepY() == 0 ? t : d.getStepY() < 0 ? 0 : b, d.getStepZ() == 0 ? t : d.getStepZ() < 0 ? 0 : b,
                    d.getStepX() == 0 ? u : d.getStepX() < 0 ? a : 1, d.getStepY() == 0 ? u : d.getStepY() < 0 ? a : 1, d.getStepZ() == 0 ? u : d.getStepZ() < 0 ? a : 1, c);
        }
    }

    private void structure(GuiGraphics g, InterfaceViewPacket v, float partialTick) {
        List<Label> labels = new ArrayList<>();
        spots.clear();
        int x = left() + VIEW_X, y = top() + VIEW_Y;
        int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, minY = minX, maxY = maxX, minZ = minX, maxZ = maxX;
        for (Entry e : v.blocks()) {
            BlockPos r = e.pos().subtract(v.pos());
            minX = Math.min(minX, r.getX());
            maxX = Math.max(maxX, r.getX() + 1);
            minY = Math.min(minY, r.getY());
            maxY = Math.max(maxY, r.getY() + 1);
            minZ = Math.min(minZ, r.getZ());
            maxZ = Math.max(maxZ, r.getZ() + 1);
        }
        float cx = (minX + maxX) / 2f, cy = (minY + maxY) / 2f, cz = (minZ + maxZ) / 2f;
        float span = Math.max(1f, Math.max(maxY - minY, Mth.sqrt(Mth.square(maxX - minX) + Mth.square(maxZ - minZ))));
        // as large as the view takes from where it is first looked at, with a margin for the labels
        float s = Mth.sin(32 * Mth.DEG_TO_RAD), c = Mth.cos(32 * Mth.DEG_TO_RAD), up = Mth.sin(28 * Mth.DEG_TO_RAD), flat = Mth.cos(28 * Mth.DEG_TO_RAD);
        float wide = (maxX - minX) * c + (maxZ - minZ) * s, high = ((maxX - minX) * s + (maxZ - minZ) * c) * up + (maxY - minY) * flat;
        float scale = Math.min((VIEW_W - 24) / wide, (VIEW_H - 24) / high) * zoom;
        blockSize = scale;
        var blocks = Minecraft.getInstance().getBlockRenderer();
        ScreenFit.scissor(g, x, y, x + VIEW_W, y + VIEW_H);
        var pose = g.pose();
        pose.pushPose();
        pose.translate(x + VIEW_W / 2f + panX, y + VIEW_H / 2f + panY, 300);
        pose.scale(scale, -scale, Math.min(scale, 250f / span)); // flattened toward the viewer, so a long line stays between the near and far planes
        pose.mulPose(Axis.XP.rotationDegrees(pitch));
        pose.mulPose(Axis.YP.rotationDegrees(yaw));
        pose.translate(-cx, -cy, -cz);
        float pulse = 0.9f + 0.1f * Mth.sin((ticks + partialTick) * 0.35f);
        if (v != speakersFor) { // worked out once per view the server sends, not every frame
            speakersFor = v;
            speakers = stretches(v);
            Map<BlockPos, Entry> by = new HashMap<>();
            v.blocks().forEach(e -> by.put(e.pos(), e));
            byPos = by;
        }
        for (Entry e : v.blocks()) {
            BlockPos r = e.pos().subtract(v.pos());
            BlockState state = minecraft.level == null ? null : minecraft.level.getBlockState(e.pos());
            boolean pipe = e.kind() == InterfaceViewPacket.CABLE;
            if (state == null || (state.isAir() && !pipe)) {
                continue;
            }
            pose.pushPose();
            pose.translate(r.getX() + 0.5, r.getY() + 0.5, r.getZ() + 0.5);
            float size = e.kind() == InterfaceViewPacket.REFUSED ? pulse : 1f;
            pose.scale(size, size, size);
            pose.translate(-0.5, -0.5, -0.5);
            if (pipe) {
                cable(g.bufferSource().getBuffer(RenderType.debugQuads()), pose.last().pose(), state, colour(e));
            } else {
                blocks.renderSingleBlock(state, pose, g.bufferSource(), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
            }
            if (e.pos().equals(picked)) {
                float in = pipe ? 0.25f : -0.03f;
                LevelRenderer.renderLineBox(pose, g.bufferSource().getBuffer(RenderType.lines()), in, in, in, 1 - in, 1 - in, 1 - in, 1f, 1f, 1f, 1f);
            }
            pose.popPose();
            Matrix4f m = pose.last().pose();
            Vector4f mid = new Vector4f(r.getX() + 0.5f, r.getY() + 0.5f, r.getZ() + 0.5f, 1f).mul(m);
            spots.add(new Spot(e.pos(), mid.x(), mid.y(), mid.z()));
            String text = label(e);
            if (text != null) {
                Vector4f p = new Vector4f(r.getX() + 0.5f, r.getY() + 1.1f, r.getZ() + 0.5f, 1f).mul(m);
                labels.add(new Label(p.x(), p.y(), text, labelColour(e), e.pos().equals(picked) || cut(e) ? 0 : e.kind() == InterfaceViewPacket.RECEIVER ? e.off() || e.missing() > 0 ? 3 : 4 : e.kind() == InterfaceViewPacket.CABLE ? 2 : 1,
                        e.kind() == InterfaceViewPacket.EXTRACTOR && !e.pos().equals(picked) ? e.flow() : 0));
            }
        }
        g.flush();
        pose.popPose();
        // a label that would cover another is left out: zoom in, or click the block, for the rest
        addUpSources(labels);
        labels.sort(java.util.Comparator.comparingInt(Label::rank));
        List<Label> drawn = new ArrayList<>();
        for (Label l : labels) {
            float w = font.width(l.text) * 0.6f;
            if (drawn.stream().anyMatch(o -> Math.abs(o.x - l.x) < (w + font.width(o.text) * 0.6f) / 2 + 2 && Math.abs(o.y - l.y) < 7)) {
                continue;
            }
            drawn.add(l);
            g.pose().pushPose();
            g.pose().translate(l.x - w / 2, l.y - 4, 600);
            g.pose().scale(0.6f, 0.6f, 1f);
            g.fill(-1, -1, font.width(l.text) + 1, 9, 0xC0101018);
            g.drawString(font, l.text, 0, 0, l.colour, false);
            g.pose().popPose();
        }
        g.disableScissor();
    }

    /** Sources whose figures would cover each other share one, with what they give together: "1100 from 2". */
    private void addUpSources(List<Label> labels) {
        for (int i = 0; i < labels.size(); i++) {
            Label a = labels.get(i);
            if (a.gives <= 0) {
                continue;
            }
            int sum = a.gives, n = 1;
            for (int j = labels.size() - 1; j > i; j--) {
                Label b = labels.get(j);
                if (b.gives > 0 && Math.abs(a.x - b.x) < (font.width(a.text) + font.width(b.text)) * 0.3f + 2 && Math.abs(a.y - b.y) < 7) {
                    sum += b.gives;
                    n++;
                    labels.remove(j);
                }
            }
            if (n > 1) {
                labels.set(i, new Label(a.x, a.y, tr("label.sources", sum, n).getString(), a.colour, a.rank, 0));
            }
        }
    }

    @Nullable
    private String label(Entry e) {
        return switch (e.kind()) {
            case InterfaceViewPacket.INTERFACE -> null;
            case InterfaceViewPacket.REFUSED -> tr("refused").getString();
            case InterfaceViewPacket.CABLE -> cut(e) ? tr("cut").getString() : speakers.contains(e.pos()) || e.pos().equals(picked) ? figure(e) : null;
            case InterfaceViewPacket.RECEIVER -> e.off() ? tr("far").getString() : e.missing() > 0 ? e.flow() + "/" + e.need() : String.valueOf(e.flow());
            case InterfaceViewPacket.EXTRACTOR -> String.valueOf(e.flow());
            default -> cut(e) ? tr("cut").getString() : e.off() ? tr("shut").getString() : figure(e);
        };
    }

    private static int labelColour(Entry e) {
        return switch (e.kind()) {
            case InterfaceViewPacket.REFUSED -> BAD;
            case InterfaceViewPacket.EXTRACTOR -> GOLD & 0xFFFFFF;
            case InterfaceViewPacket.RECEIVER -> e.off() || e.missing() > 0 ? BAD : e.flow() > 0 ? FED : MUTED;
            default -> e.off() ? BAD : e.flow() <= 0 && e.missing() <= 0 ? MUTED : colour(e);
        };
    }

    // ------------------------------------------------------------------ the column on the right

    private record Line(Component text, int colour) {
    }

    /** What the box says: the picked block's figures, or what the line is made of. */
    private List<Line> about(InterfaceViewPacket v) {
        List<Line> out = new ArrayList<>();
        Entry e = picked == null ? null : byPos.get(picked);
        if (e == null || minecraft == null || minecraft.level == null) {
            int cables = 0, repeaters = 0, machines = 0;
            for (Entry b : v.blocks()) {
                switch (b.kind()) {
                    case InterfaceViewPacket.CABLE, InterfaceViewPacket.VALVE -> cables++;
                    case InterfaceViewPacket.REPEATER -> repeaters++;
                    case InterfaceViewPacket.RECEIVER -> machines++;
                    default -> { }
                }
            }
            out.add(new Line(tr("line"), TEXT));
            out.add(new Line(tr("cables", cables, repeaters), MUTED));
            out.add(new Line(tr("receivers", machines), MUTED));
            if (v.max() > 0) {
                out.add(new Line(tr("members", v.members(), v.max()), v.members() >= v.max() ? BAD : MUTED));
            }
            out.add(v.blocks().stream().anyMatch(InterfaceScreen::cut) ? new Line(tr("cut.line", com.mrgregles.bsp_core.plasma.PlasmaNetwork.SEARCH_LIMIT), BAD) : new Line(tr("pick"), TEXT));
            return out;
        }
        BlockState state = minecraft.level.getBlockState(e.pos());
        out.add(new Line(state.getBlock().getName(), TEXT));
        switch (e.kind()) {
            case InterfaceViewPacket.INTERFACE -> {
                if (v.max() > 0) {
                    out.add(new Line(tr("members", v.members(), v.max()), v.members() >= v.max() ? BAD : MUTED));
                }
            }
            case InterfaceViewPacket.REFUSED -> out.add(new Line(tr("legend.refused"), BAD));
            case InterfaceViewPacket.EXTRACTOR -> out.add(new Line(tr("gives", e.flow()), GOLD & 0xFFFFFF));
            case InterfaceViewPacket.RECEIVER -> {
                if (state.hasProperty(PlasmaInjectorBlock.FACING) && state.getBlock() instanceof PlasmaInjectorBlock) {
                    BlockState on = minecraft.level.getBlockState(e.pos().relative(state.getValue(PlasmaInjectorBlock.FACING)));
                    if (!on.isAir()) {
                        out.add(new Line(tr("on", on.getBlock().getName()), MUTED));
                    }
                }
                if (com.mrgregles.bsp_core.plasma.PlasmaPortBlock.inMachine(state) && state.getBlock() instanceof com.mrgregles.bsp_core.plasma.PlasmaPortBlock) {
                    BlockState of = minecraft.level.getBlockState(com.mrgregles.bsp_core.plasma.PlasmaPortBlock.controller(e.pos(), state));
                    if (!of.isAir()) {
                        out.add(new Line(tr("on", of.getBlock().getName()), MUTED));
                    }
                }
                if (e.off()) {
                    out.add(new Line(tr("far.help"), BAD));
                } else if (e.need() < 0) {
                    out.add(new Line(tr("takes", e.flow()), e.flow() > 0 ? FED : MUTED));
                } else {
                    out.add(new Line(tr("gets", e.flow(), e.need()), TEXT));
                    out.add(e.missing() > 0 ? new Line(tr("short", e.missing()), BAD) : new Line(tr("full"), FED));
                }
            }
            default -> {
                if (e.off()) {
                    out.add(new Line(tr(cut(e) ? "cut.help" : "shut"), BAD));
                    break;
                }
                out.add(new Line(tr("passes", e.flow()), TEXT));
                if (e.missing() > 0) {
                    out.add(new Line(tr("short", e.missing()), BAD));
                    if (e.full()) {
                        out.add(new Line(tr("fullup"), BAD));
                    }
                }
                if (e.spare() > 0) {
                    out.add(e.missing() > 0 ? new Line(tr("blocked", e.spare()), BAD) : new Line(tr("spare", e.spare()), SPARE));
                }
                if (e.missing() <= 0 && e.spare() <= 0 && e.flow() > 0) {
                    out.add(new Line(tr("enough"), OK));
                }
            }
        }
        return out;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        int x = left(), y = top();
        g.fill(x - 1, y - 1, x + W + 1, y + H + 1, TQ);
        g.fill(x, y, x + W, y + H, BG);
        g.drawString(font, title.getString().toUpperCase(Locale.ROOT), x + 10, y + 8, TQ & 0xFFFFFF, false);
        g.fill(x + VIEW_X - 1, y + VIEW_Y - 1, x + VIEW_X + VIEW_W + 1, y + VIEW_Y + VIEW_H + 1, DIM);
        g.fill(x + VIEW_X, y + VIEW_Y, x + VIEW_X + VIEW_W, y + VIEW_Y + VIEW_H, SLOT_BG);
        InterfaceViewPacket v = view != null && view.pos().equals(pos) ? view : null;
        if (v == null || v.blocks().isEmpty()) {
            super.render(g, mouseX, mouseY, partialTick);
            return;
        }
        structure(g, v, partialTick);
        int cx = x + LIST_X, row = y + VIEW_Y;
        g.drawString(font, tr("supply", v.supply()), cx, row, GOLD & 0xFFFFFF, false);
        fitted(g, v.cloak() > 0 ? tr("cloak", v.supply() + v.cloak(), v.cloak()) : tr("sources", v.sources()), cx, row + 11, COL_W, MUTED); // Cloaking takes its share before the extractors
        row += 22;
        fitted(g, tr("needed", v.needed()), cx, row, COL_W, TEXT);
        row += 9;
        if (v.stored() > 0) {
            fitted(g, tr("stored", v.stored()), cx, row, COL_W, TEXT);
            row += 9;
        }
        if (v.shortBy() > 0) {
            fitted(g, tr("short", v.shortBy()), cx, row, COL_W, BAD);
            row += 9;
        }
        if (v.blocked() > 0) {
            fitted(g, tr("blocked", v.blocked()), cx, row, COL_W, BAD);
            row += 9;
        }
        if (v.spare() > 0) {
            fitted(g, tr("spare", v.spare()), cx, row, COL_W, SPARE);
            row += 9;
        }
        if (v.lost() > 0 && row + 8 < y + BOX_Y + 3) {
            fitted(g, tr("lost", v.lost()), cx, row, COL_W, MUTED);
        }
        // the box
        Entry on = picked == null ? null : byPos.get(picked);
        int edge = on == null ? DIM : 0xFF000000 | labelColour(on), by = y + BOX_Y + 4;
        g.fill(cx - 1, by - 1, cx + COL_W + 1, by + BOX_H + 1, edge);
        g.fill(cx, by, cx + COL_W, by + BOX_H, SLOT_BG);
        int ly = by + 5;
        for (Line l : about(v)) {
            fitted(g, l.text, cx + 5, ly, COL_W - 10, l.colour);
            ly += 10;
        }
        row = by + BOX_H + 7;
        fitted(g, tr("legend.ok"), cx, row, COL_W, OK);
        fitted(g, tr("legend.spare"), cx, row + 9, COL_W, SPARE);
        fitted(g, tr("legend.short"), cx, row + 18, COL_W, BAD);
        row += 31;
        for (var line : CashMachine.lines(font, tr("help"), Math.round(COL_W / 0.75f))) { // wrapped to the column, so nothing runs past the edge
            g.pose().pushPose();
            g.pose().translate(cx, row, 0);
            g.pose().scale(0.75f, 0.75f, 1f);
            g.drawString(font, line, 0, 0, MUTED, false);
            g.pose().popPose();
            row += 8;
        }
        // the reset button under the view
        int bx = x + VIEW_X, bt = y + VIEW_Y + VIEW_H + 4;
        boolean hover = overReset(mouseX, mouseY);
        g.fill(bx, bt, bx + RESET_W, bt + 12, hover ? TQ : DIM);
        g.fill(bx + 1, bt + 1, bx + RESET_W - 1, bt + 11, SLOT_BG);
        String reset = tr("reset").getString();
        small(g, Component.literal(reset), bx + RESET_W / 2 - Math.round(font.width(reset) * 0.375f), bt + 3, hover ? TQ & 0xFFFFFF : TEXT);
        small(g, tr("zoom", Math.round(zoom * 100)), bx + RESET_W + 6, bt + 3, MUTED);
        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    public int panelWidth() {
        return W;
    }

    @Override
    public int panelHeight() {
        return H;
    }
}
