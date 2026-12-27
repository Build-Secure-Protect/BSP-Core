package com.mrgregles.bsp_core.gametest;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.gametest.RiftPipeGameTests.R;
import com.mrgregles.bsp_core.relocation.Backups;
import com.mrgregles.bsp_core.relocation.BlockMover;
import com.mrgregles.bsp_core.relocation.Box;
import com.mrgregles.bsp_core.relocation.Restorer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Vec3i;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.util.Map;

/**
 * GameTests for mods that keep a block's data by position, in a base move (task RL-5l1), against the pack's own mods
 * ({@code -PwithPipes=<the pack's mods folder>}; without it they pass as skipped): a Travel Anchor's name, an RFTools matter receiver's
 * id, name and privacy, a Botania Force Relay's binding and a Railcraft battery's charge follow the block to the landing and leave the
 * old place; Railcraft signals refuse the move.
 */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class RelocationByPositionGameTests {
    private static final String EMPTY = "empty";
    private static final String BATCH = "relocation_bypos";
    private static final Vec3i EAST = new Vec3i(12, 0, 0);
    private static final BlockPos AT = new BlockPos(3, 2, 3);

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new GameTestAssertException(what);
        }
    }

    private static BlockMover move(GameTestHelper h) {
        return BlockMover.start(h.getLevel(), Box.of(h.getLevel().dimension(), h.absolutePos(new BlockPos(2, 2, 2)),
                h.absolutePos(new BlockPos(4, 3, 4))), EAST, 16, "gametest", null);
    }

    private static void done(BlockMover m) {
        check(m.finished() && m.phase() == BlockMover.Phase.DONE && m.handlerErrors().isEmpty(), "the move finished: " + m.handlerErrors());
    }

    private static Restorer restore(GameTestHelper h, BlockMover m) {
        try {
            return Restorer.start(h.getLevel().getServer(), m.id, 16, "gametest", null);
        } catch (IOException e) {
            throw new GameTestAssertException("backup unreadable: " + e);
        }
    }

    // ---- Travel Anchors

    private static Object anchors(GameTestHelper h) {
        return R.callStatic(R.cls("de.castcrafter.travelanchors.TravelAnchorList"), "get", h.getLevel());
    }

    private static Object anchorAt(GameTestHelper h, BlockPos rel) {
        return R.call(anchors(h), "getAnchor", h.absolutePos(rel));
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_travel_anchor_keeps_its_name(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_travel_anchor_keeps_its_name", "travelanchors")) {
            return;
        }
        BlockPos landed = AT.offset(EAST);
        h.setBlock(AT, RiftPipeGameTests.block("travelanchors:travel_anchor"));
        R.call(h.getBlockEntity(AT), "setName", "Home");
        check("Home".equals(anchorAt(h, AT)), "the anchor is listed as Home before the move");
        BlockMover m = move(h);
        Restorer[] back = new Restorer[1];
        h.startSequence()
                .thenWaitUntil(() -> done(m))
                .thenExecute(() -> {
                    check("Home".equals(anchorAt(h, landed)), "the landing is listed as Home: " + anchorAt(h, landed));
                    check(anchorAt(h, AT) == null, "the old place is no longer a destination: " + anchorAt(h, AT));
                    back[0] = restore(h, m);
                })
                .thenWaitUntil(() -> check(back[0] != null && back[0].finished(), "still restoring"))
                .thenExecute(() -> {
                    check("Home".equals(anchorAt(h, AT)), "home is listed as Home again: " + anchorAt(h, AT));
                    check(anchorAt(h, landed) == null, "the landing is no longer a destination: " + anchorAt(h, landed));
                    Backups.forget(h.getLevel().getServer(), m.id);
                })
                .thenSucceed();
    }

    // ---- RFTools matter receiver

    private static Object destinations(GameTestHelper h) {
        return R.callStatic(R.cls("mcjty.rftoolsutility.modules.teleporter.data.TeleportDestinations"), "get", h.getLevel());
    }

    private static Object destinationAt(GameTestHelper h, BlockPos rel) {
        return R.call(destinations(h), "getDestination", GlobalPos.of(h.getLevel().dimension(), h.absolutePos(rel)));
    }

    private static Object idAt(GameTestHelper h, BlockPos rel) {
        return R.call(destinations(h), "getIdForCoordinate", GlobalPos.of(h.getLevel().dimension(), h.absolutePos(rel)));
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_rftools_receiver_keeps_its_id_name_and_privacy(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_rftools_receiver_keeps_its_id_name_and_privacy", "rftoolsutility")) {
            return;
        }
        BlockPos landed = AT.offset(EAST);
        h.setBlock(AT, RiftPipeGameTests.block("rftoolsutility:matter_receiver"));
        BlockMover[] m = new BlockMover[1];
        int[] id = new int[1];
        h.startSequence()
                .thenWaitUntil(() -> check(destinationAt(h, AT) != null, "the receiver lists itself"))
                .thenExecute(() -> {
                    Object be = h.getBlockEntity(AT);
                    R.call(be, "setName", "Vault");
                    R.call(be, "setPrivateAccess", true);
                    id[0] = (Integer) R.call(be, "getId");
                    check(id[0] >= 0 && Integer.valueOf(id[0]).equals(idAt(h, AT)), "the receiver has an id");
                    m[0] = move(h);
                })
                .thenWaitUntil(() -> done(m[0]))
                .thenIdle(10) // the receiver's own tick at the landing
                .thenExecute(() -> {
                    Object d = destinationAt(h, landed);
                    check(d != null, "the landing is listed");
                    check("Vault".equals(R.call(d, "getName")), "the landing keeps the name: " + R.call(d, "getName"));
                    check(Boolean.TRUE.equals(R.call(d, "isPrivateAccess")), "the landing is still private");
                    check(Integer.valueOf(id[0]).equals(idAt(h, landed)), "the landing keeps the id " + id[0] + ": " + idAt(h, landed));
                    check(Integer.valueOf(id[0]).equals(R.call(h.getBlockEntity(landed), "getId")), "the moved receiver keeps its id");
                    check(destinationAt(h, AT) == null, "the old place is not listed");
                    R.call(destinations(h), "removeDestination", h.absolutePos(landed), h.getLevel().dimension());
                    Backups.forget(h.getLevel().getServer(), m[0].id);
                })
                .thenSucceed();
    }

    // ---- Botania Force Relay

    @SuppressWarnings("unchecked")
    private static Map<BlockPos, BlockPos> relays(GameTestHelper h) {
        return (Map<BlockPos, BlockPos>) R.get(R.callStatic(R.cls("vazkii.botania.common.block.ForceRelayBlock$WorldData"), "get", h.getLevel()), "mapping");
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_force_relay_keeps_its_binding(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_force_relay_keeps_its_binding", "botania")) {
            return;
        }
        BlockPos second = new BlockPos(2, 2, 2), bound = AT.south(), outside = new BlockPos(8, 2, 3);
        h.setBlock(AT, RiftPipeGameTests.block("botania:piston_relay"));
        h.setBlock(second, RiftPipeGameTests.block("botania:piston_relay"));
        relays(h).put(h.absolutePos(AT), h.absolutePos(bound)); // bound to a block that moves too
        relays(h).put(h.absolutePos(second), h.absolutePos(outside)); // bound to a block left behind
        BlockMover m = move(h);
        h.startSequence()
                .thenWaitUntil(() -> done(m))
                .thenExecute(() -> {
                    Map<BlockPos, BlockPos> map = relays(h);
                    check(h.absolutePos(bound.offset(EAST)).equals(map.get(h.absolutePos(AT.offset(EAST)))), "the moved relay is bound to the moved block: " + map.get(h.absolutePos(AT.offset(EAST))));
                    check(h.absolutePos(outside).equals(map.get(h.absolutePos(second.offset(EAST)))), "the other moved relay is still bound to the block left behind");
                    check(!map.containsKey(h.absolutePos(AT)) && !map.containsKey(h.absolutePos(second)), "the old place has no relays listed");
                    map.remove(h.absolutePos(AT.offset(EAST)));
                    map.remove(h.absolutePos(second.offset(EAST)));
                    Backups.forget(h.getLevel().getServer(), m.id);
                })
                .thenSucceed();
    }

    // ---- Railcraft

    private static Object chargeNetwork(ServerLevel level) {
        Object distribution = R.callStatic(R.cls("mods.railcraft.api.charge.Charge"), "valueOf", "distribution");
        return R.call(distribution, "network", level);
    }

    @SuppressWarnings("unchecked")
    private static Map<BlockPos, Integer> charge(GameTestHelper h) {
        return (Map<BlockPos, Integer>) R.get(R.get(chargeNetwork(h.getLevel()), "chargeSavedData"), "chargeLevels");
    }

    @SuppressWarnings("unchecked")
    private static Map<BlockPos, ?> nodes(GameTestHelper h) {
        return (Map<BlockPos, ?>) R.get(chargeNetwork(h.getLevel()), "nodes");
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_railcraft_battery_keeps_its_charge(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_railcraft_battery_keeps_its_charge", "railcraft")) {
            return;
        }
        BlockPos landed = AT.offset(EAST);
        h.setBlock(AT, RiftPipeGameTests.block("railcraft:nickel_iron_battery"));
        charge(h).put(h.absolutePos(AT), 5000);
        R.call(chargeNetwork(h.getLevel()), "access", h.absolutePos(AT)); // Railcraft makes the battery's node from its record
        BlockMover[] m = new BlockMover[1];
        h.startSequence()
                .thenWaitUntil(() -> check(nodes(h).containsKey(h.absolutePos(AT)), "the battery has a node"))
                .thenExecute(() -> {
                    check(Integer.valueOf(5000).equals(charge(h).get(h.absolutePos(AT))), "the battery holds 5000: " + charge(h).get(h.absolutePos(AT)));
                    m[0] = move(h);
                })
                .thenWaitUntil(() -> done(m[0]))
                .thenIdle(5) // the network's queue
                .thenExecute(() -> {
                    check(nodes(h).containsKey(h.absolutePos(landed)), "the landing has the battery's node");
                    check(!nodes(h).containsKey(h.absolutePos(AT)), "the old place has no node");
                    check(Integer.valueOf(5000).equals(charge(h).get(h.absolutePos(landed))), "the landing holds 5000: " + charge(h).get(h.absolutePos(landed)));
                    check(!charge(h).containsKey(h.absolutePos(AT)), "the old place holds nothing");
                    R.call(chargeNetwork(h.getLevel()), "removeNode", h.absolutePos(landed));
                    Backups.forget(h.getLevel().getServer(), m[0].id);
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 100)
    public static void relocation_railcraft_refuses_a_signal(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_railcraft_refuses_a_signal", "railcraft")) {
            return;
        }
        h.setBlock(AT, RiftPipeGameTests.block("railcraft:block_signal"));
        String why = BlockMover.refusal(h.getLevel(), Box.of(h.getLevel().dimension(), h.absolutePos(new BlockPos(2, 1, 2)),
                h.absolutePos(new BlockPos(4, 3, 4))), EAST);
        check(why != null && why.contains("Railcraft signal"), "a signal refuses the move: " + why);
        h.succeed();
    }
}
