package com.mrgregles.bsp_core.gametest;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.api.event.TotemEvent;
import com.mrgregles.bsp_core.chunk.ChunkLedger;
import com.mrgregles.bsp_core.compass.CompassTunerBlockEntity;
import com.mrgregles.bsp_core.compass.TunerLedger;
import com.mrgregles.bsp_core.data.FactoryLedger;
import com.mrgregles.bsp_core.data.TotemLedger;
import com.mrgregles.bsp_core.decoy.DecoyLedger;
import com.mrgregles.bsp_core.decoy.DecoyTotemBlockEntity;
import com.mrgregles.bsp_core.link.AcceleratorBlockEntity;
import com.mrgregles.bsp_core.link.AcceleratorIntakeBlock;
import com.mrgregles.bsp_core.link.DeceleratorBlockEntity;
import com.mrgregles.bsp_core.link.DeceleratorCoreBlock;
import com.mrgregles.bsp_core.link.LinkCardItem;
import com.mrgregles.bsp_core.link.LinkEnergy;
import com.mrgregles.bsp_core.link.Links;
import com.mrgregles.bsp_core.machine.TotemForgeLedger;
import com.mrgregles.bsp_core.plasma.ProjectorBaseBlockEntity;
import com.mrgregles.bsp_core.projector.TotemCableBlock;
import com.mrgregles.bsp_core.registry.ModBlocks;
import com.mrgregles.bsp_core.registry.ModItems;
import com.mrgregles.bsp_core.relocation.Backups;
import com.mrgregles.bsp_core.relocation.BlockMover;
import com.mrgregles.bsp_core.relocation.Box;
import com.mrgregles.bsp_core.relocation.Freeze;
import com.mrgregles.bsp_core.relocation.Restorer;
import com.mrgregles.bsp_core.score.ScoreService;
import com.mrgregles.bsp_core.tank.TankBlock;
import com.mrgregles.bsp_core.tank.TankPartBlockEntity;
import com.mrgregles.bsp_core.totem.ShatterTotemBlockEntity;
import com.mrgregles.bsp_core.totem.TotemOwner;
import com.mrgregles.bsp_core.totem.TotemUpgrades;
import com.mrgregles.bsp_core.tracking.TrackedTag;
import com.mrgregles.bsp_core.tracking.TrackerOwners;
import com.mrgregles.bsp_core.tracking.TrackerRecord;
import com.mrgregles.bsp_core.tracking.TrackerRules;
import com.mrgregles.bsp_core.tracking.TransmitterLedger;
import com.mrgregles.bsp_core.vault.CoinVaultBlockEntity;
import com.mrgregles.bsp_core.vault.VaultLedger;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Vec3i;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * GameTests for BSP-Core's own blocks in a base move (vault note "Base Relocation - Brief", task RL-3, {@code BspCoreHandler}): a
 * totem keeps its owner, upgrades, ledger row, score and Harvest spots; a plasma run still delivers; a formed Plasma Tank arrives formed
 * and full; chunk holds follow; the ledgers of decoys, tuners, vaults, transmitters, factories, forge pours and tracker tags follow and
 * come back with a restore, also for a move stopped before it built; an Accelerator link left behind follows; admin blocks, a
 * multiblock cut by the box and a running steal nearby refuse.
 */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class RelocationBspGameTests {
    private static final String EMPTY = "empty";
    private static final String BATCH = "relocation_bsp";
    private static final Vec3i EAST = new Vec3i(12, 0, 0);
    private static final int BUDGET = 64;

    /** Totems moved, as posted ({@link TotemEvent.Moved}); one listener for the whole run. */
    private static final ConcurrentLinkedQueue<TotemEvent.Moved> MOVED = new ConcurrentLinkedQueue<>();
    private static boolean listening;

    /** Relocation events seen, and the box corners a check listener refuses (each test adds its own and takes it out). */
    private static final ConcurrentLinkedQueue<com.mrgregles.bsp_core.api.event.RelocationEvent.Moved> RELOCATED = new ConcurrentLinkedQueue<>();
    private static final Set<BlockPos> REFUSE_AT = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private static synchronized void listen() {
        if (!listening) {
            listening = true;
            MinecraftForge.EVENT_BUS.addListener((TotemEvent.Moved e) -> MOVED.add(e));
            MinecraftForge.EVENT_BUS.addListener((com.mrgregles.bsp_core.api.event.RelocationEvent.Moved e) -> RELOCATED.add(e));
            MinecraftForge.EVENT_BUS.addListener((com.mrgregles.bsp_core.api.event.RelocationEvent.Check e) -> {
                if (REFUSE_AT.contains(e.getMin())) {
                    e.refuse("the test's listener says no");
                }
            });
        }
    }

    private static MinecraftServer server(GameTestHelper h) {
        return h.getLevel().getServer();
    }

    private static Box box(GameTestHelper h, BlockPos relMin, BlockPos relMax) {
        return Box.of(h.getLevel().dimension(), h.absolutePos(relMin), h.absolutePos(relMax));
    }

    private static GlobalPos at(GameTestHelper h, BlockPos rel) {
        return GlobalPos.of(h.getLevel().dimension(), h.absolutePos(rel));
    }

    private static GlobalPos landed(GameTestHelper h, BlockPos rel) {
        return at(h, rel.offset(EAST));
    }

    private static <T extends BlockEntity> T entity(GameTestHelper h, BlockPos rel, Class<T> type) {
        BlockEntity be = h.getBlockEntity(rel);
        if (!type.isInstance(be)) {
            throw new GameTestAssertException("expected " + type.getSimpleName() + " at " + rel + ", found " + (be == null ? "nothing" : be.getClass().getSimpleName()));
        }
        return type.cast(be);
    }

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new GameTestAssertException(what);
        }
    }

    private static void moved(BlockMover m) {
        if (!m.finished()) {
            throw new GameTestAssertException("still moving (" + m.phase() + ")");
        }
        check(m.phase() == BlockMover.Phase.DONE, "the move failed: " + m.refusal());
        check(m.handlerErrors().isEmpty(), "handler errors: " + m.handlerErrors());
        check(m.stats.failedBlockEntities == 0, m.stats.failedBlockEntities + " block entities did not load");
    }

    private static ShatterTotemBlockEntity totem(GameTestHelper h, BlockPos rel, UUID owner) {
        h.setBlock(rel, ModBlocks.SHATTER_TOTEM.get());
        ShatterTotemBlockEntity be = entity(h, rel, ShatterTotemBlockEntity.class);
        be.setOwner(new TotemOwner(owner, "Mover"));
        return be;
    }

    private static Block tetriumOre() {
        return net.minecraftforge.registries.ForgeRegistries.BLOCKS.getValue(new ResourceLocation("bsp_core", "tetrium_ore"));
    }

    // ------------------------------------------------------------------ totems

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public static void relocation_totem_keeps_owner_upgrades_score_and_harvest(GameTestHelper h) {
        listen();
        MinecraftServer server = server(h);
        UUID owner = UUID.randomUUID();
        BlockPos t = new BlockPos(3, 2, 3), spot = new BlockPos(5, 2, 3), ore = new BlockPos(5, 2, 5);
        ShatterTotemBlockEntity be = totem(h, t, owner);
        be.setTier(2);
        be.setUpgradeLevel(TotemUpgrades.Buff.HARVEST, 2);
        BspGameTests.harvestOffWhenOver(h);
        be.setUpgradeLevel(TotemUpgrades.Buff.OUTPUT, 1);
        h.setBlock(spot, Blocks.STONE); // a mined spot built over: it waits, so the queue holds still
        be.harvestRecord(h.absolutePos(spot), tetriumOre().defaultBlockState());
        BlockPos outside = new BlockPos(8, 2, 3); // RL-A9i (A3.3): a mined spot in the totem's reach, outside the box: it stays behind
        h.setBlock(outside, Blocks.STONE);
        be.harvestRecord(h.absolutePos(outside), tetriumOre().defaultBlockState());
        check(be.harvestWaiting() == 2, "two spots wait before the move");
        h.setBlock(ore, tetriumOre()); // an ore in the box goes with it and is not counted as mined
        TotemLedger ledger = TotemLedger.get(server);
        check(ledger.placedFor(owner).equals(Set.of(at(h, t))), "the ledger has the totem before the move");
        int tier = ledger.tierAt(at(h, t)), points = ScoreService.totemPoints(server, owner);
        BlockMover m = BlockMover.start(h.getLevel(), box(h, new BlockPos(1, 1, 1), new BlockPos(6, 3, 6)), EAST, BUDGET, "gametest", null);
        h.succeedWhen(() -> {
            moved(m);
            ShatterTotemBlockEntity now = entity(h, t.offset(EAST), ShatterTotemBlockEntity.class);
            check(now.getOwner().map(o -> o.uuid().equals(owner)).orElse(false), "the owner went with it");
            check(now.getTier() == 2 && now.getUpgradeLevel(TotemUpgrades.Buff.HARVEST) == 2 && now.getUpgradeLevel(TotemUpgrades.Buff.OUTPUT) == 1,
                    "tier and upgrades went with it");
            check(ledger.placedFor(owner).equals(Set.of(landed(h, t))), "the ledger row moved: " + ledger.placedFor(owner));
            check(ledger.ownerAt(at(h, t)) == null, "nothing is left in the ledger at the old place");
            check(ledger.tierAt(landed(h, t)) == tier && ledger.levelAt(landed(h, t), "harvest") == 2, "tier and levels in the ledger");
            check(ScoreService.totemPoints(server, owner) == points, "the score is the same: " + points + " then " + ScoreService.totemPoints(server, owner));
            check(now.harvestWaiting() == 1, "one Harvest spot waits (not the one outside the box, nor the ore that went with it): " + now.harvestWaiting());
            ListTag spots = now.saveWithoutMetadata().getList("Harvest", Tag.TAG_COMPOUND);
            check(spots.size() == 1 && BlockPos.of(spots.getCompound(0).getLong("Pos")).equals(h.absolutePos(spot.offset(EAST))),
                    "the Harvest spot moved with the box");
            ChunkLedger chunks = ChunkLedger.get(server);
            check(chunks.totems.containsKey(landed(h, t)) && !chunks.totems.containsKey(at(h, t)), "the chunk ledger moved");
            check(MOVED.stream().anyMatch(e -> owner.equals(e.getOwner()) && e.getFrom().equals(at(h, t)) && e.getWhere().equals(landed(h, t))),
                    "TotemEvent.Moved was posted");
            Backups.forget(server, m.id);
        });
    }

    // ------------------------------------------------------------------ plasma

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_plasma_run_still_delivers(GameTestHelper h) {
        // extractor and totem, interface, three Tetrium cables, a projector base: moved before any plasma got there
        BlockPos start = new BlockPos(1, 1, 1);
        h.setBlock(start, ModBlocks.PLASMA_EXTRACTOR.get());
        totem(h, start.above(), UUID.randomUUID());
        h.setBlock(start.east(), ModBlocks.PLASMA_INTERFACE.get());
        for (int i = 2; i <= 4; i++) {
            h.setBlock(start.east(i), ModBlocks.TOTEM_CABLES.get(TotemCableBlock.Kind.TETRIUM).get());
        }
        BlockPos base = start.east(5);
        h.setBlock(base, ModBlocks.PROJECTOR_BASE.get());
        BlockMover m = BlockMover.start(h.getLevel(), box(h, new BlockPos(1, 1, 1), new BlockPos(6, 2, 1)), EAST, BUDGET, "gametest", null);
        int[] before = new int[1];
        h.startSequence()
                .thenWaitUntil(() -> moved(m))
                .thenExecute(() -> {
                    for (int x = 1; x <= 6; x++) {
                        h.assertBlockPresent(Blocks.AIR, new BlockPos(x, 1, 1));
                    }
                    before[0] = entity(h, base.offset(EAST), ProjectorBaseBlockEntity.class).tank();
                })
                .thenWaitUntil(() -> {
                    int now = entity(h, base.offset(EAST), ProjectorBaseBlockEntity.class).tank();
                    check(now > before[0], "the base at the landing is fed: " + before[0] + " then " + now);
                })
                .thenExecute(() -> Backups.forget(server(h), m.id))
                .thenSucceed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public static void relocation_formed_tank_arrives_formed_and_full(GameTestHelper h) {
        BlockPos o = new BlockPos(2, 1, 2), port = o.offset(1, 2, 1);
        for (int x = 0; x < 3; x++) {
            for (int y = 0; y < 3; y++) {
                for (int z = 0; z < 3; z++) {
                    int edges = (x != 1 ? 1 : 0) + (y != 1 ? 1 : 0) + (z != 1 ? 1 : 0);
                    if (edges == 0) {
                        continue;
                    }
                    BlockPos p = o.offset(x, y, z);
                    h.setBlock(p, p.equals(port) ? ModBlocks.TANK_PORT.get() : edges >= 2 ? ModBlocks.TANK_CASING.get() : ModBlocks.TANK_GLASS.get());
                }
            }
        }
        TankPartBlockEntity master = entity(h, o, TankPartBlockEntity.class);
        check(master.isMaster(), "the tank formed");
        master.add(5_000);
        long stored = master.stored();
        check(stored == 5_000, "5,000 mB in: " + stored);
        BlockMover m = BlockMover.start(h.getLevel(), box(h, new BlockPos(1, 1, 1), new BlockPos(5, 4, 5)), EAST, BUDGET, "gametest", null);
        h.succeedWhen(() -> {
            moved(m);
            TankPartBlockEntity now = entity(h, o.offset(EAST), TankPartBlockEntity.class);
            check(now.isMaster() && now.w() == 3 && now.h() == 3 && now.d() == 3, "the master arrived formed, 3 x 3 x 3");
            check(now.stored() == stored, "the plasma is all there: " + now.stored());
            h.assertBlockProperty(o.offset(EAST).offset(1, 0, 0), TankBlock.FORMED, true);
            h.assertBlockProperty(o.offset(EAST).offset(2, 2, 2), TankBlock.FORMED, true);
            TankPartBlockEntity p = entity(h, port.offset(EAST), TankPartBlockEntity.class);
            check(h.absolutePos(o.offset(EAST)).equals(p.master()), "the port knows its master at the landing: " + p.master());
            h.assertBlockPresent(Blocks.AIR, o);
            Backups.forget(server(h), m.id);
        });
    }

    // ------------------------------------------------------------------ chunk holds

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public static void relocation_chunk_holds_follow_totem_and_projector(GameTestHelper h) {
        MinecraftServer server = server(h);
        BlockPos t = new BlockPos(2, 1, 2), proj = new BlockPos(5, 1, 5);
        ShatterTotemBlockEntity be = totem(h, t, UUID.randomUUID());
        be.setUpgradeLevel(TotemUpgrades.Buff.ANCHOR, 3);
        com.mrgregles.bsp_core.chunk.ChunkLoading.totemChanged(be);
        h.setBlock(proj, ModBlocks.TOTEM_PROJECTOR.get());
        com.mrgregles.bsp_core.chunk.ChunkLoading.projector(h.getLevel(), h.absolutePos(proj), at(h, t));
        ChunkLedger ledger = ChunkLedger.get(server);
        ChunkLedger.Totem entry = ledger.totems.get(at(h, t));
        ChunkLedger.Projector pe = ledger.projectors.get(at(h, proj));
        check(entry != null && pe != null && pe.totem.equals(at(h, t)), "the totem and the projector are in the chunk ledger");
        Set<Long> totemChunks = shifted(entry.chunks, h.absolutePos(t), h.absolutePos(t.offset(EAST)));
        Set<Long> projectorChunks = shifted(pe.chunks, h.absolutePos(proj), h.absolutePos(proj.offset(EAST)));
        check(!totemChunks.isEmpty(), "the totem holds chunks");
        BlockMover m = BlockMover.start(h.getLevel(), box(h, new BlockPos(1, 1, 1), new BlockPos(6, 2, 6)), EAST, BUDGET, "gametest", null);
        h.succeedWhen(() -> {
            moved(m);
            ChunkLedger.Totem e = ledger.totems.get(landed(h, t));
            ChunkLedger.Projector p = ledger.projectors.get(landed(h, proj));
            check(e != null && !ledger.totems.containsKey(at(h, t)), "the totem's entry moved");
            check(new HashSet<>(e.chunks).equals(totemChunks), "the totem's chunks moved as laid out: " + e.chunks + " not " + totemChunks);
            check(p != null && !ledger.projectors.containsKey(at(h, proj)), "the projector's entry moved");
            check(p.totem.equals(landed(h, t)), "the projector is fed by the totem at its new place");
            check(new HashSet<>(p.chunks).equals(projectorChunks), "the projector's chunks moved as laid out");
            Backups.forget(server, m.id);
        });
    }

    private static Set<Long> shifted(Set<Long> chunks, BlockPos from, BlockPos to) {
        int dx = (to.getX() >> 4) - (from.getX() >> 4), dz = (to.getZ() >> 4) - (from.getZ() >> 4);
        Set<Long> out = new HashSet<>();
        for (long c : chunks) {
            out.add(ChunkPos.asLong(ChunkPos.getX(c) + dx, ChunkPos.getZ(c) + dz));
        }
        return out;
    }

    // ------------------------------------------------------------------ ledgers, and the restore

    private record Spots(BlockPos decoy, BlockPos tuner, BlockPos vault, BlockPos transmitter, BlockPos factory, BlockPos forge, BlockPos tagged) {
        static final Spots AT = new Spots(new BlockPos(1, 1, 1), new BlockPos(3, 1, 1), new BlockPos(5, 1, 1), new BlockPos(1, 1, 4),
                new BlockPos(3, 1, 4), new BlockPos(5, 1, 4), new BlockPos(3, 2, 6));
    }

    /** Whether every ledger has its entry at {@code shift} from the spots, and none at the other place. */
    private static void ledgersAt(GameTestHelper h, ServerPlayer p, boolean landing) {
        MinecraftServer server = server(h);
        Spots s = Spots.AT;
        for (BlockPos rel : new BlockPos[] {s.decoy(), s.tuner(), s.vault(), s.transmitter(), s.factory(), s.forge(), s.tagged()}) {
            GlobalPos here = landing ? landed(h, rel) : at(h, rel), there = landing ? at(h, rel) : landed(h, rel);
            String where = (landing ? "at the landing" : "back at the old place") + " for " + rel.toShortString();
            if (rel == s.decoy()) {
                check(DecoyLedger.get(server).at(here) != null && DecoyLedger.get(server).at(there) == null, "decoy " + where);
            } else if (rel == s.tuner()) {
                check(TunerLedger.get(server).has(here) && !TunerLedger.get(server).has(there), "tuner " + where);
            } else if (rel == s.vault()) {
                List<GlobalPos> v = VaultLedger.get(server).account(p.getUUID()).positions();
                check(v.equals(List.of(here)), "vault " + where + ": " + v);
            } else if (rel == s.transmitter()) {
                List<GlobalPos> v = TransmitterLedger.get(server).of(server, p.getUUID());
                check(v.equals(List.of(here)), "transmitter " + where + ": " + v);
            } else if (rel == s.factory()) {
                Set<GlobalPos> v = FactoryLedger.get(server).all().getOrDefault(p.getUUID(), Set.of());
                check(v.equals(Set.of(here)), "factory " + where + ": " + v);
            } else if (rel == s.forge()) {
                check(TotemForgeLedger.get(server).pourOf(p.getUUID()).equals(java.util.Optional.of(here)), "forge pour " + where);
            } else {
                ResourceLocation dim = h.getLevel().dimension().location();
                check(TrackerOwners.get(server).ownersAt(TrackerRules.serverId(), dim, here.pos()).contains(p.getUUID())
                        && TrackerOwners.get(server).ownersAt(TrackerRules.serverId(), dim, there.pos()).isEmpty(), "tracker tag " + where);
            }
        }
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_ledgers_follow_and_come_back(GameTestHelper h) {
        MinecraftServer server = server(h);
        ServerLevel level = h.getLevel();
        ServerPlayer p = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        Spots s = Spots.AT;
        h.setBlock(s.decoy(), ModBlocks.DECOY_TOTEM.get());
        entity(h, s.decoy(), DecoyTotemBlockEntity.class).setOwner(p);
        h.setBlock(s.tuner(), ModBlocks.COMPASS_TUNER.get());
        entity(h, s.tuner(), CompassTunerBlockEntity.class).setOwner(p);
        h.setBlock(s.vault(), ModBlocks.COIN_VAULT.get());
        CoinVaultBlockEntity vault = entity(h, s.vault(), CoinVaultBlockEntity.class);
        vault.setOwner(p);
        vault.onLoad(); // records it, as a vault placed by a player is
        h.setBlock(s.transmitter(), ModBlocks.REMOTE_TRANSMITTER.get());
        TransmitterLedger.get(server).add(level, h.absolutePos(s.transmitter()), p.getUUID());
        h.setBlock(s.factory(), Blocks.IRON_BLOCK); // the ledgers go by position: a stand-in block for the multiblocks
        FactoryLedger.get(server).add(p.getUUID(), at(h, s.factory()));
        h.setBlock(s.forge(), Blocks.IRON_BLOCK);
        TotemForgeLedger.get(server).claim(p.getUUID(), at(h, s.forge()));
        h.setBlock(s.tagged(), Blocks.CHEST);
        TrackerOwners owners = TrackerOwners.get(server);
        TrackerRecord r = owners.record(server, p.getUUID());
        r.tags.add(new TrackedTag(UUID.randomUUID().toString(), TrackerRules.serverId(), level.dimension().location(), h.absolutePos(s.tagged()), "Chest",
                new ResourceLocation("minecraft", "chest"), TrackerOwners.season(server), System.currentTimeMillis()));
        owners.put(server, p.getUUID(), r);
        ledgersAt(h, p, false);
        BlockMover m = BlockMover.start(level, box(h, new BlockPos(1, 1, 1), new BlockPos(6, 2, 6)), EAST, BUDGET, "gametest", null);
        Restorer[] back = new Restorer[1];
        h.startSequence()
                .thenWaitUntil(() -> moved(m))
                .thenExecute(() -> {
                    ledgersAt(h, p, true);
                    try {
                        back[0] = Restorer.start(server, m.id, BUDGET, "gametest", null);
                    } catch (IOException e) {
                        throw new GameTestAssertException("backup unreadable: " + e);
                    }
                })
                .thenWaitUntil(() -> check(back[0] != null && back[0].finished(), "still restoring"))
                .thenExecute(() -> {
                    check(back[0].phase() == Restorer.Phase.DONE && back[0].report().kept == 0, "the restore put everything back");
                    ledgersAt(h, p, false);
                    TotemForgeLedger.get(server).clear(p.getUUID());
                    FactoryLedger.get(server).remove(at(h, s.factory()));
                    Backups.forget(server, m.id);
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_stopped_before_building_keeps_ledgers_home(GameTestHelper h) {
        // the totem is built at the landing (and registers itself there as it loads), then the server "dies" before the handlers run:
        // the restore drops the landing's entries and keeps the old place's, chunk picks and all
        MinecraftServer server = server(h);
        UUID owner = UUID.randomUUID();
        BlockPos t = new BlockPos(2, 1, 2);
        ShatterTotemBlockEntity be = totem(h, t, owner);
        be.setUpgradeLevel(TotemUpgrades.Buff.ANCHOR, 3);
        com.mrgregles.bsp_core.chunk.ChunkLoading.totemChanged(be);
        ChunkLedger chunks = ChunkLedger.get(server);
        Set<Long> picked = new HashSet<>(chunks.totems.get(at(h, t)).chunks);
        Box from = box(h, new BlockPos(1, 1, 1), new BlockPos(6, 3, 6));
        BlockMover m = BlockMover.start(h.getLevel(), from, EAST, 8, "gametest", null);
        m.haltAt(BlockMover.Phase.PLACE, 24, false); // the totem is position 7
        Restorer[] back = new Restorer[1];
        h.startSequence()
                .thenWaitUntil(() -> check(m.halted(), "still moving (" + m.phase() + ")"))
                .thenExecute(() -> {
                    check(h.getBlockEntity(t.offset(EAST)) instanceof ShatterTotemBlockEntity, "the totem was built at the landing");
                    check(TotemLedger.get(server).placedFor(owner).contains(landed(h, t)), "and registered itself there as it loaded");
                    Freeze.release(m.id);
                    Backups.startupCheck(server, m.id::equals);
                    try {
                        back[0] = Restorer.start(server, m.id, BUDGET, "gametest", null);
                    } catch (IOException e) {
                        throw new GameTestAssertException("backup unreadable: " + e);
                    }
                })
                .thenWaitUntil(() -> check(back[0] != null && back[0].finished(), "still restoring"))
                .thenExecute(() -> {
                    check(back[0].phase() == Restorer.Phase.DONE, "the restore finished");
                    check(h.getBlockEntity(t) instanceof ShatterTotemBlockEntity, "the totem is back");
                    check(TotemLedger.get(server).placedFor(owner).equals(Set.of(at(h, t))), "the ledger has it at home only: " + TotemLedger.get(server).placedFor(owner));
                    ChunkLedger.Totem e = chunks.totems.get(at(h, t));
                    check(e != null && !chunks.totems.containsKey(landed(h, t)), "the chunk ledger has it at home only");
                    check(new HashSet<>(e.chunks).equals(picked), "the chunks picked are kept: " + e.chunks + " not " + picked);
                    Backups.forget(server, m.id);
                })
                .thenSucceed();
    }

    // ------------------------------------------------------------------ links

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_link_left_behind_follows(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos intake = new BlockPos(3, 1, 3), core = new BlockPos(8, 1, 18);
        h.setBlock(intake, ModBlocks.ACCELERATOR_INTAKE.get().defaultBlockState().setValue(AcceleratorIntakeBlock.FACING, Direction.EAST));
        for (int[] c : new int[][] {{-1, 0}, {1, 0}, {-1, 1}, {1, 1}, {-1, 2}, {0, 2}, {1, 2}}) {
            h.setBlock(intake.relative(Direction.SOUTH, c[0]).above(c[1]), ModBlocks.ACCELERATOR_FRAME.get());
        }
        AcceleratorBlockEntity a = entity(h, intake, AcceleratorBlockEntity.class);
        a.energy().fill(LinkEnergy.capacity());
        h.setBlock(core, ModBlocks.DECELERATOR_CORE.get().defaultBlockState().setValue(DeceleratorCoreBlock.FACING, Direction.NORTH));
        h.setBlock(core.south(), ModBlocks.DECELERATOR_PORT.get());
        DeceleratorBlockEntity d = entity(h, core, DeceleratorBlockEntity.class);
        BlockMover[] m = new BlockMover[1];
        h.startSequence()
                .thenWaitUntil(() -> check(a.isFormed(), "the accelerator forms"))
                .thenExecute(() -> {
                    ItemStack card = new ItemStack(ModItems.LINK_CARD.get());
                    LinkCardItem.write(card, a.here());
                    check(d.plug(card) == Links.Plug.LINKED && a.hasLink(d.here()), "linked");
                    m[0] = BlockMover.start(level, box(h, new BlockPos(2, 1, 1), new BlockPos(4, 4, 5)), EAST, BUDGET, "gametest", null);
                })
                .thenWaitUntil(() -> {
                    check(m[0] != null, "the move did not start");
                    moved(m[0]);
                })
                .thenExecute(() -> {
                    AcceleratorBlockEntity now = entity(h, intake.offset(EAST), AcceleratorBlockEntity.class);
                    check(now.isFormed(), "the accelerator arrived formed");
                    check(now.links().equals(List.of(d.here())), "it still lists the core: " + now.links());
                    check(landed(h, intake).equals(d.accelerator()), "the core's card names the accelerator's new place: " + d.accelerator());
                    d.unplug();
                    Backups.forget(server(h), m[0].id);
                })
                .thenSucceed();
    }

    // ------------------------------------------------------------------ refusals

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 100)
    public static void relocation_refuses_admin_blocks_and_cut_multiblocks(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        h.setBlock(new BlockPos(2, 1, 2), ModBlocks.BANK_ATM.get());
        String why = BlockMover.refusal(level, box(h, new BlockPos(1, 1, 1), new BlockPos(3, 2, 3)), EAST);
        check(why != null && why.contains("admin block"), "an admin block refuses: " + why);
        h.setBlock(new BlockPos(2, 1, 2), Blocks.AIR);
        // a formed 3 x 3 x 3 tank at (6, 1, 6): a box taking two of its three columns cuts it
        BlockPos o = new BlockPos(6, 1, 6);
        for (int x = 0; x < 3; x++) {
            for (int y = 0; y < 3; y++) {
                for (int z = 0; z < 3; z++) {
                    int edges = (x != 1 ? 1 : 0) + (y != 1 ? 1 : 0) + (z != 1 ? 1 : 0);
                    if (edges > 0) {
                        h.setBlock(o.offset(x, y, z), edges >= 2 ? ModBlocks.TANK_CASING.get() : ModBlocks.TANK_GLASS.get());
                    }
                }
            }
        }
        check(entity(h, o, TankPartBlockEntity.class).isMaster(), "the tank formed");
        why = BlockMover.refusal(level, box(h, new BlockPos(6, 1, 6), new BlockPos(7, 3, 8)), EAST);
        check(why != null && why.contains("cut by the edge"), "a tank cut by the box refuses: " + why);
        why = BlockMover.refusal(level, box(h, new BlockPos(7, 1, 6), new BlockPos(8, 3, 8)), EAST);
        check(why != null && why.contains("cut by the edge"), "also when the master is outside: " + why);
        check(BlockMover.refusal(level, box(h, new BlockPos(5, 1, 5), new BlockPos(9, 4, 9)), EAST) == null, "the whole tank may move");
        // RL-A6b, RL-16 S5: a shaped move (a sphere round the tank's middle) cuts the tank though the box holds all of it
        Box whole = box(h, new BlockPos(5, 1, 5), new BlockPos(9, 4, 9));
        BlockPos mid = h.absolutePos(new BlockPos(7, 2, 7));
        com.mrgregles.bsp_core.relocation.Mask ball = new com.mrgregles.bsp_core.relocation.Mask(
                new com.mrgregles.bsp_core.relocation.region.Region(com.mrgregles.bsp_core.relocation.region.Shape.SPHERE, 3, 3, 3, 0, 0, 0), mid, Direction.NORTH);
        check(ball.test(mid) && !ball.test(h.absolutePos(o)), "the small sphere holds the tank's middle, not its corner");
        why = com.mrgregles.bsp_core.relocation.RelocationHandlers.refusal(level, whole, whole.offset(EAST), ball);
        check(why != null && why.contains("cut by the edge"), "a tank cut by the shape's edge refuses: " + why);
        com.mrgregles.bsp_core.relocation.Mask big = new com.mrgregles.bsp_core.relocation.Mask(
                new com.mrgregles.bsp_core.relocation.region.Region(com.mrgregles.bsp_core.relocation.region.Shape.SPHERE, 9, 9, 9, 0, 0, 0), mid, Direction.NORTH);
        check(big.test(h.absolutePos(o)), "the big sphere holds the whole tank");
        check(com.mrgregles.bsp_core.relocation.RelocationHandlers.refusal(level, whole, whole.offset(EAST), big) == null, "a shape holding all of it may move");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "relocation_steal", timeoutTicks = 100)
    public static void relocation_refuses_near_a_steal(GameTestHelper h) {
        // mock players are not on the player list, so the steal ends at its next tick: everything here happens in this one
        ServerLevel level = h.getLevel();
        BlockPos t = new BlockPos(3, 1, 3);
        ShatterTotemBlockEntity be = totem(h, t, UUID.randomUUID());
        be.setTier(1);
        ServerPlayer thief = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        BlockPos abs = h.absolutePos(t);
        thief.setPos(abs.getX() + 1.5, abs.getY(), abs.getZ() + 0.5);
        be.tryStartSteal(thief);
        check(be.getSteal().isPresent(), "the steal started");
        String why = BlockMover.refusal(level, box(h, new BlockPos(1, 1, 1), new BlockPos(5, 2, 5)), EAST);
        check(why != null && why.contains("being stolen"), "the totem being stolen refuses: " + why);
        why = BlockMover.refusal(level, box(h, new BlockPos(9, 1, 9), new BlockPos(10, 2, 10)), EAST);
        check(why != null && why.contains("steal is running"), "a box 8 blocks away refuses: " + why);
        h.succeed();
    }

    // ------------------------------------------------------------------ the api for other mods (RL-5i)

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_event_tells_where_blocks_went(GameTestHelper h) {
        listen();
        MinecraftServer server = server(h);
        BlockPos stone = new BlockPos(3, 2, 3);
        h.setBlock(stone, Blocks.STONE);
        Box from = box(h, new BlockPos(2, 2, 2), new BlockPos(4, 3, 4));
        BlockMover m = BlockMover.start(h.getLevel(), from, EAST, BUDGET, "gametest", null);
        Restorer[] back = new Restorer[1];
        h.startSequence()
                .thenWaitUntil(() -> moved(m))
                .thenExecute(() -> {
                    var e = RELOCATED.stream().filter(x -> x.getMin().equals(from.min()) && x.getOffset().equals(new BlockPos(EAST))).findFirst();
                    check(e.isPresent(), "a Moved event names the box and the offset");
                    check(e.get().isMoved(h.absolutePos(stone)) && !e.get().isMoved(h.absolutePos(stone).offset(EAST)), "it says the stone went");
                    check(!e.get().isRestore() && e.get().oldEntryWins() && e.get().getDimension().equals(h.getLevel().dimension()), "a move, old entries win");
                    try {
                        back[0] = Restorer.start(server, m.id, BUDGET, "gametest", null);
                    } catch (IOException ex) {
                        throw new GameTestAssertException("backup unreadable: " + ex);
                    }
                })
                .thenWaitUntil(() -> check(back[0] != null && back[0].finished(), "still restoring"))
                .thenExecute(() -> {
                    var e = RELOCATED.stream().filter(x -> x.isRestore() && x.getMin().equals(from.min().offset(EAST))).findFirst();
                    check(e.isPresent() && e.get().getOffset().equals(BlockPos.ZERO.subtract(new BlockPos(EAST))), "the restore posts one going back");
                    check(e.get().isMoved(h.absolutePos(stone).offset(EAST)), "it says the stone went back");
                    h.assertBlockPresent(Blocks.STONE, stone);
                    Backups.forget(server, m.id);
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 100)
    public static void relocation_check_event_can_refuse(GameTestHelper h) {
        listen();
        Box from = box(h, new BlockPos(2, 2, 2), new BlockPos(4, 3, 4));
        REFUSE_AT.add(from.min());
        try {
            String why = BlockMover.refusal(h.getLevel(), from, EAST);
            check("the test's listener says no".equals(why), "a Check listener refuses the move: " + why);
        } finally {
            REFUSE_AT.remove(from.min());
        }
        check(BlockMover.refusal(h.getLevel(), from, EAST) == null, "without it the move may go");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 100)
    public static void relocation_sister_mod_blocks_wait_for_their_mod(GameTestHelper h) {
        ResourceLocation portal = new ResourceLocation("bsp_teleport", "portal_core");
        check(com.mrgregles.bsp_core.relocation.compat.SisterModsHandler.refused(portal), "a BSP-Teleport block is refused");
        check(!com.mrgregles.bsp_core.relocation.compat.SisterModsHandler.refused(new ResourceLocation("minecraft", "stone")), "a vanilla block is not");
        com.mrgregles.bsp_core.api.BspRelocation.handlesBlocksOf("bsp_teleport");
        try {
            check(!com.mrgregles.bsp_core.relocation.compat.SisterModsHandler.refused(portal), "once BSP-Teleport handles its blocks they move");
        } finally {
            com.mrgregles.bsp_core.relocation.compat.SisterModsHandler.stopsHandlingForTest("bsp_teleport");
        }
        h.succeed();
    }

    // ---- RL-A6e: Anti-Totems and Demo Totems, the landing world in the event

    /** RL-A6e, Q51, RL-3: an Anti-Totem and a Demo Totem refuse a move, as admin blocks do. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 40)
    public static void relocation_anti_totems_and_demo_totems_refuse_like_admin_blocks(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        for (Block b : new Block[]{ModBlocks.ANTI_TOTEM.get(), ModBlocks.DEMO_TOTEM.get()}) {
            check(com.mrgregles.bsp_core.relocation.compat.BspCoreHandler.adminOnly(b.defaultBlockState()), b + " is placed by admins only");
            h.setBlock(new BlockPos(2, 1, 2), b);
            try {
                String why = BlockMover.refusal(level, box(h, new BlockPos(1, 1, 1), new BlockPos(3, 2, 3)), EAST);
                check(why != null && why.contains("admin block"), b + " refuses the move: " + why);
            } finally {
                h.setBlock(new BlockPos(2, 1, 2), Blocks.AIR);
            }
        }
        com.mrgregles.bsp_core.zone.ZoneLedger.get(server(h)).remove(at(h, new BlockPos(2, 1, 2)));
        h.succeed();
    }

    /** RL-A6e, RL-9b: the Moved event names the world the blocks land in when a move crosses to the Nether. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1500)
    public static void relocation_the_event_names_the_landing_world(GameTestHelper h) {
        listen();
        ServerLevel level = h.getLevel(), nether = server(h).getLevel(net.minecraft.world.level.Level.NETHER);
        check(nether != null, "the Nether is there");
        h.setBlock(new BlockPos(3, 2, 3), Blocks.STONE);
        Box from = box(h, new BlockPos(2, 2, 2), new BlockPos(4, 3, 4));
        Vec3i up = new Vec3i(0, 200 - from.min().getY(), 0); // above the Nether's roof, where it is air
        for (BlockPos p : BlockPos.betweenClosed(from.min().offset(up), from.max().offset(up))) {
            nether.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
        net.minecraft.world.level.ChunkPos cp = new net.minecraft.world.level.ChunkPos(from.min());
        nether.setChunkForced(cp.x, cp.z, true);
        BlockMover m = BlockMover.start(level, from, nether, up, null, BUDGET, "gametest", null);
        h.startSequence()
                .thenWaitUntil(() -> check(m.finished(), "the move finished"))
                .thenExecute(() -> {
                    try {
                        check(m.phase() == BlockMover.Phase.DONE, "it moved: " + m.phase() + " " + m.refusal());
                        var e = RELOCATED.stream().filter(x -> !x.isRestore() && x.getMin().equals(from.min()) && x.getOffset().equals(new BlockPos(up))).findFirst();
                        check(e.isPresent(), "a Moved event was posted");
                        check(e.get().getDimension().equals(net.minecraft.world.level.Level.OVERWORLD) && e.get().getToDimension().equals(net.minecraft.world.level.Level.NETHER),
                                "it leaves the overworld and lands in the Nether: " + e.get().getDimension() + " to " + e.get().getToDimension());
                    } finally {
                        for (BlockPos p : BlockPos.betweenClosed(from.min().offset(up), from.max().offset(up))) {
                            nether.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
                        }
                        nether.setChunkForced(cp.x, cp.z, false);
                        Backups.forget(server(h), m.id);
                    }
                })
                .thenSucceed();
    }

    /**
     * RL-A6f, Q49: a steal running within 150 blocks of the landing refuses a move whose box is far from it: at 149 and 150 it refuses, at
     * 151 it does not. All in one tick (a mock thief's steal ends at its next tick).
     */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 40)
    public static void relocation_a_steal_150_blocks_from_the_landing_refuses_151_does_not(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos t = new BlockPos(3, 1, 3);
        ShatterTotemBlockEntity be = totem(h, t, UUID.randomUUID());
        be.setTier(1);
        BlockPos s = h.absolutePos(t);
        Box from = Box.of(level.dimension(), s.offset(300, 0, 0), s.offset(301, 0, 0)); // 299 blocks from the steal
        for (int x = (s.getX() + 140) >> 4; x <= (s.getX() + 310) >> 4; x++) {
            level.getChunk(x, s.getZ() >> 4); // the box and every landing loaded, so the refusal looks at them
        }
        ServerPlayer thief = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        thief.setPos(s.getX() + 1.5, s.getY(), s.getZ() + 0.5);
        try {
            be.tryStartSteal(thief);
            check(be.getSteal().isPresent(), "the steal started");
            for (int gap : new int[]{149, 150, 151}) {
                String why = BlockMover.refusal(level, from, new Vec3i(gap - 300, 0, 0)); // the landing's near edge is gap blocks from the steal
                if (gap <= 150) {
                    check(why != null && why.contains("steal is running"), "a landing " + gap + " blocks from the steal refuses: " + why);
                } else {
                    check(why == null, "a landing 151 blocks from it does not: " + why);
                }
            }
        } finally {
            UUID id = be.totemId();
            be.setOwner(null);
            h.setBlock(t, Blocks.AIR);
            var ledger = com.mrgregles.bsp_core.data.TotemLedger.get(server(h));
            ledger.recordRemoved(GlobalPos.of(level.dimension(), s));
            if (id != null) {
                ledger.forget(id);
            }
        }
        h.succeed();
    }
}
