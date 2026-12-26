package com.mrgregles.bsp_core.gametest;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.chunk.ChunkLoading;
import com.mrgregles.bsp_core.coin.CoinFactoryBlock;
import com.mrgregles.bsp_core.coin.CoinFactoryBlockEntity;
import com.mrgregles.bsp_core.coin.CoinTier;
import com.mrgregles.bsp_core.data.TotemLedger;
import com.mrgregles.bsp_core.link.LinkCardItem;
import com.mrgregles.bsp_core.machine.MachineBlock;
import com.mrgregles.bsp_core.machine.MachineBlockEntity;
import com.mrgregles.bsp_core.machine.MultiblockControllerBlockEntity;
import com.mrgregles.bsp_core.machine.TotemForgeBlockEntity;
import com.mrgregles.bsp_core.registry.ModBlocks;
import com.mrgregles.bsp_core.registry.ModItems;
import com.mrgregles.bsp_core.relocation.Box;
import com.mrgregles.bsp_core.relocation.landing.BeaconLedger;
import com.mrgregles.bsp_core.relocation.landing.LandingBeaconBlockEntity;
import com.mrgregles.bsp_core.relocation.machine.RelocationCoreBlock;
import com.mrgregles.bsp_core.relocation.machine.RelocationCoreBlockEntity;
import com.mrgregles.bsp_core.relocation.machine.UpgradeBayBlockEntity;
import com.mrgregles.bsp_core.relocation.region.Region;
import com.mrgregles.bsp_core.relocation.region.Shape;
import com.mrgregles.bsp_core.tank.TankPartBlockEntity;
import com.mrgregles.bsp_core.totem.ShatterTotemBlockEntity;
import com.mrgregles.bsp_core.totem.TotemOwner;
import com.mrgregles.bsp_core.totem.TotemUpgrades;
import com.mrgregles.bsp_core.compass.TotemCompassItem;
import com.mrgregles.bsp_core.projector.TotemCableBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Vec3i;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Set;
import java.util.UUID;

import javax.annotation.Nullable;

/**
 * Completion Plan RL-A4: every BSP-Core block, built for real (formed, owned, with jobs running), moved and restored through the
 * exact-copy harness ({@link ExactMoves}): BSP-Core's ledgers are saved data, so the harness compares their rows by position too.
 * Each base sits in x 1-9, y 1-6, z 1-9 of the test and lands 12 east; both places are walled in barrier.
 */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class RelocationExactBspGameTests {
    private static final String EMPTY = "empty";
    private static final String BATCH = "relocation_bsp";
    private static final Vec3i EAST = new Vec3i(12, 0, 0);

    private static ExactMoves.Plan plan(GameTestHelper h) {
        for (int x = 0; x <= 23; x++) {
            for (int z = 0; z <= 23; z++) {
                h.setBlock(new BlockPos(x, 9, z), Blocks.BARRIER);
            }
        }
        Box base = Box.of(h.getLevel().dimension(), h.absolutePos(new BlockPos(1, 1, 1)), h.absolutePos(new BlockPos(9, 6, 9)));
        ExactMoves.Plan p = ExactMoves.plan(h.getLevel(), base, EAST);
        for (int x = 1; x <= 9; x++) {
            for (int z = 1; z <= 9; z++) {
                h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
            }
        }
        return p;
    }

    private static void set(GameTestHelper h, int x, int y, int z, Block b) {
        h.setBlock(new BlockPos(x, y, z), b);
    }

    @SuppressWarnings("unchecked")
    private static <T extends BlockEntity> T be(GameTestHelper h, int x, int y, int z) {
        BlockEntity be = h.getBlockEntity(new BlockPos(x, y, z));
        if (be == null) {
            throw new GameTestAssertException("no block entity at " + x + "," + y + "," + z);
        }
        return (T) be;
    }

    private static Item item(String id) {
        return ForgeRegistries.ITEMS.getValue(new ResourceLocation(BSPCore.MODID, id));
    }

    private static void fluid(BlockEntity be, net.minecraft.world.level.material.Fluid f, int mB) {
        be.getCapability(ForgeCapabilities.FLUID_HANDLER, null).ifPresent(t -> t.fill(new FluidStack(f, mB), IFluidHandler.FluidAction.EXECUTE));
    }

    private static void energy(BlockEntity be) {
        be.getCapability(ForgeCapabilities.ENERGY, null).ifPresent(e -> {
            for (int i = 0; i < 1000 && e.receiveEnergy(Integer.MAX_VALUE, false) > 0; i++) {
            }
        });
    }

    private static <T extends MultiblockControllerBlockEntity> T controller(GameTestHelper h, int x, int y, int z, Block b) {
        h.setBlock(new BlockPos(x, y, z), b.defaultBlockState().setValue(MachineBlock.FACING, Direction.NORTH));
        T c = be(h, x, y, z);
        for (var part : c.parts()) {
            if (part.block() != Blocks.AIR) {
                h.getLevel().setBlockAndUpdate(part.pos(), part.block().defaultBlockState());
            }
        }
        return c;
    }

    /** The usual exact test with {@code stop} null; RL-A7d: else the move stops there and is restored (what a finished move does at its landing is not checked). */
    private static void go(GameTestHelper h, ExactMoves.Plan p, @Nullable ExactMoves.Stop stop, int idle, @Nullable Runnable justBefore, int budget,
                           @Nullable java.util.function.Consumer<ExactMoves.Move> afterMove) {
        go(h, p, stop, idle, justBefore, budget, afterMove, null);
    }

    private static void go(GameTestHelper h, ExactMoves.Plan p, @Nullable ExactMoves.Stop stop, int idle, @Nullable Runnable justBefore, int budget,
                           @Nullable java.util.function.Consumer<ExactMoves.Move> afterMove, @Nullable Runnable afterRestore) {
        if (stop == null) {
            ExactMoves.moveAndRestore(h, p, idle, justBefore, budget, afterMove, afterRestore);
        } else {
            ExactMoves.stopAndRestore(h, p, idle, justBefore, budget, stop, afterRestore);
        }
    }

    /**
     * Takes the totems this test placed out of the ledger at the end (the test world is kept between runs): only rows inside this test's
     * two places, never another test's beside it.
     */
    private static void forgetTotems(GameTestHelper h, Box b) {
        TotemLedger ledger = TotemLedger.get(h.getLevel().getServer());
        Box landing = b.offset(EAST);
        for (var t : com.mrgregles.bsp_core.api.BspTotems.placedNear(h.getLevel(), b.min(), 32)) {
            if (b.contains(t.where().dimension(), t.where().pos()) || landing.contains(t.where().dimension(), t.where().pos())) {
                ledger.recordRemoved(t.where());
            }
        }
    }

    // ---- machines at work: Tetrium Crucible, Combination Forge, Illyrium Crucible (formed), Magnetic Centrifuge (formed), an injector

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void relocation_exact_bsp_machines_at_work(GameTestHelper h) {
        relocation_exact_bsp_machines_at_work(h, null);
    }

    /** RL-A7d: the same base, the move stopped (partway through place) and restored. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public static void relocation_exact_bsp_machines_stopped_partway_through_place(GameTestHelper h) {
        relocation_exact_bsp_machines_at_work(h, ExactMoves.Stop.PARTWAY_THROUGH_PLACE);
    }

    private static void relocation_exact_bsp_machines_at_work(GameTestHelper h, @Nullable ExactMoves.Stop stop) {
        ExactMoves.Plan p = plan(h);
        set(h, 2, 2, 2, ModBlocks.TETRIUM_CRUCIBLE.get());
        MachineBlockEntity crucible = be(h, 2, 2, 2);
        fluid(crucible, Fluids.LAVA, 8000);
        crucible.getItems().insertItem(0, new ItemStack(item("raw_tetrium"), 16), false);
        h.setBlock(new BlockPos(2, 3, 2), ModBlocks.PLASMA_INJECTOR.get().defaultBlockState().setValue(com.mrgregles.bsp_core.plasma.PlasmaInjectorBlock.FACING, Direction.DOWN));
        set(h, 3, 2, 2, ModBlocks.COMBINATION_FORGE.get());
        MachineBlockEntity forge = be(h, 3, 2, 2);
        fluid(forge, Fluids.LAVA, 8000);
        forge.getItems().insertItem(0, new ItemStack(ModItems.TETRIUM_NUGGET.get(), 9), false);
        MachineBlockEntity ill = controller(h, 6, 2, 2, ModBlocks.ILLYRIUM_CRUCIBLE.get());
        fluid(ill, Fluids.LAVA, 8000);
        ill.getItems().setStackInSlot(0, new ItemStack(ModBlocks.ILLYRIUM_ORE.get().asItem(), 32));
        h.setBlock(new BlockPos(3, 2, 6), ModBlocks.MAGNETIC_CENTRIFUGE.get().defaultBlockState().setValue(MachineBlock.FACING, Direction.NORTH));
        com.mrgregles.bsp_core.machine.MagneticCentrifugeBlockEntity cf = be(h, 3, 2, 6);
        cf.getItems().setStackInSlot(0, new ItemStack(ModItems.RESONANCE_CRYSTAL.get(), 4));
        cf.getItems().setStackInSlot(1, new ItemStack(ModItems.MAGNATITE_NUGGET.get(), 32));
        energy(cf);
        for (var part : cf.parts()) {
            h.getLevel().setBlockAndUpdate(part.pos(), part.block().defaultBlockState());
        }
        go(h, p, stop, 90, () -> {
            if (!((MultiblockControllerBlockEntity) ill).isFormed() || !cf.isFormed()) {
                throw new GameTestAssertException("the crucible and the centrifuge did not form");
            }
        }, 0, null);
    }

    // ---- the Coin Factory pressing, the Totem Forge mid-pour, the Illyrium Refinery formed with water and dust

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void relocation_exact_bsp_factory_forge_and_refinery(GameTestHelper h) {
        relocation_exact_bsp_factory_forge_and_refinery(h, null);
    }

    /** RL-A7d: the same base, the move stopped (once the entities went) and restored. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public static void relocation_exact_bsp_factory_forge_and_refinery_stopped_once_the_entities_went(GameTestHelper h) {
        relocation_exact_bsp_factory_forge_and_refinery(h, ExactMoves.Stop.ONCE_THE_ENTITIES_WENT);
    }

    private static void relocation_exact_bsp_factory_forge_and_refinery(GameTestHelper h, @Nullable ExactMoves.Stop stop) {
        ExactMoves.Plan p = plan(h);
        ServerPlayer owner = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        BlockPos c = new BlockPos(2, 2, 2);
        h.setBlock(c, ModBlocks.COIN_FACTORY.get().defaultBlockState().setValue(CoinFactoryBlock.FACING, Direction.NORTH));
        h.setBlock(c.south(), ModBlocks.FACTORY_FRAME.get());
        h.setBlock(c.south(2), ModBlocks.FACTORY_BLANK_HATCH.get());
        h.setBlock(c.above(), ModBlocks.FACTORY_FRAME.get());
        h.setBlock(c.above().south(), ModBlocks.FACTORY_PRESS.get());
        h.setBlock(c.above().south(2), ModBlocks.FACTORY_POWER_PORT.get());
        CoinFactoryBlockEntity factory = be(h, 2, 2, 2);
        factory.setOwner(owner);
        CoinTier tier = CoinTier.values()[0];
        for (int i = 0; i < 1000 && factory.poolStored() < tier.energyPerCoin(); i++) {
            factory.poolReceive(Integer.MAX_VALUE, false);
        }
        factory.getItems().setStackInSlot(CoinFactoryBlockEntity.SLOT_INPUT, new ItemStack(ModItems.BLANKS.get(tier).get(), 4));
        TotemForgeBlockEntity totemForge = controller(h, 5, 2, 2, ModBlocks.TOTEM_FORGE.get());
        MachineBlockEntity refinery = controller(h, 5, 2, 6, ModBlocks.ILLYRIUM_REFINERY.get());
        fluid(refinery, Fluids.WATER, 8000);
        refinery.getItems().setStackInSlot(0, new ItemStack(ModItems.DIRTY_ILLYRIUM_DUST.get(), 16));
        energy(refinery);
        go(h, p, stop, 60, () -> {
            factory.checkStructure();
            factory.advance(System.currentTimeMillis()); // a coin on the press
            if (!totemForge.isFormed()) {
                throw new GameTestAssertException("the Totem Forge did not form");
            }
            var P = com.mrgregles.bsp_core.material.TotemMouldItem.Piece.values();
            for (var piece : java.util.List.of(P[0], P[1], P[1], P[2], P[3], P[3], P[4])) {
                totemForge.placeMould(new ItemStack(ModItems.MOULDS.get(piece).get()));
            }
            totemForge.placeMould(new ItemStack(ModItems.TOTEM_CORE.get()));
            totemForge.fillTanks();
            totemForge.startPour(owner);
        }, 0, null, () -> {
            BlockPos stands = h.absolutePos(new BlockPos(5, 2, 2)); // rolled back and undone (FR-7), it is at the landing
            TotemForgeBlockEntity home = (TotemForgeBlockEntity) h.getLevel().getBlockEntity(stop != null
                    && stop.phase() == com.mrgregles.bsp_core.relocation.BlockMover.Phase.DONE && stop.positions() != 2 ? stands.offset(EAST) : stands);
            home.onBroken(); // the pour's claim is freed: the test world is kept between runs
        });
    }

    // ---- plasma: a totem feeding a line to a base, a formed tank with powered plasma, a mob chamber, the small plasma blocks

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 300)
    public static void relocation_exact_bsp_plasma_line_tank_and_chamber(GameTestHelper h) {
        relocation_exact_bsp_plasma_line_tank_and_chamber(h, null);
    }

    /** RL-A7d: the same base, the move stopped (partway through clear) and restored. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public static void relocation_exact_bsp_plasma_line_tank_and_chamber_stopped_partway_through_clear(GameTestHelper h) {
        relocation_exact_bsp_plasma_line_tank_and_chamber(h, ExactMoves.Stop.PARTWAY_THROUGH_CLEAR);
    }

    private static void relocation_exact_bsp_plasma_line_tank_and_chamber(GameTestHelper h, @Nullable ExactMoves.Stop stop) {
        ExactMoves.Plan p = plan(h);
        set(h, 2, 2, 2, ModBlocks.PLASMA_EXTRACTOR.get());
        set(h, 2, 3, 2, ModBlocks.SHATTER_TOTEM.get());
        ShatterTotemBlockEntity totem = be(h, 2, 3, 2);
        totem.setOwner(new TotemOwner(UUID.nameUUIDFromBytes("gametest-a4".getBytes()), "Tester"));
        totem.setUpgradeLevel(TotemUpgrades.Buff.OUTPUT, 2);
        set(h, 3, 2, 2, ModBlocks.PLASMA_INTERFACE.get());
        for (int x = 4; x <= 6; x++) {
            set(h, x, 2, 2, ModBlocks.TOTEM_CABLES.get(TotemCableBlock.Kind.ILLYRIUM).get());
        }
        set(h, 7, 2, 2, ModBlocks.PROJECTOR_BASE.get());
        // a 3 x 3 x 3 tank, port on top, filled with plasma carrying powers
        BlockPos o = new BlockPos(2, 2, 5);
        for (int x = 0; x < 3; x++) {
            for (int y = 0; y < 3; y++) {
                for (int z = 0; z < 3; z++) {
                    int edges = (x == 0 || x == 2 ? 1 : 0) + (y == 0 || y == 2 ? 1 : 0) + (z == 0 || z == 2 ? 1 : 0);
                    if (edges == 0) {
                        continue;
                    }
                    BlockPos q = o.offset(x, y, z);
                    h.setBlock(q, x == 1 && y == 2 && z == 1 ? ModBlocks.TANK_PORT.get() : edges >= 2 ? ModBlocks.TANK_CASING.get() : ModBlocks.TANK_GLASS.get());
                }
            }
        }
        // a second tank with a spawn grate on its front: a mob chamber
        BlockPos o2 = new BlockPos(6, 2, 5);
        for (int x = 0; x < 3; x++) {
            for (int y = 0; y < 3; y++) {
                for (int z = 0; z < 3; z++) {
                    int edges = (x == 0 || x == 2 ? 1 : 0) + (y == 0 || y == 2 ? 1 : 0) + (z == 0 || z == 2 ? 1 : 0);
                    if (edges == 0) {
                        continue;
                    }
                    BlockPos q = o2.offset(x, y, z);
                    h.setBlock(q, x == 1 && y == 1 && z == 0 ? ModBlocks.SPAWN_GRATE.get() : edges >= 2 ? ModBlocks.TANK_CASING.get() : ModBlocks.TANK_GLASS.get());
                }
            }
        }
        set(h, 5, 2, 8, ModBlocks.BATTERY_CHARGER.get());
        set(h, 2, 5, 8, ModBlocks.PLASMA_REPEATER.get());
        set(h, 3, 5, 8, ModBlocks.PLASMA_VALVE.get());
        if (!ModBlocks.PLASMA_BATTERIES.isEmpty()) {
            set(h, 4, 5, 8, ModBlocks.PLASMA_BATTERIES.get(0).get());
        }
        go(h, p, stop, 40, () -> {
            TankPartBlockEntity m = ((TankPartBlockEntity) be(h, 2, 2, 5)).masterEntity();
            if (m == null) {
                throw new GameTestAssertException("the tank did not form");
            }
            m.add(6_000, new int[]{0, 2, 1});
            TankPartBlockEntity c2 = ((TankPartBlockEntity) be(h, 6, 2, 5)).masterEntity();
            if (c2 == null) {
                throw new GameTestAssertException("the chamber did not form");
            }
            c2.addMob(TotemUpgrades.Buff.values()[0], 1, 2_000);
        }, 0, null, () -> forgetTotems(h, p.from));
    }

    // ---- a totem with its upgrades, coating and harvest spot, a projector holding its chunks, the ledger blocks, storage, items

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 300)
    public static void relocation_exact_bsp_totem_projector_ledgers_and_storage(GameTestHelper h) {
        relocation_exact_bsp_totem_projector_ledgers_and_storage(h, null);
    }

    /** RL-A7d: the same base, the move stopped (once placed) and restored. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public static void relocation_exact_bsp_totem_projector_ledgers_and_storage_stopped_once_placed(GameTestHelper h) {
        relocation_exact_bsp_totem_projector_ledgers_and_storage(h, ExactMoves.Stop.ONCE_PLACED);
    }

    /** RL-A7d: the same base, the move stopped (once cleared) and restored. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public static void relocation_exact_bsp_totem_projector_ledgers_and_storage_stopped_once_cleared(GameTestHelper h) {
        relocation_exact_bsp_totem_projector_ledgers_and_storage(h, ExactMoves.Stop.ONCE_CLEARED);
    }

    private static void relocation_exact_bsp_totem_projector_ledgers_and_storage(GameTestHelper h, @Nullable ExactMoves.Stop stop) {
        ExactMoves.Plan p = plan(h);
        ServerLevel level = h.getLevel();
        ServerPlayer owner = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        set(h, 3, 2, 3, ModBlocks.SHATTER_TOTEM.get());
        ShatterTotemBlockEntity totem = be(h, 3, 2, 3);
        totem.setOwner(new TotemOwner(owner.getUUID(), owner.getGameProfile().getName()));
        totem.setTier(2);
        totem.setUpgradeLevel(TotemUpgrades.Buff.HARVEST, 1);
        BspGameTests.harvestOffWhenOver(h);
        totem.setUpgradeLevel(TotemUpgrades.Buff.ANCHOR, 2);
        BlockPos ore = new BlockPos(5, 2, 5);
        h.setBlock(ore, ModBlocks.TETRIUM_ORE.get());
        totem.harvestRecord(h.absolutePos(ore), ModBlocks.TETRIUM_ORE.get().defaultBlockState());
        for (BlockPos q : new BlockPos[]{new BlockPos(2, 2, 3), new BlockPos(4, 2, 3), new BlockPos(3, 2, 2), new BlockPos(3, 2, 4)}) {
            h.setBlock(q, ModBlocks.RADIATION_SHIELDING_PANEL.get().defaultBlockState().setValue(com.mrgregles.bsp_core.shield.TotemCoating.COATED, true));
        }
        ChunkLoading.totemChanged(totem);
        set(h, 3, 2, 7, ModBlocks.TOTEM_PROJECTOR.get());
        ChunkLoading.projector(level, h.absolutePos(new BlockPos(3, 2, 7)), GlobalPos.of(level.dimension(), h.absolutePos(new BlockPos(3, 2, 3))));
        set(h, 6, 2, 2, ModBlocks.DECOY_TOTEM.get());
        ((com.mrgregles.bsp_core.decoy.DecoyTotemBlockEntity) be(h, 6, 2, 2)).setOwner(owner);
        set(h, 7, 2, 2, ModBlocks.COMPASS_TUNER.get());
        ((com.mrgregles.bsp_core.compass.CompassTunerBlockEntity) be(h, 7, 2, 2)).setOwner(owner);
        set(h, 8, 2, 2, ModBlocks.COIN_VAULT.get());
        var vault = (com.mrgregles.bsp_core.vault.CoinVaultBlockEntity) be(h, 8, 2, 2);
        vault.setOwner(owner);
        vault.onLoad();
        set(h, 8, 2, 4, ModBlocks.REMOTE_TRANSMITTER.get());
        ((com.mrgregles.bsp_core.tracking.RemoteTransmitterBlockEntity) be(h, 8, 2, 4)).setOwner(owner.getUUID(), "Tester");
        com.mrgregles.bsp_core.tracking.TransmitterLedger.get(level.getServer()).add(level, h.absolutePos(new BlockPos(8, 2, 4)), owner.getUUID());
        // a Lead-Lined Chest holding a Link Card and a Totem Compass that point into the base; shielding windows and a door
        set(h, 6, 2, 6, ModBlocks.LEAD_LINED_CHEST.get());
        ItemStack card = new ItemStack(ModItems.LINK_CARD.get());
        LinkCardItem.write(card, GlobalPos.of(level.dimension(), h.absolutePos(new BlockPos(8, 2, 4))));
        ItemStack compass = new ItemStack(ModItems.TOTEM_COMPASS.get());
        compass.getOrCreateTag().put(TotemCompassItem.TARGET, NbtUtils.writeBlockPos(h.absolutePos(new BlockPos(3, 2, 3))));
        compass.getOrCreateTag().putString(TotemCompassItem.TARGET_DIM, level.dimension().location().toString());
        be(h, 6, 2, 6).getCapability(ForgeCapabilities.ITEM_HANDLER, null).ifPresent(i -> {
            i.insertItem(0, card, false);
            i.insertItem(1, compass, false);
            i.insertItem(2, new ItemStack(Items.DIAMOND, 12), false);
        });
        set(h, 7, 2, 6, ModBlocks.RADIATION_SHIELDING_WINDOW.get());
        set(h, 8, 2, 6, ModBlocks.RADIATION_SHIELDING_DOOR.get());
        // a Link Card in a vanilla chest too
        set(h, 6, 2, 8, Blocks.CHEST);
        ItemStack card2 = new ItemStack(ModItems.LINK_CARD.get());
        LinkCardItem.write(card2, GlobalPos.of(level.dimension(), h.absolutePos(new BlockPos(6, 2, 2))));
        ((net.minecraft.world.Container) be(h, 6, 2, 8)).setItem(0, card2);
        // a Landing Beacon
        set(h, 8, 2, 8, ModBlocks.LANDING_BEACON.get());
        ((LandingBeaconBlockEntity) be(h, 8, 2, 8)).set("Exact", owner.getUUID());
        BeaconLedger.get(level.getServer()).put(level.dimension(), h.absolutePos(new BlockPos(8, 2, 8)), "Exact", owner.getUUID());
        go(h, p, stop, 5, null, 0, null, () -> {
            ChunkLoading.projectorRemoved(level, h.absolutePos(new BlockPos(3, 2, 7)));
            BeaconLedger.get(level.getServer()).remove(level.dimension(), h.absolutePos(new BlockPos(8, 2, 8)));
            forgetTotems(h, p.from);
        });
    }

    // ---- an Accelerator ring fed by a totem, linked to a Decelerator in the base

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void relocation_exact_bsp_accelerator_and_decelerator(GameTestHelper h) {
        relocation_exact_bsp_accelerator_and_decelerator(h, null);
    }

    /** RL-A7d: the same base, the move stopped (an error partway through place) and restored. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public static void relocation_exact_bsp_accelerator_and_decelerator_stopped_by_an_error(GameTestHelper h) {
        relocation_exact_bsp_accelerator_and_decelerator(h, ExactMoves.Stop.AN_ERROR_PARTWAY_THROUGH_PLACE);
    }

    private static void relocation_exact_bsp_accelerator_and_decelerator(GameTestHelper h, @Nullable ExactMoves.Stop stop) {
        ExactMoves.Plan p = plan(h);
        ServerLevel level = h.getLevel();
        set(h, 2, 2, 3, ModBlocks.PLASMA_EXTRACTOR.get());
        set(h, 2, 3, 3, ModBlocks.SHATTER_TOTEM.get());
        ShatterTotemBlockEntity totem = be(h, 2, 3, 3);
        totem.setOwner(new TotemOwner(UUID.nameUUIDFromBytes("gametest-a4-link".getBytes()), "Tester"));
        totem.setUpgradeLevel(TotemUpgrades.Buff.OUTPUT, 3);
        set(h, 3, 2, 3, ModBlocks.PLASMA_INTERFACE.get());
        set(h, 4, 2, 3, ModBlocks.TOTEM_CABLES.get(TotemCableBlock.Kind.ILLYRIUM).get());
        BlockPos intake = new BlockPos(5, 2, 3);
        h.setBlock(intake, ModBlocks.ACCELERATOR_INTAKE.get().defaultBlockState().setValue(com.mrgregles.bsp_core.link.AcceleratorIntakeBlock.FACING, Direction.EAST));
        for (int[] c : new int[][]{{-1, 0}, {1, 0}, {-1, 1}, {1, 1}, {-1, 2}, {0, 2}, {1, 2}}) {
            h.setBlock(intake.relative(Direction.SOUTH, c[0]).above(c[1]), ModBlocks.ACCELERATOR_FRAME.get());
        }
        var acc = (com.mrgregles.bsp_core.link.AcceleratorBlockEntity) be(h, 5, 2, 3);
        acc.energy().fill(com.mrgregles.bsp_core.link.LinkEnergy.capacity());
        BlockPos core = new BlockPos(7, 2, 6);
        h.setBlock(core, ModBlocks.DECELERATOR_CORE.get().defaultBlockState().setValue(com.mrgregles.bsp_core.link.DeceleratorCoreBlock.FACING, Direction.NORTH));
        h.setBlock(core.south(), ModBlocks.DECELERATOR_PORT.get());
        var dec = (com.mrgregles.bsp_core.link.DeceleratorBlockEntity) be(h, 7, 2, 6);
        dec.energy().fill(com.mrgregles.bsp_core.link.LinkEnergy.capacity());
        go(h, p, stop, 80, () -> {
            if (!acc.isFormed()) {
                throw new GameTestAssertException("the accelerator ring did not form");
            }
            ItemStack card = new ItemStack(ModItems.LINK_CARD.get());
            LinkCardItem.write(card, acc.here());
            var r = dec.plug(card);
            if (r != com.mrgregles.bsp_core.link.Links.Plug.LINKED) {
                throw new GameTestAssertException("not linked: " + r);
            }
        }, 0, null, () -> forgetTotems(h, p.from));
    }

    // ---- a Base Teleporter with all its parts, a region, a chip in a bay, charged, its target a beacon inside the base

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 300)
    public static void relocation_exact_bsp_base_teleporter_parts(GameTestHelper h) {
        relocation_exact_bsp_base_teleporter_parts(h, null);
    }

    /** RL-A7d: the same base, the move stopped (once captured) and restored. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public static void relocation_exact_bsp_base_teleporter_parts_stopped_once_captured(GameTestHelper h) {
        relocation_exact_bsp_base_teleporter_parts(h, ExactMoves.Stop.ONCE_CAPTURED);
    }

    private static void relocation_exact_bsp_base_teleporter_parts(GameTestHelper h, @Nullable ExactMoves.Stop stop) {
        ExactMoves.Plan p = plan(h);
        ServerLevel level = h.getLevel();
        UUID owner = UUID.nameUUIDFromBytes("gametest-a4-core".getBytes());
        var state = ModBlocks.RELOCATION_CORE.get().defaultBlockState().setValue(RelocationCoreBlock.FACING, Direction.NORTH);
        h.setBlock(new BlockPos(4, 2, 4), state.setValue(RelocationCoreBlock.HALF, DoubleBlockHalf.LOWER));
        h.setBlock(new BlockPos(4, 3, 4), state.setValue(RelocationCoreBlock.HALF, DoubleBlockHalf.UPPER));
        RelocationCoreBlockEntity coreBe = be(h, 4, 2, 4);
        coreBe.setOwner(owner);
        coreBe.setRegion(new Region(Shape.BOX, 3, 3, 3, 0, 1, 0));
        set(h, 4, 2, 3, ModBlocks.RELOCATION_ENERGY_CELL.get());
        set(h, 4, 2, 5, ModBlocks.RELOCATION_PLASMA_RESERVOIR.get());
        set(h, 3, 2, 4, ModBlocks.STABILITY_ANCHOR.get());
        set(h, 5, 2, 4, ModBlocks.RELOCATION_TRIGGER.get());
        set(h, 5, 3, 4, ModBlocks.WARP_COIL.get());
        set(h, 4, 5, 4, ModBlocks.RELOCATION_FRAME.get());
        for (int[] q : new int[][]{{3, 3}, {5, 3}, {3, 5}, {5, 5}}) {
            set(h, q[0], 2, q[1], ModBlocks.TELEPORT_PYLON.get());
        }
        set(h, 4, 2, 2, ModBlocks.RELOCATION_CONDUIT.get());
        set(h, 4, 2, 1 + 1, ModBlocks.RELOCATION_CONDUIT.get());
        set(h, 3, 2, 6, ModBlocks.UPGRADE_BAY.get());
        set(h, 4, 2, 6, ModBlocks.RELOCATION_CONDUIT.get());
        ((UpgradeBayBlockEntity) be(h, 3, 2, 6)).insert(new ItemStack(ModItems.UPGRADE_CHIPS.get(0).get()));
        set(h, 7, 2, 7, ModBlocks.LANDING_BEACON.get());
        ((LandingBeaconBlockEntity) be(h, 7, 2, 7)).set("Inside", owner);
        BeaconLedger.get(level.getServer()).put(level.dimension(), h.absolutePos(new BlockPos(7, 2, 7)), "Inside", owner);
        coreBe.target = GlobalPos.of(level.dimension(), h.absolutePos(new BlockPos(7, 2, 7)));
        var port = ModBlocks.RELOCATION_INPUT_PORT.get().defaultBlockState();
        h.setBlock(new BlockPos(4, 3, 3), port.setValue(com.mrgregles.bsp_core.relocation.machine.InputPortBlock.TYPE, com.mrgregles.bsp_core.relocation.machine.InputPortBlock.Type.ENERGY));
        h.setBlock(new BlockPos(3, 3, 4), port.setValue(com.mrgregles.bsp_core.relocation.machine.InputPortBlock.TYPE, com.mrgregles.bsp_core.relocation.machine.InputPortBlock.Type.PLASMA));
        ((com.mrgregles.bsp_core.relocation.machine.InputPortBlockEntity) be(h, 4, 3, 3)).setPlacer(owner);
        ((net.minecraftforge.energy.IEnergyStorage) be(h, 4, 2, 3)).receiveEnergy(1_000_000, false);
        ((com.mrgregles.bsp_core.relocation.machine.PlasmaReservoirBlockEntity) be(h, 4, 2, 5)).fill(10_000);
        go(h, p, stop, 20, null, 0, null, () -> BeaconLedger.get(level.getServer()).remove(level.dimension(), h.absolutePos(new BlockPos(7, 2, 7))));
    }

    // ---- RL-A7d: a held base's spots keep their ledger rows while the base is lifted out

    /**
     * RL-A7d: while a move holds a base (here one that stopped as soon as its backup was written, its block entities lifted out and their
     * spots air), the clean-ups that drop a Remote Transmitter or Compass Tuner whose spot no longer holds one leave its spots alone;
     * the restore puts both back with their rows. (They ran when a player placed a transmitter or tuner, or operated one from afar, and
     * dropped the rows of a base being moved: the move then had none to carry.)
     */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public static void relocation_a_held_base_keeps_its_transmitter_and_tuner_rows(GameTestHelper h) {
        ExactMoves.Plan p = plan(h);
        ServerLevel level = h.getLevel();
        var server = level.getServer();
        ServerPlayer owner = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        set(h, 4, 2, 4, ModBlocks.REMOTE_TRANSMITTER.get());
        ((com.mrgregles.bsp_core.tracking.RemoteTransmitterBlockEntity) be(h, 4, 2, 4)).setOwner(owner.getUUID(), "Tester");
        GlobalPos tx = GlobalPos.of(level.dimension(), h.absolutePos(new BlockPos(4, 2, 4)));
        com.mrgregles.bsp_core.tracking.TransmitterLedger.get(server).add(level, tx.pos(), owner.getUUID());
        set(h, 6, 2, 4, ModBlocks.COMPASS_TUNER.get());
        ((com.mrgregles.bsp_core.compass.CompassTunerBlockEntity) be(h, 6, 2, 4)).setOwner(owner);
        GlobalPos tuner = GlobalPos.of(level.dimension(), h.absolutePos(new BlockPos(6, 2, 4)));
        ExactMoves.Move[] m = new ExactMoves.Move[1];
        ExactMoves.Restore[] r = new ExactMoves.Restore[1];
        h.startSequence()
                .thenWaitUntil(() -> {
                    if (!p.ready()) {
                        throw new GameTestAssertException("loading both places");
                    }
                })
                .thenExecute(p::settleLanding)
                .thenIdle(5)
                .thenExecute(() -> m[0] = p.moveStopped(ExactMoves.STOPPED_BUDGET, ExactMoves.Stop.ONCE_CAPTURED.phase(), 0, false))
                .thenWaitUntil(() -> {
                    if (m[0] == null) {
                        throw new GameTestAssertException("the move never started");
                    }
                    m[0].assertStopped();
                })
                .thenExecute(() -> {
                    if (!level.getBlockState(tx.pos()).isAir() || !level.getBlockState(tuner.pos()).isAir()) {
                        throw new GameTestAssertException("the transmitter and the tuner were not lifted out: " + level.getBlockState(tx.pos()));
                    }
                    // what placing a transmitter or a tuner, or operating one from afar, runs
                    var mine = com.mrgregles.bsp_core.tracking.TransmitterLedger.get(server).of(server, owner.getUUID());
                    if (!mine.contains(tx)) {
                        throw new GameTestAssertException("the held transmitter's row was dropped: " + mine);
                    }
                    int tuners = com.mrgregles.bsp_core.compass.TunerLedger.get(server).count(server, owner.getUUID());
                    if (tuners != 1 || !com.mrgregles.bsp_core.compass.TunerLedger.get(server).has(tuner)) {
                        throw new GameTestAssertException("the held tuner's row was dropped: " + tuners);
                    }
                    r[0] = m[0].restartAndRestore();
                })
                .thenWaitUntil(() -> {
                    if (r[0] == null) {
                        throw new GameTestAssertException("the restore never started");
                    }
                    r[0].assertBack();
                })
                .thenExecute(() -> {
                    com.mrgregles.bsp_core.tracking.TransmitterLedger.get(server).remove(level, tx.pos());
                    com.mrgregles.bsp_core.compass.TunerLedger.get(server).remove(tuner);
                    m[0].forget();
                })
                .thenSucceed();
    }

    // ---- the ledgers' own moves: two owners' only Coin Factories at once (gap G19), a Landing Beacon's row (G7)

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 60)
    public static void relocation_ledgers_follow_two_owners_and_a_beacon(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        var server = level.getServer();
        Box box = Box.of(level.dimension(), h.absolutePos(new BlockPos(1, 1, 1)), h.absolutePos(new BlockPos(9, 6, 9)));
        var shift = new com.mrgregles.bsp_core.relocation.Shift(box, new BlockPos(EAST), null, true, false);
        UUID a = UUID.randomUUID(), b = UUID.randomUUID();
        GlobalPos fa = GlobalPos.of(level.dimension(), h.absolutePos(new BlockPos(2, 2, 2)));
        GlobalPos fb = GlobalPos.of(level.dimension(), h.absolutePos(new BlockPos(4, 2, 2)));
        GlobalPos beacon = GlobalPos.of(level.dimension(), h.absolutePos(new BlockPos(6, 2, 2)));
        var factories = com.mrgregles.bsp_core.data.FactoryLedger.get(server);
        var beacons = BeaconLedger.get(server);
        factories.add(a, fa, 1000L);
        factories.add(b, fb, 2000L);
        beacons.put(beacon.dimension(), beacon.pos(), "Row", a);
        java.util.List<String> wrong = new java.util.ArrayList<>(); // both checks report, so one failing never hides the other
        try {
            try {
                int n = factories.relocate(shift); // each owner's only slice moves: the owner is dropped and added again
                if (n != 2 || factories.placedAt(shift.apply(fa)) != 1000L || factories.placedAt(shift.apply(fb)) != 2000L
                        || factories.all().getOrDefault(a, Set.of()).contains(fa)) {
                    wrong.add("the factories did not follow: " + n + " " + factories.all());
                }
            } catch (RuntimeException e) {
                wrong.add("the factory ledger threw " + e);
            }
            beacons.relocate(shift);
            if (beacons.at(beacon) != null || beacons.at(shift.apply(beacon)) == null || !"Row".equals(beacons.at(shift.apply(beacon)).name())) {
                wrong.add("the beacon's row did not follow");
            }
            if (!wrong.isEmpty()) {
                throw new GameTestAssertException(String.join("; ", wrong));
            }
        } finally {
            factories.remove(fa);
            factories.remove(fb);
            factories.remove(shift.apply(fa));
            factories.remove(shift.apply(fb));
            beacons.remove(beacon.dimension(), beacon.pos());
            beacons.remove(beacon.dimension(), shift.apply(beacon).pos());
        }
        h.succeed();
    }

    // ---- FR-7: the same bases, raided at the landing, rolled back from the backup alone, and that undone

    @GameTest(template = EMPTY, batch = BATCH + "_rollback", timeoutTicks = 1200)
    public static void relocation_exact_bsp_machines_at_work_rolled_back(GameTestHelper h) {
        relocation_exact_bsp_machines_at_work(h, ExactMoves.Stop.ROLLED_BACK);
    }

    @GameTest(template = EMPTY, batch = BATCH + "_rollback", timeoutTicks = 1200)
    public static void relocation_exact_bsp_machines_at_work_rolled_back_at_home(GameTestHelper h) {
        relocation_exact_bsp_machines_at_work(h, ExactMoves.Stop.ROLLED_BACK_AT_HOME);
    }

    @GameTest(template = EMPTY, batch = BATCH + "_rollback", timeoutTicks = 1200)
    public static void relocation_exact_bsp_machines_at_work_rolled_back_the_other_half(GameTestHelper h) {
        relocation_exact_bsp_machines_at_work(h, ExactMoves.Stop.ROLLED_BACK_THE_OTHER_HALF);
    }

    @GameTest(template = EMPTY, batch = BATCH + "_rollback", timeoutTicks = 1200)
    public static void relocation_exact_bsp_factory_forge_and_refinery_rolled_back(GameTestHelper h) {
        relocation_exact_bsp_factory_forge_and_refinery(h, ExactMoves.Stop.ROLLED_BACK);
    }

    @GameTest(template = EMPTY, batch = BATCH + "_rollback", timeoutTicks = 1200)
    public static void relocation_exact_bsp_factory_forge_and_refinery_rolled_back_at_home(GameTestHelper h) {
        relocation_exact_bsp_factory_forge_and_refinery(h, ExactMoves.Stop.ROLLED_BACK_AT_HOME);
    }

    @GameTest(template = EMPTY, batch = BATCH + "_rollback", timeoutTicks = 1200)
    public static void relocation_exact_bsp_factory_forge_and_refinery_rolled_back_the_other_half(GameTestHelper h) {
        relocation_exact_bsp_factory_forge_and_refinery(h, ExactMoves.Stop.ROLLED_BACK_THE_OTHER_HALF);
    }

    @GameTest(template = EMPTY, batch = BATCH + "_rollback", timeoutTicks = 1200)
    public static void relocation_exact_bsp_plasma_line_tank_and_chamber_rolled_back(GameTestHelper h) {
        relocation_exact_bsp_plasma_line_tank_and_chamber(h, ExactMoves.Stop.ROLLED_BACK);
    }

    @GameTest(template = EMPTY, batch = BATCH + "_rollback", timeoutTicks = 1200)
    public static void relocation_exact_bsp_plasma_line_tank_and_chamber_rolled_back_at_home(GameTestHelper h) {
        relocation_exact_bsp_plasma_line_tank_and_chamber(h, ExactMoves.Stop.ROLLED_BACK_AT_HOME);
    }

    @GameTest(template = EMPTY, batch = BATCH + "_rollback", timeoutTicks = 1200)
    public static void relocation_exact_bsp_plasma_line_tank_and_chamber_rolled_back_the_other_half(GameTestHelper h) {
        relocation_exact_bsp_plasma_line_tank_and_chamber(h, ExactMoves.Stop.ROLLED_BACK_THE_OTHER_HALF);
    }

    @GameTest(template = EMPTY, batch = BATCH + "_rollback", timeoutTicks = 1200)
    public static void relocation_exact_bsp_totem_projector_ledgers_and_storage_rolled_back(GameTestHelper h) {
        relocation_exact_bsp_totem_projector_ledgers_and_storage(h, ExactMoves.Stop.ROLLED_BACK);
    }

    @GameTest(template = EMPTY, batch = BATCH + "_rollback", timeoutTicks = 1200)
    public static void relocation_exact_bsp_totem_projector_ledgers_and_storage_rolled_back_at_home(GameTestHelper h) {
        relocation_exact_bsp_totem_projector_ledgers_and_storage(h, ExactMoves.Stop.ROLLED_BACK_AT_HOME);
    }

    @GameTest(template = EMPTY, batch = BATCH + "_rollback", timeoutTicks = 1200)
    public static void relocation_exact_bsp_totem_projector_ledgers_and_storage_rolled_back_the_other_half(GameTestHelper h) {
        relocation_exact_bsp_totem_projector_ledgers_and_storage(h, ExactMoves.Stop.ROLLED_BACK_THE_OTHER_HALF);
    }

    @GameTest(template = EMPTY, batch = BATCH + "_rollback", timeoutTicks = 1200)
    public static void relocation_exact_bsp_accelerator_and_decelerator_rolled_back(GameTestHelper h) {
        relocation_exact_bsp_accelerator_and_decelerator(h, ExactMoves.Stop.ROLLED_BACK);
    }

    @GameTest(template = EMPTY, batch = BATCH + "_rollback", timeoutTicks = 1200)
    public static void relocation_exact_bsp_accelerator_and_decelerator_rolled_back_at_home(GameTestHelper h) {
        relocation_exact_bsp_accelerator_and_decelerator(h, ExactMoves.Stop.ROLLED_BACK_AT_HOME);
    }

    @GameTest(template = EMPTY, batch = BATCH + "_rollback", timeoutTicks = 1200)
    public static void relocation_exact_bsp_accelerator_and_decelerator_rolled_back_the_other_half(GameTestHelper h) {
        relocation_exact_bsp_accelerator_and_decelerator(h, ExactMoves.Stop.ROLLED_BACK_THE_OTHER_HALF);
    }

    @GameTest(template = EMPTY, batch = BATCH + "_rollback", timeoutTicks = 1200)
    public static void relocation_exact_bsp_base_teleporter_parts_rolled_back(GameTestHelper h) {
        relocation_exact_bsp_base_teleporter_parts(h, ExactMoves.Stop.ROLLED_BACK);
    }

    @GameTest(template = EMPTY, batch = BATCH + "_rollback", timeoutTicks = 1200)
    public static void relocation_exact_bsp_base_teleporter_parts_rolled_back_at_home(GameTestHelper h) {
        relocation_exact_bsp_base_teleporter_parts(h, ExactMoves.Stop.ROLLED_BACK_AT_HOME);
    }

    @GameTest(template = EMPTY, batch = BATCH + "_rollback", timeoutTicks = 1200)
    public static void relocation_exact_bsp_base_teleporter_parts_rolled_back_the_other_half(GameTestHelper h) {
        relocation_exact_bsp_base_teleporter_parts(h, ExactMoves.Stop.ROLLED_BACK_THE_OTHER_HALF);
    }
}
