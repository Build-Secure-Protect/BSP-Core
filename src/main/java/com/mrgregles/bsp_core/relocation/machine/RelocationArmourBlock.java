package com.mrgregles.bsp_core.relocation.machine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Relocation Armour (RL-13c): one block that shapes itself from the Base Teleporter parts beside it, so a machine's sides slope and
 * angle instead of standing flat. A part on one side makes it a slope rising to that side; parts on two sides that meet make an inner
 * corner; a part only on a diagonal makes an outer corner; anything else makes it a plain block. On the ground it is a low skirt (half
 * high); standing on a part or on more armour it is a full ramp. It joins no core and the parts keep their casing beside it.
 */
public class RelocationArmourBlock extends Block {
    public enum Shape implements StringRepresentable {
        BLOCK, SLOPE, INNER, OUTER;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public static final EnumProperty<Shape> SHAPE = EnumProperty.create("shape", Shape.class);
    /** The slope's high side; for corners, the first of the two sides (the other is its clockwise neighbour). */
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty LOW = BooleanProperty.create("low");
    private static final Map<BlockState, VoxelShape> SHAPES = new ConcurrentHashMap<>();

    public RelocationArmourBlock() {
        super(RelocationPartBlock.props());
        registerDefaultState(stateDefinition.any().setValue(SHAPE, Shape.BLOCK).setValue(FACING, Direction.NORTH).setValue(LOW, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(SHAPE, FACING, LOW);
    }

    @Override
    public void appendHoverText(net.minecraft.world.item.ItemStack stack, @javax.annotation.Nullable BlockGetter level,
                                java.util.List<net.minecraft.network.chat.Component> tooltip, net.minecraft.world.item.TooltipFlag flag) {
        tooltip.add(net.minecraft.network.chat.Component.translatable("tooltip.bsp_core.relocation_armour").withStyle(net.minecraft.ChatFormatting.GRAY));
    }

    private static boolean part(BlockGetter level, BlockPos p) {
        return PartKind.of(level.getBlockState(p)) != null;
    }

    /** The shape the block takes at {@code pos} from what stands round it. */
    public BlockState shapeFor(BlockGetter level, BlockPos pos, BlockState base) {
        boolean[] m = new boolean[4];
        int count = 0;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            m[d.get2DDataValue()] = part(level, pos.relative(d));
            count += m[d.get2DDataValue()] ? 1 : 0;
        }
        BlockState below = level.getBlockState(pos.below());
        boolean low = !(PartKind.of(below) != null || below.is(this));
        BlockState s = base.setValue(LOW, low).setValue(SHAPE, Shape.BLOCK).setValue(FACING, Direction.NORTH);
        if (count == 1) {
            for (Direction d : Direction.Plane.HORIZONTAL) {
                if (m[d.get2DDataValue()]) {
                    return s.setValue(SHAPE, Shape.SLOPE).setValue(FACING, d);
                }
            }
        }
        if (count == 2) {
            for (Direction d : Direction.Plane.HORIZONTAL) {
                if (m[d.get2DDataValue()] && m[d.getClockWise().get2DDataValue()]) {
                    return s.setValue(SHAPE, Shape.INNER).setValue(FACING, d);
                }
            }
        }
        if (count == 0) {
            for (Direction d : Direction.Plane.HORIZONTAL) {
                if (part(level, pos.relative(d).relative(d.getClockWise()))) {
                    return s.setValue(SHAPE, Shape.OUTER).setValue(FACING, d);
                }
            }
        }
        return s;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return shapeFor(ctx.getLevel(), ctx.getClickedPos(), defaultBlockState());
    }

    @Override
    public BlockState updateShape(BlockState state, Direction dir, BlockState other, LevelAccessor level, BlockPos pos, BlockPos otherPos) {
        return shapeFor(level, pos, state);
    }

    /** A part was placed or broken at {@code pos}: armour on its diagonals (which hear no neighbour change) looks again. */
    public static void refreshAround(LevelAccessor level, BlockPos pos) {
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockPos p = pos.relative(d).relative(d.getClockWise());
            BlockState s = level.getBlockState(p);
            if (s.getBlock() instanceof RelocationArmourBlock armour) {
                BlockState now = armour.shapeFor(level, p, s);
                if (now != s) {
                    level.setBlock(p, now, 3);
                }
            }
        }
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rot) {
        return state.setValue(FACING, rot.rotate(state.getValue(FACING)));
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    // ------------------------------------------------------------------ the shape you walk on: steps a quarter block across

    /** The surface height (pixels) at a point of the block in the model's frame (built with its high side to the north). */
    public static float height(Shape shape, boolean low, float x, float z) {
        float h = low ? 8 : 16;
        return switch (shape) {
            case BLOCK -> h;
            case SLOPE -> h * (1 - z / 16);
            case INNER -> h * Math.max(1 - z / 16, x / 16);
            case OUTER -> h * Math.min(1 - z / 16, x / 16);
        };
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPES.computeIfAbsent(state, s -> {
            int q = switch (s.getValue(FACING)) {
                case EAST -> 1;
                case SOUTH -> 2;
                case WEST -> 3;
                default -> 0;
            };
            VoxelShape out = Shapes.empty();
            for (int i = 0; i < 4; i++) {
                for (int k = 0; k < 4; k++) {
                    float wx = i * 4 + 2, wz = k * 4 + 2, x = wx, z = wz;
                    for (int t = 0; t < q; t++) { // world to model: undo q clockwise quarter turns
                        float nx = z, nz = 16 - x;
                        x = nx;
                        z = nz;
                    }
                    int h = Math.max(1, Math.round(height(s.getValue(SHAPE), s.getValue(LOW), x, z)));
                    out = Shapes.or(out, Block.box(i * 4, 0, k * 4, i * 4 + 4, h, k * 4 + 4));
                }
            }
            return out.optimize();
        });
    }
}
