package com.mrgregles.bsp_core.gametest;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.gametest.RiftPipeGameTests.R;
import com.mrgregles.bsp_core.relocation.Backups;
import com.mrgregles.bsp_core.relocation.BlockMover;
import com.mrgregles.bsp_core.relocation.Box;
import com.mrgregles.bsp_core.relocation.RelocationHandler;
import com.mrgregles.bsp_core.relocation.RelocationHandlers;
import com.mrgregles.bsp_core.relocation.Shift;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.items.IItemHandlerModifiable;

import java.util.Collection;
import java.util.Set;

/**
 * GameTests for task RL-A9j: other mods' machines and networks cut by the edge of a region refuse the move, a mod whose handler could
 * not start keeps its blocks from moving, and what those handlers carry (a Refined Storage crafting task, a Network Card left outside,
 * an XNet Router, a powered shaft's engine). The mods' tests need the pack's jars ({@code -PwithPipes}, {@code -PwithStorage}).
 */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class RelocationEdgeGameTests {
    private static final String EMPTY = "empty";
    private static final String BATCH = "relocation_edge";
    private static final Vec3i EAST = new Vec3i(12, 0, 0);

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new GameTestAssertException(what);
        }
    }

    private static Box box(GameTestHelper h, BlockPos min, BlockPos max) {
        return Box.of(h.getLevel().dimension(), h.absolutePos(min), h.absolutePos(max));
    }

    /** Why a move of the box (relative corners) east is refused, or null. */
    private static String why(GameTestHelper h, BlockPos min, BlockPos max) {
        return BlockMover.refusal(h.getLevel(), box(h, min, max), EAST);
    }

    private static void cut(GameTestHelper h, BlockPos min, BlockPos max, String what) {
        String why = why(h, min, max);
        check(why != null && why.contains(what) && why.contains("cut by the edge"), what + " cut by the edge refuses: " + why);
    }

    private static void whole(GameTestHelper h, BlockPos min, BlockPos max) {
        String why = why(h, min, max);
        check(why == null, "all of it may go: " + why);
    }

    private static BlockMover move(GameTestHelper h, BlockPos min, BlockPos max) {
        return BlockMover.start(h.getLevel(), box(h, min, max), EAST, 64, "gametest", null);
    }

    private static void moved(BlockMover m) {
        check(m != null && m.finished(), "still moving");
        check(m.phase() == BlockMover.Phase.DONE && m.handlerErrors().isEmpty(), "the move finished: " + (m.refusal() != null ? m.refusal() : m.handlerErrors()));
    }

    /** A handler that cannot start: its mod's blocks refuse, others do not (asked and undone within one tick). */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 40)
    public static void relocation_a_mod_whose_handler_cannot_start_stays(GameTestHelper h) {
        BlockPos at = new BlockPos(3, 2, 3);
        h.setBlock(at, Blocks.OAK_PLANKS);
        whole(h, at, at);
        RelocationHandlers.start("GameTest", () -> {
            throw new IllegalStateException("a GameTest's handler that cannot start");
        }, "minecraft");
        try {
            String why = why(h, at, at);
            check(why != null && why.contains("minecraft:oak_planks") && why.contains("cannot move yet"), "a block of that mod refuses: " + why);
            h.setBlock(at, com.mrgregles.bsp_core.registry.ModBlocks.LANDING_BEACON.get());
            why = why(h, at, at);
            check(why == null || !why.contains("cannot move yet"), "another mod's does not: " + why);
        } finally {
            RelocationHandlers.startedAfterAllForTest("GameTest");
        }
        h.setBlock(at, Blocks.OAK_PLANKS);
        whole(h, at, at);
        h.succeed();
    }

    /** A handler that fails while looking refuses, and the server goes on (asked and undone within one tick). */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 40)
    public static void relocation_a_handler_that_fails_to_look_refuses(GameTestHelper h) {
        boolean[] fail = {true};
        RelocationHandlers.register(new RelocationHandler() {
            @Override
            public String name() {
                return "GameTest Looker";
            }

            @Override
            public String refusal(ServerLevel level, Box from, Box to) {
                if (fail[0]) {
                    throw new IllegalStateException("a GameTest's handler that cannot look");
                }
                return null;
            }
        });
        BlockPos at = new BlockPos(3, 2, 3);
        String why;
        try {
            why = why(h, at, at);
        } finally {
            fail[0] = false; // it stays registered, silent
        }
        check(why != null && why.contains("GameTest Looker"), "it refuses: " + why);
        whole(h, at, at);
        h.succeed();
    }

    // ------------------------------------------------------------------ Refined Storage

    private static Object rs(GameTestHelper h, String manager) {
        return R.call(R.callStatic(R.cls("com.refinedmods.refinedstorage.apiimpl.API"), "instance"), manager, h.getLevel());
    }

    private static Object rsNode(GameTestHelper h, BlockPos rel) {
        return R.call(rs(h, "getNetworkNodeManager"), "getNode", h.absolutePos(rel));
    }

    private static Object rsNetwork(GameTestHelper h, BlockPos rel) {
        return R.call(rs(h, "getNetworkManager"), "getNetwork", h.absolutePos(rel));
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public static void relocation_refined_storage_network_cut_by_the_edge_refuses(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_refined_storage_network_cut_by_the_edge_refuses", "refinedstorage")) {
            return;
        }
        ServerPlayer p = MockPlayers.serverPlayer(h, GameType.CREATIVE);
        BlockPos c = new BlockPos(2, 2, 2), a = c.east(), b = a.east();
        h.setBlock(c, RiftPipeGameTests.block("refinedstorage:creative_controller"));
        RiftPipeGameTests.placeAs(h, p, "refinedstorage:cable", h.absolutePos(a), h.absolutePos(c));
        RiftPipeGameTests.placeAs(h, p, "refinedstorage:cable", h.absolutePos(b), h.absolutePos(a));
        h.succeedWhen(() -> {
            check(rsNode(h, b) != null && R.call(rsNode(h, b), "getNetwork") != null, "the cables are in the network");
            cut(h, c, a, "Refined Storage network");
            cut(h, b, b, "Refined Storage network");
            whole(h, c, b);
        });
    }

    /** A crafting task with an item taken in is still there at the landing, and cancelling it gives the item back to the network. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_refined_storage_crafting_task_goes_with_its_items(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_refined_storage_crafting_task_goes_with_its_items", "refinedstorage")) {
            return;
        }
        ServerPlayer p = MockPlayers.serverPlayer(h, GameType.CREATIVE);
        BlockPos c = new BlockPos(2, 2, 2), store = c.south(), crafter = c.east();
        h.setBlock(c, RiftPipeGameTests.block("refinedstorage:creative_controller"));
        RiftPipeGameTests.placeAs(h, p, "refinedstorage:1k_storage_block", h.absolutePos(store), h.absolutePos(c));
        RiftPipeGameTests.placeAs(h, p, "refinedstorage:crafter", h.absolutePos(crafter), h.absolutePos(c));
        Class<?> item = R.cls("com.refinedmods.refinedstorage.item.PatternItem");
        ItemStack pattern = new ItemStack(RiftPipeGameTests.item("refinedstorage:pattern"));
        R.callStatic(item, "setToCurrentVersion", pattern);
        R.callStatic(item, "setProcessing", pattern, true); // nothing makes the diamond: the task waits with its cobblestone
        R.callStatic(item, "setInputSlot", pattern, 0, new ItemStack(Items.COBBLESTONE));
        R.callStatic(item, "setOutputSlot", pattern, 0, new ItemStack(Items.DIAMOND));
        ((IItemHandlerModifiable) R.call(rsNode(h, crafter), "getPatternInventory")).setStackInSlot(0, pattern);
        Object perform = R.enumValue("com.refinedmods.refinedstorage.api.util.Action", "PERFORM");
        BlockMover[] m = new BlockMover[1];
        h.startSequence()
                .thenWaitUntil(() -> {
                    Object net = rsNetwork(h, c);
                    check(net != null && (Boolean) R.call(net, "canRun"), "the network runs");
                    check(!((Collection<?>) R.call(R.call(net, "getCraftingManager"), "getPatterns")).isEmpty(), "it knows the pattern");
                    if (cobble(net) < 1) {
                        R.call(net, "insertItem", new ItemStack(Items.COBBLESTONE), 1, perform);
                    }
                    check(cobble(net) == 1, "a cobblestone goes in");
                })
                .thenExecute(() -> {
                    Object crafting = R.call(rsNetwork(h, c), "getCraftingManager");
                    Object result = R.call(crafting, "create", new ItemStack(Items.DIAMOND), 1);
                    check((Boolean) R.call(result, "isOk"), "the task can be made: " + R.call(result, "getType"));
                    R.call(crafting, "start", R.call(result, "getTask"));
                })
                .thenWaitUntil(() -> check(tasks(rsNetwork(h, c)).size() == 1 && cobble(rsNetwork(h, c)) == 0, "the task takes the cobblestone in"))
                .thenExecute(() -> m[0] = move(h, new BlockPos(1, 2, 1), new BlockPos(4, 3, 4)))
                .thenWaitUntil(() -> moved(m[0]))
                .thenIdle(30)
                .thenExecute(() -> {
                    Object net = rsNetwork(h, c.offset(EAST));
                    check(net != null && (Boolean) R.call(net, "canRun"), "the network runs at the landing");
                    check(tasks(net).size() == 1, "its task goes on: " + tasks(net).size());
                    R.call(R.call(net, "getCraftingManager"), "cancel", R.call(tasks(net).iterator().next(), "getId"));
                })
                .thenWaitUntil(() -> check(cobble(rsNetwork(h, c.offset(EAST))) == 1 && tasks(rsNetwork(h, c.offset(EAST))).isEmpty(),
                        "cancelled, it gives the cobblestone back: " + cobble(rsNetwork(h, c.offset(EAST)))))
                .thenExecute(() -> Backups.forget(h.getLevel().getServer(), m[0].id))
                .thenSucceed();
    }

    private static Collection<?> tasks(Object net) {
        return (Collection<?>) R.call(R.call(net, "getCraftingManager"), "getTasks");
    }

    private static int cobble(Object net) {
        int n = 0;
        for (Object s : RiftPipeGameTests.rsList(net, "getItemStorageCache")) {
            n += ((ItemStack) s).is(Items.COBBLESTONE) ? ((ItemStack) s).getCount() : 0;
        }
        return n;
    }

    /** A Network Transmitter outside the box keeps reaching the Receiver that moved; one naming another place keeps its own. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 300)
    public static void relocation_a_network_card_left_outside_follows_the_receiver(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_a_network_card_left_outside_follows_the_receiver", "refinedstorage")) {
            return;
        }
        ServerPlayer p = MockPlayers.serverPlayer(h, GameType.CREATIVE);
        BlockPos sender = new BlockPos(1, 2, 1), other = new BlockPos(1, 2, 7), receiver = new BlockPos(5, 2, 4), elsewhere = new BlockPos(9, 2, 9);
        for (BlockPos b : new BlockPos[] {sender, other, receiver}) {
            h.setBlock(b.below(), Blocks.STONE);
        }
        RiftPipeGameTests.placeAs(h, p, "refinedstorage:network_transmitter", h.absolutePos(sender), h.absolutePos(sender.below()));
        RiftPipeGameTests.placeAs(h, p, "refinedstorage:network_transmitter", h.absolutePos(other), h.absolutePos(other.below()));
        RiftPipeGameTests.placeAs(h, p, "refinedstorage:network_receiver", h.absolutePos(receiver), h.absolutePos(receiver.below()));
        card(h, sender, receiver);
        card(h, other, elsewhere);
        check(h.absolutePos(receiver).equals(R.get(rsNode(h, sender), "receiver")), "the transmitter names the receiver");
        BlockMover m = move(h, new BlockPos(4, 2, 3), new BlockPos(6, 3, 5));
        h.succeedWhen(() -> {
            moved(m);
            check(h.absolutePos(receiver.offset(EAST)).equals(R.get(rsNode(h, sender), "receiver")), "it names the receiver's new place: " + R.get(rsNode(h, sender), "receiver"));
            check(h.absolutePos(elsewhere).equals(R.get(rsNode(h, other), "receiver")), "the other keeps its own");
            Backups.forget(h.getLevel().getServer(), m.id);
        });
    }

    private static void card(GameTestHelper h, BlockPos transmitter, BlockPos receiver) {
        ItemStack card = new ItemStack(RiftPipeGameTests.item("refinedstorage:network_card"));
        BlockPos r = h.absolutePos(receiver);
        CompoundTag t = card.getOrCreateTag();
        t.putInt("ReceiverX", r.getX());
        t.putInt("ReceiverY", r.getY());
        t.putInt("ReceiverZ", r.getZ());
        t.putString("Dimension", h.getLevel().dimension().location().toString());
        ((IItemHandlerModifiable) R.call(rsNode(h, transmitter), "getNetworkCard")).setStackInSlot(0, card);
    }

    // ------------------------------------------------------------------ Create

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public static void relocation_create_shafts_cut_by_the_edge_refuse(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_create_shafts_cut_by_the_edge_refuse", "create")) {
            return;
        }
        BlockPos motor = new BlockPos(2, 2, 3), a = motor.east(), b = a.east();
        BlockState m0 = RiftPipeGameTests.block("create:creative_motor").defaultBlockState();
        h.setBlock(motor, m0.hasProperty(BlockStateProperties.FACING) ? m0.setValue(BlockStateProperties.FACING, Direction.EAST) : m0);
        BlockState shaft = RiftPipeGameTests.block("create:shaft").defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.X);
        h.setBlock(a, shaft);
        h.setBlock(b, shaft);
        h.succeedWhen(() -> {
            check((Float) R.call(h.getBlockEntity(b), "getSpeed") != 0, "the shafts turn");
            cut(h, a, b, "turning blocks"); // turned from outside
            cut(h, motor, a, "turning blocks"); // turns what is outside
            whole(h, motor, b);
        });
    }

    /** Part 58: a Create belt between two shafts is one: cut by the edge it refuses, whole it may go. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public static void relocation_create_belt_cut_by_the_edge_refuses(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_create_belt_cut_by_the_edge_refuses", "create")) {
            return;
        }
        BlockPos a = new BlockPos(2, 2, 3), b = new BlockPos(6, 2, 3);
        BlockState shaft = RiftPipeGameTests.block("create:shaft").defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.Z);
        h.setBlock(a, shaft);
        h.setBlock(b, shaft);
        h.runAtTickTime(2, () -> R.callStatic(R.cls("com.simibubi.create.content.kinetics.belt.item.BeltConnectorItem"), "createBelts",
                h.getLevel(), h.absolutePos(a), h.absolutePos(b)));
        h.succeedWhen(() -> {
            check(h.getTick() > 6 && h.getBlockState(a.east(2)).is(RiftPipeGameTests.block("create:belt")), "a belt runs between the shafts");
            cut(h, a, a.east(2), "");
            cut(h, a.east(3), b, "");
            whole(h, a, b);
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public static void relocation_create_tank_cut_by_the_edge_refuses(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_create_tank_cut_by_the_edge_refuses", "create")) {
            return;
        }
        BlockPos low = new BlockPos(3, 2, 3), high = low.above();
        h.setBlock(low, RiftPipeGameTests.block("create:fluid_tank"));
        h.setBlock(high, RiftPipeGameTests.block("create:fluid_tank"));
        h.succeedWhen(() -> {
            check(R.call(h.getBlockEntity(low), "getController").equals(R.call(h.getBlockEntity(high), "getController")), "the two join");
            cut(h, low, low, "Fluid Tank");
            cut(h, high, high, "Fluid Tank");
            whole(h, low, high);
        });
    }

    /** A chain between two conveyors, and a powered shaft whose engine stays (both set by hand and asked within the tick). */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 40)
    @SuppressWarnings("unchecked")
    public static void relocation_create_chain_and_engine_cut_by_the_edge_refuse(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_create_chain_and_engine_cut_by_the_edge_refuse", "create")) {
            return;
        }
        BlockPos a = new BlockPos(2, 2, 2), b = new BlockPos(8, 2, 2);
        h.setBlock(a, RiftPipeGameTests.block("create:chain_conveyor"));
        h.setBlock(b, RiftPipeGameTests.block("create:chain_conveyor"));
        ((Set<BlockPos>) R.get(h.getBlockEntity(a), "connections")).add(h.absolutePos(b).subtract(h.absolutePos(a)));
        ((Set<BlockPos>) R.get(h.getBlockEntity(b), "connections")).add(h.absolutePos(a).subtract(h.absolutePos(b)));
        R.call(h.getBlockEntity(a), "prepareStats"); // as its first tick does
        R.call(h.getBlockEntity(b), "prepareStats");
        cut(h, a, a.east(2), "chain");
        whole(h, a, b);
        h.setBlock(a, Blocks.AIR);
        h.setBlock(b, Blocks.AIR);
        BlockPos shaft = new BlockPos(3, 2, 6);
        h.setBlock(shaft, RiftPipeGameTests.block("create:powered_shaft"));
        R.set(h.getBlockEntity(shaft), "enginePos", h.absolutePos(shaft.above(2)).subtract(h.absolutePos(shaft)));
        cut(h, shaft, shaft.above(), "steam engine");
        whole(h, shaft, shaft.above(2));
        h.setBlock(shaft, Blocks.AIR);
        h.succeed();
    }

    /** A powered shaft counts its engine's place from itself: a box round the world's middle does not change it; a source there does follow. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 40)
    public static void relocation_create_engine_place_is_not_rewritten(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_create_engine_place_is_not_rewritten", "create")) {
            return;
        }
        BlockPos near = new BlockPos(0, 2, 0);
        CompoundTag t = new CompoundTag();
        t.putString("id", "create:powered_shaft");
        t.put("EnginePos", NbtUtils.writeBlockPos(near));
        t.put("Source", NbtUtils.writeBlockPos(near));
        Shift s = new Shift(new Box(Level.OVERWORLD, new BlockPos(-5, 0, -5), new BlockPos(5, 10, 5)), new BlockPos(100, 0, 0), null, true, false);
        RelocationHandlers.rewrite(h.getLevel(), RiftPipeGameTests.block("create:powered_shaft").defaultBlockState(), t, s);
        check(NbtUtils.readBlockPos(t.getCompound("EnginePos")).equals(near), "the engine's place stays: " + t);
        check(NbtUtils.readBlockPos(t.getCompound("Source")).equals(near.offset(100, 0, 0)), "the source's follows: " + t);
        h.succeed();
    }

    /** An item's size and offset (RFTools' Shape Card: dimX/Y/Z, offsetX/Y/Z) are no places: a box round the world's middle leaves them, and a place beside them follows. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 40)
    public static void relocation_an_items_size_is_not_rewritten(GameTestHelper h) {
        CompoundTag card = new CompoundTag();
        for (String k : new String[]{"dim", "offset", "selected"}) {
            card.putInt(k + "X", 3);
            card.putInt(k + "Y", 4);
            card.putInt(k + "Z", 2);
        }
        CompoundTag item = new CompoundTag();
        item.putString("id", "rftoolsbuilder:shape_card_quarry");
        item.putByte("Count", (byte) 1);
        item.put("tag", card);
        CompoundTag chest = new CompoundTag();
        net.minecraft.nbt.ListTag items = new net.minecraft.nbt.ListTag();
        items.add(item);
        chest.put("Items", items);
        Shift s = new Shift(new Box(Level.OVERWORLD, new BlockPos(-5, 0, -5), new BlockPos(5, 10, 5)), new BlockPos(100, 0, 0), null, true, false);
        com.mrgregles.bsp_core.relocation.PositionRewrite.items(chest, s);
        check(card.getInt("dimX") == 3 && card.getInt("offsetX") == 3, "the card's size and offset stay: " + card);
        check(card.getInt("selectedX") == 103, "the place it is set to follows: " + card);
        h.succeed();
    }

    // ------------------------------------------------------------------ Mekanism

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public static void relocation_mekanism_machine_cut_by_the_edge_refuses(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_mekanism_machine_cut_by_the_edge_refuses", "mekanism")) {
            return;
        }
        BlockPos miner = new BlockPos(4, 2, 4);
        h.setBlock(miner, RiftPipeGameTests.block("mekanism:digital_miner"));
        Object bounds = R.callStatic(R.cls("mekanism.common.block.attribute.Attribute"), "get", h.getBlockState(miner).getBlock(),
                R.cls("mekanism.common.block.attribute.AttributeHasBounding"));
        R.call(bounds, "placeBoundingBlocks", h.getLevel(), h.absolutePos(miner), h.getBlockState(miner));
        cut(h, miner, miner, "Mekanism machine"); // the machine without its other blocks
        cut(h, new BlockPos(1, 3, 1), new BlockPos(7, 6, 7), "Mekanism machine"); // its upper blocks without it
        whole(h, new BlockPos(1, 2, 1), new BlockPos(7, 6, 7));
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public static void relocation_mekanism_multiblock_cut_by_the_edge_refuses(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_mekanism_multiblock_cut_by_the_edge_refuses", "mekanism")) {
            return;
        }
        BlockPos o = new BlockPos(2, 2, 2), valve = o.offset(1, 1, 0);
        for (BlockPos p : BlockPos.betweenClosed(o, o.offset(2, 2, 2))) {
            if (!p.equals(o.offset(1, 1, 1))) {
                h.setBlock(p, RiftPipeGameTests.block(p.equals(valve) ? "mekanism:dynamic_valve" : "mekanism:dynamic_tank"));
            }
        }
        h.succeedWhen(() -> {
            check((Boolean) R.call(R.call(h.getBlockEntity(valve), "getMultiblock"), "isFormed"), "the tank forms");
            cut(h, o, o.offset(1, 2, 2), "Mekanism multiblock");
            whole(h, o, o.offset(2, 2, 2));
        });
    }

    // ------------------------------------------------------------------ XNet

    private static Object blob(GameTestHelper h) {
        return R.call(R.callStatic(R.cls("mcjty.xnet.multiblock.XNetBlobData"), "get", h.getLevel()), "getWorldBlob", h.getLevel());
    }

    /** The network made by the block at {@code rel}, or null. */
    private static Object made(GameTestHelper h, BlockPos rel) {
        for (Object id : (Collection<?>) R.call(blob(h), "getNetworksAt", h.absolutePos(rel))) {
            if (h.absolutePos(rel).equals(R.call(blob(h), "getProviderPosition", id))) {
                return id;
            }
        }
        return null;
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 300)
    public static void relocation_xnet_router_keeps_its_network(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_xnet_router_keeps_its_network", "xnet")) {
            return;
        }
        ServerPlayer p = MockPlayers.serverPlayer(h, GameType.CREATIVE);
        BlockPos router = new BlockPos(3, 2, 3);
        h.setBlock(router.below(), Blocks.STONE);
        RiftPipeGameTests.placeAs(h, p, "xnet:router", h.absolutePos(router), h.absolutePos(router.below()));
        Object id = made(h, router);
        check(id != null, "a placed router makes a network");
        BlockMover m = move(h, new BlockPos(2, 2, 2), new BlockPos(4, 3, 4));
        h.succeedWhen(() -> {
            moved(m);
            check(id.equals(made(h, router.offset(EAST))), "the router at the landing gives the same network: " + made(h, router.offset(EAST)));
            check(made(h, router) == null, "the old place gives none");
            Backups.forget(h.getLevel().getServer(), m.id);
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 100)
    public static void relocation_xnet_network_cut_by_the_edge_refuses(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_xnet_network_cut_by_the_edge_refuses", "xnet")) {
            return;
        }
        ServerPlayer p = MockPlayers.serverPlayer(h, GameType.CREATIVE);
        BlockPos chest = new BlockPos(2, 2, 3), connector = chest.east(), controller = connector.east();
        h.setBlock(chest, Blocks.CHEST);
        RiftPipeGameTests.placeAs(h, p, "xnet:connector_red", h.absolutePos(connector), h.absolutePos(chest));
        RiftPipeGameTests.placeAs(h, p, "xnet:controller", h.absolutePos(controller), h.absolutePos(connector));
        cut(h, controller, controller, "XNet network");
        cut(h, chest, connector, "XNet network");
        whole(h, chest, controller);
        h.succeed();
    }

    // ------------------------------------------------------------------ Integrated Dynamics

    private static Object idNetwork(GameTestHelper h, BlockPos rel) {
        Object lazy = R.callStatic(R.cls("org.cyclops.integrateddynamics.core.helper.NetworkHelpers"), "getNetwork", h.getLevel(), h.absolutePos(rel), null);
        return ((LazyOptional<?>) lazy).orElse(null);
    }

    /** A network cut by the edge refuses; and one move's landing does not forget where another's network began. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public static void relocation_integrated_dynamics_network_cut_by_the_edge_refuses(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_integrated_dynamics_network_cut_by_the_edge_refuses", "integrateddynamics")) {
            return;
        }
        BlockPos a = new BlockPos(2, 2, 3), b = a.east(), c = b.east(), other = new BlockPos(3, 2, 7);
        for (BlockPos p : new BlockPos[] {a, b, c, other}) {
            h.setBlock(p, RiftPipeGameTests.block("integrateddynamics:cable"));
        }
        h.startSequence()
                .thenWaitUntil(() -> check(idNetwork(h, a) != null && idNetwork(h, a) == idNetwork(h, c) && idNetwork(h, other) != null, "the cables form their networks"))
                .thenExecute(() -> {
                    cut(h, a, b, "Integrated Dynamics network");
                    whole(h, a, c);
                    RelocationHandler ours = RelocationHandlers.all().stream().filter(x -> x.name().equals("Integrated Dynamics")).findFirst().orElseThrow();
                    ServerLevel level = h.getLevel();
                    Box one = box(h, a, c), two = box(h, other, other);
                    for (BlockPos p : new BlockPos[] {a, b, c, other}) {
                        ours.beforeRemove(level, h.absolutePos(p), h.getBlockEntity(p));
                    }
                    check(!ours.note(level, one).isEmpty() && !ours.note(level, two).isEmpty(), "both beginnings are noted");
                    ours.moved(level, new Shift(two, new BlockPos(12, 0, 0), null, true, false));
                    check(!ours.note(level, one).isEmpty() && ours.note(level, two).isEmpty(), "the move that ended drops its own only");
                    ours.forgotten(level.dimension(), one);
                    check(ours.note(level, one).isEmpty(), "a forgotten move's is dropped");
                    for (BlockPos p : new BlockPos[] {a, b, c, other}) {
                        h.setBlock(p, Blocks.AIR);
                    }
                })
                .thenSucceed();
    }

    // ------------------------------------------------------------------ storage controllers

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public static void relocation_sophisticated_storage_cut_by_the_edge_refuses(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_sophisticated_storage_cut_by_the_edge_refuses", "sophisticatedstorage")) {
            return;
        }
        ServerPlayer p = MockPlayers.serverPlayer(h, GameType.CREATIVE);
        BlockPos controller = new BlockPos(2, 2, 3), barrel = controller.east();
        h.setBlock(controller.below(), Blocks.STONE);
        h.setBlock(barrel.below(), Blocks.STONE);
        RiftPipeGameTests.placeAs(h, p, "sophisticatedstorage:controller", h.absolutePos(controller), h.absolutePos(controller.below()));
        RiftPipeGameTests.placeAs(h, p, "sophisticatedstorage:barrel", h.absolutePos(barrel), h.absolutePos(barrel.below()));
        storageCut(h, controller, barrel);
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public static void relocation_functional_storage_cut_by_the_edge_refuses(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_functional_storage_cut_by_the_edge_refuses", "functionalstorage")) {
            return;
        }
        BlockPos controller = new BlockPos(2, 2, 3), drawer = controller.east(3);
        h.setBlock(controller, RiftPipeGameTests.block("functionalstorage:storage_controller"));
        h.setBlock(drawer, RiftPipeGameTests.block("functionalstorage:oak_1"));
        R.call(h.getBlockEntity(controller), "addConnectedDrawers", R.enumValue("com.buuz135.functionalstorage.item.LinkingToolItem$ActionMode", "ADD"),
                new BlockPos[] {h.absolutePos(drawer)});
        storageCut(h, controller, drawer);
    }

    /** Either end alone refuses; both go; a link to a place where nothing stands any more does not hold the controller. */
    private static void storageCut(GameTestHelper h, BlockPos controller, BlockPos storage) {
        h.startSequence()
                .thenIdle(5)
                .thenExecute(() -> {
                    cut(h, controller, controller, "storage network");
                    cut(h, storage, storage, "storage network");
                    whole(h, controller, storage);
                    h.getLevel().removeBlockEntity(h.absolutePos(storage)); // gone without a word to its controller, whose link stays
                    h.setBlock(storage, Blocks.AIR);
                    whole(h, controller, controller);
                })
                .thenSucceed();
    }
}
