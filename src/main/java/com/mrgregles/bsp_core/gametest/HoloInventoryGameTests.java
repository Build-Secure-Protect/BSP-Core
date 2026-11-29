package com.mrgregles.bsp_core.gametest;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.tracking.GridLayout;
import com.mrgregles.bsp_core.tracking.HoloInventory;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import com.mrgregles.bsp_core.tracking.RemoteOperate;
import com.mrgregles.bsp_core.tracking.RemoteTransmitterBlockEntity;
import com.mrgregles.bsp_core.tracking.TrackedTag;
import com.mrgregles.bsp_core.tracking.TrackerOwners;
import com.mrgregles.bsp_core.tracking.TrackerRecord;
import com.mrgregles.bsp_core.tracking.TrackerRules;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * The Holo Grid's INVENTORY box (vault note "Holo Grid Inventory Box - Brief", tasks 4 and 5): a saved layout keeps the box, the
 * inventory panel lands whole and crisp in a box, a point on the panel finds the slot Minecraft's own inventory screen would, and a
 * stack dropped onto a machine box goes in as a hopper above it would, only with Remote Control, a powered transmitter in range and its
 * Inventory Link, the rest staying on the cursor. In the {@code holo_screens} batch.
 */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class HoloInventoryGameTests {
    private static final String BATCH = "holo_screens";

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 20)
    public void holo_inventory_box_is_kept_in_a_saved_layout(GameTestHelper h) {
        CompoundTag in = new CompoundTag();
        ListTag pages = new ListTag();
        CompoundTag page = new CompoundTag();
        page.putString("name", "Base");
        page.putInt("cols", 12);
        page.putInt("rows", 8);
        ListTag boxes = new ListTag();
        for (String[] b : new String[][] {{"0", "inventory"}, {"6", "inventory2"}}) {
            CompoundTag box = new CompoundTag();
            box.putInt("x", Integer.parseInt(b[0]));
            box.putInt("y", 0);
            box.putInt("w", 6);
            box.putInt("h", 6);
            box.putString("src", b[1]);
            boxes.add(box);
        }
        CompoundTag curios = new CompoundTag();
        curios.putInt("x", 0);
        curios.putInt("y", 6);
        curios.putInt("w", 3);
        curios.putInt("h", 2);
        curios.putString("src", "curios");
        boxes.add(curios);
        page.put("boxes", boxes);
        pages.add(page);
        in.put("pages", pages);
        ListTag out = GridLayout.clean(in).getList("pages", Tag.TAG_COMPOUND).getCompound(0).getList("boxes", Tag.TAG_COMPOUND);
        h.assertTrue(out.size() == 3, "every box kept: " + out);
        h.assertTrue("inventory".equals(out.getCompound(0).getString("src")), "the INVENTORY box keeps its source");
        h.assertTrue(out.getCompound(1).getString("src").isEmpty(), "an unknown source is still emptied");
        h.assertTrue("curios".equals(out.getCompound(2).getString("src")), "the CURIOS box keeps its source");
        h.succeed();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 20)
    public void holo_inventory_panel_fits_and_finds_slots(GameTestHelper h) {
        // the panel is 176 x 166: a box twice that and a bit shows it at 2, centred; a smaller box shrinks it, never below a third
        float[] big = HoloInventory.place(10, 20, 400, 340);
        h.assertTrue(big[2] == 2f && big[0] == 10 + 24 && big[1] == 20 + 4, "whole scale, centred: " + java.util.Arrays.toString(big));
        float[] small = HoloInventory.place(0, 0, 88, 200);
        h.assertTrue(Math.abs(small[2] - 0.5f) < 1e-6, "half size in a half-width box: " + small[2]);
        h.assertTrue(HoloInventory.place(0, 0, 10, 10)[2] == 1 / 3f, "never below a third");
        ServerPlayer p = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        InventoryMenu menu = p.inventoryMenu;
        // where Minecraft's inventory screen puts them: result 0, crafting 1-4, armour 5-8, main 9-35, hotbar 36-44, offhand 45
        h.assertTrue(HoloInventory.slotAt(menu, 160, 34) == InventoryMenu.RESULT_SLOT, "the crafting result");
        h.assertTrue(HoloInventory.slotAt(menu, 99, 19) == InventoryMenu.CRAFT_SLOT_START, "the first crafting slot");
        h.assertTrue(HoloInventory.slotAt(menu, 9, 9) == InventoryMenu.ARMOR_SLOT_START, "the head slot");
        h.assertTrue(HoloInventory.slotAt(menu, 8, 84) == InventoryMenu.INV_SLOT_START, "the first main slot");
        h.assertTrue(HoloInventory.slotAt(menu, 168, 157) == InventoryMenu.USE_ROW_SLOT_END - 1, "the last hotbar slot");
        h.assertTrue(HoloInventory.slotAt(menu, 80, 65) == InventoryMenu.SHIELD_SLOT, "the offhand");
        h.assertTrue(HoloInventory.slotAt(menu, 51, 40) == -1, "the model is no slot");
        h.assertTrue(HoloInventory.slotAt(menu, 7, 82) == -1, "a point just outside every slot's frame is no slot");
        h.succeed();
    }

    /** A furnace tagged by a player with Remote Control, standing beside it, and a transmitter of theirs covering both. */
    private record Setup(ServerPlayer p, TrackedTag tag, BlockPos furnace, RemoteTransmitterBlockEntity tx) {
    }

    private static Setup setup(GameTestHelper h, boolean link, int fe) {
        return setup(h, link, fe, Blocks.FURNACE.defaultBlockState(), false);
    }

    /** As {@link #setup(GameTestHelper, boolean, int)}, with another machine, or with the transmitter placed by a stranger. */
    private static Setup setup(GameTestHelper h, boolean link, int fe, net.minecraft.world.level.block.state.BlockState machine, boolean strangersTransmitter) {
        MinecraftServer server = h.getLevel().getServer();
        ServerPlayer p = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        ServerPlayer txOwner = strangersTransmitter ? MockPlayers.serverPlayer(h, GameType.SURVIVAL) : p;
        BlockPos furnace = h.absolutePos(new BlockPos(1, 1, 1));
        h.getLevel().setBlockAndUpdate(furnace, machine);
        TrackedTag t = TrackerRules.tag(p, h.getLevel(), furnace).tag();
        TrackerRecord r = TrackerOwners.get(server).record(server, p.getUUID());
        r.remote = true;
        r.remoteSeason = TrackerOwners.season(server);
        TrackerOwners.get(server).put(server, p.getUUID(), r);
        p.setPos(furnace.getX() + 0.5, furnace.getY(), furnace.getZ() + 2.5);
        BlockPos at = h.absolutePos(new BlockPos(3, 1, 3));
        h.getLevel().setBlockAndUpdate(at, com.mrgregles.bsp_core.registry.ModBlocks.REMOTE_TRANSMITTER.get().defaultBlockState());
        RemoteTransmitterBlockEntity tx = (RemoteTransmitterBlockEntity) h.getLevel().getBlockEntity(at);
        tx.setOwner(txOwner.getUUID(), txOwner.getGameProfile().getName());
        com.mrgregles.bsp_core.tracking.TransmitterLedger.get(server).add(h.getLevel(), at, txOwner.getUUID());
        tx.setInventoryLink(link);
        if (fe > 0) {
            tx.fillForTest(fe);
        }
        return new Setup(p, t, furnace, tx);
    }

    private static void tidy(GameTestHelper h, Setup s) {
        h.getLevel().setBlockAndUpdate(s.tx().getBlockPos(), Blocks.AIR.defaultBlockState());
        TrackerOwners.get(h.getLevel().getServer()).forgetForTest(s.p().getUUID());
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 20)
    public void holo_inventory_drop_goes_in_as_a_hopper_above_would(GameTestHelper h) {
        Setup s = setup(h, true, 1000);
        try {
            FurnaceBlockEntity furnace = (FurnaceBlockEntity) h.getLevel().getBlockEntity(s.furnace());
            furnace.setItem(0, new ItemStack(Items.RAW_IRON, 60));
            furnace.setItem(1, new ItemStack(Items.COAL, 3));
            s.p().inventoryMenu.setCarried(new ItemStack(Items.RAW_IRON, 64));
            int fe = s.tx().energyStored();
            h.assertTrue(RemoteOperate.insert(s.p(), s.tag().id()) == null, "dropped with the link, in range, powered");
            h.assertTrue(furnace.getItem(0).is(Items.RAW_IRON) && furnace.getItem(0).getCount() == 64, "the input slot fills, as from a hopper above: " + furnace.getItem(0));
            h.assertTrue(furnace.getItem(1).getCount() == 3 && furnace.getItem(2).isEmpty(), "the fuel and the output are not touched");
            ItemStack rest = s.p().inventoryMenu.getCarried();
            h.assertTrue(rest.is(Items.RAW_IRON) && rest.getCount() == 60, "what does not fit stays on the cursor: " + rest);
            h.assertTrue(fe - s.tx().energyStored() == s.tx().fePerTick(), "the transmitter draws one tick's FE");
            h.assertTrue("insert_full".equals(RemoteOperate.insert(s.p(), s.tag().id())) && s.p().inventoryMenu.getCarried().getCount() == 60,
                    "a full machine takes nothing, and says so");
            s.p().inventoryMenu.setCarried(ItemStack.EMPTY);
            h.assertTrue(RemoteOperate.insert(s.p(), s.tag().id()) == null, "nothing held: nothing happens");
            h.succeed();
        } finally {
            tidy(h, s);
        }
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 20)
    public void holo_inventory_drop_needs_remote_range_power_and_the_link(GameTestHelper h) {
        Setup s = setup(h, false, 1000);
        try {
            FurnaceBlockEntity furnace = (FurnaceBlockEntity) h.getLevel().getBlockEntity(s.furnace());
            String id = s.tag().id();
            s.p().inventoryMenu.setCarried(new ItemStack(Items.RAW_GOLD, 5));
            h.assertTrue("insert_no_link".equals(RemoteOperate.insert(s.p(), id)), "no Inventory Link: refused");
            s.tx().setInventoryLink(true);
            s.p().setPos(s.furnace().getX() + 200, s.furnace().getY(), s.furnace().getZ());
            h.assertTrue("op_no_transmitter".equals(RemoteOperate.insert(s.p(), id)), "out of the transmitter's range: refused");
            s.p().setPos(s.furnace().getX() + 0.5, s.furnace().getY(), s.furnace().getZ() + 2.5);
            MinecraftServer server = h.getLevel().getServer();
            TrackerRecord r = TrackerOwners.get(server).record(server, s.p().getUUID());
            r.remote = false;
            TrackerOwners.get(server).put(server, s.p().getUUID(), r);
            h.assertTrue("op_locked".equals(RemoteOperate.insert(s.p(), id)), "no Remote Control: refused");
            r.remote = true;
            TrackerOwners.get(server).put(server, s.p().getUUID(), r);
            h.assertTrue("no_tag".equals(RemoteOperate.insert(s.p(), "00000000")), "an unknown tag is refused");
            h.assertTrue(furnace.getItem(0).isEmpty() && s.p().inventoryMenu.getCarried().getCount() == 5, "nothing moved on any refusal");
            // with everything in place it goes in
            h.assertTrue(RemoteOperate.insert(s.p(), id) == null && furnace.getItem(0).is(Items.RAW_GOLD) && s.p().inventoryMenu.getCarried().isEmpty(),
                    "the whole stack goes in once allowed");
            h.succeed();
        } finally {
            tidy(h, s);
        }
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 20)
    public void holo_inventory_drop_needs_power_and_no_other_screen(GameTestHelper h) {
        Setup s = setup(h, true, 0);
        try {
            FurnaceBlockEntity furnace = (FurnaceBlockEntity) h.getLevel().getBlockEntity(s.furnace());
            s.p().inventoryMenu.setCarried(new ItemStack(Items.RAW_COPPER, 7));
            h.assertTrue("op_no_power".equals(RemoteOperate.insert(s.p(), s.tag().id())) && furnace.getItem(0).isEmpty(), "no FE: refused");
            s.tx().fillForTest(1000);
            // a machine's screen is open: the inventory box's cursor is not in use, so nothing happens
            s.p().openMenu(furnace);
            h.assertTrue(s.p().containerMenu != s.p().inventoryMenu, "a screen is open");
            h.assertTrue(RemoteOperate.insert(s.p(), s.tag().id()) == null && furnace.getItem(0).isEmpty(), "nothing goes in while another screen is open");
            s.p().closeContainer();
            h.assertTrue(RemoteOperate.insert(s.p(), s.tag().id()) == null && furnace.getItem(0).getCount() == 7, "goes in once it is closed");
            h.succeed();
        } finally {
            tidy(h, s);
        }
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 20)
    public void holo_inventory_drop_takes_no_power_when_nothing_goes_in(GameTestHelper h) {
        Setup s = setup(h, true, 1000);
        try {
            FurnaceBlockEntity furnace = (FurnaceBlockEntity) h.getLevel().getBlockEntity(s.furnace());
            furnace.setItem(0, new ItemStack(Items.RAW_IRON, 64));
            s.p().inventoryMenu.setCarried(new ItemStack(Items.RAW_IRON, 10));
            int fe = s.tx().energyStored();
            h.assertTrue("insert_full".equals(RemoteOperate.insert(s.p(), s.tag().id())), "a full input slot: full");
            h.assertTrue(s.tx().energyStored() == fe && s.p().inventoryMenu.getCarried().getCount() == 10, "no FE drawn, the stack kept");
            h.succeed();
        } finally {
            tidy(h, s);
        }
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 20)
    public void holo_inventory_drop_refuses_what_the_top_takes_none_of(GameTestHelper h) {
        // a brewing stand takes only brewing ingredients from above
        Setup s = setup(h, true, 1000, Blocks.BREWING_STAND.defaultBlockState(), false);
        try {
            s.p().inventoryMenu.setCarried(new ItemStack(Items.DIRT, 3));
            int fe = s.tx().energyStored();
            h.assertTrue("insert_none".equals(RemoteOperate.insert(s.p(), s.tag().id())), "dirt is no ingredient: taken from above by nothing");
            h.assertTrue(s.tx().energyStored() == fe && s.p().inventoryMenu.getCarried().getCount() == 3, "no FE drawn, the stack kept");
            s.p().inventoryMenu.setCarried(new ItemStack(Items.NETHER_WART, 2));
            h.assertTrue(RemoteOperate.insert(s.p(), s.tag().id()) == null && s.p().inventoryMenu.getCarried().isEmpty(), "an ingredient goes in");
            h.succeed();
        } finally {
            tidy(h, s);
        }
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 20)
    public void holo_inventory_drop_needs_a_transmitter_of_ones_own(GameTestHelper h) {
        Setup s = setup(h, true, 1000, Blocks.FURNACE.defaultBlockState(), true);
        try {
            s.p().inventoryMenu.setCarried(new ItemStack(Items.RAW_IRON, 4));
            h.assertTrue("op_no_transmitter".equals(RemoteOperate.insert(s.p(), s.tag().id())), "a stranger's transmitter does not carry the drop");
            h.assertTrue(s.p().inventoryMenu.getCarried().getCount() == 4, "the stack kept");
            h.succeed();
        } finally {
            tidy(h, s);
        }
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 20)
    public void holo_inventory_drop_arrives_through_the_packet(GameTestHelper h) {
        Setup s = setup(h, true, 1000);
        try {
            FurnaceBlockEntity furnace = (FurnaceBlockEntity) h.getLevel().getBlockEntity(s.furnace());
            s.p().inventoryMenu.setCarried(new ItemStack(Items.RAW_IRON, 9));
            com.mrgregles.bsp_core.tracking.TrackerActions.handle(s.p(),
                    new com.mrgregles.bsp_core.network.TrackerActionPacket(com.mrgregles.bsp_core.network.TrackerActionPacket.INSERT, s.tag().id(), "", new CompoundTag()));
            h.assertTrue(furnace.getItem(0).getCount() == 9 && s.p().inventoryMenu.getCarried().isEmpty(), "action 6 puts the cursor's stack in");
            h.succeed();
        } finally {
            tidy(h, s);
        }
    }
}
