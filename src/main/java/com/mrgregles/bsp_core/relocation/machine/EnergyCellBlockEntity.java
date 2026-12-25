package com.mrgregles.bsp_core.relocation.machine;

import com.mrgregles.bsp_core.BSPConfig;
import com.mrgregles.bsp_core.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.energy.IEnergyStorage;

/**
 * A Relocation Energy Cell: it holds FE (Q33: {@code relocation.cellFE}, 10,000,000 by default). No cable reaches it: energy comes in
 * through a joined Input Port ({@link InputPortBlockEntity}), and only the core it is joined to draws from it (RL-A9h, Q-F).
 */
public class EnergyCellBlockEntity extends PartBlockEntity implements IEnergyStorage {
    private int energy;

    public EnergyCellBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.RELOCATION_ENERGY_CELL.get(), pos, state);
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
