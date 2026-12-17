package com.mrgregles.bsp_core.network;

import com.mrgregles.bsp_core.riftchest.RiftStore;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** Server → client: the team's Rift Chest log for the LOG view, newest last, each line's age in seconds (no clocks compared). */
public record RiftLogPacket(List<Line> lines) {
    public record Line(String who, ItemStack item, int count, int kind, long ageSeconds) {}

    public static RiftLogPacket of(List<RiftStore.LogLine> log, long nowMs) {
        List<Line> lines = new ArrayList<>();
        for (RiftStore.LogLine l : log) {
            lines.add(new Line(l.who(), l.item().copyWithCount(1), l.count(), l.kind().ordinal(), Math.max(0, (nowMs - l.ms()) / 1000)));
        }
        return new RiftLogPacket(lines);
    }

    public void encode(FriendlyByteBuf buf) {
        int n = Math.min(RiftStore.LOG_MAX, lines.size());
        buf.writeVarInt(n);
        for (Line l : lines.subList(lines.size() - n, lines.size())) {
            buf.writeUtf(BSPNetwork.cut(l.who(), 32), 32);
            buf.writeItem(l.item());
            buf.writeVarInt(l.count());
            buf.writeByte(l.kind());
            buf.writeVarLong(l.ageSeconds());
        }
    }

    public static RiftLogPacket decode(FriendlyByteBuf buf) {
        int n = Math.min(RiftStore.LOG_MAX, buf.readVarInt());
        List<Line> lines = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            lines.add(new Line(buf.readUtf(32), buf.readItem(), buf.readVarInt(), buf.readByte(), buf.readVarLong()));
        }
        return new RiftLogPacket(lines);
    }

    public static void handle(RiftLogPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.mrgregles.bsp_core.client.RiftChestScreen.receiveLog(msg.lines())));
        ctx.get().setPacketHandled(true);
    }
}
