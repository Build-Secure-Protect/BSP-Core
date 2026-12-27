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
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * GameTests for blocks that save a link to another block as an absolute position, in a base move (task RL-5l2,
 * {@code PositionLinksHandler}), against the pack's own mods ({@code -PwithPipes=<the pack's mods folder>}; without it they pass as
 * skipped): a PneumaticCraft pressure chamber stays formed around its valve, an Entangled block stays bound to the moved chest,
 * Botania's Luminizer and a generating flower keep their bindings; Electrodynamics' quarry refuses the move.
 */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class RelocationLinksGameTests {
    private static final String EMPTY = "empty";
    private static final String BATCH = "relocation_links";
    private static final Vec3i EAST = new Vec3i(12, 0, 0);
    private static final BlockPos AT = new BlockPos(3, 2, 3);

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new GameTestAssertException(what);
        }
    }

    private static BlockMover move(GameTestHelper h, BlockPos min, BlockPos max) {
        return BlockMover.start(h.getLevel(), Box.of(h.getLevel().dimension(), h.absolutePos(min), h.absolutePos(max)), EAST, 32, "gametest", null);
    }

    private static void done(BlockMover m) {
        check(m.finished() && m.phase() == BlockMover.Phase.DONE && m.handlerErrors().isEmpty(), "the move finished: " + m.handlerErrors());
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_pressure_chamber_stays_formed(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_pressure_chamber_stays_formed", "pneumaticcraft")) {
            return;
        }
        BlockPos valve = new BlockPos(3, 3, 2), wall = new BlockPos(2, 2, 2);
        for (int x = 2; x <= 4; x++) {
            for (int y = 2; y <= 4; y++) {
                for (int z = 2; z <= 4; z++) {
                    boolean shell = x != 3 || y != 3 || z != 3;
                    h.setBlock(new BlockPos(x, y, z), shell ? RiftPipeGameTests.block("pneumaticcraft:pressure_chamber_wall") : Blocks.AIR);
                }
            }
        }
        h.setBlock(valve, RiftPipeGameTests.block("pneumaticcraft:pressure_chamber_valve"));
        Class<?> valveClass = R.cls("me.desht.pneumaticcraft.common.block.entity.PressureChamberValveBlockEntity");
        check(Boolean.TRUE.equals(R.callStatic(valveClass, "checkIfProperlyFormed", (Level) h.getLevel(), h.absolutePos(valve))), "the chamber forms");
        check(R.call(h.getBlockEntity(wall), "getPrimaryValve") == h.getBlockEntity(valve), "a wall knows its valve before the move");
        BlockMover m = move(h, new BlockPos(1, 1, 1), new BlockPos(5, 5, 5));
        h.startSequence()
                .thenWaitUntil(() -> done(m))
                .thenExecute(() -> {
                    Object landedValve = h.getBlockEntity(valve.offset(EAST));
                    check(Integer.valueOf(3).equals(R.get(landedValve, "multiBlockSize")), "the moved valve has its 3-wide chamber: " + R.get(landedValve, "multiBlockSize"));
                    check(R.call(h.getBlockEntity(wall.offset(EAST)), "getPrimaryValve") == landedValve, "the moved wall knows the moved valve");
                    Backups.forget(h.getLevel().getServer(), m.id);
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_entangled_block_stays_bound(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_entangled_block_stays_bound", "entangled")) {
            return;
        }
        BlockPos chest = AT.south();
        h.setBlock(chest, Blocks.CHEST);
        h.setBlock(AT, RiftPipeGameTests.block("entangled:block"));
        R.call(h.getBlockEntity(AT), "bind", h.absolutePos(chest), h.getLevel().dimension().location());
        check(h.absolutePos(chest).equals(R.call(h.getBlockEntity(AT), "getBoundBlockPos")), "bound before the move");
        BlockMover m = move(h, new BlockPos(2, 2, 2), new BlockPos(4, 3, 4));
        h.startSequence()
                .thenWaitUntil(() -> done(m))
                .thenExecute(() -> {
                    Object be = h.getBlockEntity(AT.offset(EAST));
                    check(h.absolutePos(chest.offset(EAST)).equals(R.call(be, "getBoundBlockPos")), "bound to the moved chest: " + R.call(be, "getBoundBlockPos"));
                    Backups.forget(h.getLevel().getServer(), m.id);
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_botania_bindings_follow(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_botania_bindings_follow", "botania")) {
            return;
        }
        BlockPos next = AT.south(), flower = new BlockPos(2, 2, 2), spreader = new BlockPos(2, 2, 3);
        h.setBlock(AT, RiftPipeGameTests.block("botania:light_relay"));
        h.setBlock(next, RiftPipeGameTests.block("botania:light_relay"));
        R.set(h.getBlockEntity(AT), "bindPos", h.absolutePos(next));
        h.setBlock(spreader, RiftPipeGameTests.block("botania:mana_spreader"));
        h.setBlock(flower.below(), Blocks.GRASS_BLOCK);
        h.setBlock(flower, RiftPipeGameTests.block("botania:endoflame"));
        R.call(h.getBlockEntity(flower), "setBindingPos", h.absolutePos(spreader));
        BlockMover m = move(h, new BlockPos(2, 1, 2), new BlockPos(4, 3, 4));
        h.startSequence()
                .thenWaitUntil(() -> done(m))
                .thenExecute(() -> {
                    Object relay = R.get(h.getBlockEntity(AT.offset(EAST)), "bindPos");
                    check(h.absolutePos(next.offset(EAST)).equals(relay), "the Luminizer is bound to the moved one: " + relay);
                    Object bound = R.call(h.getBlockEntity(flower.offset(EAST)), "getBindingPos");
                    check(h.absolutePos(spreader.offset(EAST)).equals(bound), "the flower is bound to the moved spreader: " + bound);
                    Backups.forget(h.getLevel().getServer(), m.id);
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 100)
    public static void relocation_electrodynamics_refuses_a_quarry(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_electrodynamics_refuses_a_quarry", "electrodynamics")) {
            return;
        }
        h.setBlock(AT, RiftPipeGameTests.block("electrodynamics:quarry"));
        String why = BlockMover.refusal(h.getLevel(), Box.of(h.getLevel().dimension(), h.absolutePos(new BlockPos(2, 1, 2)),
                h.absolutePos(new BlockPos(4, 3, 4))), EAST);
        check(why != null && why.contains("Electrodynamics"), "a quarry refuses the move: " + why);
        h.succeed();
    }
}
