package com.mrgregles.bsp_core.relocation.machine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.EnumProperty;

import javax.annotation.Nullable;

/**
 * The Relocation Core: one block wide and two high (RL-0). The lower half keeps the block entity; the halves stand and fall together,
 * like a door. Its walk over the machine is in {@link CoreStructures}.
 */
public class RelocationCoreBlock extends HorizontalDirectionalBlock implements EntityBlock {
    public static final EnumProperty<DoubleBlockHalf> HALF = BlockStateProperties.DOUBLE_BLOCK_HALF;

    public RelocationCoreBlock() {
        super(RelocationPartBlock.props().noOcclusion());
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(HALF, DoubleBlockHalf.LOWER));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(FACING, HALF);
    }

    @Override
    public void appendHoverText(net.minecraft.world.item.ItemStack stack, @javax.annotation.Nullable net.minecraft.world.level.BlockGetter level,
                                java.util.List<net.minecraft.network.chat.Component> tooltip, net.minecraft.world.item.TooltipFlag flag) {
        tooltip.add(net.minecraft.network.chat.Component.translatable("tooltip." + getDescriptionId().substring("block.".length())).withStyle(net.minecraft.ChatFormatting.GRAY));
    }

    /** The lower half's position for either half. */
    public static BlockPos base(BlockState state, BlockPos pos) {
        return state.getValue(HALF) == DoubleBlockHalf.UPPER ? pos.below() : pos;
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        BlockPos pos = ctx.getClickedPos();
        Level level = ctx.getLevel();
        if (pos.getY() >= level.getMaxBuildHeight() - 1 || !level.getBlockState(pos.above()).canBeReplaced(ctx)) {
            return null;
        }
        return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity by, ItemStack stack) {
        level.setBlock(pos.above(), state.setValue(HALF, DoubleBlockHalf.UPPER), 3);
        if (by != null && level.getBlockEntity(pos) instanceof RelocationCoreBlockEntity core) {
            core.setOwner(by.getUUID());
        }
    }

    /**
     * RL-A9h: the upper half drops nothing itself, the lower half falls with it. Broken in creative, or with the wrong tool, the lower
     * half goes without a drop, as it does when it is the half broken (Minecraft does the same for doors).
     */
    @Override
    public void playerWillDestroy(Level level, BlockPos pos, BlockState state, net.minecraft.world.entity.player.Player player) {
        if (!level.isClientSide && state.getValue(HALF) == DoubleBlockHalf.UPPER && (player.isCreative() || !player.hasCorrectToolForDrops(state))) {
            BlockPos low = pos.below();
            BlockState s = level.getBlockState(low);
            if (s.is(this) && s.getValue(HALF) == DoubleBlockHalf.LOWER) {
                level.setBlock(low, Blocks.AIR.defaultBlockState(), 35);
                level.levelEvent(player, 2001, low, Block.getId(s));
            }
        }
        super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    public BlockState updateShape(BlockState state, Direction dir, BlockState other, LevelAccessor level, BlockPos pos, BlockPos otherPos) {
        DoubleBlockHalf half = state.getValue(HALF);
        if (dir.getAxis() == Direction.Axis.Y && (half == DoubleBlockHalf.LOWER) == (dir == Direction.UP)) {
            return other.is(this) && other.getValue(HALF) != half ? state : Blocks.AIR.defaultBlockState();
        }
        return super.updateShape(state, dir, other, level, pos, otherPos);
    }

    /**
     * Owner, 2026-12-23: a core with no owner belongs to the first player who right-clicks it (no machine's stand-in player; an admin in
     * creative only looks). Not while it checks a landing, charges or moves. Returns whether the player was answered here.
     */
    private static boolean take(net.minecraft.server.level.ServerPlayer player, net.minecraft.server.level.ServerLevel level, BlockPos base) {
        if (!(level.getBlockEntity(base) instanceof RelocationCoreBlockEntity core) || core.owner() != null
                || player instanceof net.minecraftforge.common.util.FakePlayer || player.isCreative() && com.mrgregles.bsp_core.admin.Admins.isAdmin(player)) {
            return false;
        }
        if (com.mrgregles.bsp_core.relocation.run.RelocationRuns.of(level, base).state() != com.mrgregles.bsp_core.relocation.run.RelocationRun.State.IDLE) {
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.bsp_core.relocation.take_busy"), true);
            return true;
        }
        core.setOwner(player.getUUID());
        player.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.bsp_core.relocation.taken"), true);
        return false; // theirs now: the screen opens
    }

    /**
     * Right-click opens the core's screen for its team (Q57; RL-11), and takes a core with no owner; anyone else is told it is the
     * team's. Sneaking, the Assembly Guide opens while the machine lacks a part it needs.
     */
    @Override
    public net.minecraft.world.InteractionResult use(BlockState state, Level level, BlockPos pos, net.minecraft.world.entity.player.Player player,
                                                     net.minecraft.world.InteractionHand hand, net.minecraft.world.phys.BlockHitResult hit) {
        if (hand != net.minecraft.world.InteractionHand.MAIN_HAND) {
            return net.minecraft.world.InteractionResult.PASS;
        }
        if (level.isClientSide) {
            return net.minecraft.world.InteractionResult.SUCCESS;
        }
        BlockPos base = base(state, pos);
        if (player instanceof net.minecraft.server.level.ServerPlayer sp && level instanceof net.minecraft.server.level.ServerLevel sl) {
            if (sp.isShiftKeyDown() && ExampleMachines.unfinished(sl, base)) { // as on every multiblock: how it is built, for anyone who asks
                net.minecraft.nbt.CompoundTag guide = new net.minecraft.nbt.CompoundTag();
                guide.putBoolean("Guide", true);
                com.mrgregles.bsp_core.network.BSPNetwork.sendTo(sp, new com.mrgregles.bsp_core.network.RelocationViewPacket(base, guide));
                return net.minecraft.world.InteractionResult.CONSUME;
            }
            if (take(sp, sl, base)) {
                return net.minecraft.world.InteractionResult.CONSUME;
            }
            if (com.mrgregles.bsp_core.relocation.screen.CoreActions.may(sp, base)) {
                net.minecraft.nbt.CompoundTag view = com.mrgregles.bsp_core.relocation.screen.CoreView.build(sl, base);
                view.putBoolean("Open", true); // only this opens the screen (RL-16 U4)
                com.mrgregles.bsp_core.network.BSPNetwork.sendTo(sp, new com.mrgregles.bsp_core.network.RelocationViewPacket(base, view));
            } else {
                sp.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.bsp_core.relocation.not_yours"), true);
            }
        }
        return net.minecraft.world.InteractionResult.CONSUME;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(HALF) == DoubleBlockHalf.LOWER ? new RelocationCoreBlockEntity(pos, state) : null;
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moving) {
        super.onPlace(state, level, pos, old, moving);
        if (!old.is(this)) {
            CoreStructures.touched(level, pos);
            RelocationArmourBlock.refreshAround(level, pos);
        }
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState now, boolean moving) {
        if (!now.is(this)) {
            CoreStructures.touched(level, pos);
            RelocationArmourBlock.refreshAround(level, pos);
            if (state.getValue(HALF) == DoubleBlockHalf.LOWER) {
                CoreStructures.forget(level, pos);
            }
        }
        super.onRemove(state, level, pos, now, moving);
    }
}
