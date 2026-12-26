package com.mrgregles.bsp_core.relocation.compat;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.relocation.RelocationHandler;
import com.mrgregles.bsp_core.relocation.Shift;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ForcedChunksSavedData;
import net.minecraftforge.common.world.ForgeChunkManager;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Forge chunk tickets held by a block (Completion Plan RL-A5, sweep finding): a mod's chunk loader asks Forge to keep chunks loaded
 * with its block's position as the ticket's owner ({@code ForgeChunkManager.forceChunk(level, mod, pos, ...)}), kept in the world's
 * {@code chunks} data. A move runs no block's own place code, so a loader either lost its tickets as its block entity was lifted out
 * of the box (AE2's Spatial Anchor lets them go on removal) or left them naming the old place (Railcraft's World Spikes). A block's
 * tickets are noted just before the engine lifts it ({@link #beforeRemove}); once it stands at its new place they pass from the old
 * owner to the new one (also tickets still held, of blocks lifted without a note), each chunk moved by the block's own chunk offset (a
 * loader keeps the chunks around itself). BSP-Core's own tickets are its chunk ledger's (left to {@link BspCoreHandler}), and
 * Nuclear Science's name places its loader does not stand on ({@link NuclearScienceHandler}). Any mod, no
 * reflection into it: only into Forge's ticket owner.
 */
public final class ForgeChunkTicketsHandler implements RelocationHandler {
    private static final Field MOD, OWNER;
    /** How long a note waits for its move (a block lifted by anything else, a stopped move). */
    private static final long NOTE_TICKS = 1200;

    static {
        try {
            Class<?> owner = Class.forName("net.minecraftforge.common.world.ForgeChunkManager$TicketOwner");
            MOD = owner.getDeclaredField("modId");
            OWNER = owner.getDeclaredField("owner");
            MOD.setAccessible(true);
            OWNER.setAccessible(true);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("BSP-Core relocation: Forge's chunk ticket owner is not the version it knows", e);
        }
    }

    /** One owner's tickets: the world, the mod, the block's place, the chunks, whether they tick, and when they were noted. */
    private record Tickets(net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> world, String mod, BlockPos at,
                           long[] chunks, boolean ticking, long time) {
        boolean same(Tickets o) {
            return world.equals(o.world) && mod.equals(o.mod) && at.equals(o.at) && ticking == o.ticking;
        }
    }

    private static boolean told;

    /** Tickets of blocks about to be lifted, until their move's {@link #moved}. Server thread only. */
    private final List<Tickets> noted = new ArrayList<>();

    @Override
    public String name() {
        return "Forge chunk tickets";
    }

    @Override
    public void beforeRemove(ServerLevel level, BlockPos pos, net.minecraft.world.level.block.entity.BlockEntity be) {
        ForcedChunksSavedData data = level.getDataStorage().get(ForcedChunksSavedData::load, "chunks");
        if (data == null) {
            return;
        }
        List<Tickets> found = new ArrayList<>();
        collect(level, data.getBlockForcedChunks().getChunks(), false, pos::equals, found);
        collect(level, data.getBlockForcedChunks().getTickingChunks(), true, pos::equals, found);
        for (Tickets t : found) {
            noted.removeIf(t::same);
            noted.add(t);
        }
    }

    /**
     * The tickets of every block that went pass from its old position to its new one: those noted as it was lifted, and those still
     * held at the old place. A restore of a move stopped before the handlers ran ({@link Shift#carries} false) only drops the
     * landing's: the old place's never left.
     */
    @Override
    public void moved(ServerLevel level, Shift shift) {
        List<Tickets> found = new ArrayList<>();
        long now = level.getGameTime();
        noted.removeIf(n -> {
            if (n.world().equals(level.dimension()) && shift.covers(n.at())) {
                found.add(n);
                return true;
            }
            return now - n.time() > NOTE_TICKS;
        });
        ForcedChunksSavedData data = level.getDataStorage().get(ForcedChunksSavedData::load, "chunks");
        if (data != null) {
            List<Tickets> held = new ArrayList<>();
            collect(level, data.getBlockForcedChunks().getChunks(), false, shift::covers, held);
            collect(level, data.getBlockForcedChunks().getTickingChunks(), true, shift::covers, held);
            for (Tickets h : held) {
                if (found.stream().noneMatch(h::same)) {
                    found.add(h);
                } else { // noted and still held: the chunks of both
                    found.replaceAll(f -> f.same(h) ? new Tickets(f.world(), f.mod(), f.at(), java.util.stream.LongStream.concat(
                            java.util.Arrays.stream(f.chunks()), java.util.Arrays.stream(h.chunks())).distinct().toArray(), f.ticking(), f.time()) : f);
                }
            }
        }
        ServerLevel there = shift.otherWorld() ? level.getServer().getLevel(shift.toDimension()) : level;
        for (Tickets t : found) {
            BlockPos to = shift.apply(t.at());
            int dx = (to.getX() >> 4) - (t.at().getX() >> 4), dz = (to.getZ() >> 4) - (t.at().getZ() >> 4);
            for (long c : t.chunks()) {
                int x = ChunkPos.getX(c), z = ChunkPos.getZ(c);
                ForgeChunkManager.forceChunk(level, t.mod(), t.at(), x, z, false, t.ticking());
                if (shift.carries() && there != null) { // a loader keeps the chunks around itself: they move by its own chunk offset
                    ForgeChunkManager.forceChunk(there, t.mod(), to, x + dx, z + dz, true, t.ticking());
                    register(there, to, new ChunkPos(x + dx, z + dz));
                }
            }
        }
    }

    /** RL-A9i (review A3.7): a note of a forgotten move is never given to a later one of the same place. */
    @Override
    public void forgotten(net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> world, com.mrgregles.bsp_core.relocation.Box from) {
        noted.removeIf(n -> n.world().equals(world) && from.contains(n.at()));
    }

    /** RL-A7e: the tickets noted as {@code from}'s blocks were lifted (kept in the journal for a stopped move's restore). */
    @Override
    public net.minecraft.nbt.CompoundTag note(ServerLevel level, com.mrgregles.bsp_core.relocation.Box from) {
        net.minecraft.nbt.ListTag list = new net.minecraft.nbt.ListTag();
        for (Tickets t : noted) {
            if (t.world().equals(level.dimension()) && from.contains(t.at())) {
                net.minecraft.nbt.CompoundTag c = new net.minecraft.nbt.CompoundTag();
                c.putString("Mod", t.mod());
                c.putLong("At", t.at().asLong());
                c.putLongArray("Chunks", t.chunks());
                c.putBoolean("Ticking", t.ticking());
                list.add(c);
            }
        }
        net.minecraft.nbt.CompoundTag out = new net.minecraft.nbt.CompoundTag();
        if (!list.isEmpty()) {
            out.put("Tickets", list);
        }
        return out;
    }

    /**
     * RL-A7e: a move stopped before its landing was built: the loaders at home hold their tickets again (they let them go as they were
     * lifted, and the move never gave them to the landing), and those that keep them in memory learn of them.
     */
    @Override
    public void restoreNote(ServerLevel level, com.mrgregles.bsp_core.relocation.Box home, net.minecraft.nbt.CompoundTag note) {
        net.minecraft.nbt.ListTag list = note.getList("Tickets", net.minecraft.nbt.Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            net.minecraft.nbt.CompoundTag c = list.getCompound(i);
            BlockPos at = BlockPos.of(c.getLong("At"));
            if (!home.contains(at)) {
                continue;
            }
            boolean ticking = c.getBoolean("Ticking");
            noted.removeIf(n -> n.world().equals(level.dimension()) && n.at().equals(at) && n.ticking() == ticking);
            for (long ch : c.getLongArray("Chunks")) {
                ForgeChunkManager.forceChunk(level, c.getString("Mod"), at, ChunkPos.getX(ch), ChunkPos.getZ(ch), true, ticking);
                register(level, at, new ChunkPos(ch));
            }
        }
    }

    /**
     * A loader that keeps the chunks it holds in memory learns of one as on a world load: AE2's Spatial Anchor takes them from its
     * ticket check ({@code registerChunk}), and lets go only of those it knows when it is broken.
     */
    private static void register(ServerLevel level, BlockPos at, ChunkPos chunk) {
        net.minecraft.world.level.block.entity.BlockEntity be = level.getBlockEntity(at);
        if (be == null) {
            return;
        }
        try {
            be.getClass().getMethod("registerChunk", ChunkPos.class).invoke(be, chunk);
        } catch (NoSuchMethodException e) {
            // a loader that asks Forge again by itself; AE2's is known not to (RL-A9i)
            if (be.getClass().getName().startsWith("appeng.") && !told) {
                told = true;
                BSPCore.LOGGER.error("BSP-Core relocation: AE2's Spatial Anchor has no registerChunk: this AE2 is not the version the chunk ticket handler knows");
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void collect(ServerLevel level, Map<? extends ForgeChunkManager.TicketOwner<BlockPos>, LongSet> tickets, boolean ticking,
                                java.util.function.Predicate<BlockPos> which, List<Tickets> out) {
        for (Map.Entry<? extends ForgeChunkManager.TicketOwner<BlockPos>, LongSet> e : tickets.entrySet()) {
            try {
                String mod = (String) MOD.get(e.getKey());
                BlockPos at = (BlockPos) OWNER.get(e.getKey());
                if (!mod.equals(BSPCore.MODID) && !mod.equals(NuclearScienceHandler.MOD) && which.test(at) && !e.getValue().isEmpty()) {
                    out.add(new Tickets(level.dimension(), mod, at.immutable(), e.getValue().toLongArray(), ticking, level.getGameTime()));
                }
            } catch (IllegalAccessException ex) {
                throw new IllegalStateException(ex);
            }
        }
    }

    private List<Tickets> held(ServerLevel level, java.util.function.Predicate<BlockPos> which) {
        List<Tickets> out = new ArrayList<>();
        ForcedChunksSavedData data = level.getDataStorage().get(ForcedChunksSavedData::load, "chunks");
        if (data != null) {
            collect(level, data.getBlockForcedChunks().getChunks(), false, which, out);
            collect(level, data.getBlockForcedChunks().getTickingChunks(), true, which, out);
        }
        return out;
    }

    /** FR-7: a loader broken at the landing let its tickets go; put back from the backup it does not always ask again by itself. */
    @Override
    public net.minecraft.nbt.CompoundTag outside(ServerLevel level, com.mrgregles.bsp_core.relocation.Box box, java.util.function.Predicate<BlockPos> inside, List<net.minecraft.nbt.Tag> data) {
        net.minecraft.nbt.ListTag rows = new net.minecraft.nbt.ListTag();
        for (Tickets t : held(level, p -> Reflect.in(box, inside, p))) {
            net.minecraft.nbt.CompoundTag c = Reflect.at(t.at());
            c.putString("Mod", t.mod());
            c.putLongArray("Chunks", t.chunks());
            c.putBoolean("Ticking", t.ticking());
            rows.add(c);
        }
        return Reflect.rows(rows);
    }

    @Override
    public void outsideBack(ServerLevel level, com.mrgregles.bsp_core.relocation.Box box, java.util.function.Predicate<BlockPos> inside, net.minecraft.nbt.CompoundTag saved,
                            @javax.annotation.Nullable Shift shift) {
        for (Tickets t : held(level, p -> Reflect.in(box, inside, p))) {
            for (long c : t.chunks()) {
                ForgeChunkManager.forceChunk(level, t.mod(), t.at(), ChunkPos.getX(c), ChunkPos.getZ(c), false, t.ticking());
            }
        }
        for (net.minecraft.nbt.CompoundTag c : Reflect.rows(saved)) {
            BlockPos at = Reflect.at(c);
            for (long ch : c.getLongArray("Chunks")) {
                ForgeChunkManager.forceChunk(level, c.getString("Mod"), at, ChunkPos.getX(ch), ChunkPos.getZ(ch), true, c.getBoolean("Ticking"));
                register(level, at, new ChunkPos(ch));
            }
        }
    }
}
