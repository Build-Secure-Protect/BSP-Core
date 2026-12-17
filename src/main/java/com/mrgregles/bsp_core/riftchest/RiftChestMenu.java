package com.mrgregles.bsp_core.riftchest;

import com.mrgregles.bsp_core.registry.ModMenus;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.items.SlotItemHandler;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * The Rift Chest's screen, look A (Tank Column) without tanks yet: the store's rows (3 to 6), then the player's inventory and hotbar, as
 * a vanilla chest's. On the server its slots are the live store {@link RiftStores} holds for the team on this server, shared by every
 * teammate looking at it here: a change marks the store to be written, and a click keeps the screen from closing as idle. Forbidden
 * items ({@link RiftRules}) never go in. The screen closes when the store is no longer held here (lost, a season reset, a Slot Upgrade),
 * when the player walks off, or when they are no longer on the team.
 */
public class RiftChestMenu extends AbstractContainerMenu {
    public static final int SLOT_X = 8, SLOT_Y = 18;

    private final int rows;
    private final BlockPos pos;
    private final String teamName;
    private final Player viewer;
    @Nullable
    private final RiftStore store;
    @Nullable
    private final UUID team;
    /** Server: the player has the LOG view open (sent the log as it changes). Client: the screen shows the log, so the store's slots are hidden. */
    private boolean logOpen;
    public static final int BUTTON_ITEMS = 0, BUTTON_LOG = 1;

    /** Client side, from the packet {@link RiftChestBlock#openFor} writes: the position, the rows, the team's name. */
    public RiftChestMenu(int id, Inventory inv, FriendlyByteBuf buf) {
        this(id, inv, null, null, buf.readBlockPos(), buf.readVarInt(), buf.readUtf(32));
    }

    public RiftChestMenu(int id, Inventory inv, RiftStore store, UUID team, int rows, BlockPos pos) {
        this(id, inv, store, team, pos, rows, "");
    }

    private RiftChestMenu(int id, Inventory inv, @Nullable RiftStore store, @Nullable UUID team, BlockPos pos, int rows, String teamName) {
        super(ModMenus.RIFT_CHEST.get(), id);
        this.rows = rows;
        this.pos = pos;
        this.teamName = teamName;
        this.viewer = inv.player;
        this.store = store;
        this.team = team;
        ItemStackHandler slots = store == null ? new ItemStackHandler(rows * 9) : new ItemStackHandler(store.items) {
            @Override
            protected void onContentsChanged(int slot) {
                RiftStores.changed(team);
            }

            @Override
            public boolean isItemValid(int slot, ItemStack stack) {
                return RiftRules.allowed(stack);
            }
        };
        if (store != null && inv.player.level().getBlockEntity(pos) instanceof RiftChestBlockEntity chest) {
            chest.startOpen(inv.player);
        }
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < 9; c++) {
                addSlot(new SlotItemHandler(slots, c + r * 9, SLOT_X + c * 18, SLOT_Y + r * 18) {
                    @Override
                    public boolean mayPlace(ItemStack stack) {
                        return RiftRules.allowed(stack) && super.mayPlace(stack);
                    }

                    @Override
                    public boolean isActive() {
                        return !(store == null && logOpen); // on the client, hidden under the LOG view
                    }
                });
            }
        }
        int y = inventoryY(rows);
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 9; c++) {
                addSlot(new Slot(inv, c + r * 9 + 9, SLOT_X + c * 18, y + r * 18));
            }
        }
        for (int c = 0; c < 9; c++) {
            addSlot(new Slot(inv, c, SLOT_X + c * 18, y + 58));
        }
    }

    /** Top of the player's inventory rows: 13 below the store's rows, as a vanilla chest. */
    public static int inventoryY(int rows) {
        return SLOT_Y + rows * 18 + 13;
    }

    public static int imageHeight(int rows) {
        return inventoryY(rows) + 76 + 7;
    }

    public int rows() {
        return rows;
    }

    public String teamName() {
        return teamName;
    }

    @Nullable
    public UUID team() {
        return team;
    }

    public boolean shows(BlockPos at) {
        return pos.equals(at);
    }

    @Override
    public void clicked(int slot, int button, ClickType type, Player player) {
        if (store == null || team == null) {
            super.clicked(slot, button, type, player);
            return;
        }
        java.util.List<ItemStack> before = RiftLog.snapshot(store, rows * 9);
        super.clicked(slot, button, type, player);
        RiftStores.touch(team, player.getUUID());
        if (RiftLog.record(store, before, player.getGameProfile().getName(), System.currentTimeMillis()) && player instanceof ServerPlayer sp) {
            RiftStores.changed(team);
            RiftLog.sendToWatchers(sp.server, team, store);
        }
    }

    /** The ITEMS and LOG keys: LOG sends the team's log and keeps it coming while the view is open. */
    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (id != BUTTON_ITEMS && id != BUTTON_LOG) {
            return false;
        }
        logOpen = id == BUTTON_LOG;
        if (logOpen && store != null && player instanceof ServerPlayer sp) {
            RiftLog.send(sp, store);
        }
        if (team != null) {
            RiftStores.touch(team, player.getUUID());
        }
        return true;
    }

    public boolean logOpen() {
        return logOpen;
    }

    /** Client: the screen switched views. */
    public void showLog(boolean log) {
        this.logOpen = log;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem(), before = stack.copy();
        int storeSlots = rows * 9;
        if (index < storeSlots) {
            if (!moveItemStackTo(stack, storeSlots, slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else if (logOpen || !RiftRules.allowed(stack) || !moveItemStackTo(stack, 0, storeSlots, false)) { // never into the store hidden under the log
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        return before;
    }

    @Override
    public boolean stillValid(Player player) {
        if (store == null) {
            return true; // the client: the server decides
        }
        if (player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > 64
                || !(player.level().getBlockEntity(pos) instanceof RiftChestBlockEntity)
                || RiftStores.live(team) != store) {
            return false;
        }
        var now = player instanceof ServerPlayer sp ? com.mrgregles.bsp_core.team.Teams.teamOf(sp.server, sp.getUUID()) : null;
        return now != null && now.id.equals(team);
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        if (store != null && player instanceof ServerPlayer sp) {
            if (sp.level().getBlockEntity(pos) instanceof RiftChestBlockEntity chest) {
                chest.stopOpen(player);
            }
            RiftStores.viewerLeft(sp.server, team, sp.getUUID());
        }
    }
}
