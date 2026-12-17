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
 * not come back (Q16). Slot Upgrade I, II and III each add a row of 9 (Q65), in order. The tank upgrades come with the tanks (EC-6).
 */
public final class RiftUpgrades {
    private RiftUpgrades() {}

    /** A Slot Upgrade of tier 1 to 3: it raises the store from tier - 1 to tier. */
    public static class SlotUpgrade extends Item {
        public final int tier;

        public SlotUpgrade(int tier) {
            super(new Properties().stacksTo(16));
            this.tier = tier;
        }

        @Override
        public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
            tooltip.add(Component.translatable("tooltip.bsp_core.rift_slot_upgrade", RiftStore.BASE_SLOTS + RiftStore.ROW * tier).withStyle(ChatFormatting.GRAY));
        }
    }

    /** The player used an upgrade on a chest: true when the click was an upgrade's (whatever came of it), so the chest does not open. */
    public static boolean tryApply(ServerPlayer sp, InteractionHand hand, BlockPos pos) {
        ItemStack held = sp.getItemInHand(hand);
        if (!(held.getItem() instanceof SlotUpgrade up)) {
            return false;
        }
        Team team = Teams.teamOf(sp.server, sp.getUUID());
        if (team == null) {
            sp.displayClientMessage(Component.translatable("message.bsp_core.rift.no_team").withStyle(ChatFormatting.YELLOW), true);
            return true;
        }
        int[] was = {-1};
        ItemStack taken = sp.getAbilities().instabuild ? ItemStack.EMPTY : held.split(1); // taken first, given back if nothing comes of it
        RiftStores.modify(sp.server, team.id, store -> {
            was[0] = store.slotTier;
            if (store.slotTier != up.tier - 1) {
                return false;
            }
            store.slotTier = up.tier;
            return true;
        }, ok -> {
            if (!ok && !taken.isEmpty() && !sp.getInventory().add(taken)) {
                sp.drop(taken, false);
            }
            if (ok) {
                RiftStores.closeScreens.accept(sp.server, team.id); // the screens are rebuilt with the new rows when opened again
                sp.displayClientMessage(Component.translatable("message.bsp_core.rift.slots_up", RiftStore.BASE_SLOTS + RiftStore.ROW * up.tier)
                        .withStyle(ChatFormatting.AQUA), true);
            } else if (was[0] >= up.tier) {
                sp.displayClientMessage(Component.translatable("message.bsp_core.rift.slots_have").withStyle(ChatFormatting.YELLOW), true);
            } else if (was[0] >= 0) {
                sp.displayClientMessage(Component.translatable("message.bsp_core.rift.slots_order", "I".repeat(up.tier - 1)).withStyle(ChatFormatting.YELLOW), true);
            } else {
                sp.displayClientMessage(Component.translatable("message.bsp_core.rift.busy").withStyle(ChatFormatting.GOLD), true);
            }
        });
        return true;
    }
}
