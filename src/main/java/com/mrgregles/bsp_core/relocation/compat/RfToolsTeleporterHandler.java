package com.mrgregles.bsp_core.relocation.compat;

import com.mrgregles.bsp_core.relocation.RelocationHandler;
import com.mrgregles.bsp_core.relocation.Shift;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.mrgregles.bsp_core.relocation.compat.Reflect.call;
import static com.mrgregles.bsp_core.relocation.compat.Reflect.get;

/**
 * RFTools Utility's teleporters in a relocation (RL-5l1), by reflection.
 *
 * <p>Receivers are listed in {@code TeleportDestinations} (saved data) by world and position, with their id, name, private flag and
 * allowed players; transmitters and dialing devices reach a receiver by its id. A receiver notices on its next tick that it stands
 * somewhere else and lists itself again under the same id, but as a fresh entry: no name, and public, so a private receiver would
 * have been open to everyone after a move. {@link #moved} moves each listed receiver standing where blocks went to the new position
 * with all its settings and the same id; {@link #rewrite} sets the moved receiver's remembered position ({@code cachedX/Y/Z}) to the
 * landing, so its own tick finds nothing to redo, and points a transmitter dialled to a position (not an id) inside the box at the
 * landing.
 */
public final class RfToolsTeleporterHandler implements RelocationHandler {
    private final Method destinations, save, getName, setName, isPrivate, setPrivate, allowed, setAllowed;
    private final Field byPos, byId, idByPos;
    private final Constructor<?> newDestination, readDestination;
    private final Method writeDestination, assignId;

    public RfToolsTeleporterHandler() {
        try {
            Class<?> all = Class.forName("mcjty.rftoolsutility.modules.teleporter.data.TeleportDestinations");
            Class<?> one = Class.forName("mcjty.rftoolsutility.modules.teleporter.data.TeleportDestination");
            destinations = all.getMethod("get", Level.class);
            save = all.getMethod("save");
            byPos = Reflect.field(all, "destinations");
            byId = Reflect.field(all, "destinationById");
            idByPos = Reflect.field(all, "destinationIdByCoordinate");
            newDestination = one.getConstructor(BlockPos.class, ResourceKey.class);
            readDestination = one.getConstructor(CompoundTag.class);
            writeDestination = one.getMethod("writeToTag");
            assignId = all.getMethod("assignId", GlobalPos.class, int.class);
            getName = one.getMethod("getName");
            setName = one.getMethod("setName", String.class);
            isPrivate = one.getMethod("isPrivateAccess");
            setPrivate = one.getMethod("setPrivateAccess", boolean.class);
            allowed = one.getMethod("getAllowedPlayers");
            setAllowed = one.getMethod("setAllowedPlayers", Set.class);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("RFTools Utility is not the version BSP-Core's relocation knows (6.0)", e);
        }
    }

    @Override
    public String name() {
        return "RFTools teleporters";
    }

    @Override
    public void rewrite(ServerLevel level, BlockState state, CompoundTag tag, Shift shift) {
        if (!tag.getString("id").startsWith("rftoolsutility:")) {
            return;
        }
        if (tag.contains("cachedX") && tag.contains("cachedY") && tag.contains("cachedZ")) {
            BlockPos c = new BlockPos(tag.getInt("cachedX"), tag.getInt("cachedY"), tag.getInt("cachedZ"));
            if (shift.covers(c)) {
                BlockPos n = shift.apply(c);
                tag.putInt("cachedX", n.getX());
                tag.putInt("cachedY", n.getY());
                tag.putInt("cachedZ", n.getZ());
            }
        }
        if (tag.contains("Info", Tag.TAG_COMPOUND)) {
            CompoundTag info = tag.getCompound("Info");
            int[] d = info.getIntArray("dest");
            if (d.length == 3 && shift.from().dimension().location().toString().equals(info.getString("dim"))) {
                BlockPos c = new BlockPos(d[0], d[1], d[2]);
                if (shift.covers(c)) {
                    BlockPos n = shift.apply(c);
                    info.putIntArray("dest", new int[]{n.getX(), n.getY(), n.getZ()});
                }
            }
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    public void moved(ServerLevel level, Shift shift) {
        Object data = call(destinations, null, level);
        Map<GlobalPos, Object> pos = (Map<GlobalPos, Object>) get(byPos, data);
        Map<Integer, GlobalPos> ids = (Map<Integer, GlobalPos>) get(byId, data);
        Map<GlobalPos, Integer> idOf = (Map<GlobalPos, Integer>) get(idByPos, data);
        List<GlobalPos> covered = new ArrayList<>();
        for (GlobalPos p : pos.keySet()) {
            if (shift.covers(p)) {
                covered.add(p);
            }
        }
        for (GlobalPos p : covered) {
            GlobalPos q = shift.apply(p);
            if (!shift.carries() && pos.containsKey(q)) {
                continue; // a restore keeps what stands at home
            }
            Object old = pos.remove(p);
            Object moved;
            try {
                moved = newDestination.newInstance(q.pos(), q.dimension());
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
            call(setName, moved, call(getName, old));
            call(setPrivate, moved, call(isPrivate, old));
            // RL-A5: null on a receiver no one has set up, and kept null (RFTools copies a set it is given, and takes null as none)
            call(setAllowed, moved, (Set<String>) call(allowed, old));
            pos.put(q, moved);
            Integer id = idOf.remove(p);
            if (id != null) {
                idOf.put(q, id);
                ids.put(id, q);
            }
        }
        if (!covered.isEmpty()) {
            call(save, data);
        }
    }

    /** FR-7: a receiver broken at the landing is off the list, with its name, its players and the id that transmitters dial. */
    @Override
    @SuppressWarnings("unchecked")
    public net.minecraft.nbt.CompoundTag outside(ServerLevel level, com.mrgregles.bsp_core.relocation.Box box, java.util.function.Predicate<BlockPos> inside, List<net.minecraft.nbt.Tag> data) {
        Object all = call(destinations, null, level);
        Map<GlobalPos, Integer> idOf = (Map<GlobalPos, Integer>) get(idByPos, all);
        net.minecraft.nbt.ListTag rows = new net.minecraft.nbt.ListTag();
        ((Map<GlobalPos, Object>) get(byPos, all)).forEach((p, d) -> {
            if (p.dimension().equals(level.dimension()) && Reflect.in(box, inside, p.pos())) {
                CompoundTag t = Reflect.at(p.pos());
                t.put("Receiver", (CompoundTag) call(writeDestination, d));
                if (idOf.get(p) != null) {
                    t.putInt("Id", idOf.get(p));
                }
                rows.add(t);
            }
        });
        return Reflect.rows(rows);
    }

    @Override
    @SuppressWarnings("unchecked")
    public void outsideBack(ServerLevel level, com.mrgregles.bsp_core.relocation.Box box, java.util.function.Predicate<BlockPos> inside, net.minecraft.nbt.CompoundTag saved,
                            @javax.annotation.Nullable Shift shift) {
        Object all = call(destinations, null, level);
        Map<GlobalPos, Object> pos = (Map<GlobalPos, Object>) get(byPos, all);
        Map<Integer, GlobalPos> ids = (Map<Integer, GlobalPos>) get(byId, all);
        Map<GlobalPos, Integer> idOf = (Map<GlobalPos, Integer>) get(idByPos, all);
        java.util.function.Predicate<GlobalPos> here = p -> p.dimension().equals(level.dimension()) && Reflect.in(box, inside, p.pos());
        pos.keySet().removeIf(here);
        idOf.keySet().removeIf(here);
        ids.values().removeIf(here);
        for (CompoundTag t : Reflect.rows(saved)) {
            GlobalPos p = GlobalPos.of(level.dimension(), Reflect.at(t));
            try {
                pos.put(p, readDestination.newInstance(t.getCompound("Receiver")));
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
            if (t.contains("Id")) {
                call(assignId, all, p, t.getInt("Id"));
            }
        }
        call(save, all);
    }
}
