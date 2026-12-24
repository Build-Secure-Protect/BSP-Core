package com.mrgregles.bsp_core.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.relocation.region.Region;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;

/**
 * The region's outline in the world (RL-11), shown for a minute from the core's screen: the region's box in turquoise, each pylon
 * standing near its surface lit, the landing's blocked spots in red and the landing's box in gold when it is in this world.
 */
@Mod.EventBusSubscriber(modid = BSPCore.MODID, value = Dist.CLIENT)
public final class RelocationOutline {
    private static final int TICKS = 20 * 60;
    @Nullable
    private static AABB region, landing;
    private static long[] pylons = new long[0], blocked = new long[0];
    private static long until;

    private RelocationOutline() {}

    static void show(BlockPos core, Region r, Direction facing, long[] pylonList, long[] blockedList, @Nullable BlockPos beacon, String landingWorld) {
        BlockPos[] b = r.bounds(core, facing);
        region = new AABB(b[0], b[1].offset(1, 1, 1));
        landing = null;
        var mc = Minecraft.getInstance();
        if (beacon != null && mc.level != null && mc.level.dimension().location().toString().equals(landingWorld)) {
            BlockPos[] l = r.bounds(beacon, facing);
            landing = new AABB(l[0], l[1].offset(1, 1, 1));
        }
        pylons = pylonList;
        blocked = landing == null ? new long[0] : blockedList;
        until = mc.level == null ? 0 : mc.level.getGameTime() + TICKS;
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent e) {
        var mc = Minecraft.getInstance();
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || region == null || mc.level == null || mc.level.getGameTime() > until) {
            return;
        }
        PoseStack pose = e.getPoseStack();
        Vec3 cam = e.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        var lines = buffers.getBuffer(RenderType.lines());
        pose.pushPose();
        pose.translate(-cam.x, -cam.y, -cam.z);
        LevelRenderer.renderLineBox(pose, lines, region, 0.1f, 0.83f, 0.69f, 1f);
        if (landing != null) {
            LevelRenderer.renderLineBox(pose, lines, landing, 1f, 0.82f, 0.23f, 1f);
        }
        for (long p : pylons) {
            LevelRenderer.renderLineBox(pose, lines, new AABB(BlockPos.of(p)).inflate(.05), 0.1f, 0.83f, 0.69f, 1f);
        }
        for (long p : blocked) {
            LevelRenderer.renderLineBox(pose, lines, new AABB(BlockPos.of(p)).inflate(.02), 1f, 0.42f, 0.36f, 1f);
        }
        pose.popPose();
        buffers.endBatch(RenderType.lines());
    }
}
