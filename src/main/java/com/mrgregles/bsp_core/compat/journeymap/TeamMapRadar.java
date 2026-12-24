package com.mrgregles.bsp_core.compat.journeymap;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.client.TeamMapClient;
import com.mrgregles.bsp_core.team.TeamMap;
import journeymap.api.v2.client.entity.WrappedEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.List;

/**
 * Team Map on JourneyMap's player radar (vault note "Team Map - Brief"), client only. Called for every player JourneyMap is about
 * to draw:
 * <ul>
 * <li>Team Map off (no roster from the server): JourneyMap draws them its own way.</li>
 * <li>Not on the roster: left off the map, unless the player sees everyone (an operator). Far away the server never sent them;
 * near by (Expanded Radar off, JourneyMap using the players round you) this keeps the map to the team.</li>
 * <li>On the roster, sneaking, invisible or a spectator: left off, as JourneyMap's server does for players far away.</li>
 * <li>On the roster, outside the minimap's view while the minimap is on screen: JourneyMap's own marker in the team's colour, which
 * JourneyMap pins to the minimap's frame (BSP-Core's overlays are not drawn off the map).</li>
 * <li>On the roster: JourneyMap's own marker is switched off and {@link TeamMapMarkers} draws BSP-Core's (look B). If those markers
 * ever fail, JourneyMap's own marker is used instead, in the team's colour with the same hover lines.</li>
 * </ul>
 */
final class TeamMapRadar {
    private TeamMapRadar() {}

    private static volatile boolean markersBroken;

    static void onPlayer(WrappedEntity w) {
        TeamMap.Roster roster = TeamMapClient.roster();
        if (!roster.on()) {
            return;
        }
        Entity e = w.getEntityRef() == null ? null : w.getEntityRef().get();
        Minecraft mc = Minecraft.getInstance();
        if (!(e instanceof Player p) || mc.player == null || p.getUUID().equals(mc.player.getUUID())) {
            return;
        }
        TeamMap.Entry entry = TeamMapClient.entry(p.getUUID());
        if (entry == null) {
            if (!roster.seeAll()) {
                w.setDisable(true);
            }
            return;
        }
        if (w.isSneaking() || w.isInvisible() || p.isSpectator()) {
            w.setDisable(true);
            return;
        }
        if (TeamMapMarkers.ready() && !markersBroken && !TeamMapMarkers.offMinimap(p.position())) {
            TeamMapMarkers.seen(p, entry);
            w.setDisable(true);
            return;
        }
        colour(w, p, entry, mc);
    }

    /** The fallback: JourneyMap's own marker in the team's colour, with Team Map's hover lines after JourneyMap's own. */
    private static void colour(WrappedEntity w, Player p, TeamMap.Entry entry, Minecraft mc) {
        int rgb = com.mrgregles.bsp_core.team.TeamMapArt.readable(entry.colour());
        w.setColor(rgb);
        w.setTeamColor(rgb);
        w.setLabelColor(rgb);
        w.setCustomName(Component.literal(p.getGameProfile().getName()));
        List<Component> lines = new ArrayList<>(w.getEntityToolTips() == null ? List.of() : w.getEntityToolTips());
        lines.add(Component.translatable(entry.ally() ? "tooltip.bsp_core.team_map.ally" : "tooltip.bsp_core.team_map.team", entry.team())
                .withStyle(s -> s.withColor(TextColor.fromRgb(rgb))));
        lines.add(Component.translatable("tooltip.bsp_core.team_map.distance", Math.round(Math.sqrt(p.distanceToSqr(mc.player)))).withStyle(ChatFormatting.GRAY));
        if (entry.underground()) {
            lines.add(Component.translatable("tooltip.bsp_core.team_map.underground").withStyle(ChatFormatting.GRAY));
        }
        w.setEntityToolTips(lines);
    }

    /** BSP-Core's markers failed: from now on JourneyMap's own marker is coloured instead. Logged once. */
    static void markersFailed(Throwable t) {
        if (!markersBroken) {
            markersBroken = true;
            BSPCore.LOGGER.error("Team Map: drawing BSP-Core's markers on JourneyMap failed; JourneyMap's own markers are coloured instead", t);
        }
    }
}
