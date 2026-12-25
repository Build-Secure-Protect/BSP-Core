package com.mrgregles.bsp_core.plasma;

import net.minecraft.core.BlockPos;

import java.util.HashMap;
import java.util.Map;

/**
 * What each network says about one block (a cable's flow, a receiver's feed), kept apart by the block that owns the network, so two
 * networks on the same run add up and one with nothing to give does not write over the other. Server side, in memory; a network that
 * has not spoken for {@link #FRESH} ticks no longer counts.
 */
public final class SourceSums {
    /** Networks speak once a second: two missed seconds and a bit. */
    public static final int FRESH = 45;

    private record Said(int value, long at) {
    }

    private final Map<BlockPos, Said> said = new HashMap<>();

    /** {@code source} says {@code value} now; 0 takes it out. */
    public void put(BlockPos source, int value, long now) {
        if (value <= 0) {
            said.remove(source);
        } else {
            said.put(source.immutable(), new Said(value, now));
        }
    }

    public void clear() {
        said.clear();
    }

    /** What all networks heard from lately say together. */
    public int sum(long now) {
        said.values().removeIf(s -> now - s.at > FRESH);
        long sum = 0;
        for (Said s : said.values()) {
            sum += s.value;
        }
        return (int) Math.min(Integer.MAX_VALUE, sum);
    }

    /** What was said in this very tick, by all networks. */
    public int saidAt(long now) {
        long sum = 0;
        for (Said s : said.values()) {
            sum += s.at == now ? s.value : 0;
        }
        return (int) Math.min(Integer.MAX_VALUE, sum);
    }

    /** The largest single figure heard lately, or 0. */
    public int largest(long now) {
        int best = 0;
        for (Said s : said.values()) {
            best = now - s.at > FRESH ? best : Math.max(best, s.value);
        }
        return best;
    }
}
