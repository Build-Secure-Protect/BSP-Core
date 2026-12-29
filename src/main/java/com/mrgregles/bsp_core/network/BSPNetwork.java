package com.mrgregles.bsp_core.network;

import com.mrgregles.bsp_core.BSPCore;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

public final class BSPNetwork {
    /**
     * Raised whenever a packet's layout changes, so a client and server that do not match are told at login instead of a
     * screen failing later. 2: the admin panel's network fields and the team screen's candidate servers. 3: the admin
     * panel's score split (totem points and the part set by hand). 4: buy orders (the Trade Post's orders view, the Trade Post
     * keys for orders, the Wanted board's summary). 7: kit conditions on the kit cards and the steal-back screen ({@link NaughtyPacket}).
     * 8: the Land Office's block position and admin flag (Region Guard's plot lists per office).
     * 9: the Coin Factory screen's synced values carry each lane's press speed factor with Overclock.
     * 10: store credit on the shop and Land Office screens ({@link CreditStripPacket}, {@link CreditTogglePacket}) its stamp ({@link CreditNoticePacket}) and the admin panel's CREDIT tab ({@link CreditAdminPacket}, {@link CreditTicketsPacket}, {@link CreditAdminActionPacket}).
     * 11: the Coin Vault screen's synced values carry the waiting vault prize rolls; the admin panel's VAULT tab ({@link VaultPrizeAdminPacket}, {@link VaultPrizeEditPacket}).
     * 15: the Bounty Board: the bounty summary every client gets ({@link BountySummaryPacket}) and the bounty screens' packets.
     * 12: the Totem Compass screen syncs its range levels and whether tracking found no rival in reach; the admin panel's RADIATION
     *     tab ({@link RadiationAdminPacket}, {@link RadiationEditPacket}); the Coin Factory screen's synced values carry the owner's
     *     team factory limit and team size, and a lane's re-press flag; the carried totem's upgrade screen syncs the team surcharge.
     * 16: the Compass Tuner (its block, block entity data and screen); the Totem Compass screen's buy buttons (6 to 8) are gone and
     *     its synced value 4 carries the tune state instead of the upgrade price.
     * 17: Plasma Batteries hold no Anchor, so the Battery Charger screen's synced values are one power row shorter; the chunk
     *     view's NO_TOTEM flag.
     * 18: the chunk view's ANCHOR_STALE, ANCHOR_OUTSIDERS and ANCHOR_RECHOOSE flags.
     * 19: totem looks.
     * 20: the CREDIT tab's plot names carry the servers they are on.
     * 21: the VIPs board (VipListPacket; the Score Screen settings carry its texts and support link).
     * 22: machine tracking (TrackerSyncPacket, TrackerSnapshotPacket, TrackerWatchPacket, TrackerActionPacket).
     * 23: the deposit box's opening carries its prize drawer (places and seasons); the season prize screen's opening carries each
     *     place's LuckPerms group, and {@link SeasonGroupPacket} sets one.
     * 24: {@link RemoteLinkPacket}: a machine screen operated from the Holo Grid is locked without the transmitter's Inventory Link.
     * 25: the Workbench's shop list carries each shop's parent and switch.
     * 26: the admin panel's KITS tab sends back the kit's edit stamp with SAVE, and a save over a newer kit is refused.
     * 27: {@link TeamNoticePacket}: notes about the player's team and alliance go to the Team screen when it is open, otherwise to chat.
     * 28: raid kits (RG-C18): the Raid Kit Shop's screen ({@link RaidShopPacket}, {@link RaidShopActionPacket}) and the KITS tab's
     *     RAID KITS and PACKS lists ({@link RaidAdminPacket}, {@link RaidEditPacket}).
     * 29: {@link RiftLogPacket}: the Rift Chest's LOG view; {@link RiftTanksPacket}: its tank column.
     */
    private static final String PROTOCOL = "32";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(BSPCore.MODID, "main"), () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);

    private BSPNetwork() {}

    public static void register() {
        int id = 0;
        CHANNEL.messageBuilder(StealRequestPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(StealRequestPacket::encode).decoder(StealRequestPacket::decode)
                .consumerMainThread(StealRequestPacket::handle).add();
        CHANNEL.messageBuilder(UpgradeRequestPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(UpgradeRequestPacket::encode).decoder(UpgradeRequestPacket::decode)
                .consumerMainThread(UpgradeRequestPacket::handle).add();
        CHANNEL.messageBuilder(AdminTotemActionPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(AdminTotemActionPacket::encode).decoder(AdminTotemActionPacket::decode)
                .consumerMainThread(AdminTotemActionPacket::handle).add();
        CHANNEL.messageBuilder(PlacedUpgradeRequestPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(PlacedUpgradeRequestPacket::encode).decoder(PlacedUpgradeRequestPacket::decode)
                .consumerMainThread(PlacedUpgradeRequestPacket::handle).add();
        CHANNEL.messageBuilder(ScoreScreenOpenPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(ScoreScreenOpenPacket::encode).decoder(ScoreScreenOpenPacket::decode)
                .consumerMainThread(ScoreScreenOpenPacket::handle).add();
        CHANNEL.messageBuilder(ScoreScreenConfigPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(ScoreScreenConfigPacket::encode).decoder(ScoreScreenConfigPacket::decode)
                .consumerMainThread(ScoreScreenConfigPacket::handle).add();
        CHANNEL.messageBuilder(AdminDataPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(AdminDataPacket::encode).decoder(AdminDataPacket::decode)
                .consumerMainThread(AdminDataPacket::handle).add();
        CHANNEL.messageBuilder(AdminActionPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(AdminActionPacket::encode).decoder(AdminActionPacket::decode)
                .consumerMainThread(AdminActionPacket::handle).add();
        CHANNEL.messageBuilder(KitAdminPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(KitAdminPacket::encode).decoder(KitAdminPacket::decode)
                .consumerMainThread(KitAdminPacket::handle).add();
        CHANNEL.messageBuilder(KitEditPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(KitEditPacket::encode).decoder(KitEditPacket::decode)
                .consumerMainThread(KitEditPacket::handle).add();
        CHANNEL.messageBuilder(KitViewPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(KitViewPacket::encode).decoder(KitViewPacket::decode)
                .consumerMainThread(KitViewPacket::handle).add();
        CHANNEL.messageBuilder(KitActionPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(KitActionPacket::encode).decoder(KitActionPacket::decode)
                .consumerMainThread(KitActionPacket::handle).add();
        CHANNEL.messageBuilder(PrizeSyncPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(PrizeSyncPacket::encode).decoder(PrizeSyncPacket::decode)
                .consumerMainThread(PrizeSyncPacket::handle).add();
        CHANNEL.messageBuilder(ZoneOpenPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(ZoneOpenPacket::encode).decoder(ZoneOpenPacket::decode)
                .consumerMainThread(ZoneOpenPacket::handle).add();
        CHANNEL.messageBuilder(ZoneConfigPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(ZoneConfigPacket::encode).decoder(ZoneConfigPacket::decode)
                .consumerMainThread(ZoneConfigPacket::handle).add();
        CHANNEL.messageBuilder(DecoyFakeOpenPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(DecoyFakeOpenPacket::encode).decoder(DecoyFakeOpenPacket::decode)
                .consumerMainThread(DecoyFakeOpenPacket::handle).add();
        CHANNEL.messageBuilder(DecoyStealPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(DecoyStealPacket::encode).decoder(DecoyStealPacket::decode)
                .consumerMainThread(DecoyStealPacket::handle).add();
        CHANNEL.messageBuilder(VaultAccessPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(VaultAccessPacket::encode).decoder(VaultAccessPacket::decode)
                .consumerMainThread(VaultAccessPacket::handle).add();
        CHANNEL.messageBuilder(BankActionPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(BankActionPacket::encode).decoder(BankActionPacket::decode)
                .consumerMainThread(BankActionPacket::handle).add();
        CHANNEL.messageBuilder(BankDataPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(BankDataPacket::encode).decoder(BankDataPacket::decode)
                .consumerMainThread(BankDataPacket::handle).add();
        CHANNEL.messageBuilder(BankStatePacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(BankStatePacket::encode).decoder(BankStatePacket::decode)
                .consumerMainThread(BankStatePacket::handle).add();
        CHANNEL.messageBuilder(DepositBoxActionPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(DepositBoxActionPacket::encode).decoder(DepositBoxActionPacket::decode)
                .consumerMainThread(DepositBoxActionPacket::handle).add();
        CHANNEL.messageBuilder(ShopDataPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(ShopDataPacket::encode).decoder(ShopDataPacket::decode)
                .consumerMainThread(ShopDataPacket::handle).add();
        CHANNEL.messageBuilder(ShopActionPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(ShopActionPacket::encode).decoder(ShopActionPacket::decode)
                .consumerMainThread(ShopActionPacket::handle).add();
        CHANNEL.messageBuilder(ShopConfigDataPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(ShopConfigDataPacket::encode).decoder(ShopConfigDataPacket::decode)
                .consumerMainThread(ShopConfigDataPacket::handle).add();
        CHANNEL.messageBuilder(ShopConfigActionPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(ShopConfigActionPacket::encode).decoder(ShopConfigActionPacket::decode)
                .consumerMainThread(ShopConfigActionPacket::handle).add();
        CHANNEL.messageBuilder(VendorConfigPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(VendorConfigPacket::encode).decoder(VendorConfigPacket::decode)
                .consumerMainThread(VendorConfigPacket::handle).add();
        CHANNEL.messageBuilder(StallDisplayConfigPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(StallDisplayConfigPacket::encode).decoder(StallDisplayConfigPacket::decode)
                .consumerMainThread(StallDisplayConfigPacket::handle).add();
        CHANNEL.messageBuilder(LandOfficeDataPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(LandOfficeDataPacket::encode).decoder(LandOfficeDataPacket::decode)
                .consumerMainThread(LandOfficeDataPacket::handle).add();
        CHANNEL.messageBuilder(LandOfficeActionPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(LandOfficeActionPacket::encode).decoder(LandOfficeActionPacket::decode)
                .consumerMainThread(LandOfficeActionPacket::handle).add();
        CHANNEL.messageBuilder(VendorUsePacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(VendorUsePacket::encode).decoder(VendorUsePacket::decode)
                .consumerMainThread(VendorUsePacket::handle).add();
        CHANNEL.messageBuilder(OpenRemoteShopPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(OpenRemoteShopPacket::encode).decoder(OpenRemoteShopPacket::decode)
                .consumerMainThread(OpenRemoteShopPacket::handle).add();
        CHANNEL.messageBuilder(ScoreSyncPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(ScoreSyncPacket::encode).decoder(ScoreSyncPacket::decode)
                .consumerMainThread(ScoreSyncPacket::handle).add();
        CHANNEL.messageBuilder(ChunkViewPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(ChunkViewPacket::encode).decoder(ChunkViewPacket::decode)
                .consumerMainThread(ChunkViewPacket::handle).add();
        CHANNEL.messageBuilder(InterfaceViewPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(InterfaceViewPacket::encode).decoder(InterfaceViewPacket::decode)
                .consumerMainThread(InterfaceViewPacket::handle).add();
        CHANNEL.messageBuilder(SentinelPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(SentinelPacket::encode).decoder(SentinelPacket::decode)
                .consumerMainThread(SentinelPacket::handle).add();
        CHANNEL.messageBuilder(SiegePacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(SiegePacket::encode).decoder(SiegePacket::decode)
                .consumerMainThread(SiegePacket::handle).add();
        CHANNEL.messageBuilder(SiegeStatePacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(SiegeStatePacket::encode).decoder(SiegeStatePacket::decode)
                .consumerMainThread(SiegeStatePacket::handle).add();
        CHANNEL.messageBuilder(CloakRefreshPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(CloakRefreshPacket::encode).decoder(CloakRefreshPacket::decode)
                .consumerMainThread(CloakRefreshPacket::handle).add();
        CHANNEL.messageBuilder(CloakStatusPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(CloakStatusPacket::encode).decoder(CloakStatusPacket::decode)
                .consumerMainThread(CloakStatusPacket::handle).add();
        CHANNEL.messageBuilder(CloakBlindPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(CloakBlindPacket::encode).decoder(CloakBlindPacket::decode)
                .consumerMainThread(CloakBlindPacket::handle).add();
        CHANNEL.messageBuilder(RecallOfferPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(RecallOfferPacket::encode).decoder(RecallOfferPacket::decode)
                .consumerMainThread(RecallOfferPacket::handle).add();
        CHANNEL.messageBuilder(RecallAnswerPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(RecallAnswerPacket::encode).decoder(RecallAnswerPacket::decode)
                .consumerMainThread(RecallAnswerPacket::handle).add();
        CHANNEL.messageBuilder(TotemAccessPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(TotemAccessPacket::encode).decoder(TotemAccessPacket::decode)
                .consumerMainThread(TotemAccessPacket::handle).add();
        CHANNEL.messageBuilder(ChunkActionPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(ChunkActionPacket::encode).decoder(ChunkActionPacket::decode)
                .consumerMainThread(ChunkActionPacket::handle).add();
        CHANNEL.messageBuilder(StealStatusPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(StealStatusPacket::encode).decoder(StealStatusPacket::decode)
                .consumerMainThread(StealStatusPacket::handle).add();
        CHANNEL.messageBuilder(ValveViewPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(ValveViewPacket::encode).decoder(ValveViewPacket::decode)
                .consumerMainThread(ValveViewPacket::handle).add();
        CHANNEL.messageBuilder(TankViewPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(TankViewPacket::encode).decoder(TankViewPacket::decode)
                .consumerMainThread(TankViewPacket::handle).add();
        CHANNEL.messageBuilder(ValveSetPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(ValveSetPacket::encode).decoder(ValveSetPacket::decode)
                .consumerMainThread(ValveSetPacket::handle).add();
        CHANNEL.messageBuilder(LinkViewPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(LinkViewPacket::encode).decoder(LinkViewPacket::decode)
                .consumerMainThread(LinkViewPacket::handle).add();
        CHANNEL.messageBuilder(LinkActionPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(LinkActionPacket::encode).decoder(LinkActionPacket::decode)
                .consumerMainThread(LinkActionPacket::handle).add();
        CHANNEL.messageBuilder(TeamViewPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(TeamViewPacket::encode).decoder(TeamViewPacket::decode)
                .consumerMainThread(TeamViewPacket::handle).add();
        CHANNEL.messageBuilder(TeamActionPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(TeamActionPacket::encode).decoder(TeamActionPacket::decode)
                .consumerMainThread(TeamActionPacket::handle).add();
        CHANNEL.messageBuilder(TeamPromptPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(TeamPromptPacket::encode).decoder(TeamPromptPacket::decode)
                .consumerMainThread(TeamPromptPacket::handle).add();
        CHANNEL.messageBuilder(TeamChatPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(TeamChatPacket::encode).decoder(TeamChatPacket::decode)
                .consumerMainThread(TeamChatPacket::handle).add();
        CHANNEL.messageBuilder(DiscordActionPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(DiscordActionPacket::encode).decoder(DiscordActionPacket::decode)
                .consumerMainThread(DiscordActionPacket::handle).add();
        CHANNEL.messageBuilder(DiscordStatusPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(DiscordStatusPacket::encode).decoder(DiscordStatusPacket::decode)
                .consumerMainThread(DiscordStatusPacket::handle).add();
        CHANNEL.messageBuilder(ShopSearchPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(ShopSearchPacket::encode).decoder(ShopSearchPacket::decode)
                .consumerMainThread(ShopSearchPacket::handle).add();
        CHANNEL.messageBuilder(ShopTreePacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(ShopTreePacket::encode).decoder(ShopTreePacket::decode)
                .consumerMainThread(ShopTreePacket::handle).add();
        CHANNEL.messageBuilder(TradePostActionPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(TradePostActionPacket::encode).decoder(TradePostActionPacket::decode)
                .consumerMainThread(TradePostActionPacket::handle).add();
        CHANNEL.messageBuilder(TradePostDataPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(TradePostDataPacket::encode).decoder(TradePostDataPacket::decode)
                .consumerMainThread(TradePostDataPacket::handle).add();
        CHANNEL.messageBuilder(TradeActionPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(TradeActionPacket::encode).decoder(TradeActionPacket::decode)
                .consumerMainThread(TradeActionPacket::handle).add();
        CHANNEL.messageBuilder(TradeStatePacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(TradeStatePacket::encode).decoder(TradeStatePacket::decode)
                .consumerMainThread(TradeStatePacket::handle).add();
        CHANNEL.messageBuilder(TradePostLotPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(TradePostLotPacket::encode).decoder(TradePostLotPacket::decode)
                .consumerMainThread(TradePostLotPacket::handle).add();
        CHANNEL.messageBuilder(MarketSummaryPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(MarketSummaryPacket::encode).decoder(MarketSummaryPacket::decode)
                .consumerMainThread(MarketSummaryPacket::handle).add();
        CHANNEL.messageBuilder(TradePostOrdersPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(TradePostOrdersPacket::encode).decoder(TradePostOrdersPacket::decode)
                .consumerMainThread(TradePostOrdersPacket::handle).add();
        CHANNEL.messageBuilder(OrderSummaryPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(OrderSummaryPacket::encode).decoder(OrderSummaryPacket::decode)
                .consumerMainThread(OrderSummaryPacket::handle).add();
        CHANNEL.messageBuilder(LotteryAdminPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(LotteryAdminPacket::encode).decoder(LotteryAdminPacket::decode)
                .consumerMainThread(LotteryAdminPacket::handle).add();
        CHANNEL.messageBuilder(LotteryAdminActionPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(LotteryAdminActionPacket::encode).decoder(LotteryAdminActionPacket::decode)
                .consumerMainThread(LotteryAdminActionPacket::handle).add();
        CHANNEL.messageBuilder(LotteryPagePacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(LotteryPagePacket::encode).decoder(LotteryPagePacket::decode)
                .consumerMainThread(LotteryPagePacket::handle).add();
        CHANNEL.messageBuilder(LotteryPageAskPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(LotteryPageAskPacket::encode).decoder(LotteryPageAskPacket::decode)
                .consumerMainThread(LotteryPageAskPacket::handle).add();
        CHANNEL.messageBuilder(LotterySummaryPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(LotterySummaryPacket::encode).decoder(LotterySummaryPacket::decode)
                .consumerMainThread(LotterySummaryPacket::handle).add();
        CHANNEL.messageBuilder(TripwireRangePacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(TripwireRangePacket::encode).decoder(TripwireRangePacket::decode)
                .consumerMainThread(TripwireRangePacket::handle).add();
        CHANNEL.messageBuilder(NaughtyPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(NaughtyPacket::encode).decoder(NaughtyPacket::decode)
                .consumerMainThread(NaughtyPacket::handle).add();
        CHANNEL.messageBuilder(CreditStripPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(CreditStripPacket::encode).decoder(CreditStripPacket::decode)
                .consumerMainThread(CreditStripPacket::handle).add();
        CHANNEL.messageBuilder(CreditTogglePacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(CreditTogglePacket::encode).decoder(CreditTogglePacket::decode)
                .consumerMainThread(CreditTogglePacket::handle).add();
        CHANNEL.messageBuilder(CreditNoticePacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(CreditNoticePacket::encode).decoder(CreditNoticePacket::decode)
                .consumerMainThread(CreditNoticePacket::handle).add();
        CHANNEL.messageBuilder(CreditAdminPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(CreditAdminPacket::encode).decoder(CreditAdminPacket::decode)
                .consumerMainThread(CreditAdminPacket::handle).add();
        CHANNEL.messageBuilder(CreditTicketsPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(CreditTicketsPacket::encode).decoder(CreditTicketsPacket::decode)
                .consumerMainThread(CreditTicketsPacket::handle).add();
        CHANNEL.messageBuilder(CreditAdminActionPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(CreditAdminActionPacket::encode).decoder(CreditAdminActionPacket::decode)
                .consumerMainThread(CreditAdminActionPacket::handle).add();
        CHANNEL.messageBuilder(VaultPrizeAdminPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(VaultPrizeAdminPacket::encode).decoder(VaultPrizeAdminPacket::decode)
                .consumerMainThread(VaultPrizeAdminPacket::handle).add();
        CHANNEL.messageBuilder(VaultPrizeEditPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(VaultPrizeEditPacket::encode).decoder(VaultPrizeEditPacket::decode)
                .consumerMainThread(VaultPrizeEditPacket::handle).add();
        CHANNEL.messageBuilder(RadiationAdminPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(RadiationAdminPacket::encode).decoder(RadiationAdminPacket::decode)
                .consumerMainThread(RadiationAdminPacket::handle).add();
        CHANNEL.messageBuilder(RadiationEditPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(RadiationEditPacket::encode).decoder(RadiationEditPacket::decode)
                .consumerMainThread(RadiationEditPacket::handle).add();
        CHANNEL.messageBuilder(ChamberActionPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(ChamberActionPacket::encode).decoder(ChamberActionPacket::decode)
                .consumerMainThread(ChamberActionPacket::handle).add();
        CHANNEL.messageBuilder(WireframePacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(WireframePacket::encode).decoder(WireframePacket::decode)
                .consumerMainThread(WireframePacket::handle).add();
        // handled on the network thread, not the main one: it must be stored before the tags and recipes that follow start JEI and EMI
        CHANNEL.messageBuilder(ChamberRosterPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(ChamberRosterPacket::encode).decoder(ChamberRosterPacket::decode)
                .consumerNetworkThread(ChamberRosterPacket::handle).add();
        // the admin panel's Bank & Market page
        CHANNEL.messageBuilder(AdminBankAskPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(AdminBankAskPacket::encode).decoder(AdminBankAskPacket::decode)
                .consumerMainThread(AdminBankAskPacket::handle).add();
        CHANNEL.messageBuilder(AdminBankDataPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(AdminBankDataPacket::encode).decoder(AdminBankDataPacket::decode)
                .consumerMainThread(AdminBankDataPacket::handle).add();
        CHANNEL.messageBuilder(BountySummaryPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(BountySummaryPacket::encode).decoder(BountySummaryPacket::decode)
                .consumerMainThread(BountySummaryPacket::handle).add();
        CHANNEL.messageBuilder(BountyViewPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(BountyViewPacket::encode).decoder(BountyViewPacket::decode)
                .consumerMainThread(BountyViewPacket::handle).add();
        CHANNEL.messageBuilder(BountyActionPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(BountyActionPacket::encode).decoder(BountyActionPacket::decode)
                .consumerMainThread(BountyActionPacket::handle).add();
        CHANNEL.messageBuilder(BountyPlacePacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(BountyPlacePacket::encode).decoder(BountyPlacePacket::decode)
                .consumerMainThread(BountyPlacePacket::handle).add();
        CHANNEL.messageBuilder(BountyPlayersPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(BountyPlayersPacket::encode).decoder(BountyPlayersPacket::decode)
                .consumerMainThread(BountyPlayersPacket::handle).add();
        CHANNEL.messageBuilder(BountyAdminActionPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(BountyAdminActionPacket::encode).decoder(BountyAdminActionPacket::decode)
                .consumerMainThread(BountyAdminActionPacket::handle).add();
        CHANNEL.messageBuilder(BountyAdminPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(BountyAdminPacket::encode).decoder(BountyAdminPacket::decode)
                .consumerMainThread(BountyAdminPacket::handle).add();
        CHANNEL.messageBuilder(LookActionPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(LookActionPacket::encode).decoder(LookActionPacket::decode)
                .consumerMainThread(LookActionPacket::handle).add();
        CHANNEL.messageBuilder(LookDataPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(LookDataPacket::encode).decoder(LookDataPacket::decode)
                .consumerMainThread(LookDataPacket::handle).add();
        CHANNEL.messageBuilder(VipListPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(VipListPacket::encode).decoder(VipListPacket::decode)
                .consumerMainThread(VipListPacket::handle).add();
        CHANNEL.messageBuilder(TrackerSyncPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(TrackerSyncPacket::encode).decoder(TrackerSyncPacket::decode)
                .consumerMainThread(TrackerSyncPacket::handle).add();
        CHANNEL.messageBuilder(TrackerSnapshotPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(TrackerSnapshotPacket::encode).decoder(TrackerSnapshotPacket::decode)
                .consumerMainThread(TrackerSnapshotPacket::handle).add();
        CHANNEL.messageBuilder(TrackerWatchPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(TrackerWatchPacket::encode).decoder(TrackerWatchPacket::decode)
                .consumerMainThread(TrackerWatchPacket::handle).add();
        CHANNEL.messageBuilder(TrackerActionPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(TrackerActionPacket::encode).decoder(TrackerActionPacket::decode)
                .consumerMainThread(TrackerActionPacket::handle).add();
        CHANNEL.messageBuilder(SeasonGroupPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(SeasonGroupPacket::encode).decoder(SeasonGroupPacket::decode)
                .consumerMainThread(SeasonGroupPacket::handle).add();
        CHANNEL.messageBuilder(RemoteLinkPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(RemoteLinkPacket::encode).decoder(RemoteLinkPacket::decode)
                .consumerMainThread(RemoteLinkPacket::handle).add();
        CHANNEL.messageBuilder(TeamNoticePacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(TeamNoticePacket::encode).decoder(TeamNoticePacket::decode)
                .consumerMainThread(TeamNoticePacket::handle).add();
        // 28: raid kits, registered last
        CHANNEL.messageBuilder(RaidShopPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(RaidShopPacket::encode).decoder(RaidShopPacket::decode)
                .consumerMainThread(RaidShopPacket::handle).add();
        CHANNEL.messageBuilder(RaidShopActionPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(RaidShopActionPacket::encode).decoder(RaidShopActionPacket::decode)
                .consumerMainThread(RaidShopActionPacket::handle).add();
        CHANNEL.messageBuilder(RaidAdminPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(RaidAdminPacket::encode).decoder(RaidAdminPacket::decode)
                .consumerMainThread(RaidAdminPacket::handle).add();
        CHANNEL.messageBuilder(RaidEditPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(RaidEditPacket::encode).decoder(RaidEditPacket::decode)
                .consumerMainThread(RaidEditPacket::handle).add();
        // 29: the Rift Chest's log, registered last
        CHANNEL.messageBuilder(RiftLogPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(RiftLogPacket::encode).decoder(RiftLogPacket::decode)
                .consumerMainThread(RiftLogPacket::handle).add();
        CHANNEL.messageBuilder(RiftTanksPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(RiftTanksPacket::encode).decoder(RiftTanksPacket::decode)
                .consumerMainThread(RiftTanksPacket::handle).add();
        // 30: the Base Teleporter (RL-8 on): the Landing Beacon's name, registered last
        CHANNEL.messageBuilder(BeaconNameOpenPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(BeaconNameOpenPacket::encode).decoder(BeaconNameOpenPacket::decode)
                .consumerMainThread(BeaconNameOpenPacket::handle).add();
        CHANNEL.messageBuilder(BeaconNamePacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(BeaconNamePacket::encode).decoder(BeaconNamePacket::decode)
                .consumerMainThread(BeaconNamePacket::handle).add();
        CHANNEL.messageBuilder(RelocationViewPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(RelocationViewPacket::encode).decoder(RelocationViewPacket::decode)
                .consumerMainThread(RelocationViewPacket::handle).add();
        CHANNEL.messageBuilder(RelocationActionPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(RelocationActionPacket::encode).decoder(RelocationActionPacket::decode)
                .consumerMainThread(RelocationActionPacket::handle).add();
        CHANNEL.messageBuilder(RelocationSettingsPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(RelocationSettingsPacket::encode).decoder(RelocationSettingsPacket::decode)
                .consumerMainThread(RelocationSettingsPacket::handle).add();
        CHANNEL.messageBuilder(RelocationSettingsEditPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(RelocationSettingsEditPacket::encode).decoder(RelocationSettingsEditPacket::decode)
                .consumerMainThread(RelocationSettingsEditPacket::handle).add();
        CHANNEL.messageBuilder(RelocationShimmerPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(RelocationShimmerPacket::encode).decoder(RelocationShimmerPacket::decode)
                .consumerMainThread(RelocationShimmerPacket::handle).add();

        // Team Map (vault note "Team Map - Brief"): the roster each player's JourneyMap is drawn from.
        CHANNEL.messageBuilder(TeamMapRosterPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(TeamMapRosterPacket::encode).decoder(TeamMapRosterPacket::decode)
                .consumerMainThread(TeamMapRosterPacket::handle).add();

        // The Relocation Input Port's screen.
        CHANNEL.messageBuilder(InputPortViewPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(InputPortViewPacket::encode).decoder(InputPortViewPacket::decode)
                .consumerMainThread(InputPortViewPacket::handle).add();
        CHANNEL.messageBuilder(InputPortSetPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(InputPortSetPacket::encode).decoder(InputPortSetPacket::decode)
                .consumerMainThread(InputPortSetPacket::handle).add();

        // The Coin Vault's Access tab: the owner's team, and who is online.
        CHANNEL.messageBuilder(VaultAccessViewPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(VaultAccessViewPacket::encode).decoder(VaultAccessViewPacket::decode)
                .consumerMainThread(VaultAccessViewPacket::handle).add();
    }

    public static void sendTo(ServerPlayer player, Object packet) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
    }

    /** {@code s} cut to {@code max} characters, for a string field that would otherwise throw while encoding (and in a tick handler stop the server). */
    public static String cut(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max);
    }

    /** Vanilla refuses a custom payload over 1,048,576 bytes by throwing, which in a tick handler stops the server; this stays well under. */
    public static final int MAX_PAYLOAD = 1_000_000;

    /** The size {@code packet} encodes to, in bytes. */
    public static <T> int sizeOf(T packet, java.util.function.BiConsumer<T, net.minecraft.network.FriendlyByteBuf> encoder) {
        net.minecraft.network.FriendlyByteBuf buf = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        try {
            encoder.accept(packet, buf);
            return buf.writerIndex();
        } finally {
            buf.release();
        }
    }

    /** Sends {@code packet} if it encodes to less than {@link #MAX_PAYLOAD}; otherwise logs it and sends nothing. True when sent. */
    public static <T> boolean sendChecked(ServerPlayer player, T packet, java.util.function.BiConsumer<T, net.minecraft.network.FriendlyByteBuf> encoder, String what) {
        int size = sizeOf(packet, encoder);
        if (size >= MAX_PAYLOAD) {
            com.mrgregles.bsp_core.BSPCore.LOGGER.error("BSP-Core: {} for {} would be {} bytes, over the {} a packet may carry; not sent", what, player.getGameProfile().getName(), size, MAX_PAYLOAD);
            return false;
        }
        sendTo(player, packet);
        return true;
    }
}
