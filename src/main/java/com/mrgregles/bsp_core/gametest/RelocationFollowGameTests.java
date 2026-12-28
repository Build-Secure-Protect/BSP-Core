package com.mrgregles.bsp_core.gametest;

import com.mrgregles.bsp_core.BSPConfig;
import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.api.event.RelocationEvent;
import com.mrgregles.bsp_core.api.event.TotemEvent;
import com.mrgregles.bsp_core.data.TotemLedger;
import com.mrgregles.bsp_core.totem.TotemOwner;
import com.mrgregles.bsp_core.registry.ModBlocks;
import com.mrgregles.bsp_core.relocation.Backups;
import com.mrgregles.bsp_core.relocation.BlockMover;
import com.mrgregles.bsp_core.relocation.Box;
import com.mrgregles.bsp_core.relocation.Mask;
import com.mrgregles.bsp_core.relocation.RelocationHandlers;
import com.mrgregles.bsp_core.relocation.Restorer;
import com.mrgregles.bsp_core.relocation.Shift;
import com.mrgregles.bsp_core.relocation.compat.BspCoreHandler;
import com.mrgregles.bsp_core.relocation.compat.ForgeChunkTicketsHandler;
import com.mrgregles.bsp_core.relocation.region.Region;
import com.mrgregles.bsp_core.relocation.region.Shape;
import com.mrgregles.bsp_core.tank.TankLedger;
import com.mrgregles.bsp_core.tank.TankPartBlockEntity;
import com.mrgregles.bsp_core.tracking.TrackedTag;
import com.mrgregles.bsp_core.tracking.TrackerOwners;
import com.mrgregles.bsp_core.tracking.TrackerRecord;
import com.mrgregles.bsp_core.tracking.TrackerRules;
import com.mrgregles.bsp_core.totem.ShatterTotemBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Vec3i;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ForcedChunksSavedData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.world.ForgeChunkManager;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * GameTests for what BSP-Core keeps by position and how it follows a move (RL-A9i): an unformed Plasma Tank, tracker tags between worlds,
 * the ledgers when one of them fails, refusals and the restore with a shaped region, notes of chunk tickets.
 */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class RelocationFollowGameTests {
    private static final String EMPTY = "empty";
    private static final String BATCH = "relocation_follow";
    private static final Vec3i EAST = new Vec3i(12, 0, 0);

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new GameTestAssertException(what);
        }
    }

    private static Box box(GameTestHelper h, BlockPos min, BlockPos max) {
        return Box.of(h.getLevel().dimension(), h.absolutePos(min), h.absolutePos(max));
    }

    private static Mask sphere(GameTestHelper h, int size, BlockPos centre) {
        return new Mask(new Region(Shape.SPHERE, size, size, size, 0, 0, 0), h.absolutePos(centre), Direction.NORTH);
    }

    /** A 3 x 3 x 3 Plasma Tank with 5,000 mB, its lowest corner at {@code o}. */
    static void tank(GameTestHelper h, BlockPos o) {
        for (BlockPos p : BlockPos.betweenClosed(o, o.offset(2, 2, 2))) {
            int edges = (p.getX() != o.getX() + 1 ? 1 : 0) + (p.getY() != o.getY() + 1 ? 1 : 0) + (p.getZ() != o.getZ() + 1 ? 1 : 0);
            if (edges > 0) {
                h.setBlock(p.immutable(), edges >= 2 ? ModBlocks.TANK_CASING.get() : ModBlocks.TANK_GLASS.get());
            }
        }
        check(h.getBlockEntity(o) instanceof TankPartBlockEntity t && t.isMaster(), "the tank formed");
        ((TankPartBlockEntity) h.getBlockEntity(o)).add(5_000);
    }

    /** A3.1: a tank with a block missing is moved whole or not at all, and its plasma goes with it, whichever block is missing. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 2000)
    public static void relocation_an_unformed_tank_goes_whole_with_its_plasma(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = new BlockPos(3, 1, 3);
        tank(h, o);
        h.setBlock(o, Blocks.AIR); // its lowest corner, by which it is on record
        check(level.getBlockState(h.absolutePos(o.offset(2, 2, 2))).is(ModBlocks.TANK_CASING.get()), "the rest of the tank stands");
        String why = BlockMover.refusal(level, box(h, new BlockPos(1, 1, 1), new BlockPos(4, 4, 6)), EAST);
        check(why != null && why.contains("unformed Plasma Tank"), "a box cutting it refuses: " + why);
        why = BlockMover.refusal(level, box(h, new BlockPos(5, 1, 1), new BlockPos(8, 4, 6)), EAST);
        check(why != null && why.contains("unformed Plasma Tank"), "from the other side too: " + why);
        check(BlockMover.refusal(level, box(h, new BlockPos(7, 1, 1), new BlockPos(9, 4, 6)), EAST) == null, "a box beside it does not");
        Box whole = box(h, new BlockPos(1, 1, 1), new BlockPos(7, 4, 7));
        why = RelocationHandlers.refusal(level, whole, whole.offset(EAST), sphere(h, 3, o.offset(1, 1, 1)));
        check(why != null && why.contains("unformed Plasma Tank"), "a shape cutting it refuses: " + why);
        BlockMover m = BlockMover.start(level, whole, EAST, 64, "gametest", null);
        h.startSequence()
                .thenWaitUntil(() -> check(m.finished(), "still moving"))
                .thenExecute(() -> {
                    check(m.phase() == BlockMover.Phase.DONE && m.handlerErrors().isEmpty(), "moved: " + m.refusal() + m.handlerErrors());
                    check(TankLedger.get(level).take(h.absolutePos(o), 3, 3, 3).total() == 0, "nothing is left where it stood");
                    h.setBlock(o.offset(EAST), ModBlocks.TANK_CASING.get());
                    check(h.getBlockEntity(o.offset(EAST)) instanceof TankPartBlockEntity t && t.isMaster() && t.stored() == 5_000, "mended at the landing it holds its plasma");
                    Backups.forget(level.getServer(), m.id);
                })
                .thenSucceed();
    }

    /** A3.1: a shape may hold a formed tank's two opposite corners and leave a side block out: refused. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 60)
    public static void relocation_a_shape_leaving_a_tanks_side_out_refuses(GameTestHelper h) {
        BlockPos o = new BlockPos(5, 1, 5);
        tank(h, o);
        Box whole = box(h, new BlockPos(0, 0, 0), new BlockPos(12, 8, 12));
        Mask cut = null;
        for (int size = 3; size <= 11 && cut == null; size += 2) {
            for (BlockPos c : BlockPos.betweenClosed(new BlockPos(2, 1, 2), new BlockPos(9, 5, 9))) {
                Mask m = sphere(h, size, c.immutable());
                boolean corners = m.test(h.absolutePos(o)) && m.test(h.absolutePos(o.offset(2, 2, 2)));
                if (cut == null && corners && !m.test(h.absolutePos(o.offset(2, 0, 0)))) {
                    cut = m;
                }
            }
        }
        check(cut != null, "a sphere holding both corners and leaving a side out");
        String why = RelocationHandlers.refusal(h.getLevel(), whole, whole.offset(new Vec3i(40, 0, 0)), cut);
        check(why != null && why.contains("Plasma Tank") && why.contains("cut by the edge"), "refused: " + why);
        h.succeed();
    }

    /** A3.2: a tag on a machine that went to another world names that world, and comes home with a restore. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 40)
    public static void relocation_tracker_tags_follow_to_another_world(GameTestHelper h) {
        ServerLevel level = h.getLevel(), nether = level.getServer().getLevel(Level.NETHER);
        BlockPos at = h.absolutePos(new BlockPos(3, 2, 3));
        UUID who = UUID.randomUUID();
        TrackerOwners owners = TrackerOwners.get(level.getServer());
        TrackerRecord r = owners.record(level.getServer(), who);
        r.tags.add(new TrackedTag(UUID.randomUUID().toString(), TrackerRules.serverId(), level.dimension().location(), at, "Chest",
                new ResourceLocation("minecraft", "chest"), TrackerOwners.season(level.getServer()), System.currentTimeMillis()));
        owners.put(level.getServer(), who, r);
        Shift there = new Shift(Box.of(level.dimension(), at, at), new BlockPos(5, 6, 7), null, true, false, Level.NETHER);
        TrackerRules.relocated(level, there);
        TrackedTag t = owners.record(level.getServer(), who).tags.get(0);
        check(t.dim().equals(Level.NETHER.location()) && t.pos().equals(at.offset(5, 6, 7)), "it names the landing in the Nether: " + t);
        TrackerRules.relocated(nether, new Shift(there.to(), new BlockPos(-5, -6, -7), null, true, true, level.dimension()));
        t = owners.record(level.getServer(), who).tags.get(0);
        check(t.dim().equals(level.dimension().location()) && t.pos().equals(at), "and comes home: " + t);
        owners.forgetForTest(who);
        h.succeed();
    }

    /** A3.4: one ledger that fails leaves none of the others behind, and the moved totem is still told of (own batch: a shared test hook). */
    @GameTest(template = EMPTY, batch = "relocation_follow_fail", timeoutTicks = 2000)
    public static void relocation_a_ledger_that_fails_leaves_the_others_following(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        UUID owner = UUID.randomUUID();
        BlockPos t = new BlockPos(3, 2, 3);
        h.setBlock(t, ModBlocks.SHATTER_TOTEM.get());
        ((ShatterTotemBlockEntity) h.getBlockEntity(t)).setOwner(new TotemOwner(owner, "Mover"));
        List<GlobalPos> told = new ArrayList<>();
        java.util.function.Consumer<TotemEvent.Moved> listener = e -> {
            if (owner.equals(e.getOwner())) {
                told.add(e.getWhere());
            }
        };
        MinecraftForge.EVENT_BUS.addListener(net.minecraftforge.eventbus.api.EventPriority.NORMAL, false, TotemEvent.Moved.class, listener);
        BspCoreHandler.failStepForTest = () -> {
            throw new IllegalStateException("test hook");
        };
        BlockMover m = BlockMover.start(level, box(h, new BlockPos(1, 1, 1), new BlockPos(5, 4, 5)), EAST, 64, "gametest", null);
        h.startSequence()
                .thenWaitUntil(() -> check(m.finished(), "still moving"))
                .thenExecute(() -> {
                    BspCoreHandler.failStepForTest = null;
                    MinecraftForge.EVENT_BUS.unregister(listener);
                    GlobalPos there = GlobalPos.of(level.dimension(), h.absolutePos(t.offset(EAST)));
                    check(m.handlerErrors().stream().anyMatch(e -> e.contains("test hook")), "the error is kept: " + m.handlerErrors());
                    check(TotemLedger.get(level.getServer()).placedFor(owner).equals(Set.of(there)), "the totem's record followed");
                    check(told.equals(List.of(there)), "its move was told once: " + told);
                    Backups.forget(level.getServer(), m.id);
                })
                .thenSucceed();
    }

    /** A3.5: what stands in the region's box beside its shape refuses nothing, and other mods are told what goes (own batch: the not-safe list set). */
    @GameTest(template = EMPTY, batch = "relocation_follow_shape", timeoutTicks = 60)
    public static void relocation_blocks_beside_the_shape_refuse_nothing(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Box b = box(h, new BlockPos(1, 1, 1), new BlockPos(9, 9, 9));
        BlockPos corner = new BlockPos(1, 1, 1);
        Mask ball = sphere(h, 9, new BlockPos(5, 5, 5));
        check(!ball.test(h.absolutePos(corner)), "the corner is outside the sphere");
        h.setBlock(corner, ModBlocks.BANK_ATM.get());
        String why = RelocationHandlers.refusal(level, b, b.offset(EAST));
        check(why != null && why.contains("admin block"), "the whole box is refused: " + why);
        why = RelocationHandlers.refusal(level, b, b.offset(EAST), ball);
        check(why == null, "the sphere is not: " + why);
        if (net.minecraftforge.fml.ModList.get().isLoaded("mekanism")) { // a mod whose blocks stay in one world
            h.setBlock(corner, RiftPipeGameTests.block("mekanism:dynamic_tank"));
            Box there = new Box(Level.NETHER, b.min(), b.max());
            why = RelocationHandlers.refusal(level, b, there);
            check(why != null && why.contains("another world"), "to another world the whole box is refused: " + why);
            why = RelocationHandlers.refusal(level, b, there, ball);
            check(why == null, "the sphere is not: " + why);
        }
        h.setBlock(corner, Blocks.SPONGE);
        var was = BSPConfig.RELOCATION_NOT_SAFE.get();
        boolean[] goes = new boolean[2];
        java.util.function.Consumer<RelocationEvent.Check> listener = e -> {
            if (e.getMin().equals(b.min())) {
                goes[0] = e.goes(h.absolutePos(corner));
                goes[1] = e.goes(h.absolutePos(new BlockPos(5, 5, 5)));
            }
        };
        MinecraftForge.EVENT_BUS.addListener(net.minecraftforge.eventbus.api.EventPriority.NORMAL, false, RelocationEvent.Check.class, listener);
        try {
            BSPConfig.RELOCATION_NOT_SAFE.set(new ArrayList<>(List.of("minecraft:sponge")));
            why = RelocationHandlers.refusal(level, b, b.offset(EAST));
            check(why != null && why.contains("not safe"), "a block marked not safe refuses the whole box: " + why);
            why = RelocationHandlers.refusal(level, b, b.offset(EAST), ball);
            check(why == null, "and not the sphere: " + why);
            check(!goes[0] && goes[1], "a listener is told the corner stays and the middle goes");
        } finally {
            BSPConfig.RELOCATION_NOT_SAFE.set(was);
            MinecraftForge.EVENT_BUS.unregister(listener);
        }
        h.succeed();
    }

    /** A3.6: a compass at the landing set to a block beside the landed sphere still points there once the base is restored; one set to a block that goes home follows it. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 2000)
    public static void relocation_a_restore_moves_only_positions_in_the_shape(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Box from = box(h, new BlockPos(1, 1, 1), new BlockPos(9, 9, 9));
        BlockPos chest = new BlockPos(5, 5, 5), beside = h.absolutePos(new BlockPos(1, 1, 1).offset(EAST)), inside = h.absolutePos(new BlockPos(5, 4, 5).offset(EAST));
        h.setBlock(chest, Blocks.CHEST);
        h.setBlock(chest.below(), Blocks.STONE);
        BlockMover m = BlockMover.start(level, from, level, EAST, sphere(h, 9, chest), 128, "gametest", null);
        Restorer[] r = new Restorer[1];
        h.startSequence()
                .thenWaitUntil(() -> check(m.finished(), "still moving"))
                .thenExecute(() -> {
                    check(m.phase() == BlockMover.Phase.DONE, "moved: " + m.refusal());
                    Container c = (Container) h.getBlockEntity(chest.offset(EAST));
                    c.setItem(0, compass(level, beside));
                    c.setItem(1, compass(level, inside));
                    try {
                        r[0] = Restorer.start(level.getServer(), m.id, 128, "gametest", null);
                    } catch (java.io.IOException e) {
                        throw new GameTestAssertException("the restore could not start: " + e);
                    }
                })
                .thenWaitUntil(() -> check(r[0] != null && r[0].finished(), "still restoring"))
                .thenExecute(() -> {
                    Backups.forget(level.getServer(), m.id);
                    check(r[0].phase() == Restorer.Phase.DONE && h.getBlockEntity(chest) instanceof Container, "restored");
                    Container c = (Container) h.getBlockEntity(chest);
                    check(points(c.getItem(0)).equals(beside), "the block beside the sphere stayed, and the compass names it: " + points(c.getItem(0)));
                    check(points(c.getItem(1)).equals(h.absolutePos(new BlockPos(5, 4, 5))), "the other followed home: " + points(c.getItem(1)));
                })
                .thenSucceed();
    }

    private static ItemStack compass(ServerLevel level, BlockPos at) {
        ItemStack s = new ItemStack(Items.COMPASS);
        CompoundTag t = s.getOrCreateTag();
        t.put("LodestonePos", NbtUtils.writeBlockPos(at));
        t.putString("LodestoneDimension", level.dimension().location().toString());
        t.putBoolean("LodestoneTracked", true);
        return s;
    }

    private static BlockPos points(ItemStack s) {
        return s.getTag() == null ? BlockPos.ZERO : NbtUtils.readBlockPos(s.getTag().getCompound("LodestonePos"));
    }

    /** A3.7: tickets noted for a move that was forgotten are not given to a later move of the same place. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 40)
    public static void relocation_a_forgotten_moves_chunk_tickets_are_dropped(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos at = h.absolutePos(new BlockPos(3, 2, 3)), to = at.offset(EAST);
        ChunkPos c = new ChunkPos(at);
        Box b = Box.of(level.dimension(), at, at);
        for (boolean forget : new boolean[]{false, true}) {
            ForgeChunkTicketsHandler handler = new ForgeChunkTicketsHandler();
            check(ForgeChunkManager.forceChunk(level, "forge", at, c.x, c.z, true, false), "a ticket is held");
            handler.beforeRemove(level, at, null);
            ForgeChunkManager.forceChunk(level, "forge", at, c.x, c.z, false, false); // the loader lets go as it is lifted
            if (forget) {
                handler.forgotten(level.dimension(), b);
            }
            handler.moved(level, new Shift(b, new BlockPos(EAST), null, true, false));
            int dx = (to.getX() >> 4) - c.x;
            boolean held = ForgeChunkManager.forceChunk(level, "forge", to, c.x + dx, c.z, false, false); // true when there was one to let go
            check(held != forget, forget ? "a forgotten move's ticket was given to a later one" : "a move's own ticket follows");
        }
        h.succeed();
    }
}
