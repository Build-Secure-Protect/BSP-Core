package com.mrgregles.bsp_core.relocation.landing;

import com.mrgregles.bsp_core.api.BspTeams;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Every Landing Beacon on this server (RL-8), in every world, with its name and who placed it: a core lists its owner's and their
 * team's (Q40), even when the beacon's chunk is not loaded. Saved with the overworld.
 */
public final class BeaconLedger extends SavedData {
    private static final String NAME = "bsp_core_landing_beacons";

    /** A placed beacon. */
    public record Beacon(GlobalPos where, String name, UUID placer) {}

    private final Map<GlobalPos, Beacon> beacons = new LinkedHashMap<>();

    public static BeaconLedger get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(BeaconLedger::read, BeaconLedger::new, NAME);
    }

    public void put(ResourceKey<Level> dim, BlockPos pos, String name, UUID placer) {
        GlobalPos g = GlobalPos.of(dim, pos.immutable());
        beacons.put(g, new Beacon(g, name, placer));
        setDirty();
    }

    public void remove(ResourceKey<Level> dim, BlockPos pos) {
        if (beacons.remove(GlobalPos.of(dim, pos)) != null) {
            setDirty();
        }
    }

    /**
     * RL-A4 (gap G7): the rows of beacons that went with a move follow them, in their place in the list. A beacon lists itself again as
     * it loads at the landing; that fresh row gives way to the moved one when the shift {@code carries}, else it stays.
     */
    public void relocate(com.mrgregles.bsp_core.relocation.Shift shift) {
        Map<GlobalPos, Beacon> out = new LinkedHashMap<>();
        boolean changed = false;
        for (Map.Entry<GlobalPos, Beacon> e : beacons.entrySet()) {
            if (shift.covers(e.getKey())) {
                GlobalPos to = shift.apply(e.getKey());
                if (shift.carries() || !beacons.containsKey(to)) {
                    out.put(to, new Beacon(to, e.getValue().name(), e.getValue().placer()));
                }
                changed = true;
            } else if (!out.containsKey(e.getKey())) {
                out.put(e.getKey(), e.getValue());
            }
        }
        if (changed) {
            beacons.clear();
            beacons.putAll(out);
            setDirty();
        }
    }

    public Beacon at(GlobalPos where) {
        return beacons.get(where);
    }

    /** The beacons placed by {@code owner} or a teammate, in the order they were placed. */
    public List<Beacon> forOwner(MinecraftServer server, UUID owner) {
        List<Beacon> out = new ArrayList<>();
        for (Beacon b : beacons.values()) {
            if (b.placer.equals(owner) || BspTeams.sameTeam(server, owner, b.placer)) {
                out.add(b);
            }
        }
        return out;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        for (Beacon b : beacons.values()) {
            CompoundTag t = new CompoundTag();
            t.putString("World", b.where.dimension().location().toString());
            t.put("Pos", NbtUtils.writeBlockPos(b.where.pos()));
            t.putString("Name", b.name);
            t.putUUID("Placer", b.placer);
            list.add(t);
        }
        tag.put("Beacons", list);
        return tag;
    }

    private static BeaconLedger read(CompoundTag tag) {
        BeaconLedger l = new BeaconLedger();
        for (Tag x : tag.getList("Beacons", Tag.TAG_COMPOUND)) {
            CompoundTag t = (CompoundTag) x;
            ResourceLocation w = ResourceLocation.tryParse(t.getString("World"));
            if (w == null || !t.hasUUID("Placer")) {
                continue;
            }
            GlobalPos g = GlobalPos.of(ResourceKey.create(Registries.DIMENSION, w), NbtUtils.readBlockPos(t.getCompound("Pos")));
            l.beacons.put(g, new Beacon(g, t.getString("Name"), t.getUUID("Placer")));
        }
        return l;
    }
}
