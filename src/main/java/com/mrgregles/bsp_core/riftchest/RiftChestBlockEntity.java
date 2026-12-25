package com.mrgregles.bsp_core.riftchest;

import com.mrgregles.bsp_core.registry.ModBlockEntities;
import com.mrgregles.bsp_core.storage.NetworkStorage;
import com.mrgregles.bsp_core.team.Team;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * A placed Rift Chest: the team of whoever placed it (its lights and adapters follow that team), its lid, and its three team lights (Q77):
 * the left one while the chest can reach the team's store, the middle one amber while a teammate has the store open anywhere on the
 * network, the right one blinking while piped items, fluids or plasma wait in this server's queue. It holds no items: the store is the team's.
 *
 * <p>Ports (tasks EC-5 and EC-7): an Item Adapter face offers pipes an insert-only item handler, a Fluid Adapter face an insert-only
 * fluid handler with its six filters (Q23), and takes Wave Plasma from a Plasma Cable (Q17) as a {@link com.mrgregles.bsp_core.plasma.PlasmaReceiver}.
 * Nothing is ever offered out, on any face.
 */
public class RiftChestBlockEntity extends BlockEntity implements com.mrgregles.bsp_core.plasma.PlasmaReceiver {
    private static final int OPEN_EVENT = 1;
    public static final int LIGHT_REACH = 1, LIGHT_OPEN = 2, LIGHT_QUEUED = 4;

    @Nullable
    private UUID team;
    private int openers, openCount, lights;
    private float openness, lastOpenness;

    /** Who placed the block touching a port, and which block it was then (a block swapped since is not theirs). */
    private record Placer(BlockPos at, UUID player, net.minecraft.resources.ResourceLocation block) {}

    public static final int PORT_IDLE = 0, PORT_TAKING = 1, PORT_REFUSING = 2;
    private final RiftPorts.Kind[] ports = new RiftPorts.Kind[6];
    private final Placer[] placers = new Placer[6];
    /** Each port's status strip: nothing piped to it, taking, or refusing the block on it. Sent to clients. */
    private final int[] portStatus = new int[6];
    @SuppressWarnings("unchecked")
    private final net.minecraftforge.common.util.LazyOptional<net.minecraftforge.items.IItemHandler>[] itemCaps = new net.minecraftforge.common.util.LazyOptional[6];
    @SuppressWarnings("unchecked")
    private final net.minecraftforge.common.util.LazyOptional<net.minecraftforge.fluids.capability.IFluidHandler>[] fluidCaps = new net.minecraftforge.common.util.LazyOptional[6];
    /** Each Fluid Adapter's filters (Q23): up to {@link #FILTERS} fluids; none set takes any fluid. */
    public static final int FILTERS = 6;
    private final net.minecraft.world.level.material.Fluid[][] filters = new net.minecraft.world.level.material.Fluid[6][FILTERS];

    {
        java.util.Arrays.fill(ports, RiftPorts.Kind.NONE);
    }

    public RiftChestBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.RIFT_CHEST.get(), pos, state);
    }

    @Nullable
    public UUID team() {
        return team;
    }

    /** A chest placed with no team, or whose team is gone, takes the team of the next member to use it, so its ports and raid rules follow a team that is there. */
    void adoptIfOrphan(net.minecraft.server.level.ServerPlayer sp) {
        if (team == null || com.mrgregles.bsp_core.team.TeamLedger.get(sp.server).team(team) == null) {
            Team now = com.mrgregles.bsp_core.team.Teams.teamOf(sp.server, sp.getUUID());
            if (now != null) {
                setTeam(now);
            }
        }
    }

    void setTeam(@Nullable Team t) {
        team = t == null ? null : t.id;
        setChanged();
    }

    /** The three team lights, {@link #LIGHT_REACH} | {@link #LIGHT_OPEN} | {@link #LIGHT_QUEUED}: on clients as the server last sent them. */
    public int lights() {
        return lights;
    }

    // ------------------------------------------------------------------ the ports

    public RiftPorts.Kind port(net.minecraft.core.Direction face) {
        return ports[face.get3DDataValue()];
    }

    public int portStatus(net.minecraft.core.Direction face) {
        return portStatus[face.get3DDataValue()];
    }

    /** Fits an adapter on {@code face}; the block already touching it, if any, counts as {@code fitter}'s. */
    void fitPort(net.minecraft.core.Direction face, RiftPorts.Kind kind, UUID fitter) {
        int i = face.get3DDataValue();
        ports[i] = kind;
        placers[i] = null;
        java.util.Arrays.fill(filters[i], null);
        if (level != null) {
            BlockPos at = worldPosition.relative(face);
            if (!level.getBlockState(at).isAir()) {
                placers[i] = new Placer(at, fitter, blockId(at));
            }
        }
        changedPorts(face);
    }

    /** Takes the adapter off {@code face}: its item, or EMPTY when there was none. */
    ItemStack removePort(net.minecraft.core.Direction face) {
        int i = face.get3DDataValue();
        RiftPorts.Kind was = ports[i];
        ports[i] = RiftPorts.Kind.NONE;
        placers[i] = null;
        java.util.Arrays.fill(filters[i], null);
        changedPorts(face);
        return adapterItem(was);
    }

    private static ItemStack adapterItem(RiftPorts.Kind kind) {
        return switch (kind) {
            case ITEM -> new ItemStack(com.mrgregles.bsp_core.registry.ModItems.RIFT_ITEM_ADAPTER.get());
            case FLUID -> new ItemStack(com.mrgregles.bsp_core.registry.ModItems.RIFT_FLUID_ADAPTER.get());
            case NONE -> ItemStack.EMPTY;
        };
    }

    // ------------------------------------------------------------------ fluid filters (Q23)

    /** Filter {@code slot} of the Fluid Adapter on {@code face}, or null when unset. */
    @Nullable
    public net.minecraft.world.level.material.Fluid filter(net.minecraft.core.Direction face, int slot) {
        return filters[face.get3DDataValue()][slot];
    }

    /** Sets (or with null clears) a filter of the Fluid Adapter on {@code face}. Plasma is never a filter: it comes by cable only. */
    public void setFilter(net.minecraft.core.Direction face, int slot, @Nullable net.minecraft.world.level.material.Fluid fluid) {
        if (ports[face.get3DDataValue()] != RiftPorts.Kind.FLUID || slot < 0 || slot >= FILTERS) {
            return;
        }
        if (fluid != null && (fluid == net.minecraft.world.level.material.Fluids.EMPTY || fluid.isSame(com.mrgregles.bsp_core.plasma.ModFluids.WAVE_PLASMA.get()))) {
            fluid = null;
        }
        filters[face.get3DDataValue()][slot] = fluid == null ? null : sourceOf(fluid);
        setChanged();
    }

    /** Flowing water is water: filters compare still fluids. */
    private static net.minecraft.world.level.material.Fluid sourceOf(net.minecraft.world.level.material.Fluid f) {
        return f instanceof net.minecraft.world.level.material.FlowingFluid flowing ? flowing.getSource() : f;
    }

    /** Whether the Fluid Adapter on {@code face} lets {@code fluid} in: one of its filters, or any fluid when none is set. */
    public boolean filterAllows(net.minecraft.core.Direction face, net.minecraftforge.fluids.FluidStack fluid) {
        boolean any = false;
        for (net.minecraft.world.level.material.Fluid f : filters[face.get3DDataValue()]) {
            if (f != null) {
                any = true;
                if (f.isSame(fluid.getFluid())) {
                    return true;
                }
            }
        }
        return !any;
    }

    void neighbourPlaced(net.minecraft.core.Direction face, BlockPos at, UUID player) {
        placers[face.get3DDataValue()] = new Placer(at.immutable(), player, blockId(at));
        setChanged();
    }

    private net.minecraft.resources.ResourceLocation blockId(BlockPos at) {
        return net.minecraftforge.registries.ForgeRegistries.BLOCKS.getKey(level.getBlockState(at).getBlock());
    }

    /** The player a port takes items for: who placed the block on it, while that block is still there and they are on the chest's team; else null. */
    @Nullable
    UUID acceptingFor(net.minecraft.core.Direction face) {
        Placer pl = placers[face.get3DDataValue()];
        if (pl == null || team == null || !(level instanceof ServerLevel sl) || !level.isLoaded(pl.at) || !pl.block.equals(blockId(pl.at))) {
            return null;
        }
        Team t = com.mrgregles.bsp_core.team.Teams.teamOf(sl.getServer(), pl.player);
        return t != null && t.id.equals(team) ? pl.player : null;
    }

    private void changedPorts(net.minecraft.core.Direction face) {
        int i = face.get3DDataValue();
        dropCaps(i);
        setChanged();
        if (level != null) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
            level.updateNeighborsAt(worldPosition, getBlockState().getBlock()); // pipes look again at what they can connect to
            BlockPos at = worldPosition.relative(face);
            if (level.getBlockState(at).getBlock() instanceof com.mrgregles.bsp_core.projector.TotemCableBlock) {
                level.setBlock(at, com.mrgregles.bsp_core.projector.TotemCableBlock.refresh(level, at), 3); // a cable joins a Fluid Adapter, and lets go of a bare face
            }
            com.mrgregles.bsp_core.plasma.RunChanges.bump(level, worldPosition); // plasma runs look again for this chest
        }
    }

    private void dropCaps(int i) {
        if (itemCaps[i] != null) {
            itemCaps[i].invalidate();
            itemCaps[i] = null;
        }
        if (fluidCaps[i] != null) {
            fluidCaps[i].invalidate();
            fluidCaps[i] = null;
        }
    }

    @Override
    public <T> net.minecraftforge.common.util.LazyOptional<T> getCapability(net.minecraftforge.common.capabilities.Capability<T> cap, @Nullable net.minecraft.core.Direction side) {
        if (side != null && cap == net.minecraftforge.common.capabilities.ForgeCapabilities.ITEM_HANDLER && ports[side.get3DDataValue()] == RiftPorts.Kind.ITEM) {
            int i = side.get3DDataValue();
            if (itemCaps[i] == null) {
                RiftPorts.ItemPort port = new RiftPorts.ItemPort(this, side);
                itemCaps[i] = net.minecraftforge.common.util.LazyOptional.of(() -> port);
            }
            return itemCaps[i].cast();
        }
        if (side != null && cap == net.minecraftforge.common.capabilities.ForgeCapabilities.FLUID_HANDLER && ports[side.get3DDataValue()] == RiftPorts.Kind.FLUID) {
            int i = side.get3DDataValue();
            if (fluidCaps[i] == null) {
                RiftPorts.FluidPort port = new RiftPorts.FluidPort(this, side);
                fluidCaps[i] = net.minecraftforge.common.util.LazyOptional.of(() -> port);
            }
            return fluidCaps[i].cast();
        }
        return super.getCapability(cap, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        for (int i = 0; i < 6; i++) {
            dropCaps(i);
        }
    }

    // ------------------------------------------------------------------ plasma from a cable (Q17)

    /**
     * A Plasma Cable feeds the chest only through a Fluid Adapter whose cable a teammate placed: an interface, a repeater, a valve or a
     * tank pressed straight against the port feeds nothing.
     */
    @Override
    public boolean accepts(BlockPos from, BlockState state, net.minecraft.core.Direction d) {
        net.minecraft.core.Direction face = d.getOpposite();
        return ports[face.get3DDataValue()] == RiftPorts.Kind.FLUID && worldPosition.relative(face).equals(from) && level != null
                && level.getBlockState(from).getBlock() instanceof com.mrgregles.bsp_core.projector.TotemCableBlock && acceptingFor(face) != null;
    }

    /** Whether any Fluid Adapter takes for the team now (a run walked earlier may reach a port whose placer has left since). */
    private boolean plasmaPort() {
        for (net.minecraft.core.Direction d : net.minecraft.core.Direction.values()) {
            if (ports[d.get3DDataValue()] == RiftPorts.Kind.FLUID && acceptingFor(d) != null) {
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean storesPlasma() {
        return true;
    }

    @Override
    public int wanted() {
        if (!(level instanceof ServerLevel sl) || team == null || !plasmaPort()) {
            return 0;
        }
        return RiftStores.plasmaRoom(sl.getServer(), team);
    }

    @Override
    public void feed(BlockPos master, int[] offeredByOrdinal, int repeaters, int pressurePerTick, int movedMB, com.mrgregles.bsp_core.plasma.PlasmaAccess access,
                     @Nullable com.mrgregles.bsp_core.plasma.Anchor anchor) {
        feed(master, offeredByOrdinal, repeaters, pressurePerTick, movedMB, access, anchor, null);
    }

    /** The plasma that came this second, with its powers and its Mob Chamber share: into the team's store, or its queue here. */
    @Override
    public void feed(BlockPos master, int[] offeredByOrdinal, int repeaters, int pressurePerTick, int movedMB, com.mrgregles.bsp_core.plasma.PlasmaAccess access,
                     @Nullable com.mrgregles.bsp_core.plasma.Anchor anchor, @Nullable long[][] mob) {
        if (level instanceof ServerLevel sl && team != null && movedMB > 0) {
            RiftStores.offerPlasma(sl.getServer(), team, movedMB, offeredByOrdinal, mob);
        }
    }

    // ------------------------------------------------------------------ the lid

    public void startOpen(Player player) {
        if (player.isSpectator() || level == null) {
            return;
        }
        if (++openers == 1) {
            level.playSound(null, worldPosition, SoundEvents.ENDER_CHEST_OPEN, SoundSource.BLOCKS, 0.5F, level.random.nextFloat() * 0.1F + 0.85F);
        }
        signal();
    }

    public void stopOpen(Player player) {
        if (player.isSpectator() || level == null || openers <= 0) {
            return;
        }
        if (--openers == 0) {
            level.playSound(null, worldPosition, SoundEvents.ENDER_CHEST_CLOSE, SoundSource.BLOCKS, 0.5F, level.random.nextFloat() * 0.1F + 0.85F);
        }
        signal();
    }

    private void signal() {
        if (level != null) {
            level.blockEvent(worldPosition, getBlockState().getBlock(), OPEN_EVENT, openers);
        }
    }

    @Override
    public boolean triggerEvent(int id, int param) {
        if (id == OPEN_EVENT) {
            openCount = param;
            return true;
        }
        return super.triggerEvent(id, param);
    }

    public int openCount() {
        return openCount;
    }

    public float openness(float partial) {
        return Mth.lerp(partial, lastOpenness, openness);
    }

    /** Server: once a second the team lights; every 5 ticks while open, the players whose screen shows this chest counted again. */
    void serverTick() {
        if (!(level instanceof ServerLevel sl)) {
            return;
        }
        long t = sl.getGameTime();
        if (openers > 0 && t % 5 == 0) {
            int n = 0;
            for (Player p : sl.getEntitiesOfClass(Player.class, new AABB(worldPosition).inflate(8))) {
                if (p.containerMenu instanceof RiftChestMenu m && m.shows(worldPosition)) {
                    n++;
                }
            }
            if (n != openers) {
                openers = n;
                signal();
            }
        }
        if (t % 20 == 0) {
            int now = 0;
            if (team != null) {
                now |= NetworkStorage.down() ? 0 : LIGHT_REACH;
                now |= RiftStores.openAnywhere(team) ? LIGHT_OPEN : 0;
                now |= RiftInbox.get(sl.getServer()).waiting(team) ? LIGHT_QUEUED : 0;
            }
            boolean statusChanged = false;
            for (net.minecraft.core.Direction d : net.minecraft.core.Direction.values()) {
                int i = d.get3DDataValue(), s = ports[i] == RiftPorts.Kind.NONE || sl.getBlockState(worldPosition.relative(d)).isAir() ? PORT_IDLE
                        : acceptingFor(d) != null ? PORT_TAKING : PORT_REFUSING;
                statusChanged |= s != portStatus[i];
                portStatus[i] = s;
            }
            if (now != lights || statusChanged) {
                lights = now;
                sl.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
            }
        }
    }

    void clientTick() {
        lastOpenness = openness;
        float target = openCount > 0 ? 1 : 0;
        openness = openness < target ? Math.min(target, openness + 0.1F) : Math.max(target, openness - 0.1F);
    }

    /** The block is going: a raid can spill some of its team's store (Q66, {@link RiftSpill}). */
    void removed() {
        if (level instanceof ServerLevel sl) {
            for (RiftPorts.Kind k : ports) {
                ItemStack back = adapterItem(k);
                if (!back.isEmpty()) {
                    net.minecraft.world.Containers.dropItemStack(sl, worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5, back);
                }
            }
            if (team != null) {
                RiftSpill.chestBroken(sl, worldPosition, team);
            }
        }
    }

    @Override
    public AABB getRenderBoundingBox() {
        return new AABB(worldPosition).inflate(0.6).expandTowards(0, 0.9, 0); // ports on every face but the top; the open dome swings back
    }

    // ------------------------------------------------------------------ saving and the client copy

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        if (team != null) {
            tag.putUUID("Team", team);
        }
        tag.putByteArray("Ports", portBytes());
        net.minecraft.nbt.ListTag list = new net.minecraft.nbt.ListTag();
        for (int i = 0; i < 6; i++) {
            Placer pl = placers[i];
            if (pl != null) {
                CompoundTag e = new CompoundTag();
                e.putByte("Face", (byte) i);
                e.putLong("At", pl.at.asLong());
                e.putUUID("By", pl.player);
                e.putString("Block", pl.block.toString());
                list.add(e);
            }
        }
        tag.put("Placers", list);
        net.minecraft.nbt.ListTag fl = new net.minecraft.nbt.ListTag();
        for (int i = 0; i < 6; i++) {
            for (int k = 0; k < FILTERS; k++) {
                if (filters[i][k] != null) {
                    CompoundTag e = new CompoundTag();
                    e.putByte("Face", (byte) i);
                    e.putByte("Slot", (byte) k);
                    e.putString("Fluid", String.valueOf(net.minecraftforge.registries.ForgeRegistries.FLUIDS.getKey(filters[i][k])));
                    fl.add(e);
                }
            }
        }
        tag.put("Filters", fl);
    }

    private byte[] portBytes() {
        byte[] b = new byte[6];
        for (int i = 0; i < 6; i++) {
            b[i] = (byte) ports[i].ordinal();
        }
        return b;
    }

    private void readPorts(byte[] b) {
        RiftPorts.Kind[] kinds = RiftPorts.Kind.values();
        for (int i = 0; i < 6; i++) {
            ports[i] = i < b.length ? kinds[Math.min(kinds.length - 1, b[i] & 0xFF)] : RiftPorts.Kind.NONE;
        }
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        team = tag.hasUUID("Team") ? tag.getUUID("Team") : null;
        lights = tag.getInt("Lights");
        readPorts(tag.getByteArray("Ports"));
        int[] st = tag.getIntArray("PortStatus");
        for (int i = 0; i < 6; i++) {
            portStatus[i] = i < st.length ? st[i] : PORT_IDLE;
        }
        java.util.Arrays.fill(placers, null);
        for (net.minecraft.nbt.Tag t : tag.getList("Placers", net.minecraft.nbt.Tag.TAG_COMPOUND)) {
            CompoundTag e = (CompoundTag) t;
            int i = e.getByte("Face");
            net.minecraft.resources.ResourceLocation block = net.minecraft.resources.ResourceLocation.tryParse(e.getString("Block"));
            if (i >= 0 && i < 6 && e.hasUUID("By") && block != null) {
                placers[i] = new Placer(BlockPos.of(e.getLong("At")), e.getUUID("By"), block);
            }
        }
        for (net.minecraft.world.level.material.Fluid[] row : filters) {
            java.util.Arrays.fill(row, null);
        }
        for (net.minecraft.nbt.Tag t : tag.getList("Filters", net.minecraft.nbt.Tag.TAG_COMPOUND)) {
            CompoundTag e = (CompoundTag) t;
            int i = e.getByte("Face"), k = e.getByte("Slot");
            net.minecraft.resources.ResourceLocation id = net.minecraft.resources.ResourceLocation.tryParse(e.getString("Fluid"));
            net.minecraft.world.level.material.Fluid f = id == null ? null : net.minecraftforge.registries.ForgeRegistries.FLUIDS.getValue(id);
            if (i >= 0 && i < 6 && k >= 0 && k < FILTERS && f != null && f != net.minecraft.world.level.material.Fluids.EMPTY) {
                filters[i][k] = f;
            }
        }
    }

    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("Lights", lights);
        tag.putByteArray("Ports", portBytes());
        tag.putIntArray("PortStatus", portStatus);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
