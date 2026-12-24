package com.mrgregles.bsp_core.relocation.machine;

import com.mrgregles.bsp_core.BSPConfig;
import com.mrgregles.bsp_core.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.energy.IEnergyStorage;

import javax.annotation.Nullable;

/**
 * A Relocation Energy Cell: it takes FE on every face (Q33: {@code relocation.cellFE}, 10,000,000 by default) and gives none back to a
 * cable: only the core it is joined to draws from it (RL-A9h, Q-F).
 */
public class EnergyCellBlockEntity extends PartBlockEntity implements IEnergyStorage {
    private int energy;
    private LazyOptional<IEnergyStorage> cap = LazyOptional.of(this::intake);

    public EnergyCellBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.RELOCATION_ENERGY_CELL.get(), pos, state);
    }

    /** What cables see: a store that only fills. */
    private IEnergyStorage intake() {
        return new IEnergyStorage() {
            @Override
            public int receiveEnergy(int max, boolean simulate) {
                return EnergyCellBlockEntity.this.receiveEnergy(max, simulate);
            }

            @Override
            public int extractEnergy(int max, boolean simulate) {
                return 0;
            }

            @Override
            public int getEnergyStored() {
                return EnergyCellBlockEntity.this.getEnergyStored();
            }

            @Override
            public int getMaxEnergyStored() {
                return EnergyCellBlockEntity.this.getMaxEnergyStored();
            }

            @Override
            public boolean canExtract() {
                return false;
            }

            @Override
            public boolean canReceive() {
                return true;
            }
        };
    }

    @Override
    public int receiveEnergy(int max, boolean simulate) {
        int in = Math.max(0, Math.min(max, getMaxEnergyStored() - energy));
        if (!simulate && in > 0) {
            energy += in;
            setChanged();
        }
        return in;
    }

    @Override
    public int extractEnergy(int max, boolean simulate) {
        int out = Math.max(0, Math.min(max, getEnergyStored()));
        if (!simulate && out > 0) {
            energy -= out;
            setChanged();
        }
        return out;
    }

    @Override
    public int getEnergyStored() {
        return Math.min(energy, getMaxEnergyStored());
    }

    @Override
    public int getMaxEnergyStored() {
        return BSPConfig.getOr(BSPConfig.RELOCATION_CELL_FE, 10_000_000);
    }

    @Override
    public boolean canExtract() {
        return true;
    }

    @Override
    public boolean canReceive() {
        return true;
    }

    @Override
    public <T> LazyOptional<T> getCapability(Capability<T> c, @Nullable Direction side) {
        return c == ForgeCapabilities.ENERGY ? cap.cast() : super.getCapability(c, side);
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

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putInt("Energy", energy);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        energy = tag.getInt("Energy");
    }
}
