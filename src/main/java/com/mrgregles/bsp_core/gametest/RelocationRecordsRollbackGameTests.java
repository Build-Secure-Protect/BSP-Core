package com.mrgregles.bsp_core.gametest;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.gametest.RiftPipeGameTests.R;
import com.mrgregles.bsp_core.relocation.Backups;
import com.mrgregles.bsp_core.relocation.BlockMover;
import com.mrgregles.bsp_core.relocation.Box;
import com.mrgregles.bsp_core.relocation.Restorer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.util.Map;

/**
 * FR-7: what other mods keep about a block by its place, outside the block, in a full rollback, against the pack's own
 * ({@code -PwithPipes}; without it they pass as skipped). Every block of the base is broken at the landing, which makes the mod forget
 * it; the rollback, and a second one after an undo, must bring back its record as it was before the jump.
 */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class RelocationRecordsRollbackGameTests {
    private static final String EMPTY = "empty";
    private static final String BATCH = "relocation_records_rollback";
    private static final Vec3i EAST = new Vec3i(12, 0, 0);
    private static final BlockPos AT = new BlockPos(3, 2, 3);
    private static final BlockPos MIN = new BlockPos(1, 1, 1), MAX = new BlockPos(6, 5, 6);

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new GameTestAssertException(what);
        }
    }

    private static void place(GameTestHelper h, String block, BlockPos at, BlockPos against) {
        RiftPipeGameTests.placeAs(h, MockPlayers.serverPlayer(h, GameType.CREATIVE), block, h.absolutePos(at), h.absolutePos(against));
        check(h.getBlockEntity(at) != null || !h.getBlockState(at).isAir(), block + " placed");
    }

    private static Restorer run(GameTestHelper h, String id, boolean undo) {
        try {
            return undo ? Restorer.undo(h.getLevel().getServer(), id, 16, "gametest", false, null)
                    : Restorer.rollback(h.getLevel().getServer(), id, 16, "gametest", false, null);
        } catch (IOException e) {
            throw new GameTestAssertException("backup unreadable: " + e);
        }
    }

    private static void ran(Restorer r) {
        check(r != null && r.finished(), "still running");
        check(r.phase() == Restorer.Phase.DONE && r.handlerErrors().isEmpty(), "it finished: " + r.gaveUp() + " " + r.handlerErrors());
    }

    /** Jumps, breaks everything at the landing as a player would, rolls back, undoes that and rolls back again. */
    private static void breakAndRollBack(GameTestHelper h, Runnable gone, java.util.function.Consumer<String> asBefore) {
        RelocationTestTeams.roof(h);
        BlockMover[] m = new BlockMover[1];
        Restorer[] r = new Restorer[1];
        h.startSequence().thenIdle(5).thenExecute(() -> {
            asBefore.accept("built");
            m[0] = BlockMover.start(h.getLevel(), Box.of(h.getLevel().dimension(), h.absolutePos(MIN), h.absolutePos(MAX)), EAST, 16, "gametest", null);
        }).thenWaitUntil(() -> {
            check(m[0] != null && m[0].finished(), "still moving");
            check(m[0].phase() == BlockMover.Phase.DONE && m[0].handlerErrors().isEmpty(), "the move finished: " + m[0].refusal() + " " + m[0].handlerErrors());
        }).thenIdle(2).thenExecute(() -> {
            for (BlockPos p : BlockPos.betweenClosed(MIN.offset(EAST), MAX.offset(EAST))) {
                h.getLevel().destroyBlock(h.absolutePos(p), false);
            }
            h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(h.absolutePos(MIN.offset(EAST)),
                    h.absolutePos(MAX.offset(EAST))).inflate(3)).forEach(net.minecraft.world.entity.Entity::discard);
        }).thenIdle(3).thenExecute(() -> {
            gone.run();
            r[0] = run(h, m[0].id, false);
        }).thenWaitUntil(() -> ran(r[0])).thenIdle(3).thenExecute(() -> {
            asBefore.accept("rolled back");
            r[0] = run(h, m[0].id, true);
        }).thenWaitUntil(() -> ran(r[0])).thenIdle(3).thenExecute(() -> {
            gone.run();
            r[0] = run(h, m[0].id, false);
        }).thenWaitUntil(() -> ran(r[0])).thenIdle(3).thenExecute(() -> {
            asBefore.accept("rolled back again");
            Backups.forget(h.getLevel().getServer(), m[0].id);
        }).thenSucceed();
    }

    /** The waystone record with this id, or null. */
    private static Object waystone(GameTestHelper h, java.util.UUID id) {
        Object all = R.callStatic(R.cls("net.blay09.mods.waystones.core.WaystoneManager"), "get", h.getLevel().getServer());
        return ((java.util.Optional<?>) R.call(all, "getWaystoneById", id)).orElse(null);
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1200)
    public static void relocation_rollback_brings_a_broken_waystone_back_by_its_name(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_rollback_brings_a_broken_waystone_back_by_its_name", "waystones")) {
            return;
        }
        h.setBlock(AT.below(), Blocks.STONE);
        place(h, "waystones:waystone", AT, AT.below());
        java.util.UUID id = (java.util.UUID) R.call(R.call(h.getBlockEntity(AT), "getWaystone"), "getWaystoneUid");
        R.call(waystone(h, id), "setName", "Rollback Home");
        BlockPos named = (BlockPos) R.call(waystone(h, id), "getPos");
        breakAndRollBack(h, () -> check(waystone(h, id) == null, "the mod forgot it"), when -> {
            Object rec = waystone(h, id);
            check(rec != null && "Rollback Home".equals(R.call(rec, "getName")), when + ": its record has its name");
            check(named.equals(R.call(rec, "getPos")), when + ": and its place, got " + R.call(rec, "getPos"));
            for (BlockPos half : new BlockPos[] {AT, AT.above()}) {
                check(id.equals(R.call(R.call(h.getBlockEntity(half), "getWaystone"), "getWaystoneUid")), when + ": the block is that waystone");
            }
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1200)
    public static void relocation_rollback_brings_a_broken_travel_anchors_name_back(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_rollback_brings_a_broken_travel_anchors_name_back", "travelanchors")) {
            return;
        }
        h.setBlock(AT, RiftPipeGameTests.block("travelanchors:travel_anchor"));
        R.call(h.getBlockEntity(AT), "setName", "Home");
        java.util.function.Function<BlockPos, Object> name = p -> R.call(R.callStatic(R.cls("de.castcrafter.travelanchors.TravelAnchorList"), "get", h.getLevel()),
                "getAnchor", h.absolutePos(p));
        breakAndRollBack(h, () -> check(name.apply(AT.offset(EAST)) == null && name.apply(AT) == null, "the mod forgot it"), when -> {
            check("Home".equals(name.apply(AT)), when + ": listed as Home, got " + name.apply(AT));
            check(name.apply(AT.offset(EAST)) == null, when + ": the landing is not listed");
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1200)
    public static void relocation_rollback_brings_a_broken_receivers_id_and_name_back(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_rollback_brings_a_broken_receivers_id_and_name_back", "rftoolsutility")) {
            return;
        }
        h.setBlock(AT.below(), Blocks.STONE);
        place(h, "rftoolsutility:matter_receiver", AT, AT.below());
        Object be = h.getBlockEntity(AT);
        int id = (Integer) R.call(be, "getOrCalculateID");
        R.call(R.callStatic(R.cls("mcjty.rftoolsutility.modules.teleporter.data.TeleportDestinations"), "get", h.getLevel()), "addDestination",
                GlobalPos.of(h.getLevel().dimension(), h.absolutePos(AT)));
        R.call(be, "setName", "Vault");
        R.call(be, "setPrivateAccess", true);
        java.util.function.Function<BlockPos, Object> at = p -> R.call(R.callStatic(R.cls("mcjty.rftoolsutility.modules.teleporter.data.TeleportDestinations"), "get",
                h.getLevel()), "getDestination", GlobalPos.of(h.getLevel().dimension(), h.absolutePos(p)));
        breakAndRollBack(h, () -> check(at.apply(AT.offset(EAST)) == null && at.apply(AT) == null, "the mod forgot it"), when -> {
            Object d = at.apply(AT);
            check(d != null && "Vault".equals(R.call(d, "getName")) && Boolean.TRUE.equals(R.call(d, "isPrivateAccess")), when + ": listed as Vault, private");
            Object now = R.call(R.callStatic(R.cls("mcjty.rftoolsutility.modules.teleporter.data.TeleportDestinations"), "get", h.getLevel()), "getIdForCoordinate",
                    GlobalPos.of(h.getLevel().dimension(), h.absolutePos(AT)));
            check(Integer.valueOf(id).equals(now) && Integer.valueOf(id).equals(R.call(h.getBlockEntity(AT), "getId")), when + ": by the id transmitters dial, " + id + ", got " + now);
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1200)
    @SuppressWarnings("unchecked")
    public static void relocation_rollback_brings_a_broken_force_relays_binding_back(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_rollback_brings_a_broken_force_relays_binding_back", "botania")) {
            return;
        }
        h.setBlock(AT, RiftPipeGameTests.block("botania:piston_relay"));
        Map<BlockPos, BlockPos> map = (Map<BlockPos, BlockPos>) R.get(R.callStatic(R.cls("vazkii.botania.common.block.ForceRelayBlock$WorldData"), "get", h.getLevel()), "mapping");
        BlockPos bound = h.absolutePos(new BlockPos(8, 2, 3));
        map.put(h.absolutePos(AT), bound);
        breakAndRollBack(h, () -> check(!map.containsKey(h.absolutePos(AT.offset(EAST))) && !map.containsKey(h.absolutePos(AT)), "the mod forgot it"),
                when -> check(bound.equals(map.get(h.absolutePos(AT))), when + ": bound where it was, got " + map.get(h.absolutePos(AT))));
    }

    private static long inDucts(GameTestHelper h, BlockPos rel, boolean fluid) {
        Object grid = R.call(h.getBlockEntity(rel), "getGrid");
        return grid == null ? -1 : fluid ? (Integer) R.call(grid, "getFluidAmount") : (Long) R.call(grid, "getEnergy");
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1200)
    public static void relocation_rollback_brings_what_was_in_broken_ducts_back(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_rollback_brings_what_was_in_broken_ducts_back", "thermal_dynamics")) {
            return;
        }
        for (int x = 2; x <= 5; x++) {
            for (int z : new int[] {3, 5}) {
                BlockPos at = new BlockPos(x, 2, z);
                h.setBlock(at.below(), Blocks.STONE);
                place(h, z == 3 ? "thermal:energy_duct" : "thermal:fluid_duct", at, x == 2 ? at.below() : at.west());
            }
        }
        R.call(R.call(h.getBlockEntity(new BlockPos(2, 2, 3)), "getGrid"), "setEnergy", 9003L);
        R.call(R.call(h.getBlockEntity(new BlockPos(2, 2, 5)), "getGrid"), "setFluid",
                new net.minecraftforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.WATER, 3003));
        breakAndRollBack(h, () -> check(h.getBlockEntity(new BlockPos(2, 2, 3).offset(EAST)) == null, "the ducts are gone"), when -> {
            for (int x : new int[] {2, 5}) {
                long e = inDucts(h, new BlockPos(x, 2, 3), false), f = inDucts(h, new BlockPos(x, 2, 5), true);
                check(e == 9003 && f == 3003, when + ": 9003 energy and 3003 mB in one line of ducts, got " + e + " and " + f);
            }
        });
    }

    private static int cobble(GameTestHelper h, BlockPos rel) {
        net.minecraft.world.Container c = (net.minecraft.world.Container) h.getBlockEntity(rel);
        return c == null ? -1 : c.countItem(net.minecraft.world.item.Items.COBBLESTONE);
    }

    /** The connectors and cables get their own ids back, which the controller's channels name them by: the channel runs again. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1600)
    public static void relocation_rollback_brings_a_broken_xnet_channel_back(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_rollback_brings_a_broken_xnet_channel_back", "xnet")) {
            return;
        }
        BlockPos chestA = new BlockPos(2, 2, 3), connector = chestA.east(), chestB = connector.south(), controller = connector.east();
        h.setBlock(chestA, Blocks.CHEST);
        h.setBlock(chestB, Blocks.CHEST);
        ((net.minecraft.world.Container) h.getBlockEntity(chestA)).setItem(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COBBLESTONE, 16));
        place(h, "xnet:connector_red", connector, chestA);
        place(h, "xnet:controller", controller, connector);
        var c = h.getBlockEntity(controller);
        c.getCapability(net.minecraftforge.common.capabilities.ForgeCapabilities.ENERGY, null).ifPresent(e -> e.receiveEnergy(Integer.MAX_VALUE, false));
        R.call(c, "createChannel", 0, "xnet.item");
        RiftPipeGameTests.xnetConnector(c, h.absolutePos(chestA), net.minecraft.core.Direction.EAST, true);
        RiftPipeGameTests.xnetConnector(c, h.absolutePos(chestB), net.minecraft.core.Direction.NORTH, false);
        R.call(c, "markAsDirty");
        RelocationTestTeams.roof(h);
        BlockMover[] m = new BlockMover[1];
        Restorer[] r = new Restorer[1];
        h.startSequence().thenWaitUntil(() -> check(cobble(h, chestB) == 16, "the channel moves the 16 cobblestone: " + cobble(h, chestB)))
                .thenExecute(() -> m[0] = BlockMover.start(h.getLevel(), Box.of(h.getLevel().dimension(), h.absolutePos(MIN), h.absolutePos(MAX)), EAST, 16, "gametest", null))
                .thenWaitUntil(() -> check(m[0].finished() && m[0].phase() == BlockMover.Phase.DONE, "still moving"))
                .thenExecute(() -> {
                    // others take numbers meanwhile, so new ones would not be the old ones by chance
                    for (BlockPos p : new BlockPos[] {controller, connector, chestA, chestB}) {
                        h.getLevel().destroyBlock(h.absolutePos(p.offset(EAST)), false);
                    }
                    BlockPos other = new BlockPos(9, 2, 8);
                    h.setBlock(other.below(), Blocks.STONE);
                    place(h, "xnet:connector_red", other, other.below());
                    place(h, "xnet:connector_red", other.east(), other);
                    h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(h.absolutePos(connector.offset(EAST))).inflate(5))
                            .forEach(net.minecraft.world.entity.Entity::discard);
                    r[0] = run(h, m[0].id, false);
                })
                .thenWaitUntil(() -> ran(r[0]))
                .thenExecute(() -> {
                    check(cobble(h, chestB) == 16, "rolled back: 16 cobblestone in the second chest, got " + cobble(h, chestB));
                    ((net.minecraft.world.Container) h.getBlockEntity(chestA)).setItem(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COBBLESTONE, 8));
                })
                .thenWaitUntil(() -> check(cobble(h, chestB) == 24, "the channel moves the 8 more: " + cobble(h, chestB)))
                .thenExecute(() -> Backups.forget(h.getLevel().getServer(), m[0].id))
                .thenSucceed();
    }

    private static net.minecraft.world.Container chest(GameTestHelper h, BlockPos at, net.minecraft.world.item.ItemStack holds) {
        h.setBlock(at, Blocks.CHEST);
        ((net.minecraft.world.Container) h.getBlockEntity(at)).setItem(4, holds);
        return (net.minecraft.world.Container) h.getBlockEntity(at);
    }

    /**
     * A store kept by an id on an item, one left in the base and emptied, one taken by a player: the rollback brings both back full, and
     * the taken one keeps what is in it, for itself; the undo puts the emptied one back.
     */
    private static void emptyAndRollBack(GameTestHelper h, java.util.function.Supplier<net.minecraft.world.item.ItemStack> full,
                                         java.util.function.ToLongFunction<net.minecraft.world.item.ItemStack> in, java.util.function.Consumer<net.minecraft.world.item.ItemStack> empty,
                                         String previewed, long held, Runnable alsoBefore) {
        RelocationTestTeams.roof(h);
        BlockPos other = AT.east(2);
        chest(h, AT, full.get());
        chest(h, other, full.get());
        java.util.function.Function<BlockPos, net.minecraft.world.item.ItemStack> at = p -> {
            check(h.getBlockEntity(p) instanceof net.minecraft.world.Container, "a chest at " + p.toShortString());
            return ((net.minecraft.world.Container) h.getBlockEntity(p)).getItem(4);
        };
        BlockMover[] m = new BlockMover[1];
        Restorer[] r = new Restorer[1];
        com.mrgregles.bsp_core.relocation.RollbackPreview[] seen = new com.mrgregles.bsp_core.relocation.RollbackPreview[1];
        net.minecraft.world.item.ItemStack[] mine = new net.minecraft.world.item.ItemStack[1];
        h.startSequence().thenIdle(5).thenExecute(() -> {
            check(in.applyAsLong(at.apply(AT)) == held, "full before: " + in.applyAsLong(at.apply(AT)));
            m[0] = BlockMover.start(h.getLevel(), Box.of(h.getLevel().dimension(), h.absolutePos(MIN), h.absolutePos(MAX)), EAST, 16, "gametest", null);
        }).thenWaitUntil(() -> check(m[0].finished() && m[0].phase() == BlockMover.Phase.DONE, "still moving: " + m[0].refusal())).thenExecute(() -> {
            empty.accept(at.apply(AT.offset(EAST)));
            mine[0] = at.apply(other.offset(EAST)).copy();
            ((net.minecraft.world.Container) h.getBlockEntity(other.offset(EAST))).setItem(4, net.minecraft.world.item.ItemStack.EMPTY);
            com.mrgregles.bsp_core.relocation.RollbackPreview.start(h.getLevel().getServer(), m[0].id, false, x -> seen[0] = x);
        }).thenWaitUntil(() -> check(seen[0] != null, "no preview yet")).thenExecute(() -> {
            check(seen[0].possible() && seen[0].itemsBack.getOrDefault(previewed, 0L) >= 2 * held - in.applyAsLong(at.apply(AT.offset(EAST))),
                    "the preview counts what is in them: " + seen[0].itemsBack);
            r[0] = run(h, m[0].id, false);
        }).thenWaitUntil(() -> ran(r[0])).thenIdle(3).thenExecute(() -> {
            check(in.applyAsLong(at.apply(AT)) == held, "rolled back: the emptied one is full again, got " + in.applyAsLong(at.apply(AT)));
            check(in.applyAsLong(at.apply(other)) == held, "rolled back: the taken one is back and full, got " + in.applyAsLong(at.apply(other)));
            alsoBefore.run();
            empty.accept(mine[0]);
            check(in.applyAsLong(at.apply(other)) == held, "they share nothing");
            r[0] = run(h, m[0].id, true);
        }).thenWaitUntil(() -> ran(r[0])).thenExecute(() -> {
            check(in.applyAsLong(at.apply(AT.offset(EAST))) < held, "undone: the emptied one is as it was");
            check(at.apply(other.offset(EAST)).isEmpty(), "undone: the taken one is not in the chest");
            Backups.forget(h.getLevel().getServer(), m[0].id);
        }).thenSucceed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1200)
    public static void relocation_rollback_brings_ae2_things_disks_back(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_rollback_brings_ae2_things_disks_back", "ae2things")) {
            return;
        }
        Object all = R.callStatic(R.cls("io.github.projectet.ae2things.util.StorageManager"), "getInstance", h.getLevel().getServer());
        java.util.function.Supplier<net.minecraft.world.item.ItemStack> full = () -> {
            net.minecraft.world.item.ItemStack s = new net.minecraft.world.item.ItemStack(RiftPipeGameTests.item("ae2things:disk_drive_4k"));
            java.util.UUID id = java.util.UUID.randomUUID();
            s.getOrCreateTag().putUUID("diskuuid", id);
            s.getOrCreateTag().putLong("ic", 700);
            net.minecraft.nbt.CompoundTag key = new net.minecraft.nbt.CompoundTag(), disk = new net.minecraft.nbt.CompoundTag();
            key.putString("#c", "ae2:i");
            key.putString("id", "minecraft:diamond");
            net.minecraft.nbt.ListTag keys = new net.minecraft.nbt.ListTag();
            keys.add(key);
            disk.put("keys", keys);
            disk.putLongArray("amts", new long[] {700});
            disk.putLong("ic", 700);
            R.call(all, "updateDisk", id, R.callStatic(R.cls("io.github.projectet.ae2things.util.DataStorage"), "fromNbt", disk));
            return s;
        };
        java.util.function.Function<net.minecraft.world.item.ItemStack, Object> disk = s -> s.getTag() == null || !s.getTag().hasUUID("diskuuid") ? null
                : ((Map<?, ?>) R.get(all, "disks")).get(s.getTag().getUUID("diskuuid"));
        BlockPos drive = new BlockPos(5, 2, 5);
        h.setBlock(drive, RiftPipeGameTests.block("ae2:drive"));
        Object cells = R.call(h.getBlockEntity(drive), "getInternalInventory");
        net.minecraft.world.item.ItemStack inDrive = full.get();
        R.call(cells, "setItemDirect", 0, inDrive);
        java.util.UUID id = inDrive.getTag().getUUID("diskuuid");
        emptyAndRollBack(h, full, s -> disk.apply(s) == null ? -1 : (Long) R.get(disk.apply(s), "itemCount"), s -> {
            R.call(all, "updateDisk", s.getTag().getUUID("diskuuid"), R.callStatic(R.cls("io.github.projectet.ae2things.util.DataStorage"), "fromNbt", new net.minecraft.nbt.CompoundTag()));
            if (h.getBlockEntity(drive.offset(EAST)) != null) { // and the one in the drive
                R.call(all, "updateDisk", id, R.callStatic(R.cls("io.github.projectet.ae2things.util.DataStorage"), "fromNbt", new net.minecraft.nbt.CompoundTag()));
            }
        }, "minecraft:diamond", 700, () -> {
            Object cell = R.call(h.getBlockEntity(drive), "getOriginalCellInventory", 0);
            check(cell != null && (Long) R.call(cell, "getStoredItemCount") == 700, "rolled back: the drive shows 700, got " + (cell == null ? null : R.call(cell, "getStoredItemCount")));
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1200)
    public static void relocation_rollback_brings_infinity_backpacks_back(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_rollback_brings_infinity_backpacks_back", "industrialforegoing")) {
            return;
        }
        Object all = R.callStatic(R.cls("com.buuz135.industrial.worlddata.BackpackDataManager"), "getData", h.getLevel());
        java.util.function.Function<net.minecraft.world.item.ItemStack, net.minecraftforge.items.IItemHandler> slots = s ->
                (net.minecraftforge.items.IItemHandler) R.call(all, "getBackpack", s.getTag().getString("Id"));
        emptyAndRollBack(h, () -> {
            net.minecraft.world.item.ItemStack s = new net.minecraft.world.item.ItemStack(RiftPipeGameTests.item("industrialforegoing:infinity_backpack"));
            java.util.UUID id = java.util.UUID.randomUUID();
            s.getOrCreateTag().putString("Id", id.toString());
            R.call(all, "createBackPack", id);
            slots.apply(s).insertItem(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.EMERALD, 50), false);
            return s;
        }, s -> slots.apply(s) == null ? -1 : slots.apply(s).getStackInSlot(0).getCount(), s -> slots.apply(s).extractItem(0, 45, false), "minecraft:emerald", 50, () -> {});
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1200)
    public static void relocation_rollback_brings_what_was_in_broken_deep_resonance_blocks_back(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_rollback_brings_what_was_in_broken_deep_resonance_blocks_back", "deepresonance")) {
            return;
        }
        BlockPos gen = new BlockPos(5, 2, 5);
        h.setBlock(AT.below(), Blocks.STONE);
        h.setBlock(gen.below(), Blocks.STONE);
        place(h, "deepresonance:tank", AT, AT.below());
        place(h, "deepresonance:tank", AT.above(), AT);
        place(h, "deepresonance:generator_part", gen, gen.below());
        Object tank = R.call(h.getBlockEntity(AT), "getBlob");
        check(tank != null && (Integer) R.call(tank, "getTankBlocks") == 2, "the two tanks are one");
        R.call(tank, "setStack", new net.minecraftforge.fluids.FluidStack(net.minecraftforge.registries.ForgeRegistries.FLUIDS.getValue(
                new net.minecraft.resources.ResourceLocation("deepresonance:liquid_crystal")), 5000));
        java.util.function.ToIntFunction<BlockPos> energy = p -> {
            Object net = R.callStatic(R.cls("mcjty.deepresonance.modules.generator.data.DRGeneratorNetwork"), "getNetwork", h.getLevel());
            Object blob = R.call(net, "getBlob", (Integer) R.call(h.getBlockEntity(p), "getMultiblockId"));
            return blob == null ? -1 : (Integer) R.call(blob, "getEnergy");
        };
        R.call(R.call(R.callStatic(R.cls("mcjty.deepresonance.modules.generator.data.DRGeneratorNetwork"), "getNetwork", h.getLevel()), "getBlob",
                (Integer) R.call(h.getBlockEntity(gen), "getMultiblockId")), "setEnergy", 777);
        breakAndRollBack(h, () -> check(h.getBlockEntity(AT.offset(EAST)) == null, "the tanks are gone"), when -> {
            Object blob = R.call(h.getBlockEntity(AT.above()), "getBlob");
            int n = blob == null ? -1 : (Integer) R.call(R.call(blob, "getData"), "getAmount");
            check(n == 5000 && (Integer) R.call(blob, "getTankBlocks") == 2, when + ": 5000 mB in one tank of two, got " + n);
            check(energy.applyAsInt(gen) == 777, when + ": 777 energy in the generator, got " + energy.applyAsInt(gen));
        });
    }
}
