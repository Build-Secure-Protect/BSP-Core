package com.mrgregles.bsp_core.gametest;

import com.mrgregles.bsp_core.BSPConfig;
import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.api.BspPlasma;
import com.mrgregles.bsp_core.api.BspRaidKits;
import com.mrgregles.bsp_core.plasma.PlasmaItems;
import com.mrgregles.bsp_core.plasma.WaveEmitterItem;
import com.mrgregles.bsp_core.raid.RaidMark;
import com.mrgregles.bsp_core.totem.TotemUpgrades.Buff;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * GameTests for {@link BspPlasma} (BSP-Weapons request WP-R7): the seven containers filled and drained, reads and simulated calls that
 * leave a stack as it was, the amounts and stacks refused, the powers and name kept, raid kit gear, and the configured capacity followed; and
 * (WP-R10) the powers read, stamped, taken off and refused.
 */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class PlasmaApiGameTests {
    private static final String EMPTY = "empty", BATCH = "filters"; // an existing batch: a new batch name reorders every batch

    private static ItemStack cell(int tier) {
        return new ItemStack(ForgeRegistries.ITEMS.getValue(new ResourceLocation(BSPCore.MODID, "power_cell_" + tier)));
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void plasma_api_fills_and_drains_all_seven_containers(GameTestHelper h) {
        List<String> want = List.of("power_cell_1", "power_cell_2", "power_cell_3", "plasma_battery_1", "plasma_battery_2", "plasma_battery_3", "plasma_battery_4");
        List<String> got = new ArrayList<>();
        for (ItemStack s : BspPlasma.containers()) {
            String name = ForgeRegistries.ITEMS.getKey(s.getItem()).getPath();
            got.add(name);
            int cap = BspPlasma.capacity(s);
            h.assertTrue(s.getCount() == 1 && s.getTag() == null && BspPlasma.isContainer(s) && BspPlasma.stored(s) == 0, name + " is an empty container");
            h.assertTrue(cap > 0 && cap == PlasmaItems.capacity(s), name + " holds " + cap);
            h.assertTrue(BspPlasma.fill(s, 1000, false) == 1000 && BspPlasma.stored(s) == 1000, name + " takes 1,000 mB");
            h.assertTrue(BspPlasma.fill(s, Integer.MAX_VALUE, false) == cap - 1000 && BspPlasma.stored(s) == cap, name + " fills to its capacity and no further");
            h.assertTrue(PlasmaItems.stored(s) == cap, name + " is full for the rest of BSP-Core too");
            h.assertTrue(BspPlasma.fill(s, 1, false) == 0, name + " takes nothing more when full");
            h.assertTrue(BspPlasma.drain(s, 1000, false) == 1000 && BspPlasma.stored(s) == cap - 1000, name + " gives 1,000 mB");
            h.assertTrue(BspPlasma.drain(s, Integer.MAX_VALUE, false) == cap - 1000 && BspPlasma.stored(s) == 0, name + " gives what is stored and no more");
            h.assertTrue(BspPlasma.drain(s, 1, false) == 0, name + " gives nothing when empty");
        }
        h.assertTrue(got.equals(want), "cells first, by tier, got " + got);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void plasma_api_reads_and_simulated_calls_change_nothing(GameTestHelper h) {
        for (ItemStack s : BspPlasma.containers()) {
            BspPlasma.isContainer(s);
            BspPlasma.stored(s);
            BspPlasma.capacity(s);
            h.assertTrue(BspPlasma.fill(s, 500, true) == 500 && BspPlasma.drain(s, 500, true) == 0, "simulated on a new one");
            h.assertTrue(BspPlasma.drain(s, 500, false) == 0, "nothing to take from a new one");
            h.assertTrue(s.getTag() == null, s + " still has no tag, got " + s.getTag());
            BspPlasma.fill(s, 700, false);
            CompoundTag before = s.getTag().copy();
            h.assertTrue(BspPlasma.fill(s, 500, true) == 500 && BspPlasma.drain(s, 500, true) == 500 && BspPlasma.drain(s, 900, true) == 700, "simulated on a charged one");
            h.assertTrue(BspPlasma.stored(s) == 700 && before.equals(s.getTag()), s + " is as it was");
        }
        ItemStack none = ItemStack.EMPTY; // one object for the whole game: other code may have left a tag on it already
        CompoundTag was = none.getTag() == null ? null : none.getTag().copy();
        h.assertTrue(!BspPlasma.isContainer(none) && BspPlasma.stored(none) == 0 && BspPlasma.capacity(none) == 0, "the empty stack is no container");
        h.assertTrue(BspPlasma.fill(none, 100, false) == 0 && BspPlasma.drain(none, 100, false) == 0, "the empty stack gives and takes nothing");
        h.assertTrue(none.isEmpty() && Objects.equals(was, none.getTag()), "the empty stack is as it was, got " + none.getTag());
        h.succeed();
    }

    /** Asking what a cell or battery holds writes nothing on it, nor on the one empty stack the whole game shares (a Wave Emitter on with no cell). */
    @GameTest(template = EMPTY, batch = BATCH)
    public void plasma_items_reading_leaves_no_tag(GameTestHelper h) {
        List<String> marked = new ArrayList<>();
        for (ItemStack s : BspPlasma.containers()) {
            String name = ForgeRegistries.ITEMS.getKey(s.getItem()).getPath();
            h.assertTrue(PlasmaItems.stored(s) == 0 && PlasmaItems.powerCount(s) == 0 && PlasmaItems.read(s).isEmpty(), name + " reads as empty");
            PlasmaItems.tooltip(s, new ArrayList<>());
            s.getBarWidth();
            if (s.getTag() != null) {
                marked.add(name + " " + s.getTag());
            }
            CompoundTag other = new CompoundTag();
            other.putString("Other", "kept");
            s.setTag(other.copy());
            PlasmaItems.stored(s);
            PlasmaItems.powers(s);
            h.assertTrue(other.equals(s.getTag()), name + " with a tag of something else keeps just that: " + s.getTag());
            PlasmaItems.setStored(s, 900);
            PlasmaItems.setPower(s, PlasmaItems.allowed(s)[0], 2);
            CompoundTag full = s.getTag().copy();
            h.assertTrue(PlasmaItems.stored(s) == 900 && PlasmaItems.powers(s)[PlasmaItems.allowed(s)[0].ordinal()] == 2 && full.equals(s.getTag()) && full.getString("Other").equals("kept"),
                    name + " still takes a charge and a power: " + full);
        }
        ItemStack.EMPTY.setTag(null); // whatever ran before
        ItemStack emitter = new ItemStack(ForgeRegistries.ITEMS.getValue(new ResourceLocation(BSPCore.MODID, "wave_emitter")));
        h.assertTrue(emitter.getItem() instanceof WaveEmitterItem, "a Wave Emitter");
        WaveEmitterItem.setOn(emitter, true);
        h.assertTrue(!WaveEmitterItem.running(emitter), "an emitter with no cell does not run");
        CompoundTag shared = ItemStack.EMPTY.getTag();
        ItemStack.EMPTY.setTag(null);
        h.assertTrue(marked.isEmpty() && shared == null, "reading left tags on " + marked + ", on the shared empty stack " + shared);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void plasma_api_refuses_bad_amounts_and_stacks(GameTestHelper h) {
        ItemStack s = cell(2);
        BspPlasma.fill(s, 1000, false);
        CompoundTag before = s.getTag().copy();
        for (int mB : new int[]{0, -1, -500, Integer.MIN_VALUE}) {
            h.assertTrue(BspPlasma.drain(s, mB, false) == 0 && BspPlasma.fill(s, mB, false) == 0, mB + " mB is refused");
            h.assertTrue(BspPlasma.stored(s) == 1000 && before.equals(s.getTag()), mB + " mB changes nothing, stored " + BspPlasma.stored(s));
        }
        s.setCount(2);
        h.assertTrue(BspPlasma.drain(s, 100, false) == 0 && BspPlasma.fill(s, 100, false) == 0 && before.equals(s.getTag()), "a stack of two is refused");
        ItemStack stick = new ItemStack(Items.STICK);
        h.assertTrue(!BspPlasma.isContainer(stick) && BspPlasma.stored(stick) == 0 && BspPlasma.capacity(stick) == 0, "a stick is no container");
        h.assertTrue(BspPlasma.drain(stick, 100, false) == 0 && BspPlasma.fill(stick, 100, false) == 0 && stick.getTag() == null, "a stick gives and takes nothing");
        ItemStack fake = new ItemStack(Items.STICK);
        fake.setTag(before.copy());
        h.assertTrue(BspPlasma.stored(fake) == 0 && BspPlasma.drain(fake, 100, false) == 0 && before.equals(fake.getTag()), "a stick with a cell's tag holds no plasma");
        ItemStack broken = cell(1);
        broken.getOrCreateTagElement(PlasmaItems.TAG).putInt(PlasmaItems.STORED, -50);
        h.assertTrue(BspPlasma.stored(broken) == 0 && BspPlasma.drain(broken, 100, false) == 0, "a hand-edited amount below 0 reads as 0");
        h.assertTrue(BspPlasma.fill(broken, 100, false) == 100 && BspPlasma.stored(broken) == 100, "and fills from 0");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void plasma_api_drain_keeps_powers_and_name(GameTestHelper h) {
        for (ItemStack s : BspPlasma.containers()) {
            var power = PlasmaItems.allowed(s)[0];
            PlasmaItems.setPower(s, power, 2);
            s.setHoverName(Component.literal("Old Faithful"));
            CompoundTag before = s.getTag().copy();
            BspPlasma.fill(s, 1000, false);
            h.assertTrue(BspPlasma.drain(s, 1000, false) == 1000 && BspPlasma.stored(s) == 0, "the last mB goes");
            h.assertTrue(PlasmaItems.powers(s)[power.ordinal()] == 2 && PlasmaItems.powerCount(s) == 1, s + " keeps its power");
            h.assertTrue(s.getHoverName().getString().equals("Old Faithful"), s + " keeps its name");
            before.getCompound(PlasmaItems.TAG).putInt(PlasmaItems.STORED, 0);
            h.assertTrue(before.equals(s.getTag()), "nothing else in the tag moved: " + s.getTag());
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void plasma_api_drains_nothing_from_raid_kit_gear(GameTestHelper h) {
        ItemStack s = cell(1);
        BspPlasma.fill(s, 1000, false);
        RaidMark.mark(s, "raider");
        CompoundTag before = s.getTag().copy();
        h.assertTrue(BspRaidKits.isKitItem(s) && BspPlasma.isContainer(s) && BspPlasma.stored(s) == 1000, "kit gear still answers");
        h.assertTrue(BspPlasma.drain(s, 100, true) == 0 && BspPlasma.drain(s, 100, false) == 0, "kit gear gives nothing");
        h.assertTrue(before.equals(s.getTag()), "kit gear is as it was");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void plasma_api_follows_the_configured_capacity(GameTestHelper h) {
        List<? extends Integer> cells = BSPConfig.CELL_CAPACITY.get();
        ItemStack s = cell(1);
        try {
            BSPConfig.CELL_CAPACITY.set(List.of(12_345, 24_000, 60_000));
            h.assertTrue(BspPlasma.capacity(s) == 12_345, "the raised capacity, got " + BspPlasma.capacity(s));
            h.assertTrue(BspPlasma.fill(s, 50_000, false) == 12_345, "fills to it");
            BSPConfig.CELL_CAPACITY.set(List.of(5_000, 24_000, 60_000));
            h.assertTrue(BspPlasma.capacity(s) == 5_000 && BspPlasma.stored(s) == 5_000, "a lowered capacity caps what it holds");
            h.assertTrue(BspPlasma.fill(s, 1, false) == 0 && BspPlasma.drain(s, 9_999, false) == 5_000 && BspPlasma.stored(s) == 0, "and what it gives");
        } finally {
            BSPConfig.CELL_CAPACITY.set(cells);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void plasma_api_power_reads_what_is_stamped_and_changes_nothing(GameTestHelper h) {
        ItemStack s = cell(3);
        Buff[] may = PlasmaItems.CELL_POWERS;
        Buff mayNot = PlasmaItems.BATTERY_POWERS[0];
        h.assertTrue(BspPlasma.VERSION == 2, "VERSION 2 has power and stamp");
        for (Buff b : Buff.values()) {
            h.assertTrue(BspPlasma.power(s, b) == 0, "a new cell has no " + b);
        }
        h.assertTrue(BspPlasma.power(s, null) == 0 && !s.hasTag(), "a null power is 0, and reading added no tag");
        PlasmaItems.setPower(s, may[0], 2);
        PlasmaItems.setPower(s, may[1], 1);
        PlasmaItems.setPower(s, mayNot, 3); // never stamped by the game, but a tag can hold anything
        CompoundTag before = s.getTag().copy();
        h.assertTrue(BspPlasma.power(s, may[0]) == 2 && BspPlasma.power(s, may[1]) == 1 && BspPlasma.power(s, may[2]) == 0, "each power's own level");
        h.assertTrue(BspPlasma.power(s, mayNot) == 0, "a power a cell may not hold is 0");
        h.assertTrue(before.equals(s.getTag()), "reading changed nothing");
        ItemStack stone = new ItemStack(Items.STONE);
        PlasmaItems.setPower(stone, mayNot, 3);
        h.assertTrue(BspPlasma.power(stone, mayNot) == 0 && BspPlasma.power(ItemStack.EMPTY, may[0]) == 0 && ItemStack.EMPTY.getTag() == null, "nothing else has powers");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void plasma_api_stamps_and_takes_off_a_power(GameTestHelper h) {
        for (ItemStack s : BspPlasma.containers()) {
            Buff b = PlasmaItems.allowed(s)[0];
            h.assertTrue(BspPlasma.stamp(s, b, 0) && !s.hasTag(), s + ": taking off a power it has not adds no tag");
            if (PlasmaItems.maxPowers(s) == 0) {
                h.assertTrue(!BspPlasma.stamp(s, b, 1) && !s.hasTag(), s + " has room for none");
                continue;
            }
            BspPlasma.fill(s, 1000, false);
            h.assertTrue(BspPlasma.stamp(s, b, 1) && BspPlasma.power(s, b) == 1, s + " is stamped");
            h.assertTrue(BspPlasma.stamp(s, b, b.maxLevel()) && BspPlasma.power(s, b) == b.maxLevel() && PlasmaItems.powerCount(s) == 1, s + " goes to the top level");
            h.assertTrue(BspPlasma.stamp(s, b, 0) && BspPlasma.power(s, b) == 0 && PlasmaItems.powerCount(s) == 0, s + ": 0 takes it off");
            h.assertTrue(BspPlasma.stored(s) == 1000, s + " keeps its plasma");
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void plasma_api_stamp_refuses_and_changes_nothing(GameTestHelper h) {
        Buff[] may = PlasmaItems.CELL_POWERS;
        ItemStack s = cell(1);
        refused(h, s, PlasmaItems.BATTERY_POWERS[0], 1, "a power a cell may not hold");
        refused(h, s, null, 1, "no power");
        refused(h, s, may[0], -1, "a level under 0");
        refused(h, s, may[0], may[0].maxLevel() + 1, "a level over the top");
        ItemStack two = cell(1);
        two.setCount(2);
        refused(h, two, may[0], 1, "a stack of two");
        refused(h, new ItemStack(Items.STONE), PlasmaItems.BATTERY_POWERS[0], 1, "a stone");
        refused(h, ItemStack.EMPTY, PlasmaItems.BATTERY_POWERS[0], 1, "nothing");
        for (int i = 0; i < PlasmaItems.maxPowers(s); i++) {
            h.assertTrue(BspPlasma.stamp(s, may[i], 1), "power " + (i + 1) + " fits");
        }
        refused(h, s, may[PlasmaItems.maxPowers(s)], 1, "one power too many");
        h.assertTrue(BspPlasma.stamp(s, may[0], 2) && BspPlasma.power(s, may[0]) == 2, "a power it has can still change when it is full");
        h.succeed();
    }

    private static void refused(GameTestHelper h, ItemStack s, Buff buff, int level, String what) {
        CompoundTag before = s.getTag() == null ? null : s.getTag().copy();
        h.assertTrue(!BspPlasma.stamp(s, buff, level), what + " is refused");
        h.assertTrue(Objects.equals(before, s.getTag()), what + " changes nothing");
    }
}
