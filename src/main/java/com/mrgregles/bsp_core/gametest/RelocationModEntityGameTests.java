package com.mrgregles.bsp_core.gametest;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.gametest.RiftPipeGameTests.R;
import com.mrgregles.bsp_core.relocation.Box;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import javax.annotation.Nullable;

/**
 * RL-A9k (gap G2): the pack mods' entities that stand for a block or a build go with the base and come back with it, each itself:
 * Create's glue and a taken seat, a Botania spark, a PneumaticCraft frame ({@code -PwithPipes}), and a Mekanism balloon, a taken Quark
 * stool and a parked aircraft ({@code -PwithMore}); else skipped. Both places walled.
 */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class RelocationModEntityGameTests {
    private static final String EMPTY = "empty";
    private static final String BATCH = "relocation_mod_entities";
    private static final Vec3i EAST = new Vec3i(12, 0, 0);
    private static final BlockPos CHEST = new BlockPos(7, 2, 3);

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new GameTestAssertException(what);
        }
    }

    private static ExactMoves.Plan plan(GameTestHelper h) {
        for (int x = 0; x <= 23; x++) {
            for (int z = 0; z <= 23; z++) {
                h.setBlock(new BlockPos(x, 9, z), Blocks.BARRIER);
            }
        }
        Box base = Box.of(h.getLevel().dimension(), h.absolutePos(new BlockPos(1, 1, 1)), h.absolutePos(new BlockPos(9, 6, 9)));
        ExactMoves.Plan p = ExactMoves.plan(h.getLevel(), base, EAST);
        for (int x = 1; x <= 9; x++) {
            for (int z = 1; z <= 9; z++) {
                h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
            }
        }
        return p;
    }

    private static Block block(String id) {
        return RiftPipeGameTests.block(id);
    }

    /** A new entity {@code id} with its feet at the middle of {@code rel}, {@code up} above its floor, set up by {@code data} before it joins. */
    private static Entity spawn(GameTestHelper h, String id, BlockPos rel, double up, @Nullable Consumer<CompoundTag> data) {
        EntityType<?> type = ForgeRegistries.ENTITY_TYPES.getValue(new ResourceLocation(id));
        check(type != null && ForgeRegistries.ENTITY_TYPES.containsKey(new ResourceLocation(id)), id + " exists");
        Entity e = type.create(h.getLevel());
        check(e != null, id + " can be made");
        BlockPos at = h.absolutePos(rel);
        e.setPos(at.getX() + 0.5, at.getY() + up, at.getZ() + 0.5);
        if (data != null) {
            CompoundTag tag = new CompoundTag();
            e.saveWithoutId(tag);
            data.accept(tag);
            e.load(tag);
        }
        check(h.getLevel().addFreshEntity(e), id + " joins the world");
        return e;
    }

    /** A still pig sitting on {@code seat}. */
    private static Entity sitter(GameTestHelper h, Entity seat, BlockPos rel) {
        Mob pig = (Mob) spawn(h, "minecraft:pig", rel, 0.5, null);
        pig.setNoAi(true);
        pig.setPersistenceRequired();
        check(pig.startRiding(seat, true), "the pig sits");
        return pig;
    }

    /** Every one of {@code ids} stands {@code by} from where it was, and nowhere else. */
    private static void stand(GameTestHelper h, List<UUID> ids, List<BlockPos> at, Vec3i by) {
        for (int i = 0; i < ids.size(); i++) {
            Entity e = h.getLevel().getEntity(ids.get(i));
            check(e != null && e.isAlive(), "entity " + i + " is there");
            check(e.blockPosition().equals(at.get(i).offset(by)), "entity " + i + " (" + e.getType() + ") stands at " + e.blockPosition().toShortString()
                    + ", not " + at.get(i).offset(by).toShortString());
        }
    }

    private static Object frameAt(GameTestHelper h, BlockPos rel) {
        Object tracker = R.callStatic(R.cls("me.desht.pneumaticcraft.common.semiblock.SemiblockTracker"), "getInstance");
        return ((java.util.stream.Stream<?>) R.call(tracker, "getAllSemiblocks", h.getLevel(), h.absolutePos(rel))).findFirst().orElse(null);
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 600)
    public static void relocation_glue_seats_sparks_and_frames_go_with_the_base(GameTestHelper h) {
        pipes(h, null);
    }

    /** The same, the move stopped once the entities went, and restored. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 800)
    public static void relocation_glue_seats_sparks_and_frames_come_back_from_a_stop(GameTestHelper h) {
        pipes(h, ExactMoves.Stop.ONCE_THE_ENTITIES_WENT);
    }

    private static void pipes(GameTestHelper h, @Nullable ExactMoves.Stop stop) {
        if (RiftPipeGameTests.skipped(h, "relocation_glue_seats_sparks_and_frames_go_with_the_base", "create", "botania", "pneumaticcraft")) {
            return;
        }
        ExactMoves.Plan plan = plan(h);
        BlockPos glued = new BlockPos(3, 3, 3), seatAt = new BlockPos(3, 2, 7), pool = new BlockPos(7, 2, 7);
        h.setBlock(glued, Blocks.OAK_PLANKS);
        h.setBlock(glued.east(), Blocks.OAK_PLANKS);
        h.setBlock(seatAt, block("create:white_seat"));
        h.setBlock(pool, block("botania:mana_pool"));
        h.setBlock(CHEST, Blocks.CHEST);
        List<Entity> made = new ArrayList<>();
        BlockPos g = h.absolutePos(glued);
        Entity glue;
        try {
            glue = (Entity) R.cls("com.simibubi.create.content.contraptions.glue.SuperGlueEntity")
                    .getConstructor(net.minecraft.world.level.Level.class, AABB.class)
                    .newInstance(h.getLevel(), new AABB(g.getX(), g.getY(), g.getZ(), g.getX() + 2, g.getY() + 1, g.getZ() + 1));
        } catch (ReflectiveOperationException e) {
            throw new GameTestAssertException("glue can be made: " + e);
        }
        check(h.getLevel().addFreshEntity(glue), "the glue joins the world");
        made.add(glue);
        Entity seat = spawn(h, "create:seat", seatAt, 0, null);
        made.add(seat);
        made.add(sitter(h, seat, seatAt));
        made.add(spawn(h, "botania:spark", pool.above(), 0.25, null));
        made.add(spawn(h, "pneumaticcraft:logistics_frame_storage", CHEST, 0, null));
        List<UUID> ids = made.stream().map(Entity::getUUID).toList();
        List<BlockPos> at = new ArrayList<>();
        ExactMoves.moveOrStop(h, plan, stop, 20, () -> {
            for (UUID id : ids) {
                Entity e = h.getLevel().getEntity(id);
                check(e != null, "entity " + at.size() + " stands before the move");
                at.add(e.blockPosition());
            }
            check(frameAt(h, CHEST) != null, "the frame is on the chest before the move");
        }, 0, m -> {
            stand(h, ids, at, EAST);
            check(h.getLevel().getEntity(ids.get(2)).getVehicle() == h.getLevel().getEntity(ids.get(1)), "the pig still sits on its seat");
            check(frameAt(h, CHEST.offset(EAST)) != null && frameAt(h, CHEST) == null, "PneumaticCraft finds the frame at the landing's chest only");
            AABB box = h.getLevel().getEntity(ids.get(0)).getBoundingBox();
            BlockPos there = g.offset(EAST);
            check(box.contains(there.getX() + 0.1, there.getY() + 0.5, there.getZ() + 0.5) && box.contains(there.getX() + 1.9, there.getY() + 0.5, there.getZ() + 0.5),
                    "the glue holds the same two blocks at the landing: " + box);
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 600)
    public static void relocation_a_balloon_a_stool_and_an_aircraft_go_with_the_base(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_a_balloon_a_stool_and_an_aircraft_go_with_the_base", "mekanismadditions", "quark", "immersive_aircraft")) {
            return;
        }
        ExactMoves.Plan plan = plan(h);
        BlockPos post = new BlockPos(3, 2, 3), stool = new BlockPos(3, 2, 7), pad = new BlockPos(7, 2, 5);
        h.setBlock(post, Blocks.STONE);
        h.setBlock(stool, block("quark:white_stool"));
        List<Entity> made = new ArrayList<>();
        made.add(spawn(h, "mekanismadditions:balloon", post.above(2), 0, t -> t.put("latched", NbtUtils.writeBlockPos(h.absolutePos(post)))));
        Entity seat = spawn(h, "quark:stool", stool, 0.6, null);
        made.add(seat);
        made.add(sitter(h, seat, stool));
        made.add(spawn(h, "immersive_aircraft:airship", pad, 0, null));
        List<UUID> ids = made.stream().map(Entity::getUUID).toList();
        List<BlockPos> at = new ArrayList<>();
        ExactMoves.moveOrStop(h, plan, null, 40, () -> {
            for (UUID id : ids) {
                Entity e = h.getLevel().getEntity(id);
                check(e != null, "entity " + at.size() + " stands before the move");
                at.add(e.blockPosition());
            }
        }, 0, m -> {
            stand(h, ids, at, EAST);
            CompoundTag balloon = new CompoundTag();
            h.getLevel().getEntity(ids.get(0)).saveWithoutId(balloon);
            check(NbtUtils.readBlockPos(balloon.getCompound("latched")).equals(h.absolutePos(post).offset(EAST)),
                    "the balloon hangs on the landing's block: " + balloon.getCompound("latched"));
        });
    }

    /** Owner, 2026-12-23: Quark's Totem of Holding goes with the base, with the items it keeps. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 600)
    public static void relocation_a_totem_of_holding_goes_with_the_base(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_a_totem_of_holding_goes_with_the_base", "quark")) {
            return;
        }
        ExactMoves.Plan plan = plan(h);
        Entity totem = spawn(h, "quark:totem", new BlockPos(5, 2, 5), 0, null);
        R.call(totem, "addItem", new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND, 7));
        CompoundTag before = new CompoundTag();
        totem.saveWithoutId(before);
        check(before.toString().contains("minecraft:diamond"), "the totem keeps the diamonds: " + before);
        List<UUID> ids = List.of(totem.getUUID());
        List<BlockPos> at = List.of(totem.blockPosition());
        ExactMoves.moveOrStop(h, plan, null, 20, () -> {}, 0, m -> {
            stand(h, ids, at, EAST);
            CompoundTag after = new CompoundTag();
            h.getLevel().getEntity(ids.get(0)).saveWithoutId(after);
            check(after.toString().contains("minecraft:diamond"), "and still does at the landing: " + after);
        });
    }

    /** Owner, 2026-12-23: Botania's landmines go too (one lasts under three seconds, so the choice is asked, not a whole move). */
    @GameTest(template = EMPTY, batch = BATCH)
    public static void relocation_a_landmine_goes_with_the_base(GameTestHelper h) {
        if (RiftPipeGameTests.skipped(h, "relocation_a_landmine_goes_with_the_base", "botania")) {
            return;
        }
        Entity mine = ForgeRegistries.ENTITY_TYPES.getValue(new ResourceLocation("botania:magic_landmine")).create(h.getLevel());
        check(mine != null && com.mrgregles.bsp_core.relocation.BlockMover.goes(mine), "a landmine goes along: " + mine);
        h.succeed();
    }
}
