package com.mrgregles.bsp_core;

import net.minecraftforge.common.ForgeConfigSpec;

import java.util.List;

/**
 * Server-side configuration, written to {@code <world>/serverconfig/bsp_core-server.toml}.
 * Values are read through the {@link ForgeConfigSpec} accessors so they always reflect the loaded
 * config for the current server.
 */
public final class BSPConfig {
    private static final ForgeConfigSpec.Builder BUILDER = new ForgeConfigSpec.Builder();

    // ------------------------------------------------------------------ first_join

    /**
     * Whether this server hands out a Shatter Totem on a player's first ever join. The BSP server
     * network only enables this on the Spawn Hub; every other backend server must leave it false.
     */
    public static final ForgeConfigSpec.BooleanValue GRANT_TOTEM_ON_FIRST_JOIN;

    // ------------------------------------------------------------------ upgrades

    /** Totem tiers: coins (of the tier being left) and XP levels to raise the totem from tier I, II, III, IV. */
    public static final ForgeConfigSpec.ConfigValue<List<? extends Integer>> TIER_GATE_COINS, TIER_GATE_XP;
    /** Cost of the first and second level bought within a tier, per branch. XP is multiplied by the tier number. */
    public static final ForgeConfigSpec.ConfigValue<List<? extends Integer>> CARRIED_LEVEL_COINS, CARRIED_LEVEL_XP, BASE_LEVEL_COINS, BASE_LEVEL_XP,
            RAID_LEVEL_COINS, RAID_LEVEL_XP;
    /** Level the previous upgrade on a path must reach before the next one opens. */
    public static final ForgeConfigSpec.IntValue UNLOCK_LEVEL;
    /** Effect per level (one entry per level; a short list repeats its last value). */
    public static final ForgeConfigSpec.DoubleValue DAMAGE_PER_LEVEL, RESISTANCE_PER_LEVEL, MINING_SPEED_PER_LEVEL;
    public static final ForgeConfigSpec.ConfigValue<List<? extends Integer>> FORTIFY_RADIUS, HEALING_RADIUS, VITALITY_HEALTH, WARD_RADIUS, ALARM_RADIUS,
            SANCTUARY_RADIUS, DEADLOCK_SECONDS, LOCKPICK_SECONDS, SHROUD_SECONDS;
    public static final ForgeConfigSpec.ConfigValue<List<? extends Double>> FORTIFY_BREAK_SPEED, FORTIFY_EXPLOSION_PROTECTION, HEALING_PER_SECOND,
            SWIFTNESS_BONUS, FEATHERFALL_REDUCTION, OVERCLOCK_BONUS;
    /** Guarantees that a totem can always be reached and stolen. */
    public static final ForgeConfigSpec.DoubleValue MIN_INTRUDER_MINING_SPEED;
    public static final ForgeConfigSpec.IntValue MIN_STEAL_SECONDS, MAX_STEAL_SECONDS;

    // ------------------------------------------------------------------ restrictions

    /** Dimensions in which a Shatter Totem may be placed, dropped or auto-placed. */
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> ALLOWED_DIMENSIONS, ACTIVE_DIMENSIONS;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> NO_TOTEM_SERVERS;
    /** Plasma Tank Mob Chamber: which drop tags plasma with which mob power, and how much ({@link com.mrgregles.bsp_core.chamber.MobPowers}). */
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> CHAMBER_DROP_POWERS;
    public static final ForgeConfigSpec.IntValue CHAMBER_MB_PER_WORTH;
    /** Mob Chamber spawning ({@link com.mrgregles.bsp_core.chamber.ChamberSpawner}). */
    public static final ForgeConfigSpec.IntValue CHAMBER_TIMER_SECONDS, CHAMBER_TIMER_STEP, CHAMBER_TIMER_MIN, CHAMBER_FLOOR_PER_MOB, CHAMBER_CAP, CHAMBER_SERVER_CAP;
    public static final ForgeConfigSpec.DoubleValue CHAMBER_START_FRACTION, CHAMBER_BURN;
    public static final ForgeConfigSpec.IntValue CHAMBER_FEED_PER_SECOND;
    /** Mob powers at a Projector ({@link com.mrgregles.bsp_core.chamber.MobPowerEffects}): one entry per level, I to III. */
    public static final ForgeConfigSpec.ConfigValue<List<? extends Integer>> MOB_POWER_REACH, MOB_MEND_PER_SECOND;
    public static final ForgeConfigSpec.ConfigValue<List<? extends Double>> MOB_GROWTH_BOOST;
    public static final ForgeConfigSpec.IntValue MOB_KEEP_MINUTES;

    /** Seconds a dropped totem lies on the ground before it places itself as a block. */
    public static final ForgeConfigSpec.IntValue GROUND_SECONDS_BEFORE_PLACE;

    // ------------------------------------------------------------------ steal

    public static final ForgeConfigSpec.IntValue STEAL_SECONDS;
    public static final ForgeConfigSpec.IntValue STEAL_RADIUS;
    public static final ForgeConfigSpec.IntValue STEAL_GRACE_SECONDS;
    public static final ForgeConfigSpec.IntValue UNCLAIMED_STEAL_SECONDS;
    public static final ForgeConfigSpec.IntValue STEAL_INVINCIBILITY_SECONDS;
    public static final ForgeConfigSpec.IntValue STEAL_WARNING_SECONDS;

    // ------------------------------------------------------------------ coins + factory

    /** Value of each coin tier (Copper, Gold, Diamond, Netherite, Illyrium) in copper-coin units. */
    public static final ForgeConfigSpec.ConfigValue<List<? extends Integer>> COIN_VALUES;
    /** Real-time hours to press one coin of each tier with no upgrades. */
    public static final ForgeConfigSpec.ConfigValue<List<? extends Number>> FACTORY_PRESS_HOURS;
    public static final ForgeConfigSpec.ConfigValue<List<? extends Integer>> FACTORY_ENERGY_PER_COIN;
    public static final ForgeConfigSpec.IntValue FACTORY_ENERGY_CAPACITY;
    public static final ForgeConfigSpec.IntValue FACTORY_MAX_RECEIVE;
    /** Fraction of press time removed by each Speed Gear (Mk I, II, III); fitted gears add together. */
    public static final ForgeConfigSpec.ConfigValue<List<? extends Number>> FACTORY_MOTIVATOR_REDUCTIONS;
    public static final ForgeConfigSpec.DoubleValue FACTORY_MAX_REDUCTION;
    public static final ForgeConfigSpec.IntValue FACTORY_MAX_PER_PLAYER;
    public static final ForgeConfigSpec.ConfigValue<List<? extends Integer>> FACTORY_MAX_PER_TEAM_SIZE;

    // ------------------------------------------------------------------ machines

    public static final ForgeConfigSpec.IntValue TCRUC_NUGGETS, TCRUC_SLAG, TCRUC_TICKS, FORGE_TICKS;
    /** Lava tanks of the Tetrium Crucible and the Combination Forge: mB per job and tank size. */
    public static final ForgeConfigSpec.IntValue TCRUC_LAVA_PER_ORE, TCRUC_LAVA_TANK, FORGE_LAVA_PER_JOB, FORGE_LAVA_TANK;
    /** Ticks a lava bucket burns in the fuel slot of the Tetrium Crucible and of the Combination Forge (other fuels burn as in a furnace). */
    public static final ForgeConfigSpec.IntValue TCRUC_BUCKET_TICKS, FORGE_BUCKET_TICKS;
    /** Set once the old tank lava rates (100 and 200 mB) have been moved to the new defaults (see {@link #moveOldLavaRates()}). */
    public static final ForgeConfigSpec.BooleanValue LAVA_RATES_MOVED;
    /** Extra Tetrium Nuggets per ore for each Crucible Yield Upgrade fitted. */
    public static final ForgeConfigSpec.IntValue TCRUC_PER_UPGRADE;
    /** Set once the old default of 2 nuggets per ore has been moved to 4 (see {@link #moveOldCrucibleYield()}). */
    public static final ForgeConfigSpec.BooleanValue TCRUC_NUGGETS_MOVED;
    /** Set once the old default of 1 Illyrium Nugget per alloy job has been moved to 3 (see {@link #moveOldAlloyNuggets()}). */
    public static final ForgeConfigSpec.BooleanValue ICRUC_NUGGETS_MOVED;
    /** Speed gain and lava saving of RF Upgrade Mk I, II, III while powered. */
    public static final ForgeConfigSpec.ConfigValue<List<? extends Number>> RF_BONUS;
    public static final ForgeConfigSpec.IntValue RF_PER_TICK, RF_CAPACITY;
    public static final ForgeConfigSpec.DoubleValue FORGE_RF_MULTIPLIER;
    public static final ForgeConfigSpec.IntValue ICRUC_ORE_IN, ICRUC_SLAG_IN, ICRUC_SMELT_TICKS, ICRUC_PURE_IN, ICRUC_TDUST_IN, ICRUC_NUGGETS_OUT, ICRUC_ALLOY_TICKS,
            ICRUC_LAVA_PER_JOB, ICRUC_LAVA_PER_MAGMA, ICRUC_TANK, REFINERY_WATER, REFINERY_TICKS, REFINERY_TANK;
    /** Illyrium yield modules: extra nuggets per alloy job for each Alloy Yield Module; second-dust chance per Refining Yield Module. */
    public static final ForgeConfigSpec.IntValue ICRUC_PER_MODULE;
    public static final ForgeConfigSpec.DoubleValue REFINERY_MODULE_CHANCE;

    /** Refinements a filter lasts: Iron, Diamond, Netherite, Illyrium. */
    public static final ForgeConfigSpec.ConfigValue<List<? extends Integer>> FILTER_USES;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> TFORGE_BILL;
    public static final ForgeConfigSpec.IntValue TFORGE_TICKS_PER_INGOT, TFORGE_LAVA_PER_INGOT, TFORGE_LAVA_TANK, TFORGE_POUR_SECONDS, TFORGE_FREE_SET_HOURS, TFORGE_PAID_SET_HOURS,
            TFORGE_COINS_PER_TOTEM, TFORGE_STEAL_SECONDS;
    public static final ForgeConfigSpec.ConfigValue<String> TFORGE_COIN_TIER;

    // ------------------------------------------------------------------ hand crushing

    public static final ForgeConfigSpec.DoubleValue CRUSH_TETRIUM_CHANCE, CRUSH_DIRTY_CHANCE;
    public static final ForgeConfigSpec.IntValue CRUSH_TETRIUM_NUGGETS, CRUSH_DIRTY_NUGGETS;
    public static final ForgeConfigSpec.IntValue MAGNATITE_BLOCK_PULL_RANGE;

    // ------------------------------------------------------------------ totem compass

    public static final ForgeConfigSpec.ConfigValue<List<? extends Integer>> COMPASS_SECONDS_PER_COIN;
    public static final ForgeConfigSpec.IntValue COMPASS_COOLDOWN, COMPASS_MIN_COOLDOWN, COMPASS_COOLDOWN_STEP;
    public static final ForgeConfigSpec.ConfigValue<List<? extends Integer>> COMPASS_UPGRADE_COSTS;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> COMPASS_UPGRADE_TIERS;
    public static final ForgeConfigSpec.ConfigValue<List<? extends Integer>> COMPASS_RANGE_ACROSS, COMPASS_RANGE_UP_DOWN, COMPASS_RANGE_COSTS;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> COMPASS_RANGE_TIERS;
    public static final ForgeConfigSpec.IntValue TUNER_MAX, TUNER_ENERGY_CAPACITY, TUNER_FE_PER_TICK;
    public static final ForgeConfigSpec.ConfigValue<List<? extends Integer>> TUNER_MINUTES, TUNER_SPEED_COSTS;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> TUNER_SPEED_TIERS, TUNER_MATERIALS;
    public static final ForgeConfigSpec.BooleanValue RADIATION_ENABLED;
    public static final ForgeConfigSpec.IntValue RADIATION_FULL_LEVEL, RADIATION_MAX_SEEN, RADIATION_MAX_LAYERS, RADIATION_CHECK_RADIUS, RADIATION_CHECK_SECONDS;
    public static final ForgeConfigSpec.DoubleValue RADIATION_EXPONENT, RADIATION_BLUR, RADIATION_LAYER_CUT;

    // ------------------------------------------------------------------ admin

    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> ADMINS, MODERATORS;
    public static final ForgeConfigSpec.IntValue VAULT_LOCKPICK_SECONDS, VAULT_LOCK_LEVEL_SECONDS, VAULT_LOCKPICK_RADIUS, VAULT_ILLYRIUM_SAFE, VAULT_ALARM_COINS,
            VAULT_ILLYRIUM_PER_PERIOD, VAULT_INTRUDER_BREAK_SECONDS, VAULT_INTEREST_UNIT, VAULT_MAX_BLOCKS, VAULT_ILLYRIUM_VALUE_PER_INGOT, STORAGE_NOTICE_SECONDS,
            CENT_SEPARATE_TICKS, CENT_CHARGE_TICKS, CENT_CHARGE_TICKS_FULL, CENT_RF_SEPARATING, CENT_RF_CHARGING, CENT_MAGNETISE_TICKS, CENT_MAGNETISE_TICKS_FULL,
            DECOY_RF, DECOY_MAX, DECOY_REPAIR_INGOTS, DECOY_EFFECT_SECONDS, DECOY_WARP_DISTANCE,
            PROJECTOR_NEED, PROJECTOR_TANK, EXTRACTOR_TANK, PROJECTOR_CHANNELS, INTERFACE_MAX, CHARGER_TANK, BATTERY_FEED, EMITTER_DRAW, PROJECTOR_USE, VALVE_MAX, INTERFACE_SIDE_MAX, TANK_PER_BLOCK, TANK_MAX;
    /** Plasma Injector: the speed curve (mB/t points and the factor at each), and whether other mods' machines may be ticked extra. */
    public static final ForgeConfigSpec.ConfigValue<List<? extends Integer>> INJECTOR_RATES;
    /** Plasma between worlds: the Accelerator's links and the worlds a link may not touch. */
    public static final ForgeConfigSpec.IntValue ACCELERATOR_LINKS, LINK_EXPANDER_MAX, ACCELERATOR_MAX, ACCELERATOR_RF, DECELERATOR_RF, LINK_RF_CAPACITY;
    public static final ForgeConfigSpec.BooleanValue LINK_WAKE;
    public static final ForgeConfigSpec.DoubleValue LINK_LOSS;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> LINK_DIMENSION_BLACKLIST;
    public static final ForgeConfigSpec.ConfigValue<List<? extends Double>> INJECTOR_FACTORS;
    public static final ForgeConfigSpec.BooleanValue INJECTOR_FOREIGN;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> INJECTOR_BLACKLIST;
    public static final ForgeConfigSpec.ConfigValue<List<? extends Integer>> CABLE_REACH, CABLE_THROUGHPUT, PLASMA_OUTPUT, BATTERY_CAPACITY, BATTERY_POWERS, CELL_CAPACITY, CELL_POWERS;
    public static final ForgeConfigSpec.DoubleValue REPEATER_PRESSURE;
    public static final ForgeConfigSpec.DoubleValue DECOY_BLAST_POWER;
    public static final ForgeConfigSpec.BooleanValue CHUNKS_ENABLED, CHUNKS_OWNER_ONLINE;
    public static final ForgeConfigSpec.BooleanValue TEAM_ENABLED, TEAM_MEMBERS_INVITE, TEAM_CHAT_TAG, TEAM_TEAMMATES_STEAL, TEAM_COMPASS_IGNORES;
    public static final ForgeConfigSpec.BooleanValue TEAM_MAP_ENABLED, TEAM_MAP_STAFF_SEE_ALL, TEAM_MAP_HIDE_OPS, TEAM_MAP_SET_JOURNEYMAP;
    public static final ForgeConfigSpec.BooleanValue PROXY_RELAY_CHAT;
    public static final ForgeConfigSpec.IntValue TEAM_UPGRADE_SURCHARGE;
    /** Relocation (vault note "Base Relocation - Brief"): positions a move handles per tick. */
    public static final ForgeConfigSpec.IntValue RELOCATION_BLOCKS_PER_TICK;
    public static final ForgeConfigSpec.IntValue RELOCATION_KEEP_DAYS;
    public static final ForgeConfigSpec.IntValue RELOCATION_CELL_FE;
    public static final ForgeConfigSpec.IntValue RELOCATION_RESERVOIR_MB;
    public static final ForgeConfigSpec.IntValue RELOCATION_WALK_PER_TICK;
    public static final ForgeConfigSpec.IntValue RELOCATION_FAR_CONDUIT;
    public static final ForgeConfigSpec.IntValue RELOCATION_MAX_BLOCKS;
    public static final ForgeConfigSpec.IntValue RELOCATION_MAX_SIDE;
    public static final ForgeConfigSpec.IntValue RELOCATION_COUNT_PER_TICK;
    public static final ForgeConfigSpec.IntValue RELOCATION_BASE_RANGE;
    public static final ForgeConfigSpec.IntValue RELOCATION_RANGE_PER_UPGRADE;
    public static final ForgeConfigSpec.IntValue RELOCATION_RANGE_CAP;
    public static final ForgeConfigSpec.IntValue RELOCATION_FE_PER_BLOCK, RELOCATION_MB_PER_BLOCK, RELOCATION_BLOCKS_PER_ANCHOR, RELOCATION_COOLDOWN_MINUTES;
    public static final ForgeConfigSpec.DoubleValue RELOCATION_CHARGE_BASE, RELOCATION_CHARGE_PER_THOUSAND, RELOCATION_CHARGE_MAX, RELOCATION_CHARGE_FLOOR;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> RELOCATION_DISABLED_SERVERS, RELOCATION_NOT_SAFE;
    public static final ForgeConfigSpec.IntValue RIFT_INBOX_STACKS, RIFT_INBOX_BUCKETS, RIFT_LEASE_SECONDS, RIFT_IDLE_MINUTES, RIFT_KEEP_DAYS;
    public static final ForgeConfigSpec.IntValue TEAM_MAX_MEMBERS, TEAM_INVITE_SECONDS, TEAM_HISTORY_SIZE, TEAM_NAME_MIN, TEAM_NAME_MAX;
    public static final ForgeConfigSpec.BooleanValue ALLIANCE_ENABLED, ALLIANCE_ALLOW_CLOAK, ALLIANCE_ALLOW_WARD, ALLIANCE_ALLOW_ALARM, ALLIANCE_ALLOW_MACHINES;
    public static final ForgeConfigSpec.IntValue ALLIANCE_MAX_TEAMS, ALLIANCE_BREAK_HOURS, ALLIANCE_POSITION_SECONDS, ALLIANCE_LEFT_HOURS;
    public static final ForgeConfigSpec.DoubleValue ALLIANCE_BREAK_STEAL;
    public static final ForgeConfigSpec.BooleanValue KIT_ENABLED, KIT_SHOW_REDEEMED, KIT_DELIVER_ON_RESTORE;
    public static final ForgeConfigSpec.IntValue KIT_GRANT_DELAY_TICKS, KIT_MAX_ITEMS, KIT_STEAL_BACK_HOURS;
    public static final ForgeConfigSpec.BooleanValue RAID_KITS_ENABLED;
    public static final ForgeConfigSpec.IntValue RAID_KITS_BASE_SLOTS;
    public static final ForgeConfigSpec.ConfigValue<List<? extends Double>> BOUNCY_REDUCTION, BOUNCY_BOUNCE, XRAY_ALPHA;
    public static final ForgeConfigSpec.ConfigValue<List<? extends Integer>> XRAY_RADIUS, XRAY_SECONDS, XRAY_RECHARGE, CLOAK_RADIUS, RECALL_RADIUS, RECALL_BLOCK_SECONDS;
    /** Thief's Step, Siege and Harvest (the 1.0 buffs), by level. */
    public static final ForgeConfigSpec.ConfigValue<List<? extends Integer>> THIEF_STEP_ALARM, SIEGE_SECONDS, SIEGE_RECHARGE, HARVEST_RADIUS, HARVEST_SECONDS, TRIPWIRE_RANGES, THIEF_STEP_TRIPWIRE;
    public static final ForgeConfigSpec.IntValue HARVEST_DRAW, SENTINEL_MARKER_RANGE, TRIPWIRE_HOLD_SECONDS;
    public static final ForgeConfigSpec.IntValue CLOAK_DRAW, CLOAK_FADE_SECONDS, CLOAK_FADE_OUT_SECONDS, RECALL_PROMPT_SECONDS, RECALL_COOLDOWN_MINUTES;
    public static final ForgeConfigSpec.IntValue CHUNKS_MAX_PER_PLAYER;
    public static final ForgeConfigSpec.ConfigValue<List<? extends Integer>> CHUNKS_PER_LEVEL, CHUNK_RANGE;
    public static final ForgeConfigSpec.ConfigValue<List<? extends Integer>> DECOY_RANGES;
    public static final ForgeConfigSpec.ConfigValue<List<? extends Integer>> CENT_NUGGETS_MIN, CENT_NUGGETS_MAX, CENT_CHARGE_ODDS;
    public static final ForgeConfigSpec.DoubleValue VAULT_LOCKPICK_SHARE, VAULT_XP_RATE, VAULT_TETRIUM_RATE, VAULT_CAP_DAYS, VAULT_ILLYRIUM_PERIOD_DAYS,
            VAULT_MAX_XP_PER_DAY, VAULT_MAX_TETRIUM_PER_DAY, VAULT_MAX_ILLYRIUM_PER_DAY;
    public static final ForgeConfigSpec.ConfigValue<List<? extends Integer>> VAULT_LOCK_COINS, VAULT_STEP_VALUES;
    public static final ForgeConfigSpec.ConfigValue<List<? extends Number>> VAULT_STEP_MULTIPLIERS;
    public static final ForgeConfigSpec.BooleanValue VAULT_RATES_MOVED;
    public static final ForgeConfigSpec.DoubleValue VAULT_PRIZE_HOURS;
    public static final ForgeConfigSpec.IntValue VAULT_PRIZE_MIN_VALUE, VAULT_PRIZE_MAX_WAITING, VAULT_PRIZE_RARE_WEIGHT;

    // ------------------------------------------------------------------ scoring

    public static final ForgeConfigSpec.ConfigValue<List<? extends Integer>> SCORE_TIER_POINTS;
    public static final ForgeConfigSpec.IntValue SCORE_REFRESH_SECONDS, SCORE_SERVER_TIMEOUT_MINUTES, SCORE_LEDGER_SWEEP;

    // ------------------------------------------------------------------ storage

    public static final ForgeConfigSpec.ConfigValue<String> STORAGE_MODE, STORAGE_SERVER_ID;
    /**
     * The connection settings' old places, read only to move them into {@link com.mrgregles.bsp_core.storage.NetworkConfig} (this
     * file is sent to every player who joins). Kept in the spec so Forge does not delete them before they are moved.
     */
    public static final ForgeConfigSpec.ConfigValue<String> OLD_STORAGE_HOST, OLD_STORAGE_DATABASE, OLD_STORAGE_USER, OLD_STORAGE_PASSWORD, OLD_STORAGE_TABLE_PREFIX,
            OLD_REDIS_HOST, OLD_REDIS_PASSWORD;
    public static final ForgeConfigSpec.IntValue OLD_STORAGE_PORT, OLD_REDIS_PORT, OLD_REDIS_DB;
    public static final ForgeConfigSpec.BooleanValue OLD_STORAGE_SSL, OLD_REDIS_SSL;
    /**
     * The connection settings by their old field names, now read from {@code config/bsp_core-network.toml}. BSP-InventorySync
     * (its {@code storage.useBspCoreDatabase}) and BSP-Server Utilities ({@code useBspCoreDatabase}, {@code useBspCoreRedis})
     * read these fields by reflection at server start; keep the names.
     */
    public static final ForgeConfigSpec.ConfigValue<String> STORAGE_HOST = com.mrgregles.bsp_core.storage.NetworkConfig.DB_HOST,
            STORAGE_DATABASE = com.mrgregles.bsp_core.storage.NetworkConfig.DB_DATABASE, STORAGE_USER = com.mrgregles.bsp_core.storage.NetworkConfig.DB_USER,
            STORAGE_PASSWORD = com.mrgregles.bsp_core.storage.NetworkConfig.DB_PASSWORD, STORAGE_TABLE_PREFIX = com.mrgregles.bsp_core.storage.NetworkConfig.DB_TABLE_PREFIX,
            REDIS_HOST = com.mrgregles.bsp_core.storage.NetworkConfig.REDIS_HOST, REDIS_PASSWORD = com.mrgregles.bsp_core.storage.NetworkConfig.REDIS_PASSWORD;
    public static final ForgeConfigSpec.IntValue STORAGE_PORT = com.mrgregles.bsp_core.storage.NetworkConfig.DB_PORT,
            REDIS_PORT = com.mrgregles.bsp_core.storage.NetworkConfig.REDIS_PORT, REDIS_DB = com.mrgregles.bsp_core.storage.NetworkConfig.REDIS_DB;
    public static final ForgeConfigSpec.BooleanValue STORAGE_SSL = com.mrgregles.bsp_core.storage.NetworkConfig.DB_SSL,
            REDIS_SSL = com.mrgregles.bsp_core.storage.NetworkConfig.REDIS_SSL;
    public static final ForgeConfigSpec.BooleanValue REDIS_ENABLED;
    public static final ForgeConfigSpec.ConfigValue<String> REDIS_CHANNEL;
    public static final ForgeConfigSpec.ConfigValue<String> BANK_REMOTE_UNLOCK_TIER, BANK_MARKET_UNLOCK_TIER, DISCORD_SERVER_NAME, DISCORD_REDIS_CHANNEL;
    public static final ForgeConfigSpec.IntValue TRANSFER_SECONDS, TRANSFER_TIMEOUT_HOURS, LOGOUT_RETURN_MINUTES;
    public static final ForgeConfigSpec.BooleanValue ADMIN_TOTEMS_TRAVEL, DISCORD_ENABLED;

    // ------------------------------------------------------------------ bank

    /** Pieces one Copper Shatter Coin converts to; the other tiers follow the coin values. */
    public static final ForgeConfigSpec.IntValue BANK_PIECES_PER_COPPER, BANK_STARTING_PIECES, BANK_DAILY_REWARD, BANK_PAY_CONFIRM, BANK_LOG_DAYS, BANK_LOG_ENTRIES, BANK_COIN_MARKUP_PERCENT, BANK_REMOTE_UNLOCK_COINS, BANK_MARKET_UNLOCK_COINS,
            BOX_RENT_PER_DAY, BOX_SLOT_STEP_PIECES, BOX_FEE_PER_DAY, BOX_MAX_DAYS, DISPLAY_SECONDS, SHOP_LOTTERY_PERCENT;
    public static ForgeConfigSpec.ConfigValue<String> SHOP_TIME_ZONE;

    // ------------------------------------------------------------------ market

    public static final ForgeConfigSpec.IntValue MARKET_MAX_STACKS, MARKET_MAX_LOTS, MARKET_MAX_ORDERS, MARKET_DAYS, MARKET_TAX_PERCENT;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> MARKET_REFUSED;

    // ------------------------------------------------------------------ bounties

    public static final ForgeConfigSpec.IntValue BOUNTY_MAX_DAYS, BOUNTY_MIN_PIECES, BOUNTY_MAX_OPEN, BOUNTY_MAX_ACCEPTED, BOUNTY_NOTES_MAX;
    public static final ForgeConfigSpec.BooleanValue STORAGE_DELIVER_ON_RESTORE;
    public static final ForgeConfigSpec.IntValue STORAGE_RESTORE_WAIT_SECONDS;

    // ------------------------------------------------------------------ visuals

    public static final ForgeConfigSpec.IntValue AURA_SPHERE_VIEW_DISTANCE;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> LOOKS_EXCLUSIVE_HATS;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> VIP_BOARD_GROUPS;

    // ------------------------------------------------------------------ machine tracking

    public static final ForgeConfigSpec.IntValue TRACKING_FREE_SLOTS;
    public static final ForgeConfigSpec.IntValue TRACKING_MAX_SLOTS;
    public static final ForgeConfigSpec.IntValue TRACKING_SLOT_PRICE_STEP;
    public static final ForgeConfigSpec.IntValue TRACKING_REMOTE_DIAMONDS;
    public static final ForgeConfigSpec.IntValue TRACKING_OUTLINE_RANGE;
    public static final ForgeConfigSpec.IntValue TRACKING_NETWORK_SECONDS;
    public static final ForgeConfigSpec.IntValue TRACKING_MAX_MACHINE_BOXES;
    public static final ForgeConfigSpec.IntValue TRANSMITTER_BASE_RANGE;
    public static final ForgeConfigSpec.IntValue TRANSMITTER_RANGE_PER_CARD;
    public static final ForgeConfigSpec.IntValue TRANSMITTER_MAX_RANGE;
    public static final ForgeConfigSpec.IntValue TRANSMITTER_FE_BASE;
    public static final ForgeConfigSpec.IntValue TRANSMITTER_FE_PER_CARD;
    public static final ForgeConfigSpec.IntValue TRANSMITTER_FE_BUFFER;
    public static final ForgeConfigSpec.IntValue TRANSMITTER_MAX_PER_PLAYER;
    public static final ForgeConfigSpec.IntValue TRANSMITTER_LINK_ILLYRIUM;

    public static final ForgeConfigSpec SPEC;

    static {
        BUILDER.comment("BSP Core server configuration").push("first_join");
        GRANT_TOTEM_ON_FIRST_JOIN = BUILDER
                .comment("Give new players a Shatter Totem (and the guide book, if Patchouli is installed) on their first join.",
                         "On by default so a single server or single-player world works out of the box.",
                         "On a network, leave it on for the Spawn Hub only and turn it off on every other server.")
                .define("grantTotemOnFirstJoin", true);
        BUILDER.pop();

        BUILDER.comment("Shatter Totem upgrades.",
                        "The totem has five tiers, I to V, each with its own coin: Copper, Gold, Diamond, Netherite, Illyrium.",
                        "An upgrade gains two levels per totem tier from the tier it appears at, and each level costs the coin of the tier it is bought at.")
               .push("upgrades");

        BUILDER.comment("Prices. Every price is a number of one specific Shatter Coin plus XP levels.").push("costs");
        TIER_GATE_COINS = BUILDER.comment("Coins to raise the totem from tier I, II, III, IV. They are coins of the tier being left: Copper, Gold, Diamond, Netherite.")
                .defineList("tierGateCoins", List.of(4, 4, 4, 4), BSPConfig::isPositiveInt);
        TIER_GATE_XP = BUILDER.comment("XP levels to raise the totem from tier I, II, III, IV.")
                .defineList("tierGateXpLevels", List.of(15, 25, 35, 50), BSPConfig::isPositiveInt);
        CARRIED_LEVEL_COINS = BUILDER.comment("Carried upgrades: coins for the first and second level bought within a tier.")
                .defineList("carriedLevelCoins", List.of(1, 1), BSPConfig::isPositiveInt);
        CARRIED_LEVEL_XP = BUILDER.comment("Carried upgrades: XP levels for the first and second level within a tier, multiplied by the tier number (I = 1 ... V = 5).")
                .defineList("carriedLevelXp", List.of(4, 6), BSPConfig::isPositiveInt);
        BASE_LEVEL_COINS = BUILDER.comment("Base upgrades: coins for the first and second level within a tier.")
                .defineList("baseLevelCoins", List.of(1, 2), BSPConfig::isPositiveInt);
        BASE_LEVEL_XP = BUILDER.comment("Base upgrades: XP levels, multiplied by the tier number.")
                .defineList("baseLevelXp", List.of(2, 3), BSPConfig::isPositiveInt);
        RAID_LEVEL_COINS = BUILDER.comment("Raid upgrades: coins for the first and second level within a tier.")
                .defineList("raidLevelCoins", List.of(2, 3), BSPConfig::isPositiveInt);
        RAID_LEVEL_XP = BUILDER.comment("Raid upgrades: XP levels, multiplied by the tier number.")
                .defineList("raidLevelXp", List.of(3, 4), BSPConfig::isPositiveInt);
        UNLOCK_LEVEL = BUILDER.comment("Level an upgrade must reach before the next one on its path opens.").defineInRange("unlockLevel", 2, 1, 10);
        BUILDER.pop();

        BUILDER.comment("Carried upgrades (work while the totem is in the offhand).").push("carried");
        DAMAGE_PER_LEVEL = BUILDER.comment("Damage: attack damage added per level (10 levels).").defineInRange("damagePerLevel", 0.8, 0.0, 100.0);
        RESISTANCE_PER_LEVEL = BUILDER.comment("Resistance: share of incoming damage removed per level (8 levels).").defineInRange("resistancePerLevel", 0.03, 0.0, 0.12);
        MINING_SPEED_PER_LEVEL = BUILDER.comment("Mining Speed: mining speed added per level, as a fraction (10 levels).").defineInRange("miningSpeedPerLevel", 0.10, 0.0, 10.0);
        SWIFTNESS_BONUS = BUILDER.comment("Swiftness: movement speed added, as a fraction, per level (8 levels).")
                .defineList("swiftnessSpeedBonus", List.of(0.02, 0.04, 0.06, 0.08, 0.10, 0.12, 0.14, 0.16), BSPConfig::isFraction);
        VITALITY_HEALTH = BUILDER.comment("Vitality: extra health points per level (2 = one heart; 6 levels).")
                .defineList("vitalityHealth", List.of(2, 4, 6, 8, 10, 12), BSPConfig::isPositiveInt);
        FEATHERFALL_REDUCTION = BUILDER.comment("Featherfall: share of fall damage removed per level (6 levels).")
                .defineList("featherfallReduction", List.of(0.16, 0.32, 0.48, 0.64, 0.80, 0.96), BSPConfig::isFraction);
        BUILDER.pop();

        BUILDER.comment("Base upgrades (work only while the totem is placed).").push("base");
        FORTIFY_RADIUS = BUILDER.comment("Fortify: protected radius in blocks per level (10 levels)")
                .defineList("fortifyRadius", List.of(1, 2, 3, 4, 5, 6, 7, 9, 12, 15), BSPConfig::isPositiveInt);
        FORTIFY_BREAK_SPEED = BUILDER.comment("Fortify: non-owner mining speed multiplier per level (lower = harder; never below limits.minIntruderMiningSpeed)")
                .defineList("fortifyBreakSpeedMultiplier", List.of(0.8, 0.7, 0.6, 0.5, 0.45, 0.4, 0.35, 0.3, 0.25, 0.2), BSPConfig::isFraction);
        FORTIFY_EXPLOSION_PROTECTION = BUILDER.comment("Fortify: chance (0-1) that each block in range survives an explosion, per level")
                .defineList("fortifyExplosionProtection", List.of(0.1, 0.2, 0.3, 0.4, 0.5, 0.6, 0.7, 0.8, 0.9, 1.0), BSPConfig::isFraction);
        HEALING_RADIUS = BUILDER.comment("Healing Aura: radius in blocks per level (10 levels)")
                .defineList("healingRadius", List.of(3, 4, 5, 6, 7, 8, 9, 10, 12, 15), BSPConfig::isPositiveInt);
        HEALING_PER_SECOND = BUILDER.comment("Healing Aura: health points healed per second per level (2 = one heart)")
                .defineList("healingPerSecond", List.of(0.5, 0.75, 1.0, 1.25, 1.5, 1.75, 2.0, 2.25, 2.5, 3.0), o -> o instanceof Double d && d > 0);
        ALARM_RADIUS = BUILDER.comment("Alarm: intruders within this many blocks are outlined and the owner is told (8 levels)")
                .defineList("alarmRadius", List.of(4, 8, 12, 16, 20, 24, 28, 32), BSPConfig::isPositiveInt);
        SANCTUARY_RADIUS = BUILDER.comment("Sanctuary: hostile mobs do not spawn naturally within this many blocks (8 levels)")
                .defineList("sanctuaryRadius", List.of(6, 12, 18, 24, 30, 36, 42, 48), BSPConfig::isPositiveInt);
        WARD_RADIUS = BUILDER.comment("Ward: intruders within this many blocks are weakened (6 levels; Weakness I at levels 1-2, II at 3-4, III at 5-6)")
                .defineList("wardRadius", List.of(3, 6, 9, 12, 15, 18), BSPConfig::isPositiveInt);
        DEADLOCK_SECONDS = BUILDER.comment("Deadlock: seconds added to the time needed to steal this totem (4 levels)")
                .defineList("deadlockSeconds", List.of(30, 60, 90, 120), BSPConfig::isPositiveInt);
        OVERCLOCK_BONUS = BUILDER.comment("Overclock: how much stronger a Plasma Injector's speed-up is for machines in reach, as a fraction added per level (1.0 = twice the speed-up). Overclock does nothing without an injector.")
                .defineList("overclockPlasmaScale", List.of(0.25, 0.5, 0.75, 1.0), o -> o instanceof Number n && n.doubleValue() >= 0);
        BUILDER.pop();

        BUILDER.comment("Raid upgrades (apply when the totem carrying them is in the thief's offhand).").push("raid");
        LOCKPICK_SECONDS = BUILDER.comment("Lockpick: seconds taken off the time you need to steal a totem (8 levels)")
                .defineList("lockpickSeconds", List.of(10, 20, 30, 40, 50, 60, 70, 80), BSPConfig::isPositiveInt);
        SHROUD_SECONDS = BUILDER.comment("Shroud: seconds before the owner is warned that you are stealing (6 levels)")
                .defineList("shroudSeconds", List.of(4, 8, 12, 16, 20, 24), BSPConfig::isPositiveInt);
        BUILDER.pop();

        BUILDER.comment("Limits that keep every totem stealable, whatever upgrades it has.").push("limits");
        MIN_INTRUDER_MINING_SPEED = BUILDER.comment("Lowest mining speed multiplier an intruder can be reduced to near a totem. Never 0: blocks must stay breakable.")
                .defineInRange("minIntruderMiningSpeed", 0.2, 0.05, 1.0);
        MIN_STEAL_SECONDS = BUILDER.comment("A steal can never be made shorter than this.").defineInRange("minStealSeconds", 60, 1, 86400);
        MAX_STEAL_SECONDS = BUILDER.comment("A steal can never be made longer than this.").defineInRange("maxStealSeconds", 600, 1, 86400);
        BUILDER.pop();
        BUILDER.pop();

        BUILDER.comment("Where and how the Shatter Totem may exist in the world").push("restrictions");
        ALLOWED_DIMENSIONS = BUILDER
                .comment("Dimensions where the totem can be placed or dropped (registry names).",
                        "Compact Machines rooms (compactmachines:compact_world) are never allowed, even when listed here, and this cannot be",
                        "switched off: a room is reachable only through its machine, and a room whose machine is lost is emptied for good.")
                .defineListAllowEmpty("allowedDimensions",
                        List.of("minecraft:overworld", "minecraft:the_nether", "minecraft:the_end"),
                        o -> o instanceof String);
        ACTIVE_DIMENSIONS = BUILDER
                .comment("Filled in by BSP-Core every time the server starts: every dimension this server has, spelled as allowedDimensions",
                        "expects. Copy names from here into allowedDimensions above (compactmachines:compact_world is ignored there). Editing this list",
                        "does nothing; it is written again at the next start.")
                .defineListAllowEmpty("activeDimensions", List.of(), o -> o instanceof String);
        NO_TOTEM_SERVERS = BUILDER
                .comment("Servers of the network (their storage.serverId) where a Shatter Totem cannot be placed or dropped anywhere. Totems may still be held there;",
                        "one carried at logout goes back to the player's previous position on a server that allows placement (or, if they never stood on one,",
                        "waits in the database and is handed back at their next login). Keep the same list on every server.")
                .defineListAllowEmpty("noTotemServers", List.of(), o -> o instanceof String);
        GROUND_SECONDS_BEFORE_PLACE = BUILDER
                .comment("Seconds a dropped totem waits on the ground before placing itself as a block.")
                .defineInRange("groundSecondsBeforePlace", 30, 1, 3600);
        TRANSFER_SECONDS = BUILDER
                .comment("When a teleport mod announces a server transfer (BspTransfer.beginTransfer), how many seconds the player has to leave before their stored totem comes back.")
                .defineInRange("transferSeconds", 10, 2, 300);
        TRANSFER_TIMEOUT_HOURS = BUILDER
                .comment("A totem stored for a server transfer whose owner never logs in anywhere is placed back at the departure point after this many hours.")
                .defineInRange("transferTotemTimeoutHours", 48, 1, 24 * 365);
        ADMIN_TOTEMS_TRAVEL = BUILDER
                .comment("When true an admin's logout counts as a server transfer: their carried totems travel with them to the server they join next",
                        "(the proxy's /server switch tells this server nothing, so it looks like a logout). Totems nobody collects go back to where",
                        "the admin left after transferTotemTimeoutHours. Other players' logouts place the totem as always.")
                .define("adminTotemsTravel", true);
        LOGOUT_RETURN_MINUTES = BUILDER
                .comment("A totem the logout rule placed comes back into its owner's inventory when they log in again on this server, if it still stands where it was put,",
                        "untouched and not being stolen, within this many minutes of the logout. 0 = however long ago. It stands in the world and can be stolen the whole time.")
                .defineInRange("logoutReturnMinutes", 0, 0, 24 * 60 * 365);
        BUILDER.pop();

        BUILDER.comment("Stealing a placed Shatter Totem").push("steal");
        STEAL_SECONDS = BUILDER.comment("Seconds a thief must stay near the totem to steal it.")
                .defineInRange("stealSeconds", 300, 1, 86400);
        STEAL_RADIUS = BUILDER.comment("Radius in blocks the thief must stay within.")
                .defineInRange("radiusBlocks", 5, 1, 64);
        STEAL_GRACE_SECONDS = BUILDER.comment("Seconds the thief may be outside the radius before the attempt fails.")
                .defineInRange("graceSeconds", 15, 0, 3600);
        UNCLAIMED_STEAL_SECONDS = BUILDER.comment("Seconds needed to claim a placed totem that has no owner.")
                .defineInRange("unclaimedStealSeconds", 60, 1, 86400);
        STEAL_INVINCIBILITY_SECONDS = BUILDER.comment("Seconds of invincibility granted to the thief when a steal completes.")
                .defineInRange("invincibilitySeconds", 15, 0, 600);
        STEAL_WARNING_SECONDS = BUILDER.comment("When this many seconds remain, the steal timer and bar pulse red.")
                .defineInRange("warningSeconds", 30, 0, 86400);
        BUILDER.pop();

        BUILDER.comment("Shatter Coins").push("coins");
        COIN_VALUES = BUILDER.comment("Value of Copper, Gold, Diamond, Netherite, Illyrium coins in copper units. Totem upgrade costs are in these units.")
                .defineList("values", List.of(1, 2, 4, 8, 16), BSPConfig::isPositiveInt);
        BUILDER.pop();

        BUILDER.comment("Shatter Coin Factory").push("factory");
        FACTORY_PRESS_HOURS = BUILDER.comment("Real-time hours to press one Copper, Gold, Diamond, Netherite, Illyrium coin without upgrades.",
                        "Time keeps running while the chunk is unloaded or the server is off.")
                .defineList("pressHours", List.of(8.0, 16.0, 32.0, 64.0, 96.0), o -> o instanceof Number n && n.doubleValue() > 0);
        FACTORY_ENERGY_PER_COIN = BUILDER.comment("Forge Energy (RF) used per coin, taken when a press starts.")
                .defineList("energyPerCoin", List.of(50_000, 100_000, 200_000, 400_000, 800_000), o -> o instanceof Integer i && i >= 0);
        FACTORY_ENERGY_CAPACITY = BUILDER.comment("Energy each slice adds to the machine's shared buffer.")
                .defineInRange("energyCapacity", 1_000_000, 1, Integer.MAX_VALUE);
        FACTORY_MAX_RECEIVE = BUILDER.comment("Maximum energy accepted per tick through one Power Port. Feeding more ports of a joined machine charges it faster.")
                .defineInRange("maxReceivePerTick", 10_000, 1, Integer.MAX_VALUE);
        FACTORY_MOTIVATOR_REDUCTIONS = BUILDER.comment("Fraction of a slice's press time removed by one, two and three Motivators on top of it.")
                .defineList("motivatorTimeReduction", List.of(0.15, 0.30, 0.50), o -> o instanceof Number n && n.doubleValue() >= 0 && n.doubleValue() < 1);
        FACTORY_MAX_REDUCTION = BUILDER.comment("Upper limit on the combined reduction, so time can never reach zero.")
                .defineInRange("maxTotalReduction", 0.75, 0.0, 0.99);
        FACTORY_MAX_PER_PLAYER = BUILDER.comment("Most factory slices (controllers) any one player may own across the network, whatever maxPerTeamSize says. A joined machine holds at most 10.")
                .defineInRange("maxPerPlayer", 10, 0, 10_000);
        FACTORY_MAX_PER_TEAM_SIZE = BUILDER.comment("How many factory slices each player may own, by the size of their team: the first number for a player in no team,",
                        "then a team of 2, 3, 4, 5. Larger teams use the last number. Counted across the network, by the team's current members.",
                        "A player over it (after joining a team, or when their team grows) keeps their slices, but the newest ones over it pause until they are under it again.")
                .defineList("maxPerTeamSize", List.of(10, 8, 7, 6, 5), o -> o instanceof Integer i && i >= 0);
        BUILDER.pop();

        BUILDER.comment("RF upgrades for the processing machines").push("rf_upgrade");
        RF_BONUS = BUILDER.comment("Speed gain of RF Upgrade Mk I, Mk II, Mk III while powered. The same share of lava is saved.")
                .defineList("bonus", List.of(0.05, 0.10, 0.30), o -> o instanceof Number n && n.doubleValue() >= 0 && n.doubleValue() < 1);
        RF_PER_TICK = BUILDER.comment("RF used per working tick by a machine with an RF upgrade.").defineInRange("rfPerTick", 40, 0, 1_000_000);
        RF_CAPACITY = BUILDER.comment("RF buffer of a machine with an RF upgrade.").defineInRange("capacity", 100_000, 1000, Integer.MAX_VALUE);
        BUILDER.pop();

        BUILDER.comment("Tetrium Crucible").push("tetrium_crucible");
        TCRUC_NUGGETS = BUILDER.comment("Tetrium Nuggets from one ore with no Crucible Yield Upgrade fitted.").defineInRange("nuggetsPerOre", 4, 0, 64);
        TCRUC_PER_UPGRADE = BUILDER.comment("Extra Tetrium Nuggets per ore for each Crucible Yield Upgrade fitted (up to three). With all three fitted the slag per ore doubles too.").defineInRange("nuggetsPerUpgrade", 2, 0, 16);
        TCRUC_NUGGETS_MOVED = BUILDER.comment("Set by the mod the first time it loads this file: a nuggetsPerOre of 2 (the old default) is moved to 4 once. Leave it as it is; a 2 set after that is kept.").define("nuggetsPerOreMoved", false);
        TCRUC_SLAG = BUILDER.comment("Tetrium Slag from one ore.").defineInRange("slagPerOre", 1, 0, 64);
        TCRUC_TICKS = BUILDER.comment("Ticks to process one ore (20 ticks = 1 second).").defineInRange("ticksPerOre", 300, 1, 1_000_000);
        TCRUC_LAVA_PER_ORE = BUILDER.comment("Lava used per ore when the crucible runs on its lava tank instead of furnace fuel, in millibuckets. 40 makes a bucket poured into the tank last 25 ores.").defineInRange("lavaPerOre", 40, 0, 100_000);
        TCRUC_BUCKET_TICKS = BUILDER.comment("Ticks a lava bucket burns in the crucible's fuel slot. 3000 is 10 ores at 300 ticks each; a bucket poured into the tank goes further. Other fuels burn as in a furnace.").defineInRange("lavaBucketTicks", 3000, 1, 1_000_000);
        LAVA_RATES_MOVED = BUILDER.comment("Set by the mod the first time it loads this file: a lavaPerOre of 100 here and a lavaPerJob of 200 on the Combination Forge (the old defaults) are moved to 40 and 80 once. Leave it as it is; values set after that are kept.").define("lavaRatesMoved", false);
        TCRUC_LAVA_TANK = BUILDER.comment("Lava tank size in millibuckets. Pipes fill it from any side; a lava bucket used on the block pours into it.").defineInRange("lavaTank", 8000, 1000, 1_000_000);
        BUILDER.pop();

        BUILDER.comment("Combination Forge").push("combination_forge");
        FORGE_TICKS = BUILDER.comment("Ticks to forge nine nuggets into one ingot when burning coal or other furnace fuel.").defineInRange("ticksPerIngot", 600, 1, 1_000_000);
        FORGE_RF_MULTIPLIER = BUILDER.comment("How many times faster the forge runs on RF than on fuel (2 = coal is 100% slower).").defineInRange("rfSpeedMultiplier", 2.0, 1.0, 100.0);
        FORGE_LAVA_PER_JOB = BUILDER.comment("Lava used per ingot or plate when the forge runs on its lava tank instead of furnace fuel, in millibuckets. Not used while it runs on RF. 80 makes a bucket poured into the tank last 12 jobs.").defineInRange("lavaPerJob", 80, 0, 100_000);
        FORGE_BUCKET_TICKS = BUILDER.comment("Ticks a lava bucket burns in the forge's fuel slot. 3000 is 5 jobs at 600 ticks each; a bucket poured into the tank goes further. Other fuels burn as in a furnace.").defineInRange("lavaBucketTicks", 3000, 1, 1_000_000);
        FORGE_LAVA_TANK = BUILDER.comment("Lava tank size in millibuckets. Pipes fill it from any side; a lava bucket used on the block pours into it.").defineInRange("lavaTank", 8000, 1000, 1_000_000);
        BUILDER.pop();

        BUILDER.comment("Illyrium Crucible (multiblock). Runs on lava only.").push("illyrium_crucible");
        ICRUC_ORE_IN = BUILDER.comment("Smelting: Illyrium Ore per Dirty Illyrium Ingot.").defineInRange("smeltOre", 1, 1, 64);
        ICRUC_SLAG_IN = BUILDER.comment("Smelting: Tetrium Slag per Dirty Illyrium Ingot.").defineInRange("smeltSlag", 2, 0, 64);
        ICRUC_SMELT_TICKS = BUILDER.comment("Smelting: ticks per Dirty Illyrium Ingot.").defineInRange("smeltTicks", 800, 1, 1_000_000);
        ICRUC_PURE_IN = BUILDER.comment("Alloying: Pure Illyrium Dust per job.").defineInRange("alloyPureDust", 1, 1, 64);
        ICRUC_TDUST_IN = BUILDER.comment("Alloying: Tetrium Dust per job.").defineInRange("alloyTetriumDust", 1, 0, 64);
        ICRUC_NUGGETS_OUT = BUILDER.comment("Alloying: Illyrium Nuggets per job.").defineInRange("alloyNuggets", 3, 1, 64);
        ICRUC_NUGGETS_MOVED = BUILDER.comment("Set by the mod the first time it loads this file: an alloyNuggets of 1 (the old default) is moved to 3 once. Leave it as it is; a 1 set after that is kept.")
                .define("alloyNuggetsMoved", false);
        ICRUC_PER_MODULE = BUILDER.comment("Alloying: extra Illyrium Nuggets per job for each Alloy Yield Module fitted (up to three; 1 makes 3 nuggets into 6).")
                .defineInRange("alloyNuggetsPerModule", 1, 0, 16);
        ICRUC_ALLOY_TICKS = BUILDER.comment("Alloying: ticks per job.").defineInRange("alloyTicks", 1200, 1, 1_000_000);
        ICRUC_LAVA_PER_JOB = BUILDER.comment("Lava used per job, in millibuckets.").defineInRange("lavaPerJob", 250, 0, 100_000);
        ICRUC_LAVA_PER_MAGMA = BUILDER.comment("Lava a Magma Block is worth, in millibuckets.").defineInRange("lavaPerMagmaBlock", 250, 1, 100_000);
        ICRUC_TANK = BUILDER.comment("Lava tank size in millibuckets.").defineInRange("lavaTank", 8000, 1000, 1_000_000);
        BUILDER.pop();

        BUILDER.comment("Illyrium Refinery").push("refinery");
        REFINERY_WATER = BUILDER.comment("Water per Pure Illyrium Dust, in millibuckets.").defineInRange("waterPerDust", 500, 0, 100_000);
        REFINERY_TICKS = BUILDER.comment("Ticks per Pure Illyrium Dust.").defineInRange("ticksPerDust", 1800, 1, 1_000_000);
        REFINERY_TANK = BUILDER.comment("Water tank size in millibuckets.").defineInRange("waterTank", 8000, 1000, 1_000_000);
        REFINERY_MODULE_CHANCE = BUILDER.comment("Chance of a second Pure Illyrium Dust per job for each Refining Yield Module fitted (up to three; 1 in 6 each makes 1 in 2 with three).")
                .defineInRange("secondDustChancePerModule", 1.0 / 6.0, 0.0, 1.0 / 3.0);
        FILTER_USES = BUILDER.comment("Pure Illyrium Dust a filter can refine before it is used up: Iron, Diamond, Netherite, Illyrium.")
                .defineList("filterUses", List.of(5, 20, 100, 1000), BSPConfig::isPositiveInt);
        BUILDER.pop();

        BUILDER.comment("Totem Forge (multiblock): melts a bill of metals into its tanks, then pours a totem into the mould.").push("totem_forge");
        TFORGE_BILL = BUILDER.comment("The metal one totem takes: \"item=ingots\", or \"#tag=ingots\" for any item of a tag (1 to 99999 ingots). 90 mB of molten metal is one ingot.",
                        "Molten Tetrium, Magnatite and Illyrium can also be piped into the Metal Intake.",
                        "A line whose tag no item carries (a pack without that mod) is left out. Metal already in a forge for a line you remove is lost at its next pour.")
                .defineList("bill", List.of("bsp_core:tetrium_ingot=128", "bsp_core:magnatite_ingot=32", "bsp_core:charged_magnatite_ingot=8", "bsp_core:illyrium_ingot=12",
                        "#forge:ingots/allthemodium=32", "#forge:ingots/vibranium=16", "#forge:ingots/unobtainium=8", "minecraft:netherite_ingot=2"),
                        o -> o instanceof String str && str.matches("#?[a-z0-9_.-]+:[a-z0-9_/.-]+=[0-9]{1,5}"));
        TFORGE_TICKS_PER_INGOT = BUILDER.comment("Ticks to melt one ingot (an RF upgrade speeds it as on the other machines).").defineInRange("ticksPerIngot", 40, 1, 100_000);
        TFORGE_LAVA_PER_INGOT = BUILDER.comment("Lava burned per ingot melted, in millibuckets.").defineInRange("lavaPerIngot", 25, 0, 100_000);
        TFORGE_LAVA_TANK = BUILDER.comment("Lava tank size in millibuckets (at most 32,000, so the screen's gauge can show it).").defineInRange("lavaTank", 8000, 1000, 32_000);
        TFORGE_POUR_SECONDS = BUILDER.comment("Seconds the pour takes, once started.").defineInRange("pourSeconds", 30, 1, 3600);
        TFORGE_FREE_SET_HOURS = BUILDER.comment("Real hours a totem takes to set when the player who poured it owned no totem (owner: 5 days).")
                .defineInRange("freeSetHours", 120, 0, 100_000);
        TFORGE_PAID_SET_HOURS = BUILDER.comment("Real hours a totem takes to set when the player who poured it already owned one and paid coins (owner: 15 days).")
                .defineInRange("paidSetHours", 360, 0, 100_000);
        TFORGE_COINS_PER_TOTEM = BUILDER.comment("Shatter Coins a player pays to start a pour, for each totem they already own.").defineInRange("coinsPerOwnedTotem", 4, 0, 10_000);
        TFORGE_COIN_TIER = BUILDER.comment("The coin tier the pour is paid in: copper, gold, diamond, netherite or illyrium.").define("coinTier", "illyrium");
        TFORGE_STEAL_SECONDS = BUILDER.comment("Seconds another player must stay by a forge to steal a totem that has set (the radius and grace are the totem steal's).")
                .defineInRange("stealSeconds", 150, 1, 3600);
        BUILDER.pop();

        BUILDER.comment("Crushing an ingot with a pickaxe on a crafting table, for packs without a crusher").push("hand_crushing");
        CRUSH_TETRIUM_CHANCE = BUILDER.comment("Chance a Tetrium Ingot becomes Tetrium Dust.").defineInRange("tetriumDustChance", 1.0 / 3.0, 0.0, 1.0);
        CRUSH_TETRIUM_NUGGETS = BUILDER.comment("Tetrium Nuggets returned when it does not.").defineInRange("tetriumNuggetsOnFail", 3, 0, 64);
        CRUSH_DIRTY_CHANCE = BUILDER.comment("Chance a Dirty Illyrium Ingot becomes Dirty Illyrium Dust.").defineInRange("dirtyIllyriumDustChance", 0.25, 0.0, 1.0);
        CRUSH_DIRTY_NUGGETS = BUILDER.comment("Dirty Illyrium Nuggets returned when it does not. Nine craft back into a Dirty Illyrium Ingot.")
                .defineInRange("dirtyIllyriumNuggetsOnFail", 3, 0, 64);
        BUILDER.pop();

        BUILDER.comment("Storage blocks: nine ingots, raw ores or by-products in one block").push("storage_blocks");
        MAGNATITE_BLOCK_PULL_RANGE = BUILDER.comment("A Block of Magnatite slowly pulls dropped items within this many blocks towards it. 0 turns the pull off.")
                .defineInRange("magnatitePullRange", 5, 0, 16);
        BUILDER.pop();

        BUILDER.comment("Totem Compass").push("compass");
        COMPASS_SECONDS_PER_COIN = BUILDER.comment("Seconds of rival-totem tracking a Copper, Gold, Diamond, Netherite, Illyrium coin adds.")
                .defineList("secondsPerCoin", List.of(1, 5, 10, 30, 60), BSPConfig::isPositiveInt);
        COMPASS_COOLDOWN = BUILDER.comment("Cooldown in seconds after tracking ends.").defineInRange("cooldownSeconds", 600, 0, 86400);
        COMPASS_MIN_COOLDOWN = BUILDER.comment("Shortest cooldown reachable with upgrades.").defineInRange("minCooldownSeconds", 180, 0, 86400);
        COMPASS_COOLDOWN_STEP = BUILDER.comment("Seconds removed from the cooldown per upgrade level.").defineInRange("cooldownStepSeconds", 60, 1, 86400);
        COMPASS_UPGRADE_COSTS = BUILDER.comment("How many coins each cooldown upgrade level costs. The kind of coin is set in cooldownUpgradeCoinTiers.")
                .defineList("cooldownUpgradeCoins", List.of(4, 4, 4, 4, 2, 4, 8), BSPConfig::isPositiveInt);
        COMPASS_UPGRADE_TIERS = BUILDER.comment("Which Shatter Coin each cooldown upgrade level is paid in: copper, gold, diamond, netherite or illyrium.",
                        "One entry per level, matching cooldownUpgradeCoins. A short list repeats its last entry.")
                .defineList("cooldownUpgradeCoinTiers", List.of("copper", "gold", "diamond", "netherite", "illyrium", "illyrium", "illyrium"),
                        o -> o instanceof String str && java.util.Arrays.stream(com.mrgregles.bsp_core.coin.CoinTier.values()).anyMatch(t -> t.key.equals(str)));
        COMPASS_RANGE_ACROSS = BUILDER.comment("How far across (blocks, any direction on the ground) a rival-tracking compass finds totems: the first entry with no",
                        "upgrade, then one entry per Across upgrade level. Your own totems are found at any distance.")
                .defineList("rangeAcross", List.of(100, 250, 500, 900, 1400, 1900, 2500), BSPConfig::isPositiveInt);
        COMPASS_RANGE_UP_DOWN = BUILDER.comment("How far up or down (blocks) from the holder a rival-tracking compass finds totems: the first entry with no upgrade,",
                        "then one entry per Up or down upgrade level.")
                .defineList("rangeUpDown", List.of(10, 20, 35, 55, 80, 110, 150), BSPConfig::isPositiveInt);
        COMPASS_RANGE_COSTS = BUILDER.comment("How many coins each range upgrade level costs, for Across and Up or down alike. The kind of coin is set in",
                        "rangeUpgradeCoinTiers. The number of levels is the shortest of this list and the two range lists (less their first entry).")
                .defineList("rangeUpgradeCoins", List.of(10, 10, 10, 10, 20, 40), BSPConfig::isPositiveInt);
        COMPASS_RANGE_TIERS = BUILDER.comment("Which Shatter Coin each range upgrade level is paid in: copper, gold, diamond, netherite or illyrium.",
                        "One entry per level, matching rangeUpgradeCoins. A short list repeats its last entry.")
                .defineList("rangeUpgradeCoinTiers", List.of("copper", "gold", "diamond", "netherite", "illyrium", "illyrium"),
                        o -> o instanceof String str && java.util.Arrays.stream(com.mrgregles.bsp_core.coin.CoinTier.values()).anyMatch(t -> t.key.equals(str)));
        BUILDER.pop();

        BUILDER.comment("Compass Tuner: the block that keeps the compass upgrades and tunes compasses to them.").push("compassTuner");
        TUNER_MAX = BUILDER.comment("Most Compass Tuners a player may have placed at once. Only the owner and their team can mine one.")
                .defineInRange("maxPerPlayer", 1, 1, 100);
        TUNER_ENERGY_CAPACITY = BUILDER.comment("FE a tuner holds.").defineInRange("energyCapacity", 200_000, 1_000, 100_000_000);
        TUNER_FE_PER_TICK = BUILDER.comment("FE per tick a tuner draws while it tunes, before Wave Plasma speeds it up (the draw rises with the speed).")
                .defineInRange("fePerTick", 100, 0, 1_000_000);
        TUNER_MINUTES = BUILDER.comment("Minutes one tune takes: the first entry with no Tune speed upgrade, then one entry per level. Wave Plasma divides it further.")
                .defineList("tuneMinutes", List.of(120, 90, 60, 45, 30), BSPConfig::isPositiveInt);
        TUNER_SPEED_COSTS = BUILDER.comment("How many coins each Tune speed level costs. The kind of coin is set in speedUpgradeCoinTiers.",
                        "The number of levels is the shortest of this list and tuneMinutes less its first entry.")
                .defineList("speedUpgradeCoins", List.of(10, 10, 10, 20), BSPConfig::isPositiveInt);
        TUNER_SPEED_TIERS = BUILDER.comment("Which Shatter Coin each Tune speed level is paid in: copper, gold, diamond, netherite or illyrium.",
                        "One entry per level, matching speedUpgradeCoins. A short list repeats its last entry.")
                .defineList("speedUpgradeCoinTiers", List.of("gold", "diamond", "netherite", "illyrium"),
                        o -> o instanceof String str && java.util.Arrays.stream(com.mrgregles.bsp_core.coin.CoinTier.values()).anyMatch(t -> t.key.equals(str)));
        TUNER_MATERIALS = BUILDER.comment("What one tune uses, taken when it finishes: up to four entries, each an item id or a #tag and how many,",
                        "for example \"minecraft:lapis_lazuli 16\" or \"#forge:dusts/redstone 16\". Each entry gets its own slot in the tuner.")
                .defineList("materials", List.of("minecraft:lapis_lazuli 16", "minecraft:quartz 16", "minecraft:redstone 16"),
                        o -> o instanceof String str && str.trim().matches("#?[a-z0-9_.-]+:[a-z0-9_./-]+( +[0-9]+)?"));
        BUILDER.pop();

        BUILDER.comment("Who may use BSP-Core's admin tools (admin block, Score Screen settings, season controls).").push("admin");
        ADMINS = BUILDER.comment("Player names with full control. If this list is empty, every server operator is an admin.")
                .defineListAllowEmpty(List.of("admins"), List::of, o -> o instanceof String);
        MODERATORS = BUILDER.comment("Player names who may open the admin panel to look, but cannot change or reset anything.",
                        "A moderator who also holds the LuckPerms permission bsp_core.admin.bank may refund bank rows and cancel market lots and requests on the Bank & Market page.")
                .defineListAllowEmpty(List.of("moderators"), List::of, o -> o instanceof String);
        BUILDER.pop();

        BUILDER.comment("The Magnetic Centrifuge. Lists have one entry for each number of stacked layers, 1 to 6.").push("centrifuge");
        CENT_SEPARATE_TICKS = BUILDER.comment("Ticks to separate one Magnatite Ore (20 ticks = 1 second).").defineInRange("separateTicks", 600, 1, 1_000_000);
        CENT_NUGGETS_MIN = BUILDER.comment("Fewest Magnatite Nuggets from one ore, by layers.").defineList("nuggetsMin", List.of(3, 3, 4, 5, 6, 7), BSPConfig::isPositiveInt);
        CENT_NUGGETS_MAX = BUILDER.comment("Most Magnatite Nuggets from one ore, by layers.").defineList("nuggetsMax", List.of(3, 4, 5, 6, 7, 9), BSPConfig::isPositiveInt);
        CENT_CHARGE_TICKS = BUILDER.comment("Ticks for one try at charging a Magnatite Ingot.").defineInRange("chargeTicks", 600, 1, 1_000_000);
        CENT_CHARGE_TICKS_FULL = BUILDER.comment("Ticks for one try with all six layers.").defineInRange("chargeTicksFullStack", 500, 1, 1_000_000);
        CENT_CHARGE_ODDS = BUILDER.comment("A try succeeds one time in this many, by layers.").defineList("chargeOdds", List.of(6, 5, 4, 3, 2, 2), BSPConfig::isPositiveInt);
        CENT_RF_SEPARATING = BUILDER.comment("RF per tick, per layer, while separating ore.").defineInRange("rfPerTickSeparating", 60, 0, 1_000_000);
        CENT_RF_CHARGING = BUILDER.comment("RF per tick, per layer, while charging.").defineInRange("rfPerTickCharging", 240, 0, 1_000_000);
        CENT_MAGNETISE_TICKS = BUILDER.comment("Ticks to magnetise one Resonance Crystal (with a Magnatite Nugget in the upgrade slot).").defineInRange("magnetiseTicks", 600, 1, 1_000_000);
        CENT_MAGNETISE_TICKS_FULL = BUILDER.comment("Ticks to magnetise with all six layers.").defineInRange("magnetiseTicksFullStack", 400, 1, 1_000_000);
        BUILDER.pop();

        BUILDER.comment("Totem radiation: how far away a tracking Totem Compass can see a totem. Harmless, and apart from Voltaic's radiation.",
                "A totem's radiation level is its tier steps plus every upgrade level it has bought.").push("totemRadiation");
        RADIATION_ENABLED = BUILDER.comment("When false every totem in a compass's reach is seen, as before totem radiation.").define("enabled", true);
        RADIATION_FULL_LEVEL = BUILDER.comment("The radiation level at which a totem is seen from maxSeenAt blocks.").defineInRange("fullLevel", 120, 1, 1000);
        RADIATION_MAX_SEEN = BUILDER.comment("How far away (blocks, straight line) a totem at fullLevel or above is seen.").defineInRange("maxSeenAt", 2500, 1, 100000);
        RADIATION_EXPONENT = BUILDER.comment("Seen-at distance = maxSeenAt x (level / fullLevel) ^ exponent. 2 follows the Stefan-Boltzmann law (power grows with",
                        "the fourth power of the level and spreads with the square of the distance).").defineInRange("exponent", 2.0, 0.25, 4.0);
        RADIATION_BLUR = BUILDER.comment("At the very edge of a totem's seen-at distance the needle points this far off the totem, as a share of the distance to it.",
                        "The error shrinks to nothing by half the seen-at distance. The spot's direction holds for a day (UTC).").defineInRange("blurFraction", 0.2, 0.0, 1.0);
        RADIATION_LAYER_CUT = BUILDER.comment("Share of the seen-at distance each layer of Totem Radiation Coating around a totem takes away.").defineInRange("layerCut", 0.2, 0.0, 0.9);
        RADIATION_MAX_LAYERS = BUILDER.comment("The most coated layers that count.").defineInRange("maxLayers", 4, 0, 16);
        RADIATION_CHECK_RADIUS = BUILDER.comment("How far from the totem (blocks) coated blocks count.").defineInRange("checkRadius", 32, 4, 64);
        RADIATION_CHECK_SECONDS = BUILDER.comment("How often a loaded totem counts its coated layers again.").defineInRange("checkSeconds", 30, 5, 3600);
        BUILDER.pop();

        BUILDER.comment("Decoy Totems: fake totems that mislead Totem Compasses.").push("decoy");
        DECOY_RANGES = BUILDER.comment("Blocks within which a rival-tracking compass is fooled, with 0, 1, 2 and 3 Range Coils fitted. Also editable in the admin panel.")
                .defineList("ranges", List.of(24, 40, 64, 96), BSPConfig::isPositiveInt);
        DECOY_RF = BUILDER.comment("RF per tick a decoy draws from its Decoy Power Base. Decoys are meant to be costly to run.").defineInRange("rfPerTick", 100, 0, 1_000_000);
        DECOY_MAX = BUILDER.comment("Most decoys a player may have placed at once.").defineInRange("maxPerPlayer", 5, 1, 100);
        DECOY_REPAIR_INGOTS = BUILDER.comment("Magnatite Ingots it costs the owner to repair a broken decoy.").defineInRange("repairIngots", 2, 0, 64);
        DECOY_EFFECT_SECONDS = BUILDER.comment("How long the Hex, Poison and Fatigue traps last.").defineInRange("effectSeconds", 30, 1, 3600);
        DECOY_BLAST_POWER = BUILDER.comment("Strength of the Blast trap (TNT is 4). It never breaks blocks.").defineInRange("blastPower", 3.0, 0.0, 16.0);
        DECOY_WARP_DISTANCE = BUILDER.comment("Furthest the Warp trap throws a thief, in blocks.").defineInRange("warpDistance", 30, 4, 256);
        BUILDER.pop();

        BUILDER.comment("Wave Plasma: the fluid a placed totem gives off, and the extractors, interfaces, cables, repeaters and projectors that carry it.").push("plasma");
        PLASMA_OUTPUT = BUILDER.comment("mB per tick a placed totem gives off with the Output upgrade at level 0 (none), 1, 2 ... Split evenly between the extractors stacked under it.")
                .defineList("outputPerLevel", List.of(100, 200, 350, 500, 750, 1000, 1500, 2000, 3000, 4500, 6000), BSPConfig::isPositiveInt);
        EXTRACTOR_TANK = BUILDER.comment("mB a Plasma Extractor keeps in reserve. On top of it the extractor holds one second of its flow, which the network takes each second.").defineInRange("extractorTank", 4000, 100, 1_000_000);
        INTERFACE_MAX = BUILDER.comment("Most Plasma Interface blocks that may join into one. Any more show a red seam and do nothing, so interfaces cannot be used as cables.").defineInRange("interfaceMax", 12, 1, 64);
        PROJECTOR_NEED = BUILDER.comment("mB per tick that must arrive at a Projector for it to project.").defineInRange("projectorNeed", 100, 1, 100_000);
        PROJECTOR_USE = BUILDER.comment("mB per tick a Projector burns from its base while projecting. Less than projectorNeed, so the base fills while fed and keeps the projector going for a while after a cut.").defineInRange("projectorUse", 20, 1, 100_000);
        VALVE_MAX = BUILDER.comment("Most mB per tick a Plasma Valve can be set to let through: the top of its dial.").defineInRange("valveMax", 1000, 10, 1_000_000);
        PROJECTOR_TANK = BUILDER.comment("mB a Projector Base holds for the projector on it: it fills from the cable and the projector draws from it, so it runs on for a while after a cut.").defineInRange("projectorTank", 5000, 100, 1_000_000);
        PROJECTOR_CHANNELS = BUILDER.comment("How many powers a Projector receives at once. A fitted Channel Expander adds one.").defineInRange("channels", 2, 1, 7);
        REPEATER_PRESSURE = BUILDER.comment("Share of the plasma that passes each Plasma Repeater (0.9 = a tenth is lost at every repeater). Power levels also drop one per repeater when two or more are received.")
                .defineInRange("repeaterPressure", 0.9, 0.1, 1.0);
        CHARGER_TANK = BUILDER.comment("mB a Battery Charger holds while waiting to pour into the item in it.").defineInRange("chargerTank", 4000, 100, 1_000_000);
        BATTERY_FEED = BUILDER.comment("mB per tick a Plasma Battery on an extractor stack gives, split between the stack like a totem's output.").defineInRange("batteryFeed", 100, 1, 100_000);
        EMITTER_DRAW = BUILDER.comment("mB per tick a Wave Emitter draws from its Power Cell while switched on in the offhand.").defineInRange("emitterDraw", 20, 0, 100_000);
        BATTERY_CAPACITY = BUILDER.comment("mB a Plasma Battery holds, tiers I to IV.").defineList("batteryCapacity", List.of(40_000, 200_000, 1_000_000, 5_000_000), BSPConfig::isPositiveInt);
        BATTERY_POWERS = BUILDER.comment("Powers a Plasma Battery may hold, tiers I to IV (0 = plasma only).").defineList("batteryPowers", List.of(0, 2, 3, 4), o -> o instanceof Integer i && i >= 0);
        CELL_CAPACITY = BUILDER.comment("mB a Power Cell holds, tiers I to III.").defineList("cellCapacity", List.of(8_000, 24_000, 60_000), BSPConfig::isPositiveInt);
        CELL_POWERS = BUILDER.comment("Powers a Power Cell may hold, tiers I to III.").defineList("cellPowers", List.of(1, 2, 3), BSPConfig::isPositiveInt);
        CABLE_REACH = BUILDER.comment("The longest run each cable carries at full pressure: Tetrium Core, Magnatite Core, Illyrium Core, Charged Illyrium Core. A repeater starts a fresh run.")
                .defineList("cableReach", List.of(15, 25, 40, 80), BSPConfig::isPositiveInt);
        CABLE_THROUGHPUT = BUILDER.comment("Most mB per tick each cable kind carries: Tetrium Core, Magnatite Core, Illyrium Core, Charged Illyrium Core. A run is held to its weakest cable.")
                .defineList("cableThroughput", List.of(250, 500, 1000, 1000), BSPConfig::isPositiveInt);
        TANK_PER_BLOCK = BUILDER.comment("mB each block of a Plasma Tank's shell holds (casing, glass and ports alike).").defineInRange("tankPerBlock", 2_500_000, 1000, 100_000_000);
        TANK_MAX = BUILDER.comment("Longest side of a Plasma Tank, in blocks (the shortest is 3).").defineInRange("tankMax", 12, 3, 32);
        INTERFACE_SIDE_MAX = BUILDER.comment("Most mB per tick one face of a Plasma Interface sends into the run leaving it. More output needs more faces, so a big totem needs a bigger interface group.")
                .defineInRange("interfaceSideMax", 1000, 10, 1_000_000);
        INJECTOR_RATES = BUILDER.comment("Plasma Injector speed curve: mB/t arriving at the injector, one point per entry, rising. The factor climbs in a straight line from x1 at 0 through each point and stays flat after the last.")
                .defineList("injectorRates", List.of(300, 500), BSPConfig::isPositiveInt);
        INJECTOR_FACTORS = BUILDER.comment("Speed factor of the machine at each of those points (2.0 = twice as fast).")
                .defineList("injectorFactors", List.of(2.0, 3.0), o -> o instanceof Number n && n.doubleValue() >= 1.0);
        INJECTOR_FOREIGN = BUILDER.comment("Whether an injector may speed up machines from other mods, by ticking them extra. BSP-Core's own machines are always sped up.")
                .define("injectorForeign", true);
        INJECTOR_BLACKLIST = BUILDER.comment("Blocks an injector must not tick extra (registry names, e.g. \"mekanism:digital_miner\").")
                .defineListAllowEmpty(List.of("injectorBlacklist"), List::of, o -> o instanceof String);
        ACCELERATOR_LINKS = BUILDER.comment("Links a Plasma Accelerator holds with no Link Expander fitted (one Decelerator per link).").defineInRange("acceleratorLinks", 1, 1, 16);
        LINK_EXPANDER_MAX = BUILDER.comment("Most Link Expanders one Accelerator Intake takes; each adds one link.").defineInRange("linkExpanderMax", 2, 0, 16);
        ACCELERATOR_MAX = BUILDER.comment("Most mB per tick a Plasma Accelerator takes in over every run feeding it; each run gives a face's worth at most.").defineInRange("acceleratorMax", 3000, 10, 1_000_000);
        ACCELERATOR_RF = BUILDER.comment("RF per tick a Plasma Accelerator burns while any link is delivering.").defineInRange("acceleratorRfPerTick", 1000, 0, 1_000_000);
        DECELERATOR_RF = BUILDER.comment("RF per tick a Plasma Decelerator burns while receiving.").defineInRange("deceleratorRfPerTick", 100, 0, 1_000_000);
        LINK_RF_CAPACITY = BUILDER.comment("RF an Accelerator Intake or a Decelerator Core holds.").defineInRange("linkRfCapacity", 200_000, 1000, Integer.MAX_VALUE);
        LINK_WAKE = BUILDER.comment("Whether the WAKE key on an Accelerator's Worlds board may wake sleeping far sides. An accelerator never loads a far chunk by itself: a far side runs only while its chunk ticks for another reason (a player near it, a totem's Anchor).",
                        "On: a press asks each sleeping far chunk to load in the background for five seconds, at most once a minute per accelerator, and only in a world whose machines are running (a player in it, or chunks held by a totem's Anchor), so a projector there can take up its Anchor again. Off (the default): the key only says waking is off.")
                .define("linkWake", false);
        LINK_LOSS = BUILDER.comment("Share of the plasma lost on every hop through a link (0 = none).").defineInRange("linkLoss", 0.0, 0.0, 0.99);
        LINK_DIMENSION_BLACKLIST = BUILDER.comment("Worlds a plasma link may not start or end in (dimension ids, e.g. \"minecraft:the_end\").")
                .defineListAllowEmpty(List.of("linkDimensionBlacklist"), List::of, o -> o instanceof String);
        BUILDER.pop();

        BUILDER.comment("The Coin Vault: a safe for Shatter Coins. Vault blocks of one owner that touch join into one vault of up to 3 x 3 x 3.").push("vault");
        VAULT_LOCKPICK_SECONDS = BUILDER.comment("Seconds a player without access needs to pick the lock of a vault with no lock upgrade.")
                .defineInRange("lockpickSeconds", 120, 5, 3600);
        VAULT_LOCK_LEVEL_SECONDS = BUILDER.comment("Extra seconds each lock level (up to 3) adds to that.").defineInRange("lockpickSecondsPerLockLevel", 60, 0, 3600);
        VAULT_LOCKPICK_RADIUS = BUILDER.comment("The thief must stay within this many blocks of the vault while picking.").defineInRange("lockpickRadius", 4, 1, 32);
        VAULT_LOCKPICK_SHARE = BUILDER.comment("Share of the coins in the vault a successful pick takes. Which coins is random.").defineInRange("lockpickShare", 0.25, 0.0, 1.0);
        VAULT_ILLYRIUM_SAFE = BUILDER.comment("No Illyrium coins are taken while the vault holds this many or fewer.").defineInRange("illyriumSafeCount", 3, 0, 10000);
        VAULT_LOCK_COINS = BUILDER.comment("Coins lock level 1, 2, 3 costs. Level 1 is paid in Gold coins, 2 in Diamond, 3 in Netherite.")
                .defineList("lockCoins", List.of(4, 4, 4), BSPConfig::isPositiveInt);
        VAULT_ALARM_COINS = BUILDER.comment("Gold coins the Alarm costs. It warns everyone with access when someone starts picking the lock.")
                .defineInRange("alarmCoins", 4, 1, 64);
        VAULT_INTRUDER_BREAK_SECONDS = BUILDER.comment("Seconds anyone but the owner needs to mine a vault block, with any tool. They get no coins: those are kept for the owner.",
                        "Keep this short: a vault must never be a way to wall a totem in.")
                .defineInRange("intruderBreakSeconds", 30, 1, 600);
        VAULT_MAX_BLOCKS = BUILDER.comment("Most vault blocks one player may own on this server. 27 is one full 3 x 3 x 3 vault.").defineInRange("maxBlocksPerPlayer", 27, 1, 1000);
        BUILDER.comment("Interest, worked out on everything a player keeps in all their vaults on this server together. It builds up while they are offline too,",
                "stops at the cap, and has to be redeemed at a vault. The more coin value is stored, the higher the multiplier on every rate below.").push("interest");
        VAULT_INTEREST_UNIT = BUILDER.comment("The amount of stored coin value the XP and Tetrium rates below are paid for (Copper 1, Gold 2, Diamond 4, Netherite 8, Illyrium 16 by default).")
                .defineInRange("coinValuePerUnit", 10, 1, 1000000);
        VAULT_XP_RATE = BUILDER.comment("XP levels earned per day for every coinValuePerUnit of coin value stored, before the multiplier.")
                .defineInRange("xpLevelsPerDayPerUnit", 1.0, 0.0, 1000.0);
        VAULT_TETRIUM_RATE = BUILDER.comment("Tetrium Ingots earned per day for every coinValuePerUnit of coin value stored, before the multiplier.").defineInRange("tetriumPerDayPerUnit", 3.0, 0.0, 1000.0);
        VAULT_STEP_VALUES = BUILDER.comment("Stored coin value at which the multiplier steps up, lowest first. Below the first step the multiplier is 1.")
                .defineList("stepValues", List.of(32, 128, 512), BSPConfig::isPositiveInt);
        VAULT_STEP_MULTIPLIERS = BUILDER.comment("The multiplier from each step in stepValues on (the same count, in the same order). It applies to XP, Tetrium and Illyrium.")
                .defineList("stepMultipliers", List.of(1.5, 2.0, 3.0), o -> o instanceof Number n && n.doubleValue() >= 0);
        VAULT_MAX_XP_PER_DAY = BUILDER.comment("Most XP levels earned in a day, however much is stored. 0 for no limit.").defineInRange("maxXpLevelsPerDay", 100.0, 0.0, 1000000.0);
        VAULT_MAX_TETRIUM_PER_DAY = BUILDER.comment("Most Tetrium Ingots earned in a day, however much is stored. 0 for no limit.").defineInRange("maxTetriumPerDay", 384.0, 0.0, 1000000.0);
        VAULT_CAP_DAYS = BUILDER.comment("Unredeemed XP, Tetrium and Illyrium stop building up at this many days' worth.").defineInRange("capDays", 3.0, 0.1, 365.0);
        VAULT_ILLYRIUM_VALUE_PER_INGOT = BUILDER.comment("Netherite and Illyrium coin value stored that earns one Illyrium Ingot a day, before the multiplier. 0 pays only the allowance below.")
                .defineInRange("illyriumValuePerIngot", 32, 0, 1000000);
        VAULT_MAX_ILLYRIUM_PER_DAY = BUILDER.comment("Most Illyrium Ingots earned in a day, however much is stored. 0 for no limit.").defineInRange("maxIllyriumPerDay", 4.0, 0.0, 10000.0);
        VAULT_ILLYRIUM_PER_PERIOD = BUILDER.comment("The least Illyrium a player earns while the vaults hold at least one Netherite or Illyrium coin: this many ingots per period.")
                .defineInRange("illyriumIngotsPerPeriod", 2, 0, 64);
        VAULT_ILLYRIUM_PERIOD_DAYS = BUILDER.comment("Length of that period in days.").defineInRange("illyriumPeriodDays", 3.0, 0.1, 365.0);
        VAULT_RATES_MOVED = BUILDER.comment("Set by the mod the first time it loads this file: a coinValuePerUnit of 50 and a tetriumPerDayPerUnit of 0.5 (the old defaults) are moved to 10 and 3 once.",
                "Leave it as it is; values set after that are kept.").define("ratesMoved", false);
        BUILDER.pop();
        BUILDER.comment("Prize rolls: a random item from the vault prize table (edited in the admin panel), paid when the player presses Redeem.",
                "On a network one server pays them, and the coin value counts every server's vaults.").push("prizes");
        VAULT_PRIZE_HOURS = BUILDER.comment("Real-time hours for one prize roll, online or offline. 0 turns prize rolls off.").defineInRange("hoursPerRoll", 12.0, 0.0, 8760.0);
        VAULT_PRIZE_MIN_VALUE = BUILDER.comment("Coin value a player must keep in Coin Vaults (all servers together) for rolls to build up. Time spent under it earns none.")
                .defineInRange("minimumCoinValue", 32, 0, 1000000);
        VAULT_PRIZE_MAX_WAITING = BUILDER.comment("Most rolls that wait to be redeemed; no more build up until some are.").defineInRange("maxWaiting", 6, 1, 1000);
        VAULT_PRIZE_RARE_WEIGHT = BUILDER.comment("A prize whose weight is this or less is rare: winning it plays the level-up sound and says the odds in chat. 0 for none.")
                .defineInRange("rareWeight", 5, 0, 1000000);
        BUILDER.pop();
        BUILDER.pop();

        BUILDER.comment("The leaderboard. A player's score is the sum of the tier points of every totem they own.").push("scoring");
        SCORE_TIER_POINTS = BUILDER.comment("Points a totem is worth at tier I, II, III, IV, V.")
                .defineList("tierPoints", List.of(1, 2, 4, 7, 10), BSPConfig::isPositiveInt);
        SCORE_REFRESH_SECONDS = BUILDER.comment("How often the leaderboard is rebuilt and sent to players. On a single server a change also shows within a second.",
                        "On a network this is how often the shared database is read.")
                .defineInRange("refreshSeconds", 30, 5, 3600);
        SCORE_SERVER_TIMEOUT_MINUTES = BUILDER.comment("On a network: the totems another server listed stop counting on the board (and in the admin panel) when that server",
                        "has not refreshed its rows for this many minutes: it stopped, crashed, was renamed or left the network. They count again",
                        "at its next refresh once it is back. Rows nobody has refreshed for 7 days are deleted.")
                .defineInRange("serverTimeoutMinutes", 30, 2, 10080);
        SCORE_LEDGER_SWEEP = BUILDER.comment("Placed totems in chunks nobody has loaded are checked against the world in turn: this many a minute have their chunk",
                        "loaded and are forgotten if no totem stands there (a region reset, a deleted chunk). 0 turns the sweep off; loaded",
                        "chunks are always checked once a minute, and /bsp totem check checks them all at once.")
                .defineInRange("ledgerSweepPerMinute", 4, 0, 200);
        BUILDER.pop();

        BUILDER.comment("Where BSP-Core keeps its records.",
                        "\"local\": in this world only. Nothing to set up; right for a single server.",
                        "\"mysql\": also in a MySQL or MariaDB database shared by every server of a network, so first-join totems and the",
                        "factory slice limit apply across the whole network. You provide the database and an account; BSP-Core only creates",
                        "its own tables in it. Put the database's address, user and password in config/bsp_core-network.toml (never in this file,",
                        "which is sent to every player who joins), run /bsp storage test, then /bsp storage migrate, then set mode to \"mysql\" and restart.")
               .push("storage");
        STORAGE_MODE = BUILDER.comment("\"local\" or \"mysql\".").define("mode", "local");
        STORAGE_SERVER_ID = BUILDER.comment("A short name for this server, different on every server of the network (for example \"hub\", \"survival-1\").")
                .define("serverId", "server-1");
        String moved = "Moved to config/bsp_core-network.toml. Leave as it is: a value set here is copied there at the next start and cleared here.";
        OLD_STORAGE_HOST = BUILDER.comment(moved).define("host", "localhost");
        OLD_STORAGE_PORT = BUILDER.comment(moved).defineInRange("port", 3306, 1, 65535);
        OLD_STORAGE_DATABASE = BUILDER.comment(moved).define("database", "bsp");
        OLD_STORAGE_USER = BUILDER.comment(moved).define("user", "bsp");
        OLD_STORAGE_PASSWORD = BUILDER.comment(moved).define("password", "");
        OLD_STORAGE_TABLE_PREFIX = BUILDER.comment(moved).define("tablePrefix", "bsp_");
        OLD_STORAGE_SSL = BUILDER.comment(moved).define("useSsl", false);
        STORAGE_NOTICE_SECONDS = BUILDER.comment("How often this server collects messages left for its players by other servers, such as \"your totem is being stolen\".",
                        "Lower is quicker to warn but asks the database more often.")
                .defineInRange("noticeSeconds", 3, 1, 60);
        STORAGE_DELIVER_ON_RESTORE = BUILDER.comment("With BSP-InventorySync installed, wait at login for its restore (its InventoryRestoredEvent) before stripping coins",
                        "from an older season, running the season check and handing over items owed to the player, since the restore replaces the inventory.",
                        "When false (or without that mod) this happens at login.")
                .define("deliverOnRestore", true);
        STORAGE_RESTORE_WAIT_SECONDS = BUILDER.comment("Longest wait for that restore, in seconds; after it the owed items are handed over anyway.")
                .defineInRange("restoreWaitSeconds", 30, 5, 300);
        BUILDER.comment("Redis, optional: with it, balance changes, deposit boxes, shop edits and messages reach the other servers at once",
                        "instead of at the next poll. Without it (or while it is down) everything still works through the database.")
               .push("redis");
        REDIS_ENABLED = BUILDER.comment("Connect to Redis when storage.mode is \"mysql\". Its address and password are in config/bsp_core-network.toml.").define("enabled", false);
        OLD_REDIS_HOST = BUILDER.comment(moved).define("host", "localhost");
        OLD_REDIS_PORT = BUILDER.comment(moved).defineInRange("port", 6379, 1, 65535);
        OLD_REDIS_PASSWORD = BUILDER.comment(moved).define("password", "");
        OLD_REDIS_SSL = BUILDER.comment(moved).define("useSsl", false);
        OLD_REDIS_DB = BUILDER.comment(moved).defineInRange("db", 0, 0, 15);
        REDIS_CHANNEL = BUILDER.comment("Pub/sub channel every server of the network listens on.").define("channel", "bsp_core");
        BUILDER.pop();
        BUILDER.pop();

        BUILDER.comment("The bank: every player's account of Shatter Pieces (the everyday money, never an item) and the coins they keep in the bank.",
                        "One account per player; on a network the database holds it and every server shows the same balance.")
               .push("bank");
        BANK_PIECES_PER_COPPER = BUILDER.comment("Pieces one Copper Shatter Coin turns into at a bank. Gold, Diamond, Netherite and Illyrium follow coins.values (x2, x4, x8, x16 by default).",
                        "Converting is one way: pieces never turn back into coins.")
                .defineInRange("piecesPerCopperCoin", 1000, 1, 1000000);
        BANK_STARTING_PIECES = BUILDER.comment("Pieces a player is given the first time they join the network (once, whichever server they join).").defineInRange("startingPieces", 500, 0, 1000000000);
        BANK_DAILY_REWARD = BUILDER.comment("Pieces every player is given once a day: at their first login of the day on any server of the network, or at midnight to everyone online then.",
                        "Days run midnight to midnight on the shop clock (shop.timeZone). 0 for none.")
                .defineInRange("dailyRewardPieces", 50, 0, 1000000000);
        BANK_PAY_CONFIRM = BUILDER.comment("Paying another player this many pieces or more asks for a confirmation first.").defineInRange("payConfirmPieces", 1000, 0, 1000000000);
        BANK_LOG_DAYS = BUILDER.comment("Days a player's transaction log is kept.").defineInRange("logDays", 90, 1, 3650);
        BANK_LOG_ENTRIES = BUILDER.comment("Most log entries kept per player on this server (the newest stay).").defineInRange("logEntries", 500, 10, 100000);
        BANK_COIN_MARKUP_PERCENT = BUILDER.comment("When a shop sells a Shatter Coin for pieces, its price is the conversion value plus this percentage.").defineInRange("coinSaleMarkupPercent", 25, 0, 10000);
        BANK_REMOTE_UNLOCK_COINS = BUILDER.comment("How many Shatter Coins of remoteUnlockTier a player pays once to unlock the Shopping Network on their Portable Banker.",
                        "Taken from the inventory; admins can clear everyone's access at a season end with /bsp bank remote reset.")
                .defineInRange("remoteUnlockCoins", 12, 1, 10000);
        BANK_REMOTE_UNLOCK_TIER = BUILDER.comment("The coin tier the unlock is paid in: copper, gold, diamond, netherite or illyrium.").define("remoteUnlockTier", "netherite");
        BANK_MARKET_UNLOCK_COINS = BUILDER.comment("How many Shatter Coins of marketUnlockTier a player pays once to unlock the market (browse, buy, list, collect) on their Portable Banker.",
                        "Its own unlock, apart from the Shopping Network; taken from the inventory and cleared with it by /bsp bank remote reset.")
                .defineInRange("marketUnlockCoins", 12, 1, 10000);
        BANK_MARKET_UNLOCK_TIER = BUILDER.comment("The coin tier the market unlock is paid in: copper, gold, diamond, netherite or illyrium.").define("marketUnlockTier", "netherite");
        BUILDER.comment("Safety deposit boxes: one per player for the whole network, rented by the day, 6 slots at first and 3 more per purchase up to 18.",
                        "Coins pay at their conversion value; any overpayment is credited as pieces.").push("box");
        BOX_RENT_PER_DAY = BUILDER.comment("Pieces one day of rent costs.").defineInRange("rentPiecesPerDay", 50, 0, 1000000);
        BOX_SLOT_STEP_PIECES = BUILDER.comment("Pieces three more slots cost.").defineInRange("slotStepPieces", 2000, 0, 100000000);
        BOX_FEE_PER_DAY = BUILDER.comment("Holding fee in pieces for every day a box was left with its rent run out, charged on top of the new rent when it is opened again.")
                .defineInRange("holdingFeePiecesPerDay", 150, 0, 1000000);
        BOX_MAX_DAYS = BUILDER.comment("Most days of rent a box may hold ahead.").defineInRange("maxDaysAhead", 365, 1, 3650);
        BUILDER.pop();
        BUILDER.pop();

        BUILDER.comment("The marketplace: lots players list at a Trade Post for pieces, bought whole by anyone on the network.",
                        "The seller pays the tax when listing (kept if the lot is cancelled or runs out); the buyer pays the price plus the tax.",
                        "Buy orders: a player asks for an item at a price apiece, paid up front; sellers fill them from their inventory, less the tax.",
                        "Every tax goes into the lottery pot (/bsp market pot).").push("market");
        MARKET_MAX_STACKS = BUILDER.comment("Most stacks in one lot (the Trade Post's SELL page and lot page hold 9).").defineInRange("maxStacks", 9, 1, 9);
        MARKET_MAX_LOTS = BUILDER.comment("Most lots one player may have listed at once.").defineInRange("maxLotsPerPlayer", 10, 1, 200);
        MARKET_MAX_ORDERS = BUILDER.comment("Most buy orders one player may have open at once. Each asks for at most maxStacks stacks of one item; it lasts listingDays.")
                .defineInRange("maxOrdersPerPlayer", 10, 1, 200);
        MARKET_DAYS = BUILDER.comment("Days a lot stays listed (then its items wait in the seller's Collect box) and a buy order stays open (then what is not spent goes back to the buyer).").defineInRange("listingDays", 7, 1, 90);
        MARKET_TAX_PERCENT = BUILDER.comment("Tax on the price, in percent, paid by the seller when listing and again by the buyer, and by a seller on what a buy order pays them. Rounded up; 0 for none.")
                .defineInRange("taxPercent", 5, 0, 50);
        MARKET_REFUSED = BUILDER.comment("Items that cannot be listed, traded or ordered, as item ids (\"minecraft:elytra\") or item tags (\"#forge:shulker_boxes\").",
                        "Shatter Totems and Totem Cores are always refused, also inside shulker boxes and bundles.")
                .defineListAllowEmpty("refusedItems", List.of(), o -> o instanceof String);
        BUILDER.pop();

        BUILDER.comment("Bounties: prices players put on other players' heads at a Bounty Board, paid to a hunter who accepted and then kills the target.",
                        "The placer pays market.taxPercent of the reward and bonus into the lottery pot. Staff and players under new-player protection cannot be targets.").push("bounty");
        BOUNTY_MAX_DAYS = BUILDER.comment("Longest a bounty may run, in days (the shortest is an hour). Unclaimed, the reward and bonus go back to the placer.").defineInRange("maxDays", 30, 1, 90);
        BOUNTY_MIN_PIECES = BUILDER.comment("Smallest reward in pieces (a coin reward is at least one coin).").defineInRange("minPieces", 1000, 1, 1_000_000_000);
        BOUNTY_MAX_OPEN = BUILDER.comment("Most open bounties one player may have placed at once.").defineInRange("maxOpenPerPlayer", 5, 1, 100);
        BOUNTY_MAX_ACCEPTED = BUILDER.comment("Most open bounties one hunter may have accepted at once.").defineInRange("maxAcceptedPerHunter", 5, 1, 100);
        BOUNTY_NOTES_MAX = BUILDER.comment("Most characters in a bounty's notes for hunters.").defineInRange("notesMax", 256, 0, 1000);
        BUILDER.pop();

        BUILDER.comment("Shops.").push("shop");
        DISPLAY_SECONDS = BUILDER.comment("Seconds a Stall Display shows each item before moving to the next.").defineInRange("displaySeconds", 4, 1, 600);
        SHOP_LOTTERY_PERCENT = BUILDER.comment("Percent of what players pay for shop items, in pieces or coins, that goes into the lottery pot (/bsp market pot). Rounded down; the rest leaves the economy. 0 for none.")
                .defineInRange("lotteryPercent", 50, 0, 100);
        SHOP_TIME_ZONE = BUILDER.comment("The time zone fixed refill times (\"day 00:00\", \"monday 00:00\") are read in, such as Europe/London or UTC. Empty uses the server machine's own.",
                "Set it the same on every server of a network.").define("timeZone", "");
        BUILDER.pop();

        BUILDER.comment("Chunk loading: the totem's Anchor and Survey upgrades.").push("chunks");
        CHUNKS_ENABLED = BUILDER.comment("Master switch. When false no chunk is kept loaded by a totem or projector; choices players have made are kept.").define("enabled", true);
        CHUNKS_PER_LEVEL = BUILDER.comment("Chunks a totem keeps loaded at Anchor level 1, 2 and 3. The totem's own chunk is always one of them.",
                        "A player's second and later totems count as level 1 whatever they have bought.")
                .defineList("chunksPerLevel", List.of(1, 3, 6), BSPConfig::isPositiveInt);
        CHUNK_RANGE = BUILDER.comment("How many chunks either side of the totem (or projector) may be picked, with Survey at level 0, 1 and 2. 1 is a 3 x 3 square, 3 is 7 x 7 (the most).")
                .defineList("rangePerLevel", List.of(1, 2, 3), BSPConfig::isPositiveInt);
        CHUNKS_OWNER_ONLINE = BUILDER.comment("When true a totem's chunks are only kept loaded while its owner is online. Also a switch in the admin panel.").define("ownerMustBeOnline", false);
        CHUNKS_MAX_PER_PLAYER = BUILDER.comment("Most chunks one player may keep loaded across all their totems. 0 means no limit beyond the upgrades.").defineInRange("maxPerPlayer", 0, 0, 10_000);
        BUILDER.pop();

        BUILDER.comment("A Velocity proxy in front of this server (BSP-Velocity Additions).").push("proxy");
        PROXY_RELAY_CHAT = BUILDER.comment("When true, every public chat line that passed this server's listeners is sent to the proxy as a plugin message on bsp_core:proxy,",
                        "so the proxy can show it to players on the other servers. Team chat and chat a mod blocked are never sent. Off without a proxy.")
                .define("relayChat", false);
        BUILDER.pop();

        BUILDER.comment("Teams: players who share full access to each other's totems.").push("team");
        TEAM_ENABLED = BUILDER.comment("Master switch. When false nobody can make or join a team; teams that exist keep their names but give no access.").define("enabled", true);
        TEAM_MAX_MEMBERS = BUILDER.comment("Most players in one team, the leader included. An invite that is waiting holds a seat.").defineInRange("maxMembers", 5, 1, 100);
        TEAM_UPGRADE_SURCHARGE = BUILDER.comment("Extra cost of totem tier raises and upgrades, in percent, for each member of the totem owner's team after the first",
                        "(a team of 4 pays 3 x this). Paid in Shatter Pieces from the buyer's bank: the price's copper value x bank.piecesPerCopper x the percent.",
                        "Compass upgrades do not pay it. 0 turns it off.")
                .defineInRange("upgradeSurchargePercent", 6, 0, 100);
        TEAM_MEMBERS_INVITE = BUILDER.comment("When true every member may invite; when false only the leader.").define("membersInvite", true);
        TEAM_INVITE_SECONDS = BUILDER.comment("How long an invite waits for an answer.").defineInRange("inviteSeconds", 60, 5, 3600);
        TEAM_HISTORY_SIZE = BUILDER.comment("How many lines the team's board keeps.").defineInRange("historySize", 50, 0, 1000);
        TEAM_CHAT_TAG = BUILDER.comment("When true a member's lines in global chat carry the team's name in its colour. Off by default so a permissions mod's prefixes stay as they are.").define("chatTag", false);
        TEAM_TEAMMATES_STEAL = BUILDER.comment("When true a member may steal a teammate's totem; when false the steal is refused.").define("teammatesSteal", false);
        TEAM_COMPASS_IGNORES = BUILDER.comment("When true the Totem Compass does not count teammates' totems as rivals.").define("compassIgnoresTeam", true);
        TEAM_NAME_MIN = BUILDER.comment("Shortest team name.").defineInRange("nameMin", 3, 1, 32);
        TEAM_NAME_MAX = BUILDER.comment("Longest team name.").defineInRange("nameMax", 16, 3, 32);
        BUILDER.comment("Team Map: on JourneyMap, players see their teammates (and allies whose team shares its coordinates) and nobody else.",
                "Needs JourneyMap on the server; without it these do nothing.").push("map");
        TEAM_MAP_ENABLED = BUILDER.comment("When false Team Map hides no one and BSP-Core puts back the JourneyMap server options it changed (as they were",
                        "before its first change, unless an admin has changed them since); JourneyMap then shows players by those settings.",
                        "With teams switched off ([team] enabled = false) nobody has a teammate, so while this is on only operators see anyone.")
                .define("enabled", true);
        TEAM_MAP_STAFF_SEE_ALL = BUILDER.comment("When true operators see every player on the map; when false they see only their own team and the allies whose",
                        "team shares its coordinates, like everyone else.")
                .define("staffSeeEveryone", true);
        TEAM_MAP_HIDE_OPS = BUILDER.comment("When true operators are left off the map of every player who is not an operator, their own teammates included.",
                        "It stands in for JourneyMap's Hide Ops, which BSP-Core switches off because it hides every player from non-operators.")
                .define("hideOperators", true);
        TEAM_MAP_SET_JOURNEYMAP = BUILDER.comment("When true BSP-Core sets JourneyMap's server options at every start of a dedicated server, once JourneyMap has",
                        "started BSP-Core's hook: Expanded Radar and See Underground Players to ALL, Hide Ops off, and player radar on in the global options,",
                        "for new worlds and in every world (an admin's choice to turn the player radar off in one world is overridden). Each change is saved",
                        "to JourneyMap's files and logged, and the old values are kept in config/bsp_core-team_map-journeymap.json. When false (or Team Map is",
                        "off) BSP-Core puts those old values back at the next start, unless an admin has changed them since.")
                .define("setJourneyMapOptions", true);
        BUILDER.pop();
        BUILDER.pop();

        BUILDER.comment("Rift Chest: one store per team for the whole network, opened on one server at a time.").push("rift_chest");
        RIFT_INBOX_STACKS = BUILDER.comment("Stacks piped into a team's Rift Chest that this server keeps waiting while the store is open on another server.",
                "When they are full the chest's ports take nothing more until the store has them.").defineInRange("queueStacks", 27, 1, 270);
        RIFT_INBOX_BUCKETS = BUILDER.comment("Buckets of each fluid (and of Wave Plasma) piped into a team's Rift Chest that this server keeps waiting while the store is open",
                "on another server. When they are full the chest's Fluid Adapters take no more of that fluid until the store has it.").defineInRange("queueBuckets", 32, 1, 256);
        RIFT_LEASE_SECONDS = BUILDER.comment("How long a server's hold on an open store lasts without being renewed (it is renewed while the screen is used).",
                "A server that stops without letting go blocks the store for at most this long.").defineInRange("holdSeconds", 60, 15, 600);
        RIFT_IDLE_MINUTES = BUILDER.comment("Minutes without a click after which an open Rift Chest screen closes, so teammates on other servers can open it.")
                .defineInRange("idleMinutes", 5, 1, 120);
        RIFT_KEEP_DAYS = BUILDER.comment("Days a disbanded team's store waits for its old leader's next team; after that its items go to the old leader",
                "(delivered at their next login) and its fluids are lost.").defineInRange("disbandedKeepDays", 30, 1, 365);
        BUILDER.pop();

        BUILDER.comment("Relocation: moving a whole base to another place.").push("relocation");
        RELOCATION_BLOCKS_PER_TICK = BUILDER.comment("Positions of a box a move builds or clears in one server tick (air counts). Lower it if a move makes the server lag;",
                "a box of 64 by 64 by 64 takes about 2 x 262,144 / this many ticks.").defineInRange("blocksPerTick", 8192, 64, 262144);
        RELOCATION_KEEP_DAYS = BUILDER.comment("Days the backup of a finished or restored move is kept (world/bsp_core/relocations/<id>/). Backups of a move that",
                "did not finish are kept until an admin restores or forgets them.").defineInRange("keepDays", 14, 1, 3650);
        RELOCATION_CELL_FE = BUILDER.comment("FE one Relocation Energy Cell holds.").defineInRange("cellFE", 10_000_000, 1000, Integer.MAX_VALUE);
        RELOCATION_RESERVOIR_MB = BUILDER.comment("mB of Wave Plasma one Relocation Plasma Reservoir holds.").defineInRange("reservoirMB", 100_000, 1000, Integer.MAX_VALUE);
        RELOCATION_WALK_PER_TICK = BUILDER.comment("Blocks a Relocation Core's walk over its machine looks at in one server tick, when a part is placed or broken.",
                "Lower it if building a large machine makes the server lag.").defineInRange("walkPerTick", 4096, 64, 1_000_000);
        RELOCATION_FAR_CONDUIT = BUILDER.comment("A part joined through more than this many conduit blocks counts for half: half its stored energy or plasma,",
                "half an anchor.").defineInRange("farConduit", 32, 1, 4096);
        RELOCATION_MAX_BLOCKS = BUILDER.comment("Most counted blocks (anything but air) a Base Teleporter's region may hold.").defineInRange("maxBlocks", 200_000, 1, 100_000_000);
        RELOCATION_MAX_SIDE = BUILDER.comment("Longest side, in blocks, of a Base Teleporter's region.").defineInRange("maxSide", 256, 4, 1024);
        RELOCATION_COUNT_PER_TICK = BUILDER.comment("Blocks of the regions the Relocation Cores count in one server tick, when a region is set or a core loads.",
                "Lower it if setting a large region makes the server lag.").defineInRange("countPerTick", 32768, 256, 4_000_000);
        RELOCATION_BASE_RANGE = BUILDER.comment("How far, in blocks, a Base Teleporter can jump with no Range Upgrade (straight line, core to beacon;",
                "between worlds measured in overworld blocks, Nether ones times 8).").defineInRange("baseRange", 500, 1, 1_000_000);
        RELOCATION_RANGE_PER_UPGRADE = BUILDER.comment("Blocks each Range Upgrade adds (one per Upgrade Bay).").defineInRange("rangePerUpgrade", 500, 0, 1_000_000);
        RELOCATION_RANGE_CAP = BUILDER.comment("The most range any number of Range Upgrades gives.").defineInRange("rangeCap", 5000, 1, 10_000_000);
        RELOCATION_FE_PER_BLOCK = BUILDER.comment("FE a jump costs per counted block (twice that between worlds).").defineInRange("fePerBlock", 1000, 0, 1_000_000);
        RELOCATION_MB_PER_BLOCK = BUILDER.comment("mB of Wave Plasma a jump costs per counted block (twice that between worlds).").defineInRange("mbPerBlock", 10, 0, 1_000_000);
        RELOCATION_BLOCKS_PER_ANCHOR = BUILDER.comment("Counted blocks one Stability Anchor holds steady; a jump needs one anchor per this many.").defineInRange("blocksPerAnchor", 5000, 1, 100_000_000);
        RELOCATION_CHARGE_BASE = BUILDER.comment("Seconds every charge takes, before the per-block time.").defineInRange("chargeBaseSeconds", 30.0, 0.0, 3600.0);
        RELOCATION_CHARGE_PER_THOUSAND = BUILDER.comment("Seconds a charge adds per 1,000 counted blocks.").defineInRange("chargePerThousandBlocks", 1.0, 0.0, 3600.0);
        RELOCATION_CHARGE_MAX = BUILDER.comment("Longest a charge takes before Warp Coils and bonuses, in seconds.").defineInRange("chargeMaxSeconds", 300.0, 1.0, 36000.0);
        RELOCATION_CHARGE_FLOOR = BUILDER.comment("Shortest a charge can be made by Warp Coils and bonuses, in seconds.").defineInRange("chargeFloorSeconds", 15.0, 0.0, 3600.0);
        RELOCATION_COOLDOWN_MINUTES = BUILDER.comment("Minutes a core must wait after a jump before the next.").defineInRange("cooldownMinutes", 30, 0, 60 * 24 * 30);
        RELOCATION_DISABLED_SERVERS = BUILDER.comment("Servers of the network (their storage.serverId) where Base Teleporters do not work.")
                .defineListAllowEmpty("disabledServers", List.of("spawn"), o -> o instanceof String);
        RELOCATION_NOT_SAFE = BUILDER.comment("Mods (an id such as \"railcraft\") or blocks (\"modid:block\") that are not safe to move yet: a base holding one is refused,",
                        "on top of the refusals built into BSP-Core. Edited on the admin panel (SETTINGS, BASE TELEPORTER); the network's list replaces this one.")
                .defineListAllowEmpty("notSafeYet", List.of(), o -> o instanceof String);
        BUILDER.pop();

        BUILDER.comment("Alliances: teams that ally share a chat, see where each other's players are and may give each other some totem perks.",
                "An ally who starts a steal on an ally's totem breaks the alliance for their team.").push("alliance");
        ALLIANCE_ENABLED = BUILDER.comment("Master switch. When false nobody can make or join an alliance; alliances that exist give no perks and show no positions.").define("enabled", true);
        ALLIANCE_MAX_TEAMS = BUILDER.comment("Most teams in one alliance. An invite that is waiting holds a place.").defineInRange("maxTeams", 3, 2, 20);
        ALLIANCE_BREAK_HOURS = BUILDER.comment("Hours a team that broke an alliance by a steal must wait before allying again with any team that was in it. 0: no wait.")
                .defineInRange("breakCooldownHours", 24, 0, 24 * 365);
        ALLIANCE_LEFT_HOURS = BUILDER.comment("Hours after a team leaves an alliance during which a steal by one of its members on a totem of a team it was allied with",
                        "still counts as breaking the alliance (longer steal, the wait, the warning). 0: leaving frees the team at once.")
                .defineInRange("leftStealHours", 24, 0, 24 * 365);
        ALLIANCE_BREAK_STEAL = BUILDER.comment("A steal that breaks an alliance takes this many times as long as the same steal by anyone else (1.5: five minutes become seven and a half).")
                .defineInRange("breakStealMultiplier", 1.5, 1.0, 10.0);
        ALLIANCE_POSITION_SECONDS = BUILDER.comment("How often, in seconds, the positions of allied players are shared with the other servers of the network.")
                .defineInRange("positionSeconds", 5, 1, 300);
        ALLIANCE_ALLOW_CLOAK = BUILDER.comment("When false no team can let its allies see through its cloaks.").define("allowCloak", true);
        ALLIANCE_ALLOW_WARD = BUILDER.comment("When false no team can let its allies pass its Ward.").define("allowWard", true);
        ALLIANCE_ALLOW_ALARM = BUILDER.comment("When false no team can keep its Alarm quiet for its allies.").define("allowAlarm", true);
        ALLIANCE_ALLOW_MACHINES = BUILDER.comment("When false no team can let its allies use its machines and plasma.").define("allowMachines", true);
        BUILDER.pop();

        BUILDER.comment("Kits: item bundles handed out at first login, redeemed from the kit browser, or given as rewards.").push("kit");
        KIT_ENABLED = BUILDER.comment("Master switch. When false no kit is given or redeemed and the browser is empty.").define("enabled", true);
        KIT_GRANT_DELAY_TICKS = BUILDER.comment("Ticks after a login before kits owed to the player are delivered, when no inventory sync mod says when the inventory is settled.").defineInRange("grantDelayTicks", 40, 1, 1200);
        KIT_SHOW_REDEEMED = BUILDER.comment("When true a once-only kit the player already took stays in their browser, marked redeemed; when false it is hidden.").define("showRedeemed", true);
        KIT_MAX_ITEMS = BUILDER.comment("Most stacks in one kit.").defineInRange("maxItems", 36, 1, 36);
        KIT_DELIVER_ON_RESTORE = BUILDER.comment("With BSP-InventorySync installed, deliver kits owed to a player when its restore has run (its InventoryRestoredEvent) instead of grantDelayTicks after the login.").define("deliverOnRestore", true);
        KIT_STEAL_BACK_HOURS = BUILDER.comment("Hours after a kit hands a player a Shatter Totem during which that player, and their teammates, cannot steal any totem that",
                        "was stolen from that player this season (a friend steals it, the kit gives a new one, the old one is stolen back). The attempt is refused",
                        "without naming the reason. 0 turns this off.")
                .defineInRange("stealBackHours", 3, 0, 168);
        BUILDER.pop();

        BUILDER.comment("Raid kits: gear and extraction packs sold at Raid Kit Shops for extraction raids in PvP arenas.").push("raidKits");
        RAID_KITS_ENABLED = BUILDER.comment("Master switch. When false the Raid Kit Shops sell nothing and nothing new is bought; gear already bought still waits.").define("enabled", true);
        RAID_KITS_BASE_SLOTS = BUILDER.comment("The stacks a raider may get out of a raid without an extraction pack, as the shop's NONE card shows it. Keep it equal to the",
                        "arena mod's own number (Region Guard's base allowance).")
                .defineInRange("baseSlots", 13, 0, 64);
        BUILDER.pop();

        BUILDER.comment("The newer totem powers: Bouncy, X-ray, Cloaking, Recall, Recall Block, Thief's Step, Siege, Harvest, Sentinel and Tripwire. Lists have one entry per level.").push("effects");
        BOUNCY_REDUCTION = BUILDER.comment("Share of fall damage Bouncy takes away, by level.").defineList("bouncyFallReduction", List.of(0.25, 0.5, 0.75, 1.0), BSPConfig::isFraction);
        BOUNCY_BOUNCE = BUILDER.comment("Share of the landing speed Bouncy throws you back up with, by level (like slime boots: a higher fall bounces higher). Sneak to land flat.")
                .defineList("bouncyBounce", List.of(0.3, 0.45, 0.6, 0.75), BSPConfig::isFraction);
        XRAY_RADIUS = BUILDER.comment("Blocks around the carrier X-ray shows ores and containers within, by level.").defineList("xrayRadius", List.of(4, 6, 8, 10, 12), BSPConfig::isPositiveInt);
        XRAY_SECONDS = BUILDER.comment("Seconds X-ray lasts, by level.").defineList("xraySeconds", List.of(25, 30, 35, 40, 45), BSPConfig::isPositiveInt);
        XRAY_RECHARGE = BUILDER.comment("Seconds X-ray needs to recharge after a use, by level.").defineList("xrayRecharge", List.of(120, 110, 100, 90, 80), BSPConfig::isPositiveInt);
        XRAY_ALPHA = BUILDER.comment("How strongly X-ray marks show, 0 to 1, by level.").defineList("xrayStrength", List.of(0.35, 0.45, 0.55, 0.65, 0.75), BSPConfig::isFraction);
        CLOAK_RADIUS = BUILDER.comment("Blocks either side of the totem a Cloaking cube reaches, by level.").defineList("cloakRadius", List.of(6, 9, 12, 16), BSPConfig::isPositiveInt);
        CLOAK_DRAW = BUILDER.comment("mB per tick of the totem's Wave Plasma output that Cloaking uses while on.").defineInRange("cloakDraw", 50, 0, 100_000);
        CLOAK_FADE_SECONDS = BUILDER.comment("Seconds the real blocks take to fade in for an outsider who walks into a Cloaking cube. 0 shows them at once.").defineInRange("cloakFadeSeconds", 7, 0, 60);
        CLOAK_FADE_OUT_SECONDS = BUILDER.comment("Seconds the real blocks take to fade out behind the generated land when that outsider walks out again. 0 hides them at once.").defineInRange("cloakFadeOutSeconds", 3, 0, 60);
        RECALL_RADIUS = BUILDER.comment("Recall lands the owner within this many blocks of the totem, by level. No offer is made when they are already that close.")
                .defineList("recallRadius", List.of(150, 120, 100, 80, 60, 40, 20), BSPConfig::isPositiveInt);
        RECALL_PROMPT_SECONDS = BUILDER.comment("Seconds the Recall offer stays open.").defineInRange("recallPromptSeconds", 20, 3, 300);
        RECALL_COOLDOWN_MINUTES = BUILDER.comment("Minutes Recall rests after a use.").defineInRange("recallCooldownMinutes", 10, 0, 1440);
        THIEF_STEP_ALARM = BUILDER.comment("Thief's Step: an Alarm of this level or lower does not see or outline the carrier, by level. Footsteps are silent from level 1.").defineList("thiefStepHidesFromAlarm", List.of(2, 4, 6, 8), BSPConfig::isPositiveInt);
        SIEGE_SECONDS = BUILDER.comment("Siege: seconds Fortify stops slowing the carrier's mining and saving blocks from their explosions after the key is pressed, by level.").defineList("siegeSeconds", List.of(8, 12, 16, 20), BSPConfig::isPositiveInt);
        SIEGE_RECHARGE = BUILDER.comment("Siege: seconds before it may be used again, by level.").defineList("siegeRecharge", List.of(180, 150, 120, 90), BSPConfig::isPositiveInt);
        HARVEST_RADIUS = BUILDER.comment("Harvest: BSP ores mined within this many blocks of the totem grow back, by level.").defineList("harvestRadius", List.of(8, 12, 16, 24), BSPConfig::isPositiveInt);
        HARVEST_SECONDS = BUILDER.comment("Harvest: seconds between one ore growing back and the next, by level.").defineList("harvestSeconds", List.of(120, 90, 60, 30), BSPConfig::isPositiveInt);
        HARVEST_DRAW = BUILDER.comment("mB per tick of the totem's Wave Plasma output Harvest uses while ores are waiting to grow back.").defineInRange("harvestDraw", 25, 0, 100_000);
        SENTINEL_MARKER_RANGE = BUILDER.comment("Sentinel level 4: intruders within this many blocks of the viewer, in the same dimension, get a marker through walls. 0 turns the markers off.").defineInRange("sentinelMarkerRange", 128, 0, 1024);
        RECALL_BLOCK_SECONDS = BUILDER.comment("Seconds a thief's Recall Block delays the owner's Recall offer, by level, on top of Shroud.").defineList("recallBlockSeconds", List.of(10, 20, 30, 45), BSPConfig::isPositiveInt);
        TRIPWIRE_RANGES = BUILDER.comment("Tripwire: the totem gives a redstone signal while an outsider is within this many blocks (a cube, like Alarm's), by level. One level opens per totem tier from Tier II.")
                .defineList("tripwireRanges", List.of(16, 32, 64, 128), BSPConfig::isPositiveInt);
        TRIPWIRE_HOLD_SECONDS = BUILDER.comment("Tripwire: seconds the signal stays on after the last outsider has gone, so doors and lamps do not flicker.").defineInRange("tripwireHoldSeconds", 3, 1, 60);
        THIEF_STEP_TRIPWIRE = BUILDER.comment("Thief's Step: a Tripwire whose range in use is this level or lower does not see the carrier, by Thief's Step level. 0 hides from none.")
                .defineList("thiefStepHidesFromTripwire", List.of(1, 2, 3, 4), BSPConfig::isNonNegativeInt);
        BUILDER.pop();

        BUILDER.comment("Discord steal warnings (the Herald upgrade). The bot's token never goes in this file: it lives only on the machine that runs the bot.").push("discord");
        DISCORD_ENABLED = BUILDER.comment("True on a server of a network whose Discord bot is set up. While false, Herald stays locked in the totem's tree and nothing is sent. Always off in a single-player or LAN world.")
                .define("enabled", false);
        DISCORD_SERVER_NAME = BUILDER.comment("This server's name in the public Discord line (\"A totem is being stolen on <name>\") and in the owner's message. Empty uses storage.serverId.")
                .define("serverName", "");
        DISCORD_REDIS_CHANNEL = BUILDER.comment("Redis channel the alerts go out on for the Discord bot (needs storage.mode \"mysql\" and storage.redis.enabled). Kept apart from the storage channel, so the bot's Redis user can be limited to this one.")
                .define("redisChannel", "bsp_core:discord");
        BUILDER.pop();

        BUILDER.comment("The Plasma Tank Mob Chamber: mobs spawn in a tank with a Spawn Grate, the plasma kills them, and their drops tag plasma with powers.").push("mob_chamber");
        CHAMBER_DROP_POWERS = BUILDER.comment("Which drop tags plasma with which power: \"item=power,worth\". Worth 1 tags mbPerWorth of plain plasma at level I (a level II tag costs",
                        "twice the items, level III four times). Powers: growth, wither, warp_ward, undead_ward, haste, snare, wireframe, keep, scorch, fire_ward, mending,",
                        "lantern, tide. A line for an item no mod adds (a pack without that mod) is left out. A drop with no line is loot only.")
                .defineList("dropPowers", List.of(
                        "minecraft:bone=growth,1", "bsp_core:wither_bone=wither,1", "minecraft:ender_pearl=warp_ward,5", "tconstruct:ender_slime_ball=warp_ward,1",
                        "minecraft:rotten_flesh=undead_ward,1", "minecraft:gunpowder=haste,1", "minecraft:string=snare,1", "minecraft:spider_eye=wireframe,0.05",
                        "minecraft:slime_ball=keep,1", "tconstruct:sky_slime_ball=keep,1", "minecraft:blaze_rod=scorch,5", "minecraft:coal=scorch,1",
                        "minecraft:magma_cream=fire_ward,5", "minecraft:ghast_tear=mending,5", "minecraft:glowstone_dust=lantern,1",
                        "minecraft:prismarine_shard=tide,1", "minecraft:prismarine_crystals=tide,1"), BSPConfig::isDropPower);
        CHAMBER_MB_PER_WORTH = BUILDER.comment("Plain plasma one item of worth 1 tags at level I, in millibuckets. A projecting Projector burns projectorUse (20 mB a tick): 24000 is one minute of it.")
                .defineInRange("mbPerWorth", 24_000, 1, 100_000_000);
        CHAMBER_TIMER_SECONDS = BUILDER.comment("Seconds between spawns in a chamber 4 blocks wide (its wider floor side).").defineInRange("timerSeconds", 30, 1, 3600);
        CHAMBER_TIMER_STEP = BUILDER.comment("Seconds less per block wider than 4.").defineInRange("timerStepSeconds", 2, 0, 3600);
        CHAMBER_TIMER_MIN = BUILDER.comment("The fastest a chamber spawns, in seconds, however big. 14 is reached at 12 wide.").defineInRange("timerMinSeconds", 14, 1, 3600);
        CHAMBER_FLOOR_PER_MOB = BUILDER.comment("Blocks of inside floor per mob alive at once: 4 is one mob per 2x2 of floor. At least one.").defineInRange("floorPerMob", 4, 1, 1024);
        CHAMBER_CAP = BUILDER.comment("Most mobs alive at once in one chamber.").defineInRange("mobsPerChamber", 16, 1, 1024);
        CHAMBER_SERVER_CAP = BUILDER.comment("Most chamber mobs alive at once on the whole server (loaded ones).").defineInRange("mobsPerServer", 200, 0, 100_000);
        CHAMBER_START_FRACTION = BUILDER.comment("How full the tank must be for mobs to spawn: 0.15 is 15%. Shown as the \"mobs spawn\" mark on the fill meter.")
                .defineInRange("startFraction", 0.15, 0.0, 1.0);
        CHAMBER_BURN = BUILDER.comment("Health a second the plasma burns from a mob inside a chamber (even a drained one). A zombie has 20.").defineInRange("burnPerSecond", 4.0, 0.0, 10_000.0);
        CHAMBER_FEED_PER_SECOND = BUILDER.comment("Most items a chamber feeds into its plasma a second, while the loot store has them and the plain plasma covers them.")
                .defineInRange("feedItemsPerSecond", 64, 1, 4096);
        MOB_POWER_REACH = BUILDER.comment("How far a Projector's mob powers reach, in blocks round it (a cube), at levels I, II and III.")
                .defineList("powerReach", List.of(16, 24, 32), BSPConfig::isPositiveInt);
        MOB_GROWTH_BOOST = BUILDER.comment("Growth: extra random ticks on crops, saplings, cane and the like in reach, as a share of the world's own (0.5 is half as many again), at levels I, II and III.")
                .defineList("growthBoost", List.of(0.5, 1.0, 2.0), BSPConfig::isFraction4);
        MOB_MEND_PER_SECOND = BUILDER.comment("Mending: durability a second given back to the team's held tools in reach, at levels I, II and III.")
                .defineList("mendPerSecond", List.of(1, 2, 4), BSPConfig::isPositiveInt);
        MOB_KEEP_MINUTES = BUILDER.comment("Keep: minutes an item dropped in reach lies before it despawns (the game's own is 5).").defineInRange("keepMinutes", 20, 1, 1440);
        BUILDER.pop();

        BUILDER.comment("How the totem is drawn").push("visuals");
        AURA_SPHERE_VIEW_DISTANCE = BUILDER.comment("Aura radius spheres are only drawn when the viewer is within this many blocks of the totem.")
                .defineInRange("auraSphereViewDistance", 32, 1, 256);
        BUILDER.pop();

        BUILDER.comment("Totem looks: how an owner may dress each of their totems (body colour, head, hat). Dressing takes the LuckPerms",
                "permission bsp_core.looks (give it to the VIP rank); a single hat takes bsp_core.looks.hat.<hat id>.").push("looks");
        LOOKS_EXCLUSIVE_HATS = BUILDER.comment("Hats that bsp_core.looks does not include: they come only with their own permission",
                        "(a season prize or a store purchase). Hat ids: top_hat, halo, flat_cap, beer_cap, sports_cap, beanie, wizard, devil,",
                        "cowboy, viking, party, chef, propeller.")
                .defineListAllowEmpty("exclusiveHats", List.of(), o -> o instanceof String);
        BUILDER.pop();

        BUILDER.comment("The VIPs board of the Score Screen: every player in these LuckPerms groups, online or not, with their head and name.").push("vipBoard");
        VIP_BOARD_GROUPS = BUILDER.comment("LuckPerms groups whose members are VIPs. A group that inherits one of these counts too. Without LuckPerms the board is empty.")
                .defineListAllowEmpty("groups", List.of("vip"), o -> o instanceof String);
        BUILDER.pop();

        BUILDER.comment("Machine tracking: the Machine Tagger, its tag slots and the Remote Control unlock, the Holo Grid, and the Remote Control",
                "Transmitter. Bought slots and the unlock count only in the season they were bought in; a player reset takes them away too.").push("tracking");
        TRACKING_FREE_SLOTS = BUILDER.comment("Tag slots every player has without paying.")
                .defineInRange("freeSlots", 2, 0, 200);
        TRACKING_MAX_SLOTS = BUILDER.comment("The most tag slots a player can have, free ones included.")
                .defineInRange("maxSlots", 20, 0, 200);
        TRACKING_SLOT_PRICE_STEP = BUILDER.comment("Copper Shatter Coins for the first bought slot; each further slot costs this many more (8, 16, 24 and so on).")
                .defineInRange("slotPriceStep", 8, 0, 100000);
        TRACKING_REMOTE_DIAMONDS = BUILDER.comment("Diamond Shatter Coins for the Remote Control unlock (operating machines from the Holo Grid near a transmitter).")
                .defineInRange("remoteDiamonds", 4, 0, 100000);
        TRACKING_OUTLINE_RANGE = BUILDER.comment("Blocks within which tagged machines glow green while the player holds the tagger.")
                .defineInRange("outlineRange", 48, 0, 512);
        TRACKING_NETWORK_SECONDS = BUILDER.comment("Seconds between readings of a machine on another server of the network.")
                .defineInRange("networkSeconds", 1, 1, 5);
        TRACKING_MAX_MACHINE_BOXES = BUILDER.comment("The most machine boxes one Holo Grid page reads at once.")
                .defineInRange("maxMachineBoxes", 16, 1, 64);
        TRANSMITTER_BASE_RANGE = BUILDER.comment("A Remote Control Transmitter's range with no range cards, in blocks each way (a cube around it).")
                .defineInRange("transmitterBaseRange", 16, 0, 100000);
        TRANSMITTER_RANGE_PER_CARD = BUILDER.comment("Blocks each range card adds.")
                .defineInRange("transmitterRangePerCard", 16, 0, 100000);
        TRANSMITTER_MAX_RANGE = BUILDER.comment("The largest range a transmitter reaches, however many cards it holds.")
                .defineInRange("transmitterMaxRange", 3072, 0, 100000);
        TRANSMITTER_FE_BASE = BUILDER.comment("FE a tick a transmitter uses while someone operates a machine through it.")
                .defineInRange("transmitterFeBase", 20, 0, 1000000);
        TRANSMITTER_FE_PER_CARD = BUILDER.comment("Extra FE a tick per range card while someone operates a machine through it.")
                .defineInRange("transmitterFePerCard", 1, 0, 1000000);
        TRANSMITTER_FE_BUFFER = BUILDER.comment("FE a transmitter stores.")
                .defineInRange("transmitterFeBuffer", 100000, 0, Integer.MAX_VALUE);
        TRANSMITTER_MAX_PER_PLAYER = BUILDER.comment("The most transmitters one player may have placed on this server. 0 = no limit.")
                .defineInRange("transmittersPerPlayer", 4, 0, 1000);
        TRANSMITTER_LINK_ILLYRIUM = BUILDER.comment("Illyrium Shatter Coins for a transmitter's Inventory Link upgrade, bought by its owner in its screen. Without it, a machine",
                        "screen operated through the transmitter lets items move only inside the machine; with it, between the machine and the player's inventory too.")
                .defineInRange("transmitterInventoryLinkIllyrium", 1, 0, 65535);
        BUILDER.pop();

        SPEC = BUILDER.build();
    }

    /**
     * Whether this server is listed in {@code restrictions.noTotemServers}: no Shatter Totem may be placed or dropped anywhere on it.
     * Never in a single-player or LAN world, which is no server of the network whatever {@code storage.serverId} its config names.
     */
    public static boolean isNoTotemServer() {
        return !com.mrgregles.bsp_core.storage.NetworkStorage.singlePlayer() && isNoTotemServer(getOr(STORAGE_SERVER_ID, ""));
    }

    /** Whether the server with this {@code storage.serverId} is listed in {@code restrictions.noTotemServers}. */
    public static boolean isNoTotemServer(String serverId) {
        try {
            return serverId != null && !serverId.isEmpty() && NO_TOTEM_SERVERS.get().contains(serverId);
        } catch (IllegalStateException notLoaded) {
            return false;
        }
    }

    public static boolean isDimensionAllowed(net.minecraft.resources.ResourceLocation dimension) {
        // a no-totem server allows placement nowhere; a Compact Machines room never, whatever the list says
        return !isNoTotemServer() && !com.mrgregles.bsp_core.totem.TotemDimensions.never(dimension) && ALLOWED_DIMENSIONS.get().contains(dimension.toString());
    }

    private static boolean isFraction(Object o) {
        return o instanceof Double d && d >= 0 && d <= 1;
    }

    /** Reads a config value, or the fallback if the config is not loaded yet (e.g. a tooltip on the title screen). */
    public static <T> T getOr(ForgeConfigSpec.ConfigValue<T> value, T fallback) {
        try {
            return value.get();
        } catch (IllegalStateException notLoaded) {
            return fallback;
        }
    }

    /** Value of a per-level list for a 1-based level, or the fallback when the list is shorter. */
    public static <T> T levelValue(List<? extends T> list, int level, T fallback) {
        if (level <= 0 || list.isEmpty()) {
            return fallback;
        }
        return list.get(Math.min(level, list.size()) - 1);
    }

    private static boolean isNonNegativeInt(Object o) {
        return o instanceof Integer i && i >= 0;
    }

    private static boolean isFraction4(Object o) {
        return o instanceof Number n && n.doubleValue() >= 0 && n.doubleValue() <= 100;
    }

    private static boolean isDropPower(Object o) {
        return o instanceof String s && com.mrgregles.bsp_core.chamber.MobPowers.parse(s) != null;
    }

    private static boolean isPositiveInt(Object o) {
        return o instanceof Integer i && i > 0;
    }

    private BSPConfig() {}

    /**
     * Moves a saved {@code tetrium_crucible.nuggetsPerOre} of 2 (the default before the Crucible Yield Upgrade) to the new default
     * of 4, once per config file: the marker is set either way, so an admin who sets 2 again later keeps it. Returns whether the
     * value was moved. Saves the file when anything changed.
     */
    public static boolean moveOldCrucibleYield() {
        if (TCRUC_NUGGETS_MOVED.get()) {
            return false;
        }
        boolean moved = TCRUC_NUGGETS.get() == 2;
        if (moved) {
            TCRUC_NUGGETS.set(4);
            BSPCore.LOGGER.info("BSP-Core: tetrium_crucible.nuggetsPerOre was the old default of 2 and is now 4 (the new default)");
        }
        TCRUC_NUGGETS_MOVED.set(true);
        SPEC.save();
        return moved;
    }

    /**
     * Moves a saved {@code illyrium_crucible.alloyNuggets} of 1 (the default before 2026-12-19) to the new default of 3, once per
     * config file: the marker is set either way, so an admin who sets 1 again later keeps it. Returns whether the value was moved.
     * Saves the file when anything changed.
     */
    public static boolean moveOldAlloyNuggets() {
        if (ICRUC_NUGGETS_MOVED.get()) {
            return false;
        }
        boolean moved = ICRUC_NUGGETS_OUT.get() == 1;
        if (moved) {
            ICRUC_NUGGETS_OUT.set(3);
            BSPCore.LOGGER.info("BSP-Core: illyrium_crucible.alloyNuggets was the old default of 1 and is now 3 (the new default)");
        }
        ICRUC_NUGGETS_MOVED.set(true);
        SPEC.save();
        return moved;
    }

    /**
     * Moves a saved {@code vault.interest.coinValuePerUnit} of 50 and {@code tetriumPerDayPerUnit} of 0.5 (the defaults before the
     * stepped interest) to the new defaults of 10 and 3, once per config file; each is moved only if it still has its old default.
     * The marker is set either way, so values an admin sets later are kept. Returns whether anything was moved; saves the file then.
     */
    public static boolean moveOldVaultRates() {
        if (VAULT_RATES_MOVED.get()) {
            return false;
        }
        boolean moved = false;
        if (VAULT_INTEREST_UNIT.get() == 50) {
            VAULT_INTEREST_UNIT.set(10);
            moved = true;
        }
        if (VAULT_TETRIUM_RATE.get() == 0.5) {
            VAULT_TETRIUM_RATE.set(3.0);
            moved = true;
        }
        if (moved) {
            BSPCore.LOGGER.info("BSP-Core: vault.interest had the old default rates and now has the new ones (coinValuePerUnit 10, tetriumPerDayPerUnit 3)");
        }
        VAULT_RATES_MOVED.set(true);
        SPEC.save();
        return moved;
    }

    /**
     * Moves a saved {@code tetrium_crucible.lavaPerOre} of 100 and {@code combination_forge.lavaPerJob} of 200 (the defaults before
     * tank lava was made the better buy) to the new defaults of 40 and 80, once per config file; each is moved only if it still has
     * its old default. The marker is set either way, so values an admin sets later are kept. Returns whether anything was moved;
     * saves the file then.
     */
    public static boolean moveOldLavaRates() {
        if (LAVA_RATES_MOVED.get()) {
            return false;
        }
        boolean moved = false;
        if (TCRUC_LAVA_PER_ORE.get() == 100) {
            TCRUC_LAVA_PER_ORE.set(40);
            moved = true;
        }
        if (FORGE_LAVA_PER_JOB.get() == 200) {
            FORGE_LAVA_PER_JOB.set(80);
            moved = true;
        }
        if (moved) {
            BSPCore.LOGGER.info("BSP-Core: the Tetrium Crucible and Combination Forge had the old tank lava rates and now have the new ones (lavaPerOre 40, lavaPerJob 80)");
        }
        LAVA_RATES_MOVED.set(true);
        SPEC.save();
        return moved;
    }

    @net.minecraftforge.fml.common.Mod.EventBusSubscriber(modid = BSPCore.MODID, bus = net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus.MOD)
    public static final class ConfigSteps {
        private ConfigSteps() {}

        @net.minecraftforge.eventbus.api.SubscribeEvent
        public static void onLoad(net.minecraftforge.fml.event.config.ModConfigEvent.Loading event) {
            if (event.getConfig().getSpec() == SPEC) {
                moveOldCrucibleYield();
                moveOldAlloyNuggets();
                moveOldVaultRates();
                moveOldLavaRates();
            }
        }
    }
}
