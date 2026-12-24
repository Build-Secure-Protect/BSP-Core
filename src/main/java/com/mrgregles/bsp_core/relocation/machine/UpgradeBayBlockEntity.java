package com.mrgregles.bsp_core.relocation.machine;

import com.mrgregles.bsp_core.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/** An Upgrade Bay: four slots cut into its slant, one per chip family (RL-0). The chips stand in them and show to everyone. */
public class UpgradeBayBlockEntity extends PartBlockEntity {
    private final ItemStack[] slots = new ItemStack[UpgradeChipItem.Family.values().length];

    public UpgradeBayBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.UPGRADE_BAY.get(), pos, state);
        java.util.Arrays.fill(slots, ItemStack.EMPTY);
    }

    public ItemStack slot(UpgradeChipItem.Family f) {
        return slots[f.ordinal()];
    }

    /** Puts one of {@code stack} into its family's slot if that slot is empty; returns whether it went in. */
    public boolean insert(ItemStack stack) {
        if (!(stack.getItem() instanceof UpgradeChipItem chip) || !slots[chip.family().ordinal()].isEmpty()) {
            return false;
        }
        slots[chip.family().ordinal()] = stack.copyWithCount(1);
        changed();
        return true;
    }

    /** Takes out the chip in the last filled slot, or nothing. */
    public ItemStack takeLast() {
        for (int i = slots.length - 1; i >= 0; i--) {
            if (!slots[i].isEmpty()) {
                ItemStack out = slots[i];
                slots[i] = ItemStack.EMPTY;
                changed();
                return out;
            }
        }
        return ItemStack.EMPTY;
    }

    public List<ItemStack> chips() {
        List<ItemStack> out = new ArrayList<>();
        for (ItemStack s : slots) {
            if (!s.isEmpty()) {
                out.add(s);
            }
        }
        return out;
    }

    private void changed() {
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        ListTag list = new ListTag();
        for (int i = 0; i < slots.length; i++) {
            if (!slots[i].isEmpty()) {
                CompoundTag c = slots[i].save(new CompoundTag());
                c.putByte("Slot", (byte) i);
                list.add(c);
            }
        }
        tag.put("Chips", list);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        java.util.Arrays.fill(slots, ItemStack.EMPTY);
        for (Tag t : tag.getList("Chips", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            int i = c.getByte("Slot");
            if (i >= 0 && i < slots.length) {
                slots[i] = ItemStack.of(c);
            }
        }
    }

    /** The chips at the back stand a little higher than the block. */
    @Override
    public net.minecraft.world.phys.AABB getRenderBoundingBox() {
        return new net.minecraft.world.phys.AABB(worldPosition).expandTowards(0, 0.1, 0);
    }

    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag t = saveWithoutMetadata();
        t.remove("Placer"); // clients need only the chips
        return t;
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
