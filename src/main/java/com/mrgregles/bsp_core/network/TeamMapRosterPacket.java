package com.mrgregles.bsp_core.network;

import com.mrgregles.bsp_core.team.TeamMap;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Server to client: Team Map's roster for the player (vault note "Team Map - Brief"): whether Team Map is on, whether they see
 * everyone, and who their map shows, with each team's colour and name. No positions: those come from JourneyMap, already limited
 * on the server. The client uses it to colour teammates and allies and to leave off players outside the roster that JourneyMap
 * takes from the client's own world when Expanded Radar is off.
 */
public record TeamMapRosterPacket(TeamMap.Roster roster) {
    /** Most players a roster carries (a team and its sharing allies are far fewer). */
    public static final int MAX = 1000;

    public static void encode(TeamMapRosterPacket m, FriendlyByteBuf buf) {
        TeamMap.Roster r = m.roster;
        buf.writeBoolean(r.on());
        buf.writeBoolean(r.seeAll());
        int n = Math.min(MAX, r.players().size());
        buf.writeVarInt(n);
        for (int i = 0; i < n; i++) {
            TeamMap.Entry e = r.players().get(i);
            buf.writeUUID(e.id());
            buf.writeBoolean(e.ally());
            buf.writeInt(e.colour());
            buf.writeUtf(BSPNetwork.cut(e.team(), 64));
            buf.writeBoolean(e.underground());
        }
    }

    public static TeamMapRosterPacket decode(FriendlyByteBuf buf) {
        boolean on = buf.readBoolean(), seeAll = buf.readBoolean();
        int n = Math.min(MAX, buf.readVarInt());
        List<TeamMap.Entry> players = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            players.add(new TeamMap.Entry(buf.readUUID(), buf.readBoolean(), buf.readInt(), buf.readUtf(64), buf.readBoolean()));
        }
        return new TeamMapRosterPacket(new TeamMap.Roster(on, seeAll, List.copyOf(players)));
    }

    public static void handle(TeamMapRosterPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.mrgregles.bsp_core.client.TeamMapClient.receive(msg.roster)));
        ctx.get().setPacketHandled(true);
    }
}
