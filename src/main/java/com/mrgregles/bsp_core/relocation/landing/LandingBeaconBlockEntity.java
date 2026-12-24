package com.mrgregles.bsp_core.relocation.landing;

import com.mrgregles.bsp_core.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;
import java.util.UUID;

/** A Landing Beacon's name and who placed it. It puts itself back in the {@link BeaconLedger} when it loads (a moved or restored one). */
public class LandingBeaconBlockEntity extends BlockEntity {
    private String name = "";
    @Nullable
    private UUID placer;

    public LandingBeaconBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.LANDING_BEACON.get(), pos, state);
    }

    public void set(String name, UUID placer) {
        this.name = name;
        this.placer = placer;
        setChanged();
    }

    /** Who may rename it: whoever placed it, their teammates, and admins (one nobody placed: admins only; review A5.10). */
    public boolean mayRename(net.minecraft.server.level.ServerPlayer player) {
        return com.mrgregles.bsp_core.admin.Admins.isAdmin(player) || placer != null && (placer.equals(player.getUUID())
                || com.mrgregles.bsp_core.api.BspTeams.sameTeam(player.server, placer, player.getUUID()));
    }

    /**
     * Renames it, when {@code player} may and stands within 8 blocks; the name is trimmed and cut to 32 characters. The beacon list
     * follows. Returns whether it changed.
     */
    public boolean rename(net.minecraft.server.level.ServerPlayer player, String to) {
        String n = to.trim();
        if (n.length() > 32) {
            n = n.substring(0, 32);
        }
        if (n.isEmpty() || !mayRename(player) || player.distanceToSqr(worldPosition.getCenter()) > 8 * 8 || !(level instanceof ServerLevel sl)) {
            return false;
        }
        name = n;
        setChanged();
        UUID who = placer != null ? placer : player.getUUID();
        placer = who;
        BeaconLedger.get(sl.getServer()).put(sl.dimension(), worldPosition, name, who);
        return true;
    }

    public String name() {
        return name;
    }

    @Nullable
    public UUID placer() {
        return placer;
    }

    /** Four joined pads show one hologram, in their middle: the north-west one draws it, past its own block. */
    @Override
    public net.minecraft.world.phys.AABB getRenderBoundingBox() {
        return new net.minecraft.world.phys.AABB(worldPosition).expandTowards(1, 0, 1);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel sl && placer != null && BeaconLedger.get(sl.getServer()).at(net.minecraft.core.GlobalPos.of(sl.dimension(), worldPosition)) == null) {
            BeaconLedger.get(sl.getServer()).put(sl.dimension(), worldPosition, name, placer);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putString("Name", name);
        if (placer != null) {
            tag.putUUID("Placer", placer);
        }
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        name = tag.getString("Name");
        placer = tag.hasUUID("Placer") ? tag.getUUID("Placer") : null;
    }
}
