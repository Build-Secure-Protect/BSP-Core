package com.mrgregles.bsp_core.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.riftchest.RiftChestBlock;
import com.mrgregles.bsp_core.riftchest.RiftChestBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.model.data.ModelData;

/**
 * Draws what moves and glows on a Rift Chest (the Core Panel look); the body is the block model (tools/gen_rift_chest_assets.py). The lid
 * with its glass dome is its own baked model and swings open on its back edge like an ender chest's. Inside the dome the Dimensional Core
 * turns and bobs with a ring of Tetrium motes round it. The Illyrium parts glow (Q5): the seam under the lid while it is shut, the eye on
 * the latch (brighter while open), the ring under the dome (brighter while open), the inside while the lid is up, and the three team
 * lights under the latch (Q77), left to right as seen from the front: reach, open somewhere, items queued (blinking).
 * Light for the rest is taken from the brightest neighbouring block (the air beside it). Everything goes into the cutout block sheet: tinted parts are a white
 * sprite, so a room of chests is not a draw call per chest.
 */
public class RiftChestRenderer implements BlockEntityRenderer<RiftChestBlockEntity> {
    public static final ResourceLocation LID = new ResourceLocation(BSPCore.MODID, "block/rift_chest_lid"),
            PORT_ITEM = new ResourceLocation(BSPCore.MODID, "block/rift_chest_port_item"), PORT_FLUID = new ResourceLocation(BSPCore.MODID, "block/rift_chest_port_fluid");
    private static final int STRIP_TAKING = 0xFF58F29A, STRIP_REFUSING = 0xFFE0473A;
    /** The port's centre height on its face, as tools/gen_rift_chest_assets.py PORT_CY. */
    private static final float PORT_CY = 4.8f;
    private static final ResourceLocation WHITE = new ResourceLocation(BSPCore.MODID, "block/rift_chest_white"),
            CORE = new ResourceLocation(BSPCore.MODID, "block/rift_chest_core");
    private static final int TEAL = 0xFF19D3B0, TEAL_HI = 0xFF8CFFE6, SEAM = 0xFF0B8F78, AMBER = 0xFFF2B544, OFF = 0xFF0B2A26, MOTE = 0xFFB49CE6;
    /**
     * The team lights' centres (model pixels, the chest facing north), as tools/gen_rift_chest_assets.py LIGHTS_X, in the order reach, open,
     * queued: seen from the front a model's high x is on the left, so reach (the guide's "left light") sits at x 10.5.
     */
    private static final float[] LIGHT_X = {10.5f, 8f, 5.5f};
    /** The lights' centre height, as the middle of tools/gen_rift_chest_assets.py LIGHTS_Y. */
    private static final float LIGHT_CY = 4.6f;

    public RiftChestRenderer(BlockEntityRendererProvider.Context ctx) {}

    private static float yRot(Direction facing) {
        return switch (facing) {
            case EAST -> 90;
            case SOUTH -> 180;
            case WEST -> 270;
            default -> 0;
        };
    }

    private static int brighter(int a, int b) {
        return LightTexture.pack(Math.max(LightTexture.block(a), LightTexture.block(b)), Math.max(LightTexture.sky(a), LightTexture.sky(b)));
    }

    private static void vertex(VertexConsumer vc, PoseStack.Pose pose, float x, float y, float z, int argb, float u, float v, int light, float nx, float ny, float nz) {
        vc.vertex(pose.pose(), x, y, z).color((argb >> 16) & 0xFF, (argb >> 8) & 0xFF, argb & 0xFF, argb >>> 24).uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(pose.normal(), nx, ny, nz).endVertex();
    }

    /** A flat quad facing north (-z) at depth {@code z}, both windings, corners in model pixels. */
    private static void front(VertexConsumer vc, PoseStack.Pose pose, TextureAtlasSprite white, float x0, float y0, float x1, float y1, float z, int argb, int light) {
        float u = white.getU(8), v = white.getV(8);
        float[][] q = {{x0, y0}, {x0, y1}, {x1, y1}, {x1, y0}};
        for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; i < 4; i++) {
                float[] p = q[pass == 0 ? i : 3 - i];
                vertex(vc, pose, p[0] / 16, p[1] / 16, z / 16, argb, u, v, light, 0, 0, pass == 0 ? -1 : 1);
            }
        }
    }

    /** A flat quad facing up at height {@code y}, both windings, corners in model pixels. */
    private static void flat(VertexConsumer vc, PoseStack.Pose pose, TextureAtlasSprite white, float x0, float z0, float x1, float z1, float y, int argb, int light) {
        float u = white.getU(8), v = white.getV(8);
        float[][] q = {{x0, z0}, {x0, z1}, {x1, z1}, {x1, z0}};
        for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; i < 4; i++) {
                float[] p = q[pass == 0 ? i : 3 - i];
                vertex(vc, pose, p[0] / 16, y / 16, p[1] / 16, argb, u, v, light, 0, pass == 0 ? 1 : -1, 0);
            }
        }
    }

    /** A round light facing north: two crossed quads, {@code w} by {@code h} and {@code h} by {@code w}, centred on (cx, cy). */
    private static void dot(VertexConsumer vc, PoseStack.Pose pose, TextureAtlasSprite white, float cx, float cy, float w, float h, float z, int argb, int light) {
        front(vc, pose, white, cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2, z, argb, light);
        front(vc, pose, white, cx - h / 2, cy - w / 2, cx + h / 2, cy + w / 2, z - 0.01f, argb, light);
    }

    /** A box centred on the origin, {@code half} pixels each way, each face the whole sprite. */
    private static void cube(VertexConsumer vc, PoseStack.Pose pose, TextureAtlasSprite s, float half, int argb, int light) {
        float h = half / 16, u0 = s.getU0(), u1 = s.getU1(), v0 = s.getV0(), v1 = s.getV1();
        float[][][] faces = {
                {{-h, -h, -h}, {-h, h, -h}, {h, h, -h}, {h, -h, -h}, {0, 0, -1}},
                {{h, -h, h}, {h, h, h}, {-h, h, h}, {-h, -h, h}, {0, 0, 1}},
                {{-h, -h, h}, {-h, h, h}, {-h, h, -h}, {-h, -h, -h}, {-1, 0, 0}},
                {{h, -h, -h}, {h, h, -h}, {h, h, h}, {h, -h, h}, {1, 0, 0}},
                {{-h, h, -h}, {-h, h, h}, {h, h, h}, {h, h, -h}, {0, 1, 0}},
                {{-h, -h, h}, {-h, -h, -h}, {h, -h, -h}, {h, -h, h}, {0, -1, 0}}};
        float[][] uv = {{u0, v1}, {u0, v0}, {u1, v0}, {u1, v1}};
        for (float[][] f : faces) {
            for (int i = 0; i < 4; i++) {
                vertex(vc, pose, f[i][0], f[i][1], f[i][2], argb, uv[i][0], uv[i][1], light, f[4][0], f[4][1], f[4][2]);
            }
        }
    }

    @Override
    public void render(RiftChestBlockEntity chest, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        BlockState state = chest.getBlockState();
        if (chest.getLevel() == null || !state.hasProperty(RiftChestBlock.FACING)) {
            return;
        }
        Direction facing = state.getValue(RiftChestBlock.FACING);
        BlockPos p = chest.getBlockPos();
        // light from the brightest neighbour: a solid one reads dark, so this is the air beside the chest, whichever side it is on
        int lit = 0;
        for (Direction d : Direction.values()) {
            lit = brighter(lit, LevelRenderer.getLightColor(chest.getLevel(), p.relative(d)));
        }
        VertexConsumer vc = buffers.getBuffer(Sheets.cutoutBlockSheet());
        var atlas = Minecraft.getInstance().getModelManager().getAtlas(InventoryMenu.BLOCK_ATLAS);
        TextureAtlasSprite white = atlas.getSprite(WHITE), core = atlas.getSprite(CORE);
        float t = AnimTime.ticks(partial) / 20f + (p.asLong() % 13);
        int lights = chest.lights();

        // the ports, each turned from the model's north face to the face it is on, and its status strip under the socket
        for (Direction d : Direction.values()) {
            var kind = chest.port(d);
            if (kind == com.mrgregles.bsp_core.riftchest.RiftPorts.Kind.NONE) {
                continue;
            }
            pose.pushPose();
            if (d == Direction.DOWN) {
                pose.translate(0, -0.6 / 16, -3.2 / 16); // below the base slab, and centred under the chest
            }
            pose.translate(0.5, 0.5, 0.5);
            switch (d) {
                case SOUTH -> pose.mulPose(Axis.YP.rotationDegrees(180));
                case WEST -> pose.mulPose(Axis.YP.rotationDegrees(90));
                case EAST -> pose.mulPose(Axis.YP.rotationDegrees(-90));
                case DOWN -> pose.mulPose(Axis.XP.rotationDegrees(-90));
                default -> { }
            }
            pose.translate(-0.5, -0.5, -0.5);
            int faceLit = brighter(lit, LevelRenderer.getLightColor(chest.getLevel(), p.relative(d)));
            BakedModel port = Minecraft.getInstance().getModelManager().getModel(kind == com.mrgregles.bsp_core.riftchest.RiftPorts.Kind.ITEM ? PORT_ITEM : PORT_FLUID);
            Minecraft.getInstance().getBlockRenderer().getModelRenderer().renderModel(pose.last(), vc, state, port, 1f, 1f, 1f, faceLit, overlay, ModelData.EMPTY, null);
            int status = chest.portStatus(d);
            int strip = status == RiftChestBlockEntity.PORT_TAKING ? STRIP_TAKING : status == RiftChestBlockEntity.PORT_REFUSING ? STRIP_REFUSING : OFF;
            front(vc, pose.last(), white, 4.5f, PORT_CY - 3.95f, 11.5f, PORT_CY - 3.55f, 0.45f, strip, strip == OFF ? faceLit : LightTexture.FULL_BRIGHT);
            pose.popPose();
        }

        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-yRot(facing)));
        pose.translate(-0.5, 0, -0.5);

        // the three team lights, just in front of their sockets (z 0.55); ports never go on the front
        boolean blinkOn = (t % 1f) < 0.5f;
        int[] colour = {(lights & RiftChestBlockEntity.LIGHT_REACH) != 0 ? TEAL : OFF, (lights & RiftChestBlockEntity.LIGHT_OPEN) != 0 ? AMBER : OFF,
                (lights & RiftChestBlockEntity.LIGHT_QUEUED) != 0 && blinkOn ? TEAL : OFF};
        for (int i = 0; i < 3; i++) {
            dot(vc, pose.last(), white, LIGHT_X[i], LIGHT_CY, 1.1f, 0.7f, 0.5f, colour[i], colour[i] == OFF ? lit : LightTexture.FULL_BRIGHT);
        }

        // the lid, hinged on its back edge (y 10, z 15 in model pixels), with what rides on it
        float open = chest.openness(partial);
        open = 1 - open;
        open = 1 - open * open * open;
        if (open > 0.01f) { // while the lid is up the rift glows across the dark inside
            flat(vc, pose.last(), white, 4f, 7f, 12f, 9f, 10.06f, SEAM, LightTexture.FULL_BRIGHT);
            flat(vc, pose.last(), white, 3f, 7.6f, 13f, 8.4f, 10.08f, TEAL_HI, LightTexture.FULL_BRIGHT);
        }
        pose.translate(0, 10 / 16f, 15 / 16f);
        pose.mulPose(Axis.XP.rotation(open * (float) Math.PI / 2));
        pose.translate(0, -10 / 16f, -15 / 16f);
        BakedModel lid = Minecraft.getInstance().getModelManager().getModel(LID);
        Minecraft.getInstance().getBlockRenderer().getModelRenderer().renderModel(pose.last(), vc, state, lid, 1f, 1f, 1f, lit, overlay, ModelData.EMPTY, null);
        if (open < 0.01f) {
            front(vc, pose.last(), white, 1.5f, 10.05f, 14.5f, 10.35f, 0.8f, SEAM, LightTexture.FULL_BRIGHT); // the lit seam in its groove
        }
        front(vc, pose.last(), white, 7.6f, 8.3f, 8.4f, 9.7f, -0.05f, open > 0.01f ? TEAL_HI : TEAL, LightTexture.FULL_BRIGHT); // the latch's eye
        int ring = open > 0.01f ? TEAL_HI : SEAM; // the Illyrium ring on the dome's base, seen through the glass
        flat(vc, pose.last(), white, 4.8f, 6f, 11.2f, 10f, 15.96f, ring, LightTexture.FULL_BRIGHT); // clear of the lip (15.9) at a distance
        flat(vc, pose.last(), white, 6f, 4.8f, 10f, 11.2f, 15.97f, ring, LightTexture.FULL_BRIGHT);

        // the Dimensional Core in the dome, turning and bobbing, and its ring of motes
        // the core's centre and bob keep its tilted corners (1.67 px below its centre) clear of the dome's base (15.97) and the motes under the dome's top step
        float spin = t * 0.8f, bob = (float) Math.sin(t * 1.4f) * 0.15f;
        pose.pushPose();
        pose.translate(8 / 16f, (17.8f + bob) / 16f, 8 / 16f);
        pose.mulPose(Axis.YP.rotation(spin));
        pose.mulPose(Axis.XP.rotationDegrees(20));
        cube(vc, pose.last(), core, 1.3f, 0xFFFFFFFF, LightTexture.FULL_BRIGHT);
        pose.popPose();
        pose.pushPose();
        pose.translate(8 / 16f, (17.8f + bob) / 16f, 8 / 16f);
        pose.mulPose(Axis.XP.rotationDegrees(25));
        for (int i = 0; i < 10; i++) {
            double a = spin * 1.3 + i * Math.PI * 2 / 10;
            pose.pushPose();
            pose.translate(Math.cos(a) * 2.4 / 16, 0, Math.sin(a) * 2.4 / 16);
            cube(vc, pose.last(), white, 0.25f, MOTE, LightTexture.FULL_BRIGHT);
            pose.popPose();
        }
        pose.popPose();
        pose.popPose();
    }

    /** Drawn regardless of its own chunk section when a port or the open dome can reach into the next one (see {@link Culling}). */
    @Override
    public boolean shouldRenderOffScreen(RiftChestBlockEntity be) {
        return Culling.leavesSection(be);
    }

    /** Not while the pack's Entity Culling finds it hidden behind blocks. */
    @Override
    public boolean shouldRender(RiftChestBlockEntity be, net.minecraft.world.phys.Vec3 camera) {
        return !Culling.hidden(be) && BlockEntityRenderer.super.shouldRender(be, camera);
    }
}
