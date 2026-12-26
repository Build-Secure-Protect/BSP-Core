package com.mrgregles.bsp_core.relocation.compat;

import com.mrgregles.bsp_core.relocation.RelocationHandler;
import com.mrgregles.bsp_core.relocation.Shift;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;

import static com.mrgregles.bsp_core.relocation.compat.Reflect.call;
import static com.mrgregles.bsp_core.relocation.compat.Reflect.get;

/**
 * Botania's Force Relay (piston relay) in a relocation (RL-5l1), by reflection.
 *
 * <p>Each relay's bound block is kept in world data ({@code ForceRelayBlock.WorldData.mapping}, relay position to bound position), not
 * in the relay. The relay's {@code onRemove} drops the entry; a move runs neither, so the moved relay was bound to nothing and the old
 * entry stayed. {@link #moved} moves every entry whose relay or bound block went with the blocks: the relay's key, the bound position,
 * or both (a relay bound to a block left behind stays bound to it).
 */
public final class BotaniaRelayHandler implements RelocationHandler {
    private final Method data;
    private final Field mapping;

    public BotaniaRelayHandler() {
        try {
            Class<?> d = Class.forName("vazkii.botania.common.block.ForceRelayBlock$WorldData");
            data = d.getMethod("get", Level.class);
            mapping = d.getField("mapping");
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Botania is not the version BSP-Core's relocation knows (1.20.1-456)", e);
        }
    }

    @Override
    public String name() {
        return "Botania Force Relay";
    }

    @Override
    @SuppressWarnings("unchecked")
    public void moved(ServerLevel level, Shift shift) {
        Object d = call(data, null, level);
        Map<BlockPos, BlockPos> map = (Map<BlockPos, BlockPos>) get(mapping, d);
        Map<BlockPos, BlockPos> moved = new HashMap<>();
        for (var it = map.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            boolean relay = shift.covers(e.getKey()), bound = shift.covers(e.getValue());
            if (relay || bound) {
                moved.put(relay ? shift.apply(e.getKey()) : e.getKey(), bound ? shift.apply(e.getValue()) : e.getValue());
                it.remove();
            }
        }
        moved.forEach((k, v) -> {
            if (shift.carries()) {
                map.put(k, v);
            } else {
                map.putIfAbsent(k, v);
            }
        });
        if (!moved.isEmpty() && d instanceof SavedData s) {
            s.setDirty();
        }
    }

    /** FR-7: what a relay broken at the landing was bound to: it is in no block. */
    @Override
    @SuppressWarnings("unchecked")
    public net.minecraft.nbt.CompoundTag outside(ServerLevel level, com.mrgregles.bsp_core.relocation.Box box, java.util.function.Predicate<BlockPos> inside, java.util.List<net.minecraft.nbt.Tag> data) {
        net.minecraft.nbt.ListTag rows = new net.minecraft.nbt.ListTag();
        ((Map<BlockPos, BlockPos>) get(mapping, call(this.data, null, level))).forEach((relay, bound) -> {
            if (Reflect.in(box, inside, relay)) {
                net.minecraft.nbt.CompoundTag t = Reflect.at(relay);
                t.putLong("Bound", bound.asLong());
                rows.add(t);
            }
        });
        return Reflect.rows(rows);
    }

    @Override
    @SuppressWarnings("unchecked")
    public void outsideBack(ServerLevel level, com.mrgregles.bsp_core.relocation.Box box, java.util.function.Predicate<BlockPos> inside, net.minecraft.nbt.CompoundTag saved,
                            @javax.annotation.Nullable Shift shift) {
        Object d = call(data, null, level);
        Map<BlockPos, BlockPos> map = (Map<BlockPos, BlockPos>) get(mapping, d);
        map.keySet().removeIf(p -> Reflect.in(box, inside, p));
        Reflect.rows(saved).forEach(t -> map.put(Reflect.at(t), BlockPos.of(t.getLong("Bound"))));
        if (d instanceof SavedData s) {
            s.setDirty();
        }
    }
}
