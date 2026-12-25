package com.mrgregles.bsp_core.projector;

import com.mrgregles.bsp_core.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;

/**
 * What a cable is carrying, as the interface feeding its run last reported: mB per tick, the side the
 * plasma comes in and the side it goes out. Never ticks; synced to clients when it changes so the
 * renderer can show the level inside the pipe and which way it runs.
 */
public class PlasmaCableBlockEntity extends BlockEntity {
    /** What one end of a cable does, set with the wrench. */
    public enum End {
        NORMAL, OUTPUT, INPUT, OFF, LINK;

        public String key() {
            return "gui.bsp_core.wrench.end." + name().toLowerCase(java.util.Locale.ROOT);
        }

        /** Plasma may leave the cable through this end. */
        public boolean out() {
            return this == NORMAL || this == OUTPUT || this == LINK;
        }

        /** Plasma may enter the cable through this end. */
        public boolean in() {
            return this == NORMAL || this == INPUT || this == LINK;
        }
    }

    public static final String TAG_ENDS = "Ends";
    private final byte[] ends = new byte[6];
    private int flow;
    /** Each network's flow through this cable; {@link #flow} is what they add up to. */
    private final com.mrgregles.bsp_core.plasma.SourceSums flows = new com.mrgregles.bsp_core.plasma.SourceSums();
    @Nullable
    private Direction in, out;
    /** Game time of the last report (synced about every two seconds while flowing): a cable nobody reports to any more drains on the client. */
    private long at = -1000, syncedAt = -1000;
    /** Ticks between confirmations of an unchanged flow; the cable renderer drains a cable it has not heard of for longer. */
    public static final int KEEP_ALIVE = 100;

    public PlasmaCableBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.PLASMA_CABLE.get(), pos, state);
    }

    /** mB per tick through this cable, from every network on it. On the server 0 once nobody has reported for a while; a client drains it by {@link #age}. */
    public int flow() {
        return level != null && !level.isClientSide && age() > com.mrgregles.bsp_core.plasma.SourceSums.FRESH ? 0 : flow;
    }

    public End end(Direction d) {
        int i = ends[d.get3DDataValue()];
        return i < 0 || i >= End.values().length ? End.NORMAL : End.values()[i];
    }

    /** Whether any end is set to something other than Normal. */
    public boolean anyEndSet() {
        for (byte b : ends) {
            if (b != 0) {
                return true;
            }
        }
        return false;
    }

    public byte[] ends() {
        return ends.clone();
    }

    public void setEnds(byte[] values) {
        for (int i = 0; i < 6 && i < values.length; i++) {
            ends[i] = (byte) Math.max(0, Math.min(End.values().length - 1, values[i]));
        }
        sync();
    }

    public void setEnd(Direction d, End end) {
        ends[d.get3DDataValue()] = (byte) end.ordinal();
        sync();
    }

    private void sync() {
        if (level != null) {
            com.mrgregles.bsp_core.plasma.RunChanges.bump(level, worldPosition); // an end changed: the run changed here
        }
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
        }
    }

    @Nullable
    public Direction in() {
        return in;
    }

    @Nullable
    public Direction out() {
        return out;
    }

    /**
     * Server: called once a second by every network whose walk comes through here, with the block that owns it; syncs only on a change.
     * The way the plasma runs is the largest network's. One that sends nothing through (an interface with no extractor) changes nothing.
     */
    public void report(BlockPos source, int flow, @Nullable Direction in, @Nullable Direction out) {
        long now = level == null ? 0 : level.getGameTime();
        flows.put(source, flow, now);
        int sum = flows.sum(now);
        boolean leads = sum == 0 || (flow > 0 && flow >= flows.largest(now) && (flow * 2L > sum || this.in == null || this.flow == 0));
        show(sum, leads ? in : this.in, leads ? out : this.out, now);
    }

    /** Server: empties the cable at once (a neighbour on its run was broken); the networks still on it fill it again within a second. */
    public void clear() {
        flows.clear();
        show(0, null, null, level == null ? 0 : level.getGameTime());
    }

    private void show(int flow, @Nullable Direction in, @Nullable Direction out, long now) {
        boolean changed = this.flow != flow || this.in != in || this.out != out;
        this.flow = flow;
        this.in = in;
        this.out = out;
        at = now;
        if (changed || (flow > 0 && now - syncedAt >= KEEP_ALIVE)) { // unchanged flow is only confirmed now and then, so a cut-off cable still drains on clients
            syncedAt = now;
            setChanged();
            if (level != null && !level.isClientSide) {
                level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
            }
        }
    }

    /** Ticks since the interface last spoke for this cable. */
    public long age() {
        return level == null ? Long.MAX_VALUE : level.getGameTime() - at;
    }

    private void write(CompoundTag tag) {
        tag.putInt("Flow", flow);
        tag.putByte("In", (byte) (in == null ? -1 : in.get3DDataValue()));
        tag.putByte("Out", (byte) (out == null ? -1 : out.get3DDataValue()));
        tag.putLong("At", at);
        tag.putByteArray(TAG_ENDS, ends.clone());
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        write(tag);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        flow = tag.getInt("Flow");
        in = tag.getByte("In") < 0 ? null : Direction.from3DDataValue(tag.getByte("In"));
        out = tag.getByte("Out") < 0 ? null : Direction.from3DDataValue(tag.getByte("Out"));
        at = tag.getLong("At");
        byte[] e = tag.getByteArray(TAG_ENDS);
        java.util.Arrays.fill(ends, (byte) 0);
        for (int i = 0; i < 6 && i < e.length; i++) {
            ends[i] = (byte) Math.max(0, Math.min(End.values().length - 1, e[i]));
        }
    }

    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = super.getUpdateTag();
        write(tag);
        return tag;
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
