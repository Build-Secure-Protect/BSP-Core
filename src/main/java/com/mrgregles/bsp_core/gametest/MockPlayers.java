package com.mrgregles.bsp_core.gametest;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.level.GameType;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Server players for tests, the way Region Guard makes them: the vanilla mock server player gets no channel and Forge's packet
 * listener touches the channel in its constructor, so the player is built on an in-memory netty channel instead. Packets sent to
 * the player go nowhere. The player is not in the server's player list.
 */
public final class MockPlayers {
    private static int counter;

    private MockPlayers() {}

    public static ServerPlayer serverPlayer(GameTestHelper h, GameType mode) {
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection); // registers and activates the handler, which gives the connection its channel
        ServerPlayer player = new ServerPlayer(h.getLevel().getServer(), h.getLevel(), new GameProfile(UUID.randomUUID(), "bsp_test_" + (++counter)));
        player.connection = new ServerGamePacketListenerImpl(h.getLevel().getServer(), connection, player);
        player.setGameMode(mode);
        return player;
    }

    /** A server player whose packets are kept in {@code sent}, in order: what their game would be told. */
    public static ServerPlayer recorded(GameTestHelper h, GameType mode, List<Packet<?>> sent) {
        Connection connection = new Connection(PacketFlow.SERVERBOUND) {
            @Override
            public void send(Packet<?> packet) {
                sent.add(packet);
            }

            @Override
            public void send(Packet<?> packet, @javax.annotation.Nullable PacketSendListener listener) {
                sent.add(packet);
            }
        };
        new EmbeddedChannel(connection);
        ServerPlayer player = new ServerPlayer(h.getLevel().getServer(), h.getLevel(), new GameProfile(UUID.randomUUID(), "bsp_test_" + (++counter)));
        player.connection = new ServerGamePacketListenerImpl(h.getLevel().getServer(), connection, player);
        player.setGameMode(mode);
        sent.clear();
        return player;
    }

    /** The places named in the chat lines with this key among {@code sent}: their last three arguments, as x, y and z. */
    public static List<BlockPos> places(List<Packet<?>> sent, String key) {
        List<BlockPos> out = new ArrayList<>();
        for (Packet<?> packet : List.copyOf(sent)) {
            if (packet instanceof ClientboundSystemChatPacket chat && chat.content().getContents() instanceof TranslatableContents line && line.getKey().equals(key)) {
                Object[] a = line.getArgs();
                out.add(new BlockPos((Integer) a[a.length - 3], (Integer) a[a.length - 2], (Integer) a[a.length - 1]));
            }
        }
        return out;
    }

    /** The entity a respawn would make for {@code dead}: a fresh player with the same profile (and so the same UUID), alive, empty, with the persisted data. */
    public static ServerPlayer respawned(GameTestHelper h, ServerPlayer dead) {
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        ServerPlayer player = new ServerPlayer(h.getLevel().getServer(), h.getLevel(), dead.getGameProfile());
        player.connection = new ServerGamePacketListenerImpl(h.getLevel().getServer(), connection, player);
        player.setGameMode(dead.gameMode.getGameModeForPlayer());
        // as Forge does on a respawn: the persisted part of the player's data passes to the new entity
        player.getPersistentData().put(net.minecraft.world.entity.player.Player.PERSISTED_NBT_TAG,
                dead.getPersistentData().getCompound(net.minecraft.world.entity.player.Player.PERSISTED_NBT_TAG).copy());
        return player;
    }
}
