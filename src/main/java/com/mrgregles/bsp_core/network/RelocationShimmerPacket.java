package com.mrgregles.bsp_core.network;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Server → client: a Base Teleporter's charge started ({@code on}) or stopped (RL-12). Clients near it draw the rising motes over its
 * region until {@code end} (game time), thicker as the charge builds (round 2 pick: Rising Motes).
 */
public record RelocationShimmerPacket(String world, BlockPos core, String facing, CompoundTag region, long end, int total, boolean on) {
    public static void encode(RelocationShimmerPacket m, FriendlyByteBuf buf) {
        buf.writeUtf(m.world);
        buf.writeBlockPos(m.core);
        buf.writeUtf(m.facing);
        buf.writeNbt(m.region);
        buf.writeLong(m.end);
        buf.writeVarInt(m.total);
        buf.writeBoolean(m.on);
    }

    public static RelocationShimmerPacket decode(FriendlyByteBuf buf) {
        String w = buf.readUtf();
        BlockPos c = buf.readBlockPos();
        String f = buf.readUtf();
        CompoundTag r = buf.readNbt();
        return new RelocationShimmerPacket(w, c, f, r == null ? new CompoundTag() : r, buf.readLong(), buf.readVarInt(), buf.readBoolean());
    }

    public static void handle(RelocationShimmerPacket m, Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.mrgregles.bsp_core.client.RelocationShimmer.receive(m));
        ctx.get().setPacketHandled(true);
    }
}
