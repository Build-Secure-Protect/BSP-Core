package com.mrgregles.bsp_core.relocation.compat;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.relocation.Box;
import com.mrgregles.bsp_core.relocation.Edges;
import com.mrgregles.bsp_core.relocation.RelocationHandler;
import com.mrgregles.bsp_core.relocation.RelocationHandlers;
import com.mrgregles.bsp_core.relocation.MovedLinks;
import com.mrgregles.bsp_core.relocation.Outside;
import com.mrgregles.bsp_core.relocation.Shift;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Refined Storage in a relocation (RL-5a), reached by reflection so BSP-Core needs nothing of it to build or run.
 *
 * <p>Refined Storage keeps every node's data (settings, a disk drive's disks, a storage block's storage id, a crafter's patterns) and
 * every network's (energy, redstone mode, crafting tasks, storage trackers) in world saved data keyed by position
 * ({@code NetworkNodeManager}, {@code NetworkManager}); the block entities hold next to nothing. When one of its block entities is
 * removed (not unloaded) it deletes that data and, for a controller, cancels its crafting tasks. So:
 * <ul>
 *   <li>{@link #beforeRemove}: a block entity the engine takes out is marked unloaded first (Refined Storage's own
 *   {@code BaseBlockEntity.unloaded}), so its data stays where it is;</li>
 *   <li>{@link #moved}: each node and network standing where blocks went is made again from its own saved data at the new place
 *   (the way Refined Storage loads them), replacing the empty one its block made as it was built there, and the old entry goes; a
 *   Network Card naming a receiver that moved names its new place; then every network of the world finds its nodes again.</li>
 * </ul>
 * A restore of a move stopped before this ran ({@link Shift#carries} false) keeps the old place's entries and drops the empty ones
 * the landing made.
 */
public final class RefinedStorageHandler implements RelocationHandler {
    private final Method instance, nodeManagerOf, networkManagerOf, registry, factoryFor, create;
    private final Method nodesAll, nodeGet, nodeSet, nodeRemove, nodesSave;
    private final Method nodePos, nodeId, nodeWrite;
    private final Method netsAll, netGet, netSet, netRemove, netsSave;
    private final Method netPos, netType, netWrite, netRead, netGraph, invalidate;
    private final Constructor<?> newNetwork;
    private final Object perform;
    private final Class<?> baseBlockEntity;
    private final Field unloaded;
    // RL-A9j
    // FR-6a
    private final Method diskManagerOf, diskRegistry, diskFactory, diskFromNbt, diskGet, diskSet, diskRemove, disksSave, diskWrite, diskType;
    private final Class<?> portable;
    private final Method nodeNetwork, disconnectAll, craftingOf, transmitterCard;
    private final Class<?> craftingManager, transmitter, receiver;
    private final Field tasksToRead;

    public RefinedStorageHandler() {
        try {
            Class<?> api = cls("apiimpl.API");
            Class<?> rsApi = cls("api.IRSAPI");
            Class<?> nodeManager = cls("api.network.node.INetworkNodeManager");
            Class<?> node = cls("api.network.node.INetworkNode");
            Class<?> networkManager = cls("api.network.INetworkManager");
            Class<?> network = cls("api.network.INetwork");
            Class<?> type = cls("api.network.NetworkType");
            Class<?> action = cls("api.util.Action");
            instance = api.getMethod("instance");
            nodeManagerOf = rsApi.getMethod("getNetworkNodeManager", ServerLevel.class);
            networkManagerOf = rsApi.getMethod("getNetworkManager", ServerLevel.class);
            registry = rsApi.getMethod("getNetworkNodeRegistry");
            factoryFor = cls("api.network.node.INetworkNodeRegistry").getMethod("get", ResourceLocation.class);
            create = cls("api.network.node.INetworkNodeFactory").getMethod("create", CompoundTag.class, Level.class, BlockPos.class);
            nodesAll = nodeManager.getMethod("all");
            nodeGet = nodeManager.getMethod("getNode", BlockPos.class);
            nodeSet = nodeManager.getMethod("setNode", BlockPos.class, node);
            nodeRemove = nodeManager.getMethod("removeNode", BlockPos.class);
            nodesSave = nodeManager.getMethod("markForSaving");
            nodePos = node.getMethod("getPos");
            nodeId = node.getMethod("getId");
            nodeWrite = node.getMethod("write", CompoundTag.class);
            netsAll = networkManager.getMethod("all");
            netGet = networkManager.getMethod("getNetwork", BlockPos.class);
            netSet = networkManager.getMethod("setNetwork", BlockPos.class, network);
            netRemove = networkManager.getMethod("removeNetwork", BlockPos.class);
            netsSave = networkManager.getMethod("markForSaving");
            netPos = network.getMethod("getPosition");
            netType = network.getMethod("getType");
            netWrite = network.getMethod("writeToNbt", CompoundTag.class);
            netRead = network.getMethod("readFromNbt", CompoundTag.class);
            netGraph = network.getMethod("getNodeGraph");
            invalidate = cls("api.network.INetworkNodeGraph").getMethod("invalidate", action, Level.class, BlockPos.class);
            newNetwork = cls("apiimpl.network.Network").getConstructor(Level.class, BlockPos.class, type);
            perform = action.getField("PERFORM").get(null);
            baseBlockEntity = cls("blockentity.BaseBlockEntity");
            unloaded = baseBlockEntity.getDeclaredField("unloaded");
            unloaded.setAccessible(true);
            nodeNetwork = node.getMethod("getNetwork");
            disconnectAll = cls("api.network.INetworkNodeGraph").getMethod("disconnectAll");
            craftingOf = network.getMethod("getCraftingManager");
            craftingManager = cls("apiimpl.autocrafting.CraftingManager");
            tasksToRead = Reflect.field(craftingManager, "tasksToRead");
            transmitter = cls("apiimpl.network.node.NetworkTransmitterNetworkNode");
            receiver = cls("apiimpl.network.node.NetworkReceiverNetworkNode");
            transmitterCard = transmitter.getMethod("getNetworkCard");
            Class<?> disks = cls("api.storage.disk.IStorageDiskManager"), disk = cls("api.storage.disk.IStorageDisk");
            diskManagerOf = rsApi.getMethod("getStorageDiskManager", ServerLevel.class);
            diskRegistry = rsApi.getMethod("getStorageDiskRegistry");
            diskFactory = cls("api.storage.disk.IStorageDiskRegistry").getMethod("get", ResourceLocation.class);
            diskFromNbt = cls("api.storage.disk.IStorageDiskFactory").getMethod("createFromNbt", ServerLevel.class, CompoundTag.class);
            diskGet = disks.getMethod("get", UUID.class);
            diskSet = disks.getMethod("set", UUID.class, disk);
            diskRemove = disks.getMethod("remove", UUID.class);
            disksSave = disks.getMethod("markForSaving");
            diskWrite = disk.getMethod("writeToNbt");
            diskType = disk.getMethod("getFactoryId");
            portable = cls("blockentity.grid.portable.PortableGridBlockEntity");
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Refined Storage is not the version BSP-Core's relocation knows (1.12)", e);
        }
    }

    private static Class<?> cls(String name) throws ClassNotFoundException {
        return Class.forName("com.refinedmods.refinedstorage." + name);
    }

    private static Object call(Method m, Object on, Object... args) {
        try {
            return m.invoke(on, args);
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause();
            if (cause instanceof RuntimeException r) {
                throw r;
            }
            throw new IllegalStateException(cause);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public String name() {
        return "Refined Storage";
    }

    /**
     * RL-A9j (review A4.3): a network whose cables are cut by the edge refuses: a node that goes beside one that stays, both in the same
     * network. A Network Transmitter and its Receiver are joined over any distance and are no cut.
     */
    @Override
    public String refusal(ServerLevel level, Box from, Box to) {
        Object nodes = call(nodeManagerOf, call(instance, null), level);
        for (Object node : (Collection<?>) call(nodesAll, nodes)) {
            BlockPos at = (BlockPos) call(nodePos, node);
            if (!RelocationHandlers.goes(from, at)) {
                continue;
            }
            Object net = call(nodeNetwork, node);
            if (net == null) {
                continue;
            }
            for (BlockPos p : Edges.staying(from, at, false)) {
                Object other = call(nodeGet, nodes, p);
                if (other != null && call(nodeNetwork, other) == net) {
                    return Edges.cut("Refined Storage network", at);
                }
            }
        }
        return null;
    }

    @Override
    public void beforeRemove(ServerLevel level, BlockPos pos, BlockEntity be) {
        if (baseBlockEntity.isInstance(be)) {
            try {
                unloaded.setBoolean(be, true); // its setRemoved then leaves the node, the network and their crafting tasks alone
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    @Override
    public void moved(ServerLevel level, Shift shift) {
        Object api = call(instance, null);
        Object nodes = call(nodeManagerOf, api, level);
        Object factories = call(registry, api);
        List<Object> going = new ArrayList<>();
        List<BlockPos> linked = new ArrayList<>(); // what wireless grids and Network Cards name: the networks and the receivers
        for (Object node : (Collection<?>) call(nodesAll, nodes)) {
            if (shift.covers((BlockPos) call(nodePos, node))) {
                going.add(node);
            }
        }
        for (Object node : going) {
            BlockPos from = (BlockPos) call(nodePos, node), to = shift.apply(from);
            if (receiver.isInstance(node)) {
                linked.add(from);
            }
            if (shift.carries() || call(nodeGet, nodes, to) == null) {
                ResourceLocation id = (ResourceLocation) call(nodeId, node);
                Object factory = call(factoryFor, factories, id);
                if (factory == null) {
                    BSPCore.LOGGER.error("BSP-Core relocation: Refined Storage has no node factory for {}; the node at {} stays there", id, from.toShortString());
                    continue;
                }
                CompoundTag data = (CompoundTag) call(nodeWrite, node, new CompoundTag());
                receivers(data, level, shift);
                call(nodeSet, nodes, to, call(create, factory, data, level, to));
            }
            call(nodeRemove, nodes, from);
        }
        call(nodesSave, nodes);

        Object networks = call(networkManagerOf, api, level);
        List<Object> nets = new ArrayList<>();
        for (Object net : (Collection<?>) call(netsAll, networks)) {
            if (shift.covers((BlockPos) call(netPos, net))) {
                nets.add(net);
            }
        }
        for (Object net : nets) {
            BlockPos from = (BlockPos) call(netPos, net), to = shift.apply(from);
            linked.add(from);
            if (shift.carries() || call(netGet, networks, to) == null) {
                Object made;
                try {
                    made = newNetwork.newInstance(level, to, call(netType, net));
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException(e);
                }
                CompoundTag data = written(net);
                containers(data, shift); // RL-A9j (review A4.1): each task's pattern names its crafter, or the task is dropped with its items
                made = call(netRead, made, data); // energy, redstone mode, crafting tasks, trackers
                Object fresh = call(netGet, networks, to);
                if (fresh != null) { // else Refined Storage drops what is still joined to it (a block that did not come from there) as a conflict
                    call(disconnectAll, call(netGraph, fresh));
                }
                call(netSet, networks, to, made);
            }
            call(disconnectAll, call(netGraph, net)); // RL-A9j: nothing left behind keeps working on the old network
            call(netRemove, networks, from); // not onRemoved: its tasks went with it
        }
        call(netsSave, networks);
        cards(level, nodes, shift);
        if (shift.carries()) { // else the move stopped before it was noted, and nothing went anywhere
            MovedLinks.get(level.getServer()).note(linked, shift);
        }
        for (Object net : List.copyOf((Collection<?>) call(netsAll, networks))) {
            call(invalidate, call(netGraph, net), perform, level, call(netPos, net)); // every network finds its nodes again
        }
    }

    /** A network's saved data, with crafting tasks read from disk and not begun again yet (it has not run since). */
    private CompoundTag written(Object net) {
        CompoundTag data = (CompoundTag) call(netWrite, net, new CompoundTag());
        Object crafting = call(craftingOf, net);
        if (craftingManager.isInstance(crafting) && Reflect.get(tasksToRead, crafting) instanceof ListTag waiting && !waiting.isEmpty()) {
            data.put("Tasks", waiting.copy());
        }
        return data;
    }

    @Override
    public List<String> outsideMods() {
        return List.of("refinedstorage", "extrastorage", "cabletiers");
    }

    /**
     * FR-6a: the nodes and networks standing in the place, and the contents of every disk they, a block or a mob there hold (kept by id in
     * one list for the whole server, {@code IStorageDiskManager}).
     */
    @Override
    public CompoundTag outside(ServerLevel level, Box box, Predicate<BlockPos> inside, List<Tag> data) {
        Object api = call(instance, null);
        ListTag nodes = new ListTag(), nets = new ListTag(), stores = new ListTag();
        for (Object node : (Collection<?>) call(nodesAll, call(nodeManagerOf, api, level))) {
            BlockPos at = (BlockPos) call(nodePos, node);
            if (box.contains(at) && inside.test(at)) {
                CompoundTag t = new CompoundTag();
                t.putLong("Pos", at.asLong());
                t.putString("Type", call(nodeId, node).toString());
                t.put("Data", (CompoundTag) call(nodeWrite, node, new CompoundTag()));
                nodes.add(t);
            }
        }
        for (Object net : (Collection<?>) call(netsAll, call(networkManagerOf, api, level))) {
            BlockPos at = (BlockPos) call(netPos, net);
            if (box.contains(at) && inside.test(at)) {
                CompoundTag t = new CompoundTag();
                t.putLong("Pos", at.asLong());
                t.putString("Type", ((Enum<?>) call(netType, net)).name());
                t.put("Data", written(net));
                nets.add(t);
            }
        }
        Object disks = call(diskManagerOf, api, level);
        Set<UUID> seen = new java.util.HashSet<>();
        java.util.function.Consumer<UUID> found = u -> {
            Object disk = seen.add(u) ? call(diskGet, disks, u) : null;
            if (disk != null) {
                CompoundTag t = new CompoundTag();
                t.putUUID("Id", u);
                t.putString("Type", call(diskType, disk).toString());
                t.put("Data", (CompoundTag) call(diskWrite, disk));
                stores.add(t);
            }
        };
        data.forEach(t -> Outside.ids(t, found));
        Outside.ids(nodes, found);
        CompoundTag out = new CompoundTag();
        out.put("Stores", stores);
        out.put("Nodes", nodes);
        out.put("Networks", nets);
        return out.copy(); // a stack's own tag may be in it
    }

    @Override
    public void outsideBack(ServerLevel level, Box box, Predicate<BlockPos> inside, CompoundTag saved, @javax.annotation.Nullable Shift shift) {
        Object api = call(instance, null);
        Object disks = call(diskManagerOf, api, level), types = call(diskRegistry, api);
        ListTag stores = saved.getList("Stores", Tag.TAG_COMPOUND);
        for (int i = 0; i < stores.size(); i++) {
            CompoundTag t = stores.getCompound(i);
            Object factory = call(diskFactory, types, new ResourceLocation(t.getString("Type")));
            if (factory == null) {
                throw new IllegalStateException("Refined Storage knows no disk of type " + t.getString("Type"));
            }
            Object made = call(diskFromNbt, factory, level.getServer().overworld(), t.getCompound("Data").copy());
            call(diskRemove, disks, t.getUUID("Id")); // it refuses to replace one
            call(diskSet, disks, t.getUUID("Id"), made);
        }
        call(disksSave, disks);

        // the nodes read their disks from the list as they are made, so they come after it
        Object nodes = call(nodeManagerOf, api, level), factories = call(registry, api), networks = call(networkManagerOf, api, level);
        for (Object net : List.copyOf((Collection<?>) call(netsAll, networks))) {
            BlockPos at = (BlockPos) call(netPos, net);
            if (box.contains(at) && inside.test(at)) {
                call(disconnectAll, call(netGraph, net));
                call(netRemove, networks, at);
            }
        }
        for (Object node : List.copyOf((Collection<?>) call(nodesAll, nodes))) {
            BlockPos at = (BlockPos) call(nodePos, node);
            if (box.contains(at) && inside.test(at)) {
                call(nodeRemove, nodes, at);
            }
        }
        List<BlockPos> linked = new ArrayList<>();
        ListTag list = saved.getList("Nodes", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag t = list.getCompound(i);
            BlockPos at = BlockPos.of(t.getLong("Pos"));
            Object factory = call(factoryFor, factories, new ResourceLocation(t.getString("Type")));
            if (factory == null) {
                throw new IllegalStateException("Refined Storage has no node factory for " + t.getString("Type"));
            }
            Object made = call(create, factory, t.getCompound("Data").copy(), level, at);
            call(nodeSet, nodes, at, made);
            if (shift != null && receiver.isInstance(made) && shift.covers(at.subtract(shift.offset()))) {
                linked.add(at.subtract(shift.offset()));
            }
        }
        call(nodesSave, nodes);
        list = saved.getList("Networks", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag t = list.getCompound(i);
            BlockPos at = BlockPos.of(t.getLong("Pos"));
            Object made = null;
            for (Object type : netType.getReturnType().getEnumConstants()) {
                if (((Enum<?>) type).name().equals(t.getString("Type"))) {
                    try {
                        made = newNetwork.newInstance(level, at, type);
                    } catch (ReflectiveOperationException e) {
                        throw new IllegalStateException(e);
                    }
                }
            }
            if (made == null) {
                throw new IllegalStateException("Refined Storage has no network of type " + t.getString("Type"));
            }
            call(netSet, networks, at, call(netRead, made, t.getCompound("Data").copy()));
            if (shift != null && shift.covers(at.subtract(shift.offset()))) {
                linked.add(at.subtract(shift.offset()));
            }
        }
        call(netsSave, networks);
        for (int x = box.min().getX() >> 4; x <= box.max().getX() >> 4; x++) {
            for (int z = box.min().getZ() >> 4; z <= box.max().getZ() >> 4; z++) {
                for (BlockEntity be : List.copyOf(level.getChunk(x, z).getBlockEntities().values())) {
                    if (portable.isInstance(be) && box.contains(be.getBlockPos()) && inside.test(be.getBlockPos())) {
                        be.onLoad(); // it holds its disk's contents itself since it loaded, and reads them again in this (its own method names client classes)
                    }
                }
            }
        }
        if (shift != null && !linked.isEmpty()) { // broken where the base stood: wireless grids and Network Cards find them at home
            MovedLinks.get(level.getServer()).note(linked, shift);
        }
        for (Object net : List.copyOf((Collection<?>) call(netsAll, networks))) {
            call(invalidate, call(netGraph, net), perform, level, call(netPos, net));
        }
    }

    /** Every {@code ContainerPos} (a pattern's crafter, a packed position) in {@code tag} follows the move. */
    static void containers(CompoundTag tag, Shift shift) {
        for (String k : List.copyOf(tag.getAllKeys())) {
            Tag t = tag.get(k);
            if (t instanceof net.minecraft.nbt.LongTag && k.equals("ContainerPos")) {
                shift.longPos(tag, k);
            } else if (t instanceof CompoundTag c) {
                containers(c, shift);
            } else if (t instanceof ListTag l && l.getElementType() == Tag.TAG_COMPOUND) {
                for (int i = 0; i < l.size(); i++) {
                    containers(l.getCompound(i), shift);
                }
            }
        }
    }

    /** RL-A9j (review A4.7): a Network Transmitter that stayed behind, in any world, whose card names a Receiver that moved names its new place. */
    private void cards(ServerLevel moved, Object movedNodes, Shift shift) {
        Object api = call(instance, null);
        for (ServerLevel level : moved.getServer().getAllLevels()) {
            Object nodes = level == moved ? movedNodes : call(nodeManagerOf, api, level);
            boolean changed = false;
            for (Object node : List.copyOf((Collection<?>) call(nodesAll, nodes))) {
                if (!transmitter.isInstance(node)) {
                    continue;
                }
                var card = (net.minecraftforge.items.IItemHandlerModifiable) call(transmitterCard, node);
                net.minecraft.world.item.ItemStack stack = card.getStackInSlot(0);
                if (stack.getTag() == null || !stack.getTag().contains("Dimension", Tag.TAG_STRING)) {
                    continue;
                }
                net.minecraft.world.item.ItemStack now = stack.copy();
                receivers(now.getOrCreateTag(), moved, shift);
                if (!now.getTag().equals(stack.getTag())) {
                    card.setStackInSlot(0, now); // the transmitter reads its receiver from it again
                    changed = true;
                }
            }
            if (changed) {
                call(nodesSave, nodes);
            }
        }
    }

    /** A Network Card ({@code ReceiverX/Y/Z}, {@code Dimension}) naming a receiver that moved names its new place. */
    static void receivers(CompoundTag tag, ServerLevel level, Shift shift) {
        if (tag.contains("ReceiverX", Tag.TAG_INT) && tag.contains("ReceiverY", Tag.TAG_INT) && tag.contains("ReceiverZ", Tag.TAG_INT)
                && (!tag.contains("Dimension", Tag.TAG_STRING) || tag.getString("Dimension").equals(level.dimension().location().toString()))) {
            MovedLinks.follow(tag, "Receiver"); // one that was behind already (this move is not noted yet)
            BlockPos p = new BlockPos(tag.getInt("ReceiverX"), tag.getInt("ReceiverY"), tag.getInt("ReceiverZ"));
            if (shift.covers(p)) {
                BlockPos q = shift.apply(p);
                tag.putInt("ReceiverX", q.getX());
                tag.putInt("ReceiverY", q.getY());
                tag.putInt("ReceiverZ", q.getZ());
                MovedLinks.settle(tag, "Receiver");
            }
        }
        for (String k : tag.getAllKeys()) {
            Tag t = tag.get(k);
            if (t instanceof CompoundTag c) {
                receivers(c, level, shift);
            } else if (t instanceof ListTag l && l.getElementType() == Tag.TAG_COMPOUND) {
                for (int i = 0; i < l.size(); i++) {
                    receivers(l.getCompound(i), level, shift);
                }
            }
        }
    }
}
