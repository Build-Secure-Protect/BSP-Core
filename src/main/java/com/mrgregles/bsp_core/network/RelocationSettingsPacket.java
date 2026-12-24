package com.mrgregles.bsp_core.network;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Server → client: the BASE TELEPORTER page of the admin panel's SETTINGS (RL-14b): the settings, their defaults, whether the viewer may edit, and the last answer. */
public record RelocationSettingsPacket(CompoundTag values, CompoundTag defaults, boolean canEdit, String message, boolean ok) {
    public static void encode(RelocationSettingsPacket m, FriendlyByteBuf buf) {
        buf.writeNbt(m.values);
        buf.writeNbt(m.defaults);
        buf.writeBoolean(m.canEdit);
        buf.writeUtf(m.message, 256);
        buf.writeBoolean(m.ok);
    }

    public static RelocationSettingsPacket decode(FriendlyByteBuf buf) {
        CompoundTag v = buf.readNbt(), d = buf.readNbt();
        return new RelocationSettingsPacket(v == null ? new CompoundTag() : v, d == null ? new CompoundTag() : d, buf.readBoolean(), buf.readUtf(256), buf.readBoolean());
    }

    public static void handle(RelocationSettingsPacket m, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.mrgregles.bsp_core.client.AdminScreen.receiveRelocation(m)));
        ctx.get().setPacketHandled(true);
    }
}
