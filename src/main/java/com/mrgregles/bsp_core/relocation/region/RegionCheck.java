package com.mrgregles.bsp_core.relocation.region;

import com.mrgregles.bsp_core.BSPConfig;
import com.mrgregles.bsp_core.relocation.machine.CoreStructure;
import com.mrgregles.bsp_core.relocation.machine.CoreStructures;
import com.mrgregles.bsp_core.relocation.machine.PartKind;
import com.mrgregles.bsp_core.relocation.machine.RelocationCoreBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * What stops a core's region from jumping as it stands (RL-7): the machine or the count not finished, the core or a part outside the
 * region (Q27: the machine goes with the base), the region over the caps (Q29), too few pylons or a quarter with none (Q67).
 */
public final class RegionCheck {
    public enum Kind { WALKING, COUNTING, UNLOADED, CORE_OUTSIDE, PARTS_OUTSIDE, TOO_WIDE, TOO_MANY, PYLONS_SHORT, QUARTER_EMPTY, DENIED, CLAIMED, FOREIGN_TOTEM, TOO_BIG, NO_LEAVING }

    /** A problem and its number (parts outside, the longest side, blocks counted, pylons short, empty quarters). */
    public record Problem(Kind kind, long value) {}

    private RegionCheck() {}

    public static List<Problem> check(ServerLevel level, BlockPos core) {
        List<Problem> out = new ArrayList<>();
        if (!(level.getBlockEntity(core) instanceof RelocationCoreBlockEntity be)) {
            out.add(new Problem(Kind.WALKING, 0));
            return out;
        }
        Region r = be.region();
        int maxSide = BSPConfig.getOr(BSPConfig.RELOCATION_MAX_SIDE, 256);
        if (r.longestSide() > maxSide) {
            out.add(new Problem(Kind.TOO_WIDE, r.longestSide()));
        }
        if (!r.contains(core, be.facing(), core) || !r.contains(core, be.facing(), core.above())) {
            out.add(new Problem(Kind.CORE_OUTSIDE, 0));
        }
        BlockPos[] bounds = r.bounds(core, be.facing());
        com.mrgregles.bsp_core.relocation.Box box = new com.mrgregles.bsp_core.relocation.Box(level.dimension(), bounds[0], bounds[1]);
        if (box.sizeX() > com.mrgregles.bsp_core.relocation.BlockMover.MAX_SIDE || box.sizeY() > com.mrgregles.bsp_core.relocation.BlockMover.MAX_SIDE
                || box.sizeZ() > com.mrgregles.bsp_core.relocation.BlockMover.MAX_SIDE || box.volume() > com.mrgregles.bsp_core.relocation.BlockMover.MAX_VOLUME) {
            out.add(new Problem(Kind.TOO_BIG, box.volume())); // RL-16 S4: more than one move can carry
        }
        com.mrgregles.bsp_core.relocation.landing.LandingClaims.Answer claims = com.mrgregles.bsp_core.relocation.landing.LandingClaims.check(level, box, be.owner());
        if (claims.denied()) { // RL-14: a region denying relocation holds the base where it stands
            out.add(new Problem(Kind.DENIED, 0));
        }
        if (claims.otherClaims() > 0) { // RL-16 S2: a region may not reach into another team's claim
            out.add(new Problem(Kind.CLAIMED, claims.otherClaims()));
        }
        // Q44's other side (review A5.6): an Anti Totem zone that lets no one teleport out holds a base too
        if (com.mrgregles.bsp_core.zone.ZoneLedger.get(level.getServer()).blockedAnywhere(level, bounds[0], bounds[1], p -> r.contains(core, be.facing(), p),
                com.mrgregles.bsp_core.zone.ZoneLedger.TELEPORT_OUT)) {
            out.add(new Problem(Kind.NO_LEAVING, 0));
        }
        long foreign = 0; // RL-16 S2: nor hold another player's Shatter Totem (one beside it is no matter, owner 2026-12-23: only the landing keeps its distance)
        for (com.mrgregles.bsp_core.api.BspTotems.Placed t : com.mrgregles.bsp_core.api.BspTotems.allPlaced(level.getServer())) {
            if (t.where().dimension().equals(level.dimension()) && r.contains(core, be.facing(), t.where().pos())
                    && (be.owner() == null || !(t.owner().equals(be.owner()) || com.mrgregles.bsp_core.api.BspTeams.sameTeam(level.getServer(), be.owner(), t.owner())))) {
                foreign++;
            }
        }
        if (foreign > 0) {
            out.add(new Problem(Kind.FOREIGN_TOTEM, foreign));
        }
        CoreStructure s = CoreStructures.get(level, core);
        if (s == null) {
            out.add(new Problem(Kind.WALKING, 0));
        } else {
            long outside = 0;
            for (Map.Entry<BlockPos, CoreStructure.Node> e : s.nodes().entrySet()) {
                if (e.getValue().kind() != PartKind.CORE && core.equals(CoreStructures.owner(level, e.getKey())) && !r.contains(core, be.facing(), e.getKey())
                        && !(be.owner() != null && level.getBlockEntity(e.getKey()) instanceof com.mrgregles.bsp_core.relocation.machine.PartBlockEntity p && p.placer() == null)) {
                    outside++; // RL-A9h: one nobody of the team placed only stays behind
                }
            }
            if (outside > 0) {
                out.add(new Problem(Kind.PARTS_OUTSIDE, outside));
            }
        }
        RegionCount c = RegionCounts.get(level, core);
        if (c == null || !c.complete()) {
            out.add(new Problem(c != null && c.waiting() ? Kind.UNLOADED : Kind.COUNTING, c == null ? 0 : c.count()));
            return out;
        }
        if (c.count() > BSPConfig.getOr(BSPConfig.RELOCATION_MAX_BLOCKS, 200_000)) {
            out.add(new Problem(Kind.TOO_MANY, c.count()));
        }
        if (c.canLose() < 0) {
            out.add(new Problem(Kind.PYLONS_SHORT, -c.canLose()));
        }
        if (!c.emptyQuarters().isEmpty()) {
            out.add(new Problem(Kind.QUARTER_EMPTY, c.emptyQuarters().size()));
        }
        return out;
    }
}
