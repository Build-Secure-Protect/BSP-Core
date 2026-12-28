package com.mrgregles.bsp_core.plasma;

import com.mrgregles.bsp_core.BSPConfig;
import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.List;

/**
 * The injector's state: what arrives, and the extra ticks it gives a machine from another mod.
 * <p>It is a {@link PlasmaReceiver} like a Projector Base, but keeps no tank: it asks for the top of the speed curve every
 * second and what actually arrives ({@code movedMB / 20}) is its rate. The rate is only good for {@link #FEED_TICKS} after
 * the last feed, so a cut cable or a stolen totem drops the machine back to normal speed within a second or two.
 * <p>BSP-Core blocks (namespace {@code bsp_core}) read the injector themselves through {@link PlasmaBoost#rate}, so they
 * keep their fuel, lava and RF accounting. Any other block entity with a ticker is ticked {@code factor - 1} extra times per
 * tick (carried fractionally), the way a time accelerator does, when {@code plasma.injectorForeign} allows it and the block
 * is not in {@code plasma.injectorBlacklist}. Machines that run on real time rather than ticks are not sped up by that.
 */
public class PlasmaInjectorBlockEntity extends BlockEntity implements PlasmaReceiver {
    private static final int FEED_TICKS = 50;
    /** Set while this injector is ticking its target, so an accelerated block can never accelerate back. */
    private static boolean accelerating;

    private int rate, syncedRate = -1;
    /** mB each network moved in with its last feed, and the level of Overclock that came with it: several on one run add up. */
    private final SourceSums fed = new SourceSums(), overclocks = new SourceSums();
    private long fedAt = -1000;
    /** Overclock level of the totem whose plasma arrives here (the network hands every receiver the feeding totem's power levels). */
    private int overclockLevel;
    private double carry;
    @Nullable
    private BlockPos source;
    /** Set at the first feed since the block was loaded: until then the saved rate counts. */
    private boolean spoken;

    public PlasmaInjectorBlockEntity(BlockPos pos, BlockState state) {
        this(ModBlockEntities.PLASMA_INJECTOR.get(), pos, state);
    }

    protected PlasmaInjectorBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    /**
     * Client side: mB/t arriving, for the renderers. The server sends every change, the end of the feed included, and nothing while the
     * rate stands still, so the last figure holds however long ago it came ({@link #rate} would run out after {@link #FEED_TICKS}).
     */
    public int shownRate() {
        return rate;
    }

    /** The block this injector serves. */
    public BlockPos target() {
        Direction d = getBlockState().hasProperty(PlasmaInjectorBlock.FACING) ? getBlockState().getValue(PlasmaInjectorBlock.FACING) : Direction.DOWN;
        return worldPosition.relative(d);
    }

    /** mB/t arriving now, or 0 when the feed has stopped. */
    public int rate() {
        if (level != null && !level.isClientSide && spoken) {
            return fed.sum(level.getGameTime()) / 20;
        }
        return level != null && level.getGameTime() - fedAt <= FEED_TICKS ? rate : 0;
    }

    /** The speed factor this injector gives: the plasma's curve, scaled by the feeding totem's Overclock. */
    public double factor() {
        return PlasmaBoost.apply(PlasmaBoost.factor(rate()), overclockScale());
    }

    @Nullable
    public BlockPos source() {
        return source;
    }

    @Override
    public boolean accepts(BlockPos from, BlockState state, Direction d) {
        return PlasmaInjectorBlock.joins(state, d);
    }

    @Override
    public int steadyNeed() {
        return PlasmaBoost.topRate();
    }

    /** Its boost goes by whole mB/t: less would be used up for nothing. */
    @Override
    public boolean takesTrickle() {
        return false;
    }

    @Override
    public int wanted() {
        // a second's worth of the most the curve rewards, less what another network on the run has just brought
        return Math.max(0, PlasmaBoost.topRate() * 20 - (level == null ? 0 : fed.saidAt(level.getGameTime())));
    }

    @Override
    public void feed(BlockPos master, int[] offeredByOrdinal, int repeaters, int pressurePerTick, int movedMB, PlasmaAccess access, @Nullable Anchor anchor) {
        long now = level == null ? 0 : level.getGameTime();
        fed.put(master, movedMB, now);
        overclocks.put(master, movedMB > 0 ? offeredByOrdinal[com.mrgregles.bsp_core.totem.TotemUpgrades.Buff.OVERCLOCK.ordinal()] : 0, now);
        spoken = true;
        if (movedMB > 0 || source == null) {
            source = master.immutable();
        }
        rate = fed.sum(now) / 20;
        overclockLevel = overclocks.largest(now); // the best Overclock among the totems feeding it
        fedAt = now;
        setChanged();
    }

    /** Overclock's scale for this injector: from the totem feeding it, 1.0 when none or when the feed has stopped. */
    public double overclockScale() {
        return rate() <= 0 ? 1.0 : com.mrgregles.bsp_core.totem.TotemAuras.overclockScale(overclockLevel);
    }

    public void serverTick(ServerLevel sl) {
        int now = rate();
        if (now != syncedRate && sl.getGameTime() % 10 == 0) {
            syncedRate = now;
            sl.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
        if (now <= 0 || accelerating) {
            carry = 0;
            return;
        }
        BlockPos t = target();
        if (!sl.isLoaded(t)) {
            return;
        }
        BlockState ts = sl.getBlockState(t);
        var id = ForgeRegistries.BLOCKS.getKey(ts.getBlock());
        if (id == null || BSPCore.MODID.equals(id.getNamespace()) || !BSPConfig.getOr(BSPConfig.INJECTOR_FOREIGN, true)
                || BSPConfig.getOr(BSPConfig.INJECTOR_BLACKLIST, List.<String>of()).contains(id.toString())) {
            return; // BSP-Core machines pull the rate themselves; the rest only if allowed
        }
        BlockEntity be = sl.getBlockEntity(t);
        if (be == null) {
            return;
        }
        BlockEntityTicker<BlockEntity> ticker = ticker(ts, sl, be);
        if (ticker == null) {
            return;
        }
        carry += factor() - 1.0;
        int extra = (int) carry;
        carry -= extra;
        accelerating = true;
        try {
            for (int i = 0; i < extra && !be.isRemoved() && sl.getBlockState(t) == ts; i++) {
                ticker.tick(sl, t, ts, be);
            }
        } finally {
            accelerating = false;
        }
    }

    /**
     * What this injector speeds up, for Jade: the machine's block and the speed it runs at. For a BSP-Core machine or factory slice
     * that is the machine's own figure from all its injectors, Overclock included; for another mod's machine, the extra ticks all the
     * fed injectors pointing at it give it together. {@code block} is null with no machine at the nozzle; {@code refused} when the
     * block cannot be sped up; {@code unformed} when it is a BSP-Core multiblock or factory slice that is not assembled.
     */
    public record Served(@Nullable net.minecraft.world.level.block.Block block, double factor, boolean refused, boolean unformed) {}

    public Served served(ServerLevel sl) {
        BlockPos t = target();
        if (!sl.isLoaded(t)) {
            return new Served(null, 1.0, false, false);
        }
        // BSP-Core machines: the block itself, or the controller of the multiblock or factory slice the target belongs to. Only chunks
        // already fully loaded are read (getChunkNow), so a look never waits on a chunk still loading.
        Served unformed = null;
        for (int cx = (t.getX() - 6) >> 4; cx <= (t.getX() + 6) >> 4; cx++) {
            for (int cz = (t.getZ() - 6) >> 4; cz <= (t.getZ() + 6) >> 4; cz++) {
                net.minecraft.world.level.chunk.LevelChunk chunk = sl.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) {
                    continue;
                }
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    if (be.getBlockPos().distManhattan(t) > 12) {
                        continue;
                    }
                    if (be instanceof com.mrgregles.bsp_core.machine.MultiblockControllerBlockEntity mc && !mc.isFormed()) {
                        if (unformed == null && (mc.getBlockPos().equals(t) || mc.parts().stream().anyMatch(part -> part.pos().equals(t)))) {
                            unformed = new Served(be.getBlockState().getBlock(), 1.0, false, true); // not ticking: its plasma figure is stale
                        }
                    } else if (be instanceof com.mrgregles.bsp_core.machine.MachineBlockEntity m && m.boostedAt(t)) {
                        return new Served(be.getBlockState().getBlock(), m.plasmaFactor(), false, false);
                    } else if (be instanceof com.mrgregles.bsp_core.coin.CoinFactoryBlockEntity slice && slice.hasCell(this)) {
                        if (slice.isFormed()) {
                            return new Served(be.getBlockState().getBlock(), slice.plasmaFactor(), false, false);
                        }
                        if (unformed == null) {
                            unformed = new Served(be.getBlockState().getBlock(), 1.0, false, true);
                        }
                    }
                }
            }
        }
        if (unformed != null) {
            return unformed;
        }
        BlockState ts = sl.getBlockState(t);
        var id = ForgeRegistries.BLOCKS.getKey(ts.getBlock());
        if (ts.isAir() || id == null) {
            return new Served(null, 1.0, false, false);
        }
        BlockEntity be = sl.getBlockEntity(t);
        boolean refused = BSPCore.MODID.equals(id.getNamespace()) || !BSPConfig.getOr(BSPConfig.INJECTOR_FOREIGN, true)
                || BSPConfig.getOr(BSPConfig.INJECTOR_BLACKLIST, List.<String>of()).contains(id.toString()) || be == null || ticker(ts, sl, be) == null;
        if (refused) {
            return new Served(ts.getBlock(), 1.0, true, false);
        }
        double total = 1.0; // each fed injector on it adds its own extra ticks
        for (Direction d : Direction.values()) {
            BlockPos q = t.relative(d);
            if (sl.isLoaded(q) && sl.getBlockEntity(q) instanceof PlasmaInjectorBlockEntity other && other.target().equals(t)) {
                total += other.factor() - 1.0;
            }
        }
        return new Served(ts.getBlock(), total, false, false);
    }

    @SuppressWarnings("unchecked")
    @Nullable
    private static BlockEntityTicker<BlockEntity> ticker(BlockState state, ServerLevel level, BlockEntity be) {
        return (BlockEntityTicker<BlockEntity>) state.getTicker(level, (BlockEntityType<BlockEntity>) be.getType());
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putInt("Rate", rate);
        tag.putLong("FedAt", fedAt);
        tag.putInt("Overclock", overclockLevel);
        if (source != null) {
            tag.putLong("Source", source.asLong());
        }
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        rate = tag.getInt("Rate");
        fedAt = tag.contains("FedAt") ? tag.getLong("FedAt") : -1000;
        overclockLevel = tag.getInt("Overclock");
        source = tag.contains("Source") ? BlockPos.of(tag.getLong("Source")) : null;
    }

    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("Rate", rate());
        tag.putLong("FedAt", fedAt); // the client reads rate() too, for the renderer
        return tag;
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
