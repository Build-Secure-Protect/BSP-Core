package com.mrgregles.bsp_core.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Server → client: open the name screen of the Landing Beacon at {@code pos}, showing its name now (RL-8). */
public record BeaconNameOpenPacket(BlockPos pos, String name) {
    public static final int MAX = 32;

    public static void encode(BeaconNameOpenPacket msg, FriendlyByteBuf buf) {
        buf.writeBlockPos(msg.pos);
        buf.writeUtf(BSPNetwork.cut(msg.name, MAX), MAX);
    }

    public static BeaconNameOpenPacket decode(FriendlyByteBuf buf) {
        return new BeaconNameOpenPacket(buf.readBlockPos(), buf.readUtf(MAX));
    }

    public static void handle(BeaconNameOpenPacket msg, Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.mrgregles.bsp_core.client.BeaconNameScreen.open(msg.pos, msg.name));
        ctx.get().setPacketHandled(true);
    }
}
