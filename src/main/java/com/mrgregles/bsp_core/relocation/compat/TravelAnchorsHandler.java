package com.mrgregles.bsp_core.relocation.compat;

import com.mrgregles.bsp_core.relocation.RelocationHandler;
import com.mrgregles.bsp_core.relocation.Shift;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static com.mrgregles.bsp_core.relocation.compat.Reflect.call;
import static com.mrgregles.bsp_core.relocation.compat.Reflect.get;

/**
 * Travel Anchors in a relocation (RL-5l1), by reflection.
 *
 * <p>The world's anchor list ({@code TravelAnchorList}, saved data) holds each anchor's name and look by position; players travel to
 * the positions in it. An anchor adds itself when it loads, so the landing's anchors were listed, but the old place's entries were
 * only taken off by the block's {@code onRemove}, which a move never runs: players could still travel to the old place (and a
 * restore after a move stopped partway would not list home again). {@link #moved} moves each entry standing where blocks went to the
 * new position, through the list's own {@code setAnchor}, which also tells players' clients.
 */
public final class TravelAnchorsHandler implements RelocationHandler {
    private final Method list, setAnchor;
    private final Field anchors, entryName, entryState;

    public TravelAnchorsHandler() {
        try {
            Class<?> l = Class.forName("de.castcrafter.travelanchors.TravelAnchorList");
            Class<?> entry = Class.forName("de.castcrafter.travelanchors.TravelAnchorList$Entry");
            list = l.getMethod("get", Level.class);
            setAnchor = l.getMethod("setAnchor", Level.class, BlockPos.class, String.class, BlockState.class);
            anchors = l.getField("anchors");
            entryName = entry.getField("name");
            entryState = entry.getField("state");
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Travel Anchors is not the version BSP-Core's relocation knows (5.0)", e);
        }
    }

    @Override
    public String name() {
        return "Travel Anchors";
    }

    @Override
    public void moved(ServerLevel level, Shift shift) {
        Object data = call(list, null, level);
        Map<?, ?> all = (Map<?, ?>) get(anchors, data);
        List<BlockPos> covered = new ArrayList<>();
        for (Object k : all.keySet()) {
            if (k instanceof BlockPos p && shift.covers(p)) {
                covered.add(p);
            }
        }
        for (BlockPos p : covered) {
            Object e = all.get(p);
            String name = (String) get(entryName, e);
            BlockState look = (BlockState) get(entryState, e);
            call(setAnchor, data, level, p, null, null); // the old place is no longer a destination
            BlockPos q = shift.apply(p);
            if (shift.carries() || !all.containsKey(q)) {
                call(setAnchor, data, level, q, name, look);
            }
        }
    }

    /** FR-7: the name and look of an anchor broken at the landing. */
    @Override
    public net.minecraft.nbt.CompoundTag outside(ServerLevel level, com.mrgregles.bsp_core.relocation.Box box, java.util.function.Predicate<BlockPos> inside, List<net.minecraft.nbt.Tag> data) {
        net.minecraft.nbt.ListTag rows = new net.minecraft.nbt.ListTag();
        ((Map<?, ?>) get(anchors, call(list, null, level))).forEach((k, e) -> {
            if (k instanceof BlockPos p && Reflect.in(box, inside, p) && get(entryName, e) != null && get(entryState, e) != null) {
                net.minecraft.nbt.CompoundTag t = Reflect.at(p);
                t.putString("Name", (String) get(entryName, e));
                t.put("Look", net.minecraft.nbt.NbtUtils.writeBlockState((BlockState) get(entryState, e)));
                rows.add(t);
            }
        });
        return Reflect.rows(rows);
    }

    @Override
    public void outsideBack(ServerLevel level, com.mrgregles.bsp_core.relocation.Box box, java.util.function.Predicate<BlockPos> inside, net.minecraft.nbt.CompoundTag saved,
                            @javax.annotation.Nullable Shift shift) {
        Object data = call(list, null, level);
        for (Object k : List.copyOf(((Map<?, ?>) get(anchors, data)).keySet())) {
            if (k instanceof BlockPos p && Reflect.in(box, inside, p)) {
                call(setAnchor, data, level, p, null, null);
            }
        }
        for (net.minecraft.nbt.CompoundTag t : Reflect.rows(saved)) {
            call(setAnchor, data, level, Reflect.at(t), t.getString("Name"),
                    net.minecraft.nbt.NbtUtils.readBlockState(level.holderLookup(net.minecraft.core.registries.Registries.BLOCK), t.getCompound("Look")));
        }
    }
}
