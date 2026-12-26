package com.mrgregles.bsp_core.relocation;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.machine.TotemForgeBlockEntity;
import com.mrgregles.bsp_core.registry.ModBlocks;
import com.mrgregles.bsp_core.relocation.compat.BspCoreHandler;
import com.mrgregles.bsp_core.vault.CoinVaultBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * FR-6g: a whole small place that belongs to a base but stands elsewhere and never moves (a Compact Machine's room): its blocks, mobs and
 * what mods keep outside them, read and put back in one tick. The same rules as for the base: what was added goes, a totem in a forge is
 * never made twice, items on the ground and players' things are left alone. Its chunks must be in ({@link FarPlaces}).
 */
public final class PlaceCopy {
    /** The mods' part of a place. What is kept by an id is also in the base's own part, so a preview counts it there only. */
    static final String KEPT = "PlaceOutside";
    private static final String BLOCKS = "Blocks", MOBS = "Mobs", AWAY = "Away", AT = "At";
    private static final String VAULTS = "PlaceVaults", WAS = "PlaceMobs", OVER = "PlaceOver";

    /** How many copies are being read or put back, one inside another: places are gathered at the top only (a room may hold its own machine). */
    private static int depth;

    /** Whether a place's own part is read or put back now: a handler with places ({@link RelocationHandler#hasPlaces}) leaves it to the top. */
    public static boolean nested() {
        return depth > 0;
    }

    private PlaceCopy() {}

    /** Reads {@code box}. {@code over}: {@link #over} of the copy about to be put there; what an undo then needs is read too. */
    public static CompoundTag take(ServerLevel level, Box box, @Nullable CompoundTag over) {
        Capture c = Capture.take(level, box);
        ListTag mobs = BlockMover.copies(level, box, null, null).getList("Entities", Tag.TAG_COMPOUND);
        CompoundTag out = new CompoundTag();
        if (over != null) {
            Set<Integer> vaults = new HashSet<>();
            for (int i : over.getIntArray(VAULTS)) {
                vaults.add(i);
            }
            BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
            c.blockEntities.forEach((i, tag) -> { // its owner is given the coins as it is taken away
                if (!vaults.contains((int) i) && level.getBlockEntity(box.pos(i, at)) instanceof CoinVaultBlockEntity v && v.getOwner() != null) {
                    tag.remove("Items");
                }
            });
            Set<UUID> have = new HashSet<>(), was = new HashSet<>();
            mobs.forEach(t -> uuids((CompoundTag) t, have));
            over.getList(WAS, Tag.TAG_STRING).forEach(t -> was.add(UUID.fromString(t.getAsString())));
            was.removeAll(have);
            ListTag away = new ListTag(); // led out since: the copy put back takes its place, an undo brings it back there
            for (Entity e : alive(level, was)) {
                if (!e.isPassenger()) {
                    BlockMover.copy((ServerLevel) e.level(), e, null, away);
                }
            }
            out.put(AWAY, away);
        }
        out.put(BLOCKS, Backups.encode(c));
        out.put(MOBS, mobs);
        out.putLong(AT, System.currentTimeMillis());
        CompoundTag all = new CompoundTag();
        all.put("Mobs", mobs);
        if (over != null) {
            all.put("Over", over.getCompound(OVER));
        }
        depth++;
        try {
            out.put(KEPT, Outside.take(level, box, null, c, all));
        } finally {
            depth--;
        }
        return out;
    }

    /** The box {@code saved} was read from. */
    public static Box box(net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> world, CompoundTag saved) {
        int[] a = saved.getCompound(BLOCKS).getIntArray("Min"), b = saved.getCompound(BLOCKS).getIntArray("Max");
        return new Box(world, new BlockPos(a[0], a[1], a[2]), new BlockPos(b[0], b[1], b[2]));
    }

    /** What {@link #take} has to know of {@code saved} to read what putting it back would write over. */
    public static CompoundTag over(Box box, CompoundTag saved) {
        CompoundTag out = new CompoundTag();
        List<Integer> vaults = new ArrayList<>();
        Capture c = capture(box, saved);
        c.blockEntities.keySet().forEach((int i) -> {
            if (c.state(i).is(ModBlocks.COIN_VAULT.get())) {
                vaults.add(i);
            }
        });
        out.putIntArray(VAULTS, vaults);
        Set<UUID> all = new HashSet<>();
        saved.getList(MOBS, Tag.TAG_COMPOUND).forEach(t -> uuids((CompoundTag) t, all));
        ListTag was = new ListTag();
        all.forEach(u -> was.add(net.minecraft.nbt.StringTag.valueOf(u.toString())));
        out.put(WAS, was);
        out.put(OVER, Outside.over(saved.getCompound(KEPT), null));
        return out;
    }

    /** What the mods have to say to staff of putting {@code saved} back. */
    public static List<String> warnings(CompoundTag saved) {
        return Outside.warnings(saved.getCompound(KEPT));
    }

    private static Capture capture(Box box, CompoundTag saved) {
        try {
            return Backups.decode(saved.getCompound(BLOCKS), box);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Gives {@code box} back its blocks. What mods keep of it and its mobs come next ({@link #backInside}), once every place has its blocks. */
    public static void backBlocks(ServerLevel level, Box box, CompoundTag saved) {
        Capture c = capture(box, saved);
        level.getBlockTicks().clearArea(box.boundingBox());
        level.getFluidTicks().clearArea(box.boundingBox());
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        Set<Integer> asItStands = new HashSet<>();
        for (int i = 0; i < (int) box.volume(); i++) {
            BlockPos pos = box.pos(i, at).immutable();
            BlockState now = level.getBlockState(pos), was = c.state(i);
            if (was.is(ModBlocks.TOTEM_FORGE.get()) && level.getBlockEntity(pos) instanceof TotemForgeBlockEntity forge) {
                CompoundTag data = c.blockEntity(i);
                if (forge.pourer() != null || data != null && data.hasUUID("Pourer")) { // there is only one totem in it: as it stands now
                    asItStands.add(i);
                    continue;
                }
            }
            if (!now.is(was.getBlock())) {
                Restorer.takeAway(level, pos);
            } else if (now.hasBlockEntity()) {
                RawBlocks.set(level, RawBlocks.chunk(level, pos), pos, Blocks.AIR.defaultBlockState());
            }
        }
        for (int i = 0; i < (int) box.volume(); i++) {
            if (!asItStands.contains(i)) {
                BlockPos pos = box.pos(i, at).immutable();
                RawBlocks.set(level, RawBlocks.chunk(level, pos), pos, c.state(i));
            }
        }
        c.blockEntities.forEach((k, tag) -> {
            int i = k;
            BlockState s = c.state(i);
            if (asItStands.contains(i) || !s.hasBlockEntity()) {
                return;
            }
            BlockPos pos = box.pos(i, at).immutable();
            CompoundTag data = s.is(ModBlocks.TOTEM_FORGE.get()) ? Restorer.pourOrNone(level, s, tag, pos, saved.getLong(AT)) : tag;
            BlockEntity be = BlockEntity.loadStatic(pos, s, data.copy());
            if (be == null) {
                throw new IllegalStateException("the block entity " + tag.getString("id") + " did not load at " + pos.toShortString());
            }
            LevelChunk chunk = RawBlocks.chunk(level, pos);
            chunk.addAndRegisterBlockEntity(be);
            be.setChanged();
            BspCoreHandler.listAgain(level, pos);
        });
        long now = level.getGameTime();
        c.blockTicks.forEach(t -> Capture.queueBlockTick(level, t, t.pos(), now));
        c.fluidTicks.forEach(t -> Capture.queueFluidTick(level, t, t.pos(), now));
    }

    /** What the mods keep of {@code box}, its mobs, and room for whoever is in it. One who has none left goes to the world's spawn. */
    public static void backInside(ServerLevel level, Box box, CompoundTag saved) {
        List<String> errors = new ArrayList<>();
        depth++;
        try {
            errors.addAll(Outside.back(level, box, p -> true, saved.getCompound(KEPT), null));
        } finally {
            depth--;
        }
        ListTag mobs = saved.getList(MOBS, Tag.TAG_COMPOUND), away = saved.getList(AWAY, Tag.TAG_COMPOUND);
        Set<UUID> ids = new HashSet<>();
        mobs.forEach(t -> uuids((CompoundTag) t, ids));
        away.forEach(t -> uuids((CompoundTag) t, ids));
        List<Entity> go = alive(level, ids);
        go.addAll(level.getEntities((Entity) null, box.aabb(), e -> e.isAlive() && !(e instanceof ServerPlayer) && BlockMover.goes(e) && box.contains(e.blockPosition())));
        for (Entity e : go) {
            e.stopRiding();
            e.ejectPassengers();
            e.remove(Entity.RemovalReason.CHANGED_DIMENSION); // spills nothing, counts as no death
        }
        for (ListTag list : new ListTag[] {mobs, away}) {
            for (int k = 0; k < list.size(); k++) {
                CompoundTag tag = list.getCompound(k).copy();
                var world = net.minecraft.resources.ResourceLocation.tryParse(tag.getString("bsp_core:world"));
                ServerLevel in = list == mobs || world == null ? level
                        : level.getServer().getLevel(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION, world));
                tag.remove("bsp_core:world");
                Entity e = in == null ? null : EntityType.loadEntityRecursive(tag, in, x -> x);
                if (e == null || !in.tryAddFreshEntityWithPassengers(e)) {
                    BSPCore.LOGGER.error("BSP-Core relocation: {} could not be put back in {}; its data: {}", tag.getString("id"), box, tag);
                    errors.add("the " + tag.getString("id") + " could not be put back");
                }
            }
        }
        for (ServerPlayer p : List.copyOf(level.players())) {
            if (box.contains(p.blockPosition()) && !p.isSpectator() && !free(level, p, p.position())) {
                p.stopRiding();
                Vec3 to = BlockPos.betweenClosedStream(box.min(), box.max()).map(BlockPos::immutable)
                        .sorted(Comparator.comparingDouble(b -> b.distToCenterSqr(p.position()))).map(Vec3::atBottomCenterOf)
                        .filter(v -> free(level, p, v)).findFirst().orElse(null);
                if (to != null) {
                    p.teleportTo(level, to.x, to.y, to.z, p.getYRot(), p.getXRot());
                } else {
                    ServerLevel out = level.getServer().overworld();
                    Vec3 s = Vec3.atBottomCenterOf(out.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, out.getSharedSpawnPos()));
                    p.teleportTo(out, s.x, s.y, s.z, p.getYRot(), p.getXRot());
                }
                p.setDeltaMovement(Vec3.ZERO);
                p.resetFallDistance();
            }
        }
        if (!errors.isEmpty()) {
            throw new IllegalStateException(String.join("; ", errors));
        }
    }

    /** Room to stand, with ground at most two blocks down and nothing that burns. */
    private static boolean free(ServerLevel level, ServerPlayer p, Vec3 at) {
        AABB b = p.getDimensions(p.getPose()).makeBoundingBox(at);
        return level.noCollision(p, b) && !level.noCollision(p, b.expandTowards(0, -2, 0))
                && level.getBlockStates(b).noneMatch(s -> s.getFluidState().is(FluidTags.LAVA) || s.is(BlockTags.FIRE));
    }

    private static List<Entity> alive(ServerLevel level, Set<UUID> ids) {
        List<Entity> out = new ArrayList<>();
        for (ServerLevel in : level.getServer().getAllLevels()) {
            for (UUID u : ids) {
                Entity e = in.getEntity(u);
                if (e != null && !(e instanceof net.minecraft.world.entity.player.Player)) {
                    out.add(e);
                }
            }
        }
        return out;
    }

    private static void uuids(CompoundTag tag, Set<UUID> to) {
        if (tag.hasUUID("UUID")) {
            to.add(tag.getUUID("UUID"));
        }
        tag.getList("Passengers", Tag.TAG_COMPOUND).forEach(t -> uuids((CompoundTag) t, to));
    }
}
