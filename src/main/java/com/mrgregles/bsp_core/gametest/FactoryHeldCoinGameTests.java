package com.mrgregles.bsp_core.gametest;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.coin.CoinFactoryBlock;
import com.mrgregles.bsp_core.coin.CoinFactoryBlockEntity;
import com.mrgregles.bsp_core.coin.CoinStamp;
import com.mrgregles.bsp_core.coin.CoinTier;
import com.mrgregles.bsp_core.registry.ModBlocks;
import com.mrgregles.bsp_core.registry.ModItems;
import com.mrgregles.bsp_core.team.Teams;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** GameTests for the coin a Coin Factory slice has in its press: breaking the slice gives back what it took, once, with everything in its slots. */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class FactoryHeldCoinGameTests {
    private static final String EMPTY = "empty", BATCH = "factory_held";
    private static final BlockPos C = new BlockPos(4, 1, 3);
    private static final CoinTier TIER = CoinTier.COPPER;

    private static CoinFactoryBlockEntity slice(GameTestHelper h, ServerPlayer owner) {
        h.setBlock(C, ModBlocks.COIN_FACTORY.get().defaultBlockState().setValue(CoinFactoryBlock.FACING, Direction.NORTH));
        h.setBlock(C.south(), ModBlocks.FACTORY_FRAME.get());
        h.setBlock(C.south(2), ModBlocks.FACTORY_BLANK_HATCH.get());
        h.setBlock(C.above(), ModBlocks.FACTORY_FRAME.get());
        h.setBlock(C.above().south(), ModBlocks.FACTORY_PRESS.get());
        h.setBlock(C.above().south(2), ModBlocks.FACTORY_POWER_PORT.get());
        CoinFactoryBlockEntity f = (CoinFactoryBlockEntity) h.getBlockEntity(C);
        f.setOwner(owner);
        f.checkStructure();
        h.assertTrue(f.isFormed(), "the slice is complete");
        for (int i = 0; i < 1000 && f.poolStored() < TIER.energyPerCoin(); i++) {
            f.poolReceive(Integer.MAX_VALUE, false);
        }
        return f;
    }

    /** Lays {@code in} in the blank slot and runs the press to {@code part} of a full press. */
    private static void press(CoinFactoryBlockEntity f, ItemStack in, double part) {
        f.getItems().setStackInSlot(CoinFactoryBlockEntity.SLOT_INPUT, in);
        long t0 = System.currentTimeMillis();
        f.advance(t0);
        f.advance(t0 + (long) (TIER.pressMillis() * part));
    }

    private static List<ItemStack> broken(GameTestHelper h) {
        AABB box = new AABB(h.absolutePos(C)).inflate(3);
        h.getLevel().getEntitiesOfClass(ItemEntity.class, box).forEach(ItemEntity::discard);
        h.setBlock(C, Blocks.AIR);
        List<ItemEntity> found = h.getLevel().getEntitiesOfClass(ItemEntity.class, box);
        List<ItemStack> out = found.stream().map(ItemEntity::getItem).toList();
        found.forEach(ItemEntity::discard);
        return out;
    }

    private static int count(List<ItemStack> items, java.util.function.Predicate<ItemStack> which) {
        return items.stream().filter(which).mapToInt(ItemStack::getCount).sum();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void a_slice_broken_mid_press_drops_its_blank(GameTestHelper h) {
        CoinFactoryBlockEntity f = slice(h, MockPlayers.serverPlayer(h, GameType.SURVIVAL));
        ItemStack blanks = new ItemStack(ModItems.BLANKS.get(TIER).get(), 3);
        press(f, blanks, 0.4);
        h.assertTrue(f.getJobTier() == TIER && f.getItems().getStackInSlot(CoinFactoryBlockEntity.SLOT_INPUT).getCount() == 2, "one blank is in the press");
        f.load(f.saveWithoutMetadata()); // it survives a restart
        List<ItemStack> got = broken(h);
        h.assertTrue(count(got, s -> s.is(blanks.getItem())) == 3 && count(got, s -> true) == 3, "all three blanks drop: " + got);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void a_slice_broken_mid_re_press_drops_the_coin_as_it_was(GameTestHelper h) {
        ServerPlayer owner = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        try {
            h.assertTrue(Teams.create(owner, "Held " + Long.toString(System.nanoTime() % 1_000_000_000L, 36), ChatFormatting.AQUA).ok(), "a team is made");
            CoinFactoryBlockEntity f = slice(h, owner);
            press(f, CoinStamp.stamp(new ItemStack(TIER.coin()), null), 0.2);
            h.assertTrue(f.isRepressing(), "the coin is being re-pressed");
            List<ItemStack> got = broken(h);
            h.assertTrue(count(got, s -> true) == 1 && CoinStamp.NONE.equals(CoinStamp.of(got.get(0))), "the coin drops with its old stamp: " + got);
        } finally {
            Teams.disband(owner);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void a_finished_coin_waiting_for_the_tray_drops_too(GameTestHelper h) {
        CoinFactoryBlockEntity f = slice(h, MockPlayers.serverPlayer(h, GameType.SURVIVAL));
        press(f, new ItemStack(ModItems.BLANKS.get(TIER).get()), 0.4);
        ItemStack tray = f.pressed(TIER);
        int full = tray.getMaxStackSize();
        f.getItems().setStackInSlot(CoinFactoryBlockEntity.SLOT_OUTPUT, tray.copyWithCount(full));
        long t0 = System.currentTimeMillis() + 10L * TIER.pressMillis();
        f.advance(t0);
        h.assertTrue(f.progressFraction() >= 1f, "finished, with no room on the tray");
        List<ItemStack> got = broken(h);
        h.assertTrue(count(got, s -> s.is(TIER.coin())) == full + 1 && count(got, s -> true) == full + 1, "the tray and the coin in the press drop: " + got);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void an_idle_slice_drops_only_its_slots(GameTestHelper h) {
        CoinFactoryBlockEntity f = slice(h, MockPlayers.serverPlayer(h, GameType.SURVIVAL));
        press(f, new ItemStack(ModItems.BLANKS.get(TIER).get()), 1.5);
        h.assertTrue(f.getJobTier() == null, "the press is done and empty");
        List<ItemStack> got = broken(h);
        h.assertTrue(count(got, s -> s.is(TIER.coin())) == 1 && count(got, s -> true) == 1, "only the finished coin: " + got);
        h.succeed();
    }
}
