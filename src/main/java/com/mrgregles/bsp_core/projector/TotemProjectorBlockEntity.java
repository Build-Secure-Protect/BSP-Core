package com.mrgregles.bsp_core.projector;

import com.mrgregles.bsp_core.BSPConfig;
import com.mrgregles.bsp_core.admin.Admins;
import com.mrgregles.bsp_core.chunk.ChunkLoading;
import com.mrgregles.bsp_core.registry.ModBlockEntities;
import com.mrgregles.bsp_core.storage.NetworkStorage;
import com.mrgregles.bsp_core.totem.TotemAuras;
import com.mrgregles.bsp_core.totem.TotemUpgrades.Buff;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import javax.annotation.Nullable;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * A Projector at the end of a cable run from a Plasma Interface. The interface feeds it once a second
 * with the powers it offers and the plasma that arrives; the projector's owner chooses which powers
 * to receive here. It projects while at least {@code plasma.projectorNeed} mB/t arrives.
 *
 * <p>With repeaters in the run the choice narrows: one power arrives at full level, two or more each
 * arrive one level lower per repeater. A Channel Expander fitted in the projector adds a channel.
 */
public class TotemProjectorBlockEntity extends BlockEntity {
    /** The powers a projector can receive, in screen order. Indexes into {@link #chosen}. */
    public static final Buff[] SENDABLE = {Buff.FORTIFY, Buff.HEALING, Buff.ALARM, Buff.WARD, Buff.SANCTUARY, Buff.ANCHOR};
    private static final int FEED_TICKS = 50;
    private static final int ANCHOR_INDEX = Arrays.asList(SENDABLE).indexOf(Buff.ANCHOR);

    private final int[] levels = new int[Buff.values().length];
    private final int[] offered = new int[SENDABLE.length];
    /** The Mob Chamber's powers the plasma brings, by Buff ordinal: they take no channel and all arrive, at full level. */
    private final int[] mobOffered = new int[Buff.values().length];
    /** Bit {@code i} set: {@link #SENDABLE}[i] is chosen. */
    private int chosen;
    private boolean expander;
    private int repeaters, delivered, tank;
    @Nullable
    private BlockPos source;
    @Nullable
    private com.mrgregles.bsp_core.plasma.Anchor anchorTotem;
    /**
     * Who chose Anchor here, when one of the projector's editors did; chunks are held only while they are one of the Anchor totem's
     * editors too. Null when an admin chose it, or it was chosen before this was kept: the Anchor's owner is adopted the first time
     * the projector may hold chunks.
     */
    @Nullable
    private UUID anchorBy;
    /** Loaded from a save made before {@link #anchorBy} was kept: the totem it then held under, the only one whose owner is adopted. */
    @Nullable
    private net.minecraft.core.GlobalPos adoptAt;
    private com.mrgregles.bsp_core.plasma.PlasmaAccess access = new com.mrgregles.bsp_core.plasma.PlasmaAccess();
    private long fedAt = -1000;
    private boolean active, signal, powered;
    private final Set<UUID> alarmed = new HashSet<>();

    public TotemProjectorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.TOTEM_PROJECTOR.get(), pos, state);
    }

    // ------------------------------------------------------------------ what the interface tells it

    /** Fed from the Projector Base below once a second: {@code deliveredPerTick} is what the base could give this second. */
    public void feed(BlockPos master, int[] offeredByOrdinal, int repeaters, int deliveredPerTick, com.mrgregles.bsp_core.plasma.PlasmaAccess access, @Nullable com.mrgregles.bsp_core.plasma.Anchor anchorTotem) {
        int[] was = offered.clone(), wasMob = mobOffered.clone();
        for (int i = 0; i < SENDABLE.length; i++) {
            offered[i] = offeredByOrdinal[SENDABLE[i].ordinal()];
        }
        for (Buff b : Buff.values()) {
            mobOffered[b.ordinal()] = !b.onTotem() && b.ordinal() < offeredByOrdinal.length ? offeredByOrdinal[b.ordinal()] : 0;
        }
        boolean changed = !master.equals(source) || !Arrays.equals(was, offered) || !Arrays.equals(wasMob, mobOffered) || this.repeaters != repeaters || this.delivered != deliveredPerTick || access != null && !access.isEmpty() && !this.access.editors.equals(access.editors);
        source = master.immutable();
        this.repeaters = repeaters;
        this.delivered = deliveredPerTick;
        if (access != null && (!access.isEmpty() || this.access.isEmpty())) {
            this.access = access; // a feed that knows nobody (plain plasma) never wipes the team the projector knows
        }
        this.anchorTotem = anchorTotem;
        fedAt = level == null ? 0 : level.getGameTime();
        recompute();
        if (changed) {
            sync();
        }
    }

    /** Called by the base with its feed: whether it had a full second's worth of plasma for the projector. */
    public void power(boolean enough) {
        powered = enough;
    }

    /** Drops choices the interface no longer offers or beyond the channels, then works out what arrives. */
    private void recompute() {
        int kept = 0;
        for (int i = 0; i < SENDABLE.length; i++) {
            if ((chosen & (1 << i)) != 0 && (offered[i] <= 0 || kept >= channels())) {
                chosen &= ~(1 << i);
            } else if ((chosen & (1 << i)) != 0) {
                kept++;
            }
        }
        Arrays.fill(levels, 0);
        for (int i = 0; i < SENDABLE.length; i++) {
            if ((chosen & (1 << i)) != 0) {
                levels[SENDABLE[i].ordinal()] = arriving(i);
            }
        }
        for (int i = 0; i < mobOffered.length; i++) {
            if (mobOffered[i] > 0) {
                levels[i] = mobOffered[i];
            }
        }
        if ((chosen & (1 << ANCHOR_INDEX)) == 0) {
            anchorBy = null;
        }
    }

    /** The level of {@link #SENDABLE}[i] that would arrive if it is chosen: full alone, lower by one per repeater with company. */
    public int arriving(int i) {
        int lvl = offered[i];
        if (lvl <= 0) {
            return 0;
        }
        return repeaters == 0 || Integer.bitCount(chosen) <= 1 ? lvl : Math.max(0, lvl - repeaters);
    }

    public int capacity() {
        return BSPConfig.getOr(BSPConfig.PROJECTOR_TANK, 2000);
    }

    public int need() {
        return BSPConfig.getOr(BSPConfig.PROJECTOR_NEED, 100);
    }

    public int channels() {
        return BSPConfig.getOr(BSPConfig.PROJECTOR_CHANNELS, 2) + (expander ? 1 : 0);
    }

    /** Switches power {@code index} of {@link #SENDABLE} on or off, within the number of channels. */
    public void toggle(int index) {
        toggle(index, null);
    }

    /** {@link #toggle(int, UUID, boolean)} by a player who is not an admin. */
    public void toggle(int index, @Nullable UUID by) {
        toggle(index, by, false);
    }

    /**
     * {@link #toggle(int)} by player {@code by} (null for none): who switches Anchor on is kept ({@link #anchorBy}). An admin who is
     * not one of the projector's editors, or no player, switches it on for the owner of the Anchor arriving now.
     */
    public void toggle(int index, @Nullable UUID by, boolean admin) {
        if (index < 0 || index >= SENDABLE.length) {
            return;
        }
        int bit = 1 << index;
        if ((chosen & bit) != 0) {
            chosen &= ~bit;
        } else if (Integer.bitCount(chosen) < channels() && offered[index] > 0) {
            chosen |= bit;
            if (index == ANCHOR_INDEX) {
                anchorBy = by != null && (!admin || access.editors.contains(by)) ? by : anchorTotem == null ? null : anchorTotem.owner();
                adoptAt = null;
            }
        }
        recompute();
        sync();
    }

    public boolean hasExpander() {
        return expander;
    }

    /** Fits or removes the Channel Expander. Returns false if nothing changed. */
    public boolean setExpander(boolean fitted) {
        if (expander == fitted) {
            return false;
        }
        expander = fitted;
        recompute();
        sync();
        return true;
    }

    // ------------------------------------------------------------------ state

    public boolean isActive() {
        return active;
    }

    public boolean hasSignal() {
        return signal;
    }

    /** Level of {@code buff} being projected right now; 0 when idle. */
    public int level(Buff buff) {
        return active ? levels[buff.ordinal()] : 0;
    }

    /** Level of {@code buff} that will be projected once powered, whether or not plasma is short. */
    public int chosenLevel(Buff buff) {
        return signal ? levels[buff.ordinal()] : 0;
    }

    public int offered(int i) {
        return signal ? offered[i] : 0;
    }

    /** Whether Anchor is chosen and arriving but came without the totem it belongs to, so no chunks can be held from here. */
    public boolean anchorWithoutTotem() {
        return chosenLevel(Buff.ANCHOR) > 0 && anchorTotem == null;
    }

    /** The projector's editors and who chose Anchor here: everyone the Anchor's totem must count among its editors. */
    private Set<UUID> holders() {
        Set<UUID> ids = new HashSet<>(access.editors);
        if (anchorBy != null) {
            ids.add(anchorBy);
        }
        return ids;
    }

    /** Why a projector with Anchor chosen and its totem known does or does not hold chunks. */
    public enum AnchorWhy { HOLDS, STALE, OUTSIDERS, RECHOOSE }

    /**
     * Whether chunks may be held under the arriving Anchor, and if not why; null when Anchor is not chosen or came without its totem.
     * OUTSIDERS: someone who may change the projector is not one of the totem's editors (feeding it differently can fix it).
     * RECHOOSE: only who chose Anchor here is not (or it was chosen before the chooser was kept, under another totem): it must be
     * chosen again.
     */
    @Nullable
    public AnchorWhy anchorWhy() {
        if (anchorTotem == null || level == null || chosenLevel(Buff.ANCHOR) <= 0) {
            return null;
        }
        if (access.editors.isEmpty()) {
            return AnchorWhy.OUTSIDERS; // a projector anyone may change holds no one's chunks
        }
        var server = level.getServer();
        var hold = anchorTotem.hold(server, holders());
        if (hold == com.mrgregles.bsp_core.plasma.Anchor.Hold.STALE) {
            return AnchorWhy.STALE;
        }
        if (hold == com.mrgregles.bsp_core.plasma.Anchor.Hold.OUTSIDERS) {
            return anchorBy != null && anchorTotem.holdsFor(server, access.editors) ? AnchorWhy.RECHOOSE : AnchorWhy.OUTSIDERS;
        }
        return anchorBy == null && adoptAt != null && !adoptAt.equals(anchorTotem.totem()) ? AnchorWhy.RECHOOSE : AnchorWhy.HOLDS;
    }

    /** Whether Anchor came with its totem, but that totem changed hands since, or the plasma is from before owners travelled with it. */
    public boolean anchorStale() {
        return anchorWhy() == AnchorWhy.STALE;
    }

    /** Whether Anchor came with its totem, but someone who may change this projector is not one of that totem's editors. */
    public boolean anchorOutsiders() {
        return anchorWhy() == AnchorWhy.OUTSIDERS;
    }

    /** Whether Anchor must be chosen again here by one of its totem's editors before chunks are held. */
    public boolean anchorRechoose() {
        return anchorWhy() == AnchorWhy.RECHOOSE;
    }

    /**
     * The totem to hold chunks under: the Anchor's, while the totem is still the owner's it came from and everyone who may change this
     * projector, and whoever chose Anchor here, may upgrade that totem; otherwise null.
     */
    @Nullable
    private net.minecraft.core.GlobalPos chunkTotem(ServerLevel sl) {
        if (anchorWhy() != AnchorWhy.HOLDS) {
            return null;
        }
        if (anchorBy == null) { // chosen before the chooser was kept: the owner's, since the totem it held under then still feeds it
            anchorBy = anchorTotem.owner();
            adoptAt = null;
            setChanged();
        }
        return anchorTotem.totem();
    }

    public int chosen() {
        return chosen;
    }

    public int repeaters() {
        return repeaters;
    }

    public int delivered() {
        return signal ? delivered : 0;
    }

    public int tank() {
        return tank;
    }

    @Nullable
    public BlockPos source() {
        return signal ? source : null;
    }

    public boolean isOwner(UUID player) {
        return access.editors.contains(player);
    }

    /** The team for the Mob Chamber's team powers: owners and Upgrades friends, and everyone the Ward leaves alone (team, Ward access, allies with the perk). */
    public boolean isTeam(UUID player) {
        return access.editors.contains(player) || access.wardSafe.contains(player);
    }

    /** Whether a Ward given out here weakens the player: not an owner, nor anyone the Ward leaves alone. */
    public boolean isWardIntruder(UUID player) {
        return !isTeam(player);
    }

    /** Whether the player may change what this projector receives and its chunks: an owner (or an Upgrades friend) of a totem on its interface, or an admin. */
    public boolean mayEdit(Player player) {
        return access.editors.isEmpty() || access.editors.contains(player.getUUID()) || Admins.isAdmin(player);
    }

    private void sync() {
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    public void serverTick(ServerLevel sl) {
        if (sl.getGameTime() % 20 != 0) {
            return;
        }
        // the base below holds the plasma and feeds this projector from its own tick; here we only mirror its tank for the screen
        if (sl.getBlockEntity(worldPosition.below()) instanceof com.mrgregles.bsp_core.plasma.ProjectorBaseBlockEntity base) {
            tank = base.tank();
        }
        boolean fed = source != null && sl.getGameTime() - fedAt <= FEED_TICKS, now = fed && powered;
        if (now) {
            effects(sl);
        } else {
            com.mrgregles.bsp_core.chamber.Wireframe.forget(sl, worldPosition); // not projecting: Shroud's step-in times start again
        }
        if (now != active || fed != signal) {
            active = now;
            signal = fed;
            sync();
        }
        ChunkLoading.projector(sl, worldPosition, now && levels[Buff.ANCHOR.ordinal()] > 0 ? chunkTotem(sl) : null);
    }

    /** Healing Aura for the owners; Ward and Alarm for everyone else. The other powers are answered through TotemAuras. */
    private void effects(ServerLevel sl) {
        com.mrgregles.bsp_core.chamber.MobPowerEffects.tick(sl, this);
        net.minecraft.world.phys.Vec3 centre = com.mrgregles.bsp_core.compat.BspMobileBridge.centre(sl, worldPosition);
        double x = centre.x, y = centre.y, z = centre.z;
        int heal = levels[Buff.HEALING.ordinal()], ward = levels[Buff.WARD.ordinal()], alarm = levels[Buff.ALARM.ordinal()];
        if (heal > 0) {
            int r = Buff.HEALING.radius(heal);
            for (UUID id : access.editors) {
                ServerPlayer p = sl.getServer().getPlayerList().getPlayer(id);
                if (p != null && p.level() == sl && p.getHealth() < p.getMaxHealth() && TotemAuras.inCube(p, x, y, z, r)) {
                    p.heal(BSPConfig.levelValue(BSPConfig.HEALING_PER_SECOND.get(), heal, 0.0).floatValue());
                }
            }
        }
        if (ward <= 0 && alarm <= 0) {
            return;
        }
        int wardR = Buff.WARD.reach(ward), alarmR = Buff.ALARM.reach(alarm);
        Set<UUID> inside = new HashSet<>();
        for (ServerPlayer p : sl.players()) {
            if (isOwner(p.getUUID()) || p.isSpectator() || p.isCreative()) {
                continue;
            }
            if (ward > 0 && isWardIntruder(p.getUUID()) && TotemAuras.inCube(p, x, y, z, wardR)) {
                p.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, (ward - 1) / 2, true, false, true));
            }
            if (alarm > 0 && !access.alarmSafe.contains(p.getUUID()) && TotemAuras.inCube(p, x, y, z, alarmR)) {
                p.addEffect(new MobEffectInstance(MobEffects.GLOWING, 60, 0, true, false, true));
                inside.add(p.getUUID());
                if (alarmed.add(p.getUUID())) {
                    BlockPos at = com.mrgregles.bsp_core.compat.BspMobileBridge.world(sl, worldPosition);
                    for (UUID id : access.editors) {
                        NetworkStorage.tell(sl.getServer(), id, Component.translatable("message.bsp_core.alarm", p.getGameProfile().getName(),
                                at.getX(), at.getY(), at.getZ()).withStyle(ChatFormatting.YELLOW));
                    }
                }
            }
        }
        alarmed.retainAll(inside);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel sl) {
            TotemAuras.register(sl, this);
        }
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (level instanceof ServerLevel sl) {
            com.mrgregles.bsp_core.chamber.Wireframe.forget(sl, worldPosition);
            TotemAuras.unregisterProjector(sl, worldPosition);
        }
    }

    /** Radius of the larger aura cube being projected right now; 0 when idle or projecting neither Fortify nor Healing. */
    public int auraRadius() {
        return Math.max(Buff.FORTIFY.radius(level(Buff.FORTIFY)), Buff.HEALING.radius(level(Buff.HEALING)));
    }

    /** The aura cubes reach well past the block while they show; otherwise only the top lamp stands above it. */
    @Override
    public AABB getRenderBoundingBox() {
        int r = auraRadius();
        return r > 0 && com.mrgregles.bsp_core.BSPClientConfig.showAuras() ? new AABB(worldPosition).inflate(r + 1)
                : new AABB(worldPosition).expandTowards(0, 0.4, 0);
    }

    private void write(CompoundTag tag) {
        tag.putIntArray("Levels", levels);
        tag.putIntArray("MobOffered", mobOffered);
        tag.putIntArray("Offered", offered);
        tag.putInt("Chosen", chosen);
        tag.putBoolean("Expander", expander);
        tag.putInt("Repeaters", repeaters);
        tag.putInt("Delivered", delivered);
        tag.putInt("Tank", tank);
        tag.putBoolean("Active", active);
        tag.putBoolean("Signal", signal);
        if (source != null) {
            tag.putLong("Source", source.asLong());
        }
        ListTag list = new ListTag();
        access.editors.forEach(id -> list.add(NbtUtils.createUUID(id)));
        tag.put("Owners", list);
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        write(tag);
        // fedAt and the anchor totem are saved (not synced) so a restart does not look like a lost signal and drop the projector's chunks
        tag.putLong("FedAt", fedAt);
        com.mrgregles.bsp_core.plasma.Anchor.save(tag, "Totem", anchorTotem);
        if (anchorBy != null) {
            tag.putUUID("AnchorBy", anchorBy);
        }
        com.mrgregles.bsp_core.link.Links.save(tag, "Adopt", adoptAt);
    }

    @Override
    public void load(CompoundTag tag) {
        boolean auraBefore = auraRadius() > 0;
        super.load(tag);
        int[] mo = tag.getIntArray("MobOffered");
        System.arraycopy(mo, 0, mobOffered, 0, Math.min(mo.length, mobOffered.length));
        int[] l = tag.getIntArray("Levels");
        // a save from before a power was added is shorter: keep what it has
        System.arraycopy(l, 0, levels, 0, Math.min(l.length, levels.length));
        int[] o = tag.getIntArray("Offered");
        if (o.length == offered.length) {
            System.arraycopy(o, 0, offered, 0, o.length);
        }
        chosen = tag.getInt("Chosen");
        anchorBy = tag.hasUUID("AnchorBy") ? tag.getUUID("AnchorBy") : null;
        expander = tag.getBoolean("Expander");
        repeaters = tag.getInt("Repeaters");
        delivered = tag.getInt("Delivered");
        tank = tag.getInt("Tank");
        active = tag.getBoolean("Active");
        signal = tag.getBoolean("Signal");
        source = tag.contains("Source") ? BlockPos.of(tag.getLong("Source")) : null;
        access = new com.mrgregles.bsp_core.plasma.PlasmaAccess();
        for (Tag t : tag.getList("Owners", Tag.TAG_INT_ARRAY)) {
            access.editors.add(NbtUtils.loadUUID(t));
        }
        if (tag.contains("FedAt")) {
            fedAt = tag.getLong("FedAt");
            anchorTotem = com.mrgregles.bsp_core.plasma.Anchor.load(tag, "Totem");
            // a save from before the chooser was kept has no editors with its Anchor: the totem it held under then is the one to adopt
            adoptAt = tag.contains("AdoptDim") ? com.mrgregles.bsp_core.link.Links.load(tag, "Adopt")
                    : anchorBy == null && (chosen & (1 << ANCHOR_INDEX)) != 0 && anchorTotem != null && !tag.contains("TotemEditors") ? anchorTotem.totem() : null;
        }
        if (level != null && level.isClientSide && auraBefore != auraRadius() > 0) {
            // the renderer draws the aura even with this block out of sight: the section must sort it into the other list
            net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(net.minecraftforge.api.distmarker.Dist.CLIENT,
                    () -> () -> com.mrgregles.bsp_core.client.RenderLists.recheck(worldPosition));
        }
    }

    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = super.getUpdateTag();
        write(tag);
        return tag;
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
