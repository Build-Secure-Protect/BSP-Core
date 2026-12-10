package com.mrgregles.bsp_core.gametest;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.api.BspRaidKits;
import com.mrgregles.bsp_core.compat.DankStorageCompat;
import com.mrgregles.bsp_core.compat.SophisticatedBackpacksCompat;
import com.mrgregles.bsp_core.raid.RaidKitGuard;
import com.mrgregles.bsp_core.raid.RaidMark;
import com.mrgregles.bsp_core.raid.RaidStorage;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * GameTests for raid kit gear kept in storage items whose contents live in the world's saved data (BSP-InventorySync request RK-IS1):
 * removal at logout, at the login settle and through the api from every carried backpack and dank, nested ones included, and kit gear
 * moved out of held or worn storage into the inventory. The rules are checked on a stand-in storage kind (a chest item with a
 * {@code BspStandInStorage} id in its tag, contents in memory) in every run; the {@code real_} tests run against Sophisticated Backpacks
 * and Dank Storage when {@code -PwithStorage} loads them, and pass as skipped otherwise. Batch {@code raid_kits}.
 */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class RaidStorageGameTests {
    private static final String EMPTY = "empty", BATCH = "raid_kits";
    private static final String STAND_IN = "BspStandInStorage";
    private static final Map<String, SimpleContainer> STAND_IN_CONTENTS = new ConcurrentHashMap<>();
    /** Stand-ins whose slots ignore a change to a slot that is not empty (as an Infinity upgrade's slots do). */
    private static final Set<String> STUBBORN = ConcurrentHashMap.newKeySet();
    /** Stand-ins' upgrade slots, whose stacks keep real items in their own tags. */
    private static final Map<String, SimpleContainer> STAND_IN_UPGRADES = new ConcurrentHashMap<>();

    /** The stand-in storage kind: contents by the id in the stack's tag, like a backpack's contentsUuid. */
    private static final RaidStorage.Opener STAND_IN_OPENER = new RaidStorage.Opener() {
        @Override
        public String key(ItemStack stack) {
            return stack.hasTag() && stack.getTag().contains(STAND_IN) ? "standin:" + stack.getTag().getString(STAND_IN) : null;
        }

        @Override
        public RaidStorage.Stored open(ItemStack stack, ServerLevel level) {
            String id = stack.getTag().getString(STAND_IN);
            SimpleContainer c = STAND_IN_CONTENTS.get(id);
            return c == null ? null : stored(c, STUBBORN.contains(id));
        }

        @Override
        public int removeFromExtras(ItemStack stack, ServerLevel level) {
            SimpleContainer up = STAND_IN_UPGRADES.get(stack.getTag().getString(STAND_IN));
            return up == null ? 0 : RaidStorage.stripTags(stored(up, false));
        }
    };

    private static RaidStorage.Stored stored(SimpleContainer c, boolean stubborn) {
            return new RaidStorage.Stored() {
                @Override
                public int size() {
                    return c.getContainerSize();
                }

                @Override
                public ItemStack get(int slot) {
                    return c.getItem(slot);
                }

                @Override
                public void set(int slot, ItemStack stack) {
                    if (!stubborn || c.getItem(slot).isEmpty()) {
                        c.setItem(slot, stack);
                    }
                }
            };
    }

    /** A stand-in storage item holding these stacks; its contents are {@link #contents} of its id. */
    private static ItemStack standIn(String id, ItemStack... held) {
        RaidStorage.addOpenerForTests(STAND_IN_OPENER);
        SimpleContainer c = new SimpleContainer(9);
        for (int i = 0; i < held.length; i++) {
            c.setItem(i, held[i]);
        }
        STAND_IN_CONTENTS.put(id, c);
        ItemStack s = new ItemStack(Items.CHEST);
        s.getOrCreateTag().putString(STAND_IN, id);
        return s;
    }

    private static void forget(String... ids) {
        for (String id : ids) {
            STAND_IN_CONTENTS.remove(id);
            STAND_IN_UPGRADES.remove(id);
            STUBBORN.remove(id);
        }
    }

    /** Marked item entities within 3 blocks of the player, discarded after counting. */
    private static int droppedKitStacks(ServerPlayer p) {
        List<ItemEntity> near = p.serverLevel().getEntitiesOfClass(ItemEntity.class, new AABB(p.blockPosition()).inflate(3), e -> RaidMark.isKitItem(e.getItem()));
        near.forEach(ItemEntity::discard);
        return near.size();
    }

    private static SimpleContainer contents(String id) {
        return STAND_IN_CONTENTS.get(id);
    }

    private static String fresh(String prefix) {
        return prefix + "_" + UUID.randomUUID();
    }

    private static ItemStack marked(Item item, int count) {
        return RaidMark.mark(new ItemStack(item, count), "k");
    }

    /** A shulker box holding {@code inside} in its tag, as a placed-and-broken box keeps it. */
    private static ItemStack shulkerHolding(ItemStack inside) {
        ItemStack box = new ItemStack(Items.SHULKER_BOX);
        CompoundTag item = inside.save(new CompoundTag());
        item.putByte("Slot", (byte) 0);
        ListTag items = new ListTag();
        items.add(item);
        CompoundTag bet = new CompoundTag();
        bet.put("Items", items);
        box.getOrCreateTag().put("BlockEntityTag", bet);
        return box;
    }

    private static int kitCount(SimpleContainer c) {
        int n = 0;
        for (int i = 0; i < c.getContainerSize(); i++) {
            if (RaidMark.isKitItem(c.getItem(i))) {
                n++;
            }
        }
        return n;
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void raid_storage_removal_empties_kit_gear_in_every_carried_storage(GameTestHelper h) {
        ServerPlayer p = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        String inner = fresh("inner"), pack = fresh("pack"), ender = fresh("ender"), boxed = fresh("boxed"), cursor = fresh("cursor"),
                off = fresh("off"), worn = fresh("worn"), grid = fresh("grid"), kitPack = fresh("kitpack");
        ItemStack innerStorage = standIn(inner, marked(Items.ARROW, 64), new ItemStack(Items.BREAD, 3));
        p.getInventory().setItem(4, standIn(pack, marked(Items.IRON_SWORD, 1), new ItemStack(Items.APPLE, 5), innerStorage));
        p.getEnderChestInventory().setItem(2, standIn(ender, marked(Items.IRON_HELMET, 1)));
        p.getInventory().setItem(9, shulkerHolding(standIn(boxed, marked(Items.IRON_AXE, 1), new ItemStack(Items.DIAMOND))));
        p.containerMenu.setCarried(standIn(cursor, marked(Items.GOLDEN_APPLE, 2)));
        p.setItemSlot(EquipmentSlot.OFFHAND, standIn(off, marked(Items.SHIELD, 1)));
        p.setItemSlot(EquipmentSlot.CHEST, standIn(worn, marked(Items.IRON_CHESTPLATE, 1)));
        p.inventoryMenu.getCraftSlots().setItem(0, standIn(grid, marked(Items.STICK, 4)));
        // a storage item that is kit gear itself goes whole, its contents untouched
        ItemStack kitStorage = RaidMark.mark(standIn(kitPack, marked(Items.IRON_PICKAXE, 1)), "k");
        p.getInventory().setItem(30, kitStorage);
        p.getInventory().setItem(31, marked(Items.IRON_SHOVEL, 1)); // loose kit gear, as before
        try {
        int n = BspRaidKits.removeKitItems(p);
        h.assertTrue(n == 10, "8 stored stacks, the kit storage item and the loose shovel went: " + n);
        h.assertTrue(kitCount(contents(pack)) == 0 && kitCount(contents(inner)) == 0 && kitCount(contents(ender)) == 0
                && kitCount(contents(boxed)) == 0 && kitCount(contents(cursor)) == 0 && kitCount(contents(off)) == 0
                && kitCount(contents(worn)) == 0 && kitCount(contents(grid)) == 0,
                "no storage carried in the inventory, a storage, the ender chest, a shulker box, the cursor, the offhand, armour or the grid keeps kit gear");
        h.assertTrue(contents(pack).getItem(1).is(Items.APPLE) && contents(pack).getItem(1).getCount() == 5
                && contents(inner).getItem(1).is(Items.BREAD) && contents(boxed).getItem(1).is(Items.DIAMOND),
                "their own things stay in storage");
        h.assertTrue(p.getInventory().getItem(4).is(Items.CHEST) && p.getInventory().getItem(9).is(Items.SHULKER_BOX)
                && p.getEnderChestInventory().getItem(2).is(Items.CHEST) && p.containerMenu.getCarried().is(Items.CHEST),
                "the storage items themselves stay");
        h.assertTrue(p.getInventory().getItem(30).isEmpty() && p.getInventory().getItem(31).isEmpty(), "kit gear outside storage goes as before");
        h.assertTrue(kitCount(contents(kitPack)) == 1, "a kit storage item's contents are left: it went whole");
        h.assertTrue(BspRaidKits.removeKitItems(p) == 0, "nothing left");
        } finally {
            forget(inner, pack, ender, boxed, cursor, off, worn, grid, kitPack);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void raid_storage_logout_and_settle_remove_stored_kit_gear(GameTestHelper h) {
        ServerPlayer p = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        String a = fresh("logout"), b = fresh("settle");
        p.getInventory().setItem(0, standIn(a, marked(Items.IRON_SWORD, 1), new ItemStack(Items.APPLE)));
        try {
        RaidKitGuard.onLogout(new PlayerEvent.PlayerLoggedOutEvent(p));
        h.assertTrue(kitCount(contents(a)) == 0 && contents(a).getItem(1).is(Items.APPLE), "leaving empties kit gear out of a carried storage, nothing else");
        // the settle runs after BSP-InventorySync has written restored storage contents into this server's saved data
        p.getEnderChestInventory().setItem(0, standIn(b, marked(Items.BOW, 1)));
        RaidKitGuard.onSettle(p);
        h.assertTrue(kitCount(contents(b)) == 0, "the login settle empties restored storage contents of kit gear");
        } finally {
            forget(a, b);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void raid_storage_kit_gear_is_pulled_out_of_held_storage(GameTestHelper h) {
        ServerPlayer p = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        Vec3 at = h.absoluteVec(new Vec3(1.5, 2, 1.5));
        p.moveTo(at.x, at.y, at.z);
        String held = fresh("held"), ender = fresh("ender"), nested = fresh("nested");
        ItemStack inner = standIn(nested, marked(Items.ARROW, 16));
        p.getInventory().setItem(0, standIn(held, new ItemStack(Items.APPLE), marked(Items.IRON_SWORD, 1), inner));
        p.getEnderChestInventory().setItem(0, standIn(ender, marked(Items.BOW, 1)));
        try {
            int moved = RaidKitGuard.pullOutOfStorage(p);
            h.assertTrue(moved == 1, "the held storage's sword moved: " + moved);
            h.assertTrue(contents(held).getItem(1).isEmpty() && contents(held).getItem(0).is(Items.APPLE), "the sword left the storage, the apple stayed");
            h.assertTrue(RaidMark.isKitItem(p.getInventory().getItem(1)) && p.getInventory().getItem(1).is(Items.IRON_SWORD), "the sword is in the first free slot, still marked");
            h.assertTrue(kitCount(contents(ender)) == 1 && kitCount(contents(nested)) == 1, "storage not held (the ender chest's, one inside another) is left to the removal");
            // no free slot: kit gear is dropped at the player's feet, still marked, and leaves the storage
            for (int i = 0; i < 36; i++) {
                if (p.getInventory().getItem(i).isEmpty()) {
                    p.getInventory().setItem(i, new ItemStack(Items.DIRT));
                }
            }
            contents(held).setItem(3, marked(Items.IRON_AXE, 1));
            h.assertTrue(RaidKitGuard.pullOutOfStorage(p) == 1 && kitCount(contents(held)) == 0, "with a full inventory the axe still leaves the storage");
            h.assertTrue(droppedKitStacks(p) == 1, "the axe lies at the player's feet, still marked");
            int n = BspRaidKits.removeKitItems(p);
            h.assertTrue(n == 3 && kitCount(contents(ender)) == 0 && kitCount(contents(nested)) == 0,
                    "leaving takes the bow, the arrows and the pulled-out sword: " + n);
        } finally {
            forget(held, ender, nested);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void raid_storage_a_slot_that_refuses_the_change_yields_no_copy(GameTestHelper h) {
        ServerPlayer p = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        String id = fresh("stubborn");
        p.getInventory().setItem(0, standIn(id, marked(Items.IRON_SWORD, 1)));
        STUBBORN.add(id);
        try {
            h.assertTrue(RaidKitGuard.pullOutOfStorage(p) == 0, "nothing is handed over from a slot that kept its gear");
            for (int i = 1; i < 36; i++) {
                h.assertTrue(!RaidMark.isKitItem(p.getInventory().getItem(i)), "no copy of the sword in the inventory");
            }
            h.assertTrue(BspRaidKits.removeKitItems(p) == 0, "a slot that kept its gear is not counted as emptied");
        } finally {
            forget(id);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void raid_storage_upgrades_lose_kit_gear_and_pictures_are_no_gear(GameTestHelper h) {
        ServerPlayer p = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        String id = fresh("upgraded");
        ItemStack storage = standIn(id, new ItemStack(Items.APPLE));
        // an upgrade keeping a crafting grid in its tag, as a backpack's crafting upgrade does, and an upgrade that is kit gear itself
        ItemStack grid = new ItemStack(Items.CRAFTING_TABLE);
        ListTag items = new ListTag();
        CompoundTag sword = marked(Items.IRON_SWORD, 1).save(new CompoundTag());
        sword.putInt("Slot", 0);
        CompoundTag stick = new ItemStack(Items.STICK, 2).save(new CompoundTag());
        stick.putInt("Slot", 1);
        items.add(sword);
        items.add(stick);
        CompoundTag inv = new CompoundTag();
        inv.put("Items", items);
        grid.getOrCreateTag().put("craftingInventory", inv);
        SimpleContainer upgrades = new SimpleContainer(3);
        upgrades.setItem(0, grid);
        upgrades.setItem(1, marked(Items.FURNACE, 1));
        upgrades.setItem(2, new ItemStack(Items.HOPPER));
        STAND_IN_UPGRADES.put(id, upgrades);
        // the front picture of a backpack showing kit gear (Sophisticated Backpacks' renderInfo) makes it no kit gear
        CompoundTag display = new CompoundTag();
        display.put("item", marked(Items.IRON_SWORD, 1).save(new CompoundTag()));
        CompoundTag render = new CompoundTag();
        render.put("itemDisplay", display);
        storage.getOrCreateTag().put("renderInfo", render);
        h.assertTrue(!RaidMark.isKitItem(storage), "a picture of kit gear is no kit gear");
        p.getInventory().setItem(0, storage);
        try {
            int n = BspRaidKits.removeKitItems(p);
            h.assertTrue(n == 2, "the sword in the upgrade's grid and the kit-gear upgrade went: " + n);
            ItemStack after = upgrades.getItem(0);
            h.assertTrue(after.is(Items.CRAFTING_TABLE) && !RaidMark.isKitItem(after)
                    && after.getTag().getCompound("craftingInventory").getList("Items", 10).size() == 1, "the grid keeps only its sticks: " + after.getTag());
            h.assertTrue(upgrades.getItem(1).isEmpty() && upgrades.getItem(2).is(Items.HOPPER), "the kit-gear upgrade went, the other stayed");
            h.assertTrue(p.getInventory().getItem(0).is(Items.CHEST) && contents(id).getItem(0).is(Items.APPLE), "the storage showing kit gear stays with its contents");
        } finally {
            forget(id);
        }
        h.succeed();
    }

    // ------------------------------------------------------------------ the real mods (-PwithStorage)

    @Nullable
    private static Item item(String id) {
        Item i = ForgeRegistries.ITEMS.getValue(new ResourceLocation(id));
        return i == null || i == Items.AIR ? null : i;
    }

    /** A Sophisticated Backpack with a contents id of its own, so its wrapper reads and writes the world's saved contents. */
    private static ItemStack backpack(Item item) {
        ItemStack s = new ItemStack(item);
        s.getOrCreateTag().putUUID(SophisticatedBackpacksCompat.CONTENTS_UUID, UUID.randomUUID());
        return s;
    }

    /** True when the saved contents of a backpack (read from the world's data, not the wrapper) hold a marked stack. */
    private static boolean savedHoldsKit(UUID uuid) throws ReflectiveOperationException {
        Class<?> storage = Class.forName("net.p3pp3rf1y.sophisticatedbackpacks.backpack.BackpackStorage");
        Object st = storage.getMethod("get").invoke(null);
        Optional<?> got = (Optional<?>) storage.getMethod("getBackpackContents", UUID.class).invoke(st, uuid);
        if (got.isEmpty()) {
            return false;
        }
        ItemStack probe = new ItemStack(Items.STICK);
        probe.setTag(((CompoundTag) got.get()).copy());
        return RaidMark.isKitItem(probe);
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void raid_storage_real_backpacks(GameTestHelper h) throws ReflectiveOperationException {
        Item bp = item("sophisticatedbackpacks:backpack");
        if (!SophisticatedBackpacksCompat.present() || bp == null) {
            BSPCore.LOGGER.info("GameTest raid_storage_real_backpacks skipped: Sophisticated Backpacks is not loaded (-PwithStorage)");
            h.succeed();
            return;
        }
        ServerPlayer p = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        ItemStack outer = backpack(bp), inner = backpack(bp), boxed = backpack(bp);
        IItemHandlerModifiable innerSlots = SophisticatedBackpacksCompat.slots(inner);
        h.assertTrue(innerSlots != null, "the inner backpack's slots are reached");
        innerSlots.setStackInSlot(0, marked(Items.ARROW, 64));
        innerSlots.setStackInSlot(1, new ItemStack(Items.BREAD, 2));
        IItemHandlerModifiable boxedSlots = SophisticatedBackpacksCompat.slots(boxed);
        boxedSlots.setStackInSlot(0, marked(Items.IRON_AXE, 1));
        p.getInventory().setItem(3, outer);
        p.getInventory().setItem(10, shulkerHolding(boxed));
        IItemHandlerModifiable outerSlots = SophisticatedBackpacksCompat.slots(p.getInventory().getItem(3)); // the live wrapper of the carried stack
        outerSlots.setStackInSlot(0, marked(Items.IRON_SWORD, 1));
        outerSlots.setStackInSlot(1, new ItemStack(Items.APPLE, 7));
        outerSlots.setStackInSlot(2, inner);
        UUID outerId = SophisticatedBackpacksCompat.contentsUuid(outer).orElseThrow(), innerId = SophisticatedBackpacksCompat.contentsUuid(inner).orElseThrow(),
                boxedId = SophisticatedBackpacksCompat.contentsUuid(boxed).orElseThrow();
        h.assertTrue(savedHoldsKit(outerId) && savedHoldsKit(innerId) && savedHoldsKit(boxedId), "the saved contents hold the kit gear before");
        // the kit gear is picked up: the held backpack's sword moves into the inventory
        h.assertTrue(RaidKitGuard.pullOutOfStorage(p) == 1 && p.getInventory().getItem(0).is(Items.IRON_SWORD) && RaidMark.isKitItem(p.getInventory().getItem(0)),
                "the sword moved out of the held backpack into the inventory");
        outerSlots.setStackInSlot(0, marked(Items.IRON_HOE, 1));
        // a crafting upgrade holding a marked sword in its grid, as SB saves it in the upgrade's tag
        Item craftingUpgrade = item("sophisticatedbackpacks:crafting_upgrade");
        IItemHandlerModifiable upgrades = SophisticatedBackpacksCompat.upgradeSlots(p.getInventory().getItem(3));
        h.assertTrue(craftingUpgrade != null && upgrades != null && upgrades.getSlots() > 0, "the backpack's upgrade slots are reached");
        ItemStack up = new ItemStack(craftingUpgrade);
        ListTag grid = new ListTag();
        CompoundTag gridSword = marked(Items.DIAMOND_SWORD, 1).save(new CompoundTag());
        gridSword.putInt("Slot", 0);
        grid.add(gridSword);
        CompoundTag gridInv = new CompoundTag();
        gridInv.put("Items", grid);
        gridInv.putInt("Size", 9);
        up.getOrCreateTag().put("craftingInventory", gridInv);
        upgrades.setStackInSlot(0, up);
        h.assertTrue(RaidMark.isKitItem(upgrades.getStackInSlot(0)), "the upgrade holds the marked sword");
        int n = BspRaidKits.removeKitItems(p);
        h.assertTrue(n == 5, "the hoe, the sword in the upgrade's grid, the arrows in the nested backpack, the axe in the boxed backpack and the loose sword went: " + n);
        h.assertTrue(upgrades.getStackInSlot(0).is(craftingUpgrade) && !RaidMark.isKitItem(upgrades.getStackInSlot(0)), "the upgrade stays, without the sword");
        h.assertTrue(outerSlots.getStackInSlot(0).isEmpty() && outerSlots.getStackInSlot(1).is(Items.APPLE) && outerSlots.getStackInSlot(1).getCount() == 7,
                "the live wrapper shows the change, the apples stay");
        h.assertTrue(!savedHoldsKit(outerId) && !savedHoldsKit(innerId) && !savedHoldsKit(boxedId),
                "the world's saved contents no longer hold kit gear (what BSP-InventorySync saves at LOWEST)");
        IItemHandlerModifiable innerAgain = SophisticatedBackpacksCompat.slots(outerSlots.getStackInSlot(2));
        h.assertTrue(innerAgain != null && innerAgain.getStackInSlot(1).is(Items.BREAD), "the nested backpack keeps its bread");
        h.succeed();
    }

    /** True when a dank frequency's saved data (written to the world, not the cached inventory) holds a marked stack. */
    private static boolean dankSavedHoldsKit(GameTestHelper h, int frequency) throws ReflectiveOperationException {
        Object data = Class.forName("tfar.dankstorage.DankStorage").getMethod("getData", int.class, net.minecraft.server.MinecraftServer.class)
                .invoke(null, frequency, h.getLevel().getServer());
        CompoundTag saved = ((net.minecraft.world.level.saveddata.SavedData) data).save(new CompoundTag());
        ItemStack probe = new ItemStack(Items.STICK);
        probe.setTag(saved);
        return RaidMark.isKitItem(probe);
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void raid_storage_real_danks(GameTestHelper h) throws ReflectiveOperationException {
        Item dank = item("dankstorage:dank_1");
        if (!DankStorageCompat.present() || dank == null) {
            BSPCore.LOGGER.info("GameTest raid_storage_real_danks skipped: Dank Storage is not loaded (-PwithStorage)");
            h.succeed();
            return;
        }
        ServerPlayer p = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        ItemStack held = new ItemStack(dank), ender = new ItemStack(dank);
        var assign = Class.forName("tfar.dankstorage.item.CDankItem").getMethod("assignNextId", ItemStack.class);
        assign.invoke(null, held);
        assign.invoke(null, ender);
        h.assertTrue(DankStorageCompat.frequency(held) >= 0 && DankStorageCompat.frequency(ender) >= 0
                && DankStorageCompat.frequency(held) != DankStorageCompat.frequency(ender), "each dank has a frequency of its own");
        DankStorageCompat.Slots heldSlots = DankStorageCompat.slots(held, h.getLevel()), enderSlots = DankStorageCompat.slots(ender, h.getLevel());
        heldSlots.set(0, marked(Items.ARROW, 200));
        heldSlots.set(1, new ItemStack(Items.COBBLESTONE, 150));
        enderSlots.set(0, marked(Items.IRON_SWORD, 1));
        h.assertTrue(heldSlots.get(0).getCount() == 200, "a dank slot holds more than 64: " + heldSlots.get(0).getCount());
        p.getInventory().setItem(5, held);
        p.getEnderChestInventory().setItem(0, ender);
        // picked up into the held dank: moved into the inventory (the ender chest's dank is not held)
        int moved = RaidKitGuard.pullOutOfStorage(p);
        h.assertTrue(moved == 4 && p.getInventory().getItem(0).getCount() == 64 && p.getInventory().getItem(3).getCount() == 8
                && RaidMark.isKitItem(p.getInventory().getItem(3)) && heldSlots.get(0).isEmpty(),
                "the whole slot of 200 arrows moved into the inventory as 64, 64, 64 and 8: " + moved);
        heldSlots.set(2, marked(Items.IRON_AXE, 1));
        int n = BspRaidKits.removeKitItems(p);
        h.assertTrue(n == 6, "the axe in the held dank, the sword in the ender chest's dank and the four loose arrow stacks went: " + n);
        DankStorageCompat.Slots heldAgain = DankStorageCompat.slots(p.getInventory().getItem(5), h.getLevel()),
                enderAgain = DankStorageCompat.slots(p.getEnderChestInventory().getItem(0), h.getLevel());
        h.assertTrue(heldAgain.get(2).isEmpty() && enderAgain.get(0).isEmpty(), "the danks' live contents no longer hold kit gear");
        h.assertTrue(!dankSavedHoldsKit(h, DankStorageCompat.frequency(held)) && !dankSavedHoldsKit(h, DankStorageCompat.frequency(ender)),
                "the danks' saved data (what BSP-InventorySync saves at LOWEST) no longer holds kit gear");
        h.assertTrue(heldAgain.get(1).is(Items.COBBLESTONE) && heldAgain.get(1).getCount() == 150, "the cobblestone stays");
        h.succeed();
    }
}
