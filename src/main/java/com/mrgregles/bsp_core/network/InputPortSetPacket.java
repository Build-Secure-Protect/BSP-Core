package com.mrgregles.bsp_core.network;

import com.mrgregles.bsp_core.relocation.machine.InputPortBlock;
import com.mrgregles.bsp_core.relocation.machine.InputPortBlockEntity;
import com.mrgregles.bsp_core.relocation.machine.UpgradeBayBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Client → server: what the Relocation Input Port at {@code pos} is to take ({@link InputPortBlock.Type} by its place), or 0 to only
 * ask what it shows. Who may, and from how near, is checked again here; the view goes back.
 */
public record InputPortSetPacket(BlockPos pos, int type) {
    public static void encode(InputPortSetPacket msg, FriendlyByteBuf buf) {
        buf.writeBlockPos(msg.pos);
        buf.writeVarInt(msg.type);
    }

    public static InputPortSetPacket decode(FriendlyByteBuf buf) {
        return new InputPortSetPacket(buf.readBlockPos(), buf.readVarInt());
    }

    /** Does what {@code player} asked of the port; whether they may ask at all. */
    public static boolean apply(ServerPlayer player, BlockPos pos, int type) {
        if (!player.level().isLoaded(pos) || player.distanceToSqr(pos.getCenter()) > 8 * 8
                || !(player.level().getBlockEntity(pos) instanceof InputPortBlockEntity port) || !UpgradeBayBlock.may(player, port)) {
            return false;
        }
        InputPortBlock.Type[] all = InputPortBlock.Type.values();
        if (type > 0 && type < all.length) {
            port.set(player, all[type]);
        }
        return true;
    }

    public static void handle(InputPortSetPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer player = ctx.get().getSender();
        if (player != null && apply(player, msg.pos, msg.type) && player.level().getBlockEntity(msg.pos) instanceof InputPortBlockEntity port) {
            BSPNetwork.sendTo(player, new InputPortViewPacket(msg.pos, port.view(false)));
        }
        ctx.get().setPacketHandled(true);
    }
}
