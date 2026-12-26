package com.mrgregles.bsp_core.relocation.compat;

import java.util.function.Predicate;
import java.util.function.Consumer;
import java.util.Set;
import java.util.Map;
import java.util.LinkedHashSet;
import java.util.HashSet;
import java.util.HashMap;
import java.util.Collection;
import net.minecraft.world.phys.AABB;
import net.minecraft.server.MinecraftServer;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.CompoundTag;
import com.mrgregles.bsp_core.relocation.PlaceCopy;
import com.mrgregles.bsp_core.relocation.ChunkHold;
import com.mrgregles.bsp_core.relocation.Box;
import com.mrgregles.bsp_core.BSPCore;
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
 *
 * <p>FR-6g: a full rollback also puts back what is inside the rooms ({@link PlaceCopy}; owner's decision, 2026-12-26): those the base's
 * machines lead to, those its machine items name, and those that machines in these rooms lead to. A machine broken since is linked to
 * its room again. The room itself (its size, owner and place) never goes away in this mod.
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

    private static final String MACHINES = "Machines", ROOMS = "Rooms", ROOM = "Room", COPY = "Copy", TUNNELS = "Tunnels", OTHERS = "Others", OVER = "CompactRoomsOver",
            NAMED = "room_pos";
    private final Method machinesOf, allMachines, nodePos, roomData, roomOf, roomBounds, roomName, posTag, posOf, posDim, posBlock;
    private final java.lang.reflect.Field machineRoom;
    @javax.annotation.Nullable
    private Set<Box> wanted;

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
            machinesOf = graph.getMethod("getMachinesFor", ChunkPos.class);
            allMachines = graph.getMethod("getMachines");
            nodePos = Class.forName("dev.compactmods.machines.machine.graph.CompactMachineNode").getMethod("position");
            machineRoom = Reflect.field(machineEntity, "roomChunk");
            Class<?> data = Class.forName("dev.compactmods.machines.room.data.CompactRoomData"), one = Class.forName("dev.compactmods.machines.room.data.CompactRoomData$RoomData");
            roomData = data.getMethod("get", ServerLevel.class);
            roomOf = data.getMethod("forRoom", ChunkPos.class);
            roomBounds = one.getMethod("getRoomBounds");
            roomName = one.getMethod("getName");
            posTag = levelPos.getMethod("serializeNBT");
            posOf = levelPos.getMethod("fromNBT", CompoundTag.class);
            posDim = levelPos.getMethod("dimensionKey");
            posBlock = levelPos.getMethod("getBlockPosition");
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

    // ------------------------------------------------------------------ FR-6g: full rollback

    @Override
    public List<String> outsideMods() {
        return List.of("compactmachines");
    }

    @Override
    public boolean hasPlaces() {
        return true;
    }

    @Override
    public void asking(@javax.annotation.Nullable Set<Box> to) {
        wanted = to;
    }

    /** The rooms machine items in {@code t} name, however deep. */
    private static void named(Tag t, Consumer<ChunkPos> to) {
        if (t instanceof CompoundTag c) {
            if (c.contains(NAMED, Tag.TAG_INT_ARRAY) && c.getIntArray(NAMED).length == 2) {
                to.accept(new ChunkPos(c.getIntArray(NAMED)[0], c.getIntArray(NAMED)[1]));
            }
            c.getAllKeys().forEach(k -> named(c.get(k), to));
        } else if (t instanceof ListTag l && (l.getElementType() == Tag.TAG_COMPOUND || l.getElementType() == Tag.TAG_LIST)) {
            l.forEach(x -> named(x, to));
        }
    }

    @Override
    public void outsideNames(Tag data, Consumer<Object> found) {
        named(data, r -> found.accept("room " + r));
    }

    private List<BlockEntity> machines(ServerLevel level, Box box, Predicate<BlockPos> inside) {
        List<BlockEntity> out = new ArrayList<>();
        for (int cx = box.minChunkX(); cx <= box.maxChunkX(); cx++) {
            for (int cz = box.minChunkZ(); cz <= box.maxChunkZ(); cz++) {
                for (BlockEntity be : level.getChunk(cx, cz).getBlockEntities().values()) {
                    if (machineEntity.isInstance(be) && box.contains(be.getBlockPos()) && inside.test(be.getBlockPos())) {
                        out.add(be);
                    }
                }
            }
        }
        return out;
    }

    /** Which room each machine in {@code box} is linked to; {@code rooms} gets those too. */
    private ListTag links(ServerLevel level, Box box, Predicate<BlockPos> inside, Collection<ChunkPos> rooms) {
        Object graph = call(forDimension, null, level);
        ListTag out = new ListTag();
        for (BlockEntity be : machines(level, box, inside)) {
            CompoundTag m = new CompoundTag();
            m.putLong("Pos", be.getBlockPos().asLong());
            ((Optional<?>) call(connectedRoom, graph, be.getBlockPos())).ifPresent(r -> {
                m.putLong(ROOM, ((ChunkPos) r).toLong());
                rooms.add((ChunkPos) r);
            });
            out.add(m);
        }
        return out;
    }

    /** The room's inside with its walls and the tunnels in them; null when the mod has no such room. */
    @javax.annotation.Nullable
    private Box box(ServerLevel world, ChunkPos room) {
        Object data = ((Optional<?>) call(roomOf, call(roomData, null, world), room)).orElse(null);
        if (data == null) {
            return null;
        }
        AABB in = (AABB) call(roomBounds, data); // the mod's own bounds are one lower than the room: its floor is their lowest layer
        return new Box(compactWorld, BlockPos.containing(in.minX - 1, in.minY, in.minZ - 1), BlockPos.containing(in.maxX, in.maxY + 1, in.maxZ));
    }

    @Override
    public CompoundTag outside(ServerLevel level, Box box, Predicate<BlockPos> inside, List<Tag> data) {
        if (PlaceCopy.nested()) {
            return null;
        }
        Set<ChunkPos> rooms = new LinkedHashSet<>();
        ListTag machines = links(level, box, inside, rooms);
        Map<ChunkPos, CompoundTag> over = new HashMap<>();
        data.forEach(t -> {
            named(t, rooms::add);
            over(t, over, 2);
        });
        rooms.addAll(over.keySet());
        ServerLevel world = level.getServer().getLevel(compactWorld);
        if (machines.isEmpty() && rooms.isEmpty() || world == null) {
            return null;
        }
        ListTag saved = new ListTag();
        List<Box> boxes = new ArrayList<>();
        List<ChunkPos> todo = new ArrayList<>(rooms);
        for (int i = 0; i < todo.size(); i++) { // a room may lead to others
            ChunkPos room = todo.get(i);
            CompoundTag r = new CompoundTag();
            r.putLong(ROOM, room.toLong());
            Set<ChunkPos> more = new LinkedHashSet<>();
            Box b = box(world, room);
            if (b != null) {
                boxes.add(b);
                if (wanted != null) {
                    wanted.add(b);
                }
                if (ChunkHold.ready(world, b)) {
                    r.put(COPY, PlaceCopy.take(world, b, over.get(room)));
                    r.put(MACHINES, links(world, b, p -> true, more));
                    named(r, more::add);
                } else if (wanted == null) {
                    throw new IllegalStateException("the Compact Machine room " + room + " is not in memory");
                }
                ((Optional<?>) call(roomName, ((Optional<?>) call(roomOf, call(roomData, null, world), room)).get())).ifPresent(n -> r.putString("Name", (String) n));
            }
            ListTag tunnel = new ListTag();
            for (Object t : ((Stream<?>) call(tunnels, call(forRoom, null, world, room))).toList()) {
                CompoundTag n = new CompoundTag();
                n.putLong("Pos", ((BlockPos) call(infoLocation, t)).asLong());
                n.putString("Type", call(infoType, t).toString());
                n.putString("Side", ((Direction) call(infoSide, t)).getSerializedName());
                n.put("Machine", (Tag) call(posTag, call(infoMachine, t)));
                tunnel.add(n);
            }
            r.put(TUNNELS, tunnel);
            saved.add(r);
            more.stream().filter(rooms::add).forEach(todo::add);
        }
        for (Tag t : saved) { // who else will see it go back
            ListTag others = new ListTag();
            for (ServerLevel l : level.getServer().getAllLevels()) {
                for (Object p : (Collection<?>) call(machinesOf, call(forDimension, null, l), new ChunkPos(((CompoundTag) t).getLong(ROOM)))) {
                    BlockPos at = (BlockPos) p;
                    if (!(box.contains(l.dimension(), at) && inside.test(at)) && boxes.stream().noneMatch(b -> b.contains(l.dimension(), at))) {
                        others.add(StringTag.valueOf(at.toShortString() + " in " + l.dimension().location()));
                    }
                }
            }
            ((CompoundTag) t).put(OTHERS, others);
        }
        CompoundTag out = new CompoundTag();
        out.put(MACHINES, machines);
        out.put(ROOMS, saved);
        return out;
    }

    private static void over(Tag t, Map<ChunkPos, CompoundTag> to, int deep) {
        if (t instanceof CompoundTag c) {
            for (Tag r : c.getList(OVER, Tag.TAG_COMPOUND)) {
                to.put(new ChunkPos(((CompoundTag) r).getLong(ROOM)), ((CompoundTag) r).getCompound(COPY));
            }
            if (deep > 0) {
                c.getAllKeys().forEach(k -> over(c.get(k), to, deep - 1));
            }
        }
    }

    @Override
    public Tag outsideOver(CompoundTag saved) {
        ListTag rooms = new ListTag();
        for (Tag t : saved.getList(ROOMS, Tag.TAG_COMPOUND)) {
            CompoundTag r = (CompoundTag) t, o = new CompoundTag();
            if (r.contains(COPY)) {
                o.putLong(ROOM, r.getLong(ROOM));
                o.put(COPY, PlaceCopy.over(boxOf(r), r.getCompound(COPY)));
                rooms.add(o);
            }
        }
        CompoundTag out = new CompoundTag();
        out.put(OVER, rooms);
        return out;
    }

    /** The place a saved room was read from. */
    private Box boxOf(CompoundTag room) {
        return PlaceCopy.box(compactWorld, room.getCompound(COPY));
    }

    private static String title(CompoundTag room) {
        ChunkPos r = new ChunkPos(room.getLong(ROOM));
        return (room.contains("Name") ? "\"" + room.getString("Name") + "\" " : "") + r;
    }

    @Override
    public String outsideWarning(CompoundTag saved) {
        List<String> rooms = new ArrayList<>(), more = new ArrayList<>();
        for (Tag t : saved.getList(ROOMS, Tag.TAG_COMPOUND)) {
            CompoundTag r = (CompoundTag) t;
            if (!r.contains(COPY)) {
                continue;
            }
            rooms.add(title(r));
            List<String> others = r.getList(OTHERS, Tag.TAG_STRING).stream().map(Tag::getAsString).toList();
            if (!others.isEmpty()) {
                more.add("Room " + title(r) + " is reached from elsewhere too (" + String.join("; ", others) + "): whoever uses it there sees it go back.");
            }
            PlaceCopy.warnings(r.getCompound(COPY)).forEach(w -> more.add("In room " + title(r) + ": " + w));
        }
        if (rooms.isEmpty()) {
            return null;
        }
        more.add(0, "What is inside these Compact Machine rooms goes back too: " + String.join(", ", rooms) + ". Whoever is in one stays in it, at a safe spot.");
        return String.join(" ", more);
    }

    @Override
    public void outsideBack(ServerLevel level, Box box, Predicate<BlockPos> inside, CompoundTag saved, @javax.annotation.Nullable Shift shift) {
        if (PlaceCopy.nested()) {
            return;
        }
        ServerLevel world = level.getServer().getLevel(compactWorld);
        if (world == null) {
            throw new IllegalStateException("there is no Compact Machines world");
        }
        List<CompoundTag> rooms = new ArrayList<>();
        saved.getList(ROOMS, Tag.TAG_COMPOUND).forEach(t -> rooms.add((CompoundTag) t));
        List<CompoundTag> copies = rooms.stream().filter(r -> r.contains(COPY)).toList();
        Map<Long, List<Object[]>> now = new HashMap<>(); // the tunnels as they are bound now
        rooms.forEach(r -> now.put(r.getLong(ROOM), bindings(world, new ChunkPos(r.getLong(ROOM)))));
        copies.forEach(r -> PlaceCopy.backBlocks(world, boxOf(r), r.getCompound(COPY)));
        link(level, box, inside, saved.getList(MACHINES, Tag.TAG_COMPOUND), shift);
        copies.forEach(r -> link(world, boxOf(r), p -> true, r.getList(MACHINES, Tag.TAG_COMPOUND), null));
        rooms.forEach(r -> tunnels(level.getServer(), world, r, now.get(r.getLong(ROOM))));
        machines(level, box, inside).forEach(be -> call(syncRoom, be)); // it holds its room in memory while it has tunnels
        List<String> errors = new ArrayList<>();
        for (CompoundTag r : copies) {
            try {
                PlaceCopy.backInside(world, boxOf(r), r.getCompound(COPY));
            } catch (RuntimeException e) { // the other rooms go back all the same
                BSPCore.LOGGER.error("BSP-Core relocation: the Compact Machine room {} did not go back whole", title(r), e);
                errors.add("room " + title(r) + ": " + e.getMessage());
            }
        }
        if (!errors.isEmpty()) {
            throw new IllegalStateException(String.join("; ", errors));
        }
    }

    /** Links the machines in {@code box} as {@code saved} has them, and no place without one; nor one the base leaves ({@code shift}). */
    private void link(ServerLevel level, Box box, Predicate<BlockPos> inside, ListTag saved, @javax.annotation.Nullable Shift shift) {
        Object graph = call(forDimension, null, level);
        Map<BlockPos, ChunkPos> want = new HashMap<>();
        for (Tag t : saved) {
            CompoundTag m = (CompoundTag) t;
            if (m.contains(ROOM)) {
                want.put(BlockPos.of(m.getLong("Pos")), new ChunkPos(m.getLong(ROOM)));
            }
        }
        List<BlockEntity> here = machines(level, box, inside);
        Set<BlockPos> stand = new HashSet<>();
        here.forEach(be -> stand.add(be.getBlockPos()));
        for (Object node : ((Stream<?>) call(allMachines, graph)).toList()) {
            BlockPos p = (BlockPos) call(nodePos, node);
            if (shift != null && shift.covers(p) || box.contains(p) && inside.test(p) && !stand.contains(p)) {
                call(disconnect, graph, p);
            }
        }
        for (BlockEntity be : here) {
            BlockPos p = be.getBlockPos();
            ChunkPos to = want.get(p);
            Object is = ((Optional<?>) call(connectedRoom, graph, p)).orElse(null);
            if (is != null && !is.equals(to)) {
                call(disconnect, graph, p);
            }
            if (to != null && !to.equals(is)) {
                call(connect, graph, p, to);
            }
            try {
                machineRoom.set(be, null); // it remembers the one it had
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
            call(syncRoom, be);
            level.sendBlockUpdated(p, be.getBlockState(), be.getBlockState(), 2);
        }
    }

    /** Each tunnel of {@code room}: where, its type, the machine, the side. */
    private List<Object[]> bindings(ServerLevel world, ChunkPos room) {
        List<Object[]> out = new ArrayList<>();
        for (Object t : ((Stream<?>) call(tunnels, call(forRoom, null, world, room))).toList()) {
            out.add(new Object[] {call(infoLocation, t), call(infoType, t), call(infoMachine, t), call(infoSide, t)});
        }
        return out;
    }

    private boolean linked(MinecraftServer server, Object machine, ChunkPos room) {
        ServerLevel in = server.getLevel(dim(machine));
        return in != null && Optional.of(room).equals(call(connectedRoom, call(forDimension, null, in), call(posBlock, machine)));
    }

    @SuppressWarnings("unchecked")
    private ResourceKey<Level> dim(Object machine) {
        return (ResourceKey<Level>) call(posDim, machine);
    }

    /** The room's tunnels as saved. One of a machine elsewhere that has moved since goes on leading to where that is now. */
    private void tunnels(MinecraftServer server, ServerLevel world, CompoundTag saved, List<Object[]> now) {
        ChunkPos room = new ChunkPos(saved.getLong(ROOM));
        Object graph = call(forRoom, null, world, room);
        now.forEach(t -> call(unregister, graph, t[0]));
        for (Tag tag : saved.getList(TUNNELS, Tag.TAG_COMPOUND)) {
            CompoundTag t = (CompoundTag) tag;
            BlockPos at = BlockPos.of(t.getLong("Pos"));
            Object machine = call(posOf, null, t.getCompound("Machine"));
            if (!linked(server, machine, room)) {
                for (Object[] n : now) {
                    if (at.equals(n[0]) && linked(server, n[2], room)) {
                        machine = n[2];
                    }
                }
            }
            call(register, graph, at, call(getDefinition, null, new ResourceLocation(t.getString("Type"))), machine, Direction.byName(t.getString("Side")));
            BlockEntity wall = world.getBlockEntity(at);
            if (tunnelWall.isInstance(wall)) {
                try {
                    wallMachine.set(wall, machine);
                } catch (IllegalAccessException e) {
                    throw new IllegalStateException(e);
                }
                wall.setChanged();
                world.sendBlockUpdated(at, wall.getBlockState(), wall.getBlockState(), 2);
            }
        }
    }
}
