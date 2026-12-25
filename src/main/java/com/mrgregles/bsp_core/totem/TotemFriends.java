package com.mrgregles.bsp_core.totem;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.data.TotemLedger;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * Who a placed totem's owner has let in, answered without loading the totem's chunk: from the block when it is loaded, else from the
 * totem ledger, which hears of every change. A totem that has not been loaded since the ledger began keeping friends is read from its
 * saved chunk on the disk, once; the chunk itself stays unloaded.
 */
public final class TotemFriends {
    /** Totems whose saved chunk could not be read, and when (ms) it may be tried again. Server thread only. */
    private static final Map<GlobalPos, Long> UNREADABLE = new HashMap<>();
    private static final long RETRY_MS = 60_000;

    private TotemFriends() {}

    /** The players of an access list who have any flag. */
    public static Set<UUID> listed(List<TotemAccess> access) {
        Set<UUID> out = new HashSet<>();
        for (TotemAccess a : access) {
            if (a.has(TotemAccess.ALL)) {
                out.add(a.id());
            }
        }
        return out;
    }

    /** The friends, with any flag, on the placed totem at {@code where}; empty when it has none. */
    public static Set<UUID> of(MinecraftServer server, GlobalPos where) {
        ServerLevel level = server.getLevel(where.dimension());
        if (level != null && level.isLoaded(where.pos()) && level.getBlockEntity(where.pos()) instanceof ShatterTotemBlockEntity be) {
            return listed(be.access());
        }
        TotemLedger ledger = TotemLedger.get(server);
        Set<UUID> kept = ledger.friendsAt(where);
        if (kept != null) {
            return kept;
        }
        long now = System.currentTimeMillis();
        if (level == null || UNREADABLE.getOrDefault(where, 0L) > now) {
            return Set.of();
        }
        try {
            // sees writes still queued for the disk; nothing is loaded or generated
            Set<UUID> read = saved(level.getChunkSource().chunkMap.read(new ChunkPos(where.pos())).get(10, TimeUnit.SECONDS), where.pos());
            UNREADABLE.remove(where);
            ledger.recordFriends(where, read);
            return read;
        } catch (Exception e) {
            UNREADABLE.put(where, now + RETRY_MS);
            BSPCore.LOGGER.warn("The friends of the totem at {} in {} could not be read from disk: {}", where.pos(), where.dimension().location(), e.toString());
            return Set.of();
        }
    }

    /** The friends of the totem at {@code pos} in a saved chunk. */
    private static Set<UUID> saved(Optional<CompoundTag> chunk, BlockPos pos) {
        if (chunk.isPresent()) {
            for (Tag raw : chunk.get().getList("block_entities", Tag.TAG_COMPOUND)) {
                CompoundTag be = (CompoundTag) raw;
                if (be.getInt("x") == pos.getX() && be.getInt("y") == pos.getY() && be.getInt("z") == pos.getZ()) {
                    return listed(TotemAccess.load(be));
                }
            }
        }
        return Set.of();
    }
}
