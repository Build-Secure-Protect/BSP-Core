package com.mrgregles.bsp_core.relocation.machine;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;
import java.util.UUID;

/** A Base Teleporter part's block entity: it knows who placed the part, which joins only the cores of their team (RL-A9h). */
public abstract class PartBlockEntity extends BlockEntity {
    @Nullable
    private UUID placer;

    protected PartBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    /** Who placed it; null when nobody did (a structure, a command): it joins any core. */
    @Nullable
    public UUID placer() {
        return placer;
    }

    public void setPlacer(@Nullable UUID placer) {
        this.placer = placer;
        setChanged();
        if (level != null && !level.isClientSide) {
            CoreStructures.touched(level, worldPosition);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        if (placer != null) {
            tag.putUUID("Placer", placer);
        }
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        placer = tag.hasUUID("Placer") ? tag.getUUID("Placer") : null;
    }
}
