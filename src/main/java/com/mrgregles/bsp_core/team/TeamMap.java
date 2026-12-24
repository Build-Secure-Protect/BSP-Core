package com.mrgregles.bsp_core.team;

import com.mojang.authlib.GameProfile;
import com.mrgregles.bsp_core.BSPConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Team Map: who may see whom on a map mod's player radar (JourneyMap's, through {@code compat/journeymap}; vault note
 * "Team Map - Brief"). A player sees their teammates, and the players of an allied team that shares its coordinates with the
 * alliance (the switch on the ALLIES page). Operators see everyone while {@code team.map.staffSeeEveryone} is on, and are seen by
 * no one but operators while {@code team.map.hideOperators} is on (it stands in for JourneyMap's own Hide Ops, which BSP-Core
 * switches off because it hides every player from non-operators). Everyone else is hidden; with teams switched off nobody has a
 * teammate, so only operators see anyone. The rule only ever hides: the map mod's own rules (sneaking, spectators, other worlds)
 * still apply on top of it. Read from the ledgers on every call, so joining or leaving a team or an alliance shows at the map
 * mod's next update.
 */
public final class TeamMap {
    private TeamMap() {}

    /** Whether Team Map limits the map at all. */
    public static boolean enabled() {
        return BSPConfig.getOr(BSPConfig.TEAM_MAP_ENABLED, true);
    }

    /** Whether operators see every player. */
    public static boolean staffSeeEveryone() {
        return BSPConfig.getOr(BSPConfig.TEAM_MAP_STAFF_SEE_ALL, true);
    }

    /** Whether operators are left off the maps of everyone who is not an operator, their teammates included. */
    public static boolean hideOperators() {
        return BSPConfig.getOr(BSPConfig.TEAM_MAP_HIDE_OPS, true);
    }

    /** Whether BSP-Core sets JourneyMap's server options at start (otherwise it puts back the ones it found). */
    public static boolean setsJourneyMapOptions() {
        return enabled() && BSPConfig.getOr(BSPConfig.TEAM_MAP_SET_JOURNEYMAP, true);
    }

    /** Whether the player is an operator here, by the server's operator list (the one test for the server hook and the roster). */
    public static boolean isOp(MinecraftServer server, UUID player) {
        net.minecraft.server.level.ServerPlayer online = server.getPlayerList().getPlayer(player);
        return server.getPlayerList().isOp(online != null ? online.getGameProfile() : new GameProfile(player, ""));
    }

    /** {@link #mayShow(MinecraftServer, UUID, UUID, boolean, boolean)} with the remote's operator status looked up. */
    public static boolean mayShow(MinecraftServer server, UUID receiver, UUID remote, boolean receiverOp) {
        return mayShow(server, receiver, remote, receiverOp, isOp(server, remote));
    }

    /** Whether {@code receiver}'s map may show {@code remote}. True for everyone while Team Map is off. */
    public static boolean mayShow(MinecraftServer server, UUID receiver, UUID remote, boolean receiverOp, boolean remoteOp) {
        if (!enabled() || receiver.equals(remote)) {
            return true;
        }
        if (receiverOp && staffSeeEveryone()) {
            return true;
        }
        if (remoteOp && !receiverOp && hideOperators()) {
            return false;
        }
        if (!Teams.enabled()) {
            return false;
        }
        Team mine = Teams.teamOf(server, receiver);
        Team theirs = mine == null ? null : Teams.teamOf(server, remote);
        if (theirs == null) {
            return false;
        }
        if (theirs.id.equals(mine.id)) {
            return mine.has(remote);
        }
        return allyShares(server, mine, theirs);
    }

    /** Whether {@code theirs} is in {@code mine}'s alliance and shares its coordinates with it. */
    private static boolean allyShares(MinecraftServer server, Team mine, Team theirs) {
        if (!Alliances.enabled()) {
            return false;
        }
        Alliance a = Alliances.allianceOfTeam(server, mine.id);
        Alliance.Seat seat = a == null ? null : a.teams().get(theirs.id);
        return seat != null && seat.shareCoords;
    }

    /**
     * One player a map may show, as the client draws them: their team's colour ({@code 0xRRGGBB}) and name, whether they are an ally,
     * and whether they are underground ({@link #underground}; false when not online on this server). The server decides underground
     * because a client far away has not loaded the land round them.
     */
    public record Entry(UUID id, boolean ally, int colour, String team, boolean underground) {}

    /**
     * What the player's client needs to draw Team Map (sent by {@link TeamMapRoster}): whether Team Map is on, whether they see
     * everyone (an operator while {@code staffSeeEveryone}), and the players {@link #mayShow} lets through, teammates first, each once.
     */
    public record Roster(boolean on, boolean seeAll, List<Entry> players) {
        public static final Roster OFF = new Roster(false, false, List.of());
    }

    public static Roster roster(MinecraftServer server, UUID player, boolean op) {
        if (!enabled()) {
            return Roster.OFF;
        }
        boolean seeAll = op && staffSeeEveryone();
        Team mine = Teams.enabled() ? Teams.teamOf(server, player) : null;
        if (mine == null) {
            return new Roster(true, seeAll, List.of());
        }
        boolean dropOps = !op && hideOperators();
        List<Entry> out = new ArrayList<>();
        for (UUID m : mine.members().keySet()) {
            if (!m.equals(player) && sameTeam(server, m, mine) && !(dropOps && isOp(server, m))) {
                out.add(new Entry(m, false, rgb(mine.colour), mine.name, underground(server, m)));
            }
        }
        Alliance a = Alliances.enabled() ? Alliances.allianceOfTeam(server, mine.id) : null;
        if (a != null) {
            TeamLedger teams = TeamLedger.get(server);
            for (var e : a.teams().entrySet()) {
                Team t = e.getKey().equals(mine.id) || !e.getValue().shareCoords ? null : teams.team(e.getKey());
                if (t != null) {
                    for (UUID m : t.members().keySet()) {
                        if (sameTeam(server, m, t) && !(dropOps && isOp(server, m))) {
                            out.add(new Entry(m, true, rgb(t.colour), t.name, underground(server, m)));
                        }
                    }
                }
            }
        }
        return new Roster(true, seeAll, out);
    }

    /**
     * Whether the ledger puts {@code player} in {@code team}: a team's member list can lag behind a copy from another server that
     * already moved the player to a new team, so the member list alone is not trusted.
     */
    private static boolean sameTeam(MinecraftServer server, UUID player, Team team) {
        Team now = Teams.teamOf(server, player);
        return now != null && now.id.equals(team.id);
    }

    /** Whether the player is online here and {@link #underground(Level, Vec3) underground}; false when they are not online here. */
    public static boolean underground(MinecraftServer server, UUID player) {
        net.minecraft.server.level.ServerPlayer p = server.getPlayerList().getPlayer(player);
        return p != null && underground(p.level(), p.getEyePosition());
    }

    /**
     * Under cover, as JourneyMap judges underground: no open sky above the eyes (so also under a roof or leaves). Never in a world
     * without a sky (the Nether), where everyone would count.
     */
    public static boolean underground(Level level, Vec3 eyes) {
        return level.dimensionType().hasSkyLight() && !level.canSeeSky(BlockPos.containing(eyes));
    }

    /** The chat colour as {@code 0xRRGGBB}; white when it has none. */
    static int rgb(ChatFormatting colour) {
        Integer c = colour == null ? null : colour.getColor();
        return c == null ? 0xFFFFFF : c;
    }
}
