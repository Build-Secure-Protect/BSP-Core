package com.mrgregles.bsp_core.relocation.compat;

import com.mrgregles.bsp_core.relocation.Box;
import com.mrgregles.bsp_core.relocation.RelocationHandler;
import com.mrgregles.bsp_core.relocation.Shift;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraftforge.fml.ModList;

/**
 * XyCraft's Collectors, Hover Pylons, Light Fields and Water Blocks: each world keeps a list of where they stand, which is what makes
 * them work, and a block joins it as it is placed and leaves it as it is broken. A move runs neither, so the block did nothing at its
 * landing and its effect stayed behind (found with the whole pack, 2026-12-28). Reflection only. Its tanks are refused
 * ({@code RelocationHandlers.NEVER_MOVED}).
 */
public final class XyCraftHandler implements RelocationHandler {
    /** One of XyCraft's lists: where a world keeps it, and what it can do. */
    private record Places(String name, Method of) {}

    private final List<Places> lists = new ArrayList<>();
    private final Method list, add, remove, anchorPos;

    public XyCraftHandler() {
        try {
            String core = "tv.soaryn.xycraft.core.content.capabilities.volumes.", machines = "tv.soaryn.xycraft.machines.content.capabilities.volumes.";
            Class<?> cache = Class.forName(core + "AnchoredVolumeCache");
            list = cache.getMethod("list");
            add = cache.getMethod("add", Level.class, BlockPos.class);
            remove = cache.getMethod("remove", Level.class, BlockPos.class);
            anchorPos = Class.forName(core + "AnchoredVolumeCache$IVolumeAnchor").getMethod("getAnchorPos");
            List<String> names = new ArrayList<>(List.of(core + "HydrationVolumeCache"));
            if (ModList.get().isLoaded("xycraft_machines")) {
                names.addAll(List.of(machines + "CollectorVolumeCache", machines + "HoverVolumeCache", machines + "LightFieldVolumeCache"));
            }
            for (String n : names) {
                lists.add(new Places(n.substring(n.lastIndexOf('.') + 1), Class.forName(n).getMethod("of", Level.class)));
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("XyCraft is not the version BSP-Core's relocation knows (0.6.22)", e);
        }
    }

    @Override
    public String name() {
        return "XyCraft fields";
    }

    @Override
    public List<String> outsideMods() {
        return List.of("xycraft_core", "xycraft_machines");
    }

    private List<BlockPos> in(Places p, ServerLevel level, Predicate<BlockPos> which) {
        List<BlockPos> out = new ArrayList<>();
        try {
            for (Object anchor : (Iterable<?>) list.invoke(p.of.invoke(null, level))) {
                BlockPos at = (BlockPos) anchorPos.invoke(anchor);
                if (which.test(at)) {
                    out.add(at.immutable());
                }
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        return out;
    }

    private void take(Places p, ServerLevel level, BlockPos at) {
        try {
            remove.invoke(p.of.invoke(null, level), level, at);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Listed once, whether it was already or not. */
    private void put(Places p, ServerLevel level, BlockPos at) {
        take(p, level, at);
        try {
            add.invoke(p.of.invoke(null, level), level, at);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public void moved(ServerLevel level, Shift shift) {
        ServerLevel to = level.getServer().getLevel(shift.toDimension());
        for (Places p : lists) {
            for (BlockPos at : in(p, level, shift::covers)) {
                take(p, level, at);
                if (shift.carries() && to != null) {
                    put(p, to, shift.apply(at));
                }
            }
        }
    }

    @Override
    @Nullable
    public CompoundTag outside(ServerLevel level, Box box, Predicate<BlockPos> inside, List<Tag> data) {
        ListTag rows = new ListTag();
        for (Places p : lists) {
            for (BlockPos at : in(p, level, x -> Reflect.in(box, inside, x))) {
                CompoundTag t = Reflect.at(at);
                t.putString("List", p.name);
                rows.add(t);
            }
        }
        return Reflect.rows(rows);
    }

    @Override
    public void outsideBack(ServerLevel level, Box box, Predicate<BlockPos> inside, CompoundTag saved, @Nullable Shift shift) {
        for (Places p : lists) {
            in(p, level, x -> Reflect.in(box, inside, x)).forEach(at -> take(p, level, at));
            for (CompoundTag t : Reflect.rows(saved)) {
                if (t.getString("List").equals(p.name)) {
                    put(p, level, Reflect.at(t));
                }
            }
        }
    }

    @Override
    public void tidy(ServerLevel level, Box box, Predicate<BlockPos> inside) {
        for (Places p : lists) {
            for (BlockPos at : in(p, level, x -> Reflect.in(box, inside, x))) {
                var id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(level.getBlockState(at).getBlock());
                if (!id.getNamespace().startsWith("xycraft")) {
                    take(p, level, at);
                }
            }
        }
    }
}
