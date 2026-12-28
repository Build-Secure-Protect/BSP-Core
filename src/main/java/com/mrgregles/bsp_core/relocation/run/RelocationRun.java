package com.mrgregles.bsp_core.relocation.run;

import com.mrgregles.bsp_core.BSPConfig;
import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.admin.Admins;
import com.mrgregles.bsp_core.api.BspTeams;
import com.mrgregles.bsp_core.api.BspTotems;
import com.mrgregles.bsp_core.relocation.BlockMover;
import com.mrgregles.bsp_core.relocation.Box;
import com.mrgregles.bsp_core.relocation.ChunkHold;
import com.mrgregles.bsp_core.relocation.compat.BspCoreHandler;
import com.mrgregles.bsp_core.relocation.landing.BeaconLedger;
import com.mrgregles.bsp_core.relocation.landing.LandingBeaconBlock;
import com.mrgregles.bsp_core.relocation.landing.LandingCheck;
import com.mrgregles.bsp_core.relocation.landing.LandingChecks;
import com.mrgregles.bsp_core.relocation.machine.CoreStructure;
import com.mrgregles.bsp_core.relocation.machine.CoreStructures;
import com.mrgregles.bsp_core.relocation.machine.EnergyCellBlockEntity;
import com.mrgregles.bsp_core.relocation.machine.PartKind;
import com.mrgregles.bsp_core.relocation.machine.PlasmaReservoirBlockEntity;
import com.mrgregles.bsp_core.relocation.machine.RelocationCoreBlock;
import com.mrgregles.bsp_core.relocation.machine.RelocationCoreBlockEntity;
import com.mrgregles.bsp_core.relocation.machine.UpgradeChipItem;
import com.mrgregles.bsp_core.relocation.region.Region;
import com.mrgregles.bsp_core.relocation.region.RegionCheck;
import com.mrgregles.bsp_core.relocation.region.RegionCount;
import com.mrgregles.bsp_core.relocation.region.RegionCounts;
import com.mrgregles.bsp_core.relocation.region.Shape;
import com.mrgregles.bsp_core.totem.TotemAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Vec3i;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.ForgeCapabilities;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * One core's jump (RL-9): IDLE, then CHECKING (its landing, RL-8), CHARGING (costs paid, chunks held, watched every second), MOVING
 * (RL-1's engine), and back to IDLE with the cooldown set. A cancel gives half the energy and plasma back (Q34); when pylons fell
 * below need it also breaks blocks in the region (Q31, Q32, Q69); a beacon gone, a steal starting, a landing no longer clear or
 * allowed, or a trigger's signal lost cancel with no damage (Q42, Q49, Q56).
 */
public final class RelocationRun {
    public enum State { IDLE, CHECKING, CHARGING, MOVING }

    /** Why a start was refused or a charge stopped, with a number where one helps (shortfall, seconds, problem count). */
    public enum Why { NOT_HERE, NOT_ALLOWED, COOLDOWN, BUSY, NO_TARGET, REGION, ENERGY, PLASMA, ANCHORS, LANDING,
        PYLONS, BEACON_GONE, STEAL, SIGNAL_LOST, CANCELLED, ENGINE, BACKUP }

    /** {@code detail}: what stopped it, a sentence of the move engine's or a mod's; empty when {@code why} says it all. */
    public record Reason(Why why, long value, String detail) {
        public Reason(Why why, long value) {
            this(why, value, "");
        }
    }

    public final ServerLevel level;
    public final BlockPos core;
    private State state = State.IDLE;
    @Nullable
    private GlobalPos beacon;
    @Nullable
    private LandingCheck check, recheck;
    private boolean byTrigger;
    private int ticks, total;
    private long paidFE, paidMB, counted;
    /** What really left the cells and reservoirs for it (a far one gives twice what counts): what a cancel or a restart gives back from. */
    private long takenFE, takenMB;
    /** What the last stop gave back, and of how much that was paid. */
    public record Back(long fe, long ofFE, long mb, long ofMB) {}
    @Nullable
    private Back back;
    /** The game time of the last start that got as far as its checks: at most one a second from a player or a trigger (review A5.4). */
    private long triedAt = Long.MIN_VALUE;
    public static final int WALK_WAIT = 200;
    private int waited;
    /** How long a jump that is due waits for its landing's chunks to be in, before it is called off. */
    private static final int LOAD_WAIT = 600;
    private int loadWaited;
    @Nullable
    private ChunkHold hold, landingHold;
    /** The charge's boss bar, for the team within {@link #NEAR} blocks of either place (Q55; RL-12). */
    @Nullable
    private net.minecraft.server.level.ServerBossEvent bar;
    /** The boss bar and the 10-second warning reach this far from the region or the landing; the motes are sent this far times 2. */
    public static final int NEAR = 64;
    @Nullable
    private Reason last;
    private final List<BlockPos> broken = new ArrayList<>();

    RelocationRun(ServerLevel level, BlockPos core) {
        this.level = level;
        this.core = core.immutable();
    }

    public State state() {
        return state;
    }

    /** Why the last start was refused or the last charge stopped (null after a jump). */
    @Nullable
    public Reason last() {
        return last;
    }

    /** How far the charge has got, 0 to 1. */
    public double progress() {
        return total <= 0 ? 0 : Math.min(1, ticks / (double) total);
    }

    public int ticksLeft() {
        return Math.max(0, total - ticks);
    }

    public long paidEnergy() {
        return paidFE;
    }

    public long paidPlasma() {
        return paidMB;
    }

    /** Blocks broken by the last cancel's damage. */
    public List<BlockPos> broken() {
        return broken;
    }

    @Nullable
    private RelocationCoreBlockEntity be() {
        return level.getBlockEntity(core) instanceof RelocationCoreBlockEntity b ? b : null;
    }

    /** Q57: the core's owner, teammates with Machines access on one of the owner's placed totems, admins (a core with no owner: admins, until a player takes it, {@link com.mrgregles.bsp_core.relocation.machine.RelocationCoreBlock}). */
    public static boolean mayOperate(MinecraftServer server, ServerPlayer player, @Nullable UUID owner) {
        if (Admins.isAdmin(player) || owner != null && owner.equals(player.getUUID())) {
            return true;
        }
        if (owner == null || !BspTeams.sameTeam(server, owner, player.getUUID())) {
            return false;
        }
        for (GlobalPos where : BspTotems.placed(server, owner)) {
            var totem = BspTotems.totemAt(server, where);
            if (totem.isPresent()) {
                for (TotemAccess a : totem.get().access()) {
                    if (a.id().equals(player.getUUID()) && a.has(TotemAccess.MACHINES)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** Q58: worlds where totems may stand, and not on a server in {@code relocation.disabledServers}. */
    public static boolean worksHere(ServerLevel level) {
        String id = BSPConfig.getOr(BSPConfig.STORAGE_SERVER_ID, "");
        return BSPConfig.isDimensionAllowed(level.dimension().location()) && !BSPConfig.getOr(BSPConfig.RELOCATION_DISABLED_SERVERS, List.<String>of()).contains(id);
    }

    private Reason refuse(Why w, long v) {
        last = new Reason(w, v);
        back = null; // an earlier try's figures
        return last;
    }

    /**
     * Starts a jump to {@code to} for {@code player} (null: a trigger). Returns a refusal, or null when the landing check has begun;
     * the charge then starts by itself if the landing passes ({@link #last()} says why not).
     */
    @Nullable
    Reason start(@Nullable ServerPlayer player, @Nullable GlobalPos to) {
        RelocationCoreBlockEntity be = be();
        if (be == null || state != State.IDLE) {
            return refuse(Why.BUSY, 0);
        }
        if (!worksHere(level)) {
            return refuse(Why.NOT_HERE, 0);
        }
        if (player != null && !mayOperate(level.getServer(), player, be.owner())) {
            return refuse(Why.NOT_ALLOWED, 0);
        }
        long now = level.getGameTime();
        long until = RelocationOwners.cooldownUntil(level.getServer(), be); // RL-16 S8: kept per owner, not only in the core
        if (until > now) {
            return refuse(Why.COOLDOWN, (until - now + 19) / 20);
        }
        if (to == null) {
            return refuse(Why.NO_TARGET, 0);
        }
        triedAt = now;
        waited = 0;
        Reason r = afford(be, to);
        if (r != null) {
            return r;
        }
        beacon = to;
        byTrigger = player == null;
        check = LandingChecks.start(level, core, to);
        state = State.CHECKING;
        last = null;
        back = null;
        return null;
    }

    /** Whether a start was tried here in the last second: the next one has to wait (each reads the region and the landing). */
    public boolean triedLately() {
        long now = level.getGameTime();
        return triedAt != Long.MIN_VALUE && now >= triedAt && now - triedAt < 20;
    }

    /** The region's own checks and the costs, before anything is paid. */
    @Nullable
    private Reason afford(RelocationCoreBlockEntity be, GlobalPos to) {
        List<RegionCheck.Problem> problems = RegionCheck.check(level, core);
        if (!problems.isEmpty()) {
            return refuse(Why.REGION, problems.size());
        }
        CoreStructure s = CoreStructures.get(level, core);
        RegionCount c = RegionCounts.get(level, core);
        counted = c.count();
        boolean other = !to.dimension().equals(level.dimension());
        long fe = Costs.energy(counted, other), mb = Costs.plasma(counted, other);
        if (s.energy(level) < fe) {
            return refuse(Why.ENERGY, fe - s.energy(level));
        }
        if (s.plasma(level) < mb) {
            return refuse(Why.PLASMA, mb - s.plasma(level));
        }
        int need = Costs.anchors(counted);
        if (s.anchors(level) < need) {
            return refuse(Why.ANCHORS, (long) Math.ceil(need - s.anchors(level)));
        }
        // RL-16 S4: what the move engine itself would refuse is refused before anything is paid
        ServerLevel toLevel = level.getServer().getLevel(to.dimension());
        String no = toLevel == null ? null : BlockMover.refusal(level, regionBox(), toLevel, to.pos().subtract(core),
                new com.mrgregles.bsp_core.relocation.Mask(be.region(), core, be.facing()));
        if (no != null) {
            refuse(Why.ENGINE, 0);
            last = new Reason(Why.ENGINE, 0, no);
            return last;
        }
        return null;
    }

    void tick() {
        if ((state == State.CHECKING || state == State.CHARGING) && be() == null) {
            // RL-16 S1: the core was broken, blown up or carried off mid-charge: the charge ends (what is left of the machine gets nothing back)
            cancel(new Reason(Why.CANCELLED, 0), false, null);
            return;
        }
        switch (state) {
            case CHECKING -> {
                if (check == null || !check.done() || walking()) {
                    return;
                }
                waited = 0;
                if (!check.problems().isEmpty()) {
                    refuse(Why.LANDING, check.problems().size());
                    state = State.IDLE;
                    return;
                }
                RelocationCoreBlockEntity be = be();
                if (be == null || afford(be, beacon) != null) {
                    state = State.IDLE;
                    return;
                }
                CoreStructure s = CoreStructures.get(level, core);
                boolean other = !beacon.dimension().equals(level.dimension());
                takenFE = takenMB = 0;
                paidFE = takeEnergy(s, Costs.energy(counted, other));
                paidMB = takePlasma(s, Costs.plasma(counted, other));
                be.paidFE = takenFE;
                be.paidMB = takenMB;
                be.setChanged();
                total = (int) Math.ceil(Costs.chargeSeconds(counted, s.coils(level), s.mirrored(level)) * 20);
                ticks = 0;
                hold = new ChunkHold(level);
                hold.add(regionBox());
                be.showRun("CHARGING", level.getGameTime() + total, total);
                bar = new net.minecraft.server.level.ServerBossEvent(barName(), net.minecraft.world.BossEvent.BossBarColor.PURPLE,
                        net.minecraft.world.BossEvent.BossBarOverlay.PROGRESS);
                bar.setProgress(0);
                shimmer(true);
                ServerLevel landingLevel = level.getServer().getLevel(beacon.dimension());
                landingHold = new ChunkHold(landingLevel == null ? level : landingLevel);
                landingHold.add(check.landingBox());
                loadWaited = 0;
                state = State.CHARGING;
            }
            case CHARGING -> {
                ticks++;
                effects();
                if (ticks % 20 == 0 && watch()) {
                    return;
                }
                if (ticks >= total && !walking() && !landingLoads()) {
                    jump();
                }
            }
            default -> {
            }
        }
    }

    /**
     * RL-A9h: whether the machine is being walked again (a part placed or broken beside it a moment ago): a start or a jump waits for the
     * walk, up to {@link #WALK_WAIT} ticks, instead of ending over it.
     */
    private boolean walking() {
        return CoreStructures.get(level, core) == null && ++waited <= WALK_WAIT;
    }

    /**
     * Whether the landing's chunks are not all in yet though the charge is over (a short charge on a busy server): the jump waits for
     * them, up to {@link #LOAD_WAIT} ticks, as its last look at the landing would call it off for no reason a player could see.
     */
    private boolean landingLoads() {
        return landingHold != null && !landingHold.ready() && ++loadWaited <= LOAD_WAIT;
    }

    /** The boss bar's words: the phase (Charging, Anchoring, Jumping, as the screen's bar) and the time left. */
    private net.minecraft.network.chat.Component barName() {
        double p = progress();
        int s = (ticksLeft() + 19) / 20;
        String phase = p < .5 ? "charging" : p < .85 ? "anchoring" : "jumping";
        return net.minecraft.network.chat.Component.translatable("bossbar.bsp_core.relocation." + phase, (s / 60) + ":" + String.format(java.util.Locale.ROOT, "%02d", s % 60));
    }

    /** Who sees the charge's boss bar (Q55): the core's owner and their team, within {@link #NEAR} blocks of the region or the landing. */
    public static List<ServerPlayer> barViewers(MinecraftServer server, @Nullable UUID owner, List<ServerPlayer> players, Box from, @Nullable Box landing) {
        List<ServerPlayer> out = new ArrayList<>();
        for (ServerPlayer p : players) {
            boolean team = owner != null && (owner.equals(p.getUUID()) || BspTeams.sameTeam(server, owner, p.getUUID()));
            if (team && near(p, from, landing)) {
                out.add(p);
            }
        }
        return out;
    }

    private static boolean near(ServerPlayer p, Box from, @Nullable Box landing) {
        return (p.level().dimension().equals(from.dimension()) && gap(from, p.blockPosition()) <= NEAR)
                || (landing != null && p.level().dimension().equals(landing.dimension()) && gap(landing, p.blockPosition()) <= NEAR);
    }

    /** Each tick of a charge: the bar's progress; each second its words and who sees it; a hum rising in pitch; the warning at 10 s. */
    private void effects() {
        if (bar != null) {
            bar.setProgress((float) progress());
        }
        if (ticks % 20 == 0 && bar != null) {
            bar.setName(barName());
            RelocationCoreBlockEntity be = be();
            List<ServerPlayer> all = level.getServer().getPlayerList().getPlayers();
            List<ServerPlayer> see = barViewers(level.getServer(), be == null ? null : be.owner(), all, regionBox(), check == null ? null : check.landingBox());
            for (ServerPlayer p : List.copyOf(bar.getPlayers())) {
                if (!see.contains(p)) {
                    bar.removePlayer(p);
                }
            }
            see.forEach(bar::addPlayer);
        }
        if (ticks % 40 == 0) {
            level.playSound(null, core, net.minecraft.sounds.SoundEvents.BEACON_AMBIENT, net.minecraft.sounds.SoundSource.BLOCKS, 2f, (float) (.5 + 1.5 * progress()));
        }
        if (ticksLeft() == 200) {
            Box from = regionBox(), land = check == null ? null : check.landingBox();
            for (ServerPlayer p : level.getServer().getPlayerList().getPlayers()) {
                if (near(p, from, land)) {
                    p.sendSystemMessage(net.minecraft.network.chat.Component.translatable("message.bsp_core.relocation.ten_seconds").withStyle(net.minecraft.ChatFormatting.LIGHT_PURPLE));
                }
            }
        }
    }

    /** Starts or stops the motes on the clients of everyone within twice {@link #NEAR} blocks of the region (RL-12). */
    private void shimmer(boolean on) {
        RelocationCoreBlockEntity be = be();
        if (be == null) {
            return;
        }
        var packet = new com.mrgregles.bsp_core.network.RelocationShimmerPacket(level.dimension().location().toString(), core, be.facing().getName(),
                be.region().save(), level.getGameTime() + ticksLeft(), total, on);
        Box from = regionBox();
        for (ServerPlayer p : level.players()) {
            if (gap(from, p.blockPosition()) <= NEAR * 2) {
                com.mrgregles.bsp_core.network.BSPNetwork.sendTo(p, packet);
            }
        }
    }

    /** The charge's sights end: bar gone, motes stopped, the screen back to its idle look. */
    private void endEffects(String screen) {
        if (bar != null) {
            bar.removeAllPlayers();
            bar = null;
        }
        if (state == State.CHARGING) {
            shimmer(false);
        }
        RelocationCoreBlockEntity be = be();
        if (be != null) {
            be.showRun(screen, 0, 0);
        }
    }

    private Box regionBox() {
        RelocationCoreBlockEntity be = be();
        if (be == null) {
            return new Box(level.dimension(), core, core); // only while the run winds down: the core is gone
        }
        Region r = be.region();
        BlockPos[] b = r.bounds(core, be.facing());
        return new Box(level.dimension(), b[0], b[1]);
    }

    /** The checks once a second while charging; returns whether the charge stopped. */
    private boolean watch() {
        RegionCount c = RegionCounts.get(level, core);
        if (c == null || !c.complete() || !c.pylonsOk()) {
            cancel(new Reason(Why.PYLONS, c == null ? 0 : Math.max(0, -c.canLose())), true, RandomSource.create());
            return true;
        }
        ServerLevel to = level.getServer().getLevel(beacon.dimension());
        if (to == null || BeaconLedger.get(level.getServer()).at(beacon) == null || !(to.getBlockState(beacon.pos()).getBlock() instanceof LandingBeaconBlock)) {
            cancel(new Reason(Why.BEACON_GONE, 0), false, null);
            return true;
        }
        Box from = regionBox(), land = check.landingBox();
        for (BspTotems.StealAnywhere st : BspTotems.stealsAnywhere(level.getServer())) {
            if (st.local() && ((st.dimension().equals(from.dimension()) && gap(from, st.pos()) <= BspCoreHandler.STEAL_DISTANCE)
                    || (st.dimension().equals(land.dimension()) && gap(land, st.pos()) <= BspCoreHandler.STEAL_DISTANCE))) {
                cancel(new Reason(Why.STEAL, 0), false, null);
                return true;
            }
        }
        // Q42: the landing must stay clear and allowed: checked again every 10 seconds
        if (recheck != null && recheck.done()) {
            if (!recheck.problems().isEmpty()) {
                cancel(new Reason(Why.LANDING, recheck.problems().size()), false, null);
                return true;
            }
            recheck = null;
        }
        if (recheck == null && ticks % 200 == 0) {
            recheck = LandingChecks.start(level, core, beacon);
        }
        return false;
    }

    private static double gap(Box b, BlockPos p) {
        double dx = Math.max(0, Math.max(b.min().getX() - p.getX(), p.getX() - b.max().getX()));
        double dy = Math.max(0, Math.max(b.min().getY() - p.getY(), p.getY() - b.max().getY()));
        double dz = Math.max(0, Math.max(b.min().getZ() - p.getZ(), p.getZ() - b.max().getZ()));
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /** Takes {@code fe} from the core's cells (a far cell's FE counts half, so twice as much leaves it); returns what was taken. */
    private long takeEnergy(CoreStructure s, long fe) {
        long left = fe;
        for (BlockPos p : s.parts(level, PartKind.CELL)) {
            if (left <= 0) {
                break;
            }
            if (level.getBlockEntity(p) instanceof EnergyCellBlockEntity cell) {
                double w = s.weight(p);
                long want = (long) Math.ceil(left / w);
                int out = cell.extractEnergy((int) Math.min(Integer.MAX_VALUE, want), false);
                takenFE += out;
                left -= (long) (out * w);
            }
        }
        return fe - Math.max(0, left);
    }

    private long takePlasma(CoreStructure s, long mb) {
        long left = mb;
        for (BlockPos p : s.parts(level, PartKind.RESERVOIR)) {
            if (left <= 0) {
                break;
            }
            if (level.getBlockEntity(p) instanceof PlasmaReservoirBlockEntity r) {
                double w = s.weight(p);
                int out = r.drain((int) Math.min(Integer.MAX_VALUE, (long) Math.ceil(left / w)));
                takenMB += out;
                left -= (long) (out * w);
            }
        }
        return mb - Math.max(0, left);
    }

    /** What the last stop gave back; null when nothing was paid, or a new try has begun. */
    @Nullable
    public Back back() {
        return back;
    }

    /** Gives back {@code fe} and {@code mb}, of what was paid, to the core's cells and reservoirs, as far as they have room; {@link #back()} says how much that was. */
    private void refund(long fe, long mb, long paidFE, long paidMB) {
        CoreStructure s = CoreStructures.last(level, core);
        long wantFE = fe, wantMB = mb;
        back = paidFE > 0 || paidMB > 0 ? new Back(0, paidFE, 0, paidMB) : null;
        if (s == null) {
            return;
        }
        for (BlockPos p : s.parts(level, PartKind.CELL)) {
            if (fe > 0 && level.getBlockEntity(p) instanceof EnergyCellBlockEntity cell) {
                fe -= cell.receiveEnergy((int) Math.min(Integer.MAX_VALUE, fe), false);
            }
        }
        for (BlockPos p : s.parts(level, PartKind.RESERVOIR)) {
            if (mb > 0 && level.getBlockEntity(p) instanceof PlasmaReservoirBlockEntity r) {
                mb -= r.fill((int) Math.min(Integer.MAX_VALUE, mb));
            }
        }
        if (back != null) {
            back = new Back(wantFE - fe, paidFE, wantMB - mb, paidMB);
        }
    }

    /** Stops a check or a charge: half the energy and plasma back (Q34); with {@code damage}, blocks break (Q31). */
    void cancel(Reason why, boolean damage, @Nullable RandomSource random) {
        endEffects("IDLE");
        if (state == State.CHARGING) {
            refund(takenFE / 2, takenMB / 2, takenFE, takenMB);
            broken.clear();
            if (damage) {
                CoreStructure s = CoreStructures.last(level, core);
                int dampener = s == null ? 0 : s.highestTier(level, UpgradeChipItem.Family.SHOCK);
                boolean four = s != null && s.anchorsAllSides(level);
                breakBlocks(Costs.damage(counted, progress(), dampener, four), random == null ? RandomSource.create() : random);
            }
        }
        if (hold != null) {
            hold.release();
            hold = null;
        }
        if (landingHold != null) {
            landingHold.release();
            landingHold = null;
        }
        state = State.IDLE;
        paidFE = paidMB = takenFE = takenMB = 0;
        clearPaid();
        last = why;
    }

    private void clearPaid() {
        RelocationCoreBlockEntity be = be();
        if (be != null && (be.paidFE != 0 || be.paidMB != 0)) {
            be.paidFE = be.paidMB = 0;
            be.setChanged();
        }
    }

    /** After a restart cut a charge short: everything it paid goes back. */
    void refundAfterRestart() {
        RelocationCoreBlockEntity be = be();
        if (state == State.IDLE && be != null && (be.paidFE > 0 || be.paidMB > 0) && CoreStructures.get(level, core) != null
                && !CoreStructures.get(level, core).partial()) { // RL-A9h: into every cell of the machine, once its chunks are loaded
            refund(be.paidFE, be.paidMB, be.paidFE, be.paidMB);
            clearPaid();
        }
    }

    /**
     * Breaks {@code n} blocks picked at random in the region, as if mined (drops, containers spill, Q32). A container is a quarter as
     * likely to be picked (Q69); a totem, the core and unbreakable blocks never are.
     */
    public void breakBlocks(int n, RandomSource random) {
        RelocationCoreBlockEntity be = be();
        if (be == null || n <= 0) {
            return;
        }
        Region r = be.region();
        int tries = n * 40;
        while (n > 0 && tries-- > 0) {
            int i = random.nextInt(r.nx()), k = random.nextInt(r.nz());
            int[] run = r.run(i, k);
            if (run == null) {
                continue;
            }
            BlockPos p = r.world(core, be.facing(), i, run[0] + random.nextInt(run[1] - run[0] + 1), k);
            BlockState s = level.getBlockState(p);
            if (s.isAir() || s.getBlock() instanceof RelocationCoreBlock || BspTotems.isTotem(s) || s.getDestroySpeed(level, p) < 0 || s.getBlock() instanceof net.minecraft.world.level.block.LiquidBlock) {
                continue;
            }
            BlockEntity e = level.getBlockEntity(p);
            if (e != null && (e instanceof net.minecraft.world.Container || e.getCapability(ForgeCapabilities.ITEM_HANDLER).isPresent()) && random.nextInt(4) != 0) {
                continue;
            }
            level.destroyBlock(p, true);
            broken.add(p.immutable());
            n--;
        }
    }

    /** The charge is done: take the beacon back into the core, and hand the region to the move engine (RL-1). */
    private void jump() {
        RelocationCoreBlockEntity be = be();
        ServerLevel to = level.getServer().getLevel(beacon.dimension());
        if (be == null || to == null) {
            cancel(new Reason(Why.ENGINE, 0), false, null);
            return;
        }
        // RL-16 S3: the region as it stands at the jump: still allowed, and what was added during the charge is paid for
        List<RegionCheck.Problem> nowProblems = RegionCheck.check(level, core);
        if (!nowProblems.isEmpty()) {
            cancel(new Reason(Why.REGION, nowProblems.size()), false, null);
            return;
        }
        RegionCount nowCount = RegionCounts.get(level, core);
        CoreStructure machine = CoreStructures.get(level, core);
        if (nowCount == null || machine == null) {
            cancel(new Reason(Why.REGION, 1), false, null);
            return;
        }
        if (nowCount.count() > counted) {
            boolean other = !beacon.dimension().equals(level.dimension());
            long fe = Costs.energy(nowCount.count() - counted, other), mb = Costs.plasma(nowCount.count() - counted, other);
            if (machine.energy(level) < fe) {
                cancel(new Reason(Why.ENERGY, fe - machine.energy(level)), false, null);
                return;
            }
            if (machine.plasma(level) < mb) {
                cancel(new Reason(Why.PLASMA, mb - machine.plasma(level)), false, null);
                return;
            }
            if (machine.anchors(level) < Costs.anchors(nowCount.count())) {
                cancel(new Reason(Why.ANCHORS, (long) Math.ceil(Costs.anchors(nowCount.count()) - machine.anchors(level))), false, null);
                return;
            }
            paidFE += takeEnergy(machine, fe);
            paidMB += takePlasma(machine, mb);
            counted = nowCount.count();
        }
        // RL-16 S6: the landing checked once more as the jump happens (a charge holds its chunks, so this runs at once)
        LandingCheck last = LandingChecks.start(level, core, beacon);
        if (last != null) {
            last.finishNow();
        }
        if (last == null || !last.done() || !last.problems().isEmpty()) {
            cancel(new Reason(Why.LANDING, last == null ? 1 : Math.max(1, last.problems().size())), false, null);
            return;
        }
        Box from = regionBox();
        Vec3i offset = beacon.pos().subtract(core);
        BlockState beaconState = to.getBlockState(beacon.pos());
        String beaconName = "";
        UUID beaconPlacer = be.owner();
        if (to.getBlockEntity(beacon.pos()) instanceof com.mrgregles.bsp_core.relocation.landing.LandingBeaconBlockEntity b) {
            beaconName = b.name();
            beaconPlacer = b.placer();
        }
        to.setBlock(beacon.pos(), Blocks.AIR.defaultBlockState(), 3);
        String no = BlockMover.refusal(level, from, to, offset, new com.mrgregles.bsp_core.relocation.Mask(be.region(), core, be.facing()));
        if (no != null) {
            putBeacon(to, beacon, beaconState, beaconName, beaconPlacer); // not the team's doing: the beacon goes back
            BSPCore.LOGGER.warn("Base Teleporter at {} could not jump: {}", core, no);
            cancel(new Reason(Why.ENGINE, 0, no), false, null); // RL-16 S4: half back, as any cancel (most refusals are caught before paying)
            return;
        }
        endEffects("MOVING");
        BeaconLedger.get(level.getServer()).remove(beacon.dimension(), beacon.pos());
        RelocationOwners.addHeld(level.getServer(), be);
        var uncool = RelocationOwners.startCooldown(level.getServer(), be, level.getGameTime() + BSPConfig.getOr(BSPConfig.RELOCATION_COOLDOWN_MINUTES, 30) * 60L * 20L, check.landingBox());
        be.paidFE = be.paidMB = 0;
        be.setChanged();
        if (hold != null) {
            hold.release();
            hold = null;
        }
        if (landingHold != null) {
            landingHold.release();
            landingHold = null;
        }
        state = State.MOVING;
        last = null;
        // only the cells inside the region's shape go (RL-9b); the landing may be in another world
        com.mrgregles.bsp_core.relocation.Mask mask = new com.mrgregles.bsp_core.relocation.Mask(be.region(), core, be.facing());
        // the Allegiance Filter (Q48): with one in a bay, only the owner, the team and the team's pets go
        UUID allegiance = machine != null && machine.bays(level, UpgradeChipItem.Family.ALLEGIANCE) > 0 ? be.owner() : null;
        BlockPos land = beacon.pos();
        GlobalPos target = beacon;
        String name = beaconName;
        UUID placer = beaconPlacer;
        long fe = takenFE, mb = takenMB;
        BlockMover.start(level, from, to, offset, mask, allegiance, BSPConfig.getOr(BSPConfig.RELOCATION_BLOCKS_PER_TICK, 8192), "core " + core.toShortString(),
                m -> {
                    state = State.IDLE;
                    if (m.phase() == BlockMover.Phase.DONE) {
                        arrive(to, land, m.to);
                        if (to.getBlockEntity(land) instanceof RelocationCoreBlockEntity landed) {
                            landed.setMoveErrors(m.handlerErrors(), m.id); // the base is there, but what a mod keeps may not have followed: its screen says so
                        }
                    } else if (m.phase() == BlockMover.Phase.FAILED && !m.waitsForRestore()) {
                        // FR-1: nothing moved (no good backup, chunks that did not load, a refusal as it read the base): as if it never began
                        RelocationCoreBlockEntity still = be();
                        uncool.accept(still);
                        if (to.getBlockState(land).canBeReplaced()) {
                            if (still != null) {
                                RelocationOwners.takeHeld(level.getServer(), still);
                            }
                            putBeacon(to, target, beaconState, name, placer);
                        }
                        if (still != null) {
                            still.paidFE = fe;
                            still.paidMB = mb;
                            still.setChanged();
                            refundAfterRestart(); // all of it; now, or once the machine's chunks are there
                        }
                        this.last = new Reason(m.backupFailed() ? Why.BACKUP : Why.ENGINE, 0, m.refusal() == null ? "" : m.refusal());
                    }
                }).owner(be.owner());
    }

    /** Puts a Landing Beacon a jump took back, with its name and its place in the list. */
    private void putBeacon(ServerLevel to, GlobalPos at, BlockState state, String name, @Nullable UUID placer) {
        to.setBlock(at.pos(), state, 3);
        if (placer != null && to.getBlockEntity(at.pos()) instanceof com.mrgregles.bsp_core.relocation.landing.LandingBeaconBlockEntity b) {
            b.set(name, placer);
            BeaconLedger.get(level.getServer()).put(at.dimension(), at.pos(), name, placer);
        }
    }

    /** Ends a charge now, as if its time had run out (GameTests; an admin's test of a machine). */
    public void fastForward() {
        if (state == State.CHARGING) {
            ticks = Math.max(ticks, total - 1);
        }
    }

    /** The arrival flash (RL-12): a burst of light and sparks over the landing, and a boom everyone near hears. */
    private static void arrive(ServerLevel to, BlockPos core, Box landing) {
        var c = core.getCenter();
        to.sendParticles(net.minecraft.core.particles.ParticleTypes.FLASH, c.x, c.y + 1, c.z, 1, 0, 0, 0, 0);
        var aabb = landing.aabb();
        to.sendParticles(net.minecraft.core.particles.ParticleTypes.END_ROD, aabb.getCenter().x, aabb.getCenter().y, aabb.getCenter().z, 200,
                aabb.getXsize() / 3, aabb.getYsize() / 3, aabb.getZsize() / 3, .05);
        to.playSound(null, core, net.minecraft.sounds.SoundEvents.BEACON_ACTIVATE, net.minecraft.sounds.SoundSource.BLOCKS, 4f, 1.2f);
        to.playSound(null, core, net.minecraft.sounds.SoundEvents.ENDERMAN_TELEPORT, net.minecraft.sounds.SoundSource.BLOCKS, 4f, .6f);
    }

    boolean byTrigger() {
        return byTrigger;
    }
}
