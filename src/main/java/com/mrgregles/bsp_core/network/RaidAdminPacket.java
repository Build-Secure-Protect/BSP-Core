package com.mrgregles.bsp_core.network;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Server to client: the KITS tab's RAID KITS and PACKS lists (every raid kit and pack, switched off ones included), how many players
 * have each waiting ({@code Waiting} in each tag), and the note of the last change (a key under {@code gui.bsp_core.raid.note.}).
 */
public record RaidAdminPacket(List<CompoundTag> kits, List<CompoundTag> packs, String note) {
    public static void encode(RaidAdminPacket msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.kits.size());
        msg.kits.forEach(buf::writeNbt);
        buf.writeVarInt(msg.packs.size());
        msg.packs.forEach(buf::writeNbt);
        buf.writeUtf(msg.note, 64);
    }

    public static RaidAdminPacket decode(FriendlyByteBuf buf) {
        int n = Math.min(buf.readVarInt(), 1024);
        List<CompoundTag> kits = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            kits.add(buf.readNbt());
        }
        int m = Math.min(buf.readVarInt(), 1024);
        List<CompoundTag> packs = new ArrayList<>(m);
        for (int i = 0; i < m; i++) {
            packs.add(buf.readNbt());
        }
        return new RaidAdminPacket(kits, packs, buf.readUtf(64));
    }

    public static void handle(RaidAdminPacket msg, Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.mrgregles.bsp_core.client.AdminScreen.receiveRaid(msg));
        ctx.get().setPacketHandled(true);
    }
}
