package com.mrgregles.bsp_core.gametest;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.compat.DankStorageCompat;
import com.mrgregles.bsp_core.compat.SophisticatedBackpacksCompat;
import com.mrgregles.bsp_core.gametest.RiftPipeGameTests.R;
import com.mrgregles.bsp_core.relocation.Backups;
import com.mrgregles.bsp_core.relocation.BlockMover;
import com.mrgregles.bsp_core.relocation.Box;
import com.mrgregles.bsp_core.relocation.Restorer;
import com.mrgregles.bsp_core.relocation.RollbackPreview;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.util.UUID;

/**
 * GameTests for Dank Storage in a full rollback (FR-6e), against the pack's own ({@code -PwithStorage}; without it they pass as
 * skipped). A dank's items are in the world's data under a number, its frequency, which any number of danks may have: a rollback puts
 * back what every frequency in the base held, so all danks on it go back, and the preview names them.
 */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class RelocationDankRollbackGameTests {
    private static final String EMPTY = "empty";
    private static final String BATCH = "relocation_dank_rollback";
    private static final Vec3i EAST = new Vec3i(12, 0, 0);
    private static final BlockPos DOCK = new BlockPos(2, 2, 2), CHEST = new BlockPos(4, 2, 2);
    private static final BlockPos MIN = new BlockPos(1, 1, 1), MAX = new BlockPos(5, 3, 3);

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new GameTestAssertException(what);
        }
    }

    /** A dank with a frequency of its own and {@code holds} in it (any count). */
    private static ItemStack dank(GameTestHelper h, ItemStack... holds) {
        ItemStack s = new ItemStack(RiftPipeGameTests.item("dankstorage:dank_1"));
        R.callStatic(R.cls("tfar.dankstorage.item.CDankItem"), "assignNextId", s);
        for (int i = 0; i < holds.length; i++) {
            slots(h, s).set(i, holds[i]);
        }
        return s;
    }

    private static DankStorageCompat.Slots slots(GameTestHelper h, ItemStack dank) {
        DankStorageCompat.Slots s = DankStorageCompat.slots(dank, h.getLevel());
        check(s != null, "a dank with a frequency: " + dank + " " + dank.getTag());
        return s;
    }

    private static int in(GameTestHelper h, ItemStack dank, Item item) {
        DankStorageCompat.Slots s = slots(h, dank);
        int n = 0;
        for (int i = 0; i < s.size(); i++) {
            n += s.get(i).is(item) ? s.get(i).getCount() : 0;
        }
        return n;
    }

    /** The dank docked at {@code rel}, as an item on the same frequency. */
    private static ItemStack docked(GameTestHelper h, BlockPos rel) {
        BlockEntity be = h.getBlockEntity(rel);
        check(be != null, "a dock at " + rel.toShortString());
        ItemStack s = new ItemStack(RiftPipeGameTests.item("dankstorage:dank_1"));
        s.getOrCreateTag().put("settings", be.saveWithFullMetadata().getCompound("settings").copy());
        return s;
    }

    private static void dock(GameTestHelper h, ItemStack dank) {
        h.setBlock(DOCK, RiftPipeGameTests.block("dankstorage:dock"));
        R.call(h.getBlockEntity(DOCK), "addDank", dank.copy());
    }

    private static Container chest(GameTestHelper h, BlockPos rel) {
        check(h.getBlockEntity(rel) instanceof Container, "a chest at " + rel.toShortString());
        return (Container) h.getBlockEntity(rel);
    }

    private static ItemStack packed(GameTestHelper h, BlockPos chest) {
        return SophisticatedBackpacksCompat.slots(chest(h, chest).getItem(6)).getStackInSlot(0);
    }

    private static Restorer run(GameTestHelper h, String id, boolean undo) {
        try {
            MinecraftServer server = h.getLevel().getServer();
            return undo ? Restorer.undo(server, id, 8, "gametest", false, null) : Restorer.rollback(server, id, 8, "gametest", false, null);
        } catch (IOException e) {
            throw new GameTestAssertException("backup unreadable: " + e);
        }
    }

    private static void ran(Restorer r) {
        check(r != null && r.finished(), "still running");
        check(r.phase() == Restorer.Phase.DONE && r.handlerErrors().isEmpty(), "it finished: " + r.gaveUp() + " " + r.handlerErrors());
    }

    private static BlockMover jump(GameTestHelper h) {
        return BlockMover.start(h.getLevel(), Box.of(h.getLevel().dimension(), h.absolutePos(MIN), h.absolutePos(MAX)), EAST, 8, "gametest", null);
    }

    private static void jumped(BlockMover m) {
        check(m != null && m.finished(), "still moving");
        check(m.phase() == BlockMover.Phase.DONE && m.handlerErrors().isEmpty(), "the move finished: " + m.refusal() + " " + m.handlerErrors());
    }

    private static void asBefore(GameTestHelper h, String when) {
        check(in(h, docked(h, DOCK), Items.DIAMOND) == 250, when + ": 250 diamonds in the docked dank, got " + in(h, docked(h, DOCK), Items.DIAMOND));
        check(in(h, chest(h, CHEST).getItem(4), Items.EMERALD) == 90, when + ": 90 emeralds in the one in the chest, got " + in(h, chest(h, CHEST).getItem(4), Items.EMERALD));
        check(in(h, packed(h, CHEST), Items.GOLD_INGOT) == 70, when + ": 70 gold in the one in the backpack, got " + in(h, packed(h, CHEST), Items.GOLD_INGOT));
    }

    @GameTest(template = EMPTY, batch = BATCH + "_1", timeoutTicks = 1500)
    public static void relocation_rollback_brings_dank_contents_back(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_rollback_brings_dank_contents_back", "dankstorage", "sophisticatedbackpacks")) {
            return;
        }
        RelocationTestTeams.roof(h);
        dock(h, dank(h, new ItemStack(Items.DIAMOND, 250)));
        h.setBlock(CHEST, Blocks.CHEST);
        chest(h, CHEST).setItem(4, dank(h, new ItemStack(Items.EMERALD, 90)));
        ItemStack pack = new ItemStack(RiftPipeGameTests.item("sophisticatedbackpacks:backpack"));
        pack.getOrCreateTag().putUUID(SophisticatedBackpacksCompat.CONTENTS_UUID, UUID.randomUUID());
        check(SophisticatedBackpacksCompat.present(), "the backpack's slots are reached");
        SophisticatedBackpacksCompat.slots(pack).setStackInSlot(0, dank(h, new ItemStack(Items.GOLD_INGOT, 70)));
        chest(h, CHEST).setItem(6, pack);
        asBefore(h, "built");
        BlockMover[] m = new BlockMover[1];
        Restorer[] r = new Restorer[1];
        ItemStack[] mine = new ItemStack[1];
        RollbackPreview[] p = new RollbackPreview[1];
        h.startSequence().thenIdle(2).thenExecute(() -> m[0] = jump(h)).thenWaitUntil(() -> jumped(m[0])).thenExecute(() -> {
            slots(h, docked(h, DOCK.offset(EAST))).set(0, new ItemStack(Items.DIAMOND, 200));
            slots(h, docked(h, DOCK.offset(EAST))).set(3, new ItemStack(Items.DIRT, 5));
            slots(h, packed(h, CHEST.offset(EAST))).set(0, new ItemStack(Items.GOLD_INGOT, 1));
            mine[0] = chest(h, CHEST.offset(EAST)).getItem(4).copy(); // a player has it now, and uses it
            chest(h, CHEST.offset(EAST)).setItem(4, ItemStack.EMPTY);
            slots(h, mine[0]).set(0, new ItemStack(Items.EMERALD, 15));
            RollbackPreview.start(h.getLevel().getServer(), m[0].id, false, x -> p[0] = x);
        }).thenWaitUntil(() -> check(p[0] != null, "no preview yet")).thenExecute(() -> {
            check(p[0].possible() && p[0].notCovered.isEmpty(), "danks are covered: " + p[0].lines());
            check(p[0].itemsBack.equals(java.util.Map.of("minecraft:diamond", 50L, "minecraft:emerald", 75L, "minecraft:gold_ingot", 69L, "dankstorage:dank_1", 1L))
                    && p[0].itemsGo.equals(java.util.Map.of("minecraft:dirt", 5L)), "what is in them is counted: " + p[0].itemsBack + " " + p[0].itemsGo);
            for (ItemStack d : new ItemStack[] {docked(h, DOCK.offset(EAST)), packed(h, CHEST.offset(EAST)), mine[0]}) {
                check(p[0].lines().stream().anyMatch(l -> l.contains("frequency") && l.matches(".*\\b" + DankStorageCompat.frequency(d) + "\\b.*")),
                        "the preview warns of frequency " + DankStorageCompat.frequency(d) + ": " + p[0].lines());
            }
            r[0] = run(h, m[0].id, false);
        }).thenWaitUntil(() -> ran(r[0])).thenExecute(() -> {
            asBefore(h, "rolled back");
            check(in(h, docked(h, DOCK), Items.DIRT) == 0, "what was put in since is gone");
            check(in(h, mine[0], Items.EMERALD) == 90, "the taken one is on the same frequency: it shows the same items, not a second set");
            slots(h, mine[0]).set(0, new ItemStack(Items.EMERALD, 80));
            check(in(h, chest(h, CHEST).getItem(4), Items.EMERALD) == 80, "one list for both");
            slots(h, mine[0]).set(0, new ItemStack(Items.EMERALD, 90));
            r[0] = run(h, m[0].id, true);
        }).thenWaitUntil(() -> ran(r[0])).thenExecute(() -> {
            ItemStack d = docked(h, DOCK.offset(EAST));
            check(in(h, d, Items.DIAMOND) == 200 && in(h, d, Items.DIRT) == 5 && in(h, packed(h, CHEST.offset(EAST)), Items.GOLD_INGOT) == 1, "undone: the danks as they were left");
            check(in(h, mine[0], Items.EMERALD) == 15 && chest(h, CHEST.offset(EAST)).getItem(4).isEmpty(), "undone: the taken one has the 15 it had, got " + in(h, mine[0], Items.EMERALD));
            r[0] = run(h, m[0].id, false);
        }).thenWaitUntil(() -> ran(r[0])).thenExecute(() -> {
            asBefore(h, "rolled back again");
            Backups.forget(h.getLevel().getServer(), m[0].id);
        }).thenSucceed();
    }

    /** One on the same frequency far away goes back too, its open screen is closed first; one that was never used comes back empty and usable. */
    @GameTest(template = EMPTY, batch = BATCH + "_2", timeoutTicks = 1500)
    public static void relocation_rollback_of_a_shared_and_an_unused_dank(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_rollback_of_a_shared_and_an_unused_dank", "dankstorage")) {
            return;
        }
        RelocationTestTeams.roof(h);
        check(DankStorageCompat.present(), "the mod's slots are reached");
        ItemStack shared = dank(h, new ItemStack(Items.DIAMOND, 250)), unused = dank(h);
        dock(h, shared);
        h.setBlock(CHEST, Blocks.CHEST);
        chest(h, CHEST).setItem(4, unused.copy());
        BlockMover[] m = new BlockMover[1];
        Restorer[] r = new Restorer[1];
        ServerPlayer far = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        far.getInventory().setItem(0, shared);
        h.startSequence().thenIdle(2).thenExecute(() -> m[0] = jump(h)).thenWaitUntil(() -> jumped(m[0])).thenExecute(() -> {
            slots(h, shared).set(0, new ItemStack(Items.DIAMOND, 10));
            slots(h, unused).set(0, new ItemStack(Items.IRON_INGOT, 64));
            far.openMenu((MenuProvider) R.call(shared.getItem(), "createProvider", shared));
            check(far.containerMenu != far.inventoryMenu, "its screen is open");
            RelocationTestTeams.online(h.getLevel().getServer()).add(far);
            r[0] = run(h, m[0].id, false);
        }).thenWaitUntil(() -> check(far.containerMenu == far.inventoryMenu, "a rollback closes it as it starts")).thenExecute(() -> {
            check(!r[0].finished(), "it is still at work");
            far.openMenu((MenuProvider) R.call(shared.getItem(), "createProvider", shared)); // opened again meanwhile
        }).thenWaitUntil(() -> ran(r[0])).thenExecute(() -> {
            RelocationTestTeams.online(h.getLevel().getServer()).remove(far);
            check(far.containerMenu == far.inventoryMenu, "the open screen was closed");
            check(in(h, shared, Items.DIAMOND) == 250 && in(h, docked(h, DOCK), Items.DIAMOND) == 250, "every dank on the frequency has the 250 again");
            ItemStack back = chest(h, CHEST).getItem(4);
            check(in(h, back, Items.IRON_INGOT) == 0, "the unused one is empty again");
            slots(h, back).set(0, new ItemStack(Items.IRON_INGOT, 3));
            check(in(h, back, Items.IRON_INGOT) == 3, "and takes items");
            r[0] = run(h, m[0].id, true);
        }).thenWaitUntil(() -> ran(r[0])).thenExecute(() -> {
            check(in(h, shared, Items.DIAMOND) == 10, "undone: 10 on the frequency, got " + in(h, shared, Items.DIAMOND));
            check(in(h, unused, Items.IRON_INGOT) == 64, "undone: the other has its 64 iron");
            Backups.forget(h.getLevel().getServer(), m[0].id);
        }).thenSucceed();
    }
}
