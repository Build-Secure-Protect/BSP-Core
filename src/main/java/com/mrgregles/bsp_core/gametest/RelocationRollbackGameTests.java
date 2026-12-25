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

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 600)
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

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 600)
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

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 600)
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
    @GameTest(template = EMPTY, batch = "relocation_rollback_stopped", timeoutTicks = 600)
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
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 600)
    public static void relocation_rollback_never_doubles_a_totem(GameTestHelper h) {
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
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 600)
    public static void relocation_rollback_keeps_our_lists_in_step(GameTestHelper h) {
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

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 600)
    public static void relocation_rollback_from_another_world(GameTestHelper h) {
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
            held.forEach(c -> nether.setChunkForced(c.x, c.z, false));
            Backups.forget(server(h), m.id);
        }).thenSucceed();
    }
}
