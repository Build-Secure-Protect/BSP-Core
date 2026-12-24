package com.mrgregles.bsp_core.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.mrgregles.bsp_core.raid.RaidKitShopBlock;
import com.mrgregles.bsp_core.raid.RaidShopBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * Draws the live parts of a Raid Kit Shop (the Kit Vendor) on its lower half: the shop's raid kits' icons standing at the front of
 * the six coils behind the window, and every word on the machine in the game font (crisp at any distance, never a stretched
 * texture): RAID KIT SHOP on the crown, RAID KITS on the side screen, BUY and CANCEL on the key strip, PACKS by the pickup bay.
 * Positions are model pixels of tools/gen_raid_assets.py, front face at z 0.
 */
public class RaidShopRenderer implements BlockEntityRenderer<RaidShopBlockEntity> {
    private static final int TQ = 0xFF19D3B0, AMBER = 0xFFF2B544, DARK = 0xFF05070A;
    // the coils (gen_raid_assets.py COIL_X, COIL_Y0, COIL_DY): two columns, three shelves
    private static final float[] COIL_X = {2.0f, 6.4f};
    private static final float COIL_Y0 = 13.0f, COIL_DY = 5.6f;
    private final Font font;

    public RaidShopRenderer(BlockEntityRendererProvider.Context ctx) {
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

    @Override
    public void render(RaidShopBlockEntity shop, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (shop.getLevel() == null || !shop.getBlockState().hasProperty(RaidKitShopBlock.FACING)) {
            return;
        }
        Direction facing = shop.getBlockState().getValue(RaidKitShopBlock.FACING);
        // the light in front of the machine (an air block), not the block's own (it is solid inside)
        int front = LevelRenderer.getLightColor(shop.getLevel(), shop.getBlockPos().relative(facing));
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-yRot(facing)));
        pose.translate(-0.5, 0, -0.5);
        pose.scale(1 / 16f, 1 / 16f, 1 / 16f);   // model pixels from here on

        // the kits' icons: first kit top shelf, the player's left coil first
        List<ItemStack> icons = shop.icons();
        for (int i = 0; i < Math.min(RaidShopBlockEntity.ICONS, icons.size()); i++) {
            int row = 2 - i / 2, col = 1 - i % 2;
            float cx = COIL_X[col] + 1.6f, cy = COIL_Y0 + row * COIL_DY + 2.2f;
            pose.pushPose();
            pose.translate(cx, cy, 3.4f);
            // as an item frame on a north wall: the FIXED transform faces the item north; block items carry a half-size one
            ItemStack icon = icons.get(i);
            float s = Minecraft.getInstance().getItemRenderer().getModel(icon, shop.getLevel(), null, 0).isGui3d() ? 6.4f : 3.4f;
            pose.scale(s, s, s);
            Minecraft.getInstance().getItemRenderer().renderStatic(icon, ItemDisplayContext.FIXED, front, OverlayTexture.NO_OVERLAY, pose, buffers,
                    shop.getLevel(), (int) shop.getBlockPos().asLong() + i);
            pose.popPose();
        }

        // the words
        text(pose, buffers, "RAID KIT SHOP", 8f, 31.55f, -0.34f, 0.15f, 14.2f, TQ);
        text(pose, buffers, "RAID", 13.35f, 28.3f, -0.33f, 0.16f, 3.0f, TQ);
        text(pose, buffers, "KITS", 13.35f, 26.6f, -0.33f, 0.16f, 3.0f, TQ);
        text(pose, buffers, "BUY", 3.7f, 10.75f, -0.53f, 0.19f, 4.4f, DARK);
        text(pose, buffers, "CANCEL", 10.8f, 10.75f, -0.53f, 0.19f, 7.4f, DARK);
        text(pose, buffers, "PACKS", 13.4f, 7.25f, -0.33f, 0.12f, 3.0f, AMBER);
        pose.popPose();
    }

    /**
     * One word centred on model x {@code cx} with its top at {@code top}, {@code k} pixels per font pixel, shrunk evenly (never
     * squashed) to {@code maxW} when wider. Turned to read from the front.
     */
    private void text(PoseStack pose, MultiBufferSource buffers, String s, float cx, float top, float z, float k, float maxW, int colour) {
        Component c = Component.literal(s);
        float w = font.width(c);
        if (w * k > maxW) {
            k = maxW / w;
        }
        pose.pushPose();
        pose.translate(cx + w * k / 2f, top, z);
        pose.mulPose(Axis.YP.rotationDegrees(180));   // text reads from the front (north)
        pose.scale(k, -k, k);
        font.drawInBatch(c, 0, 0, colour, false, pose.last().pose(), buffers, Font.DisplayMode.POLYGON_OFFSET, 0, LightTexture.FULL_BRIGHT);
        pose.popPose();
    }

    /** Drawn regardless of its own chunk section when the machine's upper half can reach into the next one (see {@link Culling}). */
    @Override
    public boolean shouldRenderOffScreen(RaidShopBlockEntity be) {
        return Culling.leavesSection(be);
    }

    /** Not while the pack's Entity Culling finds it hidden behind blocks. */
    @Override
    public boolean shouldRender(RaidShopBlockEntity be, net.minecraft.world.phys.Vec3 camera) {
        return !Culling.hidden(be) && BlockEntityRenderer.super.shouldRender(be, camera);
    }
}
