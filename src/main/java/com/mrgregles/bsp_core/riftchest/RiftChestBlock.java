package com.mrgregles.bsp_core.riftchest;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.network.NetworkHooks;

import javax.annotation.Nullable;

/**
 * The Rift Chest (vault note "Team Ender Chest - Brief"): like an ender chest, every one opens its user's team store, the same store on
 * every server of the network. A player with no team gets nothing. The block itself holds no items and offers nothing to pipes, hoppers
 * or comparators: what reaches it by pipe comes through its adapters (task EC-5). Breaking it drops the chest and its adapters, never the store. The chest keeps the
 * team of whoever placed it, which its team lights and its adapters follow.
 */
public class RiftChestBlock extends BaseEntityBlock implements SimpleWaterloggedBlock {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;
    /** What stops entities: the body and the lid. The outline (looking, clicking, Jade) adds the glass dome above the lid. */
    private static final VoxelShape SHAPE = Block.box(1, 0, 1, 15, 15, 15);
    private static final VoxelShape OUTLINE = net.minecraft.world.phys.shapes.Shapes.or(SHAPE, Block.box(4.4, 15, 4.4, 11.6, 20.3, 11.6));

    public RiftChestBlock() {
        // an ender chest's hardness and blast resistance, mined with a pickaxe; the Illyrium parts give a little light
        super(Properties.of().mapColor(MapColor.COLOR_BLACK).strength(22.5F, 600F).requiresCorrectToolForDrops().sound(SoundType.METAL)
                .lightLevel(s -> 4).noOcclusion());
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(WATERLOGGED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, WATERLOGGED);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite())
                .setValue(WATERLOGGED, ctx.getLevel().getFluidState(ctx.getClickedPos()).getType() == Fluids.WATER);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide && placer instanceof ServerPlayer sp && level.getBlockEntity(pos) instanceof RiftChestBlockEntity chest) {
            chest.setTeam(com.mrgregles.bsp_core.team.Teams.teamOf(sp.server, sp.getUUID()));
        }
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (player instanceof ServerPlayer sp && level.getBlockEntity(pos) instanceof RiftChestBlockEntity chest) {
            chest.adoptIfOrphan(sp);
            if (RiftUpgrades.tryApply(sp, hand, pos) || RiftPorts.tryUse(sp, hand, pos, hit.getDirection())) {
                return InteractionResult.CONSUME;
            }
            openFor(sp, pos);
        }
        return InteractionResult.CONSUME;
    }

    /** Opens the player's team store at this chest: at once when this server holds it, else when the hold is taken. Public for the tests. */
    public static void openFor(ServerPlayer sp, BlockPos pos) {
        RiftStores.open(sp.server, sp.getUUID(), sp.getGameProfile().getName(), opened -> {
            switch (opened.answer()) {
                case NO_TEAM -> sp.displayClientMessage(Component.translatable("message.bsp_core.rift.no_team").withStyle(ChatFormatting.YELLOW), true);
                case UNREACHABLE -> sp.displayClientMessage(Component.translatable("message.bsp_core.rift.unreachable").withStyle(ChatFormatting.RED), true);
                case IN_USE -> {
                    RiftBackend.Holder by = opened.heldBy();
                    String name = by == null || by.playerName().isEmpty() ? "?" : by.playerName();
                    sp.displayClientMessage(Component.translatable("message.bsp_core.rift.in_use", by == null ? "?" : by.server(), name)
                            .withStyle(ChatFormatting.GOLD), true);
                }
                case OPENED -> {
                    RiftStore store = opened.store();
                    if (sp.isRemoved() || sp.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > 64
                            || !(sp.level().getBlockEntity(pos) instanceof RiftChestBlockEntity)) {
                        RiftStores.viewerLeft(sp.server, opened.team(), sp.getUUID()); // they walked off before the store came
                        return;
                    }
                    var team = com.mrgregles.bsp_core.team.Teams.teamOf(sp.server, sp.getUUID());
                    String teamName = team == null ? "" : team.name;
                    int rows = store.slots() / 9;
                    java.util.UUID id = opened.team();
                    NetworkHooks.openScreen(sp, new SimpleMenuProvider((cid, inv, p) -> new RiftChestMenu(cid, inv, store, id, rows, pos, store.tanks.size()),
                            Component.translatable("block.bsp_core.rift_chest")), buf -> {
                        buf.writeBlockPos(pos);
                        buf.writeVarInt(rows);
                        buf.writeUtf(teamName, 32);
                        buf.writeVarInt(store.tanks.size());
                    });
                    com.mrgregles.bsp_core.network.BSPNetwork.sendTo(sp, com.mrgregles.bsp_core.network.RiftTanksPacket.of(store));
                    sp.awardStat(Stats.CUSTOM.get(Stats.OPEN_ENDERCHEST));
                }
            }
        });
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moving) {
        if (!state.is(newState.getBlock()) && !level.isClientSide && level.getBlockEntity(pos) instanceof RiftChestBlockEntity chest) {
            chest.removed();
        }
        super.onRemove(state, level, pos, newState, moving);
    }

    @Override
    public FluidState getFluidState(BlockState state) {
        return state.getValue(WATERLOGGED) ? Fluids.WATER.getSource(false) : super.getFluidState(state);
    }

    @Override
    public BlockState updateShape(BlockState state, Direction dir, BlockState near, LevelAccessor level, BlockPos pos, BlockPos nearPos) {
        if (state.getValue(WATERLOGGED)) {
            level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
        }
        return super.updateShape(state, dir, near, level, pos, nearPos);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return OUTLINE;
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPE;
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @SuppressWarnings("deprecation")
    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    /** No comparator reads the store: it is the team's, not this block's (Q12). */
    @Override
    public boolean hasAnalogOutputSignal(BlockState state) {
        return false;
    }

    @Override
    public boolean isPathfindable(BlockState state, BlockGetter level, BlockPos pos, PathComputationType type) {
        return false;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new RiftChestBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide
                ? (lvl, pos, st, be) -> {
                    if (be instanceof RiftChestBlockEntity chest) {
                        chest.clientTick();
                    }
                }
                : (lvl, pos, st, be) -> {
                    if (be instanceof RiftChestBlockEntity chest) {
                        chest.serverTick();
                    }
                };
    }
}
