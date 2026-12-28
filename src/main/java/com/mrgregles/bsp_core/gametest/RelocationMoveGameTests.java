package com.mrgregles.bsp_core.gametest;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.BSPConfig;
import com.mrgregles.bsp_core.relocation.Backups;
import com.mrgregles.bsp_core.relocation.BlockMover;
import com.mrgregles.bsp_core.relocation.Box;
import com.mrgregles.bsp_core.relocation.Freeze;
import com.mrgregles.bsp_core.relocation.RawBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.RepeaterBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BannerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/**
 * GameTests for the relocation move engine (vault note "Base Relocation - Brief", task RL-1), vanilla blocks only: a box of blocks
 * moved by an offset inside the test's own area arrives whole (chests full, furnace and hopper mid-work, fluids, two-block pairs,
 * sign text and banner patterns, powered redstone, scheduled ticks, frames and mobs) and leaves air and no drops behind; nothing in
 * either box can be broken, blown up or pushed while the move runs. One more test moves 64 x 64 x 64 blocks above the test area with
 * the configured budget and logs the timing (batch {@code relocation_timing}, alone, so its numbers are its own).
 */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class RelocationMoveGameTests {
    private static final String EMPTY = "empty";
    private static final String BATCH = "relocation_move";
    /** Landing offset for the small tests: 12 east, inside the 24-wide test area. */
    private static final Vec3i EAST = new Vec3i(12, 0, 0);

    /**
     * A barrier roof at the top of the test space (y 9): where a test sits under the world's ground, gravel above would rest on the
     * build and fall into the old place once the move cleared it.
     */
    private static void roof(GameTestHelper h) {
        for (int x = 0; x <= 23; x++) {
            for (int z = 0; z <= 23; z++) {
                h.setBlock(new BlockPos(x, 9, z), Blocks.BARRIER);
            }
        }
    }

    private static BlockMover move(GameTestHelper h, BlockPos relMin, BlockPos relMax, int budget) {
        ServerLevel level = h.getLevel();
        Box box = Box.of(level.dimension(), h.absolutePos(relMin), h.absolutePos(relMax));
        return BlockMover.start(level, box, EAST, budget, "gametest", null);
    }

    private static BlockPos landing(BlockPos rel) {
        return rel.offset(EAST);
    }

    private static void waitDone(BlockMover m) {
        if (!m.finished()) {
            throw new GameTestAssertException("still moving (" + m.phase() + ")");
        }
        if (m.phase() != BlockMover.Phase.DONE) {
            throw new GameTestAssertException("the move failed");
        }
        if (m.stats.failedBlockEntities > 0) {
            throw new GameTestAssertException(m.stats.failedBlockEntities + " block entities did not load");
        }
        Backups.forget(m.level.getServer(), m.id); // run/world is kept between runs
    }

    private static void assertAllAir(GameTestHelper h, BlockMover m) {
        for (BlockPos p : BlockPos.betweenClosed(m.from.min(), m.from.max())) {
            BlockState s = h.getLevel().getBlockState(p);
            if (!s.isAir()) {
                throw new GameTestAssertException("old place not air at " + p.toShortString() + ": " + s);
            }
        }
    }

    private static void assertNoDrops(GameTestHelper h, BlockMover m) {
        // a block round both places: inside the test's own cleared space, never the world's terrain beside it (a button there popped)
        AABB around = m.from.aabb().minmax(m.to.aabb()).inflate(1);
        List<ItemEntity> drops = RelocationBackupGameTests.newDrops(h, around); // not what a failed earlier run left in the test world
        if (!drops.isEmpty()) {
            throw new GameTestAssertException("items on the ground: " + drops.get(0).getItem());
        }
    }

    private static int count(Container c) {
        int n = 0;
        for (int i = 0; i < c.getContainerSize(); i++) {
            n += c.getItem(i).getCount();
        }
        return n;
    }

    private static void floor(GameTestHelper h, int x0, int x1, int y, int z0, int z1, BlockState s) {
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                h.setBlock(new BlockPos(x, y, z), s);
            }
        }
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public static void relocation_chest_arrives_full(GameTestHelper h) {
        roof(h);
        BlockState left = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH).setValue(ChestBlock.TYPE, ChestType.LEFT);
        BlockState right = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH).setValue(ChestBlock.TYPE, ChestType.RIGHT);
        BlockPos a = new BlockPos(2, 2, 2);
        BlockPos b = new BlockPos(3, 2, 2);
        BlockPos single = new BlockPos(5, 2, 5);
        floor(h, 1, 7, 1, 1, 7, Blocks.STONE.defaultBlockState());
        h.setBlock(a, left);
        h.setBlock(b, right);
        h.setBlock(single, Blocks.CHEST.defaultBlockState());
        for (BlockPos p : List.of(a, b, single)) {
            Container c = (Container) h.getBlockEntity(p);
            for (int i = 0; i < 27; i++) {
                c.setItem(i, new ItemStack(Items.DIAMOND, 64));
            }
        }
        BlockMover m = move(h, new BlockPos(1, 1, 1), new BlockPos(7, 4, 7), 40);
        h.succeedWhen(() -> {
            waitDone(m);
            for (BlockPos p : List.of(a, b, single)) {
                BlockPos l = landing(p);
                if (!(h.getBlockEntity(l) instanceof Container c) || count(c) != 27 * 64) {
                    throw new GameTestAssertException("chest at " + l.toShortString() + " did not arrive full");
                }
            }
            h.assertBlockState(landing(a), s -> s == left, () -> "left half changed");
            h.assertBlockState(landing(b), s -> s == right, () -> "right half changed");
            assertAllAir(h, m);
            assertNoDrops(h, m);
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_furnace_keeps_progress(GameTestHelper h) {
        roof(h);
        BlockPos f = new BlockPos(3, 2, 3);
        floor(h, 2, 4, 1, 2, 4, Blocks.STONE.defaultBlockState());
        h.setBlock(f, Blocks.FURNACE.defaultBlockState());
        AbstractFurnaceBlockEntity furnace = (AbstractFurnaceBlockEntity) h.getBlockEntity(f);
        furnace.setItem(0, new ItemStack(Items.RAW_IRON, 8));
        furnace.setItem(1, new ItemStack(Items.COAL, 4));
        int[] before = {0};
        BlockMover[] m = {null};
        h.startSequence()
                .thenIdle(40)
                .thenExecute(() -> {
                    before[0] = furnace.saveWithoutMetadata().getInt("CookTime");
                    if (before[0] <= 0) {
                        throw new GameTestAssertException("the furnace did not start");
                    }
                    m[0] = move(h, new BlockPos(2, 1, 2), new BlockPos(4, 3, 4), 4);
                })
                .thenWaitUntil(() -> waitDone(m[0]))
                .thenExecute(() -> {
                    AbstractFurnaceBlockEntity moved = (AbstractFurnaceBlockEntity) h.getBlockEntity(landing(f));
                    CompoundTag t = moved.saveWithoutMetadata();
                    if (t.getInt("CookTime") < before[0]) {
                        throw new GameTestAssertException("progress went back: " + t.getInt("CookTime") + " < " + before[0]);
                    }
                    if (t.getInt("BurnTime") <= 0) {
                        throw new GameTestAssertException("the furnace went out");
                    }
                    if (moved.getItem(0).getCount() + moved.getItem(2).getCount() != 8 || moved.getItem(1).getCount() != 3) {
                        throw new GameTestAssertException("items changed: " + moved.getItem(0) + " " + moved.getItem(1) + " " + moved.getItem(2));
                    }
                    assertAllAir(h, m[0]);
                    assertNoDrops(h, m[0]);
                })
                .thenWaitUntil(() -> {
                    AbstractFurnaceBlockEntity moved = (AbstractFurnaceBlockEntity) h.getBlockEntity(landing(f));
                    if (moved.getItem(2).isEmpty()) {
                        throw new GameTestAssertException("no iron yet");
                    }
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public static void relocation_hopper_keeps_cooldown_and_items(GameTestHelper h) {
        roof(h);
        BlockPos hp = new BlockPos(3, 2, 3);
        h.setBlock(hp, Blocks.HOPPER.defaultBlockState());
        HopperBlockEntity hopper = (HopperBlockEntity) h.getBlockEntity(hp);
        hopper.setItem(0, new ItemStack(Items.COBBLESTONE, 5));
        hopper.setItem(3, new ItemStack(Items.IRON_INGOT, 2));
        CompoundTag t = hopper.saveWithoutMetadata();
        t.putInt("TransferCooldown", 300);
        hopper.load(t);
        BlockMover m = move(h, new BlockPos(2, 2, 2), new BlockPos(4, 3, 4), 4);
        h.succeedWhen(() -> {
            waitDone(m);
            HopperBlockEntity moved = (HopperBlockEntity) h.getBlockEntity(landing(hp));
            int cooldown = moved.saveWithoutMetadata().getInt("TransferCooldown");
            if (cooldown <= 0 || cooldown >= 300) {
                throw new GameTestAssertException("cooldown not kept: " + cooldown);
            }
            if (moved.getItem(0).getCount() != 5 || !moved.getItem(0).is(Items.COBBLESTONE) || moved.getItem(3).getCount() != 2) {
                throw new GameTestAssertException("hopper items changed");
            }
            assertAllAir(h, m);
            assertNoDrops(h, m);
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_fluids_move_and_settle(GameTestHelper h) {
        roof(h);
        BlockState glass = Blocks.GLASS.defaultBlockState();
        // a glass basin 2..6 by 2..4 with water let in at one end, and a lava source in a glass cell of its own
        floor(h, 1, 7, 1, 1, 5, glass);
        for (int x = 1; x <= 7; x++) {
            h.setBlock(new BlockPos(x, 2, 1), glass);
            h.setBlock(new BlockPos(x, 2, 5), glass);
        }
        for (int z = 2; z <= 4; z++) {
            h.setBlock(new BlockPos(1, 2, z), glass);
            h.setBlock(new BlockPos(7, 2, z), glass);
        }
        BlockPos lava = new BlockPos(4, 4, 6);
        for (BlockPos p : List.of(lava.below(), lava.west(), lava.east(), lava.north(), lava.south())) {
            h.setBlock(p, glass);
        }
        h.setBlock(lava, Blocks.LAVA.defaultBlockState());
        BlockPos water = new BlockPos(2, 2, 3);
        h.setBlock(water, Blocks.WATER.defaultBlockState());
        BlockMover[] m = {null};
        h.startSequence()
                .thenIdle(6) // part way through spreading
                .thenExecute(() -> m[0] = move(h, new BlockPos(1, 1, 1), new BlockPos(7, 4, 7), 16))
                .thenWaitUntil(() -> waitDone(m[0]))
                .thenExecute(() -> {
                    if (!h.getLevel().getFluidState(h.absolutePos(landing(water))).isSource()) {
                        throw new GameTestAssertException("the water source did not arrive");
                    }
                    FluidState l = h.getLevel().getFluidState(h.absolutePos(landing(lava)));
                    if (!l.isSource() || !l.is(Fluids.LAVA)) {
                        throw new GameTestAssertException("the lava source did not arrive");
                    }
                    assertAllAir(h, m[0]);
                })
                .thenWaitUntil(() -> {
                    // settled: the whole basin is water and nothing in the landing still waits to flow
                    ServerLevel level = h.getLevel();
                    for (int x = 2; x <= 6; x++) {
                        for (int z = 2; z <= 4; z++) {
                            BlockPos p = h.absolutePos(landing(new BlockPos(x, 2, z)));
                            if (!level.getFluidState(p).is(Fluids.WATER) && !level.getFluidState(p).is(Fluids.FLOWING_WATER)) {
                                throw new GameTestAssertException("no water at " + p.toShortString());
                            }
                            if (level.getFluidTicks().hasScheduledTick(p, Fluids.WATER) || level.getFluidTicks().hasScheduledTick(p, Fluids.FLOWING_WATER)) {
                                throw new GameTestAssertException("water still flowing at " + p.toShortString());
                            }
                        }
                    }
                })
                .thenExecute(() -> assertAllAir(h, m[0]))
                .thenSucceed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_pairs_stay_whole(GameTestHelper h) {
        roof(h);
        floor(h, 1, 7, 1, 1, 7, Blocks.STONE.defaultBlockState());
        h.setBlock(new BlockPos(6, 1, 6), Blocks.DIRT.defaultBlockState());
        BlockPos door = new BlockPos(2, 2, 2);
        h.setBlock(door, Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
        h.setBlock(door.above(), Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        BlockPos foot = new BlockPos(4, 2, 2);
        h.setBlock(foot, Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.SOUTH).setValue(BedBlock.PART, BedPart.FOOT));
        h.setBlock(foot.south(), Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.SOUTH).setValue(BedBlock.PART, BedPart.HEAD));
        BlockPos grass = new BlockPos(6, 2, 6);
        h.setBlock(grass, Blocks.TALL_GRASS.defaultBlockState().setValue(DoublePlantBlock.HALF, DoubleBlockHalf.LOWER));
        h.setBlock(grass.above(), Blocks.TALL_GRASS.defaultBlockState().setValue(DoublePlantBlock.HALF, DoubleBlockHalf.UPPER));
        BlockPos piston = new BlockPos(2, 2, 5);
        h.setBlock(piston.north(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        h.setBlock(piston, Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.EAST));
        List<BlockPos> watched = List.of(door, door.above(), foot, foot.south(), grass, grass.above(), piston, piston.east(), piston.north());
        BlockState[][] before = {null};
        BlockMover[] m = {null};
        h.startSequence()
                .thenWaitUntil(() -> h.assertBlockState(piston, s -> s.getValue(PistonBaseBlock.EXTENDED), () -> "piston not out yet"))
                .thenIdle(4)
                .thenExecute(() -> {
                    h.assertBlockState(piston.east(), s -> s.is(Blocks.PISTON_HEAD), () -> "no piston head");
                    before[0] = watched.stream().map(h::getBlockState).toArray(BlockState[]::new);
                    m[0] = move(h, new BlockPos(1, 1, 1), new BlockPos(7, 4, 7), 30);
                })
                .thenWaitUntil(() -> waitDone(m[0]))
                .thenIdle(5)
                .thenExecute(() -> {
                    for (int i = 0; i < watched.size(); i++) {
                        BlockState now = h.getBlockState(landing(watched.get(i)));
                        if (now != before[0][i]) {
                            throw new GameTestAssertException("pair broken at " + watched.get(i).toShortString() + ": " + now + " was " + before[0][i]);
                        }
                    }
                    assertAllAir(h, m[0]);
                    assertNoDrops(h, m[0]);
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public static void relocation_sign_and_banner_keep_their_looks(GameTestHelper h) {
        roof(h);
        floor(h, 2, 6, 1, 2, 6, Blocks.STONE.defaultBlockState());
        BlockPos sign = new BlockPos(3, 2, 3);
        BlockPos banner = new BlockPos(5, 2, 5);
        h.setBlock(sign, Blocks.OAK_SIGN.defaultBlockState());
        h.setBlock(banner, Blocks.WHITE_BANNER.defaultBlockState());
        SignBlockEntity s = (SignBlockEntity) h.getBlockEntity(sign);
        s.setText(new SignText().setMessage(0, Component.literal("Moved")).setMessage(1, Component.literal("with care")), true);
        BannerBlockEntity b = (BannerBlockEntity) h.getBlockEntity(banner);
        CompoundTag t = b.saveWithoutMetadata();
        ListTag patterns = new ListTag();
        CompoundTag cross = new CompoundTag();
        cross.putString("Pattern", "cr");
        cross.putInt("Color", DyeColor.RED.getId());
        patterns.add(cross);
        t.put("Patterns", patterns);
        b.load(t);
        BlockMover m = move(h, new BlockPos(2, 1, 2), new BlockPos(6, 3, 6), 10);
        h.succeedWhen(() -> {
            waitDone(m);
            SignBlockEntity ms = (SignBlockEntity) h.getBlockEntity(landing(sign));
            if (!ms.getText(true).getMessage(0, false).getString().equals("Moved") || !ms.getText(true).getMessage(1, false).getString().equals("with care")) {
                throw new GameTestAssertException("sign text lost");
            }
            ListTag p = ((BannerBlockEntity) h.getBlockEntity(landing(banner))).saveWithoutMetadata().getList("Patterns", Tag.TAG_COMPOUND);
            if (p.size() != 1 || !p.getCompound(0).getString("Pattern").equals("cr") || p.getCompound(0).getInt("Color") != DyeColor.RED.getId()) {
                throw new GameTestAssertException("banner pattern lost: " + p);
            }
            assertAllAir(h, m);
            assertNoDrops(h, m);
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_redstone_keeps_power_and_ticks(GameTestHelper h) {
        roof(h);
        floor(h, 2, 6, 1, 2, 4, Blocks.STONE.defaultBlockState());
        BlockPos lever = new BlockPos(2, 2, 3);
        BlockPos dust = new BlockPos(3, 2, 3);
        BlockPos repeater = new BlockPos(5, 2, 3);
        BlockPos lamp = new BlockPos(6, 2, 3);
        h.setBlock(lamp, Blocks.REDSTONE_LAMP.defaultBlockState());
        h.setBlock(repeater, Blocks.REPEATER.defaultBlockState().setValue(RepeaterBlock.FACING, Direction.WEST));
        h.setBlock(dust.east(), Blocks.REDSTONE_WIRE.defaultBlockState());
        h.setBlock(dust, Blocks.REDSTONE_WIRE.defaultBlockState());
        h.setBlock(lever, Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.FLOOR).setValue(LeverBlock.POWERED, true));
        BlockPos clock = new BlockPos(4, 2, 4); // a stone block with a tick waiting: the tick must go with it
        h.setBlock(clock, Blocks.STONE.defaultBlockState());
        BlockMover[] m = {null};
        h.startSequence()
                .thenWaitUntil(() -> h.assertBlockState(lamp, s -> s.is(Blocks.REDSTONE_LAMP) && s.getValue(RedstoneLampBlock.LIT), () -> "lamp not lit yet: " + h.getBlockState(lamp)))
                .thenExecute(() -> {
                    h.getLevel().scheduleTick(h.absolutePos(clock), Blocks.STONE, 400);
                    m[0] = move(h, new BlockPos(2, 1, 2), new BlockPos(6, 2, 4), 8);
                })
                .thenWaitUntil(() -> waitDone(m[0]))
                .thenExecute(() -> {
                    if (!h.getLevel().getBlockTicks().hasScheduledTick(h.absolutePos(landing(clock)), Blocks.STONE)) {
                        throw new GameTestAssertException("the scheduled tick did not move");
                    }
                    if (h.getLevel().getBlockTicks().hasScheduledTick(h.absolutePos(clock), Blocks.STONE)) {
                        throw new GameTestAssertException("the scheduled tick stayed behind");
                    }
                })
                .thenIdle(20)
                .thenExecute(() -> {
                    h.assertBlockState(landing(lever), s -> s.getValue(LeverBlock.POWERED), () -> "lever off");
                    h.assertBlockState(landing(dust), s -> s.getValue(RedStoneWireBlock.POWER) == 15, () -> "dust lost power");
                    h.assertBlockState(landing(dust.east()), s -> s.getValue(RedStoneWireBlock.POWER) == 14, () -> "second dust lost power");
                    h.assertBlockState(landing(repeater), s -> s.getValue(RepeaterBlock.POWERED), () -> "repeater off");
                    h.assertBlockState(landing(lamp), s -> s.is(Blocks.REDSTONE_LAMP) && s.getValue(RedstoneLampBlock.LIT), () -> "lamp went out: " + h.getBlockState(landing(lamp)));
                    assertAllAir(h, m[0]);
                    assertNoDrops(h, m[0]);
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public static void relocation_entities_go_drops_stay(GameTestHelper h) {
        roof(h);
        ServerLevel level = h.getLevel();
        floor(h, 1, 7, 1, 1, 7, Blocks.STONE.defaultBlockState());
        BlockPos wall = new BlockPos(2, 2, 2);
        h.setBlock(wall, Blocks.STONE.defaultBlockState());
        ItemFrame frame = new ItemFrame(level, h.absolutePos(wall.south()), Direction.SOUTH);
        frame.setItem(new ItemStack(Items.CLOCK), false);
        level.addFreshEntity(frame);
        Pig pig = EntityType.PIG.create(level);
        pig.setNoAi(true);
        BlockPos pigAt = h.absolutePos(new BlockPos(5, 2, 5));
        pig.moveTo(pigAt.getX() + 0.5, pigAt.getY(), pigAt.getZ() + 0.5, 0, 0);
        level.addFreshEntity(pig);
        ArmorStand stand = EntityType.ARMOR_STAND.create(level);
        BlockPos standAt = h.absolutePos(new BlockPos(3, 2, 5));
        stand.moveTo(standAt.getX() + 0.5, standAt.getY(), standAt.getZ() + 0.5, 0, 0);
        level.addFreshEntity(stand);
        BlockPos dropAt = h.absolutePos(new BlockPos(6, 2, 3));
        ItemEntity drop = new ItemEntity(level, dropAt.getX() + 0.5, dropAt.getY() + 0.1, dropAt.getZ() + 0.5, new ItemStack(Items.EMERALD));
        drop.setNoGravity(true);
        drop.setDeltaMovement(0, 0, 0);
        drop.setPickUpDelay(32767);
        level.addFreshEntity(drop);
        double dropX = drop.getX();
        BlockMover m = move(h, new BlockPos(1, 1, 1), new BlockPos(7, 4, 7), 30);
        h.succeedWhen(() -> {
            waitDone(m);
            BlockPos frameWas = h.absolutePos(wall.south());
            if (!frame.isAlive() || !frame.getPos().equals(frameWas.offset(EAST)) || !frame.getItem().is(Items.CLOCK)) {
                throw new GameTestAssertException("frame did not go with its wall: " + frame.getPos().toShortString());
            }
            if (!pig.isAlive() || Math.abs(pig.getX() - (pigAt.getX() + 0.5 + EAST.getX())) > 0.01) {
                throw new GameTestAssertException("pig did not go: " + pig.position());
            }
            if (!stand.isAlive() || Math.abs(stand.getX() - (standAt.getX() + 0.5 + EAST.getX())) > 0.01) {
                throw new GameTestAssertException("armour stand did not go");
            }
            if (!drop.isAlive() || Math.abs(drop.getX() - dropX) > 0.01) {
                throw new GameTestAssertException("the dropped item moved");
            }
            List<ItemEntity> others = level.getEntitiesOfClass(ItemEntity.class, m.from.aabb().minmax(m.to.aabb()).inflate(1), e -> e != drop && e.getAge() <= h.getTick());
            if (!others.isEmpty()) {
                throw new GameTestAssertException("something dropped: " + others.get(0).getItem());
            }
            assertAllAir(h, m);
            drop.discard();
            frame.discard();
            pig.discard();
            stand.discard();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_frozen_box_cannot_be_broken(GameTestHelper h) {
        roof(h);
        ServerLevel level = h.getLevel();
        BlockState planks = Blocks.OAK_PLANKS.defaultBlockState();
        for (BlockPos p : BlockPos.betweenClosed(new BlockPos(2, 2, 2), new BlockPos(4, 4, 4))) {
            h.setBlock(p.immutable(), planks);
        }
        BlockPos piston = new BlockPos(1, 3, 3); // set after the blast, so the blast can't take it
        ServerPlayer player = MockPlayers.serverPlayer(h, GameType.CREATIVE);
        BlockMover[] m = {null};
        h.startSequence()
                .thenExecute(() -> m[0] = move(h, new BlockPos(2, 2, 2), new BlockPos(4, 4, 4), 1)) // 27 positions, one a tick
                .thenWaitUntil(() -> {
                    if (m[0].phase() != BlockMover.Phase.PLACE) {
                        throw new GameTestAssertException("not placing yet: " + m[0].phase());
                    }
                })
                .thenIdle(2)
                .thenExecute(() -> {
                    BlockPos top = h.absolutePos(new BlockPos(3, 4, 3));
                    BlockPos firstLanded = h.absolutePos(landing(new BlockPos(2, 2, 2)));
                    if (!Freeze.isFrozen(level, top) || !Freeze.isFrozen(level, firstLanded)) {
                        throw new GameTestAssertException("boxes not frozen");
                    }
                    if (player.gameMode.destroyBlock(top) || !level.getBlockState(top).is(Blocks.OAK_PLANKS)) {
                        throw new GameTestAssertException("broke a block in the old place");
                    }
                    if (player.gameMode.destroyBlock(firstLanded) || !level.getBlockState(firstLanded).is(Blocks.OAK_PLANKS)) {
                        throw new GameTestAssertException("broke a block at the landing");
                    }
                    BlockPos centre = h.absolutePos(new BlockPos(3, 3, 3));
                    level.explode(null, centre.getX() + 0.5, centre.getY() + 0.5, centre.getZ() + 0.5, 3.0f, Level.ExplosionInteraction.TNT);
                    h.setBlock(piston, Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.EAST));
                    h.setBlock(piston.west(), Blocks.REDSTONE_BLOCK.defaultBlockState());
                })
                .thenIdle(4)
                .thenExecute(() -> {
                    for (BlockPos p : BlockPos.betweenClosed(new BlockPos(2, 2, 2), new BlockPos(4, 4, 4))) {
                        if (!h.getBlockState(p).is(Blocks.OAK_PLANKS)) {
                            throw new GameTestAssertException("lost " + p.toShortString() + " while frozen");
                        }
                    }
                    h.assertBlockState(piston, s -> !s.getValue(PistonBaseBlock.EXTENDED), () -> "the piston pushed into the box");
                    h.setBlock(piston.west(), Blocks.AIR.defaultBlockState());
                })
                .thenWaitUntil(() -> waitDone(m[0]))
                .thenExecute(() -> {
                    for (BlockPos p : BlockPos.betweenClosed(new BlockPos(2, 2, 2), new BlockPos(4, 4, 4))) {
                        if (!h.getBlockState(landing(p.immutable())).is(Blocks.OAK_PLANKS)) {
                            throw new GameTestAssertException("landing missing " + p.toShortString());
                        }
                    }
                    if (Freeze.isFrozen(level, h.absolutePos(new BlockPos(3, 3, 3)))) {
                        throw new GameTestAssertException("still frozen after the move");
                    }
                    assertAllAir(h, m[0]);
                })
                .thenSucceed();
    }

    /**
     * 64 x 64 x 64 above the test area: stone, planks and glass in layers, glowstone, and a chest of 3 stacks every 8 blocks on every
     * eighth layer (512 chests). Moved 80 east with the configured budget; the timing goes to the log ("RL-1 timing").
     */
    @GameTest(template = EMPTY, batch = "relocation_timing", timeoutTicks = 2400)
    public static void relocation_big_box_keeps_to_the_budget(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        int side = 64;
        BlockPos base = h.absolutePos(BlockPos.ZERO);
        BlockPos min = new BlockPos(base.getX(), 150, base.getZ());
        BlockPos max = min.offset(side - 1, side - 1, side - 1);
        Vec3i off = new Vec3i(80, 0, 0);
        Box box = Box.of(level.dimension(), min, max);
        Box to = box.offset(off);
        for (Box b : List.of(box, to)) {
            for (int cx = b.minChunkX(); cx <= b.maxChunkX(); cx++) {
                for (int cz = b.minChunkZ(); cz <= b.maxChunkZ(); cz++) {
                    level.getChunk(cx, cz);
                }
            }
        }
        BlockState air = Blocks.AIR.defaultBlockState();
        BlockState chest = Blocks.CHEST.defaultBlockState();
        BlockState[] layers = {Blocks.STONE.defaultBlockState(), Blocks.OAK_PLANKS.defaultBlockState(), Blocks.GLASS.defaultBlockState()};
        int chests = 0;
        for (BlockPos p : BlockPos.betweenClosed(min, max)) {
            BlockPos q = p.immutable();
            RawBlocks.set(level, RawBlocks.chunk(level, q.offset(off)), q.offset(off), air);
            int x = q.getX() - min.getX();
            int y = q.getY() - min.getY();
            int z = q.getZ() - min.getZ();
            BlockState s = layers[y % 3];
            if (y % 8 == 3 && x % 8 == 4 && z % 8 == 4) {
                s = Blocks.GLOWSTONE.defaultBlockState();
            }
            if (y % 8 == 3 && x % 8 == 0 && z % 8 == 0) {
                s = chest;
            }
            RawBlocks.set(level, RawBlocks.chunk(level, q), q, s);
            if (s == chest) {
                Container c = (Container) level.getBlockEntity(q);
                c.setItem(0, new ItemStack(Items.IRON_INGOT, 64));
                c.setItem(1, new ItemStack(Items.GOLD_INGOT, 32));
                c.setItem(2, new ItemStack(Items.REDSTONE, 16));
                chests++;
            }
        }
        int expectedChests = chests;
        int budget = BSPConfig.getOr(BSPConfig.RELOCATION_BLOCKS_PER_TICK, 8192);
        BlockMover m = BlockMover.start(level, box, off, budget, "gametest", null);
        int volume = side * side * side;
        int faces = 2 * (volume - (side - 2) * (side - 2) * (side - 2));
        int perPass = (volume + budget - 1) / budget;
        int expectedTicks = 1 + perPass + 1 + perPass + 1 + (faces + budget - 1) / budget;
        h.succeedWhen(() -> {
            String summary = m.stats.summary();
            waitDone(m);
            BSPCore.LOGGER.info("RL-1 timing 64x64x64, budget {} a tick: {}", budget, summary);
            if (m.stats.maxPerTick > budget) {
                throw new GameTestAssertException("a tick handled " + m.stats.maxPerTick + " positions, over the budget of " + budget);
            }
            if (m.stats.ticks > expectedTicks + 2) {
                throw new GameTestAssertException("took " + m.stats.ticks + " ticks, expected at most " + (expectedTicks + 2));
            }
            if (m.stats.blockEntities != expectedChests) {
                throw new GameTestAssertException("read " + m.stats.blockEntities + " block entities, expected " + expectedChests);
            }
            int full = 0;
            for (BlockPos p : BlockPos.betweenClosed(to.min(), to.max())) {
                BlockEntity be = level.getBlockEntity(p);
                if (be instanceof Container c && c.getItem(0).getCount() == 64 && c.getItem(1).getCount() == 32 && c.getItem(2).getCount() == 16) {
                    full++;
                }
            }
            if (full != expectedChests) {
                throw new GameTestAssertException(full + " of " + expectedChests + " chests arrived full");
            }
            for (BlockPos p : BlockPos.betweenClosed(min, max)) {
                if (!level.getBlockState(p).isAir()) {
                    throw new GameTestAssertException("old place not air at " + p.toShortString());
                }
            }
            // leave the sky empty for the next run
            for (BlockPos p : BlockPos.betweenClosed(to.min(), to.max())) {
                BlockPos q = p.immutable();
                RawBlocks.set(level, RawBlocks.chunk(level, q), q, air);
            }
        });
    }

    /**
     * Clearing an area's scheduled ticks when its chunk has run some of those due at the same moment: what lies in the area goes, the rest
     * stays with its time and order. The mod Canary's own clearing failed here and froze the jump (found with the whole pack, 2026-12-28).
     */
    @GameTest(template = EMPTY, timeoutTicks = 40)
    public static void relocation_waiting_ticks_are_cleared_after_some_have_run(GameTestHelper h) {
        var level = h.getLevel();
        BlockPos base = new BlockPos((h.absolutePos(BlockPos.ZERO).getX() & ~15) + 2, h.absolutePos(new BlockPos(0, 3, 0)).getY(), (h.absolutePos(BlockPos.ZERO).getZ() & ~15) + 2);
        var chunk = level.getChunkAt(base);
        @SuppressWarnings("unchecked")
        var ticks = (net.minecraft.world.ticks.LevelChunkTicks<net.minecraft.world.level.block.Block>) chunk.getBlockTicks();
        java.util.List<net.minecraft.world.ticks.ScheduledTick<net.minecraft.world.level.block.Block>> others = new java.util.ArrayList<>();
        while (ticks.peek() != null) {
            others.add(ticks.poll());
        }
        try {
            long due = level.getGameTime() + 1000;
            for (int x = 0; x < 6; x++) {
                ticks.schedule(new net.minecraft.world.ticks.ScheduledTick<>(net.minecraft.world.level.block.Blocks.REPEATER, base.east(x), due, level.nextSubTickCount()));
            }
            if (!ticks.poll().pos().equals(base) || !ticks.poll().pos().equals(base.east(1))) {
                throw new net.minecraft.gametest.framework.GameTestAssertException("two of the six run first");
            }
            com.mrgregles.bsp_core.relocation.WaitingTicks.clear(level, net.minecraft.world.level.levelgen.structure.BoundingBox.fromCorners(base.east(3), base.east(4)));
            java.util.List<BlockPos> left = new java.util.ArrayList<>();
            while (ticks.peek() != null) {
                var t = ticks.poll();
                left.add(t.pos().subtract(base));
                if (t.triggerTick() != due) {
                    throw new net.minecraft.gametest.framework.GameTestAssertException("a tick left alone keeps its time");
                }
            }
            if (!left.equals(java.util.List.of(new BlockPos(2, 0, 0), new BlockPos(5, 0, 0)))) {
                throw new net.minecraft.gametest.framework.GameTestAssertException("those outside the area stay, in order: " + left);
            }
        } finally {
            while (ticks.peek() != null) {
                ticks.poll();
            }
            others.forEach(ticks::schedule);
        }
        h.succeed();
    }
}
