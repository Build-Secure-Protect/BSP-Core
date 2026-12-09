package com.mrgregles.bsp_core.raid;

import com.mrgregles.bsp_core.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * The lower half of a Raid Kit Shop. Nothing is saved: its front shows the icons of the first {@link #ICONS} switched-on raid kits,
 * sent to clients when the chunk loads and again whenever the lists change.
 */
public class RaidShopBlockEntity extends BlockEntity {
    public static final int ICONS = 6;
    /** The shops loaded on this server (server side only), to send fresh icons when the lists change. */
    private static final Set<RaidShopBlockEntity> LOADED = Collections.newSetFromMap(new WeakHashMap<>());

    /** Client: the icons the front shows, from the update tag. */
    private final List<ItemStack> icons = new ArrayList<>();

    public RaidShopBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.RAID_KIT_SHOP.get(), pos, state);
    }

    public List<ItemStack> icons() {
        return icons;
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && !level.isClientSide) {
            synchronized (LOADED) {
                LOADED.add(this);
            }
        }
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        synchronized (LOADED) {
            LOADED.remove(this);
        }
    }

    /** The lists changed: every loaded shop sends its new icons. */
    static void listsChanged(MinecraftServer server) {
        List<RaidShopBlockEntity> all;
        synchronized (LOADED) {
            all = new ArrayList<>(LOADED);
        }
        for (RaidShopBlockEntity be : all) {
            if (be.level != null && !be.level.isClientSide && !be.isRemoved() && be.level.getServer() == server) {
                be.level.sendBlockUpdated(be.worldPosition, be.getBlockState(), be.getBlockState(), 3);
            }
        }
    }

    @Override
    public AABB getRenderBoundingBox() {
        return new AABB(worldPosition).expandTowards(0, 1.2, 0).inflate(0.2);
    }

    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = new CompoundTag();
        ListTag list = new ListTag();
        if (level != null && level.getServer() != null && RaidKits.enabled()) {
            for (RaidKit k : RaidKits.kits(level.getServer())) {
                if (k.enabled && list.size() < ICONS) {
                    list.add(k.iconOrFirst().copyWithCount(1).save(new CompoundTag()));
                }
            }
        }
        tag.put("Icons", list);
        return tag;
    }

    @Override
    public void handleUpdateTag(CompoundTag tag) {
        icons.clear();
        for (Tag t : tag.getList("Icons", Tag.TAG_COMPOUND)) {
            ItemStack s = ItemStack.of((CompoundTag) t);
            if (!s.isEmpty()) {
                icons.add(s);
            }
        }
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void onDataPacket(net.minecraft.network.Connection net, ClientboundBlockEntityDataPacket pkt) {
        if (pkt.getTag() != null) {
            handleUpdateTag(pkt.getTag());
        }
    }
}
