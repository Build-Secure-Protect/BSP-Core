package com.mrgregles.bsp_core.api;

import com.mrgregles.bsp_core.relocation.Freeze;
import com.mrgregles.bsp_core.relocation.compat.SisterModsHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;

/**
 * Base relocation, for the BSP sister mods. See {@code api.event.RelocationEvent} for the events a move posts.
 *
 * <p>A move refuses any block of a BSP sister mod ({@code bsp_teleport}, {@code bsp_region_guard}, {@code bsp_server_utilities},
 * {@code bsp_inventorysync}, {@code bsp_mod_fixes}) until that mod calls {@link #handlesBlocksOf} at start-up: then its blocks move,
 * and the mod moves what it keeps about them from {@code RelocationEvent.Moved} and refuses the ones that must not move from
 * {@code RelocationEvent.Check}.
 */
public final class BspRelocation {
    /** Raised when this api changes. 3: the staff panel's backups ({@link #backups}, {@link #restore}, {@link #forget}; RL-15b).
     * 5: the full rollback ({@link #previewRollback}, {@link #rollback}, {@link #setLocked}), {@link #actions} and {@link #restoreThen}. */
    public static final int VERSION = 5;

    private BspRelocation() {}

    /** Your mod (by its mod id, the blocks' namespace) moves what it keeps about its blocks: they may be moved. Call once at start-up. */
    public static void handlesBlocksOf(String namespace) {
        SisterModsHandler.handles(namespace);
    }

    /**
     * Whether {@code pos} is in a place a move or a restore holds now (or a move stopped by a crash holds until an admin restores it):
     * nothing there may be broken, placed or used. For a teleport mod: refuse a landing in it.
     */
    public static boolean isFrozen(Level level, BlockPos pos) {
        return Freeze.isFrozen(level, pos);
    }

    // ------------------------------------------------------------------ backups, for a staff panel (VERSION 3, Q54, Q75)

    /**
     * One move's backup. {@code state} is the last step the move reached ({@code DONE}, or where it stopped); {@code unfinished}: it did
     * not finish and both places stay frozen until an admin restores or forgets it. {@code restored}: an admin put it back. The boxes
     * are the old place and the landing, each in its world; {@code owner} is the base's owner (null for an admin's test move or a backup
     * made before VERSION 3), {@code ownerName} as this server last saw it and {@code team} their team now (both null when unknown).
     * {@code rolledBack} (VERSION 5): that was a full rollback, which can be undone; {@code lockedBy}: who locked it (never deleted), or null.
     * {@code busy} (VERSION 5): the move, or a restore, rollback or undo of it, is running now: read it again a little later.
     * {@code topBlocks}: the ten commonest blocks, most first. {@code error}: what stopped it, if anything did.
     */
    public record Backup(String id, String state, boolean unfinished, boolean restored, long started, long updated, String by,
                         @Nullable java.util.UUID owner, @Nullable String ownerName, @Nullable String team,
                         String fromWorld, BlockPos fromMin, BlockPos fromMax, String toWorld, BlockPos toMin, BlockPos toMax,
                         int positions, int blocks, int blockEntities, int entities, java.util.Map<String, Integer> topBlocks, @Nullable String error,
                         boolean rolledBack, @Nullable String lockedBy, boolean busy) {}

    /** Every move's backup kept on this server, newest first. Reads the world folder: call it when the panel opens, not every tick. */
    public static java.util.List<Backup> backups(net.minecraft.server.MinecraftServer server) {
        java.util.List<Backup> out = new java.util.ArrayList<>();
        for (com.mrgregles.bsp_core.relocation.RelocationJournal j : com.mrgregles.bsp_core.relocation.Backups.list(server)) {
            out.add(view(server, j));
        }
        return out;
    }

    /** One backup by its id, or null. */
    @Nullable
    public static Backup backup(net.minecraft.server.MinecraftServer server, String id) {
        var j = com.mrgregles.bsp_core.relocation.Backups.journal(server, id);
        return j == null ? null : view(server, j);
    }

    private static Backup view(net.minecraft.server.MinecraftServer server, com.mrgregles.bsp_core.relocation.RelocationJournal j) {
        java.util.UUID owner = null;
        try {
            owner = j.owner == null ? null : java.util.UUID.fromString(j.owner);
        } catch (IllegalArgumentException ignored) {
            // a hand-edited journal: no owner
        }
        String ownerName = null, team = null;
        if (owner != null) {
            var cache = server.getProfileCache();
            ownerName = cache == null ? null : cache.get(owner).map(com.mojang.authlib.GameProfile::getName).orElse(null);
            team = BspTeams.teamOf(server, owner).map(BspTeams.Team::name).orElse(null);
        }
        var from = j.from();
        var to = j.to();
        return new Backup(j.id, String.valueOf(j.state), j.state != null && j.state.unfinished(), j.restore != null, j.started, j.updated, j.who,
                owner, ownerName, team, from.dimension().location().toString(), from.min(), from.max(), to.dimension().location().toString(), to.min(), to.max(),
                j.positions, j.blocks, j.blockEntities, j.entities, java.util.Map.copyOf(j.topBlocks), j.error,
                j.rolledBack(),
                com.mrgregles.bsp_core.relocation.Backups.lockedBy(server, j.id), com.mrgregles.bsp_core.relocation.Backups.active(j.id));
    }

    /**
     * What staff can do with one backup now (VERSION 5): for each action null when it can be asked for, else a sentence saying why not.
     * {@code forgetNeedsConfirm}: the move did not finish, so forgetting it lets both places go as they are. A rollback or undo can still
     * refuse when it runs (something was built since): the preview tells.
     */
    public record Actions(@Nullable String restore, @Nullable String rollback, @Nullable String undo, @Nullable String forget, boolean forgetNeedsConfirm) {}

    /** What can be done with a backup now, for the buttons of a screen; null when there is no such backup. When a backup is picked, not for a whole list. */
    @Nullable
    public static Actions actions(net.minecraft.server.MinecraftServer server, String id) {
        var j = com.mrgregles.bsp_core.relocation.Backups.journal(server, id);
        return j == null ? null : new Actions(com.mrgregles.bsp_core.relocation.Restorer.refusal(server, id), com.mrgregles.bsp_core.relocation.Restorer.rollbackRefusal(server, id),
                com.mrgregles.bsp_core.relocation.Restorer.undoRefusal(server, id), com.mrgregles.bsp_core.relocation.BackupActions.forgetRefusal(server, id),
                j.state != null && j.state.unfinished());
    }

    /** Whether {@code player} may restore and forget backups: admins only (moderators may look). */
    public static boolean mayManage(net.minecraft.server.level.ServerPlayer player) {
        return com.mrgregles.bsp_core.admin.Admins.isAdmin(player);
    }

    /**
     * The panel puts a move back, for a staff member the panel has checked (as the Rift Chest api: BSP-Core checks nothing here).
     * {@code by} names them in the backup and the log ("Name (panel)"). Returns whether it started, and a sentence for staff; when it
     * started, {@code done} later hears how it ended (server thread). Server thread only.
     */
    public static Result restore(net.minecraft.server.MinecraftServer server, String id, String by, @Nullable java.util.function.Consumer<String> done) {
        return restoreThen(server, id, by, done == null ? null : r -> done.accept(r.message()));
    }

    /** {@link #restore}, but {@code done} also hears whether all of it is back (VERSION 5). */
    public static Result restoreThen(net.minecraft.server.MinecraftServer server, String id, String by, @Nullable java.util.function.Consumer<Result> done) {
        var r = com.mrgregles.bsp_core.relocation.BackupActions.restore(server, id, by, ended(done));
        com.mrgregles.bsp_core.BSPCore.LOGGER.info("Base move {}: restore asked by {}: {}", id, by, r.message());
        return new Result(r.ok(), r.message());
    }

    @Nullable
    private static java.util.function.Consumer<com.mrgregles.bsp_core.relocation.BackupActions.Result> ended(@Nullable java.util.function.Consumer<Result> done) {
        return done == null ? null : r -> done.accept(new Result(r.ok(), r.message()));
    }

    /** The panel deletes a backup for a staff member it has checked; a move that did not finish needs {@code confirm}. Server thread only. */
    public static Result forget(net.minecraft.server.MinecraftServer server, String id, boolean confirm, String by) {
        var r = com.mrgregles.bsp_core.relocation.BackupActions.forget(server, id, confirm);
        com.mrgregles.bsp_core.BSPCore.LOGGER.info("Base move {}: forget asked by {}: {}", id, by, r.message());
        return new Result(r.ok(), r.message());
    }

    // ------------------------------------------------------------------ the full rollback (VERSION 5)

    /**
     * What a full rollback would do, or with {@code undo} the undoing of one. {@code possible}: it can run, but when
     * {@code builtInTheWay} is not 0 only with {@code replace}. {@code lines}: sentences for staff, all of it; show them before asking to confirm.
     */
    public record Preview(String id, boolean undo, boolean possible, int builtInTheWay, java.util.List<BlockPos> builtAt, int blocksGone, int blocksChanged,
                          int blocksAdded, java.util.Map<String, Long> itemsThatComeBack, java.util.Map<String, Long> itemsThatGo, int mobs, int players,
                          java.util.Map<String, Integer> notCovered, java.util.List<String> lines) {}

    /**
     * Works out a preview; nothing changes. The two places' chunks may have to load, so {@code done} hears it now or some ticks later
     * (server thread). Server thread only; it reads both places whole, so on a button, never on a timer.
     */
    public static void previewRollback(net.minecraft.server.MinecraftServer server, String id, boolean undo, java.util.function.Consumer<Preview> done) {
        com.mrgregles.bsp_core.relocation.RollbackPreview.start(server, id, undo, p -> done.accept(new Preview(p.id, p.undo, p.possible(), p.built,
                java.util.List.copyOf(p.builtAt), p.gone, p.changed, p.added, java.util.Map.copyOf(p.itemsBack), java.util.Map.copyOf(p.itemsGo), p.mobs, p.players,
                java.util.Map.copyOf(p.notCovered), java.util.List.copyOf(p.lines()))));
    }

    /**
     * Puts a finished jump's base back exactly as its backup has it ({@code undo}: puts that back as it was just before the rollback), for
     * a staff member the caller has checked (admins only: {@link #mayManage}). {@code replace}: also when something was built since where
     * the base goes. Returns whether it started; {@code done} hears how it ended: ok when all of it is back, not ok also when it then
     * refused with nothing changed. Server thread only.
     */
    public static Result rollback(net.minecraft.server.MinecraftServer server, String id, boolean undo, boolean replace, String by,
                                  @Nullable java.util.function.Consumer<Result> done) {
        var r = com.mrgregles.bsp_core.relocation.BackupActions.rollback(server, id, undo, by, replace, ended(done));
        return new Result(r.ok(), r.message());
    }

    /** {@link #rollback} for an admin in the game (BSP-Core checks they are one). */
    public static Result rollback(net.minecraft.server.level.ServerPlayer staff, String id, boolean undo, boolean replace, @Nullable java.util.function.Consumer<Result> done) {
        return mayManage(staff) ? rollback(staff.server, id, undo, replace, staff.getGameProfile().getName(), done)
                : new Result(false, "Only admins can roll a base back.");
    }

    /** Locks a backup (never deleted, by age or by {@link #forget}) or unlocks it, for a staff member the caller has checked. Server thread only. */
    public static Result setLocked(net.minecraft.server.MinecraftServer server, String id, boolean locked, String by) {
        var r = com.mrgregles.bsp_core.relocation.BackupActions.lock(server, id, locked, by);
        return new Result(r.ok(), r.message());
    }

    /** {@link #setLocked} for an admin in the game (BSP-Core checks they are one). */
    public static Result setLocked(net.minecraft.server.level.ServerPlayer staff, String id, boolean locked) {
        return mayManage(staff) ? setLocked(staff.server, id, locked, staff.getGameProfile().getName()) : new Result(false, "Only admins can lock a backup.");
    }

    /** An answer to {@link #restore} or {@link #forget}: done (a restore: started) and a sentence for staff. */
    public record Result(boolean ok, String message) {}

    /**
     * An admin in the game puts a move back (BSP-Core checks they are an admin). Returns a sentence for staff: that it started, or why not (not an admin, no such backup, a move or
     * restore running). When it started, {@code done} later hears how it ended (server thread). Both places stay frozen while it runs;
     * {@code RelocationEvent.Moved} with {@code isRestore()} is posted as it lands.
     */
    public static String restore(net.minecraft.server.level.ServerPlayer staff, String id, @Nullable java.util.function.Consumer<String> done) {
        if (!mayManage(staff)) {
            return "Only admins can restore a base.";
        }
        return com.mrgregles.bsp_core.relocation.BackupActions.restore(staff.server, id, staff.getGameProfile().getName(),
                done == null ? null : r -> done.accept(r.message())).message();
    }

    /**
     * An admin deletes a backup. A move that did not finish needs {@code confirm} true: forgetting it lets both places go as they are.
     * Returns a sentence for staff: done, or why not.
     */
    public static String forget(net.minecraft.server.level.ServerPlayer staff, String id, boolean confirm) {
        if (!mayManage(staff)) {
            return "Only admins can forget a backup.";
        }
        return com.mrgregles.bsp_core.relocation.BackupActions.forget(staff.server, id, confirm).message();
    }
}
