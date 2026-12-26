package com.mrgregles.bsp_core.gametest;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.gametest.RiftPipeGameTests.R;
import com.mrgregles.bsp_core.machine.TotemForgeBlockEntity;
import com.mrgregles.bsp_core.machine.TotemForgeLedger;
import com.mrgregles.bsp_core.registry.ModBlocks;
import com.mrgregles.bsp_core.relocation.Backups;
import com.mrgregles.bsp_core.relocation.BlockMover;
import com.mrgregles.bsp_core.relocation.Box;
import com.mrgregles.bsp_core.relocation.Restorer;
import com.mrgregles.bsp_core.relocation.RollbackPreview;
import com.mrgregles.bsp_core.vault.CoinVaultBlockEntity;
import com.mrgregles.bsp_core.vault.VaultLedger;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Vec3i;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * GameTests for Compact Machines in a full rollback (FR-6g), against the pack's own mod ({@code -PwithCm}; without it they pass as
 * skipped): a base's machine is linked to its room again, and what is inside the room, and the rooms that one leads to, goes back too.
 */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class RelocationCompactRollbackGameTests {
    private static final String EMPTY = "empty";
    private static final String BATCH = "relocation_cm_rollback";
    private static final Vec3i EAST = new Vec3i(12, 0, 0);
    private static final BlockPos MIN = new BlockPos(1, 1, 1), MAX = new BlockPos(5, 4, 3);
    private static final BlockPos MACHINE = new BlockPos(2, 2, 2), CHEST = new BlockPos(4, 2, 2), FAR = new BlockPos(8, 2, 7);

    /** The mod forces and lets go of its rooms' chunks itself, so a test holds them its own way. */
    private static final net.minecraft.server.level.TicketType<Integer> KEEP = net.minecraft.server.level.TicketType.create("bsp_core_cm_test", Integer::compare);

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new GameTestAssertException(what);
        }
    }

    private static MinecraftServer server(GameTestHelper h) {
        return h.getLevel().getServer();
    }

    @SuppressWarnings("unchecked")
    private static ServerLevel world(GameTestHelper h) {
        try {
            return server(h).getLevel((ResourceKey<Level>) R.cls("dev.compactmods.machines.api.dimension.CompactDimension").getField("LEVEL_KEY").get(null));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Object graph(ServerLevel level) {
        return R.callStatic(R.cls("dev.compactmods.machines.machine.graph.DimensionMachineGraph"), "forDimension", level);
    }

    private static Object data(GameTestHelper h) {
        return R.callStatic(R.cls("dev.compactmods.machines.room.data.CompactRoomData"), "get", world(h));
    }

    /** A new room with walls, kept in memory while a test works in it. */
    private static ChunkPos room(GameTestHelper h) {
        ChunkPos room = (ChunkPos) R.callStatic(R.cls("dev.compactmods.machines.room.Rooms"), "createNew", server(h),
                R.enumValue("dev.compactmods.machines.api.room.RoomSize", "NORMAL"), UUID.randomUUID());
        check(room != null, "a room is made");
        return room;
    }

    private static BlockPos centre(GameTestHelper h, ChunkPos room) {
        return (BlockPos) R.call(((Optional<?>) R.call(data(h), "forRoom", room)).orElseThrow(), "getCenter");
    }

    private static void keep(GameTestHelper h, boolean on, ChunkPos... rooms) {
        for (ChunkPos r : rooms) {
            world(h).setChunkForced(r.x + 1, r.z, on); // a world with no player and no forced chunk stops ticking after 300 ticks
            if (on) {
                world(h).getChunkSource().addRegionTicket(KEEP, r, 2, 0);
            } else {
                world(h).getChunkSource().removeRegionTicket(KEEP, r, 2, 0);
            }
        }
    }

    private static void in(GameTestHelper h, ChunkPos... rooms) {
        for (ChunkPos r : rooms) {
            check(world(h).getChunkSource().getChunkNow(r.x, r.z) != null && world(h).areEntitiesLoaded(r.toLong()) && world(h).isPositionEntityTicking(centre(h, r)), "the room is not in yet");
        }
    }

    private static Optional<?> leads(ServerLevel level, BlockPos machine) {
        return (Optional<?>) R.call(graph(level), "getConnectedRoom", machine);
    }

    private static void machine(ServerLevel level, BlockPos at, ChunkPos room) {
        level.setBlock(at, RiftPipeGameTests.block("compactmachines:machine_normal").defaultBlockState(), 3);
        R.call(graph(level), "connectMachineToRoom", at, room);
        R.call(level.getBlockEntity(at), "syncConnectedRoom");
    }

    private static Container chest(ServerLevel level, BlockPos at) {
        check(level.getBlockEntity(at) instanceof Container, "a chest at " + at.toShortString());
        return (Container) level.getBlockEntity(at);
    }

    private static Container chest(ServerLevel level, BlockPos at, ItemStack in) {
        level.setBlock(at, Blocks.CHEST.defaultBlockState(), 3);
        chest(level, at).setItem(0, in);
        return chest(level, at);
    }

    /** Every block of the rooms, walls too, with its data. */
    private static Map<BlockPos, String> picture(GameTestHelper h, ChunkPos... rooms) {
        Map<BlockPos, String> out = new HashMap<>();
        for (ChunkPos r : rooms) {
            BlockPos c = centre(h, r);
            for (BlockPos p : BlockPos.betweenClosed(c.offset(-5, -5, -5), c.offset(5, 5, 5))) {
                BlockEntity be = world(h).getBlockEntity(p);
                out.put(p.immutable(), world(h).getBlockState(p) + (be == null ? "" : " " + be.saveWithFullMetadata()));
            }
        }
        return out;
    }

    private static void same(Map<BlockPos, String> was, Map<BlockPos, String> now, String when) {
        was.forEach((p, w) -> check(w.equals(now.get(p)), when + ", at " + p.toShortString() + " in the room: " + now.get(p) + ", was " + w));
    }

    private static Object machineAt(ServerLevel level, BlockPos abs) {
        try {
            return R.cls("dev.compactmods.machines.location.LevelBlockPosition").getConstructor(ResourceKey.class, BlockPos.class).newInstance(level.dimension(), abs);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Object tunnels(GameTestHelper h, ChunkPos room) {
        return R.callStatic(R.cls("dev.compactmods.machines.tunnel.graph.TunnelConnectionGraph"), "forRoom", world(h), room);
    }

    private static List<?> bound(GameTestHelper h, ChunkPos room) {
        return ((Stream<?>) R.call(tunnels(h, room), "tunnels")).map(t -> List.of(R.call(t, "location"), R.call(t, "machine"), R.call(t, "side"))).toList();
    }

    private static void tunnel(GameTestHelper h, ChunkPos room, BlockPos at, Object machine) {
        Object type = R.call(R.getStatic(R.cls("dev.compactmods.machines.tunnel.Tunnels"), "ITEM_TUNNEL_DEF"), "get");
        R.call(tunnels(h, room), "registerTunnel", at, type, machine, Direction.NORTH);
        world(h).setBlock(at, RiftPipeGameTests.block("compactmachines:tunnel_wall").defaultBlockState(), 2);
        R.set(world(h).getBlockEntity(at), "tunnelType", type);
        R.set(world(h).getBlockEntity(at), "connectedMachine", machine);
        CompoundTag t = world(h).getBlockEntity(at).saveWithFullMetadata(); // with three coal on their way through it
        CompoundTag items = new net.minecraftforge.items.ItemStackHandler(net.minecraft.core.NonNullList.of(ItemStack.EMPTY, new ItemStack(Items.COAL, 3), ItemStack.EMPTY)).serializeNBT();
        t.put("tunnel_data", new CompoundTag());
        t.getCompound("tunnel_data").put("items", items);
        world(h).getBlockEntity(at).load(t);
    }

    private static List<Cow> cows(GameTestHelper h, ChunkPos room) {
        return world(h).getEntitiesOfClass(Cow.class, new AABB(centre(h, room)).inflate(6), Entity::isAlive);
    }

    private static Cow cow(GameTestHelper h, BlockPos at) {
        Cow cow = EntityType.COW.create(world(h));
        cow.setNoAi(true);
        cow.setPersistenceRequired();
        cow.setPos(Vec3.atBottomCenterOf(at));
        world(h).addFreshEntity(cow);
        return cow;
    }

    private static BlockMover jump(GameTestHelper h) {
        return BlockMover.start(h.getLevel(), Box.of(h.getLevel().dimension(), h.absolutePos(MIN), h.absolutePos(MAX)), EAST, 8, "gametest", null);
    }

    private static void jumped(BlockMover m) {
        check(m != null && m.finished(), "still moving");
        check(m.phase() == BlockMover.Phase.DONE && m.handlerErrors().isEmpty(), "the move finished: " + m.refusal() + " " + m.handlerErrors());
    }

    private static Restorer run(GameTestHelper h, String id, boolean undo) {
        try {
            return undo ? Restorer.undo(server(h), id, 8, "gametest", false, null) : Restorer.rollback(server(h), id, 8, "gametest", false, null);
        } catch (IOException e) {
            throw new GameTestAssertException("backup unreadable: " + e);
        }
    }

    private static void ran(Restorer r) {
        check(r != null && r.finished(), "still running");
        check(r.phase() == Restorer.Phase.DONE && r.handlerErrors().isEmpty(), "it finished: " + r.gaveUp() + " " + r.handlerErrors());
    }

    private static void cleanUp(GameTestHelper h, String id, ChunkPos... rooms) {
        for (BlockPos p : new BlockPos[] {MACHINE, CHEST, FAR}) {
            if (h.getBlockEntity(p) instanceof Container c) {
                c.clearContent();
            }
            h.setBlock(p, Blocks.AIR);
        }
        for (ChunkPos r : rooms) {
            cows(h, r).forEach(Entity::discard);
        }
        keep(h, false, rooms);
        Backups.forget(server(h), id);
    }

    @GameTest(template = EMPTY, batch = BATCH + "_1", timeoutTicks = 3000)
    public static void relocation_rollback_brings_compact_rooms_back(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_rollback_brings_compact_rooms_back", "compactmachines")) {
            return;
        }
        RelocationTestTeams.roof(h);
        ServerLevel w = world(h), level = h.getLevel();
        ChunkPos a = room(h), b = room(h), c = room(h);
        ChunkPos[] all = {a, b, c};
        keep(h, true, all);
        BlockPos ca = centre(h, a), cb = centre(h, b), cc = centre(h, c);
        BlockPos floor = ca.below(3), chestA = ca.offset(2, -2, 2), nested = ca.offset(-2, -2, 2), stone = ca.offset(0, -2, 0), added = ca.offset(2, -2, -2), wall = ca.offset(0, 0, -4),
                chestB = cb.offset(1, -2, 1), loop = cb.offset(-1, -2, 1), chestC = cc.offset(1, -2, 1);
        BlockPos home = h.absolutePos(MACHINE), there = h.absolutePos(MACHINE.offset(EAST)), far = h.absolutePos(FAR);
        Map<BlockPos, String> before = new HashMap<>(), looted = new HashMap<>();
        BlockMover[] m = new BlockMover[1];
        Restorer[] r = new Restorer[1];
        RollbackPreview[] p = new RollbackPreview[1];
        UUID[] cow = new UUID[1];
        ItemStack[] taken = new ItemStack[1];
        ServerPlayer player = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        h.startSequence().thenWaitUntil(() -> in(h, all)).thenExecute(() -> {
            machine(level, home, a);
            machine(level, far, a); // another machine, that is not the base's, leads to the same room
            chest(w, chestA, new ItemStack(Items.DIAMOND, 40));
            machine(w, nested, b); // a room in the room, and that one leads back to the first
            machine(w, loop, a);
            chest(w, chestB, new ItemStack(Items.GOLD_INGOT, 30));
            chest(w, chestC, new ItemStack(Items.EMERALD, 20));
            w.setBlock(stone, Blocks.STONE.defaultBlockState(), 3);
            w.setBlock(stone.above(), Blocks.STONE.defaultBlockState(), 3);
            tunnel(h, a, wall, machineAt(level, home));
            cow[0] = cow(h, ca.offset(-2, -2, -2)).getUUID();
            ItemStack item = new ItemStack(RiftPipeGameTests.item("compactmachines:machine_normal"));
            item.getOrCreateTag().putIntArray("room_pos", new int[] {c.x, c.z});
            chest(level, h.absolutePos(CHEST), item);
        }).thenIdle(3).thenExecute(() -> {
            before.putAll(picture(h, all));
            check(before.get(floor) != null && w.getBlockState(floor).equals(w.getBlockState(ca.offset(0, 0, 4))) && !w.getBlockState(floor).isAir(), "the walls are read too: " + w.getBlockState(ca.offset(0, 0, 4)));
            keep(h, false, all); // nobody is near them when the base goes
        }).thenIdle(20).thenExecute(() -> m[0] = jump(h)).thenWaitUntil(() -> jumped(m[0])).thenExecute(() -> keep(h, true, all)).thenWaitUntil(() -> in(h, all)).thenExecute(() -> {
            check(bound(h, a).equals(List.of(List.of(wall, machineAt(level, there), Direction.NORTH))), "the tunnel leads to the landing: " + bound(h, a));
            level.setBlock(there, Blocks.AIR.defaultBlockState(), 3); // broken: linked to nothing any more
            check(leads(level, there).isEmpty(), "a broken machine has no link");
            machine(level, there.above(), c); // and one put there since
            taken[0] = chest(level, h.absolutePos(CHEST.offset(EAST))).removeItemNoUpdate(0);
            chest(w, chestA).setItem(0, new ItemStack(Items.DIAMOND, 5));
            chest(w, chestB).setItem(0, ItemStack.EMPTY);
            chest(w, chestC).setItem(0, new ItemStack(Items.EMERALD, 1));
            w.setBlock(nested, Blocks.AIR.defaultBlockState(), 3);
            w.setBlock(stone, Blocks.AIR.defaultBlockState(), 3);
            w.setBlock(stone.above(), Blocks.AIR.defaultBlockState(), 3);
            chest(w, added, new ItemStack(Items.DIRT, 9));
            R.call(tunnels(h, a), "unregister", wall);
            w.setBlock(wall, RiftPipeGameTests.block("compactmachines:solid_wall").defaultBlockState(), 2);
            cows(h, a).forEach(Entity::discard);
            level.addNewPlayer(player);
            Vec3 at = Vec3.atBottomCenterOf(stone);
            player.teleportTo(w, at.x, at.y, at.z, 0, 0);
            check(player.level() == w && w.players().contains(player), "a player is in the room");
        }).thenIdle(3).thenExecute(() -> {
            looted.putAll(picture(h, all));
            keep(h, false, all);
            RollbackPreview.start(server(h), m[0].id, false, x -> p[0] = x);
        }).thenWaitUntil(() -> check(p[0] != null, "no preview yet")).thenExecute(() -> {
            String said = String.join(" ", p[0].lines());
            check(p[0].possible() && p[0].notCovered.isEmpty(), "machines are covered: " + said);
            check(said.contains(a.toString()) && said.contains(b.toString()) && said.contains(c.toString()), "each room is named: " + said);
            check(said.contains(far.toShortString()) && !said.contains(loop.toShortString()), "and the machine elsewhere that leads to one, no other: " + said);
            check(p[0].itemsBack.getOrDefault("minecraft:diamond", 0L) == 35 && p[0].itemsBack.getOrDefault("minecraft:gold_ingot", 0L) == 30
                    && p[0].itemsBack.getOrDefault("minecraft:emerald", 0L) == 19 && p[0].itemsGo.getOrDefault("minecraft:dirt", 0L) == 9, "what is in them is counted once: " + p[0].itemsBack + p[0].itemsGo);
            r[0] = run(h, m[0].id, false);
        }).thenWaitUntil(() -> ran(r[0])).thenExecute(() -> keep(h, true, all)).thenWaitUntil(() -> in(h, all)).thenExecute(() -> {
            asBefore(h, before, "rolled back", home, there, a, b, nested, wall, cow[0], all);
            check(leads(level, there.above()).isEmpty(), "the machine put at the landing since leads nowhere any more: " + leads(level, there.above()));
            check(Optional.of(a).equals(leads(level, far)), "the machine elsewhere still leads there");
            check(player.level() == w && w.noCollision(player, player.getBoundingBox()) && player.position().distanceTo(Vec3.atBottomCenterOf(stone)) < 5, "the player is in the room, clear of the wall: " + player.position());
            check(chest(level, h.absolutePos(CHEST)).getItem(0).getOrCreateTag().getIntArray("room_pos")[0] == c.x && taken[0].getOrCreateTag().getIntArray("room_pos")[0] == c.x, "both items lead to the third room");
            keep(h, false, all);
            r[0] = run(h, m[0].id, true);
        }).thenWaitUntil(() -> ran(r[0])).thenExecute(() -> keep(h, true, all)).thenWaitUntil(() -> in(h, all)).thenExecute(() -> {
            same(looted, picture(h, all), "undone");
            check(cows(h, a).isEmpty() && bound(h, a).isEmpty(), "undone: no cow, no tunnel: " + bound(h, a));
            check(Optional.of(c).equals(leads(level, there.above())), "undone: the one put there leads to its room again: " + leads(level, there.above()));
            check(leads(level, home).isEmpty() && leads(level, there).isEmpty() && leads(w, nested).isEmpty(), "undone: the broken machines lead nowhere");
            r[0] = run(h, m[0].id, false);
        }).thenWaitUntil(() -> ran(r[0])).thenWaitUntil(() -> in(h, all)).thenExecute(() -> {
            asBefore(h, before, "rolled back again", home, there, a, b, nested, wall, cow[0], all);
            player.discard();
            cleanUp(h, m[0].id, all);
        }).thenSucceed();
    }

    private static void asBefore(GameTestHelper h, Map<BlockPos, String> before, String when, BlockPos home, BlockPos there, ChunkPos a, ChunkPos b, BlockPos nested, BlockPos wall, UUID cow,
                                 ChunkPos... all) {
        check(Optional.of(a).equals(leads(h.getLevel(), home)) && leads(h.getLevel(), there).isEmpty(), when + ": the machine at home leads to its room, " + leads(h.getLevel(), home));
        check(Optional.of(a).equals(R.call(h.getBlockEntity(MACHINE), "getConnectedRoom")), when + ": and knows it");
        check(Optional.of(b).equals(leads(world(h), nested)), when + ": so does the one in the room, " + leads(world(h), nested));
        same(before, picture(h, all), when);
        check(cows(h, a).stream().map(Entity::getUUID).toList().equals(List.of(cow)), when + ": the cow is there once: " + cows(h, a));
        check(bound(h, a).equals(List.of(List.of(wall, machineAt(h.getLevel(), home), Direction.NORTH))), when + ": the tunnel leads home: " + bound(h, a));
    }

    private static TotemForgeBlockEntity forge(GameTestHelper h, BlockPos at, UUID pourer, double hours) {
        world(h).setBlock(at, ModBlocks.TOTEM_FORGE.get().defaultBlockState(), 3);
        TotemForgeBlockEntity f = (TotemForgeBlockEntity) world(h).getBlockEntity(at);
        CompoundTag t = f.saveWithoutMetadata();
        t.putUUID("Pourer", pourer);
        t.putString("PourerName", "Tester");
        t.putFloat("Pour", 1);
        t.putFloat("Set", hours < 1 ? 1 : 0);
        t.putLong("SetMillis", (long) (hours * 3_600_000));
        t.putLong("SetStart", System.currentTimeMillis() - 3_600_000);
        f.load(t);
        TotemForgeLedger.get(server(h)).claim(pourer, GlobalPos.of(world(h).dimension(), at));
        return f;
    }

    /** What there can only be one of stays one in a room too; a rollback that stopped partway goes on; a mob led out comes back once. */
    @GameTest(template = EMPTY, batch = BATCH + "_2", timeoutTicks = 3000)
    public static void relocation_rollback_of_a_compact_room_doubles_nothing(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_rollback_of_a_compact_room_doubles_nothing", "compactmachines")) {
            return;
        }
        RelocationTestTeams.roof(h);
        ServerLevel w = world(h), level = h.getLevel();
        ChunkPos a = room(h);
        keep(h, true, a);
        BlockPos c = centre(h, a), set = c.offset(-2, -2, 2), broken = c.offset(2, -2, 2), vault = c.offset(2, -2, -2), chest = c.offset(0, -2, 2), later = c.offset(0, -2, -2);
        BlockPos home = h.absolutePos(MACHINE), out = h.absolutePos(new BlockPos(9, 2, 9));
        ServerPlayer player = MockPlayers.serverPlayer(h, GameType.SURVIVAL), owner = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        UUID took = player.getUUID(), broke = UUID.randomUUID(), pours = UUID.randomUUID();
        BlockMover[] m = new BlockMover[1];
        Restorer[] r = new Restorer[1];
        UUID[] cow = new UUID[1];
        VaultLedger vaults = VaultLedger.get(server(h));
        h.setBlock(new BlockPos(9, 1, 9), Blocks.STONE);
        h.startSequence().thenWaitUntil(() -> in(h, a)).thenExecute(() -> {
            machine(level, home, a);
            forge(h, set, took, 0.5);
            forge(h, broken, broke, 0.5);
            w.setBlock(later, ModBlocks.TOTEM_FORGE.get().defaultBlockState(), 3);
            chest(w, chest, new ItemStack(Items.DIAMOND, 40));
            cow[0] = cow(h, c.offset(-2, -2, -2)).getUUID();
            m[0] = jump(h);
        }).thenWaitUntil(() -> jumped(m[0])).thenExecute(() -> {
            ((TotemForgeBlockEntity) w.getBlockEntity(set)).takeOrSteal(player);
            w.removeBlock(broken, false);
            forge(h, later, pours, 48); // a pour begun since
            w.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new AABB(c).inflate(8)).forEach(Entity::discard);
            chest(w, chest).setItem(0, ItemStack.EMPTY);
            w.setBlock(vault, ModBlocks.COIN_VAULT.get().defaultBlockState(), 3);
            CoinVaultBlockEntity v = (CoinVaultBlockEntity) w.getBlockEntity(vault);
            v.setOwner(owner);
            CompoundTag t = v.saveWithoutMetadata();
            var items = new net.minecraftforge.items.ItemStackHandler(t.getCompound("Items").getInt("Size"));
            items.setStackInSlot(0, new ItemStack(com.mrgregles.bsp_core.coin.CoinTier.values()[0].coin(), 10));
            t.put("Items", items.serializeNBT());
            v.load(t);
            v.recordInLedger();
            Entity led = w.getEntity(cow[0]);
            CompoundTag tag = new CompoundTag();
            led.save(tag);
            led.discard();
            Entity e = EntityType.loadEntityRecursive(tag, level, x -> x);
            e.setPos(Vec3.atBottomCenterOf(out));
            level.addFreshEntity(e);
        }).thenIdle(3).thenExecute(() -> {
            Restorer.failAtForTest = Restorer.Phase.LANDING;
            r[0] = run(h, m[0].id, false);
        }).thenWaitUntil(() -> check(r[0].finished(), "still running")).thenExecute(() -> {
            check(r[0].phase() == Restorer.Phase.FAILED, "it stopped partway");
            r[0] = run(h, m[0].id, false);
        }).thenWaitUntil(() -> ran(r[0])).thenExecute(() -> {
            check(w.getBlockEntity(set) instanceof TotemForgeBlockEntity f && f.pourer() == null, "the player has its totem: not in the forge again");
            check(w.getBlockEntity(broken) instanceof TotemForgeBlockEntity f && f.pourer() == null, "a set totem dropped as its forge was broken: not in it again");
            check(w.getBlockEntity(later) instanceof TotemForgeBlockEntity f && pours.equals(f.pourer()), "a pour begun since is not taken from its player");
            check(chest(w, chest).getItem(0).getCount() == 40, "the diamonds are back");
            check(w.getBlockState(vault).isAir(), "the vault put there since is gone");
            check(cows(h, a).size() == 1 && level.getEntity(cow[0]) == null, "the cow is in the room, and only there");
            r[0] = run(h, m[0].id, true);
        }).thenWaitUntil(() -> ran(r[0])).thenExecute(() -> {
            int kept = vaults.takeRecoveredStacks(owner.getUUID()).stream().mapToInt(ItemStack::getCount).sum();
            check(w.getBlockEntity(vault) instanceof CoinVaultBlockEntity, "undone: the vault stands again");
            int back = Arrays.stream(((CoinVaultBlockEntity) w.getBlockEntity(vault)).coinCounts()).sum();
            check(kept == 10 && back == 0, "undone: the coins are there once, " + kept + " kept for the owner, " + back + " in the vault");
            check(vaults.account(owner.getUUID()).positions().contains(GlobalPos.of(w.dimension(), vault)), "undone: the vault is listed");
            check(cows(h, a).isEmpty() && level.getEntity(cow[0]) != null, "undone: the cow is where it was led");
            check(chest(w, chest).isEmpty() && !(w.getBlockEntity(broken) instanceof TotemForgeBlockEntity), "undone: as it was looted");
            level.getEntity(cow[0]).discard();
            TotemForgeLedger.get(server(h)).clear(pours);
            w.setBlock(vault, Blocks.AIR.defaultBlockState(), 3);
            cleanUp(h, m[0].id, a);
        }).thenSucceed();
    }

    private static int water(ServerLevel w, BlockPos valve) {
        BlockEntity be = w.getBlockEntity(valve);
        if (be == null || !(Boolean) R.call(R.call(be, "getMultiblock"), "isFormed")) {
            return -1;
        }
        return be.getCapability(ForgeCapabilities.FLUID_HANDLER, Direction.NORTH).map(f -> f.getFluidInTank(0).getAmount()).orElse(-1);
    }

    private static Object stored(ItemStack personal) {
        check(!personal.isEmpty(), "a personal chest");
        return ((Optional<?>) R.callStatic(R.cls("mekanism.common.lib.inventory.personalstorage.PersonalStorageManager"), "getInventoryFor", personal)).orElseThrow();
    }

    private static int gold(ItemStack personal) {
        ItemStack s = (ItemStack) R.call(stored(personal), "getStackInSlot", 0);
        return s.is(Items.GOLD_INGOT) ? s.getCount() : 0;
    }

    /** What another mod keeps outside its blocks and items goes back in a room as it does in the base. */
    @GameTest(template = EMPTY, batch = BATCH + "_3", timeoutTicks = 3000)
    public static void relocation_rollback_brings_other_mods_storage_in_a_compact_room_back(GameTestHelper h) {
        String name = "relocation_rollback_brings_other_mods_storage_in_a_compact_room_back";
        if (RiftPipeGameTests.skipped(h, name, "compactmachines") || RiftPipeGameTests.skipped(h, name, "mekanism")) {
            return;
        }
        RelocationTestTeams.roof(h);
        ServerLevel w = world(h);
        ChunkPos a = room(h);
        keep(h, true, a);
        BlockPos c = centre(h, a), tank = c.offset(-3, -2, -3), valve = tank.offset(1, 1, 0), chest = c.offset(2, -2, 2);
        BlockMover[] m = new BlockMover[1];
        Restorer[] r = new Restorer[1];
        RollbackPreview[] p = new RollbackPreview[1];
        ItemStack[] taken = new ItemStack[1];
        h.startSequence().thenWaitUntil(() -> in(h, a)).thenExecute(() -> {
            machine(h.getLevel(), h.absolutePos(MACHINE), a);
            for (BlockPos q : BlockPos.betweenClosed(tank, tank.offset(2, 2, 2))) {
                if (!q.equals(tank.offset(1, 1, 1))) {
                    w.setBlock(q.immutable(), RiftPipeGameTests.block(q.equals(valve) ? "mekanism:dynamic_valve" : "mekanism:dynamic_tank").defaultBlockState(), 3);
                }
            }
            ItemStack personal = new ItemStack(RiftPipeGameTests.item("mekanism:personal_chest"));
            R.callStatic(R.cls("mekanism.common.util.ItemDataUtils"), "setUUID", personal, "owner", UUID.randomUUID());
            R.call(stored(personal), "setStackInSlot", 0, new ItemStack(Items.GOLD_INGOT, 33));
            chest(w, chest, personal);
        }).thenWaitUntil(() -> check(water(w, valve) == 0, "the tank forms")).thenExecute(() -> {
            w.getBlockEntity(valve).getCapability(ForgeCapabilities.FLUID_HANDLER, Direction.NORTH).ifPresent(f -> f.fill(new FluidStack(Fluids.WATER, 9000), IFluidHandler.FluidAction.EXECUTE));
            check(water(w, valve) == 9000, "with water in it: " + water(w, valve));
            m[0] = jump(h);
        }).thenWaitUntil(() -> jumped(m[0])).thenExecute(() -> {
            w.getBlockEntity(valve).getCapability(ForgeCapabilities.FLUID_HANDLER, Direction.NORTH).ifPresent(f -> f.drain(8000, IFluidHandler.FluidAction.EXECUTE));
            taken[0] = chest(w, chest).removeItemNoUpdate(0);
            R.call(stored(taken[0]), "setStackInSlot", 0, new ItemStack(Items.GOLD_INGOT, 4));
            RollbackPreview.start(server(h), m[0].id, false, x -> p[0] = x);
        }).thenWaitUntil(() -> check(p[0] != null, "no preview yet")).thenExecute(() -> {
            check(p[0].possible() && p[0].itemsBack.getOrDefault("minecraft:gold_ingot", 0L) == 33, "what is in the personal chest is counted once: " + p[0].itemsBack);
            r[0] = run(h, m[0].id, false);
        }).thenWaitUntil(() -> ran(r[0])).thenWaitUntil(() -> check(water(w, valve) == 9000, "rolled back: the water is there, " + water(w, valve))).thenExecute(() -> {
            check(gold(chest(w, chest).getItem(0)) == 33 && gold(taken[0]) == 4, "33 gold in the one that came back and 4 in the one taken: " + gold(chest(w, chest).getItem(0)) + ", " + gold(taken[0]));
            r[0] = run(h, m[0].id, true);
        }).thenWaitUntil(() -> ran(r[0])).thenWaitUntil(() -> check(water(w, valve) == 1000, "undone: a bucket is left, " + water(w, valve))).thenExecute(() -> {
            check(chest(w, chest).isEmpty() && gold(taken[0]) == 4, "undone: the taken one is not in the chest and keeps its own");
            cleanUp(h, m[0].id, a);
        }).thenSucceed();
    }
}
