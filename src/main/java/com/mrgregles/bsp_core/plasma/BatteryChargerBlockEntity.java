package com.mrgregles.bsp_core.plasma;

import com.mrgregles.bsp_core.BSPConfig;
import com.mrgregles.bsp_core.registry.ModBlockEntities;
import com.mrgregles.bsp_core.totem.TotemUpgrades.Buff;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.items.ItemStackHandler;

import javax.annotation.Nullable;
import java.util.Arrays;

/**
 * Fed by an interface like a projector. Each second it pours its tank into the battery or cell in its
 * slot, and refreshes the levels of the powers stamped into that item to what the interface offers.
 * Stamping is chosen on its screen; a stamped power keeps its level until the item is emptied.
 */
public class BatteryChargerBlockEntity extends BlockEntity implements PlasmaReceiver {
    private static final int FEED_TICKS = 50;
    private final ItemStackHandler items = new ItemStackHandler(1) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return PlasmaItems.isChargeable(stack) && !com.mrgregles.bsp_core.raid.RaidMark.isKitItem(stack);
        }

        @Override
        public int getSlotLimit(int slot) {
            return 1;
        }

        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
            // clients draw the item in the cradle, so they hear when it is put in, taken out or swapped (not every second it fills)
            if (level != null && !level.isClientSide && getStackInSlot(0).getItem() != shownItem) {
                shownItem = getStackInSlot(0).getItem();
                level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
            }
        }
    };
    @Nullable
    private net.minecraft.world.item.Item shownItem;
    private int tank, delivered;
    /** mB/t each network brings; {@link #delivered} is what they add up to. */
    private final SourceSums feeds = new SourceSums();
    private final int[] offered = new int[Buff.values().length];
    private PlasmaAccess access = new PlasmaAccess();
    @Nullable
    private BlockPos source;
    private long fedAt = -1000;
    private boolean signal, filling;

    /**
     * What pipes see: an empty battery or cell may go in while the cradle is empty, and comes out once it is full, from any side but
     * the back (the cable's side). Charging itself still needs the plasma run; this only moves the items.
     */
    private final net.minecraftforge.items.IItemHandler automation = new net.minecraftforge.items.IItemHandler() {
        @Override
        public int getSlots() {
            return 1;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return items.getStackInSlot(0);
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            if (!isItemValid(slot, stack) || !items.getStackInSlot(0).isEmpty()) {
                return stack;
            }
            return items.insertItem(0, stack, simulate);
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            ItemStack in = items.getStackInSlot(0);
            if (in.isEmpty() || PlasmaItems.stored(in) < PlasmaItems.capacity(in)) {
                return ItemStack.EMPTY; // not full yet: the charger keeps it
            }
            return items.extractItem(0, amount, simulate);
        }

        @Override
        public int getSlotLimit(int slot) {
            return 1;
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return PlasmaItems.isChargeable(stack) && PlasmaItems.stored(stack) < PlasmaItems.capacity(stack);
        }
    };
    private net.minecraftforge.common.util.LazyOptional<net.minecraftforge.items.IItemHandler> automationCap = net.minecraftforge.common.util.LazyOptional.of(() -> automation);

    public BatteryChargerBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.BATTERY_CHARGER.get(), pos, state);
    }

    @Override
    public <T> net.minecraftforge.common.util.LazyOptional<T> getCapability(net.minecraftforge.common.capabilities.Capability<T> cap, @Nullable net.minecraft.core.Direction side) {
        if (cap == net.minecraftforge.common.capabilities.ForgeCapabilities.ITEM_HANDLER && (side == null || !getBlockState().hasProperty(BatteryChargerBlock.FACING) || side != BatteryChargerBlock.back(getBlockState()))) {
            return automationCap.cast();
        }
        return super.getCapability(cap, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        automationCap.invalidate();
    }

    /** An invalidated LazyOptional stays dead: make a new one when Forge revives this charger's capabilities. */
    @Override
    public void reviveCaps() {
        super.reviveCaps();
        automationCap = net.minecraftforge.common.util.LazyOptional.of(() -> automation);
    }

    public ItemStackHandler getItems() {
        return items;
    }

    public int capacity() {
        return BSPConfig.getOr(BSPConfig.CHARGER_TANK, 4000);
    }

    public int tank() {
        return tank;
    }

    public int delivered() {
        return signal ? delivered : 0;
    }

    public boolean hasSignal() {
        return signal;
    }

    public boolean isFilling() {
        return filling;
    }

    public int offered(Buff b) {
        return signal ? offered[b.ordinal()] : 0;
    }

    public boolean mayEdit(net.minecraft.world.entity.player.Player player) {
        return access.editors.isEmpty() || access.editors.contains(player.getUUID()) || com.mrgregles.bsp_core.admin.Admins.isAdmin(player);
    }

    /** Whether the player may open the charger: an owner or a Machines friend of a totem on its interface, or an admin; anyone when nothing feeds it. */
    public boolean mayUse(net.minecraft.world.entity.player.Player player) {
        return !signal || access.users.isEmpty() || access.users.contains(player.getUUID()) || com.mrgregles.bsp_core.admin.Admins.isAdmin(player);
    }

    /** Only through the back: the cable must sit behind the charger. */
    @Override
    public boolean accepts(BlockPos from, BlockState state, net.minecraft.core.Direction d) {
        return state.hasProperty(BatteryChargerBlock.FACING) && d == state.getValue(BatteryChargerBlock.FACING);
    }

    @Override
    public int wanted() {
        return Math.max(0, capacity() - tank);
    }

    @Override
    public void feed(BlockPos master, int[] offeredByOrdinal, int repeaters, int deliveredPerTick, int movedMB, PlasmaAccess access, @Nullable Anchor anchor) {
        long now = level == null ? 0 : level.getGameTime();
        feeds.put(master, deliveredPerTick, now);
        if (deliveredPerTick <= 0 && movedMB <= 0 && feeds.sum(now) > 0) {
            return; // a network with nothing to give, beside one that feeds the charger: it does not take the charger's powers away
        }
        source = master.immutable();
        System.arraycopy(offeredByOrdinal, 0, offered, 0, offered.length);
        delivered = feeds.sum(now);
        this.access = access;
        tank = Math.min(capacity(), tank + movedMB);
        fedAt = now;
        setChanged();
    }

    /** Stamps or clears power {@code buff} on the item in the slot, if the item may hold it and has room. */
    public void stamp(Buff buff) {
        ItemStack stack = items.getStackInSlot(0);
        if (stack.isEmpty() || !Arrays.asList(PlasmaItems.allowed(stack)).contains(buff)) {
            return;
        }
        int[] p = PlasmaItems.powers(stack);
        if (p[buff.ordinal()] > 0) {
            PlasmaItems.setPower(stack, buff, 0);
        } else if (PlasmaItems.powerCount(stack) < PlasmaItems.maxPowers(stack) && offered[buff.ordinal()] > 0) {
            PlasmaItems.setPower(stack, buff, offered[buff.ordinal()]);
        }
        items.setStackInSlot(0, stack);
    }

    public void serverTick(ServerLevel sl) {
        if (sl.getGameTime() % 20 != 0) {
            return;
        }
        boolean fed = source != null && sl.getGameTime() - fedAt <= FEED_TICKS, wasFilling = filling;
        filling = false;
        ItemStack stack = items.getStackInSlot(0);
        if (!stack.isEmpty()) {
            int stored = PlasmaItems.stored(stack), move = Math.min(tank, PlasmaItems.capacity(stack) - stored);
            if (move > 0) {
                PlasmaItems.setStored(stack, stored + move);
                tank -= move;
                filling = true;
            }
            if (fed) { // stamped powers follow the totem's current level while the item sits in a fed charger
                int[] p = PlasmaItems.powers(stack);
                for (Buff b : PlasmaItems.allowed(stack)) {
                    if (p[b.ordinal()] > 0 && offered[b.ordinal()] > 0 && offered[b.ordinal()] != p[b.ordinal()]) {
                        PlasmaItems.setPower(stack, b, offered[b.ordinal()]);
                    }
                }
            }
            items.setStackInSlot(0, stack);
        }
        if (fed != signal || wasFilling != filling) {
            signal = fed;
            sl.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
        setChanged();
    }

    private void write(CompoundTag tag) {
        tag.put("Items", items.serializeNBT());
        tag.putInt("Tank", tank);
        tag.putBoolean("Signal", signal);
        tag.putBoolean("Filling", filling);
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        write(tag);
        tag.putLong("FedAt", fedAt);
        tag.putInt("Delivered", delivered);
        tag.putIntArray("Offered", offered);
        if (source != null) {
            tag.putLong("Source", source.asLong());
        }
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        if (tag.contains("Items")) {
            items.deserializeNBT(tag.getCompound("Items"));
        }
        tank = tag.getInt("Tank");
        signal = tag.getBoolean("Signal");
        filling = tag.getBoolean("Filling");
        fedAt = tag.contains("FedAt") ? tag.getLong("FedAt") : -1000;
        delivered = tag.getInt("Delivered");
        int[] o = tag.getIntArray("Offered");
        // a save from before a power was added is shorter: keep what it has
        System.arraycopy(o, 0, offered, 0, Math.min(o.length, offered.length));
        source = tag.contains("Source") ? BlockPos.of(tag.getLong("Source")) : null;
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
