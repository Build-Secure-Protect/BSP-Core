package com.mrgregles.bsp_core.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import javax.annotation.Nullable;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Server → client: what a Coin Vault's Access tab shows beyond its list of names, to a player who has the vault open.
 *
 * @param team     the owner's team by name, "" when they are in none
 * @param letIn    whether that team may open the vault
 * @param mates    the team without the owner
 * @param online   who of the added players is online, on any server of the network
 * @param note     the answer to what this player just did, if any
 */
public record VaultAccessViewPacket(int menu, String team, boolean letIn, List<Mate> mates, Set<UUID> online, @Nullable Component note, boolean bad) {
    public record Mate(String name, boolean online) {}

    public static void encode(VaultAccessViewPacket msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.menu);
        buf.writeUtf(msg.team);
        buf.writeBoolean(msg.letIn);
        buf.writeCollection(msg.mates, (b, m) -> {
            b.writeUtf(m.name());
            b.writeBoolean(m.online());
        });
        buf.writeCollection(msg.online, FriendlyByteBuf::writeUUID);
        buf.writeNullable(msg.note, FriendlyByteBuf::writeComponent);
        buf.writeBoolean(msg.bad);
    }

    public static VaultAccessViewPacket decode(FriendlyByteBuf buf) {
        return new VaultAccessViewPacket(buf.readVarInt(), buf.readUtf(), buf.readBoolean(), buf.readList(b -> new Mate(b.readUtf(), b.readBoolean())),
                buf.readCollection(HashSet::new, FriendlyByteBuf::readUUID), buf.readNullable(FriendlyByteBuf::readComponent), buf.readBoolean());
    }

    public static void handle(VaultAccessViewPacket msg, Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.mrgregles.bsp_core.client.CoinVaultScreen.receive(msg));
        ctx.get().setPacketHandled(true);
    }
}
