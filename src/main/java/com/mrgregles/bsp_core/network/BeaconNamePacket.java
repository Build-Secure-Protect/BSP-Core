package com.mrgregles.bsp_core.network;

import com.mrgregles.bsp_core.relocation.landing.LandingBeaconBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Client → server: a new name for the Landing Beacon at {@code pos}. Checked again here: who may rename it, and from how near (RL-8). */
public record BeaconNamePacket(BlockPos pos, String name) {
    public static void encode(BeaconNamePacket msg, FriendlyByteBuf buf) {
        buf.writeBlockPos(msg.pos);
        buf.writeUtf(BSPNetwork.cut(msg.name, BeaconNameOpenPacket.MAX), BeaconNameOpenPacket.MAX);
    }

    public static BeaconNamePacket decode(FriendlyByteBuf buf) {
        return new BeaconNamePacket(buf.readBlockPos(), buf.readUtf(BeaconNameOpenPacket.MAX));
    }

    public static void handle(BeaconNamePacket msg, Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer player = ctx.get().getSender();
        if (player != null && player.level().isLoaded(msg.pos) && player.level().getBlockEntity(msg.pos) instanceof LandingBeaconBlockEntity b) {
            b.rename(player, msg.name);
        }
        ctx.get().setPacketHandled(true);
    }
}
