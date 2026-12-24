package com.mrgregles.bsp_core.relocation.landing;

import com.mrgregles.bsp_core.api.BspTeams;
import com.mrgregles.bsp_core.relocation.Box;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

import javax.annotation.Nullable;
import java.util.List;
import java.util.UUID;

/**
 * What land claims and regions say about a Base Teleporter's boxes (Q44, Q45, Q59; RL-14): a landing may not touch another team's
 * claim, and no region may deny relocation where the base stands or where it lands. Region Guard answers on servers that have it
 * ({@link com.mrgregles.bsp_core.compat.regionguard.RegionGuardRelocation}); without it nothing is refused. Claims do not move with a base,
 * so the screen warns when a landing lies outside the team's own claims.
 */
public final class LandingClaims {
    /**
     * The answer for one box: how many other teams' claims it touches, whether a region denies relocation there, and whether the
     * owner's team claims the whole of it (null when nobody keeps claims on this server).
     */
    public record Answer(int otherClaims, boolean denied, @Nullable Boolean insideOwn) {
        public static final Answer NONE = new Answer(0, false, null);
    }

    public interface Lookup {
        Answer check(ServerLevel level, Box box, @Nullable UUID owner);
    }

    /** A claim as far as a landing cares: its owner and its corners. */
    public record Claim(UUID owner, BlockPos min, BlockPos max) {
        boolean touches(Box b) {
            return min.getX() <= b.max().getX() && max.getX() >= b.min().getX() && min.getY() <= b.max().getY() && max.getY() >= b.min().getY()
                    && min.getZ() <= b.max().getZ() && max.getZ() >= b.min().getZ();
        }

        boolean holds(Box b) {
            return min.getX() <= b.min().getX() && max.getX() >= b.max().getX() && min.getY() <= b.min().getY() && max.getY() >= b.max().getY()
                    && min.getZ() <= b.min().getZ() && max.getZ() >= b.max().getZ();
        }
    }

    @Nullable
    private static Lookup lookup;

    private LandingClaims() {}

    /** Region Guard's lookup at start-up; GameTests put in their own and put the old one back. */
    public static void set(@Nullable Lookup l) {
        lookup = l;
    }

    @Nullable
    public static Lookup get() {
        return lookup;
    }

    public static Answer check(ServerLevel level, Box box, @Nullable UUID owner) {
        return lookup == null ? Answer.NONE : lookup.check(level, box, owner);
    }

    /**
     * Judges a box against the claims round it: the claims of anyone not the owner and not on the owner's team count against it; the
     * owner's team holds it when one of its claims holds the whole box. {@code denied} is passed through.
     */
    public static Answer judge(MinecraftServer server, Box box, @Nullable UUID owner, List<Claim> claims, boolean denied) {
        int others = 0;
        boolean own = false;
        for (Claim c : claims) {
            if (!c.touches(box)) {
                continue;
            }
            boolean ours = owner != null && (owner.equals(c.owner()) || BspTeams.sameTeam(server, owner, c.owner()));
            if (!ours) {
                others++;
            } else if (c.holds(box)) {
                own = true;
            }
        }
        return new Answer(others, denied, own);
    }
}
