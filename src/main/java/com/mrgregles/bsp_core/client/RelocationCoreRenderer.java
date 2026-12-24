package com.mrgregles.bsp_core.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.mrgregles.bsp_core.client.relocation.Geo;
import com.mrgregles.bsp_core.client.relocation.Mesh;
import com.mrgregles.bsp_core.client.relocation.MovingParts;
import com.mrgregles.bsp_core.relocation.machine.RelocationCoreBlock;
import com.mrgregles.bsp_core.relocation.machine.RelocationCoreBlockEntity;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * The Base Teleporter's public screen (RL-12, Q72; round 2 pick C, Void Glyphs): on the core's front, made bigger by Display Panels
 * joined beside it in the same plane (up to 5 by 3). The moving void shows through, the time left is written in glowing glyphs, and a
 * ring of runes closes in as the charge builds. Everyone can read it: it is the only place enemies see the time. Idle it shows a
 * diamond, a finished jump the empty set.
 */
public class RelocationCoreRenderer implements BlockEntityRenderer<RelocationCoreBlockEntity> {
    private static final int VOID = 0xFF0A0414, GLOW = 0x3A1A6A, LILAC = 0xFFE8C8FF, RUNE = 0xB58CFF;
    private final Font font;

    public RelocationCoreRenderer(BlockEntityRendererProvider.Context ctx) {
        this.font = ctx.getFont();
    }

    private static float yRot(Direction facing) {
        return switch (facing) {
            case EAST -> 90;
            case SOUTH -> 180;
            case WEST -> 270;
            default -> 0;
        };
    }

    private static void quad(VertexConsumer vc, Matrix4f m, float x0, float y0, float x1, float y1, float z, int argb) {
        int a = argb >>> 24, r = (argb >> 16) & 0xFF, g = (argb >> 8) & 0xFF, b = argb & 0xFF;
        for (int i = 0; i < 8; i++) { // once round for each side it is seen from
            int k = i < 4 ? i : 7 - i;
            vc.vertex(m, k < 2 ? x0 : x1, k == 1 || k == 2 ? y1 : y0, z).color(r, g, b, a).uv2(LightTexture.FULL_BRIGHT).endVertex();
        }
    }

    @Override
    public void render(RelocationCoreBlockEntity core, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (core.getLevel() == null || !core.getBlockState().hasProperty(RelocationCoreBlock.FACING)) {
            return;
        }
        float t = AnimTime.ticks(partial);
        int[] r = core.clientRect;
        // in the turned frame the front is the face at z = 0; the viewer's right is -x, so a panel `a` columns to the right spans -a..-a+1
        // with Display Panels the screen stands just in front of the core's monitor and casing (RL-16 U10)
        float x0 = -r[2], x1 = 1 - r[0], y0 = r[1], y1 = r[3] + 1, inset = 1f / 16, front = -1.3f / 16;
        boolean alone = r[0] == 0 && r[1] == 0 && r[2] == 0 && r[3] == 1, full = Detail.full(core);
        if (alone) { // the core alone: the screen is its monitor's face (RL-13b1)
            x0 = 3.6f / 16;
            x1 = 12.4f / 16;
            y0 = 7.4f / 16;
            y1 = 11.6f / 16;
            inset = 0;
            front = -1.2f / 16;
        }
        float w = x1 - x0, h = y1 - y0;
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-yRot(core.getBlockState().getValue(RelocationCoreBlock.FACING))));
        pose.translate(-0.5, 0, -0.5);
        engine(pose, buffers, light, t / 20f, full);
        Matrix4f m = pose.last().pose();
        VertexConsumer vc = buffers.getBuffer(RenderType.textBackground());
        float z = front;
        quad(vc, m, x0 + inset, y0 + inset, x1 - inset, y1 - inset, z, VOID);
        // the void's glow, breathing, brighter towards the middle
        float cx = (x0 + x1) / 2, cy = (y0 + y1) / 2, breathe = 0.5f + 0.5f * Mth.sin(t * 0.08f);
        for (int i = 1; i <= 4; i++) {
            float k = 1 - i * 0.2f;
            int a = (int) ((0x18 + 0x10 * breathe) * i);
            quad(vc, m, cx - w / 2 * k, cy - h / 2 * k, cx + w / 2 * k, cy + h / 2 * k, z - 0.0005f * i, (Math.min(255, a) << 24) | GLOW);
        }
        String state = core.screenState == null ? "IDLE" : core.screenState;
        double p = 0;
        if ("CHARGING".equals(state)) {
            long left = Math.max(0, core.screenEnd - core.getLevel().getGameTime());
            p = core.screenTotal <= 0 ? 0 : Mth.clamp(1 - left / (double) core.screenTotal, 0, 1);
        }
        // the ring of runes, closing in as the charge builds
        float radius = Math.min(w, h) / 2 * (float) (0.9 - 0.5 * p), size = Math.min(w, h) * 0.035f;
        int runes = alone && !full ? 0 : 16; // on the monitor alone they are specks from afar
        for (int i = 0; i < runes; i++) {
            double a = i * Math.PI * 2 / runes + t * 0.02;
            float rx = cx + (float) Math.cos(a) * radius, ry = cy + (float) Math.sin(a) * radius;
            int alpha = (int) (0x90 + 0x60 * Math.sin(t * 0.2 + i));
            quad(vc, m, rx - size, ry - size, rx + size, ry + size, z - 0.003f, (Math.max(0, Math.min(255, alpha)) << 24) | RUNE);
        }
        // the glyphs: as large as the screen allows
        Component c = TEXT.get(core, core.getLevel(), RelocationCoreRenderer::text);
        float tw = Math.max(1, font.width(c)), k = Math.min(w * 0.7f / tw, h * 0.4f / 9f);
        pose.pushPose();
        pose.translate(cx, cy, z - 0.004f);
        pose.mulPose(Axis.YP.rotationDegrees(180)); // the text faces the front (-z), where it is read (RL-16 U2)
        pose.scale(k, -k, k);
        font.drawInBatch(c, -tw / 2, -4.5f, LILAC, false, pose.last().pose(), buffers, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
        pose.popPose();
        pose.popPose();
    }

    /** What the screen says: the time left while charging, a sign otherwise. */
    private static Component text(RelocationCoreBlockEntity core) {
        String state = core.screenState == null ? "IDLE" : core.screenState;
        if ("CHARGING".equals(state)) {
            int s = (int) ((Math.max(0, core.screenEnd - core.getLevel().getGameTime()) + 19) / 20);
            return Component.literal((s / 60) + ":" + (s % 60 < 10 ? "0" : "") + s % 60);
        }
        return Component.literal("MOVING".equals(state) ? "\u2205" : "CHECKING".equals(state) ? "\u2026" : "\u25C7");
    }

    private static final PerTick<RelocationCoreBlockEntity, Component> TEXT = new PerTick<>();
    private static Mesh.Pair[] rings;
    private static Mesh.Pair orb, halo;
    private static final Mesh[] ARCS = new Mesh[3];

    /** The engine (RL-13b2): three geared rings turning at the foot, the void orb in the glass with its breathing halo and flickering arcs. */
    private static void engine(PoseStack pose, MultiBufferSource buffers, int light, float t, boolean full) {
        if (rings == null) {
            rings = new Mesh.Pair[3];
            for (int i = 0; i < 3; i++) {
                int k = i;
                rings[i] = Mesh.Pair.of((g, far) -> {
                    if (far) {
                        MovingParts.coreRingFar(g, k);
                    } else {
                        MovingParts.coreRing(g, k);
                    }
                });
                ARCS[i] = Mesh.of(g -> g.tube(new float[]{0, 0, 0},
                        new float[]{4.4f * (float) Math.cos(k * 2.1), -4.5f + k * 3, 4.4f * (float) Math.sin(k * 2.1)}, .12f, 5, Geo.Tex.glow(0xB58CFF)));
            }
            orb = Mesh.Pair.of(MovingParts::coreOrb);
            halo = Mesh.Pair.of(MovingParts::coreHalo);
        }
        pose.pushPose();
        pose.translate(.5, 7 / 16f, .5);
        for (int i = 0; i < 3; i++) {
            pose.pushPose();
            switch (i) {
                case 0 -> pose.mulPose(Axis.YP.rotation(t * .7f));
                case 1 -> pose.mulPose(Axis.XP.rotation(t * 1.1f));
                default -> {
                    pose.mulPose(Axis.YP.rotation(-t * 1.6f));
                    pose.mulPose(Axis.XP.rotation(t * .4f));
                }
            }
            rings[i].at(full).draw(pose, buffers, light);
            pose.popPose();
        }
        pose.popPose();
        pose.pushPose();
        pose.translate(.5, 21.5 / 16f, .5);
        for (int i = 0; full && i < 3; i++) { // the arcs are hair-thin
            if (Math.sin(t * 7 + i * 2) > .3) {
                ARCS[i].draw(pose, buffers, light);
            }
        }
        pose.pushPose();
        pose.mulPose(Axis.YP.rotation(t * .6f));
        orb.at(full).draw(pose, buffers, light);
        pose.popPose();
        float k = 1 + .06f * Mth.sin(t * 4);
        pose.scale(k, k, k);
        halo.at(full).draw(pose, buffers, light, .3f);
        pose.popPose();
    }

    /** A wide screen's panels may stand in the next chunk section. */
    @Override
    public boolean shouldRenderOffScreen(RelocationCoreBlockEntity core) {
        return Culling.leavesSection(core);
    }

    /** Not while the pack's Entity Culling finds it hidden behind blocks, nor for a shader pack's shadows: engine and screen are within the casing. */
    @Override
    public boolean shouldRender(RelocationCoreBlockEntity core, net.minecraft.world.phys.Vec3 camera) {
        return !Culling.hidden(core) && !Detail.shadowPass() && BlockEntityRenderer.super.shouldRender(core, camera);
    }
}
