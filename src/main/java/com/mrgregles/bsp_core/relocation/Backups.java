package com.mrgregles.bsp_core.relocation;

import com.mrgregles.bsp_core.BSPConfig;
import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.admin.Admins;
import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.ticks.TickPriority;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.stream.Stream;
import java.util.zip.Deflater;
import java.util.zip.GZIPOutputStream;

/**
 * The backups of moves (vault note "Base Relocation - Brief", task RL-2). Each move has a folder
 * {@code <world>/bsp_core/relocations/<id>/} holding:
 * <ul>
 *   <li>{@code origin.nbt.gz}: the box as it stood before the move (blocks, block entity data, scheduled ticks);</li>
 *   <li>{@code landing.nbt.gz}: the landing as it stood before the move;</li>
 *   <li>{@code journal.json}: how far the move got ({@link RelocationJournal}).</li>
 * </ul>
 * Both files are written in the tick that reads the box, before anything in the world changes. Finished folders are deleted
 * after {@code relocation.keepDays}; a folder whose move did not finish is kept until an admin restores or forgets it, and at
 * start-up both its places are frozen and admins are told when they join.
 */
@Mod.EventBusSubscriber(modid = BSPCore.MODID)
public final class Backups {
    public static final String ORIGIN = "origin.nbt.gz";
    public static final String LANDING = "landing.nbt.gz";
    /** The entities the move carried, as they stood before it (RL-16 S11): a restore after a crash makes the missing ones again. */
    public static final String ENTITIES = "entities.nbt.gz";
    public static final String JOURNAL = "journal.json";
    /** FR-3: the mobs and things that go with the base, as they were in the tick its blocks were read ({@link #ENTITIES}: as they left). */
    public static final String MOBS = "mobs.nbt.gz";
    /** Both places as they stood when a full rollback began (FR-2, FR-3): what undoes it. */
    public static final String UNDO_ORIGIN = "undo-origin.nbt.gz", UNDO_LANDING = "undo-landing.nbt.gz", UNDO_ENTITIES = "undo-entities.nbt.gz";
    /** FR-4: both places as they stood when the undo of a rollback began, so nothing it replaces is lost. */
    public static final String REDO_ORIGIN = "redo-origin.nbt.gz", REDO_LANDING = "redo-landing.nbt.gz", REDO_ENTITIES = "redo-entities.nbt.gz";
    /** FR-6: what mods keep of the two places outside their blocks ({@link Outside}), with each pair of copies. */
    public static final String OUTSIDE = "outside.nbt.gz", UNDO_OUTSIDE = "undo-outside.nbt.gz", REDO_OUTSIDE = "redo-outside.nbt.gz";
    private static final DateTimeFormatter ID = DateTimeFormatter.ofPattern("yyMMdd-HHmmss");

    private Backups() {}

    public static Path root(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve(BSPCore.MODID).resolve("relocations");
    }

    public static Path dir(MinecraftServer server, String id) {
        return root(server).resolve(id);
    }

    /** A new id from the date and time ({@code 261217-161500}), with {@code -2}, {@code -3}... when one is taken. */
    static String newId(MinecraftServer server, Predicate<String> taken) {
        String base = LocalDateTime.now().format(ID);
        String id = base;
        for (int n = 2; taken.test(id) || Files.exists(dir(server, id)); n++) {
            id = base + "-" + n;
        }
        return id;
    }

    /** Whether {@code id} could name a backup folder (commands take ids typed by people). */
    static boolean validId(String id) {
        return id.matches("[0-9A-Za-z_-]{1,40}");
    }

    // ---- the box files ----

    /** The capture as NBT: a palette and one palette number per position, then block entities and scheduled ticks by position number. */
    static CompoundTag encode(Capture c) {
        CompoundTag root = new CompoundTag();
        root.putInt("Version", 1);
        root.putInt("DataVersion", SharedConstants.getCurrentVersion().getDataVersion().getVersion());
        root.putString("Dimension", c.box.dimension().location().toString());
        root.putIntArray("Min", RelocationJournal.xyz(c.box.min()));
        root.putIntArray("Max", RelocationJournal.xyz(c.box.max()));
        root.putLong("GameTime", c.gameTime);
        Reference2IntOpenHashMap<BlockState> numbers = new Reference2IntOpenHashMap<>();
        ListTag palette = new ListTag();
        BlockState air = Blocks.AIR.defaultBlockState();
        numbers.put(air, 0);
        palette.add(NbtUtils.writeBlockState(air));
        int[] blocks = new int[c.states.length];
        for (int i = 0; i < blocks.length; i++) {
            BlockState s = c.states[i];
            if (s == null) {
                continue;
            }
            int n = numbers.getOrDefault(s, -1);
            if (n < 0) {
                n = palette.size();
                numbers.put(s, n);
                palette.add(NbtUtils.writeBlockState(s));
            }
            blocks[i] = n;
        }
        root.put("Palette", palette);
        root.put("Blocks", new IntArrayTag(blocks));
        ListTag bes = new ListTag();
        for (var e : c.blockEntities.int2ObjectEntrySet()) {
            CompoundTag t = new CompoundTag();
            t.putInt("I", e.getIntKey());
            t.put("Data", e.getValue());
            bes.add(t);
        }
        root.put("BlockEntities", bes);
        root.put("BlockTicks", ticks(c, c.blockTicks, b -> ForgeRegistries.BLOCKS.getKey(b)));
        root.put("FluidTicks", ticks(c, c.fluidTicks, f -> ForgeRegistries.FLUIDS.getKey(f)));
        return root;
    }

    private static <T> ListTag ticks(Capture c, List<Capture.Tick<T>> list, java.util.function.Function<T, ResourceLocation> key) {
        ListTag out = new ListTag();
        for (Capture.Tick<T> t : list) {
            CompoundTag tag = new CompoundTag();
            tag.putInt("I", c.box.index(t.pos().getX(), t.pos().getY(), t.pos().getZ()));
            tag.putString("Id", String.valueOf(key.apply(t.type())));
            tag.putLong("Left", t.left());
            tag.putInt("Priority", t.priority().getValue());
            tag.putLong("Sub", t.subTickOrder());
            out.add(tag);
        }
        return out;
    }

    /** Reads what {@link #encode} wrote, for {@code box} (which must have the file's size). */
    static Capture decode(CompoundTag root, Box box) throws IOException {
        int[] min = root.getIntArray("Min");
        int[] max = root.getIntArray("Max");
        if (min.length != 3 || max.length != 3 || max[0] - min[0] + 1 != box.sizeX() || max[1] - min[1] + 1 != box.sizeY()
                || max[2] - min[2] + 1 != box.sizeZ()) {
            throw new IOException("the backup's box does not match " + box);
        }
        int version = root.getInt("DataVersion");
        if (version != SharedConstants.getCurrentVersion().getDataVersion().getVersion()) {
            BSPCore.LOGGER.warn("BSP-Core relocation: a backup of {} was written by another Minecraft version ({}); reading it as it is", box, version);
        }
        Capture c = new Capture(box, root.getLong("GameTime"));
        ListTag paletteTag = root.getList("Palette", Tag.TAG_COMPOUND);
        BlockState[] palette = new BlockState[paletteTag.size()];
        for (int k = 0; k < palette.length; k++) {
            palette[k] = NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), paletteTag.getCompound(k));
        }
        int[] blocks = root.getIntArray("Blocks");
        if (blocks.length != c.states.length) {
            throw new IOException("the backup of " + box + " holds " + blocks.length + " positions, not " + c.states.length);
        }
        for (int i = 0; i < blocks.length; i++) {
            int n = blocks[i];
            if (n < 0 || n >= palette.length) {
                throw new IOException("bad block number " + n + " in the backup of " + box);
            }
            if (n != 0 && !RawBlocks.empty(palette[n])) {
                c.states[i] = palette[n];
                c.nonAir += palette[n].isAir() ? 0 : 1;
            }
        }
        ListTag bes = root.getList("BlockEntities", Tag.TAG_COMPOUND);
        for (int k = 0; k < bes.size(); k++) {
            CompoundTag t = bes.getCompound(k);
            c.blockEntities.put(t.getInt("I"), t.getCompound("Data"));
        }
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        ListTag bt = root.getList("BlockTicks", Tag.TAG_COMPOUND);
        for (int k = 0; k < bt.size(); k++) {
            CompoundTag t = bt.getCompound(k);
            Block b = ForgeRegistries.BLOCKS.getValue(new ResourceLocation(t.getString("Id")));
            if (b != null && b != Blocks.AIR) {
                c.blockTicks.add(new Capture.Tick<>(b, box.pos(t.getInt("I"), at).immutable(), t.getLong("Left"),
                        TickPriority.byValue(t.getInt("Priority")), t.getLong("Sub")));
            }
        }
        ListTag ft = root.getList("FluidTicks", Tag.TAG_COMPOUND);
        for (int k = 0; k < ft.size(); k++) {
            CompoundTag t = ft.getCompound(k);
            Fluid f = ForgeRegistries.FLUIDS.getValue(new ResourceLocation(t.getString("Id")));
            if (f != null) {
                c.fluidTicks.add(new Capture.Tick<>(f, box.pos(t.getInt("I"), at).immutable(), t.getLong("Left"),
                        TickPriority.byValue(t.getInt("Priority")), t.getLong("Sub")));
            }
        }
        return c;
    }

    /**
     * Writes {@code tag} gzipped at the fastest setting (it is written on the server thread), through a temporary file, forces it to
     * the disk and reads it back: an {@link IOException} when the file does not hold what was written (FR-1). {@code spoil}: a test
     * hook that gets the file between the two.
     */
    static long writeNbt(Path file, CompoundTag tag, @Nullable java.util.function.Consumer<Path> spoil) throws IOException {
        java.util.zip.CRC32 sum = new java.util.zip.CRC32();
        Files.createDirectories(file.getParent());
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        try (OutputStream raw = Files.newOutputStream(tmp);
             DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new GZIPOutputStream(raw, 1 << 16) {
                 {
                     def.setLevel(Deflater.BEST_SPEED);
                 }
             }, 1 << 16))) {
            // compared as bytes, not as tags: a tag holding "not a number" never equals its own copy
            DataOutputStream summed = new DataOutputStream(new java.util.zip.CheckedOutputStream(out, sum));
            NbtIo.write(tag, summed);
            summed.flush();
        }
        force(tmp);
        try {
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
        }
        if (spoil != null) {
            spoil.accept(file);
        }
        if (sumOf(file) != sum.getValue()) {
            throw new IOException("the backup file " + file.getFileName() + " does not read back as it was written");
        }
        return Files.size(file);
    }

    /** The checksum of what a gzipped file holds; an {@link IOException} when it is damaged or cut short. */
    private static long sumOf(Path file) throws IOException {
        java.util.zip.CRC32 sum = new java.util.zip.CRC32();
        byte[] buf = new byte[1 << 16];
        try (InputStream in = new java.util.zip.GZIPInputStream(Files.newInputStream(file), 1 << 16)) {
            for (int n = in.read(buf); n >= 0; n = in.read(buf)) {
                sum.update(buf, 0, n);
            }
        }
        return sum.getValue();
    }

    /** Has the system put a file on the disk now, so a power cut cannot lose it. */
    static void force(Path file) throws IOException {
        try (java.nio.channels.FileChannel c = java.nio.channels.FileChannel.open(file, java.nio.file.StandardOpenOption.WRITE)) {
            c.force(true);
        }
    }

    static CompoundTag readNbt(Path file) throws IOException {
        try (InputStream in = new BufferedInputStream(Files.newInputStream(file))) {
            return NbtIo.readCompressed(in);
        }
    }

    /** The backup {@code name} ({@link #ORIGIN} or {@link #LANDING}) of {@code id}, read back for {@code box}. */
    public static Capture readBox(MinecraftServer server, String id, String name, Box box) throws IOException {
        return decode(readNbt(dir(server, id).resolve(name)), box);
    }

    /** The most common blocks of a capture, most first. */
    static Map<String, Integer> topBlocks(Capture c, int limit) {
        Reference2IntOpenHashMap<Block> counts = new Reference2IntOpenHashMap<>();
        for (BlockState s : c.states) {
            if (s != null && !s.isAir()) { // light nodes go with a base, but are not its blocks
                counts.addTo(s.getBlock(), 1);
            }
        }
        Map<String, Integer> out = new LinkedHashMap<>();
        counts.reference2IntEntrySet().stream()
                .sorted(Comparator.comparingInt(e -> -e.getIntValue()))
                .limit(limit)
                .forEach(e -> out.put(String.valueOf(ForgeRegistries.BLOCKS.getKey(e.getKey())), e.getIntValue()));
        return out;
    }

    // ---- journals ----

    public static void writeJournal(MinecraftServer server, RelocationJournal j) throws IOException {
        Path dir = dir(server, j.id);
        Files.createDirectories(dir);
        j.write(dir.resolve(JOURNAL));
    }

    /** Writes the journal, logging (not throwing) a failure: used where the move must go on regardless. */
    static void writeJournalOrLog(MinecraftServer server, RelocationJournal j) {
        try {
            writeJournal(server, j);
        } catch (IOException | RuntimeException e) {
            BSPCore.LOGGER.error("BSP-Core relocation: the journal of {} could not be written ({}): {}", j.id, j.state, e.toString());
        }
    }

    @Nullable
    public static RelocationJournal journal(MinecraftServer server, String id) {
        if (!validId(id)) {
            return null;
        }
        Path f = dir(server, id).resolve(JOURNAL);
        if (!Files.isRegularFile(f)) {
            return null;
        }
        try {
            RelocationJournal j = RelocationJournal.read(f);
            Pending p = AWAITING.get(id);
            if (p != null) {
                j.state = p.state; // finished in this run, written once the world is saved (RL-A9d)
            }
            return j;
        } catch (IOException | RuntimeException e) {
            BSPCore.LOGGER.error("BSP-Core relocation: the journal {} could not be read: {}", f, e.toString());
            return null;
        }
    }

    /** RL-A9e: the journal as it stands on disk, with no state waiting for a save (what a crash now would leave). */
    @Nullable
    public static RelocationJournal journalOnDisk(MinecraftServer server, String id) {
        if (!validId(id)) {
            return null;
        }
        Path f = dir(server, id).resolve(JOURNAL);
        try {
            return Files.isRegularFile(f) ? RelocationJournal.read(f) : null;
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    /**
     * A state reached in this run, waiting to be safe on disk before the journal says it: {@code levels} are the worlds not saved since,
     * {@code chunks} the changed chunks of both places not saved since, by world.
     */
    private static final class Pending {
        final RelocationJournal.State state;
        final java.util.Set<net.minecraft.server.level.ServerLevel> worlds;
        final java.util.Set<net.minecraft.server.level.ServerLevel> levels;
        final Map<net.minecraft.server.level.ServerLevel, it.unimi.dsi.fastutil.longs.LongSet> chunks = new java.util.HashMap<>();
        /** Everything was handed to the world's writer threads; done once they have written it. */
        @Nullable
        java.util.concurrent.CompletableFuture<Void> writing;

        Pending(RelocationJournal.State state, java.util.Set<net.minecraft.server.level.ServerLevel> worlds) {
            this.state = state;
            this.worlds = worlds;
            this.levels = new java.util.HashSet<>(worlds);
        }

        boolean saved() {
            return levels.isEmpty() && chunks.values().stream().allMatch(it.unimi.dsi.fastutil.longs.LongSet::isEmpty);
        }
    }

    private static final java.util.Map<String, Pending> AWAITING = new java.util.LinkedHashMap<>();

    /**
     * RL-A9e (review A1.4, A2.3): a move or restore that finished says so in its journal only once both worlds it changed have been
     * saved since, every changed chunk of both places too (an autosave skips a chunk it saved in the last ten seconds), and the writes
     * have reached the disk. Until then the journal on disk keeps its last unfinished step, so a hard crash before leaves it unfinished:
     * the start-up check holds both places and tells the admins, and a restore puts the base back (the chunks on disk may be from
     * either side of the move). While the server runs, {@link #journal} reports the finished state.
     */
    static void finishWhenSaved(RelocationJournal j, RelocationJournal.State state, net.minecraft.server.level.ServerLevel level,
                                net.minecraft.server.level.ServerLevel toLevel) {
        java.util.Set<net.minecraft.server.level.ServerLevel> worlds = new java.util.HashSet<>(List.of(level));
        worlds.add(toLevel);
        Pending p = new Pending(state, worlds);
        changed(p, level, j.from());
        changed(p, toLevel, j.to());
        AWAITING.put(j.id, p);
    }

    /** Notes the chunks of {@code box}, with the block round it a move's wake may change, that are not saved as they stand now. */
    private static void changed(Pending p, net.minecraft.server.level.ServerLevel level, Box box) {
        it.unimi.dsi.fastutil.longs.LongSet set = p.chunks.computeIfAbsent(level, k -> new it.unimi.dsi.fastutil.longs.LongOpenHashSet());
        for (int cx = (box.min().getX() - 1) >> 4; cx <= (box.max().getX() + 1) >> 4; cx++) {
            for (int cz = (box.min().getZ() - 1) >> 4; cz <= (box.max().getZ() + 1) >> 4; cz++) {
                net.minecraft.world.level.chunk.LevelChunk c = level.getChunkSource().getChunkNow(cx, cz);
                if (c != null && c.isUnsaved()) {
                    set.add(c.getPos().toLong());
                }
            }
        }
    }

    /** Minecraft's writer of a world's entities, to wait for (its chunks' writer has a public way to wait): null if it is not found. */
    @Nullable
    private static net.minecraft.world.level.chunk.storage.IOWorker entityWriter(net.minecraft.server.level.ServerLevel level) {
        try {
            Object manager = net.minecraftforge.fml.util.ObfuscationReflectionHelper.findField(net.minecraft.server.level.ServerLevel.class, "f_143244_").get(level);
            Object storage = net.minecraftforge.fml.util.ObfuscationReflectionHelper
                    .findField(net.minecraft.world.level.entity.PersistentEntitySectionManager.class, "f_157493_").get(manager);
            return storage instanceof net.minecraft.world.level.chunk.storage.EntityStorage s ? (net.minecraft.world.level.chunk.storage.IOWorker)
                    net.minecraftforge.fml.util.ObfuscationReflectionHelper.findField(net.minecraft.world.level.chunk.storage.EntityStorage.class, "f_156539_").get(s) : null;
        } catch (ReflectiveOperationException | RuntimeException e) {
            BSPCore.LOGGER.warn("BSP-Core relocation: the writer of {}'s entities was not found: {}", level.dimension().location(), e.toString());
            return null;
        }
    }

    /** Waits, off the server thread, until what the worlds have queued to be written is on disk. */
    private static java.util.concurrent.CompletableFuture<Void> written(java.util.Set<net.minecraft.server.level.ServerLevel> worlds) {
        List<java.util.concurrent.CompletableFuture<Void>> all = new ArrayList<>();
        for (net.minecraft.server.level.ServerLevel level : worlds) {
            net.minecraft.world.level.chunk.storage.IOWorker entities = entityWriter(level);
            if (entities != null) {
                all.add(entities.synchronize(true));
            }
            all.add(java.util.concurrent.CompletableFuture.runAsync(level.getChunkSource().chunkMap::flushWorker, net.minecraft.Util.ioPool()));
        }
        return java.util.concurrent.CompletableFuture.allOf(all.toArray(new java.util.concurrent.CompletableFuture[0]));
    }

    /** Whether a finished move or restore still waits for a world save before its journal says so. */
    public static boolean awaitingSave(String id) {
        return AWAITING.containsKey(id);
    }

    /** A restore starts: what waited for a save is written into the journal's steps now (the restore's own steps follow). */
    @Nullable
    static Object settle(RelocationJournal j) {
        Pending p = AWAITING.remove(j.id);
        if (p != null) {
            j.step(p.state, "finished in this run, before a save");
        }
        return p;
    }

    /** A restore that never started gives back what {@link #settle} took. */
    static void unsettle(String id, @Nullable Object pending) {
        if (pending instanceof Pending p) {
            AWAITING.put(id, p);
        }
    }

    /** Forgets what waited for a save for {@code id} (a new move given the id; a server that died, in the crash tests). */
    public static void forgetAwaiting(String id) {
        AWAITING.remove(id);
    }

    @SubscribeEvent
    public static void onLevelSaved(net.minecraftforge.event.level.LevelEvent.Save event) {
        if (!AWAITING.isEmpty() && event.getLevel() instanceof net.minecraft.server.level.ServerLevel level) {
            AWAITING.values().forEach(p -> p.levels.remove(level)); // its entities and its saved data went out with it
        }
    }

    @SubscribeEvent
    public static void onChunkSaved(net.minecraftforge.event.level.ChunkDataEvent.Save event) {
        if (!AWAITING.isEmpty() && event.getLevel() instanceof net.minecraft.server.level.ServerLevel level) {
            for (Pending p : AWAITING.values()) {
                it.unimi.dsi.fastutil.longs.LongSet set = p.chunks.get(level);
                if (set != null) {
                    set.remove(event.getChunk().getPos().toLong());
                }
            }
        }
    }

    /** Once a finished move's worlds and chunks are saved, waits for the writes, then writes its journal's last step. */
    @SubscribeEvent
    public static void onServerTick(net.minecraftforge.event.TickEvent.ServerTickEvent event) {
        if (AWAITING.isEmpty() || event.phase != net.minecraftforge.event.TickEvent.Phase.END) {
            return;
        }
        for (String id : List.copyOf(AWAITING.keySet())) {
            Pending p = AWAITING.get(id);
            if (p.writing == null) {
                if (p.saved()) {
                    p.writing = written(p.worlds);
                }
            } else if (p.writing.isCompletedExceptionally()) {
                BSPCore.LOGGER.error("BSP-Core relocation: the world could not be written to disk after {}; its journal stays unfinished until the next save", id);
                p.writing = null;
                p.levels.addAll(p.worlds);
            } else if (p.writing.isDone()) {
                finished(event.getServer(), id, p);
            }
        }
    }

    private static void finished(MinecraftServer server, String id, Pending p) {
        AWAITING.remove(id);
        RelocationJournal j = journalOnDisk(server, id);
        if (j != null && j.state != p.state) {
            j.step(p.state, null);
            writeJournalOrLog(server, j);
        }
    }

    /** The server stopped as it should: every world is saved and its files closed, so what waited for that is finished. */
    @SubscribeEvent
    public static void onStopped(net.minecraftforge.event.server.ServerStoppedEvent event) {
        for (String id : List.copyOf(AWAITING.keySet())) {
            Pending p = AWAITING.get(id);
            if (p.saved()) {
                finished(event.getServer(), id, p);
            }
        }
        AWAITING.clear(); // a single player may open another world next
    }

    /** Every readable journal, newest first. */
    public static List<RelocationJournal> list(MinecraftServer server) {
        List<RelocationJournal> out = new ArrayList<>();
        Path root = root(server);
        if (!Files.isDirectory(root)) {
            return out;
        }
        try (Stream<Path> dirs = Files.list(root)) {
            for (Path d : (Iterable<Path>) dirs::iterator) {
                if (Files.isDirectory(d)) {
                    RelocationJournal j = journal(server, d.getFileName().toString());
                    if (j != null) {
                        out.add(j);
                    }
                }
            }
        } catch (IOException e) {
            BSPCore.LOGGER.error("BSP-Core relocation: the backups folder could not be listed: {}", e.toString());
        }
        out.sort(Comparator.comparingLong((RelocationJournal j) -> j.started).reversed().thenComparing(j -> j.id, Comparator.reverseOrder()));
        return out;
    }

    /** Deletes the backup of {@code id} and lets go of anything it holds (what {@code /bsp relocation forget} does). */
    public static void forget(MinecraftServer server, String id) {
        try {
            delete(server, id);
        } catch (IOException e) {
            BSPCore.LOGGER.error("BSP-Core relocation: the backup {} could not be deleted: {}", id, e.toString());
        }
        Freeze.release(id);
    }

    /** Deletes the folder of {@code id}. */
    static void delete(MinecraftServer server, String id) throws IOException {
        AWAITING.remove(id); // RL-A9e: the id may be given to a later move
        RelocationJournal gone = journalOnDisk(server, id);
        if (gone != null && gone.state.unfinished()) { // a finished one's notes were given; the place's next move may be under way
            RelocationHandlers.forgotten(gone.from().dimension(), gone.from());
        }
        Path d = dir(server, id);
        if (!Files.exists(d)) {
            return;
        }
        try (Stream<Path> walk = Files.walk(d)) {
            for (Path p : (Iterable<Path>) walk.sorted(Comparator.reverseOrder())::iterator) {
                Files.delete(p);
            }
        }
    }

    /**
     * Deletes the folders of moves that finished (or never changed anything) more than {@code keepDays} before {@code now}. Folders of
     * unfinished moves and folders with no readable journal are kept. Returns how many were deleted.
     */
    public static int prune(MinecraftServer server, long now, int keepDays) {
        long cutoff = now - keepDays * 86_400_000L;
        int n = 0;
        for (RelocationJournal j : list(server)) {
            // RL-A9e (review A2.4): a backup holding the data of a block entity that never loaded at the landing is its only copy: kept
            if (j.state.unfinished() || lockedBy(server, j.id) != null || j.updated >= cutoff || active(j.id) || (j.failedBlockEntities != null && !j.failedBlockEntities.isEmpty())) {
                continue;
            }
            try {
                delete(server, j.id);
                n++;
            } catch (IOException e) {
                BSPCore.LOGGER.error("BSP-Core relocation: the old backup {} could not be deleted: {}", j.id, e.toString());
            }
        }
        if (n > 0) {
            BSPCore.LOGGER.info("BSP-Core relocation: deleted {} backup(s) older than {} days", n, keepDays);
        }
        return n;
    }

    /** FR-5: a locked backup is never deleted, by age or by hand. A file of its own, so no journal waiting for a save is written early. */
    private static final String LOCK = "locked.txt";

    /** Who locked the backup of {@code id}, or null when it is not locked. */
    @Nullable
    public static String lockedBy(MinecraftServer server, String id) {
        if (!validId(id)) {
            return null;
        }
        Path f = dir(server, id).resolve(LOCK);
        if (!Files.exists(f)) {
            return null;
        }
        try {
            return Files.readString(f).strip();
        } catch (IOException e) {
            return "?"; // it is there: locked
        }
    }

    static void setLocked(MinecraftServer server, String id, @Nullable String who) throws IOException {
        Path f = dir(server, id).resolve(LOCK);
        if (who == null) {
            Files.deleteIfExists(f);
        } else {
            Files.writeString(f, who);
        }
    }

    /** The start-up prune: finished backups older than {@code relocation.keepDays} (Q54, Q74) go. */
    public static int pruneOld(MinecraftServer server, long now) {
        return prune(server, now, BSPConfig.getOr(BSPConfig.RELOCATION_KEEP_DAYS, 14));
    }

    /** Whether a move or a restore of {@code id} is running now. */
    public static boolean active(String id) {
        return BlockMover.runningId(id) != null || Restorer.runningId(id) != null;
    }

    /**
     * The start-up check: every journal (that {@code which} accepts) of a move or restore that did not finish has both its places
     * frozen until an admin restores or forgets it. A journal stopped while its backup was being written changed nothing: it is
     * marked failed. Returns the unfinished journals.
     */
    public static List<RelocationJournal> startupCheck(MinecraftServer server, Predicate<String> which) {
        List<RelocationJournal> out = new ArrayList<>();
        for (RelocationJournal j : list(server)) {
            if (!which.test(j.id) || active(j.id)) {
                continue;
            }
            if (j.state == RelocationJournal.State.CAPTURING) {
                j.step(RelocationJournal.State.FAILED, "stopped while the backup was being written; nothing was changed");
                writeJournalOrLog(server, j);
                continue;
            }
            if (!j.state.unfinished()) {
                continue;
            }
            Freeze.hold(j.id, j.from());
            Freeze.hold(j.id, j.to());
            out.add(j);
            BSPCore.LOGGER.warn("BSP-Core relocation: the move {} of {} by {} did not finish (last step {}); both places are frozen until an admin"
                    + " runs /bsp relocation restore {} or /bsp relocation forget {} confirm", j.id, j.from(), j.offset().toShortString(), j.state, j.id, j.id);
        }
        return out;
    }

    /** Journals that did not finish and that no job is running. */
    static List<RelocationJournal> waiting(MinecraftServer server) {
        List<RelocationJournal> out = new ArrayList<>();
        for (RelocationJournal j : list(server)) {
            if (j.state.unfinished() && !active(j.id)) {
                out.add(j);
            }
        }
        return out;
    }

    @SubscribeEvent
    public static void onStarted(ServerStartedEvent event) {
        MinecraftServer server = event.getServer();
        pruneOld(server, System.currentTimeMillis());
        startupCheck(server, id -> true);
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !Admins.isAdmin(player)) {
            return;
        }
        List<RelocationJournal> waiting = waiting(player.server);
        int shown = 0;
        for (RelocationJournal j : waiting) {
            if (shown++ == 5) {
                player.sendSystemMessage(Component.literal("...and " + (waiting.size() - 5) + " more: /bsp relocation list").withStyle(ChatFormatting.RED));
                break;
            }
            player.sendSystemMessage(Component.literal("BSP-Core: the base move " + j.id + " (" + j.from() + ") did not finish (last step "
                    + j.state + "). Both places are frozen. See /bsp relocation info " + j.id + ", then restore or forget it.").withStyle(ChatFormatting.RED));
        }
    }
}
