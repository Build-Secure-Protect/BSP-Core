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
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * FR-6f: RFTools Storage in a full rollback. A storage module, in a Modular Storage or loose, keeps its items in one list for the server
 * ({@code StorageHolder}), by the id on the module. One that has an id but nothing kept yet is named without contents: it comes back
 * empty, and shares no id with one someone took.
 */
public final class RfToolsStorageHandler implements RelocationHandler {
    private static final String ID = "uuid", DATA = "Data";
    private final Method holder, save, write, resize, updated;
    private final Constructor<?> read;
    private final Field entries, stacks;

    public RfToolsStorageHandler() {
        try {
            Class<?> all = Class.forName("mcjty.rftoolsstorage.storage.StorageHolder"), one = Class.forName("mcjty.rftoolsstorage.storage.StorageEntry");
            holder = all.getMethod("get", Level.class);
            save = all.getMethod("save");
            entries = Reflect.field(all, "storageEntryMap");
            read = one.getConstructor(CompoundTag.class);
            write = one.getMethod("write");
            resize = one.getMethod("resize", int.class, String.class);
            updated = one.getMethod("updateVersion");
            stacks = Reflect.field(one, "stacks");
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("RFTools Storage is not the version BSP-Core's relocation knows (5.0)", e);
        }
    }

    @Override
    public String name() {
        return "RFTools Storage";
    }

    @Override
    public List<String> outsideMods() {
        return List.of("rftoolsstorage");
    }

    @SuppressWarnings("unchecked")
    private Map<UUID, Object> all(ServerLevel level) {
        return (Map<UUID, Object>) Reflect.get(entries, Reflect.call(holder, null, level));
    }

    @Override
    public CompoundTag outside(ServerLevel level, Box box, Predicate<BlockPos> inside, List<Tag> data) {
        Map<UUID, Object> all = all(level);
        ListTag stores = new ListTag();
        Set<UUID> seen = new HashSet<>();
        data.forEach(t -> Outside.ids(t, u -> {
            Object kept = all.get(u);
            if (kept != null && seen.add(u)) {
                CompoundTag s = new CompoundTag();
                s.putUUID("Id", u);
                CompoundTag d = ((CompoundTag) Reflect.call(write, kept)).copy();
                d.remove("UUID"); // the store's own id says whose it is
                s.put(DATA, d);
                stores.add(s);
            }
        }));
        data.forEach(t -> modules(t, u -> {
            if (seen.add(u)) {
                CompoundTag s = new CompoundTag();
                s.putUUID("Id", u);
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

    /** The ids of the storage modules in {@code t}, however deep. */
    private static void modules(Tag t, Consumer<UUID> to) {
        if (t instanceof CompoundTag c) {
            if (c.getString("id").startsWith("rftoolsstorage:storage_module") && c.getCompound("tag").hasUUID(ID)) {
                to.accept(c.getCompound("tag").getUUID(ID));
            }
            c.getAllKeys().forEach(k -> modules(c.get(k), to));
        } else if (t instanceof ListTag l) {
            l.forEach(x -> modules(x, to));
        }
    }

    @Override
    public void outsideBack(ServerLevel level, Box box, Predicate<BlockPos> inside, CompoundTag saved, @Nullable Shift shift) {
        Map<UUID, Object> all = all(level);
        for (Tag t : saved.getList("Stores", Tag.TAG_COMPOUND)) {
            CompoundTag s = (CompoundTag) t;
            UUID id = s.getUUID("Id");
            Object now = all.get(id);
            if (!s.contains(DATA, Tag.TAG_COMPOUND)) {
                if (now != null) { // first used since
                    ((List<?>) Reflect.get(stacks, now)).clear(); // sets every slot of a list of a fixed size to nothing
                    Reflect.call(updated, now);
                }
                continue;
            }
            CompoundTag d = s.getCompound(DATA).copy();
            d.putUUID("UUID", id);
            Object then;
            try {
                then = read.newInstance(d);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
            if (now == null) {
                all.put(id, then);
                continue;
            }
            // the entry stays the same one: a storage or an open screen that has it would go on with the old items
            Reflect.call(resize, now, d.getInt("slots"), d.getString("createdBy"));
            try {
                stacks.set(now, Reflect.get(stacks, then));
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
            Reflect.call(updated, now);
        }
        Reflect.call(save, Reflect.call(holder, null, level));
    }
}
