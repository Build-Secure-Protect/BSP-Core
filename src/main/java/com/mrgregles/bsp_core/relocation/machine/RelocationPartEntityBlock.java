package com.mrgregles.bsp_core.relocation.machine;

import net.minecraft.core.BlockPos;
import net.minecraft.world.Containers;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;
import java.util.function.Supplier;

/**
 * A Base Teleporter part with a block entity: it keeps who placed it, and some keep more (an energy cell, a plasma reservoir, an upgrade
 * bay). A cell or reservoir keeps what it holds on its item when broken (RL-A9h, Q-E); an empty one's item stacks with a new one.
 */
public class RelocationPartEntityBlock extends RelocationPartBlock implements EntityBlock {
    private final Supplier<? extends BlockEntityType<?>> type;

    public RelocationPartEntityBlock(PartKind kind, Supplier<? extends BlockEntityType<?>> type) {
        super(kind);
        this.type = type;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return type.get().create(pos, state);
    }

    @Override
    public java.util.List<net.minecraft.world.item.ItemStack> getDrops(BlockState state, net.minecraft.world.level.storage.loot.LootParams.Builder params) {
        java.util.List<net.minecraft.world.item.ItemStack> drops = super.getDrops(state, params);
        BlockEntity be = params.getOptionalParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.BLOCK_ENTITY);
        net.minecraft.nbt.CompoundTag held = held(be);
        if (held != null) {
            for (net.minecraft.world.item.ItemStack s : drops) {
                if (s.is(asItem())) {
                    net.minecraft.world.item.BlockItem.setBlockEntityData(s, be.getType(), held.copy());
                }
            }
        }
        return drops;
    }

    /** What a broken cell or reservoir's item keeps, or null for nothing. */
    @Nullable
    private static net.minecraft.nbt.CompoundTag held(@Nullable BlockEntity be) {
        net.minecraft.nbt.CompoundTag t = new net.minecraft.nbt.CompoundTag();
        if (be instanceof EnergyCellBlockEntity c && c.getEnergyStored() > 0) {
            t.putInt("Energy", c.getEnergyStored());
        } else if (be instanceof PlasmaReservoirBlockEntity r && r.stored() > 0) {
            t.putInt("Plasma", r.stored());
        }
        return t.isEmpty() ? null : t;
    }

    @Override
    public void appendHoverText(net.minecraft.world.item.ItemStack stack, @Nullable net.minecraft.world.level.BlockGetter level,
                                java.util.List<net.minecraft.network.chat.Component> tooltip, net.minecraft.world.item.TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        net.minecraft.nbt.CompoundTag t = net.minecraft.world.item.BlockItem.getBlockEntityData(stack);
        if (t != null && t.getInt("Energy") > 0) {
            tooltip.add(net.minecraft.network.chat.Component.translatable("tooltip.bsp_core.relocation.holds_fe", String.format(java.util.Locale.ROOT, "%,d", t.getInt("Energy")))
                    .withStyle(net.minecraft.ChatFormatting.AQUA));
        } else if (t != null && t.getInt("Plasma") > 0) {
            tooltip.add(net.minecraft.network.chat.Component.translatable("tooltip.bsp_core.relocation.holds_mb", String.format(java.util.Locale.ROOT, "%,d", t.getInt("Plasma")))
                    .withStyle(net.minecraft.ChatFormatting.AQUA));
        }
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState now, boolean moving) {
        if (!now.is(state.getBlock()) && level.getBlockEntity(pos) instanceof UpgradeBayBlockEntity bay) {
            bay.chips().forEach(c -> Containers.dropItemStack(level, pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5, c.copy()));
        }
        super.onRemove(state, level, pos, now, moving);
    }
}
