package com.mrgregles.bsp_core.totem;

import com.mrgregles.bsp_core.BSPConfig;
import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.chunk.ChunkLoading;
import com.mrgregles.bsp_core.compat.BspMobileBridge;
import com.mrgregles.bsp_core.data.TotemLedger;
import com.mrgregles.bsp_core.network.BSPNetwork;
import com.mrgregles.bsp_core.network.StealStatusPacket;
import com.mrgregles.bsp_core.registry.ModBlockEntities;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import com.mrgregles.bsp_core.coin.CoinWallet;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;
import java.util.Optional;
import java.util.UUID;

/**
 * Block entity for a placed Shatter Totem: holds the owner and runs steal attempts.
 *
 * <p>Steal rules: one thief at a time; the thief must stay within {@code steal.radiusBlocks} for
 * {@code steal.stealSeconds}; leaving the radius starts a {@code steal.graceSeconds} countdown
 * after which the attempt fails; the thief dying or logging out fails it at once. Success makes
 * the thief the new owner.
 */
public class ShatterTotemBlockEntity extends BlockEntity implements com.mrgregles.bsp_core.looks.Dressable {
    private static final int SYNC_INTERVAL = 20;

    @Nullable
    private TotemOwner owner;
    @Nullable
    private StealState steal;
    private CompoundTag upgrades = new CompoundTag();
    /** The totem's id and instance ({@link TotemIdentity}), kept so the item that comes back out is the same totem. */
    private CompoundTag identity = new CompoundTag();
    /** When the current owner got this totem (ms since 1970); 0 for totems from before chunk loading. */
    private long ownedSince;
    /** Friends the owner has let in and what each may do. Cleared when the totem changes hands. */
    private java.util.List<TotemAccess> access = new java.util.ArrayList<>();
    /** The team surcharge percent and Pieces per copper value as last synced to this client (0 when none). */
    private int surcharge;
    private long surchargeRate;

    /** The team surcharge percent on this totem, as last synced (client). */
    public int clientSurcharge() {
        return surcharge;
    }

    /** Pieces per copper value for the surcharge, as last synced (client). */
    public long clientSurchargeRate() {
        return surchargeRate;
    }

    /** The owner's team as last synced to this client (null in none); the server asks the team ledger instead. */
    @Nullable
    private UUID ownerTeam;
    /** The owner's teammates as last synced to this client; the server asks the team ledger instead. */
    private final java.util.Set<UUID> teammates = new java.util.HashSet<>();
    /** The owner's allies and the perks the owner's team gives them, as last synced to this client; the server asks the alliances. */
    private final java.util.Map<UUID, Integer> allies = new java.util.HashMap<>();
    /** The Cloaking cube's copy of the land, taken when Cloaking first came on; null while there is none. */
    @Nullable
    private CloakSnapshot cloak;
    /** A snapshot being generated, one chunk a tick; null when none is wanted. */
    @Nullable
    private CloakSnapshot.Builder cloakBuilder;

    /** How the owner dressed this totem; dropped when the totem changes owner. */
    @Nullable
    private com.mrgregles.bsp_core.looks.TotemLook look;

    public ShatterTotemBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.SHATTER_TOTEM.get(), pos, state);
    }

    // ------------------------------------------------------------------ look

    /** The totem's look, or null when it is plain. Only a look made for the current owner counts. */
    @Nullable
    public com.mrgregles.bsp_core.looks.TotemLook getLook() {
        return look != null && owner != null && look.owner().equals(owner.uuid()) ? look : null;
    }

    /** Puts on (or, with null, takes off) a look. Callers check the rules first ({@link com.mrgregles.bsp_core.looks.TotemLooks}). */
    public void setLook(@Nullable com.mrgregles.bsp_core.looks.TotemLook look) {
        this.look = look;
        setChanged();
        if (level instanceof ServerLevel) {
            computeShown();
            updateBlockState();
            sync();
        }
    }

    /** What the totem shows (server: as last worked out from its look and its owner's dressing and hats; client: as last received). */
    @Nullable
    private com.mrgregles.bsp_core.looks.TotemLook shownBody;
    private String shownHat = "";
    /** Work out again what the totem shows at its next tick (it was just loaded: its owner's record may have changed meanwhile). */
    private boolean lookCheck = true;

    /** The body look clients draw, or null for the plain baked totem. */
    @Nullable
    public com.mrgregles.bsp_core.looks.TotemLook shownBody() {
        return shownBody;
    }

    /** The hat clients draw, or "" for none. */
    public String shownHat() {
        return shownHat;
    }

    /** Works out what the totem shows now (server); true when that changed. */
    private boolean computeShown() {
        if (!(level instanceof ServerLevel sl)) {
            return false;
        }
        var owners = com.mrgregles.bsp_core.looks.LookOwners.get(sl.getServer());
        if (look != null && owners.cleared(look)) {
            look = null; // staff cleared this owner's looks, here or on another server
            setChanged();
        }
        var s = owners.shown(this);
        boolean changed = !java.util.Objects.equals(s.body(), shownBody) || !s.hat().equals(shownHat);
        shownBody = s.body();
        shownHat = s.hat();
        return changed;
    }

    /** Works out again what the totem shows (after its owner's dressing or hats changed) and tells clients when that changed. */
    public void refreshLook() {
        if (computeShown()) {
            updateBlockState();
            sync();
        }
    }

    // ------------------------------------------------------------------ owner

    public Optional<TotemOwner> getOwner() {
        return Optional.ofNullable(owner);
    }

    public boolean isOwner(UUID player) {
        return owner != null && owner.uuid().equals(player);
    }

    public long ownedSince() {
        return ownedSince;
    }

    public void setOwner(@Nullable TotemOwner owner) {
        TotemOwner previous = this.owner;
        layersCounted = false; // counted again at the next tick: a new owner (or none) re-records this place in the ledger
        if (owner != null && (this.owner == null || !this.owner.uuid().equals(owner.uuid()))) {
            ownedSince = System.currentTimeMillis();
            access.clear(); // a new owner starts with nobody let in
        }
        if (look != null && (owner == null || !look.owner().equals(owner.uuid()))) {
            look = null; // a look is its owner's: a steal, a transfer or an unclaim leaves the totem plain
        }
        this.owner = owner;
        setChanged();
        if (previous == null || owner == null || !previous.uuid().equals(owner.uuid())) {
            tripUntil = 0; // whoever set Tripwire off for the old owner may be a friend of the new one
        }
        if (level instanceof ServerLevel serverLevel) {
            tripwireExpire(serverLevel);
            sync();
            updateBlockState();
            TotemLedger ledger = TotemLedger.get(serverLevel.getServer());
            GlobalPos here = GlobalPos.of(serverLevel.dimension(), worldPosition);
            if (owner != null) {
                recordInLedger(serverLevel); // owner, tier and levels: a new owner (a steal) gets the levels at once, here and on the network
            } else {
                ledger.recordRemoved(here);
            }
            ChunkLoading.totemChanged(this);
            // tell other mods: placed (an owner where there was none), or the owner changed (including to nobody)
            UUID was = previous == null ? null : previous.uuid(), now = owner == null ? null : owner.uuid();
            if (was == null && now != null) {
                net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new com.mrgregles.bsp_core.api.event.TotemEvent.Placed(serverLevel.getServer(), here, now));
            } else if (was != null && !was.equals(now)) {
                net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new com.mrgregles.bsp_core.api.event.TotemEvent.OwnerChanged(serverLevel.getServer(), here, was, now));
            }
        }
    }

    /** Reads everything the item form carried (owner, later upgrades) into this block. */
    public void loadFromStack(ItemStack stack) {
        TotemIdentity.ensure(stack);
        identity = new CompoundTag();
        TotemIdentity.copy(stack.getTag(), identity);
        upgrades = TotemUpgrades.copyFrom(stack);
        CompoundTag carried = stack.getTag();
        tripRange = carried != null && carried.contains("TripRange") ? carried.getInt("TripRange") : -1; // moving a totem keeps its Tripwire setting
        setOwner(TotemOwner.fromStack(stack).orElse(null));
        com.mrgregles.bsp_core.looks.TotemLook carriedLook = com.mrgregles.bsp_core.looks.TotemLook.readFor(stack.getTag(), owner == null ? null : owner.uuid());
        if (carriedLook != null && level instanceof ServerLevel lookLevel && com.mrgregles.bsp_core.looks.LookOwners.get(lookLevel.getServer()).cleared(carriedLook)) {
            carriedLook = null; // staff took this owner's looks off while the totem was carried or stored
        }
        if (carriedLook != null) {
            setLook(carriedLook); // moving a totem keeps its look; a look made for someone else is left behind
        }
        CompoundTag tag = stack.getTag();
        if (tag != null && owner != null && level instanceof ServerLevel serverLevel) {
            // placing it is not a change of owner: keep the time the item carried, its access list and its chunk choices
            ownedSince = tag.getLong(TotemOwner.TAG_OWNED_SINCE);
            access = TotemAccess.load(tag);
            recordFriends();
            setChanged();
            ChunkLoading.totemChanged(this);
            ChunkLoading.restore(serverLevel, worldPosition, tag.getIntArray(TAG_CHUNK_PATTERN));
        }
        if (level instanceof ServerLevel serverLevel) {
            // placed: the ledger hears it now, not at the first tick. A chunk does not tick until its entities have loaded, which on
            // a busy server can take seconds after a player arrives or teleports; meanwhile the totem, last seen in their hands,
            // counted as lost after 60 ticks and was reissued to them while the placed one stood: a duplicate.
            reportToLedger(serverLevel);
        }
    }

    /** Writes everything that must survive into the item when the block is picked up. */
    public void writeToStackTag(CompoundTag tag) {
        TotemIdentity.copy(identity, tag);
        if (owner != null) {
            owner.save(tag);
            tag.putLong(TotemOwner.TAG_OWNED_SINCE, ownedSince);
            if (!access.isEmpty()) {
                tag.put(TotemAccess.TAG, TotemAccess.save(access));
            }
            int[] pattern = level instanceof ServerLevel serverLevel ? ChunkLoading.pattern(serverLevel, worldPosition) : new int[0];
            if (pattern.length > 0) {
                tag.putIntArray(TAG_CHUNK_PATTERN, pattern);
            }
        }
        if (!upgrades.isEmpty()) {
            tag.put(TotemUpgrades.TAG_UPGRADES, upgrades.copy());
        }
        if (tripRange != -1) {
            tag.putInt("TripRange", tripRange);
        }
        if (getLook() != null) {
            tag.put(com.mrgregles.bsp_core.looks.TotemLook.TAG, look.save());
        }
    }

    /** Item tag: the chunks picked around the totem, as offsets, so a totem that is moved keeps its layout. */
    public static final String TAG_CHUNK_PATTERN = "ChunkPattern";

    /** Called by the block when it is removed from the world. */
    public void onRemovedFromWorld() {
        if (level instanceof ServerLevel serverLevel) {
            ChunkLoading.totemRemoved(serverLevel, worldPosition);
            if (steal != null) {
                endSteal(serverLevel, StealStatusPacket.OUTCOME_FAILED, "message.bsp_core.steal.totem_gone");
            }
            TotemLedger ledger = TotemLedger.get(serverLevel.getServer());
            ledger.recordRemoved(GlobalPos.of(serverLevel.dimension(), worldPosition));
            if (owner != null && identity.hasUUID(TotemIdentity.TAG_ID) && identity.hasUUID(TotemIdentity.TAG_INSTANCE)) {
                // gone without a pickup (a pickup puts it in a hand, or on the ground, before this): it goes back to its owner
                CompoundTag copy = new CompoundTag();
                writeToStackTag(copy);
                ledger.lostFromPlace(identity.getUUID(TotemIdentity.TAG_ID), identity.getUUID(TotemIdentity.TAG_INSTANCE), owner.uuid(), copy);
            }
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new com.mrgregles.bsp_core.api.event.TotemEvent.Removed(serverLevel.getServer(),
                    GlobalPos.of(serverLevel.dimension(), worldPosition), owner == null ? null : owner.uuid()));
        }
    }

    /**
     * Standing in a dimension where totems may never be (a Compact Machines room; placed before the rule, or by a command): the block
     * goes and the totem goes to its owner ({@link TotemDimensions#leave}, {@link TotemDimensions#handOn}), counted in transit first so
     * its removal is not taken for a totem lost from its place. A stale copy, a husk or a bare block is simply removed. Returns whether a
     * live totem was handed on.
     */
    public boolean leaveForbiddenDimension(ServerLevel level) {
        if (isRemoved() || level.getBlockEntity(worldPosition) != this) {
            return false;
        }
        BlockPos at = worldPosition;
        // counted in transit first, then the block goes, then the totem is handed on: never two live copies, even if a step fails
        TotemDimensions.Leaving leaving = TotemDimensions.leave(level.getServer(), ShatterTotemBlock.toItemStack(level, at), level.dimension().location(), at);
        level.removeBlock(at, false);
        if (leaving != null) {
            TotemDimensions.handOn(level.getServer(), leaving);
        }
        return leaving != null;
    }

    // ------------------------------------------------------------------ steal

    public Optional<StealState> getSteal() {
        return Optional.ofNullable(steal);
    }

    /** Server side: validates and starts a steal attempt by {@code thief}. */
    public void tryStartSteal(ServerPlayer thief) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        if (isOwner(thief.getUUID())) {
            thief.displayClientMessage(Component.translatable("message.bsp_core.steal.own_totem").withStyle(ChatFormatting.YELLOW), true);
            return;
        }
        if (!BSPConfig.getOr(BSPConfig.TEAM_TEAMMATES_STEAL, false) && isTeammate(thief.getUUID())) {
            thief.displayClientMessage(Component.translatable("message.bsp_core.steal.teammate").withStyle(ChatFormatting.YELLOW), true);
            return;
        }
        if (steal != null) {
            MutableComponent msg = steal.thief().equals(thief.getUUID())
                    ? Component.translatable("message.bsp_core.steal.already_you")
                    : Component.translatable("message.bsp_core.steal.already_other", steal.thiefName());
            thief.displayClientMessage(msg.withStyle(ChatFormatting.YELLOW), true);
            return;
        }
        if (!isWithinRadius(thief)) {
            thief.displayClientMessage(Component.translatable("message.bsp_core.steal.too_far", BSPConfig.STEAL_RADIUS.get()).withStyle(ChatFormatting.RED), true);
            return;
        }
        // the steal-back rule: a totem stolen from the thief (or a teammate) soon after a kit handed them a new one; refused before
        // anything starts (no steal, no event, no warning, no Recall, no alliance break) and without telling them why
        UUID watched = StealBacks.refuses(serverLevel.getServer(), thief.getUUID(), totemId());
        if (watched != null) {
            StealBacks.refused(serverLevel, thief, watched, totemId(), worldPosition);
            return;
        }
        int grace = BSPConfig.STEAL_GRACE_SECONDS.get() * 20;
        int seconds = owner == null ? BSPConfig.UNCLAIMED_STEAL_SECONDS.get() : BSPConfig.STEAL_SECONDS.get();
        net.minecraft.world.item.ItemStack raidTotem = thief.getOffhandItem();
        boolean raiding = TotemInventories.isTotem(raidTotem);
        boolean breaksAlliance = false;
        if (owner != null) {
            // Deadlock on this totem adds time; Lockpick on the thief's offhand totem takes time off; limits keep every totem stealable
            seconds += BSPConfig.levelValue(BSPConfig.DEADLOCK_SECONDS.get(), getUpgradeLevel(TotemUpgrades.Buff.DEADLOCK), 0);
            if (raiding) {
                seconds -= BSPConfig.levelValue(BSPConfig.LOCKPICK_SECONDS.get(), TotemUpgrades.getLevel(raidTotem, TotemUpgrades.Buff.LOCKPICK), 0);
            }
            seconds = Math.max(BSPConfig.MIN_STEAL_SECONDS.get(), Math.min(BSPConfig.MAX_STEAL_SECONDS.get(), seconds));
            // an ally's steal (or one soon after the teams parted) breaks the alliance and takes longer (after the limits, so it is always
            // longer), giving the allies time to come
            breaksAlliance = com.mrgregles.bsp_core.team.Alliances.stealBreaks(serverLevel.getServer(), owner.uuid(), thief.getUUID());
            seconds = com.mrgregles.bsp_core.team.Alliances.stealSeconds(serverLevel.getServer(), owner.uuid(), thief.getUUID(), seconds);
        }
        int shroud = raiding ? BSPConfig.levelValue(BSPConfig.SHROUD_SECONDS.get(), TotemUpgrades.getLevel(raidTotem, TotemUpgrades.Buff.SHROUD), 0) : 0;
        steal = new StealState(thief.getUUID(), thief.getGameProfile().getName(), seconds * 20, seconds * 20, grace, false);
        setChanged();
        sync();
        updateBlockState();
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new com.mrgregles.bsp_core.api.event.TotemEvent.StealStarted(serverLevel.getServer(),
                GlobalPos.of(serverLevel.dimension(), worldPosition), owner == null ? null : owner.uuid(), thief.getUUID(), steal.thiefName(), seconds));
        BSPCore.LOGGER.info("{} started stealing {}'s totem at {}", steal.thiefName(), ownerName(), worldPosition);
        if (breaksAlliance) {
            com.mrgregles.bsp_core.team.Alliances.breakBySteal(serverLevel.getServer(), thief.getUUID(), steal.thiefName(), owner.uuid(), ownerName());
        }

        thief.displayClientMessage(Component.translatable("message.bsp_core.steal.started", ownerName(), seconds).withStyle(ChatFormatting.GOLD), false);
        warnDelay = Math.min(shroud, seconds - 1) * 20;
        if (warnDelay <= 0) {
            warnOwner(serverLevel);
        }
        // Recall: the owner is offered a teleport back, after the thief's Shroud and Recall Block have run out
        int block = raiding ? BSPConfig.levelValue(BSPConfig.getOr(BSPConfig.RECALL_BLOCK_SECONDS, java.util.List.<Integer>of()), TotemUpgrades.getLevel(raidTotem, TotemUpgrades.Buff.RECALL_BLOCK), 0) : 0;
        recallDelay = getUpgradeLevel(TotemUpgrades.Buff.RECALL) > 0 && owner != null ? Math.max(1, Math.min(seconds - 1, Math.max(shroud, 0) + block) * 20) : 0;
        sendStatus(serverLevel, StealStatusPacket.OUTCOME_ACTIVE);
    }

    /** Ticks until the owner is told about the running steal; above 0 only while a thief's Shroud is hiding it. */
    private int warnDelay;
    /** Ticks until the owner is offered a Recall; 0 when none is due. */
    private int recallDelay;
    /** Intruders the Alarm has already reported, so the owner is told once per visit. */
    private final java.util.Set<UUID> alarmed = new java.util.HashSet<>();
    /** Harvest: a BSP ore mined within reach, where it was and the game time it left. */
    private record HarvestEntry(BlockPos pos, BlockState ore, long minedAt) {}
    /** Harvest: the BSP ores mined within reach, oldest first, waiting to grow back; and when the last one did. */
    private final java.util.ArrayDeque<HarvestEntry> harvestQueue = new java.util.ArrayDeque<>();
    private long harvestLast = -1_000_000; // none yet: nothing to keep apart from, also in a world younger than the wait
    /** Whether a waiting ore could grow right now (its spot loaded and clear), as of the last once-a-second look; only then does Harvest draw plasma. */
    private boolean harvestReady;
    /** Server: the draw the clients were last sent. Client: the draw the server last sent (clients never hold the queue). */
    private int harvestDrawSent, harvestDrawSynced;
    private static final int HARVEST_QUEUE_MAX = 256;

    /** A BSP ore left its spot within this totem's Harvest reach ({@link HarvestWatch}). One entry per spot. */
    public void harvestRecord(BlockPos pos, BlockState ore) {
        harvestRecord(pos, ore, level == null ? 0 : level.getGameTime());
    }

    /** As {@link #harvestRecord(BlockPos, BlockState)}, mined at a given game time (the GameTests use an old one). */
    public void harvestRecord(BlockPos pos, BlockState ore, long minedAt) {
        for (var it = harvestQueue.iterator(); it.hasNext(); ) {
            var e = it.next();
            if (e.pos().equals(pos)) {
                if (e.minedAt() >= minedAt) {
                    return; // already waiting there, as long as this report says
                }
                it.remove(); // taken again since (or another totem grew it in between): the wait counts from now
                break;
            }
        }
        if (harvestQueue.size() >= HARVEST_QUEUE_MAX) {
            harvestQueue.pollFirst();
        }
        harvestQueue.addLast(new HarvestEntry(pos.immutable(), ore, minedAt));
        harvestReady = true; // the spot was just emptied
        setChanged();
    }

    /** How many mined ores are waiting to grow back. */
    public int harvestWaiting() {
        return harvestQueue.size();
    }

    /** mB per tick Harvest is taking from the output: only while an ore is waiting on a clear spot (not for spots built over), and only when the totem can spare it. */
    public int harvestDraw() {
        if (level != null && level.isClientSide) {
            return harvestDrawSynced;
        }
        return !harvestReady || harvestQueue.isEmpty() || getUpgradeLevel(TotemUpgrades.Buff.HARVEST) <= 0 || owner == null || !harvestFed() ? 0 : BSPConfig.getOr(BSPConfig.HARVEST_DRAW, 25);
    }

    /**
     * Once a second, oldest first: a spot that already holds its ore again (another Harvest totem grew it, or someone put it back) is
     * forgotten; a built-over or unloaded spot keeps its place and waits; the first clear spot grows its ore once a full interval of the
     * level has passed both since it was mined and since the last ore grew, the totem can spare the plasma and nobody stands in the
     * spot. Also notes whether any spot is clear, which is what the plasma draw follows, and tells clients when the draw changed.
     * Public for the GameTests.
     */
    public void harvestTick(ServerLevel level) {
        harvestStep(level);
        if (harvestDraw() != harvestDrawSent) {
            sync(); // the totem screen shows the output after Harvest's share
        }
    }

    private void harvestStep(ServerLevel level) {
        int lvl = getUpgradeLevel(TotemUpgrades.Buff.HARVEST);
        if (lvl <= 0 || harvestQueue.isEmpty() || owner == null) {
            harvestReady = false;
            return;
        }
        long now = level.getGameTime();
        int every = BSPConfig.levelValue(BSPConfig.getOr(BSPConfig.HARVEST_SECONDS, java.util.List.<Integer>of()), lvl, 120) * 20;
        boolean spaced = now - harvestLast >= every && harvestFed(); // short of plasma: clear spots wait, the scan still tidies the queue
        boolean ready = false, changed = false;
        for (var it = harvestQueue.iterator(); it.hasNext(); ) {
            var e = it.next();
            BlockPos pos = e.pos();
            if (!level.isLoaded(pos)) {
                continue;
            }
            BlockState there = level.getBlockState(pos);
            if (there.is(e.ore().getBlock())) {
                it.remove(); // the ore is back already
                changed = true;
            } else if (there.isAir() || there.canBeReplaced()) {
                if (spaced && now - e.minedAt() >= every && level.isUnobstructed(e.ore(), pos, net.minecraft.world.phys.shapes.CollisionContext.empty())
                        && level.setBlock(pos, e.ore(), 3)) { // refused (a Base Teleporter move holds the spot): it keeps waiting
                    it.remove();
                    level.levelEvent(2001, pos, Block.getId(e.ore())); // the break particles, as the ore knits back
                    harvestLast = now;
                    spaced = false;
                    changed = true;
                } else {
                    ready = true;
                }
            }
        }
        harvestReady = ready;
        if (changed) {
            setChanged();
        }
    }

    private void warnOwner(ServerLevel serverLevel) {
        if (owner != null && steal != null) {
            BlockPos at = BspMobileBridge.world(serverLevel, worldPosition); // aboard a construct: where that is
            // reaches the owner on whichever server of the network they are on
            com.mrgregles.bsp_core.storage.NetworkStorage.tell(serverLevel.getServer(), owner.uuid(), Component.translatable("message.bsp_core.steal.warning", steal.thiefName(),
                    at.getX(), at.getY(), at.getZ()).withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
            // and on Discord, at the same moment (so Shroud hides it there too)
            com.mrgregles.bsp_core.discord.DiscordAlerts.warned(serverLevel, worldPosition, owner.uuid(), getUpgradeLevel(TotemUpgrades.Buff.HERALD), steal.thiefName(), steal.ticksLeft() / 20);
        }
    }

    /** Ward weakens intruders near the totem; Alarm outlines them and tells the owner. Runs once a second. */
    private void intruderTick(ServerLevel level) {
        int ward = getUpgradeLevel(TotemUpgrades.Buff.WARD), alarm = getUpgradeLevel(TotemUpgrades.Buff.ALARM);
        if ((ward <= 0 && alarm <= 0) || owner == null) {
            return;
        }
        int wardR = TotemUpgrades.Buff.WARD.reach(ward), alarmR = TotemUpgrades.Buff.ALARM.reach(alarm);
        net.minecraft.world.phys.Vec3 centre = BspMobileBridge.centre(level, worldPosition);
        double cx = centre.x, cy = centre.y, cz = centre.z;
        java.util.Set<UUID> inside = new java.util.HashSet<>();
        for (ServerPlayer p : level.players()) {
            if (isOwner(p.getUUID()) || p.isSpectator() || p.isCreative()) {
                continue;
            }
            if (ward > 0 && isWardIntruder(p.getUUID()) && TotemAuras.inCube(p, cx, cy, cz, wardR)) {
                p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.WEAKNESS, 60, (ward - 1) / 2, true, false, true));
            }
            int thief = com.mrgregles.bsp_core.plasma.CarriedPowers.level(p, TotemUpgrades.Buff.THIEF_STEP);
            boolean unseen = thief > 0 && alarm <= BSPConfig.levelValue(BSPConfig.getOr(BSPConfig.THIEF_STEP_ALARM, java.util.List.<Integer>of()), thief, 0);
            if (alarm > 0 && !unseen && !hasAccess(p.getUUID(), TotemAccess.ALARM) && TotemAuras.inCube(p, cx, cy, cz, alarmR)) {
                p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.GLOWING, 60, 0, true, false, true));
                inside.add(p.getUUID());
                if (alarmed.add(p.getUUID())) {
                    BlockPos at = BspMobileBridge.world(level, worldPosition);
                    com.mrgregles.bsp_core.storage.NetworkStorage.tell(level.getServer(), owner.uuid(), Component.translatable("message.bsp_core.alarm",
                            p.getGameProfile().getName(), at.getX(), at.getY(), at.getZ()).withStyle(ChatFormatting.YELLOW));
                }
            }
        }
        alarmed.retainAll(inside);
        // Sentinel: tell the owner (and Alarm friends) who is inside, from anywhere on this server
        boolean had = !sentinelInside.isEmpty();
        sentinelInside.clear();
        if (getUpgradeLevel(TotemUpgrades.Buff.SENTINEL) > 0) {
            sentinelInside.addAll(inside);
        }
        if (!sentinelInside.isEmpty() || had) {
            sentinelSend(level);
        }
    }

    /** Players inside the Alarm cube at the last look, for Sentinel. */
    private final java.util.Set<UUID> sentinelInside = new java.util.HashSet<>();

    /** The place the last strip named; the viewers' games keep a strip by it. */
    @Nullable
    private BlockPos sentinelAt;

    /** Sends the Sentinel strip to everyone who may see it: the owner and friends with the Alarm switch, online here. Empty = clear. */
    private void sentinelSend(ServerLevel level) {
        if (owner == null) {
            return;
        }
        int lvl = getUpgradeLevel(TotemUpgrades.Buff.SENTINEL);
        java.util.List<com.mrgregles.bsp_core.network.SentinelPacket.Intruder> list = new java.util.ArrayList<>();
        net.minecraft.world.phys.Vec3 centre = BspMobileBridge.centre(level, worldPosition);
        for (UUID id : sentinelInside) {
            ServerPlayer p = level.getServer().getPlayerList().getPlayer(id);
            if (p == null) {
                continue;
            }
            int dist = (int) Math.round(Math.sqrt(BspMobileBridge.position(p).distanceToSqr(centre)));
            list.add(new com.mrgregles.bsp_core.network.SentinelPacket.Intruder(lvl >= 2 ? p.getGameProfile().getName() : "", lvl >= 3 ? dist : -1,
                    lvl >= 4 ? p.getX() : 0, lvl >= 4 ? p.getY() : 0, lvl >= 4 ? p.getZ() : 0));
        }
        BlockPos at = BspMobileBridge.world(level, worldPosition).immutable();
        // the construct has moved since: an empty strip for the old place takes that one away
        var old = sentinelAt == null || sentinelAt.equals(at) ? null
                : new com.mrgregles.bsp_core.network.SentinelPacket(level.dimension().location().toString(), sentinelAt, lvl, "", 0, java.util.List.of());
        sentinelAt = at;
        var packet = new com.mrgregles.bsp_core.network.SentinelPacket(level.dimension().location().toString(), at, lvl,
                steal == null ? "" : steal.thiefName(), steal == null ? 0 : steal.ticksLeft() / 20, list);
        java.util.Set<UUID> viewers = new java.util.HashSet<>();
        viewers.add(owner.uuid());
        for (TotemAccess a : access) {
            if (a.has(TotemAccess.ALARM)) {
                viewers.add(a.id());
            }
        }
        for (UUID id : viewers) {
            ServerPlayer viewer = level.getServer().getPlayerList().getPlayer(id);
            if (viewer != null) {
                if (old != null) {
                    com.mrgregles.bsp_core.network.BSPNetwork.sendTo(viewer, old);
                }
                com.mrgregles.bsp_core.network.BSPNetwork.sendTo(viewer, packet);
            }
        }
    }

    // ------------------------------------------------------------------ Tripwire

    /** The range in use: -1 follows the highest level bought (the default, and after every purchase), 0 is off, 1 to 4 a chosen level. */
    private int tripRange = -1;
    /** Whether the totem gives its redstone signal now. */
    private boolean tripSignal;
    /** The game time the signal holds until; refreshed each time an outsider is seen. */
    private long tripUntil;

    /** The Tripwire level whose range is in use: the setting, never above what is bought; 0 when off or not bought. */
    public int tripwireLevel() {
        int bought = getUpgradeLevel(TotemUpgrades.Buff.TRIPWIRE);
        return tripRange < 0 ? bought : Math.min(tripRange, bought);
    }

    /** The range setting: -1 follows the highest level bought, 0 is off, 1 to 4 a chosen level. */
    public int tripwireSetting() {
        return tripRange;
    }

    public void setTripwireRange(int range) {
        tripRange = Math.max(-1, Math.min(TotemUpgrades.Buff.TRIPWIRE.maxLevel(), range));
        tripUntil = 0; // the hold was for the old range: look again with the new one
        setChanged();
        sync();
        if (level instanceof ServerLevel sl) {
            tripwireCheck(sl, sl.players());
        }
    }

    /**
     * The NEXT key on Tripwire's card: the next range bought, then off, then the first again. Allowed to whoever may buy upgrades
     * here (the owner, teammates, friends with the Upgrades switch, operators). False when refused or nothing is bought.
     */
    public boolean stepTripwireRange(ServerPlayer player) {
        if (!mayUpgrade(player)) {
            player.displayClientMessage(Component.translatable("message.bsp_core.tripwire.not_yours").withStyle(ChatFormatting.RED), true);
            return false;
        }
        int bought = getUpgradeLevel(TotemUpgrades.Buff.TRIPWIRE);
        if (bought <= 0) {
            return false;
        }
        setTripwireRange(nextTripwireRange(tripRange, bought));
        return true;
    }

    /** The setting after {@code setting} when {@code bought} ranges are bought: 1, 2 ... the top (stored as -1, "follow the top"), off, 1. */
    public static int nextTripwireRange(int setting, int bought) {
        int now = setting < 0 ? bought : Math.min(setting, bought);
        int next = now == 0 ? 1 : now >= bought ? 0 : now + 1;
        return next == bought ? -1 : next;
    }

    /** Whether the totem gives its redstone signal now (15 on every side, weak power). */
    public boolean tripwireSignal() {
        return tripSignal;
    }

    /**
     * Whether {@code p} sets Tripwire off at {@code tripLevel}: an outsider in the cube round the totem. Never the owner, a teammate,
     * an ally, anyone on the access list, or a creative or spectating player. Thief's Step hides its carrier from a Tripwire whose
     * range in use is at or below the level its table gives.
     */
    public boolean tripsTripwire(net.minecraft.world.entity.player.Player p, int tripLevel) {
        return tripsTripwire(p, tripLevel, BspMobileBridge.centre(level, worldPosition));
    }

    private boolean tripsTripwire(net.minecraft.world.entity.player.Player p, int tripLevel, net.minecraft.world.phys.Vec3 centre) {
        if (owner == null || tripLevel <= 0 || !p.isAlive() || p.isSpectator() || p.isCreative() || p.level() != level || isOwner(p.getUUID())
                || !TotemAuras.inCube(p, centre.x, centre.y, centre.z, TotemUpgrades.Buff.TRIPWIRE.reach(tripLevel))) {
            return false;
        }
        UUID id = p.getUUID();
        if (isTeammate(id) || access.stream().anyMatch(a -> a.id().equals(id))) {
            return false;
        }
        if (level instanceof ServerLevel sl && com.mrgregles.bsp_core.api.BspTeams.allied(sl.getServer(), owner.uuid(), id)) {
            return false;
        }
        int thief = com.mrgregles.bsp_core.plasma.CarriedPowers.level(p, TotemUpgrades.Buff.THIEF_STEP);
        return thief <= 0 || tripLevel > BSPConfig.levelValue(BSPConfig.getOr(BSPConfig.THIEF_STEP_TRIPWIRE, java.util.List.<Integer>of()), thief, 0);
    }

    /**
     * Once a second: if any of {@code players} trips the wire, the signal holds for {@code tripwireHoldSeconds} from now (and at least
     * until the next look). The tick passes the level's players; tests pass their own, who are not in that list.
     */
    public void tripwireCheck(ServerLevel level, Iterable<? extends net.minecraft.world.entity.player.Player> players) {
        int lvl = tripwireLevel();
        if (lvl <= 0 || owner == null) {
            tripUntil = 0;
        } else {
            net.minecraft.world.phys.Vec3 centre = BspMobileBridge.centre(level, worldPosition);
            for (var p : players) {
                if (tripsTripwire(p, lvl, centre)) {
                    tripUntil = level.getGameTime() + Math.max(20, BSPConfig.getOr(BSPConfig.TRIPWIRE_HOLD_SECONDS, 3) * 20) + 1;
                    break;
                }
            }
        }
        tripwireExpire(level);
    }

    /** Turns the signal on or off to match the hold, telling the neighbours (redstone) and the watching clients when it flips. */
    private void tripwireExpire(ServerLevel level) {
        boolean on = owner != null && tripwireLevel() > 0 && level.getGameTime() < tripUntil;
        if (on != tripSignal) {
            tripSignal = on;
            setChanged();
            level.updateNeighborsAt(worldPosition, getBlockState().getBlock());
            sync();
        }
    }

    /** Whether the coated layers round this totem have been counted since it loaded (they are counted at its first tick). */
    private boolean layersCounted;
    /** The coated layers last counted round this totem; sent to clients for the radiation readout, never saved (counted again at load). */
    private int coatedLayers;

    /**
     * New-player protection as this totem's screen shows it: -1 while it radiates, else what ends it (the {@link NewPlayerProtection.Mode}
     * ordinal), with the rank, the hours and the owner's playtime so far (minutes). Worked out once a second; never saved.
     */
    private int protMode = -1, protHours;
    private String protRank = "";
    private long protPlayed;
    /**
     * The radiation readout as the server works it out (clients hold the server config only as of their login): radiation on, the
     * furthest distance, how far this totem would be seen without coating and is seen now, and the coated layers that count.
     */
    private boolean radOn = true;
    private int radMax = 2500, radBare, radSeen, radLayers;

    public boolean radiationOn() {
        return radOn;
    }

    public int radiationMax() {
        return radMax;
    }

    public int radiationBare() {
        return radBare;
    }

    public int radiationSeen() {
        return radSeen;
    }

    public int radiationLayers() {
        return radLayers;
    }

    public int protectionMode() {
        return protMode;
    }

    public String protectionRank() {
        return protRank;
    }

    public int protectionHours() {
        return protHours;
    }

    public long protectionPlayedMinutes() {
        return protPlayed;
    }

    /** Works out whether the owner's protection hides this totem, and tells the clients when that (or the playtime shown) changes. */
    private void protectionTick(ServerLevel level) {
        int mode = -1;
        String rank = "";
        int hours = 0;
        long played = 0;
        if (owner != null && TotemRadiation.enabled() && getTier() <= NewPlayerProtection.MAX_TIER) {
            NewPlayerProtection p = NewPlayerProtection.get(level.getServer());
            if (p.protects(level.getServer(), owner.uuid())) {
                mode = p.mode.ordinal();
                rank = p.rank;
                hours = p.hours;
                played = p.minutes(owner.uuid());
            }
        }
        boolean on = TotemRadiation.enabled();
        int max = Math.max(1, BSPConfig.getOr(BSPConfig.RADIATION_MAX_SEEN, 2500)), radLevel = radiationLevel(), layers = TotemRadiation.countedLayers(coatedLayers);
        int bare = on ? Math.min(max, TotemRadiation.bareSeenAt(radLevel)) : 0;
        int seen = !on || owner == null || mode >= 0 ? 0 : Math.min(max, TotemRadiation.seenAt(radLevel, coatedLayers));
        if (mode != protMode || hours != protHours || played != protPlayed || !rank.equals(protRank)
                || on != radOn || max != radMax || bare != radBare || seen != radSeen || layers != radLayers) {
            protMode = mode;
            protRank = rank;
            protHours = hours;
            protPlayed = played;
            radOn = on;
            radMax = max;
            radBare = bare;
            radSeen = seen;
            radLayers = layers;
            sync();
        }
    }

    /** Layers of Totem Radiation Coating round this totem, as last counted (on a client, as last synced). */
    public int coatedLayers() {
        return coatedLayers;
    }

    /** This totem's radiation level: its tier steps plus every upgrade level ({@link TotemRadiation}). */
    public int radiationLevel() {
        int sum = 0;
        for (TotemUpgrades.Buff buff : TotemUpgrades.Buff.values()) {
            sum += getUpgradeLevel(buff);
        }
        return TotemRadiation.level(getTier(), sum);
    }

    /** Counts the Totem Radiation Coating round the totem into the ledger: at the first tick, then every {@code checkSeconds}. */
    private void coatingTick(ServerLevel level) {
        int period = Math.max(1, BSPConfig.getOr(BSPConfig.RADIATION_CHECK_SECONDS, 30)) * 20;
        if (owner == null || layersCounted && Math.floorMod(level.getGameTime() + worldPosition.hashCode(), period) != 0) {
            return; // spread over the period by position, so totems do not all count on one tick
        }
        boolean first = !layersCounted;
        layersCounted = true; // a count that cannot be made now (a chunk round it not loaded) keeps the last one until the next period
        int layers = TotemRadiation.countLayers(level, worldPosition);
        if (layers < 0 && first) {
            layers = TotemLedger.get(level.getServer()).coatedLayers(GlobalPos.of(level.dimension(), worldPosition)); // the screen shows the kept count
            if (layers != coatedLayers) {
                coatedLayers = layers;
                sync();
            }
            return;
        }
        if (layers >= 0) {
            TotemLedger.get(level.getServer()).recordCoatedLayers(GlobalPos.of(level.dimension(), worldPosition), layers);
            if (layers != coatedLayers) {
                coatedLayers = layers;
                sync(); // the readout on the totem's screen
            }
        }
    }

    /** A last count as the chunk unloads, so the ledger keeps what was round the totem when it was last seen (if its neighbours are still there). */
    @Override
    public void onChunkUnloaded() {
        super.onChunkUnloaded();
        if (level instanceof ServerLevel sl && owner != null) {
            int layers = TotemRadiation.countLayers(sl, worldPosition);
            if (layers >= 0) {
                TotemLedger.get(sl.getServer()).recordCoatedLayers(GlobalPos.of(sl.dimension(), worldPosition), layers);
            }
        }
    }

    /** Server tick, registered by the block. */
    public void serverTick(ServerLevel level) {
        if (lookCheck) {
            lookCheck = false;
            refreshLook(); // not in onLoad: the block state may not change while its chunk loads
            if (getBlockState().getValue(ShatterTotemBlock.LOOKS) != (shownBody != null)) {
                updateBlockState(); // saved with a look its owner can no longer show (or the other way round)
            }
        }
        if (TotemDimensions.never(level)) {
            if (TotemDimensions.settled()) {
                leaveForbiddenDimension(level); // never stands in a Compact Machines room: its owner gets it
            }
            return; // nothing else while it waits (just after a start, for the network database)
        }
        coatingTick(level);
        if (tripSignal) {
            if (tripUntil == 0) {
                tripUntil = level.getGameTime() + 21; // loaded with the signal on: keep it until the next look says otherwise
            }
            tripwireExpire(level);
        }
        if (level.getGameTime() % 20 == 0) {
            protectionTick(level);
            healingTick(level);
            intruderTick(level);
            tripwireCheck(level, level.players());
            cloakTick(level);
            reportToLedger(level);
            harvestTick(level);
        } else if (!sentinelInside.isEmpty() && level.getGameTime() % 2 == 0 && getUpgradeLevel(TotemUpgrades.Buff.SENTINEL) >= 4) {
            sentinelSend(level); // level 4 is live: positions ten times a second while someone is inside
        }
        if (cloakBuilder != null && cloakBuilder.step()) {
            cloak = cloakBuilder.result();
            cloakBuilder = null;
            setChanged();
            sync();
        }
        if (steal != null && warnDelay > 0 && --warnDelay == 0) {
            warnOwner(level); // Shroud ran out: the owner now hears about the steal
        }
        if (steal != null && recallDelay > 0 && --recallDelay == 0 && owner != null) {
            RecallService.offer(level, worldPosition, owner.uuid(), getUpgradeLevel(TotemUpgrades.Buff.RECALL));
        }
        if (steal == null) {
            return;
        }
        ServerPlayer thief = level.getServer().getPlayerList().getPlayer(steal.thief());
        if (thief == null || !thief.isAlive() || thief.level() != level) {
            endSteal(level, StealStatusPacket.OUTCOME_FAILED, "message.bsp_core.steal.failed_thief_gone");
            return;
        }

        boolean outside = !isWithinRadius(thief);
        int graceMax = BSPConfig.STEAL_GRACE_SECONDS.get() * 20;
        int ticksLeft = steal.ticksLeft();
        int graceLeft = steal.graceLeft();
        if (outside) {
            graceLeft--;
            if (graceLeft <= 0) {
                endSteal(level, StealStatusPacket.OUTCOME_FAILED, "message.bsp_core.steal.failed_left");
                return;
            }
        } else {
            graceLeft = graceMax;
            ticksLeft--;
        }
        boolean stateChanged = outside != steal.outside();
        steal = steal.withTick(ticksLeft, graceLeft, outside);

        if (ticksLeft <= 0) {
            completeSteal(level, thief, null);
            return;
        }
        if (stateChanged || level.getGameTime() % SYNC_INTERVAL == 0) {
            setChanged();
            sync();
            sendStatus(level, StealStatusPacket.OUTCOME_ACTIVE);
        }
    }

    private void completeSteal(ServerLevel level, ServerPlayer thief, @Nullable String operator) {
        // the steal-back rule again at the end: a steal started before a kit handed the thief (or a teammate) a totem must not
        // finish after it; it fails like an interrupted one, and the thief is shown the same screen as a refused start
        UUID watched = owner == null ? null : StealBacks.refuses(level.getServer(), thief.getUUID(), totemId());
        if (watched != null) {
            StealBacks.refused(level, thief, watched, totemId(), worldPosition);
            endSteal(level, StealStatusPacket.OUTCOME_FAILED, "message.bsp_core.steal.failed_thief_gone");
            return;
        }
        TotemOwner previous = owner;
        StealState finished = steal;
        sendStatus(level, StealStatusPacket.OUTCOME_SUCCESS);
        steal = null;
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new com.mrgregles.bsp_core.api.event.TotemEvent.StealEnded(level.getServer(),
                GlobalPos.of(level.dimension(), worldPosition), previous == null ? null : previous.uuid(), finished.thief(), finished.thiefName(), true, "", getTier() + 1, operator));
        setOwner(new TotemOwner(thief.getUUID(), thief.getGameProfile().getName()));
        if (previous != null && !previous.uuid().equals(thief.getUUID())) {
            StealBacks.lost(level.getServer(), previous.uuid(), totemId()); // the steal-back rule remembers whose it was
        }
        blast(level, thief);
        thief.displayClientMessage(Component.translatable("message.bsp_core.steal.success", previous == null ? "?" : previous.name()).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);
        if (previous != null) {
            com.mrgregles.bsp_core.storage.NetworkStorage.tell(level.getServer(), previous.uuid(),
                    Component.translatable("message.bsp_core.steal.lost", finished.thiefName()).withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
        }
        BSPCore.LOGGER.info("{} stole {}'s totem at {}", finished.thiefName(), previous == null ? "nobody" : previous.name(), worldPosition);
    }

    /** Harmless visual shockwave on a completed steal, plus temporary invincibility for the thief. */
    private void blast(ServerLevel level, ServerPlayer thief) {
        double x = worldPosition.getX() + 0.5, y = worldPosition.getY() + 0.9, z = worldPosition.getZ() + 0.5;
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, x, y, z, 1, 0, 0, 0, 0);
        level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, x, y, z, 160, 0.4, 0.6, 0.4, 0.6);
        level.sendParticles(ParticleTypes.END_ROD, x, y, z, 60, 0.3, 0.3, 0.3, 0.35);
        level.sendParticles(ParticleTypes.FLASH, x, y, z, 1, 0, 0, 0, 0);
        level.playSound(null, worldPosition, SoundEvents.TOTEM_USE, SoundSource.BLOCKS, 1.4F, 0.8F);
        level.playSound(null, worldPosition, SoundEvents.GENERIC_EXPLODE, SoundSource.BLOCKS, 0.8F, 1.3F);
        shield(thief);
    }

    /** The thief's invincibility after a completed steal (a totem's, or a Totem Forge's set totem). */
    public static void shield(ServerPlayer thief) {
        int seconds = BSPConfig.STEAL_INVINCIBILITY_SECONDS.get();
        if (seconds > 0) {
            // Resistance V makes all ordinary damage do nothing; fire resistance covers burning ticks.
            thief.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, seconds * 20, 4, false, true, true));
            thief.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, seconds * 20, 0, false, false, true));
            thief.displayClientMessage(Component.translatable("message.bsp_core.steal.invincible", seconds).withStyle(ChatFormatting.AQUA), true);
        }
    }

    private void endSteal(ServerLevel level, byte outcome, String reasonKey) {
        if (steal == null) {
            return;
        }
        sendStatus(level, outcome);
        ServerPlayer thief = level.getServer().getPlayerList().getPlayer(steal.thief());
        if (thief != null) {
            thief.displayClientMessage(Component.translatable(reasonKey).withStyle(ChatFormatting.RED), false);
        }
        if (owner != null) {
            com.mrgregles.bsp_core.storage.NetworkStorage.tell(level.getServer(), owner.uuid(),
                    Component.translatable("message.bsp_core.steal.defended", steal.thiefName()).withStyle(ChatFormatting.GREEN));
        }
        BSPCore.LOGGER.info("Steal of totem at {} by {} ended: {}", worldPosition, steal.thiefName(), reasonKey);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new com.mrgregles.bsp_core.api.event.TotemEvent.StealEnded(level.getServer(),
                GlobalPos.of(level.dimension(), worldPosition), owner == null ? null : owner.uuid(), steal.thief(), steal.thiefName(), false, reasonKey, getTier() + 1, null));
        steal = null;
        setChanged();
        sync();
        updateBlockState();
    }

    /** Whether the player is within the steal radius, measured in the world (a totem aboard a construct is stolen where it is seen). */
    public boolean isWithinRadius(ServerPlayer player) {
        int r = BSPConfig.STEAL_RADIUS.get();
        return BspMobileBridge.distanceToSqr(player, worldPosition) <= (double) r * r;
    }

    private void sendStatus(ServerLevel level, byte outcome) {
        if (steal == null) {
            return;
        }
        String ownerName = ownerName();
        StealState payload = outcome == StealStatusPacket.OUTCOME_ACTIVE ? steal : null;
        ServerPlayer thief = level.getServer().getPlayerList().getPlayer(steal.thief());
        if (thief != null) {
            BSPNetwork.sendTo(thief, new StealStatusPacket(worldPosition, ownerName, payload, StealStatusPacket.ROLE_THIEF, outcome));
        }
        if (owner != null) {
            ServerPlayer ownerPlayer = level.getServer().getPlayerList().getPlayer(owner.uuid());
            if (ownerPlayer != null) {
                BSPNetwork.sendTo(ownerPlayer, new StealStatusPacket(worldPosition, ownerName, payload, StealStatusPacket.ROLE_OWNER, outcome));
            }
        }
    }

    // ------------------------------------------------------------------ auras (placed-only upgrades)

    @Override
    public void onLoad() {
        super.onLoad();
        if (isRemoved()) {
            return; // taken out before its first tick (the start sweep of Compact Machines rooms): nothing to register
        }
        if (level instanceof ServerLevel serverLevel) {
            if (look != null && com.mrgregles.bsp_core.looks.LookOwners.get(serverLevel.getServer()).cleared(look)) {
                look = null; // staff took this owner's looks off while the totem was unloaded
                setChanged();
            }
            TotemAuras.register(serverLevel, this);
            recordInLedger(serverLevel);
            ChunkLoading.totemChanged(this);
        } else if (level != null && level.isClientSide) {
            net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(net.minecraftforge.api.distmarker.Dist.CLIENT, () -> () -> com.mrgregles.bsp_core.client.CloakClient.register(this));
        }
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (level instanceof ServerLevel serverLevel) {
            TotemAuras.unregister(serverLevel, worldPosition);
        } else if (level != null && level.isClientSide) {
            net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(net.minecraftforge.api.distmarker.Dist.CLIENT, () -> () -> com.mrgregles.bsp_core.client.CloakClient.unregister(this));
        }
    }

    /** Heals the owner once a second while they stand inside the Healing Aura. */
    private void healingTick(ServerLevel level) {
        int lvl = getUpgradeLevel(TotemUpgrades.Buff.HEALING);
        if (lvl <= 0 || owner == null) {
            return;
        }
        ServerPlayer ownerPlayer = level.getServer().getPlayerList().getPlayer(owner.uuid());
        if (ownerPlayer == null || ownerPlayer.level() != level || ownerPlayer.getHealth() >= ownerPlayer.getMaxHealth()) {
            return;
        }
        net.minecraft.world.phys.Vec3 centre = BspMobileBridge.centre(level, worldPosition);
        if (!TotemAuras.inCube(ownerPlayer, centre.x, centre.y, centre.z, TotemUpgrades.Buff.HEALING.radius(lvl))) {
            return;
        }
        double amount = BSPConfig.levelValue(BSPConfig.HEALING_PER_SECOND.get(), lvl, 0.0);
        ownerPlayer.heal((float) amount);
    }

    // ------------------------------------------------------------------ cloaking

    public int cloakRadius() {
        int lvl = getUpgradeLevel(TotemUpgrades.Buff.CLOAKING);
        return lvl <= 0 ? 0 : BSPConfig.levelValue(BSPConfig.getOr(BSPConfig.CLOAK_RADIUS, java.util.List.<Integer>of()), lvl, 6);
    }

    @Nullable
    public CloakSnapshot cloak() {
        return cloak;
    }

    /**
     * Whether {@code player} sees the real blocks inside the cloak: the owner, friends with Machines access, teammates, an operator,
     * or allies the owner's team lets see through its cloaks (an ally's Machines perk alone does not).
     */
    public boolean seesThroughCloak(net.minecraft.world.entity.player.Player player) {
        UUID id = player.getUUID();
        return isOwner(id) || player.hasPermissions(2) && !CloakBlind.isBlind(player) || listed(id, TotemAccess.MACHINES) || isTeammate(id)
                || (allyPerks(id) & TotemAccess.CLOAK) != 0;
    }

    /** Operator: take the Cloaking snapshot again now (for example after building the base that should be hidden). */
    public void recloak() {
        cloak = null;
        cloakBuilder = null;
        if (level instanceof ServerLevel sl) {
            cloakTick(sl);
        }
    }

    /** Tells the ledger this totem stands here as a block (a placed totem is never lost). */
    private void reportToLedger(ServerLevel level) {
        if (identity.hasUUID(TotemIdentity.TAG_ID) && identity.hasUUID(TotemIdentity.TAG_INSTANCE)) {
            com.mrgregles.bsp_core.data.TotemLedger.get(level.getServer()).seen(identity.getUUID(TotemIdentity.TAG_ID), identity.getUUID(TotemIdentity.TAG_INSTANCE),
                    owner == null ? null : owner.uuid(), com.mrgregles.bsp_core.data.TotemLedger.PLACED, null, level.getServer().overworld().getGameTime());
        }
    }

    /** Starts generating the snapshot the first time Cloaking is on (or its radius changed), and drops it when the upgrade is gone. */
    private void cloakTick(ServerLevel level) {
        int r = cloakRadius();
        if (r <= 0 || owner == null) {
            cloakBuilder = null;
            if (cloak != null) {
                cloak = null;
                setChanged();
                sync();
            }
            return;
        }
        boolean building = cloakBuilder != null && cloakBuilder.radius() == r;
        if (!building && (cloak == null || cloak.radius != r || cloak.version < CloakSnapshot.VERSION)) {
            cloakBuilder = new CloakSnapshot.Builder(level, worldPosition, r);
        }
    }

    /** Largest aura radius currently active, for render culling. */
    public int largestAuraRadius() {
        int r = 0;
        for (TotemUpgrades.Buff buff : TotemUpgrades.Buff.values()) {
            if (buff.placedOnly) {
                r = Math.max(r, buff.radius(getUpgradeLevel(buff)));
            }
        }
        return r;
    }

    @Override
    public AABB getRenderBoundingBox() {
        int r = largestAuraRadius() + 2;
        return new AABB(worldPosition).inflate(r);
    }

    /**
     * The owner (or an operator) buys the next level of the upgrade with this ordinal, or raises the
     * totem's tier when the ordinal is {@link com.mrgregles.bsp_core.network.UpgradeRequestPacket#RAISE_TIER}.
     */
    public void tryBuy(ServerPlayer player, int ordinal) {
        if (!mayUpgrade(player)) {
            player.displayClientMessage(Component.translatable("message.bsp_core.upgrade.not_owner").withStyle(ChatFormatting.RED), true);
            return;
        }
        int tier = getTier();
        // on a totem someone else owns, only coins pressed for the owner's team (or clean ones) pay
        com.mrgregles.bsp_core.coin.CoinStamp.Purse purse = purseFor(player);
        int surcharge = surchargeFor(player);
        if (ordinal == com.mrgregles.bsp_core.network.UpgradeRequestPacket.RAISE_TIER) {
            TotemUpgrades.Price price = TotemUpgrades.gatePrice(tier);
            Component why = TotemUpgrades.whyNotGate(tier, player, purse);
            if (price == null || why != null) {
                player.displayClientMessage((why == null ? Component.translatable("gui.bsp_core.tree.gate.max") : why).copy().withStyle(ChatFormatting.RED), true);
                return;
            }
            // the team surcharge comes from the bank first; the coins and XP once it is paid
            TeamSurcharge.charge(player, price, surcharge, "raise to Tier " + TotemUpgrades.roman(tier + 1),
                    () -> !isRemoved() && getTier() == tier && mayUpgrade(player) && surchargeFor(player) == surcharge && TotemUpgrades.whyNotGate(tier, player, purseFor(player)) == null, () -> {
                        TotemUpgrades.pay(player, price, purseFor(player)); // read again: the bank may have answered after a team change
                        setTier(tier + 1);
                        player.displayClientMessage(Component.translatable("message.bsp_core.upgrade.tier_raised", TotemUpgrades.roman(tier + 1)).withStyle(ChatFormatting.GOLD), true);
                        BSPCore.LOGGER.info("{} raised the totem at {} to tier {}", player.getGameProfile().getName(), worldPosition, tier + 2);
                    });
            return;
        }
        TotemUpgrades.Buff buff = TotemUpgrades.Buff.byOrdinal(ordinal);
        if (buff == null) {
            return;
        }
        int lvl = getUpgradeLevel(buff);
        if ((buff == TotemUpgrades.Buff.ANCHOR && lvl >= 1 || buff == TotemUpgrades.Buff.SURVEY) && level instanceof ServerLevel sl && !ChunkLoading.isMain(sl, worldPosition)) {
            // a player's second totem loads its own chunk and no more
            player.displayClientMessage(Component.translatable("message.bsp_core.chunks.second_totem").withStyle(ChatFormatting.RED), true);
            return;
        }
        TotemUpgrades.Price price = TotemUpgrades.price(buff, lvl);
        Component why = TotemUpgrades.whyNot(buff, this::getUpgradeLevel, tier, player, purse);
        if (price == null || why != null) {
            player.displayClientMessage((why == null ? Component.translatable("message.bsp_core.upgrade.maxed") : why).copy().withStyle(ChatFormatting.RED), true);
            return;
        }
        TeamSurcharge.charge(player, price, surcharge, buff.key + " level " + (lvl + 1),
                () -> !isRemoved() && getUpgradeLevel(buff) == lvl && mayUpgrade(player) && surchargeFor(player) == surcharge
                        && TotemUpgrades.whyNot(buff, this::getUpgradeLevel, getTier(), player, purseFor(player)) == null, () -> {
                    TotemUpgrades.pay(player, price, purseFor(player)); // read again: the bank may have answered after a team change
                    setUpgradeLevel(buff, lvl + 1);
                    if (buff == TotemUpgrades.Buff.TRIPWIRE) {
                        setTripwireRange(-1); // a new range is put to use at once (owner's rule)
                    }
                    player.displayClientMessage(Component.translatable("message.bsp_core.upgrade.bought",
                            Component.translatable(buff.translationKey()), lvl + 1).withStyle(ChatFormatting.GOLD), true);
                    BSPCore.LOGGER.info("{} bought {} level {} at {}", player.getGameProfile().getName(), buff.key, lvl + 1, worldPosition);
                });
    }

    /** Keeps the ledger's owner, tier and upgrade levels for this totem current; scores and other mods' lookups read the ledger. */
    private void recordInLedger(ServerLevel serverLevel) {
        if (owner != null) {
            TotemLedger ledger = TotemLedger.get(serverLevel.getServer());
            GlobalPos here = GlobalPos.of(serverLevel.dimension(), worldPosition);
            ledger.recordPlaced(owner.uuid(), here, getTier());
            java.util.Map<String, Integer> levels = new java.util.HashMap<>();
            for (TotemUpgrades.Buff buff : TotemUpgrades.Buff.values()) {
                int l = getUpgradeLevel(buff);
                if (l > 0) {
                    levels.put(buff.key, l);
                }
            }
            ledger.recordLevels(here, levels);
            recordFriends();
        }
    }

    /** Keeps the ledger's friends of this totem current, so they can be asked for while its chunk is not loaded ({@link TotemFriends}). */
    private void recordFriends() {
        if (owner != null && level instanceof ServerLevel serverLevel) {
            TotemLedger.get(serverLevel.getServer()).recordFriends(GlobalPos.of(serverLevel.dimension(), worldPosition), TotemFriends.listed(access));
        }
    }

    // ------------------------------------------------------------------ access list

    public java.util.List<TotemAccess> access() {
        return java.util.Collections.unmodifiableList(access);
    }

    /** Whether the player has the flag: on the access list, as a teammate (every flag), or as an ally given that perk (never Upgrades). */
    public boolean hasAccess(UUID player, int flag) {
        return listed(player, flag) || isTeammate(player) || flag != TotemAccess.UPGRADES && (allyPerks(player) & flag) != 0;
    }

    /** Whether this totem's Ward weakens the player: an unclaimed totem's weakens nobody, a claimed one's all but the owner and those with Ward access. */
    public boolean isWardIntruder(UUID player) {
        return owner != null && !isOwner(player) && !hasAccess(player, TotemAccess.WARD);
    }

    /** Whether the player is on the access list with the flag. */
    private boolean listed(UUID player, int flag) {
        for (TotemAccess a : access) {
            if (a.id().equals(player) && a.has(flag)) {
                return true;
            }
        }
        return false;
    }

    /** The perks the owner's team gives the player as an ally ({@link TotemAccess} flags); 0 when they are not allies. */
    public int allyPerks(UUID player) {
        if (owner == null || owner.uuid().equals(player)) {
            return 0;
        }
        if (level instanceof ServerLevel sl) {
            return com.mrgregles.bsp_core.team.Alliances.perksFor(sl.getServer(), owner.uuid(), player);
        }
        return allies.getOrDefault(player, 0);
    }

    /**
     * Whether the player is in the owner's team: a teammate counts as a friend with every access flag.
     * On the server this asks the team ledger; a client uses the teammates synced with the block.
     */
    /** This totem's permanent id (the same through placing, picking up and steals), or null when it has none yet. */
    @Nullable
    public UUID totemId() {
        return identity.hasUUID(TotemIdentity.TAG_ID) ? identity.getUUID(TotemIdentity.TAG_ID) : null;
    }

    public boolean isTeammate(UUID player) {
        if (owner == null || owner.uuid().equals(player)) {
            return false;
        }
        if (level instanceof ServerLevel sl) {
            return com.mrgregles.bsp_core.team.Teams.enabled() && com.mrgregles.bsp_core.api.BspTeams.sameTeam(sl.getServer(), owner.uuid(), player);
        }
        return teammates.contains(player);
    }

    /** Which coins pay when {@code player} buys here (server). */
    private com.mrgregles.bsp_core.coin.CoinStamp.Purse purseFor(ServerPlayer player) {
        return com.mrgregles.bsp_core.coin.CoinStamp.forTotem(player.server, player.getUUID(), owner == null ? null : owner.uuid());
    }

    /** The team surcharge percent when {@code player} buys here (server). */
    private int surchargeFor(ServerPlayer player) {
        return TeamSurcharge.percent(player.server, owner == null ? null : owner.uuid(), player.getUUID());
    }

    /**
     * Which coins pay when {@code viewer} buys here, on a client: any on their own (or an unowned) totem; on someone else's, only
     * coins pressed for the owner's team as last synced, and clean ones. The server works it out again with {@link
     * com.mrgregles.bsp_core.coin.CoinStamp#forTotem}.
     */
    public com.mrgregles.bsp_core.coin.CoinStamp.Purse clientPurse(UUID viewer) {
        if (owner == null || owner.uuid().equals(viewer)) {
            return com.mrgregles.bsp_core.coin.CoinStamp.Purse.ANY;
        }
        return new com.mrgregles.bsp_core.coin.CoinStamp.Purse(false, ownerTeam == null ? null : ownerTeam.toString(), null);
    }

    /** Sends the block's data again so clients learn a team change (a teammate joined or left). */
    public void resyncAccess() {
        sync();
    }

    /** The owner, an operator, or someone let in with Upgrades. */
    public boolean mayUpgrade(net.minecraft.world.entity.player.Player player) {
        return isOwner(player.getUUID()) || player.hasPermissions(2) || hasAccess(player.getUUID(), TotemAccess.UPGRADES);
    }

    /** Lets {@code id} in with every switch on. False if they are already in or the list is full. */
    public boolean addAccess(UUID id, String name) {
        for (TotemAccess a : access) {
            if (a.id().equals(id)) {
                return false;
            }
        }
        if (access.size() >= TotemAccess.MAX) {
            return false;
        }
        access.add(new TotemAccess(id, name, TotemAccess.ALL));
        recordFriends();
        setChanged();
        sync();
        return true;
    }

    public void removeAccess(int index) {
        if (index >= 0 && index < access.size()) {
            access.remove(index);
            recordFriends();
            setChanged();
            sync();
        }
    }

    public void toggleAccess(int index, int flag) {
        if (index >= 0 && index < access.size()) {
            TotemAccess a = access.get(index);
            access.set(index, a.with(flag, !a.has(flag)));
            recordFriends();
            setChanged();
            sync();
        }
    }

    /** Wave Plasma this totem gives off, in mB per tick, by its Output level (config {@code plasma.outputPerLevel}). */
    public int plasmaOutput() {
        return Math.max(0, plasmaBeforeHarvest() - harvestDraw()); // Cloaking and Harvest take their share first
    }

    /** The Output level's figure less what Cloaking takes: what Harvest has to draw from. */
    private int plasmaBeforeHarvest() {
        int out = BSPConfig.levelValue(BSPConfig.getOr(BSPConfig.PLASMA_OUTPUT, java.util.List.<Integer>of()), getUpgradeLevel(TotemUpgrades.Buff.OUTPUT) + 1, 100);
        return out - (cloak != null ? BSPConfig.getOr(BSPConfig.CLOAK_DRAW, 50) : 0);
    }

    /** Harvest grows ores only while the totem has its full draw to spare; otherwise the ores wait and nothing is drawn. */
    public boolean harvestFed() {
        return plasmaBeforeHarvest() >= BSPConfig.getOr(BSPConfig.HARVEST_DRAW, 25);
    }

    /** mB per tick Cloaking is taking from the output right now, 0 while not cloaked. */
    public int cloakDraw() {
        return cloak == null ? 0 : Math.min(BSPConfig.getOr(BSPConfig.CLOAK_DRAW, 50), BSPConfig.levelValue(BSPConfig.getOr(BSPConfig.PLASMA_OUTPUT, java.util.List.<Integer>of()), getUpgradeLevel(TotemUpgrades.Buff.OUTPUT) + 1, 100));
    }

    /** Totem tier, 0 (I) to 4 (V). */
    public int getTier() {
        return Math.max(0, Math.min(TotemUpgrades.MAX_TIER, upgrades.getInt(TotemUpgrades.TAG_TIER)));
    }

    public void setTier(int tier) {
        TotemUpgrades.stamp(upgrades).putInt(TotemUpgrades.TAG_TIER, Math.max(0, Math.min(TotemUpgrades.MAX_TIER, tier)));
        if (level instanceof ServerLevel serverLevel) {
            recordInLedger(serverLevel);
        }
        setChanged();
        sync();
        updateBlockState();
    }

    // ------------------------------------------------------------------ upgrades

    public CompoundTag getUpgrades() {
        return upgrades;
    }

    public int getUpgradeLevel(TotemUpgrades.Buff buff) {
        return buff.onTotem() ? upgrades.getInt(buff.key) : 0; // never a Mob Chamber power, whatever the NBT says
    }

    public void setUpgradeLevel(TotemUpgrades.Buff buff, int level) {
        if (!buff.onTotem()) {
            return; // the Mob Chamber's powers are never on a totem
        }
        TotemUpgrades.stamp(upgrades).putInt(buff.key, Math.max(0, Math.min(level, buff.maxLevel())));
        if (this.level instanceof ServerLevel serverLevel) {
            recordInLedger(serverLevel);
        }
        setChanged();
        sync();
        updateBlockState();
        ChunkLoading.totemChanged(this);
    }

    public void resetUpgrades() {
        upgrades = new CompoundTag();
        tripRange = -1;
        if (level instanceof ServerLevel serverLevel) {
            recordInLedger(serverLevel);
        }
        setChanged();
        sync();
        updateBlockState();
        ChunkLoading.totemChanged(this);
    }

    // ------------------------------------------------------------------ block state (visuals)

    /** The glow the block should show right now. */
    public ShatterTotemBlock.Glow desiredGlow() {
        if (steal != null) {
            return ShatterTotemBlock.Glow.STEALING;
        }
        return owner != null ? ShatterTotemBlock.Glow.OWNED : ShatterTotemBlock.Glow.UNCLAIMED;
    }

    /**
     * Pushes owner / steal / upgrade levels into the block state so the model (body colour, upgrade
     * orbs) matches. Safe to call while the block is being removed: it only writes if the totem is
     * still there.
     */
    private void updateBlockState() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        BlockState current = serverLevel.getBlockState(worldPosition);
        if (!(current.getBlock() instanceof ShatterTotemBlock)) {
            return;
        }
        computeShown();
        BlockState wanted = current.setValue(ShatterTotemBlock.GLOW, desiredGlow()).setValue(ShatterTotemBlock.LOOKS, shownBody != null);
        if (wanted != current) {
            serverLevel.setBlock(worldPosition, wanted, Block.UPDATE_ALL);
        }
    }

    // ------------------------------------------------------------------ admin

    /** Operator: cancel any steal in progress. */
    public boolean adminCancelSteal() {
        if (level instanceof ServerLevel serverLevel && steal != null) {
            endSteal(serverLevel, StealStatusPacket.OUTCOME_FAILED, "message.bsp_core.steal.cancelled_admin");
            return true;
        }
        return false;
    }

    /** Finishes the running steal for {@code thief} as if their time had run out next to it (tests; a thief not in the player list). */
    public boolean finishStealBy(ServerPlayer thief) {
        if (level instanceof ServerLevel serverLevel && steal != null && steal.thief().equals(thief.getUUID())) {
            completeSteal(serverLevel, thief, null);
            return true;
        }
        return false;
    }

    /** Operator {@code operator}: complete the steal in progress immediately. */
    public boolean adminFinishSteal(String operator) {
        if (level instanceof ServerLevel serverLevel && steal != null) {
            ServerPlayer thief = serverLevel.getServer().getPlayerList().getPlayer(steal.thief());
            if (thief != null) {
                completeSteal(serverLevel, thief, operator);
            } else {
                endSteal(serverLevel, StealStatusPacket.OUTCOME_FAILED, "message.bsp_core.steal.failed_thief_gone");
            }
            return true;
        }
        return false;
    }

    /** Operator: set or clear the owner. Cancels any steal in progress first. */
    public void adminSetOwner(@Nullable TotemOwner newOwner) {
        adminCancelSteal();
        setOwner(newOwner);
    }

    /** Display name of the current owner, or the "unclaimed" word. */
    public String ownerName() {
        return owner == null ? Component.translatable("tooltip.bsp_core.shatter_totem.unowned").getString() : owner.name();
    }

    // ------------------------------------------------------------------ persistence + sync

    /**
     * Sends this block entity's data to every player tracking the chunk. Only the data, not a block update: a block update would put
     * the totem block back in the world of a client that is hiding it under a cloak, for a frame each time.
     */
    private void sync() {
        if (level instanceof ServerLevel sl) {
            // the Cloaking snapshot (up to 33^3 cells) goes only when it changed: a steal syncs every second, and the players tracking
            // the chunk already hold it (a chunk sent to a newcomer carries the full tag, snapshot included)
            boolean keepCloak = cloak != null && cloak == cloakSent;
            var packet = ClientboundBlockEntityDataPacket.create(this, be -> {
                CompoundTag tag = getUpdateTag();
                if (keepCloak) {
                    tag.remove("Cloak");
                    tag.putBoolean("CloakKept", true);
                }
                return tag;
            });
            cloakSent = cloak;
            sl.getChunkSource().chunkMap.getPlayers(new net.minecraft.world.level.ChunkPos(worldPosition), false).forEach(p -> p.connection.send(packet));
        }
    }

    /** The snapshot the tracking players were last sent, so an unchanged one is not sent again. */
    @Nullable
    private CloakSnapshot cloakSent;

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        if (owner != null) {
            owner.save(tag);
            tag.putLong(TotemOwner.TAG_OWNED_SINCE, ownedSince);
        }
        if (!access.isEmpty()) {
            tag.put(TotemAccess.TAG, TotemAccess.save(access));
        }
        if (cloak != null) {
            tag.put("Cloak", cloak.save());
        }
        if (steal != null) {
            steal.save(tag);
        }
        if (!upgrades.isEmpty()) {
            tag.put(TotemUpgrades.TAG_UPGRADES, upgrades.copy());
        }
        if (getLook() != null) {
            tag.put(com.mrgregles.bsp_core.looks.TotemLook.TAG, look.save()); // also how clients learn the look
        }
        TotemIdentity.copy(identity, tag);
        if (tripRange != -1) {
            tag.putInt("TripRange", tripRange);
        }
        if (tripSignal) {
            tag.putBoolean("TripSignal", true);
        }
        if (!harvestQueue.isEmpty()) {
            net.minecraft.nbt.ListTag list = new net.minecraft.nbt.ListTag();
            for (var e : harvestQueue) {
                CompoundTag t = new CompoundTag();
                t.putLong("Pos", e.pos().asLong());
                t.put("Ore", net.minecraft.nbt.NbtUtils.writeBlockState(e.ore()));
                t.putLong("At", e.minedAt());
                list.add(t);
            }
            tag.put("Harvest", list);
            tag.putLong("HarvestLast", harvestLast);
        }
    }

    @Override
    public void load(CompoundTag tag) {
        boolean auraBefore = largestAuraRadius() > 0;
        super.load(tag);
        identity = new CompoundTag();
        TotemIdentity.copy(tag, identity);
        harvestQueue.clear();
        // read without the level: a block entity loaded with its chunk has none yet, and the queue was lost on every reload
        if (tag.contains("Harvest")) {
            for (net.minecraft.nbt.Tag raw : tag.getList("Harvest", net.minecraft.nbt.Tag.TAG_COMPOUND)) {
                CompoundTag t = (CompoundTag) raw;
                BlockState ore = net.minecraft.nbt.NbtUtils.readBlockState(net.minecraft.core.registries.BuiltInRegistries.BLOCK.asLookup(), t.getCompound("Ore"));
                if (!ore.isAir()) { // a block since removed from the game reads as air
                    harvestQueue.addLast(new HarvestEntry(BlockPos.of(t.getLong("Pos")), ore, t.getLong("At"))); // saved before "At": 0, grows at once
                }
            }
            harvestLast = tag.getLong("HarvestLast");
            harvestReady = !harvestQueue.isEmpty(); // until the first look says otherwise
        }
        harvestDrawSynced = tag.getInt("HarvestDraw"); // only in a sync to a client
        owner = TotemOwner.load(tag).orElse(null);
        look = com.mrgregles.bsp_core.looks.TotemLook.readFor(tag, owner == null ? null : owner.uuid());
        if (tag.contains("Shown")) { // only in a sync to a client
            CompoundTag shown = tag.getCompound("Shown");
            shownBody = shown.contains("Body") ? com.mrgregles.bsp_core.looks.TotemLook.load(shown.getCompound("Body")) : null;
            shownHat = com.mrgregles.bsp_core.looks.TotemHats.known(shown.getString("Hat")) ? shown.getString("Hat") : "";
        }
        ownedSince = tag.getLong(TotemOwner.TAG_OWNED_SINCE);
        if (tag.contains("CoatedLayers")) { // only in a sync to a client; a world load counts again at the first tick
            coatedLayers = tag.getInt("CoatedLayers");
        }
        if (tag.contains("ProtMode")) { // likewise: the server works it out again within a second
            protMode = tag.getInt("ProtMode");
            protRank = tag.getString("ProtRank");
            protHours = tag.getInt("ProtHours");
            protPlayed = tag.getLong("ProtPlayed");
        }
        if (tag.contains("RadMax")) {
            radOn = tag.getBoolean("RadOn");
            radMax = tag.getInt("RadMax");
            radBare = tag.getInt("RadBare");
            radSeen = tag.getInt("RadSeen");
            radLayers = tag.getInt("RadLayers");
        }
        access = TotemAccess.load(tag);
        ownerTeam = tag.hasUUID("OwnerTeam") ? tag.getUUID("OwnerTeam") : null;
        surcharge = tag.getInt("Surcharge");
        surchargeRate = tag.getLong("SurchargeRate");
        teammates.clear();
        if (tag.contains("Teammates")) {
            for (net.minecraft.nbt.Tag raw : tag.getList("Teammates", net.minecraft.nbt.Tag.TAG_INT_ARRAY)) {
                teammates.add(net.minecraft.nbt.NbtUtils.loadUUID(raw));
            }
        }
        allies.clear();
        for (net.minecraft.nbt.Tag raw : tag.getList("Allies", net.minecraft.nbt.Tag.TAG_COMPOUND)) {
            CompoundTag a = (CompoundTag) raw;
            if (a.hasUUID("Id")) {
                allies.put(a.getUUID("Id"), a.getInt("Perks"));
            }
        }
        if (!tag.getBoolean("CloakKept")) { // a sync that left the unchanged snapshot out keeps the one this client holds
            cloak = tag.contains("Cloak") && level != null ? CloakSnapshot.load(tag.getCompound("Cloak"), CloakSnapshot.blocks(level)) : null;
        }
        steal = StealState.load(tag);
        upgrades = TotemUpgrades.current(tag.getCompound(TotemUpgrades.TAG_UPGRADES).copy());
        tripRange = tag.contains("TripRange") ? tag.getInt("TripRange") : -1;
        tripSignal = tag.getBoolean("TripSignal");
        if (level != null && level.isClientSide && auraBefore != largestAuraRadius() > 0) {
            // the renderer draws an aura even with this block out of sight: the section must sort it into the other list
            net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(net.minecraftforge.api.distmarker.Dist.CLIENT,
                    () -> () -> com.mrgregles.bsp_core.client.RenderLists.recheck(worldPosition));
        }
    }

    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = super.getUpdateTag();
        saveAdditional(tag);
        // clients get what the totem shows, never the look itself (a look hidden while its owner has no dressing stays private)
        tag.remove(com.mrgregles.bsp_core.looks.TotemLook.TAG);
        // nor Harvest's queue (up to 256 ores): only the draw it takes now, which the totem screen subtracts
        tag.remove("Harvest");
        tag.remove("HarvestLast");
        harvestDrawSent = harvestDraw();
        tag.putInt("HarvestDraw", harvestDrawSent);
        computeShown();
        CompoundTag shown = new CompoundTag();
        if (shownBody != null) {
            shown.put("Body", shownBody.save());
        }
        shown.putString("Hat", shownHat);
        tag.put("Shown", shown);
        tag.putInt("CoatedLayers", coatedLayers);
        tag.putInt("ProtMode", protMode);
        tag.putString("ProtRank", protRank);
        tag.putInt("ProtHours", protHours);
        tag.putLong("ProtPlayed", protPlayed);
        tag.putBoolean("RadOn", radOn);
        tag.putInt("RadMax", radMax);
        tag.putInt("RadBare", radBare);
        tag.putInt("RadSeen", radSeen);
        tag.putInt("RadLayers", radLayers);
        if (owner != null && level instanceof ServerLevel sl) {
            // the team surcharge's numbers come from the server: its config reaches clients only at login
            tag.putInt("Surcharge", TeamSurcharge.percent(sl.getServer(), owner.uuid(), owner.uuid()));
            tag.putLong("SurchargeRate", TeamSurcharge.perCopper());
        }
        if (owner != null && level instanceof ServerLevel sl && com.mrgregles.bsp_core.team.Teams.enabled()) {
            com.mrgregles.bsp_core.team.Team ownerTeam = com.mrgregles.bsp_core.team.Teams.teamOf(sl.getServer(), owner.uuid());
            if (ownerTeam != null) {
                tag.putUUID("OwnerTeam", ownerTeam.id); // which coins pay here for someone else (the coin stamp)
            }
            net.minecraft.nbt.ListTag mates = new net.minecraft.nbt.ListTag();
            for (UUID m : com.mrgregles.bsp_core.api.BspTeams.teammates(sl.getServer(), owner.uuid())) {
                mates.add(net.minecraft.nbt.NbtUtils.createUUID(m));
            }
            tag.put("Teammates", mates);
        }
        if (owner != null && level instanceof ServerLevel sl && com.mrgregles.bsp_core.team.Alliances.enabled()) {
            net.minecraft.nbt.ListTag list = new net.minecraft.nbt.ListTag();
            for (UUID ally : com.mrgregles.bsp_core.team.Alliances.allies(sl.getServer(), owner.uuid())) {
                int perks = com.mrgregles.bsp_core.team.Alliances.perksFor(sl.getServer(), owner.uuid(), ally);
                if (perks != 0) {
                    CompoundTag a = new CompoundTag();
                    a.putUUID("Id", ally);
                    a.putInt("Perks", perks);
                    list.add(a);
                }
            }
            if (!list.isEmpty()) {
                tag.put("Allies", list);
            }
        }
        // An unclaimed totem with no upgrades and no steal writes nothing, and Minecraft drops update
        // packets whose tag is empty. Without this marker the client would never learn that the owner,
        // steal or upgrades were cleared.
        tag.putBoolean("Synced", true);
        return tag;
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
