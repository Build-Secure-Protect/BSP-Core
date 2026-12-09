package com.mrgregles.bsp_core.network;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Server to client: what a Raid Kit Shop's screen shows (owner's pick 19A). The switched-on raid kits (id, name, description, icon,
 * items, price, coins) and packs, the player's waiting gear, their pieces in the bank and coins carried, the slots without a pack, and
 * a note (the last action's outcome, empty for none). {@code open} opens the screen; otherwise an open one is refreshed.
 */
public record RaidShopPacket(boolean open, BlockPos shop, List<CompoundTag> kits, List<CompoundTag> packs, CompoundTag gear, long pieces, long coins,
                             int baseSlots, boolean ok, Component note) {
    public static void encode(RaidShopPacket msg, FriendlyByteBuf buf) {
        buf.writeBoolean(msg.open);
        buf.writeBlockPos(msg.shop);
        buf.writeVarInt(msg.kits.size());
        msg.kits.forEach(buf::writeNbt);
        buf.writeVarInt(msg.packs.size());
        msg.packs.forEach(buf::writeNbt);
        buf.writeNbt(msg.gear);
        buf.writeVarLong(msg.pieces);
        buf.writeVarLong(msg.coins);
        buf.writeVarInt(msg.baseSlots);
        buf.writeBoolean(msg.ok);
        buf.writeComponent(msg.note);
    }

    public static RaidShopPacket decode(FriendlyByteBuf buf) {
        boolean open = buf.readBoolean();
        BlockPos pos = buf.readBlockPos();
        int n = Math.min(buf.readVarInt(), 256);
        List<CompoundTag> kits = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            kits.add(buf.readNbt());
        }
        int m = Math.min(buf.readVarInt(), 256);
        List<CompoundTag> packs = new ArrayList<>(m);
        for (int i = 0; i < m; i++) {
            packs.add(buf.readNbt());
        }
        CompoundTag gear = buf.readNbt();
        return new RaidShopPacket(open, pos, kits, packs, gear == null ? new CompoundTag() : gear, buf.readVarLong(), buf.readVarLong(), buf.readVarInt(),
                buf.readBoolean(), buf.readComponent());
    }

    public static void handle(RaidShopPacket msg, Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.mrgregles.bsp_core.client.RaidShopScreen.receive(msg));
        ctx.get().setPacketHandled(true);
    }
}
