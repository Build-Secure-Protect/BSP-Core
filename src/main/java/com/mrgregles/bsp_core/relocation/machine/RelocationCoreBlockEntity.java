package com.mrgregles.bsp_core.relocation.machine;

import com.mrgregles.bsp_core.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The Relocation Core's lower half. It asks for a fresh walk over its machine whenever it loads, and keeps the region (RL-7): shape,
 * sizes and offset in the core's own frame, counted by {@link com.mrgregles.bsp_core.relocation.region.RegionCounts}.
 */
public class RelocationCoreBlockEntity extends BlockEntity {
    private com.mrgregles.bsp_core.relocation.region.Region region = com.mrgregles.bsp_core.relocation.region.Region.defaults();
    @javax.annotation.Nullable
    private java.util.UUID owner;
    /** Trigger settings (Q56, Q73): LEVEL rather than PULSE, the level, ALL rather than ANY, cancel when the signal goes. */
    public boolean levelMode, allTriggers, cancelOnLoss;
    public int triggerLevel = 8;
    /** The beacon a trigger jumps to (chosen on the core's screen, RL-11). */
    @javax.annotation.Nullable
    public net.minecraft.core.GlobalPos target;
    /** Game time before which the core may not jump again (Q50). */
    public long cooldownUntil;
    /** Landing Beacons the core has taken back from its landings, to be handed out (RL-11). */
    public int beaconsHeld;
    /** What a charge in progress has paid: a restart ends the charge and gives all of it back (RL-9). */
    public long paidFE, paidMB;
    /** What the public screen shows (RL-12): the run's state, the game time the charge ends, its length in ticks. */
    public String screenState = "IDLE";
    public long screenEnd;
    public int screenTotal;

    public RelocationCoreBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.RELOCATION_CORE.get(), pos, state);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && !level.isClientSide) {
            CoreStructures.dirty(level, worldPosition);
            com.mrgregles.bsp_core.relocation.region.RegionCounts.start(level, worldPosition, facing(), region);
        }
    }

    /** The mods whose part of the last jump failed (names, with commas between), that jump's backup, and where it landed. */
    private String moveErrors = "", moveBackup = "";
    private long movedTo;

    /** A jump ended here: what its handlers could not do ({@link com.mrgregles.bsp_core.relocation.BlockMover#handlerErrors}; none clears it). */
    public void setMoveErrors(java.util.List<String> errors, String backup) {
        java.util.List<String> names = errors.stream().map(e -> e.split(": | \\(", 2)[0]).distinct().toList();
        moveErrors = names.size() <= 3 ? String.join(", ", names) : String.join(", ", names.subList(0, 3)) + " +" + (names.size() - 3);
        moveBackup = names.isEmpty() ? "" : backup;
        movedTo = worldPosition.asLong();
        setChanged();
    }

    /** For the screen: empty when the last jump had none, and on a core that has left that landing (put back home). */
    public String moveErrors() {
        return movedTo == worldPosition.asLong() ? moveErrors : "";
    }

    public String moveBackup() {
        return moveBackup;
    }

    /** Who placed the core: the beacons it lists are theirs and their team's (RL-8). */
    @javax.annotation.Nullable
    public java.util.UUID owner() {
        return owner;
    }

    public void setOwner(@javax.annotation.Nullable java.util.UUID owner) {
        boolean other = !java.util.Objects.equals(this.owner, owner);
        this.owner = owner;
        setChanged();
        if (other && level != null && !level.isClientSide) {
            CoreStructures.dirty(level, worldPosition); // which parts join depends on it (RL-A9h)
        }
    }

    public com.mrgregles.bsp_core.relocation.region.Region region() {
        return region;
    }

    /** The way the core faces (its front); the region turns with it. */
    public net.minecraft.core.Direction facing() {
        return getBlockState().hasProperty(RelocationCoreBlock.FACING) ? getBlockState().getValue(RelocationCoreBlock.FACING) : net.minecraft.core.Direction.NORTH;
    }

    /** Sets the region (sizes 1 to the side cap, offsets within the side cap) and starts a fresh count. */
    public void setRegion(com.mrgregles.bsp_core.relocation.region.Region r) {
        int max = com.mrgregles.bsp_core.BSPConfig.getOr(com.mrgregles.bsp_core.BSPConfig.RELOCATION_MAX_SIDE, 256);
        java.util.function.IntUnaryOperator size = v -> Math.max(1, Math.min(max, v)), off = v -> Math.max(-max, Math.min(max, v));
        region = new com.mrgregles.bsp_core.relocation.region.Region(r.shape(), size.applyAsInt(r.a()), size.applyAsInt(r.b()), size.applyAsInt(r.c()),
                off.applyAsInt(r.right()), off.applyAsInt(r.up()), off.applyAsInt(r.back()));
        setChanged();
        if (level != null && !level.isClientSide) {
            com.mrgregles.bsp_core.relocation.region.RegionCounts.start(level, worldPosition, facing(), region);
        }
    }

    /** The run changed: clients redraw the public screen (RL-12). */
    public void showRun(String state, long end, int total) {
        screenState = state;
        screenEnd = end;
        screenTotal = total;
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
        }
    }

    /**
     * The public screen's size (Q72): the core's own front (1 wide, 2 high) and the joined Display Panels standing in the plane of its
     * front face next to it, as {left, bottom, right, top} in blocks from the core (left and right along the core's right side as seen
     * from its front), capped at 5 by 3.
     */
    public int[] screenRect() {
        int[] r = {0, 0, 0, 1};
        if (!(level instanceof net.minecraft.server.level.ServerLevel sl)) {
            return r;
        }
        CoreStructure s = CoreStructures.last(sl, worldPosition);
        if (s == null) {
            return r;
        }
        net.minecraft.core.Direction f = facing(), right = f.getCounterClockWise();
        for (net.minecraft.core.BlockPos p : s.parts(sl, PartKind.DISPLAY)) {
            net.minecraft.core.BlockPos d = p.subtract(worldPosition);
            int along = d.getX() * f.getStepX() + d.getZ() * f.getStepZ();
            if (along != 0) {
                continue; // not in the front face's plane
            }
            int across = d.getX() * right.getStepX() + d.getZ() * right.getStepZ();
            int nl = Math.min(r[0], across), nr = Math.max(r[2], across), nb = Math.min(r[1], d.getY()), nt = Math.max(r[3], d.getY());
            if (nr - nl < 5 && nt - nb < 3) {
                r[0] = nl;
                r[2] = nr;
                r[1] = nb;
                r[3] = nt;
            }
        }
        return r;
    }

    @Override
    public net.minecraft.nbt.CompoundTag getUpdateTag() {
        net.minecraft.nbt.CompoundTag t = new net.minecraft.nbt.CompoundTag();
        t.putString("ScreenState", screenState);
        t.putLong("ScreenEnd", screenEnd);
        t.putInt("ScreenTotal", screenTotal);
        t.putIntArray("ScreenRect", screenRect());
        return t;
    }

    @Override
    public void handleUpdateTag(net.minecraft.nbt.CompoundTag t) {
        screenState = t.getString("ScreenState");
        screenEnd = t.getLong("ScreenEnd");
        screenTotal = t.getInt("ScreenTotal");
        int[] r = t.getIntArray("ScreenRect"), before = clientRect;
        clientRect = r.length == 4 ? r : new int[]{0, 0, 0, 1};
        if (level != null && level.isClientSide && !java.util.Arrays.equals(before, clientRect)) {
            // a wider screen may now reach into the next chunk section
            net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(net.minecraftforge.api.distmarker.Dist.CLIENT,
                    () -> () -> com.mrgregles.bsp_core.client.RenderLists.recheck(worldPosition));
        }
    }

    @Override
    public void onDataPacket(net.minecraft.network.Connection net, net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket pkt) {
        if (pkt.getTag() != null) {
            handleUpdateTag(pkt.getTag());
        }
    }

    @javax.annotation.Nullable
    @Override
    public net.minecraft.network.protocol.Packet<net.minecraft.network.protocol.game.ClientGamePacketListener> getUpdatePacket() {
        return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this);
    }

    /** On a client: the screen's size as the server last sent it. */
    public int[] clientRect = {0, 0, 0, 1};

    /** The core's two blocks and its screen, which stands a little in front of it and of the panels joined beside it. */
    @Override
    public net.minecraft.world.phys.AABB getRenderBoundingBox() {
        int[] r = clientRect;
        return com.mrgregles.bsp_core.machine.RenderBoxes.turned(worldPosition, facing(), Math.min(0, -r[2]), Math.min(0, r[1]), -0.1, Math.max(1, 1 - r[0]), Math.max(2, r[3] + 1), 1);
    }

    @Override
    protected void saveAdditional(net.minecraft.nbt.CompoundTag tag) {
        super.saveAdditional(tag);
        tag.put("Region", region.save());
        if (owner != null) {
            tag.putUUID("Owner", owner);
        }
        tag.putBoolean("LevelMode", levelMode);
        tag.putBoolean("AllTriggers", allTriggers);
        tag.putBoolean("CancelOnLoss", cancelOnLoss);
        tag.putInt("TriggerLevel", triggerLevel);
        if (target != null) {
            tag.putString("TargetWorld", target.dimension().location().toString());
            tag.putLong("TargetPos", target.pos().asLong());
        }
        tag.putLong("CooldownUntil", cooldownUntil);
        tag.putInt("BeaconsHeld", beaconsHeld);
        if (!moveErrors.isEmpty()) {
            tag.putString("MoveErrors", moveErrors);
            tag.putString("MoveBackup", moveBackup);
            tag.putLong("MovedTo", movedTo);
        }
        tag.putLong("PaidFE", paidFE);
        tag.putLong("PaidMB", paidMB);
    }

    @Override
    public void load(net.minecraft.nbt.CompoundTag tag) {
        super.load(tag);
        region = com.mrgregles.bsp_core.relocation.region.Region.load(tag.getCompound("Region"));
        owner = tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
        levelMode = tag.getBoolean("LevelMode");
        allTriggers = tag.getBoolean("AllTriggers");
        cancelOnLoss = tag.getBoolean("CancelOnLoss");
        triggerLevel = tag.contains("TriggerLevel") ? tag.getInt("TriggerLevel") : 8;
        net.minecraft.resources.ResourceLocation tw = net.minecraft.resources.ResourceLocation.tryParse(tag.getString("TargetWorld"));
        target = tw == null || !tag.contains("TargetPos") ? null : net.minecraft.core.GlobalPos.of(
                net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION, tw), net.minecraft.core.BlockPos.of(tag.getLong("TargetPos")));
        cooldownUntil = tag.getLong("CooldownUntil");
        beaconsHeld = tag.getInt("BeaconsHeld");
        moveErrors = tag.getString("MoveErrors");
        moveBackup = tag.getString("MoveBackup");
        movedTo = tag.getLong("MovedTo");
        paidFE = tag.getLong("PaidFE");
        paidMB = tag.getLong("PaidMB");
    }

    /** Also when a move lifts the core: the walk at the old place is dropped, and the core walks again where it lands. */
    @Override
    public void setRemoved() {
        super.setRemoved();
        if (level != null && !level.isClientSide) {
            CoreStructures.forget(level, worldPosition);
            com.mrgregles.bsp_core.relocation.region.RegionCounts.forget(level, worldPosition);
        }
    }

    @Override
    public void onChunkUnloaded() {
        super.onChunkUnloaded();
        if (level != null && !level.isClientSide) {
            CoreStructures.forget(level, worldPosition);
            com.mrgregles.bsp_core.relocation.region.RegionCounts.forget(level, worldPosition);
        }
    }
}
