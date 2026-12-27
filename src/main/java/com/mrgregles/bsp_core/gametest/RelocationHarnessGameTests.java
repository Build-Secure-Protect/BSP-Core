package com.mrgregles.bsp_core.gametest;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.relocation.Box;
import com.mrgregles.bsp_core.registry.ModBlocks;
import com.mrgregles.bsp_core.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Completion Plan RL-A9c: the harness's second kind of tests (review RL-A8 area 7). The twin test: a base and a twin built the same,
 * the base moved, both compared {@code after} ticks later (what a machine does in its first ticks at the landing). The open-walled
 * hold: a stopped move whose places are not walled, an actor outside while they wait, and the restore exact all the same.
 */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class RelocationHarnessGameTests {
    private static final String EMPTY = "empty";
    private static final String BATCH = "relocation_harness";
    private static final Vec3i EAST = new Vec3i(12, 0, 0);
    /** The twin stands 12 south of the base (the landing is 12 east). */
    private static final BlockPos TWIN = new BlockPos(0, 0, 12);

    private static void roof(GameTestHelper h) {
        for (int x = 0; x <= 23; x++) {
            for (int z = 0; z <= 23; z++) {
                h.setBlock(new BlockPos(x, 9, z), Blocks.BARRIER);
            }
        }
    }

    private static Box box(GameTestHelper h, BlockPos o) {
        return Box.of(h.getLevel().dimension(), h.absolutePos(o.offset(1, 1, 1)), h.absolutePos(o.offset(9, 6, 9)));
    }

    private static void floor(GameTestHelper h, BlockPos o) {
        for (int x = 1; x <= 9; x++) {
            for (int z = 1; z <= 9; z++) {
                h.setBlock(o.offset(x, 1, z), Blocks.STONE);
            }
        }
    }

    private static void container(GameTestHelper h, BlockPos at, int slot, ItemStack stack) {
        ((Container) h.getBlockEntity(at)).setItem(slot, stack);
    }

    /**
     * Vanilla machines at work, built from {@code o}: furnaces, a campfire cooking, a hopper filling a chest. No brewing stand: it keeps
     * the ingredient it brews with in memory only, so any reload (a move's landing as much as a chunk loading again) starts its brew
     * over and burns fuel again; the twin, never reloaded, does not (found by this test, RL-A9c; vanilla's way, not the move's).
     */
    private static void vanillaMachines(GameTestHelper h, BlockPos o) {
        floor(h, o);
        h.setBlock(o.offset(2, 2, 2), Blocks.FURNACE);
        container(h, o.offset(2, 2, 2), 0, new ItemStack(Items.RAW_IRON, 8));
        container(h, o.offset(2, 2, 2), 1, new ItemStack(Items.COAL, 2));
        h.setBlock(o.offset(3, 2, 2), Blocks.BLAST_FURNACE);
        container(h, o.offset(3, 2, 2), 0, new ItemStack(Items.RAW_GOLD, 4));
        container(h, o.offset(3, 2, 2), 1, new ItemStack(Items.COAL, 1));
        h.setBlock(o.offset(4, 2, 2), Blocks.SMOKER);
        container(h, o.offset(4, 2, 2), 0, new ItemStack(Items.BEEF, 4));
        container(h, o.offset(4, 2, 2), 1, new ItemStack(Items.COAL, 1));
        h.setBlock(o.offset(2, 2, 6), Blocks.CAMPFIRE);
        ((net.minecraft.world.level.block.entity.CampfireBlockEntity) h.getBlockEntity(o.offset(2, 2, 6))).placeFood(null, new ItemStack(Items.PORKCHOP), 600);
        h.setBlock(o.offset(5, 2, 6), Blocks.CHEST);
        h.setBlock(o.offset(5, 3, 6), Blocks.HOPPER.defaultBlockState().setValue(net.minecraft.world.level.block.HopperBlock.FACING, Direction.DOWN));
        container(h, o.offset(5, 3, 6), 0, new ItemStack(Items.COBBLESTONE, 16));
    }

    /** BSP-Core's single-block machines at work, built from {@code o}: a Tetrium Crucible fed by an injector, a Combination Forge. */
    private static void bspMachines(GameTestHelper h, BlockPos o) {
        floor(h, o);
        h.setBlock(o.offset(2, 2, 2), ModBlocks.TETRIUM_CRUCIBLE.get());
        var crucible = (com.mrgregles.bsp_core.machine.MachineBlockEntity) h.getBlockEntity(o.offset(2, 2, 2));
        crucible.getCapability(ForgeCapabilities.FLUID_HANDLER, null).ifPresent(t -> t.fill(new FluidStack(Fluids.LAVA, 8000), IFluidHandler.FluidAction.EXECUTE));
        crucible.getItems().insertItem(0, new ItemStack(ForgeRegistries.ITEMS.getValue(new ResourceLocation(BSPCore.MODID, "raw_tetrium")), 16), false);
        h.setBlock(o.offset(2, 3, 2), ModBlocks.PLASMA_INJECTOR.get().defaultBlockState().setValue(com.mrgregles.bsp_core.plasma.PlasmaInjectorBlock.FACING, Direction.DOWN));
        h.setBlock(o.offset(5, 2, 2), ModBlocks.COMBINATION_FORGE.get());
        var forge = (com.mrgregles.bsp_core.machine.MachineBlockEntity) h.getBlockEntity(o.offset(5, 2, 2));
        forge.getCapability(ForgeCapabilities.FLUID_HANDLER, null).ifPresent(t -> t.fill(new FluidStack(Fluids.LAVA, 8000), IFluidHandler.FluidAction.EXECUTE));
        forge.getItems().insertItem(0, new ItemStack(ModItems.TETRIUM_NUGGET.get(), 9), false);
    }

    /** RL-A9c (review A7.3): vanilla machines at work are where an unmoved twin is, 40 ticks after the move. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void relocation_twin_vanilla_machines_keep_working_after_a_move(GameTestHelper h) {
        roof(h);
        ExactMoves.Plan p = ExactMoves.plan(h.getLevel(), box(h, BlockPos.ZERO), EAST);
        vanillaMachines(h, BlockPos.ZERO);
        vanillaMachines(h, TWIN);
        ExactMoves.moveAndCompareWithTwin(h, p, box(h, TWIN), 30, 40);
    }

    /** RL-A9c (review A7.3): BSP-Core's machines at work are where an unmoved twin is, 40 ticks after the move. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void relocation_twin_bsp_machines_keep_working_after_a_move(GameTestHelper h) {
        roof(h);
        ExactMoves.Plan p = ExactMoves.plan(h.getLevel(), box(h, BlockPos.ZERO), EAST);
        bspMachines(h, BlockPos.ZERO);
        bspMachines(h, TWIN);
        ExactMoves.moveAndCompareWithTwin(h, p, box(h, TWIN), 60, 40);
    }

    /**
     * RL-A9c (review A7.6): the open-walled hold. A move stopped with its landing built; while the places wait, a sticky piston outside
     * the landing reaches in and pulls back, which would take a block of the held landing out (a copy outside, with the restore
     * putting the base back from the backup). The freeze refuses it: nothing comes out, and the restore is exact.
     */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public static void relocation_an_open_hold_lets_no_piston_pull_a_block_out(GameTestHelper h) {
        roof(h);
        ServerLevel level = h.getLevel();
        ExactMoves.Plan p = ExactMoves.plan(level, box(h, BlockPos.ZERO), level, EAST, null, false);
        floor(h, BlockPos.ZERO);
        h.setBlock(new BlockPos(9, 2, 5), Blocks.GOLD_BLOCK); // at the east edge: its copy stands at the landing's edge, x 21
        BlockPos piston = new BlockPos(23, 2, 5), power = new BlockPos(24, 2, 5), out = new BlockPos(22, 2, 5);
        ExactMoves.stopActAndRestore(h, p, 5, null, ExactMoves.Stop.ONCE_PLACED, () -> {
            if (!h.getBlockState(new BlockPos(21, 2, 5)).is(Blocks.GOLD_BLOCK)) {
                throw new GameTestAssertException("the landing holds the gold block while the places wait");
            }
            h.setBlock(piston, Blocks.STICKY_PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.WEST));
            h.setBlock(power, Blocks.REDSTONE_BLOCK); // it reaches out to x 22, against the gold block
            h.runAfterDelay(4, () -> h.setBlock(power, Blocks.AIR)); // and pulls back, which would draw the gold block to x 22
        }, 20, () -> {
            if (h.getBlockState(out).is(Blocks.GOLD_BLOCK)) {
                throw new GameTestAssertException("the piston pulled a block out of the held landing");
            }
            h.setBlock(piston, Blocks.AIR);
            h.setBlock(out, Blocks.AIR);
        });
    }

    // ---- RL-A9d: the freeze's dupes (review RL-A8 A1.1, A1.3, A1.7, A2.1, A2.2), each through the open-walled hold

    private static void ensure(boolean ok, String what) {
        if (!ok) {
            throw new GameTestAssertException(what);
        }
    }

    /** An open plan of the base at the test's origin, landing 12 east, with a stone floor and the roof. */
    private static ExactMoves.Plan open(GameTestHelper h) {
        roof(h);
        ExactMoves.Plan p = ExactMoves.plan(h.getLevel(), box(h, BlockPos.ZERO), h.getLevel(), EAST, null, false);
        floor(h, BlockPos.ZERO);
        return p;
    }

    /**
     * RL-A9d (review A1.1): a held block whose support outside the place goes drops nothing (it used to drop at each such update and
     * stay, the freeze refusing its removal). A lever on the base's east edge hangs on a block outside, at home and at the landing;
     * while the places wait, both outside blocks are broken and set again.
     */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public static void relocation_a_held_block_drops_nothing_when_its_support_outside_goes(GameTestHelper h) {
        ExactMoves.Plan p = open(h);
        BlockPos home = new BlockPos(10, 2, 5), landing = new BlockPos(22, 2, 5);
        h.setBlock(home, Blocks.STONE);
        h.setBlock(landing, Blocks.STONE);
        h.setBlock(new BlockPos(9, 2, 5), Blocks.LEVER.defaultBlockState().setValue(net.minecraft.world.level.block.LeverBlock.FACE,
                net.minecraft.world.level.block.state.properties.AttachFace.WALL).setValue(net.minecraft.world.level.block.LeverBlock.FACING, Direction.WEST));
        ExactMoves.stopActAndRestore(h, p, 5, null, ExactMoves.Stop.ONCE_PLACED, () -> {
            h.setBlock(landing, Blocks.AIR); // the landing's lever loses its support
            h.setBlock(home, Blocks.AIR); // and the old place's
            ensure(h.getBlockState(new BlockPos(21, 2, 5)).is(Blocks.LEVER) && h.getBlockState(new BlockPos(9, 2, 5)).is(Blocks.LEVER), "the held levers stay");
            h.runAfterDelay(3, () -> {
                h.setBlock(landing, Blocks.STONE);
                h.setBlock(home, Blocks.STONE);
            });
        }, 10, () -> { // the restore's own check found no lever lying about: nothing dropped
            h.setBlock(home, Blocks.AIR);
            h.setBlock(landing, Blocks.AIR);
        });
    }

    /** RL-A9d (review A1.1): a held lava source gives nothing to a bucket or pump, and held TNT does not light. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public static void relocation_held_lava_and_tnt_give_nothing_up(GameTestHelper h) {
        ExactMoves.Plan p = open(h);
        ServerLevel level = h.getLevel();
        for (int[] c : new int[][]{{4, 5}, {6, 5}, {5, 4}, {5, 6}}) {
            h.setBlock(new BlockPos(c[0], 2, c[1]), Blocks.STONE);
        }
        h.setBlock(new BlockPos(5, 2, 5), Blocks.LAVA);
        h.setBlock(new BlockPos(3, 2, 3), Blocks.TNT);
        boolean[] gave = new boolean[2];
        ExactMoves.stopActAndRestore(h, p, 5, null, ExactMoves.Stop.ONCE_PLACED, () -> {
            BlockPos lava = h.absolutePos(new BlockPos(17, 2, 5)), tnt = h.absolutePos(new BlockPos(15, 2, 3));
            var state = level.getBlockState(lava);
            ensure(state.getBlock() instanceof net.minecraft.world.level.block.LiquidBlock, "the landing holds the lava: " + state);
            gave[0] = !((net.minecraft.world.level.block.LiquidBlock) state.getBlock()).pickupBlock(level, lava, state).isEmpty();
            net.minecraft.world.level.block.TntBlock.explode(level, tnt);
            gave[1] = !level.getEntitiesOfClass(net.minecraft.world.entity.item.PrimedTnt.class, new net.minecraft.world.phys.AABB(tnt).inflate(2)).isEmpty();
        }, 10, () -> {
            ensure(!gave[0], "the held lava source filled a bucket");
            ensure(!gave[1], "the held TNT was lit");
        });
    }

    /** RL-A9 (loose end of RL-A9d): a held waterlogged block and held powder snow fill no bucket, and stay as they are. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public static void relocation_a_held_waterlogged_block_and_powder_snow_give_nothing_up(GameTestHelper h) {
        ExactMoves.Plan p = open(h);
        ServerLevel level = h.getLevel();
        h.setBlock(new BlockPos(5, 2, 5), Blocks.OAK_FENCE.defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED, true));
        for (int[] c : new int[][]{{4, 5}, {6, 5}, {5, 4}, {5, 6}}) {
            h.setBlock(new BlockPos(c[0], 2, c[1]), Blocks.STONE); // the fence's water stays in
        }
        h.setBlock(new BlockPos(3, 2, 3), Blocks.POWDER_SNOW);
        java.util.List<String> gave = new java.util.ArrayList<>();
        ExactMoves.stopActAndRestore(h, p, 5, null, ExactMoves.Stop.ONCE_PLACED, () -> {
            for (BlockPos rel : new BlockPos[]{new BlockPos(17, 2, 5), new BlockPos(15, 2, 3), new BlockPos(5, 2, 5), new BlockPos(3, 2, 3)}) {
                BlockPos at = h.absolutePos(rel);
                var state = level.getBlockState(at);
                ensure(state.getBlock() instanceof net.minecraft.world.level.block.BucketPickup, "a block that fills a bucket stands at " + rel.toShortString() + ": " + state);
                ItemStack got = ((net.minecraft.world.level.block.BucketPickup) state.getBlock()).pickupBlock(level, at, state); // as a dispenser or a pump does
                if (!got.isEmpty() || level.getBlockState(at) != state) {
                    gave.add(rel.toShortString() + " gave " + got + ", now " + level.getBlockState(at));
                }
            }
        }, 10, () -> {
            ensure(gave.isEmpty(), "held blocks filled a bucket: " + gave);
            BlockPos free = h.absolutePos(new BlockPos(3, 4, 11)); // outside, nothing changes: the bucket fills and the water goes
            var fence = Blocks.OAK_FENCE.defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED, true);
            level.setBlock(free, fence, 2);
            ItemStack got = ((net.minecraft.world.level.block.BucketPickup) fence.getBlock()).pickupBlock(level, free, fence);
            boolean dry = level.getBlockState(free).is(Blocks.OAK_FENCE) && level.getFluidState(free).isEmpty();
            level.setBlock(free, Blocks.AIR.defaultBlockState(), 2);
            ensure(got.is(Items.WATER_BUCKET) && dry, "a waterlogged block that is not held gives its water as always: " + got);
        });
    }

    /**
     * RL-A9 (review A7.10): a screen that works from afar (another mod's: a wireless terminal, a remote) is closed as a move reads its
     * box, however far its player stands; one of Minecraft's own, far away, is left open.
     */
    @GameTest(template = EMPTY, batch = "relocation_menus", timeoutTicks = 1500)
    public static void relocation_a_move_closes_screens_that_reach_from_afar(GameTestHelper h) {
        ExactMoves.Plan p = open(h);
        var server = h.getLevel().getServer();
        var remote = MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        var chest = MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        for (var x : java.util.List.of(remote, chest)) {
            x.setPos(h.absolutePos(new BlockPos(5, 2, 5)).getX(), 200, h.absolutePos(BlockPos.ZERO).getZ()); // far above
        }
        remote.containerMenu = new net.minecraft.world.inventory.AbstractContainerMenu(null, 71) {
            @Override
            public ItemStack quickMoveStack(net.minecraft.world.entity.player.Player who, int slot) {
                return ItemStack.EMPTY;
            }

            @Override
            public boolean stillValid(net.minecraft.world.entity.player.Player who) {
                return true;
            }
        };
        chest.containerMenu = net.minecraft.world.inventory.ChestMenu.threeRows(72, chest.getInventory());
        var online = RelocationTestTeams.online(server);
        ExactMoves.Move[] m = new ExactMoves.Move[1];
        ExactMoves.Restore[] r = new ExactMoves.Restore[1];
        h.startSequence()
                .thenWaitUntil(() -> ensure(p.ready(), "loading both places"))
                .thenExecute(() -> {
                    online.add(remote);
                    online.add(chest);
                    m[0] = p.move();
                })
                .thenWaitUntil(() -> {
                    ensure(m[0] != null, "the move never started");
                    ensure(m[0].mover.finished(), "still moving");
                })
                .thenExecute(() -> {
                    ensure(remote.containerMenu == remote.inventoryMenu, "the screen that reaches from afar was left open");
                    ensure(chest.containerMenu != chest.inventoryMenu, "a chest open far away was closed");
                    // a restore closes them too, and a chest open at the landing
                    chest.setPos(new BlockPos(m[0].mover.to.min()).getCenter());
                    remote.containerMenu = net.minecraft.world.inventory.ChestMenu.threeRows(73, remote.getInventory());
                    r[0] = m[0].restore();
                })
                .thenWaitUntil(() -> {
                    ensure(r[0] != null, "the restore never started");
                    ensure(r[0].restorer.finished(), "still restoring");
                })
                .thenExecute(() -> {
                    online.remove(remote);
                    online.remove(chest);
                    m[0].forget();
                    ensure(remote.containerMenu != remote.inventoryMenu, "a chest open far away was closed by the restore");
                    ensure(chest.containerMenu == chest.inventoryMenu, "a chest open at the landing was left open by the restore");
                })
                .thenSucceed();
    }

    /**
     * RL-A9 (loose end of RL-A9e): a carried entity killed while its move still runs is noted too: the move's next step does not write
     * over the note, so a restore after a stop does not make it again.
     */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public static void relocation_a_carried_entity_killed_while_the_move_runs_is_not_made_again(GameTestHelper h) {
        ExactMoves.Plan p = open(h);
        ServerLevel level = h.getLevel();
        var cart = h.spawn(net.minecraft.world.entity.EntityType.CHEST_MINECART, new BlockPos(5, 2, 5));
        cart.setItem(0, new ItemStack(Items.DIAMOND, 12));
        java.util.UUID id = cart.getUUID();
        ExactMoves.Move[] m = new ExactMoves.Move[1];
        ExactMoves.Restore[] r = new ExactMoves.Restore[1];
        h.startSequence()
                .thenWaitUntil(() -> ensure(p.ready(), "loading both places"))
                .thenExecute(p::settleLanding)
                .thenIdle(5)
                .thenExecute(() -> m[0] = p.moveStopped(ExactMoves.STOPPED_BUDGET, ExactMoves.Stop.ONCE_CLEARED.phase(), 0, false))
                .thenWaitUntil(() -> {
                    ensure(m[0] != null, "the move never started");
                    ensure(m[0].mover.phase() == com.mrgregles.bsp_core.relocation.BlockMover.Phase.CLEAR, "clearing the old place: " + m[0].mover.phase());
                })
                .thenExecute(() -> {
                    var away = level.getEntity(id);
                    ensure(away != null, "the cart went to the landing");
                    away.kill(); // the move still runs: it writes its journal once more, as the old place is cleared
                })
                .thenWaitUntil(() -> {
                    ensure(m[0] != null, "the move never started");
                    m[0].assertStopped();
                })
                .thenExecute(() -> r[0] = m[0].restartAndRestore())
                .thenWaitUntil(() -> ensure(r[0] != null && r[0].restorer.finished(), "restoring"))
                .thenExecute(() -> {
                    ensure(level.getEntity(id) == null, "the restore made the killed cart again: " + level.getEntity(id));
                    m[0].forget();
                })
                .thenSucceed();
    }

    /** RL-A9d (review A2.1): carried entities in a held place cannot be hit, used or hurt while the places wait. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public static void relocation_held_entities_cannot_be_hit_used_or_hurt(GameTestHelper h) {
        ExactMoves.Plan p = open(h);
        var cart = h.spawn(net.minecraft.world.entity.EntityType.CHEST_MINECART, new BlockPos(5, 2, 5));
        cart.setItem(0, new ItemStack(Items.DIAMOND, 12));
        var pig = h.spawn(net.minecraft.world.entity.EntityType.PIG, new BlockPos(3, 2, 3));
        pig.setNoAi(true);
        ExactMoves.stopActAndRestore(h, p, 5, null, ExactMoves.Stop.ONCE_THE_ENTITIES_WENT, () -> {
            var player = MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.CREATIVE); // one hit breaks a cart
            player.moveTo(cart.getX(), cart.getY(), cart.getZ() - 1.5);
            player.attack(cart); // a raider breaking the cart for its chest
            player.interactOn(cart, net.minecraft.world.InteractionHand.MAIN_HAND); // or opening it
            pig.hurt(h.getLevel().damageSources().generic(), 100f);
            ensure(cart.isAlive() && !cart.isRemoved() && cart.getItem(0).getCount() == 12, "the held cart was broken or emptied");
            ensure(pig.isAlive(), "the held pig was hurt");
        }, 10, null);
    }

    /**
     * RL-A9d (review A2.1): a carried entity killed while its move waits (by anything the freeze does not stop) is gone for good: the
     * restore makes again only what a crash lost, never one that died while held (its contents would exist twice).
     */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public static void relocation_a_carried_entity_killed_while_held_is_not_made_again(GameTestHelper h) {
        ExactMoves.Plan p = open(h);
        ServerLevel level = h.getLevel();
        var cart = h.spawn(net.minecraft.world.entity.EntityType.CHEST_MINECART, new BlockPos(5, 2, 5));
        cart.setItem(0, new ItemStack(Items.DIAMOND, 12));
        java.util.UUID id = cart.getUUID();
        ExactMoves.Move[] m = new ExactMoves.Move[1];
        ExactMoves.Restore[] r = new ExactMoves.Restore[1];
        h.startSequence()
                .thenWaitUntil(() -> ensure(p.ready(), "loading both places"))
                .thenExecute(p::settleLanding)
                .thenIdle(5)
                .thenExecute(() -> m[0] = p.moveStopped(ExactMoves.STOPPED_BUDGET, ExactMoves.Stop.ONCE_THE_ENTITIES_WENT.phase(), 0, false))
                .thenWaitUntil(() -> {
                    ensure(m[0] != null, "the move never started");
                    m[0].assertStopped();
                })
                .thenExecute(() -> {
                    var away = level.getEntity(id);
                    ensure(away != null, "the cart went to the landing");
                    away.kill(); // killed while held
                    r[0] = m[0].restartAndRestore();
                })
                .thenWaitUntil(() -> ensure(r[0] != null && r[0].restorer.finished(), "restoring"))
                .thenExecute(() -> {
                    ensure(level.getEntity(id) == null, "the restore made the killed cart again: " + level.getEntity(id));
                    m[0].forget();
                })
                .thenSucceed();
    }

    /** The check for drops: an item that lay somewhere before the move and drifted in is no drop of the move's; a fresh one is. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public static void relocation_an_old_item_drifting_in_is_no_drop(GameTestHelper h) {
        ExactMoves.Plan p = open(h);
        ServerLevel level = h.getLevel();
        BlockPos at = h.absolutePos(new BlockPos(5, 2, 5));
        var before = p.loose().keySet();
        long since = level.getGameTime();
        h.runAfterDelay(20, () -> {
            var old = new net.minecraft.world.entity.item.ItemEntity(level, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, new ItemStack(Items.STONE_BUTTON));
            var tag = old.saveWithoutId(new net.minecraft.nbt.CompoundTag());
            tag.putShort("Age", (short) 400);
            old.load(tag);
            level.addFreshEntity(old);
            ensure(p.loose().containsKey(old.getUUID()) && p.dropped(before, since).isEmpty(), "the old one is no drop: " + p.dropped(before, since));
            var fresh = new net.minecraft.world.entity.item.ItemEntity(level, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, new ItemStack(Items.DIAMOND));
            level.addFreshEntity(fresh);
            ensure(p.dropped(before, since).size() == 1, "the fresh one is: " + p.dropped(before, since));
            old.discard();
            fresh.discard();
            p.release();
            h.succeed();
        });
    }

    /** Saves the world as a stop does, then reads the chunk of {@code at} back from disk: whether a block tick waits there. */
    private static boolean savedTick(ServerLevel level, BlockPos at) {
        level.getChunkSource().save(true);
        return level.getChunkSource().chunkMap.read(new net.minecraft.world.level.ChunkPos(at)).join().map(chunk -> {
            for (net.minecraft.nbt.Tag t : chunk.getList("block_ticks", net.minecraft.nbt.Tag.TAG_COMPOUND)) {
                var tick = (net.minecraft.nbt.CompoundTag) t;
                if (tick.getInt("x") == at.getX() && tick.getInt("y") == at.getY() && tick.getInt("z") == at.getZ()) {
                    return true;
                }
            }
            return false;
        }).orElse(false);
    }

    /** What a save of the world leaves behind: every chunk of {@code box} unchanged since. */
    private static void asSaved(ServerLevel level, Box box) {
        for (int x = box.min().getX() >> 4; x <= box.max().getX() >> 4; x++) {
            for (int z = box.min().getZ() >> 4; z <= box.max().getZ() >> 4; z++) {
                level.getChunk(x, z).setUnsaved(false);
            }
        }
    }

    /**
     * A move and a restore queue the scheduled ticks last. Had the world been saved since the last block was set, they were in no save
     * (queueing one does not mark its chunk), and a pressed button stayed pressed after a restart. Here the world is saved in every tick.
     */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1600)
    public static void relocation_scheduled_ticks_are_saved_after_a_save_just_before(GameTestHelper h) {
        ExactMoves.Plan p = open(h);
        ServerLevel level = h.getLevel();
        BlockPos button = new BlockPos(5, 2, 5), home = h.absolutePos(button), landing = home.offset(EAST);
        ExactMoves.Move[] m = new ExactMoves.Move[1];
        ExactMoves.Restore[] r = new ExactMoves.Restore[1];
        h.startSequence()
                .thenWaitUntil(() -> ensure(p.ready(), "loading both places"))
                .thenExecute(p::settleLanding)
                .thenIdle(2)
                .thenExecute(() -> {
                    h.setBlock(button, Blocks.STONE_BUTTON.defaultBlockState().setValue(net.minecraft.world.level.block.ButtonBlock.FACE,
                            net.minecraft.world.level.block.state.properties.AttachFace.FLOOR).setValue(net.minecraft.world.level.block.ButtonBlock.POWERED, true));
                    level.scheduleTick(home, Blocks.STONE_BUTTON, 100_000);
                    m[0] = p.moveNormally(8); // slow enough that the last tick only wakes the faces
                })
                .thenWaitUntil(() -> {
                    ensure(m[0] != null, "the move never started");
                    if (!m[0].mover.finished()) {
                        asSaved(level, p.to);
                    }
                    ensure(m[0].mover.finished(), "moving");
                    ensure(savedTick(level, landing), "the landing's chunk on disk holds the button's tick");
                    ensure(level.getBlockTicks().hasScheduledTick(landing, Blocks.STONE_BUTTON), "the button's tick waits at the landing");
                })
                .thenExecute(() -> r[0] = m[0].restore())
                .thenWaitUntil(() -> {
                    ensure(r[0] != null, "the restore never started");
                    if (!r[0].restorer.finished()) {
                        asSaved(level, p.from);
                    }
                    ensure(r[0].restorer.finished(), "restoring");
                    ensure(savedTick(level, home), "the old place's chunk on disk holds the button's tick");
                    ensure(level.getBlockTicks().hasScheduledTick(home, Blocks.STONE_BUTTON), "the button's tick waits at home");
                })
                .thenExecute(() -> {
                    m[0].forget();
                    h.setBlock(button, Blocks.AIR);
                })
                .thenSucceed();
    }

    /** RL-A9d (review A1.3): a hopper under a held landing's chest takes nothing from it. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public static void relocation_a_hopper_takes_nothing_from_a_held_landing(GameTestHelper h) {
        ExactMoves.Plan p = open(h);
        h.setBlock(new BlockPos(5, 1, 5), Blocks.CHEST); // in the floor: its copy at the landing has a hopper just below, outside
        container(h, new BlockPos(5, 1, 5), 0, new ItemStack(Items.DIAMOND, 10));
        BlockPos hopper = new BlockPos(17, 0, 5);
        ExactMoves.stopActAndRestore(h, p, 5, null, ExactMoves.Stop.ONCE_PLACED,
                () -> h.setBlock(hopper, Blocks.HOPPER.defaultBlockState().setValue(net.minecraft.world.level.block.HopperBlock.FACING, Direction.DOWN)),
                40, () -> {
                    ensure(((Container) h.getBlockEntity(hopper)).isEmpty(), "the hopper took from the held landing's chest");
                    h.setBlock(hopper, Blocks.AIR);
                });
    }

    /**
     * RL-A9d (review A2.2): what a pipe or machine takes out of a held landing's container (the freeze cannot stop every mod) is not made
     * twice: a stopped move's restore brings the container home as it stands at the landing, not from the backup.
     */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public static void relocation_a_stopped_restore_brings_home_what_the_landing_holds(GameTestHelper h) {
        ExactMoves.Plan p = open(h);
        h.setBlock(new BlockPos(5, 2, 5), Blocks.CHEST);
        container(h, new BlockPos(5, 2, 5), 0, new ItemStack(Items.DIAMOND, 10));
        BlockPos outside = new BlockPos(17, 2, 11);
        ExactMoves.Move[] m = new ExactMoves.Move[1];
        ExactMoves.Restore[] r = new ExactMoves.Restore[1];
        h.startSequence()
                .thenWaitUntil(() -> ensure(p.ready(), "loading both places"))
                .thenExecute(p::settleLanding)
                .thenIdle(5)
                .thenExecute(() -> m[0] = p.moveStopped(ExactMoves.STOPPED_BUDGET, ExactMoves.Stop.ONCE_PLACED.phase(), 0, false))
                .thenWaitUntil(() -> {
                    ensure(m[0] != null, "the move never started");
                    m[0].assertStopped();
                })
                .thenExecute(() -> {
                    // as a pipe would: through the landing chest's item handler, into a chest outside
                    var landing = h.getBlockEntity(new BlockPos(17, 2, 5));
                    ensure(landing != null, "the landing holds the chest");
                    ItemStack taken = landing.getCapability(ForgeCapabilities.ITEM_HANDLER, Direction.UP).map(i -> i.extractItem(0, 4, false)).orElse(ItemStack.EMPTY);
                    ensure(taken.getCount() == 4, "4 diamonds taken: " + taken);
                    h.setBlock(outside, Blocks.CHEST);
                    container(h, outside, 0, taken);
                    r[0] = m[0].restartAndRestore();
                })
                .thenWaitUntil(() -> ensure(r[0] != null && r[0].restorer.finished(), "restoring"))
                .thenExecute(() -> {
                    int home = ((Container) h.getBlockEntity(new BlockPos(5, 2, 5))).getItem(0).getCount();
                    int out = ((Container) h.getBlockEntity(outside)).getItem(0).getCount();
                    ensure(home == 6 && out == 4, "10 diamonds in all, as before: " + home + " at home, " + out + " outside");
                    ((Container) h.getBlockEntity(outside)).clearContent();
                    h.setBlock(outside, Blocks.AIR);
                    m[0].forget();
                })
                .thenSucceed();
    }

    /** RL-A9d (review A1.7): a working move may change its own held places only, never another move's. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 600)
    public static void relocation_a_working_move_may_not_change_another_held_place(GameTestHelper h) {
        roof(h);
        ServerLevel level = h.getLevel();
        ExactMoves.Plan a = ExactMoves.plan(level, box(h, BlockPos.ZERO), EAST), b = ExactMoves.plan(level, box(h, TWIN), EAST);
        floor(h, BlockPos.ZERO);
        floor(h, TWIN);
        ExactMoves.Move[] m = new ExactMoves.Move[2];
        ExactMoves.Restore[] r = new ExactMoves.Restore[2];
        h.startSequence()
                .thenWaitUntil(() -> ensure(a.ready() && b.ready(), "loading the places"))
                .thenExecute(() -> {
                    a.settleLanding();
                    b.settleLanding();
                })
                .thenIdle(2)
                .thenExecute(() -> {
                    m[0] = a.moveStopped(ExactMoves.STOPPED_BUDGET, ExactMoves.Stop.ONCE_PLACED.phase(), 0, false);
                    m[1] = b.moveStopped(ExactMoves.STOPPED_BUDGET, ExactMoves.Stop.ONCE_PLACED.phase(), 0, false);
                })
                .thenWaitUntil(() -> {
                    ensure(m[0] != null && m[1] != null, "the moves never started");
                    m[0].assertStopped();
                    m[1].assertStopped();
                })
                .thenExecute(() -> {
                    BlockPos inA = h.absolutePos(new BlockPos(5, 3, 5)), inB = h.absolutePos(new BlockPos(5, 3, 17));
                    boolean[] seen = new boolean[2];
                    com.mrgregles.bsp_core.relocation.Freeze.asWork(m[0].mover.id, () -> {
                        seen[0] = com.mrgregles.bsp_core.relocation.Freeze.guards(level, inA);
                        seen[1] = com.mrgregles.bsp_core.relocation.Freeze.guards(level, inB);
                    });
                    r[0] = m[0].restartAndRestore(); // first, so the places are let go whatever the checks say
                    r[1] = m[1].restartAndRestore();
                    ensure(!seen[0], "a working move may change its own held place");
                    ensure(seen[1], "a working move could change another move's held place");
                })
                .thenWaitUntil(() -> {
                    ensure(r[0] != null && r[1] != null, "the restores never started"); // a failed step before: fail here, never crash
                    r[0].assertBack();
                    r[1].assertBack();
                })
                .thenExecute(() -> {
                    m[0].forget();
                    m[1].forget();
                })
                .thenSucceed();
    }

    /** Saved data for {@link #relocation_the_exact_copy_reads_positions_however_a_mod_writes_them}. */
    private static final class Written extends net.minecraft.world.level.saveddata.SavedData {
        private final net.minecraft.nbt.CompoundTag data;

        Written(net.minecraft.nbt.CompoundTag data) {
            this.data = data;
        }

        @Override
        public net.minecraft.nbt.CompoundTag save(net.minecraft.nbt.CompoundTag tag) {
            return tag.merge(data);
        }
    }

    /**
     * RL-A9k (review A7.4, A7.5): the record finds a position in saved data in every way mods write one, so a left or lost record of any
     * shows as a difference; and it says what the record stands under and beside.
     */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 40)
    public static void relocation_the_exact_copy_reads_positions_however_a_mod_writes_them(GameTestHelper h) {
        Box box = box(h, BlockPos.ZERO);
        BlockPos at = box.min().offset(2, 3, 4);
        int x = at.getX(), y = at.getY(), z = at.getZ();
        java.util.Map<String, net.minecraft.nbt.Tag> ways = new java.util.LinkedHashMap<>();
        ways.put("commas", net.minecraft.nbt.StringTag.valueOf(x + "," + y + "," + z));
        ways.put("commas_and_spaces", net.minecraft.nbt.StringTag.valueOf(x + ", " + y + ", " + z));
        ways.put("semicolons", net.minecraft.nbt.StringTag.valueOf(x + ";" + y + ";" + z));
        ways.put("packed_text", net.minecraft.nbt.StringTag.valueOf(Long.toString(at.asLong())));
        ways.put("packed", net.minecraft.nbt.LongTag.valueOf(at.asLong()));
        ways.put("ints", new net.minecraft.nbt.IntArrayTag(new int[]{x, y, z}));
        net.minecraft.nbt.ListTag ints = new net.minecraft.nbt.ListTag(), doubles = new net.minecraft.nbt.ListTag();
        for (int v : new int[]{x, y, z}) {
            ints.add(net.minecraft.nbt.IntTag.valueOf(v));
            doubles.add(net.minecraft.nbt.DoubleTag.valueOf(v + 0.5));
        }
        ways.put("int_list", ints);
        ways.put("double_list", doubles);
        ways.put("compound", net.minecraft.nbt.NbtUtils.writeBlockPos(at));
        net.minecraft.nbt.CompoundTag data = new net.minecraft.nbt.CompoundTag();
        ways.forEach((name, tag) -> {
            net.minecraft.nbt.CompoundTag c = new net.minecraft.nbt.CompoundTag();
            c.put("where", tag);
            data.put("as_" + name, c);
        });
        net.minecraft.nbt.CompoundTag keys = new net.minecraft.nbt.CompoundTag();
        keys.putInt(Long.toString(at.asLong()), 5);
        data.put("as_a_key", keys);
        net.minecraft.nbt.CompoundTag network = new net.minecraft.nbt.CompoundTag(), members = new net.minecraft.nbt.CompoundTag();
        network.putInt("energy", 77);
        members.put("one", net.minecraft.nbt.NbtUtils.writeBlockPos(at));
        network.put("members", members);
        net.minecraft.nbt.CompoundTag networks = new net.minecraft.nbt.CompoundTag();
        networks.put("n1", network);
        data.put("networks", networks);
        var storage = h.getLevel().getDataStorage();
        storage.set("bsp_core_test_positions", new Written(data));
        try {
            var found = com.mrgregles.bsp_core.relocation.ExactCopy.take(h.getLevel(), box).entries.entrySet().stream()
                    .filter(e -> e.getKey().contains("bsp_core_test_positions")).map(java.util.Map.Entry::getValue).toList();
            for (String name : ways.keySet()) {
                h.assertTrue(found.stream().anyMatch(r -> r.contains("as_" + name) && r.contains("@(2")), "a position written as "
                        + name + " is read, and relative: " + found);
            }
            h.assertTrue(found.stream().anyMatch(r -> r.contains("as_a_key") && r.contains("@(2,3,4)")), "a packed position in a key is read: " + found);
            h.assertTrue(found.stream().anyMatch(r -> r.contains("/networks/n1") && r.contains("energy=77")), "a record says what it stands under and beside: " + found);
        } finally {
            storage.set("bsp_core_test_positions", new Written(new net.minecraft.nbt.CompoundTag()));
        }
        h.succeed();
    }

    /** One look of the totem's Harvest, as it takes once a second. */
    private static void harvest(GameTestHelper h, com.mrgregles.bsp_core.totem.ShatterTotemBlockEntity totem) {
        try {
            var step = totem.getClass().getDeclaredMethod("harvestStep", ServerLevel.class);
            step.setAccessible(true);
            step.invoke(totem, h.getLevel());
        } catch (ReflectiveOperationException e) {
            throw new GameTestAssertException("Harvest could not look: " + e);
        }
    }

    /**
     * RL-A9l: a Harvest totem outside a move's places grows nothing in them while they wait, and the ore it owes there is not lost: it
     * grows once the places are let go.
     */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public static void relocation_harvest_waits_for_a_held_place_and_grows_after(GameTestHelper h) {
        ExactMoves.Plan p = open(h);
        BspGameTests.harvestOffWhenOver(h);
        BlockPos at = new BlockPos(5, 2, 14), spot = new BlockPos(17, 3, 5); // the spot is in the landing
        h.setBlock(at, ModBlocks.SHATTER_TOTEM.get());
        var totem = (com.mrgregles.bsp_core.totem.ShatterTotemBlockEntity) h.getBlockEntity(at);
        totem.setOwner(new com.mrgregles.bsp_core.totem.TotemOwner(java.util.UUID.randomUUID(), "Tester"));
        var ore = ModBlocks.TETRIUM_ORE.get().defaultBlockState();
        var harvest = com.mrgregles.bsp_core.totem.TotemUpgrades.Buff.HARVEST;
        ExactMoves.stopActAndRestore(h, p, 5, null, ExactMoves.Stop.ONCE_PLACED, () -> {
            totem.setUpgradeLevel(harvest, 4);
            totem.harvestRecord(h.absolutePos(spot), ore);
            var tag = totem.saveWithoutMetadata();
            tag.getList("Harvest", net.minecraft.nbt.Tag.TAG_COMPOUND).getCompound(0).putLong("At", -100_000); // mined long ago, however young the test world is
            tag.putLong("HarvestLast", -100_000);
            totem.load(tag);
            ensure(totem.harvestWaiting() == 1 && totem.harvestFed(), "one ore waits, and the totem can feed it");
            harvest(h, totem);
            ensure(h.getBlockState(spot).isAir(), "nothing grows in a held place: " + h.getBlockState(spot));
            ensure(totem.harvestWaiting() == 1, "the ore still waits");
            totem.setUpgradeLevel(harvest, 0); // so it does not grow between the restore and its check
        }, 5, () -> {
            totem.setUpgradeLevel(harvest, 4);
            harvest(h, totem);
            ensure(h.getBlockState(spot).is(ore.getBlock()) && totem.harvestWaiting() == 0, "the ore grew once the place was let go: " + h.getBlockState(spot)
                    + ", " + totem.harvestWaiting() + " waiting");
            totem.setUpgradeLevel(harvest, 0);
            h.setBlock(spot, Blocks.AIR);
            h.setBlock(at, Blocks.AIR);
        });
    }
}
