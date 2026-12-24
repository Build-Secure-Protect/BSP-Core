package com.mrgregles.bsp_core.relocation;

import com.mrgregles.bsp_core.BSPCore;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerSetSpawnEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Where each player's spawn point is, players away included (RL-A9i, review A2.5): a move notes in its journal whose spawn point went
 * with the base, and only theirs follow it when they join ({@link SpawnPoints#atLogin}). Kept in {@code data/bsp_core_spawns.dat};
 * a player this server has not seen since it was added is not in it.
 */
@Mod.EventBusSubscriber(modid = BSPCore.MODID)
public final class SpawnLedger extends SavedData {
    private static final String DATA_NAME = BSPCore.MODID + "_spawns";
    private final Map<UUID, GlobalPos> spawns = new HashMap<>();

    public static SpawnLedger get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(SpawnLedger::load, SpawnLedger::new, DATA_NAME);
    }

    public void put(UUID player, @Nullable GlobalPos at) {
        GlobalPos before = at == null ? spawns.remove(player) : spawns.put(player, at);
        if (!java.util.Objects.equals(before, at)) {
            setDirty();
        }
    }

    /** The players whose spawn point {@code shift} carried; it is noted here where it went. */
    List<String> follow(Shift shift) {
        List<String> who = new ArrayList<>();
        for (Map.Entry<UUID, GlobalPos> e : spawns.entrySet()) {
            if (shift.covers(e.getValue())) {
                who.add(e.getKey().toString());
                e.setValue(shift.apply(e.getValue()));
                setDirty();
            }
        }
        return who;
    }

    static void note(ServerPlayer p) {
        BlockPos at = p.getRespawnPosition();
        get(p.server).put(p.getUUID(), at == null ? null : GlobalPos.of(p.getRespawnDimension(), at.immutable()));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onSetSpawn(PlayerSetSpawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && p.getServer() != null) {
            BlockPos at = event.getNewSpawn();
            get(p.getServer()).put(p.getUUID(), at == null ? null : GlobalPos.of(event.getSpawnLevel(), at.immutable()));
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && p.getServer() != null) {
            note(p);
        }
    }

    static SpawnLedger load(CompoundTag tag) {
        SpawnLedger l = new SpawnLedger();
        for (Tag t : tag.getList("Spawns", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            ResourceLocation dim = ResourceLocation.tryParse(c.getString("Dim"));
            if (c.hasUUID("Player") && dim != null) {
                l.spawns.put(c.getUUID("Player"), GlobalPos.of(ResourceKey.create(Registries.DIMENSION, dim), BlockPos.of(c.getLong("Pos"))));
            }
        }
        return l;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        spawns.forEach((id, at) -> {
            CompoundTag c = new CompoundTag();
            c.putUUID("Player", id);
            c.putString("Dim", at.dimension().location().toString());
            c.putLong("Pos", at.pos().asLong());
            list.add(c);
        });
        tag.put("Spawns", list);
        return tag;
    }
}
