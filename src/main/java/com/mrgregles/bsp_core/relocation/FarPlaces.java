package com.mrgregles.bsp_core.relocation;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/**
 * FR-6g: the places elsewhere that belong to a base (the rooms of its Compact Machines), held in memory while a copy of them is read or
 * put back. Which they are is only known once the base is in, and a room may lead to others: {@link #want} until nothing new turns up.
 */
final class FarPlaces {
    private final MinecraftServer server;
    private final Map<ServerLevel, ChunkHold> holds = new HashMap<>();
    private final Set<Box> boxes = new HashSet<>();

    FarPlaces(MinecraftServer server) {
        this.server = server;
    }

    boolean ready() {
        return holds.values().stream().allMatch(ChunkHold::ready);
    }

    /** Asks for the places the blocks of {@code box} lead to, and those {@code more} names; whether all of them are in already. */
    boolean want(ServerLevel level, Box box, @Nullable Predicate<BlockPos> inside, @Nullable Tag more) {
        Set<Box> found;
        try {
            found = Outside.places(level, box, inside, more);
        } catch (RuntimeException | LinkageError e) { // the copy itself fails the same way next, and is called off for it
            com.mrgregles.bsp_core.BSPCore.LOGGER.error("BSP-Core relocation: the rooms {} leads to could not be looked for", box, e);
            return ready();
        }
        for (Box b : found) {
            ServerLevel in = server.getLevel(b.dimension());
            if (in != null && boxes.add(b)) {
                holds.computeIfAbsent(in, ChunkHold::new).add(b);
            }
        }
        return ready();
    }

    Set<Box> boxes() {
        return boxes;
    }

    void release() {
        holds.values().forEach(ChunkHold::release);
        holds.clear();
        boxes.clear();
    }

    static boolean any() {
        return RelocationHandlers.all().stream().anyMatch(RelocationHandler::hasPlaces);
    }

    static List<RelocationHandler> handlers() {
        return RelocationHandlers.all().stream().filter(RelocationHandler::hasPlaces).toList();
    }
}
