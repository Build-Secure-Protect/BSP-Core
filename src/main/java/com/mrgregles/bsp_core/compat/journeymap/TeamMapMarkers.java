package com.mrgregles.bsp_core.compat.journeymap;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.client.TeamMapClient;
import com.mrgregles.bsp_core.team.TeamMap;
import com.mrgregles.bsp_core.team.TeamMapArt;
import journeymap.api.v2.client.IClientAPI;
import journeymap.api.v2.client.display.MarkerOverlay;
import journeymap.api.v2.client.model.MapImage;
import journeymap.api.v2.client.model.TextProperties;
import journeymap.api.v2.common.Context;
import journeymap.api.v2.client.util.UIState;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Team Map's own marker on JourneyMap (look B, vault note "Team Map - Brief"), client only, made only by
 * {@link BspJourneyMapClientPlugin} when JourneyMap is installed. For every teammate or ally JourneyMap is about to draw on screen,
 * {@link TeamMapRadar} switches JourneyMap's own marker off and reports the player here; every other tick this keeps two JourneyMap
 * overlays at their block: the body ({@link TeamMapArt#body}: their face in a solid or, for an ally, dashed ring of the team's
 * colour, greyed with a down-arrow under cover; their name under it on the fullscreen map; the hover lines) and the heading notch
 * ({@link TeamMapArt#notch}, tinted and turned the way they face, in steps of {@link #STEP} degrees).
 * <p>
 * Each player keeps the same two overlay objects (audit TM-A, M2): a new block or look is shown again on the same objects, which
 * JourneyMap moves in place; a new turn or distance changes the objects without showing them again. If JourneyMap lost them (it
 * clears every overlay when it is switched off and on) they are shown again; if it refuses them, {@link TeamMapRadar} falls back to
 * JourneyMap's own marker. Each look is one texture made once from the player's skin (read back from the skin's texture) and freed a
 * minute after its last use. A player not reported for {@link #STALE_MS} (gone, another world, off the roster) loses their marker.
 * <p>
 * The notch is turned for a north-up map (the fullscreen map and the minimap's default). On a minimap that turns with the player,
 * JourneyMap may keep overlays upright on the screen, so the notch would be off by the map's turn: a known limit.
 */
final class TeamMapMarkers {
    private TeamMapMarkers() {}

    /** On-screen width of the marker, in JourneyMap's units; the ring is a little over half of it. */
    static final double DISPLAY = 29.0;
    static final int STEP = 10, EVERY = 2;
    static final long STALE_MS = 5000, FREE_MS = 60_000;

    private static volatile IClientAPI api;
    private record Seen(String name, Vec3 pos, float yaw, TeamMap.Entry entry, ResourceKey<Level> dim, long ms) {}
    private record Shown(MarkerOverlay body, MarkerOverlay notch, MapImage notchImage, String look, BlockPos pos, int turn, long metres) {}
    private record Texture(ResourceLocation id, long usedMs) {}

    private static final Map<UUID, Seen> SEEN = new ConcurrentHashMap<>();
    private static final Map<UUID, Shown> SHOWN = new HashMap<>();
    private static final Map<String, Texture> TEXTURES = new HashMap<>();
    private static ResourceLocation notchTexture;
    private static int ticks, made;

    static void init(IClientAPI clientApi) {
        api = clientApi;
        MinecraftForge.EVENT_BUS.addListener(TeamMapMarkers::onClientTick);
        MinecraftForge.EVENT_BUS.addListener(TeamMapMarkers::onLoggingOut);
    }

    static boolean ready() {
        return api != null;
    }

    /** JourneyMap is about to draw this roster player: they get BSP-Core's marker instead. */
    static void seen(Player p, TeamMap.Entry entry) {
        SEEN.put(p.getUUID(), new Seen(p.getGameProfile().getName(), p.position(), p.getYRot(), entry, p.level().dimension(), Util.getMillis()));
    }

    /**
     * Whether the position is outside the minimap's view while the minimap is the map on screen (the fullscreen map closed). There
     * JourneyMap pins its own markers to the minimap's frame, so {@link TeamMapRadar} leaves the player to JourneyMap (audit TM-A,
     * M1). The view is taken as the circle inside the minimap's square, so a round minimap's corners count as outside too.
     */
    static boolean offMinimap(Vec3 pos) {
        IClientAPI a = api;
        if (a == null) {
            return false;
        }
        UIState full = a.getUIState(Context.UI.Fullscreen), mini = a.getUIState(Context.UI.Minimap);
        if (full != null && full.active || mini == null || !mini.active || mini.blockBounds == null) {
            return false;
        }
        var bb = mini.blockBounds;
        double cx = (bb.minX + bb.maxX) / 2, cz = (bb.minZ + bb.maxZ) / 2, r = Math.min(bb.maxX - bb.minX, bb.maxZ - bb.minZ) / 2 - 2;
        double dx = pos.x - cx, dz = pos.z - cz;
        return dx * dx + dz * dz > r * r;
    }

    private static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || ++ticks % EVERY != 0 || api == null) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            clear();
            return;
        }
        long now = Util.getMillis();
        ResourceKey<Level> here = mc.level.dimension();
        for (Iterator<Map.Entry<UUID, Seen>> it = SEEN.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Seen> e = it.next();
            Seen s = e.getValue();
            if (now - s.ms() > STALE_MS || !s.dim().equals(here) || !TeamMapClient.roster().on() || TeamMapClient.entry(e.getKey()) == null) {
                it.remove();
            }
        }
        for (UUID id : new ArrayList<>(SHOWN.keySet())) {
            if (!SEEN.containsKey(id)) {
                hide(id);
            }
        }
        for (Map.Entry<UUID, Seen> e : SEEN.entrySet()) {
            try {
                show(mc, e.getKey(), e.getValue(), here, now);
            } catch (RuntimeException ex) {
                TeamMapRadar.markersFailed(ex);
                clear();
                return;
            }
        }
        TEXTURES.entrySet().removeIf(t -> {
            boolean old = now - t.getValue().usedMs() > FREE_MS && SHOWN.values().stream().noneMatch(s -> s.look().equals(t.getKey()));
            if (old) {
                mc.getTextureManager().release(t.getValue().id());
            }
            return old;
        });
    }

    private static void show(Minecraft mc, UUID id, Seen s, ResourceKey<Level> here, long now) {
        TeamMap.Entry e = TeamMapClient.entry(id);
        if (e == null) {
            return;
        }
        ResourceLocation skin = skin(mc, id);
        String look = id + "/" + Integer.toHexString(e.colour() & 0xFFFFFF) + (e.ally() ? "/ally" : "/team") + (e.underground() ? "/under" : "/sky") + "/" + skin;
        BlockPos pos = BlockPos.containing(s.pos());
        int turn = Math.floorMod(-(Math.round(s.yaw() / STEP) * STEP + 180), 360);
        long metres = Math.round(Math.sqrt(s.pos().distanceToSqr(mc.player.position())));
        Shown was = SHOWN.get(id);
        if (was != null && !(api.exists(was.body()) && api.exists(was.notch()))) {
            SHOWN.remove(id); // JourneyMap cleared them: make them again
            was = null;
        }
        if (was != null && was.look().equals(look)) {
            touch(look, now);
            if (was.turn() != turn) {
                was.notchImage().setRotation(turn); // read by JourneyMap on every frame
            }
            if (Math.abs(was.metres() - metres) >= 5) {
                was.body().setTitle(String.join("\n", lines(s.name(), e, metres)));
                was.body().flagForRerender();
            }
            if (!was.pos().equals(pos)) {
                was.body().setPoint(pos);
                was.notch().setPoint(pos);
                showBoth(was.body(), was.notch());
            }
            SHOWN.put(id, new Shown(was.body(), was.notch(), was.notchImage(), look, pos, turn, Math.abs(was.metres() - metres) >= 5 ? metres : was.metres()));
            return;
        }
        ResourceLocation body = texture(mc, look, now, () -> TeamMapArt.body(face(mc, skin, id), e.colour(), e.ally(), e.underground()), TeamMapArt.W, TeamMapArt.H);
        if (notchTexture == null) {
            notchTexture = upload(mc, "team_map/notch", TeamMapArt.notch(), TeamMapArt.W, TeamMapArt.W);
        }
        int rgb = TeamMapArt.readable(e.colour());
        double unit = DISPLAY / TeamMapArt.W;
        MapImage bodyImage = new MapImage(body, 0, 0, TeamMapArt.W, TeamMapArt.H, 0xFFFFFF, 1f)
                .setDisplayWidth(DISPLAY).setDisplayHeight(TeamMapArt.H * unit).setAnchorX(TeamMapArt.C * unit).setAnchorY(TeamMapArt.C * unit);
        MapImage notchImage = new MapImage(notchTexture, 0, 0, TeamMapArt.W, TeamMapArt.W, rgb, 1f)
                .setDisplayWidth(DISPLAY).setDisplayHeight(DISPLAY).setAnchorX(TeamMapArt.C * unit).setAnchorY(TeamMapArt.C * unit).setRotation(turn);
        // the label's offset counts upwards on JourneyMap's unturned fullscreen map: below the ring (or the arrow) by half a line
        TextProperties text = new TextProperties().setColor(rgb).setFontShadow(true).setBackgroundOpacity(0.4f)
                .setActiveUIs(Context.UI.Fullscreen).setOffsetY(-(int) Math.round((e.underground() ? 27 : 17) * unit + 5));
        MarkerOverlay bodyOverlay, notchOverlay;
        if (was != null) {
            bodyOverlay = was.body();
            notchOverlay = was.notch();
            bodyOverlay.setIcon(bodyImage).setPoint(pos);
            notchOverlay.setIcon(notchImage).setPoint(pos);
        } else {
            bodyOverlay = new MarkerOverlay(BSPCore.MODID, pos, bodyImage);
            notchOverlay = new MarkerOverlay(BSPCore.MODID, pos, notchImage);
            bodyOverlay.setDimension(here).setOverlayGroupName("Team Map").setActiveUIs(Context.UI.Minimap, Context.UI.Fullscreen).setDisplayOrder(1000);
            notchOverlay.setDimension(here).setOverlayGroupName("Team Map").setActiveUIs(Context.UI.Minimap, Context.UI.Fullscreen).setDisplayOrder(1001);
        }
        bodyOverlay.setLabel(s.name()).setTitle(String.join("\n", lines(s.name(), e, metres)));
        bodyOverlay.setTextProperties(text);
        bodyOverlay.flagForRerender();
        showBoth(bodyOverlay, notchOverlay);
        if (!api.exists(bodyOverlay) || !api.exists(notchOverlay)) {
            api.remove(bodyOverlay);
            api.remove(notchOverlay);
            throw new IllegalStateException("JourneyMap did not take the Team Map marker (see JourneyMap's log)");
        }
        SHOWN.put(id, new Shown(bodyOverlay, notchOverlay, notchImage, look, pos, turn, metres));
    }

    /** Shows the overlays (the same objects again move in place). JourneyMap catches its own errors; {@link IClientAPI#exists} tells. */
    private static void showBoth(MarkerOverlay body, MarkerOverlay notch) {
        try {
            api.show(body);
            api.show(notch);
        } catch (Exception ex) {
            throw new IllegalStateException("JourneyMap refused the Team Map marker", ex);
        }
    }

    /** The hover lines: name, team (or ally), distance, underground. */
    static List<String> lines(String name, TeamMap.Entry e, long metres) {
        List<String> out = new ArrayList<>();
        out.add(name);
        out.add(I18n.get(e.ally() ? "tooltip.bsp_core.team_map.ally" : "tooltip.bsp_core.team_map.team", e.team()));
        out.add(I18n.get("tooltip.bsp_core.team_map.distance", metres));
        if (e.underground()) {
            out.add(I18n.get("tooltip.bsp_core.team_map.underground"));
        }
        return out;
    }

    private static void hide(UUID id) {
        Shown s = SHOWN.remove(id);
        if (s != null && api != null) {
            api.remove(s.body());
            api.remove(s.notch());
        }
    }

    private static void clear() {
        for (UUID id : new ArrayList<>(SHOWN.keySet())) {
            hide(id);
        }
        SEEN.clear();
    }

    private static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        clear();
        Minecraft mc = Minecraft.getInstance();
        TEXTURES.values().forEach(t -> mc.getTextureManager().release(t.id()));
        TEXTURES.clear();
    }

    private static void touch(String look, long now) {
        Texture t = TEXTURES.get(look);
        if (t != null) {
            TEXTURES.put(look, new Texture(t.id(), now));
        }
    }

    private static ResourceLocation texture(Minecraft mc, String look, long now, java.util.function.Supplier<int[]> art, int w, int h) {
        Texture t = TEXTURES.get(look);
        if (t == null) {
            t = new Texture(upload(mc, "team_map/marker_" + made++, art.get(), w, h), now);
        }
        TEXTURES.put(look, new Texture(t.id(), now));
        return t.id();
    }

    private static ResourceLocation upload(Minecraft mc, String path, int[] argb, int w, int h) {
        NativeImage img = new NativeImage(NativeImage.Format.RGBA, w, h, true);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int c = argb[y * w + x];
                img.setPixelRGBA(x, y, c & 0xFF00FF00 | (c & 0xFF) << 16 | c >> 16 & 0xFF); // ARGB to the ABGR NativeImage holds
            }
        }
        ResourceLocation id = new ResourceLocation(BSPCore.MODID, path);
        mc.getTextureManager().register(id, new DynamicTexture(img));
        return id;
    }

    private static ResourceLocation skin(Minecraft mc, UUID id) {
        PlayerInfo info = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(id);
        return info != null ? info.getSkinLocation() : DefaultPlayerSkin.getDefaultSkin(id);
    }

    /** The player's face, read back from their skin's texture; a plain face when it cannot be read yet. */
    private static int[] face(Minecraft mc, ResourceLocation skin, UUID id) {
        try {
            AbstractTexture tex = mc.getTextureManager().getTexture(skin);
            tex.bind();
            int w = GlStateManager._getTexLevelParameter(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
            int h = GlStateManager._getTexLevelParameter(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
            if (w >= 64 && h >= 32 && w % 64 == 0) {
                try (NativeImage img = new NativeImage(w, h, false)) {
                    img.downloadTexture(0, false);
                    return TeamMapArt.face((x, y) -> {
                        int c = img.getPixelRGBA(x, y);
                        return c & 0xFF00FF00 | (c & 0xFF) << 16 | c >> 16 & 0xFF;
                    }, w / 64);
                }
            }
        } catch (RuntimeException ignored) {
            // fall through to the plain face
        }
        int[] plain = new int[64];
        java.util.Arrays.fill(plain, 0xFF8A8A8A);
        return plain;
    }
}
