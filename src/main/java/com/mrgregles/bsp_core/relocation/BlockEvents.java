package com.mrgregles.bsp_core.relocation;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockEventData;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Predicate;

/**
 * Block events waiting in a world's queue (a piston told to push, a note block to play, a bell to ring) for blocks in a moved box
 * (Completion Plan RL-A3, gap G9): taken out of the queue as the box is read and queued again at the landing when the move lets go.
 */
public final class BlockEvents {
    private static final java.lang.reflect.Field QUEUE = find();

    private BlockEvents() {}

    @javax.annotation.Nullable
    private static java.lang.reflect.Field find() {
        try {
            return ObfuscationReflectionHelper.findField(ServerLevel.class, "f_8556_");
        } catch (RuntimeException e) {
            com.mrgregles.bsp_core.BSPCore.LOGGER.warn("BSP-Core relocation: the block event queue is not found; queued events stay where they are: {}", e.toString());
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    @javax.annotation.Nullable
    static Collection<BlockEventData> queue(ServerLevel level) {
        try {
            return QUEUE == null ? null : (Collection<BlockEventData>) QUEUE.get(level);
        } catch (IllegalAccessException e) {
            return null;
        }
    }

    /** Takes the events queued for positions in {@code box} that {@code goes} out of {@code level}'s queue. */
    static List<BlockEventData> take(ServerLevel level, Box box, Predicate<BlockPos> goes) {
        List<BlockEventData> out = new ArrayList<>();
        Collection<BlockEventData> q = queue(level);
        if (q == null) {
            return out;
        }
        q.removeIf(e -> {
            if (box.contains(e.pos()) && goes.test(e.pos())) {
                out.add(e);
                return true;
            }
            return false;
        });
        return out;
    }

    /** RL-A7c: the events queued for positions in {@code box} that {@code goes}, left in the queue. */
    public static List<BlockEventData> peek(ServerLevel level, Box box, Predicate<BlockPos> goes) {
        List<BlockEventData> out = new ArrayList<>();
        Collection<BlockEventData> q = queue(level);
        if (q != null) {
            for (BlockEventData e : q) {
                if (box.contains(e.pos()) && goes.test(e.pos())) {
                    out.add(e);
                }
            }
        }
        return out;
    }

    /** RL-A7c: the events as a journal keeps them. */
    static List<RelocationJournal.QueuedEvent> encode(List<BlockEventData> events) {
        List<RelocationJournal.QueuedEvent> out = new ArrayList<>();
        for (BlockEventData e : events) {
            RelocationJournal.QueuedEvent q = new RelocationJournal.QueuedEvent();
            q.at = RelocationJournal.xyz(e.pos());
            q.block = String.valueOf(net.minecraftforge.registries.ForgeRegistries.BLOCKS.getKey(e.block()));
            q.a = e.paramA();
            q.b = e.paramB();
            out.add(q);
        }
        return out;
    }

    /** RL-A7c: queues again in {@code level} the events a journal kept (any whose block is no longer known is dropped). */
    static void putBack(ServerLevel level, List<RelocationJournal.QueuedEvent> events) {
        for (RelocationJournal.QueuedEvent q : events) {
            net.minecraft.world.level.block.Block block = q.at == null || q.at.length != 3 ? null
                    : net.minecraftforge.registries.ForgeRegistries.BLOCKS.getValue(net.minecraft.resources.ResourceLocation.tryParse(q.block));
            if (block != null) {
                level.blockEvent(new BlockPos(q.at[0], q.at[1], q.at[2]), block, q.a, q.b);
            }
        }
    }

    /** Queues {@code events} again in {@code level}, each moved by {@code offset}. */
    static void put(ServerLevel level, List<BlockEventData> events, BlockPos offset) {
        for (BlockEventData e : events) {
            level.blockEvent(e.pos().offset(offset), e.block(), e.paramA(), e.paramB());
        }
    }
}
