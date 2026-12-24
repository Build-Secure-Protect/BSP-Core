package com.mrgregles.bsp_core.client;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.team.TeamMap;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The client's copy of its Team Map roster ({@code TeamMapRosterPacket}). Holds no JourneyMap types, so it loads without
 * JourneyMap; {@code compat/journeymap/TeamMapRadar} reads it when JourneyMap draws a player. Cleared when leaving a server, so a
 * server without BSP-Core's Team Map (or with it off) leaves the map as JourneyMap draws it.
 */
@Mod.EventBusSubscriber(modid = BSPCore.MODID, value = Dist.CLIENT)
public final class TeamMapClient {
    private TeamMapClient() {}

    private static volatile TeamMap.Roster roster = TeamMap.Roster.OFF;
    private static volatile Map<UUID, TeamMap.Entry> byId = Map.of();

    public static void receive(TeamMap.Roster r) {
        Map<UUID, TeamMap.Entry> m = new HashMap<>();
        for (TeamMap.Entry e : r.players()) {
            m.putIfAbsent(e.id(), e);
        }
        byId = Map.copyOf(m);
        roster = r;
    }

    public static TeamMap.Roster roster() {
        return roster;
    }

    /** The player's entry, or null when the map may not show them. */
    public static TeamMap.Entry entry(UUID id) {
        return byId.get(id);
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        receive(TeamMap.Roster.OFF);
    }

    /** A new login (also a server switch through the proxy): forget the last server's roster; this one sends its own. */
    @SubscribeEvent
    public static void onLoggingIn(ClientPlayerNetworkEvent.LoggingIn event) {
        receive(TeamMap.Roster.OFF);
    }
}
