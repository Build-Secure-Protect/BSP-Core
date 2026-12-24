package com.mrgregles.bsp_core.relocation;

import com.mrgregles.bsp_core.BSPCore;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.server.ServerLifecycleHooks;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Where the things went that wireless items name by position (owner, 2026-12-24): Refined Storage's networks (a wireless grid, fluid
 * grid or crafting monitor, {@code NodeX/Y/Z}) and Network Receivers (a Network Card, {@code ReceiverX/Y/Z}), and AE2's Wireless Access
 * Points (a wireless terminal, {@code accessPoint}). Such an item finds a base that moved by itself, wherever it was kept, a chest
 * outside or the pockets of a player who was away. No chest is searched: each move notes here where a thing stood and where it stands,
 * and an item is corrected as it is used.
 *
 * <p>The notes carry a rising number and an item follows them in that order, so several moves and a move put back all come out right.
 * An item linked to a network built later where another once stood must not follow the one that left: when an item's place would lead
 * on by notes that are older than its link, the item is marked with the last number then ({@link #MARK}) and follows later ones only.
 * Kept in {@code data/bsp_core_moved_links.dat}.
 */
public final class MovedLinks extends SavedData {
    static final String DATA_NAME = BSPCore.MODID + "_moved_links";
    /** On an item: the number of the last move that was over when it was linked (only where it matters). */
    static final String MARK = BSPCore.MODID + "_moves";
    private static final String[] KINDS = {"Node", "Receiver"};
    /** AE2's link: a place of its own under this key ({@code dimension} and {@code pos}, a {@code GlobalPos}). */
    static final String POINT = "accessPoint";

    private record Went(GlobalPos from, GlobalPos to, long number) {}

    private final List<Went> moves = new ArrayList<>(); // by rising number

    public static MovedLinks get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(MovedLinks::load, MovedLinks::new, DATA_NAME);
    }

    /** The notes, on the server's own thread only (a client's tooltip asks for an item's place too). */
    @Nullable
    private static MovedLinks here() {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        return server == null || !server.isSameThread() || server.overworld() == null ? null : get(server);
    }

    /** What stood at {@code places} went with {@code shift}. */
    public void note(List<BlockPos> places, Shift shift) {
        if (places.isEmpty()) {
            return;
        }
        // from the clock, so that a number is never used twice, not even when a crash lost the last ones
        long number = Math.max(last() + 1, System.currentTimeMillis());
        for (BlockPos p : places) {
            GlobalPos at = GlobalPos.of(shift.from().dimension(), p.immutable());
            moves.add(new Went(at, shift.apply(at), number));
        }
        setDirty();
    }

    private long last() {
        return moves.isEmpty() ? 0 : moves.get(moves.size() - 1).number();
    }

    private GlobalPos walk(GlobalPos at, long after) {
        long used = after;
        for (Went w : moves) {
            if (w.number() > used && w.from().equals(at)) {
                at = w.to();
                used = w.number(); // one step a move
            }
        }
        return at;
    }

    /** Corrects the place {@code stack} is linked to, when what stood there moved. */
    public static void follow(ItemStack stack) {
        if (stack.getTag() != null) {
            for (String kind : KINDS) {
                follow(stack.getTag(), kind);
            }
            if (stack.getTag().get(POINT) instanceof CompoundTag point) {
                follow(point, POINT);
            }
        }
    }

    /** Whether {@code prefix} (of {@code fooX/Y/Z}) is how these items name their place. */
    static boolean names(String prefix) {
        return prefix.equals(KINDS[0]) || prefix.equals(KINDS[1]);
    }

    /** {@link #follow(ItemStack)} for one kind of link in an item's {@code tag}; true when it was corrected. */
    public static boolean follow(CompoundTag tag, String kind) {
        MovedLinks links = here();
        GlobalPos at = read(tag, kind);
        if (links == null || at == null || links.moves.isEmpty()) {
            return false;
        }
        GlobalPos now = links.walk(at, tag.getLong(MARK));
        if (now.equals(at)) {
            return false;
        }
        if (kind.equals(POINT)) {
            tag.putIntArray("pos", new int[] {now.pos().getX(), now.pos().getY(), now.pos().getZ()});
            tag.putString("dimension", now.dimension().location().toString());
        } else {
            tag.putInt(kind + "X", now.pos().getX());
            tag.putInt(kind + "Y", now.pos().getY());
            tag.putInt(kind + "Z", now.pos().getZ());
            tag.putString("Dimension", now.dimension().location().toString());
        }
        links.settle(tag, now);
        return true;
    }

    /** The place in {@code tag} is right as of now (just linked, or carried by a move): notes that would lead on from it are not its own. */
    public static void settle(CompoundTag tag, String kind) {
        MovedLinks links = here();
        GlobalPos at = read(tag, kind);
        if (links != null && at != null) {
            links.settle(tag, at);
        }
    }

    /** An item just linked by hand. */
    public static void linked(ItemStack stack) {
        if (stack.getTag() != null) {
            stack.getTag().remove(MARK);
            for (String kind : KINDS) {
                settle(stack.getTag(), kind);
            }
            if (stack.getTag().get(POINT) instanceof CompoundTag point) {
                settle(point, POINT);
            }
        }
    }

    private void settle(CompoundTag tag, GlobalPos at) {
        if (!walk(at, tag.getLong(MARK)).equals(at)) {
            tag.putLong(MARK, last());
        }
    }

    @Nullable
    private static GlobalPos read(CompoundTag tag, String kind) {
        if (kind.equals(POINT)) {
            int[] p = tag.getIntArray("pos");
            ResourceLocation world = tag.contains("dimension", Tag.TAG_STRING) ? ResourceLocation.tryParse(tag.getString("dimension")) : null;
            return p.length != 3 || world == null ? null : GlobalPos.of(ResourceKey.create(Registries.DIMENSION, world), new BlockPos(p[0], p[1], p[2]));
        }
        if (!tag.contains(kind + "X", Tag.TAG_INT) || !tag.contains(kind + "Y", Tag.TAG_INT) || !tag.contains(kind + "Z", Tag.TAG_INT)) {
            return null;
        }
        ResourceLocation dim = tag.contains("Dimension", Tag.TAG_STRING) ? ResourceLocation.tryParse(tag.getString("Dimension")) : null;
        return dim == null ? null : GlobalPos.of(ResourceKey.create(Registries.DIMENSION, dim),
                new BlockPos(tag.getInt(kind + "X"), tag.getInt(kind + "Y"), tag.getInt(kind + "Z")));
    }

    static MovedLinks load(CompoundTag tag) {
        MovedLinks l = new MovedLinks();
        for (Tag t : tag.getList("Moves", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            ResourceLocation from = ResourceLocation.tryParse(c.getString("FromDim")), to = ResourceLocation.tryParse(c.getString("ToDim"));
            if (from != null && to != null) {
                l.moves.add(new Went(GlobalPos.of(ResourceKey.create(Registries.DIMENSION, from), BlockPos.of(c.getLong("From"))),
                        GlobalPos.of(ResourceKey.create(Registries.DIMENSION, to), BlockPos.of(c.getLong("To"))), c.getLong("Number")));
            }
        }
        return l;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        for (Went w : moves) {
            CompoundTag c = new CompoundTag();
            c.putString("FromDim", w.from().dimension().location().toString());
            c.putLong("From", w.from().pos().asLong());
            c.putString("ToDim", w.to().dimension().location().toString());
            c.putLong("To", w.to().pos().asLong());
            c.putLong("Number", w.number());
            list.add(c);
        }
        tag.put("Moves", list);
        return tag;
    }
}
