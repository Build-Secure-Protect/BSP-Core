package com.mrgregles.bsp_core.relocation;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Holds the chunks of some boxes, with one block around each (the wake reads the outside neighbours), for a move, a restore or a
 * landing check (RL-8).
 * Nothing is loaded here: the job waits until {@link #ready} says every chunk is in, so the server thread never stops to load or
 * make one. Server thread only.
 */
public final class ChunkHold {
    private static final TicketType<Integer> TICKET = TicketType.create("bsp_core_relocation", Comparator.<Integer>naturalOrder());
    private static int nextKey;

    private final ServerLevel level;
    /** Tickets are keyed per hold, so two jobs never drop each other's. */
    private final int key = nextKey++;
    private final List<ChunkPos> held = new ArrayList<>();

    public ChunkHold(ServerLevel level) {
        this.level = level;
    }

    public void add(Box box) {
        for (int cx = (box.min().getX() - 1) >> 4; cx <= (box.max().getX() + 1) >> 4; cx++) {
            for (int cz = (box.min().getZ() - 1) >> 4; cz <= (box.max().getZ() + 1) >> 4; cz++) {
                ChunkPos cp = new ChunkPos(cx, cz);
                level.getChunkSource().addRegionTicket(TICKET, cp, 1, key);
                held.add(cp);
            }
        }
    }

    public boolean ready() {
        for (ChunkPos cp : held) {
            // hasChunk only says the chunk is wanted at full status; getChunkNow answers once it is there
            if (level.getChunkSource().getChunkNow(cp.x, cp.z) == null) {
                return false;
            }
            // RL-A3 G17: a chunk's entities load after its blocks; read before they are in, the mobs and frames would be left behind
            if (!level.areEntitiesLoaded(cp.toLong())) {
                return false;
            }
            // RL-A9e (review A1.5): and ticking: a chunk's saved scheduled ticks join its tick queue only when it starts to tick, so a
            // place read before then would miss them (and a landing's would come after their clearing). shouldTickBlocksAt is not enough:
            // it goes by the chunk's ticket, a step before the chunk has started
            if (!level.getChunkSource().isPositionTicking(cp.toLong())) {
                return false;
            }
        }
        return true;
    }

    /** As {@link #ready}, for the chunks of {@code box} whoever holds them. */
    public static boolean ready(ServerLevel level, Box box) {
        ChunkHold h = new ChunkHold(level);
        for (int cx = box.minChunkX(); cx <= box.maxChunkX(); cx++) {
            for (int cz = box.minChunkZ(); cz <= box.maxChunkZ(); cz++) {
                h.held.add(new ChunkPos(cx, cz));
            }
        }
        return h.ready(); // no ticket was taken: nothing to let go
    }

    public void release() {
        for (ChunkPos cp : held) {
            level.getChunkSource().removeRegionTicket(TICKET, cp, 1, key);
        }
        held.clear();
    }
}
