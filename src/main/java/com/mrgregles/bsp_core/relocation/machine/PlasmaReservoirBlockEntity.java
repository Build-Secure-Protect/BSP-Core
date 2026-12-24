package com.mrgregles.bsp_core.relocation.machine;

import com.mrgregles.bsp_core.BSPConfig;
import com.mrgregles.bsp_core.plasma.PlasmaAccess;
import com.mrgregles.bsp_core.plasma.PlasmaReceiver;
import com.mrgregles.bsp_core.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;

/**
 * A Relocation Plasma Reservoir: Wave Plasma filled by plasma cables, like any receiver an interface feeds (Q33:
 * {@code relocation.reservoirMB}, 100,000 by default). Plasma powers do not matter here: a move burns the plasma.
 */
public class PlasmaReservoirBlockEntity extends PartBlockEntity implements PlasmaReceiver {
    private int stored;
    /** The fill clients last saw, in 64ths (RL-13b2: the plasma body's height); a change of a 64th sends an update. */
    private int shown = -1;

    public PlasmaReservoirBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.RELOCATION_PLASMA_RESERVOIR.get(), pos, state);
    }

    public int capacity() {
        return BSPConfig.getOr(BSPConfig.RELOCATION_RESERVOIR_MB, 100_000);
    }

    public int stored() {
        return Math.min(stored, capacity());
    }

    /** Adds up to {@code mb}; returns what went in. */
    public int fill(int mb) {
        int in = Math.max(0, Math.min(mb, capacity() - stored));
        if (in > 0) {
            stored += in;
            setChanged();
            show();
        }
        return in;
    }

    /** Takes up to {@code mb}; returns what came out. */
    public int drain(int mb) {
        int out = Math.max(0, Math.min(mb, stored));
        if (out > 0) {
            stored -= out;
            setChanged();
            show();
        }
        return out;
    }

    @Override
    public int wanted() {
        return Math.max(0, capacity() - stored);
    }

    @Override
    public void feed(BlockPos master, int[] offeredByOrdinal, int repeaters, int pressurePerTick, int movedMB, PlasmaAccess access,
                     @Nullable com.mrgregles.bsp_core.plasma.Anchor anchor) {
        fill(movedMB);
    }

    /** How full it is, 0 to 1: on a client, as the server last sent it. */
    public float fullness() {
        return capacity() <= 0 ? 0 : Math.min(1f, stored / (float) capacity());
    }

    private void show() {
        int now = Math.round(fullness() * 64);
        if (now != shown && level != null && !level.isClientSide) {
            shown = now;
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
        }
    }

    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag t = new CompoundTag();
        t.putInt("Plasma", stored);
        return t;
    }

    @Override
    public net.minecraft.network.protocol.Packet<net.minecraft.network.protocol.game.ClientGamePacketListener> getUpdatePacket() {
        return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putInt("Plasma", stored);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        stored = tag.getInt("Plasma");
    }
}
