package com.mrgregles.bsp_core.totem;

import com.mrgregles.bsp_core.BSPConfig;
import com.mrgregles.bsp_core.compat.BspMobileBridge;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Server-side index of loaded placed totems, for fast "is this block inside a Fortify aura" checks. */
public final class TotemAuras {
    private static final Map<ResourceKey<Level>, Map<BlockPos, ShatterTotemBlockEntity>> LOADED = new ConcurrentHashMap<>();

    private TotemAuras() {}

    public static void register(ServerLevel level, ShatterTotemBlockEntity totem) {
        LOADED.computeIfAbsent(level.dimension(), k -> new ConcurrentHashMap<>()).put(totem.getBlockPos().immutable(), totem);
    }

    public static void unregister(ServerLevel level, BlockPos pos) {
        Map<BlockPos, ShatterTotemBlockEntity> map = LOADED.get(level.dimension());
        if (map != null) {
            map.remove(pos);
        }
    }

    public static void clear() {
        LOADED.clear();
        PROJECTORS.clear();
    }

    /** Loaded Totem Projectors: while one is projecting, it answers the same questions a placed totem does. */
    private static final Map<ResourceKey<Level>, Map<BlockPos, com.mrgregles.bsp_core.projector.TotemProjectorBlockEntity>> PROJECTORS = new ConcurrentHashMap<>();

    public static void register(ServerLevel level, com.mrgregles.bsp_core.projector.TotemProjectorBlockEntity projector) {
        PROJECTORS.computeIfAbsent(level.dimension(), k -> new ConcurrentHashMap<>()).put(projector.getBlockPos().immutable(), projector);
    }

    public static void unregisterProjector(ServerLevel level, BlockPos pos) {
        var map = PROJECTORS.get(level.dimension());
        if (map != null) {
            map.remove(pos);
        }
    }

    private static java.util.Collection<com.mrgregles.bsp_core.projector.TotemProjectorBlockEntity> projectors(ServerLevel level) {
        var map = PROJECTORS.get(level.dimension());
        return map == null ? java.util.List.of() : map.values();
    }

    /**
     * Highest Fortify level whose radius covers {@code pos}, ignoring totems owned by {@code actor}
     * (owners may work on their own base). 0 if none.
     */
    public static int fortifyLevelAt(ServerLevel level, BlockPos pos, @Nullable UUID actor) {
        BlockPos at = BspMobileBridge.world(level, pos);
        Map<BlockPos, ShatterTotemBlockEntity> map = LOADED.getOrDefault(level.dimension(), Map.of());
        int best = 0;
        for (var projector : projectors(level)) {
            int lvl = projector.isRemoved() ? 0 : projector.level(TotemUpgrades.Buff.FORTIFY);
            if (lvl > best && !(actor != null && projector.isOwner(actor))) {
                int r = TotemUpgrades.Buff.FORTIFY.radius(lvl);
                if (inCube(at, BspMobileBridge.world(level, projector.getBlockPos()), r)) {
                    best = lvl;
                }
            }
        }
        for (ShatterTotemBlockEntity totem : map.values()) {
            if (totem.isRemoved()) {
                continue;
            }
            int lvl = totem.getUpgradeLevel(TotemUpgrades.Buff.FORTIFY);
            if (lvl <= best) {
                continue;
            }
            if (actor != null && totem.isOwner(actor)) {
                continue;
            }
            int r = TotemUpgrades.Buff.FORTIFY.radius(lvl);
            if (inCube(at, BspMobileBridge.world(level, totem.getBlockPos()), r)) {
                best = lvl;
            }
        }
        return best;
    }

    /** One Fortify cube in force: its centre in the world, how far it reaches and its level. */
    public record FortifyCube(BlockPos centre, int radius, int level) {}

    /**
     * Every Fortify cube in force in the level, whoever owns it, or with {@code only} those of the totems they are an owner of: for a
     * question about many blocks at once, so each totem's world position is worked out once.
     */
    public static java.util.List<FortifyCube> fortifyCubes(ServerLevel level, @Nullable UUID only) {
        java.util.List<FortifyCube> out = new java.util.ArrayList<>();
        for (var projector : projectors(level)) {
            int lvl = projector.isRemoved() ? 0 : projector.level(TotemUpgrades.Buff.FORTIFY);
            if (lvl > 0 && (only == null || projector.isOwner(only))) {
                out.add(new FortifyCube(BspMobileBridge.world(level, projector.getBlockPos()), TotemUpgrades.Buff.FORTIFY.radius(lvl), lvl));
            }
        }
        for (ShatterTotemBlockEntity totem : LOADED.getOrDefault(level.dimension(), Map.of()).values()) {
            int lvl = totem.isRemoved() ? 0 : totem.getUpgradeLevel(TotemUpgrades.Buff.FORTIFY);
            if (lvl > 0 && (only == null || totem.isOwner(only))) {
                out.add(new FortifyCube(BspMobileBridge.world(level, totem.getBlockPos()), TotemUpgrades.Buff.FORTIFY.radius(lvl), lvl));
            }
        }
        return out;
    }

    /** The highest level among {@code cubes} covering the block at {@code pos} (its own position, aboard a construct or not); 0 if none. */
    public static int fortifyLevelAt(ServerLevel level, BlockPos pos, java.util.List<FortifyCube> cubes) {
        BlockPos at = BspMobileBridge.world(level, pos);
        int best = 0;
        for (FortifyCube cube : cubes) {
            if (cube.level() > best && inCube(at, cube.centre(), cube.radius())) {
                best = cube.level();
            }
        }
        return best;
    }

    /** Auras are cubes: {@code pos} is covered when it is within {@code r} blocks of the centre on every axis. */
    public static boolean inCube(BlockPos pos, BlockPos centre, int r) {
        return r > 0 && Math.abs(pos.getX() - centre.getX()) <= r && Math.abs(pos.getY() - centre.getY()) <= r && Math.abs(pos.getZ() - centre.getZ()) <= r;
    }

    /** The cube test for an entity, from the centre of the aura's block in the world ({@link BspMobileBridge#centre}). */
    public static boolean inCube(net.minecraft.world.entity.Entity e, double cx, double cy, double cz, int r) {
        if (r <= 0) {
            return false;
        }
        net.minecraft.world.phys.Vec3 at = BspMobileBridge.position(e);
        return Math.abs(at.x - cx) <= r + 0.5 && Math.abs(at.y - cy) <= r + 0.5 && Math.abs(at.z - cz) <= r + 0.5;
    }

    /** Never below {@code limits.minIntruderMiningSpeed}: blocks around a totem must always stay breakable. */
    public static double breakSpeedMultiplier(int fortifyLevel) {
        return Math.max(BSPConfig.MIN_INTRUDER_MINING_SPEED.get(), BSPConfig.levelValue(BSPConfig.FORTIFY_BREAK_SPEED.get(), fortifyLevel, 1.0));
    }

    /**
     * What Fortify does to the speed {@code actor} breaks the block at {@code pos} with: 1 where no Fortify covers it, for an owner of the
     * totem, and while {@code online} (the same player, if they are here) is under Siege.
     */
    public static double breakSpeedMultiplier(ServerLevel level, BlockPos pos, UUID actor, @Nullable net.minecraft.world.entity.player.Player online) {
        int lvl = fortifyLevelAt(level, pos, actor);
        return lvl <= 0 || online != null && Siege.active(online) ? 1.0 : breakSpeedMultiplier(lvl);
    }

    /** Whether a loaded totem or Projector has a Ward over {@code pos} that takes {@code player} for an intruder. */
    public static boolean isWardIntruder(ServerLevel level, BlockPos pos, UUID player) {
        BlockPos at = BspMobileBridge.world(level, pos);
        for (var projector : projectors(level)) {
            int r = projector.isRemoved() ? 0 : TotemUpgrades.Buff.WARD.reach(projector.level(TotemUpgrades.Buff.WARD));
            if (r > 0 && projector.isWardIntruder(player) && inCube(at, BspMobileBridge.world(level, projector.getBlockPos()), r)) {
                return true;
            }
        }
        for (ShatterTotemBlockEntity totem : LOADED.getOrDefault(level.dimension(), Map.of()).values()) {
            int r = totem.isRemoved() ? 0 : TotemUpgrades.Buff.WARD.reach(totem.getUpgradeLevel(TotemUpgrades.Buff.WARD));
            if (r > 0 && totem.isWardIntruder(player) && inCube(at, BspMobileBridge.world(level, totem.getBlockPos()), r)) {
                return true;
            }
        }
        return false;
    }

    /** Highest level of a ranged base upgrade (Sanctuary, Overclock, ...) whose reach covers {@code pos}; 0 if none. */
    public static int levelInReach(ServerLevel level, BlockPos pos, TotemUpgrades.Buff buff) {
        BlockPos at = BspMobileBridge.world(level, pos);
        Map<BlockPos, ShatterTotemBlockEntity> map = LOADED.getOrDefault(level.dimension(), Map.of());
        int best = 0;
        for (var projector : projectors(level)) {
            int lvl = projector.isRemoved() ? 0 : projector.level(buff);
            if (lvl > best) {
                int r = buff.reach(lvl);
                if (inCube(at, BspMobileBridge.world(level, projector.getBlockPos()), r)) {
                    best = lvl;
                }
            }
        }
        for (ShatterTotemBlockEntity totem : map.values()) {
            int lvl = totem.isRemoved() ? 0 : totem.getUpgradeLevel(buff);
            if (lvl > best) {
                int r = buff.reach(lvl);
                if (inCube(at, BspMobileBridge.world(level, totem.getBlockPos()), r)) {
                    best = lvl;
                }
            }
        }
        return best;
    }

    /** Every loaded, projecting Projector whose reach for {@code buff} covers {@code pos}. */
    public static java.util.List<com.mrgregles.bsp_core.projector.TotemProjectorBlockEntity> projectorsCovering(ServerLevel level, BlockPos pos, TotemUpgrades.Buff buff) {
        BlockPos at = BspMobileBridge.world(level, pos);
        java.util.List<com.mrgregles.bsp_core.projector.TotemProjectorBlockEntity> out = new java.util.ArrayList<>();
        for (var projector : projectors(level)) {
            int lvl = projector.isRemoved() ? 0 : projector.level(buff);
            if (lvl > 0 && inCube(at, BspMobileBridge.world(level, projector.getBlockPos()), buff.reach(lvl))) {
                out.add(projector);
            }
        }
        return out;
    }

    /** Every loaded placed totem whose reach for {@code buff} covers {@code pos}. */
    public static java.util.List<ShatterTotemBlockEntity> totemsCovering(ServerLevel level, BlockPos pos, TotemUpgrades.Buff buff) {
        BlockPos at = BspMobileBridge.world(level, pos);
        java.util.List<ShatterTotemBlockEntity> out = new java.util.ArrayList<>();
        for (ShatterTotemBlockEntity totem : LOADED.getOrDefault(level.dimension(), Map.of()).values()) {
            int lvl = totem.isRemoved() ? 0 : totem.getUpgradeLevel(buff);
            if (lvl > 0 && inCube(at, BspMobileBridge.world(level, totem.getBlockPos()), buff.reach(lvl))) {
                out.add(totem);
            }
        }
        return out;
    }

    /**
     * Overclock's scale at a level: how many times stronger a Plasma Injector's speed-up is when the plasma comes from a totem with
     * that Overclock (1.0 at level 0, 2.0 at the top level by default). It travels with the plasma, not by distance: see
     * {@link com.mrgregles.bsp_core.plasma.PlasmaBoost#apply}.
     */
    public static double overclockScale(int level) {
        return level <= 0 ? 1.0 : 1.0 + BSPConfig.levelValue(BSPConfig.OVERCLOCK_BONUS.get(), level, 0.0);
    }

    public static double explosionProtection(int fortifyLevel) {
        return BSPConfig.levelValue(BSPConfig.FORTIFY_EXPLOSION_PROTECTION.get(), fortifyLevel, 0.0);
    }
}
