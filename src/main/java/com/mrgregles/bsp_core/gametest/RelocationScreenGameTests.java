package com.mrgregles.bsp_core.gametest;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.registry.ModBlocks;
import com.mrgregles.bsp_core.relocation.landing.BeaconLedger;
import com.mrgregles.bsp_core.relocation.landing.LandingBeaconBlockEntity;
import com.mrgregles.bsp_core.relocation.machine.RelocationCoreBlock;
import com.mrgregles.bsp_core.relocation.machine.RelocationCoreBlockEntity;
import com.mrgregles.bsp_core.relocation.region.Region;
import com.mrgregles.bsp_core.relocation.region.Shape;
import com.mrgregles.bsp_core.relocation.run.RelocationRun;
import com.mrgregles.bsp_core.relocation.screen.CoreActions;
import com.mrgregles.bsp_core.relocation.screen.CoreView;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/**
 * GameTests for the core's screen on the server side (RL-11): what the view reports, and that its actions (shape, size, offset, the
 * beacon, trigger settings, taking a held beacon back) work for the core's owner close by and for nobody else or from afar (Q57).
 */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class RelocationScreenGameTests {
    private static final String EMPTY = "empty";
    private static final String BATCH = "relocation_screen";
    private static final BlockPos CORE = new BlockPos(2, 2, 2), BEACON = new BlockPos(8, 2, 2);

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new GameTestAssertException(what);
        }
    }

    private static RelocationCoreBlockEntity core(GameTestHelper h, ServerPlayer owner) {
        RelocationTestTeams.madeLand(h);
        RelocationTestTeams.clearLeftoverTotems(h);
        var state = ModBlocks.RELOCATION_CORE.get().defaultBlockState().setValue(RelocationCoreBlock.FACING, Direction.NORTH);
        h.setBlock(CORE, state.setValue(RelocationCoreBlock.HALF, DoubleBlockHalf.LOWER));
        h.setBlock(CORE.above(), state.setValue(RelocationCoreBlock.HALF, DoubleBlockHalf.UPPER));
        RelocationCoreBlockEntity be = (RelocationCoreBlockEntity) h.getBlockEntity(CORE);
        be.setOwner(owner.getUUID());
        be.setRegion(new Region(Shape.BOX, 3, 3, 3, 0, 1, 0));
        h.setBlock(BEACON, ModBlocks.LANDING_BEACON.get());
        ((LandingBeaconBlockEntity) h.getBlockEntity(BEACON)).set("Hill Fort", owner.getUUID());
        BeaconLedger.get(h.getLevel().getServer()).put(h.getLevel().dimension(), h.absolutePos(BEACON), "Hill Fort", owner.getUUID());
        owner.setPos(Vec3.atCenterOf(h.absolutePos(new BlockPos(2, 2, 5))));
        return be;
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 100)
    public static void relocation_the_screen_view_shows_the_machine(GameTestHelper h) {
        ServerPlayer owner = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        RelocationCoreBlockEntity be = core(h, owner);
        h.startSequence()
                .thenWaitUntil(() -> check(!CoreView.build(h.getLevel(), h.absolutePos(CORE)).getBoolean("Counting"), "counted"))
                .thenExecute(() -> {
                    CompoundTag v = CoreView.build(h.getLevel(), h.absolutePos(CORE));
                    check(Region.load(v.getCompound("Region")).equals(be.region()), "the region");
                    check(v.getLong("Counted") == 2, "the core's two blocks counted: " + v.getLong("Counted"));
                    check(v.getInt("Needed") == 4 && v.getInt("Standing") == 0, "4 pylons needed, none standing");
                    check(v.getList("Beacons", Tag.TAG_COMPOUND).size() == 1 && v.getInt("Target") == -1, "one beacon listed, none chosen");
                    check("IDLE".equals(v.getString("State")) && v.getInt("Range") == 500, "idle, 500 range");
                    check(v.getLong("FENeed") == 2_000, "2 blocks cost 2,000 FE");
                    BeaconLedger.get(h.getLevel().getServer()).remove(h.getLevel().dimension(), h.absolutePos(BEACON));
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 60)
    public static void relocation_the_screen_acts_for_the_team_only(GameTestHelper h) {
        ServerPlayer owner = MockPlayers.serverPlayer(h, GameType.SURVIVAL), stranger = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        RelocationCoreBlockEntity be = core(h, owner);
        BlockPos c = h.absolutePos(CORE);
        stranger.setPos(owner.position());
        check(CoreActions.may(owner, c) && !CoreActions.may(stranger, c), "the owner may, a stranger may not");
        CoreActions.apply(stranger, c, CoreActions.Action.SHAPE, Shape.SPHERE.ordinal(), 0);
        check(be.region().shape() == Shape.BOX, "a stranger's change is ignored");
        CoreActions.apply(owner, c, CoreActions.Action.SHAPE, Shape.SPHERE.ordinal(), 0);
        CoreActions.apply(owner, c, CoreActions.Action.SIZE, 0, 2);
        CoreActions.apply(owner, c, CoreActions.Action.OFFSET, 1, -1);
        check(be.region().shape() == Shape.SPHERE && be.region().a() == 5 && be.region().up() == 0, "shape, size and offset changed: " + be.region());
        CoreActions.apply(owner, c, CoreActions.Action.TARGET, 0, 0);
        check(be.target != null && be.target.pos().equals(h.absolutePos(BEACON)), "the beacon chosen");
        CoreActions.apply(owner, c, CoreActions.Action.MODE, 1, 0); // LEVEL picked (a choice: picking it again keeps it)
        CoreActions.apply(owner, c, CoreActions.Action.MODE, 1, 0);
        CoreActions.apply(owner, c, CoreActions.Action.LEVEL, 0, 1);
        CoreActions.apply(owner, c, CoreActions.Action.ANY_ALL, 1, 0);
        CoreActions.apply(owner, c, CoreActions.Action.LOSS, 0, 0);
        check(be.levelMode && be.triggerLevel == 9 && be.allTriggers && be.cancelOnLoss, "trigger settings changed");
        be.beaconsHeld = 1;
        CoreActions.apply(owner, c, CoreActions.Action.TAKE_BEACON, 0, 0);
        check(be.beaconsHeld == 0 && owner.getInventory().countItem(ModBlocks.LANDING_BEACON.get().asItem()) == 1, "a held beacon handed back");
        owner.setPos(Vec3.atCenterOf(c.offset(20, 0, 0)));
        CoreActions.apply(owner, c, CoreActions.Action.MODE, 0, 0);
        check(be.levelMode, "not from 20 blocks away");
        BeaconLedger.get(h.getLevel().getServer()).remove(h.getLevel().dimension(), h.absolutePos(BEACON));
        h.succeed();
    }

    // ---- RL-A6d: who may open and operate the core, the action packet, one check a second, the U12 pick

    /** RL-A6d, Q57: right-clicking the core sends its screen to its owner; anyone else gets the "not yours" line and no view. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 40)
    public static void relocation_enemies_cannot_open_the_core(GameTestHelper h) {
        var owner = RelocationTestTeams.wired(h);
        var enemy = RelocationTestTeams.wired(h);
        core(h, owner.player());
        enemy.player().setPos(owner.player().position());
        BlockPos c = h.absolutePos(CORE);
        var state = h.getLevel().getBlockState(c);
        var hit = new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(c), Direction.SOUTH, c, false);
        owner.sent();
        enemy.sent();
        state.use(h.getLevel(), enemy.player(), net.minecraft.world.InteractionHand.MAIN_HAND, hit);
        var toEnemy = enemy.sent();
        check(toEnemy.stream().noneMatch(RelocationTestTeams::ours), "the enemy is sent no view: " + toEnemy);
        check(toEnemy.stream().anyMatch(x -> RelocationTestTeams.says(x, "message.bsp_core.relocation.not_yours")), "the enemy is told it is not theirs: " + toEnemy);
        state.use(h.getLevel(), owner.player(), net.minecraft.world.InteractionHand.MAIN_HAND, hit);
        var toOwner = owner.sent();
        check(toOwner.stream().anyMatch(RelocationTestTeams::ours), "the owner is sent the screen: " + toOwner);
        check(toOwner.stream().noneMatch(x -> RelocationTestTeams.says(x, "message.bsp_core.relocation.not_yours")), "and no refusal");
        BeaconLedger.get(h.getLevel().getServer()).remove(h.getLevel().dimension(), h.absolutePos(BEACON));
        h.succeed();
    }

    /** Owner, 2026-12-23: a core with no owner goes to the first player who right-clicks it, not to a machine's stand-in player nor while it is at work; one with an owner never. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 100)
    public static void relocation_a_core_with_no_owner_goes_to_whoever_takes_it(GameTestHelper h) {
        var first = RelocationTestTeams.wired(h);
        var second = RelocationTestTeams.wired(h);
        core(h, first.player());
        second.player().setPos(first.player().position());
        BlockPos c = h.absolutePos(CORE);
        RelocationCoreBlockEntity be = (RelocationCoreBlockEntity) h.getLevel().getBlockEntity(c);
        be.setOwner(null);
        var state = h.getLevel().getBlockState(c);
        var hit = new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(c), Direction.SOUTH, c, false);
        var machine = net.minecraftforge.common.util.FakePlayerFactory.getMinecraft(h.getLevel());
        machine.setPos(first.player().position());
        state.use(h.getLevel(), machine, net.minecraft.world.InteractionHand.MAIN_HAND, hit);
        check(be.owner() == null, "a machine's stand-in player takes nothing: " + be.owner());
        first.sent();
        second.sent();
        state.use(h.getLevel(), first.player(), net.minecraft.world.InteractionHand.MAIN_HAND, hit);
        check(first.player().getUUID().equals(be.owner()), "the first player owns it: " + be.owner());
        var told = first.sent();
        check(told.stream().anyMatch(x -> RelocationTestTeams.says(x, "message.bsp_core.relocation.taken")), "and is told so: " + told);
        check(told.stream().anyMatch(RelocationTestTeams::ours), "and gets the screen: " + told);
        state.use(h.getLevel(), second.player(), net.minecraft.world.InteractionHand.MAIN_HAND, hit);
        check(first.player().getUUID().equals(be.owner()), "the second player does not take it over: " + be.owner());
        BeaconLedger.get(h.getLevel().getServer()).remove(h.getLevel().dimension(), h.absolutePos(BEACON));
        h.succeed();
    }

    /** Runs an action packet from {@code player} as the network would (on the server thread); an exception fails the test. */
    private static void handle(ServerPlayer player, com.mrgregles.bsp_core.network.RelocationActionPacket msg) {
        try {
            var make = net.minecraftforge.network.NetworkEvent.Context.class.getDeclaredConstructor(net.minecraft.network.Connection.class,
                    net.minecraftforge.network.NetworkDirection.class, int.class);
            make.setAccessible(true);
            var ctx = make.newInstance(player.connection.connection, net.minecraftforge.network.NetworkDirection.PLAY_TO_SERVER, 0);
            com.mrgregles.bsp_core.network.RelocationActionPacket.handle(msg, () -> ctx);
        } catch (ReflectiveOperationException e) {
            throw new GameTestAssertException("the packet's context could not be made: " + e);
        } catch (RuntimeException e) {
            throw new GameTestAssertException("the packet " + msg + " threw " + e);
        }
    }

    /** RL-A6d, RL-11: the action packet is checked on the server: an action number out of range, a place not loaded, or a sender who may not operate does nothing. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 40)
    public static void relocation_the_action_packet_is_checked_before_it_acts(GameTestHelper h) {
        var owner = RelocationTestTeams.wired(h);
        var stranger = RelocationTestTeams.wired(h);
        RelocationCoreBlockEntity be = core(h, owner.player());
        stranger.player().setPos(owner.player().position());
        BlockPos c = h.absolutePos(CORE);
        int mode = CoreActions.Action.MODE.ordinal();
        owner.sent();
        handle(owner.player(), new com.mrgregles.bsp_core.network.RelocationActionPacket(c, -1, 1, 0));
        handle(owner.player(), new com.mrgregles.bsp_core.network.RelocationActionPacket(c, 99, 1, 0));
        check(!be.levelMode && owner.sent().stream().noneMatch(RelocationTestTeams::ours), "action numbers out of range do nothing");
        BlockPos far = c.offset(0, 0, -2_500_000);
        handle(owner.player(), new com.mrgregles.bsp_core.network.RelocationActionPacket(far, CoreActions.Action.REFRESH.ordinal(), 0, 0));
        check(h.getLevel().getChunkSource().getChunkNow(far.getX() >> 4, far.getZ() >> 4) == null, "a place not loaded is not loaded for a packet");
        check(owner.sent().stream().noneMatch(RelocationTestTeams::ours), "and no view comes back");
        stranger.sent();
        handle(stranger.player(), new com.mrgregles.bsp_core.network.RelocationActionPacket(c, mode, 1, 0));
        check(!be.levelMode, "a stranger's packet changes nothing");
        check(stranger.sent().stream().noneMatch(RelocationTestTeams::ours), "and sends the stranger no view of the core");
        handle(owner.player(), new com.mrgregles.bsp_core.network.RelocationActionPacket(c, mode, 1, 0));
        check(be.levelMode, "the owner's packet acts");
        check(owner.sent().stream().anyMatch(RelocationTestTeams::ours), "and the view comes back");
        BeaconLedger.get(h.getLevel().getServer()).remove(h.getLevel().dimension(), h.absolutePos(BEACON));
        h.succeed();
    }

    /** RL-A6d, RL-16 S14: CHECK and TARGET start at most one landing check a second per core. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 100)
    public static void relocation_a_core_checks_its_landing_at_most_once_a_second(GameTestHelper h) {
        ServerPlayer owner = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        RelocationCoreBlockEntity be = core(h, owner);
        BlockPos c = h.absolutePos(CORE);
        be.target = net.minecraft.core.GlobalPos.of(h.getLevel().dimension(), h.absolutePos(BEACON));
        com.mrgregles.bsp_core.relocation.landing.LandingCheck[] first = new com.mrgregles.bsp_core.relocation.landing.LandingCheck[1];
        h.startSequence()
                .thenExecute(() -> {
                    CoreActions.apply(owner, c, CoreActions.Action.CHECK, 0, 0);
                    first[0] = com.mrgregles.bsp_core.relocation.landing.LandingChecks.get(h.getLevel(), c);
                    check(first[0] != null, "the first check starts");
                    CoreActions.apply(owner, c, CoreActions.Action.CHECK, 0, 0);
                    CoreActions.apply(owner, c, CoreActions.Action.TARGET, 0, 0);
                    check(com.mrgregles.bsp_core.relocation.landing.LandingChecks.get(h.getLevel(), c) == first[0], "a second CHECK and a TARGET in the same second start none");
                })
                .thenIdle(10)
                .thenExecute(() -> {
                    CoreActions.apply(owner, c, CoreActions.Action.CHECK, 0, 0);
                    check(com.mrgregles.bsp_core.relocation.landing.LandingChecks.get(h.getLevel(), c) == first[0], "nor half a second later");
                })
                .thenIdle(11)
                .thenExecute(() -> {
                    CoreActions.apply(owner, c, CoreActions.Action.CHECK, 0, 0);
                    check(com.mrgregles.bsp_core.relocation.landing.LandingChecks.get(h.getLevel(), c) != first[0], "a second on, a new check starts");
                    BeaconLedger.get(h.getLevel().getServer()).remove(h.getLevel().dimension(), h.absolutePos(BEACON));
                })
                .thenSucceed();
    }

    /** RL-A6d, RL-16 U12: TARGET names the beacon by its place, so a list that changed since the screen looked still picks the right one. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 40)
    public static void relocation_target_finds_the_beacon_by_its_place(GameTestHelper h) {
        ServerPlayer owner = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        RelocationCoreBlockEntity be = core(h, owner);
        BlockPos c = h.absolutePos(CORE);
        BeaconLedger ledger = BeaconLedger.get(h.getLevel().getServer());
        var dim = h.getLevel().dimension();
        BlockPos a = h.absolutePos(BEACON), b = h.absolutePos(new BlockPos(8, 2, 8)), d = h.absolutePos(new BlockPos(14, 2, 8));
        ledger.put(dim, b, "Second", owner.getUUID());
        try {
            var seen = com.mrgregles.bsp_core.relocation.landing.LandingChecks.beacons(h.getLevel(), c); // what the screen showed
            int ib = -1;
            for (int i = 0; i < seen.size(); i++) {
                ib = seen.get(i).where().pos().equals(b) ? i : ib;
            }
            check(seen.size() == 2 && ib == 1, "the screen showed Hill Fort, then Second: " + seen);
            int hb = Long.hashCode(b.asLong());
            ledger.remove(dim, a); // Hill Fort is taken up before the pick arrives: Second is now first
            CoreActions.apply(owner, c, CoreActions.Action.TARGET, ib, hb);
            check(be.target != null && be.target.pos().equals(b), "the pick still finds Second: " + be.target);
            ledger.put(dim, d, "Third", owner.getUUID()); // now the list is Second, Third: index 1 names Third
            be.target = null;
            CoreActions.apply(owner, c, CoreActions.Action.TARGET, 1, hb);
            check(be.target != null && be.target.pos().equals(b), "index 1 with Second's place picks Second, not Third: " + be.target);
            be.target = null;
            CoreActions.apply(owner, c, CoreActions.Action.TARGET, 0, Long.hashCode(a.asLong()));
            check(be.target == null, "a beacon no longer listed is not picked, whatever the index: " + be.target);
        } finally {
            ledger.remove(dim, a);
            ledger.remove(dim, b);
            ledger.remove(dim, d);
        }
        h.succeed();
    }

    /** RL-A6d, Q57: the owner, a teammate with Machines access on one of the owner's totems, and admins may operate; a teammate without it, or a stranger on the list, may not (own batch: one totem list and the admin lookup). */
    @GameTest(template = EMPTY, batch = "relocation_operators", timeoutTicks = 40)
    public static void relocation_teammates_with_machines_access_and_admins_may_operate(GameTestHelper h) {
        ServerPlayer owner = MockPlayers.serverPlayer(h, GameType.SURVIVAL), mate = MockPlayers.serverPlayer(h, GameType.SURVIVAL),
                stranger = MockPlayers.serverPlayer(h, GameType.SURVIVAL), admin = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        var server = h.getLevel().getServer();
        BlockPos at = new BlockPos(5, 2, 5);
        var where = net.minecraft.core.GlobalPos.of(h.getLevel().dimension(), h.absolutePos(at));
        var ledger = com.mrgregles.bsp_core.data.TotemLedger.get(server);
        var realAdmins = com.mrgregles.bsp_core.admin.Admins.adminSource;
        com.mrgregles.bsp_core.totem.ShatterTotemBlockEntity totem = null;
        RelocationTestTeams.team(h, owner, mate);
        try {
            UUID o = owner.getUUID();
            check(RelocationRun.mayOperate(server, owner, o), "the owner may");
            check(!RelocationRun.mayOperate(server, mate, o), "a teammate with no totem placed may not");
            h.setBlock(at, ModBlocks.SHATTER_TOTEM.get());
            totem = (com.mrgregles.bsp_core.totem.ShatterTotemBlockEntity) h.getBlockEntity(at);
            totem.loadFromStack(com.mrgregles.bsp_core.totem.TotemMint.fresh(owner));
            ledger.recordPlaced(o, where);
            check(com.mrgregles.bsp_core.api.BspTotems.placed(server, o).contains(where), "the owner's totem is placed");
            check(!RelocationRun.mayOperate(server, mate, o), "a teammate not on the totem's list may not");
            totem.addAccess(mate.getUUID(), mate.getGameProfile().getName());
            check(RelocationRun.mayOperate(server, mate, o), "a teammate with Machines access may");
            totem.toggleAccess(0, com.mrgregles.bsp_core.totem.TotemAccess.MACHINES);
            check(!totem.access().get(0).has(com.mrgregles.bsp_core.totem.TotemAccess.MACHINES) && !RelocationRun.mayOperate(server, mate, o),
                    "with every switch but Machines, they may not");
            totem.addAccess(stranger.getUUID(), stranger.getGameProfile().getName());
            check(!RelocationRun.mayOperate(server, stranger, o), "someone outside the team may not, even with Machines access");
            check(!RelocationRun.mayOperate(server, admin, o), "nor anyone else");
            com.mrgregles.bsp_core.admin.Admins.adminSource = p -> p == admin;
            check(RelocationRun.mayOperate(server, admin, o), "an admin always may");
            check(RelocationRun.mayOperate(server, admin, null) && !RelocationRun.mayOperate(server, stranger, null), "RL-A9g: a core nobody placed is for admins only");
            var beacon = new com.mrgregles.bsp_core.relocation.landing.LandingBeaconBlockEntity(where.pos(), ModBlocks.LANDING_BEACON.get().defaultBlockState());
            check(beacon.mayRename(admin) && !beacon.mayRename(stranger), "and so is naming a beacon nobody placed");
        } finally {
            com.mrgregles.bsp_core.admin.Admins.adminSource = realAdmins;
            if (totem != null) {
                UUID id = totem.totemId();
                totem.setOwner(null);
                h.setBlock(at, net.minecraft.world.level.block.Blocks.AIR);
                if (id != null) {
                    ledger.forget(id);
                }
            }
            ledger.recordRemoved(where);
            RelocationTestTeams.disband(owner);
        }
        h.succeed();
    }

    // ---- RL-A6e: choices and steps, the beacon name packet, held beacons through a new core

    /** RL-A6e, RL-16 U5, RL-11: ANY_ALL is a choice (sent twice it stays); SIZE and OFFSET move at most 64 a step and the region is cut to the side cap. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 40)
    public static void relocation_any_all_is_a_choice_and_steps_are_clamped(GameTestHelper h) {
        ServerPlayer owner = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        RelocationCoreBlockEntity be = core(h, owner);
        BlockPos c = h.absolutePos(CORE);
        CoreActions.apply(owner, c, CoreActions.Action.ANY_ALL, 1, 0);
        CoreActions.apply(owner, c, CoreActions.Action.ANY_ALL, 1, 0);
        check(be.allTriggers, "ALL picked twice stays ALL");
        CoreActions.apply(owner, c, CoreActions.Action.ANY_ALL, 0, 0);
        check(!be.allTriggers, "ANY picked is ANY");
        CoreActions.apply(owner, c, CoreActions.Action.SIZE, 0, 1000);
        check(be.region().a() == 3 + 64, "a size step of 1,000 moves 64: " + be.region());
        CoreActions.apply(owner, c, CoreActions.Action.OFFSET, 2, -1000);
        check(be.region().back() == -64, "an offset step of -1,000 moves 64: " + be.region());
        int cap = com.mrgregles.bsp_core.BSPConfig.RELOCATION_MAX_SIDE.get();
        for (int i = 0; i < 5; i++) {
            CoreActions.apply(owner, c, CoreActions.Action.SIZE, 0, 64);
        }
        check(be.region().a() == cap, "sizes stop at the side cap of " + cap + ": " + be.region());
        BeaconLedger.get(h.getLevel().getServer()).remove(h.getLevel().dimension(), h.absolutePos(BEACON));
        h.succeed();
    }

    private static net.minecraftforge.network.NetworkEvent.Context context(ServerPlayer player) {
        try {
            var make = net.minecraftforge.network.NetworkEvent.Context.class.getDeclaredConstructor(net.minecraft.network.Connection.class,
                    net.minecraftforge.network.NetworkDirection.class, int.class);
            make.setAccessible(true);
            return make.newInstance(player.connection.connection, net.minecraftforge.network.NetworkDirection.PLAY_TO_SERVER, 0);
        } catch (ReflectiveOperationException e) {
            throw new GameTestAssertException("the packet's context could not be made: " + e);
        }
    }

    private static void name(ServerPlayer player, BlockPos at, String name) {
        var ctx = context(player);
        try {
            com.mrgregles.bsp_core.network.BeaconNamePacket.handle(new com.mrgregles.bsp_core.network.BeaconNamePacket(at, name), () -> ctx);
        } catch (RuntimeException e) {
            throw new GameTestAssertException("the name packet threw " + e);
        }
    }

    /** RL-A6e, RL-8: the beacon name packet is checked on the server: a stranger cannot rename; a teammate and an admin can; names are cut to 32. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 40)
    public static void relocation_the_beacon_name_packet_is_checked_on_the_server(GameTestHelper h) {
        ServerPlayer owner = MockPlayers.serverPlayer(h, GameType.SURVIVAL), mate = MockPlayers.serverPlayer(h, GameType.SURVIVAL),
                stranger = MockPlayers.serverPlayer(h, GameType.SURVIVAL), admin = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        core(h, owner);
        BlockPos b = h.absolutePos(BEACON);
        var beacon = (com.mrgregles.bsp_core.relocation.landing.LandingBeaconBlockEntity) h.getBlockEntity(BEACON);
        for (ServerPlayer p : new ServerPlayer[]{mate, stranger, admin}) {
            p.setPos(Vec3.atCenterOf(b.south(2)));
        }
        owner.setPos(Vec3.atCenterOf(b.south(2)));
        var realAdmins = com.mrgregles.bsp_core.admin.Admins.adminSource;
        RelocationTestTeams.team(h, owner, mate);
        try {
            name(stranger, b, "Taken");
            check(beacon.name().equals("Hill Fort"), "a stranger's packet changes nothing: " + beacon.name());
            name(owner, b, "  " + "A".repeat(40) + "  ");
            check(beacon.name().equals("A".repeat(32)), "the owner's name is trimmed and cut to 32: " + beacon.name());
            name(mate, b, "Mate's Field");
            check(beacon.name().equals("Mate's Field"), "a teammate may rename it: " + beacon.name());
            name(admin, b, "Not Yet");
            check(beacon.name().equals("Mate's Field"), "someone else may not");
            com.mrgregles.bsp_core.admin.Admins.adminSource = p -> p == admin;
            name(admin, b, "Admin's Field");
            check(beacon.name().equals("Admin's Field"), "an admin may: " + beacon.name());
            var listed = BeaconLedger.get(h.getLevel().getServer()).at(net.minecraft.core.GlobalPos.of(h.getLevel().dimension(), b));
            check(listed != null && listed.name().equals("Admin's Field") && listed.placer().equals(owner.getUUID()), "the list follows, still the owner's: " + listed);
        } finally {
            com.mrgregles.bsp_core.admin.Admins.adminSource = realAdmins;
            RelocationTestTeams.disband(owner);
            BeaconLedger.get(h.getLevel().getServer()).remove(h.getLevel().dimension(), b);
        }
        h.succeed();
    }

    /** RL-A6e, RL-16 S8: beacons a core holds are its owner's: a new core hands one back with TAKE BEACON, and only as many as were held. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 40)
    public static void relocation_held_beacons_follow_the_owner_to_a_new_core(GameTestHelper h) {
        ServerPlayer owner = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        RelocationCoreBlockEntity be = core(h, owner);
        var server = h.getLevel().getServer();
        BlockPos c = h.absolutePos(CORE);
        int before = com.mrgregles.bsp_core.relocation.run.RelocationOwners.held(server, be);
        com.mrgregles.bsp_core.relocation.run.RelocationOwners.addHeld(server, be);
        h.setBlock(CORE.above(), net.minecraft.world.level.block.Blocks.AIR);
        h.setBlock(CORE, net.minecraft.world.level.block.Blocks.AIR);
        RelocationCoreBlockEntity fresh = core(h, owner); // a new core for the same owner
        check(fresh != be && com.mrgregles.bsp_core.relocation.run.RelocationOwners.held(server, fresh) == before + 1, "the new core knows the held beacon");
        int items = owner.getInventory().countItem(ModBlocks.LANDING_BEACON.get().asItem());
        for (int i = 0; i <= before + 1; i++) {
            CoreActions.apply(owner, c, CoreActions.Action.TAKE_BEACON, 0, 0);
        }
        check(owner.getInventory().countItem(ModBlocks.LANDING_BEACON.get().asItem()) == items + before + 1, "one beacon handed back for each held, no more");
        check(com.mrgregles.bsp_core.relocation.run.RelocationOwners.held(server, fresh) == 0, "none held now");
        BeaconLedger.get(server).remove(h.getLevel().dimension(), h.absolutePos(BEACON));
        h.succeed();
    }
}
