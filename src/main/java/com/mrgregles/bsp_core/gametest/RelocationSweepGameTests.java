package com.mrgregles.bsp_core.gametest;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.relocation.Box;
import com.mrgregles.bsp_core.relocation.Sweep;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * Completion Plan RL-A5: every block of every pack mod this dev run loads (the plain run loads Mekanism and the libraries; the
 * {@code -PwithPipes}, {@code -PwithStorage} and {@code -PwithCm} runs load the rest the dev server can), placed with its default data,
 * moved and restored exactly ({@link Sweep}). The report, one line a block, is written to {@code relocation-sweep.txt} in the test
 * world's folder; the test fails on any block that is neither exact nor refused by a rule.
 */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class RelocationSweepGameTests {
    @GameTest(template = "empty", batch = "relocation_rest", timeoutTicks = 24000)
    public static void relocation_every_loaded_mod_block_moves_exactly(GameTestHelper h) {
        sweep(h, null, 0, "relocation-sweep.txt");
    }

    /**
     * RL-A7e: the same sweep, each round's move stopped halfway through building the landing as a server that died would leave it, held
     * again as a restart does, and restored: every block must stand at home as placed, and the landing be as it was.
     */
    @GameTest(template = "empty", batch = "relocation_rest", timeoutTicks = 36000)
    public static void relocation_every_loaded_mod_block_comes_back_from_a_stop_partway_through_place(GameTestHelper h) {
        sweep(h, com.mrgregles.bsp_core.relocation.BlockMover.Phase.PLACE, 243, "relocation-sweep-stopped-place.txt");
    }

    /** RL-A7e: the same, each round's move stopped halfway through clearing the old place. */
    @GameTest(template = "empty", batch = "relocation_rest", timeoutTicks = 36000)
    public static void relocation_every_loaded_mod_block_comes_back_from_a_stop_partway_through_clear(GameTestHelper h) {
        sweep(h, com.mrgregles.bsp_core.relocation.BlockMover.Phase.CLEAR, 243, "relocation-sweep-stopped-clear.txt");
    }

    /** FR-7: every block broken at the landing and brought back by a full rollback, from the backup alone. */
    @GameTest(template = "empty", batch = "relocation_rest", timeoutTicks = 36000)
    public static void relocation_every_loaded_mod_block_comes_back_by_a_rollback_once_broken(GameTestHelper h) {
        sweep(h, com.mrgregles.bsp_core.relocation.BlockMover.Phase.DONE, 1, "relocation-sweep-rolled-back-broken.txt");
    }

    /** FR-7: the same with every block still standing at the landing. */
    @GameTest(template = "empty", batch = "relocation_rest", timeoutTicks = 36000)
    public static void relocation_every_loaded_mod_block_comes_back_by_a_rollback(GameTestHelper h) {
        sweep(h, com.mrgregles.bsp_core.relocation.BlockMover.Phase.DONE, 0, "relocation-sweep-rolled-back.txt");
    }

    /** FR-9: every block brought home by a plain restore, broken there and put back by a full rollback. */
    @GameTest(template = "empty", batch = "relocation_rest", timeoutTicks = 36000)
    public static void relocation_every_loaded_mod_block_comes_back_by_a_rollback_once_broken_at_home(GameTestHelper h) {
        sweep(h, com.mrgregles.bsp_core.relocation.BlockMover.Phase.DONE, 3, "relocation-sweep-rolled-back-home-broken.txt");
    }

    /** FR-9: the same with every block still standing. */
    @GameTest(template = "empty", batch = "relocation_rest", timeoutTicks = 36000)
    public static void relocation_every_loaded_mod_block_comes_back_by_a_rollback_at_home(GameTestHelper h) {
        sweep(h, com.mrgregles.bsp_core.relocation.BlockMover.Phase.DONE, 2, "relocation-sweep-rolled-back-home.txt");
    }

    /** The sweep, each round stopped in {@code halt} (null: moved whole) after {@code positions} of the box's 486, reported to {@code file}. */
    private static void sweep(GameTestHelper h, @javax.annotation.Nullable com.mrgregles.bsp_core.relocation.BlockMover.Phase halt, int positions, String file) {
        String how = halt == null ? "" : halt == com.mrgregles.bsp_core.relocation.BlockMover.Phase.DONE
                ? positions == 1 ? " (each round broken at the landing and rolled back)" : positions == 0 ? " (each round rolled back)"
                : positions == 2 ? " (each round restored and rolled back at home)" : " (each round restored, broken at home and rolled back)" : " (each round stopped in " + halt + " and restored)";
        for (int x = 0; x <= 23; x++) {
            for (int z = 0; z <= 23; z++) {
                h.setBlock(new BlockPos(x, 9, z), Blocks.BARRIER);
            }
        }
        Set<String> mods = new TreeSet<>();
        ForgeRegistries.BLOCKS.getKeys().forEach(k -> {
            if (!k.getNamespace().equals("minecraft") && !k.getNamespace().equals(BSPCore.MODID)) {
                mods.add(k.getNamespace());
            }
        });
        Box base = Box.of(h.getLevel().dimension(), h.absolutePos(new BlockPos(1, 1, 1)), h.absolutePos(new BlockPos(9, 6, 9)));
        List<Sweep.Result>[] out = new List[1];
        Sweep sweep = Sweep.start(h.getLevel(), base, new Vec3i(12, 0, 0), Sweep.blocksOf(mods), r -> out[0] = r, halt, positions);
        h.startSequence().thenWaitUntil(() -> {
            if (!sweep.finished() || out[0] == null) {
                throw new GameTestAssertException("sweeping");
            }
        }).thenExecute(() -> { // a failure here fails the test at once (a wait would retry until the timeout)
            StringBuilder report = new StringBuilder("# relocation sweep" + how + ": mods " + mods + "\n");
            int bad = 0;
            for (Sweep.Result r : out[0]) {
                report.append(r.ok() ? "ok   " : "FAIL ").append(r.block()).append(": ").append(r.outcome()).append('\n');
                bad += r.ok() ? 0 : 1;
            }
            try {
                java.nio.file.Files.writeString(h.getLevel().getServer().getWorldPath(LevelResource.ROOT).resolve(file), report);
            } catch (java.io.IOException e) {
                BSPCore.LOGGER.error("relocation sweep: the report could not be written", e);
            }
            BSPCore.LOGGER.info("relocation sweep: {} outcomes, {} not exact, over mods {}{}", out[0].size(), bad, mods, how);
            if (bad > 0) {
                throw new GameTestAssertException(bad + " of " + out[0].size() + " block outcomes not exact" + how + " (see " + file + "): "
                        + out[0].stream().filter(r -> !r.ok()).limit(3).map(r -> r.block() + " " + r.outcome()).toList());
            }
        }).thenSucceed();
    }
}
