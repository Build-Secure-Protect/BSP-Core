package com.mrgregles.bsp_core.registry;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.coin.CoinBlankItem;
import com.mrgregles.bsp_core.coin.CoinFactoryBlockItem;
import com.mrgregles.bsp_core.coin.CoinTier;
import com.mrgregles.bsp_core.coin.ShatterCoinItem;
import com.mrgregles.bsp_core.material.FilterItem;
import com.mrgregles.bsp_core.totem.ShatterTotemItem;
import net.minecraft.world.item.Item;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public final class ModItems {
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, BSPCore.MODID);

    public static final RegistryObject<ShatterTotemItem> SHATTER_TOTEM =
            ITEMS.register("shatter_totem", () -> new ShatterTotemItem(ModBlocks.SHATTER_TOTEM.get()));

    /** bsp_core:<tier>_shatter_coin */
    public static final Map<CoinTier, RegistryObject<ShatterCoinItem>> COINS = new EnumMap<>(CoinTier.class);
    /** bsp_core:<tier>_coin_blank */
    public static final Map<CoinTier, RegistryObject<CoinBlankItem>> BLANKS = new EnumMap<>(CoinTier.class);

    static {
        for (CoinTier tier : CoinTier.values()) {
            COINS.put(tier, ITEMS.register(tier.key + "_shatter_coin", () -> new ShatterCoinItem(tier)));
            BLANKS.put(tier, ITEMS.register(tier.key + "_coin_blank", () -> new CoinBlankItem(tier)));
        }
    }

    // --- Tetrium and Illyrium chain
    public static final RegistryObject<Item> TETRIUM_SLAG = simple("tetrium_slag");
    public static final RegistryObject<Item> TETRIUM_NUGGET = simple("tetrium_nugget");
    public static final RegistryObject<Item> TETRIUM_INGOT = simple("tetrium_ingot");
    public static final RegistryObject<Item> TETRIUM_DUST = simple("tetrium_dust");
    public static final RegistryObject<Item> DIRTY_ILLYRIUM_INGOT = simple("dirty_illyrium_ingot");
    public static final RegistryObject<Item> DIRTY_ILLYRIUM_DUST = simple("dirty_illyrium_dust");
    /** What a failed hand-crush of a Dirty Illyrium Ingot leaves; nine recombine into the ingot. */
    public static final RegistryObject<Item> DIRTY_ILLYRIUM_NUGGET = simple("dirty_illyrium_nugget");
    public static final RegistryObject<Item> PURE_ILLYRIUM_DUST = simple("pure_illyrium_dust");
    public static final RegistryObject<Item> ILLYRIUM_NUGGET = simple("illyrium_nugget");
    public static final RegistryObject<Item> ILLYRIUM_INGOT = simple("illyrium_ingot");
    // --- Magnatite chain: ore, Magnetic Centrifuge, nuggets (and Carbon Dust), ingot, charged ingot
    public static final RegistryObject<Item> MAGNATITE_NUGGET = simple("magnatite_nugget");
    public static final RegistryObject<Item> MAGNATITE_INGOT = simple("magnatite_ingot");
    /** A Magnatite Ingot magnetised in a Magnetic Centrifuge fitted with a Copper Tetrium Coil. */
    public static final RegistryObject<Item> CHARGED_MAGNATITE_INGOT = ITEMS.register("charged_magnatite_ingot", () -> new Item(new Item.Properties().rarity(net.minecraft.world.item.Rarity.UNCOMMON)) {
        @Override
        public boolean isFoil(net.minecraft.world.item.ItemStack stack) {
            return true;
        }
    });
    /** What the centrifuge spins out of the ore besides metal. Goes into rotors and coil insulation. */
    public static final RegistryObject<Item> CARBON_DUST = simple("carbon_dust");
    /** Fitted to a Magnetic Centrifuge, lets it charge Magnatite Ingots. */
    public static final RegistryObject<Item> COPPER_TETRIUM_COIL = ITEMS.register("copper_tetrium_coil", () -> new Item(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> ILLYRIUM_FORGE_UPGRADE = ITEMS.register("illyrium_forge_upgrade", () -> new Item(new Item.Properties().stacksTo(1)));
    /** Fits the upgrade slots of a Tetrium Crucible (up to three): more nuggets per ore. */
    public static final RegistryObject<Item> CRUCIBLE_YIELD_UPGRADE = ITEMS.register("crucible_yield_upgrade", com.mrgregles.bsp_core.machine.CrucibleYieldUpgradeItem::new);
    public static final RegistryObject<Item> ALLOY_YIELD_MODULE = ITEMS.register("alloy_yield_module",
            () -> new com.mrgregles.bsp_core.machine.IllyriumYieldModuleItem(com.mrgregles.bsp_core.machine.IllyriumYieldModuleItem.Kind.ALLOY));
    public static final RegistryObject<Item> REFINING_YIELD_MODULE = ITEMS.register("refining_yield_module",
            () -> new com.mrgregles.bsp_core.machine.IllyriumYieldModuleItem(com.mrgregles.bsp_core.machine.IllyriumYieldModuleItem.Kind.REFINING));
    /** Results of crushing by pickaxe; they resolve into dust or nuggets on reaching an inventory. */
    public static final RegistryObject<Item> CRUSHED_TETRIUM = ITEMS.register("crushed_tetrium",
            () -> new com.mrgregles.bsp_core.material.CrushedIngotItem(true, TETRIUM_DUST, TETRIUM_NUGGET));
    public static final RegistryObject<Item> CRUSHED_DIRTY_ILLYRIUM = ITEMS.register("crushed_dirty_illyrium",
            () -> new com.mrgregles.bsp_core.material.CrushedIngotItem(false, DIRTY_ILLYRIUM_DUST, DIRTY_ILLYRIUM_NUGGET));
    /** The base, tier-less blank made from Tetrium. Tier blanks are built on top of it. */
    public static final RegistryObject<Item> SHATTER_BLANK = simple("shatter_blank");

    // --- Totem Mould: five pieces (the feet and arms are each needed twice), the core that becomes the orb, and the shell they are built from
    public static final Map<com.mrgregles.bsp_core.material.TotemMouldItem.Piece, RegistryObject<com.mrgregles.bsp_core.material.TotemMouldItem>> MOULDS =
            new EnumMap<>(com.mrgregles.bsp_core.material.TotemMouldItem.Piece.class);

    static {
        for (var piece : com.mrgregles.bsp_core.material.TotemMouldItem.Piece.values()) {
            MOULDS.put(piece, ITEMS.register(piece.id(), () -> new com.mrgregles.bsp_core.material.TotemMouldItem(piece)));
        }
    }

    public static final RegistryObject<Item> MOULD_SHELL = ITEMS.register("mould_shell", () -> new Item(new Item.Properties().rarity(net.minecraft.world.item.Rarity.UNCOMMON)));
    /** Used up by every pour: it becomes the forged totem's orb. */
    public static final RegistryObject<Item> TOTEM_CORE = ITEMS.register("totem_core", () -> new Item(new Item.Properties().stacksTo(16).rarity(net.minecraft.world.item.Rarity.EPIC)) {
        @Override
        public void appendHoverText(net.minecraft.world.item.ItemStack stack, @javax.annotation.Nullable net.minecraft.world.level.Level level, List<net.minecraft.network.chat.Component> lines,
                                    net.minecraft.world.item.TooltipFlag flag) {
            lines.add(net.minecraft.network.chat.Component.translatable("tooltip.bsp_core.totem_core").withStyle(net.minecraft.ChatFormatting.GRAY));
        }
    });

    /** bsp_core:<tier>_filter */
    public static final Map<FilterItem.Tier, RegistryObject<FilterItem>> FILTERS = new EnumMap<>(FilterItem.Tier.class);
    /** Block items for the ores, in creative-tab order. */
    public static final List<RegistryObject<Item>> ORE_ITEMS = new ArrayList<>();

    static {
        for (FilterItem.Tier tier : FilterItem.Tier.values()) {
            FILTERS.put(tier, ITEMS.register(tier.name().toLowerCase() + "_filter", () -> new FilterItem(tier)));
        }
        for (RegistryObject<net.minecraft.world.level.block.Block> ore : List.of(ModBlocks.TETRIUM_ORE, ModBlocks.DEEPSLATE_TETRIUM_ORE,
                ModBlocks.ILLYRIUM_ORE, ModBlocks.DEEPSLATE_ILLYRIUM_ORE, ModBlocks.END_STONE_ILLYRIUM_ORE,
                ModBlocks.MAGNATITE_ORE, ModBlocks.DEEPSLATE_MAGNATITE_ORE)) {
            ORE_ITEMS.add(ITEMS.register(ore.getId().getPath(), () -> new net.minecraft.world.item.BlockItem(ore.get(), new Item.Properties())));
        }
        // what the ores drop when mined without Silk Touch; the machines take them like the ore blocks
        for (String raw : List.of("raw_tetrium", "raw_illyrium", "raw_magnatite")) {
            ORE_ITEMS.add(ITEMS.register(raw, () -> new Item(new Item.Properties())));
        }
    }

    /** Block items for the storage blocks, in creative-tab order. Not in ORE_ITEMS: the machines and their viewer pages leave them out. */
    public static final List<RegistryObject<Item>> STORAGE_ITEMS = new ArrayList<>();

    static {
        for (RegistryObject<net.minecraft.world.level.block.Block> block : ModBlocks.STORAGE_BLOCKS) {
            STORAGE_ITEMS.add(ITEMS.register(block.getId().getPath(), () -> new net.minecraft.world.item.BlockItem(block.get(), new Item.Properties())));
        }
    }

    public static final RegistryObject<Item> TETRIUM_CRUCIBLE = ITEMS.register("tetrium_crucible",
            () -> new net.minecraft.world.item.BlockItem(ModBlocks.TETRIUM_CRUCIBLE.get(), new Item.Properties()));
    public static final RegistryObject<Item> COMBINATION_FORGE = ITEMS.register("combination_forge",
            () -> new net.minecraft.world.item.BlockItem(ModBlocks.COMBINATION_FORGE.get(), new Item.Properties()));

    /** bsp_core:rf_upgrade_mk1..3 (Flux Coil, Power Cell, Induction Core), index 0 = Mk I */
    public static final List<RegistryObject<com.mrgregles.bsp_core.material.RfUpgradeItem>> RF_UPGRADES = new ArrayList<>();

    static {
        for (int mark = 1; mark <= 3; mark++) {
            final int m = mark;
            RF_UPGRADES.add(ITEMS.register("rf_upgrade_mk" + m, () -> new com.mrgregles.bsp_core.material.RfUpgradeItem(m)));
        }
    }

    public static final RegistryObject<com.mrgregles.bsp_core.compass.TotemCompassItem> TOTEM_COMPASS =
            ITEMS.register("totem_compass", com.mrgregles.bsp_core.compass.TotemCompassItem::new);

    /** Controllers and structural parts of the multiblocks: the Illyrium Crucible and Refinery, the Magnetic Centrifuge, the Totem Forge. */
    public static final List<RegistryObject<Item>> MULTIBLOCK_ITEMS = new ArrayList<>();

    static {
        for (var block : List.of(ModBlocks.ILLYRIUM_CRUCIBLE, ModBlocks.ILLYRIUM_REFINERY, ModBlocks.ILLYRIUM_CASING, ModBlocks.ILLYRIUM_GLASS,
                ModBlocks.ILLYRIUM_CORE, ModBlocks.LAVA_PYLON, ModBlocks.REFINERY_PUMP, ModBlocks.ITEM_HATCH, ModBlocks.PLASMA_PORT,
                ModBlocks.MAGNETIC_CENTRIFUGE, ModBlocks.CENTRIFUGE_CASING, ModBlocks.CENTRIFUGE_ROTOR, ModBlocks.CENTRIFUGE_POWER_PORT,
                ModBlocks.TOTEM_FORGE, ModBlocks.METAL_INTAKE, ModBlocks.FORGE_HEARTH, ModBlocks.MELT_TANK, ModBlocks.POUR_HEAD, ModBlocks.FORGE_CAP)) {
            MULTIBLOCK_ITEMS.add(ITEMS.register(block.getId().getPath(), () -> new net.minecraft.world.item.BlockItem(block.get(), new Item.Properties())));
        }
    }

    private static RegistryObject<Item> simple(String name) {
        return ITEMS.register(name, () -> new Item(new Item.Properties()));
    }

    /** Machine components: crafted parts that the machine blocks are built from. Order = creative tab order. */
    public static final Map<String, RegistryObject<Item>> COMPONENTS = new java.util.LinkedHashMap<>();

    static {
        for (String name : List.of("slag_brick", "tetrium_plate", "machine_chassis", "tetrium_coil", "drive_motor", "circuit_substrate", "basic_control_circuit",
                "crucible_control_circuit", "refinery_control_circuit", "mint_control_circuit", "thermal_lining", "conveyor_belt", "press_die",
                "resonance_crystal", "illyrium_processor", "dimensional_core", "teleport_core")) {
            COMPONENTS.put(name, simple(name));
        }
    }

    /** Pressed from a Tetrium Ingot in the Combination Forge. */
    public static final RegistryObject<Item> TETRIUM_PLATE = COMPONENTS.get("tetrium_plate");
    public static final RegistryObject<Item> RESONANCE_CRYSTAL = COMPONENTS.get("resonance_crystal");
    /** The Rift Chest's and the relocation machine's crafting parts (vault note "Team Chest and Relocation - Plan", task EC-2). */
    public static final RegistryObject<Item> DIMENSIONAL_CORE = COMPONENTS.get("dimensional_core"), TELEPORT_CORE = COMPONENTS.get("teleport_core");

    public static final RegistryObject<Item> ADMIN_RACK = ITEMS.register("admin_rack",
            () -> new net.minecraft.world.item.BlockItem(ModBlocks.ADMIN_RACK.get(), new Item.Properties().rarity(net.minecraft.world.item.Rarity.EPIC)));

    public static final RegistryObject<Item> ANTI_TOTEM = ITEMS.register("anti_totem",
            () -> new com.mrgregles.bsp_core.zone.AntiTotemBlockItem(ModBlocks.ANTI_TOTEM.get()));

    public static final RegistryObject<Item> DECOY_TOTEM = ITEMS.register("decoy_totem", () -> new com.mrgregles.bsp_core.decoy.DecoyTotemBlockItem(ModBlocks.DECOY_TOTEM.get()));
    public static final RegistryObject<Item> DEMO_TOTEM = ITEMS.register("demo_totem", () -> new com.mrgregles.bsp_core.demo.DemoTotemBlockItem(ModBlocks.DEMO_TOTEM.get()));
    public static final RegistryObject<Item> DECOY_POWER_BASE = ITEMS.register("decoy_power_base",
            () -> new net.minecraft.world.item.BlockItem(ModBlocks.DECOY_POWER_BASE.get(), new Item.Properties()));
    /** Machine tracking: tags machines for the Holo Grid (vault note "Machine Tracking - Brief"). */
    public static final RegistryObject<Item> MACHINE_TAGGER = ITEMS.register("machine_tagger", com.mrgregles.bsp_core.tracking.MachineTaggerItem::new);
    public static final RegistryObject<Item> REMOTE_TRANSMITTER = ITEMS.register("remote_transmitter",
            () -> new com.mrgregles.bsp_core.tracking.RemoteTransmitterBlockItem(ModBlocks.REMOTE_TRANSMITTER.get()));
    /** Adds range to a Remote Control Transmitter; three slots of a stack each. */
    public static final RegistryObject<Item> RANGE_CARD = ITEMS.register("range_card", () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> COMPASS_TUNER = ITEMS.register("compass_tuner",
            () -> new com.mrgregles.bsp_core.compass.CompassTunerBlockItem(ModBlocks.COMPASS_TUNER.get()));
    /** What a wither skeleton's bones become when it dies in a Plasma Tank Mob Chamber, so its power (Wither) stays apart from a bone's (Growth). */
    public static final RegistryObject<Item> WITHER_BONE = ITEMS.register("wither_bone", () -> new Item(new Item.Properties()));
    /** The hard-to-make heart of a Decoy Totem: Charged Magnatite around an Illyrium Processor. */
    public static final RegistryObject<Item> MAGNET_CORE = ITEMS.register("magnet_core", () -> new Item(new Item.Properties().rarity(net.minecraft.world.item.Rarity.RARE)));
    /** The parts that go into a Decoy Totem's sockets, in tree order. */
    public static final Map<com.mrgregles.bsp_core.decoy.DecoyUpgradeItem.Kind, RegistryObject<Item>> DECOY_UPGRADES = new EnumMap<>(com.mrgregles.bsp_core.decoy.DecoyUpgradeItem.Kind.class);

    static {
        for (var kind : com.mrgregles.bsp_core.decoy.DecoyUpgradeItem.Kind.values()) {
            DECOY_UPGRADES.put(kind, ITEMS.register(kind.id, () -> new com.mrgregles.bsp_core.decoy.DecoyUpgradeItem(kind)));
        }
    }

    /** The plasma chain: extractor, interface, repeater, projector, the four cables and the Channel Expander, in creative-tab order. */
    public static final List<RegistryObject<Item>> PROJECTOR_ITEMS = new ArrayList<>();
    public static final RegistryObject<Item> CHANNEL_EXPANDER, LINK_CARD, LINK_EXPANDER;

    static {
        List<RegistryObject<net.minecraft.world.level.block.Block>> blocks = new ArrayList<>(List.of(ModBlocks.PLASMA_EXTRACTOR, ModBlocks.PLASMA_INTERFACE, ModBlocks.PLASMA_REPEATER, ModBlocks.PLASMA_VALVE, ModBlocks.PROJECTOR_BASE, ModBlocks.TOTEM_PROJECTOR, ModBlocks.TANK_CASING, ModBlocks.TANK_GLASS, ModBlocks.TANK_PORT, ModBlocks.SPAWN_GRATE, ModBlocks.TANK_EXTRACTOR, ModBlocks.TETRIUM_GLASS, ModBlocks.PLASMA_INJECTOR));
        blocks.addAll(ModBlocks.TOTEM_CABLES.values());
        blocks.addAll(ModBlocks.COLOURED_CABLES);
        for (var block : blocks) {
            PROJECTOR_ITEMS.add(ITEMS.register(block.getId().getPath(), () -> new net.minecraft.world.item.BlockItem(block.get(), new Item.Properties())));
        }
        CHANNEL_EXPANDER = ITEMS.register("channel_expander", com.mrgregles.bsp_core.plasma.ChannelExpanderItem::new);
        PROJECTOR_ITEMS.add(CHANNEL_EXPANDER);
        PROJECTOR_ITEMS.add(ITEMS.register("battery_charger", () -> new net.minecraft.world.item.BlockItem(ModBlocks.BATTERY_CHARGER.get(), new Item.Properties())));
        for (var battery : ModBlocks.PLASMA_BATTERIES) {
            PROJECTOR_ITEMS.add(ITEMS.register(battery.getId().getPath(), () -> new com.mrgregles.bsp_core.plasma.PlasmaBatteryBlock.Item(battery.get())));
        }
        for (int tier = 0; tier < 3; tier++) {
            int t = tier;
            PROJECTOR_ITEMS.add(ITEMS.register("power_cell_" + (tier + 1), () -> new com.mrgregles.bsp_core.plasma.PowerCellItem(t)));
        }
        PROJECTOR_ITEMS.add(ITEMS.register("wave_emitter", com.mrgregles.bsp_core.plasma.WaveEmitterItem::new));
        PROJECTOR_ITEMS.add(ITEMS.register("wrench", com.mrgregles.bsp_core.plasma.WrenchItem::new));
        PROJECTOR_ITEMS.add(ITEMS.register("plasma_network_scanner", com.mrgregles.bsp_core.plasma.PlasmaScannerItem::new));
        for (var block : List.of(ModBlocks.ACCELERATOR_INTAKE, ModBlocks.ACCELERATOR_FRAME, ModBlocks.DECELERATOR_CORE, ModBlocks.DECELERATOR_PORT)) {
            PROJECTOR_ITEMS.add(ITEMS.register(block.getId().getPath(), () -> new net.minecraft.world.item.BlockItem(block.get(), new Item.Properties())));
        }
        LINK_CARD = ITEMS.register("link_card", com.mrgregles.bsp_core.link.LinkCardItem::new);
        LINK_EXPANDER = ITEMS.register("link_expander", com.mrgregles.bsp_core.link.LinkExpanderItem::new);
        PROJECTOR_ITEMS.add(LINK_CARD);
        PROJECTOR_ITEMS.add(LINK_EXPANDER);
    }

    public static final RegistryObject<Item> CHARGED_RESONANCE_CRYSTAL = ITEMS.register("charged_resonance_crystal", () -> new Item(new Item.Properties()));

    public static final RegistryObject<Item> COIN_VAULT = ITEMS.register("coin_vault",
            () -> new com.mrgregles.bsp_core.vault.CoinVaultBlockItem(ModBlocks.COIN_VAULT.get(), new Item.Properties()));
    public static final RegistryObject<Item> LEAD_LINED_CHEST = ITEMS.register("lead_lined_chest",
            () -> new net.minecraft.world.item.BlockItem(ModBlocks.LEAD_LINED_CHEST.get(), new Item.Properties()));

    /** The Rift Chest and its Slot Upgrades (vault note "Team Ender Chest - Brief"). */
    public static final RegistryObject<Item> RIFT_CHEST = ITEMS.register("rift_chest",
            () -> new net.minecraft.world.item.BlockItem(ModBlocks.RIFT_CHEST.get(), new Item.Properties().rarity(net.minecraft.world.item.Rarity.RARE)));
    public static final List<RegistryObject<Item>> RIFT_SLOT_UPGRADES = riftUpgrades("slot", com.mrgregles.bsp_core.riftchest.RiftUpgrades.Line.SLOTS),
            RIFT_TANK_UPGRADES = riftUpgrades("tank", com.mrgregles.bsp_core.riftchest.RiftUpgrades.Line.TANKS),
            RIFT_CAPACITY_UPGRADES = riftUpgrades("capacity", com.mrgregles.bsp_core.riftchest.RiftUpgrades.Line.CAPACITY);

    private static List<RegistryObject<Item>> riftUpgrades(String name, com.mrgregles.bsp_core.riftchest.RiftUpgrades.Line line) {
        return List.of(1, 2, 3).stream().map(tier -> ITEMS.register("rift_" + name + "_upgrade_" + tier,
                () -> (Item) new com.mrgregles.bsp_core.riftchest.RiftUpgrades.Upgrade(line, tier))).toList();
    }
    public static final RegistryObject<Item> RIFT_ITEM_ADAPTER = ITEMS.register("rift_item_adapter",
            () -> new com.mrgregles.bsp_core.riftchest.RiftPorts.Adapter(com.mrgregles.bsp_core.riftchest.RiftPorts.Kind.ITEM));
    public static final RegistryObject<Item> RIFT_FLUID_ADAPTER = ITEMS.register("rift_fluid_adapter",
            () -> new com.mrgregles.bsp_core.riftchest.RiftPorts.Adapter(com.mrgregles.bsp_core.riftchest.RiftPorts.Kind.FLUID));
    public static final RegistryObject<Item> RADIATION_SHIELDING_PANEL = ITEMS.register("radiation_shielding_panel",
            () -> com.mrgregles.bsp_core.shield.ShieldItems.block(ModBlocks.RADIATION_SHIELDING_PANEL.get()));
    public static final RegistryObject<Item> RADIATION_SHIELDING_WINDOW = ITEMS.register("radiation_shielding_window",
            () -> com.mrgregles.bsp_core.shield.ShieldItems.block(ModBlocks.RADIATION_SHIELDING_WINDOW.get()));
    public static final RegistryObject<Item> RADIATION_SHIELDING_DOOR = ITEMS.register("radiation_shielding_door",
            () -> com.mrgregles.bsp_core.shield.ShieldItems.door(ModBlocks.RADIATION_SHIELDING_DOOR.get()));
    public static final RegistryObject<Item> TOTEM_RADIATION_COATING = ITEMS.register("totem_radiation_coating",
            () -> new com.mrgregles.bsp_core.shield.TotemCoatingItem(new Item.Properties()));

    public static final RegistryObject<Item> SCORE_SCREEN = ITEMS.register("score_screen",
            () -> new com.mrgregles.bsp_core.admin.AdminBlockItem(ModBlocks.SCORE_SCREEN.get()));
    public static final RegistryObject<Item> PORTABLE_BANKER = ITEMS.register("portable_banker", com.mrgregles.bsp_core.bank.PortableBankerItem::new);
    /** A store credit ticket; given by admins ({@code /give ...{Kind:"<id>"}}, {@code /bsp credit give}), never crafted. */
    public static final RegistryObject<Item> STORE_CREDIT = ITEMS.register("store_credit", com.mrgregles.bsp_core.credit.StoreCreditItem::new);
    public static final RegistryObject<Item> BANK_ATM = ITEMS.register("bank_atm",
            () -> new com.mrgregles.bsp_core.admin.AdminBlockItem(ModBlocks.BANK_ATM.get()));
    public static final RegistryObject<Item> RAID_KIT_SHOP = ITEMS.register("raid_kit_shop",
            () -> new com.mrgregles.bsp_core.admin.AdminBlockItem(ModBlocks.RAID_KIT_SHOP.get()));
    public static final RegistryObject<Item> TRADE_POST = ITEMS.register("trade_post",
            () -> new com.mrgregles.bsp_core.admin.AdminBlockItem(ModBlocks.TRADE_POST.get()));
    /** Players craft it (2 dark oak logs, 3 dark oak slabs, 2 glass panes, a Basic Control Circuit and a gold ingot) and place it in their bases. */
    public static final RegistryObject<Item> BOUNTY_BOARD = ITEMS.register("bounty_board",
            () -> new net.minecraft.world.item.BlockItem(ModBlocks.BOUNTY_BOARD.get(), new Item.Properties()));
    public static final RegistryObject<Item> SAFETY_DEPOSIT_BOX = ITEMS.register("safety_deposit_box",
            () -> new com.mrgregles.bsp_core.admin.AdminBlockItem(ModBlocks.SAFETY_DEPOSIT_BOX.get()));
    public static final RegistryObject<Item> VENDOR_POST = ITEMS.register("vendor_post",
            () -> new com.mrgregles.bsp_core.admin.AdminBlockItem(ModBlocks.VENDOR_POST.get()));
    public static final RegistryObject<Item> STALL_DISPLAY = ITEMS.register("stall_display",
            () -> new com.mrgregles.bsp_core.admin.AdminBlockItem(ModBlocks.STALL_DISPLAY.get()));
    public static final RegistryObject<Item> MARKET_STALL = ITEMS.register("market_stall",
            () -> new com.mrgregles.bsp_core.admin.AdminBlockItem(ModBlocks.MARKET_STALL.get()));
    public static final RegistryObject<Item> LAND_OFFICE = ITEMS.register("land_office",
            () -> new com.mrgregles.bsp_core.admin.AdminBlockItem(ModBlocks.LAND_OFFICE.get()));

    /** The blocks a factory slice is built from, and the Motivator that goes on top. */
    public static final List<RegistryObject<Item>> FACTORY_ITEMS = new ArrayList<>();

    static {
        for (var block : List.of(ModBlocks.FACTORY_FRAME, ModBlocks.FACTORY_PRESS, ModBlocks.FACTORY_BLANK_HATCH, ModBlocks.FACTORY_POWER_PORT, ModBlocks.FACTORY_MOTIVATOR)) {
            FACTORY_ITEMS.add(ITEMS.register(block.getId().getPath(), () -> new net.minecraft.world.item.BlockItem(block.get(), new Item.Properties())));
        }
    }

    public static final RegistryObject<CoinFactoryBlockItem> COIN_FACTORY =
            ITEMS.register("shatter_coin_factory", () -> new CoinFactoryBlockItem(ModBlocks.COIN_FACTORY.get()));

    /** The Base Teleporter's parts (RL-6), in creative-tab order. */
    public static final List<RegistryObject<Item>> RELOCATION_ITEMS = new ArrayList<>();

    static {
        for (var block : ModBlocks.RELOCATION_BLOCKS) {
            RELOCATION_ITEMS.add(ITEMS.register(block.getId().getPath(), () -> new net.minecraft.world.item.BlockItem(block.get(), new Item.Properties())));
        }
    }

    /** The Upgrade Bay's glass chips (RL-6; what they do is RL-9). */
    public static final List<RegistryObject<Item>> UPGRADE_CHIPS = List.of(
            ITEMS.register("range_upgrade", () -> new com.mrgregles.bsp_core.relocation.machine.UpgradeChipItem(com.mrgregles.bsp_core.relocation.machine.UpgradeChipItem.Family.RANGE, 1)),
            ITEMS.register("overwrite_upgrade", () -> new com.mrgregles.bsp_core.relocation.machine.UpgradeChipItem(com.mrgregles.bsp_core.relocation.machine.UpgradeChipItem.Family.OVERWRITE, 1)),
            ITEMS.register("allegiance_filter", () -> new com.mrgregles.bsp_core.relocation.machine.UpgradeChipItem(com.mrgregles.bsp_core.relocation.machine.UpgradeChipItem.Family.ALLEGIANCE, 1)),
            ITEMS.register("shock_dampener_1", () -> new com.mrgregles.bsp_core.relocation.machine.UpgradeChipItem(com.mrgregles.bsp_core.relocation.machine.UpgradeChipItem.Family.SHOCK, 1)),
            ITEMS.register("shock_dampener_2", () -> new com.mrgregles.bsp_core.relocation.machine.UpgradeChipItem(com.mrgregles.bsp_core.relocation.machine.UpgradeChipItem.Family.SHOCK, 2)),
            ITEMS.register("shock_dampener_3", () -> new com.mrgregles.bsp_core.relocation.machine.UpgradeChipItem(com.mrgregles.bsp_core.relocation.machine.UpgradeChipItem.Family.SHOCK, 3)));

    private ModItems() {}
}
