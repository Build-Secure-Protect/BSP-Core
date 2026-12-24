package com.mrgregles.bsp_core.relocation;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.village.poi.PoiManager;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Predicate;

/**
 * Claims on points of interest (a villager's bed and workstation, a bell's meetings, a bee's hive) follow a move (Completion Plan
 * RL-A3, gap G3). The engine's raw block writes make a fresh point of interest at the landing with every ticket free; the claims read
 * at the old place are taken again there, so the moved villagers keep what is theirs and no stranger takes it.
 */
public final class PoiClaims {
    private PoiClaims() {}

    /** How many tickets are taken at each point of interest in {@code box} ({@code inside} null: all of it). */
    public static Map<BlockPos, Integer> read(ServerLevel level, Box box, @javax.annotation.Nullable Predicate<BlockPos> inside) {
        Map<BlockPos, Integer> taken = new LinkedHashMap<>();
        BlockPos centre = new BlockPos((box.min().getX() + box.max().getX()) / 2, 0, (box.min().getZ() + box.max().getZ()) / 2);
        int radius = Math.max(box.sizeX(), box.sizeZ()) / 2 + 2;
        level.getPoiManager().getInSquare(t -> true, centre, radius, PoiManager.Occupancy.ANY)
                .filter(r -> box.contains(r.getPos()) && (inside == null || inside.test(r.getPos())))
                .forEach(r -> {
                    int n = r.getPoiType().value().maxTickets() - r.getFreeTickets();
                    if (n > 0) {
                        taken.put(r.getPos().immutable(), n);
                    }
                });
        return taken;
    }

    /** Takes the same tickets again where each point of interest is now ({@code where}), in {@code level}. */
    public static void apply(ServerLevel level, Map<BlockPos, Integer> taken, java.util.function.Function<BlockPos, BlockPos> where) {
        for (Map.Entry<BlockPos, Integer> e : taken.entrySet()) {
            BlockPos to = where.apply(e.getKey());
            for (int i = 0; i < e.getValue(); i++) {
                if (level.getPoiManager().take(t -> true, (t, p) -> p.equals(to), to, 1).isEmpty()) {
                    break;
                }
            }
        }
    }

    /**
     * RL-A7c: takes tickets at each point of interest until as many are taken as {@code want} says (from a journal: {x, y, z, taken}),
     * never more, so claims that are still in place are not taken twice.
     */
    public static void topUp(ServerLevel level, java.util.List<int[]> want) {
        for (int[] w : want) {
            if (w == null || w.length != 4) {
                continue;
            }
            BlockPos at = new BlockPos(w[0], w[1], w[2]);
            var rec = level.getPoiManager().getInSquare(t -> true, at, 0, PoiManager.Occupancy.ANY).filter(r -> r.getPos().equals(at)).findFirst();
            if (rec.isEmpty()) {
                continue;
            }
            int taken = rec.get().getPoiType().value().maxTickets() - rec.get().getFreeTickets();
            for (int i = taken; i < w[3]; i++) {
                if (level.getPoiManager().take(t -> true, (t, p) -> p.equals(at), at, 1).isEmpty()) {
                    break;
                }
            }
        }
    }

    /** RL-A7c: {@code taken} as a journal keeps it. */
    public static java.util.List<int[]> encode(Map<BlockPos, Integer> taken) {
        java.util.List<int[]> out = new java.util.ArrayList<>();
        taken.forEach((p, n) -> out.add(new int[]{p.getX(), p.getY(), p.getZ(), n}));
        return out;
    }
}
