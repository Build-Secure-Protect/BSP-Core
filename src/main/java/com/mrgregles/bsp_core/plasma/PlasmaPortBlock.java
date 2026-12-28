package com.mrgregles.bsp_core.plasma;

import com.mrgregles.bsp_core.machine.StructurePartBlock;
import com.mrgregles.bsp_core.registry.ModBlockEntities;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.material.MapColor;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Plasma Port: may stand in place of the casing in the middle of the back edge of an Illyrium Crucible, Illyrium Refinery or Magnetic
 * Centrifuge. A plasma cable plugs into its socket and the machine runs faster, as with a {@link PlasmaInjectorBlock}. {@link #FACING}
 * is the side the socket is on; a machine that takes the port in turns the socket outward. In a formed machine the block itself is not
 * drawn: the machine's renderer draws the socket and the two gauges.
 */
public class PlasmaPortBlock extends BaseEntityBlock {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;

    public PlasmaPortBlock() {
        super(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).requiresCorrectToolForDrops().strength(4.0F, 8.0F).sound(SoundType.METAL).noOcclusion());
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(StructurePartBlock.FORMED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, StructurePartBlock.FORMED);
    }

    /** The socket towards the player. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
    }

    /** Whether a cable reaching the port by moving in {@code dir} may plug in: only through the socket. */
    public static boolean joins(BlockState state, Direction dir) {
        return state.hasProperty(FACING) && state.getValue(FACING) == dir.getOpposite();
    }

    /** Whether the port is part of a finished machine. */
    public static boolean inMachine(BlockState state) {
        return state.hasProperty(StructurePartBlock.FORMED) && state.getValue(StructurePartBlock.FORMED);
    }

    /** Where the controller of the machine this port is part of stands: at the front of the three blocks, the port at the back. */
    public static BlockPos controller(BlockPos pos, BlockState state) {
        return pos.relative(state.getValue(FACING).getOpposite(), 2);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return inMachine(state) ? RenderShape.INVISIBLE : RenderShape.MODEL;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new PlasmaPortBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, ModBlockEntities.PLASMA_PORT.get(), (lvl, pos, st, be) -> be.serverTick((ServerLevel) lvl));
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable BlockGetter level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.bsp_core.plasma_port").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.bsp_core.injector.curve", PlasmaBoost.topRate(), String.format("%.1f", PlasmaBoost.factor(PlasmaBoost.topRate()))).withStyle(ChatFormatting.DARK_GRAY));
    }
}
