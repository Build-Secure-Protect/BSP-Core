package com.mrgregles.bsp_core.relocation;

import com.mrgregles.bsp_core.BSPCore;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;

/**
 * Players' spawn points follow the bed or respawn anchor a move carried (Completion Plan RL-A3, gap G4). Players online are moved
 * with the base; a player who was away is moved when they next join, by the moves in the backups' journals (newest first), and only
 * when the journal lists them (their spawn point was in the base as it went: {@link SpawnLedger}, RL-A9i), their spawn point is no bed
 * or anchor any more and the place the move took it to is one.
 */
@Mod.EventBusSubscriber(modid = BSPCore.MODID)
public final class SpawnPoints {
    private static final int MAX_HOPS = 4;

    private SpawnPoints() {}

    static boolean spawnBlock(BlockState s) {
        return s.getBlock() instanceof BedBlock || s.getBlock() instanceof RespawnAnchorBlock;
    }

    /** Moves every online player's spawn point that went with {@code shift}; returns whose went, players away included (for the journal). */
    static java.util.List<String> moved(MinecraftServer server, Shift shift) {
        ServerLevel to = server.getLevel(shift.toDimension());
        java.util.List<String> who = SpawnLedger.get(server).follow(shift); // before the players': setting theirs notes them where they went
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            follow(p, shift, to);
        }
        return who;
    }

    /** Moves {@code p}'s spawn point by {@code shift} when the shift carried it and a bed or anchor stands where it went. */
    public static boolean follow(ServerPlayer p, Shift shift, @Nullable ServerLevel to) {
        BlockPos at = p.getRespawnPosition();
        if (at == null || to == null || !p.getRespawnDimension().equals(shift.from().dimension()) || !shift.covers(at)) {
            return false;
        }
        BlockPos there = shift.apply(at);
        if (!spawnBlock(to.getBlockState(there))) {
            return false;
        }
        p.setRespawnPosition(to.dimension(), there, p.getRespawnAngle(), p.isRespawnForced(), false);
        return true;
    }

    private static boolean lists(@Nullable java.util.List<String> who, ServerPlayer p) {
        return who != null && who.contains(p.getUUID().toString());
    }

    /** A joining player's spawn point, when it names a bed or anchor a move took away, follows the moves that took it. */
    public static boolean atLogin(ServerPlayer p) {
        MinecraftServer server = p.getServer();
        if (server == null) {
            return false;
        }
        boolean changed = false;
        java.util.List<RelocationJournal> journals = null;
        for (int hop = 0; hop < MAX_HOPS; hop++) {
            BlockPos at = p.getRespawnPosition();
            ServerLevel here = server.getLevel(p.getRespawnDimension());
            if (at == null || here == null || spawnBlock(here.getBlockState(at))) {
                return changed;
            }
            if (journals == null) {
                journals = Backups.list(server);
            }
            boolean moved = false;
            for (RelocationJournal j : journals) {
                Shift s = null;
                if (j.state == RelocationJournal.State.DONE && lists(j.spawns, p) && j.from().contains(p.getRespawnDimension(), at)) {
                    s = new Shift(j.from(), j.offset(), null, true, false, j.to().dimension());
                } else if (j.state == RelocationJournal.State.RESTORED && lists(j.spawnsBack, p) && j.to().contains(p.getRespawnDimension(), at)) {
                    s = new Shift(j.to(), BlockPos.ZERO.subtract(j.offset()), null, true, true, j.from().dimension());
                }
                if (s != null && follow(p, s, server.getLevel(s.toDimension()))) {
                    moved = changed = true;
                    break;
                }
            }
            if (!moved) {
                return changed;
            }
        }
        return changed;
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) {
            atLogin(p);
            SpawnLedger.note(p);
        }
    }
}
