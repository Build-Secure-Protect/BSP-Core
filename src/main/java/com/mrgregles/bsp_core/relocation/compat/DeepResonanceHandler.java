package com.mrgregles.bsp_core.relocation.compat;

import com.mrgregles.bsp_core.relocation.Box;
import com.mrgregles.bsp_core.relocation.Outside;
import com.mrgregles.bsp_core.relocation.RelocationHandler;
import com.mrgregles.bsp_core.relocation.Shift;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;

import javax.annotation.Nullable;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * FR-7: Deep Resonance's tanks and generators in a full rollback: their blocks have the number of the multiblock they are part of, and
 * what it holds (liquid crystal, energy) is in the world's data under that number. Reflection only.
 */
public final class DeepResonanceHandler implements RelocationHandler {
    private static final String[] KINDS = {"tank", "generator"};
    private final Class<?> connector;
    private final Method kind, number;
    private final Method[] network = new Method[2], driver = new Method[2];
    private final Method save, load;

    public DeepResonanceHandler() {
        try {
            connector = Class.forName("mcjty.lib.multiblock.IMultiblockConnector");
            kind = connector.getMethod("getId");
            number = connector.getMethod("getMultiblockId");
            String[] of = {"mcjty.deepresonance.modules.tank.data.DRTankNetwork", "mcjty.deepresonance.modules.generator.data.DRGeneratorNetwork"};
            for (int i = 0; i < 2; i++) {
                network[i] = Class.forName(of[i]).getMethod("getNetwork", net.minecraft.world.level.Level.class);
                driver[i] = Class.forName(of[i]).getMethod("getDriver");
            }
            Class<?> d = Class.forName("mcjty.lib.multiblock.MultiblockDriver");
            save = d.getMethod("save", CompoundTag.class);
            load = d.getMethod("load", CompoundTag.class);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public String name() {
        return "Deep Resonance";
    }

    private CompoundTag all(ServerLevel level, int i) {
        return (CompoundTag) Reflect.call(save, Reflect.call(driver[i], Reflect.call(network[i], null, level)), new CompoundTag());
    }

    @Override
    public CompoundTag outside(ServerLevel level, Box box, Predicate<BlockPos> inside, List<Tag> data) {
        CompoundTag out = new CompoundTag();
        for (int i = 0; i < 2; i++) {
            Set<Integer> numbers = new HashSet<>();
            for (BlockEntity be : Reflect.standing(level, box, inside)) {
                if (connector.isInstance(be) && Reflect.call(kind, be).toString().equals("deepresonance:" + KINDS[i])) {
                    numbers.add((Integer) Reflect.call(number, be));
                }
            }
            ListTag rows = new ListTag();
            for (Tag t : numbers.isEmpty() ? new ListTag() : all(level, i).getList("mb", Tag.TAG_COMPOUND)) {
                if (numbers.contains(((CompoundTag) t).getInt("id"))) {
                    rows.add(t.copy());
                }
            }
            if (!rows.isEmpty()) {
                out.put(KINDS[i], rows);
            }
        }
        return out.isEmpty() ? null : out;
    }

    @Override
    public void outsideBack(ServerLevel level, Box box, Predicate<BlockPos> inside, CompoundTag saved, @Nullable Shift shift) {
        for (int i = 0; i < 2; i++) {
            ListTag rows = saved.getList(KINDS[i], Tag.TAG_COMPOUND);
            if (rows.isEmpty()) {
                continue;
            }
            CompoundTag all = all(level, i);
            ListTag now = all.getList("mb", Tag.TAG_COMPOUND);
            Set<Integer> numbers = new HashSet<>();
            rows.forEach(t -> numbers.add(((CompoundTag) t).getInt("id")));
            now.removeIf(t -> numbers.contains(((CompoundTag) t).getInt("id")));
            rows.forEach(t -> now.add(t.copy()));
            Object net = Reflect.call(network[i], null, level);
            Reflect.call(load, Reflect.call(driver[i], net), all);
            ((net.minecraft.world.level.saveddata.SavedData) net).setDirty();
        }
    }
}
