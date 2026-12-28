package com.mrgregles.bsp_core.gametest;

import com.mrgregles.bsp_core.BSPConfig;
import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.api.BspTotems;
import com.mrgregles.bsp_core.chunk.ChunkLedger;
import com.mrgregles.bsp_core.chunk.ChunkLoading;
import com.mrgregles.bsp_core.compass.TotemCompassItem;
import com.mrgregles.bsp_core.compat.BspMobileBridge;
import com.mrgregles.bsp_core.data.TotemLedger;
import com.mrgregles.bsp_core.menu.ShatterTotemMenu;
import com.mrgregles.bsp_core.plasma.PlasmaAccess;
import com.mrgregles.bsp_core.projector.TotemProjectorBlockEntity;
import com.mrgregles.bsp_core.registry.ModBlocks;
import com.mrgregles.bsp_core.registry.ModItems;
import com.mrgregles.bsp_core.totem.RecallService;
import com.mrgregles.bsp_core.totem.ShatterTotemBlockEntity;
import com.mrgregles.bsp_core.totem.TotemAccess;
import com.mrgregles.bsp_core.totem.TotemAuras;
import com.mrgregles.bsp_core.totem.TotemOwner;
import com.mrgregles.bsp_core.totem.TotemRadiation;
import com.mrgregles.bsp_core.totem.TotemUpgrades;
import com.mrgregles.bsp_core.totem.TotemUpgrades.Buff;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * GameTests for BSP-Mobile's three requests: distances round a totem or Projector aboard a construct are measured where the construct
 * is (M-R1), the friends lookup (M-R2) and the blast protection of a block (MR-B1). BSP-Mobile is not loaded here: a
 * {@link StandInConstruct} answers in its place, through the same lookup by name.
 */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class MobileTotemGameTests {
    private static final String EMPTY = "empty", BATCH = "mobile_totems";
    private static final BlockPos TOTEM = new BlockPos(4, 2, 4);
    /** How far from its blocks a construct is drawn: past every reach there is, and away from the other tests. */
    private static final BlockPos AWAY = new BlockPos(40_000, 20, 7_000);

    private static ShatterTotemBlockEntity totem(GameTestHelper h, BlockPos rel, UUID owner, Object... levels) {
        h.setBlock(rel, ModBlocks.SHATTER_TOTEM.get());
        ShatterTotemBlockEntity be = (ShatterTotemBlockEntity) h.getBlockEntity(rel);
        be.setOwner(new TotemOwner(owner, "bsp_owner"));
        be.setTier(TotemUpgrades.MAX_TIER);
        for (int i = 0; i < levels.length; i += 2) {
            be.setUpgradeLevel((Buff) levels[i], (Integer) levels[i + 1]);
        }
        return be;
    }

    /** Takes the totem away without an owner, so it is not sent back to its made-up owner. */
    private static void clear(GameTestHelper h, BlockPos rel) {
        if (h.getLevel().getBlockEntity(h.absolutePos(rel)) instanceof ShatterTotemBlockEntity be) {
            be.setOwner(null);
        }
        h.setBlock(rel, Blocks.AIR);
    }

    private static ServerPlayer playerAt(GameTestHelper h, BlockPos world) {
        ServerPlayer p = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        stand(p, world);
        return p;
    }

    private static void stand(ServerPlayer p, BlockPos world) {
        p.setPos(world.getX() + 0.5, world.getY(), world.getZ() + 0.5);
    }

    /** The server's players by id: a made-up player in it counts as online (a steal and a Recall look there). */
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

    private static StandInConstruct construct(GameTestHelper h) {
        return StandInConstruct.of(h, TOTEM.offset(-2, -1, -2), TOTEM.offset(2, 3, 2), AWAY);
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void mobile_positions_are_found_by_name_and_leave_land_alone(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos aboard = h.absolutePos(TOTEM), land = h.absolutePos(TOTEM.offset(10, 0, 0));
        h.assertTrue(BspMobileBridge.find("com.mrgregles.bsp_core.gametest.NoSuchPositions") == null, "a class that is not there gives nothing");
        h.assertTrue(BspMobileBridge.find(BSPCore.class.getName()) == null, "nor one without the calls");
        try (StandInConstruct c = construct(h)) {
            h.assertTrue(BspMobileBridge.world(level, aboard).equals(aboard.offset(AWAY)), "a block aboard is where the construct is");
            h.assertTrue(BspMobileBridge.centre(level, aboard).equals(Vec3.atCenterOf(aboard.offset(AWAY))), "and so is its centre");
            h.assertTrue(BspMobileBridge.world(level, land) == land, "a block on land is where it is");
        }
        h.assertTrue(BspMobileBridge.world(level, aboard) == aboard || net.minecraftforge.fml.ModList.get().isLoaded(BspMobileBridge.MOD_ID),
                "without BSP-Mobile every position is handed back untouched");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void mobile_totem_is_stolen_where_the_construct_is(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        int r = BSPConfig.STEAL_RADIUS.get();
        ServerPlayer thief = playerAt(h, h.absolutePos(TOTEM.east(4))); // on land, 4 blocks from the totem's own place
        try (StandInConstruct c = construct(h)) {
            ShatterTotemBlockEntity be = totem(h, TOTEM, UUID.randomUUID());
            online(h).put(thief.getUUID(), thief);
            be.tryStartSteal(thief);
            h.assertTrue(be.getSteal().isEmpty(), "no steal from beside the block in the shipyard");
            BlockPos drawn = c.drawn(h, TOTEM);
            stand(thief, drawn.east(r + 1));
            be.tryStartSteal(thief);
            h.assertTrue(be.getSteal().isEmpty(), "nor from a block past the radius round the construct");
            stand(thief, drawn.east(r - 1));
            be.tryStartSteal(thief);
            h.assertTrue(be.getSteal().isPresent(), "a steal starts within the radius of where the construct is");
            be.serverTick(level);
            int left = be.getSteal().get().ticksLeft();
            h.assertFalse(be.getSteal().get().outside(), "the thief is inside");

            c.fly(AWAY.offset(200, 0, 0));
            be.serverTick(level);
            h.assertTrue(be.getSteal().get().outside() && be.getSteal().get().ticksLeft() == left, "the construct flies off without the thief: the steal waits");
            stand(thief, c.drawn(h, TOTEM).above(2));
            be.serverTick(level);
            h.assertTrue(!be.getSteal().get().outside() && be.getSteal().get().ticksLeft() == left - 1, "a thief who rides along steals on");

            var listed = BspTotems.stealsAnywhere(level.getServer(), be.getOwner().orElseThrow().uuid());
            h.assertTrue(listed.size() == 1 && listed.get(0).pos().equals(c.drawn(h, TOTEM)), "the raid rules hear where the construct is: " + listed);
            h.assertTrue(BspTotems.thiefAt(level, h.absolutePos(TOTEM)).isPresent(), "and the block is still found at its own place");
        } finally {
            online(h).remove(thief.getUUID());
            clear(h, TOTEM);
        }
        h.succeed();
    }

    /** What the owner is told about a totem aboard names the place of the construct: the steal warning, Discord, the Alarm and Sentinel's strip. */
    @GameTest(template = EMPTY, batch = BATCH)
    public void alerts_name_the_place_of_the_construct(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        List<net.minecraft.network.protocol.Packet<?>> told = new java.util.ArrayList<>();
        List<com.mrgregles.bsp_core.discord.DiscordAlert> discord = new java.util.ArrayList<>();
        com.mrgregles.bsp_core.discord.AlertSender recorder = discord::add;
        ServerPlayer owner = MockPlayers.recorded(h, GameType.SURVIVAL, told), thief = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        com.mrgregles.bsp_core.discord.DiscordAlerts.listen(recorder);
        try (StandInConstruct c = construct(h)) {
            online(h).put(owner.getUUID(), owner);
            online(h).put(thief.getUUID(), thief);
            present(level).add(thief);
            ShatterTotemBlockEntity be = totem(h, TOTEM, owner.getUUID(), Buff.ALARM, 1, Buff.SENTINEL, 1, Buff.HERALD, 1);
            BlockPos drawn = c.drawn(h, TOTEM);
            stand(thief, drawn.east());
            be.tryStartSteal(thief);
            h.assertTrue(MockPlayers.places(told, "message.bsp_core.steal.warning").equals(List.of(drawn)), "the steal warning: " + MockPlayers.places(told, "message.bsp_core.steal.warning"));
            intruders(be, level);
            h.assertTrue(MockPlayers.places(told, "message.bsp_core.alarm").equals(List.of(drawn)), "the Alarm: " + MockPlayers.places(told, "message.bsp_core.alarm"));
            var strip = strips(told);
            h.assertTrue(strip.size() == 1 && strip.get(0).totem().equals(drawn) && strip.get(0).intruders().size() == 1, "Sentinel's strip: " + strip);

            c.fly(AWAY.offset(30, 0, 0));
            BlockPos later = c.drawn(h, TOTEM);
            stand(thief, later.east());
            told.clear();
            intruders(be, level);
            strip = strips(told);
            h.assertTrue(strip.size() == 2 && strip.get(0).totem().equals(drawn) && strip.get(0).intruders().isEmpty() && strip.get(0).thief().isEmpty()
                    && strip.get(1).totem().equals(later) && strip.get(1).intruders().size() == 1, "the construct flew on: the old strip goes, the new one comes: " + strip);
            told.clear();
            intruders(be, level);
            h.assertTrue(strips(told).size() == 1, "standing still, one strip at a time: " + strips(told));

            h.setBlock(TOTEM, Blocks.AIR); // ends the steal
            var direct = discord.stream().filter(a -> owner.getUUID().equals(a.player())).toList();
            h.assertTrue(direct.size() == 2, "Discord's warning and the outcome: " + direct);
            h.assertTrue(at(direct.get(0)).equals(drawn) && at(direct.get(1)).equals(later), "each says where the construct was then: " + direct);
        } finally {
            com.mrgregles.bsp_core.discord.DiscordAlerts.stopListening(recorder);
            present(level).remove(thief);
            online(h).remove(thief.getUUID());
            online(h).remove(owner.getUUID());
            clear(h, TOTEM);
        }
        h.succeed();
    }

    /** A Coin Vault aboard whose lock is picked, and what refuses a base's jump while its totem or forge is being stolen, name the construct's place. */
    @GameTest(template = EMPTY, batch = BATCH)
    public void the_vault_alarm_and_a_refused_jump_name_the_place_of_the_construct(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        List<net.minecraft.network.protocol.Packet<?>> told = new java.util.ArrayList<>();
        ServerPlayer owner = MockPlayers.recorded(h, GameType.SURVIVAL, told), thief = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        BlockPos at = TOTEM.east(), forgeAt = TOTEM.west();
        try (StandInConstruct c = construct(h)) {
            online(h).put(owner.getUUID(), owner);
            online(h).put(thief.getUUID(), thief);
            h.setBlock(at, ModBlocks.COIN_VAULT.get());
            var vault = (com.mrgregles.bsp_core.vault.CoinVaultBlockEntity) h.getBlockEntity(at);
            vault.setOwner(owner);
            var tag = vault.saveWithoutMetadata();
            tag.putInt("Alarm", 1);
            vault.load(tag);
            vault.startPick(thief);
            h.assertTrue(MockPlayers.places(told, "message.bsp_core.vault.alarm").equals(List.of(c.drawn(h, at))), "the vault's alarm: " + MockPlayers.places(told, "message.bsp_core.vault.alarm"));

            ShatterTotemBlockEntity be = totem(h, TOTEM, owner.getUUID());
            stand(thief, c.drawn(h, TOTEM).east());
            be.tryStartSteal(thief);
            var box = com.mrgregles.bsp_core.relocation.Box.of(level.dimension(), h.absolutePos(TOTEM), h.absolutePos(TOTEM));
            var to = box.offset(new net.minecraft.core.Vec3i(0, 40, 0));
            String why = com.mrgregles.bsp_core.relocation.RelocationHandlers.refusal(level, box, to);
            h.assertTrue(("The Shatter Totem at " + c.drawn(h, TOTEM).toShortString() + " is being stolen.").equals(why), "the totem's: " + why);

            h.setBlock(forgeAt, ModBlocks.TOTEM_FORGE.get());
            var steal = com.mrgregles.bsp_core.machine.TotemForgeBlockEntity.class.getDeclaredField("steal");
            steal.setAccessible(true);
            steal.set(h.getBlockEntity(forgeAt), be.getSteal().get());
            var forge = com.mrgregles.bsp_core.relocation.Box.of(level.dimension(), h.absolutePos(forgeAt), h.absolutePos(forgeAt));
            why = com.mrgregles.bsp_core.relocation.RelocationHandlers.refusal(level, forge, forge.offset(new net.minecraft.core.Vec3i(0, 40, 0)));
            steal.set(h.getBlockEntity(forgeAt), null);
            h.assertTrue(("The Totem Forge at " + c.drawn(h, forgeAt).toShortString() + " is being stolen.").equals(why), "the forge's: " + why);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        } finally {
            clear(h, TOTEM);
            h.setBlock(at, Blocks.AIR);
            h.setBlock(forgeAt, Blocks.AIR);
            online(h).remove(thief.getUUID());
            online(h).remove(owner.getUUID());
        }
        h.succeed();
    }

    /** The admin panel's list, the admin's look at a player's score and a decoy's message name the construct's place too; on land nothing changes. */
    @GameTest(template = EMPTY, batch = BATCH)
    public void lists_and_the_decoy_name_the_place_of_the_construct(GameTestHelper h) {
        MinecraftServer server = h.getLevel().getServer();
        List<net.minecraft.network.protocol.Packet<?>> told = new java.util.ArrayList<>();
        ServerPlayer owner = MockPlayers.recorded(h, GameType.SURVIVAL, told), thief = playerAt(h, h.absolutePos(TOTEM.east(3)));
        BlockPos land = TOTEM.offset(8, 0, 0), decoy = TOTEM.east();
        try (StandInConstruct c = construct(h)) {
            online(h).put(owner.getUUID(), owner);
            totem(h, TOTEM, owner.getUUID());
            totem(h, land, owner.getUUID());
            Set<BlockPos> listed = new java.util.HashSet<>();
            for (var s : com.mrgregles.bsp_core.score.ScoreService.spots(server)) {
                if (s.owner().equals(owner.getUUID())) {
                    listed.add(s.pos());
                }
            }
            h.assertTrue(listed.equals(Set.of(c.drawn(h, TOTEM), h.absolutePos(land))), "one aboard and one on land: " + listed);

            h.setBlock(decoy, ModBlocks.DECOY_TOTEM.get());
            var be = (com.mrgregles.bsp_core.decoy.DecoyTotemBlockEntity) h.getBlockEntity(decoy);
            be.setOwner(owner);
            CompoundTag on = be.saveWithoutMetadata();
            on.putBoolean("Powered", true); // as with redstone beside it
            be.load(on);
            be.stealAttempt(thief);
            var places = MockPlayers.places(told, "message.bsp_core.decoy.triggered");
            places.addAll(MockPlayers.places(told, "message.bsp_core.decoy.broken"));
            h.assertTrue(places.equals(List.of(c.drawn(h, decoy))), "the decoy's message: " + places);
        } finally {
            online(h).remove(owner.getUUID());
            clear(h, TOTEM);
            clear(h, land);
            h.setBlock(decoy, Blocks.AIR);
        }
        h.succeed();
    }

    private static BlockPos at(com.mrgregles.bsp_core.discord.DiscordAlert a) {
        return new BlockPos(a.x(), a.y(), a.z());
    }

    /** The level's own list of players, where a mock player has to be to count as an intruder. */
    @SuppressWarnings("unchecked")
    private static List<ServerPlayer> present(ServerLevel level) {
        try {
            var f = ServerLevel.class.getDeclaredField("players");
            f.setAccessible(true);
            return (List<ServerPlayer>) f.get(level);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The once-a-second look for intruders, now. */
    private static void intruders(ShatterTotemBlockEntity be, ServerLevel level) {
        try {
            var m = ShatterTotemBlockEntity.class.getDeclaredMethod("intruderTick", ServerLevel.class);
            m.setAccessible(true);
            m.invoke(be, level);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Sentinel's packets among {@code sent}: those that read back as one, to the last byte. */
    private static List<com.mrgregles.bsp_core.network.SentinelPacket> strips(List<net.minecraft.network.protocol.Packet<?>> sent) {
        List<com.mrgregles.bsp_core.network.SentinelPacket> out = new java.util.ArrayList<>();
        for (var packet : List.copyOf(sent)) {
            if (packet instanceof net.minecraft.network.protocol.game.ClientboundCustomPayloadPacket p) {
                var buf = p.getData();
                try {
                    buf.readUnsignedByte(); // the message's number on the channel
                    var strip = com.mrgregles.bsp_core.network.SentinelPacket.decode(buf);
                    if (!buf.isReadable() && strip.dimension().startsWith("minecraft:")) {
                        out.add(strip);
                    }
                } catch (RuntimeException notOne) {
                    // another message
                }
            }
        }
        return out;
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void mobile_totem_screen_reaches_from_the_construct(GameTestHelper h) {
        ServerPlayer p = playerAt(h, h.absolutePos(TOTEM.east(3)));
        try (StandInConstruct c = construct(h)) {
            totem(h, TOTEM, p.getUUID());
            ShatterTotemMenu menu = new ShatterTotemMenu(1, p.getInventory(), h.absolutePos(TOTEM));
            h.assertFalse(menu.stillValid(p), "closed for a player beside the block in the shipyard");
            stand(p, c.drawn(h, TOTEM).east(3));
            h.assertTrue(menu.stillValid(p), "open for one beside the construct");
            c.fly(AWAY.offset(0, 0, 50));
            h.assertFalse(menu.stillValid(p), "closed as the construct leaves");
        } finally {
            clear(h, TOTEM);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void mobile_totem_auras_reach_round_the_construct(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        UUID owner = UUID.randomUUID();
        BlockPos raw = h.absolutePos(TOTEM), land = h.absolutePos(TOTEM.offset(3, 0, 0));
        try (StandInConstruct c = construct(h)) {
            ShatterTotemBlockEntity be = totem(h, TOTEM, owner, Buff.FORTIFY, 3, Buff.HARVEST, 1, Buff.TRIPWIRE, 1, Buff.SANCTUARY, 1);
            int r = Buff.FORTIFY.radius(3);
            BlockPos drawn = c.drawn(h, TOTEM);
            h.assertTrue(TotemAuras.fortifyLevelAt(level, drawn.offset(r, -r, r), (UUID) null) == 3, "Fortify covers the land round the construct, to the corner");
            h.assertTrue(TotemAuras.fortifyLevelAt(level, drawn.offset(r + 1, 0, 0), (UUID) null) == 0, "and no further");
            h.assertTrue(TotemAuras.fortifyLevelAt(level, raw.above(), (UUID) null) == 3, "a block aboard is covered too: both are measured where they are drawn");
            h.assertTrue(TotemAuras.fortifyLevelAt(level, land, (UUID) null) == 0, "a block on land beside the totem's own place is not");
            h.assertTrue(TotemAuras.fortifyLevelAt(level, drawn, owner) == 0, "the owner still works at full speed");
            h.assertTrue(TotemAuras.levelInReach(level, drawn, Buff.SANCTUARY) == 1 && TotemAuras.levelInReach(level, land, Buff.SANCTUARY) == 0, "the same for any ranged power");
            h.assertTrue(TotemAuras.totemsCovering(level, drawn, Buff.HARVEST).equals(List.of(be)) && TotemAuras.totemsCovering(level, land, Buff.HARVEST).isEmpty(), "and for Harvest");

            ServerPlayer stranger = playerAt(h, drawn.east(5));
            h.assertTrue(be.tripsTripwire(stranger, 1), "a stranger beside the construct trips the wire");
            stand(stranger, land);
            h.assertFalse(be.tripsTripwire(stranger, 1), "one beside the totem's own place does not");

            c.fly(AWAY.offset(500, 0, 0));
            h.assertTrue(TotemAuras.fortifyLevelAt(level, drawn, (UUID) null) == 0 && TotemAuras.fortifyLevelAt(level, c.drawn(h, TOTEM), (UUID) null) == 3, "the aura moves with it");

            h.assertTrue(BspTotems.placedNear(level, c.drawn(h, TOTEM).north(4), 4).stream().anyMatch(t -> t.owner().equals(owner) && t.where().pos().equals(raw)),
                    "placedNear finds it round the construct, and names its own block");
            h.assertTrue(BspTotems.placedNear(level, land, 4).stream().noneMatch(t -> t.owner().equals(owner)), "not round that block");
        } finally {
            clear(h, TOTEM);
        }
        h.succeed();
    }

    /** A totem on land and a block aboard a construct hovering over it, and the chance as BSP-Mobile asks for it. */
    @GameTest(template = EMPTY, batch = BATCH)
    public void blast_protection_is_the_chance_fortify_gives(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos land = TOTEM.offset(14, 0, 14);
        try (StandInConstruct c = construct(h)) {
            ShatterTotemBlockEntity be = totem(h, land, UUID.randomUUID());
            BlockPos at = h.absolutePos(land), aboard = h.absolutePos(TOTEM.east());
            h.assertTrue(BspTotems.blastProtection(level, at.above()) == 0, "nothing without Fortify");
            for (int lvl : new int[] {1, 4, 10}) {
                be.setUpgradeLevel(Buff.FORTIFY, lvl);
                double want = BSPConfig.FORTIFY_EXPLOSION_PROTECTION.get().get(lvl - 1);
                h.assertTrue(BspTotems.blastProtection(level, at.above()) == want, "Fortify " + lvl + " saves a block " + want + " of the time: " + BspTotems.blastProtection(level, at.above()));
            }
            h.assertTrue(BspTotems.blastProtection(level, at.offset(Buff.FORTIFY.radius(10) + 1, 0, 0)) == 0, "nothing a block past its reach");
            h.assertTrue(BspTotems.blastProtection(level, aboard) == 0, "a construct far away is not covered, however near its blocks' own place is");
            c.fly(at.above(3).subtract(aboard));
            h.assertTrue(BspTotems.blastProtection(level, aboard) == 1.0, "one hovering over the totem is");
        } finally {
            clear(h, land);
        }
        h.succeed();
    }

    /** BSP-Core's own blasts: a real one, between a block aboard with the totem and one on land beside it. */
    @GameTest(template = EMPTY, batch = BATCH)
    public void a_blast_spares_what_a_totem_aboard_covers(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos aboard = TOTEM.offset(2, 0, 0), land = TOTEM.offset(4, 0, 0);
        try (StandInConstruct c = construct(h)) {
            totem(h, TOTEM, UUID.randomUUID(), Buff.FORTIFY, 10); // saves every block it covers
            h.setBlock(aboard, Blocks.DIRT);
            h.setBlock(land, Blocks.DIRT);
            Vec3 middle = Vec3.atCenterOf(h.absolutePos(TOTEM.offset(3, 0, 0)));
            level.explode(null, middle.x, middle.y, middle.z, 3.0F, Level.ExplosionInteraction.TNT);
            h.assertBlockPresent(Blocks.DIRT, aboard);
            h.assertBlockNotPresent(Blocks.DIRT, land);
        } finally {
            clear(h, TOTEM);
            h.setBlock(aboard, Blocks.AIR);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public void mobile_projector_powers_reach_round_the_construct(GameTestHelper h) {
        StandInConstruct c = construct(h);
        List<net.minecraft.network.protocol.Packet<?>> told = new java.util.ArrayList<>();
        ServerPlayer owner = MockPlayers.recorded(h, GameType.SURVIVAL, told), stranger = playerAt(h, c.drawn(h, TOTEM).west());
        stand(owner, c.drawn(h, TOTEM).east(5));
        PlasmaAccess access = new PlasmaAccess();
        access.editors.add(owner.getUUID());
        int[] offered = new int[Buff.values().length];
        offered[Buff.HASTE.ordinal()] = 1;
        offered[Buff.WARP_WARD.ordinal()] = 1;
        offered[Buff.ALARM.ordinal()] = 1;
        h.setBlock(TOTEM, ModBlocks.TOTEM_PROJECTOR.get());
        boolean[] done = {false};
        h.onEachTick(() -> {
            if (done[0]) {
                return;
            }
            TotemProjectorBlockEntity p = (TotemProjectorBlockEntity) h.getBlockEntity(TOTEM);
            p.feed(h.absolutePos(TOTEM.below()), offered, 0, p.need(), access, null);
            p.power(true);
            if (!p.isActive()) {
                return;
            }
            done[0] = true;
            try {
                ServerLevel level = h.getLevel();
                h.assertTrue(TotemAuras.projectorsCovering(level, c.drawn(h, TOTEM).west(5), Buff.WARP_WARD).equals(List.of(p)), "Warp Ward holds round the construct");
                h.assertTrue(TotemAuras.projectorsCovering(level, h.absolutePos(TOTEM.offset(4, 0, 0)), Buff.WARP_WARD).isEmpty(), "not on land beside its own place");
                com.mrgregles.bsp_core.chamber.MobPowerEffects.onPlayer(p, owner);
                h.assertTrue(owner.hasEffect(MobEffects.DIG_SPEED), "Haste reaches the owner beside the construct");
                owner.removeAllEffects();
                stand(owner, h.absolutePos(TOTEM.offset(4, 0, 0)));
                com.mrgregles.bsp_core.chamber.MobPowerEffects.onPlayer(p, owner);
                h.assertFalse(owner.hasEffect(MobEffects.DIG_SPEED), "not beside its own place");
                online(h).put(owner.getUUID(), owner);
                present(level).add(stranger);
                if (p.chosenLevel(Buff.ALARM) == 0) {
                    p.toggle(List.of(TotemProjectorBlockEntity.SENDABLE).indexOf(Buff.ALARM));
                    p.feed(h.absolutePos(TOTEM.below()), offered, 0, p.need(), access, null);
                }
                try {
                    var m = TotemProjectorBlockEntity.class.getDeclaredMethod("effects", ServerLevel.class);
                    m.setAccessible(true);
                    m.invoke(p, level);
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException(e);
                }
                h.assertTrue(MockPlayers.places(told, "message.bsp_core.alarm").equals(List.of(c.drawn(h, TOTEM))), "its Alarm names the construct's place: " + MockPlayers.places(told, "message.bsp_core.alarm"));
            } finally {
                present(h.getLevel()).remove(stranger);
                online(h).remove(owner.getUUID());
                h.setBlock(TOTEM, Blocks.AIR);
                c.close();
            }
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void totem_compass_points_at_the_construct(GameTestHelper h) {
        MinecraftServer server = h.getLevel().getServer();
        TotemLedger ledger = TotemLedger.get(server);
        ServerPlayer seeker = playerAt(h, h.absolutePos(TOTEM));
        GlobalPos own = GlobalPos.of(h.getLevel().dimension(), h.absolutePos(TOTEM));
        ItemStack compass = new ItemStack(ModItems.TOTEM_COMPASS.get());
        // the construct is far out, where no other test has a totem
        try (StandInConstruct c = StandInConstruct.of(h, TOTEM, TOTEM, new BlockPos(3_000_000, 0, 3_000_000))) {
            BlockPos drawn = c.drawn(h, TOTEM);
            ledger.recordPlaced(seeker.getUUID(), own, 4);
            h.assertTrue(drawn.equals(TotemCompassItem.nearest(seeker, false, compass)), "its owner's compass points at the construct");
            ledger.recordRemoved(own);

            ledger.recordPlaced(UUID.randomUUID(), own, 4);
            ledger.recordLevels(own, Map.of("output", 116)); // full radiation
            stand(seeker, drawn.east(90));
            h.assertTrue(drawn.equals(TotemCompassItem.nearest(seeker, true, compass)), "a tracking compass finds it 90 blocks from the construct");
            stand(seeker, drawn.east(110));
            h.assertTrue(TotemCompassItem.nearest(seeker, true, compass) == null, "110 is past a new compass's reach");
            h.assertTrue(TotemCompassItem.radiationNearby(seeker, compass), "but its radiation is felt there");

            // the blur's direction belongs to the totem: the spot beside it moves exactly as the construct does
            long now = 1_700_000_000_000L;
            BlockPos step = new BlockPos(70, 5, -30), from = drawn.east(900);
            h.assertTrue(TotemRadiation.pointAt(own, drawn, from, 1_000, now).offset(step).equals(TotemRadiation.pointAt(own, drawn.offset(step), from.offset(step), 1_000, now)),
                    "a weak signal does not swing as the construct moves");
        } finally {
            ledger.recordRemoved(own);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public void recall_brings_the_owner_to_the_construct(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        int r = RecallService.radius(3);
        ServerPlayer owner = playerAt(h, h.absolutePos(TOTEM.east(2)));
        BlockPos raw = h.absolutePos(TOTEM), away = new BlockPos(2_000, 0, 0);
        try (StandInConstruct c = StandInConstruct.of(h, TOTEM, TOTEM, away)) {
            online(h).put(owner.getUUID(), owner);
            stand(owner, c.drawn(h, TOTEM).east(r - 2));
            Vec3 before = owner.position();
            RecallService.offer(level, raw, owner.getUUID(), 3);
            RecallService.answer(owner, true);
            h.assertTrue(owner.position().equals(before), "no offer for an owner already that close to the construct");

            stand(owner, h.absolutePos(TOTEM.east(2)));
            RecallService.offer(level, raw, owner.getUUID(), 3);
            c.fly(away.offset(300, 0, 0)); // it flies on before the owner accepts
            RecallService.answer(owner, true);
            BlockPos drawn = c.drawn(h, TOTEM);
            double d = Math.hypot(owner.getX() - drawn.getX() - 0.5, owner.getZ() - drawn.getZ() - 0.5);
            h.assertTrue(Math.abs(d - (r - 1)) <= 2, "the owner beside the shipyard is brought within " + r + " of where the construct is now: " + d);
        } finally {
            online(h).remove(owner.getUUID());
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void recall_after_the_construct_is_gone_goes_where_it_was(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer owner = playerAt(h, h.absolutePos(TOTEM.east(2)));
        BlockPos raw = h.absolutePos(TOTEM), away = new BlockPos(2_000, 0, 600);
        RecallService.offer(level, raw, UUID.randomUUID(), 0); // level 0 offers nothing
        try {
            online(h).put(owner.getUUID(), owner);
            try (StandInConstruct c = StandInConstruct.of(h, TOTEM, TOTEM, away)) {
                RecallService.offer(level, raw, owner.getUUID(), 3);
            }
            RecallService.answer(owner, true); // released meanwhile: the shipyard place is nowhere to send anyone
            double d = Math.hypot(owner.getX() - raw.getX() - away.getX() - 0.5, owner.getZ() - raw.getZ() - away.getZ() - 0.5);
            h.assertTrue(Math.abs(d - (RecallService.radius(3) - 1)) <= 2, "brought to where the construct was at the offer: " + d);
        } finally {
            online(h).remove(owner.getUUID());
        }
        h.succeed();
    }

    // ------------------------------------------------------------------ Anchor (M-R1, the owner's answer of 2026-12-25: it follows, the block's own chunk is free)

    private static long chunk(BlockPos pos, int dx, int dz) {
        return ChunkPos.asLong((pos.getX() >> 4) + dx, (pos.getZ() >> 4) + dz);
    }

    /** What the server holds for the totem or projector at {@code pos}. */
    private static Set<Long> held(GameTestHelper h, BlockPos pos) {
        return ChunkLoading.held().getOrDefault(GlobalPos.of(h.getLevel().dimension(), h.absolutePos(pos)), Set.of());
    }

    private static boolean ticks(GameTestHelper h, long chunk) {
        return h.getLevel().getChunkSource().isPositionTicking(chunk);
    }

    /** Anchor II (three chunks) aboard, flown by the server's own ticks: the picks go along, the land behind is let go, the block's own chunk stays. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1200)
    public void anchor_aboard_holds_the_land_under_the_construct_and_follows_it(GameTestHelper h) {
        BlockPos own = h.absolutePos(TOTEM);
        // the middle of a chunk, far out
        BlockPos first = new BlockPos(60_008, own.getY(), 9_008).subtract(own), second = first.offset(16 * 40, 0, 0);
        StandInConstruct c = StandInConstruct.of(h, TOTEM, TOTEM, first);
        totem(h, TOTEM, UUID.randomUUID(), Buff.ANCHOR, 2);
        ChunkLoading.restore(h.getLevel(), own, new int[] {1, 0, 0, -1});
        BlockPos at = own.offset(first), then = own.offset(second);
        h.assertTrue(ChunkLedger.get(h.getLevel().getServer()).totems.get(GlobalPos.of(h.getLevel().dimension(), own)).chunks.equals(Set.of(chunk(own, 0, 0), chunk(own, 1, 0), chunk(own, 0, -1))),
                "the picks themselves stay round the block, three of three");
        h.assertTrue(held(h, TOTEM).equals(Set.of(chunk(own, 0, 0), chunk(at, 0, 0), chunk(at, 1, 0), chunk(at, 0, -1))), "three chunks of land and the block's own: " + held(h, TOTEM));
        h.startSequence()
                .thenWaitUntil(() -> h.assertTrue(ticks(h, chunk(at, 1, 0)) && ticks(h, chunk(at, 0, -1)), "the land under it runs"))
                .thenExecute(() -> c.fly(second))
                .thenIdle(25)
                .thenExecute(() -> h.assertTrue(held(h, TOTEM).equals(Set.of(chunk(own, 0, 0), chunk(then, 0, 0), chunk(then, 1, 0), chunk(then, 0, -1))), "within a second or so they are where it is now: " + held(h, TOTEM)))
                .thenWaitUntil(() -> h.assertTrue(ticks(h, chunk(then, 1, 0)) && !ticks(h, chunk(at, 0, 0)), "the new land runs and the land left behind does not"))
                .thenExecute(() -> {
                    clear(h, TOTEM);
                    c.close();
                    h.assertTrue(held(h, TOTEM).isEmpty(), "nothing is held once the totem is gone");
                })
                .thenWaitUntil(() -> h.assertFalse(ticks(h, chunk(then, 0, 0)), "and that land stops"))
                .thenSucceed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void anchor_aboard_waits_at_a_chunk_edge_and_lands_with_the_construct(GameTestHelper h) {
        MinecraftServer server = h.getLevel().getServer();
        BlockPos own = h.absolutePos(TOTEM);
        BlockPos middle = new BlockPos(70_408, own.getY(), 9_008); // the middle of a chunk
        try (StandInConstruct c = StandInConstruct.of(h, TOTEM, TOTEM, middle.subtract(own))) {
            totem(h, TOTEM, UUID.randomUUID(), Buff.ANCHOR, 1);
            Set<Long> here = Set.of(chunk(own, 0, 0), chunk(middle, 0, 0));
            h.assertTrue(held(h, TOTEM).equals(here), "Anchor I holds the land under it and the block's own chunk: " + held(h, TOTEM));
            c.fly(middle.offset(9, 0, 0).subtract(own));
            ChunkLoading.refresh(server);
            h.assertTrue(held(h, TOTEM).equals(here), "two blocks over the edge nothing changes");
            c.fly(middle.offset(10, 0, 0).subtract(own));
            ChunkLoading.refresh(server);
            h.assertTrue(held(h, TOTEM).equals(Set.of(chunk(own, 0, 0), chunk(middle, 1, 0))), "three blocks over it moves on");
            c.fly(middle.offset(6, 0, 0).subtract(own));
            ChunkLoading.refresh(server);
            h.assertTrue(held(h, TOTEM).equals(Set.of(chunk(own, 0, 0), chunk(middle, 1, 0))), "and back over the edge by two it stays there");

            // a projector aboard holds its share the same way
            h.setBlock(TOTEM.above(), ModBlocks.TOTEM_PROJECTOR.get());
            try (StandInConstruct d = StandInConstruct.of(h, TOTEM.above(), TOTEM.above(), middle.offset(320, 0, 0).subtract(own))) {
                ((ShatterTotemBlockEntity) h.getBlockEntity(TOTEM)).setUpgradeLevel(Buff.ANCHOR, 2);
                ChunkLoading.projector(h.getLevel(), h.absolutePos(TOTEM.above()), GlobalPos.of(h.getLevel().dimension(), own));
                h.assertTrue(held(h, TOTEM.above()).equals(Set.of(chunk(own, 0, 0), chunk(middle, 20, 0))), "the projector's land and its own chunk: " + held(h, TOTEM.above()));
            }
            h.setBlock(TOTEM.above(), Blocks.AIR);
        } finally {
            ChunkLoading.refresh(server);
        }
        h.assertTrue(held(h, TOTEM).equals(Set.of(chunk(own, 0, 0))), "off the construct it holds its own chunk and no more: " + held(h, TOTEM));
        clear(h, TOTEM);
        h.succeed();
    }

    // ------------------------------------------------------------------ friends (M-R2)

    @GameTest(template = EMPTY, batch = BATCH)
    public void a_friend_on_any_totem_is_a_friend(GameTestHelper h) {
        MinecraftServer server = h.getLevel().getServer();
        UUID owner = UUID.randomUUID(), friend = UUID.randomUUID(), other = UUID.randomUUID();
        BlockPos second = TOTEM.offset(6, 0, 0);
        GlobalPos where = GlobalPos.of(h.getLevel().dimension(), h.absolutePos(second));
        try {
            totem(h, TOTEM, owner);
            ShatterTotemBlockEntity be = totem(h, second, owner);
            h.assertFalse(BspTotems.isFriend(server, owner, friend), "nobody is let in yet");
            be.addAccess(friend, "bsp_friend");
            h.assertTrue(BspTotems.isFriend(server, owner, friend), "listed on the second totem alone is enough");
            h.assertFalse(BspTotems.isFriend(server, owner, other) || BspTotems.isFriend(server, friend, owner) || BspTotems.isFriend(server, owner, owner),
                    "nobody else is, it does not run the other way, and the owner is not their own friend");
            h.assertTrue(TotemLedger.get(server).friendsAt(where).equals(Set.of(friend)), "the ledger heard it at once");
            for (int flag : new int[] {TotemAccess.UPGRADES, TotemAccess.ALARM, TotemAccess.WARD}) {
                be.toggleAccess(0, flag);
            }
            h.assertTrue(BspTotems.isFriend(server, owner, friend), "one flag left still counts");
            be.toggleAccess(0, TotemAccess.MACHINES);
            h.assertFalse(BspTotems.isFriend(server, owner, friend), "listed with every flag off is no friend");
            h.assertTrue(TotemLedger.get(server).friendsAt(where).isEmpty(), "in the ledger too");
            be.toggleAccess(0, TotemAccess.WARD);
            be.setTier(1); // re-records the place
            h.assertTrue(TotemLedger.get(server).friendsAt(where).contains(friend), "kept through a tier change");
            be.setOwner(new TotemOwner(other, "bsp_thief"));
            h.assertFalse(BspTotems.isFriend(server, owner, friend) || BspTotems.isFriend(server, other, friend), "a totem that changes hands has no friends");
            be.addAccess(friend, "bsp_friend");
            be.removeAccess(0);
            h.assertFalse(BspTotems.isFriend(server, other, friend), "taken off the list");
        } finally {
            clear(h, TOTEM);
            clear(h, second);
        }
        h.succeed();
    }

    /** Totems in chunks that are not loaded: from the ledger, and for one the ledger has no friends for (not loaded since it began keeping them), from the saved chunk. */
    @GameTest(template = EMPTY, batch = BATCH)
    public void friends_are_known_without_loading_the_chunk(GameTestHelper h) throws Exception {
        ServerLevel level = h.getLevel();
        MinecraftServer server = level.getServer();
        TotemLedger ledger = TotemLedger.get(server);
        UUID owner = UUID.randomUUID(), kept = UUID.randomUUID(), onDisk = UUID.randomUUID(), flagless = UUID.randomUUID();
        BlockPos far = new BlockPos(4_000_005, 70, 4_000_009), farther = far.offset(64, 0, 0), never = far.offset(128, 0, 0);
        GlobalPos a = GlobalPos.of(level.dimension(), far), b = GlobalPos.of(level.dimension(), farther), c = GlobalPos.of(level.dimension(), never);
        CompoundTag be = new CompoundTag(), chunk = new CompoundTag();
        be.putInt("x", farther.getX());
        be.putInt("y", farther.getY());
        be.putInt("z", farther.getZ());
        be.put(TotemAccess.TAG, TotemAccess.save(List.of(new TotemAccess(onDisk, "bsp_disk", TotemAccess.ALARM), new TotemAccess(flagless, "bsp_none", 0))));
        ListTag all = new ListTag();
        all.add(be);
        chunk.put("block_entities", all);
        var chunks = level.getChunkSource().chunkMap;
        try {
            ledger.recordPlaced(owner, a, 0);
            ledger.recordFriends(a, Set.of(kept));
            h.assertTrue(BspTotems.isFriend(server, owner, kept), "from the ledger");
            TotemLedger again = TotemLedger.load(ledger.save(new CompoundTag()));
            h.assertTrue(again.friendsAt(a).equals(Set.of(kept)), "kept through a save");
            GlobalPos moved = GlobalPos.of(level.dimension(), far.offset(48, 0, 0));
            again.relocate(new com.mrgregles.bsp_core.relocation.Shift(com.mrgregles.bsp_core.relocation.Box.of(level.dimension(), far, far), new BlockPos(48, 0, 0), null, true, false));
            h.assertTrue(again.friendsAt(a) == null && Set.of(kept).equals(again.friendsAt(moved)), "gone along with a base move");

            chunks.write(new ChunkPos(farther), chunk);
            ledger.recordPlaced(owner, b, 0);
            h.assertTrue(ledger.friendsAt(b) == null && TotemLedger.load(ledger.save(new CompoundTag())).friendsAt(b) == null, "the ledger does not know this one's");
            h.assertTrue(BspTotems.isFriend(server, owner, onDisk), "read from the saved chunk");
            h.assertFalse(BspTotems.isFriend(server, owner, flagless), "with every flag off there too");
            h.assertTrue(ledger.friendsAt(b).equals(Set.of(onDisk)), "and kept from then on");

            ledger.recordPlaced(owner, c, 0);
            h.assertFalse(BspTotems.isFriend(server, owner, UUID.randomUUID()), "a chunk never saved holds no friends");
            for (BlockPos p : new BlockPos[] {far, farther, never}) {
                h.assertFalse(level.isLoaded(p) || level.getChunkSource().getChunkNow(p.getX() >> 4, p.getZ() >> 4) != null, "no chunk was loaded for it: " + p);
            }
        } finally {
            ledger.recordRemoved(a);
            ledger.recordRemoved(b);
            ledger.recordRemoved(c);
            chunks.write(new ChunkPos(farther), null);
        }
        h.assertTrue(ledger.friendsAt(a) == null, "forgotten with the totem");
        h.succeed();
    }
}
