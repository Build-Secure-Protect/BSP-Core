package com.mrgregles.bsp_core.network;

import com.mrgregles.bsp_core.riftchest.RiftStore;
import com.mrgregles.bsp_core.riftchest.RiftTank;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** Server → client: the team store's tanks for the Rift Chest screen's tank column: fluid, size, LOCK (and its fluid) and IN/OUT. */
public record RiftTanksPacket(List<Tank> tanks) {
    public record Tank(FluidStack fluid, int capacity, boolean locked, String lockedFluid, boolean out) {}

    public static RiftTanksPacket of(RiftStore store) {
        List<Tank> out = new ArrayList<>();
        for (RiftTank t : store.tanks) {
            ResourceLocation lf = t.lockedFluid() == null ? null : ForgeRegistries.FLUIDS.getKey(t.lockedFluid());
            out.add(new Tank(t.getFluid().copy(), t.getCapacity(), t.locked(), lf == null ? "" : lf.toString(), t.out()));
        }
        return new RiftTanksPacket(out);
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(Math.min(RiftStore.MAX_TANK_TIER, tanks.size()));
        for (Tank t : tanks.subList(0, Math.min(RiftStore.MAX_TANK_TIER, tanks.size()))) {
            buf.writeFluidStack(t.fluid());
            buf.writeVarInt(t.capacity());
            buf.writeBoolean(t.locked());
            buf.writeUtf(t.lockedFluid(), 128);
            buf.writeBoolean(t.out());
        }
    }

    public static RiftTanksPacket decode(FriendlyByteBuf buf) {
        int n = Math.min(RiftStore.MAX_TANK_TIER, buf.readVarInt());
        List<Tank> tanks = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            tanks.add(new Tank(buf.readFluidStack(), buf.readVarInt(), buf.readBoolean(), buf.readUtf(128), buf.readBoolean()));
        }
        return new RiftTanksPacket(tanks);
    }

    public static void handle(RiftTanksPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.mrgregles.bsp_core.client.RiftChestScreen.receiveTanks(msg.tanks())));
        ctx.get().setPacketHandled(true);
    }
}
