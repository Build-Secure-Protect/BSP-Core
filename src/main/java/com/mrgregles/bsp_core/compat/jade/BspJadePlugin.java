package com.mrgregles.bsp_core.compat.jade;

import com.mrgregles.bsp_core.coin.CoinFactoryBlockEntity;
import com.mrgregles.bsp_core.decoy.DecoyTotemBlock;
import com.mrgregles.bsp_core.decoy.DecoyTotemBlockEntity;
import com.mrgregles.bsp_core.machine.MagneticCentrifugeBlockEntity;
import com.mrgregles.bsp_core.machine.MultiblockControllerBlockEntity;
import com.mrgregles.bsp_core.machine.StructurePartBlock;
import com.mrgregles.bsp_core.registry.ModBlocks;
import com.mrgregles.bsp_core.totem.ShatterTotemBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.BlockHitResult;
import snownee.jade.api.Accessor;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaCommonRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.WailaPlugin;

import javax.annotation.Nullable;

/**
 * Jade ("what am I looking at") support. Jade already shows every block's name and its RF, and that is
 * all BSP-Core wants shown; the lines added here are for plasma, cables, shops and Rift Chests. It also corrects
 * what Jade points at:
 * <ul>
 *   <li>the upper half of a Market Stall reads as its lower half (the block entity);</li>
 *   <li>a working Decoy Totem reads as a Shatter Totem to everyone but its owner, like its renderer;</li>
 *   <li>the hidden part blocks of an assembled machine read as the machine itself.</li>
 * </ul>
 * Only loaded when Jade is installed.
 */
@WailaPlugin
public class BspJadePlugin implements IWailaPlugin {
    @Override
    public void register(IWailaCommonRegistration registration) {
        registration.registerBlockDataProvider(CableFlow.INSTANCE, com.mrgregles.bsp_core.projector.PlasmaCableBlockEntity.class);
        registration.registerBlockDataProvider(PlasmaLine.INSTANCE, com.mrgregles.bsp_core.plasma.PlasmaExtractorBlockEntity.class);
        registration.registerBlockDataProvider(PlasmaLine.INSTANCE, com.mrgregles.bsp_core.plasma.ProjectorBaseBlockEntity.class);
        registration.registerBlockDataProvider(PlasmaLine.INSTANCE, com.mrgregles.bsp_core.plasma.PlasmaValveBlockEntity.class);
        registration.registerBlockDataProvider(PlasmaLine.INSTANCE, com.mrgregles.bsp_core.tank.TankPartBlockEntity.class);
        registration.registerBlockDataProvider(PlasmaLine.INSTANCE, com.mrgregles.bsp_core.tank.TankPortBlockEntity.class);
        registration.registerBlockDataProvider(PlasmaLine.INSTANCE, com.mrgregles.bsp_core.plasma.PlasmaInjectorBlockEntity.class);
        registration.registerBlockDataProvider(PlasmaLine.INSTANCE, com.mrgregles.bsp_core.machine.MachineBlockEntity.class);
        registration.registerBlockDataProvider(PlasmaLine.INSTANCE, com.mrgregles.bsp_core.coin.CoinFactoryBlockEntity.class);
        registration.registerBlockDataProvider(PlasmaLine.INSTANCE, com.mrgregles.bsp_core.link.AcceleratorBlockEntity.class);
        registration.registerBlockDataProvider(PlasmaLine.INSTANCE, com.mrgregles.bsp_core.link.LinkPartBlockEntity.class);
        registration.registerBlockDataProvider(PlasmaLine.INSTANCE, com.mrgregles.bsp_core.link.DeceleratorBlockEntity.class);
        registration.registerBlockDataProvider(VenueLine.INSTANCE, com.mrgregles.bsp_core.shop.MarketStallBlockEntity.class);
        registration.registerBlockDataProvider(VenueLine.INSTANCE, com.mrgregles.bsp_core.shop.VendorPostBlockEntity.class);
        registration.registerBlockDataProvider(RiftLine.INSTANCE, com.mrgregles.bsp_core.riftchest.RiftChestBlockEntity.class);
        registration.registerBlockDataProvider(RelocationLine.INSTANCE, com.mrgregles.bsp_core.relocation.machine.RelocationCoreBlockEntity.class);
        registration.registerBlockDataProvider(RelocationLine.INSTANCE, com.mrgregles.bsp_core.relocation.machine.EnergyCellBlockEntity.class);
        registration.registerBlockDataProvider(RelocationLine.INSTANCE, com.mrgregles.bsp_core.relocation.machine.PlasmaReservoirBlockEntity.class);
        registration.registerBlockDataProvider(RelocationLine.INSTANCE, com.mrgregles.bsp_core.relocation.machine.InputPortBlockEntity.class);
        registration.registerBlockDataProvider(RelocationLine.INSTANCE, com.mrgregles.bsp_core.relocation.machine.UpgradeBayBlockEntity.class);
        registration.registerBlockDataProvider(RelocationLine.INSTANCE, com.mrgregles.bsp_core.relocation.machine.RelocationPartBlockEntity.class); // anchors, coils (RL-16 U9)
    }

    @Override
    public void registerClient(IWailaClientRegistration registration) {
        registration.registerBlockComponent(CableFlow.INSTANCE, com.mrgregles.bsp_core.projector.TotemCableBlock.class);
        registration.registerBlockComponent(PlasmaLine.INSTANCE, com.mrgregles.bsp_core.plasma.PlasmaExtractorBlock.class);
        registration.registerBlockComponent(PlasmaLine.INSTANCE, com.mrgregles.bsp_core.plasma.ProjectorBaseBlock.class);
        registration.registerBlockComponent(PlasmaLine.INSTANCE, com.mrgregles.bsp_core.plasma.PlasmaValveBlock.class);
        registration.registerBlockComponent(PlasmaLine.INSTANCE, com.mrgregles.bsp_core.tank.TankBlock.class);
        registration.registerBlockComponent(PlasmaLine.INSTANCE, com.mrgregles.bsp_core.plasma.PlasmaInjectorBlock.class);
        registration.registerBlockComponent(PlasmaLine.INSTANCE, com.mrgregles.bsp_core.plasma.PlasmaPortBlock.class);
        registration.registerBlockComponent(PlasmaLine.INSTANCE, com.mrgregles.bsp_core.machine.MachineBlock.class);
        registration.registerBlockComponent(PlasmaLine.INSTANCE, com.mrgregles.bsp_core.coin.CoinFactoryBlock.class);
        registration.registerBlockComponent(PlasmaLine.INSTANCE, com.mrgregles.bsp_core.link.AcceleratorIntakeBlock.class);
        registration.registerBlockComponent(PlasmaLine.INSTANCE, com.mrgregles.bsp_core.link.AcceleratorFrameBlock.class);
        registration.registerBlockComponent(PlasmaLine.INSTANCE, com.mrgregles.bsp_core.link.DeceleratorCoreBlock.class);
        registration.registerBlockComponent(PlasmaLine.INSTANCE, com.mrgregles.bsp_core.link.DeceleratorPortBlock.class);
        registration.registerBlockComponent(VenueLine.INSTANCE, com.mrgregles.bsp_core.shop.MarketStallBlock.class);
        registration.registerBlockComponent(VenueLine.INSTANCE, com.mrgregles.bsp_core.shop.VendorPostBlock.class);
        registration.registerBlockComponent(RiftLine.INSTANCE, com.mrgregles.bsp_core.riftchest.RiftChestBlock.class);
        registration.registerBlockComponent(RelocationLine.INSTANCE, com.mrgregles.bsp_core.relocation.machine.RelocationCoreBlock.class);
        registration.registerBlockComponent(RelocationLine.INSTANCE, com.mrgregles.bsp_core.relocation.machine.RelocationPartEntityBlock.class);
        registration.addRayTraceCallback((hit, accessor, original) -> redirect(registration, accessor));
    }

    /** One line on a Plasma Cable: what is flowing through it, as the interface last reported. */
    public enum CableFlow implements snownee.jade.api.IBlockComponentProvider, snownee.jade.api.IServerDataProvider<BlockAccessor> {
        INSTANCE;

        private static final net.minecraft.resources.ResourceLocation UID = new net.minecraft.resources.ResourceLocation(com.mrgregles.bsp_core.BSPCore.MODID, "cable_flow");

        @Override
        public void appendServerData(net.minecraft.nbt.CompoundTag data, BlockAccessor accessor) {
            if (accessor.getBlockEntity() instanceof com.mrgregles.bsp_core.projector.PlasmaCableBlockEntity cable) {
                data.putInt("PlasmaFlow", cable.flow());
                if (cable.anyEndSet()) {
                    data.putByteArray("PlasmaEnds", cable.ends());
                }
            }
        }

        @Override
        public void appendTooltip(snownee.jade.api.ITooltip tooltip, BlockAccessor accessor, snownee.jade.api.config.IPluginConfig config) {
            int flow = accessor.getServerData().getInt("PlasmaFlow");
            tooltip.add(net.minecraft.network.chat.Component.translatable(flow > 0 ? "jade.bsp_core.cable_flow" : "jade.bsp_core.cable_idle", flow)
                    .withStyle(flow > 0 ? net.minecraft.ChatFormatting.AQUA : net.minecraft.ChatFormatting.GRAY));
            if (accessor.getServerData().contains("PlasmaEnds")) {
                byte[] ends = accessor.getServerData().getByteArray("PlasmaEnds");
                net.minecraft.network.chat.MutableComponent list = net.minecraft.network.chat.Component.empty();
                boolean first = true;
                for (int i = 0; i < 6 && i < ends.length; i++) {
                    if (ends[i] == 0) {
                        continue;
                    }
                    var end = com.mrgregles.bsp_core.projector.PlasmaCableBlockEntity.End.values()[Math.min(ends[i], 4)];
                    if (!first) {
                        list.append(", ");
                    }
                    first = false;
                    list.append(net.minecraft.network.chat.Component.translatable("gui.bsp_core.wrench.side." + net.minecraft.core.Direction.from3DDataValue(i).getSerializedName())).append(" ").append(net.minecraft.network.chat.Component.translatable(end.key()));
                }
                tooltip.add(net.minecraft.network.chat.Component.translatable("jade.bsp_core.cable_ends", list).withStyle(net.minecraft.ChatFormatting.GOLD));
            }
        }

        @Override
        public net.minecraft.resources.ResourceLocation getUid() {
            return UID;
        }
    }

    /**
     * Lines on a Rift Chest (data from {@link com.mrgregles.bsp_core.riftchest.RiftJade}): its team; for that team the store's slots, its
     * tanks and whether anything waits here; the port looked at and how it is doing, with a Fluid Adapter's filters for the team.
     */
    /**
     * The Base Teleporter (RL-11): on the core, its state and the time left for everyone (as its big screen shows), and the blocks and
     * pylons for its team; on a cell, reservoir or bay, which core it joins and what it holds.
     */
    public enum RelocationLine implements snownee.jade.api.IBlockComponentProvider, snownee.jade.api.IServerDataProvider<BlockAccessor> {
        INSTANCE;

        private static final net.minecraft.resources.ResourceLocation UID = new net.minecraft.resources.ResourceLocation(com.mrgregles.bsp_core.BSPCore.MODID, "relocation");

        @Override
        public void appendServerData(net.minecraft.nbt.CompoundTag data, BlockAccessor accessor) {
            if (!(accessor.getLevel() instanceof net.minecraft.server.level.ServerLevel level)) {
                return;
            }
            var be = accessor.getBlockEntity();
            if (be instanceof com.mrgregles.bsp_core.relocation.machine.RelocationCoreBlockEntity core) {
                var run = com.mrgregles.bsp_core.relocation.run.RelocationRuns.of(level, core.getBlockPos());
                data.putString("RS", run.state().name());
                data.putInt("RT", run.ticksLeft());
                if (accessor.getPlayer() instanceof net.minecraft.server.level.ServerPlayer sp
                        && com.mrgregles.bsp_core.relocation.run.RelocationRun.mayOperate(level.getServer(), sp, core.owner())) {
                    var c = com.mrgregles.bsp_core.relocation.region.RegionCounts.get(level, core.getBlockPos());
                    if (c != null) {
                        data.putLong("RC", c.count());
                        data.putBoolean("RW", !c.complete());
                        data.putInt("RP", c.pylonsStanding());
                        data.putInt("RN", c.pylonsNeeded());
                        data.putBoolean("RQ", c.emptyQuarters().isEmpty());
                    }
                }
                return;
            }
            var owner = com.mrgregles.bsp_core.relocation.machine.CoreStructures.owner(level, be.getBlockPos());
            if (owner != null) {
                data.putLong("RJ", owner.asLong());
            }
            if (be instanceof com.mrgregles.bsp_core.relocation.machine.EnergyCellBlockEntity cell) {
                data.putLong("RE", cell.getEnergyStored());
                data.putLong("REC", cell.getMaxEnergyStored());
            } else if (be instanceof com.mrgregles.bsp_core.relocation.machine.PlasmaReservoirBlockEntity r) {
                data.putLong("RM", r.stored());
                data.putLong("RMC", r.capacity());
            } else if (be instanceof com.mrgregles.bsp_core.relocation.machine.InputPortBlockEntity port) {
                var view = port.view(false);
                boolean fe = port.type() == com.mrgregles.bsp_core.relocation.machine.InputPortBlock.Type.ENERGY;
                data.putInt("RI", view.getInt("Rate"));
                if (view.getInt("Count") > 0) { // the machine's own, not the port's
                    data.putLong(fe ? "RE" : "RM", view.getLong("Have"));
                    data.putLong(fe ? "REC" : "RMC", view.getLong("Room"));
                }
            }
        }

        private static String n(long v) {
            return String.format(java.util.Locale.ROOT, "%,d", v);
        }

        @Override
        public void appendTooltip(snownee.jade.api.ITooltip tooltip, BlockAccessor accessor, snownee.jade.api.config.IPluginConfig config) {
            var d = accessor.getServerData();
            var gray = net.minecraft.ChatFormatting.GRAY;
            if (d.contains("RS")) {
                String st = d.getString("RS");
                tooltip.add(net.minecraft.network.chat.Component.translatable("jade.bsp_core.relocation.state",
                        net.minecraft.network.chat.Component.translatable("gui.bsp_core.relocation.state." + st.toLowerCase(java.util.Locale.ROOT))).withStyle(net.minecraft.ChatFormatting.AQUA));
                if ("CHARGING".equals(st)) {
                    int s = (d.getInt("RT") + 19) / 20;
                    tooltip.add(net.minecraft.network.chat.Component.translatable("jade.bsp_core.relocation.left", (s / 60) + ":" + String.format(java.util.Locale.ROOT, "%02d", s % 60))
                            .withStyle(net.minecraft.ChatFormatting.LIGHT_PURPLE));
                }
                if (d.contains("RC")) {
                    tooltip.add(net.minecraft.network.chat.Component.translatable(d.getBoolean("RW") ? "jade.bsp_core.relocation.counting" : "jade.bsp_core.relocation.blocks", n(d.getLong("RC"))).withStyle(gray));
                    tooltip.add(net.minecraft.network.chat.Component.translatable("jade.bsp_core.relocation.pylons", d.getInt("RP"), d.getInt("RN"))
                            .withStyle(d.getInt("RP") >= d.getInt("RN") && d.getBoolean("RQ") ? net.minecraft.ChatFormatting.GREEN : net.minecraft.ChatFormatting.RED));
                }
                return;
            }
            if (accessor.getBlock() instanceof com.mrgregles.bsp_core.relocation.machine.RelocationCoreBlock) {
                return; // the core's upper half keeps no data: its lower half shows the lines (RL-16 U9)
            }
            if (d.contains("RJ")) {
                var p = net.minecraft.core.BlockPos.of(d.getLong("RJ"));
                tooltip.add(net.minecraft.network.chat.Component.translatable("jade.bsp_core.relocation.joined", p.getX(), p.getY(), p.getZ()).withStyle(gray));
            } else {
                tooltip.add(net.minecraft.network.chat.Component.translatable("jade.bsp_core.relocation.loose").withStyle(gray));
            }
            if (accessor.getBlock() instanceof com.mrgregles.bsp_core.relocation.machine.InputPortBlock) {
                tooltip.remove(snownee.jade.api.Identifiers.UNIVERSAL_ENERGY_STORAGE); // it holds nothing itself
                var type = com.mrgregles.bsp_core.relocation.machine.InputPortBlock.type(accessor.getBlockState());
                tooltip.add(net.minecraft.network.chat.Component.translatable("jade.bsp_core.relocation.port." + type.getSerializedName(), n(d.getInt("RI")))
                        .withStyle(type == com.mrgregles.bsp_core.relocation.machine.InputPortBlock.Type.NONE ? net.minecraft.ChatFormatting.YELLOW : net.minecraft.ChatFormatting.AQUA));
            }
            if (d.contains("RE")) {
                tooltip.add(net.minecraft.network.chat.Component.translatable("jade.bsp_core.relocation.fe", n(d.getLong("RE")), n(d.getLong("REC"))).withStyle(gray));
            }
            if (d.contains("RM")) {
                tooltip.add(net.minecraft.network.chat.Component.translatable("jade.bsp_core.relocation.mb", n(d.getLong("RM")), n(d.getLong("RMC"))).withStyle(gray));
            }
        }

        @Override
        public net.minecraft.resources.ResourceLocation getUid() {
            return UID;
        }
    }

    public enum RiftLine implements snownee.jade.api.IBlockComponentProvider, snownee.jade.api.IServerDataProvider<BlockAccessor> {
        INSTANCE;

        private static final net.minecraft.resources.ResourceLocation UID = new net.minecraft.resources.ResourceLocation(com.mrgregles.bsp_core.BSPCore.MODID, "rift_chest");

        @Override
        public void appendServerData(net.minecraft.nbt.CompoundTag data, BlockAccessor accessor) {
            if (accessor.getBlockEntity() instanceof com.mrgregles.bsp_core.riftchest.RiftChestBlockEntity chest) {
                data.merge(com.mrgregles.bsp_core.riftchest.RiftJade.data(chest, accessor.getPlayer().getUUID(), accessor.getSide()));
            }
        }

        private static String mb(int mB) {
            return String.format(java.util.Locale.ROOT, "%,d", mB);
        }

        private static net.minecraft.network.chat.Component fluidName(String id) {
            var fluid = net.minecraftforge.registries.ForgeRegistries.FLUIDS.getValue(net.minecraft.resources.ResourceLocation.tryParse(id));
            return fluid == null || fluid == net.minecraft.world.level.material.Fluids.EMPTY ? net.minecraft.network.chat.Component.literal(id)
                    : new net.minecraftforge.fluids.FluidStack(fluid, 1).getDisplayName();
        }

        @Override
        public void appendTooltip(snownee.jade.api.ITooltip tooltip, BlockAccessor accessor, snownee.jade.api.config.IPluginConfig config) {
            var data = accessor.getServerData();
            var gray = net.minecraft.ChatFormatting.GRAY;
            if (data.getBoolean(com.mrgregles.bsp_core.riftchest.RiftJade.NO_TEAM)) {
                tooltip.add(net.minecraft.network.chat.Component.translatable("jade.bsp_core.rift_no_team").withStyle(gray));
            } else if (data.contains(com.mrgregles.bsp_core.riftchest.RiftJade.TEAM)) {
                tooltip.add(net.minecraft.network.chat.Component.translatable("jade.bsp_core.rift_team", data.getString(com.mrgregles.bsp_core.riftchest.RiftJade.TEAM)).withStyle(net.minecraft.ChatFormatting.AQUA));
            }
            if (data.getBoolean(com.mrgregles.bsp_core.riftchest.RiftJade.UNSEEN)) {
                tooltip.add(net.minecraft.network.chat.Component.translatable("jade.bsp_core.rift_unseen").withStyle(gray));
            } else if (data.contains(com.mrgregles.bsp_core.riftchest.RiftJade.SLOTS)) {
                tooltip.add(net.minecraft.network.chat.Component.translatable(data.getBoolean(com.mrgregles.bsp_core.riftchest.RiftJade.STALE)
                        ? "jade.bsp_core.rift_slots_seen" : "jade.bsp_core.rift_slots", data.getInt(com.mrgregles.bsp_core.riftchest.RiftJade.SLOTS)).withStyle(gray));
                var tanks = com.mrgregles.bsp_core.riftchest.RiftJade.tanks(data);
                for (int i = 0; i < tanks.size(); i++) {
                    var t = tanks.getCompound(i);
                    boolean empty = t.getString("F").isEmpty() || t.getInt("A") <= 0;
                    var line = !empty ? net.minecraft.network.chat.Component.translatable("jade.bsp_core.rift_tank", i + 1, fluidName(t.getString("F")), mb(t.getInt("A")), mb(t.getInt("C")))
                            : t.getString("LF").isEmpty() ? net.minecraft.network.chat.Component.translatable("jade.bsp_core.rift_tank_empty", i + 1, mb(t.getInt("C")))
                            : net.minecraft.network.chat.Component.translatable("jade.bsp_core.rift_tank_empty_locked", i + 1, fluidName(t.getString("LF")), mb(t.getInt("C")));
                    if (!empty && t.getBoolean("L")) {
                        line = line.append(net.minecraft.network.chat.Component.translatable("jade.bsp_core.rift_tank_locked"));
                    }
                    tooltip.add(line.withStyle(gray));
                }
            }
            if (data.getBoolean(com.mrgregles.bsp_core.riftchest.RiftJade.QUEUED)) {
                tooltip.add(net.minecraft.network.chat.Component.translatable("jade.bsp_core.rift_queued").withStyle(net.minecraft.ChatFormatting.YELLOW));
            }
            if (data.contains(com.mrgregles.bsp_core.riftchest.RiftJade.PORT)) {
                boolean fluid = "FLUID".equals(data.getString(com.mrgregles.bsp_core.riftchest.RiftJade.PORT));
                int status = data.getInt(com.mrgregles.bsp_core.riftchest.RiftJade.PORT_STATUS);
                var state = status == com.mrgregles.bsp_core.riftchest.RiftChestBlockEntity.PORT_TAKING
                        ? net.minecraft.network.chat.Component.translatable("jade.bsp_core.rift_port_taking").withStyle(net.minecraft.ChatFormatting.GREEN)
                        : status == com.mrgregles.bsp_core.riftchest.RiftChestBlockEntity.PORT_REFUSING
                        ? net.minecraft.network.chat.Component.translatable("jade.bsp_core.rift_port_refusing").withStyle(net.minecraft.ChatFormatting.RED)
                        : net.minecraft.network.chat.Component.translatable("jade.bsp_core.rift_port_idle").withStyle(gray);
                tooltip.add(net.minecraft.network.chat.Component.translatable(fluid ? "jade.bsp_core.rift_port_fluid" : "jade.bsp_core.rift_port_item", state));
                if (data.contains(com.mrgregles.bsp_core.riftchest.RiftJade.FILTERS)) {
                    var list = data.getList(com.mrgregles.bsp_core.riftchest.RiftJade.FILTERS, net.minecraft.nbt.Tag.TAG_STRING);
                    net.minecraft.network.chat.MutableComponent names = net.minecraft.network.chat.Component.empty();
                    for (int i = 0; i < list.size(); i++) {
                        if (i > 0) {
                            names.append(", ");
                        }
                        names.append(fluidName(list.getString(i)));
                    }
                    tooltip.add((list.isEmpty() ? net.minecraft.network.chat.Component.translatable("jade.bsp_core.rift_filters_any")
                            : net.minecraft.network.chat.Component.translatable("jade.bsp_core.rift_filters", names)).withStyle(gray));
                }
            }
        }

        @Override
        public net.minecraft.resources.ResourceLocation getUid() {
            return UID;
        }
    }

    /** Lines on a Market Stall or Vendor Post: the shop it runs (or none), open or closed, in stock or sold out, and a stall's style. */
    public enum VenueLine implements snownee.jade.api.IBlockComponentProvider, snownee.jade.api.IServerDataProvider<BlockAccessor> {
        INSTANCE;

        private static final net.minecraft.resources.ResourceLocation UID = new net.minecraft.resources.ResourceLocation(com.mrgregles.bsp_core.BSPCore.MODID, "venue");

        @Override
        public void appendServerData(net.minecraft.nbt.CompoundTag data, BlockAccessor accessor) {
            if (accessor.getBlockEntity() instanceof com.mrgregles.bsp_core.shop.Assignable venue && accessor.getLevel().getServer() != null) {
                var server = accessor.getLevel().getServer();
                var shop = venue.shopId().isEmpty() ? null : com.mrgregles.bsp_core.shop.Shops.ledger(server).shop(venue.shopId());
                data.putBoolean("VenueAssigned", shop != null);
                if (shop != null) {
                    data.putString("VenueShop", shop.name);
                    data.putBoolean("VenueOpen", shop.effectiveHours(venue.hours()).isOpen(accessor.getLevel()));
                    data.putBoolean("VenueStock", com.mrgregles.bsp_core.shop.Shops.anyStock(server, shop));
                }
            }
        }

        @Override
        public void appendTooltip(snownee.jade.api.ITooltip tooltip, BlockAccessor accessor, snownee.jade.api.config.IPluginConfig config) {
            var data = accessor.getServerData();
            if (!data.contains("VenueAssigned")) {
                return;
            }
            BlockState state = accessor.getBlockState();
            if (state.hasProperty(com.mrgregles.bsp_core.shop.MarketStallBlock.SKIN)) {
                tooltip.add(net.minecraft.network.chat.Component.translatable("jade.bsp_core.stall_style",
                        net.minecraft.network.chat.Component.translatable("gui.bsp_core.stall.skin." + state.getValue(com.mrgregles.bsp_core.shop.MarketStallBlock.SKIN).id)).withStyle(net.minecraft.ChatFormatting.GRAY));
            }
            if (!data.getBoolean("VenueAssigned")) {
                tooltip.add(net.minecraft.network.chat.Component.translatable("jade.bsp_core.venue_unassigned").withStyle(net.minecraft.ChatFormatting.RED));
                return;
            }
            tooltip.add(net.minecraft.network.chat.Component.translatable("jade.bsp_core.venue_shop", data.getString("VenueShop")).withStyle(net.minecraft.ChatFormatting.GOLD));
            boolean open = data.getBoolean("VenueOpen"), stock = data.getBoolean("VenueStock");
            tooltip.add(net.minecraft.network.chat.Component.translatable("jade.bsp_core.venue_state",
                    net.minecraft.network.chat.Component.translatable(open ? "jade.bsp_core.venue_open" : "jade.bsp_core.venue_closed").withStyle(open ? net.minecraft.ChatFormatting.GREEN : net.minecraft.ChatFormatting.RED),
                    net.minecraft.network.chat.Component.translatable(stock ? "jade.bsp_core.venue_stock" : "jade.bsp_core.venue_out").withStyle(stock ? net.minecraft.ChatFormatting.GREEN : net.minecraft.ChatFormatting.RED)));
        }

        @Override
        public net.minecraft.resources.ResourceLocation getUid() {
            return UID;
        }
    }

    /** One line on an extractor (mB/t drawn from the totem), a Projector Base (its tank) or a valve (its limit, or shut). */
    public enum PlasmaLine implements snownee.jade.api.IBlockComponentProvider, snownee.jade.api.IServerDataProvider<BlockAccessor> {
        INSTANCE;

        private static final net.minecraft.resources.ResourceLocation UID = new net.minecraft.resources.ResourceLocation(com.mrgregles.bsp_core.BSPCore.MODID, "plasma");

        @Override
        public void appendServerData(net.minecraft.nbt.CompoundTag data, BlockAccessor accessor) {
            if (accessor.getBlockEntity() instanceof com.mrgregles.bsp_core.plasma.PlasmaExtractorBlockEntity extractor) {
                data.putInt("PlasmaDraw", extractor.flow());
            } else if (accessor.getBlockEntity() instanceof com.mrgregles.bsp_core.plasma.ProjectorBaseBlockEntity base) {
                data.putInt("PlasmaTank", base.tank());
                data.putInt("PlasmaCap", base.capacity());
            } else if (accessor.getBlockEntity() instanceof com.mrgregles.bsp_core.plasma.PlasmaValveBlockEntity valve) {
                data.putInt("ValveLimit", valve.limit());
                data.putBoolean("ValveOpen", valve.open());
            } else if (accessor.getBlockEntity() instanceof com.mrgregles.bsp_core.tank.TankPartBlockEntity part) {
                var master = part.masterEntity();
                data.putBoolean("TankFormed", master != null);
                if (master != null) {
                    data.putLong("TankStored", master.stored());
                    data.putLong("TankCap", master.capacity());
                    StringBuilder carries = new StringBuilder();
                    for (int i = 0; i < com.mrgregles.bsp_core.totem.TotemUpgrades.Buff.values().length; i++) {
                        if (master.buffedMb(i) > 0) {
                            carries.append(carries.length() > 0 ? "," : "").append(i).append(':').append(master.buffedLevel(i));
                        }
                    }
                    data.putString("TankPowers", carries.toString());
                }
                if (part instanceof com.mrgregles.bsp_core.tank.TankPortBlockEntity port) {
                    data.putByte("PortMode", (byte) port.mode().ordinal());
                    data.putInt("PortIn", port.in());
                    data.putInt("PortOut", port.out());
                }
            } else if (accessor.getBlockEntity() instanceof com.mrgregles.bsp_core.link.AcceleratorBlockEntity intake) {
                data.putBoolean("AccFormed", intake.isFormed());
                data.putInt("AccMissing", intake.missingFrames().size());
                data.putInt("AccLinks", intake.links().size());
                data.putInt("AccMax", intake.maxLinks());
                data.putInt("AccIn", intake.inRate());
                data.putInt("AccOut", intake.outRate());
                data.putInt("LinkRf", intake.energy().getEnergyStored());
            } else if (accessor.getBlockEntity() instanceof com.mrgregles.bsp_core.link.DeceleratorPortBlockEntity port) {
                data.putBoolean("PortFormed", port.controller() != null);
                data.putInt("PortOut", port.out());
            } else if (accessor.getBlockEntity() instanceof com.mrgregles.bsp_core.link.LinkPartBlockEntity frame) {
                data.putBoolean("FrameFormed", frame.controller() != null);
            } else if (accessor.getBlockEntity() instanceof com.mrgregles.bsp_core.link.DeceleratorBlockEntity core) {
                data.putBoolean("DecFormed", core.isFormed());
                if (core.accelerator() != null) {
                    data.putString("DecLink", com.mrgregles.bsp_core.link.Links.describe(core.accelerator()).getString());
                }
                data.putInt("DecIn", core.inRate());
                data.putInt("DecOut", core.outRate());
                data.putInt("LinkRf", core.energy().getEnergyStored());
            } else if (accessor.getBlockEntity() instanceof com.mrgregles.bsp_core.plasma.PlasmaInjectorBlockEntity injector) {
                data.putInt("InjRate", injector.rate());
                data.putDouble("InjFactor", injector.factor());
                if (accessor.getLevel() instanceof net.minecraft.server.level.ServerLevel sl) {
                    var served = injector.served(sl); // the machine it speeds and the speed that machine runs at
                    if (served.block() != null) {
                        data.putString("InjMachine", net.minecraftforge.registries.ForgeRegistries.BLOCKS.getKey(served.block()).toString());
                        data.putDouble("InjMachineFactor", served.factor());
                        data.putBoolean("InjRefused", served.refused());
                        data.putBoolean("InjUnformed", served.unformed());
                    }
                }
            } else if (accessor.getBlockEntity() instanceof com.mrgregles.bsp_core.machine.MachineBlockEntity machine && machine.plasmaRate() > 0) {
                data.putInt("BoostRate", machine.plasmaRate());
                data.putDouble("BoostFactor", machine.plasmaFactor());
            }
            if (accessor.getBlockEntity() instanceof com.mrgregles.bsp_core.coin.CoinFactoryBlockEntity slice && slice.getJobTier() != null) {
                data.putString("HeldTier", slice.getJobTier().key);
                data.putBoolean("HeldRepress", slice.isRepressing());
                data.putFloat("HeldDone", slice.progressFraction());
                data.putLong("HeldLeft", slice.isWorking() ? slice.remainingSeconds() : -1);
            }
            if (accessor.getBlockEntity() instanceof com.mrgregles.bsp_core.coin.CoinFactoryBlockEntity slice && slice.plasmaRate() > 0) {
                data.putInt("BoostRate", slice.plasmaRate());
                data.putDouble("BoostFactor", slice.plasmaFactor());
            }
        }

        @Override
        public void appendTooltip(snownee.jade.api.ITooltip tooltip, BlockAccessor accessor, snownee.jade.api.config.IPluginConfig config) {
            net.minecraft.nbt.CompoundTag d = accessor.getServerData();
            if (d.contains("HeldTier")) { // the coin in a factory slice's press
                float done = d.getFloat("HeldDone");
                var tier = net.minecraft.network.chat.Component.translatable("tier.bsp_core." + d.getString("HeldTier"));
                tooltip.add(net.minecraft.network.chat.Component.translatable("jade.bsp_core.press_" + (done >= 1f ? "done" : d.getBoolean("HeldRepress") ? "again" : "making"), tier, (int) (done * 100))
                        .withStyle(net.minecraft.ChatFormatting.GOLD));
                if (done < 1f && d.getLong("HeldLeft") >= 0) {
                    tooltip.add(net.minecraft.network.chat.Component.translatable("gui.bsp_core.factory.left", com.mrgregles.bsp_core.client.CoinFactoryScreen.duration(d.getLong("HeldLeft")))
                            .withStyle(net.minecraft.ChatFormatting.GRAY));
                }
            }
            if (d.contains("PlasmaDraw")) {
                int draw = d.getInt("PlasmaDraw");
                tooltip.add(net.minecraft.network.chat.Component.translatable(draw > 0 ? "jade.bsp_core.extractor_draw" : "jade.bsp_core.extractor_idle", draw)
                        .withStyle(draw > 0 ? net.minecraft.ChatFormatting.AQUA : net.minecraft.ChatFormatting.GRAY));
            } else if (d.contains("PlasmaTank")) {
                int tank = d.getInt("PlasmaTank"), cap = Math.max(1, d.getInt("PlasmaCap"));
                tooltip.add(net.minecraft.network.chat.Component.translatable("jade.bsp_core.base_tank", tank, cap)
                        .withStyle(tank > 0 ? net.minecraft.ChatFormatting.AQUA : net.minecraft.ChatFormatting.GRAY));
            } else if (d.contains("ValveLimit")) {
                boolean open = d.getBoolean("ValveOpen");
                tooltip.add(net.minecraft.network.chat.Component.translatable(open ? "jade.bsp_core.valve_limit" : "jade.bsp_core.valve_shut", d.getInt("ValveLimit"))
                        .withStyle(open ? net.minecraft.ChatFormatting.AQUA : net.minecraft.ChatFormatting.RED));
            } else if (d.contains("TankFormed")) {
                if (d.getBoolean("TankFormed")) {
                    tooltip.add(net.minecraft.network.chat.Component.translatable("jade.bsp_core.tank_level", String.format("%,d", d.getLong("TankStored")), String.format("%,d", d.getLong("TankCap")))
                            .withStyle(d.getLong("TankStored") > 0 ? net.minecraft.ChatFormatting.AQUA : net.minecraft.ChatFormatting.GRAY));
                    if (!d.getString("TankPowers").isEmpty()) {
                        net.minecraft.network.chat.MutableComponent list = net.minecraft.network.chat.Component.empty();
                        boolean first = true;
                        var buffs = com.mrgregles.bsp_core.totem.TotemUpgrades.Buff.values();
                        for (String part : d.getString("TankPowers").split(",")) {
                            String[] kv = part.split(":");
                            int o = Integer.parseInt(kv[0]);
                            if (o < 0 || o >= buffs.length) {
                                continue;
                            }
                            if (!first) {
                                list.append(", ");
                            }
                            first = false;
                            list.append(net.minecraft.network.chat.Component.translatable(buffs[o].translationKey())).append(" " + com.mrgregles.bsp_core.totem.TotemUpgrades.levelRoman(Integer.parseInt(kv[1])));
                        }
                        tooltip.add(net.minecraft.network.chat.Component.translatable("jade.bsp_core.tank_powers", list).withStyle(net.minecraft.ChatFormatting.GOLD));
                    }
                } else {
                    tooltip.add(net.minecraft.network.chat.Component.translatable("jade.bsp_core.tank_unformed").withStyle(net.minecraft.ChatFormatting.YELLOW));
                }
                if (d.contains("PortMode")) {
                    var mode = com.mrgregles.bsp_core.tank.TankPortBlockEntity.Mode.values()[Math.min(2, Math.max(0, d.getByte("PortMode")))];
                    tooltip.add(net.minecraft.network.chat.Component.translatable("jade.bsp_core.tank_port", net.minecraft.network.chat.Component.translatable(mode.key()), d.getInt("PortIn"), d.getInt("PortOut"))
                            .withStyle(net.minecraft.ChatFormatting.GOLD));
                }
            } else if (d.contains("AccFormed")) {
                if (d.getBoolean("AccFormed")) {
                    tooltip.add(net.minecraft.network.chat.Component.translatable("jade.bsp_core.accelerator", d.getInt("AccLinks"), d.getInt("AccMax"), d.getInt("AccIn"), d.getInt("AccOut"))
                            .withStyle(d.getInt("AccOut") > 0 ? net.minecraft.ChatFormatting.AQUA : net.minecraft.ChatFormatting.GRAY));
                    tooltip.add(net.minecraft.network.chat.Component.translatable("jade.bsp_core.link_rf", String.format("%,d", d.getInt("LinkRf")), String.format("%,d", com.mrgregles.bsp_core.link.LinkEnergy.capacity())).withStyle(net.minecraft.ChatFormatting.GOLD));
                } else {
                    tooltip.add(net.minecraft.network.chat.Component.translatable(d.getInt("AccMissing") > 0 ? "jade.bsp_core.accelerator_unformed" : "jade.bsp_core.accelerator_hole", d.getInt("AccMissing")).withStyle(net.minecraft.ChatFormatting.YELLOW));
                }
            } else if (d.contains("PortFormed")) {
                if (!d.getBoolean("PortFormed")) {
                    tooltip.add(net.minecraft.network.chat.Component.translatable("jade.bsp_core.decelerator_port_loose").withStyle(net.minecraft.ChatFormatting.YELLOW));
                } else {
                    int out = d.getInt("PortOut");
                    tooltip.add(net.minecraft.network.chat.Component.translatable(out > 0 ? "jade.bsp_core.decelerator_port" : "jade.bsp_core.decelerator_port_idle", out).withStyle(out > 0 ? net.minecraft.ChatFormatting.AQUA : net.minecraft.ChatFormatting.GRAY));
                }
            } else if (d.contains("FrameFormed")) {
                tooltip.add(net.minecraft.network.chat.Component.translatable(d.getBoolean("FrameFormed") ? "jade.bsp_core.accelerator_frame" : "jade.bsp_core.accelerator_frame_loose")
                        .withStyle(d.getBoolean("FrameFormed") ? net.minecraft.ChatFormatting.AQUA : net.minecraft.ChatFormatting.YELLOW));
            } else if (d.contains("DecFormed")) {
                if (!d.getBoolean("DecFormed")) {
                    tooltip.add(net.minecraft.network.chat.Component.translatable("jade.bsp_core.decelerator_unformed").withStyle(net.minecraft.ChatFormatting.YELLOW));
                }
                if (d.contains("DecLink")) {
                    tooltip.add(net.minecraft.network.chat.Component.translatable("jade.bsp_core.decelerator_linked", d.getString("DecLink"), d.getInt("DecIn"), d.getInt("DecOut"))
                            .withStyle(d.getInt("DecIn") > 0 ? net.minecraft.ChatFormatting.AQUA : net.minecraft.ChatFormatting.GRAY));
                    tooltip.add(net.minecraft.network.chat.Component.translatable("jade.bsp_core.link_rf", String.format("%,d", d.getInt("LinkRf")), String.format("%,d", com.mrgregles.bsp_core.link.LinkEnergy.capacity())).withStyle(net.minecraft.ChatFormatting.GOLD));
                } else {
                    tooltip.add(net.minecraft.network.chat.Component.translatable("jade.bsp_core.decelerator_unlinked").withStyle(net.minecraft.ChatFormatting.GRAY));
                }
            } else if (d.contains("InjRate")) {
                int rate = d.getInt("InjRate");
                tooltip.add((rate > 0 ? net.minecraft.network.chat.Component.translatable("jade.bsp_core.injector", rate, String.format("%.1f", d.getDouble("InjFactor")))
                        : net.minecraft.network.chat.Component.translatable("jade.bsp_core.injector_idle")).withStyle(rate > 0 ? net.minecraft.ChatFormatting.AQUA : net.minecraft.ChatFormatting.GRAY));
                if (rate > 0) {
                    var block = d.contains("InjMachine") ? net.minecraftforge.registries.ForgeRegistries.BLOCKS.getValue(new net.minecraft.resources.ResourceLocation(d.getString("InjMachine"))) : null;
                    if (block == null) {
                        tooltip.add(net.minecraft.network.chat.Component.translatable("jade.bsp_core.injector_no_machine").withStyle(net.minecraft.ChatFormatting.YELLOW));
                    } else if (d.getBoolean("InjUnformed")) {
                        tooltip.add(net.minecraft.network.chat.Component.translatable("jade.bsp_core.injector_unformed", block.getName()).withStyle(net.minecraft.ChatFormatting.YELLOW));
                    } else if (d.getBoolean("InjRefused")) {
                        tooltip.add(net.minecraft.network.chat.Component.translatable("jade.bsp_core.injector_refused", block.getName()).withStyle(net.minecraft.ChatFormatting.YELLOW));
                    } else {
                        tooltip.add(net.minecraft.network.chat.Component.translatable("jade.bsp_core.injector_machine", block.getName(), String.format("%.1f", d.getDouble("InjMachineFactor"))).withStyle(net.minecraft.ChatFormatting.AQUA));
                    }
                }
            } else if (d.contains("BoostRate")) {
                tooltip.add(net.minecraft.network.chat.Component.translatable("jade.bsp_core.boost", d.getInt("BoostRate"), String.format("%.1f", d.getDouble("BoostFactor"))).withStyle(net.minecraft.ChatFormatting.AQUA));
            }
        }

        @Override
        public net.minecraft.resources.ResourceLocation getUid() {
            return UID;
        }
    }

    private static Accessor<?> redirect(IWailaClientRegistration registration, @Nullable Accessor<?> accessor) {
        if (!(accessor instanceof BlockAccessor target)) {
            return accessor;
        }
        BlockState state = target.getBlockState();
        if (target.getBlockEntity() instanceof DecoyTotemBlockEntity decoy) {
            if (decoy.isActive() && !decoy.isOwner(target.getPlayer())) {
                return registration.blockAccessor().from(target).blockState(ModBlocks.SHATTER_TOTEM.get().defaultBlockState()
                        .setValue(ShatterTotemBlock.FACING, state.getValue(DecoyTotemBlock.FACING))).build();
            }
            return accessor;
        }
        if (state.is(ModBlocks.MARKET_STALL.get()) && state.getValue(com.mrgregles.bsp_core.shop.MarketStallBlock.HALF) == net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER) {
            BlockPos lowerPos = target.getPosition().below();
            BlockEntity lower = target.getLevel().getBlockEntity(lowerPos);
            if (lower != null) {
                BlockHitResult old = target.getHitResult();
                return registration.blockAccessor().from(target)
                        .hit(new BlockHitResult(old.getLocation(), old.getDirection(), lowerPos, old.isInside()))
                        .blockState(lower.getBlockState()).blockEntity(lower).build();
            }
        }
        if (state.hasProperty(StructurePartBlock.FORMED) && state.getValue(StructurePartBlock.FORMED)) {
            BlockEntity controller = controllerOf(target.getLevel(), target.getPosition());
            if (controller != null && !controller.getBlockPos().equals(target.getPosition())) {
                BlockHitResult old = target.getHitResult();
                return registration.blockAccessor().from(target)
                        .hit(new BlockHitResult(old.getLocation(), old.getDirection(), controller.getBlockPos(), old.isInside()))
                        .blockState(controller.getBlockState()).blockEntity(controller).build();
            }
        }
        return accessor;
    }

    private static BlockPos lastPart = BlockPos.ZERO, lastController;
    private static long lastLook = Long.MIN_VALUE;

    /** The controller of the assembled machine that {@code part} belongs to. The answer is kept for a second, as Jade asks every tick. */
    @Nullable
    private static BlockEntity controllerOf(Level level, BlockPos part) {
        long now = level.getGameTime();
        if (!part.equals(lastPart) || now - lastLook >= 20 || now < lastLook) {
            lastPart = part.immutable();
            lastLook = now;
            lastController = null;
            search:
            for (int cx = (part.getX() >> 4) - 1; cx <= (part.getX() >> 4) + 1; cx++) {
                for (int cz = (part.getZ() >> 4) - 1; cz <= (part.getZ() >> 4) + 1; cz++) {
                    LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
                    if (chunk == null) {
                        continue;
                    }
                    for (BlockEntity be : chunk.getBlockEntities().values()) {
                        if (owns(be, part)) {
                            lastController = be.getBlockPos();
                            break search;
                        }
                    }
                }
            }
        }
        return lastController == null ? null : level.getBlockEntity(lastController);
    }

    private static boolean owns(BlockEntity be, BlockPos part) {
        if (be.getBlockPos().equals(part)) {
            return be instanceof MultiblockControllerBlockEntity || be instanceof CoinFactoryBlockEntity;
        }
        if (be instanceof CoinFactoryBlockEntity factory) {
            return factory.isFormed() && factory.parts().stream().anyMatch(p -> p.pos().equals(part));
        }
        if (be instanceof MultiblockControllerBlockEntity machine && machine.isFormed()) {
            if (machine.parts().stream().anyMatch(p -> p.pos().equals(part))) {
                return true;
            }
            if (machine instanceof MagneticCentrifugeBlockEntity centrifuge) {
                for (int n = 1; n < centrifuge.layers(); n++) {
                    if (centrifuge.upperLayer(n).stream().anyMatch(p -> p.pos().equals(part))) {
                        return true;
                    }
                }
            }
        }
        return false;
    }
}
