package com.mrgregles.bsp_core.relocation;

import com.mrgregles.bsp_core.BSPCore;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CollectionTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.projectile.EyeOfEnder;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.BlockEventData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.DimensionDataStorage;
import net.minecraft.world.ticks.LevelChunkTicks;
import net.minecraft.world.ticks.ScheduledTick;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The exact-copy audit (Completion Plan RL-A2): everything a box holds, written as one sorted map of entries, so that two records of a
 * base (before and after a move, or before and after a restore) can be compared entry by entry and any difference named.
 *
 * <p>A record holds, for every position of the box (or of its shape):
 * <ul>
 *   <li>the block state;</li>
 *   <li>the block entity's full saved data ({@code saveWithFullMetadata}) as it reads back after a load ({@link #canonical}), without
 *       its own {@code x}, {@code y}, {@code z};</li>
 *   <li>what the block entity hands out without a side: items slot by slot, fluids tank by tank, energy stored and its room;</li>
 *   <li>scheduled block and fluid ticks that can act (their block or fluid stands at their place) with the time each has left, and
 *       block events queued in the world;</li>
 *   <li>points of interest with their free tickets;</li>
 *   <li>every entity standing in the box (hanging ones by the block they hang on), matched by UUID, with its saved data less
 *       {@code UUID}, {@code Pos}, {@code Motion} and {@code FallDistance}, and its place inside the box. Dropped items, experience,
 *       projectiles, falling blocks, primed TNT, area clouds and lightning stay where they are by rule and are left out;</li>
 *   <li>every record of every world's saved data (BSP-Core's ledgers and every mod's, and what mods keep in a level's own
 *       capabilities, which Forge saves there) that names a position in the box, with the keys it stands under and what stands
 *       plainly beside it (a network's id or energy); and those in the capabilities of the box's chunks. Not {@link MovedLinks}, the
 *       list of where wireless links went, which names old places on purpose.</li>
 * </ul>
 *
 * <p><b>Positions.</b> A position inside the box, wherever it is written (three ints {@code X/Y/Z} or {@code fooX/fooY/fooZ}, a
 * {@code BlockPos.asLong}, an int array or list of three, a list of three doubles, a {@code "x,y,z"} or the like (with {@code ", "},
 * a space, {@code ;}, {@code :}, {@code /}, {@code |} or {@code _} between) or a packed position in a string or a key), is written as
 * {@code @(dx,dy,dz)} from the box's lowest corner, and a world name beside it as {@code @dim}. A position outside the box stays as it
 * is. So a base that moved with every link rewritten compares equal, and one that still names the old place does not. Each position is
 * read in the world its data names, or else in the world the data belongs to.
 *
 * <p>Server thread only. Records are for tests and admin checks, not for saving.
 */
public final class ExactCopy {
    private static final Pattern POS_IN_TEXT = Pattern.compile("(-?\\d+)(, ?|[ ;:/|_])(-?\\d+)\\2(-?\\d+)");
    /** RL-A9k: a string or key that is only a packed position ({@code BlockPos.asLong}). */
    private static final Pattern PACKED_IN_TEXT = Pattern.compile("-?\\d{7,19}");
    private static final Field<Map<String, SavedData>> CACHE = new Field<>(DimensionDataStorage.class, "f_78144_");
    private static final Field<Collection<BlockEventData>> BLOCK_EVENTS = new Field<>(ServerLevel.class, "f_8556_");
    /** RL-A9b: the block entities of a chunk the level ticks ({@code LevelChunk.tickersInLevel}), by position. */
    private static final Field<Map<BlockPos, ?>> TICKERS = new Field<>(net.minecraft.world.level.chunk.LevelChunk.class, "f_156362_");

    private ExactCopy() {}

    /** One record of a box: entries by key, sorted. */
    public static final class Snapshot {
        public final Box box;
        public final TreeMap<String, String> entries = new TreeMap<>();

        Snapshot(Box box) {
            this.box = box;
        }

        public int size() {
            return entries.size();
        }

        /**
         * This record less what {@code baseline} (taken before a test built anything) already held: saved-data records equal to one
         * there, and entities that were there (left in the test world by earlier runs).
         */
        public Snapshot minusBaseline(Snapshot baseline) {
            Snapshot s = new Snapshot(box);
            s.entries.putAll(entries);
            java.util.Set<String> old = new java.util.HashSet<>();
            for (Map.Entry<String, String> e : baseline.entries.entrySet()) {
                String k = e.getKey();
                if (k.startsWith("record ") && e.getValue().equals(s.entries.get(k))) {
                    s.entries.remove(k);
                } else if (k.startsWith("entity ") && k.endsWith(" type")) {
                    old.add(k.substring(0, k.length() - " type".length()));
                }
            }
            s.entries.keySet().removeIf(k -> k.startsWith("entity ") && old.contains(k.substring(0, Math.min(k.length(), "entity ".length() + 36))));
            return s;
        }
    }

    /** Records {@code box} in {@code level} as it stands now. */
    public static Snapshot take(ServerLevel level, Box box) {
        return take(level, box, null);
    }

    /** Records the positions of {@code box} that {@code inside} holds (null: all). */
    public static Snapshot take(ServerLevel level, Box box, @Nullable Predicate<BlockPos> inside) {
        Norm n = new Norm(level.getServer(), box, inside);
        Snapshot s = new Snapshot(box);
        Map<String, String> out = s.entries;
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int y = box.min().getY(); y <= box.max().getY(); y++) {
            for (int z = box.min().getZ(); z <= box.max().getZ(); z++) {
                for (int x = box.min().getX(); x <= box.max().getX(); x++) {
                    at.set(x, y, z);
                    if (!n.in(at)) {
                        continue;
                    }
                    BlockState state = level.getBlockState(at);
                    String where = n.rel(x, y, z);
                    if (!RawBlocks.empty(state)) {
                        out.put("block " + where, state.toString());
                    }
                    BlockEntity be = level.getBlockEntity(at);
                    if (be != null) {
                        CompoundTag tag;
                        try {
                            tag = canonical(be.saveWithFullMetadata(), state, at.immutable());
                        } catch (RuntimeException | LinkageError e) { // a block entity that cannot save itself: named, never a crash
                            out.put("be " + where + " cannot save", e.getClass().getSimpleName());
                            continue;
                        }
                        tag.remove("x");
                        tag.remove("y");
                        tag.remove("z");
                        if (tag.getString("id").equals("pneumaticcraft:heat_sink")) {
                            tag.remove("airExchanger"); // the air's temperature where it stands: set anew each tick and as it loads
                        }
                        if (tag.getString("id").startsWith("xycraft_machines:")) {
                            tag.remove("seed"); // a number made from where it stands, for its next product's chance
                        }
                        air(tag);
                        n.flat(tag, "be " + where, level.dimension(), out);
                        caps(n, be, "cap " + where, level.dimension(), out);
                        // RL-A9b: whether the level ticks it (a moved machine whose ticker was never made reads exact otherwise)
                        Map<BlockPos, ?> tickers = TICKERS.get(level.getChunkAt(at));
                        if (tickers != null) {
                            out.put("be " + where + " ticks", String.valueOf(tickers.containsKey(at)));
                        }
                    }
                }
            }
        }
        ticks(n, level, out);
        events(n, level, out);
        pois(n, level, out);
        entities(n, level, out);
        records(n, level.getServer(), out);
        out.keySet().removeIf(k -> k.startsWith("record ") && k.contains("/bsp_server_utilities_chunks ")); // when someone was last in a chunk
        out.keySet().removeIf(k -> k.startsWith("record ") && k.contains("/" + MovedLinks.DATA_NAME + " ")); // a history of moves: it names old places on purpose
        chunkRecords(n, level, out);
        return s;
    }

    /**
     * The data a block entity holds, as it reads back after a load: loaded into a fresh block entity and saved again, so both records
     * compare what a chunk saved and loaded would keep, not how this copy happens to write it (a banner with no patterns writes none,
     * and once loaded writes an empty list; a lectern loads page 0 of an empty book as -1). Raw data when the fresh copy can't be made.
     */
    private static CompoundTag canonical(CompoundTag raw, BlockState state, BlockPos pos) {
        try {
            BlockEntity copy = BlockEntity.loadStatic(pos, state, raw.copy());
            if (copy != null) {
                return copy.saveWithFullMetadata();
            }
        } catch (RuntimeException | LinkageError e) {
            // keep the raw data
        }
        return raw;
    }

    /**
     * How many of nothing a saved empty stack says: a mod that saves its empty slots (Titanium's locked filters) writes the count of the
     * game's one shared empty stack, which any mod may have changed meanwhile. It holds nothing whatever the count says.
     */
    private static void air(net.minecraft.nbt.Tag t) {
        if (t instanceof CompoundTag c) {
            if (c.getString("id").equals("minecraft:air")) {
                c.remove("Count");
            }
            c.getAllKeys().forEach(k -> air(c.get(k)));
        } else if (t instanceof net.minecraft.nbt.ListTag l) {
            l.forEach(ExactCopy::air);
        }
    }

    /** The differences between two records of the same base, one line each: an entry only in one, or set differently. */
    public static List<String> diff(Snapshot expected, Snapshot actual) {
        List<String> lines = new ArrayList<>();
        java.util.TreeSet<String> keys = new java.util.TreeSet<>(expected.entries.keySet());
        keys.addAll(actual.entries.keySet());
        for (String k : keys) {
            String a = expected.entries.get(k);
            String b = actual.entries.get(k);
            if (a == null) {
                lines.add("only after: " + k + " = " + cut(b));
            } else if (b == null) {
                lines.add("only before: " + k + " = " + cut(a));
            } else if (!a.equals(b)) {
                lines.add("changed: " + k + ": " + cut(a) + " -> " + cut(b));
            }
        }
        return lines;
    }

    /**
     * FR-7: {@code expected} with contents that came back under a new id by rule ({@link Restorer#renamed}) named by it. A record's key
     * is made from what is in it, so a record of {@code actual} that says the same under the new id gives the key.
     */
    public static Snapshot renamed(Snapshot expected, Snapshot actual, java.util.Map<java.util.UUID, java.util.UUID> ids) {
        Snapshot out = new Snapshot(expected.box);
        java.util.Set<String> used = new java.util.HashSet<>();
        expected.entries.forEach((k, v) -> {
            String now = v;
            for (var e : ids.entrySet()) {
                now = now.replace(name(e.getKey()), name(e.getValue()));
            }
            String key = k;
            if (!now.equals(v) && k.startsWith("record ")) {
                for (var a : actual.entries.entrySet()) {
                    if (a.getKey().startsWith("record ") && a.getValue().equals(now) && used.add(a.getKey())) {
                        key = a.getKey();
                        break;
                    }
                }
            }
            out.entries.put(key, now);
        });
        return out;
    }

    private static String name(java.util.UUID id) {
        return java.util.Arrays.toString(net.minecraft.core.UUIDUtil.uuidToIntArray(id)).replace(" ", "");
    }

    /** Everything a place that should now be empty still holds (an old place after a move), one line each. */
    public static List<String> leftovers(Snapshot s) {
        List<String> lines = new ArrayList<>();
        for (Map.Entry<String, String> e : s.entries.entrySet()) {
            lines.add(e.getKey() + " = " + cut(e.getValue()));
        }
        return lines;
    }

    /** Up to {@code max} lines of {@code lines} with the count of the rest, for a test's message. */
    public static String summary(List<String> lines, int max) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < lines.size() && i < max; i++) {
            b.append(i == 0 ? "" : "; ").append(lines.get(i));
        }
        if (lines.size() > max) {
            b.append("; and ").append(lines.size() - max).append(" more");
        }
        return b.toString();
    }

    private static String cut(String s) {
        return s.length() <= 240 ? s : s.substring(0, 240) + "...(" + s.length() + ")";
    }

    // what a block entity hands out without a side: a mod may keep contents outside its saved data (by id, in a network)
    private static void caps(Norm n, BlockEntity be, String key, ResourceKey<Level> dim, Map<String, String> out) {
        try {
            be.getCapability(ForgeCapabilities.ITEM_HANDLER, null).ifPresent(h -> {
                out.put(key + " items", String.valueOf(h.getSlots()));
                for (int i = 0; i < h.getSlots(); i++) {
                    var stack = h.getStackInSlot(i);
                    if (!stack.isEmpty()) {
                        n.flat(stack.save(new CompoundTag()), key + " item[" + i + "]", dim, out);
                    }
                }
            });
        } catch (RuntimeException e) {
            out.put(key + " items", "error " + e.getClass().getSimpleName());
        }
        try {
            be.getCapability(ForgeCapabilities.FLUID_HANDLER, null).ifPresent(h -> {
                out.put(key + " tanks", String.valueOf(h.getTanks()));
                for (int i = 0; i < h.getTanks(); i++) {
                    var fluid = h.getFluidInTank(i);
                    out.put(key + " tank[" + i + "]", fluid.isEmpty() ? "empty/" + h.getTankCapacity(i)
                            : ForgeRegistries.FLUIDS.getKey(fluid.getFluid()) + " " + fluid.getAmount() + "/" + h.getTankCapacity(i)
                            + (fluid.hasTag() ? " " + fluid.getTag() : ""));
                }
            });
        } catch (RuntimeException e) {
            out.put(key + " tanks", "error " + e.getClass().getSimpleName());
        }
        try {
            // stored only: a capacity comes from the machine's tier and settings, and some machines (Powah) read 0 until their first
            // tick after any load, chunk loads too
            be.getCapability(ForgeCapabilities.ENERGY, null).ifPresent(h -> out.put(key + " energy", String.valueOf(h.getEnergyStored())));
        } catch (RuntimeException e) {
            out.put(key + " energy", "error " + e.getClass().getSimpleName());
        }
    }

    private static void ticks(Norm n, ServerLevel level, Map<String, String> out) {
        long now = level.getGameTime();
        Box box = n.box;
        for (int cx = box.minChunkX(); cx <= box.maxChunkX(); cx++) {
            for (int cz = box.minChunkZ(); cz <= box.maxChunkZ(); cz++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) {
                    out.put("chunk " + cx + "," + cz, "not loaded");
                    continue;
                }
                if (chunk.getBlockTicks() instanceof LevelChunkTicks<net.minecraft.world.level.block.Block> t) {
                    // only a tick that can act: one whose block stands at its place (a tick of another kind does nothing there)
                    t.getAll().filter(k -> n.in(k.pos()) && level.getBlockState(k.pos()).is(k.type()))
                            .forEach(k -> tick(n, "tick block", k, ForgeRegistries.BLOCKS.getKey(k.type()), now, out));
                }
                if (chunk.getFluidTicks() instanceof LevelChunkTicks<net.minecraft.world.level.material.Fluid> t) {
                    t.getAll().filter(k -> n.in(k.pos()) && level.getFluidState(k.pos()).is(k.type()))
                            .forEach(k -> tick(n, "tick fluid", k, ForgeRegistries.FLUIDS.getKey(k.type()), now, out));
                }
            }
        }
    }

    private static void tick(Norm n, String what, ScheduledTick<?> t, Object type, long now, Map<String, String> out) {
        String key = what + " " + n.rel(t.pos().getX(), t.pos().getY(), t.pos().getZ()) + " " + type;
        String value = "in " + (t.triggerTick() - now) + " " + t.priority();
        String k = key;
        for (int i = 2; out.containsKey(k); i++) {
            k = key + " #" + i;
        }
        out.put(k, value);
    }

    private static void events(Norm n, ServerLevel level, Map<String, String> out) {
        Collection<BlockEventData> queued = BLOCK_EVENTS.get(level);
        if (queued == null) {
            return;
        }
        int i = 0;
        for (BlockEventData e : queued) {
            if (n.in(e.pos()) && !redraw(level, e)) {
                out.put("event " + n.rel(e.pos().getX(), e.pos().getY(), e.pos().getZ()) + " #" + i++,
                        ForgeRegistries.BLOCKS.getKey(e.block()) + " " + e.paramA() + " " + e.paramB());
            }
        }
    }

    /**
     * Zero Core's {@code requestClientRenderUpdate} (Extreme Reactors): event 1 0 to its own block entity, which only tells players' games to
     * draw the block again. A part asks for it as it loads, so one built at a landing has one waiting; nothing on the server reads it.
     */
    private static boolean redraw(ServerLevel level, BlockEventData e) {
        if (e.paramA() != 1 || e.paramB() != 0) {
            return false;
        }
        var be = level.getBlockEntity(e.pos());
        for (Class<?> c = be == null ? null : be.getClass(); c != null; c = c.getSuperclass()) {
            if (c.getName().equals("it.zerono.mods.zerocore.lib.block.AbstractModBlockEntity")) {
                return true;
            }
        }
        return false;
    }

    private static void pois(Norm n, ServerLevel level, Map<String, String> out) {
        Box box = n.box;
        BlockPos centre = new BlockPos((box.min().getX() + box.max().getX()) / 2, (box.min().getY() + box.max().getY()) / 2,
                (box.min().getZ() + box.max().getZ()) / 2);
        int radius = Math.max(box.sizeX(), Math.max(box.sizeY(), box.sizeZ())) / 2 + 2;
        level.getPoiManager().getInSquare(t -> true, centre, radius, PoiManager.Occupancy.ANY).filter(r -> n.in(r.getPos())).forEach(r ->
                out.put("poi " + n.rel(r.getPos().getX(), r.getPos().getY(), r.getPos().getZ()),
                        r.getPoiType().unwrapKey().map(k -> k.location().toString()).orElse("?") + " free " + r.getFreeTickets()));
    }

    /** Entities that stay behind by rule (brief Q47): never part of a base. */
    public static boolean staysByRule(Entity e) {
        return e instanceof ItemEntity || e instanceof ExperienceOrb || e instanceof Projectile || e instanceof FallingBlockEntity
                || e instanceof PrimedTnt || e instanceof AreaEffectCloud || e instanceof LightningBolt || e instanceof EyeOfEnder;
    }

    private static void entities(Norm n, ServerLevel level, Map<String, String> out) {
        Box box = n.box;
        for (Entity e : level.getEntities((Entity) null, box.aabb().inflate(1), x -> !staysByRule(x))) {
            BlockPos at = e instanceof HangingEntity h ? h.getPos() : e.blockPosition();
            if (!n.in(at)) {
                continue;
            }
            String key = "entity " + e.getUUID();
            out.put(key + " type", String.valueOf(ForgeRegistries.ENTITY_TYPES.getKey(e.getType())));
            out.put(key + " at", e instanceof HangingEntity ? n.rel(at.getX(), at.getY(), at.getZ())
                    : String.format(java.util.Locale.ROOT, "@(%.4f,%.4f,%.4f)", e.getX() - box.min().getX(), e.getY() - box.min().getY(),
                    e.getZ() - box.min().getZ()));
            CompoundTag tag = new CompoundTag();
            try {
                e.saveWithoutId(tag);
            } catch (RuntimeException ex) {
                out.put(key + " data", "error " + ex.getClass().getSimpleName());
                continue;
            }
            strip(tag);
            n.flat(tag, key, level.dimension(), out);
        }
    }

    private static void strip(CompoundTag entity) {
        entity.remove("UUID");
        entity.remove("Pos");
        entity.remove("Motion");
        entity.remove("FallDistance");
        entity.remove("Void TotemLastSaveBlockPos"); // Void Totem's note of where it last stood: written anew as it moves
        for (Tag offer : entity.getCompound("Offers").getList("Recipes", Tag.TAG_COMPOUND)) {
            ((CompoundTag) offer).remove("quark:tier"); // Quark's own mark, put on every trade as a villager is loaded
        }
        com.mrgregles.bsp_core.data.PlayerPersistent.dropRootKey(entity, AwayLedger.STAMP); // FR-8: which rollback made it again
        if (entity.contains("Attributes", Tag.TAG_LIST)) { // kept in no order: it changes from one load to the next
            ListTag sorted = new ListTag();
            entity.getList("Attributes", Tag.TAG_COMPOUND).stream()
                    .sorted(java.util.Comparator.comparing(a -> ((CompoundTag) a).getString("Name"))).forEach(sorted::add);
            entity.put("Attributes", sorted);
        }
        ListTag riders = entity.getList("Passengers", Tag.TAG_COMPOUND);
        for (int i = 0; i < riders.size(); i++) {
            strip(riders.getCompound(i));
        }
    }

    // every world's saved data: the records (compounds and lists) that name a position in the box
    /**
     * RL-A9d: what a restore of a move that stopped partway must bring home: the base as it was read ({@code base}), except that a
     * block entity whose copy stood at the landing comes home as it stood there just before the restore ({@code landingThen}: a pipe
     * may have taken from it, or a mod's network kept running while the places waited). Positions are relative, so they match.
     */
    public static Snapshot expectedAfterStoppedRestore(Snapshot base, Snapshot landingThen) {
        Snapshot out = new Snapshot(base.box);
        out.entries.putAll(base.entries);
        java.util.Set<String> placed = new java.util.HashSet<>();
        for (String k : landingThen.entries.keySet()) {
            if (k.startsWith("be @(")) {
                placed.add(k.substring(3, k.indexOf(')') + 1));
            }
        }
        for (String at : placed) {
            out.entries.keySet().removeIf(k -> k.startsWith("be " + at) || k.startsWith("cap " + at));
            landingThen.entries.forEach((k, v) -> {
                if (k.startsWith("be " + at) || k.startsWith("cap " + at)) {
                    out.entries.put(k, v);
                }
            });
        }
        return out;
    }

    /**
     * RL-A9c (review A7.2): the records of {@code box} as the world's saved data stands on disk once saved now, against the same in
     * memory. Every world's data is saved first (only data marked changed is written), then each file read back: a change a handler
     * made without marking its data changed is in memory only and lost at the next restart, and shows here. Empty: all saved.
     */
    public static List<String> unsaved(ServerLevel level, Box box, @Nullable Predicate<BlockPos> inside) {
        MinecraftServer server = level.getServer();
        Norm n = new Norm(server, box, inside);
        Map<String, String> memory = new TreeMap<>();
        records(n, server, memory);
        Map<String, String> disk = new TreeMap<>();
        for (ServerLevel l : server.getAllLevels()) {
            l.getDataStorage().save();
            Map<String, SavedData> cache = CACHE.get(l.getDataStorage());
            if (cache == null) {
                continue;
            }
            java.nio.file.Path dir = net.minecraft.world.level.dimension.DimensionType.getStorageFolder(l.dimension(),
                    server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT)).resolve("data");
            for (String key : new TreeMap<>(cache).keySet()) {
                java.nio.file.Path file = dir.resolve(key + ".dat");
                if (!java.nio.file.Files.exists(file)) {
                    continue;
                }
                CompoundTag tag;
                try {
                    tag = net.minecraft.nbt.NbtIo.readCompressed(file.toFile()).getCompound("data");
                } catch (java.io.IOException | RuntimeException e) {
                    disk.put("record " + l.dimension().location() + "/" + key + " unreadable on disk", e.getClass().getSimpleName());
                    continue;
                }
                String name = "record " + l.dimension().location() + "/" + key;
                List<String> found = new ArrayList<>();
                try {
                    n.records(tag, l.dimension(), found);
                } catch (RuntimeException e) {
                    continue;
                }
                found.replaceAll(ExactCopy::own);
                java.util.Collections.sort(found);
                for (String r : found) {
                    String k = name + " " + Integer.toHexString(r.hashCode());
                    for (int i = 2; disk.containsKey(k); i++) {
                        k = name + " " + Integer.toHexString(r.hashCode()) + "#" + i;
                    }
                    disk.put(k, r);
                }
            }
        }
        List<String> out = new ArrayList<>();
        memory.forEach((k, v) -> {
            if (!v.equals(disk.get(k))) {
                out.add("in memory, not saved: " + k + " = " + v);
            }
        });
        disk.forEach((k, v) -> {
            if (!memory.containsKey(k)) {
                out.add("saved, gone from memory: " + k + " = " + v);
            }
        });
        return out;
    }

    /** Ballistix and XyCraft keep every such block of a world on one list: only this place's count, whatever other places have on it meanwhile. */
    private static String own(String record) {
        if (!record.contains("/ballistix:siloregistry/") && !(record.contains(" under /xycraft_") && record.contains("_volume_cache")) && !record.contains(" under /xycraft_machines:light_field_cache")) {
            return record;
        }
        java.util.List<String> here = new java.util.ArrayList<>();
        java.util.regex.Matcher at = java.util.regex.Pattern.compile("@\\(-?\\d+,-?\\d+,-?\\d+\\)").matcher(record);
        while (at.find()) {
            here.add(at.group());
        }
        java.util.Collections.sort(here);
        return "on it: " + here + record.substring(record.indexOf(" under "));
    }

    private static void records(Norm n, MinecraftServer server, Map<String, String> out) {
        for (ServerLevel l : server.getAllLevels()) {
            Map<String, SavedData> cache = CACHE.get(l.getDataStorage());
            if (cache == null) {
                continue;
            }
            for (Map.Entry<String, SavedData> d : new TreeMap<>(cache).entrySet()) {
                if (d.getValue() == null) {
                    continue;
                }
                CompoundTag tag;
                try {
                    tag = d.getValue().save(new CompoundTag());
                } catch (RuntimeException e) {
                    BSPCore.LOGGER.warn("BSP-Core exact copy: the saved data {} could not be read: {}", d.getKey(), e.toString());
                    continue;
                }
                String name = "record " + l.dimension().location() + "/" + d.getKey();
                List<String> found = new ArrayList<>();
                try {
                    n.records(tag, l.dimension(), found);
                } catch (RuntimeException e) {
                    out.put(name + " unreadable", e.getClass().getSimpleName());
                    continue;
                }
                found.replaceAll(ExactCopy::own);
                java.util.Collections.sort(found);
                for (String r : found) {
                    String k = name + " " + Integer.toHexString(r.hashCode());
                    for (int i = 2; out.containsKey(k); i++) {
                        k = name + " " + Integer.toHexString(r.hashCode()) + "#" + i;
                    }
                    out.put(k, r);
                }
            }
        }
    }

    /** RL-A9k: what mods keep in the capabilities of the box's chunks about positions in the box. */
    private static void chunkRecords(Norm n, ServerLevel level, Map<String, String> out) {
        List<String> found = new ArrayList<>();
        for (int cx = n.box.minChunkX(); cx <= n.box.maxChunkX(); cx++) {
            for (int cz = n.box.minChunkZ(); cz <= n.box.maxChunkZ(); cz++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
                try {
                    CompoundTag caps = chunk == null ? null : chunk.writeCapsToNBT();
                    if (caps != null) {
                        n.records(caps, level.dimension(), found);
                    }
                } catch (RuntimeException e) {
                    found.add("unreadable " + e.getClass().getSimpleName());
                }
            }
        }
        found.replaceAll(ExactCopy::own);
        java.util.Collections.sort(found);
        for (String r : found) {
            String name = "record chunk capability " + Integer.toHexString(r.hashCode()), k = name;
            for (int i = 2; out.containsKey(k); i++) {
                k = name + "#" + i;
            }
            out.put(k, r);
        }
    }

    /** Writes tags as entries, with the box's positions made relative (class javadoc). */
    static final class Norm {
        final Box box;
        @Nullable
        final Predicate<BlockPos> inside;
        final java.util.Set<String> worlds = new java.util.HashSet<>();
        final String boxWorld;

        Norm(MinecraftServer server, Box box, @Nullable Predicate<BlockPos> inside) {
            this.box = box;
            this.inside = inside;
            this.boxWorld = box.dimension().location().toString();
            for (ResourceKey<Level> k : server.levelKeys()) {
                worlds.add(k.location().toString());
            }
        }

        boolean in(BlockPos p) {
            return box.contains(p) && (inside == null || inside.test(p));
        }

        String rel(int x, int y, int z) {
            return "@(" + (x - box.min().getX()) + "," + (y - box.min().getY()) + "," + (z - box.min().getZ()) + ")";
        }

        @Nullable
        String pos(int x, int y, int z, String world) {
            return world.equals(boxWorld) && in(new BlockPos(x, y, z)) ? rel(x, y, z) : null;
        }

        @Nullable
        String pos(long packed, String world) {
            return pos(BlockPos.getX(packed), BlockPos.getY(packed), BlockPos.getZ(packed), world);
        }

        /** The world a compound names (a string child that is a world's id), else the one it sits in. */
        String world(CompoundTag c, String outer) {
            for (String k : c.getAllKeys()) {
                if (c.get(k) instanceof StringTag s && worlds.contains(s.getAsString())) {
                    return s.getAsString();
                }
            }
            return outer;
        }

        String text(String s, String world) {
            if (s == null) {
                return "null";
            }
            if (PACKED_IN_TEXT.matcher(s).matches()) {
                try {
                    String r = pos(Long.parseLong(s), world);
                    if (r != null) {
                        return r;
                    }
                } catch (NumberFormatException e) {
                    // more digits than a long holds
                }
            }
            Matcher m = POS_IN_TEXT.matcher(s);
            StringBuilder b = new StringBuilder();
            boolean any = false;
            while (m.find()) {
                String r;
                try {
                    r = pos(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(3)), Integer.parseInt(m.group(4)), world);
                } catch (NumberFormatException e) {
                    r = null;
                }
                m.appendReplacement(b, Matcher.quoteReplacement(r == null ? m.group() : r));
                any |= r != null;
            }
            if (!any) {
                return s;
            }
            m.appendTail(b);
            return b.toString();
        }

        /** The three int keys {@code pX, pY, pZ} (any prefix, either case) that make one position, by their prefix and case letter. */
        List<String[]> triples(CompoundTag c) {
            List<String[]> list = new ArrayList<>();
            for (String k : c.getAllKeys()) {
                if (k == null) { // some mods' data has a null key
                    continue;
                }
                char last = k.isEmpty() ? 0 : k.charAt(k.length() - 1);
                if (last != 'X' && last != 'x') {
                    continue;
                }
                String p = k.substring(0, k.length() - 1);
                String ky = p + (last == 'X' ? 'Y' : 'y');
                String kz = p + (last == 'X' ? 'Z' : 'z');
                if (c.get(k) instanceof NumericTag && c.get(ky) instanceof NumericTag && c.get(kz) instanceof NumericTag
                        && isInt(c.get(k)) && isInt(c.get(ky)) && isInt(c.get(kz))) {
                    list.add(new String[]{k, ky, kz, p + (last == 'X' ? "XYZ" : "xyz")});
                }
            }
            return list;
        }

        private static boolean isInt(Tag t) {
            return t.getId() == Tag.TAG_INT || t.getId() == Tag.TAG_SHORT;
        }

        @Nullable
        String single(Tag t, String world) {
            if (t instanceof LongTag l) {
                return pos(l.getAsLong(), world);
            }
            if (t instanceof IntArrayTag a && a.size() == 3) {
                int[] v = a.getAsIntArray();
                return pos(v[0], v[1], v[2], world);
            }
            if (t instanceof ListTag l && l.size() == 3 && l.getElementType() == Tag.TAG_INT) {
                return pos(l.getInt(0), l.getInt(1), l.getInt(2), world);
            }
            if (t instanceof ListTag l && l.size() == 3 && l.getElementType() == Tag.TAG_DOUBLE) {
                double x = l.getDouble(0), y = l.getDouble(1), z = l.getDouble(2);
                return !world.equals(boxWorld) || !in(BlockPos.containing(x, y, z)) ? null : String.format(java.util.Locale.ROOT, "@(%.3f,%.3f,%.3f)",
                        x - box.min().getX(), y - box.min().getY(), z - box.min().getZ());
            }
            return null;
        }

        /** Whether {@code c} is only a position in the box ({@code NbtUtils.writeBlockPos}: three ints, maybe with its world). */
        boolean isPosIn(CompoundTag c, String outer) {
            if (c.size() > 4) {
                return false;
            }
            String world = world(c, outer);
            for (String[] t : triples(c)) {
                if (pos(((NumericTag) c.get(t[0])).getAsInt(), ((NumericTag) c.get(t[1])).getAsInt(), ((NumericTag) c.get(t[2])).getAsInt(), world) != null) {
                    return true;
                }
            }
            return false;
        }

        /** Whether a compound holds a box position itself (not deeper than a child that is only a position). */
        boolean holdsPos(CompoundTag c, String outer) {
            String world = world(c, outer);
            for (String[] t : triples(c)) {
                if (pos(((NumericTag) c.get(t[0])).getAsInt(), ((NumericTag) c.get(t[1])).getAsInt(), ((NumericTag) c.get(t[2])).getAsInt(), world) != null) {
                    return true;
                }
            }
            for (String k : c.getAllKeys()) {
                Tag t = c.get(k);
                if (!text(k, world).equals(k) || single(t, world) != null || (t instanceof CompoundTag cc && isPosIn(cc, world)) || (t instanceof StringTag s && !text(s.getAsString(), world).equals(s.getAsString()))
                        || (t instanceof LongArrayTag la && longs(la.getAsLongArray(), world) != null)
                        || (t instanceof ListTag lt && holdsPos(lt, world))) {
                    return true;
                }
            }
            return false;
        }

        /** Whether a list of numbers or strings (not compounds) holds a box position. */
        boolean holdsPos(ListTag l, String world) {
            for (Tag t : l) {
                if (single(t, world) != null || (t instanceof StringTag s && !text(s.getAsString(), world).equals(s.getAsString()))) {
                    return true;
                }
            }
            return false;
        }

        @Nullable
        String longs(long[] v, String world) {
            boolean any = false;
            StringBuilder b = new StringBuilder("[L;");
            for (int i = 0; i < v.length; i++) {
                String r = pos(v[i], world);
                any |= r != null;
                b.append(i == 0 ? "" : ",").append(r == null ? String.valueOf(v[i]) : r);
            }
            return any ? b.append(']').toString() : null;
        }

        void flat(Tag t, String path, ResourceKey<Level> world, Map<String, String> out) {
            flat(t, path, world.location().toString(), out);
        }

        void flat(Tag t, String path, String world, Map<String, String> out) {
            if (t instanceof CompoundTag c) {
                String w = world(c, world);
                java.util.Set<String> done = new java.util.HashSet<>();
                boolean relative = false;
                for (String[] tr : triples(c)) {
                    String r = pos(((NumericTag) c.get(tr[0])).getAsInt(), ((NumericTag) c.get(tr[1])).getAsInt(), ((NumericTag) c.get(tr[2])).getAsInt(), w);
                    if (r != null) {
                        out.put(path + "." + tr[3], r);
                        done.add(tr[0]);
                        done.add(tr[1]);
                        done.add(tr[2]);
                        relative = true;
                    }
                }
                for (String k : c.getAllKeys()) {
                    if (single(c.get(k), w) != null || (c.get(k) instanceof CompoundTag cc && isPosIn(cc, w))) {
                        relative = true;
                    }
                }
                if (c.isEmpty()) {
                    out.put(path, "{}");
                }
                BlockPos anchor = relative ? anchor(c, w) : null;
                for (String k : c.getAllKeys()) {
                    if (done.contains(k)) {
                        continue;
                    }
                    Tag v = c.get(k);
                    String sub = path + "." + text(k, w);
                    String chunks = anchor == null || k == null || !k.toLowerCase(java.util.Locale.ROOT).contains("chunk") ? null : chunks(v, anchor);
                    if (chunks != null) {
                        out.put(sub, chunks);
                    } else if (relative && v instanceof StringTag s && s.getAsString().equals(boxWorld)) {
                        out.put(sub, "@dim");
                    } else {
                        flat(v, sub, w, out);
                    }
                }
            } else if (t instanceof ListTag l && !l.isEmpty() && (l.getElementType() == Tag.TAG_COMPOUND || l.getElementType() == Tag.TAG_LIST)) {
                for (int i = 0; i < l.size(); i++) {
                    flat(l.get(i), path + "[" + i + "]", world, out);
                }
            } else if (t instanceof CollectionTag<?> l && !(t instanceof LongArrayTag)) {
                StringBuilder b = new StringBuilder("[");
                for (int i = 0; i < l.size(); i++) {
                    Tag e = (Tag) l.get(i);
                    String r = single(e, world);
                    b.append(i == 0 ? "" : ",").append(r != null ? r : e instanceof StringTag s ? s.toString().replace(s.getAsString(), text(s.getAsString(), world)) : e.toString());
                }
                String r = single(t, world);
                out.put(path, r != null ? r : b.append(']').toString());
            } else if (t instanceof LongArrayTag la) {
                String r = longs(la.getAsLongArray(), world);
                out.put(path, r != null ? r : la.toString());
            } else {
                String r = single(t, world);
                if (r != null) {
                    out.put(path, r);
                } else if (t instanceof StringTag s) {
                    out.put(path, StringTag.quoteAndEscape(text(s.getAsString(), world)));
                } else {
                    out.put(path, t.toString());
                }
            }
        }

        /** The first box position a compound names itself (its anchor), or null. */
        @Nullable
        BlockPos anchor(CompoundTag c, String world) {
            for (String[] t : triples(c)) {
                BlockPos p = new BlockPos(((NumericTag) c.get(t[0])).getAsInt(), ((NumericTag) c.get(t[1])).getAsInt(), ((NumericTag) c.get(t[2])).getAsInt());
                if (pos(p.getX(), p.getY(), p.getZ(), world) != null) {
                    return p;
                }
            }
            for (String k : c.getAllKeys()) {
                Tag t = c.get(k);
                if (t instanceof LongTag l && pos(l.getAsLong(), world) != null) {
                    return BlockPos.of(l.getAsLong());
                }
                if (t instanceof IntArrayTag a && a.size() == 3 && single(a, world) != null) {
                    int[] v = a.getAsIntArray();
                    return new BlockPos(v[0], v[1], v[2]);
                }
                if (t instanceof CompoundTag cc && isPosIn(cc, world)) {
                    return anchor(cc, world);
                }
            }
            return null;
        }

        /**
         * Chunk positions ({@code ChunkPos.toLong}) under a key naming chunks, beside a box position: written relative to that position's
         * chunk, so a totem's or a projector's chunk set that moved with it (by its own chunk delta) compares equal.
         */
        @Nullable
        String chunks(Tag t, BlockPos anchor) {
            long[] v;
            if (t instanceof LongArrayTag la) {
                v = la.getAsLongArray();
            } else if (t instanceof ListTag l && l.getElementType() == Tag.TAG_LONG) {
                v = new long[l.size()];
                for (int i = 0; i < v.length; i++) {
                    v[i] = ((LongTag) l.get(i)).getAsLong();
                }
            } else {
                return null;
            }
            int ax = anchor.getX() >> 4, az = anchor.getZ() >> 4;
            java.util.List<String> cells = new java.util.ArrayList<>();
            for (long c : v) {
                cells.add("@c(" + (net.minecraft.world.level.ChunkPos.getX(c) - ax) + "," + (net.minecraft.world.level.ChunkPos.getZ(c) - az) + ")");
            }
            java.util.Collections.sort(cells);
            return cells.toString();
        }

        /** Each compound or list in {@code t} that holds a box position, written whole (relative) as one string. */
        void records(Tag t, ResourceKey<Level> world, List<String> into) {
            records(t, world.location().toString(), into, "", "");
        }

        /** What stands plainly (numbers, short strings) in {@code c}: a record's surroundings, or nothing for the data's own root. */
        private String plain(CompoundTag c, String path, String world) {
            if (path.isEmpty()) {
                return "";
            }
            TreeMap<String, String> m = new TreeMap<>();
            for (String k : c.getAllKeys()) {
                // not a chunk by its number, a clock time, or how long a list is: a move or a moment changes those
                if (k != null && !k.equalsIgnoreCase("chunk") && !k.endsWith("Ms") && !k.equals("size")
                        && (c.get(k) instanceof NumericTag || c.get(k) instanceof StringTag s && s.getAsString().length() <= 64)) {
                    flat(c.get(k), text(k, world), world, m);
                }
            }
            return m.isEmpty() ? "" : " beside " + m;
        }

        void records(Tag t, String world, List<String> into, String path, String beside) {
            if (t instanceof CompoundTag c) {
                if (path.startsWith("/ForgeForced") && c.getString("Mod").equals("nuclearscience")) {
                    return; // its loader's tickets name places it does not stand on, maybe in the box of something else (a GameTest asks for them itself)
                }
                String w = world(c, world);
                if (holdsPos(c, w)) {
                    into.add(whole(c, w) + under(path) + beside);
                    return;
                }
                String near = plain(c, path, w);
                if (near.isEmpty() && beside.contains("{Mod=")) {
                    near = beside; // a chunk ticket: its mod stands one level up
                }
                for (String k : c.getAllKeys()) {
                    if (k.equals("temporaryradiationsources") || k.equals("fadingradiationsources")) {
                        continue; // Voltaic: they run out by the tick, so two copies never agree (a GameTest asks for them itself)
                    }
                    records(c.get(k), w, into, path + "/" + (k.matches("\\d+") ? "#" : text(k, w)), near); // "#": a list written out by number, in no order
                }
            } else if (t instanceof ListTag l) {
                if (l.getElementType() != Tag.TAG_COMPOUND && l.getElementType() != Tag.TAG_LIST) {
                    if (holdsPos(l, world) || single(l, world) != null) {
                        into.add(whole(l, world) + under(path) + beside);
                    }
                    return;
                }
                for (Tag e : l) {
                    records(e, world, into, path + "[]", beside);
                }
            } else if (t instanceof LongArrayTag la && longs(la.getAsLongArray(), world) != null) {
                into.add(longs(la.getAsLongArray(), world) + under(path) + beside);
            }
        }

        private static String under(String path) {
            return path.isEmpty() ? "" : " under " + path;
        }

        private String whole(Tag t, String world) {
            TreeMap<String, String> m = new TreeMap<>();
            flat(t, "", world, m);
            if (m.containsKey(".size")) { // a set written out by number (Ballistix's silos): in no order of its own
                TreeMap<String, String> set = new TreeMap<>();
                m.entrySet().stream().map(e -> Map.entry(e.getKey().replaceAll("\\d+(?=\\.|$)", ""), e.getValue()))
                        .sorted(Map.Entry.<String, String>comparingByKey().thenComparing(Map.Entry.comparingByValue()))
                        .forEach(e -> {
                            String k = e.getKey();
                            for (int i = 2; set.containsKey(k); i++) {
                                k = e.getKey() + "#" + i;
                            }
                            set.put(k, e.getValue());
                        });
                m = set;
            }
            StringBuilder b = new StringBuilder();
            // positions first, so a cut line still says where the record is (the sweep names blocks by it)
            List<Map.Entry<String, String>> entries = new ArrayList<>(m.entrySet());
            entries.sort(java.util.Comparator.comparing((Map.Entry<String, String> e) -> !e.getValue().startsWith("@(")));
            for (Map.Entry<String, String> e : entries) {
                b.append(b.length() == 0 ? "" : " ").append(e.getKey()).append('=').append(e.getValue());
            }
            return b.toString();
        }
    }

    /** A private field read by its SRG name (also found in dev, where Forge maps it). Null when it can't be read. */
    private static final class Field<T> {
        private final java.lang.reflect.Field field;

        Field(Class<?> owner, String srg) {
            java.lang.reflect.Field f;
            try {
                f = ObfuscationReflectionHelper.findField(owner, srg);
            } catch (RuntimeException e) {
                BSPCore.LOGGER.warn("BSP-Core exact copy: {} {} not found: {}", owner.getSimpleName(), srg, e.toString());
                f = null;
            }
            this.field = f;
        }

        @SuppressWarnings("unchecked")
        @Nullable
        T get(Object o) {
            try {
                return field == null ? null : (T) field.get(o);
            } catch (IllegalAccessException e) {
                return null;
            }
        }
    }
}
