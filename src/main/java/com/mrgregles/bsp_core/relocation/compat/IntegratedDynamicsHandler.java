package com.mrgregles.bsp_core.relocation.compat;

import com.mrgregles.bsp_core.relocation.Box;
import com.mrgregles.bsp_core.relocation.RelocationHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.lang.reflect.Method;

/**
 * Integrated Dynamics in a move (Completion Plan RL-A5, sweep finding): its networks live in world data
 * ({@code integrateddynamics_Networks}) as objects naming their elements' positions. A break takes a block's path element out of its
 * network ({@code CableHelpers.onCableRemoving}); a move runs no break, so the old network lived on at the old place while the
 * landing's blocks formed a new one. Invalidating the elements is not enough: Integrated Dynamics keeps invalidated elements (that is
 * how a chunk unload works) and the network with them. Before a block of the Integrated family leaves, its path element is taken out
 * of its network as a break does, without the break's drops. In {@link #moved} the landing's blocks form their networks at once (as
 * their first tick would), and networks left empty are ended and taken out of the world data. Reflection only.
 */
public final class IntegratedDynamicsHandler implements RelocationHandler {
    private final Method carrierAt, pathAt, getNetwork, setNetwork, removePath, initNetwork, side, element, position;
    private final java.lang.reflect.Field cluster;
    /**
     * Where each network taken apart by the move began (its path element with no side): the landing's network is begun there again,
     * so it is walked the same way and its rows (each element with the side it was reached from) read as before. Until {@link #moved}.
     */
    private final java.util.List<net.minecraft.core.GlobalPos> roots = new java.util.ArrayList<>();
    private final java.util.Set<Object> seen = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());

    public IntegratedDynamicsHandler() {
        try {
            Class<?> network = Class.forName("org.cyclops.integrateddynamics.api.network.INetwork");
            Class<?> carrier = Class.forName("org.cyclops.integrateddynamics.api.network.INetworkCarrier");
            carrierAt = Class.forName("org.cyclops.integrateddynamics.core.helper.NetworkHelpers")
                    .getMethod("getNetworkCarrier", BlockGetter.class, BlockPos.class, Direction.class);
            pathAt = Class.forName("org.cyclops.integrateddynamics.core.helper.CableHelpers")
                    .getMethod("getPathElement", BlockGetter.class, BlockPos.class, Direction.class);
            getNetwork = carrier.getMethod("getNetwork");
            setNetwork = carrier.getMethod("setNetwork", network);
            removePath = network.getMethod("removePathElement", Class.forName("org.cyclops.integrateddynamics.api.path.IPathElement"), Direction.class);
            initNetwork = Class.forName("org.cyclops.integrateddynamics.core.helper.NetworkHelpers")
                    .getMethod("initNetwork", net.minecraft.world.level.Level.class, BlockPos.class, Direction.class);
            Class<?> sided = Class.forName("org.cyclops.integrateddynamics.api.path.ISidedPathElement");
            side = sided.getMethod("getSide");
            element = sided.getMethod("getPathElement");
            position = Class.forName("org.cyclops.integrateddynamics.api.path.IPathElement").getMethod("getPosition");
            cluster = Reflect.field(Class.forName("org.cyclops.integrateddynamics.core.network.Network"), "baseCluster");
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public String name() {
        return "Integrated Dynamics";
    }

    /**
     * The landing's blocks join their networks now, as their first tick would ({@code NetworkHelpers.initNetwork} for a block whose
     * carrier has none yet: one call forms the whole connected network), so the landing holds its network in the move's own tick.
     * Networks the move ended (every element gone) are taken out of the world data, as a break's next tick would.
     */
    @Override
    public void moved(ServerLevel level, com.mrgregles.bsp_core.relocation.Shift shift) {
        try {
            ServerLevel there = shift.otherWorld() ? level.getServer().getLevel(shift.toDimension()) : level;
            if (there != null && shift.carries()) {
                noteStanding(level, shift);
                for (net.minecraft.core.GlobalPos r : roots) { // each network begun where it began before
                    if (shift.covers(r)) {
                        start(there, shift.apply(r.pos()));
                    }
                }
                Box to = shift.to();
                for (int cx = to.minChunkX(); cx <= to.maxChunkX(); cx++) {
                    for (int cz = to.minChunkZ(); cz <= to.maxChunkZ(); cz++) {
                        for (BlockEntity be : java.util.List.copyOf(there.getChunk(cx, cz).getBlockEntities().values())) {
                            BlockPos p = be.getBlockPos();
                            if (!to.contains(p) || !shift.covers(p.subtract(shift.offset())) || !integrated(be)) {
                                continue;
                            }
                            start(there, p);
                        }
                    }
                }
            }
            forgotten(level.dimension(), shift.from());
            endEmpty();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** This move's own notes only: another move may be under way between its lifting and its landing (RL-A9j, review A4.6). */
    @Override
    public void forgotten(net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> world, Box from) {
        roots.removeIf(r -> r.dimension().equals(world) && from.contains(r.pos()));
        if (roots.isEmpty()) {
            seen.clear();
        }
    }

    private Object networkAt(ServerLevel level, BlockPos p) throws ReflectiveOperationException {
        Object carrier = level.getChunkSource().getChunkNow(p.getX() >> 4, p.getZ() >> 4) == null ? null
                : ((LazyOptional<?>) carrierAt.invoke(null, level, p, null)).orElse(null);
        return carrier == null ? null : getNetwork.invoke(carrier);
    }

    /** RL-A9j (review A4.6): a network cut by the edge refuses: the pieces left behind would stay one network with nothing between them. */
    @Override
    public String refusal(ServerLevel level, Box from, Box to) {
        try {
            for (BlockEntity be : com.mrgregles.bsp_core.relocation.Edges.going(level, from, BlockEntity.class)) {
                if (!integrated(be)) {
                    continue;
                }
                Object net = networkAt(level, be.getBlockPos());
                if (net == null) {
                    continue;
                }
                for (BlockPos p : com.mrgregles.bsp_core.relocation.Edges.staying(from, be.getBlockPos(), false)) {
                    if (networkAt(level, p) == net) {
                        return com.mrgregles.bsp_core.relocation.Edges.cut("Integrated Dynamics network", be.getBlockPos());
                    }
                }
            }
            return null;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Networks the move ended (every element gone) are taken out of the world data, as a break's next tick would. */
    private void endEmpty() throws ReflectiveOperationException {
        Object mod = Class.forName("org.cyclops.integrateddynamics.IntegratedDynamics").getField("_instance").get(null);
        Class<?> storageClass = Class.forName("org.cyclops.integrateddynamics.core.persist.world.NetworkWorldStorage");
        Object storage = storageClass.getMethod("getInstance", Class.forName("org.cyclops.cyclopscore.init.ModBase")).invoke(null, mod);
        Class<?> net = Class.forName("org.cyclops.integrateddynamics.api.network.INetwork");
        for (Object n : java.util.List.copyOf((java.util.Set<?>) storageClass.getMethod("getNetworks").invoke(storage))) {
            if ((Boolean) net.getMethod("isKilled").invoke(n) || (Boolean) net.getMethod("killIfEmpty").invoke(n)) {
                storageClass.getMethod("removeInvalidatedNetwork", net).invoke(storage, n);
            }
        }
    }

    /** RL-A7e: where each network taken apart as {@code from}'s blocks were lifted began (kept in the journal for a stopped move's restore). */
    @Override
    public net.minecraft.nbt.CompoundTag note(ServerLevel level, Box from) {
        java.util.List<Long> at = new java.util.ArrayList<>();
        for (net.minecraft.core.GlobalPos r : roots) {
            if (r.dimension().equals(level.dimension()) && from.contains(r.pos())) {
                at.add(r.pos().asLong());
            }
        }
        net.minecraft.nbt.CompoundTag out = new net.minecraft.nbt.CompoundTag();
        if (!at.isEmpty()) {
            out.putLongArray("Roots", at);
        }
        return out;
    }

    /**
     * RL-A7e: a move stopped before its landing was built took its networks apart as it lifted the blocks and never formed them at the
     * landing: they are formed again at home, each begun where it began before (so its rows read as before), then any other block of
     * the family; networks left empty are ended.
     */
    @Override
    public void restoreNote(ServerLevel level, Box home, net.minecraft.nbt.CompoundTag note) {
        try {
            long[] at = note.getLongArray("Roots");
            int[] sides = note.getIntArray("Sides"); // FR-7: a rollback's copy only
            for (int i = 0; i < at.length; i++) {
                BlockPos p = BlockPos.of(at[i]);
                if (home.contains(p)) {
                    start(level, p, i < sides.length && sides[i] >= 0 ? Direction.from3DDataValue(sides[i]) : null);
                }
            }
            for (int cx = home.minChunkX(); cx <= home.maxChunkX(); cx++) {
                for (int cz = home.minChunkZ(); cz <= home.maxChunkZ(); cz++) {
                    for (BlockEntity be : java.util.List.copyOf(level.getChunk(cx, cz).getBlockEntities().values())) {
                        if (home.contains(be.getBlockPos()) && integrated(be)) {
                            start(level, be.getBlockPos());
                        }
                    }
                }
            }
            endEmpty();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Notes where {@code network} began, the first time it is seen. */
    private void noteRoot(ServerLevel level, Object network) throws ReflectiveOperationException {
        if (network != null && seen.add(network) && cluster.getDeclaringClass().isInstance(network)) {
            for (Object e : (java.util.Collection<?>) cluster.get(network)) {
                if (side.invoke(e) == null) {
                    Object dim = position.invoke(element.invoke(e));
                    roots.add(net.minecraft.core.GlobalPos.of(level.dimension(), (BlockPos) dim.getClass().getMethod("getBlockPos").invoke(dim)));
                    break;
                }
            }
        }
    }

    /**
     * RL-A9k: the networks still standing where the blocks come from. A stopped move's restore puts the base back while its landing
     * stands (it is cleared after), so nothing was lifted there yet to note where they began.
     */
    private void noteStanding(ServerLevel level, com.mrgregles.bsp_core.relocation.Shift shift) throws ReflectiveOperationException {
        Box from = shift.from();
        for (int cx = from.minChunkX(); cx <= from.maxChunkX(); cx++) {
            for (int cz = from.minChunkZ(); cz <= from.maxChunkZ(); cz++) {
                var chunk = level.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) {
                    continue;
                }
                for (BlockEntity be : java.util.List.copyOf(chunk.getBlockEntities().values())) {
                    if (shift.covers(be.getBlockPos()) && integrated(be)) {
                        noteRoot(level, networkAt(level, be.getBlockPos()));
                    }
                }
            }
        }
    }

    /** The network of the block at {@code p}, begun there unless it has one. */
    private void start(ServerLevel level, BlockPos p) throws ReflectiveOperationException {
        start(level, p, null);
    }

    private void start(ServerLevel level, BlockPos p, @javax.annotation.Nullable Direction from) throws ReflectiveOperationException {
        Object carrier = ((LazyOptional<?>) carrierAt.invoke(null, level, p, null)).orElse(null);
        if (carrier != null && getNetwork.invoke(carrier) == null) {
            initNetwork.invoke(null, level, p, from);
        }
    }

    private static boolean integrated(BlockEntity be) {
        var id = net.minecraftforge.registries.ForgeRegistries.BLOCK_ENTITY_TYPES.getKey(be.getType());
        return id != null && id.getNamespace().startsWith("integrated");
    }

    @Override
    public void beforeRemove(ServerLevel level, BlockPos pos, BlockEntity be) {
        if (!integrated(be)) {
            return;
        }
        try { // CableHelpers.onCableRemoving after its drops: the carrier lets go of its network, the network of the path element
            Object carrier = ((LazyOptional<?>) carrierAt.invoke(null, level, pos, null)).orElse(null);
            Object network = carrier == null ? null : getNetwork.invoke(carrier);
            Object path = ((LazyOptional<?>) pathAt.invoke(null, level, pos, null)).orElse(null);
            noteRoot(level, network);
            if (network != null && path != null) {
                setNetwork.invoke(carrier, (Object) null);
                removePath.invoke(network, path, null);
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** FR-7: where the networks of the place began, so that they are walked the same way once its blocks stand again. */
    @Override
    public net.minecraft.nbt.CompoundTag outside(ServerLevel level, com.mrgregles.bsp_core.relocation.Box box, java.util.function.Predicate<BlockPos> inside, java.util.List<net.minecraft.nbt.Tag> data) {
        try {
            java.util.Set<Object> nets = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
            java.util.List<Long> at = new java.util.ArrayList<>();
            java.util.List<Integer> sides = new java.util.ArrayList<>();
            boolean any = false;
            for (BlockEntity be : Reflect.standing(level, box, inside)) {
                Object net = integrated(be) ? networkAt(level, be.getBlockPos()) : null;
                any |= integrated(be);
                if (net == null || !nets.add(net) || !cluster.getDeclaringClass().isInstance(net)) {
                    continue;
                }
                Object root = null; // what a break left over began at a side, the one the broken block was on
                for (Object e : (java.util.Collection<?>) cluster.get(net)) {
                    if (root == null || side.invoke(e) == null) {
                        root = e;
                    }
                }
                if (root != null) {
                    Object dim = position.invoke(element.invoke(root));
                    at.add(((BlockPos) dim.getClass().getMethod("getBlockPos").invoke(dim)).asLong());
                    sides.add(side.invoke(root) instanceof Direction d ? d.get3DDataValue() : -1);
                }
            }
            if (!any) {
                return null;
            }
            net.minecraft.nbt.CompoundTag out = new net.minecraft.nbt.CompoundTag();
            out.putLongArray("Roots", at);
            out.putIntArray("Sides", sides);
            return out;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The networks what came home from the landing formed are taken apart, and all are formed again, each begun where it began. */
    @Override
    public void outsideBack(ServerLevel level, com.mrgregles.bsp_core.relocation.Box box, java.util.function.Predicate<BlockPos> inside, net.minecraft.nbt.CompoundTag saved,
                            @javax.annotation.Nullable com.mrgregles.bsp_core.relocation.Shift shift) {
        try {
            for (BlockEntity be : Reflect.standing(level, box, inside)) {
                Object net = integrated(be) ? networkAt(level, be.getBlockPos()) : null;
                Object path = net == null ? null : ((LazyOptional<?>) pathAt.invoke(null, level, be.getBlockPos(), null)).orElse(null);
                if (path != null) {
                    setNetwork.invoke(((LazyOptional<?>) carrierAt.invoke(null, level, be.getBlockPos(), null)).orElse(null), (Object) null);
                    removePath.invoke(net, path, null);
                }
            }
            restoreNote(level, box, saved);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }
}
