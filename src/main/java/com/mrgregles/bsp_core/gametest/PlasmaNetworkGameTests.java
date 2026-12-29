package com.mrgregles.bsp_core.gametest;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.plasma.PlasmaInjectorBlock;
import com.mrgregles.bsp_core.plasma.PlasmaInjectorBlockEntity;
import com.mrgregles.bsp_core.plasma.PlasmaValveBlockEntity;
import com.mrgregles.bsp_core.projector.PlasmaCableBlockEntity;
import com.mrgregles.bsp_core.projector.TotemCableBlock.Kind;
import com.mrgregles.bsp_core.registry.ModBlocks;
import com.mrgregles.bsp_core.totem.ShatterTotemBlockEntity;
import com.mrgregles.bsp_core.totem.TotemOwner;
import com.mrgregles.bsp_core.totem.TotemUpgrades;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** GameTests for how a plasma network shares its supply and what its cables, valves and receivers say they carry. */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class PlasmaNetworkGameTests {
    static final String EMPTY = "empty", BATCH = "plasma_network";

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new GameTestAssertException(what);
        }
    }

    static Block cable(Kind kind) {
        return ModBlocks.TOTEM_CABLES.get(kind).get();
    }

    /** An owned totem on an extractor at {@code at}, and an interface on side {@code out} of it. */
    private static final List<BlockPos> TOTEMS = new ArrayList<>();

    /** The totems these tests put down go once all of them ran: a base can't land near one, so a jump tested beside them later would fail. */
    @net.minecraft.gametest.framework.AfterBatch(batch = BATCH)
    public static void takeTotemsAway(net.minecraft.server.level.ServerLevel level) {
        for (BlockPos p : TOTEMS) {
            if (level.getBlockEntity(p) instanceof ShatterTotemBlockEntity totem) {
                totem.setOwner(null); // not sent back to its made-up owner
                level.setBlock(p, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
            }
        }
        BSPCore.LOGGER.info("GameTest: {} totems of the plasma tests taken away", TOTEMS.size());
        TOTEMS.clear();
    }

    /**
     * Barriers round the test space where nothing stands yet: the test world is ordinary ground, and water from a pool beside or above the
     * place cleared for a test runs in and washes its cables away. They stand inside that space, so the next test there clears them.
     */
    private static void keepDry(GameTestHelper h) {
        for (int a = 0; a <= 23; a++) {
            for (int b = 0; b <= 23; b++) {
                dry(h, new BlockPos(a, 9, b));
                if (b >= 1 && b < 9) {
                    dry(h, new BlockPos(a, b, 0));
                    dry(h, new BlockPos(a, b, 23));
                    dry(h, new BlockPos(0, b, a));
                    dry(h, new BlockPos(23, b, a));
                }
            }
        }
    }

    private static void dry(GameTestHelper h, BlockPos p) {
        var there = h.getBlockState(p);
        if (there.isAir() || there.getBlock() instanceof net.minecraft.world.level.block.LiquidBlock) {
            h.setBlock(p, net.minecraft.world.level.block.Blocks.BARRIER);
        }
    }

    static void source(GameTestHelper h, BlockPos at, Direction out, int output, String owner) {
        keepDry(h);
        h.setBlock(at, ModBlocks.PLASMA_EXTRACTOR.get());
        h.setBlock(at.above(), ModBlocks.SHATTER_TOTEM.get());
        ShatterTotemBlockEntity totem = (ShatterTotemBlockEntity) h.getBlockEntity(at.above());
        totem.setOwner(new TotemOwner(UUID.nameUUIDFromBytes(owner.getBytes()), owner));
        TOTEMS.add(h.absolutePos(at.above()));
        totem.setUpgradeLevel(TotemUpgrades.Buff.OUTPUT, output);
        h.setBlock(at.relative(out), ModBlocks.PLASMA_INTERFACE.get());
    }

    /** An injector under the cable at {@code cable}. */
    private static BlockPos under(GameTestHelper h, BlockPos cable) {
        h.setBlock(cable.below(), ModBlocks.PLASMA_INJECTOR.get().defaultBlockState().setValue(PlasmaInjectorBlock.FACING, Direction.DOWN));
        return cable.below();
    }

    private static int rate(GameTestHelper h, BlockPos injector) {
        return h.getBlockEntity(injector) instanceof PlasmaInjectorBlockEntity be ? be.rate() : 0;
    }

    private static int flow(GameTestHelper h, BlockPos cable) {
        return ((PlasmaCableBlockEntity) h.getBlockEntity(cable)).flow();
    }

    private static List<Integer> rates(GameTestHelper h, List<BlockPos> injectors) {
        return injectors.stream().map(p -> rate(h, p)).toList();
    }

    private static void line(GameTestHelper h, Kind kind, BlockPos from, Direction d, int n) {
        for (int i = 0; i < n; i++) {
            h.setBlock(from.relative(d, i), cable(kind));
        }
    }

    /** An interface with nothing to give on the same run (put there to look at the map) must not make the run read as empty, every second or in between. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void plasma_cable_reads_its_flow_beside_an_idle_interface(GameTestHelper h) {
        BlockPos start = new BlockPos(1, 3, 4), first = start.east(2), end = first.east(5);
        source(h, start, Direction.EAST, 0, "flow");
        line(h, Kind.TETRIUM, first, Direction.EAST, 6);
        BlockPos injector = under(h, first.east(2));
        h.setBlock(end.east(), ModBlocks.PLASMA_INTERFACE.get());
        h.setBlock(first.north(), ModBlocks.PLASMA_INTERFACE.get()); // one on each side of the working one in place order
        h.startSequence()
                .thenWaitUntil(() -> check(rate(h, injector) == 100, "the injector gets the totem's 100 mB/t: " + rate(h, injector)))
                .thenIdle(25)
                .thenExecuteFor(45, () -> {
                    for (int i = 0; i <= 2; i++) {
                        check(flow(h, first.east(i)) == 100, "cable " + i + " carries 100 mB/t and says " + flow(h, first.east(i)));
                    }
                    check(flow(h, end) == 0, "past the injector nothing flows: " + flow(h, end));
                })
                .thenSucceed();
    }

    /** Broken off its source, a cable says nothing flows within a few seconds, all along the run. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void plasma_cable_stops_reading_a_flow_when_its_source_goes(GameTestHelper h) {
        BlockPos start = new BlockPos(1, 3, 4), first = start.east(2);
        source(h, start, Direction.EAST, 0, "gone");
        line(h, Kind.TETRIUM, first, Direction.EAST, 6);
        under(h, first.east(5));
        h.startSequence()
                .thenWaitUntil(() -> check(flow(h, first.east(4)) == 100, "it flows"))
                .thenExecute(() -> h.setBlock(start.east(), Blocks.AIR))
                .thenIdle(60)
                .thenExecute(() -> {
                    for (int i = 0; i < 6; i++) {
                        check(flow(h, first.east(i)) == 0, "cable " + i + " has no source and still says " + flow(h, first.east(i)));
                    }
                })
                .thenSucceed();
    }

    /** Two totems on one run: what both send adds up, on the cable and in the machine. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void plasma_from_two_sources_adds_up(GameTestHelper h) {
        BlockPos start = new BlockPos(1, 3, 4), first = start.east(2), other = first.east(6);
        source(h, start, Direction.EAST, 0, "one");
        line(h, Kind.TETRIUM, first, Direction.EAST, 5);
        source(h, other, Direction.WEST, 0, "two");
        BlockPos injector = under(h, first.east(2));
        h.startSequence()
                .thenWaitUntil(() -> check(rate(h, injector) == 200, "100 mB/t from each side is 200: " + rate(h, injector)))
                .thenIdle(25)
                .thenExecuteFor(45, () -> {
                    check(rate(h, injector) == 200, "the machine runs on both: " + rate(h, injector));
                    check(flow(h, first) == 100 && flow(h, first.east(4)) == 100 && flow(h, first.east(2)) == 200,
                            "100 on each side and 200 over the injector: " + flow(h, first) + ", " + flow(h, first.east(4)) + ", " + flow(h, first.east(2)));
                })
                .thenSucceed();
    }

    /** Two sources worth more than the injector can use: it takes what it can use and no more. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void plasma_injector_takes_no_more_than_it_can_use(GameTestHelper h) {
        BlockPos start = new BlockPos(1, 3, 4), first = start.east(2), other = first.east(6);
        source(h, start, Direction.EAST, 3, "one");
        line(h, Kind.ILLYRIUM, first, Direction.EAST, 5);
        source(h, other, Direction.WEST, 3, "two");
        BlockPos injector = under(h, first.east(2));
        int top = com.mrgregles.bsp_core.plasma.PlasmaBoost.topRate();
        int[] had = new int[1];
        h.startSequence()
                .thenWaitUntil(() -> check(rate(h, injector) >= top, "fed in full"))
                .thenIdle(100)
                .thenExecute(() -> {
                    check(rate(h, injector) == top, "it runs at the top of its curve, " + top + ": " + rate(h, injector));
                    had[0] = tank(h, start) + tank(h, other);
                })
                .thenIdle(40)
                .thenExecute(() -> check(tank(h, start) + tank(h, other) >= had[0], "with 1,000 mB/t coming in and " + top + " used, the extractors do not run down: "
                        + had[0] + " to " + (tank(h, start) + tank(h, other))))
                .thenExecute(() -> check(Math.max(tank(h, start), tank(h, other)) == com.mrgregles.bsp_core.plasma.PlasmaExtractorBlockEntity.reserve() + 10_000,
                        "the one that is not needed stays full: " + tank(h, start) + ", " + tank(h, other)))
                .thenSucceed();
    }

    private static int tank(GameTestHelper h, BlockPos extractor) {
        return ((com.mrgregles.bsp_core.plasma.PlasmaExtractorBlockEntity) h.getBlockEntity(extractor)).tank();
    }

    /** One cable that splits to 18 machines, no two at the same distance: every one gets the same. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void plasma_is_shared_evenly_between_18_machines_on_branches(GameTestHelper h) {
        BlockPos start = new BlockPos(1, 4, 7), join = start.east(3);
        source(h, start, Direction.EAST, 5, "tree");
        line(h, Kind.ILLYRIUM, start.east(2), Direction.EAST, 2);
        List<BlockPos> injectors = new ArrayList<>();
        line(h, Kind.ILLYRIUM, join.north(), Direction.NORTH, 3);
        line(h, Kind.ILLYRIUM, join.north(3), Direction.EAST, 10);
        line(h, Kind.ILLYRIUM, join.south(), Direction.SOUTH, 3);
        line(h, Kind.ILLYRIUM, join.south(3), Direction.EAST, 10);
        for (int i = 0; i < 10; i++) {
            injectors.add(under(h, join.north(3).east(i)));
        }
        for (int i = 0; i < 8; i++) {
            injectors.add(under(h, join.south(3).east(i)));
        }
        even(h, injectors, 55);
    }

    /** One strong cable into a ring of weaker cable with 12 machines on one half and 6 on the other: both ways round are used, so all 18 get the same. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void plasma_is_shared_evenly_between_18_machines_on_a_ring(GameTestHelper h) {
        BlockPos start = new BlockPos(1, 4, 7), join = start.east(3);
        source(h, start, Direction.EAST, 5, "ring");
        line(h, Kind.ILLYRIUM, start.east(2), Direction.EAST, 2);
        line(h, Kind.MAGNATITE, join.north(), Direction.NORTH, 3);
        line(h, Kind.MAGNATITE, join.north(3).east(), Direction.EAST, 8);
        line(h, Kind.MAGNATITE, join.south(), Direction.SOUTH, 3);
        line(h, Kind.MAGNATITE, join.south(3).east(), Direction.EAST, 8);
        line(h, Kind.MAGNATITE, join.north(2).east(8), Direction.SOUTH, 5);
        List<BlockPos> injectors = new ArrayList<>();
        for (int i = 1; i <= 3; i++) {
            injectors.add(under(h, join.north(i)));
        }
        for (int i = 1; i <= 8; i++) {
            injectors.add(under(h, join.north(3).east(i)));
        }
        injectors.add(under(h, join.north(2).east(8)));
        for (int i = 1; i <= 3; i++) {
            injectors.add(under(h, join.south(i)));
        }
        for (int i = 1; i <= 3; i++) {
            injectors.add(under(h, join.south(3).east(i)));
        }
        even(h, injectors, 55);
    }

    private static void even(GameTestHelper h, List<BlockPos> injectors, int each) {
        check(injectors.size() == 18, "18 machines");
        h.startSequence()
                .thenWaitUntil(() -> check(rates(h, injectors).stream().allMatch(r -> r > 0), "every machine is fed: " + rates(h, injectors)))
                .thenIdle(45)
                .thenExecute(() -> check(rates(h, injectors).stream().allMatch(r -> r == each), "each of the 18 gets " + each + " mB/t: " + rates(h, injectors)))
                .thenSucceed();
    }

    /** A valve on a run with an idle interface at its far end shows what passes it, and stays its own team's. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void plasma_valve_keeps_its_figures_and_team_beside_an_idle_interface(GameTestHelper h) {
        BlockPos start = new BlockPos(1, 3, 4), first = start.east(2), valve = first.east(1);
        source(h, start, Direction.EAST, 0, "valve");
        line(h, Kind.TETRIUM, first, Direction.EAST, 6);
        h.setBlock(valve, ModBlocks.PLASMA_VALVE.get().defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.AXIS, Direction.Axis.X));
        BlockPos injector = under(h, first.east(3));
        h.setBlock(first.east(6), ModBlocks.PLASMA_INTERFACE.get());
        h.setBlock(first.north(), ModBlocks.PLASMA_INTERFACE.get());
        var stranger = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        h.startSequence()
                .thenWaitUntil(() -> check(rate(h, injector) == 100, "fed through the valve: " + rate(h, injector)))
                .thenIdle(25)
                .thenExecuteFor(45, () -> {
                    PlasmaValveBlockEntity v = (PlasmaValveBlockEntity) h.getBlockEntity(valve);
                    check(v.in() == 100 && v.out() == 100 && v.inlet() == Direction.WEST, "in 100, out 100, from the west: " + v.in() + ", " + v.out() + ", " + v.inlet());
                    check(!v.mayUse(stranger), "a stranger may not open it");
                })
                .thenSucceed();
    }

    /** On the ring, a valve on one half still holds that half's machines back: they are not led round it. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void plasma_valve_on_a_ring_still_holds_its_side_back(GameTestHelper h) {
        BlockPos start = new BlockPos(1, 4, 7), join = start.east(3), valve = join.north();
        source(h, start, Direction.EAST, 5, "held");
        line(h, Kind.ILLYRIUM, start.east(2), Direction.EAST, 2);
        line(h, Kind.MAGNATITE, join.north(2), Direction.NORTH, 2);
        line(h, Kind.MAGNATITE, join.north(3).east(), Direction.EAST, 8);
        line(h, Kind.MAGNATITE, join.south(), Direction.SOUTH, 3);
        line(h, Kind.MAGNATITE, join.south(3).east(), Direction.EAST, 8);
        line(h, Kind.MAGNATITE, join.north(2).east(8), Direction.SOUTH, 5);
        h.setBlock(valve, ModBlocks.PLASMA_VALVE.get().defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.AXIS, Direction.Axis.Z));
        ((PlasmaValveBlockEntity) h.getBlockEntity(valve)).set(100, true);
        List<BlockPos> behind = new ArrayList<>(), free = new ArrayList<>();
        for (int i = 1; i <= 4; i++) {
            behind.add(under(h, join.north(3).east(i)));
            free.add(under(h, join.south(3).east(i)));
        }
        h.startSequence()
                .thenWaitUntil(() -> check(rates(h, behind).stream().allMatch(r -> r > 0) && rates(h, free).stream().allMatch(r -> r > 0), "every machine is fed"))
                .thenIdle(45)
                .thenExecute(() -> check(rates(h, behind).stream().allMatch(r -> r == 25) && rates(h, free).stream().allMatch(r -> r == 125),
                        "100 mB/t through the valve for four, the other side's 500 for the other four: " + rates(h, behind) + ", " + rates(h, free)))
                .thenSucceed();
    }

    /** A source with nothing to give beside one that feeds a charger does not take away what the charger shows or its powers. */
    @GameTest(template = EMPTY, batch = BATCH)
    public static void plasma_charger_keeps_its_powers_beside_an_idle_source(GameTestHelper h) {
        BlockPos at = new BlockPos(3, 2, 3);
        h.setBlock(at, ModBlocks.BATTERY_CHARGER.get());
        var charger = (com.mrgregles.bsp_core.plasma.BatteryChargerBlockEntity) h.getBlockEntity(at);
        int fortify = TotemUpgrades.Buff.FORTIFY.ordinal();
        int[] powers = new int[TotemUpgrades.Buff.values().length], none = powers.clone();
        powers[fortify] = 3;
        charger.feed(h.absolutePos(new BlockPos(1, 2, 1)), powers, 0, 100, 0, new com.mrgregles.bsp_core.plasma.PlasmaAccess(), null);
        charger.feed(h.absolutePos(new BlockPos(9, 2, 9)), none, 0, 0, 0, new com.mrgregles.bsp_core.plasma.PlasmaAccess(), null);
        var tag = charger.saveWithoutMetadata();
        check(tag.getInt("Delivered") == 100 && tag.getIntArray("Offered")[fortify] == 3, "100 mB/t and Fortify III still: " + tag);
        charger.feed(h.absolutePos(new BlockPos(9, 2, 9)), powers, 0, 50, 0, new com.mrgregles.bsp_core.plasma.PlasmaAccess(), null);
        check(charger.saveWithoutMetadata().getInt("Delivered") == 150, "two that feed it add up: " + charger.saveWithoutMetadata());
        h.succeed();
    }

    /** What a full projector base leaves goes to the injectors that want more, and the base's projector reads the same pressure as before. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 600)
    public static void plasma_a_full_base_leaves_its_spare_to_the_machines(GameTestHelper h) {
        BlockPos start = new BlockPos(1, 4, 4), first = start.east(2);
        source(h, start, Direction.EAST, 5, "spare");
        line(h, Kind.ILLYRIUM, first, Direction.EAST, 6);
        BlockPos base = first.east(5).east(), a = under(h, first.east(2));
        h.setBlock(base, ModBlocks.PROJECTOR_BASE.get());
        h.setBlock(base.above(), ModBlocks.TOTEM_PROJECTOR.get());
        BlockPos b = under(h, first.east(3));
        var be = (com.mrgregles.bsp_core.plasma.ProjectorBaseBlockEntity) h.getBlockEntity(base);
        int top = com.mrgregles.bsp_core.plasma.PlasmaBoost.topRate();
        h.startSequence()
                .thenWaitUntil(() -> check(be.wanted() <= 20 * 100 && be.tank() > 0, "the base is full: " + be.tank()))
                .thenIdle(60)
                .thenExecute(() -> {
                    int burn = com.mrgregles.bsp_core.BSPConfig.PROJECTOR_USE.get(), each = Math.min(top, (1000 - burn) / 2);
                    check(rate(h, a) >= each - 1 && rate(h, b) >= each - 1, "the base burns " + burn + " of 1000, the injectors share the rest, " + each + " each: " + rate(h, a) + ", " + rate(h, b));
                    check(be.saveWithoutMetadata().getInt("Delivered") >= 333, "its projector still reads its share of the pressure: " + be.saveWithoutMetadata().getInt("Delivered"));
                })
                .thenSucceed();
    }

    /** Shares by need: small needs are met in full, the rest is split evenly between those that want more, and what nobody needs stays on the runs. */
    @GameTest(template = EMPTY, batch = BATCH)
    public static void plasma_shares_meet_each_need_first(GameTestHelper h) {
        BlockPos trunk = new BlockPos(0, 0, 0);
        List<List<BlockPos>> paths = new ArrayList<>();
        for (int i = 1; i <= 3; i++) {
            paths.add(List.of(new BlockPos(i, 0, 0), trunk));
        }
        var caps = java.util.Map.of(trunk, 1000);
        same(new double[]{100, 450, 450}, com.mrgregles.bsp_core.plasma.PlasmaNetwork.allocate(5000, paths, caps, null, new double[]{100, 900, 900}), "one needs little");
        same(new double[]{100, 200, 300}, com.mrgregles.bsp_core.plasma.PlasmaNetwork.allocate(600, paths, caps, null, new double[]{100, 200, 300}), "just enough for all");
        same(new double[]{200, 200, 200}, com.mrgregles.bsp_core.plasma.PlasmaNetwork.allocate(600, paths, caps, null, new double[]{500, 500, 500}), "too little for all: even");
        same(new double[]{200, 300, 100}, com.mrgregles.bsp_core.plasma.PlasmaNetwork.allocate(600, paths, caps, null, new double[]{100, 200, 0}), "100 spare each on top");
        same(new double[]{250, 250, 100}, com.mrgregles.bsp_core.plasma.PlasmaNetwork.allocate(600, paths, caps, new double[]{250, 250, 0}, new double[]{250, 250, 9000}), "storage gets what the machines leave");
        same(new double[]{300, 300, 0}, com.mrgregles.bsp_core.plasma.PlasmaNetwork.allocate(600, paths, caps, new double[]{500, 500, 0}, new double[]{500, 500, 9000}), "and nothing while they are short");
        h.succeed();
    }

    private static void same(double[] want, double[] got, String what) {
        for (int i = 0; i < want.length; i++) {
            check(Math.abs(want[i] - got[i]) < 1e-3, what + ": " + java.util.Arrays.toString(want) + " expected, got " + java.util.Arrays.toString(got));
        }
    }

    /** A tank on the line with two injectors: they are fed first, and it fills with what they leave. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 600)
    public static void plasma_machines_are_fed_before_a_tank(GameTestHelper h) {
        BlockPos start = new BlockPos(1, 5, 4), first = start.east(2), port = first.east(5);
        source(h, start, Direction.EAST, 3, "tank");
        line(h, Kind.ILLYRIUM, first, Direction.EAST, 5);
        BlockPos a = under(h, first), b = under(h, first.east(1));
        BlockPos corner = port.below().north();
        for (int x = 0; x < 3; x++) {
            for (int y = 0; y < 3; y++) {
                for (int z = 0; z < 3; z++) {
                    if (x != 1 || y != 1 || z != 1) {
                        h.setBlock(corner.offset(x, y, z), ModBlocks.TANK_CASING.get());
                    }
                }
            }
        }
        h.setBlock(port, ModBlocks.TANK_PORT.get());
        var be = (com.mrgregles.bsp_core.tank.TankPortBlockEntity) h.getBlockEntity(port);
        int supply = 500;
        h.startSequence()
                .thenWaitUntil(() -> check(be.masterEntity() != null && be.accepts(port, h.getBlockState(port), Direction.EAST) && rate(h, a) > 0, "the tank stands and plasma flows"))
                .thenIdle(60)
                .thenExecute(() -> {
                    check(rate(h, a) == supply / 2 && rate(h, b) == supply / 2, "both injectors want 500 and share all " + supply + ": " + rate(h, a) + ", " + rate(h, b));
                    h.setBlock(b, Blocks.AIR);
                    h.setBlock(a, Blocks.AIR);
                })
                .thenWaitUntil(() -> check(be.in() == supply, "with the machines gone the tank takes it all: " + be.in()))
                .thenSucceed();
    }

    private static com.mrgregles.bsp_core.network.InterfaceViewPacket scan(GameTestHelper h, net.minecraft.server.level.ServerPlayer player, BlockPos at, com.mrgregles.bsp_core.plasma.PlasmaLines.Found want) {
        var view = new com.mrgregles.bsp_core.network.InterfaceViewPacket[1];
        var found = com.mrgregles.bsp_core.plasma.PlasmaLines.scan(h.getLevel(), player, h.absolutePos(at), true, view);
        check(found == want, "a scan of " + h.getBlockState(at).getBlock() + " gives " + want + ": " + found);
        return view[0];
    }

    private static com.mrgregles.bsp_core.network.InterfaceViewPacket.Entry entry(GameTestHelper h, com.mrgregles.bsp_core.network.InterfaceViewPacket v, BlockPos at) {
        return v.blocks().stream().filter(e -> e.pos().equals(h.absolutePos(at))).findFirst().orElseThrow(() -> new GameTestAssertException("not on the map: " + h.getBlockState(at)));
    }

    /** The scanner's map, from every kind of block it works on: what passes, what is spare, what is missing, over both sources of a line; and only for those who may use it. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 600)
    public static void plasma_scanner_maps_the_whole_line(GameTestHelper h) {
        BlockPos start = new BlockPos(1, 4, 4), first = start.east(2), other = first.east(6);
        source(h, start, Direction.EAST, 3, "map");
        line(h, Kind.ILLYRIUM, first, Direction.EAST, 5);
        source(h, other, Direction.WEST, 0, "map");
        BlockPos injector = under(h, first.east(2)), machine = injector.below(), alone = new BlockPos(1, 2, 12);
        h.setBlock(machine, Blocks.FURNACE);
        h.setBlock(alone, Blocks.STONE);
        var owner = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        var stranger = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        for (BlockPos s : List.of(start, other)) {
            ((ShatterTotemBlockEntity) h.getBlockEntity(s.above())).setOwner(new TotemOwner(owner.getUUID(), "map"));
        }
        BlockPos[] second = new BlockPos[1];
        var shown = com.mrgregles.bsp_core.plasma.PlasmaLines.Found.SHOWN;
        h.startSequence()
                .thenWaitUntil(() -> check(rate(h, injector) == 500, "fed in full: " + rate(h, injector)))
                .thenIdle(45)
                .thenExecute(() -> {
                    second[0] = first.east(1).below(); // named first: a failed check must not leave the next step without it
                    for (BlockPos at : List.of(first, start, start.above(), start.east(), injector, machine, other)) {
                        var v = scan(h, owner, at, shown);
                        check(v.supply() == 600 && v.sources() == 2 && v.needed() == 500 && v.spare() == 100 && v.shortBy() == 0,
                                "600 from two sources, 500 needed, 100 spare: " + v.supply() + ", " + v.sources() + ", " + v.needed() + ", " + v.spare() + ", " + v.shortBy());
                        var e = entry(h, v, first.east(2));
                        check(e.flow() == 600 && e.spare() == 100 && e.missing() == 0, "the cable over the injector: 600, 100 spare: " + e);
                        check(entry(h, v, injector).flow() == 500 && entry(h, v, injector).need() == 500, "the injector gets 500 of 500: " + entry(h, v, injector));
                    }
                    scan(h, stranger, first, com.mrgregles.bsp_core.plasma.PlasmaLines.Found.NOT_YOURS);
                    scan(h, stranger, machine, com.mrgregles.bsp_core.plasma.PlasmaLines.Found.NOT_YOURS);
                    scan(h, owner, alone, com.mrgregles.bsp_core.plasma.PlasmaLines.Found.NONE);
                    under(h, first.east(1));
                })
                .thenWaitUntil(() -> check(rate(h, second[0]) > 0 && rate(h, injector) + rate(h, second[0]) == 600, "the second one is fed: " + rate(h, injector) + ", " + rate(h, second[0])))
                .thenIdle(45)
                .thenExecute(() -> {
                    var v = scan(h, owner, first, shown);
                    check(v.needed() == 1000 && v.shortBy() == 400 && v.spare() == 0, "1000 needed, 400 short: " + v.needed() + ", " + v.shortBy() + ", " + v.spare());
                    var a = entry(h, v, injector);
                    var b = entry(h, v, second[0]);
                    check(a.missing() + b.missing() == 400 && a.missing() == 500 - a.flow(), "what each lacks: " + a + ", " + b);
                    check(entry(h, v, first).missing() == 400, "the first cable leads to both: " + entry(h, v, first));
                    h.setBlock(start.east(), Blocks.AIR);
                    h.setBlock(other.west(), Blocks.AIR);
                    scan(h, owner, first, com.mrgregles.bsp_core.plasma.PlasmaLines.Found.NONE);
                })
                .thenSucceed();
    }

    /**
     * Two networks on one trunk, 1,100 and 500 mB/t, and 19 machines behind two repeaters. The first can send only 1,000 into its cable:
     * the 100 left over is held back, not to spare, while the machines are short.
     */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 600)
    public static void plasma_map_calls_nothing_spare_while_machines_are_short(GameTestHelper h) {
        BlockPos start = new BlockPos(1, 4, 7), trunk = start.east(2), second = start.east().south(), other = new BlockPos(3, 4, 3);
        source(h, start, Direction.EAST, 4, "held");
        source(h, second, Direction.NORTH, 2, "held");
        source(h, other, Direction.SOUTH, 3, "held");
        line(h, Kind.ILLYRIUM, other.south(2), Direction.SOUTH, 2);
        line(h, Kind.ILLYRIUM, trunk, Direction.EAST, 20);
        line(h, Kind.ILLYRIUM, trunk.east(5).north(), Direction.NORTH, 4);
        for (int i : new int[]{2, 4}) {
            h.setBlock(trunk.east(i), ModBlocks.PLASMA_REPEATER.get().defaultBlockState().setValue(com.mrgregles.bsp_core.plasma.PlasmaRepeaterBlock.FACING, Direction.EAST));
        }
        List<BlockPos> injectors = new ArrayList<>();
        for (int i = 5; i < 20; i++) {
            injectors.add(under(h, trunk.east(i)));
        }
        for (int i = 1; i <= 4; i++) {
            injectors.add(under(h, trunk.east(5).north(i)));
        }
        var owner = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        for (BlockPos s : List.of(start, second, other)) {
            ((ShatterTotemBlockEntity) h.getBlockEntity(s.above())).setOwner(new TotemOwner(owner.getUUID(), "held"));
        }
        h.startSequence()
                .thenWaitUntil(() -> check(rates(h, injectors).stream().allMatch(r -> r == 63), "63 mB/t to each of the 19: " + rates(h, injectors)))
                .thenIdle(45)
                .thenExecute(() -> {
                    var v = scan(h, owner, trunk, com.mrgregles.bsp_core.plasma.PlasmaLines.Found.SHOWN);
                    check(v.supply() == 1600 && v.sources() == 3 && v.needed() == 9500 && v.shortBy() == 8303,
                            "1600 from three sources, 9500 needed, 8303 short: " + v.supply() + ", " + v.sources() + ", " + v.needed() + ", " + v.shortBy());
                    check(entry(h, v, trunk).flow() == 1482, "1482 in the trunk: " + entry(h, v, trunk));
                    check(v.spare() == 0, "nothing is to spare while machines are short: " + v.spare());
                    check(v.blocked() == 100 && v.lost() == 303, "100 of the 1,100 can't get into the cable, 303 are lost on the way: " + v.blocked() + ", " + v.lost());
                    check(entry(h, v, trunk).full() && entry(h, v, trunk.east(3)).full(), "the trunk is full: " + entry(h, v, trunk));
                    check(!entry(h, v, other.south(2)).full() && !entry(h, v, trunk.east(12)).full(), "the second network's own cable and the far end are not: " + entry(h, v, other.south(2)));
                })
                .thenSucceed();
    }

    /** A machine out of reach is short while the plasma it lacks is left over: held back. A full base with no projector on it lacks nothing. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 900)
    public static void plasma_map_tells_held_back_from_spare(GameTestHelper h) {
        int reach = Kind.TETRIUM.reach();
        BlockPos far = new BlockPos(1, 4, 4), near = new BlockPos(1, 4, 12), base = near.east(5);
        source(h, far, Direction.EAST, 0, "far");
        line(h, Kind.TETRIUM, far.east(2), Direction.EAST, reach + 2);
        under(h, far.east(reach + 3));
        source(h, near, Direction.EAST, 0, "rest");
        line(h, Kind.TETRIUM, near.east(2), Direction.EAST, 3);
        h.setBlock(base, ModBlocks.PROJECTOR_BASE.get());
        var owner = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        for (BlockPos s : List.of(far, near)) {
            ((ShatterTotemBlockEntity) h.getBlockEntity(s.above())).setOwner(new TotemOwner(owner.getUUID(), "far"));
        }
        var shown = com.mrgregles.bsp_core.plasma.PlasmaLines.Found.SHOWN;
        h.startSequence()
                .thenWaitUntil(() -> check(((com.mrgregles.bsp_core.plasma.PlasmaReceiver) h.getBlockEntity(base)).wanted() == 0, "the base is full"))
                .thenIdle(45)
                .thenExecute(() -> {
                    var v = scan(h, owner, far.east(2), shown);
                    check(v.shortBy() == 500 && v.spare() == 0 && v.blocked() == v.supply(), "out of reach: 500 short, all of it held back: " + v.shortBy() + ", " + v.spare() + ", " + v.blocked() + " of " + v.supply());
                    v = scan(h, owner, near.east(2), shown);
                    check(v.shortBy() == 0 && v.spare() == 100 && v.blocked() == 0, "a full base: nothing short, 100 spare: " + v.shortBy() + ", " + v.spare() + ", " + v.blocked());
                })
                .thenSucceed();
    }

    /**
     * The shortest way to a machine has a weak cable in it and is too long for that; a slightly longer one of better cable is within
     * reach and feeds it, also when a repeater comes first. With weak cable both ways it is out of reach.
     */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 600)
    public static void plasma_reaches_by_a_longer_way_of_better_cable(GameTestHelper h) {
        BlockPos start = new BlockPos(1, 3, 4), first = start.east(2), weak = first.east(7);
        source(h, start, Direction.EAST, 0, "longer");
        line(h, Kind.MAGNATITE, first, Direction.EAST, 17);
        h.setBlock(weak, cable(Kind.TETRIUM));
        List<BlockPos> round = List.of(weak.west().south(), weak.south(), weak.east().south());
        round.forEach(p -> h.setBlock(p, cable(Kind.MAGNATITE)));
        repeater(h, first.east(17), Direction.EAST);
        h.setBlock(first.east(18), cable(Kind.TETRIUM));
        BlockPos injector = under(h, first.east(16)), behind = under(h, first.east(18));
        check(17 > Kind.TETRIUM.reach() && 19 <= Kind.MAGNATITE.reach(), "17 is too long for Tetrium cable, 19 is not for Magnatite");
        h.startSequence()
                .thenIdle(60)
                .thenExecute(() -> {
                    check(rate(h, injector) >= 45 && rate(h, behind) >= 40, "both are fed the longer way: " + rate(h, injector) + ", " + rate(h, behind));
                    check(flow(h, weak) == 0 && round.stream().allMatch(p -> flow(h, p) >= 95), "round the weak cable: " + flow(h, weak) + ", " + round.stream().map(p -> flow(h, p)).toList());
                    h.setBlock(round.get(1), cable(Kind.TETRIUM));
                })
                .thenIdle(60)
                .thenExecute(() -> check(rate(h, injector) == 0 && rate(h, behind) == 0, "weak both ways: out of reach: " + rate(h, injector) + ", " + rate(h, behind)))
                .thenSucceed();
    }

    /** A source of {@code flow} mB/t with no end, for networks of an exact, small supply. */
    private static final class Trickle implements com.mrgregles.bsp_core.plasma.PlasmaNetwork.Reservoir {
        final int flow;
        int given;

        Trickle(int flow) {
            this.flow = flow;
        }

        @Override
        public int flow() {
            return flow;
        }

        @Override
        public int tank() {
            return 1_000_000;
        }

        @Override
        public int drain(int mB) {
            given += Math.max(0, mB);
            return Math.max(0, mB);
        }

        @Override
        public boolean claim(BlockPos by) {
            return true;
        }

        @Override
        public com.mrgregles.bsp_core.plasma.PlasmaAccess access() {
            return new com.mrgregles.bsp_core.plasma.PlasmaAccess();
        }

        @Override
        public int[] offered() {
            return new int[TotemUpgrades.Buff.values().length];
        }

        @Override
        public BlockPos totemPos() {
            return null;
        }

        @Override
        public int cloak() {
            return 0;
        }
    }

    /**
     * Two mB/t over four chargers: half a mB/t each, so 10 mB a second, and no more leaves the source than it gives. The cables say
     * something flows. An injector can do nothing with less than 1 mB/t, so it is sent none.
     */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 100)
    public static void plasma_shares_under_one_still_arrive(GameTestHelper h) {
        BlockPos home = new BlockPos(1, 3, 4), first = home.east();
        List<BlockPos> chargers = new ArrayList<>();
        h.setBlock(home, Blocks.BARREL);
        line(h, Kind.TETRIUM, first, Direction.EAST, 4);
        for (int i = 0; i < 4; i++) {
            BlockPos c = first.east(i).north(); // its back to the cable
            h.setBlock(c, ModBlocks.BATTERY_CHARGER.get().defaultBlockState().setValue(com.mrgregles.bsp_core.plasma.BatteryChargerBlock.FACING, Direction.NORTH));
            chargers.add(c);
        }
        BlockPos home2 = new BlockPos(1, 3, 8), first2 = home2.east();
        h.setBlock(home2, Blocks.BARREL);
        line(h, Kind.TETRIUM, first2, Direction.EAST, 2);
        BlockPos a = under(h, first2), b = under(h, first2.east());
        Trickle two = new Trickle(2), one = new Trickle(1);
        var net = new com.mrgregles.bsp_core.plasma.PlasmaNetwork(h.getBlockEntity(home), two);
        var net2 = new com.mrgregles.bsp_core.plasma.PlasmaNetwork(h.getBlockEntity(home2), one);
        h.runAfterDelay(5, () -> {
            for (int second = 0; second < 6; second++) {
                net.tick(h.getLevel());
                net2.tick(h.getLevel());
            }
            List<Integer> got = chargers.stream().map(c -> ((com.mrgregles.bsp_core.plasma.BatteryChargerBlockEntity) h.getBlockEntity(c)).tank()).toList();
            List<Integer> says = java.util.stream.IntStream.range(0, 4).map(i -> flow(h, first.east(i))).boxed().toList();
            int left = one.given, rates = rate(h, a) + rate(h, b);
            int told = h.getBlockEntity(chargers.get(0)).saveWithoutMetadata().getInt("Delivered");
            net.silence(h.getLevel());
            net2.silence(h.getLevel());
            check(got.equals(List.of(60, 60, 60, 60)), "10 mB a second each, for 6 seconds: " + got);
            check(two.given == 240, "as much left the source: " + two.given);
            check(says.equals(List.of(2, 1, 1, 1)), "the cables carry 2, 1.5, 1 and 0.5 mB/t: " + says);
            check(told == 1, "the charger says plasma comes in: " + told);
            check(left == 0 && rates == 0, "nothing is wasted on injectors: " + left + ", " + rates);
            h.succeed();
        });
    }

    /** A network of more blocks than are followed: the map marks where it is cut; one that ends within the limit has no such mark. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 600)
    public static void plasma_map_shows_where_a_network_is_too_big(GameTestHelper h) {
        BlockPos start = new BlockPos(1, 4, 4), first = start.east(2);
        source(h, start, Direction.EAST, 0, "big");
        for (BlockPos p : BlockPos.betweenClosed(first, first.offset(11, 3, 17))) { // 12 x 4 x 18 = 864
            h.setBlock(p, cable(Kind.ILLYRIUM));
        }
        BlockPos far = first.offset(11, 0, 17);
        BlockPos injector = under(h, far);
        var owner = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        ((ShatterTotemBlockEntity) h.getBlockEntity(start.above())).setOwner(new TotemOwner(owner.getUUID(), "big"));
        h.startSequence()
                .thenWaitUntil(() -> check(h.getBlockEntity(far) instanceof PlasmaCableBlockEntity && cut(scan(h, owner, first, com.mrgregles.bsp_core.plasma.PlasmaLines.Found.SHOWN)) == 0
                        && scan(h, owner, first, com.mrgregles.bsp_core.plasma.PlasmaLines.Found.SHOWN).blocks().size() == 864 + 3, "864 cables: all of them, no cut"))
                .thenExecute(() -> {
                    for (int i = 0; i < 35; i++) { // with the interface exactly as many as are followed
                        h.setBlock(first.offset(i % 12, 4, i / 12), cable(Kind.ILLYRIUM));
                    }
                })
                .thenIdle(45)
                .thenExecute(() -> {
                    var v = scan(h, owner, first, com.mrgregles.bsp_core.plasma.PlasmaLines.Found.SHOWN);
                    check(v.blocks().size() == 899 + 3 && cut(v) == 0, "899 cables: all of them, no cut: " + v.blocks().size() + " blocks, " + cut(v) + " marks");
                })
                .thenExecute(() -> {
                    for (BlockPos p : BlockPos.betweenClosed(first.above(4), first.offset(11, 4, 17))) { // 216 more
                        h.setBlock(p, cable(Kind.ILLYRIUM));
                    }
                })
                .thenIdle(45)
                .thenExecute(() -> {
                    var v = scan(h, owner, first, com.mrgregles.bsp_core.plasma.PlasmaLines.Found.SHOWN);
                    check(v.blocks().size() < 864 + 216 && cut(v) > 0, "1,080 cables: cut, and marked: " + v.blocks().size() + " blocks, " + cut(v) + " marks");
                    check(!entry(h, v, first).off(), "not where it goes on");
                })
                .thenExecute(() -> {
                    for (BlockPos p : BlockPos.betweenClosed(first.above(4), first.offset(11, 4, 17))) {
                        h.setBlock(p, Blocks.AIR);
                    }
                })
                .thenIdle(45)
                .thenExecute(() -> check(cut(scan(h, owner, first, com.mrgregles.bsp_core.plasma.PlasmaLines.Found.SHOWN)) == 0, "made smaller: no mark is left"))
                .thenSucceed();
    }

    private static long cut(com.mrgregles.bsp_core.network.InterfaceViewPacket v) {
        return v.blocks().stream().filter(e -> e.kind() == com.mrgregles.bsp_core.network.InterfaceViewPacket.CABLE && e.off()).count();
    }

    /** {@code n} Tetrium cables from an extractor, there and back, into a repeater with a cable and an injector behind it; returns the injector. */
    private static BlockPos throughARepeater(GameTestHelper h, int z, int n, List<BlockPos> run) {
        BlockPos start = new BlockPos(1, 4, z);
        source(h, start, Direction.EAST, 0, "reach" + z);
        for (int i = 0; i < n; i++) {
            BlockPos p = i < 10 ? new BlockPos(3 + i, 4, z) : i == 10 ? new BlockPos(12, 4, z + 1) : new BlockPos(12 - (i - 11), 4, z + 2);
            h.setBlock(p, cable(Kind.TETRIUM));
            run.add(p);
        }
        BlockPos repeater = run.get(n - 1).west();
        repeater(h, repeater, Direction.WEST);
        run.add(repeater);
        h.setBlock(repeater.west(), cable(Kind.TETRIUM));
        run.add(repeater.west());
        return under(h, repeater.west());
    }

    /** A repeater is fed like a machine: at the last cable in reach it starts a fresh run, a cable further out nothing arrives, and the map says so for what stands behind it. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void plasma_repeater_has_to_be_within_reach(GameTestHelper h) {
        int reach = Kind.TETRIUM.reach();
        List<BlockPos> near = new ArrayList<>(), far = new ArrayList<>();
        BlockPos fed = throughARepeater(h, 2, reach, near), beyond = throughARepeater(h, 8, reach + 1, far);
        var owner = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        ((ShatterTotemBlockEntity) h.getBlockEntity(new BlockPos(1, 5, 8))).setOwner(new TotemOwner(owner.getUUID(), "reach"));
        h.startSequence()
                .thenWaitUntil(() -> check(rate(h, fed) == 90, "a repeater after " + reach + " cables passes nine tenths of 100: " + rate(h, fed)))
                .thenIdle(60)
                .thenExecute(() -> {
                    check(rate(h, fed) == 90, "and goes on: " + rate(h, fed));
                    check(rate(h, beyond) == 0, "one after " + (reach + 1) + " cables passes nothing: " + rate(h, beyond));
                    for (BlockPos p : far.subList(0, reach + 1)) {
                        check(flow(h, p) == 0, "nothing flows toward it: " + flow(h, p));
                    }
                    var v = scan(h, owner, far.get(0), com.mrgregles.bsp_core.plasma.PlasmaLines.Found.SHOWN);
                    check(entry(h, v, beyond).off() && entry(h, v, far.get(reach + 1)) != null, "the map shows it, out of reach: " + entry(h, v, beyond));
                    h.setBlock(far.get(3), cable(Kind.MAGNATITE)); // still held to its weakest cable
                })
                .thenIdle(60)
                .thenExecute(() -> {
                    check(rate(h, beyond) == 0, "one better cable is not enough: " + rate(h, beyond));
                    for (BlockPos p : far.subList(0, reach + 1)) {
                        h.setBlock(p, cable(Kind.MAGNATITE));
                    }
                })
                .thenWaitUntil(() -> check(rate(h, beyond) == 90, "with better cable all along it is: " + rate(h, beyond)))
                .thenSucceed();
    }

    /** A second way round a loop, through a repeater of its own, relieves a crowded one only while that repeater is within reach. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 600)
    public static void plasma_way_round_a_loop_keeps_to_its_reach(GameTestHelper h) {
        BlockPos start = new BlockPos(1, 4, 7), split = start.east(2);
        source(h, start, Direction.EAST, 5, "loop");
        h.setBlock(split, cable(Kind.ILLYRIUM));
        line(h, Kind.TETRIUM, split.east(), Direction.EAST, 2);
        repeater(h, split.east(3), Direction.EAST);
        line(h, Kind.ILLYRIUM, split.east(4), Direction.EAST, 4);
        List<BlockPos> round = new ArrayList<>();
        for (int i = 1; i <= 4; i++) {
            round.add(split.north(i));
        }
        for (int i = 1; i <= 10; i++) {
            round.add(split.north(4).east(i));
        }
        for (int i = 3; i >= 1; i--) {
            round.add(split.north(i).east(10));
        }
        round.forEach(p -> h.setBlock(p, cable(Kind.TETRIUM)));
        repeater(h, split.east(10), Direction.SOUTH);
        line(h, Kind.ILLYRIUM, split.east(10).south(), Direction.WEST, 4);
        BlockPos a = under(h, split.east(5)), b = under(h, split.east(6));
        check(round.size() + 1 > Kind.TETRIUM.reach() && round.size() + 1 <= Kind.MAGNATITE.reach(), "the way round is out of reach of Tetrium cable only");
        h.startSequence()
                .thenWaitUntil(() -> check(rate(h, a) > 0 && rate(h, b) > 0, "both are fed"))
                .thenIdle(100)
                .thenExecute(() -> {
                    check(rate(h, a) + rate(h, b) <= 226, "250 through the short way, less a tenth: " + rate(h, a) + ", " + rate(h, b));
                    round.forEach(p -> h.setBlock(p, cable(Kind.MAGNATITE)));
                })
                .thenWaitUntil(() -> check(rate(h, a) + rate(h, b) > 400, "with better cable the way round is used as well: " + rate(h, a) + ", " + rate(h, b)))
                .thenSucceed();
    }

    /** Running water goes round every part of a plasma line, and every other solid block of ours: none is washed away. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public static void plasma_lines_stand_in_running_water(GameTestHelper h) {
        keepDry(h);
        List<String> weak = new ArrayList<>(), others = new ArrayList<>();
        for (var e : net.minecraftforge.registries.ForgeRegistries.BLOCKS.getEntries()) {
            var block = e.getValue();
            if (!e.getKey().location().getNamespace().equals(BSPCore.MODID) || block instanceof net.minecraft.world.level.block.LiquidBlock || block instanceof net.minecraft.world.level.block.LiquidBlockContainer
                    || block.getStateDefinition().getPossibleStates().stream().allMatch(net.minecraft.world.level.block.state.BlockState::blocksMotion)) {
                continue;
            }
            (block instanceof com.mrgregles.bsp_core.projector.TotemCableBlock || block.getClass().getPackageName().endsWith(".plasma") ? weak : others).add(e.getKey().location().getPath());
        }
        BSPCore.LOGGER.info("GameTest: plasma parts water washes away: {}; other blocks: {}", weak, others);
        BlockPos at = new BlockPos(4, 2, 4), rep = at.east(3);
        h.setBlock(at.below(), net.minecraft.world.level.block.Blocks.STONE);
        h.setBlock(rep.below(), net.minecraft.world.level.block.Blocks.STONE);
        h.setBlock(at, cable(Kind.TETRIUM));
        repeater(h, rep, Direction.EAST);
        h.setBlock(at.above(), net.minecraft.world.level.block.Blocks.WATER);
        h.setBlock(rep.above(), net.minecraft.world.level.block.Blocks.WATER);
        h.startSequence().thenIdle(60).thenExecute(() -> {
            check(h.getBlockState(at).getBlock() instanceof com.mrgregles.bsp_core.projector.TotemCableBlock, "the cable stands: " + h.getBlockState(at));
            check(h.getBlockState(rep).is(ModBlocks.PLASMA_REPEATER.get()), "the repeater stands: " + h.getBlockState(rep));
            check(weak.isEmpty(), "no plasma part gives way: " + weak);
            check(others.isEmpty(), "nor any other block of ours: " + others);
            h.setBlock(at.above(), net.minecraft.world.level.block.Blocks.AIR);
            h.setBlock(rep.above(), net.minecraft.world.level.block.Blocks.AIR);
        }).thenSucceed();
    }

    private static void repeater(GameTestHelper h, BlockPos at, Direction out) {
        h.setBlock(at, ModBlocks.PLASMA_REPEATER.get().defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING, out));
    }

    /** A stranger's own interface on somebody's line is no way to read that line's map. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void plasma_scanner_is_not_let_in_by_an_idle_interface(GameTestHelper h) {
        BlockPos start = new BlockPos(1, 3, 4), first = start.east(2);
        source(h, start, Direction.EAST, 0, "private");
        line(h, Kind.TETRIUM, first, Direction.EAST, 4);
        h.setBlock(first.east(4), ModBlocks.PLASMA_INTERFACE.get());
        var stranger = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        h.startSequence()
                .thenIdle(60)
                .thenExecute(() -> {
                    scan(h, stranger, first, com.mrgregles.bsp_core.plasma.PlasmaLines.Found.NOT_YOURS);
                    scan(h, stranger, first.east(4), com.mrgregles.bsp_core.plasma.PlasmaLines.Found.NOT_YOURS);
                    check(h.getLevel().getRecipeManager().byKey(new net.minecraft.resources.ResourceLocation(BSPCore.MODID, "plasma_network_scanner")).isPresent(), "the scanner can be crafted");
                })
                .thenSucceed();
    }

    /** What a client was last told stays on show while the feed is steady (nothing more is sent then), and the end of the feed clears it. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 900)
    public static void an_injector_fed_steadily_goes_on_showing_its_plasma(GameTestHelper h) {
        source(h, new BlockPos(5, 1, 11), Direction.EAST, 3, "injector_barrel");
        BlockPos feed = new BlockPos(7, 1, 11), at = new BlockPos(8, 1, 11);
        h.setBlock(feed, cable(Kind.ILLYRIUM));
        h.setBlock(at, ModBlocks.PLASMA_INJECTOR.get().defaultBlockState().setValue(PlasmaInjectorBlock.FACING, Direction.EAST));
        PlasmaInjectorBlockEntity[] client = {null};
        int[] told = {0};
        long[] since = {0, 0};
        h.onEachTick(() -> {
            PlasmaInjectorBlockEntity real = (PlasmaInjectorBlockEntity) h.getBlockEntity(at);
            long now = h.getTick();
            if (since[1] > 0) {
                if (real.rate() == 0) {
                    client[0].load(real.getUpdateTag());
                    if (client[0].shownRate() != 0) {
                        h.fail("the end of the feed clears the barrel, still " + client[0].shownRate());
                    }
                    h.succeed();
                }
            } else if (real.rate() > 0 && (client[0] == null || real.rate() != told[0])) { // the rate changed: the server sends it
                told[0] = real.rate();
                since[0] = now;
                client[0] = new PlasmaInjectorBlockEntity(real.getBlockPos(), real.getBlockState());
                client[0].setLevel(h.getLevel());
                client[0].load(real.getUpdateTag());
            } else if (client[0] != null && now - since[0] >= 120) { // six seconds without a change
                if (client[0].shownRate() != told[0]) {
                    h.fail("steady at " + told[0] + " mB/t, the client shows " + client[0].shownRate());
                }
                since[1] = now;
                h.setBlock(feed, net.minecraft.world.level.block.Blocks.AIR);
            }
        });
    }
}
