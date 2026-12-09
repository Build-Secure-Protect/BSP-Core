package com.mrgregles.bsp_core.raid;

import com.mrgregles.bsp_core.BSPCore;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.AnvilRepairEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;

/**
 * Keeps raid kit gear (the KIT mark) inside raids. Leaving a server removes every marked stack the player carries, with no refund
 * (the owner's rule: raid kit gear is only for PvP arenas and extraction, never a head start on the main servers), and so does the
 * settle of every login. Marked stacks are pulled out of any container screen's slots but the player's own inventory and Curios, and
 * out of the inventory's 2x2 crafting grid; a crafting or anvil result made from marked gear carries the mark too.
 */
@Mod.EventBusSubscriber(modid = BSPCore.MODID)
public final class RaidKitGuard {
    private RaidKitGuard() {}

    // ------------------------------------------------------------------ removal

    /**
     * Removes every marked stack from the player: inventory, armour, offhand, the cursor, the 2x2 crafting grid, the ender chest and
     * Curios (the Holo Grid's INVENTORY box is the player's own inventory). Returns how many stacks went. Needs no connection.
     */
    public static int removeKitItems(ServerPlayer player) {
        int n = 0;
        Inventory inv = player.getInventory();
        n += clear(inv);
        if (RaidMark.isKitItem(player.containerMenu.getCarried())) {
            player.containerMenu.setCarried(ItemStack.EMPTY);
            n++;
        }
        if (player.containerMenu != player.inventoryMenu && RaidMark.isKitItem(player.inventoryMenu.getCarried())) {
            player.inventoryMenu.setCarried(ItemStack.EMPTY);
            n++;
        }
        n += clear(player.inventoryMenu.getCraftSlots());
        n += clear(player.getEnderChestInventory());
        n += clearCurios(player);
        if (n > 0) {
            inv.setChanged();
            player.containerMenu.broadcastChanges();
            player.inventoryMenu.broadcastChanges();
            BSPCore.LOGGER.info("Raid kits: {} raid kit stack(s) taken from {}", n, player.getGameProfile().getName());
        }
        return n;
    }

    private static int clear(Container c) {
        int n = 0;
        for (int i = 0; i < c.getContainerSize(); i++) {
            if (RaidMark.isKitItem(c.getItem(i))) {
                c.setItem(i, ItemStack.EMPTY);
                n++;
            }
        }
        return n;
    }

    /** Empties every Curios slot (and cosmetic slot) holding a marked stack, read by reflection; 0 without Curios. */
    static int clearCurios(ServerPlayer player) {
        if (!ModList.get().isLoaded("curios")) {
            return 0;
        }
        int n = 0;
        try {
            Object lazy = Class.forName("top.theillusivec4.curios.api.CuriosApi").getMethod("getCuriosInventory", net.minecraft.world.entity.LivingEntity.class)
                    .invoke(null, player);
            Object handler = ((net.minecraftforge.common.util.LazyOptional<?>) lazy).orElse(null);
            if (handler == null) {
                return 0;
            }
            // the methods are read from Curios' public interfaces, so a non-public implementation class can still be called
            Class<?> handlerApi = Class.forName("top.theillusivec4.curios.api.type.capability.ICuriosItemHandler");
            Class<?> stacksApi = Class.forName("top.theillusivec4.curios.api.type.inventory.ICurioStacksHandler");
            Map<?, ?> curios = (Map<?, ?>) handlerApi.getMethod("getCurios").invoke(handler);
            for (Object stacks : curios.values()) {
                for (String getter : new String[] {"getStacks", "getCosmeticStacks"}) {
                    var items = (net.minecraftforge.items.IItemHandlerModifiable) stacksApi.getMethod(getter).invoke(stacks);
                    for (int i = 0; i < items.getSlots(); i++) {
                        if (RaidMark.isKitItem(items.getStackInSlot(i))) {
                            items.setStackInSlot(i, ItemStack.EMPTY);
                            n++;
                        }
                    }
                }
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            BSPCore.LOGGER.warn("Raid kits: the Curios slots of {} could not be checked: {}", player.getGameProfile().getName(), e.toString());
        }
        return n;
    }

    // ------------------------------------------------------------------ joining and leaving

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            RaidKits.onLogin(player);
        }
    }

    /**
     * Leaving the server: every marked stack goes, with no refund. HIGH runs after Region Guard's own exit work at HIGHEST and before
     * BSP-InventorySync saves the player at LOWEST, so no saved inventory carries raid kit gear to another server.
     */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            removeKitItems(player);
            RaidKits.onLogout(player);
        }
    }

    /** The login settled (after BSP-InventorySync's restore): raid kit gear restored from anywhere goes, and owed coins are paid. */
    public static void onSettle(ServerPlayer player) {
        if (removeKitItems(player) > 0) {
            player.displayClientMessage(Component.translatable("message.bsp_core.raid.removed_at_login").withStyle(ChatFormatting.GOLD), false);
        }
        RaidKits.onSettle(player);
    }

    // ------------------------------------------------------------------ containers and crafting

    private static int retryTicks;

    /** Every 30 seconds: players whose raid gear row could not be read at login are read again. */
    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && ++retryTicks >= 600) {
            retryTicks = 0;
            RaidKits.retryReads(event.getServer());
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.player instanceof ServerPlayer player) {
            ejectFromForeignSlots(player);
        }
    }

    /** Whether a slot is the player's own: their inventory, or a Curios slot (worn gear stays worn). */
    static boolean ownSlot(ServerPlayer player, Slot slot) {
        return slot.container instanceof Inventory || slot.getClass().getName().toLowerCase(java.util.Locale.ROOT).contains("curio");
    }

    /** Gives marked stacks in other slots of the open screen, and in the 2x2 crafting grid, back to the player. Every tick. */
    public static void ejectFromForeignSlots(ServerPlayer player) {
        boolean ejected = false;
        if (player.containerMenu != player.inventoryMenu) {
            for (Slot slot : player.containerMenu.slots) {
                if (ownSlot(player, slot) || !RaidMark.isKitItem(slot.getItem())) {
                    continue;
                }
                ItemStack gear = slot.getItem().copy();
                slot.set(ItemStack.EMPTY);
                slot.setChanged();
                giveBack(player, gear);
                ejected = true;
            }
        }
        var grid = player.inventoryMenu.getCraftSlots();
        for (int i = 0; i < grid.getContainerSize(); i++) {
            if (RaidMark.isKitItem(grid.getItem(i))) {
                ItemStack gear = grid.getItem(i).copy();
                grid.setItem(i, ItemStack.EMPTY);
                giveBack(player, gear);
                ejected = true;
            }
        }
        if (ejected) {
            player.containerMenu.broadcastChanges();
            player.inventoryMenu.broadcastChanges();
            player.displayClientMessage(Component.translatable("message.bsp_core.raid.container_blocked").withStyle(ChatFormatting.GOLD), true);
        }
    }

    /** Back into the inventory; what doesn't fit drops at the player's feet, still marked. */
    private static void giveBack(ServerPlayer player, ItemStack stack) {
        if (!player.getInventory().add(stack) && !stack.isEmpty()) {
            player.drop(stack, false);
        }
    }

    /** A crafting result made from marked gear is marked too (crafting tables and the 2x2 grid of other screens' kinds). */
    @SubscribeEvent
    public static void onCrafted(PlayerEvent.ItemCraftedEvent event) {
        var grid = event.getInventory();
        for (int i = 0; i < grid.getContainerSize(); i++) {
            ItemStack in = grid.getItem(i);
            if (RaidMark.isKitItem(in)) {
                RaidMark.mark(event.getCrafting(), RaidMark.isMarked(in) ? RaidMark.kitOf(in) : "nested");
                return;
            }
        }
    }

    /** An anvil result made with marked gear on either side is marked too. */
    @SubscribeEvent
    public static void onAnvil(AnvilRepairEvent event) {
        ItemStack left = event.getLeft(), right = event.getRight();
        if (RaidMark.isKitItem(left) || RaidMark.isKitItem(right)) {
            ItemStack from = RaidMark.isMarked(left) ? left : right;
            RaidMark.mark(event.getOutput(), RaidMark.isMarked(from) ? RaidMark.kitOf(from) : "nested");
        }
    }
}
