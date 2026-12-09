package com.mrgregles.bsp_core.team;

import com.mrgregles.bsp_core.network.BSPNetwork;
import com.mrgregles.bsp_core.network.TeamNoticePacket;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.PacketDistributor;

/**
 * Notes about a player's team or alliance: the answer to a key on the Team screen and news such as a member joining, declining or
 * not answering. Sent as a {@link TeamNoticePacket}, so the player's game shows the note in the Team screen while that is open and as a
 * chat line otherwise. Team and alliance chat lines, and the invite line with its Accept and Decline, are not notes: they stay chat.
 */
public final class TeamNotes {
    private TeamNotes() {}

    public static void send(ServerPlayer player, Component message) {
        BSPNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new TeamNoticePacket(message));
    }
}
