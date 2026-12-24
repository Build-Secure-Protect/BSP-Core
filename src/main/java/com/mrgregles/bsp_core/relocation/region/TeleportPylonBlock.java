package com.mrgregles.bsp_core.relocation.region;

import com.mrgregles.bsp_core.relocation.machine.RelocationPartBlock;
import net.minecraft.world.level.block.Block;

/**
 * A Teleport Pylon (RL-7). Pylons stand within a block of the region's outer surface (Q67); stacked ones make one taller pylon and
 * count once. A pylon joins no core: the cores whose regions hold it see it as they count their region ({@link RegionCounts}).
 */
public class TeleportPylonBlock extends Block implements net.minecraft.world.level.block.EntityBlock {
    @Override
    public net.minecraft.world.level.block.entity.BlockEntity newBlockEntity(net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
        return new com.mrgregles.bsp_core.relocation.machine.RelocationPartBlockEntity(pos, state);
    }

    public TeleportPylonBlock() {
        super(RelocationPartBlock.props().noOcclusion());
    }

    @Override
    public void appendHoverText(net.minecraft.world.item.ItemStack stack, @javax.annotation.Nullable net.minecraft.world.level.BlockGetter level,
                                java.util.List<net.minecraft.network.chat.Component> tooltip, net.minecraft.world.item.TooltipFlag flag) {
        tooltip.add(net.minecraft.network.chat.Component.translatable("tooltip.bsp_core.teleport_pylon").withStyle(net.minecraft.ChatFormatting.GRAY));
    }
}
