package com.mrgregles.bsp_core.relocation;

import net.minecraft.core.BlockPos;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.relocation.compat.BspCoreHandler;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * The relocation handlers in use: BSP-Core's own, then one per mod that needs one (RL-5), added only when that mod is present.
 * Errors in {@link #moved} are logged and returned, never thrown: by then the blocks have moved and the move must finish.
 */
public final class RelocationHandlers {
    private static final List<RelocationHandler> ALL = new ArrayList<>(List.of(new com.mrgregles.bsp_core.relocation.compat.VanillaHandler(), new BspCoreHandler(),
            new com.mrgregles.bsp_core.relocation.compat.SisterModsHandler()));

    static { // RL-A5; on its own (RL-A9i): a Forge it does not know leaves other mods' chunk loaders without their chunks, no more
        try {
            ALL.add(new com.mrgregles.bsp_core.relocation.compat.ForgeChunkTicketsHandler());
        } catch (RuntimeException | LinkageError e) {
            BSPCore.LOGGER.error("BSP-Core relocation: the chunk ticket handler could not start: other mods' chunk loaders lose their chunks in a move", e);
        }
    }

    /**
     * RL-A9j: the mods whose handler could not start (a version it does not know), by the beginning of their blocks' mod id: what the
     * handler would have looked after would be lost, so none of their blocks moves until BSP-Core knows the mod again.
     */
    private static final java.util.Map<String, String> NOT_STARTED = new java.util.LinkedHashMap<>();

    /** Adds the handler {@code make} gives; when it cannot start, blocks whose mod id starts with one of {@code mods} refuse to move. */
    public static synchronized void start(String what, java.util.function.Supplier<RelocationHandler> make, String... mods) {
        try {
            ALL.add(make.get());
        } catch (RuntimeException | LinkageError e) {
            BSPCore.LOGGER.error("BSP-Core relocation: the {} handler could not start; blocks of {} are not moved", what, List.of(mods), e);
            for (String m : mods) {
                NOT_STARTED.put(m, what);
            }
        }
    }

    /** For a test: forgets that {@code what}'s handler could not start. */
    public static synchronized void startedAfterAllForTest(String what) {
        NOT_STARTED.values().removeIf(what::equals);
    }

    @Nullable
    private static String notStarted(BlockState s) {
        if (NOT_STARTED.isEmpty()) {
            return null;
        }
        net.minecraft.resources.ResourceLocation id = net.minecraftforge.registries.ForgeRegistries.BLOCKS.getKey(s.getBlock());
        for (var e : NOT_STARTED.entrySet()) {
            if (id != null && id.getNamespace().startsWith(e.getKey())) {
                return e.getValue();
            }
        }
        return null;
    }

    /** The handler of {@code mod}, when that mod is present; {@code mods} as {@link #start}'s (the mod itself when none are given). */
    private static void whenLoaded(String mod, String what, java.util.function.Supplier<RelocationHandler> make, String... mods) {
        if (net.minecraftforge.fml.ModList.get() != null && net.minecraftforge.fml.ModList.get().isLoaded(mod)) {
            start(what, make, mods.length == 0 ? new String[] {mod} : mods);
        }
    }

    static {
        whenLoaded("refinedstorage", "Refined Storage", () -> new com.mrgregles.bsp_core.relocation.compat.RefinedStorageHandler(),
                "refinedstorage", "cabletiers", "extrastorage", "rsrequestify", "rsinfinitybooster");
        whenLoaded("ae2", "AE2 wireless links", () -> new com.mrgregles.bsp_core.relocation.compat.Ae2LinksHandler()); // owner, 2026-12-24
        whenLoaded("create", "Create", () -> new com.mrgregles.bsp_core.relocation.compat.CreateHandler(), "create", "railways", "sliceanddice");
        whenLoaded("mekanism", "Mekanism", () -> new com.mrgregles.bsp_core.relocation.compat.MekanismHandler(), "mekanism", "evolvedmekanism");
        whenLoaded("enderio", "Ender IO", () -> new com.mrgregles.bsp_core.relocation.compat.EnderIoHandler());
        if (net.minecraftforge.fml.ModList.get() != null && !net.minecraftforge.fml.ModList.get().isLoaded("sophisticatedstorage")) {
            whenLoaded("functionalstorage", "storage controller", () -> new com.mrgregles.bsp_core.relocation.compat.StorageControllersHandler());
        }
        whenLoaded("sophisticatedstorage", "storage controller", () -> new com.mrgregles.bsp_core.relocation.compat.StorageControllersHandler(),
                "sophisticatedstorage", "functionalstorage");
        whenLoaded("sophisticatedstorage", "Sophisticated Storage", () -> new com.mrgregles.bsp_core.relocation.compat.SophisticatedStorageHandler()); // FR-6b
        whenLoaded("sophisticatedbackpacks", "Sophisticated Backpacks", () -> new com.mrgregles.bsp_core.relocation.compat.SophisticatedBackpacksHandler()); // FR-6c
        whenLoaded("dankstorage", "Dank Storage", () -> new com.mrgregles.bsp_core.relocation.compat.DankStorageHandler()); // FR-6e
        whenLoaded("rftoolsstorage", "RFTools Storage", () -> new com.mrgregles.bsp_core.relocation.compat.RfToolsStorageHandler()); // FR-6f
        whenLoaded("rftoolspower", "RFTools Power", () -> new com.mrgregles.bsp_core.relocation.compat.RfToolsPowerHandler()); // FR-6f
        whenLoaded("ae2", "AE2 spatial storage", () -> new com.mrgregles.bsp_core.relocation.compat.Ae2SpatialHandler()); // FR-10
        whenLoaded("ae2things", "AE2 Things", () -> new com.mrgregles.bsp_core.relocation.compat.Ae2ThingsHandler()); // FR-7
        whenLoaded("industrialforegoing", "Industrial Foregoing backpacks", () -> new com.mrgregles.bsp_core.relocation.compat.IndustrialBackpacksHandler()); // FR-7
        whenLoaded("deepresonance", "Deep Resonance", () -> new com.mrgregles.bsp_core.relocation.compat.DeepResonanceHandler()); // FR-7
        whenLoaded("xycraft_core", "XyCraft fields", () -> new com.mrgregles.bsp_core.relocation.compat.XyCraftHandler(), "xycraft_core", "xycraft_machines");
        whenLoaded("xnet", "XNet", () -> new com.mrgregles.bsp_core.relocation.compat.XNetHandler());
        whenLoaded("waystones", "Waystones", () -> new com.mrgregles.bsp_core.relocation.compat.WaystonesHandler());
        whenLoaded("thermal_dynamics", "Thermal Dynamics", () -> new com.mrgregles.bsp_core.relocation.compat.ThermalHandler());
        whenLoaded("compactmachines", "Compact Machines", () -> new com.mrgregles.bsp_core.relocation.compat.CompactMachinesHandler());
        whenLoaded("travelanchors", "Travel Anchors", () -> new com.mrgregles.bsp_core.relocation.compat.TravelAnchorsHandler());
        whenLoaded("rftoolsutility", "RFTools teleporter", () -> new com.mrgregles.bsp_core.relocation.compat.RfToolsTeleporterHandler());
        whenLoaded("botania", "Botania Force Relay", () -> new com.mrgregles.bsp_core.relocation.compat.BotaniaRelayHandler());
        whenLoaded("railcraft", "Railcraft", () -> new com.mrgregles.bsp_core.relocation.compat.RailcraftHandler());
        whenLoaded("integrateddynamics", "Integrated Dynamics", () -> new com.mrgregles.bsp_core.relocation.compat.IntegratedDynamicsHandler(), "integrated"); // RL-A5
        whenLoaded("voltaic", "Voltaic radiation", () -> new com.mrgregles.bsp_core.relocation.compat.VoltaicRadiationHandler(), "voltaic", "nuclearscience"); // RL-A5
        whenLoaded("ballistix", "Ballistix silos", () -> new com.mrgregles.bsp_core.relocation.compat.BallistixHandler()); // RL-A9k
        whenLoaded("nuclearscience", "Nuclear Science chunk loaders", () -> new com.mrgregles.bsp_core.relocation.compat.NuclearScienceHandler()); // RL-A9k
        String[] linked = {"pneumaticcraft", "entangled", "botania", "electrodynamics", "nuclearscience", "rangedpumps"};
        if (net.minecraftforge.fml.ModList.get() != null && java.util.Arrays.stream(linked).anyMatch(net.minecraftforge.fml.ModList.get()::isLoaded)) {
            start("position link", () -> new com.mrgregles.bsp_core.relocation.compat.PositionLinksHandler(), linked); // RL-5l2
        }
    }

    private RelocationHandlers() {}

    /** Adds a handler (a mod's, from its compat class, once at start-up). */
    public static synchronized void register(RelocationHandler handler) {
        ALL.add(handler);
    }

    public static List<RelocationHandler> all() {
        return List.copyOf(ALL);
    }

    /** The first handler's reason the move may not go ahead, or null. */
    @Nullable
    /**
     * Mods whose handlers keep what they move in data of one world (their networks, records and saved data): between worlds (RL-9b)
     * their blocks refuse until each handler learns to carry that data across. A block's mod id starting with one of these counts.
     */
    public static final java.util.List<String> ONE_WORLD_MODS = java.util.List.of("refinedstorage", "create", "railways", "sliceanddice", "mekanism",
            "enderio", "sophisticatedstorage", "functionalstorage", "xnet", "waystones", "thermal", "compactmachines", "travelanchors", "rftools",
            "botania", "railcraft", "pneumaticcraft", "entangled", "electrodynamics",
            // RL-A1 gap G8: add-ons that keep their data in a listed mod's world data, and the Electrodynamics family
            "cabletiers", "extrastorage", "rsrequestify", "evolvedmekanism", "deepresonance", "voltaic", "nuclearscience", "ballistix",
            "assemblyline", "blastcraft");

    /**
     * Blocks that never move, whatever the settings say (RL-4 survey, RL-A1 gaps G1 and G10, owner's defaults of 2026-12-19): world loot
     * and its per-player records, force fields, portals and teleporters tied to other places, operator blocks, and admin blocks whose
     * item is a plain block item. A whole mod is written as its id, one block as {@code mod:block}.
     */
    public static final java.util.List<String> NEVER_MOVED = java.util.List.of("wormhole", "createteleporters", "mffs", "lootr",
            "allthemodium:teleport_pad", "minecraft:command_block", "minecraft:chain_command_block", "minecraft:repeating_command_block",
            "minecraft:structure_block", "minecraft:jigsaw", "bsp_core:admin_rack",
            "xycraft_machines:valve"); // its tank is a file of its own, by position (owner, 2026-12-26: block the jump)

    /** Whether the block {@code id} never moves ({@link #NEVER_MOVED}). */
    public static boolean neverMoved(@javax.annotation.Nullable net.minecraft.resources.ResourceLocation id) {
        return id != null && RelocationSettings.notSafe(id, NEVER_MOVED);
    }

    /**
     * Whether {@code s} is a block nothing can break (Q51): no break time and no blast breaks it (bedrock, barriers, end portal frames,
     * the end portal and gateway), other than BSP-Core's own (admin blocks: {@code BspCoreHandler} refuses them). A nether portal or a
     * moving piston has no break time either but goes with its frame or piston, so blast resistance decides.
     */
    public static boolean unbreakable(net.minecraft.world.level.block.state.BlockState s) {
        if (!nothingBreaks(s)) {
            return false;
        }
        net.minecraft.resources.ResourceLocation id = net.minecraftforge.registries.ForgeRegistries.BLOCKS.getKey(s.getBlock());
        return id == null || !id.getNamespace().equals(com.mrgregles.bsp_core.BSPCore.MODID);
    }

    /** As {@link #unbreakable}, BSP-Core's own blocks included: what a landing never replaces (review A5.1). */
    public static boolean nothingBreaks(net.minecraft.world.level.block.state.BlockState s) {
        return s.getBlock().defaultDestroyTime() < 0 && s.getBlock().getExplosionResistance() >= 3_600_000F;
    }

    /** Whether blocks of {@code namespace} cannot go to another world yet ({@link #ONE_WORLD_MODS}). */
    public static boolean oneWorldOnly(String namespace) {
        for (String m : ONE_WORLD_MODS) {
            if (namespace.startsWith(m)) {
                return true;
            }
        }
        return false;
    }

    @javax.annotation.Nullable
    private static String oneWorldMod(net.minecraft.world.level.block.state.BlockState s) {
        net.minecraft.resources.ResourceLocation id = net.minecraftforge.registries.ForgeRegistries.BLOCKS.getKey(s.getBlock());
        if (id == null) {
            return null;
        }
        for (String m : ONE_WORLD_MODS) {
            if (id.getNamespace().startsWith(m)) {
                return id.getNamespace();
            }
        }
        return null;
    }

    /** The shape of the move being asked about (RL-16 S5): only its positions go; null while asking about a whole box. */
    @javax.annotation.Nullable
    private static Mask asking;

    /** Whether {@code pos} goes with the move being asked about: inside the box, and inside its shape if it has one. */
    public static boolean goes(Box box, BlockPos pos) {
        return box.contains(pos) && (asking == null || asking.test(pos));
    }

    /** As {@link #refusal(ServerLevel, Box, Box)} for a move of only the positions {@code mask} holds. */
    public static String refusal(ServerLevel level, Box from, Box to, @javax.annotation.Nullable Mask mask) {
        Mask before = asking;
        asking = mask;
        try {
            return refusal(level, from, to);
        } finally {
            asking = before;
        }
    }

    public static String refusal(ServerLevel level, Box from, Box to) {
        BlockPos never = BoxScan.find(level, from, st -> neverMoved(net.minecraftforge.registries.ForgeRegistries.BLOCKS.getKey(st.getBlock())), p -> goes(from, p));
        if (never != null) {
            return "The " + net.minecraftforge.registries.ForgeRegistries.BLOCKS.getKey(level.getBlockState(never).getBlock()) + " block at "
                    + never.toShortString() + " is never moved." + (level.getBlockState(never).getBlock().getDescriptionId().startsWith("block.xycraft_machines.")
                    ? " Empty the tank and take its valves away first." : "");
        }
        // Q51: a block no one can break (bedrock, barriers, end portal frames) never moves; BSP-Core's own are its handler's to name
        BlockPos hard = BoxScan.find(level, from, RelocationHandlers::unbreakable, p -> goes(from, p));
        if (hard != null) {
            return "The " + net.minecraftforge.registries.ForgeRegistries.BLOCKS.getKey(level.getBlockState(hard).getBlock()) + " block at "
                    + hard.toShortString() + " cannot be broken and is never moved.";
        }
        java.util.List<? extends String> notSafe = com.mrgregles.bsp_core.BSPConfig.getOr(com.mrgregles.bsp_core.BSPConfig.RELOCATION_NOT_SAFE, java.util.List.of());
        if (!notSafe.isEmpty()) { // RL-14b: what an admin marked not safe to move yet
            BlockPos at = BoxScan.find(level, from, st -> RelocationSettings.notSafe(net.minecraftforge.registries.ForgeRegistries.BLOCKS.getKey(st.getBlock()), notSafe), p -> goes(from, p));
            if (at != null) {
                return "The " + net.minecraftforge.registries.ForgeRegistries.BLOCKS.getKey(level.getBlockState(at).getBlock()) + " block at " + at.toShortString()
                        + " is marked not safe to move yet.";
            }
        }
        if (!from.dimension().equals(to.dimension())) {
            BlockPos at = BoxScan.find(level, from, st -> oneWorldMod(st) != null, p -> goes(from, p));
            if (at != null) {
                return "The " + oneWorldMod(level.getBlockState(at)) + " block at " + at.toShortString() + " cannot move to another world yet.";
            }
        }
        if (!NOT_STARTED.isEmpty()) { // RL-A9j
            BlockPos at = BoxScan.find(level, from, st -> notStarted(st) != null, p -> goes(from, p));
            if (at != null) {
                return "The " + net.minecraftforge.registries.ForgeRegistries.BLOCKS.getKey(level.getBlockState(at).getBlock()) + " block at " + at.toShortString()
                        + " is of a version BSP-Core cannot move yet (" + notStarted(level.getBlockState(at)) + ").";
            }
        }
        for (RelocationHandler h : ALL) {
            String why;
            try {
                why = h.refusal(level, from, to);
            } catch (RuntimeException | LinkageError e) { // RL-A9j: what cannot be looked at is not moved
                BSPCore.LOGGER.error("BSP-Core relocation: the {} handler could not look at {}", h.name(), from, e);
                why = "What " + h.name() + " keeps here could not be read, so nothing moves.";
            }
            if (why != null) {
                return why;
            }
        }
        return null;
    }

    /** Errors from {@link #beforeRemove} and {@link #notes}, each once, until {@link #heard} takes them. Server thread only. */
    private static final java.util.Set<String> HEARD = new java.util.LinkedHashSet<>();
    private static final int HEARD_MOST = 20;

    /** The errors since the last call, for whoever moves the blocks to tell; they are forgotten here. */
    static List<String> heard() {
        List<String> out = List.copyOf(HEARD);
        HEARD.clear();
        return out;
    }

    /** {@code errors} with those {@link #heard} since the last call, each once. */
    static List<String> heard(List<String> errors) {
        if (HEARD.isEmpty()) {
            return errors;
        }
        java.util.LinkedHashSet<String> all = new java.util.LinkedHashSet<>(errors);
        all.addAll(heard());
        return new ArrayList<>(all);
    }

    private static void hear(RelocationHandler h, Throwable e) {
        if (HEARD.size() < HEARD_MOST) {
            HEARD.add(h.name() + ": " + e);
        }
    }

    /** Every handler's {@link RelocationHandler#beforeRemove}; an error is logged, never thrown (the block goes anyway), and told by {@link #heard}. */
    public static void beforeRemove(ServerLevel level, net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.entity.BlockEntity be) {
        for (RelocationHandler h : ALL) {
            try {
                h.beforeRemove(level, pos, be);
            } catch (RuntimeException | LinkageError e) {
                BSPCore.LOGGER.error("BSP-Core relocation: the {} handler failed before {} was taken out of {}", h.name(), be, pos.toShortString(), e);
                hear(h, e);
            }
        }
    }

    /** RL-A9i: the first position in {@code box} that goes with the move being asked about (its shape's only) and whose block matches, or null. */
    @Nullable
    public static BlockPos find(ServerLevel level, Box box, java.util.function.Predicate<BlockState> match) {
        return BoxScan.find(level, box, match, p -> goes(box, p));
    }

    /** RL-A9i: a stopped move of {@code from}'s blocks was forgotten: what the handlers noted as they were lifted is dropped. */
    public static void forgotten(net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> world, Box from) {
        for (RelocationHandler h : ALL) {
            h.forgotten(world, from);
        }
    }

    public static void rewrite(ServerLevel level, BlockState state, CompoundTag tag, Shift shift) {
        for (RelocationHandler h : ALL) {
            h.rewrite(level, state, tag, shift);
        }
    }

    /** Runs every handler's {@link RelocationHandler#moved}; returns the errors, as text for the journal (empty when none). */
    /** RL-A7e: each handler's {@link RelocationHandler#note}, by handler name, as text (kept in the journal). */
    public static java.util.Map<String, String> notes(ServerLevel level, Box from) {
        java.util.Map<String, String> out = new java.util.LinkedHashMap<>();
        for (RelocationHandler h : ALL) {
            try {
                CompoundTag t = h.note(level, from);
                if (t != null && !t.isEmpty()) {
                    out.put(h.name(), t.toString());
                }
            } catch (RuntimeException | LinkageError e) {
                BSPCore.LOGGER.error("BSP-Core relocation: the {} handler could not note what it lifted from {}", h.name(), from, e);
                hear(h, e);
            }
        }
        return out;
    }

    /** RL-A7e: gives each handler back its note ({@link RelocationHandler#restoreNote}); returns the errors. */
    public static List<String> restoreNotes(ServerLevel level, Box home, java.util.Map<String, String> notes) {
        List<String> errors = new ArrayList<>();
        for (RelocationHandler h : ALL) {
            String text = notes.get(h.name());
            if (text == null) {
                continue;
            }
            try {
                h.restoreNote(level, home, net.minecraft.nbt.TagParser.parseTag(text));
            } catch (com.mojang.brigadier.exceptions.CommandSyntaxException | RuntimeException | LinkageError e) {
                BSPCore.LOGGER.error("BSP-Core relocation: the {} handler could not give back its note at {}", h.name(), home, e);
                errors.add(h.name() + ": " + e);
            }
        }
        forgotten(level.dimension(), home); // what the stopped move noted in memory too (a server that never went down)
        return errors;
    }

    /** {@link RelocationHandler#tidy} for every mod; returns the errors. */
    static List<String> tidy(ServerLevel level, Box box, java.util.function.Predicate<BlockPos> inside) {
        List<String> errors = new ArrayList<>();
        for (RelocationHandler h : ALL) {
            try {
                h.tidy(level, box, inside);
            } catch (RuntimeException | LinkageError e) {
                BSPCore.LOGGER.error("BSP-Core relocation: the {} handler could not tidy its records for {}", h.name(), box, e);
                errors.add(h.name() + ": " + e);
            }
        }
        return errors;
    }

    public static List<String> moved(ServerLevel level, Shift shift) {
        List<String> errors = new ArrayList<>();
        for (RelocationHandler h : ALL) {
            try {
                h.moved(level, shift);
            } catch (RuntimeException | LinkageError e) {
                BSPCore.LOGGER.error("BSP-Core relocation: the {} handler failed after {} moved by {}", h.name(), shift.from(), shift.offset().toShortString(), e);
                errors.add(h.name() + ": " + e);
            }
        }
        return errors;
    }
}
