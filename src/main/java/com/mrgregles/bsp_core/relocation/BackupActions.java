package com.mrgregles.bsp_core.relocation;

import com.mrgregles.bsp_core.BSPConfig;
import net.minecraft.server.MinecraftServer;

import javax.annotation.Nullable;
import java.io.IOException;
import java.util.List;
import java.util.function.Consumer;

/**
 * What an admin does to a move's backup, shared by {@code /bsp relocation restore|forget} and the staff api
 * ({@link com.mrgregles.bsp_core.api.BspRelocation}; RL-15b). Callers check that the sender is an admin.
 */
public final class BackupActions {
    /** An answer: whether it was done (a restore: started) and a sentence for staff. */
    public record Result(boolean ok, String message) {}

    private BackupActions() {}

    /** Starts putting a move back; {@code done} hears how it ended (server thread): ok when all of it is back, and the closing sentence. */
    public static Result restore(MinecraftServer server, String id, String who, @Nullable Consumer<Result> done) {
        int budget = BSPConfig.getOr(BSPConfig.RELOCATION_BLOCKS_PER_TICK, 8192);
        try {
            Restorer.start(server, id, budget, who, r -> ended(r, done));
        } catch (IllegalStateException e) {
            return new Result(false, e.getMessage());
        } catch (IOException e) {
            return new Result(false, "The backup of " + id + " could not be read: " + e.getMessage());
        }
        return new Result(true, "Restoring " + id + "; both places are frozen until it ends.");
    }

    /** FR-7: what a mod could not put back: the rest is done, so it ends as done, but whoever ran it must hear it. */
    private static String notBack(Restorer r) {
        List<String> all = r.handlerErrors();
        if (all.isEmpty()) {
            return "";
        }
        return " WARNING: " + all.size() + " part(s) could NOT be put back: " + String.join("; ", all.subList(0, Math.min(5, all.size()))) + (all.size() > 5 ? "; ..." : "")
                + ". See the server log." + (r.isUndo() ? "" : r.isRollback() ? " To try again, undo this rollback and run it once more." : "");
    }

    private static void ended(Restorer r, @Nullable Consumer<Result> done) {
        if (done == null) {
            return;
        }
        RelocationJournal.Restore rep = r.report();
        String what = r.isUndo() ? "undo of the rollback" : r.isRollback() ? "rollback" : "restore";
        if (r.gaveUp() != null) {
            done.accept(new Result(false, "The " + what + " of " + r.id + " did not start and nothing was changed: " + r.gaveUp() + "."));
        } else if (r.phase() == Restorer.Phase.DONE) {
            done.accept(new Result(r.handlerErrors().isEmpty(), (r.isUndo() ? "Undid the rollback of " : r.isRollback() ? "Rolled back " : "Restored ") + r.id + ": " + rep.putBack
                    + " put back from the backup, " + rep.movedBack + " moved back, " + rep.entities + " entities, " + rep.landingCleared + " "
                    + (r.isUndo() ? "old-place" : "landing") + " positions given back, " + rep.kept + " left as they were" + keptList(rep) + "." + notBack(r)));
        } else {
            done.accept(new Result(false, "The " + what + " of " + r.id + " FAILED (see the server log); both places stay frozen. It can be run again."));
        }
    }

    /**
     * FR-5: starts a full rollback, or with {@code undo} the undoing of one. {@code replace}: what was built since where the base goes is
     * replaced (it is kept in the saved copy); without it such blocks stop it, which {@code done} hears.
     */
    public static Result rollback(MinecraftServer server, String id, boolean undo, String who, boolean replace, @Nullable Consumer<Result> done) {
        int budget = BSPConfig.getOr(BSPConfig.RELOCATION_BLOCKS_PER_TICK, 8192);
        Result r;
        try {
            if (undo) {
                Restorer.undo(server, id, budget, who, replace, x -> ended(x, done));
            } else {
                Restorer.rollback(server, id, budget, who, replace, x -> ended(x, done));
            }
            r = new Result(true, (undo ? "Undoing the rollback of " : "Rolling back ") + id + "; both places are frozen until it ends.");
        } catch (IllegalStateException e) {
            r = new Result(false, e.getMessage());
        } catch (IOException e) {
            r = new Result(false, "The backup of " + id + " could not be read: " + e.getMessage());
        }
        com.mrgregles.bsp_core.BSPCore.LOGGER.info("Base move {}: {}{} asked by {}: {}", id, undo ? "undo of the rollback" : "full rollback",
                replace ? " (replacing what was built since)" : "", who, r.message());
        return r;
    }

    /** FR-5: a locked backup is not deleted after {@code relocation.keepDays} and can't be forgotten until it is unlocked. */
    public static Result lock(MinecraftServer server, String id, boolean locked, String who) {
        if (Backups.journal(server, id) == null) {
            return new Result(false, "No backup called " + id + ".");
        }
        String by = Backups.lockedBy(server, id);
        if (locked == (by != null)) {
            return new Result(false, locked ? "The backup of " + id + " is locked already, by " + by + "." : "The backup of " + id + " is not locked.");
        }
        try {
            Backups.setLocked(server, id, locked ? who : null);
        } catch (IOException e) {
            return new Result(false, "The lock of " + id + " could not be saved: " + e.getMessage());
        }
        com.mrgregles.bsp_core.BSPCore.LOGGER.info("Base move {}: backup {} by {}", id, locked ? "locked" : "unlocked", who);
        return new Result(true, locked ? "Locked the backup of " + id + ": it is kept until it is unlocked."
                : "Unlocked the backup of " + id + ": it goes " + BSPConfig.getOr(BSPConfig.RELOCATION_KEEP_DAYS, 14) + " days after its last use.");
    }

    /** Why a backup can't be forgotten now, even with {@code confirm}; or null. */
    @Nullable
    public static String forgetRefusal(MinecraftServer server, String id) {
        if (Backups.journal(server, id) == null) {
            return "No backup called " + id + ".";
        }
        if (Backups.active(id)) {
            return "The move " + id + " is running or being restored.";
        }
        String by = Backups.lockedBy(server, id);
        return by == null ? null : "The backup of " + id + " is locked by " + by + ": unlock it first.";
    }

    /** Deletes a move's backup; a move that did not finish needs {@code confirm}, as forgetting it lets both places go as they are. */
    public static Result forget(MinecraftServer server, String id, boolean confirm) {
        String no = forgetRefusal(server, id);
        if (no != null) {
            return new Result(false, no);
        }
        RelocationJournal j = Backups.journal(server, id);
        if (j.state.unfinished() && !confirm) {
            String copies = j.state == RelocationJournal.State.CAPTURED ? "" : " The landing was built, so blocks may now stand at both places"
                    + " (a copy at the landing and the original at the old place): restoring puts it right; forgetting keeps both.";
            return new Result(false, "The move " + id + " did not finish (" + j.state + "). Forgetting it deletes its backup and lets both"
                    + " places go as they are now." + copies + " Confirm to do that.");
        }
        try {
            Backups.delete(server, id);
        } catch (IOException e) {
            return new Result(false, "The backup of " + id + " could not be deleted: " + e.getMessage());
        }
        Freeze.release(id);
        return new Result(true, "Forgot " + id + (j.state.unfinished() ? "; both places are free again." : "."));
    }

    static String keptList(RelocationJournal.Restore r) {
        if (r.keptAt.isEmpty()) {
            return "";
        }
        StringBuilder b = new StringBuilder(" (");
        for (int k = 0; k < r.keptAt.size() && k < 8; k++) {
            int[] p = r.keptAt.get(k);
            b.append(k > 0 ? "; " : "").append(p[0]).append(' ').append(p[1]).append(' ').append(p[2]);
        }
        return b.append(r.kept > 8 ? "; ...)" : ")").toString();
    }
}
