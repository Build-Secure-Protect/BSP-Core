package com.mrgregles.bsp_core.riftchest;

import com.mrgregles.bsp_core.registry.ModMenus;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.network.NetworkHooks;

import javax.annotation.Nullable;

/**
 * A Rift Fluid Adapter's filters (Q23, task EC-7): six cells and the player's inventory. Clicking a cell while carrying a bucket or tank
 * item sets it to that container's fluid; clicking it with nothing carried clears it. With no cell set the adapter takes any fluid. The
 * cells are buttons ({@link #clickMenuButton}), not slots: nothing is put in them. Each cell's fluid reaches the client as a data slot
 * (the fluid's registry number + 1, 0 for none). Only the chest's team may use it.
 */
public class RiftFilterMenu extends AbstractContainerMenu {
    public static final int CELL_Y = 20, INVENTORY_Y = 76;

    private final BlockPos pos;
    private final Direction face;
    @Nullable
    private final RiftChestBlockEntity chest;
    /** Client: each cell's fluid as the server last sent it (registry number + 1, 0 for none). */
    private final int[] shown = new int[RiftChestBlockEntity.FILTERS];

    /** Opens the filters of the Fluid Adapter on {@code face} for a member of the chest's team. */
    public static void open(ServerPlayer sp, BlockPos pos, Direction face) {
        NetworkHooks.openScreen(sp, new SimpleMenuProvider((id, inv, p) -> new RiftFilterMenu(id, inv, pos, face),
                Component.translatable("item.bsp_core.rift_fluid_adapter")), buf -> {
            buf.writeBlockPos(pos);
            buf.writeVarInt(face.get3DDataValue());
        });
    }

    /** Client side, from the packet {@link #open} writes. */
    public RiftFilterMenu(int id, Inventory inv, FriendlyByteBuf buf) {
        this(id, inv, buf.readBlockPos(), Direction.from3DDataValue(buf.readVarInt()));
    }

    public RiftFilterMenu(int id, Inventory inv, BlockPos pos, Direction face) {
        super(ModMenus.RIFT_FILTER.get(), id);
        this.pos = pos;
        this.face = face;
        this.chest = !inv.player.level().isClientSide && inv.player.level().getBlockEntity(pos) instanceof RiftChestBlockEntity c ? c : null;
        for (int i = 0; i < RiftChestBlockEntity.FILTERS; i++) {
            int cell = i;
            addDataSlot(new DataSlot() {
                @Override
                public int get() {
                    if (chest == null) {
                        return shown[cell];
                    }
                    Fluid f = chest.filter(face, cell);
                    return f == null ? 0 : BuiltInRegistries.FLUID.getId(f) + 1;
                }

                @Override
                public void set(int value) {
                    shown[cell] = value;
                }
            });
        }
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 9; c++) {
                addSlot(new Slot(inv, c + r * 9 + 9, 8 + c * 18, INVENTORY_Y + r * 18));
            }
        }
        for (int c = 0; c < 9; c++) {
            addSlot(new Slot(inv, c, 8 + c * 18, INVENTORY_Y + 58));
        }
    }

    /** Left edge of cell {@code i}: six cells centred on a 176-wide screen. */
    public static int cellX(int i) {
        return 34 + i * 18;
    }

    /** Client: the fluid shown in cell {@code i}, or null. */
    @Nullable
    public Fluid shown(int i) {
        int v = shown[i];
        return v <= 0 ? null : BuiltInRegistries.FLUID.byId(v - 1);
    }

    /** Cell {@code id} clicked: set to the carried container's fluid, or cleared when nothing is carried. A container with no fluid changes nothing. */
    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (chest == null || id < 0 || id >= RiftChestBlockEntity.FILTERS || !stillValid(player)) {
            return false;
        }
        ItemStack carried = getCarried();
        if (carried.isEmpty()) {
            chest.setFilter(face, id, null);
            return true;
        }
        FluidStack in = FluidUtil.getFluidContained(carried.copyWithCount(1)).orElse(FluidStack.EMPTY);
        if (in.isEmpty() || RiftTank.isPlasma(in)) {
            return false;
        }
        chest.setFilter(face, id, in.getFluid());
        return true;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        if (chest == null) {
            return true; // the client: the server decides
        }
        if (chest.isRemoved() || player.level().getBlockEntity(pos) != chest || chest.port(face) != RiftPorts.Kind.FLUID
                || player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > 64 || chest.team() == null) {
            return false;
        }
        var team = player instanceof ServerPlayer sp ? com.mrgregles.bsp_core.team.Teams.teamOf(sp.server, sp.getUUID()) : null;
        return team != null && team.id.equals(chest.team());
    }
}
