package com.mrgregles.bsp_core.relocation.machine;

import com.mrgregles.bsp_core.plasma.PlasmaAccess;
import com.mrgregles.bsp_core.plasma.PlasmaReceiver;
import com.mrgregles.bsp_core.registry.ModBlockEntities;
import com.mrgregles.bsp_core.relocation.Freeze;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.energy.IEnergyStorage;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntUnaryOperator;

/**
 * A Relocation Input Port's inside. Set to energy it hands cables a store that only fills; set to plasma it is a receiver a Plasma
 * Interface feeds. Either way what comes in is shared out at once, evenly over the core's Energy Cells or Plasma Reservoirs, those that
 * count in full before the far ones that count half. It keeps nothing, passes on whatever it is brought and gives nothing back.
 */
public class InputPortBlockEntity extends PartBlockEntity implements PlasmaReceiver {
    /** How long the found cells or reservoirs are used before they are looked up again, in ticks. */
    private static final int LOOK_AGAIN = 20;

    private LazyOptional<IEnergyStorage> cap = LazyOptional.of(this::intake);
    /** The parts it fills, the near ones first and then the far ones, as found by the walk {@link #seen} at {@link #lookedAt}. */
    private List<BlockPos> near = List.of(), far = List.of();
    @Nullable
    private CoreStructure seen;
    private long lookedAt = Long.MIN_VALUE;
    /** What came in: the sum since {@link #since}, and the last full second's rate. */
    private long sum, since = Long.MIN_VALUE;
    private int rate;

    public InputPortBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.RELOCATION_INPUT_PORT.get(), pos, state);
    }

    public InputPortBlock.Type type() {
        return InputPortBlock.type(getBlockState());
    }

    /** Sets what the port takes, for a player who may; false when they may not, or it is no type to set. */
    public boolean set(ServerPlayer player, InputPortBlock.Type type) {
        if (type == InputPortBlock.Type.NONE || !UpgradeBayBlock.may(player, this)) {
            return false;
        }
        return set(type);
    }

    /** Sets what the port takes: cables beside it hear the block change and look at it again. */
    public boolean set(InputPortBlock.Type type) {
        if (level == null || level.isClientSide || Freeze.guards(level, worldPosition)) {
            return false;
        }
        if (type != type()) {
            forget();
            cap.invalidate(); // a cable that kept the old way in lets go of it
            cap = LazyOptional.of(this::intake);
            level.setBlock(worldPosition, getBlockState().setValue(InputPortBlock.TYPE, type), Block.UPDATE_ALL);
        }
        return true;
    }

    private void forget() {
        seen = null;
        near = far = List.of();
        sum = 0;
        rate = 0;
        since = Long.MIN_VALUE;
    }

    // ---- where it goes

    /** The core the port is joined to, or null. */
    @Nullable
    public BlockPos core() {
        return level == null ? null : CoreStructures.owner(level, worldPosition);
    }

    private static PartKind fills(InputPortBlock.Type type) {
        return type == InputPortBlock.Type.ENERGY ? PartKind.CELL : PartKind.RESERVOIR;
    }

    /** Looks up the parts to fill: again once a second, and when the core has walked its machine since. */
    private void look(ServerLevel sl) {
        long now = sl.getGameTime();
        BlockPos core = core();
        CoreStructure s = core == null ? null : CoreStructures.last(sl, core);
        if (s != null && s == seen && now >= lookedAt && now - lookedAt < LOOK_AGAIN) {
            return;
        }
        seen = s;
        lookedAt = now;
        List<BlockPos> full = new ArrayList<>(), half = new ArrayList<>();
        if (s != null) {
            for (BlockPos p : s.parts(sl, fills(type()))) {
                (s.weight(p) < 1 ? half : full).add(p);
            }
        }
        near = full;
        far = half;
    }

    /** One part that takes what comes in. */
    private record Store(int room, IntUnaryOperator put) {}

    private List<Store> stores(ServerLevel sl, List<BlockPos> at) {
        List<Store> out = new ArrayList<>(at.size());
        for (BlockPos p : at) {
            if (!sl.isLoaded(p) || Freeze.guards(sl, p)) {
                continue;
            }
            if (sl.getBlockEntity(p) instanceof EnergyCellBlockEntity c && type() == InputPortBlock.Type.ENERGY) {
                add(out, c.getMaxEnergyStored() - c.getEnergyStored(), n -> c.receiveEnergy(n, false));
            } else if (sl.getBlockEntity(p) instanceof PlasmaReservoirBlockEntity r && type() == InputPortBlock.Type.PLASMA) {
                add(out, r.capacity() - r.stored(), r::fill);
            }
        }
        return out;
    }

    private static void add(List<Store> out, int room, IntUnaryOperator put) {
        if (room > 0) {
            out.add(new Store(room, put));
        }
    }

    /** Takes up to {@code max} into the machine; returns how much went in (would go in, when {@code simulate}). */
    private int take(int max, boolean simulate) {
        if (max <= 0 || type() == InputPortBlock.Type.NONE || !(level instanceof ServerLevel sl) || Freeze.guards(sl, worldPosition)) {
            return 0;
        }
        look(sl);
        int left = max;
        for (List<BlockPos> group : List.of(near, far)) {
            if (left > 0 && !group.isEmpty()) {
                left -= share(stores(sl, group), left, simulate);
            }
        }
        int in = max - left;
        if (!simulate && in > 0) {
            count(sl.getGameTime(), in);
        }
        return in;
    }

    /** Shares {@code amount} evenly: the fullest first, so what one has no room for goes to the others. */
    private static int share(List<Store> stores, int amount, boolean simulate) {
        stores.sort(java.util.Comparator.comparingInt(Store::room));
        int left = amount;
        for (int i = 0; i < stores.size() && left > 0; i++) {
            Store s = stores.get(i);
            int among = stores.size() - i, each = left / among + (left % among > 0 ? 1 : 0), give = Math.min(each, s.room());
            left -= simulate ? give : s.put().applyAsInt(give);
        }
        return amount - left;
    }

    // ---- energy

    private IEnergyStorage intake() {
        return new IEnergyStorage() {
            @Override
            public int receiveEnergy(int max, boolean simulate) {
                return type() == InputPortBlock.Type.ENERGY ? take(max, simulate) : 0;
            }

            @Override
            public int extractEnergy(int max, boolean simulate) {
                return 0;
            }

            /** The port itself is always empty: some cables compare this with the room to judge what to send. */
            @Override
            public int getEnergyStored() {
                return 0;
            }

            @Override
            public int getMaxEnergyStored() {
                return type() == InputPortBlock.Type.ENERGY ? take(Integer.MAX_VALUE, true) : 0;
            }

            @Override
            public boolean canExtract() {
                return false;
            }

            @Override
            public boolean canReceive() {
                return type() == InputPortBlock.Type.ENERGY;
            }
        };
    }

    @Override
    public <T> LazyOptional<T> getCapability(Capability<T> c, @Nullable Direction side) {
        return c == ForgeCapabilities.ENERGY && type() == InputPortBlock.Type.ENERGY ? cap.cast() : super.getCapability(c, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        cap.invalidate();
    }

    @Override
    public void reviveCaps() {
        super.reviveCaps();
        cap = LazyOptional.of(this::intake);
    }

    // ---- plasma

    @Override
    public boolean accepts(BlockPos from, BlockState state, Direction d) {
        return type() == InputPortBlock.Type.PLASMA;
    }

    @Override
    public int wanted() {
        return type() == InputPortBlock.Type.PLASMA ? take(Integer.MAX_VALUE, true) : 0;
    }

    /** Plasma powers do not matter here: a jump burns the plasma. */
    @Override
    public void feed(BlockPos master, int[] offeredByOrdinal, int repeaters, int pressurePerTick, int movedMB, PlasmaAccess access,
                     @Nullable com.mrgregles.bsp_core.plasma.Anchor anchor) {
        if (type() == InputPortBlock.Type.PLASMA) {
            take(movedMB, false);
        }
    }

    // ---- what its screen and Jade show

    private void count(long now, int in) {
        long gone = now - since;
        if (since == Long.MIN_VALUE || gone < 0 || gone >= 40) {
            since = now;
            sum = 0;
            rate = 0;
        } else if (gone >= 20) {
            rate = (int) Math.min(Integer.MAX_VALUE, sum / gone);
            since = now;
            sum = 0;
        }
        sum += in;
    }

    /** FE or mB a tick coming in, over the last second or so; 0 once nothing has come for two. */
    public int rate() {
        if (level == null || since == Long.MIN_VALUE) {
            return 0;
        }
        long gone = level.getGameTime() - since;
        return gone < 0 || gone >= 40 ? 0 : gone >= 20 ? (int) Math.min(Integer.MAX_VALUE, sum / gone) : rate;
    }

    /** Everything the port's screen shows. {@code open}: the screen opens for it, not only refreshes. */
    public CompoundTag view(boolean open) {
        CompoundTag t = new CompoundTag();
        t.putBoolean("Open", open);
        t.putInt("Type", type().ordinal());
        t.putInt("Rate", rate());
        BlockPos core = core();
        t.putBoolean("Joined", core != null);
        CoreStructure s = core == null || !(level instanceof ServerLevel) ? null : CoreStructures.last(level, core);
        if (s != null && type() != InputPortBlock.Type.NONE) {
            ServerLevel sl = (ServerLevel) level;
            boolean fe = type() == InputPortBlock.Type.ENERGY;
            t.putInt("Count", s.parts(sl, fills(type())).size());
            t.putLong("Have", fe ? s.energy(sl) : s.plasma(sl));
            t.putLong("Room", fe ? s.energyCapacity(sl) : s.plasmaCapacity(sl));
        }
        return t;
    }
}
