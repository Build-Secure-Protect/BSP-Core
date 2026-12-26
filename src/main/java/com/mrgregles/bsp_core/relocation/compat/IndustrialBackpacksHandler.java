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
 * FR-7: Industrial Foregoing's Infinity Backpack in a full rollback. The item has an id, written as text; what is in it is in one list
 * for the server ({@code BackpackDataManager}). Reflection only.
 */
public final class IndustrialBackpacksHandler implements RelocationHandler {
    private final Field packs;
    private final Method list, create;

    public IndustrialBackpacksHandler() {
        try {
            Class<?> all = Class.forName("com.buuz135.industrial.worlddata.BackpackDataManager");
            list = all.getMethod("getData", net.minecraft.world.level.LevelAccessor.class);
            create = all.getMethod("createBackPack", UUID.class);
            packs = Reflect.field(all, "itemHandlers");
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public String name() {
        return "Industrial Foregoing backpacks";
    }

    @Override
    public CompoundTag outside(ServerLevel level, Box box, Predicate<BlockPos> inside, List<Tag> data) {
        Map<?, ?> all = (Map<?, ?>) Reflect.get(packs, Reflect.call(list, null, level));
        ListTag stores = new ListTag();
        Set<UUID> seen = new HashSet<>();
        data.forEach(t -> Outside.ids(t, u -> {
            Object kept = all.get(u.toString());
            if (kept != null && seen.add(u)) {
                CompoundTag s = new CompoundTag();
                s.putUUID("Id", u);
                s.put("Data", ((CompoundTag) ((net.minecraftforge.common.util.INBTSerializable<?>) kept).serializeNBT()).copy());
                stores.add(s);
            }
        }));
        if (stores.isEmpty()) {
            return null;
        }
        CompoundTag out = new CompoundTag();
        out.put("Stores", stores);
        return out;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void outsideBack(ServerLevel level, Box box, Predicate<BlockPos> inside, CompoundTag saved, @Nullable Shift shift) {
        Object data = Reflect.call(list, null, level);
        Map<?, ?> all = (Map<?, ?>) Reflect.get(packs, data);
        for (Tag t : saved.getList("Stores", Tag.TAG_COMPOUND)) {
            CompoundTag s = (CompoundTag) t;
            UUID id = s.getUUID("Id");
            if (all.get(id.toString()) == null) {
                Reflect.call(create, data, id);
            }
            // the one there stays: an open screen has it; its data has every slot
            ((net.minecraftforge.common.util.INBTSerializable<CompoundTag>) all.get(id.toString())).deserializeNBT(s.getCompound("Data").copy());
            ((net.minecraft.world.level.saveddata.SavedData) data).setDirty();
        }
    }
}
