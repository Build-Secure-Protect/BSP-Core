package com.mrgregles.bsp_core.relocation.compat;

import com.mrgregles.bsp_core.relocation.RelocationHandler;
import com.mrgregles.bsp_core.relocation.Shift;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Compact Machines in a relocation (RL-5k), by reflection.
 *
 * <p>A machine block finds its room through the world's machine graph ({@code DimensionMachineGraph}, by the machine's position), and
 * the room's tunnels are bound to the machine by its world and position ({@code TunnelConnectionGraph}, one per room). The block's
 * {@code setPlacedBy} links them, its {@code onRemove} unlinks them; a move runs neither, so the moved machine had no room and the
 * tunnels named the old place. {@link #moved}, for each moved machine still linked at its old position: unlinks the old position and
 * links the new one to the same room, and binds every tunnel of that room bound to the old position to the new one (same type and
 * side; taken off and registered again, since {@code rebind} would leave the old binding beside the new).
 */
public final class CompactMachinesHandler implements RelocationHandler {
    private final Class<?> machineEntity, levelPos;
    private final Method forDimension, connectedRoom, disconnect, connect, syncRoom;
    private final Method forRoom, tunnels, unregister, register, getDefinition;
    private final Method infoLocation, infoType, infoMachine, infoSide;
    private final Constructor<?> newLevelPos;
    private final ResourceKey<Level> compactWorld;
    private final Class<?> tunnelWall;
    private final java.lang.reflect.Field wallMachine;

    @SuppressWarnings("unchecked")
    public CompactMachinesHandler() {
        try {
            machineEntity = Class.forName("dev.compactmods.machines.machine.CompactMachineBlockEntity");
            Class<?> graph = Class.forName("dev.compactmods.machines.machine.graph.DimensionMachineGraph");
            forDimension = graph.getMethod("forDimension", ServerLevel.class);
            connectedRoom = graph.getMethod("getConnectedRoom", BlockPos.class);
            disconnect = graph.getMethod("disconnect", BlockPos.class);
            connect = graph.getMethod("connectMachineToRoom", BlockPos.class, ChunkPos.class);
            syncRoom = machineEntity.getMethod("syncConnectedRoom");
            Class<?> tunnelGraph = Class.forName("dev.compactmods.machines.tunnel.graph.TunnelConnectionGraph");
            Class<?> dimPos = Class.forName("dev.compactmods.machines.api.location.IDimensionalBlockPosition");
            Class<?> definition = Class.forName("dev.compactmods.machines.api.tunnels.TunnelDefinition");
            forRoom = tunnelGraph.getMethod("forRoom", ServerLevel.class, ChunkPos.class);
            tunnels = tunnelGraph.getMethod("tunnels");
            unregister = tunnelGraph.getMethod("unregister", BlockPos.class);
            register = tunnelGraph.getMethod("registerTunnel", BlockPos.class, definition, dimPos, Direction.class);
            getDefinition = Class.forName("dev.compactmods.machines.tunnel.Tunnels").getMethod("getDefinition", ResourceLocation.class);
            Class<?> info = Class.forName("dev.compactmods.machines.tunnel.graph.TunnelMachineInfo");
            infoLocation = info.getMethod("location");
            infoType = info.getMethod("type");
            infoMachine = info.getMethod("machine");
            infoSide = info.getMethod("side");
            levelPos = Class.forName("dev.compactmods.machines.location.LevelBlockPosition");
            newLevelPos = levelPos.getConstructor(ResourceKey.class, BlockPos.class);
            tunnelWall = Class.forName("dev.compactmods.machines.tunnel.TunnelWallEntity");
            wallMachine = Reflect.field(tunnelWall, "connectedMachine");
            compactWorld = (ResourceKey<Level>) Class.forName("dev.compactmods.machines.api.dimension.CompactDimension").getField("LEVEL_KEY").get(null);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Compact Machines is not the version BSP-Core's relocation knows (6.0)", e);
        }
    }

    @Override
    public String name() {
        return "Compact Machines";
    }

    private static Object call(Method m, Object on, Object... args) {
        try {
            return m.invoke(on, args);
        } catch (InvocationTargetException e) {
            throw e.getCause() instanceof RuntimeException r ? r : new IllegalStateException(e.getCause());
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    private Object at(ResourceKey<Level> dim, BlockPos pos) {
        try {
            return newLevelPos.newInstance(dim, pos);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public void moved(ServerLevel level, Shift shift) {
        Object machines = call(forDimension, null, level);
        ServerLevel rooms = level.getServer().getLevel(compactWorld);
        var to = shift.to();
        List<BlockEntity> landed = new ArrayList<>();
        for (int cx = to.minChunkX(); cx <= to.maxChunkX(); cx++) {
            for (int cz = to.minChunkZ(); cz <= to.maxChunkZ(); cz++) {
                for (BlockEntity be : level.getChunk(cx, cz).getBlockEntities().values()) {
                    if (machineEntity.isInstance(be) && to.contains(be.getBlockPos()) && shift.covers(be.getBlockPos().subtract(shift.offset()))) {
                        landed.add(be);
                    }
                }
            }
        }
        for (BlockEntity be : landed) {
            BlockPos now = be.getBlockPos(), was = now.subtract(shift.offset());
            Optional<?> room = (Optional<?>) call(connectedRoom, machines, was);
            if (room.isEmpty()) {
                continue; // not linked at the old place: a restore of a move stopped before this ran (it never left), or no room
            }
            ChunkPos chunk = (ChunkPos) room.get();
            call(disconnect, machines, was);
            call(connect, machines, now, chunk);
            call(syncRoom, be);
            if (rooms == null) {
                continue;
            }
            Object roomTunnels = call(forRoom, null, rooms, chunk);
            Object oldMachine = at(level.dimension(), was), newMachine = at(level.dimension(), now);
            for (Object t : ((Stream<?>) call(tunnels, roomTunnels)).toList()) {
                if (oldMachine.equals(call(infoMachine, t))) {
                    BlockPos tunnel = (BlockPos) call(infoLocation, t);
                    Object type = call(getDefinition, null, call(infoType, t));
                    call(unregister, roomTunnels, tunnel);
                    call(register, roomTunnels, tunnel, type, newMachine, call(infoSide, t));
                    BlockEntity wall = rooms.getBlockEntity(tunnel); // RL-A9j (review A4.9): the tunnel in the room's wall names its machine too
                    if (tunnelWall.isInstance(wall)) {
                        try {
                            wallMachine.set(wall, newMachine);
                        } catch (IllegalAccessException e) {
                            throw new IllegalStateException(e);
                        }
                        wall.setChanged();
                        rooms.sendBlockUpdated(tunnel, wall.getBlockState(), wall.getBlockState(), 2);
                    }
                }
            }
        }
    }
}
