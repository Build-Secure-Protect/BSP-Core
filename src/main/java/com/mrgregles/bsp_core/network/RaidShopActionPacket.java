package com.mrgregles.bsp_core.network;

import com.mrgregles.bsp_core.raid.RaidShop;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Client to server: a key of the Raid Kit Shop's screen. The server answers with a {@link RaidShopPacket}. */
public record RaidShopActionPacket(Action action, String id) {
    public enum Action { BUY_KIT, BUY_PACK, CANCEL_KIT, CANCEL_PACK, REFRESH, CLOSE }

    public static void encode(RaidShopActionPacket msg, FriendlyByteBuf buf) {
        buf.writeEnum(msg.action);
        buf.writeUtf(msg.id, 32);
    }

    public static RaidShopActionPacket decode(FriendlyByteBuf buf) {
        return new RaidShopActionPacket(buf.readEnum(Action.class), buf.readUtf(32));
    }

    public static void handle(RaidShopActionPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer player = ctx.get().getSender();
        ctx.get().setPacketHandled(true);
        if (player != null) {
            RaidShop.act(player, msg.action, msg.id);
        }
    }
}
