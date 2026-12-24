package com.mrgregles.bsp_core.relocation;

import com.mrgregles.bsp_core.BSPConfig;
import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.network.BSPNetwork;
import com.mrgregles.bsp_core.network.RelocationSettingsPacket;
import com.mrgregles.bsp_core.storage.NetworkStorage;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.ForgeConfigSpec;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * The Base Teleporter's settings on the admin panel (RL-14b, Q29, Q33, Q74; layout B: SETTINGS, BASE TELEPORTER): the caps, costs,
 * charge times, range, cooldown, backup days, the servers where it is off and the mods or blocks not safe to move yet. Admins edit,
 * moderators look; a save goes to every server through the network database (as the new-player protection does) and lands in each
 * server's config, where the rest of BSP-Core reads it.
 */
public final class RelocationSettings {
    /** A number on the page: its key, the config value, and the range an admin may set. */
    public record Num(String key, ForgeConfigSpec.ConfigValue<? extends Number> value, double min, double max) {
        double get() {
            return value.get().doubleValue();
        }

        double def() {
            return value.getDefault().doubleValue();
        }

        @SuppressWarnings("unchecked")
        void set(double v) {
            if (value instanceof ForgeConfigSpec.DoubleValue d) {
                d.set(v);
            } else {
                ((ForgeConfigSpec.ConfigValue<Integer>) value).set((int) Math.round(v));
            }
        }
    }

    public static final String SERVERS = "disabledServers", NOT_SAFE = "notSafeYet";
    private static final Pattern SERVER = Pattern.compile("[A-Za-z0-9_.-]{1,32}"), ID = Pattern.compile("[a-z0-9_.-]{1,64}(:[a-z0-9_./-]{1,64})?");
    private static final int MOST_IN_LIST = 50;
    /** When this server last saved: a network read begun before it is older and is not applied. */
    public static long lastLocalSaveMs;

    private RelocationSettings() {}

    public static List<Num> nums() {
        return List.of(
                new Num("maxBlocks", BSPConfig.RELOCATION_MAX_BLOCKS, 1, 100_000_000), new Num("maxSide", BSPConfig.RELOCATION_MAX_SIDE, 4, 1024),
                new Num("fePerBlock", BSPConfig.RELOCATION_FE_PER_BLOCK, 0, 1_000_000), new Num("mbPerBlock", BSPConfig.RELOCATION_MB_PER_BLOCK, 0, 1_000_000),
                new Num("blocksPerAnchor", BSPConfig.RELOCATION_BLOCKS_PER_ANCHOR, 1, 100_000_000),
                new Num("chargeBase", BSPConfig.RELOCATION_CHARGE_BASE, 0, 3600), new Num("chargePerThousand", BSPConfig.RELOCATION_CHARGE_PER_THOUSAND, 0, 3600),
                new Num("chargeMax", BSPConfig.RELOCATION_CHARGE_MAX, 1, 36000), new Num("chargeFloor", BSPConfig.RELOCATION_CHARGE_FLOOR, 0, 3600),
                new Num("baseRange", BSPConfig.RELOCATION_BASE_RANGE, 1, 1_000_000), new Num("rangePerUpgrade", BSPConfig.RELOCATION_RANGE_PER_UPGRADE, 0, 1_000_000),
                new Num("rangeCap", BSPConfig.RELOCATION_RANGE_CAP, 1, 10_000_000),
                new Num("cooldownMinutes", BSPConfig.RELOCATION_COOLDOWN_MINUTES, 0, 60 * 24 * 30), new Num("keepDays", BSPConfig.RELOCATION_KEEP_DAYS, 1, 3650));
    }

    /** The settings as they stand here. */
    public static CompoundTag current() {
        CompoundTag t = new CompoundTag();
        for (Num n : nums()) {
            t.putDouble(n.key(), n.get());
        }
        t.put(SERVERS, list(BSPConfig.RELOCATION_DISABLED_SERVERS.get()));
        t.put(NOT_SAFE, list(BSPConfig.RELOCATION_NOT_SAFE.get()));
        return t;
    }

    /** The defaults, for the page's gold and DEFAULTS. */
    public static CompoundTag defaults() {
        CompoundTag t = new CompoundTag();
        for (Num n : nums()) {
            t.putDouble(n.key(), n.def());
        }
        t.put(SERVERS, list(BSPConfig.RELOCATION_DISABLED_SERVERS.getDefault()));
        t.put(NOT_SAFE, list(BSPConfig.RELOCATION_NOT_SAFE.getDefault()));
        return t;
    }

    private static ListTag list(List<? extends String> l) {
        ListTag out = new ListTag();
        l.forEach(s -> out.add(StringTag.valueOf(s)));
        return out;
    }

    private static List<String> strings(CompoundTag t, String key) {
        List<String> out = new ArrayList<>();
        ListTag l = t.getList(key, Tag.TAG_STRING);
        for (int i = 0; i < l.size(); i++) {
            out.add(l.getString(i).trim());
        }
        return out;
    }

    /**
     * What is wrong with settings an admin sent, or null when they can be saved. Answers are lang keys, with any value after a
     * {@code |} (RL-16: the client words them in the player's language).
     */
    @Nullable
    public static String check(CompoundTag t) {
        for (Num n : nums()) {
            if (!t.contains(n.key(), Tag.TAG_ANY_NUMERIC)) {
                return "gui.bsp_core.admin.reloc.msg.missing";
            }
            double v = t.getDouble(n.key());
            if (Double.isNaN(v) || v < n.min() || v > n.max()) {
                return "gui.bsp_core.admin.reloc.msg.range";
            }
        }
        if (t.getDouble("chargeFloor") > t.getDouble("chargeMax")) {
            return "gui.bsp_core.admin.reloc.msg.floor";
        }
        if (t.getDouble("baseRange") > t.getDouble("rangeCap")) {
            return "gui.bsp_core.admin.reloc.msg.cap";
        }
        List<String> servers = strings(t, SERVERS), ids = strings(t, NOT_SAFE);
        if (servers.size() > MOST_IN_LIST || ids.size() > MOST_IN_LIST) {
            return "gui.bsp_core.admin.reloc.msg.list";
        }
        for (String s : servers) {
            if (!SERVER.matcher(s).matches()) {
                return "gui.bsp_core.admin.reloc.msg.not_server|" + s;
            }
        }
        for (String s : ids) {
            if (!ID.matcher(s).matches()) {
                return "gui.bsp_core.admin.reloc.msg.not_id|" + s;
            }
        }
        return null;
    }

    /** Puts checked settings into this server's config. */
    public static void apply(CompoundTag t) {
        for (Num n : nums()) {
            if (t.contains(n.key(), Tag.TAG_ANY_NUMERIC)) {
                n.set(t.getDouble(n.key()));
            }
        }
        if (t.contains(SERVERS, Tag.TAG_LIST)) {
            BSPConfig.RELOCATION_DISABLED_SERVERS.set(strings(t, SERVERS));
        }
        if (t.contains(NOT_SAFE, Tag.TAG_LIST)) {
            BSPConfig.RELOCATION_NOT_SAFE.set(strings(t, NOT_SAFE));
        }
        BSPConfig.RELOCATION_MAX_BLOCKS.save(); // one file: saving one value writes them all
    }

    /** The network's copy arrived: applied when it checks out. */
    public static void applySnbt(String snbt) {
        try {
            CompoundTag t = TagParser.parseTag(snbt);
            if (check(t) == null) {
                apply(t);
            }
        } catch (Exception e) {
            BSPCore.LOGGER.warn("BSP-Core: the network's Base Teleporter settings could not be read: {}", e.toString());
        }
    }

    /**
     * An admin's request from the page (RL-14b): {@code edit} null asks for the page's data; else the settings to save. Moderators
     * may look, admins save. Returns the answer sent (null when nothing was sent yet).
     */
    @Nullable
    public static String act(ServerPlayer player, @Nullable CompoundTag edit, boolean view, boolean admin) {
        if (!view) {
            return null; // a modified client: nothing is answered
        }
        if (edit == null) {
            return send(player, "", true, admin);
        }
        if (!admin) {
            return send(player, "gui.bsp_core.admin.reloc.msg.only_admins", false, admin);
        }
        String problem = check(edit);
        if (problem != null) {
            return send(player, problem, false, admin);
        }
        apply(edit);
        lastLocalSaveMs = System.currentTimeMillis();
        BSPCore.LOGGER.info("Base Teleporter settings saved by {}: {}", player.getGameProfile().getName(), edit);
        if (!NetworkStorage.enabled()) {
            return send(player, "gui.bsp_core.admin.reloc.msg.saved", true, admin);
        }
        String[] answer = {null};
        NetworkStorage.relocationSettingsWrite(edit.toString(), stored -> answer[0] = send(player,
                stored ? "gui.bsp_core.admin.reloc.msg.saved_all" : "gui.bsp_core.admin.reloc.msg.saved_here", stored, admin));
        return answer[0];
    }

    private static String send(ServerPlayer player, String message, boolean ok, boolean admin) {
        BSPNetwork.sendTo(player, new RelocationSettingsPacket(current(), defaults(), admin, message, ok));
        return message;
    }

    /** The mods and blocks an admin marked not safe to move yet: whether this block is one. */
    public static boolean notSafe(net.minecraft.resources.ResourceLocation id, List<? extends String> list) {
        String full = id.toString(), mod = id.getNamespace();
        for (String s : list) {
            if (s.equals(full) || s.equals(mod)) {
                return true;
            }
        }
        return false;
    }
}
