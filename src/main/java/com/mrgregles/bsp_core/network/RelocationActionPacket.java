package com.mrgregles.bsp_core.network;

import com.mrgregles.bsp_core.relocation.screen.CoreActions;
import com.mrgregles.bsp_core.relocation.screen.CoreView;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Client → server: an action on the core's screen (RL-11); the server checks who and where again, applies it and sends the view back. */
public record RelocationActionPacket(BlockPos pos, int action, int a, int b) {
    public static void encode(RelocationActionPacket msg, FriendlyByteBuf buf) {
        buf.writeBlockPos(msg.pos);
        buf.writeVarInt(msg.action);
        buf.writeVarInt(msg.a);
        buf.writeVarInt(msg.b);
    }

    public static RelocationActionPacket decode(FriendlyByteBuf buf) {
        return new RelocationActionPacket(buf.readBlockPos(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt());
    }

    public static void handle(RelocationActionPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer player = ctx.get().getSender();
        CoreActions.Action[] all = CoreActions.Action.values();
        if (player != null && msg.action >= 0 && msg.action < all.length && player.level().isLoaded(msg.pos) && CoreActions.may(player, msg.pos)) {
            CoreActions.apply(player, msg.pos, all[msg.action], msg.a, msg.b);
            BSPNetwork.sendTo(player, new RelocationViewPacket(msg.pos, CoreView.build((ServerLevel) player.level(), msg.pos)));
        }
        ctx.get().setPacketHandled(true);
    }
}
