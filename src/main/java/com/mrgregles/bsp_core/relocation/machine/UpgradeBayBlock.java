package com.mrgregles.bsp_core.relocation.machine;

import com.mrgregles.bsp_core.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** An Upgrade Bay. Right-click with a chip to slot it in (one per family); right-click with an empty hand to take the last one out: only for
 * whoever may operate its core, or, joined to none, the machines of whoever placed it (RL-A9h). */
public class UpgradeBayBlock extends RelocationPartEntityBlock {
    /** The low front of the slope faces this way (RL-13b1): towards whoever placed it. */
    public static final net.minecraft.world.level.block.state.properties.DirectionProperty FACING = net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING;

    public UpgradeBayBlock() {
        super(PartKind.BAY, ModBlockEntities.UPGRADE_BAY);
        registerDefaultState(stateDefinition.any().setValue(FACING, net.minecraft.core.Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(net.minecraft.world.level.block.state.StateDefinition.Builder<net.minecraft.world.level.block.Block, BlockState> b) {
        b.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(net.minecraft.world.item.context.BlockPlaceContext ctx) {
        return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
    }

    @Override
    public BlockState rotate(BlockState state, net.minecraft.world.level.block.Rotation rot) {
        return state.setValue(FACING, rot.rotate(state.getValue(FACING)));
    }

    @Override
    public BlockState mirror(BlockState state, net.minecraft.world.level.block.Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    /** Whether {@code player} may change the part {@code bay} (a bay's chips, an input port's type). */
    public static boolean may(net.minecraft.server.level.ServerPlayer player, PartBlockEntity bay) {
        BlockPos core = CoreStructures.owner(player.level(), bay.getBlockPos());
        if (core != null && player.level().getBlockEntity(core) instanceof RelocationCoreBlockEntity be) {
            return com.mrgregles.bsp_core.relocation.run.RelocationRun.mayOperate(player.server, player, be.owner());
        }
        return bay.placer() == null || com.mrgregles.bsp_core.relocation.run.RelocationRun.mayOperate(player.server, player, bay.placer());
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof UpgradeBayBlockEntity bay)) {
            return InteractionResult.PASS;
        }
        ItemStack held = player.getItemInHand(hand);
        if (player instanceof net.minecraft.server.level.ServerPlayer sp && (held.getItem() instanceof UpgradeChipItem || held.isEmpty()) && !may(sp, bay)) {
            sp.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.bsp_core.relocation.not_yours"), true);
            return InteractionResult.FAIL;
        }
        if (held.getItem() instanceof UpgradeChipItem) {
            if (level.isClientSide) {
                return InteractionResult.SUCCESS;
            }
            if (bay.insert(held)) {
                if (!player.getAbilities().instabuild) {
                    held.shrink(1);
                }
                return InteractionResult.CONSUME;
            }
            return InteractionResult.FAIL;
        }
        if (held.isEmpty() && hand == InteractionHand.MAIN_HAND) {
            if (level.isClientSide) {
                return InteractionResult.SUCCESS;
            }
            ItemStack out = bay.takeLast();
            if (!out.isEmpty()) {
                player.getInventory().placeItemBackInInventory(out);
                return InteractionResult.CONSUME;
            }
        }
        return InteractionResult.PASS;
    }
}
