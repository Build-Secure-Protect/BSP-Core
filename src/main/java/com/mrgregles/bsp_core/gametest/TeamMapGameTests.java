package com.mrgregles.bsp_core.gametest;

import com.mrgregles.bsp_core.BSPConfig;
import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.team.Alliances;
import com.mrgregles.bsp_core.team.Team;
import com.mrgregles.bsp_core.team.TeamMap;
import com.mrgregles.bsp_core.team.TeamMapArt;
import com.mrgregles.bsp_core.team.Teams;
import net.minecraft.ChatFormatting;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * GameTests for Team Map's rule (vault note "Team Map - Brief"): who a player's map (JourneyMap's player radar) may show.
 * Teammates yes, players of other teams and of none no, allies only while their team shares its coordinates, operators
 * everyone unless the staff switch is off, everyone while Team Map is off, and a team change counts at once. Each test makes
 * teams of its own and ends them, and sets any switch back before it returns (in the same tick, so no other test sees it).
 */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class TeamMapGameTests {
    private static final String EMPTY = "empty";

    private static ServerPlayer survivor(GameTestHelper h) {
        return MockPlayers.serverPlayer(h, GameType.SURVIVAL);
    }

    private static String name(String prefix) {
        String n = prefix + " " + Long.toString(System.nanoTime() % 1_000_000_000L, 36);
        return n.substring(0, Math.min(16, n.length()));
    }

    private static Team team(GameTestHelper h, ServerPlayer leader, String prefix, ChatFormatting colour) {
        h.assertTrue(Teams.create(leader, name(prefix), colour).ok(), "a team for " + prefix);
        return Teams.teamOf(leader.server, leader.getUUID());
    }

    private static boolean sees(ServerPlayer receiver, ServerPlayer remote) {
        return TeamMap.mayShow(receiver.server, receiver.getUUID(), remote.getUUID(), false);
    }

    private static void disband(ServerPlayer... leaders) {
        for (ServerPlayer p : leaders) {
            if (Teams.teamOf(p.server, p.getUUID()) != null) {
                Teams.disband(p);
            }
        }
    }

    @GameTest(template = EMPTY)
    public void team_map_shows_teammates_and_hides_everyone_else(GameTestHelper h) {
        ServerPlayer a = survivor(h), a2 = survivor(h), b = survivor(h), loner = survivor(h);
        try {
            team(h, a, "Ember", ChatFormatting.GOLD);
            h.assertTrue(Teams.invite(a, a2).ok() && Teams.accept(a2).ok(), "a2 joins a's team");
            team(h, b, "Frost", ChatFormatting.AQUA);
            h.assertTrue(sees(a, a2) && sees(a2, a), "teammates see each other");
            h.assertFalse(sees(a, b) || sees(b, a), "another team is hidden, both ways");
            h.assertFalse(sees(a, loner) || sees(loner, a), "a player in no team is hidden, both ways");
            h.assertFalse(sees(loner, b), "a player in no team sees nobody");
            h.assertTrue(sees(a, a), "a player is never hidden from themself");
            // a team change counts at once
            h.assertTrue(Teams.leave(a2).ok(), "a2 leaves");
            h.assertFalse(sees(a, a2) || sees(a2, a), "a former teammate is hidden at once");
            h.assertTrue(Teams.invite(b, a2).ok() && Teams.accept(a2).ok(), "a2 joins b's team");
            h.assertTrue(sees(b, a2) && !sees(a, a2), "the new team sees them, the old one does not");
        } finally {
            disband(a, b);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void team_map_shows_allies_only_while_their_team_shares_coordinates(GameTestHelper h) {
        MinecraftServer server = h.getLevel().getServer();
        ServerPlayer a = survivor(h), b = survivor(h), b2 = survivor(h), c = survivor(h);
        try {
            team(h, a, "Ash", ChatFormatting.RED);
            Team tb = team(h, b, "Birch", ChatFormatting.AQUA);
            h.assertTrue(Teams.invite(b, b2).ok() && Teams.accept(b2).ok(), "b2 joins Birch");
            team(h, c, "Cedar", ChatFormatting.GREEN);
            h.assertTrue(Alliances.create(a, name("Pact")).ok(), "Ash makes an alliance");
            h.assertTrue(Alliances.invite(a, tb.id, b).ok() && Alliances.accept(b).ok(), "Birch joins it");
            h.assertTrue(Alliances.allied(server, a.getUUID(), b2.getUUID()), "a and b2 are allies");
            h.assertFalse(sees(a, b) || sees(a, b2) || sees(b, a), "allies whose team does not share its coordinates are hidden");
            h.assertTrue(Alliances.setShare(b, true).ok(), "Birch shares its coordinates");
            h.assertTrue(sees(a, b) && sees(a, b2), "Ash sees Birch's players");
            h.assertFalse(sees(b, a), "Birch still does not see Ash, which does not share");
            h.assertFalse(sees(a, c) || sees(c, b), "a team outside the alliance stays hidden");
            h.assertTrue(Alliances.setShare(b, false).ok(), "Birch stops sharing");
            h.assertFalse(sees(a, b), "hidden again at once");
            h.assertTrue(Alliances.setShare(b, true).ok() && Alliances.leave(b).ok(), "Birch shares, then leaves the alliance");
            h.assertFalse(sees(a, b), "a team that left the alliance is hidden");
        } finally {
            disband(a, b, c);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void team_map_lets_operators_see_everyone_unless_switched_off(GameTestHelper h) {
        MinecraftServer server = h.getLevel().getServer();
        ServerPlayer staff = survivor(h), mate = survivor(h), b = survivor(h), loner = survivor(h);
        boolean before = BSPConfig.TEAM_MAP_STAFF_SEE_ALL.get();
        try {
            team(h, staff, "Gust", ChatFormatting.WHITE);
            h.assertTrue(Teams.invite(staff, mate).ok() && Teams.accept(mate).ok(), "mate joins the operator's team");
            team(h, b, "Gale", ChatFormatting.BLUE);
            h.assertTrue(TeamMap.mayShow(server, staff.getUUID(), b.getUUID(), true, false), "an operator sees a team they are not in");
            h.assertTrue(TeamMap.mayShow(server, staff.getUUID(), loner.getUUID(), true, false), "and a player in no team");
            h.assertTrue(TeamMap.roster(server, staff.getUUID(), true).seeAll(), "the operator's roster says they see everyone");
            h.assertFalse(TeamMap.mayShow(server, b.getUUID(), staff.getUUID(), false, false), "being seen by staff does not make staff visible");
            BSPConfig.TEAM_MAP_STAFF_SEE_ALL.set(false);
            h.assertFalse(TeamMap.mayShow(server, staff.getUUID(), b.getUUID(), true, false), "switch off: an operator no longer sees another team");
            h.assertTrue(TeamMap.mayShow(server, staff.getUUID(), mate.getUUID(), true, false), "switch off: an operator still sees their own team");
            h.assertFalse(TeamMap.roster(server, staff.getUUID(), true).seeAll(), "switch off: the roster no longer says everyone");
        } finally {
            BSPConfig.TEAM_MAP_STAFF_SEE_ALL.set(before);
            disband(staff, b);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void team_map_hides_operators_from_players_unless_switched_off(GameTestHelper h) {
        MinecraftServer server = h.getLevel().getServer();
        ServerPlayer a = survivor(h), op = survivor(h);
        boolean before = BSPConfig.TEAM_MAP_HIDE_OPS.get();
        server.getPlayerList().op(op.getGameProfile());
        try {
            h.assertTrue(TeamMap.isOp(server, op.getUUID()) && !TeamMap.isOp(server, a.getUUID()), "the operator list decides who is an operator");
            team(h, a, "Kiln", ChatFormatting.RED);
            h.assertTrue(Teams.invite(a, op).ok() && Teams.accept(op).ok(), "the operator joins a's team");
            h.assertFalse(TeamMap.mayShow(server, a.getUUID(), op.getUUID(), false), "a player does not see an operator, even a teammate");
            h.assertTrue(TeamMap.roster(server, a.getUUID(), false).players().isEmpty(), "nor does their roster list them");
            h.assertTrue(TeamMap.mayShow(server, op.getUUID(), a.getUUID(), true), "the operator still sees their team");
            BSPConfig.TEAM_MAP_HIDE_OPS.set(false);
            h.assertTrue(TeamMap.mayShow(server, a.getUUID(), op.getUUID(), false), "switch off: the operator shows to their team");
            h.assertTrue(TeamMap.roster(server, a.getUUID(), false).players().size() == 1, "switch off: and is on the roster");
        } finally {
            BSPConfig.TEAM_MAP_HIDE_OPS.set(before);
            server.getPlayerList().deop(op.getGameProfile());
            disband(a);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void team_map_shows_nobody_while_teams_are_switched_off(GameTestHelper h) {
        MinecraftServer server = h.getLevel().getServer();
        ServerPlayer a = survivor(h), a2 = survivor(h);
        boolean before = BSPConfig.TEAM_ENABLED.get();
        try {
            team(h, a, "Loam", ChatFormatting.GREEN);
            h.assertTrue(Teams.invite(a, a2).ok() && Teams.accept(a2).ok(), "a2 joins");
            h.assertTrue(sees(a, a2), "teams on: teammates see each other");
            BSPConfig.TEAM_ENABLED.set(false);
            h.assertFalse(sees(a, a2) || sees(a2, a), "teams off: nobody has a teammate, so nobody shows");
            TeamMap.Roster r = TeamMap.roster(server, a.getUUID(), false);
            h.assertTrue(r.on() && r.players().isEmpty(), "teams off: Team Map stays on with an empty roster");
            h.assertTrue(TeamMap.mayShow(server, a.getUUID(), a2.getUUID(), true, false), "teams off: operators still see everyone");
        } finally {
            BSPConfig.TEAM_ENABLED.set(before);
            disband(a);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public void team_map_counts_no_sky_above_as_under_cover(GameTestHelper h) {
        h.setBlock(new net.minecraft.core.BlockPos(1, 4, 1), net.minecraft.world.level.block.Blocks.STONE);
        net.minecraft.world.phys.Vec3 roofed = h.absoluteVec(new net.minecraft.world.phys.Vec3(1.5, 2.6, 1.5));
        // the open sky: high above the test area (round the test, other tests' builds and the test frame may stand overhead)
        net.minecraft.world.phys.Vec3 below = h.absoluteVec(new net.minecraft.world.phys.Vec3(3.5, 2.6, 3.5));
        net.minecraft.world.phys.Vec3 open = new net.minecraft.world.phys.Vec3(below.x, h.getLevel().getMaxBuildHeight() - 2, below.z);
        net.minecraft.server.level.ServerLevel nether = h.getLevel().getServer().getLevel(net.minecraft.world.level.Level.NETHER);
        h.assertTrue(nether == null || !TeamMap.underground(nether, new net.minecraft.world.phys.Vec3(0.5, 40, 0.5)), "never under cover in a world without a sky");
        h.assertFalse(TeamMap.underground(h.getLevel().getServer(), survivor(h).getUUID()), "a player not online here is never under cover");
        // the sky light under the new roof settles over a few ticks
        h.succeedWhen(() -> {
            h.assertTrue(TeamMap.underground(h.getLevel(), roofed), "under the stone: under cover");
            h.assertFalse(TeamMap.underground(h.getLevel(), open), "under the open sky: not under cover");
        });
    }

    @GameTest(template = EMPTY)
    public void team_map_roster_lists_the_team_and_sharing_allies_in_their_colours(GameTestHelper h) {
        MinecraftServer server = h.getLevel().getServer();
        ServerPlayer a = survivor(h), a2 = survivor(h), b = survivor(h), loner = survivor(h);
        boolean enabledBefore = BSPConfig.TEAM_MAP_ENABLED.get();
        try {
            Team ta = team(h, a, "Iron", ChatFormatting.GOLD);
            h.assertTrue(Teams.invite(a, a2).ok() && Teams.accept(a2).ok(), "a2 joins Iron");
            Team tb = team(h, b, "Jade", ChatFormatting.AQUA);
            TeamMap.Roster r = TeamMap.roster(server, a.getUUID(), false);
            h.assertTrue(r.on() && !r.seeAll(), "on, and a player does not see everyone");
            h.assertTrue(r.players().equals(java.util.List.of(new TeamMap.Entry(a2.getUUID(), false, 0xFFAA00, ta.name, false))), "only a2, in gold, not a themself: " + r);
            h.assertTrue(TeamMap.roster(server, loner.getUUID(), false).players().isEmpty(), "a player in no team has nobody");
            h.assertTrue(TeamMap.roster(server, loner.getUUID(), true).seeAll(), "an operator sees everyone");
            h.assertTrue(Alliances.create(a, name("Pact")).ok() && Alliances.invite(a, tb.id, b).ok() && Alliances.accept(b).ok(), "Iron and Jade ally");
            h.assertTrue(TeamMap.roster(server, a.getUUID(), false).players().size() == 1, "Jade does not share: not listed");
            h.assertTrue(Alliances.setShare(b, true).ok(), "Jade shares");
            h.assertTrue(TeamMap.roster(server, a.getUUID(), false).players().contains(new TeamMap.Entry(b.getUUID(), true, 0x55FFFF, tb.name, false)), "b listed as an ally, in aqua");
            h.assertTrue(TeamMap.roster(server, b.getUUID(), false).players().stream().noneMatch(TeamMap.Entry::ally), "Iron does not share: Jade's map lists no ally");
            // the packet carries it unchanged
            TeamMap.Roster full = TeamMap.roster(server, a.getUUID(), false);
            net.minecraft.network.FriendlyByteBuf buf = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
            com.mrgregles.bsp_core.network.TeamMapRosterPacket.encode(new com.mrgregles.bsp_core.network.TeamMapRosterPacket(full), buf);
            h.assertTrue(com.mrgregles.bsp_core.network.TeamMapRosterPacket.decode(buf).roster().equals(full), "encode and decode agree");
            // sent when it changes, once; also when Team Map is switched off
            h.assertTrue(com.mrgregles.bsp_core.team.TeamMapRoster.refresh(a2), "first: sent");
            h.assertFalse(com.mrgregles.bsp_core.team.TeamMapRoster.refresh(a2), "unchanged: not sent again");
            h.assertTrue(Teams.leave(a2).ok(), "a2 leaves Iron");
            h.assertTrue(com.mrgregles.bsp_core.team.TeamMapRoster.refresh(a2), "changed: sent");
            h.assertTrue(com.mrgregles.bsp_core.team.TeamMapRoster.sent(a2.getUUID()).players().isEmpty(), "a2's map now lists nobody");
            BSPConfig.TEAM_MAP_ENABLED.set(false);
            h.assertTrue(com.mrgregles.bsp_core.team.TeamMapRoster.refresh(a2), "Team Map switched off: sent");
            h.assertTrue(TeamMap.Roster.OFF.equals(com.mrgregles.bsp_core.team.TeamMapRoster.sent(a2.getUUID())), "and it says off");
        } finally {
            BSPConfig.TEAM_MAP_ENABLED.set(enabledBefore);
            disband(a, b);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void team_map_art_draws_the_face_ring_dashes_and_underground(GameTestHelper h) {
        int[] face = new int[64];
        java.util.Arrays.fill(face, 0xFFE0AC7E);
        face[4 * 8 + 2] = 0xFF3B6FD6; // an eye
        int C = TeamMapArt.C;
        int[] team = TeamMapArt.body(face, 0xFFAA00, false, false), ally = TeamMapArt.body(face, 0x55FFFF, true, false);
        int[] under = TeamMapArt.body(face, 0xFFAA00, false, true);
        h.assertTrue(team.length == TeamMapArt.W * TeamMapArt.H, "the body's size");
        h.assertTrue(team[C * TeamMapArt.W + C] == 0xFFE0AC7E, "the face fills the middle");
        h.assertTrue(team[(C - 12 + 4 * 3 + 1) * TeamMapArt.W + (C - 12 + 2 * 3 + 1)] == 0xFF3B6FD6, "three pixels to one: the eye where it belongs");
        h.assertTrue(team[(C - 12) * TeamMapArt.W + (C - 12)] != 0xFFE0AC7E && team[(C - 12) * TeamMapArt.W + (C - 12)] != 0, "the face's corner is clipped by the circle (the edge is drawn there)");
        h.assertTrue(team.length == TeamMapArt.W * TeamMapArt.W, "square, so it turns in place");
        int ringTop = (C - 15) * TeamMapArt.W + C; // straight above the centre, inside the ring
        h.assertTrue(team[ringTop] == 0xFFFFAA00, "a teammate's ring in the team's colour");
        int on = 0, off = 0;
        for (int deg = 0; deg < 360; deg += 3) {
            double a = Math.toRadians(deg);
            int x = (int) Math.floor(C + 14.5 * Math.cos(a)), y = (int) Math.floor(C + 14.5 * Math.sin(a));
            int p = ally[y * TeamMapArt.W + x];
            if (p == 0xFF55FFFF) {
                on++;
            } else if (p == 0) {
                off++;
            }
        }
        h.assertTrue(on > 40 && off > 20, "an ally's ring is dashed in their colour (" + on + " on, " + off + " off)");
        int g = under[C * TeamMapArt.W + C];
        h.assertTrue((g >> 16 & 0xFF) == (g >> 8 & 0xFF) && (g >> 8 & 0xFF) == (g & 0xFF) && g != 0xFFE0AC7E, "underground: the face is grey");
        h.assertTrue(under[(C + 22) * TeamMapArt.W + C] != 0 && team[(C + 22) * TeamMapArt.W + C] == 0, "underground: a down-arrow under the ring, only then");
        int[] notch = TeamMapArt.notch();
        h.assertTrue(notch[(C - 19) * TeamMapArt.W + C] == 0xFFFFFFFF && notch[C * TeamMapArt.W + C] == 0, "the notch sits above the ring, white for tinting");
        int[] black = TeamMapArt.body(face, 0x000000, false, false);
        h.assertTrue(black[(C - 17) * TeamMapArt.W + C] == 0xFFDADADA && TeamMapArt.readable(0x000000) != 0 && TeamMapArt.readable(0xFFAA00) == 0xFFAA00,
                "a black team gets a light outline and a lifted notch and name; gold stays gold");
        int[] skin = new int[64 * 64]; // transparent everywhere, like a real skin's empty hat layer
        for (int y = 8; y < 16; y++) {
            for (int x = 8; x < 16; x++) {
                skin[y * 64 + x] = 0xFF112233; // the base face
            }
        }
        skin[(8 + 2) * 64 + 40 + 3] = 0xFFFF0000; // one hat pixel over face pixel (3, 2)
        int[] read = TeamMapArt.face((x, y) -> skin[y * 64 + x], 1);
        h.assertTrue(read[2 * 8 + 3] == 0xFFFF0000 && read[0] == 0xFF112233 && read[63] == 0xFF112233, "the face is read from the skin, the hat on top only where it is drawn");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void team_map_against_the_real_journeymap(GameTestHelper h) throws ReflectiveOperationException, java.io.IOException {
        if (net.minecraftforge.fml.ModList.get().isLoaded("journeymap")) {
            TeamMapJourneyMapChecks.run(h); // with -PwithJourneyMap
        } else {
            h.assertFalse(Boolean.getBoolean("bsp_core.withJourneyMap"), "-PwithJourneyMap was given but JourneyMap did not load");
            com.mrgregles.bsp_core.BSPCore.LOGGER.info("GameTest team_map_against_the_real_journeymap: skipped, JourneyMap not loaded (run with -PwithJourneyMap)");
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void team_map_off_leaves_the_map_to_journeymap(GameTestHelper h) {
        ServerPlayer a = survivor(h), b = survivor(h);
        boolean before = BSPConfig.TEAM_MAP_ENABLED.get();
        try {
            team(h, a, "Hollow", ChatFormatting.DARK_GREEN);
            h.assertFalse(sees(a, b), "on: a player outside the team is hidden");
            BSPConfig.TEAM_MAP_ENABLED.set(false);
            h.assertTrue(sees(a, b) && sees(b, a), "off: everyone may be shown, by JourneyMap's own settings");
            h.assertFalse(TeamMap.setsJourneyMapOptions(), "off: BSP-Core puts JourneyMap's options back instead of setting them");
            h.assertTrue(TeamMap.roster(h.getLevel().getServer(), a.getUUID(), false).equals(TeamMap.Roster.OFF), "off: the roster says so, and the client draws JourneyMap's way");
        } finally {
            BSPConfig.TEAM_MAP_ENABLED.set(before);
            disband(a);
        }
        h.succeed();
    }
}
