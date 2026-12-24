package com.mrgregles.bsp_core.compat.journeymap;

import com.mrgregles.bsp_core.BSPCore;
import journeymap.api.v2.client.IClientAPI;
import journeymap.api.v2.client.IClientPlugin;
import journeymap.api.v2.client.event.EntityRadarUpdateEvent;
import journeymap.api.v2.common.JourneyMapPlugin;
import journeymap.api.v2.common.event.ClientEventRegistry;

/**
 * Team Map's hook into JourneyMap's client (vault note "Team Map - Brief"). JourneyMap finds this class by its annotation and
 * makes it itself, only when JourneyMap is installed (a dedicated server does not look for client plugins). Every player
 * JourneyMap is about to draw passes through {@link TeamMapRadar}: teammates and allies get BSP-Core's own marker
 * ({@link TeamMapMarkers}), everyone else is left off. The class names no game client class.
 */
@JourneyMapPlugin(apiVersion = "2.0.0")
public class BspJourneyMapClientPlugin implements IClientPlugin {
    private static volatile boolean failed;

    @Override
    public String getModId() {
        return BSPCore.MODID;
    }

    @Override
    public void initialize(IClientAPI api) {
        ClientEventRegistry.ENTITY_RADAR_UPDATE_EVENT.subscribe(BSPCore.MODID, BspJourneyMapClientPlugin::onRadarUpdate);
        TeamMapMarkers.init(api);
    }

    static void onRadarUpdate(EntityRadarUpdateEvent event) {
        if (event.getType() != EntityRadarUpdateEvent.EntityType.PLAYER || event.getWrappedEntity() == null) {
            return;
        }
        try {
            TeamMapRadar.onPlayer(event.getWrappedEntity());
        } catch (RuntimeException e) {
            if (!failed) {
                failed = true;
                BSPCore.LOGGER.error("Team Map: drawing a player on JourneyMap failed; JourneyMap draws them its own way", e);
            }
        }
    }
}
