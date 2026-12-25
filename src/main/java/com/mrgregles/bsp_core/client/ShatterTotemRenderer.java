package com.mrgregles.bsp_core.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mrgregles.bsp_core.BSPConfig;
import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.totem.ShatterTotemBlockEntity;
import com.mrgregles.bsp_core.totem.TotemUpgrades;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Draws what the static block model cannot: the small upgrade orbs hovering around the plinth
 * (one per bought upgrade, tinted by level), Tripwire's lit lamp studs while its signal is on, and
 * translucent cubes showing the reach of the placed-only auras (Fortify, Healing).
 */
public class ShatterTotemRenderer implements BlockEntityRenderer<ShatterTotemBlockEntity> {
    private static final ResourceLocation ATLAS_TEX = new ResourceLocation(BSPCore.MODID, "block/shatter_totem_owned");
    /** White orblet region of the atlas, in 0..16 sprite units (px 56..60 of 64). */
    private static final float ORB_U0 = 14.0f, ORB_U1 = 15.0f, ORB_V0 = 0.0f, ORB_V1 = 1.0f;
    private static final float ORB_SIZE = 2f / 16f;
    private static final float ORB_RING_RADIUS = 7.5f / 16f;
    private static final float ORB_HEIGHT = 3f / 16f;
    private static final int SPHERE_LAT = 14, SPHERE_LON = 24;
    /**
     * Tripwire's eight lit lenses, in block units: two on each side of the plinth (centres 5 and 11 px along the side, half way
     * up), just inside the baked bezels and well prouder than the baked dull lens (0.2 px against 0.1), so they cover it without fighting it at a distance. The studs are the same
     * on every side, so the totem's facing does not move them.
     */
    private static final float[][] STUDS = new float[8][];

    static {
        int i = 0;
        for (int side = 0; side < 4; side++) {
            for (float c : new float[]{5, 11}) {
                float a0 = (c - 0.75f) / 16f, a1 = (c + 0.75f) / 16f, y0 = 0.55f / 16f, y1 = 1.45f / 16f, out = 0.2f / 16f;
                float lo = 2f / 16f, hi = 14f / 16f;
                STUDS[i++] = switch (side) {
                    case 0 -> new float[]{a0, y0, lo - out, a1, y1, lo};  // north
                    case 1 -> new float[]{a0, y0, hi, a1, y1, hi + out};  // south
                    case 2 -> new float[]{lo - out, y0, a0, lo, y1, a1};  // west
                    default -> new float[]{hi, y0, a0, hi + out, y1, a1}; // east
                };
            }
        }
    }

    /**
     * The state band of a totem wearing a look: a thin strip round the plinth's top edge, in block units, above the lamp studs (which
     * end 1.8 px up), straddling the plinth's sides so it never fights them. Gold while owned, pulsing red while being stolen, so a
     * painted body never hides what the totem's colour would say.
     */
    private static final float[][] BAND = {
            {1.85f / 16, 1.8f / 16, 1.85f / 16, 14.15f / 16, 2.05f / 16, 2.15f / 16},   // north
            {1.85f / 16, 1.8f / 16, 13.85f / 16, 14.15f / 16, 2.05f / 16, 14.15f / 16}, // south
            {1.85f / 16, 1.8f / 16, 2.15f / 16, 2.15f / 16, 2.05f / 16, 13.85f / 16},   // west
            {13.85f / 16, 1.8f / 16, 2.15f / 16, 14.15f / 16, 2.05f / 16, 13.85f / 16}, // east
    };

    public ShatterTotemRenderer(BlockEntityRendererProvider.Context ctx) {}

    /** The state band round the plinth top of a totem (or a decoy) wearing a look: gold, pulsing red while {@code steal} > 0. */
    public static void band(PoseStack pose, MultiBufferSource buffers, float steal) {
        TextureAtlasSprite sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(ATLAS_TEX);
        VertexConsumer band = buffers.getBuffer(RenderType.cutout());
        float bu = sprite.getU(ORB_U0 + 0.5f), bv = sprite.getV(ORB_V0 + 0.5f);
        int br = 255, bg = Math.round(210 - 160 * steal), bb = Math.round(58 - 30 * steal);
        for (float[] box : BAND) {
            litBox(band, pose.last().pose(), pose.last().normal(), box, bu, bv, br, bg, bb);
        }
    }

    @Override
    public void render(ShatterTotemBlockEntity totem, float partialTick, PoseStack pose, MultiBufferSource buffers, int packedLight, int packedOverlay) {
        TextureAtlasSprite sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(ATLAS_TEX);
        long gameTime = totem.getLevel() == null ? 0 : totem.getLevel().getGameTime();
        float time = AnimTime.ticks(partialTick); // smooth on an old world; gameTime stays for the sparks' whole ticks

        // --- a look: the body and head the bare model leaves out, and the state band round the plinth top
        net.minecraft.world.level.block.state.BlockState state = totem.getBlockState();
        if (state.hasProperty(com.mrgregles.bsp_core.totem.ShatterTotemBlock.LOOKS) && state.getValue(com.mrgregles.bsp_core.totem.ShatterTotemBlock.LOOKS)
                && totem.shownBody() != null && totem.getLevel() != null) {
            boolean stealing = state.getValue(com.mrgregles.bsp_core.totem.ShatterTotemBlock.GLOW) == com.mrgregles.bsp_core.totem.ShatterTotemBlock.Glow.STEALING;
            float steal = stealing ? LookBodyDraw.stealPulse(time) : 0f;
            int light = Math.max(packedLight, net.minecraft.client.renderer.LevelRenderer.getLightColor(totem.getLevel(), totem.getBlockPos().above()));
            net.minecraft.core.Direction facing = state.hasProperty(com.mrgregles.bsp_core.totem.ShatterTotemBlock.FACING)
                    ? state.getValue(com.mrgregles.bsp_core.totem.ShatterTotemBlock.FACING) : net.minecraft.core.Direction.NORTH;
            com.mrgregles.bsp_core.looks.TotemLook look = totem.shownBody();
            net.minecraft.resources.ResourceLocation skin = look.head() == com.mrgregles.bsp_core.looks.TotemLook.Head.PLAYER
                    ? totem.getOwner().map(PlayerSkins::get).orElse(null) : null; // the totem's own face until the skin is known
            LookBodyDraw.draw(pose, buffers, look, facing, light, steal, skin);
            band(pose, buffers, steal);
        } else if (state.hasProperty(com.mrgregles.bsp_core.totem.ShatterTotemBlock.LOOKS) && state.getValue(com.mrgregles.bsp_core.totem.ShatterTotemBlock.LOOKS)) {
            // the block state says "look" before the look itself has arrived (or after it went): draw the baked body meanwhile
            Minecraft.getInstance().getBlockRenderer().renderSingleBlock(state.setValue(com.mrgregles.bsp_core.totem.ShatterTotemBlock.LOOKS, false),
                    pose, buffers, packedLight, packedOverlay, net.minecraftforge.client.model.data.ModelData.EMPTY, null);
        }

        // --- the Score Leader's totems: a gold shell and rising sparks, near the viewer only
        java.util.UUID leader = ClientScores.leader();
        if (leader != null && totem.getLevel() != null && totem.getOwner().map(o -> o.uuid().equals(leader)).orElse(false)
                && Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceToSqr(com.mrgregles.bsp_core.compat.BspMobileBridge.centre(totem.getLevel(), totem.getBlockPos())) < LeaderGlow.REACH * LeaderGlow.REACH) {
            net.minecraft.core.Direction glowFacing = state.hasProperty(com.mrgregles.bsp_core.totem.ShatterTotemBlock.FACING)
                    ? state.getValue(com.mrgregles.bsp_core.totem.ShatterTotemBlock.FACING) : net.minecraft.core.Direction.NORTH;
            LeaderGlow.shell(pose, buffers, glowFacing, time);
            LeaderGlow.sparks(totem, totem.getLevel(), totem.getBlockPos(), gameTime);
        }

        // --- the hat: on a dressed totem, or a bought hat on a plain one
        if (!totem.shownHat().isEmpty() && totem.getLevel() != null) {
            int light = Math.max(packedLight, net.minecraft.client.renderer.LevelRenderer.getLightColor(totem.getLevel(), totem.getBlockPos().above()));
            net.minecraft.core.Direction facing = state.hasProperty(com.mrgregles.bsp_core.totem.ShatterTotemBlock.FACING)
                    ? state.getValue(com.mrgregles.bsp_core.totem.ShatterTotemBlock.FACING) : net.minecraft.core.Direction.NORTH;
            com.mrgregles.bsp_core.looks.TotemLook body = totem.shownBody();
            Integer tint = body != null && body.hatTint() ? body.mainColour() : null;
            HatDraw.draw(pose, buffers, totem.shownHat(), facing, tint, light, time);
        }

        TotemUpgrades.Buff[] buffs = TotemUpgrades.Buff.values();
        int active = 0;
        for (TotemUpgrades.Buff b : buffs) {
            if (totem.getUpgradeLevel(b) > 0) active++;
        }

        // --- orbs: the bought upgrades spaced evenly all round the plinth, bobbing gently, full-bright. The ring turns with the
        // totem's facing (as the blockstate turns the model), so the orbs sit the same way round whichever way it was placed.
        if (active > 0) {
            VertexConsumer vc = buffers.getBuffer(RenderType.cutout());
            pose.pushPose();
            pose.translate(0.5, 0, 0.5);
            pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(-com.mrgregles.bsp_core.totem.TotemOrbLayout.modelTurn(totem.getBlockState().hasProperty(com.mrgregles.bsp_core.totem.ShatterTotemBlock.FACING)
                    ? totem.getBlockState().getValue(com.mrgregles.bsp_core.totem.ShatterTotemBlock.FACING) : net.minecraft.core.Direction.NORTH)));
            pose.translate(-0.5, 0, -0.5);
            int k = 0;
            for (int i = 0; i < buffs.length; i++) {
                int lvl = totem.getUpgradeLevel(buffs[i]);
                if (lvl <= 0) continue;
                double a = com.mrgregles.bsp_core.totem.TotemOrbLayout.angle(k++, active);
                float x = 0.5f + (float) Math.cos(a) * ORB_RING_RADIUS;
                float z = 0.5f - (float) Math.sin(a) * ORB_RING_RADIUS;   // model was mirrored to face north
                float y = 2f / 16f + ORB_HEIGHT + Mth.sin(time * 0.1f + i * 2.1f) * 0.04f;
                int rgb = UpgradeOrbColors.levelColor(buffs[i], lvl, buffs[i].maxLevel());
                pose.pushPose();
                pose.translate(x, y, z);
                pose.mulPose(com.mojang.math.Axis.YP.rotation(time * 0.03f + i));
                cube(vc, pose, sprite, ORB_SIZE, rgb);
                pose.popPose();
            }
            pose.popPose();
        }

        // --- Tripwire: the baked lamp studs light up red while the signal is on, full-bright, with a slow shimmer
        if (totem.tripwireSignal()) {
            VertexConsumer vc = buffers.getBuffer(RenderType.cutout());
            Matrix4f m = pose.last().pose();
            Matrix3f nm = pose.last().normal();
            float u = sprite.getU(ORB_U0 + 0.5f), v = sprite.getV(ORB_V0 + 0.5f);
            for (int i = 0; i < STUDS.length; i++) {
                float k = 0.85f + 0.15f * Mth.sin(time * 0.25f + i * 1.3f);
                litBox(vc, m, nm, STUDS[i], u, v, Math.round(255 * k), Math.round(48 * k), Math.round(36 * k));
            }
        }

        // --- aura cubes, only when the viewer is close to the totem and has not hidden them
        int maxDist = BSPConfig.AURA_SPHERE_VIEW_DISTANCE.get();
        net.minecraft.world.phys.Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        if (!com.mrgregles.bsp_core.BSPClientConfig.showAuras() || cam.distanceToSqr(com.mrgregles.bsp_core.compat.BspMobileBridge.centre(totem.getLevel(), totem.getBlockPos())) > (double) maxDist * maxDist) {
            return;
        }
        for (TotemUpgrades.Buff b : buffs) {
            if (!b.placedOnly) continue;
            int lvl = totem.getUpgradeLevel(b);
            int r = b.radius(lvl);
            if (r <= 0) continue;
            // The emissive translucent layer blends without writing depth. The ordinary translucent layer does write depth,
            // which made the sphere hide machines and anything else drawn after it that stood behind its surface.
            pose.pushPose();
            pose.translate(0.5, 0.5, 0.5);
            auraCube(buffers, pose, r + 0.5f, UpgradeOrbColors.auraColor(b), 0.45f + 0.2f * Mth.sin(time * 0.08f + b.ordinal()), time / 20f + b.ordinal());
            pose.popPose();
        }
    }

    /** How near the viewer has to be to a spot on an aura cube's side for the one-block grid to show there, in blocks. */
    private static final float GRID_REACH = 6f;
    /** Half the width of a grid line, in blocks. */
    private static final float GRID_LINE = 0.012f;
    /** How strongly the sides tint what is behind them. */
    private static final int SIDE_ALPHA = 16;

    /**
     * Draws one aura cube about the current origin: the twelve edges as thin lit bars and the sides almost clear, so the exact extent
     * can be read while the view stays open, and a one-block grid on the sides near the viewer, to count and build by. Used by the
     * Projector too. {@code half} is the distance from the centre to each side; {@code edge} is the edges' brightness, 0 to 1.
     *
     * <p>Everything is sent once, facing one way: the layer draws both sides of a face.
     */
    public static void auraCube(MultiBufferSource buffers, PoseStack pose, float half, int rgb, float edge, float time) {
        TextureAtlasSprite sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(ATLAS_TEX);
        // the emissive translucent layer blends without writing depth, so the cube never hides what stands behind its faces
        StoredMeshes.beforeGlass();
        AuraPen pen = new AuraPen(buffers.getBuffer(RenderType.entityTranslucentEmissive(InventoryMenu.BLOCK_ATLAS)), pose.last().pose(), pose.last().normal(),
                sprite.getU(ORB_U0 + 0.5f), sprite.getV(ORB_V0 + 0.5f), rgb, half);
        // no sides under a shader pack: packs draw this layer as a bright glow (BSL makes the faintest side solid), and nothing could be
        // seen through the cube
        if (!BlockShells.shaderPackInUse()) {
            for (int side = 0; side < 6; side++) {
                pen.strip(side, -half, -half, half, half, SIDE_ALPHA, SIDE_ALPHA, false);
            }
        }
        // the grid breathes gently
        float grid = overlaid(0.13f + 0.04f * Mth.sin(time * 1.3f), 4);
        Vector3f eye = new Matrix4f(pose.last().pose()).invert().transformPosition(new Vector3f());
        for (int side = 0; side < 6; side++) {
            float plane = side % 2 == 0 ? half : -half;
            float off = (side < 2 ? eye.x : side < 4 ? eye.y : eye.z) - plane;
            float a = side < 2 ? eye.y : eye.x, b = side < 4 ? eye.z : eye.y; // where the viewer is along the side's two directions
            grid(pen, side, off, a, b, true, grid);
            grid(pen, side, off, b, a, false, grid);
        }
        float t = 0.02f + half / 900f; // the twelve edges stay hair-thin, growing only a touch with the cube
        int alpha = Math.round(255 * overlaid(edge, 2));
        for (int i = 0; i < 4; i++) {
            float p = (i & 1) == 0 ? -half : half, q = (i & 2) == 0 ? -half : half;
            pen.bar(-half - t, p - t, q - t, half + t, p + t, q + t, alpha);
            pen.bar(p - t, -half - t, q - t, p + t, half + t, q + t, alpha);
            pen.bar(p - t, q - t, -half - t, p + t, q + t, half + t, alpha);
        }
    }

    /**
     * The grid lines of one side that run one way, each only as far as {@link #GRID_REACH} from the viewer and fading out towards that.
     * {@code off} is how far the viewer is from the side, {@code across} and {@code along} where they are across the lines and along
     * them; {@code second} says the lines run along the side's second direction.
     */
    private static void grid(AuraPen pen, int side, float off, float across, float along, boolean second, float strength) {
        float half = pen.half;
        int lines = Math.round(2 * half) - 1; // half is a radius and a half block, so the first line is a whole block in from the edge
        int first = Math.max(0, Mth.ceil(across - GRID_REACH + half - 1)), last = Math.min(lines - 1, Mth.floor(across + GRID_REACH + half - 1));
        for (int i = first; i <= last; i++) {
            float p = -half + 1 + i;
            float away2 = off * off + (p - across) * (p - across);
            float reach2 = GRID_REACH * GRID_REACH - away2;
            if (reach2 <= 0) {
                continue;
            }
            float reach = Mth.sqrt(reach2), from = Math.max(-half, along - reach), to = Math.min(half, along + reach);
            if (to <= from) {
                continue;
            }
            float mid = Mth.clamp(along, from, to);
            int a0 = lineAlpha(away2, from - along, strength), a1 = lineAlpha(away2, mid - along, strength), a2 = lineAlpha(away2, to - along, strength);
            // two strips that meet where the line is brightest
            if (mid > from) {
                pen.line(side, p, from, mid, a0, a1, second);
            }
            if (to > mid) {
                pen.line(side, p, mid, to, a1, a2, second);
            }
        }
    }

    private static int lineAlpha(float away2, float along, float strength) {
        return Math.round(255 * strength * Math.max(0f, 1f - Mth.sqrt(away2 + along * along) / GRID_REACH));
    }

    /** The opacity of {@code n} faces of opacity {@code a} on top of each other. */
    private static float overlaid(float a, int n) {
        return 1f - (float) Math.pow(1f - Mth.clamp(a, 0f, 1f), n);
    }

    /**
     * Sends the flat pieces of one aura cube, all in one colour. Sides 0 and 1 are +x and -x (their directions: y, then z), 2 and 3 are
     * +y and -y (x, then z), 4 and 5 are +z and -z (x, then y).
     */
    private static final class AuraPen {
        private final VertexConsumer vc;
        private final Matrix4f m;
        private final Matrix3f nm;
        private final float u, v, half;
        private final int r, g, b;

        AuraPen(VertexConsumer vc, Matrix4f m, Matrix3f nm, float u, float v, int rgb, float half) {
            this.vc = vc;
            this.m = m;
            this.nm = nm;
            this.u = u;
            this.v = v;
            this.half = half;
            r = (rgb >> 16) & 0xFF;
            g = (rgb >> 8) & 0xFF;
            b = rgb & 0xFF;
        }

        /** A grid line at {@code p}, from {@code from} to {@code to}. */
        void line(int side, float p, float from, float to, int alphaFrom, int alphaTo, boolean second) {
            if (second) {
                strip(side, p - GRID_LINE, from, p + GRID_LINE, to, alphaFrom, alphaTo, true);
            } else {
                strip(side, from, p - GRID_LINE, to, p + GRID_LINE, alphaFrom, alphaTo, false);
            }
        }

        /** A flat rectangle on a side, its opacity going from {@code alpha0} to {@code alpha1} along the second direction or the first. */
        void strip(int side, float a0, float b0, float a1, float b1, int alpha0, int alpha1, boolean second) {
            on(side, a0, b0, alpha0);
            on(side, a1, b0, second ? alpha0 : alpha1);
            on(side, a1, b1, alpha1);
            on(side, a0, b1, second ? alpha1 : alpha0);
        }

        private void on(int side, float a, float b, int alpha) {
            float out = side % 2 == 0 ? 1 : -1, plane = out * half;
            switch (side / 2) {
                case 0 -> vertex(plane, a, b, out, 0, 0, alpha);
                case 1 -> vertex(a, plane, b, 0, out, 0, alpha);
                default -> vertex(a, b, plane, 0, 0, out, alpha);
            }
        }

        /** A box with its six faces. */
        void bar(float x0, float y0, float z0, float x1, float y1, float z1, int alpha) {
            for (int i = 0; i < 2; i++) {
                float n = i == 0 ? -1 : 1, x = i == 0 ? x0 : x1, y = i == 0 ? y0 : y1, z = i == 0 ? z0 : z1;
                vertex(x, y0, z0, n, 0, 0, alpha);
                vertex(x, y1, z0, n, 0, 0, alpha);
                vertex(x, y1, z1, n, 0, 0, alpha);
                vertex(x, y0, z1, n, 0, 0, alpha);
                vertex(x0, y, z0, 0, n, 0, alpha);
                vertex(x1, y, z0, 0, n, 0, alpha);
                vertex(x1, y, z1, 0, n, 0, alpha);
                vertex(x0, y, z1, 0, n, 0, alpha);
                vertex(x0, y0, z, 0, 0, n, alpha);
                vertex(x1, y0, z, 0, 0, n, alpha);
                vertex(x1, y1, z, 0, 0, n, alpha);
                vertex(x0, y1, z, 0, 0, n, alpha);
            }
        }

        private void vertex(float x, float y, float z, float nx, float ny, float nz, int alpha) {
            vc.vertex(m, x, y, z).color(r, g, b, alpha).uv(u, v).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT).normal(nm, nx, ny, nz).endVertex();
        }
    }

    private static void cube(VertexConsumer vc, PoseStack pose, TextureAtlasSprite sprite, float size, int rgb) {
        Matrix4f m = pose.last().pose();
        Matrix3f nm = pose.last().normal();
        float h = size / 2f;
        float u0 = sprite.getU(ORB_U0), u1 = sprite.getU(ORB_U1), v0 = sprite.getV(ORB_V0), v1 = sprite.getV(ORB_V1);
        int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
        // six faces, counter-clockwise from outside
        float[][] faces = {
                {-h, -h, h, h, -h, h, h, h, h, -h, h, h, 0, 0, 1},    // south (+z)
                {h, -h, -h, -h, -h, -h, -h, h, -h, h, h, -h, 0, 0, -1}, // north (-z)
                {h, -h, h, h, -h, -h, h, h, -h, h, h, h, 1, 0, 0},    // east (+x)
                {-h, -h, -h, -h, -h, h, -h, h, h, -h, h, -h, -1, 0, 0}, // west (-x)
                {-h, h, h, h, h, h, h, h, -h, -h, h, -h, 0, 1, 0},    // up
                {-h, -h, -h, h, -h, -h, h, -h, h, -h, -h, h, 0, -1, 0}, // down
        };
        for (float[] f : faces) {
            blockVertex(vc, m, nm, f[0], f[1], f[2], u0, v1, r, g, b, f[12], f[13], f[14]);
            blockVertex(vc, m, nm, f[3], f[4], f[5], u1, v1, r, g, b, f[12], f[13], f[14]);
            blockVertex(vc, m, nm, f[6], f[7], f[8], u1, v0, r, g, b, f[12], f[13], f[14]);
            blockVertex(vc, m, nm, f[9], f[10], f[11], u0, v0, r, g, b, f[12], f[13], f[14]);
        }
    }

    /** A lit box from (b[0], b[1], b[2]) to (b[3], b[4], b[5]) in block units, one colour, faces counter-clockwise from outside. */
    private static void litBox(VertexConsumer vc, Matrix4f m, Matrix3f nm, float[] b, float u, float v, int r, int g, int bl) {
        float x0 = b[0], y0 = b[1], z0 = b[2], x1 = b[3], y1 = b[4], z1 = b[5];
        float[][] faces = {
                {x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, 0, 0, 1},    // south (+z)
                {x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, 0, 0, -1},   // north (-z)
                {x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, 1, 0, 0},    // east (+x)
                {x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, -1, 0, 0},   // west (-x)
                {x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, 0, 1, 0},    // up
                {x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, 0, -1, 0},   // down
        };
        for (float[] f : faces) {
            for (int i = 0; i < 4; i++) {
                blockVertex(vc, m, nm, f[i * 3], f[i * 3 + 1], f[i * 3 + 2], u, v, r, g, bl, f[12], f[13], f[14]);
            }
        }
    }

    private static void blockVertex(VertexConsumer vc, Matrix4f m, Matrix3f nm, float x, float y, float z, float u, float v,
                                    int r, int g, int b, float nx, float ny, float nz) {
        vc.vertex(m, x, y, z).color(r, g, b, 255).uv(u, v).uv2(LightTexture.FULL_BRIGHT).normal(nm, nx, ny, nz).endVertex();
    }

    /** UV sphere drawn with a single white texel so the tint is uniform. */
    private static void sphere(VertexConsumer vc, PoseStack pose, TextureAtlasSprite sprite, float radius, int rgb, float alpha) {
        Matrix4f m = pose.last().pose();
        Matrix3f nm = pose.last().normal();
        float u = sprite.getU(ORB_U0 + 0.5f), v = sprite.getV(ORB_V0 + 0.5f);
        int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF, a = Math.round(alpha * 255);
        for (int lat = 0; lat < SPHERE_LAT; lat++) {
            float t0 = (float) Math.PI * lat / SPHERE_LAT, t1 = (float) Math.PI * (lat + 1) / SPHERE_LAT;
            for (int lon = 0; lon < SPHERE_LON; lon++) {
                float p0 = (float) (2 * Math.PI * lon / SPHERE_LON), p1 = (float) (2 * Math.PI * (lon + 1) / SPHERE_LON);
                entityVertex(vc, m, nm, radius, t0, p0, u, v, r, g, b, a);
                entityVertex(vc, m, nm, radius, t1, p0, u, v, r, g, b, a);
                entityVertex(vc, m, nm, radius, t1, p1, u, v, r, g, b, a);
                entityVertex(vc, m, nm, radius, t0, p1, u, v, r, g, b, a);
            }
        }
    }

    private static void entityVertex(VertexConsumer vc, Matrix4f m, Matrix3f nm, float radius, float theta, float phi,
                                     float u, float v, int r, int g, int b, int a) {
        float nx = Mth.sin(theta) * Mth.cos(phi), ny = Mth.cos(theta), nz = Mth.sin(theta) * Mth.sin(phi);
        vc.vertex(m, nx * radius, ny * radius, nz * radius).color(r, g, b, a).uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT).normal(nm, nx, ny, nz).endVertex();
    }

    @Override
    public boolean shouldRenderOffScreen(ShatterTotemBlockEntity totem) {
        return totem.largestAuraRadius() > 0;
    }

    @Override
    public int getViewDistance() {
        return 64;
    }
}
