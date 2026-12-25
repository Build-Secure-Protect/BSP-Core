package com.mrgregles.bsp_core.network;

import com.mrgregles.bsp_core.chunk.ChunkLoading;
import com.mrgregles.bsp_core.projector.TotemProjectorBlockEntity;
import com.mrgregles.bsp_core.totem.ShatterTotemBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Client → server: the chunk picker of the totem or projector at {@code pos} wants fresh data, or a chunk in it was clicked. */
public record ChunkActionPacket(BlockPos pos, int action, int chunkX, int chunkZ) {
    public static final int VIEW = 0, TOGGLE = 1, RECEIVE = 2, SCAN = 3;

    public static void encode(ChunkActionPacket msg, FriendlyByteBuf buf) {
        buf.writeBlockPos(msg.pos);
        buf.writeVarInt(msg.action);
        buf.writeVarInt(msg.chunkX);
        buf.writeVarInt(msg.chunkZ);
    }

    public static ChunkActionPacket decode(FriendlyByteBuf buf) {
        return new ChunkActionPacket(buf.readBlockPos(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt());
    }

    public static void handle(ChunkActionPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer player = ctx.get().getSender();
        if (msg.action == SCAN) { // the network map opened with the scanner wants fresh figures
            if (player != null && com.mrgregles.bsp_core.plasma.PlasmaScannerItem.held(player) && player.level().isLoaded(msg.pos)
                    && player.distanceToSqr(msg.pos.getX() + 0.5, msg.pos.getY() + 0.5, msg.pos.getZ() + 0.5) <= 64) {
                com.mrgregles.bsp_core.plasma.PlasmaLines.scan(player, msg.pos, false);
            }
        } else if (player != null && player.level().isLoaded(msg.pos) && player.level().getBlockEntity(msg.pos) instanceof com.mrgregles.bsp_core.tank.TankPartBlockEntity) {
            // a tank's screen: open by a right-click, and near any part of the tank (a big tank's master corner can be far off)
            com.mrgregles.bsp_core.tank.TankStructure.refresh(player, msg.pos);
        } else if (player != null && player.distanceToSqr(msg.pos.getX() + 0.5, msg.pos.getY() + 0.5, msg.pos.getZ() + 0.5) <= 64 && player.level().isLoaded(msg.pos)) {
            BlockEntity be = player.level().getBlockEntity(msg.pos);
            if (be instanceof com.mrgregles.bsp_core.plasma.PlasmaInterfaceBlockEntity) {
                com.mrgregles.bsp_core.plasma.PlasmaInterfaceBlock.sendView(player, msg.pos, false);
            } else if (be instanceof ShatterTotemBlockEntity || be instanceof TotemProjectorBlockEntity) {
                if (msg.action == TOGGLE) {
                    ChunkLoading.toggle(player, msg.pos, msg.chunkX, msg.chunkZ);
                } else if (msg.action == RECEIVE) {
                    ChunkLoading.receive(player, msg.pos, msg.chunkX);
                } else {
                    ChunkLoading.sendView(player, msg.pos, false);
                }
            }
        }
        ctx.get().setPacketHandled(true);
    }
}
