package com.mrgregles.bsp_core.gametest;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.gametest.RiftPipeGameTests.R;
import com.mrgregles.bsp_core.relocation.Backups;
import com.mrgregles.bsp_core.relocation.BlockMover;
import com.mrgregles.bsp_core.relocation.Box;
import com.mrgregles.bsp_core.relocation.Restorer;
import com.mrgregles.bsp_core.relocation.RollbackPreview;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.registries.ForgeRegistries;

import java.io.IOException;
import java.util.Optional;
import java.util.UUID;

/**
 * GameTests for Sophisticated Storage in a full rollback (FR-6b), against the pack's own ({@code -PwithStorage}; without it they pass as
 * skipped): placed storages, whose items are in the block, and packed ones, whose items the mod keeps in a list by id.
 */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class RelocationSophisticatedRollbackGameTests {
    private static final String EMPTY = "empty";
    private static final String BATCH = "relocation_sophisticated_rollback";
    private static final Vec3i EAST = new Vec3i(12, 0, 0);
    private static final BlockPos CONTROLLER = new BlockPos(2, 2, 2), BARREL = new BlockPos(3, 2, 2), BOX = new BlockPos(5, 2, 3), CHEST = new BlockPos(2, 1, 3),
            WORK = new BlockPos(4, 2, 7), FAR = new BlockPos(8, 2, 7);
    private static final BlockPos MIN = new BlockPos(1, 1, 1), MAX = new BlockPos(5, 3, 3);

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new GameTestAssertException(what);
        }
    }

    private static Object list() {
        return R.callStatic(R.cls("net.p3pp3rf1y.sophisticatedstorage.block.ItemContentsStorage"), "get");
    }

    private static IItemHandler items(GameTestHelper h, BlockPos rel) {
        BlockEntity be = h.getBlockEntity(rel);
        check(be != null, "a block entity at " + rel.toShortString());
        return be.getCapability(ForgeCapabilities.ITEM_HANDLER, Direction.UP).orElseThrow(() -> new GameTestAssertException("no items at " + rel.toShortString()));
    }

    private static int in(GameTestHelper h, BlockPos rel, Item item) {
        IItemHandler s = items(h, rel);
        int n = 0;
        for (int i = 0; i < s.getSlots(); i++) {
            n += s.getStackInSlot(i).is(item) ? s.getStackInSlot(i).getCount() : 0;
        }
        return n;
    }

    private static void put(GameTestHelper h, BlockPos rel, ItemStack stack) {
        IItemHandler s = items(h, rel);
        for (int i = 0; i < s.getSlots() && !stack.isEmpty(); i++) {
            stack = s.insertItem(i, stack, false);
        }
        check(stack.isEmpty(), "everything goes into " + rel.toShortString());
    }

    private static void take(GameTestHelper h, BlockPos rel, Item item, int count) {
        IItemHandler s = items(h, rel);
        for (int i = 0; i < s.getSlots() && count > 0; i++) {
            if (s.getStackInSlot(i).is(item)) {
                count -= s.extractItem(i, count, false).getCount();
            }
        }
        check(count == 0, "enough to take at " + rel.toShortString());
    }

    private static UUID id(ItemStack packed) {
        return packed.getTag() != null && packed.getTag().hasUUID("uuid") ? packed.getTag().getUUID("uuid") : null;
    }

    private static CompoundTag store(UUID id) {
        return id == null ? null : (CompoundTag) ((Optional<?>) R.call(list(), "getStorageContents", id)).orElse(null);
    }

    /** How many of {@code item} the packed storage {@code id} holds; -1 when nothing is kept for it. */
    private static int in(UUID id, Item item) {
        return store(id) == null ? -1 : count(store(id), item, -1);
    }

    /** The items of a kind in saved data; {@code set} (0 or more) becomes the count of each stack of it. */
    private static int count(Tag tag, Item item, int set) {
        int n = 0;
        if (tag instanceof CompoundTag c) {
            if (c.getString("id").equals(String.valueOf(ForgeRegistries.ITEMS.getKey(item))) && c.contains("realCount")) {
                n += c.getInt("realCount");
                if (set >= 0) {
                    c.putInt("realCount", set);
                    c.putByte("Count", (byte) set);
                }
            }
            for (String k : c.getAllKeys()) {
                n += count(c.get(k), item, set);
            }
        } else if (tag instanceof ListTag l) {
            for (Tag t : l) {
                n += count(t, item, set);
            }
        }
        return n;
    }

    private static void place(GameTestHelper h, String block, BlockPos rel) {
        h.setBlock(rel.below(), Blocks.STONE);
        RiftPipeGameTests.placeAs(h, MockPlayers.serverPlayer(h, GameType.CREATIVE), block, h.absolutePos(rel), h.absolutePos(rel.below()));
        check(h.getBlockEntity(rel) != null, block + " placed");
    }

    /** Breaks the storage at {@code rel} the mod's own way: what is in it goes on in the item. */
    private static ItemStack packed(GameTestHelper h, BlockPos rel) {
        BlockPos at = h.absolutePos(rel);
        ItemStack drop = Block.getDrops(h.getLevel().getBlockState(at), h.getLevel(), at, h.getBlockEntity(rel)).get(0);
        check(id(drop) != null && store(id(drop)) != null, "its contents went into the mod's list: " + drop.getTag());
        h.getLevel().removeBlock(at, false);
        h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(2)).forEach(ItemEntity::discard);
        return drop;
    }

    private static ItemStack inChest(GameTestHelper h, BlockPos chest) {
        check(h.getBlockEntity(chest) instanceof Container, "a chest at " + chest.toShortString());
        return ((Container) h.getBlockEntity(chest)).getItem(4);
    }

    private static void chest(GameTestHelper h, ItemStack holds) {
        h.setBlock(CHEST, Blocks.CHEST);
        ((Container) h.getBlockEntity(CHEST)).setItem(4, holds);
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
        check(in(h, BARREL, Items.DIAMOND) == 40, when + ": 40 diamonds in the barrel, got " + in(h, BARREL, Items.DIAMOND));
        check(in(h, CONTROLLER, Items.DIAMOND) == 40, when + ": the controller reaches them, got " + in(h, CONTROLLER, Items.DIAMOND));
        check(in(h, BOX, Items.EMERALD) == 30, when + ": 30 emeralds in the shulker box, got " + in(h, BOX, Items.EMERALD));
        check(in(id(inChest(h, CHEST)), Items.GOLD_INGOT) == 25, when + ": 25 gold in the packed box in the chest, got " + in(id(inChest(h, CHEST)), Items.GOLD_INGOT));
    }

    /** The id a placed storage keeps for the item it becomes. */
    private static UUID keeps(GameTestHelper h, BlockPos rel) {
        CompoundTag w = h.getBlockEntity(rel).saveWithoutMetadata().getCompound("storageWrapper");
        return w.hasUUID("uuid") ? w.getUUID("uuid") : null;
    }

    @GameTest(template = EMPTY, batch = BATCH + "_1", timeoutTicks = 1200)
    public static void relocation_rollback_brings_sophisticated_storage_contents_back(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_rollback_brings_sophisticated_storage_contents_back", "sophisticatedstorage")) {
            return;
        }
        RelocationTestTeams.roof(h);
        place(h, "sophisticatedstorage:shulker_box", WORK);
        put(h, WORK, new ItemStack(Items.GOLD_INGOT, 25));
        chest(h, packed(h, WORK));
        place(h, "sophisticatedstorage:controller", CONTROLLER);
        place(h, "sophisticatedstorage:barrel", BARREL);
        place(h, "sophisticatedstorage:shulker_box", BOX);
        put(h, BARREL, new ItemStack(Items.DIAMOND, 40));
        put(h, BOX, new ItemStack(Items.EMERALD, 30));
        R.call(R.call(h.getBlockEntity(BOX), "getStorageWrapper"), "getContentsUuid"); // as once its screen was open: it has the id its item will have
        check(keeps(h, BOX) != null, "the box has an id");
        BlockMover[] m = new BlockMover[1];
        Restorer[] r = new Restorer[1];
        ItemStack[] taken = new ItemStack[2];
        RollbackPreview[] p = new RollbackPreview[1];
        h.startSequence().thenWaitUntil(() -> asBefore(h, "built")).thenExecute(() -> m[0] = jump(h)).thenWaitUntil(() -> jumped(m[0])).thenExecute(() -> {
            take(h, BARREL.offset(EAST), Items.DIAMOND, 30);
            taken[0] = packed(h, BOX.offset(EAST)); // a player has it now, and uses it
            count(store(id(taken[0])), Items.EMERALD, 5);
            taken[1] = inChest(h, CHEST.offset(EAST)).copy();
            ((Container) h.getBlockEntity(CHEST.offset(EAST))).setItem(4, ItemStack.EMPTY);
            count(store(id(taken[1])), Items.GOLD_INGOT, 3);
            RollbackPreview.start(h.getLevel().getServer(), m[0].id, false, x -> p[0] = x);
        }).thenWaitUntil(() -> check(p[0] != null, "no preview yet")).thenExecute(() -> {
            check(p[0].possible() && p[0].notCovered.isEmpty(), "Sophisticated Storage is covered: " + p[0].lines());
            check(p[0].itemsBack.getOrDefault("minecraft:diamond", 0L) == 30 && p[0].itemsBack.getOrDefault("minecraft:emerald", 0L) == 30
                    && p[0].itemsBack.getOrDefault("minecraft:gold_ingot", 0L) == 25, "what is in the storages is counted: " + p[0].itemsBack);
            r[0] = run(h, m[0].id, false);
        }).thenWaitUntil(() -> ran(r[0])).thenWaitUntil(() -> asBefore(h, "rolled back")).thenExecute(() -> {
            check(in(id(taken[0]), Items.EMERALD) == 5 && in(id(taken[1]), Items.GOLD_INGOT) == 3, "the taken ones keep what is in them, "
                    + in(id(taken[0]), Items.EMERALD) + " and " + in(id(taken[1]), Items.GOLD_INGOT));
            check(!id(taken[1]).equals(id(inChest(h, CHEST))), "the packed box that came back shares nothing with the taken one");
            check(!id(taken[0]).equals(keeps(h, BOX)), "nor will the placed one once it is broken");
            r[0] = run(h, m[0].id, true);
        }).thenWaitUntil(() -> ran(r[0])).thenExecute(() -> {
            check(in(h, BARREL.offset(EAST), Items.DIAMOND) == 10, "undone: 10 diamonds in the barrel, got " + in(h, BARREL.offset(EAST), Items.DIAMOND));
            h.assertBlockPresent(Blocks.AIR, BOX.offset(EAST));
            check(inChest(h, CHEST.offset(EAST)).isEmpty(), "undone: the packed box is not in the chest");
            check(in(id(taken[0]), Items.EMERALD) == 5 && in(id(taken[1]), Items.GOLD_INGOT) == 3, "the taken ones are left alone");
            r[0] = run(h, m[0].id, false);
        }).thenWaitUntil(() -> ran(r[0])).thenWaitUntil(() -> asBefore(h, "rolled back again")).thenExecute(() -> Backups.forget(h.getLevel().getServer(), m[0].id)).thenSucceed();
    }

    /** A shulker box in a packed barrel in a chest: its contents are named only by the barrel's. Stopped partway and run again, it ends the same. */
    @GameTest(template = EMPTY, batch = BATCH + "_2", timeoutTicks = 1200)
    public static void relocation_rollback_reaches_a_box_in_a_packed_barrel(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_rollback_reaches_a_box_in_a_packed_barrel", "sophisticatedstorage")) {
            return;
        }
        RelocationTestTeams.roof(h);
        place(h, "sophisticatedstorage:shulker_box", WORK);
        put(h, WORK, new ItemStack(Items.LAPIS_LAZULI, 7));
        ItemStack inner = packed(h, WORK);
        place(h, "sophisticatedstorage:barrel", WORK);
        put(h, WORK, inner.copy());
        R.call(h.getBlockEntity(WORK), "setPacked", true);
        chest(h, packed(h, WORK));
        BlockMover[] m = new BlockMover[1];
        Restorer[] r = new Restorer[1];
        UUID[] first = new UUID[1];
        ItemStack[] taken = new ItemStack[1];
        h.startSequence().thenExecute(() -> m[0] = jump(h)).thenWaitUntil(() -> jumped(m[0])).thenExecute(() -> {
            taken[0] = inChest(h, CHEST.offset(EAST)).copy();
            ((Container) h.getBlockEntity(CHEST.offset(EAST))).setItem(4, ItemStack.EMPTY);
            count(store(id(inner)), Items.LAPIS_LAZULI, 1);
            Restorer.failAtForTest = Restorer.Phase.WAKE;
            r[0] = run(h, m[0].id, false);
        }).thenWaitUntil(() -> check(r[0] != null && r[0].finished(), "still running")).thenExecute(() -> {
            check(r[0].phase() == Restorer.Phase.FAILED, "it stopped partway");
            first[0] = id(inChest(h, CHEST));
            r[0] = run(h, m[0].id, false);
        }).thenWaitUntil(() -> ran(r[0])).thenExecute(() -> {
            UUID barrel = id(inChest(h, CHEST));
            check(barrel != null && barrel.equals(first[0]) && !barrel.equals(id(taken[0])), "the same new store for the barrel both times");
            UUID[] box = new UUID[1];
            com.mrgregles.bsp_core.relocation.Outside.ids(store(barrel), u -> box[0] = in(u, Items.LAPIS_LAZULI) >= 0 && !u.equals(barrel) ? u : box[0]);
            check(box[0] != null && in(box[0], Items.LAPIS_LAZULI) == 7, "7 lapis in the box in it, got " + in(box[0], Items.LAPIS_LAZULI));
            check(!box[0].equals(id(inner)) && in(id(inner), Items.LAPIS_LAZULI) == 1, "the taken one keeps its own");
            Backups.forget(h.getLevel().getServer(), m[0].id);
        }).thenSucceed();
    }

    private static ItemStack link(GameTestHelper h, ItemStack linker, BlockPos rel) {
        Object result = R.callStatic(R.cls("net.p3pp3rf1y.sophisticatedcore.linkedstorage.LinkedStorageService"), "linkWithResult", h.getLevel(), UUID.randomUUID(), linker, h.getBlockEntity(rel));
        check(result.toString().equals("SUCCESS"), "linked: " + result);
        return linker;
    }

    /** Linked storages share one content with other places: it is never rolled back, and the block comes home as it stands. */
    @GameTest(template = EMPTY, batch = BATCH + "_3", timeoutTicks = 1200)
    public static void relocation_rollback_leaves_linked_storage_as_it_is(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_rollback_leaves_linked_storage_as_it_is", "sophisticatedstorage")) {
            return;
        }
        RelocationTestTeams.roof(h);
        BlockPos later = new BlockPos(5, 2, 2);
        place(h, "sophisticatedstorage:barrel", BARREL);
        place(h, "sophisticatedstorage:barrel", later);
        place(h, "sophisticatedstorage:barrel", FAR);
        put(h, BARREL, new ItemStack(Items.DIAMOND, 20));
        put(h, later, new ItemStack(Items.EMERALD, 10));
        ItemStack linker = new ItemStack(RiftPipeGameTests.item("sophisticatedcore:ender_linker"), 4);
        link(h, link(h, linker, BARREL), FAR);
        BlockMover[] m = new BlockMover[1];
        Restorer[] r = new Restorer[1];
        RollbackPreview[] p = new RollbackPreview[1];
        h.startSequence().thenWaitUntil(() -> check(in(h, FAR, Items.DIAMOND) == 20, "linked")).thenExecute(() -> m[0] = jump(h)).thenWaitUntil(() -> jumped(m[0])).thenExecute(() -> {
            take(h, FAR, Items.DIAMOND, 5);
            link(h, new ItemStack(linker.getItem()), later.offset(EAST));
            take(h, later.offset(EAST), Items.EMERALD, 4);
            RollbackPreview.start(h.getLevel().getServer(), m[0].id, false, x -> p[0] = x);
        }).thenWaitUntil(() -> check(p[0] != null, "no preview yet")).thenExecute(() -> {
            check(p[0].lines().stream().anyMatch(l -> l.startsWith("2 linked storages")), "the preview names them: " + p[0].lines());
            check(p[0].itemsBack.isEmpty() && p[0].itemsGo.isEmpty(), "and promises nothing of what is in them: " + p[0].itemsBack);
            Restorer.failAtForTest = Restorer.Phase.WAKE;
            r[0] = run(h, m[0].id, false);
        }).thenWaitUntil(() -> check(r[0] != null && r[0].finished(), "still running")).thenExecute(() -> r[0] = run(h, m[0].id, false)).thenWaitUntil(() -> ran(r[0])).thenExecute(() -> {
            check(in(h, BARREL, Items.DIAMOND) == 15 && in(h, FAR, Items.DIAMOND) == 15, "both show the 15 there are, " + in(h, BARREL, Items.DIAMOND) + " and " + in(h, FAR, Items.DIAMOND));
            check((Boolean) R.call(h.getBlockEntity(later), "isLinkedStorage") && in(h, later, Items.EMERALD) == 6, "the one linked since is still linked, with 6, got " + in(h, later, Items.EMERALD));
            r[0] = run(h, m[0].id, true);
        }).thenWaitUntil(() -> ran(r[0])).thenExecute(() -> {
            check(in(h, BARREL.offset(EAST), Items.DIAMOND) == 15 && in(h, later.offset(EAST), Items.EMERALD) == 6, "undone: the same at the landing");
            Backups.forget(h.getLevel().getServer(), m[0].id);
        }).thenSucceed();
    }

    /** FR-7: a shulker box item with an id but nothing kept for it, filled at the landing and left in the base, comes home empty. */
    @GameTest(template = EMPTY, batch = BATCH + "_unused", timeoutTicks = 1200)
    public static void relocation_rollback_empties_a_packed_storage_first_used_since(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_rollback_empties_a_packed_storage_first_used_since", "sophisticatedstorage")) {
            return;
        }
        RelocationTestTeams.roof(h);
        ItemStack box = new ItemStack(RiftPipeGameTests.item("sophisticatedstorage:shulker_box"));
        UUID id = UUID.randomUUID();
        box.getOrCreateTag().putUUID("uuid", id);
        chest(h, box);
        CompoundTag since = new CompoundTag();
        since.putString("Since", "the jump");
        BlockMover[] m = new BlockMover[1];
        Restorer[] r = new Restorer[1];
        h.startSequence().thenExecute(() -> m[0] = jump(h)).thenWaitUntil(() -> jumped(m[0])).thenExecute(() -> {
            R.call(list(), "setStorageContents", id, since);
            r[0] = run(h, m[0].id, false);
        }).thenWaitUntil(() -> ran(r[0])).thenExecute(() -> {
            check(id.equals(id(inChest(h, CHEST))) && store(id) == null, "rolled back: nothing is kept for it, got " + store(id));
            r[0] = run(h, m[0].id, true);
        }).thenWaitUntil(() -> ran(r[0])).thenExecute(() -> {
            check(id.equals(id(inChest(h, CHEST.offset(EAST)))) && since.equals(store(id)), "undone: what was in it is back, got " + store(id));
            Backups.forget(h.getLevel().getServer(), m[0].id);
        }).thenSucceed();
    }
}
