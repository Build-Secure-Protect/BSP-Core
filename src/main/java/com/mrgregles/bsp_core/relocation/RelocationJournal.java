package com.mrgregles.bsp_core.relocation;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What happened to one move, kept as {@code journal.json} beside its backup ({@link Backups}) and rewritten (whole, through a
 * temporary file) at every step. After a crash it says how far the move got; the restore itself goes by what the world holds,
 * so a journal one step behind the world is safe.
 */
public final class RelocationJournal {
    /** The steps of a move and of its restore, in order. */
    public enum State {
        /** The backup is being written; nothing in the world has changed. */
        CAPTURING,
        /** The backup is on disk and the block entities have left the old place. */
        CAPTURED,
        /** The landing is built. */
        PLACED,
        /** The entities have gone to the landing. */
        ENTITIES,
        /** The old place is air. */
        CLEARED,
        /** The move finished. */
        DONE,
        /** The move stopped before changing anything. */
        FAILED,
        /** A restore is running (or stopped while running). */
        RESTORING,
        /** Restored. */
        RESTORED;

        /** Whether the world may hold a half-done move or restore: both places stay frozen until an admin restores or forgets it. */
        public boolean unfinished() {
            return this == CAPTURED || this == PLACED || this == ENTITIES || this == CLEARED || this == RESTORING;
        }

        /** Whether the move changed the world (so a restore has something to put back). */
        public boolean changed() {
            return unfinished() || this == DONE;
        }
    }

    /** One step and when it was reached. */
    public static final class Step {
        public State state;
        public long at;
        @Nullable
        public String note;

        Step() {}

        Step(State state, long at, @Nullable String note) {
            this.state = state;
            this.at = at;
            this.note = note;
        }
    }

    /** What a restore did. */
    /** RL-A7c: a block event queued in the box as it was read. */
    public static final class QueuedEvent {
        public int[] at;
        public String block;
        public int a;
        public int b;
    }

    public static final class Restore {
        public String who;
        public long at;
        /** Positions put back at the old place from the backup. */
        public int putBack;
        /** Positions whose block (and block entity, with its data as it stands) came back from the landing. */
        public int movedBack;
        /** Entities moved back. */
        public int entities;
        /** Positions of the landing given back what stood there before the move. */
        public int landingCleared;
        /** Positions left as they are because someone built or broke there after the move (their places, up to 50). */
        public int kept;
        public List<int[]> keptAt = new ArrayList<>();
    }

    public int version = 1;
    public String id;
    public String dimension;
    public int[] min;
    public int[] max;
    public int[] offset;
    /** The landing's world, when not the box's own (RL-9b). */
    public String toDimension;
    /** The positions that go, when not the whole box ({@link Mask#encode}; RL-9b). */
    public String mask;
    public String who;
    /** The player whose base it was (a core's owner; RL-15b), as a UUID string; null for an admin's test move or a backup made before. */
    @Nullable
    public String owner;
    public long started;
    public State state;
    public long updated;
    /** Error that stopped the move, if one did. */
    @Nullable
    public String error;
    public int positions;
    public int blocks;
    public int blockEntities;
    public int scheduledTicks;
    public int entities;
    /** The most common blocks in the box, most first (up to 10). */
    public Map<String, Integer> topBlocks = new LinkedHashMap<>();
    public List<Step> steps = new ArrayList<>();

    /** How a step's note begins when mods failed in it. */
    static final String ERRORS = "handler errors: ";

    /** What mods could not do in the jump and as it was put back since, as the record has it. */
    List<String> handlerErrors() {
        return steps.stream().filter(s -> s.note != null && s.note.startsWith(ERRORS)).map(s -> s.note.substring(ERRORS.length())).distinct().toList();
    }
    /** Indices (in the box) of block entities that did not load at the landing: a restore puts the backup's data back (RL-16 S12). */
    public List<Integer> failedBlockEntities = new ArrayList<>();
    /** The entities the move carried (RL-16 S11, S14): a restore brings back these only; null for a backup made before. */
    @Nullable
    public List<String> entityIds;
    /**
     * RL-A7c: the claims on points of interest in the box as it was read, each {x, y, z, tickets taken}, and the block events queued
     * there then: a restore of a move that stopped before it finished takes them again at home (the move held them in memory only).
     * Null for a backup made before.
     */
    @Nullable
    public List<int[]> poiClaims;
    /** RL-A9i: the players (UUIDs) whose spawn point went with the move, and came home with a restore: only theirs follow at a join. */
    @Nullable
    public List<String> spawns, spawnsBack;
    @Nullable
    public List<QueuedEvent> blockEvents;
    /**
     * RL-A7e: what the handlers noted in memory as the box's blocks were lifted out (a block's chunk tickets, where a network began),
     * by handler name ({@link RelocationHandlers#notes}): a restore of a move that stopped before its landing was built gives it back.
     */
    @Nullable
    public Map<String, String> handlerNotes;
    /** RL-A9d: carried entities destroyed in a held place while the move waited: a restore never makes these again. Null: none. */
    @Nullable
    public List<String> destroyedIds;
    @Nullable
    public Restore restore;
    /** FR-2: the full rollback that ran, or is running (then {@link #state} is RESTORING and a restore of this move goes on with it). */
    @Nullable
    public Rollback rollback;

    /** A full rollback: the base as it was before the jump, whatever happened to it since. */
    public static final class Rollback {
        public String who;
        public long at;
        /** The admin chose to replace what was built at the old place since. */
        public boolean replace;
        /** The undo copy is on disk and checked: the world may have changed since, so it is never taken again. */
        public boolean undoSaved;
        /** The claims on points of interest at the landing then, as {@link RelocationJournal#poiClaims}: an undo takes them again. */
        @Nullable
        public List<int[]> undoClaims;
        /** The added Coin Vaults the rollback took away, their coins kept for their owners: {landing 1 or 0, index}. An undo brings them back empty. */
        @Nullable
        public List<int[]> paidVaults;
        /** FR-4: an undo of this rollback is running (the journal says RESTORING) or has finished (it says DONE again). */
        public boolean undoing;
        @Nullable
        public String undoWho;
        public long undoAt;
        /** The admin chose to replace what was built at the landing since the rollback. */
        public boolean undoReplace;
        /**
         * FR-9: the base was home already, by a plain restore: it is put right where it stands and the landing is left alone. The undo
         * copy's two halves are both the base's own place then.
         */
        public boolean inPlace;
        /** What that restore did: the journal says so again once this rollback is undone. */
        @Nullable
        public Restore before;
        /** The copy of both places from just before the undo is on disk and checked. */
        public boolean redoSaved;
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    /** Whether the base stands as a full rollback left it (else, when RESTORED, as a plain restore did). */
    public boolean rolledBack() {
        return state == State.RESTORED && rollback != null && !rollback.undoing;
    }

    public Box from() {
        ResourceKey<net.minecraft.world.level.Level> dim = ResourceKey.create(Registries.DIMENSION, new ResourceLocation(dimension));
        return new Box(dim, new BlockPos(min[0], min[1], min[2]), new BlockPos(max[0], max[1], max[2]));
    }

    public BlockPos offset() {
        return new BlockPos(offset[0], offset[1], offset[2]);
    }

    public Box to() {
        Box f = from();
        ResourceKey<net.minecraft.world.level.Level> dim = toDimension == null ? f.dimension() : ResourceKey.create(Registries.DIMENSION, new ResourceLocation(toDimension));
        return new Box(dim, f.min().offset(offset()), f.max().offset(offset()));
    }

    @javax.annotation.Nullable
    public Mask mask() {
        return Mask.decode(mask);
    }

    /** Moves the journal on to {@code state}, with the time. */
    void step(State state, @Nullable String note) {
        this.state = state;
        this.updated = System.currentTimeMillis();
        steps.add(new Step(state, updated, note));
    }

    static int[] xyz(BlockPos p) {
        return new int[] {p.getX(), p.getY(), p.getZ()};
    }

    void write(Path file) throws IOException {
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(tmp, GSON.toJson(this) + "\n", StandardCharsets.UTF_8);
        try {
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    static RelocationJournal read(Path file) throws IOException {
        RelocationJournal j = GSON.fromJson(Files.readString(file, StandardCharsets.UTF_8), RelocationJournal.class);
        if (j == null || j.id == null || j.state == null || j.min == null || j.max == null || j.offset == null || j.dimension == null) {
            throw new IOException("not a relocation journal: " + file);
        }
        return j;
    }
}
