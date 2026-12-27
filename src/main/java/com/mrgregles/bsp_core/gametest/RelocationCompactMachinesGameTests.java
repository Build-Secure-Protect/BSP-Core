package com.mrgregles.bsp_core.gametest;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.gametest.RiftPipeGameTests.R;
import com.mrgregles.bsp_core.relocation.Backups;
import com.mrgregles.bsp_core.relocation.BlockMover;
import com.mrgregles.bsp_core.relocation.Box;
import com.mrgregles.bsp_core.relocation.Restorer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.lang.reflect.Constructor;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * GameTests for Compact Machines in a base move (task RL-5k, {@code CompactMachinesHandler}), against the pack's Compact Machines
 * ({@code -PwithCm=<the pack's mods folder>}; without it they pass as skipped): a machine linked to a room with an item tunnel bound
 * to it, moved, is linked to the same room at the landing and the tunnel is bound to it there (and only there); a restore puts both
 * back.
 */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class RelocationCompactMachinesGameTests {
    private static final String EMPTY = "empty";
    private static final String BATCH = "relocation_cm";
    private static final Vec3i EAST = new Vec3i(12, 0, 0);

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new GameTestAssertException(what);
        }
    }

    private static Object graph(GameTestHelper h) {
        return R.callStatic(R.cls("dev.compactmods.machines.machine.graph.DimensionMachineGraph"), "forDimension", h.getLevel());
    }

    @SuppressWarnings("unchecked")
    private static ServerLevel rooms(MinecraftServer server) {
        try {
            return server.getLevel((ResourceKey<Level>) R.cls("dev.compactmods.machines.api.dimension.CompactDimension").getField("LEVEL_KEY").get(null));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Object machineAt(GameTestHelper h, BlockPos abs) {
        try {
            Constructor<?> c = R.cls("dev.compactmods.machines.location.LevelBlockPosition").getConstructor(ResourceKey.class, BlockPos.class);
            return c.newInstance(h.getLevel().dimension(), abs);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The machines the tunnel at {@code tunnel} is bound to. */
    private static List<?> boundTo(Object tunnels, BlockPos tunnel) {
        return ((Stream<?>) R.call(tunnels, "tunnels")).filter(t -> tunnel.equals(R.call(t, "location"))).map(t -> R.call(t, "machine")).toList();
    }

    private static void linkedAt(GameTestHelper h, Object tunnels, BlockPos tunnel, ChunkPos room, BlockPos machine, BlockPos elsewhere, String where) {
        check(Optional.of(room).equals(R.call(h.getBlockEntity(machine), "getConnectedRoom")), "the machine " + where + " is linked to its room");
        check(((Optional<?>) R.call(graph(h), "getConnectedRoom", h.absolutePos(elsewhere))).isEmpty(), "the other place is linked to nothing");
        List<?> bound = boundTo(tunnels, tunnel);
        check(bound.equals(List.of(machineAt(h, h.absolutePos(machine)))), "the tunnel is bound to the machine " + where + " only: " + bound);
        BlockEntity wall = rooms(h.getLevel().getServer()).getBlockEntity(tunnel);
        check(wall != null && machineAt(h, h.absolutePos(machine)).equals(R.get(wall, "connectedMachine")),
                "the tunnel in the room's wall names the machine " + where + ": " + (wall == null ? null : R.get(wall, "connectedMachine"))); // RL-A9j
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_compact_machine_keeps_its_room_and_tunnels(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_compact_machine_keeps_its_room_and_tunnels", "compactmachines")) {
            return;
        }
        MinecraftServer server = h.getLevel().getServer();
        BlockPos machine = new BlockPos(3, 2, 3), landed = machine.offset(EAST);
        h.setBlock(machine, RiftPipeGameTests.block("compactmachines:machine_tiny"));
        ChunkPos room = new ChunkPos(60_000 + (int) (System.nanoTime() % 1000), 60_000); // a room of the test's own
        R.call(graph(h), "connectMachineToRoom", h.absolutePos(machine), room);
        Object tunnels = R.callStatic(R.cls("dev.compactmods.machines.tunnel.graph.TunnelConnectionGraph"), "forRoom", rooms(server), room);
        BlockPos tunnel = room.getWorldPosition().offset(1, 40, 0);
        Object itemTunnel = R.call(R.getStatic(R.cls("dev.compactmods.machines.tunnel.Tunnels"), "ITEM_TUNNEL_DEF"), "get");
        R.call(tunnels, "registerTunnel", tunnel, itemTunnel, machineAt(h, h.absolutePos(machine)), Direction.NORTH);
        rooms(server).setBlock(tunnel, RiftPipeGameTests.block("compactmachines:tunnel_wall").defaultBlockState(), 2);
        BlockEntity wall = rooms(server).getBlockEntity(tunnel);
        R.set(wall, "tunnelType", itemTunnel);
        R.set(wall, "connectedMachine", machineAt(h, h.absolutePos(machine)));
        linkedAt(h, tunnels, tunnel, room, machine, landed, "before the move");
        BlockMover m = BlockMover.start(h.getLevel(), Box.of(h.getLevel().dimension(), h.absolutePos(new BlockPos(2, 2, 2)),
                h.absolutePos(new BlockPos(4, 3, 4))), EAST, 16, "gametest", null);
        Restorer[] back = new Restorer[1];
        h.startSequence()
                .thenWaitUntil(() -> check(m.finished() && m.phase() == BlockMover.Phase.DONE && m.handlerErrors().isEmpty(), "the move finished: " + m.handlerErrors()))
                .thenExecute(() -> {
                    linkedAt(h, tunnels, tunnel, room, landed, machine, "at the landing");
                    try {
                        back[0] = Restorer.start(server, m.id, 16, "gametest", null);
                    } catch (IOException e) {
                        throw new GameTestAssertException("backup unreadable: " + e);
                    }
                })
                .thenWaitUntil(() -> check(back[0] != null && back[0].finished(), "still restoring"))
                .thenExecute(() -> {
                    linkedAt(h, tunnels, tunnel, room, machine, landed, "back at the old place");
                    h.assertBlockPresent(Blocks.AIR, landed);
                    rooms(server).setBlock(tunnel, Blocks.AIR.defaultBlockState(), 2);
                    R.call(tunnels, "unregister", tunnel);
                    R.call(graph(h), "disconnect", h.absolutePos(machine));
                    R.call(graph(h), "removeRoom", room);
                    Backups.forget(server, m.id);
                })
                .thenSucceed();
    }
}
