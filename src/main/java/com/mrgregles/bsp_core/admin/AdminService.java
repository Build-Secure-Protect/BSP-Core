package com.mrgregles.bsp_core.admin;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.coin.CoinTier;
import com.mrgregles.bsp_core.data.PlayerPersistent;
import com.mrgregles.bsp_core.data.TotemLedger;
import com.mrgregles.bsp_core.storage.NetworkStorage;
import com.mrgregles.bsp_core.network.AdminDataPacket;
import com.mrgregles.bsp_core.network.BSPNetwork;
import com.mrgregles.bsp_core.registry.ModItems;
import com.mrgregles.bsp_core.score.ScoreService;
import com.mrgregles.bsp_core.totem.ShatterTotemBlockEntity;
import com.mrgregles.bsp_core.totem.ShatterTotemItemEntity;
import com.mrgregles.bsp_core.totem.TotemInventories;
import com.mrgregles.bsp_core.totem.TotemOwner;
import com.mrgregles.bsp_core.totem.TotemUpgrades;
import com.mrgregles.bsp_core.vault.VaultLedger;
import net.minecraft.ChatFormatting;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * What the admin panel shows and does. On a single server everything comes from this world's
 * records; with network storage on, {@link SeasonSync} shares seasons, prizes and vault totals
 * between the servers.
 * <ul>
 *   <li><b>The player list</b>: everyone who has been granted a totem, owns one, has a Coin Vault
 *       or is online, with their totems (tier and where they stand), score and vault coins.</li>
 *   <li><b>Reset totems</b>: every totem of one player goes back to Tier I with no upgrades.</li>
 *   <li><b>End season</b>: a full reset. The standings are noted, every totem in the world is
 *       removed, and every player who has had a totem gets exactly one fresh Tier I totem, now if
 *       online and at their next login if not (see {@link #seasonCheck}).</li>
 *   <li><b>Season prizes</b>: an admin fills ten slots each for first, second and third place
 *       ({@link SeasonRewardsMenu}). Ending a season hands each row to the player in that place
 *       and empties the rows.</li>
 *   <li><b>Full reset</b>: End season, and also every Shatter Coin this server can reach is
 *       removed: every Coin Vault and factory coin tray is emptied, interest and recovered coins
 *       are cleared, and every player's inventory and ender chest is stripped of coins, now if
 *       online and at their next login if not. Coins in chests and other storage in the world
 *       are not reached; a full reset is meant to go with a new map.</li>
 *   <li><b>Holder reward</b>: everyone who holds a totem gets, for each totem held, a copy of the
 *       items in the holder row of {@link SeasonRewardsMenu}, now if online and at their next login if
 *       not. An admin can pay it by hand, or set it to repeat every so many hours.</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = BSPCore.MODID)
public final class AdminService {
    private static final int MAX_ROWS = 200, MAX_TOTEMS = 16;
    private static volatile boolean prizesDirty;

    /** The prize rows or the season number changed: every client is sent the new ones on the next tick. */
    public static void prizesChanged() {
        prizesDirty = true;
        if (!SeasonSync.applying()) {
            prizesEditedHere = true; // changed on this server, not copied in from the database
        }
    }

    private static volatile boolean prizesEditedHere;

    private static com.mrgregles.bsp_core.network.PrizeSyncPacket prizePacket(MinecraftServer server) {
        SeasonData season = SeasonData.get(server);
        List<ItemStack> stacks = new ArrayList<>();
        for (int i = 0; i < season.rewards.getSlots(); i++) {
            stacks.add(season.rewards.getStackInSlot(i).copy());
        }
        return new com.mrgregles.bsp_core.network.PrizeSyncPacket(season.number, stacks);
    }

    @SubscribeEvent
    public static void onServerTick(net.minecraftforge.event.TickEvent.ServerTickEvent event) {
        if (event.phase == net.minecraftforge.event.TickEvent.Phase.END && event.getServer().getTickCount() % 600 == 0) {
            SeasonData season = SeasonData.get(event.getServer());
            if (season.holderHours > 0 && minutesToHolderReward(season) == 0) {
                MinecraftServer server = event.getServer();
                if (NetworkStorage.enabled()) {
                    // only the server that moves the shared "last paid" time forward pays
                    long was = season.lastHolderMs, now = System.currentTimeMillis();
                    season.lastHolderMs = now; // do not ask again while the answer is on its way
                    NetworkStorage.casState(SeasonSync.K_HOLDER_LAST, Long.toString(was), Long.toString(now), won -> {
                        if (won) {
                            rewardHolders(server, "timer");
                        }
                    });
                } else {
                    rewardHolders(server, "timer");
                }
            }
        }
        if (event.phase == net.minecraftforge.event.TickEvent.Phase.END && prizesDirty) {
            prizesDirty = false;
            if (prizesEditedHere) {
                prizesEditedHere = false;
                SeasonSync.prizesEdited(event.getServer());
            }
            var packet = prizePacket(event.getServer());
            for (ServerPlayer player : event.getServer().getPlayerList().getPlayers()) {
                BSPNetwork.sendTo(player, packet);
            }
        }
    }

    /** Removes every Shatter Coin from a player's inventory, cursor and ender chest. */
    static void stripCoins(ServerPlayer player, int epoch) {
        player.getInventory().clearOrCountMatchingItems(s -> s.getItem() instanceof com.mrgregles.bsp_core.coin.ShatterCoinItem, -1, player.inventoryMenu.getCraftSlots());
        var ender = player.getEnderChestInventory();
        for (int i = 0; i < ender.getContainerSize(); i++) {
            if (ender.getItem(i).getItem() instanceof com.mrgregles.bsp_core.coin.ShatterCoinItem) {
                ender.setItem(i, ItemStack.EMPTY);
            }
        }
        player.inventoryMenu.sendAllDataToRemote();
        PlayerPersistent.setCoinEpoch(player, epoch);
    }

    private AdminService() {}

    // ------------------------------------------------------------------ the panel's data

    /**
     * The rest of the network as the database has it, for the panel: the name of every player who had a first-join totem
     * anywhere (or owns a listed totem; "" when not known), and every totem every server listed with its last score rows.
     */
    public record Network(Map<UUID, String> names, List<ScoreService.Spot> spots) {
    }

    /**
     * Sends the panel to {@code viewer}: on a network after reading the other servers' totems and players from the database
     * (this server's own come live), else this server's alone.
     */
    public static void send(ServerPlayer viewer, boolean open) {
        MinecraftServer server = viewer.server;
        if (!NetworkStorage.enabled()) {
            BSPNetwork.sendTo(viewer, snapshot(server, viewer, open, null));
            return;
        }
        NetworkStorage.adminNetwork(net -> {
            if (!viewer.hasDisconnected()) {
                BSPNetwork.sendTo(viewer, snapshot(server, viewer, open, net));
            }
        });
    }

    public static AdminDataPacket snapshot(MinecraftServer server, ServerPlayer viewer, boolean open) {
        return snapshot(server, viewer, open, null);
    }

    /**
     * The panel's data. Every player this server knows, with this server's totems live; with {@code net} (a network) also every
     * player on the network and the totems the other servers listed (as fresh as their last leaderboard refresh).
     */
    public static AdminDataPacket snapshot(MinecraftServer server, ServerPlayer viewer, boolean open, @javax.annotation.Nullable Network net) {
        TotemLedger ledger = TotemLedger.get(server);
        VaultLedger vaults = VaultLedger.get(server);
        String here = com.mrgregles.bsp_core.bank.Bank.serverId();
        Map<UUID, List<AdminDataPacket.Totem>> totems = new LinkedHashMap<>();
        Set<UUID> ids = new HashSet<>(ledger.allGranted());
        for (ScoreService.Spot s : ScoreService.spots(server)) {
            totems.computeIfAbsent(s.owner(), k -> new ArrayList<>()).add(new AdminDataPacket.Totem(s.tier(), s.carried(), s.server(), s.dimension(), s.pos()));
        }
        if (net != null) {
            ids.addAll(net.names().keySet());
            for (ScoreService.Spot s : net.spots()) {
                if (!s.server().equals(here)) { // this server's own are the live ones above
                    totems.computeIfAbsent(s.owner(), k -> new ArrayList<>()).add(new AdminDataPacket.Totem(s.tier(), s.carried(), s.server(), s.dimension(), s.pos()));
                }
            }
            ids.addAll(NetworkStorage.vaultOwnersElsewhere());
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            ids.add(player.getUUID());
        }
        ids.addAll(totems.keySet());
        vaults.all().forEach((id, account) -> {
            if (account.vaultCount() > 0) {
                ids.add(id);
            }
        });
        Map<UUID, Integer> adjust = com.mrgregles.bsp_core.score.ScoreAdjust.all(server);
        ids.addAll(adjust.keySet());
        List<AdminDataPacket.Row> rows = new ArrayList<>();
        for (UUID id : ids) {
            List<AdminDataPacket.Totem> list = totems.getOrDefault(id, List.of());
            int points = 0;
            for (AdminDataPacket.Totem t : list) {
                points += ScoreService.tierPoints(t.tier());
            }
            VaultLedger.Account account = vaults.all().get(id);
            // this server's vaults plus, on a network, the player's vaults on the other servers
            int[] coins = account == null ? new int[CoinTier.values().length] : account.coins(), elsewhere = NetworkStorage.vaultCoinsElsewhere(id);
            int value = 0;
            for (CoinTier tier : CoinTier.values()) {
                coins[tier.ordinal()] += elsewhere[tier.ordinal()];
                value += coins[tier.ordinal()] * tier.value();
            }
            String known = net == null ? "" : net.names().getOrDefault(id, "");
            String name = server.getPlayerList().getPlayer(id) != null || known.isEmpty() ? ScoreService.name(server, id) : known;
            int add = adjust.getOrDefault(id, 0);
            rows.add(new AdminDataPacket.Row(id, name, server.getPlayerList().getPlayer(id) != null, Math.max(0, points + add), points, add, list.size(),
                    list.subList(0, Math.min(MAX_TOTEMS, list.size())), coins, value,
                    (account == null ? 0 : account.vaultCount()) + NetworkStorage.vaultBlocksElsewhere(id)));
        }
        rows.sort(Comparator.comparingInt(AdminDataPacket.Row::points).reversed().thenComparing(AdminDataPacket.Row::name, String.CASE_INSENSITIVE_ORDER));
        SeasonData season = SeasonData.get(server);
        return new AdminDataPacket(open, Admins.isAdmin(viewer), here, net != null, season.number, season.day(), season.lastWinner, season.lastWinnerPoints, season.holderHours, minutesToHolderReward(season), decoyRanges(),
                com.mrgregles.bsp_core.BSPConfig.CHUNKS_OWNER_ONLINE.get(),
                rows.subList(0, Math.min(MAX_ROWS, rows.size())));
    }

    /** The four Decoy Totem compass ranges (0 to 3 Range Coils), from the config. */
    public static int[] decoyRanges() {
        List<? extends Integer> list = com.mrgregles.bsp_core.BSPConfig.DECOY_RANGES.get();
        int[] out = new int[4];
        for (int i = 0; i < 4; i++) {
            out[i] = com.mrgregles.bsp_core.BSPConfig.levelValue(list, i + 1, 24);
        }
        return out;
    }

    /** Chooses whether totems keep their chunks loaded while the owner is offline, and writes it to the server config file. */
    public static void setChunksOnlineOnly(MinecraftServer server, boolean onlineOnly) {
        com.mrgregles.bsp_core.BSPConfig.CHUNKS_OWNER_ONLINE.set(onlineOnly);
        com.mrgregles.bsp_core.BSPConfig.CHUNKS_OWNER_ONLINE.save();
        com.mrgregles.bsp_core.chunk.ChunkLoading.refresh(server);
    }

    /** Changes one of those ranges and writes it to the server config file. */
    public static void setDecoyRange(int index, int blocks) {
        int[] now = decoyRanges();
        if (index < 0 || index >= now.length) {
            return;
        }
        now[index] = Math.max(1, Math.min(512, blocks));
        List<Integer> list = new ArrayList<>();
        for (int v : now) {
            list.add(v);
        }
        com.mrgregles.bsp_core.BSPConfig.DECOY_RANGES.set(list);
        com.mrgregles.bsp_core.BSPConfig.DECOY_RANGES.save();
    }

    /** Opens the panel for a moderator or admin; tells anyone else they may not. */
    public static void open(ServerPlayer player) {
        if (!Admins.isModerator(player)) {
            player.displayClientMessage(Component.translatable("message.bsp_core.admin.denied").withStyle(ChatFormatting.RED), true);
            return;
        }
        send(player, true);
    }

    // ------------------------------------------------------------------ actions

    /** Puts every totem of {@code target} back to Tier I with no upgrades. Returns how many were reset. */
    public static int resetTotems(MinecraftServer server, UUID target) {
        int n = 0;
        for (GlobalPos pos : new ArrayList<>(TotemLedger.get(server).placedFor(target))) {
            ServerLevel level = server.getLevel(pos.dimension());
            if (level != null && level.getBlockEntity(pos.pos()) instanceof ShatterTotemBlockEntity totem) {
                totem.resetUpgrades();
                totem.setTier(0);
                n++;
            }
        }
        ServerPlayer online = server.getPlayerList().getPlayer(target);
        if (online != null) {
            for (int i = 0; i < online.getInventory().getContainerSize(); i++) {
                ItemStack stack = online.getInventory().getItem(i);
                if (TotemInventories.isTotem(stack)) {
                    stack.getOrCreateTag().put(TotemUpgrades.TAG_UPGRADES, TotemUpgrades.stamp(new CompoundTag()));
                    n++;
                }
            }
            online.inventoryMenu.sendAllDataToRemote();
        }
        ScoreService.markDirty();
        return n;
    }

    private static void giveFreshTotem(ServerPlayer player) {
        ItemStack totem = new ItemStack(ModItems.SHATTER_TOTEM.get());
        new TotemOwner(player.getUUID(), player.getGameProfile().getName()).applyTo(totem);
        com.mrgregles.bsp_core.totem.TotemIdentity.stampSeason(totem, SeasonData.get(player.server).number);
        TotemInventories.giveBack(player, totem);
        player.displayClientMessage(Component.translatable("message.bsp_core.season.fresh_totem").withStyle(ChatFormatting.GOLD), false);
        ScoreService.markDirty();
    }

    /**
     * Brings a player up to the current season. A player who last played in an earlier season has
     * any totem they still carry removed and is given their one fresh Tier I totem. On a network
     * the database decides, so they get it once, on whichever server they join first.
     */
    public static void seasonCheck(ServerPlayer player) {
        if (NetworkStorage.down()) {
            return; // the network decides who has had this season's totem: once it connects (NetworkStorage.connected)
        }
        SeasonData season = SeasonData.get(player.server);
        int number = season.number;
        if (PlayerPersistent.seasonSeen(player) >= number) {
            return;
        }
        if (number <= 1) {
            PlayerPersistent.setSeasonSeen(player, number);
            return;
        }
        if (NetworkStorage.enabled()) {
            UUID id = player.getUUID();
            NetworkStorage.claimSeason(number, id, result -> {
                if (result == NetworkStorage.CLAIM_FAILED || player.hasDisconnected() || SeasonData.get(player.server).number != number) {
                    return; // database unreachable, or things moved on: the next login tries again
                }
                if (PlayerPersistent.seasonSeen(player) >= number) {
                    return; // their first-join totem arrived in the meantime, and it is this season's
                }
                retire(player, TotemInventories.removeAll(player));
                PlayerPersistent.setSeasonSeen(player, number);
                if (result == NetworkStorage.CLAIM_OK) {
                    giveFreshTotem(player);
                }
            });
            return;
        }
        boolean granted = TotemLedger.get(player.server).hasBeenGranted(player.getUUID()) || PlayerPersistent.isTotemGranted(player);
        PlayerPersistent.setSeasonSeen(player, number);
        if (granted) { // a player who has never had a totem gets their first one from the first-join grant instead
            retire(player, TotemInventories.removeAll(player));
            giveFreshTotem(player);
        }
    }

    /** The totems a season check took: retired, so they are not reissued as lost and a copy of them is a husk. */
    private static void retire(ServerPlayer player, List<ItemStack> removed) {
        TotemLedger ledger = TotemLedger.get(player.server);
        for (ItemStack t : removed) {
            UUID id = com.mrgregles.bsp_core.totem.TotemIdentity.id(t);
            if (id != null) {
                ledger.forget(id);
            }
        }
    }

    /** Removes every totem on this server: placed, lying on the ground in loaded chunks, and carried. */
    public static void wipeTotems(MinecraftServer server) {
        TotemLedger ledger = TotemLedger.get(server);
        Map<UUID, Set<GlobalPos>> placed = new HashMap<>();
        ledger.allPlaced().forEach((owner, positions) -> placed.put(owner, new HashSet<>(positions)));
        for (Set<GlobalPos> positions : placed.values()) {
            for (GlobalPos pos : positions) {
                ServerLevel level = server.getLevel(pos.dimension());
                if (level != null && level.getBlockEntity(pos.pos()) instanceof ShatterTotemBlockEntity) {
                    level.removeBlock(pos.pos(), false);
                }
                ledger.recordRemoved(pos);
            }
        }
        for (ServerLevel level : server.getAllLevels()) {
            List<Entity> drops = new ArrayList<>();
            for (Entity e : level.getAllEntities()) {
                if (e instanceof ShatterTotemItemEntity) {
                    drops.add(e);
                }
            }
            drops.forEach(e -> ((ShatterTotemItemEntity) e).destroy());
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            TotemInventories.removeAll(player);
        }
        // every totem is gone: none may come back as "lost" (a held one would be reissued 3 s later), any copy that turns up is a husk
        ledger.retireAll();
        ScoreService.markDirty();
    }

    /** Whether items for this online player must wait as owed: a season reset still has to wipe them, which would take the items too. */
    public static boolean owedUntilWiped(ServerPlayer online) {
        return online != null && SeasonReset.due(online);
    }

    /** Gives items to a player wherever they are: now if they are on this server, otherwise when they next log in (on any server of a network). */
    public static void deliver(MinecraftServer server, UUID id, List<ItemStack> items, String messageKey) {
        if (items.isEmpty()) {
            return;
        }
        ServerPlayer online = server.getPlayerList().getPlayer(id);
        if (owedUntilWiped(online)) {
            // a season reset is still to wipe them (they are about to be sent off): anything given now would go with the wipe, so it
            // is owed as to someone offline, and handed over after the wipe at their next login, on whichever server
            online = null;
        }
        if (online != null && !LoginSettle.canReceive(online)) {
            SeasonData season = SeasonData.get(server); // not settled yet, or dead: handed over at the settle or the respawn
            List<ItemStack> owed = season.pendingItems.computeIfAbsent(id, k -> new ArrayList<>());
            items.forEach(stack -> owed.add(stack.copy()));
            season.setDirty();
        } else if (online != null) {
            List<ItemStack> totems = new ArrayList<>(), rest = new ArrayList<>();
            items.forEach(stack -> (TotemInventories.isTotem(stack) ? totems : rest).add(stack));
            com.mrgregles.bsp_core.api.BspTransfer.handBack(online, totems, rest.isEmpty() ? messageKey : null);
            if (!rest.isEmpty()) {
                giveItems(online, rest, messageKey);
            }
        } else if (NetworkStorage.enabled()) {
            List<String> encoded = new ArrayList<>();
            items.forEach(stack -> encoded.add(stack.save(new CompoundTag()).toString()));
            NetworkStorage.addPending(id, encoded);
        } else {
            SeasonData season = SeasonData.get(server);
            List<ItemStack> owed = season.pendingItems.computeIfAbsent(id, k -> new ArrayList<>());
            items.forEach(stack -> owed.add(stack.copy()));
            season.setDirty();
        }
    }

    /** Adds the items, dropping what does not fit; a live totem that reaches it anyway goes in by {@link TotemInventories#giveBack}, never dropped. */
    public static void giveItems(ServerPlayer player, List<ItemStack> items, String messageKey) {
        for (ItemStack stack : items) {
            ItemStack out = stack.copy();
            if (TotemInventories.isTotem(out)) {
                TotemInventories.giveBack(player, out);
            } else if (!player.getInventory().add(out)) {
                player.drop(out, false);
            }
        }
        player.displayClientMessage(Component.translatable(messageKey).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);
    }

    /** Tells everyone a season is over, and brings every online player into the new one. */
    public static void announceSeason(MinecraftServer server, int ended, String winner, int points) {
        Component note = winner.isEmpty() ? Component.translatable("message.bsp_core.season.ended", ended)
                : Component.translatable("message.bsp_core.season.ended_winner", ended, winner, points);
        server.getPlayerList().broadcastSystemMessage(note.copy().withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);
        for (ServerPlayer player : new ArrayList<>(server.getPlayerList().getPlayers())) {
            seasonCheck(player);
        }
    }

    /** Ends the season: see the class comment. Returns how many players are online to get their fresh totem at once. */
    public static int endSeason(MinecraftServer server, String by) {
        return endSeason(server, by, false, false);
    }

    private static int endSeason(MinecraftServer server, String by, boolean fullReset, boolean seasonReset) {
        return endSeason(server, by, fullReset, seasonReset, System.currentTimeMillis());
    }

    /** {@code startMs}: when the new season starts (a season reset passes the time its shared clear wrote, the same on every server). */
    private static int endSeason(MinecraftServer server, String by, boolean fullReset, boolean seasonReset, long startMs) {
        SeasonData season = SeasonData.get(server);
        // on a network the standings are the whole network's board
        List<ScoreService.Entry> standings = NetworkStorage.enabled() ? ScoreService.board() : ScoreService.local(server);
        season.lastWinner = standings.isEmpty() ? "" : standings.get(0).name();
        season.lastWinnerPoints = standings.isEmpty() ? 0 : standings.get(0).points();

        // prizes: each of the top three gets their row, and the rows are emptied for the next season
        for (int place = 0; place < SeasonData.PLACES && place < standings.size(); place++) {
            List<ItemStack> prize = new ArrayList<>();
            for (int i = 0; i < SeasonData.PER_PLACE; i++) {
                ItemStack stack = season.rewards.getStackInSlot(place * SeasonData.PER_PLACE + i);
                if (!stack.isEmpty()) {
                    prize.add(com.mrgregles.bsp_core.credit.StoreCredit.blank(stack.copy())); // a store credit ticket is minted fresh for the winner
                }
            }
            // into the winner's prize compartment of the Safety Deposit Box (SR4): never the inventory, which a season reset wipes
            UUID winner = standings.get(place).id();
            com.mrgregles.bsp_core.bank.PrizeBox.add(server, winner, prize, season.number, place + 1);
            if (!prize.isEmpty()) {
                NetworkStorage.tellOrKeep(server, winner, Component.translatable("message.bsp_core.season.prize_box", place + 1, season.number)
                        .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
            }
            giveGroup(server, winner, season.prizeGroups[place], place + 1, season.number);
            BSPCore.LOGGER.info("Season prize for place {}: {} stacks to {}", place + 1, prize.size(), standings.get(place).name());
        }
        for (int i = 0; i < Math.min(standings.size(), SeasonData.PLACES) * SeasonData.PER_PLACE; i++) {
            season.rewards.setStackInSlot(i, ItemStack.EMPTY); // rows of places nobody reached stay for next season
        }

        wipeTotems(server);
        com.mrgregles.bsp_core.score.ScoreAdjust.clearAll(server); // scores set by hand belong to the season that ended
        int ended = season.number;
        season.number++;
        season.startMs = startMs;
        if (seasonReset) {
            season.resetMs = startMs;
            season.resetEpoch++; // every player is wiped at their next login (SeasonReset.onSettle); the other servers apply it when they read it
        }
        season.setDirty();
        prizesChanged();
        SeasonSync.publish(server); // the other servers of a network pick the new season up and wipe their own totems
        announceSeason(server, ended, season.lastWinner, season.lastWinnerPoints);
        BSPCore.LOGGER.info("Season {} ended by {}. Winner: {} ({} points).", ended, by, season.lastWinner, season.lastWinnerPoints);
        if (!seasonReset) { // a season reset posts its own, once its records here are cleared (SeasonReset.applyHere)
            SeasonReset.post(new com.mrgregles.bsp_core.api.event.SeasonEvent.Ended(server, ended, fullReset, by));
        }
        return server.getPlayerList().getPlayerCount();
    }

    /**
     * Gives the winner of a place that place's LuckPerms group (SR5), through LuckPerms' own command so it is saved, logged and pushed
     * to every server. Nothing for an empty group or a server without LuckPerms (logged). A season reset never takes it away.
     */
    static void giveGroup(MinecraftServer server, UUID winner, String group, int place, int season) {
        if (group == null || group.isBlank()) {
            return;
        }
        if (!group.matches("[A-Za-z0-9_.-]+")) {
            BSPCore.LOGGER.warn("Season {}: the prize group of place {} is not a valid group name: {}", season, place, group);
            return;
        }
        if (!net.minecraftforge.fml.ModList.get().isLoaded("luckperms")) {
            BSPCore.LOGGER.warn("Season {}: LuckPerms is not on this server, so the winner of place {} was not given the group {}; give it by hand", season, place, group);
            return;
        }
        var source = server.createCommandSourceStack().withSuppressedOutput();
        server.getCommands().performPrefixedCommand(source, "lp user " + winner + " parent add " + group);
        BSPCore.LOGGER.info("Season {}: LuckPerms was asked to give the winner of place {} ({}) the group {} (its own log says whether the group exists)", season, place, winner, group);
    }

    /** Removes every Shatter Coin this server can reach: vaults, interest, factory trays and online players. Offline players lose theirs at login. */
    public static void wipeCoins(MinecraftServer server, int epoch) {
        VaultLedger vaults = VaultLedger.get(server);
        int blocks = 0, trays = 0;
        for (VaultLedger.Account account : vaults.all().values()) {
            for (GlobalPos pos : account.positions()) {
                ServerLevel level = server.getLevel(pos.dimension());
                if (level != null && level.getBlockEntity(pos.pos()) instanceof com.mrgregles.bsp_core.vault.CoinVaultBlockEntity vault) {
                    for (int i = 0; i < vault.getItems().getSlots(); i++) {
                        vault.getItems().setStackInSlot(i, ItemStack.EMPTY);
                    }
                    blocks++;
                }
            }
        }
        vaults.clearEarnings();
        for (Set<GlobalPos> positions : com.mrgregles.bsp_core.data.FactoryLedger.get(server).all().values()) {
            for (GlobalPos pos : new ArrayList<>(positions)) {
                ServerLevel level = server.getLevel(pos.dimension());
                if (level != null && level.getBlockEntity(pos.pos()) instanceof com.mrgregles.bsp_core.coin.CoinFactoryBlockEntity factory) {
                    factory.getItems().setStackInSlot(com.mrgregles.bsp_core.coin.CoinFactoryBlockEntity.SLOT_OUTPUT, ItemStack.EMPTY);
                    trays++;
                }
            }
        }
        SeasonData season = SeasonData.get(server);
        season.coinEpoch = epoch;
        season.setDirty();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            stripCoins(player, epoch);
        }
        BSPCore.LOGGER.info("Coin wipe (epoch {}): emptied {} vault blocks and {} factory trays; coins removed from players", epoch, blocks, trays);
    }

    /** End season, plus every Shatter Coin removed. Returns how many players are online to get their fresh totem at once. */
    public static int fullReset(MinecraftServer server, String by) {
        BSPCore.LOGGER.info("FULL RESET by {}", by);
        wipeCoins(server, SeasonData.get(server).coinEpoch + 1);
        return endSeason(server, by, true, false);
    }

    /** The season reset's end of the season ({@link SeasonReset}): a full reset that also raises the reset number. Returns the season that ended. */
    static int seasonResetEnd(MinecraftServer server, String by, long startMs) {
        BSPCore.LOGGER.info("SEASON RESET by {}", by);
        int ended = SeasonData.get(server).number;
        wipeCoins(server, SeasonData.get(server).coinEpoch + 1);
        endSeason(server, by, true, true, startMs);
        return ended;
    }

    /** Opens the season prize rows: admins can change them, moderators can only look. */
    public static void openRewards(ServerPlayer player) {
        SeasonData season = SeasonData.get(player.server);
        boolean edit = Admins.isAdmin(player);
        net.minecraftforge.network.NetworkHooks.openScreen(player, new net.minecraft.world.SimpleMenuProvider(
                (id, inv, p) -> new SeasonRewardsMenu(id, inv, season.rewards, edit, season.prizeGroups), Component.translatable("gui.bsp_core.rewards.title", season.number)),
                buf -> {
                    buf.writeBoolean(edit);
                    for (String g : season.prizeGroups) {
                        buf.writeUtf(com.mrgregles.bsp_core.network.BSPNetwork.cut(g, SeasonData.GROUP_MAX), SeasonData.GROUP_MAX);
                    }
                });
    }

    /**
     * Pays everyone who holds a totem now one copy of the holder row for each totem they hold.
     * Returns how many players were paid, or -1 if the row is empty.
     */
    public static int rewardHolders(MinecraftServer server, String by) {
        SeasonData season = SeasonData.get(server);
        List<ItemStack> set = new ArrayList<>();
        for (int i = 0; i < SeasonData.PER_PLACE; i++) {
            ItemStack stack = season.rewards.getStackInSlot(SeasonData.HOLDER_ROW * SeasonData.PER_PLACE + i);
            if (!stack.isEmpty()) {
                set.add(com.mrgregles.bsp_core.credit.StoreCredit.blank(stack.copy())); // handed out again and again: tickets are minted fresh each time
            }
        }
        season.lastHolderMs = System.currentTimeMillis();
        season.setDirty();
        SeasonSync.publish(server);
        if (set.isEmpty()) {
            return -1;
        }
        int paid = 0;
        for (ScoreService.Entry e : NetworkStorage.enabled() ? ScoreService.board() : ScoreService.local(server)) {
            if (e.totems() <= 0) {
                continue;
            }
            paid++;
            // one copy of the row for every totem held, so holding more pays more
            List<ItemStack> share = new ArrayList<>();
            for (int n = 0; n < e.totems(); n++) {
                set.forEach(s -> share.add(s.copy()));
            }
            deliver(server, e.id(), share, "message.bsp_core.season.reward");
        }
        BSPCore.LOGGER.info("Holder reward ({}): {} players paid", by, paid);
        return paid;
    }

    public static void setHolderHours(MinecraftServer server, int hours) {
        SeasonData season = SeasonData.get(server);
        season.holderHours = Math.max(0, Math.min(999, hours));
        season.lastHolderMs = System.currentTimeMillis(); // the first automatic payout is one full interval from now
        season.settingsRev = System.currentTimeMillis();
        season.setDirty();
        SeasonSync.publish(server);
    }

    /** Minutes until the next automatic holder reward, or -1 when it is off. */
    public static int minutesToHolderReward(SeasonData season) {
        if (season.holderHours <= 0) {
            return -1;
        }
        return (int) Math.max(0, (season.lastHolderMs + season.holderHours * 3_600_000L - System.currentTimeMillis()) / 60_000L);
    }

    /**
     * Hands over whatever a player missed while offline. The prizes are sent at once; everything that touches the inventory or
     * the player's saved data waits for an inventory sync mod's restore when one is installed ({@link LoginSettle}).
     */
    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        BSPNetwork.sendTo(player, prizePacket(player.server));
        if (LoginSettle.waitsForRestore()) {
            LoginSettle.hold(player);
        } else {
            settle(player);
        }
    }

    /**
     * The part of a login that touches the inventory, once it is settled: coins from an older epoch are stripped, the season
     * check runs, and the items owed to the player (kept here, then from the shared database) are handed over. Never on a
     * dead player (they logged in on the death screen): a dead entity's inventory does not pass to the respawned one, so the
     * settle waits for the respawn and runs on the new entity ({@link LoginSettle#onRespawn}).
     */
    public static void settle(ServerPlayer player) {
        if (player.isDeadOrDying()) {
            LoginSettle.afterRespawn(player);
            return;
        }
        PlayerReset.onSettle(player); // a reset still to do here wipes what they carry first, so what the settle hands over is kept
        SeasonReset.onSettle(player); // likewise a season reset they have not been through yet
        SeasonData season = SeasonData.get(player.server);
        if (PlayerPersistent.coinEpoch(player) < season.coinEpoch) {
            stripCoins(player, season.coinEpoch); // a full reset happened while they were away
        }
        com.mrgregles.bsp_core.raid.RaidKitGuard.onSettle(player); // raid kit gear restored from anywhere goes; coins owed back are paid
        handOverOwed(player); // first: an old-season totem kept for them is then taken by the season check, not handed over after it
        seasonCheck(player);
        com.mrgregles.bsp_core.event.FirstJoinHandler.check(player);
        if (LoginSettle.waitsForRestore()) {
            // after the restore, which would otherwise put back the logout records this consumed from the old saved data
            com.mrgregles.bsp_core.event.TotemLogoutHandler.returnPlaced(player);
        }
    }

    /** Hands a living, settled player the items kept here for them, then collects what the shared database holds. */
    public static void handOverOwed(ServerPlayer player) {
        if (!LoginSettle.canReceive(player)) {
            return;
        }
        SeasonData season = SeasonData.get(player.server);
        List<ItemStack> owed = season.pendingItems.remove(player.getUUID());
        if (owed != null && !owed.isEmpty()) {
            season.setDirty();
            // as the network fetch does: totems by the totem route (ledger, departure record, never dropped), the rest as before
            List<ItemStack> totems = new ArrayList<>(), rest = new ArrayList<>();
            owed.forEach(stack -> (TotemInventories.isTotem(stack) ? totems : rest).add(stack));
            com.mrgregles.bsp_core.api.BspTransfer.handBack(player, totems, "message.bsp_core.transfer.arrived");
            if (!rest.isEmpty()) {
                giveItems(player, rest, "message.bsp_core.season.delivery");
            }
        }
        SeasonSync.fetchPending(player.server);
    }
}
