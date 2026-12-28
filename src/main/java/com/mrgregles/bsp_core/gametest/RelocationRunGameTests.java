package com.mrgregles.bsp_core.gametest;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.registry.ModBlocks;
import com.mrgregles.bsp_core.relocation.landing.BeaconLedger;
import com.mrgregles.bsp_core.relocation.landing.LandingBeaconBlockEntity;
import com.mrgregles.bsp_core.relocation.machine.CoreStructures;
import com.mrgregles.bsp_core.relocation.machine.EnergyCellBlockEntity;
import com.mrgregles.bsp_core.relocation.machine.PlasmaReservoirBlockEntity;
import com.mrgregles.bsp_core.relocation.machine.RelocationCoreBlock;
import com.mrgregles.bsp_core.relocation.machine.RelocationCoreBlockEntity;
import com.mrgregles.bsp_core.relocation.region.Region;
import com.mrgregles.bsp_core.relocation.region.RegionCount;
import com.mrgregles.bsp_core.relocation.region.RegionCounts;
import com.mrgregles.bsp_core.relocation.region.Shape;
import com.mrgregles.bsp_core.relocation.run.Costs;
import com.mrgregles.bsp_core.relocation.run.RelocationRun;
import com.mrgregles.bsp_core.relocation.run.RelocationRuns;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/**
 * GameTests for a Base Teleporter's jump (RL-9): costs refused, paid and half refunded (Q33, Q34), charge time (Q36, Q38), pylons
 * falling (Q31) with seeded damage, dampeners and totems spared, triggers (Q56, Q73), cooldown (Q50), who may start it (Q57), and a
 * whole jump through RL-1's engine.
 *
 * <p>The machine: a core at (2,2,2) with a 3 x 3 x 3 box (x and z 1 to 3, y 2 to 4), an Energy Cell north of it, a Plasma Reservoir
 * south, a Stability Anchor west, a Trigger east, a Teleport Pylon in each corner: 10 counted blocks, so 10,000 FE and 100 mB. Its
 * beacon stands at (8,2,2).
 */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class RelocationRunGameTests {
    private static final String EMPTY = "empty";
    private static final String BATCH = "relocation_run";
    private static final BlockPos CORE = new BlockPos(2, 2, 2), CELL = new BlockPos(2, 2, 1), RES = new BlockPos(2, 2, 3), TRIGGER = new BlockPos(3, 2, 2),
            BEACON = new BlockPos(8, 2, 2);

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new GameTestAssertException(what);
        }
    }

    /** The start was not refused; says why when it was. */
    private static void begins(GameTestHelper h, @javax.annotation.Nullable RelocationRun.Reason why) {
        check(why == null, "the start begins: " + why + " " + com.mrgregles.bsp_core.relocation.region.RegionCheck.check(h.getLevel(), h.absolutePos(CORE)));
    }

    /** Takes off the totem list any totem near the test that is not really there (left by an earlier run that failed). */
    private static void staleTotems(GameTestHelper h) {
        var ledger = com.mrgregles.bsp_core.data.TotemLedger.get(h.getLevel().getServer());
        for (var t : com.mrgregles.bsp_core.api.BspTotems.placedNear(h.getLevel(), h.absolutePos(BEACON), 96)) {
            if (!com.mrgregles.bsp_core.api.BspTotems.isTotem(h.getLevel().getBlockState(t.where().pos()))) {
                ledger.recordRemoved(t.where());
            }
        }
    }

    private static RelocationCoreBlockEntity machine(GameTestHelper h, UUID owner, boolean fill) {
        staleTotems(h);
        RelocationTestTeams.madeLand(h);
        RelocationTestTeams.clearLeftoverTotems(h);
        clearLanding(h);
        com.mrgregles.bsp_core.relocation.run.RelocationOwners.forgetLandingsForTest(h.getLevel().getServer(), new com.mrgregles.bsp_core.relocation.Box(
                h.getLevel().dimension(), h.absolutePos(BlockPos.ZERO).offset(-4, -4, -4), h.absolutePos(new BlockPos(24, 10, 24)).offset(4, 4, 4)));
        var state = ModBlocks.RELOCATION_CORE.get().defaultBlockState().setValue(RelocationCoreBlock.FACING, Direction.NORTH);
        h.setBlock(CORE, state.setValue(RelocationCoreBlock.HALF, DoubleBlockHalf.LOWER));
        h.setBlock(CORE.above(), state.setValue(RelocationCoreBlock.HALF, DoubleBlockHalf.UPPER));
        RelocationCoreBlockEntity be = (RelocationCoreBlockEntity) h.getBlockEntity(CORE);
        be.setOwner(owner);
        be.setRegion(new Region(Shape.BOX, 3, 3, 3, 0, 1, 0));
        h.setBlock(CELL, ModBlocks.RELOCATION_ENERGY_CELL.get());
        h.setBlock(RES, ModBlocks.RELOCATION_PLASMA_RESERVOIR.get());
        h.setBlock(new BlockPos(1, 2, 2), ModBlocks.STABILITY_ANCHOR.get());
        h.setBlock(TRIGGER, ModBlocks.RELOCATION_TRIGGER.get());
        for (BlockPos p : new BlockPos[]{new BlockPos(1, 2, 1), new BlockPos(3, 2, 1), new BlockPos(1, 2, 3), new BlockPos(3, 2, 3)}) {
            h.setBlock(p, ModBlocks.TELEPORT_PYLON.get());
        }
        h.setBlock(BEACON, ModBlocks.LANDING_BEACON.get());
        ((LandingBeaconBlockEntity) h.getBlockEntity(BEACON)).set("Hill Fort", owner);
        BeaconLedger.get(h.getLevel().getServer()).put(h.getLevel().dimension(), h.absolutePos(BEACON), "Hill Fort", owner);
        be.target = target(h);
        if (fill) {
            cell(h).receiveEnergy(1_000_000, false);
            res(h).fill(10_000);
        }
        return be;
    }

    private static GlobalPos target(GameTestHelper h) {
        return GlobalPos.of(h.getLevel().dimension(), h.absolutePos(BEACON));
    }

    private static EnergyCellBlockEntity cell(GameTestHelper h) {
        return (EnergyCellBlockEntity) h.getBlockEntity(CELL);
    }

    private static PlasmaReservoirBlockEntity res(GameTestHelper h) {
        return (PlasmaReservoirBlockEntity) h.getBlockEntity(RES);
    }

    /** RL-A9l: the landing of the largest region these tests use (5 x 5 x 5 round the beacon) made clear, before the machine and again as the test is ready to start. */
    private static void clearLanding(GameTestHelper h) {
        RelocationTestTeams.clearLanding(h, BEACON.offset(-2, 0, -2), BEACON.offset(2, 4, 2), BEACON);
        for (int x = 0; x <= 5; x++) { // the same roof over the machine: gravel falling into the region would be counted and paid for
            for (int z = 0; z <= 5; z++) {
                h.setBlock(new BlockPos(x, 9, z), Blocks.BARRIER);
            }
        }
    }

    private static void ready(GameTestHelper h) {
        clearLanding(h);
        counted(h);
    }

    /** {@link #ready} for a test that put blocks of its own in the landing: they stay. */
    private static void counted(GameTestHelper h) {
        RegionCount c = RegionCounts.get(h.getLevel(), h.absolutePos(CORE));
        check(CoreStructures.get(h.getLevel(), h.absolutePos(CORE)) != null && c != null && c.complete(), "the machine is walked and its region counted");
        check(c.count() == 10, "10 counted blocks: " + c.count());
    }

    private static RelocationRun run(GameTestHelper h) {
        return RelocationRuns.of(h.getLevel(), h.absolutePos(CORE));
    }

    private static void forget(GameTestHelper h) {
        BeaconLedger.get(h.getLevel().getServer()).remove(h.getLevel().dimension(), h.absolutePos(BEACON));
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_too_little_energy_refuses_with_the_shortfall(GameTestHelper h) {
        machine(h, UUID.randomUUID(), false);
        res(h).fill(10_000);
        h.startSequence()
                .thenWaitUntil(() -> ready(h))
                .thenExecute(() -> {
                    RelocationRun.Reason r = RelocationRuns.start(h.getLevel(), h.absolutePos(CORE), null, target(h));
                    check(r != null && r.why() == RelocationRun.Why.ENERGY && r.value() == 10_000, "short by 10,000 FE: " + r);
                    forget(h);
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_costs_are_paid_at_the_start_and_half_come_back_on_a_cancel(GameTestHelper h) {
        machine(h, UUID.randomUUID(), true);
        h.startSequence()
                .thenWaitUntil(() -> ready(h))
                .thenExecute(() -> begins(h, RelocationRuns.start(h.getLevel(), h.absolutePos(CORE), null, target(h))))
                .thenWaitUntil(() -> check(run(h).state() == RelocationRun.State.CHARGING, "charging: " + run(h).state() + " " + run(h).last()))
                .thenExecute(() -> {
                    check(cell(h).getEnergyStored() == 990_000 && res(h).stored() == 9_900, "paid at the start: " + cell(h).getEnergyStored() + ", " + res(h).stored());
                    RelocationRuns.cancel(h.getLevel(), h.absolutePos(CORE));
                    check(cell(h).getEnergyStored() == 995_000 && res(h).stored() == 9_950, "half back: " + cell(h).getEnergyStored() + ", " + res(h).stored());
                    check(run(h).last().why() == RelocationRun.Why.CANCELLED, "cancelled");
                    forget(h);
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 20)
    public static void relocation_charge_time_and_damage_numbers(GameTestHelper h) {
        check(Math.abs(Costs.chargeSeconds(18_420, 0, false) - 48.42) < 1e-6, "30 s + 18.42 s: " + Costs.chargeSeconds(18_420, 0, false));
        check(Math.abs(Costs.chargeSeconds(18_420, 3, false) - 48.42 * .729) < 1e-6, "three coils cut 10% each: " + Costs.chargeSeconds(18_420, 3, false));
        check(Costs.chargeSeconds(1_000, 9, true) == 15, "never below 15 s");
        check(Costs.chargeSeconds(1_000_000, 0, false) == 300, "never above 5 minutes before coils");
        check(Costs.anchors(50_000) == 10 && Costs.anchors(1) == 1, "one anchor per 5,000 blocks, at least one");
        check(Costs.damage(10_000, .9, 0, false) == 270, "3% times 90%: " + Costs.damage(10_000, .9, 0, false));
        check(Costs.damage(10_000, .9, 3, false) == 67, "Shock Dampener III leaves a quarter: " + Costs.damage(10_000, .9, 3, false));
        check(Costs.damage(10_000, .9, 0, true) == 202, "anchors on all four sides cut a further 25%: " + Costs.damage(10_000, .9, 0, true));
        check(Costs.energy(100, true) == 200_000 && Costs.plasma(100, true) == 2_000, "between worlds costs double");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_a_pylon_lost_while_charging_cancels(GameTestHelper h) {
        machine(h, UUID.randomUUID(), true);
        h.startSequence()
                .thenWaitUntil(() -> ready(h))
                .thenExecute(() -> begins(h, RelocationRuns.start(h.getLevel(), h.absolutePos(CORE), null, target(h))))
                .thenWaitUntil(() -> check(run(h).state() == RelocationRun.State.CHARGING, "charging"))
                .thenExecute(() -> h.setBlock(new BlockPos(3, 2, 3), Blocks.AIR))
                .thenWaitUntil(() -> check(run(h).state() == RelocationRun.State.IDLE && run(h).last() != null && run(h).last().why() == RelocationRun.Why.PYLONS,
                        "the charge stops for the pylon: " + run(h).state() + " " + run(h).last()))
                .thenExecute(() -> {
                    check(cell(h).getEnergyStored() == 995_000, "half back: " + cell(h).getEnergyStored());
                    forget(h);
                })
                .thenSucceed();
    }

    private static void fillRegion(GameTestHelper h, Block block) {
        for (int x = 0; x < 5; x++) {
            for (int y = 2; y < 7; y++) {
                for (int z = 0; z < 5; z++) {
                    if (x != 2 || z != 2 || y > 3) {
                        h.setBlock(new BlockPos(x, y, z), block);
                    }
                }
            }
        }
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 60)
    public static void relocation_damage_breaks_the_rolled_number_and_spares_totems(GameTestHelper h) {
        var state = ModBlocks.RELOCATION_CORE.get().defaultBlockState().setValue(RelocationCoreBlock.FACING, Direction.NORTH);
        h.setBlock(CORE, state.setValue(RelocationCoreBlock.HALF, DoubleBlockHalf.LOWER));
        h.setBlock(CORE.above(), state.setValue(RelocationCoreBlock.HALF, DoubleBlockHalf.UPPER));
        ((RelocationCoreBlockEntity) h.getBlockEntity(CORE)).setRegion(new Region(Shape.BOX, 5, 5, 5, 0, 2, 0)); // x and z 0 to 4, y 2 to 6
        fillRegion(h, Blocks.STONE);
        RelocationRun r = run(h);
        r.breakBlocks(3, RandomSource.create(42));
        check(r.broken().size() == 3, "three broken: " + r.broken().size());
        for (BlockPos p : r.broken()) {
            check(h.getLevel().getBlockState(p).isAir(), "a broken block is gone");
        }
        check(h.getLevel().getBlockState(h.absolutePos(CORE)).getBlock() instanceof RelocationCoreBlock, "the core is never broken");
        fillRegion(h, Blocks.AIR); // only the core and two totems left
        h.setBlock(new BlockPos(0, 2, 0), ModBlocks.SHATTER_TOTEM.get());
        h.setBlock(new BlockPos(4, 6, 4), ModBlocks.SHATTER_TOTEM.get());
        r.broken().clear();
        r.breakBlocks(3, RandomSource.create(7));
        check(r.broken().isEmpty(), "a totem is never broken: " + r.broken());
        h.setBlock(new BlockPos(0, 2, 0), Blocks.AIR);
        h.setBlock(new BlockPos(4, 6, 4), Blocks.AIR);
        // a totem block set by hand still lists itself as placed: take both off the list, or later landings nearby see them
        var ledger = com.mrgregles.bsp_core.data.TotemLedger.get(h.getLevel().getServer());
        ledger.recordRemoved(GlobalPos.of(h.getLevel().dimension(), h.absolutePos(new BlockPos(0, 2, 0))));
        ledger.recordRemoved(GlobalPos.of(h.getLevel().dimension(), h.absolutePos(new BlockPos(4, 6, 4))));
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_a_pulse_trigger_starts_it(GameTestHelper h) {
        UUID owner = UUID.randomUUID();
        RelocationCoreBlockEntity be = machine(h, owner, true);
        RelocationRuns.ONLINE_FOR_TESTS.add(owner);
        h.startSequence()
                .thenWaitUntil(() -> ready(h))
                .thenExecute(() -> h.setBlock(TRIGGER.east(), Blocks.REDSTONE_BLOCK))
                .thenWaitUntil(() -> check(run(h).state() == RelocationRun.State.CHARGING, "a signal turning on starts it: " + run(h).state() + " " + run(h).last()))
                .thenExecute(() -> {
                    RelocationRuns.cancel(h.getLevel(), h.absolutePos(CORE));
                    h.setBlock(TRIGGER.east(), Blocks.AIR);
                    RelocationRuns.ONLINE_FOR_TESTS.remove(owner);
                    forget(h);
                })
                .thenSucceed();
    }

    /** RL-16 S10: with nobody of the team online, a trigger's signal starts nothing. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_a_trigger_needs_its_team_online(GameTestHelper h) {
        machine(h, UUID.randomUUID(), true);
        h.startSequence()
                .thenWaitUntil(() -> ready(h))
                .thenExecute(() -> h.setBlock(TRIGGER.east(), Blocks.REDSTONE_BLOCK))
                .thenIdle(40)
                .thenExecute(() -> {
                    check(run(h).state() == RelocationRun.State.IDLE, "no charge with the team away: " + run(h).state());
                    h.setBlock(TRIGGER.east(), Blocks.AIR);
                    forget(h);
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_a_level_trigger_starts_it_and_signal_loss_cancels(GameTestHelper h) {
        UUID owner = UUID.randomUUID();
        RelocationCoreBlockEntity be = machine(h, owner, true);
        RelocationRuns.ONLINE_FOR_TESTS.add(owner);
        be.levelMode = true;
        be.triggerLevel = 15;
        be.cancelOnLoss = true;
        h.startSequence()
                .thenWaitUntil(() -> ready(h))
                .thenExecute(() -> h.setBlock(TRIGGER.east(), Blocks.REDSTONE_BLOCK))
                .thenWaitUntil(() -> check(run(h).state() == RelocationRun.State.CHARGING, "a signal of 15 starts it: " + run(h).state() + " " + run(h).last()))
                .thenExecute(() -> h.setBlock(TRIGGER.east(), Blocks.AIR))
                .thenWaitUntil(() -> check(run(h).state() == RelocationRun.State.IDLE && run(h).last() != null && run(h).last().why() == RelocationRun.Why.SIGNAL_LOST,
                        "losing the signal cancels: " + run(h).state() + " " + run(h).last()))
                .thenExecute(() -> {
                    check(cell(h).getEnergyStored() == 995_000, "half back, no damage");
                    RelocationRuns.ONLINE_FOR_TESTS.remove(owner);
                    forget(h);
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_cooldown_and_strangers_refuse(GameTestHelper h) {
        var owner = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        var stranger = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        RelocationCoreBlockEntity be = machine(h, owner.getUUID(), true);
        h.startSequence()
                .thenWaitUntil(() -> ready(h))
                .thenExecute(() -> {
                    RelocationRun.Reason r = RelocationRuns.start(h.getLevel(), h.absolutePos(CORE), stranger, target(h));
                    check(r != null && r.why() == RelocationRun.Why.NOT_ALLOWED, "a player outside the team may not start it (Q57): " + r);
                    be.cooldownUntil = h.getLevel().getGameTime() + 2000;
                    r = RelocationRuns.start(h.getLevel(), h.absolutePos(CORE), owner, target(h));
                    check(r != null && r.why() == RelocationRun.Why.COOLDOWN && r.value() == 100, "the owner waits out the cooldown (Q50): " + r);
                    be.cooldownUntil = 0;
                    forget(h);
                })
                .thenSucceed();
    }

    /** Part 56: a conduit broken and put back while the core charges: the charge goes on and the base jumps. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_a_conduit_replaced_mid_charge_does_not_stop_the_jump(GameTestHelper h) {
        BlockPos conduit = CORE.below();
        machine(h, UUID.randomUUID(), true);
        h.setBlock(conduit, ModBlocks.RELOCATION_CONDUIT.get());
        h.startSequence()
                .thenWaitUntil(() -> ready(h))
                .thenExecute(() -> begins(h, RelocationRuns.start(h.getLevel(), h.absolutePos(CORE), null, target(h))))
                .thenWaitUntil(() -> check(run(h).state() == RelocationRun.State.CHARGING, "charging: " + run(h).state() + " " + run(h).last()))
                .thenIdle(25)
                .thenExecute(() -> h.setBlock(conduit, Blocks.AIR))
                .thenIdle(25)
                .thenExecute(() -> h.setBlock(conduit, ModBlocks.RELOCATION_CONDUIT.get()))
                .thenIdle(25)
                .thenExecute(() -> {
                    check(run(h).state() == RelocationRun.State.CHARGING, "still charging: " + run(h).state() + " " + run(h).last());
                    run(h).fastForward();
                })
                .thenWaitUntil(() -> check(h.getLevel().getBlockState(h.absolutePos(BEACON)).getBlock() instanceof RelocationCoreBlock,
                        "the base jumped: " + run(h).state() + " " + run(h).last()))
                .thenSucceed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_a_charge_ends_in_a_jump(GameTestHelper h) {
        machine(h, UUID.randomUUID(), true);
        long[] ff = new long[1];
        h.startSequence()
                .thenWaitUntil(() -> ready(h))
                .thenExecute(() -> begins(h, RelocationRuns.start(h.getLevel(), h.absolutePos(CORE), null, target(h))))
                .thenWaitUntil(() -> check(run(h).state() == RelocationRun.State.CHARGING, "charging: " + run(h).state() + " " + run(h).last() + " "
                        + (com.mrgregles.bsp_core.relocation.landing.LandingChecks.get(h.getLevel(), h.absolutePos(CORE)) == null ? "" : com.mrgregles.bsp_core.relocation.landing.LandingChecks.get(h.getLevel(), h.absolutePos(CORE)).problems())))
                .thenExecute(() -> {
                    ff[0] = h.getLevel().getGameTime();
                    run(h).fastForward();
                })
                .thenWaitUntil(() -> check(h.getLevel().getBlockState(h.absolutePos(BEACON)).getBlock() instanceof RelocationCoreBlock,
                        "the core stands where the beacon stood: " + run(h).state() + " " + run(h).last()))
                .thenExecute(() -> {
                    check(h.getLevel().getBlockState(h.absolutePos(CORE)).isAir(), "the old place is empty");
                    RelocationCoreBlockEntity moved = (RelocationCoreBlockEntity) h.getBlockEntity(BEACON);
                    check(com.mrgregles.bsp_core.relocation.run.RelocationOwners.held(h.getLevel().getServer(), moved) == 1, "the moved core holds its beacon");
                    // RL-A6d, Q50: the jump starts a cooldown of 30 minutes
                    long jumpedAt = com.mrgregles.bsp_core.relocation.run.RelocationOwners.cooldownUntil(h.getLevel().getServer(), moved) - 30 * 60 * 20;
                    check(jumpedAt >= ff[0] && jumpedAt <= h.getLevel().getGameTime(), "a 30-minute cooldown from the jump: it would end "
                            + (jumpedAt - ff[0]) + " ticks after the charge was ended");
                    UUID was = moved.owner();
                    long until = moved.cooldownUntil;
                    moved.setOwner(UUID.randomUUID());
                    moved.cooldownUntil = 0;
                    check(com.mrgregles.bsp_core.relocation.run.RelocationOwners.cooldownUntil(h.getLevel().getServer(), moved) == until,
                            "RL-A9g: the landed base cools down whoever's core stands in it");
                    moved.setOwner(was);
                    moved.cooldownUntil = until;
                    check(BeaconLedger.get(h.getLevel().getServer()).at(target(h)) == null, "the beacon is off the list");
                    check(((EnergyCellBlockEntity) h.getBlockEntity(CELL.offset(6, 0, 0))).getEnergyStored() == 990_000, "the cell paid and moved with the base");
                    check(h.getBlockState(new BlockPos(7, 2, 2)).is(ModBlocks.STABILITY_ANCHOR.get()), "RL-A6f, Q34: the anchor went with the base, not used up");
                })
                .thenWaitUntil(() -> {
                    var moved = CoreStructures.get(h.getLevel(), h.absolutePos(BEACON));
                    check(moved != null && moved.anchors(h.getLevel()) == 1, "the moved machine still has its anchor: " + (moved == null ? null : moved.anchors(h.getLevel())));
                })
                .thenSucceed();
    }

    /** A mod's part of a jump that fails: the base still lands, and the landed core's screen names the mod and the backup, until that backup is gone. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 900)
    public static void relocation_the_screen_names_a_mod_that_failed_in_the_jump(GameTestHelper h) {
        machine(h, UUID.randomUUID(), true);
        var level = h.getLevel();
        var server = level.getServer();
        BlockPos core = h.absolutePos(CORE), landed = h.absolutePos(BEACON);
        com.mrgregles.bsp_core.relocation.RelocationHandlers.register(new com.mrgregles.bsp_core.relocation.RelocationHandler() {
            private boolean failed;

            @Override
            public String name() {
                return "GameTest Follower";
            }

            @Override
            public void moved(net.minecraft.server.level.ServerLevel l, com.mrgregles.bsp_core.relocation.Shift shift) {
                if (!failed && l == level && shift.from().contains(core) && core.offset(shift.offset()).equals(landed)) {
                    failed = true; // once, for this test's jump: it stays registered, silent
                    throw new IllegalStateException("a GameTest's handler that cannot follow");
                }
            }
        });
        h.startSequence()
                .thenWaitUntil(() -> ready(h))
                .thenExecute(() -> begins(h, RelocationRuns.start(level, core, null, target(h))))
                .thenWaitUntil(() -> check(run(h).state() == RelocationRun.State.CHARGING, "charging: " + run(h).state() + " " + run(h).last()))
                .thenExecute(() -> {
                    check(!com.mrgregles.bsp_core.relocation.screen.CoreView.build(level, core).contains("MoveErrors"), "nothing before the jump");
                    run(h).fastForward();
                })
                .thenWaitUntil(() -> check(run(h).state() == RelocationRun.State.IDLE && level.getBlockEntity(landed) instanceof RelocationCoreBlockEntity, "it jumped: " + run(h).state()))
                .thenExecute(() -> {
                    String id = com.mrgregles.bsp_core.relocation.Backups.list(server).stream().filter(j -> ("core " + core.toShortString()).equals(j.who)
                            && j.state == com.mrgregles.bsp_core.relocation.RelocationJournal.State.DONE).findFirst().map(j -> j.id).orElse(null);
                    check(id != null, "its backup is listed");
                    var v = com.mrgregles.bsp_core.relocation.screen.CoreView.build(level, landed);
                    check("GameTest Follower".equals(v.getString("MoveErrors")) && id.equals(v.getString("MoveBackup")), "the screen names the mod and the backup " + id + ": "
                            + v.getString("MoveErrors") + " / " + v.getString("MoveBackup"));
                    var be = (RelocationCoreBlockEntity) level.getBlockEntity(landed);
                    var tag = be.saveWithoutMetadata();
                    be.load(tag);
                    check(com.mrgregles.bsp_core.relocation.screen.CoreView.build(level, landed).contains("MoveErrors"), "still after the world is loaded again");
                    RelocationCoreBlockEntity home = new RelocationCoreBlockEntity(core, be.getBlockState());
                    home.setLevel(level);
                    home.load(tag);
                    check(home.moveErrors().isEmpty(), "not on a core put back home");
                    java.nio.file.Path dir = com.mrgregles.bsp_core.relocation.Backups.dir(server, id), away = dir.resolveSibling(id + "-gametest");
                    try {
                        java.nio.file.Files.move(dir, away);
                        boolean gone = !com.mrgregles.bsp_core.relocation.screen.CoreView.build(level, landed).contains("MoveErrors");
                        java.nio.file.Files.move(away, dir);
                        check(gone, "not once the backup is gone");
                    } catch (java.io.IOException e) {
                        throw new GameTestAssertException("the backup folder: " + e);
                    }
                })
                .thenSucceed();
    }

    /** FR-3: a jump rolled back in full: no cooldown for the core, its owner or the place, and the cells and reservoirs hold what the backup has. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 900)
    public static void relocation_rollback_of_a_jump_ends_its_cooldown(GameTestHelper h) {
        UUID owner = UUID.randomUUID();
        machine(h, owner, true);
        var server = h.getLevel().getServer();
        com.mrgregles.bsp_core.relocation.Restorer[] r = new com.mrgregles.bsp_core.relocation.Restorer[1];
        String[] id = new String[1];
        int[] plasma = new int[1];
        long[] until = new long[1];
        h.startSequence()
                .thenWaitUntil(() -> ready(h))
                .thenExecute(() -> begins(h, RelocationRuns.start(h.getLevel(), h.absolutePos(CORE), null, target(h))))
                .thenWaitUntil(() -> check(run(h).state() == RelocationRun.State.CHARGING, "charging: " + run(h).state() + " " + run(h).last()))
                .thenExecute(() -> {
                    plasma[0] = res(h).stored();
                    run(h).fastForward();
                })
                .thenWaitUntil(() -> {
                    check(run(h).state() == RelocationRun.State.IDLE && h.getBlockState(BEACON).getBlock() instanceof RelocationCoreBlock, "it jumped: " + run(h).state());
                    id[0] = com.mrgregles.bsp_core.relocation.Backups.list(server).stream().filter(j -> ("core " + h.absolutePos(CORE).toShortString()).equals(j.who)
                            && j.state == com.mrgregles.bsp_core.relocation.RelocationJournal.State.DONE).findFirst().map(j -> j.id).orElse(null);
                    check(id[0] != null, "its backup is listed");
                })
                .thenExecute(() -> {
                    RelocationCoreBlockEntity moved = (RelocationCoreBlockEntity) h.getBlockEntity(BEACON);
                    check(com.mrgregles.bsp_core.relocation.run.RelocationOwners.cooldownUntil(server, moved) > 0, "the jump started a cooldown");
                    until[0] = com.mrgregles.bsp_core.relocation.run.RelocationOwners.cooldownUntil(server, moved);
                    ((EnergyCellBlockEntity) h.getBlockEntity(CELL.offset(6, 0, 0))).extractEnergy(400_000, false);
                    ((PlasmaReservoirBlockEntity) h.getBlockEntity(RES.offset(6, 0, 0))).drain(3_000);
                    try {
                        r[0] = com.mrgregles.bsp_core.relocation.Restorer.rollback(server, id[0], 64, "gametest", false, null);
                    } catch (java.io.IOException e) {
                        throw new GameTestAssertException("backup unreadable: " + e);
                    }
                })
                .thenWaitUntil(() -> check(r[0] != null && r[0].phase() == com.mrgregles.bsp_core.relocation.Restorer.Phase.DONE, "still rolling back: "
                        + (r[0] == null ? null : r[0].phase() + " " + r[0].gaveUp())))
                .thenExecute(() -> {
                    RelocationCoreBlockEntity home = (RelocationCoreBlockEntity) h.getBlockEntity(CORE);
                    check(owner.equals(home.owner()) && com.mrgregles.bsp_core.relocation.run.RelocationOwners.cooldownUntil(server, home) == 0, "no cooldown at home");
                    home.setOwner(UUID.randomUUID());
                    check(com.mrgregles.bsp_core.relocation.run.RelocationOwners.cooldownUntil(server, home) == 0, "nor for whoever else");
                    home.setOwner(owner);
                    check(cell(h).getEnergyStored() == 990_000 && res(h).stored() == plasma[0], "as just before the jump: " + cell(h).getEnergyStored() + " " + res(h).stored());
                    try {
                        r[0] = com.mrgregles.bsp_core.relocation.Restorer.undo(server, id[0], 64, "gametest", false, null);
                    } catch (java.io.IOException e) {
                        throw new GameTestAssertException("undo copy unreadable: " + e);
                    }
                })
                .thenWaitUntil(() -> check(r[0].phase() == com.mrgregles.bsp_core.relocation.Restorer.Phase.DONE, "still undoing: " + r[0].phase() + " " + r[0].gaveUp()))
                .thenExecute(() -> {
                    RelocationCoreBlockEntity moved = (RelocationCoreBlockEntity) h.getBlockEntity(BEACON);
                    moved.cooldownUntil = 0;
                    check(com.mrgregles.bsp_core.relocation.run.RelocationOwners.cooldownUntil(server, moved) == until[0], "FR-4: undone, the jump's cooldown runs on");
                    check(((EnergyCellBlockEntity) h.getBlockEntity(CELL.offset(6, 0, 0))).getEnergyStored() == 590_000, "and the cell is as it was drained");
                    com.mrgregles.bsp_core.relocation.Backups.forget(server, id[0]);
                })
                .thenSucceed();
    }

    /** FR-1: a jump that ends before anything moved (its backup is no good) gives back all it took: energy, plasma, the beacon and the cooldown. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_a_jump_with_a_bad_backup_gives_everything_back(GameTestHelper h) {
        UUID owner = UUID.randomUUID();
        RelocationCoreBlockEntity be = machine(h, owner, true);
        var server = h.getLevel().getServer();
        boolean[] hit = new boolean[1];
        h.startSequence()
                .thenWaitUntil(() -> ready(h))
                .thenExecute(() -> begins(h, RelocationRuns.start(h.getLevel(), h.absolutePos(CORE), null, target(h))))
                .thenWaitUntil(() -> check(run(h).state() == RelocationRun.State.CHARGING, "charging: " + run(h).state() + " " + run(h).last()))
                .thenExecute(() -> {
                    check(cell(h).getEnergyStored() == 990_000, "the charge took its energy: " + cell(h).getEnergyStored());
                    com.mrgregles.bsp_core.relocation.BlockMover.SPOIL_FOR_TEST.put("core " + h.absolutePos(CORE).toShortString(), p -> {
                        hit[0] = true;
                        try {
                            java.nio.file.Files.write(p, new byte[]{1, 2, 3});
                        } catch (java.io.IOException e) {
                            throw new java.io.UncheckedIOException(e);
                        }
                    });
                    run(h).fastForward();
                })
                .thenWaitUntil(() -> check(hit[0] && run(h).state() == RelocationRun.State.IDLE, "the jump ended: " + hit[0] + " " + run(h).state()))
                .thenExecute(() -> {
                    check(run(h).last() != null && run(h).last().why() == RelocationRun.Why.BACKUP, "the core says why: " + run(h).last());
                    check(h.getBlockState(CORE).getBlock() instanceof RelocationCoreBlock, "the base never moved");
                    check(cell(h).getEnergyStored() == 1_000_000, "all the energy is back: " + cell(h).getEnergyStored());
                    check(res(h).stored() == 10_000, "all the plasma is back: " + res(h).stored());
                    check(be.paidFE == 0 && be.paidMB == 0, "nothing is owed twice");
                    check(h.getBlockEntity(BEACON) instanceof LandingBeaconBlockEntity b && b.name().equals("Hill Fort") && owner.equals(b.placer()), "the beacon stands again, with its name");
                    check(BeaconLedger.get(server).at(target(h)) != null, "and is on the list");
                    check(com.mrgregles.bsp_core.relocation.run.RelocationOwners.held(server, be) == 0, "and not held as well");
                    check(com.mrgregles.bsp_core.relocation.run.RelocationOwners.cooldownUntil(server, be) == 0, "no cooldown");
                })
                .thenWaitUntil(() -> ready(h))
                .thenExecute(() -> {
                    begins(h, RelocationRuns.start(h.getLevel(), h.absolutePos(CORE), null, target(h)));
                    run(h).fastForward();
                })
                .thenWaitUntil(() -> {
                    run(h).fastForward();
                    check(h.getBlockState(BEACON).getBlock() instanceof RelocationCoreBlock, "the next try jumps: " + run(h).state() + " " + run(h).last());
                })
                .thenSucceed();
    }

    /** RL-16 S1: a core broken during its charge ends the charge (no crash a second later). */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_breaking_the_core_mid_charge_ends_it(GameTestHelper h) {
        machine(h, UUID.randomUUID(), true);
        RelocationRun[] held = new RelocationRun[1];
        h.startSequence()
                .thenWaitUntil(() -> ready(h))
                .thenExecute(() -> begins(h, RelocationRuns.start(h.getLevel(), h.absolutePos(CORE), null, target(h))))
                .thenWaitUntil(() -> check(run(h).state() == RelocationRun.State.CHARGING, "charging: " + run(h).state()))
                .thenExecute(() -> {
                    held[0] = run(h);
                    h.setBlock(CORE.above(), Blocks.AIR);
                    h.setBlock(CORE, Blocks.AIR);
                })
                .thenIdle(45) // past the once-a-second boss bar update that used to crash
                .thenExecute(() -> {
                    check(held[0].state() == RelocationRun.State.IDLE, "the charge ended: " + held[0].state());
                    forget(h);
                })
                .thenSucceed();
    }

    /** RL-16 S2: a region may not hold another player's Shatter Totem. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 100)
    public static void relocation_a_region_holding_another_players_totem_refuses(GameTestHelper h) {
        machine(h, UUID.randomUUID(), true);
        GlobalPos spot = GlobalPos.of(h.getLevel().dimension(), h.absolutePos(new BlockPos(1, 3, 1)));
        var ledger = com.mrgregles.bsp_core.data.TotemLedger.get(h.getLevel().getServer());
        h.startSequence()
                .thenWaitUntil(() -> ready(h))
                .thenExecute(() -> {
                    ledger.recordPlaced(UUID.randomUUID(), spot); // now, not at setup: other tests' setups clear stand-in totems near them
                    var p = com.mrgregles.bsp_core.relocation.region.RegionCheck.check(h.getLevel(), h.absolutePos(CORE));
                    ledger.recordRemoved(spot);
                    check(p.stream().anyMatch(x -> x.kind() == com.mrgregles.bsp_core.relocation.region.RegionCheck.Kind.FOREIGN_TOTEM), "another player's totem in the region: " + p);
                    forget(h);
                })
                .thenSucceed();
    }

    /** RL-16 S3: blocks added during the charge are paid for at the jump. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_blocks_added_during_the_charge_are_paid_for(GameTestHelper h) {
        machine(h, UUID.randomUUID(), true);
        BlockPos landedCell = CELL.offset(BEACON.subtract(CORE));
        h.startSequence()
                .thenWaitUntil(() -> ready(h))
                .thenExecute(() -> begins(h, RelocationRuns.start(h.getLevel(), h.absolutePos(CORE), null, target(h))))
                .thenWaitUntil(() -> check(run(h).state() == RelocationRun.State.CHARGING, "charging: " + run(h).state()))
                .thenExecute(() -> {
                    for (BlockPos p : new BlockPos[]{new BlockPos(1, 4, 1), new BlockPos(2, 4, 1), new BlockPos(3, 4, 1), new BlockPos(1, 4, 3), new BlockPos(3, 4, 3)}) {
                        h.setBlock(p, Blocks.STONE);
                    }
                })
                .thenWaitUntil(() -> check(RegionCounts.get(h.getLevel(), h.absolutePos(CORE)).count() == 15, "15 counted"))
                .thenExecute(() -> run(h).fastForward())
                .thenWaitUntil(() -> check(h.getBlockEntity(landedCell) instanceof EnergyCellBlockEntity, "the base landed"))
                .thenExecute(() -> {
                    int left = ((EnergyCellBlockEntity) h.getBlockEntity(landedCell)).getEnergyStored();
                    check(left == 1_000_000 - 15_000, "15 blocks paid for, not 10: " + left);
                    var landedRes = (PlasmaReservoirBlockEntity) h.getBlockEntity(RES.offset(BEACON.subtract(CORE)));
                    check(landedRes.stored() == 10_000 - 150, "and 150 mB of plasma, not 100: " + landedRes.stored()); // RL-A6c
                    forget(h);
                })
                .thenSucceed();
    }

    /** RL-16 S7: a beacon that is no longer the team's (here: listed under a stranger) refuses the landing. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_a_beacon_no_longer_the_teams_refuses(GameTestHelper h) {
        machine(h, UUID.randomUUID(), true);
        BeaconLedger.get(h.getLevel().getServer()).put(h.getLevel().dimension(), h.absolutePos(BEACON), "Hill Fort", UUID.randomUUID());
        h.startSequence()
                .thenWaitUntil(() -> ready(h))
                .thenExecute(() -> check(RelocationRuns.start(h.getLevel(), h.absolutePos(CORE), null, target(h)) == null, "the start begins its check"))
                .thenWaitUntil(() -> check(run(h).state() == RelocationRun.State.IDLE && run(h).last() != null, "it ends: " + run(h).state()))
                .thenExecute(() -> {
                    var c = com.mrgregles.bsp_core.relocation.landing.LandingChecks.get(h.getLevel(), h.absolutePos(CORE));
                    check(run(h).last().why() == RelocationRun.Why.LANDING && c != null && c.problems().containsKey(com.mrgregles.bsp_core.relocation.landing.LandingCheck.Kind.NOT_TEAMS),
                            "refused: not the team's beacon: " + run(h).last() + " " + (c == null ? null : c.problems()));
                    check(cell(h).getEnergyStored() == 1_000_000, "nothing paid");
                    forget(h);
                })
                .thenSucceed();
    }

    /** RL-16 S8: the cooldown is the owner's: a core broken and placed again still waits. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_cooldown_survives_a_new_core(GameTestHelper h) {
        UUID owner = UUID.randomUUID();
        RelocationCoreBlockEntity be = machine(h, owner, true);
        h.startSequence()
                .thenWaitUntil(() -> ready(h))
                .thenExecute(() -> {
                    com.mrgregles.bsp_core.relocation.run.RelocationOwners.startCooldown(h.getLevel().getServer(), be, h.getLevel().getGameTime() + 2000, null);
                    h.setBlock(CORE.above(), Blocks.AIR);
                    h.setBlock(CORE, Blocks.AIR);
                    machine(h, owner, false); // a new core, same owner
                })
                .thenWaitUntil(() -> ready(h))
                .thenExecute(() -> {
                    RelocationRun.Reason r = RelocationRuns.start(h.getLevel(), h.absolutePos(CORE), null, target(h));
                    check(r != null && r.why() == RelocationRun.Why.COOLDOWN, "the new core waits out the owner's cooldown: " + r);
                    forget(h);
                })
                .thenSucceed();
    }

    /** RL-16 S4: a region bigger than one move can carry is refused before anything is paid. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 60)
    public static void relocation_a_region_too_big_to_carry_is_refused(GameTestHelper h) {
        RelocationCoreBlockEntity be = machine(h, UUID.randomUUID(), true);
        be.setRegion(new Region(Shape.BOX, 200, 60, 200, 0, 20, 0));
        var p = com.mrgregles.bsp_core.relocation.region.RegionCheck.check(h.getLevel(), h.absolutePos(CORE));
        be.setRegion(new Region(Shape.BOX, 3, 3, 3, 0, 1, 0));
        check(p.stream().anyMatch(x -> x.kind() == com.mrgregles.bsp_core.relocation.region.RegionCheck.Kind.TOO_BIG), "200 x 60 x 200 is too big: " + p);
        forget(h);
        h.succeed();
    }

    /** RL-A6b, RL-16 S2: the owner's own totem in the region is no foreign totem. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 100)
    public static void relocation_the_owners_own_totem_in_the_region_is_no_problem(GameTestHelper h) {
        UUID owner = UUID.randomUUID();
        machine(h, owner, true);
        GlobalPos spot = GlobalPos.of(h.getLevel().dimension(), h.absolutePos(new BlockPos(1, 3, 1)));
        var ledger = com.mrgregles.bsp_core.data.TotemLedger.get(h.getLevel().getServer());
        h.startSequence()
                .thenWaitUntil(() -> ready(h))
                .thenExecute(() -> {
                    ledger.recordPlaced(owner, spot);
                    var p = com.mrgregles.bsp_core.relocation.region.RegionCheck.check(h.getLevel(), h.absolutePos(CORE));
                    ledger.recordRemoved(spot);
                    check(p.stream().noneMatch(x -> x.kind() == com.mrgregles.bsp_core.relocation.region.RegionCheck.Kind.FOREIGN_TOTEM), "the owner's own totem: " + p);
                    forget(h);
                })
                .thenSucceed();
    }

    /** RL-A6b: the landing is checked again while charging (every 10 s): blocked meanwhile, the charge ends and nothing moves. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_a_landing_blocked_during_the_charge_cancels_it(GameTestHelper h) {
        machine(h, UUID.randomUUID(), true);
        BlockPos stone = new BlockPos(9, 3, 3); // in the landing box (x 7 to 9, y 2 to 4, z 1 to 3)
        h.startSequence()
                .thenWaitUntil(() -> ready(h))
                .thenExecute(() -> begins(h, RelocationRuns.start(h.getLevel(), h.absolutePos(CORE), null, target(h))))
                .thenWaitUntil(() -> check(run(h).state() == RelocationRun.State.CHARGING, "charging: " + run(h).state()))
                .thenExecute(() -> h.setBlock(stone, Blocks.STONE))
                .thenWaitUntil(() -> check(run(h).state() == RelocationRun.State.IDLE && run(h).last() != null, "the charge ends: " + run(h).state()))
                .thenExecute(() -> {
                    check(run(h).last().why() == RelocationRun.Why.LANDING, "cancelled for the landing: " + run(h).last());
                    check(h.getBlockState(CORE).is(ModBlocks.RELOCATION_CORE.get()) && h.getBlockState(stone).is(Blocks.STONE), "nothing moved");
                    forget(h);
                })
                .thenSucceed();
    }

    /** RL-A6b, RL-16 S6: the landing is checked once more as the jump happens: blocked at the last moment, nothing moves. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_the_landing_is_checked_again_as_the_jump_happens(GameTestHelper h) {
        machine(h, UUID.randomUUID(), true);
        BlockPos stone = new BlockPos(9, 3, 3);
        h.startSequence()
                .thenWaitUntil(() -> ready(h))
                .thenExecute(() -> begins(h, RelocationRuns.start(h.getLevel(), h.absolutePos(CORE), null, target(h))))
                .thenWaitUntil(() -> check(run(h).state() == RelocationRun.State.CHARGING, "charging: " + run(h).state()))
                .thenExecute(() -> {
                    h.setBlock(stone, Blocks.STONE); // after the last check of the charge: only the jump's own check can see it
                    run(h).fastForward();
                })
                .thenWaitUntil(() -> check(run(h).state() == RelocationRun.State.IDLE && run(h).last() != null, "the jump ends: " + run(h).state()))
                .thenExecute(() -> {
                    check(run(h).last().why() == RelocationRun.Why.LANDING, "refused at the jump for the landing: " + run(h).last());
                    check(h.getBlockState(CORE).is(ModBlocks.RELOCATION_CORE.get()) && h.getBlockState(stone).is(Blocks.STONE), "nothing moved, the stone stands");
                    forget(h);
                })
                .thenSucceed();
    }

    // ---- RL-A6c: money

    private static void waitCounted(GameTestHelper h, long n) {
        RegionCount c = RegionCounts.get(h.getLevel(), h.absolutePos(CORE));
        check(CoreStructures.get(h.getLevel(), h.absolutePos(CORE)) != null && c != null && c.complete() && c.count() == n, "counted " + n + ": " + (c == null ? null : c.count()));
    }

    /** RL-A6c, Q33: too little plasma, then too few Stability Anchors, refuse the start with the shortfall; nothing is paid. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_too_little_plasma_or_too_few_anchors_refuses(GameTestHelper h) {
        machine(h, UUID.randomUUID(), false);
        cell(h).receiveEnergy(1_000_000, false);
        h.startSequence()
                .thenWaitUntil(() -> ready(h))
                .thenExecute(() -> {
                    RelocationRun.Reason r = RelocationRuns.start(h.getLevel(), h.absolutePos(CORE), null, target(h));
                    check(r != null && r.why() == RelocationRun.Why.PLASMA && r.value() == 100, "short by 100 mB: " + r);
                    check(cell(h).getEnergyStored() == 1_000_000, "nothing paid");
                    res(h).fill(10_000);
                    h.setBlock(new BlockPos(1, 2, 2), Blocks.STONE); // the anchor goes; a stone keeps the count at 10
                })
                .thenWaitUntil(() -> {
                    waitCounted(h, 10);
                    check(CoreStructures.get(h.getLevel(), h.absolutePos(CORE)).anchors(h.getLevel()) == 0, "no anchor left");
                })
                .thenExecute(() -> {
                    RelocationRun.Reason r = RelocationRuns.start(h.getLevel(), h.absolutePos(CORE), null, target(h));
                    check(r != null && r.why() == RelocationRun.Why.ANCHORS && r.value() == 1, "one anchor short: " + r);
                    check(cell(h).getEnergyStored() == 1_000_000 && res(h).stored() == 10_000, "nothing paid");
                    forget(h);
                })
                .thenSucceed();
    }

    /** RL-A6c, RL-16 S4: a region problem (a pylon gone: an empty quarter) and a block the engine refuses stop the start before paying. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_a_region_problem_or_an_engine_refusal_stops_the_start_before_paying(GameTestHelper h) {
        machine(h, UUID.randomUUID(), true);
        BlockPos pylon = new BlockPos(3, 2, 3), command = new BlockPos(1, 4, 1);
        h.startSequence()
                .thenWaitUntil(() -> ready(h))
                .thenExecute(() -> h.setBlock(pylon, Blocks.AIR))
                .thenWaitUntil(() -> waitCounted(h, 9))
                .thenExecute(() -> {
                    var p = com.mrgregles.bsp_core.relocation.region.RegionCheck.check(h.getLevel(), h.absolutePos(CORE));
                    check(p.stream().anyMatch(x -> x.kind() == com.mrgregles.bsp_core.relocation.region.RegionCheck.Kind.QUARTER_EMPTY), "a quarter with no pylon: " + p);
                    RelocationRun.Reason r = RelocationRuns.start(h.getLevel(), h.absolutePos(CORE), null, target(h));
                    check(r != null && r.why() == RelocationRun.Why.REGION, "the region refuses the start: " + r);
                    check(cell(h).getEnergyStored() == 1_000_000, "nothing paid");
                    h.setBlock(pylon, ModBlocks.TELEPORT_PYLON.get());
                    h.setBlock(command, Blocks.COMMAND_BLOCK);
                })
                .thenWaitUntil(() -> waitCounted(h, 11))
                .thenExecute(() -> {
                    RelocationRun.Reason r = RelocationRuns.start(h.getLevel(), h.absolutePos(CORE), null, target(h));
                    check(r != null && r.why() == RelocationRun.Why.ENGINE, "a block the engine never moves refuses the start: " + r);
                    String said = com.mrgregles.bsp_core.relocation.screen.CoreView.build(h.getLevel(), h.absolutePos(CORE)).getString("Detail");
                    check(said.contains("Command Block at") || said.contains("command_block"), "the screen says which: " + said);
                    check(cell(h).getEnergyStored() == 1_000_000 && res(h).stored() == 10_000, "nothing paid");
                    h.setBlock(command, Blocks.AIR);
                    forget(h);
                })
                .thenSucceed();
    }

    /** RL-A6c, RL-16 S4: the engine refusing at the jump is a cancel: half back, and the beacon back with its name and listing. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_a_refusal_at_the_jump_gives_half_back_and_the_beacon_back(GameTestHelper h) {
        UUID owner = UUID.randomUUID();
        machine(h, owner, true);
        BlockPos command = new BlockPos(1, 4, 1);
        h.startSequence()
                .thenWaitUntil(() -> ready(h))
                .thenExecute(() -> begins(h, RelocationRuns.start(h.getLevel(), h.absolutePos(CORE), null, target(h))))
                .thenWaitUntil(() -> check(run(h).state() == RelocationRun.State.CHARGING, "charging: " + run(h).state()))
                .thenExecute(() -> h.setBlock(command, Blocks.COMMAND_BLOCK)) // a block the engine never moves, built during the charge
                .thenWaitUntil(() -> waitCounted(h, 11))
                .thenExecute(() -> run(h).fastForward())
                .thenWaitUntil(() -> check(run(h).state() == RelocationRun.State.IDLE && run(h).last() != null, "the jump ends: " + run(h).state()))
                .thenExecute(() -> {
                    check(run(h).last().why() == RelocationRun.Why.ENGINE, "refused by the engine at the jump: " + run(h).last());
                    String said = com.mrgregles.bsp_core.relocation.screen.CoreView.build(h.getLevel(), h.absolutePos(CORE)).getString("Detail");
                    check(said.contains("Command Block at") || said.contains("command_block"), "the screen says which: " + said);
                    // 10 blocks at the start and the 11th at the jump: 11,000 FE and 110 mB paid, half back
                    check(cell(h).getEnergyStored() == 1_000_000 - 5_500, "half of 11,000 FE back: " + cell(h).getEnergyStored());
                    check(res(h).stored() == 10_000 - 55, "half of 110 mB back: " + res(h).stored());
                    gaveBack(h, 5_500, 11_000, 55, 110);
                    check(h.getBlockEntity(BEACON) instanceof LandingBeaconBlockEntity b && "Hill Fort".equals(b.name()) && owner.equals(b.placer()),
                            "the beacon stands again with its name and placer");
                    check(BeaconLedger.get(h.getLevel().getServer()).at(target(h)) != null, "and is listed again");
                    h.setBlock(command, Blocks.AIR);
                    forget(h);
                })
                .thenSucceed();
    }

    /** What the core's screen says came back, of what was paid. */
    private static void gaveBack(GameTestHelper h, long fe, long ofFE, long mb, long ofMB) {
        var v = com.mrgregles.bsp_core.relocation.screen.CoreView.build(h.getLevel(), h.absolutePos(CORE));
        check(v.contains("Back"), "the screen says what came back");
        var b = v.getCompound("Back");
        check(b.getLong("FE") == fe && b.getLong("OfFE") == ofFE && b.getLong("MB") == mb && b.getLong("OfMB") == ofMB, "what really came back: " + b);
    }

    /** Only what the cells and reservoirs had room for came back, and the screen says that; a new try clears it. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_the_screen_says_what_really_came_back(GameTestHelper h) {
        machine(h, UUID.randomUUID(), true);
        h.startSequence()
                .thenWaitUntil(() -> ready(h))
                .thenExecute(() -> begins(h, RelocationRuns.start(h.getLevel(), h.absolutePos(CORE), null, target(h))))
                .thenWaitUntil(() -> check(run(h).state() == RelocationRun.State.CHARGING, "charging: " + run(h).state()))
                .thenExecute(() -> {
                    check(!com.mrgregles.bsp_core.relocation.screen.CoreView.build(h.getLevel(), h.absolutePos(CORE)).contains("Back"), "nothing came back yet");
                    int full = cell(h).getMaxEnergyStored();
                    while (cell(h).getEnergyStored() < full - 1_000 && cell(h).receiveEnergy(full - 1_000 - cell(h).getEnergyStored(), false) > 0) {
                        // topped up meanwhile: 1,000 FE of room is left
                    }
                    check(cell(h).getEnergyStored() == full - 1_000, "room for 1,000: " + cell(h).getEnergyStored() + " of " + full);
                    RelocationRuns.cancel(h.getLevel(), h.absolutePos(CORE));
                    gaveBack(h, 1_000, 10_000, 50, 100);
                    RelocationRuns.start(h.getLevel(), h.absolutePos(CORE), null, null);
                    check(!com.mrgregles.bsp_core.relocation.screen.CoreView.build(h.getLevel(), h.absolutePos(CORE)).contains("Back"), "a new try: the old figures go");
                    forget(h);
                })
                .thenSucceed();
    }

    /** RL-A6c, RL-16 S3: blocks added during the charge that the machine cannot pay for cancel the jump (half back). */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_a_jump_the_machine_cannot_pay_for_is_cancelled(GameTestHelper h) {
        machine(h, UUID.randomUUID(), true);
        h.startSequence()
                .thenWaitUntil(() -> ready(h))
                .thenExecute(() -> begins(h, RelocationRuns.start(h.getLevel(), h.absolutePos(CORE), null, target(h))))
                .thenWaitUntil(() -> check(run(h).state() == RelocationRun.State.CHARGING, "charging: " + run(h).state()))
                .thenExecute(() -> {
                    for (BlockPos p : new BlockPos[]{new BlockPos(1, 4, 1), new BlockPos(2, 4, 1), new BlockPos(3, 4, 1), new BlockPos(1, 4, 3), new BlockPos(3, 4, 3)}) {
                        h.setBlock(p, Blocks.STONE);
                    }
                    cell(h).extractEnergy(Integer.MAX_VALUE, false); // the cell is emptied meanwhile
                })
                .thenWaitUntil(() -> waitCounted(h, 15))
                .thenExecute(() -> run(h).fastForward())
                .thenWaitUntil(() -> check(run(h).state() == RelocationRun.State.IDLE && run(h).last() != null, "the jump ends: " + run(h).state()))
                .thenExecute(() -> {
                    check(run(h).last().why() == RelocationRun.Why.ENERGY, "cancelled: the extra 5,000 FE are not there: " + run(h).last());
                    check(h.getBlockState(CORE).is(ModBlocks.RELOCATION_CORE.get()), "nothing moved");
                    forget(h);
                })
                .thenSucceed();
    }

    /** RL-A6c: after a restart cut a charge short (its payment still on the core), everything comes back. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public static void relocation_a_restart_mid_charge_gives_everything_back(GameTestHelper h) {
        RelocationCoreBlockEntity be = machine(h, UUID.randomUUID(), true);
        h.startSequence()
                .thenWaitUntil(() -> ready(h))
                .thenExecute(() -> { // as a restart leaves it: paid, no charge running
                    cell(h).extractEnergy(10_000, false);
                    res(h).drain(100);
                    be.paidFE = 10_000;
                    be.paidMB = 100;
                    be.setChanged();
                })
                .thenWaitUntil(() -> check(be.paidFE == 0 && be.paidMB == 0, "the payment is settled"))
                .thenExecute(() -> {
                    check(cell(h).getEnergyStored() == 1_000_000 && res(h).stored() == 10_000, "all of it back: " + cell(h).getEnergyStored() + " FE, " + res(h).stored() + " mB");
                    forget(h);
                })
                .thenSucceed();
    }

    /** RL-A6c, Q42: the beacon broken during the charge cancels it with no damage: half back, nothing broken. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_a_broken_beacon_cancels_with_no_damage(GameTestHelper h) {
        machine(h, UUID.randomUUID(), true);
        h.startSequence()
                .thenWaitUntil(() -> ready(h))
                .thenExecute(() -> begins(h, RelocationRuns.start(h.getLevel(), h.absolutePos(CORE), null, target(h))))
                .thenWaitUntil(() -> check(run(h).state() == RelocationRun.State.CHARGING, "charging: " + run(h).state()))
                .thenExecute(() -> h.setBlock(BEACON, Blocks.AIR))
                .thenWaitUntil(() -> check(run(h).state() == RelocationRun.State.IDLE && run(h).last() != null, "the charge ends: " + run(h).state()))
                .thenExecute(() -> {
                    check(run(h).last().why() == RelocationRun.Why.BEACON_GONE, "the beacon is gone: " + run(h).last());
                    check(run(h).broken().isEmpty(), "no damage: " + run(h).broken());
                    check(cell(h).getEnergyStored() == 1_000_000 - 5_000, "half back: " + cell(h).getEnergyStored());
                    forget(h);
                })
                .thenSucceed();
    }

    /** RL-A6c, Q49: a steal starting near the region during the charge cancels it with no damage: half back, nothing broken (own batch). */
    @GameTest(template = EMPTY, batch = "relocation_run_steal", timeoutTicks = 1500)
    public static void relocation_a_steal_starting_near_cancels_the_charge_with_no_damage(GameTestHelper h) {
        RelocationTestTeams.clearLeftoverTotems(h, true); // alone in its batch: any totem here is an earlier batch's
        machine(h, UUID.randomUUID(), true);
        BlockPos t = new BlockPos(6, 2, 8);
        net.minecraft.server.level.ServerPlayer[] thief = new net.minecraft.server.level.ServerPlayer[1];
        h.startSequence()
                .thenWaitUntil(() -> ready(h))
                .thenExecute(() -> begins(h, RelocationRuns.start(h.getLevel(), h.absolutePos(CORE), null, target(h))))
                .thenWaitUntil(() -> check(run(h).state() == RelocationRun.State.CHARGING, "charging: " + run(h).state()))
                .thenExecute(() -> {
                    h.setBlock(t, ModBlocks.SHATTER_TOTEM.get());
                    var totem = (com.mrgregles.bsp_core.totem.ShatterTotemBlockEntity) h.getBlockEntity(t);
                    totem.setOwner(new com.mrgregles.bsp_core.totem.TotemOwner(UUID.randomUUID(), "Victim"));
                    totem.setTier(1);
                    thief[0] = MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
                    BlockPos abs = h.absolutePos(t);
                    thief[0].setPos(abs.getX() + 1.5, abs.getY(), abs.getZ() + 0.5);
                    totem.tryStartSteal(thief[0]);
                    check(totem.getSteal().isPresent(), "the steal started");
                })
                .thenWaitUntil(() -> {
                    // a mock thief is in no player list, so its steal ends at the totem's next tick; the charge looks once a second:
                    // the steal is started again each tick until the charge sees one
                    if (run(h).state() == RelocationRun.State.CHARGING && h.getBlockEntity(t) instanceof com.mrgregles.bsp_core.totem.ShatterTotemBlockEntity totem
                            && totem.getSteal().isEmpty()) {
                        totem.tryStartSteal(thief[0]);
                    }
                    check(run(h).state() == RelocationRun.State.IDLE && run(h).last() != null, "the charge ends: " + run(h).state());
                })
                .thenExecute(() -> {
                    check(run(h).last().why() == RelocationRun.Why.STEAL, "a steal nearby: " + run(h).last());
                    check(run(h).broken().isEmpty(), "no damage: " + run(h).broken());
                    check(cell(h).getEnergyStored() == 1_000_000 - 5_000, "half back: " + cell(h).getEnergyStored());
                    h.setBlock(t, Blocks.AIR);
                    forget(h);
                })
                .thenSucceed();
    }

    // ---- RL-A6c: damage (a core alone, its region filled by the test)

    private static RelocationRun bareCore(GameTestHelper h) {
        var state = ModBlocks.RELOCATION_CORE.get().defaultBlockState().setValue(RelocationCoreBlock.FACING, Direction.NORTH);
        h.setBlock(CORE, state.setValue(RelocationCoreBlock.HALF, DoubleBlockHalf.LOWER));
        h.setBlock(CORE.above(), state.setValue(RelocationCoreBlock.HALF, DoubleBlockHalf.UPPER));
        RelocationCoreBlockEntity be = (RelocationCoreBlockEntity) h.getBlockEntity(CORE);
        be.setOwner(UUID.randomUUID());
        be.setRegion(new Region(Shape.BOX, 3, 3, 3, 0, 1, 0));
        return RelocationRuns.of(h.getLevel(), h.absolutePos(CORE));
    }

    /** RL-A6c, Q32, Q69: damage breaks a block as if mined (it drops), and a container is a quarter as likely to break; a broken one spills. */
    @GameTest(template = EMPTY, batch = "relocation_damage", timeoutTicks = 100)
    public static void relocation_damage_drops_as_mined_and_spares_containers(GameTestHelper h) {
        RelocationRun run = bareCore(h);
        BlockPos stone = new BlockPos(1, 4, 1), chest = new BlockPos(3, 4, 3);
        net.minecraft.util.RandomSource random = net.minecraft.util.RandomSource.create(7);
        net.minecraft.world.phys.AABB area = new net.minecraft.world.phys.AABB(h.absolutePos(new BlockPos(0, 1, 0)), h.absolutePos(new BlockPos(5, 6, 5)));
        int stones = 0, chests = 0;
        boolean cobble = false, diamond = false;
        for (int trial = 0; trial < 200; trial++) {
            h.setBlock(stone, Blocks.STONE);
            h.setBlock(chest, Blocks.CHEST);
            ((net.minecraft.world.Container) h.getBlockEntity(chest)).setItem(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND));
            run.breakBlocks(1, random);
            stones += h.getBlockState(stone).isAir() ? 1 : 0;
            chests += h.getBlockState(chest).isAir() ? 1 : 0;
            for (var e : h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, area)) {
                cobble |= e.getItem().is(net.minecraft.world.item.Items.COBBLESTONE);
                diamond |= e.getItem().is(net.minecraft.world.item.Items.DIAMOND);
                e.discard();
            }
        }
        h.setBlock(stone, Blocks.AIR);
        h.setBlock(chest, Blocks.AIR);
        int all = stones + chests;
        check(all > 150, "most trials broke something: " + all);
        double share = chests / (double) all; // a chest is picked as often as the stone, then kept 3 times in 4: about 1 in 5
        check(share > .1 && share < .32, "chests broken about 1 in 5 (" + chests + " of " + all + ")");
        check(cobble, "the stone dropped as if mined");
        check(diamond, "a broken chest spilled its diamond");
        h.succeed();
    }

    /** RL-A6c, Q31: damage never breaks unbreakable blocks or fluids (nor the core). */
    @GameTest(template = EMPTY, batch = "relocation_damage", timeoutTicks = 100)
    public static void relocation_damage_never_breaks_unbreakable_blocks_or_fluids(GameTestHelper h) {
        RelocationRun run = bareCore(h);
        java.util.List<BlockPos> filled = new java.util.ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(new BlockPos(1, 2, 1), new BlockPos(3, 4, 3))) {
            if (h.getBlockState(p).isAir()) {
                filled.add(p.immutable());
                h.getLevel().setBlock(h.absolutePos(p), (p.getY() == 3 ? Blocks.WATER : Blocks.BEDROCK).defaultBlockState(), 2 | 16);
            }
        }
        run.breakBlocks(5, net.minecraft.util.RandomSource.create(3));
        check(run.broken().isEmpty(), "nothing broken: " + run.broken());
        check(h.getBlockState(CORE).is(ModBlocks.RELOCATION_CORE.get()), "the core stands");
        for (BlockPos p : filled) {
            h.getLevel().setBlock(h.absolutePos(p), Blocks.AIR.defaultBlockState(), 2 | 16);
        }
        h.succeed();
    }

    /** RL-A6c, Q31, Q38: Shock Dampener I, II, III cut damage by 25, 50, 75%, anchors on four sides by a further 25%; the best chip counts. */
    @GameTest(template = EMPTY, batch = "relocation_damage", timeoutTicks = 100)
    public static void relocation_shock_dampeners_cut_damage_and_the_best_counts(GameTestHelper h) {
        check(com.mrgregles.bsp_core.relocation.run.Costs.damage(1000, 1, 0, false) == 30, "3% of 1,000 at full charge");
        check(com.mrgregles.bsp_core.relocation.run.Costs.damage(1000, 1, 1, false) == 22, "Shock Dampener I: 22");
        check(com.mrgregles.bsp_core.relocation.run.Costs.damage(1000, 1, 2, false) == 15, "Shock Dampener II: 15");
        check(com.mrgregles.bsp_core.relocation.run.Costs.damage(1000, 1, 3, false) == 7, "Shock Dampener III: 7");
        check(com.mrgregles.bsp_core.relocation.run.Costs.damage(1000, .5, 2, true) == 5, "half charged, II, four anchors: 5");
        bareCore(h);
        for (Object[] bay : new Object[][]{{new BlockPos(2, 2, 1), 3}, {new BlockPos(2, 2, 3), 5}}) { // Shock Dampener I north, III south
            h.setBlock((BlockPos) bay[0], ModBlocks.UPGRADE_BAY.get());
            ((com.mrgregles.bsp_core.relocation.machine.UpgradeBayBlockEntity) h.getBlockEntity((BlockPos) bay[0]))
                    .insert(new net.minecraft.world.item.ItemStack(com.mrgregles.bsp_core.registry.ModItems.UPGRADE_CHIPS.get((Integer) bay[1]).get()));
        }
        h.succeedWhen(() -> {
            var s = CoreStructures.get(h.getLevel(), h.absolutePos(CORE));
            check(s != null && s.highestTier(h.getLevel(), com.mrgregles.bsp_core.relocation.machine.UpgradeChipItem.Family.SHOCK) == 3,
                    "the best dampener counts: " + (s == null ? null : s.highestTier(h.getLevel(), com.mrgregles.bsp_core.relocation.machine.UpgradeChipItem.Family.SHOCK)));
        });
    }

    // ---- RL-A6c: caps (own batch: they change this server's settings)

    /** RL-A6c, Q29: at most maxBlocks counted blocks (TOO_MANY) and maxSide a side (TOO_WIDE); both editable. */
    @GameTest(template = EMPTY, batch = "relocation_caps", timeoutTicks = 200)
    public static void relocation_size_caps_refuse_too_many_blocks_or_too_wide_a_region(GameTestHelper h) {
        RelocationTestTeams.clearLeftoverTotems(h, true); // alone in its batch: any totem here is an earlier batch's
        RelocationCoreBlockEntity be = machine(h, UUID.randomUUID(), true);
        h.startSequence()
                .thenWaitUntil(() -> ready(h))
                .thenExecute(() -> {
                    int blocks = com.mrgregles.bsp_core.BSPConfig.RELOCATION_MAX_BLOCKS.get(), side = com.mrgregles.bsp_core.BSPConfig.RELOCATION_MAX_SIDE.get();
                    try {
                        com.mrgregles.bsp_core.BSPConfig.RELOCATION_MAX_BLOCKS.set(5);
                        var p = com.mrgregles.bsp_core.relocation.region.RegionCheck.check(h.getLevel(), h.absolutePos(CORE));
                        check(p.stream().anyMatch(x -> x.kind() == com.mrgregles.bsp_core.relocation.region.RegionCheck.Kind.TOO_MANY), "10 blocks over a cap of 5: " + p);
                        com.mrgregles.bsp_core.BSPConfig.RELOCATION_MAX_BLOCKS.set(blocks);
                        be.setRegion(new Region(Shape.BOX, 5, 3, 3, 0, 1, 0)); // set first: a region is cut to the cap as it is set
                        com.mrgregles.bsp_core.BSPConfig.RELOCATION_MAX_SIDE.set(4);
                        var q = com.mrgregles.bsp_core.relocation.region.RegionCheck.check(h.getLevel(), h.absolutePos(CORE));
                        check(q.stream().anyMatch(x -> x.kind() == com.mrgregles.bsp_core.relocation.region.RegionCheck.Kind.TOO_WIDE), "5 wide over a cap of 4: " + q);
                    } finally {
                        com.mrgregles.bsp_core.BSPConfig.RELOCATION_MAX_BLOCKS.set(blocks);
                        com.mrgregles.bsp_core.BSPConfig.RELOCATION_MAX_SIDE.set(side);
                        be.setRegion(new Region(Shape.BOX, 3, 3, 3, 0, 1, 0));
                    }
                    forget(h);
                })
                .thenSucceed();
    }

    // ---- RL-A6d: the jump's landing, the Allegiance chip, held chunks, the screen while charging, cooldown, where it works

    /** A Base Teleporter whose trigger's place holds an Upgrade Bay with {@code chip} (still 10 counted blocks). */
    private static RelocationCoreBlockEntity machineWithChip(GameTestHelper h, UUID owner, int chip) {
        RelocationCoreBlockEntity be = machine(h, owner, true);
        h.setBlock(TRIGGER, ModBlocks.UPGRADE_BAY.get());
        ((com.mrgregles.bsp_core.relocation.machine.UpgradeBayBlockEntity) h.getBlockEntity(TRIGGER))
                .insert(new net.minecraft.world.item.ItemStack(com.mrgregles.bsp_core.registry.ModItems.UPGRADE_CHIPS.get(chip).get()));
        return be;
    }

    private static <T extends net.minecraft.world.entity.Mob> T still(GameTestHelper h, net.minecraft.world.entity.EntityType<T> type, BlockPos at) {
        T e = h.spawn(type, at);
        e.setNoAi(true);
        e.setNoGravity(true);
        return e;
    }

    private static net.minecraft.world.phys.AABB landingArea(GameTestHelper h) {
        return new net.minecraft.world.phys.AABB(h.absolutePos(new BlockPos(7, 2, 1)), h.absolutePos(new BlockPos(10, 5, 4)));
    }

    /** RL-A6d, Q45: with the Overwrite Upgrade a jump deletes the landing's terrain, under the base's blocks and its air alike, and nothing drops; without the Allegiance chip a wild pig goes too. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_overwrite_clears_the_landing_at_the_jump_with_no_drops(GameTestHelper h) {
        machineWithChip(h, UUID.randomUUID(), 1);
        BlockPos underBay = new BlockPos(9, 2, 2), inAir = new BlockPos(9, 3, 3), log = new BlockPos(7, 4, 1);
        h.setBlock(underBay, Blocks.STONE); // the bay from (3,2,2) lands here
        h.setBlock(inAir, Blocks.DIRT); // air from (3,3,3) lands here
        h.setBlock(log, Blocks.OAK_LOG); // air from (1,4,1)
        net.minecraft.world.entity.animal.Pig pig = still(h, net.minecraft.world.entity.EntityType.PIG, new BlockPos(1, 3, 3));
        net.minecraft.world.phys.AABB around = new net.minecraft.world.phys.AABB(h.absolutePos(new BlockPos(0, 0, 0)), h.absolutePos(new BlockPos(12, 7, 6)));
        h.startSequence()
                .thenWaitUntil(() -> counted(h))
                .thenExecute(() -> check(h.getBlockState(underBay).is(Blocks.STONE) && h.getBlockState(inAir).is(Blocks.DIRT) && h.getBlockState(log).is(Blocks.OAK_LOG),
                        "the terrain stands in the landing"))
                .thenExecute(() -> begins(h, RelocationRuns.start(h.getLevel(), h.absolutePos(CORE), null, target(h))))
                .thenWaitUntil(() -> check(run(h).state() == RelocationRun.State.CHARGING, "charging over the terrain: " + run(h).state() + " " + run(h).last()))
                .thenExecute(() -> run(h).fastForward())
                .thenWaitUntil(() -> check(h.getBlockState(BEACON).getBlock() instanceof RelocationCoreBlock && run(h).state() == RelocationRun.State.IDLE,
                        "the base landed and the move finished (entities go after the blocks): " + run(h).state() + " " + run(h).last()))
                .thenExecute(() -> {
                    check(h.getBlockState(underBay).is(ModBlocks.UPGRADE_BAY.get()), "the bay stands where the stone was: " + h.getBlockState(underBay));
                    check(h.getBlockState(inAir).isAir() && h.getBlockState(log).isAir(), "terrain where the base had air is gone");
                    var drops = h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, around);
                    check(drops.isEmpty(), "nothing dropped: " + drops);
                    var pigs = h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.animal.Pig.class, landingArea(h));
                    check(pigs.size() == 1 && pig.isAlive() && !pig.hasEffect(net.minecraft.world.effect.MobEffects.SLOW_FALLING),
                            "with no Allegiance Filter the wild pig went: " + pigs.size());
                    pigs.forEach(net.minecraft.world.entity.Entity::discard);
                })
                .thenSucceed();
    }

    /** RL-A6d, Q39, Q48: an Allegiance Filter in a bay turns the filter on at a real jump: the owner's dog goes, a wild pig stays and floats down. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_the_allegiance_chip_turns_the_filter_on_at_the_jump(GameTestHelper h) {
        UUID owner = UUID.randomUUID();
        machineWithChip(h, owner, 2);
        net.minecraft.world.entity.animal.Pig pig = still(h, net.minecraft.world.entity.EntityType.PIG, new BlockPos(1, 3, 3));
        net.minecraft.world.entity.animal.Wolf dog = still(h, net.minecraft.world.entity.EntityType.WOLF, new BlockPos(3, 3, 1));
        dog.setTame(true);
        dog.setOwnerUUID(owner);
        h.startSequence()
                .thenWaitUntil(() -> ready(h))
                .thenExecute(() -> begins(h, RelocationRuns.start(h.getLevel(), h.absolutePos(CORE), null, target(h))))
                .thenWaitUntil(() -> check(run(h).state() == RelocationRun.State.CHARGING, "charging: " + run(h).state() + " " + run(h).last()))
                .thenExecute(() -> run(h).fastForward())
                .thenWaitUntil(() -> check(h.getBlockState(BEACON).getBlock() instanceof RelocationCoreBlock && run(h).state() == RelocationRun.State.IDLE,
                        "the base landed and the move finished (entities go after the blocks): " + run(h).state() + " " + run(h).last()))
                .thenExecute(() -> {
                    var dogs = h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.animal.Wolf.class, landingArea(h));
                    check(dogs.size() == 1, "the owner's dog went");
                    check(h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.animal.Pig.class, landingArea(h)).isEmpty(), "the wild pig did not");
                    check(pig.isAlive() && pig.hasEffect(net.minecraft.world.effect.MobEffects.SLOW_FALLING), "it stayed and floats down");
                    dogs.forEach(net.minecraft.world.entity.Entity::discard);
                    pig.discard();
                })
                .thenSucceed();
    }

    /** Whether {@code cp} holds one of the relocation engine's chunk tickets (read from the world's ticket table). */
    @SuppressWarnings("unchecked")
    private static boolean relocationTicket(net.minecraft.server.level.ServerLevel level, net.minecraft.world.level.ChunkPos cp) {
        var dm = level.getChunkSource().chunkMap.getDistanceManager();
        try {
            for (java.lang.reflect.Field f : net.minecraft.server.level.DistanceManager.class.getDeclaredFields()) {
                if (f.getType() == it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap.class) {
                    f.setAccessible(true);
                    var map = (it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<net.minecraft.util.SortedArraySet<net.minecraft.server.level.Ticket<?>>>) f.get(dm);
                    var set = map.get(cp.toLong());
                    if (set != null) {
                        for (net.minecraft.server.level.Ticket<?> t : set) {
                            if (t.getType().toString().equals("bsp_core_relocation")) {
                                return true;
                            }
                        }
                    }
                }
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            throw new GameTestAssertException("the ticket table could not be read: " + e);
        }
        return false;
    }

    private static java.util.Set<net.minecraft.world.level.ChunkPos> heldChunks(BlockPos min, BlockPos max) {
        java.util.Set<net.minecraft.world.level.ChunkPos> out = new java.util.HashSet<>();
        for (int cx = (min.getX() - 1) >> 4; cx <= (max.getX() + 1) >> 4; cx++) {
            for (int cz = (min.getZ() - 1) >> 4; cz <= (max.getZ() + 1) >> 4; cz++) {
                out.add(new net.minecraft.world.level.ChunkPos(cx, cz));
            }
        }
        return out;
    }

    /** RL-A6d, Q42: the beacon's chunks are held loaded while the charge runs, and let go when it ends (own batch: a neighbouring test's charge would hold the same chunks). */
    @GameTest(template = EMPTY, batch = "relocation_landing_hold", timeoutTicks = 1500)
    public static void relocation_the_beacons_chunks_are_held_while_charging(GameTestHelper h) {
        RelocationTestTeams.clearLeftoverTotems(h, true); // alone in its batch: any totem here is an earlier batch's
        UUID owner = UUID.randomUUID();
        RelocationCoreBlockEntity be = machine(h, owner, true);
        BlockPos far = new BlockPos(2, 2, 22); // its landing's chunks are not the region's
        for (BlockPos p : BlockPos.betweenClosed(new BlockPos(1, 2, 21), new BlockPos(3, 4, 23))) {
            h.setBlock(p, Blocks.AIR);
        }
        h.setBlock(far, ModBlocks.LANDING_BEACON.get());
        ((LandingBeaconBlockEntity) h.getBlockEntity(far)).set("Far Field", owner);
        BeaconLedger.get(h.getLevel().getServer()).put(h.getLevel().dimension(), h.absolutePos(far), "Far Field", owner);
        GlobalPos to = GlobalPos.of(h.getLevel().dimension(), h.absolutePos(far));
        be.target = to;
        var landing = heldChunks(h.absolutePos(new BlockPos(1, 2, 21)), h.absolutePos(new BlockPos(3, 4, 23)));
        var region = heldChunks(h.absolutePos(new BlockPos(1, 2, 1)), h.absolutePos(new BlockPos(3, 4, 3)));
        check(landing.stream().noneMatch(region::contains), "the landing's chunks are apart from the region's: " + landing + " " + region);
        landing.forEach(cp -> h.getLevel().getChunk(cp.x, cp.z));
        h.startSequence()
                .thenWaitUntil(() -> ready(h))
                .thenExecute(() -> check(landing.stream().noneMatch(cp -> relocationTicket(h.getLevel(), cp)), "nothing holds the landing before the start"))
                .thenExecute(() -> begins(h, RelocationRuns.start(h.getLevel(), h.absolutePos(CORE), null, to)))
                .thenWaitUntil(() -> check(run(h).state() == RelocationRun.State.CHARGING, "charging: " + run(h).state() + " " + run(h).last()))
                .thenExecute(() -> {
                    for (var cp : landing) {
                        check(relocationTicket(h.getLevel(), cp), "the charge holds the landing's chunk " + cp);
                    }
                    RelocationRuns.cancel(h.getLevel(), h.absolutePos(CORE));
                    for (var cp : landing) {
                        check(!relocationTicket(h.getLevel(), cp), "a cancel lets go of " + cp);
                    }
                    BeaconLedger.get(h.getLevel().getServer()).remove(to.dimension(), to.pos());
                    forget(h);
                })
                .thenSucceed();
    }

    /** RL-A6d, RL-11: while the jump checks or charges, the screen cannot change the region or the beacon; once idle again it can. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_the_region_and_beacon_are_locked_while_charging(GameTestHelper h) {
        var owner = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        RelocationCoreBlockEntity be = machine(h, owner.getUUID(), true);
        owner.setPos(net.minecraft.world.phys.Vec3.atCenterOf(h.absolutePos(new BlockPos(2, 2, 5))));
        BlockPos second = new BlockPos(8, 2, 8);
        h.setBlock(second, ModBlocks.LANDING_BEACON.get());
        ((LandingBeaconBlockEntity) h.getBlockEntity(second)).set("Second", owner.getUUID());
        BeaconLedger.get(h.getLevel().getServer()).put(h.getLevel().dimension(), h.absolutePos(second), "Second", owner.getUUID());
        BlockPos c = h.absolutePos(CORE);
        com.mrgregles.bsp_core.relocation.screen.CoreActions.Action[] moves = {com.mrgregles.bsp_core.relocation.screen.CoreActions.Action.SHAPE,
                com.mrgregles.bsp_core.relocation.screen.CoreActions.Action.SIZE, com.mrgregles.bsp_core.relocation.screen.CoreActions.Action.OFFSET};
        Runnable tryAll = () -> {
            com.mrgregles.bsp_core.relocation.screen.CoreActions.apply(owner, c, moves[0], Shape.SPHERE.ordinal(), 0);
            com.mrgregles.bsp_core.relocation.screen.CoreActions.apply(owner, c, moves[1], 0, 2);
            com.mrgregles.bsp_core.relocation.screen.CoreActions.apply(owner, c, moves[2], 1, 1);
            var list = com.mrgregles.bsp_core.relocation.landing.LandingChecks.beacons(h.getLevel(), c);
            for (int i = 0; i < list.size(); i++) {
                if (list.get(i).name().equals("Second")) {
                    com.mrgregles.bsp_core.relocation.screen.CoreActions.apply(owner, c, com.mrgregles.bsp_core.relocation.screen.CoreActions.Action.TARGET, i,
                            Long.hashCode(list.get(i).where().pos().asLong()));
                }
            }
        };
        Region before = be.region();
        h.startSequence()
                .thenWaitUntil(() -> ready(h))
                .thenExecute(() -> {
                    begins(h, RelocationRuns.start(h.getLevel(), c, null, target(h)));
                    check(run(h).state() == RelocationRun.State.CHECKING, "checking the landing");
                    tryAll.run();
                    check(be.region().equals(before) && target(h).equals(be.target), "nothing changes while checking: " + be.region());
                })
                .thenWaitUntil(() -> check(run(h).state() == RelocationRun.State.CHARGING, "charging: " + run(h).state() + " " + run(h).last()))
                .thenExecute(() -> {
                    tryAll.run();
                    check(be.region().equals(before), "the region stays while charging: " + be.region());
                    check(target(h).equals(be.target), "and the beacon: " + be.target);
                    RelocationRuns.cancel(h.getLevel(), c);
                    tryAll.run();
                    check(be.region().shape() == Shape.SPHERE && be.target != null && be.target.pos().equals(h.absolutePos(second)), "idle again, both change: " + be.region());
                    BeaconLedger.get(h.getLevel().getServer()).remove(h.getLevel().dimension(), h.absolutePos(second));
                    forget(h);
                })
                .thenSucceed();
    }

    /** RL-A6d, Q50, Q74: the cooldownMinutes setting sets the cooldown a jump starts (own batch: changes a setting). */
    @GameTest(template = EMPTY, batch = "relocation_cooldown_setting", timeoutTicks = 1500)
    public static void relocation_the_cooldown_setting_sets_the_cooldown(GameTestHelper h) {
        RelocationTestTeams.clearLeftoverTotems(h, true); // alone in its batch: any totem here is an earlier batch's
        machine(h, UUID.randomUUID(), true);
        int was = com.mrgregles.bsp_core.BSPConfig.RELOCATION_COOLDOWN_MINUTES.get();
        long[] ff = new long[1];
        h.startSequence()
                .thenWaitUntil(() -> ready(h))
                .thenExecute(() -> begins(h, RelocationRuns.start(h.getLevel(), h.absolutePos(CORE), null, target(h))))
                .thenWaitUntil(() -> check(run(h).state() == RelocationRun.State.CHARGING, "charging: " + run(h).state() + " " + run(h).last()))
                .thenExecute(() -> {
                    com.mrgregles.bsp_core.BSPConfig.RELOCATION_COOLDOWN_MINUTES.set(45);
                    ff[0] = h.getLevel().getGameTime();
                    run(h).fastForward();
                })
                .thenWaitUntil(() -> {
                    if (run(h).state() == RelocationRun.State.CHARGING) {
                        throw new GameTestAssertException("still charging");
                    }
                    com.mrgregles.bsp_core.BSPConfig.RELOCATION_COOLDOWN_MINUTES.set(was);
                })
                .thenWaitUntil(() -> check(h.getBlockState(BEACON).getBlock() instanceof RelocationCoreBlock && run(h).state() == RelocationRun.State.IDLE,
                        "the base landed and the move finished (entities go after the blocks): " + run(h).state() + " " + run(h).last()))
                .thenExecute(() -> {
                    RelocationCoreBlockEntity moved = (RelocationCoreBlockEntity) h.getBlockEntity(BEACON);
                    long jumpedAt = com.mrgregles.bsp_core.relocation.run.RelocationOwners.cooldownUntil(h.getLevel().getServer(), moved) - 45 * 60 * 20;
                    check(jumpedAt >= ff[0] && jumpedAt <= h.getLevel().getGameTime(), "a 45-minute cooldown: off by " + (jumpedAt - ff[0]) + " ticks");
                })
                .thenSucceed();
    }

    /** RL-A6d, Q58: a Base Teleporter does not work in a world where totems may not stand, nor on a server listed in disabledServers (NOT_HERE; own batch: changes settings). */
    @GameTest(template = EMPTY, batch = "relocation_where", timeoutTicks = 40)
    public static void relocation_it_works_only_in_totem_worlds_and_not_on_disabled_servers(GameTestHelper h) {
        RelocationTestTeams.clearLeftoverTotems(h, true); // alone in its batch: any totem here is an earlier batch's
        bareCore(h);
        var level = h.getLevel();
        BlockPos c = h.absolutePos(CORE);
        var allowed = com.mrgregles.bsp_core.BSPConfig.ALLOWED_DIMENSIONS.get();
        var off = com.mrgregles.bsp_core.BSPConfig.RELOCATION_DISABLED_SERVERS.get();
        String me = com.mrgregles.bsp_core.BSPConfig.STORAGE_SERVER_ID.get();
        try {
            RelocationRun.Reason r = RelocationRuns.start(level, c, null, null);
            check(r != null && r.why() == RelocationRun.Why.NO_TARGET, "here it works (only the target is missing): " + r);
            com.mrgregles.bsp_core.BSPConfig.ALLOWED_DIMENSIONS.set(java.util.List.of("minecraft:the_nether", "minecraft:the_end"));
            r = RelocationRuns.start(level, c, null, null);
            check(r != null && r.why() == RelocationRun.Why.NOT_HERE, "not in a world where totems may not stand: " + r);
            com.mrgregles.bsp_core.BSPConfig.ALLOWED_DIMENSIONS.set(allowed);
            com.mrgregles.bsp_core.BSPConfig.RELOCATION_DISABLED_SERVERS.set(java.util.List.of(me + "-other"));
            r = RelocationRuns.start(level, c, null, null);
            check(r != null && r.why() == RelocationRun.Why.NO_TARGET, "another server listed changes nothing here: " + r);
            com.mrgregles.bsp_core.BSPConfig.RELOCATION_DISABLED_SERVERS.set(java.util.List.of("spawn", me));
            r = RelocationRuns.start(level, c, null, null);
            check(r != null && r.why() == RelocationRun.Why.NOT_HERE, "not on a server in disabledServers: " + r);
        } finally {
            com.mrgregles.bsp_core.BSPConfig.ALLOWED_DIMENSIONS.set(allowed);
            com.mrgregles.bsp_core.BSPConfig.RELOCATION_DISABLED_SERVERS.set(off);
        }
        h.succeed();
    }

    /** The last landing check's problems, for a failure message. */
    private static String landingProblems(GameTestHelper h) {
        var c = com.mrgregles.bsp_core.relocation.landing.LandingChecks.get(h.getLevel(), h.absolutePos(CORE));
        StringBuilder t = new StringBuilder();
        for (var x : com.mrgregles.bsp_core.api.BspTotems.placedNear(h.getLevel(), h.absolutePos(BEACON), 60)) {
            t.append(" totem ").append(x.where().pos().subtract(h.absolutePos(BlockPos.ZERO)).toShortString()).append(" ")
                    .append(h.getLevel().getBlockState(x.where().pos()).getBlock()).append(" owner ").append(x.owner());
        }
        StringBuilder what = new StringBuilder();
        if (c != null) {
            for (BlockPos b : c.blocked()) { // what stands there, and where it is from this test's place
                what.append(" ").append(b.subtract(h.absolutePos(BlockPos.ZERO)).toShortString()).append("=").append(h.getLevel().getBlockState(b).getBlock());
            }
        }
        return c == null ? "" : "landing: " + c.problems() + " " + c.blocked() + what + t;
    }

    // ---- RL-A6e: triggers and charge time

    /** A second Relocation Trigger, east of the core's upper half (11 counted blocks with it). */
    private static final BlockPos TRIGGER2 = new BlockPos(3, 3, 2);

    private static void power(GameTestHelper h, BlockPos trigger, boolean on) {
        h.setBlock(trigger.east(), on ? Blocks.REDSTONE_BLOCK : Blocks.AIR);
    }

    /** RL-A6e, Q56, RL-9: a LEVEL trigger starts nothing below its level, starts as the signal reaches it, and does not start again while the signal stays on. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_a_level_trigger_needs_its_level_and_fires_once_while_held(GameTestHelper h) {
        UUID owner = UUID.randomUUID();
        RelocationCoreBlockEntity be = machine(h, owner, true);
        RelocationRuns.ONLINE_FOR_TESTS.add(owner);
        be.levelMode = true;
        be.triggerLevel = 15;
        BlockPos[] wire = {new BlockPos(4, 2, 2), new BlockPos(5, 2, 2)};
        h.startSequence()
                .thenWaitUntil(() -> ready(h))
                .thenExecute(() -> {
                    for (BlockPos w : wire) {
                        h.setBlock(w.below(), Blocks.STONE);
                    }
                    for (BlockPos w : wire) {
                        h.setBlock(w, Blocks.REDSTONE_WIRE);
                    }
                    h.setBlock(new BlockPos(6, 2, 2), Blocks.REDSTONE_BLOCK); // the wire reaches the trigger at 14
                })
                .thenIdle(40)
                .thenExecute(() -> {
                    check(h.getLevel().getBestNeighborSignal(h.absolutePos(TRIGGER)) == 14, "the trigger reads 14: " + h.getLevel().getBestNeighborSignal(h.absolutePos(TRIGGER)));
                    check(run(h).state() == RelocationRun.State.IDLE, "14 is below a level of 15: nothing starts: " + run(h).state());
                    be.triggerLevel = 14;
                })
                .thenWaitUntil(() -> check(run(h).state() == RelocationRun.State.CHARGING, "at a level of 14 it starts: " + run(h).state() + " " + run(h).last() + " " + landingProblems(h)))
                .thenExecute(() -> RelocationRuns.cancel(h.getLevel(), h.absolutePos(CORE)))
                .thenIdle(40)
                .thenExecute(() -> {
                    check(run(h).state() == RelocationRun.State.IDLE && run(h).last() != null && run(h).last().why() == RelocationRun.Why.CANCELLED,
                            "cancelled with the signal still on, it does not start again: " + run(h).state() + " " + run(h).last());
                    h.setBlock(new BlockPos(6, 2, 2), Blocks.AIR);
                    for (BlockPos w : wire) {
                        h.setBlock(w, Blocks.AIR);
                    }
                    RelocationRuns.ONLINE_FOR_TESTS.remove(owner);
                    forget(h);
                })
                .thenSucceed();
    }

    /** RL-A6e, RL-16 S10: cancel on signal loss is for LEVEL only: a PULSE charge goes on when the pulse ends. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_a_pulse_charge_goes_on_when_the_pulse_ends(GameTestHelper h) {
        UUID owner = UUID.randomUUID();
        RelocationCoreBlockEntity be = machine(h, owner, true);
        RelocationRuns.ONLINE_FOR_TESTS.add(owner);
        be.levelMode = false;
        be.cancelOnLoss = true;
        h.startSequence()
                .thenWaitUntil(() -> ready(h))
                .thenExecute(() -> power(h, TRIGGER, true))
                .thenWaitUntil(() -> check(run(h).state() == RelocationRun.State.CHARGING, "the pulse starts it: " + run(h).state() + " " + run(h).last() + " " + com.mrgregles.bsp_core.relocation.region.RegionCheck.check(h.getLevel(), h.absolutePos(CORE))))
                .thenExecute(() -> power(h, TRIGGER, false))
                .thenIdle(30)
                .thenExecute(() -> {
                    check(run(h).state() == RelocationRun.State.CHARGING, "the pulse ending does not cancel it: " + run(h).state() + " " + run(h).last());
                    RelocationRuns.cancel(h.getLevel(), h.absolutePos(CORE));
                    RelocationRuns.ONLINE_FOR_TESTS.remove(owner);
                    forget(h);
                })
                .thenSucceed();
    }

    /** A signal that comes while the machine is walked again (a part was just placed, a chunk of it just loaded) starts the charge once it is. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_a_signal_during_a_walk_is_not_lost(GameTestHelper h) {
        UUID owner = UUID.randomUUID();
        RelocationCoreBlockEntity be = machine(h, owner, true);
        RelocationRuns.ONLINE_FOR_TESTS.add(owner);
        be.levelMode = false;
        BlockPos core = h.absolutePos(CORE);
        Runnable on = () -> {
            com.mrgregles.bsp_core.relocation.machine.CoreStructures.dirty(h.getLevel(), core);
            com.mrgregles.bsp_core.relocation.machine.CoreStructures.dirty(h.getLevel(), core); // twice: another walk follows the first
            power(h, TRIGGER, true);
        };
        h.startSequence()
                .thenWaitUntil(() -> ready(h))
                .thenExecute(on)
                .thenIdle(2)
                .thenExecute(() -> power(h, TRIGGER, false))
                .thenWaitUntil(() -> check(run(h).state() == RelocationRun.State.CHARGING, "a pulse: " + run(h).state() + " " + run(h).last()))
                .thenExecute(() -> {
                    RelocationRuns.cancel(h.getLevel(), core);
                    be.levelMode = true;
                    be.triggerLevel = 1;
                })
                .thenIdle(40)
                .thenExecute(on)
                .thenWaitUntil(() -> check(run(h).state() == RelocationRun.State.CHARGING, "a level: " + run(h).state() + " " + run(h).last()))
                .thenExecute(() -> {
                    RelocationRuns.cancel(h.getLevel(), core);
                    RelocationRuns.ONLINE_FOR_TESTS.remove(owner);
                    forget(h);
                })
                .thenSucceed();
    }

    /** RL-A6e, Q56: with ALL, every LEVEL trigger must be on; with ANY, one is enough. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_all_level_triggers_must_be_on_any_needs_one(GameTestHelper h) {
        UUID owner = UUID.randomUUID();
        RelocationCoreBlockEntity be = machine(h, owner, true);
        h.setBlock(TRIGGER2, ModBlocks.RELOCATION_TRIGGER.get());
        RelocationRuns.ONLINE_FOR_TESTS.add(owner);
        be.levelMode = true;
        be.triggerLevel = 1;
        be.allTriggers = true;
        h.startSequence()
                .thenWaitUntil(() -> waitCounted(h, 11))
                .thenExecute(() -> power(h, TRIGGER, true))
                .thenIdle(40)
                .thenExecute(() -> {
                    check(run(h).state() == RelocationRun.State.IDLE, "ALL: one of two on starts nothing: " + run(h).state());
                    power(h, TRIGGER2, true);
                })
                .thenWaitUntil(() -> check(run(h).state() == RelocationRun.State.CHARGING, "ALL: both on start it: " + run(h).state() + " " + run(h).last()))
                .thenExecute(() -> {
                    RelocationRuns.cancel(h.getLevel(), h.absolutePos(CORE));
                    power(h, TRIGGER, false);
                    power(h, TRIGGER2, false);
                })
                .thenIdle(5)
                .thenExecute(() -> {
                    be.allTriggers = false;
                    power(h, TRIGGER2, true);
                })
                .thenWaitUntil(() -> check(run(h).state() == RelocationRun.State.CHARGING, "ANY: one on starts it: " + run(h).state() + " " + run(h).last()))
                .thenExecute(() -> {
                    RelocationRuns.cancel(h.getLevel(), h.absolutePos(CORE));
                    power(h, TRIGGER2, false);
                    RelocationRuns.ONLINE_FOR_TESTS.remove(owner);
                    forget(h);
                })
                .thenSucceed();
    }

    /** RL-A6e, Q73: with ALL and PULSE, every trigger must pulse within the same 2 seconds (40 ticks). */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_all_pulse_triggers_must_pulse_within_two_seconds(GameTestHelper h) {
        UUID owner = UUID.randomUUID();
        RelocationCoreBlockEntity be = machine(h, owner, true);
        h.setBlock(TRIGGER2, ModBlocks.RELOCATION_TRIGGER.get());
        RelocationRuns.ONLINE_FOR_TESTS.add(owner);
        be.levelMode = false;
        be.allTriggers = true;
        h.startSequence()
                .thenWaitUntil(() -> waitCounted(h, 11))
                .thenExecute(() -> power(h, TRIGGER, true))
                .thenIdle(50)
                .thenExecute(() -> power(h, TRIGGER2, true))
                .thenIdle(5)
                .thenExecute(() -> {
                    check(run(h).state() == RelocationRun.State.IDLE, "pulses 50 ticks apart start nothing: " + run(h).state());
                    power(h, TRIGGER, false);
                })
                .thenIdle(2)
                .thenExecute(() -> power(h, TRIGGER, true)) // about 7 ticks after the second
                .thenWaitUntil(() -> check(run(h).state() == RelocationRun.State.CHARGING, "pulses within 2 s start it: " + run(h).state() + " " + run(h).last()))
                .thenExecute(() -> {
                    RelocationRuns.cancel(h.getLevel(), h.absolutePos(CORE));
                    power(h, TRIGGER, false);
                    power(h, TRIGGER2, false);
                    RelocationRuns.ONLINE_FOR_TESTS.remove(owner);
                    forget(h);
                })
                .thenSucceed();
    }

    /** RL-A6e, RL-9: a trigger on a core with no beacon chosen refuses with NO_TARGET and pays nothing. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_a_trigger_with_no_beacon_chosen_refuses(GameTestHelper h) {
        UUID owner = UUID.randomUUID();
        RelocationCoreBlockEntity be = machine(h, owner, true);
        be.target = null;
        RelocationRuns.ONLINE_FOR_TESTS.add(owner);
        h.startSequence()
                .thenWaitUntil(() -> ready(h))
                .thenExecute(() -> power(h, TRIGGER, true))
                .thenWaitUntil(() -> check(run(h).last() != null, "the trigger tried"))
                .thenExecute(() -> {
                    check(run(h).state() == RelocationRun.State.IDLE && run(h).last().why() == RelocationRun.Why.NO_TARGET, "no beacon chosen: " + run(h).last());
                    check(cell(h).getEnergyStored() == 1_000_000, "nothing paid");
                    power(h, TRIGGER, false);
                    RelocationRuns.ONLINE_FOR_TESTS.remove(owner);
                    forget(h);
                })
                .thenSucceed();
    }

    /**
     * RL-A6e, RL-16 S10: a trigger counts players really online, through the same rule as the screen: a stranger online starts
     * nothing, an admin online does (own batch: mock players put in the server's player list, the admin lookup swapped).
     */
    @GameTest(template = EMPTY, batch = "relocation_player_list", timeoutTicks = 1500)
    public static void relocation_a_trigger_starts_while_an_operator_is_really_online(GameTestHelper h) {
        RelocationTestTeams.clearLeftoverTotems(h, true); // alone in its batch: any totem here is an earlier batch's
        machine(h, UUID.randomUUID(), true);
        var stranger = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        var admin = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        var online = RelocationTestTeams.online(h.getLevel().getServer());
        var realAdmins = com.mrgregles.bsp_core.admin.Admins.adminSource;
        Runnable tidy = () -> {
            online.remove(stranger);
            online.remove(admin);
            com.mrgregles.bsp_core.admin.Admins.adminSource = realAdmins;
        };
        h.startSequence()
                .thenWaitUntil(() -> ready(h))
                .thenExecute(() -> {
                    online.add(stranger);
                    power(h, TRIGGER, true);
                })
                .thenIdle(40)
                .thenExecute(() -> {
                    if (run(h).state() != RelocationRun.State.IDLE) {
                        tidy.run();
                        throw new GameTestAssertException("a stranger online starts nothing: " + run(h).state());
                    }
                    power(h, TRIGGER, false);
                    online.add(admin);
                    com.mrgregles.bsp_core.admin.Admins.adminSource = p -> p == admin;
                })
                .thenIdle(2)
                .thenExecute(() -> power(h, TRIGGER, true))
                .thenWaitUntil(() -> {
                    if (run(h).state() != RelocationRun.State.CHARGING) {
                        String why = "with an admin online it starts: " + run(h).state() + " " + run(h).last();
                        if (run(h).last() != null && run(h).last().why() == RelocationRun.Why.LANDING) {
                            // the landing refused it: it will not start; the two players leave the list now, so no later test finds
                            // them online
                            tidy.run();
                            why += landingProblems(h);
                        }
                        throw new GameTestAssertException(why);
                    }
                })
                .thenExecute(() -> {
                    tidy.run();
                    RelocationRuns.cancel(h.getLevel(), h.absolutePos(CORE));
                    power(h, TRIGGER, false);
                    forget(h);
                })
                .thenSucceed();
    }

    /** RL-A6e, Q36, Q38, Q74: a mirrored layout cuts 15% after the coils; the longest and shortest charge settings apply. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 20)
    public static void relocation_charge_time_mirror_longest_and_shortest(GameTestHelper h) {
        check(Math.abs(Costs.chargeSeconds(60_000, 0, true) - 90 * .85) < 1e-6, "mirrored: 90 s less 15%: " + Costs.chargeSeconds(60_000, 0, true));
        check(Math.abs(Costs.chargeSeconds(60_000, 2, true) - 90 * .81 * .85) < 1e-6, "two coils, then the mirror: " + Costs.chargeSeconds(60_000, 2, true));
        double max = com.mrgregles.bsp_core.BSPConfig.RELOCATION_CHARGE_MAX.get(), floor = com.mrgregles.bsp_core.BSPConfig.RELOCATION_CHARGE_FLOOR.get();
        try {
            com.mrgregles.bsp_core.BSPConfig.RELOCATION_CHARGE_MAX.set(40.0);
            check(Costs.chargeSeconds(60_000, 0, false) == 40, "a longest charge of 40 s: " + Costs.chargeSeconds(60_000, 0, false));
            com.mrgregles.bsp_core.BSPConfig.RELOCATION_CHARGE_MAX.set(max);
            com.mrgregles.bsp_core.BSPConfig.RELOCATION_CHARGE_FLOOR.set(100.0);
            check(Costs.chargeSeconds(1_000, 0, false) == 100, "a shortest charge of 100 s: " + Costs.chargeSeconds(1_000, 0, false));
        } finally {
            com.mrgregles.bsp_core.BSPConfig.RELOCATION_CHARGE_MAX.set(max);
            com.mrgregles.bsp_core.BSPConfig.RELOCATION_CHARGE_FLOOR.set(floor);
        }
        h.succeed();
    }

    /** RL-A6e, RL-9: the charge lasts ceil(seconds x 20) ticks, worked out with the machine's own Warp Coils. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_the_charge_lasts_the_worked_out_time_with_its_coils(GameTestHelper h) {
        RelocationCoreBlockEntity be = machine(h, UUID.randomUUID(), true);
        h.setBlock(new BlockPos(2, 4, 2), ModBlocks.WARP_COIL.get()); // on top of the core
        int expected = (int) Math.ceil(Costs.chargeSeconds(11, 1, false) * 20);
        h.startSequence()
                .thenWaitUntil(() -> waitCounted(h, 11))
                .thenWaitUntil(() -> {
                    var s = CoreStructures.get(h.getLevel(), h.absolutePos(CORE));
                    check(s != null && s.coils(h.getLevel()) == 1 && !s.mirrored(h.getLevel()), "one coil joined, not mirrored");
                })
                .thenExecute(() -> begins(h, RelocationRuns.start(h.getLevel(), h.absolutePos(CORE), null, target(h))))
                .thenWaitUntil(() -> check(run(h).state() == RelocationRun.State.CHARGING, "charging: " + run(h).state() + " " + run(h).last()))
                .thenExecute(() -> {
                    check(expected == 541, "11 blocks, one coil: 27.01 s, 541 ticks: " + expected);
                    check(be.screenTotal == expected, "the charge lasts " + expected + " ticks: " + be.screenTotal);
                    check(run(h).ticksLeft() <= expected && run(h).ticksLeft() >= expected - 2, "and counts down from there: " + run(h).ticksLeft());
                    RelocationRuns.cancel(h.getLevel(), h.absolutePos(CORE));
                    forget(h);
                })
                .thenSucceed();
    }

    /**
     * RL-A6e, Q55: ten seconds before the jump everyone within 64 blocks of the region or the landing is warned in chat, a player far
     * off is not (own batch: mock players in the player list; the charge is cut to 11 s for the test).
     */
    @GameTest(template = EMPTY, batch = "relocation_warning", timeoutTicks = 1500)
    public static void relocation_the_ten_second_warning_reaches_everyone_near(GameTestHelper h) {
        RelocationTestTeams.clearLeftoverTotems(h, true); // alone in its batch: any totem here is an earlier batch's
        machine(h, UUID.randomUUID(), true);
        var near = RelocationTestTeams.wired(h);
        var far = RelocationTestTeams.wired(h);
        near.player().setPos(net.minecraft.world.phys.Vec3.atCenterOf(h.absolutePos(new BlockPos(2, 2, 6))));
        far.player().setPos(net.minecraft.world.phys.Vec3.atCenterOf(h.absolutePos(new BlockPos(2, 2, 200))));
        var online = RelocationTestTeams.online(h.getLevel().getServer());
        String key = "message.bsp_core.relocation.ten_seconds";
        boolean[] warned = new boolean[2];
        double[] old = new double[3];
        Runnable restore = () -> {
            com.mrgregles.bsp_core.BSPConfig.RELOCATION_CHARGE_BASE.set(old[0]);
            com.mrgregles.bsp_core.BSPConfig.RELOCATION_CHARGE_PER_THOUSAND.set(old[1]);
            com.mrgregles.bsp_core.BSPConfig.RELOCATION_CHARGE_FLOOR.set(old[2]);
        };
        h.startSequence()
                .thenWaitUntil(() -> ready(h))
                .thenExecute(() -> {
                    old[0] = com.mrgregles.bsp_core.BSPConfig.RELOCATION_CHARGE_BASE.get();
                    old[1] = com.mrgregles.bsp_core.BSPConfig.RELOCATION_CHARGE_PER_THOUSAND.get();
                    old[2] = com.mrgregles.bsp_core.BSPConfig.RELOCATION_CHARGE_FLOOR.get();
                    com.mrgregles.bsp_core.BSPConfig.RELOCATION_CHARGE_BASE.set(0.0);
                    com.mrgregles.bsp_core.BSPConfig.RELOCATION_CHARGE_PER_THOUSAND.set(0.0);
                    com.mrgregles.bsp_core.BSPConfig.RELOCATION_CHARGE_FLOOR.set(11.0);
                    if (RelocationRuns.start(h.getLevel(), h.absolutePos(CORE), null, target(h)) != null) {
                        restore.run();
                        throw new GameTestAssertException("the start was refused: " + run(h).last());
                    }
                })
                .thenWaitUntil(() -> {
                    // the charge's length is worked out as it starts charging: the short settings stay until then
                    if (run(h).state() == RelocationRun.State.CHECKING) {
                        throw new GameTestAssertException("still checking");
                    }
                    restore.run();
                    check(run(h).state() == RelocationRun.State.CHARGING, "charging: " + run(h).state() + " " + run(h).last());
                    near.sent();
                    far.sent();
                    online.add(near.player());
                    online.add(far.player());
                })
                .thenWaitUntil(() -> {
                    warned[0] |= near.sent().stream().anyMatch(x -> RelocationTestTeams.says(x, key));
                    warned[1] |= far.sent().stream().anyMatch(x -> RelocationTestTeams.says(x, key));
                    if (run(h).state() != RelocationRun.State.CHARGING && !warned[0]) {
                        online.remove(near.player());
                        online.remove(far.player());
                        throw new GameTestAssertException("the charge ended before the warning: " + run(h).state() + " " + run(h).last());
                    }
                    check(warned[0], "waiting for the warning: " + run(h).ticksLeft() + " ticks left");
                })
                .thenExecute(() -> {
                    online.remove(near.player());
                    online.remove(far.player());
                    check(!warned[1], "a player 200 blocks off is not warned");
                    RelocationRuns.cancel(h.getLevel(), h.absolutePos(CORE));
                    forget(h);
                })
                .thenSucceed();
    }

    // ---- RL-A6f: damage in a real run, a far part paying double, a charge to another world

    /**
     * RL-A6f, Q31: pylons lost in a real charge break Costs.damage(counted, progress) blocks of the region (75 counted blocks). Own batch: a
     * new test in relocation_run moves every test there, and a landing check counts what tests beside it leave near its landing.
     */
    @GameTest(template = EMPTY, batch = "relocation_damage_run", timeoutTicks = 900)
    public static void relocation_a_pylon_lost_late_in_a_real_charge_breaks_the_worked_out_number(GameTestHelper h) {
        RelocationTestTeams.clearLeftoverTotems(h, true); // alone in its batch: any totem here is an earlier batch's
        RelocationCoreBlockEntity be = machine(h, UUID.randomUUID(), true);
        be.setRegion(new Region(Shape.BOX, 5, 3, 5, 0, 1, 0)); // x and z 0 to 4, y 2 to 4: 75 cells
        for (BlockPos p : BlockPos.betweenClosed(new BlockPos(0, 2, 0), new BlockPos(4, 4, 4))) {
            if (h.getBlockState(p).isAir()) {
                h.setBlock(p, Blocks.STONE);
            }
        }
        h.startSequence()
                .thenWaitUntil(() -> waitCounted(h, 75))
                .thenExecute(() -> begins(h, RelocationRuns.start(h.getLevel(), h.absolutePos(CORE), null, target(h))))
                .thenWaitUntil(() -> check(run(h).state() == RelocationRun.State.CHARGING && run(h).progress() >= .6,
                        "charging past 60%: " + run(h).state() + " " + run(h).progress() + " " + run(h).last() + " " + landingProblems(h)))
                .thenExecute(() -> h.setBlock(new BlockPos(3, 2, 3), Blocks.AIR)) // a pylon goes: 3 of 4 needed
                .thenWaitUntil(() -> check(run(h).state() == RelocationRun.State.IDLE && run(h).last() != null, "the charge ends: " + run(h).state()))
                .thenExecute(() -> {
                    check(run(h).last().why() == RelocationRun.Why.PYLONS, "for the pylons: " + run(h).last());
                    int want = Costs.damage(75, run(h).progress(), 0, false);
                    check(want >= 1, "past 60% of 75 blocks at 3%: at least one block: " + want + " at " + run(h).progress());
                    check(run(h).broken().size() == want, want + " blocks broken at " + run(h).progress() + ": " + run(h).broken().size());
                    for (BlockPos p : run(h).broken()) {
                        check(h.getLevel().getBlockState(p).isAir(), "a broken block is gone: " + p);
                    }
                    h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                            new net.minecraft.world.phys.AABB(h.absolutePos(BlockPos.ZERO), h.absolutePos(new BlockPos(6, 7, 6)))).forEach(net.minecraft.world.entity.Entity::discard);
                    forget(h);
                })
                .thenSucceed();
    }

    /**
     * RL-A6f, RL-6, RL-9: a far cell's FE counts half, so a charge takes twice the cost out of it (own batch: farConduit set to 2 for the
     * test). The near cell stands empty; the far one is reached through three conduits over the core.
     */
    @GameTest(template = EMPTY, batch = "relocation_far_pay", timeoutTicks = 1500)
    public static void relocation_a_far_cell_pays_double(GameTestHelper h) {
        RelocationTestTeams.clearLeftoverTotems(h, true); // alone in its batch: any totem here is an earlier batch's
        machine(h, UUID.randomUUID(), false);
        res(h).fill(10_000);
        for (BlockPos p : new BlockPos[]{new BlockPos(2, 4, 2), new BlockPos(1, 4, 2), new BlockPos(1, 4, 1)}) {
            h.setBlock(p, ModBlocks.RELOCATION_CONDUIT.get());
        }
        BlockPos far = new BlockPos(1, 3, 1); // under the third conduit, above a pylon
        h.setBlock(far, ModBlocks.RELOCATION_ENERGY_CELL.get());
        ((EnergyCellBlockEntity) h.getBlockEntity(far)).receiveEnergy(1_000_000, false);
        int was = com.mrgregles.bsp_core.BSPConfig.RELOCATION_FAR_CONDUIT.get();
        com.mrgregles.bsp_core.BSPConfig.RELOCATION_FAR_CONDUIT.set(2);
        h.startSequence()
                .thenWaitUntil(() -> {
                    waitCounted(h, 14);
                    var s = CoreStructures.get(h.getLevel(), h.absolutePos(CORE));
                    check(s.weight(h.absolutePos(far)) == .5 && s.weight(h.absolutePos(CELL)) == 1, "the far cell counts half, the near one whole");
                })
                .thenExecute(() -> begins(h, RelocationRuns.start(h.getLevel(), h.absolutePos(CORE), null, target(h))))
                .thenWaitUntil(() -> check(run(h).state() == RelocationRun.State.CHARGING, "charging: " + run(h).state() + " " + run(h).last()))
                .thenExecute(() -> {
                    com.mrgregles.bsp_core.BSPConfig.RELOCATION_FAR_CONDUIT.set(was);
                    int left = ((EnergyCellBlockEntity) h.getBlockEntity(far)).getEnergyStored();
                    check(run(h).paidEnergy() == 14_000, "14 blocks cost 14,000 FE: " + run(h).paidEnergy());
                    check(left == 1_000_000 - 28_000, "the far cell gave up 28,000 FE for them: " + (1_000_000 - left));
                    check(((RelocationCoreBlockEntity) h.getBlockEntity(CORE)).paidFE == 28_000, "RL-A9g: a restart would give back what left the cells");
                    RelocationRuns.cancel(h.getLevel(), h.absolutePos(CORE));
                    int all = cell(h).getEnergyStored() + ((EnergyCellBlockEntity) h.getBlockEntity(far)).getEnergyStored();
                    check(all == 1_000_000 - 14_000, "RL-A9g: a cancel gives back half of what left the cells: " + all);
                    forget(h);
                })
                .thenSucceed();
    }

    /**
     * RL-A6f, Q41, Q70, RL-9b: a real charge to a beacon in the Nether: the landing is checked there, energy and plasma cost double, the
     * landing's chunks are held in the Nether while charging, and the base lands there (own batch: it makes land in the Nether).
     */
    @GameTest(template = EMPTY, batch = "relocation_other_world", timeoutTicks = 1500)
    public static void relocation_a_charge_to_the_nether_costs_double_and_lands_there(GameTestHelper h) {
        RelocationTestTeams.clearLeftoverTotems(h, true); // alone in its batch: any totem here is an earlier batch's
        UUID owner = UUID.randomUUID();
        RelocationCoreBlockEntity be = machine(h, owner, true);
        net.minecraft.server.level.ServerLevel nether = h.getLevel().getServer().getLevel(net.minecraft.world.level.Level.NETHER);
        check(nether != null, "the Nether is there");
        BlockPos c = h.absolutePos(CORE);
        BlockPos b = new BlockPos(Math.floorDiv(c.getX(), 8), 200, Math.floorDiv(c.getZ(), 8)); // above the Nether's roof, within range
        net.minecraft.world.level.ChunkPos cb = new net.minecraft.world.level.ChunkPos(b);
        for (int x = cb.x - 2; x <= cb.x + 2; x++) {
            for (int z = cb.z - 2; z <= cb.z + 2; z++) {
                nether.getChunk(x, z); // made land: the landing, the block round it and the ring a hold loads
            }
        }
        for (BlockPos p : BlockPos.betweenClosed(b.offset(-1, 0, -1), b.offset(1, 2, 1))) {
            nether.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
        nether.setBlock(b, ModBlocks.LANDING_BEACON.get().defaultBlockState(), 3);
        ((LandingBeaconBlockEntity) nether.getBlockEntity(b)).set("Nether Camp", owner);
        GlobalPos to = GlobalPos.of(nether.dimension(), b);
        BeaconLedger.get(h.getLevel().getServer()).put(nether.dimension(), b, "Nether Camp", owner);
        be.target = to;
        Runnable tidy = () -> {
            for (BlockPos p : BlockPos.betweenClosed(b.offset(-1, 0, -1), b.offset(1, 2, 1))) {
                nether.setBlock(p, Blocks.AIR.defaultBlockState(), 2 | 16);
            }
            BeaconLedger.get(h.getLevel().getServer()).remove(nether.dimension(), b);
            forget(h);
        };
        h.startSequence()
                .thenWaitUntil(() -> ready(h))
                .thenExecute(() -> begins(h, RelocationRuns.start(h.getLevel(), c, null, to)))
                .thenWaitUntil(() -> {
                    if (run(h).state() == RelocationRun.State.IDLE && run(h).last() != null) {
                        var lc = com.mrgregles.bsp_core.relocation.landing.LandingChecks.get(h.getLevel(), c);
                        tidy.run();
                        throw new GameTestAssertException("refused: " + run(h).last() + " " + (lc == null ? "" : lc.problems()));
                    }
                    check(run(h).state() == RelocationRun.State.CHARGING, "charging: " + run(h).state());
                })
                .thenExecute(() -> {
                    check(cell(h).getEnergyStored() == 1_000_000 - 20_000 && res(h).stored() == 10_000 - 200,
                            "10 blocks to another world cost 20,000 FE and 200 mB: " + cell(h).getEnergyStored() + ", " + res(h).stored());
                    check(relocationTicket(nether, cb), "the charge holds the landing's chunk in the Nether");
                    run(h).fastForward();
                })
                .thenWaitUntil(() -> check(nether.getBlockState(b).getBlock() instanceof RelocationCoreBlock && run(h).state() == RelocationRun.State.IDLE,
                        "the base lands in the Nether: " + run(h).state() + " " + run(h).last() + " " + landingProblems(h)))
                .thenExecute(() -> {
                    try {
                        check(h.getLevel().getBlockState(c).isAir(), "the old place is empty");
                        check(nether.getBlockEntity(b.north()) instanceof EnergyCellBlockEntity e && e.getEnergyStored() == 980_000, "the cell went with it");
                        check(!relocationTicket(nether, cb), "and the Nether's chunk is let go");
                    } finally {
                        tidy.run();
                    }
                })
                .thenSucceed();
    }

    private static com.mrgregles.bsp_core.relocation.Box regionBox(GameTestHelper h) {
        return new com.mrgregles.bsp_core.relocation.Box(h.getLevel().dimension(), h.absolutePos(new BlockPos(1, 2, 1)), h.absolutePos(new BlockPos(3, 4, 3)));
    }

    /** RL-A9g: the cooldown is the team's: a teammate's core waits as long, a stranger's does not. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_a_teammates_core_waits_out_the_teams_cooldown(GameTestHelper h) {
        var owner = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        var mate = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        var stranger = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        var server = h.getLevel().getServer();
        RelocationCoreBlockEntity be = machine(h, owner.getUUID(), true);
        h.startSequence()
                .thenWaitUntil(() -> ready(h))
                .thenExecute(() -> {
                    RelocationTestTeams.team(h, owner, mate);
                    try {
                        long until = h.getLevel().getGameTime() + 2000;
                        com.mrgregles.bsp_core.relocation.run.RelocationOwners.startCooldown(server, be, until, null);
                        be.cooldownUntil = 0; // as a new core placed by the mate
                        be.setOwner(mate.getUUID());
                        RelocationRun.Reason r = RelocationRuns.start(h.getLevel(), h.absolutePos(CORE), null, target(h));
                        check(r != null && r.why() == RelocationRun.Why.COOLDOWN && r.value() == 100, "a teammate's core waits too: " + r);
                        be.setOwner(stranger.getUUID());
                        check(com.mrgregles.bsp_core.relocation.run.RelocationOwners.cooldownUntil(server, be) == 0, "a stranger's core does not");
                    } finally {
                        RelocationTestTeams.disband(owner);
                    }
                    forget(h);
                })
                .thenSucceed();
    }

    /** RL-A9g: what a jump landed waits out the cooldown, whoever's core reaches into it; a region clear of it does not; kept over a restart. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 60)
    public static void relocation_a_landed_base_cools_down_whoevers_core_it_is(GameTestHelper h) {
        var server = h.getLevel().getServer();
        RelocationCoreBlockEntity be = machine(h, UUID.randomUUID(), true);
        long until = h.getLevel().getGameTime() + 2000;
        BlockPos corner = h.absolutePos(new BlockPos(3, 4, 3));
        com.mrgregles.bsp_core.relocation.run.RelocationOwners.startCooldown(server, be, until,
                new com.mrgregles.bsp_core.relocation.Box(h.getLevel().dimension(), corner, corner.offset(3, 3, 3)));
        be.cooldownUntil = 0;
        be.setOwner(UUID.randomUUID());
        check(com.mrgregles.bsp_core.relocation.run.RelocationOwners.cooldownUntil(server, be) == until, "a region reaching into the landing waits");
        net.minecraft.nbt.CompoundTag saved = com.mrgregles.bsp_core.relocation.run.RelocationOwners.get(server).save(new net.minecraft.nbt.CompoundTag());
        check(com.mrgregles.bsp_core.relocation.run.RelocationOwners.load(saved).save(new net.minecraft.nbt.CompoundTag()).getList("Landed", 10).equals(saved.getList("Landed", 10))
                && !saved.getList("Landed", 10).isEmpty(), "the landings are saved and read back");
        be.setRegion(new Region(Shape.BOX, 1, 3, 1, 0, 1, 0));
        check(com.mrgregles.bsp_core.relocation.run.RelocationOwners.cooldownUntil(server, be) == 0, "a region clear of it does not");
        com.mrgregles.bsp_core.relocation.run.RelocationOwners.forgetLandingsForTest(server, regionBox(h));
        forget(h);
        h.succeed();
    }

    /** RL-A9g: a start from the screen reads the region and the landing, so a second one within a second waits, a cancel between or not. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_starting_and_cancelling_over_and_over_is_held_to_one_a_second(GameTestHelper h) {
        var owner = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        RelocationCoreBlockEntity be = machine(h, owner.getUUID(), true);
        owner.setPos(net.minecraft.world.phys.Vec3.atCenterOf(h.absolutePos(new BlockPos(2, 2, 5))));
        BlockPos c = h.absolutePos(CORE);
        var start = com.mrgregles.bsp_core.relocation.screen.CoreActions.Action.START;
        var cancel = com.mrgregles.bsp_core.relocation.screen.CoreActions.Action.CANCEL;
        h.startSequence()
                .thenWaitUntil(() -> ready(h))
                .thenExecute(() -> {
                    check(be.target != null, "a target is set");
                    var first = com.mrgregles.bsp_core.relocation.screen.CoreActions.apply(owner, c, start, 0, 0);
                    check(first == null && run(h).state() == RelocationRun.State.CHECKING, "the first start checks: " + first);
                    com.mrgregles.bsp_core.relocation.screen.CoreActions.apply(owner, c, cancel, 0, 0);
                    check(run(h).state() == RelocationRun.State.IDLE, "a cancel is never held up");
                    var again = com.mrgregles.bsp_core.relocation.screen.CoreActions.apply(owner, c, start, 0, 0);
                    check(again != null && again.why() == RelocationRun.Why.BUSY && run(h).state() == RelocationRun.State.IDLE, "the second within a second waits: " + again);
                })
                .thenIdle(21)
                .thenExecute(() -> {
                    var later = com.mrgregles.bsp_core.relocation.screen.CoreActions.apply(owner, c, start, 0, 0);
                    check(later == null, "a second later it starts: " + later);
                    com.mrgregles.bsp_core.relocation.screen.CoreActions.apply(owner, c, cancel, 0, 0);
                    forget(h);
                })
                .thenSucceed();
    }

    /** RL-A9g: a LEVEL trigger's signal already on when the server starts fires nothing; turning off and on again does (own batch: the signals' memory is emptied). */
    @GameTest(template = EMPTY, batch = "relocation_level_restart", timeoutTicks = 1500)
    public static void relocation_a_level_left_on_fires_nothing_after_a_restart(GameTestHelper h) {
        UUID owner = UUID.randomUUID();
        RelocationTestTeams.clearLeftoverTotems(h, true); // alone in its batch: any totem here is an earlier batch's
        RelocationCoreBlockEntity be = machine(h, owner, true);
        be.levelMode = true;
        be.triggerLevel = 15;
        h.setBlock(TRIGGER.east(), Blocks.REDSTONE_BLOCK);
        h.startSequence()
                .thenWaitUntil(() -> ready(h))
                .thenExecute(() -> {
                    RelocationRuns.forgetSignalsForTest();
                    RelocationRuns.ONLINE_FOR_TESTS.add(owner);
                })
                .thenIdle(30)
                .thenExecute(() -> check(run(h).state() == RelocationRun.State.IDLE && run(h).last() == null, "the level left on starts nothing: " + run(h).state() + " " + run(h).last()))
                .thenExecute(() -> h.setBlock(TRIGGER.east(), Blocks.AIR))
                .thenIdle(5)
                .thenExecute(() -> h.setBlock(TRIGGER.east(), Blocks.REDSTONE_BLOCK))
                .thenWaitUntil(() -> check(run(h).state() == RelocationRun.State.CHARGING, "turned off and on it starts: " + run(h).state() + " " + run(h).last()
                        + " " + com.mrgregles.bsp_core.relocation.region.RegionCheck.check(h.getLevel(), h.absolutePos(CORE))))
                .thenExecute(() -> {
                    RelocationRuns.cancel(h.getLevel(), h.absolutePos(CORE));
                    h.setBlock(TRIGGER.east(), Blocks.AIR);
                    RelocationRuns.ONLINE_FOR_TESTS.remove(owner);
                    forget(h);
                })
                .thenSucceed();
    }

    /** RL-A9g: a core charging inside a place another move takes stops as on a cancel: half back, before it goes. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_a_charging_core_carried_off_gets_half_back(GameTestHelper h) {
        machine(h, UUID.randomUUID(), true);
        net.minecraft.core.Vec3i off = new net.minecraft.core.Vec3i(0, 0, 10);
        com.mrgregles.bsp_core.relocation.BlockMover[] m = new com.mrgregles.bsp_core.relocation.BlockMover[1];
        h.startSequence()
                .thenWaitUntil(() -> ready(h))
                .thenExecute(() -> begins(h, RelocationRuns.start(h.getLevel(), h.absolutePos(CORE), null, target(h))))
                .thenWaitUntil(() -> check(run(h).state() == RelocationRun.State.CHARGING, "charging: " + run(h).state() + " " + run(h).last()))
                .thenExecute(() -> m[0] = com.mrgregles.bsp_core.relocation.BlockMover.start(h.getLevel(), regionBox(h), off, 8192, "gametest", null))
                .thenWaitUntil(() -> check(m[0] != null && m[0].phase() == com.mrgregles.bsp_core.relocation.BlockMover.Phase.DONE, "the move is done"))
                .thenIdle(30) // the landed machine is walked: a payment still due would be given back now
                .thenExecute(() -> {
                    int fe = h.getBlockEntity(CELL.offset(off)) instanceof EnergyCellBlockEntity c ? c.getEnergyStored() : -1;
                    check(fe == 995_000, "half of the 10,000 FE came back, no more: " + fe);
                    int mb = h.getBlockEntity(RES.offset(off)) instanceof PlasmaReservoirBlockEntity r ? r.stored() : -1;
                    check(mb == 9_950, "and half of the 100 mB: " + mb);
                    forget(h);
                })
                .thenSucceed();
    }

    /** Owner, 2026-12-23 (Q-B): another player's totem beside the region does not hold it, however near; one inside does. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 100)
    public static void relocation_another_players_totem_beside_the_region_is_no_problem(GameTestHelper h) {
        machine(h, UUID.randomUUID(), true);
        var ledger = com.mrgregles.bsp_core.data.TotemLedger.get(h.getLevel().getServer());
        h.startSequence()
                .thenWaitUntil(() -> ready(h))
                .thenExecute(() -> {
                    long[] n = new long[3];
                    n[0] = foreignTotems(h);
                    BlockPos[] at = {new BlockPos(1, 2, 4), new BlockPos(1, 2, 3)}; // one block past the region (z 1 to 3), and in it
                    for (int i = 0; i < at.length; i++) {
                        GlobalPos spot = GlobalPos.of(h.getLevel().dimension(), h.absolutePos(at[i]));
                        ledger.recordPlaced(UUID.randomUUID(), spot);
                        n[i + 1] = foreignTotems(h);
                        ledger.recordRemoved(spot);
                    }
                    check(n[0] == 0 && n[1] == 0 && n[2] == 1, "none, beside, inside: " + java.util.Arrays.toString(n));
                    forget(h);
                })
                .thenSucceed();
    }

    /** Owner, 2026-12-24: only a placed totem refuses; one another player carries, in hand or inventory, does not, and the charge starts. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_a_totem_a_player_carries_refuses_nothing(GameTestHelper h) {
        machine(h, UUID.randomUUID(), true);
        var stranger = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        var inRegion = net.minecraft.world.phys.Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(1, 3, 1)));
        for (int slot : new int[]{stranger.getInventory().selected, 20}) {
            var totem = new net.minecraft.world.item.ItemStack(com.mrgregles.bsp_core.registry.ModItems.SHATTER_TOTEM.get());
            new com.mrgregles.bsp_core.totem.TotemOwner(stranger.getUUID(), "Stranger").applyTo(totem);
            stranger.getInventory().setItem(slot, totem);
        }
        stranger.setPos(inRegion);
        h.startSequence()
                .thenWaitUntil(() -> ready(h))
                .thenExecute(() -> {
                    check(stranger.getMainHandItem().is(com.mrgregles.bsp_core.registry.ModItems.SHATTER_TOTEM.get()), "the totem is in hand");
                    check(foreignTotems(h) == 0, "carried totems are not counted: " + foreignTotems(h));
                    begins(h, RelocationRuns.start(h.getLevel(), h.absolutePos(CORE), null, target(h)));
                })
                .thenWaitUntil(() -> check(run(h).state() == RelocationRun.State.CHARGING, "charging: " + run(h).state() + " " + run(h).last()))
                .thenExecute(() -> {
                    RelocationRuns.cancel(h.getLevel(), h.absolutePos(CORE));
                    stranger.getInventory().clearContent();
                    forget(h);
                })
                .thenSucceed();
    }

    /** Owner, 2026-12-23: a core with no owner is not taken while it charges. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_a_charging_core_with_no_owner_is_not_taken(GameTestHelper h) {
        RelocationCoreBlockEntity be = machine(h, UUID.randomUUID(), true);
        var player = RelocationTestTeams.wired(h);
        BlockPos c = h.absolutePos(CORE);
        var hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(c), Direction.SOUTH, c, false);
        h.startSequence()
                .thenWaitUntil(() -> ready(h))
                .thenExecute(() -> begins(h, RelocationRuns.start(h.getLevel(), c, null, target(h))))
                .thenWaitUntil(() -> check(run(h).state() == RelocationRun.State.CHARGING, "charging: " + run(h).state() + " " + run(h).last()))
                .thenExecute(() -> {
                    be.setOwner(null);
                    player.player().setPos(net.minecraft.world.phys.Vec3.atCenterOf(c.north(2)));
                    player.sent();
                    h.getLevel().getBlockState(c).use(h.getLevel(), player.player(), net.minecraft.world.InteractionHand.MAIN_HAND, hit);
                    var told = player.sent();
                    check(be.owner() == null, "not taken: " + be.owner());
                    check(told.stream().anyMatch(x -> RelocationTestTeams.says(x, "message.bsp_core.relocation.take_busy")), "told it is at work: " + told);
                    RelocationRuns.cancel(h.getLevel(), c);
                    forget(h);
                })
                .thenSucceed();
    }

    private static long foreignTotems(GameTestHelper h) {
        return com.mrgregles.bsp_core.relocation.region.RegionCheck.check(h.getLevel(), h.absolutePos(CORE)).stream()
                .filter(x -> x.kind() == com.mrgregles.bsp_core.relocation.region.RegionCheck.Kind.FOREIGN_TOTEM)
                .mapToLong(com.mrgregles.bsp_core.relocation.region.RegionCheck.Problem::value).sum();
    }

    /** RL-A9g, Q-C: a zone that lets nothing teleport out holds a base whose region reaches into it; one beside the region, or with another rule, does not. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 60)
    public static void relocation_a_zone_keeping_teleports_in_holds_the_base(GameTestHelper h) {
        machine(h, UUID.randomUUID(), true);
        var zones = com.mrgregles.bsp_core.zone.ZoneLedger.get(h.getLevel().getServer());
        GlobalPos at = GlobalPos.of(h.getLevel().dimension(), h.absolutePos(new BlockPos(5, 2, 2)));
        java.util.function.BooleanSupplier held = () -> com.mrgregles.bsp_core.relocation.region.RegionCheck.check(h.getLevel(), h.absolutePos(CORE)).stream()
                .anyMatch(x -> x.kind() == com.mrgregles.bsp_core.relocation.region.RegionCheck.Kind.NO_LEAVING);
        try {
            zones.put(at, new int[]{0, 0, 0, 2, 0, 0}, java.util.Set.of(com.mrgregles.bsp_core.api.BspZones.TELEPORT_OUT)); // x 3 to 5
            check(held.getAsBoolean(), "the zone covers the region's edge");
            zones.put(at, new int[]{0, 0, 0, 1, 0, 0}, java.util.Set.of(com.mrgregles.bsp_core.api.BspZones.TELEPORT_OUT));
            check(!held.getAsBoolean(), "a zone ending beside the region does not hold it");
            zones.put(at, new int[]{0, 0, 0, 2, 0, 0}, java.util.Set.of(com.mrgregles.bsp_core.api.BspZones.TELEPORT_IN));
            check(!held.getAsBoolean(), "nor one that only keeps teleports out");
        } finally {
            zones.remove(at);
        }
        forget(h);
        h.succeed();
    }

    /** RL-A9h: a jump that falls due while the machine is walked again waits for the walk and goes (own batch: walkPerTick set to 1). */
    @GameTest(template = EMPTY, batch = "relocation_jump_waits", timeoutTicks = 1500)
    public static void relocation_a_jump_waits_for_the_machines_walk(GameTestHelper h) {
        RelocationTestTeams.clearLeftoverTotems(h, true); // alone in its batch: any totem here is an earlier batch's
        machine(h, UUID.randomUUID(), true);
        h.startSequence()
                .thenWaitUntil(() -> ready(h))
                .thenExecute(() -> begins(h, RelocationRuns.start(h.getLevel(), h.absolutePos(CORE), null, target(h))))
                .thenWaitUntil(() -> check(run(h).state() == RelocationRun.State.CHARGING, "charging: " + run(h).state() + " " + run(h).last()))
                .thenExecute(() -> {
                    com.mrgregles.bsp_core.relocation.machine.CoreStructures.walkPerTickForTest = 1;
                    CoreStructures.dirty(h.getLevel(), h.absolutePos(CORE));
                    run(h).fastForward();
                })
                .thenIdle(3)
                .thenExecute(() -> {
                    com.mrgregles.bsp_core.relocation.machine.CoreStructures.walkPerTickForTest = 0;
                    check(CoreStructures.get(h.getLevel(), h.absolutePos(CORE)) == null && run(h).state() == RelocationRun.State.CHARGING, "the jump waits: " + run(h).state() + " " + run(h).last());
                })
                .thenWaitUntil(() -> check(h.getBlockState(BEACON).getBlock() instanceof RelocationCoreBlock && run(h).state() == RelocationRun.State.IDLE, "and goes: " + run(h).last()))
                .thenSucceed();
    }
}
