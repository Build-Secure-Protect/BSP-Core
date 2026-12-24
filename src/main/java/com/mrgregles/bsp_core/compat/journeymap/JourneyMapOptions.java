package com.mrgregles.bsp_core.compat.journeymap;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.team.TeamMap;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Team Map sets JourneyMap's server options at every start of a dedicated server (owner's pick, vault note "Team Map - Brief"
 * answer 4), so the map can show teammates at any distance: Expanded Radar ({@code worldPlayerRadar}) and See Underground Players
 * ({@code seeUndergroundPlayers}) to ALL, Hide Ops ({@code hideOps}) off (it hides every player from non-operators; Team Map's own
 * {@code hideOperators} stands in for it), and player radar ({@code playerRadarEnabled}) on in the global options, the defaults for
 * new worlds and every world of this server. {@link BspJourneyMapServerPlugin} then hides everyone outside the team.
 * <p>
 * Safety (audit TM-A, S2 and S3):
 * <ul>
 * <li>It runs after JourneyMap's own start ({@link EventPriority#LOWEST}) and opens the radar only when JourneyMap has started
 * BSP-Core's hook; otherwise it logs an error and puts back what it changed before, so players are never all shown to all.</li>
 * <li>The value each option had before BSP-Core first changed it is kept in {@link #RECORD}. When Team Map or
 * {@code setJourneyMapOptions} is off, the next start puts each one back, unless an admin has changed it since.</li>
 * </ul>
 * These options are JourneyMap's own classes, not its api, so they are reached by reflection: if a JourneyMap update renames
 * them, this logs what it could not do. A single-player or LAN world is left alone (its options are the player's own files).
 */
@Mod.EventBusSubscriber(modid = BSPCore.MODID)
public final class JourneyMapOptions {
    private JourneyMapOptions() {}

    public static final String MOD = "journeymap";
    /** Where the options' old values are kept, in the server's folder. */
    public static final String RECORD = "config/bsp_core-team_map-journeymap.json";
    private static final String MANAGER = "journeymap.common.properties.PropertiesManager";
    private static final String SERVER_OPTION = "journeymap.common.properties.ServerOption";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onServerStarted(ServerStartedEvent event) {
        MinecraftServer server = event.getServer();
        if (!ModList.get().isLoaded(MOD) || !server.isDedicatedServer()) {
            return;
        }
        List<String> changed;
        if (!TeamMap.setsJourneyMapOptions()) {
            changed = restore(server);
        } else if (!BspJourneyMapServerPlugin.started()) {
            BSPCore.LOGGER.error("Team Map: JourneyMap has not started BSP-Core's hook, so its Expanded Radar is not opened to all (it would show everyone)");
            changed = restore(server);
        } else {
            changed = apply(server);
        }
        if (changed.isEmpty()) {
            BSPCore.LOGGER.info("Team Map: JourneyMap's server options left as they are");
        } else {
            changed.forEach(c -> BSPCore.LOGGER.info("Team Map: set JourneyMap's {}", c));
        }
    }

    /** Sets the options, saves what changed and records old values; one line per change ("Expanded Radar to ALL (was OPS)"). */
    public static List<String> apply(MinecraftServer server) {
        List<String> out = new ArrayList<>();
        try {
            Options o = options(server);
            JsonObject record = readRecord(server);
            boolean g = set(o.global, "global", "worldPlayerRadar", o.all, "Expanded Radar", "", record, out);
            g |= set(o.global, "global", "seeUndergroundPlayers", o.all, "See Underground Players", "", record, out);
            g |= set(o.global, "global", "hideOps", Boolean.FALSE, "Hide Ops", "", record, out);
            g |= set(o.global, "global", "playerRadarEnabled", Boolean.TRUE, "player radar", " in the global options", record, out);
            if (g) {
                save(o.global);
            }
            if (o.defaults != null && set(o.defaults, "default", "playerRadarEnabled", Boolean.TRUE, "player radar", " for new worlds", record, out)) {
                save(o.defaults);
            }
            for (ResourceKey<Level> key : server.levelKeys()) {
                Object dim = o.dim(key);
                if (dim != null && set(dim, "dim:" + key.location(), "playerRadarEnabled", Boolean.TRUE, "player radar", " in " + key.location(), record, out)) {
                    save(dim);
                }
            }
            if (!out.isEmpty()) {
                writeRecord(server, record);
            }
            warnRadar(o, server);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError | java.io.IOException e) {
            BSPCore.LOGGER.error("Team Map: could not set JourneyMap's server options (set Expanded Radar to ALL and Hide Ops off by hand): {}", e.toString());
        }
        return out;
    }

    /**
     * Puts back every option BSP-Core changed, as it was before, where it still holds the value BSP-Core set; one line per change.
     * The record is emptied (an option an admin changed since is left alone and forgotten).
     */
    public static List<String> restore(MinecraftServer server) {
        List<String> out = new ArrayList<>();
        File file = server.getFile(RECORD);
        if (!file.exists()) {
            return out;
        }
        try {
            Options o = options(server);
            JsonObject record = readRecord(server);
            for (Map.Entry<String, com.google.gson.JsonElement> e : record.entrySet()) {
                String key = e.getKey();
                int dot = key.lastIndexOf('.');
                String where = key.substring(0, dot), field = key.substring(dot + 1);
                Object props = where.equals("global") ? o.global : where.equals("default") ? o.defaults
                        : where.startsWith("dim:") ? o.dim(ResourceKey.create(Registries.DIMENSION, new ResourceLocation(where.substring(4)))) : null;
                if (props == null) {
                    continue;
                }
                JsonObject v = e.getValue().getAsJsonObject();
                Object option = props.getClass().getField(field).get(props);
                Object now = option.getClass().getMethod("get").invoke(option);
                if (String.valueOf(now).equals(v.get("set").getAsString())) {
                    Object was = parse(now, v.get("was").getAsString());
                    option.getClass().getMethod("set", Object.class).invoke(option, was);
                    save(props);
                    out.add(field + " (" + where + ") back to " + text(was) + " (was " + text(now) + ")");
                }
            }
            Files.delete(file.toPath());
        } catch (ReflectiveOperationException | RuntimeException | LinkageError | java.io.IOException e) {
            BSPCore.LOGGER.error("Team Map: could not put back JourneyMap's server options from {}: {}", file, e.toString());
        }
        return out;
    }

    /** JourneyMap's option objects for this server. */
    private record Options(Object manager, Object global, Object defaults, Object all, java.lang.reflect.Method dimProps) {
        Object dim(ResourceKey<Level> key) throws ReflectiveOperationException {
            return dimProps.invoke(manager, key);
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Options options(MinecraftServer server) throws ReflectiveOperationException {
        Class<?> manager = Class.forName(MANAGER);
        Object pm = manager.getMethod("getInstance").invoke(null);
        Object global = manager.getMethod("getGlobalProperties").invoke(pm);
        if (global == null) {
            manager.getMethod("reloadConfigs").invoke(pm);
            global = manager.getMethod("getGlobalProperties").invoke(pm);
        }
        Object defaults = manager.getMethod("getDefaultDimensionProperties").invoke(pm);
        Object all = Enum.valueOf((Class<? extends Enum>) Class.forName(SERVER_OPTION), "ALL");
        return new Options(pm, global, defaults, all, manager.getMethod("getDimProperties", ResourceKey.class));
    }

    /** Logs when JourneyMap's radar itself is not on for everyone, which keeps teammates off non-operators' maps. */
    private static void warnRadar(Options o, MinecraftServer server) throws ReflectiveOperationException {
        List<String> limited = new ArrayList<>();
        if (!"ALL".equals(String.valueOf(get(o.global, "radarEnabled")))) {
            limited.add("global");
        }
        for (ResourceKey<Level> key : server.levelKeys()) {
            Object dim = o.dim(key);
            if (dim != null && !"ALL".equals(String.valueOf(get(dim, "radarEnabled")))) {
                limited.add(key.location().toString());
            }
        }
        if (!limited.isEmpty()) {
            BSPCore.LOGGER.warn("Team Map: JourneyMap's radar is not on for all players in {}; non-operators will not see teammates there (radarEnabled = ALL)", limited);
        }
    }

    /** Sets one option field to {@code value}, keeping its first old value in the record; true when it changed. */
    private static boolean set(Object props, String where, String field, Object value, String label, String in, JsonObject record, List<String> out)
            throws ReflectiveOperationException {
        Object option = props.getClass().getField(field).get(props);
        Object now = option.getClass().getMethod("get").invoke(option);
        if (value.equals(now)) {
            return false;
        }
        option.getClass().getMethod("set", Object.class).invoke(option, value);
        String key = where + "." + field;
        JsonObject v = record.has(key) ? record.getAsJsonObject(key) : new JsonObject();
        if (!v.has("was")) {
            v.addProperty("was", String.valueOf(now));
        }
        v.addProperty("set", String.valueOf(value));
        record.add(key, v);
        out.add(label + in + " to " + text(value) + " (was " + text(now) + ")");
        return true;
    }

    private static Object get(Object props, String field) throws ReflectiveOperationException {
        Object option = props.getClass().getField(field).get(props);
        return option.getClass().getMethod("get").invoke(option);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Object parse(Object like, String s) {
        if (like instanceof Boolean) {
            return Boolean.parseBoolean(s);
        }
        if (like instanceof Enum<?> e) {
            return Enum.valueOf((Class) e.getDeclaringClass(), s);
        }
        return s;
    }

    private static JsonObject readRecord(MinecraftServer server) throws java.io.IOException {
        File file = server.getFile(RECORD);
        return file.exists() ? JsonParser.parseString(Files.readString(file.toPath(), StandardCharsets.UTF_8)).getAsJsonObject() : new JsonObject();
    }

    private static void writeRecord(MinecraftServer server, JsonObject record) throws java.io.IOException {
        File file = server.getFile(RECORD);
        Files.createDirectories(file.toPath().getParent());
        Files.writeString(file.toPath(), GSON.toJson(record), StandardCharsets.UTF_8);
    }

    private static String text(Object v) {
        return v instanceof Boolean b ? (b ? "on" : "off") : String.valueOf(v);
    }

    private static void save(Object props) throws ReflectiveOperationException {
        props.getClass().getMethod("save").invoke(props);
    }
}
