package com.mrgregles.bsp_core.gametest;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.gametest.RiftPipeGameTests.R;
import com.mrgregles.bsp_core.relocation.Backups;
import com.mrgregles.bsp_core.relocation.BlockMover;
import com.mrgregles.bsp_core.relocation.Box;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.Optional;
import java.util.UUID;

/**
 * GameTests for Waystones in a base move (task RL-5h), against the pack's Waystones ({@code -PwithPipes=<the pack's mods folder>};
 * without it they pass as skipped): a waystone placed as a player and moved keeps its id and name, and its record (where players
 * teleport to) names the landing.
 */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class RelocationWaystonesGameTests {
    private static final String EMPTY = "empty";
    private static final String BATCH = "relocation_waystones";
    private static final Vec3i EAST = new Vec3i(12, 0, 0);

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new GameTestAssertException(what);
        }
    }

    /** The waystone record with this id, or null. */
    private static Object record(GameTestHelper h, UUID id) {
        Object manager = R.callStatic(R.cls("net.blay09.mods.waystones.core.WaystoneManager"), "get", h.getLevel().getServer());
        return ((Optional<?>) R.call(manager, "getWaystoneById", id)).orElse(null);
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public static void relocation_waystone_record_follows(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_waystone_record_follows", "waystones")) {
            return;
        }
        h.setBlock(new BlockPos(3, 1, 3), Blocks.STONE);
        ServerPlayer p = MockPlayers.serverPlayer(h, GameType.CREATIVE);
        BlockPos stone = new BlockPos(3, 2, 3);
        RiftPipeGameTests.placeAs(h, p, "waystones:waystone", h.absolutePos(stone), h.absolutePos(stone.below()));
        Object waystone = R.call(h.getBlockEntity(stone), "getWaystone");
        UUID id = (UUID) R.call(waystone, "getWaystoneUid");
        R.call(record(h, id), "setName", "Home");
        BlockPos named = (BlockPos) R.call(record(h, id), "getPos"); // one of its two halves (the upper, in Waystones 14.1)
        check(named.equals(h.absolutePos(stone)) || named.equals(h.absolutePos(stone.above())), "the record names the waystone's place: " + named);
        BlockMover m = BlockMover.start(h.getLevel(), Box.of(h.getLevel().dimension(), h.absolutePos(new BlockPos(2, 2, 2)),
                h.absolutePos(new BlockPos(4, 4, 4))), EAST, 16, "gametest", null);
        h.succeedWhen(() -> {
            check(m.finished(), "still moving");
            check(m.phase() == BlockMover.Phase.DONE && m.handlerErrors().isEmpty(), "the move finished: " + (m.refusal() != null ? m.refusal() : m.handlerErrors()));
            Object moved = R.call(h.getBlockEntity(stone.offset(EAST)), "getWaystone");
            check(id.equals(R.call(moved, "getWaystoneUid")), "the waystone at the landing is the same one");
            Object rec = record(h, id);
            check(rec != null && "Home".equals(R.call(rec, "getName")), "its record keeps its name");
            check(named.offset(EAST).equals(R.call(rec, "getPos")), "its record names the landing, not " + R.call(rec, "getPos"));
            h.assertBlockPresent(Blocks.AIR, stone);
            Backups.forget(h.getLevel().getServer(), m.id);
        });
    }
}
