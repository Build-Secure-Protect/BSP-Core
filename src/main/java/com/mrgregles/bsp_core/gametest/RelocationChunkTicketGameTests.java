package com.mrgregles.bsp_core.gametest;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.relocation.Box;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ForcedChunksSavedData;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.common.world.ForgeChunkManager;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Completion Plan RL-A5: Forge chunk tickets a block holds ({@code ForgeChunkManager.forceChunk} with the block's position as owner)
 * go with the block and come back with a restore, each chunk moved by the block's own chunk offset ({@code ForgeChunkTicketsHandler}).
 * One test with a ticket held for a plain block (any run), one with the pack's chunk loaders (Railcraft's World Spike, AE2's Spatial
 * Anchor; {@code -PwithPipes}, else skipped). Both places walled; the exact-copy record compares the world's {@code chunks} data.
 */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class RelocationChunkTicketGameTests {
    private static final String EMPTY = "empty";
    private static final String BATCH = "relocation_tickets";
    private static final Vec3i EAST = new Vec3i(12, 0, 0);

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new GameTestAssertException(what);
        }
    }

    private static ExactMoves.Plan plan(GameTestHelper h) {
        Box base = Box.of(h.getLevel().dimension(), h.absolutePos(new BlockPos(1, 1, 1)), h.absolutePos(new BlockPos(9, 6, 9)));
        ExactMoves.Plan p = ExactMoves.plan(h.getLevel(), base, EAST);
        for (int x = 1; x <= 9; x++) {
            for (int z = 1; z <= 9; z++) {
                h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
            }
        }
        return p;
    }

    /** Every block ticket, as "mod pos chunk ticking" lines, owned at {@code owner} (absolute). */
    static List<String> tickets(ServerLevel level, BlockPos owner) {
        List<String> out = new ArrayList<>();
        ForcedChunksSavedData data = level.getDataStorage().get(ForcedChunksSavedData::load, "chunks");
        if (data == null) {
            return out;
        }
        add(out, owner, data.getBlockForcedChunks().getChunks(), false);
        add(out, owner, data.getBlockForcedChunks().getTickingChunks(), true);
        return out;
    }

    private static void add(List<String> out, BlockPos owner, Map<? extends ForgeChunkManager.TicketOwner<BlockPos>, it.unimi.dsi.fastutil.longs.LongSet> m, boolean ticking) {
        m.forEach((k, chunks) -> {
            BlockPos at = (BlockPos) RiftPipeGameTests.R.get(k, "owner");
            if (at.equals(owner)) {
                chunks.forEach((long c) -> out.add(RiftPipeGameTests.R.get(k, "modId") + " " + new ChunkPos(c) + (ticking ? " ticking" : "")));
            }
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void relocation_a_blocks_chunk_tickets_go_with_it(GameTestHelper h) {
        relocation_a_blocks_chunk_tickets_go_with_it(h, null);
    }

    /** RL-A7e: the same, the move stopped (once captured) and restored. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 800)
    public static void relocation_a_blocks_chunk_tickets_stopped_once_captured(GameTestHelper h) {
        relocation_a_blocks_chunk_tickets_go_with_it(h, ExactMoves.Stop.ONCE_CAPTURED);
    }

    private static void relocation_a_blocks_chunk_tickets_go_with_it(GameTestHelper h, @javax.annotation.Nullable ExactMoves.Stop stop) {
        ExactMoves.Plan plan = plan(h);
        BlockPos rel = new BlockPos(5, 2, 5);
        h.setBlock(rel, Blocks.LODESTONE);
        BlockPos at = h.absolutePos(rel), there = at.offset(EAST);
        ServerLevel level = h.getLevel();
        ChunkPos own = new ChunkPos(at);
        // as a mod's chunk loader does: its own chunk ticking, the next one east not ticking
        ForgeChunkManager.forceChunk(level, "forge", at, own.x, own.z, true, true);
        ForgeChunkManager.forceChunk(level, "forge", at, own.x + 1, own.z, true, false);
        check(tickets(level, at).size() == 2, "the block holds two tickets: " + tickets(level, at));
        ExactMoves.moveOrStop(h, plan, stop, 1, null, 0, m -> {
            check(tickets(level, at).isEmpty(), "no ticket left at the old place: " + tickets(level, at));
            ChunkPos now = new ChunkPos(there);
            List<String> want = List.of("forge " + now + " ticking", "forge " + new ChunkPos(now.x + 1, now.z));
            check(tickets(level, there).containsAll(want) && tickets(level, there).size() == 2,
                    "the landing's block holds the two, moved by its own chunk offset: " + tickets(level, there));
        }, () -> {
            check(tickets(level, at).size() == 2 && tickets(level, there).isEmpty(), "the tickets came home: " + tickets(level, at) + " / " + tickets(level, there));
            ForgeChunkManager.forceChunk(level, "forge", at, own.x, own.z, false, true);
            ForgeChunkManager.forceChunk(level, "forge", at, own.x + 1, own.z, false, false);
        });
    }

    /** The nine places a Nuclear Science chunk loader at {@code at} holds its tickets in the name of; how many hold one. */
    private static int ninefold(ServerLevel level, BlockPos at) {
        int n = 0;
        for (int x = -16; x <= 16; x += 16) {
            for (int z = -16; z <= 16; z += 16) {
                n += tickets(level, at.offset(x, 0, z)).isEmpty() ? 0 : 1;
            }
        }
        return n;
    }

    /** RL-A9k: a Nuclear Science chunk loader keeps the nine chunks round its new place, not the old ones, and another's beside the base stays. */
    @GameTest(template = EMPTY, batch = "relocation_tickets_nuclear", timeoutTicks = 600)
    public static void relocation_a_nuclear_science_loader_keeps_its_chunks(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_a_nuclear_science_loader_keeps_its_chunks", "nuclearscience")) {
            return;
        }
        ExactMoves.Plan plan = plan(h);
        ServerLevel level = h.getLevel();
        BlockPos rel = new BlockPos(5, 2, 5), at = h.absolutePos(rel), there = at.offset(EAST);
        h.setBlock(rel, RiftPipeGameTests.block("nuclearscience:chunkloader"));
        BlockPos other = at.offset(0, 3, 16); // it names a place inside the base, three above the first's
        level.setBlock(other, RiftPipeGameTests.block("nuclearscience:chunkloader").defaultBlockState(), 3);
        ExactMoves.moveOrStop(h, plan, null, 5, () -> check(ninefold(level, at) == 9 && ninefold(level, other) == 9,
                "both hold nine before the move: " + ninefold(level, at) + ", " + ninefold(level, other)), 0, m -> {
            check(ninefold(level, there) == 9, "nine round the new place: " + ninefold(level, there));
            check(ninefold(level, at) == 0, "none round the old place: " + ninefold(level, at));
            check(ninefold(level, other) == 9, "the other loader keeps its own: " + ninefold(level, other));
        }, () -> {
            check(ninefold(level, at) == 9 && ninefold(level, there) == 0 && ninefold(level, other) == 9, "all home again: "
                    + ninefold(level, at) + ", " + ninefold(level, there) + ", " + ninefold(level, other));
            level.setBlock(other, Blocks.AIR.defaultBlockState(), 3);
            h.setBlock(rel, Blocks.AIR);
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 600)
    public static void relocation_chunk_loaders_keep_their_chunks(GameTestHelper h) {
        relocation_chunk_loaders_keep_their_chunks(h, null);
    }

    /** RL-A7e: the same, the move stopped (once cleared) and restored. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 800)
    public static void relocation_chunk_loaders_stopped_once_cleared(GameTestHelper h) {
        relocation_chunk_loaders_keep_their_chunks(h, ExactMoves.Stop.ONCE_CLEARED);
    }

    /** RL-A7e: the same, the move stopped partway through building the landing (the blocks lifted out, nothing given to the landing yet). */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 800)
    public static void relocation_chunk_loaders_stopped_partway_through_place(GameTestHelper h) {
        relocation_chunk_loaders_keep_their_chunks(h, ExactMoves.Stop.PARTWAY_THROUGH_PLACE);
    }

    private static void relocation_chunk_loaders_keep_their_chunks(GameTestHelper h, @javax.annotation.Nullable ExactMoves.Stop stop) {
        List<String> loaders = new ArrayList<>();
        if (ModList.get().isLoaded("railcraft")) {
            loaders.add("railcraft:world_spike");
        }
        if (ModList.get().isLoaded("ae2")) {
            loaders.add("ae2:spatial_anchor");
        }
        if (loaders.isEmpty()) {
            BSPCore.LOGGER.info("GameTest relocation_chunk_loaders_keep_their_chunks: skipped (neither Railcraft nor AE2 loaded)");
            h.succeed();
            return;
        }
        ExactMoves.Plan plan = plan(h);
        List<BlockPos> at = new ArrayList<>();
        for (int i = 0; i < loaders.size(); i++) {
            BlockPos rel = new BlockPos(3 + 4 * i, 2, 5);
            h.setBlock(rel, RiftPipeGameTests.block(loaders.get(i)));
            var state = h.getBlockState(rel);
            state.getBlock().setPlacedBy(h.getLevel(), h.absolutePos(rel), state, net.minecraftforge.common.util.FakePlayerFactory.getMinecraft(h.getLevel()),
                    new net.minecraft.world.item.ItemStack(state.getBlock().asItem()));
            at.add(h.absolutePos(rel));
        }
        ServerLevel level = h.getLevel();
        ExactMoves.moveOrStop(h, plan, stop, 5, () -> {
            for (int i = 0; i < at.size(); i++) {
                check(!tickets(level, at.get(i)).isEmpty(), loaders.get(i) + " holds chunks before the move");
            }
        }, 0, m -> {
            for (int i = 0; i < at.size(); i++) {
                check(tickets(level, at.get(i)).isEmpty(), loaders.get(i) + ": no ticket left at the old place: " + tickets(level, at.get(i)));
                check(!tickets(level, at.get(i).offset(EAST)).isEmpty(), loaders.get(i) + ": the landing's loader holds its chunks");
                if (loaders.get(i).startsWith("ae2:")) { // and knows it does, so it lets go of them when broken
                    Object known = RiftPipeGameTests.R.call(level.getBlockEntity(at.get(i).offset(EAST)), "getLoadedChunks");
                    check(!((java.util.Set<?>) known).isEmpty(), "the moved Spatial Anchor knows the chunks it holds");
                }
            }
        });
    }
}
