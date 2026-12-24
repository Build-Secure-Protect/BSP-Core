package com.mrgregles.bsp_core.compat.journeymap;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.team.TeamMap;
import journeymap.api.v2.common.JourneyMapPlugin;
import journeymap.api.v2.common.event.ServerEventRegistry;
import journeymap.api.v2.server.IServerAPI;
import journeymap.api.v2.server.IServerPlugin;
import journeymap.api.v2.server.event.PlayerRadarUpdateEvent;
import net.minecraft.server.level.ServerPlayer;

/**
 * Team Map's hook into JourneyMap's server (vault note "Team Map - Brief"). JourneyMap finds this class by its annotation and
 * makes it itself, only when JourneyMap is installed; nothing else in BSP-Core refers to it, so BSP-Core runs without JourneyMap.
 * <p>
 * Every few ticks JourneyMap's Expanded Radar asks, for each pair of players in the same world, whether the receiver's map may
 * show the other (UPDATE). This hides everyone {@link TeamMap#mayShow} turns down: a hidden player is sent as their id alone, with
 * no position, so the hiding cannot be undone on the client. When a player leaves a world (portal, death, logout) JourneyMap tells
 * every other player (REMOVE); that notice is cancelled for receivers who may not see them. It never shows a player JourneyMap hid
 * (sneaking, spectators, another world): JourneyMap would draw a player from another world at their coordinates on the receiver's map.
 * <p>
 * Operators are judged by the server's operator list ({@link TeamMap#isOp}), as for the client's roster, not by JourneyMap's own
 * test (which also counts JourneyMap's developers and, on a single-player world, creative players).
 * <p>
 * {@link #started()} tells {@link JourneyMapOptions} that the hook is running before it opens JourneyMap's Expanded Radar to all.
 */
@JourneyMapPlugin(apiVersion = "2.0.0")
public class BspJourneyMapServerPlugin implements IServerPlugin {
    private static volatile boolean started, failed;

    @Override
    public String getModId() {
        return BSPCore.MODID;
    }

    @Override
    public void initialize(IServerAPI api) {
        if (!started) {
            // JourneyMap starts its plugins again on every single-player world opened; subscribe once
            ServerEventRegistry.PLAYER_RADAR_UPDATE_EVENT.subscribe(BSPCore.MODID, BspJourneyMapServerPlugin::onRadarUpdate);
            started = true;
            BSPCore.LOGGER.info("Team Map: JourneyMap's player radar now shows each player their team");
        }
    }

    /** Whether JourneyMap started this hook (so the radar's events go through {@link TeamMap#mayShow}). */
    public static boolean started() {
        return started;
    }

    static void onRadarUpdate(PlayerRadarUpdateEvent event) {
        boolean update = event.getAction() == PlayerRadarUpdateEvent.Action.UPDATE;
        if (update && !event.isVisible() || event.isCancelled()) {
            return;
        }
        try {
            ServerPlayer receiver = event.getReceiver();
            if (receiver != null && !TeamMap.mayShow(receiver.server, receiver.getUUID(), event.getRemoteId(), TeamMap.isOp(receiver.server, receiver.getUUID()))) {
                hide(event, update);
            }
        } catch (RuntimeException e) {
            // never break JourneyMap's tick; hide rather than show while the rule cannot be read
            hide(event, update);
            if (!failed) {
                failed = true;
                BSPCore.LOGGER.error("Team Map: the rule failed; players are hidden from each other's maps until it works", e);
            }
        }
    }

    private static void hide(PlayerRadarUpdateEvent event, boolean update) {
        if (update) {
            event.setVisible(false);
        } else {
            event.cancel();
        }
    }
}
