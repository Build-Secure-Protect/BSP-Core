package com.mrgregles.bsp_core.riftchest;

import com.mrgregles.bsp_core.team.Team;
import com.mrgregles.bsp_core.team.Teams;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

/**
 * The Rift Chest's upgrades, used on any of the team's chests with a right-click; they belong to the team's store, are used up and do
 * not come back (Q16). Each line goes in order, I then II then III: Slot Upgrades add a row of 9 (Q65); Tank Upgrades add a tank (Q14);
 * Capacity Upgrades double every tank, 32 to 64, 128 and 256 buckets (Q15), once the store has a tank.
 */
public final class RiftUpgrades {
    private RiftUpgrades() {}

    /** Which tier an upgrade raises. */
    public enum Line { SLOTS, TANKS, CAPACITY }

    /** An upgrade of tier 1 to 3 on one line: it raises the store's tier on that line from tier - 1 to tier. */
    public static class Upgrade extends Item {
        public final Line line;
        public final int tier;

        public Upgrade(Line line, int tier) {
            super(new Properties().stacksTo(16));
            this.line = line;
            this.tier = tier;
        }

        @Override
        public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
            Object n = switch (line) {
                case SLOTS -> RiftStore.BASE_SLOTS + RiftStore.ROW * tier;
                case TANKS -> tier;
                case CAPACITY -> (RiftStore.BASE_TANK_MB << tier) / 1000;
            };
            tooltip.add(Component.translatable("tooltip.bsp_core.rift_" + line.name().toLowerCase() + "_upgrade", n).withStyle(ChatFormatting.GRAY));
        }

        int current(RiftStore s) {
            return switch (line) {
                case SLOTS -> s.slotTier;
                case TANKS -> s.tankTier;
                case CAPACITY -> s.capTier;
            };
        }

        void raise(RiftStore s) {
            switch (line) {
                case SLOTS -> s.slotTier = tier;
                case TANKS -> s.tankTier = tier;
                case CAPACITY -> s.capTier = tier;
            }
            s.fitTanks();
        }
    }

    /** The player used an upgrade on a chest: true when the click was an upgrade's (whatever came of it), so the chest does not open. */
    public static boolean tryApply(ServerPlayer sp, InteractionHand hand, BlockPos pos) {
        ItemStack held = sp.getItemInHand(hand);
        if (!(held.getItem() instanceof Upgrade up)) {
            return false;
        }
        Team team = Teams.teamOf(sp.server, sp.getUUID());
        if (team == null) {
            sp.displayClientMessage(Component.translatable("message.bsp_core.rift.no_team").withStyle(ChatFormatting.YELLOW), true);
            return true;
        }
        int[] was = {-1};
        boolean[] noTank = {false};
        ItemStack taken = sp.getAbilities().instabuild ? ItemStack.EMPTY : held.split(1); // taken first, given back if nothing comes of it
        RiftStores.modify(sp.server, team.id, store -> {
            was[0] = up.current(store);
            noTank[0] = up.line == Line.CAPACITY && store.tankTier == 0;
            if (was[0] != up.tier - 1 || noTank[0]) {
                return false;
            }
            up.raise(store);
            return true;
        }, ok -> {
            if (!ok && !taken.isEmpty() && !sp.getInventory().add(taken)) {
                sp.drop(taken, false);
            }
            if (ok) {
                RiftStores.closeScreens.accept(sp.server, team.id); // the screens are rebuilt with the new rows when opened again
                Object n = switch (up.line) {
                    case SLOTS -> RiftStore.BASE_SLOTS + RiftStore.ROW * up.tier;
                    case TANKS -> up.tier;
                    case CAPACITY -> (RiftStore.BASE_TANK_MB << up.tier) / 1000;
                };
                sp.displayClientMessage(Component.translatable("message.bsp_core.rift." + up.line.name().toLowerCase() + "_up", n).withStyle(ChatFormatting.AQUA), true);
            } else if (noTank[0]) {
                sp.displayClientMessage(Component.translatable("message.bsp_core.rift.capacity_no_tank").withStyle(ChatFormatting.YELLOW), true);
            } else if (was[0] >= up.tier) {
                sp.displayClientMessage(Component.translatable("message.bsp_core.rift.upgrade_have").withStyle(ChatFormatting.YELLOW), true);
            } else if (was[0] >= 0) {
                sp.displayClientMessage(Component.translatable("message.bsp_core.rift.upgrade_order", Component.translatable(
                        "item.bsp_core.rift_" + up.line.name().toLowerCase().replace("slots", "slot").replace("tanks", "tank") + "_upgrade_" + (was[0] + 1))).withStyle(ChatFormatting.YELLOW), true);
            } else {
                sp.displayClientMessage(Component.translatable("message.bsp_core.rift.busy").withStyle(ChatFormatting.GOLD), true);
            }
        });
        return true;
    }
}
