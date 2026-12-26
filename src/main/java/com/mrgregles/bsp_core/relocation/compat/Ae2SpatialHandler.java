package com.mrgregles.bsp_core.relocation.compat;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.relocation.Box;
import com.mrgregles.bsp_core.relocation.ChunkHold;
import com.mrgregles.bsp_core.relocation.PlaceCopy;
import com.mrgregles.bsp_core.relocation.RelocationHandler;
import com.mrgregles.bsp_core.relocation.Shift;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * FR-10: what AE2's spatial storage cells hold, in a full rollback. A cell names a plot by number; the plot is real blocks in AE2's own
 * world, so a jump leaves it alone and the cell finds it again. The plots of the base's cells are copied whole, as a Compact Machine's
 * rooms are ({@link PlaceCopy}). AE2 never gives a plot's number away again. Reflection only.
 */
public final class Ae2SpatialHandler implements RelocationHandler {
    private static final String PLOT = "plot_id", SIZE = "plot_size", PLOTS = "Plots", NUMBER = "Plot", COPY = "Copy", OVER = "SpatialOver";
    private final ResourceKey<Level> world;
    private final Object manager;
    private final Method getPlot, origin, size;
    @Nullable
    private Set<Box> wanted;

    @SuppressWarnings("unchecked")
    public Ae2SpatialHandler() {
        try {
            world = (ResourceKey<Level>) Class.forName("appeng.spatial.SpatialStorageDimensionIds").getField("WORLD_ID").get(null);
            Class<?> all = Class.forName("appeng.spatial.SpatialStoragePlotManager"), one = Class.forName("appeng.spatial.SpatialStoragePlot");
            manager = all.getField("INSTANCE").get(null);
            getPlot = all.getMethod("getPlot", int.class);
            origin = one.getMethod("getOrigin");
            size = one.getMethod("getSize");
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("AE2 is not the version BSP-Core's relocation knows (15)", e);
        }
    }

    @Override
    public String name() {
        return "AE2 spatial storage";
    }

    @Override
    public boolean hasPlaces() {
        return true;
    }

    @Override
    public void asking(@Nullable Set<Box> to) {
        wanted = to;
    }

    /** The plots cells in {@code t} name, however deep. */
    private static void named(Tag t, Consumer<Integer> to) {
        if (t instanceof CompoundTag c) {
            if (c.contains(PLOT, Tag.TAG_INT) && c.contains(SIZE, Tag.TAG_LONG)) {
                to.accept(c.getInt(PLOT));
            }
            c.getAllKeys().forEach(k -> named(c.get(k), to));
        } else if (t instanceof ListTag l && (l.getElementType() == Tag.TAG_COMPOUND || l.getElementType() == Tag.TAG_LIST)) {
            l.forEach(x -> named(x, to));
        }
    }

    @Override
    public void outsideNames(Tag data, Consumer<Object> found) {
        named(data, p -> found.accept("spatial plot " + p));
    }

    @Nullable
    private Box box(int plot) {
        Object p = Reflect.call(getPlot, manager, plot);
        if (p == null) {
            return null;
        }
        BlockPos min = (BlockPos) Reflect.call(origin, p);
        return new Box(world, min, min.offset((BlockPos) Reflect.call(size, p)).offset(-1, -1, -1));
    }

    @Override
    public CompoundTag outside(ServerLevel level, Box box, Predicate<BlockPos> inside, List<Tag> data) {
        ServerLevel in = level.getServer().getLevel(world);
        if (PlaceCopy.nested() || in == null) {
            return null;
        }
        Set<Integer> plots = new LinkedHashSet<>();
        Map<Integer, CompoundTag> over = new HashMap<>();
        data.forEach(t -> {
            named(t, plots::add);
            over(t, over, 2);
        });
        plots.addAll(over.keySet());
        ListTag saved = new ListTag();
        List<Integer> todo = new ArrayList<>(plots);
        for (int i = 0; i < todo.size(); i++) { // a plot may hold cells too
            Box b = box(todo.get(i));
            if (b == null || box.dimension().equals(world) && box.aabb().intersects(b.aabb())) {
                continue; // no such plot, or the base stands in it
            }
            if (wanted != null) {
                wanted.add(b);
            }
            if (ChunkHold.ready(in, b)) {
                CompoundTag p = new CompoundTag();
                p.putInt(NUMBER, todo.get(i));
                p.put(COPY, PlaceCopy.take(in, b, over.get(todo.get(i))));
                saved.add(p);
                named(p, n -> {
                    if (plots.add(n)) {
                        todo.add(n);
                    }
                });
            } else if (wanted == null) {
                throw new IllegalStateException("the spatial storage " + title(todo.get(i)) + " is not in memory");
            }
        }
        if (saved.isEmpty()) {
            return null;
        }
        CompoundTag out = new CompoundTag();
        out.put(PLOTS, saved);
        return out;
    }

    private static void over(Tag t, Map<Integer, CompoundTag> to, int deep) {
        if (t instanceof CompoundTag c) {
            for (Tag r : c.getList(OVER, Tag.TAG_COMPOUND)) {
                to.put(((CompoundTag) r).getInt(NUMBER), ((CompoundTag) r).getCompound(COPY));
            }
            if (deep > 0) {
                c.getAllKeys().forEach(k -> over(c.get(k), to, deep - 1));
            }
        }
    }

    private static List<CompoundTag> plots(CompoundTag saved) {
        List<CompoundTag> out = new ArrayList<>();
        saved.getList(PLOTS, Tag.TAG_COMPOUND).forEach(t -> out.add((CompoundTag) t));
        return out;
    }

    private Box boxOf(CompoundTag plot) {
        return PlaceCopy.box(world, plot.getCompound(COPY));
    }

    @Override
    public Tag outsideOver(CompoundTag saved) {
        ListTag all = new ListTag();
        for (CompoundTag p : plots(saved)) {
            CompoundTag o = new CompoundTag();
            o.putInt(NUMBER, p.getInt(NUMBER));
            o.put(COPY, PlaceCopy.over(boxOf(p), p.getCompound(COPY)));
            all.add(o);
        }
        CompoundTag out = new CompoundTag();
        out.put(OVER, all);
        return out;
    }

    /** The number as AE2's tooltip on the cell shows it. */
    private static String title(int plot) {
        return String.format(Locale.ROOT, "SP-%04d", plot);
    }

    @Override
    public String outsideWarning(CompoundTag saved) {
        List<String> names = new ArrayList<>(), more = new ArrayList<>();
        for (CompoundTag p : plots(saved)) {
            names.add(title(p.getInt(NUMBER)));
            PlaceCopy.warnings(p.getCompound(COPY)).forEach(w -> more.add("In " + title(p.getInt(NUMBER)) + ": " + w));
        }
        if (names.isEmpty()) {
            return null;
        }
        more.add(0, "What is inside these AE2 spatial storage cells goes back too: " + String.join(", ", names)
                + ". A cell taken since leads to the same place as the one that comes back.");
        return String.join(" ", more);
    }

    @Override
    public void outsideBack(ServerLevel level, Box box, Predicate<BlockPos> inside, CompoundTag saved, @Nullable Shift shift) {
        if (PlaceCopy.nested()) {
            return;
        }
        ServerLevel in = level.getServer().getLevel(world);
        if (in == null) {
            throw new IllegalStateException("there is no AE2 spatial storage world");
        }
        List<CompoundTag> plots = plots(saved);
        plots.forEach(p -> PlaceCopy.backBlocks(in, boxOf(p), p.getCompound(COPY)));
        List<String> errors = new ArrayList<>();
        for (CompoundTag p : plots) {
            try {
                PlaceCopy.backInside(in, boxOf(p), p.getCompound(COPY));
            } catch (RuntimeException e) { // the others go back all the same
                BSPCore.LOGGER.error("BSP-Core relocation: the spatial storage {} did not go back whole", title(p.getInt(NUMBER)), e);
                errors.add("spatial storage " + title(p.getInt(NUMBER)) + ": " + e.getMessage());
            }
        }
        if (!errors.isEmpty()) {
            throw new IllegalStateException(String.join("; ", errors));
        }
    }
}
