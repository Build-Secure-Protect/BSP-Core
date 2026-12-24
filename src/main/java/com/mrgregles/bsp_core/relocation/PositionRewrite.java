package com.mrgregles.bsp_core.relocation;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.core.BlockPos;

import java.util.Set;

/**
 * Moves the positions saved data names inside a moved box (Completion Plan RL-A3, gaps G3 and G5): three ints {@code X/Y/Z} or
 * {@code fooX/fooY/fooZ} (a compound of only those is {@code NbtUtils.writeBlockPos}), and an int array of three (a {@code GlobalPos}).
 * A world name beside a moved position follows the move to the landing's world. A long is read as a position only beside a world's
 * name with the same prefix ({@code <k>Dim} or {@code <k>World} with {@code <k>Pos}, BSP-Core's links): alone, a game time can look
 * like one. Positions outside the box, or in a part of it that did not move, stay.
 *
 * <p>Used on vanilla block entities and entities as they arrive, and on the lodestone compasses in any container.
 */
public final class PositionRewrite {
    private PositionRewrite() {}

    /** Rewrites every position in {@code tag} (and below it) except under the keys {@code skip}; true when something changed. */
    public static boolean all(Tag tag, Shift shift, Set<String> skip) {
        return walk(tag, shift, skip, shift.from().dimension().location().toString());
    }

    /**
     * Rewrites what the items in {@code tag} keep (an item is a compound with an {@code id} and a {@code Count}): every position in
     * each item's own {@code tag}, by {@link #all}. So a lodestone compass, a Link Card, a Totem Compass or a mod's binding tool in any
     * container keeps pointing at what it pointed at (RL-A4, gap G5).
     */
    public static boolean items(Tag tag, Shift shift) {
        boolean changed = false;
        if (tag instanceof CompoundTag c) {
            if (c.contains("id", Tag.TAG_STRING) && c.contains("Count") && c.get("tag") instanceof CompoundTag itemTag) {
                changed |= all(itemTag, shift, Set.of());
            }
            for (String k : c.getAllKeys()) {
                if (!k.equals("tag") || !c.contains("Count")) {
                    changed |= items(c.get(k), shift);
                }
            }
        } else if (tag instanceof ListTag l) {
            for (Tag t : l) {
                changed |= items(t, shift);
            }
        }
        return changed;
    }

    /** Rewrites only lodestone compasses' targets ({@code LodestonePos}, {@code LodestoneDimension}) anywhere in {@code tag}. */
    public static boolean lodestones(Tag tag, Shift shift) {
        boolean changed = false;
        if (tag instanceof CompoundTag c) {
            if (c.get("LodestonePos") instanceof CompoundTag pos && c.get("LodestoneDimension") instanceof StringTag dim
                    && dim.getAsString().equals(shift.from().dimension().location().toString()) && triple(pos, "X", "Y", "Z", shift)) {
                c.putString("LodestoneDimension", shift.toDimension().location().toString());
                changed = true;
            }
            for (String k : c.getAllKeys()) {
                changed |= lodestones(c.get(k), shift);
            }
        } else if (tag instanceof ListTag l) {
            for (Tag t : l) {
                changed |= lodestones(t, shift);
            }
        }
        return changed;
    }

    private static boolean walk(Tag tag, Shift shift, Set<String> skip, String world) {
        if (tag instanceof ListTag l) {
            boolean changed = false;
            for (Tag t : l) {
                changed |= walk(t, shift, Set.of(), world);
            }
            return changed;
        }
        if (!(tag instanceof CompoundTag c)) {
            return false;
        }
        String fromWorld = shift.from().dimension().location().toString();
        String here = world;
        for (String k : c.getAllKeys()) {
            if (k != null && c.get(k) instanceof StringTag s && s.getAsString().contains(":") && (k.toLowerCase(java.util.Locale.ROOT).contains("dim")
                    || k.toLowerCase(java.util.Locale.ROOT).contains("world"))) {
                here = s.getAsString();
            }
        }
        boolean moved = false;
        // BSP-Core's way: a world's name under "<k>Dim" or "<k>World" and a packed position (a long) under "<k>Pos" (Link Cards, links)
        for (String k : Set.copyOf(c.getAllKeys())) {
            if (k == null || skip.contains(k) || !k.endsWith("Pos") || c.getTagType(k) != Tag.TAG_LONG) {
                continue;
            }
            String p = k.substring(0, k.length() - 3);
            String dimKey = c.contains(p + "Dim", Tag.TAG_STRING) ? p + "Dim" : c.contains(p + "World", Tag.TAG_STRING) ? p + "World" : null;
            if (dimKey == null || !c.getString(dimKey).equals(fromWorld)) {
                continue;
            }
            BlockPos pos = BlockPos.of(c.getLong(k));
            if (shift.covers(pos)) {
                c.putLong(k, shift.apply(pos).asLong());
                c.putString(dimKey, shift.toDimension().location().toString());
                moved = true;
            }
        }
        if (here.equals(fromWorld)) {
            for (String k : Set.copyOf(c.getAllKeys())) {
                if (k == null || skip.contains(k) || k.isEmpty()) {
                    continue;
                }
                char last = k.charAt(k.length() - 1);
                if (last == 'X' || last == 'x') {
                    String p = k.substring(0, k.length() - 1);
                    if (measure(p)) {
                        continue;
                    }
                    if (MovedLinks.names(p) && MovedLinks.follow(c, p)) {
                        moved = true; // a wireless link that was behind: right by the moves noted so far, and it follows this one so too
                        continue;
                    }
                    if (triple(c, k, p + (last == 'X' ? 'Y' : 'y'), p + (last == 'X' ? 'Z' : 'z'), shift)) {
                        moved = true;
                        if (MovedLinks.names(p)) {
                            MovedLinks.settle(c, p);
                        }
                    }
                }
                if (c.get(k) instanceof IntArrayTag a && a.size() == 3) {
                    int[] v = a.getAsIntArray();
                    BlockPos pos = new BlockPos(v[0], v[1], v[2]);
                    if (shift.covers(pos)) {
                        BlockPos to = shift.apply(pos);
                        c.putIntArray(k, new int[]{to.getX(), to.getY(), to.getZ()});
                        moved = true;
                    }
                }
                if (c.get(k) instanceof CompoundTag child && child.size() == 3 && triple(child, "X", "Y", "Z", shift)) {
                    moved = true;
                }
            }
        }
        if (moved && shift.otherWorld()) {
            for (String k : Set.copyOf(c.getAllKeys())) {
                if (c.get(k) instanceof StringTag s && s.getAsString().equals(fromWorld)) {
                    c.putString(k, shift.toDimension().location().toString());
                }
            }
        }
        boolean changed = moved;
        for (String k : Set.copyOf(c.getAllKeys())) {
            if (k.equals(MovedLinks.POINT) && !skip.contains(k) && c.get(k) instanceof CompoundTag point) { // AE2's terminals, as Refined Storage's above
                if (MovedLinks.follow(point, MovedLinks.POINT)) {
                    changed = true;
                } else if (walk(point, shift, Set.of(), here)) {
                    changed = true;
                    MovedLinks.settle(point, MovedLinks.POINT);
                }
                continue;
            }
            if (!skip.contains(k) && (c.get(k) instanceof CompoundTag || c.get(k) instanceof ListTag)) {
                changed |= walk(c.get(k), shift, Set.of(), here);
            }
        }
        return changed;
    }

    /** Whether {@code fooX/Y/Z} by this name measures something and is no place: RFTools' Shape Card keeps its size and offset so. */
    private static boolean measure(String prefix) {
        String p = prefix.toLowerCase(java.util.Locale.ROOT);
        return p.endsWith("dim") || p.endsWith("offset") || p.endsWith("size") || p.endsWith("range") || p.endsWith("scale") || p.endsWith("rotation");
    }

    private static boolean triple(CompoundTag c, String kx, String ky, String kz, Shift shift) {
        if (!(c.get(kx) instanceof NumericTag x && c.get(ky) instanceof NumericTag y && c.get(kz) instanceof NumericTag z)
                || !isInt(c.get(kx)) || !isInt(c.get(ky)) || !isInt(c.get(kz))) {
            return false;
        }
        BlockPos pos = new BlockPos(x.getAsInt(), y.getAsInt(), z.getAsInt());
        if (!shift.covers(pos)) {
            return false;
        }
        BlockPos to = shift.apply(pos);
        c.putInt(kx, to.getX());
        c.putInt(ky, to.getY());
        c.putInt(kz, to.getZ());
        return true;
    }

    private static boolean isInt(Tag t) {
        return t.getId() == Tag.TAG_INT;
    }
}
