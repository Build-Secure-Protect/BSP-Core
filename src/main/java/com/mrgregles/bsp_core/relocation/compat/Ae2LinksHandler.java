package com.mrgregles.bsp_core.relocation.compat;

import com.mrgregles.bsp_core.relocation.Box;
import com.mrgregles.bsp_core.relocation.MovedLinks;
import com.mrgregles.bsp_core.relocation.RelocationHandler;
import com.mrgregles.bsp_core.relocation.Shift;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.ArrayList;
import java.util.List;

/**
 * AE2 in a relocation: its blocks move as they are; a wireless terminal names the Wireless Access Point it was linked at by position,
 * so where each access point went is noted ({@link MovedLinks}) and a terminal kept anywhere finds it (owner, 2026-12-24).
 */
public final class Ae2LinksHandler implements RelocationHandler {
    private final Class<?> accessPoint;

    public Ae2LinksHandler() {
        try {
            accessPoint = Class.forName("appeng.api.implementations.blockentities.IWirelessAccessPoint");
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException("AE2 is not the version BSP-Core's relocation knows (15)", e);
        }
    }

    @Override
    public String name() {
        return "AE2 wireless links";
    }

    @Override
    public void moved(ServerLevel level, Shift shift) {
        ServerLevel there = shift.otherWorld() ? level.getServer().getLevel(shift.toDimension()) : level;
        if (!shift.carries() || there == null) {
            return; // a move that stopped before it was noted: nothing went anywhere
        }
        Box to = shift.to();
        List<BlockPos> went = new ArrayList<>();
        for (int cx = to.minChunkX(); cx <= to.maxChunkX(); cx++) {
            for (int cz = to.minChunkZ(); cz <= to.maxChunkZ(); cz++) {
                for (BlockEntity be : there.getChunk(cx, cz).getBlockEntities().values()) {
                    BlockPos from = be.getBlockPos().subtract(shift.offset());
                    if (accessPoint.isInstance(be) && to.contains(be.getBlockPos()) && shift.covers(from)) {
                        went.add(from);
                    }
                }
            }
        }
        MovedLinks.get(level.getServer()).note(went, shift);
    }

    /** FR-7: an access point broken at the landing stands at home again: terminals that followed it find it there. */
    @Override
    public net.minecraft.nbt.CompoundTag outside(ServerLevel level, com.mrgregles.bsp_core.relocation.Box box, java.util.function.Predicate<BlockPos> inside, List<net.minecraft.nbt.Tag> data) {
        return Reflect.standing(level, box, inside).stream().anyMatch(accessPoint::isInstance) ? new net.minecraft.nbt.CompoundTag() : null;
    }

    @Override
    public void outsideBack(ServerLevel level, com.mrgregles.bsp_core.relocation.Box box, java.util.function.Predicate<BlockPos> inside, net.minecraft.nbt.CompoundTag saved,
                            @javax.annotation.Nullable Shift shift) {
        if (shift != null) {
            moved(level, shift);
        }
    }
}
