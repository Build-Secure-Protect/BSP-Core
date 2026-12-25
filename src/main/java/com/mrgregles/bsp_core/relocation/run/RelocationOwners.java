package com.mrgregles.bsp_core.relocation.run;

import com.mrgregles.bsp_core.relocation.machine.RelocationCoreBlockEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * A Base Teleporter's cooldown and the Landing Beacons its jumps took, kept per owner on the server (RL-16 S8), so breaking the core
 * and placing it again, or a new one, clears neither. The cooldown is the owner's, their team's, and the landed base's: any core whose
 * region reaches into a landing waits as long as the jump that made it (review A5.3). A core with no owner keeps them in its block
 * entity as before.
 */
public final class RelocationOwners extends SavedData {
    private static final String NAME = "bsp_core_relocation_owners";
    private final Map<UUID, Long> cooldown = new HashMap<>();
    private final Map<UUID, Integer> held = new HashMap<>();
    private final java.util.List<Landed> landed = new java.util.ArrayList<>();

    /** Where a jump landed, and until when nothing there jumps again. */
    private record Landed(com.mrgregles.bsp_core.relocation.Box box, long until) {}

    public static RelocationOwners get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(RelocationOwners::load, RelocationOwners::new, NAME);
    }

    public static RelocationOwners load(CompoundTag tag) {
        RelocationOwners o = new RelocationOwners();
        ListTag l = tag.getList("Owners", Tag.TAG_COMPOUND);
        for (int i = 0; i < l.size(); i++) {
            CompoundTag e = l.getCompound(i);
            UUID id = e.getUUID("Id");
            if (e.getLong("CooldownUntil") > 0) {
                o.cooldown.put(id, e.getLong("CooldownUntil"));
            }
            if (e.getInt("Held") > 0) {
                o.held.put(id, e.getInt("Held"));
            }
        }
        ListTag places = tag.getList("Landed", Tag.TAG_COMPOUND);
        for (int i = 0; i < places.size(); i++) {
            CompoundTag e = places.getCompound(i);
            net.minecraft.resources.ResourceLocation w = net.minecraft.resources.ResourceLocation.tryParse(e.getString("World"));
            if (w != null) {
                o.landed.add(new Landed(new com.mrgregles.bsp_core.relocation.Box(
                        net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION, w),
                        net.minecraft.core.BlockPos.of(e.getLong("Min")), net.minecraft.core.BlockPos.of(e.getLong("Max"))), e.getLong("Until")));
            }
        }
        return o;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag l = new ListTag();
        java.util.Set<UUID> ids = new java.util.HashSet<>(cooldown.keySet());
        ids.addAll(held.keySet());
        for (UUID id : ids) {
            CompoundTag e = new CompoundTag();
            e.putUUID("Id", id);
            e.putLong("CooldownUntil", cooldown.getOrDefault(id, 0L));
            e.putInt("Held", held.getOrDefault(id, 0));
            l.add(e);
        }
        tag.put("Owners", l);
        ListTag places = new ListTag();
        for (Landed p : landed) {
            CompoundTag e = new CompoundTag();
            e.putString("World", p.box.dimension().location().toString());
            e.putLong("Min", p.box.min().asLong());
            e.putLong("Max", p.box.max().asLong());
            e.putLong("Until", p.until);
            places.add(e);
        }
        tag.put("Landed", places);
        return tag;
    }

    /** The game time a core may jump again: the latest of its own, its owner's, their team's and that of any landing its region reaches into. */
    public static long cooldownUntil(MinecraftServer server, RelocationCoreBlockEntity be) {
        RelocationOwners o = get(server);
        UUID owner = be.owner(), team = team(server, owner);
        long until = Math.max(be.cooldownUntil, Math.max(owner == null ? 0 : o.cooldown.getOrDefault(owner, 0L), team == null ? 0 : o.cooldown.getOrDefault(team, 0L)));
        if (be.getLevel() != null && !o.landed.isEmpty()) {
            net.minecraft.core.BlockPos[] b = be.region().bounds(be.getBlockPos(), be.facing());
            var box = new com.mrgregles.bsp_core.relocation.Box(be.getLevel().dimension(), b[0], b[1]);
            for (Landed p : o.landed) {
                if (p.until > until && p.box.dimension().equals(box.dimension()) && p.box.intersects(box)) {
                    until = p.until;
                }
            }
        }
        return until;
    }

    @javax.annotation.Nullable
    private static UUID team(MinecraftServer server, @javax.annotation.Nullable UUID player) {
        return player == null ? null : com.mrgregles.bsp_core.api.BspTeams.teamOf(server, player).map(com.mrgregles.bsp_core.api.BspTeams.Team::id).orElse(null);
    }

    /**
     * A jump to {@code landing} starts the cooldown of the core, its owner, their team and the place it lands at. Returns what takes it
     * back again, for a jump that moved nothing (it gets the core as it is then, or null).
     */
    public static java.util.function.Consumer<RelocationCoreBlockEntity> startCooldown(MinecraftServer server, RelocationCoreBlockEntity be, long until, @javax.annotation.Nullable com.mrgregles.bsp_core.relocation.Box landing) {
        long coreWas = be.cooldownUntil;
        be.cooldownUntil = until;
        be.setChanged();
        RelocationOwners o = get(server);
        Map<UUID, Long> was = new HashMap<>();
        long now = server.overworld().getGameTime();
        o.landed.removeIf(p -> p.until <= now);
        o.cooldown.values().removeIf(t -> t <= now);
        if (be.owner() != null) {
            was.put(be.owner(), o.cooldown.put(be.owner(), until));
            UUID team = team(server, be.owner());
            if (team != null) {
                was.put(team, o.cooldown.put(team, until));
            }
        }
        Landed place = landing == null ? null : new Landed(landing, until);
        if (place != null) {
            o.landed.add(place);
        }
        o.setDirty();
        return core -> {
            if (core != null) {
                core.cooldownUntil = coreWas;
                core.setChanged();
            }
            was.forEach((id, before) -> {
                if (o.cooldown.getOrDefault(id, 0L) != until) {
                    return; // another jump of theirs began since: its cooldown stays
                }
                if (before == null) {
                    o.cooldown.remove(id);
                } else {
                    o.cooldown.put(id, before);
                }
            });
            o.landed.remove(place);
            o.setDirty();
        };
    }

    /** FR-3: a jump rolled back in full never was: the cooldown it started (the core has its end from the backup) is over for everyone. */
    public static void endCooldown(MinecraftServer server, RelocationCoreBlockEntity be, com.mrgregles.bsp_core.relocation.Box landing) {
        long until = be.cooldownUntil;
        be.cooldownUntil = 0;
        be.setChanged();
        if (until <= 0) {
            return;
        }
        RelocationOwners o = get(server);
        o.cooldown.values().removeIf(t -> t == until);
        o.landed.removeIf(p -> p.until == until && p.box.dimension().equals(landing.dimension()) && p.box.intersects(landing));
        o.setDirty();
    }

    /** GameTests: their places are used again by later tests, which start with no landing cooling down there. */
    public static void forgetLandingsForTest(MinecraftServer server, com.mrgregles.bsp_core.relocation.Box near) {
        RelocationOwners o = get(server);
        if (o.landed.removeIf(p -> p.box.dimension().equals(near.dimension()) && p.box.intersects(near))) {
            o.setDirty();
        }
    }

    /** Beacons the owner's jumps took and not yet handed back. */
    public static int held(MinecraftServer server, RelocationCoreBlockEntity be) {
        return be.beaconsHeld + (be.owner() == null ? 0 : get(server).held.getOrDefault(be.owner(), 0));
    }

    public static void addHeld(MinecraftServer server, RelocationCoreBlockEntity be) {
        if (be.owner() == null) {
            be.beaconsHeld++;
            be.setChanged();
            return;
        }
        RelocationOwners o = get(server);
        o.held.merge(be.owner(), 1, Integer::sum);
        o.setDirty();
    }

    /** Takes one held beacon back out; false when none is held. */
    public static boolean takeHeld(MinecraftServer server, RelocationCoreBlockEntity be) {
        if (be.beaconsHeld > 0) {
            be.beaconsHeld--;
            be.setChanged();
            return true;
        }
        if (be.owner() == null) {
            return false;
        }
        RelocationOwners o = get(server);
        int n = o.held.getOrDefault(be.owner(), 0);
        if (n <= 0) {
            return false;
        }
        if (n == 1) {
            o.held.remove(be.owner());
        } else {
            o.held.put(be.owner(), n - 1);
        }
        o.setDirty();
        return true;
    }
}
