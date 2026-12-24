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
    /** Raised when this api changes. 3: the staff panel's backups ({@link #backups}, {@link #restore}, {@link #forget}; RL-15b). */
    public static final int VERSION = 4;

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
     * {@code topBlocks}: the ten commonest blocks, most first. {@code error}: what stopped it, if anything did.
     */
    public record Backup(String id, String state, boolean unfinished, boolean restored, long started, long updated, String by,
                         @Nullable java.util.UUID owner, @Nullable String ownerName, @Nullable String team,
                         String fromWorld, BlockPos fromMin, BlockPos fromMax, String toWorld, BlockPos toMin, BlockPos toMax,
                         int positions, int blocks, int blockEntities, int entities, java.util.Map<String, Integer> topBlocks, @Nullable String error) {}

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
                j.positions, j.blocks, j.blockEntities, j.entities, java.util.Map.copyOf(j.topBlocks), j.error);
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
        var r = com.mrgregles.bsp_core.relocation.BackupActions.restore(server, id, by, done);
        com.mrgregles.bsp_core.BSPCore.LOGGER.info("Base move {}: restore asked by {}: {}", id, by, r.message());
        return new Result(r.ok(), r.message());
    }

    /** The panel deletes a backup for a staff member it has checked; a move that did not finish needs {@code confirm}. Server thread only. */
    public static Result forget(net.minecraft.server.MinecraftServer server, String id, boolean confirm, String by) {
        var r = com.mrgregles.bsp_core.relocation.BackupActions.forget(server, id, confirm);
        com.mrgregles.bsp_core.BSPCore.LOGGER.info("Base move {}: forget asked by {}: {}", id, by, r.message());
        return new Result(r.ok(), r.message());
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
        return com.mrgregles.bsp_core.relocation.BackupActions.restore(staff.server, id, staff.getGameProfile().getName(), done).message();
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
