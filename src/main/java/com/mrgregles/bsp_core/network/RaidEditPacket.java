package com.mrgregles.bsp_core.network;

import com.mrgregles.bsp_core.admin.Admins;
import com.mrgregles.bsp_core.raid.RaidAdmin;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import javax.annotation.Nullable;
import java.util.function.Supplier;

/**
 * Client to server: a change from the KITS tab's RAID KITS or PACKS list. REFRESH is open to moderators; everything else needs a full
 * admin. A save names the stamp it was read at (its tag's {@code Edited}); the server answers with a {@link RaidAdminPacket}.
 */
public record RaidEditPacket(Action action, String id, @Nullable CompoundTag data, boolean isNew, long stamp) {
    public enum Action { REFRESH, SAVE_KIT, DELETE_KIT, SAVE_PACK, DELETE_PACK }

    public static RaidEditPacket refresh() {
        return new RaidEditPacket(Action.REFRESH, "", null, false, -1);
    }

    public static void encode(RaidEditPacket msg, FriendlyByteBuf buf) {
        buf.writeEnum(msg.action);
        buf.writeUtf(msg.id, 32);
        buf.writeBoolean(msg.data != null);
        if (msg.data != null) {
            buf.writeNbt(msg.data);
        }
        buf.writeBoolean(msg.isNew);
        buf.writeLong(msg.stamp);
    }

    public static RaidEditPacket decode(FriendlyByteBuf buf) {
        Action action = buf.readEnum(Action.class);
        String id = buf.readUtf(32);
        CompoundTag data = buf.readBoolean() ? buf.readNbt() : null;
        return new RaidEditPacket(action, id, data, buf.readBoolean(), buf.readLong());
    }

    public static void handle(RaidEditPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer player = ctx.get().getSender();
        ctx.get().setPacketHandled(true);
        if (player == null || !Admins.isModerator(player)) {
            return;
        }
        if (msg.action != Action.REFRESH && !Admins.isAdmin(player)) {
            RaidAdmin.send(player, "read_only");
            return;
        }
        RaidAdmin.send(player, RaidAdmin.apply(player, msg));
    }
}
