package com.mrgregles.bsp_core.gametest;

import com.mrgregles.bsp_core.team.Teams;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.ChatFormatting;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.level.GameType;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Helpers for the Base Teleporter tests of RL-A6d: a real team of mock players (disbanded after), a mock player whose sent packets
 * can be read back (the screen's view, a chat line), and made land round a test's place.
 */
final class RelocationTestTeams {
    private static int counter;

    private RelocationTestTeams() {}

    /** Makes {@code leader} a team's leader with {@code mates} in it. */
    static void team(GameTestHelper h, ServerPlayer leader, ServerPlayer... mates) {
        String n = "Reloc " + Long.toString(System.nanoTime() % 1_000_000_000L, 36);
        if (!Teams.create(leader, n.substring(0, Math.min(16, n.length())), ChatFormatting.BLUE).ok()) {
            throw new GameTestAssertException("a team is made");
        }
        for (ServerPlayer m : mates) {
            if (!(Teams.invite(leader, m).ok() && Teams.accept(m).ok())) {
                throw new GameTestAssertException("a mate joins");
            }
        }
    }

    /**
     * Makes the land round the test's place whole: two chunks past each side of the 24-block template. A landing check needs every
     * chunk its hold would load whole to be made land already (RL-16 S14, RL-A6d), and a test at the edge of the test grid would
     * otherwise find land never made beside it.
     */
    static void madeLand(GameTestHelper h) {
        net.minecraft.core.BlockPos o = h.absolutePos(net.minecraft.core.BlockPos.ZERO);
        for (int cx = (o.getX() - 32) >> 4; cx <= (o.getX() + 56) >> 4; cx++) {
            for (int cz = (o.getZ() - 32) >> 4; cz <= (o.getZ() + 56) >> 4; cz++) {
                h.getLevel().getChunk(cx, cz);
            }
        }
    }

    /**
     * The server's own list of online players (its {@code getPlayers()} is a read-only view): mock players put in it count as online for
     * code that walks the player list. Take them out again before the test ends.
     */
    @SuppressWarnings("unchecked")
    static List<ServerPlayer> online(net.minecraft.server.MinecraftServer server) {
        var view = server.getPlayerList().getPlayers();
        for (java.lang.reflect.Field f : net.minecraft.server.players.PlayerList.class.getDeclaredFields()) {
            if (f.getType() == List.class) {
                try {
                    f.setAccessible(true);
                    Object v = f.get(server.getPlayerList());
                    if (v instanceof java.util.ArrayList<?> l && l.equals(view)) {
                        return (List<ServerPlayer>) l;
                    }
                } catch (ReflectiveOperationException | RuntimeException e) {
                    throw new GameTestAssertException("the player list could not be read: " + e);
                }
            }
        }
        throw new GameTestAssertException("the server's player list was not found");
    }

    /** The owner the totem tests in {@link BspGameTests} give their totems; they leave them standing when they end. */
    private static final UUID TOTEM_TESTS = UUID.nameUUIDFromBytes("gametest".getBytes());

    /**
     * Takes away totems the totem tests of other batches left standing within 80 blocks of the test's place (RL-A6f): a landing check
     * counts every foreign totem within 48 blocks of a landing, and where a batch's tests stand moves as batches are added.
     */
    static void clearLeftoverTotems(GameTestHelper h) {
        clearLeftoverTotems(h, false);
    }

    /** {@code all}: whoever owns them, for a test alone in its batch (beside others a totem may be another test's own). */
    static void clearLeftoverTotems(GameTestHelper h, boolean all) {
        var server = h.getLevel().getServer();
        var ledger = com.mrgregles.bsp_core.data.TotemLedger.get(server);
        for (var t : com.mrgregles.bsp_core.api.BspTotems.placedNear(h.getLevel(), h.absolutePos(new net.minecraft.core.BlockPos(12, 2, 12)), 80)) {
            if (!all && !TOTEM_TESTS.equals(t.owner())) {
                continue;
            }
            if (h.getLevel().getBlockEntity(t.where().pos()) instanceof com.mrgregles.bsp_core.totem.ShatterTotemBlockEntity be) {
                UUID id = be.totemId();
                be.setOwner(null);
                h.getLevel().setBlock(t.where().pos(), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
                if (id != null) {
                    ledger.forget(id);
                }
            }
            ledger.recordRemoved(t.where());
        }
    }

    /**
     * RL-A9l: takes away the blocks where a test's base is to land (any block there refuses the landing), naming them in the log. {@code from} and {@code to} are the landing's corners, relative to the test.
     */
    static void clearLanding(GameTestHelper h, net.minecraft.core.BlockPos from, net.minecraft.core.BlockPos to, net.minecraft.core.BlockPos beacon) {
        // a barrier roof at the top of the test space (y 9), as in RelocationMoveGameTests: some test places lie under the world's ground,
        // and gravel above falls into a landing made clear (the "leftover" blocks were these)
        for (int x = from.getX() - 1; x <= to.getX() + 1; x++) {
            for (int z = from.getZ() - 1; z <= to.getZ() + 1; z++) {
                h.setBlock(new net.minecraft.core.BlockPos(x, 9, z), net.minecraft.world.level.block.Blocks.BARRIER);
            }
        }
        h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.FallingBlockEntity.class, new net.minecraft.world.phys.AABB(
                h.absolutePos(from.offset(-1, 0, -1)), h.absolutePos(new net.minecraft.core.BlockPos(to.getX() + 2, 9, to.getZ() + 2)))).forEach(net.minecraft.world.entity.Entity::discard);
        for (net.minecraft.core.BlockPos p : net.minecraft.core.BlockPos.betweenClosed(from, to)) {
            net.minecraft.core.BlockPos at = h.absolutePos(p);
            var state = h.getLevel().getBlockState(at);
            if (p.equals(beacon) || state.isAir()) {
                continue;
            }
            com.mrgregles.bsp_core.BSPCore.LOGGER.info("GameTest: a leftover {} stood in the landing of {} at {}: taken away", state.getBlock(),
                    h.absolutePos(net.minecraft.core.BlockPos.ZERO).toShortString(), p.toShortString());
            h.getLevel().removeBlockEntity(at);
            h.getLevel().setBlock(at, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2 | 16);
        }
    }

    /** A barrier roof over the whole test space (y 9), as in RelocationMoveGameTests: under the world's ground, gravel above falls into a place a test clears. */
    static void roof(GameTestHelper h) {
        for (int x = 0; x <= 23; x++) {
            for (int z = 0; z <= 23; z++) {
                h.setBlock(new net.minecraft.core.BlockPos(x, 9, z), net.minecraft.world.level.block.Blocks.BARRIER);
            }
        }
    }

    static void disband(ServerPlayer leader) {
        if (Teams.teamOf(leader.server, leader.getUUID()) != null) {
            Teams.disband(leader);
        }
    }

    /** A mock player (as {@link MockPlayers}) with the channel its packets are written to. */
    record Wired(ServerPlayer player, EmbeddedChannel channel) {
        /** The packets sent to the player since the last call. */
        List<Object> sent() {
            List<Object> out = new ArrayList<>();
            Object m;
            while ((m = channel.readOutbound()) != null) {
                out.add(m);
            }
            return out;
        }
    }

    static Wired wired(GameTestHelper h) {
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        EmbeddedChannel channel = new EmbeddedChannel(connection);
        ServerPlayer player = new ServerPlayer(h.getLevel().getServer(), h.getLevel(),
                new com.mojang.authlib.GameProfile(UUID.randomUUID(), "bsp_wired_" + (++counter)));
        player.connection = new ServerGamePacketListenerImpl(h.getLevel().getServer(), connection, player);
        player.setGameMode(GameType.SURVIVAL);
        return new Wired(player, channel);
    }

    /** Whether a packet is one of BSP-Core's own (a custom payload on its channel). */
    static boolean ours(Object packet) {
        return packet instanceof net.minecraft.network.protocol.game.ClientboundCustomPayloadPacket p
                && p.getIdentifier().getNamespace().equals(com.mrgregles.bsp_core.BSPCore.MODID);
    }

    /** Whether a packet is a chat or action-bar line with this translation key. */
    static boolean says(Object packet, String key) {
        return packet instanceof net.minecraft.network.protocol.game.ClientboundSystemChatPacket p
                && p.content().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t && t.getKey().equals(key);
    }
}
