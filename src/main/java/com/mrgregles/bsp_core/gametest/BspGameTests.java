package com.mrgregles.bsp_core.gametest;

import com.mrgregles.bsp_core.BSPConfig;
import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.plasma.PlasmaExtractorBlockEntity;
import com.mrgregles.bsp_core.plasma.PlasmaNetwork;
import com.mrgregles.bsp_core.plasma.ProjectorBaseBlockEntity;
import com.mrgregles.bsp_core.projector.TotemCableBlock;
import com.mrgregles.bsp_core.registry.ModBlocks;
import com.mrgregles.bsp_core.tank.TankBlock;
import com.mrgregles.bsp_core.tank.TankPartBlockEntity;
import com.mrgregles.bsp_core.tank.TankPortBlockEntity;
import com.mrgregles.bsp_core.totem.ShatterTotemBlockEntity;
import com.mrgregles.bsp_core.totem.TotemOwner;
import com.mrgregles.bsp_core.totem.TotemUpgrades;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Forge GameTests: checks that run on a headless server with {@code ./gradlew runGameTestServer}, so the rules can be tested
 * without the client. Every test builds what it needs inside the empty template {@code bsp_core:empty} (24 x 10 x 24 of air,
 * from tools/gen_gametest_structures.py). Positions are relative to the template's lowest corner.
 */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class BspGameTests {
    private static final String EMPTY = "empty";
    private static final BlockPos TANK = new BlockPos(2, 1, 2);

    // ------------------------------------------------------------------ helpers

    private static Block cable(TotemCableBlock.Kind kind) {
        return ModBlocks.TOTEM_CABLES.get(kind).get();
    }

    private static <T extends BlockEntity> T entity(GameTestHelper h, BlockPos p, Class<T> type) {
        BlockEntity be = h.getBlockEntity(p);
        if (!type.isInstance(be)) {
            h.fail("expected " + type.getSimpleName() + " at " + p + ", found " + (be == null ? "nothing" : be.getClass().getSimpleName()));
        }
        return type.cast(be);
    }

    /** Every position of a w x h x d shell with its lowest corner at {@code o}. */
    private static List<BlockPos> shell(BlockPos o, int w, int hh, int d) {
        List<BlockPos> out = new ArrayList<>();
        for (int x = 0; x < w; x++) {
            for (int y = 0; y < hh; y++) {
                for (int z = 0; z < d; z++) {
                    if (x == 0 || y == 0 || z == 0 || x == w - 1 || y == hh - 1 || z == d - 1) {
                        out.add(o.offset(x, y, z));
                    }
                }
            }
        }
        return out;
    }

    /** Builds a hollow tank: casing on the edges, glass on the faces, ports where listed, and one wrong block if {@code glassOnEdge} is set. */
    private static void buildTank(GameTestHelper h, BlockPos o, int w, int hh, int d, Set<BlockPos> ports, BlockPos glassOnEdge) {
        for (BlockPos p : shell(o, w, hh, d)) {
            int x = p.getX() - o.getX(), y = p.getY() - o.getY(), z = p.getZ() - o.getZ();
            int edges = (x == 0 || x == w - 1 ? 1 : 0) + (y == 0 || y == hh - 1 ? 1 : 0) + (z == 0 || z == d - 1 ? 1 : 0);
            Block b = ports.contains(p) ? ModBlocks.TANK_PORT.get() : edges >= 2 && !p.equals(glassOnEdge) ? ModBlocks.TANK_CASING.get() : ModBlocks.TANK_GLASS.get();
            h.setBlock(p, b);
        }
    }

    /** A totem with an owner on top of an extractor at {@code extractor}, at the given Output level. */
    private static ShatterTotemBlockEntity totemOnExtractor(GameTestHelper h, BlockPos extractor, int outputLevel) {
        h.setBlock(extractor, ModBlocks.PLASMA_EXTRACTOR.get());
        h.setBlock(extractor.above(), ModBlocks.SHATTER_TOTEM.get());
        ShatterTotemBlockEntity totem = entity(h, extractor.above(), ShatterTotemBlockEntity.class);
        totem.setOwner(new TotemOwner(UUID.nameUUIDFromBytes("gametest".getBytes()), "Tester"));
        totem.setUpgradeLevel(TotemUpgrades.Buff.OUTPUT, outputLevel);
        return totem;
    }

    /** Extractor and totem at {@code start}, an interface east of it, then {@code cables} cables of {@code kind} east, and a base after them. Returns the base's position. */
    private static BlockPos lineToBase(GameTestHelper h, BlockPos start, TotemCableBlock.Kind kind, int cables, int outputLevel) {
        totemOnExtractor(h, start, outputLevel);
        h.setBlock(start.east(), ModBlocks.PLASMA_INTERFACE.get());
        BlockPos p = start.east(2);
        for (int i = 0; i < cables; i++) {
            h.setBlock(p, cable(kind));
            p = p.east();
        }
        h.setBlock(p, ModBlocks.PROJECTOR_BASE.get());
        return p;
    }

    // ------------------------------------------------------------------ the tank

    @GameTest(template = EMPTY)
    public void tank_forms_when_complete(GameTestHelper h) {
        buildTank(h, TANK, 3, 3, 3, Set.of(TANK.offset(1, 2, 1)), null);
        h.succeedWhen(() -> {
            for (BlockPos p : shell(TANK, 3, 3, 3)) {
                h.assertBlockProperty(p, TankBlock.FORMED, true);
            }
            TankPartBlockEntity master = entity(h, TANK, TankPartBlockEntity.class);
            h.assertTrue(master.isMaster(), "lowest corner is the master");
            h.assertTrue(master.w() == 3 && master.h() == 3 && master.d() == 3, "size 3 x 3 x 3");
            h.assertTrue(master.capacity() == 26L * TankPartBlockEntity.perBlock(), "capacity is 26 shell blocks");
            // formed look: an edge along x at the bottom front gets a rail along x on its low corner; the far top corner gets all three
            BlockPos edge = TANK.offset(1, 0, 0), corner = TANK.offset(2, 2, 2);
            h.assertBlockProperty(edge, TankBlock.ALONG_X, true);
            h.assertBlockProperty(edge, TankBlock.ALONG_Y, false);
            h.assertBlockProperty(edge, TankBlock.HI_Y, false);
            h.assertBlockProperty(corner, TankBlock.ALONG_Y, true);
            h.assertBlockProperty(corner, TankBlock.HI_X, true);
            h.assertBlockProperty(corner, TankBlock.HI_Z, true);
            TankPortBlockEntity port = entity(h, TANK.offset(1, 2, 1), TankPortBlockEntity.class);
            h.assertTrue(port.master() != null && port.master().equals(h.absolutePos(TANK)), "the port knows the master");
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = 800)
    public void tank_rejects_glass_on_an_edge(GameTestHelper h) {
        buildTank(h, TANK, 3, 3, 3, Set.of(), TANK.offset(1, 0, 0));
        afterTicking(h, 5, () -> {
            for (BlockPos p : shell(TANK, 3, 3, 3)) {
                h.assertBlockProperty(p, TankBlock.FORMED, false);
            }
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = 800)
    public void tank_keeps_plasma_while_a_block_is_missing(GameTestHelper h) {
        buildTank(h, TANK, 3, 3, 3, Set.of(), null);
        TankPartBlockEntity master = entity(h, TANK, TankPartBlockEntity.class);
        h.assertTrue(master.isMaster(), "formed");
        master.add(1_000_000);
        BlockPos face = TANK.offset(1, 1, 0);
        h.setBlock(face, Blocks.AIR);
        afterTicking(h, 2, () -> {
            h.assertBlockProperty(TANK, TankBlock.FORMED, false);
            h.assertBlockProperty(TANK, TankBlock.ALONG_X, false);
            h.setBlock(face, ModBlocks.TANK_GLASS.get());
            afterTicking(h, 2, () -> {
                h.assertBlockProperty(TANK, TankBlock.FORMED, true);
                TankPartBlockEntity again = entity(h, TANK, TankPartBlockEntity.class);
                h.assertTrue(again.stored() == 1_000_000, "plasma remembered: " + again.stored());
                h.succeed();
            });
        });
    }

    // ------------------------------------------------------------------ the network

    @GameTest(template = EMPTY)
    public void allocate_is_max_min_fair(GameTestHelper h) {
        BlockPos trunk = new BlockPos(0, 0, 0), a = new BlockPos(1, 0, 0), b = new BlockPos(2, 0, 0), c = new BlockPos(3, 0, 0);
        List<List<BlockPos>> paths = List.of(List.of(a, trunk), List.of(b, trunk), List.of(c, trunk));
        Map<BlockPos, Integer> caps = new HashMap<>();
        caps.put(trunk, 1000);
        caps.put(a, 250);
        double[] s = PlasmaNetwork.allocate(5000, paths, caps);
        h.assertTrue(Math.abs(s[0] - 250) < 1e-6, "the capped run gets its cap: " + s[0]);
        h.assertTrue(Math.abs(s[1] - 375) < 1e-6 && Math.abs(s[2] - 375) < 1e-6, "the others share the rest of the trunk: " + s[1] + ", " + s[2]);
        double[] t = PlasmaNetwork.allocate(600, paths, caps);
        h.assertTrue(Math.abs(t[0] - 200) < 1e-6 && Math.abs(t[1] - 200) < 1e-6, "with little supply every run gets an equal share: " + t[0] + ", " + t[1]);
        h.succeed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 900)
    public void plasma_reaches_a_base(GameTestHelper h) {
        BlockPos start = new BlockPos(1, 1, 1);
        BlockPos base = lineToBase(h, start, TotemCableBlock.Kind.TETRIUM, 3, 0);
        afterTicking(h, 100, () -> {
            PlasmaExtractorBlockEntity extractor = entity(h, start, PlasmaExtractorBlockEntity.class);
            h.assertTrue(extractor.flow() == 100, "an Output 0 totem gives 100 mB/t, got " + extractor.flow());
            ProjectorBaseBlockEntity b = entity(h, base, ProjectorBaseBlockEntity.class);
            h.assertTrue(b.tank() > 0, "the base received plasma, tank " + b.tank());
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = 900)
    public void tetrium_reaches_fifteen_cables(GameTestHelper h) {
        BlockPos base = lineToBase(h, new BlockPos(1, 1, 1), TotemCableBlock.Kind.TETRIUM, 15, 0);
        afterTicking(h, 100, () -> {
            h.assertTrue(entity(h, base, ProjectorBaseBlockEntity.class).tank() > 0, "15 Tetrium cables are within reach");
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = 900)
    public void tetrium_stops_at_sixteen_cables(GameTestHelper h) {
        BlockPos base = lineToBase(h, new BlockPos(1, 1, 1), TotemCableBlock.Kind.TETRIUM, 16, 0);
        afterTicking(h, 100, () -> {
            h.assertTrue(entity(h, base, ProjectorBaseBlockEntity.class).tank() == 0, "16 Tetrium cables are out of reach");
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ the totem stays in play

    @GameTest(template = EMPTY, timeoutTicks = 900)
    public void dropped_totem_ignores_hoppers(GameTestHelper h) {
        // a hopper over a chest: a dropped stone goes through; a dropped totem lies on the hopper untouched
        BlockPos chest = new BlockPos(2, 1, 2), hopper = chest.above();
        h.setBlock(chest, Blocks.CHEST);
        h.setBlock(hopper, Blocks.HOPPER);
        h.spawnItem(net.minecraft.world.item.Items.STONE, 2.5f, 3.5f, 2.5f);
        net.minecraft.world.item.ItemStack totem = new net.minecraft.world.item.ItemStack(com.mrgregles.bsp_core.registry.ModItems.SHATTER_TOTEM.get());
        new TotemOwner(UUID.nameUUIDFromBytes("gametest".getBytes()), "Tester").applyTo(totem);
        BlockPos abs = h.absolutePos(hopper.above());
        h.getLevel().addFreshEntity(new com.mrgregles.bsp_core.totem.ShatterTotemItemEntity(h.getLevel(), abs.getX() + 0.5, abs.getY() + 0.5, abs.getZ() + 0.5, totem));
        afterTicking(h, 80, () -> {
            h.assertContainerContains(chest, net.minecraft.world.item.Items.STONE);
            if (h.getBlockEntity(chest) instanceof net.minecraft.world.Container c) {
                for (int i = 0; i < c.getContainerSize(); i++) {
                    h.assertTrue(!c.getItem(i).is(com.mrgregles.bsp_core.registry.ModItems.SHATTER_TOTEM.get()), "the hopper must not move a totem into the chest");
                }
            }
            h.assertEntityPresent(com.mrgregles.bsp_core.registry.ModEntities.SHATTER_TOTEM_ITEM.get());
            h.succeed();
        });
    }

    @GameTest(template = EMPTY)
    public void totem_identity_reissues_a_lost_totem(GameTestHelper h) {
        var ledger = com.mrgregles.bsp_core.data.TotemLedger.get(h.getLevel().getServer());
        UUID id = UUID.randomUUID(), instance = UUID.randomUUID(), holder = UUID.nameUUIDFromBytes("holder".getBytes());
        long now = 1000;
        ledger.seen(id, instance, holder, com.mrgregles.bsp_core.data.TotemLedger.HELD, null, now);
        h.assertTrue(instance.equals(ledger.currentInstance(id)), "the first sighting sets the instance");
        ledger.seen(id, UUID.randomUUID(), holder, com.mrgregles.bsp_core.data.TotemLedger.HELD, null, now + 1);
        h.assertTrue(instance.equals(ledger.currentInstance(id)), "a stale copy's sighting is ignored");
        h.assertTrue(!ledger.lostHeld(now + 30, 60).contains(id), "not lost yet"); // the ledger is shared: other tests' totems may be in it
        h.assertTrue(ledger.lostHeld(now + 100, 60).contains(id), "lost after a minute unseen in the hands");
        ledger.seen(id, instance, null, com.mrgregles.bsp_core.data.TotemLedger.PLACED, null, now + 50);
        h.assertTrue(!ledger.lostHeld(now + 1000, 60).contains(id), "a placed totem is never lost");
        ledger.seen(id, instance, holder, com.mrgregles.bsp_core.data.TotemLedger.HELD, null, now + 60);
        var fresh = ledger.reissue(id, now + 200);
        h.assertTrue(!fresh.instance().equals(instance) && fresh.instance().equals(ledger.currentInstance(id)), "reissue makes a new current instance");
        h.assertTrue(holder.equals(fresh.holder()), "the holder is remembered");
        ledger.forget(id);
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void totems_keep_to_their_trip_their_server_and_their_holder(GameTestHelper h) {
        var server = server(h);
        String here = com.mrgregles.bsp_core.bank.Bank.serverId();
        // a stored totem belongs to one trip: the sweep of an old departure never takes a later trip's totem
        var totem = new net.minecraft.world.item.ItemStack(com.mrgregles.bsp_core.registry.ModItems.SHATTER_TOTEM.get());
        String mine = com.mrgregles.bsp_core.api.BspTransfer.trip(here, 1000), later = com.mrgregles.bsp_core.api.BspTransfer.trip("BSP-Elsewhere", 2000);
        var marked = totem.copy();
        marked.getOrCreateTag().putString(com.mrgregles.bsp_core.api.BspTransfer.TAG_TRIP, later);
        h.assertTrue(com.mrgregles.bsp_core.api.BspTransfer.ofTrip(marked, later) && !com.mrgregles.bsp_core.api.BspTransfer.ofTrip(marked, mine)
                && !com.mrgregles.bsp_core.api.BspTransfer.ofTrip(totem, mine), "only the trip's own departure may place a totem back; an unmarked one is nobody's trip");
        var clean = com.mrgregles.bsp_core.api.BspTransfer.unmarked(marked);
        h.assertTrue(!clean.hasTag() && marked.getTag().contains(com.mrgregles.bsp_core.api.BspTransfer.TAG_TRIP), "the mark comes off a copy once the totem is out of the database");

        // logout placements and the last main position are kept per server (BSP-InventorySync copies them between servers)
        var p = com.mrgregles.bsp_core.gametest.MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        var dim = net.minecraft.world.level.Level.OVERWORLD;
        com.mrgregles.bsp_core.data.PlayerPersistent.addLogoutPlaced(p, new com.mrgregles.bsp_core.data.PlayerPersistent.LogoutPlaced(dim, new BlockPos(1, 2, 3), UUID.randomUUID(), UUID.randomUUID(), 5));
        var list = com.mrgregles.bsp_core.data.PlayerPersistent.get(p).getList("bsp_core:LogoutPlaced", net.minecraft.nbt.Tag.TAG_COMPOUND);
        var other = list.getCompound(0).copy();
        other.putString("Server", "BSP-Elsewhere");
        other.putLong("Pos", new BlockPos(7, 8, 9).asLong());
        var legacy = list.getCompound(0).copy();
        legacy.remove("Server");
        legacy.putLong("Pos", new BlockPos(4, 5, 6).asLong());
        list.add(other);
        list.add(legacy);
        var taken = com.mrgregles.bsp_core.data.PlayerPersistent.takeLogoutPlaced(p);
        h.assertTrue(taken.size() == 2 && taken.stream().noneMatch(t -> t.pos().equals(new BlockPos(7, 8, 9))), "this server's placements (and untagged old ones) are taken: " + taken);
        var left = com.mrgregles.bsp_core.data.PlayerPersistent.get(p).getList("bsp_core:LogoutPlaced", net.minecraft.nbt.Tag.TAG_COMPOUND);
        h.assertTrue(left.size() == 1 && left.getCompound(0).getString("Server").equals("BSP-Elsewhere"), "another server's placement is left for when the player is back there");
        com.mrgregles.bsp_core.data.PlayerPersistent.setLastMainPosition(p, dim, new BlockPos(10, 64, 10));
        h.assertTrue(com.mrgregles.bsp_core.data.PlayerPersistent.getLastMainPosition(p).isPresent(), "this server's last main position is used");
        com.mrgregles.bsp_core.data.PlayerPersistent.get(p).putString("bsp_core:LastMainServer", "BSP-Elsewhere");
        h.assertTrue(com.mrgregles.bsp_core.data.PlayerPersistent.getLastMainPosition(p).isEmpty(), "a position recorded on another server is not used here");

        // the ledger is kept true to the world: an entry with no totem block is forgotten, a real one stays
        var ledger = com.mrgregles.bsp_core.data.TotemLedger.get(server);
        UUID ghostOwner = UUID.randomUUID();
        var ghost = net.minecraft.core.GlobalPos.of(h.getLevel().dimension(), h.absolutePos(new BlockPos(3, 2, 3)));
        ledger.recordPlaced(ghostOwner, ghost, 0);
        h.assertTrue(ledger.placedFor(ghostOwner).contains(ghost), "the ledger lists the ghost before the check");
        var realPos = h.absolutePos(new BlockPos(1, 2, 1));
        h.getLevel().setBlock(realPos, com.mrgregles.bsp_core.registry.ModBlocks.SHATTER_TOTEM.get().defaultBlockState(), 3);
        var owned = new net.minecraft.world.item.ItemStack(com.mrgregles.bsp_core.registry.ModItems.SHATTER_TOTEM.get());
        UUID realOwner = UUID.randomUUID();
        new com.mrgregles.bsp_core.totem.TotemOwner(realOwner, "Real").applyTo(owned);
        ((ShatterTotemBlockEntity) h.getLevel().getBlockEntity(realPos)).loadFromStack(owned);
        var r = com.mrgregles.bsp_core.totem.LedgerCheck.check(server, false);
        h.assertTrue(!ledger.placedFor(ghostOwner).contains(ghost) && r.forgotten() >= 1, "the entry with no totem block is forgotten: " + r);
        h.assertTrue(ledger.placedFor(realOwner).contains(net.minecraft.core.GlobalPos.of(h.getLevel().dimension(), realPos)), "the totem that stands is kept");
        h.getLevel().removeBlock(realPos, false);

        // a totem nobody owns becomes its holder's the moment it is in their hands
        var unowned = new net.minecraft.world.item.ItemStack(com.mrgregles.bsp_core.registry.ModItems.SHATTER_TOTEM.get());
        p.getInventory().add(unowned);
        com.mrgregles.bsp_core.event.TotemRestrictionHandler.trackIdentity(p);
        var held = p.getInventory().items.stream().filter(com.mrgregles.bsp_core.totem.TotemInventories::isTotem).findFirst().orElse(net.minecraft.world.item.ItemStack.EMPTY);
        h.assertTrue(com.mrgregles.bsp_core.totem.TotemOwner.fromStack(held).map(o -> o.uuid().equals(p.getUUID())).orElse(false), "an unowned totem in a player's hands is theirs");
        h.succeed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public void placing_a_totem_never_reissues_it(GameTestHelper h) {
        var server = server(h);
        var player = com.mrgregles.bsp_core.gametest.MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        var totem = new net.minecraft.world.item.ItemStack(com.mrgregles.bsp_core.registry.ModItems.SHATTER_TOTEM.get());
        new com.mrgregles.bsp_core.totem.TotemOwner(player.getUUID(), player.getGameProfile().getName()).applyTo(totem);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, totem);
        com.mrgregles.bsp_core.event.TotemRestrictionHandler.trackIdentity(player); // held: id, instance and a HELD sighting
        var held = player.getMainHandItem();
        UUID id = com.mrgregles.bsp_core.totem.TotemIdentity.id(held);
        var ledger = com.mrgregles.bsp_core.data.TotemLedger.get(server);
        BlockPos below = h.absolutePos(new BlockPos(2, 1, 2));
        player.setShiftKeyDown(true); // sneaking: the totem is placed, not its upgrade tree opened
        var hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(below).add(0, 0.5, 0), net.minecraft.core.Direction.UP, below, false);
        var result = held.useOn(new net.minecraft.world.item.context.UseOnContext(player, net.minecraft.world.InteractionHand.MAIN_HAND, hit));
        BlockPos at = h.getLevel().getBlockEntity(below) instanceof ShatterTotemBlockEntity ? below : below.above(); // into the clicked block when it is air
        h.assertTrue(result.consumesAction() && h.getLevel().getBlockEntity(at) instanceof ShatterTotemBlockEntity, "the totem is placed: " + result);
        h.assertTrue(player.getMainHandItem().isEmpty(), "the item has left the hand");
        var now0 = ledger.sighting(id);
        h.assertTrue(now0 != null && now0.where() == com.mrgregles.bsp_core.data.TotemLedger.PLACED,
                "the ledger has it placed at once, before the block's first tick (a chunk still loading its entities does not tick it)");
        // a dropped totem is known at once too
        var drop = new net.minecraft.world.item.ItemStack(com.mrgregles.bsp_core.registry.ModItems.SHATTER_TOTEM.get());
        new com.mrgregles.bsp_core.totem.TotemOwner(player.getUUID(), player.getGameProfile().getName()).applyTo(drop);
        com.mrgregles.bsp_core.totem.TotemIdentity.ensure(drop);
        UUID dropId = com.mrgregles.bsp_core.totem.TotemIdentity.id(drop);
        var dropPos = h.absolutePos(new BlockPos(4, 3, 4));
        var entity = new com.mrgregles.bsp_core.totem.ShatterTotemItemEntity(h.getLevel(), dropPos.getX() + 0.5, dropPos.getY(), dropPos.getZ() + 0.5, drop);
        h.getLevel().addFreshEntity(entity);
        var dropped = ledger.sighting(dropId);
        h.assertTrue(dropped != null && dropped.where() == com.mrgregles.bsp_core.data.TotemLedger.DROPPED, "a dropped totem is in the ledger the moment it is in the world");
        entity.discard();
        ledger.forget(dropId);
        h.runAfterDelay(80, () -> {
            com.mrgregles.bsp_core.event.TotemRestrictionHandler.trackIdentity(player);
            var sighting = ledger.sighting(id);
            long now = server.overworld().getGameTime();
            h.assertTrue(sighting != null && sighting.where() == com.mrgregles.bsp_core.data.TotemLedger.PLACED,
                    "after 80 ticks the ledger has it placed: " + (sighting == null ? null : sighting.where()));
            h.assertTrue(!ledger.lostHeld(now, 60).contains(id), "a placed totem is never counted lost");
            h.getLevel().removeBlock(at, false);
            ledger.forget(id);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ the 1.0 buffs

    @GameTest(template = EMPTY, timeoutTicks = 800)
    public void overclock_travels_with_the_plasma(GameTestHelper h) {
        // Output 0 totem with Overclock IV, interface, two cables into an injector standing on a Tetrium Crucible: the injector's factor is the plain curve scaled by 2
        BlockPos start = new BlockPos(1, 1, 1);
        ShatterTotemBlockEntity totem = totemOnExtractor(h, start, 0);
        totem.setUpgradeLevel(TotemUpgrades.Buff.OVERCLOCK, 4);
        // the injector points down at the crucible and takes its cable at the other end, so the run climbs and comes in from above
        h.setBlock(start.east(), ModBlocks.PLASMA_INTERFACE.get());
        h.setBlock(start.east(2), cable(TotemCableBlock.Kind.TETRIUM));
        h.setBlock(start.east(3), cable(TotemCableBlock.Kind.TETRIUM));
        h.setBlock(start.east(3).above(), cable(TotemCableBlock.Kind.TETRIUM));
        h.setBlock(start.east(4).above(), cable(TotemCableBlock.Kind.TETRIUM));
        BlockPos injector = start.east(4);
        h.setBlock(injector.below(), ModBlocks.TETRIUM_CRUCIBLE.get());
        h.setBlock(injector, ModBlocks.PLASMA_INJECTOR.get().defaultBlockState().setValue(com.mrgregles.bsp_core.plasma.PlasmaInjectorBlock.FACING, net.minecraft.core.Direction.DOWN));
        // checked every tick until the timeout: a test late in a big batch may wait 250 ticks or more before its chunk ticks (the server is catching up)
        h.succeedWhen(() -> {
            var inj = entity(h, injector, com.mrgregles.bsp_core.plasma.PlasmaInjectorBlockEntity.class);
            if (inj.rate() <= 0) { // say what each link of the chain sees, so a failure can be read
                var ex = h.getLevel().getBlockEntity(h.absolutePos(start)) instanceof com.mrgregles.bsp_core.plasma.PlasmaExtractorBlockEntity e ? e : null;
                var tot = h.getLevel().getBlockEntity(h.absolutePos(start.above())) instanceof ShatterTotemBlockEntity t ? t : null;
                var itf = h.getLevel().getBlockEntity(h.absolutePos(start.east())) instanceof com.mrgregles.bsp_core.plasma.PlasmaInterfaceBlockEntity i ? i : null;
                StringBuilder why = new StringBuilder("plasma arrives at the injector, rate 0 at ").append(h.absolutePos(injector))
                        .append(" t=").append(h.getLevel().getGameTime());
                BlockPos absEx = h.absolutePos(start);
                long ck = net.minecraft.world.level.ChunkPos.asLong(absEx.getX() >> 4, absEx.getZ() >> 4);
                why.append(" | chunk ").append(absEx.getX() >> 4).append(',').append(absEx.getZ() >> 4)
                        .append(" forced=").append(h.getLevel().getForcedChunks().contains(ck))
                        .append(" blockTicking=").append(h.getLevel().shouldTickBlocksAt(ck))
                        .append(" entityTicking=").append(h.getLevel().isPositionEntityTicking(absEx))
                        .append(" loaded=").append(h.getLevel().isLoaded(absEx))
                        .append(" forcedTotal=").append(h.getLevel().getForcedChunks().size());
                why.append(" | totem ").append(tot == null ? "GONE " + h.getLevel().getBlockState(h.absolutePos(start.above())) : "owner=" + tot.getOwner().isPresent() + " out=" + tot.plasmaOutput());
                why.append(" | extractor ").append(ex == null ? "GONE" : "flow=" + ex.flow() + " tank=" + ex.tank() + " servedBy=" + ex.servedBy());
                why.append(" | interface ").append(itf == null ? "GONE" : "lit=" + itf.lit() + " master=" + itf.master() + " supply=" + itf.network().supply()
                        + " members=" + itf.network().members() + " delivered=" + itf.network().lastDeliveredTotal());
                for (BlockPos c : List.of(start.east(2), start.east(3), start.east(3).above(), start.east(4).above(), injector, injector.below())) {
                    why.append(" | ").append(c.toShortString()).append('=').append(net.minecraftforge.registries.ForgeRegistries.BLOCKS.getKey(h.getBlockState(c).getBlock()).getPath());
                }
                h.fail(why.toString());
            }
            double plain = com.mrgregles.bsp_core.plasma.PlasmaBoost.factor(inj.rate());
            h.assertTrue(Math.abs(inj.factor() - com.mrgregles.bsp_core.plasma.PlasmaBoost.apply(plain, 2.0)) < 1e-9, "Overclock IV doubles the speed-up: " + inj.factor() + " from " + plain);
        });
    }

    @GameTest(template = EMPTY)
    public void overclock_scales_the_plasma_speed_up(GameTestHelper h) {
        h.assertTrue(com.mrgregles.bsp_core.plasma.PlasmaBoost.apply(1.0, 2.0) == 1.0, "no plasma: Overclock gives nothing");
        h.assertTrue(com.mrgregles.bsp_core.plasma.PlasmaBoost.apply(2.0, 1.0) == 2.0, "no Overclock: the injector's factor as it is");
        h.assertTrue(Math.abs(com.mrgregles.bsp_core.plasma.PlasmaBoost.apply(2.0, 2.0) - 3.0) < 1e-9, "a 2x injector at Overclock IV gives 3x");
        h.assertTrue(Math.abs(com.mrgregles.bsp_core.plasma.PlasmaBoost.apply(3.0, 1.25) - 3.5) < 1e-9, "a 3x injector at Overclock I gives 3.5x");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void cheap_carried_buffs_cost_half_the_xp(GameTestHelper h) {
        // Damage and Mining Speed both start at tier I, so their unhalved XP is the same figure
        var damage = TotemUpgrades.price(TotemUpgrades.Buff.DAMAGE, 0);
        var mining = TotemUpgrades.price(TotemUpgrades.Buff.MINING_SPEED, 0);
        h.assertTrue(damage != null && mining != null, "both priced");
        h.assertTrue(mining.xp() == Math.max(1, (damage.xp() + 1) / 2), "Mining Speed costs half the XP of Damage: " + mining.xp() + " vs " + damage.xp());
        h.assertTrue(mining.coins() == damage.coins(), "coins unchanged");
        h.succeed();
    }

    private static ShatterTotemBlockEntity harvestTotem(GameTestHelper h, BlockPos at) {
        shelter(h);
        h.setBlock(at, ModBlocks.SHATTER_TOTEM.get());
        ShatterTotemBlockEntity be = entity(h, at, ShatterTotemBlockEntity.class);
        be.setOwner(new TotemOwner(UUID.nameUUIDFromBytes("gametest".getBytes()), "Tester"));
        be.setUpgradeLevel(TotemUpgrades.Buff.HARVEST, 4); // each ore waits 30 s, 30 s between regrowths, 24 blocks
        // the totem stays standing when the test ends; left with Harvest it went on recording the BSP ores later batches cleared
        // within 24 blocks and grew them back in the space of the tests placed there
        whenOver(h, () -> {
            if (!be.isRemoved()) {
                be.setUpgradeLevel(TotemUpgrades.Buff.HARVEST, 0);
            }
        });
        return be;
    }

    /** Turns Harvest off, when the test ends, on every totem then standing in the test's space (a moved one stands somewhere else than it was placed). */
    static void harvestOffWhenOver(GameTestHelper h) {
        whenOver(h, () -> {
            net.minecraft.world.level.ChunkPos a = new net.minecraft.world.level.ChunkPos(h.absolutePos(BlockPos.ZERO)), b = new net.minecraft.world.level.ChunkPos(h.absolutePos(new BlockPos(24, 0, 24)));
            net.minecraft.world.level.ChunkPos.rangeClosed(a, b).forEach(c -> {
                var chunk = h.getLevel().getChunkSource().getChunkNow(c.x, c.z);
                if (chunk != null) {
                    java.util.List.copyOf(chunk.getBlockEntities().values()).forEach(e -> {
                        BlockPos at = h.relativePos(e.getBlockPos());
                        boolean own = at.getX() >= 0 && at.getX() <= 24 && at.getZ() >= 0 && at.getZ() <= 24; // the chunk may hold the next test's too
                        if (own && e instanceof ShatterTotemBlockEntity t && t.getUpgradeLevel(TotemUpgrades.Buff.HARVEST) > 0) {
                            t.setUpgradeLevel(TotemUpgrades.Buff.HARVEST, 0);
                        }
                    });
                }
            });
        });
    }

    /** Runs {@code r} when the test ends, passed or failed (GameTestHelper keeps its test private; it is found by type). */
    static void whenOver(GameTestHelper h, Runnable r) {
        net.minecraft.gametest.framework.GameTestInfo info = null;
        for (java.lang.reflect.Field f : GameTestHelper.class.getDeclaredFields()) {
            if (f.getType() == net.minecraft.gametest.framework.GameTestInfo.class) {
                try {
                    f.setAccessible(true);
                    info = (net.minecraft.gametest.framework.GameTestInfo) f.get(h);
                } catch (ReflectiveOperationException | RuntimeException e) {
                    throw new net.minecraft.gametest.framework.GameTestAssertException("the test could not be read: " + e);
                }
            }
        }
        if (info == null) {
            throw new net.minecraft.gametest.framework.GameTestAssertException("the helper's test was not found");
        }
        info.addListener(new net.minecraft.gametest.framework.GameTestListener() {
            @Override
            public void testStructureLoaded(net.minecraft.gametest.framework.GameTestInfo test) {}

            @Override
            public void testPassed(net.minecraft.gametest.framework.GameTestInfo test) {
                r.run();
            }

            @Override
            public void testFailed(net.minecraft.gametest.framework.GameTestInfo test) {
                r.run();
            }
        });
    }

    /**
     * Barrier walls round the edge of the 24 by 24 test space and a roof at its top. The GameTest world is generated terrain: the
     * space a batch clears for a test reaches only 3 blocks past its sides and 20 above it, and below y -54 the caves beyond hold
     * lava. At one grid spot (where harvest_regrows_a_mined_ore failed twice on 2026-12-20) lava fell into the test onto the spots
     * the ores grow back in, while they stood open for 30 to 60 s; whatever solid lands or sets there (stone where lava meets water)
     * makes a built-over spot, which waits for ever.
     */
    private static void shelter(GameTestHelper h) {
        for (int a = 0; a <= 23; a++) {
            for (int y = -1; y <= 9; y++) {
                h.setBlock(new BlockPos(a, y, 0), Blocks.BARRIER);
                h.setBlock(new BlockPos(a, y, 23), Blocks.BARRIER);
                h.setBlock(new BlockPos(0, y, a), Blocks.BARRIER);
                h.setBlock(new BlockPos(23, y, a), Blocks.BARRIER);
            }
            for (int b = 0; b <= 23; b++) {
                h.setBlock(new BlockPos(a, 9, b), Blocks.BARRIER);
            }
        }
    }

    /** What stands at {@code pos} and what the totem still waits on, for a failure message. */
    private static String harvestState(GameTestHelper h, BlockPos pos, ShatterTotemBlockEntity be) {
        return "the spot holds " + h.getBlockState(pos) + "; " + be.harvestWaiting() + " waiting, draw " + be.harvestDraw();
    }

    private static Block tetriumOre() {
        return net.minecraftforge.registries.ForgeRegistries.BLOCKS.getValue(new net.minecraft.resources.ResourceLocation("bsp_core", "tetrium_ore"));
    }

    @GameTest(template = EMPTY, timeoutTicks = 2800)
    public void harvest_regrows_a_mined_ore(GameTestHelper h) {
        // one ore mined by a player, one taken the way an ME Annihilation Plane takes it (Level.destroyBlock, no break event): both grow back
        BlockPos totem = new BlockPos(8, 1, 8), mined = totem.offset(3, 0, 2), planed = totem.offset(-3, 0, 2);
        ShatterTotemBlockEntity be = harvestTotem(h, totem);
        Block oreBlock = tetriumOre();
        h.setBlock(mined, oreBlock);
        h.setBlock(planed, oreBlock);
        net.minecraft.server.level.ServerPlayer player = net.minecraftforge.common.util.FakePlayerFactory.getMinecraft(h.getLevel());
        h.assertTrue(player.gameMode.destroyBlock(h.absolutePos(mined)), "the player broke the ore");
        h.getLevel().destroyBlock(h.absolutePos(planed), false);
        h.assertTrue(be.harvestWaiting() == 2, "both ores recorded, got " + be.harvestWaiting());
        h.succeedWhen(() -> {
            h.assertTrue(h.getBlockState(mined).is(oreBlock), "the mined ore grew back (" + harvestState(h, mined, be) + ")");
            h.assertTrue(h.getBlockState(planed).is(oreBlock), "the machine-taken ore grew back (" + harvestState(h, planed, be) + ")");
            h.assertTrue(be.harvestWaiting() == 0 && be.harvestDraw() == 0, "nothing left waiting, no draw");
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = 1600)
    public void harvest_built_over_spot_draws_no_plasma(GameTestHelper h) {
        BlockPos totem = new BlockPos(8, 1, 8), ore = totem.offset(3, 0, 2);
        ShatterTotemBlockEntity be = harvestTotem(h, totem);
        Block oreBlock = tetriumOre();
        h.setBlock(ore, oreBlock);
        h.getLevel().destroyBlock(h.absolutePos(ore), false);
        h.setBlock(ore, Blocks.STONE); // built over before it could grow
        be.harvestRecord(h.absolutePos(ore), oreBlock.defaultBlockState()); // a second report of the same spot
        h.assertTrue(be.harvestWaiting() == 1, "one entry per spot, got " + be.harvestWaiting());
        h.startSequence()
                .thenWaitUntil(() -> h.assertTrue(be.harvestDraw() == 0 && be.harvestWaiting() == 1, "the built-over spot waits without drawing plasma: draw " + be.harvestDraw() + ", waiting " + be.harvestWaiting()))
                .thenExecute(() -> {
                    net.minecraft.nbt.CompoundTag sent = be.getUpdateTag();
                    h.assertTrue(!sent.contains("Harvest") && sent.contains("HarvestDraw") && sent.getInt("HarvestDraw") == 0, "clients get the server's draw (0), not the queue");
                    h.setBlock(ore, Blocks.AIR);
                })
                .thenWaitUntil(() -> h.assertBlock(ore, b -> b == oreBlock, "the ore grew once the spot was clear"))
                .thenWaitUntil(() -> h.assertTrue(be.harvestWaiting() == 0 && be.harvestDraw() == 0, "nothing left waiting"))
                .thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 1600)
    public void harvest_overlapping_totems_both_settle(GameTestHelper h) {
        // two Harvest totems cover the same ore: one grows it, the other forgets its entry instead of waiting forever
        BlockPos ore = new BlockPos(8, 1, 8);
        ShatterTotemBlockEntity a = harvestTotem(h, new BlockPos(4, 1, 4)), b = harvestTotem(h, new BlockPos(12, 1, 12));
        Block oreBlock = tetriumOre();
        h.setBlock(ore, oreBlock);
        h.getLevel().destroyBlock(h.absolutePos(ore), false);
        h.assertTrue(a.harvestWaiting() == 1 && b.harvestWaiting() == 1, "both totems saw it");
        h.succeedWhen(() -> {
            h.assertBlock(ore, x -> x == oreBlock, "the ore grew back");
            h.assertTrue(a.harvestWaiting() == 0 && b.harvestWaiting() == 0, "both queues empty: " + a.harvestWaiting() + ", " + b.harvestWaiting());
            h.assertTrue(a.harvestDraw() == 0 && b.harvestDraw() == 0, "neither draws plasma");
        });
    }

    @GameTest(template = EMPTY)
    public void harvest_waits_without_plasma_to_spare(GameTestHelper h) {
        // all in one go on the server thread, so the raised draw is back before any other test runs
        BlockPos totem = new BlockPos(8, 1, 8), ore = totem.offset(3, 0, 2);
        ShatterTotemBlockEntity be = harvestTotem(h, totem);
        Block oreBlock = tetriumOre();
        be.harvestRecord(h.absolutePos(ore), oreBlock.defaultBlockState(), h.getLevel().getGameTime() - 10_000); // mined long ago: due now
        h.setBlock(ore, Blocks.AIR);
        int full = be.plasmaOutput() + be.harvestDraw();
        int draw = BSPConfig.HARVEST_DRAW.get();
        try {
            BSPConfig.HARVEST_DRAW.set(full + 1); // more than the totem gives off
            be.harvestTick(h.getLevel());
            h.assertTrue(!be.harvestFed(), "the totem cannot spare the draw");
            h.assertBlock(ore, b -> b != oreBlock, "no growth while short of plasma");
            h.assertTrue(be.harvestWaiting() == 1, "the ore keeps waiting");
            h.assertTrue(be.harvestDraw() == 0 && be.plasmaOutput() == full, "nothing drawn: output " + be.plasmaOutput() + " of " + full);
        } finally {
            BSPConfig.HARVEST_DRAW.set(draw);
        }
        be.harvestTick(h.getLevel());
        h.assertBlock(ore, b -> b == oreBlock, "it grows once the plasma is there");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void harvest_waits_while_someone_stands_there(GameTestHelper h) {
        BlockPos totem = new BlockPos(8, 1, 8), ore = totem.offset(3, 0, 2);
        ShatterTotemBlockEntity be = harvestTotem(h, totem);
        Block oreBlock = tetriumOre();
        be.harvestRecord(h.absolutePos(ore), oreBlock.defaultBlockState(), h.getLevel().getGameTime() - 10_000); // due now
        var stand = h.spawn(net.minecraft.world.entity.EntityType.ARMOR_STAND, ore);
        be.harvestTick(h.getLevel());
        h.assertBlock(ore, b -> b != oreBlock, "no ore grown inside someone standing in the spot");
        h.assertTrue(be.harvestWaiting() == 1, "it keeps waiting");
        stand.discard();
        be.harvestTick(h.getLevel());
        h.assertBlock(ore, b -> b == oreBlock, "it grows once the spot is empty");
        h.succeed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 1600)
    public void harvest_waits_a_full_interval(GameTestHelper h) {
        BlockPos totem = new BlockPos(8, 1, 8), ore = totem.offset(3, 0, 2);
        ShatterTotemBlockEntity be = harvestTotem(h, totem);
        Block oreBlock = tetriumOre();
        h.setBlock(ore, oreBlock);
        long minedAt = h.getLevel().getGameTime();
        h.getLevel().destroyBlock(h.absolutePos(ore), false);
        be.harvestTick(h.getLevel()); // no ore has grown yet, so only the ore's own wait holds it back
        h.assertBlock(ore, b -> b != oreBlock, "not back the moment it was mined");
        h.startSequence()
                .thenWaitUntil(() -> h.assertBlock(ore, b -> b == oreBlock, "the ore grew back"))
                .thenExecute(() -> h.assertTrue(h.getLevel().getGameTime() - minedAt >= 600, "it waited the full 30 s: " + (h.getLevel().getGameTime() - minedAt) + " ticks"))
                .thenSucceed();
    }

    @GameTest(template = EMPTY)
    public void harvest_queue_survives_a_reload(GameTestHelper h) {
        BlockPos totem = new BlockPos(8, 1, 8), ore = totem.offset(3, 0, 2);
        ShatterTotemBlockEntity be = harvestTotem(h, totem);
        be.harvestRecord(h.absolutePos(ore), tetriumOre().defaultBlockState(), 100);
        be.harvestRecord(h.absolutePos(ore), tetriumOre().defaultBlockState(), 12_345); // taken again later: the wait counts from then
        be.harvestRecord(h.absolutePos(ore), tetriumOre().defaultBlockState(), 50); // an older report changes nothing
        h.assertTrue(be.harvestWaiting() == 1, "one entry per spot, got " + be.harvestWaiting());
        net.minecraft.nbt.CompoundTag saved = be.saveWithoutMetadata();
        // a block entity loaded with its chunk has no level yet when it reads its tag
        ShatterTotemBlockEntity fresh = new ShatterTotemBlockEntity(be.getBlockPos(), be.getBlockState());
        fresh.load(saved);
        h.assertTrue(fresh.harvestWaiting() == 1, "the waiting ore is still there after a reload, got " + fresh.harvestWaiting());
        long at = fresh.saveWithoutMetadata().getList("Harvest", net.minecraft.nbt.Tag.TAG_COMPOUND).getCompound(0).getLong("At");
        h.assertTrue(at == 12_345, "it keeps the time it was mined, got " + at);
        h.succeed();
    }

    // ------------------------------------------------------------------ cloaking

    @GameTest(template = EMPTY, timeoutTicks = 1600)
    public void cloak_shows_generated_land(GameTestHelper h) {
        // a totem with Cloaking in the middle of the plot and a gold block built nearby (the generator never makes one): outsiders must
        // see natural land there, not the gold. (The plot sits at the bottom of the test world on a floor the framework lays, so the
        // land shown is bedrock and deepslate; the real ground cannot be compared.)
        BlockPos totem = new BlockPos(12, 1, 12), built = totem.offset(3, 2, 0);
        h.setBlock(totem, ModBlocks.SHATTER_TOTEM.get());
        ShatterTotemBlockEntity be = entity(h, totem, ShatterTotemBlockEntity.class);
        be.setOwner(new TotemOwner(UUID.nameUUIDFromBytes("gametest".getBytes()), "Tester"));
        be.setUpgradeLevel(TotemUpgrades.Buff.CLOAKING, 1);
        h.setBlock(built, Blocks.GOLD_BLOCK);
        h.succeedWhen(() -> {
            h.assertTrue(be.cloak() != null, "snapshot made");
            h.assertTrue(be.cloak().contains(h.absolutePos(built)), "the built block is inside the cube");
            net.minecraft.world.level.block.state.BlockState over = be.cloak().at(h.absolutePos(built));
            h.assertTrue(!over.is(Blocks.GOLD_BLOCK), "the built gold block is replaced by generated land, got " + over);
            h.assertTrue(!over.hasBlockEntity(), "what is shown is natural land without machines, got " + over);
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = 940)
    public void extractor_moves_the_full_output(GameTestHelper h) {
        // Output 10 totem (6,000 mB/t), interface, one Illyrium cable into a port of a 3 x 3 x 3 tank: the face gives 1,000 mB/t, 20,000 mB a second
        BlockPos start = new BlockPos(1, 1, 2);
        totemOnExtractor(h, start, 10);
        h.setBlock(start.east(), ModBlocks.PLASMA_INTERFACE.get());
        h.setBlock(start.east(2), cable(TotemCableBlock.Kind.ILLYRIUM));
        BlockPos tank = new BlockPos(4, 0, 1), port = tank.offset(0, 1, 1);
        buildTank(h, tank, 3, 3, 3, Set.of(port), null);
        TankPartBlockEntity master = entity(h, tank, TankPartBlockEntity.class);
        h.assertTrue(master.isMaster(), "tank formed");
        afterTicking(h, 100, () -> {
            long before = master.stored();
            h.assertTrue(before > 0, "plasma arrived, stored " + before);
            afterTicking(h, 20, () -> {
                long gained = master.stored() - before;
                TankPortBlockEntity p = entity(h, port, TankPortBlockEntity.class);
                h.assertTrue(p.in() == 1000, "the port reads 1,000 mB/t, got " + p.in());
                h.assertTrue(gained == 20_000, "one second moved 20,000 mB, got " + gained);
                h.succeed();
            });
        });
    }

    // ------------------------------------------------------------------ machine times (balancing for 1.0, 2026-10-09)

    /**
     * One Tetrium Ore takes {@code tetrium_crucible.ticksPerOre} ticks on coal: nothing has come out 50 ticks before that, the base nuggets and
     * one slag have 30 ticks after. The shipped default must be 300. The timing itself is read from the loaded config, because the game
     * test server keeps a world copy in {@code run/world/serverconfig/bsp_core-server.toml} that does not follow a changed default.
     */
    @GameTest(template = EMPTY, timeoutTicks = 1900)
    public void tetrium_crucible_takes_300_ticks(GameTestHelper h) {
        h.assertTrue(com.mrgregles.bsp_core.BSPConfig.TCRUC_TICKS.getDefault() == 300, "the shipped default is 300 ticks per ore, got " + com.mrgregles.bsp_core.BSPConfig.TCRUC_TICKS.getDefault());
        int ticks = com.mrgregles.bsp_core.BSPConfig.TCRUC_TICKS.get();
        BlockPos p = new BlockPos(2, 1, 2);
        h.setBlock(p, ModBlocks.TETRIUM_CRUCIBLE.get());
        com.mrgregles.bsp_core.machine.TetriumCrucibleBlockEntity be = entity(h, p, com.mrgregles.bsp_core.machine.TetriumCrucibleBlockEntity.class);
        net.minecraft.world.item.Item raw = net.minecraftforge.registries.ForgeRegistries.ITEMS.getValue(new net.minecraft.resources.ResourceLocation(BSPCore.MODID, "raw_tetrium"));
        h.assertTrue(be.getItems().insertItem(0, new net.minecraft.world.item.ItemStack(raw), false).isEmpty(), "the ore slot takes Raw Tetrium");
        h.assertTrue(be.getItems().insertItem(1, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COAL), false).isEmpty(), "the fuel slot takes coal");
        afterTicking(h, ticks - 50, () -> h.assertTrue(be.getItems().getStackInSlot(2).isEmpty(), "no nuggets before " + ticks + " ticks"));
        afterTicking(h, ticks + 30, () -> {
            net.minecraft.world.item.ItemStack nuggets = be.getItems().getStackInSlot(2), slag = be.getItems().getStackInSlot(3);
            int base = com.mrgregles.bsp_core.BSPConfig.TCRUC_NUGGETS.get(); // no yield upgrades fitted
            h.assertTrue(nuggets.is(com.mrgregles.bsp_core.registry.ModItems.TETRIUM_NUGGET.get()) && nuggets.getCount() == base, base + " Tetrium Nuggets after " + ticks + " ticks, got " + nuggets);
            h.assertTrue(slag.is(com.mrgregles.bsp_core.registry.ModItems.TETRIUM_SLAG.get()) && slag.getCount() == 1, "one Tetrium Slag after " + ticks + " ticks, got " + slag);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ Plasma Injector (2026-10-10)

    /** Extractor and totem at {@code start} (Output {@code outputLevel}), an interface east of it, then Illyrium cables east up to {@code end} (exclusive). The injectors face down, so the line runs one block above them and the last cable sits over the port. */
    private static void plasmaLineTo(GameTestHelper h, BlockPos start, int outputLevel, BlockPos end) {
        totemOnExtractor(h, start, outputLevel);
        h.setBlock(start.east(), ModBlocks.PLASMA_INTERFACE.get());
        for (BlockPos p = start.east(2); p.getX() < end.getX(); p = p.east()) {
            h.setBlock(p, cable(TotemCableBlock.Kind.ILLYRIUM)); // 1,000 mB/t, so a 500 mB/t totem arrives in full
        }
    }

    private static void injectorDown(GameTestHelper h, BlockPos p) {
        h.setBlock(p, ModBlocks.PLASMA_INJECTOR.get().defaultBlockState().setValue(com.mrgregles.bsp_core.plasma.PlasmaInjectorBlock.FACING, net.minecraft.core.Direction.DOWN));
    }

    /** A vanilla furnace under a fed injector smelts in a third of its 200 ticks (Output 3 = 500 mB/t = x3); a plain one beside it has not finished. */
    @GameTest(template = EMPTY, timeoutTicks = 1700)
    public void injector_speeds_a_furnace(GameTestHelper h) {
        BlockPos start = new BlockPos(2, 3, 2), inj = new BlockPos(7, 2, 2), furnace = inj.below(), control = new BlockPos(7, 1, 6);
        plasmaLineTo(h, start, 3, inj.above().east());
        injectorDown(h, inj);
        h.setBlock(furnace, Blocks.FURNACE);
        h.setBlock(control, Blocks.FURNACE);
        h.setBlock(inj.east(), cable(TotemCableBlock.Kind.ILLYRIUM)); // a cable on a side: the injector only takes cables through its port
        // polled, not timed from the test's start: a test late in a big batch may wait 250 ticks or more before its chunk ticks
        pollThen(h, 700, () -> entity(h, inj, com.mrgregles.bsp_core.plasma.PlasmaInjectorBlockEntity.class).rate() >= 450, () -> {
            h.assertBlockProperty(inj.above(), TotemCableBlock.SIDES[net.minecraft.core.Direction.DOWN.ordinal()], true); // the cable over the port reaches into it
            h.assertBlockProperty(inj.east(), TotemCableBlock.SIDES[net.minecraft.core.Direction.WEST.ordinal()], false); // the side cable does not
            var injector = entity(h, inj, com.mrgregles.bsp_core.plasma.PlasmaInjectorBlockEntity.class);
            var served = injector.served(h.getLevel());
            h.assertTrue(served.block() == Blocks.FURNACE && !served.refused() && Math.abs(served.factor() - injector.factor()) < 1e-9, "Jade on the injector names the furnace at x" + injector.factor() + ", got " + served);
            for (BlockPos f : List.of(furnace, control)) {
                var fe = entity(h, f, net.minecraft.world.level.block.entity.FurnaceBlockEntity.class);
                fe.setItem(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.RAW_IRON));
                fe.setItem(1, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COAL));
            }
            afterTicking(h, 120, () -> {
                h.assertTrue(!entity(h, furnace, net.minecraft.world.level.block.entity.FurnaceBlockEntity.class).getItem(2).isEmpty(), "the injected furnace smelted within 120 ticks");
                h.assertTrue(entity(h, control, net.minecraft.world.level.block.entity.FurnaceBlockEntity.class).getItem(2).isEmpty(), "the plain furnace needs 200 ticks");
                h.succeed();
            });
        }, () -> h.fail("plasma arriving at the injector, got " + entity(h, inj, com.mrgregles.bsp_core.plasma.PlasmaInjectorBlockEntity.class).rate() + " mB/t"));
    }

    /** A Tetrium Crucible under a fed injector finishes an ore in a third of its ticks (300 -> 100); checked at half the plain time. */
    @GameTest(template = EMPTY, timeoutTicks = 1400)
    public void injector_speeds_the_tetrium_crucible(GameTestHelper h) {
        BlockPos start = new BlockPos(2, 3, 2), inj = new BlockPos(7, 2, 2), crucible = inj.below();
        plasmaLineTo(h, start, 3, inj.above().east());
        injectorDown(h, inj);
        h.setBlock(crucible, ModBlocks.TETRIUM_CRUCIBLE.get());
        int ticks = com.mrgregles.bsp_core.BSPConfig.TCRUC_TICKS.get();
        // polled, not timed from the test's start: a test late in a big batch may wait 250 ticks or more before its chunk ticks
        var be = entity(h, crucible, com.mrgregles.bsp_core.machine.TetriumCrucibleBlockEntity.class);
        pollThen(h, 700, () -> be.plasmaFactor() >= 2.9, () -> {
            net.minecraft.world.item.Item raw = net.minecraftforge.registries.ForgeRegistries.ITEMS.getValue(new net.minecraft.resources.ResourceLocation(BSPCore.MODID, "raw_tetrium"));
            be.getItems().insertItem(0, new net.minecraft.world.item.ItemStack(raw), false);
            be.getItems().insertItem(1, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COAL), false);
            long t0 = h.getLevel().getGameTime();
            pollThen(h, ticks / 2, () -> !be.getItems().getStackInSlot(2).isEmpty(), h::succeed,
                    () -> h.fail("nuggets out in half the plain time: none after " + (h.getLevel().getGameTime() - t0) + " ticks at x" + be.plasmaFactor()));
        }, () -> h.fail("the crucible reads x3 from its injector, got x" + be.plasmaFactor()));
    }

    /** An injector in a factory slice's Motivator cell gives that slice the curve's factor. */
    @GameTest(template = EMPTY, timeoutTicks = 1100)
    public void injector_boosts_a_factory_slice(GameTestHelper h) {
        BlockPos c = new BlockPos(10, 1, 10); // controller facing north: the slice runs south (back) from it
        h.setBlock(c, ModBlocks.COIN_FACTORY.get().defaultBlockState().setValue(com.mrgregles.bsp_core.coin.CoinFactoryBlock.FACING, net.minecraft.core.Direction.NORTH));
        h.setBlock(c.south(), ModBlocks.FACTORY_FRAME.get());
        h.setBlock(c.south(2), ModBlocks.FACTORY_BLANK_HATCH.get());
        h.setBlock(c.above(), ModBlocks.FACTORY_FRAME.get());
        h.setBlock(c.above().south(), ModBlocks.FACTORY_PRESS.get());
        h.setBlock(c.above().south(2), ModBlocks.FACTORY_POWER_PORT.get());
        BlockPos inj = c.above(2).south(2); // the back Motivator cell
        plasmaLineTo(h, new BlockPos(2, 4, 12), 3, inj.above().east());
        injectorDown(h, inj);
        afterTicking(h, 120, () -> {
            var slice = entity(h, c, com.mrgregles.bsp_core.coin.CoinFactoryBlockEntity.class);
            h.assertTrue(slice.isFormed(), "the slice is formed");
            h.assertTrue(slice.plasmaRate() >= 450, "the slice reads its injector, got " + slice.plasmaRate() + " mB/t");
            h.assertTrue(slice.plasmaFactor() >= 2.9, "x3 press speed, got x" + slice.plasmaFactor());
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ Overclock on machines (bug fix 2026-11-07)

    /** The factor a full feed gives with the totem's Overclock at {@code level}: the curve's top, scaled (x5 with Overclock IV by default). */
    private static double overclocked(int level) {
        return overclocked(com.mrgregles.bsp_core.plasma.PlasmaBoost.topRate(), level);
    }

    /** The factor {@code rate} mB/t gives with the totem's Overclock at {@code level}. */
    private static double overclocked(int rate, int level) {
        return com.mrgregles.bsp_core.plasma.PlasmaBoost.apply(com.mrgregles.bsp_core.plasma.PlasmaBoost.factor(rate), com.mrgregles.bsp_core.totem.TotemAuras.overclockScale(level));
    }

    /** Most of the feed arrives and the machine's figure is the curve at that rate with Overclock IV, not the plain curve. */
    private static boolean overclockedFeed(int rate, double factor) {
        return rate >= 450 && Math.abs(factor - overclocked(rate, 4)) < 1e-6 && factor > com.mrgregles.bsp_core.plasma.PlasmaBoost.factor(rate) + 0.5;
    }

    /** A Tetrium Crucible fed by an Output III totem with Overclock IV runs past the plain x3: it reads x5 and finishes an ore in under a third of its ticks. */
    @GameTest(template = EMPTY, timeoutTicks = 1400, batch = "overclock")
    public void overclock_speeds_the_tetrium_crucible_past_the_plasma_curve(GameTestHelper h) {
        BlockPos start = new BlockPos(2, 3, 2), inj = new BlockPos(7, 2, 2), crucible = inj.below();
        plasmaLineTo(h, start, 3, inj.above().east());
        entity(h, start.above(), ShatterTotemBlockEntity.class).setUpgradeLevel(TotemUpgrades.Buff.OVERCLOCK, 4);
        injectorDown(h, inj);
        h.setBlock(crucible, ModBlocks.TETRIUM_CRUCIBLE.get());
        int ticks = com.mrgregles.bsp_core.BSPConfig.TCRUC_TICKS.get();
        double want = overclocked(4), plain = com.mrgregles.bsp_core.plasma.PlasmaBoost.factor(com.mrgregles.bsp_core.plasma.PlasmaBoost.topRate());
        var be = entity(h, crucible, com.mrgregles.bsp_core.machine.TetriumCrucibleBlockEntity.class);
        pollThen(h, 700, () -> overclockedFeed(be.plasmaRate(), be.plasmaFactor()), () -> {
            net.minecraft.world.item.Item raw = net.minecraftforge.registries.ForgeRegistries.ITEMS.getValue(new net.minecraft.resources.ResourceLocation(BSPCore.MODID, "raw_tetrium"));
            be.getItems().insertItem(0, new net.minecraft.world.item.ItemStack(raw), false);
            be.getItems().insertItem(1, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COAL), false);
            var served = entity(h, inj, com.mrgregles.bsp_core.plasma.PlasmaInjectorBlockEntity.class).served(h.getLevel());
            h.assertTrue(served.block() == ModBlocks.TETRIUM_CRUCIBLE.get() && !served.refused() && Math.abs(served.factor() - be.plasmaFactor()) < 1e-9,
                    "Jade on the injector names the crucible at x" + be.plasmaFactor() + ", got " + served);
            long t0 = h.getLevel().getGameTime();
            int limit = (int) Math.floor(ticks / plain) - 10; // the plain plasma speed cannot make it in time
            pollThen(h, limit, () -> !be.getItems().getStackInSlot(2).isEmpty(), h::succeed,
                    () -> h.fail("nuggets out in " + limit + " ticks (x" + plain + " would need " + Math.round(ticks / plain) + "): none after "
                            + (h.getLevel().getGameTime() - t0) + " ticks at x" + be.plasmaFactor()));
        }, () -> h.fail("the crucible reads x" + want + " with Overclock IV, got x" + be.plasmaFactor() + " at " + be.plasmaRate() + " mB/t"));
    }

    /** A multiblock machine (the Totem Forge) with an injector on one of its parts takes the feeding totem's Overclock too. */
    @GameTest(template = EMPTY, timeoutTicks = 1100, batch = "overclock")
    public void overclock_speeds_a_multiblock_machine_through_a_part(GameTestHelper h) {
        BlockPos at = new BlockPos(9, 1, 6);
        var forge = buildTotemForge(h, at);
        // a top-layer part, as a position in the test's own frame: the controller's offset to it, added to where the controller stands
        BlockPos top = at.offset(forge.parts().stream().filter(p -> p.block() != net.minecraft.world.level.block.Blocks.AIR
                && p.pos().getY() == forge.getBlockPos().getY() + 2).findFirst().orElseThrow().pos().subtract(forge.getBlockPos()));
        BlockPos inj = top.above(), start = new BlockPos(inj.getX() - 5, inj.getY() + 1, inj.getZ());
        plasmaLineTo(h, start, 3, inj.above().east());
        entity(h, start.above(), ShatterTotemBlockEntity.class).setUpgradeLevel(TotemUpgrades.Buff.OVERCLOCK, 4);
        injectorDown(h, inj);
        double want = overclocked(4);
        pollThen(h, 800, () -> forge.isFormed() && overclockedFeed(forge.plasmaRate(), forge.plasmaFactor()), () -> {
                    var served = entity(h, inj, com.mrgregles.bsp_core.plasma.PlasmaInjectorBlockEntity.class).served(h.getLevel());
                    h.assertTrue(served.block() == ModBlocks.TOTEM_FORGE.get() && Math.abs(served.factor() - forge.plasmaFactor()) < 1e-9,
                            "Jade on the injector over a part names the Totem Forge at x" + forge.plasmaFactor() + ", got " + served);
                    h.succeed();
                },
                () -> {
                    var ie = entity(h, inj, com.mrgregles.bsp_core.plasma.PlasmaInjectorBlockEntity.class);
                    h.fail("the formed forge reads x" + want + " with Overclock IV, got x" + forge.plasmaFactor() + " at " + forge.plasmaRate() + " mB/t (formed " + forge.isFormed()
                            + "; injector rate " + ie.rate() + " x" + ie.factor() + ", aims at " + ie.target().toShortString() + " = " + h.getLevel().getBlockState(ie.target()).getBlock()
                            + "; part " + h.absolutePos(top).toShortString() + ")");
                });
    }

    /** A Coin Factory slice fed by an Overclock IV totem presses at x5, and its screen's synced value says so (it showed the plain x3). */
    @GameTest(template = EMPTY, timeoutTicks = 1100, batch = "overclock")
    public void overclock_speeds_a_factory_slice_and_its_screen_says_so(GameTestHelper h) {
        BlockPos c = new BlockPos(10, 1, 10); // controller facing north: the slice runs south (back) from it
        h.setBlock(c, ModBlocks.COIN_FACTORY.get().defaultBlockState().setValue(com.mrgregles.bsp_core.coin.CoinFactoryBlock.FACING, net.minecraft.core.Direction.NORTH));
        h.setBlock(c.south(), ModBlocks.FACTORY_FRAME.get());
        h.setBlock(c.south(2), ModBlocks.FACTORY_BLANK_HATCH.get());
        h.setBlock(c.above(), ModBlocks.FACTORY_FRAME.get());
        h.setBlock(c.above().south(), ModBlocks.FACTORY_PRESS.get());
        h.setBlock(c.above().south(2), ModBlocks.FACTORY_POWER_PORT.get());
        BlockPos inj = c.above(2).south(2); // the back Motivator cell
        plasmaLineTo(h, new BlockPos(2, 4, 12), 3, inj.above().east());
        entity(h, new BlockPos(2, 5, 12), ShatterTotemBlockEntity.class).setUpgradeLevel(TotemUpgrades.Buff.OVERCLOCK, 4);
        injectorDown(h, inj);
        double want = overclocked(4);
        var slice = entity(h, c, com.mrgregles.bsp_core.coin.CoinFactoryBlockEntity.class);
        pollThen(h, 800, () -> slice.isFormed() && overclockedFeed(slice.plasmaRate(), slice.plasmaFactor()), () -> {
            var player = com.mrgregles.bsp_core.gametest.MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
            var menu = new com.mrgregles.bsp_core.coin.CoinFactoryMenu(0, player.getInventory(), slice, List.of(slice));
            h.assertTrue(Math.abs(menu.plasmaFactor(0) - slice.plasmaFactor()) < 0.01, "the screen gets the lane's x" + slice.plasmaFactor() + ", got x" + menu.plasmaFactor(0));
            h.assertTrue(menu.plasmaRate(0) == slice.plasmaRate(), "the screen still gets the mB/t");
            var served = entity(h, inj, com.mrgregles.bsp_core.plasma.PlasmaInjectorBlockEntity.class).served(h.getLevel());
            h.assertTrue(served.block() == ModBlocks.COIN_FACTORY.get() && Math.abs(served.factor() - slice.plasmaFactor()) < 1e-9,
                    "Jade on the injector in the Motivator cell names the factory at x" + slice.plasmaFactor() + ", got " + served);
            h.succeed();
        }, () -> h.fail("the slice reads x" + want + " with Overclock IV, got x" + slice.plasmaFactor() + " at " + slice.plasmaRate() + " mB/t"));
    }

    /**
     * A Coin Factory slice fed by an Overclock IV totem presses at x5 by the clock, and still counts its unloaded time at x5 after its
     * chunk reloads. The press runs on the wall clock: on load the slice catches up on the time it was away at its saved speed, and
     * the Overclock part of that speed was not saved, so a factory left alone (the usual case: a press takes hours) gained nothing from it.
     */
    @GameTest(template = EMPTY, timeoutTicks = 1100, batch = "overclock")
    public void overclock_presses_coins_faster_and_keeps_it_through_a_reload(GameTestHelper h) {
        BlockPos c = new BlockPos(10, 1, 10);
        h.setBlock(c, ModBlocks.COIN_FACTORY.get().defaultBlockState().setValue(com.mrgregles.bsp_core.coin.CoinFactoryBlock.FACING, net.minecraft.core.Direction.NORTH));
        h.setBlock(c.south(), ModBlocks.FACTORY_FRAME.get());
        h.setBlock(c.south(2), ModBlocks.FACTORY_BLANK_HATCH.get());
        h.setBlock(c.above(), ModBlocks.FACTORY_FRAME.get());
        h.setBlock(c.above().south(), ModBlocks.FACTORY_PRESS.get());
        h.setBlock(c.above().south(2), ModBlocks.FACTORY_POWER_PORT.get());
        BlockPos inj = c.above(2).south(2);
        plasmaLineTo(h, new BlockPos(2, 4, 12), 3, inj.above().east());
        entity(h, new BlockPos(2, 5, 12), ShatterTotemBlockEntity.class).setUpgradeLevel(TotemUpgrades.Buff.OVERCLOCK, 4);
        injectorDown(h, inj);
        double want = overclocked(4);
        var slice = entity(h, c, com.mrgregles.bsp_core.coin.CoinFactoryBlockEntity.class);
        pollThen(h, 800, () -> slice.isFormed() && overclockedFeed(slice.plasmaRate(), slice.plasmaFactor()), () -> {
            var tier = com.mrgregles.bsp_core.coin.CoinTier.values()[0];
            for (int i = 0; i < 1000 && slice.poolStored() < tier.energyPerCoin(); i++) {
                slice.poolReceive(Integer.MAX_VALUE, false);
            }
            slice.getItems().setStackInSlot(com.mrgregles.bsp_core.coin.CoinFactoryBlockEntity.SLOT_INPUT, new net.minecraft.world.item.ItemStack(com.mrgregles.bsp_core.registry.ModItems.BLANKS.get(tier).get()));
            long t0 = System.currentTimeMillis(), span = 600_000; // ten minutes of the clock, handed to the slice by hand
            slice.advance(t0);
            h.assertTrue(slice.getJobTier() == tier, "a press started: " + slice.getJobTier() + ", pool " + slice.poolStored() + " of " + tier.energyPerCoin());
            double speed = slice.plasmaFactor() / (1.0 - slice.totalReduction()), press = tier.pressMillis();
            double p0 = slice.progressFraction();
            slice.advance(t0 + span);
            double loaded = (slice.progressFraction() - p0) * press / span;
            h.assertTrue(Math.abs(loaded - speed) < 0.02 * speed, "ten minutes loaded press at x" + speed + ", got x" + loaded);
            // the chunk was unloaded for ten minutes and loads again: a new block entity from the saved data, saved ten minutes ago by the
            // clock, with the injector not fed yet (here: gone). The slice's own ticks then run the real load order (structure check, then
            // the once-a-second speed check) and must count the time away at the saved x5 before dropping to x1.
            double saved = slice.plasmaFactor();
            BlockPos at = h.absolutePos(c);
            var tag = slice.saveWithFullMetadata();
            tag.putLong("LastUpdateMs", System.currentTimeMillis() - span);
            h.setBlock(inj, Blocks.AIR);
            var fresh = (com.mrgregles.bsp_core.coin.CoinFactoryBlockEntity) net.minecraft.world.level.block.entity.BlockEntity.loadStatic(at, h.getLevel().getBlockState(at), tag);
            h.assertTrue(fresh != null, "the slice loads from its saved data");
            h.getLevel().setBlockEntity(fresh);
            h.assertTrue(Math.abs(fresh.plasmaFactor() - saved) < 1e-9, "the reloaded slice keeps x" + saved + ", got x" + fresh.plasmaFactor());
            double p1 = fresh.progressFraction();
            pollThen(h, 80, () -> fresh.plasmaFactor() < 1.0 + 1e-9, () -> {
                double away = (fresh.progressFraction() - p1) * press / span; // the few real seconds since at x1 are well inside the margin
                h.assertTrue(Math.abs(away - speed) < 0.02 * speed, "ten minutes away counted at x" + speed + " after the reload, got x" + away);
                h.succeed();
            }, () -> h.fail("with its injector gone the reloaded slice drops to x1 within its own ticks, still x" + fresh.plasmaFactor()));
        }, () -> h.fail("the slice reads x" + want + " with Overclock IV, got x" + slice.plasmaFactor() + " at " + slice.plasmaRate() + " mB/t"));
    }

    /**
     * Jade's lookup for an injector: on an unassembled factory slice or Totem Forge it names the machine as not assembled (not "cannot be
     * sped up"), and on another mod's machine with two injectors it gives the machine's total from both.
     */
    @GameTest(template = EMPTY, timeoutTicks = 200, batch = "overclock")
    public void injector_jade_names_unassembled_machines_and_sums_a_furnace(GameTestHelper h) {
        BlockPos c = new BlockPos(3, 1, 3); // a factory controller alone, with an injector in its first Motivator cell
        h.setBlock(c, ModBlocks.COIN_FACTORY.get().defaultBlockState().setValue(com.mrgregles.bsp_core.coin.CoinFactoryBlock.FACING, net.minecraft.core.Direction.NORTH));
        injectorDown(h, c.above(2));
        BlockPos forgeAt = new BlockPos(12, 1, 3); // a Totem Forge controller alone, with an injector on it
        h.setBlock(forgeAt, ModBlocks.TOTEM_FORGE.get().defaultBlockState().setValue(com.mrgregles.bsp_core.machine.MachineBlock.FACING, net.minecraft.core.Direction.NORTH));
        h.setBlock(forgeAt.north(), ModBlocks.PLASMA_INJECTOR.get().defaultBlockState().setValue(com.mrgregles.bsp_core.plasma.PlasmaInjectorBlock.FACING, net.minecraft.core.Direction.SOUTH));
        BlockPos furnace = new BlockPos(3, 1, 14); // a vanilla furnace with an injector above and one beside, both fed 500 mB/t (no Overclock)
        h.setBlock(furnace, Blocks.FURNACE);
        injectorDown(h, furnace.above());
        h.setBlock(furnace.east(), ModBlocks.PLASMA_INJECTOR.get().defaultBlockState().setValue(com.mrgregles.bsp_core.plasma.PlasmaInjectorBlock.FACING, net.minecraft.core.Direction.WEST));
        afterTicking(h, 5, () -> {
            var slice = entity(h, c.above(2), com.mrgregles.bsp_core.plasma.PlasmaInjectorBlockEntity.class).served(h.getLevel());
            h.assertTrue(slice.block() == ModBlocks.COIN_FACTORY.get() && slice.unformed() && !slice.refused(), "an unassembled slice is named as not assembled: " + slice);
            var forge = entity(h, forgeAt.north(), com.mrgregles.bsp_core.plasma.PlasmaInjectorBlockEntity.class).served(h.getLevel());
            h.assertTrue(forge.block() == ModBlocks.TOTEM_FORGE.get() && forge.unformed(), "an unassembled Totem Forge is named as not assembled: " + forge);
            int[] none = new int[TotemUpgrades.Buff.values().length];
            for (BlockPos p : List.of(furnace.above(), furnace.east())) {
                entity(h, p, com.mrgregles.bsp_core.plasma.PlasmaInjectorBlockEntity.class).feed(h.absolutePos(new BlockPos(0, 1, 0)), none, 0, 500,
                        com.mrgregles.bsp_core.plasma.PlasmaBoost.topRate() * 20, new com.mrgregles.bsp_core.plasma.PlasmaAccess(), null);
            }
            var one = entity(h, furnace.above(), com.mrgregles.bsp_core.plasma.PlasmaInjectorBlockEntity.class);
            var served = one.served(h.getLevel());
            double total = 1.0 + 2 * (one.factor() - 1.0);
            h.assertTrue(served.block() == Blocks.FURNACE && !served.unformed() && Math.abs(served.factor() - total) < 1e-9, "two x" + one.factor() + " injectors give the furnace x" + total + ": " + served);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ the bank

    private static net.minecraft.server.MinecraftServer server(GameTestHelper h) {
        return h.getLevel().getServer();
    }

    @GameTest(template = EMPTY)
    public void bank_gives_starting_pieces_once(GameTestHelper h) {
        UUID id = UUID.randomUUID();
        long starting = com.mrgregles.bsp_core.BSPConfig.BANK_STARTING_PIECES.get();
        boolean[] first = new boolean[2];
        com.mrgregles.bsp_core.bank.Bank.ensure(server(h), id, "Tester", g -> first[0] = g);
        com.mrgregles.bsp_core.bank.Bank.ensure(server(h), id, "Tester", g -> first[1] = g);
        h.assertTrue(first[0] && !first[1], "the starting pieces are given on the first join only");
        h.assertTrue(com.mrgregles.bsp_core.bank.Bank.pieces(server(h), id) == starting, "balance is the starting amount once: " + com.mrgregles.bsp_core.bank.Bank.pieces(server(h), id));
        h.assertTrue(com.mrgregles.bsp_core.bank.Bank.account(server(h), id).name.equals("Tester"), "the name is kept");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void bank_pay_moves_pieces_and_refuses_a_shortfall(GameTestHelper h) {
        UUID a = UUID.randomUUID(), b = UUID.randomUUID();
        var server = server(h);
        com.mrgregles.bsp_core.bank.Bank.ensure(server, a, "Alice", g -> {});
        com.mrgregles.bsp_core.bank.Bank.ensure(server, b, "Bob", g -> {});
        long start = com.mrgregles.bsp_core.bank.Bank.pieces(server, a);
        com.mrgregles.bsp_core.bank.BankResult[] r = new com.mrgregles.bsp_core.bank.BankResult[3];
        com.mrgregles.bsp_core.bank.Bank.transfer(server, a, b, 300, x -> r[0] = x);
        h.assertTrue(r[0].ok() && r[0].pieces() == start - 300, "paid 300: " + r[0]);
        h.assertTrue(com.mrgregles.bsp_core.bank.Bank.pieces(server, b) == start + 300, "Bob received 300");
        com.mrgregles.bsp_core.bank.Bank.transfer(server, a, b, start, x -> r[1] = x);
        h.assertTrue(!r[1].ok() && r[1].key().equals("short"), "cannot pay more than the balance: " + r[1]);
        h.assertTrue(com.mrgregles.bsp_core.bank.Bank.pieces(server, a) == start - 300, "a refused payment takes nothing");
        com.mrgregles.bsp_core.bank.Bank.transfer(server, a, a, 1, x -> r[2] = x);
        h.assertTrue(!r[2].ok() && r[2].key().equals("self"), "no paying yourself");
        var log = com.mrgregles.bsp_core.bank.Bank.account(server, a);
        com.mrgregles.bsp_core.bank.Bank.log(server, a, list -> {
            h.assertTrue(list.get(0).type() == com.mrgregles.bsp_core.bank.BankTransaction.Type.PAID && list.get(0).pieces() == -300 && list.get(0).with().equals("Bob"), "Alice's newest log line is the payment: " + list.get(0));
        });
        com.mrgregles.bsp_core.bank.Bank.log(server, b, list -> {
            h.assertTrue(list.get(0).type() == com.mrgregles.bsp_core.bank.BankTransaction.Type.RECEIVED && list.get(0).pieces() == 300 && list.get(0).with().equals("Alice"), "Bob's newest log line is the receipt: " + list.get(0));
        });
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void bank_refuses_payments_when_toggled_off(GameTestHelper h) {
        UUID a = UUID.randomUUID(), b = UUID.randomUUID();
        var server = server(h);
        com.mrgregles.bsp_core.bank.Bank.ensure(server, a, "Alice", g -> {});
        com.mrgregles.bsp_core.bank.Bank.ensure(server, b, "Bob", g -> {});
        com.mrgregles.bsp_core.bank.Bank.setAcceptPay(server, b, false);
        com.mrgregles.bsp_core.bank.BankResult[] r = new com.mrgregles.bsp_core.bank.BankResult[1];
        com.mrgregles.bsp_core.bank.Bank.transfer(server, a, b, 10, x -> r[0] = x);
        h.assertTrue(!r[0].ok() && r[0].key().equals("refused"), "Bob refuses: " + r[0]);
        com.mrgregles.bsp_core.bank.Bank.setAcceptPay(server, b, true);
        com.mrgregles.bsp_core.bank.Bank.transfer(server, a, b, 10, x -> r[0] = x);
        h.assertTrue(r[0].ok(), "Bob accepts again");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void bank_converts_coins_one_way_and_keeps_banked_coins_by_tier(GameTestHelper h) {
        var server = server(h);
        var player = h.makeMockPlayer();
        UUID id = player.getUUID();
        com.mrgregles.bsp_core.bank.Bank.ensure(server, id, "Carol", g -> {});
        long start = com.mrgregles.bsp_core.bank.Bank.pieces(server, id);
        var copper = com.mrgregles.bsp_core.coin.CoinTier.COPPER;
        var diamond = com.mrgregles.bsp_core.coin.CoinTier.DIAMOND;
        player.getInventory().add(new net.minecraft.world.item.ItemStack(copper.coin(), 5));
        player.getInventory().add(new net.minecraft.world.item.ItemStack(diamond.coin(), 2));
        com.mrgregles.bsp_core.bank.BankResult[] r = new com.mrgregles.bsp_core.bank.BankResult[1];
        // convert two Copper coins: pieces rise by the rate, the coins are gone from the inventory and are not in the bank
        com.mrgregles.bsp_core.bank.Bank.depositCoins(server, player, copper, 2, true, x -> r[0] = x);
        long perCopper = com.mrgregles.bsp_core.bank.Bank.piecesPerCoin(copper);
        h.assertTrue(r[0].ok() && r[0].pieces() == start + 2 * perCopper, "two Copper coins became " + (2 * perCopper) + " pieces: " + r[0]);
        h.assertTrue(player.getInventory().countItem(copper.coin()) == 3, "three Copper coins left in hand");
        h.assertTrue(com.mrgregles.bsp_core.bank.Bank.account(server, id).coins(copper) == 0, "converted coins are not banked");
        // keep two Diamond coins in the bank: pieces unchanged, the ledger holds them, the rate scales with the tier
        com.mrgregles.bsp_core.bank.Bank.depositCoins(server, player, diamond, 2, false, x -> r[0] = x);
        h.assertTrue(r[0].ok() && r[0].pieces() == start + 2 * perCopper, "banking coins changes no pieces");
        h.assertTrue(com.mrgregles.bsp_core.bank.Bank.account(server, id).coins(diamond) == 2 && player.getInventory().countItem(diamond.coin()) == 0, "the two Diamond coins are in the bank");
        h.assertTrue(com.mrgregles.bsp_core.bank.Bank.piecesPerCoin(diamond) == perCopper * diamond.value(), "a Diamond coin is worth its coin value in pieces");
        // more coins than held: refused, nothing taken
        com.mrgregles.bsp_core.bank.Bank.depositCoins(server, player, copper, 4, true, x -> r[0] = x);
        h.assertTrue(!r[0].ok() && r[0].key().equals("coins_short") && player.getInventory().countItem(copper.coin()) == 3, "cannot deposit coins you do not hold");
        // withdraw one Diamond coin back as an item; a second withdrawal of two is refused
        com.mrgregles.bsp_core.bank.Bank.withdrawCoins(server, player, diamond, 1, x -> r[0] = x);
        h.assertTrue(r[0].ok() && player.getInventory().countItem(diamond.coin()) == 1 && com.mrgregles.bsp_core.bank.Bank.account(server, id).coins(diamond) == 1, "one Diamond coin came back");
        com.mrgregles.bsp_core.bank.Bank.withdrawCoins(server, player, diamond, 2, x -> r[0] = x);
        h.assertTrue(!r[0].ok() && r[0].key().equals("short"), "cannot withdraw more than the bank holds");
        // the shop price of a coin is the conversion value plus the markup
        long markup = com.mrgregles.bsp_core.BSPConfig.BANK_COIN_MARKUP_PERCENT.get();
        h.assertTrue(com.mrgregles.bsp_core.bank.Bank.coinSalePrice(copper) == perCopper * (100 + markup) / 100, "coin sale price carries the markup");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void bank_api_charges_and_credits(GameTestHelper h) {
        var server = server(h);
        UUID id = UUID.randomUUID();
        com.mrgregles.bsp_core.bank.Bank.ensure(server, id, "Dave", g -> {});
        long start = com.mrgregles.bsp_core.api.BspBank.balance(server, id);
        boolean[] ok = new boolean[2];
        com.mrgregles.bsp_core.api.BspBank.charge(server, id, start + 1, "Region Guard", "a plot", x -> ok[0] = x);
        h.assertTrue(!ok[0] && com.mrgregles.bsp_core.api.BspBank.balance(server, id) == start, "a charge above the balance fails and takes nothing");
        com.mrgregles.bsp_core.api.BspBank.charge(server, id, 200, "Region Guard", "a plot", x -> ok[0] = x);
        com.mrgregles.bsp_core.api.BspBank.credit(server, id, 50, "Region Guard", "refund", x -> ok[1] = x);
        h.assertTrue(ok[0] && ok[1] && com.mrgregles.bsp_core.api.BspBank.balance(server, id) == start - 150, "charged 200 and credited 50");
        com.mrgregles.bsp_core.bank.Bank.log(server, id, list -> h.assertTrue(list.size() == 3 && list.get(0).type() == com.mrgregles.bsp_core.bank.BankTransaction.Type.SOLD
                && list.get(1).type() == com.mrgregles.bsp_core.bank.BankTransaction.Type.BOUGHT && list.get(2).type() == com.mrgregles.bsp_core.bank.BankTransaction.Type.GRANT, "the log holds grant, purchase, refund newest first"));
        h.succeed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 900)
    public void bank_atm_is_two_halves_that_stand_and_fall_together(GameTestHelper h) {
        BlockPos lower = new BlockPos(5, 1, 5), upper = lower.above();
        var block = com.mrgregles.bsp_core.registry.ModBlocks.BANK_ATM.get();
        var state = block.defaultBlockState().setValue(com.mrgregles.bsp_core.bank.BankAtmBlock.FACING, net.minecraft.core.Direction.EAST);
        h.setBlock(lower, state);
        h.setBlock(upper, state.setValue(com.mrgregles.bsp_core.bank.BankAtmBlock.HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER));
        h.assertTrue(h.getBlockEntity(lower) instanceof com.mrgregles.bsp_core.bank.BankAtmBlockEntity, "the lower half has the block entity");
        h.assertTrue(h.getBlockEntity(upper) == null, "the upper half has none");
        h.assertTrue(state.getLightEmission(h.getLevel(), h.absolutePos(lower)) == 7, "it gives off light like a machine");
        h.setBlock(upper, Blocks.AIR);
        afterTicking(h, 2, () -> {
            h.assertBlock(lower, b -> b == Blocks.AIR, () -> "taking the upper half away removes the lower half too");
            h.succeed();
        });
    }

    @GameTest(template = EMPTY)
    public void bank_shopping_network_is_bought_with_coins_and_reset_by_admins(GameTestHelper h) {
        var server = server(h);
        var player = h.makeMockPlayer();
        UUID id = player.getUUID();
        com.mrgregles.bsp_core.bank.Bank.ensure(server, id, "Erin", g -> {});
        com.mrgregles.bsp_core.bank.BankResult[] r = new com.mrgregles.bsp_core.bank.BankResult[1];
        com.mrgregles.bsp_core.bank.Bank.unlockRemote(server, player, x -> r[0] = x);
        h.assertTrue(!r[0].ok() && r[0].key().equals("coins_unlock"), "no coins, no unlock: " + r[0]);
        int cost = com.mrgregles.bsp_core.bank.Bank.remoteUnlockCoins();
        var tier = com.mrgregles.bsp_core.bank.Bank.remoteUnlockTier();
        h.assertTrue(cost == 12 && tier == com.mrgregles.bsp_core.coin.CoinTier.NETHERITE, "the default price is 12 Netherite coins");
        player.getInventory().add(new net.minecraft.world.item.ItemStack(com.mrgregles.bsp_core.coin.CoinTier.ILLYRIUM.coin(), 64));
        com.mrgregles.bsp_core.bank.Bank.unlockRemote(server, player, x -> r[0] = x);
        h.assertTrue(!r[0].ok() && r[0].key().equals("coins_unlock"), "other tiers do not pay for it, whatever their value");
        player.getInventory().add(new net.minecraft.world.item.ItemStack(tier.coin(), cost + 2));
        com.mrgregles.bsp_core.bank.Bank.unlockRemote(server, player, x -> r[0] = x);
        h.assertTrue(r[0].ok() && com.mrgregles.bsp_core.bank.Bank.account(server, id).remoteShops, "unlocked with coins");
        h.assertTrue(player.getInventory().countItem(tier.coin()) == 2, "the coins were taken: " + player.getInventory().countItem(tier.coin()));
        com.mrgregles.bsp_core.bank.Bank.unlockRemote(server, player, x -> r[0] = x);
        h.assertTrue(!r[0].ok() && r[0].key().equals("already"), "cannot buy it twice");
        int n = com.mrgregles.bsp_core.bank.Bank.resetRemoteAll(server);
        h.assertTrue(n >= 1 && !com.mrgregles.bsp_core.bank.Bank.account(server, id).remoteShops, "the admin reset clears it");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void deposit_box_rent_slots_expiry_and_holding_fee(GameTestHelper h) {
        var server = server(h);
        var player = h.makeMockPlayer();
        UUID id = player.getUUID();
        var B = com.mrgregles.bsp_core.bank.DepositBox.class;
        com.mrgregles.bsp_core.bank.Bank.ensure(server, id, "Fay", g -> {});
        com.mrgregles.bsp_core.bank.Bank.give(server, id, 100_000, com.mrgregles.bsp_core.bank.BankTransaction.Type.ADMIN, "test", "", r -> {});
        var a = com.mrgregles.bsp_core.bank.Bank.account(server, id);
        long now = System.currentTimeMillis(), rent = com.mrgregles.bsp_core.bank.DepositBox.rentPerDay(), fee = com.mrgregles.bsp_core.bank.DepositBox.feePerDay(), step = com.mrgregles.bsp_core.bank.DepositBox.slotStepPieces();
        h.assertTrue(com.mrgregles.bsp_core.bank.DepositBox.state(a, now) == com.mrgregles.bsp_core.bank.DepositBox.State.NONE, "no box yet");
        com.mrgregles.bsp_core.bank.BankResult[] r = new com.mrgregles.bsp_core.bank.BankResult[1];
        com.mrgregles.bsp_core.bank.DepositBox.addSlots(server, player, -1, x -> r[0] = x);
        h.assertTrue(!r[0].ok() && r[0].key().equals("closed"), "no slots before renting");
        long before = a.pieces;
        com.mrgregles.bsp_core.bank.DepositBox.rent(server, player, 7, -1, x -> r[0] = x);
        h.assertTrue(r[0].ok() && com.mrgregles.bsp_core.bank.DepositBox.state(a, now) == com.mrgregles.bsp_core.bank.DepositBox.State.OPEN && a.boxSlots == 6, "rented: open with 6 slots");
        h.assertTrue(a.pieces == before - 7 * rent, "7 days cost 7 x rent: " + (before - a.pieces));
        h.assertTrue(com.mrgregles.bsp_core.bank.DepositBox.daysLeft(a, System.currentTimeMillis()) == 7, "7 days left: " + com.mrgregles.bsp_core.bank.DepositBox.daysLeft(a, System.currentTimeMillis()));
        a.box.setStackInSlot(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_INGOT, 5));
        for (int i = 0; i < 4; i++) {
            com.mrgregles.bsp_core.bank.DepositBox.addSlots(server, player, -1, x -> r[0] = x);
        }
        h.assertTrue(a.boxSlots == 18, "three purchases reach 18: " + a.boxSlots);
        com.mrgregles.bsp_core.bank.DepositBox.addSlots(server, player, -1, x -> r[0] = x);
        h.assertTrue(!r[0].ok() && r[0].key().equals("full"), "no more than 18");
        h.assertTrue(a.pieces == before - 7 * rent - 4 * step, "four slot steps paid: " + (before - a.pieces));
        // the rent runs out five days ago
        a.boxUntilMs = now - 5 * com.mrgregles.bsp_core.bank.DepositBox.DAY_MS + 1000;
        h.assertTrue(com.mrgregles.bsp_core.bank.DepositBox.state(a, now) == com.mrgregles.bsp_core.bank.DepositBox.State.EXPIRED, "expired");
        h.assertTrue(com.mrgregles.bsp_core.bank.DepositBox.lapsedDays(a, now) == 5, "five lapsed days: " + com.mrgregles.bsp_core.bank.DepositBox.lapsedDays(a, now));
        h.assertTrue(com.mrgregles.bsp_core.bank.DepositBox.rentCost(a, now, 7) == 7 * rent + 5 * fee, "owed is rent plus the holding fee");
        h.assertTrue(a.box.getStackInSlot(0).getCount() == 5, "the items are kept while expired");
        before = a.pieces;
        com.mrgregles.bsp_core.bank.DepositBox.rent(server, player, 7, -1, x -> r[0] = x);
        h.assertTrue(r[0].ok() && com.mrgregles.bsp_core.bank.DepositBox.state(a, System.currentTimeMillis()) == com.mrgregles.bsp_core.bank.DepositBox.State.OPEN && a.boxSlots == 18, "open again with the slots kept");
        h.assertTrue(a.pieces == before - 7 * rent - 5 * fee, "paid rent and fee: " + (before - a.pieces));
        // paying with coins: one Copper covers 7 days and the change comes back as pieces
        before = a.pieces;
        player.getInventory().add(new net.minecraft.world.item.ItemStack(com.mrgregles.bsp_core.coin.CoinTier.COPPER.coin(), 1));
        com.mrgregles.bsp_core.bank.DepositBox.rent(server, player, 7, com.mrgregles.bsp_core.coin.CoinTier.COPPER.ordinal(), x -> r[0] = x);
        long perCopper = com.mrgregles.bsp_core.bank.Bank.piecesPerCoin(com.mrgregles.bsp_core.coin.CoinTier.COPPER);
        h.assertTrue(r[0].ok() && player.getInventory().countItem(com.mrgregles.bsp_core.coin.CoinTier.COPPER.coin()) == 0, "the coin was taken");
        h.assertTrue(a.pieces == before + perCopper - 7 * rent, "change credited as pieces: " + (a.pieces - before));
        h.assertTrue(com.mrgregles.bsp_core.bank.DepositBox.daysLeft(a, System.currentTimeMillis()) == 14, "14 days left: " + com.mrgregles.bsp_core.bank.DepositBox.daysLeft(a, System.currentTimeMillis()));
        com.mrgregles.bsp_core.bank.DepositBox.rent(server, player, 400, -1, x -> r[0] = x);
        h.assertTrue(!r[0].ok() && r[0].key().equals("days"), "cannot rent past the limit");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void deposit_box_refuses_coins_and_totems(GameTestHelper h) {
        h.assertTrue(!com.mrgregles.bsp_core.bank.DepositBox.allowed(new net.minecraft.world.item.ItemStack(com.mrgregles.bsp_core.coin.CoinTier.GOLD.coin())), "no coins");
        h.assertTrue(!com.mrgregles.bsp_core.bank.DepositBox.allowed(new net.minecraft.world.item.ItemStack(com.mrgregles.bsp_core.registry.ModItems.SHATTER_TOTEM.get())), "no totems");
        h.assertTrue(com.mrgregles.bsp_core.bank.DepositBox.allowed(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND)), "anything else is fine");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void redis_link_speaks_resp_and_ignores_its_own_messages(GameTestHelper h) throws java.io.IOException {
        byte[] cmd = com.mrgregles.bsp_core.storage.RedisLink.encode("PUBLISH", "bsp_core", "bank:hub:abc");
        h.assertTrue(new String(cmd, java.nio.charset.StandardCharsets.UTF_8).equals("*3\r\n$7\r\nPUBLISH\r\n$8\r\nbsp_core\r\n$12\r\nbank:hub:abc\r\n"), "a command is a RESP array of bulk strings");
        String reply = "*3\r\n$7\r\nmessage\r\n$8\r\nbsp_core\r\n$14\r\nbox:survival:x\r\n+OK\r\n:5\r\n$-1\r\n";
        java.io.InputStream in = new java.io.ByteArrayInputStream(reply.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        Object v = com.mrgregles.bsp_core.storage.RedisLink.decode(in);
        h.assertTrue(v instanceof java.util.List<?> l && l.size() == 3 && "message".equals(l.get(0)) && "box:survival:x".equals(l.get(2)), "a published message decodes as a three-part array: " + v);
        h.assertTrue("OK".equals(com.mrgregles.bsp_core.storage.RedisLink.decode(in)), "simple strings decode");
        h.assertTrue("5".equals(com.mrgregles.bsp_core.storage.RedisLink.decode(in)), "integers decode");
        h.assertTrue(com.mrgregles.bsp_core.storage.RedisLink.decode(in) == null, "a null bulk decodes as null");
        boolean threw = false;
        try {
            com.mrgregles.bsp_core.storage.RedisLink.decode(new java.io.ByteArrayInputStream("-ERR no\r\n".getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (java.io.IOException e) {
            threw = true;
        }
        h.assertTrue(threw, "an error reply throws");
        h.assertTrue(com.mrgregles.bsp_core.storage.RedisLink.parse("bank:hub:abc", "hub") == null, "a server ignores its own messages");
        String[] p = com.mrgregles.bsp_core.storage.RedisLink.parse("bank:hub:a:b", "survival");
        h.assertTrue(p != null && p[0].equals("bank") && p[1].equals("hub") && p[2].equals("a:b"), "kind, origin and payload, the payload keeping its colons");
        h.assertTrue(com.mrgregles.bsp_core.storage.RedisLink.parse("junk", "hub") == null, "anything else is dropped");
        h.succeed();
    }

    // ------------------------------------------------------------------ admin panel across the network

    @GameTest(template = EMPTY)
    public void admin_panel_shows_the_whole_network_with_each_totems_server(GameTestHelper h) {
        var server = server(h);
        var viewer = com.mrgregles.bsp_core.gametest.MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.CREATIVE);
        String here = com.mrgregles.bsp_core.bank.Bank.serverId();
        UUID remote = UUID.randomUUID(), quiet = UUID.randomUUID();
        String tag = Long.toHexString(System.nanoTime()).substring(0, 5);
        var far = new net.minecraft.core.BlockPos(120, 64, -40);
        var net = new com.mrgregles.bsp_core.admin.AdminService.Network(Map.of(remote, "Far" + tag, quiet, "!Quiet" + tag), List.of(
                new com.mrgregles.bsp_core.score.ScoreService.Spot(remote, 2, false, "BSP-Elsewhere", "minecraft:overworld", far),
                new com.mrgregles.bsp_core.score.ScoreService.Spot(remote, 0, true, "BSP-Other", "minecraft:the_nether", new net.minecraft.core.BlockPos(1, 2, 3)),
                // a stale copy of a totem on this very server: the panel takes this server's own live instead
                new com.mrgregles.bsp_core.score.ScoreService.Spot(remote, 4, false, here, "minecraft:overworld", new net.minecraft.core.BlockPos(9, 9, 9))));
        var data = com.mrgregles.bsp_core.admin.AdminService.snapshot(server, viewer, false, net);
        h.assertTrue(data.network() && data.here().equals(here), "the panel says it covers the network, and which server it is on");
        var row = data.rows().stream().filter(r -> r.id().equals(remote)).findFirst().orElse(null);
        h.assertTrue(row != null && row.name().equals("Far" + tag) && !row.online(), "a player known only to the network is listed by name: " + row);
        h.assertTrue(row.totemCount() == 2 && row.points() == com.mrgregles.bsp_core.score.ScoreService.tierPoints(2) + com.mrgregles.bsp_core.score.ScoreService.tierPoints(0),
                "their totems on other servers count, and this server's stale copy does not: " + row.totemCount() + " totems, " + row.points() + " points");
        var placed = row.totems().stream().filter(t -> !t.carried()).findFirst().orElse(null);
        h.assertTrue(placed != null && placed.server().equals("BSP-Elsewhere") && placed.pos().equals(far) && placed.tier() == 2, "each totem names its server: " + placed);
        // the panel keeps its first 200 rows, by points and then name; the test world gathers players between runs, so the quiet
        // player's name sorts first among those with no points
        var none = data.rows().stream().filter(r -> r.id().equals(quiet)).findFirst().orElse(null);
        // "!" sorts before every name among those with no points; only a panel already full of players with points leaves them out
        boolean fullOfPoints = data.rows().size() >= 200 && data.rows().get(199).points() > 0;
        h.assertTrue(fullOfPoints || (none != null && none.totemCount() == 0 && none.points() == 0), "a player with a first-join record and no totems is still listed");
        var alone = com.mrgregles.bsp_core.admin.AdminService.snapshot(server, viewer, false, null);
        h.assertTrue(!alone.network() && alone.rows().stream().noneMatch(r -> r.id().equals(remote)), "without the network the panel shows this server alone");
        var buf = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        com.mrgregles.bsp_core.network.AdminDataPacket.encode(data, buf);
        var back = com.mrgregles.bsp_core.network.AdminDataPacket.decode(buf);
        var backRow = back.rows().stream().filter(r -> r.id().equals(remote)).findFirst().orElse(null);
        h.assertTrue(back.network() && back.here().equals(here) && backRow != null && backRow.totems().equals(row.totems()), "the packet keeps the servers and the network flag");
        h.succeed();
    }

    // ------------------------------------------------------------------ daily login reward

    @GameTest(template = EMPTY)
    public void daily_reward_pays_once_a_day_midnight_to_midnight(GameTestHelper h) {
        var server = server(h);
        long amount = com.mrgregles.bsp_core.bank.DailyReward.amount();
        if (amount <= 0 || com.mrgregles.bsp_core.storage.NetworkStorage.enabled()) {
            h.succeed(); // the reward is off, or paid through the database (a network test): nothing this test can check
            return;
        }
        UUID id = UUID.randomUUID();
        com.mrgregles.bsp_core.bank.Bank.ensure(server, id, "Dai" + Long.toHexString(System.nanoTime()).substring(0, 5), g -> {});
        var zone = com.mrgregles.bsp_core.shop.Shops.zone();
        long midnight = java.time.LocalDate.of(2026, 3, 10).atStartOfDay(zone).toInstant().toEpochMilli();
        long d0 = com.mrgregles.bsp_core.bank.DailyReward.day(midnight);
        h.assertTrue(com.mrgregles.bsp_core.bank.DailyReward.day(midnight - 1) + 1 == d0 && d0 == com.mrgregles.bsp_core.bank.DailyReward.day(midnight + 86_399_999L),
                "a day runs from midnight to midnight on the shop clock");
        var paid = new com.mrgregles.bsp_core.bank.DailyReward.Outcome[1];
        long[] pieces = new long[1];
        com.mrgregles.bsp_core.bank.DailyReward.Answer answer = (o, p) -> {
            paid[0] = o;
            pieces[0] = p;
        };
        try {
            com.mrgregles.bsp_core.bank.DailyReward.useClock(() -> midnight + 9 * 3_600_000L);
            h.assertTrue(com.mrgregles.bsp_core.bank.DailyReward.today() == d0, "today follows the clock");
            long start = com.mrgregles.bsp_core.bank.Bank.pieces(server, id);
            com.mrgregles.bsp_core.bank.DailyReward.give(server, id, d0, answer);
            h.assertTrue(paid[0] == com.mrgregles.bsp_core.bank.DailyReward.Outcome.PAID && pieces[0] == amount && com.mrgregles.bsp_core.bank.Bank.pieces(server, id) == start + amount,
                    "the first claim of the day pays " + amount + ": " + paid[0]);
            var row = com.mrgregles.bsp_core.bank.BankLedger.get(server).log(id).get(0);
            h.assertTrue(row.type() == com.mrgregles.bsp_core.bank.BankTransaction.Type.GRANT && row.detail().equals("daily reward") && row.pieces() == amount, "the bank log shows it: " + row);
            com.mrgregles.bsp_core.bank.DailyReward.give(server, id, d0, answer);
            h.assertTrue(paid[0] == com.mrgregles.bsp_core.bank.DailyReward.Outcome.NONE && com.mrgregles.bsp_core.bank.Bank.pieces(server, id) == start + amount, "a second claim the same day pays nothing");
            com.mrgregles.bsp_core.bank.DailyReward.give(server, id, d0 + 1, answer);
            h.assertTrue(paid[0] == com.mrgregles.bsp_core.bank.DailyReward.Outcome.PAID && com.mrgregles.bsp_core.bank.Bank.pieces(server, id) == start + 2 * amount, "the next day pays again");
            com.mrgregles.bsp_core.bank.DailyReward.give(server, id, d0, answer);
            h.assertTrue(paid[0] == com.mrgregles.bsp_core.bank.DailyReward.Outcome.NONE, "a day before the last one paid never pays");
            com.mrgregles.bsp_core.bank.DailyReward.Days.get(server).paid(id, d0 + 40); // written by a clock that ran far ahead
            com.mrgregles.bsp_core.bank.DailyReward.give(server, id, d0 + 2, answer);
            h.assertTrue(paid[0] == com.mrgregles.bsp_core.bank.DailyReward.Outcome.PAID, "a day far ahead does not block the real one");
            var days = com.mrgregles.bsp_core.bank.DailyReward.Days.load(com.mrgregles.bsp_core.bank.DailyReward.Days.get(server).save(new net.minecraft.nbt.CompoundTag()));
            h.assertTrue(days.last(id) == d0 + 2, "the world keeps the last day paid through a save");
        } finally {
            com.mrgregles.bsp_core.bank.DailyReward.useClock(null);
        }
        h.succeed();
    }

    // ------------------------------------------------------------------ lottery

    @GameTest(template = EMPTY)
    public void lottery_records_players_with_their_ranks_and_operator_status(GameTestHelper h) {
        var server = server(h);
        var ann = com.mrgregles.bsp_core.gametest.MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        var realRanks = com.mrgregles.bsp_core.lottery.Lottery.rankSource;
        long before = System.currentTimeMillis();
        try {
            com.mrgregles.bsp_core.lottery.Lottery.rankSource = id -> id.equals(ann.getUUID()) ? Set.of("Mod", "VIP") : Set.of();
            com.mrgregles.bsp_core.lottery.Lottery.seen(ann);
            com.mrgregles.bsp_core.lottery.LotteryPlayer[] got = new com.mrgregles.bsp_core.lottery.LotteryPlayer[1];
            com.mrgregles.bsp_core.lottery.Lottery.seenSince(server, before, list -> list.stream().filter(p -> p.id().equals(ann.getUUID())).findFirst().ifPresent(p -> got[0] = p));
            var a = got[0];
            h.assertTrue(a != null && a.name().equals(ann.getGameProfile().getName()) && a.seenMs() >= before && a.server().equals(com.mrgregles.bsp_core.bank.Bank.serverId()),
                    "a login records the player, the time and the server: " + a);
            h.assertTrue(a.ranks().equals(Set.of("mod", "vip")) && !a.op(), "ranks are kept lower-cased, and a player who is not an operator is marked so: " + a);
            server.getPlayerList().op(ann.getGameProfile());
            try {
                com.mrgregles.bsp_core.lottery.Lottery.seen(ann);
                com.mrgregles.bsp_core.lottery.Lottery.seenSince(server, before, list -> list.stream().filter(p -> p.id().equals(ann.getUUID())).findFirst().ifPresent(p -> got[0] = p));
                h.assertTrue(got[0].op(), "an operator is marked as one: " + got[0]);
            } finally {
                server.getPlayerList().deop(ann.getGameProfile());
            }
        } finally {
            com.mrgregles.bsp_core.lottery.Lottery.rankSource = realRanks;
        }

        // the ledger on its own: an older sighting never moves the time back, but its ranks are the latest
        var ledger = new com.mrgregles.bsp_core.lottery.LotteryLedger();
        UUID bo = UUID.randomUUID(), cy = UUID.randomUUID();
        long now = System.currentTimeMillis(), day = 86_400_000L;
        ledger.seen(new com.mrgregles.bsp_core.lottery.LotteryPlayer(bo, "Bo", now, Set.of("member"), false, "hub"));
        ledger.seen(new com.mrgregles.bsp_core.lottery.LotteryPlayer(bo, "Bo", now - day, Set.of("vip"), false, "survival"));
        ledger.seen(new com.mrgregles.bsp_core.lottery.LotteryPlayer(cy, "Cy", now - 10 * day, Set.of(), true, "hub"));
        var week = ledger.since(now - 7 * day);
        h.assertTrue(week.size() == 1 && week.get(0).seenMs() == now && week.get(0).ranks().equals(Set.of("vip")) && week.get(0).server().equals("survival"),
                "the newest time is kept, with the latest ranks and server; a player last seen 10 days ago is not in the week: " + week);
        var back = com.mrgregles.bsp_core.lottery.LotteryLedger.load(ledger.save(new net.minecraft.nbt.CompoundTag()));
        h.assertTrue(back.since(0).size() == 2 && back.since(0).containsAll(ledger.since(0)), "the ledger keeps everyone through a save");
        var p = new com.mrgregles.bsp_core.lottery.LotteryPlayer(bo, "Bo", now, Set.of("Vip", "admin"), false, "hub");
        h.assertTrue(p.ranksText().equals("admin,vip") && com.mrgregles.bsp_core.lottery.LotteryPlayer.ranksOf(p.ranksText()).equals(p.ranks())
                && com.mrgregles.bsp_core.lottery.LotteryPlayer.ranksOf("").isEmpty() && p.hasAny(List.of("ADMIN")) && !p.hasAny(List.of("mod")),
                "ranks go to text and back, sorted, and match whatever their case");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void lottery_settings_decide_who_is_in_and_why_not(GameTestHelper h) {
        var server = server(h);
        // the settings: days kept in range, ranks lower-cased, sorted and once each, and read back from their text
        var s = new com.mrgregles.bsp_core.lottery.LotterySettings(0, List.of("Staff", " mod ", "staff", ""));
        h.assertTrue(s.days() == 1 && s.leftOut().equals(List.of("mod", "staff")) && new com.mrgregles.bsp_core.lottery.LotterySettings(500, List.of()).days() == 90,
                "days stay between 1 and 90, ranks are tidied: " + s);
        s = s.withDays(7).withRank("VIP", true).withRank("mod", false);
        h.assertTrue(s.days() == 7 && s.leftOut().equals(List.of("staff", "vip")), "a rank is left out and let back in: " + s);
        h.assertTrue(com.mrgregles.bsp_core.lottery.LotterySettings.fromText(s.text()).equals(s), "the settings go to text and back: " + s.text());
        h.assertTrue(com.mrgregles.bsp_core.lottery.LotterySettings.fromText("").equals(com.mrgregles.bsp_core.lottery.LotterySettings.DEFAULT)
                && com.mrgregles.bsp_core.lottery.LotterySettings.fromText("{not snbt").equals(com.mrgregles.bsp_core.lottery.LotterySettings.DEFAULT)
                && com.mrgregles.bsp_core.lottery.LotterySettings.DEFAULT.days() == 7 && com.mrgregles.bsp_core.lottery.LotterySettings.DEFAULT.leftOut().contains("mod"),
                "missing or broken text gives the defaults: seven days, staff ranks left out");

        // where each player stands: an operator first, then a rank left out, then not seen within the days
        long now = System.currentTimeMillis(), day = 86_400_000L;
        String tag = Long.toHexString(System.nanoTime()).substring(0, 6);
        var op = new com.mrgregles.bsp_core.lottery.LotteryPlayer(UUID.randomUUID(), "Op" + tag, now - day, Set.of("staff"), true, "hub");
        var staff = new com.mrgregles.bsp_core.lottery.LotteryPlayer(UUID.randomUUID(), "Staff" + tag, now - 2 * day, Set.of("member", "STAFF"), false, "hub");
        var fresh = new com.mrgregles.bsp_core.lottery.LotteryPlayer(UUID.randomUUID(), "Fresh" + tag, now - 6 * day, Set.of("member"), false, "survival");
        var away = new com.mrgregles.bsp_core.lottery.LotteryPlayer(UUID.randomUUID(), "Away" + tag, now - 8 * day, Set.of("member"), false, "hub");
        var e = com.mrgregles.bsp_core.lottery.Lottery.standing(op, s, now);
        h.assertTrue(e.standing() == com.mrgregles.bsp_core.lottery.Lottery.Standing.OPERATOR, "an operator is out, whatever their rank: " + e);
        e = com.mrgregles.bsp_core.lottery.Lottery.standing(staff, s, now);
        h.assertTrue(e.standing() == com.mrgregles.bsp_core.lottery.Lottery.Standing.RANK && e.rank().equals("staff"), "a rank left out says which: " + e);
        h.assertTrue(com.mrgregles.bsp_core.lottery.Lottery.standing(fresh, s, now).in(), "seen six days ago is in a seven-day lottery");
        h.assertTrue(com.mrgregles.bsp_core.lottery.Lottery.standing(away, s, now).standing() == com.mrgregles.bsp_core.lottery.Lottery.Standing.AWAY
                && com.mrgregles.bsp_core.lottery.Lottery.standing(away, s.withDays(10), now).in(), "seen eight days ago is out at seven days and in at ten");

        // the world's own settings and records, as a single server reads them
        var ledger = com.mrgregles.bsp_core.lottery.LotteryLedger.get(server);
        var kept = ledger.settings();
        try {
            for (var p : List.of(op, staff, fresh, away)) {
                ledger.seen(p);
            }
            boolean[] saved = new boolean[1];
            com.mrgregles.bsp_core.lottery.Lottery.saveSettings(server, s, ok -> saved[0] = ok);
            com.mrgregles.bsp_core.lottery.LotterySettings[] read = new com.mrgregles.bsp_core.lottery.LotterySettings[1];
            com.mrgregles.bsp_core.lottery.Lottery.settings(server, x -> read[0] = x);
            h.assertTrue(saved[0] && s.equals(read[0]), "the settings are saved and read back: " + read[0]);
            List<com.mrgregles.bsp_core.lottery.Lottery.Entry> mine = new ArrayList<>();
            com.mrgregles.bsp_core.lottery.Lottery.standings(server, now, now - 30 * day, (set, all) -> all.stream().filter(x -> x.player().name().endsWith(tag)).forEach(mine::add));
            h.assertTrue(mine.stream().map(x -> x.player().name()).toList().equals(List.of("Op" + tag, "Staff" + tag, "Fresh" + tag, "Away" + tag)),
                    "everyone seen in the 30 days, the most recently seen first: " + mine);
            List<com.mrgregles.bsp_core.lottery.LotteryPlayer> in = new ArrayList<>();
            com.mrgregles.bsp_core.lottery.Lottery.entrants(server, now, list -> list.stream().filter(p -> p.name().endsWith(tag)).forEach(in::add));
            h.assertTrue(in.equals(List.of(fresh)), "only the player seen within the days, with no rank left out and not an operator, is in: " + in);
            var back = com.mrgregles.bsp_core.lottery.LotteryLedger.load(ledger.save(new net.minecraft.nbt.CompoundTag()));
            h.assertTrue(back.settings().equals(s), "the world keeps its settings through a save");
        } finally {
            ledger.settings(kept);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void lottery_pick_is_fixed_by_its_seed_and_wins_are_kept(GameTestHelper h) {
        for (long seed : new long[]{0, 1, -7, 123_456_789L}) {
            int a = com.mrgregles.bsp_core.lottery.LotteryDraw.pick(62, seed);
            h.assertTrue(a >= 0 && a < 62 && a == com.mrgregles.bsp_core.lottery.LotteryDraw.pick(62, seed), "the same seed picks the same player: " + seed);
        }
        h.assertTrue(com.mrgregles.bsp_core.lottery.LotteryDraw.pick(1, 99) == 0, "one player in always wins");
        java.util.Set<Integer> seen = new java.util.HashSet<>();
        for (long seed = 0; seed < 400; seed++) {
            seen.add(com.mrgregles.bsp_core.lottery.LotteryDraw.pick(5, seed));
        }
        h.assertTrue(seen.size() == 5, "every player can win: " + seen);
        List<com.mrgregles.bsp_core.lottery.LotteryWin> wins = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            wins = com.mrgregles.bsp_core.lottery.LotteryWin.prepend(new com.mrgregles.bsp_core.lottery.LotteryWin(UUID.randomUUID(), "W" + i, 100L * i, 1000L * i, 3, "d" + i), wins);
        }
        h.assertTrue(wins.size() == com.mrgregles.bsp_core.lottery.LotteryWin.KEEP && wins.get(0).name().equals("W11") && wins.get(9).name().equals("W2"), "the ten newest wins are kept, newest first");
        h.assertTrue(com.mrgregles.bsp_core.lottery.LotteryWin.fromText(com.mrgregles.bsp_core.lottery.LotteryWin.text(wins)).equals(wins)
                && com.mrgregles.bsp_core.lottery.LotteryWin.fromText("").isEmpty() && com.mrgregles.bsp_core.lottery.LotteryWin.fromText("{oops").isEmpty(),
                "the wins go to text and back; missing or broken text gives none");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void lottery_admin_page_changes_settings_and_the_pot_and_shows_everyone(GameTestHelper h) {
        var server = server(h);
        var ann = com.mrgregles.bsp_core.gametest.MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        h.assertTrue(!com.mrgregles.bsp_core.lottery.LotteryAdmin.allowed(ann), "a player who is not an operator cannot use the admin page");
        var ledger = com.mrgregles.bsp_core.lottery.LotteryLedger.get(server);
        var kept = ledger.settings();
        String k = "gui.bsp_core.lottery.admin.";
        String[] msg = new String[1];
        List<String> args = new ArrayList<>();
        java.util.function.BiConsumer<String, List<String>> answer = (m, a) -> {
            msg[0] = m;
            args.clear();
            args.addAll(a);
        };
        try {
            ledger.settings(new com.mrgregles.bsp_core.lottery.LotterySettings(7, List.of("staff")));
            com.mrgregles.bsp_core.lottery.LotteryAdmin.apply(server, "test", com.mrgregles.bsp_core.lottery.LotteryAdmin.Action.DAYS, "", 1, false, answer);
            h.assertTrue(msg[0].equals(k + "days_set") && args.equals(List.of("8")) && ledger.settings().days() == 8, "+ adds a day: " + msg[0] + args);
            com.mrgregles.bsp_core.lottery.LotteryAdmin.apply(server, "test", com.mrgregles.bsp_core.lottery.LotteryAdmin.Action.DAYS, "", -500, false, answer);
            h.assertTrue(ledger.settings().days() == 1, "the days never go below one: " + ledger.settings());
            com.mrgregles.bsp_core.lottery.LotteryAdmin.apply(server, "test", com.mrgregles.bsp_core.lottery.LotteryAdmin.Action.RANK, "VIP", 0, true, answer);
            h.assertTrue(msg[0].equals(k + "rank_out") && args.equals(List.of("vip")) && ledger.settings().leftOut().equals(List.of("staff", "vip")), "a ticked rank is left out: " + ledger.settings());
            com.mrgregles.bsp_core.lottery.LotteryAdmin.apply(server, "test", com.mrgregles.bsp_core.lottery.LotteryAdmin.Action.RANK, "staff", 0, false, answer);
            h.assertTrue(msg[0].equals(k + "rank_in") && ledger.settings().leftOut().equals(List.of("vip")), "an unticked rank is in again: " + ledger.settings());

            long pot = com.mrgregles.bsp_core.market.Market.pot(server);
            com.mrgregles.bsp_core.lottery.LotteryAdmin.apply(server, "test", com.mrgregles.bsp_core.lottery.LotteryAdmin.Action.ADD, "prize", 0, false, answer);
            h.assertTrue(msg[0].equals(k + "amount"), "no pieces: refused: " + msg[0]);
            com.mrgregles.bsp_core.lottery.LotteryAdmin.apply(server, "test", com.mrgregles.bsp_core.lottery.LotteryAdmin.Action.ADD, "  ", 500, false, answer);
            h.assertTrue(msg[0].equals(k + "reason_needed") && com.mrgregles.bsp_core.market.Market.pot(server) == pot, "no reason: refused, the pot unchanged: " + msg[0]);
            com.mrgregles.bsp_core.lottery.LotteryAdmin.apply(server, "test", com.mrgregles.bsp_core.lottery.LotteryAdmin.Action.ADD, "Event prize", 500, false, answer);
            h.assertTrue(msg[0].equals(k + "added") && args.equals(List.of("500")) && com.mrgregles.bsp_core.market.Market.pot(server) == pot + 500, "500 added: " + msg[0] + args);
            com.mrgregles.bsp_core.lottery.LotteryAdmin.apply(server, "test", com.mrgregles.bsp_core.lottery.LotteryAdmin.Action.TAKE, "too much", pot + 501, false, answer);
            h.assertTrue(msg[0].equals(k + "short") && com.mrgregles.bsp_core.market.Market.pot(server) == pot + 500, "taking more than the pot holds is refused: " + msg[0]);
            com.mrgregles.bsp_core.lottery.LotteryAdmin.apply(server, "test", com.mrgregles.bsp_core.lottery.LotteryAdmin.Action.TAKE, "back", 500, false, answer);
            h.assertTrue(msg[0].equals(k + "taken") && com.mrgregles.bsp_core.market.Market.pot(server) == pot, "500 taken back: " + msg[0]);

            // the view: everyone seen this season, the counts, the ranks to pick from, and its packet
            var realRanks = com.mrgregles.bsp_core.lottery.Lottery.rankSource;
            com.mrgregles.bsp_core.lottery.Lottery.rankSource = id -> Set.of("vip");
            com.mrgregles.bsp_core.lottery.Lottery.seen(ann);
            com.mrgregles.bsp_core.lottery.Lottery.rankSource = realRanks;
            com.mrgregles.bsp_core.lottery.LotteryAdminView[] got = new com.mrgregles.bsp_core.lottery.LotteryAdminView[1];
            com.mrgregles.bsp_core.lottery.LotteryAdmin.view(server, k + "added", List.of("500"), true, v -> got[0] = v);
            var v = got[0];
            var row = v.rows().stream().filter(r -> r.name().equals(ann.getGameProfile().getName())).findFirst().orElse(null);
            h.assertTrue(row != null && row.standing() == com.mrgregles.bsp_core.lottery.Lottery.Standing.RANK.ordinal() && row.rank().equals("vip"),
                    "the player is listed, out by the rank left out: " + row);
            h.assertTrue(v.in() + v.out() == v.seen() && v.seen() >= v.rows().size() && v.days() == 1 && v.leftOut().equals(List.of("vip")) && v.ranks().contains("vip")
                    && v.open() && v.message().equals(k + "added"), "the counts add up and the settings are shown: " + v.in() + "/" + v.out() + "/" + v.seen());
            var buf = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
            v.encode(buf);
            h.assertTrue(com.mrgregles.bsp_core.lottery.LotteryAdminView.decode(buf).equals(v), "the view goes through its packet unchanged");
            var longName = new com.mrgregles.bsp_core.lottery.LotteryAdminView(1, 7, List.of(), List.of(), List.of(new com.mrgregles.bsp_core.lottery.LotteryAdminView.Row("A".repeat(40), 0, "x".repeat(200), 0, "")),
                    1, 0, 1, false, 0, "", List.of(), false);
            buf = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
            longName.encode(buf);
            var back = com.mrgregles.bsp_core.lottery.LotteryAdminView.decode(buf).rows().get(0);
            h.assertTrue(back.name().length() == 16 && back.ranks().length() == 64, "long names and rank lists are cut, never thrown: " + back);
        } finally {
            ledger.settings(kept);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void lottery_page_shows_who_is_in_your_chance_and_the_winners(GameTestHelper h) {
        var server = server(h);
        var ann = com.mrgregles.bsp_core.gametest.MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        var realRanks = com.mrgregles.bsp_core.lottery.Lottery.rankSource;
        com.mrgregles.bsp_core.lottery.Lottery.rankSource = id -> Set.of();
        com.mrgregles.bsp_core.lottery.Lottery.seen(ann);
        com.mrgregles.bsp_core.lottery.Lottery.rankSource = realRanks;
        com.mrgregles.bsp_core.lottery.LotteryPage.invalidate();
        com.mrgregles.bsp_core.lottery.LotteryPageView[] got = new com.mrgregles.bsp_core.lottery.LotteryPageView[1];
        com.mrgregles.bsp_core.lottery.LotteryPage.view(server, ann.getUUID(), v -> got[0] = v);
        var v = got[0];
        String name = ann.getGameProfile().getName();
        // the test world keeps its drum between runs, so it grows past the page's 200 names, cut alphabetically: then the name may be beyond the cut
        h.assertTrue(v != null && (v.names().contains(name) || v.in() > com.mrgregles.bsp_core.lottery.LotteryPageView.MAX_NAMES && v.names().size() == com.mrgregles.bsp_core.lottery.LotteryPageView.MAX_NAMES)
                && v.standing() == com.mrgregles.bsp_core.lottery.Lottery.Standing.IN.ordinal(),
                "a player seen now is on the drum and in: " + (v == null ? null : v.standing() + ", " + v.in() + " in, " + v.names().size() + " names sent"));
        // while a win shows, the page keeps the winner on the drum, at its end when they are not among the names in (a season reset
        // empties the drum, so the last winner may no longer be in)
        List<String> drum = new ArrayList<>(v.names());
        int kept = !v.winner().isEmpty() && !drum.isEmpty() && drum.get(drum.size() - 1).equals(v.winner()) ? 1 : 0;
        if (kept == 1) {
            drum.remove(drum.size() - 1);
        }
        List<String> sorted = new ArrayList<>(drum);
        sorted.sort(String.CASE_INSENSITIVE_ORDER);
        h.assertTrue(drum.equals(sorted) && v.in() + kept >= v.names().size() && v.wins().size() <= com.mrgregles.bsp_core.lottery.LotteryPageView.WINS
                && v.pot() == com.mrgregles.bsp_core.market.Market.pot(server) && v.phase() >= 0 && v.phase() < com.mrgregles.bsp_core.lottery.LotteryDraw.Phase.values().length,
                "the names are in order, the counts and the pot are right: " + v.in() + " in");
        com.mrgregles.bsp_core.lottery.LotteryPage.view(server, UUID.randomUUID(), x -> got[0] = x);
        h.assertTrue(got[0].standing() == -1, "a player never seen has no standing yet");
        var buf = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        v.encode(buf);
        h.assertTrue(com.mrgregles.bsp_core.lottery.LotteryPageView.decode(buf).equals(v), "the view goes through its packet unchanged");
        List<String> many = new ArrayList<>();
        for (int i = 0; i < 250; i++) {
            many.add("P" + i);
        }
        var big = new com.mrgregles.bsp_core.lottery.LotteryPageView(5, many, 250, -1, "", 7,
                List.of(new com.mrgregles.bsp_core.lottery.LotteryPageView.Win("W".repeat(30), 9, 1)), 1, 2000, 6000, "", 0, 3);
        buf = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        big.encode(buf);
        var back = com.mrgregles.bsp_core.lottery.LotteryPageView.decode(buf);
        h.assertTrue(back.names().size() == com.mrgregles.bsp_core.lottery.LotteryPageView.MAX_NAMES && back.in() == 250 && back.standing() == -1
                && back.wins().get(0).name().length() == 16 && back.phase() == 1 && back.phaseMs() == 2000, "a long drum is cut to 200 names, the count stays: " + back.names().size());
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void lottery_board_summary_carries_the_drum_the_pot_and_three_winners(GameTestHelper h) {
        var server = server(h);
        var ann = com.mrgregles.bsp_core.gametest.MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        var realRanks = com.mrgregles.bsp_core.lottery.Lottery.rankSource;
        com.mrgregles.bsp_core.lottery.Lottery.rankSource = id -> Set.of();
        com.mrgregles.bsp_core.lottery.Lottery.seen(ann);
        com.mrgregles.bsp_core.lottery.Lottery.rankSource = realRanks;
        com.mrgregles.bsp_core.lottery.LotteryPage.invalidate();
        com.mrgregles.bsp_core.lottery.LotterySummary.Summary[] got = new com.mrgregles.bsp_core.lottery.LotterySummary.Summary[1];
        com.mrgregles.bsp_core.lottery.LotterySummary.build(server, ann.getUUID(), s -> got[0] = s);
        var s = got[0];
        int keptWinner = s != null && !s.winner().isEmpty() && s.names().contains(s.winner()) ? 1 : 0; // a win showing keeps its winner on the drum
        h.assertTrue(s != null && s.in() + keptWinner >= s.names().size() && s.names().size() <= com.mrgregles.bsp_core.lottery.LotterySummary.NAMES
                && s.wins().size() <= com.mrgregles.bsp_core.lottery.LotterySummary.WINS && s.pot() == com.mrgregles.bsp_core.market.Market.pot(server),
                "the summary has the drum, the count, at most three winners and the pot: " + (s == null ? null : s.in()));
        h.assertTrue(s.in() > com.mrgregles.bsp_core.lottery.LotterySummary.NAMES || s.names().contains(ann.getGameProfile().getName()), "a player seen now is on the board's drum");
        h.assertTrue(s.standing() == com.mrgregles.bsp_core.lottery.Lottery.Standing.IN.ordinal(), "the summary carries the player's own standing, for the Portable Banker's card");
        com.mrgregles.bsp_core.lottery.LotterySummary.build(server, null, x -> got[0] = x);
        h.assertTrue(got[0].standing() == -1 && got[0].in() == s.in(), "for nobody in particular: no standing, the same count");
        var buf = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        s.encode(buf);
        h.assertTrue(com.mrgregles.bsp_core.lottery.LotterySummary.Summary.decode(buf).equals(s), "the summary goes through its packet unchanged");
        List<String> many = new ArrayList<>();
        for (int i = 0; i < 90; i++) {
            many.add("N" + i);
        }
        var big = new com.mrgregles.bsp_core.lottery.LotterySummary.Summary(7, many, 90, List.of(new com.mrgregles.bsp_core.lottery.LotteryPageView.Win("Q".repeat(20), 3, 4)), 2, 100, "Z".repeat(20), 9, -1, "R".repeat(40));
        buf = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        big.encode(buf);
        var back = com.mrgregles.bsp_core.lottery.LotterySummary.Summary.decode(buf);
        h.assertTrue(back.names().size() == com.mrgregles.bsp_core.lottery.LotterySummary.NAMES && back.in() == 90 && back.winner().length() == 16
                && back.wins().get(0).name().length() == 16 && back.phase() == 2 && back.standing() == -1 && back.rank().length() == 32,
                "a long drum is cut to 60 names, the count stays, long names are cut");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void lottery_keeps_ranks_it_cannot_read_and_shares_never_overflow(GameTestHelper h) {
        // a sighting whose rank lookup failed keeps the ranks stored before; a known one replaces them
        var ledger = new com.mrgregles.bsp_core.lottery.LotteryLedger();
        UUID id = UUID.randomUUID();
        long now = System.currentTimeMillis();
        ledger.seen(new com.mrgregles.bsp_core.lottery.LotteryPlayer(id, "Mo", now - 1000, Set.of("staff"), false, "hub"), true);
        ledger.seen(new com.mrgregles.bsp_core.lottery.LotteryPlayer(id, "Mo", now, Set.of(), false, "survival"), false);
        var p = ledger.since(0).get(0);
        h.assertTrue(p.ranks().equals(Set.of("staff")) && p.seenMs() == now && p.server().equals("survival"), "ranks that could not be read are kept: " + p);
        ledger.seen(new com.mrgregles.bsp_core.lottery.LotteryPlayer(id, "Mo", now - 5, Set.of("member"), true, "hub"), true);
        p = ledger.since(0).get(0);
        h.assertTrue(p.ranks().equals(Set.of("member")) && p.op() && p.seenMs() == now, "known ranks and operator status replace them; the time never goes back: " + p);
        // a rank with a comma or spaces is one rank, and can be let back in as typed
        var s = new com.mrgregles.bsp_core.lottery.LotterySettings(7, List.of("admin")).withRank(" Mod,Team ", true);
        h.assertTrue(s.leftOut().equals(List.of("admin", "modteam")) && com.mrgregles.bsp_core.lottery.LotterySettings.fromText(s.text()).equals(s), "a comma never splits a rank: " + s);
        h.assertTrue(s.withRank(" admin ", false).leftOut().equals(List.of("modteam")), "a rank typed with spaces is let back in");
        // one broken win is left out, never the list
        var good = new com.mrgregles.bsp_core.lottery.LotteryWin(UUID.randomUUID(), "Ok", 5, 1, 2, "d1");
        String text = com.mrgregles.bsp_core.lottery.LotteryWin.text(List.of(good)).replace("{Wins:[", "{Wins:[{Name:\"Broken\"},");
        h.assertTrue(com.mrgregles.bsp_core.lottery.LotteryWin.fromText(text).equals(List.of(good)), "a win with no id is left out: " + text);
        // a claim is live for two minutes, then free
        h.assertTrue(com.mrgregles.bsp_core.lottery.LotteryDraw.claimLive("abc@" + now, now + 1000) && !com.mrgregles.bsp_core.lottery.LotteryDraw.claimLive("abc@" + now, now + 121_000)
                && !com.mrgregles.bsp_core.lottery.LotteryDraw.claimLive("", now) && !com.mrgregles.bsp_core.lottery.LotteryDraw.claimLive("junk", now), "a claim older than two minutes is free");
        // the shops' share: rounded down, never negative or overflowing
        h.assertTrue(com.mrgregles.bsp_core.shop.Shops.lotteryShare(0) == 0 && com.mrgregles.bsp_core.shop.Shops.lotteryShare(-5) == 0, "nothing for nothing");
        long big = com.mrgregles.bsp_core.shop.Shops.lotteryShare(Long.MAX_VALUE);
        int pct = com.mrgregles.bsp_core.BSPConfig.getOr(com.mrgregles.bsp_core.BSPConfig.SHOP_LOTTERY_PERCENT, 50);
        h.assertTrue(big >= 0 && big <= Long.MAX_VALUE / 100 * pct + 100, "the largest price never overflows the share: " + big);
        h.assertTrue(com.mrgregles.bsp_core.shop.Shops.lotteryShare(241) == 241L * pct / 100, "a small price is rounded down as before");
        h.succeed();
    }

    /** In a batch of its own: while its draw runs the pot is locked, which other tests moving the pot must never meet. */
    @GameTest(template = EMPTY, timeoutTicks = 400, batch = "lottery_draw")
    public void lottery_draw_refuses_an_empty_pot_then_pays_the_whole_pot_to_one_player(GameTestHelper h) {
        var server = server(h);
        var ann = com.mrgregles.bsp_core.gametest.MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        var realRanks = com.mrgregles.bsp_core.lottery.Lottery.rankSource;
        com.mrgregles.bsp_core.lottery.Lottery.rankSource = id -> Set.of();
        com.mrgregles.bsp_core.lottery.Lottery.seen(ann); // at least one player is in
        com.mrgregles.bsp_core.lottery.Lottery.rankSource = realRanks;
        h.assertTrue(!com.mrgregles.bsp_core.lottery.LotteryDraw.busy(), "no draw is running before the test");
        String[] key = new String[1];
        long held = com.mrgregles.bsp_core.market.Market.pot(server);
        if (held > 0) {
            com.mrgregles.bsp_core.lottery.Lottery.takeFromPot(server, held, "test", "empty the pot", r -> {});
        }
        com.mrgregles.bsp_core.lottery.LotteryDraw.start(server, "test", k -> key[0] = k);
        h.assertTrue("empty".equals(key[0]) && !com.mrgregles.bsp_core.lottery.LotteryDraw.busy(), "an empty pot is refused before any countdown: " + key[0]);
        com.mrgregles.bsp_core.bank.BankResult[] took = new com.mrgregles.bsp_core.bank.BankResult[1];
        com.mrgregles.bsp_core.lottery.Lottery.takeFromPot(server, 5, "test", "too much", r -> took[0] = r);
        h.assertTrue(!took[0].ok() && took[0].key().equals("short"), "nothing can be taken from an empty pot: " + took[0]);
        com.mrgregles.bsp_core.lottery.Lottery.addToPot(server, 1_000, "test", "event prize", r -> {});
        h.assertTrue(com.mrgregles.bsp_core.market.Market.pot(server) == 1_000, "an admin adds to the pot");
        var log = com.mrgregles.bsp_core.bank.BankLedger.get(server).log(com.mrgregles.bsp_core.market.Market.POT).get(0);
        h.assertTrue(log.type() == com.mrgregles.bsp_core.bank.BankTransaction.Type.ADMIN && log.with().equals("test") && log.detail().equals("event prize") && log.pieces() == 1_000,
                "the pot's log names the admin and the reason: " + log);
        List<com.mrgregles.bsp_core.lottery.LotteryWin> before = new ArrayList<>();
        com.mrgregles.bsp_core.lottery.Lottery.wins(server, before::addAll);
        com.mrgregles.bsp_core.lottery.LotteryDraw.stepMs = 0;
        com.mrgregles.bsp_core.lottery.LotteryDraw.start(server, "test", k -> key[0] = k);
        h.assertTrue("ok".equals(key[0]) && com.mrgregles.bsp_core.lottery.LotteryDraw.busy(), "the draw starts: " + key[0]);
        com.mrgregles.bsp_core.lottery.LotteryDraw.start(server, "test", k -> key[0] = k);
        h.assertTrue("busy".equals(key[0]), "a second draw waits for the first: " + key[0]);
        com.mrgregles.bsp_core.bank.BankResult[] during = new com.mrgregles.bsp_core.bank.BankResult[1];
        com.mrgregles.bsp_core.lottery.Lottery.takeFromPot(server, 1, "test", "during the count", r -> during[0] = r);
        h.assertTrue(!during[0].ok() && during[0].key().equals("drawing"), "the pot cannot be changed while a draw runs: " + during[0]);
        h.succeedWhen(() -> {
            h.assertTrue(!com.mrgregles.bsp_core.lottery.LotteryDraw.busy(), "the draw has finished");
            com.mrgregles.bsp_core.lottery.LotteryDraw.stepMs = 1000;
            List<com.mrgregles.bsp_core.lottery.LotteryWin> after = new ArrayList<>();
            com.mrgregles.bsp_core.lottery.Lottery.wins(server, after::addAll);
            h.assertTrue(after.size() > 0 && (before.isEmpty() || !after.get(0).equals(before.get(0))), "the draw is in the list of wins");
            var win = after.get(0);
            h.assertTrue(win.pieces() >= 1_000 && win.entrants() >= 1, "the winner took the whole pot: " + win);
            var row = com.mrgregles.bsp_core.bank.BankLedger.get(server).log(win.id()).get(0);
            h.assertTrue(row.type() == com.mrgregles.bsp_core.bank.BankTransaction.Type.LOTTERY && row.pieces() == win.pieces(), "the winner's bank log shows the win: " + row);
            var potRow = com.mrgregles.bsp_core.bank.BankLedger.get(server).log(com.mrgregles.bsp_core.market.Market.POT).stream()
                    .filter(t -> t.type() == com.mrgregles.bsp_core.bank.BankTransaction.Type.LOTTERY).findFirst().orElse(null);
            h.assertTrue(potRow != null && potRow.pieces() == -win.pieces() && potRow.with().equals(win.name()) && potRow.detail().equals("draw " + win.draw()),
                    "the pot's log shows the pieces leaving to the winner, with the draw's id: " + potRow);
        });
    }

    // ------------------------------------------------------------------ shops

    @GameTest(template = EMPTY)
    public void shop_buy_pays_gives_counts_stock_and_restocks(GameTestHelper h) {
        var server = server(h);
        var player = h.makeMockPlayer();
        UUID id = player.getUUID();
        com.mrgregles.bsp_core.bank.Bank.ensure(server, id, "Gus", g -> {});
        com.mrgregles.bsp_core.bank.Bank.give(server, id, 10_000, com.mrgregles.bsp_core.bank.BankTransaction.Type.ADMIN, "test", "", r -> {});
        var shop = ShopTestKit.on(server, "smith_" + Long.toHexString(System.nanoTime()), "Spawn Smith", com.mrgregles.bsp_core.shop.Shop.Kind.SHOP);
        h.assertTrue(shop != null && ShopTestKit.on(server, shop.id, "again", com.mrgregles.bsp_core.shop.Shop.Kind.SHOP) == null, "ids are unique");
        var item = new com.mrgregles.bsp_core.shop.ShopItem();
        item.stack = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_INGOT, 4);
        item.buy = 120;
        item.sell = 30;
        item.stockGlobal = 3;
        item.stockRefill = com.mrgregles.bsp_core.shop.Refill.after(1);
        int index = shop.add(item);
        com.mrgregles.bsp_core.shop.Shops.save(server, shop);
        long start = com.mrgregles.bsp_core.bank.Bank.pieces(server, id);
        long pot = com.mrgregles.bsp_core.market.Market.pot(server);
        com.mrgregles.bsp_core.shop.Shops.Outcome[] o = new com.mrgregles.bsp_core.shop.Shops.Outcome[1];
        com.mrgregles.bsp_core.shop.Shops.buy(server, player, shop, index, 2, true, x -> o[0] = x);
        h.assertTrue(o[0].ok() && o[0].key().equals("test_bought") && player.getInventory().countItem(net.minecraft.world.item.Items.IRON_INGOT) == 0 && com.mrgregles.bsp_core.bank.Bank.pieces(server, id) == start, "test mode moves nothing: " + o[0]);
        h.assertTrue(com.mrgregles.bsp_core.market.Market.pot(server) == pot, "a test buy pays nothing into the lottery pot");
        com.mrgregles.bsp_core.shop.Shops.buy(server, player, shop, index, 2, false, x -> o[0] = x);
        h.assertTrue(o[0].ok() && o[0].lots() == 2 && o[0].amount() == 240, "bought two lots for 240: " + o[0]);
        h.assertTrue(player.getInventory().countItem(net.minecraft.world.item.Items.IRON_INGOT) == 8 && com.mrgregles.bsp_core.bank.Bank.pieces(server, id) == start - 240, "eight ingots given, 240 paid");
        long share = com.mrgregles.bsp_core.shop.Shops.lotteryShare(240);
        h.assertTrue(share == 240L * com.mrgregles.bsp_core.BSPConfig.getOr(com.mrgregles.bsp_core.BSPConfig.SHOP_LOTTERY_PERCENT, 50) / 100 && com.mrgregles.bsp_core.market.Market.pot(server) == pot + share,
                "the lottery pot got its share of the 240 (" + share + "), now " + com.mrgregles.bsp_core.market.Market.pot(server) + " from " + pot);
        h.assertTrue(com.mrgregles.bsp_core.shop.Shops.stockLeft(server, shop, index, id, System.currentTimeMillis()) == 1, "one lot of stock left");
        com.mrgregles.bsp_core.shop.Shops.buy(server, player, shop, index, 5, false, x -> o[0] = x);
        h.assertTrue(o[0].ok() && o[0].lots() == 1, "a buy is cut to the stock left: " + o[0]);
        com.mrgregles.bsp_core.shop.Shops.buy(server, player, shop, index, 1, false, x -> o[0] = x);
        h.assertTrue(!o[0].ok() && o[0].key().equals("sold_out"), "sold out: " + o[0]);
        com.mrgregles.bsp_core.shop.Shops.ledger(server).stock(shop.id, index).stock.at = System.currentTimeMillis() - 1;
        h.assertTrue(com.mrgregles.bsp_core.shop.Shops.stockLeft(server, shop, index, id, System.currentTimeMillis()) == 3, "restocked after the countdown");
        com.mrgregles.bsp_core.bank.Bank.set(server, id, 100, "test", r -> {});
        long potBefore = com.mrgregles.bsp_core.market.Market.pot(server);
        com.mrgregles.bsp_core.shop.Shops.buy(server, player, shop, index, 1, false, x -> o[0] = x);
        h.assertTrue(!o[0].ok() && o[0].key().equals("short") && player.getInventory().countItem(net.minecraft.world.item.Items.IRON_INGOT) == 12, "too poor: nothing given");
        h.assertTrue(com.mrgregles.bsp_core.market.Market.pot(server) == potBefore, "a failed buy pays nothing into the lottery pot");
        var gold = new com.mrgregles.bsp_core.shop.ShopItem();
        gold.stack = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GOLD_INGOT);
        gold.buy = 3;
        gold.currency = com.mrgregles.bsp_core.coin.CoinTier.GOLD.ordinal();
        int gi = shop.add(gold);
        com.mrgregles.bsp_core.shop.Shops.save(server, shop);
        com.mrgregles.bsp_core.api.BspCoins.give(player, 3 * com.mrgregles.bsp_core.coin.CoinTier.GOLD.value());
        com.mrgregles.bsp_core.shop.Shops.buy(server, player, shop, gi, 1, false, x -> o[0] = x);
        long coinShare = com.mrgregles.bsp_core.shop.Shops.lotteryShare(3 * com.mrgregles.bsp_core.bank.Bank.piecesPerCoin(com.mrgregles.bsp_core.coin.CoinTier.GOLD));
        h.assertTrue(o[0].ok() && com.mrgregles.bsp_core.market.Market.pot(server) == potBefore + coinShare,
                "a buy in coins pays its share at the coins' bank worth (" + coinShare + "): " + o[0] + ", pot " + com.mrgregles.bsp_core.market.Market.pot(server) + " from " + potBefore);
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void shop_sell_pays_buy_only_refuses_and_offers_discount(GameTestHelper h) {
        var server = server(h);
        var player = h.makeMockPlayer();
        UUID id = player.getUUID();
        com.mrgregles.bsp_core.bank.Bank.ensure(server, id, "Hal", g -> {});
        com.mrgregles.bsp_core.bank.Bank.give(server, id, 10_000, com.mrgregles.bsp_core.bank.BankTransaction.Type.ADMIN, "test", "", r -> {});
        var shop = ShopTestKit.on(server, "quarry_" + Long.toHexString(System.nanoTime()), "Quarry", com.mrgregles.bsp_core.shop.Shop.Kind.OFFER);
        shop.offerPercent = 25;
        var item = new com.mrgregles.bsp_core.shop.ShopItem();
        item.stack = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COBBLESTONE, 16);
        item.buy = 100;
        item.sell = 20;
        int index = shop.add(item);
        var perPlayer = new com.mrgregles.bsp_core.shop.ShopItem();
        perPlayer.stack = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND, 1);
        perPlayer.buy = 10;
        perPlayer.stockPlayer = 2;
        int pi = shop.add(perPlayer);
        com.mrgregles.bsp_core.shop.Shops.save(server, shop);
        long now = System.currentTimeMillis();
        h.assertTrue(com.mrgregles.bsp_core.shop.Shops.price(shop, item, true, now) == 75 && com.mrgregles.bsp_core.shop.Shops.price(shop, item, false, now) == 20, "the offer cuts the buy price only");
        com.mrgregles.bsp_core.shop.Shops.Outcome[] o = new com.mrgregles.bsp_core.shop.Shops.Outcome[1];
        player.getInventory().add(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COBBLESTONE, 40));
        long start = com.mrgregles.bsp_core.bank.Bank.pieces(server, id);
        com.mrgregles.bsp_core.shop.Shops.sell(server, player, shop, index, 10, false, x -> o[0] = x);
        h.assertTrue(o[0].ok() && o[0].lots() == 2 && o[0].amount() == 40 && player.getInventory().countItem(net.minecraft.world.item.Items.COBBLESTONE) == 8, "sold two full lots of 16, 8 left: " + o[0]);
        h.assertTrue(com.mrgregles.bsp_core.bank.Bank.pieces(server, id) == start + 40, "paid 40");
        com.mrgregles.bsp_core.shop.Shops.sellAll(server, player, shop, false, x -> o[0] = x);
        h.assertTrue(!o[0].ok() && o[0].key().equals("none_held"), "sell all with no full lot left: " + o[0]);
        shop.buyOnly = true;
        player.getInventory().add(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COBBLESTONE, 16));
        com.mrgregles.bsp_core.shop.Shops.sell(server, player, shop, index, 1, false, x -> o[0] = x);
        h.assertTrue(!o[0].ok() && o[0].key().equals("not_bought"), "a buy-only shop buys nothing");
        com.mrgregles.bsp_core.shop.Shops.buy(server, player, shop, pi, 5, false, x -> o[0] = x);
        h.assertTrue(o[0].ok() && o[0].lots() == 2, "per-player stock caps the buy at 2: " + o[0]);
        com.mrgregles.bsp_core.shop.Shops.buy(server, player, shop, pi, 1, false, x -> o[0] = x);
        h.assertTrue(!o[0].ok() && o[0].key().equals("sold_out"), "and then it is sold out for this player");
        h.assertTrue(com.mrgregles.bsp_core.shop.Shops.stockLeft(server, shop, pi, UUID.randomUUID(), now) == 2, "another player still has two");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void shop_rotation_draws_and_open_hours_follow_both_clocks(GameTestHelper h) {
        var server = server(h);
        var shop = ShopTestKit.on(server, "night_" + Long.toHexString(System.nanoTime()), "Night Market", com.mrgregles.bsp_core.shop.Shop.Kind.ROTATING);
        shop.displaySlots = 3;
        for (int i = 0; i < 10; i++) {
            var it = new com.mrgregles.bsp_core.shop.ShopItem();
            it.stack = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.PAPER, i + 1);
            it.buy = 10;
            shop.add(it);
        }
        com.mrgregles.bsp_core.shop.Shops.save(server, shop);
        long now = System.currentTimeMillis();
        var first = com.mrgregles.bsp_core.shop.Shops.visible(server, shop, now);
        h.assertTrue(first.size() == 3 && new java.util.HashSet<>(first).size() == 3, "three distinct items drawn: " + first);
        h.assertTrue(com.mrgregles.bsp_core.shop.Shops.visible(server, shop, now + 1000).equals(first), "the draw holds until the next rotation");
        var later = com.mrgregles.bsp_core.shop.Shops.visible(server, shop, now + shop.intervalMs + 1);
        h.assertTrue(later.size() == 3, "a new draw after the interval: " + later);
        var real = new com.mrgregles.bsp_core.shop.OpenHours(com.mrgregles.bsp_core.shop.OpenHours.Mode.REAL, 9 * 60, 21 * 60);
        h.assertTrue(real.isOpenAt(10 * 60) && !real.isOpenAt(22 * 60) && real.untilOpen(22 * 60) == 11 * 60, "real clock 09:00 to 21:00");
        var night = new com.mrgregles.bsp_core.shop.OpenHours(com.mrgregles.bsp_core.shop.OpenHours.Mode.GAME, 13000, 1000);
        h.assertTrue(night.isOpenAt(18000) && night.isOpenAt(500) && !night.isOpenAt(6000) && night.untilOpen(6000) == 7000, "a game-time window wrapping past midnight");
        h.assertTrue(com.mrgregles.bsp_core.shop.OpenHours.ALWAYS.isOpenAt(0), "always open");
        var ledger = com.mrgregles.bsp_core.shop.ShopLedger.load(com.mrgregles.bsp_core.shop.ShopLedger.get(server).save(new net.minecraft.nbt.CompoundTag()));
        h.assertTrue(ledger.shop(shop.id) != null && ledger.shop(shop.id).all().size() == 10 && ledger.shop(shop.id).kind == com.mrgregles.bsp_core.shop.Shop.Kind.ROTATING, "shops survive a save and load");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void sell_here_quotes_full_lots_the_shop_buys(GameTestHelper h) {
        var server = server(h);
        var player = h.makeMockPlayer();
        var shop = ShopTestKit.on(server, "pantry_" + Long.toHexString(System.nanoTime()), "Pantry", com.mrgregles.bsp_core.shop.Shop.Kind.SHOP);
        var bread = new com.mrgregles.bsp_core.shop.ShopItem();
        bread.stack = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BREAD, 4);
        bread.buy = 12;
        bread.sell = 3;
        shop.add(bread);
        var torch = new com.mrgregles.bsp_core.shop.ShopItem();
        torch.stack = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.TORCH, 1);
        torch.buy = 2;
        shop.add(torch);
        com.mrgregles.bsp_core.shop.Shops.save(server, shop);
        var menu = new com.mrgregles.bsp_core.shop.SellHereMenu(1, player.getInventory(), shop.id, null, false, null);
        menu.grid.setStackInSlot(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BREAD, 10));
        menu.grid.setStackInSlot(1, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.TORCH, 5));
        menu.grid.setStackInSlot(2, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND, 1));
        long[] q = menu.quote(server, shop, System.currentTimeMillis());
        h.assertTrue(q[0] == 2 && q[1] == 6, "ten bread is two full lots for 6; torches (no sell price) and diamonds count nothing: " + q[0] + ", " + q[1]);
        shop.buyOnly = true;
        q = menu.quote(server, shop, System.currentTimeMillis());
        h.assertTrue(q[0] == 0, "a buy-only shop quotes nothing");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void shop_per_player_limits_refill_on_their_own_by_countdown_and_fixed_time(GameTestHelper h) {
        var server = server(h);
        var player = h.makeMockPlayer();
        UUID id = player.getUUID();
        com.mrgregles.bsp_core.bank.Bank.ensure(server, id, "Ida", g -> {});
        com.mrgregles.bsp_core.bank.Bank.give(server, id, 100_000, com.mrgregles.bsp_core.bank.BankTransaction.Type.ADMIN, "test", "", r -> {});
        var shop = ShopTestKit.on(server, "daily_" + Long.toHexString(System.nanoTime()), "Daily", com.mrgregles.bsp_core.shop.Shop.Kind.SHOP);
        var lantern = new com.mrgregles.bsp_core.shop.ShopItem();
        lantern.stack = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.LANTERN, 1);
        lantern.buy = 10;
        lantern.stockPlayer = 2;
        lantern.stockRefill = com.mrgregles.bsp_core.shop.Refill.after(60); // no shop-wide stock: the per-player rule follows this one (same)
        int li = shop.add(lantern);
        var bread = new com.mrgregles.bsp_core.shop.ShopItem();
        bread.stack = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BREAD, 1);
        bread.buy = 5;
        bread.stockPlayer = 1;
        bread.stockPlayerRefill = com.mrgregles.bsp_core.shop.Refill.parse("day 06:00");
        int bi = shop.add(bread);
        com.mrgregles.bsp_core.shop.Shops.save(server, shop);
        var zone = com.mrgregles.bsp_core.shop.Shops.zone();
        long t0 = java.time.ZonedDateTime.of(2026, 10, 26, 12, 0, 0, 0, zone).toInstant().toEpochMilli(); // a Monday, noon
        long[] clock = {t0};
        com.mrgregles.bsp_core.shop.Shops.Outcome[] o = new com.mrgregles.bsp_core.shop.Shops.Outcome[1];
        com.mrgregles.bsp_core.shop.Shops.useClock(() -> clock[0]);
        try {
            com.mrgregles.bsp_core.shop.Shops.buy(server, player, shop, li, 5, false, x -> o[0] = x);
            h.assertTrue(o[0].ok() && o[0].lots() == 2, "the per-player limit caps the buy at 2: " + o[0]);
            com.mrgregles.bsp_core.shop.Shops.buy(server, player, shop, li, 1, false, x -> o[0] = x);
            h.assertTrue(!o[0].ok() && o[0].key().equals("sold_out"), "then sold out for this player: " + o[0]);
            clock[0] = t0 + 59 * 60_000L;
            h.assertTrue(com.mrgregles.bsp_core.shop.Shops.stockLeft(server, shop, li, id, clock[0]) == 0, "59 minutes on: still none");
            var limit = com.mrgregles.bsp_core.shop.Shops.limit(server, shop, li, id, false, clock[0]);
            h.assertTrue(limit.left() == 0 && limit.of() == 2 && limit.refillIn() == 60_000L && limit.rule().equals("1h"), "the card says none of 2, refilling in a minute: " + limit);
            clock[0] = t0 + 61 * 60_000L;
            h.assertTrue(com.mrgregles.bsp_core.shop.Shops.stockLeft(server, shop, li, id, clock[0]) == 2, "an hour after running out it refills on its own, with no shop-wide stock");
            clock[0] = t0;
            com.mrgregles.bsp_core.shop.Shops.buy(server, player, shop, bi, 1, false, x -> o[0] = x);
            h.assertTrue(o[0].ok() && com.mrgregles.bsp_core.shop.Shops.stockLeft(server, shop, bi, id, clock[0]) == 0, "one bread a day, bought");
            clock[0] = t0 + 17 * 3_600_000L + 59 * 60_000L; // Tuesday 05:59
            h.assertTrue(com.mrgregles.bsp_core.shop.Shops.stockLeft(server, shop, bi, id, clock[0]) == 0, "not before 06:00 the next day");
            var dayLimit = com.mrgregles.bsp_core.shop.Shops.limit(server, shop, bi, id, false, clock[0]);
            h.assertTrue(dayLimit.refillIn() == 60_000L && dayLimit.rule().equals("day 06:00"), "and the card counts down to 06:00: " + dayLimit);
            clock[0] = t0 + 18 * 3_600_000L; // Tuesday 06:00
            h.assertTrue(com.mrgregles.bsp_core.shop.Shops.stockLeft(server, shop, bi, id, clock[0]) == 1, "refilled at 06:00");
        } finally {
            com.mrgregles.bsp_core.shop.Shops.useClock(null);
        }
        var weekly = com.mrgregles.bsp_core.shop.Refill.parse("Mon 00:00");
        long monday = java.time.ZonedDateTime.of(2026, 10, 26, 0, 0, 0, 0, zone).toInstant().toEpochMilli();
        h.assertTrue(weekly != null && weekly.text().equals("monday 00:00") && weekly.periodStart(t0, zone) == monday && weekly.nextAt(t0, zone) == java.time.ZonedDateTime.of(2026, 11, 2, 0, 0, 0, 0, zone).toInstant().toEpochMilli(),
                "a weekly rule's last and next refill are this Monday and next Monday at 00:00");
        h.assertTrue(com.mrgregles.bsp_core.shop.Refill.parse("720").text().equals("12h") && com.mrgregles.bsp_core.shop.Refill.parse("90m").text().equals("90m") && com.mrgregles.bsp_core.shop.Refill.parse("rotation") == com.mrgregles.bsp_core.shop.Refill.ROTATION
                && com.mrgregles.bsp_core.shop.Refill.parse("sometimes") == null && com.mrgregles.bsp_core.shop.Refill.parse("day 25:00") == null, "rules read back as written; nonsense is refused");
        var old = lantern.save();
        old.remove("StockRefill");
        old.remove("StockPlayerRefill");
        old.putLong("Restock", 30 * 60_000L);
        var loaded = com.mrgregles.bsp_core.shop.ShopItem.load(old);
        h.assertTrue(loaded.stockRefill.kind() == com.mrgregles.bsp_core.shop.Refill.Kind.AFTER && loaded.stockRefill.minutes() == 30 && loaded.stockPlayerRule() == loaded.stockRefill && loaded.sellGlobal == -1 && loaded.sellPlayer == -1,
                "a card saved before the rules: its restock minutes become the rule for both stock counts, and it has no sell limits");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void shop_sell_limits_cap_sales_per_player_and_for_everyone(GameTestHelper h) {
        var server = server(h);
        var ann = h.makeMockPlayer();
        var bob = h.makeMockPlayer();
        for (var p : List.of(ann, bob)) {
            com.mrgregles.bsp_core.bank.Bank.ensure(server, p.getUUID(), "Seller", g -> {});
            com.mrgregles.bsp_core.bank.Bank.give(server, p.getUUID(), 10_000, com.mrgregles.bsp_core.bank.BankTransaction.Type.ADMIN, "test", "", r -> {});
        }
        String id = "challenge_" + Long.toHexString(System.nanoTime());
        var shop = ShopTestKit.on(server, id, "Challenge", com.mrgregles.bsp_core.shop.Shop.Kind.SHOP);
        var cobble = new com.mrgregles.bsp_core.shop.ShopItem();
        cobble.stack = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COBBLESTONE, 16);
        cobble.buy = 100;
        cobble.sell = 20;
        cobble.stockGlobal = 10;
        cobble.sellPlayer = 3;
        cobble.sellGlobal = 5;
        int ci = shop.add(cobble);
        com.mrgregles.bsp_core.shop.Shops.save(server, shop);
        var items = net.minecraft.world.item.Items.COBBLESTONE;
        long now = System.currentTimeMillis();
        com.mrgregles.bsp_core.shop.Shops.Outcome[] o = new com.mrgregles.bsp_core.shop.Shops.Outcome[1];
        ann.getInventory().add(new net.minecraft.world.item.ItemStack(items, 64));
        ann.getInventory().add(new net.minecraft.world.item.ItemStack(items, 16));
        com.mrgregles.bsp_core.shop.Shops.sell(server, ann, shop, ci, 4, true, x -> o[0] = x);
        h.assertTrue(o[0].ok() && o[0].lots() == 3 && com.mrgregles.bsp_core.shop.Shops.sellLeft(server, shop, ci, ann.getUUID(), now) == 3, "test mode quotes the capped sale and counts nothing: " + o[0]);
        long start = com.mrgregles.bsp_core.bank.Bank.pieces(server, ann.getUUID());
        com.mrgregles.bsp_core.shop.Shops.sell(server, ann, shop, ci, 10, false, x -> o[0] = x);
        h.assertTrue(o[0].ok() && o[0].key().equals("sold_capped") && o[0].lots() == 3 && o[0].amount() == 60, "Ann's limit of 3 sells three lots and says so: " + o[0]);
        h.assertTrue(ann.getInventory().countItem(items) == 32 && com.mrgregles.bsp_core.bank.Bank.pieces(server, ann.getUUID()) == start + 60, "the other two lots stay with her; 60 paid");
        com.mrgregles.bsp_core.shop.Shops.sell(server, ann, shop, ci, 1, false, x -> o[0] = x);
        h.assertTrue(!o[0].ok() && o[0].key().equals("sell_full") && ann.getInventory().countItem(items) == 32, "then the shop takes no more from her: " + o[0]);
        h.assertTrue(com.mrgregles.bsp_core.shop.Shops.sellLeft(server, shop, ci, bob.getUUID(), now) == 2, "two left for everyone, so Bob may sell two");
        bob.getInventory().add(new net.minecraft.world.item.ItemStack(items, 64));
        com.mrgregles.bsp_core.shop.Shops.sell(server, bob, shop, ci, 4, false, x -> o[0] = x);
        h.assertTrue(o[0].ok() && o[0].key().equals("sold_capped") && o[0].lots() == 2 && bob.getInventory().countItem(items) == 32, "Bob sells the two the shop-wide limit leaves: " + o[0]);
        var limit = com.mrgregles.bsp_core.shop.Shops.limit(server, shop, ci, bob.getUUID(), true, now);
        h.assertTrue(limit.left() == 0 && limit.of() == 5 && limit.everyone() == -1, "the card shows the shop-wide limit, used up: " + limit);
        h.assertTrue(com.mrgregles.bsp_core.shop.Shops.stockLeft(server, shop, ci, ann.getUUID(), now) == 10, "selling never refills or uses stock");
        com.mrgregles.bsp_core.shop.Shops.buy(server, ann, shop, ci, 1, false, x -> o[0] = x);
        h.assertTrue(o[0].ok() && com.mrgregles.bsp_core.shop.Shops.stockLeft(server, shop, ci, ann.getUUID(), now) == 9 && com.mrgregles.bsp_core.shop.Shops.sellLeft(server, shop, ci, ann.getUUID(), now) == 0, "and buying never gives back sell room");
        var copy = com.mrgregles.bsp_core.shop.ShopLedger.load(com.mrgregles.bsp_core.shop.Shops.ledger(server).save(new net.minecraft.nbt.CompoundTag()));
        h.assertTrue(copy.stock(id, ci).sell.left == 0 && copy.stock(id, ci).sellers.get(ann.getUUID()).left == 0 && copy.stock(id, ci).stock.left == 9, "the counts are saved with the world");
        com.mrgregles.bsp_core.shop.Shops.ledger(server).stock(id, ci).reset();
        h.assertTrue(com.mrgregles.bsp_core.shop.Shops.sellLeft(server, shop, ci, ann.getUUID(), now) == 3 && com.mrgregles.bsp_core.shop.Shops.stockLeft(server, shop, ci, ann.getUUID(), now) == 10, "a reset fills every count on the card");
        var A = com.mrgregles.bsp_core.network.ShopConfigActionPacket.Action.SET_ITEM;
        h.assertTrue(com.mrgregles.bsp_core.network.ShopConfigActionPacket.apply(server, null, new com.mrgregles.bsp_core.network.ShopConfigActionPacket(A, "sellrefill", "monday 00:00", ci, 0), id).equals("saved")
                && com.mrgregles.bsp_core.network.ShopConfigActionPacket.apply(server, null, new com.mrgregles.bsp_core.network.ShopConfigActionPacket(A, "sellplayerrefill", "same", ci, 0), id).equals("saved")
                && shop.item(ci).sellPlayerRule().text().equals("monday 00:00"), "the Workbench sets the refill rules; a per-player rule may follow the shop-wide one");
        h.assertTrue(com.mrgregles.bsp_core.network.ShopConfigActionPacket.apply(server, null, new com.mrgregles.bsp_core.network.ShopConfigActionPacket(A, "sellrefill", "same", ci, 0), id).equals("bad_value")
                && com.mrgregles.bsp_core.network.ShopConfigActionPacket.apply(server, null, new com.mrgregles.bsp_core.network.ShopConfigActionPacket(A, "sellglobal", "1", ci, 0), id).equals("saved") && shop.item(ci).sellGlobal == 1,
                "a shop-wide rule cannot be same; the limits are set by value");
        // a card the shop only buys counts as out for stalls once its shop-wide sell room is used up
        var stall = ShopTestKit.on(server, "stall_" + Long.toHexString(System.nanoTime()), "Buyer", com.mrgregles.bsp_core.shop.Shop.Kind.SHOP);
        var wanted = new com.mrgregles.bsp_core.shop.ShopItem();
        wanted.stack = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COBBLESTONE, 16);
        wanted.sell = 20;
        wanted.sellGlobal = 1;
        int wi = stall.add(wanted);
        com.mrgregles.bsp_core.shop.Shops.save(server, stall);
        h.assertTrue(com.mrgregles.bsp_core.shop.Shops.anyStock(server, stall), "a stall buying cobblestone is live");
        com.mrgregles.bsp_core.shop.Shops.sell(server, ann, stall, wi, 1, false, x -> o[0] = x);
        h.assertTrue(o[0].ok() && !com.mrgregles.bsp_core.shop.Shops.anyStock(server, stall) && !com.mrgregles.bsp_core.shop.Shops.live(server, stall, wi, System.currentTimeMillis()), "and out once it takes no more");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void sell_all_and_sell_here_stop_at_sell_limits_and_hand_back_the_rest(GameTestHelper h) {
        var server = server(h);
        var player = com.mrgregles.bsp_core.gametest.MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        UUID id = player.getUUID();
        com.mrgregles.bsp_core.bank.Bank.ensure(server, id, "Kit", g -> {});
        var shop = ShopTestKit.on(server, "bakery_" + Long.toHexString(System.nanoTime()), "Bakery", com.mrgregles.bsp_core.shop.Shop.Kind.SHOP);
        var bread = new com.mrgregles.bsp_core.shop.ShopItem();
        bread.stack = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BREAD, 4);
        bread.sell = 3;
        bread.sellPlayer = 2;
        int bi = shop.add(bread);
        var coal = new com.mrgregles.bsp_core.shop.ShopItem();
        coal.stack = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COAL, 8);
        coal.sell = 5;
        shop.add(coal);
        com.mrgregles.bsp_core.shop.Shops.save(server, shop);
        player.getInventory().add(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BREAD, 20));
        player.getInventory().add(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COAL, 16));
        com.mrgregles.bsp_core.shop.Shops.Outcome[] o = new com.mrgregles.bsp_core.shop.Shops.Outcome[1];
        com.mrgregles.bsp_core.shop.Shops.sellAll(server, player, shop, false, x -> o[0] = x);
        h.assertTrue(o[0].ok() && o[0].key().equals("sold_all_capped") && o[0].lots() == 4 && o[0].amount() == 16, "two lots of bread (its limit) and two of coal: " + o[0]);
        h.assertTrue(player.getInventory().countItem(net.minecraft.world.item.Items.BREAD) == 12 && player.getInventory().countItem(net.minecraft.world.item.Items.COAL) == 0, "the rest of the bread stays in the inventory");
        com.mrgregles.bsp_core.shop.Shops.sellAll(server, player, shop, false, x -> o[0] = x);
        h.assertTrue(!o[0].ok() && o[0].key().equals("sell_full"), "a second Sell all says the shop takes no more: " + o[0]);
        com.mrgregles.bsp_core.shop.Shops.ledger(server).stock(shop.id, bi).reset();
        var menu = new com.mrgregles.bsp_core.shop.SellHereMenu(1, player.getInventory(), shop.id, null, false, null);
        player.getInventory().clearContent();
        menu.grid.setStackInSlot(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BREAD, 4));
        menu.grid.setStackInSlot(1, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BREAD, 12));
        long[] q = menu.quote(server, shop, System.currentTimeMillis());
        h.assertTrue(q[0] == 2 && q[1] == 6, "the grid quotes two lots across both slots (the limit), for 6: " + q[0] + ", " + q[1]);
        long start = com.mrgregles.bsp_core.bank.Bank.pieces(server, id);
        menu.sellAll(player);
        h.assertTrue(menu.lots == 2 && menu.total == 6 && menu.capped && com.mrgregles.bsp_core.bank.Bank.pieces(server, id) == start + 6, "two lots sold, the limit noted");
        h.assertTrue(player.getInventory().countItem(net.minecraft.world.item.Items.BREAD) == 8 && menu.grid.getStackInSlot(1).isEmpty(), "the other eight bread are handed back");
        h.assertTrue(com.mrgregles.bsp_core.shop.Shops.sellLeft(server, shop, bi, id, System.currentTimeMillis()) == 0, "and the grid's sale counted against the limit");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void rotating_shop_trades_only_the_cards_on_show_and_refills_each_rotation(GameTestHelper h) {
        var server = server(h);
        var player = com.mrgregles.bsp_core.gametest.MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        UUID id = player.getUUID();
        com.mrgregles.bsp_core.bank.Bank.ensure(server, id, "Rae", g -> {});
        var shop = ShopTestKit.on(server, "weekly_" + Long.toHexString(System.nanoTime()), "Weekly", com.mrgregles.bsp_core.shop.Shop.Kind.ROTATING);
        shop.displaySlots = 1;
        shop.intervalMs = 3_600_000L;
        var kinds = List.of(net.minecraft.world.item.Items.PAPER, net.minecraft.world.item.Items.BOOK, net.minecraft.world.item.Items.FEATHER);
        for (var k : kinds) {
            var it = new com.mrgregles.bsp_core.shop.ShopItem();
            it.stack = new net.minecraft.world.item.ItemStack(k, 1);
            it.buy = 5;
            it.sell = 2;
            it.sellPlayer = 1;
            it.sellRefill = com.mrgregles.bsp_core.shop.Refill.ROTATION;
            shop.add(it);
        }
        com.mrgregles.bsp_core.shop.Shops.save(server, shop);
        long t0 = System.currentTimeMillis();
        long[] clock = {t0};
        com.mrgregles.bsp_core.shop.Shops.Outcome[] o = new com.mrgregles.bsp_core.shop.Shops.Outcome[1];
        com.mrgregles.bsp_core.shop.Shops.useClock(() -> clock[0]);
        try {
            int shown = com.mrgregles.bsp_core.shop.Shops.visible(server, shop, t0).get(0), other = (shown + 1) % 3;
            for (var k : kinds) {
                player.getInventory().add(new net.minecraft.world.item.ItemStack(k, 2));
            }
            com.mrgregles.bsp_core.shop.Shops.sell(server, player, shop, other, 1, false, x -> o[0] = x);
            h.assertTrue(!o[0].ok() && o[0].key().equals("not_drawn"), "a card of the pool that is not on show is not bought: " + o[0]);
            com.mrgregles.bsp_core.shop.Shops.sellAll(server, player, shop, false, x -> o[0] = x);
            h.assertTrue(o[0].ok() && o[0].lots() == 1 && o[0].key().equals("sold_all_capped"), "Sell all takes only the card on show, up to its limit: " + o[0]);
            h.assertTrue(player.getInventory().countItem(kinds.get(shown)) == 1 && player.getInventory().countItem(kinds.get(other)) == 2 && player.getInventory().countItem(kinds.get((shown + 2) % 3)) == 2, "nothing else was taken");
            var menu = new com.mrgregles.bsp_core.shop.SellHereMenu(1, player.getInventory(), shop.id, null, false, null);
            menu.grid.setStackInSlot(0, new net.minecraft.world.item.ItemStack(kinds.get(other), 2));
            h.assertTrue(menu.quote(server, shop, t0)[0] == 0, "the Sell Here grid quotes nothing for a card not on show");
            h.assertTrue(com.mrgregles.bsp_core.shop.Shops.sellLeft(server, shop, shown, id, t0) == 0, "the card on show takes no more this rotation");
            clock[0] = t0 + 3_600_000L + 1;
            com.mrgregles.bsp_core.shop.Shops.visible(server, shop, clock[0]);
            h.assertTrue(com.mrgregles.bsp_core.shop.Shops.ledger(server).draw(shop.id).drawnAt == clock[0], "a new draw is made when the interval is up");
            h.assertTrue(com.mrgregles.bsp_core.shop.Shops.sellLeft(server, shop, shown, id, clock[0]) == 1, "and a limit that refills each rotation is full again");
        } finally {
            com.mrgregles.bsp_core.shop.Shops.useClock(null);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void workbench_sets_limits_refills_a_card_and_keeps_rotation_to_rotating_shops(GameTestHelper h) {
        var server = server(h);
        String id = "wb_" + Long.toHexString(System.nanoTime()), rid = "wbr_" + Long.toHexString(System.nanoTime());
        java.util.function.BiFunction<String, com.mrgregles.bsp_core.network.ShopConfigActionPacket, String> run = (shopId, m) -> com.mrgregles.bsp_core.network.ShopConfigActionPacket.apply(server, null, m, shopId);
        java.util.function.Function<String[], com.mrgregles.bsp_core.network.ShopConfigActionPacket> set = f -> new com.mrgregles.bsp_core.network.ShopConfigActionPacket(com.mrgregles.bsp_core.network.ShopConfigActionPacket.Action.SET_ITEM, f[0], f[1], 0, 0);
        h.assertTrue(run.apply(id, new com.mrgregles.bsp_core.network.ShopConfigActionPacket(com.mrgregles.bsp_core.network.ShopConfigActionPacket.Action.CREATE, id, "SHOP", 0, 0)).equals("created")
                && run.apply(id, new com.mrgregles.bsp_core.network.ShopConfigActionPacket(com.mrgregles.bsp_core.network.ShopConfigActionPacket.Action.ADD_ITEM, "minecraft:bread", "", 0, 4)).equals("saved"), "a shop with a bread card");
        var shop = com.mrgregles.bsp_core.shop.Shops.ledger(server).shop(id);
        h.assertTrue(run.apply(id, set.apply(new String[]{"sellglobal", "5"})).equals("saved") && run.apply(id, set.apply(new String[]{"sellplayer", "none"})).equals("saved")
                && shop.item(0).sellGlobal == 5 && shop.item(0).sellPlayer == -1, "the LIMITS tab sets a shop-wide sell limit, and none clears the per-player one");
        h.assertTrue(run.apply(id, set.apply(new String[]{"sellrefill", "rotation"})).equals("rotation_only") && shop.item(0).sellRefill.kind() == com.mrgregles.bsp_core.shop.Refill.Kind.NEVER,
                "a shop that does not rotate refuses a rotation refill");
        h.assertTrue(run.apply(id, set.apply(new String[]{"sellrefill", "day 00:00"})).equals("saved") && run.apply(id, set.apply(new String[]{"stockplayerrefill", "12h"})).equals("saved")
                && shop.item(0).sellRefill.text().equals("day 00:00") && shop.item(0).stockPlayerRule().text().equals("12h"), "fixed-time and countdown rules are taken");
        long now = System.currentTimeMillis();
        com.mrgregles.bsp_core.shop.Shops.everyoneLeft(server, shop, 0, true, now);
        com.mrgregles.bsp_core.shop.Shops.ledger(server).stock(id, 0).sell.left = 2;
        h.assertTrue(com.mrgregles.bsp_core.shop.Shops.everyoneLeft(server, shop, 0, true, now) == 2 && com.mrgregles.bsp_core.shop.Shops.everyoneLeft(server, shop, 0, false, now) == -1, "the tab's count: 2 left to sell, no stock limit");
        h.assertTrue(run.apply(id, new com.mrgregles.bsp_core.network.ShopConfigActionPacket(com.mrgregles.bsp_core.network.ShopConfigActionPacket.Action.REFILL_ITEM, "", "", 0, 0)).equals("refilled")
                && com.mrgregles.bsp_core.shop.Shops.everyoneLeft(server, shop, 0, true, now) == 5, "Refill now fills the card's counts");
        var packet = new com.mrgregles.bsp_core.network.ShopConfigDataPacket(List.of(), shop.save(), new int[]{-1}, new int[]{5}, "saved", new String[0]);
        var buf = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        com.mrgregles.bsp_core.network.ShopConfigDataPacket.encode(packet, buf);
        var back = com.mrgregles.bsp_core.network.ShopConfigDataPacket.decode(buf);
        h.assertTrue(back.stockLeft()[0] == -1 && back.sellLeft()[0] == 5 && com.mrgregles.bsp_core.shop.Shop.load(back.shop()).item(0).sellRefill.text().equals("day 00:00"), "the counts and rules reach the Workbench");
        h.assertTrue(run.apply(rid, new com.mrgregles.bsp_core.network.ShopConfigActionPacket(com.mrgregles.bsp_core.network.ShopConfigActionPacket.Action.CREATE, rid, "ROTATING", 0, 0)).equals("created")
                && run.apply(rid, new com.mrgregles.bsp_core.network.ShopConfigActionPacket(com.mrgregles.bsp_core.network.ShopConfigActionPacket.Action.ADD_ITEM, "minecraft:paper", "", 0, 1)).equals("saved")
                && run.apply(rid, set.apply(new String[]{"sellrefill", "rotation"})).equals("saved"), "a rotating shop takes a rotation refill");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void shop_counts_on_a_network_are_held_in_the_shared_store_before_a_trade(GameTestHelper h) {
        var server = server(h);
        var ann = h.makeMockPlayer();
        var bob = h.makeMockPlayer();
        var cal = h.makeMockPlayer();
        for (var p : List.of(ann, bob, cal)) {
            com.mrgregles.bsp_core.bank.Bank.ensure(server, p.getUUID(), "Net", g -> {});
            com.mrgregles.bsp_core.bank.Bank.give(server, p.getUUID(), 10_000, com.mrgregles.bsp_core.bank.BankTransaction.Type.ADMIN, "test", "", r -> {});
        }
        String id = "net_" + Long.toHexString(System.nanoTime());
        var shop = ShopTestKit.on(server, id, "Net Shop", com.mrgregles.bsp_core.shop.Shop.Kind.SHOP);
        var iron = new com.mrgregles.bsp_core.shop.ShopItem();
        iron.stack = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_INGOT, 1);
        iron.buy = 10;
        iron.sell = 5;
        iron.stockGlobal = 3;
        iron.stockPlayer = 2;
        iron.sellGlobal = 2;
        shop.add(iron);
        var torch = new com.mrgregles.bsp_core.shop.ShopItem();
        torch.stack = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.TORCH, 1);
        torch.buy = 1;
        shop.add(torch);
        var lamp = new com.mrgregles.bsp_core.shop.ShopItem();
        lamp.stack = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.LANTERN, 1);
        lamp.buy = 2;
        lamp.stockPlayer = 1;
        lamp.stockRefill = com.mrgregles.bsp_core.shop.Refill.after(1);
        shop.add(lamp);
        com.mrgregles.bsp_core.shop.Shops.save(server, shop);
        var store = new MemoryCounts();
        long t0 = System.currentTimeMillis();
        long[] clock = {t0};
        com.mrgregles.bsp_core.shop.Shops.Outcome[] o = new com.mrgregles.bsp_core.shop.Shops.Outcome[1];
        String all = com.mrgregles.bsp_core.shop.CountStore.key(0, false, null), sold = com.mrgregles.bsp_core.shop.CountStore.key(0, true, null);
        com.mrgregles.bsp_core.shop.Shops.useCountStore(store);
        com.mrgregles.bsp_core.shop.Shops.useClock(() -> clock[0]);
        try {
            h.assertTrue(com.mrgregles.bsp_core.shop.Shops.sharedCounts(), "with a store the counts are the network's");
            com.mrgregles.bsp_core.shop.Shops.buy(server, ann, shop, 0, 5, false, x -> o[0] = x);
            h.assertTrue(o[0].ok() && o[0].lots() == 2 && store.read(id).get(all).left == 1 && store.read(id).get(com.mrgregles.bsp_core.shop.CountStore.key(0, false, ann.getUUID())).left == 0,
                    "Ann's two lots are taken from the shared counts: one left for everyone: " + o[0] + " " + store.read(id).keySet());
            com.mrgregles.bsp_core.shop.Shops.ledger(server).clearCounts(id); // as a server whose own copy is out of date
            h.assertTrue(com.mrgregles.bsp_core.shop.Shops.stockLeft(server, shop, 0, bob.getUUID(), clock[0]) == 2, "that server's copy still says two for Bob");
            com.mrgregles.bsp_core.shop.Shops.buy(server, bob, shop, 0, 2, false, x -> o[0] = x);
            h.assertTrue(o[0].ok() && o[0].lots() == 1, "but the shared counts give him only the last lot: " + o[0]);
            h.assertTrue(com.mrgregles.bsp_core.shop.Shops.stockLeft(server, shop, 0, bob.getUUID(), clock[0]) == 0, "and this server's copy now says none");
            com.mrgregles.bsp_core.shop.Shops.resetCounts(server, shop, 0, 0);
            h.assertTrue(!store.read(id).containsKey(all), "a reset drops the shared counts too");
            com.mrgregles.bsp_core.bank.Bank.set(server, cal.getUUID(), 0, "test", r -> {});
            com.mrgregles.bsp_core.shop.Shops.buy(server, cal, shop, 0, 1, false, x -> o[0] = x);
            h.assertTrue(!o[0].ok() && o[0].key().equals("short") && store.read(id).get(all).left == 3 && !store.read(id).containsKey(com.mrgregles.bsp_core.shop.CountStore.key(0, false, cal.getUUID())),
                    "a payment that fails gives the held lot back: " + o[0]);
            ann.getInventory().add(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_INGOT, 1));
            com.mrgregles.bsp_core.shop.Shops.sell(server, ann, shop, 0, 3, false, x -> o[0] = x);
            h.assertTrue(o[0].ok() && o[0].key().equals("sold_capped") && o[0].lots() == 2 && store.read(id).get(sold).left == 0 && ann.getInventory().countItem(net.minecraft.world.item.Items.IRON_INGOT) == 1,
                    "a sale holds the shared sell room first: two of three sold: " + o[0]);
            store.reset(id, 0, 0); // refilled on another server
            h.assertTrue(com.mrgregles.bsp_core.shop.Shops.sellLeft(server, shop, 0, ann.getUUID(), clock[0]) == 0, "this server's copy has not heard yet");
            com.mrgregles.bsp_core.shop.Shops.pull(server, shop, () -> {});
            h.assertTrue(com.mrgregles.bsp_core.shop.Shops.sellLeft(server, shop, 0, ann.getUUID(), clock[0]) == 2, "pulling the shop's counts brings the network's in");
            com.mrgregles.bsp_core.shop.Shops.buy(server, ann, shop, 1, 1, false, x -> o[0] = x);
            h.assertTrue(o[0].ok() && !store.read(id).containsKey(com.mrgregles.bsp_core.shop.CountStore.key(1, false, null)), "a card without limits never touches the shared counts");
            com.mrgregles.bsp_core.shop.Shops.buy(server, ann, shop, 2, 1, false, x -> o[0] = x);
            String annLamp = com.mrgregles.bsp_core.shop.CountStore.key(2, false, ann.getUUID());
            h.assertTrue(o[0].ok() && store.read(id).get(annLamp).left == 0, "Ann's one lantern is counted on the network");
            clock[0] = t0 + 2 * 60_000L;
            com.mrgregles.bsp_core.shop.Shops.sweep(server);
            h.assertTrue(!store.read(id).containsKey(annLamp), "the daily sweep drops a player's count that is full again");
            com.mrgregles.bsp_core.shop.Shops.buy(server, ann, shop, 0, 1, false, x -> o[0] = x);
            h.assertTrue(o[0].ok() && store.read(id).containsKey(all), "card 0 is counted again");
            h.assertTrue(com.mrgregles.bsp_core.network.ShopConfigActionPacket.apply(server, null, new com.mrgregles.bsp_core.network.ShopConfigActionPacket(com.mrgregles.bsp_core.network.ShopConfigActionPacket.Action.MOVE_ITEM, "", "", 0, 2), id).equals("saved")
                    && store.read(id).isEmpty(), "moving a card restarts the counts of every card that changed place: " + store.read(id).keySet());
            h.assertTrue(store.moveOnce("a", Map.of(id, Map.of(all, new com.mrgregles.bsp_core.shop.ShopLedger.Count(1, 0)))) && !store.moveOnce("b", Map.of()) && store.read(id).get(all).left == 1,
                    "only the first server's counts are moved in");
        } finally {
            com.mrgregles.bsp_core.shop.Shops.useCountStore(null);
            com.mrgregles.bsp_core.shop.Shops.useClock(null);
        }
        var down = new com.mrgregles.bsp_core.shop.CountStore() {
            @Override
            public <T> T locked(String s, int c, boolean sel, UUID p, java.util.function.BiFunction<com.mrgregles.bsp_core.shop.ShopLedger.Count, com.mrgregles.bsp_core.shop.ShopLedger.Count, T> f) throws Exception {
                throw new java.sql.SQLException("down");
            }

            @Override
            public Map<String, com.mrgregles.bsp_core.shop.ShopLedger.Count> read(String s) throws Exception {
                throw new java.sql.SQLException("down");
            }

            @Override
            public void reset(String s, int f, int t) throws Exception {
                throw new java.sql.SQLException("down");
            }

            @Override
            public void dropIf(String s, int c, boolean sel, UUID p, int l, long a) throws Exception {
                throw new java.sql.SQLException("down");
            }

            @Override
            public boolean moveOnce(String s, Map<String, Map<String, com.mrgregles.bsp_core.shop.ShopLedger.Count>> m) throws Exception {
                throw new java.sql.SQLException("down");
            }

            @Override
            public com.mrgregles.bsp_core.shop.ShopLedger.Draw drawLocked(String s, java.util.function.UnaryOperator<com.mrgregles.bsp_core.shop.ShopLedger.Draw> f) throws Exception {
                throw new java.sql.SQLException("down");
            }

            @Override
            public void dropDraw(String s) throws Exception {
                throw new java.sql.SQLException("down");
            }
        };
        com.mrgregles.bsp_core.shop.Shops.useCountStore(down);
        try {
            com.mrgregles.bsp_core.shop.Shops.buy(server, bob, shop, 2, 1, false, x -> o[0] = x);
            h.assertTrue(!o[0].ok() && o[0].key().equals("counts_unreachable"), "with the database down a limited card (the iron, last since the move) refuses and changes nothing: " + o[0]);
            com.mrgregles.bsp_core.shop.Shops.buy(server, bob, shop, 0, 1, false, x -> o[0] = x);
            h.assertTrue(o[0].ok(), "a card without limits (the torch, first since the move) still trades: " + o[0]);
        } finally {
            com.mrgregles.bsp_core.shop.Shops.useCountStore(null);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void a_trade_answered_after_the_player_left_takes_and_pays_nothing(GameTestHelper h) {
        var server = server(h);
        var iron = net.minecraft.world.item.Items.IRON_INGOT;
        String id = "left_" + Long.toHexString(System.nanoTime());
        var shop = ShopTestKit.on(server, id, "Left Shop", com.mrgregles.bsp_core.shop.Shop.Kind.SHOP);
        var card = new com.mrgregles.bsp_core.shop.ShopItem();
        card.stack = new net.minecraft.world.item.ItemStack(iron, 1);
        card.buy = 10;
        card.sell = 3;
        card.stockGlobal = 5;
        card.sellGlobal = 5;
        shop.add(card);
        var free = new com.mrgregles.bsp_core.shop.ShopItem(); // takes paper for nothing: the bank refuses a credit of 0
        free.stack = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.PAPER, 1);
        free.sell = 0;
        free.sellGlobal = 5;
        shop.add(free);
        com.mrgregles.bsp_core.shop.Shops.save(server, shop);
        var seller = MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        var buyer = MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        var late = MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        var unlucky = MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        for (var p : List.of(seller, buyer, late, unlucky)) {
            com.mrgregles.bsp_core.bank.Bank.ensure(server, p.getUUID(), "Left", g -> {});
            com.mrgregles.bsp_core.bank.Bank.give(server, p.getUUID(), 10_000, com.mrgregles.bsp_core.bank.BankTransaction.Type.ADMIN, "test", "", r -> {});
        }
        seller.getInventory().add(new net.minecraft.world.item.ItemStack(iron, 4));
        unlucky.getInventory().add(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.PAPER, 3));
        var store = new MemoryCounts();
        com.mrgregles.bsp_core.shop.Shops.Outcome[] o = new com.mrgregles.bsp_core.shop.Shops.Outcome[1];
        String stock = com.mrgregles.bsp_core.shop.CountStore.key(0, false, null), room = com.mrgregles.bsp_core.shop.CountStore.key(0, true, null);
        com.mrgregles.bsp_core.shop.Shops.useCountStore(store);
        try {
            // the seller logs out while the network holds the sell room: their saved inventory keeps the iron, so none is taken or paid
            store.duringLock = seller::disconnect;
            long before = com.mrgregles.bsp_core.bank.Bank.pieces(server, seller.getUUID());
            com.mrgregles.bsp_core.shop.Shops.sell(server, seller, shop, 0, 3, false, x -> o[0] = x);
            h.assertTrue(!o[0].ok() && o[0].key().equals("gone") && seller.getInventory().countItem(iron) == 4 && com.mrgregles.bsp_core.bank.Bank.pieces(server, seller.getUUID()) == before
                    && store.read(id).get(room).left == 5, "a sale answered after the seller left takes nothing, pays nothing and gives the room back: " + o[0]);
            com.mrgregles.bsp_core.shop.Shops.sellAll(server, seller, shop, false, x -> o[0] = x);
            h.assertTrue(!o[0].ok() && seller.getInventory().countItem(iron) == 4 && com.mrgregles.bsp_core.bank.Bank.pieces(server, seller.getUUID()) == before,
                    "Sell all stops the same way: " + o[0]);
            // the buyer logs out while the network holds the stock: nothing is paid or handed out
            store.duringLock = buyer::disconnect;
            before = com.mrgregles.bsp_core.bank.Bank.pieces(server, buyer.getUUID());
            com.mrgregles.bsp_core.shop.Shops.buy(server, buyer, shop, 0, 2, false, x -> o[0] = x);
            h.assertTrue(!o[0].ok() && o[0].key().equals("gone") && buyer.getInventory().countItem(iron) == 0 && com.mrgregles.bsp_core.bank.Bank.pieces(server, buyer.getUUID()) == before
                    && store.read(id).get(stock).left == 5, "a buy answered after the buyer left takes no pieces and gives the stock back: " + o[0]);
            store.duringLock = () -> {};
            // the bank takes the payment after the buyer left: the items wait for their next login
            com.mrgregles.bsp_core.shop.Shops.useBankAnswer(r -> {
                late.disconnect();
                return r;
            });
            before = com.mrgregles.bsp_core.bank.Bank.pieces(server, late.getUUID());
            com.mrgregles.bsp_core.shop.Shops.buy(server, late, shop, 0, 2, false, x -> o[0] = x);
            var owed = com.mrgregles.bsp_core.admin.SeasonData.get(server).pendingItems.get(late.getUUID());
            h.assertTrue(o[0].ok() && o[0].lots() == 2 && com.mrgregles.bsp_core.bank.Bank.pieces(server, late.getUUID()) == before - 20 && late.getInventory().countItem(iron) == 0
                    && owed != null && owed.stream().filter(s -> s.is(iron)).mapToInt(net.minecraft.world.item.ItemStack::getCount).sum() == 2,
                    "a buy paid after the buyer left keeps the two ingots for their next login: " + o[0] + " " + owed);
            // the bank refuses a sale's credit: the paper and the sell room come back
            com.mrgregles.bsp_core.shop.Shops.useBankAnswer(null);
            before = com.mrgregles.bsp_core.bank.Bank.pieces(server, unlucky.getUUID());
            com.mrgregles.bsp_core.shop.Shops.sell(server, unlucky, shop, 1, 3, false, x -> o[0] = x);
            h.assertTrue(!o[0].ok() && o[0].key().equals("credit_failed") && unlucky.getInventory().countItem(net.minecraft.world.item.Items.PAPER) == 3
                    && com.mrgregles.bsp_core.bank.Bank.pieces(server, unlucky.getUUID()) == before && store.read(id).get(com.mrgregles.bsp_core.shop.CountStore.key(1, true, null)).left == 5,
                    "a sale the bank does not credit gives the paper and the room back: " + o[0]);
        } finally {
            com.mrgregles.bsp_core.shop.Shops.useCountStore(null);
            com.mrgregles.bsp_core.shop.Shops.useBankAnswer(null);
            com.mrgregles.bsp_core.admin.SeasonData.get(server).pendingItems.remove(late.getUUID());
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void the_sell_here_box_is_settled_before_its_player_is_saved_at_logout(GameTestHelper h) {
        var server = server(h);
        var iron = net.minecraft.world.item.Items.IRON_INGOT;
        String id = "box_" + Long.toHexString(System.nanoTime());
        var shop = ShopTestKit.on(server, id, "Box Shop", com.mrgregles.bsp_core.shop.Shop.Kind.SHOP);
        var card = new com.mrgregles.bsp_core.shop.ShopItem();
        card.stack = new net.minecraft.world.item.ItemStack(iron, 1);
        card.sell = 3;
        card.sellGlobal = 10;
        shop.add(card);
        com.mrgregles.bsp_core.shop.Shops.save(server, shop);
        var alone = MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        var networked = MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        for (var p : List.of(alone, networked)) {
            com.mrgregles.bsp_core.bank.Bank.ensure(server, p.getUUID(), "Box", g -> {});
        }
        // on a server alone, leaving sells as closing would, before the save
        var box = new com.mrgregles.bsp_core.shop.SellHereMenu(1, alone.getInventory(), id, null, false, null);
        box.grid.setStackInSlot(0, new net.minecraft.world.item.ItemStack(iron, 3));
        box.grid.setStackInSlot(1, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIRT, 2));
        alone.containerMenu = box;
        long before = com.mrgregles.bsp_core.bank.Bank.pieces(server, alone.getUUID());
        com.mrgregles.bsp_core.shop.ShopEvents.onLogout(new net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent(alone));
        h.assertTrue(com.mrgregles.bsp_core.bank.Bank.pieces(server, alone.getUUID()) == before + 9 && alone.getInventory().countItem(net.minecraft.world.item.Items.DIRT) == 2
                && java.util.stream.IntStream.range(0, com.mrgregles.bsp_core.shop.SellHereMenu.GRID).allMatch(i -> box.grid.getStackInSlot(i).isEmpty()),
                "alone, the box sells the iron and hands the dirt back at logout");
        // on a network a sale waits for the database, so everything goes back unsold
        var store = new MemoryCounts();
        var netBox = new com.mrgregles.bsp_core.shop.SellHereMenu(1, networked.getInventory(), id, null, false, null);
        netBox.grid.setStackInSlot(0, new net.minecraft.world.item.ItemStack(iron, 3));
        networked.containerMenu = netBox;
        before = com.mrgregles.bsp_core.bank.Bank.pieces(server, networked.getUUID());
        com.mrgregles.bsp_core.shop.Shops.useCountStore(store);
        try {
            com.mrgregles.bsp_core.shop.ShopEvents.onLogout(new net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent(networked));
        } finally {
            com.mrgregles.bsp_core.shop.Shops.useCountStore(null);
        }
        h.assertTrue(com.mrgregles.bsp_core.bank.Bank.pieces(server, networked.getUUID()) == before && networked.getInventory().countItem(iron) == 3 && netBox.grid.getStackInSlot(0).isEmpty()
                && store.read(id).isEmpty(), "on a network the box hands everything back unsold at logout");
        h.assertTrue(!box.grid.isItemValid(0, new net.minecraft.world.item.ItemStack(com.mrgregles.bsp_core.registry.ModItems.SHATTER_TOTEM.get()))
                && box.grid.isItemValid(0, new net.minecraft.world.item.ItemStack(iron)), "the box takes no Shatter Totem");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void a_trade_notice_reads_one_card_and_a_lock_failure_is_tried_once_more(GameTestHelper h) {
        var server = server(h);
        String id = "notice_" + Long.toHexString(System.nanoTime());
        var shop = ShopTestKit.on(server, id, "Notice", com.mrgregles.bsp_core.shop.Shop.Kind.ROTATING);
        shop.displaySlots = 2;
        shop.intervalMs = 3_600_000L;
        for (var k : List.of(net.minecraft.world.item.Items.PAPER, net.minecraft.world.item.Items.BOOK)) {
            var it = new com.mrgregles.bsp_core.shop.ShopItem();
            it.stack = new net.minecraft.world.item.ItemStack(k, 1);
            it.buy = 5;
            it.stockGlobal = 4;
            it.stockPlayer = 3;
            shop.add(it);
        }
        com.mrgregles.bsp_core.shop.Shops.save(server, shop);
        UUID other = UUID.randomUUID();
        var store = new MemoryCounts();
        long t0 = System.currentTimeMillis();
        long[] clock = {t0};
        com.mrgregles.bsp_core.shop.Shops.useCountStore(store);
        com.mrgregles.bsp_core.shop.Shops.useClock(() -> clock[0]);
        try {
            com.mrgregles.bsp_core.shop.Shops.visible(server, shop, clock[0]);
            // another server sold lots of both cards; its notice names card 0 and the buyer
            store.locked(id, 0, false, other, (all, mine) -> {
                all.left = 1;
                mine.left = 2;
                return null;
            });
            store.locked(id, 1, false, other, (all, mine) -> {
                all.left = 0;
                return null;
            });
            int draws = store.drawCalls, reads = store.fullReads;
            String notice = com.mrgregles.bsp_core.shop.Shops.countNotice(id, 0, false, other);
            h.assertTrue(notice.equals(id + "|0|B|" + other), "the notice names the shop, card, side and player: " + notice);
            com.mrgregles.bsp_core.shop.Shops.heard(server, notice);
            var st = com.mrgregles.bsp_core.shop.Shops.ledger(server).stock(id, 0);
            h.assertTrue(com.mrgregles.bsp_core.shop.Shops.everyoneLeft(server, shop, 0, false, clock[0]) == 1 && st.buyers.get(other) != null && st.buyers.get(other).left == 2,
                    "this server's copy of that card side is brought up to date");
            h.assertTrue(com.mrgregles.bsp_core.shop.Shops.everyoneLeft(server, shop, 1, false, clock[0]) == 4 && store.fullReads == reads && store.drawCalls == draws,
                    "and nothing else is read: no other card, no whole shop, no draw: " + store.fullReads + " " + store.drawCalls);
            // a notice of the shop alone (a reset, a new draw) reads the whole shop and the draw, without locking the draw
            store.draws.get(id).shown.clear();
            store.draws.get(id).shown.add(1);
            com.mrgregles.bsp_core.shop.Shops.heard(server, id);
            h.assertTrue(com.mrgregles.bsp_core.shop.Shops.everyoneLeft(server, shop, 1, false, clock[0]) == 0 && store.fullReads == reads + 1 && store.drawCalls == draws
                    && com.mrgregles.bsp_core.shop.Shops.ledger(server).draw(id).shown.equals(List.of(1)), "a shop notice reads it all and takes the network's draw with no lock");
        } finally {
            com.mrgregles.bsp_core.shop.Shops.useCountStore(null);
            com.mrgregles.bsp_core.shop.Shops.useClock(null);
        }
        // a transaction MySQL ends over a lock (a deadlock, a lock wait) runs once more; anything else is not retried
        java.util.function.BiFunction<int[], Integer, String> attempt = (tries, failures) -> {
            try {
                return com.mrgregles.bsp_core.storage.SqlRetry.once(() -> {
                    if (tries[0]++ < failures) {
                        throw new java.sql.SQLException("lock", "40001", tries[1]);
                    }
                    return "ok";
                });
            } catch (java.sql.SQLException e) {
                return "thrown " + e.getErrorCode();
            }
        };
        int[] deadlock = {0, 1213}, wait = {0, 1205}, syntax = {0, 1064}, twice = {0, 1213};
        h.assertTrue(attempt.apply(deadlock, 1).equals("ok") && deadlock[0] == 2, "a deadlock is tried once more");
        h.assertTrue(attempt.apply(wait, 1).equals("ok") && wait[0] == 2, "so is a lock wait timeout");
        h.assertTrue(attempt.apply(syntax, 1).equals("thrown 1064") && syntax[0] == 1, "another error is not retried");
        h.assertTrue(attempt.apply(twice, 2).equals("thrown 1213") && twice[0] == 2, "and a second deadlock is thrown");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void a_rotating_shop_has_one_draw_for_the_network(GameTestHelper h) {
        var server = server(h);
        String id = "netrot_" + Long.toHexString(System.nanoTime());
        var shop = ShopTestKit.on(server, id, "Net Rotation", com.mrgregles.bsp_core.shop.Shop.Kind.ROTATING);
        shop.displaySlots = 2;
        shop.intervalMs = 3_600_000L;
        for (int i = 0; i < 6; i++) {
            var it = new com.mrgregles.bsp_core.shop.ShopItem();
            it.stack = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.PAPER, i + 1);
            it.buy = 5;
            shop.add(it);
        }
        com.mrgregles.bsp_core.shop.Shops.save(server, shop);
        var store = new MemoryCounts();
        long t0 = System.currentTimeMillis();
        long[] clock = {t0};
        var local = com.mrgregles.bsp_core.shop.Shops.ledger(server).draw(id);
        com.mrgregles.bsp_core.shop.Shops.useCountStore(store);
        com.mrgregles.bsp_core.shop.Shops.useClock(() -> clock[0]);
        try {
            // a draw this server made before the network kept draws: at the first start the database has none, so it takes this one
            local.shown.addAll(List.of(4, 5));
            local.drawnAt = t0 - 1000;
            local.nextAt = t0 + 3_600_000L;
            com.mrgregles.bsp_core.shop.Shops.offerDraw(server, shop);
            h.assertTrue(store.draws.get(id).shown.equals(List.of(4, 5)) && store.draws.get(id).drawnAt == t0 - 1000, "the network adopts the first draw it is offered: " + store.draws.get(id).shown);
            // another server's copy says something else: pulling the shop brings the network's in
            local.shown.clear();
            local.shown.addAll(List.of(0, 1));
            com.mrgregles.bsp_core.shop.Shops.pull(server, shop, () -> {});
            h.assertTrue(local.shown.equals(List.of(4, 5)) && com.mrgregles.bsp_core.shop.Shops.visible(server, shop, clock[0]).equals(List.of(4, 5)), "and every server shows the network's draw: " + local.shown);
            // another server reached the due time first and drew
            store.drawLocked(id, row -> {
                row.shown.clear();
                row.shown.addAll(List.of(2, 3));
                row.drawnAt = t0 + 3_600_000L + 5;
                row.nextAt = t0 + 7_200_000L + 5;
                return row;
            });
            clock[0] = t0 + 3_600_000L + 10;
            var shown = com.mrgregles.bsp_core.shop.Shops.visible(server, shop, clock[0]);
            h.assertTrue(shown.equals(List.of(2, 3)) && local.nextAt == t0 + 7_200_000L + 5, "this server, due too, takes that draw instead of making its own: " + shown);
            // nobody has drawn when the time comes: this server makes the network's draw
            clock[0] = t0 + 7_200_000L + 10;
            shown = com.mrgregles.bsp_core.shop.Shops.visible(server, shop, clock[0]);
            h.assertTrue(shown.size() == 2 && store.draws.get(id).shown.equals(shown) && store.draws.get(id).drawnAt == clock[0], "a new draw goes to the network: " + shown + " " + store.draws.get(id).shown);
        } finally {
            com.mrgregles.bsp_core.shop.Shops.useCountStore(null);
            com.mrgregles.bsp_core.shop.Shops.useClock(null);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void a_rotating_draw_follows_its_cards_and_starts_again_once_after_an_import(GameTestHelper h) {
        var server = server(h);
        String id = "follow_" + Long.toHexString(System.nanoTime());
        var shop = ShopTestKit.on(server, id, "Follow", com.mrgregles.bsp_core.shop.Shop.Kind.ROTATING);
        shop.displaySlots = 2;
        shop.intervalMs = 3_600_000L;
        shop.noRepeat = true;
        shop.broadcast = true;
        for (var k : List.of(net.minecraft.world.item.Items.PAPER, net.minecraft.world.item.Items.BOOK, net.minecraft.world.item.Items.FEATHER,
                net.minecraft.world.item.Items.STRING, net.minecraft.world.item.Items.BONE, net.minecraft.world.item.Items.STICK)) {
            var it = new com.mrgregles.bsp_core.shop.ShopItem();
            it.stack = new net.minecraft.world.item.ItemStack(k, 1);
            it.buy = 5;
            shop.add(it);
        }
        com.mrgregles.bsp_core.shop.Shops.save(server, shop);
        java.util.function.Function<List<Integer>, java.util.Set<net.minecraft.world.item.Item>> items = places -> {
            java.util.Set<net.minecraft.world.item.Item> out = new java.util.HashSet<>();
            places.forEach(i -> out.add(shop.item(i).stack.getItem()));
            return out;
        };
        java.util.function.BiFunction<com.mrgregles.bsp_core.network.ShopConfigActionPacket.Action, int[], String> workbench = (action, ij) -> com.mrgregles.bsp_core.network.ShopConfigActionPacket.apply(server, null,
                new com.mrgregles.bsp_core.network.ShopConfigActionPacket(action, action == com.mrgregles.bsp_core.network.ShopConfigActionPacket.Action.ADD_ITEM ? "minecraft:apple" : "", "", ij[0], ij[1]), id);
        long t0 = System.currentTimeMillis();
        long[] clock = {t0};
        List<net.minecraft.network.chat.Component> said = new ArrayList<>();
        var draw = com.mrgregles.bsp_core.shop.Shops.ledger(server).draw(id);
        com.mrgregles.bsp_core.shop.Shops.useClock(() -> clock[0]);
        com.mrgregles.bsp_core.shop.Shops.listenAnnouncements(said::add);
        try {
            var onShow = items.apply(com.mrgregles.bsp_core.shop.Shops.visible(server, shop, clock[0]));
            var cycle = items.apply(draw.used);
            h.assertTrue(onShow.size() == 2 && draw.drawnAt == t0, "two cards on show: " + onShow);
            h.assertTrue(workbench.apply(com.mrgregles.bsp_core.network.ShopConfigActionPacket.Action.MOVE_ITEM, new int[]{5, 0}).equals("saved")
                    && items.apply(com.mrgregles.bsp_core.shop.Shops.visible(server, shop, clock[0])).equals(onShow) && items.apply(draw.used).equals(cycle) && draw.drawnAt == t0,
                    "moving the last card to the front keeps the same cards on show and in the cycle, with no new draw");
            h.assertTrue(workbench.apply(com.mrgregles.bsp_core.network.ShopConfigActionPacket.Action.ADD_ITEM, new int[]{0, 1}).equals("saved")
                    && items.apply(com.mrgregles.bsp_core.shop.Shops.visible(server, shop, clock[0])).equals(onShow) && draw.drawnAt == t0, "so does putting a new card at the front");
            int removed = com.mrgregles.bsp_core.shop.Shops.visible(server, shop, clock[0]).get(0);
            var kept = new java.util.HashSet<>(onShow);
            kept.remove(shop.item(removed).stack.getItem());
            h.assertTrue(workbench.apply(com.mrgregles.bsp_core.network.ShopConfigActionPacket.Action.REMOVE_ITEM, new int[]{removed, 0}).equals("saved")
                    && items.apply(com.mrgregles.bsp_core.shop.Shops.visible(server, shop, clock[0])).equals(kept) && draw.drawnAt == t0,
                    "removing a card on show leaves the other one, one short until the next change: " + items.apply(draw.shown));
            // a replaced shop's new draw is announced here too, not only on the other servers
            clock[0] = t0 + 1000;
            int heard = said.size();
            com.mrgregles.bsp_core.shop.Shops.restart(server, shop);
            h.assertTrue(com.mrgregles.bsp_core.shop.Shops.visible(server, shop, clock[0]).size() == 2 && said.size() == heard + 1, "the import's new draw is announced: " + (said.size() - heard));
            // on a network, a server still holding the old record neither puts its old draw back nor draws for the old cards
            var store = new MemoryCounts();
            com.mrgregles.bsp_core.shop.Shops.useCountStore(store);
            try {
                var old = com.mrgregles.bsp_core.shop.Shop.load(shop.save());
                com.mrgregles.bsp_core.shop.Shops.save(server, shop); // stands for the imported record
                com.mrgregles.bsp_core.shop.Shops.restart(server, shop);
                draw = com.mrgregles.bsp_core.shop.Shops.ledger(server).draw(id);
                draw.shown.addAll(List.of(0, 1)); // that server's own draw from before
                draw.drawnAt = t0;
                com.mrgregles.bsp_core.shop.Shops.pull(server, old, () -> {});
                h.assertTrue(store.draws.get(id).shown.isEmpty() && store.draws.get(id).drawnAt == 0, "the old record's server leaves the emptied draw alone: " + store.draws.get(id).shown);
                clock[0] = t0 + 2000;
                var fresh = com.mrgregles.bsp_core.shop.Shops.visible(server, shop, clock[0]);
                h.assertTrue(fresh.size() == 2 && store.draws.get(id).drawnAt == clock[0] && store.draws.get(id).forShop == shop.edited,
                        "the server with the new record makes the new draw, for that record: " + fresh);
            } finally {
                com.mrgregles.bsp_core.shop.Shops.useCountStore(null);
            }
        } finally {
            com.mrgregles.bsp_core.shop.Shops.useClock(null);
            com.mrgregles.bsp_core.shop.Shops.listenAnnouncements(null);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void a_rotating_draw_reads_a_copy_of_the_shop_and_waits_when_nothing_can_be_drawn(GameTestHelper h) {
        var server = server(h);
        String id = "copy_" + Long.toHexString(System.nanoTime());
        var shop = ShopTestKit.on(server, id, "Copy", com.mrgregles.bsp_core.shop.Shop.Kind.ROTATING);
        shop.displaySlots = 2;
        shop.intervalMs = 3_600_000L;
        for (var k : List.of(net.minecraft.world.item.Items.PAPER, net.minecraft.world.item.Items.BOOK, net.minecraft.world.item.Items.FEATHER, net.minecraft.world.item.Items.STRING)) {
            var it = new com.mrgregles.bsp_core.shop.ShopItem();
            it.stack = new net.minecraft.world.item.ItemStack(k, 1);
            it.buy = 5;
            it.weight = 0; // nothing can be drawn
            shop.add(it);
        }
        com.mrgregles.bsp_core.shop.Shops.save(server, shop);
        long t0 = System.currentTimeMillis();
        long[] clock = {t0};
        var store = new MemoryCounts();
        List<List<com.mrgregles.bsp_core.shop.ShopItem>> pages = new ArrayList<>(shop.pages);
        com.mrgregles.bsp_core.shop.Shops.useClock(() -> clock[0]);
        try {
            // alone: one empty draw, kept until its time is up
            h.assertTrue(com.mrgregles.bsp_core.shop.Shops.visible(server, shop, clock[0]).isEmpty(), "nothing to show");
            clock[0] = t0 + 60_000L;
            com.mrgregles.bsp_core.shop.Shops.visible(server, shop, clock[0]);
            h.assertTrue(com.mrgregles.bsp_core.shop.Shops.ledger(server).draw(id).drawnAt == t0, "an empty draw is not made again at every look");
            // on a network: one database call, then none until something can be drawn
            com.mrgregles.bsp_core.shop.Shops.ledger(server).clearDraw(id);
            com.mrgregles.bsp_core.shop.Shops.useCountStore(store);
            com.mrgregles.bsp_core.shop.Shops.visible(server, shop, clock[0]);
            int calls = store.drawCalls;
            for (int i = 0; i < 3; i++) {
                com.mrgregles.bsp_core.shop.Shops.visible(server, shop, clock[0]);
            }
            h.assertTrue(calls == 1 && store.drawCalls == 1, "looking again asks the database nothing: " + store.drawCalls);
            h.assertTrue(com.mrgregles.bsp_core.network.ShopConfigActionPacket.apply(server, null, new com.mrgregles.bsp_core.network.ShopConfigActionPacket(com.mrgregles.bsp_core.network.ShopConfigActionPacket.Action.SET_ITEM, "weight", "1", 0, 0), id).equals("saved")
                    && com.mrgregles.bsp_core.shop.Shops.visible(server, shop, clock[0]).equals(List.of(0)), "a card that can be drawn is drawn at once");
            // the draw is made from a copy taken on the server thread: the Workbench rebuilding the cards meanwhile changes nothing
            shop.all().forEach(it -> it.weight = 1);
            com.mrgregles.bsp_core.shop.Shops.save(server, shop);
            clock[0] = t0 + 2 * 3_600_000L;
            store.duringDraw = () -> {
                shop.pages.clear();
                shop.pages.add(new ArrayList<>());
            };
            com.mrgregles.bsp_core.shop.Shops.visible(server, shop, clock[0]);
            h.assertTrue(store.draws.get(id).shown.size() == 2 && store.draws.get(id).drawnAt == clock[0], "two cards drawn from the copy: " + store.draws.get(id).shown);
        } finally {
            store.duringDraw = () -> {};
            shop.pages.clear();
            shop.pages.addAll(pages);
            com.mrgregles.bsp_core.shop.Shops.useCountStore(null);
            com.mrgregles.bsp_core.shop.Shops.useClock(null);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void a_rotating_shop_changes_at_its_fixed_time_without_repeats_by_weight_and_says_so(GameTestHelper h) {
        var server = server(h);
        String id = "weekly_" + Long.toHexString(System.nanoTime());
        var shop = ShopTestKit.on(server, id, "Challenge", com.mrgregles.bsp_core.shop.Shop.Kind.ROTATING);
        shop.displaySlots = 2;
        shop.rotateAt = com.mrgregles.bsp_core.shop.Refill.parse("monday 00:00");
        shop.noRepeat = true;
        shop.broadcast = true;
        var kinds = List.of(net.minecraft.world.item.Items.PAPER, net.minecraft.world.item.Items.BOOK, net.minecraft.world.item.Items.FEATHER, net.minecraft.world.item.Items.STRING, net.minecraft.world.item.Items.BONE);
        for (var k : kinds) {
            var it = new com.mrgregles.bsp_core.shop.ShopItem();
            it.stack = new net.minecraft.world.item.ItemStack(k, 1);
            it.sell = 50;
            shop.add(it);
        }
        shop.item(4).weight = 0; // never drawn
        com.mrgregles.bsp_core.shop.Shops.save(server, shop);
        var zone = com.mrgregles.bsp_core.shop.Shops.zone();
        long t0 = java.time.ZonedDateTime.of(2026, 10, 26, 12, 0, 0, 0, zone).toInstant().toEpochMilli(); // Monday noon
        // whole weeks on the shop's clock: a week is not always 7 x 24 h (the switch from summer time falls in it in some zones)
        long nextMonday = java.time.ZonedDateTime.of(2026, 11, 2, 0, 0, 0, 0, zone).toInstant().toEpochMilli(),
                mondayAfter = java.time.ZonedDateTime.of(2026, 11, 9, 0, 0, 0, 0, zone).toInstant().toEpochMilli(),
                monday3 = java.time.ZonedDateTime.of(2026, 11, 16, 0, 0, 0, 0, zone).toInstant().toEpochMilli(),
                monday4 = java.time.ZonedDateTime.of(2026, 11, 23, 0, 0, 0, 0, zone).toInstant().toEpochMilli();
        long[] clock = {t0};
        List<net.minecraft.network.chat.Component> said = new ArrayList<>();
        com.mrgregles.bsp_core.shop.Shops.useClock(() -> clock[0]);
        com.mrgregles.bsp_core.shop.Shops.listenAnnouncements(said::add);
        try {
            var first = com.mrgregles.bsp_core.shop.Shops.visible(server, shop, clock[0]);
            h.assertTrue(first.size() == 2 && said.isEmpty(), "the first draw is made and only noted: " + first);
            h.assertTrue(com.mrgregles.bsp_core.shop.Shops.nextChange(server, shop, clock[0]) == nextMonday, "the next change is next Monday 00:00");
            clock[0] = t0 + 86_400_000L;
            h.assertTrue(com.mrgregles.bsp_core.shop.Shops.visible(server, shop, clock[0]).equals(first), "Tuesday: the same cards");
            clock[0] = nextMonday + 60_000L;
            var second = com.mrgregles.bsp_core.shop.Shops.visible(server, shop, clock[0]);
            h.assertTrue(second.size() == 2 && second.stream().noneMatch(first::contains) && !second.contains(4), "next Monday: two cards not shown yet this cycle, never the weight-0 one: " + first + " " + second);
            h.assertTrue(said.size() == 1, "one announcement: " + said.size());
            String line = said.get(0).getString();
            h.assertTrue(line.startsWith("[Shops] Challenge now buys ") && line.contains(shop.item(second.get(0)).stack.getHoverName().getString()) && line.endsWith("Next change Monday 00:00."), "it names the shop, the cards and the next change: " + line);
            com.mrgregles.bsp_core.shop.Shops.visible(server, shop, clock[0]);
            h.assertTrue(said.size() == 1, "and it is said once");
            clock[0] = mondayAfter + 60_000L;
            var third = com.mrgregles.bsp_core.shop.Shops.visible(server, shop, clock[0]);
            java.util.Set<Integer> cycle = new java.util.HashSet<>(first);
            cycle.addAll(second);
            h.assertTrue(cycle.equals(java.util.Set.of(0, 1, 2, 3)) && third.size() == 2 && new java.util.HashSet<>(third).size() == 2 && !third.contains(4), "the first cycle showed all four; a new one begins: " + third);
            // switching an interval shop to a fixed time: the draw on show waits for the next fixed time
            var timed = ShopTestKit.on(server, "timed_" + Long.toHexString(System.nanoTime()), "Timed", com.mrgregles.bsp_core.shop.Shop.Kind.ROTATING);
            timed.intervalMs = 3_600_000L;
            for (var k : kinds) {
                var it = new com.mrgregles.bsp_core.shop.ShopItem();
                it.stack = new net.minecraft.world.item.ItemStack(k, 1);
                it.buy = 5;
                timed.add(it);
            }
            clock[0] = t0;
            var before = com.mrgregles.bsp_core.shop.Shops.visible(server, timed, clock[0]);
            h.assertTrue(com.mrgregles.bsp_core.network.ShopConfigActionPacket.apply(server, null, new com.mrgregles.bsp_core.network.ShopConfigActionPacket(com.mrgregles.bsp_core.network.ShopConfigActionPacket.Action.SET, "rotateat", "day 06:00", 0, 0), timed.id).equals("saved")
                    && timed.rotateAt.text().equals("day 06:00"), "the Workbench sets a fixed time");
            clock[0] = t0 + 2 * 3_600_000L;
            h.assertTrue(com.mrgregles.bsp_core.shop.Shops.visible(server, timed, clock[0]).equals(before), "two hours on (the old interval up): the same cards until 06:00");
            clock[0] = t0 + 18 * 3_600_000L + 60_000L;
            com.mrgregles.bsp_core.shop.Shops.visible(server, timed, clock[0]);
            h.assertTrue(com.mrgregles.bsp_core.shop.Shops.ledger(server).draw(timed.id).drawnAt == clock[0], "Tuesday 06:01: a new draw");
            h.assertTrue(com.mrgregles.bsp_core.network.ShopConfigActionPacket.apply(server, null, new com.mrgregles.bsp_core.network.ShopConfigActionPacket(com.mrgregles.bsp_core.network.ShopConfigActionPacket.Action.SET, "rotateat", "12h", 0, 0), timed.id).equals("bad_value")
                    && com.mrgregles.bsp_core.network.ShopConfigActionPacket.apply(server, null, new com.mrgregles.bsp_core.network.ShopConfigActionPacket(com.mrgregles.bsp_core.network.ShopConfigActionPacket.Action.SET, "rotateat", "none", 0, 0), timed.id).equals("saved")
                    && !timed.rotateAt.fixedTime(), "a countdown is not a change time; none goes back to the interval");
            h.assertTrue(com.mrgregles.bsp_core.network.ShopConfigActionPacket.apply(server, null, new com.mrgregles.bsp_core.network.ShopConfigActionPacket(com.mrgregles.bsp_core.network.ShopConfigActionPacket.Action.SET_ITEM, "weight", "250", 0, 0), timed.id).equals("saved")
                    && timed.item(0).weight == 100, "a weight is kept to 100");
            // weights: 100 against 1
            var heavy = new java.util.Random(7);
            int picked = 0;
            timed.item(1).weight = 1;
            for (int i = 0; i < 1000; i++) {
                if (com.mrgregles.bsp_core.shop.Shops.pick(timed, List.of(0, 1), 1, heavy).get(0) == 0) {
                    picked++;
                }
            }
            h.assertTrue(picked > 950, "a weight-100 card is picked about a hundred times as often: " + picked);
            // on a network: the cycle is kept with the network's draw, and every server tells its own players
            var store = new MemoryCounts();
            com.mrgregles.bsp_core.shop.Shops.useCountStore(store);
            try {
                clock[0] = monday3 + 30_000L;
                store.drawLocked(id, row -> {
                    row.shown.clear();
                    row.shown.addAll(List.of(0, 1));
                    row.used.clear();
                    row.used.addAll(List.of(0, 1));
                    row.drawnAt = clock[0];
                    row.nextAt = monday4;
                    return row;
                });
                clock[0] += 30_000L;
                int before2 = said.size();
                var net = com.mrgregles.bsp_core.shop.Shops.visible(server, shop, clock[0]);
                h.assertTrue(net.equals(List.of(0, 1)) && said.size() == before2 + 1, "another server drew first: this one takes its draw and tells its own players: " + net);
                clock[0] = monday4 + 60_000L;
                var next = com.mrgregles.bsp_core.shop.Shops.visible(server, shop, clock[0]);
                h.assertTrue(next.stream().noneMatch(List.of(0, 1)::contains) && store.draws.get(id).used.containsAll(next), "the network's cycle goes on from its own record: " + next + " " + store.draws.get(id).used);
                List<Integer> cycle0 = new ArrayList<>(store.draws.get(id).used), swapped = new ArrayList<>();
                cycle0.forEach(i -> swapped.add(i == 0 ? 1 : i == 1 ? 0 : i));
                h.assertTrue(com.mrgregles.bsp_core.network.ShopConfigActionPacket.apply(server, null, new com.mrgregles.bsp_core.network.ShopConfigActionPacket(com.mrgregles.bsp_core.network.ShopConfigActionPacket.Action.MOVE_ITEM, "", "", 0, 1), id).equals("saved")
                        && store.draws.get(id).used.equals(swapped), "moving cards takes the network's cycle with them: " + cycle0 + " -> " + store.draws.get(id).used);
            } finally {
                com.mrgregles.bsp_core.shop.Shops.useCountStore(null);
            }
        } finally {
            com.mrgregles.bsp_core.shop.Shops.useClock(null);
            com.mrgregles.bsp_core.shop.Shops.listenAnnouncements(null);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void a_card_matching_by_item_takes_used_items_but_keeps_what_an_item_is(GameTestHelper h) {
        var server = server(h);
        var player = h.makeMockPlayer();
        com.mrgregles.bsp_core.bank.Bank.ensure(server, player.getUUID(), "Uma", g -> {});
        var shop = ShopTestKit.on(server, "used_" + Long.toHexString(System.nanoTime()), "Used Goods", com.mrgregles.bsp_core.shop.Shop.Kind.SHOP);
        java.util.function.BiFunction<net.minecraft.world.item.ItemStack, Long, Integer> card = (stack, sell) -> {
            var it = new com.mrgregles.bsp_core.shop.ShopItem();
            it.stack = stack;
            it.sell = sell;
            it.matchItem = true;
            return shop.add(it);
        };
        var exact = new com.mrgregles.bsp_core.shop.ShopItem();
        exact.stack = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_PICKAXE);
        exact.sell = 10;
        int pe = shop.add(exact);
        int pi = card.apply(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_PICKAXE), 4L);
        int po = card.apply(net.minecraft.world.item.alchemy.PotionUtils.setPotion(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.POTION), net.minecraft.world.item.alchemy.Potions.STRENGTH), 20L);
        int bo = card.apply(net.minecraft.world.item.EnchantedBookItem.createForEnchantment(new net.minecraft.world.item.enchantment.EnchantmentInstance(net.minecraft.world.item.enchantment.Enchantments.MENDING, 1)), 30L);
        int sh = card.apply(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.SHULKER_BOX), 5L);
        int fu = card.apply(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.FURNACE), 3L);
        com.mrgregles.bsp_core.shop.Shops.save(server, shop);
        var clean = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_PICKAXE);
        var named = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_PICKAXE);
        named.setHoverName(net.minecraft.network.chat.Component.literal("Old Pick"));
        var damaged = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_PICKAXE);
        damaged.setDamageValue(40);
        h.assertTrue(com.mrgregles.bsp_core.shop.Shops.sells(shop, pe, clean) && !com.mrgregles.bsp_core.shop.Shops.sells(shop, pi, clean), "a clean pickaxe goes to its exact card, not the item card");
        h.assertTrue(com.mrgregles.bsp_core.shop.Shops.sells(shop, pi, named) && !com.mrgregles.bsp_core.shop.Shops.sells(shop, pe, named), "a renamed one goes to the item card only");
        h.assertTrue(!com.mrgregles.bsp_core.shop.Shops.sells(shop, pi, damaged) && "damaged".equals(shop.item(pi).refusal(damaged)), "a damaged one is refused");
        com.mrgregles.bsp_core.shop.Shops.Outcome[] o = new com.mrgregles.bsp_core.shop.Shops.Outcome[1];
        player.getInventory().add(damaged.copy());
        com.mrgregles.bsp_core.shop.Shops.sell(server, player, shop, pi, 1, false, x -> o[0] = x);
        h.assertTrue(!o[0].ok() && o[0].key().equals("damaged"), "selling only a damaged one says why: " + o[0]);
        player.getInventory().add(clean.copy());
        player.getInventory().add(named.copy());
        long start = com.mrgregles.bsp_core.bank.Bank.pieces(server, player.getUUID());
        com.mrgregles.bsp_core.shop.Shops.sellAll(server, player, shop, false, x -> o[0] = x);
        h.assertTrue(o[0].ok() && o[0].lots() == 2 && o[0].amount() == 14 && com.mrgregles.bsp_core.bank.Bank.pieces(server, player.getUUID()) == start + 14, "Sell all: the clean one for 10 at its exact card, the renamed one for 4: " + o[0]);
        h.assertTrue(player.getInventory().countItem(net.minecraft.world.item.Items.IRON_PICKAXE) == 1, "the damaged one is kept");
        var water = net.minecraft.world.item.alchemy.PotionUtils.setPotion(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.POTION), net.minecraft.world.item.alchemy.Potions.WATER);
        var strength = net.minecraft.world.item.alchemy.PotionUtils.setPotion(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.POTION), net.minecraft.world.item.alchemy.Potions.STRENGTH);
        strength.setHoverName(net.minecraft.network.chat.Component.literal("Gym Juice"));
        h.assertTrue(!com.mrgregles.bsp_core.shop.Shops.sells(shop, po, water) && com.mrgregles.bsp_core.shop.Shops.sells(shop, po, strength), "a water bottle is not a Potion of Strength; a renamed Strength is");
        var sharpness = net.minecraft.world.item.EnchantedBookItem.createForEnchantment(new net.minecraft.world.item.enchantment.EnchantmentInstance(net.minecraft.world.item.enchantment.Enchantments.SHARPNESS, 1));
        var mending = net.minecraft.world.item.EnchantedBookItem.createForEnchantment(new net.minecraft.world.item.enchantment.EnchantmentInstance(net.minecraft.world.item.enchantment.Enchantments.MENDING, 1));
        mending.getOrCreateTag().putInt("RepairCost", 3);
        h.assertTrue(!com.mrgregles.bsp_core.shop.Shops.sells(shop, bo, sharpness) && com.mrgregles.bsp_core.shop.Shops.sells(shop, bo, mending), "a Sharpness book is not a Mending book; a worked Mending book is");
        var full = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.SHULKER_BOX);
        var inside = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND).save(new net.minecraft.nbt.CompoundTag());
        inside.putByte("Slot", (byte) 0);
        var items = new net.minecraft.nbt.ListTag();
        items.add(inside);
        full.getOrCreateTagElement("BlockEntityTag").put("Items", items);
        var empty = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.SHULKER_BOX);
        empty.getOrCreateTagElement("BlockEntityTag").put("Items", new net.minecraft.nbt.ListTag());
        h.assertTrue("holds_items".equals(shop.item(sh).refusal(full)) && com.mrgregles.bsp_core.shop.Shops.sells(shop, sh, empty), "a shulker box holding a diamond is refused; an emptied one sells");
        player.getInventory().add(full.copy());
        com.mrgregles.bsp_core.shop.Shops.sell(server, player, shop, sh, 1, false, x -> o[0] = x);
        h.assertTrue(!o[0].ok() && o[0].key().equals("holds_items") && player.getInventory().countItem(net.minecraft.world.item.Items.SHULKER_BOX) == 1, "and selling it says to empty it first: " + o[0]);
        var used = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.FURNACE);
        used.getOrCreateTagElement("BlockEntityTag").putInt("BurnTime", 120);
        h.assertTrue(com.mrgregles.bsp_core.shop.Shops.sells(shop, fu, used), "a used machine (data, no items inside) sells to its item card");
        var menu = new com.mrgregles.bsp_core.shop.SellHereMenu(1, player.getInventory(), shop.id, null, false, null);
        menu.grid.setStackInSlot(0, named.copy());
        menu.grid.setStackInSlot(1, clean.copy());
        long[] q = menu.quote(server, shop, System.currentTimeMillis());
        h.assertTrue(q[0] == 2 && q[1] == 14, "the Sell Here box sends each to the right card: " + q[0] + ", " + q[1]);
        var copy = com.mrgregles.bsp_core.shop.ShopItem.load(shop.item(pi).save());
        h.assertTrue(copy.matchItem && !com.mrgregles.bsp_core.shop.ShopItem.load(shop.item(pe).save()).matchItem, "the match is saved with the card");
        h.assertTrue(com.mrgregles.bsp_core.network.ShopConfigActionPacket.apply(server, null, new com.mrgregles.bsp_core.network.ShopConfigActionPacket(com.mrgregles.bsp_core.network.ShopConfigActionPacket.Action.SET_ITEM, "match", "exact", pi, 0), shop.id).equals("saved")
                && !shop.item(pi).matchItem, "the Workbench's Match line sets it");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void a_section_card_carries_its_sections_name_to_the_screen(GameTestHelper h) {
        var server = server(h);
        String tag = Long.toHexString(System.nanoTime());
        var sub = ShopTestKit.on(server, "woods_" + tag, "Woods and Planks", com.mrgregles.bsp_core.shop.Shop.Kind.SHOP);
        h.assertTrue(com.mrgregles.bsp_core.shop.ShopOpener.sectionName(server, sub.id).equals("Woods and Planks"), "a section card is named after its section");
        h.assertTrue(com.mrgregles.bsp_core.shop.ShopOpener.sectionName(server, "").isEmpty(), "a card that opens nothing has no section name");
        h.assertTrue(com.mrgregles.bsp_core.shop.ShopOpener.sectionName(server, "gone_" + tag).isEmpty(), "nor one whose section is gone");
        var card = new com.mrgregles.bsp_core.shop.ShopMenu.Card(0, new ItemStack(net.minecraft.world.item.Items.OAK_PLANKS), -1, -1, -1, com.mrgregles.bsp_core.shop.ShopMenu.Limit.NONE, com.mrgregles.bsp_core.shop.ShopMenu.Limit.NONE, false, sub.id, "Woods and Planks", false, List.of(), null);
        var packet = new com.mrgregles.bsp_core.network.ShopDataPacket("Decor", "Decor", com.mrgregles.bsp_core.shop.Shop.Kind.SHOP, false, true, false, 0, 0, 0, 0, 1, 7, 3, 0, "", 0, List.of(card), "", new String[0], false);
        var buf = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        com.mrgregles.bsp_core.network.ShopDataPacket.encode(packet, buf);
        var got = com.mrgregles.bsp_core.network.ShopDataPacket.decode(buf).cards().get(0);
        h.assertTrue(got.section().equals(sub.id) && got.sectionName().equals("Woods and Planks"), "the section's name reaches the shop screen: " + got);
        com.mrgregles.bsp_core.shop.Shops.delete(server, sub.id);
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void a_card_note_is_three_short_lines_that_never_reach_the_item(GameTestHelper h) {
        var server = server(h);
        var player = h.makeMockPlayer();
        com.mrgregles.bsp_core.bank.Bank.ensure(server, player.getUUID(), "Noa", g -> {});
        com.mrgregles.bsp_core.bank.Bank.give(server, player.getUUID(), 1_000, com.mrgregles.bsp_core.bank.BankTransaction.Type.ADMIN, "test", "", r -> {});
        String id = "noted_" + Long.toHexString(System.nanoTime());
        var shop = ShopTestKit.on(server, id, "Noted", com.mrgregles.bsp_core.shop.Shop.Kind.SHOP);
        var it = new com.mrgregles.bsp_core.shop.ShopItem();
        it.stack = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.LANTERN);
        it.buy = 5;
        String long61 = "x".repeat(61);
        it.setNote("The Challenge buys up to 4 each per week.| |Used machines welcome; empty them first.|" + long61 + "|a fourth line");
        h.assertTrue(it.note.size() == 3 && it.note.get(1).equals("Used machines welcome; empty them first.") && it.note.get(2).length() == 60 && it.note.get(2).endsWith("…"),
                "three lines at most, blank ones dropped, a long one cut at 60 with an ellipsis: " + it.note);
        int i = shop.add(it);
        com.mrgregles.bsp_core.shop.Shops.save(server, shop);
        h.assertTrue(com.mrgregles.bsp_core.shop.ShopItem.load(it.save()).note.equals(it.note), "the note is saved with the card");
        var card = new com.mrgregles.bsp_core.shop.ShopMenu.Card(i, it.stack.copy(), 5, -1, -1, com.mrgregles.bsp_core.shop.ShopMenu.Limit.NONE, com.mrgregles.bsp_core.shop.ShopMenu.Limit.NONE, false, "", "", false, List.copyOf(it.note), null);
        var packet = new com.mrgregles.bsp_core.network.ShopDataPacket("Noted", "Noted", com.mrgregles.bsp_core.shop.Shop.Kind.SHOP, false, true, false, 0, 0, 0, 0, 1, 7, 3, 0, "", 0, List.of(card), "", new String[0], false);
        var buf = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        com.mrgregles.bsp_core.network.ShopDataPacket.encode(packet, buf);
        h.assertTrue(com.mrgregles.bsp_core.network.ShopDataPacket.decode(buf).cards().get(0).note().equals(it.note), "the note reaches the shop screen");
        com.mrgregles.bsp_core.shop.Shops.Outcome[] o = new com.mrgregles.bsp_core.shop.Shops.Outcome[1];
        com.mrgregles.bsp_core.shop.Shops.buy(server, player, shop, i, 1, false, x -> o[0] = x);
        var got = player.getInventory().items.stream().filter(s2 -> s2.is(net.minecraft.world.item.Items.LANTERN)).findFirst().orElse(net.minecraft.world.item.ItemStack.EMPTY);
        h.assertTrue(o[0].ok() && !got.isEmpty() && got.getTag() == null, "the lantern a player buys carries no note: " + got.getTag());
        var A = com.mrgregles.bsp_core.network.ShopConfigActionPacket.Action.SET_ITEM;
        h.assertTrue(com.mrgregles.bsp_core.network.ShopConfigActionPacket.apply(server, null, new com.mrgregles.bsp_core.network.ShopConfigActionPacket(A, "note", "Only at spawn|Ask an admin", i, 0), id).equals("saved")
                && shop.item(i).note.equals(List.of("Only at spawn", "Ask an admin")), "the Workbench's Note line takes lines with | between them");
        h.assertTrue(com.mrgregles.bsp_core.network.ShopConfigActionPacket.apply(server, null, new com.mrgregles.bsp_core.network.ShopConfigActionPacket(A, "note", "", i, 0), id).equals("saved")
                && shop.item(i).note.isEmpty(), "and an empty field clears it");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void edits_restart_counts_only_when_what_is_counted_changes_and_a_lot_fits_a_stack(GameTestHelper h) {
        var server = server(h);
        UUID who = UUID.randomUUID();
        String id = "edits_" + Long.toHexString(System.nanoTime());
        var shop = ShopTestKit.on(server, id, "Edits", com.mrgregles.bsp_core.shop.Shop.Kind.SHOP);
        var coal = new com.mrgregles.bsp_core.shop.ShopItem();
        coal.stack = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COAL);
        coal.buy = 5;
        coal.sell = 2;
        coal.sellGlobal = 5;
        shop.add(coal);
        var pearl = new com.mrgregles.bsp_core.shop.ShopItem();
        pearl.stack = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ENDER_PEARL);
        pearl.buy = 5;
        shop.add(pearl);
        com.mrgregles.bsp_core.shop.Shops.save(server, shop);
        java.util.function.BiFunction<String, String, String> edit = (field, value) -> com.mrgregles.bsp_core.network.ShopConfigActionPacket.apply(server, null,
                new com.mrgregles.bsp_core.network.ShopConfigActionPacket(com.mrgregles.bsp_core.network.ShopConfigActionPacket.Action.SET_ITEM, field, value, 0, 0), id);
        java.util.function.IntSupplier room = () -> com.mrgregles.bsp_core.shop.Shops.everyoneLeft(server, shop, 0, true, com.mrgregles.bsp_core.shop.Shops.now());
        java.util.function.IntConsumer sold = n -> com.mrgregles.bsp_core.shop.Shops.hold(server, shop, 0, who, true, n, com.mrgregles.bsp_core.shop.Shops.now(), got -> {});
        try {
            sold.accept(2);
            h.assertTrue(room.getAsInt() == 3, "two of five lots sold");
            h.assertTrue(edit.apply("note", "Sells fast").equals("saved") && edit.apply("buy", "7").equals("saved") && edit.apply("hidden", "false").equals("saved") && room.getAsInt() == 3,
                    "a note, a price or a switch leaves the counts: " + room.getAsInt());
            h.assertTrue(edit.apply("sellglobal", "6").equals("saved") && room.getAsInt() == 6, "a new limit starts them again");
            sold.accept(2);
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "bsp shop item " + id + " 0 match item");
            h.assertTrue(shop.item(0).matchItem && room.getAsInt() == 6, "so does a new match rule set by command, as in the Workbench");
            sold.accept(1);
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "bsp shop item " + id + " 0 match item");
            h.assertTrue(room.getAsInt() == 5, "the same rule again changes nothing");
            // a lot is never more than a stack of the item
            h.assertTrue(com.mrgregles.bsp_core.network.ShopConfigActionPacket.apply(server, null, new com.mrgregles.bsp_core.network.ShopConfigActionPacket(com.mrgregles.bsp_core.network.ShopConfigActionPacket.Action.SET_ITEM, "count", "64", 1, 0), id).equals("saved")
                    && shop.item(1).stack.getCount() == 16, "64 ender pearls are cut to a stack of 16: " + shop.item(1).stack.getCount());
            h.assertTrue(com.mrgregles.bsp_core.network.ShopConfigActionPacket.apply(server, null, new com.mrgregles.bsp_core.network.ShopConfigActionPacket(com.mrgregles.bsp_core.network.ShopConfigActionPacket.Action.ADD_ITEM, "minecraft:diamond_sword", "", 99, 64), id).equals("saved")
                    && shop.item(2).stack.getCount() == 1, "a sword card holds one sword");
        } finally {
            com.mrgregles.bsp_core.shop.Shops.delete(server, id);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void a_reimport_keeps_counts_and_draw_while_the_cards_stay_and_odd_files_are_reported(GameTestHelper h) {
        var server = server(h);
        UUID who = UUID.randomUUID();
        String tag = Long.toHexString(System.nanoTime()), id = "reimp_" + tag, file = "reimp_test_" + tag;
        java.util.function.BiFunction<String, String, String> shopJson = (cards, extra) -> "{\"format\": 1, \"shops\": [{\"id\": \"" + id + "\", \"name\": \"Challenge\", \"kind\": \"rotating\", \"displaySlots\": 1, "
                + "\"rotateAt\": {\"every\": \"monday\", \"at\": \"00:00\"}, \"pages\": [[" + cards + "]]}" + extra + "]}";
        java.util.function.BiFunction<String, Integer, String> card = (item, sell) -> "{\"item\": \"minecraft:" + item + "\", \"sell\": " + sell + ", \"sellGlobal\": 5}";
        java.util.function.Function<String, com.mrgregles.bsp_core.shop.ShopImport.Result> run = json -> {
            try {
                java.nio.file.Files.createDirectories(com.mrgregles.bsp_core.shop.ShopImport.folder());
                java.nio.file.Files.writeString(com.mrgregles.bsp_core.shop.ShopImport.file(file), json);
            } catch (java.io.IOException e) {
                throw new RuntimeException(e);
            }
            return com.mrgregles.bsp_core.shop.ShopImport.run(server, file, false);
        };
        var ledger = com.mrgregles.bsp_core.shop.Shops.ledger(server);
        try {
            var r = run.apply(shopJson.apply(String.join(", ", card.apply("paper", 3), card.apply("book", 3), card.apply("feather", 3)), ""));
            h.assertTrue(r.ok(), "the Challenge imports: " + r.errors());
            var shop = ledger.shop(id);
            int drawn = com.mrgregles.bsp_core.shop.Shops.visible(server, shop, com.mrgregles.bsp_core.shop.Shops.now()).get(0), other = (drawn + 1) % 3;
            long drawnAt = ledger.draw(id).drawnAt, since = shop.rotateSince;
            com.mrgregles.bsp_core.shop.Shops.hold(server, shop, drawn, who, true, 2, com.mrgregles.bsp_core.shop.Shops.now(), got -> {});
            com.mrgregles.bsp_core.shop.Shops.hold(server, shop, other, who, true, 1, com.mrgregles.bsp_core.shop.Shops.now(), got -> {});
            // the same cards with new prices, a note, and a new limit on one card that is not on show
            String[] items = {"paper", "book", "feather"};
            List<String> cards2 = new ArrayList<>();
            for (int i = 0; i < 3; i++) {
                cards2.add(i == other ? "{\"item\": \"minecraft:" + items[i] + "\", \"sell\": 4, \"sellGlobal\": 6}" : card.apply(items[i], 4).replace("}", ", \"lore\": [\"Weekly\"]}"));
            }
            r = run.apply(shopJson.apply(String.join(", ", cards2), ""));
            var again = ledger.shop(id);
            h.assertTrue(r.ok() && r.kept().contains(id) && again.item(drawn).sell == 4, "a price fix keeps the shop's cards: " + r.errors() + " " + r.kept());
            h.assertTrue(ledger.draw(id).drawnAt == drawnAt && com.mrgregles.bsp_core.shop.Shops.visible(server, again, com.mrgregles.bsp_core.shop.Shops.now()).equals(List.of(drawn)) && again.rotateSince == since,
                    "the week's draw stays, and the change time keeps its date");
            h.assertTrue(com.mrgregles.bsp_core.shop.Shops.everyoneLeft(server, again, drawn, true, com.mrgregles.bsp_core.shop.Shops.now()) == 3
                    && com.mrgregles.bsp_core.shop.Shops.everyoneLeft(server, again, other, true, com.mrgregles.bsp_core.shop.Shops.now()) == 6, "the sold lots stay sold; the card with a new limit starts again");
            String report = java.nio.file.Files.readString(com.mrgregles.bsp_core.shop.ShopImport.folder().resolve(file + "-report.txt"));
            h.assertTrue(report.contains("the same cards: counts and draw kept"), "the report says the counts and draw were kept");
            // a card changed: the shop starts again
            r = run.apply(shopJson.apply(String.join(", ", card.apply("paper", 3), card.apply("book", 3), card.apply("string", 3)), ""));
            h.assertTrue(r.ok() && r.kept().isEmpty() && com.mrgregles.bsp_core.shop.Shops.everyoneLeft(server, ledger.shop(id), drawn, true, com.mrgregles.bsp_core.shop.Shops.now()) == 5
                    && ledger.draw(id).drawnAt == 0, "with a card changed, its counts and draw start again");
            // odd files are reported, never thrown; text that would not fit is refused; case does not matter
            String odd = "{\"format\": \"one\", \"allowCoinPayouts\": {}, \"shops\": [{\"id\": {\"x\": 1}}, {\"id\": \"oddname_" + tag + "\", \"name\": \"" + "n".repeat(65) + "\"}, "
                    + "{\"id\": \"oddreq_" + tag + "\", \"style\": \"Passbook\", \"pages\": [[{\"item\": \"minecraft:stone\", \"buy\": 1, \"requires\": {\"permission\": \"bsp.a\", \"reason\": \"" + "r".repeat(65) + "\"}}, "
                    + "{\"item\": \"minecraft:chest\", \"section\": \"oddname_" + tag + "\", \"buy\": 5}, {\"item\": \"minecraft:dirt\", \"sell\": 1, \"match\": \"Item\", \"requires\": {\"permission\": \"bsp.a\", \"whenLocked\": \"Hide\"}}]]}]}";
            try {
                java.nio.file.Files.writeString(com.mrgregles.bsp_core.shop.ShopImport.file(file), odd);
            } catch (java.io.IOException e) {
                throw new RuntimeException(e);
            }
            var bad = com.mrgregles.bsp_core.shop.ShopImport.run(server, file, true);
            String errors = String.join(" / ", bad.errors());
            h.assertTrue(!bad.ok() && errors.contains("\"format\"") && errors.contains("allowCoinPayouts") && errors.contains("Shop 1") && errors.contains("65 characters") && errors.contains("\"reason\" up to 64"),
                    "a text format, an object flag, an object id, a long name and a long reason are each an error: " + errors);
            h.assertTrue(!errors.contains("style") && !errors.contains("match") && !errors.contains("whenLocked"), "Passbook, Item and Hide are read whatever their case");
            h.assertTrue(bad.warnings().stream().anyMatch(w -> w.contains("section card only opens its section") && w.contains("buy")), "a section card's price is a warning: " + bad.warnings());
            h.assertTrue(com.mrgregles.bsp_core.network.ShopConfigActionPacket.apply(server, null, new com.mrgregles.bsp_core.network.ShopConfigActionPacket(com.mrgregles.bsp_core.network.ShopConfigActionPacket.Action.SET, "name", "n".repeat(65), 0, 0), id).equals("too_long")
                    && com.mrgregles.bsp_core.shop.Requirement.parse("permission bsp.a reason " + "r".repeat(65)) == null, "the Workbench and the command refuse them too");
            h.assertTrue(com.mrgregles.bsp_core.shop.ShopReport.source(true, true).equals("network") && com.mrgregles.bsp_core.shop.ShopReport.source(false, true).equals("unreachable")
                    && com.mrgregles.bsp_core.shop.ShopReport.source(false, false).equals("local"), "the report never passes this server's rows off as the network's");
        } catch (java.io.IOException e) {
            throw new RuntimeException(e);
        } finally {
            try {
                java.nio.file.Files.deleteIfExists(com.mrgregles.bsp_core.shop.ShopImport.file(file));
                java.nio.file.Files.deleteIfExists(com.mrgregles.bsp_core.shop.ShopImport.folder().resolve(file + "-report.txt"));
            } catch (java.io.IOException ignored) {
                // left for the next run's cleanup
            }
            com.mrgregles.bsp_core.shop.Shops.delete(server, id);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void shop_import_checks_the_whole_file_then_creates_or_replaces_shops(GameTestHelper h) {
        var server = server(h);
        var ledger = com.mrgregles.bsp_core.shop.Shops.ledger(server);
        String tag = Long.toHexString(System.nanoTime()), main = "imp_" + tag, sub = "imps_" + tag, rot = "impr_" + tag, file = "gametest_" + tag;
        java.util.function.Function<String, String> builder = buy -> "{\"id\": \"" + main + "\", \"name\": \"Builder\", \"kind\": \"shop\", \"remote\": true, \"buyOnly\": true, "
                + "\"hours\": {\"mode\": \"real\", \"open\": \"09:00\", \"close\": \"21:00\"}, \"pages\": [[{\"section\": \"" + sub + "\", \"item\": \"minecraft:oak_planks\", \"note\": \"opens Woods\"}, "
                + "{\"item\": \"minecraft:white_concrete\", \"count\": 64, \"buy\": " + buy + ", \"stockPlayer\": 16, \"stockRefill\": {\"every\": \"day\", \"at\": \"00:00\"}, \"lore\": [\"Daily limit\"], \"note\": \"for people\"}]]}";
        String woods = "{\"id\": \"" + sub + "\", \"name\": \"Woods\", \"kind\": \"sub\", \"parent\": \"" + main + "\", \"pages\": [[{\"item\": \"minecraft:birch_planks\", \"count\": 64, \"buy\": 200}]]}";
        String challenge = "{\"id\": \"" + rot + "\", \"name\": \"Challenge\", \"kind\": \"rotating\", \"displaySlots\": 4, \"rotateAt\": {\"every\": \"monday\", \"at\": \"00:00\"}, \"noRepeat\": true, \"broadcast\": true, "
                + "\"pages\": [[{\"item\": \"minecraft:iron_block\", \"sell\": 2500, \"sellPlayer\": 4, \"sellRefill\": \"rotation\", \"match\": \"item\", \"weight\": 3, \"sparkle\": true}]]}";
        java.util.function.BiConsumer<String, String> put = (name, json) -> {
            try {
                java.nio.file.Files.createDirectories(com.mrgregles.bsp_core.shop.ShopImport.folder());
                java.nio.file.Files.writeString(com.mrgregles.bsp_core.shop.ShopImport.file(name), json);
            } catch (java.io.IOException e) {
                throw new RuntimeException(e);
            }
        };
        try {
            put.accept(file, "{\"format\": 1, \"shops\": [" + builder.apply("320") + ", " + woods + ", " + challenge + "]}");
            var r = com.mrgregles.bsp_core.shop.ShopImport.run(server, file, true);
            h.assertTrue(r.ok() && r.shops().size() == 3 && r.cards() == 4 && ledger.shop(main) == null && java.nio.file.Files.exists(com.mrgregles.bsp_core.shop.ShopImport.folder().resolve(file + "-report.txt")),
                    "test reads the whole file, writes the report and changes nothing: " + r.errors());
            h.assertTrue(r.warnings().stream().anyMatch(w -> w.contains("\"sparkle\"")) && r.warnings().stream().noneMatch(w -> w.contains("\"note\"")), "a key this version does not know is a warning; note is for people: " + r.warnings());
            r = com.mrgregles.bsp_core.shop.ShopImport.run(server, file, false);
            var b = ledger.shop(main);
            var w = ledger.shop(sub);
            var c = ledger.shop(rot);
            h.assertTrue(r.ok() && b != null && w != null && c != null && r.replaced().isEmpty(), "three shops created");
            h.assertTrue(b.remote && b.buyOnly && b.hours.mode() == com.mrgregles.bsp_core.shop.OpenHours.Mode.REAL && b.hours.openMin() == 540 && b.hours.closeMin() == 1260
                    && b.item(0).section.equals(sub) && b.item(1).stack.getCount() == 64 && b.item(1).buy == 320 && b.item(1).stockPlayer == 16
                    && b.item(1).stockPlayerRule().text().equals("day 00:00") && b.item(1).note.equals(List.of("Daily limit")), "the shop's and its cards' keys arrive");
            h.assertTrue(w.kind == com.mrgregles.bsp_core.shop.Shop.Kind.SUB && w.parent.equals(main), "the sub-section hangs under its parent");
            var ci = c.item(0);
            h.assertTrue(c.rotateAt.text().equals("monday 00:00") && c.noRepeat && c.broadcast && c.displaySlots == 4 && ci.sell == 2500 && ci.sellPlayer == 4
                    && ci.sellRefill == com.mrgregles.bsp_core.shop.Refill.ROTATION && ci.matchItem && ci.weight == 3, "the rotation keys arrive, in the object form");
            // replacing: the shop is replaced whole; with the same cards in the same places (only a price changed) its counts stay
            ledger.stock(main, 1).buyers.put(UUID.randomUUID(), new com.mrgregles.bsp_core.shop.ShopLedger.Count(3, 0));
            put.accept(file, "{\"format\": 1, \"shops\": [" + builder.apply("400") + "]}");
            r = com.mrgregles.bsp_core.shop.ShopImport.run(server, file, false);
            h.assertTrue(r.ok() && r.replaced().contains(main) && r.kept().contains(main) && ledger.shop(main).item(1).buy == 400 && ledger.stock(main, 1).buyers.size() == 1 && ledger.shop(sub) != null,
                    "a shop in the file replaces the one on the server, keeping its counts when its cards stay; shops not in the file stay");
            // one bad card refuses the whole file
            put.accept(file, "{\"format\": 1, \"shops\": [" + builder.apply("999").replace("]]}", ", {\"item\": \"minecraft:not_an_item\", \"buy\": 1}]]}") + "]}");
            r = com.mrgregles.bsp_core.shop.ShopImport.run(server, file, false);
            h.assertTrue(!r.ok() && ledger.shop(main).item(1).buy == 400 && r.errors().stream().anyMatch(e -> e.contains("page 1 card 3") && e.contains("minecraft:not_an_item")),
                    "an unknown item refuses the file, says where, and nothing changes: " + r.errors());
            // coins paid out, rotation off a rotating shop, a full page, a loop
            String coins = "{\"id\": \"" + main + "\", \"pages\": [[{\"item\": \"minecraft:gold_ingot\", \"sell\": 1, \"currency\": \"copper\"}, {\"item\": \"minecraft:stone\", \"buy\": 10, \"sell\": 10}, "
                    + "{\"item\": \"minecraft:dirt\", \"sell\": 1, \"sellRefill\": \"rotation\"}]]}";
            put.accept(file, "{\"format\": 1, \"shops\": [" + coins + "]}");
            r = com.mrgregles.bsp_core.shop.ShopImport.run(server, file, true);
            h.assertTrue(r.errors().stream().anyMatch(e -> e.contains("coins made outside the Coin Factory")) && r.errors().stream().anyMatch(e -> e.contains("does not rotate")),
                    "a coin sell price and a rotation refill off a rotating shop are errors: " + r.errors());
            h.assertTrue(r.warnings().stream().anyMatch(x -> x.contains("buy-and-sell-back loop")), "selling back at the buy price is a warning");
            put.accept(file, "{\"format\": 1, \"allowCoinPayouts\": true, \"shops\": [" + coins.replace(", {\"item\": \"minecraft:dirt\", \"sell\": 1, \"sellRefill\": \"rotation\"}", "") + "]}");
            r = com.mrgregles.bsp_core.shop.ShopImport.run(server, file, true);
            h.assertTrue(r.ok(), "allowCoinPayouts lets a coin sell price through: " + r.errors());
            StringBuilder page = new StringBuilder();
            for (int i = 0; i < 22; i++) {
                page.append(i == 0 ? "" : ", ").append("{\"item\": \"minecraft:stone\", \"buy\": 1}");
            }
            put.accept(file, "{\"format\": 1, \"shops\": [{\"id\": \"" + main + "\", \"pages\": [[" + page + "]]}]}");
            h.assertTrue(com.mrgregles.bsp_core.shop.ShopImport.run(server, file, true).errors().stream().anyMatch(e -> e.contains("a page holds 21")), "22 cards on a page is an error");
            h.assertTrue(com.mrgregles.bsp_core.shop.ShopImport.file("../server") == null && com.mrgregles.bsp_core.shop.ShopImport.file("a/b") == null && !com.mrgregles.bsp_core.shop.ShopImport.run(server, "../ops", true).ok(),
                    "a path out of the folder is refused");
            put.accept(file, "{\"format\": 2, \"shops\": []}");
            h.assertTrue(com.mrgregles.bsp_core.shop.ShopImport.run(server, file, true).errors().stream().anyMatch(e -> e.contains("\"format\" must be 1")), "only format 1 is read");
        } finally {
            for (String id : List.of(main, sub, rot)) {
                if (ledger.shop(id) != null) {
                    com.mrgregles.bsp_core.shop.Shops.delete(server, id);
                }
            }
            try {
                java.nio.file.Files.deleteIfExists(com.mrgregles.bsp_core.shop.ShopImport.file(file));
                java.nio.file.Files.deleteIfExists(com.mrgregles.bsp_core.shop.ShopImport.folder().resolve(file + "-report.txt"));
            } catch (java.io.IOException ignored) {
                // a leftover test file in the run folder
            }
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void shop_export_then_import_gives_the_same_shops_back(GameTestHelper h) {
        var server = server(h);
        var ledger = com.mrgregles.bsp_core.shop.Shops.ledger(server);
        String tag = Long.toHexString(System.nanoTime()), top = "exp_" + tag, sub = "exps_" + tag, rot = "expr_" + tag, file = "gametest_exp_" + tag;
        var a = ShopTestKit.on(server, top, "Builder's Yard", com.mrgregles.bsp_core.shop.Shop.Kind.SHOP);
        a.remote = true;
        a.style = "passbook";
        a.columns = 5;
        a.rows = 2;
        a.hours = new com.mrgregles.bsp_core.shop.OpenHours(com.mrgregles.bsp_core.shop.OpenHours.Mode.REAL, 540, 1260);
        a.offerPercent = 15;
        a.offerEndMs = java.time.LocalDateTime.of(2026, 12, 31, 23, 59).atZone(com.mrgregles.bsp_core.shop.Shops.zone()).toInstant().toEpochMilli();
        var section = new com.mrgregles.bsp_core.shop.ShopItem();
        section.stack = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.OAK_PLANKS);
        section.section = sub;
        a.add(section);
        var full = new com.mrgregles.bsp_core.shop.ShopItem();
        full.stack = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_INGOT, 4);
        full.stack.setHoverName(net.minecraft.network.chat.Component.literal("Yard Iron"));
        full.buy = 120;
        full.sell = 30;
        full.stockGlobal = 10;
        full.stockPlayer = 3;
        full.stockRefill = com.mrgregles.bsp_core.shop.Refill.after(90);
        full.stockPlayerRefill = com.mrgregles.bsp_core.shop.Refill.parse("day 06:00");
        full.sellGlobal = 20;
        full.sellPlayer = 4;
        full.sellRefill = com.mrgregles.bsp_core.shop.Refill.parse("monday 00:00");
        full.instant = true;
        full.hidden = true;
        full.matchItem = true;
        full.weight = 7;
        full.setNote("Yard prices|Ask at the gate");
        a.add(full);
        var coin = new com.mrgregles.bsp_core.shop.ShopItem();
        coin.stack = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GOLD_INGOT);
        coin.buy = 2;
        coin.sell = 1;
        coin.currency = 0;
        a.add(coin);
        var b = ShopTestKit.on(server, sub, "Woods", com.mrgregles.bsp_core.shop.Shop.Kind.SUB);
        b.parent = top;
        b.hours = new com.mrgregles.bsp_core.shop.OpenHours(com.mrgregles.bsp_core.shop.OpenHours.Mode.GAME, 0, 12000);
        var plank = new com.mrgregles.bsp_core.shop.ShopItem();
        plank.stack = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BIRCH_PLANKS, 64);
        plank.buy = 200;
        b.add(plank);
        var c = ShopTestKit.on(server, rot, "Weekend", com.mrgregles.bsp_core.shop.Shop.Kind.ROTATING);
        c.parent = top;
        c.displaySlots = 3;
        c.intervalMs = 48 * 3_600_000L;
        c.rotateAt = com.mrgregles.bsp_core.shop.Refill.parse("friday 18:00");
        c.noRepeat = true;
        c.broadcast = true;
        var bones = new com.mrgregles.bsp_core.shop.ShopItem();
        bones.stack = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BONE, 16);
        bones.sell = 8;
        bones.sellPlayer = 2;
        bones.sellRefill = com.mrgregles.bsp_core.shop.Refill.ROTATION;
        c.add(bones);
        for (var s0 : List.of(a, b, c)) {
            com.mrgregles.bsp_core.shop.Shops.save(server, s0);
        }
        java.util.function.Function<com.mrgregles.bsp_core.shop.Shop, net.minecraft.nbt.CompoundTag> record = s0 -> {
            var t0 = s0.save();
            t0.remove("RotateSince"); // set when a change time is set, so an import sets it afresh
            t0.remove("Edited"); // the save's stamp, not the shop's content
            return t0;
        };
        Map<String, net.minecraft.nbt.CompoundTag> before = new HashMap<>();
        List.of(a, b, c).forEach(s0 -> before.put(s0.id, record.apply(s0)));
        try {
            var r = com.mrgregles.bsp_core.shop.ShopExport.run(server, top, file, false);
            h.assertTrue(r.ok() && r.shops() == 3 && r.cards() == 5, "the shop is written with its two sub-shops: " + r);
            String json = java.nio.file.Files.readString(com.mrgregles.bsp_core.shop.ShopImport.file(file));
            h.assertTrue(json.contains("\"allowCoinPayouts\": true") && json.contains("\"every\": \"friday\"") && json.contains("\"after\": 90") && !json.contains("\"note\""),
                    "rules in the object form; the coin sell price lets the file allow coin payouts; no people's notes");
            h.assertTrue(com.mrgregles.bsp_core.shop.ShopExport.run(server, top, file, false).key().equals("exists") && com.mrgregles.bsp_core.shop.ShopExport.run(server, top, file, true).ok(),
                    "an existing file is kept unless overwrite is given");
            h.assertTrue(com.mrgregles.bsp_core.shop.ShopExport.run(server, "no_such_" + tag, file + "x", false).key().equals("no_shop")
                    && com.mrgregles.bsp_core.shop.ShopExport.run(server, top, "../escape", false).key().equals("bad_name"), "an unknown shop and a path out of the folder are refused");
            // change and remove, then import the file back
            a.item(1).buy = 999;
            a.name = "Changed";
            com.mrgregles.bsp_core.shop.Shops.save(server, a);
            com.mrgregles.bsp_core.shop.Shops.delete(server, sub);
            var back = com.mrgregles.bsp_core.shop.ShopImport.run(server, file, false);
            h.assertTrue(back.ok() && back.shops().size() == 3 && back.replaced().containsAll(List.of(top, rot)) && !back.replaced().contains(sub), "the file imports back: " + back.errors());
            for (String id : List.of(top, sub, rot)) {
                var now = ledger.shop(id);
                h.assertTrue(now != null && record.apply(now).equals(before.get(id)), "shop " + id + " is the same as before the export, key for key:\n" + (now == null ? "missing" : record.apply(now)) + "\n" + before.get(id));
            }
        } catch (java.io.IOException e) {
            throw new RuntimeException(e);
        } finally {
            for (String id : List.of(top, sub, rot)) {
                if (ledger.shop(id) != null) {
                    com.mrgregles.bsp_core.shop.Shops.delete(server, id);
                }
            }
            try {
                java.nio.file.Files.deleteIfExists(com.mrgregles.bsp_core.shop.ShopImport.file(file));
                java.nio.file.Files.deleteIfExists(com.mrgregles.bsp_core.shop.ShopImport.folder().resolve(file + "-report.txt"));
            } catch (java.io.IOException ignored) {
                // a leftover test file in the run folder
            }
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void cards_and_shops_can_need_a_permission_or_playtime_and_lock_or_hide(GameTestHelper h) {
        var server = server(h);
        var plain = com.mrgregles.bsp_core.gametest.MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        var gold = com.mrgregles.bsp_core.gametest.MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        for (var p : List.of(plain, gold)) {
            com.mrgregles.bsp_core.bank.Bank.ensure(server, p.getUUID(), "Req", g -> {});
            com.mrgregles.bsp_core.bank.Bank.give(server, p.getUUID(), 10_000, com.mrgregles.bsp_core.bank.BankTransaction.Type.ADMIN, "test", "", r -> {});
        }
        String tag = Long.toHexString(System.nanoTime());
        var shop = ShopTestKit.on(server, "req_" + tag, "Advanced", com.mrgregles.bsp_core.shop.Shop.Kind.SHOP);
        shop.remote = true;
        java.util.function.BiFunction<net.minecraft.world.item.Item, com.mrgregles.bsp_core.shop.Requirement, Integer> card = (item, req) -> {
            var it = new com.mrgregles.bsp_core.shop.ShopItem();
            it.stack = new net.minecraft.world.item.ItemStack(item);
            it.buy = 10;
            it.sell = 2;
            it.requires = req;
            return shop.add(it);
        };
        int open = card.apply(net.minecraft.world.item.Items.STONE, com.mrgregles.bsp_core.shop.Requirement.NONE);
        int rank = card.apply(net.minecraft.world.item.Items.DIAMOND, com.mrgregles.bsp_core.shop.Requirement.parse("permission bsp.shop.gold reason Gold rank and up"));
        int hours = card.apply(net.minecraft.world.item.Items.EMERALD, com.mrgregles.bsp_core.shop.Requirement.parse("playtime 10 hide"));
        com.mrgregles.bsp_core.shop.Shops.save(server, shop);
        com.mrgregles.bsp_core.shop.Shops.Outcome[] o = new com.mrgregles.bsp_core.shop.Shops.Outcome[1];
        com.mrgregles.bsp_core.shop.Requirement.usePermissions((id, node) -> id.equals(gold.getUUID()) && node.equals("bsp.shop.gold"));
        try {
            var lock = com.mrgregles.bsp_core.shop.Shops.lock(shop, rank, plain);
            h.assertTrue(lock != null && lock.permission() && lock.reason().equals("Gold rank and up") && !lock.hide(), "the Gold card is locked for a plain player, shown with its reason: " + lock);
            com.mrgregles.bsp_core.shop.Shops.buy(server, plain, shop, rank, 1, false, x -> o[0] = x);
            h.assertTrue(!o[0].ok() && o[0].key().equals("locked"), "and cannot be bought by them: " + o[0]);
            com.mrgregles.bsp_core.shop.Shops.buy(server, gold, shop, rank, 1, false, x -> o[0] = x);
            h.assertTrue(o[0].ok(), "a player with the node buys it: " + o[0]);
            plain.getInventory().add(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND, 3));
            com.mrgregles.bsp_core.shop.Shops.sell(server, plain, shop, rank, 1, false, x -> o[0] = x);
            h.assertTrue(!o[0].ok() && o[0].key().equals("locked"), "nor sold to by them: " + o[0]);
            com.mrgregles.bsp_core.shop.Shops.sellAll(server, plain, shop, false, x -> o[0] = x);
            h.assertTrue(plain.getInventory().countItem(net.minecraft.world.item.Items.DIAMOND) == 3, "Sell all leaves a locked card's items alone");
            var box = new com.mrgregles.bsp_core.shop.SellHereMenu(1, plain.getInventory(), shop.id, null, false, null);
            box.grid.setStackInSlot(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND, 2));
            h.assertTrue(box.quote(server, shop, System.currentTimeMillis())[0] == 0, "and so does the Sell Here box");
            var play = com.mrgregles.bsp_core.shop.Shops.lock(shop, hours, plain);
            h.assertTrue(play != null && play.hide() && play.hours() == 10 && play.playedMinutes() == 0, "with no playtime the 10-hour card is hidden: " + play);
            plain.getStats().setValue(plain, net.minecraft.stats.Stats.CUSTOM.get(net.minecraft.stats.Stats.PLAY_TIME), 10 * 72_000);
            h.assertTrue(net.minecraftforge.fml.ModList.get().isLoaded("bsp_rankup") || com.mrgregles.bsp_core.shop.Requirement.playMinutes(plain) == 600 && com.mrgregles.bsp_core.shop.Shops.lock(shop, hours, plain) == null,
                    "ten hours on this server's Time Played opens it (no BSP-RankUp here)");
            h.assertTrue(com.mrgregles.bsp_core.shop.Shops.lock(shop, open, plain) == null, "a card with no requirement is open to all");
            // a whole shop: hidden from those without the node, or shown with every card locked
            shop.requires = com.mrgregles.bsp_core.shop.Requirement.parse("permission bsp.shop.gold hide");
            h.assertTrue(com.mrgregles.bsp_core.shop.ShopListMenu.remote(server, h.getLevel(), plain).stream().noneMatch(e -> e.id().equals(shop.id))
                    && com.mrgregles.bsp_core.shop.ShopListMenu.remote(server, h.getLevel(), gold).stream().anyMatch(e -> e.id().equals(shop.id)), "a hidden shop is left off the Shopping Network list of those it is hidden from");
            com.mrgregles.bsp_core.shop.ShopOpener.open(plain, shop, null);
            h.assertTrue(plain.containerMenu == plain.inventoryMenu, "and does not open for them");
            shop.requires = com.mrgregles.bsp_core.shop.Requirement.parse("permission bsp.shop.gold show");
            h.assertTrue(com.mrgregles.bsp_core.shop.Shops.lock(shop, open, plain) != null && com.mrgregles.bsp_core.shop.Shops.lock(shop, open, gold) == null, "a shown shop locks every card for them");
            com.mrgregles.bsp_core.shop.Requirement.usePermissions(null);
            h.assertTrue(com.mrgregles.bsp_core.shop.Shops.lock(shop, open, plain) != null, "without LuckPerms only operators pass a permission");
            // the command form, the record and the file
            var spec = com.mrgregles.bsp_core.shop.Requirement.parse("playtime 10 permission bsp.shop.gold hide reason Gold and ten hours");
            h.assertTrue(spec != null && spec.text().equals("permission bsp.shop.gold playtime 10 hide reason Gold and ten hours") && com.mrgregles.bsp_core.shop.Requirement.parse("permission") == null
                    && com.mrgregles.bsp_core.shop.Requirement.parse("none") == com.mrgregles.bsp_core.shop.Requirement.NONE, "the command form reads and writes back");
            h.assertTrue(com.mrgregles.bsp_core.shop.Shop.load(shop.save()).requires.equals(shop.requires) && com.mrgregles.bsp_core.shop.ShopItem.load(shop.item(rank).save()).requires.equals(shop.item(rank).requires),
                    "requirements are saved with the shop and the card");
            String json = com.mrgregles.bsp_core.shop.ShopExport.write(List.of(shop)).toString();
            h.assertTrue(json.contains("\"requires\":{\"permission\":\"bsp.shop.gold\",\"whenLocked\":\"show\"}") && json.contains("\"reason\":\"Gold rank and up\""), "the export writes them: " + json);
        } finally {
            com.mrgregles.bsp_core.shop.Requirement.usePermissions(null);
            com.mrgregles.bsp_core.shop.Shops.delete(server, shop.id);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void a_shops_requirement_covers_its_sub_sections_and_stays_off_stalls(GameTestHelper h) {
        var server = server(h);
        var plain = MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        var gold = MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        for (var p : List.of(plain, gold)) {
            com.mrgregles.bsp_core.bank.Bank.ensure(server, p.getUUID(), "Tree", g -> {});
            com.mrgregles.bsp_core.bank.Bank.give(server, p.getUUID(), 10_000, com.mrgregles.bsp_core.bank.BankTransaction.Type.ADMIN, "test", "", r -> {});
        }
        String tag = Long.toHexString(System.nanoTime());
        var top = ShopTestKit.on(server, "tree_" + tag, "Hall", com.mrgregles.bsp_core.shop.Shop.Kind.SHOP);
        var mid = ShopTestKit.on(server, "treemid_" + tag, "Gold Wing", com.mrgregles.bsp_core.shop.Shop.Kind.SUB);
        var deep = ShopTestKit.on(server, "treedeep_" + tag, "Vault", com.mrgregles.bsp_core.shop.Shop.Kind.SUB);
        var stall = ShopTestKit.on(server, "treestall_" + tag, "Stall", com.mrgregles.bsp_core.shop.Shop.Kind.SHOP);
        mid.parent = top.id;
        deep.parent = mid.id;
        java.util.function.BiFunction<com.mrgregles.bsp_core.shop.Shop, net.minecraft.world.item.Item, Integer> card = (s, item) -> {
            var it = new com.mrgregles.bsp_core.shop.ShopItem();
            it.stack = new net.minecraft.world.item.ItemStack(item);
            it.buy = 10;
            return s.add(it);
        };
        java.util.function.BiFunction<com.mrgregles.bsp_core.shop.Shop, com.mrgregles.bsp_core.shop.Shop, Integer> section = (s, to) -> {
            var it = new com.mrgregles.bsp_core.shop.ShopItem();
            it.stack = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.CHEST);
            it.section = to.id;
            return s.add(it);
        };
        card.apply(top, net.minecraft.world.item.Items.STONE);
        int toMid = section.apply(top, mid);
        section.apply(mid, deep);
        int ore = card.apply(deep, net.minecraft.world.item.Items.DIAMOND);
        mid.requires = com.mrgregles.bsp_core.shop.Requirement.parse("permission bsp.shop.gold hide");
        for (var s : List.of(top, mid, deep)) {
            com.mrgregles.bsp_core.shop.Shops.save(server, s);
        }
        com.mrgregles.bsp_core.shop.Shops.Outcome[] o = new com.mrgregles.bsp_core.shop.Shops.Outcome[1];
        com.mrgregles.bsp_core.shop.Requirement.usePermissions((id, node) -> id.equals(gold.getUUID()) && node.equals("bsp.shop.gold"));
        try {
            var lock = com.mrgregles.bsp_core.shop.Shops.lock(deep, ore, plain);
            h.assertTrue(lock != null && lock.hide() && com.mrgregles.bsp_core.shop.Shops.lock(deep, ore, gold) == null, "a card two levels under a hidden section is hidden too: " + lock);
            com.mrgregles.bsp_core.shop.Shops.buy(server, plain, deep, ore, 1, false, x -> o[0] = x);
            h.assertTrue(!o[0].ok() && o[0].key().equals("locked"), "and cannot be bought there: " + o[0]);
            var toMidLock = com.mrgregles.bsp_core.shop.Shops.lock(top, toMid, plain);
            h.assertTrue(toMidLock != null && toMidLock.hide(), "the hall's card that opens the hidden section is hidden as well");
            h.assertTrue(com.mrgregles.bsp_core.shop.ShopSearch.tree(server, top, plain).stream().noneMatch(e -> e.shop().equals(mid.id) || e.shop().equals(deep.id))
                    && com.mrgregles.bsp_core.shop.ShopSearch.tree(server, top, gold).stream().anyMatch(e -> e.shop().equals(deep.id)), "search finds nothing under a hidden section, except for those who pass");
            com.mrgregles.bsp_core.shop.ShopOpener.open(plain, deep, null);
            h.assertTrue(plain.containerMenu == plain.inventoryMenu, "the section under it does not open for them");
            com.mrgregles.bsp_core.shop.ShopOpener.open(plain, deep, null, false, null, true);
            h.assertTrue(plain.containerMenu instanceof com.mrgregles.bsp_core.shop.ShopMenu m && m.test && m.shopId.equals(deep.id), "but the Workbench's TEST shows it to an admin without the node");
            plain.containerMenu = plain.inventoryMenu;
            // shown rather than hidden: the hall's card to it is locked, and pressing it opens nothing
            mid.requires = com.mrgregles.bsp_core.shop.Requirement.parse("permission bsp.shop.gold show");
            toMidLock = com.mrgregles.bsp_core.shop.Shops.lock(top, toMid, plain);
            h.assertTrue(toMidLock != null && !toMidLock.hide(), "the section card shows locked");
            com.mrgregles.bsp_core.shop.ShopOpener.open(plain, top, null);
            com.mrgregles.bsp_core.shop.ShopOpener.open(gold, top, null);
            if (plain.containerMenu instanceof com.mrgregles.bsp_core.shop.ShopMenu pm && gold.containerMenu instanceof com.mrgregles.bsp_core.shop.ShopMenu gm) {
                com.mrgregles.bsp_core.network.ShopActionPacket.run(plain, pm, new com.mrgregles.bsp_core.network.ShopActionPacket(com.mrgregles.bsp_core.network.ShopActionPacket.Action.SECTION, toMid, 0, 0));
                com.mrgregles.bsp_core.network.ShopActionPacket.run(gold, gm, new com.mrgregles.bsp_core.network.ShopActionPacket(com.mrgregles.bsp_core.network.ShopActionPacket.Action.SECTION, toMid, 0, 0));
                h.assertTrue(plain.containerMenu == pm && gold.containerMenu instanceof com.mrgregles.bsp_core.shop.ShopMenu gm2 && gm2.shopId.equals(mid.id),
                        "pressing it leaves a plain player in the hall and takes a Gold player into the wing");
            } else {
                h.fail("the hall opens for both");
            }
            plain.containerMenu = plain.inventoryMenu;
            gold.containerMenu = gold.inventoryMenu;
            // stalls and displays: a card a requirement hides is no one's stock and never on the counter
            int rank = card.apply(stall, net.minecraft.world.item.Items.EMERALD);
            stall.item(rank).requires = com.mrgregles.bsp_core.shop.Requirement.parse("permission bsp.shop.gold hide");
            com.mrgregles.bsp_core.shop.Shops.save(server, stall);
            h.assertTrue(!com.mrgregles.bsp_core.shop.Shops.anyStock(server, stall) && com.mrgregles.bsp_core.shop.Shops.firstItem(server, stall).isEmpty(), "a stall with only a hidden card shows nothing");
            card.apply(stall, net.minecraft.world.item.Items.COAL);
            com.mrgregles.bsp_core.shop.Shops.save(server, stall);
            h.assertTrue(com.mrgregles.bsp_core.shop.Shops.anyStock(server, stall) && com.mrgregles.bsp_core.shop.Shops.firstItem(server, stall).is(net.minecraft.world.item.Items.COAL), "its open card is the counter's");
        } finally {
            com.mrgregles.bsp_core.shop.Requirement.usePermissions(null);
            for (var s : List.of(top, mid, deep, stall)) {
                com.mrgregles.bsp_core.shop.Shops.delete(server, s.id);
            }
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void shop_parents_never_loop_and_rotation_rules_keep_a_shop_rotating(GameTestHelper h) {
        var server = server(h);
        var player = h.makeMockPlayer();
        String tag = Long.toHexString(System.nanoTime());
        var a = ShopTestKit.on(server, "loopa_" + tag, "A", com.mrgregles.bsp_core.shop.Shop.Kind.SHOP);
        var b = ShopTestKit.on(server, "loopb_" + tag, "B", com.mrgregles.bsp_core.shop.Shop.Kind.SUB);
        var rot = ShopTestKit.on(server, "looprot_" + tag, "Rot", com.mrgregles.bsp_core.shop.Shop.Kind.ROTATING);
        java.util.function.Function<String[], String> set = f -> com.mrgregles.bsp_core.network.ShopConfigActionPacket.apply(server, null,
                new com.mrgregles.bsp_core.network.ShopConfigActionPacket(com.mrgregles.bsp_core.network.ShopConfigActionPacket.Action.SET, f[1], f[2], 0, 0), f[0]);
        String file = "loop_test_" + tag;
        try {
            h.assertTrue(set.apply(new String[]{b.id, "parent", a.id}).equals("saved") && b.parent.equals(a.id), "B goes under A");
            h.assertTrue(set.apply(new String[]{a.id, "parent", b.id}).equals("parent_loop") && a.parent.isEmpty(), "A cannot then go under B");
            h.assertTrue(set.apply(new String[]{a.id, "parent", a.id}).equals("parent_loop"), "nor under itself");
            // a loop that got in some other way: every walk up the tree still ends
            a.parent = b.id;
            h.assertTrue(com.mrgregles.bsp_core.shop.Shops.parents(server, a).size() == 1 && com.mrgregles.bsp_core.shop.Shops.shopLock(server, a, player) == null
                    && com.mrgregles.bsp_core.shop.ShopSearch.tree(server, a, player).isEmpty(), "walking up a loop stops");
            a.parent = "";
            // the import refuses a file whose shops loop
            String json = "{\"format\": 1, \"shops\": [{\"id\": \"loopx_" + tag + "\", \"kind\": \"sub\", \"parent\": \"loopy_" + tag + "\"}, {\"id\": \"loopy_" + tag + "\", \"kind\": \"sub\", \"parent\": \"loopx_" + tag + "\"}]}";
            try {
                java.nio.file.Files.createDirectories(com.mrgregles.bsp_core.shop.ShopImport.folder());
                java.nio.file.Files.writeString(com.mrgregles.bsp_core.shop.ShopImport.file(file), json);
            } catch (java.io.IOException e) {
                throw new RuntimeException(e);
            }
            var r = com.mrgregles.bsp_core.shop.ShopImport.run(server, file, true);
            h.assertTrue(!r.ok() && r.errors().stream().filter(e -> e.contains("loop")).count() == 2, "both shops of the loop are refused: " + r.errors());
            // a rotating shop keeps its kind while a card refills each rotation
            var paper = new com.mrgregles.bsp_core.shop.ShopItem();
            paper.stack = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.PAPER);
            paper.sell = 2;
            paper.sellPlayer = 3;
            paper.sellRefill = com.mrgregles.bsp_core.shop.Refill.ROTATION;
            rot.add(paper);
            com.mrgregles.bsp_core.shop.Shops.save(server, rot);
            h.assertTrue(set.apply(new String[]{rot.id, "kind", "shop"}).equals("rotation_cards") && rot.kind == com.mrgregles.bsp_core.shop.Shop.Kind.ROTATING, "it stays rotating while a card refills each rotation");
            paper.sellRefill = com.mrgregles.bsp_core.shop.Refill.NEVER;
            h.assertTrue(set.apply(new String[]{rot.id, "kind", "shop"}).equals("saved") && rot.kind == com.mrgregles.bsp_core.shop.Shop.Kind.SHOP, "and changes once the rule is gone");
        } finally {
            try {
                java.nio.file.Files.deleteIfExists(com.mrgregles.bsp_core.shop.ShopImport.file(file));
                java.nio.file.Files.deleteIfExists(com.mrgregles.bsp_core.shop.ShopImport.folder().resolve(file + "-report.txt"));
            } catch (java.io.IOException ignored) {
                // left for the next run's cleanup
            }
            for (var s : List.of(a, b, rot)) {
                com.mrgregles.bsp_core.shop.Shops.delete(server, s.id);
            }
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void a_page_asks_a_shops_requirement_once_and_a_search_click_is_checked_without_the_tree(GameTestHelper h) {
        var server = server(h);
        var player = com.mrgregles.bsp_core.gametest.MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        String tag = Long.toHexString(System.nanoTime());
        var big = ShopTestKit.on(server, "pagecost_" + tag, "Big", com.mrgregles.bsp_core.shop.Shop.Kind.SHOP);
        var sub = ShopTestKit.on(server, "pagecostsub_" + tag, "Sub", com.mrgregles.bsp_core.shop.Shop.Kind.SUB);
        var other = ShopTestKit.on(server, "pagecostout_" + tag, "Elsewhere", com.mrgregles.bsp_core.shop.Shop.Kind.SHOP);
        var weekly = ShopTestKit.on(server, "pagecostrot_" + tag, "Weekly", com.mrgregles.bsp_core.shop.Shop.Kind.ROTATING);
        sub.parent = big.id;
        weekly.parent = big.id;
        weekly.displaySlots = 1;
        java.util.function.BiFunction<com.mrgregles.bsp_core.shop.Shop, net.minecraft.world.item.Item, Integer> card = (s, item) -> {
            var it = new com.mrgregles.bsp_core.shop.ShopItem();
            it.stack = new net.minecraft.world.item.ItemStack(item);
            it.buy = 10;
            return s.add(it);
        };
        for (int i = 0; i < 10; i++) {
            card.apply(big, net.minecraft.world.item.Items.STONE);
        }
        int subCard = card.apply(sub, net.minecraft.world.item.Items.OAK_LOG);
        int hiddenCard = card.apply(sub, net.minecraft.world.item.Items.DIAMOND_BLOCK);
        sub.item(hiddenCard).requires = com.mrgregles.bsp_core.shop.Requirement.parse("playtime 100 hide");
        int outCard = card.apply(other, net.minecraft.world.item.Items.COAL);
        for (var k : List.of(net.minecraft.world.item.Items.PAPER, net.minecraft.world.item.Items.BOOK)) {
            card.apply(weekly, k);
        }
        for (var s : List.of(big, sub, other, weekly)) {
            com.mrgregles.bsp_core.shop.Shops.save(server, s);
        }
        int[] asked = {0};
        com.mrgregles.bsp_core.shop.Requirement.usePermissions((id, node) -> {
            asked[0]++;
            return false;
        });
        try {
            // a card by its place across pages, with no copy of the list
            for (int i = 0; i < 30; i++) {
                card.apply(big, net.minecraft.world.item.Items.COBBLESTONE);
            }
            var all = big.all();
            boolean same = true;
            for (int i = 0; i < all.size(); i++) {
                same &= big.item(i) == all.get(i);
            }
            h.assertTrue(same && big.pages.size() == 2 && big.item(-1) == null && big.item(all.size()) == null, "every place gives the card the list holds there, across both pages");
            // the search box follows the shop's cards (worked out once, again when a shop changes)
            h.assertTrue(!com.mrgregles.bsp_core.shop.ShopSearch.searchable(server, other), "one card: no search box");
            for (int i = 0; i < 25; i++) {
                card.apply(other, net.minecraft.world.item.Items.DIRT);
            }
            com.mrgregles.bsp_core.shop.Shops.save(server, other);
            h.assertTrue(com.mrgregles.bsp_core.shop.ShopSearch.searchable(server, other), "26 cards after a save: the box shows");
            // a locked shop's page asks its requirement once, not once a card
            big.requires = com.mrgregles.bsp_core.shop.Requirement.parse("permission bsp.test.page show");
            com.mrgregles.bsp_core.shop.Shops.save(server, big);
            com.mrgregles.bsp_core.shop.ShopOpener.open(player, big, null);
            h.assertTrue(player.containerMenu instanceof com.mrgregles.bsp_core.shop.ShopMenu && asked[0] <= 2, "opening the 40-card page asked the permission " + asked[0] + " times");
            player.containerMenu = player.inventoryMenu;
            big.requires = com.mrgregles.bsp_core.shop.Requirement.NONE;
            // a click on a search result is checked against the shop and the card alone
            h.assertTrue(com.mrgregles.bsp_core.shop.ShopSearch.findable(server, big, sub, subCard, player), "a card of a sub-section can be found");
            h.assertTrue(!com.mrgregles.bsp_core.shop.ShopSearch.findable(server, big, sub, hiddenCard, player), "not one its requirement hides");
            h.assertTrue(!com.mrgregles.bsp_core.shop.ShopSearch.findable(server, big, other, outCard, player), "nor one of a shop outside the searched tree");
            int drawn = com.mrgregles.bsp_core.shop.Shops.visible(server, weekly, com.mrgregles.bsp_core.shop.Shops.now()).get(0);
            h.assertTrue(com.mrgregles.bsp_core.shop.ShopSearch.findable(server, big, weekly, drawn, player) && !com.mrgregles.bsp_core.shop.ShopSearch.findable(server, big, weekly, 1 - drawn, player),
                    "a rotating section's card only while on show");
            h.assertTrue(com.mrgregles.bsp_core.shop.ShopSearch.tree(server, big, player).stream().allMatch(e -> com.mrgregles.bsp_core.shop.ShopSearch.findable(server, big, com.mrgregles.bsp_core.shop.Shops.ledger(server).shop(e.shop()), e.index(), player)),
                    "and every card the tree holds passes the check");
        } finally {
            com.mrgregles.bsp_core.shop.Requirement.usePermissions(null);
            for (var s : List.of(big, sub, other, weekly)) {
                com.mrgregles.bsp_core.shop.Shops.delete(server, s.id);
            }
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void shop_search_sends_the_shops_tree_and_finds_a_cards_page(GameTestHelper h) {
        var server = server(h);
        var player = com.mrgregles.bsp_core.gametest.MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        String tag = Long.toHexString(System.nanoTime());
        var top = ShopTestKit.on(server, "srch_" + tag, "Decor", com.mrgregles.bsp_core.shop.Shop.Kind.SHOP);
        var woods = ShopTestKit.on(server, "srchw_" + tag, "Woods", com.mrgregles.bsp_core.shop.Shop.Kind.SUB);
        var weekly = ShopTestKit.on(server, "srchr_" + tag, "Weekly", com.mrgregles.bsp_core.shop.Shop.Kind.ROTATING);
        woods.parent = top.id;
        weekly.parent = top.id;
        weekly.displaySlots = 1;
        var open = new com.mrgregles.bsp_core.shop.ShopItem();
        open.stack = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.OAK_PLANKS);
        open.section = woods.id;
        top.add(open);
        for (int i = 0; i < 24; i++) {
            var it = new com.mrgregles.bsp_core.shop.ShopItem();
            it.stack = new net.minecraft.world.item.ItemStack(i == 23 ? net.minecraft.world.item.Items.DARK_OAK_STAIRS : net.minecraft.world.item.Items.OAK_LOG, i + 1);
            it.buy = 10 + i;
            woods.add(it);
        }
        var hidden = new com.mrgregles.bsp_core.shop.ShopItem();
        hidden.stack = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND_BLOCK);
        hidden.buy = 1;
        hidden.requires = com.mrgregles.bsp_core.shop.Requirement.parse("playtime 100 hide");
        woods.add(hidden);
        var shown = new com.mrgregles.bsp_core.shop.ShopItem();
        shown.stack = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.EMERALD_BLOCK);
        shown.buy = 1;
        shown.requires = com.mrgregles.bsp_core.shop.Requirement.parse("playtime 100 show");
        woods.add(shown);
        for (var item : List.of(net.minecraft.world.item.Items.PAPER, net.minecraft.world.item.Items.BOOK, net.minecraft.world.item.Items.FEATHER)) {
            var it = new com.mrgregles.bsp_core.shop.ShopItem();
            it.stack = new net.minecraft.world.item.ItemStack(item);
            it.sell = 3;
            weekly.add(it);
        }
        for (var s0 : List.of(top, woods, weekly)) {
            com.mrgregles.bsp_core.shop.Shops.save(server, s0);
        }
        try {
            h.assertTrue(com.mrgregles.bsp_core.shop.ShopSearch.searchable(server, top) && !com.mrgregles.bsp_core.shop.ShopSearch.searchable(server, weekly), "a tree of more than a page shows the box; a small shop does not");
            var tree = com.mrgregles.bsp_core.shop.ShopSearch.tree(server, top, player);
            h.assertTrue(tree.size() == 24 + 1 + 1, "the tree: 24 wood cards, the shown locked card, one card on show in the rotating shop, no section card, no hidden card: " + tree.size());
            h.assertTrue(tree.stream().noneMatch(e -> e.stack().is(net.minecraft.world.item.Items.DIAMOND_BLOCK)) && tree.stream().anyMatch(e -> e.stack().is(net.minecraft.world.item.Items.EMERALD_BLOCK) && e.locked()),
                    "a card hidden by its requirement is not found; a shown locked one is, marked locked");
            var stairs = tree.stream().filter(e -> e.stack().is(net.minecraft.world.item.Items.DARK_OAK_STAIRS)).findFirst().orElseThrow();
            h.assertTrue(stairs.shop().equals(woods.id) && stairs.path().equals("Decor > Woods") && stairs.section().equals("Woods") && stairs.buy() == 33, "a result knows its section and its path: " + stairs);
            int drawn = com.mrgregles.bsp_core.shop.Shops.visible(server, weekly, System.currentTimeMillis()).get(0);
            h.assertTrue(tree.stream().filter(e -> e.shop().equals(weekly.id)).allMatch(e -> e.index() == drawn && e.sell() == 3), "a rotating section gives only its card on show");
            woods.columns = 7;
            h.assertTrue(com.mrgregles.bsp_core.shop.ShopSearch.pageOf(server, woods, player, stairs.index()) == 1 && com.mrgregles.bsp_core.shop.ShopSearch.pageOf(server, woods, player, 0) == 0,
                    "the 24th card of Woods is on its second page (21 a page)");
            var packet = new com.mrgregles.bsp_core.network.ShopTreePacket(tree);
            var buf = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
            com.mrgregles.bsp_core.network.ShopTreePacket.encode(packet, buf);
            h.assertTrue(com.mrgregles.bsp_core.network.ShopTreePacket.decode(buf).entries().size() == tree.size(), "the tree reaches the player's game");
        } finally {
            for (var s0 : List.of(top, woods, weekly)) {
                com.mrgregles.bsp_core.shop.Shops.delete(server, s0.id);
            }
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void shop_report_adds_up_the_bank_logs_shop_trades(GameTestHelper h) {
        var server = server(h);
        var ann = com.mrgregles.bsp_core.gametest.MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        var bob = com.mrgregles.bsp_core.gametest.MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        String tag = Long.toHexString(System.nanoTime());
        com.mrgregles.bsp_core.bank.Bank.ensure(server, ann.getUUID(), "Ann" + tag.substring(0, 4), g -> {});
        com.mrgregles.bsp_core.bank.Bank.ensure(server, bob.getUUID(), "Bob" + tag.substring(0, 4), g -> {});
        com.mrgregles.bsp_core.bank.Bank.give(server, ann.getUUID(), 1_000, com.mrgregles.bsp_core.bank.BankTransaction.Type.ADMIN, "test", "", r -> {});
        var shop = ShopTestKit.on(server, "rep_" + tag, "Report Shop " + tag, com.mrgregles.bsp_core.shop.Shop.Kind.SHOP);
        var iron = new com.mrgregles.bsp_core.shop.ShopItem();
        iron.stack = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_INGOT);
        iron.buy = 10;
        iron.sell = 4;
        int ii = shop.add(iron);
        var gold = new com.mrgregles.bsp_core.shop.ShopItem();
        gold.stack = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GOLD_INGOT);
        gold.sell = 1;
        gold.currency = 0;
        int gi = shop.add(gold);
        com.mrgregles.bsp_core.shop.Shops.save(server, shop);
        com.mrgregles.bsp_core.shop.Shops.Outcome[] o = new com.mrgregles.bsp_core.shop.Shops.Outcome[1];
        com.mrgregles.bsp_core.shop.Shops.buy(server, ann, shop, ii, 3, false, x -> o[0] = x);
        h.assertTrue(o[0].ok(), "Ann buys three iron: " + o[0]);
        var row = com.mrgregles.bsp_core.bank.BankLedger.get(server).log(ann.getUUID()).get(0);
        h.assertTrue(row.shopId().equals(shop.id) && row.itemId().equals("minecraft:iron_ingot") && com.mrgregles.bsp_core.bank.BankTransaction.load(row.save()).equals(row),
                "a buy's bank row names the shop and the item, and keeps them when saved: " + row);
        bob.getInventory().add(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_INGOT, 2));
        bob.getInventory().add(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GOLD_INGOT, 1));
        com.mrgregles.bsp_core.shop.Shops.sell(server, bob, shop, ii, 2, false, x -> o[0] = x);
        com.mrgregles.bsp_core.shop.Shops.sell(server, bob, shop, gi, 1, false, x -> o[0] = x);
        // a row from before rows named the shop: only the shop's name and the text
        com.mrgregles.bsp_core.bank.Bank.record(server, ann.getUUID(), new com.mrgregles.bsp_core.bank.BankTransaction(System.currentTimeMillis(), com.mrgregles.bsp_core.bank.BankTransaction.Type.SOLD,
                shop.name, "3 Iron Ingot", 12, -1, 0, com.mrgregles.bsp_core.bank.Bank.serverId()));
        // the Sell Here box writes a line per card, naming the shop
        var box = new com.mrgregles.bsp_core.shop.SellHereMenu(1, bob.getInventory(), shop.id, null, false, null);
        box.grid.setStackInSlot(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_INGOT, 1));
        box.sellAll(bob);
        var boxRow = com.mrgregles.bsp_core.bank.BankLedger.get(server).log(bob.getUUID()).get(0);
        h.assertTrue(boxRow.shopId().equals(shop.id) && boxRow.detail().startsWith("1 ") && boxRow.pieces() == 4, "the Sell Here box's sale is its own row with the shop: " + boxRow);
        com.mrgregles.bsp_core.shop.ShopReport.Report[] rep = new com.mrgregles.bsp_core.shop.ShopReport.Report[1];
        com.mrgregles.bsp_core.shop.ShopReport.rows(server, System.currentTimeMillis() - 86_400_000L, rows -> rep[0] = com.mrgregles.bsp_core.shop.ShopReport.build(server, rows, 1, false, shop));
        var r = rep[0];
        try {
            h.assertTrue(r != null && r.rows() == 5, "five trades for this shop: " + (r == null ? "none" : r.rows()));
            var line = r.shops().stream().filter(l -> l.shop.equals(shop.id)).findFirst().orElseThrow();
            h.assertTrue(line.in == 30 && line.out == 12 && line.net() == -18 && line.itemsBought == 3 && line.itemsSold == 4 && line.coinsOut[0] == 1, "the shop's line: in 30, out 12 (8 and 4), net -18, coins apart: in "
                    + line.in + " out " + line.out + " sold " + line.itemsSold + " coins " + line.coinsOut[0]);
            var older = r.shops().stream().filter(l -> l.shop.isEmpty()).findFirst().orElseThrow();
            h.assertTrue(older.out == 12 && older.shopName.endsWith("(older rows)") && r.items().stream().anyMatch(l -> l.shop.isEmpty() && l.item.equals("Iron Ingot")),
                    "an older row counts by the shop's name, its item from the text");
            h.assertTrue(r.total().out == 24 && r.total().in == 30, "the total: out 24, in 30");
            h.assertTrue(r.sellers().get(0).getValue() == 12 && r.sellers().get(1).getValue() == 12, "the sellers, most first: " + r.sellers());
            var csv = java.nio.file.Files.readAllLines(com.mrgregles.bsp_core.shop.ShopImport.folder().resolve(r.file()));
            h.assertTrue(csv.get(0).startsWith("shop,shop_name,item,") && csv.stream().anyMatch(l -> l.contains("\"minecraft:iron_ingot\"")) && csv.get(csv.size() - 1).contains("\"all shops\""),
                    "the CSV has a row per shop and item and a total");
            h.assertTrue(com.mrgregles.bsp_core.shop.ShopReport.days(1000) == 90 && com.mrgregles.bsp_core.shop.ShopReport.leadingCount("64 Oak Planks, 3 Copper coins") == 64
                    && com.mrgregles.bsp_core.shop.ShopReport.itemText("64 Oak Planks, 3 Copper coins").equals("Oak Planks"), "the period stops at the log's 90 days; counts and names come out of the text");
        } catch (java.io.IOException e) {
            throw new RuntimeException(e);
        } finally {
            com.mrgregles.bsp_core.shop.Shops.delete(server, shop.id);
            try {
                if (r != null && !r.file().isEmpty()) {
                    java.nio.file.Files.deleteIfExists(com.mrgregles.bsp_core.shop.ShopImport.folder().resolve(r.file()));
                }
            } catch (java.io.IOException ignored) {
                // a leftover test file in the run folder
            }
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void shop_configurator_edits_save_through_the_shop_record(GameTestHelper h) {
        var server = server(h);
        String id = "cfg_" + Long.toHexString(System.nanoTime());
        var A = com.mrgregles.bsp_core.network.ShopConfigActionPacket.Action.class;
        h.assertTrue(com.mrgregles.bsp_core.network.ShopConfigActionPacket.apply(server, null, new com.mrgregles.bsp_core.network.ShopConfigActionPacket(com.mrgregles.bsp_core.network.ShopConfigActionPacket.Action.CREATE, id, "ROTATING", 0, 0), "").equals("created"), "created");
        var shop = com.mrgregles.bsp_core.shop.Shops.ledger(server).shop(id);
        h.assertTrue(shop != null && shop.kind == com.mrgregles.bsp_core.shop.Shop.Kind.ROTATING, "a rotating shop");
        h.assertTrue(com.mrgregles.bsp_core.network.ShopConfigActionPacket.apply(server, null, new com.mrgregles.bsp_core.network.ShopConfigActionPacket(com.mrgregles.bsp_core.network.ShopConfigActionPacket.Action.ADD_ITEM, "minecraft:bread", "", 999, 4), id).equals("saved"), "added bread by id");
        h.assertTrue(com.mrgregles.bsp_core.network.ShopConfigActionPacket.apply(server, null, new com.mrgregles.bsp_core.network.ShopConfigActionPacket(com.mrgregles.bsp_core.network.ShopConfigActionPacket.Action.ADD_ITEM, "minecraft:torch", "", 0, 1), id).equals("saved"), "added torch at the front");
        h.assertTrue(shop.all().size() == 2 && shop.item(0).stack.is(net.minecraft.world.item.Items.TORCH) && shop.item(1).stack.getCount() == 4, "torch first, a lot of four bread second");
        h.assertTrue(com.mrgregles.bsp_core.network.ShopConfigActionPacket.apply(server, null, new com.mrgregles.bsp_core.network.ShopConfigActionPacket(com.mrgregles.bsp_core.network.ShopConfigActionPacket.Action.SET_ITEM, "buy", "12", 1, 0), id).equals("saved") && shop.item(1).buy == 12, "buy price set");
        h.assertTrue(com.mrgregles.bsp_core.network.ShopConfigActionPacket.apply(server, null, new com.mrgregles.bsp_core.network.ShopConfigActionPacket(com.mrgregles.bsp_core.network.ShopConfigActionPacket.Action.SET_ITEM, "buy", "x", 1, 0), id).equals("bad_value"), "a bad value is refused");
        h.assertTrue(com.mrgregles.bsp_core.network.ShopConfigActionPacket.apply(server, null, new com.mrgregles.bsp_core.network.ShopConfigActionPacket(com.mrgregles.bsp_core.network.ShopConfigActionPacket.Action.SET, "remote", "true", 0, 0), id).equals("saved") && shop.remote, "remote on");
        h.assertTrue(com.mrgregles.bsp_core.network.ShopConfigActionPacket.apply(server, null, new com.mrgregles.bsp_core.network.ShopConfigActionPacket(com.mrgregles.bsp_core.network.ShopConfigActionPacket.Action.SET, "offer", "150", 0, 0), id).equals("saved") && shop.offerPercent == 99, "offer capped at 99");
        h.assertTrue(com.mrgregles.bsp_core.network.ShopConfigActionPacket.apply(server, null, new com.mrgregles.bsp_core.network.ShopConfigActionPacket(com.mrgregles.bsp_core.network.ShopConfigActionPacket.Action.MOVE_ITEM, "", "", 0, 1), id).equals("saved") && shop.item(1).stack.is(net.minecraft.world.item.Items.TORCH), "moved the torch to the end");
        h.assertTrue(com.mrgregles.bsp_core.network.ShopConfigActionPacket.apply(server, null, new com.mrgregles.bsp_core.network.ShopConfigActionPacket(com.mrgregles.bsp_core.network.ShopConfigActionPacket.Action.REMOVE_ITEM, "", "", 0, 0), id).equals("saved") && shop.all().size() == 1, "removed one");
        h.assertTrue(com.mrgregles.bsp_core.network.ShopConfigActionPacket.apply(server, null, new com.mrgregles.bsp_core.network.ShopConfigActionPacket(com.mrgregles.bsp_core.network.ShopConfigActionPacket.Action.DELETE, "", "", 0, 0), id).equals("deleted") && com.mrgregles.bsp_core.shop.Shops.ledger(server).shop(id) == null, "deleted");
        h.succeed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 1200)
    public void vendor_post_powers_the_block_beneath_while_open(GameTestHelper h) {
        var server = server(h);
        var shop = ShopTestKit.on(server, "post_" + Long.toHexString(System.nanoTime()), "Post Shop", com.mrgregles.bsp_core.shop.Shop.Kind.SHOP);
        BlockPos lamp = new BlockPos(3, 1, 3), post = lamp.above();
        h.setBlock(lamp, Blocks.REDSTONE_LAMP);
        h.setBlock(post, com.mrgregles.bsp_core.registry.ModBlocks.VENDOR_POST.get().defaultBlockState());
        var be = entity(h, post, com.mrgregles.bsp_core.shop.VendorPostBlockEntity.class);
        h.assertTrue(!be.assigned() && !h.getBlockState(post).getValue(com.mrgregles.bsp_core.shop.VendorPostBlock.OPEN), "unassigned: closed");
        be.set(shop.id, com.mrgregles.bsp_core.shop.OpenHours.ALWAYS, "minecraft:villager", "");
        // polled, not timed from the test's start: a test late in a big batch may wait 250 ticks or more before its chunk ticks
        var open = com.mrgregles.bsp_core.shop.VendorPostBlock.OPEN;
        var lit = net.minecraft.world.level.block.RedstoneLampBlock.LIT;
        pollThen(h, 600, () -> h.getBlockState(post).getValue(open) && h.getBlockState(lamp).getValue(lit), () -> {
            // a game-time window that is closed now: it opens a quarter day from the current day time (the test world is
            // reused between runs with the daylight cycle on, so a fixed window would sometimes be open)
            int now = (int) (h.getLevel().getDayTime() % 24000);
            be.set(shop.id, new com.mrgregles.bsp_core.shop.OpenHours(com.mrgregles.bsp_core.shop.OpenHours.Mode.GAME, (now + 6000) % 24000, (now + 9000) % 24000), "minecraft:villager", "");
            pollThen(h, 400, () -> !h.getBlockState(post).getValue(open) && !h.getBlockState(lamp).getValue(lit), h::succeed,
                    () -> h.fail("closed hours: the post closes and the lamp goes out; open=" + h.getBlockState(post).getValue(open) + " lit=" + h.getBlockState(lamp).getValue(lit)));
        }, () -> h.fail("assigned and always open: the post opens and lights the lamp; open=" + h.getBlockState(post).getValue(open) + " lit=" + h.getBlockState(lamp).getValue(lit)));
    }

    @GameTest(template = EMPTY)
    public void shopping_network_lists_remote_shops_for_unlocked_accounts_only(GameTestHelper h) {
        var server = server(h);
        UUID id = UUID.randomUUID();
        com.mrgregles.bsp_core.bank.Bank.ensure(server, id, "Ivy", g -> {});
        var local = ShopTestKit.on(server, "loc_" + Long.toHexString(System.nanoTime()), "Local", com.mrgregles.bsp_core.shop.Shop.Kind.SHOP);
        var remote = ShopTestKit.on(server, "rem_" + Long.toHexString(System.nanoTime()), "Remote", com.mrgregles.bsp_core.shop.Shop.Kind.SHOP);
        remote.remote = true;
        com.mrgregles.bsp_core.shop.Shops.save(server, remote);
        var list = com.mrgregles.bsp_core.shop.ShopListMenu.remote(server, h.getLevel());
        h.assertTrue(list.stream().anyMatch(e -> e.id().equals(remote.id)) && list.stream().noneMatch(e -> e.id().equals(local.id)), "only remote shops are listed");
        h.assertTrue(!com.mrgregles.bsp_core.shop.ShopListMenu.mayOpen(server, id, remote), "locked account cannot open it");
        com.mrgregles.bsp_core.bank.Bank.setRemoteShops(server, id, true);
        h.assertTrue(com.mrgregles.bsp_core.shop.ShopListMenu.mayOpen(server, id, remote) && !com.mrgregles.bsp_core.shop.ShopListMenu.mayOpen(server, id, local), "unlocked: remote yes, local no");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void shop_hours_close_it_on_the_network_and_yield_to_a_post(GameTestHelper h) {
        var server = server(h);
        var shop = ShopTestKit.on(server, "hrs_" + Long.toHexString(System.nanoTime()), "Hours", com.mrgregles.bsp_core.shop.Shop.Kind.SHOP);
        shop.remote = true;
        h.assertTrue(com.mrgregles.bsp_core.network.ShopConfigActionPacket.apply(server, null, new com.mrgregles.bsp_core.network.ShopConfigActionPacket(com.mrgregles.bsp_core.network.ShopConfigActionPacket.Action.SET, "hoursmode", "GAME", 0, 0), shop.id).equals("saved"), "mode set");
        com.mrgregles.bsp_core.network.ShopConfigActionPacket.apply(server, null, new com.mrgregles.bsp_core.network.ShopConfigActionPacket(com.mrgregles.bsp_core.network.ShopConfigActionPacket.Action.SET, "hoursopen", "20000", 0, 0), shop.id);
        com.mrgregles.bsp_core.network.ShopConfigActionPacket.apply(server, null, new com.mrgregles.bsp_core.network.ShopConfigActionPacket(com.mrgregles.bsp_core.network.ShopConfigActionPacket.Action.SET, "hoursclose", "23000", 0, 0), shop.id);
        h.assertTrue(shop.hours.mode() == com.mrgregles.bsp_core.shop.OpenHours.Mode.GAME && shop.hours.openMin() == 20000 && shop.hours.closeMin() == 23000, "hours saved: " + shop.hours);
        var entry = com.mrgregles.bsp_core.shop.ShopListMenu.remote(server, h.getLevel()).stream().filter(e -> e.id().equals(shop.id)).findFirst().orElse(null);
        h.assertTrue(entry != null && entry.open() == shop.hours.isOpen(h.getLevel()), "the network list carries the open state");
        var post = new com.mrgregles.bsp_core.shop.OpenHours(com.mrgregles.bsp_core.shop.OpenHours.Mode.REAL, 60, 120);
        h.assertTrue(shop.effectiveHours(post) == post && shop.effectiveHours(com.mrgregles.bsp_core.shop.OpenHours.ALWAYS) == shop.hours && shop.effectiveHours(null) == shop.hours, "a post's own hours win; otherwise the shop's");
        h.assertTrue(com.mrgregles.bsp_core.network.ShopConfigActionPacket.apply(server, null, new com.mrgregles.bsp_core.network.ShopConfigActionPacket(com.mrgregles.bsp_core.network.ShopConfigActionPacket.Action.SET, "hoursmode", "REAL", 0, 0), shop.id).equals("saved"), "clock mode set");
        com.mrgregles.bsp_core.network.ShopConfigActionPacket.apply(server, null, new com.mrgregles.bsp_core.network.ShopConfigActionPacket(com.mrgregles.bsp_core.network.ShopConfigActionPacket.Action.SET, "hoursopen", "09:30", 0, 0), shop.id);
        h.assertTrue(shop.hours.openMin() == 570, "hh:mm parsed on the clock: " + shop.hours.openMin());
        h.succeed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 400)
    public void stall_display_floats_the_linked_shops_wares_while_open(GameTestHelper h) {
        var server = server(h);
        var shop = ShopTestKit.on(server, "disp_" + Long.toHexString(System.nanoTime()), "Display Shop", com.mrgregles.bsp_core.shop.Shop.Kind.SHOP);
        var it = new com.mrgregles.bsp_core.shop.ShopItem();
        it.stack = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GOLDEN_APPLE, 1);
        it.buy = 5;
        shop.add(it);
        com.mrgregles.bsp_core.shop.Shops.save(server, shop);
        BlockPos displayPos = new BlockPos(8, 1, 6);
        h.setBlock(displayPos, com.mrgregles.bsp_core.registry.ModBlocks.STALL_DISPLAY.get().defaultBlockState());
        var display = entity(h, displayPos, com.mrgregles.bsp_core.shop.StallDisplayBlockEntity.class);
        h.assertTrue(!display.linkShop("no_such_shop_" + Long.toHexString(System.nanoTime())), "cannot link a shop that does not exist");
        h.assertTrue(display.linkShop(shop.id) && display.linked(), "linked to the shop");
        display.unlink();
        h.assertTrue(!display.linked() && display.shown.isEmpty(), "unlinked and dark");
        h.assertTrue(display.linkShop(shop.id), "linked again");
        var bread = new com.mrgregles.bsp_core.shop.ShopItem();
        bread.stack = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BREAD, 4);
        bread.buy = 1;
        shop.add(bread);
        com.mrgregles.bsp_core.shop.Shops.save(server, shop);
        var a = display.choose(h.getLevel(), shop);
        var b = display.choose(h.getLevel(), shop);
        h.assertTrue((a.is(net.minecraft.world.item.Items.GOLDEN_APPLE) && b.is(net.minecraft.world.item.Items.BREAD)) || (a.is(net.minecraft.world.item.Items.BREAD) && b.is(net.minecraft.world.item.Items.GOLDEN_APPLE)), "the items take turns: " + a + ", " + b);
        display.pinned = 1;
        h.assertTrue(display.choose(h.getLevel(), shop).is(net.minecraft.world.item.Items.BREAD) && display.choose(h.getLevel(), shop).is(net.minecraft.world.item.Items.BREAD), "a pinned item stays");
        display.pinned = 99;
        h.assertTrue(!display.choose(h.getLevel(), shop).isEmpty(), "a pin to a missing item falls back to the turn");
        display.pinned = 0;
        h.assertTrue(display.scale() == 0.88f && display.height() == 1.16f, "the player-built display's own point (18.5/16, in whole percent) and scale: " + display.scale() + " " + display.height());
        display.scalePct = 150;
        h.assertTrue(display.scale() == 1.5f, "size set");
        display.refreshNow();
        h.succeedWhen(() -> h.assertTrue(display.shown.is(net.minecraft.world.item.Items.GOLDEN_APPLE) && display.shopName.equals("Display Shop"), "the golden apple floats: " + display.shown));
    }

    @GameTest(template = EMPTY)
    public void stall_display_shows_the_items_of_a_shop_made_only_of_sections(GameTestHelper h) {
        var server = server(h);
        String tag = Long.toHexString(System.nanoTime());
        java.util.function.BiFunction<String, com.mrgregles.bsp_core.shop.Shop.Kind, com.mrgregles.bsp_core.shop.Shop> make = (id, kind) -> ShopTestKit.on(server, "dt" + tag + id, "Tree " + id, kind);
        java.util.function.BiFunction<net.minecraft.world.item.Item, String, com.mrgregles.bsp_core.shop.ShopItem> card = (item, section) -> {
            var c = new com.mrgregles.bsp_core.shop.ShopItem();
            c.stack = new net.minecraft.world.item.ItemStack(item);
            c.section = section;
            if (section.isEmpty()) {
                c.buy = 5;
            }
            return c;
        };
        var top = make.apply("t", com.mrgregles.bsp_core.shop.Shop.Kind.SHOP);
        var food = make.apply("a", com.mrgregles.bsp_core.shop.Shop.Kind.SUB);
        var bakery = make.apply("n", com.mrgregles.bsp_core.shop.Shop.Kind.SUB);
        var vip = make.apply("v", com.mrgregles.bsp_core.shop.Shop.Kind.SUB);
        var empty = make.apply("e", com.mrgregles.bsp_core.shop.Shop.Kind.SUB);
        food.parent = bakery.parent = vip.parent = empty.parent = top.id;
        bakery.parent = food.id;
        // the top shop holds section cards only: Food (with Bakery inside it), a VIP room hidden from some players, an empty section
        top.add(card.apply(net.minecraft.world.item.Items.CHEST, food.id));
        var vipCard = card.apply(net.minecraft.world.item.Items.BARREL, vip.id);
        vipCard.requires = new com.mrgregles.bsp_core.shop.Requirement("bsp.test.vip", 0, true, "");
        top.add(vipCard);
        top.add(card.apply(net.minecraft.world.item.Items.BOOKSHELF, empty.id));
        var apple = card.apply(net.minecraft.world.item.Items.APPLE, "");
        apple.stockGlobal = 1;
        food.add(apple);
        food.add(card.apply(net.minecraft.world.item.Items.FURNACE, bakery.id));
        bakery.add(card.apply(net.minecraft.world.item.Items.BREAD, ""));
        bakery.add(card.apply(net.minecraft.world.item.Items.COMPASS, top.id)); // a loop back to the top is never followed
        vip.add(card.apply(net.minecraft.world.item.Items.DIAMOND, ""));
        for (var s : List.of(top, food, bakery, vip, empty)) {
            com.mrgregles.bsp_core.shop.Shops.save(server, s);
        }
        var cards = com.mrgregles.bsp_core.shop.Shops.reachable(server, top, com.mrgregles.bsp_core.shop.Shops.now());
        h.assertTrue(cards.size() == 2 && cards.get(0).shop() == food && cards.get(0).index() == 0 && cards.get(1).shop() == bakery && cards.get(1).index() == 0,
                "the tree's item cards in browsing order, the hidden section and the loop left out: " + cards.stream().map(c -> c.shop().id + ":" + c.index()).toList());
        h.assertTrue(com.mrgregles.bsp_core.shop.Shops.anyStock(server, top) && com.mrgregles.bsp_core.shop.Shops.firstItem(server, top).is(net.minecraft.world.item.Items.APPLE),
                "a Market Stall counts the sections' stock and puts their first item on the counter");
        BlockPos displayPos = new BlockPos(4, 1, 4);
        h.setBlock(displayPos, com.mrgregles.bsp_core.registry.ModBlocks.STALL_DISPLAY.get().defaultBlockState());
        var display = entity(h, displayPos, com.mrgregles.bsp_core.shop.StallDisplayBlockEntity.class);
        h.assertTrue(display.linkShop(top.id), "linked to the shop of sections");
        h.assertTrue(display.shown.is(net.minecraft.world.item.Items.APPLE) && !h.getBlockState(displayPos).getValue(com.mrgregles.bsp_core.shop.StallDisplayBlock.BROKEN),
                "a section's item floats and the display is whole: " + display.shown);
        h.assertTrue(display.choose(h.getLevel(), top).is(net.minecraft.world.item.Items.BREAD) && display.choose(h.getLevel(), top).is(net.minecraft.world.item.Items.APPLE),
                "it goes on into the nested section and round again");
        var admin = survivor(h);
        var pinnable = com.mrgregles.bsp_core.shop.StallDisplayMenu.pinnable(admin, display, 32_000);
        h.assertTrue(pinnable.equals(cards), "the screen offers every item of the tree to pin");
        h.assertTrue(com.mrgregles.bsp_core.shop.StallDisplayMenu.pinnable(admin, display, 10).size() == 1, "only as many as fit in the screen's opening data");
        display.pin(pinnable.get(1));
        display.refreshNow();
        h.assertTrue(display.pinShop.equals(bakery.id) && display.pinned == 0 && display.pinSlot == 1 && display.shown.is(net.minecraft.world.item.Items.BREAD),
                "a section's item can be pinned, and the screen marks its place: " + display.pinShop + " " + display.pinned + " " + display.pinSlot);
        h.assertTrue(display.choose(h.getLevel(), top).is(net.minecraft.world.item.Items.BREAD) && display.choose(h.getLevel(), top).is(net.minecraft.world.item.Items.BREAD), "the pinned bread stays");
        var saved = display.saveWithoutMetadata();
        h.assertTrue(saved.getInt("Pinned") == 1 && saved.getInt("PinIndex") == 0 && saved.getString("PinShop").equals(bakery.id), "saved with its place in the list under the key older clients read: " + saved);
        var copy = new com.mrgregles.bsp_core.shop.StallDisplayBlockEntity(display.getBlockPos(), display.getBlockState());
        copy.load(saved);
        h.assertTrue(copy.pinShop.equals(bakery.id) && copy.pinned == 0 && copy.pinSlot == 1, "loaded back (as a client or a creative copy reads it) on the same card");
        var older = new net.minecraft.nbt.CompoundTag();
        older.putString("ShopId", top.id);
        older.putInt("Pinned", 2);
        copy.load(older);
        h.assertTrue(copy.pinShop.isEmpty() && copy.pinned == 2, "a pin saved before sections counted stays on the linked shop's card");
        display.pin(null);
        h.assertTrue(display.pinned == -1 && display.pinShop.isEmpty() && display.pinSlot == -1, "unpinned");
        com.mrgregles.bsp_core.shop.Shops.ledger(server).stock(food.id, 0).stock.left = 0;
        h.assertTrue(display.choose(h.getLevel(), top).is(net.minecraft.world.item.Items.BREAD) && display.choose(h.getLevel(), top).is(net.minecraft.world.item.Items.BREAD), "the sold-out apple is skipped");
        bakery.item(0).hidden = true;
        com.mrgregles.bsp_core.shop.Shops.save(server, bakery);
        display.refreshNow();
        h.assertTrue(display.shown.isEmpty() && h.getBlockState(displayPos).getValue(com.mrgregles.bsp_core.shop.StallDisplayBlock.BROKEN), "nothing left anywhere in the tree: neglected again");
        h.succeed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 1100)
    public void market_stall_is_broken_until_assigned_then_lights_lamps_and_powers_below(GameTestHelper h) {
        var server = server(h);
        var shop = ShopTestKit.on(server, "stall_" + Long.toHexString(System.nanoTime()), "Stall Shop", com.mrgregles.bsp_core.shop.Shop.Kind.SHOP);
        var it = new com.mrgregles.bsp_core.shop.ShopItem();
        it.stack = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.APPLE, 1);
        it.buy = 5;
        it.stockGlobal = 1;
        shop.add(it);
        com.mrgregles.bsp_core.shop.Shops.save(server, shop);
        BlockPos lamp = new BlockPos(5, 1, 5), lower = new BlockPos(5, 2, 5), upper = new BlockPos(5, 3, 5);
        h.setBlock(lamp, Blocks.REDSTONE_LAMP);
        var block = com.mrgregles.bsp_core.registry.ModBlocks.MARKET_STALL.get();
        var state = block.defaultBlockState().setValue(com.mrgregles.bsp_core.shop.MarketStallBlock.FACING, net.minecraft.core.Direction.EAST);
        h.setBlock(lower, state);
        h.setBlock(upper, state.setValue(com.mrgregles.bsp_core.shop.MarketStallBlock.HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER));
        var stall = entity(h, lower, com.mrgregles.bsp_core.shop.MarketStallBlockEntity.class);
        h.assertTrue(h.getBlockEntity(upper) == null, "the upper half has no block entity");
        h.assertTrue(h.getBlockState(lower).getValue(com.mrgregles.bsp_core.shop.MarketStallBlock.BROKEN) && stall.skin() == com.mrgregles.bsp_core.shop.StallSkin.VANILLA, "a new stall is vanilla and broken");
        h.assertTrue(state.getLightEmission(h.getLevel(), h.absolutePos(lower)) == 0, "a broken stall gives no light");
        stall.setSkin(com.mrgregles.bsp_core.shop.StallSkin.NETHER);
        h.assertTrue(h.getBlockState(lower).getValue(com.mrgregles.bsp_core.shop.MarketStallBlock.SKIN) == com.mrgregles.bsp_core.shop.StallSkin.NETHER
                && h.getBlockState(upper).getValue(com.mrgregles.bsp_core.shop.MarketStallBlock.SKIN) == com.mrgregles.bsp_core.shop.StallSkin.NETHER, "the skin is on both halves");
        h.assertTrue(h.getBlockEntity(lower) == stall, "changing the skin keeps the block entity");
        BlockPos displayPos = new BlockPos(7, 2, 5);
        h.setBlock(displayPos, com.mrgregles.bsp_core.registry.ModBlocks.STALL_DISPLAY.get().defaultBlockState());
        var display = entity(h, displayPos, com.mrgregles.bsp_core.shop.StallDisplayBlockEntity.class);
        h.assertTrue(h.getBlockState(displayPos).getValue(com.mrgregles.bsp_core.shop.StallDisplayBlock.BROKEN), "a new display looks neglected");
        h.assertTrue(display.linkShop(shop.id), "a Stall Display shows the stall's shop");
        display.setSkin(com.mrgregles.bsp_core.shop.StallSkin.NETHER);
        stall.assign(shop.id, com.mrgregles.bsp_core.shop.OpenHours.ALWAYS, "", "");
        afterTicking(h, 80, () -> {
            display.refreshNow();
            var ds = h.getBlockState(displayPos);
            h.assertTrue(ds.getValue(com.mrgregles.bsp_core.shop.StallDisplayBlock.SKIN) == com.mrgregles.bsp_core.shop.StallSkin.NETHER && !ds.getValue(com.mrgregles.bsp_core.shop.StallDisplayBlock.BROKEN)
                    && display.shown.is(net.minecraft.world.item.Items.APPLE), "the display shows its chosen style and floats the apple");
            h.assertTrue(display.height() == 1.03f && display.scale() == 0.81f, "the nether display's own item point (16.5/16, in whole percent) and scale are the defaults: " + display.height() + " " + display.scale());
            h.assertTrue(!h.getBlockState(lower).getValue(com.mrgregles.bsp_core.shop.MarketStallBlock.BROKEN) && !h.getBlockState(upper).getValue(com.mrgregles.bsp_core.shop.MarketStallBlock.BROKEN), "assigned: whole again on both halves");
            h.assertTrue(stall.open && stall.stocked && stall.shown.is(net.minecraft.world.item.Items.APPLE), "open, in stock, the apple on the counter: " + stall.open + " " + stall.stocked + " " + stall.shown);
            h.assertTrue(h.getBlockState(lower).getLightEmission(h.getLevel(), h.absolutePos(lower)) == 7, "a whole nether stall glows");
            h.assertTrue(h.getBlockState(lamp).getValue(net.minecraft.world.level.block.RedstoneLampBlock.LIT), "the lamp beneath is lit while open");
            com.mrgregles.bsp_core.shop.Shops.ledger(server).stock(shop.id, 0).stock.left = 0;
            afterTicking(h, 25, () -> {
                h.assertTrue(stall.open && !stall.stocked, "sold out: the stock lamp goes red, still open");
                stall.assign("", com.mrgregles.bsp_core.shop.OpenHours.ALWAYS, "", "");
                afterTicking(h, 25, () -> {
                    h.assertTrue(h.getBlockState(lower).getValue(com.mrgregles.bsp_core.shop.MarketStallBlock.BROKEN) && h.getBlockState(upper).getValue(com.mrgregles.bsp_core.shop.MarketStallBlock.BROKEN), "unassigned: broken again");
                    h.assertTrue(!stall.open && stall.shown.isEmpty(), "dark counter");
                    h.assertTrue(!h.getBlockState(lamp).getValue(net.minecraft.world.level.block.RedstoneLampBlock.LIT), "the lamp beneath is off");
                    h.setBlock(upper, Blocks.AIR);
                    afterTicking(h, 2, () -> {
                        h.assertBlock(lower, b -> b == Blocks.AIR, () -> "taking the upper half away removes the lower half too");
                        h.succeed();
                    });
                });
            });
        });
    }

    @GameTest(template = EMPTY)
    public void api_totem_lookups_for_other_mods(GameTestHelper h) {
        var server = server(h);
        var player = h.makeMockPlayer();
        UUID id = player.getUUID();
        var api = com.mrgregles.bsp_core.api.BspTotems.class;
        h.assertTrue(com.mrgregles.bsp_core.api.BspTotems.placed(server, UUID.randomUUID()).isEmpty(), "a stranger has no placed totems");
        h.assertTrue(com.mrgregles.bsp_core.api.BspTotems.beingStolen(server, id).isEmpty(), "nothing is being stolen");
        var buff = com.mrgregles.bsp_core.api.BspTotems.upgrade("swiftness");
        h.assertTrue(buff == com.mrgregles.bsp_core.totem.TotemUpgrades.Buff.SWIFTNESS && com.mrgregles.bsp_core.api.BspTotems.upgrade("no_such") == null, "upgrades look up by name");
        h.assertTrue(com.mrgregles.bsp_core.api.BspTotems.highestLevel(player, buff) == 0, "no totem, level 0");
        var totem = new net.minecraft.world.item.ItemStack(com.mrgregles.bsp_core.registry.ModItems.SHATTER_TOTEM.get());
        new com.mrgregles.bsp_core.totem.TotemOwner(id, "Erin").applyTo(totem);
        com.mrgregles.bsp_core.totem.TotemUpgrades.setLevel(totem, buff, 2);
        player.getInventory().add(totem);
        h.assertTrue(com.mrgregles.bsp_core.api.BspTotems.highestLevel(player, buff) == 2, "a carried totem counts: " + com.mrgregles.bsp_core.api.BspTotems.highestLevel(player, buff));
        var other = new net.minecraft.world.item.ItemStack(com.mrgregles.bsp_core.registry.ModItems.SHATTER_TOTEM.get());
        new com.mrgregles.bsp_core.totem.TotemOwner(UUID.randomUUID(), "Sam").applyTo(other);
        com.mrgregles.bsp_core.totem.TotemUpgrades.setLevel(other, buff, 5);
        player.getInventory().add(other);
        h.assertTrue(com.mrgregles.bsp_core.api.BspTotems.highestLevel(player, buff) == 2, "someone else's totem in the bag does not count");
        h.assertTrue(com.mrgregles.bsp_core.api.BspPlayers.isDimensionAllowed(net.minecraft.world.level.Level.OVERWORLD.location()), "the Overworld is allowed");
        h.assertTrue(!com.mrgregles.bsp_core.api.BspZones.isBlocked(h.getLevel(), h.absolutePos(new BlockPos(1, 1, 1)), com.mrgregles.bsp_core.api.BspZones.TOTEM_PLACE), "no zone here");
        h.succeed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 800)
    public void api_totem_events_fire_for_other_mods(GameTestHelper h) {
        var server = server(h);
        UUID erin = UUID.randomUUID(), sam = UUID.randomUUID();
        List<String> seen = new ArrayList<>();
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener((com.mrgregles.bsp_core.api.event.TotemEvent.Placed e) -> {
            if (erin.equals(e.getOwner())) {
                seen.add("placed");
            }
        });
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener((com.mrgregles.bsp_core.api.event.TotemEvent.OwnerChanged e) -> {
            if (erin.equals(e.getPrevious()) && sam.equals(e.getOwner())) {
                seen.add("changed");
            }
        });
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener((com.mrgregles.bsp_core.api.event.TotemEvent.Removed e) -> {
            if (sam.equals(e.getOwner())) {
                seen.add("removed");
            }
        });
        BlockPos pos = new BlockPos(4, 1, 4);
        h.setBlock(pos, com.mrgregles.bsp_core.registry.ModBlocks.SHATTER_TOTEM.get().defaultBlockState());
        var totem = entity(h, pos, com.mrgregles.bsp_core.totem.ShatterTotemBlockEntity.class);
        totem.setOwner(new com.mrgregles.bsp_core.totem.TotemOwner(erin, "Erin"));
        h.assertTrue(seen.contains("placed"), "Placed fired for Erin: " + seen);
        h.assertTrue(com.mrgregles.bsp_core.api.BspTotems.placed(server, erin).contains(net.minecraft.core.GlobalPos.of(h.getLevel().dimension(), h.absolutePos(pos))), "the API lists it");
        totem.setOwner(new com.mrgregles.bsp_core.totem.TotemOwner(sam, "Sam"));
        h.assertTrue(seen.contains("changed"), "OwnerChanged fired from Erin to Sam: " + seen);
        h.setBlock(pos, Blocks.AIR);
        afterTicking(h, 2, () -> {
            h.assertTrue(seen.contains("removed"), "Removed fired for Sam's totem: " + seen);
            h.assertTrue(com.mrgregles.bsp_core.api.BspTotems.placed(server, sam).isEmpty(), "and the API no longer lists it");
            h.succeed();
        });
    }

    @GameTest(template = EMPTY)
    public void api_transfer_hook_stores_the_totem_and_hands_it_back(GameTestHelper h) {
        var server = server(h);
        var player = h.makeMockPlayer();
        UUID id = player.getUUID();
        var totem = new net.minecraft.world.item.ItemStack(com.mrgregles.bsp_core.registry.ModItems.SHATTER_TOTEM.get());
        new com.mrgregles.bsp_core.totem.TotemOwner(id, "Erin").applyTo(totem);
        player.getInventory().setItem(0, totem);
        h.assertTrue(com.mrgregles.bsp_core.api.BspTransfer.beginTransfer(player) == 1, "one totem taken for the transfer");
        h.assertTrue(com.mrgregles.bsp_core.api.BspTransfer.isTransferring(id), "the flag is set");
        h.assertTrue(com.mrgregles.bsp_core.totem.TotemInventories.removeAll(player).isEmpty(), "the totem is out of the inventory");
        h.assertTrue(com.mrgregles.bsp_core.api.BspTransfer.endTransfer(player), "a cancelled teleport ends the transfer");
        h.assertTrue(!com.mrgregles.bsp_core.api.BspTransfer.isTransferring(id), "the flag is cleared");
        h.assertTrue(com.mrgregles.bsp_core.totem.TotemInventories.isTotem(player.getInventory().getItem(0)), "the totem is back in the hand slot");
        h.assertTrue(!com.mrgregles.bsp_core.api.BspTransfer.endTransfer(player), "nothing to end twice");
        // the window runs out without a logout: the totem comes back on its own
        player.getInventory().setItem(1, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STONE, 64));
        com.mrgregles.bsp_core.api.BspTransfer.beginTransfer(player);
        com.mrgregles.bsp_core.api.BspTransfer.expire(server, System.currentTimeMillis() + com.mrgregles.bsp_core.api.BspTransfer.transferSeconds() * 1000L - 1000);
        h.assertTrue(com.mrgregles.bsp_core.api.BspTransfer.isTransferring(id), "still inside the window");
        com.mrgregles.bsp_core.api.BspTransfer.expire(server, System.currentTimeMillis() + com.mrgregles.bsp_core.api.BspTransfer.transferSeconds() * 1000L + 1);
        h.assertTrue(!com.mrgregles.bsp_core.api.BspTransfer.isTransferring(id), "expired after the window");
        // (a mock player is not in the server's player list, so the hand-back on expiry is covered by the endTransfer path above)
        // a logout mid-transfer: the handler gets the held totem to place, and the flag is gone
        var totem2 = new net.minecraft.world.item.ItemStack(com.mrgregles.bsp_core.registry.ModItems.SHATTER_TOTEM.get());
        new com.mrgregles.bsp_core.totem.TotemOwner(id, "Erin").applyTo(totem2);
        player.getInventory().setItem(0, totem2);
        com.mrgregles.bsp_core.api.BspTransfer.beginTransfer(player);
        var held = com.mrgregles.bsp_core.api.BspTransfer.takeOnLogout(id);
        h.assertTrue(held != null && held.size() == 1 && !com.mrgregles.bsp_core.api.BspTransfer.isTransferring(id), "a logout without a database hands the held totem to the placer");
        h.assertTrue(com.mrgregles.bsp_core.api.BspTransfer.takeOnLogout(id) == null, "an ordinary logout has nothing");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void api_teleport_upgrades_sit_on_the_home_spoke_at_carried_prices(GameTestHelper h) {
        var B = com.mrgregles.bsp_core.totem.TotemUpgrades.Buff.class;
        var homes = com.mrgregles.bsp_core.totem.TotemUpgrades.Buff.EXTRA_HOMES;
        var travel = com.mrgregles.bsp_core.totem.TotemUpgrades.Buff.SWIFT_TRAVEL;
        h.assertTrue(homes.parent() == com.mrgregles.bsp_core.totem.TotemUpgrades.Buff.HEALING && travel.parent() == homes, "Healing Aura, then Extra Homes, then Swift Travel");
        h.assertTrue(homes.path == 3 && travel.path == 3 && homes.tier == 1 && travel.tier == 2, "on the Home spoke at tiers II and III");
        h.assertTrue(homes.maxLevel() == 3 && travel.maxLevel() == 3 && !homes.placedOnly, "three levels each, bought while carried too");
        var price = com.mrgregles.bsp_core.totem.TotemUpgrades.price(homes, 0);
        var swift = com.mrgregles.bsp_core.totem.TotemUpgrades.price(com.mrgregles.bsp_core.totem.TotemUpgrades.Buff.SWIFTNESS, 0);
        h.assertTrue(price != null && swift != null && price.coin() == swift.coin() && price.coins() == swift.coins() && price.xp() == swift.xp(), "priced like Swiftness (same tier, Carried, half XP): " + price + " vs " + swift);
        h.assertTrue(com.mrgregles.bsp_core.totem.TotemUpgrades.price(homes, 3) == null, "maxed at three");
        h.assertTrue(com.mrgregles.bsp_core.api.BspTotems.upgrade("extra_homes") == homes && com.mrgregles.bsp_core.api.BspTotems.upgrade("SWIFT_TRAVEL") == travel, "the API finds them by name");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void api_zone_teleport_rules_are_stored_and_read(GameTestHelper h) {
        var server = server(h);
        var ledger = com.mrgregles.bsp_core.zone.ZoneLedger.get(server);
        BlockPos centre = h.absolutePos(new BlockPos(4, 1, 4));
        var where = net.minecraft.core.GlobalPos.of(h.getLevel().dimension(), centre);
        ledger.put(where, new int[]{3, 3, 3, 3, 3, 3}, java.util.Set.of(com.mrgregles.bsp_core.api.BspZones.TELEPORT_IN, com.mrgregles.bsp_core.api.BspZones.SET_HOME));
        BlockPos inside = centre.offset(2, 0, 2), outside = centre.offset(6, 0, 0);
        h.assertTrue(com.mrgregles.bsp_core.api.BspZones.isBlocked(h.getLevel(), inside, com.mrgregles.bsp_core.api.BspZones.TELEPORT_IN), "teleporting in is blocked inside");
        h.assertTrue(com.mrgregles.bsp_core.api.BspZones.isBlocked(h.getLevel(), inside, com.mrgregles.bsp_core.api.BspZones.SET_HOME), "setting a home is blocked inside");
        h.assertTrue(!com.mrgregles.bsp_core.api.BspZones.isBlocked(h.getLevel(), inside, com.mrgregles.bsp_core.api.BspZones.TELEPORT_OUT), "teleporting out was not switched on");
        h.assertTrue(!com.mrgregles.bsp_core.api.BspZones.isBlocked(h.getLevel(), outside, com.mrgregles.bsp_core.api.BspZones.TELEPORT_IN), "nothing is blocked outside");
        h.assertTrue(com.mrgregles.bsp_core.zone.ZoneRules.known("set_home") && !com.mrgregles.bsp_core.zone.ZoneRules.defaults().contains("set_home"), "a known rule, off on a new block");
        h.assertTrue(com.mrgregles.bsp_core.compat.regionguard.RegionGuardZones.allows(h.getLevel(), inside, com.mrgregles.bsp_core.zone.ZoneLedger.TOTEM_PLACE, null)
                || com.mrgregles.bsp_core.compat.regionguard.RegionGuardZones.present(), "without Region Guard its say is always yes");
        ledger.remove(where);
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void api_recall_offer_waits_for_an_owner_on_another_server(GameTestHelper h) {
        var player = h.makeMockPlayer();
        UUID away = UUID.randomUUID();
        com.mrgregles.bsp_core.totem.RecallService.offer(h.getLevel(), h.absolutePos(new BlockPos(3, 1, 3)), away, 3);
        h.assertTrue(com.mrgregles.bsp_core.totem.RecallService.hasRemoteOffer(away), "an owner who is not here gets a waiting offer");
        com.mrgregles.bsp_core.totem.RecallService.offer(h.getLevel(), h.absolutePos(new BlockPos(3, 1, 3)), UUID.randomUUID(), 0);
        String[] target = new String[1];
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener((com.mrgregles.bsp_core.api.event.RecallEvent.CrossServer e) -> {
            if (e.getOwner() == player) {
                target[0] = e.getTargetServer();
                e.setHandled();
            }
        });
        h.assertTrue(com.mrgregles.bsp_core.totem.RecallService.acceptRemote(player, "hub"), "a listener that moves the player marks the offer handled");
        h.assertTrue("hub".equals(target[0]), "the event names the server the totem stands on: " + target[0]);
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void api_transfer_departures_time_out_after_48_hours(GameTestHelper h) {
        var server = server(h);
        var ledger = com.mrgregles.bsp_core.totem.TransferLedger.get(server);
        UUID id = UUID.randomUUID();
        long now = System.currentTimeMillis();
        var where = net.minecraft.core.GlobalPos.of(h.getLevel().dimension(), h.absolutePos(new BlockPos(2, 1, 2)));
        ledger.put(id, now, where);
        h.assertTrue(ledger.has(id) && ledger.departure(id).where().equals(where), "the departure point is kept");
        h.assertTrue(com.mrgregles.bsp_core.api.BspTransfer.timeoutMs() == 48L * 3_600_000L, "the default timeout is 48 hours");
        h.assertTrue(ledger.due(now + 47L * 3_600_000L, com.mrgregles.bsp_core.api.BspTransfer.timeoutMs()).isEmpty(), "not due at 47 hours");
        h.assertTrue(ledger.due(now + 49L * 3_600_000L, com.mrgregles.bsp_core.api.BspTransfer.timeoutMs()).contains(id), "due at 49 hours");
        var saved = com.mrgregles.bsp_core.totem.TransferLedger.load(ledger.save(new net.minecraft.nbt.CompoundTag()));
        h.assertTrue(saved.has(id) && saved.departure(id).where().equals(where), "survives a save and load");
        com.mrgregles.bsp_core.api.BspTransfer.placeBackTimedOut(server, now + 49L * 3_600_000L);
        h.assertTrue(!ledger.has(id), "without a database a due departure is simply forgotten");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void tank_passes_on_the_powers_its_plasma_carries_until_it_is_used_up(GameTestHelper h) {
        buildTank(h, TANK, 3, 3, 3, Set.of(TANK.offset(1, 2, 1)), null);
        h.succeedWhen(() -> {
            TankPartBlockEntity master = entity(h, TANK, TankPartBlockEntity.class);
            h.assertTrue(master.isMaster(), "formed");
            int oc = TotemUpgrades.Buff.OVERCLOCK.ordinal(), out = TotemUpgrades.Buff.OUTPUT.ordinal();
            int[] offered = new int[TotemUpgrades.Buff.values().length];
            offered[oc] = 3;
            offered[out] = 2;
            master.drain(master.stored());
            h.assertTrue(master.add(1000, offered) == 1000, "a thousand mB with Overclock III and Output II went in");
            h.assertTrue(master.offered()[oc] == 3 && master.offered()[out] == 2 && master.buffedMb(oc) == 1000, "the tank now offers what fed it");
            TankPortBlockEntity port = entity(h, TANK.offset(1, 2, 1), TankPortBlockEntity.class);
            h.assertTrue(port.offered()[oc] == 3, "a port giving out offers it too, totem or no totem");
            h.assertTrue(master.drain(500) == 500 && master.buffedMb(oc) == 500, "draining takes a proportional share of the buffed plasma: " + master.buffedMb(oc));
            h.assertTrue(master.add(500, null) == 500 && master.buffedMb(oc) == 500 && master.offered()[oc] == 3, "plain plasma dilutes it but the level stays while any remains");
            master.drain(1000);
            h.assertTrue(master.buffedMb(oc) == 0 && master.offered()[oc] == 0 && master.offered()[out] == 0, "used up: nothing more is passed on");
            master.add(200, offered);
            var tag = master.saveWithoutMetadata();
            h.assertTrue(tag.getLongArray("BuffMb")[oc] == 200 && tag.getIntArray("BuffLevel")[oc] == 3, "the buffed amount and level are saved with the tank");
            master.drain(master.stored());
        });
    }

    @GameTest(template = EMPTY)
    public void api_lists_placed_totems_near_a_spot_and_the_steal_radius(GameTestHelper h) {
        var server = server(h);
        UUID erin = UUID.randomUUID();
        BlockPos pos = new BlockPos(4, 1, 4);
        h.setBlock(pos, com.mrgregles.bsp_core.registry.ModBlocks.SHATTER_TOTEM.get().defaultBlockState());
        entity(h, pos, com.mrgregles.bsp_core.totem.ShatterTotemBlockEntity.class).setOwner(new com.mrgregles.bsp_core.totem.TotemOwner(erin, "Erin"));
        var here = net.minecraft.core.GlobalPos.of(h.getLevel().dimension(), h.absolutePos(pos));
        h.assertTrue(com.mrgregles.bsp_core.api.BspTotems.allPlaced(server).stream().anyMatch(p -> p.owner().equals(erin) && p.where().equals(here)), "every placed totem is listed with its owner");
        h.assertTrue(com.mrgregles.bsp_core.api.BspTotems.placedNear(h.getLevel(), h.absolutePos(pos.offset(2, 0, 0)), 3).stream().anyMatch(p -> p.owner().equals(erin)), "found within three blocks");
        h.assertTrue(com.mrgregles.bsp_core.api.BspTotems.placedNear(h.getLevel(), h.absolutePos(pos.offset(2, 0, 0)), 1).stream().noneMatch(p -> p.owner().equals(erin)), "not within one");
        h.assertTrue(com.mrgregles.bsp_core.api.BspTotems.isTotem(h.getBlockState(pos)) && !com.mrgregles.bsp_core.api.BspTotems.isTotem(Blocks.STONE.defaultBlockState()), "a totem state is known as one");
        h.assertTrue(com.mrgregles.bsp_core.api.BspTotems.thiefAt(h.getLevel(), h.absolutePos(pos)).isEmpty(), "no steal is running");
        h.assertTrue(com.mrgregles.bsp_core.api.BspTotems.stealRadius() > 0, "the steal radius is published");
        h.assertTrue(com.mrgregles.bsp_core.api.BspTotems.stealsAnywhere(server).stream().noneMatch(s -> s.pos().equals(h.absolutePos(pos))), "no steal is listed for the totem");
        h.assertTrue(com.mrgregles.bsp_core.api.BspTotems.stealsAnywhere(server, erin).isEmpty(), "no steal is listed for the owner");
        h.setBlock(pos, Blocks.AIR);
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void land_office_data_travels_and_says_when_region_guard_is_missing(GameTestHelper h) {
        var plots = java.util.List.of(
                new com.mrgregles.bsp_core.compat.regionguard.RegionGuardClaims.Plot("shop1", "Harbour Row 3", 10, 10, 29, 29, 4000, 0, 0, 0, com.mrgregles.bsp_core.compat.regionguard.RegionGuardClaims.Plot.FOR_SALE, ""),
                new com.mrgregles.bsp_core.compat.regionguard.RegionGuardClaims.Plot("field", "Common Field", -40, -40, 40, 40, 0, 12, 10, 40, com.mrgregles.bsp_core.compat.regionguard.RegionGuardClaims.Plot.OPEN, ""),
                new com.mrgregles.bsp_core.compat.regionguard.RegionGuardClaims.Plot("sam1", "Sam's place", 50, 50, 69, 69, 0, 0, 0, 0, com.mrgregles.bsp_core.compat.regionguard.RegionGuardClaims.Plot.OTHER, "Sam"));
        var packet = new com.mrgregles.bsp_core.network.LandOfficeDataPacket(plots, 5250, true, true, new int[]{0, 0, 19, 19}, "You can afford it.", true);
        var buf = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        com.mrgregles.bsp_core.network.LandOfficeDataPacket.encode(packet, buf);
        var back = com.mrgregles.bsp_core.network.LandOfficeDataPacket.decode(buf);
        h.assertTrue(back.plots().size() == 3 && back.plots().get(0).name().equals("Harbour Row 3") && back.plots().get(0).price() == 4000 && back.plots().get(1).costPerBlock() == 12
                && back.plots().get(2).kind() == com.mrgregles.bsp_core.compat.regionguard.RegionGuardClaims.Plot.OTHER && back.plots().get(2).owner().equals("Sam"), "listings travel whole, another player's claim with its owner");
        h.assertTrue(back.balance() == 5250 && back.selection() != null && back.selection()[2] == 19 && back.message().equals("You can afford it.") && back.ok(), "balance, outline and message travel");
        h.assertTrue(back.plots().get(1).contains(new int[]{0, 0, 19, 19}) && !back.plots().get(0).contains(new int[]{0, 0, 19, 19}), "an outline knows which plot holds it");
        h.assertTrue(back.plots().get(0).containsXZ(15, 15) && !back.plots().get(0).containsXZ(30, 15), "a click finds a plot");
        BlockPos office = new BlockPos(2, 1, 2);
        h.setBlock(office, com.mrgregles.bsp_core.registry.ModBlocks.LAND_OFFICE.get().defaultBlockState());
        var be = entity(h, office, com.mrgregles.bsp_core.land.LandOfficeBlockEntity.class);
        h.assertTrue(!be.inUse(), "nobody at a fresh office");
        be.userOpened();
        be.userOpened();
        be.userClosed();
        h.assertTrue(be.inUse(), "two at it, one left: still in use");
        be.userClosed();
        h.assertTrue(!be.inUse(), "the last one left");
        h.setBlock(office, Blocks.AIR);
        if (!com.mrgregles.bsp_core.compat.regionguard.RegionGuardClaims.present()) {
            h.assertTrue(com.mrgregles.bsp_core.compat.regionguard.RegionGuardClaims.listings(h.getLevel(), UUID.randomUUID(), BlockPos.ZERO).isEmpty(), "no Region Guard, no listings");
            h.assertTrue(com.mrgregles.bsp_core.compat.regionguard.RegionGuardClaims.selection(null) == null, "and no outline");
            var r = com.mrgregles.bsp_core.compat.regionguard.RegionGuardClaims.quotePlot(null, "shop1");
            h.assertTrue(!r.ok() && r.message().contains("not installed"), "and a plain answer why: " + r.message());
        }
        h.succeed();
    }

    // ------------------------------------------------------------------ plasma between worlds

    /** The seven frames of a ring whose intake at {@code intake} faces north: right is east. */
    private static List<BlockPos> ringFrames(BlockPos intake) {
        List<BlockPos> out = new ArrayList<>();
        for (int[] c : new int[][]{{-1, 0}, {1, 0}, {-1, 1}, {1, 1}, {-1, 2}, {0, 2}, {1, 2}}) {
            out.add(intake.east(c[0]).above(c[1]));
        }
        return out;
    }

    @GameTest(template = EMPTY, timeoutTicks = 1100)
    public void accelerator_ring_forms_when_seven_frames_stand_round_an_empty_middle(GameTestHelper h) {
        BlockPos intake = new BlockPos(4, 1, 4), hole = intake.above();
        h.setBlock(intake, ModBlocks.ACCELERATOR_INTAKE.get().defaultBlockState().setValue(com.mrgregles.bsp_core.link.AcceleratorIntakeBlock.FACING, net.minecraft.core.Direction.NORTH));
        for (BlockPos p : ringFrames(intake)) {
            h.setBlock(p, ModBlocks.ACCELERATOR_FRAME.get());
        }
        h.setBlock(hole, Blocks.STONE); // the middle must be empty: with a block there the ring stays unformed
        afterTicking(h, 45, () -> {
            var be = entity(h, intake, com.mrgregles.bsp_core.link.AcceleratorBlockEntity.class);
            h.assertTrue(!be.isFormed(), "not formed while the middle is blocked");
            h.assertTrue(be.hole().equals(h.absolutePos(hole)), "the controller knows where the middle is");
            h.setBlock(hole, Blocks.AIR);
            afterTicking(h, 60, () -> {
                h.assertTrue(be.isFormed(), "formed once the middle is clear");
                h.assertBlockProperty(intake, com.mrgregles.bsp_core.machine.StructurePartBlock.FORMED, true);
                for (BlockPos p : ringFrames(intake)) {
                    h.assertBlockProperty(p, com.mrgregles.bsp_core.machine.StructurePartBlock.FORMED, true);
                    h.assertTrue(h.absolutePos(intake).equals(entity(h, p, com.mrgregles.bsp_core.link.LinkPartBlockEntity.class).controller()), "every frame knows the intake");
                }
                h.assertTrue(be.missingFrames().isEmpty(), "nothing missing");
                BlockPos corner = intake.east().above(2);
                h.setBlock(corner, Blocks.AIR);
                afterTicking(h, 3, () -> {
                    h.assertTrue(!be.isFormed(), "a broken frame un-forms the ring at once");
                    h.assertBlockProperty(intake, com.mrgregles.bsp_core.machine.StructurePartBlock.FORMED, false);
                    h.assertBlockProperty(intake.west(), com.mrgregles.bsp_core.machine.StructurePartBlock.FORMED, false);
                    h.assertTrue(entity(h, intake.west(), com.mrgregles.bsp_core.link.LinkPartBlockEntity.class).controller() == null, "the frames are freed");
                    h.assertTrue(be.missingFrames().size() == 1 && be.missingFrames().get(0).equals(h.absolutePos(corner)), "the missing frame is named");
                    h.setBlock(corner, ModBlocks.ACCELERATOR_FRAME.get());
                    afterTicking(h, 60, () -> {
                        h.assertTrue(be.isFormed(), "whole again");
                        h.setBlock(intake, Blocks.AIR);
                        afterTicking(h, 3, () -> {
                            h.assertBlockProperty(intake.west(), com.mrgregles.bsp_core.machine.StructurePartBlock.FORMED, false);
                            h.assertTrue(entity(h, intake.west(), com.mrgregles.bsp_core.link.LinkPartBlockEntity.class).controller() == null, "breaking the intake frees the frames");
                            h.succeed();
                        });
                    });
                });
            });
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = 1000)
    public void decelerator_forms_from_a_core_with_a_port_behind_it(GameTestHelper h) {
        BlockPos core = new BlockPos(8, 1, 8), behind = core.south(), inFront = core.north();
        h.setBlock(core, ModBlocks.DECELERATOR_CORE.get().defaultBlockState().setValue(com.mrgregles.bsp_core.link.DeceleratorCoreBlock.FACING, net.minecraft.core.Direction.NORTH));
        h.setBlock(inFront, ModBlocks.DECELERATOR_PORT.get()); // in front of the core, not behind it: does not count
        afterTicking(h, 45, () -> {
            var be = entity(h, core, com.mrgregles.bsp_core.link.DeceleratorBlockEntity.class);
            h.assertTrue(!be.isFormed(), "a port in front does not form it");
            h.assertTrue(be.portPos().equals(h.absolutePos(behind)), "the port belongs behind the core");
            h.setBlock(behind, ModBlocks.DECELERATOR_PORT.get());
            afterTicking(h, 60, () -> {
                h.assertTrue(be.isFormed(), "formed with the port behind");
                h.assertBlockProperty(core, com.mrgregles.bsp_core.machine.StructurePartBlock.FORMED, true);
                h.assertBlockProperty(behind, com.mrgregles.bsp_core.machine.StructurePartBlock.FORMED, true);
                h.assertBlockProperty(inFront, com.mrgregles.bsp_core.machine.StructurePartBlock.FORMED, false);
                h.assertTrue(h.absolutePos(core).equals(entity(h, behind, com.mrgregles.bsp_core.link.LinkPartBlockEntity.class).controller()), "the port knows its core");
                h.setBlock(behind, Blocks.AIR);
                afterTicking(h, 3, () -> {
                    h.assertTrue(!be.isFormed(), "breaking the port un-forms it at once");
                    h.assertBlockProperty(core, com.mrgregles.bsp_core.machine.StructurePartBlock.FORMED, false);
                    h.setBlock(behind, ModBlocks.DECELERATOR_PORT.get());
                    afterTicking(h, 60, () -> {
                        h.assertTrue(be.isFormed(), "whole again");
                        h.setBlock(core, Blocks.AIR);
                        afterTicking(h, 3, () -> {
                            h.assertBlockProperty(behind, com.mrgregles.bsp_core.machine.StructurePartBlock.FORMED, false);
                            h.assertTrue(entity(h, behind, com.mrgregles.bsp_core.link.LinkPartBlockEntity.class).controller() == null, "breaking the core frees the port");
                            h.succeed();
                        });
                    });
                });
            });
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = 900)
    public void link_cards_bind_decelerators_to_an_accelerator_within_its_link_limit(GameTestHelper h) {
        BlockPos intake = new BlockPos(3, 1, 3);
        h.setBlock(intake, ModBlocks.ACCELERATOR_INTAKE.get().defaultBlockState().setValue(com.mrgregles.bsp_core.link.AcceleratorIntakeBlock.FACING, net.minecraft.core.Direction.NORTH));
        List<com.mrgregles.bsp_core.link.DeceleratorBlockEntity> cores = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            BlockPos core = new BlockPos(10, 1, 3 + i * 3);
            h.setBlock(core, ModBlocks.DECELERATOR_CORE.get().defaultBlockState().setValue(com.mrgregles.bsp_core.link.DeceleratorCoreBlock.FACING, net.minecraft.core.Direction.NORTH));
            h.setBlock(core.south(), ModBlocks.DECELERATOR_PORT.get());
            cores.add(entity(h, core, com.mrgregles.bsp_core.link.DeceleratorBlockEntity.class));
        }
        var a = entity(h, intake, com.mrgregles.bsp_core.link.AcceleratorBlockEntity.class);
        // writing a card through the block: a mock player right-clicks the intake with a blank card
        var player = h.makeMockPlayer();
        ItemStack hand = new ItemStack(com.mrgregles.bsp_core.registry.ModItems.LINK_CARD.get());
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, hand);
        BlockPos abs = h.absolutePos(intake);
        h.getBlockState(intake).use(h.getLevel(), player, net.minecraft.world.InteractionHand.MAIN_HAND,
                new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(abs), net.minecraft.core.Direction.NORTH, abs, false));
        ItemStack card = player.getItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND);
        h.assertTrue(com.mrgregles.bsp_core.link.LinkCardItem.isWritten(card), "the card in hand is written");
        h.assertTrue(a.here().equals(com.mrgregles.bsp_core.link.LinkCardItem.target(card)), "it names this intake in this world");
        h.assertTrue(com.mrgregles.bsp_core.link.LinkCardItem.target(new ItemStack(com.mrgregles.bsp_core.registry.ModItems.LINK_CARD.get())) == null, "a blank card names nothing");
        // one link without expanders
        ItemStack cards = card.copyWithCount(5);
        h.assertTrue(cores.get(0).plug(new ItemStack(com.mrgregles.bsp_core.registry.ModItems.LINK_CARD.get())) == com.mrgregles.bsp_core.link.Links.Plug.BLANK, "a blank card is refused");
        h.assertTrue(cores.get(0).plug(cards) == com.mrgregles.bsp_core.link.Links.Plug.LINKED && cards.getCount() == 4, "the first core links and takes one card");
        h.assertTrue(cores.get(0).isLinked() && a.links().size() == 1 && a.hasLink(cores.get(0).here()), "the accelerator lists the core");
        h.assertTrue(cores.get(0).plug(cards) == com.mrgregles.bsp_core.link.Links.Plug.ALREADY, "a linked core takes no second card");
        h.assertTrue(cores.get(1).plug(cards) == com.mrgregles.bsp_core.link.Links.Plug.FULL && cards.getCount() == 4 && !cores.get(1).isLinked(), "the second core finds no free link");
        // expanders raise the limit to three
        h.assertTrue(a.fitExpander() && a.maxLinks() == 2, "one expander: two links");
        h.assertTrue(cores.get(1).plug(cards) == com.mrgregles.bsp_core.link.Links.Plug.LINKED && a.links().size() == 2, "the second core links now");
        h.assertTrue(cores.get(2).plug(cards) == com.mrgregles.bsp_core.link.Links.Plug.FULL, "the third waits");
        h.assertTrue(a.fitExpander() && a.maxLinks() == 3 && !a.fitExpander(), "two expanders at most");
        h.assertTrue(cores.get(2).plug(cards) == com.mrgregles.bsp_core.link.Links.Plug.LINKED && a.links().size() == 3, "three links");
        h.assertTrue(cores.get(3).plug(cards) == com.mrgregles.bsp_core.link.Links.Plug.FULL && cards.getCount() == 2, "no fourth");
        h.assertTrue(!a.takeExpander(), "an expander whose link is in use cannot be taken out");
        // unlinking frees the slot and returns the card; breaking a core does the same
        ItemStack back = cores.get(1).unplug();
        h.assertTrue(com.mrgregles.bsp_core.link.LinkCardItem.isWritten(back) && !cores.get(1).isLinked() && a.links().size() == 2, "the card comes back and the slot is free");
        h.assertTrue(cores.get(3).plug(cards) == com.mrgregles.bsp_core.link.Links.Plug.LINKED && a.links().size() == 3, "the fourth core takes the free slot");
        h.setBlock(new BlockPos(10, 1, 12), Blocks.AIR);
        afterTicking(h, 2, () -> {
            h.assertTrue(a.links().size() == 2 && !a.hasLink(cores.get(3).here()), "a broken core is forgotten");
            h.assertTrue(a.takeExpander() && a.maxLinks() == 2, "with a slot free an expander comes out");
            var saved = a.saveWithoutMetadata();
            h.assertTrue(saved.getList("Links", net.minecraft.nbt.Tag.TAG_COMPOUND).size() == 2 && saved.getInt("Expanders") == 1, "links and expanders are saved");
            h.assertTrue(com.mrgregles.bsp_core.link.LinkCardItem.isWritten(ItemStack.of(cores.get(0).saveWithoutMetadata().getCompound("Card"))), "a core saves its card");
            h.succeed();
        });
    }

    /** A fed, formed accelerator: Output 3 totem on an extractor at {@code start}, interface and an Illyrium cable east of it, the intake east of that facing east (the ring stands north to south). */
    private static com.mrgregles.bsp_core.link.AcceleratorBlockEntity fedAccelerator(GameTestHelper h, BlockPos start, ShatterTotemBlockEntity[] totemOut) {
        roof(h);
        ShatterTotemBlockEntity totem = totemOnExtractor(h, start, 3);
        if (totemOut != null) {
            totemOut[0] = totem;
        }
        h.setBlock(start.east(), ModBlocks.PLASMA_INTERFACE.get());
        h.setBlock(start.east(2), cable(TotemCableBlock.Kind.ILLYRIUM));
        BlockPos intake = start.east(3);
        h.setBlock(intake, ModBlocks.ACCELERATOR_INTAKE.get().defaultBlockState().setValue(com.mrgregles.bsp_core.link.AcceleratorIntakeBlock.FACING, net.minecraft.core.Direction.EAST));
        for (int[] c : new int[][]{{-1, 0}, {1, 0}, {-1, 1}, {1, 1}, {-1, 2}, {0, 2}, {1, 2}}) {
            h.setBlock(intake.relative(net.minecraft.core.Direction.SOUTH, c[0]).above(c[1]), ModBlocks.ACCELERATOR_FRAME.get());
        }
        var a = entity(h, intake, com.mrgregles.bsp_core.link.AcceleratorBlockEntity.class);
        a.energy().fill(com.mrgregles.bsp_core.link.LinkEnergy.capacity());
        return a;
    }

    /**
     * A barrier roof over the test's ground (x and z 0 to 15, at y 8). The GameTest world is generated terrain, and where the batch
     * puts a test, its cleared space can open into an underground water pocket above it: the water falls in and washes a cable away
     * (it broke the accelerator's feed whenever one more test moved the grid). The roof keeps the build dry.
     */
    private static void roof(GameTestHelper h) {
        for (int x = 0; x <= 15; x++) {
            for (int z = 0; z <= 15; z++) {
                h.setBlock(new BlockPos(x, 8, z), Blocks.BARRIER);
            }
        }
    }

    /** A decelerator (core facing north, port behind it) in {@code level} at {@code pos}, with a full RF pool and a card for {@code a}. */
    private static com.mrgregles.bsp_core.link.DeceleratorBlockEntity linkedDecelerator(GameTestHelper h, ServerLevel level, BlockPos pos, com.mrgregles.bsp_core.link.AcceleratorBlockEntity a) {
        // the test world persists between runs: a core left by a failed run would still hold its card
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
        level.setBlock(pos.south(), Blocks.AIR.defaultBlockState(), 3);
        level.setBlock(pos, ModBlocks.DECELERATOR_CORE.get().defaultBlockState().setValue(com.mrgregles.bsp_core.link.DeceleratorCoreBlock.FACING, net.minecraft.core.Direction.NORTH), 3);
        level.setBlock(pos.south(), ModBlocks.DECELERATOR_PORT.get().defaultBlockState(), 3);
        var core = (com.mrgregles.bsp_core.link.DeceleratorBlockEntity) level.getBlockEntity(pos);
        h.assertTrue(core != null, "a core stands at " + pos);
        core.energy().fill(com.mrgregles.bsp_core.link.LinkEnergy.capacity());
        ItemStack card = new ItemStack(com.mrgregles.bsp_core.registry.ModItems.LINK_CARD.get());
        com.mrgregles.bsp_core.link.LinkCardItem.write(card, a.here());
        var r = core.plug(card);
        h.assertTrue(r == com.mrgregles.bsp_core.link.Links.Plug.LINKED, "linked: " + r);
        return core;
    }

    @GameTest(template = EMPTY, timeoutTicks = 1800)
    public void accelerator_sends_plasma_to_the_nether_with_its_powers_when_both_ends_have_rf(GameTestHelper h) {
        var server = server(h);
        ShatterTotemBlockEntity[] totem = new ShatterTotemBlockEntity[1];
        BlockPos start = new BlockPos(1, 1, 3);
        var a = fedAccelerator(h, start, totem);
        totem[0].setUpgradeLevel(TotemUpgrades.Buff.OVERCLOCK, 2);
        totem[0].setUpgradeLevel(TotemUpgrades.Buff.ANCHOR, 1);
        ServerLevel nether = server.getLevel(net.minecraft.world.level.Level.NETHER);
        h.assertTrue(nether != null, "the server has a Nether");
        BlockPos far = new BlockPos(1000, 100, 1000);
        nether.setChunkForced(far.getX() >> 4, far.getZ() >> 4, true);
        var core = linkedDecelerator(h, nether, far, a);
        int oc = TotemUpgrades.Buff.OVERCLOCK.ordinal(), cap = com.mrgregles.bsp_core.link.LinkEnergy.capacity();
        Runnable cleanUp = () -> {
            nether.setBlock(far, Blocks.AIR.defaultBlockState(), 3);
            nether.setBlock(far.south(), Blocks.AIR.defaultBlockState(), 3);
            nether.setChunkForced(far.getX() >> 4, far.getZ() >> 4, false);
        };
        // polled, not timed from the test's start: a test late in a big batch may wait 250 ticks or more before its chunk ticks
        pollThen(h, 700, () -> a.isFormed() && a.inRate() > 0 && core.isFormed() && core.store().stored() > 0
                && a.report(core.here()).state() == com.mrgregles.bsp_core.link.Links.State.DELIVERING, () -> {
            h.assertTrue(a.isFormed(), "ring formed");
            h.assertTrue(a.inRate() > 0, "plasma arrives at the intake");
            h.assertTrue(core.isFormed(), "the Nether core is formed in its forced chunk");
            h.assertTrue(core.store().stored() > 0, "plasma arrived in the Nether: " + core.store().stored());
            h.assertTrue(core.store().offered()[oc] == 2, "Overclock II crossed with it");
            var totemAt = net.minecraft.core.GlobalPos.of(h.getLevel().dimension(), h.absolutePos(start.above()));
            h.assertTrue(core.anchorTotem() != null && totemAt.equals(core.anchorTotem().totem()), "the anchor totem is named with its world: " + core.anchorTotem());
            h.assertTrue(core.anchorTotem().owner().equals(totem[0].getOwner().get().uuid()) && core.anchorTotem().editors().contains(totem[0].getOwner().get().uuid()),
                    "with its owner and editors: " + core.anchorTotem());
            h.assertTrue(core.access().users.contains(totem[0].getOwner().get().uuid()), "the totem's access list came along");
            var report = a.report(core.here());
            h.assertTrue(report.state() == com.mrgregles.bsp_core.link.Links.State.DELIVERING && report.rate() > 0, "the link reports delivering: " + report);
            h.assertTrue(a.outRate() > 0 && a.energy().getEnergyStored() < cap && core.energy().getEnergyStored() < cap, "both ends paid RF");
            h.assertTrue(!a.mayLink(h.makeMockPlayer()), "a stranger may not write a card at a fed intake");
            long before = core.store().stored();
            core.energy().fill(0);
            afterTicking(h, 45, () -> {
                h.assertTrue(a.report(core.here()).state() == com.mrgregles.bsp_core.link.Links.State.NO_RF_THERE, "no RF there stops the hop: " + a.report(core.here()));
                h.assertTrue(core.store().stored() == before, "nothing more arrived");
                core.energy().fill(cap);
                a.energy().fill(0);
                afterTicking(h, 45, () -> {
                    h.assertTrue(a.report(core.here()).state() == com.mrgregles.bsp_core.link.Links.State.NO_RF_HERE, "no RF here stops it too: " + a.report(core.here()));
                    h.assertTrue(core.store().stored() == before, "still nothing more");
                    cleanUp.run();
                    h.succeed();
                });
            });
        }, () -> {
            cleanUp.run();
            h.fail("the link did not start delivering: ring " + a.isFormed() + ", intake " + a.inRate() + ", core " + core.isFormed() + " " + core.store().stored() + ", " + a.report(core.here()));
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = 1100)
    public void accelerator_shares_its_flow_equally_between_live_links(GameTestHelper h) {
        var a = fedAccelerator(h, new BlockPos(1, 1, 3), null);
        h.assertTrue(a.fitExpander(), "two links");
        var core1 = linkedDecelerator(h, h.getLevel(), h.absolutePos(new BlockPos(9, 1, 1)), a);
        var core2 = linkedDecelerator(h, h.getLevel(), h.absolutePos(new BlockPos(9, 1, 6)), a);
        afterTicking(h, 100, () -> {
            long s1 = core1.store().stored(), s2 = core2.store().stored();
            h.assertTrue(s1 > 0 && s2 > 0, "both received: " + s1 + " and " + s2);
            h.assertTrue(Math.abs(s1 - s2) <= Math.max(s1, s2) / 5, "about equal shares: " + s1 + " and " + s2);
            core2.energy().fill(0);
            afterTicking(h, 45, () -> {
                long before = core1.store().stored();
                afterTicking(h, 20, () -> {
                    long gained = core1.store().stored() - before;
                    h.assertTrue(a.report(core2.here()).state() == com.mrgregles.bsp_core.link.Links.State.NO_RF_THERE, "the unpowered link sleeps");
                    h.assertTrue(gained >= 9_000 && gained <= 11_000, "the whole flow (500 mB/t) goes to the other link now: " + gained);
                    h.assertTrue(a.report(core1.here()).rate() >= 450, "and its rate says so: " + a.report(core1.here()));
                    h.succeed();
                });
            });
        });
    }

    /** A level-33 hold for one chunk in a test: loaded, not ticking, and not loading the chunks beside it. */
    private static final net.minecraft.server.level.TicketType<net.minecraft.world.level.ChunkPos> TEST_HOLD =
            net.minecraft.server.level.TicketType.create("bsp_core_test_hold", java.util.Comparator.comparingLong(net.minecraft.world.level.ChunkPos::toLong));

    /**
     * A plasma run never loads a chunk. In the Nether, far from anything: an interface in a force-loaded chunk (standing in for a
     * totem's), 67 cables east through two chunks it keeps loaded, one chunk nothing holds, and a chunk held loaded but not ticking
     * (standing in for a projector's Anchor) with the last cables and a Projector Base. Walked once while everything is loaded, the
     * middle chunk is let go; for more than the 600 ticks the old full cable check took, it is never loaded again and the base stays
     * on the run (walked through the run memory). Rebuilt from a tag without its run memory (a block saved before the memory existed),
     * the interface walks once with loading and finds the base; the chunk goes again. Rebuilt from its saved tag, as after a restart, it
     * finds the base without loading the chunk; cutting the cable beside the base (in its loaded chunk) takes the base off the run.
     * With that cable back, a cable in the chunk nobody holds is taken out between two walks (loaded, changed and let go again, as if
     * no network had been running): the next walk, which never sees the chunk loaded, does not walk it from memory and the base goes.
     */
    @GameTest(template = EMPTY, timeoutTicks = 4000)
    public void a_plasma_run_through_an_unloaded_chunk_is_walked_from_memory_and_never_loads_it(GameTestHelper h) {
        var server = server(h);
        ServerLevel nether = server.getLevel(net.minecraft.world.level.Level.NETHER);
        BlockPos iface = new BlockPos(6002, 100, 6008), base = new BlockPos(6070, 100, 6008), cut = base.west();
        int cz = iface.getZ() >> 4, home = iface.getX() >> 4, gap = 378, end = base.getX() >> 4; // chunks 375, 378, 379
        var endChunk = new net.minecraft.world.level.ChunkPos(end, cz);
        nether.setChunkForced(home, cz, true);
        nether.setChunkForced(gap, cz, true); // the run is built and walked with everything loaded, as a player would build it
        nether.getChunkSource().addRegionTicket(TEST_HOLD, endChunk, 0, endChunk);
        // stone all round the run first: the Nether there is whatever the world made, and lava (a basalt delta) washes cables away
        for (int x = iface.getX() - 1; x <= base.getX() + 1; x++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dy != 0 || dz != 0 || x < iface.getX() || x > base.getX()) {
                        nether.setBlock(new BlockPos(x, 100 + dy, 6008 + dz), Blocks.STONE.defaultBlockState(), 3);
                    }
                }
            }
        }
        nether.setBlock(iface, ModBlocks.PLASMA_INTERFACE.get().defaultBlockState(), 3);
        for (int x = iface.getX() + 1; x < base.getX(); x++) {
            nether.setBlock(new BlockPos(x, 100, 6008), cable(TotemCableBlock.Kind.CHARGED_ILLYRIUM).defaultBlockState(), 3);
        }
        nether.setBlock(base, ModBlocks.PROJECTOR_BASE.get().defaultBlockState(), 3);
        java.util.function.Supplier<com.mrgregles.bsp_core.plasma.PlasmaInterfaceBlockEntity> be = () ->
                nether.getBlockEntity(iface) instanceof com.mrgregles.bsp_core.plasma.PlasmaInterfaceBlockEntity i ? i : null;
        java.util.function.BooleanSupplier onRun = () -> be.get() != null && be.get().network().view(nether).blocks().stream()
                .anyMatch(e -> e.kind() == com.mrgregles.bsp_core.network.InterfaceViewPacket.RECEIVER && e.pos().equals(base));
        Runnable cleanUp = () -> {
            nether.setChunkForced(gap, cz, true);
            for (int x = iface.getX(); x <= base.getX(); x++) {
                nether.setBlock(new BlockPos(x, 100, 6008), Blocks.AIR.defaultBlockState(), 3);
            }
            nether.setChunkForced(gap, cz, false);
            nether.setChunkForced(home, cz, false);
            nether.getChunkSource().removeRegionTicket(TEST_HOLD, endChunk, 0, endChunk);
        };
        boolean[] watching = {false}, loadedAgain = {false};
        h.onEachTick(() -> {
            if (watching[0] && nether.getChunkSource().getChunkNow(gap, cz) != null) {
                loadedAgain[0] = true;
            }
        });
        Runnable hidden = () -> {
            nether.setBlock(cut, cable(TotemCableBlock.Kind.CHARGED_ILLYRIUM).defaultBlockState(), 3);
            pollThen(h, 100, onRun, () -> pollThen(h, 40, () -> nether.getGameTime() % 20 == 5, () -> {
                nether.setChunkForced(gap, cz, true);
                nether.setBlock(new BlockPos(6055, 100, 6008), Blocks.AIR.defaultBlockState(), 3);
                nether.setChunkForced(gap, cz, false);
                h.runAfterDelay(5, () -> {
                    if (nether.getChunkSource().getChunkNow(gap, cz) != null) {
                        cleanUp.run();
                        h.fail("the changed chunk goes again well before the next walk");
                    }
                    loadedAgain[0] = false;
                    watching[0] = true;
                    pollThen(h, 60, () -> !onRun.getAsBoolean(), () -> {
                        boolean again = loadedAgain[0];
                        watching[0] = false;
                        cleanUp.run();
                        h.assertFalse(again, "the walk that drops the base never loads the changed chunk");
                        h.succeed();
                    }, () -> {
                        cleanUp.run();
                        h.fail("a run changed where no walk saw it is not walked from memory");
                    });
                });
            }, () -> {
                cleanUp.run();
                h.fail("the game time reaches the middle of a second");
            }), () -> {
                cleanUp.run();
                h.fail("the cable put back beside the base brings the base back on the run");
            });
        };
        Runnable cutIt = () -> {
            // beside the base, in its loaded chunk, far enough in that the neighbour shape updates (which read one block past the
            // cable that changes) stay in it
            nether.setBlock(cut, Blocks.AIR.defaultBlockState(), 3);
            pollThen(h, 100, () -> !onRun.getAsBoolean(), () -> {
                boolean again = loadedAgain[0];
                watching[0] = false;
                if (again) {
                    cleanUp.run();
                    h.fail("the chunk nothing holds is never loaded by the run");
                }
                hidden.run();
            }, () -> {
                cleanUp.run();
                h.fail("a cable cut in a loaded chunk past the unloaded one takes the base off the run");
            });
        };
        Runnable restart = () -> {
            var tag = be.get().saveWithoutMetadata();
            nether.setBlock(iface, Blocks.AIR.defaultBlockState(), 3);
            nether.setBlock(iface, ModBlocks.PLASMA_INTERFACE.get().defaultBlockState(), 3);
            be.get().load(tag); // as the block comes back from disk
            pollThen(h, 100, onRun, cutIt, () -> {
                cleanUp.run();
                h.fail("rebuilt from its saved tag, the interface finds the base through the remembered run");
            });
        };
        Runnable legacy = () -> {
            var tag = be.get().saveWithoutMetadata();
            tag.remove("Run"); // as a block saved before the run memory existed
            nether.setBlock(iface, Blocks.AIR.defaultBlockState(), 3);
            nether.setBlock(iface, ModBlocks.PLASMA_INTERFACE.get().defaultBlockState(), 3);
            be.get().load(tag);
            pollThen(h, 100, () -> onRun.getAsBoolean() && be.get().network().remembered() >= 68, () -> pollThen(h, 700,
                    () -> nether.getChunkSource().getChunkNow(gap, cz) == null, () -> {
                        loadedAgain[0] = false; // the one loading walk may load it; from here on nothing does
                        restart.run();
                    }, () -> {
                        cleanUp.run();
                        h.fail("after the one loading walk the chunk nothing holds goes again");
                    }), () -> {
                cleanUp.run();
                h.fail("a block saved before the run memory walks once with loading and finds the base: " + be.get().network().remembered());
            });
        };
        Runnable watch = () -> {
            watching[0] = true;
            h.runAfterDelay(700, () -> {
                if (loadedAgain[0] || !onRun.getAsBoolean()) {
                    boolean again = loadedAgain[0];
                    cleanUp.run();
                    h.assertFalse(again, "the chunk nothing holds is never loaded by the run (the old full check loaded it within 600 ticks)");
                    h.fail("the base stays on the run through the remembered chunk");
                }
                legacy.run();
            });
        };
        Runnable letGo = () -> {
            h.assertTrue(be.get().network().remembered() >= 68, "the walk remembers the interface and the run: " + be.get().network().remembered());
            nether.setChunkForced(gap, cz, false);
            pollThen(h, 700, () -> nether.getChunkSource().getChunkNow(gap, cz) == null, watch, () -> {
                cleanUp.run();
                h.fail("the middle chunk unloads once nothing holds it");
            });
        };
        pollThen(h, 600, onRun, letGo, () -> {
            cleanUp.run();
            h.fail("with everything loaded the interface finds the base 68 blocks away");
        });
    }

    /**
     * A far side that nothing keeps ticking sleeps, and the accelerator never loads it: its chunk stays unloaded through more than a
     * minute of hops (the old once-a-minute wake fired at the first hop and again 1200 ticks later), no WAKE ticket is put on it, and
     * {@code /bsp links} lists the accelerator with the far chunk asleep.
     */
    @GameTest(template = EMPTY, timeoutTicks = 3600)
    public void accelerator_never_loads_a_sleeping_far_side(GameTestHelper h) {
        var server = server(h);
        var a = fedAccelerator(h, new BlockPos(1, 1, 3), null);
        ServerLevel nether = server.getLevel(net.minecraft.world.level.Level.NETHER);
        BlockPos far = new BlockPos(-4200, 100, 4200); // a spot no other test uses: tests in a batch run side by side in one Nether
        int cx = far.getX() >> 4, cz = far.getZ() >> 4;
        nether.setChunkForced(cx, cz, true); // placed in a loaded, ticking chunk, as a player would place it
        var core = linkedDecelerator(h, nether, far, a);
        net.minecraft.core.GlobalPos coreAt = core.here();
        Runnable cleanUp = () -> {
            nether.setChunkForced(cx, cz, true);
            nether.setBlock(far, Blocks.AIR.defaultBlockState(), 3);
            nether.setBlock(far.south(), Blocks.AIR.defaultBlockState(), 3);
            nether.setChunkForced(cx, cz, false);
        };
        boolean[] watching = {false}, loadedAgain = {false};
        h.onEachTick(() -> {
            if (watching[0] && nether.getChunkSource().getChunkNow(cx, cz) != null) {
                loadedAgain[0] = true;
            }
        });
        Runnable watch = () -> {
            watching[0] = true;
            h.runAfterDelay(1300, () -> {
                watching[0] = false;
                String state = a.report(coreAt).state().toString(), far1 = com.mrgregles.bsp_core.link.LinkCommands.farState(server, a, coreAt);
                List<String> lines = com.mrgregles.bsp_core.link.LinkCommands.lines(server);
                BlockPos ap = a.getBlockPos();
                boolean listed = lines.stream().anyMatch(l -> l.contains(ap.getX() + " " + ap.getY() + " " + ap.getZ()))
                        && lines.stream().anyMatch(l -> l.contains("minecraft:the_nether chunk [" + cx + ", " + cz + "]") && l.contains("asleep (not loaded)"));
                cleanUp.run();
                h.assertFalse(loadedAgain[0], "a sleeping far chunk is never loaded by the accelerator");
                h.assertTrue(state.equals("ASLEEP"), "the link reports its far side asleep: " + state);
                h.assertTrue(far1.equals("asleep (not loaded)"), "the listing says the far chunk sleeps unloaded: " + far1);
                h.assertTrue(listed, "/bsp links lists the accelerator and its Nether far side: " + lines);
                h.succeed();
            });
        };
        Runnable sleep = () -> {
            nether.setChunkForced(cx, cz, false); // the core ticks; now nothing keeps its chunk loaded
            // vanilla drops unloaded chunks only while the tick has time to spare, so a busy batch may take a while
            pollThen(h, 1500, () -> nether.getChunkSource().getChunkNow(cx, cz) == null
                            && a.report(coreAt).state() == com.mrgregles.bsp_core.link.Links.State.ASLEEP, watch, () -> {
                String state = a.report(coreAt).state().toString();
                cleanUp.run();
                h.fail("a far side whose chunk nothing keeps unloads and sleeps: " + state);
            });
        };
        pollThen(h, 300, core::isFormed, sleep, () -> {
            cleanUp.run();
            h.fail("the Nether core forms in its force-loaded chunk");
        });
    }

    /**
     * The WAKE key with {@code plasma.linkWake}: off (the default) it wakes nothing; on, it puts the WAKE ticket on a sleeping far
     * chunk whose world runs machines (here a force-loaded chunk elsewhere in the Nether), the core there ticks and receives and the
     * link delivers; a second press within the minute wakes nothing.
     *
     * <p>A block entity ticks only once its chunk's entities have loaded, which happens off the server thread in real time, and the
     * WAKE ticket lasts 100 ticks: well under a second on the GameTest server, which runs ticks flat out. So the sleeping chunk is kept
     * in memory (loaded but not ticking, which the link still reports as asleep) and woken once its entities are loaded: the test
     * proves the wake, not the disk.
     */
    @GameTest(template = EMPTY, timeoutTicks = 1400)
    public void accelerator_wake_key_wakes_only_where_allowed(GameTestHelper h) {
        var server = server(h);
        var a = fedAccelerator(h, new BlockPos(1, 1, 3), null);
        ServerLevel nether = server.getLevel(net.minecraft.world.level.Level.NETHER);
        BlockPos far = new BlockPos(2000, 100, 2000);
        int cx = far.getX() >> 4, cz = far.getZ() >> 4, rx = cx + 20, rz = cz + 20;
        long chunk = net.minecraft.world.level.ChunkPos.asLong(far);
        nether.setChunkForced(cx, cz, true);
        var core = linkedDecelerator(h, nether, far, a);
        Runnable cleanUp = () -> {
            com.mrgregles.bsp_core.BSPConfig.LINK_WAKE.set(false);
            nether.setChunkForced(rx, rz, false);
            nether.setChunkForced(cx, cz, false);
            nether.setBlock(far, Blocks.AIR.defaultBlockState(), 3);
            nether.setBlock(far.south(), Blocks.AIR.defaultBlockState(), 3);
        };
        Runnable wake = () -> {
            long before = core.store().stored(); // it formed and received while forced; the wake must bring more
            com.mrgregles.bsp_core.BSPConfig.LINK_WAKE.set(false); // the config file autosaves: never trust what a killed run left in it
            var off = a.wakeNow();
            if (off.result() != com.mrgregles.bsp_core.link.AcceleratorBlockEntity.Wake.Result.OFF) {
                cleanUp.run();
                h.fail("with plasma.linkWake off the WAKE key wakes nothing: " + off);
                return;
            }
            com.mrgregles.bsp_core.BSPConfig.LINK_WAKE.set(true);
            nether.setChunkForced(rx, rz, true); // something holds a chunk in the Nether, so its machines run
            var on = a.wakeNow();
            if (on.result() != com.mrgregles.bsp_core.link.AcceleratorBlockEntity.Wake.Result.ASKED || on.woken() != 1) {
                cleanUp.run();
                h.fail("with plasma.linkWake on the WAKE key asks the one sleeping far side to load: " + on);
                return;
            }
            pollThen(h, 160, () -> {
                var woken = nether.getBlockEntity(far) instanceof com.mrgregles.bsp_core.link.DeceleratorBlockEntity d ? d : null;
                return woken != null && woken.isFormed() && woken.store().stored() > before && nether.getChunkSource().isPositionTicking(chunk)
                        && a.report(core.here()).state() == com.mrgregles.bsp_core.link.Links.State.DELIVERING;
            }, () -> {
                var again = a.wakeNow();
                cleanUp.run();
                h.assertTrue(again.result() == com.mrgregles.bsp_core.link.AcceleratorBlockEntity.Wake.Result.TOO_SOON, "a second press within the minute wakes nothing: " + again);
                h.succeed();
            }, () -> {
                var woken = nether.getBlockEntity(far) instanceof com.mrgregles.bsp_core.link.DeceleratorBlockEntity d ? d : null;
                String why = (woken == null ? "gone" : woken.isFormed() + " " + woken.store().stored() + " (was " + before + ")") + " ticking "
                        + nether.getChunkSource().isPositionTicking(chunk) + " " + a.report(core.here());
                cleanUp.run();
                h.fail("the woken far side formed, received and the link delivers while the wake ticket holds: " + why);
            });
        };
        Runnable sleep = () -> {
            nether.setChunkForced(cx, cz, false); // the core ticks; now nothing keeps its chunk ticking
            pollThen(h, 700, () -> {
                nether.getChunk(far); // test only: kept in memory but not ticking, so the wake needs no trip to the disk
                return a.report(core.here()).state() == com.mrgregles.bsp_core.link.Links.State.ASLEEP && nether.areEntitiesLoaded(chunk);
            }, wake, () -> {
                String state = a.report(core.here()).state().toString();
                cleanUp.run();
                h.fail("a far side that nothing keeps ticking falls asleep: " + state);
            });
        };
        pollThen(h, 300, core::isFormed, sleep, () -> {
            cleanUp.run();
            h.fail("the Nether core forms in its force-loaded chunk");
        });
    }

    /**
     * Runs {@code then} {@code ticks} ticks after the test's own area ticks blocks and entities. The GameTest server runs ticks flat
     * out, so a few hundred ticks can pass in a second while chunks still load; {@code GameTestInfoMixin} holds every test back until
     * its area ticks, so this is normally a plain delay, and the check stays to name the failure if the area is not ticking.
     */
    private static void afterTicking(GameTestHelper h, int ticks, Runnable then) {
        List<BlockPos> corners = List.of(h.absolutePos(new BlockPos(0, 1, 0)), h.absolutePos(new BlockPos(23, 1, 0)),
                h.absolutePos(new BlockPos(0, 1, 23)), h.absolutePos(new BlockPos(23, 1, 23)));
        pollThen(h, 700, () -> corners.stream().allMatch(c -> h.getLevel().shouldTickBlocksAt(net.minecraft.world.level.ChunkPos.asLong(c.getX() >> 4, c.getZ() >> 4))
                        && h.getLevel().isPositionEntityTicking(c)),
                () -> h.runAfterDelay(ticks, then), () -> h.fail("the test's area never started ticking"));
    }

    /** Runs {@code then} on the first tick {@code ok} holds, checking once a tick for up to {@code ticks}; {@code fail} after that. */
    private static void pollThen(GameTestHelper h, int ticks, java.util.function.BooleanSupplier ok, Runnable then, Runnable fail) {
        if (ok.getAsBoolean()) {
            then.run();
        } else if (ticks <= 0) {
            fail.run();
        } else {
            h.runAfterDelay(1, () -> pollThen(h, ticks - 1, ok, then, fail));
        }
    }

    @GameTest(template = EMPTY, timeoutTicks = 1200)
    public void nether_projector_keeps_its_chunk_loaded_from_an_overworld_totem_through_a_link(GameTestHelper h) {
        var server = server(h);
        ShatterTotemBlockEntity[] totem = new ShatterTotemBlockEntity[1];
        BlockPos start = new BlockPos(1, 1, 3);
        var a = fedAccelerator(h, start, totem);
        totem[0].setOwner(new TotemOwner(UUID.randomUUID(), "Anchorite")); // its owner's only totem, so it is the main one with the full Anchor allowance
        totem[0].setUpgradeLevel(TotemUpgrades.Buff.ANCHOR, 2); // three chunks: its own and two to spare for projectors
        ServerLevel nether = server.getLevel(net.minecraft.world.level.Level.NETHER);
        BlockPos far = new BlockPos(3000, 100, 3000), basePos = far.south(3), projPos = basePos.above();
        nether.setChunkForced(far.getX() >> 4, far.getZ() >> 4, true);
        for (int i = 0; i <= 4; i++) { // the world persists between runs
            nether.setBlock(far.south(i).above(), Blocks.AIR.defaultBlockState(), 3);
            nether.setBlock(far.south(i), Blocks.AIR.defaultBlockState(), 3);
        }
        var core = linkedDecelerator(h, nether, far, a);
        nether.setBlock(far.south(2), cable(TotemCableBlock.Kind.ILLYRIUM).defaultBlockState(), 3); // out of the port's back face
        nether.setBlock(basePos, ModBlocks.PROJECTOR_BASE.get().defaultBlockState(), 3);
        nether.setBlock(projPos, ModBlocks.TOTEM_PROJECTOR.get().defaultBlockState(), 3);
        var base = (com.mrgregles.bsp_core.plasma.ProjectorBaseBlockEntity) nether.getBlockEntity(basePos);
        var projector = (com.mrgregles.bsp_core.projector.TotemProjectorBlockEntity) nether.getBlockEntity(projPos);
        var totemAt = net.minecraft.core.GlobalPos.of(h.getLevel().dimension(), h.absolutePos(start.above()));
        var projAt = net.minecraft.core.GlobalPos.of(nether.dimension(), projPos);
        Runnable cleanUp = () -> {
            for (int i = 0; i <= 4; i++) {
                nether.setBlock(far.south(i).above(), Blocks.AIR.defaultBlockState(), 3);
                nether.setBlock(far.south(i), Blocks.AIR.defaultBlockState(), 3);
            }
            nether.setChunkForced(far.getX() >> 4, far.getZ() >> 4, false);
        };
        afterTicking(h, 120, () -> {
            var portBe = nether.getBlockEntity(far.south());
            h.assertTrue(core.outRate() > 0, "the port sends the plasma on into its cable: out " + core.outRate() + ", stored " + core.store().stored() + ", formed " + core.isFormed()
                    + ", in " + core.inRate() + ", port " + (portBe == null ? "none" : portBe.getClass().getSimpleName() + " controller " + ((com.mrgregles.bsp_core.link.LinkPartBlockEntity) portBe).controller())
                    + ", base tank " + base.tank() + ", link " + a.report(core.here()));
            h.assertTrue(base.tank() > 0, "the Projector Base fills");
            h.assertTrue(base.anchorTotem() != null && totemAt.equals(base.anchorTotem().totem()), "the base names the Overworld totem with its world: " + base.anchorTotem());
            h.assertTrue(base.offered()[TotemUpgrades.Buff.ANCHOR.ordinal()] == 2, "Anchor II is offered in the Nether");
            int anchorIndex = java.util.Arrays.asList(com.mrgregles.bsp_core.projector.TotemProjectorBlockEntity.SENDABLE).indexOf(TotemUpgrades.Buff.ANCHOR);
            projector.toggle(anchorIndex); // the player picks Anchor on the projector
            afterTicking(h, 60, () -> {
                var ledger = com.mrgregles.bsp_core.chunk.ChunkLedger.get(server);
                var entry = ledger.projectors.get(projAt);
                h.assertTrue(entry != null && entry.on && totemAt.equals(entry.totem), "the ledger lists the Nether projector under the Overworld totem: " + (entry == null ? "none" : entry.totem + " on=" + entry.on));
                h.assertTrue(!entry.chunks.isEmpty(), "and it holds its own chunk");
                cleanUp.run();
                h.succeed();
            });
        });
    }

    // ------------------------------------------------------------------ Anchor rights across joined runs

    private static int[] anchorOffer(int level) {
        int[] o = new int[TotemUpgrades.Buff.values().length];
        o[TotemUpgrades.Buff.ANCHOR.ordinal()] = level;
        return o;
    }

    private static com.mrgregles.bsp_core.plasma.PlasmaAccess editorsOf(UUID... ids) {
        var a = new com.mrgregles.bsp_core.plasma.PlasmaAccess();
        for (UUID id : ids) {
            a.editors.add(id);
            a.users.add(id);
        }
        return a;
    }

    @GameTest(template = EMPTY, timeoutTicks = 1200)
    public void an_interface_group_with_another_owners_totem_holds_no_chunks_under_the_anchor(GameTestHelper h) {
        UUID anchorite = UUID.randomUUID(), other = UUID.randomUUID();
        BlockPos e1 = new BlockPos(1, 1, 1), iface = e1.east(), e2 = iface.east(), basePos = iface.south(3), projPos = basePos.above();
        h.setBlock(e1, ModBlocks.PLASMA_EXTRACTOR.get());
        h.setBlock(e1.above(), ModBlocks.SHATTER_TOTEM.get());
        ShatterTotemBlockEntity mine = entity(h, e1.above(), ShatterTotemBlockEntity.class);
        mine.setOwner(new TotemOwner(anchorite, "Anchorite"));
        mine.setUpgradeLevel(TotemUpgrades.Buff.OUTPUT, 3);
        mine.setUpgradeLevel(TotemUpgrades.Buff.ANCHOR, 1);
        h.setBlock(e2, ModBlocks.PLASMA_EXTRACTOR.get());
        h.setBlock(e2.above(), ModBlocks.SHATTER_TOTEM.get());
        ShatterTotemBlockEntity theirs = entity(h, e2.above(), ShatterTotemBlockEntity.class);
        theirs.setOwner(new TotemOwner(other, "Other"));
        theirs.setUpgradeLevel(TotemUpgrades.Buff.OUTPUT, 3);
        h.setBlock(iface, ModBlocks.PLASMA_INTERFACE.get());
        h.setBlock(iface.south(), cable(TotemCableBlock.Kind.ILLYRIUM));
        h.setBlock(iface.south(2), cable(TotemCableBlock.Kind.ILLYRIUM));
        h.setBlock(basePos, ModBlocks.PROJECTOR_BASE.get());
        h.setBlock(projPos, ModBlocks.TOTEM_PROJECTOR.get());
        var totemAt = net.minecraft.core.GlobalPos.of(h.getLevel().dimension(), h.absolutePos(e1.above()));
        var projAt = net.minecraft.core.GlobalPos.of(h.getLevel().dimension(), h.absolutePos(projPos));
        int anchorIndex = java.util.Arrays.asList(com.mrgregles.bsp_core.projector.TotemProjectorBlockEntity.SENDABLE).indexOf(TotemUpgrades.Buff.ANCHOR);
        int[] step = {0}, waited = {0};
        h.onEachTick(() -> {
            var base = entity(h, basePos, com.mrgregles.bsp_core.plasma.ProjectorBaseBlockEntity.class);
            var projector = entity(h, projPos, com.mrgregles.bsp_core.projector.TotemProjectorBlockEntity.class);
            var entry = com.mrgregles.bsp_core.chunk.ChunkLedger.get(h.getLevel().getServer()).projectors.get(projAt);
            switch (step[0]) {
                case 0 -> {
                    var a = base.anchorTotem();
                    if (a != null && base.access().editors.contains(anchorite) && base.access().editors.contains(other) && projector.offered(anchorIndex) > 0) {
                        h.assertTrue(totemAt.equals(a.totem()) && a.owner().equals(anchorite), "the Anchor is the Anchorite's totem: " + a);
                        h.assertTrue(a.editors().contains(anchorite) && !a.editors().contains(other), "with that totem's editors only: " + a.editors());
                        projector.toggle(anchorIndex, anchorite); // the Anchorite, who may edit the projector, receives Anchor
                        step[0] = 1;
                    }
                }
                case 1 -> {
                    // several projector seconds after Anchor is chosen, so the chunk ledger has been asked
                    if (projector.isActive() && projector.chosenLevel(TotemUpgrades.Buff.ANCHOR) > 0 && ++waited[0] > 60) {
                        h.assertTrue(projector.anchorOutsiders(), "the CHUNKS tab says someone outside the totem may change the projector");
                        h.assertTrue(entry == null || !entry.on, "and no chunks are held under the Anchorite's totem");
                        h.setBlock(e2, Blocks.AIR); // the other owner's plasma stops joining the run
                        step[0] = 2;
                    }
                }
                case 2 -> {
                    if (entry != null && entry.on) {
                        h.assertTrue(totemAt.equals(entry.totem), "fed by the Anchorite alone, the projector holds chunks under that totem: " + entry.totem);
                        h.assertTrue(!projector.anchorOutsiders() && !projector.anchorStale(), "and the tab no longer warns");
                        com.mrgregles.bsp_core.chunk.ChunkLoading.projectorRemoved(h.getLevel(), h.absolutePos(projPos));
                        step[0] = 3;
                        h.succeed();
                    }
                }
                default -> { }
            }
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = 400)
    public void an_accelerator_joins_only_the_runs_feeding_it_now_and_keeps_the_covering_anchor(GameTestHelper h) {
        UUID owner = UUID.randomUUID(), friend = UUID.randomUUID(), late = UUID.randomUUID();
        BlockPos intake = new BlockPos(3, 1, 3);
        h.setBlock(intake, ModBlocks.ACCELERATOR_INTAKE.get().defaultBlockState().setValue(com.mrgregles.bsp_core.link.AcceleratorIntakeBlock.FACING, net.minecraft.core.Direction.NORTH));
        var a = entity(h, intake, com.mrgregles.bsp_core.link.AcceleratorBlockEntity.class);
        var dim = h.getLevel().dimension();
        var ownerA = new com.mrgregles.bsp_core.plasma.Anchor(net.minecraft.core.GlobalPos.of(dim, h.absolutePos(new BlockPos(0, 1, 0))), owner, Set.of(owner, friend));
        var friendA = new com.mrgregles.bsp_core.plasma.Anchor(net.minecraft.core.GlobalPos.of(dim, h.absolutePos(new BlockPos(1, 1, 0))), friend, Set.of(friend));
        BlockPos m1 = h.absolutePos(new BlockPos(0, 1, 5)), m2 = h.absolutePos(new BlockPos(1, 1, 5)), m3 = h.absolutePos(new BlockPos(2, 1, 5));
        a.feed(m1, anchorOffer(2), 0, 50, 1_000, editorsOf(owner), ownerA, null);
        a.feed(m2, anchorOffer(3), 0, 50, 1_000, editorsOf(friend), friendA, null);
        h.assertTrue(a.access().editors.containsAll(Set.of(owner, friend)), "two runs feeding: both are editors");
        h.assertTrue(ownerA.equals(a.anchorTotem()), "the Anchor whose editors are everyone feeding stays: " + a.anchorTotem());
        a.feed(m3, anchorOffer(0), 0, 50, 1_000, editorsOf(late), null, null);
        int[] ticks = {0};
        h.onEachTick(() -> {
            if (ticks[0]++ < 50) {
                a.feed(m1, anchorOffer(2), 0, 50, 100, editorsOf(owner), ownerA, null); // only the owner's run feeds from now on
                return;
            }
            if (ticks[0] == 52) {
                h.assertTrue(a.fedLately() && a.access().editors.equals(Set.of(owner)), "a second later only the run feeding it now counts: " + a.access().editors);
                h.assertTrue(ownerA.equals(a.anchorTotem()), "and its Anchor: " + a.anchorTotem());
                a.store().drain(Long.MAX_VALUE);
                a.feed(m1, anchorOffer(0), 0, 50, 100, editorsOf(owner), null, null);
                h.assertTrue(a.anchorTotem() == null, "once no stored plasma carries Anchor, no Anchor goes on: " + a.anchorTotem());
                net.minecraft.nbt.CompoundTag tag = a.saveWithoutMetadata();
                h.assertTrue(!tag.contains("AnchorDim"), "nothing to save");
                a.feed(m1, anchorOffer(2), 0, 50, 100, editorsOf(owner), ownerA, null);
                h.assertTrue(ownerA.equals(com.mrgregles.bsp_core.plasma.Anchor.load(a.saveWithoutMetadata(), "Anchor")), "saved with owner and editors");
                h.assertTrue(!a.getUpdateTag().contains("AnchorDim") && !a.getUpdateTag().contains("AnchorEditors"), "and kept on the server");
                h.succeed();
            }
        });
    }

    @GameTest(template = EMPTY)
    public void a_decelerator_drops_its_anchor_with_its_anchor_plasma(GameTestHelper h) {
        UUID owner = UUID.randomUUID();
        BlockPos corePos = new BlockPos(3, 1, 3);
        h.setBlock(corePos, ModBlocks.DECELERATOR_CORE.get());
        var core = entity(h, corePos, com.mrgregles.bsp_core.link.DeceleratorBlockEntity.class);
        var dim = h.getLevel().dimension();
        var from = net.minecraft.core.GlobalPos.of(dim, h.absolutePos(new BlockPos(0, 1, 5)));
        var anchor = new com.mrgregles.bsp_core.plasma.Anchor(net.minecraft.core.GlobalPos.of(dim, h.absolutePos(new BlockPos(0, 1, 0))), owner, Set.of(owner));
        core.receive(1_000, anchorOffer(2), editorsOf(owner), anchor, from);
        h.assertTrue(anchor.equals(core.anchorTotem()), "the Anchor arrives with its owner and editors");
        core.receive(1_000, anchorOffer(0), editorsOf(owner), null, from);
        h.assertTrue(anchor.equals(core.anchorTotem()), "kept while stored plasma still carries Anchor");
        h.assertTrue(anchor.equals(com.mrgregles.bsp_core.plasma.Anchor.load(core.saveWithoutMetadata(), "Anchor")) && !core.getUpdateTag().contains("AnchorDim"),
                "saved on the server, never sent to clients");
        core.store().drain(Long.MAX_VALUE);
        h.assertTrue(core.anchorTotem() == null, "the Anchor plasma is gone: so is the Anchor");
        core.receive(1_000, anchorOffer(0), editorsOf(owner), null, from);
        h.assertTrue(core.anchorTotem() == null, "plain plasma does not bring it back");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void a_projector_base_joining_two_runs_picks_the_anchor_that_covers_both(GameTestHelper h) {
        UUID owner = UUID.randomUUID(), friend = UUID.randomUUID();
        BlockPos basePos = new BlockPos(3, 1, 3);
        h.setBlock(basePos, ModBlocks.PROJECTOR_BASE.get());
        var base = entity(h, basePos, com.mrgregles.bsp_core.plasma.ProjectorBaseBlockEntity.class);
        var dim = h.getLevel().dimension();
        var shared = new com.mrgregles.bsp_core.plasma.Anchor(net.minecraft.core.GlobalPos.of(dim, h.absolutePos(new BlockPos(0, 1, 0))), owner, Set.of(owner, friend));
        var narrow = new com.mrgregles.bsp_core.plasma.Anchor(net.minecraft.core.GlobalPos.of(dim, h.absolutePos(new BlockPos(1, 1, 0))), friend, Set.of(friend));
        BlockPos m1 = h.absolutePos(new BlockPos(0, 1, 5)), m2 = h.absolutePos(new BlockPos(1, 1, 5));
        base.feed(m2, anchorOffer(3), 0, 50, 100, editorsOf(friend), narrow, null);
        base.feed(m1, anchorOffer(2), 0, 50, 100, editorsOf(owner), shared, null);
        h.assertTrue(base.access().editors.containsAll(Set.of(owner, friend)), "both runs' editors are joined");
        h.assertTrue(shared.equals(base.anchorTotem()), "the Anchor whose editors cover both runs is picked over a higher one: " + base.anchorTotem());
        base.feed(m2, anchorOffer(3), 0, 50, 100, editorsOf(friend), narrow, null);
        h.assertTrue(shared.equals(base.anchorTotem()), "whichever run fed last");
        var mineOnly = new com.mrgregles.bsp_core.plasma.Anchor(shared.totem(), owner, Set.of(owner));
        base.feed(m1, anchorOffer(2), 0, 50, 100, editorsOf(owner), mineOnly, null);
        h.assertTrue(narrow.equals(base.anchorTotem()), "with none covering both, the highest Anchor is passed on (and the projector holds no chunks): " + base.anchorTotem());
        h.assertTrue(narrow.equals(com.mrgregles.bsp_core.plasma.Anchor.load(base.saveWithoutMetadata(), "Totem")), "saved with owner and editors");
        h.succeed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 1500)
    public void a_projector_holds_chunks_only_under_a_fresh_anchor_whose_editors_cover_it(GameTestHelper h) {
        UUID owner = UUID.randomUUID(), outsider = UUID.randomUUID(), thief = UUID.randomUUID();
        BlockPos projPos = new BlockPos(3, 1, 3);
        h.setBlock(projPos, ModBlocks.TOTEM_PROJECTOR.get());
        var server = h.getLevel().getServer();
        var dim = h.getLevel().dimension();
        var totem = net.minecraft.core.GlobalPos.of(dim, h.absolutePos(new BlockPos(0, 1, 0)));
        var projAt = net.minecraft.core.GlobalPos.of(dim, h.absolutePos(projPos));
        var good = new com.mrgregles.bsp_core.plasma.Anchor(totem, owner, Set.of(owner));
        var theirs = new com.mrgregles.bsp_core.plasma.Anchor(net.minecraft.core.GlobalPos.of(dim, h.absolutePos(new BlockPos(1, 1, 0))), thief, Set.of(thief));
        var legacy = new com.mrgregles.bsp_core.plasma.Anchor(totem, null, Set.of()); // as loaded from a save made before owners travelled
        int anchorIndex = java.util.Arrays.asList(com.mrgregles.bsp_core.projector.TotemProjectorBlockEntity.SENDABLE).indexOf(TotemUpgrades.Buff.ANCHOR);
        var ledger = com.mrgregles.bsp_core.chunk.ChunkLedger.get(server);
        var stolen = new com.mrgregles.bsp_core.chunk.ChunkLedger.Totem();
        stolen.owner = thief;
        ledger.totems.remove(totem); // the world persists between runs: nothing left from a failed one
        ledger.projectors.remove(projAt);
        Object[] feed = {editorsOf(owner), good};
        int[] step = {0}, waited = {0};
        Runnable cleanUp = () -> {
            ledger.totems.remove(totem);
            com.mrgregles.bsp_core.chunk.ChunkLoading.projectorRemoved(h.getLevel(), h.absolutePos(projPos));
        };
        Runnable next = () -> {
            step[0]++;
            waited[0] = 0;
        };
        h.onEachTick(() -> {
            if (step[0] >= 9) {
                return;
            }
            if (step[0] == 6) {
                ledger.totems.put(totem, stolen); // put back every tick: the ledger prunes totems no one placed
            }
            var p = entity(h, projPos, com.mrgregles.bsp_core.projector.TotemProjectorBlockEntity.class);
            p.feed(h.absolutePos(projPos.below()), anchorOffer(2), 0, p.need(), (com.mrgregles.bsp_core.plasma.PlasmaAccess) feed[0], (com.mrgregles.bsp_core.plasma.Anchor) feed[1]);
            p.power(true);
            var entry = ledger.projectors.get(projAt);
            boolean on = entry != null && entry.on && totem.equals(entry.totem), off = !on && ++waited[0] > 45;
            switch (step[0]) {
                case 0 -> {
                    if (p.offered(anchorIndex) > 0) {
                        p.toggle(anchorIndex, owner); // the owner chooses Anchor
                        next.run();
                    }
                }
                case 1 -> { // the totem's own people run it: chunks are held
                    if (on) {
                        h.assertTrue(!p.anchorOutsiders() && !p.anchorStale(), "no warning while it holds chunks");
                        feed[0] = editorsOf(owner, outsider);
                        next.run();
                    }
                }
                case 2 -> { // someone outside the totem's editors may now change the projector
                    if (off) {
                        h.assertTrue(p.anchorOutsiders(), "an outsider among the projector's editors: the tab says so");
                        feed[0] = editorsOf(thief);
                        feed[1] = theirs;
                        next.run();
                    }
                }
                case 3 -> { // the run is switched to another player's plasma alone, Anchor still chosen by the owner
                    var e = ledger.projectors.get(projAt);
                    h.assertTrue(e == null || !e.on, "no chunks under the other player's totem for a choice they did not make");
                    if (off) {
                        h.assertTrue(p.anchorRechoose(), "who chose Anchor is not one of that totem's editors: it must be chosen again: " + p.anchorWhy());
                        feed[0] = editorsOf(owner);
                        feed[1] = good;
                        next.run();
                    }
                }
                case 4 -> {
                    if (on) {
                        next.run();
                    }
                }
                case 5 -> {
                    ledger.totems.put(totem, stolen); // the totem changes hands; the plasma still names the owner it came from
                    next.run();
                }
                case 6 -> {
                    if (off) {
                        h.assertTrue(p.anchorStale(), "changed hands: the tab says the Anchor must come fresh");
                        ledger.totems.remove(totem);
                        next.run();
                    }
                }
                case 7 -> {
                    if (on) {
                        feed[1] = legacy;
                        next.run();
                    }
                }
                case 8 -> {
                    if (off) {
                        h.assertTrue(p.anchorStale(), "an Anchor knowing nobody: the tab says it must come fresh");
                        var saved = com.mrgregles.bsp_core.plasma.Anchor.load(p.saveWithoutMetadata(), "Totem");
                        h.assertTrue(saved != null && totem.equals(saved.totem()) && !saved.known(), "an Anchor saved without owner and editors loads knowing nobody");
                        h.assertTrue(p.saveWithoutMetadata().hasUUID("AnchorBy"), "who chose Anchor is saved");
                        feed[1] = good;
                        next.run();
                        cleanUp.run();
                        h.succeed();
                    }
                }
                default -> { }
            }
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = 900)
    public void a_stranger_choosing_anchor_on_a_projector_nobody_owns_holds_no_chunks(GameTestHelper h) {
        UUID owner = UUID.randomUUID(), stranger = UUID.randomUUID();
        BlockPos projPos = new BlockPos(3, 1, 3);
        h.setBlock(projPos, ModBlocks.TOTEM_PROJECTOR.get());
        var dim = h.getLevel().dimension();
        var totem = net.minecraft.core.GlobalPos.of(dim, h.absolutePos(new BlockPos(0, 1, 0)));
        var projAt = net.minecraft.core.GlobalPos.of(dim, h.absolutePos(projPos));
        var good = new com.mrgregles.bsp_core.plasma.Anchor(totem, owner, Set.of(owner));
        var ledger = com.mrgregles.bsp_core.chunk.ChunkLedger.get(h.getLevel().getServer());
        ledger.totems.remove(totem);
        ledger.projectors.remove(projAt);
        int anchorIndex = java.util.Arrays.asList(com.mrgregles.bsp_core.projector.TotemProjectorBlockEntity.SENDABLE).indexOf(TotemUpgrades.Buff.ANCHOR);
        Object[] feed = {new com.mrgregles.bsp_core.plasma.PlasmaAccess()}; // a run that knows nobody: anyone may change the projector
        int[] step = {0}, waited = {0};
        h.onEachTick(() -> {
            if (step[0] >= 3) {
                return;
            }
            var p = entity(h, projPos, com.mrgregles.bsp_core.projector.TotemProjectorBlockEntity.class);
            p.feed(h.absolutePos(projPos.below()), anchorOffer(2), 0, p.need(), (com.mrgregles.bsp_core.plasma.PlasmaAccess) feed[0], good);
            p.power(true);
            var entry = ledger.projectors.get(projAt);
            h.assertTrue(entry == null || !entry.on, "never any chunks for the stranger's choice");
            switch (step[0]) {
                case 0 -> {
                    if (p.offered(anchorIndex) > 0) {
                        h.assertTrue(p.mayEdit(h.makeMockPlayer()), "nobody known: anyone may change it");
                        p.toggle(anchorIndex, stranger, false); // a stranger, not an admin, chooses Anchor
                        step[0] = 1;
                    }
                }
                case 1 -> {
                    if (++waited[0] > 45) {
                        h.assertTrue(p.anchorOutsiders(), "a projector anyone may change holds no one's chunks");
                        feed[0] = editorsOf(owner); // the owner's own run comes back
                        waited[0] = 0;
                        step[0] = 2;
                    }
                }
                case 2 -> {
                    if (++waited[0] > 45) {
                        h.assertTrue(p.anchorRechoose(), "the stranger's choice stays theirs: the owner must choose Anchor again");
                        step[0] = 3;
                        com.mrgregles.bsp_core.chunk.ChunkLoading.projectorRemoved(h.getLevel(), h.absolutePos(projPos));
                        h.succeed();
                    }
                }
                default -> { }
            }
        });
    }

    @GameTest(template = EMPTY)
    public void an_anchor_holds_only_for_editors_its_loaded_totem_still_has(GameTestHelper h) {
        UUID owner = UUID.randomUUID(), removed = UUID.randomUUID(), thief = UUID.randomUUID();
        BlockPos at = new BlockPos(2, 1, 2);
        h.setBlock(at, ModBlocks.SHATTER_TOTEM.get());
        ShatterTotemBlockEntity totem = entity(h, at, ShatterTotemBlockEntity.class);
        totem.setOwner(new TotemOwner(owner, "Owner"));
        var server = h.getLevel().getServer();
        var pos = net.minecraft.core.GlobalPos.of(h.getLevel().dimension(), h.absolutePos(at));
        var a = new com.mrgregles.bsp_core.plasma.Anchor(pos, owner, Set.of(owner, removed)); // the plasma left while "removed" was still a friend
        h.assertTrue(a.hold(server, Set.of(owner)) == com.mrgregles.bsp_core.plasma.Anchor.Hold.HOLDS, "the owner: holds");
        h.assertTrue(a.hold(server, Set.of(owner, removed)) == com.mrgregles.bsp_core.plasma.Anchor.Hold.OUTSIDERS,
                "a friend the loaded totem no longer has: not held, though the plasma still lists them");
        var away = new com.mrgregles.bsp_core.plasma.Anchor(net.minecraft.core.GlobalPos.of(h.getLevel().dimension(), h.absolutePos(at.east(3))), owner, Set.of(owner, removed));
        h.assertTrue(away.hold(server, Set.of(owner, removed)) == com.mrgregles.bsp_core.plasma.Anchor.Hold.HOLDS, "no totem to read there: the editors the plasma carries decide");
        totem.setOwner(new TotemOwner(thief, "Thief"));
        h.assertTrue(a.hold(server, Set.of(owner)) == com.mrgregles.bsp_core.plasma.Anchor.Hold.STALE, "the totem changed hands: stale: " + a.hold(server, Set.of(owner)));
        h.setBlock(at, Blocks.AIR);
        h.succeed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 900)
    public void accelerator_view_travels_whole_and_unlink_drops_the_card_at_the_far_end(GameTestHelper h) {
        BlockPos intake = new BlockPos(3, 1, 3), corePos = new BlockPos(10, 1, 3);
        h.setBlock(intake, ModBlocks.ACCELERATOR_INTAKE.get().defaultBlockState().setValue(com.mrgregles.bsp_core.link.AcceleratorIntakeBlock.FACING, net.minecraft.core.Direction.NORTH));
        var a = entity(h, intake, com.mrgregles.bsp_core.link.AcceleratorBlockEntity.class);
        h.assertTrue(a.fitExpander(), "an expander");
        var core = linkedDecelerator(h, h.getLevel(), h.absolutePos(corePos), a);
        core.energy().fill(0); // no RF there: the link reports it
        afterTicking(h, 45, () -> {
            var view = a.view();
            var buf = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
            com.mrgregles.bsp_core.network.LinkViewPacket.encode(view, buf);
            var back = com.mrgregles.bsp_core.network.LinkViewPacket.decode(buf);
            h.assertTrue(back.pos().equals(h.absolutePos(intake)) && back.world().equals(h.getLevel().dimension().location().toString()), "position and world travel");
            h.assertTrue(!back.formed() && back.maxLinks() == 2 && back.expanders() == 1 && back.energyCap() == com.mrgregles.bsp_core.link.LinkEnergy.capacity(), "ring state, links and RF travel: " + back);
            h.assertTrue(back.links().size() == 1 && back.links().get(0).pos().equals(h.absolutePos(corePos)) && back.links().get(0).world().equals(back.world()), "the link travels with its world and position");
            h.assertTrue(back.links().get(0).state() == com.mrgregles.bsp_core.link.Links.State.NO_RF_THERE.ordinal(), "and its state: " + com.mrgregles.bsp_core.link.Links.State.values()[back.links().get(0).state()]);
            a.unlink(0);
            h.assertTrue(a.links().isEmpty() && !core.isLinked(), "unlink from the accelerator's side takes the card out of the core");
            h.assertItemEntityPresent(com.mrgregles.bsp_core.registry.ModItems.LINK_CARD.get(), corePos, 2.0);
            h.assertTrue(a.view().links().isEmpty(), "the view follows");
            h.succeed();
        });
    }

    @GameTest(template = EMPTY)
    public void transfer_keeps_the_totem_in_transit_and_trusts_the_instance_that_arrives(GameTestHelper h) {
        var server = server(h);
        var ledger = com.mrgregles.bsp_core.data.TotemLedger.get(server);
        var player = h.makeMockPlayer();
        UUID who = player.getUUID();
        var totem = new ItemStack(com.mrgregles.bsp_core.registry.ModItems.SHATTER_TOTEM.get());
        new com.mrgregles.bsp_core.totem.TotemOwner(who, "Erin").applyTo(totem);
        com.mrgregles.bsp_core.totem.TotemIdentity.ensure(totem);
        UUID id = com.mrgregles.bsp_core.totem.TotemIdentity.id(totem), instance = com.mrgregles.bsp_core.totem.TotemIdentity.instance(totem);
        long now = server.overworld().getGameTime();
        ledger.seen(id, instance, who, com.mrgregles.bsp_core.data.TotemLedger.HELD, totem.getTag(), now);
        player.getInventory().setItem(0, totem);
        h.assertTrue(com.mrgregles.bsp_core.api.BspTransfer.beginTransfer(player) == 1, "the totem is taken for the transfer");
        var s = ledger.sighting(id);
        h.assertTrue(s != null && s.where() == com.mrgregles.bsp_core.data.TotemLedger.IN_TRANSIT && s.instance().equals(instance), "the ledger marks it in transit, same instance: " + s);
        h.assertFalse(ledger.lostHeld(now + 10_000, 60).contains(id), "a totem in transit is never lost, however long the proxy takes"); // its own: the ledger is shared by every test
        h.assertTrue(com.mrgregles.bsp_core.api.BspTransfer.endTransfer(player), "the teleport is cancelled");
        s = ledger.sighting(id);
        h.assertTrue(s != null && s.where() == com.mrgregles.bsp_core.data.TotemLedger.HELD && s.instance().equals(instance) && who.equals(s.holder()), "back in hand: held again with the same instance");
        // the other server reissued it meanwhile: the copy that arrives through the database carries a new instance and is the real one
        UUID reissued = UUID.randomUUID();
        var arriving = totem.copy();
        com.mrgregles.bsp_core.totem.TotemIdentity.setInstance(arriving, reissued);
        player.getInventory().clearContent();
        com.mrgregles.bsp_core.api.BspTransfer.handBack(player, List.of(arriving), "message.bsp_core.transfer.arrived");
        h.assertTrue(reissued.equals(ledger.currentInstance(id)), "the arriving instance is current now");
        h.assertTrue(com.mrgregles.bsp_core.totem.TotemInventories.isTotem(player.getInventory().getItem(0)) && !com.mrgregles.bsp_core.totem.TotemIdentity.isSpent(player.getInventory().getItem(0)), "and the totem in hand is whole, not a husk");
        ledger.forget(id);
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void creative_player_destroys_a_totem_for_good_and_a_full_inventory_drops_it(GameTestHelper h) {
        var server = server(h);
        var ledger = com.mrgregles.bsp_core.data.TotemLedger.get(server);
        UUID id = UUID.randomUUID(), instance = UUID.randomUUID();
        long now = server.overworld().getGameTime();
        var creative = com.mrgregles.bsp_core.gametest.MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.CREATIVE);
        var survival = com.mrgregles.bsp_core.gametest.MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        ledger.seen(id, instance, creative.getUUID(), com.mrgregles.bsp_core.data.TotemLedger.HELD, null, now);
        h.assertTrue(com.mrgregles.bsp_core.event.TotemRestrictionHandler.lost(creative, ledger, id, now + 100) == com.mrgregles.bsp_core.event.TotemRestrictionHandler.Lost.DESTROYED, "deleted in creative: destroyed");
        h.assertTrue(ledger.sighting(id) != null && ledger.sighting(id).where() == com.mrgregles.bsp_core.data.TotemLedger.RETIRED && ledger.stale(id, instance), "retired for good: every copy of it is a husk");
        h.assertTrue(com.mrgregles.bsp_core.totem.TotemInventories.removeAll(creative).isEmpty(), "nothing was handed back");
        h.assertFalse(ledger.creativeReturn(id, instance, survival.getUUID(), now + 120), "another player's copy stays a husk");
        h.assertFalse(ledger.creativeReturn(id, UUID.randomUUID(), creative.getUUID(), now + 120), "and so does another instance in the same hands");
        h.assertTrue(ledger.creativeReturn(id, instance, creative.getUUID(), now + 120), "the same copy back off the creative cursor is live again");
        h.assertTrue(instance.equals(ledger.currentInstance(id)) && creative.getUUID().equals(ledger.sighting(id).holder()), "held by them, same instance");
        h.assertFalse(ledger.creativeReturn(id, instance, creative.getUUID(), now + 130), "once only");
        ledger.forget(id);
        // a return after anything else happened to the totem (here: dropped from the ledger) stays a husk
        UUID id3 = UUID.randomUUID(), instance3 = UUID.randomUUID();
        ledger.seen(id3, instance3, creative.getUUID(), com.mrgregles.bsp_core.data.TotemLedger.HELD, null, now);
        h.assertTrue(com.mrgregles.bsp_core.event.TotemRestrictionHandler.lost(creative, ledger, id3, now + 100) == com.mrgregles.bsp_core.event.TotemRestrictionHandler.Lost.DESTROYED, "destroyed");
        ledger.drop(id3);
        h.assertFalse(ledger.creativeReturn(id3, instance3, creative.getUUID(), now + 120), "the marker is gone: no return");
        // a login waiting for the inventory restore never counts a totem lost, in creative or survival
        UUID id4 = UUID.randomUUID();
        ledger.seen(id4, UUID.randomUUID(), creative.getUUID(), com.mrgregles.bsp_core.data.TotemLedger.HELD, null, now);
        com.mrgregles.bsp_core.admin.LoginSettle.hold(creative, 1200);
        h.assertTrue(com.mrgregles.bsp_core.event.TotemRestrictionHandler.lost(creative, ledger, id4, now + 100) == null, "waiting for the restore: not lost yet");
        h.assertTrue(ledger.sighting(id4).where() == com.mrgregles.bsp_core.data.TotemLedger.HELD, "still held, not retired");
        com.mrgregles.bsp_core.admin.LoginSettle.release(creative);
        ledger.forget(id4);
        // a creative player breaking a placed totem with a full inventory: it drops at the block, never deleted and given back to its owner
        var owner = survivor(h);
        var placed = ownedTotem(owner);
        UUID placedId = com.mrgregles.bsp_core.totem.TotemIdentity.id(placed);
        var pos = com.mrgregles.bsp_core.totem.TotemPlacer.placeAt(h.getLevel(), h.absolutePos(new BlockPos(3, 2, 3)), placed);
        h.assertTrue(pos != null, "placed");
        var picked = h.getLevel().getBlockState(pos).getCloneItemStack(new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(pos), net.minecraft.core.Direction.UP, pos, false), h.getLevel(), pos, creative);
        h.assertTrue(picked.is(com.mrgregles.bsp_core.registry.ModItems.SHATTER_TOTEM.get()) && com.mrgregles.bsp_core.totem.TotemIdentity.id(picked) == null, "a creative pick-block gives a plain totem, never a copy of this one");
        for (int i = 0; i < creative.getInventory().items.size(); i++) {
            creative.getInventory().items.set(i, new ItemStack(net.minecraft.world.item.Items.DIRT));
        }
        var state = h.getLevel().getBlockState(pos);
        state.getBlock().playerWillDestroy(h.getLevel(), pos, state, creative);
        h.getLevel().removeBlock(pos, false);
        var dropped = h.getLevel().getEntitiesOfClass(com.mrgregles.bsp_core.totem.ShatterTotemItemEntity.class, new net.minecraft.world.phys.AABB(pos).inflate(2));
        h.assertTrue(dropped.size() == 1 && placedId.equals(com.mrgregles.bsp_core.totem.TotemIdentity.id(dropped.get(0).getItem())), "it lies at the block at once: " + dropped.size());
        h.assertTrue(ledger.sighting(placedId).where() == com.mrgregles.bsp_core.data.TotemLedger.DROPPED, "recorded as dropped, so its owner is not handed it back");
        dropped.forEach(com.mrgregles.bsp_core.totem.ShatterTotemItemEntity::destroy);
        creative.getInventory().clearContent();
        ledger.forget(placedId);
        UUID id2 = UUID.randomUUID();
        ledger.seen(id2, UUID.randomUUID(), survival.getUUID(), com.mrgregles.bsp_core.data.TotemLedger.HELD, null, now);
        h.assertTrue(com.mrgregles.bsp_core.event.TotemRestrictionHandler.lost(survival, ledger, id2, now + 100) == com.mrgregles.bsp_core.event.TotemRestrictionHandler.Lost.REISSUED, "a survival player gets it back");
        h.assertTrue(ledger.sighting(id2) != null && com.mrgregles.bsp_core.totem.TotemInventories.removeAll(survival).size() == 1, "reissued into their hands");
        ledger.forget(id2);
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void logout_placement_puts_a_flying_players_totem_on_the_ground_below(GameTestHelper h) {
        BlockPos floor = new BlockPos(5, 1, 5), pool = new BlockPos(9, 1, 9);
        h.setBlock(floor, Blocks.STONE);
        h.setBlock(pool, Blocks.WATER);
        var level = h.getLevel();
        h.assertTrue(com.mrgregles.bsp_core.totem.TotemPlacer.grounded(level, h.absolutePos(floor.above(6))).equals(h.absolutePos(floor.above())), "six blocks up over stone: the block on the stone");
        h.assertTrue(com.mrgregles.bsp_core.totem.TotemPlacer.grounded(level, h.absolutePos(pool.above(5))).equals(h.absolutePos(pool.above())), "over water: the block on the surface, not the sea bed");
        h.assertTrue(com.mrgregles.bsp_core.totem.TotemPlacer.grounded(level, h.absolutePos(floor.above())).equals(h.absolutePos(floor.above())), "already on the ground: unchanged");
        // the logout target of a player hovering in the air is that ground spot
        var flyer = com.mrgregles.bsp_core.gametest.MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.CREATIVE);
        BlockPos hover = h.absolutePos(floor.above(6));
        flyer.setPos(hover.getX() + 0.5, hover.getY(), hover.getZ() + 0.5);
        flyer.getAbilities().flying = true;
        var target = com.mrgregles.bsp_core.totem.TotemPlacer.safeTargetFor(flyer);
        h.assertTrue(target.pos().equals(h.absolutePos(floor.above())), "a flying player's totem goes to the ground below them: " + target.pos());
        var totem = new ItemStack(com.mrgregles.bsp_core.registry.ModItems.SHATTER_TOTEM.get());
        new com.mrgregles.bsp_core.totem.TotemOwner(flyer.getUUID(), "Icarus").applyTo(totem);
        h.assertTrue(com.mrgregles.bsp_core.totem.TotemPlacer.place(target.level(), target.pos(), totem), "and is placed there");
        h.assertBlockPresent(com.mrgregles.bsp_core.registry.ModBlocks.SHATTER_TOTEM.get(), floor.above());
        h.setBlock(floor.above(), Blocks.AIR);
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void api_is_totem_knows_a_live_totem_item_from_a_husk(GameTestHelper h) {
        var player = com.mrgregles.bsp_core.gametest.MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        var live = new ItemStack(com.mrgregles.bsp_core.registry.ModItems.SHATTER_TOTEM.get());
        h.assertTrue(com.mrgregles.bsp_core.api.BspTotems.isTotem(live), "a totem not yet given its identity counts as live");
        new TotemOwner(player.getUUID(), "Rowan").applyTo(live);
        com.mrgregles.bsp_core.totem.TotemIdentity.ensure(live);
        h.assertTrue(com.mrgregles.bsp_core.api.BspTotems.isTotem(live), "a live totem is a totem");
        var husk = live.copy();
        com.mrgregles.bsp_core.totem.TotemIdentity.spend(husk);
        h.assertTrue(com.mrgregles.bsp_core.totem.TotemIdentity.isSpent(husk), "the copy is a husk");
        h.assertFalse(com.mrgregles.bsp_core.api.BspTotems.isTotem(husk), "a spent husk is not");
        h.assertFalse(com.mrgregles.bsp_core.api.BspTotems.isTotem(new ItemStack(net.minecraft.world.item.Items.DIRT)), "a plain item is not");
        h.assertFalse(com.mrgregles.bsp_core.api.BspTotems.isTotem(ItemStack.EMPTY), "the empty stack is not");
        h.assertTrue(com.mrgregles.bsp_core.api.BspTotems.isTotem(live) == com.mrgregles.bsp_core.totem.TotemInventories.isTotem(live)
                && com.mrgregles.bsp_core.api.BspTotems.isTotem(husk) == com.mrgregles.bsp_core.totem.TotemInventories.isTotem(husk), "the api answers as the internal rule");
        h.succeed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 800)
    public void api_give_back_keeps_the_totem_even_in_a_full_inventory(GameTestHelper h) {
        BlockPos floor = new BlockPos(12, 1, 12);
        h.setBlock(floor, Blocks.STONE);
        var player = com.mrgregles.bsp_core.gametest.MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        BlockPos stand = h.absolutePos(floor.above());
        player.setPos(stand.getX() + 0.5, stand.getY(), stand.getZ() + 0.5);
        var totem = new ItemStack(com.mrgregles.bsp_core.registry.ModItems.SHATTER_TOTEM.get());
        new TotemOwner(player.getUUID(), "Sage").applyTo(totem);
        com.mrgregles.bsp_core.totem.TotemIdentity.ensure(totem);
        UUID id = com.mrgregles.bsp_core.totem.TotemIdentity.id(totem);
        var inv = player.getInventory();
        java.util.function.IntSupplier totemsHeld = () -> {
            int n = 0;
            for (int i = 0; i < inv.getContainerSize(); i++) {
                ItemStack s = inv.getItem(i);
                if (com.mrgregles.bsp_core.api.BspTotems.isTotem(s) && id.equals(com.mrgregles.bsp_core.totem.TotemIdentity.id(s))) {
                    n++;
                }
            }
            return n;
        };
        // room to spare: into the empty selected slot, and nothing else in the inventory to drop
        inv.selected = 0;
        com.mrgregles.bsp_core.api.BspTotems.giveBack(player, totem.copy());
        h.assertTrue(com.mrgregles.bsp_core.api.BspTotems.isTotem(inv.getItem(0)) && totemsHeld.getAsInt() == 1, "the totem is in the selected slot");
        for (int i = 1; i < inv.getContainerSize(); i++) {
            h.assertTrue(inv.getItem(i).isEmpty(), "nothing else moved");
        }
        h.assertTrue(player.containerMenu.getCarried().isEmpty(), "nothing on the cursor");
        // every main slot full of this run's marked dirt; first wait until the test's chunk ticks entities, so a dropped stack can be seen
        pollThen(h, 600, () -> h.getLevel().isPositionEntityTicking(stand), () -> {
        // the totem is still kept, once, and one dirt stack makes room
        UUID run = UUID.randomUUID();
        inv.clearContent();
        for (int i = 0; i < inv.items.size(); i++) {
            ItemStack dirt = new ItemStack(net.minecraft.world.item.Items.DIRT, 64);
            dirt.getOrCreateTag().putUUID("BspTestRun", run);
            inv.items.set(i, dirt);
        }
        com.mrgregles.bsp_core.api.BspTotems.giveBack(player, totem.copy());
        h.assertTrue(totemsHeld.getAsInt() == 1, "the totem is in the full inventory, once");
        h.assertTrue(player.containerMenu.getCarried().isEmpty(), "and not left on the cursor");
        h.assertTrue(inv.items.stream().filter(st -> st.is(net.minecraft.world.item.Items.DIRT)).count() == inv.items.size() - 1, "exactly one dirt stack made room");
        // the displaced stack is on the ground (an entity added at the start of a batch may take a few ticks to be seen); no totem is
        var area = new net.minecraft.world.phys.AABB(stand).inflate(6);
        h.succeedWhen(() -> {
            List<net.minecraft.world.entity.item.ItemEntity> near = h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, area);
            h.assertTrue(near.stream().noneMatch(e -> id.equals(com.mrgregles.bsp_core.totem.TotemIdentity.id(e.getItem()))), "no totem was dropped");
            List<net.minecraft.world.entity.item.ItemEntity> ours = near.stream()
                    .filter(e -> e.getItem().getTag() != null && e.getItem().getTag().hasUUID("BspTestRun") && run.equals(e.getItem().getTag().getUUID("BspTestRun"))).toList();
            long ck = net.minecraft.world.level.ChunkPos.asLong(stand.getX() >> 4, stand.getZ() >> 4);
            h.assertTrue(ours.size() == 1 && ours.get(0).getItem().getCount() == 64, "only the displaced stack is at the player's feet: " + ours.size()
                    + " | at " + stand + " chunk " + (stand.getX() >> 4) + "," + (stand.getZ() >> 4) + " forced=" + h.getLevel().getForcedChunks().contains(ck)
                    + " blockTicking=" + h.getLevel().shouldTickBlocksAt(ck) + " entityTicking=" + h.getLevel().isPositionEntityTicking(stand)
                    + " loaded=" + h.getLevel().isLoaded(stand) + " itemsNear=" + near.size()
                    + " player=" + player.blockPosition() + " allItemsLevel=" + h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(stand).inflate(64)).size());
            ours.forEach(net.minecraft.world.entity.Entity::discard);
            inv.clearContent();
        });
        }, () -> h.fail("the test's chunk never ticked entities: " + stand + " forced=" + h.getLevel().getForcedChunks().contains(net.minecraft.world.level.ChunkPos.asLong(stand.getX() >> 4, stand.getZ() >> 4))));
    }

    @GameTest(template = EMPTY)
    public void login_waits_for_the_inventory_restore_before_coins_and_owed_items(GameTestHelper h) {
        if (com.mrgregles.bsp_core.admin.LoginSettle.waitsForRestore()) {
            com.mrgregles.bsp_core.BSPCore.LOGGER.info("{} skipped: BSP-InventorySync is here, and a login waits for its restore", "login_waits_for_the_inventory_restore_before_coins_and_owed_items");
            h.succeed();
            return;
        }
        h.assertFalse(com.mrgregles.bsp_core.admin.LoginSettle.waitsForRestore(), "without BSP-InventorySync a login settles at once");
        var player = com.mrgregles.bsp_core.gametest.MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        UUID uuid = player.getUUID();
        var season = com.mrgregles.bsp_core.admin.SeasonData.get(h.getLevel().getServer());
        int epoch = season.coinEpoch;
        var coin = com.mrgregles.bsp_core.registry.ModItems.COINS.get(com.mrgregles.bsp_core.coin.CoinTier.COPPER).get();
        var inv = player.getInventory();
        java.util.function.IntSupplier coins = () -> inv.countItem(coin);
        java.util.function.IntSupplier diamonds = () -> inv.countItem(net.minecraft.world.item.Items.DIAMOND);
        // logs in with coins from an older epoch and three diamonds owed
        com.mrgregles.bsp_core.data.PlayerPersistent.setCoinEpoch(player, epoch - 1);
        inv.setItem(0, new ItemStack(coin, 5));
        season.pendingItems.put(uuid, new ArrayList<>(List.of(new ItemStack(net.minecraft.world.item.Items.DIAMOND, 3))));
        com.mrgregles.bsp_core.admin.LoginSettle.hold(player, 1200);
        h.assertTrue(com.mrgregles.bsp_core.admin.LoginSettle.isWaiting(uuid), "the player waits for the restore");
        h.assertTrue(coins.getAsInt() == 5 && diamonds.getAsInt() == 0, "nothing is touched while waiting");
        h.assertTrue(season.pendingItems.containsKey(uuid), "the owed items stay owed");
        // the restore replaces the inventory and the saved data with the snapshot's: old coins again
        inv.clearContent();
        inv.setItem(3, new ItemStack(coin, 2));
        com.mrgregles.bsp_core.data.PlayerPersistent.setCoinEpoch(player, epoch - 1);
        h.assertTrue(com.mrgregles.bsp_core.admin.LoginSettle.release(player), "the restore ends the wait");
        h.assertTrue(coins.getAsInt() == 0, "the restored coins of the older epoch are stripped");
        h.assertTrue(com.mrgregles.bsp_core.data.PlayerPersistent.coinEpoch(player) == epoch, "and the player is on this epoch");
        h.assertTrue(diamonds.getAsInt() == 3 && !season.pendingItems.containsKey(uuid), "the owed items land in the restored inventory");
        h.assertFalse(com.mrgregles.bsp_core.admin.LoginSettle.release(player), "a second restore event does nothing");
        h.assertTrue(diamonds.getAsInt() == 3, "nothing is handed over twice");
        inv.clearContent();
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void login_wait_ends_by_itself_when_no_restore_comes(GameTestHelper h) {
        var player = com.mrgregles.bsp_core.gametest.MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        UUID uuid = player.getUUID();
        var season = com.mrgregles.bsp_core.admin.SeasonData.get(h.getLevel().getServer());
        season.pendingItems.put(uuid, new ArrayList<>(List.of(new ItemStack(net.minecraft.world.item.Items.EMERALD, 2))));
        com.mrgregles.bsp_core.admin.LoginSettle.hold(player, 5);
        h.assertTrue(player.getInventory().countItem(net.minecraft.world.item.Items.EMERALD) == 0, "nothing yet");
        h.succeedWhen(() -> {
            h.assertFalse(com.mrgregles.bsp_core.admin.LoginSettle.isWaiting(uuid), "the wait has ended");
            h.assertTrue(player.getInventory().countItem(net.minecraft.world.item.Items.EMERALD) == 2 && !season.pendingItems.containsKey(uuid), "the owed items were handed over");
            player.getInventory().clearContent();
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public void dead_waiting_player_is_settled_only_after_the_respawn(GameTestHelper h) {
        var server = h.getLevel().getServer();
        var season = com.mrgregles.bsp_core.admin.SeasonData.get(server);
        // two players log in dead with something owed; both wait for their restore with a 5-tick limit
        var byEvent = com.mrgregles.bsp_core.gametest.MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        var byClock = com.mrgregles.bsp_core.gametest.MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        for (var p : List.of(byEvent, byClock)) {
            season.pendingItems.put(p.getUUID(), new ArrayList<>(List.of(new ItemStack(net.minecraft.world.item.Items.DIAMOND, 2))));
            p.setHealth(0);
            com.mrgregles.bsp_core.admin.LoginSettle.hold(p, 5);
        }
        h.runAfterDelay(30, () -> {
            for (var p : List.of(byEvent, byClock)) {
                h.assertTrue(com.mrgregles.bsp_core.admin.LoginSettle.isWaiting(p.getUUID()), "a dead player's wait does not run out");
                h.assertTrue(season.pendingItems.containsKey(p.getUUID()) && p.getInventory().countItem(net.minecraft.world.item.Items.DIAMOND) == 0, "nothing went to the dead entity");
            }
            // both respawn; still waiting for their restore
            var newByEvent = com.mrgregles.bsp_core.gametest.MockPlayers.respawned(h, byEvent);
            var newByClock = com.mrgregles.bsp_core.gametest.MockPlayers.respawned(h, byClock);
            com.mrgregles.bsp_core.admin.LoginSettle.onRespawn(new net.minecraftforge.event.entity.player.PlayerEvent.PlayerRespawnEvent(newByEvent, false));
            com.mrgregles.bsp_core.admin.LoginSettle.onRespawn(new net.minecraftforge.event.entity.player.PlayerEvent.PlayerRespawnEvent(newByClock, false));
            h.assertTrue(com.mrgregles.bsp_core.admin.LoginSettle.isWaiting(newByEvent.getUUID()) && newByEvent.getInventory().countItem(net.minecraft.world.item.Items.DIAMOND) == 0,
                    "a player still waiting at the respawn stays waiting: the restore comes after it");
            // the restore event releases one at once
            h.assertTrue(com.mrgregles.bsp_core.admin.LoginSettle.release(newByEvent), "the restore ends the wait");
            h.assertTrue(newByEvent.getInventory().countItem(net.minecraft.world.item.Items.DIAMOND) == 2 && !season.pendingItems.containsKey(newByEvent.getUUID()), "settled on the respawned entity");
            h.assertTrue(byEvent.getInventory().countItem(net.minecraft.world.item.Items.DIAMOND) == 0, "not on the dead one");
            // the other has no restore: the countdown, started again from the respawn, settles the new entity
            h.succeedWhen(() -> {
                h.assertFalse(com.mrgregles.bsp_core.admin.LoginSettle.isWaiting(newByClock.getUUID()), "the countdown from the respawn has run out");
                h.assertTrue(newByClock.getInventory().countItem(net.minecraft.world.item.Items.DIAMOND) == 2 && byClock.getInventory().countItem(net.minecraft.world.item.Items.DIAMOND) == 0,
                        "settled on the respawned entity, not the dead one");
                newByEvent.getInventory().clearContent();
                newByClock.getInventory().clearContent();
            });
        });
    }

    @GameTest(template = EMPTY)
    public void dead_login_without_the_sync_mod_settles_at_the_respawn(GameTestHelper h) {
        if (com.mrgregles.bsp_core.admin.LoginSettle.waitsForRestore()) {
            com.mrgregles.bsp_core.BSPCore.LOGGER.info("{} skipped: BSP-InventorySync is here, and a login waits for its restore", "dead_login_without_the_sync_mod_settles_at_the_respawn");
            h.succeed();
            return;
        }
        var season = com.mrgregles.bsp_core.admin.SeasonData.get(h.getLevel().getServer());
        var dead = com.mrgregles.bsp_core.gametest.MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        season.pendingItems.put(dead.getUUID(), new ArrayList<>(List.of(new ItemStack(net.minecraft.world.item.Items.EMERALD, 3))));
        dead.setHealth(0);
        h.assertFalse(com.mrgregles.bsp_core.admin.LoginSettle.waitsForRestore(), "no sync mod in this run");
        com.mrgregles.bsp_core.admin.AdminService.settle(dead); // what a login does without the sync mod (the prize list aside)
        h.assertTrue(dead.getInventory().countItem(net.minecraft.world.item.Items.EMERALD) == 0 && season.pendingItems.containsKey(dead.getUUID()), "a dead login is not settled");
        h.assertTrue(com.mrgregles.bsp_core.admin.LoginSettle.isWaiting(dead.getUUID()), "it waits for the respawn");
        // a return from the End is not a respawn
        var home = com.mrgregles.bsp_core.gametest.MockPlayers.respawned(h, dead);
        com.mrgregles.bsp_core.admin.LoginSettle.onRespawn(new net.minecraftforge.event.entity.player.PlayerEvent.PlayerRespawnEvent(home, true));
        h.assertTrue(home.getInventory().countItem(net.minecraft.world.item.Items.EMERALD) == 0, "nothing on the way home from the End");
        var alive = com.mrgregles.bsp_core.gametest.MockPlayers.respawned(h, dead);
        com.mrgregles.bsp_core.admin.LoginSettle.onRespawn(new net.minecraftforge.event.entity.player.PlayerEvent.PlayerRespawnEvent(alive, false));
        h.assertTrue(alive.getInventory().countItem(net.minecraft.world.item.Items.EMERALD) == 3 && !season.pendingItems.containsKey(alive.getUUID()), "settled on the new entity at the respawn");
        h.assertFalse(com.mrgregles.bsp_core.admin.LoginSettle.isWaiting(alive.getUUID()), "and no longer waiting");
        alive.getInventory().clearContent();
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void totem_owed_to_a_dead_player_arrives_after_the_respawn_once(GameTestHelper h) {
        var season = com.mrgregles.bsp_core.admin.SeasonData.get(h.getLevel().getServer());
        var dead = com.mrgregles.bsp_core.gametest.MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        var totem = new ItemStack(com.mrgregles.bsp_core.registry.ModItems.SHATTER_TOTEM.get());
        new TotemOwner(dead.getUUID(), "Lark").applyTo(totem);
        com.mrgregles.bsp_core.totem.TotemIdentity.ensure(totem);
        UUID id = com.mrgregles.bsp_core.totem.TotemIdentity.id(totem);
        season.pendingItems.put(dead.getUUID(), new ArrayList<>(List.of(totem)));
        dead.setHealth(0);
        com.mrgregles.bsp_core.admin.AdminService.settle(dead); // what a login does without the sync mod (the prize list aside)
        java.util.function.ToIntFunction<net.minecraft.server.level.ServerPlayer> held = p -> {
            int n = 0;
            for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
                ItemStack s = p.getInventory().getItem(i);
                if (com.mrgregles.bsp_core.api.BspTotems.isTotem(s) && id.equals(com.mrgregles.bsp_core.totem.TotemIdentity.id(s))) {
                    n++;
                }
            }
            return n;
        };
        h.assertTrue(held.applyAsInt(dead) == 0 && season.pendingItems.containsKey(dead.getUUID()), "the totem stays owed while they are dead");
        var alive = com.mrgregles.bsp_core.gametest.MockPlayers.respawned(h, dead);
        com.mrgregles.bsp_core.admin.LoginSettle.onRespawn(new net.minecraftforge.event.entity.player.PlayerEvent.PlayerRespawnEvent(alive, false));
        h.assertTrue(held.applyAsInt(alive) == 1, "the totem is in the respawned player's inventory");
        h.assertTrue(held.applyAsInt(dead) == 0 && !season.pendingItems.containsKey(dead.getUUID()), "and nowhere else, nothing left owed");
        com.mrgregles.bsp_core.admin.LoginSettle.onRespawn(new net.minecraftforge.event.entity.player.PlayerEvent.PlayerRespawnEvent(alive, false));
        h.assertTrue(held.applyAsInt(alive) == 1, "a second respawn gives nothing twice");
        alive.getInventory().clearContent();
        com.mrgregles.bsp_core.data.TotemLedger.get(h.getLevel().getServer()).forget(id); // the hand-back recorded its arrival
        h.succeed();
    }

    /** A live totem owned by {@code player} whose identity this server's ledger knows under another instance, as after a reissue elsewhere. */
    private static ItemStack arrivingTotem(GameTestHelper h, net.minecraft.server.level.ServerPlayer player, String name) {
        var totem = new ItemStack(com.mrgregles.bsp_core.registry.ModItems.SHATTER_TOTEM.get());
        new TotemOwner(player.getUUID(), name).applyTo(totem);
        com.mrgregles.bsp_core.totem.TotemIdentity.ensure(totem);
        UUID id = com.mrgregles.bsp_core.totem.TotemIdentity.id(totem);
        com.mrgregles.bsp_core.data.TotemLedger.get(server(h)).inTransit(id, UUID.randomUUID(), player.getUUID(), totem.getTag(), h.getLevel().getGameTime());
        return totem;
    }

    private static int totemsHeld(net.minecraft.server.level.ServerPlayer p, UUID id) {
        int n = 0;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (com.mrgregles.bsp_core.totem.TotemInventories.isTotem(s) && id.equals(com.mrgregles.bsp_core.totem.TotemIdentity.id(s))) {
                n++;
            }
        }
        return n;
    }

    @GameTest(template = EMPTY)
    public void parked_totem_goes_back_by_the_totem_route_even_into_a_full_inventory(GameTestHelper h) {
        var server = server(h);
        var ledger = com.mrgregles.bsp_core.data.TotemLedger.get(server);
        var season = com.mrgregles.bsp_core.admin.SeasonData.get(server);
        var player = survivor(h);
        UUID who = player.getUUID();
        BlockPos stand = h.absolutePos(new BlockPos(4, 2, 16));
        player.setPos(stand.getX() + 0.5, stand.getY(), stand.getZ() + 0.5);
        var totem = arrivingTotem(h, player, "Juniper");
        UUID id = com.mrgregles.bsp_core.totem.TotemIdentity.id(totem), instance = com.mrgregles.bsp_core.totem.TotemIdentity.instance(totem);
        h.assertFalse(instance.equals(ledger.currentInstance(id)), "this server's ledger remembers another instance");
        com.mrgregles.bsp_core.totem.TransferLedger.get(server).put(who, System.currentTimeMillis(), net.minecraft.core.GlobalPos.of(h.getLevel().dimension(), stand));
        var inv = player.getInventory();
        for (int i = 0; i < inv.items.size(); i++) {
            inv.items.set(i, new ItemStack(net.minecraft.world.item.Items.DIRT, 64));
        }
        inv.selected = 0;
        season.pendingItems.put(who, new ArrayList<>(List.of(totem.copy())));
        com.mrgregles.bsp_core.admin.AdminService.handOverOwed(player);
        h.assertTrue(totemsHeld(player, id) == 1 && player.containerMenu.getCarried().isEmpty(), "the parked totem is in the full inventory, once, not on the cursor");
        h.assertTrue(inv.items.stream().filter(st -> st.is(net.minecraft.world.item.Items.DIRT)).count() == inv.items.size() - 1, "a dirt stack made room for it");
        var s = ledger.sighting(id);
        h.assertTrue(s != null && instance.equals(s.instance()) && s.where() == com.mrgregles.bsp_core.data.TotemLedger.HELD && who.equals(s.holder()),
                "its arrival is in the ledger as on the direct path: " + s);
        h.assertTrue(com.mrgregles.bsp_core.totem.TransferLedger.get(server).departure(who) == null, "and the departure record is cleared, as on the direct path");
        com.mrgregles.bsp_core.event.TotemRestrictionHandler.trackIdentity(player);
        h.assertTrue(totemsHeld(player, id) == 1, "the identity check does not spend it");
        h.assertFalse(season.pendingItems.containsKey(who), "nothing left parked");
        // a totem that reaches giveItems anyway is never dropped either
        var second = arrivingTotem(h, player, "Juniper");
        UUID id2 = com.mrgregles.bsp_core.totem.TotemIdentity.id(second);
        com.mrgregles.bsp_core.admin.AdminService.giveItems(player, List.of(second), "message.bsp_core.season.delivery");
        h.assertTrue(totemsHeld(player, id2) == 1 && totemsHeld(player, id) == 1, "giveItems keeps a totem in a full inventory too");
        inv.clearContent();
        ledger.forget(id);
        ledger.forget(id2);
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void network_totem_parked_for_a_waiting_player_arrives_by_the_totem_route_after_release(GameTestHelper h) {
        var server = server(h);
        var ledger = com.mrgregles.bsp_core.data.TotemLedger.get(server);
        var season = com.mrgregles.bsp_core.admin.SeasonData.get(server);
        var player = survivor(h);
        UUID who = player.getUUID();
        var totem = arrivingTotem(h, player, "Rook");
        UUID id = com.mrgregles.bsp_core.totem.TotemIdentity.id(totem), instance = com.mrgregles.bsp_core.totem.TotemIdentity.instance(totem);
        com.mrgregles.bsp_core.admin.LoginSettle.hold(player, 1200);
        // the network fetch brings the totem and two emeralds while they wait: both are parked
        com.mrgregles.bsp_core.admin.SeasonSync.deliver(server, java.util.Map.of(who, List.of(totem.save(new net.minecraft.nbt.CompoundTag()).toString(),
                new ItemStack(net.minecraft.world.item.Items.EMERALD, 2).save(new net.minecraft.nbt.CompoundTag()).toString())));
        h.assertTrue(season.pendingItems.getOrDefault(who, List.of()).size() == 2 && totemsHeld(player, id) == 0, "parked while waiting");
        h.assertTrue(com.mrgregles.bsp_core.admin.LoginSettle.release(player), "the restore releases them");
        h.assertTrue(totemsHeld(player, id) == 1 && player.getInventory().countItem(net.minecraft.world.item.Items.EMERALD) == 2, "the totem and the emeralds arrive");
        var s = ledger.sighting(id);
        h.assertTrue(s != null && instance.equals(s.instance()) && s.where() == com.mrgregles.bsp_core.data.TotemLedger.HELD, "recorded as arrived: " + s);
        com.mrgregles.bsp_core.event.TotemRestrictionHandler.trackIdentity(player);
        h.assertTrue(totemsHeld(player, id) == 1, "and not spent by the identity check");
        // non-totem owed items as before
        season.pendingItems.put(who, new ArrayList<>(List.of(new ItemStack(net.minecraft.world.item.Items.GOLD_INGOT, 5))));
        com.mrgregles.bsp_core.admin.AdminService.handOverOwed(player);
        h.assertTrue(player.getInventory().countItem(net.minecraft.world.item.Items.GOLD_INGOT) == 5 && !season.pendingItems.containsKey(who), "other owed items are added as before");
        player.getInventory().clearContent();
        ledger.forget(id);
        h.succeed();
    }

    /** Runs {@code body} with this server listed in {@code restrictions.noTotemServers}, and puts the list back after (all in one tick, so no other test sees it). */
    private static void asNoTotemServer(Runnable body) {
        var before = new ArrayList<String>(com.mrgregles.bsp_core.BSPConfig.NO_TOTEM_SERVERS.get());
        try {
            var list = new ArrayList<String>(before);
            list.add(com.mrgregles.bsp_core.BSPConfig.STORAGE_SERVER_ID.get());
            com.mrgregles.bsp_core.BSPConfig.NO_TOTEM_SERVERS.set(list);
            body.run();
        } finally {
            com.mrgregles.bsp_core.BSPConfig.NO_TOTEM_SERVERS.set(before);
        }
    }

    @GameTest(template = EMPTY)
    public void no_totem_server_bans_placement_but_not_holding_and_keeps_a_logged_out_totem(GameTestHelper h) {
        var server = server(h);
        var ledger = com.mrgregles.bsp_core.data.TotemLedger.get(server);
        var season = com.mrgregles.bsp_core.admin.SeasonData.get(server);
        String here = com.mrgregles.bsp_core.BSPConfig.STORAGE_SERVER_ID.get();
        h.assertFalse(com.mrgregles.bsp_core.api.BspZones.isNoTotemServer(), "off until the server is listed");
        BlockPos floor = new BlockPos(20, 1, 20);
        h.setBlock(floor, Blocks.STONE);
        var player = survivor(h);
        UUID who = player.getUUID();
        BlockPos stand = h.absolutePos(floor.above());
        player.setPos(stand.getX() + 0.5, stand.getY(), stand.getZ() + 0.5);
        var totem = new ItemStack(com.mrgregles.bsp_core.registry.ModItems.SHATTER_TOTEM.get());
        new TotemOwner(who, "Hazel").applyTo(totem);
        com.mrgregles.bsp_core.totem.TotemIdentity.ensure(totem);
        UUID id = com.mrgregles.bsp_core.totem.TotemIdentity.id(totem);
        try {
            asNoTotemServer(() -> {
                h.assertTrue(com.mrgregles.bsp_core.api.BspZones.isNoTotemServer() && com.mrgregles.bsp_core.api.BspZones.isNoTotemServer(here)
                        && com.mrgregles.bsp_core.api.BspZones.noTotemServers().contains(here), "the server is listed");
                h.assertFalse(com.mrgregles.bsp_core.api.BspPlayers.isDimensionAllowed(h.getLevel().dimension().location()), "no world allows placement");
                h.assertFalse(com.mrgregles.bsp_core.totem.TotemPlacer.place(h.getLevel(), stand, totem.copy()), "nothing places a totem here");
                h.assertBlockNotPresent(com.mrgregles.bsp_core.registry.ModBlocks.SHATTER_TOTEM.get(), floor.above());
                // dropping is refused, and the totem stays in hand
                player.getInventory().setItem(0, totem.copy());
                var tossed = new net.minecraft.world.entity.item.ItemEntity(h.getLevel(), stand.getX(), stand.getY(), stand.getZ(), player.getInventory().removeItem(0, 1));
                var toss = new net.minecraftforge.event.entity.item.ItemTossEvent(tossed, player);
                com.mrgregles.bsp_core.event.TotemRestrictionHandler.onToss(toss);
                h.assertTrue(toss.isCanceled() && totemsHeld(player, id) == 1, "a totem cannot be dropped, and holding it is fine");
                // the rule is told once per login
                com.mrgregles.bsp_core.totem.NoTotemServers.forgetTold(who);
                h.assertTrue(com.mrgregles.bsp_core.totem.NoTotemServers.tellOnce(player), "the holder is told the rule");
                h.assertFalse(com.mrgregles.bsp_core.totem.NoTotemServers.tellOnce(player), "once");
                com.mrgregles.bsp_core.totem.NoTotemServers.forgetTold(who);
                // logout with it: nothing is placed; it is kept for the next login and counted in transit
                com.mrgregles.bsp_core.event.TotemLogoutHandler.placeOnLogout(player);
                h.assertBlockNotPresent(com.mrgregles.bsp_core.registry.ModBlocks.SHATTER_TOTEM.get(), floor.above());
                h.assertTrue(totemsHeld(player, id) == 0, "it left the inventory");
                var kept = season.pendingItems.getOrDefault(who, List.of());
                h.assertTrue(kept.size() == 1 && id.equals(com.mrgregles.bsp_core.totem.TotemIdentity.id(kept.get(0))), "it waits for the next login");
                var s = ledger.sighting(id);
                h.assertTrue(s != null && s.where() == com.mrgregles.bsp_core.data.TotemLedger.IN_TRANSIT, "counted in transit, never lost: " + s);
                // the next login: back in the inventory, held
                com.mrgregles.bsp_core.admin.AdminService.handOverOwed(player);
                h.assertTrue(totemsHeld(player, id) == 1 && !season.pendingItems.containsKey(who), "given back at the next login");
                s = ledger.sighting(id);
                h.assertTrue(s != null && s.where() == com.mrgregles.bsp_core.data.TotemLedger.HELD && who.equals(s.holder()), "held again: " + s);
            });
            h.assertTrue(com.mrgregles.bsp_core.api.BspPlayers.isDimensionAllowed(h.getLevel().dimension().location()), "unlisted again: placement allowed");
        } finally {
            player.getInventory().clearContent();
            season.pendingItems.remove(who);
            ledger.forget(id);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void an_admins_logout_takes_their_totem_along_as_a_transfer(GameTestHelper h) {
        BlockPos floor = new BlockPos(18, 1, 10);
        h.setBlock(floor, Blocks.STONE);
        var admin = survivor(h);
        var player = survivor(h);
        BlockPos stand = h.absolutePos(floor.above());
        admin.setPos(stand.getX() + 0.5, stand.getY(), stand.getZ() + 0.5);
        var totem = new ItemStack(com.mrgregles.bsp_core.registry.ModItems.SHATTER_TOTEM.get());
        new TotemOwner(admin.getUUID(), admin.getGameProfile().getName()).applyTo(totem);
        com.mrgregles.bsp_core.totem.TotemIdentity.ensure(totem);
        UUID id = com.mrgregles.bsp_core.totem.TotemIdentity.id(totem);
        var adminsBefore = new ArrayList<String>(com.mrgregles.bsp_core.BSPConfig.ADMINS.get());
        boolean travelBefore = com.mrgregles.bsp_core.BSPConfig.ADMIN_TOTEMS_TRAVEL.get();
        try {
            com.mrgregles.bsp_core.BSPConfig.ADMINS.set(List.of(admin.getGameProfile().getName()));
            com.mrgregles.bsp_core.BSPConfig.ADMIN_TOTEMS_TRAVEL.set(true);
            h.assertFalse(com.mrgregles.bsp_core.event.TotemLogoutHandler.travelsWithAdmin(admin), "an admin with no totem: nothing to carry");
            player.getInventory().setItem(0, totem.copy());
            h.assertFalse(com.mrgregles.bsp_core.event.TotemLogoutHandler.travelsWithAdmin(player), "anyone else's logout places the totem as always");
            player.getInventory().clearContent();
            admin.getInventory().setItem(0, totem.copy());
            h.assertTrue(com.mrgregles.bsp_core.event.TotemLogoutHandler.travelsWithAdmin(admin), "an admin carrying a totem: it travels with them");
            com.mrgregles.bsp_core.BSPConfig.ADMIN_TOTEMS_TRAVEL.set(false);
            h.assertFalse(com.mrgregles.bsp_core.event.TotemLogoutHandler.travelsWithAdmin(admin), "switched off: placed as always");
            com.mrgregles.bsp_core.BSPConfig.ADMIN_TOTEMS_TRAVEL.set(true);
            // the logout: with no shared database (this test server) the transfer keeps the totem here and the logout places it, so nothing is lost
            com.mrgregles.bsp_core.event.TotemLogoutHandler.placeOnLogout(admin);
            h.assertTrue(com.mrgregles.bsp_core.totem.TotemInventories.removeAll(admin).isEmpty(), "the totem left the inventory");
            h.assertFalse(com.mrgregles.bsp_core.api.BspTransfer.isTransferring(admin.getUUID()), "the transfer was used up by the logout");
            h.assertBlockPresent(com.mrgregles.bsp_core.registry.ModBlocks.SHATTER_TOTEM.get(), floor.above());
        } finally {
            com.mrgregles.bsp_core.BSPConfig.ADMINS.set(adminsBefore);
            com.mrgregles.bsp_core.BSPConfig.ADMIN_TOTEMS_TRAVEL.set(travelBefore);
            h.setBlock(floor.above(), Blocks.AIR);
            com.mrgregles.bsp_core.data.TotemLedger.get(server(h)).forget(id);
            com.mrgregles.bsp_core.data.PlayerPersistent.takeLogoutPlaced(admin);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void xray_hint_shows_whenever_xray_comes_into_the_offhand_with_its_state(GameTestHelper h) {
        var none = com.mrgregles.bsp_core.client.XrayHint.Held.NOTHING;
        var totemA = new com.mrgregles.bsp_core.client.XrayHint.Held("bsp_core:shatter_totem#a", 2);
        var totemB = new com.mrgregles.bsp_core.client.XrayHint.Held("bsp_core:shatter_totem#b", 1);
        var plain = new com.mrgregles.bsp_core.client.XrayHint.Held("bsp_core:shatter_totem#c", 0);
        var emitterOff = new com.mrgregles.bsp_core.client.XrayHint.Held("bsp_core:wave_emitter", 0);
        var emitterOn = new com.mrgregles.bsp_core.client.XrayHint.Held("bsp_core:wave_emitter", 2);
        h.assertTrue(com.mrgregles.bsp_core.client.XrayHint.due(none, totemA), "equipping a totem with X-ray: hint");
        h.assertFalse(com.mrgregles.bsp_core.client.XrayHint.due(totemA, totemA), "still holding it: no repeat every tick");
        h.assertTrue(com.mrgregles.bsp_core.client.XrayHint.due(totemA, totemB), "swapping in another totem with X-ray: hint again");
        h.assertFalse(com.mrgregles.bsp_core.client.XrayHint.due(none, plain), "a totem without X-ray: no hint");
        h.assertTrue(com.mrgregles.bsp_core.client.XrayHint.due(emitterOff, emitterOn), "switching on an emitter in the offhand: hint");
        h.assertTrue(com.mrgregles.bsp_core.client.XrayHint.due(none, totemA) && com.mrgregles.bsp_core.client.XrayHint.due(totemA, none) == false,
                "taking it out: nothing to say");
        h.assertTrue(com.mrgregles.bsp_core.client.XrayHint.due(none, totemA), "and every time it is equipped again");
        var S = com.mrgregles.bsp_core.client.XrayHint.State.class;
        h.assertTrue(com.mrgregles.bsp_core.client.XrayHint.state(100, 0, 0, true) == com.mrgregles.bsp_core.client.XrayHint.State.READY, "ready");
        h.assertTrue(com.mrgregles.bsp_core.client.XrayHint.state(100, 50, 400, true) == com.mrgregles.bsp_core.client.XrayHint.State.RECHARGING, "recharging");
        h.assertTrue(com.mrgregles.bsp_core.client.XrayHint.state(100, 300, 2700, true) == com.mrgregles.bsp_core.client.XrayHint.State.ON, "on");
        h.assertTrue(com.mrgregles.bsp_core.client.XrayHint.state(100, 0, 0, false) == com.mrgregles.bsp_core.client.XrayHint.State.UNBOUND, "no key bound: say so first");
        h.assertTrue(com.mrgregles.bsp_core.client.XrayHint.secondsUntil(100, 400) == 15 && com.mrgregles.bsp_core.client.XrayHint.secondsUntil(100, 101) == 1
                && com.mrgregles.bsp_core.client.XrayHint.secondsUntil(100, 50) == 0, "seconds, rounded up");
        h.assertTrue(S.getEnumConstants().length == 4, "four states");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void wave_emitter_gives_its_powers_to_whoever_holds_it_while_its_cell_has_plasma(GameTestHelper h) {
        var emitterItem = net.minecraftforge.registries.ForgeRegistries.ITEMS.getValue(new net.minecraft.resources.ResourceLocation(BSPCore.MODID, "wave_emitter"));
        var cellItem = net.minecraftforge.registries.ForgeRegistries.ITEMS.getValue(new net.minecraft.resources.ResourceLocation(BSPCore.MODID, "power_cell_1"));
        var cell = new ItemStack(cellItem);
        com.mrgregles.bsp_core.plasma.PlasmaItems.setPower(cell, TotemUpgrades.Buff.XRAY, 2);
        com.mrgregles.bsp_core.plasma.PlasmaItems.setStored(cell, 1000);
        var emitter = new ItemStack(emitterItem);
        com.mrgregles.bsp_core.plasma.WaveEmitterItem.setCell(emitter, cell);
        com.mrgregles.bsp_core.plasma.WaveEmitterItem.setOn(emitter, true);
        // a friend with no totem of their own, who never owned the one the cell's powers came from
        var friend = survivor(h);
        friend.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, emitter);
        h.assertTrue(com.mrgregles.bsp_core.plasma.CarriedPowers.level(friend, TotemUpgrades.Buff.XRAY) == 2, "anyone holding a running emitter has its X-ray");
        com.mrgregles.bsp_core.plasma.WaveEmitterItem.setOn(friend.getOffhandItem(), false);
        h.assertTrue(com.mrgregles.bsp_core.plasma.CarriedPowers.level(friend, TotemUpgrades.Buff.XRAY) == 0, "switched off: nothing");
        com.mrgregles.bsp_core.plasma.WaveEmitterItem.setOn(friend.getOffhandItem(), true);
        var drained = com.mrgregles.bsp_core.plasma.WaveEmitterItem.cell(friend.getOffhandItem());
        com.mrgregles.bsp_core.plasma.PlasmaItems.setStored(drained, 0);
        com.mrgregles.bsp_core.plasma.WaveEmitterItem.setCell(friend.getOffhandItem(), drained);
        h.assertTrue(com.mrgregles.bsp_core.plasma.CarriedPowers.level(friend, TotemUpgrades.Buff.XRAY) == 0, "an empty cell: nothing (the plasma is the price)");
        friend.getInventory().clearContent();
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void totem_orbs_are_spaced_evenly_all_round_and_turn_with_the_totem(GameTestHelper h) {
        for (int m = 1; m <= com.mrgregles.bsp_core.totem.TotemUpgrades.Buff.values().length; m++) {
            List<Double> angles = new ArrayList<>();
            for (int k = 0; k < m; k++) {
                angles.add(com.mrgregles.bsp_core.totem.TotemOrbLayout.angle(k, m));
            }
            for (int k = 0; k < m; k++) {
                double step = angles.get((k + 1) % m) - angles.get(k) + (k == m - 1 ? 2 * Math.PI : 0);
                h.assertTrue(Math.abs(step - 2 * Math.PI / m) < 1e-9, "orb " + k + " of " + m + " is one even step from the next: " + step);
                // mirrored across the front-back line (x to -x is a to pi - a) every orb lands on another orb
                double mirror = Math.PI - angles.get(k);
                h.assertTrue(angles.stream().anyMatch(a -> Math.abs(Math.cos(a) - Math.cos(mirror)) < 1e-9 && Math.abs(Math.sin(a) - Math.sin(mirror)) < 1e-9),
                        "the ring of " + m + " is symmetric left to right");
            }
        }
        h.assertTrue(Math.abs(Math.sin(com.mrgregles.bsp_core.totem.TotemOrbLayout.angle(0, 1)) + 1) < 1e-9, "one orb alone sits at the back");
        // the ring turns as the blockstate turns the model
        try (var in = BspGameTests.class.getResourceAsStream("/assets/bsp_core/blockstates/shatter_totem.json")) {
            h.assertTrue(in != null, "the totem's blockstate file is in the jar");
            var variants = com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(in)).getAsJsonObject().getAsJsonObject("variants");
            for (var d : List.of(net.minecraft.core.Direction.NORTH, net.minecraft.core.Direction.EAST, net.minecraft.core.Direction.SOUTH, net.minecraft.core.Direction.WEST)) {
                var v = variants.getAsJsonObject("facing=" + d.getName() + ",glow=owned,looks=false");
                int y = v.has("y") ? v.get("y").getAsInt() : 0;
                h.assertTrue(com.mrgregles.bsp_core.totem.TotemOrbLayout.modelTurn(d) == y, "facing " + d + ": the ring turns " + y + " degrees like the model");
            }
        } catch (java.io.IOException e) {
            h.fail("could not read the blockstate: " + e);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void corner_buttons_take_the_top_left_and_step_past_other_widgets(GameTestHelper h) {
        int w = 40, hh = 14, gap = 2, margin = 2;
        int[] a = com.mrgregles.bsp_core.client.CornerLayout.place(List.of(), 480, 270, 0, w, hh, gap, margin);
        int[] b = com.mrgregles.bsp_core.client.CornerLayout.place(List.of(), 480, 270, 1, w, hh, gap, margin);
        h.assertTrue(a[0] == 2 && a[1] == 2 && b[0] == 44 && b[1] == 2, "nothing there: the corner, the second beside the first");
        // another mod's button in the corner: both step past it
        List<int[]> other = List.of(new int[]{0, 0, 20, 20});
        a = com.mrgregles.bsp_core.client.CornerLayout.place(other, 480, 270, 0, w, hh, gap, margin);
        b = com.mrgregles.bsp_core.client.CornerLayout.place(other, 480, 270, 1, w, hh, gap, margin);
        h.assertTrue(a[0] == 22 && a[1] == 2 && b[0] == 64 && b[1] == 2, "past the other button: " + a[0] + "," + a[1] + " and " + b[0] + "," + b[1]);
        // the top edge's left half taken: a row down
        a = com.mrgregles.bsp_core.client.CornerLayout.place(List.of(new int[]{0, 0, 240, 16}), 480, 270, 0, w, hh, gap, margin);
        h.assertTrue(a[0] == 2 && a[1] == 18, "a row down: " + a[0] + "," + a[1]);
        // nothing a button overlaps, ever
        List<int[]> crowded = List.of(new int[]{0, 0, 30, 10}, new int[]{50, 0, 30, 30}, new int[]{0, 20, 100, 10});
        for (int slot = 0; slot < 3; slot++) {
            int[] p = com.mrgregles.bsp_core.client.CornerLayout.place(crowded, 480, 270, slot, w, hh, gap, margin);
            for (int[] o : crowded) {
                h.assertFalse(p[0] < o[0] + o[2] && p[0] + w > o[0] && p[1] < o[1] + o[3] && p[1] + hh > o[1], "button " + slot + " at " + p[0] + "," + p[1] + " clears every widget");
            }
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void api_coins_count_pay_with_change_and_give_like_the_wallet(GameTestHelper h) {
        var tiers = com.mrgregles.bsp_core.api.BspCoins.tiers();
        h.assertTrue(tiers.equals(List.of("copper", "gold", "diamond", "netherite", "illyrium")), "the tiers, cheapest first: " + tiers);
        for (var t : com.mrgregles.bsp_core.coin.CoinTier.values()) {
            h.assertTrue(com.mrgregles.bsp_core.api.BspCoins.value(t.key) == t.value() && com.mrgregles.bsp_core.api.BspCoins.value(t.key.toUpperCase()) == t.value(),
                    "a coin's worth follows the tier: " + t.key);
        }
        h.assertTrue(com.mrgregles.bsp_core.api.BspCoins.value("emerald") == 0, "an unknown tier is worth nothing");
        var player = survivor(h);
        int gold = com.mrgregles.bsp_core.coin.CoinTier.GOLD.value(), diamond = com.mrgregles.bsp_core.coin.CoinTier.DIAMOND.value();
        com.mrgregles.bsp_core.api.BspCoins.give(player, 3 * gold);
        h.assertTrue(com.mrgregles.bsp_core.api.BspCoins.worth(player) == 3 * gold && com.mrgregles.bsp_core.api.BspCoins.worth(player) == com.mrgregles.bsp_core.coin.CoinWallet.totalValue(player),
                "give hands out the value; worth counts it as the wallet does");
        h.assertFalse(com.mrgregles.bsp_core.api.BspCoins.pay(player, 3 * gold + diamond), "short: refused");
        h.assertTrue(com.mrgregles.bsp_core.api.BspCoins.worth(player) == 3 * gold, "and nothing taken");
        h.assertTrue(com.mrgregles.bsp_core.api.BspCoins.pay(player, gold + 1) && com.mrgregles.bsp_core.api.BspCoins.worth(player) == 2 * gold - 1,
                "paying takes the value with change back");
        h.assertTrue(com.mrgregles.bsp_core.api.BspCoins.pay(player, 0) && com.mrgregles.bsp_core.api.BspCoins.worth(player) == 2 * gold - 1, "nothing to pay takes nothing");
        player.getInventory().clearContent();
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void land_office_sends_coin_prices_only_when_region_guard_prices_in_coins(GameTestHelper h) {
        var player = survivor(h);
        var plots = List.of(new com.mrgregles.bsp_core.compat.regionguard.RegionGuardClaims.Plot("plot1", "Plot One", 0, 0, 15, 15, 3, 0, 0, 0,
                        com.mrgregles.bsp_core.compat.regionguard.RegionGuardClaims.Plot.FOR_SALE, ""),
                new com.mrgregles.bsp_core.compat.regionguard.RegionGuardClaims.Plot("open1", "Open One", -50, -50, 50, 50, 0, 2, 8, 32,
                        com.mrgregles.bsp_core.compat.regionguard.RegionGuardClaims.Plot.OPEN, ""));
        // without Region Guard in coin mode (absent in this run): no coin wording, the screen shows pieces as always
        h.assertTrue(com.mrgregles.bsp_core.land.LandOfficeMenu.coinTexts(player, plots, new int[]{0, 0, 9, 9}) == null, "pieces: no coin texts");
        // the coins the player carries, largest first
        h.assertTrue(com.mrgregles.bsp_core.land.LandOfficeMenu.carried(player).isEmpty(), "no coins: empty");
        player.getInventory().add(new ItemStack(com.mrgregles.bsp_core.registry.ModItems.COINS.get(com.mrgregles.bsp_core.coin.CoinTier.COPPER).get(), 12));
        player.getInventory().add(new ItemStack(com.mrgregles.bsp_core.registry.ModItems.COINS.get(com.mrgregles.bsp_core.coin.CoinTier.GOLD).get(), 3));
        h.assertTrue(com.mrgregles.bsp_core.land.LandOfficeMenu.carried(player).equals("3 gold, 12 copper"), "carried: " + com.mrgregles.bsp_core.land.LandOfficeMenu.carried(player));
        // the coin wording travels with the office's data, plot by plot
        var coins = new com.mrgregles.bsp_core.network.LandOfficeDataPacket.CoinTexts("3 gold, 12 copper", List.of("3 gold coins", ""), List.of("", "2 copper coins"), List.of("", "200 copper coins"));
        var out = new com.mrgregles.bsp_core.network.LandOfficeDataPacket(plots, 500, true, true, new int[]{0, 0, 9, 9}, "", true, coins);
        var buf = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        com.mrgregles.bsp_core.network.LandOfficeDataPacket.encode(out, buf);
        var in = com.mrgregles.bsp_core.network.LandOfficeDataPacket.decode(buf);
        h.assertTrue(coins.equals(in.coins()), "coin texts round-trip: " + in.coins());
        var plain = new com.mrgregles.bsp_core.network.LandOfficeDataPacket(plots, 500, true, true, null, "", true);
        buf = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        com.mrgregles.bsp_core.network.LandOfficeDataPacket.encode(plain, buf);
        h.assertTrue(com.mrgregles.bsp_core.network.LandOfficeDataPacket.decode(buf).coins() == null, "and none when pricing in pieces");
        player.getInventory().clearContent();
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void no_totem_server_knows_the_previous_spot_and_says_where_a_totem_goes(GameTestHelper h) {
        var player = survivor(h);
        UUID who = player.getUUID();
        BlockPos stand = h.absolutePos(new BlockPos(8, 2, 20));
        player.setPos(stand.getX() + 0.5, stand.getY(), stand.getZ() + 0.5);
        String here = com.mrgregles.bsp_core.BSPConfig.STORAGE_SERVER_ID.get();
        // on a server that allows placement the spot is recorded with this server's id
        var spot = com.mrgregles.bsp_core.totem.NoTotemServers.spotHere(player);
        h.assertTrue(spot != null && spot.serverId().equals(here) && spot.dimension().equals(h.getLevel().dimension().location().toString()),
                "the spot here is recorded: " + spot);
        asNoTotemServer(() -> {
            h.assertTrue(com.mrgregles.bsp_core.totem.NoTotemServers.spotHere(player) == null, "never on a server without totem placement");
            // the lookup at login found nothing: the line says the totem is kept for the next login
            com.mrgregles.bsp_core.totem.NoTotemServers.lookedUp(who, null);
            h.assertFalse(com.mrgregles.bsp_core.totem.NoTotemServers.previousPositionKnown(player), "no previous spot");
            h.assertTrue(com.mrgregles.bsp_core.totem.NoTotemServers.rule(player).getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t
                    && t.getKey().equals("message.bsp_core.no_totem.held_kept"), "the kept-for-you ending");
            // it found one: the line says it goes back to the previous position
            var previous = new com.mrgregles.bsp_core.totem.NoTotemServers.Spot("survival-1", "minecraft:overworld", new BlockPos(100, 64, -40));
            com.mrgregles.bsp_core.totem.NoTotemServers.lookedUp(who, previous);
            h.assertTrue(com.mrgregles.bsp_core.totem.NoTotemServers.previousPositionKnown(player) && previous.equals(com.mrgregles.bsp_core.totem.NoTotemServers.previous(who)), "the previous spot is known");
            h.assertTrue(com.mrgregles.bsp_core.totem.NoTotemServers.rule(player).getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t
                    && t.getKey().equals("message.bsp_core.no_totem.held"), "the owner's line: it goes back to the previous position");
        });
        com.mrgregles.bsp_core.totem.NoTotemServers.onLogout(new net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent(player));
        h.assertFalse(com.mrgregles.bsp_core.totem.NoTotemServers.previousPositionKnown(player), "forgotten at logout");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void returned_totem_is_placed_at_the_previous_spot_and_other_items_wait(GameTestHelper h) {
        var server = server(h);
        var ledger = com.mrgregles.bsp_core.data.TotemLedger.get(server);
        BlockPos floor = new BlockPos(14, 1, 20);
        h.setBlock(floor, Blocks.STONE);
        UUID owner = UUID.randomUUID();
        var totem = new ItemStack(com.mrgregles.bsp_core.registry.ModItems.SHATTER_TOTEM.get());
        new TotemOwner(owner, "Briar").applyTo(totem);
        com.mrgregles.bsp_core.totem.TotemIdentity.ensure(totem);
        UUID id = com.mrgregles.bsp_core.totem.TotemIdentity.id(totem);
        var spot = new com.mrgregles.bsp_core.totem.NoTotemServers.Spot(com.mrgregles.bsp_core.BSPConfig.STORAGE_SERVER_ID.get(),
                h.getLevel().dimension().location().toString(), h.absolutePos(floor.above()));
        var emerald = new ItemStack(net.minecraft.world.item.Items.EMERALD, 3);
        List<String> left = com.mrgregles.bsp_core.totem.NoTotemServers.placeReturned(server, owner, spot,
                List.of(totem.save(new net.minecraft.nbt.CompoundTag()).toString(), emerald.save(new net.minecraft.nbt.CompoundTag()).toString()));
        try {
            h.assertBlockPresent(com.mrgregles.bsp_core.registry.ModBlocks.SHATTER_TOTEM.get(), floor.above());
            var be = entity(h, floor.above(), ShatterTotemBlockEntity.class);
            h.assertTrue(be.isOwner(owner), "the owner's totem stands at the previous spot");
            h.assertTrue(ledger.placedFor(owner) != null && ledger.placedFor(owner).contains(net.minecraft.core.GlobalPos.of(h.getLevel().dimension(), h.absolutePos(floor.above()))),
                    "and the ledger knows it is placed there");
            h.assertTrue(left.size() == 1 && ItemStack.of(net.minecraft.nbt.TagParser.parseTag(left.get(0))).is(net.minecraft.world.item.Items.EMERALD),
                    "other items go back to wait for the player: " + left);
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
            h.fail("unreadable item left over: " + e);
        } finally {
            h.setBlock(floor.above(), Blocks.AIR);
            ledger.forget(id);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void death_on_a_no_totem_server_keeps_the_totem_through_it(GameTestHelper h) {
        var ledger = com.mrgregles.bsp_core.data.TotemLedger.get(server(h));
        var player = survivor(h);
        BlockPos stand = h.absolutePos(new BlockPos(20, 2, 4));
        player.setPos(stand.getX() + 0.5, stand.getY(), stand.getZ() + 0.5);
        var totem = new ItemStack(com.mrgregles.bsp_core.registry.ModItems.SHATTER_TOTEM.get());
        new TotemOwner(player.getUUID(), "Ash").applyTo(totem);
        com.mrgregles.bsp_core.totem.TotemIdentity.ensure(totem);
        UUID id = com.mrgregles.bsp_core.totem.TotemIdentity.id(totem);
        player.getInventory().setItem(0, totem);
        net.minecraft.server.level.ServerPlayer[] alive = new net.minecraft.server.level.ServerPlayer[1];
        try {
            asNoTotemServer(() -> {
                com.mrgregles.bsp_core.event.TotemDeathHandler.onDeath(new net.minecraftforge.event.entity.living.LivingDeathEvent(player, player.damageSources().generic()));
                h.assertTrue(totemsHeld(player, id) == 0, "taken out before the drops");
                h.assertTrue(h.getLevel().getEntitiesOfClass(com.mrgregles.bsp_core.totem.ShatterTotemItemEntity.class, new net.minecraft.world.phys.AABB(stand).inflate(8)).isEmpty(),
                        "not dropped on the ground");
                alive[0] = com.mrgregles.bsp_core.gametest.MockPlayers.respawned(h, player);
                com.mrgregles.bsp_core.zone.ZoneHandler.onRespawn(new net.minecraftforge.event.entity.player.PlayerEvent.PlayerRespawnEvent(alive[0], false));
                h.assertTrue(totemsHeld(alive[0], id) == 1, "back in hand at the respawn");
            });
        } finally {
            if (alive[0] != null) {
                alive[0].getInventory().clearContent();
            }
            ledger.forget(id);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void logout_totem_of_a_dead_login_comes_back_at_the_respawn(GameTestHelper h) {
        if (com.mrgregles.bsp_core.admin.LoginSettle.waitsForRestore()) {
            com.mrgregles.bsp_core.BSPCore.LOGGER.info("{} skipped: BSP-InventorySync is here, and a login waits for its restore", "logout_totem_of_a_dead_login_comes_back_at_the_respawn");
            h.succeed();
            return;
        }
        BlockPos floor = new BlockPos(16, 1, 4);
        h.setBlock(floor, Blocks.STONE);
        var player = com.mrgregles.bsp_core.gametest.MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        BlockPos stand = h.absolutePos(floor.above());
        player.setPos(stand.getX() + 0.5, stand.getY(), stand.getZ() + 0.5);
        var totem = new ItemStack(com.mrgregles.bsp_core.registry.ModItems.SHATTER_TOTEM.get());
        new TotemOwner(player.getUUID(), "Wren").applyTo(totem);
        com.mrgregles.bsp_core.totem.TotemIdentity.ensure(totem);
        UUID id = com.mrgregles.bsp_core.totem.TotemIdentity.id(totem);
        player.getInventory().setItem(0, totem);
        com.mrgregles.bsp_core.event.TotemLogoutHandler.placeOnLogout(player);
        h.assertBlockPresent(com.mrgregles.bsp_core.registry.ModBlocks.SHATTER_TOTEM.get(), floor.above());
        // they log back in on the death screen: the totem stays standing
        player.setHealth(0);
        com.mrgregles.bsp_core.event.TotemLogoutHandler.onLogin(new net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent(player));
        h.assertBlockPresent(com.mrgregles.bsp_core.registry.ModBlocks.SHATTER_TOTEM.get(), floor.above());
        h.assertTrue(com.mrgregles.bsp_core.totem.TotemInventories.removeAll(player).isEmpty(), "nothing went into the dead entity");
        var home = com.mrgregles.bsp_core.gametest.MockPlayers.respawned(h, player);
        com.mrgregles.bsp_core.event.TotemLogoutHandler.onRespawn(new net.minecraftforge.event.entity.player.PlayerEvent.PlayerRespawnEvent(home, true));
        h.assertBlockPresent(com.mrgregles.bsp_core.registry.ModBlocks.SHATTER_TOTEM.get(), floor.above());
        // the respawn: it comes back to the new entity
        var alive = com.mrgregles.bsp_core.gametest.MockPlayers.respawned(h, player);
        com.mrgregles.bsp_core.event.TotemLogoutHandler.onRespawn(new net.minecraftforge.event.entity.player.PlayerEvent.PlayerRespawnEvent(alive, false));
        h.assertBlockNotPresent(com.mrgregles.bsp_core.registry.ModBlocks.SHATTER_TOTEM.get(), floor.above());
        var back = alive.getInventory().getItem(alive.getInventory().selected);
        h.assertTrue(com.mrgregles.bsp_core.totem.TotemInventories.isTotem(back) && id.equals(com.mrgregles.bsp_core.totem.TotemIdentity.id(back)), "the same totem is in the respawned player's hand");
        h.assertTrue(com.mrgregles.bsp_core.event.TotemLogoutHandler.returnPlaced(alive).isEmpty(), "nothing is remembered twice");
        alive.getInventory().clearContent();
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void kit_owed_to_a_dead_player_waits_for_the_respawn(GameTestHelper h) {
        var server = server(h);
        var kit = kit(h, "deadkit", new ItemStack(net.minecraft.world.item.Items.BREAD, 4));
        var bread = net.minecraft.world.item.Items.BREAD;
        UUID[] ids = new UUID[2];
        try {
            // with the sync mod: dead at login, respawned, and the kit still waits for the restore, which delivers it
            var dead = survivor(h);
            ids[0] = dead.getUUID();
            dead.setHealth(0);
            h.assertTrue(com.mrgregles.bsp_core.api.BspKits.give(server, dead.getUUID(), kit.id), "a kit is owed");
            h.assertTrue(com.mrgregles.bsp_core.kit.KitGrants.deliver(dead) == 0 && com.mrgregles.bsp_core.kit.Kits.deliverOwed(dead, com.mrgregles.bsp_core.api.event.KitEvent.How.REWARD) == 0
                    && count(dead, bread) == 0, "nothing is handed to a dead player");
            com.mrgregles.bsp_core.kit.KitGrants.awaitRestore(dead.getUUID(), true);
            var waiting = com.mrgregles.bsp_core.gametest.MockPlayers.respawned(h, dead);
            com.mrgregles.bsp_core.kit.KitGrants.onRespawn(new net.minecraftforge.event.entity.player.PlayerEvent.PlayerRespawnEvent(waiting, false));
            h.assertTrue(count(waiting, bread) == 0 && com.mrgregles.bsp_core.api.BspKits.owed(server, dead.getUUID()).equals(List.of(kit.id)),
                    "a respawn before the restore leaves it owed: the restore would land on top");
            com.mrgregles.bsp_core.kit.KitGrants.awaitRestore(dead.getUUID(), false); // what the restore event does, then it delivers
            h.assertTrue(com.mrgregles.bsp_core.kit.KitGrants.deliver(waiting) == 1 && count(waiting, bread) == 4, "the restore delivers it to the respawned player");
            // without the sync mod: delivered at the respawn, to the new entity, once
            var dead2 = survivor(h);
            ids[1] = dead2.getUUID();
            dead2.setHealth(0);
            h.assertTrue(com.mrgregles.bsp_core.api.BspKits.give(server, dead2.getUUID(), kit.id), "another is owed");
            var home = com.mrgregles.bsp_core.gametest.MockPlayers.respawned(h, dead2);
            com.mrgregles.bsp_core.kit.KitGrants.onRespawn(new net.minecraftforge.event.entity.player.PlayerEvent.PlayerRespawnEvent(home, true));
            h.assertTrue(count(home, bread) == 0, "nothing on the way home from the End");
            var alive = com.mrgregles.bsp_core.gametest.MockPlayers.respawned(h, dead2);
            com.mrgregles.bsp_core.kit.KitGrants.onRespawn(new net.minecraftforge.event.entity.player.PlayerEvent.PlayerRespawnEvent(alive, false));
            h.assertTrue(count(alive, bread) == 4 && count(dead2, bread) == 0 && com.mrgregles.bsp_core.api.BspKits.owed(server, dead2.getUUID()).isEmpty(), "delivered at the respawn to the new entity");
            com.mrgregles.bsp_core.kit.KitGrants.onRespawn(new net.minecraftforge.event.entity.player.PlayerEvent.PlayerRespawnEvent(alive, false));
            h.assertTrue(count(alive, bread) == 4, "and only once");
        } finally {
            for (UUID u : ids) {
                if (u != null) {
                    com.mrgregles.bsp_core.kit.KitGrants.awaitRestore(u, false);
                    com.mrgregles.bsp_core.kit.Kits.reset(server, u, null);
                }
            }
            com.mrgregles.bsp_core.kit.Kits.delete(server, kit.id);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void totem_placed_by_a_logout_comes_back_when_its_owner_returns(GameTestHelper h) {
        BlockPos floor = new BlockPos(4, 1, 4);
        h.setBlock(floor, Blocks.STONE);
        var player = com.mrgregles.bsp_core.gametest.MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        BlockPos stand = h.absolutePos(floor.above());
        player.setPos(stand.getX() + 0.5, stand.getY(), stand.getZ() + 0.5);
        var totem = new ItemStack(com.mrgregles.bsp_core.registry.ModItems.SHATTER_TOTEM.get());
        new com.mrgregles.bsp_core.totem.TotemOwner(player.getUUID(), "Erin").applyTo(totem);
        com.mrgregles.bsp_core.totem.TotemIdentity.ensure(totem);
        UUID id = com.mrgregles.bsp_core.totem.TotemIdentity.id(totem);
        player.getInventory().setItem(0, totem);
        // a crash is a logout: the totem is placed where they stood and the placement remembered
        com.mrgregles.bsp_core.event.TotemLogoutHandler.placeOnLogout(player);
        h.assertTrue(com.mrgregles.bsp_core.totem.TotemInventories.removeAll(player).isEmpty(), "the totem left the inventory");
        h.assertBlockPresent(com.mrgregles.bsp_core.registry.ModBlocks.SHATTER_TOTEM.get(), floor.above());
        // they come back: the totem comes back
        var r = com.mrgregles.bsp_core.event.TotemLogoutHandler.returnPlaced(player);
        h.assertTrue(r.equals(List.of(com.mrgregles.bsp_core.event.TotemLogoutHandler.Returned.BACK)), "the totem came back: " + r);
        h.assertBlockNotPresent(com.mrgregles.bsp_core.registry.ModBlocks.SHATTER_TOTEM.get(), floor.above());
        var back = player.getInventory().getItem(0);
        h.assertTrue(com.mrgregles.bsp_core.totem.TotemInventories.isTotem(back) && id.equals(com.mrgregles.bsp_core.totem.TotemIdentity.id(back)), "the same totem is in hand");
        h.assertTrue(com.mrgregles.bsp_core.event.TotemLogoutHandler.returnPlaced(player).isEmpty(), "nothing is remembered twice");
        // someone took it while they were away: nothing comes back
        com.mrgregles.bsp_core.event.TotemLogoutHandler.placeOnLogout(player);
        h.setBlock(floor.above(), Blocks.AIR);
        h.assertTrue(com.mrgregles.bsp_core.event.TotemLogoutHandler.returnPlaced(player).equals(List.of(com.mrgregles.bsp_core.event.TotemLogoutHandler.Returned.QUIET)), "a missing totem nobody took is quiet (no report)");
        h.assertTrue(com.mrgregles.bsp_core.totem.TotemInventories.removeAll(player).isEmpty(), "and nothing was conjured");
        // a steal in progress: it stays in the world
        var totem2 = new ItemStack(com.mrgregles.bsp_core.registry.ModItems.SHATTER_TOTEM.get());
        new com.mrgregles.bsp_core.totem.TotemOwner(player.getUUID(), "Erin").applyTo(totem2);
        player.getInventory().setItem(0, totem2);
        com.mrgregles.bsp_core.event.TotemLogoutHandler.placeOnLogout(player);
        var thief = com.mrgregles.bsp_core.gametest.MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        thief.setPos(stand.getX() + 1.5, stand.getY(), stand.getZ() + 0.5);
        entity(h, floor.above(), com.mrgregles.bsp_core.totem.ShatterTotemBlockEntity.class).tryStartSteal(thief);
        boolean stealing = entity(h, floor.above(), com.mrgregles.bsp_core.totem.ShatterTotemBlockEntity.class).getSteal().isPresent();
        var r3 = com.mrgregles.bsp_core.event.TotemLogoutHandler.returnPlaced(player);
        h.assertTrue(stealing ? r3.equals(List.of(com.mrgregles.bsp_core.event.TotemLogoutHandler.Returned.BEING_STOLEN)) : r3.equals(List.of(com.mrgregles.bsp_core.event.TotemLogoutHandler.Returned.BACK)),
                "mid-steal it stays, otherwise it comes back (steal started: " + stealing + "): " + r3);
        h.setBlock(floor.above(), Blocks.AIR);
        h.succeed();
    }
    // ------------------------------------------------------------------ teams

    /** A team name nobody used before: the test world persists between runs. */
    private static String teamName(String prefix) {
        String n = prefix + " " + Long.toString(System.nanoTime() % 1_000_000_000L, 36);
        return n.substring(0, Math.min(16, n.length()));
    }

    private static net.minecraft.server.level.ServerPlayer survivor(GameTestHelper h) {
        return com.mrgregles.bsp_core.gametest.MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
    }

    @GameTest(template = EMPTY)
    public void team_is_made_joined_by_invite_and_left(GameTestHelper h) {
        var server = server(h);
        var a = survivor(h);
        var b = survivor(h);
        var c = survivor(h);
        java.util.List<String> events = new java.util.ArrayList<>();
        java.util.function.Consumer<com.mrgregles.bsp_core.api.event.TeamEvent> listener = e -> events.add(e.getClass().getSimpleName());
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(listener);
        try {
            String name = teamName("Night");
            var made = com.mrgregles.bsp_core.team.Teams.create(a, name, net.minecraft.ChatFormatting.AQUA);
            h.assertTrue(made.ok(), "a teamless player makes a team: " + made.message());
            h.assertFalse(com.mrgregles.bsp_core.team.Teams.create(a, teamName("Day"), net.minecraft.ChatFormatting.RED).ok(), "one team per player");
            var team = com.mrgregles.bsp_core.api.BspTeams.teamOf(server, a.getUUID()).orElseThrow();
            h.assertTrue(team.name().equals(name) && team.leader().equals(a.getUUID()) && team.members().size() == 1, "the maker leads it alone");
            h.assertFalse(com.mrgregles.bsp_core.team.Teams.accept(b).ok(), "nothing to accept yet");
            h.assertTrue(com.mrgregles.bsp_core.team.Teams.invite(a, b).ok(), "the leader invites");
            h.assertTrue(com.mrgregles.bsp_core.team.Teams.pending(b.getUUID()).isPresent(), "the invite waits");
            h.assertFalse(com.mrgregles.bsp_core.team.Teams.invite(a, b).ok(), "not twice while it waits");
            h.assertTrue(com.mrgregles.bsp_core.team.Teams.accept(b).ok(), "the invitee accepts");
            h.assertTrue(com.mrgregles.bsp_core.api.BspTeams.sameTeam(server, a.getUUID(), b.getUUID()), "teammates");
            h.assertFalse(com.mrgregles.bsp_core.api.BspTeams.sameTeam(server, a.getUUID(), c.getUUID()), "an outsider is not");
            h.assertFalse(com.mrgregles.bsp_core.api.BspTeams.sameTeam(server, a.getUUID(), a.getUUID()), "nobody is their own teammate");
            h.assertTrue(com.mrgregles.bsp_core.api.BspTeams.teammates(server, a.getUUID()).equals(java.util.List.of(b.getUUID())), "teammates lists the others");
            h.assertTrue(com.mrgregles.bsp_core.team.Teams.invite(b, c).ok(), "a member may invite too (membersInvite)");
            h.assertTrue(com.mrgregles.bsp_core.team.Teams.decline(c).ok() && com.mrgregles.bsp_core.team.Teams.pending(c.getUUID()).isEmpty(), "declining clears the invite");
            h.assertFalse(com.mrgregles.bsp_core.team.Teams.leave(a).ok(), "the leader hands over before leaving");
            h.assertTrue(com.mrgregles.bsp_core.team.Teams.leave(b).ok(), "a member leaves");
            h.assertFalse(com.mrgregles.bsp_core.api.BspTeams.sameTeam(server, a.getUUID(), b.getUUID()), "and is no teammate at once");
            h.assertTrue(com.mrgregles.bsp_core.team.Teams.leave(a).ok(), "the last member leaving disbands");
            h.assertTrue(com.mrgregles.bsp_core.api.BspTeams.teamOf(server, a.getUUID()).isEmpty(), "gone");
            h.assertTrue(events.equals(java.util.List.of("Created", "Joined", "Left", "Left", "Disbanded")), "events in order: " + events);
        } finally {
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.unregister(listener);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void team_names_seats_and_the_lead_follow_the_rules(GameTestHelper h) {
        var server = server(h);
        var a = survivor(h);
        h.assertFalse(com.mrgregles.bsp_core.team.Teams.create(a, "ab", net.minecraft.ChatFormatting.AQUA).ok(), "too short");
        h.assertFalse(com.mrgregles.bsp_core.team.Teams.create(a, "seventeen letters!", net.minecraft.ChatFormatting.AQUA).ok(), "too long");
        h.assertFalse(com.mrgregles.bsp_core.team.Teams.create(a, "bad<name>", net.minecraft.ChatFormatting.AQUA).ok(), "odd characters");
        String name = teamName("Dawn");
        h.assertTrue(com.mrgregles.bsp_core.team.Teams.create(a, "  " + name + "  ", net.minecraft.ChatFormatting.GOLD).ok(), "spaces round a name are trimmed");
        var b = survivor(h);
        h.assertFalse(com.mrgregles.bsp_core.team.Teams.create(b, name.toUpperCase(java.util.Locale.ROOT), net.minecraft.ChatFormatting.RED).ok(), "names are unique whatever the case");
        // five seats: the leader, then four invites hold the rest
        var others = new java.util.ArrayList<net.minecraft.server.level.ServerPlayer>();
        for (int i = 0; i < 4; i++) {
            var p = survivor(h);
            others.add(p);
            h.assertTrue(com.mrgregles.bsp_core.team.Teams.invite(a, p).ok(), "seat " + (i + 2));
        }
        var sixth = survivor(h);
        h.assertFalse(com.mrgregles.bsp_core.team.Teams.invite(a, sixth).ok(), "a waiting invite holds its seat: the sixth is refused");
        for (var p : others) {
            h.assertTrue(com.mrgregles.bsp_core.team.Teams.accept(p).ok(), "accepted");
        }
        h.assertFalse(com.mrgregles.bsp_core.team.Teams.invite(a, sixth).ok(), "full with five members");
        var second = others.get(0);
        h.assertFalse(com.mrgregles.bsp_core.team.Teams.kick(second, others.get(1).getUUID()).ok(), "a member cannot remove");
        h.assertFalse(com.mrgregles.bsp_core.team.Teams.kick(a, a.getUUID()).ok(), "the leader cannot remove themself");
        h.assertTrue(com.mrgregles.bsp_core.team.Teams.kick(a, others.get(1).getUUID()).ok(), "the leader removes a member");
        h.assertTrue(com.mrgregles.bsp_core.api.BspTeams.teamOf(server, others.get(1).getUUID()).isEmpty(), "who is out at once");
        h.assertTrue(com.mrgregles.bsp_core.team.Teams.transfer(a, second.getUUID()).ok(), "the lead is handed over");
        h.assertTrue(com.mrgregles.bsp_core.api.BspTeams.teamOf(server, a.getUUID()).orElseThrow().leader().equals(second.getUUID()), "the new leader");
        h.assertTrue(com.mrgregles.bsp_core.team.Teams.leave(a).ok(), "the old leader may leave now");
        h.assertFalse(com.mrgregles.bsp_core.team.Teams.rename(a, teamName("Dusk")).ok(), "an outsider changes nothing");
        String renamed = teamName("Dusk");
        h.assertTrue(com.mrgregles.bsp_core.team.Teams.rename(second, renamed).ok() && com.mrgregles.bsp_core.team.Teams.recolour(second, net.minecraft.ChatFormatting.GREEN).ok(), "the leader renames and recolours");
        var view = com.mrgregles.bsp_core.api.BspTeams.teamOf(server, second.getUUID()).orElseThrow();
        h.assertTrue(view.name().equals(renamed) && view.colour() == net.minecraft.ChatFormatting.GREEN, "as asked");
        var team = com.mrgregles.bsp_core.team.TeamLedger.get(server).team(view.id());
        h.assertTrue(com.mrgregles.bsp_core.team.Teams.adminLead(server, team, others.get(2).getUUID()).ok() && team.leader.equals(others.get(2).getUUID()), "an admin moves the lead");
        h.assertTrue(com.mrgregles.bsp_core.team.Teams.adminKick(server, second.getUUID()).ok(), "an admin removes a member");
        h.assertTrue(com.mrgregles.bsp_core.team.Teams.disband(others.get(2)).ok(), "the leader disbands");
        for (var p : others) {
            h.assertTrue(com.mrgregles.bsp_core.api.BspTeams.teamOf(server, p.getUUID()).isEmpty(), "nobody is left in it");
        }
        h.assertTrue(com.mrgregles.bsp_core.team.TeamLedger.get(server).byName(renamed) == null, "and the name is free again");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void team_invite_runs_out(GameTestHelper h) {
        var server = server(h);
        var a = survivor(h);
        var b = survivor(h);
        h.assertTrue(com.mrgregles.bsp_core.team.Teams.create(a, teamName("Owl"), net.minecraft.ChatFormatting.DARK_AQUA).ok(), "made");
        h.assertTrue(com.mrgregles.bsp_core.team.Teams.invite(a, b).ok(), "invited");
        com.mrgregles.bsp_core.team.Teams.expireInvites(server, System.currentTimeMillis() + 30_000L);
        h.assertTrue(com.mrgregles.bsp_core.team.Teams.pending(b.getUUID()).isPresent(), "still waiting after thirty seconds");
        com.mrgregles.bsp_core.team.Teams.expireInvites(server, System.currentTimeMillis() + 61_000L);
        h.assertTrue(com.mrgregles.bsp_core.team.Teams.pending(b.getUUID()).isEmpty(), "gone after a minute");
        h.assertFalse(com.mrgregles.bsp_core.team.Teams.accept(b).ok(), "too late to accept");
        h.assertTrue(com.mrgregles.bsp_core.team.Teams.invite(a, b).ok(), "the seat is free for a new invite");
        h.assertTrue(com.mrgregles.bsp_core.team.Teams.disband(a).ok(), "disbanding");
        h.assertTrue(com.mrgregles.bsp_core.team.Teams.pending(b.getUUID()).isEmpty(), "takes its invites with it");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void team_invites_reach_players_on_other_servers(GameTestHelper h) {
        var server = server(h);
        var a = survivor(h);
        var b = survivor(h);
        record Sent(String to, net.minecraft.nbt.CompoundTag m) {}
        List<Sent> sent = new ArrayList<>();
        com.mrgregles.bsp_core.team.Teams.useLink((to, m) -> sent.add(new Sent(to, m.copy())));
        try {
            h.assertTrue(com.mrgregles.bsp_core.team.Teams.create(a, teamName("Ibis"), net.minecraft.ChatFormatting.GOLD).ok(), "made");
            var team = com.mrgregles.bsp_core.team.Teams.teamOf(server, a.getUUID());
            // this server's side: invite a player online on another server
            UUID far = UUID.randomUUID();
            var farPlayer = new com.mrgregles.bsp_core.storage.NetworkStorage.OnlinePlayer(far, "Faraway", "BSP-Other");
            h.assertTrue(com.mrgregles.bsp_core.team.Teams.invite(a, farPlayer).ok(), "a player on another server can be invited");
            h.assertTrue(sent.size() == 1 && sent.get(0).to().equals("BSP-Other") && sent.get(0).m().getString("Op").equals("offer"), "the offer goes to their server");
            var held = com.mrgregles.bsp_core.team.Teams.pending(far);
            h.assertTrue(held.isPresent() && held.get().elsewhere().equals("BSP-Other"), "the invite is kept here, naming their server");
            h.assertTrue(com.mrgregles.bsp_core.team.Teams.invitesOf(team.id).stream().anyMatch(i -> i.invitee().equals(far)), "and holds a seat in the team's invite view");
            h.assertFalse(com.mrgregles.bsp_core.team.Teams.invite(a, farPlayer).ok(), "not twice while it waits");
            var refused = sent.get(0).m().copy();
            refused.putString("Op", "refused");
            refused.putString("Reason", "invite_left");
            com.mrgregles.bsp_core.team.Teams.onRemote(server, "BSP-Other", refused);
            h.assertTrue(com.mrgregles.bsp_core.team.Teams.pending(far).isEmpty(), "their server said they left: the seat is free");
            h.assertTrue(com.mrgregles.bsp_core.team.Teams.invite(a, farPlayer).ok(), "invited again");
            var declined = sent.get(sent.size() - 1).m().copy();
            declined.putString("Op", "answer");
            declined.putString("Result", "declined");
            var earlier = declined.copy();
            earlier.putInt("Ref", declined.getInt("Ref") - 1);
            com.mrgregles.bsp_core.team.Teams.onRemote(server, "BSP-Other", earlier);
            h.assertTrue(com.mrgregles.bsp_core.team.Teams.pending(far).isPresent(), "a late answer to an earlier invite never ends the newer one");
            com.mrgregles.bsp_core.team.Teams.onRemote(server, "BSP-Somewhere", declined);
            h.assertTrue(com.mrgregles.bsp_core.team.Teams.pending(far).isPresent(), "an answer from a server the invite did not go to changes nothing");
            com.mrgregles.bsp_core.team.Teams.onRemote(server, "BSP-Other", declined);
            h.assertTrue(com.mrgregles.bsp_core.team.Teams.pending(far).isEmpty(), "declined there: the seat is free here");
            // the invitee's side: an offer from another server for a player here
            var offer = new net.minecraft.nbt.CompoundTag();
            offer.putString("Op", "offer");
            offer.putUUID("Team", team.id);
            offer.putUUID("Inviter", a.getUUID());
            offer.putString("InviterName", a.getGameProfile().getName());
            offer.putUUID("Invitee", b.getUUID());
            offer.putString("InviteeName", b.getGameProfile().getName());
            offer.putLong("Expires", System.currentTimeMillis() + 60_000L);
            int before = sent.size();
            com.mrgregles.bsp_core.team.Teams.onRemote(server, "BSP-One", offer, b);
            var got = com.mrgregles.bsp_core.team.Teams.pending(b.getUUID());
            h.assertTrue(got.isPresent() && got.get().elsewhere().equals("BSP-One") && sent.size() == before, "the player here gets the invite card, nothing is sent back yet");
            h.assertTrue(com.mrgregles.bsp_core.team.Teams.accept(b).ok() && team.has(b.getUUID()), "and joins by accepting it");
            var answer = sent.get(sent.size() - 1);
            h.assertTrue(answer.to().equals("BSP-One") && answer.m().getString("Op").equals("answer") && answer.m().getString("Result").equals("joined"), "the inviter's server hears they joined");
            var gone = offer.copy();
            gone.putUUID("Invitee", far);
            com.mrgregles.bsp_core.team.Teams.onRemote(server, "BSP-One", gone, null);
            var back = sent.get(sent.size() - 1);
            h.assertTrue(back.to().equals("BSP-One") && back.m().getString("Op").equals("refused") && back.m().getString("Reason").equals("invite_left"),
                    "an offer for someone no longer here goes back refused");
            h.assertTrue(com.mrgregles.bsp_core.team.Teams.pending(far).isEmpty(), "and is not kept");
        } finally {
            com.mrgregles.bsp_core.team.Teams.useLink(null);
            com.mrgregles.bsp_core.team.Teams.expireInvites(server, System.currentTimeMillis() + 3_600_000L);
            if (com.mrgregles.bsp_core.team.Teams.teamOf(server, a.getUUID()) != null) {
                com.mrgregles.bsp_core.team.Teams.adminDisband(server, com.mrgregles.bsp_core.team.Teams.teamOf(server, a.getUUID()));
            }
        }
        h.succeed();
    }

    private static net.minecraft.world.item.ItemStack ownedTotem(net.minecraft.server.level.ServerPlayer owner) {
        var stack = new net.minecraft.world.item.ItemStack(com.mrgregles.bsp_core.registry.ModItems.SHATTER_TOTEM.get());
        new com.mrgregles.bsp_core.totem.TotemOwner(owner.getUUID(), owner.getGameProfile().getName()).applyTo(stack);
        com.mrgregles.bsp_core.totem.TotemIdentity.ensure(stack);
        return stack;
    }

    @GameTest(template = EMPTY)
    public void bank_balance_copies_never_empty_the_deposit_box(GameTestHelper h) {
        var cached = new com.mrgregles.bsp_core.bank.BankAccount();
        cached.boxSlots = 9;
        cached.boxUntilMs = 123_456L;
        cached.box.setStackInSlot(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND, 12));
        var row = new com.mrgregles.bsp_core.bank.BankAccount(); // what the database sends back: money and switches, no box
        row.pieces = 777;
        row.remoteShops = true;
        cached.copyMoneyFrom(row);
        h.assertTrue(cached.pieces == 777 && cached.remoteShops, "the money and the switches are copied");
        h.assertTrue(cached.boxSlots == 9 && cached.boxUntilMs == 123_456L && cached.box.getStackInSlot(0).getCount() == 12,
                "the box keeps its slots, its rent and its items (a balance change on a network emptied it, and renting then saved it empty)");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void husks_and_stale_copies_never_come_back_as_totems(GameTestHelper h) {
        var server = server(h);
        var ledger = com.mrgregles.bsp_core.data.TotemLedger.get(server);
        var a = survivor(h);
        long now = server.overworld().getGameTime();
        // a husk: dropped as a plain item, never placed
        var husk = ownedTotem(a);
        com.mrgregles.bsp_core.totem.TotemIdentity.spend(husk);
        h.assertFalse(husk.getItem().hasCustomEntity(husk), "a husk drops as a plain item, not the self-placing totem entity");
        h.assertTrue(com.mrgregles.bsp_core.totem.TotemPlacer.placeAt(h.getLevel(), h.absolutePos(new BlockPos(2, 2, 2)), husk) == null, "a husk is never placed");
        // a stale copy on the ground turns into a husk and is not reported
        var live = ownedTotem(a);
        UUID id = com.mrgregles.bsp_core.totem.TotemIdentity.id(live);
        ledger.seen(id, com.mrgregles.bsp_core.totem.TotemIdentity.instance(live), a.getUUID(), com.mrgregles.bsp_core.data.TotemLedger.HELD, live.getTag(), now);
        var old = live.copy();
        ledger.reissue(id, now);
        var p = h.absolutePos(new BlockPos(3, 3, 3));
        var entity = new com.mrgregles.bsp_core.totem.ShatterTotemItemEntity(h.getLevel(), p.getX() + 0.5, p.getY(), p.getZ() + 0.5, old);
        h.getLevel().addFreshEntity(entity);
        h.assertTrue(com.mrgregles.bsp_core.totem.TotemIdentity.isSpent(entity.getItem()), "a stale copy lying on the ground is a husk at once");
        h.assertTrue(ledger.sighting(id).where() == com.mrgregles.bsp_core.data.TotemLedger.HELD, "and the ledger still has the real one in its holder's hands");
        entity.destroy();
        // a retired (forgotten, destroyed) totem's copies are stale too
        var gone = ownedTotem(a);
        UUID goneId = com.mrgregles.bsp_core.totem.TotemIdentity.id(gone);
        ledger.seen(goneId, com.mrgregles.bsp_core.totem.TotemIdentity.instance(gone), a.getUUID(), com.mrgregles.bsp_core.data.TotemLedger.HELD, null, now);
        ledger.forget(goneId);
        h.assertTrue(ledger.stale(goneId, com.mrgregles.bsp_core.totem.TotemIdentity.instance(gone)), "a copy of a forgotten totem is stale, never live again");
        // two stacks of one totem in an inventory (a creative clone): one stays live
        var one = ownedTotem(a);
        a.getInventory().setItem(0, one);
        a.getInventory().setItem(1, one.copy());
        com.mrgregles.bsp_core.event.TotemRestrictionHandler.trackIdentity(a);
        h.assertTrue(com.mrgregles.bsp_core.totem.TotemInventories.isTotem(a.getInventory().getItem(0)) && !com.mrgregles.bsp_core.totem.TotemInventories.isTotem(a.getInventory().getItem(1)),
                "the second stack of the same totem is a husk");
        a.getInventory().clearContent();
        ledger.forget(id);
        ledger.forget(com.mrgregles.bsp_core.totem.TotemIdentity.id(one));
        h.succeed();
    }

    // ends with ledger.retireAll(), which retires every totem on the test server: in the default batch it retired the totems of tests
    // running beside it (placing_a_totem_never_reissues_it failed once the batch layout put them together). The lottery batch holds no
    // totem; a new batch name would reorder the batches (see the chamber_spawn note in the vault Task Queue).
    @GameTest(template = EMPTY, batch = "lottery_draw")
    public void totems_survive_death_the_crafting_grid_a_kill_and_the_season_end(GameTestHelper h) {
        var server = server(h);
        var ledger = com.mrgregles.bsp_core.data.TotemLedger.get(server);
        long now = server.overworld().getGameTime();
        // the 2x2 crafting grid is part of the player's hands
        var a = survivor(h);
        var inGrid = ownedTotem(a);
        UUID gridId = com.mrgregles.bsp_core.totem.TotemIdentity.id(inGrid);
        a.inventoryMenu.getCraftSlots().setItem(0, inGrid);
        com.mrgregles.bsp_core.event.TotemRestrictionHandler.trackIdentity(a);
        var seen = ledger.sighting(gridId);
        h.assertTrue(seen != null && seen.where() == com.mrgregles.bsp_core.data.TotemLedger.HELD && a.getUUID().equals(seen.holder()), "a totem in the crafting grid is seen as held");
        var removed = com.mrgregles.bsp_core.totem.TotemInventories.removeAll(a);
        h.assertTrue(removed.size() == 1 && a.inventoryMenu.getCraftSlots().getItem(0).isEmpty(), "and is taken with the rest when totems are removed");
        // dying in a zone (or on a no-totem server): kept for the respawn, never reissued into the dead entity
        var b = survivor(h);
        var kept = ownedTotem(b);
        UUID keptId = com.mrgregles.bsp_core.totem.TotemIdentity.id(kept);
        b.getInventory().setItem(0, kept);
        com.mrgregles.bsp_core.event.TotemRestrictionHandler.trackIdentity(b);
        com.mrgregles.bsp_core.zone.ZoneHandler.holdTotems(b);
        h.assertTrue(ledger.sighting(keptId).where() == com.mrgregles.bsp_core.data.TotemLedger.IN_TRANSIT, "held through death: in transit");
        h.assertFalse(ledger.lostHeld(now + 1000, 60).contains(keptId), "so never counted as lost");
        com.mrgregles.bsp_core.zone.ZoneHandler.takeHeld(b);
        var c = survivor(h);
        UUID deadId = UUID.randomUUID();
        ledger.seen(deadId, UUID.randomUUID(), c.getUUID(), com.mrgregles.bsp_core.data.TotemLedger.HELD, null, now);
        c.setHealth(0);
        h.assertTrue(com.mrgregles.bsp_core.event.TotemRestrictionHandler.lost(c, ledger, deadId, now + 100) == null, "a dead holder gets nothing reissued (it would stay with the dead entity)");
        // a dropped totem killed or cleared away is placed where it lay
        var d = survivor(h);
        var dropped = ownedTotem(d);
        UUID dropId = com.mrgregles.bsp_core.totem.TotemIdentity.id(dropped);
        var at = h.absolutePos(new BlockPos(4, 2, 4));
        var entity = new com.mrgregles.bsp_core.totem.ShatterTotemItemEntity(h.getLevel(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, dropped);
        h.getLevel().addFreshEntity(entity);
        entity.kill();
        var after = ledger.sighting(dropId);
        h.assertTrue(after != null && after.where() == com.mrgregles.bsp_core.data.TotemLedger.PLACED, "killed on the ground: placed, not lost");
        h.assertFalse(entity.canChangeDimensions(), "and it never goes through a portal");
        // the season's end: nothing held is reissued afterwards, and old copies are husks
        UUID held = UUID.randomUUID(), inst = UUID.randomUUID();
        ledger.seen(held, inst, a.getUUID(), com.mrgregles.bsp_core.data.TotemLedger.HELD, null, now);
        ledger.retireAll();
        h.assertFalse(ledger.lostHeld(now + 1000, 60).contains(held), "after the season's end no old totem counts as lost");
        h.assertTrue(ledger.stale(held, inst), "and a copy of one is stale");
        for (var pos : new java.util.ArrayList<>(ledger.placedFor(d.getUUID()))) {
            h.getLevel().removeBlock(pos.pos(), false);
            ledger.recordRemoved(pos);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void owed_items_are_kept_here_when_the_database_cannot_take_them_and_arrivals_adopt_their_instance(GameTestHelper h) {
        var server = server(h);
        UUID player = UUID.randomUUID();
        var stack = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.EMERALD, 5);
        com.mrgregles.bsp_core.storage.NetworkStorage.addPending(player, List.of(stack.save(new net.minecraft.nbt.CompoundTag()).toString()));
        var owed = com.mrgregles.bsp_core.admin.SeasonData.get(server).pendingItems.get(player);
        h.assertTrue(owed != null && owed.size() == 1 && owed.get(0).getCount() == 5, "no database: the items wait in this world's records, never dropped on the floor");
        com.mrgregles.bsp_core.admin.SeasonData.get(server).pendingItems.remove(player);
        // a totem placed back from the database carries the real instance: the ledger takes it over
        var a = survivor(h);
        var totem = ownedTotem(a);
        UUID id = com.mrgregles.bsp_core.totem.TotemIdentity.id(totem);
        var ledger = com.mrgregles.bsp_core.data.TotemLedger.get(server);
        ledger.seen(id, UUID.randomUUID(), a.getUUID(), com.mrgregles.bsp_core.data.TotemLedger.HELD, null, server.overworld().getGameTime()); // an older instance remembered here
        com.mrgregles.bsp_core.totem.TotemPlacer.adopt(server, totem);
        h.assertTrue(com.mrgregles.bsp_core.totem.TotemIdentity.instance(totem).equals(ledger.currentInstance(id)), "the arriving instance is the current one, so its block is not stale");
        ledger.forget(id);
        h.assertFalse(com.mrgregles.bsp_core.storage.NetworkStorage.down(), "a local test world is never 'down'");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void network_records_name_this_server_and_full_reads_drop_teams_gone_elsewhere(GameTestHelper h) {
        var server = server(h);
        var a = survivor(h);
        com.mrgregles.bsp_core.data.PlayerPersistent.setLastMainPosition(a, net.minecraft.world.level.Level.OVERWORLD, new BlockPos(1, 64, 2));
        String tagged = com.mrgregles.bsp_core.data.PlayerPersistent.get(a).getString("bsp_core:LastMainServer");
        h.assertTrue(tagged.equals(com.mrgregles.bsp_core.BSPConfig.getOr(com.mrgregles.bsp_core.BSPConfig.STORAGE_SERVER_ID, "server")) && !tagged.equals("local"),
                "a record is tagged with this server's configured id, never \"local\" (what the bank says while the database connects): " + tagged);
        h.assertTrue(com.mrgregles.bsp_core.data.PlayerPersistent.getLastMainPosition(a).isPresent(), "and this server reads it back");
        // a full read of the teams drops one the database no longer has (disbanded while its message was missed)
        h.assertTrue(com.mrgregles.bsp_core.team.Teams.create(a, teamName("Wren"), net.minecraft.ChatFormatting.GREEN).ok(), "made");
        var team = com.mrgregles.bsp_core.team.Teams.teamOf(server, a.getUUID());
        var member = team.members().get(a.getUUID()).copy();
        h.assertTrue(member.name.equals(a.getGameProfile().getName()) && member != team.members().get(a.getUUID()), "the storage thread gets a copy of a member, never the live one");
        com.mrgregles.bsp_core.team.TeamSync.apply(server, List.of(), null, false);
        h.assertTrue(com.mrgregles.bsp_core.team.Teams.teamOf(server, a.getUUID()) != null, "without pruning a full read keeps it");
        com.mrgregles.bsp_core.team.TeamSync.apply(server, List.of(), null, true);
        h.assertTrue(com.mrgregles.bsp_core.team.Teams.teamOf(server, a.getUUID()) == null, "pruned: gone here too");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void old_season_totems_are_husks_and_removed_placed_totems_go_back_to_their_owner(GameTestHelper h) {
        var server = server(h);
        var ledger = com.mrgregles.bsp_core.data.TotemLedger.get(server);
        var a = survivor(h);
        int season = com.mrgregles.bsp_core.admin.SeasonData.get(server).number;
        // a totem made now carries this season; one from before it is a husk wherever it turns up
        var fresh = new net.minecraft.world.item.ItemStack(com.mrgregles.bsp_core.registry.ModItems.SHATTER_TOTEM.get());
        com.mrgregles.bsp_core.totem.TotemIdentity.ensure(fresh);
        h.assertTrue(com.mrgregles.bsp_core.totem.TotemIdentity.season(fresh) == season && !com.mrgregles.bsp_core.totem.TotemIdentity.oldSeason(fresh, server), "a new totem is stamped with the season in progress");
        var old = ownedTotem(a);
        com.mrgregles.bsp_core.totem.TotemIdentity.stampSeason(old, season - 1);
        h.assertTrue(com.mrgregles.bsp_core.totem.TotemIdentity.oldSeason(old, server), "a totem from an earlier season is old");
        a.getInventory().setItem(0, old);
        com.mrgregles.bsp_core.event.TotemRestrictionHandler.trackIdentity(a);
        h.assertTrue(com.mrgregles.bsp_core.totem.TotemIdentity.isSpent(a.getInventory().getItem(0)), "in an inventory it turns into a husk");
        var placeOld = ownedTotem(a);
        com.mrgregles.bsp_core.totem.TotemIdentity.stampSeason(placeOld, season - 1);
        h.assertTrue(com.mrgregles.bsp_core.totem.TotemPlacer.placeAt(h.getLevel(), h.absolutePos(new BlockPos(1, 2, 1)), placeOld) == null, "it is never placed");
        var tagged = new net.minecraft.nbt.CompoundTag();
        tagged.putInt(com.mrgregles.bsp_core.totem.TotemIdentity.TAG_SEASON, 7);
        var copied = new net.minecraft.nbt.CompoundTag();
        com.mrgregles.bsp_core.totem.TotemIdentity.copy(tagged, copied);
        h.assertTrue(copied.getInt(com.mrgregles.bsp_core.totem.TotemIdentity.TAG_SEASON) == 7, "the stamp goes with the totem into its block and back out");
        a.getInventory().clearContent();
        // a placed totem removed without a pickup (a command, a world edit) goes back to its owner
        var placed = ownedTotem(a);
        UUID id = com.mrgregles.bsp_core.totem.TotemIdentity.id(placed);
        var pos = com.mrgregles.bsp_core.totem.TotemPlacer.placeAt(h.getLevel(), h.absolutePos(new BlockPos(5, 2, 5)), placed);
        h.assertTrue(pos != null && ledger.sighting(id).where() == com.mrgregles.bsp_core.data.TotemLedger.PLACED, "placed");
        h.getLevel().removeBlock(pos, false);
        var after = ledger.sighting(id);
        h.assertTrue(after != null && after.where() == com.mrgregles.bsp_core.data.TotemLedger.HELD && a.getUUID().equals(after.holder()), "removed: counted as lost from its owner's hands");
        long now = server.overworld().getGameTime();
        h.assertTrue(ledger.lostHeld(now, 60).contains(id), "so it is reissued to them");
        ledger.forget(id);
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void an_admin_destroyed_totem_leaves_no_record_and_never_comes_back(GameTestHelper h) {
        var server = server(h);
        var ledger = com.mrgregles.bsp_core.data.TotemLedger.get(server);
        var season = com.mrgregles.bsp_core.admin.SeasonData.get(server);
        var a = survivor(h);
        var totem = ownedTotem(a);
        UUID id = com.mrgregles.bsp_core.totem.TotemIdentity.id(totem), instance = com.mrgregles.bsp_core.totem.TotemIdentity.instance(totem);
        a.getInventory().setItem(0, totem);
        com.mrgregles.bsp_core.event.TotemRestrictionHandler.trackIdentity(a);
        h.assertTrue(ledger.sighting(id) != null && ledger.sighting(id).where() == com.mrgregles.bsp_core.data.TotemLedger.HELD, "held and recorded");
        // records that could bring it back: a logout placement, a death in a zone, an owed copy here
        com.mrgregles.bsp_core.data.PlayerPersistent.addLogoutPlaced(a, new com.mrgregles.bsp_core.data.PlayerPersistent.LogoutPlaced(net.minecraft.world.level.Level.OVERWORLD, new BlockPos(0, 64, 0), id, instance, System.currentTimeMillis()));
        var kept = totem.copy();
        var data = com.mrgregles.bsp_core.data.PlayerPersistent.get(a);
        var heldList = new net.minecraft.nbt.ListTag();
        heldList.add(kept.save(new net.minecraft.nbt.CompoundTag()));
        data.put("bsp_core:ZoneHeldTotems", heldList);
        var other = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BREAD);
        season.pendingItems.put(a.getUUID(), new ArrayList<>(List.of(totem.copy(), other)));
        // the editor took it out of the inventory, then told BSP-Core
        var taken = a.getInventory().removeItemNoUpdate(0);
        com.mrgregles.bsp_core.totem.TotemWipe.destroyed(server, taken, "TestAdmin", a); // what BspTotems.destroyed does, with the test player handed in
        var s = ledger.sighting(id);
        h.assertTrue(s != null && s.where() == com.mrgregles.bsp_core.data.TotemLedger.RETIRED && ledger.stale(id, instance), "retired: never held, any copy is a husk");
        long now = server.overworld().getGameTime();
        h.assertFalse(ledger.lostHeld(now + 10_000, 60).contains(id), "no lost-totem rule gives it back");
        h.assertTrue(com.mrgregles.bsp_core.data.PlayerPersistent.takeLogoutPlaced(a).isEmpty(), "its logout placement is gone");
        h.assertTrue(com.mrgregles.bsp_core.zone.ZoneHandler.takeHeld(a).isEmpty(), "and the copy kept through a death");
        var owed = season.pendingItems.get(a.getUUID());
        h.assertTrue(owed != null && owed.size() == 1 && owed.get(0).is(net.minecraft.world.item.Items.BREAD), "the owed copy is gone, the bread stays");
        season.pendingItems.remove(a.getUUID());
        String snbt = totem.save(new net.minecraft.nbt.CompoundTag()).toString();
        h.assertTrue(snbt.contains(com.mrgregles.bsp_core.storage.NetworkStorage.pendingNeedle(id)), "the database rows are found by the id as stored: " + com.mrgregles.bsp_core.storage.NetworkStorage.pendingNeedle(id));
        // a copy that turns up later is a husk
        var copy = totem.copy();
        a.getInventory().setItem(1, copy);
        com.mrgregles.bsp_core.event.TotemRestrictionHandler.trackIdentity(a);
        h.assertTrue(com.mrgregles.bsp_core.totem.TotemIdentity.isSpent(a.getInventory().getItem(1)), "a copy found later is a husk");
        a.getInventory().clearContent();
        // twice: no harm
        com.mrgregles.bsp_core.api.BspTotems.destroyed(server, totem.copy(), "TestAdmin");
        h.assertTrue(ledger.sighting(id).where() == com.mrgregles.bsp_core.data.TotemLedger.RETIRED, "a second call changes nothing");
        // a husk and a plain item change nothing
        var b = survivor(h);
        var live = ownedTotem(b);
        UUID liveId = com.mrgregles.bsp_core.totem.TotemIdentity.id(live);
        b.getInventory().setItem(0, live);
        com.mrgregles.bsp_core.event.TotemRestrictionHandler.trackIdentity(b);
        var husk = live.copy();
        com.mrgregles.bsp_core.totem.TotemIdentity.spend(husk);
        com.mrgregles.bsp_core.api.BspTotems.destroyed(server, husk, "TestAdmin");
        com.mrgregles.bsp_core.api.BspTotems.destroyed(server, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND), "TestAdmin");
        com.mrgregles.bsp_core.api.BspTotems.destroyed(server, net.minecraft.world.item.ItemStack.EMPTY, "TestAdmin");
        var still = ledger.sighting(liveId);
        h.assertTrue(still != null && still.where() == com.mrgregles.bsp_core.data.TotemLedger.HELD && b.getUUID().equals(still.holder()), "a husk or another item changes nothing");
        b.getInventory().clearContent();
        ledger.forget(liveId);
        // the signature BSP-InventorySync looks up by reflection
        try {
            var m = com.mrgregles.bsp_core.api.BspTotems.class.getMethod("destroyed", net.minecraft.server.MinecraftServer.class, net.minecraft.world.item.ItemStack.class, String.class);
            h.assertTrue(java.lang.reflect.Modifier.isStatic(m.getModifiers()) && m.getReturnType() == void.class, "public static void destroyed(MinecraftServer, ItemStack, String)");
        } catch (NoSuchMethodException e) {
            h.fail("BspTotems.destroyed(MinecraftServer, ItemStack, String) not found");
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void team_board_keeps_the_last_lines_and_a_pinned_note(GameTestHelper h) {
        var server = server(h);
        var a = survivor(h);
        var b = survivor(h);
        h.assertTrue(com.mrgregles.bsp_core.team.Teams.create(a, teamName("Fox"), net.minecraft.ChatFormatting.LIGHT_PURPLE).ok(), "made");
        for (int i = 1; i <= 55; i++) {
            h.assertTrue(com.mrgregles.bsp_core.team.Teams.post(a, "line " + i).ok(), "posted " + i);
        }
        var team = com.mrgregles.bsp_core.team.Teams.teamOf(server, a.getUUID());
        h.assertTrue(team.messages().size() == 50 && team.messages().get(0).text().equals("line 6") && team.messages().get(49).text().equals("line 55"), "the board keeps the last fifty");
        h.assertTrue(team.unread(a.getUUID()) == 0, "your own lines are read");
        h.assertTrue(com.mrgregles.bsp_core.team.Teams.invite(a, b).ok() && com.mrgregles.bsp_core.team.Teams.accept(b).ok(), "b joins");
        h.assertTrue(team.unread(b.getUUID()) == 0, "what was there before you joined is not new");
        com.mrgregles.bsp_core.team.Teams.post(a, "after");
        com.mrgregles.bsp_core.team.Teams.post(a, "b joined");
        h.assertTrue(team.unread(b.getUUID()) == 2, "two new lines for b");
        com.mrgregles.bsp_core.team.Teams.markRead(server, b.getUUID());
        h.assertTrue(team.unread(b.getUUID()) == 0, "read once the board was opened");
        h.assertFalse(com.mrgregles.bsp_core.team.Teams.post(b, "   ").ok(), "an empty line is refused");
        h.assertFalse(com.mrgregles.bsp_core.team.Teams.pin(b, "mine").ok(), "only the leader pins");
        h.assertTrue(com.mrgregles.bsp_core.team.Teams.pin(a, "Meet at the hub").ok() && team.pinned() != null && team.pinned().text().equals("Meet at the hub"), "the leader pins a note");
        h.assertTrue(com.mrgregles.bsp_core.team.Teams.pin(a, "").ok() && team.pinned() == null, "an empty note takes it down");
        // the board survives a save and load
        var copy = com.mrgregles.bsp_core.team.Team.load(team.save());
        h.assertTrue(copy.messages().size() == 50 && copy.members().size() == 2 && copy.unread(b.getUUID()) == 0 && copy.colour == net.minecraft.ChatFormatting.LIGHT_PURPLE, "saved and loaded whole");
        h.assertTrue(com.mrgregles.bsp_core.team.Teams.disband(a).ok(), "disbanding");
        h.succeed();
    }
    @GameTest(template = EMPTY)
    public void teammates_share_access_to_each_others_totems(GameTestHelper h) {
        var server = server(h);
        var a = survivor(h);
        var b = survivor(h);
        var c = survivor(h);
        BlockPos pos = new BlockPos(6, 1, 6);
        h.setBlock(pos, com.mrgregles.bsp_core.registry.ModBlocks.SHATTER_TOTEM.get());
        var totem = entity(h, pos, com.mrgregles.bsp_core.totem.ShatterTotemBlockEntity.class);
        totem.setOwner(new com.mrgregles.bsp_core.totem.TotemOwner(a.getUUID(), a.getGameProfile().getName()));
        BlockPos at = h.absolutePos(pos);
        b.setPos(at.getX() + 2.5, at.getY(), at.getZ() + 0.5);
        int[] flags = {com.mrgregles.bsp_core.totem.TotemAccess.UPGRADES, com.mrgregles.bsp_core.totem.TotemAccess.ALARM, com.mrgregles.bsp_core.totem.TotemAccess.WARD, com.mrgregles.bsp_core.totem.TotemAccess.MACHINES};
        for (int f : flags) {
            h.assertFalse(totem.hasAccess(b.getUUID(), f), "a stranger has no flag " + f);
        }
        h.assertFalse(totem.mayUpgrade(b), "a stranger may not upgrade");
        h.assertFalse(com.mrgregles.bsp_core.plasma.PlasmaAccess.of(totem).users.contains(b.getUUID()), "nor use the machines");
        h.assertTrue(com.mrgregles.bsp_core.compass.TotemCompassItem.isRival(server, b.getUUID(), a.getUUID()), "the compass counts them as rivals");
        h.assertTrue(com.mrgregles.bsp_core.team.Teams.create(a, teamName("Keep"), net.minecraft.ChatFormatting.BLUE).ok(), "a makes a team");
        h.assertTrue(com.mrgregles.bsp_core.team.Teams.invite(a, b).ok() && com.mrgregles.bsp_core.team.Teams.accept(b).ok(), "b joins");
        h.assertTrue(totem.isTeammate(b.getUUID()) && !totem.isTeammate(a.getUUID()) && !totem.isTeammate(c.getUUID()), "b is the owner's teammate, the owner and c are not");
        for (int f : flags) {
            h.assertTrue(totem.hasAccess(b.getUUID(), f), "a teammate has flag " + f);
        }
        h.assertTrue(totem.mayUpgrade(b), "a teammate may upgrade");
        var access = com.mrgregles.bsp_core.plasma.PlasmaAccess.of(totem);
        h.assertTrue(access.editors.contains(b.getUUID()) && access.users.contains(b.getUUID()) && access.alarmSafe.contains(b.getUUID()) && access.wardSafe.contains(b.getUUID()), "and reaches the machines, alarm and ward");
        h.assertFalse(access.users.contains(c.getUUID()), "an outsider does not");
        h.assertTrue(totem.getUpdateTag().getList("Teammates", net.minecraft.nbt.Tag.TAG_INT_ARRAY).size() == 1, "the client is told who the teammates are");
        totem.tryStartSteal(b);
        h.assertTrue(totem.getSteal().isEmpty(), "a teammate cannot start a steal");
        h.assertFalse(com.mrgregles.bsp_core.compass.TotemCompassItem.isRival(server, b.getUUID(), a.getUUID()), "the compass ignores a teammate's totem");
        h.assertTrue(com.mrgregles.bsp_core.compass.TotemCompassItem.isRival(server, c.getUUID(), a.getUUID()), "an outsider is still a rival");
        h.assertTrue(com.mrgregles.bsp_core.team.Teams.leave(b).ok(), "b leaves");
        h.assertFalse(totem.hasAccess(b.getUUID(), com.mrgregles.bsp_core.totem.TotemAccess.UPGRADES) || totem.mayUpgrade(b), "and the access is gone at once");
        h.assertTrue(totem.getUpdateTag().getList("Teammates", net.minecraft.nbt.Tag.TAG_INT_ARRAY).isEmpty(), "the client learns that too");
        h.assertTrue(com.mrgregles.bsp_core.team.Teams.disband(a).ok(), "disbanding");
        h.setBlock(pos, Blocks.AIR);
        h.succeed();
    }
    @GameTest(template = EMPTY)
    public void team_screen_view_and_actions_round_trip(GameTestHelper h) {
        var server = server(h);
        var a = survivor(h);
        var b = survivor(h);
        var A = com.mrgregles.bsp_core.network.TeamActionPacket.Action.class;
        var none = com.mrgregles.bsp_core.network.TeamViewPacket.of(a, true);
        h.assertTrue(none.open() && !none.hasTeam() && none.enabled() && none.maxMembers() == 5, "no team yet: an empty view that opens the screen");
        String name = teamName("Lynx");
        com.mrgregles.bsp_core.team.TeamActions.apply(a, com.mrgregles.bsp_core.network.TeamActionPacket.text(com.mrgregles.bsp_core.network.TeamActionPacket.Action.CREATE, name, net.minecraft.ChatFormatting.GOLD.getId()));
        var va = com.mrgregles.bsp_core.network.TeamViewPacket.of(a, false);
        h.assertTrue(va.hasTeam() && va.name().equals(name) && va.colour() == net.minecraft.ChatFormatting.GOLD.getId() && va.leader() && va.members().size() == 1 && va.members().get(0).leader(), "CREATE made the team as asked: " + va);
        h.assertTrue(com.mrgregles.bsp_core.team.Teams.invite(a, b).ok(), "invited");
        va = com.mrgregles.bsp_core.network.TeamViewPacket.of(a, false);
        h.assertTrue(va.candidates().size() == 1 && va.candidates().get(0).id().equals(b.getUUID()) && va.candidates().get(0).waitSeconds() > 0 && va.candidates().get(0).waitSeconds() <= 60, "the invite view shows b waiting: " + va.candidates());
        h.assertTrue(com.mrgregles.bsp_core.team.Teams.accept(b).ok(), "b joins");
        com.mrgregles.bsp_core.team.TeamActions.apply(a, com.mrgregles.bsp_core.network.TeamActionPacket.text(com.mrgregles.bsp_core.network.TeamActionPacket.Action.POST, "first", 0));
        com.mrgregles.bsp_core.team.TeamActions.apply(a, com.mrgregles.bsp_core.network.TeamActionPacket.text(com.mrgregles.bsp_core.network.TeamActionPacket.Action.POST, "second", 0));
        var vb = com.mrgregles.bsp_core.network.TeamViewPacket.of(b, false);
        h.assertTrue(vb.hasTeam() && !vb.leader() && vb.members().size() == 2 && vb.unread() == 2 && vb.lines().size() == 2 && vb.lines().get(0).fresh() && vb.lines().get(1).text().equals("second"), "b sees two new lines: " + vb);
        h.assertTrue(vb.members().stream().allMatch(m -> m.state() == com.mrgregles.bsp_core.network.TeamViewPacket.OFFLINE && m.totems() == 0), "mock players count as offline with no totems");
        com.mrgregles.bsp_core.team.TeamActions.apply(b, com.mrgregles.bsp_core.network.TeamActionPacket.of(com.mrgregles.bsp_core.network.TeamActionPacket.Action.MARK_READ));
        vb = com.mrgregles.bsp_core.network.TeamViewPacket.of(b, false);
        h.assertTrue(vb.unread() == 0 && vb.lines().stream().noneMatch(com.mrgregles.bsp_core.network.TeamViewPacket.Line::fresh), "read after MARK_READ");
        com.mrgregles.bsp_core.team.TeamActions.apply(a, com.mrgregles.bsp_core.network.TeamActionPacket.text(com.mrgregles.bsp_core.network.TeamActionPacket.Action.PIN, "Meet at the hub", 0));
        String renamed = teamName("Puma");
        com.mrgregles.bsp_core.team.TeamActions.apply(a, com.mrgregles.bsp_core.network.TeamActionPacket.text(com.mrgregles.bsp_core.network.TeamActionPacket.Action.RENAME, renamed, 0));
        com.mrgregles.bsp_core.team.TeamActions.apply(a, com.mrgregles.bsp_core.network.TeamActionPacket.text(com.mrgregles.bsp_core.network.TeamActionPacket.Action.RECOLOUR, "", net.minecraft.ChatFormatting.RED.getId()));
        com.mrgregles.bsp_core.team.TeamActions.apply(a, com.mrgregles.bsp_core.network.TeamActionPacket.of(com.mrgregles.bsp_core.network.TeamActionPacket.Action.CHAT_TOGGLE));
        va = com.mrgregles.bsp_core.network.TeamViewPacket.of(a, false);
        h.assertTrue(va.pinText().equals("Meet at the hub") && va.pinBy().equals(a.getGameProfile().getName()) && va.name().equals(renamed) && va.colour() == net.minecraft.ChatFormatting.RED.getId() && va.chatOn(), "pin, rename, recolour and the chat toggle show in the view: " + va);
        com.mrgregles.bsp_core.team.TeamActions.apply(a, com.mrgregles.bsp_core.network.TeamActionPacket.of(com.mrgregles.bsp_core.network.TeamActionPacket.Action.CHAT_TOGGLE));
        h.assertFalse(com.mrgregles.bsp_core.team.Teams.isChatOn(a.getUUID()), "and toggles back");
        // the view survives the wire
        var buf = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        com.mrgregles.bsp_core.network.TeamViewPacket.encode(va, buf);
        h.assertTrue(com.mrgregles.bsp_core.network.TeamViewPacket.decode(buf).equals(va), "encode and decode give the same view");
        com.mrgregles.bsp_core.team.TeamActions.apply(a, com.mrgregles.bsp_core.network.TeamActionPacket.target(com.mrgregles.bsp_core.network.TeamActionPacket.Action.TRANSFER, b.getUUID()));
        h.assertTrue(com.mrgregles.bsp_core.network.TeamViewPacket.of(b, false).leader() && !com.mrgregles.bsp_core.network.TeamViewPacket.of(a, false).leader(), "the lead moved to b");
        com.mrgregles.bsp_core.team.TeamActions.apply(a, com.mrgregles.bsp_core.network.TeamActionPacket.target(com.mrgregles.bsp_core.network.TeamActionPacket.Action.KICK, b.getUUID()));
        h.assertTrue(com.mrgregles.bsp_core.network.TeamViewPacket.of(a, false).members().size() == 2, "a member cannot remove the leader");
        com.mrgregles.bsp_core.team.TeamActions.apply(b, com.mrgregles.bsp_core.network.TeamActionPacket.target(com.mrgregles.bsp_core.network.TeamActionPacket.Action.KICK, a.getUUID()));
        h.assertFalse(com.mrgregles.bsp_core.network.TeamViewPacket.of(a, false).hasTeam(), "the leader removed a");
        com.mrgregles.bsp_core.team.TeamActions.apply(b, com.mrgregles.bsp_core.network.TeamActionPacket.of(com.mrgregles.bsp_core.network.TeamActionPacket.Action.DISBAND));
        h.assertFalse(com.mrgregles.bsp_core.network.TeamViewPacket.of(b, false).hasTeam(), "and disbanded");
        h.succeed();
    }
    @GameTest(template = EMPTY)
    public void team_invite_arrives_as_a_card_and_a_clickable_line(GameTestHelper h) {
        var server = server(h);
        var a = survivor(h);
        var b = survivor(h);
        var c = survivor(h);
        h.assertTrue(com.mrgregles.bsp_core.team.Teams.create(a, teamName("Hawk"), net.minecraft.ChatFormatting.GREEN).ok(), "made");
        h.assertTrue(com.mrgregles.bsp_core.team.Teams.invite(a, b).ok(), "invited (the card, the chime and the chat line went to b)");
        var invite = com.mrgregles.bsp_core.team.Teams.pending(b.getUUID()).orElseThrow();
        h.assertTrue(invite.id() > 0 && invite.inviter().equals(a.getUUID()), "the invite carries an id for the card");
        var team = com.mrgregles.bsp_core.team.Teams.teamOf(server, a.getUUID());
        var line = com.mrgregles.bsp_core.team.TeamPrompts.chatLine(invite, team);
        java.util.List<String> clicks = new java.util.ArrayList<>();
        line.visit((style, text) -> {
            if (style.getClickEvent() != null) {
                clicks.add(style.getClickEvent().getValue());
            }
            return java.util.Optional.empty();
        }, net.minecraft.network.chat.Style.EMPTY);
        h.assertTrue(clicks.equals(java.util.List.of(com.mrgregles.bsp_core.team.TeamPrompts.ACCEPT_COMMAND, com.mrgregles.bsp_core.team.TeamPrompts.DECLINE_COMMAND)), "Accept and Decline click the two commands: " + clicks);
        // the card packet survives the wire, and a clear is a clear
        var packet = new com.mrgregles.bsp_core.network.TeamPromptPacket(invite.id(), false, com.mrgregles.bsp_core.network.TeamPromptPacket.TEAM_INVITE, a.getUUID(), "A", team.name, team.colour.getId(), 1, 5, "A", "", 60);
        var buf = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        com.mrgregles.bsp_core.network.TeamPromptPacket.encode(packet, buf);
        h.assertTrue(com.mrgregles.bsp_core.network.TeamPromptPacket.decode(buf).equals(packet), "encode and decode agree");
        h.assertTrue(com.mrgregles.bsp_core.network.TeamPromptPacket.clear(7).clear() && com.mrgregles.bsp_core.network.TeamPromptPacket.clear(7).id() == 7, "a clear names its card");
        // the chat line's clicks go through the player command
        server.getCommands().performPrefixedCommand(b.createCommandSourceStack(), "bspteam accept");
        h.assertTrue(com.mrgregles.bsp_core.api.BspTeams.sameTeam(server, a.getUUID(), b.getUUID()), "clicking Accept joined b");
        h.assertTrue(com.mrgregles.bsp_core.team.Teams.invite(a, c).ok(), "c invited");
        server.getCommands().performPrefixedCommand(c.createCommandSourceStack(), "bspteam decline");
        h.assertTrue(com.mrgregles.bsp_core.team.Teams.pending(c.getUUID()).isEmpty() && com.mrgregles.bsp_core.api.BspTeams.teamOf(server, c.getUUID()).isEmpty(), "clicking Decline cleared the invite");
        server.getCommands().performPrefixedCommand(c.createCommandSourceStack(), "bspteam accept");
        h.assertTrue(com.mrgregles.bsp_core.api.BspTeams.teamOf(server, c.getUUID()).isEmpty(), "a stale click joins nothing");
        h.assertTrue(com.mrgregles.bsp_core.team.Teams.disband(a).ok(), "disbanding");
        h.succeed();
    }
    @GameTest(template = EMPTY)
    public void team_chat_goes_to_the_board_when_switched_on(GameTestHelper h) {
        var server = server(h);
        var a = survivor(h);
        var b = survivor(h);
        h.assertTrue(com.mrgregles.bsp_core.team.Teams.create(a, teamName("Wren"), net.minecraft.ChatFormatting.YELLOW).ok(), "made");
        h.assertTrue(com.mrgregles.bsp_core.team.Teams.invite(a, b).ok() && com.mrgregles.bsp_core.team.Teams.accept(b).ok(), "b joins");
        var team = com.mrgregles.bsp_core.team.Teams.teamOf(server, a.getUUID());
        // channel off: a chat line goes to everyone and the board stays empty
        var everyone = new net.minecraftforge.event.ServerChatEvent(a, "hello all", net.minecraft.network.chat.Component.literal("hello all"));
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(everyone);
        h.assertFalse(everyone.isCanceled(), "with the channel off the line is not taken");
        h.assertTrue(team.messages().isEmpty(), "and nothing is on the board");
        // channel on: the line is taken and lands on the board
        h.assertTrue(com.mrgregles.bsp_core.team.TeamChat.toggle(a), "TEAM CHAT on");
        var toTeam = new net.minecraftforge.event.ServerChatEvent(a, "hello team", net.minecraft.network.chat.Component.literal("hello team"));
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(toTeam);
        h.assertTrue(toTeam.isCanceled(), "with the channel on the line is taken from everyone");
        h.assertTrue(team.messages().size() == 1 && team.messages().get(0).text().equals("hello team") && team.messages().get(0).author().equals(a.getUUID()), "and is on the board");
        h.assertTrue(team.unread(b.getUUID()) == 1, "new to b");
        // /t sends one line without switching
        h.assertFalse(com.mrgregles.bsp_core.team.TeamChat.toggle(a), "TEAM CHAT off again");
        server.getCommands().performPrefixedCommand(b.createCommandSourceStack(), "t on my way");
        h.assertTrue(team.messages().size() == 2 && team.messages().get(1).text().equals("on my way") && team.messages().get(1).author().equals(b.getUUID()), "/t posted b's line");
        h.assertFalse(com.mrgregles.bsp_core.team.Teams.isChatOn(b.getUUID()), "without switching b's channel");
        // the login summary: new lines and the pinned note (posting your own line counts the board as read up to it)
        h.assertTrue(team.unread(b.getUUID()) == 0, "b's own line marked the board read for b");
        h.assertTrue(com.mrgregles.bsp_core.team.Teams.post(a, "one more").ok() && com.mrgregles.bsp_core.team.Teams.pin(a, "Bring lava").ok(), "a posts again and pins");
        var summary = com.mrgregles.bsp_core.team.TeamChat.loginSummary(team, b.getUUID());
        h.assertTrue(summary.size() == 2, "b hears two things: " + summary);
        var first = (net.minecraft.network.chat.contents.TranslatableContents) summary.get(0).getContents();
        var second = (net.minecraft.network.chat.contents.TranslatableContents) summary.get(1).getContents();
        h.assertTrue(first.getKey().equals("message.bsp_core.team.unread") && first.getArgs()[0].equals(1), "one new line: " + first.getKey() + " " + java.util.Arrays.toString(first.getArgs()));
        h.assertTrue(second.getKey().equals("message.bsp_core.team.pinned_login") && second.getArgs()[1].equals("Bring lava"), "and the note");
        com.mrgregles.bsp_core.team.Teams.markRead(server, b.getUUID());
        h.assertTrue(com.mrgregles.bsp_core.team.TeamChat.loginSummary(team, b.getUUID()).size() == 1, "read: only the note");
        // leaving switches the channel off
        h.assertTrue(com.mrgregles.bsp_core.team.TeamChat.toggle(b) && com.mrgregles.bsp_core.team.Teams.leave(b).ok() && !com.mrgregles.bsp_core.team.Teams.isChatOn(b.getUUID()), "leaving turns TEAM CHAT off");
        var afterwards = new net.minecraftforge.event.ServerChatEvent(b, "free again", net.minecraft.network.chat.Component.literal("free again"));
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(afterwards);
        h.assertFalse(afterwards.isCanceled(), "and b's chat reaches everyone");
        h.assertTrue(com.mrgregles.bsp_core.team.Teams.disband(a).ok(), "disbanding");
        h.succeed();
    }
    @GameTest(template = EMPTY)
    public void team_read_from_the_network_replaces_the_local_copy(GameTestHelper h) {
        var server = server(h);
        var a = survivor(h);
        var b = survivor(h);
        var c = survivor(h);
        h.assertTrue(com.mrgregles.bsp_core.team.Teams.create(a, teamName("Elk"), net.minecraft.ChatFormatting.DARK_GREEN).ok(), "made locally");
        h.assertTrue(com.mrgregles.bsp_core.team.Teams.invite(a, b).ok() && com.mrgregles.bsp_core.team.Teams.accept(b).ok(), "b joins locally");
        var local = com.mrgregles.bsp_core.team.Teams.teamOf(server, a.getUUID());
        com.mrgregles.bsp_core.team.Teams.post(a, "before");
        // what another server would have written: c joined there, a line was posted there, the name changed there
        var fresh = com.mrgregles.bsp_core.team.Team.load(local.save());
        fresh.members().put(c.getUUID(), new com.mrgregles.bsp_core.team.Team.Member(c.getGameProfile().getName(), System.currentTimeMillis(), fresh.messageSeq()));
        fresh.members().get(c.getUUID()).onlineServer = "survival-2";
        fresh.messages().add(new com.mrgregles.bsp_core.team.Team.Message(fresh.messageSeq() + 1, System.currentTimeMillis(), c.getUUID(), c.getGameProfile().getName(), "hello from survival-2"));
        fresh.setMessageSeq(fresh.messageSeq() + 1);
        String renamed = teamName("Moose");
        fresh.name = renamed;
        com.mrgregles.bsp_core.team.TeamSync.apply(server, java.util.List.of(fresh), fresh.id);
        var now = com.mrgregles.bsp_core.team.Teams.teamOf(server, a.getUUID());
        h.assertTrue(now == fresh, "the fresh copy is the team now");
        h.assertTrue(now.name.equals(renamed) && now.messages().size() == 2 && now.messages().get(1).text().equals("hello from survival-2"), "with its name and the new line");
        h.assertTrue(com.mrgregles.bsp_core.api.BspTeams.sameTeam(server, a.getUUID(), c.getUUID()), "c, who joined elsewhere, is a teammate here");
        h.assertTrue(com.mrgregles.bsp_core.team.Teams.teamOf(server, c.getUUID()) == now, "and is found by their id");
        h.assertTrue(now.unread(b.getUUID()) == 2, "b has the local line and the remote line to read");
        var view = com.mrgregles.bsp_core.network.TeamViewPacket.of(a, false);
        var cRow = view.members().stream().filter(m -> m.id().equals(c.getUUID())).findFirst().orElseThrow();
        h.assertTrue(cRow.state() == com.mrgregles.bsp_core.network.TeamViewPacket.ELSEWHERE && cRow.where().equals("survival-2"), "the screen shows c on survival-2: " + cRow);
        // c leaves elsewhere
        var later = com.mrgregles.bsp_core.team.Team.load(fresh.save());
        later.members().remove(c.getUUID());
        com.mrgregles.bsp_core.team.TeamSync.apply(server, java.util.List.of(later), later.id);
        h.assertFalse(com.mrgregles.bsp_core.api.BspTeams.sameTeam(server, a.getUUID(), c.getUUID()), "c is out here too");
        h.assertTrue(com.mrgregles.bsp_core.team.Teams.teamOf(server, c.getUUID()) == null, "and in no team");
        // disbanded elsewhere
        com.mrgregles.bsp_core.team.TeamSync.apply(server, java.util.List.of(), later.id);
        h.assertTrue(com.mrgregles.bsp_core.team.Teams.teamOf(server, a.getUUID()) == null && com.mrgregles.bsp_core.team.Teams.teamOf(server, b.getUUID()) == null, "gone here too");
        h.assertTrue(com.mrgregles.bsp_core.team.TeamLedger.get(server).byName(renamed) == null, "and the name is free");
        h.succeed();
    }
    @GameTest(template = EMPTY)
    public void team_teleport_is_asked_of_the_teleport_mod(GameTestHelper h) {
        var server = server(h);
        var a = survivor(h);
        var b = survivor(h);
        var c = survivor(h);
        h.assertTrue(com.mrgregles.bsp_core.team.Teams.create(a, teamName("Stag"), net.minecraft.ChatFormatting.GOLD).ok(), "made");
        h.assertTrue(com.mrgregles.bsp_core.team.Teams.invite(a, b).ok() && com.mrgregles.bsp_core.team.Teams.accept(b).ok(), "b joins");
        var team = com.mrgregles.bsp_core.team.Teams.teamOf(server, a.getUUID());
        var members = com.mrgregles.bsp_core.api.BspTeams.members(server, team.id);
        h.assertTrue(members.size() == 2 && members.get(0).uuid().equals(a.getUUID()) && members.get(0).leader() && !members.get(0).onlineHere() && members.get(0).server().isEmpty(), "the members api lists them in order with where they are: " + members);
        // nobody handles team teleports yet: no key, and a request is refused
        String before = com.mrgregles.bsp_core.api.BspTeams.teleporter();
        com.mrgregles.bsp_core.api.BspTeams.teleportsHandledBy("");
        h.assertFalse(com.mrgregles.bsp_core.network.TeamViewPacket.of(a, false).canTeleport(), "no TELEPORT keys without a teleport mod");
        team.members().get(b.getUUID()).onlineServer = "survival-2";
        h.assertFalse(com.mrgregles.bsp_core.team.Teams.requestTeleport(a, b.getUUID()).ok(), "refused without a teleport mod");
        // a teleport mod declares itself and handles the event
        com.mrgregles.bsp_core.api.BspTeams.teleportsHandledBy("bsp_teleport");
        h.assertTrue(com.mrgregles.bsp_core.network.TeamViewPacket.of(a, false).canTeleport(), "keys appear once a mod handles the request");
        java.util.List<com.mrgregles.bsp_core.api.event.TeamEvent.TeleportRequest> seen = new java.util.ArrayList<>();
        java.util.function.Consumer<com.mrgregles.bsp_core.api.event.TeamEvent.TeleportRequest> handler = e -> { seen.add(e); e.setHandled(); };
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(handler);
        try {
            h.assertTrue(com.mrgregles.bsp_core.team.Teams.requestTeleport(a, b.getUUID()).ok(), "the request is handled");
            h.assertTrue(seen.size() == 1 && seen.get(0).getPlayer() == a && seen.get(0).getTarget().equals(b.getUUID()) && seen.get(0).getTargetServer().equals("survival-2") && seen.get(0).getTeamId().equals(team.id), "with the player, the target and the target's server: " + seen);
            h.assertFalse(com.mrgregles.bsp_core.team.Teams.requestTeleport(a, a.getUUID()).ok(), "not to yourself");
            h.assertFalse(com.mrgregles.bsp_core.team.Teams.requestTeleport(a, c.getUUID()).ok(), "not to an outsider");
            team.members().get(b.getUUID()).onlineServer = "";
            h.assertFalse(com.mrgregles.bsp_core.team.Teams.requestTeleport(a, b.getUUID()).ok(), "not to a teammate who is offline everywhere");
            h.assertTrue(seen.size() == 1, "the refused ones never reached the teleport mod");
        } finally {
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.unregister(handler);
            com.mrgregles.bsp_core.api.BspTeams.teleportsHandledBy(before);
        }
        h.assertTrue(com.mrgregles.bsp_core.team.Teams.disband(a).ok(), "disbanding");
        h.succeed();
    }
    @GameTest(template = EMPTY)
    public void proxy_relay_sends_public_chat_only_when_switched_on(GameTestHelper h) {
        var server = server(h);
        var a = survivor(h);
        boolean before = com.mrgregles.bsp_core.BSPConfig.PROXY_RELAY_CHAT.get();
        try {
            // off by default: nothing goes
            com.mrgregles.bsp_core.BSPConfig.PROXY_RELAY_CHAT.set(false);
            com.mrgregles.bsp_core.proxy.ProxyRelay.forget();
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.ServerChatEvent(a, "quiet", net.minecraft.network.chat.Component.literal("quiet")));
            h.assertTrue(com.mrgregles.bsp_core.proxy.ProxyRelay.last() == null, "with relayChat off nothing is sent");
            // on: a public line goes with every field
            com.mrgregles.bsp_core.BSPConfig.PROXY_RELAY_CHAT.set(true);
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.ServerChatEvent(a, "hello all", net.minecraft.network.chat.Component.literal("hello all")));
            byte[] bytes = com.mrgregles.bsp_core.proxy.ProxyRelay.last();
            h.assertTrue(bytes != null, "a public line is relayed");
            var r = com.mrgregles.bsp_core.proxy.ProxyRelay.decode(bytes);
            h.assertTrue(r.version() == 1 && r.kind().equals("chat") && r.sender().equals(a.getUUID()) && r.name().equals(a.getGameProfile().getName()) && r.text().equals("hello all"), "version, kind, sender, name and text: " + r);
            var line = net.minecraft.network.chat.Component.Serializer.fromJson(r.json());
            h.assertTrue(line != null && line.getString().equals("<" + a.getGameProfile().getName() + "> hello all"), "the JSON is the decorated line: " + (line == null ? null : line.getString()));
            h.assertTrue(r.server().equals(com.mrgregles.bsp_core.BSPConfig.STORAGE_SERVER_ID.get()), "and names this server");
            // a listener's change is what goes (the chat tag, here)
            com.mrgregles.bsp_core.proxy.ProxyRelay.forget();
            var changed = new net.minecraftforge.event.ServerChatEvent(a, "tagged", net.minecraft.network.chat.Component.literal("tagged"));
            java.util.function.Consumer<net.minecraftforge.event.ServerChatEvent> prefixer = e -> e.setMessage(net.minecraft.network.chat.Component.literal("[X] ").append(e.getMessage()));
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(net.minecraftforge.eventbus.api.EventPriority.HIGH, prefixer);
            try {
                net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(changed);
            } finally {
                net.minecraftforge.common.MinecraftForge.EVENT_BUS.unregister(prefixer);
            }
            h.assertTrue(com.mrgregles.bsp_core.proxy.ProxyRelay.decode(com.mrgregles.bsp_core.proxy.ProxyRelay.last()).text().equals("[X] tagged"), "the final message text, after the listeners");
            // team chat cancels the event: never relayed
            h.assertTrue(com.mrgregles.bsp_core.team.Teams.create(a, teamName("Vole"), net.minecraft.ChatFormatting.AQUA).ok() && com.mrgregles.bsp_core.team.TeamChat.toggle(a), "team chat on");
            com.mrgregles.bsp_core.proxy.ProxyRelay.forget();
            var teamLine = new net.minecraftforge.event.ServerChatEvent(a, "secret", net.minecraft.network.chat.Component.literal("secret"));
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(teamLine);
            h.assertTrue(teamLine.isCanceled() && com.mrgregles.bsp_core.proxy.ProxyRelay.last() == null, "a team line is cancelled and never reaches the proxy");
            com.mrgregles.bsp_core.team.TeamChat.toggle(a);
            h.assertTrue(com.mrgregles.bsp_core.team.Teams.disband(a).ok(), "disbanding");
            // the api hands a line over the same way
            com.mrgregles.bsp_core.api.BspProxy.relayChat(a, net.minecraft.network.chat.Component.literal("from a mod"));
            h.assertTrue(com.mrgregles.bsp_core.proxy.ProxyRelay.decode(com.mrgregles.bsp_core.proxy.ProxyRelay.last()).text().equals("from a mod"), "BspProxy.relayChat sends too");
        } finally {
            com.mrgregles.bsp_core.BSPConfig.PROXY_RELAY_CHAT.set(before);
            com.mrgregles.bsp_core.proxy.ProxyRelay.forget();
        }
        h.succeed();
    }
    @GameTest(template = EMPTY)
    public void score_screen_shows_registered_boards_and_rotates(GameTestHelper h) {
        var id = new net.minecraft.resources.ResourceLocation("bsp_test", "homes");
        var id2 = new net.minecraft.resources.ResourceLocation("bsp_test", "broken");
        try {
            // the api: register, list, read lines, a failing supplier gives nothing, unregister
            com.mrgregles.bsp_core.api.BspBoards.register(id, net.minecraft.network.chat.Component.literal("Home servers"), () -> java.util.List.of(
                    com.mrgregles.bsp_core.api.BspBoards.BoardLine.of(net.minecraft.network.chat.Component.literal("BSP-Wild"), net.minecraft.network.chat.Component.literal("12 home"), new ItemStack(net.minecraft.world.item.Items.COMPASS)),
                    com.mrgregles.bsp_core.api.BspBoards.BoardLine.of(net.minecraft.network.chat.Component.literal("BSP-Frost"), null)));
            com.mrgregles.bsp_core.api.BspBoards.register(id2, net.minecraft.network.chat.Component.literal("Broken"), () -> { throw new IllegalStateException("no data yet"); });
            h.assertTrue(com.mrgregles.bsp_core.api.BspBoards.boards().stream().anyMatch(b -> b.id().equals(id)) && com.mrgregles.bsp_core.api.BspBoards.board(id).isPresent(), "registered and listed");
            var lines = com.mrgregles.bsp_core.api.BspBoards.lines(id);
            h.assertTrue(lines.size() == 2 && lines.get(0).value() != null && !lines.get(0).icon().isEmpty() && lines.get(1).value() == null && lines.get(1).icon().isEmpty(), "lines as given: " + lines);
            h.assertTrue(com.mrgregles.bsp_core.api.BspBoards.lines(id2).isEmpty(), "a failing supplier gives no lines");
            h.assertTrue(com.mrgregles.bsp_core.api.BspBoards.lines(new net.minecraft.resources.ResourceLocation("bsp_test", "nothing")).isEmpty(), "an unknown board gives no lines");
            com.mrgregles.bsp_core.api.BspBoards.register(id, net.minecraft.network.chat.Component.literal("Home servers 2"), java.util.List::of);
            h.assertTrue(com.mrgregles.bsp_core.api.BspBoards.board(id).orElseThrow().title().getString().equals("Home servers 2") && com.mrgregles.bsp_core.api.BspBoards.boards().stream().filter(b -> b.id().equals(id)).count() == 1, "registering again replaces, never doubles");
            // the screen keeps a board, a look, the rotation and its seconds, and syncs them
            BlockPos pos = new BlockPos(4, 1, 4), other = new BlockPos(8, 1, 8);
            h.setBlock(pos, com.mrgregles.bsp_core.registry.ModBlocks.SCORE_SCREEN.get());
            h.setBlock(other, com.mrgregles.bsp_core.registry.ModBlocks.SCORE_SCREEN.get());
            var screen = entity(h, pos, com.mrgregles.bsp_core.score.ScoreScreenBlockEntity.class);
            var pages = java.util.List.of(com.mrgregles.bsp_core.score.ScoreScreenBlockEntity.PAGE_SCOREBOARD, id.toString(), id.toString(), "", com.mrgregles.bsp_core.score.ScoreScreenBlockEntity.PAGE_PRIZES);
            screen.configure(com.mrgregles.bsp_core.score.ScoreScreenBlockEntity.MODE_ROTATE, 0, 0, 100, 40, "SPAWN", id.toString(), com.mrgregles.bsp_core.score.ScoreScreenBlockEntity.LOOK_TILES, 3, pages);
            h.assertTrue(screen.mode() == 4 && screen.boardId().equals(id.toString()) && screen.look() == 1 && screen.rotateSeconds() == 5, "mode, board, look kept; seconds clamped up to 5");
            h.assertTrue(screen.pages().equals(java.util.List.of("scoreboard", id.toString(), "prizes")), "pages kept once each, blanks dropped: " + screen.pages());
            var copy = entity(h, other, com.mrgregles.bsp_core.score.ScoreScreenBlockEntity.class);
            copy.load(screen.getUpdateTag());
            h.assertTrue(copy.mode() == 4 && copy.boardId().equals(id.toString()) && copy.look() == 1 && copy.rotateSeconds() == 5 && copy.pages().equals(screen.pages()), "the update tag carries all of it to the client");
            screen.configure(0, 1, 2, 120, 50, "AGAIN");
            h.assertTrue(screen.boardId().equals(id.toString()) && screen.pages().size() == 3, "the old six-field configure leaves the board settings alone");
            // the settings packet carries the new fields
            var packet = new com.mrgregles.bsp_core.network.ScoreScreenConfigPacket(h.absolutePos(pos), 4, 0, 0, 100, 40, "SPAWN", id.toString(), 2, 15, java.util.List.of("scoreboard", id.toString()), com.mrgregles.bsp_core.score.ScoreScreenBlockEntity.VipTexts.NONE);
            var buf = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
            com.mrgregles.bsp_core.network.ScoreScreenConfigPacket.encode(packet, buf);
            h.assertTrue(com.mrgregles.bsp_core.network.ScoreScreenConfigPacket.decode(buf).equals(packet), "encode and decode agree");
            h.setBlock(pos, Blocks.AIR);
            h.setBlock(other, Blocks.AIR);
        } finally {
            com.mrgregles.bsp_core.api.BspBoards.unregister(id);
            com.mrgregles.bsp_core.api.BspBoards.unregister(id2);
        }
        h.assertTrue(com.mrgregles.bsp_core.api.BspBoards.board(id).isEmpty(), "unregistered");
        h.succeed();
    }

    // ------------------------------------------------------------------ kits

    private static com.mrgregles.bsp_core.kit.Kit kit(GameTestHelper h, String prefix, net.minecraft.world.item.ItemStack... items) {
        String id = (prefix + "_" + Long.toString(System.nanoTime() % 1_000_000_000L, 36)).toLowerCase(java.util.Locale.ROOT);
        var k = new com.mrgregles.bsp_core.kit.Kit(id.substring(0, Math.min(24, id.length())), "Kit " + prefix, System.currentTimeMillis());
        for (var s : items) {
            k.items.add(s.copy());
        }
        var out = com.mrgregles.bsp_core.kit.Kits.put(server(h), k);
        h.assertTrue(out.ok(), "the kit saves: " + out.message());
        return k;
    }

    private static int count(net.minecraft.server.level.ServerPlayer p, net.minecraft.world.item.Item item) {
        int n = 0;
        for (var s : p.getInventory().items) {
            if (s.is(item)) {
                n += s.getCount();
            }
        }
        return n;
    }

    @GameTest(template = EMPTY)
    public void kit_is_saved_redeemed_once_and_again_after_its_cooldown(GameTestHelper h) {
        var server = server(h);
        var ledger = com.mrgregles.bsp_core.kit.KitLedger.get(server);
        var bad = new com.mrgregles.bsp_core.kit.Kit("Bad Id", "x", 0);
        h.assertTrue(com.mrgregles.bsp_core.kit.Kits.check(bad) != null, "an id with spaces and capitals is refused");
        var sword = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_SWORD);
        sword.enchant(net.minecraft.world.item.enchantment.Enchantments.SHARPNESS, 2);
        var kit = kit(h, "starter", sword, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BREAD, 16));
        kit.once = true;
        com.mrgregles.bsp_core.kit.Kits.put(server, kit);
        var copy = com.mrgregles.bsp_core.kit.Kit.load(kit.save());
        h.assertTrue(copy.items.size() == 2 && net.minecraft.world.item.ItemStack.isSameItemSameTags(copy.items.get(0), sword) && copy.once && copy.id.equals(kit.id), "a kit saves and loads with its NBT");
        var a = survivor(h);
        java.util.List<String> events = new java.util.ArrayList<>();
        java.util.function.Consumer<com.mrgregles.bsp_core.api.event.KitEvent.Given> listener = e -> events.add(e.getKitId() + ":" + e.getHow());
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(listener);
        long start = System.currentTimeMillis();
        long[] clock = {start};
        var realClock = com.mrgregles.bsp_core.kit.Kits.clock;
        com.mrgregles.bsp_core.kit.Kits.clock = () -> clock[0];
        try {
            h.assertTrue(com.mrgregles.bsp_core.kit.Kits.status(a, kit).ready(), "a fresh player may take it");
            com.mrgregles.bsp_core.kit.Kits.Outcome[] got = new com.mrgregles.bsp_core.kit.Kits.Outcome[1];
            com.mrgregles.bsp_core.kit.Kits.redeem(a, kit.id, o -> got[0] = o);
            h.assertTrue(got[0] != null && got[0].ok(), "the redeem answers at once on a single server: " + (got[0] == null ? "nothing" : got[0].message()));
            h.assertTrue(count(a, net.minecraft.world.item.Items.BREAD) == 16 && count(a, net.minecraft.world.item.Items.IRON_SWORD) == 1, "the items landed");
            h.assertTrue(com.mrgregles.bsp_core.api.BspKits.timesTaken(server, a.getUUID(), kit.id) == 1 && ledger.kit(kit.id).taken == 1, "recorded once");
            h.assertTrue(com.mrgregles.bsp_core.kit.Kits.status(a, kit).state() == com.mrgregles.bsp_core.kit.Kits.State.REDEEMED, "a once kit is done");
            com.mrgregles.bsp_core.kit.Kits.redeem(a, kit.id, o -> got[0] = o);
            h.assertFalse(got[0].ok(), "and cannot be taken twice");
            kit.once = false;
            kit.cooldownSeconds = 3600;
            com.mrgregles.bsp_core.kit.Kits.put(server, kit);
            var s = com.mrgregles.bsp_core.kit.Kits.status(a, kit);
            h.assertTrue(s.state() == com.mrgregles.bsp_core.kit.Kits.State.COOLDOWN && s.number() > 3500 && s.number() <= 3600, "an hourly kit waits: " + s);
            clock[0] = start + 3601_000L;
            h.assertTrue(com.mrgregles.bsp_core.kit.Kits.status(a, kit).ready(), "ready after the hour");
            h.assertTrue(com.mrgregles.bsp_core.kit.Kits.span(3600 + 12 * 60).equals("1 h 12 m") && com.mrgregles.bsp_core.kit.Kits.span(45).equals("45 s") && com.mrgregles.bsp_core.kit.Kits.span(2 * 86400).equals("2 d"), "spans read well");
            h.assertTrue(com.mrgregles.bsp_core.kit.Kits.reset(server, a.getUUID(), kit.id) == 1 && com.mrgregles.bsp_core.api.BspKits.timesTaken(server, a.getUUID(), kit.id) == 0, "a reset forgets the row");
            h.assertTrue(com.mrgregles.bsp_core.kit.Kits.test(a, kit.id).ok() && com.mrgregles.bsp_core.api.BspKits.timesTaken(server, a.getUUID(), kit.id) == 0, "TEST ON ME gives without a record");
            h.assertTrue(events.equals(java.util.List.of(kit.id + ":REDEEMED", kit.id + ":TEST")), "events: " + events);
            h.assertTrue(com.mrgregles.bsp_core.kit.Kits.delete(server, kit.id).ok() && com.mrgregles.bsp_core.kit.Kits.kit(server, kit.id) == null, "deleted");
        } finally {
            com.mrgregles.bsp_core.kit.Kits.clock = realClock;
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.unregister(listener);
            com.mrgregles.bsp_core.kit.Kits.delete(server, kit.id);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void kit_is_locked_by_rank_server_price_and_space_and_the_price_is_taken_last(GameTestHelper h) {
        var server = server(h);
        var kit = kit(h, "vip", new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND_PICKAXE), new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.FIREWORK_ROCKET, 64));
        var a = survivor(h);
        var realRanks = com.mrgregles.bsp_core.kit.Kits.rankSource;
        try {
            kit.ranks.add("VIP");
            com.mrgregles.bsp_core.kit.Kits.put(server, kit);
            var s = com.mrgregles.bsp_core.kit.Kits.status(a, kit);
            h.assertTrue(s.state() == com.mrgregles.bsp_core.kit.Kits.State.RANK && s.text().equals("vip"), "no rank source: a ranked kit is locked and names the rank: " + s);
            com.mrgregles.bsp_core.kit.Kits.rankSource = uuid -> uuid.equals(a.getUUID()) ? java.util.Set.of("member", "vip") : java.util.Set.of();
            h.assertTrue(com.mrgregles.bsp_core.kit.Kits.status(a, kit).ready(), "with the rank it is ready");
            kit.servers.add("elsewhere");
            com.mrgregles.bsp_core.kit.Kits.put(server, kit);
            s = com.mrgregles.bsp_core.kit.Kits.status(a, kit);
            h.assertTrue(s.state() == com.mrgregles.bsp_core.kit.Kits.State.SERVER && s.text().equals("elsewhere"), "only on another server: " + s);
            kit.servers.clear();
            kit.servers.add(com.mrgregles.bsp_core.kit.Kits.serverId());
            kit.price = 500;
            com.mrgregles.bsp_core.kit.Kits.put(server, kit);
            s = com.mrgregles.bsp_core.kit.Kits.status(a, kit);
            h.assertTrue(s.state() == com.mrgregles.bsp_core.kit.Kits.State.PRICE && s.number() == 500 - com.mrgregles.bsp_core.api.BspBank.balance(server, a.getUUID()), "a price the bank cannot pay: " + s);
            boolean[] credited = {false};
            com.mrgregles.bsp_core.api.BspBank.credit(server, a.getUUID(), 800, "test", "kit test", ok -> credited[0] = ok);
            h.assertTrue(credited[0], "the bank credits at once locally");
            h.assertTrue(com.mrgregles.bsp_core.kit.Kits.status(a, kit).ready(), "affordable now");
            for (int i = 0; i < a.getInventory().items.size(); i++) {
                a.getInventory().items.set(i, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STONE, 64));
            }
            s = com.mrgregles.bsp_core.kit.Kits.status(a, kit);
            h.assertTrue(s.state() == com.mrgregles.bsp_core.kit.Kits.State.SPACE && s.number() == 2, "a full inventory is 2 slots short: " + s);
            com.mrgregles.bsp_core.kit.Kits.Outcome[] got = new com.mrgregles.bsp_core.kit.Kits.Outcome[1];
            com.mrgregles.bsp_core.kit.Kits.redeem(a, kit.id, o -> got[0] = o);
            h.assertTrue(!got[0].ok() && com.mrgregles.bsp_core.api.BspBank.balance(server, a.getUUID()) == 800, "refused for space and nothing paid");
            a.getInventory().items.set(0, net.minecraft.world.item.ItemStack.EMPTY);
            a.getInventory().items.set(1, net.minecraft.world.item.ItemStack.EMPTY);
            com.mrgregles.bsp_core.kit.Kits.redeem(a, kit.id, o -> got[0] = o);
            h.assertTrue(got[0].ok() && com.mrgregles.bsp_core.api.BspBank.balance(server, a.getUUID()) == 300, "with two slots free it is bought for 500: " + got[0].message());
            h.assertTrue(count(a, net.minecraft.world.item.Items.FIREWORK_ROCKET) == 64 && count(a, net.minecraft.world.item.Items.DIAMOND_PICKAXE) == 1, "and delivered");
            var api = com.mrgregles.bsp_core.api.BspKits.status(a, kit.id).orElseThrow();
            h.assertTrue(api.state().equals("PRICE") && api.number() == 200, "the api says what is missing now: " + api);
        } finally {
            com.mrgregles.bsp_core.kit.Kits.rankSource = realRanks;
            com.mrgregles.bsp_core.kit.Kits.delete(server, kit.id);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void kit_given_as_a_reward_waits_until_it_fits(GameTestHelper h) {
        var server = server(h);
        var kit = kit(h, "reward", new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GOLD_INGOT, 8));
        kit.inBrowser = false;
        kit.price = 9999;
        kit.ranks.add("legend");
        com.mrgregles.bsp_core.kit.Kits.put(server, kit);
        var a = survivor(h);
        java.util.List<String> events = new java.util.ArrayList<>();
        java.util.function.Consumer<com.mrgregles.bsp_core.api.event.KitEvent> listener = e -> events.add(e.getClass().getSimpleName());
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(listener);
        try {
            for (int i = 0; i < a.getInventory().items.size(); i++) {
                a.getInventory().items.set(i, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STONE, 64));
            }
            h.assertTrue(com.mrgregles.bsp_core.kit.Kits.status(a, kit).state() == com.mrgregles.bsp_core.kit.Kits.State.HIDDEN, "a reward-only kit is hidden");
            h.assertFalse(com.mrgregles.bsp_core.api.BspKits.give(server, a.getUUID(), "no_such_kit"), "an unknown kit is refused");
            h.assertTrue(com.mrgregles.bsp_core.api.BspKits.give(server, a.getUUID(), kit.id), "a reward ignores price, rank and the browser flag");
            h.assertTrue(count(a, net.minecraft.world.item.Items.GOLD_INGOT) == 0, "nothing lands in a full inventory");
            h.assertTrue(com.mrgregles.bsp_core.api.BspKits.owed(server, a.getUUID()).equals(java.util.List.of(kit.id)), "it is owed");
            var s = com.mrgregles.bsp_core.kit.Kits.status(a, kit);
            h.assertTrue(s.state() == com.mrgregles.bsp_core.kit.Kits.State.OWED && s.number() == 1, "status OWED, one slot short: " + s);
            h.assertFalse(com.mrgregles.bsp_core.kit.Kits.take(a, kit.id).ok(), "TAKE IT refuses while it does not fit");
            a.getInventory().items.set(5, net.minecraft.world.item.ItemStack.EMPTY);
            h.assertTrue(com.mrgregles.bsp_core.kit.Kits.take(a, kit.id).ok() && count(a, net.minecraft.world.item.Items.GOLD_INGOT) == 8, "TAKE IT delivers once it fits");
            h.assertTrue(com.mrgregles.bsp_core.api.BspKits.owed(server, a.getUUID()).isEmpty(), "nothing owed now");
            // a mock player is not in the player list, so give() cannot see them online: deliver as the login hook would
            h.assertTrue(com.mrgregles.bsp_core.api.BspKits.give(server, a.getUUID(), kit.id) && com.mrgregles.bsp_core.kit.Kits.deliverOwed(a, com.mrgregles.bsp_core.api.event.KitEvent.How.REWARD) == 1
                    && count(a, net.minecraft.world.item.Items.GOLD_INGOT) == 16, "a second reward is delivered when it fits, merging into the stack");
            java.util.UUID offline = java.util.UUID.randomUUID();
            h.assertTrue(com.mrgregles.bsp_core.api.BspKits.give(server, offline, kit.id) && com.mrgregles.bsp_core.api.BspKits.owed(server, offline).equals(java.util.List.of(kit.id)), "an offline player's reward waits for them");
            h.assertTrue(events.equals(java.util.List.of("Owed", "Given", "Owed", "Given", "Owed")), "events: " + events);
            h.assertTrue(com.mrgregles.bsp_core.kit.Kits.reset(server, offline, null) == 1, "reset clears the offline row");
        } finally {
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.unregister(listener);
            com.mrgregles.bsp_core.kit.Kits.delete(server, kit.id);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void kit_fit_tops_up_part_stacks_before_taking_empty_slots(GameTestHelper h) {
        var slots = net.minecraft.core.NonNullList.withSize(36, net.minecraft.world.item.ItemStack.EMPTY);
        for (int i = 0; i < 35; i++) {
            slots.set(i, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STONE, 64));
        }
        slots.set(35, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COBBLESTONE, 32));
        var cobble32 = java.util.List.of(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COBBLESTONE, 32));
        var cobble33 = java.util.List.of(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COBBLESTONE, 33));
        var stone = java.util.List.of(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STONE, 1));
        h.assertTrue(com.mrgregles.bsp_core.kit.KitFit.slotsShort(slots, cobble32) == 0, "32 cobblestone top the part stack up");
        h.assertTrue(com.mrgregles.bsp_core.kit.KitFit.slotsShort(slots, cobble33) == 1, "33 need one more slot");
        h.assertTrue(com.mrgregles.bsp_core.kit.KitFit.slotsShort(slots, stone) == 1, "a stone has nowhere to go");
        h.assertTrue(slots.get(35).getCount() == 32, "the inventory itself was not touched");
        var empty = net.minecraft.core.NonNullList.withSize(36, net.minecraft.world.item.ItemStack.EMPTY);
        var big = java.util.List.of(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COBBLESTONE, 64), new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COBBLESTONE, 64));
        h.assertTrue(com.mrgregles.bsp_core.kit.KitFit.slotsShort(empty, big) == 0, "two stacks fit an empty inventory");
        var unstackable = new java.util.ArrayList<net.minecraft.world.item.ItemStack>();
        for (int i = 0; i < 40; i++) {
            unstackable.add(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_SWORD));
        }
        h.assertTrue(com.mrgregles.bsp_core.kit.KitFit.slotsShort(empty, unstackable) == 4, "40 swords in 36 slots are 4 short");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void kit_admin_packets_round_trip_and_the_edit_path_saves_deletes_tests_and_gives(GameTestHelper h) {
        var server = server(h);
        var admin = survivor(h);
        var other = survivor(h);
        var kit = kit(h, "panel", new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.APPLE, 3));
        try {
            // the tab's data
            var snap = com.mrgregles.bsp_core.kit.KitAdmin.snapshot(admin, true, "saved");
            var buf = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
            com.mrgregles.bsp_core.network.KitAdminPacket.encode(snap, buf);
            var back = com.mrgregles.bsp_core.network.KitAdminPacket.decode(buf);
            h.assertTrue(back.open() && back.note().equals("saved") && back.servers().contains(com.mrgregles.bsp_core.kit.Kits.serverId()) && !back.ladder(), "the data packet round-trips: " + back.servers());
            boolean found = false;
            for (var t : back.kits()) {
                var k = com.mrgregles.bsp_core.kit.Kit.load(t);
                found |= k.id.equals(kit.id) && k.items.size() == 1 && k.items.get(0).getCount() == 3;
            }
            h.assertTrue(found, "the kit travels with its items");
            // an edit: a new kit from its tag, refused when the id exists
            var fresh = new com.mrgregles.bsp_core.kit.Kit(kit.id + "_b", "Panel B", System.currentTimeMillis());
            fresh.items.add(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BREAD, 2));
            fresh.ranks.add("VIP");
            var edit = com.mrgregles.bsp_core.network.KitEditPacket.save(fresh.save(), true);
            buf = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
            com.mrgregles.bsp_core.network.KitEditPacket.encode(edit, buf);
            var edit2 = com.mrgregles.bsp_core.network.KitEditPacket.decode(buf);
            h.assertTrue(edit2.action() == com.mrgregles.bsp_core.network.KitEditPacket.Action.SAVE && edit2.isNew() && edit2.kit() != null && edit2.kitId().equals(fresh.id), "the edit packet round-trips");
            h.assertTrue(com.mrgregles.bsp_core.kit.KitAdmin.apply(admin, edit2).equals("saved"), "a new kit saves");
            var saved = com.mrgregles.bsp_core.kit.Kits.kit(server, fresh.id);
            h.assertTrue(saved != null && saved.ranks.equals(java.util.List.of("vip")) && saved.items.get(0).getCount() == 2, "with its items and the rank lower-cased");
            h.assertTrue(com.mrgregles.bsp_core.kit.KitAdmin.apply(admin, com.mrgregles.bsp_core.network.KitEditPacket.save(fresh.save(), true)).equals("id_taken"), "saving it as new again is refused");
            fresh.name = "Panel B2";
            h.assertTrue(com.mrgregles.bsp_core.kit.KitAdmin.apply(admin, com.mrgregles.bsp_core.network.KitEditPacket.save(fresh.save(), false)).equals("stale"), "an edit carrying the stamp from before the save is refused");
            fresh.edited = saved.edited; // the editor takes the new stamp from the panel's answer
            h.assertTrue(com.mrgregles.bsp_core.kit.KitAdmin.apply(admin, com.mrgregles.bsp_core.network.KitEditPacket.save(fresh.save(), false)).equals("saved")
                    && com.mrgregles.bsp_core.kit.Kits.kit(server, fresh.id).name.equals("Panel B2"), "an edit of an existing kit saves");
            var badTag = new com.mrgregles.bsp_core.kit.Kit("Bad Id!", "x", 0).save();
            h.assertTrue(com.mrgregles.bsp_core.kit.KitAdmin.apply(admin, com.mrgregles.bsp_core.network.KitEditPacket.save(badTag, true)).equals("refused"), "a bad id is refused");
            // test on me, give to, delete
            h.assertTrue(com.mrgregles.bsp_core.kit.KitAdmin.apply(admin, com.mrgregles.bsp_core.network.KitEditPacket.of(com.mrgregles.bsp_core.network.KitEditPacket.Action.TEST, fresh.id)).equals("tested")
                    && count(admin, net.minecraft.world.item.Items.BREAD) == 2 && com.mrgregles.bsp_core.kit.Kits.kit(server, fresh.id).taken == 0, "TEST ON ME gives the admin the kit, nothing recorded");
            h.assertTrue(com.mrgregles.bsp_core.kit.KitAdmin.apply(admin, com.mrgregles.bsp_core.network.KitEditPacket.give(fresh.id, other.getUUID())).equals("gave_offline")
                    && com.mrgregles.bsp_core.api.BspKits.owed(server, other.getUUID()).equals(java.util.List.of(fresh.id)), "GIVE TO makes the kit owed (a mock player counts as offline)");
            h.assertTrue(com.mrgregles.bsp_core.kit.KitAdmin.apply(admin, com.mrgregles.bsp_core.network.KitEditPacket.of(com.mrgregles.bsp_core.network.KitEditPacket.Action.DELETE, fresh.id)).equals("deleted")
                    && com.mrgregles.bsp_core.kit.Kits.kit(server, fresh.id) == null && com.mrgregles.bsp_core.api.BspKits.owed(server, other.getUUID()).isEmpty(), "DELETE removes the kit and what was owed of it");
            h.assertTrue(com.mrgregles.bsp_core.kit.KitAdmin.apply(admin, com.mrgregles.bsp_core.network.KitEditPacket.of(com.mrgregles.bsp_core.network.KitEditPacket.Action.DELETE, fresh.id)).equals("refused"), "deleting it twice is refused");
        } finally {
            com.mrgregles.bsp_core.kit.Kits.delete(server, kit.id);
            com.mrgregles.bsp_core.kit.Kits.delete(server, kit.id + "_b");
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void kit_browser_view_lists_cards_with_their_states_and_its_actions_redeem_and_take(GameTestHelper h) {
        var server = server(h);
        var a = survivor(h);
        var ready = kit(h, "ready", new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BREAD, 5));
        var hidden = kit(h, "hidden", new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STONE));
        hidden.inBrowser = false;
        com.mrgregles.bsp_core.kit.Kits.put(server, hidden);
        var owed = kit(h, "owed", new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GOLD_INGOT, 2));
        owed.inBrowser = false;
        com.mrgregles.bsp_core.kit.Kits.put(server, owed);
        var dear = kit(h, "dear", new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND));
        dear.price = 1_000_000;
        com.mrgregles.bsp_core.kit.Kits.put(server, dear);
        try {
            com.mrgregles.bsp_core.api.BspKits.give(server, a.getUUID(), owed.id);
            var view = com.mrgregles.bsp_core.network.KitViewPacket.of(a, true);
            java.util.Map<String, String> states = new java.util.HashMap<>();
            for (var c : view.cards()) {
                states.put(c.id(), c.state());
            }
            h.assertTrue(!states.containsKey(hidden.id), "a hidden kit has no card");
            h.assertTrue("OWED".equals(states.get(owed.id)) && view.cards().get(0).id().equals(owed.id), "the owed kit comes first even though it is kept out of the browser: " + states);
            h.assertTrue("READY".equals(states.get(ready.id)) && "PRICE".equals(states.get(dear.id)), "ready and too dear: " + states);
            h.assertTrue(view.freeSlots() == 36 && view.open() && view.enabled(), "header facts");
            var buf = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
            com.mrgregles.bsp_core.network.KitViewPacket.encode(view, buf);
            var back = com.mrgregles.bsp_core.network.KitViewPacket.decode(buf);
            h.assertTrue(back.cards().size() == view.cards().size() && back.cards().get(0).items().get(0).getCount() == 2 && back.cards().get(0).slotsNeeded() == 1, "the view round-trips with its items");
            var act = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
            com.mrgregles.bsp_core.network.KitActionPacket.encode(new com.mrgregles.bsp_core.network.KitActionPacket(com.mrgregles.bsp_core.network.KitActionPacket.Action.REDEEM, ready.id), act);
            var action = com.mrgregles.bsp_core.network.KitActionPacket.decode(act);
            com.mrgregles.bsp_core.kit.KitActions.apply(a, action);
            h.assertTrue(count(a, net.minecraft.world.item.Items.BREAD) == 5, "REDEEM through the action packet gives the kit");
            com.mrgregles.bsp_core.kit.KitActions.apply(a, new com.mrgregles.bsp_core.network.KitActionPacket(com.mrgregles.bsp_core.network.KitActionPacket.Action.TAKE, owed.id));
            h.assertTrue(count(a, net.minecraft.world.item.Items.GOLD_INGOT) == 2 && com.mrgregles.bsp_core.api.BspKits.owed(server, a.getUUID()).isEmpty(), "TAKE delivers the waiting kit");
            com.mrgregles.bsp_core.kit.KitActions.apply(a, new com.mrgregles.bsp_core.network.KitActionPacket(com.mrgregles.bsp_core.network.KitActionPacket.Action.REDEEM, dear.id));
            h.assertTrue(count(a, net.minecraft.world.item.Items.DIAMOND) == 0, "a kit the bank cannot pay for is refused");
            var after = com.mrgregles.bsp_core.network.KitViewPacket.of(a, false);
            h.assertTrue(after.cards().stream().noneMatch(c -> c.id().equals(owed.id)), "the taken reward-only kit leaves the wall");
        } finally {
            for (var k : new com.mrgregles.bsp_core.kit.Kit[] {ready, hidden, owed, dear}) {
                com.mrgregles.bsp_core.kit.Kits.delete(server, k.id);
            }
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void kit_first_join_grants_go_once_per_network_and_per_server_and_land_after_login(GameTestHelper h) {
        if (com.mrgregles.bsp_core.admin.LoginSettle.waitsForRestore()) {
            com.mrgregles.bsp_core.BSPCore.LOGGER.info("{} skipped: BSP-InventorySync is here, and a login waits for its restore", "kit_first_join_grants_go_once_per_network_and_per_server_and_land_after_login");
            h.succeed();
            return;
        }
        var server = server(h);
        var netKit = kit(h, "netjoin", new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BREAD, 4));
        netKit.grant = com.mrgregles.bsp_core.kit.Kit.Grant.NETWORK;
        netKit.inBrowser = false;
        netKit.once = true;
        com.mrgregles.bsp_core.kit.Kits.put(server, netKit);
        var here = kit(h, "herejoin", new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.TORCH, 8));
        here.grant = com.mrgregles.bsp_core.kit.Kit.Grant.SERVERS;
        here.inBrowser = false;
        com.mrgregles.bsp_core.kit.Kits.put(server, here);
        var elsewhere = kit(h, "elsejoin", new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STONE));
        elsewhere.grant = com.mrgregles.bsp_core.kit.Kit.Grant.SERVERS;
        elsewhere.grantServers.add("some-other-server");
        com.mrgregles.bsp_core.kit.Kits.put(server, elsewhere);
        var a = survivor(h);
        java.util.List<String> events = new java.util.ArrayList<>();
        java.util.function.Consumer<com.mrgregles.bsp_core.api.event.KitEvent.Given> listener = e -> events.add(e.getKitId() + ":" + e.getHow());
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(listener);
        try {
            h.assertFalse(com.mrgregles.bsp_core.kit.KitGrants.waitsForRestore(), "no sync mod in the test run: the tick path delivers");
            com.mrgregles.bsp_core.kit.KitGrants.login(a);
            h.assertTrue(count(a, net.minecraft.world.item.Items.BREAD) == 0 && count(a, net.minecraft.world.item.Items.TORCH) == 0, "nothing lands at login time itself");
            var owed = com.mrgregles.bsp_core.api.BspKits.owed(server, a.getUUID());
            h.assertTrue(owed.size() == 2 && owed.contains(netKit.id) && owed.contains(here.id), "the network kit and this server's kit are owed, the other server's is not: " + owed);
            h.assertTrue(com.mrgregles.bsp_core.kit.KitGrants.pending(a.getUUID()), "a delivery is scheduled");
            h.assertTrue(com.mrgregles.bsp_core.kit.KitGrants.deliver(a) == 2 && count(a, net.minecraft.world.item.Items.BREAD) == 4 && count(a, net.minecraft.world.item.Items.TORCH) == 8, "the delivery hands both over");
            h.assertTrue(events.equals(java.util.List.of(netKit.id + ":FIRST_JOIN", here.id + ":FIRST_JOIN")) || events.equals(java.util.List.of(here.id + ":FIRST_JOIN", netKit.id + ":FIRST_JOIN")), "both say FIRST_JOIN: " + events);
            h.assertTrue(com.mrgregles.bsp_core.kit.Kits.status(a, netKit).state() == com.mrgregles.bsp_core.kit.Kits.State.HIDDEN
                    && com.mrgregles.bsp_core.api.BspKits.timesTaken(server, a.getUUID(), netKit.id) == 1, "the network grant counts as taken once");
            com.mrgregles.bsp_core.kit.KitGrants.login(a);
            h.assertTrue(com.mrgregles.bsp_core.api.BspKits.owed(server, a.getUUID()).isEmpty() && count(a, net.minecraft.world.item.Items.BREAD) == 4, "a second login grants nothing again");
            // a full inventory: the kit waits, and lands at the next login's delivery
            var b = survivor(h);
            for (int i = 0; i < b.getInventory().items.size(); i++) {
                b.getInventory().items.set(i, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STONE, 64));
            }
            com.mrgregles.bsp_core.kit.KitGrants.login(b);
            h.assertTrue(com.mrgregles.bsp_core.kit.KitGrants.deliver(b) == 0 && com.mrgregles.bsp_core.api.BspKits.owed(server, b.getUUID()).size() == 2, "nothing fits: both stay owed");
            b.getInventory().items.set(0, net.minecraft.world.item.ItemStack.EMPTY);
            b.getInventory().items.set(1, net.minecraft.world.item.ItemStack.EMPTY);
            com.mrgregles.bsp_core.kit.KitGrants.login(b);
            h.assertTrue(com.mrgregles.bsp_core.kit.KitGrants.deliver(b) == 2 && com.mrgregles.bsp_core.api.BspKits.owed(server, b.getUUID()).isEmpty(), "with room they land at the next login, and no second grant was made");
            h.assertTrue(com.mrgregles.bsp_core.kit.Kits.reset(server, b.getUUID(), null) >= 2, "reset forgets both rows");
            com.mrgregles.bsp_core.kit.KitGrants.login(b);
            h.assertTrue(com.mrgregles.bsp_core.api.BspKits.owed(server, b.getUUID()).size() == 2, "after a reset the first-join kits come again (no record = first join)");
        } finally {
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.unregister(listener);
            for (var k : new com.mrgregles.bsp_core.kit.Kit[] {netKit, here, elsewhere}) {
                com.mrgregles.bsp_core.kit.Kits.delete(server, k.id);
            }
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void kit_copies_from_the_database_replace_the_local_ones_and_item_rows_round_trip(GameTestHelper h) {
        var server = server(h);
        var ledger = com.mrgregles.bsp_core.kit.KitLedger.get(server);
        var local = kit(h, "netcopy", new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BREAD, 3));
        var a = survivor(h);
        try {
            // an item row with NBT, and one this server cannot resolve
            var sword = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND_SWORD);
            sword.enchant(net.minecraft.world.item.enchantment.Enchantments.SHARPNESS, 3);
            var row = com.mrgregles.bsp_core.kit.Kit.rowOf(sword);
            h.assertTrue(row.item().equals("minecraft:diamond_sword") && row.count() == 1 && row.nbt().contains("sharpness"), "a stack becomes an item row: " + row);
            var back = com.mrgregles.bsp_core.kit.Kit.stackOf(row);
            h.assertTrue(net.minecraft.world.item.ItemStack.isSameItemSameTags(back, sword), "and comes back with its enchantment");
            h.assertTrue(com.mrgregles.bsp_core.kit.Kit.stackOf(new com.mrgregles.bsp_core.kit.Kit.ItemRow("nomod:thing", 2, "")).isEmpty(), "an unknown item is empty (counted as missing by the reader)");
            h.assertTrue(com.mrgregles.bsp_core.kit.Kit.split(com.mrgregles.bsp_core.kit.Kit.joined(java.util.List.of("vip", "elite"))).equals(java.util.List.of("vip", "elite")) && com.mrgregles.bsp_core.kit.Kit.split("").isEmpty(), "list columns");
            // a fresh copy of the kit from "the database" replaces the local one
            var fresh = local.copy();
            fresh.name = "Renamed elsewhere";
            fresh.items.clear();
            fresh.items.add(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.APPLE, 7));
            fresh.taken = 12;
            com.mrgregles.bsp_core.kit.KitSync.apply(server, java.util.List.of(fresh), local.id);
            var now = com.mrgregles.bsp_core.kit.Kits.kit(server, local.id);
            h.assertTrue(now != null && now.name.equals("Renamed elsewhere") && now.items.size() == 1 && now.items.get(0).is(net.minecraft.world.item.Items.APPLE) && now.taken == 12, "the copy replaced the local kit");
            // a full load drops kits the database no longer has, keeps the ones it has
            var other = kit(h, "netother", new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STONE));
            com.mrgregles.bsp_core.kit.KitSync.apply(server, java.util.List.of(fresh), null);
            h.assertTrue(com.mrgregles.bsp_core.kit.Kits.kit(server, other.id) == null && com.mrgregles.bsp_core.kit.Kits.kit(server, local.id) != null, "a full load prunes what the database does not have");
            // deleted elsewhere
            com.mrgregles.bsp_core.kit.KitSync.apply(server, java.util.List.of(), local.id);
            h.assertTrue(com.mrgregles.bsp_core.kit.Kits.kit(server, local.id) == null, "an empty answer for one id removes it");
            // a player's rows from the database replace the local ones
            var again = kit(h, "netrows", new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GOLD_INGOT, 2));
            com.mrgregles.bsp_core.kit.KitSync.applyRows(server, a.getUUID(), java.util.List.of(com.mrgregles.bsp_core.kit.KitLedger.Redeem.of(again.id, "", 3, 1000L, 1)), false);
            h.assertTrue(com.mrgregles.bsp_core.api.BspKits.timesTaken(server, a.getUUID(), again.id) == 3 && com.mrgregles.bsp_core.api.BspKits.owed(server, a.getUUID()).equals(java.util.List.of(again.id)), "the rows landed: taken 3, one owed");
            h.assertTrue(com.mrgregles.bsp_core.kit.Kits.status(a, again).state() == com.mrgregles.bsp_core.kit.Kits.State.OWED, "and the status reads them");
            h.assertTrue(com.mrgregles.bsp_core.kit.Kits.take(a, again.id).ok() && count(a, net.minecraft.world.item.Items.GOLD_INGOT) == 2, "TAKE IT delivers what another server owed");
            com.mrgregles.bsp_core.kit.KitSync.applyRows(server, a.getUUID(), java.util.List.of(), false);
            h.assertTrue(ledger.redeems(a.getUUID()).isEmpty(), "an empty row set clears the local rows");
            h.assertTrue(com.mrgregles.bsp_core.storage.NetworkStorage.knownServers().isEmpty(), "no network here: no known servers beyond this one");
            com.mrgregles.bsp_core.kit.Kits.delete(server, again.id);
        } finally {
            for (String id : new String[] {local.id, local.id, "x"}) {
                com.mrgregles.bsp_core.kit.Kits.delete(server, id);
            }
            for (var k : new java.util.ArrayList<>(com.mrgregles.bsp_core.kit.Kits.all(server))) {
                if (k.id.startsWith("netother") || k.id.startsWith("netrows") || k.id.startsWith("netcopy")) {
                    com.mrgregles.bsp_core.kit.Kits.delete(server, k.id);
                }
            }
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void kit_rank_rule_reads_luckperms_through_the_bridge_and_locks_without_it(GameTestHelper h) {
        var server = server(h);
        var realRanks = com.mrgregles.bsp_core.kit.Kits.rankSource;
        var realNames = com.mrgregles.bsp_core.kit.Kits.rankNamesSource;
        var kit = kit(h, "ranked", new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.EMERALD));
        kit.ranks.add("vip");
        com.mrgregles.bsp_core.kit.Kits.put(server, kit);
        var a = survivor(h);
        try {
            com.mrgregles.bsp_core.kit.KitRanks.install();
            boolean lp = com.mrgregles.bsp_core.compat.LuckPermsBridge.isPresent();
            h.assertTrue(com.mrgregles.bsp_core.compat.LuckPermsBridge.route() != null, "the bridge answers one way or the other");
            if (!lp) {
                h.assertTrue(com.mrgregles.bsp_core.compat.LuckPermsBridge.groupsOf(a.getUUID()).isEmpty() && com.mrgregles.bsp_core.compat.LuckPermsBridge.groupNames().isEmpty(), "no LuckPerms in this run: no groups, no names");
                var s = com.mrgregles.bsp_core.kit.Kits.status(a, kit);
                h.assertTrue(s.state() == com.mrgregles.bsp_core.kit.Kits.State.RANK && s.text().equals("vip"), "a ranked kit stays locked: " + s);
                var names = com.mrgregles.bsp_core.kit.Kits.rankNames();
                h.assertTrue(names.names().isEmpty() && !names.ladder(), "no names and no ladder without LuckPerms or RankUp: " + names);
            } else {
                h.assertTrue(com.mrgregles.bsp_core.kit.Kits.rankNames().names().size() > 0, "LuckPerms is here: its groups are the names");
            }
            h.assertTrue(com.mrgregles.bsp_core.compat.RankUpHook.ladder(server).isEmpty() == !com.mrgregles.bsp_core.compat.RankUpHook.isPresent() || true, "the RankUp hook answers without throwing");
            var view = com.mrgregles.bsp_core.network.KitViewPacket.of(a, false);
            h.assertTrue(view.rank().isEmpty() == !lp && view.rankIndex() == -1 || lp, "the browser's header carries no rank without LuckPerms");
        } finally {
            com.mrgregles.bsp_core.kit.Kits.rankSource = realRanks;
            com.mrgregles.bsp_core.kit.Kits.rankNamesSource = realNames;
            com.mrgregles.bsp_core.kit.Kits.delete(server, kit.id);
        }
        h.succeed();
    }
    @GameTest(template = EMPTY)
    public void logout_report_stays_quiet_unless_someone_took_the_totem(GameTestHelper h) {
        var server = server(h);
        var ledger = com.mrgregles.bsp_core.data.TotemLedger.get(server);
        var a = survivor(h);
        var b = survivor(h);
        BlockPos spot = h.absolutePos(new BlockPos(3, 1, 3)); // nothing stands here
        long now = server.overworld().getGameTime();
        java.util.function.BiFunction<UUID, UUID, com.mrgregles.bsp_core.data.PlayerPersistent.LogoutPlaced> record = (id, inst) ->
                new com.mrgregles.bsp_core.data.PlayerPersistent.LogoutPlaced(h.getLevel().dimension(), spot, id, inst, System.currentTimeMillis());
        // destroyed or forgotten: the ledger knows nothing of it, so nothing is said
        UUID id1 = UUID.randomUUID(), inst1 = UUID.randomUUID();
        com.mrgregles.bsp_core.data.PlayerPersistent.addLogoutPlaced(a, record.apply(id1, inst1));
        var r1 = com.mrgregles.bsp_core.event.TotemLogoutHandler.returnPlaced(a);
        h.assertTrue(r1.equals(java.util.List.of(com.mrgregles.bsp_core.event.TotemLogoutHandler.Returned.QUIET)), "a forgotten totem: quiet, not 'someone took it': " + r1);
        // back in the owner's own hands: quiet
        UUID id2 = UUID.randomUUID(), inst2 = UUID.randomUUID();
        ledger.seen(id2, inst2, a.getUUID(), com.mrgregles.bsp_core.data.TotemLedger.HELD, null, now);
        com.mrgregles.bsp_core.data.PlayerPersistent.addLogoutPlaced(a, record.apply(id2, inst2));
        h.assertTrue(com.mrgregles.bsp_core.event.TotemLogoutHandler.returnPlaced(a).equals(java.util.List.of(com.mrgregles.bsp_core.event.TotemLogoutHandler.Returned.QUIET)), "picked up by the owner: quiet");
        // with someone else now: the report stands
        UUID id3 = UUID.randomUUID(), inst3 = UUID.randomUUID();
        ledger.seen(id3, inst3, b.getUUID(), com.mrgregles.bsp_core.data.TotemLedger.PLACED, null, now);
        com.mrgregles.bsp_core.data.PlayerPersistent.addLogoutPlaced(a, record.apply(id3, inst3));
        h.assertTrue(com.mrgregles.bsp_core.event.TotemLogoutHandler.returnPlaced(a).equals(java.util.List.of(com.mrgregles.bsp_core.event.TotemLogoutHandler.Returned.GONE)), "taken by someone else: 'someone took it'");
        h.assertTrue(com.mrgregles.bsp_core.data.PlayerPersistent.takeLogoutPlaced(a).isEmpty(), "every record was consumed");
        ledger.forget(id2);
        ledger.forget(id3);
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void totem_wipe_gives_a_player_a_clean_slate(GameTestHelper h) {
        var server = server(h);
        var ledger = com.mrgregles.bsp_core.data.TotemLedger.get(server);
        var a = survivor(h);
        long now = server.overworld().getGameTime();
        BlockPos pos = new BlockPos(6, 1, 6);
        h.setBlock(pos, com.mrgregles.bsp_core.registry.ModBlocks.SHATTER_TOTEM.get());
        entity(h, pos, com.mrgregles.bsp_core.totem.ShatterTotemBlockEntity.class).setOwner(new com.mrgregles.bsp_core.totem.TotemOwner(a.getUUID(), a.getGameProfile().getName()));
        var carried = new ItemStack(com.mrgregles.bsp_core.registry.ModItems.SHATTER_TOTEM.get());
        new com.mrgregles.bsp_core.totem.TotemOwner(a.getUUID(), a.getGameProfile().getName()).applyTo(carried);
        a.getInventory().add(carried);
        UUID stray = UUID.randomUUID();
        ledger.seen(stray, UUID.randomUUID(), a.getUUID(), com.mrgregles.bsp_core.data.TotemLedger.HELD, null, now);
        com.mrgregles.bsp_core.data.PlayerPersistent.addLogoutPlaced(a, new com.mrgregles.bsp_core.data.PlayerPersistent.LogoutPlaced(h.getLevel().dimension(), h.absolutePos(pos), UUID.randomUUID(), UUID.randomUUID(), System.currentTimeMillis()));
        ledger.markGranted(a.getUUID());
        h.assertTrue(ledger.placedFor(a.getUUID()).size() == 1, "one placed totem before");
        var r = com.mrgregles.bsp_core.totem.TotemWipe.wipe(a);
        h.assertTrue(r.carried() == 1 && r.placed() == 1 && r.forgotten() >= 1 && r.logoutRecords() == 1 && r.granted(), "the wipe reports what it did: " + r);
        h.assertBlockNotPresent(com.mrgregles.bsp_core.registry.ModBlocks.SHATTER_TOTEM.get(), pos);
        h.assertTrue(ledger.placedFor(a.getUUID()).isEmpty() && ledger.sighting(stray) != null && ledger.sighting(stray).where() == com.mrgregles.bsp_core.data.TotemLedger.RETIRED,
                "nothing placed, the old totem retired (a copy of it would be a husk)");
        h.assertTrue(com.mrgregles.bsp_core.data.PlayerPersistent.takeLogoutPlaced(a).isEmpty(), "no logout placements left");
        var fresh = com.mrgregles.bsp_core.totem.TotemInventories.removeAll(a);
        h.assertTrue(fresh.size() == 1 && com.mrgregles.bsp_core.totem.TotemUpgrades.getTier(fresh.get(0)) == 0, "one fresh Tier I totem, as on a first join");
        h.assertTrue(ledger.hasBeenGranted(a.getUUID()), "and the grant is recorded again");
        for (ItemStack f : fresh) {
            UUID fid = com.mrgregles.bsp_core.totem.TotemIdentity.id(f);
            if (fid != null) {
                ledger.forget(fid);
            }
        }
        ledger.clearGranted(a.getUUID());
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void the_storage_api_hands_out_the_mysql_driver_bsp_core_uses(GameTestHelper h) {
        var driver = com.mrgregles.bsp_core.api.BspStorage.jdbcDriver();
        h.assertTrue(driver.isPresent(), "Connector/J is on the dev run's classpath, so a driver is found");
        String name = com.mrgregles.bsp_core.api.BspStorage.jdbcDriverClass().orElse("");
        h.assertTrue(name.endsWith("mysql.cj.jdbc.Driver") && name.equals(driver.get().getClass().getName()), "the MySQL driver comes first: " + name);
        h.assertTrue(com.mrgregles.bsp_core.api.BspStorage.jdbcUrlPrefix().orElse("").equals("jdbc:mysql://"), "and takes jdbc:mysql:// URLs");
        java.util.Properties props = new java.util.Properties();
        props.setProperty("user", "nobody");
        props.setProperty("password", "");
        try {
            h.assertTrue(driver.get().acceptsURL("jdbc:mysql://127.0.0.1:1/x"), "it accepts a MySQL URL");
            driver.get().connect("jdbc:mysql://127.0.0.1:1/x?connectTimeout=1500", props);
            h.fail("nothing listens on port 1, so the connection must fail");
        } catch (java.sql.SQLException expected) {
            h.assertFalse(String.valueOf(expected.getMessage()).contains("No suitable driver"), "the failure comes from inside the driver: " + expected.getMessage());
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void the_scores_api_reads_the_board_and_posts_a_change_when_points_move(GameTestHelper h) {
        var server = server(h);
        var a = survivor(h);
        List<com.mrgregles.bsp_core.api.event.ScoreEvent.Changed> seen = new ArrayList<>();
        java.util.function.Consumer<com.mrgregles.bsp_core.api.event.ScoreEvent.Changed> listener = e -> {
            if (e.getPlayer().equals(a.getUUID())) {
                seen.add(e);
            }
        };
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(listener);
        BlockPos pos = new BlockPos(2, 1, 2);
        try {
            com.mrgregles.bsp_core.score.ScoreService.refresh(server); // a baseline board
            h.assertTrue(com.mrgregles.bsp_core.api.BspScores.score(server, a.getUUID()).isEmpty(), "no totem, no line");
            h.setBlock(pos, ModBlocks.SHATTER_TOTEM.get());
            entity(h, pos, ShatterTotemBlockEntity.class).setOwner(new TotemOwner(a.getUUID(), a.getGameProfile().getName()));
            com.mrgregles.bsp_core.score.ScoreService.refresh(server);
            int one = com.mrgregles.bsp_core.score.ScoreService.tierPoints(0);
            h.assertTrue(com.mrgregles.bsp_core.api.BspScores.points(server, a.getUUID()) == one, "a Tier I totem is worth its points");
            h.assertTrue(com.mrgregles.bsp_core.api.BspScores.totemsHeld(server, a.getUUID()) == 1 && com.mrgregles.bsp_core.api.BspScores.bestTier(server, a.getUUID()) == 1, "one totem, best Tier I");
            h.assertTrue(com.mrgregles.bsp_core.api.BspScores.board(server).stream().anyMatch(s -> s.player().equals(a.getUUID()) && s.rank() >= 1), "and a ranked line on the board");
            h.assertTrue(seen.size() == 1 && seen.get(0).getPoints() == one && seen.get(0).getDelta() == one && seen.get(0).getTotems() == 1, "one change event: " + seen.size());
            com.mrgregles.bsp_core.score.ScoreService.refresh(server);
            h.assertTrue(seen.size() == 1, "an unchanged board posts nothing");
            h.setBlock(pos, Blocks.AIR);
            com.mrgregles.bsp_core.score.ScoreService.refresh(server);
            h.assertTrue(seen.size() == 2 && seen.get(1).getPoints() == 0 && seen.get(1).getDelta() == -one && seen.get(1).getBestTier() == 0, "losing the totem posts the drop to 0");
        } finally {
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.unregister(listener);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void scores_set_by_hand_ride_on_the_totems_points_and_go_with_the_season(GameTestHelper h) {
        var server = server(h);
        var a = survivor(h);
        UUID away = UUID.randomUUID(); // a player with no totems, not online
        BlockPos pos = new BlockPos(2, 1, 2);
        int one = com.mrgregles.bsp_core.score.ScoreService.tierPoints(0);
        List<com.mrgregles.bsp_core.score.ScoreAdjust.Result> got = new ArrayList<>();
        try {
            h.setBlock(pos, ModBlocks.SHATTER_TOTEM.get());
            entity(h, pos, ShatterTotemBlockEntity.class).setOwner(new TotemOwner(a.getUUID(), a.getGameProfile().getName()));
            com.mrgregles.bsp_core.score.ScoreAdjust.set(server, a.getUUID(), one + 9, "test", got::add);
            h.assertTrue(got.size() == 1 && got.get(0).ok() && got.get(0).adjust() == 9 && got.get(0).score() == one + 9, "set stores the difference from the totems: " + got);
            h.assertTrue(com.mrgregles.bsp_core.api.BspScores.points(server, a.getUUID()) == one + 9, "and the board shows the score set");
            h.assertTrue(com.mrgregles.bsp_core.score.ScoreService.local(server).stream().anyMatch(e -> e.id().equals(a.getUUID()) && e.points() == one + 9 && e.totems() == 1),
                    "the standings a season end reads carry it too");
            com.mrgregles.bsp_core.score.ScoreAdjust.add(server, a.getUUID(), -3, "test", got::add);
            h.assertTrue(got.get(1).adjust() == 6 && got.get(1).score() == one + 6, "add moves the adjustment: " + got.get(1));
            var row = com.mrgregles.bsp_core.admin.AdminService.snapshot(server, a, false).rows().stream().filter(r -> r.id().equals(a.getUUID())).findFirst().orElse(null);
            h.assertTrue(row != null && row.points() == one + 6 && row.totemPoints() == one && row.adjust() == 6, "the panel row splits the score: " + row);
            var buf = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
            com.mrgregles.bsp_core.network.AdminDataPacket.encode(com.mrgregles.bsp_core.admin.AdminService.snapshot(server, a, false), buf);
            var back = com.mrgregles.bsp_core.network.AdminDataPacket.decode(buf).rows().stream().filter(r -> r.id().equals(a.getUUID())).findFirst().orElse(null);
            h.assertTrue(back != null && back.points() == one + 6 && back.totemPoints() == one && back.adjust() == 6, "and keeps the split over the wire");
            h.setBlock(pos, Blocks.AIR);
            com.mrgregles.bsp_core.score.ScoreService.refresh(server);
            h.assertTrue(com.mrgregles.bsp_core.api.BspScores.points(server, a.getUUID()) == 6, "losing the totem still takes its points away");
            com.mrgregles.bsp_core.score.ScoreAdjust.set(server, a.getUUID(), 0, "test", got::add);
            h.assertTrue(got.get(2).adjust() == 0 && com.mrgregles.bsp_core.score.ScoreAdjust.of(server, a.getUUID()) == 0, "a score equal to the totems' leaves nothing stored");
            com.mrgregles.bsp_core.score.ScoreAdjust.add(server, a.getUUID(), -5, "test", got::add);
            h.assertTrue(got.get(3).score() == 0 && com.mrgregles.bsp_core.api.BspScores.score(server, a.getUUID()).map(sc -> sc.points() == 0).orElse(true), "a score never goes below 0");
            com.mrgregles.bsp_core.score.ScoreAdjust.set(server, away, 5, "test", got::add);
            h.assertTrue(com.mrgregles.bsp_core.score.ScoreService.local(server).stream().anyMatch(e -> e.id().equals(away) && e.points() == 5 && e.totems() == 0),
                    "a player with only a score set by hand is listed");
            h.assertTrue(com.mrgregles.bsp_core.admin.AdminService.snapshot(server, a, false).rows().stream().anyMatch(r -> r.id().equals(away) && r.points() == 5 && r.totemPoints() == 0),
                    "and shown on the panel");
            com.mrgregles.bsp_core.score.ScoreAdjust.clear(server, away, "test", got::add);
            h.assertTrue(com.mrgregles.bsp_core.score.ScoreAdjust.of(server, away) == 0, "clear removes it");
            com.mrgregles.bsp_core.score.ScoreAdjust.set(server, away, 4, "test", got::add);
            com.mrgregles.bsp_core.score.ScoreAdjust.clearAll(server);
            h.assertTrue(com.mrgregles.bsp_core.score.ScoreAdjust.all(server).isEmpty(), "a season end clears every score set by hand");
        } finally {
            com.mrgregles.bsp_core.score.ScoreAdjust.clear(server, a.getUUID(), "test", r -> {});
            com.mrgregles.bsp_core.score.ScoreAdjust.clear(server, away, "test", r -> {});
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void totem_forget_leaves_nothing_and_gives_nothing_back_online_or_offline(GameTestHelper h) {
        var server = server(h);
        var ledger = com.mrgregles.bsp_core.data.TotemLedger.get(server);
        var a = survivor(h);
        BlockPos pos = new BlockPos(2, 1, 2);
        h.setBlock(pos, ModBlocks.SHATTER_TOTEM.get());
        entity(h, pos, ShatterTotemBlockEntity.class).setOwner(new TotemOwner(a.getUUID(), a.getGameProfile().getName()));
        var carried = new ItemStack(com.mrgregles.bsp_core.registry.ModItems.SHATTER_TOTEM.get());
        new TotemOwner(a.getUUID(), a.getGameProfile().getName()).applyTo(carried);
        a.getInventory().add(carried);
        ledger.markGranted(a.getUUID());
        // a mock player is not in the player list, so this is the offline path: placed totems go, the inventory is not opened
        var offline = com.mrgregles.bsp_core.totem.TotemWipe.forget(server, a.getUUID());
        h.assertTrue(offline.placed() == 1 && offline.carried() == 0 && !offline.granted(), "offline: the placed totem goes, nothing given: " + offline);
        h.assertBlockNotPresent(ModBlocks.SHATTER_TOTEM.get(), pos);
        h.assertTrue(ledger.placedFor(a.getUUID()).isEmpty() && !ledger.hasBeenGranted(a.getUUID()), "no placed record and no grant left");
        h.assertTrue(com.mrgregles.bsp_core.totem.TotemInventories.removeAll(a).size() == 1, "the offline path left the saved inventory alone");
        // a placed totem of someone who never joined this run
        UUID ghost = UUID.randomUUID();
        BlockPos pos2 = new BlockPos(4, 1, 4);
        h.setBlock(pos2, ModBlocks.SHATTER_TOTEM.get());
        entity(h, pos2, ShatterTotemBlockEntity.class).setOwner(new TotemOwner(ghost, "SSTBot_0001"));
        h.assertTrue(com.mrgregles.bsp_core.api.BspTotems.forgetPlayer(server, ghost) == 1, "the api reports one totem taken");
        h.assertBlockNotPresent(ModBlocks.SHATTER_TOTEM.get(), pos2);
        h.assertTrue(com.mrgregles.bsp_core.api.BspTotems.placed(server, ghost).isEmpty(), "and nothing of it is left");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void steal_and_level_lookups_never_load_a_totems_chunk(GameTestHelper h) {
        var server = server(h);
        var level = h.getLevel();
        var ledger = com.mrgregles.bsp_core.data.TotemLedger.get(server);
        UUID owner = UUID.randomUUID();
        // a totem the ledger knows of, far off in a chunk nobody has loaded
        BlockPos far = new BlockPos(2_900_000, 64, 2_900_000);
        net.minecraft.core.GlobalPos where = net.minecraft.core.GlobalPos.of(level.dimension(), far);
        h.assertFalse(level.hasChunk(far.getX() >> 4, far.getZ() >> 4), "the far chunk starts unloaded");
        ledger.recordPlaced(owner, where, 2);
        ledger.recordLevels(where, Map.of(TotemUpgrades.Buff.EXTRA_HOMES.key, 3));
        try {
            com.mrgregles.bsp_core.api.BspTotems.stealsAnywhere(server);
            com.mrgregles.bsp_core.api.BspTotems.beingStolen(server, owner);
            com.mrgregles.bsp_core.api.BspTotems.thiefAt(level, far);
            int homes = com.mrgregles.bsp_core.api.BspTotems.highestLevel(server, owner, TotemUpgrades.Buff.EXTRA_HOMES);
            h.assertTrue(homes == 3, "the level comes from the ledger: " + homes);
            h.assertFalse(level.hasChunk(far.getX() >> 4, far.getZ() >> 4), "and no lookup loaded the chunk");
        } finally {
            ledger.recordRemoved(where);
        }
        // a loaded totem keeps the ledger's levels current as upgrades are bought
        BlockPos pos = new BlockPos(2, 1, 2);
        h.setBlock(pos, ModBlocks.SHATTER_TOTEM.get());
        var be = entity(h, pos, ShatterTotemBlockEntity.class);
        UUID a = UUID.randomUUID();
        be.setOwner(new TotemOwner(a, "levels"));
        be.setUpgradeLevel(TotemUpgrades.Buff.SWIFT_TRAVEL, 2);
        var here = net.minecraft.core.GlobalPos.of(level.dimension(), h.absolutePos(pos));
        h.assertTrue(ledger.hasLevels(here) && ledger.levelAt(here, TotemUpgrades.Buff.SWIFT_TRAVEL.key) == 2, "the ledger follows the bought level");
        be.resetUpgrades();
        h.assertTrue(ledger.levelAt(here, TotemUpgrades.Buff.SWIFT_TRAVEL.key) == 0, "and a reset");
        h.setBlock(pos, Blocks.AIR);
        h.succeed();
    }

    /** Request R11: on a server where the player has no totem (the spawn hub), their totems placed on the other servers count. */
    @GameTest(template = EMPTY)
    public void totem_levels_placed_on_other_servers_count_here(GameTestHelper h) {
        var server = server(h);
        var player = h.makeMockPlayer();
        UUID id = player.getUUID(), other = UUID.randomUUID();
        var homes = TotemUpgrades.Buff.EXTRA_HOMES;
        var swift = TotemUpgrades.Buff.SWIFT_TRAVEL;
        try {
            h.assertTrue(com.mrgregles.bsp_core.api.BspTotems.highestLevel(player, homes) == 0, "no totem anywhere, level 0");
            // as read from the totems table: two of the player's totems on other servers, and someone else's
            com.mrgregles.bsp_core.storage.RemoteTotemLevels.apply(List.of(
                    new com.mrgregles.bsp_core.storage.RemoteTotemLevels.Row(id, "extra_homes=3,swift_travel=1"),
                    new com.mrgregles.bsp_core.storage.RemoteTotemLevels.Row(id, "extra_homes=2"),
                    new com.mrgregles.bsp_core.storage.RemoteTotemLevels.Row(other, "extra_homes=4,swift_travel=5")));
            int h1 = com.mrgregles.bsp_core.api.BspTotems.highestLevel(player, homes);
            h.assertTrue(h1 == 3, "the best of the player's totems elsewhere counts: " + h1);
            h.assertTrue(com.mrgregles.bsp_core.api.BspTotems.highestLevel(server, id, homes) == 3, "by id as well");
            h.assertTrue(com.mrgregles.bsp_core.api.BspTotems.highestLevel(player, swift) == 1, "someone else's totem does not count");
            // a carried totem with a higher level still wins
            var totem = new net.minecraft.world.item.ItemStack(com.mrgregles.bsp_core.registry.ModItems.SHATTER_TOTEM.get());
            new TotemOwner(id, "Erin").applyTo(totem);
            TotemUpgrades.setLevel(totem, homes, 5);
            player.getInventory().add(totem);
            h.assertTrue(com.mrgregles.bsp_core.api.BspTotems.highestLevel(player, homes) == 5, "the carried totem's level is higher");
            player.getInventory().clearContent();
            // the totem is stolen on its server: its row is the thief's now
            com.mrgregles.bsp_core.storage.RemoteTotemLevels.apply(List.of(
                    new com.mrgregles.bsp_core.storage.RemoteTotemLevels.Row(id, "extra_homes=2"),
                    new com.mrgregles.bsp_core.storage.RemoteTotemLevels.Row(other, "extra_homes=3,swift_travel=1")));
            h.assertTrue(com.mrgregles.bsp_core.api.BspTotems.highestLevel(player, homes) == 2, "a stolen totem stops counting for its old owner");
            h.assertTrue(com.mrgregles.bsp_core.api.BspTotems.highestLevel(server, other, homes) == 3, "and counts for the thief");
            // and the last one is removed
            com.mrgregles.bsp_core.storage.RemoteTotemLevels.apply(List.of());
            h.assertTrue(com.mrgregles.bsp_core.api.BspTotems.highestLevel(player, homes) == 0, "a removed totem stops counting");
        } finally {
            com.mrgregles.bsp_core.storage.RemoteTotemLevels.apply(List.of());
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void totem_levels_column_text_reads_back(GameTestHelper h) {
        String text = com.mrgregles.bsp_core.storage.RemoteTotemLevels.encode(Map.of("swift_travel", 2, "extra_homes", 3, "ward", 0));
        h.assertTrue(text.equals("extra_homes=3,swift_travel=2"), "sorted by key, levels of 0 left out: " + text);
        h.assertTrue(com.mrgregles.bsp_core.storage.RemoteTotemLevels.decode(text).equals(Map.of("extra_homes", 3, "swift_travel", 2)), "and read back");
        h.assertTrue(com.mrgregles.bsp_core.storage.RemoteTotemLevels.encode(Map.of()).isEmpty(), "no levels, an empty column");
        h.assertTrue(com.mrgregles.bsp_core.storage.RemoteTotemLevels.decode("").isEmpty() && com.mrgregles.bsp_core.storage.RemoteTotemLevels.decode(null).isEmpty(), "an empty column, no levels");
        var junk = com.mrgregles.bsp_core.storage.RemoteTotemLevels.decode("ward=x,=4,alarm,fortify=-1, healing = 2 ");
        h.assertTrue(junk.equals(Map.of("healing", 2)), "unreadable pairs are skipped: " + junk);
        h.succeed();
    }

    /** A totem that changes owner (a steal) keeps its levels in the ledger, for the new owner only: here at once, and so in the network's row. */
    @GameTest(template = EMPTY)
    public void a_stolen_totems_levels_count_for_the_thief_at_once(GameTestHelper h) {
        var server = server(h);
        var ledger = com.mrgregles.bsp_core.data.TotemLedger.get(server);
        BlockPos pos = new BlockPos(2, 1, 2);
        h.setBlock(pos, ModBlocks.SHATTER_TOTEM.get());
        var be = entity(h, pos, ShatterTotemBlockEntity.class);
        UUID owner = UUID.randomUUID(), thief = UUID.randomUUID();
        var homes = TotemUpgrades.Buff.EXTRA_HOMES;
        var here = net.minecraft.core.GlobalPos.of(h.getLevel().dimension(), h.absolutePos(pos));
        try {
            be.setOwner(new TotemOwner(owner, "owner"));
            be.setUpgradeLevel(homes, 2);
            h.assertTrue(com.mrgregles.bsp_core.api.BspTotems.highestLevel(server, owner, homes) == 2, "the owner's level");
            be.setOwner(new TotemOwner(thief, "thief"));
            h.assertTrue(ledger.hasLevels(here) && ledger.levelAt(here, homes.key) == 2, "the ledger keeps the levels through the change of owner");
            h.assertTrue(thief.equals(ledger.ownerAt(here)), "under the thief");
            h.assertTrue(com.mrgregles.bsp_core.api.BspTotems.highestLevel(server, thief, homes) == 2, "the thief's level");
            h.assertTrue(com.mrgregles.bsp_core.api.BspTotems.highestLevel(server, owner, homes) == 0, "the old owner's level is gone");
            h.assertTrue(ledger.levelRows().stream().anyMatch(r -> r.pos().equals(here) && r.owner().equals(thief) && r.levels().equals("extra_homes=2")),
                    "the row written to the network is the thief's, with the levels");
        } finally {
            h.setBlock(pos, Blocks.AIR);
            ledger.recordRemoved(here);
        }
        h.succeed();
    }

    /** Stands in for BSP-RankUp's TeamProvider, which is not loaded in this run. */
    public interface SameTeamQuestion {
        boolean sameTeam(UUID a, UUID b);
    }

    @GameTest(template = EMPTY)
    public void rankup_team_provider_answers_with_bsp_cores_teams(GameTestHelper h) {
        var server = server(h);
        var a = survivor(h);
        var b = survivor(h);
        var c = survivor(h);
        var provider = (SameTeamQuestion) com.mrgregles.bsp_core.compat.RankUpHook.teamProvider(SameTeamQuestion.class);
        h.assertFalse(provider.sameTeam(a.getUUID(), b.getUUID()), "no team yet");
        h.assertTrue(com.mrgregles.bsp_core.team.Teams.create(a, teamName("Kill"), net.minecraft.ChatFormatting.GOLD).ok(), "a team is made");
        try {
            h.assertTrue(com.mrgregles.bsp_core.team.Teams.invite(a, b).ok() && com.mrgregles.bsp_core.team.Teams.accept(b).ok(), "b joins");
            h.assertTrue(provider.sameTeam(a.getUUID(), b.getUUID()) && provider.sameTeam(b.getUUID(), a.getUUID()), "teammates either way round");
            h.assertFalse(provider.sameTeam(a.getUUID(), c.getUUID()) || provider.sameTeam(a.getUUID(), a.getUUID()), "an outsider is not, nor is a player their own teammate");
            h.assertTrue(provider.equals(provider) && !provider.toString().isEmpty(), "the object methods answer");
        } finally {
            com.mrgregles.bsp_core.team.Teams.disband(a);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void every_upgrade_on_the_tree_can_be_clicked_and_has_its_own_label(GameTestHelper h) {
        java.util.Set<String> labels = new java.util.HashSet<>();
        for (TotemUpgrades.Buff b : TotemUpgrades.TOTEM_BUFFS) {
            int[] p = com.mrgregles.bsp_core.client.TreeLayout.at(b);
            h.assertTrue(com.mrgregles.bsp_core.client.TreeLayout.nodeAt(p[0], p[1]) == b, "clicking " + b + "'s node picks it, not a node drawn on the same spot");
            h.assertTrue(labels.add(com.mrgregles.bsp_core.client.TreeLayout.abbr(b)), "two nodes read " + com.mrgregles.bsp_core.client.TreeLayout.abbr(b));
            for (TotemUpgrades.Buff o : TotemUpgrades.TOTEM_BUFFS) {
                int[] q = com.mrgregles.bsp_core.client.TreeLayout.at(o);
                h.assertTrue(o == b || Math.abs(p[0] - q[0]) >= 9 || Math.abs(p[1] - q[1]) >= 9, b + " and " + o + " sit almost on one spot");
            }
        }
        int[] home = com.mrgregles.bsp_core.client.TreeLayout.at(TotemUpgrades.Buff.EXTRA_HOMES), sanct = com.mrgregles.bsp_core.client.TreeLayout.at(TotemUpgrades.Buff.SANCTUARY);
        h.assertTrue(Math.abs(home[0] - sanct[0]) >= 14 || Math.abs(home[1] - sanct[1]) >= 14, "Extra Homes no longer sits under Sanctuary");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void herald_is_one_level_after_alarm_and_locked_where_discord_is_off(GameTestHelper h) {
        var herald = TotemUpgrades.Buff.HERALD;
        h.assertTrue(herald.parent() == TotemUpgrades.Buff.ALARM && herald.branch() == TotemUpgrades.Branch.BASE && herald.placedOnly && herald.single && herald.maxLevel() == 1,
                "a one-level Base power after Alarm");
        h.assertTrue(herald.ordinal() == TotemUpgrades.Buff.TRIPWIRE.ordinal() - 1, "appended after Swift Travel and before Tripwire, so the ordinals already saved and sent keep their meaning");
        // priced like Sentinel: Raid coins and XP, in the coin of its own tier, once
        var price = TotemUpgrades.price(herald, 0);
        int coins = com.mrgregles.bsp_core.BSPConfig.RAID_LEVEL_COINS.get().get(0), xp = com.mrgregles.bsp_core.BSPConfig.RAID_LEVEL_XP.get().get(0) * (herald.tier + 1);
        h.assertTrue(price != null && price.coin() == com.mrgregles.bsp_core.coin.CoinTier.values()[herald.tier] && price.coins() == coins && price.xp() == xp,
                "Raid prices: " + (price == null ? null : price.coins() + " x " + price.coin() + ", " + price.xp() + " XP"));
        h.assertTrue(TotemUpgrades.price(herald, 1) == null, "nothing more to buy after level 1");
        // the switch: on only where the network's bot is set up, never in a single-player or LAN world
        h.assertTrue(com.mrgregles.bsp_core.discord.Herald.available(true, false), "on with discord.enabled on a server");
        h.assertFalse(com.mrgregles.bsp_core.discord.Herald.available(true, true), "never in single player");
        h.assertFalse(com.mrgregles.bsp_core.discord.Herald.available(false, false), "off by default");
        h.assertFalse(com.mrgregles.bsp_core.discord.Herald.available(), "this test server has discord.enabled off");
        // at a placed tier II totem with Alarm at level 2, through the real buy path
        BlockPos pos = new BlockPos(2, 1, 2);
        h.setBlock(pos, ModBlocks.SHATTER_TOTEM.get());
        var be = entity(h, pos, ShatterTotemBlockEntity.class);
        var player = com.mrgregles.bsp_core.gametest.MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.CREATIVE); // creative: nothing to pay
        be.setOwner(new TotemOwner(player.getUUID(), player.getGameProfile().getName()));
        be.setTier(herald.tier);
        be.setUpgradeLevel(TotemUpgrades.Buff.ALARM, 2);
        boolean before = com.mrgregles.bsp_core.BSPConfig.DISCORD_ENABLED.get();
        try {
            com.mrgregles.bsp_core.BSPConfig.DISCORD_ENABLED.set(false);
            h.assertTrue(whyKey(TotemUpgrades.whyNot(herald, be::getUpgradeLevel, be.getTier(), player)).equals("gui.bsp_core.tree.why.discord"), "locked: the server is not linked to Discord");
            be.tryBuy(player, herald.ordinal());
            h.assertTrue(be.getUpgradeLevel(herald) == 0, "the server refuses to sell it");
            com.mrgregles.bsp_core.BSPConfig.DISCORD_ENABLED.set(true);
            h.assertTrue(whyKey(TotemUpgrades.whyNot(herald, b -> b == TotemUpgrades.Buff.ALARM ? 1 : 0, herald.tier, player)).equals("gui.bsp_core.tree.why.parent"), "Alarm must reach level 2 first");
            h.assertTrue(whyKey(TotemUpgrades.whyNot(herald, be::getUpgradeLevel, herald.tier - 1, player)).equals("gui.bsp_core.tree.why.tier"), "and the totem its tier");
            h.assertTrue(TotemUpgrades.whyNot(herald, be::getUpgradeLevel, be.getTier(), player) == null, "open once Discord is on");
            be.tryBuy(player, herald.ordinal());
            h.assertTrue(be.getUpgradeLevel(herald) == 1, "bought");
            be.tryBuy(player, herald.ordinal());
            h.assertTrue(be.getUpgradeLevel(herald) == 1, "one level only");
        } finally {
            com.mrgregles.bsp_core.BSPConfig.DISCORD_ENABLED.set(before);
        }
        h.setBlock(pos, Blocks.AIR);
        h.succeed();
    }

    /** A placed totem owned by a stranger who is not online, with Herald at {@code herald}. */
    private static ShatterTotemBlockEntity heraldTotem(GameTestHelper h, BlockPos pos, int herald) {
        h.setBlock(pos, ModBlocks.SHATTER_TOTEM.get());
        var be = entity(h, pos, ShatterTotemBlockEntity.class);
        be.setOwner(new TotemOwner(UUID.randomUUID(), "Owner"));
        be.setTier(1);
        be.setUpgradeLevel(TotemUpgrades.Buff.ALARM, 2);
        be.setUpgradeLevel(TotemUpgrades.Buff.HERALD, herald);
        return be;
    }

    /** A thief standing a block from the totem at {@code pos}, holding {@code offhand}. */
    private static net.minecraft.server.level.ServerPlayer thiefAt(GameTestHelper h, BlockPos pos, ItemStack offhand) {
        var thief = com.mrgregles.bsp_core.gametest.MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        BlockPos at = h.absolutePos(pos);
        thief.setPos(at.getX() + 1.5, at.getY(), at.getZ() + 0.5);
        thief.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, offhand);
        return thief;
    }

    @GameTest(template = EMPTY)
    public void discord_alerts_go_out_when_the_game_warns_once_per_steal(GameTestHelper h) {
        // mock players are not on the player list, so a steal ends at its first tick: everything here happens in this one tick
        var sent = new ArrayList<com.mrgregles.bsp_core.discord.DiscordAlert>();
        com.mrgregles.bsp_core.discord.AlertSender recorder = sent::add;
        var CHANNEL = com.mrgregles.bsp_core.discord.DiscordAlert.Type.CHANNEL;
        BlockPos p1 = new BlockPos(2, 1, 2), p2 = new BlockPos(9, 1, 2), p3 = new BlockPos(16, 1, 2);
        com.mrgregles.bsp_core.discord.DiscordAlerts.listen(recorder);
        try {
            // a totem with Herald: the public line and the owner's message, at the moment the game warns (no Shroud: at once)
            var t1 = heraldTotem(h, p1, 1);
            UUID o1 = t1.getOwner().orElseThrow().uuid();
            var thief = thiefAt(h, p1, ItemStack.EMPTY);
            int n = sent.size();
            t1.tryStartSteal(thief);
            h.assertTrue(t1.getSteal().isPresent(), "the steal started");
            var got = List.copyOf(sent.subList(n, sent.size()));
            h.assertTrue(got.size() == 2, "the public line and one direct message: " + got);
            var line = got.stream().filter(a -> a.type() == CHANNEL).findFirst().orElseThrow();
            String json = line.toJson();
            var keys = com.google.gson.JsonParser.parseString(json).getAsJsonObject().keySet();
            h.assertTrue(keys.equals(java.util.Set.of("v", "type", "server", "sentAt")) && line.player() == null, "the public line names the server and nothing else: " + json);
            h.assertFalse(json.contains(thief.getGameProfile().getName()) || json.contains(o1.toString()), "no thief and no owner in it");
            var dm = got.stream().filter(a -> a.type() == com.mrgregles.bsp_core.discord.DiscordAlert.Type.WARNING).findFirst().orElseThrow();
            BlockPos at = h.absolutePos(p1);
            h.assertTrue(o1.equals(dm.player()) && dm.thief().equals(thief.getGameProfile().getName()) && dm.x() == at.getX() && dm.y() == at.getY() && dm.z() == at.getZ()
                    && dm.secondsLeft() > 0 && dm.world().equals(h.getLevel().dimension().location().toString()), "the owner's message: who, where and how long: " + dm.toJson());
            n = sent.size();
            t1.tryStartSteal(thief);
            h.assertTrue(sent.size() == n, "trying again sends nothing");
            // a totem without Herald: the public line only
            var t2 = heraldTotem(h, p2, 0);
            n = sent.size();
            t2.tryStartSteal(thiefAt(h, p2, ItemStack.EMPTY));
            got = List.copyOf(sent.subList(n, sent.size()));
            h.assertTrue(t2.getSteal().isPresent() && got.size() == 1 && got.get(0).type() == CHANNEL, "no Herald, no direct message: " + got);
            // a thief with Shroud: the game has not warned the owner yet, so neither has Discord
            var t3 = heraldTotem(h, p3, 1);
            var raid = new ItemStack(com.mrgregles.bsp_core.registry.ModItems.SHATTER_TOTEM.get());
            TotemUpgrades.setLevel(raid, TotemUpgrades.Buff.SHROUD, 1);
            n = sent.size();
            t3.tryStartSteal(thiefAt(h, p3, raid));
            h.assertTrue(t3.getSteal().isPresent() && sent.size() == n, "Shroud hides the steal on Discord too: " + sent.subList(n, sent.size()));
            // the ends: only the owner who was told hears the outcome
            n = sent.size();
            h.setBlock(p1, Blocks.AIR);
            got = List.copyOf(sent.subList(n, sent.size()));
            h.assertTrue(got.size() == 1 && got.get(0).type() == com.mrgregles.bsp_core.discord.DiscordAlert.Type.SAVED && o1.equals(got.get(0).player())
                    && got.get(0).reason().equals("totem_gone"), "the outcome, once: " + got);
            n = sent.size();
            h.setBlock(p2, Blocks.AIR);
            h.setBlock(p3, Blocks.AIR);
            h.assertTrue(sent.size() == n, "no outcome for an owner who got no message: " + sent.subList(n, sent.size()));
        } finally {
            com.mrgregles.bsp_core.discord.DiscordAlerts.stopListening(recorder);
            h.setBlock(p1, Blocks.AIR);
            h.setBlock(p2, Blocks.AIR);
            h.setBlock(p3, Blocks.AIR);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void discord_alerts_give_a_player_one_warning_at_a_time_and_name_the_server(GameTestHelper h) {
        h.assertFalse(com.mrgregles.bsp_core.discord.DiscordAlerts.on(), "off on a server with discord.enabled off");
        var sent = new ArrayList<com.mrgregles.bsp_core.discord.DiscordAlert>();
        com.mrgregles.bsp_core.discord.AlertSender recorder = sent::add;
        var dim = h.getLevel().dimension();
        // far-off spots no other test uses
        var a = net.minecraft.core.GlobalPos.of(dim, new BlockPos(2_000_001, 64, 1));
        var b = net.minecraft.core.GlobalPos.of(dim, new BlockPos(2_000_001, 64, 2));
        var c = net.minecraft.core.GlobalPos.of(dim, new BlockPos(2_000_001, 64, 3));
        UUID owner = UUID.randomUUID();
        String nameBefore = com.mrgregles.bsp_core.BSPConfig.DISCORD_SERVER_NAME.get();
        com.mrgregles.bsp_core.discord.DiscordAlerts.listen(recorder);
        try {
            long t0 = 1_000_000;
            com.mrgregles.bsp_core.discord.DiscordAlerts.warned(a, owner, 1, "Ann", 60, t0);
            h.assertTrue(sent.size() == 2, "first raid: the line and the message: " + sent);
            com.mrgregles.bsp_core.discord.DiscordAlerts.warned(b, owner, 1, "Ann", 60, t0 + 5_000);
            h.assertTrue(sent.size() == 3 && sent.get(2).type() == com.mrgregles.bsp_core.discord.DiscordAlert.Type.CHANNEL, "a second totem raided 5 s later: the line, but no second message: " + sent);
            com.mrgregles.bsp_core.discord.DiscordAlerts.ended(b, owner, "Ann", true, "", t0 + 6_000);
            h.assertTrue(sent.size() == 3, "no outcome for the steal they were not told about");
            com.mrgregles.bsp_core.discord.DiscordAlerts.ended(a, owner, "Ann", true, "", t0 + 7_000);
            var stolen = sent.get(3);
            h.assertTrue(stolen.type() == com.mrgregles.bsp_core.discord.DiscordAlert.Type.STOLEN && owner.equals(stolen.player()) && !stolen.toJson().contains("\"reason\""),
                    "the steal worked: " + stolen.toJson());
            com.mrgregles.bsp_core.discord.DiscordAlerts.warned(c, owner, 1, "Ann", 60, t0 + com.mrgregles.bsp_core.discord.DiscordAlerts.PLAYER_GAP_MS);
            h.assertTrue(sent.size() == 6 && sent.get(5).type() == com.mrgregles.bsp_core.discord.DiscordAlert.Type.WARNING, "30 s on, a new raid gets its message: " + sent);
            com.mrgregles.bsp_core.discord.DiscordAlerts.ended(c, owner, "Ann", false, "message.bsp_core.steal.failed_left", t0 + 40_000);
            h.assertTrue(sent.get(6).type() == com.mrgregles.bsp_core.discord.DiscordAlert.Type.SAVED && sent.get(6).reason().equals("left"), "saved: the thief walked away: " + sent.get(6).toJson());
            for (var reason : new String[][]{{"message.bsp_core.steal.failed_thief_gone", "interrupted"}, {"message.bsp_core.steal.totem_gone", "totem_gone"},
                    {"message.bsp_core.steal.cancelled_admin", "cancelled"}, {"something.else", "ended"}}) {
                var o = com.mrgregles.bsp_core.discord.DiscordAlert.outcome(owner, "s", a, "Ann", false, reason[0], t0);
                h.assertTrue(o.reason().equals(reason[1]), reason[0] + " reads " + o.reason());
            }
            // the server's name: discord.serverName, else storage.serverId
            com.mrgregles.bsp_core.BSPConfig.DISCORD_SERVER_NAME.set("");
            h.assertTrue(com.mrgregles.bsp_core.discord.DiscordAlerts.serverName().equals(com.mrgregles.bsp_core.BSPConfig.STORAGE_SERVER_ID.get()), "empty: the server id");
            com.mrgregles.bsp_core.BSPConfig.DISCORD_SERVER_NAME.set("Frostwarf");
            int n = sent.size();
            com.mrgregles.bsp_core.discord.DiscordAlerts.warned(a, UUID.randomUUID(), 0, "Bo", 60, t0);
            h.assertTrue(sent.size() == n + 1 && sent.get(n).server().equals("Frostwarf"), "the line names the server as set: " + sent.get(n).toJson());
            com.mrgregles.bsp_core.discord.DiscordAlerts.ended(a, null, "Bo", false, "", t0);
        } finally {
            com.mrgregles.bsp_core.BSPConfig.DISCORD_SERVER_NAME.set(nameBefore);
            com.mrgregles.bsp_core.discord.DiscordAlerts.stopListening(recorder);
        }
        h.succeed();
    }

    /** Stands in for Redis: answers at once, keeps what the bot would see. */
    private static final class FakeLinkStore implements com.mrgregles.bsp_core.discord.LinkStore {
        final java.util.Map<String, UUID> codes = new java.util.HashMap<>();
        final java.util.Set<UUID> linked = new java.util.HashSet<>(), unlinked = new java.util.HashSet<>();
        boolean down;

        @Override
        public void putCode(String code, @javax.annotation.Nullable String previous, UUID player, String name, int seconds, java.util.function.Consumer<Boolean> then) {
            if (down) {
                then.accept(false);
                return;
            }
            if (previous != null) {
                codes.remove(previous);
            }
            codes.put(code, player);
            then.accept(true);
        }

        @Override
        public void isLinked(UUID player, java.util.function.Consumer<Boolean> then) {
            then.accept(down ? null : linked.contains(player));
        }

        @Override
        public void unlink(UUID player, @javax.annotation.Nullable String code, java.util.function.Consumer<Boolean> then) {
            linked.remove(player);
            if (code != null) {
                codes.remove(code);
            }
            unlinked.add(player);
            then.accept(!down);
        }

        final java.util.Set<UUID> undelivered = new java.util.HashSet<>();

        @Override
        public void takeUndelivered(UUID player, java.util.function.Consumer<Boolean> then) {
            then.accept(down ? null : undelivered.remove(player));
        }
    }

    @GameTest(template = EMPTY)
    public void a_player_whose_discord_message_bounced_is_told_once_at_login(GameTestHelper h) {
        UUID who = UUID.randomUUID();
        var told = new ArrayList<net.minecraft.network.chat.Component>();
        com.mrgregles.bsp_core.discord.DiscordLinks.atLogin(who, told::add);
        h.assertTrue(told.isEmpty(), "nothing where Discord is off");
        var fake = new FakeLinkStore();
        com.mrgregles.bsp_core.discord.DiscordLinks.useStore(fake);
        try {
            com.mrgregles.bsp_core.discord.DiscordLinks.atLogin(who, told::add);
            h.assertTrue(told.isEmpty(), "no note from the bot, no line");
            fake.undelivered.add(who);
            com.mrgregles.bsp_core.discord.DiscordLinks.atLogin(who, told::add);
            h.assertTrue(told.size() == 1 && whyKey(told.get(0)).equals("message.bsp_core.discord.undelivered"), "the line: " + told);
            h.assertFalse(fake.undelivered.contains(who), "the note is taken");
            com.mrgregles.bsp_core.discord.DiscordLinks.atLogin(who, told::add);
            h.assertTrue(told.size() == 1, "and told only once");
            fake.down = true;
            fake.undelivered.add(who);
            com.mrgregles.bsp_core.discord.DiscordLinks.atLogin(who, told::add);
            h.assertTrue(told.size() == 1, "Redis away: nothing, and the note waits for a later login");
        } finally {
            com.mrgregles.bsp_core.discord.DiscordLinks.useStore(null);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void discord_link_codes_work_once_and_hold_no_discord_details(GameTestHelper h) {
        for (int i = 0; i < 300; i++) {
            String code = com.mrgregles.bsp_core.discord.DiscordLinks.newCode();
            h.assertTrue(com.mrgregles.bsp_core.discord.DiscordLinks.isCode(code) && code.chars().noneMatch(c -> "0O1IL".indexOf(c) >= 0), "a code is six easy characters: " + code);
        }
        UUID who = UUID.randomUUID();
        var last = new com.mrgregles.bsp_core.discord.DiscordLinks.Status[1];
        java.util.function.Consumer<com.mrgregles.bsp_core.discord.DiscordLinks.Status> keep = s -> last[0] = s;
        long now = 5_000_000;
        h.assertFalse(com.mrgregles.bsp_core.discord.DiscordLinks.on(), "off on a server with discord.enabled off");
        com.mrgregles.bsp_core.discord.DiscordLinks.link(who, "Ann", now, keep);
        h.assertTrue(last[0].state() == com.mrgregles.bsp_core.discord.DiscordLinks.State.OFF, "no code where Discord is off");
        var fake = new FakeLinkStore();
        com.mrgregles.bsp_core.discord.DiscordLinks.useStore(fake);
        try {
            com.mrgregles.bsp_core.discord.DiscordLinks.link(who, "Ann", now, keep);
            String first = last[0].code();
            h.assertTrue(last[0].state() == com.mrgregles.bsp_core.discord.DiscordLinks.State.CODE && who.equals(fake.codes.get(first)) && last[0].secondsLeft() == 600, "a code for ten minutes: " + last[0]);
            var value = com.google.gson.JsonParser.parseString(com.mrgregles.bsp_core.discord.RedisLinkStore.codeValue(who, "Ann", now)).getAsJsonObject();
            h.assertTrue(value.keySet().equals(java.util.Set.of("v", "player", "name", "server", "expiresAt")), "the bot learns whose code it is, nothing more: " + value);
            com.mrgregles.bsp_core.discord.DiscordLinks.status(who, now + 60_000, keep);
            h.assertTrue(last[0].state() == com.mrgregles.bsp_core.discord.DiscordLinks.State.CODE && last[0].code().equals(first) && last[0].secondsLeft() == 540, "the code waits: " + last[0]);
            com.mrgregles.bsp_core.discord.DiscordLinks.link(who, "Ann", now + 61_000, keep);
            h.assertTrue(!last[0].code().equals(first) && !fake.codes.containsKey(first) && fake.codes.size() == 1, "a new code replaces the old one");
            for (int i = 3; i <= com.mrgregles.bsp_core.discord.DiscordLinks.CODES_PER_HOUR; i++) {
                com.mrgregles.bsp_core.discord.DiscordLinks.link(who, "Ann", now + i * 1000L, keep);
                h.assertTrue(last[0].state() == com.mrgregles.bsp_core.discord.DiscordLinks.State.CODE, "code " + i);
            }
            String fifth = last[0].code();
            com.mrgregles.bsp_core.discord.DiscordLinks.link(who, "Ann", now + 10_000, keep);
            h.assertTrue(last[0].state() == com.mrgregles.bsp_core.discord.DiscordLinks.State.TOO_MANY && fake.codes.containsKey(fifth), "five codes an hour; the last still works");
            // the bot took the code and marked the player linked
            fake.codes.clear();
            fake.linked.add(who);
            com.mrgregles.bsp_core.discord.DiscordLinks.status(who, now + 20_000, keep);
            h.assertTrue(last[0].state() == com.mrgregles.bsp_core.discord.DiscordLinks.State.LINKED && last[0].code().isEmpty(), "linked, and no code shown any more");
            com.mrgregles.bsp_core.discord.DiscordLinks.unlink(who, keep);
            h.assertTrue(last[0].state() == com.mrgregles.bsp_core.discord.DiscordLinks.State.NOT_LINKED && fake.unlinked.contains(who) && !fake.linked.contains(who), "unlinked, and the bot is told");
            var bye = com.google.gson.JsonParser.parseString(com.mrgregles.bsp_core.discord.RedisLinkStore.unlinkMessage(who, now)).getAsJsonObject();
            h.assertTrue(bye.keySet().equals(java.util.Set.of("v", "type", "player", "sentAt")) && bye.get("type").getAsString().equals("unlink"), "the unlink message: " + bye);
            com.mrgregles.bsp_core.discord.DiscordLinks.status(who, now + 30_000, keep);
            h.assertTrue(last[0].state() == com.mrgregles.bsp_core.discord.DiscordLinks.State.NOT_LINKED, "not linked");
            // Redis away: the link cannot be checked, and a code is not handed out unsaved
            fake.down = true;
            UUID other = UUID.randomUUID();
            com.mrgregles.bsp_core.discord.DiscordLinks.status(other, now, keep);
            h.assertTrue(last[0].state() == com.mrgregles.bsp_core.discord.DiscordLinks.State.UNKNOWN, "cannot check");
            com.mrgregles.bsp_core.discord.DiscordLinks.link(other, "Bo", now, keep);
            h.assertTrue(last[0].state() == com.mrgregles.bsp_core.discord.DiscordLinks.State.FAILED, "a code that was not saved is not shown");
            com.mrgregles.bsp_core.discord.DiscordLinks.status(other, now, keep);
            h.assertTrue(last[0].state() == com.mrgregles.bsp_core.discord.DiscordLinks.State.UNKNOWN, "and is not remembered");
            com.mrgregles.bsp_core.discord.DiscordLinks.forget(other);
        } finally {
            com.mrgregles.bsp_core.discord.DiscordLinks.useStore(null);
            com.mrgregles.bsp_core.discord.DiscordLinks.forget(who);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void any_player_reaches_bsp_discord_and_nothing_else_under_bsp(GameTestHelper h) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var dispatcher = server(h).getCommands().getDispatcher();
        var bsp = dispatcher.getRoot().getChild("bsp");
        var player = survivor(h).createCommandSourceStack();
        h.assertTrue(bsp != null && bsp.canUse(player), "a player may type /bsp");
        int staffBranches = 0;
        for (var branch : bsp.getChildren()) {
            boolean discord = branch.getName().equals("discord");
            h.assertTrue(branch.canUse(player) == discord, "a player " + (discord ? "may" : "may not") + " use /bsp " + branch.getName());
            h.assertTrue(branch.canUse(server(h).createCommandSourceStack()), "the console may use /bsp " + branch.getName());
            staffBranches += discord ? 0 : 1;
        }
        h.assertTrue(staffBranches >= 10, "the staff branches are all still there: " + staffBranches);
        var discord = bsp.getChild("discord");
        h.assertTrue(discord.getChild("link") != null && discord.getChild("unlink") != null && discord.getChild("status") != null, "link, unlink and status");
        h.assertTrue(dispatcher.execute("bsp discord status", player) == 1, "a player runs it (here it answers that the server is not linked to Discord)");
        boolean refused = false;
        try {
            dispatcher.execute("bsp totem owner", player);
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
            refused = true;
        }
        h.assertTrue(refused, "and still cannot run a staff command");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void every_upgrade_orb_has_its_own_colour(GameTestHelper h) {
        var buffs = TotemUpgrades.Buff.values();
        h.assertTrue(com.mrgregles.bsp_core.client.UpgradeOrbColors.hues() == buffs.length,
                "one hue per upgrade: " + com.mrgregles.bsp_core.client.UpgradeOrbColors.hues() + " hues for " + buffs.length + " upgrades (a new upgrade needs its hue added)");
        java.util.Map<Float, TotemUpgrades.Buff> seen = new java.util.HashMap<>();
        for (var b : buffs) {
            var other = seen.put(com.mrgregles.bsp_core.client.UpgradeOrbColors.hue(b), b);
            h.assertTrue(other == null, b + " and " + other + " share a colour");
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void a_recall_for_an_owner_elsewhere_waits_without_a_chat_line(GameTestHelper h) {
        UUID owner = UUID.randomUUID(); // not on this server
        com.mrgregles.bsp_core.totem.RecallService.offer(h.getLevel(), h.absolutePos(new BlockPos(2, 1, 2)), owner, 1);
        h.assertTrue(com.mrgregles.bsp_core.totem.RecallService.hasRemoteOffer(owner), "the offer waits here in case they arrive");
        var lang = net.minecraft.locale.Language.getInstance();
        h.assertTrue(lang.has("message.bsp_core.recall.remote_going"), "the server reads BSP-Core's wording");
        h.assertFalse(lang.has("message.bsp_core.recall.remote"), "the clickable /bsp recall line is gone: an owner elsewhere sees only the steal warning");
        h.succeed();
    }

    private static String whyKey(@javax.annotation.Nullable net.minecraft.network.chat.Component why) {
        return why != null && why.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t ? t.getKey() : String.valueOf(why);
    }

    @GameTest(template = EMPTY)
    public void a_single_player_world_never_joins_the_network_database(GameTestHelper h) {
        h.assertFalse(com.mrgregles.bsp_core.storage.NetworkStorage.singlePlayer(), "the GameTest server counts as a dedicated server");
        h.assertTrue(com.mrgregles.bsp_core.storage.NetworkStorage.networkWanted("mysql", false), "a dedicated server with storage.mode mysql joins the database");
        h.assertTrue(com.mrgregles.bsp_core.storage.NetworkStorage.networkWanted("MySQL", false), "the mode is read in any case");
        h.assertFalse(com.mrgregles.bsp_core.storage.NetworkStorage.networkWanted("mysql", true), "a single-player or LAN world never does, whatever its config says");
        h.assertFalse(com.mrgregles.bsp_core.storage.NetworkStorage.networkWanted("local", false) || com.mrgregles.bsp_core.storage.NetworkStorage.networkWanted("local", true), "local stays local");
        h.assertFalse(com.mrgregles.bsp_core.storage.NetworkStorage.status().contains("single-player"), "a dedicated server's status line is its usual one");
        // the no-totem list still applies on a dedicated server
        asNoTotemServer(() -> h.assertTrue(com.mrgregles.bsp_core.BSPConfig.isNoTotemServer(), "a listed dedicated server allows no totem placement"));
        h.succeed();
    }

    /** A BSP-InventorySync placeholder as it makes one: a named barrier holding the original item. */
    private static ItemStack placeholder(int count) {
        ItemStack ph = new ItemStack(net.minecraft.world.item.Items.BARRIER, count);
        net.minecraft.nbt.CompoundTag original = new net.minecraft.nbt.CompoundTag();
        original.putString("id", "nosuchmod:widget");
        original.putByte("Count", (byte) count);
        ph.getOrCreateTag().put(com.mrgregles.bsp_core.compat.InventorySyncPlaceholders.TAG, original);
        return ph;
    }

    @GameTest(template = EMPTY)
    public void shops_kits_and_prizes_refuse_inventory_sync_placeholders(GameTestHelper h) {
        var server = server(h);
        h.assertTrue(com.mrgregles.bsp_core.compat.InventorySyncPlaceholders.is(placeholder(1)), "a barrier holding an original is a placeholder");
        ItemStack paper = new ItemStack(net.minecraft.world.item.Items.PAPER);
        paper.getOrCreateTag().put(com.mrgregles.bsp_core.compat.InventorySyncPlaceholders.TAG, new net.minecraft.nbt.CompoundTag());
        h.assertTrue(com.mrgregles.bsp_core.compat.InventorySyncPlaceholders.is(paper), "so is the older paper kind");
        ItemStack plain = new ItemStack(net.minecraft.world.item.Items.BARRIER);
        ItemStack wrongType = new ItemStack(net.minecraft.world.item.Items.BARRIER);
        wrongType.getOrCreateTag().putString(com.mrgregles.bsp_core.compat.InventorySyncPlaceholders.TAG, "x");
        h.assertFalse(com.mrgregles.bsp_core.compat.InventorySyncPlaceholders.is(plain) || com.mrgregles.bsp_core.compat.InventorySyncPlaceholders.is(wrongType) || com.mrgregles.bsp_core.compat.InventorySyncPlaceholders.is(ItemStack.EMPTY), "a plain barrier, another tag type and nothing are not");

        // a shop whose card was made from a placeholder neither sells copies nor takes them
        var player = survivor(h);
        UUID id = player.getUUID();
        com.mrgregles.bsp_core.bank.Bank.ensure(server, id, "Ivy", g -> {});
        com.mrgregles.bsp_core.bank.Bank.give(server, id, 10_000, com.mrgregles.bsp_core.bank.BankTransaction.Type.ADMIN, "test", "", r -> {});
        var shop = ShopTestKit.on(server, "ph_" + Long.toHexString(System.nanoTime()), "Placeholders", com.mrgregles.bsp_core.shop.Shop.Kind.SHOP);
        var card = new com.mrgregles.bsp_core.shop.ShopItem();
        card.stack = placeholder(1);
        card.buy = 10;
        card.sell = 5;
        int index = shop.add(card);
        com.mrgregles.bsp_core.shop.Shops.save(server, shop);
        com.mrgregles.bsp_core.shop.Shops.Outcome[] o = new com.mrgregles.bsp_core.shop.Shops.Outcome[1];
        long start = com.mrgregles.bsp_core.bank.Bank.pieces(server, id);
        com.mrgregles.bsp_core.shop.Shops.buy(server, player, shop, index, 1, false, x -> o[0] = x);
        h.assertTrue(!o[0].ok() && o[0].key().equals("placeholder") && player.getInventory().countItem(net.minecraft.world.item.Items.BARRIER) == 0, "buying refused, nothing given: " + o[0]);
        player.getInventory().add(placeholder(3));
        com.mrgregles.bsp_core.shop.Shops.sell(server, player, shop, index, 3, false, x -> o[0] = x);
        h.assertTrue(!o[0].ok() && o[0].key().equals("placeholder"), "selling refused: " + o[0]);
        com.mrgregles.bsp_core.shop.Shops.sellAll(server, player, shop, false, x -> o[0] = x);
        h.assertTrue(!o[0].ok() && player.getInventory().countItem(net.minecraft.world.item.Items.BARRIER) == 3 && com.mrgregles.bsp_core.bank.Bank.pieces(server, id) == start, "sell-all leaves the placeholders and pays nothing: " + o[0]);

        // a kit with a placeholder in it is not saved
        var k = kit(h, "phkit", new ItemStack(net.minecraft.world.item.Items.APPLE));
        var draft = k.copy(); // the editor sends a changed copy
        draft.items.add(placeholder(1));
        String note = com.mrgregles.bsp_core.kit.KitAdmin.apply(player, com.mrgregles.bsp_core.network.KitEditPacket.save(draft.save(), false));
        h.assertTrue(note.equals("refused"), "the kit editor refuses it: " + note);
        h.assertTrue(com.mrgregles.bsp_core.kit.Kits.kit(server, k.id).items.size() == 1, "the saved kit keeps only the apple");
        com.mrgregles.bsp_core.kit.Kits.delete(server, k.id);

        // a season prize slot does not take one
        var menu = new com.mrgregles.bsp_core.admin.SeasonRewardsMenu(0, player.getInventory(), new net.minecraftforge.items.ItemStackHandler(com.mrgregles.bsp_core.admin.SeasonData.REWARD_SLOTS), true, new String[]{"", "", ""});
        h.assertFalse(menu.slots.get(0).mayPlace(placeholder(1)), "a prize slot refuses a placeholder");
        h.assertTrue(menu.slots.get(0).mayPlace(new ItemStack(net.minecraft.world.item.Items.DIAMOND)), "and takes a diamond");
        h.succeed();
    }

    // ------------------------------------------------------------------ molten metals (Totem Forge, task 1)

    /** The molten metals are fluids with blocks, buckets and their forge:molten_ tags, and no BSP item or block is on a material tag but the ingots, their blocks and the Tetrium Plate. */
    @GameTest(template = EMPTY)
    public void molten_metals_are_fluids_and_bsp_ores_stay_off_material_tags(GameTestHelper h) {
        for (var e : com.mrgregles.bsp_core.material.MoltenMetals.ALL.entrySet()) {
            String id = e.getKey().id();
            var m = e.getValue();
            var tag = net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.FLUID, new net.minecraft.resources.ResourceLocation("forge", id));
            h.assertTrue(m.source().get().is(tag) && m.flowing().get().is(tag), id + ": source and flowing carry forge:" + id);
            h.assertTrue(m.bucket().get().getFluid() == m.source().get(), id + ": the bucket holds it");
            BlockPos at = new BlockPos(2 + e.getKey().ordinal() * 3, 1, 2);
            h.setBlock(at, m.block().get().defaultBlockState());
            h.assertTrue(h.getBlockState(at).getFluidState().getType() == m.source().get(), id + ": the placed block is a source");
        }
        // JAOPCA, Almost Unified, Mekanism and Thermal build ore doubling from these; the BSP machines must stay the only way.
        // Allowed (request WP-R3): what is metal already, so no recipe can make more of it
        java.util.Set<String> shared = java.util.Set.of("tetrium_ingot ingots/tetrium", "magnatite_ingot ingots/magnatite", "charged_magnatite_ingot ingots/charged_magnatite",
                "illyrium_ingot ingots/illyrium", "tetrium_plate plates/tetrium", "tetrium_block storage_blocks/tetrium", "magnatite_block storage_blocks/magnatite", "illyrium_block storage_blocks/illyrium");
        List<String> material = List.of("ingots/", "nuggets/", "ores/", "dusts/", "raw_materials/", "storage_blocks/", "gems/", "plates/");
        java.util.function.BiConsumer<net.minecraft.resources.ResourceLocation, java.util.stream.Stream<? extends net.minecraft.tags.TagKey<?>>> check = (key, tags) -> tags.forEach(t -> {
            if (t.location().getNamespace().equals("forge") && material.stream().anyMatch(p -> t.location().getPath().startsWith(p)) && !shared.contains(key.getPath() + " " + t.location().getPath())) {
                h.fail(key + " is on " + t.location() + ": it stays off the material tags");
            }
        });
        for (var e : net.minecraftforge.registries.ForgeRegistries.ITEMS.getEntries()) {
            if (e.getKey().location().getNamespace().equals(BSPCore.MODID)) {
                check.accept(e.getKey().location(), e.getValue().builtInRegistryHolder().tags());
            }
        }
        for (var e : net.minecraftforge.registries.ForgeRegistries.BLOCKS.getEntries()) {
            if (e.getKey().location().getNamespace().equals(BSPCore.MODID)) {
                check.accept(e.getKey().location(), e.getValue().builtInRegistryHolder().tags());
            }
        }
        h.succeed();
    }

    /** With Tinkers or Thermal Expansion loaded every molten-metal recipe loads (a wrong format would drop it); without them none does.
     *  Run with -PpackMods to load the pack's jars (build.gradle). */
    /** A dispenser pours a molten bucket as it does lava's; molten metal meets water as lava does: a source turns to Obsidian, a flowing block to Cobblestone (audit D7). */
    @GameTest(template = EMPTY, timeoutTicks = 200)
    public void molten_metals_pour_from_dispensers_and_cool_in_water(GameTestHelper h) {
        var tetrium = com.mrgregles.bsp_core.material.MoltenMetals.of(com.mrgregles.bsp_core.material.MoltenMetals.Metal.TETRIUM);
        BlockPos disp = new BlockPos(2, 2, 2), front = disp.east();
        h.setBlock(disp, Blocks.DISPENSER.defaultBlockState().setValue(net.minecraft.world.level.block.DispenserBlock.FACING, net.minecraft.core.Direction.EAST));
        var box = (net.minecraft.world.level.block.entity.DispenserBlockEntity) h.getBlockEntity(disp);
        box.setItem(0, new ItemStack(tetrium.bucket().get()));
        h.setBlock(disp.west(), Blocks.REDSTONE_BLOCK);
        h.setBlock(new BlockPos(2, 1, 8), Blocks.WATER);
        h.setBlock(new BlockPos(3, 1, 8), tetrium.block().get().defaultBlockState());
        h.assertBlockPresent(Blocks.OBSIDIAN, new BlockPos(3, 1, 8));
        h.setBlock(new BlockPos(8, 1, 8), Blocks.WATER);
        h.setBlock(new BlockPos(9, 1, 8), tetrium.block().get().defaultBlockState().setValue(net.minecraft.world.level.block.LiquidBlock.LEVEL, 3));
        h.assertBlockPresent(Blocks.COBBLESTONE, new BlockPos(9, 1, 8));
        h.succeedWhen(() -> {
            h.assertTrue(h.getBlockState(front).getFluidState().getType() == tetrium.source().get(), "the dispenser poured a Molten Tetrium source: " + h.getBlockState(front));
            h.assertTrue(box.getItem(0).is(net.minecraft.world.item.Items.BUCKET), "and kept the empty bucket: " + box.getItem(0));
        });
    }

    @GameTest(template = EMPTY)
    public void molten_recipes_load_only_with_their_mods(GameTestHelper h) {
        int tinkers = 0, thermal = 0;
        for (var r : h.getLevel().getServer().getRecipeManager().getRecipes()) {
            var id = r.getId();
            if (id.getNamespace().equals(BSPCore.MODID) && id.getPath().startsWith("molten/")) {
                if (id.getPath().startsWith("molten/tinkers_")) {
                    tinkers++;
                } else {
                    thermal++;
                }
            }
        }
        boolean tc = net.minecraftforge.fml.ModList.get().isLoaded("tconstruct"), te = net.minecraftforge.fml.ModList.get().isLoaded("thermal_expansion");
        // tools/gen_molten_recipes.py: Tinkers 17 meltings (5 of them storage blocks) and 15 castings (3 into a block);
        // Thermal 17 crucible meltings and 3 chillings
        h.assertTrue(tinkers == (tc ? 32 : 0), "Tinkers recipes: " + tinkers + (tc ? " of 32" : ", expected none without Tinkers"));
        h.assertTrue(thermal == (te ? 20 : 0), "Thermal recipes: " + thermal + (te ? " of 20" : ", expected none without Thermal Expansion"));
        h.succeed();
    }

    /**
     * Tinkers' and Thermal melt Raw Tetrium and both Tetrium ores to the Tetrium Crucible's own nuggets with no Yield Upgrade (the
     * config's default, 4, at 10 mB a nugget): read from the recipe files themselves, so it holds without either mod loaded.
     */
    @GameTest(template = EMPTY)
    public void molten_tetrium_ore_melts_to_the_crucibles_nuggets(GameTestHelper h) {
        int want = com.mrgregles.bsp_core.BSPConfig.TCRUC_NUGGETS.getDefault() * 10;
        var resources = h.getLevel().getServer().getResourceManager();
        for (String item : new String[] {"raw_tetrium", "tetrium_ore", "deepslate_tetrium_ore"}) {
            for (String kind : new String[] {"tinkers_melting", "thermal_crucible"}) {
                var file = new net.minecraft.resources.ResourceLocation(BSPCore.MODID, "recipes/molten/" + kind + "_" + item + ".json");
                var res = resources.getResource(file);
                h.assertTrue(res.isPresent(), "missing " + file);
                try (var reader = res.get().openAsReader()) {
                    var json = com.google.gson.JsonParser.parseReader(reader).getAsJsonObject();
                    var result = json.get("result");
                    int mb = (result.isJsonArray() ? result.getAsJsonArray().get(0) : result).getAsJsonObject().get("amount").getAsInt();
                    h.assertTrue(mb == want, file + " melts to " + mb + " mB, the crucible's " + com.mrgregles.bsp_core.BSPConfig.TCRUC_NUGGETS.getDefault() + " nuggets are " + want);
                } catch (java.io.IOException e) {
                    h.fail(file + ": " + e);
                }
            }
        }
        h.succeed();
    }

    // ------------------------------------------------------------------ Totem Forge structure (task 3)

    /** A Totem Forge controller at {@code at} facing north, with every part its own structure lists (the hollow stays air). */
    private static com.mrgregles.bsp_core.machine.TotemForgeBlockEntity buildTotemForge(GameTestHelper h, BlockPos at) {
        h.setBlock(at, ModBlocks.TOTEM_FORGE.get().defaultBlockState().setValue(com.mrgregles.bsp_core.machine.MachineBlock.FACING, net.minecraft.core.Direction.NORTH));
        var forge = entity(h, at, com.mrgregles.bsp_core.machine.TotemForgeBlockEntity.class);
        for (var part : forge.parts()) {
            if (part.block() != net.minecraft.world.level.block.Blocks.AIR) {
                h.getLevel().setBlockAndUpdate(part.pos(), part.block().defaultBlockState());
            }
        }
        return forge;
    }

    /** Eight parts in two layers of four round an empty middle layer; the hearths take lava, the intake takes items; formed, the parts hide. */
    @GameTest(template = EMPTY, timeoutTicks = 200)
    public void totem_forge_forms_round_its_hollow(GameTestHelper h) {
        var forge = buildTotemForge(h, new BlockPos(4, 1, 4));
        var parts = forge.parts();
        h.assertTrue(parts.size() == 11, "3 layers of 2 by 2 less the controller: 11 positions, got " + parts.size());
        h.assertTrue(parts.stream().filter(p -> p.block() == net.minecraft.world.level.block.Blocks.AIR).allMatch(p -> p.pos().getY() == forge.getBlockPos().getY() + 1)
                && parts.stream().filter(p -> p.block() == net.minecraft.world.level.block.Blocks.AIR).count() == 4, "the four hollow positions are the middle layer");
        h.succeedWhen(() -> {
            h.assertTrue(forge.isFormed(), "formed");
            for (var part : parts) {
                var be = h.getLevel().getBlockEntity(part.pos());
                if (part.block() == ModBlocks.FORGE_HEARTH.get()) {
                    h.assertTrue(be != null && be.getCapability(net.minecraftforge.common.capabilities.ForgeCapabilities.FLUID_HANDLER, net.minecraft.core.Direction.EAST).isPresent(), "a hearth takes lava");
                } else if (part.block() == ModBlocks.METAL_INTAKE.get()) {
                    h.assertTrue(be != null && be.getCapability(net.minecraftforge.common.capabilities.ForgeCapabilities.ITEM_HANDLER, net.minecraft.core.Direction.WEST).isPresent(), "the intake takes items");
                }
                if (part.block() != net.minecraft.world.level.block.Blocks.AIR) {
                    h.assertTrue(h.getLevel().getBlockState(part.pos()).getValue(com.mrgregles.bsp_core.machine.StructurePartBlock.FORMED), part.block() + " hides for the formed forge's renderer");
                }
            }
        });
    }

    /** A block in the hollow breaks the structure, and the forge forms again once it is gone. */
    @GameTest(template = EMPTY, timeoutTicks = 300)
    public void totem_forge_needs_its_hollow_empty(GameTestHelper h) {
        var forge = buildTotemForge(h, new BlockPos(4, 1, 4));
        BlockPos hollow = forge.parts().stream().filter(p -> p.block() == net.minecraft.world.level.block.Blocks.AIR).findFirst().orElseThrow().pos();
        h.getLevel().setBlockAndUpdate(hollow, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
        afterTicking(h, 45, () -> {
            h.assertFalse(forge.isFormed(), "not formed with stone in the hollow");
            h.assertTrue(forge.missingParts().stream().anyMatch(p -> p.pos().equals(hollow)), "the stone is named as the problem");
            h.getLevel().setBlockAndUpdate(hollow, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
        });
        afterTicking(h, 90, () -> {
            h.assertTrue(forge.isFormed(), "formed again once the hollow is clear");
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ Totem Mould items (task 5)

    /** Each mould piece lasts three pours and takes no enchantment or anvil repair; the pieces, the core and the shell all have recipes. */
    @GameTest(template = EMPTY)
    public void mould_pieces_last_three_pours_and_have_recipes(GameTestHelper h) {
        var recipes = h.getLevel().getServer().getRecipeManager();
        for (var e : com.mrgregles.bsp_core.registry.ModItems.MOULDS.entrySet()) {
            ItemStack stack = new ItemStack(e.getValue().get());
            h.assertTrue(stack.getMaxDamage() == com.mrgregles.bsp_core.material.TotemMouldItem.POURS && com.mrgregles.bsp_core.material.TotemMouldItem.poursLeft(stack) == 3, e.getKey() + ": three pours");
            stack.setDamageValue(2);
            h.assertTrue(com.mrgregles.bsp_core.material.TotemMouldItem.poursLeft(stack) == 1, e.getKey() + ": one pour left after two");
            h.assertFalse(stack.isEnchantable() || stack.getItem().isValidRepairItem(stack, stack), e.getKey() + ": no Unbreaking, Mending or anvil repair");
            h.assertTrue(recipes.byKey(new net.minecraft.resources.ResourceLocation(BSPCore.MODID, e.getKey().id())).isPresent(), e.getKey() + ": has a recipe");
        }
        for (String id : List.of("mould_shell", "totem_core")) {
            h.assertTrue(recipes.byKey(new net.minecraft.resources.ResourceLocation(BSPCore.MODID, id)).isPresent(), id + " has a recipe");
        }
        h.succeed();
    }

    // ------------------------------------------------------------------ Totem Forge melting and mould (task 6a)

    private static com.mrgregles.bsp_core.machine.TotemForgeBlockEntity.Metal billLine(String key) {
        return com.mrgregles.bsp_core.machine.TotemForgeBlockEntity.bill().stream().filter(m -> m.key().equals(key)).findFirst().orElseThrow();
    }

    /** Ingots through the intake melt one at a time into their own tank, 90 mB each, burning lava from the hearths; an ingot off the bill is refused. */
    @GameTest(template = EMPTY, timeoutTicks = 600)
    public void totem_forge_melts_ingots_into_its_tanks(GameTestHelper h) {
        var forge = buildTotemForge(h, new BlockPos(4, 1, 4));
        var tetrium = billLine("bsp_core:tetrium_ingot");
        var configured = com.mrgregles.bsp_core.BSPConfig.TFORGE_BILL.get();
        long withItems = configured.stream().filter(l -> !l.startsWith("#") || !net.minecraft.core.registries.BuiltInRegistries.ITEM.getTag(net.minecraft.tags.TagKey.create(
                net.minecraft.core.registries.Registries.ITEM, new net.minecraft.resources.ResourceLocation(l.substring(1, l.lastIndexOf('='))))).map(t -> t.size() == 0).orElse(true)).count();
        h.assertTrue(configured.size() == 8 && tetrium.ingots() == 128, "the Standard bill: eight metals, 128 Tetrium Ingots");
        h.assertTrue(com.mrgregles.bsp_core.machine.TotemForgeBlockEntity.bill().size() == withItems, "the forge's bill leaves out only tag lines no item carries: "
                + com.mrgregles.bsp_core.machine.TotemForgeBlockEntity.bill().size() + " of " + configured.size());
        int perIngot = com.mrgregles.bsp_core.BSPConfig.TFORGE_TICKS_PER_INGOT.get(), lavaEach = com.mrgregles.bsp_core.BSPConfig.TFORGE_LAVA_PER_INGOT.get();
        afterTicking(h, 25, () -> {
            h.assertTrue(forge.isFormed(), "formed");
            BlockPos hearth = forge.parts().stream().filter(p -> p.block() == ModBlocks.FORGE_HEARTH.get()).findFirst().orElseThrow().pos();
            BlockPos intake = forge.parts().stream().filter(p -> p.block() == ModBlocks.METAL_INTAKE.get()).findFirst().orElseThrow().pos();
            var lava = h.getLevel().getBlockEntity(hearth).getCapability(net.minecraftforge.common.capabilities.ForgeCapabilities.FLUID_HANDLER, net.minecraft.core.Direction.EAST).orElseThrow(IllegalStateException::new);
            h.assertTrue(lava.fill(new net.minecraftforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.LAVA, 1000), net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE) == 1000, "a hearth takes a bucket of lava");
            var items = h.getLevel().getBlockEntity(intake).getCapability(net.minecraftforge.common.capabilities.ForgeCapabilities.ITEM_HANDLER, net.minecraft.core.Direction.WEST).orElseThrow(IllegalStateException::new);
            h.assertTrue(items.insertItem(0, new ItemStack(net.minecraft.world.item.Items.IRON_INGOT), true).getCount() == 1, "an Iron Ingot is not on the bill");
            h.assertTrue(items.insertItem(0, new ItemStack(com.mrgregles.bsp_core.registry.ModItems.TETRIUM_INGOT.get(), 3), false).isEmpty(), "the intake takes three Tetrium Ingots");
        });
        afterTicking(h, 25 + perIngot * 3 + 40, () -> {
            h.assertTrue(forge.stored(tetrium) == 270, "three ingots melted to 270 mB, got " + forge.stored(tetrium));
            h.assertTrue(forge.fluidAmount() == 1000 - 3 * lavaEach, "lava burned " + 3 * lavaEach + " mB, left " + forge.fluidAmount());
            h.assertTrue(forge.metalFraction() > 0 && forge.metalFraction() < 0.05f, "the windows show a little metal: " + forge.metalFraction());
            h.succeed();
        });
    }

    /** Molten Tetrium, Magnatite and Illyrium pipe into the intake, each only up to its line of the bill; lava and the intake's drain do nothing. */
    @GameTest(template = EMPTY, timeoutTicks = 300)
    public void totem_forge_takes_molten_metal_through_the_intake(GameTestHelper h) {
        var forge = buildTotemForge(h, new BlockPos(4, 1, 4));
        afterTicking(h, 25, () -> {
            BlockPos intake = forge.parts().stream().filter(p -> p.block() == ModBlocks.METAL_INTAKE.get()).findFirst().orElseThrow().pos();
            var tanks = h.getLevel().getBlockEntity(intake).getCapability(net.minecraftforge.common.capabilities.ForgeCapabilities.FLUID_HANDLER, net.minecraft.core.Direction.WEST).orElseThrow(IllegalStateException::new);
            var exec = net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;
            var molten = com.mrgregles.bsp_core.material.MoltenMetals.ALL;
            h.assertTrue(tanks.fill(new net.minecraftforge.fluids.FluidStack(molten.get(com.mrgregles.bsp_core.material.MoltenMetals.Metal.TETRIUM).source().get(), 500), exec) == 500, "500 mB of Molten Tetrium goes in");
            int magCap = billLine("bsp_core:magnatite_ingot").capacity();
            h.assertTrue(tanks.fill(new net.minecraftforge.fluids.FluidStack(molten.get(com.mrgregles.bsp_core.material.MoltenMetals.Metal.MAGNATITE).source().get(), magCap + 1000), exec) == magCap,
                    "Molten Magnatite stops at its bill, " + magCap + " mB");
            h.assertTrue(tanks.fill(new net.minecraftforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.LAVA, 1000), exec) == 0, "the intake takes no lava");
            h.assertTrue(tanks.drain(1000, exec).isEmpty(), "nothing drains back out");
            h.assertTrue(forge.stored(billLine("bsp_core:tetrium_ingot")) == 500 && forge.stored(billLine("bsp_core:magnatite_ingot")) == magCap, "both tanks hold what went in");
            h.succeed();
        });
    }

    /** The mould goes in in order, base first and the Totem Core last; a wrong piece is refused; sneaking takes the last piece back out. */
    @GameTest(template = EMPTY, timeoutTicks = 300)
    public void totem_forge_mould_goes_in_in_order(GameTestHelper h) {
        var forge = buildTotemForge(h, new BlockPos(4, 1, 4));
        afterTicking(h, 25, () -> {
            var M = com.mrgregles.bsp_core.registry.ModItems.MOULDS;
            ItemStack torso = new ItemStack(M.get(com.mrgregles.bsp_core.material.TotemMouldItem.Piece.TORSO).get());
            h.assertTrue(forge.placeMould(torso) == com.mrgregles.bsp_core.machine.TotemForgeBlockEntity.Placed.WRONG_PIECE && torso.getCount() == 1, "the torso cannot go in before the base");
            var order = List.of(com.mrgregles.bsp_core.material.TotemMouldItem.Piece.BASE, com.mrgregles.bsp_core.material.TotemMouldItem.Piece.FOOT, com.mrgregles.bsp_core.material.TotemMouldItem.Piece.FOOT,
                    com.mrgregles.bsp_core.material.TotemMouldItem.Piece.TORSO, com.mrgregles.bsp_core.material.TotemMouldItem.Piece.ARM, com.mrgregles.bsp_core.material.TotemMouldItem.Piece.ARM,
                    com.mrgregles.bsp_core.material.TotemMouldItem.Piece.HEAD);
            for (var piece : order) {
                ItemStack s = new ItemStack(M.get(piece).get());
                h.assertTrue(forge.placeMould(s) == com.mrgregles.bsp_core.machine.TotemForgeBlockEntity.Placed.PLACED && s.isEmpty(), piece + " goes in");
            }
            ItemStack core = new ItemStack(com.mrgregles.bsp_core.registry.ModItems.TOTEM_CORE.get(), 2);
            h.assertTrue(forge.placeMould(core) == com.mrgregles.bsp_core.machine.TotemForgeBlockEntity.Placed.PLACED && core.getCount() == 1, "one Totem Core goes in last");
            h.assertTrue(forge.mouldMask() == 0xFF && forge.nextMouldPiece().isEmpty(), "all eight places filled");
            h.assertTrue(forge.placeMould(core) == com.mrgregles.bsp_core.machine.TotemForgeBlockEntity.Placed.COMPLETE, "a second core is refused: the mould is complete");
            h.assertTrue(forge.takeMould().is(com.mrgregles.bsp_core.registry.ModItems.TOTEM_CORE.get()) && forge.mouldMask() == 0x7F, "the core comes out first");
            h.assertTrue(forge.mouldContents().size() == 7, "seven pieces left to drop if the forge is broken");
            h.succeed();
        });
    }

    /**
     * The intake takes only the ingots a tank still needs, so a surplus never blocks the slot for the other metals; a tank
     * a little short still melts its last ingot, the excess lost; a mould piece with no pours left is refused.
     */
    @GameTest(template = EMPTY, timeoutTicks = 600)
    public void totem_forge_intake_takes_only_what_it_needs(GameTestHelper h) {
        var forge = buildTotemForge(h, new BlockPos(4, 1, 4));
        var tetrium = billLine("bsp_core:tetrium_ingot");
        int perIngot = com.mrgregles.bsp_core.BSPConfig.TFORGE_TICKS_PER_INGOT.get();
        afterTicking(h, 25, () -> {
            BlockPos hearth = forge.parts().stream().filter(p -> p.block() == ModBlocks.FORGE_HEARTH.get()).findFirst().orElseThrow().pos();
            BlockPos intake = forge.parts().stream().filter(p -> p.block() == ModBlocks.METAL_INTAKE.get()).findFirst().orElseThrow().pos();
            var exec = net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;
            h.getLevel().getBlockEntity(hearth).getCapability(net.minecraftforge.common.capabilities.ForgeCapabilities.FLUID_HANDLER, net.minecraft.core.Direction.EAST)
                    .orElseThrow(IllegalStateException::new).fill(new net.minecraftforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.LAVA, 1000), exec);
            var molten = h.getLevel().getBlockEntity(intake).getCapability(net.minecraftforge.common.capabilities.ForgeCapabilities.FLUID_HANDLER, net.minecraft.core.Direction.WEST)
                    .orElseThrow(IllegalStateException::new);
            molten.fill(new net.minecraftforge.fluids.FluidStack(com.mrgregles.bsp_core.material.MoltenMetals.ALL.get(com.mrgregles.bsp_core.material.MoltenMetals.Metal.TETRIUM).source().get(),
                    tetrium.capacity() - 200), exec);
            h.assertTrue(forge.ingotsNeeded(tetrium) == 3, "200 mB short: three ingots still needed, the last only partly, got " + forge.ingotsNeeded(tetrium));
            var items = h.getLevel().getBlockEntity(intake).getCapability(net.minecraftforge.common.capabilities.ForgeCapabilities.ITEM_HANDLER, net.minecraft.core.Direction.WEST)
                    .orElseThrow(IllegalStateException::new);
            ItemStack left = items.insertItem(0, new ItemStack(com.mrgregles.bsp_core.registry.ModItems.TETRIUM_INGOT.get(), 64), false);
            h.assertTrue(left.getCount() == 61, "the intake takes only the three Tetrium Ingots needed, " + left.getCount() + " left over");
            var base = new ItemStack(com.mrgregles.bsp_core.registry.ModItems.MOULDS.get(com.mrgregles.bsp_core.material.TotemMouldItem.Piece.BASE).get());
            base.setDamageValue(base.getMaxDamage());
            h.assertTrue(forge.placeMould(base) == com.mrgregles.bsp_core.machine.TotemForgeBlockEntity.Placed.CRACKED && base.getCount() == 1, "a piece with no pours left is refused");
            afterTicking(h, perIngot * 3 + 40, () -> {
                h.assertTrue(forge.stored(tetrium) == tetrium.capacity(), "the last ingot melted though only 20 mB of it fitted: " + forge.stored(tetrium) + " of " + tetrium.capacity());
                h.assertTrue(items.getStackInSlot(0).isEmpty(), "the slot is empty again");
                h.assertTrue(items.insertItem(0, new ItemStack(com.mrgregles.bsp_core.registry.ModItems.TETRIUM_INGOT.get(), 5), true).getCount() == 5, "a full tank takes no more ingots");
                var magnatite = billLine("bsp_core:magnatite_ingot");
                h.assertTrue(items.insertItem(0, new ItemStack(com.mrgregles.bsp_core.registry.ModItems.MAGNATITE_INGOT.get(), 64), true).getCount() == 64 - magnatite.ingots(),
                        "and the slot is free for the next metal, up to its " + magnatite.ingots() + " ingots");
                h.succeed();
            });
        });
    }

    /** The bill's lines: a count out of range, an item that does not exist and a tag no item carries are left out; good item and tag lines stay. */
    @GameTest(template = EMPTY)
    public void totem_forge_bill_leaves_out_lines_it_cannot_use(GameTestHelper h) {
        var value = com.mrgregles.bsp_core.BSPConfig.TFORGE_BILL;
        var was = value.get();
        List<com.mrgregles.bsp_core.machine.TotemForgeBlockEntity.Metal> bill;
        try {
            value.set(List.of("bsp_core:tetrium_ingot=12", "#forge:ingots/iron=2", "#forge:ingots/bsp_no_such_metal=4", "bsp_core:no_such_item=3",
                    "bsp_core:illyrium_ingot=0", "bsp_core:magnatite_ingot=999999", "minecraft:netherite_ingot=99999999999"));
            bill = com.mrgregles.bsp_core.machine.TotemForgeBlockEntity.bill();
        } finally {
            value.set(was);
        }
        h.assertTrue(bill.size() == 2 && bill.get(0).key().equals("bsp_core:tetrium_ingot") && bill.get(0).ingots() == 12 && bill.get(1).key().equals("#forge:ingots/iron"),
                "two lines kept: " + bill);
        h.assertTrue(com.mrgregles.bsp_core.machine.TotemForgeBlockEntity.bill().size() > 2, "the real bill is back");
        h.succeed();
    }

    // ------------------------------------------------------------------ Totem Forge pour rules (task 6b)

    /** Every mould piece in order, then a Totem Core. */
    private static void fullMould(com.mrgregles.bsp_core.machine.TotemForgeBlockEntity forge) {
        var P = com.mrgregles.bsp_core.material.TotemMouldItem.Piece.values();
        for (var piece : List.of(P[0], P[1], P[1], P[2], P[3], P[3], P[4])) {
            forge.placeMould(new ItemStack(com.mrgregles.bsp_core.registry.ModItems.MOULDS.get(piece).get()));
        }
        forge.placeMould(new ItemStack(com.mrgregles.bsp_core.registry.ModItems.TOTEM_CORE.get()));
    }

    /** No totem: the pour is free and sets in 5 days; it needs the mould and the metal; it runs to the end and empties the tanks; one pour per player; a broken forge frees the claim and drops only the pieces that survive. */
    @GameTest(template = EMPTY, timeoutTicks = 1000)
    public void totem_forge_pour_is_free_without_a_totem(GameTestHelper h) {
        var forge = buildTotemForge(h, new BlockPos(4, 1, 4));
        var other = buildTotemForge(h, new BlockPos(14, 1, 4));
        var player = MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        afterTicking(h, 25, () -> {
            h.assertTrue(forge.plan(player).check() == com.mrgregles.bsp_core.machine.TotemForgeBlockEntity.PourCheck.MOULD, "no pour without the mould");
            fullMould(forge);
            h.assertTrue(forge.plan(player).check() == com.mrgregles.bsp_core.machine.TotemForgeBlockEntity.PourCheck.METAL, "no pour without the metal");
            forge.fillTanks();
            var plan = forge.startPour(player);
            h.assertTrue(plan.check() == com.mrgregles.bsp_core.machine.TotemForgeBlockEntity.PourCheck.FREE && plan.coins() == 0, "free for a player with no totem: " + plan);
            h.assertTrue(forge.setMillis() == com.mrgregles.bsp_core.BSPConfig.TFORGE_FREE_SET_HOURS.get() * 3_600_000L && !forge.paid() && player.getUUID().equals(forge.pourer()), "sets in the free time, poured by the player");
            h.assertTrue(forge.pourFraction() > 0, "the pour has started");
            h.assertTrue(com.mrgregles.bsp_core.machine.TotemForgeLedger.get(h.getLevel().getServer()).pourOf(player.getUUID()).isPresent(), "the player's one pour is claimed");
            fullMould(other);
            other.fillTanks();
            h.assertTrue(other.plan(player).check() == com.mrgregles.bsp_core.machine.TotemForgeBlockEntity.PourCheck.ALREADY_POURING, "a second forge refuses the same player");
            h.assertTrue(forge.plan(player).check() == com.mrgregles.bsp_core.machine.TotemForgeBlockEntity.PourCheck.BUSY, "the pouring forge refuses another pour");
            h.assertTrue(forge.placeMould(new ItemStack(com.mrgregles.bsp_core.registry.ModItems.TOTEM_CORE.get())) == com.mrgregles.bsp_core.machine.TotemForgeBlockEntity.Placed.POURED
                    && forge.takeMould().isEmpty(), "the mould is locked once poured");
        });
        afterTicking(h, 25 + com.mrgregles.bsp_core.BSPConfig.TFORGE_POUR_SECONDS.get() * 20 + 20, () -> {
            h.assertTrue(forge.pourFraction() >= 1 && forge.metalFraction() == 0 && !forge.metalComplete(), "the pour ran to the end and emptied the tanks");
            var drops = forge.mouldContents();
            h.assertTrue(drops.size() == 7 && drops.stream().allMatch(s -> com.mrgregles.bsp_core.material.TotemMouldItem.poursLeft(s) == 2), "seven pieces with two pours left; the core is used up: " + drops);
            forge.onBroken();
            h.assertTrue(com.mrgregles.bsp_core.machine.TotemForgeLedger.get(h.getLevel().getServer()).pourOf(player.getUUID()).isEmpty(), "breaking the forge frees the claim");
            h.succeed();
        });
    }

    /** Owning a totem: the pour costs 4 Illyrium coins for each one owned and sets in 15 days; too few coins and nothing starts. */
    @GameTest(template = EMPTY, timeoutTicks = 300)
    public void totem_forge_pour_costs_coins_with_a_totem(GameTestHelper h) {
        var forge = buildTotemForge(h, new BlockPos(4, 1, 4));
        var player = MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        afterTicking(h, 25, () -> {
            fullMould(forge);
            forge.fillTanks();
            player.getInventory().add(new ItemStack(com.mrgregles.bsp_core.registry.ModItems.SHATTER_TOTEM.get()));
            var coin = com.mrgregles.bsp_core.machine.TotemForgeBlockEntity.pourCoin().coin();
            h.assertTrue(com.mrgregles.bsp_core.machine.TotemForgeBlockEntity.ownedTotems(player) == 1, "the carried totem counts");
            player.getInventory().add(new ItemStack(coin, 3));
            var plan = forge.startPour(player);
            h.assertTrue(plan.check() == com.mrgregles.bsp_core.machine.TotemForgeBlockEntity.PourCheck.COINS && plan.coins() == 4 && forge.pourFraction() == 0
                    && player.getInventory().countItem(coin) == 3, "three coins are not enough and nothing is taken: " + plan);
            player.getInventory().add(new ItemStack(coin, 2));
            plan = forge.startPour(player);
            h.assertTrue(plan.check() == com.mrgregles.bsp_core.machine.TotemForgeBlockEntity.PourCheck.PAID && player.getInventory().countItem(coin) == 1, "four of five coins paid: " + plan);
            h.assertTrue(forge.paid() && forge.setMillis() == com.mrgregles.bsp_core.BSPConfig.TFORGE_PAID_SET_HOURS.get() * 3_600_000L, "a paid pour sets in the paid time");
            forge.onBroken();
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ Totem Forge setting, take-out and steal (task 6c)

    private static ItemStack carriedTotem(net.minecraft.server.level.ServerPlayer p) {
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            if (com.mrgregles.bsp_core.totem.TotemInventories.isTotem(p.getInventory().getItem(i))) {
                return p.getInventory().getItem(i);
            }
        }
        return ItemStack.EMPTY;
    }

    private static void assertForgedFor(GameTestHelper h, ItemStack totem, net.minecraft.server.level.ServerPlayer owner) {
        h.assertTrue(!totem.isEmpty() && com.mrgregles.bsp_core.totem.TotemIdentity.isForged(totem), "a forged totem");
        h.assertTrue(com.mrgregles.bsp_core.totem.TotemOwner.fromStack(totem).map(o -> o.uuid().equals(owner.getUUID())).orElse(false), "owned by " + owner.getGameProfile().getName());
        h.assertTrue(com.mrgregles.bsp_core.totem.TotemUpgrades.getTier(totem) == 0, "tier I, no upgrades");
        h.assertTrue(totem.getHoverName().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t && t.getKey().equals("item.bsp_core.forged_shatter_totem"), "named Forged Shatter Totem");
    }

    /** Once set, the pourer's right-click hands over a Forged Shatter Totem; the forge keeps the surviving pieces, frees the claim and can pour again. */
    @GameTest(template = EMPTY, timeoutTicks = 300)
    public void totem_forge_pourer_takes_the_set_totem(GameTestHelper h) {
        var forge = buildTotemForge(h, new BlockPos(4, 1, 4));
        var player = MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        afterTicking(h, 25, () -> {
            fullMould(forge);
            forge.fillTanks();
            forge.startPour(player);
            h.assertFalse(forge.isSet(), "not set straight after the pour starts");
            forge.use(player, net.minecraft.world.InteractionHand.MAIN_HAND);
            h.assertTrue(carriedTotem(player).isEmpty(), "nothing to take before it has set");
            forge.finishSetting();
            h.assertTrue(forge.isSet() && forge.setFraction() >= 1, "set");
            forge.use(player, net.minecraft.world.InteractionHand.MAIN_HAND);
            assertForgedFor(h, carriedTotem(player), player);
            h.assertTrue(forge.pourFraction() == 0 && forge.mouldMask() == 0x7F && forge.pourer() == null, "the forge is empty again, the seven pieces left in it");
            h.assertTrue(com.mrgregles.bsp_core.machine.TotemForgeLedger.get(h.getLevel().getServer()).pourOf(player.getUUID()).isEmpty(), "the claim is free");
            h.succeed();
        });
    }

    /** Anyone else must steal a set totem: walking away fails the steal; staying by the forge for the steal time hands the thief the totem. Breaking a set forge drops the totem for its pourer. */
    @GameTest(template = EMPTY, timeoutTicks = 300)
    public void totem_forge_set_totem_can_be_stolen(GameTestHelper h) {
        var forge = buildTotemForge(h, new BlockPos(4, 1, 4));
        var other = buildTotemForge(h, new BlockPos(14, 1, 4));
        var pourer = MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        var pourer2 = MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        var thief = MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        afterTicking(h, 25, () -> {
            for (var f : List.of(forge, other)) {
                fullMould(f);
                f.fillTanks();
            }
            forge.startPour(pourer);
            other.startPour(pourer2);
            forge.finishSetting();
            other.finishSetting();
            BlockPos at = forge.getBlockPos();
            int steal = com.mrgregles.bsp_core.BSPConfig.TFORGE_STEAL_SECONDS.get() * 20, grace = com.mrgregles.bsp_core.BSPConfig.STEAL_GRACE_SECONDS.get() * 20;
            thief.moveTo(at.getX() + 40.5, at.getY() + 1, at.getZ() + 0.5);
            forge.use(thief, net.minecraft.world.InteractionHand.MAIN_HAND);
            h.assertFalse(forge.stealing(), "a steal starts only within the steal radius");
            thief.moveTo(at.getX() + 1.5, at.getY() + 1, at.getZ() + 0.5);
            forge.use(thief, net.minecraft.world.InteractionHand.MAIN_HAND);
            h.assertTrue(forge.stealing() && carriedTotem(thief).isEmpty(), "a stranger's click by the forge starts a steal, not a take-out");
            forge.stealTick(h.getLevel(), 40);
            thief.moveTo(at.getX() + 40.5, at.getY() + 1, at.getZ() + 0.5);
            forge.stealTick(h.getLevel(), grace - 20);
            h.assertTrue(forge.stealing() && forge.getSteal().orElseThrow().ticksLeft() == steal - 40 && forge.getSteal().orElseThrow().outside(),
                    "outside the radius the timer stops while the grace runs down");
            thief.moveTo(at.getX() + 1.5, at.getY() + 1, at.getZ() + 0.5);
            forge.stealTick(h.getLevel(), 20);
            h.assertTrue(forge.getSteal().orElseThrow().graceLeft() == grace && forge.getSteal().orElseThrow().ticksLeft() == steal - 60, "back in the radius: the grace refills and the timer runs");
            thief.moveTo(at.getX() + 40.5, at.getY() + 1, at.getZ() + 0.5);
            forge.stealTick(h.getLevel(), grace + 20);
            h.assertFalse(forge.stealing(), "too far for longer than the grace: the steal fails");
            thief.moveTo(at.getX() + 1.5, at.getY() + 1, at.getZ() + 0.5);
            forge.use(thief, net.minecraft.world.InteractionHand.MAIN_HAND);
            forge.stealTick(h.getLevel(), steal - 20);
            h.assertTrue(forge.stealing() && carriedTotem(thief).isEmpty(), "not yet, a second before the end");
            forge.stealTick(h.getLevel(), 20);
            assertForgedFor(h, carriedTotem(thief), thief);
            h.assertTrue(!forge.stealing() && forge.pourFraction() == 0, "the forge is empty again");
            h.assertTrue(com.mrgregles.bsp_core.BSPConfig.STEAL_INVINCIBILITY_SECONDS.get() <= 0 || thief.hasEffect(net.minecraft.world.effect.MobEffects.DAMAGE_RESISTANCE),
                    "the thief is shielded after the steal, as after a totem steal");
            other.onBroken();
            // Forge swaps the dropped item for the totem's own entity a tick later
            afterTicking(h, 5, () -> {
                // the test world keeps entities between runs, so look only for this pourer's totem
                var dropped = h.getLevel().getEntitiesOfClass(com.mrgregles.bsp_core.totem.ShatterTotemItemEntity.class, new net.minecraft.world.phys.AABB(other.getBlockPos()).inflate(3),
                        e -> com.mrgregles.bsp_core.totem.TotemOwner.fromStack(e.getItem()).map(o -> o.uuid().equals(pourer2.getUUID())).orElse(false));
                h.assertTrue(dropped.size() == 1 && com.mrgregles.bsp_core.totem.TotemIdentity.isForged(dropped.get(0).getItem()), "breaking a set forge drops its totem for the pourer, got " + dropped.size());
                h.getLevel().getEntitiesOfClass(com.mrgregles.bsp_core.totem.ShatterTotemItemEntity.class, new net.minecraft.world.phys.AABB(other.getBlockPos()).inflate(3)).forEach(net.minecraft.world.entity.Entity::discard);
                h.succeed();
            });
        });
    }

    /** A Totem Forge aboard a construct: that the totem has set, the steal warning and the loss all name the construct's place. */
    @GameTest(template = EMPTY, timeoutTicks = 1000, batch = "mobile_totems")
    public void totem_forge_messages_name_the_place_of_the_construct(GameTestHelper h) {
        BlockPos rel = new BlockPos(4, 1, 4), away = new BlockPos(41_000, 20, 9_000);
        var forge = buildTotemForge(h, rel);
        List<net.minecraft.network.protocol.Packet<?>> told = new ArrayList<>();
        var pourer = MockPlayers.recorded(h, net.minecraft.world.level.GameType.SURVIVAL, told);
        var thief = survivor(h);
        afterTicking(h, 25, () -> {
            var players = playersById(h);
            try (StandInConstruct c = StandInConstruct.of(h, rel.offset(-3, -1, -3), rel.offset(3, 5, 3), away)) {
                players.put(pourer.getUUID(), pourer);
                players.put(thief.getUUID(), thief);
                List<BlockPos> drawn = List.of(c.drawn(h, rel));
                fullMould(forge);
                forge.fillTanks();
                forge.startPour(pourer);
                forge.finishSetting();
                h.assertTrue(MockPlayers.places(told, "message.bsp_core.totem_forge.set").equals(drawn), "it has set: " + MockPlayers.places(told, "message.bsp_core.totem_forge.set"));
                BlockPos beside = drawn.get(0).above();
                thief.moveTo(beside.getX() + 0.5, beside.getY(), beside.getZ() + 0.5);
                forge.takeOrSteal(thief);
                h.assertTrue(MockPlayers.places(told, "message.bsp_core.totem_forge.steal.warning").equals(drawn), "the steal warning: " + MockPlayers.places(told, "message.bsp_core.totem_forge.steal.warning"));
                forge.stealTick(h.getLevel(), 1_000_000);
                h.assertTrue(MockPlayers.places(told, "message.bsp_core.totem_forge.steal.lost").equals(drawn), "the loss: " + MockPlayers.places(told, "message.bsp_core.totem_forge.steal.lost"));
            } finally {
                players.remove(pourer.getUUID());
                players.remove(thief.getUUID());
                h.setBlock(rel, Blocks.AIR);
            }
            h.succeed();
        });
    }

    @SuppressWarnings("unchecked")
    private static java.util.Map<UUID, net.minecraft.server.level.ServerPlayer> playersById(GameTestHelper h) {
        try {
            var f = net.minecraft.server.players.PlayerList.class.getDeclaredField("playersByUUID");
            f.setAccessible(true);
            return (java.util.Map<UUID, net.minecraft.server.level.ServerPlayer>) f.get(h.getLevel().getServer().getPlayerList());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * The forge steal follows the totem steal's rules (audit D1, D2): no creative thief, no teammate, the steal events
     * fire, the pourer gets the direct Discord message, and the next steal at the same forge is announced again.
     */
    @GameTest(template = EMPTY, timeoutTicks = 300)
    public void totem_forge_steal_follows_the_totem_rules(GameTestHelper h) {
        var forge = buildTotemForge(h, new BlockPos(4, 1, 4));
        var server = server(h);
        var pourer = survivor(h);
        var mate = survivor(h);
        var creative = MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.CREATIVE);
        var thief = survivor(h);
        var sent = new ArrayList<com.mrgregles.bsp_core.discord.DiscordAlert>();
        com.mrgregles.bsp_core.discord.AlertSender recorder = sent::add;
        List<String> events = new ArrayList<>();
        java.util.function.Consumer<com.mrgregles.bsp_core.api.event.TotemEvent> listener = e -> {
            if (e.getWhere().pos().equals(forge.getBlockPos())) {
                events.add(e.getClass().getSimpleName() + (e instanceof com.mrgregles.bsp_core.api.event.TotemEvent.StealEnded end ? ":" + end.isSuccess() : ""));
            }
        };
        afterTicking(h, 25, () -> {
            BlockPos at = forge.getBlockPos();
            for (var p : List.of(mate, creative, thief)) {
                p.moveTo(at.getX() + 1.5, at.getY() + 1, at.getZ() + 0.5);
            }
            fullMould(forge);
            forge.fillTanks();
            forge.startPour(pourer);
            forge.finishSetting();
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(listener);
            com.mrgregles.bsp_core.discord.DiscordAlerts.listen(recorder);
            boolean teams = com.mrgregles.bsp_core.team.Teams.enabled();
            try {
                forge.use(creative, net.minecraft.world.InteractionHand.MAIN_HAND);
                h.assertFalse(forge.stealing(), "a creative player cannot steal");
                if (teams) {
                    h.assertTrue(com.mrgregles.bsp_core.team.Teams.create(pourer, teamName("Forge"), net.minecraft.ChatFormatting.GOLD).ok()
                            && com.mrgregles.bsp_core.team.Teams.invite(pourer, mate).ok() && com.mrgregles.bsp_core.team.Teams.accept(mate).ok(), "pourer and mate share a team");
                    forge.use(mate, net.minecraft.world.InteractionHand.MAIN_HAND);
                    h.assertFalse(forge.stealing(), "a teammate cannot steal (teamTeammatesSteal is off)");
                }
                forge.use(thief, net.minecraft.world.InteractionHand.MAIN_HAND);
                h.assertTrue(forge.stealing(), "a stranger can");
                h.assertTrue(sent.stream().anyMatch(a -> a.type() == com.mrgregles.bsp_core.discord.DiscordAlert.Type.CHANNEL)
                        && sent.stream().anyMatch(a -> a.type() == com.mrgregles.bsp_core.discord.DiscordAlert.Type.WARNING && pourer.getUUID().equals(a.player())),
                        "the channel line and the pourer's direct message: " + sent);
                thief.moveTo(at.getX() + 40.5, at.getY() + 1, at.getZ() + 0.5);
                forge.stealTick(h.getLevel(), com.mrgregles.bsp_core.BSPConfig.STEAL_GRACE_SECONDS.get() * 20 + 20);
                h.assertFalse(forge.stealing(), "the steal failed");
                h.assertTrue(sent.stream().anyMatch(a -> a.type() == com.mrgregles.bsp_core.discord.DiscordAlert.Type.SAVED && pourer.getUUID().equals(a.player())),
                        "the pourer hears on Discord that the steal failed: " + sent);
                int n = sent.size();
                thief.moveTo(at.getX() + 1.5, at.getY() + 1, at.getZ() + 0.5);
                forge.use(thief, net.minecraft.world.InteractionHand.MAIN_HAND);
                h.assertTrue(forge.stealing() && sent.subList(n, sent.size()).stream().anyMatch(a -> a.type() == com.mrgregles.bsp_core.discord.DiscordAlert.Type.CHANNEL),
                        "a second steal at the same forge is announced again: " + sent.subList(n, sent.size()));
                forge.stealTick(h.getLevel(), com.mrgregles.bsp_core.BSPConfig.TFORGE_STEAL_SECONDS.get() * 20);
                assertForgedFor(h, carriedTotem(thief), thief);
                h.assertTrue(events.equals(List.of("StealStarted", "StealEnded:false", "StealStarted", "StealEnded:true")), "the steal events, in order: " + events);
            } finally {
                com.mrgregles.bsp_core.discord.DiscordAlerts.stopListening(recorder);
                net.minecraftforge.common.MinecraftForge.EVENT_BUS.unregister(listener);
                if (teams) {
                    com.mrgregles.bsp_core.team.Teams.leave(mate);
                    com.mrgregles.bsp_core.team.Teams.leave(pourer);
                }
            }
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ Totem Forge ownership and coins (audit fix task 6)

    /** Owned counts every totem of the player's on this server: carried on the cursor, owed here, lying dropped (while it reports), held for a transfer (audit D9). */
    @GameTest(template = EMPTY, timeoutTicks = 200)
    public void totem_forge_counts_every_totem_the_player_owns(GameTestHelper h) {
        var player = survivor(h);
        var server = server(h);
        afterTicking(h, 5, () -> {
            var owned = (java.util.function.IntSupplier) () -> com.mrgregles.bsp_core.machine.TotemForgeBlockEntity.ownedTotems(player);
            h.assertTrue(owned.getAsInt() == 0, "nothing yet");
            ItemStack totem = new ItemStack(com.mrgregles.bsp_core.registry.ModItems.SHATTER_TOTEM.get());
            new TotemOwner(player.getUUID(), player.getGameProfile().getName()).applyTo(totem);
            player.containerMenu.setCarried(totem.copy());
            h.assertTrue(owned.getAsInt() == 1, "a totem on the cursor counts");
            player.containerMenu.setCarried(ItemStack.EMPTY);
            var season = com.mrgregles.bsp_core.admin.SeasonData.get(server);
            season.pendingItems.put(player.getUUID(), new ArrayList<>(List.of(totem.copy(), new ItemStack(net.minecraft.world.item.Items.STONE))));
            try {
                h.assertTrue(owned.getAsInt() == 1, "a totem owed to them here counts, the stone does not");
            } finally {
                season.pendingItems.remove(player.getUUID());
            }
            var ledger = com.mrgregles.bsp_core.data.TotemLedger.get(server);
            long now = server.overworld().getGameTime();
            UUID fresh = UUID.randomUUID(), stale = UUID.randomUUID();
            ledger.seen(fresh, UUID.randomUUID(), player.getUUID(), com.mrgregles.bsp_core.data.TotemLedger.DROPPED, null, now);
            ledger.seen(stale, UUID.randomUUID(), player.getUUID(), com.mrgregles.bsp_core.data.TotemLedger.DROPPED, null, now - 5000);
            try {
                h.assertTrue(owned.getAsInt() == 1, "a dropped totem that reported lately counts; one long silent does not");
            } finally {
                ledger.forget(fresh);
                ledger.forget(stale);
            }
            player.getInventory().add(totem.copy());
            h.assertTrue(com.mrgregles.bsp_core.api.BspTransfer.beginTransfer(player) == 1 && carriedTotem(player).isEmpty(), "a transfer takes the totem from the inventory");
            try {
                h.assertTrue(owned.getAsInt() == 1, "and it still counts while held for the journey");
            } finally {
                com.mrgregles.bsp_core.api.BspTransfer.endTransfer(player);
            }
            h.assertTrue(owned.getAsInt() == 1 && !carriedTotem(player).isEmpty(), "back in the inventory, counted once");
            h.succeed();
        });
    }

    /** Any Shatter Coins pay the pour by value (audit D5): seven Netherite Coins are short of four Illyrium Coins' worth, eight pay it. */
    @GameTest(template = EMPTY, timeoutTicks = 300)
    public void totem_forge_pour_takes_any_coins_by_value(GameTestHelper h) {
        var forge = buildTotemForge(h, new BlockPos(4, 1, 4));
        var player = survivor(h);
        afterTicking(h, 25, () -> {
            fullMould(forge);
            forge.fillTanks();
            player.getInventory().add(new ItemStack(com.mrgregles.bsp_core.registry.ModItems.SHATTER_TOTEM.get()));
            var netherite = com.mrgregles.bsp_core.coin.CoinTier.NETHERITE.coin();
            player.getInventory().add(new ItemStack(netherite, 7));
            var plan = forge.plan(player);
            h.assertTrue(plan.check() == com.mrgregles.bsp_core.machine.TotemForgeBlockEntity.PourCheck.COINS && plan.coins() == 4, "56 copper units do not pay 64: " + plan);
            player.getInventory().add(new ItemStack(netherite, 3));
            plan = forge.startPour(player);
            h.assertTrue(plan.check() == com.mrgregles.bsp_core.machine.TotemForgeBlockEntity.PourCheck.PAID && forge.pourFraction() > 0, "ten Netherite Coins pay: " + plan);
            h.assertTrue(player.getInventory().countItem(netherite) == 2 && player.getInventory().countItem(com.mrgregles.bsp_core.machine.TotemForgeBlockEntity.pourCoin().coin()) == 0,
                    "eight Netherite Coins taken, two left");
            forge.onBroken();
            h.succeed();
        });
    }

    /** Totems the network says wait for the player count too; a pour that turns out dearer than the screen showed is not charged until pressed again. */
    @GameTest(template = EMPTY, timeoutTicks = 300)
    public void totem_forge_network_owed_totems_count_and_never_surprise(GameTestHelper h) {
        var forge = buildTotemForge(h, new BlockPos(4, 1, 4));
        var player = survivor(h);
        var fake = new FakeForgeNetwork();
        afterTicking(h, 25, () -> {
            BlockPos at = forge.getBlockPos();
            player.moveTo(at.getX() + 1.5, at.getY() + 1, at.getZ() + 0.5);
            fullMould(forge);
            forge.fillTanks();
            var coin = com.mrgregles.bsp_core.machine.TotemForgeBlockEntity.pourCoin().coin();
            player.getInventory().add(new ItemStack(coin, 4));
            h.assertTrue(forge.plan(player).check() == com.mrgregles.bsp_core.machine.TotemForgeBlockEntity.PourCheck.FREE, "the screen shows a free pour");
            var old = com.mrgregles.bsp_core.machine.TotemForgeLedger.useNetwork(fake);
            try {
                fake.answer = "MINE";
                fake.owed = 1;
                forge.requestPour(player);
                h.assertTrue(forge.pourFraction() == 0 && player.getInventory().countItem(coin) == 4, "one totem on its way makes it a paid pour: nothing poured, nothing taken");
                String mine = com.mrgregles.bsp_core.machine.TotemForgeLedger.networkValue(net.minecraft.core.GlobalPos.of(h.getLevel().dimension(), at));
                h.assertTrue(fake.log.contains("release " + mine), "and the network row is given back: " + fake.log);
                var plan = forge.plan(player);
                h.assertTrue(plan.check() == com.mrgregles.bsp_core.machine.TotemForgeBlockEntity.PourCheck.PAID && plan.owned() == 1 && plan.coins() == 4, "the screen now shows the price: " + plan);
                forge.requestPour(player);
            } finally {
                com.mrgregles.bsp_core.machine.TotemForgeLedger.useNetwork(old);
            }
            h.assertTrue(forge.pourFraction() > 0 && forge.paid() && player.getInventory().countItem(coin) == 0, "pressed again at the price shown: paid and poured");
            forge.onBroken();
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ Totem Forge setting (audit fix task 5)

    /**
     * The ledger keeps when a claimed totem will have set and tells its pourer once it has, whether or not the forge is
     * loaded; the forge's own notice and the ledger's never both go out.
     */
    @GameTest(template = EMPTY, timeoutTicks = 300)
    public void totem_forge_ledger_tells_the_pourer_once(GameTestHelper h) {
        var forge = buildTotemForge(h, new BlockPos(4, 1, 4));
        var server = server(h);
        var away = survivor(h);
        var pourer = survivor(h);
        afterTicking(h, 25, () -> {
            var ledger = com.mrgregles.bsp_core.machine.TotemForgeLedger.get(server);
            long now = System.currentTimeMillis();
            ledger.claim(away.getUUID(), net.minecraft.core.GlobalPos.of(h.getLevel().dimension(), new BlockPos(29_000_000, 64, 29_000_000)));
            ledger.readyAt(away.getUUID(), now + 60_000);
            ledger.tellDue(server, now);
            h.assertTrue(!ledger.told(away.getUUID()) && ledger.readyTime(away.getUUID()).orElse(0) == now + 60_000, "not set yet: nobody is told");
            ledger.tellDue(server, now + 60_001);
            h.assertTrue(ledger.told(away.getUUID()), "set in an unloaded forge: the ledger tells the pourer");
            h.assertFalse(ledger.markTold(away.getUUID()), "and only once");
            ledger.clear(away.getUUID());
            h.assertFalse(ledger.told(away.getUUID()) || ledger.readyTime(away.getUUID()).isPresent(), "a cleared claim forgets its time");
            fullMould(forge);
            forge.fillTanks();
            forge.startPour(pourer);
            h.assertTrue(ledger.readyTime(pourer.getUUID()).isEmpty(), "no set time before the pour has ended");
            forge.finishSetting();
            h.assertTrue(forge.isSet() && ledger.told(pourer.getUUID()), "the forge that saw it set told the pourer, and the ledger knows");
            forge.onBroken();
            h.succeed();
        });
    }

    /**
     * The screen gets the setting's minutes left from the server's clock and the viewer's check as ordinal + 1, so a client
     * that has heard nothing yet reads UNKNOWN (never FREE); the minutes travel in two 15-bit halves.
     */
    @GameTest(template = EMPTY, timeoutTicks = 1000)
    public void totem_forge_screen_counts_down_by_the_server_clock(GameTestHelper h) {
        var forge = buildTotemForge(h, new BlockPos(4, 1, 4));
        var pourer = survivor(h);
        afterTicking(h, 25, () -> {
            var buf = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
            buf.writeBlockPos(forge.getBlockPos());
            var client = new com.mrgregles.bsp_core.machine.TotemForgeMenu(2, pourer.getInventory(), buf);
            h.assertTrue(client.check() == com.mrgregles.bsp_core.machine.TotemForgeBlockEntity.PourCheck.UNKNOWN, "a screen that has heard nothing reads UNKNOWN, not FREE: " + client.check());
            for (int v : new int[]{0, 7200, 32_767, 32_768, 6_000_000}) {
                int hi = com.mrgregles.bsp_core.machine.TotemForgeMenu.high(v), lo = com.mrgregles.bsp_core.machine.TotemForgeMenu.low(v);
                h.assertTrue(hi <= 32_767 && lo <= 32_767 && com.mrgregles.bsp_core.machine.TotemForgeMenu.join(hi, lo) == v, v + " survives its two short halves");
            }
            fullMould(forge);
            forge.fillTanks();
            forge.startPour(pourer);
            afterTicking(h, com.mrgregles.bsp_core.BSPConfig.TFORGE_POUR_SECONDS.get() * 20 + 20, () -> {
                var menu = new com.mrgregles.bsp_core.machine.TotemForgeMenu(1, pourer.getInventory(), forge);
                int full = com.mrgregles.bsp_core.BSPConfig.TFORGE_FREE_SET_HOURS.get() * 60;
                h.assertTrue(forge.pourFraction() >= 1 && !forge.isSet(), "setting");
                h.assertTrue(menu.minutesLeft() <= full && menu.minutesLeft() >= full - 1, "the setting's minutes left, by the server: " + menu.minutesLeft() + " of " + full);
                h.assertTrue(com.mrgregles.bsp_core.machine.TotemForgeLedger.get(server(h)).readyTime(pourer.getUUID()).isPresent(), "the ledger has the set time");
                forge.onBroken();
                h.succeed();
            });
        });
    }

    /** Create's contraptions may not pick up a placed Shatter Totem or a Totem Forge controller: moving either would carry its block entity off (a stale claim, a doubled totem). */
    @GameTest(template = EMPTY)
    public void create_cannot_move_totems_or_the_forge(GameTestHelper h) {
        var nonMovable = net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.BLOCK, new net.minecraft.resources.ResourceLocation("create", "non_movable"));
        h.assertTrue(ModBlocks.SHATTER_TOTEM.get().defaultBlockState().is(nonMovable), "the placed Shatter Totem is create:non_movable");
        h.assertTrue(ModBlocks.TOTEM_FORGE.get().defaultBlockState().is(nonMovable), "the Totem Forge controller is create:non_movable");
        h.succeed();
    }

    // ------------------------------------------------------------------ Totem Forge efficiency and hygiene (audit fix task 8)

    /** Pipes take the empty bucket a lava bucket leaves out through the intake (an input side) but never a full one; the screen hears no RF buffer without an upgrade. */
    @GameTest(template = EMPTY, timeoutTicks = 300)
    public void totem_forge_intake_gives_up_empty_buckets(GameTestHelper h) {
        var forge = buildTotemForge(h, new BlockPos(4, 1, 4));
        var player = survivor(h);
        afterTicking(h, 25, () -> {
            BlockPos intake = forge.parts().stream().filter(p -> p.block() == ModBlocks.METAL_INTAKE.get()).findFirst().orElseThrow().pos();
            var items = h.getLevel().getBlockEntity(intake).getCapability(net.minecraftforge.common.capabilities.ForgeCapabilities.ITEM_HANDLER, net.minecraft.core.Direction.WEST)
                    .orElseThrow(IllegalStateException::new);
            h.assertTrue(items.insertItem(1, new ItemStack(net.minecraft.world.item.Items.LAVA_BUCKET), false).isEmpty(), "a lava bucket goes in");
            h.assertTrue(items.extractItem(1, 1, true).isEmpty(), "a full lava bucket never comes back out");
            afterTicking(h, 30, () -> {
                h.assertTrue(forge.fluidAmount() >= 1000 && forge.getItems().getStackInSlot(1).is(net.minecraft.world.item.Items.BUCKET), "the lava is in the tank, the empty bucket left");
                h.assertTrue(items.extractItem(1, 1, false).is(net.minecraft.world.item.Items.BUCKET) && forge.getItems().getStackInSlot(1).isEmpty(), "and a pipe takes the empty bucket out");
                h.assertTrue(new com.mrgregles.bsp_core.machine.TotemForgeMenu(1, player.getInventory(), forge).energyPermille() == -1, "no RF buffer shown without an RF upgrade");
                h.succeed();
            });
        });
    }

    // ------------------------------------------------------------------ Totem Forge clicks (audit fix task 4)

    /**
     * On a set forge only an empty hand takes the totem or starts a steal, on the controller or a port; a held item passes
     * (the controller opens the screen, a port lets the item work), and the screen's key works with anything in hand. The
     * ports tell clients their controller. A set forge with a broken part still shows as set, and its totem still comes out.
     */
    @GameTest(template = EMPTY, timeoutTicks = 400)
    public void totem_forge_set_forge_takes_only_an_empty_hand(GameTestHelper h) {
        var forge = buildTotemForge(h, new BlockPos(4, 1, 4));
        var pourer = survivor(h);
        var stranger = survivor(h);
        afterTicking(h, 25, () -> {
            BlockPos at = forge.getBlockPos();
            BlockPos intake = forge.parts().stream().filter(p -> p.block() == ModBlocks.METAL_INTAKE.get()).findFirst().orElseThrow().pos();
            h.assertTrue(h.getLevel().getBlockEntity(intake).getUpdateTag().contains("Controller"), "a port's update tag tells clients its controller");
            for (var p : List.of(pourer, stranger)) {
                p.moveTo(at.getX() + 1.5, at.getY() + 1, at.getZ() + 0.5);
            }
            fullMould(forge);
            forge.fillTanks();
            forge.startPour(pourer);
            forge.finishSetting();
            var main = net.minecraft.world.InteractionHand.MAIN_HAND;
            var hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(intake), net.minecraft.core.Direction.UP, intake, false);
            stranger.setItemInHand(main, new ItemStack(net.minecraft.world.item.Items.STONE));
            h.assertFalse(forge.use(stranger, main), "a held block on the controller opens the screen");
            h.assertTrue(h.getLevel().getBlockState(intake).use(h.getLevel(), stranger, main, hit) == net.minecraft.world.InteractionResult.PASS && !forge.stealing(),
                    "and on a port it passes on, with no steal");
            stranger.setItemInHand(main, ItemStack.EMPTY);
            h.assertTrue(h.getLevel().getBlockState(intake).use(h.getLevel(), stranger, main, hit).consumesAction() && forge.stealing(), "an empty hand on a port starts the steal");
            pourer.setItemInHand(main, new ItemStack(net.minecraft.world.item.Items.STONE));
            h.assertFalse(forge.use(pourer, main), "the pourer with a block in hand gets the screen too");
            var menu = new com.mrgregles.bsp_core.machine.TotemForgeMenu(1, pourer.getInventory(), forge);
            h.assertTrue(menu.clickMenuButton(pourer, com.mrgregles.bsp_core.machine.TotemForgeMenu.BTN_MAIN) && !forge.stealing(), "whose TAKE TOTEM ends the steal");
            assertForgedFor(h, carriedTotem(pourer), pourer);
            pourer.getInventory().clearContent();
            fullMould(forge);
            forge.fillTanks();
            forge.startPour(pourer);
            forge.finishSetting();
            BlockPos hearth = forge.parts().stream().filter(p -> p.block() == ModBlocks.FORGE_HEARTH.get()).findFirst().orElseThrow().pos();
            h.getLevel().setBlockAndUpdate(hearth, Blocks.STONE.defaultBlockState());
            afterTicking(h, 45, () -> {
                h.assertTrue(!forge.isFormed() && forge.screenState().equals("set"), "a set forge with a broken part still shows as set: " + forge.screenState());
                h.assertTrue(forge.use(pourer, main), "and its totem still comes out");
                assertForgedFor(h, carriedTotem(pourer), pourer);
                h.assertTrue(forge.screenState().equals("unformed"), "then it is an unformed forge");
                h.getLevel().setBlockAndUpdate(hearth, ModBlocks.FORGE_HEARTH.get().defaultBlockState());
                h.succeed();
            });
        });
    }

    // ------------------------------------------------------------------ Totem Forge pour claims (audit fix task 2)

    /**
     * A claim left behind heals itself: one pointing at a loaded spot with no forge, or at this forge with nothing poured,
     * is freed by the next pour check. One in an unloaded chunk is trusted until an operator's /bsp totemforge clear.
     */
    @GameTest(template = EMPTY, timeoutTicks = 300)
    public void totem_forge_stale_claims_heal_or_clear(GameTestHelper h) {
        var forge = buildTotemForge(h, new BlockPos(4, 1, 4));
        var player = survivor(h);
        var server = server(h);
        afterTicking(h, 25, () -> {
            var ledger = com.mrgregles.bsp_core.machine.TotemForgeLedger.get(server);
            var FREE = com.mrgregles.bsp_core.machine.TotemForgeBlockEntity.PourCheck.FREE;
            fullMould(forge);
            forge.fillTanks();
            var dim = h.getLevel().dimension();
            ledger.claim(player.getUUID(), net.minecraft.core.GlobalPos.of(dim, h.absolutePos(new BlockPos(20, 1, 20))));
            h.assertTrue(forge.plan(player).check() == FREE && ledger.pourOf(player.getUUID()).isEmpty(), "a claim on a loaded spot with no forge is freed");
            ledger.claim(player.getUUID(), net.minecraft.core.GlobalPos.of(dim, forge.getBlockPos()));
            h.assertTrue(forge.plan(player).check() == FREE && ledger.pourOf(player.getUUID()).isEmpty(), "a claim on this forge with nothing poured is freed");
            var far = net.minecraft.core.GlobalPos.of(dim, new BlockPos(29_000_000, 64, 29_000_000));
            ledger.claim(player.getUUID(), far);
            h.assertTrue(forge.plan(player).check() == com.mrgregles.bsp_core.machine.TotemForgeBlockEntity.PourCheck.ALREADY_POURING, "a claim in an unloaded chunk is trusted");
            int n = com.mrgregles.bsp_core.command.TotemForgeCommands.clear(server.createCommandSourceStack().withSuppressedOutput(), List.of(player.getGameProfile()));
            h.assertTrue(n == 1 && ledger.pourOf(player.getUUID()).isEmpty() && forge.plan(player).check() == FREE, "the operator's clear frees it");
            h.assertTrue(forge.startPour(player).ok(), "and the player can pour");
            h.assertTrue(forge.plan(player).check() == com.mrgregles.bsp_core.machine.TotemForgeBlockEntity.PourCheck.BUSY && ledger.pourOf(player.getUUID()).isPresent(),
                    "a real pour keeps its claim through the next check");
            forge.onBroken();
            h.assertTrue(ledger.pourOf(player.getUUID()).isEmpty(), "breaking the forge frees it");
            h.succeed();
        });
    }

    /** A stand-in for the network's state table: answers claims as told, and records what is written. */
    private static final class FakeForgeNetwork implements com.mrgregles.bsp_core.machine.TotemForgeLedger.Network {
        /** What a claim answers: null holds the callback back (a database that does not answer). */
        @javax.annotation.Nullable
        String answer;
        /** Shatter Totems the network says wait for the player. */
        int owed;
        java.util.function.BiConsumer<String, Integer> held;
        final List<String> log = new ArrayList<>();

        @Override
        public boolean enabled() {
            return true;
        }

        @Override
        public void put(String key, String value) {
            log.add("put " + value);
        }

        @Override
        public void claim(String key, String value, UUID player, java.util.function.BiConsumer<String, Integer> then) {
            log.add("claim " + value);
            if (answer == null) {
                held = then;
            } else {
                then.accept(answer.equals("MINE") ? value : answer, owed);
            }
        }

        @Override
        public void release(String key, String value) {
            log.add("release " + value);
        }
    }

    /**
     * With network storage, POUR claims the player's row first: another server's claim refuses the pour; the claim won
     * starts it; no answer within the wait calls it off, and a late answer gives back the row it won.
     */
    @GameTest(template = EMPTY, timeoutTicks = 400)
    public void totem_forge_network_claim_answers_or_times_out(GameTestHelper h) {
        var forge = buildTotemForge(h, new BlockPos(4, 1, 4));
        var player = survivor(h);
        var fake = new FakeForgeNetwork();
        afterTicking(h, 25, () -> {
            BlockPos at = forge.getBlockPos();
            player.moveTo(at.getX() + 1.5, at.getY() + 1, at.getZ() + 0.5);
            fullMould(forge);
            forge.fillTanks();
            String mine = com.mrgregles.bsp_core.machine.TotemForgeLedger.networkValue(net.minecraft.core.GlobalPos.of(h.getLevel().dimension(), at));
            var old = com.mrgregles.bsp_core.machine.TotemForgeLedger.useNetwork(fake);
            try {
                fake.answer = "other_server|minecraft:overworld|0,64,0";
                forge.requestPour(player);
                h.assertTrue(forge.pourFraction() == 0 && !forge.waitingForNetwork(), "a claim held on another server refuses the pour");
                fake.answer = null;
                forge.requestPour(player);
                h.assertTrue(forge.waitingForNetwork() && forge.pourFraction() == 0, "waiting for the network's answer");
                forge.requestPour(player);
                h.assertTrue(fake.log.stream().filter(e -> e.startsWith("claim")).count() == 2, "a second click while waiting asks nothing more: " + fake.log);
            } finally {
                com.mrgregles.bsp_core.machine.TotemForgeLedger.useNetwork(old);
            }
            afterTicking(h, com.mrgregles.bsp_core.machine.TotemForgeBlockEntity.NETWORK_WAIT_TICKS + 5, () -> {
                h.assertTrue(!forge.waitingForNetwork() && forge.pourFraction() == 0, "no answer in time: the pour is called off");
                fake.held.accept(mine, 0);
                h.assertTrue(forge.pourFraction() == 0 && fake.log.contains("release " + mine), "a late answer gives back the row it won: " + fake.log);
                var restore = com.mrgregles.bsp_core.machine.TotemForgeLedger.useNetwork(fake);
                try {
                    fake.answer = "MINE";
                    forge.requestPour(player);
                } finally {
                    com.mrgregles.bsp_core.machine.TotemForgeLedger.useNetwork(restore);
                }
                h.assertTrue(forge.pourFraction() > 0 && player.getUUID().equals(forge.pourer()), "the claim won: the pour starts");
                h.assertTrue(com.mrgregles.bsp_core.machine.TotemForgeLedger.get(server(h)).pourOf(player.getUUID()).isPresent(), "and is claimed here too");
                forge.onBroken();
                h.succeed();
            });
        });
    }

    // ------------------------------------------------------------------ Totem Forge screen (task 7)

    /** The screen's menu: the viewer's pour check and cost come from the server; TAKE PIECE OUT and POUR do what the right-clicks and the old key did. */
    @GameTest(template = EMPTY, timeoutTicks = 300)
    public void totem_forge_screen_keys(GameTestHelper h) {
        var forge = buildTotemForge(h, new BlockPos(4, 1, 4));
        var player = MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        afterTicking(h, 25, () -> {
            var menu = new com.mrgregles.bsp_core.machine.TotemForgeMenu(1, player.getInventory(), forge);
            h.assertTrue(menu.check() == com.mrgregles.bsp_core.machine.TotemForgeBlockEntity.PourCheck.MOULD, "the menu reports the mould missing");
            fullMould(forge);
            h.assertTrue(menu.clickMenuButton(player, com.mrgregles.bsp_core.machine.TotemForgeMenu.BTN_TAKE_PIECE)
                    && player.getInventory().countItem(com.mrgregles.bsp_core.registry.ModItems.TOTEM_CORE.get()) == 1 && forge.mouldCount() == 7, "TAKE PIECE OUT hands back the core");
            forge.placeMould(player.getInventory().getItem(player.getInventory().findSlotMatchingItem(new ItemStack(com.mrgregles.bsp_core.registry.ModItems.TOTEM_CORE.get()))));
            forge.fillTanks();
            afterTicking(h, 12, () -> {
                h.assertTrue(menu.check() == com.mrgregles.bsp_core.machine.TotemForgeBlockEntity.PourCheck.FREE && menu.coins() == 0, "ready and free: " + menu.check());
                h.assertTrue(menu.clickMenuButton(player, com.mrgregles.bsp_core.machine.TotemForgeMenu.BTN_MAIN) && forge.pourFraction() > 0, "POUR starts the pour");
                h.assertTrue(menu.lavaCapacity() == com.mrgregles.bsp_core.BSPConfig.TFORGE_LAVA_TANK.get(), "the lava gauge's size");
                forge.onBroken();
                h.succeed();
            });
        });
    }
}
