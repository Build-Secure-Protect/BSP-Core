package com.mrgregles.bsp_core.gametest;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.registry.ModBlocks;
import com.mrgregles.bsp_core.relocation.Box;
import com.mrgregles.bsp_core.relocation.machine.CoreStructures;
import com.mrgregles.bsp_core.relocation.machine.RelocationCoreBlock;
import com.mrgregles.bsp_core.relocation.machine.RelocationCoreBlockEntity;
import com.mrgregles.bsp_core.relocation.run.RelocationRun;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.Arrays;
import java.util.List;

/**
 * GameTests for the countdown and the public screen (RL-12): the boss bar shows to the core's team near either place only (Q55); the
 * screen grows over Display Panels joined in the plane of the core's front (Q72) and clients are told the charge's state and end.
 */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class RelocationCountdownGameTests {
    private static final String EMPTY = "empty";
    private static final String BATCH = "relocation_countdown";

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new GameTestAssertException(what);
        }
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 40)
    public static void relocation_the_boss_bar_is_for_the_team_nearby(GameTestHelper h) {
        ServerPlayer owner = MockPlayers.serverPlayer(h, GameType.SURVIVAL), stranger = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        Box region = Box.of(h.getLevel().dimension(), h.absolutePos(new BlockPos(1, 1, 1)), h.absolutePos(new BlockPos(3, 3, 3)));
        owner.setPos(Vec3.atCenterOf(h.absolutePos(new BlockPos(2, 2, 6))));
        stranger.setPos(owner.position());
        List<ServerPlayer> see = RelocationRun.barViewers(h.getLevel().getServer(), owner.getUUID(), List.of(owner, stranger), region, null);
        check(see.equals(List.of(owner)), "the owner sees it, a stranger standing beside them does not");
        owner.setPos(Vec3.atCenterOf(h.absolutePos(new BlockPos(2, 2, 80))));
        check(RelocationRun.barViewers(h.getLevel().getServer(), owner.getUUID(), List.of(owner), region, null).isEmpty(), "not from 77 blocks away");
        Box landing = Box.of(h.getLevel().dimension(), h.absolutePos(new BlockPos(1, 1, 70)), h.absolutePos(new BlockPos(3, 3, 72)));
        check(RelocationRun.barViewers(h.getLevel().getServer(), owner.getUUID(), List.of(owner), region, landing).equals(List.of(owner)), "but near the landing, yes");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 100)
    public static void relocation_the_public_screen_grows_over_display_panels(GameTestHelper h) {
        var state = ModBlocks.RELOCATION_CORE.get().defaultBlockState().setValue(RelocationCoreBlock.FACING, Direction.NORTH);
        BlockPos c = new BlockPos(3, 2, 3);
        h.setBlock(c, state.setValue(RelocationCoreBlock.HALF, DoubleBlockHalf.LOWER));
        h.setBlock(c.above(), state.setValue(RelocationCoreBlock.HALF, DoubleBlockHalf.UPPER));
        // facing north, the viewer's right is west: panels to the west of the core and above it, in its front plane
        h.setBlock(c.west(), ModBlocks.DISPLAY_PANEL.get());
        h.setBlock(c.west().above(), ModBlocks.DISPLAY_PANEL.get());
        h.setBlock(c.above(2), ModBlocks.DISPLAY_PANEL.get());
        h.setBlock(c.south(), ModBlocks.DISPLAY_PANEL.get()); // behind the core: not in the front plane
        RelocationCoreBlockEntity be = (RelocationCoreBlockEntity) h.getBlockEntity(c);
        h.startSequence()
                .thenWaitUntil(() -> check(CoreStructures.get(h.getLevel(), h.absolutePos(c)) != null, "the machine is walked"))
                .thenExecute(() -> {
                    int[] r = be.screenRect();
                    check(Arrays.equals(r, new int[]{0, 0, 1, 2}), "two columns wide (the core and the panels to its right), three high: " + Arrays.toString(r));
                    be.showRun("CHARGING", h.getLevel().getGameTime() + 600, 600);
                    CompoundTag t = be.getUpdateTag();
                    check("CHARGING".equals(t.getString("ScreenState")) && t.getInt("ScreenTotal") == 600 && t.getLong("ScreenEnd") > h.getLevel().getGameTime(),
                            "clients are told the charge and its end");
                    check(Arrays.equals(t.getIntArray("ScreenRect"), new int[]{0, 0, 1, 2}), "and the screen's size");
                })
                .thenSucceed();
    }

    /** RL-A6e, Q72: the public screen grows over Display Panels up to 5 wide and 3 high, however many there are. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 100)
    public static void relocation_the_public_screen_stops_at_five_by_three(GameTestHelper h) {
        var state = ModBlocks.RELOCATION_CORE.get().defaultBlockState().setValue(RelocationCoreBlock.FACING, Direction.NORTH);
        BlockPos c = new BlockPos(8, 2, 3);
        h.setBlock(c, state.setValue(RelocationCoreBlock.HALF, DoubleBlockHalf.LOWER));
        h.setBlock(c.above(), state.setValue(RelocationCoreBlock.HALF, DoubleBlockHalf.UPPER));
        for (int w = 0; w < 8; w++) { // a wall of panels 8 wide and 5 high in the core's front plane (facing north, its right is west)
            for (int y = 0; y < 5; y++) {
                if (w > 0 || y > 1) {
                    h.setBlock(c.west(w).above(y), ModBlocks.DISPLAY_PANEL.get());
                }
            }
        }
        RelocationCoreBlockEntity be = (RelocationCoreBlockEntity) h.getBlockEntity(c);
        h.succeedWhen(() -> {
            var s = CoreStructures.get(h.getLevel(), h.absolutePos(c));
            check(s != null && s.parts(h.getLevel(), com.mrgregles.bsp_core.relocation.machine.PartKind.DISPLAY).size() == 38, "38 panels joined");
            int[] r = be.screenRect();
            check(r[2] - r[0] == 4 && r[3] - r[1] == 2, "5 wide and 3 high at most: " + Arrays.toString(r));
        });
    }
}
