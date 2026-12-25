package com.mrgregles.bsp_core.gametest;

import com.mrgregles.bsp_core.BSPConfig;
import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.network.InputPortSetPacket;
import com.mrgregles.bsp_core.projector.TotemCableBlock;
import com.mrgregles.bsp_core.registry.ModBlocks;
import com.mrgregles.bsp_core.relocation.machine.CoreStructure;
import com.mrgregles.bsp_core.relocation.machine.CoreStructures;
import com.mrgregles.bsp_core.relocation.machine.EnergyCellBlockEntity;
import com.mrgregles.bsp_core.relocation.machine.InputPortBlock;
import com.mrgregles.bsp_core.relocation.machine.InputPortBlock.Type;
import com.mrgregles.bsp_core.relocation.machine.InputPortBlockEntity;
import com.mrgregles.bsp_core.relocation.machine.PartBlockEntity;
import com.mrgregles.bsp_core.relocation.machine.PartKind;
import com.mrgregles.bsp_core.relocation.machine.PlasmaReservoirBlockEntity;
import com.mrgregles.bsp_core.relocation.machine.RelocationCoreBlock;
import com.mrgregles.bsp_core.relocation.machine.RelocationCoreBlockEntity;
import com.mrgregles.bsp_core.relocation.screen.CoreView;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** GameTests for the Relocation Input Port: what it joins, what it takes once set, how it shares it out, who may set it. */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class RelocationPortGameTests {
    private static final String EMPTY = "empty", BATCH = "relocation_port";

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new GameTestAssertException(what);
        }
    }

    private static void core(GameTestHelper h, BlockPos rel) {
        var state = ModBlocks.RELOCATION_CORE.get().defaultBlockState().setValue(RelocationCoreBlock.FACING, Direction.NORTH);
        h.setBlock(rel, state.setValue(RelocationCoreBlock.HALF, DoubleBlockHalf.LOWER));
        h.setBlock(rel.above(), state.setValue(RelocationCoreBlock.HALF, DoubleBlockHalf.UPPER));
    }

    private static CoreStructure walked(GameTestHelper h, BlockPos rel) {
        CoreStructure s = CoreStructures.get(h.getLevel(), h.absolutePos(rel));
        check(s != null, "the core has finished its walk");
        return s;
    }

    private static void put(GameTestHelper h, Block b, BlockPos... at) {
        for (BlockPos p : at) {
            h.setBlock(p, b);
        }
    }

    private static void port(GameTestHelper h, BlockPos p, Type type) {
        h.setBlock(p, ModBlocks.RELOCATION_INPUT_PORT.get().defaultBlockState().setValue(InputPortBlock.TYPE, type));
    }

    private static InputPortBlockEntity port(GameTestHelper h, BlockPos p) {
        return (InputPortBlockEntity) h.getBlockEntity(p);
    }

    private static EnergyCellBlockEntity cell(GameTestHelper h, BlockPos p) {
        return (EnergyCellBlockEntity) h.getBlockEntity(p);
    }

    private static PlasmaReservoirBlockEntity res(GameTestHelper h, BlockPos p) {
        return (PlasmaReservoirBlockEntity) h.getBlockEntity(p);
    }

    private static IEnergyStorage side(GameTestHelper h, BlockPos p, Direction d) {
        return h.getBlockEntity(p).getCapability(ForgeCapabilities.ENERGY, d).orElse(null);
    }

    private static Set<BlockPos> abs(GameTestHelper h, BlockPos... rel) {
        Set<BlockPos> out = new HashSet<>();
        for (BlockPos p : rel) {
            out.add(h.absolutePos(p));
        }
        return out;
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 100)
    public static void relocation_port_joins_through_core_conduit_cell_reservoir_and_port(GameTestHelper h) {
        BlockPos c = new BlockPos(6, 2, 6);
        core(h, c);
        put(h, ModBlocks.RELOCATION_ENERGY_CELL.get(), c.east(), new BlockPos(2, 2, 2));
        put(h, ModBlocks.RELOCATION_PLASMA_RESERVOIR.get(), c.west());
        put(h, ModBlocks.RELOCATION_CONDUIT.get(), c.north(), c.north(2));
        put(h, ModBlocks.STABILITY_ANCHOR.get(), c.south());
        put(h, ModBlocks.RELOCATION_FRAME.get(), c.south().east());
        BlockPos onCore = c.above(2), onCell = c.east(2), onRes = c.west(2), onConduit = c.north(3), onPort = c.north(4), onAnchor = c.south(2), lone = new BlockPos(2, 2, 3);
        put(h, ModBlocks.RELOCATION_INPUT_PORT.get(), onCore, onCell, onRes, onConduit, onPort, onAnchor, lone);
        BlockPos behind = c.north(5); // a cell beyond a port: ports carry no cells
        put(h, ModBlocks.RELOCATION_ENERGY_CELL.get(), behind);
        h.succeedWhen(() -> {
            CoreStructure s = walked(h, c);
            var ports = new HashSet<>(s.parts(h.getLevel(), PartKind.PORT));
            check(ports.equals(abs(h, onCore, onCell, onRes, onConduit, onPort)), "ports on the core, a cell, a reservoir, a conduit and a port join, one on an anchor or a loose cell does not: " + ports);
            check(new HashSet<>(s.parts(h.getLevel(), PartKind.CELL)).equals(abs(h, c.east())), "a cell beyond a port does not join: " + s.parts(h.getLevel(), PartKind.CELL));
        });
    }

    /** Cables find nothing to fill on a cell or a reservoir, nor on a port not set or set to the other kind. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 100)
    public static void relocation_port_is_the_only_way_in(GameTestHelper h) {
        BlockPos c = new BlockPos(4, 2, 4), p = c.north();
        core(h, c);
        put(h, ModBlocks.RELOCATION_ENERGY_CELL.get(), c.east());
        put(h, ModBlocks.RELOCATION_PLASMA_RESERVOIR.get(), c.west());
        put(h, ModBlocks.RELOCATION_INPUT_PORT.get(), p);
        for (Direction d : Direction.values()) {
            check(side(h, c.east(), d) == null, "a cell offers a cable nothing on " + d);
        }
        check(!(((Object) res(h, c.west())) instanceof com.mrgregles.bsp_core.plasma.PlasmaReceiver), "no cable run feeds a reservoir");
        h.startSequence()
                .thenWaitUntil(() -> check(walked(h, c).parts(h.getLevel(), PartKind.PORT).size() == 1, "the port joined"))
                .thenExecute(() -> {
                    InputPortBlockEntity port = port(h, p);
                    check(side(h, p, Direction.NORTH) == null && port.wanted() == 0 && !port.accepts(BlockPos.ZERO, Blocks.AIR.defaultBlockState(), Direction.SOUTH), "a port not set takes nothing");
                    port.set(Type.ENERGY);
                    IEnergyStorage in = side(h, p, Direction.NORTH);
                    check(in != null && in.canReceive() && !in.canExtract() && port.wanted() == 0, "set to energy it takes energy and no plasma");
                    check(in.receiveEnergy(5_000, true) == 5_000 && cell(h, c.east()).getEnergyStored() == 0, "a trial changes nothing");
                    check(in.receiveEnergy(5_000, false) == 5_000 && cell(h, c.east()).getEnergyStored() == 5_000, "it goes to the cell");
                    check(in.extractEnergy(1_000, false) == 0 && in.getEnergyStored() == 0, "nothing comes back out");
                    port.set(Type.PLASMA);
                    check(side(h, p, Direction.NORTH) == null && in.receiveEnergy(5_000, false) == 0, "set to plasma it takes no energy, not even through a hold kept from before");
                    check(port.wanted() == 100_000, "it wants the reservoir's room: " + port.wanted());
                    port.feed(BlockPos.ZERO, new int[64], 0, 0, 30_000, new com.mrgregles.bsp_core.plasma.PlasmaAccess(), null);
                    check(res(h, c.west()).stored() == 30_000 && port.wanted() == 70_000, "the plasma goes to the reservoir");
                    h.setBlock(c.west(), Blocks.AIR);
                    check(port.wanted() == 0, "with the reservoir gone it wants nothing");
                })
                .thenSucceed();
    }

    /** Even shares, what one cell has no room for goes to the others, and nothing is made or lost to rounding. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 100)
    public static void relocation_port_shares_evenly(GameTestHelper h) {
        BlockPos c = new BlockPos(4, 2, 4), p = c.north();
        BlockPos[] cells = {c.east(), c.east(2), c.east(3)};
        core(h, c);
        put(h, ModBlocks.RELOCATION_ENERGY_CELL.get(), cells);
        port(h, p, Type.ENERGY);
        h.startSequence()
                .thenWaitUntil(() -> check(walked(h, c).parts(h.getLevel(), PartKind.CELL).size() == 3 && h.absolutePos(c).equals(port(h, p).core()), "all joined"))
                .thenExecute(() -> {
                    IEnergyStorage in = side(h, p, Direction.UP);
                    check(in.receiveEnergy(3_000_000, false) == 3_000_000, "all of it goes in");
                    for (BlockPos x : cells) {
                        check(cell(h, x).getEnergyStored() == 1_000_000, "a third each: " + cell(h, x).getEnergyStored());
                    }
                    check(in.receiveEnergy(1, false) == 1 && in.receiveEnergy(100, false) == 100, "odd amounts go in whole");
                    long sum = 0;
                    for (BlockPos x : cells) {
                        sum += cell(h, x).getEnergyStored();
                    }
                    check(sum == 3_000_101, "nothing made or lost: " + sum);
                    int max = cell(h, cells[0]).getMaxEnergyStored();
                    cell(h, cells[0]).receiveEnergy(max, false); // full
                    cell(h, cells[1]).receiveEnergy(max, false);
                    cell(h, cells[1]).extractEnergy(1_000, false); // room for 1,000
                    int had = cell(h, cells[2]).getEnergyStored();
                    check(in.receiveEnergy(500_000, false) == 500_000, "still all of it");
                    check(cell(h, cells[1]).getEnergyStored() == max && cell(h, cells[2]).getEnergyStored() == had + 499_000, "what the fuller cells cannot hold goes to the last");
                    int room = max - cell(h, cells[2]).getEnergyStored();
                    check(in.receiveEnergy(Integer.MAX_VALUE, true) == room && in.receiveEnergy(Integer.MAX_VALUE, false) == room && in.receiveEnergy(10, false) == 0, "no more than there is room for");
                })
                .thenSucceed();
    }

    /** The cells that count in full fill before the far ones that count half (own batch: farConduit set to 1). */
    @GameTest(template = EMPTY, batch = "relocation_port_far", timeoutTicks = 100)
    public static void relocation_port_fills_far_cells_last(GameTestHelper h) {
        int was = BSPConfig.RELOCATION_FAR_CONDUIT.get();
        BSPConfig.RELOCATION_FAR_CONDUIT.set(1);
        BlockPos c = new BlockPos(2, 2, 2), near = c.south(), far = c.east(4), p = c.west();
        core(h, c);
        put(h, ModBlocks.RELOCATION_CONDUIT.get(), c.east(), c.east(2), c.east(3));
        put(h, ModBlocks.RELOCATION_ENERGY_CELL.get(), near, far);
        port(h, p, Type.ENERGY);
        h.startSequence()
                .thenWaitUntil(() -> check(walked(h, c).parts(h.getLevel(), PartKind.CELL).size() == 2 && h.absolutePos(c).equals(port(h, p).core()), "both joined"))
                .thenExecute(() -> {
                    try {
                        IEnergyStorage in = side(h, p, Direction.UP);
                        int max = cell(h, near).getMaxEnergyStored();
                        in.receiveEnergy(max - 1_000, false);
                        check(cell(h, near).getEnergyStored() == max - 1_000 && cell(h, far).getEnergyStored() == 0, "the near cell first");
                        in.receiveEnergy(5_000, false);
                        check(cell(h, near).getEnergyStored() == max && cell(h, far).getEnergyStored() == 4_000, "then the far one");
                    } finally {
                        BSPConfig.RELOCATION_FAR_CONDUIT.set(was);
                    }
                })
                .thenSucceed();
    }

    /** Only whoever may operate the core sets it, from near by, and only to a real type; joined to none, its placer's word counts. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 100)
    public static void relocation_port_is_set_by_those_who_may_use_the_core(GameTestHelper h) {
        var owner = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        var stranger = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        BlockPos c = new BlockPos(2, 2, 2), p = c.east(), lone = new BlockPos(6, 2, 6);
        core(h, c);
        ((RelocationCoreBlockEntity) h.getBlockEntity(c)).setOwner(owner.getUUID());
        for (BlockPos x : new BlockPos[]{p, lone}) {
            put(h, ModBlocks.RELOCATION_INPUT_PORT.get(), x);
            ModBlocks.RELOCATION_INPUT_PORT.get().setPlacedBy(h.getLevel(), h.absolutePos(x), h.getBlockState(x), owner, net.minecraft.world.item.ItemStack.EMPTY);
            check(owner.getUUID().equals(((PartBlockEntity) h.getBlockEntity(x)).placer()), "it knows its placer");
        }
        for (var who : List.of(owner, stranger)) {
            who.setPos(h.absolutePos(new BlockPos(4, 2, 4)).getCenter());
        }
        h.startSequence()
                .thenWaitUntil(() -> check(h.absolutePos(c).equals(port(h, p).core()), "the port joined"))
                .thenExecute(() -> {
                    for (BlockPos x : new BlockPos[]{p, lone}) {
                        BlockPos at = h.absolutePos(x);
                        check(!InputPortSetPacket.apply(stranger, at, 1) && port(h, x).type() == Type.NONE, "a stranger sets nothing");
                        check(InputPortSetPacket.apply(owner, at, 0) && InputPortSetPacket.apply(owner, at, 99) && InputPortSetPacket.apply(owner, at, -1) && port(h, x).type() == Type.NONE, "no such type: nothing set");
                        check(InputPortSetPacket.apply(owner, at, 1) && port(h, x).type() == Type.ENERGY, "the owner sets energy");
                        check(InputPortSetPacket.apply(owner, at, 2) && port(h, x).type() == Type.PLASMA && owner.getUUID().equals(port(h, x).placer()), "then plasma, and it is still theirs");
                    }
                    owner.setPos(owner.position().add(0, 30, 0));
                    check(!InputPortSetPacket.apply(owner, h.absolutePos(p), 1) && port(h, p).type() == Type.PLASMA, "not from far away");
                })
                .thenSucceed();
    }

    /** A second port, or any port at all, never costs the mirrored bonus; the core's screen says which kinds have a port. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 100)
    public static void relocation_port_shows_on_the_screens_and_costs_no_bonus(GameTestHelper h) {
        BlockPos c = new BlockPos(4, 2, 4), p = c.north();
        core(h, c);
        put(h, ModBlocks.RELOCATION_ENERGY_CELL.get(), c.east(), c.west());
        put(h, ModBlocks.RELOCATION_INPUT_PORT.get(), p);
        h.startSequence()
                .thenWaitUntil(() -> check(h.absolutePos(c).equals(port(h, p).core()) && walked(h, c).parts(h.getLevel(), PartKind.CELL).size() == 2, "all joined"))
                .thenExecute(() -> {
                    check(walked(h, c).mirrored(h.getLevel()), "one port beside a mirrored machine leaves it mirrored");
                    var v = CoreView.build(h.getLevel(), h.absolutePos(c));
                    check(v.getInt("PortsFE") == 0 && v.getInt("PortsMB") == 0, "a port not set is no way in");
                    port(h, p).set(Type.ENERGY);
                    v = CoreView.build(h.getLevel(), h.absolutePos(c));
                    check(v.getInt("PortsFE") == 1 && v.getInt("PortsMB") == 0, "now energy has one");
                    side(h, p, Direction.UP).receiveEnergy(2_000_000, false);
                    var mine = port(h, p).view(true);
                    check(mine.getBoolean("Open") && mine.getBoolean("Joined") && mine.getInt("Type") == 1 && mine.getInt("Count") == 2 && mine.getLong("Have") == 2_000_000
                            && mine.getLong("Room") == 2L * cell(h, c.east()).getMaxEnergyStored(), "the port's screen: " + mine);
                })
                .thenIdle(1)
                .thenExecuteFor(45, () -> side(h, p, Direction.UP).receiveEnergy(400, false))
                .thenExecute(() -> check(Math.abs(port(h, p).rate() - 400) <= 25, "400 FE a tick shows as about 400: " + port(h, p).rate()))
                .thenIdle(45)
                .thenExecute(() -> check(port(h, p).rate() == 0, "and as nothing once it stops"))
                .thenSucceed();
    }

    /** A real cable of another mod (Mekanism, in every dev run), laid before the port is set, starts to fill the cells once it is. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 300)
    public static void relocation_port_takes_energy_from_another_mods_cable(GameTestHelper h) {
        Block cable = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("mekanism", "basic_universal_cable"));
        if (cable == null || cable == Blocks.AIR) {
            h.succeed();
            return;
        }
        BlockPos c = new BlockPos(5, 2, 4), p = c.west(), end = p.west(), start = end.west();
        core(h, c);
        put(h, ModBlocks.RELOCATION_ENERGY_CELL.get(), c.east());
        put(h, ModBlocks.RELOCATION_INPUT_PORT.get(), p);
        put(h, cable, end, start);
        h.setBlock(start.west(), ForgeRegistries.BLOCKS.getValue(new ResourceLocation("mekanism", "enrichment_chamber"))); // a cable takes energy only on a side something stands on
        Runnable push = () -> {
            IEnergyStorage in = side(h, start, Direction.WEST);
            if (in != null) {
                in.receiveEnergy(1_000, false);
            }
        };
        h.startSequence()
                .thenWaitUntil(() -> check(h.absolutePos(c).equals(port(h, p).core()), "the port joined"))
                .thenExecuteFor(20, push)
                .thenExecute(() -> {
                    check(cell(h, c.east()).getEnergyStored() == 0, "not set: nothing in");
                    port(h, p).set(Type.ENERGY);
                })
                .thenWaitUntil(() -> {
                    push.run();
                    check(cell(h, c.east()).getEnergyStored() > 0, "the cable fills the cell through the port");
                })
                .thenSucceed();
    }

    /** A Plasma Cable run reaches into the port only once it is set to plasma, and then fills both reservoirs alike. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 900)
    public static void relocation_port_takes_plasma_from_a_cable_run(GameTestHelper h) {
        BlockPos start = new BlockPos(1, 1, 3), end = start.east(3), p = start.east(4), c = p.east();
        h.setBlock(start, ModBlocks.PLASMA_EXTRACTOR.get());
        h.setBlock(start.above(), ModBlocks.SHATTER_TOTEM.get());
        ((com.mrgregles.bsp_core.totem.ShatterTotemBlockEntity) h.getBlockEntity(start.above()))
                .setOwner(new com.mrgregles.bsp_core.totem.TotemOwner(java.util.UUID.nameUUIDFromBytes("gametest-port".getBytes()), "Porter"));
        h.setBlock(start.east(), ModBlocks.PLASMA_INTERFACE.get());
        Block cable = ModBlocks.TOTEM_CABLES.get(TotemCableBlock.Kind.TETRIUM).get();
        put(h, cable, start.east(2), end);
        core(h, c);
        put(h, ModBlocks.RELOCATION_PLASMA_RESERVOIR.get(), c.east(), c.south());
        port(h, p, Type.ENERGY);
        var toPort = TotemCableBlock.SIDES[Direction.EAST.get3DDataValue()];
        h.startSequence()
                .thenWaitUntil(() -> check(h.absolutePos(c).equals(port(h, p).core()) && walked(h, c).parts(h.getLevel(), PartKind.RESERVOIR).size() == 2, "all joined"))
                .thenIdle(60)
                .thenExecute(() -> {
                    h.assertBlockProperty(end, toPort, false);
                    check(res(h, c.east()).stored() == 0, "set to energy it takes no plasma");
                    port(h, p).set(Type.PLASMA);
                    h.assertBlockProperty(end, toPort, true);
                })
                .thenWaitUntil(() -> check(res(h, c.east()).stored() > 0, "plasma arrives"))
                .thenExecute(() -> check(Math.abs(res(h, c.east()).stored() - res(h, c.south()).stored()) <= 1, "alike in both: " + res(h, c.east()).stored() + ", " + res(h, c.south()).stored()))
                .thenSucceed();
    }
}
