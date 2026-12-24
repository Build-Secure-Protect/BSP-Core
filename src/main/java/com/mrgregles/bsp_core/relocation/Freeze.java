package com.mrgregles.bsp_core.relocation;

import com.mrgregles.bsp_core.BSPCore;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.piston.PistonStructureResolver;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.event.entity.living.LivingDestroyBlockEvent;
import net.minecraftforge.event.entity.player.FillBucketEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.event.level.PistonEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Boxes held by a move in progress (both the old place and the landing). Inside them nothing may be broken, placed, used or blown
 * up, no piston may push or pull a block into or out of them, and no fluid may make a block there, until the move lets go.
 * Server thread only.
 */
@Mod.EventBusSubscriber(modid = BSPCore.MODID)
public final class Freeze {
    /** A box held, and the relocation id holding it. */
    private record Hold(String owner, Box box) {}

    private static final List<Hold> HELD = new ArrayList<>();

    private Freeze() {}

    /** Holds {@code box} for the relocation {@code owner} (once: holding the same box again for the same owner does nothing). */
    static void hold(String owner, Box box) {
        Hold h = new Hold(owner, box);
        if (!HELD.contains(h)) {
            HELD.add(h);
        }
    }

    /** Lets go of every box {@code owner} (a relocation id) holds. */
    public static void release(String owner) {
        HELD.removeIf(h -> h.owner().equals(owner));
    }

    /** The server stopped: nothing is held any more (a single player may open another world next). */
    @SubscribeEvent
    public static void onServerStopped(net.minecraftforge.event.server.ServerStoppedEvent event) {
        HELD.clear();
    }

    /** Whether {@code owner} (a relocation id) holds anything. */
    public static boolean holds(String owner) {
        for (Hold h : HELD) {
            if (h.owner().equals(owner)) {
                return true;
            }
        }
        return false;
    }

    /**
     * The relocations (ids) whose move or restore is working now, with how deep: their own changes (and the handlers' they call) pass
     * the guard in their own held boxes only (RL-A9d, review A1.7: one shared count let a working move change another's held place).
     */
    private static final java.util.Map<String, Integer> WORKING = new java.util.HashMap<>();

    /** Runs {@code r} as the move engine's own work for relocation {@code owner}: block changes in its held boxes are allowed (RL-16 S9). */
    public static void asWork(String owner, Runnable r) {
        WORKING.merge(owner, 1, Integer::sum);
        try {
            r.run();
        } finally {
            WORKING.computeIfPresent(owner, (k, v) -> v <= 1 ? null : v - 1);
        }
    }

    /**
     * Whether a change at {@code pos} must be refused (RL-16 S9): a move holds it and the change is not the move's own. Anything that
     * changes a block (fluids, fire, explosions, mobs, dispensers, other mods) passes through the guard in {@code LevelChunk.setBlockState}.
     */
    public static boolean guards(LevelAccessor level, BlockPos pos) {
        if (HELD.isEmpty() || !(level instanceof Level l) || l.isClientSide()) {
            return false;
        }
        for (Hold h : HELD) {
            if (h.box().contains(l.dimension(), pos) && !WORKING.containsKey(h.owner())) {
                return true;
            }
        }
        return false;
    }

    /** The id of a relocation holding {@code pos} that is not working now (its place may not change), or null. */
    @Nullable
    private static String guardedBy(LevelAccessor level, BlockPos pos) {
        if (HELD.isEmpty() || !(level instanceof Level l) || l.isClientSide()) {
            return null;
        }
        for (Hold h : HELD) {
            if (h.box().contains(l.dimension(), pos) && !WORKING.containsKey(h.owner())) {
                return h.owner();
            }
        }
        return null;
    }

    private static BlockPos at(net.minecraft.world.entity.Entity e) {
        return e instanceof net.minecraft.world.entity.decoration.HangingEntity h ? h.getPos() : e.blockPosition();
    }

    /** RL-A9f (review A1.2): whether {@code e} (with its riders) waits, standing in a held place. Players never do. */
    public static boolean holdsStill(net.minecraft.world.entity.Entity e) {
        return !HELD.isEmpty() && !(e instanceof net.minecraft.world.entity.player.Player) && guards(e.level(), at(e));
    }

    /** RL-A9d (review A2.1): no player attacks an entity in a held place (a cart, a frame, a stand, a mob). */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onAttackEntity(net.minecraftforge.event.entity.player.AttackEntityEvent event) {
        if (guards(event.getTarget().level(), at(event.getTarget()))) {
            event.setCanceled(true);
        }
    }

    /** RL-A9d: no player uses an entity in a held place (opens a chested mob or cart, rides away, takes from a frame or stand). */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onUseEntity(PlayerInteractEvent.EntityInteract event) {
        if (guards(event.getTarget().level(), at(event.getTarget()))) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onUseEntityAt(PlayerInteractEvent.EntityInteractSpecific event) {
        if (guards(event.getTarget().level(), at(event.getTarget()))) {
            event.setCanceled(true);
        }
    }

    /** RL-A9d: a living thing in a held place takes no harm (from mobs, fire, lava, falls). */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onHurt(net.minecraftforge.event.entity.living.LivingAttackEvent event) {
        if (guards(event.getEntity().level(), at(event.getEntity()))) {
            event.setCanceled(true);
        }
    }

    /**
     * RL-A9d (review A2.1): a carried entity that is killed or removed in a held place while its move waits for a restore is gone for
     * good: the journal notes it, and the restore makes again only entities lost to a crash, never one that died while held.
     */
    @SubscribeEvent
    public static void onEntityGone(net.minecraftforge.event.entity.EntityLeaveLevelEvent event) {
        net.minecraft.world.entity.Entity e = event.getEntity();
        if (HELD.isEmpty() || e.level().isClientSide() || e.getRemovalReason() == null || !e.getRemovalReason().shouldDestroy()) {
            return;
        }
        String owner = guardedBy(e.level(), at(e));
        if (owner == null || !(e.level() instanceof net.minecraft.server.level.ServerLevel sl)) {
            return;
        }
        // RL-A9 (loose end of RL-A9e): a move or restore still running writes its own copy of the journal: noted there, or its next step
        // would write over the note
        BlockMover mover = BlockMover.runningId(owner);
        Restorer restorer = Restorer.runningId(owner);
        RelocationJournal j = mover != null ? mover.journal() : restorer != null ? restorer.journal() : Backups.journal(sl.getServer(), owner);
        if (j == null || j.entityIds == null || !j.entityIds.contains(e.getUUID().toString())) {
            return;
        }
        if (j.destroyedIds == null) {
            j.destroyedIds = new ArrayList<>();
        }
        if (!j.destroyedIds.contains(e.getUUID().toString())) {
            j.destroyedIds.add(e.getUUID().toString());
            Backups.writeJournalOrLog(sl.getServer(), j);
        }
    }

    /** Endermen near a held box may not take blocks (their taking would duplicate the block: RL-16 S9). */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onGriefing(net.minecraftforge.event.entity.EntityMobGriefingEvent event) {
        if (HELD.isEmpty() || !(event.getEntity() instanceof net.minecraft.world.entity.monster.EnderMan e) || e.level().isClientSide()) {
            return;
        }
        for (Hold h : HELD) {
            if (h.box().dimension().equals(e.level().dimension()) && h.box().aabb().inflate(4).contains(e.position())) {
                event.setResult(net.minecraftforge.eventbus.api.Event.Result.DENY);
                return;
            }
        }
    }

    /** A projectile hitting a held block stops there with no effect (no TNT primed, no pot or chorus broken: RL-16 S9). */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onProjectile(net.minecraftforge.event.entity.ProjectileImpactEvent event) {
        if (!HELD.isEmpty() && event.getRayTraceResult() instanceof net.minecraft.world.phys.BlockHitResult hit
                && isFrozen(event.getProjectile().level(), hit.getBlockPos())) {
            event.setImpactResult(net.minecraftforge.event.entity.ProjectileImpactEvent.ImpactResult.STOP_AT_CURRENT_NO_DAMAGE);
        }
        // RL-A9d: nor does it hit an entity in a held place (a cart or a frame broken from outside)
        if (!HELD.isEmpty() && event.getRayTraceResult() instanceof net.minecraft.world.phys.EntityHitResult hit
                && guards(hit.getEntity().level(), at(hit.getEntity()))) {
            event.setImpactResult(net.minecraftforge.event.entity.ProjectileImpactEvent.ImpactResult.STOP_AT_CURRENT_NO_DAMAGE);
        }
    }

    /** Whether a move holds {@code pos} in {@code level}. */
    public static boolean isFrozen(LevelAccessor level, BlockPos pos) {
        if (HELD.isEmpty() || !(level instanceof Level l) || l.isClientSide()) {
            return false;
        }
        for (Hold h : HELD) {
            if (h.box().contains(l.dimension(), pos)) {
                return true;
            }
        }
        return false;
    }

    /** Whether any held box overlaps {@code box}. */
    static boolean overlapsHeld(Box box) {
        return heldByOther(box, null) != null;
    }

    /** The id of a relocation other than {@code except} holding part of {@code box}, or null. */
    @Nullable
    static String heldByOther(Box box, @Nullable String except) {
        for (Hold h : HELD) {
            if (!h.owner().equals(except) && h.box().intersects(box)) {
                return h.owner();
            }
        }
        return null;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (isFrozen(event.getLevel(), event.getPos())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (isFrozen(event.getLevel(), event.getPos())) {
            event.setCanceled(true);
        } else if (event instanceof BlockEvent.EntityMultiPlaceEvent multi) {
            for (var snapshot : multi.getReplacedBlockSnapshots()) {
                if (isFrozen(event.getLevel(), snapshot.getPos())) {
                    event.setCanceled(true);
                    return;
                }
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onFluidPlace(BlockEvent.FluidPlaceBlockEvent event) {
        if (isFrozen(event.getLevel(), event.getPos())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onTrample(BlockEvent.FarmlandTrampleEvent event) {
        if (isFrozen(event.getLevel(), event.getPos())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onUse(PlayerInteractEvent.RightClickBlock event) {
        if (isFrozen(event.getLevel(), event.getPos())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onHit(PlayerInteractEvent.LeftClickBlock event) {
        if (isFrozen(event.getLevel(), event.getPos())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onBucket(FillBucketEvent event) {
        HitResult hit = event.getTarget();
        if (hit instanceof BlockHitResult b && hit.getType() == HitResult.Type.BLOCK
                && (isFrozen(event.getLevel(), b.getBlockPos()) || isFrozen(event.getLevel(), b.getBlockPos().relative(b.getDirection())))) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onMobBreak(LivingDestroyBlockEvent event) {
        if (isFrozen(event.getEntity().level(), event.getPos())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onExplosion(ExplosionEvent.Detonate event) {
        if (!HELD.isEmpty()) {
            event.getAffectedBlocks().removeIf(pos -> isFrozen(event.getLevel(), pos));
            event.getAffectedEntities().removeIf(e -> guards(e.level(), at(e))); // RL-A9d: nor harms the entities there
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onPiston(PistonEvent.Pre event) {
        if (HELD.isEmpty()) {
            return;
        }
        LevelAccessor level = event.getLevel();
        if (isFrozen(level, event.getPos()) || isFrozen(level, event.getFaceOffsetPos())) {
            event.setCanceled(true);
            return;
        }
        PistonStructureResolver resolver = event.getStructureHelper();
        if (resolver == null) {
            return;
        }
        resolver.resolve();
        Direction push = resolver.getPushDirection();
        for (BlockPos pos : resolver.getToPush()) {
            if (isFrozen(level, pos) || isFrozen(level, pos.relative(push))) {
                event.setCanceled(true);
                return;
            }
        }
        for (BlockPos pos : resolver.getToDestroy()) {
            if (isFrozen(level, pos)) {
                event.setCanceled(true);
                return;
            }
        }
    }
}
