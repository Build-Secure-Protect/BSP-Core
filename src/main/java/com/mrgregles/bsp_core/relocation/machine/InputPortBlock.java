package com.mrgregles.bsp_core.relocation.machine;

import com.mrgregles.bsp_core.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;

import java.util.Locale;

/**
 * A Relocation Input Port: the way energy and Wave Plasma get into a Base Teleporter. Right-clicked, whoever may operate its core sets
 * which of the two it takes; until then it takes nothing. What comes in goes straight to the joined Energy Cells or Plasma
 * Reservoirs ({@link InputPortBlockEntity}); the port keeps nothing itself.
 */
public class InputPortBlock extends RelocationPartEntityBlock {
    /** What a port takes in. Kept by name in the block state, so another kind (items) can be put in without touching placed ports. */
    public enum Type implements StringRepresentable {
        NONE, ENERGY, PLASMA;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public static final EnumProperty<Type> TYPE = EnumProperty.create("type", Type.class);

    public InputPortBlock() {
        super(PartKind.PORT, ModBlockEntities.RELOCATION_INPUT_PORT);
        registerDefaultState(stateDefinition.any().setValue(TYPE, Type.NONE));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(TYPE);
    }

    /** The type of the port at a state, {@link Type#NONE} for any other block. */
    public static Type type(BlockState state) {
        return state.getBlock() instanceof InputPortBlock ? state.getValue(TYPE) : Type.NONE;
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (player instanceof ServerPlayer sp && level.getBlockEntity(pos) instanceof InputPortBlockEntity port) {
            if (UpgradeBayBlock.may(sp, port)) {
                com.mrgregles.bsp_core.network.BSPNetwork.sendTo(sp, new com.mrgregles.bsp_core.network.InputPortViewPacket(pos, port.view(true)));
            } else {
                sp.displayClientMessage(Component.translatable("message.bsp_core.relocation.not_yours"), true);
            }
        }
        return InteractionResult.CONSUME;
    }
}
