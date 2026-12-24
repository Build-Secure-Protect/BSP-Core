package com.mrgregles.bsp_core.relocation;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.LongPredicate;

/**
 * Blocks that stood in {@link #from} now stand {@link #offset} away, in the same world: a move (the box to its landing) or a restore
 * (the landing back to the box). {@code moved}, when given, says which of the positions in {@code from} (as {@link BlockPos#asLong})
 * really went; a restore leaves some behind. Stores kept by position use it to follow their blocks ({@link RelocationHandler#moved}).
 *
 * <p>{@code carries}: the entries kept at the old place are the real ones and replace any at the new place. True for a move (a block
 * entity built at the landing registers itself afresh as it loads) and for a restore after the move's handlers ran; false for a restore
 * of a move stopped before they ran, where the old place's entries never left and the landing's are the fresh ones, to be dropped.
 * {@code restore}: this puts a move back (the blocks go from the landing to where they stood).
 */
public record Shift(Box from, BlockPos offset, @Nullable LongPredicate moved, boolean carries, boolean restore,
                    net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> toDimension) {

    /** A move within one world. */
    public Shift(Box from, BlockPos offset, @Nullable LongPredicate moved, boolean carries, boolean restore) {
        this(from, offset, moved, carries, restore, from.dimension());
    }

    /** Whether the blocks go to another world (RL-9b). */
    public boolean otherWorld() {
        return !toDimension.equals(from.dimension());
    }

    public Box to() {
        return new Box(toDimension, from.min().offset(offset), from.max().offset(offset));
    }

    /** Whether the block at {@code pos} (in this world) went with the move. */
    public boolean covers(BlockPos pos) {
        return from.contains(pos) && (moved == null || moved.test(pos.asLong()));
    }

    /** Whether the block at {@code pos} went with the move. */
    public boolean covers(GlobalPos pos) {
        return pos.dimension().equals(from.dimension()) && covers(pos.pos());
    }

    public BlockPos apply(BlockPos pos) {
        return pos.offset(offset);
    }

    public GlobalPos apply(GlobalPos pos) {
        return GlobalPos.of(pos.dimension().equals(from.dimension()) ? toDimension : pos.dimension(), pos.pos().offset(offset));
    }

    /** Where {@code pos} is now: moved when it went with the move, else the same. */
    public BlockPos follow(BlockPos pos) {
        return covers(pos) ? apply(pos) : pos;
    }

    /** Where {@code pos} is now: moved when it went with the move, else the same. */
    public GlobalPos follow(GlobalPos pos) {
        return covers(pos) ? apply(pos) : pos;
    }

    /**
     * Moves every entry of {@code map} kept at a position that went to its new position. An entry already at the new position (the
     * block registered itself there as it loaded) is replaced when {@link #carries}, else kept and the old one dropped. Returns how
     * many old entries there were.
     */
    public <V> int rekey(Map<GlobalPos, V> map) {
        List<GlobalPos> old = new ArrayList<>();
        for (GlobalPos p : map.keySet()) {
            if (covers(p)) {
                old.add(p);
            }
        }
        for (GlobalPos p : old) {
            V v = map.remove(p);
            if (carries) {
                map.put(apply(p), v);
            } else {
                map.putIfAbsent(apply(p), v);
            }
        }
        return old.size();
    }

    // ------------------------------------------------------------------ saved data of a block entity

    /** A world's name at {@code dimKey} and a packed position at {@code posKey}: both follow the move when the position went with it. */
    private void pair(CompoundTag tag, String dimKey, String posKey) {
        if (tag.contains(posKey, Tag.TAG_LONG) && covers(BlockPos.of(tag.getLong(posKey)))) {
            tag.putLong(posKey, apply(BlockPos.of(tag.getLong(posKey))).asLong());
            tag.putString(dimKey, toDimension.location().toString());
        }
    }

    /** Moves each packed position in the long array at {@code key} of {@code tag} that went with the move. */
    public void longArray(CompoundTag tag, String key) {
        if (!tag.contains(key, Tag.TAG_LONG_ARRAY)) {
            return;
        }
        long[] v = tag.getLongArray(key);
        boolean changed = false;
        for (int i = 0; i < v.length; i++) {
            BlockPos p = BlockPos.of(v[i]);
            if (covers(p)) {
                v[i] = apply(p).asLong();
                changed = true;
            }
        }
        if (changed) {
            tag.putLongArray(key, v);
        }
    }

    /** Moves the long position at {@code key} of {@code tag} when it went with the move. */
    public void longPos(CompoundTag tag, String key) {
        if (tag.contains(key, Tag.TAG_LONG)) {
            BlockPos p = BlockPos.of(tag.getLong(key));
            if (covers(p)) {
                tag.putLong(key, apply(p).asLong());
            }
        }
    }

    /** Moves the position written by {@code NbtUtils.writeBlockPos} at {@code key} when it went with the move. */
    public void xyzPos(CompoundTag tag, String key) {
        if (tag.contains(key, Tag.TAG_COMPOUND)) {
            CompoundTag c = tag.getCompound(key);
            if (c.contains("X") && c.contains("Y") && c.contains("Z")) {
                BlockPos p = new BlockPos(c.getInt("X"), c.getInt("Y"), c.getInt("Z"));
                if (covers(p)) {
                    BlockPos q = apply(p);
                    c.putInt("X", q.getX());
                    c.putInt("Y", q.getY());
                    c.putInt("Z", q.getZ());
                }
            }
        }
    }

    /** Moves the long position at {@code key} of every compound in the list at {@code list}. */
    public void longPosInList(CompoundTag tag, String list, String key) {
        if (tag.contains(list, Tag.TAG_LIST)) {
            ListTag l = tag.getList(list, Tag.TAG_COMPOUND);
            for (int i = 0; i < l.size(); i++) {
                longPos(l.getCompound(i), key);
            }
        }
    }

    /**
     * Moves every world position written as a pair {@code <key>Dim} (the world's id) and {@code <key>Pos} (a long), the way
     * {@code Links.save} and {@code Anchor.save} write them, anywhere in {@code tag}, its compounds and its lists (a Link Card inside a
     * block entity included). Only positions in this world that went with the move change.
     */
    public void globalPairs(CompoundTag tag) {
        String dim = from.dimension().location().toString();
        for (String k : tag.getAllKeys()) {
            Tag t = tag.get(k);
            if (t instanceof CompoundTag c) {
                globalPairs(c);
            } else if (t instanceof ListTag l && l.getElementType() == Tag.TAG_COMPOUND) {
                for (int i = 0; i < l.size(); i++) {
                    globalPairs(l.getCompound(i));
                }
            } else if (k.endsWith("Dim") && t != null && t.getId() == Tag.TAG_STRING && dim.equals(t.getAsString())) {
                pair(tag, k, k.substring(0, k.length() - 3) + "Pos");
            } else if (k.endsWith("World") && t != null && t.getId() == Tag.TAG_STRING && dim.equals(t.getAsString())) {
                pair(tag, k, k.substring(0, k.length() - 5) + "Pos"); // RL-A4: the Base Teleporter core's target
            }
        }
    }

    /** A position saved as three int keys of {@code tag} (RL-5l2: e.g. {@code bindX}, {@code bindY}, {@code bindZ}), when it moved. */
    public void flatPos(CompoundTag tag, String x, String y, String z) {
        if (tag.contains(x, Tag.TAG_ANY_NUMERIC) && tag.contains(y, Tag.TAG_ANY_NUMERIC) && tag.contains(z, Tag.TAG_ANY_NUMERIC)) {
            BlockPos p = new BlockPos(tag.getInt(x), tag.getInt(y), tag.getInt(z));
            if (covers(p)) {
                BlockPos q = apply(p);
                tag.putInt(x, q.getX());
                tag.putInt(y, q.getY());
                tag.putInt(z, q.getZ());
            }
        }
    }

    /** Each position in a list of {@code NbtUtils} compounds ({@code X}, {@code Y}, {@code Z}), when it moved. */
    public void xyzPosList(CompoundTag tag, String list) {
        if (tag.contains(list, Tag.TAG_LIST)) {
            var l = tag.getList(list, Tag.TAG_COMPOUND);
            for (int i = 0; i < l.size(); i++) {
                flatPos(l.getCompound(i), "X", "Y", "Z");
            }
        }
    }
}
