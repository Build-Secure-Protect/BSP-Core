package com.mrgregles.bsp_core.relocation.machine;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;

/** A part of a Base Teleporter. Placing or breaking one tells the cores whose machine it touches to look again ({@link CoreStructures}). */
public class RelocationPartBlock extends Block {
    private final PartKind kind;

    public RelocationPartBlock(PartKind kind) {
        this(kind, props());
    }

    public RelocationPartBlock(PartKind kind, BlockBehaviour.Properties props) {
        super(props);
        this.kind = kind;
    }

    public static BlockBehaviour.Properties props() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GRAY).requiresCorrectToolForDrops().strength(5.0F, 9.0F).sound(SoundType.METAL).noOcclusion();
    }

    @Override
    public void appendHoverText(net.minecraft.world.item.ItemStack stack, @javax.annotation.Nullable net.minecraft.world.level.BlockGetter level,
                                java.util.List<net.minecraft.network.chat.Component> tooltip, net.minecraft.world.item.TooltipFlag flag) {
        tooltip.add(net.minecraft.network.chat.Component.translatable("tooltip." + getDescriptionId().substring("block.".length())).withStyle(net.minecraft.ChatFormatting.GRAY));
    }

    public PartKind kind() {
        return kind;
    }

    /** RL-A9h: the part joins only cores of whoever placed it and their team ({@link PartBlockEntity}). */
    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @javax.annotation.Nullable net.minecraft.world.entity.LivingEntity by, net.minecraft.world.item.ItemStack stack) {
        super.setPlacedBy(level, pos, state, by, stack);
        if (!level.isClientSide && by != null && level.getBlockEntity(pos) instanceof PartBlockEntity part) {
            part.setPlacer(by.getUUID());
        }
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moving) {
        super.onPlace(state, level, pos, old, moving);
        if (!old.is(state.getBlock())) {
            CoreStructures.touched(level, pos);
            RelocationArmourBlock.refreshAround(level, pos);
        }
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState now, boolean moving) {
        if (!now.is(state.getBlock())) {
            CoreStructures.touched(level, pos);
            RelocationArmourBlock.refreshAround(level, pos);
        }
        super.onRemove(state, level, pos, now, moving);
    }
}
