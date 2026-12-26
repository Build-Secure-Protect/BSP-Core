package com.mrgregles.bsp_core.relocation.compat;

import com.mrgregles.bsp_core.relocation.Box;
import com.mrgregles.bsp_core.relocation.BoxScan;
import com.mrgregles.bsp_core.relocation.Edges;
import com.mrgregles.bsp_core.relocation.RelocationHandler;
import com.mrgregles.bsp_core.relocation.RelocationHandlers;
import com.mrgregles.bsp_core.relocation.Shift;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/**
 * XNet in a relocation (RL-5g), by reflection.
 *
 * <p>XNet keeps its cable network in a world blob ({@code XNetBlobData}, a {@code WorldBlob} per world): every cable segment's colour,
 * every connector's consumer id and every controller's network id, keyed by position, written by the blocks' {@code setPlacedBy} and
 * taken out by their {@code onRemove}. A controller's channels name connectors by consumer id, which the blob turns into positions. A
 * move runs neither, so the landing's cables were in no network and the blob still listed the old place. {@link #moved} takes each
 * moved block's entry out of the blob at the old place and puts it back at the new one with the same colour, consumer id and network
 * id, so the controller's channels find their connectors at the landing.
 *
 * <p>Refused: the wireless router, whose channel is kept by its position in another store ({@code XNetWirelessChannels}).
 */
public final class XNetHandler implements RelocationHandler {
    private final Method blobData, worldBlob, saveTopology;
    private final Method colorAt, consumerAt, providerPosition, removeSegment, createSegment, createConsumer, createProvider;
    private final Method networksAt;
    /** Of a colour, a consumer id and a network id, each a record of one number ({@code id}). */
    private final java.lang.reflect.Constructor<?>[] ids;
    @Nullable
    private final Block wirelessRouter;

    public XNetHandler() {
        try {
            Class<?> data = Class.forName("mcjty.xnet.multiblock.XNetBlobData");
            Class<?> blob = Class.forName("mcjty.xnet.multiblock.WorldBlob");
            Class<?> color = Class.forName("mcjty.xnet.multiblock.ColorId");
            Class<?> consumer = Class.forName("mcjty.rftoolsbase.api.xnet.keys.ConsumerId");
            Class<?> network = Class.forName("mcjty.rftoolsbase.api.xnet.keys.NetworkId");
            blobData = data.getMethod("get", Level.class);
            worldBlob = data.getMethod("getWorldBlob", Level.class);
            saveTopology = data.getMethod("saveTopology", Level.class);
            colorAt = blob.getMethod("getColorAt", BlockPos.class);
            consumerAt = blob.getMethod("getConsumerAt", BlockPos.class);
            providerPosition = blob.getMethod("getProviderPosition", network);
            removeSegment = blob.getMethod("removeCableSegment", BlockPos.class);
            createSegment = blob.getMethod("createCableSegment", BlockPos.class, color);
            createConsumer = blob.getMethod("createNetworkConsumer", BlockPos.class, color, consumer);
            createProvider = blob.getMethod("createNetworkProvider", BlockPos.class, color, network);
            networksAt = blob.getMethod("getNetworksAt", BlockPos.class);
            ids = new java.lang.reflect.Constructor<?>[] {color.getConstructor(int.class), consumer.getConstructor(int.class), network.getConstructor(int.class)};
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("XNet is not the version BSP-Core's relocation knows (6.1)", e);
        }
        Block router = ForgeRegistries.BLOCKS.getValue(new net.minecraft.resources.ResourceLocation("xnet", "wireless_router"));
        wirelessRouter = router == null || router == net.minecraft.world.level.block.Blocks.AIR ? null : router;
    }

    @Override
    public String name() {
        return "XNet";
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

    @Nullable
    @Override
    public String refusal(ServerLevel level, Box from, Box to) {
        if (wirelessRouter != null) {
            BlockPos at = com.mrgregles.bsp_core.relocation.RelocationHandlers.find(level, from, s -> s.is(wirelessRouter));
            if (at != null) {
                return "The XNet Wireless Router at " + at.toShortString() + " keeps its channel by position and is not moved yet.";
            }
        }
        // RL-A9j: a cable network cut by the edge
        Object blob = null;
        for (BlockPos at : BoxScan.all(level, from, s -> isXNet(s.getBlock()))) {
            if (!RelocationHandlers.goes(from, at)) {
                continue;
            }
            for (BlockPos p : Edges.staying(from, at, false)) {
                if (level.getChunkSource().getChunkNow(p.getX() >> 4, p.getZ() >> 4) == null || !isXNet(level.getBlockState(p).getBlock())) {
                    continue;
                }
                blob = blob != null ? blob : call(worldBlob, call(blobData, null, level), level);
                Object color = call(colorAt, blob, at);
                if (color != null && color.equals(call(colorAt, blob, p))
                        && !java.util.Collections.disjoint((java.util.Collection<?>) call(networksAt, blob, at), (java.util.Collection<?>) call(networksAt, blob, p))) {
                    return Edges.cut("XNet network", at);
                }
            }
        }
        return null;
    }

    private record Entry(BlockPos from, BlockPos to, Object color, @Nullable Object consumer, @Nullable Object network) {}

    @Override
    public void moved(ServerLevel level, Shift shift) {
        if (shift.otherWorld()) {
            return; // XNet blocks never go to another world (refused); a move or restore between worlds holds none (RL-A5)
        }
        Object data = call(blobData, null, level);
        Object blob = call(worldBlob, data, level);
        List<Entry> entries = new ArrayList<>();
        // the moved XNet blocks stand at their new place now: their entries are still at the old one
        for (BlockPos to : BoxScan.all(level, shift.to(), s -> isXNet(s.getBlock()))) {
            BlockPos from = to.subtract(shift.offset());
            if (!shift.covers(from)) {
                continue;
            }
            Object color = call(colorAt, blob, from);
            if (color == null) {
                continue; // nothing kept at the old place (a restore of a move stopped before this ran: it never left)
            }
            entries.add(new Entry(from, to, color, call(consumerAt, blob, from), made(blob, from)));
        }
        if (entries.isEmpty()) {
            return;
        }
        for (Entry e : entries) {
            call(removeSegment, blob, e.from());
        }
        put(blob, entries);
        call(saveTopology, data, level);
    }

    /** The network the block at {@code at} makes: a controller's, or a router's (RL-A9j, review A4.5). */
    @Nullable
    private Object made(Object blob, BlockPos at) {
        Object network = null;
        for (Object id : (java.util.Collection<?>) call(networksAt, blob, at)) {
            if (at.equals(call(providerPosition, blob, id))) {
                network = id;
            }
        }
        return network;
    }

    private void put(Object blob, List<Entry> entries) {
        for (Entry e : entries) {
            if (e.network() != null) {
                call(createProvider, blob, e.to(), e.color(), e.network());
            } else if (e.consumer() != null) {
                call(createConsumer, blob, e.to(), e.color(), e.consumer());
            } else {
                call(createSegment, blob, e.to(), e.color());
            }
        }
    }

    private static boolean isXNet(Block b) {
        var key = ForgeRegistries.BLOCKS.getKey(b);
        return key != null && key.getNamespace().equals("xnet");
    }

    private static void number(net.minecraft.nbt.CompoundTag t, String key, @Nullable Object id) {
        if (id != null) {
            try {
                t.putInt(key, (Integer) id.getClass().getMethod("id").invoke(id));
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    @Nullable
    private Object id(net.minecraft.nbt.CompoundTag t, String key, int kind) {
        try {
            return t.contains(key) ? ids[kind].newInstance(t.getInt(key)) : null;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** FR-7: the colour, consumer and network of cables broken at the landing: a controller's channels name connectors by them. */
    @Override
    public net.minecraft.nbt.CompoundTag outside(ServerLevel level, com.mrgregles.bsp_core.relocation.Box box, java.util.function.Predicate<BlockPos> inside, List<net.minecraft.nbt.Tag> data) {
        List<BlockPos> all = BoxScan.all(level, box, s -> isXNet(s.getBlock()));
        if (all.isEmpty()) {
            return null;
        }
        Object blob = call(worldBlob, call(blobData, null, level), level);
        net.minecraft.nbt.ListTag rows = new net.minecraft.nbt.ListTag();
        for (BlockPos p : all) {
            Object color = inside.test(p) ? call(colorAt, blob, p) : null;
            if (color != null) {
                net.minecraft.nbt.CompoundTag t = Reflect.at(p);
                number(t, "Color", color);
                number(t, "Consumer", call(consumerAt, blob, p));
                number(t, "Network", made(blob, p));
                rows.add(t);
            }
        }
        return Reflect.rows(rows);
    }

    @Override
    public void outsideBack(ServerLevel level, com.mrgregles.bsp_core.relocation.Box box, java.util.function.Predicate<BlockPos> inside, net.minecraft.nbt.CompoundTag saved,
                            @javax.annotation.Nullable Shift shift) {
        Object data = call(blobData, null, level), blob = call(worldBlob, data, level);
        List<Entry> entries = new ArrayList<>();
        for (net.minecraft.nbt.CompoundTag t : Reflect.rows(saved)) {
            BlockPos p = Reflect.at(t);
            if (isXNet(level.getBlockState(p).getBlock())) {
                entries.add(new Entry(p, p, id(t, "Color", 0), id(t, "Consumer", 1), id(t, "Network", 2)));
                if (call(colorAt, blob, p) != null) {
                    call(removeSegment, blob, p);
                }
            }
        }
        put(blob, entries);
        call(saveTopology, data, level);
    }
}
