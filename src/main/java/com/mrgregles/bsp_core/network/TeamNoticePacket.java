package com.mrgregles.bsp_core.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Server → client: a note about the player's team or alliance (the answer to a Team screen key, or news such as a member joining).
 * The client shows it in the Team screen when that is open, otherwise as a chat line.
 */
public record TeamNoticePacket(Component message) {
    public void encode(FriendlyByteBuf buf) {
        buf.writeComponent(message);
    }

    public static TeamNoticePacket decode(FriendlyByteBuf buf) {
        return new TeamNoticePacket(buf.readComponent());
    }

    public static void handle(TeamNoticePacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.mrgregles.bsp_core.client.TeamScreen.note(msg.message())));
        ctx.get().setPacketHandled(true);
    }
}
