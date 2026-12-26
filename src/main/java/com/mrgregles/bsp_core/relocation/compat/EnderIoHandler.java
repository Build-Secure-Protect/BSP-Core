package com.mrgregles.bsp_core.relocation.compat;

import com.mrgregles.bsp_core.relocation.RelocationHandler;
import com.mrgregles.bsp_core.relocation.Shift;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Ender IO in a relocation (RL-5e), by reflection.
 *
 * <ul>
 *   <li><b>Conduits:</b> a conduit's nodes live in conduit graphs in memory (and in {@code ConduitSavedData} while unloaded); when a
 *   conduit block is removed, its block's {@code onRemove} calls {@code destroyAllConnections}, which takes the nodes out of their
 *   graphs and tells the neighbouring conduits. A move runs no {@code onRemove}, so conduits left outside the box stayed joined to
 *   nodes at the old place. {@link #beforeRemove} does what {@code onRemove} does (nothing drops: only a player's break drops the
 *   conduit and its filters). At the landing each conduit makes a fresh node from its own saved data as it loads and joins its
 *   neighbours, as after a chunk load.</li>
 *   <li><b>Travel anchors:</b> the name, icon and visibility live in {@code TravelSavedData} keyed by position, removed only by the
 *   block's {@code onRemove}. {@link #moved} moves each covered target to the new position (clients are told), replacing the
 *   nameless one the anchor made for itself if it was asked for its name at the landing.</li>
 *   <li><b>Lights (RL-A5):</b> a lit powered light fills the air round it with light nodes, each naming its light by absolute position
 *   ({@code BlockPos}). {@link #rewrite} points a moved node at its moved light; a node whose light did not move keeps its link.</li>
 * </ul>
 */
public final class EnderIoHandler implements RelocationHandler {
    private final Class<?> conduitEntity;
    private final Method destroyAll;
    private final Method travelData, targets, getTarget, addTarget, removeTarget, targetPos;
    private final Method serialize, deserialize;

    public EnderIoHandler() {
        try {
            conduitEntity = Class.forName("com.enderio.conduits.common.conduit.block.ConduitBlockEntity");
            destroyAll = conduitEntity.getMethod("destroyAllConnections");
            Class<?> data = Class.forName("com.enderio.base.common.travel.TravelSavedData");
            Class<?> target = Class.forName("com.enderio.api.travel.ITravelTarget");
            travelData = data.getMethod("getTravelData", Level.class);
            targets = data.getMethod("getTravelTargets");
            getTarget = data.getMethod("getTravelTarget", BlockPos.class);
            addTarget = data.getMethod("addTravelTarget", Level.class, target);
            removeTarget = data.getMethod("removeTravelTargetAt", Level.class, BlockPos.class);
            targetPos = target.getMethod("getPos");
            Class<?> registry = Class.forName("com.enderio.api.travel.TravelRegistry");
            serialize = registry.getMethod("serialize", target);
            deserialize = registry.getMethod("deserialize", CompoundTag.class);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Ender IO is not the version BSP-Core's relocation knows (6.2)", e);
        }
    }

    @Override
    public String name() {
        return "Ender IO";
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

    @Override
    public void rewrite(ServerLevel level, net.minecraft.world.level.block.state.BlockState state, CompoundTag tag, Shift shift) {
        if (tag.getString("id").equals("enderio:light_node") && tag.contains("BlockPos", net.minecraft.nbt.Tag.TAG_COMPOUND)) {
            shift.flatPos(tag.getCompound("BlockPos"), "X", "Y", "Z");
        }
    }

    @Override
    public void beforeRemove(ServerLevel level, BlockPos pos, BlockEntity be) {
        if (conduitEntity.isInstance(be)) {
            call(destroyAll, be); // out of its graphs, neighbours told: what the block's onRemove does
        }
    }

    @Override
    public void moved(ServerLevel level, Shift shift) {
        Object data = call(travelData, null, level);
        List<Object> going = new ArrayList<>();
        for (Object t : (Collection<?>) call(targets, data)) {
            if (shift.covers((BlockPos) call(targetPos, t))) {
                going.add(t);
            }
        }
        for (Object t : going) {
            BlockPos from = (BlockPos) call(targetPos, t), to = shift.apply(from);
            if (shift.carries() || ((Optional<?>) call(getTarget, data, to)).isEmpty()) {
                CompoundTag tag = (CompoundTag) call(serialize, null, t); // {name: its kind, data: {BlockPos, ...}}
                tag.getCompound("data").put("BlockPos", NbtUtils.writeBlockPos(to));
                Optional<?> moved = (Optional<?>) call(deserialize, null, tag);
                if (moved.isEmpty()) {
                    continue; // a target type Ender IO can't read back: it stays where it is
                }
                call(addTarget, data, level, moved.get());
            }
            call(removeTarget, data, level, from);
        }
    }

    private List<Object> here(Object data, com.mrgregles.bsp_core.relocation.Box box, java.util.function.Predicate<BlockPos> inside) {
        List<Object> out = new ArrayList<>();
        for (Object t : (Collection<?>) call(targets, data)) {
            if (Reflect.in(box, inside, (BlockPos) call(targetPos, t))) {
                out.add(t);
            }
        }
        return out;
    }

    /** FR-7: an anchor broken at the landing lost its name, icon and visibility: they are in no block. */
    @Override
    public net.minecraft.nbt.CompoundTag outside(ServerLevel level, com.mrgregles.bsp_core.relocation.Box box, java.util.function.Predicate<BlockPos> inside, List<net.minecraft.nbt.Tag> data) {
        net.minecraft.nbt.ListTag rows = new net.minecraft.nbt.ListTag();
        for (Object t : here(call(travelData, null, level), box, inside)) {
            rows.add((CompoundTag) call(serialize, null, t));
        }
        return Reflect.rows(rows);
    }

    @Override
    public void outsideBack(ServerLevel level, com.mrgregles.bsp_core.relocation.Box box, java.util.function.Predicate<BlockPos> inside, net.minecraft.nbt.CompoundTag saved,
                            @javax.annotation.Nullable Shift shift) {
        Object data = call(travelData, null, level);
        here(data, box, inside).forEach(t -> call(removeTarget, data, level, call(targetPos, t)));
        for (CompoundTag t : Reflect.rows(saved)) {
            ((Optional<?>) call(deserialize, null, t)).ifPresent(x -> call(addTarget, data, level, x));
        }
    }
}
