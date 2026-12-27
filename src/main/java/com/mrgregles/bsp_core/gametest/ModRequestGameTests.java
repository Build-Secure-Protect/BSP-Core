package com.mrgregles.bsp_core.gametest;

import com.mojang.authlib.GameProfile;
import com.mrgregles.bsp_core.BSPConfig;
import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.api.BspScores;
import com.mrgregles.bsp_core.api.BspTotems;
import com.mrgregles.bsp_core.api.event.TotemEvent;
import com.mrgregles.bsp_core.registry.ModBlocks;
import com.mrgregles.bsp_core.registry.ModItems;
import com.mrgregles.bsp_core.plasma.PlasmaItems;
import com.mrgregles.bsp_core.plasma.WaveEmitterItem;
import com.mrgregles.bsp_core.projector.TotemProjectorBlockEntity;
import com.mrgregles.bsp_core.totem.ShatterTotemBlockEntity;
import com.mrgregles.bsp_core.totem.TotemAccess;
import com.mrgregles.bsp_core.totem.TotemOwner;
import com.mrgregles.bsp_core.totem.TotemUpgrades;
import com.mrgregles.bsp_core.totem.TotemUpgrades.Buff;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * GameTests for what other BSP mods asked for: the Damage power's bonus (WP-R2), the ingot and plate tags (WP-R3), Fortify's mining
 * slowdown and the Ward's intruders (WP-R5), a besieger's blasts (WP-R9), the points of a tier and what a finished steal says (SU-BC4).
 */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class ModRequestGameTests {
    private static final String EMPTY = "empty", BATCH = "mobile_totems"; // an existing batch: a new batch name reorders every batch
    private static final BlockPos TOTEM = new BlockPos(4, 2, 4);

    private static ShatterTotemBlockEntity totem(GameTestHelper h, UUID owner) {
        h.setBlock(TOTEM, ModBlocks.SHATTER_TOTEM.get());
        ShatterTotemBlockEntity be = (ShatterTotemBlockEntity) h.getBlockEntity(TOTEM);
        be.setOwner(new TotemOwner(owner, "bsp_owner"));
        be.setTier(TotemUpgrades.MAX_TIER);
        return be;
    }

    private static void clear(GameTestHelper h) {
        if (h.getLevel().getBlockEntity(h.absolutePos(TOTEM)) instanceof ShatterTotemBlockEntity be) {
            be.setOwner(null);
        }
        h.setBlock(TOTEM, Blocks.AIR);
    }

    /** The server's players by id: a made-up player in it counts as online. */
    @SuppressWarnings("unchecked")
    private static Map<UUID, ServerPlayer> online(GameTestHelper h) {
        try {
            var f = PlayerList.class.getDeclaredField("playersByUUID");
            f.setAccessible(true);
            return (Map<UUID, ServerPlayer>) f.get(h.getLevel().getServer().getPlayerList());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** What the offhand adds to the player's attack damage, by its own attribute modifiers. */
    private static double melee(ServerPlayer p) {
        return p.getOffhandItem().getAttributeModifiers(EquipmentSlot.OFFHAND).get(Attributes.ATTACK_DAMAGE).stream().mapToDouble(m -> m.getAmount()).sum();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void damage_bonus_is_what_melee_gets(GameTestHelper h) {
        ServerPlayer p = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        double each = BSPConfig.DAMAGE_PER_LEVEL.get();
        h.assertTrue(BspTotems.damageBonus(p) == 0, "nothing with empty hands");
        ItemStack totem = new ItemStack(ModItems.SHATTER_TOTEM.get());
        TotemUpgrades.setLevel(totem, Buff.DAMAGE, 3);
        p.getInventory().add(totem.copy());
        p.setItemInHand(InteractionHand.MAIN_HAND, totem.copy());
        h.assertTrue(BspTotems.damageBonus(p) == 0, "nothing for a totem in the pack or the main hand");
        p.setItemInHand(InteractionHand.OFF_HAND, totem);
        h.assertTrue(BspTotems.damageBonus(p) == each * 3 && melee(p) == each * 3, "level 3 in the offhand: " + BspTotems.damageBonus(p) + ", melee " + melee(p));
        ItemStack cell = new ItemStack(ForgeRegistries.ITEMS.getValue(new ResourceLocation(BSPCore.MODID, "power_cell_3")));
        h.assertTrue(com.mrgregles.bsp_core.api.BspPlasma.stamp(cell, Buff.DAMAGE, 2), "a cell with Damage 2");
        PlasmaItems.setStored(cell, 1000);
        ItemStack emitter = new ItemStack(ForgeRegistries.ITEMS.getValue(new ResourceLocation(BSPCore.MODID, "wave_emitter")));
        WaveEmitterItem.setCell(emitter, cell);
        p.setItemInHand(InteractionHand.OFF_HAND, emitter);
        h.assertTrue(BspTotems.damageBonus(p) == 0 && melee(p) == 0, "nothing from an emitter that is off");
        WaveEmitterItem.setOn(p.getOffhandItem(), true);
        h.assertTrue(BspTotems.damageBonus(p) == each * 2 && melee(p) == each * 2, "level 2 from a running emitter: " + BspTotems.damageBonus(p) + ", melee " + melee(p));
        double was = each;
        try {
            BSPConfig.DAMAGE_PER_LEVEL.set(1.25);
            h.assertTrue(BspTotems.damageBonus(p) == 2.5 && melee(p) == 2.5, "both follow the config: " + BspTotems.damageBonus(p) + ", melee " + melee(p));
        } finally {
            BSPConfig.DAMAGE_PER_LEVEL.set(was);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void ingots_and_the_tetrium_plate_carry_the_shared_tags(GameTestHelper h) {
        for (var e : Map.of("ingots/tetrium", "tetrium_ingot", "ingots/magnatite", "magnatite_ingot", "ingots/charged_magnatite", "charged_magnatite_ingot",
                "ingots/illyrium", "illyrium_ingot", "plates/tetrium", "tetrium_plate",
                "storage_blocks/tetrium", "tetrium_block", "storage_blocks/magnatite", "magnatite_block", "storage_blocks/illyrium", "illyrium_block").entrySet()) {
            h.assertTrue(new ItemStack(ForgeRegistries.ITEMS.getValue(new ResourceLocation(BSPCore.MODID, e.getValue()))).is(tag(e.getKey())), e.getValue() + " is in forge:" + e.getKey());
        }
        var tags = ForgeRegistries.ITEMS.tags();
        for (String metal : List.of("tetrium", "magnatite", "charged_magnatite", "illyrium")) {
            for (String kind : List.of("ores/", "raw_materials/")) {
                h.assertTrue(tags.getTag(tag(kind + metal)).isEmpty(), "nothing is in forge:" + kind + metal + ": no mod doubles the ore");
            }
        }
        h.succeed();
    }

    private static TagKey<net.minecraft.world.item.Item> tag(String path) {
        return TagKey.create(Registries.ITEM, new ResourceLocation("forge", path));
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void fortify_break_speed_is_what_mining_gets(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer owner = MockPlayers.serverPlayer(h, GameType.SURVIVAL), raider = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        try {
            ShatterTotemBlockEntity be = totem(h, owner.getUUID());
            BlockPos at = h.absolutePos(TOTEM).above();
            h.assertTrue(speed(level, at, raider) == 1, "1 without Fortify");
            for (int lvl : new int[] {1, 4, 10}) {
                be.setUpgradeLevel(Buff.FORTIFY, lvl);
                double want = Math.max(BSPConfig.MIN_INTRUDER_MINING_SPEED.get(), BSPConfig.FORTIFY_BREAK_SPEED.get().get(lvl - 1));
                h.assertTrue(want < 1 && speed(level, at, raider) == want, "Fortify " + lvl + " slows to " + want + ": " + speed(level, at, raider));
            }
            h.assertTrue(speed(level, at, owner) == 1, "never the owner");
            h.assertTrue(speed(level, at.offset(Buff.FORTIFY.radius(10) + 1, 0, 0), raider) == 1, "nor a block past its reach");
            raider.getPersistentData().putLong("bsp_core:SiegeUntil", level.getServer().overworld().getGameTime() + 100);
            h.assertTrue(mined(at, raider) == 1, "a raider under Siege mines at full speed");
            h.assertTrue(BspTotems.fortifyBreakSpeedMultiplier(level, at, raider.getUUID()) < 1, "away from this server no Siege is known");
            online(h).put(raider.getUUID(), raider);
            h.assertTrue(speed(level, at, raider) == 1, "online and under Siege: 1");
        } finally {
            online(h).remove(raider.getUUID());
            clear(h);
        }
        h.succeed();
    }

    /** WP-R9: a blast set off by a raider under Siege goes through an enemy's Fortify; anyone else's, and their own on their own totem, does not. */
    @GameTest(template = EMPTY, batch = BATCH)
    public void siege_lets_the_raiders_own_blasts_through_fortify(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer raider = MockPlayers.serverPlayer(h, GameType.SURVIVAL), other = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        try {
            ShatterTotemBlockEntity be = totem(h, UUID.randomUUID());
            be.setUpgradeLevel(Buff.FORTIFY, 10); // saves every block it covers
            h.assertTrue(BspTotems.blastProtection(level, h.absolutePos(TOTEM.east(3))) == 1, "Fortify 10 saves every block");
            h.assertFalse(blownUp(h, raider), "without a Siege Fortify saves the block");
            raider.getPersistentData().putLong("bsp_core:SiegeUntil", level.getServer().overworld().getGameTime() + 100);
            h.assertTrue(blownUp(h, raider), "the besieger's own TNT breaks it");
            h.assertFalse(blownUp(h, other), "another player's does not");
            h.assertFalse(blownUp(h, null), "nor one nobody set off");
            be.setOwner(new TotemOwner(raider.getUUID(), "bsp_owner"));
            h.assertFalse(blownUp(h, raider), "their own totem still protects its base from them");
            be.setOwner(new TotemOwner(UUID.randomUUID(), "bsp_owner"));
            raider.getPersistentData().putLong("bsp_core:SiegeUntil", level.getServer().overworld().getGameTime() - 1);
            h.assertFalse(blownUp(h, raider), "over with the Siege");
        } finally {
            clear(h);
            h.setBlock(TOTEM.east(3), Blocks.AIR);
        }
        h.succeed();
    }

    /** Sets a block of dirt beside the totem and TNT lit by {@code by} against it; whether the dirt went. */
    private static boolean blownUp(GameTestHelper h, @javax.annotation.Nullable ServerPlayer by) {
        ServerLevel level = h.getLevel();
        BlockPos at = TOTEM.east(3);
        h.setBlock(at, Blocks.DIRT);
        var middle = net.minecraft.world.phys.Vec3.atCenterOf(h.absolutePos(at.east()));
        var tnt = new net.minecraft.world.entity.item.PrimedTnt(level, middle.x, middle.y, middle.z, by);
        level.explode(tnt, middle.x, middle.y, middle.z, 3.0F, net.minecraft.world.level.Level.ExplosionInteraction.TNT);
        return h.getBlockState(at).isAir();
    }

    /** The api's answer, checked against what the mining event gives. */
    private static double speed(ServerLevel level, BlockPos at, ServerPlayer p) {
        double says = BspTotems.fortifyBreakSpeedMultiplier(level, at, p.getUUID());
        if (Math.abs(says - mined(at, p)) > 1e-6) {
            throw new net.minecraft.gametest.framework.GameTestAssertException("the api says " + says + " and mining gets " + mined(at, p));
        }
        return says;
    }

    private static double mined(BlockPos at, ServerPlayer p) {
        var e = new PlayerEvent.BreakSpeed(p, Blocks.STONE.defaultBlockState(), 1f, at);
        MinecraftForge.EVENT_BUS.post(e);
        return e.getNewSpeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void ward_intruders_are_those_the_ward_weakens(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        UUID owner = UUID.randomUUID(), friend = UUID.randomUUID(), other = UUID.randomUUID(), stranger = UUID.randomUUID();
        try {
            ShatterTotemBlockEntity be = totem(h, owner);
            BlockPos at = h.absolutePos(TOTEM).east(3);
            h.assertFalse(BspTotems.isWardIntruder(level, at, stranger), "no Ward, no intruders");
            be.setUpgradeLevel(Buff.WARD, 1);
            be.addAccess(friend, "friend");
            be.addAccess(other, "other");
            be.toggleAccess(1, TotemAccess.WARD);
            h.assertTrue(BspTotems.isWardIntruder(level, at, stranger), "a stranger is one, at the edge of the Ward");
            h.assertFalse(BspTotems.isWardIntruder(level, at.east(), stranger), "not a block further");
            h.assertFalse(BspTotems.isWardIntruder(level, at, owner), "the owner is not");
            h.assertFalse(BspTotems.isWardIntruder(level, at, friend), "nor a friend let past the Ward");
            h.assertTrue(BspTotems.isWardIntruder(level, at, other), "a friend without the Ward switch is");
            be.setOwner(null);
            h.assertFalse(BspTotems.isWardIntruder(level, at, stranger), "an unclaimed totem wards off nobody");
        } finally {
            clear(h);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 100)
    public void ward_intruders_of_a_projector(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        UUID owner = UUID.randomUUID(), stranger = UUID.randomUUID();
        h.setBlock(TOTEM, ModBlocks.TOTEM_PROJECTOR.get());
        var access = new com.mrgregles.bsp_core.plasma.PlasmaAccess();
        access.editors.add(owner);
        access.wardSafe.add(owner);
        int[] offer = new int[Buff.values().length];
        offer[Buff.WARD.ordinal()] = 3;
        offer[Buff.FORTIFY.ordinal()] = 2;
        BlockPos at = h.absolutePos(TOTEM).east(2);
        h.onEachTick(() -> feedWard(h, offer, access));
        h.succeedWhen(() -> {
            TotemProjectorBlockEntity p = (TotemProjectorBlockEntity) h.getBlockEntity(TOTEM);
            h.assertTrue(p.level(Buff.WARD) > 0, "the projector gives out Ward");
            h.assertTrue(BspTotems.isWardIntruder(level, at, stranger), "a stranger is an intruder in it");
            h.assertFalse(BspTotems.isWardIntruder(level, at, owner), "an owner of the totem behind it is not");
            h.assertTrue(p.level(Buff.FORTIFY) > 0 && fortifies(h, null) && fortifies(h, owner) && !fortifies(h, stranger), "its Fortify is the owner's: under Siege a stranger's blast passes it, the owner's does not");
        });
    }

    /** Whether the projector's Fortify is among the cubes in force, all of them or those {@code only} is an owner of. */
    private static boolean fortifies(GameTestHelper h, @javax.annotation.Nullable UUID only) {
        return com.mrgregles.bsp_core.totem.TotemAuras.fortifyCubes(h.getLevel(), only).stream().anyMatch(c -> c.centre().equals(h.absolutePos(TOTEM)));
    }

    private static void feedWard(GameTestHelper h, int[] offer, com.mrgregles.bsp_core.plasma.PlasmaAccess access) {
        if (h.getBlockEntity(TOTEM) instanceof TotemProjectorBlockEntity p) {
            p.feed(h.absolutePos(TOTEM.below()), offer, 0, p.need(), access, null);
            for (Buff b : List.of(Buff.WARD, Buff.FORTIFY)) {
                if (p.chosenLevel(b) == 0) {
                    p.toggle(List.of(TotemProjectorBlockEntity.SENDABLE).indexOf(b));
                }
            }
            p.power(true);
        }
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void tier_points_are_the_boards(GameTestHelper h) {
        List<? extends Integer> want = BSPConfig.SCORE_TIER_POINTS.get();
        for (int tier = 1; tier <= 5; tier++) {
            h.assertTrue(BspScores.tierPoints(tier) == want.get(tier - 1), "Tier " + tier + " is worth " + want.get(tier - 1) + ": " + BspScores.tierPoints(tier));
        }
        h.assertTrue(BspScores.tierPoints(0) == 0 && BspScores.tierPoints(6) == 0 && BspScores.tierPoints(-1) == 0, "0 for what is no tier");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void a_steal_ended_says_the_tier_and_the_operator(GameTestHelper h) {
        ServerPlayer thief = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        List<TotemEvent.StealEnded> ended = new ArrayList<>();
        BlockPos at = h.absolutePos(TOTEM);
        Consumer<TotemEvent.StealEnded> listener = e -> {
            if (e.getWhere().pos().equals(at)) {
                ended.add(e);
            }
        };
        MinecraftForge.EVENT_BUS.addListener(listener);
        try {
            ShatterTotemBlockEntity be = totem(h, UUID.randomUUID());
            be.setTier(2); // Tier III, counted from 0
            thief.setPos(at.getX() + 1.5, at.getY(), at.getZ() + 0.5);
            be.tryStartSteal(thief);
            be.adminCancelSteal();
            be.tryStartSteal(thief);
            h.assertTrue(be.finishStealBy(thief), "a steal stood out");
            be.setOwner(new TotemOwner(UUID.randomUUID(), "bsp_owner"));
            be.tryStartSteal(thief);
            online(h).put(thief.getUUID(), thief);
            h.assertTrue(be.adminFinishSteal("bsp_admin"), "a steal finished by an operator");
            h.assertTrue(ended.size() == 3 && ended.stream().allMatch(e -> e.getTier() == 3), "three steals of a Tier III totem: " + ended.stream().map(TotemEvent.StealEnded::getTier).toList());
            h.assertTrue(!ended.get(0).isSuccess() && !ended.get(0).isByOperator() && ended.get(1).isSuccess() && !ended.get(1).isByOperator() && ended.get(1).getOperator() == null,
                    "the first failed, the second was the thief's own");
            h.assertTrue(ended.get(2).isSuccess() && ended.get(2).isByOperator() && "bsp_admin".equals(ended.get(2).getOperator()), "the third was the operator's: " + ended.get(2).getOperator());
        } finally {
            MinecraftForge.EVENT_BUS.unregister(listener);
            online(h).remove(thief.getUUID());
            clear(h);
        }
        h.succeed();
    }
}
