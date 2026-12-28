package com.mrgregles.bsp_core.gametest;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.registry.ModBlocks;
import com.mrgregles.bsp_core.relocation.Backups;
import com.mrgregles.bsp_core.relocation.BlockMover;
import com.mrgregles.bsp_core.relocation.Box;
import com.mrgregles.bsp_core.relocation.Mask;
import com.mrgregles.bsp_core.relocation.Restorer;
import com.mrgregles.bsp_core.relocation.region.Region;
import com.mrgregles.bsp_core.relocation.region.Shape;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;

/**
 * GameTests for the move engine's shapes and worlds (RL-9b): only the cells inside a region's shape move, the rest of the box and of
 * the landing stay as they were, and a restore puts back just those; a box moves to the Nether, with a chest's contents and a pig, and
 * a restore brings it back; between worlds, a Plasma Tank refuses.
 */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class RelocationEngineShapesGameTests {
    private static final String EMPTY = "empty";
    private static final String BATCH = "relocation_engine_shapes";

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new GameTestAssertException(what);
        }
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_only_the_shape_moves(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        // a 5-wide sphere round (4,4,4): its box is x, y and z 2 to 6; the box's corners are outside the sphere
        for (int x = 2; x <= 6; x++) {
            for (int y = 2; y <= 6; y++) {
                for (int z = 2; z <= 6; z++) {
                    h.setBlock(new BlockPos(x, y, z), Blocks.STONE);
                }
            }
        }
        h.setBlock(new BlockPos(12, 2, 2), Blocks.GLASS); // the landing's corner, outside the sphere: stays glass
        BlockPos core = h.absolutePos(new BlockPos(4, 4, 4));
        Mask mask = new Mask(new Region(Shape.SPHERE, 5, 0, 0, 0, 0, 0), core, Direction.NORTH);
        Box box = Box.of(level.dimension(), h.absolutePos(new BlockPos(2, 2, 2)), h.absolutePos(new BlockPos(6, 6, 6)));
        BlockMover m = BlockMover.start(level, box, level, new Vec3i(10, 0, 0), mask, 64, "gametest", null);
        Restorer[] back = new Restorer[1];
        h.startSequence()
                .thenWaitUntil(() -> check(m.finished() && m.phase() == BlockMover.Phase.DONE, "the move finished"))
                .thenExecute(() -> {
                    h.assertBlockPresent(Blocks.STONE, new BlockPos(2, 2, 2)); // a corner: outside the sphere, it stays
                    h.assertBlockPresent(Blocks.AIR, new BlockPos(4, 4, 4)); // the middle went
                    h.assertBlockPresent(Blocks.STONE, new BlockPos(14, 4, 4)); // and stands at the landing
                    h.assertBlockPresent(Blocks.GLASS, new BlockPos(12, 2, 2)); // the landing's own corner is untouched
                    check(m.journal().mask != null, "the journal keeps the shape");
                    try {
                        back[0] = Restorer.start(level.getServer(), m.id, 64, "gametest", null);
                    } catch (IOException e) {
                        throw new GameTestAssertException("backup unreadable: " + e);
                    }
                })
                .thenWaitUntil(() -> check(back[0] != null && back[0].finished(), back[0] == null ? "the restore never started" : "still restoring"))
                .thenExecute(() -> {
                    h.assertBlockPresent(Blocks.STONE, new BlockPos(4, 4, 4));
                    h.assertBlockPresent(Blocks.AIR, new BlockPos(14, 4, 4));
                    h.assertBlockPresent(Blocks.STONE, new BlockPos(2, 2, 2));
                    h.assertBlockPresent(Blocks.GLASS, new BlockPos(12, 2, 2));
                    Backups.forget(level.getServer(), m.id);
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_a_box_moves_to_another_world_and_back(GameTestHelper h) {
        ServerLevel level = h.getLevel(), nether = level.getServer().getLevel(Level.NETHER);
        check(nether != null, "the Nether is there");
        h.setBlock(new BlockPos(2, 2, 2), Blocks.CHEST);
        ((Container) h.getBlockEntity(new BlockPos(2, 2, 2))).setItem(0, new ItemStack(Items.DIAMOND, 7));
        h.setBlock(new BlockPos(3, 2, 2), Blocks.STONE);
        Pig pig = h.spawn(EntityType.PIG, new BlockPos(3, 3, 3));
        pig.setNoAi(true);
        pig.setNoGravity(true); // it lands above the Nether's roof, in open air: it must still be in the checked box when looked for
        BlockPos a = h.absolutePos(new BlockPos(2, 2, 2)), b = h.absolutePos(new BlockPos(4, 4, 4));
        Box box = Box.of(level.dimension(), a, b);
        // land high in the Nether, above its roof, where it is air
        Vec3i offset = new Vec3i(0, 200 - a.getY(), 0);
        BlockPos chestThere = a.offset(offset);
        // the landing as the test expects it, air: an earlier run stopped before its restore leaves its blocks there (the world is kept)
        for (BlockPos p : BlockPos.betweenClosed(a.offset(offset), b.offset(offset))) {
            nether.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
        // the landing's chunk stays loaded for the checks: the move lets go of it when done, and far from players it unloads (its pig too)
        java.util.Set<net.minecraft.world.level.ChunkPos> held = new java.util.HashSet<>();
        for (BlockPos p : new BlockPos[]{a.offset(offset), b.offset(offset), new BlockPos(a.getX(), 0, b.getZ()), new BlockPos(b.getX(), 0, a.getZ())}) {
            held.add(new net.minecraft.world.level.ChunkPos(p));
        }
        held.forEach(c -> nether.setChunkForced(c.x, c.z, true));
        BlockMover m = BlockMover.start(level, box, nether, offset, null, 64, "gametest", null);
        Restorer[] back = new Restorer[1];
        h.startSequence()
                .thenWaitUntil(() -> check(m.finished(), "the move finished"))
                .thenExecute(() -> {
                    check(m.phase() == BlockMover.Phase.DONE, "it moved: " + m.phase() + " " + m.refusal());
                    check(nether.getBlockState(chestThere).is(Blocks.CHEST), "the chest stands in the Nether");
                    check(nether.getBlockEntity(chestThere) instanceof Container c && c.getItem(0).getCount() == 7, "with its 7 diamonds");
                    check(nether.getBlockState(chestThere.east()).is(Blocks.STONE), "and the stone");
                    h.assertBlockPresent(Blocks.AIR, new BlockPos(2, 2, 2));
                    check(!nether.getEntitiesOfClass(Pig.class, new Box(nether.dimension(), chestThere.offset(-1, -1, -1), chestThere.offset(4, 4, 4)).aabb()).isEmpty(),
                            "the pig went too");
                    check(m.journal().toDimension != null, "the journal keeps the landing's world");
                    try {
                        back[0] = Restorer.start(level.getServer(), m.id, 64, "gametest", null);
                    } catch (IOException e) {
                        throw new GameTestAssertException("backup unreadable: " + e);
                    }
                })
                .thenWaitUntil(() -> check(back[0] != null && back[0].finished(), back[0] == null ? "the restore never started" : "still restoring"))
                .thenExecute(() -> {
                    h.assertBlockPresent(Blocks.CHEST, new BlockPos(2, 2, 2));
                    check(((Container) h.getBlockEntity(new BlockPos(2, 2, 2))).getItem(0).getCount() == 7, "the diamonds came back");
                    check(back[0].handlerErrors().isEmpty(), "no handler failed bringing it home from another world: " + back[0].handlerErrors());
                    check(nether.getBlockState(chestThere).isAir(), "the Nether's spot is air again: " + nether.getBlockState(chestThere) + ", restore: "
                            + back[0].phase());
                    h.getLevel().getEntitiesOfClass(Pig.class, box.aabb().inflate(2)).forEach(p -> p.discard());
                    held.forEach(c -> nether.setChunkForced(c.x, c.z, false));
                    Backups.forget(level.getServer(), m.id);
                })
                .thenSucceed();
    }

    /** A formed Plasma Tank and one with a block missing go to another world and come home, each with its plasma. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_plasma_tanks_go_to_another_world_and_back(GameTestHelper h) {
        ServerLevel level = h.getLevel(), nether = level.getServer().getLevel(Level.NETHER);
        BlockPos whole = new BlockPos(1, 1, 1), parted = new BlockPos(5, 1, 5);
        RelocationFollowGameTests.tank(h, whole);
        RelocationFollowGameTests.tank(h, parted);
        h.setBlock(parted, Blocks.AIR); // its lowest corner, by which it is on record
        BlockPos a = h.absolutePos(new BlockPos(1, 1, 1)), b = h.absolutePos(new BlockPos(7, 3, 7));
        Box box = Box.of(level.dimension(), a, b);
        Vec3i offset = new Vec3i(0, 200 - a.getY(), 0);
        for (BlockPos p : BlockPos.betweenClosed(a.offset(offset), b.offset(offset))) {
            nether.setBlock(p, Blocks.AIR.defaultBlockState(), 2); // an earlier run that stopped leaves its blocks there
        }
        java.util.Set<net.minecraft.world.level.ChunkPos> held = new java.util.HashSet<>();
        for (BlockPos p : new BlockPos[]{a, b, new BlockPos(a.getX(), 0, b.getZ()), new BlockPos(b.getX(), 0, a.getZ())}) {
            held.add(new net.minecraft.world.level.ChunkPos(p));
        }
        held.forEach(c -> nether.setChunkForced(c.x, c.z, true));
        java.util.function.BiConsumer<ServerLevel, Vec3i> stand = (at, by) -> {
            check(at.getBlockEntity(h.absolutePos(whole).offset(by)) instanceof com.mrgregles.bsp_core.tank.TankPartBlockEntity t && t.isMaster() && t.pools().total() == 5_000,
                    "the formed tank stands with its plasma in " + at.dimension().location());
            BlockPos corner = h.absolutePos(parted).offset(by);
            at.setBlock(corner, ModBlocks.TANK_CASING.get().defaultBlockState(), 3);
            check(at.getBlockEntity(corner) instanceof com.mrgregles.bsp_core.tank.TankPartBlockEntity t && t.isMaster() && t.pools().total() == 5_000,
                    "the other one forms again with its plasma in " + at.dimension().location());
        };
        BlockMover m = BlockMover.start(level, box, nether, offset, null, 64, "gametest", null);
        Restorer[] back = new Restorer[1];
        h.startSequence()
                .thenWaitUntil(() -> check(m.finished(), "the move finished"))
                .thenExecute(() -> {
                    check(m.phase() == BlockMover.Phase.DONE && m.handlerErrors().isEmpty(), "it moved: " + m.phase() + " " + m.refusal() + " " + m.handlerErrors());
                    stand.accept(nether, offset);
                    nether.setBlock(h.absolutePos(parted).offset(offset), Blocks.AIR.defaultBlockState(), 3); // apart again for the way home
                    check(com.mrgregles.bsp_core.tank.TankLedger.get(level).at(p -> box.contains(p) || box.contains(p.subtract(offset))).getList("Tanks", 10).isEmpty(), "nothing is remembered where it left");
                    try {
                        back[0] = Restorer.start(level.getServer(), m.id, 64, "gametest", null);
                    } catch (IOException e) {
                        throw new GameTestAssertException("backup unreadable: " + e);
                    }
                })
                .thenWaitUntil(() -> check(back[0] != null && back[0].finished(), back[0] == null ? "the restore never started" : "still restoring"))
                .thenExecute(() -> {
                    check(back[0].handlerErrors().isEmpty(), "no handler failed on the way home: " + back[0].handlerErrors());
                    stand.accept(level, Vec3i.ZERO);
                    check(com.mrgregles.bsp_core.tank.TankLedger.get(nether).at(p -> box.contains(p) || box.contains(p.subtract(offset))).getList("Tanks", 10).isEmpty(), "nothing is remembered in the Nether");
                    held.forEach(c -> nether.setChunkForced(c.x, c.z, false));
                    Backups.forget(level.getServer(), m.id);
                })
                .thenSucceed();
    }

    /**
     * RL-A6f, RL-16 S13: with a shape, the neighbour updates run at the shape's own faces, inside its box too: a torch hanging just
     * outside a sphere's edge (inside the sphere's box, off its sides) drops when its block goes, at the old place after the move and at
     * the landing after the restore.
     */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_a_shaped_move_wakes_its_inner_faces(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos core = h.absolutePos(new BlockPos(4, 4, 4));
        Region ball = new Region(Shape.SPHERE, 9, 0, 0, 0, 0, 0); // its box is x, y and z 0 to 8
        Mask mask = new Mask(ball, core, Direction.NORTH);
        Box box = Box.of(level.dimension(), h.absolutePos(new BlockPos(0, 0, 0)), h.absolutePos(new BlockPos(8, 8, 8)));
        // a moved place off the box's sides whose side neighbour, still in the box, is outside the sphere
        BlockPos[] pick = null;
        for (BlockPos p : BlockPos.betweenClosed(box.min().offset(1, 1, 1), box.max().offset(-1, -1, -1))) {
            if (pick == null && mask.test(p)) {
                for (Direction d : Direction.Plane.HORIZONTAL) {
                    BlockPos q = p.relative(d);
                    if (pick == null && !mask.test(q)) {
                        pick = new BlockPos[]{p.immutable(), q.immutable(), new BlockPos(d.getStepX(), 0, d.getStepZ())};
                    }
                }
            }
        }
        check(pick != null, "a sphere of 9 has such a place");
        BlockPos block = pick[0], torchAt = pick[1];
        Direction out = Direction.getNearest(pick[2].getX(), 0, pick[2].getZ());
        var torch = Blocks.WALL_TORCH.defaultBlockState().setValue(net.minecraft.world.level.block.WallTorchBlock.FACING, out);
        for (BlockPos p : BlockPos.betweenClosed(box.min(), box.max().offset(12, 0, 0))) {
            level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
        level.setBlock(block, Blocks.STONE.defaultBlockState(), 3);
        level.setBlock(torchAt, torch, 3);
        Vec3i east = new Vec3i(12, 0, 0);
        BlockMover m = BlockMover.start(level, box, level, east, mask, 64, "gametest", null);
        Restorer[] back = new Restorer[1];
        h.startSequence()
                .thenWaitUntil(() -> check(m.finished() && m.phase() == BlockMover.Phase.DONE, "the move finished"))
                .thenExecute(() -> {
                    check(level.getBlockState(block.offset(east)).is(Blocks.STONE), "the block went");
                    check(level.getBlockState(torchAt).isAir(), "the torch it held dropped: " + level.getBlockState(torchAt));
                    level.setBlock(torchAt.offset(east), torch, 3); // a torch on it at the landing, outside the landing's sphere
                    check(level.getBlockState(torchAt.offset(east)).is(Blocks.WALL_TORCH), "a torch hangs on it at the landing");
                    try {
                        back[0] = Restorer.start(level.getServer(), m.id, 64, "gametest", null);
                    } catch (IOException e) {
                        throw new GameTestAssertException("backup unreadable: " + e);
                    }
                })
                .thenWaitUntil(() -> check(back[0] != null && back[0].finished(), back[0] == null ? "the restore never started" : "still restoring"))
                .thenExecute(() -> {
                    try {
                        check(level.getBlockState(block).is(Blocks.STONE), "the block is home");
                        check(level.getBlockState(torchAt.offset(east)).isAir(), "the landing's torch dropped as its block left: " + level.getBlockState(torchAt.offset(east)));
                    } finally {
                        level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, box.aabb().expandTowards(14, 0, 0).inflate(2)).forEach(e -> e.discard());
                        level.setBlock(block, Blocks.AIR.defaultBlockState(), 2);
                        Backups.forget(level.getServer(), m.id);
                    }
                })
                .thenSucceed();
    }
}
