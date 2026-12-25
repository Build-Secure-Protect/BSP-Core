package com.mrgregles.bsp_core.gametest;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.data.TotemLedger;
import com.mrgregles.bsp_core.registry.ModBlocks;
import com.mrgregles.bsp_core.registry.ModItems;
import com.mrgregles.bsp_core.relocation.landing.BeaconLedger;
import com.mrgregles.bsp_core.relocation.landing.LandingBeaconBlockEntity;
import com.mrgregles.bsp_core.relocation.landing.LandingCheck;
import com.mrgregles.bsp_core.relocation.landing.LandingChecks;
import com.mrgregles.bsp_core.relocation.machine.CoreStructures;
import com.mrgregles.bsp_core.relocation.machine.RelocationCoreBlock;
import com.mrgregles.bsp_core.relocation.machine.RelocationCoreBlockEntity;
import com.mrgregles.bsp_core.relocation.machine.UpgradeBayBlockEntity;
import com.mrgregles.bsp_core.relocation.region.Region;
import com.mrgregles.bsp_core.relocation.region.Shape;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * GameTests for the Landing Beacon and the landing checks (RL-8): a clear landing, blocks in the way with and without the Overwrite
 * Upgrade (Q43, Q45), another player's totem nearby (Q44), land that was never made (Q46, and it is not made by the check), range
 * from Range Upgrades and between worlds (Q70), and which beacons a core lists (Q40).
 */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class RelocationLandingGameTests {
    private static final String EMPTY = "empty";
    private static final String BATCH = "relocation_landing";
    /** The core at (2,2,2) with a 3 x 3 x 3 box from its own level up: x and z 1 to 3, y 2 to 4. */
    private static final BlockPos CORE = new BlockPos(2, 2, 2);
    /** The beacon at (8,2,2): the landing is x 7 to 9, y 2 to 4, z 1 to 3. */
    private static final BlockPos BEACON = new BlockPos(8, 2, 2);

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new GameTestAssertException(what);
        }
    }

    private static UUID setup(GameTestHelper h) {
        return setup(h, UUID.randomUUID());
    }

    private static UUID setup(GameTestHelper h, UUID owner) {
        RelocationTestTeams.madeLand(h);
        RelocationTestTeams.clearLeftoverTotems(h);
        var state = ModBlocks.RELOCATION_CORE.get().defaultBlockState().setValue(RelocationCoreBlock.FACING, Direction.NORTH);
        h.setBlock(CORE, state.setValue(RelocationCoreBlock.HALF, DoubleBlockHalf.LOWER));
        h.setBlock(CORE.above(), state.setValue(RelocationCoreBlock.HALF, DoubleBlockHalf.UPPER));
        RelocationCoreBlockEntity be = (RelocationCoreBlockEntity) h.getBlockEntity(CORE);
        be.setOwner(owner);
        be.setRegion(new Region(Shape.BOX, 3, 3, 3, 0, 1, 0));
        beacon(h, BEACON, owner, "Hill Fort");
        return owner;
    }

    private static void beacon(GameTestHelper h, BlockPos rel, UUID placer, String name) {
        h.setBlock(rel, ModBlocks.LANDING_BEACON.get());
        ((LandingBeaconBlockEntity) h.getBlockEntity(rel)).set(name, placer);
        BeaconLedger.get(h.getLevel().getServer()).put(h.getLevel().dimension(), h.absolutePos(rel), name, placer);
    }

    private static GlobalPos at(GameTestHelper h, BlockPos rel) {
        return GlobalPos.of(h.getLevel().dimension(), h.absolutePos(rel));
    }

    private static LandingCheck start(GameTestHelper h) {
        return LandingChecks.start(h.getLevel(), h.absolutePos(CORE), at(h, BEACON));
    }

    /** The problems that concern the landing's own blocks and place (not totems or steals from other tests nearby). */
    private static boolean blocks(Map<LandingCheck.Kind, Long> p) {
        for (LandingCheck.Kind k : new LandingCheck.Kind[]{LandingCheck.Kind.NO_BEACON, LandingCheck.Kind.WRONG_WORLD, LandingCheck.Kind.OUT_OF_RANGE,
                LandingCheck.Kind.OVERLAP, LandingCheck.Kind.UNGENERATED, LandingCheck.Kind.BLOCKED, LandingCheck.Kind.OVERWRITE_REFUSED, LandingCheck.Kind.ZONE}) {
            if (p.containsKey(k)) {
                return true;
            }
        }
        return false;
    }

    private static void bayWith(GameTestHelper h, BlockPos rel, int chip) {
        h.setBlock(rel, ModBlocks.UPGRADE_BAY.get());
        ((UpgradeBayBlockEntity) h.getBlockEntity(rel)).insert(new ItemStack(ModItems.UPGRADE_CHIPS.get(chip).get()));
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 100)
    public static void relocation_a_clear_landing_passes(GameTestHelper h) {
        UUID owner = setup(h);
        h.setBlock(new BlockPos(8, 3, 3), Blocks.SNOW); // a snow layer: replaced anyway (Q43)
        beacon(h, new BlockPos(4, 2, 8), UUID.randomUUID(), "Not ours");
        LandingCheck[] c = new LandingCheck[1];
        h.startSequence()
                .thenWaitUntil(() -> check(CoreStructures.get(h.getLevel(), h.absolutePos(CORE)) != null, "the machine is walked"))
                .thenExecute(() -> {
                    var list = LandingChecks.beacons(h.getLevel(), h.absolutePos(CORE));
                    check(list.size() == 1 && list.get(0).name().equals("Hill Fort"), "the core lists its owner's beacon only: " + list);
                    c[0] = start(h);
                })
                .thenWaitUntil(() -> check(c[0] != null && c[0].done(), "the check finishes"))
                .thenExecute(() -> check(!blocks(c[0].problems()), "a clear landing has nothing in the way: " + c[0].problems()))
                .thenExecute(() -> BeaconLedger.get(h.getLevel().getServer()).remove(h.getLevel().dimension(), h.absolutePos(new BlockPos(4, 2, 8))))
                .thenSucceed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public static void relocation_stone_in_the_way_needs_overwrite(GameTestHelper h) {
        setup(h);
        h.setBlock(new BlockPos(8, 3, 2), Blocks.STONE); // on the beacon, inside the landing
        LandingCheck[] c = new LandingCheck[1];
        h.startSequence()
                .thenWaitUntil(() -> check(CoreStructures.get(h.getLevel(), h.absolutePos(CORE)) != null, "the machine is walked"))
                .thenExecute(() -> c[0] = start(h))
                .thenWaitUntil(() -> check(c[0] != null && c[0].done(), "the check finishes"))
                .thenExecute(() -> {
                    check(java.util.Objects.equals(c[0].problems().get(LandingCheck.Kind.BLOCKED), 1L), "one block in the way: " + c[0].problems());
                    check(c[0].blocked().contains(h.absolutePos(new BlockPos(8, 3, 2))), "the outline lists it");
                    bayWith(h, new BlockPos(2, 2, 3), 1); // an Overwrite Upgrade in a bay touching the core
                })
                .thenWaitUntil(() -> check(CoreStructures.get(h.getLevel(), h.absolutePos(CORE)) != null, "the machine is walked again"))
                .thenExecute(() -> c[0] = start(h))
                .thenWaitUntil(() -> check(c[0] != null && c[0].done(), "the check finishes again"))
                .thenExecute(() -> {
                    check(c[0].overwrite(), "the core has the Overwrite Upgrade");
                    check(!blocks(c[0].problems()), "with Overwrite the stone is no obstacle: " + c[0].problems());
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public static void relocation_a_chest_refuses_even_overwrite(GameTestHelper h) {
        setup(h);
        bayWith(h, new BlockPos(2, 2, 3), 1);
        h.setBlock(new BlockPos(9, 2, 1), Blocks.CHEST);
        LandingCheck[] c = new LandingCheck[1];
        h.startSequence()
                .thenWaitUntil(() -> check(CoreStructures.get(h.getLevel(), h.absolutePos(CORE)) != null, "the machine is walked"))
                .thenExecute(() -> c[0] = start(h))
                .thenWaitUntil(() -> check(c[0] != null && c[0].done(), "the check finishes"))
                .thenExecute(() -> check(c[0].overwrite() && java.util.Objects.equals(c[0].problems().get(LandingCheck.Kind.OVERWRITE_REFUSED), 1L),
                        "a chest is never overwritten (Q45): " + c[0].problems()))
                .thenSucceed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 100)
    public static void relocation_another_players_totem_nearby_refuses(GameTestHelper h) {
        UUID owner = setup(h);
        TotemLedger ledger = TotemLedger.get(h.getLevel().getServer());
        GlobalPos theirs = at(h, new BlockPos(8, 2, 40)), ours = at(h, new BlockPos(8, 2, 30));
        LandingCheck[] c = new LandingCheck[1];
        h.startSequence()
                .thenWaitUntil(() -> check(CoreStructures.get(h.getLevel(), h.absolutePos(CORE)) != null, "the machine is walked"))
                .thenExecute(() -> {
                    try { // placed and checked in one step: other tests' set-ups clear stand-in totems near them
                        ledger.recordPlaced(UUID.randomUUID(), theirs); // 37 blocks from the landing
                        ledger.recordPlaced(owner, ours);
                        c[0] = start(h);
                        c[0].finishNow();
                        check(c[0].done(), "the check finishes");
                        Long n = c[0].problems().get(LandingCheck.Kind.TOTEM_NEAR);
                        check(n != null && n >= 1, "another player's totem within 48 refuses (Q44): " + c[0].problems());
                    } finally {
                        ledger.recordRemoved(theirs);
                        ledger.recordRemoved(ours);
                    }
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public static void relocation_land_never_made_refuses_and_stays_unmade(GameTestHelper h) {
        UUID owner = setup(h);
        BlockPos far = h.absolutePos(CORE).offset(0, 0, 3_000_000);
        GlobalPos where = GlobalPos.of(h.getLevel().dimension(), far);
        BeaconLedger.get(h.getLevel().getServer()).put(h.getLevel().dimension(), far, "Far Away", owner);
        LandingCheck[] c = new LandingCheck[1];
        ChunkPos cp = new ChunkPos(far);
        h.startSequence()
                .thenWaitUntil(() -> check(CoreStructures.get(h.getLevel(), h.absolutePos(CORE)) != null, "the machine is walked"))
                .thenExecute(() -> c[0] = LandingChecks.start(h.getLevel(), h.absolutePos(CORE), where))
                .thenWaitUntil(() -> check(c[0] != null && c[0].done(), "the check finishes"))
                .thenExecute(() -> {
                    try {
                        check(c[0].problems().containsKey(LandingCheck.Kind.UNGENERATED), "land never made refuses (Q46): " + c[0].problems());
                        check(c[0].problems().containsKey(LandingCheck.Kind.OUT_OF_RANGE), "and it is out of range");
                        check(h.getLevel().getChunkSource().getChunkNow(cp.x, cp.z) == null, "the chunk was not loaded");
                        check(h.getLevel().getChunkSource().chunkMap.read(cp).join().isEmpty(), "nor made and saved");
                    } finally {
                        BeaconLedger.get(h.getLevel().getServer()).remove(h.getLevel().dimension(), far);
                    }
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 100)
    public static void relocation_range_grows_with_range_upgrades(GameTestHelper h) {
        setup(h);
        bayWith(h, new BlockPos(1, 2, 2), 0);
        bayWith(h, new BlockPos(3, 2, 2), 0);
        bayWith(h, new BlockPos(2, 2, 1), 1); // Overwrite: not range
        check(Math.abs(LandingCheck.distance(GlobalPos.of(Level.OVERWORLD, new BlockPos(100, 64, 0)), GlobalPos.of(Level.NETHER, new BlockPos(100, 64, 0))) - 700) < 1e-6,
                "a Nether place counts its x and z times 8");
        h.succeedWhen(() -> {
            var s = CoreStructures.get(h.getLevel(), h.absolutePos(CORE));
            check(s != null, "the machine is walked");
            check(LandingCheck.range(h.getLevel(), s) == 1500, "two Range Upgrades: 500 + 2 x 500 = " + LandingCheck.range(h.getLevel(), s));
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 40)
    public static void relocation_a_beacon_is_renamed_by_its_team_only(GameTestHelper h) {
        var owner = MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        var stranger = MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        BlockPos b = new BlockPos(4, 2, 4);
        beacon(h, b, owner.getUUID(), "Old Name");
        LandingBeaconBlockEntity be = (LandingBeaconBlockEntity) h.getBlockEntity(b);
        var near = net.minecraft.world.phys.Vec3.atCenterOf(h.absolutePos(new BlockPos(4, 2, 6)));
        owner.setPos(near);
        stranger.setPos(near);
        check(!be.rename(stranger, "Taken"), "someone else may not rename it");
        check(be.rename(owner, "  Hill Fort  "), "its placer may");
        check(be.name().equals("Hill Fort"), "the name is trimmed: '" + be.name() + "'");
        var listed = BeaconLedger.get(h.getLevel().getServer()).at(at(h, b));
        check(listed != null && listed.name().equals("Hill Fort"), "the beacon list follows: " + listed);
        owner.setPos(net.minecraft.world.phys.Vec3.atCenterOf(h.absolutePos(new BlockPos(4, 2, 20))));
        check(!be.rename(owner, "From Afar"), "not from more than 8 blocks away");
        check(!be.rename(owner, "   "), "not to a blank name");
        BeaconLedger.get(h.getLevel().getServer()).remove(h.getLevel().dimension(), h.absolutePos(b));
        h.succeed();
    }

    /** A stand-in for Region Guard, answering only for boxes that touch this test's space (other tests run beside it). */
    private static com.mrgregles.bsp_core.relocation.landing.LandingClaims.Lookup fake(GameTestHelper h, java.util.function.Supplier<java.util.List<com.mrgregles.bsp_core.relocation.landing.LandingClaims.Claim>> claims,
                                                                                    java.util.function.Predicate<com.mrgregles.bsp_core.relocation.Box> denied) {
        var mine = new net.minecraft.world.phys.AABB(h.absolutePos(BlockPos.ZERO)).inflate(16); // this test's corner and its landing
        var before = com.mrgregles.bsp_core.relocation.landing.LandingClaims.get();
        return (level, box, owner) -> {
            if (level != h.getLevel() || !box.aabb().intersects(mine)) {
                return before == null ? com.mrgregles.bsp_core.relocation.landing.LandingClaims.Answer.NONE : before.check(level, box, owner);
            }
            return com.mrgregles.bsp_core.relocation.landing.LandingClaims.judge(level.getServer(), box, owner, claims.get(), denied.test(box));
        };
    }

    /**
     * RL-14: another team's claim and a region denying relocation stop a landing; a landing outside the team's own claims is flagged for
     * the warning (own batch since RL-A6d: the region test beside it swapped the one claims lookup back while this one still used it).
     */
    @GameTest(template = EMPTY, batch = "relocation_claims_landing", timeoutTicks = 200)
    public static void relocation_claims_and_regions_stop_a_landing(GameTestHelper h) {
        UUID owner = setup(h);
        UUID stranger = UUID.randomUUID();
        var before = com.mrgregles.bsp_core.relocation.landing.LandingClaims.get();
        java.util.List<com.mrgregles.bsp_core.relocation.landing.LandingClaims.Claim> claims = new java.util.ArrayList<>();
        boolean[] deny = {false};
        com.mrgregles.bsp_core.relocation.landing.LandingClaims.set(fake(h, () -> claims, b -> deny[0] && b.contains(h.absolutePos(BEACON))));
        BlockPos b = h.absolutePos(BEACON);
        LandingCheck[] c = new LandingCheck[1];
        h.startSequence()
                .thenWaitUntil(() -> check(CoreStructures.get(h.getLevel(), h.absolutePos(CORE)) != null, "the machine is walked"))
                .thenExecute(() -> {
                    claims.add(new com.mrgregles.bsp_core.relocation.landing.LandingClaims.Claim(stranger, b.offset(-1, -1, -1), b.offset(1, 1, 1)));
                    c[0] = start(h);
                })
                .thenWaitUntil(() -> check(c[0] != null && c[0].done(), "the check finishes"))
                .thenExecute(() -> {
                    check(java.util.Objects.equals(c[0].problems().get(LandingCheck.Kind.CLAIM), 1L), "a stranger's claim at the landing refuses it: " + c[0].problems());
                    check(Boolean.FALSE.equals(c[0].insideOwnClaim()), "and the landing is not the team's own claim");
                    claims.clear();
                    claims.add(new com.mrgregles.bsp_core.relocation.landing.LandingClaims.Claim(owner, b.offset(-20, -20, -20), b.offset(20, 20, 20)));
                    deny[0] = true;
                    c[0] = start(h);
                })
                .thenWaitUntil(() -> check(c[0] != null && c[0].done(), "the check finishes again"))
                .thenExecute(() -> {
                    check(!c[0].problems().containsKey(LandingCheck.Kind.CLAIM), "the owner's own claim never refuses: " + c[0].problems());
                    check(Boolean.TRUE.equals(c[0].insideOwnClaim()), "and holding the whole landing, no warning is due");
                    check(c[0].problems().containsKey(LandingCheck.Kind.DENIED), "a region denying relocation refuses the landing: " + c[0].problems());
                })
                .thenExecute(() -> com.mrgregles.bsp_core.relocation.landing.LandingClaims.set(before))
                .thenSucceed();
    }

    /** RL-14: a region denying relocation where the base stands holds it there. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 100)
    public static void relocation_a_region_denying_relocation_holds_the_base(GameTestHelper h) {
        setup(h);
        var before = com.mrgregles.bsp_core.relocation.landing.LandingClaims.get();
        com.mrgregles.bsp_core.relocation.landing.LandingClaims.set(fake(h, java.util.List::of, box -> box.contains(h.absolutePos(CORE))));
        h.startSequence()
                .thenWaitUntil(() -> check(CoreStructures.get(h.getLevel(), h.absolutePos(CORE)) != null, "the machine is walked"))
                .thenExecute(() -> {
                    var p = com.mrgregles.bsp_core.relocation.region.RegionCheck.check(h.getLevel(), h.absolutePos(CORE));
                    check(p.stream().anyMatch(x -> x.kind() == com.mrgregles.bsp_core.relocation.region.RegionCheck.Kind.DENIED), "the region may not leave: " + p);
                    com.mrgregles.bsp_core.relocation.landing.LandingClaims.set(before);
                    var q = com.mrgregles.bsp_core.relocation.region.RegionCheck.check(h.getLevel(), h.absolutePos(CORE));
                    check(q.stream().noneMatch(x -> x.kind() == com.mrgregles.bsp_core.relocation.region.RegionCheck.Kind.DENIED), "without the rule it may: " + q);
                })
                .thenSucceed();
    }

    /** RL-A6b, Q45: the Overwrite Upgrade never replaces a Shatter Totem, a Decoy, a Decoy Power Base or an Anti-Totem; terrain it does. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 40)
    public static void relocation_overwrite_never_replaces_totems_decoys_or_anti_totems(GameTestHelper h) {
        BlockPos p = h.absolutePos(new BlockPos(9, 2, 1));
        for (net.minecraft.world.level.block.Block b : new net.minecraft.world.level.block.Block[]{ModBlocks.SHATTER_TOTEM.get(), ModBlocks.DECOY_TOTEM.get(),
                ModBlocks.DECOY_POWER_BASE.get(), ModBlocks.ANTI_TOTEM.get()}) {
            check(LandingCheck.refusesOverwrite(h.getLevel(), p, b.defaultBlockState()), b + " is never overwritten");
        }
        for (net.minecraft.world.level.block.Block b : new net.minecraft.world.level.block.Block[]{Blocks.STONE, Blocks.DIRT, Blocks.OAK_LOG}) {
            check(!LandingCheck.refusesOverwrite(h.getLevel(), p, b.defaultBlockState()), b + " is terrain the upgrade replaces");
        }
        h.succeed();
    }

    /** RL-A6b, RL-16 S2: a region reaching into another team's claim may not move; the owner's own claim there is no problem (own batch: one claims lookup). */
    @GameTest(template = EMPTY, batch = "relocation_claims_region", timeoutTicks = 100)
    public static void relocation_a_region_reaching_another_teams_claim_refuses(GameTestHelper h) {
        UUID owner = setup(h);
        var before = com.mrgregles.bsp_core.relocation.landing.LandingClaims.get();
        java.util.List<com.mrgregles.bsp_core.relocation.landing.LandingClaims.Claim> claims = new java.util.ArrayList<>();
        com.mrgregles.bsp_core.relocation.landing.LandingClaims.set(fake(h, () -> claims, b -> false));
        BlockPos c = h.absolutePos(CORE);
        h.startSequence()
                .thenWaitUntil(() -> check(CoreStructures.get(h.getLevel(), c) != null, "the machine is walked"))
                .thenExecute(() -> {
                    try {
                        // a claim over the region's corner (the region is x and z 1 to 3 round the core, y 2 to 4)
                        claims.add(new com.mrgregles.bsp_core.relocation.landing.LandingClaims.Claim(UUID.randomUUID(), c.offset(1, 0, 1), c.offset(4, 2, 4)));
                        var p = com.mrgregles.bsp_core.relocation.region.RegionCheck.check(h.getLevel(), c);
                        check(p.stream().anyMatch(x -> x.kind() == com.mrgregles.bsp_core.relocation.region.RegionCheck.Kind.CLAIMED), "a stranger's claim in the region: " + p);
                        claims.clear();
                        claims.add(new com.mrgregles.bsp_core.relocation.landing.LandingClaims.Claim(owner, c.offset(1, 0, 1), c.offset(4, 2, 4)));
                        var q = com.mrgregles.bsp_core.relocation.region.RegionCheck.check(h.getLevel(), c);
                        check(q.stream().noneMatch(x -> x.kind() == com.mrgregles.bsp_core.relocation.region.RegionCheck.Kind.CLAIMED), "the owner's own claim: " + q);
                    } finally {
                        com.mrgregles.bsp_core.relocation.landing.LandingClaims.set(before);
                    }
                })
                .thenSucceed();
    }

    /** RL-A6c, Q44: a steal running within 150 blocks of the landing refuses it (own batch: a steal touches every test near it). */
    @GameTest(template = EMPTY, batch = "relocation_landing_steal", timeoutTicks = 100)
    public static void relocation_a_steal_near_the_landing_refuses_it(GameTestHelper h) {
        setup(h);
        BlockPos t = new BlockPos(12, 2, 8);
        h.startSequence()
                .thenWaitUntil(() -> check(CoreStructures.get(h.getLevel(), h.absolutePos(CORE)) != null, "the machine is walked"))
                .thenExecute(() -> {
                    h.setBlock(t, ModBlocks.SHATTER_TOTEM.get());
                    var totem = (com.mrgregles.bsp_core.totem.ShatterTotemBlockEntity) h.getBlockEntity(t);
                    totem.setOwner(new com.mrgregles.bsp_core.totem.TotemOwner(UUID.randomUUID(), "Victim"));
                    totem.setTier(1);
                    net.minecraft.server.level.ServerPlayer thief = MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
                    BlockPos abs = h.absolutePos(t);
                    thief.setPos(abs.getX() + 1.5, abs.getY(), abs.getZ() + 0.5);
                    totem.tryStartSteal(thief);
                    check(totem.getSteal().isPresent(), "the steal started");
                    LandingCheck c = start(h);
                    c.finishNow();
                    check(c.problems().containsKey(LandingCheck.Kind.STEAL_NEAR), "a steal near the landing refuses it: " + c.problems());
                    h.setBlock(t, Blocks.AIR);
                })
                .thenSucceed();
    }

    // ---- RL-A6d: landing kinds, range cap, the chunk margin, clear kinds, teammates' beacons

    /** RL-A6d, Q35, RL-16 S4: a landing overlapping the region refuses (OVERLAP); one reaching above the world refuses (OUT_OF_WORLD), one up to the top block does not. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 60)
    public static void relocation_a_landing_over_the_region_or_off_the_top_of_the_world_refuses(GameTestHelper h) {
        UUID owner = setup(h);
        net.minecraft.server.level.ServerLevel level = h.getLevel();
        BlockPos close = new BlockPos(4, 2, 2); // the landing would be x 3 to 5: over the region's x 1 to 3
        beacon(h, close, owner, "Too Close");
        BlockPos top = h.absolutePos(BEACON).atY(level.getMaxBuildHeight() - 2), under = top.below();
        BeaconLedger ledger = BeaconLedger.get(level.getServer());
        ledger.put(level.dimension(), top, "Sky", owner);
        ledger.put(level.dimension(), under, "Just Under", owner);
        h.startSequence()
                .thenWaitUntil(() -> check(CoreStructures.get(level, h.absolutePos(CORE)) != null, "the machine is walked"))
                .thenExecute(() -> {
                    try {
                        LandingCheck c = LandingChecks.start(level, h.absolutePos(CORE), at(h, close));
                        check(c.problems().containsKey(LandingCheck.Kind.OVERLAP), "a landing over the region refuses: " + c.problems());
                        c = start(h);
                        check(!c.problems().containsKey(LandingCheck.Kind.OVERLAP), "the beacon 6 blocks off does not overlap: " + c.problems());
                        c = LandingChecks.start(level, h.absolutePos(CORE), GlobalPos.of(level.dimension(), top));
                        check(c.landingBox().max().getY() == level.getMaxBuildHeight(), "this landing's top is one above the world: " + c.landingBox());
                        check(c.done() && c.problems().containsKey(LandingCheck.Kind.OUT_OF_WORLD), "part of the base above the world refuses: " + c.problems());
                        c = LandingChecks.start(level, h.absolutePos(CORE), GlobalPos.of(level.dimension(), under));
                        check(c.landingBox().max().getY() == level.getMaxBuildHeight() - 1 && !c.problems().containsKey(LandingCheck.Kind.OUT_OF_WORLD),
                                "a landing up to the top block is in the world: " + c.problems());
                    } finally {
                        ledger.remove(level.dimension(), h.absolutePos(close));
                        ledger.remove(level.dimension(), top);
                        ledger.remove(level.dimension(), under);
                    }
                })
                .thenSucceed();
    }

    /** RL-A6d, RL-8: a place with no beacon on the list refuses (NO_BEACON); so does a listed beacon whose block is gone, and its row goes. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 100)
    public static void relocation_a_beacon_off_the_list_or_gone_from_the_world_refuses(GameTestHelper h) {
        UUID owner = setup(h);
        net.minecraft.server.level.ServerLevel level = h.getLevel();
        BlockPos gone = new BlockPos(8, 2, 8);
        BeaconLedger ledger = BeaconLedger.get(level.getServer());
        LandingCheck[] c = new LandingCheck[1];
        h.startSequence()
                .thenWaitUntil(() -> check(CoreStructures.get(level, h.absolutePos(CORE)) != null, "the machine is walked"))
                .thenExecute(() -> {
                    c[0] = LandingChecks.start(level, h.absolutePos(CORE), at(h, gone));
                    check(c[0].done() && c[0].problems().containsKey(LandingCheck.Kind.NO_BEACON), "no beacon listed there: " + c[0].problems());
                    ledger.put(level.dimension(), h.absolutePos(gone), "Gone", owner); // listed, but no block stands there
                    c[0] = LandingChecks.start(level, h.absolutePos(CORE), at(h, gone));
                    check(!c[0].problems().containsKey(LandingCheck.Kind.NO_BEACON), "listed: the check goes on to look");
                })
                .thenWaitUntil(() -> check(c[0] != null && c[0].done(), "the check finishes"))
                .thenExecute(() -> {
                    try {
                        check(c[0].problems().containsKey(LandingCheck.Kind.NO_BEACON), "the beacon's block is gone: " + c[0].problems());
                        check(ledger.at(at(h, gone)) == null, "and it is taken off the list");
                    } finally {
                        ledger.remove(level.dimension(), h.absolutePos(gone));
                    }
                })
                .thenSucceed();
    }

    /** RL-A6d, Q44: an Anti Totem zone keeping teleports in out of the landing refuses it (ZONE); a zone with only another rule does not. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 100)
    public static void relocation_a_zone_keeping_teleports_out_refuses_the_landing(GameTestHelper h) {
        setup(h);
        net.minecraft.server.level.ServerLevel level = h.getLevel();
        var zones = com.mrgregles.bsp_core.zone.ZoneLedger.get(level.getServer());
        GlobalPos centre = at(h, BEACON);
        int[] reach = {1, 1, 1, 1, 2, 0}; // N S E W up down: exactly the landing
        h.startSequence()
                .thenWaitUntil(() -> check(CoreStructures.get(level, h.absolutePos(CORE)) != null, "the machine is walked"))
                .thenExecute(() -> {
                    try {
                        zones.put(centre, reach, Set.of(com.mrgregles.bsp_core.api.BspZones.TELEPORT_OUT, com.mrgregles.bsp_core.api.BspZones.SET_HOME));
                        LandingCheck c = start(h);
                        c.finishNow();
                        check(c.done() && !c.problems().containsKey(LandingCheck.Kind.ZONE), "a zone keeping only teleports out and homes is no problem: " + c.problems());
                        zones.put(centre, reach, Set.of(com.mrgregles.bsp_core.api.BspZones.TELEPORT_IN));
                        c = start(h);
                        c.finishNow();
                        check(c.done() && c.problems().get(LandingCheck.Kind.ZONE) != null && c.problems().get(LandingCheck.Kind.ZONE) == 27L,
                                "a zone keeping teleports in out refuses, every block of the landing in it: " + c.problems());
                    } finally {
                        zones.remove(centre);
                    }
                })
                .thenSucceed();
    }

    /** RL-A6d, Q35, Q70: the range stops at 5,000 however many Range Upgrades (10 bays would give 5,500). */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 100)
    public static void relocation_range_stops_at_the_cap(GameTestHelper h) {
        setup(h);
        for (int z = 3; z <= 12; z++) {
            bayWith(h, new BlockPos(2, 2, z), 0); // a line of bays from the core's south side: bays bank up
        }
        h.succeedWhen(() -> {
            var s = CoreStructures.get(h.getLevel(), h.absolutePos(CORE));
            check(s != null && s.bays(h.getLevel(), com.mrgregles.bsp_core.relocation.machine.UpgradeChipItem.Family.RANGE) == 10, "ten Range Upgrades joined");
            check(LandingCheck.range(h.getLevel(), s) == 5000, "500 + 10 x 500 is capped at 5,000: " + LandingCheck.range(h.getLevel(), s));
        });
    }

    /** Whether the chunk was ever made whole: loaded whole now, or saved whole. */
    private static boolean whole(net.minecraft.server.level.ServerLevel level, ChunkPos cp) {
        if (level.getChunkSource().getChunkNow(cp.x, cp.z) != null) {
            return true;
        }
        var saved = level.getChunkSource().chunkMap.read(cp).join();
        return saved.isPresent() && saved.get().getString("Status").endsWith("full");
    }

    /** RL-A9j: made land let go a moment ago and not saved yet is made land: the check looks again before it says otherwise. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void relocation_land_let_go_a_moment_ago_is_made_land(GameTestHelper h) {
        UUID owner = setup(h);
        var level = h.getLevel();
        BlockPos core = h.absolutePos(CORE);
        BeaconLedger ledger = BeaconLedger.get(level.getServer());
        LandingCheck[] c = new LandingCheck[1];
        var seq = h.startSequence().thenWaitUntil(() -> check(CoreStructures.get(level, core) != null, "the machine is walked"));
        for (int round = 1; round <= 6; round++) {
            ChunkPos mid = new ChunkPos((core.getX() >> 4) + 140_000 + round * 40, core.getZ() >> 4);
            BlockPos at = new BlockPos(mid.getMinBlockX() + 8, core.getY(), mid.getMinBlockZ() + 8);
            seq = seq.thenExecute(() -> {
                        for (int x = mid.x - 2; x <= mid.x + 2; x++) {
                            for (int z = mid.z - 2; z <= mid.z + 2; z++) {
                                level.getChunk(x, z);
                            }
                        }
                        ledger.put(level.dimension(), at, "Let Go", owner);
                    })
                    .thenIdle(round) // the chunks are let go; saving them takes a few ticks more
                    .thenExecute(() -> c[0] = LandingChecks.start(level, core, GlobalPos.of(level.dimension(), at)))
                    .thenWaitUntil(() -> check(c[0] != null && c[0].done(), "the check finishes"))
                    .thenExecute(() -> {
                        ledger.remove(level.dimension(), at);
                        check(!c[0].problems().containsKey(LandingCheck.Kind.UNGENERATED), "the land is made: " + c[0].problems());
                    });
        }
        seq.thenSucceed();
    }

    /**
     * RL-A6d, Q46, RL-16 S14: holding a landing never makes new land. A hold keeps the landing and the block round it, and its ticket
     * loads the ring of chunks round those whole too: every one of them must be made land already, or the landing is refused
     * (UNGENERATED). Nine chunks 2,000,000 blocks east are made; a landing at the middle one's west edge needs the column beyond.
     */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 300)
    public static void relocation_the_margin_round_the_landing_must_be_made_land_too(GameTestHelper h) {
        UUID owner = setup(h);
        net.minecraft.server.level.ServerLevel level = h.getLevel();
        BlockPos core = h.absolutePos(CORE);
        int k = (core.getX() >> 4) + 125_000, m = core.getZ() >> 4;
        for (int x = k - 1; x <= k + 1; x++) {
            for (int z = m - 1; z <= m + 1; z++) {
                level.getChunk(x, z); // made whole
            }
        }
        ChunkPos beyond = new ChunkPos(k - 2, m);
        check(!whole(level, beyond), "the column two chunks west was never made whole");
        BlockPos edge = new BlockPos(16 * k + 1, core.getY(), 16 * m + 8); // landing x 16k to 16k+2: its block round it is in chunk k-1, whose ring reaches k-2
        BlockPos middle = new BlockPos(16 * k + 8, core.getY(), 16 * m + 8); // landing, block round it and ring all in the nine made chunks
        BeaconLedger ledger = BeaconLedger.get(level.getServer());
        ledger.put(level.dimension(), edge, "Edge", owner);
        ledger.put(level.dimension(), middle, "Middle", owner);
        LandingCheck[] c = new LandingCheck[1];
        h.startSequence()
                .thenWaitUntil(() -> check(CoreStructures.get(level, core) != null, "the machine is walked"))
                .thenExecute(() -> c[0] = LandingChecks.start(level, core, GlobalPos.of(level.dimension(), edge)))
                .thenWaitUntil(() -> check(c[0] != null && c[0].done(), "the check finishes"))
                .thenExecute(() -> {
                    Long n = c[0].problems().get(LandingCheck.Kind.UNGENERATED);
                    check(n != null && n == 3, "the three chunks of the column beyond were never made: " + c[0].problems());
                    check(!whole(level, beyond), "and the check did not make them");
                    c[0] = LandingChecks.start(level, core, GlobalPos.of(level.dimension(), middle));
                })
                .thenWaitUntil(() -> check(c[0] != null && c[0].done(), "the second check finishes"))
                .thenExecute(() -> {
                    try {
                        check(!c[0].problems().containsKey(LandingCheck.Kind.UNGENERATED), "with all of it made, the land is there: " + c[0].problems());
                        check(!whole(level, beyond), "holding the middle landing made no new land");
                    } finally {
                        ledger.remove(level.dimension(), edge);
                        ledger.remove(level.dimension(), middle);
                    }
                })
                .thenSucceed();
    }

    /** RL-A6d, Q43: grass, water and lava at the landing count as clear (a placed block replaces them); stone does not. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 60)
    public static void relocation_grass_water_and_lava_at_the_landing_count_as_clear(GameTestHelper h) {
        setup(h);
        for (var s : new net.minecraft.world.level.block.state.BlockState[]{Blocks.GRASS.defaultBlockState(), Blocks.WATER.defaultBlockState(),
                Blocks.LAVA.defaultBlockState(), Blocks.SNOW.defaultBlockState(), Blocks.AIR.defaultBlockState()}) {
            check(LandingCheck.clear(s), s + " is clear");
        }
        check(!LandingCheck.clear(Blocks.STONE.defaultBlockState()) && !LandingCheck.clear(Blocks.OAK_PLANKS.defaultBlockState()), "stone and planks are not");
        BlockPos grass = new BlockPos(7, 2, 1), water = new BlockPos(9, 2, 3), lava = new BlockPos(7, 2, 3), stone = new BlockPos(9, 4, 1);
        h.startSequence()
                .thenWaitUntil(() -> check(CoreStructures.get(h.getLevel(), h.absolutePos(CORE)) != null, "the machine is walked"))
                .thenExecute(() -> {
                    try {
                        h.setBlock(grass, Blocks.GRASS);
                        h.setBlock(water, Blocks.WATER);
                        h.setBlock(lava, Blocks.LAVA);
                        LandingCheck c = start(h);
                        c.finishNow(); // in this tick, before the water and lava spread
                        check(c.done() && !blocks(c.problems()), "grass, water and lava are no obstacle: " + c.problems());
                        h.setBlock(stone, Blocks.STONE);
                        c = start(h);
                        c.finishNow();
                        check(c.done() && c.problems().get(LandingCheck.Kind.BLOCKED) != null && c.problems().get(LandingCheck.Kind.BLOCKED) == 1L,
                                "stone is: " + c.problems());
                    } finally {
                        for (BlockPos p : new BlockPos[]{grass, water, lava, stone}) {
                            h.setBlock(p, Blocks.AIR);
                        }
                    }
                })
                .thenSucceed();
    }

    /** RL-A6d, Q40, RL-16 S7: the core lists its team's beacons (a teammate's too, a stranger's not) and may land on a teammate's. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 100)
    public static void relocation_a_teammates_beacon_is_listed_and_may_be_landed_on(GameTestHelper h) {
        var lead = MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        var mate = MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        RelocationTestTeams.team(h, lead, mate);
        setup(h, lead.getUUID());
        BlockPos mates = new BlockPos(8, 2, 8), strangers = new BlockPos(14, 2, 8);
        beacon(h, mates, mate.getUUID(), "Mate's Camp");
        beacon(h, strangers, UUID.randomUUID(), "Not Ours");
        LandingCheck[] c = new LandingCheck[1];
        h.startSequence()
                .thenWaitUntil(() -> check(CoreStructures.get(h.getLevel(), h.absolutePos(CORE)) != null, "the machine is walked"))
                .thenExecute(() -> {
                    var names = LandingChecks.beacons(h.getLevel(), h.absolutePos(CORE)).stream().map(BeaconLedger.Beacon::name).toList();
                    check(names.contains("Hill Fort") && names.contains("Mate's Camp") && !names.contains("Not Ours"), "the team's beacons only: " + names);
                    c[0] = LandingChecks.start(h.getLevel(), h.absolutePos(CORE), at(h, mates));
                })
                .thenWaitUntil(() -> check(c[0] != null && c[0].done(), "the check finishes"))
                .thenExecute(() -> {
                    try {
                        check(!c[0].problems().containsKey(LandingCheck.Kind.NOT_TEAMS) && !blocks(c[0].problems()), "a teammate's beacon may be landed on: " + c[0].problems());
                    } finally {
                        BeaconLedger.get(h.getLevel().getServer()).remove(h.getLevel().dimension(), h.absolutePos(mates));
                        BeaconLedger.get(h.getLevel().getServer()).remove(h.getLevel().dimension(), h.absolutePos(strangers));
                        RelocationTestTeams.disband(lead);
                    }
                })
                .thenSucceed();
    }

    /** RL-A6d, Q41, Q58: a beacon in a world totems may not stand in is not listed and refuses (WRONG_WORLD); so does a world that does not exist (own batch: changes the allowed worlds). */
    @GameTest(template = EMPTY, batch = "relocation_wrong_world", timeoutTicks = 100)
    public static void relocation_a_beacon_in_a_world_without_totems_is_not_listed_and_refuses(GameTestHelper h) {
        UUID owner = setup(h);
        net.minecraft.server.level.ServerLevel level = h.getLevel();
        check(level.getServer().getLevel(Level.END) != null, "the End is loaded");
        BlockPos p = h.absolutePos(BEACON);
        BeaconLedger ledger = BeaconLedger.get(level.getServer());
        ledger.put(Level.END, p, "End Fort", owner);
        GlobalPos end = GlobalPos.of(Level.END, p);
        GlobalPos nowhere = GlobalPos.of(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION,
                new net.minecraft.resources.ResourceLocation(BSPCore.MODID, "nowhere")), p);
        h.startSequence()
                .thenWaitUntil(() -> check(CoreStructures.get(level, h.absolutePos(CORE)) != null, "the machine is walked"))
                .thenExecute(() -> {
                    var allowed = com.mrgregles.bsp_core.BSPConfig.ALLOWED_DIMENSIONS.get();
                    try {
                        check(LandingChecks.start(level, h.absolutePos(CORE), nowhere).problems().containsKey(LandingCheck.Kind.WRONG_WORLD), "a world that does not exist");
                        com.mrgregles.bsp_core.BSPConfig.ALLOWED_DIMENSIONS.set(java.util.List.of("minecraft:overworld", "minecraft:the_nether", "minecraft:the_end"));
                        check(LandingChecks.beacons(level, h.absolutePos(CORE)).stream().anyMatch(b -> b.name().equals("End Fort")), "with totems allowed in the End its beacon is listed");
                        check(!LandingChecks.start(level, h.absolutePos(CORE), end).problems().containsKey(LandingCheck.Kind.WRONG_WORLD), "and may be checked");
                        com.mrgregles.bsp_core.BSPConfig.ALLOWED_DIMENSIONS.set(java.util.List.of("minecraft:overworld", "minecraft:the_nether"));
                        check(LandingChecks.beacons(level, h.absolutePos(CORE)).stream().noneMatch(b -> b.name().equals("End Fort")), "without, it is not listed");
                        LandingCheck c = LandingChecks.start(level, h.absolutePos(CORE), end);
                        check(c.done() && c.problems().containsKey(LandingCheck.Kind.WRONG_WORLD), "and landing there refuses: " + c.problems());
                    } finally {
                        com.mrgregles.bsp_core.BSPConfig.ALLOWED_DIMENSIONS.set(allowed);
                        ledger.remove(Level.END, p);
                    }
                })
                .thenSucceed();
    }

    // ---- RL-A6e: a teammate's claim, no claims system, foreign totems near, range settings

    /** RL-A6e, RL-14, Q59: a teammate's claim never refuses a landing (and counts as the team's own); with no claims system nothing is refused. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 40)
    public static void relocation_a_teammates_claim_never_refuses_and_no_claims_system_refuses_nothing(GameTestHelper h) {
        var lead = MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        var mate = MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        BlockPos b = h.absolutePos(BEACON);
        var box = com.mrgregles.bsp_core.relocation.Box.of(h.getLevel().dimension(), b.offset(-1, 0, -1), b.offset(1, 2, 1));
        var server = h.getLevel().getServer();
        RelocationTestTeams.team(h, lead, mate);
        var before = com.mrgregles.bsp_core.relocation.landing.LandingClaims.get();
        try {
            var mates = java.util.List.of(new com.mrgregles.bsp_core.relocation.landing.LandingClaims.Claim(mate.getUUID(), b.offset(-5, -5, -5), b.offset(5, 5, 5)));
            var a = com.mrgregles.bsp_core.relocation.landing.LandingClaims.judge(server, box, lead.getUUID(), mates, false);
            check(a.otherClaims() == 0 && Boolean.TRUE.equals(a.insideOwn()), "a teammate's claim is the team's own: " + a);
            var strangers = java.util.List.of(new com.mrgregles.bsp_core.relocation.landing.LandingClaims.Claim(UUID.randomUUID(), b.offset(-5, -5, -5), b.offset(5, 5, 5)));
            check(com.mrgregles.bsp_core.relocation.landing.LandingClaims.judge(server, box, lead.getUUID(), strangers, false).otherClaims() == 1, "a stranger's claim counts");
            com.mrgregles.bsp_core.relocation.landing.LandingClaims.set(null); // no Region Guard
            check(com.mrgregles.bsp_core.relocation.landing.LandingClaims.check(h.getLevel(), box, lead.getUUID())
                    .equals(com.mrgregles.bsp_core.relocation.landing.LandingClaims.Answer.NONE), "without a claims system the answer is none");
        } finally {
            com.mrgregles.bsp_core.relocation.landing.LandingClaims.set(before);
            RelocationTestTeams.disband(lead);
        }
        h.succeed();
    }

    /** RL-A6e, Q44: only another team's totem within 48 blocks of the landing refuses it: the owner's and a teammate's do not, nor one at 49. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 40)
    public static void relocation_only_another_teams_totem_within_48_refuses_the_landing(GameTestHelper h) {
        var lead = MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        var mate = MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        RelocationTestTeams.team(h, lead, mate);
        setup(h, lead.getUUID());
        TotemLedger ledger = TotemLedger.get(h.getLevel().getServer());
        // the landing is x 7 to 9, y 2 to 4, z 1 to 3: these stand straight south of its far edge
        GlobalPos own = at(h, new BlockPos(8, 3, 33)), mates = at(h, new BlockPos(8, 3, 34)), at49 = at(h, new BlockPos(8, 3, 3 + 49)), at48 = at(h, new BlockPos(8, 3, 3 + 48));
        java.util.function.LongSupplier near = () -> {
            LandingCheck c = start(h);
            c.finishNow(); // in this tick: no other test's totem comes or goes meanwhile
            check(c.done(), "the check ran");
            return c.problems().getOrDefault(LandingCheck.Kind.TOTEM_NEAR, 0L);
        };
        try {
            long base = near.getAsLong(); // whatever stands near from tests beside this one
            ledger.recordPlaced(lead.getUUID(), own);
            ledger.recordPlaced(mate.getUUID(), mates);
            ledger.recordPlaced(UUID.randomUUID(), at49);
            check(near.getAsLong() == base, "the owner's totem 30 blocks off, a teammate's 31 off and a stranger's 49 off are no problem");
            ledger.recordPlaced(UUID.randomUUID(), at48);
            check(near.getAsLong() == base + 1, "a stranger's totem 48 blocks off refuses the landing");
        } finally {
            for (GlobalPos g : new GlobalPos[]{own, mates, at49, at48}) {
                ledger.recordRemoved(g);
            }
            BeaconLedger.get(h.getLevel().getServer()).remove(h.getLevel().dimension(), h.absolutePos(BEACON));
            RelocationTestTeams.disband(lead);
        }
        h.succeed();
    }

    /** BSP-Mobile request M-R1: a totem aboard a construct keeps the landing's distance from where the construct is, not from its own block. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 40)
    public static void relocation_a_totem_aboard_a_construct_refuses_a_landing_near_the_construct(GameTestHelper h) {
        var lead = MockPlayers.serverPlayer(h, net.minecraft.world.level.GameType.SURVIVAL);
        setup(h, lead.getUUID());
        TotemLedger ledger = TotemLedger.get(h.getLevel().getServer());
        BlockPos aboard = new BlockPos(8, 3, 33); // 30 blocks from the landing
        java.util.function.LongSupplier near = () -> {
            LandingCheck c = start(h);
            c.finishNow();
            check(c.done(), "the check ran");
            return c.problems().getOrDefault(LandingCheck.Kind.TOTEM_NEAR, 0L);
        };
        try (StandInConstruct construct = StandInConstruct.of(h, aboard, aboard, new BlockPos(0, 0, 500))) {
            long base = near.getAsLong();
            ledger.recordPlaced(UUID.randomUUID(), at(h, aboard));
            check(near.getAsLong() == base, "a construct 530 blocks off is no problem, though its blocks' own place is 30 off");
            construct.fly(new BlockPos(0, 0, 18));
            check(near.getAsLong() == base + 1, "one 48 blocks off refuses the landing");
            construct.fly(new BlockPos(0, 0, 19));
            check(near.getAsLong() == base, "one 49 blocks off does not");
        } finally {
            ledger.recordRemoved(at(h, aboard));
            BeaconLedger.get(h.getLevel().getServer()).remove(h.getLevel().dimension(), h.absolutePos(BEACON));
        }
        h.succeed();
    }

    /** RL-A6e, Q74: the rangePerUpgrade and rangeCap settings reach the range (200 a bay, capped at 900: two bays give 900, not 1,100). */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 100)
    public static void relocation_range_settings_reach_the_range(GameTestHelper h) {
        setup(h);
        bayWith(h, new BlockPos(1, 2, 2), 0);
        bayWith(h, new BlockPos(3, 2, 2), 0);
        h.startSequence()
                .thenWaitUntil(() -> {
                    var s = CoreStructures.get(h.getLevel(), h.absolutePos(CORE));
                    check(s != null && s.bays(h.getLevel(), com.mrgregles.bsp_core.relocation.machine.UpgradeChipItem.Family.RANGE) == 2, "two Range Upgrades joined");
                })
                .thenExecute(() -> {
                    var s = CoreStructures.get(h.getLevel(), h.absolutePos(CORE));
                    int per = com.mrgregles.bsp_core.BSPConfig.RELOCATION_RANGE_PER_UPGRADE.get(), cap = com.mrgregles.bsp_core.BSPConfig.RELOCATION_RANGE_CAP.get();
                    try {
                        com.mrgregles.bsp_core.BSPConfig.RELOCATION_RANGE_PER_UPGRADE.set(200);
                        check(LandingCheck.range(h.getLevel(), s) == 900, "500 + 2 x 200: " + LandingCheck.range(h.getLevel(), s));
                        com.mrgregles.bsp_core.BSPConfig.RELOCATION_RANGE_PER_UPGRADE.set(300);
                        com.mrgregles.bsp_core.BSPConfig.RELOCATION_RANGE_CAP.set(900);
                        check(LandingCheck.range(h.getLevel(), s) == 900, "500 + 2 x 300 capped at 900: " + LandingCheck.range(h.getLevel(), s));
                    } finally {
                        com.mrgregles.bsp_core.BSPConfig.RELOCATION_RANGE_PER_UPGRADE.set(per);
                        com.mrgregles.bsp_core.BSPConfig.RELOCATION_RANGE_CAP.set(cap);
                    }
                    BeaconLedger.get(h.getLevel().getServer()).remove(h.getLevel().dimension(), h.absolutePos(BEACON));
                })
                .thenSucceed();
    }

    /** RL-A9g: what nothing can break stays where it is, the Overwrite Upgrade or not. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public static void relocation_overwrite_never_replaces_what_nothing_can_break(GameTestHelper h) {
        setup(h);
        bayWith(h, new BlockPos(2, 2, 3), 1);
        h.setBlock(new BlockPos(9, 2, 1), Blocks.BEDROCK);
        h.setBlock(new BlockPos(9, 3, 1), Blocks.BARRIER);
        h.setBlock(new BlockPos(9, 4, 1), Blocks.OBSIDIAN); // hard, but it breaks
        LandingCheck[] c = new LandingCheck[1];
        h.startSequence()
                .thenWaitUntil(() -> check(CoreStructures.get(h.getLevel(), h.absolutePos(CORE)) != null, "the machine is walked"))
                .thenExecute(() -> c[0] = start(h))
                .thenWaitUntil(() -> check(c[0] != null && c[0].done(), "the check finishes"))
                .thenExecute(() -> {
                    h.setBlock(new BlockPos(9, 2, 1), Blocks.AIR);
                    h.setBlock(new BlockPos(9, 3, 1), Blocks.AIR);
                    check(c[0].overwrite() && java.util.Objects.equals(c[0].problems().get(LandingCheck.Kind.OVERWRITE_REFUSED), 2L),
                            "the bedrock and the barrier refuse, the obsidian does not: " + c[0].problems());
                })
                .thenSucceed();
    }

    /** RL-A9g: no part of a base lands past the world border; right up to it, it may. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 60)
    public static void relocation_a_landing_past_the_world_border_refuses(GameTestHelper h) {
        setup(h);
        var border = h.getLevel().getWorldBorder();
        double x = border.getCenterX(), z = border.getCenterZ(), size = border.getSize();
        int edge = h.absolutePos(new BlockPos(9, 2, 1)).getX(); // the landing's last column
        try {
            border.setSize(100_000);
            border.setCenter(edge - 50_000, h.absolutePos(CORE).getZ());
            check(start(h).problems().containsKey(LandingCheck.Kind.BORDER), "the last column past the border refuses");
            border.setCenter(edge + 1 - 50_000, h.absolutePos(CORE).getZ());
            check(!start(h).problems().containsKey(LandingCheck.Kind.BORDER), "up to the border it may land");
        } finally {
            border.setCenter(x, z);
            border.setSize(size);
        }
        h.succeed();
    }

    /** RL-A9g, Q-C: a zone that keeps a block out keeps a base with that block from landing in it, as it keeps players from placing it. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 100)
    public static void relocation_a_zone_keeping_a_block_out_keeps_the_base_out(GameTestHelper h) {
        setup(h);
        net.minecraft.server.level.ServerLevel level = h.getLevel();
        var zones = com.mrgregles.bsp_core.zone.ZoneLedger.get(level.getServer());
        var ledger = TotemLedger.get(level.getServer());
        GlobalPos centre = at(h, BEACON), totem = at(h, new BlockPos(1, 4, 1));
        int[] reach = {1, 1, 1, 1, 2, 0};
        h.startSequence()
                .thenWaitUntil(() -> check(CoreStructures.get(level, h.absolutePos(CORE)) != null, "the machine is walked"))
                .thenExecute(() -> {
                    try {
                        zones.put(centre, reach, Set.of("relocation_core"));
                        LandingCheck c = start(h);
                        c.finishNow();
                        check(java.util.Objects.equals(c.problems().get(LandingCheck.Kind.ZONE), 2L), "the core's two halves may not land there: " + c.problems());
                        zones.put(centre, reach, Set.of(com.mrgregles.bsp_core.api.BspZones.TOTEM_PLACE));
                        c = start(h);
                        c.finishNow();
                        check(!c.problems().containsKey(LandingCheck.Kind.ZONE), "no totem in the base: a zone keeping totems out is no problem: " + c.problems());
                        level.setBlock(totem.pos(), ModBlocks.SHATTER_TOTEM.get().defaultBlockState(), 2);
                        c = start(h);
                        c.finishNow();
                        check(java.util.Objects.equals(c.problems().get(LandingCheck.Kind.ZONE), 1L), "with a totem in it the base may not land there: " + c.problems());
                    } finally {
                        zones.remove(centre);
                        level.setBlock(totem.pos(), Blocks.AIR.defaultBlockState(), 2);
                        ledger.recordRemoved(totem);
                    }
                })
                .thenSucceed();
    }
}
