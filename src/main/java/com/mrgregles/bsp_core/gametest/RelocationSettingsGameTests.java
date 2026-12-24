package com.mrgregles.bsp_core.gametest;

import com.mrgregles.bsp_core.BSPConfig;
import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.relocation.Box;
import com.mrgregles.bsp_core.relocation.RelocationHandlers;
import com.mrgregles.bsp_core.relocation.RelocationSettings;
import com.mrgregles.bsp_core.relocation.landing.LandingCheck;
import com.mrgregles.bsp_core.relocation.run.Costs;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/**
 * RL-14b: the BASE TELEPORTER page of the admin panel's SETTINGS. Moderators may look and admins save; a bad setting is refused; each
 * saved number reaches what it governs (costs, anchors, charge, range); the not-safe-yet list refuses a base holding a listed mod or
 * block; the network's copy is applied only when it checks out. Every test puts this server's settings back as they were.
 */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class RelocationSettingsGameTests {
    private static final String EMPTY = "empty";
    private static final String BATCH = "relocation_landing"; // an existing batch: a new name reorders every batch

    private static ListTag strings(String... values) {
        ListTag l = new ListTag();
        for (String v : values) {
            l.add(StringTag.valueOf(v));
        }
        return l;
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public static void relocation_settings_page_saves_for_admins_only(GameTestHelper h) {
        CompoundTag before = RelocationSettings.current();
        var player = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        try {
            h.assertTrue(RelocationSettings.act(player, null, false, false) == null, "a player who is not staff gets nothing");
            h.assertTrue("".equals(RelocationSettings.act(player, null, true, false)), "a moderator gets the page");
            CompoundTag edit = before.copy();
            edit.putDouble("maxBlocks", 123_000);
            String refused = RelocationSettings.act(player, edit, true, false);
            h.assertTrue(refused.endsWith("only_admins") && BSPConfig.RELOCATION_MAX_BLOCKS.get() == before.getDouble("maxBlocks"), "a moderator cannot save: " + refused);
            String saved = RelocationSettings.act(player, edit, true, true);
            h.assertTrue(saved.endsWith("msg.saved") && BSPConfig.RELOCATION_MAX_BLOCKS.get() == 123_000, "an admin saves into this server's config: " + saved);
            CompoundTag bad = before.copy();
            bad.putDouble("chargeFloor", 500);
            bad.putDouble("chargeMax", 100);
            h.assertTrue(RelocationSettings.act(player, bad, true, true).endsWith("msg.floor"), "a shortest charge over the longest is refused");
            CompoundTag badId = before.copy();
            badId.put(RelocationSettings.NOT_SAFE, strings("Not An Id!"));
            h.assertTrue(RelocationSettings.act(player, badId, true, true).contains("msg.not_id"), "a list entry that is no id is refused");
            h.assertTrue(BSPConfig.RELOCATION_MAX_BLOCKS.get() == 123_000, "and refusals change nothing");
        } finally {
            RelocationSettings.apply(before);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public static void relocation_saved_settings_reach_costs_charge_and_range(GameTestHelper h) {
        CompoundTag before = RelocationSettings.current();
        try {
            CompoundTag edit = before.copy();
            edit.putDouble("fePerBlock", 2000);
            edit.putDouble("mbPerBlock", 3);
            edit.putDouble("blocksPerAnchor", 1000);
            edit.putDouble("chargeBase", 10);
            edit.putDouble("chargePerThousand", 2);
            edit.putDouble("chargeMax", 600);
            edit.putDouble("chargeFloor", 5);
            edit.putDouble("baseRange", 800);
            edit.putDouble("rangeCap", 900);
            h.assertTrue(RelocationSettings.check(edit) == null, "the edit is valid: " + RelocationSettings.check(edit));
            RelocationSettings.apply(edit);
            h.assertTrue(Costs.energy(10_000, false) == 20_000_000L && Costs.energy(10_000, true) == 40_000_000L, "energy per block, doubled to another world");
            h.assertTrue(Costs.plasma(10_000, false) == 30_000L, "plasma per block");
            h.assertTrue(Costs.anchors(10_000) == 10, "one anchor per 1,000 blocks: " + Costs.anchors(10_000));
            double s = Costs.chargeSeconds(10_000, 0, false);
            h.assertTrue(Math.abs(s - 30) < 1e-6, "10 s plus 2 s per 1,000 blocks: " + s);
            h.assertTrue(LandingCheck.range(h.getLevel(), null) == 800, "the range without upgrades");
        } finally {
            RelocationSettings.apply(before);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public static void relocation_not_safe_yet_list_refuses_a_base(GameTestHelper h) {
        CompoundTag before = RelocationSettings.current();
        h.setBlock(new BlockPos(2, 1, 2), Blocks.LODESTONE);
        Box box = Box.of(h.getLevel().dimension(), h.absolutePos(new BlockPos(1, 1, 1)), h.absolutePos(new BlockPos(3, 2, 3)));
        Box to = Box.of(h.getLevel().dimension(), h.absolutePos(new BlockPos(1, 1, 11)), h.absolutePos(new BlockPos(3, 2, 13)));
        try {
            h.assertTrue(RelocationHandlers.refusal(h.getLevel(), box, to) == null, "nothing refuses a lodestone at first");
            CompoundTag edit = before.copy();
            edit.put(RelocationSettings.NOT_SAFE, strings("minecraft:lodestone"));
            RelocationSettings.apply(edit);
            String why = RelocationHandlers.refusal(h.getLevel(), box, to);
            h.assertTrue(why != null && why.contains("minecraft:lodestone") && why.contains("not safe"), "a listed block refuses the move: " + why);
            edit.put(RelocationSettings.NOT_SAFE, strings("minecraft"));
            RelocationSettings.apply(edit);
            h.assertTrue(RelocationHandlers.refusal(h.getLevel(), box, to) != null, "a listed mod refuses it too");
            edit.put(RelocationSettings.NOT_SAFE, strings("railcraft"));
            RelocationSettings.apply(edit);
            h.assertTrue(RelocationHandlers.refusal(h.getLevel(), box, to) == null, "another mod's id does not");
        } finally {
            RelocationSettings.apply(before);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public static void relocation_network_settings_apply_only_when_valid(GameTestHelper h) {
        CompoundTag before = RelocationSettings.current();
        try {
            CompoundTag good = before.copy();
            good.putDouble("cooldownMinutes", 45);
            good.put(RelocationSettings.SERVERS, strings("spawn", "events"));
            RelocationSettings.applySnbt(good.toString());
            h.assertTrue(BSPConfig.RELOCATION_COOLDOWN_MINUTES.get() == 45 && BSPConfig.RELOCATION_DISABLED_SERVERS.get().equals(List.of("spawn", "events")),
                    "the network's settings land in this server's config");
            CompoundTag bad = good.copy();
            bad.putDouble("cooldownMinutes", -3);
            RelocationSettings.applySnbt(bad.toString());
            RelocationSettings.applySnbt("{not snbt");
            h.assertTrue(BSPConfig.RELOCATION_COOLDOWN_MINUTES.get() == 45, "a bad or broken copy changes nothing");
        } finally {
            RelocationSettings.apply(before);
        }
        h.succeed();
    }

    /**
     * RL-A6e, RL-14b: every number is checked against its range (one below the least and one above the most each refused), a missing
     * number is refused, the base range may not pass the cap, server names must be names, and a list holds at most 50.
     */
    @GameTest(template = EMPTY, batch = BATCH)
    public static void relocation_settings_check_every_range_the_cap_and_the_lists(GameTestHelper h) {
        CompoundTag good = RelocationSettings.defaults();
        h.assertTrue(RelocationSettings.check(good) == null, "the defaults pass: " + RelocationSettings.check(good));
        String range = "gui.bsp_core.admin.reloc.msg.range";
        double[][] limits = {{1, 100_000_000}, {4, 1024}, {0, 1_000_000}, {0, 1_000_000}, {1, 100_000_000}, {0, 3600}, {0, 3600}, {1, 36000}, {0, 3600},
                {1, 1_000_000}, {0, 1_000_000}, {1, 10_000_000}, {0, 43_200}, {1, 3650}};
        var nums = RelocationSettings.nums();
        h.assertTrue(nums.size() == limits.length, "14 numbers: " + nums.size());
        for (int i = 0; i < nums.size(); i++) {
            String k = nums.get(i).key();
            CompoundTag low = good.copy(), high = good.copy(), gone = good.copy();
            low.putDouble(k, limits[i][0] - 1);
            high.putDouble(k, limits[i][1] + 1);
            gone.remove(k);
            h.assertTrue(range.equals(RelocationSettings.check(low)), k + " below " + limits[i][0] + " is refused: " + RelocationSettings.check(low));
            h.assertTrue(range.equals(RelocationSettings.check(high)), k + " above " + limits[i][1] + " is refused: " + RelocationSettings.check(high));
            h.assertTrue("gui.bsp_core.admin.reloc.msg.missing".equals(RelocationSettings.check(gone)), k + " missing is refused");
        }
        CompoundTag over = good.copy();
        over.putDouble("baseRange", 6000);
        over.putDouble("rangeCap", 5000);
        h.assertTrue("gui.bsp_core.admin.reloc.msg.cap".equals(RelocationSettings.check(over)), "a base range over the cap: " + RelocationSettings.check(over));
        CompoundTag server = good.copy();
        server.put(RelocationSettings.SERVERS, strings("spawn", "not a server!"));
        String s = RelocationSettings.check(server);
        h.assertTrue(s != null && s.startsWith("gui.bsp_core.admin.reloc.msg.not_server|not a server!"), "a server name that is no name: " + s);
        String[] many = new String[51];
        java.util.Arrays.fill(many, "minecraft:stone");
        CompoundTag list = good.copy();
        list.put(RelocationSettings.NOT_SAFE, strings(many));
        h.assertTrue("gui.bsp_core.admin.reloc.msg.list".equals(RelocationSettings.check(list)), "51 entries are too many: " + RelocationSettings.check(list));
        list.put(RelocationSettings.NOT_SAFE, strings(java.util.Arrays.copyOf(many, 50)));
        h.assertTrue(RelocationSettings.check(list) == null, "50 are not");
        h.succeed();
    }
}
