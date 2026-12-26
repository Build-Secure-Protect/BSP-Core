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
 * FR-7: AE2 Things' DISK drives in a full rollback. A drive as an item has an id only; what is on it is in one list for the server
 * ({@code StorageManager}). AE2's own cells keep theirs in the item, so the copy of the blocks has them. Reflection only.
 */
public final class Ae2ThingsHandler implements RelocationHandler {
    private final Field disks;
    private final Method list, update, remove, write, read;

    public Ae2ThingsHandler() {
        try {
            Class<?> all = Class.forName("io.github.projectet.ae2things.util.StorageManager"), one = Class.forName("io.github.projectet.ae2things.util.DataStorage");
            list = all.getMethod("getInstance", net.minecraft.server.MinecraftServer.class);
            disks = Reflect.field(all, "disks");
            update = all.getMethod("updateDisk", UUID.class, one);
            remove = all.getMethod("removeDisk", UUID.class);
            write = one.getMethod("toNbt");
            read = one.getMethod("fromNbt", CompoundTag.class);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public String name() {
        return "AE2 Things";
    }

    @Override
    public CompoundTag outside(ServerLevel level, Box box, Predicate<BlockPos> inside, List<Tag> data) {
        Map<?, ?> all = (Map<?, ?>) Reflect.get(disks, Reflect.call(list, null, level.getServer()));
        ListTag stores = new ListTag();
        Set<UUID> seen = new HashSet<>();
        data.forEach(t -> Outside.ids(t, u -> {
            Object kept = all.get(u);
            if (kept != null && seen.add(u)) {
                CompoundTag s = new CompoundTag();
                s.putUUID("Id", u);
                s.put("Data", ((CompoundTag) Reflect.call(write, kept)).copy());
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
    public void outsideBack(ServerLevel level, Box box, Predicate<BlockPos> inside, CompoundTag saved, @Nullable Shift shift) {
        Object all = Reflect.call(list, null, level.getServer());
        for (Tag t : saved.getList("Stores", Tag.TAG_COMPOUND)) {
            CompoundTag s = (CompoundTag) t;
            Reflect.call(remove, all, s.getUUID("Id"));
            Reflect.call(update, all, s.getUUID("Id"), Reflect.call(read, null, s.getCompound("Data").copy()));
        }
        // an ME Drive or Chest that stands already has read its disks: it reads them again, or it would write the old items over these
        for (BlockEntity be : Reflect.standing(level, box, inside)) {
            reread(be);
        }
    }

    private static void reread(BlockEntity be) {
        for (Class<?> c = be.getClass(); c != null; c = c.getSuperclass()) {
            boolean drive = c.getName().equals("appeng.blockentity.storage.DriveBlockEntity");
            if (drive || c.getName().equals("appeng.blockentity.storage.ChestBlockEntity")) {
                try {
                    Object cells = drive ? c.getMethod("getInternalInventory").invoke(be) : Reflect.get(Reflect.field(c, "cellInventory"), be);
                    c.getMethod("onChangeInventory", Class.forName("appeng.api.inventories.InternalInventory"), int.class).invoke(be, cells, 0);
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException(e);
                }
                return;
            }
        }
    }
}
