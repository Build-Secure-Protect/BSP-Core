package com.mrgregles.bsp_core.riftchest;

import com.mrgregles.bsp_core.team.Team;
import com.mrgregles.bsp_core.team.TeamLedger;
import com.mrgregles.bsp_core.team.Teams;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * What a Rift Chest tells Jade (compat/jade/BspJadePlugin draws it): the chest's team for everyone; for its own team the store's slots and
 * tanks as this server knows them, whether anything waits in this server's queue, and the filters of a Fluid Adapter looked at. The port
 * looked at and its state are drawn for everyone (the status strip shows it anyway). Kept apart from Jade so the GameTests can read it.
 * Nothing here asks the database: a store this server has not seen says so, and one not held here now is marked as last seen here.
 */
public final class RiftJade {
    public static final String TEAM = "RiftTeam", NO_TEAM = "RiftNoTeam", MINE = "RiftMine", SLOTS = "RiftSlots", UNSEEN = "RiftUnseen",
            TANKS = "RiftTanks", STALE = "RiftStale", QUEUED = "RiftQueued", PORT = "RiftPort", PORT_STATUS = "RiftPortStatus", FILTERS = "RiftFilters";

    private RiftJade() {}

    /** The lines' data for {@code viewer} looking at {@code side} of {@code chest}. */
    public static CompoundTag data(RiftChestBlockEntity chest, UUID viewer, @Nullable Direction side) {
        CompoundTag out = new CompoundTag();
        if (!(chest.getLevel() instanceof ServerLevel level)) {
            return out;
        }
        var server = level.getServer();
        UUID teamId = chest.team();
        Team team = teamId == null ? null : TeamLedger.get(server).team(teamId);
        if (team == null) {
            out.putBoolean(NO_TEAM, true);
        } else {
            out.putString(TEAM, team.name);
        }
        if (side != null && chest.port(side) != RiftPorts.Kind.NONE) {
            out.putString(PORT, chest.port(side).name());
            out.putInt(PORT_STATUS, chest.portStatus(side));
        }
        Team viewers = Teams.teamOf(server, viewer);
        if (team == null || viewers == null || !viewers.id.equals(team.id)) {
            return out; // the store is the team's business
        }
        out.putBoolean(MINE, true);
        RiftStore store = RiftStores.seen(team.id);
        if (store == null) {
            out.putBoolean(UNSEEN, true);
        } else {
            out.putInt(SLOTS, store.slots());
            if (RiftStores.live(team.id) == null) {
                out.putBoolean(STALE, true); // as this server last saw it: another server may have changed it since
            }
            ListTag tanks = new ListTag();
            for (RiftTank tank : store.tanks) {
                CompoundTag t = new CompoundTag();
                FluidStack fluid = tank.getFluid();
                var id = fluid.isEmpty() ? null : ForgeRegistries.FLUIDS.getKey(fluid.getFluid());
                t.putString("F", id == null ? "" : id.toString());
                t.putInt("A", fluid.getAmount());
                t.putInt("C", tank.getCapacity());
                t.putBoolean("L", tank.locked());
                var locked = tank.lockedFluid();
                var lockedId = locked == null ? null : ForgeRegistries.FLUIDS.getKey(locked);
                t.putString("LF", lockedId == null ? "" : lockedId.toString());
                tanks.add(t);
            }
            out.put(TANKS, tanks);
        }
        if (RiftInbox.get(server).waiting(team.id)) {
            out.putBoolean(QUEUED, true);
        }
        if (side != null && chest.port(side) == RiftPorts.Kind.FLUID) {
            ListTag filters = new ListTag();
            for (int i = 0; i < RiftChestBlockEntity.FILTERS; i++) {
                var f = chest.filter(side, i);
                var id = f == null ? null : ForgeRegistries.FLUIDS.getKey(f);
                if (id != null) {
                    filters.add(net.minecraft.nbt.StringTag.valueOf(id.toString()));
                }
            }
            out.put(FILTERS, filters);
        }
        return out;
    }

    /** The tank list of {@link #data}, as tags with F (fluid id, "" when empty), A (mB), C (capacity mB), L (locked), LF (locked fluid id or ""). */
    public static ListTag tanks(CompoundTag data) {
        return data.getList(TANKS, Tag.TAG_COMPOUND);
    }
}
