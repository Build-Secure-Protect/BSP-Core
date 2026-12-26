package com.mrgregles.bsp_core.relocation.compat;

import com.mrgregles.bsp_core.relocation.Box;
import com.mrgregles.bsp_core.relocation.Edges;
import com.mrgregles.bsp_core.relocation.Outside;
import com.mrgregles.bsp_core.relocation.RelocationHandler;
import com.mrgregles.bsp_core.relocation.RelocationHandlers;
import com.mrgregles.bsp_core.relocation.Shift;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.util.INBTSerializable;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

/**
 * Mekanism in a relocation (RL-5c), by reflection.
 *
 * <p>Checked against Mekanism 10.4.16 with real moves: multiblocks (Dynamic Tank) re-form at the landing and take their contents
 * back from Mekanism's own cache, keyed by the structure's id that every block carries; universal cables form their network again.
 * Two things needed help:
 * <ul>
 *   <li><b>Bounding blocks</b> (the Digital Miner's, and every other machine bigger than one block) save their machine as an absolute
 *   position ({@code main}): rewritten when it is inside the box, or at the landing they named the old place and the machine's extra
 *   blocks did nothing.</li>
 *   <li><b>A multiblock's contents</b> reach its cache only on its master's tick, and only when they changed; when the move lifts the
 *   structure (which takes it apart, as breaking a block does) a change made since that tick would be lost. {@link #beforeRemove}
 *   saves it to the cache first.</li>
 * </ul>
 *
 * <p>FR-6d, a full rollback: what Mekanism keeps by id outside the blocks. A multiblock's cache (by the id its blocks have, a new one
 * each time it forms), and a packed personal chest's or barrel's contents (by owner, then by the id on the item; Evolved Mekanism's
 * larger ones in a list of their own). A placed personal chest and a QIO drive have their contents with them. An Entangloporter's belong
 * to its frequency.
 */
public final class MekanismHandler implements RelocationHandler {
    private final Class<?> multiblockTile;
    private final Method getMultiblock, getManager, isFormed, handleDirty;
    // RL-A9j
    private final Class<?> bounding;
    private final Method knowsMain, mainPos, getBounds, minPos, maxPos;
    // FR-6d
    private static final String KIND = "Kind", DATA = "Data", ITEMS = "Items", OWNER = "Owner", TIER = "Tier";
    private final java.util.Collection<?> managers;
    private final Method managerName, getCache, createCache, trackCache, saveCache, loadCache;
    private final java.util.List<Personal> personal = new java.util.ArrayList<>();

    /** One mod's list of packed personal chests: per owner ({@code ofOwner}), the inventories by id. */
    private record Personal(String kind, Method ofOwner, java.lang.reflect.Field byId, Method add, @javax.annotation.Nullable Method tier) {
        static Personal of(String kind, String where, @javax.annotation.Nullable String tier) throws ReflectiveOperationException {
            Class<?> list = Class.forName(where + "Data");
            Method of = Class.forName(where + "Manager").getDeclaredMethod("forOwner", java.util.UUID.class);
            Method add = tier == null ? list.getDeclaredMethod("getOrAddInventory", java.util.UUID.class)
                    : list.getDeclaredMethod("getOrAddInventory", java.util.UUID.class, Class.forName(tier));
            of.setAccessible(true);
            add.setAccessible(true);
            return new Personal(kind, of, Reflect.field(list, "inventoriesById"), add, tier == null ? null : Class.forName(where + "ItemInventory").getMethod("getTier"));
        }

        Object list(java.util.UUID owner) {
            return ((java.util.Optional<?>) Reflect.call(ofOwner, null, owner)).orElseThrow();
        }

        @SuppressWarnings("unchecked")
        java.util.Map<java.util.UUID, Object> all(Object list) {
            return (java.util.Map<java.util.UUID, Object>) Reflect.get(byId, list);
        }
    }

    public MekanismHandler() {
        try {
            multiblockTile = Class.forName("mekanism.common.tile.prefab.TileEntityMultiblock");
            getMultiblock = multiblockTile.getMethod("getMultiblock");
            getManager = multiblockTile.getMethod("getManager");
            Class<?> data = Class.forName("mekanism.common.lib.multiblock.MultiblockData");
            isFormed = data.getMethod("isFormed");
            bounding = Class.forName("mekanism.common.tile.TileEntityBoundingBlock");
            knowsMain = bounding.getMethod("hasReceivedCoords");
            mainPos = bounding.getMethod("getMainPos");
            getBounds = data.getMethod("getBounds");
            Class<?> cuboid = Class.forName("mekanism.common.lib.math.voxel.VoxelCuboid");
            minPos = cuboid.getMethod("getMinPos");
            maxPos = cuboid.getMethod("getMaxPos");
            Class<?> manager = Class.forName("mekanism.common.lib.multiblock.MultiblockManager"), cache = Class.forName("mekanism.common.lib.multiblock.MultiblockCache");
            handleDirty = manager.getMethod("handleDirtyMultiblock", data);
            managers = (java.util.Collection<?>) Reflect.get(Reflect.field(manager, "managers"), null);
            managerName = manager.getMethod("getName");
            getCache = manager.getMethod("getCache", java.util.UUID.class);
            createCache = manager.getMethod("createCache");
            trackCache = manager.getMethod("trackCache", java.util.UUID.class, cache);
            saveCache = cache.getMethod("save", CompoundTag.class);
            loadCache = cache.getMethod("load", CompoundTag.class);
            personal.add(Personal.of("personal", "mekanism.common.lib.inventory.personalstorage.PersonalStorage", null));
            if (net.minecraftforge.fml.ModList.get().isLoaded("evolvedmekanism")) {
                personal.add(Personal.of("tiered", "fr.iglee42.evolvedmekanism.inventory.personalstorage.TieredPersonalStorage", "fr.iglee42.evolvedmekanism.tiers.PersonalStorageTier"));
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Mekanism is not the version BSP-Core's relocation knows (10.4)", e);
        }
    }

    @Override
    public String name() {
        return "Mekanism";
    }

    private static Object call(Method m, Object on, Object... args) {
        try {
            return m.invoke(on, args);
        } catch (InvocationTargetException e) {
            throw e.getCause() instanceof RuntimeException r ? r : new IllegalStateException(e.getCause());
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The machine a bounding block belongs to, or null. */
    @javax.annotation.Nullable
    private BlockPos main(@javax.annotation.Nullable BlockEntity be) {
        return bounding.isInstance(be) && (Boolean) call(knowsMain, be) ? (BlockPos) call(mainPos, be) : null;
    }

    /** The multiblock a block is part of while it is formed, or null. */
    @javax.annotation.Nullable
    private Object formed(@javax.annotation.Nullable BlockEntity be) {
        Object m = multiblockTile.isInstance(be) ? call(getMultiblock, be) : null;
        return m != null && (Boolean) call(isFormed, m) ? m : null;
    }

    /** RL-A9j (review A4.4): a machine bigger than one block, or a formed multiblock, cut by the edge refuses. */
    @Override
    public String refusal(ServerLevel level, Box from, Box to) {
        java.util.Set<Object> whole = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        for (BlockEntity be : Edges.going(level, from, BlockEntity.class)) {
            var id = net.minecraftforge.registries.ForgeRegistries.BLOCK_ENTITY_TYPES.getKey(be.getType());
            if (id == null || !(id.getNamespace().startsWith("mekanism") || id.getNamespace().equals("evolvedmekanism"))) {
                continue;
            }
            BlockPos at = be.getBlockPos(), main = main(be);
            if (main != null && !RelocationHandlers.goes(from, main)) {
                return Edges.cut("Mekanism machine", at);
            }
            Object m = formed(be);
            if (m != null && whole.add(m) && !goesWhole(from, m)) {
                return Edges.cut("Mekanism multiblock", at);
            }
            for (BlockPos p : Edges.staying(from, at, true)) {
                BlockEntity other = Edges.at(level, p);
                BlockPos its = main(other);
                if (its != null && RelocationHandlers.goes(from, its)) {
                    return Edges.cut("Mekanism machine", its);
                }
                Object o = formed(other);
                if (o != null && holds(o, at)) {
                    return Edges.cut("Mekanism multiblock", at);
                }
            }
        }
        return null;
    }

    private boolean goesWhole(Box from, Object multiblock) {
        Object b = call(getBounds, multiblock);
        for (BlockPos p : BlockPos.betweenClosed((BlockPos) call(minPos, b), (BlockPos) call(maxPos, b))) {
            if (!RelocationHandlers.goes(from, p)) {
                return false;
            }
        }
        return true;
    }

    private boolean holds(Object multiblock, BlockPos p) {
        Object b = call(getBounds, multiblock);
        return new net.minecraft.world.level.levelgen.structure.BoundingBox(p).intersects(
                net.minecraft.world.level.levelgen.structure.BoundingBox.fromCorners((BlockPos) call(minPos, b), (BlockPos) call(maxPos, b)));
    }

    @Override
    public void beforeRemove(ServerLevel level, BlockPos pos, BlockEntity be) {
        if (multiblockTile.isInstance(be)) {
            Object multiblock = call(getMultiblock, be);
            if (multiblock != null && (Boolean) call(isFormed, multiblock)) {
                call(handleDirty, call(getManager, be), multiblock); // what it holds now goes to its cache before it is taken apart
            }
        }
    }

    @Override
    public void rewrite(ServerLevel level, BlockState state, CompoundTag tag, Shift shift) {
        if (tag.getString("id").startsWith("mekanism") && tag.getBoolean("receivedCoords")) {
            shift.xyzPos(tag, "main"); // a bounding block's machine
        }
    }

    @Override
    public java.util.List<String> outsideMods() {
        return java.util.List.of("mekanism", "mekanismgenerators", "evolvedmekanism");
    }

    @Override
    public CompoundTag outside(ServerLevel level, Box box, java.util.function.Predicate<BlockPos> inside, java.util.List<Tag> data) {
        for (Tag t : data) { // what a multiblock holds now goes to its cache first: it does so by itself only on its next tick
            if (t instanceof CompoundTag c && c.contains("x", Tag.TAG_INT) && c.contains("y", Tag.TAG_INT) && c.contains("z", Tag.TAG_INT)) {
                BlockPos pos = new BlockPos(c.getInt("x"), c.getInt("y"), c.getInt("z"));
                if (box.contains(pos) && inside.test(pos)) {
                    beforeRemove(level, pos, level.getBlockEntity(pos));
                }
            }
        }
        ListTag stores = new ListTag();
        java.util.Set<java.util.UUID> seen = new java.util.HashSet<>();
        data.forEach(t -> Outside.ids(t, id -> {
            for (Object manager : seen.contains(id) ? java.util.List.of() : managers) {
                Object cache = call(getCache, manager, id);
                if (cache != null && seen.add(id)) {
                    CompoundTag kept = new CompoundTag();
                    call(saveCache, cache, kept);
                    CompoundTag s = store(id, (String) call(managerName, manager));
                    s.put(DATA, kept.copy());
                    stores.add(s);
                }
            }
        }));
        data.forEach(t -> packed(t, (owner, id) -> {
            for (Personal p : personal) {
                Object kept = p.all(p.list(owner)).get(id);
                if (kept != null && seen.add(id)) {
                    CompoundTag s = store(id, p.kind);
                    s.putUUID(OWNER, owner);
                    s.put(ITEMS, ((INBTSerializable<?>) kept).serializeNBT().copy());
                    if (p.tier != null) {
                        s.putInt(TIER, ((Enum<?>) call(p.tier, kept)).ordinal());
                    }
                    stores.add(s);
                }
            }
        }));
        if (stores.isEmpty()) {
            return null;
        }
        CompoundTag out = new CompoundTag();
        out.put("Stores", stores);
        return out;
    }

    private static CompoundTag store(java.util.UUID id, String kind) {
        CompoundTag s = new CompoundTag();
        s.putUUID("Id", id);
        s.putString(KIND, kind);
        return s;
    }

    /** The owner and id of every packed personal chest in {@code t}, however deep. */
    private static void packed(Tag t, java.util.function.BiConsumer<java.util.UUID, java.util.UUID> to) {
        if (t instanceof CompoundTag c) {
            if (c.hasUUID("personalStorageId") && c.hasUUID("owner")) {
                to.accept(c.getUUID("owner"), c.getUUID("personalStorageId"));
            }
            c.getAllKeys().forEach(k -> packed(c.get(k), to));
        } else if (t instanceof ListTag l) {
            l.forEach(x -> packed(x, to));
        }
    }

    @Override
    public void outsideBack(ServerLevel level, Box box, java.util.function.Predicate<BlockPos> inside, CompoundTag saved, @javax.annotation.Nullable Shift shift) {
        for (Tag t : saved.getList("Stores", Tag.TAG_COMPOUND)) {
            CompoundTag s = (CompoundTag) t;
            java.util.UUID id = s.getUUID("Id");
            String kind = s.getString(KIND);
            for (Object manager : managers) {
                if (s.contains(DATA, Tag.TAG_COMPOUND) && kind.equals(call(managerName, manager))) { // read as the multiblock forms, once its blocks tick
                    Object cache = call(createCache, manager);
                    call(loadCache, cache, s.getCompound(DATA).copy());
                    call(trackCache, manager, id, cache);
                }
            }
            for (Personal p : personal) {
                if (kind.equals(p.kind) && s.hasUUID(OWNER)) {
                    Object list = p.list(s.getUUID(OWNER));
                    p.all(list).remove(id); // a new one: reading into the one there leaves what is in slots the copy has empty
                    Object now = p.tier == null ? call(p.add, list, id) : call(p.add, list, id, p.add.getParameterTypes()[1].getEnumConstants()[s.getInt(TIER)]);
                    @SuppressWarnings("unchecked")
                    INBTSerializable<ListTag> to = (INBTSerializable<ListTag>) now;
                    to.deserializeNBT(s.getList(ITEMS, Tag.TAG_COMPOUND).copy());
                    ((net.minecraft.world.level.saveddata.SavedData) list).setDirty();
                }
            }
        }
    }

    /** A Quantum Entangloporter with a frequency: what it holds is every other's on that frequency too. */
    @Override
    public boolean shared(CompoundTag tag) {
        return tag.getString("id").equals("mekanism:quantum_entangloporter") && tag.getCompound("componentFrequency").contains("Inventory", Tag.TAG_COMPOUND);
    }
}
