package com.mrgregles.bsp_core.relocation.compat;

import com.mrgregles.bsp_core.compat.SophisticatedBackpacksCompat;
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
import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * FR-6c: Sophisticated Backpacks in a full rollback. A backpack, placed or as an item, keeps what is in it in one list for the server
 * ({@code BackpackStorage}), by the id on its item. One that has an id but nothing kept yet is named without contents, so one that comes
 * back never shares an id with one someone took.
 */
public final class SophisticatedBackpacksHandler implements RelocationHandler {
    private static final String BLOCK = "sophisticatedbackpacks:backpack";
    private final Method list, get, set, remove;
    private final Class<?> placed;

    public SophisticatedBackpacksHandler() {
        try {
            Class<?> c = Class.forName("net.p3pp3rf1y.sophisticatedbackpacks.backpack.BackpackStorage");
            list = c.getMethod("get");
            get = c.getMethod("getBackpackContents", UUID.class);
            set = c.getMethod("setBackpackContents", UUID.class, CompoundTag.class);
            remove = c.getMethod("removeBackpackContents", UUID.class);
            placed = Class.forName("net.p3pp3rf1y.sophisticatedbackpacks.backpack.BackpackBlockEntity");
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public String name() {
        return "Sophisticated Backpacks";
    }

    @Override
    public List<String> outsideMods() {
        return List.of(SophisticatedBackpacksCompat.MOD_ID);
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
        data.forEach(t -> named(t, u -> {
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

    /** The ids backpacks in {@code t} have, however deep. */
    private static void named(Tag t, Consumer<UUID> to) {
        if (t instanceof CompoundTag c) {
            if (c.hasUUID(SophisticatedBackpacksCompat.CONTENTS_UUID)) {
                to.accept(c.getUUID(SophisticatedBackpacksCompat.CONTENTS_UUID));
            }
            c.getAllKeys().forEach(k -> named(c.get(k), to));
        } else if (t instanceof ListTag l) {
            l.forEach(x -> named(x, to));
        }
    }

    @Override
    public void outsideBack(ServerLevel level, Box box, Predicate<BlockPos> inside, CompoundTag saved, @Nullable Shift shift) {
        Object all = Reflect.call(list, null);
        for (Tag t : saved.getList("Stores", Tag.TAG_COMPOUND)) {
            CompoundTag s = (CompoundTag) t;
            Reflect.call(remove, all, s.getUUID("Id")); // the mod's set only adds to what is there; without contents: first used since
            if (s.contains("Data", Tag.TAG_COMPOUND)) {
                Reflect.call(set, all, s.getUUID("Id"), s.getCompound("Data").copy());
            }
        }
        // a placed one read its slots as its block came back, before this: it reads them again, or it would write the old ones over these
        for (BlockEntity be : Reflect.standing(level, box, inside)) {
            if (placed.isInstance(be)) {
                be.onLoad();
            }
        }
    }

    /** One linked with an Ender Linker: its items belong to the whole group, wherever the others are. */
    @Override
    public boolean shared(CompoundTag tag) {
        return tag.getString("id").equals(BLOCK)
                && tag.getCompound("backpackData").getCompound("tag").getCompound("linked_storage").contains("endpoint", Tag.TAG_COMPOUND);
    }
}
