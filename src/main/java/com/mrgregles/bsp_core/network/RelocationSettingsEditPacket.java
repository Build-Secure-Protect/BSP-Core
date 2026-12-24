package com.mrgregles.bsp_core.network;

import com.mrgregles.bsp_core.admin.Admins;
import com.mrgregles.bsp_core.relocation.RelocationSettings;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import javax.annotation.Nullable;
import java.util.function.Supplier;

/** Client → server: the BASE TELEPORTER page asks for its data ({@code values} null) or saves (RL-14b). The server checks the sender. */
public record RelocationSettingsEditPacket(@Nullable CompoundTag values) {
    public static void encode(RelocationSettingsEditPacket m, FriendlyByteBuf buf) {
        buf.writeBoolean(m.values != null);
        if (m.values != null) {
            buf.writeNbt(m.values);
        }
    }

    public static RelocationSettingsEditPacket decode(FriendlyByteBuf buf) {
        return new RelocationSettingsEditPacket(buf.readBoolean() ? buf.readNbt() : null);
    }

    public static void handle(RelocationSettingsEditPacket m, Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer player = ctx.get().getSender();
        ctx.get().enqueueWork(() -> {
            if (player != null) {
                RelocationSettings.act(player, m.values, Admins.isModerator(player), Admins.isAdmin(player));
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
