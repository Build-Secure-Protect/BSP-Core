package com.mrgregles.bsp_core.gametest;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.network.BSPNetwork;
import com.mrgregles.bsp_core.network.TeamActionPacket;
import com.mrgregles.bsp_core.network.TeamNoticePacket;
import com.mrgregles.bsp_core.team.TeamActions;
import com.mrgregles.bsp_core.team.TeamChat;
import com.mrgregles.bsp_core.team.Teams;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.ChatFormatting;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.game.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.network.NetworkDirection;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * GameTests for team notes: what the Team screen's keys answer, and news about the team, reach the player as a
 * {@link TeamNoticePacket} (shown in the Team screen while it is open, as chat otherwise), never as a plain chat line that the open
 * screen would hide. Reads what the mock player's connection was really sent.
 */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class TeamNoteGameTests {
    private static final String EMPTY = "empty";

    private static String name(String prefix) {
        String n = prefix + " " + Long.toString(System.nanoTime() % 1_000_000_000L, 36);
        return n.substring(0, Math.min(16, n.length()));
    }

    /** Everything sent to the player since the last call. */
    private static List<Object> sent(ServerPlayer p) {
        EmbeddedChannel ch = (EmbeddedChannel) p.connection.connection.channel();
        List<Object> out = new ArrayList<>();
        for (Object o; (o = ch.readOutbound()) != null; ) {
            out.add(o);
        }
        return out;
    }

    private static boolean hasKey(Component c, String key) {
        if (c.getContents() instanceof TranslatableContents t && t.getKey().equals(key)) {
            return true;
        }
        return c.getSiblings().stream().anyMatch(s -> hasKey(s, key));
    }

    /** The first byte BSP-Core's channel puts before a {@link TeamNoticePacket}: its index. */
    private static int noticeIndex() {
        var probe = (ClientboundCustomPayloadPacket) BSPNetwork.CHANNEL.toVanillaPacket(new TeamNoticePacket(Component.empty()), NetworkDirection.PLAY_TO_CLIENT);
        return probe.getData().readUnsignedByte();
    }

    /** The notes among {@code sent}. */
    private static List<Component> notes(List<Object> sent) {
        int index = noticeIndex();
        List<Component> out = new ArrayList<>();
        for (Object o : sent) {
            if (o instanceof ClientboundCustomPayloadPacket p && p.getName().equals(new ResourceLocation(BSPCore.MODID, "main"))) {
                var data = p.getData();
                if (data.readUnsignedByte() == index) {
                    out.add(TeamNoticePacket.decode(data).message());
                }
            }
        }
        return out;
    }

    private static boolean chatHas(List<Object> sent, String key) {
        return sent.stream().anyMatch(o -> o instanceof ClientboundSystemChatPacket c && hasKey(c.content(), key));
    }

    private static boolean noteHas(List<Object> sent, String key) {
        return notes(sent).stream().anyMatch(c -> hasKey(c, key));
    }

    @GameTest(template = EMPTY)
    public void team_screen_answers_and_team_news_come_as_notes_not_chat(GameTestHelper h) {
        ServerPlayer lead = MockPlayers.serverPlayer(h, GameType.SURVIVAL), joiner = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        try {
            h.assertTrue(Teams.create(lead, name("Notes"), ChatFormatting.AQUA).ok(), "the team is made");
            h.assertTrue(Teams.invite(lead, joiner).ok(), "the joiner is invited");
            List<Object> invite = sent(joiner);
            h.assertTrue(chatHas(invite, "message.bsp_core.team.invite_chat"), "the invite line with Accept and Decline stays a chat line");

            // the joiner presses ACCEPT on the Team screen: "You joined ..." must reach the screen, not only chat
            TeamActions.apply(joiner, TeamActionPacket.of(TeamActionPacket.Action.ACCEPT));
            List<Object> accepted = sent(joiner);
            h.assertTrue(Teams.teamOf(lead.server, joiner.getUUID()) != null, "the joiner is in the team");
            h.assertFalse(chatHas(accepted, "message.bsp_core.team.joined"), "the answer to ACCEPT is not a plain chat line");
            h.assertTrue(noteHas(accepted, "message.bsp_core.team.joined"), "the answer to ACCEPT is a note");

            // a refusal is a note too: the leader invites someone who is not online
            sent(lead);
            TeamActions.apply(lead, TeamActionPacket.target(TeamActionPacket.Action.INVITE, UUID.randomUUID()));
            List<Object> refused = sent(lead);
            h.assertFalse(chatHas(refused, "message.bsp_core.access.not_online"), "the refusal is not a plain chat line");
            h.assertTrue(noteHas(refused, "message.bsp_core.access.not_online"), "the refusal is a note");

            // the TEAM CHAT key's answer
            TeamChat.toggle(joiner);
            List<Object> toggled = sent(joiner);
            h.assertFalse(chatHas(toggled, "message.bsp_core.team.chat_on"), "TEAM CHAT's answer is not a plain chat line");
            h.assertTrue(noteHas(toggled, "message.bsp_core.team.chat_on"), "TEAM CHAT's answer is a note");
        } finally {
            if (Teams.teamOf(lead.server, lead.getUUID()) != null) {
                Teams.disband(lead);
            }
            if (Teams.teamOf(joiner.server, joiner.getUUID()) != null) {
                Teams.leave(joiner);
            }
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void the_leader_is_told_of_a_join_as_a_note_and_board_lines_stay_chat(GameTestHelper h) {
        ServerPlayer lead = MockPlayers.serverPlayer(h, GameType.SURVIVAL), joiner = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        java.util.Map<UUID, ServerPlayer> here = java.util.Map.of(lead.getUUID(), lead, joiner.getUUID(), joiner);
        Teams.useOnline((server, id) -> here.get(id)); // the mock players are not in the player list
        try {
            h.assertTrue(Teams.create(lead, name("Joins"), ChatFormatting.AQUA).ok(), "the team is made");
            h.assertTrue(Teams.invite(lead, joiner).ok(), "the joiner is invited");
            sent(lead);
            TeamActions.apply(joiner, TeamActionPacket.of(TeamActionPacket.Action.ACCEPT));
            List<Object> told = sent(lead);
            h.assertFalse(chatHas(told, "message.bsp_core.team.member_joined"), "the leader's 'joined the team' is not a plain chat line");
            h.assertTrue(noteHas(told, "message.bsp_core.team.member_joined"), "the leader's 'joined the team' is a note");

            // a line on the team's board is team chat: it stays a chat line
            sent(joiner);
            h.assertTrue(Teams.post(lead, "meet at the hub").ok(), "the line is posted");
            List<Object> board = sent(joiner);
            h.assertTrue(chatHas(board, "message.bsp_core.team.chat"), "the board line is a chat line");
            h.assertFalse(noteHas(board, "message.bsp_core.team.chat"), "the board line is not a note");

            // removing a member: the leader gets the answer, not also the team's news of it (one would hide the other)
            sent(lead);
            TeamActions.apply(lead, TeamActionPacket.target(TeamActionPacket.Action.KICK, joiner.getUUID()));
            List<Object> kicked = sent(lead);
            h.assertTrue(noteHas(kicked, "message.bsp_core.team.removed"), "the leader's answer is a note");
            h.assertFalse(noteHas(kicked, "message.bsp_core.team.member_kicked"), "the leader is not also sent the team's news");
            h.assertTrue(noteHas(sent(joiner), "message.bsp_core.team.kicked"), "the removed player is told, as a note");
        } finally {
            Teams.useOnline(null);
            if (Teams.teamOf(lead.server, lead.getUUID()) != null) {
                Teams.disband(lead);
            }
            if (Teams.teamOf(joiner.server, joiner.getUUID()) != null) {
                Teams.leave(joiner);
            }
        }
        h.succeed();
    }
}
