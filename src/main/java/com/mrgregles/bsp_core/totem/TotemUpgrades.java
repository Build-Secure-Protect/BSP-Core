package com.mrgregles.bsp_core.totem;

import com.mrgregles.bsp_core.BSPConfig;
import com.mrgregles.bsp_core.coin.CoinTier;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.List;
import java.util.function.ToIntFunction;

/**
 * The Shatter Totem's upgrade system, stored on the totem (item NBT / block entity compound {@code Upgrades}).
 *
 * <p><b>Tiers.</b> A totem has a tier, I to V (stored 0 to 4). Each tier has its own Shatter Coin:
 * Copper, Gold, Diamond, Netherite, Illyrium. Raising the totem a tier costs coins of the tier being
 * left plus XP levels.
 * <p><b>Paths.</b> Each upgrade appears at a tier and most have a parent on the same path: it opens
 * once the totem has reached that tier and the parent has reached {@code upgrades.unlockLevel}.
 * <p><b>Levels.</b> An upgrade gains {@link #LEVELS_PER_TIER} levels per totem tier from the tier it
 * appears at. Every level costs the coin of the tier it is bought at, plus XP; the amounts come
 * from the config by branch.
 */
public final class TotemUpgrades {
    public static final String TAG_UPGRADES = "Upgrades", TAG_TIER = "tier";
    public static final int MAX_TIER = 4, LEVELS_PER_TIER = 2;
    /** Marks upgrade data written by the tier system. Data without it comes from the older flat system and is reset. */
    private static final String TAG_VERSION = "v";
    private static final int VERSION = 2;
    private static final String[] ROMAN = {"I", "II", "III", "IV", "V"};

    /**
     * Where a power comes from. {@code MOB} powers are never on a totem: a Plasma Tank Mob Chamber tags plasma with them from its kills'
     * drops, and a Projector gives them out ({@link com.mrgregles.bsp_core.chamber.MobPowers}). They ride the plasma path by ordinal like
     * the totem's powers, but are never on the tree, for sale, or orbs on a totem.
     */
    public enum Branch { CARRIED, BASE, RAID, MOB }

    /** What the next level or tier costs: {@code coins} of one specific coin, and XP levels. */
    public record Price(CoinTier coin, int coins, int xp, int tier) {
    }

    public enum Buff {
        // order is fixed: ordinals are sent over the network and index the orb colours
        DAMAGE("damage", Branch.CARRIED, 0, null, 1, false),
        RESISTANCE("resistance", Branch.CARRIED, 1, "damage", 1, false),
        MINING_SPEED("mining_speed", Branch.CARRIED, 0, null, 0, false),
        FORTIFY("fortify", Branch.BASE, 0, null, 2, false),
        HEALING("healing", Branch.BASE, 0, null, 3, false),
        SWIFTNESS("swiftness", Branch.CARRIED, 1, "mining_speed", 0, false),
        VITALITY("vitality", Branch.CARRIED, 2, "resistance", 1, false),
        FEATHERFALL("featherfall", Branch.CARRIED, 2, "swiftness", 0, false),
        NIGHT_SIGHT("night_sight", Branch.CARRIED, 3, "featherfall", 0, true),
        WARD("ward", Branch.BASE, 2, "alarm", 2, false),
        ALARM("alarm", Branch.BASE, 1, "fortify", 2, false),
        SANCTUARY("sanctuary", Branch.BASE, 1, "healing", 3, false),
        DEADLOCK("deadlock", Branch.BASE, 3, "ward", 2, false),
        OVERCLOCK("overclock", Branch.BASE, 3, "sanctuary", 3, false),
        LOCKPICK("lockpick", Branch.RAID, 1, null, 4, false),
        SHROUD("shroud", Branch.RAID, 2, "lockpick", 4, false),
        /** Chunk loading: 1, 3 then 6 chunks. Its rules are in {@link com.mrgregles.bsp_core.chunk.ChunkLoading}. */
        ANCHOR("anchor", Branch.BASE, 1, "output", 5, false),
        /** Widens the square of chunks Anchor may pick from. */
        SURVEY("survey", Branch.BASE, 2, "anchor", 5, false),
        /** How much Wave Plasma the placed totem gives off. Starts the plasma path. */
        OUTPUT("output", Branch.BASE, 0, null, 5, false),
        /** Carried: bounce on landing, less fall damage. */
        BOUNCY("bouncy", Branch.CARRIED, 2, "featherfall", 0, false),
        /** Carried: ores and containers show through blocks for a while. */
        XRAY("xray", Branch.CARRIED, 4, "night_sight", 0, false),
        /** Base: outsiders see the land as it was. */
        CLOAKING("cloaking", Branch.BASE, 3, "deadlock", 2, false),
        /** Base: the owner may teleport back near the totem when it is being stolen. */
        RECALL("recall", Branch.BASE, 4, "overclock", 3, false),
        /** Raid: delays the owner's Recall offer. */
        RECALL_BLOCK("recall_block", Branch.RAID, 3, "shroud", 4, false),
        /** Raid, carried: no footsteps, and Alarm up to a level does not see you. */
        THIEF_STEP("thief_step", Branch.RAID, 3, "shroud", 4, false),
        /** Raid, carried: for a while, Fortify does not slow your mining. A key, like X-ray. */
        SIEGE("siege", Branch.RAID, 4, "thief_step", 4, false),
        /** Base: BSP ores mined near the totem grow back, fed by plasma. */
        HARVEST("harvest", Branch.BASE, 3, "survey", 5, false),
        /** Base: who is inside the Alarm cube, shown to the owner from anywhere. Priced like a Raid power. */
        SENTINEL("sentinel", Branch.BASE, 2, "alarm", 2, false),
        /** Carried, on the Home spoke: more home slots in the pack's teleport mod, which reads the level; BSP-Core only keeps it. */
        EXTRA_HOMES("extra_homes", Branch.CARRIED, 1, "healing", 3, false),
        /** Carried, on the Home spoke: a shorter teleport cooldown in the teleport mod, which reads the level. */
        SWIFT_TRAVEL("swift_travel", Branch.CARRIED, 2, "extra_homes", 3, false),
        /** Base, on the Walls path after Alarm, one level: a Discord message to the owner when the totem is being stolen. Locked where Discord is off ({@link com.mrgregles.bsp_core.discord.Herald}). */
        HERALD("herald", Branch.BASE, 1, "alarm", 2, true),
        /**
         * Base, on the Walls path after Alarm: a redstone signal while an outsider is near, one range per totem tier from Tier II
         * (16, 32, 64, 128 by default). Priced like a Raid power. Its rules are in {@link ShatterTotemBlockEntity#tripwireCheck}.
         */
        TRIPWIRE("tripwire", Branch.BASE, 1, "alarm", 2, false),
        // ---- Mob powers, from a Mob Chamber's kills: never on a totem. Levels I to III. Saves and packets read powers by their place in
        // this list: a new power of any kind goes at the very end, after these, and nothing here is ever moved or removed.
        /** Mob, team: crops, saplings and cane in reach grow faster. From bones. */
        GROWTH("growth", Branch.MOB, 0, null, -1, false),
        /** Mob, outsiders: Wither in reach. From Wither Bones. */
        WITHER("wither", Branch.MOB, 0, null, -1, false),
        /** Mob, outsiders: no pearl or chorus teleport into or out of reach. From ender pearls. */
        WARP_WARD("warp_ward", Branch.MOB, 0, null, -1, false),
        /** Mob, area: zombies and skeletons do not spawn naturally in reach. From rotten flesh. */
        UNDEAD_WARD("undead_ward", Branch.MOB, 0, null, -1, false),
        /** Mob, team: Haste in reach. From gunpowder. */
        HASTE("haste", Branch.MOB, 0, null, -1, false),
        /** Mob, outsiders: move slowly in reach. From string. */
        SNARE("snare", Branch.MOB, 0, null, -1, false),
        /** Mob, outsiders: drawn as wireframes for the owner while the owner is in reach. From many spider eyes. */
        WIREFRAME("wireframe", Branch.MOB, 0, null, -1, false),
        /** Mob, area: dropped items last 20 minutes. From slime balls. */
        KEEP("keep", Branch.MOB, 0, null, -1, false),
        /** Mob, outsiders: set burning every 20 ticks. From blaze rods and coal. */
        SCORCH("scorch", Branch.MOB, 0, null, -1, false),
        /** Mob, team: fire and lava do not hurt. From magma cream. */
        FIRE_WARD("fire_ward", Branch.MOB, 0, null, -1, false),
        /** Mob, team: held tools slowly mend. From ghast tears. */
        MENDING("mending", Branch.MOB, 0, null, -1, false),
        /** Mob, area: no hostile mobs spawn naturally in reach. From glowstone dust. */
        LANTERN("lantern", Branch.MOB, 0, null, -1, false),
        /** Mob, team: water breathing in reach. From prismarine. */
        TIDE("tide", Branch.MOB, 0, null, -1, false);

        /** Levels a mob power has: I, II and III. */
        public static final int MOB_LEVELS = 3;

        public final String key;
        private final Branch branch;
        /** Totem tier (0 = I) at which this upgrade appears. */
        public final int tier;
        @Nullable
        private final String parentKey;
        /** Which of the five paths it sits on: 0 Dig, 1 Fight, 2 Walls, 3 Home, 4 Raid, 5 Anchor. */
        public final int path;
        /** A single-level upgrade (Night Sight, Herald). */
        public final boolean single;
        /** True for Base upgrades: they work, and are bought, only while the totem is placed. */
        public final boolean placedOnly;

        Buff(String key, Branch branch, int tier, @Nullable String parentKey, int path, boolean single) {
            this.key = key;
            this.branch = branch;
            this.tier = tier;
            this.parentKey = parentKey;
            this.path = path;
            this.single = single;
            this.placedOnly = branch == Branch.BASE;
        }

        public String translationKey() {
            return "buff.bsp_core." + key;
        }

        public Branch branch() {
            return branch;
        }

        /** A power a totem can hold: on the tree, for sale, an orb. False for the Mob Chamber's powers. */
        public boolean onTotem() {
            return branch != Branch.MOB;
        }

        /** The upgrade before this one on its path, or null if it starts the path. */
        @Nullable
        public Buff parent() {
            if (parentKey != null) {
                for (Buff b : values()) {
                    if (b.key.equals(parentKey)) {
                        return b;
                    }
                }
            }
            return null;
        }

        public int maxLevel() {
            // the two chunk upgrades are short: three sizes of allowance, two of range
            if (branch == Branch.MOB) {
                return MOB_LEVELS;
            }
            return switch (this) { case ANCHOR -> 3; case SURVEY -> 2; case OUTPUT -> 10; case BOUNCY, CLOAKING, RECALL_BLOCK, THIEF_STEP, SIEGE, HARVEST, SENTINEL, TRIPWIRE -> 4; case EXTRA_HOMES, SWIFT_TRAVEL -> 3; case XRAY -> 5; case RECALL -> 7; default -> single ? 1 : LEVELS_PER_TIER * (MAX_TIER + 1 - tier); };
        }

        /** Levels that open with each totem tier: {@link #LEVELS_PER_TIER}, except Tripwire, which has one range per tier. */
        public int perTier() {
            return this == TRIPWIRE ? 1 : LEVELS_PER_TIER;
        }

        /** Highest level a totem of {@code totemTier} may hold. */
        public int cap(int totemTier) {
            return totemTier < tier ? 0 : Math.min(maxLevel(), single ? 1 : perTier() * (totemTier - tier + 1));
        }

        /** Effect radius in blocks for the two aura upgrades that draw a sphere; 0 otherwise or at level 0. */
        public int radius(int level) {
            if (level <= 0) {
                return 0;
            }
            return switch (this) {
                case FORTIFY -> BSPConfig.levelValue(BSPConfig.FORTIFY_RADIUS.get(), level, 0);
                case HEALING -> BSPConfig.levelValue(BSPConfig.HEALING_RADIUS.get(), level, 0);
                default -> 0;
            };
        }

        /** How far the other ranged base upgrades reach at {@code level}, in blocks; they draw no sphere. */
        public int reach(int level) {
            if (level <= 0) {
                return 0;
            }
            return switch (this) {
                case WARD -> BSPConfig.levelValue(BSPConfig.WARD_RADIUS.get(), level, 0);
                case ALARM -> BSPConfig.levelValue(BSPConfig.ALARM_RADIUS.get(), level, 0);
                case SANCTUARY -> BSPConfig.levelValue(BSPConfig.SANCTUARY_RADIUS.get(), level, 0);
                case HARVEST -> BSPConfig.levelValue(BSPConfig.getOr(BSPConfig.HARVEST_RADIUS, List.<Integer>of()), level, 8);
                case TRIPWIRE -> BSPConfig.levelValue(BSPConfig.getOr(BSPConfig.TRIPWIRE_RANGES, List.<Integer>of()), level, 16 << Math.min(3, level - 1));
                default -> branch == Branch.MOB ? BSPConfig.levelValue(BSPConfig.getOr(BSPConfig.MOB_POWER_REACH, List.<Integer>of()), level, 8 + 8 * level) : 0;
            };
        }

        @Nullable
        public static Buff byOrdinal(int ordinal) {
            Buff[] values = values();
            return ordinal < 0 || ordinal >= values.length ? null : values[ordinal];
        }
    }

    /** The powers a totem can hold, in {@link Buff} order: every power but the Mob Chamber's. Lists, trees and orbs go by this. */
    public static final List<Buff> TOTEM_BUFFS = java.util.Arrays.stream(Buff.values()).filter(Buff::onTotem).toList();

    private TotemUpgrades() {}

    public static String roman(int tier) {
        return ROMAN[Math.max(0, Math.min(MAX_TIER, tier))];
    }

    /** A power's level (counted from 1) in Roman numerals: 1 is I, 4 is IV, 10 is X. {@link #roman} takes a tier, counted from 0. */
    public static String levelRoman(int level) {
        if (level <= 0) {
            return "0";
        }
        int[] v = {1000, 900, 500, 400, 100, 90, 50, 40, 10, 9, 5, 4, 1};
        String[] r = {"M", "CM", "D", "CD", "C", "XC", "L", "XL", "X", "IX", "V", "IV", "I"};
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < v.length; i++) {
            while (level >= v[i]) {
                level -= v[i];
                b.append(r[i]);
            }
        }
        return b.toString();
    }

    // ------------------------------------------------------------------ prices and rules

    private static int pick(net.minecraftforge.common.ForgeConfigSpec.ConfigValue<List<? extends Integer>> list, int index, int fallback) {
        return BSPConfig.levelValue(BSPConfig.getOr(list, List.<Integer>of()), index + 1, fallback);
    }

    /** Price of taking {@code buff} from {@code level} to the next, or null if it is already maxed. */
    @Nullable
    public static Price price(Buff buff, int level) {
        if (!buff.onTotem() || level >= buff.maxLevel()) {
            return null;
        }
        // powers with their own level counts (Recall, X-ray, Output, ...) never price past the top tier's coin
        int per = buff.perTier(), tier = Math.min(MAX_TIER, buff.single ? buff.tier : buff.tier + level / per), step = buff.single ? 0 : level % per;
        // Sentinel, Herald and Tripwire are Base powers at Raid prices (owner's rule)
        Branch pricing = buff == Buff.SENTINEL || buff == Buff.HERALD || buff == Buff.TRIPWIRE ? Branch.RAID : buff.branch();
        var coins = switch (pricing) {
            case CARRIED -> BSPConfig.CARRIED_LEVEL_COINS;
            case BASE -> BSPConfig.BASE_LEVEL_COINS;
            case RAID, MOB -> BSPConfig.RAID_LEVEL_COINS; // MOB never reaches here
        };
        var xp = switch (pricing) {
            case CARRIED -> BSPConfig.CARRIED_LEVEL_XP;
            case BASE -> BSPConfig.BASE_LEVEL_XP;
            case RAID, MOB -> BSPConfig.RAID_LEVEL_XP;
        };
        int xpLevels = pick(xp, step, 1) * (tier + 1);
        if (CHEAP.contains(buff)) {
            xpLevels = Math.max(1, (xpLevels + 1) / 2); // the pack gives these cheaply elsewhere: half the XP, they are gates, not prizes
        }
        return new Price(CoinTier.values()[tier], pick(coins, step, 1), xpLevels, tier);
    }

    /** Carried powers the modpack's other mods also give cheaply (beacons, potions, jetpacks, suits): kept as steps on the path at half the XP. */
    public static final java.util.Set<Buff> CHEAP = java.util.EnumSet.of(Buff.MINING_SPEED, Buff.SWIFTNESS, Buff.FEATHERFALL, Buff.NIGHT_SIGHT, Buff.EXTRA_HOMES, Buff.SWIFT_TRAVEL);

    /** Price of raising a totem from {@code tier} to the next, or null at the top tier. */
    @Nullable
    public static Price gatePrice(int tier) {
        if (tier >= MAX_TIER) {
            return null;
        }
        return new Price(CoinTier.values()[tier], pick(BSPConfig.TIER_GATE_COINS, tier, 4), pick(BSPConfig.TIER_GATE_XP, tier, 15), tier + 1);
    }

    /** The level a parent must reach to open what follows it: the configured unlock level, or the parent's top level if that is lower (Night Sight has one). */
    public static int unlockLevel(Buff parent) {
        return Math.min(BSPConfig.getOr(BSPConfig.UNLOCK_LEVEL, 2), parent.maxLevel());
    }

    /** Whether the upgrade is open on the tree: the totem is at its tier and its parent is far enough along. */
    public static boolean unlocked(Buff buff, ToIntFunction<Buff> levels, int totemTier) {
        Buff parent = buff.parent();
        return buff.onTotem() && totemTier >= buff.tier && (parent == null || levels.applyAsInt(parent) >= unlockLevel(parent));
    }

    @Nullable
    private static Component cannotPay(Price price, Player player, com.mrgregles.bsp_core.coin.CoinStamp.Purse purse) {
        if (player.isCreative()) {
            return null;
        }
        net.minecraft.world.item.Item coin = price.coin().coin();
        int usable = com.mrgregles.bsp_core.coin.CoinStamp.count(player, coin, purse);
        if (usable < price.coins()) {
            int other = com.mrgregles.bsp_core.coin.CoinStamp.unusable(player, coin, purse);
            if (other > 0 && usable + other >= price.coins()) {
                // they hold enough, but some were pressed outside the totem owner's team (the card's two lines take the short form)
                return Component.translatable(player.level().isClientSide ? "gui.bsp_core.tree.why.stamp_short" : "gui.bsp_core.tree.why.stamp", other, Component.translatable("tier.bsp_core." + price.coin().key));
            }
            return Component.translatable("gui.bsp_core.tree.why.coins", price.coins(), new ItemStack(coin).getHoverName());
        }
        return player.experienceLevel < price.xp() ? Component.translatable("gui.bsp_core.tree.why.xp", price.xp()) : null;
    }

    /** {@link #whyNot(Buff, ToIntFunction, int, Player, com.mrgregles.bsp_core.coin.CoinStamp.Purse)} with any coin paying. */
    @Nullable
    public static Component whyNot(Buff buff, ToIntFunction<Buff> levels, int totemTier, Player player) {
        return whyNot(buff, levels, totemTier, player, com.mrgregles.bsp_core.coin.CoinStamp.Purse.ANY);
    }

    /** Why {@code player} cannot buy the next level of {@code buff} right now, or null if they can (or it is maxed). {@code purse} says which coins pay. */
    @Nullable
    public static Component whyNot(Buff buff, ToIntFunction<Buff> levels, int totemTier, Player player, com.mrgregles.bsp_core.coin.CoinStamp.Purse purse) {
        if (!buff.onTotem()) {
            return Component.translatable("gui.bsp_core.tree.why.mob");
        }
        if (buff == Buff.HERALD && !com.mrgregles.bsp_core.discord.Herald.available()) {
            return Component.translatable("gui.bsp_core.tree.why.discord");
        }
        if (totemTier < buff.tier) {
            return Component.translatable("gui.bsp_core.tree.why.tier", roman(buff.tier));
        }
        Buff parent = buff.parent();
        int need = parent == null ? 0 : unlockLevel(parent);
        if (parent != null && levels.applyAsInt(parent) < need) {
            return Component.translatable("gui.bsp_core.tree.why.parent", Component.translatable(parent.translationKey()), need);
        }
        Price price = price(buff, levels.applyAsInt(buff));
        if (price == null) {
            return null;
        }
        if (price.tier() > totemTier) {
            return Component.translatable("gui.bsp_core.tree.why.cap", roman(totemTier), roman(price.tier()));
        }
        return cannotPay(price, player, purse);
    }

    /** {@link #whyNotGate(int, Player, com.mrgregles.bsp_core.coin.CoinStamp.Purse)} with any coin paying. */
    @Nullable
    public static Component whyNotGate(int tier, Player player) {
        return whyNotGate(tier, player, com.mrgregles.bsp_core.coin.CoinStamp.Purse.ANY);
    }

    /** Why {@code player} cannot raise the totem from {@code tier}, or null if they can (or it is at the top). */
    @Nullable
    public static Component whyNotGate(int tier, Player player, com.mrgregles.bsp_core.coin.CoinStamp.Purse purse) {
        Price price = gatePrice(tier);
        return price == null ? null : cannotPay(price, player, purse);
    }

    /**
     * Takes the coins and XP, the coins {@code purse} allows in its order (on your own totem those pressed outside your team
     * first). Call only after {@link #whyNot} or {@link #whyNotGate} with the same purse returned null.
     */
    public static void pay(ServerPlayer player, Price price, com.mrgregles.bsp_core.coin.CoinStamp.Purse purse) {
        if (player.isCreative()) {
            return;
        }
        com.mrgregles.bsp_core.coin.CoinStamp.take(player, price.coin().coin(), price.coins(), purse);
        player.giveExperienceLevels(-price.xp());
        // The totem screens have no slots, and while one is open the client ignores ordinary inventory updates
        // (except the hotbar), so the coin counts on screen went stale. Send the whole inventory again.
        player.inventoryMenu.sendAllDataToRemote();
    }

    // ------------------------------------------------------------------ on the item

    /**
     * Upgrade data as the tier system understands it: unchanged if it is empty or current, otherwise a
     * fresh, empty set. Levels bought under the old flat system do not fit tiers and paths, so those
     * totems start again at Tier I.
     */
    public static CompoundTag current(CompoundTag upgrades) {
        if (upgrades.isEmpty() || upgrades.getInt(TAG_VERSION) == VERSION) {
            return upgrades;
        }
        return stamp(new CompoundTag());
    }

    /** Marks upgrade data as written by the tier system. */
    public static CompoundTag stamp(CompoundTag upgrades) {
        upgrades.putInt(TAG_VERSION, VERSION);
        return upgrades;
    }

    /** Resets a held totem's upgrades if they come from the old flat system. Returns true if it changed. */
    public static boolean migrate(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        if (tag == null || !tag.contains(TAG_UPGRADES)) {
            return false;
        }
        CompoundTag old = tag.getCompound(TAG_UPGRADES), now = current(old);
        if (now == old) {
            return false;
        }
        tag.put(TAG_UPGRADES, now);
        return true;
    }

    public static int getLevel(ItemStack stack, Buff buff) {
        CompoundTag tag = stack.getTag();
        // the Mob Chamber's powers are never on a totem, even one given with them in its NBT
        return tag == null || !buff.onTotem() ? 0 : tag.getCompound(TAG_UPGRADES).getInt(buff.key);
    }

    public static void setLevel(ItemStack stack, Buff buff, int level) {
        if (!buff.onTotem()) {
            return; // the Mob Chamber's powers are never on a totem
        }
        CompoundTag root = stack.getOrCreateTag();
        CompoundTag upgrades = root.getCompound(TAG_UPGRADES);
        upgrades.putInt(buff.key, level);
        root.put(TAG_UPGRADES, stamp(upgrades));
    }

    public static int getTier(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        return tag == null ? 0 : Math.max(0, Math.min(MAX_TIER, tag.getCompound(TAG_UPGRADES).getInt(TAG_TIER)));
    }

    public static void setTier(ItemStack stack, int tier) {
        CompoundTag root = stack.getOrCreateTag();
        CompoundTag upgrades = root.getCompound(TAG_UPGRADES);
        upgrades.putInt(TAG_TIER, Math.max(0, Math.min(MAX_TIER, tier)));
        root.put(TAG_UPGRADES, stamp(upgrades));
    }

    public static CompoundTag copyFrom(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        return tag == null ? new CompoundTag() : current(tag.getCompound(TAG_UPGRADES).copy());
    }

    public static void applyTo(ItemStack stack, CompoundTag upgrades) {
        if (!upgrades.isEmpty()) {
            stack.getOrCreateTag().put(TAG_UPGRADES, upgrades.copy());
        }
    }

    /** The attack damage the Damage power adds at {@code level}: the totem and the Wave Emitter in the offhand, and the api. */
    public static double damageBonus(int level) {
        return level <= 0 ? 0.0 : BSPConfig.getOr(BSPConfig.DAMAGE_PER_LEVEL, 0.5) * level;
    }
}
