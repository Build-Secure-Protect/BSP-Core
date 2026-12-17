package com.mrgregles.bsp_core.raid;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.compat.DankStorageCompat;
import com.mrgregles.bsp_core.compat.SophisticatedBackpacksCompat;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.IItemHandlerModifiable;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Raid kit gear kept in storage items whose contents live in the world's saved data, not in the item's tag (Sophisticated Backpacks,
 * Dank Storage), where {@link RaidMark#isKitItem} cannot see it. {@link #remove} empties every stored slot holding kit gear in the
 * storage items among some stacks, storage inside storage and storage inside a container item's tag (a backpack in a shulker box)
 * included, and the items kept in a storage's upgrades; {@link #pullOut} takes kit gear out of the storage items a player holds or
 * wears. Each storage kind is an {@link Opener}; the two mods' openers do nothing when their mod is absent. A storage slot is always
 * emptied first and read back before anything is counted or handed over, so a slot that refuses the change never yields a copy.
 */
public final class RaidStorage {
    private RaidStorage() {}

    /** A storage item's live slots. */
    public interface Stored {
        int size();

        ItemStack get(int slot);

        /** Puts a stack in the slot (empty to empty it, however many it held). A slot may refuse; read it back to know. */
        void set(int slot, ItemStack stack);
    }

    /** One kind of storage item. */
    public interface Opener {
        /** A key naming this storage's contents (two stacks sharing contents share it), or null when the stack is not this kind. */
        @Nullable
        String key(ItemStack stack);

        /** The live slots of a stack {@link #key} named, or null when they cannot be reached. */
        @Nullable
        Stored open(ItemStack stack, ServerLevel level);

        /**
         * Removes kit gear kept in the storage's other parts (a backpack's upgrades hold real items in their own tags: a crafting grid,
         * a furnace's input and fuel); returns how many stacks went. None by default.
         */
        default int removeFromExtras(ItemStack stack, ServerLevel level) {
            return 0;
        }
    }

    /** Sophisticated Backpacks: the backpack's wrapper handlers, so a backpack in use keeps the change. */
    static final Opener BACKPACKS = new Opener() {
        @Override
        public String key(ItemStack stack) {
            return SophisticatedBackpacksCompat.contentsUuid(stack).map(u -> "backpack:" + u).orElse(null);
        }

        @Override
        public Stored open(ItemStack stack, ServerLevel level) {
            IItemHandlerModifiable h = SophisticatedBackpacksCompat.slots(stack);
            return h == null ? null : handler(h);
        }

        @Override
        public int removeFromExtras(ItemStack stack, ServerLevel level) {
            IItemHandlerModifiable upgrades = SophisticatedBackpacksCompat.upgradeSlots(stack);
            return upgrades == null ? 0 : stripTags(handler(upgrades));
        }
    };

    /** Dank Storage: the frequency's shared inventory. */
    static final Opener DANKS = new Opener() {
        @Override
        public String key(ItemStack stack) {
            int f = DankStorageCompat.frequency(stack);
            return f < 0 ? null : "dank:" + f;
        }

        @Override
        public Stored open(ItemStack stack, ServerLevel level) {
            DankStorageCompat.Slots s = DankStorageCompat.slots(stack, level);
            return s == null ? null : new Stored() {
                @Override
                public int size() {
                    return s.size();
                }

                @Override
                public ItemStack get(int slot) {
                    return s.get(slot);
                }

                @Override
                public void set(int slot, ItemStack stack) {
                    s.set(slot, stack);
                }
            };
        }
    };

    private static final List<Opener> OPENERS = new CopyOnWriteArrayList<>(List.of(BACKPACKS, DANKS));

    /** Adds a stand-in storage kind (GameTests only; a stand-in matches only its own test items). */
    public static void addOpenerForTests(Opener opener) {
        if (!OPENERS.contains(opener)) {
            OPENERS.add(opener);
        }
    }

    /** Slots of an item handler as {@link Stored}. */
    public static Stored handler(IItemHandlerModifiable h) {
        return new Stored() {
            @Override
            public int size() {
                return h.getSlots();
            }

            @Override
            public ItemStack get(int slot) {
                return h.getStackInSlot(slot);
            }

            @Override
            public void set(int slot, ItemStack stack) {
                h.setStackInSlot(slot, stack);
            }
        };
    }

    /** How deep the search for storage items inside container items' tags goes. */
    private static final int MAX_DEPTH = 8;

    /**
     * Empties every stored slot holding kit gear in the storage items among {@code roots}, in storage inside them (a backpack in a
     * backpack, a dank in a backpack), in storage inside container items' tags (a backpack in a shulker box), and in the storages'
     * upgrades, each storage once. A storage item that is itself kit gear is left to the caller (it goes whole). A storage that
     * fails is logged and skipped. Returns how many stacks went.
     */
    public static int remove(Collection<ItemStack> roots, ServerLevel level) {
        Deque<ItemStack> todo = new ArrayDeque<>(roots);
        Set<String> opened = new HashSet<>();
        int n = 0;
        while (!todo.isEmpty()) {
            ItemStack stack = todo.poll();
            if (stack.isEmpty() || RaidMark.isKitItem(stack)) {
                continue;
            }
            Kind kind = kindOf(stack);
            Stored s = kind == null || opened.contains(kind.key) ? null : open(kind, stack, level);
            if (s != null) {
                opened.add(kind.key);
                try {
                    for (int i = 0; i < s.size(); i++) {
                        ItemStack in = s.get(i);
                        if (RaidMark.isKitItem(in)) {
                            if (emptied(s, i)) {
                                n++;
                            }
                        } else if (!in.isEmpty()) {
                            todo.add(in);
                        }
                    }
                    n += kind.opener.removeFromExtras(stack, level);
                } catch (RuntimeException | LinkageError e) {
                    BSPCore.LOGGER.warn("Raid kits: storage {} could not be checked for raid kit gear: {}", kind.key, e.toString());
                }
            } else if (stack.hasTag()) { // a container item, or storage that could not be opened: look through its tag
                List<ItemStack> nested = new ArrayList<>();
                itemsIn(stack.getTag(), nested, 0);
                todo.addAll(nested);
            }
        }
        return n;
    }

    /**
     * Takes kit gear out of the storage items among {@code roots} (not storage inside them: only a held or worn storage item picks
     * things up) and gives it to the player: into free slots of the main inventory, placed there directly so no pickup hook takes it
     * back, in stacks of the item's own size; what finds no free slot is dropped at the player's feet, still marked. Returns how many
     * stacks were handed over.
     */
    public static int pullOut(Collection<ItemStack> roots, ServerPlayer player) {
        Inventory inv = player.getInventory();
        ServerLevel level = player.serverLevel();
        Set<String> opened = new HashSet<>();
        int n = 0;
        for (ItemStack stack : roots) {
            if (stack.isEmpty() || RaidMark.isKitItem(stack)) {
                continue;
            }
            Kind kind = kindOf(stack);
            Stored s = kind == null || opened.contains(kind.key) ? null : open(kind, stack, level);
            if (s == null) {
                continue;
            }
            opened.add(kind.key);
            try {
                for (int i = 0; i < s.size(); i++) {
                    ItemStack in = s.get(i);
                    if (!RaidMark.isKitItem(in)) {
                        continue;
                    }
                    ItemStack gear = in.copy();
                    if (!emptied(s, i)) {
                        continue; // the slot refused: nothing is handed over, so nothing is copied
                    }
                    while (!gear.isEmpty()) {
                        ItemStack part = gear.split(Math.min(gear.getCount(), gear.getMaxStackSize()));
                        int free = inv.getFreeSlot();
                        if (free >= 0) {
                            inv.setItem(free, part);
                        } else {
                            player.drop(part, false);
                        }
                        n++;
                    }
                }
            } catch (RuntimeException | LinkageError e) {
                BSPCore.LOGGER.warn("Raid kits: storage {} could not be checked for raid kit gear: {}", kind.key, e.toString());
            }
        }
        return n;
    }

    /** Empties slot {@code i} and reads it back: true when it is empty now. */
    private static boolean emptied(Stored s, int i) {
        s.set(i, ItemStack.EMPTY);
        return s.get(i).isEmpty();
    }

    /**
     * Strips kit gear from the tags of the stacks in {@code s} that hold some (upgrade items keep real items in their own tags), each
     * stack put back changed and read back. Returns how many marked item entries went.
     */
    public static int stripTags(Stored s) {
        int n = 0;
        for (int i = 0; i < s.size(); i++) {
            ItemStack up = s.get(i);
            if (!RaidMark.isKitItem(up)) {
                continue;
            }
            if (RaidMark.isMarked(up)) { // the upgrade itself is kit gear
                if (emptied(s, i)) {
                    n++;
                }
                continue;
            }
            ItemStack changed = up.copy();
            int gone = RaidMark.strip(changed.getTag());
            if (gone > 0) {
                s.set(i, changed);
                if (!RaidMark.isKitItem(s.get(i))) {
                    n += gone;
                }
            }
        }
        return n;
    }

    /** True when any storage kind could be present (a mod is loaded, or a stand-in was added): else the checks are skipped. */
    /**
     * The stacks a storage item keeps outside its own tag (a Sophisticated Backpack's, a dank's), copies read without changing anything;
     * empty for any other item and when the storage cannot be opened. Server thread only. Used by the Rift Chest's rules.
     */
    public static List<ItemStack> storedIn(ItemStack stack, ServerLevel level) {
        Kind kind = kindOf(stack);
        Stored s = kind == null ? null : open(kind, stack, level);
        if (s == null) {
            return List.of();
        }
        List<ItemStack> out = new ArrayList<>();
        for (int i = 0; i < s.size(); i++) {
            ItemStack x = s.get(i);
            if (!x.isEmpty()) {
                out.add(x.copy());
            }
        }
        return out;
    }

    /** The item stacks saved anywhere in a stack's tag (a shulker box's, a bundle's, a backpack upgrade's), outermost first. */
    public static List<ItemStack> itemsInTag(CompoundTag tag) {
        List<ItemStack> out = new ArrayList<>();
        itemsIn(tag, out, 0);
        return out;
    }

    static boolean anyKind() {
        return OPENERS.size() > 2 || SophisticatedBackpacksCompat.present() || DankStorageCompat.present();
    }

    private record Kind(Opener opener, String key) {}

    @Nullable
    private static Kind kindOf(ItemStack stack) {
        for (Opener o : OPENERS) {
            String key = o.key(stack);
            if (key != null) {
                return new Kind(o, key);
            }
        }
        return null;
    }

    @Nullable
    private static Stored open(Kind kind, ItemStack stack, ServerLevel level) {
        try {
            return kind.opener.open(stack, level);
        } catch (RuntimeException | LinkageError e) {
            BSPCore.LOGGER.warn("Raid kits: storage {} could not be opened: {}", kind.key, e.toString());
            return null;
        }
    }

    /** The item stacks saved in a tag tree (a shulker box's or bundle's items), outermost first. */
    private static void itemsIn(Tag tag, List<ItemStack> out, int depth) {
        if (depth > MAX_DEPTH) {
            return;
        }
        if (tag instanceof CompoundTag c) {
            if (c.contains("id", Tag.TAG_STRING) && c.contains("Count")) {
                ItemStack s = ItemStack.of(c);
                if (!s.isEmpty()) {
                    out.add(s);
                    return; // its own tag is searched when the stack is
                }
            }
            for (String key : c.getAllKeys()) {
                itemsIn(c.get(key), out, depth + 1);
            }
        } else if (tag instanceof ListTag l) {
            for (Tag t : l) {
                itemsIn(t, out, depth + 1);
            }
        }
    }
}
