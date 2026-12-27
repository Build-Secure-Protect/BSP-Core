package com.mrgregles.bsp_core.network;

import com.mrgregles.bsp_core.vault.CoinVaultMenu;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Client → server: add a player, by name, to the access list of the Coin Vault the sender has open, online or not. */
public record VaultAccessPacket(String name) {
    public static void encode(VaultAccessPacket msg, FriendlyByteBuf buf) {
        buf.writeUtf(msg.name, 16);
    }

    public static VaultAccessPacket decode(FriendlyByteBuf buf) {
        return new VaultAccessPacket(buf.readUtf(16));
    }

    public static void handle(VaultAccessPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer player = ctx.get().getSender();
        if (player != null && player.containerMenu instanceof CoinVaultMenu menu && !menu.locked() && menu.vault() != null && menu.vault().mayManage(player)) {
            menu.addByName(player, msg.name);
        }
        ctx.get().setPacketHandled(true);
    }
}
