package com.mrgregles.bsp_core.client;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.registry.ModBlockEntities;
import com.mrgregles.bsp_core.registry.ModEntities;
import com.mrgregles.bsp_core.registry.ModMenus;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/** Client-only registrations. Never referenced from common code. */
@Mod.EventBusSubscriber(modid = BSPCore.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientSetup {
    private ClientSetup() {}

    /** The Totem Compass's range levels as pips on its icon in a slot ({@link CompassPips}). */
    @SubscribeEvent
    public static void onRegisterParticles(net.minecraftforge.client.event.RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(com.mrgregles.bsp_core.registry.ModParticles.LEADER_SPARK.get(), LeaderSparkParticle.Provider::new);
    }

    @SubscribeEvent
    public static void onRegisterItemDecorations(net.minecraftforge.client.event.RegisterItemDecorationsEvent event) {
        event.register(com.mrgregles.bsp_core.registry.ModItems.TOTEM_COMPASS.get(), new CompassPips());
    }

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            ClientMarket.register();
            ClientOrders.register();
            ClientBounties.register();
            ClientLottery.register();
            ClientVips.register();
            MenuScreens.register(ModMenus.SHATTER_TOTEM.get(), ShatterTotemScreen::new);
            MenuScreens.register(ModMenus.TRADE_POST.get(), TradePostScreen::new);
            MenuScreens.register(ModMenus.TRADE.get(), TradeScreen::new);
            MenuScreens.register(ModMenus.TOTEM_UPGRADES.get(), TotemUpgradeScreen::new);
            MenuScreens.register(ModMenus.COIN_FACTORY.get(), CoinFactoryScreen::new);
            MenuScreens.register(ModMenus.MACHINE.get(), MachineScreen::new);
            MenuScreens.register(ModMenus.TOTEM_FORGE.get(), TotemForgeScreen::new);
            MenuScreens.register(ModMenus.TOTEM_COMPASS.get(), TotemCompassScreen::new);
            MenuScreens.register(ModMenus.COIN_VAULT.get(), CoinVaultScreen::new);
            MenuScreens.register(ModMenus.LEAD_LINED_CHEST.get(), LeadLinedChestScreen::new);
            MenuScreens.register(ModMenus.RIFT_CHEST.get(), RiftChestScreen::new);
            MenuScreens.register(ModMenus.RIFT_FILTER.get(), RiftFilterScreen::new);
            MenuScreens.register(ModMenus.DECOY.get(), DecoyScreen::new);
            MenuScreens.register(ModMenus.COMPASS_TUNER.get(), CompassTunerScreen::new);
            MenuScreens.register(ModMenus.REMOTE_TRANSMITTER.get(), com.mrgregles.bsp_core.client.tracking.TransmitterScreen::new);
            MenuScreens.register(ModMenus.SEASON_REWARDS.get(), SeasonRewardsScreen::new);
            MenuScreens.register(ModMenus.BATTERY_CHARGER.get(), BatteryChargerScreen::new);
            MenuScreens.register(ModMenus.WAVE_EMITTER.get(), WaveEmitterScreen::new);
            MenuScreens.register(ModMenus.BANK.get(), BankScreen::new);
            MenuScreens.register(ModMenus.DEPOSIT_BOX.get(), DepositBoxScreen::new);
            MenuScreens.register(ModMenus.SHOP.get(), ShopScreen::new);
            MenuScreens.register(ModMenus.SELL_HERE.get(), SellHereScreen::new);
            MenuScreens.register(ModMenus.SHOP_CONFIG.get(), ShopConfigScreen::new);
            MenuScreens.register(ModMenus.VENDOR.get(), VendorScreen::new);
            MenuScreens.register(ModMenus.STALL_DISPLAY.get(), StallDisplayScreen::new);
            MenuScreens.register(ModMenus.LAND_OFFICE.get(), LandOfficeScreen::new);
            MenuScreens.register(ModMenus.SHOP_LIST.get(), ShopListScreen::new);
            // needle angle, exactly as the vanilla compass does it, aimed at the position the server wrote into the stack;
            // with a rival's radiation felt but nothing in reach, a steady slow turn instead of the vanilla wobble
            var needle = new net.minecraft.client.renderer.item.CompassItemPropertyFunction((level, stack, entity) -> com.mrgregles.bsp_core.compass.TotemCompassItem.target(stack));
            net.minecraft.client.renderer.item.ItemProperties.register(com.mrgregles.bsp_core.registry.ModItems.TOTEM_COMPASS.get(),
                    new net.minecraft.resources.ResourceLocation("angle"),
                    (net.minecraft.client.renderer.item.ClampedItemPropertyFunction) (stack, level, entity, seed) -> {
                        if (com.mrgregles.bsp_core.compass.TotemCompassItem.radiationDetected(stack)) {
                            var world = level != null ? level : entity != null ? entity.level() : net.minecraft.client.Minecraft.getInstance().level;
                            long t = world != null ? world.getGameTime() : 0L;
                            return (t % CompassRadiationHud.TURN_TICKS) / (float) CompassRadiationHud.TURN_TICKS;
                        }
                        return needle.unclampedCall(stack, level, entity, seed);
                    });
            // a coated shielding panel, window or door shows its glaze in the inventory (the item models' overrides)
            for (var item : java.util.List.of(com.mrgregles.bsp_core.registry.ModItems.RADIATION_SHIELDING_PANEL.get(),
                    com.mrgregles.bsp_core.registry.ModItems.RADIATION_SHIELDING_WINDOW.get(), com.mrgregles.bsp_core.registry.ModItems.RADIATION_SHIELDING_DOOR.get())) {
                net.minecraft.client.renderer.item.ItemProperties.register(item, new net.minecraft.resources.ResourceLocation(com.mrgregles.bsp_core.BSPCore.MODID, "coated"),
                        (stack, level, entity, seed) -> com.mrgregles.bsp_core.shield.TotemCoating.coated(stack) ? 1f : 0f);
            }
            // a store credit ticket's C or D mark (the model's overrides pick the overlay)
            net.minecraft.client.renderer.item.ItemProperties.register(com.mrgregles.bsp_core.registry.ModItems.STORE_CREDIT.get(),
                    new net.minecraft.resources.ResourceLocation(com.mrgregles.bsp_core.BSPCore.MODID, "mark"),
                    (stack, level, entity, seed) -> com.mrgregles.bsp_core.credit.StoreCreditItem.mark(stack));
        });
    }

    /** A store credit ticket's body is tinted with its kind's colour. */
    @SubscribeEvent
    public static void onItemColours(net.minecraftforge.client.event.RegisterColorHandlersEvent.Item event) {
        event.register((stack, layer) -> layer == 0 ? com.mrgregles.bsp_core.credit.StoreCreditItem.tint(stack)
                : layer == 1 ? com.mrgregles.bsp_core.credit.StoreCreditItem.printTint(stack) : -1, com.mrgregles.bsp_core.registry.ModItems.STORE_CREDIT.get());
        event.register((stack, layer) -> layer == 0 ? PoolColors.PLAIN & 0xFFFFFF : -1, com.mrgregles.bsp_core.registry.ModBlocks.TANK_EXTRACTOR.get().asItem());
    }

    /** The Tank Extractor's sight glass (tint 0) glows in its pool's colour. */
    @SubscribeEvent
    public static void onBlockColours(net.minecraftforge.client.event.RegisterColorHandlersEvent.Block event) {
        event.register((state, level, pos, tint) -> tint == 0 && state.hasProperty(com.mrgregles.bsp_core.tank.TankExtractorBlock.POOL)
                ? PoolColors.ofPool(state.getValue(com.mrgregles.bsp_core.tank.TankExtractorBlock.POOL)) & 0xFFFFFF : -1, com.mrgregles.bsp_core.registry.ModBlocks.TANK_EXTRACTOR.get());
    }

    /** Radiation Shielding Panels and Windows join like connected-texture blocks: their baked models are wrapped (ShieldJoinedModel). */
    @SubscribeEvent
    public static void onModifyBaking(net.minecraftforge.client.event.ModelEvent.ModifyBakingResult event) {
        for (var entry : java.util.List.of(java.util.Map.entry(com.mrgregles.bsp_core.registry.ModBlocks.RADIATION_SHIELDING_PANEL.get(), false),
                java.util.Map.entry(com.mrgregles.bsp_core.registry.ModBlocks.RADIATION_SHIELDING_WINDOW.get(), true))) {
            String name = net.minecraftforge.registries.ForgeRegistries.BLOCKS.getKey(entry.getKey()).getPath();
            for (var state : entry.getKey().getStateDefinition().getPossibleStates()) {
                var location = net.minecraft.client.renderer.block.BlockModelShaper.stateToModelLocation(state);
                var model = event.getModels().get(location);
                if (model != null) {
                    event.getModels().put(location, new ShieldJoinedModel(model, name, entry.getValue()));
                }
            }
        }
    }

    /** The Base Teleporter's blocks are drawn in code (RL-13b1): each block state's and item's model is wrapped. */
    @SubscribeEvent(priority = net.minecraftforge.eventbus.api.EventPriority.LOW)
    public static void onModifyBakingRelocation(net.minecraftforge.client.event.ModelEvent.ModifyBakingResult event) {
        java.util.Map<net.minecraft.world.level.block.Block, java.util.function.BiConsumer<com.mrgregles.bsp_core.client.relocation.Geo, com.mrgregles.bsp_core.client.relocation.PartShapes.Joins>> shapes =
                com.mrgregles.bsp_core.client.relocation.RelocationShapes.byBlock();
        for (var entry : shapes.entrySet()) {
            var block = entry.getKey();
            for (var state : block.getStateDefinition().getPossibleStates()) {
                var location = net.minecraft.client.renderer.block.BlockModelShaper.stateToModelLocation(state);
                var model = event.getModels().get(location);
                if (model != null) {
                    event.getModels().put(location, new com.mrgregles.bsp_core.client.relocation.RelocationPartModel(model, entry.getValue(),
                            com.mrgregles.bsp_core.client.relocation.RelocationPartModel.halfOf(state)));
                }
            }
            var itemLocation = new net.minecraft.client.resources.model.ModelResourceLocation(net.minecraftforge.registries.ForgeRegistries.BLOCKS.getKey(block), "inventory");
            var itemModel = event.getModels().get(itemLocation);
            if (itemModel != null) {
                event.getModels().put(itemLocation, new com.mrgregles.bsp_core.client.relocation.RelocationPartModel(itemModel, entry.getValue(),
                        block instanceof com.mrgregles.bsp_core.relocation.machine.RelocationCoreBlock ? com.mrgregles.bsp_core.client.relocation.RelocationPartModel.Half.ITEM
                                : com.mrgregles.bsp_core.client.relocation.RelocationPartModel.Half.WHOLE, true));
            }
        }
    }

    /** Models no block state names, drawn by renderers: the Lead-Lined Chest's lids. */
    @SubscribeEvent
    public static void onRegisterModels(net.minecraftforge.client.event.ModelEvent.RegisterAdditional event) {
        event.register(LeadLinedChestRenderer.LID);
        event.register(LeadLinedChestRenderer.LID_LEFT);
        event.register(LeadLinedChestRenderer.LID_RIGHT);
        event.register(RiftChestRenderer.LID);
        event.register(RiftChestRenderer.PORT_ITEM);
        event.register(RiftChestRenderer.PORT_FLUID);
    }

    @SubscribeEvent
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntities.SHATTER_TOTEM_ITEM.get(), ShatterTotemItemRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.SHATTER_TOTEM.get(), ShatterTotemRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.COIN_FACTORY.get(), CoinFactoryRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.SCORE_SCREEN.get(), ScoreScreenRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.RELOCATION_CORE.get(), RelocationCoreRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.RELOCATION_ENERGY_CELL.get(), com.mrgregles.bsp_core.client.relocation.PartRenderers.Cell::new);
        event.registerBlockEntityRenderer(ModBlockEntities.RELOCATION_PLASMA_RESERVOIR.get(), com.mrgregles.bsp_core.client.relocation.PartRenderers.Reservoir::new);
        event.registerBlockEntityRenderer(ModBlockEntities.RELOCATION_INPUT_PORT.get(), com.mrgregles.bsp_core.client.relocation.PartRenderers.Port::new);
        event.registerBlockEntityRenderer(ModBlockEntities.UPGRADE_BAY.get(), com.mrgregles.bsp_core.client.relocation.PartRenderers.Bay::new);
        event.registerBlockEntityRenderer(ModBlockEntities.LANDING_BEACON.get(), com.mrgregles.bsp_core.client.relocation.PartRenderers.Beacon::new);
        event.registerBlockEntityRenderer(ModBlockEntities.RELOCATION_PART.get(), com.mrgregles.bsp_core.client.relocation.PartRenderers.Part::new);
        event.registerBlockEntityRenderer(ModBlockEntities.BOUNTY_BOARD.get(), BountyBoardRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.COIN_VAULT.get(), CoinVaultRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.LEAD_LINED_CHEST.get(), LeadLinedChestRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.RIFT_CHEST.get(), RiftChestRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.DECOY_TOTEM.get(), DecoyTotemRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.DEMO_TOTEM.get(), DemoTotemRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.COMPASS_TUNER.get(), CompassTunerRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.REMOTE_TRANSMITTER.get(), com.mrgregles.bsp_core.client.tracking.TransmitterRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.TOTEM_PROJECTOR.get(), TotemProjectorRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.PLASMA_CABLE.get(), PlasmaCableRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.PLASMA_REPEATER.get(), PlasmaRepeaterRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.PLASMA_VALVE.get(), PlasmaValveRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.TANK_PART.get(), TankRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.TANK_PORT.get(), TankRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.BATTERY_CHARGER.get(), BatteryChargerRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.PLASMA_INJECTOR.get(), PlasmaInjectorRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.PLASMA_INTERFACE.get(), PlasmaInterfaceRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.PROJECTOR_BASE.get(), ProjectorBaseRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.ANTI_TOTEM.get(), AntiTotemRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.BANK_ATM.get(), BankAtmRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.RAID_KIT_SHOP.get(), RaidShopRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.TRADE_POST.get(), TradePostRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.SAFETY_DEPOSIT_BOX.get(), SafetyDepositBoxRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.VENDOR_POST.get(), VendorPostRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.STALL_DISPLAY.get(), StallDisplayRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.MARKET_STALL.get(), MarketStallRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.LAND_OFFICE.get(), LandOfficeRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.ACCELERATOR.get(), AcceleratorRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.DECELERATOR_CORE.get(), DeceleratorRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.TETRIUM_CRUCIBLE.get(), TetriumCrucibleRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.COMBINATION_FORGE.get(), CombinationForgeRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.ILLYRIUM_CRUCIBLE.get(), IllyriumCrucibleRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.ILLYRIUM_REFINERY.get(), IllyriumRefineryRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.MAGNETIC_CENTRIFUGE.get(), MagneticCentrifugeRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.TOTEM_FORGE.get(), TotemForgeRenderer::new);
    }

    @SubscribeEvent
    public static void onRegisterOverlays(RegisterGuiOverlaysEvent event) {
        event.registerAboveAll("steal_timer", StealHudOverlay.INSTANCE);
        event.registerAboveAll("recall_offer", RecallHud.INSTANCE);
        event.registerAboveAll("xray_ring", XrayClient.INSTANCE);
        event.registerAboveAll("siege_ring", SiegeClient.INSTANCE);
        event.registerAboveAll("sentinel_strip", SentinelHud.INSTANCE);
        event.registerAboveAll("compass_radiation", CompassRadiationHud.INSTANCE);
        event.registerAboveAll("wrench_ends", WrenchHud.INSTANCE);
        // the team prompt cards are drawn after every layer, from PromptHud's own RenderGuiEvent.Post handler, so a minimap cannot cover them
        event.registerAboveAll("team_chat_badge", TeamChatBadge.INSTANCE);
        event.registerAboveAll("credit_notice", CreditNoticeHud.INSTANCE); // the store credit stamp
        event.registerAboveAll("naughty", NaughtyHud.INSTANCE); // last: drawn over every other layer
    }
}
