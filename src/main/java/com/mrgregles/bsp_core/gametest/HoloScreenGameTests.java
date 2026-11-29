package com.mrgregles.bsp_core.gametest;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.tracking.ScreenMirror;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.FurnaceMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.items.SlotItemHandler;

/**
 * Holo Grid machine boxes (vault note "Holo Grid Inventory Box - Brief"): where a box cuts a machine's screen above the player's inventory
 * (pick 1C), and (bug 1) how a machine's saved items go into a stand-in screen's own copies of its slots (a vanilla furnace menu's),
 * never into slots that read the machine itself (Mekanism's, Forge's item-handler slots), which would show one item, or nothing, in every
 * slot; the player's slots are never written. In the {@code holo_screens} batch.
 */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class HoloScreenGameTests {
    private static final String BATCH = "holo_screens";

    private static CompoundTag saved(int[] places, Item[] items, int[] counts) {
        ListTag list = new ListTag();
        for (int i = 0; i < places.length; i++) {
            CompoundTag it = new ItemStack(items[i], counts[i]).save(new CompoundTag());
            it.putByte("Slot", (byte) places[i]);
            list.add(it);
        }
        CompoundTag nbt = new CompoundTag();
        nbt.put("Items", list);
        return nbt;
    }

    private static boolean holds(ItemStack st, Item item, int count) {
        return st.is(item) && st.getCount() == count;
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 20)
    public void holo_screen_furnace_copies_get_the_saved_items(GameTestHelper h) {
        ServerPlayer p = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        p.getInventory().setItem(0, new ItemStack(Items.STICK, 7));
        FurnaceBlockEntity standIn = new FurnaceBlockEntity(BlockPos.ZERO, Blocks.FURNACE.defaultBlockState());
        FurnaceMenu menu = new FurnaceMenu(101, p.getInventory()); // the client's own three-slot copy
        CompoundTag nbt = saved(new int[] {0, 2}, new Item[] {Items.IRON_ORE, Items.IRON_INGOT}, new int[] {3, 5});
        h.assertTrue(ScreenMirror.fillOwnCopies(menu, standIn, nbt), "a list with places is filled");
        h.assertTrue(holds(menu.getSlot(0).getItem(), Items.IRON_ORE, 3), "the input slot shows the ore");
        h.assertTrue(menu.getSlot(1).getItem().isEmpty(), "the empty fuel slot stays empty");
        h.assertTrue(holds(menu.getSlot(2).getItem(), Items.IRON_INGOT, 5), "the output slot shows the ingots");
        h.assertTrue(holds(p.getInventory().getItem(0), Items.STICK, 7), "the player's first slot is never written");
        // a later reading with less in it empties what went
        ScreenMirror.fillOwnCopies(menu, standIn, saved(new int[] {2}, new Item[] {Items.IRON_INGOT}, new int[] {6}));
        h.assertTrue(menu.getSlot(0).getItem().isEmpty() && holds(menu.getSlot(2).getItem(), Items.IRON_INGOT, 6), "the next reading replaces the last");
        h.succeed();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 20)
    public void holo_screen_slots_reading_the_machine_keep_its_items(GameTestHelper h) {
        ItemStackHandler machine = new ItemStackHandler(3);
        // what the stand-in's load put there: slot 0 empty, ore in 1, ingots in 2
        machine.setStackInSlot(1, new ItemStack(Items.IRON_ORE, 4));
        machine.setStackInSlot(2, new ItemStack(Items.IRON_INGOT, 2));
        ItemStackHandler other = new ItemStackHandler(2);
        other.setStackInSlot(1, new ItemStack(Items.GOLD_INGOT, 9));
        Object standIn = new Object();
        AbstractContainerMenu menu = new AbstractContainerMenu(null, 102) {
            {
                // Mekanism style: every slot on an empty placeholder at index 0, writing through to the machine
                for (int i = 0; i < 3; i++) {
                    int at = i;
                    addSlot(new Slot(new SimpleContainer(0), 0, 0, 0) {
                        @Override
                        public ItemStack getItem() {
                            return machine.getStackInSlot(at);
                        }

                        @Override
                        public void set(ItemStack stack) {
                            machine.setStackInSlot(at, stack);
                        }
                    });
                }
                // Forge's item-handler slots, over a part whose places do not match the saved list
                addSlot(new SlotItemHandler(other, 0, 0, 0));
                addSlot(new SlotItemHandler(other, 1, 0, 0));
            }

            @Override
            public ItemStack quickMoveStack(Player player, int index) {
                return ItemStack.EMPTY;
            }

            @Override
            public boolean stillValid(Player player) {
                return true;
            }
        };
        CompoundTag nbt = saved(new int[] {1, 2}, new Item[] {Items.IRON_ORE, Items.IRON_INGOT}, new int[] {4, 2});
        for (Slot s : menu.slots) {
            h.assertFalse(ScreenMirror.ownCopy(s, standIn), "a slot reading the machine is not a copy");
        }
        ScreenMirror.fillOwnCopies(menu, standIn, nbt);
        h.assertTrue(machine.getStackInSlot(0).isEmpty(), "the empty slot stays empty");
        h.assertTrue(holds(machine.getStackInSlot(1), Items.IRON_ORE, 4), "the ore is still shown");
        h.assertTrue(holds(machine.getStackInSlot(2), Items.IRON_INGOT, 2), "the ingots are still shown");
        h.assertTrue(holds(other.getStackInSlot(1), Items.GOLD_INGOT, 9), "an item-handler slot is not overwritten by the saved list");
        h.succeed();
    }

    /** A menu with one machine slot at {@code machineY} and the player's 36 slots from {@code playerY}, as vanilla lays them out. */
    private static AbstractContainerMenu laidOut(ServerPlayer p, int machineY, int playerY, boolean machineOn) {
        return new AbstractContainerMenu(null, 104) {
            {
                addSlot(new Slot(new SimpleContainer(1), 0, 80, machineY) {
                    @Override
                    public boolean isActive() {
                        return machineOn;
                    }
                });
                for (int r = 0; r < 3; r++) {
                    for (int k = 0; k < 9; k++) {
                        addSlot(new Slot(p.getInventory(), 9 + r * 9 + k, 8 + k * 18, playerY + r * 18));
                    }
                }
                for (int k = 0; k < 9; k++) {
                    addSlot(new Slot(p.getInventory(), k, 8 + k * 18, playerY + 58));
                }
            }

            @Override
            public ItemStack quickMoveStack(Player player, int index) {
                return ItemStack.EMPTY;
            }

            @Override
            public boolean stillValid(Player player) {
                return true;
            }
        };
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 20)
    public void holo_screen_box_cuts_above_the_player_inventory(GameTestHelper h) {
        ServerPlayer p = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        FurnaceMenu furnace = new FurnaceMenu(105, p.getInventory());
        // the furnace screen: 166 high, its "Inventory" label at 72, the player's first row at 84
        h.assertTrue(ScreenMirror.cutAbovePlayer(furnace.slots, 72, 166) == 70, "cut just above the Inventory label");
        h.assertTrue(ScreenMirror.cutAbovePlayer(furnace.slots, -1000, 166) == 82, "no label known: cut just above the first row");
        h.assertTrue(ScreenMirror.cutAbovePlayer(furnace.slots, 40, 166) == 82, "a label far above the slots is not the inventory's");
        h.assertTrue(ScreenMirror.cutAbovePlayer(laidOut(p, 100, 84, true).slots, 72, 166) == -1, "a machine slot below the player's first row: whole screen");
        h.assertTrue(ScreenMirror.cutAbovePlayer(laidOut(p, 100, 84, false).slots, 72, 166) == 70, "a switched-off machine slot does not count");
        h.assertTrue(ScreenMirror.cutAbovePlayer(laidOut(p, 2, 16, true).slots, -1000, 166) == -1, "too little machine above the cut: whole screen");
        AbstractContainerMenu noPlayer = new AbstractContainerMenu(null, 106) {
            {
                addSlot(new Slot(new SimpleContainer(1), 0, 80, 35));
            }

            @Override
            public ItemStack quickMoveStack(Player player, int index) {
                return ItemStack.EMPTY;
            }

            @Override
            public boolean stillValid(Player player) {
                return true;
            }
        };
        h.assertTrue(ScreenMirror.cutAbovePlayer(noPlayer.slots, 72, 166) == -1, "no player slots: whole screen");
        h.succeed();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 20)
    public void holo_screen_list_without_places_is_left_to_the_screen(GameTestHelper h) {
        ServerPlayer p = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        FurnaceMenu menu = new FurnaceMenu(103, p.getInventory());
        menu.getSlot(0).set(new ItemStack(Items.COAL, 1));
        ListTag list = new ListTag();
        list.add(new ItemStack(Items.DIAMOND, 1).save(new CompoundTag()));
        CompoundTag nbt = new CompoundTag();
        nbt.put("Items", list);
        h.assertFalse(ScreenMirror.fillOwnCopies(menu, new Object(), nbt), "items without places are not this kind of machine");
        h.assertTrue(holds(menu.getSlot(0).getItem(), Items.COAL, 1), "and nothing is written");
        h.succeed();
    }
}
