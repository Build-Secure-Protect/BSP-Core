package com.mrgregles.bsp_core.gametest;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.coin.CoinFactoryBlockEntity;
import com.mrgregles.bsp_core.data.FactoryLedger;
import com.mrgregles.bsp_core.data.TotemLedger;
import com.mrgregles.bsp_core.gametest.RelocationBackupGameTests.Before;
import com.mrgregles.bsp_core.registry.ModBlocks;
import com.mrgregles.bsp_core.relocation.Backups;
import com.mrgregles.bsp_core.relocation.BlockMover;
import com.mrgregles.bsp_core.relocation.Box;
import com.mrgregles.bsp_core.relocation.Capture;
import com.mrgregles.bsp_core.relocation.Freeze;
import com.mrgregles.bsp_core.relocation.RelocationJournal;
import com.mrgregles.bsp_core.relocation.Restorer;
import com.mrgregles.bsp_core.totem.ShatterTotemBlockEntity;
import com.mrgregles.bsp_core.totem.TotemOwner;
import com.mrgregles.bsp_core.totem.TotemUpgrades;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Vec3i;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.util.UUID;

import static com.mrgregles.bsp_core.gametest.RelocationBackupGameTests.BUDGET;
import static com.mrgregles.bsp_core.gametest.RelocationBackupGameTests.CHEST;
import static com.mrgregles.bsp_core.gametest.RelocationBackupGameTests.DOOR;
import static com.mrgregles.bsp_core.gametest.RelocationBackupGameTests.EAST;
import static com.mrgregles.bsp_core.gametest.RelocationBackupGameTests.FURNACE;
import static com.mrgregles.bsp_core.gametest.RelocationBackupGameTests.PILLAR;

/**
 * GameTests for the full rollback of a finished move (vault note "Base Relocation - Full Rollback", FR-2): the base's blocks and
 * contents as they were before the jump, whatever happened to them since; both places saved first; refused when something was built at
 * the old place or the base has jumped again; run again after a stop partway; totems never doubled; our own lists in step.
 */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class RelocationRollbackGameTests {
    private static final String EMPTY = "empty";
    private static final String BATCH = "relocation_rollback";
    /** Air in the base and at the landing. */
    private static final BlockPos FREE = new BlockPos(5, 5, 2);

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new GameTestAssertException(what);
        }
    }

    private static MinecraftServer server(GameTestHelper h) {
        return h.getLevel().getServer();
    }

    private static Restorer rollback(GameTestHelper h, String id, boolean replace) {
        try {
            return Restorer.rollback(server(h), id, BUDGET, "gametest", replace, null);
        } catch (IOException e) {
            throw new GameTestAssertException("backup unreadable: " + e);
        }
    }

    private static BlockMover move(GameTestHelper h, Box from, Vec3i by) {
        return BlockMover.start(h.getLevel(), from, by, BUDGET, "gametest", null);
    }

    private static void moved(BlockMover m) {
        check(m != null && m.finished(), "still moving");
        check(m.phase() == BlockMover.Phase.DONE, "it moved: " + m.phase());
    }

    private static void rolledBack(Restorer r) {
        check(r != null && r.finished(), "still rolling back");
        check(r.phase() == Restorer.Phase.DONE, "it rolled back: " + r.phase() + " " + r.gaveUp());
        check(r.handlerErrors().isEmpty(), "no errors: " + r.handlerErrors());
    }

    /** Raids the base at the landing: emptied, mined, built on, a chest with loot of its own added. */
    private static void raid(GameTestHelper h) {
        ((Container) h.getBlockEntity(CHEST.offset(EAST))).clearContent();
        h.setBlock(FURNACE.offset(EAST), Blocks.AIR);
        h.setBlock(PILLAR.offset(EAST), Blocks.IRON_BLOCK);
        h.setBlock(PILLAR.below().offset(EAST), Blocks.AIR);
        h.setBlock(FREE.offset(EAST), Blocks.CHEST);
        ((Container) h.getBlockEntity(FREE.offset(EAST))).setItem(0, new ItemStack(Items.EMERALD, 9));
        for (BlockPos half : new BlockPos[] {DOOR.offset(EAST), DOOR.above().offset(EAST)}) {
            h.setBlock(half, h.getBlockState(half).setValue(DoorBlock.OPEN, true));
        }
        RelocationBackupGameTests.newDrops(h, new net.minecraft.world.phys.AABB(h.absolutePos(BlockPos.ZERO), h.absolutePos(new BlockPos(24, 9, 24))))
                .forEach(net.minecraft.world.entity.Entity::discard);
    }

    /** The undo copy has the raided base at the landing. */
    private static void undoHoldsTheRaid(GameTestHelper h, Before b, String id) {
        try {
            Capture c = Backups.readBox(server(h), id, Backups.UNDO_LANDING, b.to());
            BlockPos added = h.absolutePos(FREE.offset(EAST)), chest = h.absolutePos(CHEST.offset(EAST));
            int i = b.to().index(added.getX(), added.getY(), added.getZ()), k = b.to().index(chest.getX(), chest.getY(), chest.getZ());
            check(c.state(i).is(Blocks.CHEST) && c.blockEntity(i).getList("Items", 10).getCompound(0).getByte("Count") == 9, "the undo copy has the added chest and its loot");
            check(c.state(k).is(Blocks.CHEST) && c.blockEntity(k).getList("Items", 10).isEmpty(), "and the emptied one");
            Backups.readBox(server(h), id, Backups.UNDO_ORIGIN, b.from());
        } catch (IOException e) {
            throw new GameTestAssertException("undo copy unreadable: " + e);
        }
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_rollback_puts_a_raided_base_back(GameTestHelper h) {
        Before b = RelocationBackupGameTests.build(h);
        BlockMover m = move(h, b.from(), EAST);
        Restorer[] r = new Restorer[1];
        h.startSequence().thenWaitUntil(() -> moved(m)).thenExecute(() -> {
            raid(h);
            r[0] = rollback(h, m.id, false);
        }).thenWaitUntil(() -> rolledBack(r[0])).thenExecute(() -> {
            RelocationBackupGameTests.assertAsBefore(h, b);
            check(r[0].report().kept == 0, "nothing was left: " + r[0].report().kept);
            undoHoldsTheRaid(h, b, m.id);
            RelocationJournal j = Backups.journal(server(h), m.id);
            check(j.state == RelocationJournal.State.RESTORED && j.rollback != null && j.rollback.undoSaved, "the journal says so: " + j.state);
            check(!Freeze.holds(m.id), "both places are free again");
            Backups.forget(server(h), m.id);
        }).thenSucceed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_rollback_asks_before_replacing_a_build(GameTestHelper h) {
        Before b = RelocationBackupGameTests.build(h);
        BlockMover m = move(h, b.from(), EAST);
        Restorer[] r = new Restorer[1];
        h.startSequence().thenWaitUntil(() -> moved(m)).thenExecute(() -> {
            h.setBlock(FREE, Blocks.COBBLESTONE); // where the base had air: it is not as before either
            h.setBlock(CHEST, Blocks.BARREL);
            ((Container) h.getBlockEntity(CHEST)).setItem(0, new ItemStack(Items.EMERALD, 4));
            r[0] = rollback(h, m.id, false);
        }).thenWaitUntil(() -> check(r[0] != null && r[0].finished(), "still deciding")).thenExecute(() -> {
            check(r[0].gaveUp() != null && r[0].gaveUp().startsWith("2 blocks were built"), "refused: " + r[0].gaveUp());
            check(r[0].inTheWay().contains(h.absolutePos(FREE)) && r[0].inTheWay().contains(h.absolutePos(CHEST)), "both places are named: " + r[0].inTheWay());
            h.assertBlockPresent(Blocks.COBBLESTONE, FREE);
            h.assertBlockPresent(Blocks.CHEST, CHEST.offset(EAST));
            RelocationJournal j = Backups.journal(server(h), m.id);
            check(j.state == RelocationJournal.State.DONE && j.rollback == null && !Freeze.holds(m.id), "the move is a finished one still: " + j.state);
            r[0] = rollback(h, m.id, true);
        }).thenWaitUntil(() -> rolledBack(r[0])).thenExecute(() -> {
            RelocationBackupGameTests.assertAsBefore(h, b);
            try {
                Capture c = Backups.readBox(server(h), m.id, Backups.UNDO_ORIGIN, b.from());
                BlockPos at = h.absolutePos(CHEST);
                check(c.blockEntity(b.from().index(at.getX(), at.getY(), at.getZ())).getList("Items", 10).size() == 1, "the undo copy has the barrel's emeralds");
            } catch (IOException e) {
                throw new GameTestAssertException("undo copy unreadable: " + e);
            }
            Backups.forget(server(h), m.id);
        }).thenSucceed();
    }

    /** Sand and gravel that fell in where the base was are ground, like water and grass: replaced without asking and kept in the undo copy. Concrete powder is a build. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_rollback_takes_fallen_sand_for_ground(GameTestHelper h) {
        Before b = RelocationBackupGameTests.build(h);
        BlockMover m = move(h, b.from(), EAST);
        Restorer[] r = new Restorer[1];
        h.startSequence().thenWaitUntil(() -> moved(m)).thenExecute(() -> {
            h.setBlock(new BlockPos(CHEST.getX(), 0, CHEST.getZ()), Blocks.STONE); // the ground under the base
            h.setBlock(new BlockPos(FREE.getX(), 0, FREE.getZ()), Blocks.STONE);
            h.setBlock(CHEST.above(2), Blocks.SAND);
            h.setBlock(CHEST.above(3), Blocks.GRAVEL);
            h.setBlock(FREE, Blocks.RED_CONCRETE_POWDER);
        }).thenIdle(30).thenExecute(() -> {
            check(standing(h, b, Blocks.SAND) == 1 && standing(h, b, Blocks.GRAVEL) == 1 && standing(h, b, Blocks.RED_CONCRETE_POWDER) == 1, "all three came down where the base was");
            r[0] = rollback(h, m.id, false);
        }).thenWaitUntil(() -> check(r[0] != null && r[0].finished(), "still deciding")).thenExecute(() -> {
            check(r[0].gaveUp() != null && r[0].gaveUp().startsWith("1 blocks were built"), "only the concrete powder is in the way: " + r[0].gaveUp());
            BlockPos.betweenClosedStream(b.from().min(), b.from().max()).filter(p -> h.getLevel().getBlockState(p).is(Blocks.RED_CONCRETE_POWDER))
                    .map(BlockPos::immutable).toList().forEach(p -> h.getLevel().setBlockAndUpdate(p, Blocks.AIR.defaultBlockState()));
            r[0] = rollback(h, m.id, false);
        }).thenWaitUntil(() -> rolledBack(r[0])).thenExecute(() -> {
            RelocationBackupGameTests.assertAsBefore(h, b);
            try {
                Capture c = Backups.readBox(server(h), m.id, Backups.UNDO_ORIGIN, b.from());
                int sand = 0;
                for (int i = 0; i < (int) b.from().volume(); i++) {
                    sand += c.state(i).is(Blocks.SAND) || c.state(i).is(Blocks.GRAVEL) ? 1 : 0;
                }
                check(sand == 2, "the undo copy has both: " + sand);
            } catch (IOException e) {
                throw new GameTestAssertException("undo copy unreadable: " + e);
            }
            Backups.forget(server(h), m.id);
        }).thenSucceed();
    }

    /** An ordinary restore takes them for ground too: the base's blocks come home in their place. A build still keeps its block at the landing. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_restore_takes_fallen_sand_for_ground(GameTestHelper h) {
        Before b = RelocationBackupGameTests.build(h);
        BlockMover m = move(h, b.from(), EAST);
        Restorer[] r = new Restorer[1];
        BlockPos fell = FREE.below(3); // where the sand comes to lie; the base has air there
        h.startSequence().thenWaitUntil(() -> moved(m)).thenExecute(() -> {
            h.setBlock(new BlockPos(CHEST.getX(), 0, CHEST.getZ()), Blocks.STONE); // the ground under the base
            h.setBlock(CHEST.above(2), Blocks.SAND);
            h.setBlock(CHEST.above(3), Blocks.GRAVEL);
            h.setBlock(FREE.below(5), Blocks.STONE);
            h.setBlock(FREE, Blocks.SAND);
            h.setBlock(FREE.below(4), Blocks.RED_CONCRETE_POWDER);
            h.setBlock(fell.offset(EAST), Blocks.GOLD_BLOCK); // added at the landing: comes home as well
        }).thenIdle(30).thenExecute(() -> {
            check(standing(h, b, Blocks.SAND) == 2 && standing(h, b, Blocks.GRAVEL) == 1 && standing(h, b, Blocks.RED_CONCRETE_POWDER) == 1, "they lie where the base was");
            h.assertBlockPresent(Blocks.SAND, fell);
            try {
                r[0] = Restorer.start(server(h), m.id, BUDGET, "gametest", null);
            } catch (IOException e) {
                throw new GameTestAssertException("backup unreadable: " + e);
            }
        }).thenWaitUntil(() -> rolledBack(r[0])).thenExecute(() -> {
            check(h.getBlockState(CHEST).is(Blocks.CHEST) && !h.getBlockState(CHEST.offset(EAST)).is(Blocks.CHEST), "the chest is home, not left at the landing");
            check(standing(h, b, Blocks.GRAVEL) == 0, "the gravel made way");
            h.assertBlockPresent(Blocks.RED_CONCRETE_POWDER, FREE.below(4));
            check(h.getBlockState(fell).is(Blocks.GOLD_BLOCK), "what was added comes home in the sand's place: " + h.getBlockState(fell));
            Backups.forget(server(h), m.id);
        }).thenSucceed();
    }

    /** A mod that fails as its blocks are lifted, or as it notes what they had: the move goes on and says so, each error once. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_errors_from_before_the_landing_are_told(GameTestHelper h) {
        Before b = RelocationBackupGameTests.build(h);
        h.setBlock(FREE, Blocks.CHEST); // a second block entity: the same error again
        h.setBlock(FREE.offset(EAST), Blocks.BARREL); // and one the base replaces at the landing
        BlockMover[] m = new BlockMover[1];
        boolean[] back = new boolean[1];
        com.mrgregles.bsp_core.api.BspRelocation.Preview[] seen = new com.mrgregles.bsp_core.api.BspRelocation.Preview[1];
        com.mrgregles.bsp_core.api.BspRelocation.Result[] end = new com.mrgregles.bsp_core.api.BspRelocation.Result[2];
        com.mrgregles.bsp_core.relocation.RelocationHandlers.register(new com.mrgregles.bsp_core.relocation.RelocationHandler() {
            @Override
            public String name() {
                return "GameTest Lifter";
            }

            private boolean mine() {
                return m[0] != null && (!m[0].finished() || back[0]); // for this test's move only: it stays registered, silent
            }

            @Override
            public void beforeRemove(net.minecraft.server.level.ServerLevel l, BlockPos pos, net.minecraft.world.level.block.entity.BlockEntity be) {
                if (mine() && (b.from().contains(pos) || b.to().contains(pos))) {
                    throw new IllegalStateException(!back[0] && b.to().contains(pos) ? "not replaced" : "not lifted");
                }
            }

            @Override
            public net.minecraft.nbt.CompoundTag note(net.minecraft.server.level.ServerLevel l, Box from) {
                if (mine() && from.equals(b.from())) {
                    throw new IllegalStateException("not noted");
                }
                return null;
            }
        });
        h.startSequence().thenIdle(1).thenExecute(() -> m[0] = move(h, b.from(), EAST)).thenWaitUntil(() -> moved(m[0])).thenExecute(() -> {
            String told = String.join(" | ", m[0].handlerErrors());
            check(m[0].handlerErrors().size() == 3 && told.contains("not replaced") && told.contains("GameTest Lifter: ") && told.contains("not lifted") && told.contains("not noted"), "both, once each: " + told);
            String steps = m[0].journal().steps.stream().map(x -> x.note).toList().toString();
            check(steps.contains("not lifted") && steps.contains("not replaced") && steps.contains("not noted"), "the backup's record has them: " + steps);
            com.mrgregles.bsp_core.api.BspRelocation.previewRollback(server(h), m[0].id, false, p -> seen[0] = p);
        }).thenWaitUntil(() -> check(seen[0] != null, "looking")).thenExecute(() -> {
            check(seen[0].lines().stream().anyMatch(l -> l.contains("GameTest Lifter") && l.contains("not lifted")), "staff see what failed in the jump: " + seen[0].lines());
            back[0] = true;
            check(com.mrgregles.bsp_core.api.BspRelocation.rollback(server(h), m[0].id, false, false, "gametest", x -> end[0] = x).ok(), "the rollback starts");
        }).thenWaitUntil(() -> check(end[0] != null, "rolling back")).thenExecute(() -> {
            check(!end[0].ok() && end[0].message().contains("GameTest Lifter: ") && end[0].message().contains("not lifted"), "a rollback tells it: " + end[0]);
            check(end[0].message().indexOf("not lifted") == end[0].message().lastIndexOf("not lifted"), "once: " + end[0]);
            String steps = Backups.journal(server(h), m[0].id).steps.stream().map(x -> x.note).toList().toString();
            check(steps.indexOf("not lifted") != steps.lastIndexOf("not lifted"), "its record has it too: " + steps);
            back[0] = false;
            check(com.mrgregles.bsp_core.api.BspRelocation.rollback(server(h), m[0].id, true, false, "gametest", x -> end[1] = x).ok(), "it is undone");
        }).thenWaitUntil(() -> check(end[1] != null, "undoing")).thenExecute(() -> {
            check(end[1].ok(), "with nothing wrong there is nothing to tell: " + end[1]);
            end[0] = null;
            back[0] = true;
            check(com.mrgregles.bsp_core.api.BspRelocation.restoreThen(server(h), m[0].id, "gametest", x -> end[0] = x).ok(), "an ordinary restore starts");
        }).thenWaitUntil(() -> check(end[0] != null, "restoring")).thenExecute(() -> {
            back[0] = false;
            check(!end[0].ok() && end[0].message().contains("not lifted"), "a restore tells it: " + end[0]);
            Backups.forget(server(h), m[0].id);
            m[0] = null;
        }).thenSucceed();
    }

    private static long standing(GameTestHelper h, Before b, net.minecraft.world.level.block.Block block) {
        return BlockPos.betweenClosedStream(b.from().min(), b.from().max()).filter(p -> h.getLevel().getBlockState(p).is(block)).count();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_rollback_without_an_undo_copy_changes_nothing(GameTestHelper h) {
        Before b = RelocationBackupGameTests.build(h);
        BlockMover m = move(h, b.from(), EAST);
        Restorer[] r = new Restorer[1];
        h.startSequence().thenWaitUntil(() -> moved(m)).thenExecute(() -> {
            raid(h);
            h.setBlock(FREE, Blocks.COBBLESTONE);
            BlockMover.SPOIL_FOR_TEST.put("rollback " + m.id, p -> {
                try {
                    java.nio.file.Files.write(p, new byte[] {1, 2, 3});
                } catch (IOException e) {
                    throw new java.io.UncheckedIOException(e);
                }
            });
            r[0] = rollback(h, m.id, true);
        }).thenWaitUntil(() -> check(r[0] != null && r[0].finished(), "still deciding")).thenExecute(() -> {
            check(r[0].gaveUp() != null && r[0].gaveUp().contains("could not be saved"), "it gave up: " + r[0].gaveUp());
            h.assertBlockPresent(Blocks.COBBLESTONE, FREE);
            h.assertBlockPresent(Blocks.AIR, CHEST);
            h.assertBlockPresent(Blocks.IRON_BLOCK, PILLAR.offset(EAST));
            check(Backups.journal(server(h), m.id).state == RelocationJournal.State.DONE && !Freeze.holds(m.id), "as if it never began");
            check(!java.nio.file.Files.exists(Backups.dir(server(h), m.id).resolve(Backups.UNDO_ORIGIN)), "no half undo copy is left");
            Backups.forget(server(h), m.id);
        }).thenSucceed();
    }

    /** Stopped partway: both places stay held, and even a plain restore goes on with the rollback, keeping the first undo copy. */
    @GameTest(template = EMPTY, batch = "relocation_rollback_stopped", timeoutTicks = 1500)
    public static void relocation_rollback_goes_on_after_a_stop(GameTestHelper h) {
        Before b = RelocationBackupGameTests.build(h);
        BlockMover m = move(h, b.from(), EAST);
        Restorer[] r = new Restorer[1];
        h.startSequence().thenWaitUntil(() -> moved(m)).thenExecute(() -> {
            raid(h);
            Restorer.failAtForTest = Restorer.Phase.LANDING;
            r[0] = rollback(h, m.id, false);
        }).thenWaitUntil(() -> check(r[0] != null && r[0].finished(), "still rolling back")).thenExecute(() -> {
            Restorer.failAtForTest = null;
            check(r[0].phase() == Restorer.Phase.FAILED && r[0].gaveUp() == null && Freeze.holds(m.id), "it stopped partway and holds both places");
            Freeze.release(m.id); // a restart
            check(Backups.startupCheck(server(h), m.id::equals).size() == 1 && Freeze.holds(m.id), "held again at start-up");
            try {
                r[0] = Restorer.start(server(h), m.id, BUDGET, "gametest", null);
            } catch (IOException e) {
                throw new GameTestAssertException("backup unreadable: " + e);
            }
        }).thenWaitUntil(() -> rolledBack(r[0])).thenExecute(() -> {
            RelocationBackupGameTests.assertAsBefore(h, b);
            undoHoldsTheRaid(h, b, m.id);
            Backups.forget(server(h), m.id);
        }).thenSucceed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 900)
    public static void relocation_rollback_takes_the_newest_jump_first(GameTestHelper h) {
        Before b = RelocationBackupGameTests.build(h);
        BlockMover first = move(h, b.from(), EAST);
        BlockMover[] second = new BlockMover[1];
        Restorer[] r = new Restorer[1];
        h.startSequence().thenWaitUntil(() -> moved(first))
                .thenExecute(() -> second[0] = move(h, b.to(), new Vec3i(0, 0, 12)))
                .thenWaitUntil(() -> moved(second[0]))
                .thenExecute(() -> {
                    String why = Restorer.rollbackRefusal(server(h), first.id);
                    check(why != null && why.contains(second[0].id), "the newer jump is named: " + why);
                    r[0] = rollback(h, second[0].id, false);
                })
                .thenWaitUntil(() -> rolledBack(r[0]))
                .thenExecute(() -> r[0] = rollback(h, first.id, false))
                .thenWaitUntil(() -> rolledBack(r[0]))
                .thenExecute(() -> {
                    RelocationBackupGameTests.assertAsBefore(h, b);
                    Backups.forget(server(h), first.id);
                    Backups.forget(server(h), second[0].id);
                }).thenSucceed();
    }

    private static ShatterTotemBlockEntity totem(GameTestHelper h, BlockPos at, UUID owner) {
        h.setBlock(at, ModBlocks.SHATTER_TOTEM.get());
        ShatterTotemBlockEntity t = (ShatterTotemBlockEntity) h.getBlockEntity(at);
        t.setOwner(new TotemOwner(owner, "Tester"));
        TotemLedger.get(server(h)).recordPlaced(owner, global(h, at));
        return t;
    }

    private static GlobalPos global(GameTestHelper h, BlockPos at) {
        return GlobalPos.of(h.getLevel().dimension(), h.absolutePos(at));
    }

    /** One totem stays with the base and was upgraded since, one was taken: the first comes home as it is, the second is not made again. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_rollback_never_doubles_a_totem(GameTestHelper h) {
        RelocationTestTeams.roof(h);
        UUID stays = UUID.randomUUID(), taken = UUID.randomUUID(), stranger = UUID.randomUUID();
        BlockPos a = new BlockPos(2, 2, 2), c = new BlockPos(5, 2, 5);
        totem(h, a, stays);
        totem(h, c, taken);
        Box box = Box.of(h.getLevel().dimension(), h.absolutePos(new BlockPos(1, 1, 1)), h.absolutePos(new BlockPos(6, 5, 6)));
        BlockMover m = move(h, box, EAST);
        Restorer[] r = new Restorer[1];
        TotemLedger ledger = TotemLedger.get(server(h));
        h.startSequence().thenWaitUntil(() -> moved(m)).thenExecute(() -> {
            check(ledger.ownerAt(global(h, a.offset(EAST))) != null, "the totems went with the base");
            ((ShatterTotemBlockEntity) h.getBlockEntity(a.offset(EAST))).setUpgradeLevel(TotemUpgrades.Buff.OUTPUT, 2);
            h.setBlock(c.offset(EAST), Blocks.AIR);
            ledger.recordRemoved(global(h, c.offset(EAST)));
            totem(h, c.offset(EAST), stranger); // another team's, on the very spot
            r[0] = rollback(h, m.id, true);
        }).thenWaitUntil(() -> check(r[0] != null && r[0].finished(), "still deciding")).thenExecute(() -> {
            check(r[0].gaveUp() != null && r[0].gaveUp().contains("Shatter Totem") && r[0].inTheWay().contains(h.absolutePos(c.offset(EAST))),
                    "a stranger's totem is never taken away: " + r[0].gaveUp());
            check(stranger.equals(ledger.ownerAt(global(h, c.offset(EAST)))), "it still stands");
            h.setBlock(c.offset(EAST), Blocks.AIR);
            ledger.recordRemoved(global(h, c.offset(EAST)));
            r[0] = rollback(h, m.id, false);
        }).thenWaitUntil(() -> rolledBack(r[0])).thenExecute(() -> {
            check(h.getBlockEntity(a) instanceof ShatterTotemBlockEntity t && t.getUpgradeLevel(TotemUpgrades.Buff.OUTPUT) == 2, "the totem came home with its upgrade");
            check(stays.equals(ledger.ownerAt(global(h, a))) && ledger.placedFor(stays).size() == 1, "listed once, at home: " + ledger.placedFor(stays));
            h.assertBlockPresent(Blocks.AIR, a.offset(EAST));
            h.assertBlockPresent(Blocks.AIR, c);
            check(ledger.placedFor(taken).isEmpty(), "the taken one is not listed");
            check(r[0].report().kept == 1, "and the report names its place: " + r[0].report().kept);
            h.setBlock(a, Blocks.AIR);
            ledger.recordRemoved(global(h, a));
            Backups.forget(server(h), m.id);
        }).thenSucceed();
    }

    /** A Coin Factory broken since is in our list again, and one placed since leaves it. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_rollback_keeps_our_lists_in_step(GameTestHelper h) {
        RelocationTestTeams.roof(h);
        var owner = MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        BlockPos a = new BlockPos(2, 2, 2), added = new BlockPos(17, 2, 5);
        h.setBlock(a, ModBlocks.COIN_FACTORY.get());
        ((CoinFactoryBlockEntity) h.getBlockEntity(a)).setOwner(owner);
        Box box = Box.of(h.getLevel().dimension(), h.absolutePos(new BlockPos(1, 1, 1)), h.absolutePos(new BlockPos(6, 5, 6)));
        BlockMover m = move(h, box, EAST);
        Restorer[] r = new Restorer[1];
        FactoryLedger ledger = FactoryLedger.get(server(h));
        h.startSequence().thenWaitUntil(() -> moved(m)).thenExecute(() -> {
            h.setBlock(a.offset(EAST), Blocks.AIR);
            h.setBlock(added, ModBlocks.COIN_FACTORY.get());
            ((CoinFactoryBlockEntity) h.getBlockEntity(added)).setOwner(owner);
            check(ledger.all().get(owner.getUUID()).equals(java.util.Set.of(global(h, added))), "broken and placed: " + ledger.all().get(owner.getUUID()));
            r[0] = rollback(h, m.id, false);
        }).thenWaitUntil(() -> rolledBack(r[0])).thenExecute(() -> {
            h.assertBlockPresent(ModBlocks.COIN_FACTORY.get(), a);
            h.assertBlockPresent(Blocks.AIR, added);
            check(ledger.all().get(owner.getUUID()).equals(java.util.Set.of(global(h, a))), "only the base's own is listed: " + ledger.all().get(owner.getUUID()));
            h.setBlock(a, Blocks.AIR);
            Backups.forget(server(h), m.id);
        }).thenSucceed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_rollback_from_another_world(GameTestHelper h) {
        RelocationTestTeams.roof(h);
        ServerLevel level = h.getLevel(), nether = server(h).getLevel(Level.NETHER);
        BlockPos chest = new BlockPos(2, 2, 2);
        h.setBlock(chest, Blocks.CHEST);
        ((Container) h.getBlockEntity(chest)).setItem(0, new ItemStack(Items.DIAMOND, 7));
        h.setBlock(chest.east(), Blocks.STONE);
        BlockPos a = h.absolutePos(chest), z = h.absolutePos(new BlockPos(4, 4, 4));
        Vec3i up = new Vec3i(0, 200 - a.getY(), 0); // above the Nether's roof, in open air
        java.util.Set<net.minecraft.world.level.ChunkPos> held = new java.util.HashSet<>();
        for (BlockPos p : BlockPos.betweenClosed(a.offset(up), z.offset(up))) {
            nether.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
            held.add(new net.minecraft.world.level.ChunkPos(p));
        }
        held.forEach(c -> nether.setChunkForced(c.x, c.z, true));
        BlockMover m = BlockMover.start(level, Box.of(level.dimension(), a, z), nether, up, null, 64, "gametest", null);
        Restorer[] r = new Restorer[1];
        h.startSequence().thenWaitUntil(() -> moved(m)).thenExecute(() -> {
            ((Container) nether.getBlockEntity(a.offset(up))).clearContent();
            nether.setBlock(a.east().offset(up), Blocks.AIR.defaultBlockState(), 2);
            nether.setBlock(a.above().offset(up), Blocks.GOLD_BLOCK.defaultBlockState(), 2);
            r[0] = rollback(h, m.id, false);
        }).thenWaitUntil(() -> rolledBack(r[0])).thenExecute(() -> {
            check(((Container) h.getBlockEntity(chest)).getItem(0).getCount() == 7, "the emptied chest has its diamonds");
            h.assertBlockPresent(Blocks.STONE, chest.east());
            for (BlockPos p : BlockPos.betweenClosed(a.offset(up), z.offset(up))) {
                check(nether.getBlockState(p).isAir(), "the Nether is as it was: " + nether.getBlockState(p));
            }
            r[0] = undo(h, m.id, false);
        }).thenWaitUntil(() -> rolledBack(r[0])).thenExecute(() -> {
            check(((Container) nether.getBlockEntity(a.offset(up))).isEmpty() && nether.getBlockState(a.above().offset(up)).is(Blocks.GOLD_BLOCK), "undone: the raided base is in the Nether again");
            for (BlockPos p : BlockPos.betweenClosed(a, z)) {
                check(level.getBlockState(p).isAir(), "and its old place is empty: " + level.getBlockState(p));
            }
            held.forEach(c -> nether.setChunkForced(c.x, c.z, false));
            Backups.forget(server(h), m.id);
        }).thenSucceed();
    }

    private static <T extends net.minecraft.world.entity.Entity> T only(GameTestHelper h, Class<T> type, String tag) {
        var all = h.getLevel().getEntitiesOfClass(type, new net.minecraft.world.phys.AABB(h.absolutePos(new BlockPos(-2, 0, -2)), h.absolutePos(new BlockPos(26, 12, 26))),
                e -> e.isAlive() && e.getTags().contains(tag));
        check(all.size() == 1, "one " + type.getSimpleName() + ", not " + all.size());
        return all.get(0);
    }

    private static Box small(GameTestHelper h) {
        for (int x = 0; x <= 23; x++) {
            for (int z = 0; z <= 23; z++) {
                h.setBlock(new BlockPos(x, 9, z), Blocks.BARRIER);
                h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
            }
        }
        return Box.of(h.getLevel().dimension(), h.absolutePos(new BlockPos(1, 2, 1)), h.absolutePos(new BlockPos(6, 6, 6)));
    }

    /** FR-3: killed, hurt, led away or emptied since: every mob, frame and cart is back as it was, once. A stranger's cow stays where it is. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_rollback_brings_the_mobs_back_as_they_were(GameTestHelper h) {
        Box box = small(h);
        String tag = "bsp_rollback_" + UUID.randomUUID();
        var killed = h.spawn(net.minecraft.world.entity.EntityType.PIG, new BlockPos(2, 2, 2));
        var led = h.spawn(net.minecraft.world.entity.EntityType.SHEEP, new BlockPos(4, 2, 2));
        var cart = h.spawn(net.minecraft.world.entity.EntityType.CHEST_MINECART, new BlockPos(2, 2, 5));
        cart.setItem(0, new ItemStack(Items.DIAMOND, 6));
        h.setBlock(new BlockPos(5, 3, 5), Blocks.STONE);
        var frame = new net.minecraft.world.entity.decoration.ItemFrame(h.getLevel(), h.absolutePos(new BlockPos(5, 3, 4)), net.minecraft.core.Direction.NORTH);
        frame.setItem(new ItemStack(Items.EMERALD), false);
        h.getLevel().addFreshEntity(frame);
        for (var e : java.util.List.of(killed, led, cart, frame)) {
            e.addTag(tag);
            if (e instanceof net.minecraft.world.entity.Mob mob) {
                mob.setNoAi(true);
                mob.setPersistenceRequired();
            }
        }
        killed.setHealth(4);
        var pigAt = killed.position();
        var sheepAt = led.position();
        BlockMover m = move(h, box, EAST);
        Restorer[] r = new Restorer[1];
        h.startSequence().thenWaitUntil(() -> moved(m)).thenExecute(() -> {
            only(h, net.minecraft.world.entity.animal.Pig.class, tag).discard();
            var sheep = only(h, net.minecraft.world.entity.animal.Sheep.class, tag);
            sheep.setSheared(true);
            var out = h.absolutePos(new BlockPos(12, 2, 20)); // led out of the base
            sheep.teleportTo(out.getX() + .5, out.getY(), out.getZ() + .5);
            only(h, net.minecraft.world.entity.vehicle.MinecartChest.class, tag).setItem(0, new ItemStack(Items.DIRT, 3));
            only(h, net.minecraft.world.entity.decoration.ItemFrame.class, tag).setItem(ItemStack.EMPTY);
            var cow = h.spawn(net.minecraft.world.entity.EntityType.COW, new BlockPos(16, 2, 3));
            cow.setNoAi(true);
            cow.addTag(tag);
            r[0] = rollback(h, m.id, false);
        }).thenWaitUntil(() -> rolledBack(r[0])).thenExecute(() -> {
            var pig = only(h, net.minecraft.world.entity.animal.Pig.class, tag);
            check(pig.getHealth() == 4 && pig.position().distanceTo(pigAt) < .1, "the killed pig is back where it stood, as hurt as it was: " + pig.getHealth() + " " + pig.position());
            var sheep = only(h, net.minecraft.world.entity.animal.Sheep.class, tag);
            check(!sheep.isSheared() && sheep.position().distanceTo(sheepAt) < .1, "the sheep is home with its wool: " + sheep.position());
            var chest = only(h, net.minecraft.world.entity.vehicle.MinecartChest.class, tag);
            check(chest.getItem(0).is(Items.DIAMOND) && chest.getItem(0).getCount() == 6, "the cart has its diamonds: " + chest.getItem(0));
            var back = only(h, net.minecraft.world.entity.decoration.ItemFrame.class, tag);
            check(back.getItem().is(Items.EMERALD) && back.getPos().equals(h.absolutePos(new BlockPos(5, 3, 4))), "the frame hangs at home with its emerald");
            var cow = only(h, net.minecraft.world.entity.animal.Cow.class, tag);
            check(cow.getX() > h.absolutePos(new BlockPos(12, 0, 0)).getX(), "the stranger's cow stays at the landing");
            check(RelocationBackupGameTests.newDrops(h, box.aabb().minmax(m.to.aabb()).inflate(1)).isEmpty(), "nothing was spilt");
            try {
                java.nio.file.Path p = Backups.dir(server(h), m.id).resolve(Backups.UNDO_ENTITIES);
                var undo = net.minecraft.nbt.NbtIo.readCompressed(p.toFile()).getList("Entities", 10);
                check(undo.size() == 4 && undo.toString().contains("minecraft:dirt") && undo.stream().anyMatch(t -> ((net.minecraft.nbt.CompoundTag) t).getBoolean("Sheared")),
                        "the undo copy has the cart with its dirt, the frame, the cow and the shorn sheep: " + undo.size());
            } catch (IOException e) {
                throw new GameTestAssertException("undo copy unreadable: " + e);
            }
            h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.Entity.class, box.aabb().inflate(30, 10, 30), e -> e.getTags().contains(tag)).forEach(net.minecraft.world.entity.Entity::discard);
            Backups.forget(server(h), m.id);
        }).thenSucceed();
    }

    /** FR-3: players in the base come home to a safe spot with all they have; one at the old place is not walled in; a broken bed is a spawn again. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_rollback_brings_players_home_safely(GameTestHelper h) {
        Box box = small(h);
        BlockPos wall = new BlockPos(3, 2, 3), bed = new BlockPos(5, 2, 5);
        h.setBlock(wall, Blocks.STONE);
        h.setBlock(wall.above(), Blocks.STONE);
        h.setBlock(bed, Blocks.RED_BED.defaultBlockState().setValue(net.minecraft.world.level.block.BedBlock.FACING, net.minecraft.core.Direction.WEST));
        h.setBlock(bed.west(), Blocks.RED_BED.defaultBlockState().setValue(net.minecraft.world.level.block.BedBlock.FACING, net.minecraft.core.Direction.WEST)
                .setValue(net.minecraft.world.level.block.BedBlock.PART, net.minecraft.world.level.block.state.properties.BedPart.HEAD));
        var inside = MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        var atOld = MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        inside.setRespawnPosition(h.getLevel().dimension(), h.absolutePos(bed.west()), 0, false, false);
        BlockMover m = move(h, box, EAST);
        Restorer[] r = new Restorer[1];
        h.startSequence().thenWaitUntil(() -> moved(m)).thenExecute(() -> {
            com.mrgregles.bsp_core.relocation.SpawnPoints.atLogin(inside); // a test player is on no player list: as if they had joined
            check(h.absolutePos(bed.west().offset(EAST)).equals(inside.getRespawnPosition()), "the spawn point went with the bed");
            h.getLevel().addNewPlayer(inside);
            h.getLevel().addNewPlayer(atOld);
            h.setBlock(wall.offset(EAST), Blocks.AIR);
            h.setBlock(wall.above().offset(EAST), Blocks.AIR);
            h.setBlock(bed.offset(EAST), Blocks.AIR);
            h.setBlock(bed.west().offset(EAST), Blocks.AIR);
            var a = net.minecraft.world.phys.Vec3.atBottomCenterOf(h.absolutePos(wall.offset(EAST))); // where a wall was mined
            inside.teleportTo(h.getLevel(), a.x, a.y, a.z, 0, 0);
            var b = net.minecraft.world.phys.Vec3.atBottomCenterOf(h.absolutePos(wall));
            atOld.teleportTo(h.getLevel(), b.x, b.y, b.z, 0, 0);
            inside.getInventory().add(new ItemStack(Items.DIAMOND, 11));
            inside.setHealth(7);
            r[0] = rollback(h, m.id, false);
        }).thenWaitUntil(() -> rolledBack(r[0])).thenExecute(() -> {
            for (var p : new net.minecraft.server.level.ServerPlayer[] {inside, atOld}) {
                check(p.position().distanceTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(h.absolutePos(wall))) < 4, "at home, near where they stood: " + p.position());
                check(h.getLevel().noCollision(p, p.getBoundingBox()) && !h.getLevel().noCollision(p, p.getBoundingBox().move(0, -1, 0)), "in the open, on the floor: " + p.position());
            }
            check(inside.getHealth() == 7 && inside.getInventory().countItem(Items.DIAMOND) == 11, "with their health and their diamonds");
            h.assertBlockPresent(Blocks.RED_BED, bed.west());
            com.mrgregles.bsp_core.relocation.SpawnPoints.atLogin(inside);
            check(h.absolutePos(bed.west()).equals(inside.getRespawnPosition()), "the bed broken at the landing is their spawn at home: " + inside.getRespawnPosition());
            inside.discard();
            atOld.discard();
            Backups.forget(server(h), m.id);
        }).thenSucceed();
    }

    // ------------------------------------------------------------------ FR-4: undoing a rollback

    private static Restorer undo(GameTestHelper h, String id, boolean replace) {
        try {
            return Restorer.undo(server(h), id, BUDGET, "gametest", replace, null);
        } catch (IOException e) {
            throw new GameTestAssertException("undo copy unreadable: " + e);
        }
    }

    /** Every block of both places with its data. */
    private static java.util.Map<BlockPos, String> picture(GameTestHelper h, Before b) {
        java.util.Map<BlockPos, String> out = new java.util.HashMap<>();
        for (Box box : new Box[] {b.from(), b.to()}) {
            for (BlockPos p : BlockPos.betweenClosed(box.min(), box.max())) {
                var be = h.getLevel().getBlockEntity(p);
                out.put(p.immutable(), h.getLevel().getBlockState(p) + (be == null ? "" : " " + be.saveWithFullMetadata()));
            }
        }
        return out;
    }

    private static void same(java.util.Map<BlockPos, String> was, java.util.Map<BlockPos, String> now) {
        was.forEach((p, w) -> check(w.equals(now.get(p)), "at " + p.toShortString() + " " + now.get(p) + ", was " + w));
    }

    /** A raided base, its old place built over: rolled back, used at home, undone: all as the raid left it. Then it can be rolled back again. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 900)
    public static void relocation_rollback_can_be_undone(GameTestHelper h) {
        Before b = RelocationBackupGameTests.build(h);
        BlockMover m = move(h, b.from(), EAST);
        Restorer[] r = new Restorer[1];
        java.util.Map<BlockPos, String> raided = new java.util.HashMap<>();
        BlockPos pigOut = new BlockPos(12, 2, 20);
        h.startSequence().thenWaitUntil(() -> moved(m)).thenExecute(() -> {
            check(Restorer.undoRefusal(server(h), m.id) != null, "nothing to undo yet");
            raid(h);
            h.setBlock(CHEST, Blocks.BARREL);
            ((Container) h.getBlockEntity(CHEST)).setItem(0, new ItemStack(Items.EMERALD, 4));
            var pig = only(h, net.minecraft.world.entity.animal.Pig.class, b.pigTag());
            pig.setHealth(3);
            var at = net.minecraft.world.phys.Vec3.atBottomCenterOf(h.absolutePos(pigOut));
            h.setBlock(pigOut.below(), Blocks.STONE);
            pig.teleportTo(at.x, at.y, at.z);
            raided.putAll(picture(h, b));
            r[0] = rollback(h, m.id, true);
        }).thenWaitUntil(() -> rolledBack(r[0])).thenExecute(() -> {
            RelocationBackupGameTests.assertAsBefore(h, b);
            ((Container) h.getBlockEntity(CHEST)).setItem(9, new ItemStack(Items.APPLE, 2)); // used since: in the copy made before the undo
            check(Restorer.undoRefusal(server(h), m.id) == null, "it can be undone: " + Restorer.undoRefusal(server(h), m.id));
            r[0] = undo(h, m.id, false);
        }).thenWaitUntil(() -> rolledBack(r[0])).thenExecute(() -> {
            same(raided, picture(h, b));
            var pig = only(h, net.minecraft.world.entity.animal.Pig.class, b.pigTag());
            check(pig.getHealth() == 3 && pig.blockPosition().equals(h.absolutePos(pigOut)), "the pig is where it had been led, as hurt: " + pig.getHealth() + " " + pig.blockPosition());
            RelocationJournal j = Backups.journal(server(h), m.id);
            check(j.state == RelocationJournal.State.DONE && !Freeze.holds(m.id), "a finished move again: " + j.state);
            check(Restorer.undoRefusal(server(h), m.id) != null, "and not undone twice");
            try {
                Capture c = Backups.readBox(server(h), m.id, Backups.REDO_ORIGIN, b.from());
                BlockPos at = h.absolutePos(CHEST);
                check(c.blockEntity(b.from().index(at.getX(), at.getY(), at.getZ())).toString().contains("minecraft:apple"), "what was put in the chest since is in the copy");
            } catch (IOException e) {
                throw new GameTestAssertException("copy unreadable: " + e);
            }
            r[0] = rollback(h, m.id, true);
        }).thenWaitUntil(() -> rolledBack(r[0])).thenExecute(() -> {
            RelocationBackupGameTests.assertAsBefore(h, b);
            check(Backups.journal(server(h), m.id).state == RelocationJournal.State.RESTORED, "rolled back again");
            Backups.forget(server(h), m.id);
        }).thenSucceed();
    }

    /** A mob dead as the rollback began, made again by it, is gone again; one that was at the landing stands there once. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 900)
    public static void relocation_undo_leaves_no_second_mob(GameTestHelper h) {
        Before b = RelocationBackupGameTests.build(h);
        BlockMover m = move(h, b.from(), EAST);
        Restorer[] r = new Restorer[1];
        String tag = "bsp_undo_" + UUID.randomUUID();
        h.startSequence().thenWaitUntil(() -> moved(m)).thenExecute(() -> {
            only(h, net.minecraft.world.entity.animal.Pig.class, b.pigTag()).discard();
            var cow = h.spawn(net.minecraft.world.entity.EntityType.COW, new BlockPos(15, 2, 4));
            cow.setNoAi(true);
            cow.addTag(tag);
            r[0] = rollback(h, m.id, false);
        }).thenWaitUntil(() -> rolledBack(r[0])).thenExecute(() -> {
            only(h, net.minecraft.world.entity.animal.Pig.class, b.pigTag());
            r[0] = undo(h, m.id, false);
        }).thenWaitUntil(() -> rolledBack(r[0])).thenExecute(() -> {
            check(h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.animal.Pig.class, b.from().aabb().minmax(b.to().aabb()).inflate(3), p -> p.getTags().contains(b.pigTag())).isEmpty(),
                    "the pig was dead then, and is again");
            only(h, net.minecraft.world.entity.animal.Cow.class, tag).discard();
            Backups.forget(server(h), m.id);
        }).thenSucceed();
    }

    /** Refused when something was built at the landing since, or the base jumped since; nothing changes when both places can't be saved. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1200)
    public static void relocation_undo_asks_and_refuses_as_a_rollback(GameTestHelper h) {
        Before b = RelocationBackupGameTests.build(h);
        h.setBlock(new BlockPos(16, 5, 5), Blocks.STONE); // the landing's own ground, where the base has air
        BlockMover m = move(h, b.from(), EAST);
        BlockMover[] later = new BlockMover[1];
        Restorer[] r = new Restorer[1];
        BlockPos built = FREE.offset(EAST);
        h.startSequence().thenWaitUntil(() -> moved(m)).thenExecute(() -> r[0] = rollback(h, m.id, false))
                .thenWaitUntil(() -> rolledBack(r[0])).thenExecute(() -> {
            h.setBlock(built, Blocks.COBBLESTONE);
            r[0] = undo(h, m.id, false);
        }).thenWaitUntil(() -> check(r[0] != null && r[0].finished(), "still deciding")).thenExecute(() -> {
            check(r[0].gaveUp() != null && r[0].gaveUp().startsWith("1 blocks were built at the landing") && r[0].inTheWay().equals(java.util.List.of(h.absolutePos(built))),
                    "the build is named, the stone that always stood there is not: " + r[0].gaveUp());
            BlockMover.SPOIL_FOR_TEST.put("rollback " + m.id, p -> {
                try {
                    java.nio.file.Files.write(p, new byte[] {1, 2, 3});
                } catch (IOException e) {
                    throw new java.io.UncheckedIOException(e);
                }
            });
            r[0] = undo(h, m.id, true);
        }).thenWaitUntil(() -> check(r[0] != null && r[0].finished(), "still deciding")).thenExecute(() -> {
            check(r[0].gaveUp() != null && r[0].gaveUp().contains("could not be saved"), "no copy, no undo: " + r[0].gaveUp());
            h.assertBlockPresent(Blocks.COBBLESTONE, built);
            h.assertBlockPresent(Blocks.CHEST, CHEST);
            RelocationJournal j = Backups.journal(server(h), m.id);
            check(j.state == RelocationJournal.State.RESTORED && j.rollback != null && !j.rollback.undoing && !Freeze.holds(m.id), "rolled back still: " + j.state);
            later[0] = move(h, b.from(), new Vec3i(0, 0, 12));
        }).thenWaitUntil(() -> moved(later[0])).thenExecute(() -> {
            String why = Restorer.undoRefusal(server(h), m.id);
            check(why != null && why.contains(later[0].id), "the later jump is named: " + why);
            r[0] = rollback(h, later[0].id, false);
        }).thenWaitUntil(() -> rolledBack(r[0])).thenExecute(() -> {
            check(Restorer.undoRefusal(server(h), m.id) != null, "a rollback since counts too");
            Backups.forget(server(h), later[0].id);
            r[0] = undo(h, m.id, true);
        }).thenWaitUntil(() -> rolledBack(r[0])).thenExecute(() -> {
            h.assertBlockPresent(Blocks.AIR, built);
            h.assertBlockPresent(Blocks.CHEST, CHEST.offset(EAST));
            h.assertBlockPresent(Blocks.AIR, CHEST);
            Backups.forget(server(h), m.id);
        }).thenSucceed();
    }

    /** Stopped partway: held, and a plain restore goes on with the undo. */
    @GameTest(template = EMPTY, batch = "relocation_undo_stopped", timeoutTicks = 900)
    public static void relocation_undo_goes_on_after_a_stop(GameTestHelper h) {
        Before b = RelocationBackupGameTests.build(h);
        BlockMover m = move(h, b.from(), EAST);
        Restorer[] r = new Restorer[1];
        java.util.Map<BlockPos, String> raided = new java.util.HashMap<>();
        h.startSequence().thenWaitUntil(() -> moved(m)).thenExecute(() -> {
            raid(h);
            raided.putAll(picture(h, b));
            r[0] = rollback(h, m.id, false);
        }).thenWaitUntil(() -> rolledBack(r[0])).thenExecute(() -> {
            Restorer.failAtForTest = Restorer.Phase.LANDING;
            r[0] = undo(h, m.id, false);
        }).thenWaitUntil(() -> check(r[0] != null && r[0].finished(), "still undoing")).thenExecute(() -> {
            Restorer.failAtForTest = null;
            check(r[0].phase() == Restorer.Phase.FAILED && r[0].gaveUp() == null && Freeze.holds(m.id), "it stopped partway and holds both places");
            Freeze.release(m.id); // a restart
            check(Backups.startupCheck(server(h), m.id::equals).size() == 1, "held again at start-up");
            check(Restorer.rollbackRefusal(server(h), m.id) != null, "no rollback in between");
            try {
                r[0] = Restorer.start(server(h), m.id, BUDGET, "gametest", null);
            } catch (IOException e) {
                throw new GameTestAssertException("undo copy unreadable: " + e);
            }
        }).thenWaitUntil(() -> rolledBack(r[0])).thenExecute(() -> {
            same(raided, picture(h, b));
            only(h, net.minecraft.world.entity.animal.Pig.class, b.pigTag());
            check(Backups.journal(server(h), m.id).state == RelocationJournal.State.DONE, "a finished move again");
            Backups.forget(server(h), m.id);
        }).thenSucceed();
    }

    /** Undone, a totem goes along as it stands and one taken since is not made again; our lists follow, builds at the old place too. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 900)
    public static void relocation_undo_keeps_totems_and_lists_in_step(GameTestHelper h) {
        RelocationTestTeams.roof(h);
        UUID stays = UUID.randomUUID(), taken = UUID.randomUUID();
        var owner = MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        BlockPos a = new BlockPos(2, 2, 2), c = new BlockPos(5, 2, 5), f = new BlockPos(2, 2, 5), built = new BlockPos(5, 2, 2);
        totem(h, a, stays);
        totem(h, c, taken);
        h.setBlock(f, ModBlocks.COIN_FACTORY.get());
        ((CoinFactoryBlockEntity) h.getBlockEntity(f)).setOwner(owner);
        Box box = Box.of(h.getLevel().dimension(), h.absolutePos(new BlockPos(1, 1, 1)), h.absolutePos(new BlockPos(6, 5, 6)));
        BlockMover m = move(h, box, EAST);
        Restorer[] r = new Restorer[1];
        TotemLedger ledger = TotemLedger.get(server(h));
        FactoryLedger factories = FactoryLedger.get(server(h));
        h.startSequence().thenWaitUntil(() -> moved(m)).thenExecute(() -> {
            h.setBlock(f.offset(EAST), Blocks.AIR); // broken at the landing
            h.setBlock(built, ModBlocks.COIN_FACTORY.get()); // and one built at the old place
            ((CoinFactoryBlockEntity) h.getBlockEntity(built)).setOwner(owner);
            r[0] = rollback(h, m.id, true);
        }).thenWaitUntil(() -> rolledBack(r[0])).thenExecute(() -> {
            check(java.util.Set.of(global(h, f)).equals(factories.all().get(owner.getUUID())), "rolled back: the base's own is listed: " + factories.all().get(owner.getUUID()));
            ((ShatterTotemBlockEntity) h.getBlockEntity(a)).setUpgradeLevel(TotemUpgrades.Buff.OUTPUT, 1);
            h.setBlock(c, Blocks.AIR);
            ledger.recordRemoved(global(h, c));
            r[0] = undo(h, m.id, false);
        }).thenWaitUntil(() -> rolledBack(r[0])).thenExecute(() -> {
            check(h.getBlockEntity(a.offset(EAST)) instanceof ShatterTotemBlockEntity t && t.getUpgradeLevel(TotemUpgrades.Buff.OUTPUT) == 1, "the totem went along as it is");
            check(java.util.Set.of(global(h, a.offset(EAST))).equals(ledger.placedFor(stays)), "listed once: " + ledger.placedFor(stays));
            h.assertBlockPresent(Blocks.AIR, a);
            h.assertBlockPresent(Blocks.AIR, c.offset(EAST));
            check(ledger.placedFor(taken).isEmpty(), "the taken one is not made again");
            check(java.util.Set.of(global(h, built)).equals(factories.all().get(owner.getUUID())), "only the one built at the old place is listed: " + factories.all().get(owner.getUUID()));
            h.setBlock(built, Blocks.AIR);
            h.setBlock(a.offset(EAST), Blocks.AIR);
            ledger.recordRemoved(global(h, a.offset(EAST)));
            Backups.forget(server(h), m.id);
        }).thenSucceed();
    }

    /** What the rollback took away is listed again; a vault whose coins its owner was given comes back empty, so there are not two of them. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 900)
    public static void relocation_undo_pays_no_vault_twice(GameTestHelper h) {
        RelocationTestTeams.roof(h);
        var owner = MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        UUID id = owner.getUUID();
        BlockPos chest = new BlockPos(2, 2, 2), old = new BlockPos(4, 2, 2), near = new BlockPos(16, 2, 5), forge = new BlockPos(14, 2, 5), tuner = new BlockPos(18, 2, 2);
        h.setBlock(chest, Blocks.CHEST);
        Box box = Box.of(h.getLevel().dimension(), h.absolutePos(new BlockPos(1, 1, 1)), h.absolutePos(new BlockPos(6, 5, 6)));
        BlockMover m = move(h, box, EAST);
        Restorer[] r = new Restorer[1];
        var vaults = com.mrgregles.bsp_core.vault.VaultLedger.get(server(h));
        var forges = com.mrgregles.bsp_core.machine.TotemForgeLedger.get(server(h));
        var tuners = com.mrgregles.bsp_core.compass.TunerLedger.get(server(h));
        int[] in = new int[1];
        h.startSequence().thenWaitUntil(() -> moved(m)).thenExecute(() -> {
            for (BlockPos p : new BlockPos[] {old, near}) {
                h.setBlock(p, ModBlocks.COIN_VAULT.get());
                var v = (com.mrgregles.bsp_core.vault.CoinVaultBlockEntity) h.getBlockEntity(p);
                v.setOwner(owner);
                net.minecraft.nbt.CompoundTag t = v.saveWithoutMetadata();
                var items = new net.minecraftforge.items.ItemStackHandler(t.getCompound("Items").getInt("Size"));
                items.setStackInSlot(0, coin());
                t.put("Items", items.serializeNBT());
                v.load(t);
                v.recordInLedger();
                in[0] += java.util.Arrays.stream(v.coinCounts()).sum();
            }
            check(in[0] == 20, "ten coins in each: " + in[0]);
            h.setBlock(forge, ModBlocks.TOTEM_FORGE.get());
            var f = (com.mrgregles.bsp_core.machine.TotemForgeBlockEntity) h.getBlockEntity(forge);
            net.minecraft.nbt.CompoundTag t = f.saveWithoutMetadata();
            t.putUUID("Pourer", id);
            t.putFloat("Pour", 0.5f);
            f.load(t);
            forges.claim(id, global(h, forge));
            h.setBlock(tuner, ModBlocks.COMPASS_TUNER.get());
            ((com.mrgregles.bsp_core.compass.CompassTunerBlockEntity) h.getBlockEntity(tuner)).setOwner(owner);
            check(tuners.has(global(h, tuner)), "the tuner is listed");
            r[0] = rollback(h, m.id, true);
        }).thenWaitUntil(() -> rolledBack(r[0])).thenExecute(() -> {
            check(forges.pourOf(id).isEmpty() && !tuners.has(global(h, tuner)), "gone from the lists with the rollback");
            r[0] = undo(h, m.id, false);
        }).thenWaitUntil(() -> rolledBack(r[0])).thenExecute(() -> {
            int kept = vaults.takeRecoveredStacks(id).stream().mapToInt(ItemStack::getCount).sum(), back = 0;
            for (BlockPos p : new BlockPos[] {old, near}) {
                back += java.util.Arrays.stream(((com.mrgregles.bsp_core.vault.CoinVaultBlockEntity) h.getBlockEntity(p)).coinCounts()).sum();
            }
            check(kept == 20 && back == 0, "the coins are there once: " + kept + " kept for the owner, " + back + " in the vaults");
            check(java.util.Set.copyOf(vaults.account(id).positions()).equals(java.util.Set.of(global(h, old), global(h, near))), "both vaults are listed: " + vaults.account(id).positions());
            check(forges.pourOf(id).equals(java.util.Optional.of(global(h, forge))), "the pour is the player's again: " + forges.pourOf(id));
            check(tuners.has(global(h, tuner)), "the tuner is listed again");
            for (BlockPos p : new BlockPos[] {old, near, forge, tuner}) {
                h.setBlock(p, Blocks.AIR);
            }
            Backups.forget(server(h), m.id);
        }).thenSucceed();
    }

    private static ItemStack coin() {
        return new ItemStack(com.mrgregles.bsp_core.coin.CoinTier.values()[0].coin(), 10);
    }

    // ------------------------------------------------------------------ a Totem Forge that went along with a pour in it

    /** A forge with a pour in it, {@code hours} to set, begun {@code ago} hours before now. */
    private static com.mrgregles.bsp_core.machine.TotemForgeBlockEntity forge(GameTestHelper h, BlockPos at, UUID pourer, double ago, double hours) {
        h.setBlock(at, ModBlocks.TOTEM_FORGE.get());
        var f = (com.mrgregles.bsp_core.machine.TotemForgeBlockEntity) h.getBlockEntity(at);
        net.minecraft.nbt.CompoundTag t = f.saveWithoutMetadata();
        t.putUUID("Pourer", pourer);
        t.putString("PourerName", "Tester");
        t.putFloat("Pour", 1);
        t.putFloat("Set", ago >= hours ? 1 : 0);
        t.putLong("SetMillis", (long) (hours * 3_600_000));
        t.putLong("SetStart", System.currentTimeMillis() - (long) (ago * 3_600_000));
        f.load(t);
        com.mrgregles.bsp_core.machine.TotemForgeLedger.get(server(h)).claim(pourer, global(h, at));
        return f;
    }

    @javax.annotation.Nullable
    private static UUID pourAt(GameTestHelper h, BlockPos at) {
        return h.getBlockEntity(at) instanceof com.mrgregles.bsp_core.machine.TotemForgeBlockEntity f ? f.pourer() : null;
    }

    /** Taken out or broken out at the landing, the totem is not in the forge again; a pour that was only lost, or is still in it, is. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 900)
    public static void relocation_rollback_never_doubles_a_forged_totem(GameTestHelper h) {
        RelocationTestTeams.roof(h);
        var player = MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        UUID took = player.getUUID(), brokeSet = UUID.randomUUID(), brokeEarly = UUID.randomUUID(), still = UUID.randomUUID(), elsewhere = UUID.randomUUID();
        BlockPos a = new BlockPos(1, 2, 1), b = new BlockPos(6, 2, 1), c = new BlockPos(1, 2, 6), d = new BlockPos(6, 2, 6), e = new BlockPos(3, 4, 3);
        forge(h, a, took, 2, 1);
        forge(h, b, brokeSet, 2, 1);
        forge(h, c, brokeEarly, 1, 48);
        forge(h, d, still, 1, 48);
        forge(h, e, elsewhere, 1, 48);
        Box box = Box.of(h.getLevel().dimension(), h.absolutePos(new BlockPos(1, 1, 1)), h.absolutePos(new BlockPos(6, 5, 6)));
        BlockMover m = move(h, box, EAST);
        Restorer[] r = new Restorer[1];
        var forges = com.mrgregles.bsp_core.machine.TotemForgeLedger.get(server(h));
        GlobalPos far = GlobalPos.of(h.getLevel().dimension(), h.absolutePos(new BlockPos(24, 2, 24)));
        h.startSequence().thenWaitUntil(() -> moved(m)).thenExecute(() -> {
            ((com.mrgregles.bsp_core.machine.TotemForgeBlockEntity) h.getBlockEntity(a.offset(EAST))).takeOrSteal(player);
            check(pourAt(h, a.offset(EAST)) == null, "the totem was taken out at the landing");
            for (BlockPos p : new BlockPos[] {b, c, e}) {
                h.setBlock(p.offset(EAST), Blocks.AIR);
            }
            forges.claim(elsewhere, far); // pours at another forge now
            r[0] = rollback(h, m.id, false);
        }).thenWaitUntil(() -> rolledBack(r[0])).thenExecute(() -> {
            r[0] = null; // a check that fails here is the one reported
            check(pourAt(h, a) == null, "its totem is in the player's hands: not in the forge again");
            check(pourAt(h, b) == null, "a set totem dropped as its forge was broken: not in the forge again");
            check(pourAt(h, e) == null, "its pourer pours elsewhere now: not in the forge again");
            check(brokeEarly.equals(pourAt(h, c)) && forges.pourOf(brokeEarly).equals(java.util.Optional.of(global(h, c))), "a pour lost before it had set is back, and claimed");
            check(still.equals(pourAt(h, d)) && forges.pourOf(still).equals(java.util.Optional.of(global(h, d))), "a pour still in its forge came home with it");
            check(forges.pourOf(elsewhere).equals(java.util.Optional.of(far)), "the other claim is left alone");
            r[0] = undo(h, m.id, false);
        }).thenWaitUntil(() -> rolledBack(r[0])).thenExecute(() -> {
            check(still.equals(pourAt(h, d.offset(EAST))) && forges.pourOf(still).equals(java.util.Optional.of(global(h, d.offset(EAST)))), "undone: the pour is at the landing again");
            check(pourAt(h, a.offset(EAST)) == null, "and the empty forge is empty");
            h.setBlock(d.offset(EAST), Blocks.AIR);
            h.setBlock(a.offset(EAST), Blocks.AIR);
            for (UUID id : new UUID[] {took, brokeSet, brokeEarly, still, elsewhere}) {
                forges.forgetHere(id);
            }
            Backups.forget(server(h), m.id);
        }).thenSucceed();
    }

    // ------------------------------------------------------------------ FR-5: preview, commands, api, lock

    /** What the command says, all of it, for an admin or a player who is not one. */
    private static java.util.List<String> command(GameTestHelper h, int permission, String line) {
        java.util.List<String> said = new java.util.ArrayList<>();
        var out = new net.minecraft.commands.CommandSource() {
            @Override
            public void sendSystemMessage(net.minecraft.network.chat.Component c) {
                said.add(c.getString());
            }

            @Override
            public boolean acceptsSuccess() {
                return true;
            }

            @Override
            public boolean acceptsFailure() {
                return true;
            }

            @Override
            public boolean shouldInformAdmins() {
                return false;
            }
        };
        var src = new net.minecraft.commands.CommandSourceStack(out, net.minecraft.world.phys.Vec3.ZERO, net.minecraft.world.phys.Vec2.ZERO, h.getLevel(), permission,
                "Tester", net.minecraft.network.chat.Component.literal("Tester"), server(h), null);
        server(h).getCommands().performPrefixedCommand(src, line);
        return said;
    }

    /** Empty when an earlier step failed, so that failure is the one reported. */
    private static java.util.List<String> nth(java.util.List<java.util.List<String>> said, int n) {
        return n < said.size() ? said.get(n) : java.util.List.of();
    }

    private static boolean says(java.util.List<String> said, String part) {
        return said.stream().anyMatch(l -> l.contains(part));
    }

    /** The preview names what differs and changes nothing; confirm refuses a build in the way, replace runs it; undo goes the same way. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1200)
    public static void relocation_rollback_command_previews_then_runs(GameTestHelper h) {
        Before b = RelocationBackupGameTests.build(h);
        BlockMover m = move(h, b.from(), EAST);
        java.util.Map<BlockPos, String> raided = new java.util.HashMap<>();
        java.util.List<java.util.List<String>> said = new java.util.ArrayList<>();
        String rollback = "bsp relocation rollback " + m.id, undo = "bsp relocation undo " + m.id;
        h.startSequence().thenWaitUntil(() -> moved(m)).thenExecute(() -> {
            Container chest = (Container) h.getBlockEntity(CHEST.offset(EAST));
            chest.setItem(0, ItemStack.EMPTY); // 20 diamonds out
            chest.setItem(7, new ItemStack(Items.EMERALD, 3));
            h.setBlock(FREE.offset(EAST), Blocks.GOLD_BLOCK);
            ((Container) h.getBlockEntity(FURNACE.offset(EAST))).clearContent(); // nothing on the ground
            h.setBlock(FURNACE.offset(EAST), Blocks.AIR);
            h.setBlock(CHEST, Blocks.BRICKS); // built at the old place
            raided.putAll(picture(h, b));
            said.add(command(h, 4, rollback));
        }).thenWaitUntil(() -> check(says(nth(said, 0), "To run it"), "the preview comes: " + said)).thenExecute(() -> {
            var p = nth(said, 0);
            check(says(p, "1 blocks gone, 0 changed, 1 added"), "the furnace gone, the gold added: " + p);
            check(p.stream().anyMatch(l -> l.startsWith("Items that come back") && l.contains("20 minecraft:diamond")), "the diamonds that come back: " + p);
            check(p.stream().anyMatch(l -> l.startsWith("Items put in since") && l.contains("3 minecraft:emerald")), "the emeralds that go: " + p);
            check(says(p, "1 blocks were built at the old place since: " + h.absolutePos(CHEST).toShortString()), "the bricks: " + p);
            check(says(p, rollback + " confirm replace"), "what to type: " + p);
            same(raided, picture(h, b));
            check(Backups.journal(server(h), m.id).rollback == null && !Freeze.holds(m.id), "a preview changes nothing");
            command(h, 0, rollback + " confirm replace");
            check(Restorer.runningId(m.id) == null, "not for a player");
            said.add(command(h, 4, rollback + " confirm"));
        }).thenWaitUntil(() -> check(says(nth(said, 1), "did not start"), "it refuses: " + nth(said, 1))).thenExecute(() -> {
            same(raided, picture(h, b));
            said.add(command(h, 4, rollback + " confirm replace"));
        }).thenWaitUntil(() -> check(says(nth(said, 2), "Rolled back " + m.id), "it runs: " + nth(said, 2))).thenExecute(() -> {
            RelocationBackupGameTests.assertAsBefore(h, b);
            check(says(command(h, 4, "bsp relocation info " + m.id), "ROLLED BACK"), "info says so");
            check(com.mrgregles.bsp_core.api.BspRelocation.backup(server(h), m.id).rolledBack(), "and the api");
            said.add(command(h, 4, undo));
        }).thenWaitUntil(() -> check(says(nth(said, 3), undo + " confirm"), "the undo's preview: " + nth(said, 3))).thenExecute(() -> {
            RelocationBackupGameTests.assertAsBefore(h, b);
            said.add(command(h, 4, undo + " confirm"));
        }).thenWaitUntil(() -> check(says(nth(said, 4), "Undid the rollback of " + m.id), "it is undone: " + nth(said, 4))).thenExecute(() -> {
            same(raided, picture(h, b));
            Backups.forget(server(h), m.id);
        }).thenSucceed();
    }

    /** The staff api: the same preview and rollback, admins only for a player; a refusal in the preview. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 900)
    public static void relocation_rollback_api_previews_then_runs(GameTestHelper h) {
        Before b = RelocationBackupGameTests.build(h);
        BlockMover m = move(h, b.from(), EAST);
        var player = MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        var seen = new com.mrgregles.bsp_core.api.BspRelocation.Preview[1];
        var end = new com.mrgregles.bsp_core.api.BspRelocation.Result[2];
        h.startSequence().thenWaitUntil(() -> moved(m)).thenExecute(() -> {
            var may = com.mrgregles.bsp_core.api.BspRelocation.actions(server(h), m.id);
            check(may.restore() == null && may.rollback() == null && may.undo().contains("nothing to undo") && may.forget() == null && !may.forgetNeedsConfirm(), "a finished jump: " + may);
            check(com.mrgregles.bsp_core.api.BspRelocation.actions(server(h), "no-such-move") == null, "none without a backup");
            com.mrgregles.bsp_core.api.BspRelocation.previewRollback(server(h), m.id, true, p -> seen[0] = p);
            check(seen[0] != null && !seen[0].possible() && says(seen[0].lines(), "nothing to undo"), "no rollback to undo yet: " + seen[0]);
            seen[0] = null;
            com.mrgregles.bsp_core.api.BspRelocation.previewRollback(server(h), m.id, false, p -> seen[0] = p);
        }).thenWaitUntil(() -> check(seen[0] != null, "the preview comes")).thenExecute(() -> {
            check(seen[0].possible() && seen[0].builtInTheWay() == 0 && seen[0].blocksGone() + seen[0].blocksChanged() + seen[0].blocksAdded() == 0
                    && seen[0].itemsThatComeBack().isEmpty() && seen[0].itemsThatGo().isEmpty() && seen[0].mobs() == 1, "an untouched base: nothing differs: " + seen[0]);
            check(!com.mrgregles.bsp_core.api.BspRelocation.rollback(player, m.id, false, false, null).ok() && Restorer.runningId(m.id) == null, "not for a player");
            check(!com.mrgregles.bsp_core.api.BspRelocation.setLocked(player, m.id, true).ok() && Backups.lockedBy(server(h), m.id) == null, "nor the lock");
            check(com.mrgregles.bsp_core.api.BspRelocation.rollback(server(h), m.id, false, false, "Tester (panel)", l -> end[0] = l).ok(), "it starts");
            var may = com.mrgregles.bsp_core.api.BspRelocation.actions(server(h), m.id);
            check(com.mrgregles.bsp_core.api.BspRelocation.backup(server(h), m.id).busy() && may.restore() != null && may.rollback() != null && may.undo() != null && may.forget() != null,
                    "nothing else while it runs: " + may);
        }).thenWaitUntil(() -> check(end[0] != null, "it ends")).thenExecute(() -> {
            check(end[0].ok() && end[0].message().startsWith("Rolled back"), "and says so: " + end[0]);
            RelocationBackupGameTests.assertAsBefore(h, b);
            var may = com.mrgregles.bsp_core.api.BspRelocation.actions(server(h), m.id);
            check(!com.mrgregles.bsp_core.api.BspRelocation.backup(server(h), m.id).busy() && may.undo() == null && may.rollback() != null && may.restore() != null, "only the undo is left: " + may);
            com.mrgregles.bsp_core.api.BspRelocation.setLocked(server(h), m.id, true, "Tester (panel)");
            check(com.mrgregles.bsp_core.api.BspRelocation.actions(server(h), m.id).forget().contains("Tester (panel)"), "a locked one is not forgotten");
            com.mrgregles.bsp_core.api.BspRelocation.setLocked(server(h), m.id, false, "Tester (panel)");
            h.setBlock(FREE.offset(EAST), Blocks.GOLD_BLOCK); // in the way of the undo
            com.mrgregles.bsp_core.api.BspRelocation.rollback(server(h), m.id, true, false, "Tester (panel)", l -> end[1] = l);
        }).thenWaitUntil(() -> check(end[1] != null, "the undo ends")).thenExecute(() -> {
            check(!end[1].ok() && end[1].message().contains("did not start"), "a refusal is not ok: " + end[1]);
            Backups.forget(server(h), m.id);
        }).thenSucceed();
    }

    /** A locked backup outlives its days and is not forgotten; unlocked, it goes. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 600)
    public static void relocation_a_locked_backup_is_never_deleted(GameTestHelper h) {
        RelocationTestTeams.roof(h);
        String id = "zz-lock-" + UUID.randomUUID().toString().substring(0, 8);
        long now = System.currentTimeMillis();
        try {
            RelocationBackupGameTests.fakeJournal(Backups.root(server(h)), id, RelocationJournal.State.DONE, now - 20 * 86_400_000L);
        } catch (IOException e) {
            throw new GameTestAssertException("could not write the test journal: " + e);
        }
        var branch = server(h).getCommands().getDispatcher().getRoot().getChild("bsp").getChild("relocation"); // moderators get this far: the rest is for admins
        for (String name : new String[] {"rollback", "undo", "lock", "unlock"}) {
            check(!branch.getChild(name).canUse(server(h).createCommandSourceStack().withPermission(0)) && branch.getChild(name).canUse(server(h).createCommandSourceStack()),
                    name + " is for admins");
        }
        command(h, 0, "bsp relocation lock " + id);
        check(Backups.lockedBy(server(h), id) == null, "not by a player");
        check(says(command(h, 4, "bsp relocation lock " + id), "Locked"), "locked");
        check("Tester".equals(com.mrgregles.bsp_core.api.BspRelocation.backup(server(h), id).lockedBy()), "the api says by whom");
        check(says(command(h, 4, "bsp relocation info " + id), "DONE (locked)"), "info shows it");
        Backups.prune(server(h), now, 14);
        check(says(command(h, 4, "bsp relocation forget " + id + " confirm"), "unlock it first"), "not forgotten, confirmed or not");
        check(Backups.journal(server(h), id) != null, "kept past its days");
        check(says(command(h, 4, "bsp relocation unlock " + id), "Unlocked"), "unlocked");
        Backups.prune(server(h), now, 14);
        check(Backups.journal(server(h), id) == null, "and gone with its days");
        h.succeed();
    }

    /** The preview names the blocks whose mod keeps their contents elsewhere (whichever of these mods run in this setup). */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 40)
    public static void relocation_preview_names_storage_kept_elsewhere(GameTestHelper h) {
        RelocationTestTeams.roof(h);
        for (String id : new String[] {"sophisticatedbackpacks:backpack", "refinedstorage:disk_drive",
                "refinedstorage:1k_storage_block", "mekanism:dynamic_tank", "mekanism:personal_chest", "compactmachines:machine_tiny"}) {
            var key = new net.minecraft.resources.ResourceLocation(id);
            if (net.minecraftforge.registries.ForgeRegistries.BLOCKS.containsKey(key)) {
                var s = net.minecraftforge.registries.ForgeRegistries.BLOCKS.getValue(key).defaultBlockState();
                check(id.equals(com.mrgregles.bsp_core.relocation.RollbackPreview.outside(s)), id + " keeps its contents elsewhere");
                com.mrgregles.bsp_core.BSPCore.LOGGER.info("preview names {}", id);
            }
        }
        check(com.mrgregles.bsp_core.relocation.RollbackPreview.outside(Blocks.CHEST.defaultBlockState()) == null, "a chest keeps its own");
        for (String id : new String[] {"sophisticatedstorage:barrel", "sophisticatedstorage:shulker_box"}) {
            var b = net.minecraftforge.registries.ForgeRegistries.BLOCKS.getValue(new net.minecraft.resources.ResourceLocation(id));
            check(com.mrgregles.bsp_core.relocation.RollbackPreview.outside(b.defaultBlockState()) == null, id + " keeps its own, once placed");
        }
        h.succeed();
    }

    /** FR-7: a part that could not go back is said to the admin, by name: the rest is back, and it can be undone and run again. */
    @GameTest(template = EMPTY, batch = BATCH + "_tells", timeoutTicks = 1500)
    public static void relocation_rollback_tells_what_could_not_be_put_back(GameTestHelper h) {
        Before b = RelocationBackupGameTests.build(h);
        BlockMover m = move(h, b.from(), EAST);
        String[] said = new String[2];
        h.startSequence().thenWaitUntil(() -> moved(m)).thenExecute(() -> {
            com.mrgregles.bsp_core.relocation.Outside.failForTest = "BSP-Core";
            com.mrgregles.bsp_core.relocation.BackupActions.rollback(server(h), m.id, false, "gametest", false, x -> {
                check(!x.ok(), "not ok: not all of it is back");
                said[0] = x.message();
            });
        }).thenWaitUntil(() -> check(said[0] != null, "still running")).thenExecute(() -> {
            com.mrgregles.bsp_core.relocation.Outside.failForTest = null;
            check(said[0].contains("could NOT be put back") && said[0].contains("BSP-Core"), "the admin is told: " + said[0]);
            com.mrgregles.bsp_core.relocation.BackupActions.rollback(server(h), m.id, true, "gametest", false, x -> said[1] = x.message());
        }).thenWaitUntil(() -> check(said[1] != null, "still undoing")).thenExecute(() -> {
            check(said[1].startsWith("Undid") && !said[1].contains("NOT"), "nothing to tell this time: " + said[1]);
            Backups.forget(server(h), m.id);
        }).thenSucceed();
    }

    // ------------------------------------------------------------------ FR-8: whoever could not be reached

    private static void logsOut(net.minecraft.server.level.ServerPlayer p) {
        com.mrgregles.bsp_core.relocation.AwayLedger.onLogout(new net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent(p));
        p.discard();
    }

    /** The same player joins again, where the game saved them. */
    private static net.minecraft.server.level.ServerPlayer joins(GameTestHelper h, net.minecraft.server.level.ServerPlayer was) {
        var p = MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        p.setUUID(was.getUUID());
        h.getLevel().addNewPlayer(p);
        p.teleportTo(h.getLevel(), was.getX(), was.getY(), was.getZ(), 0, 0);
        com.mrgregles.bsp_core.relocation.AwayLedger.onLogin(new net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent(p));
        return p;
    }

    private static void at(GameTestHelper h, net.minecraft.server.level.ServerPlayer p, BlockPos where, String what) {
        check(p.position().distanceTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(h.absolutePos(where))) < 2.5 && h.getLevel().noCollision(p, p.getBoundingBox()),
                what + ": " + p.position().subtract(net.minecraft.world.phys.Vec3.atLowerCornerOf(h.absolutePos(BlockPos.ZERO))));
    }

    private static net.minecraft.server.level.ServerPlayer stands(GameTestHelper h, BlockPos where) {
        var p = MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        h.getLevel().addNewPlayer(p);
        var v = net.minecraft.world.phys.Vec3.atBottomCenterOf(h.absolutePos(where));
        p.teleportTo(h.getLevel(), v.x, v.y, v.z, 0, 0);
        return p;
    }

    /** A player who logged out in the base joins where it is: after a jump, a rollback, its undo and a restore; one outside stays where they were. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1200)
    public static void relocation_a_player_away_follows_the_base(GameTestHelper h) {
        Box box = small(h);
        BlockPos spot = new BlockPos(3, 2, 3), out = new BlockPos(9, 2, 20);
        var p = new net.minecraft.server.level.ServerPlayer[] {stands(h, spot)};
        var stranger = new net.minecraft.server.level.ServerPlayer[] {stands(h, out)};
        logsOut(p[0]);
        logsOut(stranger[0]);
        BlockMover m = move(h, box, EAST);
        Restorer[] r = new Restorer[1];
        h.startSequence().thenWaitUntil(() -> moved(m)).thenExecute(() -> {
            p[0] = joins(h, p[0]);
            at(h, p[0], spot.offset(EAST), "with the base after the jump");
            stranger[0] = joins(h, stranger[0]);
            at(h, stranger[0], out, "outside: where they were");
            stranger[0].discard();
            logsOut(p[0]);
            r[0] = rollback(h, m.id, false);
        }).thenWaitUntil(() -> rolledBack(r[0])).thenExecute(() -> {
            p[0] = joins(h, p[0]);
            at(h, p[0], spot, "home after the rollback");
            logsOut(p[0]);
            r[0] = undo(h, m.id, false);
        }).thenWaitUntil(() -> rolledBack(r[0])).thenExecute(() -> {
            p[0] = joins(h, p[0]);
            at(h, p[0], spot.offset(EAST), "at the landing after the undo");
            logsOut(p[0]);
            try {
                r[0] = Restorer.start(server(h), m.id, 64, "gametest", null);
            } catch (IOException e) {
                throw new GameTestAssertException("restore: " + e);
            }
        }).thenWaitUntil(() -> check(r[0].finished() && r[0].phase() == Restorer.Phase.DONE, "restoring")).thenExecute(() -> {
            p[0] = joins(h, p[0]);
            at(h, p[0], spot, "home after the restore");
            p[0].discard();
            Backups.forget(server(h), m.id);
        }).thenSucceed();
    }

    /** A pet led off into chunks that were not loaded is home once: its old self goes when its chunk loads, and an undo puts it back there. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1200)
    public static void relocation_rollback_leaves_one_of_a_pet_out_of_reach(GameTestHelper h) {
        Box box = small(h);
        String tag = "bsp_pet_" + UUID.randomUUID();
        var dog = h.spawn(net.minecraft.world.entity.EntityType.WOLF, new BlockPos(3, 2, 3));
        dog.setNoAi(true);
        dog.addTag(tag);
        BlockPos far = new BlockPos(20, 2, 20);
        BlockMover m = move(h, box, EAST);
        Restorer[] r = new Restorer[1];
        net.minecraft.nbt.CompoundTag old = new net.minecraft.nbt.CompoundTag();
        java.util.function.Supplier<net.minecraft.world.entity.Entity> loads = () ->
                net.minecraft.world.entity.EntityType.loadEntityRecursive(old.copy(), h.getLevel(), e -> e);
        h.startSequence().thenWaitUntil(() -> moved(m)).thenExecute(() -> {
            var d = only(h, net.minecraft.world.entity.animal.Wolf.class, tag);
            var v = net.minecraft.world.phys.Vec3.atBottomCenterOf(h.absolutePos(far));
            d.teleportTo(v.x, v.y, v.z);
            d.setHealth(3);
            check(d.saveAsPassenger(old), "saved with its chunk");
            d.remove(net.minecraft.world.entity.Entity.RemovalReason.UNLOADED_TO_CHUNK);
            r[0] = rollback(h, m.id, false);
        }).thenWaitUntil(() -> rolledBack(r[0])).thenExecute(() -> {
            var home = only(h, net.minecraft.world.entity.animal.Wolf.class, tag);
            check(box.contains(home.blockPosition()), "home: " + home.blockPosition());
            var saved = new net.minecraft.nbt.CompoundTag();
            check(home.saveAsPassenger(saved), "saved with its chunk");
            home.remove(net.minecraft.world.entity.Entity.RemovalReason.UNLOADED_TO_CHUNK); // nobody near the base either
            h.getLevel().addLegacyChunkEntities(java.util.stream.Stream.of(loads.get()));
            check(h.getLevel().getEntity(home.getUUID()) == null, "the old one goes as its chunk loads");
            h.getLevel().addLegacyChunkEntities(java.util.stream.Stream.of(net.minecraft.world.entity.EntityType.loadEntityRecursive(saved, h.getLevel(), e -> e)));
            check(box.contains(only(h, net.minecraft.world.entity.animal.Wolf.class, tag).blockPosition()), "the one at home loads");
            r[0] = undo(h, m.id, false);
        }).thenWaitUntil(() -> rolledBack(r[0])).thenExecute(() -> {
            var d = only(h, net.minecraft.world.entity.animal.Wolf.class, tag);
            check(d.blockPosition().equals(h.absolutePos(far)) && d.getHealth() == 3, "undone: the old one is out there again: " + d.blockPosition());
            d.discard();
            Backups.forget(server(h), m.id);
        }).thenSucceed();
    }

    private static Restorer restore(GameTestHelper h, String id) {
        try {
            return Restorer.start(server(h), id, BUDGET, "gametest", null);
        } catch (IOException e) {
            throw new GameTestAssertException("restore: " + e);
        }
    }

    /**
     * FR-9: emptied at the landing, brought home by a plain restore, built in there: a full rollback still puts the base right, where it
     * stands, and leaves what was built at the landing since alone; what was put in the base since must be replaced on purpose. Undone, it
     * is a restored base again, and can be rolled back once more.
     */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1200)
    public static void relocation_rollback_after_a_restore(GameTestHelper h) {
        Before b = RelocationBackupGameTests.build(h);
        BlockMover m = move(h, b.from(), EAST);
        Restorer[] r = new Restorer[1];
        com.mrgregles.bsp_core.relocation.RollbackPreview[] p = new com.mrgregles.bsp_core.relocation.RollbackPreview[1];
        h.startSequence().thenWaitUntil(() -> moved(m)).thenExecute(() -> {
            ((Container) h.getBlockEntity(CHEST.offset(EAST))).clearContent();
            r[0] = restore(h, m.id);
        }).thenWaitUntil(() -> rolledBack(r[0])).thenExecute(() -> {
            check(((Container) h.getBlockEntity(CHEST)).isEmpty(), "a restore brings the chest home as it stood: empty");
            check(!Backups.journal(server(h), m.id).rolledBack(), "restored, not rolled back");
            h.setBlock(FREE.offset(EAST), Blocks.GOLD_BLOCK);
            h.setBlock(FREE, Blocks.IRON_BLOCK);
            com.mrgregles.bsp_core.relocation.RollbackPreview.start(server(h), m.id, false, x -> p[0] = x);
        }).thenWaitUntil(() -> check(p[0] != null, "no preview yet")).thenExecute(() -> {
            String said = String.join(" ", p[0].lines());
            check(p[0].possible() && p[0].built == 1 && said.contains("home already") && said.contains("in the base since"), "the preview says so: " + said);
            r[0] = rollback(h, m.id, false);
        }).thenWaitUntil(() -> check(r[0].finished(), "still running")).thenExecute(() -> {
            check(r[0].phase() == Restorer.Phase.FAILED && r[0].gaveUp().contains("put in the base"), "refused: " + r[0].phase() + " " + r[0].gaveUp());
            check(((Container) h.getBlockEntity(CHEST)).isEmpty() && h.getBlockState(FREE).is(Blocks.IRON_BLOCK), "nothing changed");
            r[0] = rollback(h, m.id, true);
        }).thenWaitUntil(() -> rolledBack(r[0])).thenExecute(() -> {
            check(!((Container) h.getBlockEntity(CHEST)).isEmpty() && h.getBlockState(FREE).isAir(), "as before the jump");
            check(h.getBlockState(FREE.offset(EAST)).is(Blocks.GOLD_BLOCK), "the landing is left alone");
            check(Backups.journal(server(h), m.id).rolledBack(), "rolled back");
            String again = refused(h, m.id, false);
            check(again != null && again.contains("already rolled back"), "not twice: " + again);
            r[0] = undo(h, m.id, false);
        }).thenWaitUntil(() -> rolledBack(r[0])).thenExecute(() -> {
            check(((Container) h.getBlockEntity(CHEST)).isEmpty() && h.getBlockState(FREE).is(Blocks.IRON_BLOCK), "undone: as it was just before");
            var j = Backups.journal(server(h), m.id);
            check(j.state == com.mrgregles.bsp_core.relocation.RelocationJournal.State.RESTORED && !j.rolledBack() && j.restore != null, "a restored base again: " + j.state);
            r[0] = rollback(h, m.id, true);
        }).thenWaitUntil(() -> rolledBack(r[0])).thenExecute(() -> {
            check(!((Container) h.getBlockEntity(CHEST)).isEmpty() && h.getBlockState(FREE).isAir(), "rolled back once more");
            check(h.getBlockState(FREE.offset(EAST)).is(Blocks.GOLD_BLOCK), "the landing is still left alone");
            Backups.forget(server(h), m.id);
        }).thenSucceed();
    }

    private static String refused(GameTestHelper h, String id, boolean undo) {
        return undo ? Restorer.undoRefusal(server(h), id) : Restorer.rollbackRefusal(server(h), id);
    }
}
