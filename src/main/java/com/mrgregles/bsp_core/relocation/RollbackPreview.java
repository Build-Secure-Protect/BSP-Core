package com.mrgregles.bsp_core.relocation;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;

/**
 * FR-5: what a full rollback (or undoing one) would do, worked out from the copy it would use and the two places as they stand, with
 * nothing changed. The places' chunks may have to load first, so the answer comes a moment later.
 */
@Mod.EventBusSubscriber(modid = BSPCore.MODID)
public final class RollbackPreview {
    private static final int SHOWN = 8;
    /** Ticks the chunks get to load. */
    private static final int WAIT = 20 * 60;
    private static final List<RollbackPreview> WAITING = new ArrayList<>();

    public final String id;
    public final boolean undo;
    /** Why it can't be done as things stand, whatever the admin chooses; null when it can. */
    @Nullable
    public String refused;
    /** It stopped partway before: running it goes on with it, and nothing was compared. */
    public boolean goesOn;
    /** Blocks built since where the base goes: it needs "replace". */
    public int built;
    public final List<BlockPos> builtAt = new ArrayList<>();
    /** The base's blocks that are gone where it stands now, that are another block now, and blocks added there since. */
    public int gone, changed, added;
    /** Items the copy has and the base has not now (they come back, and may be somewhere else too), and the other way round (they go). */
    public final Map<String, Long> itemsBack = new TreeMap<>(), itemsGo = new TreeMap<>();
    /** The base's own totems that were taken since: they are not made again. */
    public int totemsNotBack;
    public int mobs, players;
    /** Storages that share what is in them with blocks elsewhere: they come home as they stand now. */
    public int linked;
    /** Blocks whose mod keeps their contents somewhere else in the world save: not in the copy. */
    public final Map<String, Integer> notCovered = new TreeMap<>();

    /** What the mods have to say of what goes back with the base (contents that others may use too). */
    public final List<String> warnings = new ArrayList<>();

    private final MinecraftServer server;
    private final Consumer<RollbackPreview> done;
    @Nullable
    private Restorer look;
    private int waited;

    private RollbackPreview(MinecraftServer server, String id, boolean undo, Consumer<RollbackPreview> done) {
        this.server = server;
        this.id = id;
        this.undo = undo;
        this.done = done;
    }

    /** Works one out; {@code done} has it later in this tick or a following one (server thread). */
    public static void start(MinecraftServer server, String id, boolean undo, Consumer<RollbackPreview> done) {
        RollbackPreview p = new RollbackPreview(server, id, undo, done);
        p.refused = undo ? Restorer.undoRefusal(server, id) : Restorer.rollbackRefusal(server, id);
        if (p.refused == null) {
            RelocationJournal j = Backups.journal(server, id);
            p.goesOn = j.state.unfinished();
            p.failed = j.handlerErrors();
        }
        if (p.refused != null || p.goesOn) {
            done.accept(p);
            return;
        }
        try {
            p.look = Restorer.look(server, id, undo);
        } catch (IOException | RuntimeException e) {
            BSPCore.LOGGER.error("BSP-Core relocation: the backup of {} could not be read for a preview", id, e);
            p.refused = "The backup of " + id + " could not be read: " + e.getMessage();
            done.accept(p);
            return;
        }
        WAITING.add(p);
    }

    /** Whether it can run, once "replace" is chosen if {@link #built} is not 0. */
    public boolean possible() {
        return refused == null;
    }

    private void compare() {
        String way = look.foreignTotems();
        if (way != null) {
            refused = "It can't start: " + way + ". Have it moved first.";
        }
        List<BlockPos> since = look.builtSince();
        built = since.size();
        builtAt.addAll(since.subList(0, Math.min(SHOWN, since.size())));
        look.compare(this);
        players = look.playersInBase();
        mobs = look.mobCount();
    }

    /** One position: what the copy has there and what stands there now. */
    void block(BlockState was, @Nullable CompoundTag wasData, BlockState now, @Nullable CompoundTag nowData, boolean groundNow) {
        boolean none = RawBlocks.empty(now) || groundNow;
        if (RawBlocks.empty(was)) {
            added += none ? 0 : 1;
        } else if (!now.is(was.getBlock())) {
            if (none) {
                gone++;
            } else {
                changed++;
            }
            if (was.is(ModBlocks.SHATTER_TOTEM.get())) {
                totemsNotBack++;
                wasData = null;
            }
        }
        if (shared(was) || Outside.shared(wasData) || now.is(was.getBlock()) && Outside.shared(nowData)) {
            linked++;
            return;
        }
        items(wasData, 1);
        items(nowData, -1);
        String where = outside(was);
        if (where != null && !look.covers(where.substring(0, where.indexOf(':')))) {
            notCovered.merge(where, 1, Integer::sum);
        }
    }

    /** FR-6: what the mods keep outside the blocks, in the copy and now. */
    void kept(CompoundTag was, CompoundTag now) {
        items(was, 1);
        items(now, -1);
    }

    private final Map<String, Long> balance = new TreeMap<>();

    /** Every item stack in saved data, however deep (a shulker box in a chest), counted {@code sign} times. */
    private void items(@Nullable Tag tag, int sign) {
        if (tag instanceof CompoundTag c) {
            if (c.contains("id", Tag.TAG_STRING) && c.contains("Count", Tag.TAG_ANY_NUMERIC)) {
                ResourceLocation item = ResourceLocation.tryParse(c.getString("id"));
                long count = c.contains("realCount", Tag.TAG_INT) ? c.getInt("realCount") // Sophisticated Storage's stacks go over 127, and a dank's
                        : c.contains("ExtendedCount", Tag.TAG_INT) ? c.getInt("ExtendedCount") : c.getLong("Count");
                if (item != null && ForgeRegistries.ITEMS.containsKey(item) && count > 0 && !item.toString().equals("minecraft:air")) {
                    balance.merge(item.toString(), sign * count, Long::sum);
                }
            }
            if (c.contains("Id", Tag.TAG_STRING) && c.contains("Quantity", Tag.TAG_INT)) { // Refined Storage's own way, on its disks
                ResourceLocation item = ResourceLocation.tryParse(c.getString("Id"));
                if (item != null && ForgeRegistries.ITEMS.containsKey(item) && c.getInt("Quantity") > 0) {
                    balance.merge(item.toString(), sign * (long) c.getInt("Quantity"), Long::sum);
                }
            }
            if (c.contains("Stack", Tag.TAG_COMPOUND) && c.contains("Amount", Tag.TAG_INT)) { // Industrial Foregoing's backpack slot: the stack says 1
                String of = c.getCompound("Stack").getString("id");
                if (c.getInt("Amount") > 0 && !of.equals("minecraft:air") && ResourceLocation.tryParse(of) != null) {
                    balance.merge(of, sign * (long) c.getInt("Amount"), Long::sum);
                }
                return;
            }
            if (c.contains("keys", Tag.TAG_LIST) && c.contains("amts", Tag.TAG_LONG_ARRAY)) { // AE2's cells, and AE2 Things' disks
                ListTag keys = c.getList("keys", Tag.TAG_COMPOUND);
                long[] counts = c.getLongArray("amts");
                for (int i = 0; i < Math.min(keys.size(), counts.length); i++) {
                    if (keys.getCompound(i).getString("#c").equals("ae2:i") && counts[i] > 0) {
                        balance.merge(keys.getCompound(i).getString("id"), sign * counts[i], Long::sum);
                    }
                }
            }
            for (String k : c.getAllKeys()) {
                if (!k.equals(PlaceCopy.KEPT)) {
                    items(c.get(k), sign);
                }
            }
        } else if (tag instanceof ListTag l) {
            for (Tag t : l) {
                items(t, sign);
            }
        }
    }

    /** The id of a block whose contents its mod keeps outside the block (the world's data folder), or null. Whether a backup has them: {@link Restorer#covers}. */
    @Nullable
    public static String outside(BlockState s) {
        if (!s.hasBlockEntity()) {
            return null;
        }
        ResourceLocation key = ForgeRegistries.BLOCKS.getKey(s.getBlock());
        if (key == null) {
            return null;
        }
        String p = key.getPath();
        boolean out = switch (key.getNamespace()) {
            case "refinedstorage" -> p.contains("disk") || p.contains("storage_block") || p.contains("portable_grid");
            case "extrastorage" -> p.contains("disk") || p.contains("block") || p.contains("storage");
            case "sophisticatedbackpacks", "dankstorage", "rftoolsstorage", "compactmachines" -> true;
            case "rftoolspower" -> p.contains("cell");
            case "mekanism", "mekanismgenerators" -> p.contains("personal") || p.contains("dynamic") || p.contains("boiler") || p.contains("induction")
                    || p.contains("sps") || p.contains("evaporation") || p.contains("fission") || p.contains("fusion") || p.contains("turbine");
            case "xycraft_machines" -> p.equals("valve");
            default -> false;
        };
        return out ? key.toString() : null;
    }

    /**
     * Whether {@code s} only leads to contents shared by every block or player on its channel, wherever they are. The block goes and comes
     * back with its channel; what is in it is never touched (owner, 2026-12-26).
     */
    public static boolean shared(BlockState s) {
        ResourceLocation key = s.hasBlockEntity() ? ForgeRegistries.BLOCKS.getKey(s.getBlock()) : null;
        if (key == null) {
            return false;
        }
        String p = key.getPath();
        return switch (key.getNamespace()) {
            case "powah" -> p.startsWith("ender_cell") || p.startsWith("ender_gate");
            case "functionalstorage" -> p.equals("ender_drawer");
            case "enderstorage", "endertanks", "enderchests" -> true;
            case "nuclearscience" -> p.equals("quantumcapacitor");
            case "bsp_core" -> p.equals("rift_chest");
            case "minecraft" -> p.equals("ender_chest");
            default -> false;
        };
    }

    /** What the record says mods could not do. */
    private List<String> failed = List.of();

    /** For staff: what it does, in sentences; how to go on is the caller's to say. */
    public List<String> lines() {
        List<String> out = new ArrayList<>();
        String what = undo ? "Undoing the rollback of " + id : "Full rollback of " + id;
        if (refused != null) {
            out.add(what + ": not possible now. " + refused);
        }
        if (goesOn) {
            out.add(what + " stopped partway: running it goes on with it.");
        }
        if (goesOn || refused != null && look == null) {
            return out;
        }
        if (refused == null) {
            out.add(undo ? what + ": the base goes back to " + (look.isInPlace() ? "how it was" : "the landing as it was") + " just before the rollback."
                    : look.isInPlace() ? what + ": the base is home already, by a restore. It is put right there as it was just before the jump; the landing is left alone."
                    : what + ": the base goes back to its old place as it was just before the jump.");
        }
        String base = undo || look.isInPlace() ? "at the old place" : "at the landing";
        out.add("The base " + base + " now, against the copy: " + gone + " blocks gone, " + changed + " changed, " + added + " added. All of that is put back as it was.");
        if (!itemsBack.isEmpty()) {
            out.add("Items that come back, and may also be in someone's hands: " + counts(itemsBack) + ".");
        }
        if (!itemsGo.isEmpty()) {
            out.add((undo ? "Items in the base now that go: " : "Items put in since that go: ") + counts(itemsGo) + ".");
        }
        if (totemsNotBack > 0) {
            out.add(totemsNotBack + " Shatter Totem(s) taken since: not made again.");
        }
        out.add(mobs + " mobs, frames and carts come back as they were. " + players + " player(s) in the base go along to a safe spot; their inventories are not touched.");
        if (built > 0) {
            StringBuilder b = new StringBuilder();
            builtAt.forEach(p -> b.append(b.length() > 0 ? "; " : "").append(p.toShortString()));
            out.add(built + " blocks were built " + (look.isInPlace() ? "in the base" : undo ? "at the landing" : "at the old place") + " since: " + b + (built > builtAt.size() ? "; ..." : "")
                    + ". It refuses unless you choose to replace them.");
        }
        if (linked > 0) {
            out.add(linked + " linked storages share what is in them with other places: they come back linked, and their contents stay as they are now.");
        }
        out.addAll(warnings);
        if (!failed.isEmpty()) {
            out.add("Mods that failed in the jump, or as it was put back since: " + String.join("; ", failed) + ".");
        }
        if (!notCovered.isEmpty()) {
            Map<String, Long> n = new TreeMap<>();
            notCovered.forEach((k, v) -> n.put(k, (long) v));
            out.add("NOT covered, these keep their contents outside the block: " + counts(n) + ". The blocks go; what is in them stays as it is now.");
        }
        out.add(undo ? "Both places are saved first. That copy can't be put back in the game: what was done in the base since the rollback is lost."
                : "Both places are saved first, so it can be undone.");
        return out;
    }

    private static String counts(Map<String, Long> all) {
        StringBuilder b = new StringBuilder();
        all.entrySet().stream().sorted(Map.Entry.<String, Long>comparingByValue(Comparator.reverseOrder()).thenComparing(Map.Entry.comparingByKey())).limit(SHOWN)
                .forEach(e -> b.append(b.length() > 0 ? ", " : "").append(e.getValue()).append(' ').append(e.getKey()));
        return b + (all.size() > SHOWN ? ", and " + (all.size() - SHOWN) + " more kinds" : "");
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || WAITING.isEmpty()) {
            return;
        }
        for (RollbackPreview p : List.copyOf(WAITING)) {
            if (!p.look.lookReady()) {
                if (++p.waited < WAIT) {
                    continue;
                }
                p.refused = "The chunks of the two places did not load in a minute; try again.";
            }
            WAITING.remove(p);
            try {
                // it may have been started, forgotten or changed while the chunks loaded
                String now = p.refused != null ? p.refused : p.undo ? Restorer.undoRefusal(p.server, p.id) : Restorer.rollbackRefusal(p.server, p.id);
                if (now != null) {
                    p.refused = now;
                    p.look.lookDone();
                    p.look = null;
                } else {
                    p.compare();
                    p.balance.forEach((k, v) -> {
                        if (v != 0) {
                            (v > 0 ? p.itemsBack : p.itemsGo).put(k, Math.abs(v));
                        }
                    });
                }
            } catch (RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core relocation: the preview for {} failed", p.id, e);
                p.refused = "The two places could not be compared (see the server log).";
            }
            if (p.look != null) {
                p.look.lookDone();
            }
            p.done.accept(p);
        }
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        WAITING.forEach(p -> p.look.lookDone());
        WAITING.clear();
    }
}
