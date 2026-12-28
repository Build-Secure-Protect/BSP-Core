package com.mrgregles.bsp_core.registry;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.coin.CoinFactoryBlock;
import com.mrgregles.bsp_core.machine.CombinationForgeBlockEntity;
import com.mrgregles.bsp_core.machine.IllyriumCrucibleBlockEntity;
import com.mrgregles.bsp_core.machine.IllyriumRefineryBlockEntity;
import com.mrgregles.bsp_core.machine.MachineBlock;
import com.mrgregles.bsp_core.machine.TetriumCrucibleBlockEntity;
import com.mrgregles.bsp_core.totem.ShatterTotemBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DropExperienceBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModBlocks {
    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, BSPCore.MODID);

    public static final RegistryObject<ShatterTotemBlock> SHATTER_TOTEM =
            BLOCKS.register("shatter_totem", ShatterTotemBlock::new);

    public static final RegistryObject<CoinFactoryBlock> COIN_FACTORY =
            BLOCKS.register("shatter_coin_factory", CoinFactoryBlock::new);

    // --- factory slice parts: used by the Shatter Coin Factory only
    public static final RegistryObject<Block> FACTORY_FRAME = BLOCKS.register("factory_frame", () -> new com.mrgregles.bsp_core.machine.StructurePartBlock(BlockBehaviour.Properties.of()
            .mapColor(MapColor.METAL).requiresCorrectToolForDrops().strength(3.5F, 6.0F).sound(SoundType.METAL).noOcclusion()));
    public static final RegistryObject<Block> FACTORY_PRESS = BLOCKS.register("factory_press", () -> new com.mrgregles.bsp_core.machine.StructurePartBlock(BlockBehaviour.Properties.of()
            .mapColor(MapColor.METAL).requiresCorrectToolForDrops().strength(3.5F, 6.0F).sound(SoundType.METAL).noOcclusion()));
    public static final RegistryObject<Block> FACTORY_BLANK_HATCH = BLOCKS.register("factory_blank_hatch", com.mrgregles.bsp_core.coin.FactoryPortBlock::new);
    public static final RegistryObject<Block> FACTORY_POWER_PORT = BLOCKS.register("factory_power_port", com.mrgregles.bsp_core.coin.FactoryPortBlock::new);
    public static final RegistryObject<Block> FACTORY_MOTIVATOR = BLOCKS.register("factory_motivator", com.mrgregles.bsp_core.coin.MotivatorBlock::new);

    public static final RegistryObject<Block> ADMIN_RACK = BLOCKS.register("admin_rack", com.mrgregles.bsp_core.admin.AdminRackBlock::new);

    public static final RegistryObject<Block> ANTI_TOTEM = BLOCKS.register("anti_totem", com.mrgregles.bsp_core.zone.AntiTotemBlock::new);

    public static final RegistryObject<Block> DECOY_TOTEM = BLOCKS.register("decoy_totem", com.mrgregles.bsp_core.decoy.DecoyTotemBlock::new);
    public static final RegistryObject<Block> DEMO_TOTEM = BLOCKS.register("demo_totem", com.mrgregles.bsp_core.demo.DemoTotemBlock::new);
    public static final RegistryObject<Block> DECOY_POWER_BASE = BLOCKS.register("decoy_power_base", com.mrgregles.bsp_core.decoy.DecoyPowerBaseBlock::new);
    public static final RegistryObject<Block> COMPASS_TUNER = BLOCKS.register("compass_tuner", com.mrgregles.bsp_core.compass.CompassTunerBlock::new);
    /** Machine tracking: lets its owner's team operate tagged machines from the Holo Grid within its range. */
    public static final RegistryObject<Block> REMOTE_TRANSMITTER = BLOCKS.register("remote_transmitter", com.mrgregles.bsp_core.tracking.RemoteTransmitterBlock::new);

    /** X-ray's stand-in for a hidden block in a client's world: no item, never placed by a server. */
    public static final RegistryObject<Block> GHOST_BLOCK = BLOCKS.register("ghost_block", com.mrgregles.bsp_core.xray.GhostBlock::new);
    public static final RegistryObject<Block> PLASMA_EXTRACTOR = BLOCKS.register("plasma_extractor", com.mrgregles.bsp_core.plasma.PlasmaExtractorBlock::new);
    public static final RegistryObject<Block> PLASMA_INTERFACE = BLOCKS.register("plasma_interface", com.mrgregles.bsp_core.plasma.PlasmaInterfaceBlock::new);
    public static final RegistryObject<Block> PLASMA_REPEATER = BLOCKS.register("plasma_repeater", com.mrgregles.bsp_core.plasma.PlasmaRepeaterBlock::new);
    public static final RegistryObject<Block> PLASMA_VALVE = BLOCKS.register("plasma_valve", com.mrgregles.bsp_core.plasma.PlasmaValveBlock::new);
    public static final RegistryObject<Block> TANK_CASING = BLOCKS.register("tank_casing", () -> new com.mrgregles.bsp_core.tank.TankBlock(com.mrgregles.bsp_core.tank.TankBlock.Part.CASING));
    public static final RegistryObject<Block> TANK_GLASS = BLOCKS.register("tank_glass", () -> new com.mrgregles.bsp_core.tank.TankBlock(com.mrgregles.bsp_core.tank.TankBlock.Part.GLASS));
    public static final RegistryObject<Block> TANK_PORT = BLOCKS.register("tank_port", () -> new com.mrgregles.bsp_core.tank.TankBlock(com.mrgregles.bsp_core.tank.TankBlock.Part.PORT));
    /** Against a Tank Port, sends one of the tank's pools into cables. */
    public static final RegistryObject<Block> TANK_EXTRACTOR = BLOCKS.register("tank_extractor", com.mrgregles.bsp_core.tank.TankExtractorBlock::new);
    /** A tank face block: a tank with one is a Mob Chamber. */
    public static final RegistryObject<Block> SPAWN_GRATE = BLOCKS.register("spawn_grate", () -> new com.mrgregles.bsp_core.tank.TankBlock(com.mrgregles.bsp_core.tank.TankBlock.Part.GRATE));
    /** A plain see-through block of Tetrium-strengthened glass: the ingredient for Tank Glass. */
    public static final RegistryObject<Block> TETRIUM_GLASS = BLOCKS.register("tetrium_glass", () -> new net.minecraft.world.level.block.GlassBlock(BlockBehaviour.Properties.of()
            .strength(1.0F, 6.0F).sound(SoundType.GLASS).noOcclusion().isViewBlocking((st, l, pos) -> false).isSuffocating((st, l, pos) -> false)));
    public static final RegistryObject<Block> BATTERY_CHARGER = BLOCKS.register("battery_charger", com.mrgregles.bsp_core.plasma.BatteryChargerBlock::new);
    public static final RegistryObject<Block> PLASMA_INJECTOR = BLOCKS.register("plasma_injector", com.mrgregles.bsp_core.plasma.PlasmaInjectorBlock::new);
    public static final RegistryObject<Block> PLASMA_PORT = BLOCKS.register("plasma_port", com.mrgregles.bsp_core.plasma.PlasmaPortBlock::new);
    public static final RegistryObject<Block> PROJECTOR_BASE = BLOCKS.register("projector_base", com.mrgregles.bsp_core.plasma.ProjectorBaseBlock::new);
    /** The Plasma Accelerator (a ring of an Intake and seven Frames) and the Plasma Decelerator (a Core with a Port behind it): plasma between worlds. */
    public static final RegistryObject<Block> ACCELERATOR_INTAKE = BLOCKS.register("accelerator_intake", com.mrgregles.bsp_core.link.AcceleratorIntakeBlock::new);
    public static final RegistryObject<Block> ACCELERATOR_FRAME = BLOCKS.register("accelerator_frame", com.mrgregles.bsp_core.link.AcceleratorFrameBlock::new);
    public static final RegistryObject<Block> DECELERATOR_CORE = BLOCKS.register("decelerator_core", com.mrgregles.bsp_core.link.DeceleratorCoreBlock::new);
    public static final RegistryObject<Block> DECELERATOR_PORT = BLOCKS.register("decelerator_port", com.mrgregles.bsp_core.link.DeceleratorPortBlock::new);
    /** Plasma Batteries I to IV, by tier. */
    public static final java.util.List<RegistryObject<com.mrgregles.bsp_core.plasma.PlasmaBatteryBlock>> PLASMA_BATTERIES = new java.util.ArrayList<>();

    static {
        for (int tier = 0; tier < 4; tier++) {
            int t = tier;
            PLASMA_BATTERIES.add(BLOCKS.register("plasma_battery_" + (tier + 1), () -> new com.mrgregles.bsp_core.plasma.PlasmaBatteryBlock(t)));
        }
    }
    public static final RegistryObject<Block> TOTEM_PROJECTOR = BLOCKS.register("totem_projector", com.mrgregles.bsp_core.projector.TotemProjectorBlock::new);
    /** bsp_core:tetrium_core_cable, magnatite_core_cable, illyrium_core_cable, charged_illyrium_core_cable */
    public static final java.util.Map<com.mrgregles.bsp_core.projector.TotemCableBlock.Kind, RegistryObject<Block>> TOTEM_CABLES = new java.util.EnumMap<>(com.mrgregles.bsp_core.projector.TotemCableBlock.Kind.class);

    /** bsp_core:{colour}_{kind}_core_cable for every dye and every kind but Tetrium, in creative-tab order. */
    public static final java.util.List<RegistryObject<Block>> COLOURED_CABLES = new java.util.ArrayList<>();

    static {
        for (var kind : com.mrgregles.bsp_core.projector.TotemCableBlock.Kind.values()) {
            TOTEM_CABLES.put(kind, BLOCKS.register(kind.name().toLowerCase(java.util.Locale.ROOT) + "_core_cable", () -> new com.mrgregles.bsp_core.projector.TotemCableBlock(kind)));
        }
        for (var kind : com.mrgregles.bsp_core.projector.TotemCableBlock.Kind.values()) {
            if (kind == com.mrgregles.bsp_core.projector.TotemCableBlock.Kind.TETRIUM) {
                continue;
            }
            for (var dye : net.minecraft.world.item.DyeColor.values()) {
                COLOURED_CABLES.add(BLOCKS.register(dye.getSerializedName() + "_" + kind.name().toLowerCase(java.util.Locale.ROOT) + "_core_cable", () -> new com.mrgregles.bsp_core.projector.TotemCableBlock(kind, dye)));
            }
        }
    }

    /** Every cable block, plain and coloured. */
    public static java.util.List<RegistryObject<Block>> allCables() {
        java.util.List<RegistryObject<Block>> all = new java.util.ArrayList<>(TOTEM_CABLES.values());
        all.addAll(COLOURED_CABLES);
        return all;
    }

    public static final RegistryObject<Block> COIN_VAULT = BLOCKS.register("coin_vault", com.mrgregles.bsp_core.vault.CoinVaultBlock::new);
    /** A chest whose contents never radiate (Voltaic's container scan skips it): see {@code shield/LeadLinedChestBlockEntity}. */
    public static final RegistryObject<Block> LEAD_LINED_CHEST = BLOCKS.register("lead_lined_chest", com.mrgregles.bsp_core.shield.LeadLinedChestBlock::new);
    public static final RegistryObject<Block> RIFT_CHEST = BLOCKS.register("rift_chest", com.mrgregles.bsp_core.riftchest.RiftChestBlock::new);
    /** The radiation shielding set (see {@code shield/ShieldingBlocks}): what each lets through is Voltaic data. */
    public static final RegistryObject<Block> RADIATION_SHIELDING_PANEL = BLOCKS.register("radiation_shielding_panel", com.mrgregles.bsp_core.shield.ShieldingBlocks::panel);
    public static final RegistryObject<Block> RADIATION_SHIELDING_WINDOW = BLOCKS.register("radiation_shielding_window", com.mrgregles.bsp_core.shield.ShieldingBlocks::window);
    public static final RegistryObject<Block> RADIATION_SHIELDING_DOOR = BLOCKS.register("radiation_shielding_door", com.mrgregles.bsp_core.shield.ShieldingBlocks::door);

    public static final RegistryObject<Block> SCORE_SCREEN = BLOCKS.register("score_screen", com.mrgregles.bsp_core.score.ScoreScreenBlock::new);
    public static final RegistryObject<Block> BANK_ATM = BLOCKS.register("bank_atm", com.mrgregles.bsp_core.bank.BankAtmBlock::new);
    public static final RegistryObject<Block> RAID_KIT_SHOP = BLOCKS.register("raid_kit_shop", com.mrgregles.bsp_core.raid.RaidKitShopBlock::new);
    public static final RegistryObject<Block> TRADE_POST = BLOCKS.register("trade_post", com.mrgregles.bsp_core.trade.TradePostBlock::new);
    public static final RegistryObject<Block> BOUNTY_BOARD = BLOCKS.register("bounty_board", com.mrgregles.bsp_core.bounty.BountyBoardBlock::new);
    public static final RegistryObject<Block> SAFETY_DEPOSIT_BOX = BLOCKS.register("safety_deposit_box", com.mrgregles.bsp_core.bank.SafetyDepositBoxBlock::new);
    public static final RegistryObject<Block> VENDOR_POST = BLOCKS.register("vendor_post", com.mrgregles.bsp_core.shop.VendorPostBlock::new);
    public static final RegistryObject<Block> STALL_DISPLAY = BLOCKS.register("stall_display", com.mrgregles.bsp_core.shop.StallDisplayBlock::new);
    public static final RegistryObject<Block> MARKET_STALL = BLOCKS.register("market_stall", com.mrgregles.bsp_core.shop.MarketStallBlock::new);
    public static final RegistryObject<Block> LAND_OFFICE = BLOCKS.register("land_office", com.mrgregles.bsp_core.land.LandOfficeBlock::new);

    public static final RegistryObject<MachineBlock> TETRIUM_CRUCIBLE =
            BLOCKS.register("tetrium_crucible", () -> new MachineBlock(TetriumCrucibleBlockEntity::new));
    public static final RegistryObject<MachineBlock> COMBINATION_FORGE =
            BLOCKS.register("combination_forge", () -> new MachineBlock(CombinationForgeBlockEntity::new));

    // --- multiblock parts and controllers
    public static final RegistryObject<Block> ILLYRIUM_CASING = BLOCKS.register("illyrium_casing", () -> new com.mrgregles.bsp_core.machine.StructurePartBlock(BlockBehaviour.Properties.of()
            .mapColor(MapColor.METAL).requiresCorrectToolForDrops().strength(4.0F, 8.0F).sound(SoundType.METAL).noOcclusion()));
    public static final RegistryObject<Block> ILLYRIUM_GLASS = BLOCKS.register("illyrium_glass", () -> new com.mrgregles.bsp_core.machine.StructurePartBlock(BlockBehaviour.Properties.of()
            .strength(1.5F, 6.0F).sound(SoundType.GLASS).noOcclusion().isViewBlocking((st, l, pos) -> false).isSuffocating((st, l, pos) -> false)));
    public static final RegistryObject<MachineBlock> ILLYRIUM_CRUCIBLE =
            BLOCKS.register("illyrium_crucible", () -> new MachineBlock(IllyriumCrucibleBlockEntity::new));
    public static final RegistryObject<MachineBlock> ILLYRIUM_REFINERY =
            BLOCKS.register("illyrium_refinery", () -> new MachineBlock(IllyriumRefineryBlockEntity::new));

    /** Heart of both multiblocks: centre of the crucible, bottom centre of the refinery. */
    public static final RegistryObject<Block> ILLYRIUM_CORE = BLOCKS.register("illyrium_core", () -> new com.mrgregles.bsp_core.machine.StructurePartBlock(BlockBehaviour.Properties.of()
            .mapColor(MapColor.DIAMOND).requiresCorrectToolForDrops().strength(5.0F, 9.0F).sound(SoundType.METAL).lightLevel(s -> 9).noOcclusion()));
    public static final RegistryObject<Block> LAVA_PYLON = BLOCKS.register("lava_pylon", com.mrgregles.bsp_core.machine.MachinePortBlock::new);
    public static final RegistryObject<Block> REFINERY_PUMP = BLOCKS.register("refinery_pump", com.mrgregles.bsp_core.machine.MachinePortBlock::new);
    public static final RegistryObject<Block> ITEM_HATCH = BLOCKS.register("item_hatch", com.mrgregles.bsp_core.machine.MachinePortBlock::new);

    // --- Totem Forge: 2 by 2 by 3 around a hollow (TotemForgeBlockEntity has the layout)
    public static final RegistryObject<MachineBlock> TOTEM_FORGE =
            BLOCKS.register("totem_forge", () -> new MachineBlock(com.mrgregles.bsp_core.machine.TotemForgeBlockEntity::new));
    /** Takes the ingots and molten metal. */
    public static final RegistryObject<Block> METAL_INTAKE = BLOCKS.register("metal_intake", com.mrgregles.bsp_core.machine.MachinePortBlock::new);
    /** Burns lava; takes lava and RF. */
    public static final RegistryObject<Block> FORGE_HEARTH = BLOCKS.register("forge_hearth", com.mrgregles.bsp_core.machine.MachinePortBlock::new);
    public static final RegistryObject<Block> MELT_TANK = BLOCKS.register("melt_tank", () -> new com.mrgregles.bsp_core.machine.StructurePartBlock(BlockBehaviour.Properties.of()
            .mapColor(MapColor.METAL).requiresCorrectToolForDrops().strength(4.0F, 8.0F).sound(SoundType.METAL).lightLevel(s -> 7).noOcclusion()));
    public static final RegistryObject<Block> POUR_HEAD = BLOCKS.register("pour_head", () -> new com.mrgregles.bsp_core.machine.StructurePartBlock(BlockBehaviour.Properties.of()
            .mapColor(MapColor.METAL).requiresCorrectToolForDrops().strength(4.0F, 8.0F).sound(SoundType.METAL).noOcclusion()));
    public static final RegistryObject<Block> FORGE_CAP = BLOCKS.register("forge_cap", () -> new com.mrgregles.bsp_core.machine.StructurePartBlock(BlockBehaviour.Properties.of()
            .mapColor(MapColor.METAL).requiresCorrectToolForDrops().strength(4.0F, 8.0F).sound(SoundType.METAL).noOcclusion()));

    // --- ores: they drop themselves, because the ore block is what the crucibles take
    public static final RegistryObject<Block> TETRIUM_ORE = ore("tetrium_ore", MapColor.STONE, 3.0F, SoundType.STONE);
    public static final RegistryObject<Block> DEEPSLATE_TETRIUM_ORE = ore("deepslate_tetrium_ore", MapColor.DEEPSLATE, 4.5F, SoundType.DEEPSLATE);
    public static final RegistryObject<Block> ILLYRIUM_ORE = ore("illyrium_ore", MapColor.STONE, 3.0F, SoundType.STONE);
    public static final RegistryObject<Block> DEEPSLATE_ILLYRIUM_ORE = ore("deepslate_illyrium_ore", MapColor.DEEPSLATE, 4.5F, SoundType.DEEPSLATE);
    // --- Magnetic Centrifuge: one layer is the controller, a Rotor, an Item Hatch, a Power Port and five Casing
    public static final RegistryObject<MachineBlock> MAGNETIC_CENTRIFUGE =
            BLOCKS.register("magnetic_centrifuge", () -> new MachineBlock(com.mrgregles.bsp_core.machine.MagneticCentrifugeBlockEntity::new));
    public static final RegistryObject<Block> CENTRIFUGE_CASING = BLOCKS.register("centrifuge_casing", () -> new com.mrgregles.bsp_core.machine.StructurePartBlock(BlockBehaviour.Properties.of()
            .mapColor(MapColor.METAL).requiresCorrectToolForDrops().strength(3.5F, 6.0F).sound(SoundType.METAL).noOcclusion()));
    public static final RegistryObject<Block> CENTRIFUGE_ROTOR = BLOCKS.register("centrifuge_rotor", () -> new com.mrgregles.bsp_core.machine.StructurePartBlock(BlockBehaviour.Properties.of()
            .mapColor(MapColor.METAL).requiresCorrectToolForDrops().strength(3.5F, 6.0F).sound(SoundType.METAL).noOcclusion()));
    public static final RegistryObject<Block> CENTRIFUGE_POWER_PORT = BLOCKS.register("centrifuge_power_port", com.mrgregles.bsp_core.machine.MachinePortBlock::new);

    /** Deep Overworld ore, a little easier to find than diamond. Processed in the Magnetic Centrifuge. */
    public static final RegistryObject<Block> MAGNATITE_ORE = ore("magnatite_ore", MapColor.STONE, 3.0F, SoundType.STONE);
    public static final RegistryObject<Block> DEEPSLATE_MAGNATITE_ORE = ore("deepslate_magnatite_ore", MapColor.DEEPSLATE, 4.5F, SoundType.DEEPSLATE);
    public static final RegistryObject<Block> END_STONE_ILLYRIUM_ORE = ore("end_stone_illyrium_ore", MapColor.SAND, 3.0F, SoundType.STONE);

    // --- Storage blocks: nine ingots, raw ores or by-products in one block, broken back into nine. Iron-block
    // strength; plain cubes (tools/gen_storage_block_assets.py). Kept out of the bsp_core:*_ores tags, so the machines refuse them.
    public static final RegistryObject<Block> TETRIUM_BLOCK = storage("tetrium_block", MapColor.COLOR_PURPLE, SoundType.METAL, 0);
    /** Gives a faint light (level 6). Needs a diamond pickaxe (block tag). */
    public static final RegistryObject<Block> ILLYRIUM_BLOCK = storage("illyrium_block", MapColor.DIAMOND, SoundType.METAL, 6);
    /** Pulls dropped items within storage_blocks.magnatitePullRange blocks towards it. */
    public static final RegistryObject<Block> MAGNATITE_BLOCK = BLOCKS.register("magnatite_block", () -> new com.mrgregles.bsp_core.material.MagnatiteBlock(
            storageProperties(MapColor.COLOR_GRAY, SoundType.METAL, 0)));
    public static final RegistryObject<Block> RAW_TETRIUM_BLOCK = storage("raw_tetrium_block", MapColor.COLOR_PURPLE, SoundType.STONE, 0);
    public static final RegistryObject<Block> RAW_ILLYRIUM_BLOCK = storage("raw_illyrium_block", MapColor.DIAMOND, SoundType.STONE, 0);
    public static final RegistryObject<Block> RAW_MAGNATITE_BLOCK = storage("raw_magnatite_block", MapColor.COLOR_GRAY, SoundType.STONE, 0);
    public static final RegistryObject<Block> DIRTY_ILLYRIUM_BLOCK = storage("dirty_illyrium_block", MapColor.COLOR_GREEN, SoundType.METAL, 0);
    public static final RegistryObject<Block> TETRIUM_SLAG_BLOCK = storage("tetrium_slag_block", MapColor.COLOR_BLACK, SoundType.STONE, 0);
    public static final RegistryObject<Block> CARBON_BLOCK = storage("carbon_block", MapColor.COLOR_BLACK, SoundType.STONE, 0);
    // ---- Base Teleporter (RL-6): the multiblock's parts. Final looks are RL-13; the walk that joins them is com.mrgregles.bsp_core.relocation.machine.CoreStructures
    public static final RegistryObject<Block> RELOCATION_CORE = BLOCKS.register("relocation_core", com.mrgregles.bsp_core.relocation.machine.RelocationCoreBlock::new);
    public static final RegistryObject<Block> RELOCATION_ENERGY_CELL = BLOCKS.register("relocation_energy_cell",
            () -> new com.mrgregles.bsp_core.relocation.machine.RelocationPartEntityBlock(com.mrgregles.bsp_core.relocation.machine.PartKind.CELL, ModBlockEntities.RELOCATION_ENERGY_CELL));
    public static final RegistryObject<Block> RELOCATION_PLASMA_RESERVOIR = BLOCKS.register("relocation_plasma_reservoir",
            () -> new com.mrgregles.bsp_core.relocation.machine.RelocationPartEntityBlock(com.mrgregles.bsp_core.relocation.machine.PartKind.RESERVOIR, ModBlockEntities.RELOCATION_PLASMA_RESERVOIR));
    public static final RegistryObject<Block> RELOCATION_INPUT_PORT = BLOCKS.register("relocation_input_port", com.mrgregles.bsp_core.relocation.machine.InputPortBlock::new);
    public static final RegistryObject<Block> STABILITY_ANCHOR = BLOCKS.register("stability_anchor", () -> new com.mrgregles.bsp_core.relocation.machine.RelocationPartEntityBlock(com.mrgregles.bsp_core.relocation.machine.PartKind.ANCHOR, ModBlockEntities.RELOCATION_PART));
    public static final RegistryObject<Block> WARP_COIL = BLOCKS.register("warp_coil", () -> new com.mrgregles.bsp_core.relocation.machine.RelocationPartEntityBlock(com.mrgregles.bsp_core.relocation.machine.PartKind.COIL, ModBlockEntities.RELOCATION_PART));
    public static final RegistryObject<Block> RELOCATION_TRIGGER = BLOCKS.register("relocation_trigger", com.mrgregles.bsp_core.relocation.machine.TriggerBlock::new);
    public static final RegistryObject<Block> UPGRADE_BAY = BLOCKS.register("upgrade_bay", com.mrgregles.bsp_core.relocation.machine.UpgradeBayBlock::new);
    public static final RegistryObject<Block> DISPLAY_PANEL = BLOCKS.register("display_panel", () -> new com.mrgregles.bsp_core.relocation.machine.RelocationPartEntityBlock(com.mrgregles.bsp_core.relocation.machine.PartKind.DISPLAY, ModBlockEntities.RELOCATION_LINK));
    public static final RegistryObject<Block> RELOCATION_CONDUIT = BLOCKS.register("relocation_conduit", () -> new com.mrgregles.bsp_core.relocation.machine.RelocationPartEntityBlock(com.mrgregles.bsp_core.relocation.machine.PartKind.CONDUIT, ModBlockEntities.RELOCATION_LINK));
    public static final RegistryObject<Block> RELOCATION_FRAME = BLOCKS.register("relocation_frame", () -> new com.mrgregles.bsp_core.relocation.machine.RelocationPartBlock(com.mrgregles.bsp_core.relocation.machine.PartKind.FRAME));
    public static final RegistryObject<Block> RELOCATION_ARMOUR = BLOCKS.register("relocation_armour", com.mrgregles.bsp_core.relocation.machine.RelocationArmourBlock::new);
    public static final RegistryObject<Block> TELEPORT_PYLON = BLOCKS.register("teleport_pylon", com.mrgregles.bsp_core.relocation.region.TeleportPylonBlock::new);
    public static final RegistryObject<Block> LANDING_BEACON = BLOCKS.register("landing_beacon", com.mrgregles.bsp_core.relocation.landing.LandingBeaconBlock::new);
    /** The Base Teleporter's parts in creative-tab order. */
    public static final java.util.List<RegistryObject<Block>> RELOCATION_BLOCKS = java.util.List.of(RELOCATION_CORE, RELOCATION_ENERGY_CELL,
            RELOCATION_PLASMA_RESERVOIR, RELOCATION_INPUT_PORT, STABILITY_ANCHOR, WARP_COIL, RELOCATION_TRIGGER, UPGRADE_BAY, DISPLAY_PANEL, RELOCATION_CONDUIT, RELOCATION_FRAME, RELOCATION_ARMOUR, TELEPORT_PYLON, LANDING_BEACON);

    /** The storage blocks in creative-tab order. */
    public static final java.util.List<RegistryObject<Block>> STORAGE_BLOCKS = java.util.List.of(TETRIUM_BLOCK, ILLYRIUM_BLOCK, MAGNATITE_BLOCK,
            RAW_TETRIUM_BLOCK, RAW_ILLYRIUM_BLOCK, RAW_MAGNATITE_BLOCK, DIRTY_ILLYRIUM_BLOCK, TETRIUM_SLAG_BLOCK, CARBON_BLOCK);

    private static BlockBehaviour.Properties storageProperties(MapColor color, SoundType sound, int light) {
        return BlockBehaviour.Properties.of().mapColor(color).requiresCorrectToolForDrops().strength(5.0F, 6.0F).sound(sound).lightLevel(s -> light);
    }

    private static RegistryObject<Block> storage(String name, MapColor color, SoundType sound, int light) {
        return BLOCKS.register(name, () -> new Block(storageProperties(color, sound, light)));
    }

    private static RegistryObject<Block> ore(String name, MapColor color, float hardness, SoundType sound) {
        return BLOCKS.register(name, () -> new DropExperienceBlock(BlockBehaviour.Properties.of()
                .mapColor(color).requiresCorrectToolForDrops().strength(hardness, 3.0F).sound(sound)));
    }

    private ModBlocks() {}
}
