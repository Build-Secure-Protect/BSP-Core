package com.mrgregles.bsp_core.relocation.compat;

import com.mrgregles.bsp_core.relocation.Box;
import com.mrgregles.bsp_core.relocation.RelocationHandler;
import com.mrgregles.bsp_core.relocation.Shift;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;

import javax.annotation.Nullable;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Predicate;

/**
 * FR-6f: RFTools Power's Dimensional Cells. The cells of a network share one energy, kept by the network's number together with the places
 * of its cells: the places follow a move, and a rollback lists the cells that stand again. The energy goes back only when every cell of
 * the network was in the base; one with cells elsewhere keeps what it has now, and the preview says so. (Power Cells keep theirs in the block.)
 */
public final class RfToolsPowerHandler implements RelocationHandler {
    private static final String NETWORKS = "Networks", NETWORK = "Network", WHOLE = "Whole", OVER = "RfToolsCellNetworks";
    private final Method data, save, create, blocks, energy, setEnergy, recount, cellNetwork;
    private final Field networks, inserted, extracted, costs;
    private final Class<?> cell;

    public RfToolsPowerHandler() {
        try {
            Class<?> all = Class.forName("mcjty.rftoolspower.modules.dimensionalcell.DimensionalCellNetwork");
            Class<?> one = Class.forName("mcjty.rftoolspower.modules.dimensionalcell.DimensionalCellNetwork$Network");
            cell = Class.forName("mcjty.rftoolspower.modules.dimensionalcell.blocks.DimensionalCellTileEntity");
            data = all.getMethod("get", Level.class);
            save = all.getMethod("save");
            create = all.getMethod("getOrCreateNetwork", int.class);
            networks = Reflect.field(all, "networks");
            blocks = one.getMethod("getBlocks");
            energy = one.getMethod("getEnergy");
            setEnergy = one.getMethod("setEnergy", int.class);
            recount = one.getMethod("updateNetwork", Level.class);
            inserted = Reflect.field(one, "totalInserted");
            extracted = Reflect.field(one, "totalExtracted");
            costs = Reflect.field(one, "costFactor");
            cellNetwork = cell.getMethod("getNetworkId");
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("RFTools Power is not the version BSP-Core's relocation knows (6.0)", e);
        }
    }

    @Override
    public String name() {
        return "RFTools Power";
    }

    @Override
    public List<String> outsideMods() {
        return List.of("rftoolspower");
    }

    @SuppressWarnings("unchecked")
    private Map<Integer, Object> all(ServerLevel level) {
        return (Map<Integer, Object>) Reflect.get(networks, Reflect.call(data, null, level));
    }

    @SuppressWarnings("unchecked")
    private Set<GlobalPos> places(Object network) {
        return (Set<GlobalPos>) Reflect.call(blocks, network);
    }

    /** The network of the cell at {@code pos}; 0 when there is none, or the place is not loaded. */
    private int at(ServerLevel level, BlockPos pos) {
        BlockEntity be = level.isLoaded(pos) ? level.getBlockEntity(pos) : null;
        return cell.isInstance(be) ? Math.max(0, (Integer) Reflect.call(cellNetwork, be)) : 0;
    }

    /** The cells in {@code box} that are in a network, by its number. */
    private Map<Integer, List<BlockPos>> cells(ServerLevel level, Box box, Predicate<BlockPos> inside) {
        Map<Integer, List<BlockPos>> out = new TreeMap<>();
        for (int x = box.min().getX() >> 4; x <= box.max().getX() >> 4; x++) {
            for (int z = box.min().getZ() >> 4; z <= box.max().getZ() >> 4; z++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(x, z);
                if (chunk == null) {
                    continue;
                }
                for (BlockEntity be : List.copyOf(chunk.getBlockEntities().values())) {
                    if (cell.isInstance(be) && box.contains(be.getBlockPos()) && inside.test(be.getBlockPos()) && (Integer) Reflect.call(cellNetwork, be) > 0) {
                        out.computeIfAbsent((Integer) Reflect.call(cellNetwork, be), k -> new ArrayList<>()).add(be.getBlockPos().immutable());
                    }
                }
            }
        }
        return out;
    }

    /** The network counts its kinds of cells again and forgets how far apart they were. */
    private void changed(ServerLevel level, Object network, boolean count) {
        try {
            costs.set(network, null);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
        if (count) {
            Reflect.call(recount, network, level);
        }
    }

    @Override
    public void moved(ServerLevel level, Shift shift) {
        ServerLevel to = level.getServer().getLevel(shift.toDimension());
        Map<Integer, Object> all = all(level);
        boolean any = false;
        for (Object network : all.values()) {
            Set<GlobalPos> places = places(network);
            List<GlobalPos> went = places.stream().filter(shift::covers).toList();
            if (!went.isEmpty()) {
                went.forEach(places::remove);
                went.forEach(p -> places.add(shift.apply(p)));
                changed(level, network, false);
                any = true;
            }
        }
        // run again after a stop, some had gone already: the cells that stand there are what counts
        for (Map.Entry<Integer, List<BlockPos>> e : cells(to, shift.to(), p -> shift.covers(p.subtract(shift.offset()))).entrySet()) {
            Object network = all.get(e.getKey());
            for (BlockPos p : e.getValue()) {
                if (network != null && places(network).add(GlobalPos.of(to.dimension(), p))) {
                    changed(level, network, true);
                    any = true;
                }
            }
        }
        if (any) {
            Reflect.call(save, Reflect.call(data, null, level));
        }
    }

    @Override
    public CompoundTag outside(ServerLevel level, Box box, Predicate<BlockPos> inside, List<Tag> named) {
        Set<Integer> over = new TreeSet<>();
        named.forEach(t -> over(t, over));
        Map<Integer, Object> all = all(level);
        Set<Integer> ids = new TreeSet<>(cells(level, box, inside).keySet());
        ids.addAll(over);
        ListTag list = new ListTag();
        for (int id : ids) {
            Object network = all.get(id);
            if (network == null) {
                continue;
            }
            CompoundTag n = new CompoundTag();
            n.putInt(NETWORK, id);
            n.putBoolean(WHOLE, over.contains(id) || places(network).stream().allMatch(p -> {
                if (p.dimension().equals(level.dimension()) && box.contains(p.pos()) && inside.test(p.pos())) {
                    return true;
                }
                ServerLevel w = level.getServer().getLevel(p.dimension());
                return w == null || w.isLoaded(p.pos()) && at(w, p.pos()) != id; // a place it lists where no cell of it is any more
            }));
            n.putInt("Energy", (Integer) Reflect.call(energy, network));
            n.putLong("Inserted", (Long) Reflect.get(inserted, network));
            n.putLong("Extracted", (Long) Reflect.get(extracted, network));
            list.add(n);
        }
        if (list.isEmpty()) {
            return null;
        }
        CompoundTag out = new CompoundTag();
        out.put(NETWORKS, list);
        return out;
    }

    /** A cell that was only lifted out (one put down since the jump) is still in its network's list. */
    @Override
    public void tidy(ServerLevel level, Box box, Predicate<BlockPos> inside) {
        boolean any = false;
        for (Map.Entry<Integer, Object> e : all(level).entrySet()) {
            if (places(e.getValue()).removeIf(p -> p.dimension().equals(level.dimension()) && box.contains(p.pos()) && inside.test(p.pos())
                    && level.isLoaded(p.pos()) && at(level, p.pos()) != e.getKey())) {
                changed(level, e.getValue(), true);
                any = true;
            }
        }
        if (any) {
            Reflect.call(save, Reflect.call(data, null, level));
        }
    }

    private static void over(Tag t, Set<Integer> to) {
        if (t instanceof CompoundTag c) {
            c.getList(OVER, Tag.TAG_INT).forEach(i -> to.add(((IntTag) i).getAsInt()));
            c.getAllKeys().forEach(k -> over(c.get(k), to));
        } else if (t instanceof ListTag l && l.getElementType() == Tag.TAG_COMPOUND) {
            l.forEach(x -> over(x, to));
        }
    }

    private static Set<Integer> numbers(CompoundTag saved, boolean whole) {
        Set<Integer> out = new TreeSet<>();
        for (Tag t : saved.getList(NETWORKS, Tag.TAG_COMPOUND)) {
            if (((CompoundTag) t).getBoolean(WHOLE) == whole) {
                out.add(((CompoundTag) t).getInt(NETWORK));
            }
        }
        return out;
    }

    /** The networks whose energy is written over: an undo needs what they have now, wherever their cells are by then. */
    @Override
    public Tag outsideOver(CompoundTag saved) {
        ListTag l = new ListTag();
        numbers(saved, true).forEach(i -> l.add(IntTag.valueOf(i)));
        CompoundTag out = new CompoundTag();
        out.put(OVER, l);
        return out;
    }

    @Override
    public String outsideWarning(CompoundTag saved) {
        Set<Integer> shared = numbers(saved, false);
        StringBuilder b = new StringBuilder();
        shared.forEach(i -> b.append(b.length() > 0 ? " " : "").append("Dimensional Cell network ").append(i).append(" has cells outside the base too: its energy stays as it is now."));
        return shared.isEmpty() ? null : b.toString();
    }

    @Override
    public void outsideBack(ServerLevel level, Box box, Predicate<BlockPos> inside, CompoundTag saved, @Nullable Shift shift) {
        Object kept = Reflect.call(data, null, level);
        Map<Integer, List<BlockPos>> here = cells(level, box, inside);
        for (Tag t : saved.getList(NETWORKS, Tag.TAG_COMPOUND)) {
            CompoundTag n = (CompoundTag) t;
            int id = n.getInt(NETWORK);
            Object network = Reflect.call(create, kept, id);
            Set<GlobalPos> places = places(network);
            places.removeIf(p -> shift != null && shift.covers(p) // it stood where the base leaves
                    || p.dimension().equals(level.dimension()) && box.contains(p.pos()) && inside.test(p.pos()));
            here.getOrDefault(id, List.of()).forEach(p -> places.add(GlobalPos.of(level.dimension(), p)));
            changed(level, network, true);
            if (n.getBoolean(WHOLE)) {
                Reflect.call(setEnergy, network, n.getInt("Energy"));
                try {
                    inserted.setLong(network, n.getLong("Inserted"));
                    extracted.setLong(network, n.getLong("Extracted"));
                } catch (IllegalAccessException e) {
                    throw new IllegalStateException(e);
                }
            }
        }
        Reflect.call(save, kept);
    }
}
