package com.mrgregles.bsp_core.relocation.compat;

import com.mrgregles.bsp_core.relocation.Box;
import com.mrgregles.bsp_core.relocation.RelocationHandler;
import com.mrgregles.bsp_core.relocation.Shift;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import javax.annotation.Nullable;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * FR-6e: Dank Storage in a full rollback. A dank, docked or as an item, keeps what is in it in the world's data under its frequency, a
 * number any dank can be set to. By the owner's word a frequency in the base goes back to what it held, for every dank on it, and the
 * preview says which. So a taken dank gets no list of its own: it and the one that comes back show the same items.
 */
public final class DankStorageHandler implements RelocationHandler {
    private static final String SETTINGS = "settings", FREQUENCY = "dankstorage:frequency", DANKS = "Danks", DATA = "Data", STATS = "DankStats", ZERO = "zero";
    private final Method getData, write, save, read, frequency;
    private final Field storage, cache, inMenu;
    private final Class<?> menu;

    public DankStorageHandler() {
        try {
            Class<?> data = Class.forName("tfar.dankstorage.world.CDankSavedData"), inventory = Class.forName("tfar.dankstorage.inventory.DankInterface");
            getData = Class.forName("tfar.dankstorage.DankStorage").getMethod("getData", int.class, MinecraftServer.class);
            write = data.getMethod("write", CompoundTag.class);
            storage = Reflect.field(data, "storage");
            cache = Reflect.field(data, "cache");
            save = inventory.getMethod("save");
            read = inventory.getMethod("read", CompoundTag.class);
            frequency = inventory.getMethod("frequency");
            menu = Class.forName("tfar.dankstorage.menu.AbstractDankMenu");
            inMenu = Reflect.field(menu, "dankInventory");
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public String name() {
        return "Dank Storage";
    }

    @Override
    public List<String> outsideMods() {
        return List.of("dankstorage");
    }

    @Override
    public void outsideNames(Tag data, Consumer<Object> found) {
        frequencies(data, f -> found.accept("dank " + f));
    }

    /** The frequency of every dank in {@code t}, docked or an item, however deep. */
    private static void frequencies(Tag t, Consumer<Integer> to) {
        if (t instanceof CompoundTag c) {
            CompoundTag s = c.getCompound(SETTINGS);
            if (s.contains(FREQUENCY, Tag.TAG_INT) && s.getInt(FREQUENCY) >= 0) {
                to.accept(s.getInt(FREQUENCY));
            }
            c.getAllKeys().forEach(k -> frequencies(c.get(k), to));
        } else if (t instanceof ListTag l) {
            l.forEach(x -> frequencies(x, to));
        }
    }

    private CompoundTag now(Object data) {
        Object open = Reflect.get(cache, data);
        CompoundTag kept = (CompoundTag) Reflect.get(storage, data);
        return (open == null || kept.getString(STATS).equals(ZERO) ? kept : (CompoundTag) Reflect.call(save, open)).copy();
    }

    @Override
    public CompoundTag outside(ServerLevel level, Box box, Predicate<BlockPos> inside, List<Tag> data) {
        Set<Integer> all = new TreeSet<>();
        data.forEach(t -> frequencies(t, all::add));
        if (all.isEmpty()) {
            return null;
        }
        ListTag danks = new ListTag();
        for (int f : all) {
            CompoundTag d = named(f);
            d.put(DATA, now(Reflect.call(getData, null, f, level.getServer())));
            danks.add(d);
        }
        CompoundTag out = new CompoundTag();
        out.put(DANKS, danks);
        return out;
    }

    private static CompoundTag named(int frequency) {
        CompoundTag s = new CompoundTag(), d = new CompoundTag();
        s.putInt(FREQUENCY, frequency);
        d.put(SETTINGS, s);
        return d;
    }

    @Override
    public void outsideBack(ServerLevel level, Box box, Predicate<BlockPos> inside, CompoundTag saved, @Nullable Shift shift) {
        for (Tag t : saved.getList(DANKS, Tag.TAG_COMPOUND)) {
            CompoundTag d = (CompoundTag) t;
            int f = d.getCompound(SETTINGS).getInt(FREQUENCY);
            CompoundTag to = d.getCompound(DATA).copy();
            Object data = Reflect.call(getData, null, f, level.getServer());
            if (to.getString(STATS).equals(ZERO)) { // never used then: emptied, but with the size it has now, as the mod can't open one of size 0
                String size = ((CompoundTag) Reflect.get(storage, data)).getString(STATS);
                if (size.equals(ZERO)) {
                    continue;
                }
                to.putString(STATS, size);
            }
            for (ServerPlayer p : level.getServer().getPlayerList().getPlayers()) { // its slots may be fewer now
                if (menu.isInstance(p.containerMenu) && (Integer) Reflect.call(frequency, Reflect.get(inMenu, p.containerMenu)) == f) {
                    p.closeContainer();
                }
            }
            Object open = Reflect.get(cache, data);
            if (open != null) {
                Reflect.call(read, open, to.copy()); // every dank on it works with this one: it would write its old items over these
            }
            Reflect.call(write, data, to);
        }
    }

    @Override
    public Tag outsideOver(CompoundTag saved) {
        ListTag out = new ListTag();
        frequencies(saved.getList(DANKS, Tag.TAG_COMPOUND), f -> out.add(named(f)));
        return out;
    }

    @Override
    public String outsideWarning(CompoundTag saved) {
        Set<Integer> all = new TreeSet<>();
        frequencies(saved.getList(DANKS, Tag.TAG_COMPOUND), all::add);
        StringBuilder b = new StringBuilder();
        all.forEach(f -> b.append(b.length() > 0 ? ", " : "").append(f));
        return "Danks go back by frequency: " + b + ". Any other dank set to one of these, a player's or another base's, goes back too.";
    }
}
