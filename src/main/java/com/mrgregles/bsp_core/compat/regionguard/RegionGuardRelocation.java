package com.mrgregles.bsp_core.compat.regionguard;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.relocation.Box;
import com.mrgregles.bsp_core.relocation.landing.LandingClaims;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Region Guard's answers for the Base Teleporter (RL-14, Q59): BSP-Core registers a {@code relocation} state flag with Region Guard
 * (allow by default; admins deny it on a region to keep bases from jumping into or out of it), and asks Region Guard's claims round a
 * box. Region Guard is optional and reached lazily; without it {@link LandingClaims} refuses nothing.
 */
public final class RegionGuardRelocation {
    public static final String FLAG = "relocation";
    private static boolean warned;
    @Nullable
    private static Object flag;

    private RegionGuardRelocation() {}

    /** At common set-up: registers the flag and the lookup when Region Guard is installed. */
    public static void init() {
        if (!RegionGuardZones.present()) {
            return;
        }
        try {
            flag = Api.register();
            LandingClaims.set(RegionGuardRelocation::check);
        } catch (LinkageError | RuntimeException e) {
            BSPCore.LOGGER.warn("BSP-Core could not add its relocation flag to Region Guard ({}); claims will not stop a Base Teleporter.", e.toString());
        }
    }

    private static LandingClaims.Answer check(ServerLevel level, Box box, @Nullable UUID owner) {
        try {
            return LandingClaims.judge(level.getServer(), box, owner, Api.claims(level, box), Api.denied(level, box, flag));
        } catch (LinkageError | RuntimeException e) {
            if (!warned) {
                warned = true;
                BSPCore.LOGGER.warn("BSP-Core could not ask Region Guard about claims for a Base Teleporter ({}); allowing.", e.toString());
            }
            return LandingClaims.Answer.NONE;
        }
    }

    /** Touches Region Guard's classes only when it is installed. */
    private static final class Api {
        static Object register() {
            var f = new com.mrgregles.bsp_region_guard.flag.StateFlag(FLAG, com.mrgregles.bsp_region_guard.flag.State.ALLOW, false, null)
                    .describe("BSP-Core", "Deny to keep Base Teleporters from jumping into or out of this region.");
            return com.mrgregles.bsp_region_guard.api.RegionGuardApi.get().regions().registerFlag(f);
        }

        static List<LandingClaims.Claim> claims(ServerLevel level, Box box) {
            var api = com.mrgregles.bsp_region_guard.api.RegionGuardApi.get();
            List<LandingClaims.Claim> out = new ArrayList<>();
            for (var n : api.claims().claimsNear(level, com.mrgregles.bsp_region_guard.api.Cuboid.of(box.min(), box.max()))) {
                if (n.owner() != null && n.bounds() != null) {
                    out.add(new LandingClaims.Claim(n.owner(), n.bounds().min(), n.bounds().max()));
                }
            }
            return out;
        }

        /** A region touching the box says deny, or the world's own rule (with regions' priorities) says deny at the box's middle. */
        static boolean denied(ServerLevel level, Box box, @Nullable Object registered) {
            if (!(registered instanceof com.mrgregles.bsp_region_guard.flag.StateFlag f)) {
                return false;
            }
            var regions = com.mrgregles.bsp_region_guard.api.RegionGuardApi.get().regions();
            BlockPos mid = new BlockPos((box.min().getX() + box.max().getX()) / 2, (box.min().getY() + box.max().getY()) / 2, (box.min().getZ() + box.max().getZ()) / 2);
            if (!regions.allows(level, mid, f, null)) {
                return true;
            }
            var area = com.mrgregles.bsp_region_guard.api.Cuboid.of(box.min(), box.max());
            for (var r : regions.all(level)) {
                String v = r.flags() == null ? null : r.flags().get(FLAG);
                if (v != null && v.equalsIgnoreCase("deny") && r.bounds() != null && r.bounds().intersects(area)) {
                    return true;
                }
            }
            return false;
        }
    }
}
