package com.mrgregles.bsp_core.team;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.network.BSPNetwork;
import com.mrgregles.bsp_core.network.TeamMapRosterPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Sends each player their Team Map roster ({@link TeamMap#roster}) when it changes: checked every {@link #EVERY} ticks for
 * everyone online, so a join, a leave, a kick, an alliance's coordinate switch, a colour change and a copy from another server of
 * the network all reach the map within half a second, without a hook in each of those places. Nothing is sent while it stays
 * the same, except that the first roster after a login is always sent (also when Team Map is off), so a client that came through
 * the proxy from a server with Team Map on never keeps that server's roster. The server's own hiding ({@link TeamMap#mayShow})
 * does not wait for this: it reads the ledgers on every update.
 */
@Mod.EventBusSubscriber(modid = BSPCore.MODID)
public final class TeamMapRoster {
    private TeamMapRoster() {}

    public static final int EVERY = 10;
    private static final Map<UUID, TeamMap.Roster> SENT = new HashMap<>();
    private static int ticks;

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || ++ticks % EVERY != 0) {
            return;
        }
        MinecraftServer server = event.getServer();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            refresh(p);
        }
    }

    /** Sends the player's roster if it differs from the last one sent to them; true when sent. */
    public static boolean refresh(ServerPlayer player) {
        TeamMap.Roster now = TeamMap.roster(player.server, player.getUUID(), TeamMap.isOp(player.server, player.getUUID()));
        if (now.equals(SENT.get(player.getUUID()))) {
            return false;
        }
        SENT.put(player.getUUID(), now);
        if (player.connection != null) {
            BSPNetwork.sendChecked(player, new TeamMapRosterPacket(now), TeamMapRosterPacket::encode, "the Team Map roster");
        }
        return true;
    }

    /** The roster last sent to the player, or null. */
    public static TeamMap.Roster sent(UUID player) {
        return SENT.get(player);
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        SENT.remove(event.getEntity().getUUID());
        if (event.getEntity() instanceof ServerPlayer p) {
            refresh(p);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        SENT.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        SENT.clear();
    }
}
