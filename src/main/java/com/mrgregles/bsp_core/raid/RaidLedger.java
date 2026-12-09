package com.mrgregles.bsp_core.raid;

import com.mrgregles.bsp_core.BSPCore;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * This server's raid kits, extraction packs and every player's waiting raid gear, saved with the overworld. The record on a single
 * server; with network storage the local copy of the network's (the lists in the shared state, the gear in {@code raid_waiting}).
 */
public class RaidLedger extends SavedData {
    private static final String DATA_NAME = BSPCore.MODID + "_raid_kits";

    private final Map<String, RaidKit> kits = new LinkedHashMap<>();
    private final Map<String, RaidPack> packs = new LinkedHashMap<>();
    private final Map<UUID, RaidGear> waiting = new HashMap<>();
    /** The network's base slots set by staff, or -1 for this server's config. */
    private int baseSlots = -1;
    /** The stamp of the settings, moved on by every change of them (0 before the first). */
    private long settingsEdited;

    public static RaidLedger get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(RaidLedger::load, RaidLedger::new, DATA_NAME);
    }

    // ------------------------------------------------------------------ the lists

    @Nullable
    public RaidKit kit(String id) {
        return kits.get(id);
    }

    @Nullable
    public RaidPack pack(String id) {
        return packs.get(id);
    }

    public Collection<RaidKit> kits() {
        return kits.values();
    }

    public Collection<RaidPack> packs() {
        return packs.values();
    }

    void putKit(RaidKit k) {
        kits.put(k.id, k);
        setDirty();
    }

    @Nullable
    RaidKit removeKit(String id) {
        RaidKit k = kits.remove(id);
        if (k != null) {
            setDirty();
        }
        return k;
    }

    void putPack(RaidPack p) {
        packs.put(p.id, p);
        setDirty();
    }

    @Nullable
    RaidPack removePack(String id) {
        RaidPack p = packs.remove(id);
        if (p != null) {
            setDirty();
        }
        return p;
    }

    /** The staff's base slots, or -1 for the config. */
    public int baseSlots() {
        return baseSlots;
    }

    public long settingsEdited() {
        return settingsEdited;
    }

    void setBaseSlots(int slots, long stamp) {
        baseSlots = slots < 0 ? -1 : slots;
        settingsEdited = stamp;
        setDirty();
    }

    /** Both lists and the settings as one tag: what the network keeps in its shared state. */
    CompoundTag listsTag() {
        CompoundTag t = new CompoundTag();
        ListTag k = new ListTag(), p = new ListTag();
        kits.values().forEach(x -> k.add(x.save()));
        packs.values().forEach(x -> p.add(x.save()));
        t.put("Kits", k);
        t.put("Packs", p);
        if (baseSlots >= 0 || settingsEdited != 0) {
            t.putInt("BaseSlots", baseSlots);
            t.putLong("SettingsEdited", settingsEdited);
        }
        return t;
    }

    /** Replaces both lists and the settings with the network's. */
    void applyLists(CompoundTag t) {
        baseSlots = t.contains("BaseSlots") ? Math.max(-1, Math.min(64, t.getInt("BaseSlots"))) : -1;
        settingsEdited = t.getLong("SettingsEdited");
        kits.clear();
        packs.clear();
        for (Tag x : t.getList("Kits", Tag.TAG_COMPOUND)) {
            RaidKit k = RaidKit.load((CompoundTag) x);
            kits.put(k.id, k);
        }
        for (Tag x : t.getList("Packs", Tag.TAG_COMPOUND)) {
            RaidPack p = RaidPack.load((CompoundTag) x);
            packs.put(p.id, p);
        }
        setDirty();
    }

    // ------------------------------------------------------------------ waiting gear

    /** The player's waiting gear as kept here, or null for none. */
    @Nullable
    public RaidGear gear(UUID player) {
        return waiting.get(player);
    }

    void putGear(UUID player, @Nullable RaidGear gear) {
        if (gear == null || gear.isEmpty()) {
            if (waiting.remove(player) != null) {
                setDirty();
            }
        } else {
            waiting.put(player, gear);
            setDirty();
        }
    }

    public Map<UUID, RaidGear> allGear() {
        return waiting;
    }

    int clearAllGear() {
        int n = waiting.size();
        waiting.clear();
        setDirty();
        return n;
    }

    /** How many players here have each kit and each pack waiting: kit ids, then pack ids (prefixed "pack:"). */
    public Map<String, Integer> waitingCounts() {
        Map<String, Integer> out = new HashMap<>();
        for (RaidGear g : waiting.values()) {
            if (g.hasKit()) {
                out.merge(g.kitId, 1, Integer::sum);
            }
            if (g.hasPack()) {
                out.merge("pack:" + g.packId, 1, Integer::sum);
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ saving

    @Override
    public CompoundTag save(CompoundTag tag) {
        tag.merge(listsTag());
        ListTag w = new ListTag();
        for (var e : waiting.entrySet()) {
            CompoundTag g = e.getValue().save();
            g.putUUID("Player", e.getKey());
            w.add(g);
        }
        tag.put("Waiting", w);
        return tag;
    }

    public static RaidLedger load(CompoundTag tag) {
        RaidLedger l = new RaidLedger();
        l.applyLists(tag);
        for (Tag x : tag.getList("Waiting", Tag.TAG_COMPOUND)) {
            CompoundTag g = (CompoundTag) x;
            if (g.hasUUID("Player")) {
                RaidGear gear = RaidGear.load(g);
                if (!gear.isEmpty()) {
                    l.waiting.put(g.getUUID("Player"), gear);
                }
            }
        }
        return l;
    }

    List<RaidKit> kitCopies() {
        List<RaidKit> out = new ArrayList<>();
        kits.values().forEach(k -> out.add(k.copy()));
        return out;
    }
}
