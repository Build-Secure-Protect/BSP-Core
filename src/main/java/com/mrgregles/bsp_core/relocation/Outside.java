package com.mrgregles.bsp_core.relocation;

import com.mrgregles.bsp_core.BSPCore;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * FR-6: what mods keep of a place outside its blocks (a storage disk's contents, a network's settings), for a full rollback. One file
 * goes with each pair of copies: {@link #ORIGIN} and {@link #LANDING}, each holding, by handler name, what
 * {@link RelocationHandler#outside} gave. Its {@code Stores} are contents kept under an id that an item or a block names; anything else
 * in it is the handler's own.
 */
public final class Outside {
    static final String ORIGIN = "origin", LANDING = "landing", STORES = "Stores", ID = "Id";

    /** Test hook: the next time this handler's part goes back, it throws. */
    @Nullable
    public static String failForTest;

    private Outside() {}

    /**
     * What every handler keeps for the place {@code c} was read from; {@code more} is other saved data that may name a store (mobs). An
     * error is thrown: a copy without a mod's part must not pass for a whole one.
     */
    static CompoundTag take(ServerLevel level, Box box, @Nullable Predicate<BlockPos> inside, Capture c, @Nullable Tag more) {
        List<Tag> data = new ArrayList<>();
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        c.blockEntities.forEach((i, tag) -> {
            box.pos(i, at);
            if (inside == null || inside.test(at)) {
                data.add(tag);
            }
        });
        if (more != null) {
            data.add(more);
        }
        // a store may name others (a box on a disk, a box in a box), of any mod: again until nothing new is named
        Set<Object> named = new HashSet<>();
        data.forEach(t -> names(t, named::add));
        while (true) {
            CompoundTag out = new CompoundTag();
            for (RelocationHandler h : RelocationHandlers.all()) {
                CompoundTag t = h.outside(level, box, inside == null ? p -> true : inside, data);
                if (t != null) {
                    out.put(h.name(), t);
                }
            }
            int before = named.size();
            names(out, named::add);
            if (named.size() == before) {
                return out;
            }
            data.add(out);
        }
    }

    /** FR-6g: the places elsewhere that {@link #take} would read whole for this one, as far as they are in memory. */
    static Set<Box> places(ServerLevel level, Box box, @Nullable Predicate<BlockPos> inside, @Nullable Tag more) {
        Set<Box> out = new java.util.LinkedHashSet<>();
        List<RelocationHandler> ask = FarPlaces.handlers();
        if (ask.isEmpty()) {
            return out;
        }
        ask.forEach(h -> h.asking(out));
        try {
            take(level, box, inside, Capture.take(level, box), more);
        } finally {
            ask.forEach(h -> h.asking(null));
        }
        return out;
    }

    private static void names(Tag t, Consumer<Object> found) {
        ids(t, found::accept);
        RelocationHandlers.all().forEach(h -> h.outsideNames(t, found));
    }

    /** {@code more} for {@link #take}, with what putting {@code part} back would write over ({@link RelocationHandler#outsideOver}). */
    static CompoundTag over(CompoundTag part, @Nullable Tag more) {
        CompoundTag out = new CompoundTag();
        if (more != null) {
            out.put("More", more);
        }
        for (RelocationHandler h : RelocationHandlers.all()) {
            Tag t = part.contains(h.name(), Tag.TAG_COMPOUND) ? h.outsideOver(part.getCompound(h.name())) : null;
            if (t != null) {
                out.put(h.name(), t);
            }
        }
        return out;
    }

    /** What the mods have to say to staff of putting {@code part} back. */
    public static List<String> warnings(CompoundTag part) {
        List<String> out = new ArrayList<>();
        for (RelocationHandler h : RelocationHandlers.all()) {
            String w = part.contains(h.name(), Tag.TAG_COMPOUND) ? h.outsideWarning(part.getCompound(h.name())) : null;
            if (w != null) {
                out.add(w);
            }
        }
        return out;
    }

    /** Whether the block entity of this saved data shares its contents with blocks elsewhere ({@link RelocationHandler#shared}). */
    static boolean shared(@Nullable CompoundTag tag) {
        return tag != null && RelocationHandlers.all().stream().anyMatch(h -> h.shared(tag));
    }

    static CompoundTag both(CompoundTag origin, CompoundTag landing) {
        CompoundTag t = new CompoundTag();
        t.put(ORIGIN, origin);
        t.put(LANDING, landing);
        return t;
    }

    /** Puts {@code part} (one place of a file) back at {@code shift}'s new place, or (null) at a place nothing came to; returns the errors. */
    static List<String> back(ServerLevel level, Box box, Predicate<BlockPos> inside, CompoundTag part, @Nullable Shift shift) {
        List<String> errors = new ArrayList<>();
        for (RelocationHandler h : RelocationHandlers.all()) {
            if (!part.contains(h.name(), Tag.TAG_COMPOUND)) {
                continue;
            }
            try {
                if (h.name().equals(failForTest)) {
                    failForTest = null;
                    throw new IllegalStateException("test hook: this mod's part can't be put back");
                }
                h.outsideBack(level, box, inside, part.getCompound(h.name()), shift);
            } catch (RuntimeException | LinkageError e) {
                BSPCore.LOGGER.error("BSP-Core relocation: the {} handler could not put back what it keeps for {}", h.name(), box, e);
                errors.add(h.name() + ": " + e);
            }
        }
        return errors;
    }

    /** The ids of every store in a file. */
    static Set<UUID> stores(CompoundTag file) {
        Set<UUID> out = new HashSet<>();
        for (String place : new String[] {ORIGIN, LANDING}) {
            CompoundTag part = file.getCompound(place);
            for (String name : part.getAllKeys()) {
                part.getCompound(name).getList(STORES, Tag.TAG_COMPOUND).forEach(t -> out.add(((CompoundTag) t).getUUID(ID)));
            }
        }
        return out;
    }

    /** Every id in saved data, however deep. */
    public static void ids(@Nullable Tag tag, Consumer<UUID> found) {
        if (tag instanceof IntArrayTag a && a.size() == 4) {
            found.accept(UUIDUtil.uuidFromIntArray(a.getAsIntArray()));
        } else if (text(tag) != null) {
            found.accept(text(tag));
        } else if (tag instanceof CompoundTag c) {
            c.getAllKeys().forEach(k -> ids(c.get(k), found));
        } else if (tag instanceof ListTag l && (l.getElementType() == Tag.TAG_COMPOUND || l.getElementType() == Tag.TAG_LIST || l.getElementType() == Tag.TAG_INT_ARRAY)) {
            l.forEach(t -> ids(t, found));
        }
    }

    /** Gives every id in {@code tag} that {@code now} names its new one, in place. */
    /** FR-7: an id written as text (Industrial Foregoing's backpacks), or null. */
    @Nullable
    private static UUID text(@Nullable Tag t) {
        String s = t instanceof net.minecraft.nbt.StringTag ? t.getAsString() : "";
        if (s.length() != 36 || s.charAt(8) != '-' || s.charAt(13) != '-') {
            return null;
        }
        try {
            return UUID.fromString(s);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    static void rename(@Nullable Tag tag, Map<UUID, UUID> now) {
        if (now.isEmpty()) {
            return;
        }
        if (tag instanceof CompoundTag c) {
            for (String k : List.copyOf(c.getAllKeys())) {
                Tag t = c.get(k);
                UUID to = named(t, now), text = text(t);
                if (to != null) {
                    c.putUUID(k, to);
                } else if (text != null && now.containsKey(text)) {
                    c.putString(k, now.get(text).toString());
                } else {
                    rename(t, now);
                }
            }
        } else if (tag instanceof ListTag l) {
            for (int i = 0; i < l.size(); i++) {
                UUID to = named(l.get(i), now);
                if (to != null) {
                    l.set(i, new IntArrayTag(UUIDUtil.uuidToIntArray(to)));
                } else {
                    rename(l.get(i), now);
                }
            }
        }
    }

    @Nullable
    private static UUID named(@Nullable Tag t, Map<UUID, UUID> now) {
        return t instanceof IntArrayTag a && a.size() == 4 ? now.get(UUIDUtil.uuidFromIntArray(a.getAsIntArray())) : null;
    }
}
