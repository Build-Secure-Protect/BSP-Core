package com.mrgregles.bsp_core.gametest;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.compat.journeymap.JourneyMapOptions;
import com.mrgregles.bsp_core.team.Teams;
import journeymap.api.v2.server.event.PlayerRadarUpdateEvent;
import net.minecraft.ChatFormatting;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;

import java.util.List;
import java.util.Map;

/**
 * The body of GameTest {@code team_map_against_the_real_journeymap}, in a class of its own so that it is loaded only when
 * JourneyMap is (runs with {@code -PwithJourneyMap}). JourneyMap's own classes (its plugin list, its event bus, its options) are
 * reached by reflection, as {@link JourneyMapOptions} reaches them; only the api is compiled against.
 */
final class TeamMapJourneyMapChecks {
    private TeamMapJourneyMapChecks() {}

    @SuppressWarnings({"unchecked", "rawtypes"})
    static void run(GameTestHelper h) throws ReflectiveOperationException, java.io.IOException {
        Object helper = Class.forName("journeymap.api.common.PluginHelper").getMethod("getInstance").invoke(null);
        Map<?, ?> plugins = (Map<?, ?>) helper.getClass().getMethod("getServerPlugins").invoke(helper);
        h.assertTrue(plugins.containsKey(BSPCore.MODID), "JourneyMap made BSP-Core's server plugin: " + plugins.keySet());
        h.assertTrue(com.mrgregles.bsp_core.compat.journeymap.BspJourneyMapServerPlugin.started(), "and started it, so the options may be opened");
        ServerPlayer a = MockPlayers.serverPlayer(h, GameType.SURVIVAL), a2 = MockPlayers.serverPlayer(h, GameType.SURVIVAL), c = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        try {
            h.assertTrue(Teams.create(a, "JmReal " + Long.toString(System.nanoTime() % 100000, 36), ChatFormatting.GOLD).ok(), "a team");
            h.assertTrue(Teams.invite(a, a2).ok() && Teams.accept(a2).ok(), "a2 joins it");
            h.assertTrue(shown(a, a2, true, false), "JourneyMap's event keeps a teammate");
            h.assertFalse(shown(a, c, true, false), "JourneyMap's event hides an outsider");
            c.server.getPlayerList().op(c.getGameProfile()); // the hook judges operators by the server's operator list, not JourneyMap's flag
            try {
                h.assertTrue(shown(c, a, true, false), "an operator (on the operator list) sees everyone");
            } finally {
                c.server.getPlayerList().deop(c.getGameProfile());
            }
            h.assertFalse(shown(c, a, true, true), "JourneyMap's own operator flag alone does not count");
            h.assertFalse(shown(a, a2, false, false), "a player JourneyMap hid stays hidden");
            h.assertTrue(removeCancelled(a, c) && !removeCancelled(a, a2), "an outsider's leaving is not told; a teammate's is");
        } finally {
            if (Teams.teamOf(a.server, a.getUUID()) != null) {
                Teams.disband(a);
            }
        }
        // JourneyMap's options: set them back to the BSP servers' old values, then let BSP-Core set them
        Class<?> manager = Class.forName("journeymap.common.properties.PropertiesManager");
        Object pm = manager.getMethod("getInstance").invoke(null);
        Object global = manager.getMethod("getGlobalProperties").invoke(pm);
        @SuppressWarnings({"unchecked", "rawtypes"})
        Object ops = Enum.valueOf((Class<? extends Enum>) Class.forName("journeymap.common.properties.ServerOption"), "OPS");
        set(global, "worldPlayerRadar", ops);
        set(global, "seeUndergroundPlayers", ops);
        set(global, "playerRadarEnabled", Boolean.FALSE);
        set(global, "hideOps", Boolean.TRUE);
        java.io.File record = a.server.getFile(JourneyMapOptions.RECORD);
        java.nio.file.Files.deleteIfExists(record.toPath());
        List<String> changed = JourneyMapOptions.apply(a.server);
        h.assertTrue(changed.size() >= 4 && changed.get(0).equals("Expanded Radar to ALL (was OPS)") && changed.contains("Hide Ops to off (was on)"), "the changes are listed: " + changed);
        h.assertTrue("ALL".equals(String.valueOf(get(global, "worldPlayerRadar"))) && "ALL".equals(String.valueOf(get(global, "seeUndergroundPlayers")))
                && Boolean.TRUE.equals(get(global, "playerRadarEnabled")) && Boolean.FALSE.equals(get(global, "hideOps")), "the options are set");
        h.assertTrue(JourneyMapOptions.apply(a.server).isEmpty(), "a second start changes nothing");
        java.io.File file = (java.io.File) global.getClass().getMethod("getFile").invoke(global);
        h.assertTrue(file.exists() && java.nio.file.Files.readString(file.toPath()).contains("\"worldPlayerRadar\": \"ALL\""), "saved to " + file);
        h.assertTrue(record.exists() && java.nio.file.Files.readString(record.toPath()).contains("\"was\": \"OPS\""), "the old values are kept in " + record);
        // Team Map off (or setJourneyMapOptions off): the old values come back, but not over an admin's own change since
        set(global, "seeUndergroundPlayers", Enum.valueOf((Class) ((Enum<?>) ops).getDeclaringClass(), "NONE"));
        List<String> back = JourneyMapOptions.restore(a.server);
        h.assertTrue("OPS".equals(String.valueOf(get(global, "worldPlayerRadar"))) && Boolean.TRUE.equals(get(global, "hideOps"))
                && Boolean.FALSE.equals(get(global, "playerRadarEnabled")), "put back: " + back);
        h.assertTrue("NONE".equals(String.valueOf(get(global, "seeUndergroundPlayers"))), "an option the admin changed since is left alone");
        h.assertFalse(record.exists(), "the record is used up");
        h.assertTrue(JourneyMapOptions.restore(a.server).isEmpty(), "nothing left to put back");
    }

    private static boolean shown(ServerPlayer receiver, ServerPlayer remote, boolean visible, boolean op) throws ReflectiveOperationException {
        PlayerRadarUpdateEvent e = new PlayerRadarUpdateEvent(receiver, remote.getUUID(), remote, PlayerRadarUpdateEvent.Action.UPDATE, visible, op);
        Class.forName("journeymap.api.services.EventBus").getMethod("post", Class.forName("journeymap.api.v2.common.event.impl.JourneyMapEvent")).invoke(null, e);
        return !e.isCancelled() && e.isVisible();
    }

    private static boolean removeCancelled(ServerPlayer receiver, ServerPlayer remote) throws ReflectiveOperationException {
        PlayerRadarUpdateEvent e = new PlayerRadarUpdateEvent(receiver, remote.getUUID(), remote, PlayerRadarUpdateEvent.Action.REMOVE, true, false);
        Class.forName("journeymap.api.services.EventBus").getMethod("post", Class.forName("journeymap.api.v2.common.event.impl.JourneyMapEvent")).invoke(null, e);
        return e.isCancelled();
    }

    private static Object get(Object props, String field) throws ReflectiveOperationException {
        Object option = props.getClass().getField(field).get(props);
        return option.getClass().getMethod("get").invoke(option);
    }

    private static void set(Object props, String field, Object value) throws ReflectiveOperationException {
        Object option = props.getClass().getField(field).get(props);
        option.getClass().getMethod("set", Object.class).invoke(option, value);
    }
}
