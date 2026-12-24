package com.mrgregles.bsp_core.relocation.machine;

import com.mrgregles.bsp_core.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/** A Relocation Conduit, Display Panel or Relocation Trigger: only who placed it. It is not drawn and never ticks. */
public class LinkPartBlockEntity extends PartBlockEntity {
    public LinkPartBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.RELOCATION_LINK.get(), pos, state);
    }
}
