package com.mrgregles.bsp_core.storage;

import com.mrgregles.bsp_core.BSPConfig;
import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.data.FactoryLedger;
import com.mrgregles.bsp_core.data.TotemLedger;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/**
 * Optional network-wide storage. BSP-Core always keeps its records in the world (the ledgers), so
 * a single server needs nothing more. With {@code storage.mode = "mysql"} the same records are also
 * written to a MySQL database shared by every server of the network, which makes these things
 * network-wide: one first-join totem per player, the factory slice limit, the list of placed
 * totems, the leaderboard, Coin Vault totals and the vault block limit, seasons and full resets,
 * the season prizes and holder reward, and the delivery of items owed to a player.
 *
 * <p>All database work happens on one background thread. Nothing here blocks the server thread;
 * answers come back through callbacks that run on the server thread. If the database cannot be
 * reached the server keeps working from its local records and logs the problem.
 */
@Mod.EventBusSubscriber(modid = BSPCore.MODID)
public final class NetworkStorage {
    /** Result of asking the network whether this server may hand out a first-join totem. */
    public static final int CLAIM_GRANTED_ELSEWHERE = 0, CLAIM_OK = 1, CLAIM_FAILED = -1;

    @Nullable
    private static volatile MySqlStore store;
    private static volatile RedisLink redis;
    @Nullable
    private static ExecutorService worker;
    @Nullable
    private static MinecraftServer server;
    /** While the server stops: answers from the storage thread wait here and are run before the world is saved. */
    private static final java.util.concurrent.ConcurrentLinkedQueue<Runnable> late = new java.util.concurrent.ConcurrentLinkedQueue<>();
    private static volatile boolean stopping;
    /** Whether this server's local records were copied to the database ({@code /bsp storage migrate}), as read at the start. */
    private static volatile boolean migratedHere = true;
    /** The factory slices each player owns on the other servers, as last read: at login, on placing, and every five minutes for owners with slices here. */
    private static final Map<UUID, List<FactoryLedger.Slice>> slicesElsewhere = new ConcurrentHashMap<>();
    /** True once this connection has read the slices the owners here have on other servers: until then the team limit keeps each slice's saved state. */
    private static volatile boolean slicesRead;
    /** What each player keeps in Coin Vaults on the other servers, as last read: five coin counts, blocks, the Illyrium-interest flag and the prize-roll flag. */
    private static volatile Map<UUID, int[]> vaultsElsewhere = Map.of();
    private static final int[] NO_VAULTS = new int[8];
    /** True once this connection has read the other servers' vaults: until then nobody can tell which server pays a player's Illyrium and prize rolls. */
    private static volatile boolean vaultsKnown;

    public static boolean vaultsKnown() {
        return vaultsKnown;
    }
    /** The steals running on the other servers, as last read. */
    private static volatile List<RemoteSteal> stealsElsewhere = List.of();
    /** The marketplace while network storage is on (made when the database connects). */
    @Nullable
    private static volatile com.mrgregles.bsp_core.market.NetworkMarket market;
    private static volatile com.mrgregles.bsp_core.market.NetworkOrders orders;
    private static volatile com.mrgregles.bsp_core.bounty.NetworkBounties bounties;

    /** A steal running on another server of the network: where, whose totem, who is stealing, and when it started and is expected to end (wall-clock ms). */
    /**
     * A player online on another server of the network. {@code dim} and the block are where they were at {@code posMs}, written only
     * for players in an alliance ({@code dim} "" when never written).
     */
    public record OnlinePlayer(UUID id, String name, String server, String dim, int x, int y, int z, long posMs) {
        public OnlinePlayer(UUID id, String name, String server) {
            this(id, name, server, "", 0, 0, 0, 0L);
        }
    }

    /** Where a player online here is, for their allies on the other servers. */
    public record Position(UUID id, String dim, int x, int y, int z) {}

    public record RemoteSteal(String serverId, String dimension, int x, int y, int z, @Nullable UUID owner, UUID thief, String thiefName, long startedMs, long endsMs) {}

    /** A placed totem on this server with its upgrade levels in the column's text form ({@link RemoteTotemLevels#encode}). */
    public record TotemLevels(UUID owner, GlobalPos pos, String levels) {}

    private NetworkStorage() {}

    private interface Work {
        void run(MySqlStore s) throws SQLException;
    }

    private static ExecutorService redisWorker;

    /**
     * Redis's own thread: publishing and Redis calls never wait behind the database (or the database behind a slow Redis).
     * At most 1,000 messages wait; past that the oldest are dropped, since the database polling still carries what they said.
     */
    private static synchronized ExecutorService redisWorker() {
        if (redisWorker == null || redisWorker.isShutdown()) {
            redisWorker = new java.util.concurrent.ThreadPoolExecutor(1, 1, 0L, java.util.concurrent.TimeUnit.MILLISECONDS,
                    new java.util.concurrent.LinkedBlockingQueue<>(1000), r -> {
                        Thread t = new Thread(r, "BSP-Core redis publish");
                        t.setDaemon(true);
                        return t;
                    }, (r, pool) -> {
                        if (!pool.isShutdown()) {
                            pool.getQueue().poll();
                            pool.execute(r);
                            BSPCore.LOGGER.warn("BSP-Core redis: more than 1,000 messages waiting; the oldest was dropped");
                        }
                    });
        }
        return redisWorker;
    }

    private static synchronized ExecutorService worker() {
        if (worker == null || worker.isShutdown()) {
            worker = Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "BSP-Core storage");
                t.setDaemon(true);
                return t;
            });
        }
        return worker;
    }

    private static MySqlStore fromConfig() {
        return new MySqlStore(NetworkConfig.DB_HOST.get(), NetworkConfig.DB_PORT.get(), NetworkConfig.DB_DATABASE.get(), NetworkConfig.DB_USER.get(),
                NetworkConfig.DB_PASSWORD.get(), NetworkConfig.DB_TABLE_PREFIX.get(), NetworkConfig.DB_SSL.get(), BSPConfig.STORAGE_SERVER_ID.get());
    }

    private static RedisLink redisFromConfig(java.util.function.Consumer<String[]> onMessage) {
        return new RedisLink(NetworkConfig.REDIS_HOST.get(), NetworkConfig.REDIS_PORT.get(), NetworkConfig.REDIS_PASSWORD.get(), NetworkConfig.REDIS_SSL.get(),
                NetworkConfig.REDIS_DB.get(), BSPConfig.REDIS_CHANNEL.get(), BSPConfig.STORAGE_SERVER_ID.get(), onMessage);
    }

    /**
     * True on the server built into a game client: a single-player or LAN world (BSP-InventorySync request R7). The client pack
     * ships the servers' configs as defaults, so such a world would otherwise join the network's database as the server its
     * config names. Not {@code isDedicatedServer()}: the GameTest server answers false to that too, and counts as dedicated here.
     */
    public static boolean singlePlayer() {
        net.minecraftforge.api.distmarker.Dist dist = net.minecraftforge.fml.loading.FMLEnvironment.dist;
        return dist != null && dist.isClient() && net.minecraftforge.server.ServerLifecycleHooks.getCurrentServer() != null;
    }

    /** Whether a server joins the network database: {@code storage.mode = "mysql"}, and never in a single-player or LAN world. */
    public static boolean networkWanted(String mode, boolean singlePlayer) {
        return !singlePlayer && "mysql".equalsIgnoreCase(mode);
    }

    private static final String SINGLE_PLAYER = "Network storage stays off in a single-player or LAN world: records are kept in this world only, "
            + "whatever storage.mode and the database settings say.";

    /** True when this server is meant to keep its records on the network (a dedicated server with storage.mode "mysql"), connected or not. */
    public static boolean countsWanted() {
        MinecraftServer s = server;
        return s != null && networkWanted(BSPConfig.STORAGE_MODE.get(), singlePlayer());
    }

    /**
     * True on a network server whose database is not connected: in the seconds after the start before it connects, or for good
     * when it could not. Its local records are only a cache then, so nothing that the network keeps (money, grants, claims) may
     * be decided on them.
     */
    public static boolean down() {
        return countsWanted() && (!enabled() || market == null); // connected only once the network's market is built too
    }

    /** Whether this server's local records are in the network database (or it has none to copy up): only then may a full read drop local ones. */
    public static boolean migratedHere() {
        return migratedHere;
    }

    /** True while this server is writing to and reading from the network database. */
    public static boolean enabled() {
        return store != null;
    }

    private static void onServer(Runnable r) {
        if (stopping) {
            late.add(r);
            return;
        }
        MinecraftServer s = server;
        if (s != null) {
            s.execute(r);
        }
    }

    /** Runs database work in the background if network storage is on; problems are logged, never thrown. */
    private static void async(String what, Work work) {
        MySqlStore s = store;
        if (s == null) {
            return;
        }
        worker().execute(() -> {
            try {
                work.run(s);
            } catch (SQLException | RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core storage: could not {}: {}", what, e.toString());
            }
        });
    }

    /** Tells the other servers something changed, over Redis if it is on; harmless without it. Runs on Redis's own thread. */
    private static void publish(String kind, String payload) {
        RedisLink r = redis;
        if (r != null) {
            redisWorker().execute(() -> r.publish(kind, payload));
        }
    }

    /** Machine tracking's live messages between servers (watch lists and readings, {@code TrackerRelay}); false without Redis. */
    public static boolean trackerPublish(String kind, String payload) {
        RedisLink r = redis;
        if (r == null) {
            return false;
        }
        redisWorker().execute(() -> r.publish(kind, payload));
        return true;
    }

    /**
     * Hands a message to a listener outside the game servers (the Discord bot) on its own Redis channel, on the storage thread.
     * False when this server has no Redis link, so nothing can reach the listener.
     */
    public static boolean publishTo(String channel, String message) {
        RedisLink r = redis;
        if (r == null) {
            return false;
        }
        redisWorker().execute(() -> {
            if (!r.publishTo(channel, message)) {
                BSPCore.LOGGER.warn("BSP-Core redis: could not publish on {} ({})", channel, r.lastError());
            }
        });
        return true;
    }

    /** Work on the Redis link, run on the storage thread. */
    public interface RedisWork<T> {
        T run(RedisLink redis) throws java.io.IOException;
    }

    /** Runs {@code work} on the storage thread and hands its answer back on the server thread: null when Redis is off here or the work failed (logged). */
    public static <T> void redis(String what, RedisWork<T> work, Consumer<T> then) {
        RedisLink r = redis;
        if (r == null) {
            then.accept(null);
            return;
        }
        redisWorker().execute(() -> {
            T answer = null;
            try {
                answer = work.run(r);
            } catch (java.io.IOException | RuntimeException e) {
                BSPCore.LOGGER.warn("BSP-Core redis: could not {}: {}", what, e.toString());
            }
            T done = answer;
            onServer(() -> then.accept(done));
        });
    }

    /** A message from another server (Redis thread): refresh what it names, on the server thread. */
    private static void onRedisMessage(String[] msg) {
        MinecraftServer srv = server;
        if (srv == null) {
            return;
        }
        String kind = msg[0], payload = msg[2];
        srv.execute(() -> {
            switch (kind) {
                case "mbox" -> {
                    // a market Collect box changed on another server (a lot closed into it): a player here sees it at once
                    try {
                        UUID id = UUID.fromString(payload);
                        var m = market();
                        if (m != null && srv.getPlayerList().getPlayer(id) != null) {
                            m.refreshBox(id);
                        }
                    } catch (IllegalArgumentException ignored) {
                        // not a player id
                    }
                }
                case "lottery" -> com.mrgregles.bsp_core.lottery.LotteryDraw.onMessage(srv, payload);
                case "bank", "box" -> {
                    try {
                        UUID id = UUID.fromString(payload);
                        if (id.equals(com.mrgregles.bsp_core.market.Market.POT)) {
                            com.mrgregles.bsp_core.bank.Bank.refresh(srv, id); // the lottery pot is never online, but /bsp market pot reads it here
                        } else if (srv.getPlayerList().getPlayer(id) != null) {
                            com.mrgregles.bsp_core.bank.Bank.refresh(srv, id);
                            if (kind.equals("box") && srv.getPlayerList().getPlayer(id).containerMenu instanceof com.mrgregles.bsp_core.bank.DepositBoxMenu) {
                                srv.getPlayerList().getPlayer(id).closeContainer(); // the box changed elsewhere: reopen to see it
                            }
                        }
                    } catch (IllegalArgumentException ignored) {
                        // not a player id
                    }
                }
                case "notice" -> collectNotices(srv);
                case "totem_return" -> {
                    if (payload.equals(BSPConfig.STORAGE_SERVER_ID.get())) {
                        collectTotemReturns(srv);
                    }
                }
                case "looks" -> {
                    try {
                        lookOwnerRead(srv, UUID.fromString(payload), () -> {}); // a player's looks changed on another server
                    } catch (IllegalArgumentException ignored) {
                        // not a player id
                    }
                }
                case "tracker_watch" -> com.mrgregles.bsp_core.tracking.TrackerRelay.onWatch(srv, payload);
                case "tracker_snap" -> com.mrgregles.bsp_core.tracking.TrackerRelay.onSnap(srv, payload);
                case "tracker" -> {
                    try {
                        UUID id = UUID.fromString(payload);
                        if (srv.getPlayerList().getPlayer(id) != null) {
                            trackerRead(srv, id, () -> {}); // an online player's tags or layout changed on another server
                        }
                    } catch (IllegalArgumentException ignored) {
                        // not a player id
                    }
                }
                case "steal" -> refreshSteals();
                case "totem_destroyed" -> {
                    try {
                        com.mrgregles.bsp_core.totem.TotemWipe.destroyedElsewhere(srv, UUID.fromString(payload));
                    } catch (IllegalArgumentException ignored) {
                        // not a totem id
                    }
                }
                case "online" -> refreshOnline();
                case "team_invite" -> {
                    int sp = payload.indexOf(' ');
                    if (sp > 0 && payload.substring(0, sp).equals(BSPConfig.STORAGE_SERVER_ID.get())) {
                        try {
                            com.mrgregles.bsp_core.team.Teams.onRemote(srv, msg[1], net.minecraft.nbt.TagParser.parseTag(payload.substring(sp + 1)));
                        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
                            BSPCore.LOGGER.warn("BSP-Core team: an unreadable invite message from {}: {}", msg[1], e.getMessage());
                        }
                    }
                }
                case "team" -> {
                    try {
                        if (payload.startsWith("-")) {
                            com.mrgregles.bsp_core.team.TeamSync.apply(srv, List.of(), UUID.fromString(payload.substring(1)));
                        } else {
                            teamReload(UUID.fromString(payload));
                        }
                    } catch (IllegalArgumentException ignored) {
                        // not a team id
                    }
                }
                case "alliance" -> {
                    try {
                        if (payload.startsWith("-")) {
                            com.mrgregles.bsp_core.team.AllianceSync.apply(srv, List.of(), UUID.fromString(payload.substring(1)), null, false, false);
                        } else {
                            allianceReload(UUID.fromString(payload));
                        }
                    } catch (IllegalArgumentException ignored) {
                        // not an alliance id
                    }
                }
                case "alliance_invite" -> {
                    int sp = payload.indexOf(' ');
                    if (sp > 0 && payload.substring(0, sp).equals(BSPConfig.STORAGE_SERVER_ID.get())) {
                        try {
                            com.mrgregles.bsp_core.team.Alliances.onRemote(srv, msg[1], net.minecraft.nbt.TagParser.parseTag(payload.substring(sp + 1)));
                        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
                            BSPCore.LOGGER.warn("BSP-Core alliances: an unreadable invite message from {}: {}", msg[1], e.getMessage());
                        }
                    }
                }
                case "alliance_broken" -> {
                    try {
                        com.mrgregles.bsp_core.team.Alliances.brokenCard(srv, net.minecraft.nbt.TagParser.parseTag(payload));
                    } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
                        BSPCore.LOGGER.warn("BSP-Core alliances: an unreadable break message from {}: {}", msg[1], e.getMessage());
                    }
                }
                case "shopcount" -> com.mrgregles.bsp_core.shop.Shops.heard(srv, payload);
                case "trade" -> {
                    int sp = payload.indexOf(' ');
                    if (sp > 0) {
                        String to = payload.substring(0, sp);
                        if (to.equals("*") || to.equals(BSPConfig.STORAGE_SERVER_ID.get())) {
                            try {
                                com.mrgregles.bsp_core.trade.Trades.hub().onMessage(msg[1], net.minecraft.nbt.TagParser.parseTag(payload.substring(sp + 1)));
                            } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
                                BSPCore.LOGGER.warn("BSP-Core trade: an unreadable message from {}: {}", msg[1], e.getMessage());
                            }
                        }
                    }
                }
                case "market" -> {
                    var m = market();
                    if (m != null) {
                        m.refresh(srv);
                    }
                }
                case "orders" -> {
                    var o = orders();
                    if (o != null) {
                        o.refresh(srv);
                    }
                }
                case "bounty" -> {
                    var b = bounties();
                    if (b != null) {
                        b.refresh(srv);
                    }
                }
                case "shop" -> {
                    if (payload.startsWith("-")) {
                        String gone = payload.substring(1);
                        boolean had = com.mrgregles.bsp_core.shop.ShopLedger.get(srv).shop(gone) != null;
                        com.mrgregles.bsp_core.shop.ShopLedger.get(srv).remove(gone);
                        if (had) {
                            com.mrgregles.bsp_core.shop.Shops.changed(srv, gone, true, true);
                        }
                    } else {
                        shopReload(payload);
                    }
                }
                case "steal_watch" -> refreshStealWatches(srv);
                case "credit" -> com.mrgregles.bsp_core.credit.CreditSync.heard(srv, payload);
                case "vault_prizes" -> vaultPrizesReload(null);
                case "protection" -> protectionSettingsReload(null);
                case "relocation" -> relocationSettingsReload(null);
                case "player_reset" -> {
                    // an admin reset a player on another server: forget them here too (the payload is uuid|ms|by|name)
                    String[] parts = payload.split("\\|", 4);
                    if (parts.length == 4) {
                        try {
                            com.mrgregles.bsp_core.admin.PlayerReset.fromNetwork(srv, new com.mrgregles.bsp_core.admin.PlayerResetRow(UUID.fromString(parts[0]), parts[3], Long.parseLong(parts[1]), parts[2]));
                        } catch (IllegalArgumentException ignored) {
                            // a malformed message: the catch-up read brings it
                        }
                    }
                }
                case "season_reset" -> com.mrgregles.bsp_core.admin.SeasonSync.catchUp(srv); // a season reset on another server: read the season now
                case "protection_seen" -> {
                    String[] parts = payload.split(":");
                    if (parts.length == 4) {
                        try {
                            var p = com.mrgregles.bsp_core.totem.NewPlayerProtection.get(srv);
                            int season = com.mrgregles.bsp_core.totem.NewPlayerProtection.currentSeason(srv);
                            p.ensureSeason(season);
                            if (Integer.parseInt(parts[1]) == season) {
                                p.raise(UUID.fromString(parts[0]), Integer.parseInt(parts[2]), Long.parseLong(parts[3]));
                            }
                        } catch (IllegalArgumentException ignored) {
                            // a malformed message: the catch-up read brings it
                        }
                    }
                }
                case "raid" -> {
                    if (payload.equals("lists")) {
                        raidListsReload(null);
                    } else if (payload.startsWith("w:")) {
                        try {
                            UUID id = UUID.fromString(payload.substring(2));
                            if (srv.getPlayerList().getPlayer(id) != null) {
                                raidGearRead(srv, id, com.mrgregles.bsp_core.raid.RaidKits.mark());
                            }
                        } catch (IllegalArgumentException ignored) {
                            // not a player id
                        }
                    }
                }
                case "kit" -> {
                    if (payload.startsWith("-")) {
                        com.mrgregles.bsp_core.kit.KitSync.apply(srv, List.of(), payload.substring(1));
                    } else if (payload.startsWith("r:")) {
                        try {
                            UUID id = UUID.fromString(payload.substring(2));
                            if (srv.getPlayerList().getPlayer(id) != null) {
                                kitRedeemsReload(id, null);
                            }
                        } catch (IllegalArgumentException ignored) {
                            // not a player id
                        }
                    } else {
                        kitReload(payload);
                    }
                }
                default -> { } // shops and later kinds
            }
        });
    }

    // ------------------------------------------------------------------ lifecycle

    /** The server config is loaded and nobody can have joined yet: connection settings left in it move to the network file. */
    @SubscribeEvent
    public static void onAboutToStart(net.minecraftforge.event.server.ServerAboutToStartEvent event) {
        try {
            NetworkConfig.moveFromServerConfig();
        } catch (RuntimeException e) {
            BSPCore.LOGGER.error("BSP-Core storage: could not move the connection settings out of bsp_core-server.toml: {}", e.toString());
        }
    }

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        server = event.getServer();
        String sid = BSPConfig.STORAGE_SERVER_ID.get();
        if (sid.length() > 32) {
            BSPCore.LOGGER.error("BSP-Core storage: storage.serverId \"{}\" is {} characters; keep it to 32 or fewer. Trades between servers name their "
                    + "hand-overs by it and fail with a longer one (the database's column is too short), and screens show it cut.", sid, sid.length());
        }
        boolean single = singlePlayer();
        if (!networkWanted(BSPConfig.STORAGE_MODE.get(), single)) {
            if (single && "mysql".equalsIgnoreCase(BSPConfig.STORAGE_MODE.get())) {
                BSPCore.LOGGER.info("BSP-Core storage: {} (storage.mode \"mysql\", serverId \"{}\" ignored)", SINGLE_PLAYER, BSPConfig.STORAGE_SERVER_ID.get());
            }
            return;
        }
        worker().execute(NetworkStorage::connect);
    }

    /** Ticks between full reloads of teams, kits and shops (five minutes), which catch up on any Redis message missed. */
    private static final int CATCH_UP_TICKS = 5 * 60 * 20;
    private static int catchUpTicks;

    /** When to try connecting again after a failed start (0: no retry due). The server stays "down" meanwhile: nothing networked is decided locally. */
    private static volatile long retryAtMs;
    private static final long RETRY_MS = 30_000L;

    /** Connects to the database (the storage thread): at the start, and again every 30 s while it fails. */
    /** False from a (re)connect until the first full read of the network's kits has landed here (BspKits.ready). */
    private static volatile boolean kitsRead;

    /** False from a (re)connect until the first full read of the network's shops has landed here (BspShops.ready). */
    private static volatile boolean shopsRead;

    /** True when this server's shops are the network's: alone, always; on a network, once the first full read since connecting landed. */
    public static boolean shopsRead() {
        return store == null || shopsRead;
    }

    /** True when this server's kits are the network's: alone, always; on a network, once the first full read since connecting landed. */
    public static boolean kitsRead() {
        return store == null || kitsRead;
    }

    private static void connect() {
        kitsRead = false;
        shopsRead = false;
        {
            MySqlStore s = null;
            try {
                s = fromConfig();
                s.ensureSchema();
                boolean migrated = s.hasMigrated();
                migratedHere = migrated;
                store = s;
                BSPCore.LOGGER.info("BSP-Core storage: connected to MySQL {}", s.describe());
                if (BSPConfig.REDIS_ENABLED.get()) {
                    RedisLink r = redisFromConfig(NetworkStorage::onRedisMessage);
                    redis = r;
                    r.start();
                }
                if (!migrated) {
                    BSPCore.LOGGER.warn("BSP-Core storage: this server's local records are not in the database yet. Run /bsp storage migrate.");
                }
                shopReload(null);
                MinecraftServer started = server;
                onServer(() -> com.mrgregles.bsp_core.shop.Shops.moveCountsOnce(started, BSPConfig.STORAGE_SERVER_ID.get()));
                s.teamClearOnline();
                s.onlineClear();
                playersElsewhere = List.copyOf(s.onlineElsewhere(System.currentTimeMillis(), ONLINE_MAX_AGE_MS));
                teamReload(null);
                allianceReload(null);
                kitReload(null);
                MinecraftServer forPrizes = server;
                // the network's raid kit lists replace this server's (a network without any takes this server's)
                onServer(() -> raidListsReload(com.mrgregles.bsp_core.raid.RaidKits.listsSnbt(forPrizes)));
                // the network's prize table replaces this server's; a network without one yet takes this server's first
                onServer(() -> vaultPrizesReload(com.mrgregles.bsp_core.vault.VaultPrizes.get(forPrizes).snbt()));
                // the network's protection settings replace this server's (a network without any takes this server's), and its record
                onServer(() -> protectionSettingsReload(com.mrgregles.bsp_core.totem.NewPlayerProtection.get(forPrizes).settingsTag().toString()));
                // the network's Base Teleporter settings replace this server's (a network without any takes this server's): RL-14b
                onServer(() -> relocationSettingsReload(com.mrgregles.bsp_core.relocation.RelocationSettings.current().toString()));
                protectionSeenReload();
                com.mrgregles.bsp_core.credit.CreditSync.load(server, migrated);
                s.marketEnsurePot();
                orders = newOrders(s); // before the market: down() turns false with the market, and an order then must find its store
                bounties = newBounties(s); // the same
                market = newMarket(s);
                MinecraftServer forTrades = server;
                RedisLink linked = redis;
                com.mrgregles.bsp_core.trade.TradeLink tradeLink = linked == null ? null : (to, m) -> publish("trade", to + " " + m);
                var tradeDb = newTradeDb(s, forTrades);
                onServer(() -> com.mrgregles.bsp_core.trade.Trades.hub().connect(BSPConfig.STORAGE_SERVER_ID.get(), tradeLink, tradeDb, r -> worker().execute(r), NetworkStorage::onServer));
                onServer(() -> {
                    var m = market;
                    if (m != null && server != null) {
                        m.refresh(server);
                    }
                    var o = orders;
                    if (o != null && server != null) {
                        o.refresh(server);
                    }
                    var b = bounties;
                    if (b != null && server != null) {
                        b.refresh(server);
                    }
                });
                s.clearSteals();
                stealsElsewhere = List.copyOf(s.readSteals(System.currentTimeMillis()));
                RemoteTotemLevels.apply(s.readTotemLevels());
                MinecraftServer joined = server;
                onServer(() -> connected(joined));
            } catch (SQLException | RuntimeException e) {
                if (s != null) {
                    if (store == s) {
                        store = null; // never half on: a failure part-way leaves the server on its local records, as the log says
                    }
                    s.close();
                }
                RedisLink r = redis;
                redis = null;
                if (r != null) {
                    r.close();
                }
                market = null;
                orders = null;
                bounties = null;
                kitsRead = false;
                shopsRead = false;
                retryAtMs = System.currentTimeMillis() + RETRY_MS;
                BSPCore.LOGGER.error("BSP-Core storage: storage.mode is \"mysql\" but the database could not be used ({}). Trying again in {} s; until it connects, "
                        + "the bank, the market, first-join totems and kits wait (nothing the network keeps is decided on this server's local copy).", e.toString(), RETRY_MS / 1000);
            }
        }
    }

    /**
     * The database connected: what a login decides on the network (the account and starting pieces, the first totem, first-join
     * kits, the online mark) is done now for the players who joined in the seconds before, when it waited.
     */
    private static void connected(MinecraftServer srv) {
        if (srv == null) {
            return;
        }
        com.mrgregles.bsp_core.totem.StealBacks.pushLosses(srv); // losses recorded here while the database was out of reach
        playerResetsReload(); // resets made while this server was down: forgotten here (a player already in is cleared when it lands)
        com.mrgregles.bsp_core.admin.SeasonSync.catchUp(srv); // a new season or a season reset made while this server was down: read now, before anything here writes the season back
        com.mrgregles.bsp_core.bank.PrizeBox.uploadWaiting(srv); // season prizes this server could not write when the season ended
        List<TotemLevels> levels = TotemLedger.get(srv).levelRows();
        async("write the placed totems' levels", s -> s.totemLevelsAll(levels)); // rows written before the levels were kept get them now
        Map<UUID, Map<GlobalPos, Long>> slices = FactoryLedger.get(srv).allWithTimes();
        async("write the factory slices' placing times", s -> s.slicesAll(slices)); // rows written before the times were kept get them now
        refreshAllSlices(srv);
        com.mrgregles.bsp_core.looks.LookOwners.get(srv).pushAll(); // changes made here while the database was out of reach
        com.mrgregles.bsp_core.tracking.TrackerOwners.get(srv).pushAll(); // tags and layouts changed here while the database was out of reach
        lookOwnerRead(srv, null, () -> {}); // every player's totem looks, for the totems here whose owners are elsewhere
        com.mrgregles.bsp_core.credit.CreditPlots.publish(srv, true); // this server's plots for sale, for the CREDIT tab on every server
        long now = System.currentTimeMillis();
        for (ServerPlayer p : srv.getPlayerList().getPlayers()) {
            UUID id = p.getUUID();
            String name = p.getGameProfile().getName();
            async("mark a player online", s -> s.onlineHere(id, name, now));
            compassWaitRead(srv, id);
            com.mrgregles.bsp_core.bank.BankEvents.arrive(p);
            if (com.mrgregles.bsp_core.admin.LoginSettle.canReceive(p)) {
                // settled already: the season check and the first totem waited for the database (not settled yet: the settle runs them)
                com.mrgregles.bsp_core.admin.AdminService.seasonCheck(p);
                com.mrgregles.bsp_core.event.FirstJoinHandler.check(p);
            }
            com.mrgregles.bsp_core.kit.KitGrants.connected(p);
            raidGearRead(srv, id, com.mrgregles.bsp_core.raid.RaidKits.mark()); // their raid gear waited for the database
        }
        publish("online", "");
    }

    /**
     * The server is stopping, before the players leave and the world is saved: what is queued finishes (a purchase, a Collect box
     * being emptied) and its answers run here, while they can still reach the players and the world. The database stays connected,
     * so the players' logouts that follow still write to it (a totem kept for a player leaving a no-totem server, their deposit box,
     * their online mark); it closes at {@link #onServerStopped}.
     */
    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        stopping = true; // from now answers queue in `late` and run here, not on a server loop that no longer turns
        drain(5);
    }

    /** The server has stopped (players gone, world saved): the logouts' writes finish, then the database and Redis close. */
    @SubscribeEvent
    public static void onServerStopped(net.minecraftforge.event.server.ServerStoppedEvent event) {
        MySqlStore s = store;
        if (s != null) {
            async("clear this server's online players", MySqlStore::onlineClear);
            publish("online", "");
        }
        drain(5);
        store = null;
        RedisLink r = redis;
        redis = null;
        if (r != null) {
            r.close();
        }
        ExecutorService w = worker;
        if (w != null && !w.isShutdown()) {
            w.shutdown();
            try {
                if (!w.awaitTermination(2, java.util.concurrent.TimeUnit.SECONDS)) {
                    BSPCore.LOGGER.warn("BSP-Core storage: the database work still queued at stop did not finish in time");
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        runLate();
        MinecraftServer stopped = server;
        if (stopped != null) {
            try {
                stopped.overworld().getDataStorage().save(); // what the late answers kept here (items owed to a player) was after the world save
            } catch (RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core storage: could not save the records changed at stop: {}", e.toString());
            }
        }
        ExecutorService rw = redisWorker;
        if (rw != null) {
            rw.shutdownNow();
        }
        pollWaiting.set(false);
        if (s != null) {
            s.close();
        }
        late.clear();
        stopping = false;
        retryAtMs = 0;
        slicesElsewhere.clear();
        slicesRead = false;
        vaultsElsewhere = Map.of();
        vaultsKnown = false;
        stealsElsewhere = List.of();
        RemoteTotemLevels.clear();
        com.mrgregles.bsp_core.totem.StealBacks.clearNetwork();
        playersElsewhere = List.of();
        market = null;
        orders = null;
        bounties = null;
        kitsRead = false;
        shopsRead = false;
        com.mrgregles.bsp_core.trade.Trades.hub().disconnect();
        server = null;
    }

    /**
     * Waits (up to {@code seconds} a round) for the work queued so far to finish and runs the answers it left, a few rounds, since
     * an answer may queue a follow-up (deleting the rows of an emptied box). Never gives up on a round because nothing came back yet.
     */
    private static void drain(int seconds) {
        for (int round = 0; round < 3; round++) {
            ExecutorService w = worker;
            if (w == null || w.isShutdown()) {
                runLate();
                return;
            }
            java.util.concurrent.Future<?> marker = w.submit(() -> { });
            try {
                marker.get(round == 0 ? seconds : 2, java.util.concurrent.TimeUnit.SECONDS);
            } catch (java.util.concurrent.TimeoutException e) {
                BSPCore.LOGGER.warn("BSP-Core storage: the database work queued at stop is still running");
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            } catch (java.util.concurrent.ExecutionException ignored) {
                // a no-op cannot fail
            }
            if (!runLate() && marker.isDone()) {
                return;
            }
        }
    }

    /** Runs the answers queued while stopping; true when there were any. */
    private static boolean runLate() {
        boolean ran = false;
        for (Runnable task; (task = late.poll()) != null; ) {
            ran = true;
            try {
                task.run();
            } catch (RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core storage: an answer at stop failed: {}", e.toString());
            }
        }
        return ran;
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            refreshSlices(player.getUUID());
            UUID id = player.getUUID();
            String name = player.getGameProfile().getName();
            long now = System.currentTimeMillis();
            async("mark a player online", s -> {
                s.onlineHere(id, name, now);
                publish("online", "");
            });
            compassWaitRead(player.server, id); // a wait started on another server shows on this one's compasses
            playerResetRead(id); // a reset this server has not heard of yet (a missed notice) lands before their settle, in most cases
            var m = market();
            if (m != null) {
                m.refreshBox(player.getUUID());
            }
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID id = event.getEntity().getUUID();
        if (FactoryLedger.get(event.getEntity().getServer()).localCount(id) == 0) {
            slicesElsewhere.remove(id); // kept for owners with slices here: their slices check the team limit while they are away
        }
        async("mark a player gone", s -> {
            s.onlineGone(id);
            publish("online", "");
        });
        var m = market();
        if (m != null) {
            m.forget(event.getEntity().getUUID()); // the copy of their Collect box; read again at their next login
        }
    }

    // ------------------------------------------------------------------ first-join grants

    /**
     * Asks the network whether {@code player} may be given a first-join totem here. {@code then}
     * runs on the server thread with {@link #CLAIM_OK} (recorded; hand it out), {@link
     * #CLAIM_GRANTED_ELSEWHERE} or {@link #CLAIM_FAILED} (database unreachable; try again next join).
     */
    public static void claimGrant(UUID player, IntConsumer then) {
        MySqlStore s = store;
        if (s == null) {
            then.accept(CLAIM_OK);
            return;
        }
        worker().execute(() -> {
            int result;
            try {
                result = s.claimGrant(player) ? CLAIM_OK : CLAIM_GRANTED_ELSEWHERE;
            } catch (SQLException | RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core storage: could not check the first-join grant for {}: {}", player, e.toString());
                result = CLAIM_FAILED;
            }
            int r = result;
            onServer(() -> then.accept(r));
        });
    }

    public static void clearGrant(UUID player) {
        async("clear a grant", s -> s.clearGrant(player));
    }

    // ------------------------------------------------------------------ mirrors of the local ledgers

    public static void totemPlaced(UUID owner, GlobalPos pos) {
        async("record a placed totem", s -> s.totemPlaced(owner, pos));
    }

    public static void totemRemoved(GlobalPos pos) {
        async("remove a placed totem", s -> s.totemRemoved(pos));
    }

    /** The upgrade levels of this server's placed totem at {@code pos} changed (placed, a level bought, a reset, first load). */
    public static void totemLevels(UUID owner, GlobalPos pos, Map<String, Integer> levels) {
        String text = RemoteTotemLevels.encode(levels);
        async("record a placed totem's levels", s -> s.totemLevels(owner, pos, text));
    }

    public static void sliceAdded(UUID owner, GlobalPos pos, long placedMs) {
        async("record a factory slice", s -> s.sliceAdded(owner, pos, placedMs));
    }

    public static void sliceRemoved(GlobalPos pos) {
        async("remove a factory slice", s -> s.sliceRemoved(pos));
    }

    /** Factory slices the player owns on other servers, as last read from the database (0 when storage is local). */
    public static int slicesElsewhere(UUID owner) {
        return slicesElsewhere.getOrDefault(owner, List.of()).size();
    }

    /** Whether the team factory limit can be worked out here: always with local storage; on a network once the slices elsewhere were read. */
    public static boolean slicesKnown() {
        return !countsWanted() || slicesRead; // a network server (connected or not) waits for its read
    }

    /** The factory slices the player owns on other servers, as last read (empty when storage is local). */
    public static List<FactoryLedger.Slice> slicesElsewhereList(UUID owner) {
        return slicesElsewhere.getOrDefault(owner, List.of());
    }

    /** GameTests only: sets the slices the player is said to own elsewhere ({@code null} forgets them). */
    public static void slicesElsewhereForTest(UUID owner, @Nullable List<FactoryLedger.Slice> slices) {
        if (slices == null) {
            slicesElsewhere.remove(owner);
        } else {
            slicesElsewhere.put(owner, List.copyOf(slices));
        }
    }

    /** Re-reads the slices the player owns on other servers. Called on login and can be called again at any time. */
    public static void refreshSlices(UUID owner) {
        async("read factory slices", s -> slicesElsewhere.put(owner, List.copyOf(s.slicesElsewhere(owner))));
    }

    /** Re-reads the slices on other servers of every owner with a slice here, so the team limit holds while they are away. */
    private static void refreshAllSlices(MinecraftServer srv) {
        Set<UUID> owners = new HashSet<>(FactoryLedger.get(srv).all().keySet());
        async("read factory slices", s -> {
            Map<UUID, List<FactoryLedger.Slice>> read = s.slicesElsewhere(owners);
            for (UUID owner : owners) {
                slicesElsewhere.put(owner, List.copyOf(read.getOrDefault(owner, List.of())));
            }
            slicesRead = true;
        });
    }

    /**
     * Reads from the database, now, how many slices the player owns on other servers, and hands the
     * answer to {@code then} on the server thread. Used every time a slice is placed, so the limit
     * holds even for a player who never logs out. Does nothing when storage is local or the
     * database cannot be reached.
     */
    public static void countSlicesElsewhere(UUID owner, IntConsumer then) {
        MySqlStore s = store;
        if (s == null) {
            return;
        }
        worker().execute(() -> {
            try {
                List<FactoryLedger.Slice> read = List.copyOf(s.slicesElsewhere(owner));
                slicesElsewhere.put(owner, read);
                onServer(() -> then.accept(read.size()));
            } catch (SQLException | RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core storage: could not count factory slices for {}: {}", owner, e.toString());
            }
        });
    }

    /**
     * Publishes this server's score rows and hands every server's rows (with their ages) to {@code then} on the
     * server thread. If the database cannot be reached, {@code then} gets this server's own rows.
     */
    /** When the week-old leaderboard rows were last deleted (storage thread only). */
    private static long lastScorePurgeMs;

    public static void syncScores(List<com.mrgregles.bsp_core.score.ScoreService.Entry> mine, List<com.mrgregles.bsp_core.score.ScoreService.Spot> spots,
                                  java.util.function.BiConsumer<List<com.mrgregles.bsp_core.score.ScoreService.ServerRow>, Map<UUID, Integer>> then) {
        MySqlStore s = store;
        if (s == null) {
            String here = com.mrgregles.bsp_core.bank.Bank.serverId();
            List<com.mrgregles.bsp_core.score.ScoreService.ServerRow> own = new java.util.ArrayList<>();
            mine.forEach(e -> own.add(new com.mrgregles.bsp_core.score.ScoreService.ServerRow(here, e, 0)));
            then.accept(own, null); // not connected: this server's rows, with the adjustments last read
            return;
        }
        worker().execute(() -> {
            List<com.mrgregles.bsp_core.score.ScoreService.ServerRow> result;
            Map<UUID, Integer> adjust;
            try {
                result = s.syncScores(mine, spots);
                adjust = s.scoreAdjustments();
                long now = System.currentTimeMillis();
                if (now - lastScorePurgeMs >= 3_600_000L) { // once an hour is plenty for rows a week old
                    lastScorePurgeMs = now;
                    try {
                        s.purgeOldScores();
                    } catch (SQLException | RuntimeException e) {
                        BSPCore.LOGGER.warn("BSP-Core storage: could not delete week-old leaderboard rows (tried again in an hour): {}", e.toString());
                    }
                }
            } catch (SQLException | RuntimeException e) {
                // the board keeps what it last showed: publishing this server's rows alone would post every other server's points as lost
                BSPCore.LOGGER.error("BSP-Core storage: could not sync the leaderboard: {}", e.toString());
                return;
            }
            List<com.mrgregles.bsp_core.score.ScoreService.ServerRow> out = result;
            onServer(() -> then.accept(out, adjust));
        });
    }

    /**
     * Sets ({@code add} false: {@code points} is the score wanted) or adds to a player's hand-set score adjustment for the whole
     * network. The answer (the new adjustment, or null when the database could not be reached) arrives on the server thread.
     */
    /**
     * For the kits' "owns no totem" condition: how many totems the player has elsewhere on the network right now, placed on the
     * other servers ({@link MySqlStore#totemsPlacedElsewhere}) and waiting for them in the pending items. The answer arrives on the
     * server thread: null when this server cannot tell (no connection, or the read failed).
     */
    public static void totemsElsewhere(UUID player, Consumer<Integer> then) {
        long maxAge = com.mrgregles.bsp_core.score.ScoreService.serverTimeoutSeconds(); // read here, on the server thread
        MySqlStore s = store;
        if (s == null || down()) {
            then.accept(null);
            return;
        }
        worker().execute(() -> {
            Integer n = null;
            try {
                n = s.totemsPlacedElsewhere(player, maxAge) + s.countPendingTotems(player);
            } catch (SQLException | RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core storage: could not count a player's totems elsewhere: {}", e.toString());
            }
            Integer r = n;
            onServer(() -> then.accept(r));
        });
    }

    public static void scoreAdjust(UUID player, int points, boolean add, String by, Consumer<Integer> then) {
        long maxAge = com.mrgregles.bsp_core.score.ScoreService.serverTimeoutSeconds(); // read here, on the server thread
        MySqlStore s = store;
        if (s == null) {
            then.accept(null);
            return;
        }
        worker().execute(() -> {
            Integer adjust = null;
            try {
                adjust = s.scoreAdjust(player, points, add, by, maxAge);
            } catch (SQLException | RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core storage: could not change a score: {}", e.toString());
            }
            Integer r = adjust;
            onServer(() -> then.accept(r));
        });
    }

    /** Removes one player's adjustment, or everyone's with {@code player} null. The answer (false when it failed) arrives on the server thread. */
    public static void scoreAdjustClear(@Nullable UUID player, Consumer<Boolean> then) {
        MySqlStore s = store;
        if (s == null) {
            then.accept(false);
            return;
        }
        worker().execute(() -> {
            boolean ok = false;
            try {
                s.scoreAdjustClear(player);
                ok = true;
            } catch (SQLException | RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core storage: could not clear a score: {}", e.toString());
            }
            boolean r = ok;
            onServer(() -> then.accept(r));
        });
    }

    // ------------------------------------------------------------------ messages that follow a player across servers

    private static int noticeTicks;

    /**
     * Tells a player something wherever they are. If they are on this server they see it at once.
     * If not, and network storage is on, the message is left in the database marked with this
     * server's name, and the server they are on shows it within {@code storage.noticeSeconds}.
     * Used for steal warnings and vault alarms, which matter most when the owner is elsewhere.
     */
    public static void tell(MinecraftServer srv, UUID player, net.minecraft.network.chat.Component message) {
        ServerPlayer online = srv.getPlayerList().getPlayer(player);
        if (online != null) {
            online.displayClientMessage(message, false);
            return;
        }
        if (store == null) {
            return;
        }
        String json = net.minecraft.network.chat.Component.Serializer.toJson(
                net.minecraft.network.chat.Component.translatable("message.bsp_core.network.from", BSPConfig.STORAGE_SERVER_ID.get(), message));
        async("leave a message for a player", s -> {
            s.addNotice(player, json);
            publish("notice", player.toString());
        });
    }

    /**
     * Tells a player something staff did to their account, so they always see it: at once if they are on this server, else at
     * their next login. On a network the line waits in the database (and shows on whichever server they are on, or join next);
     * on a single server it waits in {@link LaterMessages}.
     */
    public static void tellOrKeep(MinecraftServer srv, UUID player, net.minecraft.network.chat.Component message) {
        if (srv.getPlayerList().getPlayer(player) != null || store != null) {
            tell(srv, player, message);
            return;
        }
        LaterMessages.get(srv).add(player, message);
    }

    /** Test hook: when set, sees every line told through {@link #tellSafely} and {@link #tellOrKeepSafely} first (a GameTest makes it throw). */
    public static java.util.function.BiConsumer<UUID, net.minecraft.network.chat.Component> tellWatch;

    /**
     * {@link #tell}, but a failure to build or tell the line is logged and never thrown. For lines told after money, items or a
     * bounty have already moved, so the caller still hears the answer. The line is built inside the guard.
     */
    public static void tellSafely(MinecraftServer srv, UUID player, java.util.function.Supplier<net.minecraft.network.chat.Component> message) {
        try {
            net.minecraft.network.chat.Component line = message.get();
            if (tellWatch != null) {
                tellWatch.accept(player, line);
            }
            tell(srv, player, line);
        } catch (RuntimeException e) {
            BSPCore.LOGGER.warn("BSP-Core: could not tell {} a line (it is done all the same)", player, e);
        }
    }

    /** {@link #tellOrKeep}, but a failure to build or tell the line is logged and never thrown (see {@link #tellSafely}). */
    public static void tellOrKeepSafely(MinecraftServer srv, UUID player, java.util.function.Supplier<net.minecraft.network.chat.Component> message) {
        try {
            net.minecraft.network.chat.Component line = message.get();
            if (tellWatch != null) {
                tellWatch.accept(player, line);
            }
            tellOrKeep(srv, player, line);
        } catch (RuntimeException e) {
            BSPCore.LOGGER.warn("BSP-Core: could not tell {} a line (it is done all the same)", player, e);
        }
    }

    /** Ticks to the next sweep of shop counts that are full again: five minutes after the start, then daily. */
    private static int sweepTicks = 5 * 60 * 20;

    /** Ticks to the next check of rotating shops that announce (every minute, network or not). */
    private static int rotationTicks = 20 * 60;

    @SubscribeEvent
    public static void onServerTick(net.minecraftforge.event.TickEvent.ServerTickEvent event) {
        if (event.phase == net.minecraftforge.event.TickEvent.Phase.END && store != null && ++catchUpTicks >= CATCH_UP_TICKS) {
            // a Redis message missed (a reconnect gap, a dropped publish) is never re-sent: teams, kits and shops are read whole now and then
            catchUpTicks = 0;
            refreshAllSlices(event.getServer());
            teamReload(null);
            allianceReload(null);
            kitReload(null, false); // never prunes: a kit written here a moment ago may not be in the read yet
            shopReload(null);
            vaultPrizesReload(null);
            raidListsReload(null);
            protectionSettingsReload(null);
            relocationSettingsReload(null);
            protectionSeenReload();
            playerResetsReload();
            com.mrgregles.bsp_core.credit.CreditSync.catchUp(server);
        }
        long due = retryAtMs;
        if (event.phase == net.minecraftforge.event.TickEvent.Phase.END && due > 0 && store == null && !stopping && System.currentTimeMillis() >= due) {
            retryAtMs = 0;
            worker().execute(NetworkStorage::connect);
        }
        if (event.phase == net.minecraftforge.event.TickEvent.Phase.END && --rotationTicks <= 0) {
            rotationTicks = 20 * 60;
            com.mrgregles.bsp_core.shop.Shops.tickRotations(event.getServer());
        }
        if (event.phase == net.minecraftforge.event.TickEvent.Phase.END && store != null && --sweepTicks <= 0) {
            sweepTicks = 24 * 60 * 60 * 20;
            com.mrgregles.bsp_core.shop.Shops.sweep(event.getServer());
        }
        if (event.phase != net.minecraftforge.event.TickEvent.Phase.END || store == null
                || ++noticeTicks < Math.max(1, BSPConfig.getOr(BSPConfig.STORAGE_NOTICE_SECONDS, 3)) * 20) {
            return;
        }
        noticeTicks = 0;
        // never a second round queued behind one still waiting (a slow or unreachable database would pile them up)
        if (!pollWaiting.compareAndSet(false, true)) {
            return;
        }
        collectNotices(event.getServer());
        collectTotemReturns(event.getServer());
        refreshSteals();
        refreshTotemLevels();
        refreshStealWatches(event.getServer());
        sendPositions(event.getServer());
        refreshOnline();
        MySqlStore s = store;
        if (s == null) {
            pollWaiting.set(false);
        } else {
            worker().execute(() -> pollWaiting.set(false)); // after the round's own work on the same thread
        }
    }

    private static final java.util.concurrent.atomic.AtomicBoolean pollWaiting = new java.util.concurrent.atomic.AtomicBoolean();

    // ------------------------------------------------------------------ servers without totem placement

    /** Records the player's latest spot on this server (one that allows totem placement), for a logout on a no-totem server to send a totem back to. */
    public static void saveTotemSpot(UUID player, com.mrgregles.bsp_core.totem.NoTotemServers.Spot spot) {
        long now = System.currentTimeMillis();
        async("record a player's spot for totem returns", s -> s.saveTotemSpot(player, toRow(spot), now));
    }

    /** Reads the player's last spot on a server that allows totem placement; {@code then} gets null when there is none (server thread). */
    public static void readTotemSpot(UUID player, Consumer<com.mrgregles.bsp_core.totem.NoTotemServers.Spot> then) {
        async("read a player's spot for totem returns", s -> {
            MySqlStore.TotemSpot row = s.readTotemSpot(player);
            onServer(() -> then.accept(row == null ? null : fromRow(row)));
        });
    }

    /**
     * Asks the server named in {@code spot} to place the totems waiting for {@code player} at that spot. The totems must already be in
     * {@code pending_items}: requests and items are written by the same storage thread, in order.
     */
    public static void requestTotemReturn(UUID player, com.mrgregles.bsp_core.totem.NoTotemServers.Spot spot) {
        long now = System.currentTimeMillis();
        async("ask a server to place a totem back", s -> {
            s.addTotemReturn(player, toRow(spot), now);
            publish("totem_return", spot.serverId());
        });
    }

    /** Drops the player's recorded spot and any return waiting for them (a forget). */
    public static void clearTotemSpots(UUID player) {
        async("drop a player's totem spot", s -> s.clearTotemSpots(player));
    }

    /** Takes the return requests addressed to this server, with the items waiting for those players, and places the totems (server thread). */
    private static void collectTotemReturns(MinecraftServer srv) {
        async("collect totem return requests", s -> {
            List<MySqlStore.TotemReturn> requests = s.takeTotemReturns();
            if (requests.isEmpty()) {
                return;
            }
            Map<UUID, com.mrgregles.bsp_core.totem.NoTotemServers.Spot> latest = new java.util.LinkedHashMap<>();
            requests.forEach(r -> latest.put(r.player(), fromRow(r.spot()))); // a later request wins
            Map<UUID, List<String>> owed = s.takePending(latest.keySet());
            onServer(() -> latest.forEach((id, spot) -> {
                List<String> left = com.mrgregles.bsp_core.totem.NoTotemServers.placeReturned(srv, id, spot, owed.getOrDefault(id, List.of()));
                if (!left.isEmpty()) {
                    addPending(id, left);
                }
            }));
        });
    }

    private static MySqlStore.TotemSpot toRow(com.mrgregles.bsp_core.totem.NoTotemServers.Spot spot) {
        return new MySqlStore.TotemSpot(spot.serverId(), spot.dimension(), spot.pos().getX(), spot.pos().getY(), spot.pos().getZ());
    }

    private static com.mrgregles.bsp_core.totem.NoTotemServers.Spot fromRow(MySqlStore.TotemSpot row) {
        return new com.mrgregles.bsp_core.totem.NoTotemServers.Spot(row.serverId(), row.dimension(), new net.minecraft.core.BlockPos(row.x(), row.y(), row.z()));
    }

    // ------------------------------------------------------------------ steals in progress, visible from every server

    /** The place each steal running here was written to the database under, by the totem's own place. Server thread only. */
    private static final Map<GlobalPos, GlobalPos> STEAL_ROWS = new HashMap<>();

    /** A steal began here: every server is told, so a teleport mod can keep its raid rule across the network. */
    @SubscribeEvent
    public static void onStealStarted(com.mrgregles.bsp_core.api.event.TotemEvent.StealStarted event) {
        if (store == null) {
            return;
        }
        UUID owner = event.getOwner(), thief = event.getThief();
        String name = event.getThiefName();
        // the other servers measure from this place: for a totem aboard a construct, where it was in the world as the steal began
        GlobalPos own = event.getWhere();
        GlobalPos where = GlobalPos.of(own.dimension(), com.mrgregles.bsp_core.compat.BspMobileBridge.world(event.getServer().getLevel(own.dimension()), own.pos()));
        STEAL_ROWS.put(own, where);
        long now = System.currentTimeMillis(), ends = now + event.getSeconds() * 1000L;
        async("record a steal", s -> {
            s.stealStarted(owner, thief, name, where, now, ends);
            publish("steal", "");
        });
    }

    @SubscribeEvent
    public static void onStealEnded(com.mrgregles.bsp_core.api.event.TotemEvent.StealEnded event) {
        if (store == null) {
            return;
        }
        GlobalPos kept = STEAL_ROWS.remove(event.getWhere()), where = kept == null ? event.getWhere() : kept;
        async("forget a steal", s -> {
            s.stealEnded(where);
            publish("steal", "");
        });
    }

    /** The steals running on the other servers, as last read (every {@code storage.noticeSeconds}, and at once on a Redis notice). Empty without network storage. */
    public static List<RemoteSteal> stealsElsewhere() {
        return stealsElsewhere;
    }

    private static volatile List<OnlinePlayer> playersElsewhere = List.of();

    /**
     * The players online on the other servers, as last read (every {@code storage.noticeSeconds}, and at once on a Redis notice when
     * someone joins or leaves a server). Empty without network storage.
     */
    public static List<OnlinePlayer> playersElsewhere() {
        return playersElsewhere;
    }

    /** Where on the other servers the player is online, if they are. */
    public static Optional<OnlinePlayer> onlineElsewhere(UUID player) {
        for (OnlinePlayer p : playersElsewhere) {
            if (p.id().equals(player)) {
                return Optional.of(p);
            }
        }
        return Optional.empty();
    }

    private static long positionsSentMs;

    /** Writes where this server's allied players are, every {@code alliance.positionSeconds} (read on the server thread). */
    private static void sendPositions(MinecraftServer srv) {
        long now = System.currentTimeMillis();
        if (now - positionsSentMs < Math.max(1, BSPConfig.getOr(BSPConfig.ALLIANCE_POSITION_SECONDS, 5)) * 1000L || !com.mrgregles.bsp_core.team.Alliances.enabled()) {
            return;
        }
        positionsSentMs = now;
        List<Position> out = new java.util.ArrayList<>();
        for (ServerPlayer p : srv.getPlayerList().getPlayers()) {
            if (com.mrgregles.bsp_core.team.Alliances.allianceOf(srv, p.getUUID()) != null) {
                net.minecraft.core.BlockPos b = p.blockPosition();
                out.add(new Position(p.getUUID(), p.level().dimension().location().toString(), b.getX(), b.getY(), b.getZ()));
            }
        }
        if (!out.isEmpty()) {
            async("write where allied players are", s -> s.onlinePositions(out, now));
        }
    }

    /** How long a server's online rows count without it confirming them (it confirms every {@code storage.noticeSeconds}). */
    private static final long ONLINE_MAX_AGE_MS = 60_000L;

    private static void refreshOnline() {
        async("read the players online elsewhere", s -> {
            long now = System.currentTimeMillis();
            s.onlineBeat(now);
            playersElsewhere = List.copyOf(s.onlineElsewhere(now, ONLINE_MAX_AGE_MS));
        });
    }

    private static void refreshSteals() {
        async("read the steals in progress", s -> stealsElsewhere = List.copyOf(s.readSteals(System.currentTimeMillis())));
    }

    /** The steal-back watches and their lost totems, read every {@code storage.noticeSeconds} and on a Redis notice. Server thread (reads the season). */
    private static void refreshStealWatches(MinecraftServer srv) {
        int season = com.mrgregles.bsp_core.admin.SeasonData.get(srv).number;
        async("read the steal-back watches", s -> com.mrgregles.bsp_core.totem.StealBacks.applyNetwork(s.readStealWatches(season)));
    }

    /** The steal-back rule: a steal finished and {@code owner} lost this totem. Written for the network; the others read it when a watch is started. */
    public static void totemLost(UUID owner, UUID totem, int season) {
        async("record a stolen totem", s -> s.totemLost(owner, totem, season));
    }

    /** The steal-back rule: a kit handed {@code player} a totem. Written, then every server is told to read the watches at once. */
    public static void stealWatch(UUID player, long seconds) {
        async("start a steal-back watch", s -> {
            s.stealWatch(player, seconds);
            publish("steal_watch", player.toString());
            MinecraftServer srv = server;
            if (srv != null) {
                onServer(() -> refreshStealWatches(srv));
            }
        });
    }

    /** The upgrade levels of the totems placed on the other servers (request R11), read every {@code storage.noticeSeconds}. */
    private static void refreshTotemLevels() {
        long maxAge = com.mrgregles.bsp_core.score.ScoreService.serverTimeoutSeconds(); // read here, on the server thread
        async("read the totem levels elsewhere", s -> {
            RemoteTotemLevels.apply(s.readTotemLevels());
            RemoteTotemLevels.applyCounts(s.placedElsewhereCounts(maxAge));
        });
    }

    /** Delivers the messages other servers left for the players online here. Polled every few seconds, and at once on a Redis notice. */
    private static void collectNotices(MinecraftServer srv) {
        List<UUID> online = new java.util.ArrayList<>();
        srv.getPlayerList().getPlayers().forEach(p -> online.add(p.getUUID()));
        if (online.isEmpty()) {
            return;
        }
        async("collect messages for players", s -> {
            Map<UUID, List<String>> notices = s.takeNotices(online);
            if (!notices.isEmpty()) {
                onServer(() -> notices.forEach((id, list) -> {
                    ServerPlayer p = srv.getPlayerList().getPlayer(id);
                    for (String json : list) {
                        net.minecraft.network.chat.Component c = net.minecraft.network.chat.Component.Serializer.fromJson(json);
                        if (p != null && c != null) {
                            p.displayClientMessage(c, false);
                        }
                    }
                }));
            }
        });
    }

    // ------------------------------------------------------------------ coin vaults

    /** Publishes this server's vault totals, refreshes what is known of the other servers, then runs {@code then} on the server thread. */
    public static void syncVaults(Map<UUID, int[]> mine, Runnable then) {
        MySqlStore s = store;
        if (s == null) {
            return;
        }
        worker().execute(() -> {
            try {
                vaultsElsewhere = Map.copyOf(s.syncVaults(mine));
                vaultsKnown = true;
            } catch (SQLException | RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core storage: could not sync Coin Vault totals: {}", e.toString());
            }
            onServer(then);
        });
    }

    /**
     * Writes one player's vault totals for this server to the database at once, so the other
     * servers see a vault block the moment it is placed or broken. If {@code then} is given it
     * hears, on the server thread, how many vault blocks the player owns on the other servers.
     */
    public static void putVaultRow(UUID owner, int[] row, @Nullable IntConsumer then) {
        int[] copy = row.clone();
        async("write Coin Vault totals", s -> {
            int elsewhere = s.putVaultRow(owner, copy);
            if (then != null) {
                onServer(() -> then.accept(elsewhere));
            }
        });
    }

    /** The admin panel's view of the network; null when the database could not be read. */
    public static void adminNetwork(Consumer<com.mrgregles.bsp_core.admin.AdminService.Network> then) {
        long maxAge = com.mrgregles.bsp_core.score.ScoreService.serverTimeoutSeconds(); // read here, on the server thread
        MySqlStore s = store;
        if (s == null) {
            then.accept(null);
            return;
        }
        worker().execute(() -> {
            com.mrgregles.bsp_core.admin.AdminService.Network n = null;
            try {
                n = s.adminNetwork(maxAge);
            } catch (SQLException | RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core storage: could not read the network for the admin panel: {}", e.toString());
            }
            com.mrgregles.bsp_core.admin.AdminService.Network out = n;
            onServer(() -> then.accept(out));
        });
    }

    /** Players who keep Coin Vaults on other servers. */
    public static Set<UUID> vaultOwnersElsewhere() {
        return Set.copyOf(vaultsElsewhere.keySet());
    }

    /** Coins of each tier the player keeps in vaults on other servers (zeros when storage is local). */
    public static int[] vaultCoinsElsewhere(UUID owner) {
        return vaultsElsewhere.getOrDefault(owner, NO_VAULTS);
    }

    public static int vaultBlocksElsewhere(UUID owner) {
        return vaultsElsewhere.getOrDefault(owner, NO_VAULTS)[5];
    }

    /** True if another server is the one that pays this player's Illyrium interest, so that it is only paid once on the network. */
    public static boolean illyriumPaidElsewhere(UUID owner) {
        return vaultsElsewhere.getOrDefault(owner, NO_VAULTS)[6] != 0;
    }

    /** True if another server is the one that builds up this player's vault prize rolls, so that they are only paid once on the network. */
    public static boolean prizesPaidElsewhere(UUID owner) {
        int[] row = vaultsElsewhere.getOrDefault(owner, NO_VAULTS);
        return row.length > 7 && row[7] != 0;
    }

    // ------------------------------------------------------------------ seasons

    /**
     * Asks the network whether {@code player} should be given their fresh totem for {@code season}
     * here. {@code then} runs on the server thread with {@link #CLAIM_OK}, {@link
     * #CLAIM_GRANTED_ELSEWHERE} (already given, or the player has never had a totem) or {@link #CLAIM_FAILED}.
     */
    public static void claimSeason(int season, UUID player, IntConsumer then) {
        MySqlStore s = store;
        if (s == null) {
            then.accept(CLAIM_FAILED);
            return;
        }
        worker().execute(() -> {
            int result;
            try {
                result = s.claimSeason(season, player) ? CLAIM_OK : CLAIM_GRANTED_ELSEWHERE;
            } catch (SQLException | RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core storage: could not check the season totem for {}: {}", player, e.toString());
                result = CLAIM_FAILED;
            }
            int r = result;
            onServer(() -> then.accept(r));
        });
    }

    public static void putState(Map<String, String> values, boolean onlyIfAbsent) {
        Map<String, String> copy = new java.util.LinkedHashMap<>(values);
        async("write the season state", s -> s.putState(copy, onlyIfAbsent));
    }

    /** Reads the shared season state and hands it to {@code then} on the server thread. Nothing happens if the database cannot be reached. */
    public static void readState(Consumer<Map<String, String>> then) {
        async("read the season state", s -> {
            Map<String, String> state = s.readState();
            onServer(() -> then.accept(state));
        });
    }

    /**
     * Claims one state key for a Totem Forge pour if it is free (missing or empty), in one round trip on the storage thread, and counts the Shatter Totems waiting for {@code player} in the pending
     * items (travelling between servers, owed hand-backs): {@code then} hears, on the server thread, who holds the key afterwards
     * ({@code value} when this server got it) and that count. Nothing happens if the database cannot be reached, so a caller that
     * waits should time out.
     */
    public static void claimPour(String key, String value, UUID player, java.util.function.BiConsumer<String, Integer> then) {
        async("claim a Totem Forge pour", s -> {
            s.putState(Map.of(key, ""), true);
            String holder = s.casState(key, "", value) ? value : s.readStateKey(key);
            int owed = s.countPendingTotems(player);
            String answer = holder == null ? "" : holder;
            onServer(() -> then.accept(answer, owed));
        });
    }

    /** Changes a state key from {@code expected} to {@code value}; {@code then} hears whether this server was the one to do it. */
    public static void casState(String key, String expected, String value, Consumer<Boolean> then) {
        async("update the season state", s -> {
            boolean won = s.casState(key, expected, value);
            onServer(() -> then.accept(won));
        });
    }

    /** Leaves items (as SNBT) for a player to be handed over on whichever server they are on or next join. */
    /**
     * Stores items owed to a player for whichever server they are on next. When the database cannot take them (not connected, or
     * the write fails) they are kept in this world's own records instead, handed over at the player's next login here, so items
     * that already left an inventory (a totem leaving for a transfer, a no-totem server's logout) are never lost.
     */
    public static void addPending(UUID player, List<String> items) {
        List<String> copy = List.copyOf(items);
        MySqlStore s = store;
        MinecraftServer srv = server;
        if (s == null) {
            keepLocally(srv, player, copy);
            return;
        }
        worker().execute(() -> {
            try {
                s.addPending(player, copy);
            } catch (SQLException | RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core storage: could not store {} item(s) owed to {}; kept on this server instead: {}", copy.size(), player, e.toString());
                onServer(() -> keepLocally(srv, player, copy));
            }
        });
    }

    private static void keepLocally(@Nullable MinecraftServer srv, UUID player, List<String> encoded) {
        if (srv == null) {
            BSPCore.LOGGER.error("BSP-Core storage: {} item(s) owed to {} could not be kept anywhere: {}", encoded.size(), player, encoded);
            return;
        }
        var season = com.mrgregles.bsp_core.admin.SeasonData.get(srv);
        var owed = season.pendingItems.computeIfAbsent(player, k -> new java.util.ArrayList<>());
        for (String snbt : encoded) {
            try {
                net.minecraft.world.item.ItemStack stack = net.minecraft.world.item.ItemStack.of(net.minecraft.nbt.TagParser.parseTag(snbt));
                if (!stack.isEmpty()) {
                    owed.add(stack);
                }
            } catch (Exception e) {
                BSPCore.LOGGER.error("BSP-Core storage: an item owed to {} could not be read: {}", player, snbt);
            }
        }
        season.setDirty();
    }

    /** Takes whatever is waiting for the given players and hands it to {@code then} on the server thread. */
    /** Drops every item still owed to a player across the network (an admin wipe). */
    /**
     * A totem destroyed by an admin: its rows in the items owed (pending_items) are deleted, and the other servers are told to
     * retire it. Without Redis the other servers do not hear of it; a copy of it there would still be a husk once it reached this
     * server, but their own ledgers keep their record of it.
     */
    public static void totemDestroyed(UUID totemId) {
        String needle = pendingNeedle(totemId);
        async("drop a destroyed totem from the items owed", s -> s.removePendingContaining(needle));
        publish("totem_destroyed", totemId.toString());
    }

    /** How a totem's id reads inside a stored item (the SNBT of its tag), to find its rows in the items owed. */
    public static String pendingNeedle(UUID totemId) {
        return "TotemId:" + net.minecraft.nbt.NbtUtils.createUUID(totemId);
    }

    public static void clearPending(UUID player) {
        async("drop the items owed to a player", s -> s.clearPending(player));
    }

    public static void takePending(List<UUID> players, Consumer<Map<UUID, List<String>>> then) {
        List<UUID> copy = List.copyOf(players);
        async("collect items owed to players", s -> {
            Map<UUID, List<String>> owed = s.takePending(copy);
            onServer(() -> then.accept(owed)); // also when nothing was owed: a caller may have records to settle either way
        });
    }

    // ------------------------------------------------------------------ operator tools

    /** Tries to connect with the configured credentials and reports the outcome on the server thread. */
    public static void test(MinecraftServer srv, Consumer<String> report) {
        if (singlePlayer()) {
            report.accept(SINGLE_PLAYER);
            return;
        }
        worker().execute(() -> {
            String line;
            try (MySqlStore s = fromConfig()) {
                s.ensureSchema();
                line = "Connected: " + s.describe() + (s.hasMigrated() ? ". This server has migrated." : ". This server has not migrated yet.");
            } catch (SQLException | RuntimeException e) {
                line = "Could not connect: " + e.getMessage();
            }
            if (BSPConfig.REDIS_ENABLED.get()) {
                try (RedisLink r = redisFromConfig(m -> { })) {
                    line += " Redis: " + r.ping() + " from " + NetworkConfig.REDIS_HOST.get() + ":" + NetworkConfig.REDIS_PORT.get() + ".";
                } catch (java.io.IOException | RuntimeException e) {
                    line += " Redis: could not connect: " + e.getMessage() + ".";
                }
            }
            String out = line;
            srv.execute(() -> report.accept(out));
        });
    }

    /**
     * Copies this server's local records into the database and merges them with what is there. Works
     * in either storage mode, so it can be run before switching to "mysql". Refuses to run a second
     * time unless {@code force} is set. The local records are left as they are.
     */
    public static void migrate(MinecraftServer srv, boolean force, Consumer<List<String>> report) {
        if (singlePlayer()) {
            report.accept(List.of(SINGLE_PLAYER, "Nothing was copied."));
            return;
        }
        TotemLedger totems = TotemLedger.get(srv);
        FactoryLedger factories = FactoryLedger.get(srv);
        Set<UUID> grants = new HashSet<>(totems.allGranted());
        Map<UUID, Set<GlobalPos>> placed = copy(totems.allPlaced());
        Map<UUID, Map<GlobalPos, Long>> slices = factories.allWithTimes();
        List<TotemLevels> levels = totems.levelRows();
        List<com.mrgregles.bsp_core.kit.Kit> kits = new java.util.ArrayList<>();
        for (com.mrgregles.bsp_core.kit.Kit k : com.mrgregles.bsp_core.kit.KitLedger.get(srv).all()) {
            kits.add(k.copy());
        }
        Map<UUID, List<com.mrgregles.bsp_core.kit.KitLedger.Redeem>> kitRows = new HashMap<>();
        com.mrgregles.bsp_core.kit.KitLedger.get(srv).allRedeems().forEach((id, rows) -> kitRows.put(id, List.copyOf(rows)));
        Map<UUID, com.mrgregles.bsp_core.raid.RaidGear> raidGear = new HashMap<>();
        com.mrgregles.bsp_core.raid.RaidLedger.get(srv).allGear().forEach((id, g) -> raidGear.put(id, g.copy()));
        List<com.mrgregles.bsp_core.credit.CreditKind> creditKinds = new java.util.ArrayList<>();
        com.mrgregles.bsp_core.credit.CreditLedger.get(srv).kinds().forEach(k -> creditKinds.add(k.copy()));
        List<com.mrgregles.bsp_core.credit.CreditTicket> creditTickets = new java.util.ArrayList<>();
        com.mrgregles.bsp_core.credit.CreditLedger.get(srv).tickets().forEach(t -> creditTickets.add(com.mrgregles.bsp_core.credit.CreditTicket.load(t.save())));
        worker().execute(() -> {
            List<String> lines;
            try (MySqlStore s = fromConfig()) {
                s.ensureSchema();
                if (s.hasMigrated() && !force) {
                    lines = List.of("This server has already migrated to " + s.describe() + ".", "Nothing was changed. Use /bsp storage migrate force to copy the local records again.");
                } else {
                    int[] n = s.migrate(grants, placed, slices);
                    s.totemLevelsAll(levels);
                    int kitRowCount = 0;
                    for (com.mrgregles.bsp_core.kit.Kit k : kits) {
                        if (!s.kitExists(k.id)) {
                            s.kitWrite(k); // only kits the network does not have: never over a newer copy edited on another server
                        }
                    }
                    long raidMs = System.currentTimeMillis();
                    for (var e : raidGear.entrySet()) {
                        com.mrgregles.bsp_core.raid.RaidGear g = e.getValue();
                        s.raidGearMigrate(e.getKey(), g.save().toString(), g.kitId, g.packId, raidMs); // never over a row the network has
                    }
                    for (var e : kitRows.entrySet()) {
                        for (com.mrgregles.bsp_core.kit.KitLedger.Redeem r : e.getValue()) {
                            s.kitRedeemMigrate(e.getKey(), r);
                            kitRowCount++;
                        }
                    }
                    DbCredit credit = new DbCredit(s);
                    int creditCount = 0;
                    try {
                        for (com.mrgregles.bsp_core.credit.CreditKind k : creditKinds) {
                            if (!credit.kindExists(k.id)) {
                                credit.writeKind(k); // never over a kind edited on another server
                            }
                        }
                        for (com.mrgregles.bsp_core.credit.CreditTicket t : creditTickets) {
                            if (credit.insertTicket(t)) { // a ticket the network has already keeps its row
                                creditCount++;
                                if (t.firstUseMs > 0 || t.voided || t.warned != 0) {
                                    s.creditTicketMigrate(t.serial, t.firstUseMs, t.voided, t.warned);
                                }
                            }
                        }
                    } catch (SQLException e) {
                        throw e;
                    } catch (Exception e) {
                        throw new SQLException(e);
                    }
                    migratedHere = true;
                    lines = List.of("Migrated to " + s.describe() + ".",
                            "First-join grants: " + n[0] + " added, " + n[1] + " already in the database.",
                            "Placed totems written: " + n[2] + ". Factory slices written: " + n[3] + ".",
                            "Kits written: " + kits.size() + ", kit records: " + kitRowCount + ". Players with raid gear waiting: " + raidGear.size() + ".",
                            "Store credit kinds: " + creditKinds.size() + ", tickets written: " + creditCount + ". Spend no store credit on this server until it restarts in mysql mode: the copies up are as they are now.",
                            "The local records were not changed and stay as a backup.",
                            enabled() ? "Network storage is on." : "Now set storage.mode = \"mysql\" in the server config and restart the server.");
                }
            } catch (SQLException | RuntimeException e) {
                lines = List.of("Migration failed, nothing was written: " + e.getMessage());
            }
            List<String> out = lines;
            srv.execute(() -> report.accept(out));
        });
    }

    // ------------------------------------------------------------------ bank

    /** Opens or refreshes the account; {@code then} gets whether the starting pieces were given now, and the row (null if unreachable). */
    public static void bankEnsure(UUID id, String name, long starting, java.util.function.BiConsumer<Boolean, com.mrgregles.bsp_core.bank.BankAccount> then) {
        MySqlStore s = store;
        if (s == null) {
            then.accept(false, null);
            return;
        }
        worker().execute(() -> {
            boolean inserted = false;
            com.mrgregles.bsp_core.bank.BankAccount row = null;
            try {
                inserted = s.bankEnsure(id, name, starting);
                row = s.bankRead(id);
            } catch (SQLException | RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core storage: could not open the bank account of {}: {}", name, e.toString());
            }
            boolean i = inserted;
            com.mrgregles.bsp_core.bank.BankAccount r = row;
            onServer(() -> then.accept(i, r));
        });
    }

    public static void bankRead(UUID id, Consumer<com.mrgregles.bsp_core.bank.BankAccount> then) {
        MySqlStore s = store;
        if (s == null) {
            then.accept(null);
            return;
        }
        worker().execute(() -> {
            com.mrgregles.bsp_core.bank.BankAccount row = null;
            try {
                row = s.bankRead(id);
            } catch (SQLException | RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core storage: could not read a bank account: {}", e.toString());
            }
            com.mrgregles.bsp_core.bank.BankAccount r = row;
            onServer(() -> then.accept(r));
        });
    }

    /** Applies the deltas atomically; {@code then} gets the row after, or null when refused or unreachable. */
    /**
     * Changes a balance and writes its log row in one transaction. {@code then} gets the account after the change, or null when it
     * was refused (it would go below zero, or there is no account), and whether the database was reached: false means it was
     * rolled back (or never sent), so nothing changed.
     */
    public static void bankAdjust(UUID id, long dPieces, int[] dCoins, @Nullable com.mrgregles.bsp_core.bank.BankTransaction log,
                                  java.util.function.BiConsumer<com.mrgregles.bsp_core.bank.BankAccount, Boolean> then) {
        bankAdjust(id, dPieces, dCoins, log, null, null, 0, null, then);
    }

    /** {@link #bankAdjust} that also moves banked coins' team stamps (see {@link MySqlStore#bankAdjust(UUID, long, int[], com.mrgregles.bsp_core.bank.BankTransaction, com.mrgregles.bsp_core.coin.CoinTier, List, int, String)}). */
    public static void bankAdjust(UUID id, long dPieces, int[] dCoins, @Nullable com.mrgregles.bsp_core.bank.BankTransaction log, @Nullable com.mrgregles.bsp_core.coin.CoinTier tier,
                                  @Nullable List<com.mrgregles.bsp_core.bank.BankStamps.Lot> add, int take, @Nullable String team,
                                  java.util.function.BiConsumer<com.mrgregles.bsp_core.bank.BankAccount, Boolean> then) {
        MySqlStore s = store;
        if (s == null) {
            then.accept(null, false);
            return;
        }
        worker().execute(() -> {
            com.mrgregles.bsp_core.bank.BankAccount row = null;
            boolean reached = false;
            try {
                row = s.bankAdjust(id, dPieces, dCoins, log, tier, add, take, team);
                reached = true;
                if (row != null) {
                    publish("bank", id.toString());
                }
            } catch (SQLException | RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core storage: could not change a bank balance: {}", e.toString());
            }
            com.mrgregles.bsp_core.bank.BankAccount r = row;
            boolean ok = reached;
            onServer(() -> then.accept(r, ok));
        });
    }

    /** One account's part of a refund: its pieces and coins change, {@code take} of its banked coins of {@code takeTier} go out with their stamps, and its REFUND row. */
    public record RefundMove(UUID id, long dPieces, int[] dCoins, @Nullable com.mrgregles.bsp_core.coin.CoinTier takeTier, int take, com.mrgregles.bsp_core.bank.BankTransaction log) {}

    /** A log row whose refunded amounts grow by these, refused if they would pass the row's own amounts. */
    public record RefundMark(UUID id, long rowId, long pieces, int coins) {}

    /** {@code key} "ok" (with each move's account after and its REFUND row's id, in order), "already" (a row has less left than asked) or "short". */
    public record RefundOutcome(String key, List<com.mrgregles.bsp_core.bank.BankAccount> after, List<Long> logIds) {}

    /** A staff refund as one database transaction ({@link MySqlStore#bankRefund}); {@code then} gets null when the database was not reached (nothing changed). */
    public static void bankRefund(List<RefundMark> marks, List<RefundMove> moves, Consumer<RefundOutcome> then) {
        MySqlStore s = store;
        if (s == null) {
            then.accept(null);
            return;
        }
        worker().execute(() -> {
            RefundOutcome out = null;
            try {
                out = s.bankRefund(marks, moves);
                if (out.key().equals("ok")) {
                    for (RefundMove m : moves) {
                        publish("bank", m.id().toString());
                    }
                }
            } catch (SQLException | RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core storage: could not refund a bank row: {}", e.toString());
            }
            RefundOutcome r = out;
            onServer(() -> then.accept(r));
        });
    }

    /** Turns a one-time switch on ({@code remote_shops}, {@code remote_market}) only if it is off: {@code then} gets true when set now, false when it was on, null when unreachable. */
    public static void bankUnlock(UUID id, String column, Consumer<Boolean> then) {
        MySqlStore s = store;
        if (s == null) {
            then.accept(null);
            return;
        }
        worker().execute(() -> {
            Boolean set = null;
            try {
                set = s.bankUnlock(id, column);
                if (set) {
                    publish("bank", id.toString());
                }
            } catch (SQLException | RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core storage: could not unlock {}: {}", column, e.toString());
            }
            Boolean r = set;
            onServer(() -> then.accept(r));
        });
    }

    public static void bankSet(UUID id, long pieces, Consumer<com.mrgregles.bsp_core.bank.BankAccount> then) {
        MySqlStore s = store;
        if (s == null) {
            then.accept(null);
            return;
        }
        worker().execute(() -> {
            com.mrgregles.bsp_core.bank.BankAccount row = null;
            try {
                row = s.bankSet(id, pieces);
                publish("bank", id.toString());
            } catch (SQLException | RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core storage: could not set a bank balance: {}", e.toString());
            }
            com.mrgregles.bsp_core.bank.BankAccount r = row;
            onServer(() -> then.accept(r));
        });
    }

    public static void bankTransfer(UUID from, UUID to, long amount, Consumer<com.mrgregles.bsp_core.bank.BankResult> then) {
        MySqlStore s = store;
        if (s == null) {
            then.accept(com.mrgregles.bsp_core.bank.BankResult.fail("unreachable"));
            return;
        }
        worker().execute(() -> {
            com.mrgregles.bsp_core.bank.BankResult r;
            try {
                r = s.bankTransfer(from, to, amount);
                if (r.ok()) {
                    publish("bank", from.toString());
                    publish("bank", to.toString());
                }
            } catch (SQLException | RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core storage: could not transfer pieces: {}", e.toString());
                r = com.mrgregles.bsp_core.bank.BankResult.fail("unreachable");
            }
            com.mrgregles.bsp_core.bank.BankResult rr = r;
            onServer(() -> then.accept(rr));
        });
    }

    public static void bankFlags(UUID id, @Nullable Boolean acceptPay, @Nullable Boolean remoteShops, @Nullable Boolean remoteMarket, @Nullable Long seenMs) {
        async("update bank account switches", s -> {
            s.bankFlags(id, acceptPay, remoteShops, remoteMarket, seenMs);
            if (acceptPay != null || remoteShops != null || remoteMarket != null) {
                publish("bank", id.toString());
            }
        });
    }

    /** One key of the shared state: {@code then} gets its value ("" when missing), or null when the database is unreachable. */
    public static void readStateKey(String key, Consumer<String> then) {
        MySqlStore s = store;
        if (s == null) {
            then.accept(null);
            return;
        }
        worker().execute(() -> {
            String value = null;
            try {
                String v = s.readStateKey(key);
                value = v == null ? "" : v;
            } catch (SQLException | RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core storage: could not read the shared state {}: {}", key, e.toString());
            }
            String answer = value;
            onServer(() -> then.accept(answer));
        });
    }

    /** Writes one key of the shared state; {@code then} hears whether it went in. */
    public static void writeStateKey(String key, String value, Consumer<Boolean> then) {
        MySqlStore s = store;
        if (s == null) {
            then.accept(false);
            return;
        }
        worker().execute(() -> {
            boolean ok = false;
            try {
                s.putState(Map.of(key, value), false);
                ok = true;
            } catch (SQLException | RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core storage: could not write the shared state {}: {}", key, e.toString());
            }
            boolean answer = ok;
            onServer(() -> then.accept(answer));
        });
    }

    /** Claims the lottery's draw network-wide: true when this server got it, false when another draw holds it, null when unreachable. */
    public static void lotteryClaim(String draw, long now, long staleMs, Consumer<Boolean> then) {
        MySqlStore s = store;
        if (s == null) {
            then.accept(null);
            return;
        }
        worker().execute(() -> {
            Boolean got = null;
            try {
                got = s.lotteryClaim(draw, now, staleMs);
            } catch (SQLException | RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core storage: could not claim the lottery draw: {}", e.toString());
            }
            Boolean answer = got;
            onServer(() -> then.accept(answer));
        });
    }

    public static void lotteryRelease(String draw) {
        async("free the lottery draw", s -> s.lotteryRelease(draw));
    }

    /** What a lottery payout came to: "ok" with the pieces and the winner's balance, "empty", "untouched" (surely not paid) or "unsure". */
    public record Payout(String key, long pieces, long winnerPieces) {}

    public static void lotteryPayout(com.mrgregles.bsp_core.lottery.LotteryWin win, Consumer<Payout> then) {
        MySqlStore s = store;
        if (s == null) {
            then.accept(new Payout("untouched", 0, -1));
            return;
        }
        worker().execute(() -> {
            Payout p;
            try {
                long[] r = s.lotteryPayout(win);
                p = r[0] > 0 ? new Payout("ok", r[0], r[1]) : new Payout("empty", 0, -1);
            } catch (com.mrgregles.bsp_core.market.MarketDb.Untouched e) {
                BSPCore.LOGGER.error("BSP-Core storage: the lottery payout did not happen: {}", e.toString());
                p = new Payout("untouched", 0, -1);
            } catch (SQLException | RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core storage: the lottery payout's answer was lost (it may have happened): {}", e.toString());
                p = new Payout("unsure", 0, -1);
            }
            Payout answer = p;
            onServer(() -> then.accept(answer));
        });
    }

    /** Tells the other servers about a lottery draw (kind {@code lottery}); harmless without Redis. */
    public static void publishLottery(String payload) {
        publish("lottery", payload);
    }

    /**
     * What a daily reward claim came to: "paid" (with the pieces and the balance after), "already" (the day was paid), and, to
     * be tried again, "no_account", "unreachable", "untouched" (surely nothing happened) or "unsure" (the answer was lost after
     * the commit may have gone in; trying again is safe, the claim is in the same transaction).
     */
    public record Daily(String key, long pieces, long balance) {}

    public static void dailyReward(UUID id, int day, long amount, Consumer<Daily> then) {
        MySqlStore s = store;
        if (s == null) {
            then.accept(new Daily("unreachable", 0, -1));
            return;
        }
        String here = com.mrgregles.bsp_core.bank.Bank.serverId();
        worker().execute(() -> {
            Daily d;
            try {
                long[] r = s.dailyReward(id, day, amount, here);
                d = r[0] > 0 ? new Daily("paid", r[0], r[1]) : r[0] == 0 ? new Daily("already", 0, -1) : new Daily("no_account", 0, -1);
            } catch (com.mrgregles.bsp_core.market.MarketDb.Untouched e) {
                BSPCore.LOGGER.error("BSP-Core storage: a daily reward could not be paid (will try again): {}", e.toString());
                d = new Daily("untouched", 0, -1);
            } catch (SQLException | RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core storage: a daily reward's answer was lost (will check again): {}", e.toString());
                d = new Daily("unsure", 0, -1);
            }
            Daily answer = d;
            onServer(() -> then.accept(answer));
        });
    }

    /**
     * Claims a Totem Compass start for {@code id} across the network: {@code then} gets {@code untilMs} when it was claimed, the
     * wait already running (another server's, or an earlier start) when not, or null when the database could not be asked.
     */
    public static void compassClaim(UUID id, long nowMs, long untilMs, Consumer<Long> then) {
        MySqlStore s = store;
        if (s == null) {
            then.accept(null);
            return;
        }
        worker().execute(() -> {
            Long r;
            try {
                r = s.compassClaim(id, nowMs, untilMs);
            } catch (SQLException | RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core storage: a Totem Compass start could not be checked: {}", e.toString());
                r = null;
            }
            Long answer = r;
            onServer(() -> then.accept(answer));
        });
    }

    /** Gives back a Totem Compass claim whose compass did not start (see {@link MySqlStore#compassRelease}). */
    public static void compassRelease(UUID id, long untilMs) {
        async("give back a Totem Compass start", s -> s.compassRelease(id, untilMs));
    }

    // ------------------------------------------------------------------ totem looks

    /** NBT to text for the database: base64 of the uncompressed tag. */
    public static String lookData(net.minecraft.nbt.CompoundTag tag) {
        try {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            net.minecraft.nbt.NbtIo.write(tag, new java.io.DataOutputStream(out));
            return java.util.Base64.getEncoder().encodeToString(out.toByteArray());
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Text from the database back to NBT; null when it is empty or unreadable. */
    @Nullable
    public static net.minecraft.nbt.CompoundTag lookData(String data) {
        if (data == null || data.isEmpty()) {
            return null;
        }
        try {
            return net.minecraft.nbt.NbtIo.read(new java.io.DataInputStream(new java.io.ByteArrayInputStream(java.util.Base64.getDecoder().decode(data))));
        } catch (java.io.IOException | IllegalArgumentException e) {
            BSPCore.LOGGER.warn("BSP-Core storage: a totem look record could not be read: {}", e.toString());
            return null;
        }
    }

    /** Writes a player's look record to the network and tells the other servers; nothing without a database. */
    public static void lookOwnerWrite(UUID id, net.minecraft.nbt.CompoundTag record, long updatedMs) {
        String data = lookData(record);
        async("write a player's totem looks", s -> {
            s.lookOwnerWrite(id, data, updatedMs);
            publish("looks", id.toString());
        });
    }

    /** Records on the network that staff cleared a player's looks at {@code clearedMs}. */
    public static void lookOwnerCleared(UUID id, long clearedMs) {
        async("record a totem looks clear", s -> {
            s.lookOwnerCleared(id, clearedMs);
            publish("looks", id.toString());
        });
    }

    /** Reads one player's look record (all players' with {@code id} null) into this server, then runs {@code then} on the server thread. */
    public static void lookOwnerRead(MinecraftServer srv, @Nullable UUID id, Runnable then) {
        MySqlStore s = store;
        if (s == null) {
            then.run();
            return;
        }
        worker().execute(() -> {
            List<MySqlStore.LookOwnerRow> rows = List.of();
            try {
                rows = s.lookOwners(id);
            } catch (SQLException | RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core storage: could not read totem looks: {}", e.toString());
            }
            List<MySqlStore.LookOwnerRow> got = rows;
            onServer(() -> {
                var owners = com.mrgregles.bsp_core.looks.LookOwners.get(srv);
                for (MySqlStore.LookOwnerRow r : got) {
                    net.minecraft.nbt.CompoundTag data = lookData(r.data());
                    if (data != null || r.clearedMs() > 0) {
                        owners.arrived(srv, r.id(), data == null ? new net.minecraft.nbt.CompoundTag() : data, r.clearedMs());
                    }
                }
                then.run();
            });
        });
    }

    // ------------------------------------------------------------------ machine tracking

    /** Writes a player's machine tracking record to the network and tells the other servers; nothing without a database. */
    public static void trackerWrite(UUID id, net.minecraft.nbt.CompoundTag record, long updatedMs, long resetMs) {
        if (store == null) {
            return;
        }
        String data = lookData(record);
        async("write a player's machine tracking", s -> {
            s.trackerWrite(id, data, updatedMs, resetMs);
            publish("tracker", id.toString());
        });
    }

    /**
     * Reads one player's machine tracking record into this server, then runs {@code then} on the server thread (at once without a
     * database). The record's reset stamp is the row's, which a later write never lowers.
     */
    public static void trackerRead(MinecraftServer srv, UUID id, Runnable then) {
        MySqlStore s = store;
        if (s == null) {
            then.run();
            return;
        }
        worker().execute(() -> {
            MySqlStore.TrackerRow row = null;
            try {
                row = s.trackerRead(id);
            } catch (SQLException | RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core storage: could not read a player's machine tracking: {}", e.toString());
            }
            MySqlStore.TrackerRow got = row;
            onServer(() -> {
                if (got != null) {
                    net.minecraft.nbt.CompoundTag data = lookData(got.data());
                    if (data != null) {
                        data.putLong("updated", Math.max(data.getLong("updated"), got.updatedMs()));
                        data.putLong("reset", Math.max(data.getLong("reset"), got.resetMs()));
                        com.mrgregles.bsp_core.tracking.TrackerOwners.get(srv).arrived(srv, id, data);
                    }
                }
                then.run();
            });
        });
    }

    /** Raises a player's Totem Compass wait on the network to at least {@code untilMs}; nothing without a database. */
    public static void compassRaise(UUID id, long untilMs) {
        async("record a Totem Compass wait", s -> s.compassRaise(id, untilMs));
    }

    /** Copies {@code player}'s Totem Compass wait from the network into this server's record, so their compass screens show it. */
    public static void compassWaitRead(MinecraftServer srv, UUID id) {
        MySqlStore s = store;
        if (s == null) {
            return;
        }
        worker().execute(() -> {
            try {
                long until = s.compassWait(id);
                if (until > 0) {
                    onServer(() -> com.mrgregles.bsp_core.compass.CompassCooldowns.get(srv).start(id, until));
                }
            } catch (SQLException | RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core storage: could not read a Totem Compass wait: {}", e.toString());
            }
        });
    }

    public static void lotterySeen(com.mrgregles.bsp_core.lottery.LotteryPlayer p, boolean ranksKnown) {
        async("record a player for the lottery", s -> s.lotterySeen(p, ranksKnown));
    }

    /** Players seen at or after {@code sinceMs}, or null when unreachable. */
    public static void lotteryPlayers(long sinceMs, Consumer<List<com.mrgregles.bsp_core.lottery.LotteryPlayer>> then) {
        MySqlStore s = store;
        if (s == null) {
            then.accept(null);
            return;
        }
        worker().execute(() -> {
            List<com.mrgregles.bsp_core.lottery.LotteryPlayer> list = null;
            try {
                list = s.lotteryPlayers(sinceMs);
            } catch (SQLException | RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core storage: could not read the lottery's players: {}", e.toString());
            }
            List<com.mrgregles.bsp_core.lottery.LotteryPlayer> l = list;
            onServer(() -> then.accept(l));
        });
    }

    public static void bankLog(UUID id, com.mrgregles.bsp_core.bank.BankTransaction tx) {
        async("write a bank log line", s -> s.bankLog(id, tx));
    }

    /** The newest log entries from the database, or null when unreachable. */
    public static void bankLogRead(UUID id, Consumer<List<com.mrgregles.bsp_core.bank.BankTransaction>> then) {
        MySqlStore s = store;
        if (s == null) {
            then.accept(null);
            return;
        }
        worker().execute(() -> {
            List<com.mrgregles.bsp_core.bank.BankTransaction> list = null;
            try {
                list = s.bankLogRead(id, BSPConfig.getOr(BSPConfig.BANK_LOG_ENTRIES, 500), BSPConfig.getOr(BSPConfig.BANK_LOG_DAYS, 90));
            } catch (SQLException | RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core storage: could not read a bank log: {}", e.toString());
            }
            List<com.mrgregles.bsp_core.bank.BankTransaction> l = list;
            onServer(() -> then.accept(l));
        });
    }

    /** {@code then} gets {slots, rentUntil, itemsSnbt}, or null when the network has no box or is unreachable. */
    /** The player's box row (slots, rent until, items), an empty array when the network has none, or null when unreachable. */
    public static void bankBoxRead(UUID id, Consumer<Object[]> then) {
        MySqlStore s = store;
        if (s == null) {
            then.accept(null);
            return;
        }
        worker().execute(() -> {
            Object[] row = null;
            try {
                row = s.bankBoxRead(id);
                if (row == null) {
                    row = new Object[0];
                }
            } catch (SQLException | RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core storage: could not read a deposit box: {}", e.toString());
            }
            Object[] r = row;
            onServer(() -> then.accept(r));
        });
    }

    public static void bankBoxWrite(UUID id, int slots, long until, String items) {
        async("save a deposit box", s -> {
            s.bankBoxWrite(id, slots, until, items);
            publish("box", id.toString());
        });
    }

    // ------------------------------------------------------------------ Rift Chest stores (riftchest/NetworkRiftBackend)

    /** {server, player, name, data} as {@link MySqlStore#riftTake} gives it, on the server thread; null when the database cannot be reached. */
    public static void riftTake(UUID team, String player, String name, int leaseSeconds, @Nullable String emptyData, Consumer<Object[]> then) {
        riftTake(team, player, name, leaseSeconds, emptyData, 0, then);
    }

    /** As above; another server's hold counts until {@code graceSeconds} past its time (staff changes). */
    public static void riftTake(UUID team, String player, String name, int leaseSeconds, @Nullable String emptyData, int graceSeconds, Consumer<Object[]> then) {
        MySqlStore s = store;
        if (s == null) {
            then.accept(null);
            return;
        }
        String server = BSPConfig.STORAGE_SERVER_ID.get();
        worker().execute(() -> {
            Object[] row = null;
            try {
                row = s.riftTake(team, server, player, name, leaseSeconds, emptyData, graceSeconds);
            } catch (SQLException | RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core storage: could not open a Rift Chest store: {}", e.toString());
            }
            Object[] r = row;
            onServer(() -> then.accept(r));
        });
    }

    /** Renews this server's hold; {@code then} gets true, false when the hold is lost, or null when the database could not answer. */
    public static void riftRenew(UUID team, int leaseSeconds, Consumer<Boolean> then) {
        MySqlStore s = store;
        if (s == null) {
            then.accept(null);
            return;
        }
        String server = BSPConfig.STORAGE_SERVER_ID.get();
        worker().execute(() -> {
            Boolean held = null;
            try {
                held = s.riftRenew(team, server, leaseSeconds);
            } catch (SQLException | RuntimeException e) {
                BSPCore.LOGGER.warn("BSP-Core storage: could not renew a Rift Chest hold: {}", e.toString());
            }
            Boolean h = held;
            onServer(() -> then.accept(h));
        });
    }

    /** Writes a store this server holds: kept, refused (the hold is lost or the row gone), or failed (the database; try again). */
    public static void riftWrite(UUID team, String data, Consumer<com.mrgregles.bsp_core.riftchest.RiftBackend.Written> then) {
        riftWrite(team, data, null, List.of(), then);
    }

    /** As above, adding {@code owed} to {@code owedTo}'s items owed in the same transaction (a staff take). */
    public static void riftWrite(UUID team, String data, @Nullable UUID owedTo, List<String> owed, Consumer<com.mrgregles.bsp_core.riftchest.RiftBackend.Written> then) {
        MySqlStore s = store;
        if (s == null) {
            then.accept(com.mrgregles.bsp_core.riftchest.RiftBackend.Written.FAILED);
            return;
        }
        String server = BSPConfig.STORAGE_SERVER_ID.get();
        worker().execute(() -> {
            var result = com.mrgregles.bsp_core.riftchest.RiftBackend.Written.FAILED;
            try {
                result = s.riftWrite(team, server, data, BSPConfig.getOr(BSPConfig.RIFT_LEASE_SECONDS, 60), owedTo, owed) ? com.mrgregles.bsp_core.riftchest.RiftBackend.Written.OK : com.mrgregles.bsp_core.riftchest.RiftBackend.Written.LOST;
            } catch (SQLException | RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core storage: could not save a Rift Chest store (kept here, tried again): {}", e.toString());
            }
            var done = result;
            onServer(() -> then.accept(done));
        });
    }

    /** Every Rift Chest store (or only {@code team}'s) as {@link MySqlStore#riftList} rows; null when off or unreachable. */
    public static void riftList(@Nullable UUID team, Consumer<List<String[]>> then) {
        MySqlStore s = store;
        if (s == null) {
            then.accept(null);
            return;
        }
        worker().execute(() -> {
            List<String[]> rows = null;
            try {
                rows = s.riftList(team);
            } catch (SQLException | RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core storage: could not list the Rift Chest stores: {}", e.toString());
            }
            List<String[]> r = rows;
            onServer(() -> then.accept(r));
        });
    }

    public static void riftRelease(UUID team) {
        String server = BSPConfig.STORAGE_SERVER_ID.get();
        async("let go of a Rift Chest store", s -> s.riftRelease(team, server));
    }

    public static void riftFreeze(UUID team, UUID leader, int keepDays, String emptyData) {
        async("keep a disbanded team's Rift Chest store", s -> s.riftFreeze(team, leader, keepDays, emptyData));
    }

    /** Gives a leader's waiting store to their new team: true when done (or none waits), false to try again (held in time, or unreachable). */
    public static void riftReclaim(UUID leader, UUID newTeam, Consumer<Boolean> then) {
        MySqlStore s = store;
        if (s == null) {
            then.accept(false);
            return;
        }
        worker().execute(() -> {
            boolean done = false;
            try {
                done = s.riftReclaim(leader, newTeam);
            } catch (SQLException | RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core storage: could not give a leader's waiting Rift Chest store to their new team (tried again): {}", e.toString());
            }
            boolean answer = done;
            onServer(() -> then.accept(answer));
        });
    }

    /** The waiting stores whose wait is over, taken out of the database: {team, leader, data}; an empty list when off or unreachable. */
    public static void riftTakeDue(Consumer<List<String[]>> then) {
        MySqlStore s = store;
        if (s == null) {
            then.accept(List.of());
            return;
        }
        worker().execute(() -> {
            List<String[]> due = List.of();
            try {
                due = s.riftTakeDue();
            } catch (SQLException | RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core storage: could not read the disbanded teams' Rift Chest stores: {}", e.toString());
            }
            List<String[]> d = due;
            onServer(() -> then.accept(d));
        });
    }

    // ------------------------------------------------------------------ shops

    public static void shopWrite(String id, String name, String data) {
        async("save a shop", s -> {
            s.shopWrite(id, name, data);
            publish("shop", id);
        });
    }

    public static void shopDelete(String id) {
        async("delete a shop", s -> {
            s.shopDelete(id);
            s.countsReset(id, 0, Integer.MAX_VALUE);
            s.dropDraw(id);
            publish("shop", "-" + id);
        });
    }

    /** Every shop trade since {@code since} from the database (every server), for the shop report; null when it could not be read. */
    public static void shopTrades(long since, Consumer<List<com.mrgregles.bsp_core.shop.ShopReport.Row>> then) {
        MySqlStore s = store;
        if (s == null) {
            then.accept(null);
            return;
        }
        worker().execute(() -> {
            List<com.mrgregles.bsp_core.shop.ShopReport.Row> rows = null;
            try {
                rows = s.shopTrades(since);
            } catch (SQLException | RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core storage: could not read the shop trades: {}", e.toString());
            }
            var done = rows;
            onServer(() -> then.accept(done));
        });
    }

    /** Work on the store credit tables, on the storage thread. */
    public interface CreditWork<T> {
        T run(com.mrgregles.bsp_core.credit.CreditStore store) throws Exception;
    }

    /**
     * Runs {@code work} on the network's store credit tables on the storage thread and hands its answer back on the server thread:
     * null when the database is not connected or the work failed (logged). With {@code notice}, the other servers are told (Redis
     * kind {@code credit}) once the work is done.
     */
    public static <T> void credit(String what, CreditWork<T> work, @Nullable String notice, Consumer<T> then) {
        MySqlStore s = store;
        if (s == null) {
            then.accept(null);
            return;
        }
        worker().execute(() -> {
            T answer = null;
            try {
                answer = work.run(new DbCredit(s));
                if (notice != null) {
                    publish("credit", notice);
                }
            } catch (Exception e) {
                BSPCore.LOGGER.error("BSP-Core storage: could not {}: {}", what, e.toString());
            }
            T done = answer;
            onServer(() -> then.accept(done));
        });
    }

    /** Work on the shop counts in the database (or a GameTest's stand-in), on the storage thread. */
    public interface CountWork<T> {
        T run(com.mrgregles.bsp_core.shop.CountStore counts) throws Exception;
    }

    /**
     * Runs {@code work} on the database's shop counts on the storage thread and hands its answer back
     * on the server thread: null when the database is not connected or the work failed (logged).
     * With {@code notifyShop}, the other servers are told that shop's counts changed.
     */
    public static <T> void shopCounts(String what, CountWork<T> work, @Nullable String notifyShop, Consumer<T> then) {
        MySqlStore s = store;
        if (s == null) {
            then.accept(null);
            return;
        }
        worker().execute(() -> {
            T answer = null;
            try {
                answer = work.run(new DbCounts(s));
                if (notifyShop != null) {
                    publish("shopcount", notifyShop);
                }
            } catch (Exception e) {
                BSPCore.LOGGER.error("BSP-Core storage: could not {}: {}", what, e.toString());
            }
            T done = answer;
            onServer(() -> then.accept(done));
        });
    }

    /** Tells the other servers a shop's counts or draw changed (Redis kind {@code shopcount}; see {@link com.mrgregles.bsp_core.shop.Shops#countNotice}). */
    public static void tellShopCount(String notice) {
        publish("shopcount", notice);
    }

    /** The database as a {@link com.mrgregles.bsp_core.shop.CountStore}. */
    private record DbCounts(MySqlStore s) implements com.mrgregles.bsp_core.shop.CountStore {
        @Override
        public <T> T locked(String shop, int card, boolean selling, UUID player, java.util.function.BiFunction<com.mrgregles.bsp_core.shop.ShopLedger.Count, com.mrgregles.bsp_core.shop.ShopLedger.Count, T> change) throws SQLException {
            return s.countsLocked(shop, card, selling, player, change);
        }

        @Override
        public Map<String, com.mrgregles.bsp_core.shop.ShopLedger.Count> read(String shop) throws SQLException {
            return s.countsRead(shop);
        }

        @Override
        public void reset(String shop, int from, int to) throws SQLException {
            s.countsReset(shop, from, to);
        }

        @Override
        public void dropIf(String shop, int card, boolean selling, UUID player, int left, long at) throws SQLException {
            s.countsDropIf(shop, card, selling, player, left, at);
        }

        @Override
        public boolean moveOnce(String serverId, Map<String, Map<String, com.mrgregles.bsp_core.shop.ShopLedger.Count>> counts) throws SQLException {
            return s.countsMoveOnce(serverId, counts);
        }

        @Override
        public com.mrgregles.bsp_core.shop.ShopLedger.Draw drawLocked(String shop, java.util.function.UnaryOperator<com.mrgregles.bsp_core.shop.ShopLedger.Draw> change) throws SQLException {
            return s.drawLocked(shop, change);
        }

        @Override
        public void dropDraw(String shop) throws SQLException {
            s.dropDraw(shop);
        }

        @Override
        public Map<String, com.mrgregles.bsp_core.shop.ShopLedger.Count> readCard(String shop, int card, boolean selling, UUID player) throws SQLException {
            return s.countsReadCard(shop, card, selling, player);
        }

        @Override
        public com.mrgregles.bsp_core.shop.ShopLedger.Draw readDraw(String shop) throws SQLException {
            return s.drawRead(shop);
        }
    }

    /** Loads one shop (or all with null) from the database into this server's ledger. */
    public static void shopReload(@Nullable String id) {
        MySqlStore s = store;
        MinecraftServer srv = server;
        if (s == null || srv == null) {
            return;
        }
        long asked = com.mrgregles.bsp_core.shop.Shops.localChangeMark(); // a shop saved or deleted here after this keeps what this server did
        worker().execute(() -> {
            Map<String, String> rows;
            try {
                rows = s.shopRead(id);
            } catch (SQLException | RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core storage: could not read shops: {}", e.toString());
                return;
            }
            onServer(() -> {
                var ledger = com.mrgregles.bsp_core.shop.ShopLedger.get(srv);
                List<String> changed = new java.util.ArrayList<>(); // only the records that moved on: the five-minute catch-up reads every shop
                for (var e : rows.entrySet()) {
                    try {
                        var shop = com.mrgregles.bsp_core.shop.Shop.load(net.minecraft.nbt.TagParser.parseTag(e.getValue()));
                        var had = ledger.shop(shop.id);
                        if (com.mrgregles.bsp_core.shop.Shops.changedHereSince(shop.id, asked)) {
                            continue; // read before this server's own save or delete of it reached the database: the next read brings the network's record
                        }
                        ledger.put(shop);
                        if (had == null || had.edited != shop.edited) {
                            changed.add(shop.id);
                        }
                    } catch (Exception ex) {
                        BSPCore.LOGGER.error("BSP-Core storage: shop {} is unreadable: {}", e.getKey(), ex.toString());
                    }
                }
                for (String c : changed) {
                    com.mrgregles.bsp_core.shop.Shops.changed(srv, c, false, true); // a shop turned off on another server closes here too
                }
                if (id != null && rows.isEmpty() && ledger.shop(id) != null && !com.mrgregles.bsp_core.shop.Shops.changedHereSince(id, asked)) {
                    ledger.remove(id);
                    com.mrgregles.bsp_core.shop.Shops.changed(srv, id, true, true);
                }
                if (id == null) {
                    shopsRead = true;
                }
            });
        });
    }

    // ------------------------------------------------------------------ the marketplace

    /** The network's marketplace, or null while network storage is off. */
    @Nullable
    public static com.mrgregles.bsp_core.market.NetworkMarket market() {
        return store != null ? market : null;
    }

    /** The network's buy orders, or null while network storage is off. */
    @Nullable
    public static com.mrgregles.bsp_core.market.NetworkOrders orders() {
        return store != null ? orders : null;
    }

    /** The network's bounties, or null while network storage is off. */
    @Nullable
    public static com.mrgregles.bsp_core.bounty.NetworkBounties bounties() {
        return store != null ? bounties : null;
    }

    /** Bank accounts whose name contains {@code q} (lower case), at most {@code limit}; empty when the database cannot be read. On the server thread. */
    public static void bankNames(String q, int limit, Consumer<List<Map.Entry<UUID, String>>> then) {
        MySqlStore s = store;
        if (s == null) {
            then.accept(List.of());
            return;
        }
        worker().execute(() -> {
            List<Map.Entry<UUID, String>> rows = List.of();
            try {
                rows = s.bankNames(q, limit);
            } catch (SQLException | RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core storage: could not list players: {}", e.toString());
            }
            List<Map.Entry<UUID, String>> r = rows;
            onServer(() -> then.accept(r));
        });
    }

    private static com.mrgregles.bsp_core.bounty.NetworkBounties newBounties(MySqlStore s) {
        String sid = BSPConfig.getOr(BSPConfig.STORAGE_SERVER_ID, "server");
        com.mrgregles.bsp_core.bounty.BountyDb db = new com.mrgregles.bsp_core.bounty.BountyDb() {
            @Override
            public Done place(com.mrgregles.bsp_core.bounty.Bounty bounty, int maxOpen) throws Exception {
                return s.bountyPlace(bounty, maxOpen, sid);
            }

            @Override
            public boolean placed(String id) throws Exception {
                return s.bountyPlaced(id);
            }

            @Override
            public List<com.mrgregles.bsp_core.bounty.Bounty> open() throws Exception {
                return s.bountyOpen();
            }

            @Override
            public List<com.mrgregles.bsp_core.bounty.BountyStore.Closed> closed(int limit) throws Exception {
                return s.bountyClosed(limit);
            }

            @Override
            public Done accept(String id, com.mrgregles.bsp_core.bounty.Bounty.Hunter hunter, int maxPerHunter, long now) throws Exception {
                return s.bountyAccept(id, hunter, maxPerHunter, now);
            }

            @Override
            public Done abandon(String id, UUID hunter) throws Exception {
                return s.bountyAbandon(id, hunter);
            }

            @Override
            public Done end(String id, com.mrgregles.bsp_core.bounty.BountyStore.Ending ending, String by, long now) throws Exception {
                return s.bountyEnd(id, ending, by, now, sid);
            }

            @Override
            public Done claim(String id, UUID hunter, String hunterName, long killMs, long now) throws Exception {
                return s.bountyClaim(id, hunter, hunterName, killMs, now, sid);
            }

            @Override
            public Done extend(String id, long addMs, long now, long capMs) throws Exception {
                return s.bountyExtend(id, addMs, now, capMs);
            }

            @Override
            public Done setNotes(String id, String notes) throws Exception {
                return s.bountyChange(id, b -> b.withNotes(notes));
            }

            @Override
            public void sweep(long beforeMs) throws Exception {
                s.bountySweep(beforeMs);
            }
        };
        // a payout or refund in coins puts them in a Collect box in the database: this server's copy is read again, the others told
        Consumer<UUID> boxChanged = id -> {
            var m = market();
            if (m != null) {
                m.refreshBox(id);
            }
            publish("mbox", id.toString());
        };
        return new com.mrgregles.bsp_core.bounty.NetworkBounties(db, r -> worker().execute(r), NetworkStorage::onServer, () -> publish("bounty", ""),
                com.mrgregles.bsp_core.bounty.BountyLedger::get, boxChanged);
    }

    /** Tells the other servers a bank account changed in the database (their cached copy re-reads it). */
    public static void bankChanged(UUID id) {
        if (store != null) {
            publish("bank", id.toString());
        }
    }

    private static com.mrgregles.bsp_core.trade.TradeDb newTradeDb(MySqlStore s, @Nullable MinecraftServer srv) {
        return new com.mrgregles.bsp_core.trade.TradeDb() {
            @Override
            public Settled settle(String attempt, UUID a, long aPieces, UUID b, long bPieces, List<net.minecraft.world.item.ItemStack> hostItems,
                                  @Nullable UUID hostItemsTo, @Nullable UUID escrowOwner, @Nullable UUID escrowTo) throws Exception {
                return s.tradeSettle(attempt, a, aPieces, b, bPieces, hostItems, hostItemsTo, escrowOwner, escrowTo);
            }

            @Override
            public void escrow(String attempt, UUID owner, List<net.minecraft.world.item.ItemStack> items) throws Exception {
                s.tradeEscrow(attempt, owner, items);
            }

            @Override
            public String decideAbort(String attempt) throws Exception {
                return s.tradeDecideAbort(attempt);
            }

            @Override
            public List<net.minecraft.world.item.ItemStack> takeEscrow(String attempt, UUID owner) throws Exception {
                return s.tradeTakeEscrow(attempt, owner);
            }

            @Override
            public Recovered recoverEscrow(String attempt, UUID owner) throws Exception {
                return s.tradeRecoverEscrow(attempt, owner);
            }

            /** Delivery goes through the usual pending-items path (it knows totems and the inventory sync mods): fetch now, hand nothing over here. */
            @Override
            public List<net.minecraft.world.item.ItemStack> takePending(UUID player) {
                MinecraftServer m = srv;
                if (m != null) {
                    onServer(() -> com.mrgregles.bsp_core.admin.SeasonSync.fetchPending(m));
                }
                return List.of();
            }

            @Override
            public int sweep(long beforeMs) throws Exception {
                return s.tradeSweep(beforeMs);
            }
        };
    }

    private static com.mrgregles.bsp_core.market.NetworkMarket newMarket(MySqlStore s) {
        com.mrgregles.bsp_core.market.MarketDb db = new com.mrgregles.bsp_core.market.MarketDb() {
            @Override
            public Done list(com.mrgregles.bsp_core.market.MarketLot lot, long tax, int maxLots) throws Exception {
                return s.marketList(lot, tax, maxLots);
            }

            @Override
            public boolean committed(String attempt) throws Exception {
                return s.marketCommitted(attempt);
            }

            @Override
            public void flush(String attempt, List<com.mrgregles.bsp_core.market.MarketLot> lots, List<com.mrgregles.bsp_core.market.MarketLot> unsure,
                              Map<UUID, List<net.minecraft.world.item.ItemStack>> boxes) throws Exception {
                s.marketFlush(attempt, lots, unsure, boxes);
            }

            @Override
            public List<String> openIds() throws Exception {
                return s.marketOpenIds();
            }

            @Override
            public List<com.mrgregles.bsp_core.market.MarketLot> lots(List<String> ids) throws Exception {
                return s.marketLots(ids);
            }

            @Override
            public Done buy(String id, UUID buyer, long tax, long now) throws Exception {
                return s.marketBuy(id, buyer, tax, now);
            }

            @Override
            public Done close(String id) throws Exception {
                return s.marketClose(id);
            }

            @Override
            public void addCollect(UUID player, List<net.minecraft.world.item.ItemStack> items) throws Exception {
                s.marketAddCollect(player, items);
            }

            @Override
            public List<net.minecraft.world.item.ItemStack> takeCollect(UUID player, String attempt) throws Exception {
                return s.marketTakeCollect(player, attempt);
            }

            @Override
            public void taken(String attempt) throws Exception {
                s.marketTaken(attempt);
            }

            @Override
            public void untake(String attempt) throws Exception {
                s.marketUntake(attempt);
            }

            @Override
            public void sweep(long now) throws Exception {
                s.marketSweep(now);
            }

            @Override
            public List<net.minecraft.world.item.ItemStack> peekCollect(UUID player) throws Exception {
                return s.marketPeekCollect(player);
            }
        };
        return new com.mrgregles.bsp_core.market.NetworkMarket(db, r -> worker().execute(r), NetworkStorage::onServer, () -> publish("market", ""),
                com.mrgregles.bsp_core.market.MarketLedger::get, id -> publish("mbox", id.toString()));
    }

    private static com.mrgregles.bsp_core.market.NetworkOrders newOrders(MySqlStore s) {
        com.mrgregles.bsp_core.market.OrderDb db = new com.mrgregles.bsp_core.market.OrderDb() {
            @Override
            public Done place(com.mrgregles.bsp_core.market.BuyOrder order, int maxOrders) throws Exception {
                return s.orderPlace(order, maxOrders);
            }

            @Override
            public List<com.mrgregles.bsp_core.market.BuyOrder> orders() throws Exception {
                return s.orderList();
            }

            @Override
            public Done fill(String id, UUID seller, int count, String attempt, long now) throws Exception {
                return s.orderFill(id, seller, count, attempt, now);
            }

            @Override
            public Done close(String id) throws Exception {
                return s.orderClose(id);
            }

            @Override
            public boolean committed(String attempt) throws Exception {
                return s.marketCommitted(attempt);
            }

            @Override
            public void settleFill(String attempt, UUID seller, List<net.minecraft.world.item.ItemStack> items) throws Exception {
                s.orderSettleFill(attempt, seller, items);
            }
        };
        // a fill puts items in Collect boxes in the database: this server's copy of the box is read again, and the others are told
        java.util.function.Consumer<UUID> boxChanged = id -> {
            var m = market();
            if (m != null) {
                m.refreshBox(id);
            }
            publish("mbox", id.toString());
        };
        return new com.mrgregles.bsp_core.market.NetworkOrders(db, r -> worker().execute(r), NetworkStorage::onServer, () -> publish("orders", ""),
                com.mrgregles.bsp_core.market.OrderLedger::get, boxChanged);
    }

    // ------------------------------------------------------------------ teams

    /** The team's own row (name, colour, leader, pin, message count); members are written one by one, never replaced as a set. */
    public static void teamWrite(com.mrgregles.bsp_core.team.Team team) {
        com.mrgregles.bsp_core.team.Team.Note pin = team.pinned();
        MySqlStore.TeamRow row = new MySqlStore.TeamRow(team.id, team.name, team.colour.getName(), team.leader, team.createdMs, team.messageSeq(),
                pin == null ? "" : pin.text(), pin == null ? "" : pin.by().toString(), pin == null ? "" : pin.byName(), pin == null ? 0 : pin.ms());
        async("write a team", s -> {
            s.teamRowWrite(row);
            publish("team", row.id().toString());
        });
    }

    /** Seats a player in a team: {@code then} gets true when seated, false when refused (full, gone, in another team), null when unreachable. Nothing without the database. */
    public static void teamJoin(UUID teamId, UUID player, com.mrgregles.bsp_core.team.Team.Member m, int max, Consumer<Boolean> then) {
        MySqlStore s = store;
        if (s == null) {
            return;
        }
        com.mrgregles.bsp_core.team.Team.Member copy = m.copy();
        worker().execute(() -> {
            Boolean seated = null;
            try {
                seated = s.teamJoin(teamId, player, copy, max);
                if (seated) {
                    publish("team", teamId.toString());
                }
            } catch (SQLException | RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core storage: could not seat a player in a team: {}", e.toString());
            }
            Boolean r = seated;
            onServer(() -> then.accept(r));
        });
    }

    /** Whether this server has a Redis link, the only way a message reaches another server at once (a team invite). */
    public static boolean redisOn() {
        return redis != null;
    }

    public static void teamMember(UUID teamId, UUID player, com.mrgregles.bsp_core.team.Team.Member m) {
        com.mrgregles.bsp_core.team.Team.Member copy = m.copy(); // read here, on the server thread
        async("write a team member", s -> {
            s.teamMemberWrite(teamId, player, copy);
            publish("team", teamId.toString());
        });
    }

    public static void teamLeft(UUID teamId, UUID player) {
        async("remove a team member", s -> {
            s.teamMemberDelete(player);
            publish("team", teamId.toString());
        });
    }

    public static void teamDelete(UUID teamId) {
        async("remove a team", s -> {
            s.teamDelete(teamId);
            publish("team", "-" + teamId);
            String alliance = s.allianceLeaveTeam(teamId); // its seat in an alliance goes with it, whatever this server's copy knew
            if (alliance != null) {
                publish("alliance", alliance);
            }
        });
    }

    public static void teamMessage(UUID teamId, com.mrgregles.bsp_core.team.Team.Message message, int keep) {
        async("write a team message", s -> {
            s.teamMessageWrite(teamId, message, keep);
            publish("team", teamId.toString());
        });
    }

    /** Hands a team invite message to one other server over Redis; false when Redis is off here, so it cannot reach it. */
    public static boolean teamInvite(String toServer, net.minecraft.nbt.CompoundTag message) {
        if (redis == null) {
            return false;
        }
        publish("team_invite", toServer + " " + message);
        return true;
    }

    public static void teamOnline(UUID player, boolean online) {
        // the team is looked up here, on the server thread: the storage thread never reads the team ledger
        com.mrgregles.bsp_core.team.Team team = server == null ? null : com.mrgregles.bsp_core.team.Teams.teamOf(server, player);
        UUID teamId = team == null ? null : team.id;
        String where = online ? BSPConfig.STORAGE_SERVER_ID.get() : "";
        async("mark a team member online", s -> {
            s.teamOnline(player, where);
            if (teamId != null) {
                publish("team", teamId.toString());
            }
        });
    }

    // ------------------------------------------------------------------ alliances

    /**
     * Seats a team in an alliance: {@code then} gets true when seated, false when refused (full, gone, in another alliance, a wait),
     * null when unreachable. With {@code row} the alliance's row is written first (a new alliance). Nothing without the database.
     */
    public static void allianceJoin(@Nullable com.mrgregles.bsp_core.team.Alliance row, UUID allianceId, UUID team, com.mrgregles.bsp_core.team.Alliance.Seat seat, int max,
                                    Consumer<Boolean> then) {
        MySqlStore s = store;
        if (s == null) {
            return;
        }
        MySqlStore.AllianceRow r = row == null ? null : new MySqlStore.AllianceRow(row.id, row.name, row.createdMs, row.messageSeq());
        com.mrgregles.bsp_core.team.Alliance.Seat copy = seat.copy();
        worker().execute(() -> {
            Boolean seated = null;
            try {
                if (r != null) {
                    s.allianceRowWrite(r);
                }
                seated = s.allianceJoin(allianceId, team, copy, max, System.currentTimeMillis());
                if (seated) {
                    publish("alliance", allianceId.toString());
                }
            } catch (SQLException | RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core storage: could not seat a team in an alliance: {}", e.toString());
            }
            Boolean done = seated;
            onServer(() -> then.accept(done));
        });
    }

    public static void allianceSeat(UUID allianceId, UUID team, com.mrgregles.bsp_core.team.Alliance.Seat seat) {
        int perks = seat.perks;
        boolean share = seat.shareCoords;
        async("write what a team gives its allies", s -> {
            s.allianceSeatWrite(allianceId, team, perks, share);
            publish("alliance", allianceId.toString());
        });
    }

    /** Takes a team out of an alliance; the database ends the alliance when fewer than two teams are left. */
    public static void allianceLeave(UUID allianceId, UUID team) {
        async("take a team out of an alliance", s -> publish("alliance", (s.allianceLeave(allianceId, team) ? "-" : "") + allianceId));
    }

    public static void allianceDelete(UUID allianceId) {
        async("end an alliance", s -> {
            s.allianceDelete(allianceId);
            publish("alliance", "-" + allianceId);
        });
    }

    public static void allianceWaits(List<com.mrgregles.bsp_core.team.AllianceLedger.Wait> waits) {
        if (waits.isEmpty()) {
            return;
        }
        List<com.mrgregles.bsp_core.team.AllianceLedger.Wait> copy = List.copyOf(waits);
        async("record the waits after an alliance broke", s -> s.allianceWaitsWrite(copy));
    }

    public static void allianceFormers(List<com.mrgregles.bsp_core.team.AllianceLedger.Former> formers) {
        if (formers.isEmpty()) {
            return;
        }
        List<com.mrgregles.bsp_core.team.AllianceLedger.Former> copy = List.copyOf(formers);
        async("record the teams that left an alliance", s -> s.allianceFormerWrite(copy));
    }

    public static void allianceFormerSpend(UUID team) {
        async("use up a team's left-alliance records", s -> s.allianceFormerSpend(team));
    }

    public static void allianceMessage(UUID allianceId, com.mrgregles.bsp_core.team.Alliance.Message m, int keep) {
        async("write an alliance message", s -> {
            s.allianceMessageWrite(allianceId, m, keep);
            publish("alliance", allianceId.toString());
        });
    }

    public static void allianceRead(UUID allianceId, UUID player, int seq) {
        async("mark alliance messages read", s -> s.allianceReadWrite(allianceId, player, seq));
    }

    /** Reads one alliance (or every alliance) and the waits from the database and puts them in place of the local copy, on the server thread. */
    public static void allianceReload(@Nullable UUID id) {
        allianceReload(id, false);
    }

    /**
     * As {@link #allianceReload(UUID)}; {@code own} for the read this server queues right after its own write to that alliance, so
     * it shows the write (the storage thread runs one thing at a time, in order).
     */
    public static void allianceReload(@Nullable UUID id, boolean own) {
        MySqlStore s = store;
        MinecraftServer srv = server;
        if (s == null || srv == null) {
            return;
        }
        worker().execute(() -> {
            List<com.mrgregles.bsp_core.team.Alliance> read;
            List<com.mrgregles.bsp_core.team.AllianceLedger.Wait> waits;
            List<com.mrgregles.bsp_core.team.AllianceLedger.Former> formers;
            try {
                read = s.allianceRead(id);
                waits = s.allianceWaitsRead(System.currentTimeMillis());
                formers = s.allianceFormerRead(System.currentTimeMillis());
            } catch (SQLException | RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core storage: could not read alliances: {}", e.toString());
                if (own) {
                    onServer(() -> com.mrgregles.bsp_core.team.AllianceSync.ownReadFailed(id));
                }
                return;
            }
            boolean prune = id == null && migratedHere; // before /bsp storage migrate, alliances only this server has are kept
            onServer(() -> {
                com.mrgregles.bsp_core.team.AllianceSync.formersRead(srv, formers);
                com.mrgregles.bsp_core.team.AllianceSync.apply(srv, read, id, waits, own, prune);
            });
        });
    }

    /** Hands an alliance invite message to one other server over Redis; false when Redis is off here. */
    public static boolean allianceInvite(String toServer, net.minecraft.nbt.CompoundTag message) {
        if (redis == null) {
            return false;
        }
        publish("alliance_invite", toServer + " " + message);
        return true;
    }

    /** Asks every other server to show the break card to the players it names. */
    public static void allianceBroken(net.minecraft.nbt.CompoundTag card) {
        publish("alliance_broken", card.toString());
    }

    // ------------------------------------------------------------------ kits, one record for the network

    private static volatile List<String> kitServers = List.of();

    /** Server ids the network has seen (read with the kits at start); empty without network storage. */
    public static List<String> knownServers() {
        return kitServers;
    }

    /** Kits whose last write from here failed (the database unreachable): the stamp it carried, and the stamp the database still holds. */
    private static final Map<String, long[]> KIT_UNWRITTEN = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * The stamp the database should hold for a change based on {@code base}: {@code base}, unless the write that made {@code base}
     * failed, when it is the stamp that write was based on (so a database hiccup never makes the next change look lost). Storage
     * thread; public for GameTests.
     */
    public static long kitBase(String id, long base) {
        long[] miss = KIT_UNWRITTEN.get(id);
        return miss != null && miss[0] == base ? miss[1] : base;
    }

    /** A write of kit {@code id} carrying {@code stamp} failed; the database still holds {@code held}. Storage thread; public for GameTests. */
    public static void kitWriteFailed(String id, long stamp, long held) {
        KIT_UNWRITTEN.put(id, new long[] {stamp, held});
    }

    /** A write or delete of kit {@code id} reached the database (landed or lost). Storage thread; public for GameTests. */
    public static void kitWriteDone(String id) {
        KIT_UNWRITTEN.remove(id);
    }

    /**
     * Writes a kit saved here, only over the record this server last had ({@code base}, its stamp then; -1 for none). When another
     * server's change got to the database first, nothing is written and {@link com.mrgregles.bsp_core.kit.KitSync#lost} takes the
     * network's copy. Before {@code /bsp storage migrate} the write is unconditional (the database may not have this server's kits yet).
     */
    public static void kitWrite(com.mrgregles.bsp_core.kit.Kit kit, long base) {
        long stamp = kit.edited;
        async("write a kit", s -> {
            boolean landed = true;
            if (migratedHere) {
                long held = kitBase(kit.id, base);
                try {
                    landed = s.kitWriteIf(kit, held);
                } catch (SQLException | RuntimeException e) {
                    kitWriteFailed(kit.id, stamp, held);
                    throw e;
                }
                kitWriteDone(kit.id);
            } else {
                s.kitWrite(kit);
            }
            if (landed) {
                publish("kit", kit.id);
            } else {
                onServer(() -> com.mrgregles.bsp_core.kit.KitSync.lost(kit.id, false));
            }
        });
    }

    /** Deletes a kit deleted here, only while the database's record still carries {@code base}; as {@link #kitWrite} otherwise. */
    public static void kitDelete(String id, long base) {
        async("remove a kit", s -> {
            boolean landed = true;
            if (migratedHere) {
                landed = s.kitDeleteIf(id, kitBase(id, base));
                kitWriteDone(id);
            } else {
                s.kitDelete(id);
            }
            if (landed) {
                publish("kit", "-" + id);
            } else {
                onServer(() -> com.mrgregles.bsp_core.kit.KitSync.lost(id, true));
            }
        });
    }

    public static void kitTaken(String id, String by, long ms) {
        async("count a kit taken", s -> {
            s.kitTaken(id, by, ms);
            publish("kit", id);
        });
    }

    public static void kitRedeem(UUID player, com.mrgregles.bsp_core.kit.KitLedger.Redeem row) {
        async("write a kit record", s -> {
            s.kitRedeemWrite(player, row);
            publish("kit", "r:" + player);
        });
    }

    public static void kitRedeemReset(UUID player, @Nullable String kit) {
        async("forget kit records", s -> {
            s.kitRedeemReset(player, kit);
            publish("kit", "r:" + player);
        });
    }

    /** A first-join claim; {@code then} gets true on the server thread when this server's row landed first. Answers true at once without network storage. */
    public static void kitRedeemClaim(UUID player, com.mrgregles.bsp_core.kit.KitLedger.Redeem row, Consumer<Boolean> then) {
        MySqlStore s = store;
        if (s == null) {
            then.accept(true);
            return;
        }
        worker().execute(() -> {
            boolean won;
            try {
                won = s.kitRedeemClaim(player, row);
                if (won) {
                    publish("kit", "r:" + player);
                }
            } catch (SQLException | RuntimeException e) {
                // not recorded: the grant made here is taken back, so the kit stays unclaimed for the next login rather than owed twice
                BSPCore.LOGGER.error("BSP-Core storage: could not claim a first-join kit: {}", e.toString());
                onServer(() -> then.accept(false));
                return;
            }
            onServer(() -> then.accept(won));
        });
    }

    /**
     * For staff tools: reads the player's kit records from the database into the local copy, then calls {@code then} on the server
     * thread with true. Without network storage, or when the read fails (logged), it calls back with false at once or after the
     * failure and the local copy stands. Owed kits are not delivered from here.
     */
    public static void kitRedeemsFresh(UUID player, Consumer<Boolean> then) {
        MySqlStore s = store;
        MinecraftServer srv = server;
        if (s == null || srv == null) {
            then.accept(false);
            return;
        }
        worker().execute(() -> {
            List<com.mrgregles.bsp_core.kit.KitLedger.Redeem> rows;
            try {
                rows = s.kitRedeemsRead(player);
            } catch (SQLException | RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core storage: could not read kit records: {}", e.toString());
                onServer(() -> then.accept(false));
                return;
            }
            onServer(() -> {
                com.mrgregles.bsp_core.kit.KitSync.applyRows(srv, player, rows, false);
                then.accept(true);
            });
        });
    }

    /** Reads a player's kit rows and puts them in place of the local ones, on the server thread; {@code then} runs after, and at once without network storage. */
    public static void kitRedeemsReload(UUID player, @Nullable Runnable then) {
        MySqlStore s = store;
        MinecraftServer srv = server;
        if (s == null || srv == null) {
            if (then != null) {
                then.run();
            }
            return;
        }
        worker().execute(() -> {
            List<com.mrgregles.bsp_core.kit.KitLedger.Redeem> rows;
            try {
                rows = s.kitRedeemsRead(player);
            } catch (SQLException | RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core storage: could not read kit records: {}", e.toString());
                return;
            }
            onServer(() -> {
                com.mrgregles.bsp_core.kit.KitSync.applyRows(srv, player, rows, then == null);
                if (then != null) {
                    then.run();
                }
            });
        });
    }

    /** Reads one kit (or every kit) and the server list from the database and puts them in place of the local copy, on the server thread. */
    public static void kitReload(@Nullable String id) {
        kitReload(id, true);
    }

    /** As {@link #kitReload(String)}; {@code prune} false never drops kits the read did not have (the periodic catch-up). */
    public static void kitReload(@Nullable String id, boolean pruneFull) {
        MySqlStore s = store;
        MinecraftServer srv = server;
        if (s == null || srv == null) {
            return;
        }
        long asked = com.mrgregles.bsp_core.kit.KitSync.mark(); // a kit saved or deleted here after this keeps what this server did
        worker().execute(() -> {
            List<com.mrgregles.bsp_core.kit.Kit> kits;
            try {
                kits = s.kitRead(id);
                if (id == null) {
                    kitServers = List.copyOf(s.serverIds());
                }
            } catch (SQLException | RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core storage: could not read kits: {}", e.toString());
                return;
            }
            boolean prune = pruneFull && migratedHere; // before /bsp storage migrate, kits only this server has are kept for it to copy up
            onServer(() -> {
                com.mrgregles.bsp_core.kit.KitSync.apply(srv, kits, id, prune, asked);
                if (id == null) {
                    kitsRead = true;
                }
            });
        });
    }

    // ------------------------------------------------------------------ new-player protection from totem radiation

    private static final String PROTECTION_KEY = "radiation_protection";

    /** Writes the protection settings (SNBT) to the shared state and tells the other servers; {@code done} hears whether it was stored (server thread). */
    public static void protectionSettingsWrite(String snbt, java.util.function.Consumer<Boolean> done) {
        MySqlStore s = store;
        if (s == null) {
            done.accept(false);
            return;
        }
        worker().execute(() -> {
            boolean ok;
            try {
                s.putState(Map.of(PROTECTION_KEY, snbt), false);
                publish("protection", "");
                ok = true;
            } catch (SQLException | RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core storage: could not write the new-player protection settings: {}", e.toString());
                ok = false;
            }
            boolean stored = ok;
            onServer(() -> done.accept(stored));
        });
    }

    /** Reads the network's protection settings into this server's; with {@code upload}, a network without any takes these first. */
    public static void protectionSettingsReload(@Nullable String upload) {
        MySqlStore s = store;
        MinecraftServer srv = server;
        if (s == null || srv == null) {
            return;
        }
        long started = System.currentTimeMillis();
        worker().execute(() -> {
            String v;
            try {
                if (upload != null) {
                    s.putState(Map.of(PROTECTION_KEY, upload), true);
                }
                v = s.readStateKey(PROTECTION_KEY);
            } catch (SQLException | RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core storage: could not read the new-player protection settings: {}", e.toString());
                return;
            }
            if (v != null && !v.isEmpty()) {
                onServer(() -> {
                    if (started >= com.mrgregles.bsp_core.totem.NewPlayerProtection.lastLocalSaveMs) { // a read begun before a save here is older than it
                        com.mrgregles.bsp_core.totem.NewPlayerProtection.get(srv).applySnbt(v);
                    }
                });
            }
        });
    }

    // ------------------------------------------------------------------ Base Teleporter settings (RL-14b)

    private static final String RELOCATION_KEY = "relocation_settings";

    /** Stores the Base Teleporter settings for the network and tells the other servers; {@code done} hears whether it landed (server thread). */
    public static void relocationSettingsWrite(String snbt, java.util.function.Consumer<Boolean> done) {
        MySqlStore s = store;
        if (s == null) {
            done.accept(false);
            return;
        }
        worker().execute(() -> {
            boolean ok;
            try {
                s.putState(Map.of(RELOCATION_KEY, snbt), false);
                publish("relocation", "");
                ok = true;
            } catch (SQLException | RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core storage: could not write the Base Teleporter settings: {}", e.toString());
                ok = false;
            }
            boolean stored = ok;
            onServer(() -> done.accept(stored));
        });
    }

    /** Reads the network's Base Teleporter settings into this server's; with {@code upload}, a network without any takes these first. */
    public static void relocationSettingsReload(@Nullable String upload) {
        MySqlStore s = store;
        MinecraftServer srv = server;
        if (s == null || srv == null) {
            return;
        }
        long started = System.currentTimeMillis();
        worker().execute(() -> {
            String v;
            try {
                if (upload != null) {
                    s.putState(Map.of(RELOCATION_KEY, upload), true);
                }
                v = s.readStateKey(RELOCATION_KEY);
            } catch (SQLException | RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core storage: could not read the Base Teleporter settings: {}", e.toString());
                return;
            }
            if (v != null && !v.isEmpty()) {
                onServer(() -> {
                    if (started >= com.mrgregles.bsp_core.relocation.RelocationSettings.lastLocalSaveMs) {
                        com.mrgregles.bsp_core.relocation.RelocationSettings.applySnbt(v);
                    }
                });
            }
        });
    }

    // ------------------------------------------------------------------ player resets (/bsp player reset)

    /**
     * Deletes every database row that is the player's own ({@code MySqlStore.playerForget}), then tells the other servers their bank
     * copy changed. {@code then} hears whether it landed (server thread); true at once without network storage.
     */
    public static void playerForget(UUID player, Consumer<Boolean> then) {
        MySqlStore s = store;
        if (s == null) {
            then.accept(true);
            return;
        }
        worker().execute(() -> {
            boolean ok;
            try {
                int n = s.playerForget(player);
                BSPCore.LOGGER.info("BSP-Core storage: player reset of {}: {} database rows deleted", player, n);
                publish("bank", player.toString());
                publish("kit", "r:" + player);
                ok = true;
            } catch (SQLException | RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core storage: could not delete the database rows of a player being reset: {}", e.toString());
                ok = false;
            }
            boolean done = ok;
            onServer(() -> then.accept(done));
        });
    }

    /** Records a reset in the shared table and tells every server over Redis; {@code then} hears whether it landed (server thread). */
    public static void playerResetWrite(com.mrgregles.bsp_core.admin.PlayerResetRow row, Consumer<Boolean> then) {
        MySqlStore s = store;
        if (s == null) {
            then.accept(true);
            return;
        }
        worker().execute(() -> {
            boolean ok;
            try {
                s.playerResetWrite(row);
                publish("player_reset", row.id() + "|" + row.resetMs() + "|" + row.by().replace('|', ' ') + "|" + row.name());
                ok = true;
            } catch (SQLException | RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core storage: could not record a player reset: {}", e.toString());
                ok = false;
            }
            boolean done = ok;
            onServer(() -> then.accept(done));
        });
    }

    /** Reads one player's latest reset and hands it to {@code PlayerReset} on the server thread (a login; a missed notice is applied then). */
    public static void playerResetRead(UUID player) {
        MySqlStore s = store;
        MinecraftServer srv = server;
        if (s == null || srv == null) {
            return;
        }
        worker().execute(() -> {
            com.mrgregles.bsp_core.admin.PlayerResetRow row;
            try {
                row = s.playerResetRead(player);
            } catch (SQLException | RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core storage: could not read a player's reset: {}", e.toString());
                return;
            }
            if (row != null) {
                onServer(() -> com.mrgregles.bsp_core.admin.PlayerReset.fromNetwork(srv, row));
            }
        });
    }

    /** Deletes a player's new-player protection rows only: run by every server a reset reaches, after its own minute's read could have raised them again. */
    public static void protectionForget(UUID player) {
        async("forget a reset player's protection record", s -> s.protectionForget(player));
    }

    /** Reads every reset on record and hands any this server has not applied to {@code PlayerReset} (at a connect and every few minutes). */
    public static void playerResetsReload() {
        MySqlStore s = store;
        MinecraftServer srv = server;
        if (s == null || srv == null) {
            return;
        }
        worker().execute(() -> {
            List<com.mrgregles.bsp_core.admin.PlayerResetRow> rows;
            try {
                rows = s.playerResetsRead();
            } catch (SQLException | RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core storage: could not read the player resets: {}", e.toString());
                return;
            }
            onServer(() -> rows.forEach(r -> com.mrgregles.bsp_core.admin.PlayerReset.fromNetwork(srv, r)));
        });
    }

    /** Raises what was seen of a player in the shared table and tells the other servers at once. */
    public static void protectionRaise(UUID id, int season, int rung, long minutes) {
        async("record a player's rank and playtime", s -> {
            s.protectionRaise(id, season, rung, minutes);
            publish("protection_seen", id + ":" + season + ":" + rung + ":" + minutes);
        });
    }

    /** Reads everything seen on the network into this server's record (values only go up). */
    public static void protectionSeenReload() {
        MySqlStore s = store;
        MinecraftServer srv = server;
        if (s == null || srv == null) {
            return;
        }
        worker().execute(() -> {
            Map<UUID, long[]> all;
            try {
                all = s.protectionRead();
            } catch (SQLException | RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core storage: could not read the new-player protection record: {}", e.toString());
                return;
            }
            onServer(() -> {
                var p = com.mrgregles.bsp_core.totem.NewPlayerProtection.get(srv);
                int season = com.mrgregles.bsp_core.totem.NewPlayerProtection.currentSeason(srv);
                p.ensureSeason(season);
                all.forEach((id, v) -> {
                    if (v[0] == season) { // a row from another season (a server not yet told of a new one) is not this season's
                        p.raise(id, (int) v[1], v[2]);
                    }
                });
            });
        });
    }

    // ------------------------------------------------------------------ raid kits (RG-C18)

    private static final String RAID_LISTS_KEY = "raid_gear";

    /** Writes the raid kit and pack lists (SNBT) to the shared state and tells the other servers to read them. */
    public static void raidListsWrite(String snbt) {
        async("write the raid kit lists", s -> {
            s.putState(Map.of(RAID_LISTS_KEY, snbt), false);
            publish("raid", "lists");
        });
    }

    /** Reads the network's raid kit lists into this server's, on the server thread; {@code upload} is given to a network that has none yet. */
    public static void raidListsReload(@Nullable String upload) {
        MySqlStore s = store;
        MinecraftServer srv = server;
        if (s == null || srv == null) {
            return;
        }
        worker().execute(() -> {
            String v;
            try {
                if (upload != null) {
                    s.putState(Map.of(RAID_LISTS_KEY, upload), true);
                }
                v = s.readStateKey(RAID_LISTS_KEY);
            } catch (SQLException | RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core storage: could not read the raid kit lists: {}", e.toString());
                return;
            }
            if (v != null && !v.isEmpty()) {
                onServer(() -> com.mrgregles.bsp_core.raid.RaidKits.applyNetworkLists(srv, v));
            }
        });
    }

    /** Reads a player's waiting raid gear into this server's copy (the server thread); {@code asked} is {@code RaidKits.mark()} now. */
    public static void raidGearRead(MinecraftServer srv, UUID player, long asked) {
        MySqlStore s = store;
        if (s == null) {
            return;
        }
        worker().execute(() -> {
            String gear;
            try {
                gear = s.raidGearRead(player);
            } catch (SQLException | RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core storage: could not read raid gear: {}", e.toString());
                return; // not known here: nothing is bought, taken or shown for them until a read lands
            }
            onServer(() -> com.mrgregles.bsp_core.raid.RaidKits.applyNetworkGear(srv, player, gear, asked));
        });
    }

    /**
     * Reads a player's waiting raid gear row and hands it to {@code then} on the server thread: the SNBT, "" for no row, or null when
     * the read failed (or without network storage).
     */
    public static void raidGearFetch(UUID player, Consumer<String> then) {
        MySqlStore s = store;
        if (s == null) {
            then.accept(null);
            return;
        }
        worker().execute(() -> {
            String gear;
            try {
                gear = s.raidGearRead(player);
            } catch (SQLException | RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core storage: could not read raid gear: {}", e.toString());
                onServer(() -> then.accept(null));
                return;
            }
            String got = gear == null ? "" : gear;
            onServer(() -> then.accept(got));
        });
    }

    /** Writes a player's waiting raid gear ({@code gear} null deletes the row), then tells the other servers. */
    public static void raidGearWrite(UUID player, @Nullable String gear, String kit, String pack) {
        long ms = System.currentTimeMillis();
        async("write raid gear", s -> {
            s.raidGearWrite(player, gear, kit, pack, ms);
            publish("raid", "w:" + player);
        });
    }

    /** Players waiting with each raid kit and pack, network-wide; {@code then} gets null without network storage or on a failed read. */
    public static void raidWaitingCounts(Consumer<Map<String, Integer>> then) {
        MySqlStore s = store;
        if (s == null) {
            then.accept(null);
            return;
        }
        worker().execute(() -> {
            Map<String, Integer> counts;
            try {
                counts = s.raidWaitingCounts();
            } catch (SQLException | RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core storage: could not count waiting raid gear: {}", e.toString());
                counts = null;
            }
            Map<String, Integer> got = counts;
            onServer(() -> then.accept(got));
        });
    }

    // ------------------------------------------------------------------ the vault prize table, one record for the network

    private static final String VAULT_PRIZES_KEY = "vault_prizes";

    /** Writes the whole vault prize table (SNBT) to the shared state and tells the other servers to read it. */
    public static void vaultPrizesWrite(String snbt) {
        async("write the vault prize table", s -> {
            s.putState(Map.of(VAULT_PRIZES_KEY, snbt), false);
            publish("vault_prizes", "");
        });
    }

    /**
     * Reads the network's vault prize table and puts it in place of this server's, on the server thread. With {@code upload},
     * a network that has no table yet is given that one first (another server may get there first; its table wins then).
     */
    public static void vaultPrizesReload(@Nullable String upload) {
        MySqlStore s = store;
        MinecraftServer srv = server;
        if (s == null || srv == null) {
            return;
        }
        worker().execute(() -> {
            String v;
            try {
                if (upload != null) {
                    s.putState(Map.of(VAULT_PRIZES_KEY, upload), true);
                }
                v = s.readStateKey(VAULT_PRIZES_KEY);
            } catch (SQLException | RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core storage: could not read the vault prize table: {}", e.toString());
                return;
            }
            if (v != null && !v.isEmpty()) {
                onServer(() -> com.mrgregles.bsp_core.vault.VaultPrizes.get(srv).applySnbt(v));
            }
        });
    }

    /** Reads one team (or every team) from the database and puts it in place of the local copy, on the server thread. */
    public static void teamReload(@Nullable UUID id) {
        MySqlStore s = store;
        MinecraftServer srv = server;
        if (s == null || srv == null) {
            return;
        }
        worker().execute(() -> {
            List<com.mrgregles.bsp_core.team.Team> teams;
            try {
                teams = s.teamRead(id);
            } catch (SQLException | RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core storage: could not read teams: {}", e.toString());
                return;
            }
            onServer(() -> com.mrgregles.bsp_core.team.TeamSync.apply(srv, teams, id));
        });
    }

    public static void bankResetRemote() {
        async("reset Shopping Network and market access", MySqlStore::bankResetRemote);
    }

    public static void bankFind(String name, Consumer<Map.Entry<UUID, String>> then) {
        MySqlStore s = store;
        if (s == null) {
            then.accept(null);
            return;
        }
        worker().execute(() -> {
            Map.Entry<UUID, String> hit = null;
            try {
                hit = s.bankFind(name);
            } catch (SQLException | RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core storage: could not look up a player: {}", e.toString());
            }
            Map.Entry<UUID, String> h = hit;
            onServer(() -> then.accept(h));
        });
    }

    private static Map<UUID, Set<GlobalPos>> copy(Map<UUID, Set<GlobalPos>> in) {
        Map<UUID, Set<GlobalPos>> out = new HashMap<>();
        in.forEach((k, v) -> out.put(k, new HashSet<>(v)));
        return out;
    }

    /** One-line state for /bsp storage status. */
    public static String status() {
        if (singlePlayer()) {
            return "Network storage: off. " + SINGLE_PLAYER;
        }
        MySqlStore s = store;
        if (s != null) {
            RedisLink r = redis;
            return "Network storage: MySQL, " + s.describe() + (r != null ? ". Redis: " + r.describe() : BSPConfig.REDIS_ENABLED.get() ? ". Redis: enabled but not started." : ". Redis: off (polling).");
        }
        return "mysql".equalsIgnoreCase(BSPConfig.STORAGE_MODE.get())
                ? "Network storage: storage.mode is \"mysql\" but the database is not connected. See the server log."
                : "Network storage: off. Records are kept in this world only (storage.mode = \"local\").";
    }

    // ------------------------------------------------------------------ season reset (/bsp season reset)

    /** True when Redis is configured here but not listening: a season reset is refused then (the other servers would hear of it late). */
    public static boolean redisDown() {
        RedisLink r = redis;
        return enabled() && r != null && !r.listening();
    }

    /** Copies the shared tables a season reset changes ({@code MySqlStore.seasonBackup}); {@code then} hears how many, -1 on a failure (server thread). */
    public static void seasonBackup(int season, Consumer<Integer> then) {
        MySqlStore s = store;
        if (s == null) {
            then.accept(0);
            return;
        }
        worker().execute(() -> {
            int n;
            try {
                n = s.seasonBackup(season);
                BSPCore.LOGGER.info("BSP-Core storage: season reset backups for season {}: {} table(s) copied (backup_s{}_*)", season, n, season);
            } catch (SQLException | RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core storage: could not back up the tables before a season reset: {}", e.toString());
                n = -1;
            }
            int done = n;
            onServer(() -> then.accept(done));
        });
    }

    /** The network's counts for the season reset's preview ({@code MySqlStore.seasonCounts}); null when unreachable (server thread). */
    public static void seasonCounts(Consumer<int[]> then) {
        MySqlStore s = store;
        if (s == null) {
            then.accept(null);
            return;
        }
        worker().execute(() -> {
            int[] out;
            try {
                out = s.seasonCounts();
            } catch (SQLException | RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core storage: could not count for a season reset's preview: {}", e.toString());
                out = null;
            }
            int[] done = out;
            onServer(() -> then.accept(done));
        });
    }

    /**
     * The shared part of a season reset ({@code MySqlStore.seasonClear}), only while the database is still at {@code expectSeason} and
     * {@code expectReset}, with {@code newState} (the new season, reset number, coin epoch and start) written in the same transaction;
     * then the other servers are told to read the market, orders and bounties again. {@code then} hears null when it landed, else why
     * not (server thread); null at once without network storage.
     */
    public static void seasonClear(long startingPieces, java.util.Collection<UUID> keep, int expectSeason, int expectReset, Map<String, String> newState,
                                   Consumer<String> then) {
        MySqlStore s = store;
        if (s == null) {
            then.accept(null);
            return;
        }
        List<UUID> kept = List.copyOf(keep);
        Map<String, String> state = Map.copyOf(newState);
        worker().execute(() -> {
            String failure;
            try {
                int n = s.seasonClear(startingPieces, kept, expectSeason, expectReset, state);
                BSPCore.LOGGER.info("BSP-Core storage: season reset: {} shared rows changed", n);
                publish("market", "");
                publish("orders", "");
                publish("bounty", "");
                failure = null;
            } catch (MySqlStore.SeasonMoved e) {
                BSPCore.LOGGER.warn("BSP-Core storage: season reset refused: {}", e.getMessage());
                failure = e.getMessage() + ": the season was ended on another server; this server reads it within seconds";
            } catch (SQLException | RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core storage: could not clear the shared records for a season reset: {}", e.toString());
                failure = "";
            }
            String done = failure;
            onServer(() -> then.accept(done));
        });
    }

    /** The database's season number and reset number ({@code -1} for one not written yet); null when unreachable (server thread). */
    public static void seasonState(Consumer<int[]> then) {
        MySqlStore s = store;
        if (s == null) {
            then.accept(null);
            return;
        }
        worker().execute(() -> {
            int[] out;
            try {
                out = s.seasonState();
            } catch (SQLException | RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core storage: could not read the season state: {}", e.toString());
                out = null;
            }
            int[] done = out;
            onServer(() -> then.accept(done));
        });
    }

    /**
     * Tells every server (and the proxy) a season reset was made, so each applies it at once, not at the next sync. Payload
     * {@code <reset number>|<new season number>}; a reader of the first part alone must stop at the {@code |}.
     */
    public static void seasonResetPublish(int resetEpoch, int season) {
        publish("season_reset", seasonResetPayload(resetEpoch, season));
    }

    /** The {@code season_reset} notice's payload: {@code <reset number>|<new season number>}. */
    public static String seasonResetPayload(int resetEpoch, int season) {
        return resetEpoch + "|" + season;
    }

    /** Puts prize stacks in a winner's compartment; {@code then} hears whether they landed (server thread). */
    public static void prizeAdd(UUID player, List<String> items, int season, int place, Consumer<Boolean> then) {
        MySqlStore s = store;
        if (s == null) {
            then.accept(false);
            return;
        }
        worker().execute(() -> {
            boolean ok;
            try {
                s.prizeAdd(player, items, season, place);
                ok = true;
            } catch (SQLException | RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core storage: could not put season prizes in the compartment of {}: {}", player, e.toString());
                ok = false;
            }
            boolean done = ok;
            onServer(() -> then.accept(done));
        });
    }

    /** A winner's prize rows (id, SNBT, season, place); null when unreachable (server thread). */
    public static void prizesRead(UUID player, Consumer<List<Object[]>> then) {
        MySqlStore s = store;
        if (s == null) {
            then.accept(null);
            return;
        }
        worker().execute(() -> {
            List<Object[]> rows;
            try {
                rows = s.prizesRead(player);
            } catch (SQLException | RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core storage: could not read the prize compartment of {}: {}", player, e.toString());
                rows = null;
            }
            List<Object[]> done = rows;
            onServer(() -> then.accept(done));
        });
    }

    /** Writes what a winner took out of the compartment (row id to what is left, "" for nothing). */
    public static void prizesTaken(UUID player, Map<Long, String> left) {
        Map<Long, String> copy = new java.util.HashMap<>(left);
        async("write what was taken from a prize compartment", s -> s.prizesTaken(player, copy));
    }
}
