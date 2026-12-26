package com.mrgregles.bsp_core.relocation.compat;

import com.mrgregles.bsp_core.relocation.Box;
import com.mrgregles.bsp_core.relocation.RelocationHandler;
import com.mrgregles.bsp_core.relocation.Shift;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.fluids.FluidStack;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Thermal Dynamics in a relocation (RL-5j), by reflection.
 *
 * <p>Ducts belong to grids kept by the world's grid container ({@code IGridContainer}, a capability of the level), which knows each
 * grid's nodes by position; a duct finds its grid by asking the container for its position. The duct block's {@code onPlace} puts a
 * duct into a grid and its {@code onRemove} takes it out; a move runs neither, so the landing's ducts were in no grid (energy stopped)
 * and the old grid still listed the old place. {@link #beforeRemove} takes a duct out of its grid (what {@code onRemove} does, without
 * dropping its attachments: they go with the block's data); {@link #moved} puts the ducts at their new place into grids. Not one by
 * one through {@code onDuctPlaced}, as a player's placing does: that expects every neighbouring duct to have a grid already and fails on
 * a neighbour that moved too. Instead each moved duct gets a grid of its own ({@code constructNewGrid}), then every side it shares with
 * a duct is connected ({@code onDuctSideConnected}, which merges the grids), then its other neighbours are looked at again
 * ({@code onDuctNeighborChanged}).
 *
 * <p>What is in the ducts (owner, 2026-12-24): a grid keeps its energy or fluid as one amount for all its ducts, and drops it with the
 * last of them. Each duct takes its equal share out as it is lifted and gives it to the grid it stands in at the landing, so a grid cut
 * by the edge is shared by what goes and what stays. A move stopped in between gives the shares back at home ({@link #note}).
 */
public final class ThermalHandler implements RelocationHandler {
    private final Class<?> duct;
    private final Method container, hasGrid, getGrid, removed, sideConnected, neighborChanged;
    private Method newGrid;
    private final Class<?> energyGrid, fluidGrid;
    private final java.lang.reflect.Field graph, fluidChanged;
    private final Method nodePos, energy, setEnergy, fluid, setFluid;

    /** What one duct took along: energy, or a fluid. */
    private record Share(long energy, FluidStack fluid) {}

    private final Map<GlobalPos, Share> lifted = new HashMap<>();
    /** The ducts the last {@link #moved} put into a grid: only they may be given what a stopped move noted. */
    private final Set<GlobalPos> joined = new HashSet<>();

    public ThermalHandler() {
        try {
            Class<?> c = Class.forName("cofh.thermal.dynamics.api.grid.IGridContainer");
            duct = Class.forName("cofh.thermal.dynamics.api.grid.IDuct");
            container = c.getMethod("getCapability", LevelAccessor.class);
            hasGrid = duct.getMethod("hasGrid");
            getGrid = duct.getMethod("getGrid"); // asks the container by position when the duct has not yet
            removed = c.getMethod("onDuctRemoved", duct);
            sideConnected = c.getMethod("onDuctSideConnected", duct, Direction.class);
            neighborChanged = c.getMethod("onDuctNeighborChanged", duct);
            energyGrid = Class.forName("cofh.thermal.dynamics.grid.energy.EnergyGrid");
            fluidGrid = Class.forName("cofh.thermal.dynamics.grid.fluid.FluidGrid");
            graph = Class.forName("cofh.thermal.dynamics.grid.Grid").getField("nodeGraph");
            nodePos = Class.forName("cofh.thermal.dynamics.grid.GridNode").getMethod("getPos");
            energy = energyGrid.getMethod("getEnergy");
            setEnergy = energyGrid.getMethod("setEnergy", long.class);
            fluid = fluidGrid.getMethod("getFluid");
            setFluid = fluidGrid.getMethod("setFluid", FluidStack.class);
            fluidChanged = Reflect.field(fluidGrid, "needsUpdate");
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Thermal Dynamics is not the version BSP-Core's relocation knows (11.0)", e);
        }
    }

    @Override
    public String name() {
        return "Thermal Dynamics";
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
    public void beforeRemove(ServerLevel level, BlockPos pos, BlockEntity be) {
        if (duct.isInstance(be) && call(getGrid, be) != null) { // one in no grid stays out (Thermal's own removal would fail on it)
            Object grids = call(container, null, level);
            if (grids != null) {
                take(GlobalPos.of(level.dimension(), pos.immutable()), call(getGrid, be));
                call(removed, grids, be);
            }
        }
    }

    /** The ducts of {@code grid}: its nodes, and those on the straight runs between them. */
    private int ducts(Object grid) {
        var g = (com.google.common.graph.Graph<?>) Reflect.get(graph, grid);
        int n = g.nodes().size();
        for (var e : g.edges()) {
            n += ((BlockPos) call(nodePos, e.nodeU())).distManhattan((BlockPos) call(nodePos, e.nodeV())) - 1;
        }
        return Math.max(1, n);
    }

    private void take(GlobalPos at, Object grid) {
        if (energyGrid.isInstance(grid)) {
            long all = (Long) call(energy, grid), share = all <= 0 ? 0 : all / ducts(grid); // the last one takes what is left
            if (share > 0) {
                call(setEnergy, grid, all - share);
                lifted.put(at, new Share(share, FluidStack.EMPTY));
            }
        } else if (fluidGrid.isInstance(grid)) {
            FluidStack all = (FluidStack) call(fluid, grid);
            int share = all.isEmpty() ? 0 : all.getAmount() / ducts(grid);
            if (share > 0) {
                lifted.put(at, new Share(0, new FluidStack(all, share)));
                call(setFluid, grid, all.getAmount() == share ? FluidStack.EMPTY : new FluidStack(all, all.getAmount() - share));
            }
        }
    }

    private void give(ServerLevel level, BlockPos to, Share s) {
        BlockEntity be = level.getBlockEntity(to);
        Object grid = duct.isInstance(be) ? call(getGrid, be) : null;
        if (energyGrid.isInstance(grid) && s.energy() > 0) {
            call(setEnergy, grid, (Long) call(energy, grid) + s.energy());
        } else if (fluidGrid.isInstance(grid) && !s.fluid().isEmpty()) {
            FluidStack has = (FluidStack) call(fluid, grid);
            if (has.isEmpty() || has.isFluidEqual(s.fluid())) {
                call(setFluid, grid, new FluidStack(s.fluid(), has.getAmount() + s.fluid().getAmount()));
                try {
                    fluidChanged.setBoolean(grid, true); // players see it in the windowed ducts
                } catch (IllegalAccessException e) {
                    throw new IllegalStateException(e);
                }
            }
        }
    }

    @Override
    public CompoundTag note(ServerLevel level, Box from) {
        ListTag list = new ListTag();
        lifted.forEach((at, s) -> {
            if (at.dimension().equals(from.dimension()) && from.contains(at.pos())) {
                CompoundTag c = new CompoundTag();
                c.putLong("Pos", at.pos().asLong());
                c.putLong("Energy", s.energy());
                if (!s.fluid().isEmpty()) {
                    c.put("Fluid", s.fluid().writeToNBT(new CompoundTag()));
                }
                list.add(c);
            }
        });
        CompoundTag out = new CompoundTag();
        if (!list.isEmpty()) {
            out.put("Shares", list);
        }
        return out;
    }

    /** Only to ducts that were just put into a new grid: one still in its old grid (saved so before a crash) gave nothing up. */
    @Override
    public void restoreNote(ServerLevel level, Box home, CompoundTag note) {
        for (Tag t : note.getList("Shares", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            BlockPos p = BlockPos.of(c.getLong("Pos"));
            if (joined.remove(GlobalPos.of(level.dimension(), p))) {
                give(level, p, new Share(c.getLong("Energy"), FluidStack.loadFluidStackFromNBT(c.getCompound("Fluid"))));
            }
        }
        joined.clear();
    }

    @Override
    public void forgotten(net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> world, Box from) {
        lifted.keySet().removeIf(p -> p.dimension().equals(world) && from.contains(p.pos()));
    }

    @Override
    public void moved(ServerLevel level, Shift shift) {
        joined.clear();
        join(level, shift);
        for (GlobalPos p : java.util.List.copyOf(lifted.keySet())) {
            if (shift.covers(p)) {
                give(level, shift.apply(p.pos()), lifted.remove(p));
            }
        }
    }

    private void join(ServerLevel level, Shift shift) {
        Object grids = call(container, null, level);
        if (grids == null) {
            return;
        }
        var to = shift.to();
        java.util.List<BlockEntity> landed = new java.util.ArrayList<>();
        for (int cx = to.minChunkX(); cx <= to.maxChunkX(); cx++) {
            for (int cz = to.minChunkZ(); cz <= to.maxChunkZ(); cz++) {
                for (BlockEntity be : level.getChunk(cx, cz).getBlockEntities().values()) {
                    if (duct.isInstance(be) && to.contains(be.getBlockPos()) && shift.covers(be.getBlockPos().subtract(shift.offset()))
                            && !(Boolean) call(hasGrid, be) && call(getGrid, be) == null) { // none by its place either
                        landed.add(be);
                        joined.add(GlobalPos.of(level.dimension(), be.getBlockPos().immutable()));
                    }
                }
            }
        }
        join(level, grids, landed);
    }

    private void join(ServerLevel level, Object grids, java.util.List<BlockEntity> landed) {
        if (landed.isEmpty()) {
            return;
        }
        if (newGrid == null) {
            try {
                newGrid = grids.getClass().getDeclaredMethod("constructNewGrid", duct);
                newGrid.setAccessible(true);
            } catch (NoSuchMethodException e) {
                throw new IllegalStateException("Thermal Dynamics' grid container has no constructNewGrid", e);
            }
        }
        for (BlockEntity be : landed) {
            call(newGrid, grids, be); // a grid of its own, as the first duct a player places gets
        }
        for (BlockEntity be : landed) {
            for (Direction d : Direction.values()) {
                if (duct.isInstance(level.getBlockEntity(be.getBlockPos().relative(d)))) {
                    call(sideConnected, grids, be, d); // merges the two grids and joins the nodes (nothing when already joined)
                }
            }
        }
        for (BlockEntity be : landed) {
            call(neighborChanged, grids, be); // its machines and cells
        }
    }

    /** The ducts in the place, by the grid they are in. */
    private Map<Object, java.util.List<BlockPos>> byGrid(ServerLevel level, Box box, java.util.function.Predicate<BlockPos> inside) {
        Map<Object, java.util.List<BlockPos>> out = new java.util.IdentityHashMap<>();
        for (BlockEntity be : Reflect.standing(level, box, inside)) {
            Object grid = duct.isInstance(be) ? call(getGrid, be) : null;
            if (grid != null) {
                out.computeIfAbsent(grid, g -> new java.util.ArrayList<>()).add(be.getBlockPos().immutable());
            }
        }
        return out;
    }

    /** FR-7: what is in the ducts (of a grid that reaches out of the place, the share of those in it): it is in no block. */
    @Override
    public net.minecraft.nbt.CompoundTag outside(ServerLevel level, com.mrgregles.bsp_core.relocation.Box box, java.util.function.Predicate<BlockPos> inside, java.util.List<net.minecraft.nbt.Tag> data) {
        if (Reflect.standing(level, box, inside).stream().noneMatch(duct::isInstance)) {
            return null;
        }
        ListTag rows = new ListTag();
        byGrid(level, box, inside).forEach((grid, at) -> {
            long all = Math.max(at.size(), ducts(grid));
            CompoundTag t = Reflect.at(at.get(0));
            if (energyGrid.isInstance(grid)) {
                t.putLong("Energy", part((Long) call(energy, grid), at.size(), all));
            } else if (fluidGrid.isInstance(grid)) {
                FluidStack f = (FluidStack) call(fluid, grid);
                int n = (int) part(f.getAmount(), at.size(), all);
                if (!f.isEmpty() && n > 0) {
                    t.put("Fluid", new FluidStack(f, n).writeToNBT(new CompoundTag()));
                }
            }
            rows.add(t);
        });
        return Reflect.rows(rows);
    }

    private static long part(long amount, long in, long all) {
        return in >= all ? amount : (long) ((double) amount * in / all);
    }

    @Override
    public void outsideBack(ServerLevel level, com.mrgregles.bsp_core.relocation.Box box, java.util.function.Predicate<BlockPos> inside, net.minecraft.nbt.CompoundTag saved,
                            @javax.annotation.Nullable Shift shift) {
        Object grids = call(container, null, level);
        if (grids == null) {
            return;
        }
        java.util.List<BlockEntity> loose = new java.util.ArrayList<>();
        for (BlockEntity be : Reflect.standing(level, box, inside)) {
            if (duct.isInstance(be) && !(Boolean) call(hasGrid, be) && call(getGrid, be) == null) {
                loose.add(be);
            }
        }
        join(level, grids, loose);
        byGrid(level, box, inside).forEach((grid, at) -> { // only what is outside the place stays in it
            long all = Math.max(at.size(), ducts(grid));
            if (energyGrid.isInstance(grid)) {
                long has = (Long) call(energy, grid);
                call(setEnergy, grid, has - part(has, at.size(), all));
            } else if (fluidGrid.isInstance(grid)) {
                FluidStack f = (FluidStack) call(fluid, grid);
                int left = f.getAmount() - (int) part(f.getAmount(), at.size(), all);
                call(setFluid, grid, left <= 0 ? FluidStack.EMPTY : new FluidStack(f, left));
            }
        });
        for (CompoundTag t : Reflect.rows(saved)) {
            give(level, Reflect.at(t), new Share(t.getLong("Energy"), FluidStack.loadFluidStackFromNBT(t.getCompound("Fluid"))));
        }
    }
}
