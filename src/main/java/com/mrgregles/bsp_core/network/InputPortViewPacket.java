package com.mrgregles.bsp_core.network;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Server → client: what the Relocation Input Port at {@code pos} shows ({@code InputPortBlockEntity.view}); opens its screen or refreshes it. */
public record InputPortViewPacket(BlockPos pos, CompoundTag data) {
    public static void encode(InputPortViewPacket msg, FriendlyByteBuf buf) {
        buf.writeBlockPos(msg.pos);
        buf.writeNbt(msg.data);
    }

    public static InputPortViewPacket decode(FriendlyByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        CompoundTag t = buf.readNbt();
        return new InputPortViewPacket(pos, t == null ? new CompoundTag() : t);
    }

    public static void handle(InputPortViewPacket msg, Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.mrgregles.bsp_core.client.InputPortScreen.receive(msg.pos, msg.data));
        ctx.get().setPacketHandled(true);
    }
}
