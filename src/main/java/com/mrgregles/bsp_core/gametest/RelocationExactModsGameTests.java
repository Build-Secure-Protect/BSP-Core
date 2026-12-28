package com.mrgregles.bsp_core.gametest;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.gametest.RiftPipeGameTests.R;
import com.mrgregles.bsp_core.relocation.Box;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Completion Plan RL-A5: pack mods' blocks the every-block sweep found not exact, each built as a player would have it, moved and
 * restored through the exact-copy record ({@link ExactMoves}); {@code -PwithPipes}, else skipped. Both places walled.
 * <ul>
 *   <li>Integrated Dynamics: a cable line with a battery and a generator forms one network; after the jump the landing holds that
 *   network in the jump's own tick and nothing of it stays at the old place ({@code IntegratedDynamicsHandler}).</li>
 *   <li>RFTools: a matter receiver no one has set up (no allowed-players list) keeps its destination row exactly.</li>
 * </ul>
 */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class RelocationExactModsGameTests {
    private static final String EMPTY = "empty";
    private static final String BATCH = "relocation_exact_mods";
    private static final Vec3i EAST = new Vec3i(12, 0, 0);

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new GameTestAssertException(what);
        }
    }

    private static ExactMoves.Plan plan(GameTestHelper h) {
        for (int x = 0; x <= 23; x++) {
            for (int z = 0; z <= 23; z++) {
                h.setBlock(new BlockPos(x, 9, z), Blocks.BARRIER);
            }
        }
        Box base = Box.of(h.getLevel().dimension(), h.absolutePos(new BlockPos(1, 1, 1)), h.absolutePos(new BlockPos(9, 6, 9)));
        ExactMoves.Plan p = ExactMoves.plan(h.getLevel(), base, EAST);
        for (int x = 1; x <= 9; x++) {
            for (int z = 1; z <= 9; z++) {
                h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
            }
        }
        return p;
    }

    /** The Integrated Dynamics network of the block at {@code rel} (relative), or null. */
    private static Object network(GameTestHelper h, BlockPos rel) {
        return networkIn(h.getLevel(), h.absolutePos(rel));
    }

    private static Object networkIn(net.minecraft.server.level.ServerLevel level, BlockPos at) {
        Object lazy = R.callStatic(R.cls("org.cyclops.integrateddynamics.core.helper.NetworkHelpers"), "getNetwork", level, at, null);
        return ((LazyOptional<?>) lazy).orElse(null);
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 600)
    public static void relocation_integrated_dynamics_network_moves_exactly(GameTestHelper h) {
        relocation_integrated_dynamics_network_moves_exactly(h, null);
    }

    /** RL-A7e: the same, the move stopped (once the entities went) and restored. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 800)
    public static void relocation_integrated_dynamics_network_stopped_once_the_entities_went(GameTestHelper h) {
        relocation_integrated_dynamics_network_moves_exactly(h, ExactMoves.Stop.ONCE_THE_ENTITIES_WENT);
    }

    /** RL-A7e: the same, the move stopped partway through building the landing (the blocks lifted out, nothing given to the landing yet). */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 800)
    public static void relocation_integrated_dynamics_network_stopped_partway_through_place(GameTestHelper h) {
        relocation_integrated_dynamics_network_moves_exactly(h, ExactMoves.Stop.PARTWAY_THROUGH_PLACE);
    }

    private static void relocation_integrated_dynamics_network_moves_exactly(GameTestHelper h, @javax.annotation.Nullable ExactMoves.Stop stop) {
        if (RiftPipeGameTests.skipped(h, "relocation_integrated_dynamics_network_moves_exactly", "integrateddynamics")) {
            return;
        }
        ExactMoves.Plan plan = plan(h);
        BlockPos[] cables = {new BlockPos(3, 2, 5), new BlockPos(4, 2, 5), new BlockPos(5, 2, 5)};
        for (BlockPos c : cables) {
            h.setBlock(c, RiftPipeGameTests.block("integrateddynamics:cable"));
        }
        h.setBlock(new BlockPos(2, 2, 5), RiftPipeGameTests.block("integrateddynamics:energy_battery"));
        h.setBlock(new BlockPos(6, 2, 5), RiftPipeGameTests.block("integrateddynamics:coal_generator"));
        ExactMoves.moveOrStop(h, plan, stop, 10, () -> {
            Object net = network(h, cables[0]);
            check(net != null && net == network(h, cables[2]) && net == network(h, new BlockPos(2, 2, 5)), "the line forms one network before the jump");
        }, 0, m -> {
            Object net = network(h, cables[0].offset(EAST));
            check(net != null && net == network(h, cables[2].offset(EAST)) && net == network(h, new BlockPos(6, 2, 5).offset(EAST)),
                    "the landing's line is one network in the jump's own tick");
        });
    }

    /** An Integrated Dynamics network to the Nether and back: one network there in the jump's own tick, none left here. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 800)
    public static void relocation_integrated_dynamics_network_to_the_nether_and_back(GameTestHelper h) {
        integratedToTheNether(h, null);
    }

    /** The same, stopped once the entities went (its networks stand in the Nether) and restored. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 800)
    public static void relocation_integrated_dynamics_network_to_the_nether_stopped_once_the_entities_went(GameTestHelper h) {
        integratedToTheNether(h, ExactMoves.Stop.ONCE_THE_ENTITIES_WENT);
    }

    /** The same, stopped partway through building the landing (lifted here, not begun there) and restored. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 800)
    public static void relocation_integrated_dynamics_network_to_the_nether_stopped_partway_through_place(GameTestHelper h) {
        integratedToTheNether(h, ExactMoves.Stop.PARTWAY_THROUGH_PLACE);
    }

    private static void integratedToTheNether(GameTestHelper h, @javax.annotation.Nullable ExactMoves.Stop stop) {
        if (RiftPipeGameTests.skipped(h, "relocation_integrated_dynamics_network_to_the_nether_and_back", "integrateddynamics")) {
            return;
        }
        for (int x = 0; x <= 23; x++) {
            for (int z = 0; z <= 23; z++) {
                h.setBlock(new BlockPos(x, 9, z), Blocks.BARRIER);
            }
        }
        var nether = h.getLevel().getServer().getLevel(net.minecraft.world.level.Level.NETHER);
        Box from = Box.of(h.getLevel().dimension(), h.absolutePos(new BlockPos(1, 1, 1)), h.absolutePos(new BlockPos(9, 6, 9)));
        Vec3i up = new Vec3i(0, 200 - from.min().getY(), 0);
        ExactMoves.Plan plan = ExactMoves.plan(h.getLevel(), from, nether, up, null);
        for (int x = 1; x <= 9; x++) {
            for (int z = 1; z <= 9; z++) {
                h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
            }
        }
        BlockPos battery = new BlockPos(2, 2, 5), first = new BlockPos(3, 2, 5), last = new BlockPos(5, 2, 5), generator = new BlockPos(6, 2, 5);
        for (int x = first.getX(); x <= last.getX(); x++) {
            h.setBlock(new BlockPos(x, 2, 5), RiftPipeGameTests.block("integrateddynamics:cable"));
        }
        h.setBlock(battery, RiftPipeGameTests.block("integrateddynamics:energy_battery"));
        h.setBlock(generator, RiftPipeGameTests.block("integrateddynamics:coal_generator"));
        ExactMoves.moveOrStop(h, plan, stop, 10, () -> {
            Object net = network(h, first);
            check(net != null && net == network(h, last) && net == network(h, battery) && net == network(h, generator), "one network before the jump");
        }, 0, m -> {
            Object net = networkIn(nether, h.absolutePos(first).offset(up));
            check(net != null && net == networkIn(nether, h.absolutePos(last).offset(up)) && net == networkIn(nether, h.absolutePos(battery).offset(up))
                    && net == networkIn(nether, h.absolutePos(generator).offset(up)), "one network in the Nether in the jump's own tick");
            check(network(h, first) == null, "and none here");
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void relocation_rftools_bare_receiver_moves_exactly(GameTestHelper h) {
        relocation_rftools_bare_receiver_moves_exactly(h, null);
    }

    /** RL-A7e: the same, the move stopped (partway through clear) and restored. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 800)
    public static void relocation_rftools_bare_receiver_stopped_partway_through_clear(GameTestHelper h) {
        relocation_rftools_bare_receiver_moves_exactly(h, ExactMoves.Stop.PARTWAY_THROUGH_CLEAR);
    }

    private static void relocation_rftools_bare_receiver_moves_exactly(GameTestHelper h, @javax.annotation.Nullable ExactMoves.Stop stop) {
        if (RiftPipeGameTests.skipped(h, "relocation_rftools_bare_receiver_moves_exactly", "rftoolsutility")) {
            return;
        }
        ExactMoves.Plan plan = plan(h);
        h.setBlock(new BlockPos(5, 2, 5), RiftPipeGameTests.block("rftoolsutility:matter_receiver"));
        BlockPos at = h.absolutePos(new BlockPos(5, 2, 5));
        ExactMoves.moveOrStop(h, plan, stop, 10, () -> {
            Object d = R.call(destinations(h), "getDestination", net.minecraft.core.GlobalPos.of(h.getLevel().dimension(), at));
            check(d != null && R.call(d, "getAllowedPlayers") == null, "the receiver lists itself, with no allowed-players list");
        }, 0, null, () -> R.call(destinations(h), "removeDestination", at, h.getLevel().dimension()));
    }

    private static Object destinations(GameTestHelper h) {
        return R.callStatic(R.cls("mcjty.rftoolsutility.modules.teleporter.data.TeleportDestinations"), "get", h.getLevel());
    }

    /** Voltaic's permanent radiation sources in the world at {@code rel}, asked of its own manager. */
    private static int radiation(GameTestHelper h, BlockPos rel) {
        Object cap = R.getStatic(R.cls("voltaic.registers.VoltaicCapabilities"), "CAPABILITY_RADIATIONMANAGER");
        Object manager = h.getLevel().getCapability((net.minecraftforge.common.capabilities.Capability<?>) cap).orElseThrow(() -> new GameTestAssertException("the world has a radiation manager"));
        BlockPos at = h.absolutePos(rel);
        int n = 0;
        for (Object source : (java.util.Collection<?>) R.call(manager, "getPermanentSources", h.getLevel())) {
            if (at.equals(R.call(source, "location"))) {
                n++;
            }
        }
        return n;
    }

    /** Voltaic's own map of sources that run out ({@code temporarySources} or {@code fadingSources}). */
    @SuppressWarnings("unchecked")
    private static java.util.Map<BlockPos, Object> running(GameTestHelper h, String map) {
        Object cap = R.getStatic(R.cls("voltaic.registers.VoltaicCapabilities"), "CAPABILITY_RADIATIONMANAGER");
        return (java.util.Map<BlockPos, Object>) R.get(h.getLevel().getCapability((net.minecraftforge.common.capabilities.Capability<?>) cap)
                .orElseThrow(() -> new GameTestAssertException("the world has a radiation manager")), map);
    }

    /** RL-A9k (gap G24): a block of raw uranium gives its radiation at the landing, once, and none is left at the old place; back again too. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 600)
    public static void relocation_a_radioactive_block_takes_its_radiation_along(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_a_radioactive_block_takes_its_radiation_along", "electrodynamics")) {
            return;
        }
        ExactMoves.Plan plan = plan(h);
        BlockPos at = new BlockPos(5, 2, 5);
        h.setBlock(at, RiftPipeGameTests.block("electrodynamics:raworeblockuranium"));
        BlockPos old = h.absolutePos(at), now = old.offset(EAST);
        ExactMoves.moveOrStop(h, plan, null, 5, () -> {
            check(radiation(h, at) == 1, "the block gives radiation before the move: " + radiation(h, at));
            for (String[] m : new String[][]{{"temporarySources", "Temporary"}, {"fadingSources", "Fading"}}) {
                Class<?> c = R.cls("voltaic.api.radiation.util.IRadiationManager$" + m[1] + "RadiationSource");
                try { // as a machine leaves them, weak
                    running(h, m[0]).put(old, m[1].equals("Fading") ? c.getConstructor(int.class, double.class, double.class, BlockPos.class).newInstance(2, 1.0, 5000.0, old)
                            : c.getConstructor(int.class, double.class, double.class, boolean.class, int.class, BlockPos.class).newInstance(100000, 1.0, 5.0, false, 2, old));
                } catch (ReflectiveOperationException e) {
                    throw new GameTestAssertException(e.toString());
                }
            }
        }, 0, m -> {
            check(radiation(h, at.offset(EAST)) == 1 && radiation(h, at) == 0, "one source at the landing and none at the old place: "
                    + radiation(h, at.offset(EAST)) + ", " + radiation(h, at));
            for (String map : new String[]{"temporarySources", "fadingSources"}) {
                Object s = running(h, map).get(now);
                check(s != null && now.equals(R.get(s, "position")) && !running(h, map).containsKey(old), "what runs out went along too (" + map + ")");
                running(h, map).remove(now);
            }
        });
    }

    /**
     * Create's hose pulleys outside two held places (the old place and the landing of a stopped move): they take no water out of either
     * and pour none in, and the restore is exact.
     */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 800)
    public static void relocation_a_hose_pulley_takes_and_pours_nothing_in_a_held_place(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_a_hose_pulley_takes_and_pours_nothing_in_a_held_place", "create")) {
            return;
        }
        for (int x = 0; x <= 23; x++) {
            for (int z = 0; z <= 23; z++) {
                h.setBlock(new BlockPos(x, 9, z), Blocks.BARRIER);
            }
        }
        Box base = Box.of(h.getLevel().dimension(), h.absolutePos(new BlockPos(1, 1, 1)), h.absolutePos(new BlockPos(9, 6, 9)));
        ExactMoves.Plan plan = ExactMoves.plan(h.getLevel(), base, h.getLevel(), EAST, null, false);
        for (int x = 1; x <= 9; x++) {
            for (int z = 1; z <= 9; z++) {
                h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
            }
        }
        for (int x = 2; x <= 8; x++) { // two cups: water at x 3, nothing at x 7
            for (int z = 4; z <= 6; z++) {
                h.setBlock(new BlockPos(x, 2, z), Blocks.STONE);
            }
        }
        h.setBlock(new BlockPos(3, 2, 5), Blocks.WATER);
        h.setBlock(new BlockPos(7, 2, 5), Blocks.AIR);
        BlockPos[] take = {new BlockPos(3, 8, 5), new BlockPos(15, 8, 5)}, pour = {new BlockPos(7, 8, 5), new BlockPos(19, 8, 5)};
        int[] taken = new int[2], poured = new int[2];
        ExactMoves.stopActAndRestore(h, plan, 10, null, ExactMoves.Stop.ONCE_PLACED, () -> {
            for (int i = 0; i < 2; i++) {
                check(h.getBlockState(take[i].below(6)).is(Blocks.WATER), "water stands in the held place " + i);
                h.setBlock(take[i], RiftPipeGameTests.block("create:hose_pulley"));
                h.setBlock(pour[i], RiftPipeGameTests.block("create:hose_pulley"));
            }
            for (int t = 2; t <= 50; t++) {
                h.runAfterDelay(t, () -> {
                    for (int i = 0; i < 2; i++) {
                        taken[i] += pulley(h, take[i]).drain(1000, net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE).getAmount();
                        poured[i] += pulley(h, pour[i]).fill(new net.minecraftforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.WATER, 1000),
                                net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
                    }
                });
            }
        }, 60, () -> {
            for (int i = 0; i < 2; i++) {
                h.setBlock(take[i], Blocks.AIR);
                h.setBlock(pour[i], Blocks.AIR);
            }
            check(taken[0] == 0 && taken[1] == 0, "no water comes out of a held place: " + taken[0] + ", " + taken[1]);
            // a pulley's own tank takes a bucket and a half; more went into the held place, and was lost
            check(poured[0] <= 1500 && poured[1] <= 1500, "no water goes into a held place: " + poured[0] + ", " + poured[1]);
        });
    }

    /** The hose pulley at {@code at} (relative) with its hose let down 6 blocks, as a fluid handler. */
    private static net.minecraftforge.fluids.capability.IFluidHandler pulley(GameTestHelper h, BlockPos at) {
        var be = h.getBlockEntity(at);
        check(be != null, "the hose pulley stands");
        try {
            var offset = be.getClass().getDeclaredField("offset");
            offset.setAccessible(true);
            Object o = offset.get(be);
            o.getClass().getMethod("startWithValue", double.class).invoke(o, 6.0);
            var moving = be.getClass().getDeclaredField("isMoving");
            moving.setAccessible(true);
            moving.setBoolean(be, false);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        for (var side : net.minecraft.core.Direction.values()) {
            var f = be.getCapability(net.minecraftforge.common.capabilities.ForgeCapabilities.FLUID_HANDLER, side).orElse(null);
            if (f != null) {
                return f;
            }
        }
        throw new GameTestAssertException("the hose pulley has a fluid side");
    }

    /**
     * Other mods' ways to take a block out of the world, tried on both places of a stopped move: working out its drops, a Create bearing, an
     * open pipe end, a Ranged Pumps pump and RFTools' Builder (each mod where loaded). None gets anything, and the restore is exact.
     */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 800)
    public static void relocation_other_mods_machines_take_nothing_from_a_held_place(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_other_mods_machines_take_nothing_from_a_held_place", "create")) {
            return;
        }
        for (int x = 0; x <= 23; x++) {
            for (int z = 0; z <= 23; z++) {
                h.setBlock(new BlockPos(x, 9, z), Blocks.BARRIER);
            }
        }
        var level = h.getLevel();
        Box base = Box.of(level.dimension(), h.absolutePos(new BlockPos(1, 1, 1)), h.absolutePos(new BlockPos(9, 6, 9)));
        ExactMoves.Plan plan = ExactMoves.plan(level, base, level, EAST, null, false);
        for (int x = 1; x <= 9; x++) {
            for (int z = 1; z <= 9; z++) {
                h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
            }
        }
        for (int x = 2; x <= 4; x++) {
            for (int z = 4; z <= 6; z++) {
                h.setBlock(new BlockPos(x, 2, z), Blocks.STONE);
            }
        }
        h.setBlock(new BlockPos(3, 2, 5), Blocks.WATER);
        BlockPos chest = new BlockPos(9, 2, 5); // at the east edge
        h.setBlock(chest, Blocks.CHEST);
        ((net.minecraft.world.Container) h.getBlockEntity(chest)).setItem(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND, 10));
        // a spring at the east edge, kept in by glass outside until a machine takes the glass's place
        BlockPos spring = new BlockPos(9, 4, 5);
        for (BlockPos p : new BlockPos[]{spring.west(), spring.north(), spring.south(), spring.below(), spring.east(), spring.east().offset(EAST)}) {
            h.setBlock(p, Blocks.GLASS);
        }
        h.setBlock(spring, Blocks.WATER);
        java.util.List<String> took = new java.util.ArrayList<>();
        ExactMoves.stopActAndRestore(h, plan, 10, null, ExactMoves.Stop.ONCE_PLACED, () -> {
            takeTheSpring(h, spring.offset(EAST), took);
            // the same machines at a spring nobody holds: each takes it, so the check above means something
            BlockPos open = new BlockPos(5, 4, 15);
            for (net.minecraft.core.Direction d : net.minecraft.core.Direction.values()) {
                if (d != net.minecraft.core.Direction.UP) {
                    h.setBlock(open.relative(d), Blocks.GLASS);
                }
            }
            java.util.List<String> able = new java.util.ArrayList<>();
            takeTheSpring(h, open, able);
            for (String[] m : new String[][]{{"enderio", "Ender IO drain"}, {"industrialforegoing", "Industrial Foregoing collector"}, {"refinedstorage", "Refined Storage destructor"}}) {
                check(!net.minecraftforge.fml.ModList.get().isLoaded(m[0]) || able.contains(m[1]), "a free spring is taken by: " + m[1] + ", took: " + able);
            }
            h.setBlock(open, Blocks.AIR);
            for (Vec3i o : new Vec3i[]{Vec3i.ZERO, EAST}) {
                String where = o == EAST ? " at the landing" : " at the old place";
                BlockPos water = h.absolutePos(new BlockPos(3, 2, 5).offset(o)), box = h.absolutePos(chest.offset(o)), side = chest.offset(o).east();
                if (o != EAST) {
                    box = water.below(); // the old place gave its chest up already: the stone there
                    side = null;
                }
                check(level.getBlockState(water).is(Blocks.WATER) && level.getBlockState(box).is(o == EAST ? Blocks.CHEST : Blocks.STONE), "the held place has its blocks" + where);
                if (!net.minecraft.world.level.block.Block.getDrops(level.getBlockState(box), level, box, level.getBlockEntity(box)).isEmpty()) {
                    took.add("drops" + where);
                }
                if (side != null) {
                    h.setBlock(side, RiftPipeGameTests.block("create:mechanical_bearing").defaultBlockState()
                            .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING, net.minecraft.core.Direction.WEST));
                    R.call(h.getBlockEntity(side), "assemble");
                    if (R.get(h.getBlockEntity(side), "movedContraption") != null) {
                        took.add("bearing" + where);
                        R.call(h.getBlockEntity(side), "disassemble");
                    }
                    h.setBlock(side, Blocks.AIR);
                }
                try {
                    Object face = R.cls("net.createmod.catnip.math.BlockFace").getConstructor(BlockPos.class, net.minecraft.core.Direction.class)
                            .newInstance(water.above(), net.minecraft.core.Direction.DOWN);
                    Object pipe = R.cls("com.simibubi.create.content.fluids.OpenEndedPipe").getConstructor(face.getClass()).newInstance(face);
                    R.set(pipe, "world", level);
                    if (!((net.minecraftforge.fluids.FluidStack) R.call(pipe, "removeFluidFromSpace", false)).isEmpty()) {
                        took.add("open pipe" + where);
                    }
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException(e);
                }
                if (net.minecraftforge.fml.ModList.get().isLoaded("tconstruct")) {
                    // pulled west out of the held place, and a loose block pushed east into it
                    BlockPos edge = new BlockPos(1, 1, 5).offset(o), beside = edge.west(), loose = new BlockPos(0, 4, 5).offset(o);
                    tinkersMove(level, h.absolutePos(edge), net.minecraft.core.Direction.WEST, false);
                    if (!h.getBlockState(beside).isAir()) {
                        took.add("Tinkers' pull" + where);
                        h.setBlock(beside, Blocks.AIR);
                    }
                    h.setBlock(loose, Blocks.GOLD_BLOCK);
                    tinkersMove(level, h.absolutePos(loose), net.minecraft.core.Direction.WEST, true);
                    if (!h.getBlockState(loose).is(Blocks.GOLD_BLOCK)) {
                        took.add("Tinkers' push swallowed a block" + where);
                    }
                    // away from the held place it still pushes
                    h.setBlock(loose, Blocks.AIR);
                    BlockPos free = new BlockPos(3, 8, 11).offset(o);
                    h.setBlock(free, Blocks.GOLD_BLOCK);
                    tinkersMove(level, h.absolutePos(free), net.minecraft.core.Direction.WEST, true);
                    check(h.getBlockState(free).isAir() && !h.getBlockState(free.east()).isAir(), "a free block is pushed" + where);
                    h.setBlock(free.east(), Blocks.AIR);
                }
                BlockPos above = new BlockPos(3, 8, 5).offset(o);
                if (net.minecraftforge.fml.ModList.get().isLoaded("rangedpumps")) {
                    h.setBlock(above, RiftPipeGameTests.block("rangedpumps:pump"));
                    if (!((net.minecraftforge.fluids.FluidStack) R.call(h.getBlockEntity(above), "drainAt", water,
                            net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE)).isEmpty()) {
                        took.add("ranged pump" + where);
                    }
                    h.setBlock(above, Blocks.AIR);
                }
                if (net.minecraftforge.fml.ModList.get().isLoaded("rftoolsbuilder")) {
                    BlockPos out = new BlockPos(6, 7, 5).offset(o);
                    h.setBlock(above, RiftPipeGameTests.block("rftoolsbuilder:builder"));
                    Object be = h.getBlockEntity(above);
                    R.call(R.get(be, "energyStorage"), "setEnergy", 1_000_000L);
                    R.call(be, "moveBlock", level, box, level, h.absolutePos(out), R.cls("mcjty.rftoolsbuilder.modules.builder.blocks.RotateMode").getEnumConstants()[0]);
                    if (!h.getBlockState(out).isAir()) {
                        took.add("builder" + where);
                    }
                    h.setBlock(out, Blocks.AIR);
                    h.setBlock(above, Blocks.AIR);
                }
            }
        }, 10, () -> check(took.isEmpty(), "taken from a held place: " + took));
    }

    /** Machines beside the held spring at {@code water}, each made to work once: Ender IO's drain, Industrial Foregoing's collector, Refined Storage's destructor. */
    private static void takeTheSpring(GameTestHelper h, BlockPos water, java.util.List<String> took) {
        var level = h.getLevel();
        BlockPos beside = water.east(), abs = h.absolutePos(water);
        Runnable spring = () -> { // a machine may have taken a free one
            if (!level.getFluidState(abs).isSource()) {
                h.setBlock(water, Blocks.WATER);
            }
            check(level.getFluidState(abs).isSource(), "the spring stands at " + water);
        };
        spring.run();
        if (net.minecraftforge.fml.ModList.get().isLoaded("enderio")) {
            h.setBlock(beside, RiftPipeGameTests.block("enderio:drain"));
            Object drain = h.getBlockEntity(beside);
            R.set(drain, "positions", new java.util.ArrayList<>(java.util.List.of(abs, h.absolutePos(beside), h.absolutePos(beside)))); // at the last of its places it looks below itself instead
            R.set(drain, "currentIndex", 0);
            R.set(drain, "range", 5);
            R.set(drain, "type", net.minecraft.world.level.material.Fluids.WATER); // what it found below itself
            R.set(drain, "consumed", 1_000_000);
            R.call(drain, "drainFluids");
            if ((Integer) R.call(R.call(drain, "getFluidTank"), "getFluidAmount") > 0) {
                took.add("Ender IO drain");
            }
        }
        if (net.minecraftforge.fml.ModList.get().isLoaded("industrialforegoing")) {
            spring.run();
            BlockState collector = RiftPipeGameTests.block("industrialforegoing:fluid_collector").defaultBlockState();
            boolean aimed = false;
            for (BlockState s : collector.getBlock().getStateDefinition().getPossibleStates()) {
                h.setBlock(beside, Blocks.AIR);
                h.setBlock(beside, s);
                if (abs.equals(R.call(h.getBlockEntity(beside), "getPointedBlockPos"))) {
                    aimed = true;
                    break;
                }
            }
            check(aimed, "a fluid collector aims at the spring");
            Object it = h.getBlockEntity(beside);
            Object energy = R.call(it, "getEnergyStorage");
            R.call(energy, "setEnergyStored", 1_000_000);
            R.call(it, "work");
            if ((Integer) R.call(R.get(it, "tank"), "getFluidAmount") > 0) {
                took.add("Industrial Foregoing collector");
            }
        }
        if (net.minecraftforge.fml.ModList.get().isLoaded("refinedstorage")) {
            spring.run();
            h.setBlock(beside, RiftPipeGameTests.block("refinedstorage:destructor"));
            Object node = R.call(h.getBlockEntity(beside), "getNode");
            // the way it takes a fluid, with a network that counts what it is given
            int[] given = new int[1];
            Class<?> network = R.cls("com.refinedmods.refinedstorage.api.network.INetwork");
            R.set(node, "network", java.lang.reflect.Proxy.newProxyInstance(network.getClassLoader(), new Class<?>[]{network}, (proxy, method, args) -> {
                if (method.getName().startsWith("insertFluid")) {
                    given[0]++;
                    return net.minecraftforge.fluids.FluidStack.EMPTY;
                }
                return method.getReturnType() == boolean.class ? (Object) false : method.getReturnType() == int.class ? (Object) 0 : null;
            }));
            R.call(node, "onDirectionChanged", net.minecraft.core.Direction.WEST);
            check(net.minecraft.core.Direction.WEST == R.call(node, "getDirection"), "the destructor looks at the spring");
            R.call(node, "breakFluid");
            R.set(node, "network", null);
            if (given[0] > 0) {
                took.add("Refined Storage destructor");
            }
        }
        h.setBlock(beside, Blocks.GLASS);
    }

    /** Tinkers' Construct's fluid effect that pushes or pulls the block hit on {@code side}. */
    private static void tinkersMove(net.minecraft.server.level.ServerLevel level, BlockPos at, net.minecraft.core.Direction side, boolean push) {
        String pkg = "slimeknights.tconstruct.library.modifiers.fluid.";
        try {
            Object effect = R.cls(pkg + "block.MoveBlocksFluidEffect").getConstructor(boolean.class, net.minecraft.sounds.SoundEvent.class)
                    .newInstance(push, net.minecraft.sounds.SoundEvents.SLIME_BLOCK_PLACE);
            Object full = R.cls(pkg + "EffectLevel").getConstructor(float.class, float.class).newInstance(1F, 1F);
            var hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(at), side, at, false);
            Object context = R.cls(pkg + "FluidEffectContext$Block").getConstructor(net.minecraft.world.level.Level.class, net.minecraft.world.entity.LivingEntity.class,
                    net.minecraft.world.entity.player.Player.class, net.minecraft.world.entity.projectile.Projectile.class, net.minecraft.world.phys.BlockHitResult.class)
                    .newInstance(level, null, null, null, hit);
            R.call(effect, "apply", new net.minecraftforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.WATER, 1000), full, context,
                    net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** A Ranged Pumps pump that had pumped its old place dry and stopped begins again below its landing; one still at work goes on. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void relocation_a_finished_ranged_pump_begins_again(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_a_finished_ranged_pump_begins_again", "rangedpumps")) {
            return;
        }
        BlockPos done = new BlockPos(3, 3, 3), busy = new BlockPos(3, 3, 6);
        h.setBlock(done, RiftPipeGameTests.block("rangedpumps:pump"));
        h.setBlock(busy, RiftPipeGameTests.block("rangedpumps:pump"));
        BlockPos water = done.offset(EAST).below(2);
        h.setBlock(water, Blocks.WATER);
        h.getBlockEntity(done).getCapability(net.minecraftforge.common.capabilities.ForgeCapabilities.ENERGY, net.minecraft.core.Direction.UP)
                .ifPresent(e -> e.receiveEnergy(Integer.MAX_VALUE, false));
        R.set(h.getBlockEntity(done), "range", 100_000);
        ((java.util.Queue<?>) R.get(h.getBlockEntity(done), "surfaces")).clear();
        R.set(h.getBlockEntity(busy), "range", 5);
        var level = h.getLevel();
        var m = com.mrgregles.bsp_core.relocation.BlockMover.start(level, Box.of(level.dimension(), h.absolutePos(new BlockPos(2, 3, 2)),
                h.absolutePos(new BlockPos(4, 4, 7))), EAST, 64, "gametest", null);
        h.succeedWhen(() -> {
            check(m.finished() && m.phase() == com.mrgregles.bsp_core.relocation.BlockMover.Phase.DONE && m.handlerErrors().isEmpty(), "the move finished: " + m.refusal());
            Object now = h.getBlockEntity(done.offset(EAST));
            check((Integer) R.get(now, "range") < 100_000, "it looks again");
            check(((Integer) R.call(R.get(now, "tank"), "getFluidAmount")) > 0, "and pumps the water below its new place");
            check((Integer) R.get(h.getBlockEntity(busy.offset(EAST)), "range") >= 5, "the one at work goes on from where it was");
            com.mrgregles.bsp_core.relocation.Backups.forget(level.getServer(), m.id);
        });
    }

    // ---- FR-7: the same bases, raided at the landing, rolled back from the backup alone, and that undone

    @GameTest(template = EMPTY, batch = BATCH + "_rollback", timeoutTicks = 1200)
    public static void relocation_integrated_dynamics_network_moves_exactly_rolled_back(GameTestHelper h) {
        relocation_integrated_dynamics_network_moves_exactly(h, ExactMoves.Stop.ROLLED_BACK);
    }

    @GameTest(template = EMPTY, batch = BATCH + "_rollback", timeoutTicks = 1200)
    public static void relocation_integrated_dynamics_network_moves_exactly_rolled_back_at_home(GameTestHelper h) {
        relocation_integrated_dynamics_network_moves_exactly(h, ExactMoves.Stop.ROLLED_BACK_AT_HOME);
    }

    @GameTest(template = EMPTY, batch = BATCH + "_rollback", timeoutTicks = 1200)
    public static void relocation_integrated_dynamics_network_moves_exactly_rolled_back_the_other_half(GameTestHelper h) {
        relocation_integrated_dynamics_network_moves_exactly(h, ExactMoves.Stop.ROLLED_BACK_THE_OTHER_HALF);
    }

    @GameTest(template = EMPTY, batch = BATCH + "_rollback", timeoutTicks = 1200)
    public static void relocation_integrated_dynamics_network_to_the_nether_and_back_rolled_back(GameTestHelper h) {
        integratedToTheNether(h, ExactMoves.Stop.ROLLED_BACK);
    }

    @GameTest(template = EMPTY, batch = BATCH + "_rollback", timeoutTicks = 1200)
    public static void relocation_integrated_dynamics_network_to_the_nether_and_back_rolled_back_at_home(GameTestHelper h) {
        integratedToTheNether(h, ExactMoves.Stop.ROLLED_BACK_AT_HOME);
    }

    @GameTest(template = EMPTY, batch = BATCH + "_rollback", timeoutTicks = 1200)
    public static void relocation_integrated_dynamics_network_to_the_nether_and_back_rolled_back_the_other_half(GameTestHelper h) {
        integratedToTheNether(h, ExactMoves.Stop.ROLLED_BACK_THE_OTHER_HALF);
    }

    @GameTest(template = EMPTY, batch = BATCH + "_rollback", timeoutTicks = 1200)
    public static void relocation_rftools_bare_receiver_moves_exactly_rolled_back(GameTestHelper h) {
        relocation_rftools_bare_receiver_moves_exactly(h, ExactMoves.Stop.ROLLED_BACK);
    }

    @GameTest(template = EMPTY, batch = BATCH + "_rollback", timeoutTicks = 1200)
    public static void relocation_rftools_bare_receiver_moves_exactly_rolled_back_at_home(GameTestHelper h) {
        relocation_rftools_bare_receiver_moves_exactly(h, ExactMoves.Stop.ROLLED_BACK_AT_HOME);
    }

    @GameTest(template = EMPTY, batch = BATCH + "_rollback", timeoutTicks = 1200)
    public static void relocation_rftools_bare_receiver_moves_exactly_rolled_back_the_other_half(GameTestHelper h) {
        relocation_rftools_bare_receiver_moves_exactly(h, ExactMoves.Stop.ROLLED_BACK_THE_OTHER_HALF);
    }

    /** Chisels & Bits: a chiseled block keeps its bits; its data is read on another thread as it loads. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 600)
    public static void relocation_chiseled_blocks_keep_their_bits(GameTestHelper h) {
        chiseled(h, null);
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 900)
    public static void relocation_chiseled_blocks_keep_their_bits_rolled_back(GameTestHelper h) {
        chiseled(h, ExactMoves.Stop.ROLLED_BACK);
    }

    private static void chiseled(GameTestHelper h, @javax.annotation.Nullable ExactMoves.Stop stop) {
        if (RiftPipeGameTests.skipped(h, "relocation_chiseled_blocks_keep_their_bits", "chiselsandbits")) {
            return;
        }
        ExactMoves.Plan plan = plan(h);
        BlockPos[] at = {new BlockPos(3, 2, 3), new BlockPos(5, 2, 5)};
        for (int i = 0; i < at.length; i++) {
            h.setBlock(at[i], RiftPipeGameTests.block("chiselsandbits:chiseledrock"));
            Object be = h.getBlockEntity(at[i]);
            try {
                Class<?> info = Class.forName("mod.chiselsandbits.api.blockinformation.IBlockInformation");
                Object bits = Class.forName("mod.chiselsandbits.blockinformation.BlockInformation")
                        .getConstructor(net.minecraft.world.level.block.state.BlockState.class, java.util.Optional.class).newInstance((i == 0 ? Blocks.STONE : Blocks.GOLD_BLOCK).defaultBlockState(), java.util.Optional.empty());
                AutoCloseable batch = (AutoCloseable) be.getClass().getMethod("batch").invoke(be); // else a whole block of bits turns into the plain block at once
                be.getClass().getMethod("initializeWith", info).invoke(be, bits);
                for (int cut = 0; cut < 5; cut++) {
                    be.getClass().getMethod("clearInAreaTarget", net.minecraft.world.phys.Vec3.class).invoke(be, new net.minecraft.world.phys.Vec3(0.03 + cut / 16.0, 0.97, 0.03));
                }
                batch.close();
            } catch (Exception e) {
                throw new GameTestAssertException("Chisels & Bits: " + e + " " + e.getCause());
            }
        }
        ExactMoves.moveOrStop(h, plan, stop, 40, () -> {
            for (BlockPos p : at) {
                check(h.getBlockEntity(p) != null && h.getBlockEntity(p).saveWithoutMetadata().toString().length() > 100, "the block at " + p + " holds its bits before the jump");
            }
        }, 0, m -> {});
    }

    /** XyCraft: what a Hover Pylon, Collector, Light Field and Water Block do goes along, and nothing of it stays behind. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 600)
    public static void relocation_xycraft_fields_go_with_their_blocks(GameTestHelper h) {
        fields(h, null);
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 900)
    public static void relocation_xycraft_fields_go_with_their_blocks_rolled_back(GameTestHelper h) {
        fields(h, ExactMoves.Stop.ROLLED_BACK);
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 900)
    public static void relocation_xycraft_fields_go_with_their_blocks_stopped_partway_through_place(GameTestHelper h) {
        fields(h, ExactMoves.Stop.PARTWAY_THROUGH_PLACE);
    }

    private static void fields(GameTestHelper h, @javax.annotation.Nullable ExactMoves.Stop stop) {
        if (RiftPipeGameTests.skipped(h, "relocation_xycraft_fields_go_with_their_blocks", "xycraft_machines")) {
            return;
        }
        ExactMoves.Plan plan = plan(h);
        String[] blocks = {"hover_pylon", "collector", "light_field", "water_block"};
        String[] lists = {"machines.content.capabilities.volumes.HoverVolumeCache", "machines.content.capabilities.volumes.CollectorVolumeCache",
                "machines.content.capabilities.volumes.LightFieldVolumeCache", "core.content.capabilities.volumes.HydrationVolumeCache"};
        for (int i = 0; i < blocks.length; i++) {
            h.setBlock(new BlockPos(2 + 2 * i, 2, 4), RiftPipeGameTests.block("xycraft_machines:" + blocks[i]));
        }
        java.util.function.BiPredicate<Integer, Vec3i> listed = (i, by) -> R.call(R.callStatic(R.cls("tv.soaryn.xycraft." + lists[i]), "of", h.getLevel()), "get",
                h.absolutePos(new BlockPos(2 + 2 * i, 2, 4).offset(by))) != null;
        ExactMoves.moveOrStop(h, plan, stop, 10, () -> {
            for (int i = 0; i < blocks.length; i++) {
                check(listed.test(i, Vec3i.ZERO), blocks[i] + " works before the jump");
            }
        }, 0, m -> {
            for (int i = 0; i < blocks.length; i++) {
                check(listed.test(i, EAST) && !listed.test(i, Vec3i.ZERO), blocks[i] + " works at the landing, and not at the old place");
            }
        });
    }
}
