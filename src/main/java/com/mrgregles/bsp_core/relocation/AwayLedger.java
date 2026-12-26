package com.mrgregles.bsp_core.relocation;

import com.mrgregles.bsp_core.BSPCore;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * FR-8: who a jump, a restore or a rollback could not reach, saved with the world. A player who logged out in a base goes where it went
 * when they next join. A mob that a rollback made again while its old self was in chunks that were not loaded is there once only: the old
 * one goes as its chunk loads, and is kept here for an undo.
 */
@Mod.EventBusSubscriber(modid = BSPCore.MODID)
public final class AwayLedger extends SavedData {
    private static final String DATA_NAME = BSPCore.MODID + "_away";
    /** In a mob a rollback made again: which rollback it was. */
    static final String STAMP = "bsp_core:back";

    /** Where a player logged out, and where that place is now ({@code moved}: something was done with it since). */
    private static final class Away {
        ResourceKey<Level> world, now;
        Vec3 at, to;
        boolean moved;
    }

    /** The rollback that made a mob again, and its old self once that was met and taken away. */
    private static final class Old {
        String stamp;
        @Nullable
        CompoundTag met;
    }

    private final Map<UUID, Away> players = new HashMap<>();
    private final Map<UUID, Old> mobs = new HashMap<>();

    public static AwayLedger get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(AwayLedger::load, AwayLedger::new, DATA_NAME);
    }

    // players

    /** Everyone who logged out where {@code inside} says goes with it; {@code with} null: all do, else those it refuses stay, on firm ground. */
    void shift(Box box, Predicate<BlockPos> inside, BlockPos offset, ServerLevel to, @Nullable Predicate<UUID> with) {
        players.forEach((who, a) -> {
            BlockPos p = BlockPos.containing(a.to);
            if (box.contains(a.now, p) && inside.test(p)) {
                if (with == null || with.test(who)) {
                    a.to = a.to.add(offset.getX(), offset.getY(), offset.getZ());
                    a.now = to.dimension();
                }
                a.moved = true;
                setDirty();
            }
        });
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && p.getServer() != null) {
            Away a = new Away();
            a.world = a.now = p.level().dimension();
            a.at = a.to = p.position();
            get(p.getServer()).players.put(p.getUUID(), a);
            get(p.getServer()).setDirty();
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || p.getServer() == null) {
            return;
        }
        AwayLedger l = get(p.getServer());
        Away a = l.players.remove(p.getUUID());
        if (a == null) {
            return;
        }
        l.setDirty();
        ServerLevel to = p.getServer().getLevel(a.now);
        // not where they logged out: something else has placed them already
        if (!a.moved || to == null || !p.level().dimension().equals(a.world) || p.position().distanceToSqr(a.at) > 4) {
            return;
        }
        Entity mount = p.getRootVehicle();
        Restorer.putSafely(to, p, a.to);
        if (mount != p && mount.level() == to) {
            mount.teleportTo(p.getX(), p.getY(), p.getZ());
            p.startRiding(mount, true);
        }
        BSPCore.LOGGER.info("BSP-Core relocation: {} logged out in a base that has moved since and is with it again, at {}", p.getGameProfile().getName(), p.blockPosition().toShortString());
    }

    // mobs

    /** Marks {@code e} (and what rides it) as made again by {@code stamp}; whoever of them is not among {@code met} may still be out there. */
    void madeAgain(Entity e, String stamp, Collection<UUID> met) {
        e.getSelfAndPassengers().filter(x -> !met.contains(x.getUUID())).forEach(x -> {
            x.getPersistentData().putString(STAMP, stamp);
            Old was = mobs.get(x.getUUID());
            if (was == null || !was.stamp.equals(stamp)) {
                Old o = new Old();
                o.stamp = stamp;
                mobs.put(x.getUUID(), o);
                setDirty();
            }
        });
    }

    /** The old selves met and taken away since, for an undo to put back. */
    ListTag met(Collection<UUID> ids) {
        ListTag out = new ListTag();
        ids.forEach(u -> {
            if (mobs.get(u) != null && mobs.get(u).met != null) {
                out.add(mobs.get(u).met.copy());
            }
        });
        return out;
    }

    /** An undo is done: whatever self of {@code ids} is out there is the one. */
    void forget(Collection<UUID> ids) {
        if (mobs.keySet().removeAll(ids)) {
            setDirty();
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onJoin(EntityJoinLevelEvent event) {
        if (!event.loadedFromDisk() || !(event.getLevel() instanceof ServerLevel in)) {
            return;
        }
        AwayLedger l = get(in.getServer());
        Entity e = event.getEntity();
        Old o = l.mobs.isEmpty() ? null : l.mobs.get(e.getUUID());
        if (o == null || e.getPersistentData().getString(STAMP).equals(o.stamp)) {
            return;
        }
        CompoundTag tag = new CompoundTag();
        if (e.saveAsPassenger(tag)) {
            tag.remove("Passengers");
            tag.putString("bsp_core:world", in.dimension().location().toString());
            o.met = tag;
            l.setDirty();
        }
        e.ejectPassengers();
        event.setCanceled(true);
        BSPCore.LOGGER.info("BSP-Core relocation: the old self of {} at {} goes: a rollback brought it home", e.getType(), e.blockPosition().toShortString());
    }

    // the file

    private static ResourceKey<Level> world(String s) {
        ResourceLocation id = ResourceLocation.tryParse(s);
        return id == null ? Level.OVERWORLD : ResourceKey.create(Registries.DIMENSION, id);
    }

    private static void put(CompoundTag c, String key, Vec3 v) {
        c.putDouble(key + "X", v.x);
        c.putDouble(key + "Y", v.y);
        c.putDouble(key + "Z", v.z);
    }

    private static Vec3 get(CompoundTag c, String key) {
        return new Vec3(c.getDouble(key + "X"), c.getDouble(key + "Y"), c.getDouble(key + "Z"));
    }

    static AwayLedger load(CompoundTag tag) {
        AwayLedger l = new AwayLedger();
        for (Tag t : tag.getList("Players", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            Away a = new Away();
            a.world = world(c.getString("World"));
            a.now = world(c.getString("Now"));
            a.at = get(c, "At");
            a.to = get(c, "To");
            a.moved = c.getBoolean("Moved");
            l.players.put(c.getUUID("Player"), a);
        }
        for (Tag t : tag.getList("Mobs", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            Old o = new Old();
            o.stamp = c.getString("Stamp");
            o.met = c.contains("Met", Tag.TAG_COMPOUND) ? c.getCompound("Met") : null;
            l.mobs.put(c.getUUID("Mob"), o);
        }
        return l;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag who = new ListTag(), old = new ListTag();
        players.forEach((id, a) -> {
            CompoundTag c = new CompoundTag();
            c.putUUID("Player", id);
            c.putString("World", a.world.location().toString());
            c.putString("Now", a.now.location().toString());
            put(c, "At", a.at);
            put(c, "To", a.to);
            c.putBoolean("Moved", a.moved);
            who.add(c);
        });
        mobs.forEach((id, o) -> {
            CompoundTag c = new CompoundTag();
            c.putUUID("Mob", id);
            c.putString("Stamp", o.stamp);
            if (o.met != null) {
                c.put("Met", o.met);
            }
            old.add(c);
        });
        tag.put("Players", who);
        tag.put("Mobs", old);
        return tag;
    }
}
