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

import javax.annotation.Nullable;
import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * FR-6b: Sophisticated Storage in a full rollback. A placed storage keeps its items in its own saved data, so the copy of the blocks has
 * them; a packed one (a shulker box, a packed barrel or chest as an item) keeps them in one list for the server, by the id on the item
 * ({@code ItemContentsStorage}). A placed storage remembers the id its item had and will have again: it is named here too, without
 * contents, so one that comes back never shares an id with an item someone took. Its links to controllers: {@link StorageControllersHandler}.
 */
public final class SophisticatedStorageHandler implements RelocationHandler {
    private final Method list, get, set, remove;

    public SophisticatedStorageHandler() {
        try {
            Class<?> c = Class.forName("net.p3pp3rf1y.sophisticatedstorage.block.ItemContentsStorage");
            list = c.getMethod("get");
            get = c.getMethod("getStorageContents", UUID.class);
            remove = c.getMethod("removeStorageContents", UUID.class);
            set = c.getMethod("setStorageContents", UUID.class, CompoundTag.class);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public String name() {
        return "Sophisticated Storage";
    }

    @Override
    public List<String> outsideMods() {
        return List.of("sophisticatedstorage");
    }

    @Override
    public CompoundTag outside(ServerLevel level, Box box, Predicate<BlockPos> inside, List<Tag> data) {
        Object all = Reflect.call(list, null);
        ListTag stores = new ListTag();
        Set<UUID> seen = new HashSet<>();
        data.forEach(t -> Outside.ids(t, u -> {
            CompoundTag kept = seen.contains(u) ? null : (CompoundTag) ((Optional<?>) Reflect.call(get, all, u)).orElse(null);
            if (kept != null) {
                seen.add(u);
                CompoundTag s = new CompoundTag();
                s.putUUID("Id", u);
                s.put("Data", kept.copy());
                stores.add(s);
            }
        }));
        for (Tag t : data) {
            if (t instanceof CompoundTag be && be.getString("id").startsWith("sophisticatedstorage:")) {
                CompoundTag wrapper = be.getCompound("storageWrapper");
                if (wrapper.hasUUID("uuid") && seen.add(wrapper.getUUID("uuid"))) {
                    CompoundTag s = new CompoundTag();
                    s.putUUID("Id", wrapper.getUUID("uuid"));
                    stores.add(s);
                }
            }
        }
        data.forEach(t -> packed(t, u -> {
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

    /** The ids packed storages in {@code t} have as items, however deep. */
    private static void packed(Tag t, java.util.function.Consumer<UUID> to) {
        if (t instanceof CompoundTag c) {
            if (c.getString("id").startsWith("sophisticatedstorage:") && c.getCompound("tag").hasUUID("uuid")) {
                to.accept(c.getCompound("tag").getUUID("uuid"));
            }
            c.getAllKeys().forEach(k -> packed(c.get(k), to));
        } else if (t instanceof ListTag l) {
            l.forEach(x -> packed(x, to));
        }
    }

    @Override
    public void outsideBack(ServerLevel level, Box box, Predicate<BlockPos> inside, CompoundTag saved, @Nullable Shift shift) {
        Object all = Reflect.call(list, null);
        for (Tag t : saved.getList("Stores", Tag.TAG_COMPOUND)) {
            CompoundTag s = (CompoundTag) t;
            Reflect.call(remove, all, s.getUUID("Id")); // without contents: first used since
            if (s.contains("Data", Tag.TAG_COMPOUND)) {
                Reflect.call(set, all, s.getUUID("Id"), s.getCompound("Data").copy());
            }
        }
    }

    /** One linked with an Ender Linker: its items belong to the whole group, wherever its other blocks are. */
    @Override
    public boolean shared(CompoundTag tag) {
        return tag.getString("id").startsWith("sophisticatedstorage:") && tag.contains("linkedStorageEndpoint", Tag.TAG_COMPOUND);
    }
}
