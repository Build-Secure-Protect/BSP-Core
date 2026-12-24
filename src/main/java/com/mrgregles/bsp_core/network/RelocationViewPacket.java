package com.mrgregles.bsp_core.network;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Server → client: what the Relocation Core at {@code pos} shows (RL-11, {@code CoreView}); opens its screen or refreshes it. */
public record RelocationViewPacket(BlockPos pos, CompoundTag data) {
    public static void encode(RelocationViewPacket msg, FriendlyByteBuf buf) {
        buf.writeBlockPos(msg.pos);
        buf.writeNbt(msg.data);
    }

    public static RelocationViewPacket decode(FriendlyByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        CompoundTag t = buf.readNbt();
        return new RelocationViewPacket(pos, t == null ? new CompoundTag() : t);
    }

    public static void handle(RelocationViewPacket msg, Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.mrgregles.bsp_core.client.RelocationCoreScreen.receive(msg.pos, msg.data));
        ctx.get().setPacketHandled(true);
    }
}
