package com.mrgregles.bsp_core.api;

import com.mrgregles.bsp_core.chunk.ChunkLoading;
import com.mrgregles.bsp_core.compat.BspMobileBridge;
import com.mrgregles.bsp_core.data.TotemLedger;
import com.mrgregles.bsp_core.totem.ShatterTotemBlockEntity;
import com.mrgregles.bsp_core.totem.StealState;
import com.mrgregles.bsp_core.totem.TotemInventories;
import com.mrgregles.bsp_core.totem.TotemOwner;
import com.mrgregles.bsp_core.totem.TotemUpgrades;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import com.mrgregles.bsp_core.storage.NetworkStorage;
import net.minecraft.world.level.Level;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Read-only lookups about Shatter Totems for other mods (BSP-Teleport first): where a player's
 * totems stand, which is the main one, whether one is being stolen right now, and the highest level
 * of an upgrade across the totems a player owns. Nothing here changes a totem.
 */
public final class BspTotems {
    private BspTotems() {}

    /** A steal in progress on one of a player's totems. */
    public record Steal(GlobalPos where, UUID thief, String thiefName, float fractionLeft) {}

    /**
     * A steal in progress anywhere on the network. {@code serverId} is that server's {@code
     * storage.serverId}; {@code local} is true for a steal on this server. {@code fractionLeft} is
     * exact for a local steal and, for a remote one, estimated from when it started and is expected
     * to end (a steal pauses while the thief is outside the radius, so it may run a little behind).
     * {@code pos} is where the totem is in the world, for measuring: for a totem aboard a BSP-Mobile construct that is where the
     * construct is (for a remote steal, where it was when the steal began), not the place of its block.
     */
    public record StealAnywhere(String serverId, boolean local, ResourceKey<Level> dimension, BlockPos pos, @Nullable UUID owner, UUID thief, String thiefName, float fractionLeft) {}

    /** A placed totem and who owns it. */
    public record Placed(UUID owner, GlobalPos where) {}

    /** Every placed totem this server knows of, in every dimension. */
    public static java.util.List<Placed> allPlaced(MinecraftServer server) {
        java.util.List<Placed> out = new java.util.ArrayList<>();
        TotemLedger.get(server).allPlaced().forEach((owner, set) -> set.forEach(where -> out.add(new Placed(owner, where))));
        return out;
    }

    /**
     * The placed totems within {@code radius} blocks of {@code pos} in {@code level} (straight-line distance, in the world: a totem
     * aboard a BSP-Mobile construct counts where the construct is). {@code where} is each totem's own block, as in {@link #allPlaced}.
     */
    public static java.util.List<Placed> placedNear(ServerLevel level, BlockPos pos, int radius) {
        java.util.List<Placed> out = new java.util.ArrayList<>();
        double r2 = (double) radius * radius;
        BlockPos at = BspMobileBridge.world(level, pos);
        TotemLedger.get(level.getServer()).allPlaced().forEach((owner, set) -> {
            for (GlobalPos where : set) {
                if (where.dimension() == level.dimension() && BspMobileBridge.world(level, where.pos()).distSqr(at) <= r2) {
                    out.add(new Placed(owner, where));
                }
            }
        });
        return out;
    }

    /** The radius, in blocks, a thief must stay within while stealing (and within which raid rules apply). */
    public static int stealRadius() {
        return com.mrgregles.bsp_core.BSPConfig.getOr(com.mrgregles.bsp_core.BSPConfig.STEAL_RADIUS, 16);
    }

    /** Whether a block state is a placed Shatter Totem. */
    public static boolean isTotem(net.minecraft.world.level.block.state.BlockState state) {
        return state.is(com.mrgregles.bsp_core.registry.ModBlocks.SHATTER_TOTEM.get());
    }

    /**
     * Whether an item stack is a live Shatter Totem: {@code bsp_core:shatter_totem} and not a spent husk. A totem that has not
     * been given its identity yet counts as live; a husk (a stale copy left behind when the totem was reissued), any other
     * item and the empty stack do not. The same rule BSP-Core applies to every inventory it checks.
     *
     * <p>For inventory sync mods (BSP-InventorySync request R1): a snapshot must never carry a live totem, or the totem is
     * duplicated, one in the world or waiting in BSP-Core's records and one in the synced inventory. Drop every stack this
     * says yes to before saving.
     */
    public static boolean isTotem(ItemStack stack) {
        return TotemInventories.isTotem(stack);
    }

    /**
     * Hands a totem back to a player without ever dropping the totem: into the selected hotbar slot when it is empty, else
     * the first free slot. When the inventory is full, the item in the selected slot (or, when that holds a totem, the
     * first slot that does not) is dropped at the player's feet to make room; when every slot holds a totem, the totem
     * goes on the cursor. Server thread only.
     *
     * <p>For inventory sync mods (BSP-InventorySync request R2): live totems found in an inventory that a restore is about
     * to replace are handed back through this call, so they stay with the player and BSP-Core's rules see them arrive.
     */
    public static void giveBack(net.minecraft.server.level.ServerPlayer player, ItemStack stack) {
        TotemInventories.giveBack(player, stack);
    }

    /** The steal running on the totem at {@code pos}, if one is. Never loads a chunk: a steal needs a thief standing there. */
    public static Optional<Steal> thiefAt(ServerLevel level, BlockPos pos) {
        if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof ShatterTotemBlockEntity be) {
            Optional<StealState> steal = be.getSteal();
            if (steal.isPresent()) {
                StealState s = steal.get();
                return Optional.of(new Steal(GlobalPos.of(level.dimension(), pos.immutable()), s.thief(), s.thiefName(), s.fractionLeft()));
            }
        }
        return Optional.empty();
    }

    /** Where the player's placed totems stand, on this server, in every dimension; empty when none. */
    public static Set<GlobalPos> placed(MinecraftServer server, UUID owner) {
        Set<GlobalPos> set = TotemLedger.get(server).placedFor(owner);
        return set == null ? Collections.emptySet() : Collections.unmodifiableSet(set);
    }

    /** True when the totem at {@code pos} is its owner's main totem (the one that loads chunks and runs auras). */
    public static boolean isMain(ServerLevel level, BlockPos pos) {
        return ChunkLoading.isMain(level, pos);
    }

    /** The block entity of a placed totem, if one stands at {@code where} on this server. */
    public static Optional<ShatterTotemBlockEntity> totemAt(MinecraftServer server, GlobalPos where) {
        ServerLevel level = server.getLevel(where.dimension());
        return level != null && level.getBlockEntity(where.pos()) instanceof ShatterTotemBlockEntity be ? Optional.of(be) : Optional.empty();
    }

    /** The block entity of a placed totem only when its chunk is already loaded: lookups that must not load chunks (request R10). */
    private static Optional<ShatterTotemBlockEntity> loadedTotemAt(MinecraftServer server, GlobalPos where) {
        ServerLevel level = server.getLevel(where.dimension());
        return level != null && level.isLoaded(where.pos()) && level.getBlockEntity(where.pos()) instanceof ShatterTotemBlockEntity be ? Optional.of(be) : Optional.empty();
    }

    /**
     * Whether {@code player} is a totem friend of {@code owner}: on the access list of any totem {@code owner} has placed on this
     * server, with any flag. Teammates and allies are not looked at ({@link BspTeams#sameTeam}, {@link BspTeams#allied}), and a player
     * is not their own friend. Never loads a chunk. Server thread only. (BSP-Mobile request M-R2.)
     */
    public static boolean isFriend(MinecraftServer server, UUID owner, UUID player) {
        for (GlobalPos where : placed(server, owner)) {
            if (com.mrgregles.bsp_core.totem.TotemFriends.of(server, where).contains(player)) {
                return true;
            }
        }
        return false;
    }

    /**
     * The chance, 0 to 1, that Fortify saves the block at {@code pos} from a blast: that of the strongest Fortify cube covering it, a
     * placed totem's or a Projector's, whoever owns it; 0 when none does. {@code pos} is a place in the world or the place of a block
     * aboard a BSP-Mobile construct. Only loaded totems and Projectors protect, as for BSP-Core's own blasts. Server thread only.
     * (BSP-Mobile request MR-B1.)
     */
    public static double blastProtection(ServerLevel level, BlockPos pos) {
        int fortify = com.mrgregles.bsp_core.totem.TotemAuras.fortifyLevelAt(level, pos, (UUID) null);
        return fortify <= 0 ? 0.0 : Math.max(0.0, Math.min(1.0, com.mrgregles.bsp_core.totem.TotemAuras.explosionProtection(fortify)));
    }

    /**
     * What Fortify does to the speed {@code player} breaks the block at {@code pos} with, as BSP-Core applies it to mining: 1 where no
     * Fortify covers it, for an owner of the totem, and while the player is online here and under Siege; otherwise the multiplier of the
     * strongest Fortify there (config {@code fortifyBreakSpeed}, never below {@code limits.minIntruderMiningSpeed}). {@code pos} may be aboard a
     * BSP-Mobile construct. Only loaded totems and Projectors count; loads no chunk. Server thread only. (BSP-Weapons request WP-R5.)
     */
    public static double fortifyBreakSpeedMultiplier(ServerLevel level, BlockPos pos, UUID player) {
        return com.mrgregles.bsp_core.totem.TotemAuras.breakSpeedMultiplier(level, pos, player, level.getServer().getPlayerList().getPlayer(player));
    }

    /**
     * Whether {@code pos} lies in a Ward that takes {@code player} for an intruder: a claimed totem's or a Projector's, where they are
     * neither an owner nor let past the Ward (access list, team, allies). It asks about the place, not where the player stands, and does not
     * look at their game mode: BSP-Core's own Ward leaves players in creative and spectator alone. Only loaded totems and Projectors count;
     * loads no chunk. Server thread only. (BSP-Weapons request WP-R5.)
     */
    public static boolean isWardIntruder(ServerLevel level, BlockPos pos, UUID player) {
        return com.mrgregles.bsp_core.totem.TotemAuras.isWardIntruder(level, pos, player);
    }

    /**
     * The attack damage the Damage power gives {@code player} right now, as it is added to their melee hits: its level on the totem in
     * their offhand, or on the cell of a Wave Emitter running there, times {@code damagePerLevel}; 0 with neither. (BSP-Weapons request WP-R2.)
     */
    public static double damageBonus(Player player) {
        return TotemUpgrades.damageBonus(com.mrgregles.bsp_core.plasma.CarriedPowers.level(player, TotemUpgrades.Buff.DAMAGE));
    }

    /** The steal in progress on any of the owner's placed totems, if there is one. Never loads a chunk: a steal needs a thief standing there. */
    public static Optional<Steal> beingStolen(MinecraftServer server, UUID owner) {
        for (GlobalPos where : placed(server, owner)) {
            Optional<ShatterTotemBlockEntity> be = loadedTotemAt(server, where);
            if (be.isPresent()) {
                Optional<StealState> steal = be.get().getSteal();
                if (steal.isPresent()) {
                    StealState s = steal.get();
                    return Optional.of(new Steal(where, s.thief(), s.thiefName(), s.fractionLeft()));
                }
            }
        }
        return Optional.empty();
    }

    /**
     * Every steal running on this server (read live from the totems) and on the other servers of
     * the network (as last read from the shared database; see {@code storage.noticeSeconds}).
     * Without network storage only this server's steals are listed. Never loads a chunk: totems in unloaded chunks are
     * skipped, since a steal needs a thief standing there.
     */
    public static java.util.List<StealAnywhere> stealsAnywhere(MinecraftServer server) {
        java.util.List<StealAnywhere> out = new java.util.ArrayList<>();
        String here = com.mrgregles.bsp_core.BSPConfig.STORAGE_SERVER_ID.get();
        TotemLedger.get(server).allPlaced().forEach((owner, set) -> {
            for (GlobalPos where : set) {
                Optional<ShatterTotemBlockEntity> be = loadedTotemAt(server, where);
                if (be.isPresent() && be.get().getSteal().isPresent()) {
                    StealState s = be.get().getSteal().get();
                    out.add(new StealAnywhere(here, true, where.dimension(), BspMobileBridge.world(server.getLevel(where.dimension()), where.pos()), owner, s.thief(), s.thiefName(), s.fractionLeft()));
                }
            }
        });
        long now = System.currentTimeMillis();
        for (NetworkStorage.RemoteSteal r : NetworkStorage.stealsElsewhere()) {
            if (r.serverId().equals(here)) {
                continue;
            }
            ResourceLocation dim = ResourceLocation.tryParse(r.dimension());
            if (dim == null) {
                continue;
            }
            float left = r.endsMs() <= r.startedMs() ? 0 : (r.endsMs() - now) / (float) (r.endsMs() - r.startedMs());
            out.add(new StealAnywhere(r.serverId(), false, ResourceKey.create(Registries.DIMENSION, dim), new BlockPos(r.x(), r.y(), r.z()),
                    r.owner(), r.thief(), r.thiefName(), Math.max(0f, Math.min(1f, left))));
        }
        return out;
    }

    /** The steals running anywhere on the network on totems owned by {@code owner}. */
    public static java.util.List<StealAnywhere> stealsAnywhere(MinecraftServer server, UUID owner) {
        java.util.List<StealAnywhere> out = new java.util.ArrayList<>();
        for (StealAnywhere s : stealsAnywhere(server)) {
            if (owner.equals(s.owner())) {
                out.add(s);
            }
        }
        return out;
    }

    /**
     * Leaves nothing of a player's totems and gives nothing back (BSP-Stress Test request ST-C1): their carried totems are taken
     * (when they are online here), their placed totems removed from the world, every ledger, logout, transfer, owed-item and
     * network record of their totems dropped, their first-join grant cleared (a returning player is given a totem as on a
     * first join), and any score set by hand cleared (since 1.11.1). Works for an online or an offline player; an offline player's saved inventory is not opened. Server thread
     * only. Returns how many totems were taken out of inventories and the world. The command is {@code /bsp totem forget <player>}.
     */
    public static int forgetPlayer(MinecraftServer server, UUID player) {
        var r = com.mrgregles.bsp_core.totem.TotemWipe.forget(server, player);
        return r.carried() + r.placed();
    }

    /**
     * A live Shatter Totem item taken out of play for good by an admin (BSP-InventorySync request R8: a totem trashed in its admin
     * inventory editor). Every record of that one totem goes: it is retired in the ledger (here, and on the network's other servers
     * over Redis), so no lost-totem rule gives it back and any copy of it that turns up is a husk; and it is dropped from its
     * holder's logout placements and the totems kept through a death (when they are online here), a transfer under way, the items
     * owed on this server and in the network database. One log line names the totem's id and {@code by}. A spent husk or any other
     * item is ignored. Calling it again for the same totem does no harm. Server thread only.
     */
    public static void destroyed(MinecraftServer server, ItemStack totem, String by) {
        com.mrgregles.bsp_core.totem.TotemWipe.destroyed(server, totem, by);
    }

    /** The upgrade named like the enum constant ("SWIFTNESS", case does not matter); null when there is no such upgrade. */
    @Nullable
    public static TotemUpgrades.Buff upgrade(String name) {
        try {
            return TotemUpgrades.Buff.valueOf(name.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /**
     * The highest level of {@code buff} across the totems {@code player} owns, anywhere on the network: those carried in their
     * inventory, those placed on this server, and those placed on the network's other servers (as last read from the shared
     * database, every {@code storage.noticeSeconds}; request R11). A totem removed or stolen on another server stops counting
     * for its old owner at the next read; one stolen here stops at once. Without network storage, carried and placed here only.
     * 0 when they own none, or none has it. Never loads a chunk, except once for a totem whose levels were never kept.
     */
    public static int highestLevel(Player player, TotemUpgrades.Buff buff) {
        MinecraftServer server = player.getServer();
        int best = server == null ? com.mrgregles.bsp_core.storage.RemoteTotemLevels.highest(player.getUUID(), buff.key) : highestPlacedLevel(server, player.getUUID(), buff);
        for (ItemStack stack : player.getInventory().items) {
            best = Math.max(best, carriedLevel(stack, player.getUUID(), buff));
        }
        best = Math.max(best, carriedLevel(player.getOffhandItem(), player.getUUID(), buff));
        return best;
    }

    /** As {@link #highestLevel(Player, TotemUpgrades.Buff)} for a player by id (placed totems here and on the other servers); counts carried totems only while they are online here. */
    public static int highestLevel(MinecraftServer server, UUID player, TotemUpgrades.Buff buff) {
        Player online = server.getPlayerList().getPlayer(player);
        return online != null ? highestLevel(online, buff) : highestPlacedLevel(server, player, buff);
    }

    /**
     * Placed totems: this server's from the ledger, which keeps their levels (a totem's chunk is loaded only when its levels were
     * never kept, once after updating from 1.4.4 or earlier), the other servers' from the last database read.
     */
    private static int highestPlacedLevel(MinecraftServer server, UUID owner, TotemUpgrades.Buff buff) {
        int best = com.mrgregles.bsp_core.storage.RemoteTotemLevels.highest(owner, buff.key);
        TotemLedger ledger = TotemLedger.get(server);
        for (GlobalPos where : placed(server, owner)) {
            if (ledger.hasLevels(where)) {
                best = Math.max(best, ledger.levelAt(where, buff.key));
                continue;
            }
            Optional<ShatterTotemBlockEntity> be = totemAt(server, where);
            if (be.isPresent() && be.get().isOwner(owner)) {
                best = Math.max(best, be.get().getUpgradeLevel(buff));
            }
        }
        return best;
    }

    private static int carriedLevel(ItemStack stack, UUID owner, TotemUpgrades.Buff buff) {
        if (!TotemInventories.isTotem(stack)) {
            return 0;
        }
        Optional<TotemOwner> o = TotemOwner.fromStack(stack);
        return o.isPresent() && o.get().uuid().equals(owner) ? TotemUpgrades.getLevel(stack, buff) : 0;
    }
}
