package com.mrgregles.bsp_core.machine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.templates.FluidTank;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.List;

/**
 * Controller of a 3x3x3 multiblock machine with one fluid tank.
 *
 * <p>The structure is described by three layers of three strings, bottom layer first, each string a
 * row from the back of the structure to the front as seen from the controller's facing. The
 * controller is wherever the pattern has an 'X' (bottom layer, middle of the front edge). Characters are mapped to
 * blocks by {@link #blockFor(char)}; a space means "anything". The shape is re-checked once a second
 * and the machine only runs while it is complete.
 *
 * <p>Pipes connect to the controller itself: items by face mode like the single-block machines,
 * fluid on any face.
 */
public abstract class MultiblockControllerBlockEntity extends MachineBlockEntity {
    protected final FluidTank tank;
    private LazyOptional<IFluidHandler> fluidCap;
    private boolean formed;

    protected MultiblockControllerBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state, List<Slot> layout, Fluid fluid) {
        super(type, pos, state, layout);
        this.tank = new FluidTank(8000, f -> f.getFluid().isSame(fluid)) {
            @Override
            protected void onContentsChanged() {
                setChanged();
            }

            @Override
            public int getCapacity() {
                return tankCapacity();
            }

            /** Forge's fill reads the {@code capacity} field, so it follows the config only once set here. A tank over a lowered size keeps its fluid and takes no more. */
            @Override
            public int fill(FluidStack resource, FluidAction action) {
                setCapacity(tankCapacity());
                return getFluidAmount() >= capacity ? 0 : super.fill(resource, action);
            }
        };
        this.fluidCap = LazyOptional.of(() -> tank);
    }

    /** Three layers (bottom, middle, top), each three rows back to front, each row three characters left to right. 'X' marks the controller. */
    protected abstract String[][] pattern();

    /** The block a pattern character requires, or null for "anything". */
    @Nullable
    protected abstract Block blockFor(char c);

    protected abstract int tankCapacity();

    protected abstract Fluid fluid();

    @Override
    public boolean isFormed() {
        return formed;
    }

    @Override
    public int fluidAmount() {
        return tank.getFluidAmount();
    }

    @Override
    public int fluidCapacity() {
        return tankCapacity();
    }

    protected boolean drain(int mb) {
        if (tank.getFluidAmount() < mb) {
            return false;
        }
        tank.drain(mb, IFluidHandler.FluidAction.EXECUTE);
        return true;
    }

    /** Adds fluid from a container item (e.g. a bucket), leaving the empty container. Returns true if anything was added. */
    protected boolean fillFrom(int slot, ItemStack full, ItemStack empty, int mb) {
        ItemStack stack = items.getStackInSlot(slot);
        if (!stack.is(full.getItem()) || tank.getFluidAmount() + mb > tankCapacity()) {
            return false;
        }
        tank.fill(new FluidStack(fluid(), mb), IFluidHandler.FluidAction.EXECUTE);
        if (empty.isEmpty()) {
            items.setStackInSlot(slot, stack.copyWithCount(stack.getCount() - 1));
        } else if (stack.getCount() == 1) {
            items.setStackInSlot(slot, empty);
        } else {
            return true; // stacked buckets are not expected; fluid was added, container left as is
        }
        return true;
    }

    protected static ItemStack bucket() {
        return new ItemStack(Items.BUCKET);
    }

    @Override
    public void serverTick(ServerLevel level) {
        if (level.getGameTime() % 20 == 0) {
            boolean ok = checkStructure(level);
            if (ok) {
                fitPlasmaPort(level);
            }
            if (ok != formed) {
                formed = ok;
                showParts(ok);
                refreshPorts(level);
                setChanged();
                level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
            }
            if (formed) {
                refill();
            }
        }
        if (formed) {
            super.serverTick(level);
        }
    }

    /** The structure formed or broke: every port of this controller drops the handlers it gave pipes, so they ask again. */
    private void refreshPorts(ServerLevel level) {
        for (Part part : parts()) {
            if (level.getBlockEntity(part.pos()) instanceof MachinePortBlockEntity port && worldPosition.equals(port.controller())) {
                port.refresh();
            }
        }
    }

    /** Called once a second while formed: move fluid from container items into the tank. */
    protected abstract void refill();

    /** Whether a formed structure hides its part blocks so the controller can draw the whole machine. */
    protected boolean hidesParts() {
        return false;
    }

    /** Marks every part block (and the controller) as formed or not, which switches their cube models off or on. */
    public void showParts(boolean formedNow) {
        if (level == null || level.isClientSide || !hidesParts()) {
            return;
        }
        java.util.List<BlockPos> all = new java.util.ArrayList<>();
        for (Part part : parts()) {
            all.add(part.pos());
        }
        all.add(worldPosition);
        for (BlockPos pos : all) {
            BlockState st = level.getBlockState(pos);
            if (st.hasProperty(StructurePartBlock.FORMED) && st.getValue(StructurePartBlock.FORMED) != formedNow) {
                level.setBlock(pos, st.setValue(StructurePartBlock.FORMED, formedNow), 3);
            }
        }
    }

    /** A block the structure needs and where it goes. */
    @Override
    protected Iterable<BlockPos> boostPositions() {
        if (!isFormed()) {
            return java.util.List.of(worldPosition);
        }
        java.util.List<BlockPos> out = new java.util.ArrayList<>();
        out.add(worldPosition);
        for (Part p : parts()) {
            out.add(p.pos());
        }
        return out;
    }

    public record Part(BlockPos pos, Block block) {}

    /** Whether a Plasma Port may stand in place of the casing in the middle of the back edge of the bottom layer. */
    public boolean takesPlasmaPort() {
        return false;
    }

    /** Where this machine takes a Plasma Port, or null if it takes none. */
    @Nullable
    public BlockPos plasmaPortPos() {
        if (!takesPlasmaPort()) {
            return null;
        }
        Direction facing = getBlockState().hasProperty(MachineBlock.FACING) ? getBlockState().getValue(MachineBlock.FACING) : Direction.NORTH;
        return worldPosition.relative(facing.getOpposite(), 2);
    }

    /** The Plasma Port of this machine while it is formed, on either side; null without one. A port that serves another machine is not this one's. */
    @Nullable
    public com.mrgregles.bsp_core.plasma.PlasmaPortBlockEntity plasmaPort() {
        BlockPos at = plasmaPortPos();
        return at != null && formed && level != null && level.isLoaded(at) && level.getBlockEntity(at) instanceof com.mrgregles.bsp_core.plasma.PlasmaPortBlockEntity port
                && com.mrgregles.bsp_core.plasma.PlasmaPortBlock.inMachine(port.getBlockState())
                && com.mrgregles.bsp_core.plasma.PlasmaPortBlock.controller(at, port.getBlockState()).equals(worldPosition) ? port : null;
    }

    /** Whether {@code there} will do for this part: its block, or a Plasma Port where the machine takes one. */
    public boolean fits(Part part, BlockState there) {
        return there.is(part.block()) || there.getBlock() instanceof com.mrgregles.bsp_core.plasma.PlasmaPortBlock && part.pos().equals(plasmaPortPos());
    }

    /**
     * Takes the port into the machine: its socket turned outward and its own block hidden. Looked at every second, because a port can take the
     * casing's place between two checks of the structure. One that is already part of a machine (two can share a back edge) is left alone.
     */
    private void fitPlasmaPort(ServerLevel level) {
        BlockPos at = plasmaPortPos();
        if (at == null) {
            return;
        }
        BlockState st = level.getBlockState(at);
        if (st.getBlock() instanceof com.mrgregles.bsp_core.plasma.PlasmaPortBlock && !com.mrgregles.bsp_core.plasma.PlasmaPortBlock.inMachine(st)) {
            Direction facing = getBlockState().getValue(MachineBlock.FACING);
            level.setBlock(at, st.setValue(com.mrgregles.bsp_core.plasma.PlasmaPortBlock.FACING, facing.getOpposite()).setValue(StructurePartBlock.FORMED, true), 3);
        }
    }

    /** Every position of the structure with the block it requires, worked out from the controller's facing. */
    public java.util.List<Part> parts() {
        java.util.List<Part> out = new java.util.ArrayList<>();
        Direction facing = getBlockState().hasProperty(MachineBlock.FACING) ? getBlockState().getValue(MachineBlock.FACING) : Direction.NORTH;
        Direction back = facing.getOpposite();
        Direction right = back.getClockWise(); // left to right as seen when looking at the front
        String[][] p = pattern();
        int cl = -1, cr = -1, cc = -1;
        for (int l = 0; l < p.length; l++) for (int r = 0; r < p[l].length; r++) {
            int c = p[l][r].indexOf('X');
            if (c >= 0) { cl = l; cr = r; cc = c; }
        }
        if (cl < 0) {
            return out;
        }
        for (int l = 0; l < p.length; l++) {
            for (int r = 0; r < p[l].length; r++) {
                for (int c = 0; c < p[l][r].length(); c++) {
                    Block want = blockFor(p[l][r].charAt(c));
                    if (want != null) {
                        // rows run back to front, so a smaller row index is further behind the controller
                        out.add(new Part(worldPosition.above(l - cl).relative(back, cr - r).relative(right, c - cc), want));
                    }
                }
            }
        }
        return out;
    }

    /** Parts that are not in place yet. Works on either side; the client uses it to draw the ghost layout. */
    public java.util.List<Part> missingParts() {
        java.util.List<Part> missing = new java.util.ArrayList<>();
        if (level != null) {
            for (Part part : parts()) {
                if (!fits(part, level.getBlockState(part.pos()))) {
                    missing.add(part);
                }
            }
        }
        return missing;
    }

    private boolean checkStructure(ServerLevel level) {
        boolean ok = true;
        for (Part part : parts()) {
            if (!fits(part, level.getBlockState(part.pos()))) {
                ok = false;
            } else if (level.getBlockEntity(part.pos()) instanceof MachinePortBlockEntity port) {
                port.link(worldPosition);
            }
        }
        return ok;
    }

    @Override
    public net.minecraft.world.phys.AABB getRenderBoundingBox() {
        return new net.minecraft.world.phys.AABB(worldPosition).inflate(3);
    }

    /**
     * A multiblock is only reachable through its designated ports. The controller and casing give
     * pipes and hoppers nothing; {@code side == null} is the machine's own internal access.
     */
    @Nonnull
    @Override
    public <T> LazyOptional<T> getCapability(@Nonnull Capability<T> cap, @Nullable Direction side) {
        if (side != null) {
            return LazyOptional.empty();
        }
        if (cap == ForgeCapabilities.FLUID_HANDLER) {
            return fluidCap.cast();
        }
        return super.getCapability(cap, null);
    }

    /** Whether a part block is an item port (as opposed to a fluid and energy port). */
    protected abstract boolean isItemPort(Block block);

    /** Item ports in a fixed order: left to right as seen from the front. Port {@code i} uses mode slot {@code i}. */
    public java.util.List<BlockPos> itemPorts() {
        java.util.List<BlockPos> out = new java.util.ArrayList<>();
        for (Part part : parts()) {
            if (isItemPort(part.block())) {
                out.add(part.pos());
            }
        }
        return out;
    }

    public int itemPortCount() {
        int n = 0;
        for (Part part : parts()) {
            if (isItemPort(part.block())) {
                n++;
            }
        }
        return n;
    }

    /** Name of item port {@code i} for the screen. */
    public abstract String itemPortKey(int i);

    /** Name of the fluid port(s) for the screen, e.g. the Lava Pylons. */
    public abstract String fluidPortKey();

    /**
     * What a port block exposes. Item Hatches carry items according to that hatch's own mode; pylons
     * and the pump carry the machine's fluid and, with an RF upgrade, energy.
     */
    public <T> LazyOptional<T> portCapability(Capability<T> cap, BlockPos port, Block block) {
        if (isItemPort(block)) {
            int index = itemPorts().indexOf(port);
            return cap == ForgeCapabilities.ITEM_HANDLER && index >= 0 && index < 6
                    ? super.getCapability(cap, Direction.from3DDataValue(index)) : LazyOptional.empty();
        }
        if (cap == ForgeCapabilities.FLUID_HANDLER) {
            return portTakesFluid(port) ? fluidCap.cast() : LazyOptional.empty();
        }
        return cap == ForgeCapabilities.ENERGY && portTakesEnergy(port) ? super.getCapability(cap, null) : LazyOptional.empty();
    }

    /** Whether the fluid port block at this position accepts the machine's fluid. */
    protected boolean portTakesFluid(BlockPos port) {
        return true;
    }

    /** Whether the fluid port block at this position accepts RF. */
    protected boolean portTakesEnergy(BlockPos port) {
        return true;
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        fluidCap.invalidate();
    }

    @Override
    public void reviveCaps() {
        super.reviveCaps();
        fluidCap = LazyOptional.of(() -> tank);
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.put("Tank", tank.writeToNBT(new CompoundTag()));
        tag.putBoolean("Formed", formed);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        tank.readFromNBT(tag.getCompound("Tank"));
        formed = tag.getBoolean("Formed");
    }
}
