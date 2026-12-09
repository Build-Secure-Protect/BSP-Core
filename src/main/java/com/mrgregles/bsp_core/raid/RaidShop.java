package com.mrgregles.bsp_core.raid;

import com.mrgregles.bsp_core.api.BspBank;
import com.mrgregles.bsp_core.api.BspCoins;
import com.mrgregles.bsp_core.network.BSPNetwork;
import com.mrgregles.bsp_core.network.RaidShopActionPacket;
import com.mrgregles.bsp_core.network.RaidShopPacket;
import com.mrgregles.bsp_core.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The server side of the Raid Kit Shop's screen: who has it open at which shop, what it shows, and its keys. A key works only for a
 * player still near the shop they opened. It only sells: signing up for a raid is the arena mod's.
 */
public final class RaidShop {
    private RaidShop() {}

    /** How far from the shop's block a player may be and still use its keys. */
    static final double REACH = 8;

    private record Viewer(BlockPos pos, ResourceKey<Level> level) {}

    private static final Map<UUID, Viewer> VIEWERS = new HashMap<>();

    /** Right-clicking a shop: the screen opens. */
    public static void open(ServerPlayer player, BlockPos shop) {
        VIEWERS.put(player.getUUID(), new Viewer(shop.immutable(), player.level().dimension()));
        send(player, true, null);
    }

    /** Whether the player has a shop screen open here and is still near its block. */
    static boolean near(ServerPlayer player) {
        Viewer v = VIEWERS.get(player.getUUID());
        if (v == null || player.level().dimension() != v.level || player.distanceToSqr(v.pos.getX() + 0.5, v.pos.getY() + 0.5, v.pos.getZ() + 0.5) > REACH * REACH) {
            return false;
        }
        return player.level().getBlockState(v.pos).is(ModBlocks.RAID_KIT_SHOP.get());
    }

    /** The last key each player pressed, for a short wait between keys. */
    private static final Map<UUID, Long> LAST = new HashMap<>();
    private static final long KEY_GAP_MS = 250;

    public static void act(ServerPlayer player, RaidShopActionPacket.Action action, String id) {
        if (action == RaidShopActionPacket.Action.CLOSE) {
            VIEWERS.remove(player.getUUID());
            LAST.remove(player.getUUID());
            return;
        }
        long now = System.currentTimeMillis();
        Long last = LAST.get(player.getUUID());
        if (last != null && now - last < KEY_GAP_MS) {
            return;
        }
        LAST.put(player.getUUID(), now);
        if (!near(player)) {
            VIEWERS.remove(player.getUUID());
            return;
        }
        switch (action) {
            case REFRESH -> send(player, false, null);
            case BUY_KIT -> RaidKits.buyKit(player, id, o -> send(player, false, o));
            case BUY_PACK -> RaidKits.buyPack(player, id, o -> send(player, false, o));
            case CANCEL_KIT -> send(player, false, RaidKits.cancelKit(player));
            case CANCEL_PACK -> send(player, false, RaidKits.cancelPack(player));
            default -> { }
        }
    }

    /** The player's open screen shows the latest (their gear changed, or the lists). */
    public static void refresh(ServerPlayer player) {
        if (VIEWERS.containsKey(player.getUUID()) && !player.hasDisconnected()) {
            send(player, false, null);
        }
    }

    /** The lists changed: every open screen and every shop's front. */
    static void listsChanged(MinecraftServer server) {
        for (UUID id : new ArrayList<>(VIEWERS.keySet())) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p == null) {
                VIEWERS.remove(id);
            } else {
                send(p, false, null);
            }
        }
        RaidShopBlockEntity.listsChanged(server);
    }

    public static void forget(UUID player) {
        VIEWERS.remove(player);
        LAST.remove(player);
    }

    private static void send(ServerPlayer player, boolean open, @Nullable RaidKits.Outcome outcome) {
        Viewer v = VIEWERS.get(player.getUUID());
        if (v == null) {
            return;
        }
        BSPNetwork.sendTo(player, packet(player, v.pos, open, outcome));
    }

    /** What the screen shows for the player. */
    public static RaidShopPacket packet(ServerPlayer player, BlockPos shop, boolean open, @Nullable RaidKits.Outcome outcome) {
        MinecraftServer server = player.server;
        List<CompoundTag> kits = new ArrayList<>(), packs = new ArrayList<>();
        if (RaidKits.enabled()) {
            int size = 0;
            for (RaidKit k : RaidKits.kits(server)) {
                if (k.enabled) {
                    CompoundTag t = k.save();
                    size += t.toString().length();
                    if (size > 600_000) {
                        break; // the screen's packet stays well under the game's limit
                    }
                    kits.add(t);
                }
            }
            for (RaidPack p : RaidKits.packs(server)) {
                if (p.enabled) {
                    packs.add(p.save());
                }
            }
        }
        RaidGear g = RaidKits.waiting(server, player.getUUID());
        CompoundTag gear = g == null ? new CompoundTag() : g.save();
        if (!RaidKits.ready(player.getUUID())) {
            gear.putBoolean("Loading", true);
        }
        Component note = outcome == null || outcome.message() == null ? Component.empty() : outcome.message();
        return new RaidShopPacket(open, shop, kits, packs, gear, BspBank.balance(server, player.getUUID()), BspCoins.worth(player), RaidKits.baseSlots(),
                outcome == null || outcome.ok(), note);
    }
}
