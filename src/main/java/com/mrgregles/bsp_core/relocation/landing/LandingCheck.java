package com.mrgregles.bsp_core.relocation.landing;

import com.mrgregles.bsp_core.BSPConfig;
import com.mrgregles.bsp_core.api.BspTeams;
import com.mrgregles.bsp_core.api.BspTotems;
import com.mrgregles.bsp_core.api.BspZones;
import com.mrgregles.bsp_core.registry.ModBlocks;
import com.mrgregles.bsp_core.relocation.Box;
import com.mrgregles.bsp_core.relocation.ChunkHold;
import com.mrgregles.bsp_core.relocation.compat.BspCoreHandler;
import com.mrgregles.bsp_core.relocation.machine.CoreStructure;
import com.mrgregles.bsp_core.relocation.machine.UpgradeChipItem;
import com.mrgregles.bsp_core.relocation.region.Region;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Whether a core's region may land on one of its team's beacons (RL-8): the landing is the region moved so the core stands where the
 * beacon stood (Q40). Done in steps over ticks so the server never waits: first the landing's chunks are looked up on disk, and a
 * landing whose land was never made stops there without making it (Q46); then those chunks are held loaded, the landing is read a
 * column at a time for blocks in the way (Q43, Q45 with the Overwrite Upgrade) and places a base may not land (Q44); last, steals and
 * other players' totems nearby.
 */
public final class LandingCheck {
    public enum Kind { NO_BEACON, WRONG_WORLD, OUT_OF_RANGE, OVERLAP, UNGENERATED, BLOCKED, OVERWRITE_REFUSED, ZONE, CLAIM, STEAL_NEAR, TOTEM_NEAR, DENIED, NOT_TEAMS, OUT_OF_WORLD, BORDER }

    /** Where a landing stops, and why. */
    public enum Phase { DISK, LOAD, SCAN, DONE }

    /** No foreign totem may stand within this many blocks of the landing (Q44). */
    public static final int TOTEM_DISTANCE = 48;
    /** Blocked spots kept for the outline. */
    public static final int KEEP = 4096;

    public final BlockPos core;
    public final GlobalPos beacon;
    private final ServerLevel from;
    @Nullable
    private final ServerLevel to;
    private final Region region;
    private final Direction facing;
    private final boolean overwrite;
    @Nullable
    private final UUID owner;
    private final Map<Kind, Long> problems = new EnumMap<>(Kind.class);
    private final List<BlockPos> blocked = new ArrayList<>();
    /** The landing's chunks that are not loaded, each looked up on disk. */
    private final java.util.Map<ChunkPos, CompletableFuture<Optional<CompoundTag>>> disk = new java.util.LinkedHashMap<>();
    @Nullable
    private ChunkHold hold;
    private Phase phase = Phase.DISK;
    private int column;

    LandingCheck(ServerLevel from, BlockPos core, Region region, Direction facing, @Nullable UUID owner, @Nullable CoreStructure machine, GlobalPos beacon) {
        this.from = from;
        this.core = core.immutable();
        this.region = region;
        this.facing = facing;
        this.owner = owner;
        this.beacon = beacon;
        this.overwrite = machine != null && machine.bays(from, UpgradeChipItem.Family.OVERWRITE) > 0;
        this.to = from.getServer().getLevel(beacon.dimension());
        if (to == null || !BSPConfig.isDimensionAllowed(beacon.dimension().location())) {
            problems.put(Kind.WRONG_WORLD, 0L);
            phase = Phase.DONE;
            return;
        }
        BeaconLedger.Beacon entry = BeaconLedger.get(from.getServer()).at(beacon);
        if (entry == null) {
            problems.put(Kind.NO_BEACON, 0L);
            phase = Phase.DONE;
            return;
        }
        // RL-16 S7: the beacon must still be the team's (its placer left the team, or another team placed one on the same spot)
        if (owner != null && !(owner.equals(entry.placer()) || com.mrgregles.bsp_core.api.BspTeams.sameTeam(from.getServer(), owner, entry.placer()))) {
            problems.put(Kind.NOT_TEAMS, 0L);
            phase = Phase.DONE;
            return;
        }
        Box land = landingBox();
        if (to.isOutsideBuildHeight(land.min().getY()) || to.isOutsideBuildHeight(land.max().getY())) {
            problems.put(Kind.OUT_OF_WORLD, 0L); // RL-16 S4: part of the base would stand above or below the world
            phase = Phase.DONE;
            return;
        }
        // review A5.2: past the world border nobody can reach, break or use anything
        if (!to.getWorldBorder().isWithinBounds(land.min()) || !to.getWorldBorder().isWithinBounds(land.max())) {
            problems.put(Kind.BORDER, 0L);
            phase = Phase.DONE;
            return;
        }
        long d = (long) Math.ceil(distance(GlobalPos.of(from.dimension(), core), beacon));
        if (d > range(from, machine)) {
            problems.put(Kind.OUT_OF_RANGE, d);
        }
        if (to == from && landingBox().intersects(regionBox(from.dimension(), core))) {
            problems.put(Kind.OVERLAP, 0L);
        }
        for (ChunkPos cp : chunks()) {
            if (!inMemory(cp)) {
                disk.put(cp, to.getChunkSource().chunkMap.read(cp));
            }
        }
    }

    /** {@code ChunkMap}'s chunks being loaded or kept, and those let go but not yet saved: neither is asked by {@code getChunkNow}. */
    private static final java.lang.reflect.Field KEPT = net.minecraftforge.fml.util.ObfuscationReflectionHelper.findField(
            net.minecraft.server.level.ChunkMap.class, "f_140129_"), LET_GO = net.minecraftforge.fml.util.ObfuscationReflectionHelper.findField(
            net.minecraft.server.level.ChunkMap.class, "f_140131_");

    /**
     * Whether the chunk stands whole in memory. A chunk let go a moment ago is no longer loaded, and is saved only when the server
     * finds the time (seconds, on a busy one): until then only these maps know it is made land.
     */
    private boolean inMemory(ChunkPos cp) {
        if (to.getChunkSource().getChunkNow(cp.x, cp.z) != null) {
            return true;
        }
        try {
            for (java.lang.reflect.Field f : new java.lang.reflect.Field[]{KEPT, LET_GO}) {
                var holder = (net.minecraft.server.level.ChunkHolder) ((it.unimi.dsi.fastutil.longs.Long2ObjectMap<?>) f.get(to.getChunkSource().chunkMap)).get(cp.toLong());
                var chunk = holder == null ? null : holder.getLastAvailable();
                if (chunk != null && chunk.getStatus().isOrAfter(net.minecraft.world.level.chunk.ChunkStatus.FULL)) {
                    return true;
                }
            }
            return false;
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The range of a core: the base range plus each Range Upgrade's share, up to the cap (Q70; one Range Upgrade per bay, Q76). */
    public static int range(ServerLevel level, @Nullable CoreStructure machine) {
        int ups = machine == null ? 0 : machine.bays(level, UpgradeChipItem.Family.RANGE);
        long r = (long) BSPConfig.getOr(BSPConfig.RELOCATION_BASE_RANGE, 500) + (long) ups * BSPConfig.getOr(BSPConfig.RELOCATION_RANGE_PER_UPGRADE, 500);
        return (int) Math.min(r, BSPConfig.getOr(BSPConfig.RELOCATION_RANGE_CAP, 5000));
    }

    /** Straight-line distance, in overworld blocks: a place in the Nether counts its x and z times 8, like a portal (Q70). */
    public static double distance(GlobalPos a, GlobalPos b) {
        double ka = a.dimension() == Level.NETHER ? 8 : 1, kb = b.dimension() == Level.NETHER ? 8 : 1;
        double dx = a.pos().getX() * ka - b.pos().getX() * kb, dy = a.pos().getY() - b.pos().getY(), dz = a.pos().getZ() * ka - b.pos().getZ() * kb;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    private Box regionBox(net.minecraft.resources.ResourceKey<Level> dim, BlockPos at) {
        BlockPos[] b = region.bounds(at, facing);
        return new Box(dim, b[0], b[1]);
    }

    /** The landing's bounds: the region's, with the core where the beacon stands. */
    public Box landingBox() {
        return regionBox(beacon.dimension(), beacon.pos());
    }

    private List<ChunkPos> chunks() {
        // RL-16 S14: with the block round it that a charge holds too, so holding the landing never makes new land at its edge
        Box l = landingBox();
        Box b = new Box(l.dimension(), l.min().offset(-1, 0, -1), l.max().offset(1, 0, 1));
        // RL-A6d: and the ring of chunks round those, which a hold's ticket (ChunkHold, radius 1) loads whole too
        List<ChunkPos> out = new ArrayList<>();
        for (int cx = (b.min().getX() >> 4) - 1; cx <= (b.max().getX() >> 4) + 1; cx++) {
            for (int cz = (b.min().getZ() >> 4) - 1; cz <= (b.max().getZ() >> 4) + 1; cz++) {
                out.add(new ChunkPos(cx, cz));
            }
        }
        return out;
    }

    public Phase phase() {
        return phase;
    }

    public boolean done() {
        return phase == Phase.DONE;
    }

    /** What stops the landing, each with its number (blocks, chunks, distance, totems); empty when it may land. */
    public Map<Kind, Long> problems() {
        return problems;
    }

    /** Spots in the way (up to {@link #KEEP}), for the outline. */
    public List<BlockPos> blocked() {
        return blocked;
    }

    public boolean overwrite() {
        return overwrite;
    }

    private void add(Kind k, BlockPos p) {
        problems.merge(k, 1L, Long::sum);
        if (blocked.size() < KEEP) {
            blocked.add(p.immutable());
        }
    }

    /** Runs the whole check at once (RL-16 S6): for a landing whose chunks are all loaded already, as a charge holds them. */
    public void finishNow() {
        for (int i = 0; i < 8 && !done(); i++) {
            step(Integer.MAX_VALUE);
        }
    }

    /** Takes the next step, reading up to {@code budget} blocks; returns how many it used. */
    int step(int budget) {
        switch (phase) {
            case DISK -> {
                for (CompletableFuture<Optional<CompoundTag>> f : disk.values()) {
                    if (!f.isDone()) {
                        return 1;
                    }
                }
                // a chunk saved part-made (only its structures planned) is not land yet either; one loaded since is
                disk.entrySet().removeIf(e -> inMemory(e.getKey())
                        || e.getValue().getNow(Optional.empty()).filter(t -> t.getString("Status").endsWith("full")).isPresent());
                if (!disk.isEmpty()) {
                    problems.put(Kind.UNGENERATED, (long) disk.size());
                    phase = Phase.DONE;
                    return 1;
                }
                hold = new ChunkHold(to);
                hold.add(landingBox());
                phase = Phase.LOAD;
                return 1;
            }
            case LOAD -> {
                if (!hold.ready()) {
                    return 1;
                }
                if (!(to.getBlockState(beacon.pos()).getBlock() instanceof LandingBeaconBlock)) {
                    BeaconLedger.get(to.getServer()).remove(beacon.dimension(), beacon.pos());
                    problems.put(Kind.NO_BEACON, 0L);
                    finish();
                    return 1;
                }
                phase = Phase.SCAN;
                return 1;
            }
            case SCAN -> {
                int used = 0, total = region.nx() * region.nz();
                while (column < total && used < budget) {
                    int i = column / region.nz(), k = column % region.nz();
                    int[] r = region.run(i, k);
                    if (r != null) {
                        for (int j = r[0]; j <= r[1]; j++) {
                            look(region.world(beacon.pos(), facing, i, j, k));
                        }
                        used += r[1] - r[0] + 1;
                    }
                    column++;
                    used++;
                }
                if (column >= total) {
                    near();
                    finish();
                }
                return Math.max(used, 1);
            }
            default -> {
                return 1;
            }
        }
    }

    private void look(BlockPos p) {
        BlockState s = to.getBlockState(p);
        if (!p.equals(beacon.pos()) && !clear(s)) {
            if (!overwrite) {
                add(Kind.BLOCKED, p);
            } else if (refusesOverwrite(to, p, s)) {
                add(Kind.OVERWRITE_REFUSED, p);
            }
        }
        if (BspZones.isBlocked(to, p, BspZones.TELEPORT_IN) || keptOut(p)) {
            add(Kind.ZONE, p);
        }
    }

    /** Whether a zone there keeps out the block of the base that would land at {@code p}, as it keeps players from placing it (review A5.6). */
    private boolean keptOut(BlockPos p) {
        BlockPos home = p.subtract(beacon.pos()).offset(core);
        if (!from.isLoaded(home)) {
            return false;
        }
        ResourceLocation id = ForgeRegistries.BLOCKS.getKey(from.getBlockState(home).getBlock());
        return id != null && id.getNamespace().equals(com.mrgregles.bsp_core.BSPCore.MODID)
                && BspZones.isBlocked(to, p, id.getPath().equals("shatter_totem") ? BspZones.TOTEM_PLACE : id.getPath());
    }

    /** Q43: air, or anything a placed block replaces anyway (grass, flowers, snow layers, water, lava). */
    public static boolean clear(BlockState s) {
        return s.isAir() || s.canBeReplaced();
    }

    /**
     * Q45: what the Overwrite Upgrade still will not replace: a Shatter Totem, a Decoy, an Anti-Totem block, an MFFS field or
     * projector, any block that keeps data (chests, machines, signs, beds), or one nothing can break (bedrock, barriers; review A5.1).
     */
    public static boolean refusesOverwrite(ServerLevel level, BlockPos p, BlockState s) {
        if (s.hasBlockEntity() || BspTotems.isTotem(s) || s.is(ModBlocks.ANTI_TOTEM.get()) || s.is(ModBlocks.DECOY_TOTEM.get()) || s.is(ModBlocks.DECOY_POWER_BASE.get())
                || com.mrgregles.bsp_core.relocation.RelocationHandlers.nothingBreaks(s)) {
            return true;
        }
        ResourceLocation id = ForgeRegistries.BLOCKS.getKey(s.getBlock());
        return id != null && id.getNamespace().equals("mffs");
    }

    /** Q44: no running steal within {@link BspCoreHandler#STEAL_DISTANCE} blocks, no other player's totem within {@link #TOTEM_DISTANCE}. */
    /** Whether the owner's team claims the whole landing: null when nobody keeps claims here (RL-14: claims do not move with a base). */
    @Nullable
    public Boolean insideOwnClaim() {
        return insideOwn;
    }

    @Nullable
    private Boolean insideOwn;

    private void near() {
        Box b = landingBox();
        LandingClaims.Answer claims = LandingClaims.check(to, b, owner);
        if (claims.otherClaims() > 0) {
            problems.put(Kind.CLAIM, (long) claims.otherClaims());
        }
        if (claims.denied()) {
            problems.put(Kind.DENIED, 0L);
        }
        insideOwn = claims.insideOwn();
        for (BspTotems.StealAnywhere s : BspTotems.stealsAnywhere(to.getServer())) {
            if (s.local() && s.dimension().equals(to.dimension()) && gap(b, s.pos()) <= BspCoreHandler.STEAL_DISTANCE) {
                problems.put(Kind.STEAL_NEAR, 1L);
                break;
            }
        }
        long totems = 0;
        for (BspTotems.Placed t : BspTotems.allPlaced(to.getServer())) {
            if (t.where().dimension().equals(to.dimension()) && gap(b, com.mrgregles.bsp_core.compat.BspMobileBridge.world(to, t.where().pos())) <= TOTEM_DISTANCE
                    && (owner == null || !(t.owner().equals(owner) || BspTeams.sameTeam(to.getServer(), owner, t.owner())))) {
                totems++;
            }
        }
        if (totems > 0) {
            problems.put(Kind.TOTEM_NEAR, totems);
        }
    }

    /** Straight-line distance from {@code p} to the nearest point of {@code b} (0 inside). */
    public static double gap(Box b, BlockPos p) {
        double dx = Math.max(0, Math.max(b.min().getX() - p.getX(), p.getX() - b.max().getX()));
        double dy = Math.max(0, Math.max(b.min().getY() - p.getY(), p.getY() - b.max().getY()));
        double dz = Math.max(0, Math.max(b.min().getZ() - p.getZ(), p.getZ() - b.max().getZ()));
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    private void finish() {
        if (hold != null) {
            hold.release();
            hold = null;
        }
        phase = Phase.DONE;
    }

    /** Stops the check and lets go of what it held. */
    void cancel() {
        finish();
    }
}
