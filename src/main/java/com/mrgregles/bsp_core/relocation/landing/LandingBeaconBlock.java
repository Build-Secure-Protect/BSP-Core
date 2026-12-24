package com.mrgregles.bsp_core.relocation.landing;

import com.mrgregles.bsp_core.relocation.machine.RelocationPartBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;

/**
 * A Landing Beacon (RL-8, Q40): a teammate places it where the base should go, and the core lands exactly where it stands. Named by
 * right-clicking it (its placer, their team, admins), or by renaming the item in an anvil before placing it; listed server-wide in
 * {@link BeaconLedger}.
 */
public class LandingBeaconBlock extends Block implements EntityBlock {
    public LandingBeaconBlock() {
        super(RelocationPartBlock.props().noOcclusion());
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new LandingBeaconBlockEntity(pos, state);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity by, ItemStack stack) {
        if (level instanceof ServerLevel sl && by != null && level.getBlockEntity(pos) instanceof LandingBeaconBlockEntity b) {
            String name = stack.hasCustomHoverName() ? stack.getHoverName().getString() : Component.translatable("block.bsp_core.landing_beacon").getString();
            b.set(name, by.getUUID());
            BeaconLedger.get(sl.getServer()).put(sl.dimension(), pos, name, by.getUUID());
        }
    }

    /** Right-click opens its name screen for whoever may rename it (RL-8: named by right-clicking). */
    @Override
    public net.minecraft.world.InteractionResult use(BlockState state, Level level, BlockPos pos, net.minecraft.world.entity.player.Player player,
                                                     net.minecraft.world.InteractionHand hand, net.minecraft.world.phys.BlockHitResult hit) {
        if (hand != net.minecraft.world.InteractionHand.MAIN_HAND) {
            return net.minecraft.world.InteractionResult.PASS;
        }
        if (level.isClientSide) {
            return net.minecraft.world.InteractionResult.SUCCESS;
        }
        if (player instanceof net.minecraft.server.level.ServerPlayer sp && level.getBlockEntity(pos) instanceof LandingBeaconBlockEntity b) {
            if (b.mayRename(sp)) {
                com.mrgregles.bsp_core.network.BSPNetwork.sendTo(sp, new com.mrgregles.bsp_core.network.BeaconNameOpenPacket(pos, b.name()));
            } else {
                sp.displayClientMessage(Component.translatable("message.bsp_core.landing_beacon.not_yours"), true);
            }
        }
        return net.minecraft.world.InteractionResult.CONSUME;
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState now, boolean moving) {
        if (!now.is(this) && level instanceof ServerLevel sl) {
            BeaconLedger.get(sl.getServer()).remove(sl.dimension(), pos);
        }
        super.onRemove(state, level, pos, now, moving);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable net.minecraft.world.level.BlockGetter level, java.util.List<Component> tooltip,
                                net.minecraft.world.item.TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.bsp_core.landing_beacon").withStyle(net.minecraft.ChatFormatting.GRAY));
    }
}
