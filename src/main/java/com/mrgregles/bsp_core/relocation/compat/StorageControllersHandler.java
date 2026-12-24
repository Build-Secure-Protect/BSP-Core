package com.mrgregles.bsp_core.relocation.compat;

import com.mrgregles.bsp_core.relocation.Box;
import com.mrgregles.bsp_core.relocation.Edges;
import com.mrgregles.bsp_core.relocation.RelocationHandler;
import com.mrgregles.bsp_core.relocation.RelocationHandlers;
import com.mrgregles.bsp_core.relocation.Shift;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Storage controllers in a relocation (RL-5f): Sophisticated Storage and Functional Storage. Both keep the positions of their members
 * (and each member its controller) as absolute positions in their saved data; moved, a controller listed storages at the old place
 * and reached nothing. Positions inside the box are rewritten (read from the real saved data in the RL-5f test):
 * <ul>
 *   <li>Sophisticated Storage: {@code controllerPos} (a long) in every storage, connector, link and I/O block; in the controller the
 *   long lists {@code storagePositions}, {@code connectingBlocks}, {@code nonConnectingBlocks}, {@code linkedBlocks} and the
 *   {@code position} of each entry of {@code storageKeys} and {@code storageMemberKeys}.</li>
 *   <li>Functional Storage: {@code controllerPos} (a long) in every drawer and extension; each value of the controller's
 *   {@code connectedDrawers} compound.</li>
 * </ul>
 * RL-A9j: a controller and members on both sides of the edge refuse the move: those links would name each other across any distance.
 */
public final class StorageControllersHandler implements RelocationHandler {
    private static final String[] LONG_LISTS = {"storagePositions", "connectingBlocks", "nonConnectingBlocks", "linkedBlocks"};
    private static final String[] KEY_LISTS = {"storageKeys", "storageMemberKeys"};

    @Override
    public String name() {
        return "Sophisticated Storage and Functional Storage";
    }

    /** What {@code be}'s method {@code name} gives, or null when it has none. */
    @javax.annotation.Nullable
    private static Object ask(Object on, String name) {
        try {
            Object o = on.getClass().getMethod(name).invoke(on);
            return o instanceof java.util.Optional<?> maybe ? maybe.orElse(null) : o;
        } catch (NoSuchMethodException e) {
            return null;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static boolean ours(@javax.annotation.Nullable BlockEntity be) {
        var id = be == null ? null : net.minecraftforge.registries.ForgeRegistries.BLOCK_ENTITY_TYPES.getKey(be.getType());
        return id != null && (id.getNamespace().equals("sophisticatedstorage") || id.getNamespace().equals("functionalstorage"));
    }

    /** RL-A9j: a storage block whose controller stays (or the other way round) refuses; a link to a place where nothing of theirs stands is none. */
    @Override
    public String refusal(ServerLevel level, Box from, Box to) {
        for (BlockEntity be : Edges.going(level, from, BlockEntity.class)) {
            if (!ours(be)) {
                continue;
            }
            java.util.List<Object> links = new java.util.ArrayList<>();
            links.add(ask(be, "getControllerPos"));
            for (String list : new String[] {"getStoragePositions", "getLinkedBlocks"}) {
                if (ask(be, list) instanceof java.util.Collection<?> c) {
                    links.addAll(c);
                }
            }
            Object drawers = ask(be, "getConnectedDrawers");
            if (drawers != null && ask(drawers, "getConnectedDrawers") instanceof java.util.Collection<?> c) {
                links.addAll(c);
            }
            for (Object l : links) {
                BlockPos p = l instanceof BlockPos b ? b : l instanceof Long packed ? BlockPos.of(packed) : null;
                if (p != null && !RelocationHandlers.goes(from, p) && ours(Edges.at(level, p))) {
                    return Edges.cut("storage network of the " + be.getBlockState().getBlock().getName().getString(), be.getBlockPos());
                }
            }
        }
        return null;
    }

    @Override
    public void rewrite(ServerLevel level, BlockState state, CompoundTag tag, Shift shift) {
        String id = tag.getString("id");
        if (id.startsWith("sophisticatedstorage:")) {
            shift.longPos(tag, "controllerPos");
            for (String key : LONG_LISTS) {
                longList(tag, key, shift);
            }
            for (String key : KEY_LISTS) {
                shift.longPosInList(tag, key, "position");
            }
        } else if (id.startsWith("functionalstorage:")) {
            shift.longPos(tag, "controllerPos");
            if (tag.contains("connectedDrawers", Tag.TAG_COMPOUND)) {
                CompoundTag drawers = tag.getCompound("connectedDrawers");
                for (String k : drawers.getAllKeys()) {
                    shift.longPos(drawers, k);
                }
            }
        }
    }

    /** Every long position in the list at {@code key} that went with the move is written as it is now. */
    private static void longList(CompoundTag tag, String key, Shift shift) {
        if (!tag.contains(key, Tag.TAG_LIST)) {
            return;
        }
        ListTag list = tag.getList(key, Tag.TAG_LONG);
        for (int i = 0; i < list.size(); i++) {
            BlockPos p = BlockPos.of(((LongTag) list.get(i)).getAsLong());
            if (shift.covers(p)) {
                list.set(i, LongTag.valueOf(shift.apply(p).asLong()));
            }
        }
    }
}
