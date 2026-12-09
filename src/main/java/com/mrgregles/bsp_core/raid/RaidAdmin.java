package com.mrgregles.bsp_core.raid;

import com.mrgregles.bsp_core.network.BSPNetwork;
import com.mrgregles.bsp_core.network.RaidAdminPacket;
import com.mrgregles.bsp_core.network.RaidEditPacket;
import com.mrgregles.bsp_core.storage.NetworkStorage;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The server side of the KITS tab's RAID KITS and PACKS lists: builds what they show and applies what they send. The admin check is
 * the packet handler's; {@link #apply} trusts its caller.
 */
public final class RaidAdmin {
    private RaidAdmin() {}

    /** Sends the lists with the waiting counts (the network's on a network, this server's otherwise); {@code note} is a key or "". */
    public static void send(ServerPlayer viewer, String note) {
        MinecraftServer server = viewer.server;
        if (NetworkStorage.enabled()) {
            NetworkStorage.raidWaitingCounts(counts -> BSPNetwork.sendTo(viewer, packet(server, counts == null ? RaidLedger.get(server).waitingCounts() : counts, note)));
        } else {
            BSPNetwork.sendTo(viewer, packet(server, RaidLedger.get(server).waitingCounts(), note));
        }
    }

    static RaidAdminPacket packet(MinecraftServer server, Map<String, Integer> counts, String note) {
        List<CompoundTag> kits = new ArrayList<>(), packs = new ArrayList<>();
        for (RaidKit k : RaidKits.kits(server)) {
            CompoundTag t = k.save();
            t.putInt("Missing", k.missing);
            t.putInt("Waiting", counts.getOrDefault(k.id, 0));
            kits.add(t);
        }
        for (RaidPack p : RaidKits.packs(server)) {
            CompoundTag t = p.save();
            t.putInt("Waiting", counts.getOrDefault("pack:" + p.id, 0));
            packs.add(t);
        }
        return new RaidAdminPacket(kits, packs, note);
    }

    /** Applies a change and answers with the note key to show; a refusal's words go to chat. */
    public static String apply(ServerPlayer admin, RaidEditPacket msg) {
        MinecraftServer server = admin.server;
        RaidKits.Outcome out;
        switch (msg.action()) {
            case REFRESH -> {
                return "";
            }
            case SAVE_KIT -> {
                if (msg.data() == null) {
                    return "bad";
                }
                out = RaidKits.saveKit(server, RaidKit.load(msg.data()), msg.isNew(), admin.getGameProfile().getName());
            }
            case DELETE_KIT -> out = RaidKits.deleteKit(server, msg.id(), msg.stamp(), admin.getGameProfile().getName());
            case SAVE_PACK -> {
                if (msg.data() == null) {
                    return "bad";
                }
                out = RaidKits.savePack(server, RaidPack.load(msg.data()), msg.isNew(), admin.getGameProfile().getName());
            }
            case DELETE_PACK -> out = RaidKits.deletePack(server, msg.id(), msg.stamp(), admin.getGameProfile().getName());
            default -> {
                return "";
            }
        }
        if (out.ok()) {
            return out.key();
        }
        if (out.message() != null) {
            admin.displayClientMessage(out.message(), false);
        }
        return out.key().equals("stale") || out.key().equals("id_taken") ? out.key() : "refused";
    }
}
