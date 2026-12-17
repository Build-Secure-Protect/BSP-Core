package com.mrgregles.bsp_core.riftchest;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.team.Team;
import com.mrgregles.bsp_core.team.Teams;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.items.IItemHandler;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.List;
import java.util.UUID;

/**
 * The Rift Chest's ports (Q19 to Q22, task EC-5): an adapter fitted on a side, the back or the bottom of a chest (the dome keeps the top, the latch the front)
 * lets a pipe put items into the chest's team store, never take any out. The port remembers who placed the block touching it (the
 * blocks already there when it is fitted count as the fitter's) and takes items only while that player is on the chest's team; a block
 * placed by a machine, a gadget or an outsider, or one swapped for another block since, is refused. What pipes see is one empty slot that
 * only takes, so no network can list or count the store.
 */
@Mod.EventBusSubscriber(modid = BSPCore.MODID)
public final class RiftPorts {
    private RiftPorts() {}

    public enum Kind { NONE, ITEM, FLUID }

    /** The adapter items. Fitted with a right-click on a face; sneak and right-click the port with an empty hand to take it back. */
    public static class Adapter extends Item {
        public final Kind kind;

        public Adapter(Kind kind) {
            super(new Properties().stacksTo(16));
            this.kind = kind;
        }

        @Override
        public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
            tooltip.add(Component.translatable("tooltip.bsp_core.rift_" + kind.name().toLowerCase() + "_adapter").withStyle(ChatFormatting.GRAY));
        }
    }

    /** A click on a chest with an adapter in hand, or sneaking with an empty hand on a port: true when the click was the port's. */
    public static boolean tryUse(ServerPlayer sp, InteractionHand hand, BlockPos pos, Direction face) {
        if (!(sp.level().getBlockEntity(pos) instanceof RiftChestBlockEntity chest)) {
            return false;
        }
        ItemStack held = sp.getItemInHand(hand);
        boolean fitting = held.getItem() instanceof Adapter;
        boolean removing = !fitting && sp.isSecondaryUseActive() && held.isEmpty() && chest.port(face) != Kind.NONE;
        if (!fitting && !removing) {
            return false;
        }
        Team team = Teams.teamOf(sp.server, sp.getUUID());
        if (chest.team() != null && (team == null || !team.id.equals(chest.team()))) {
            sp.displayClientMessage(Component.translatable("message.bsp_core.rift.port_not_team").withStyle(ChatFormatting.YELLOW), true);
            return true;
        }
        if (removing) {
            ItemStack back = chest.removePort(face);
            if (!back.isEmpty() && !sp.getInventory().add(back)) {
                sp.drop(back, false);
            }
            return true;
        }
        if (face == Direction.UP || sp.level().getBlockState(pos).hasProperty(RiftChestBlock.FACING) && face == sp.level().getBlockState(pos).getValue(RiftChestBlock.FACING)) {
            sp.displayClientMessage(Component.translatable("message.bsp_core.rift.port_top").withStyle(ChatFormatting.YELLOW), true);
            return true;
        }
        if (chest.port(face) != Kind.NONE) {
            sp.displayClientMessage(Component.translatable("message.bsp_core.rift.port_taken").withStyle(ChatFormatting.YELLOW), true);
            return true;
        }
        chest.fitPort(face, ((Adapter) held.getItem()).kind, sp.getUUID());
        if (!sp.getAbilities().instabuild) {
            held.shrink(1);
        }
        return true;
    }

    /** A real player placed a block: a Rift Chest port it touches remembers who. Machines, gadgets and fake players are not remembered. */
    @SubscribeEvent
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer sp) || sp instanceof FakePlayer || !(event.getLevel() instanceof Level level)) {
            return;
        }
        BlockPos at = event.getPos();
        for (Direction d : Direction.values()) {
            if (level.getBlockEntity(at.relative(d)) instanceof RiftChestBlockEntity chest && chest.port(d.getOpposite()) != Kind.NONE) {
                chest.neighbourPlaced(d.getOpposite(), at, sp.getUUID());
            }
        }
    }

    /** What a pipe on a port sees: one empty slot that takes items for the chest's team store and gives nothing. */
    static final class ItemPort implements IItemHandler {
        private final RiftChestBlockEntity chest;
        private final Direction face;

        ItemPort(RiftChestBlockEntity chest, Direction face) {
            this.chest = chest;
            this.face = face;
        }

        @Override
        public int getSlots() {
            return 1;
        }

        @Nonnull
        @Override
        public ItemStack getStackInSlot(int slot) {
            return ItemStack.EMPTY;
        }

        @Nonnull
        @Override
        public ItemStack insertItem(int slot, @Nonnull ItemStack stack, boolean simulate) {
            MinecraftServer server = chest.getLevel() == null ? null : chest.getLevel().getServer();
            UUID team = chest.team(), by = chest.acceptingFor(face);
            if (server == null || team == null || by == null || stack.isEmpty()) {
                return stack;
            }
            return RiftStores.offer(server, team, stack, simulate, Teams.nameOf(server, by));
        }

        @Nonnull
        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return ItemStack.EMPTY;
        }

        @Override
        public int getSlotLimit(int slot) {
            return 64;
        }

        /** The same answer {@link #insertItem} gives for the item: pipes that ask first (Mekanism) never plan a move the insert refuses. */
        @Override
        public boolean isItemValid(int slot, @Nonnull ItemStack stack) {
            return RiftRules.allowed(stack) && chest.team() != null && chest.acceptingFor(face) != null;
        }
    }
}
