package com.mrgregles.bsp_core.gametest;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.relocation.Backups;
import com.mrgregles.bsp_core.relocation.BlockMover;
import com.mrgregles.bsp_core.relocation.Box;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/**
 * GameTests for who and what goes with a base (RL-10, Q47, Q48): a mob and an item frame go and a dropped item stays; the Allegiance
 * Filter lets the owner, a pet they tamed and things through, holds strangers and wild animals back, and gives those left behind Slow
 * Falling. Mock players are not in the world's entity lists, so the filter is tested on them directly and on mobs through a real move.
 */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class RelocationEntityGameTests {
    private static final String EMPTY = "empty";
    private static final String BATCH = "relocation_entities";
    private static final Vec3i EAST = new Vec3i(10, 0, 0);

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new GameTestAssertException(what);
        }
    }

    private static Box box(GameTestHelper h) {
        return Box.of(h.getLevel().dimension(), h.absolutePos(new BlockPos(2, 2, 2)), h.absolutePos(new BlockPos(4, 4, 4)));
    }

    private static <T extends net.minecraft.world.entity.Entity> long count(GameTestHelper h, Class<T> type, BlockPos relMin, BlockPos relMax) {
        return h.getLevel().getEntitiesOfClass(type, new net.minecraft.world.phys.AABB(h.absolutePos(relMin), h.absolutePos(relMax).offset(1, 1, 1))).size();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_a_mob_and_a_frame_go_a_dropped_item_stays(GameTestHelper h) {
        h.setBlock(new BlockPos(3, 3, 4), Blocks.STONE);
        ItemFrame frame = new ItemFrame(h.getLevel(), h.absolutePos(new BlockPos(3, 3, 3)), Direction.NORTH); // hangs on the stone
        frame.setItem(new ItemStack(Items.DIAMOND));
        h.getLevel().addFreshEntity(frame);
        Pig pig = h.spawn(EntityType.PIG, new BlockPos(2, 2, 2));
        pig.setNoAi(true);
        ItemEntity drop = new ItemEntity(h.getLevel(), h.absolutePos(new BlockPos(4, 2, 2)).getX() + .5, h.absolutePos(new BlockPos(4, 2, 2)).getY() + .1,
                h.absolutePos(new BlockPos(4, 2, 2)).getZ() + .5, new ItemStack(Items.APPLE));
        drop.setNoGravity(true);
        h.getLevel().addFreshEntity(drop);
        BlockMover m = BlockMover.start(h.getLevel(), box(h), EAST, 64, "gametest", null);
        h.startSequence()
                .thenWaitUntil(() -> check(m.finished() && m.phase() == BlockMover.Phase.DONE, "the move finished"))
                .thenExecute(() -> {
                    check(count(h, Pig.class, new BlockPos(12, 1, 1), new BlockPos(15, 5, 5)) == 1, "the pig went");
                    check(count(h, ItemFrame.class, new BlockPos(12, 1, 1), new BlockPos(15, 5, 5)) == 1, "the frame went with its stone");
                    check(drop.isAlive() && box(h).aabb().inflate(1).contains(drop.position()), "the dropped apple stayed");
                    h.getLevel().getEntitiesOfClass(ItemFrame.class, box(h).offset(EAST).aabb().inflate(2)).forEach(e -> e.discard());
                    h.getLevel().getEntitiesOfClass(Pig.class, box(h).offset(EAST).aabb().inflate(2)).forEach(e -> e.discard());
                    drop.discard();
                    Backups.forget(h.getLevel().getServer(), m.id);
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 40)
    public static void relocation_the_allegiance_filter_says_who_goes(GameTestHelper h) {
        var owner = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        var stranger = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        var server = h.getLevel().getServer();
        Wolf pet = h.spawn(EntityType.WOLF, new BlockPos(2, 2, 2));
        pet.setTame(true);
        pet.setOwnerUUID(owner.getUUID());
        Cow wild = h.spawn(EntityType.COW, new BlockPos(3, 2, 2));
        ArmorStand stand = h.spawn(EntityType.ARMOR_STAND, new BlockPos(4, 2, 2));
        check(BlockMover.allowedBy(server, owner.getUUID(), owner), "the owner goes");
        check(!BlockMover.allowedBy(server, owner.getUUID(), stranger), "a stranger stays");
        check(BlockMover.allowedBy(server, owner.getUUID(), pet), "the owner's pet goes");
        check(!BlockMover.allowedBy(server, owner.getUUID(), wild), "a wild cow stays");
        check(BlockMover.allowedBy(server, owner.getUUID(), stand), "an armour stand is a thing: it goes");
        BlockMover.leaveBehind(stranger);
        check(stranger.hasEffect(MobEffects.SLOW_FALLING) && stranger.getEffect(MobEffects.SLOW_FALLING).getDuration() == 200,
                "someone left behind floats down for 10 seconds");
        pet.discard();
        wild.discard();
        stand.discard();
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_with_the_filter_the_pet_goes_and_the_wild_pig_stays(GameTestHelper h) {
        UUID owner = UUID.randomUUID();
        Wolf pet = h.spawn(EntityType.WOLF, new BlockPos(2, 2, 2));
        pet.setTame(true);
        pet.setOwnerUUID(owner);
        pet.setNoAi(true);
        Pig pig = h.spawn(EntityType.PIG, new BlockPos(4, 2, 4));
        pig.setNoAi(true);
        BlockMover m = BlockMover.start(h.getLevel(), box(h), h.getLevel(), EAST, null, owner, 64, "gametest", null);
        h.startSequence()
                .thenWaitUntil(() -> check(m.finished() && m.phase() == BlockMover.Phase.DONE, "the move finished"))
                .thenExecute(() -> {
                    check(count(h, Wolf.class, new BlockPos(12, 1, 1), new BlockPos(15, 5, 5)) == 1, "the pet went");
                    check(count(h, Pig.class, new BlockPos(12, 1, 1), new BlockPos(15, 5, 5)) == 0, "the wild pig did not");
                    check(pig.isAlive() && pig.hasEffect(MobEffects.SLOW_FALLING), "it stayed and floats down");
                    h.getLevel().getEntitiesOfClass(Wolf.class, box(h).offset(EAST).aabb().inflate(2)).forEach(e -> e.discard());
                    pig.discard();
                    Backups.forget(h.getLevel().getServer(), m.id);
                })
                .thenSucceed();
    }

    // ---- RL-A9f: what lives on between the lift and the entities' move; between worlds

    /**
     * RL-A9f (review A1.2): a jump at its usual pace takes its machines out ticks before its mobs. A fisherman with no trade yet keeps
     * the barrel it works at (and the claim on it), a frame and a painting hung on a chest and a barrel hang there still, and what
     * stood on a barrel stands on it at the landing. 4 positions a tick: over 100 ticks between the two, when a frame looks for its wall.
     */
    @GameTest(template = EMPTY, batch = "relocation_gap", timeoutTicks = 1200)
    public static void relocation_mobs_and_frames_wait_while_the_blocks_are_lifted(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        for (int x = 0; x <= 23; x++) {
            for (int z = 0; z <= 23; z++) {
                h.setBlock(new BlockPos(x, 9, z), Blocks.BARRIER);
            }
        }
        Box base = Box.of(level.dimension(), h.absolutePos(new BlockPos(1, 1, 1)), h.absolutePos(new BlockPos(9, 6, 9)));
        ExactMoves.Plan p = ExactMoves.plan(level, base, new Vec3i(12, 0, 0));
        for (int x = 1; x <= 9; x++) {
            for (int z = 1; z <= 9; z++) {
                h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
            }
        }
        BlockPos barrel = new BlockPos(3, 2, 3), chest = new BlockPos(6, 2, 6), stool = new BlockPos(7, 2, 3);
        h.setBlock(barrel, Blocks.BARREL);
        h.setBlock(chest, Blocks.CHEST);
        h.setBlock(stool, Blocks.BARREL);
        ItemFrame frame = new ItemFrame(level, h.absolutePos(chest.north()), Direction.NORTH);
        frame.setItem(new ItemStack(Items.DIAMOND));
        level.addFreshEntity(frame);
        ArmorStand stand = h.spawn(EntityType.ARMOR_STAND, stool.above());
        for (BlockPos q : BlockPos.betweenClosed(new BlockPos(2, 2, 4), new BlockPos(4, 3, 6))) { // a room, so it does not walk off before the move
            if (q.getX() != 3 || q.getZ() != 5) {
                h.setBlock(q.immutable(), Blocks.GLASS);
            }
        }
        var villager = h.spawn(EntityType.VILLAGER, new BlockPos(3, 2, 5));
        BlockPos at = h.absolutePos(barrel);
        h.runAtTickTime(1, () -> {
            villager.setVillagerData(villager.getVillagerData().setProfession(net.minecraft.world.entity.npc.VillagerProfession.FISHERMAN));
            villager.getBrain().setMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.JOB_SITE, net.minecraft.core.GlobalPos.of(level.dimension(), at));
            villager.refreshBrain(level); // else it still has the goals of a villager with no work, which forgets a workstation
            level.getPoiManager().take(t -> true, (t, q) -> q.equals(at), at, 1);
        });
        ExactMoves.moveAndRestore(h, p, 5, null, 4, m -> {
            check(villager.isAlive() && villager.getVillagerData().getProfession() == net.minecraft.world.entity.npc.VillagerProfession.FISHERMAN,
                    "the fisherman keeps its work: " + villager.getVillagerData().getProfession() + ", standing at " + h.relativePos(villager.blockPosition())
                            + ", workstation " + villager.getBrain().getMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.JOB_SITE) + " from " + at);
            check(villager.getBrain().getMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.JOB_SITE)
                    .map(g -> g.pos().equals(at.offset(12, 0, 0))).orElse(false), "at the barrel where it landed");
            check(frame.isAlive() && frame.getPos().equals(h.absolutePos(chest.north()).offset(12, 0, 0)), "the frame hangs on its chest");
            check(Math.abs(stand.getY() - h.absolutePos(stool.above()).getY()) < 1e-6, "the stand stands on its barrel: " + stand.getY());
        });
    }

    /** RL-A9f (review A1.2): a player who sank into the hole a lifted barrel left is put back on top of it, not left inside. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 20)
    public static void relocation_a_player_is_not_left_inside_a_landed_block(GameTestHelper h) {
        var p = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        BlockPos barrel = h.absolutePos(new BlockPos(3, 2, 3));
        h.setBlock(new BlockPos(3, 2, 3), Blocks.BARREL);
        net.minecraft.world.phys.Vec3 top = net.minecraft.world.phys.Vec3.atBottomCenterOf(barrel.above());
        p.setPos(top.x, top.y - 1, top.z); // inside
        check(BlockMover.unstick(p, h.getLevel(), top) && p.position().distanceTo(top) < 1e-6, "on top of the barrel: " + p.position());
        p.setPos(top.x + 2, top.y, top.z);
        check(!BlockMover.unstick(p, h.getLevel(), top), "a player with room stays where they are");
        h.setBlock(new BlockPos(3, 2, 3), Blocks.AIR);
        h.succeed();
    }

    /**
     * RL-A9f (review A1.8): a landing in another world may cover the same coordinates as the old place: a frame and a painting are moved
     * once, and hang where their block stands.
     */
    @GameTest(template = EMPTY, batch = "relocation_overlap_worlds", timeoutTicks = 600)
    public static void relocation_frames_move_once_to_overlapping_coordinates_in_another_world(GameTestHelper h) {
        ServerLevel level = h.getLevel(), nether = level.getServer().getLevel(net.minecraft.world.level.Level.NETHER);
        BlockPos o = new BlockPos(h.absolutePos(BlockPos.ZERO).getX(), 200, h.absolutePos(BlockPos.ZERO).getZ());
        ExactMoves.Plan p = ExactMoves.plan(level, Box.of(level.dimension(), o, o.offset(6, 5, 6)), nether, new Vec3i(2, 0, 0), null);
        for (BlockPos q : BlockPos.betweenClosed(o.offset(0, 0, 3), o.offset(6, 3, 3))) {
            level.setBlock(q, Blocks.STONE.defaultBlockState(), 2);
        }
        ItemFrame frame = new ItemFrame(level, o.offset(1, 2, 2), Direction.NORTH);
        frame.setItem(new ItemStack(Items.DIAMOND));
        level.addFreshEntity(frame);
        ItemFrame south = new ItemFrame(level, o.offset(5, 2, 4), Direction.SOUTH);
        south.setItem(new ItemStack(Items.EMERALD));
        level.addFreshEntity(south);
        ExactMoves.moveAndRestore(h, p, 5, null, 0, m -> {
            for (ItemFrame f : new ItemFrame[]{frame, south}) {
                check(nether.getEntity(f.getUUID()) instanceof ItemFrame there && there.getPos().equals(f.getPos().offset(2, 0, 0)) && there.survives(),
                        "the frame hangs 2 east of where it hung: " + nether.getEntity(f.getUUID()));
            }
        }, () -> {
            for (BlockPos q : BlockPos.betweenClosed(o.offset(-1, -1, -1), o.offset(9, 6, 7))) {
                level.setBlock(q, Blocks.AIR.defaultBlockState(), 2 | 16);
                nether.setBlock(q, Blocks.AIR.defaultBlockState(), 2 | 16);
            }
            for (ItemFrame f : new ItemFrame[]{frame, south}) {
                if (level.getEntity(f.getUUID()) != null) {
                    level.getEntity(f.getUUID()).discard();
                }
            }
        });
    }

    // ---- RL-A6d: the filter and teams, a refused rider, what stays

    /** RL-A6d, Q48, RL-10: the Allegiance Filter lets teammates and their pets go; villagers and pets of players outside the team stay. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 40)
    public static void relocation_the_filter_lets_teammates_and_their_pets_go(GameTestHelper h) {
        var owner = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        var mate = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        var stranger = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        var server = h.getLevel().getServer();
        Wolf matesPet = h.spawn(EntityType.WOLF, new BlockPos(2, 2, 2));
        matesPet.setTame(true);
        matesPet.setOwnerUUID(mate.getUUID());
        Wolf strangersPet = h.spawn(EntityType.WOLF, new BlockPos(3, 2, 2));
        strangersPet.setTame(true);
        strangersPet.setOwnerUUID(stranger.getUUID());
        var villager = h.spawn(EntityType.VILLAGER, new BlockPos(4, 2, 2));
        RelocationTestTeams.team(h, owner, mate);
        try {
            check(BlockMover.allowedBy(server, owner.getUUID(), mate), "a teammate goes");
            check(BlockMover.allowedBy(server, owner.getUUID(), matesPet), "a teammate's pet goes");
            check(!BlockMover.allowedBy(server, owner.getUUID(), strangersPet), "the pet of a player outside the team stays");
            check(!BlockMover.allowedBy(server, owner.getUUID(), villager), "a villager stays");
            check(!BlockMover.allowedBy(server, owner.getUUID(), stranger), "a player outside the team stays");
        } finally {
            RelocationTestTeams.disband(owner);
            matesPet.discard();
            strangersPet.discard();
            villager.discard();
        }
        h.succeed();
    }

    /** RL-A6d, Q48: a rider the filter refuses (a villager on the owner's horse) is put off: the horse goes, the rider stays and floats down. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_a_refused_rider_is_put_off_the_teams_horse(GameTestHelper h) {
        UUID owner = UUID.randomUUID();
        var horse = h.spawn(EntityType.HORSE, new BlockPos(3, 2, 3));
        horse.setNoAi(true);
        horse.setTamed(true);
        horse.setOwnerUUID(owner);
        var villager = h.spawn(EntityType.VILLAGER, new BlockPos(3, 2, 3));
        villager.setNoAi(true);
        check(villager.startRiding(horse, true) && villager.getVehicle() == horse, "the villager rides the horse");
        BlockMover m = BlockMover.start(h.getLevel(), box(h), h.getLevel(), EAST, null, owner, 64, "gametest", null);
        h.startSequence()
                .thenWaitUntil(() -> check(m.finished() && m.phase() == BlockMover.Phase.DONE, "the move finished"))
                .thenExecute(() -> {
                    try {
                        check(count(h, net.minecraft.world.entity.animal.horse.Horse.class, new BlockPos(12, 1, 1), new BlockPos(15, 5, 5)) == 1, "the horse went");
                        check(count(h, net.minecraft.world.entity.npc.Villager.class, new BlockPos(12, 1, 1), new BlockPos(15, 5, 5)) == 0, "its rider did not");
                        check(villager.isAlive() && !villager.isPassenger() && !horse.isVehicle(), "the rider was put off");
                        check(villager.hasEffect(MobEffects.SLOW_FALLING), "and floats down");
                    } finally {
                        horse.discard();
                        villager.discard();
                        Backups.forget(h.getLevel().getServer(), m.id);
                    }
                })
                .thenSucceed();
    }

    /** RL-A6d, Q47: experience orbs and arrows stay at the old place (a pig beside them goes). */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_experience_orbs_and_arrows_stay(GameTestHelper h) {
        BlockPos o = h.absolutePos(new BlockPos(2, 3, 2)), a = h.absolutePos(new BlockPos(4, 3, 4));
        var orb = new net.minecraft.world.entity.ExperienceOrb(h.getLevel(), o.getX() + .5, o.getY() + .2, o.getZ() + .5, 7);
        orb.setNoGravity(true);
        orb.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
        h.getLevel().addFreshEntity(orb);
        var arrow = new net.minecraft.world.entity.projectile.Arrow(h.getLevel(), a.getX() + .5, a.getY() + .2, a.getZ() + .5);
        arrow.setNoGravity(true);
        arrow.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
        h.getLevel().addFreshEntity(arrow);
        Pig pig = h.spawn(EntityType.PIG, new BlockPos(3, 2, 3));
        pig.setNoAi(true);
        BlockMover m = BlockMover.start(h.getLevel(), box(h), EAST, 64, "gametest", null);
        h.startSequence()
                .thenWaitUntil(() -> check(m.finished() && m.phase() == BlockMover.Phase.DONE, "the move finished"))
                .thenExecute(() -> {
                    try {
                        check(count(h, Pig.class, new BlockPos(12, 1, 1), new BlockPos(15, 5, 5)) == 1, "the pig went");
                        check(orb.isAlive() && box(h).aabb().contains(orb.position()), "the experience orb stayed: " + orb.position());
                        check(arrow.isAlive() && box(h).aabb().contains(arrow.position()), "the arrow stayed: " + arrow.position());
                        check(count(h, net.minecraft.world.entity.ExperienceOrb.class, new BlockPos(12, 1, 1), new BlockPos(15, 5, 5)) == 0
                                && count(h, net.minecraft.world.entity.projectile.Arrow.class, new BlockPos(12, 1, 1), new BlockPos(15, 5, 5)) == 0, "none at the new place");
                    } finally {
                        orb.discard();
                        arrow.discard();
                        h.getLevel().getEntitiesOfClass(Pig.class, box(h).offset(EAST).aabb().inflate(2)).forEach(e -> e.discard());
                        Backups.forget(h.getLevel().getServer(), m.id);
                    }
                })
                .thenSucceed();
    }
}
