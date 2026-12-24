package com.mrgregles.bsp_core.client;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.mrgregles.bsp_core.bounty.Bounty;
import com.mrgregles.bsp_core.bounty.BountyBoardBlock;
import com.mrgregles.bsp_core.bounty.BountyBoardBlockEntity;
import com.mrgregles.bsp_core.bounty.BountySummary;
import com.mrgregles.bsp_core.coin.CoinTier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.SkullBlockRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.SkullBlock;
import net.minecraft.world.level.block.entity.SkullBlockEntity;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Draws the live parts of the Bounty Board (look A, the Frontier Notice Board) from its controller, in the model's own frame
 * (pixels, front at z 0 facing north, the second column at x 16 to 32; as you face the board, +x is on your left): a poster on each
 * of the four screens from the bounty summary every client has (the target's face, WANTED, their name, the reward, a bar and the
 * time left, a BONUS tag while the bonus runs, and who offered the reward), worth first and paging every few seconds when there
 * are more than four; the burnt WANTED letters on the sign; the key names painted on the shelf plaques; and the lantern's flicker.
 * Light comes from the air in front of the board; the screens and the lantern are full bright.
 */
public class BountyBoardRenderer implements BlockEntityRenderer<BountyBoardBlockEntity> {
    private static final int PAPER = 0xFFECD9AB, AMBER = 0xFFF2B544, MUTE = 0xFFA88D64, RED = 0xFFD0452E, DIM = 0xFF5E4A30, INK = 0xFF2A1608, PAINT = 0xFFF2DDA8;
    private static final int SCREEN_RGB = 0x1A1008, CARD_RGB = 0x24180C, TRACK_RGB = 0x3A2614, AMBER_RGB = 0xF2B544, RED_RGB = 0xD0452E, LANTERN_RGB = 0xFFA040;
    /** The four screens as the generator lays them out: x from, x to, y from, y to (model px), top left first as seen. */
    private static final float[][] SCREENS = {{17.2f, 26.8f, 14.4f, 21.4f}, {5.2f, 14.8f, 14.4f, 21.4f}, {17.2f, 26.8f, 5.0f, 12.0f}, {5.2f, 14.8f, 5.0f, 12.0f}};
    /** The recess back is at z 6.8 and the bezel front at 6.0: the text is drawn at 6.3 and each layer under it about 0.1 px deeper, so nothing fights for depth at a distance. */
    private static final float SCREEN_Z = 6.30f;
    /** Canvas units per model pixel on a poster: a 9.6 x 7 px screen is 115 x 84 units. */
    private static final float UNITS = 12f;
    private static final int PAGE_TICKS = 120;
    private static final int[] TIER_COLOURS = {0xFFD27D46, 0xFFF5C542, 0xFF5FE3E3, 0xFF9C8A92, 0xFFC08CFF};

    /** Players' profiles with their skin filled in, looked up once each (online players come from the tab list as they are). */
    private static final Map<UUID, GameProfile> PROFILES = new ConcurrentHashMap<>();

    private final Font font;

    public BountyBoardRenderer(BlockEntityRendererProvider.Context ctx) {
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
    public void render(BountyBoardBlockEntity board, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (board.getLevel() == null || !board.getBlockState().hasProperty(BountyBoardBlock.FACING)) {
            return;
        }
        Direction facing = board.getBlockState().getValue(BountyBoardBlock.FACING);
        int lit = LevelRenderer.getLightColor(board.getLevel(), board.getBlockPos().relative(facing));
        long ticks = board.getLevel().getGameTime();
        float t = (ticks & 0xFFFFF) + partial;
        MeshDraw d = new MeshDraw(buffers);

        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-yRot(facing)));
        pose.translate(-0.5, 0, -0.5);
        pose.scale(1 / 16f, 1 / 16f, 1 / 16f);   // model pixels from here on

        Page page = page(ticks);
        // near the player everything; further off, and in a shader pack's shadow pass, only the outside (see Detail)
        boolean full = Detail.full(board);
        if (StoredMeshes.usable()) {
            // every board shows the same page: one set of meshes for all of them, until the page turns or a word changes
            MESHES.drawLayers(page.state(lit, full), pose, into -> still(new MeshDraw(into), new PoseStack(), into, page, lit, full));
        } else {
            still(d, pose, buffers, page, lit, full);
        }
        for (int i = 0; i < 4; i++) { // what moves: the time bar, or an empty screen's scan line
            onScreen(pose, SCREENS[i]);
            bar(d, pose, SCREENS[i], page.posters[i], t, i);
            pose.popPose();
        }
        // the lantern's flame: a flickering glow inside the baked glass
        float flicker = 0.78f + 0.12f * Mth.sin(t * 0.9f) + 0.07f * Mth.sin(t * 2.3f + 1.7f);
        d.glow(pose, 0.35f, 19.25f, 1.35f, 2.65f, 22.95f, 3.65f, LANTERN_RGB, flicker); // just over the baked glass, so the flicker shows
        pose.popPose();
    }

    private static final StoredMeshes<State> MESHES = new StoredMeshes<>();

    /** Everything a board's still parts depend on: what its posters say, the light on it, and how much is drawn. */
    private record State(List<String> words, List<RenderType> faces, int light, boolean full) {}

    /**
     * The panels, faces and words, one drawing type at a time: every flat panel, then the faces, then every word. A change of type ends
     * the batch, and drawing poster by poster changed it some forty times a board. The panels are opaque and each layer has its own
     * depth, so nothing depends on the order they are drawn in.
     */
    private void still(MeshDraw d, PoseStack pose, MultiBufferSource buffers, Page page, int lit, boolean full) {
        for (int i = 0; i < 4; i++) {
            onScreen(pose, SCREENS[i]);
            panels(d, pose, SCREENS[i], page.posters[i]);
            pose.popPose();
        }
        for (int i = 0; i < 4; i++) {
            Poster poster = page.posters[i];
            if (poster != null) {
                onScreen(pose, SCREENS[i]);
                VertexConsumer vc = buffers.getBuffer(poster.face);
                float fx = (SCREENS[i][1] - SCREENS[i][0]) * UNITS / 2 - FACE / 2;
                skinQuad(pose, vc, fx, FACE_Y, FACE, 8 / 64f, 8 / 64f, -1.8f);
                skinQuad(pose, vc, fx, FACE_Y, FACE, 40 / 64f, 8 / 64f, -1.2f);
                pose.popPose();
            }
        }
        for (int i = 0; i < 4; i++) {
            onScreen(pose, SCREENS[i]);
            words(pose, buffers, SCREENS[i], page, page.posters[i], full);
            pose.popPose();
        }
        sign(pose, buffers, lit, page.wanted);
        keys(pose, buffers, lit, page.keys);
    }

    // ------------------------------------------------------------------ the posters

    /** The target's face on a poster: canvas units square, and its top. */
    private static final float FACE = 26, FACE_Y = 14;

    /** Words and how wide the font draws them. */
    private record Line(Component text, float width) {}

    /** What one poster says, ready to draw. */
    private record Poster(RenderType face, @javax.annotation.Nullable Line bonus, Line name, Line reward, int rewardColour, Line left, Line by, float time, boolean lastDay) {}

    /** The four posters every board shows this tick (null: no bounty for that screen) and the board's own words. */
    private static final class Page {
        final Poster[] posters = new Poster[4];
        final Line[] keys = new Line[BountyBoardBlock.Key.values().length];
        Line wanted, none;
        private List<String> says;
        private List<RenderType> faces;

        State state(int light, boolean full) {
            if (says == null) {
                says = new java.util.ArrayList<>();
                faces = new java.util.ArrayList<>();
                says.add(wanted.text.getString());
                says.add(none.text.getString());
                for (Line k : keys) {
                    says.add(k.text.getString());
                }
                for (Poster p : posters) {
                    if (p == null) {
                        says.add("");
                        continue;
                    }
                    faces.add(p.face);
                    says.addAll(List.of(p.bonus == null ? "" : p.bonus.text.getString(), p.name.text.getString(), p.reward.text.getString(), String.valueOf(p.rewardColour),
                            p.left.text.getString(), p.by.text.getString()));
                }
            }
            return new State(says, faces, light, full);
        }
    }

    private Page page;
    private long pageTick = Long.MIN_VALUE;
    private int pageSerial;

    private Line line(Component c) {
        return new Line(c, font.width(c));
    }

    /** This tick's page, made once a tick and shared by every board: all of them show the same four. */
    private Page page(long ticks) {
        int serial = ClientBounties.serial();
        if (page != null && pageTick == ticks && pageSerial == serial) {
            return page;
        }
        List<BountySummary.Entry> all = ClientBounties.entries();
        int pages = Math.max(1, (all.size() + 3) / 4), at = (int) ((ticks / PAGE_TICKS) % pages) * 4;
        long now = ClientBounties.now();
        Page p = new Page();
        p.wanted = line(Component.translatable("gui.bsp_core.bounty.wanted"));
        p.none = line(Component.translatable("gui.bsp_core.bounty.none"));
        for (BountyBoardBlock.Key key : BountyBoardBlock.Key.values()) {
            p.keys[key.ordinal()] = line(Component.translatable("gui.bsp_core.bounty.key." + key.name().toLowerCase(java.util.Locale.ROOT)));
        }
        for (int i = 0; i < 4 && at + i < all.size(); i++) {
            BountySummary.Entry e = all.get(at + i);
            long left = e.endsMs() - now, total = Math.max(1, e.endsMs() - e.placedMs());
            p.posters[i] = new Poster(SkullBlockRenderer.getRenderType(SkullBlock.Types.PLAYER, profile(e.target(), e.targetName())),
                    e.bonus() > 0 && now < e.bonusEndsMs() ? line(Component.translatable("gui.bsp_core.bounty.bonus")) : null,
                    line(Component.literal(e.targetName())), line(Component.literal(reward(e))),
                    e.coinTier() == Bounty.PIECES ? AMBER : TIER_COLOURS[Mth.clamp(e.coinTier(), 0, TIER_COLOURS.length - 1)],
                    line(ClientBounties.left(left)), line(Component.translatable("gui.bsp_core.bounty.by", e.placerName())),
                    Mth.clamp(left / (float) total, 0, 1), left < 24 * 3_600_000L);
        }
        page = p;
        pageTick = ticks;
        pageSerial = serial;
        return p;
    }

    /**
     * Pushes a screen's canvas: its origin is the screen's top left as seen from the front, x to the viewer's right and y down,
     * {@link #UNITS} units to a model pixel.
     */
    private static void onScreen(PoseStack pose, float[] s) {
        pose.pushPose();
        pose.translate(s[1], s[3], SCREEN_Z);
        pose.mulPose(Axis.YP.rotationDegrees(180));   // reads from the front (north)
        pose.scale(1 / UNITS, -1 / UNITS, 1 / UNITS);
    }

    /** A poster's flat panels. */
    private static void panels(MeshDraw d, PoseStack pose, float[] s, @javax.annotation.Nullable Poster p) {
        float w = (s[1] - s[0]) * UNITS, h = (s[3] - s[2]) * UNITS;
        rect(d, pose, 0, 0, w, h, SCREEN_RGB, -5.4f);
        if (p == null) {
            return;
        }
        rect(d, pose, 1, 1, w - 1, h - 1, CARD_RGB, -4.2f);
        if (p.bonus != null) {
            rect(d, pose, w - 25, 2, w - 2, 10, RED_RGB, -3.0f);
        }
        float fx = w / 2 - FACE / 2;
        rect(d, pose, fx - 1, FACE_Y - 1, fx + FACE + 1, FACE_Y + FACE + 1, 0x3B2412, -3.0f);
        rect(d, pose, 6, 62, w - 6, 64, TRACK_RGB, -3.0f);
    }

    /** The moving part of a screen: the time left as a bar that empties, red in the last day; with no bounty a dim slow scan line. */
    private static void bar(MeshDraw d, PoseStack pose, float[] s, @javax.annotation.Nullable Poster p, float t, int slot) {
        float w = (s[1] - s[0]) * UNITS, h = (s[3] - s[2]) * UNITS;
        if (p == null) {
            float y = (t * 0.6f + slot * 21) % h;
            rect(d, pose, 2, y, w - 2, y + 1, 0x2A1C10, -4.2f);
        } else {
            rect(d, pose, 6, 62, 6 + (w - 12) * p.time, 64, p.lastDay ? RED_RGB : AMBER_RGB, -1.8f);
        }
    }

    /** A poster's words; from afar ({@code !full}) only the two biggest, WANTED and the reward. */
    private void words(PoseStack pose, MultiBufferSource buffers, float[] s, Page page, @javax.annotation.Nullable Poster p, boolean full) {
        float w = (s[1] - s[0]) * UNITS, h = (s[3] - s[2]) * UNITS;
        if (p == null) {
            if (full) {
                centre(pose, buffers, page.none, w / 2, h / 2 - 3, 0.7f, DIM, w - 8);
            }
            return;
        }
        centre(pose, buffers, page.wanted, w / 2, 3, 1.15f, AMBER, w - 30);
        centre(pose, buffers, p.reward, w / 2, 51, 1.0f, p.rewardColour, w - 6);
        if (!full) {
            return;
        }
        if (p.bonus != null) {
            centre(pose, buffers, p.bonus, w - 13.5f, 3.2f, 0.6f, 0xFFFFE0C0, 21);
        }
        centre(pose, buffers, p.name, w / 2, 42, 0.75f, PAPER, w - 6);
        centre(pose, buffers, p.left, w / 2, 66, 0.6f, MUTE, w - 6);
        centre(pose, buffers, p.by, w / 2, 74, 0.55f, DIM, w - 6);
    }

    static String reward(BountySummary.Entry e) {
        if (e.coinTier() == Bounty.PIECES) {
            return com.mrgregles.bsp_core.bank.Bank.format(e.amount());
        }
        CoinTier tier = CoinTier.byOrdinal(e.coinTier());
        return e.amount() + " " + (tier == null ? "?" : com.mrgregles.bsp_core.bank.Bank.tierName(tier));
    }

    /** A flat full-bright rectangle on the canvas, {@code z} units toward the screen (negative is behind the text). */
    private static void rect(MeshDraw d, PoseStack pose, float x0, float y0, float x1, float y1, int rgb, float z) {
        d.glowQuad(pose, new float[]{x0, y0, z}, new float[]{x0, y1, z}, new float[]{x1, y1, z}, new float[]{x1, y0, z}, rgb, 255);
    }

    /** One layer of the front of a player's head from their skin, {@code size} units square with its top left at (x, y). */
    private static void skinQuad(PoseStack pose, VertexConsumer vc, float x, float y, float size, float u0, float v0, float z) {
        Matrix4f m = pose.last().pose();
        Matrix3f n = pose.last().normal();
        float u1 = u0 + 8 / 64f, v1 = v0 + 8 / 64f;
        float[][] p = {{x, y}, {x, y + size}, {x + size, y + size}, {x + size, y}};
        float[][] uv = {{u0, v0}, {u0, v1}, {u1, v1}, {u1, v0}};
        for (int k = 0; k < 4; k++) {
            vc.vertex(m, p[k][0], p[k][1], z).color(255, 255, 255, 255).uv(uv[k][0], uv[k][1]).overlayCoords(OverlayTexture.NO_OVERLAY)
                    .uv2(LightTexture.FULL_BRIGHT).normal(n, 0, 0, -1).endVertex();
        }
        for (int k = 3; k >= 0; k--) {
            vc.vertex(m, p[k][0], p[k][1], z).color(255, 255, 255, 255).uv(uv[k][0], uv[k][1]).overlayCoords(OverlayTexture.NO_OVERLAY)
                    .uv2(LightTexture.FULL_BRIGHT).normal(n, 0, 0, 1).endVertex();
        }
    }

    /** The profile to draw a player's skin from: an online player's from the tab list, else one looked up once (Steve or Alex until it comes). */
    static GameProfile profile(UUID id, String name) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getConnection() != null) {
            PlayerInfo info = mc.getConnection().getPlayerInfo(id);
            if (info != null) {
                return info.getProfile();
            }
        }
        GameProfile known = PROFILES.get(id);
        if (known != null) {
            return known;
        }
        GameProfile bare = new GameProfile(id, name);
        PROFILES.put(id, bare);
        SkullBlockEntity.updateGameprofile(bare, filled -> {
            if (filled != null) {
                PROFILES.put(id, filled);
            }
        });
        return bare;
    }

    // ------------------------------------------------------------------ the sign and the keys

    /** WANTED burnt into the sign board (x 9 to 23, y 23.2 to 26.8, its face at z 6.2), lit by the world. */
    private void sign(PoseStack pose, MultiBufferSource buffers, int lit, Line wanted) {
        pose.pushPose();
        pose.translate(23, 26.8f, 6.1f);
        pose.mulPose(Axis.YP.rotationDegrees(180));
        pose.scale(1 / UNITS, -1 / UNITS, 1 / UNITS);
        float k = Math.min((14 - 2) * UNITS / wanted.width, 3.2f * UNITS / 8f);
        pose.pushPose();
        pose.translate(7 * UNITS - wanted.width * k / 2, 1.8f * UNITS - 4 * k, 0);
        pose.scale(k, k, 1);
        font.drawInBatch(wanted.text, 0, 0, INK, false, pose.last().pose(), buffers, Font.DisplayMode.NORMAL, 0, lit);
        pose.popPose();
        pose.popPose();
    }

    /** The key names painted on the shelf plaques (faces at z 2, y 0.6 to 3), lit by the world. */
    private void keys(PoseStack pose, MultiBufferSource buffers, int lit, Line[] names) {
        for (BountyBoardBlock.Key key : BountyBoardBlock.Key.values()) {
            float cx = (float) (key.x0 + key.x1) / 2, w = (float) (key.x1 - key.x0) - 0.8f;
            pose.pushPose();
            pose.translate(cx, 1.8f, 1.9f);
            pose.mulPose(Axis.YP.rotationDegrees(180));
            Line c = names[key.ordinal()];
            float k = Math.min(w / c.width, 1.5f / 8f);
            pose.scale(k, -k, k);
            font.drawInBatch(c.text, -c.width / 2f, -4, PAINT, false, pose.last().pose(), buffers, Font.DisplayMode.NORMAL, 0, lit);
            pose.popPose();
        }
    }

    /** A line centred on canvas x {@code cx} at canvas y {@code y}, {@code k} times the font's size, shrunk to {@code maxW}. */
    private void centre(PoseStack pose, MultiBufferSource buffers, Line c, float cx, float y, float k, int colour, float maxW) {
        float w = c.width;
        if (w * k > maxW) {
            k = maxW / w;
        }
        pose.pushPose();
        pose.translate(cx - w * k / 2, y, 0);
        pose.scale(k, k, 1f);
        font.drawInBatch(c.text, 0, 0, colour, false, pose.last().pose(), buffers, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
        pose.popPose();
    }

    /**
     * Drawn regardless of its own chunk section when the board (BountyBoardBlockEntity.getRenderBoundingBox) reaches into the next one (see {@link Culling}), so it never vanishes at
     * a section edge while part of it is in view; drawn to 48 blocks.
     */
    @Override
    public boolean shouldRenderOffScreen(BountyBoardBlockEntity be) {
        return Culling.leavesSection(be);
    }

    /** Not while the pack's Entity Culling finds it hidden behind blocks. */
    @Override
    public boolean shouldRender(BountyBoardBlockEntity be, net.minecraft.world.phys.Vec3 camera) {
        return !Culling.hidden(be) && BlockEntityRenderer.super.shouldRender(be, camera);
    }

    @Override
    public int getViewDistance() {
        return 48;
    }
}
