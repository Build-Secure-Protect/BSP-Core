package com.mrgregles.bsp_core.relocation;

import com.mrgregles.bsp_core.BSPConfig;
import net.minecraft.server.MinecraftServer;

import javax.annotation.Nullable;
import java.io.IOException;
import java.util.function.Consumer;

/**
 * What an admin does to a move's backup, shared by {@code /bsp relocation restore|forget} and the staff api
 * ({@link com.mrgregles.bsp_core.api.BspRelocation}; RL-15b). Callers check that the sender is an admin.
 */
public final class BackupActions {
    /** An answer: whether it was done (a restore: started) and a sentence for staff. */
    public record Result(boolean ok, String message) {}

    private BackupActions() {}

    /** Starts putting a move back; {@code done} hears the closing sentence when it ends (server thread). */
    public static Result restore(MinecraftServer server, String id, String who, @Nullable Consumer<String> done) {
        int budget = BSPConfig.getOr(BSPConfig.RELOCATION_BLOCKS_PER_TICK, 8192);
        try {
            Restorer.start(server, id, budget, who, r -> {
                RelocationJournal.Restore rep = r.report();
                String line = r.phase() == Restorer.Phase.DONE
                        ? "Restored " + id + ": " + rep.putBack + " put back from the backup, " + rep.movedBack + " moved back, " + rep.entities
                        + " entities, " + rep.landingCleared + " landing positions given back, " + rep.kept + " left as they were" + keptList(rep) + "."
                        : "The restore of " + id + " FAILED (see the server log); both places stay frozen. It can be run again.";
                if (done != null) {
                    done.accept(line);
                }
            });
        } catch (IllegalStateException e) {
            return new Result(false, e.getMessage());
        } catch (IOException e) {
            return new Result(false, "The backup of " + id + " could not be read: " + e.getMessage());
        }
        return new Result(true, "Restoring " + id + "; both places are frozen until it ends.");
    }

    /** Deletes a move's backup; a move that did not finish needs {@code confirm}, as forgetting it lets both places go as they are. */
    public static Result forget(MinecraftServer server, String id, boolean confirm) {
        RelocationJournal j = Backups.journal(server, id);
        if (j == null) {
            return new Result(false, "No backup called " + id + ".");
        }
        if (Backups.active(id)) {
            return new Result(false, "The move " + id + " is running or being restored.");
        }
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
