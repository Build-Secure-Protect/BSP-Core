package com.mrgregles.bsp_core.registry;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.coin.CoinFactoryBlockEntity;
import com.mrgregles.bsp_core.machine.CombinationForgeBlockEntity;
import com.mrgregles.bsp_core.machine.IllyriumCrucibleBlockEntity;
import com.mrgregles.bsp_core.machine.IllyriumRefineryBlockEntity;
import com.mrgregles.bsp_core.machine.TetriumCrucibleBlockEntity;
import com.mrgregles.bsp_core.totem.ShatterTotemBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModBlockEntities {
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, BSPCore.MODID);

    @SuppressWarnings("DataFlowIssue") // Forge convention: the datafixer type is null
    public static final RegistryObject<BlockEntityType<ShatterTotemBlockEntity>> SHATTER_TOTEM =
            BLOCK_ENTITIES.register("shatter_totem", () -> BlockEntityType.Builder
                    .of(ShatterTotemBlockEntity::new, ModBlocks.SHATTER_TOTEM.get())
                    .build(null));

    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<CoinFactoryBlockEntity>> COIN_FACTORY =
            BLOCK_ENTITIES.register("shatter_coin_factory", () -> BlockEntityType.Builder
                    .of(CoinFactoryBlockEntity::new, ModBlocks.COIN_FACTORY.get())
                    .build(null));

    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<TetriumCrucibleBlockEntity>> TETRIUM_CRUCIBLE =
            BLOCK_ENTITIES.register("tetrium_crucible", () -> BlockEntityType.Builder
                    .of(TetriumCrucibleBlockEntity::new, ModBlocks.TETRIUM_CRUCIBLE.get()).build(null));

    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<CombinationForgeBlockEntity>> COMBINATION_FORGE =
            BLOCK_ENTITIES.register("combination_forge", () -> BlockEntityType.Builder
                    .of(CombinationForgeBlockEntity::new, ModBlocks.COMBINATION_FORGE.get()).build(null));

    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<IllyriumCrucibleBlockEntity>> ILLYRIUM_CRUCIBLE =
            BLOCK_ENTITIES.register("illyrium_crucible", () -> BlockEntityType.Builder
                    .of(IllyriumCrucibleBlockEntity::new, ModBlocks.ILLYRIUM_CRUCIBLE.get()).build(null));

    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<IllyriumRefineryBlockEntity>> ILLYRIUM_REFINERY =
            BLOCK_ENTITIES.register("illyrium_refinery", () -> BlockEntityType.Builder
                    .of(IllyriumRefineryBlockEntity::new, ModBlocks.ILLYRIUM_REFINERY.get()).build(null));

    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<com.mrgregles.bsp_core.machine.TotemForgeBlockEntity>> TOTEM_FORGE =
            BLOCK_ENTITIES.register("totem_forge", () -> BlockEntityType.Builder
                    .of(com.mrgregles.bsp_core.machine.TotemForgeBlockEntity::new, ModBlocks.TOTEM_FORGE.get()).build(null));

    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<com.mrgregles.bsp_core.machine.MachinePortBlockEntity>> MACHINE_PORT =
            BLOCK_ENTITIES.register("machine_port", () -> BlockEntityType.Builder
                    .of(com.mrgregles.bsp_core.machine.MachinePortBlockEntity::new, ModBlocks.LAVA_PYLON.get(), ModBlocks.REFINERY_PUMP.get(), ModBlocks.ITEM_HATCH.get(), ModBlocks.CENTRIFUGE_POWER_PORT.get(),
                            ModBlocks.METAL_INTAKE.get(), ModBlocks.FORGE_HEARTH.get()).build(null));

    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<com.mrgregles.bsp_core.coin.FactoryPortBlockEntity>> FACTORY_PORT =
            BLOCK_ENTITIES.register("factory_port", () -> BlockEntityType.Builder
                    .of(com.mrgregles.bsp_core.coin.FactoryPortBlockEntity::new, ModBlocks.FACTORY_BLANK_HATCH.get(), ModBlocks.FACTORY_POWER_PORT.get()).build(null));

    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<com.mrgregles.bsp_core.land.LandOfficeBlockEntity>> LAND_OFFICE =
            BLOCK_ENTITIES.register("land_office", () -> BlockEntityType.Builder
                    .of(com.mrgregles.bsp_core.land.LandOfficeBlockEntity::new, ModBlocks.LAND_OFFICE.get()).build(null));

    public static final RegistryObject<BlockEntityType<com.mrgregles.bsp_core.shop.MarketStallBlockEntity>> MARKET_STALL =
            BLOCK_ENTITIES.register("market_stall", () -> BlockEntityType.Builder
                    .of(com.mrgregles.bsp_core.shop.MarketStallBlockEntity::new, ModBlocks.MARKET_STALL.get()).build(null));

    public static final RegistryObject<BlockEntityType<com.mrgregles.bsp_core.shop.StallDisplayBlockEntity>> STALL_DISPLAY =
            BLOCK_ENTITIES.register("stall_display", () -> BlockEntityType.Builder
                    .of(com.mrgregles.bsp_core.shop.StallDisplayBlockEntity::new, ModBlocks.STALL_DISPLAY.get()).build(null));

    public static final RegistryObject<BlockEntityType<com.mrgregles.bsp_core.shop.VendorPostBlockEntity>> VENDOR_POST =
            BLOCK_ENTITIES.register("vendor_post", () -> BlockEntityType.Builder
                    .of(com.mrgregles.bsp_core.shop.VendorPostBlockEntity::new, ModBlocks.VENDOR_POST.get()).build(null));

    public static final RegistryObject<BlockEntityType<com.mrgregles.bsp_core.bank.SafetyDepositBoxBlockEntity>> SAFETY_DEPOSIT_BOX =
            BLOCK_ENTITIES.register("safety_deposit_box", () -> BlockEntityType.Builder
                    .of(com.mrgregles.bsp_core.bank.SafetyDepositBoxBlockEntity::new, ModBlocks.SAFETY_DEPOSIT_BOX.get()).build(null));

    public static final RegistryObject<BlockEntityType<com.mrgregles.bsp_core.bank.BankAtmBlockEntity>> BANK_ATM =
            BLOCK_ENTITIES.register("bank_atm", () -> BlockEntityType.Builder
                    .of(com.mrgregles.bsp_core.bank.BankAtmBlockEntity::new, ModBlocks.BANK_ATM.get()).build(null));
    public static final RegistryObject<BlockEntityType<com.mrgregles.bsp_core.raid.RaidShopBlockEntity>> RAID_KIT_SHOP =
            BLOCK_ENTITIES.register("raid_kit_shop", () -> BlockEntityType.Builder
                    .of(com.mrgregles.bsp_core.raid.RaidShopBlockEntity::new, ModBlocks.RAID_KIT_SHOP.get()).build(null));
    public static final RegistryObject<BlockEntityType<com.mrgregles.bsp_core.trade.TradePostBlockEntity>> TRADE_POST =
            BLOCK_ENTITIES.register("trade_post", () -> BlockEntityType.Builder
                    .of(com.mrgregles.bsp_core.trade.TradePostBlockEntity::new, ModBlocks.TRADE_POST.get()).build(null));
    public static final RegistryObject<BlockEntityType<com.mrgregles.bsp_core.bounty.BountyBoardBlockEntity>> BOUNTY_BOARD =
            BLOCK_ENTITIES.register("bounty_board", () -> BlockEntityType.Builder
                    .of(com.mrgregles.bsp_core.bounty.BountyBoardBlockEntity::new, ModBlocks.BOUNTY_BOARD.get()).build(null));

    public static final RegistryObject<BlockEntityType<com.mrgregles.bsp_core.score.ScoreScreenBlockEntity>> SCORE_SCREEN =
            BLOCK_ENTITIES.register("score_screen", () -> BlockEntityType.Builder
                    .of(com.mrgregles.bsp_core.score.ScoreScreenBlockEntity::new, ModBlocks.SCORE_SCREEN.get()).build(null));

    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<com.mrgregles.bsp_core.vault.CoinVaultBlockEntity>> COIN_VAULT =
            BLOCK_ENTITIES.register("coin_vault", () -> BlockEntityType.Builder
                    .of(com.mrgregles.bsp_core.vault.CoinVaultBlockEntity::new, ModBlocks.COIN_VAULT.get()).build(null));

    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<com.mrgregles.bsp_core.shield.LeadLinedChestBlockEntity>> LEAD_LINED_CHEST =
            BLOCK_ENTITIES.register("lead_lined_chest", () -> BlockEntityType.Builder
                    .of(com.mrgregles.bsp_core.shield.LeadLinedChestBlockEntity::new, ModBlocks.LEAD_LINED_CHEST.get()).build(null));

    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<com.mrgregles.bsp_core.riftchest.RiftChestBlockEntity>> RIFT_CHEST =
            BLOCK_ENTITIES.register("rift_chest", () -> BlockEntityType.Builder
                    .of(com.mrgregles.bsp_core.riftchest.RiftChestBlockEntity::new, ModBlocks.RIFT_CHEST.get()).build(null));

    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<com.mrgregles.bsp_core.zone.AntiTotemBlockEntity>> ANTI_TOTEM =
            BLOCK_ENTITIES.register("anti_totem", () -> BlockEntityType.Builder
                    .of(com.mrgregles.bsp_core.zone.AntiTotemBlockEntity::new, ModBlocks.ANTI_TOTEM.get()).build(null));

    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<com.mrgregles.bsp_core.machine.MagneticCentrifugeBlockEntity>> MAGNETIC_CENTRIFUGE =
            BLOCK_ENTITIES.register("magnetic_centrifuge", () -> BlockEntityType.Builder
                    .of(com.mrgregles.bsp_core.machine.MagneticCentrifugeBlockEntity::new, ModBlocks.MAGNETIC_CENTRIFUGE.get()).build(null));

    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<com.mrgregles.bsp_core.decoy.DecoyTotemBlockEntity>> DECOY_TOTEM =
            BLOCK_ENTITIES.register("decoy_totem", () -> BlockEntityType.Builder
                    .of(com.mrgregles.bsp_core.decoy.DecoyTotemBlockEntity::new, ModBlocks.DECOY_TOTEM.get()).build(null));

    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<com.mrgregles.bsp_core.demo.DemoTotemBlockEntity>> DEMO_TOTEM =
            BLOCK_ENTITIES.register("demo_totem", () -> BlockEntityType.Builder
                    .of(com.mrgregles.bsp_core.demo.DemoTotemBlockEntity::new, ModBlocks.DEMO_TOTEM.get()).build(null));

    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<com.mrgregles.bsp_core.decoy.DecoyPowerBaseBlockEntity>> DECOY_POWER_BASE =
            BLOCK_ENTITIES.register("decoy_power_base", () -> BlockEntityType.Builder
                    .of(com.mrgregles.bsp_core.decoy.DecoyPowerBaseBlockEntity::new, ModBlocks.DECOY_POWER_BASE.get()).build(null));

    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<com.mrgregles.bsp_core.compass.CompassTunerBlockEntity>> COMPASS_TUNER =
            BLOCK_ENTITIES.register("compass_tuner", () -> BlockEntityType.Builder
                    .of(com.mrgregles.bsp_core.compass.CompassTunerBlockEntity::new, ModBlocks.COMPASS_TUNER.get()).build(null));
    public static final RegistryObject<BlockEntityType<com.mrgregles.bsp_core.tracking.RemoteTransmitterBlockEntity>> REMOTE_TRANSMITTER =
            BLOCK_ENTITIES.register("remote_transmitter", () -> BlockEntityType.Builder
                    .of(com.mrgregles.bsp_core.tracking.RemoteTransmitterBlockEntity::new, ModBlocks.REMOTE_TRANSMITTER.get()).build(null));

    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<com.mrgregles.bsp_core.plasma.PlasmaExtractorBlockEntity>> PLASMA_EXTRACTOR =
            BLOCK_ENTITIES.register("plasma_extractor", () -> BlockEntityType.Builder
                    .of(com.mrgregles.bsp_core.plasma.PlasmaExtractorBlockEntity::new, ModBlocks.PLASMA_EXTRACTOR.get()).build(null));
    public static final RegistryObject<BlockEntityType<com.mrgregles.bsp_core.plasma.PlasmaInterfaceBlockEntity>> PLASMA_INTERFACE =
            BLOCK_ENTITIES.register("plasma_interface", () -> BlockEntityType.Builder
                    .of(com.mrgregles.bsp_core.plasma.PlasmaInterfaceBlockEntity::new, ModBlocks.PLASMA_INTERFACE.get()).build(null));
    public static final RegistryObject<BlockEntityType<com.mrgregles.bsp_core.projector.PlasmaCableBlockEntity>> PLASMA_CABLE =
            BLOCK_ENTITIES.register("plasma_cable", () -> BlockEntityType.Builder
                    .of(com.mrgregles.bsp_core.projector.PlasmaCableBlockEntity::new, ModBlocks.allCables().stream().map(RegistryObject::get).toArray(net.minecraft.world.level.block.Block[]::new)).build(null));
    public static final RegistryObject<BlockEntityType<com.mrgregles.bsp_core.plasma.PlasmaRepeaterBlockEntity>> PLASMA_REPEATER =
            BLOCK_ENTITIES.register("plasma_repeater", () -> BlockEntityType.Builder
                    .of(com.mrgregles.bsp_core.plasma.PlasmaRepeaterBlockEntity::new, ModBlocks.PLASMA_REPEATER.get()).build(null));
    public static final RegistryObject<BlockEntityType<com.mrgregles.bsp_core.tank.TankPartBlockEntity>> TANK_PART =
            BLOCK_ENTITIES.register("tank_part", () -> BlockEntityType.Builder
                    .of(com.mrgregles.bsp_core.tank.TankPartBlockEntity::new, ModBlocks.TANK_CASING.get(), ModBlocks.TANK_GLASS.get(), ModBlocks.SPAWN_GRATE.get()).build(null));
    public static final RegistryObject<BlockEntityType<com.mrgregles.bsp_core.tank.TankExtractorBlockEntity>> TANK_EXTRACTOR =
            BLOCK_ENTITIES.register("tank_extractor", () -> BlockEntityType.Builder
                    .of(com.mrgregles.bsp_core.tank.TankExtractorBlockEntity::new, ModBlocks.TANK_EXTRACTOR.get()).build(null));
    public static final RegistryObject<BlockEntityType<com.mrgregles.bsp_core.tank.TankPortBlockEntity>> TANK_PORT =
            BLOCK_ENTITIES.register("tank_port", () -> BlockEntityType.Builder
                    .of(com.mrgregles.bsp_core.tank.TankPortBlockEntity::new, ModBlocks.TANK_PORT.get()).build(null));
    public static final RegistryObject<BlockEntityType<com.mrgregles.bsp_core.plasma.PlasmaValveBlockEntity>> PLASMA_VALVE =
            BLOCK_ENTITIES.register("plasma_valve", () -> BlockEntityType.Builder
                    .of(com.mrgregles.bsp_core.plasma.PlasmaValveBlockEntity::new, ModBlocks.PLASMA_VALVE.get()).build(null));
    public static final RegistryObject<BlockEntityType<com.mrgregles.bsp_core.plasma.ProjectorBaseBlockEntity>> PROJECTOR_BASE =
            BLOCK_ENTITIES.register("projector_base", () -> BlockEntityType.Builder
                    .of(com.mrgregles.bsp_core.plasma.ProjectorBaseBlockEntity::new, ModBlocks.PROJECTOR_BASE.get()).build(null));
    public static final RegistryObject<BlockEntityType<com.mrgregles.bsp_core.plasma.PlasmaBatteryBlockEntity>> PLASMA_BATTERY =
            BLOCK_ENTITIES.register("plasma_battery", () -> BlockEntityType.Builder
                    .of(com.mrgregles.bsp_core.plasma.PlasmaBatteryBlockEntity::new, ModBlocks.PLASMA_BATTERIES.stream().map(RegistryObject::get).toArray(net.minecraft.world.level.block.Block[]::new)).build(null));
    public static final RegistryObject<BlockEntityType<com.mrgregles.bsp_core.plasma.BatteryChargerBlockEntity>> BATTERY_CHARGER =
            BLOCK_ENTITIES.register("battery_charger", () -> BlockEntityType.Builder
                    .of(com.mrgregles.bsp_core.plasma.BatteryChargerBlockEntity::new, ModBlocks.BATTERY_CHARGER.get()).build(null));
    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<com.mrgregles.bsp_core.link.AcceleratorBlockEntity>> ACCELERATOR =
            BLOCK_ENTITIES.register("accelerator", () -> BlockEntityType.Builder
                    .of(com.mrgregles.bsp_core.link.AcceleratorBlockEntity::new, ModBlocks.ACCELERATOR_INTAKE.get()).build(null));
    public static final RegistryObject<BlockEntityType<com.mrgregles.bsp_core.link.LinkPartBlockEntity>> ACCELERATOR_FRAME =
            BLOCK_ENTITIES.register("accelerator_frame", () -> BlockEntityType.Builder
                    .of(com.mrgregles.bsp_core.link.LinkPartBlockEntity::new, ModBlocks.ACCELERATOR_FRAME.get()).build(null));
    public static final RegistryObject<BlockEntityType<com.mrgregles.bsp_core.link.DeceleratorBlockEntity>> DECELERATOR_CORE =
            BLOCK_ENTITIES.register("decelerator_core", () -> BlockEntityType.Builder
                    .of(com.mrgregles.bsp_core.link.DeceleratorBlockEntity::new, ModBlocks.DECELERATOR_CORE.get()).build(null));
    public static final RegistryObject<BlockEntityType<com.mrgregles.bsp_core.link.DeceleratorPortBlockEntity>> DECELERATOR_PORT =
            BLOCK_ENTITIES.register("decelerator_port", () -> BlockEntityType.Builder
                    .of(com.mrgregles.bsp_core.link.DeceleratorPortBlockEntity::new, ModBlocks.DECELERATOR_PORT.get()).build(null));
    public static final RegistryObject<BlockEntityType<com.mrgregles.bsp_core.plasma.PlasmaInjectorBlockEntity>> PLASMA_INJECTOR =
            BLOCK_ENTITIES.register("plasma_injector", () -> BlockEntityType.Builder
                    .of(com.mrgregles.bsp_core.plasma.PlasmaInjectorBlockEntity::new, ModBlocks.PLASMA_INJECTOR.get()).build(null));

    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<com.mrgregles.bsp_core.plasma.PlasmaPortBlockEntity>> PLASMA_PORT =
            BLOCK_ENTITIES.register("plasma_port", () -> BlockEntityType.Builder
                    .of(com.mrgregles.bsp_core.plasma.PlasmaPortBlockEntity::new, ModBlocks.PLASMA_PORT.get()).build(null));

    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<com.mrgregles.bsp_core.projector.TotemProjectorBlockEntity>> TOTEM_PROJECTOR =
            BLOCK_ENTITIES.register("totem_projector", () -> BlockEntityType.Builder
                    .of(com.mrgregles.bsp_core.projector.TotemProjectorBlockEntity::new, ModBlocks.TOTEM_PROJECTOR.get()).build(null));

    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<com.mrgregles.bsp_core.relocation.machine.RelocationCoreBlockEntity>> RELOCATION_CORE =
            BLOCK_ENTITIES.register("relocation_core", () -> BlockEntityType.Builder.of(com.mrgregles.bsp_core.relocation.machine.RelocationCoreBlockEntity::new, ModBlocks.RELOCATION_CORE.get()).build(null));
    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<com.mrgregles.bsp_core.relocation.machine.EnergyCellBlockEntity>> RELOCATION_ENERGY_CELL =
            BLOCK_ENTITIES.register("relocation_energy_cell", () -> BlockEntityType.Builder.of(com.mrgregles.bsp_core.relocation.machine.EnergyCellBlockEntity::new, ModBlocks.RELOCATION_ENERGY_CELL.get()).build(null));
    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<com.mrgregles.bsp_core.relocation.machine.PlasmaReservoirBlockEntity>> RELOCATION_PLASMA_RESERVOIR =
            BLOCK_ENTITIES.register("relocation_plasma_reservoir", () -> BlockEntityType.Builder.of(com.mrgregles.bsp_core.relocation.machine.PlasmaReservoirBlockEntity::new, ModBlocks.RELOCATION_PLASMA_RESERVOIR.get()).build(null));
    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<com.mrgregles.bsp_core.relocation.machine.InputPortBlockEntity>> RELOCATION_INPUT_PORT =
            BLOCK_ENTITIES.register("relocation_input_port", () -> BlockEntityType.Builder.of(com.mrgregles.bsp_core.relocation.machine.InputPortBlockEntity::new, ModBlocks.RELOCATION_INPUT_PORT.get()).build(null));
    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<com.mrgregles.bsp_core.relocation.machine.UpgradeBayBlockEntity>> UPGRADE_BAY =
            BLOCK_ENTITIES.register("upgrade_bay", () -> BlockEntityType.Builder.of(com.mrgregles.bsp_core.relocation.machine.UpgradeBayBlockEntity::new, ModBlocks.UPGRADE_BAY.get()).build(null));

    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<com.mrgregles.bsp_core.relocation.landing.LandingBeaconBlockEntity>> LANDING_BEACON =
            BLOCK_ENTITIES.register("landing_beacon", () -> BlockEntityType.Builder.of(com.mrgregles.bsp_core.relocation.landing.LandingBeaconBlockEntity::new, ModBlocks.LANDING_BEACON.get()).build(null));

    /** Draws the moving parts of Stability Anchors, Warp Coils and Teleport Pylons (RL-13b2); holds nothing. */
    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<com.mrgregles.bsp_core.relocation.machine.RelocationPartBlockEntity>> RELOCATION_PART =
            BLOCK_ENTITIES.register("relocation_part", () -> BlockEntityType.Builder.of(com.mrgregles.bsp_core.relocation.machine.RelocationPartBlockEntity::new,
                    ModBlocks.STABILITY_ANCHOR.get(), ModBlocks.WARP_COIL.get(), ModBlocks.TELEPORT_PYLON.get()).build(null));

    /** Conduits, Display Panels and Relocation Triggers: who placed them (RL-A9h). */
    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<com.mrgregles.bsp_core.relocation.machine.LinkPartBlockEntity>> RELOCATION_LINK =
            BLOCK_ENTITIES.register("relocation_link", () -> BlockEntityType.Builder.of(com.mrgregles.bsp_core.relocation.machine.LinkPartBlockEntity::new,
                    ModBlocks.RELOCATION_CONDUIT.get(), ModBlocks.DISPLAY_PANEL.get(), ModBlocks.RELOCATION_TRIGGER.get()).build(null));

    private ModBlockEntities() {}
}
