package com.mrgregles.bsp_core.relocation;

import com.mrgregles.bsp_core.BSPCore;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.annotation.Nullable;

/**
 * The every-block sweep of the exact-copy audit (Completion Plan RL-A5): every block of the given mods, placed with its default state
 * (and so its default block entity) in rounds of up to 32, one air block apart, on a stone floor in a box walled in barrier; each round
 * is moved and restored all at once ({@link BlockMover#allAtOnce}, {@link Restorer#allAtOnce}) and recorded with {@link ExactCopy}.
 * Each block gets one outcome: exact, refused (with the reason; the move refused it, which is a rule, not a fault), or what differed,
 * by its place in the round. Server thread only; driven by the server tick.
 *
 * <p>For GameTests (each dev flag loads its own pack mods) and, later, an admin check in a single-player copy of the real pack.
 */
@Mod.EventBusSubscriber(modid = BSPCore.MODID)
public final class Sweep {
    /** One block's outcome. */
    public record Result(String block, String outcome) {
        public boolean ok() {
            return outcome.equals("exact") || outcome.startsWith("refused") || outcome.startsWith("skipped");
        }
    }

    private enum Step { PLACE, SETTLE, MOVE, MOVING, RESTORE, RESTORING, CLEAR, DONE }

    private static final List<Sweep> RUNNING = new ArrayList<>();
    /** Blocks the sweep leaves out, with why: each needs its own targeted test instead. */
    private static final Map<String, String> SKIP = Map.ofEntries(
            Map.entry("enderio:powered_light", "a light is checked lit, with its nodes, by its own exact test (relocation_ender_io_lit_light_and_its_nodes_move_exactly)"),
            Map.entry("enderio:light", "a light is checked lit, with its nodes, by its own exact test (relocation_ender_io_lit_light_and_its_nodes_move_exactly)"),
            Map.entry("chiselsandbits:chiseled", "one with no bits in it, as placed here, takes itself away once it is loaded (real ones: relocation_chiseled_blocks_keep_their_bits)"),
            Map.entry("ae2:debug_", "a debug block with random contents"),
            Map.entry("titanium:block_test", "Titanium's test block (client classes on a server)"),
            Map.entry("create:large_water_wheel", "schedules a tick of its own as it loads (harmless; seen in the pipes run)"),
            Map.entry("create_connected:kinetic_bridge", "schedules a tick of its own as it loads (harmless; seen in the pipes run)"),
            Map.entry("powah:energy_cell_creative", "a creative cell reads 0 after any load and refills on its first tick"),
            Map.entry("industrialforegoing:simple_black_hole_unit", "an empty unit's display stack reads 1, then 0 after any load (a load quirk, not the move's)"),
            Map.entry("industrialforegoing:advanced_black_hole_unit", "an empty unit's display stack reads 1, then 0 after any load (a load quirk, not the move's)"),
            Map.entry("industrialforegoing:supreme_black_hole_unit", "an empty unit's display stack reads 1, then 0 after any load (a load quirk, not the move's)"),
            Map.entry("industrialforegoing:common_black_hole_unit", "an empty unit's display stack reads 1, then 0 after any load (a load quirk, not the move's)"),
            Map.entry("industrialforegoing:pity_black_hole_unit", "an empty unit's display stack reads 1, then 0 after any load (a load quirk, not the move's)"));
    /**
     * World data a mod keeps after its block is broken, so the guard on records left at the empty places passes it: Railcraft keeps a
     * token ring after its last token signal is broken (token signals are refused by rule and never move, so it hides nothing).
     */
    private static final List<String> LEFT_BY_A_BREAK = List.of("/railcraft.tokens ");
    private static final Pattern REL = Pattern.compile("@\\((-?\\d+),(-?\\d+),(-?\\d+)\\)");
    /** The place a refusal names ("The Train Track at 1, 2, 3 ...", "The mod:block block at 1, 2, 3 ..."). */
    private static final Pattern REFUSED_AT = Pattern.compile("\\bat (-?\\d+),? (-?\\d+),? (-?\\d+)");

    private final ServerLevel level;
    private final Box from, to;
    private final Vec3i offset;
    private final List<Block> queue;
    private final Consumer<List<Result>> done;
    private final List<Result> results = new ArrayList<>();
    private final List<BlockPos> grid = new ArrayList<>();
    private final ChunkHold hold, toHold;
    /** The round being worked on: grid position to block. */
    private final Map<BlockPos, Block> round = new LinkedHashMap<>();
    private Step step = Step.PLACE;
    private boolean firstRound = true;
    /** Round places whose block cannot stand there; and the places of those that broke off during the jump (skipped, lines set aside). */
    private final java.util.Set<BlockPos> fragile = new java.util.HashSet<>();
    private final java.util.Set<String> gone = new java.util.HashSet<>();
    private int wait;
    private ExactCopy.Snapshot baseFrom, baseTo, base, landingBefore, landing, oldPlace, landingThen, home, landingAfter;
    private BlockMover mover;
    private Restorer restorer;
    /**
     * RL-A7e: where each round's move stops, as a server that died would leave it ({@link BlockMover#haltAt}), or null for a whole move.
     * A stopped round moves at {@link #STOPPED_BUDGET} positions a tick (the hook needs ticks), is held again from its journal as a
     * restart does ({@link Backups#startupCheck}) and restored: the old place must be the round as placed, the landing as it was.
     */
    @Nullable
    private final BlockMover.Phase haltPhase;
    private final int haltPositions;
    private boolean stopped;
    static final int STOPPED_BUDGET = 64;
    /**
     * FR-7: {@code haltPhase} DONE: the round lands whole; then every block of it is broken there ({@code haltPositions} 1) or all stay
     * (0), and a full rollback must make the old place the round as placed, from the backup alone, and the landing what it was.
     */
    private final boolean rollback;
    private boolean raided;
    /** FR-9: {@code haltPositions} 2 or 3 (as 0 and 1): a plain restore brings the round home first; it is broken and rolled back there. */
    private boolean broughtHome;

    private Sweep(ServerLevel level, Box from, Vec3i offset, List<Block> blocks, Consumer<List<Result>> done, @Nullable BlockMover.Phase haltPhase,
                  int haltPositions) {
        this.rollback = haltPhase == BlockMover.Phase.DONE;
        this.haltPhase = rollback ? null : haltPhase;
        this.haltPositions = haltPositions;
        this.level = level;
        this.from = from;
        this.offset = offset;
        this.to = from.offset(offset);
        this.queue = new ArrayList<>();
        for (Block b : blocks) {
            // a block with no item is only ever part of another (a light node, a bounding block, a moving piston): placed bare it means
            // nothing (an Ender IO light node with no light)
            String id = String.valueOf(ForgeRegistries.BLOCKS.getKey(b));
            String skip = SKIP.entrySet().stream().filter(e -> id.startsWith(e.getKey())).map(Map.Entry::getValue).findFirst().orElse(null);
            if (skip != null) {
                results.add(new Result(id, "skipped: " + skip));
            } else if (b.asItem() == net.minecraft.world.item.Items.AIR) {
                results.add(new Result(String.valueOf(ForgeRegistries.BLOCKS.getKey(b)), "skipped: no item (only part of another block)"));
            } else {
                queue.add(b);
            }
        }
        this.done = done;
        for (int y = from.min().getY() + 1; y <= from.max().getY() - 1; y += 2) {
            for (int z = from.min().getZ() + 1; z <= from.max().getZ() - 1; z += 2) {
                for (int x = from.min().getX() + 1; x <= from.max().getX() - 1; x += 2) {
                    grid.add(new BlockPos(x, y, z));
                }
            }
        }
        this.hold = new ChunkHold(level);
        this.toHold = new ChunkHold(level);
        hold.add(from);
        toHold.add(to);
    }

    /**
     * Sweeps {@code blocks} in {@code from} (moved by {@code offset}, in the same world, not overlapping). The box's bottom layer is
     * the floor; grid cells are one in from every face. {@code done} gets every block's outcome.
     */
    public static Sweep start(ServerLevel level, Box from, Vec3i offset, List<Block> blocks, Consumer<List<Result>> done) {
        return start(level, from, offset, blocks, done, null, 0);
    }

    /** RL-A7e: as above, each round's move stopped in {@code haltPhase} once {@code haltPositions} of it are done, then restored. */
    public static Sweep start(ServerLevel level, Box from, Vec3i offset, List<Block> blocks, Consumer<List<Result>> done,
                              @Nullable BlockMover.Phase haltPhase, int haltPositions) {
        Sweep s = new Sweep(level, from, offset, blocks, done, haltPhase, haltPositions);
        s.walls(from);
        s.walls(s.to);
        RUNNING.add(s);
        return s;
    }

    /** Every block of these mods (by id), less fluids' blocks. */
    public static List<Block> blocksOf(java.util.Collection<String> mods) {
        List<Block> out = new ArrayList<>();
        for (Map.Entry<net.minecraft.resources.ResourceKey<Block>, Block> e : ForgeRegistries.BLOCKS.getEntries()) {
            ResourceLocation id = e.getKey().location();
            if (mods.contains(id.getNamespace()) && !(e.getValue() instanceof LiquidBlock) && !e.getValue().defaultBlockState().isAir()) {
                out.add(e.getValue());
            }
        }
        out.sort(java.util.Comparator.comparing(b -> String.valueOf(ForgeRegistries.BLOCKS.getKey(b))));
        return out;
    }

    public boolean finished() {
        return step == Step.DONE;
    }

    public List<Result> results() {
        return List.copyOf(results);
    }

    private void walls(Box box) {
        BlockPos lo = box.min().offset(-1, -1, -1), hi = box.max().offset(1, 1, 1);
        for (BlockPos p : BlockPos.betweenClosed(lo, hi)) {
            if (!box.contains(p)) {
                level.setBlock(p, Blocks.BARRIER.defaultBlockState(), 2);
            }
        }
    }

    /** Both places back to air and a stone floor, with no block entity dropping anything, and no entities but players. */
    private void clear() {
        for (Box b : new Box[]{from, to}) {
            for (BlockPos p : BlockPos.betweenClosed(b.min(), b.max())) {
                BlockState s = p.getY() == b.min().getY() ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState();
                if (level.getBlockState(p) != s) {
                    try { // as a break does, so mods let go of what they record by position (a raw clear left orphans)
                        level.setBlock(p, s, 3);
                    } catch (RuntimeException e) {
                        RawBlocks.set(level, RawBlocks.chunk(level, p), p.immutable(), s);
                    }
                }
                // a block entity left at a block that has none (stairs hand their removal to their base block, so Ender IO's painted
                // stairs leave theirs when broken): gone, as a chunk reload would drop it, so the next round does not record it
                if (!level.getBlockState(p).hasBlockEntity() && level.getChunkAt(p).getBlockEntities().containsKey(p)) {
                    level.removeBlockEntity(p);
                }
            }
            WaitingTicks.clear(level, b.boundingBox());
            for (Entity e : level.getEntities((Entity) null, b.aabb().inflate(1), x -> !(x instanceof Player))) {
                e.discard();
            }
        }
    }

    /** Everything at the landing broken, but for its floor, as {@link #clear} breaks it; what it spills is taken. */
    private void raid() {
        Box to = haltPositions >= 2 ? from : this.to;
        for (int pass = 0; pass < 2; pass++) { // twice: tomatoes on a rope leave the rope, which a rollback would take for built there since
            for (BlockPos p : BlockPos.betweenClosed(to.min().above(), to.max())) {
                if (!level.getBlockState(p).isAir()) {
                    try {
                        level.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
                    } catch (RuntimeException e) {
                        RawBlocks.set(level, RawBlocks.chunk(level, p), p.immutable(), Blocks.AIR.defaultBlockState());
                    }
                }
            }
        }
        for (Entity e : level.getEntities((Entity) null, to.aabb().inflate(1), x -> !(x instanceof Player))) {
            e.discard();
        }
    }

    private String id(Block b) {
        return String.valueOf(ForgeRegistries.BLOCKS.getKey(b));
    }

    private void tick() {
        if (wait > 0) {
            wait--;
            return;
        }
        switch (step) {
            case PLACE -> {
                if (!hold.ready() || !toHold.ready()) {
                    return;
                }
                clear();
                round.clear();
                if (queue.isEmpty()) {
                    step = Step.DONE;
                    hold.release();
                    toHold.release();
                    done.accept(results());
                    return;
                }
                baseFrom = ExactCopy.take(level, from);
                baseTo = ExactCopy.take(level, to);
                stale();
                for (BlockPos p : grid) {
                    if (queue.isEmpty()) {
                        break;
                    }
                    Block b = queue.remove(0);
                    try {
                        level.setBlock(p, b.defaultBlockState(), 3);
                        round.put(p, b);
                        String ns = String.valueOf(ForgeRegistries.BLOCKS.getKey(b).getNamespace());
                        // as a player places it: several mods record their block here (Refined Storage's nodes). Not Mekanism's: an
                        // owned Mekanism machine asks the server's profile cache, which a GameTest server has not (it crashes as it ticks)
                        if (!ns.contains("mekanism")) try {
                            b.setPlacedBy(level, p, level.getBlockState(p), net.minecraftforge.common.util.FakePlayerFactory.getMinecraft(level),
                                    new net.minecraft.world.item.ItemStack(b.asItem()));
                        } catch (RuntimeException | LinkageError e) {
                            // an owner lookup the test server cannot answer: placed without it
                        }
                    } catch (RuntimeException | LinkageError e) {
                        BSPCore.LOGGER.warn("BSP-Core relocation sweep: {} could not be placed", id(b), e);
                        // its own placing failed (a framed rail given a block entity as it broke off): stood there directly, so its move is checked
                        try {
                            var chunk = RawBlocks.chunk(level, p);
                            RawBlocks.set(level, chunk, p, Blocks.AIR.defaultBlockState());
                            RawBlocks.set(level, chunk, p, b.defaultBlockState());
                            var be = b instanceof net.minecraft.world.level.block.EntityBlock made ? made.newBlockEntity(p, b.defaultBlockState()) : null;
                            if (be != null) {
                                chunk.addAndRegisterBlockEntity(be);
                            }
                            round.put(p, b);
                        } catch (RuntimeException | LinkageError again) {
                            results.add(new Result(id(b), "error placing: " + again));
                            RawBlocks.set(level, RawBlocks.chunk(level, p), p, Blocks.AIR.defaultBlockState());
                        }
                    }
                }
                // a block in the air (the upper layer) that would fall stands on stone, which goes with the round (only those: a stone
                // under a block that merely cannot stand changed its neighbours, and tracks and a cable bus below went)
                for (Map.Entry<BlockPos, Block> e : round.entrySet()) {
                    BlockPos p = e.getKey(), under = p.below();
                    BlockState s = level.getBlockState(p);
                    boolean needs;
                    try {
                        needs = s.getBlock() instanceof net.minecraft.world.level.block.FallingBlock;
                    } catch (RuntimeException | LinkageError ex) {
                        needs = false;
                    }
                    if (needs && under.getY() > from.min().getY() && level.getBlockState(under).isAir()) {
                        // no shape updates: the block under the support (on the floor) must not be told of it (a flower there would go)
                        level.setBlock(under, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                    }
                }
                wait = 2;
                step = Step.SETTLE;
            }
            case SETTLE -> step = Step.MOVE;
            case MOVE -> {
                // a block no longer where it was placed (fell, turned into another, broke off): skipped, as it is not the block placed
                for (net.minecraft.world.entity.item.FallingBlockEntity f : level.getEntitiesOfClass(net.minecraft.world.entity.item.FallingBlockEntity.class, from.aabb().inflate(1))) {
                    f.discard();
                }
                round.entrySet().removeIf(r -> {
                    if (level.getBlockState(r.getKey()).getBlock() != r.getValue()) {
                        results.add(new Result(id(r.getValue()), "skipped: does not stay where placed (fell, broke off or turned into another block)"));
                        level.setBlock(r.getKey(), Blocks.AIR.defaultBlockState(), 3);
                        return true;
                    }
                    return false;
                });
                // blocks that cannot stand where they are (canSurvive false): any block update may break them off, the jump's wake too
                fragile.clear();
                gone.clear();
                for (Map.Entry<BlockPos, Block> r : round.entrySet()) {
                    try {
                        if (!level.getBlockState(r.getKey()).canSurvive(level, r.getKey())) {
                            fragile.add(r.getKey().immutable());
                        }
                    } catch (RuntimeException | LinkageError ex) {
                        // moved as it is
                    }
                }
                // a block that cannot stand alone (a track with no rail, half a double flower) pops as it is placed: skipped
                for (net.minecraft.world.entity.item.ItemEntity e : level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, from.aabb().inflate(1))) {
                    BlockPos at = e.blockPosition();
                    round.entrySet().removeIf(r -> {
                        if (r.getKey().getX() == at.getX() && r.getKey().getZ() == at.getZ() && Math.abs(r.getKey().getY() - at.getY()) <= 1) {
                            results.add(new Result(id(r.getValue()), "skipped: cannot stand alone (popped when placed)"));
                            level.setBlock(r.getKey(), Blocks.AIR.defaultBlockState(), 3);
                            return true;
                        }
                        return false;
                    });
                    e.discard();
                }
                for (net.minecraft.world.entity.item.ItemEntity e : level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, from.aabb().inflate(1))) {
                    e.discard();
                }
                if (round.isEmpty()) {
                    step = Step.CLEAR;
                    return;
                }
                String why = BlockMover.refusal(level, from, offset);
                if (why != null) {
                    refused(why);
                    return;
                }
                try {
                    landing = null;
                    stopped = false;
                    Consumer<BlockMover> before = m -> {
                        base = ExactCopy.take(level, from).minusBaseline(baseFrom).minusBaseline(baseTo);
                        landingBefore = ExactCopy.take(level, to).minusBaseline(baseTo).minusBaseline(baseFrom);
                    };
                    mover = BlockMover.start(level, from, level, offset, null, haltPhase == null ? 1 : STOPPED_BUDGET, "relocation sweep", m -> {
                        if (m.phase() == BlockMover.Phase.DONE) {
                            landing = ExactCopy.take(level, to).minusBaseline(baseTo).minusBaseline(baseFrom);
                            oldPlace = ExactCopy.take(level, from).minusBaseline(baseFrom).minusBaseline(baseTo);
                        }
                    });
                    if (haltPhase == null) {
                        mover.allAtOnce(before);
                    } else {
                        mover.beforeRead(before).haltAt(haltPhase, haltPositions, false);
                    }
                    step = Step.MOVING;
                } catch (RuntimeException e) {
                    refused(String.valueOf(e.getMessage()));
                }
            }
            case MOVING -> {
                if (mover.halted()) {
                    // RL-A7e: as after a restart: the old server's hold is gone, the start-up check holds both places again
                    Freeze.release(mover.id);
                    if (Backups.startupCheck(level.getServer(), mover.id::equals).size() != 1) {
                        all("the start-up check did not hold the stopped move again");
                        Backups.forget(level.getServer(), mover.id);
                        Freeze.release(mover.id);
                        step = Step.CLEAR;
                        return;
                    }
                    stopped = true;
                    step = Step.RESTORE;
                    return;
                }
                if (!mover.finished()) {
                    return;
                }
                if (mover.phase() != BlockMover.Phase.DONE || landing == null) {
                    String why = mover.refusal() != null ? mover.refusal() : "the move failed: " + mover.phase();
                    if (mover.refusal() != null) {
                        refused(why);
                    } else {
                        all("move failed: " + why + (mover.handlerErrors().isEmpty() ? "" : " " + mover.handlerErrors()));
                        Backups.forget(level.getServer(), mover.id);
                        step = Step.CLEAR;
                    }
                    return;
                }
                List<String> lines = new ArrayList<>(ExactCopy.diff(base, landing));
                lines.addAll(drops(false)); // the record leaves dropped items out by rule: a move that drops anything doubles it
                for (String l : ExactCopy.leftovers(oldPlace)) {
                    lines.add("left at the old place: " + l);
                }
                if (!mover.handlerErrors().isEmpty()) {
                    lines.add("handler errors: " + mover.handlerErrors());
                }
                attribute("move", lines);
                step = Step.RESTORE;
            }
            case RESTORE -> {
                if (rollback && haltPositions >= 2 && !broughtHome) {
                    try {
                        restorer = Restorer.start(level.getServer(), mover.id, 1, "relocation sweep", r -> {}).allAtOnce(null);
                        step = Step.RESTORING;
                    } catch (java.io.IOException | RuntimeException e) {
                        all("restore did not start: " + e);
                        step = Step.CLEAR;
                    }
                    return;
                }
                if (rollback && haltPositions % 2 == 1 && !raided) {
                    raid();
                    raided = true;
                    wait = 5; // what mods do about a broken block a little later
                    return;
                }
                raided = false;
                try {
                    Consumer<Restorer> after = r -> {
                        if (r.phase() == Restorer.Phase.DONE) {
                            home = ExactCopy.take(level, from).minusBaseline(baseFrom).minusBaseline(baseTo);
                            landingAfter = ExactCopy.take(level, to).minusBaseline(baseTo).minusBaseline(baseFrom);
                        }
                    };
                    home = null;
                    restorer = (rollback ? Restorer.rollback(level.getServer(), mover.id, 1, "relocation sweep", false, after)
                            : Restorer.start(level.getServer(), mover.id, 1, "relocation sweep", after)).allAtOnce(r -> landingThen = ExactCopy.take(level, to).minusBaseline(baseTo).minusBaseline(baseFrom));
                    step = Step.RESTORING;
                } catch (java.io.IOException | RuntimeException e) {
                    all("restore did not start: " + e);
                    step = Step.CLEAR;
                }
            }
            case RESTORING -> {
                if (!restorer.finished()) {
                    return;
                }
                if (rollback && haltPositions >= 2 && !broughtHome) {
                    broughtHome = true;
                    step = Step.RESTORE;
                    return;
                }
                broughtHome = false;
                if (restorer.phase() != Restorer.Phase.DONE || home == null) {
                    all("restore failed: " + restorer.phase() + " " + restorer.gaveUp());
                } else if (rollback) {
                    List<String> lines = new ArrayList<>(ExactCopy.diff(ExactCopy.renamed(base, home, restorer.renamed()), home));
                    lines.addAll(drops(true));
                    for (String l : ExactCopy.diff(landingBefore, landingAfter)) {
                        lines.add("the landing after the rollback: " + l);
                    }
                    if (!restorer.handlerErrors().isEmpty()) {
                        lines.add("handler errors: " + restorer.handlerErrors());
                    }
                    attribute(haltPositions % 2 == 1 ? "rollback of a broken base" : "rollback", lines);
                } else if (stopped) {
                    // RL-A7e: a stopped move's restore: the old place is the round as it was read, the landing as it was before
                    List<String> lines = new ArrayList<>(ExactCopy.diff(ExactCopy.expectedAfterStoppedRestore(base, landingThen), home));
                    lines.addAll(drops(true));
                    for (String l : ExactCopy.diff(landingBefore, landingAfter)) {
                        lines.add("the landing after the restore: " + l);
                    }
                    if (restorer.report().kept != 0) {
                        lines.add("the restore kept " + restorer.report().kept + " positions as they were");
                    }
                    attribute("restore after a stop in " + haltPhase, lines);
                } else {
                    List<String> lines = new ArrayList<>(ExactCopy.diff(landingThen, home));
                    lines.addAll(drops(true));
                    for (String l : ExactCopy.diff(landingBefore, landingAfter)) {
                        lines.add("the landing after the restore: " + l);
                    }
                    attribute("restore", lines);
                }
                Backups.forget(level.getServer(), mover.id);
                for (Map.Entry<BlockPos, Block> e : round.entrySet()) {
                    if (results.stream().noneMatch(r -> r.block().equals(id(e.getValue())))) {
                        results.add(new Result(id(e.getValue()), "exact"));
                    }
                }
                step = Step.CLEAR;
            }
            case CLEAR -> {
                clear(); // then a few ticks: mods let go of a broken block's records through their own queues (Railcraft's charge rows)
                step = Step.PLACE;
                wait = 5;
            }
            default -> {
            }
        }
    }

    /**
     * Saved-data records naming the empty places before a round: an equal record made by this round would be taken for the baseline
     * and missed (a raw clear in an earlier run left Refined Storage nodes that hid a round). Before the first round they are the test
     * world's (delete it and run again); later, a block of the round before left them though it was broken.
     */
    private void stale() {
        List<String> lines = new ArrayList<>();
        for (ExactCopy.Snapshot s : new ExactCopy.Snapshot[]{baseFrom, baseTo}) {
            s.entries.forEach((k, v) -> {
                if (k.startsWith("record ") && LEFT_BY_A_BREAK.stream().noneMatch(k::contains)) {
                    lines.add(k + " = " + v);
                }
            });
        }
        if (!lines.isEmpty()) {
            results.add(new Result(firstRound ? "(the test world)" : "(the round before)", "records left at the empty places, which can hide "
                    + "a round's own: " + ExactCopy.summary(lines, 4)));
        }
        firstRound = false;
    }

    /** Items lying in either place (they would be copies: a move or a restore never drops anything), named by place; then removed. */
    /** {@code restored}: after the restore (a block of the round should stand at home), else after the move (at the landing). */
    private List<String> drops(boolean restored) {
        List<String> out = new ArrayList<>();
        for (Box b : new Box[]{from, to}) {
            for (net.minecraft.world.entity.item.ItemEntity e : level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, b.aabb().inflate(1))) {
                BlockPos at = e.blockPosition();
                BlockPos rel = at.subtract(b.min());
                e.discard();
                // a block that could not stand where it was broke off at the jump's block updates, as at any: not the jump's doing. Matched
                // by its item, wherever it lies (RL-A7e: a stopped move's restore puts such a block back at home, where it breaks off
                // again, and the item of a break at the other place slides; only blocks that cannot stand anywhere do this)
                Map.Entry<BlockPos, Block> broke = round.entrySet().stream().filter(r -> fragile.contains(r.getKey())
                        && e.getItem().is(r.getValue().asItem())).findFirst().orElse(null);
                // RL-A9b (review A7.9): only if the block no longer stands where it should be now: standing there and dropped too is a copy
                BlockPos now = broke == null ? null : restored ? broke.getKey() : broke.getKey().offset(offset);
                if (broke != null && level.getBlockState(now).is(broke.getValue())) {
                    BlockPos r = broke.getKey().subtract(from.min());
                    out.add("dropped and still standing: @(" + r.getX() + "," + r.getY() + "," + r.getZ() + ") " + e.getItem());
                    continue;
                }
                if (broke != null) {
                    BlockPos r = broke.getKey().subtract(from.min());
                    if (gone.add("@(" + r.getX() + "," + r.getY() + "," + r.getZ() + ")")) {
                        results.add(new Result(id(broke.getValue()), "skipped: cannot stand there (broke off at the jump's block updates, as at any)"));
                    }
                    continue;
                }
                out.add("dropped: @(" + rel.getX() + "," + rel.getY() + "," + rel.getZ() + ") " + e.getItem());
            }
        }
        return out;
    }

    /**
     * The move refused: the block at the place named is recorded as refused and the round tried again without it; a refusal naming
     * no block of the round refuses all of it. (Only a "mod:block block at" message was read before RL-A5's end: handlers that name a
     * block by its name, such as Create's trains and XNet's router, refused whole rounds, whose other blocks went unchecked.)
     */
    private void refused(String why) {
        Matcher m = REFUSED_AT.matcher(why);
        if (m.find()) {
            BlockPos at = new BlockPos(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3)));
            Block b = round.remove(at);
            if (b != null) {
                results.add(new Result(id(b), "refused: " + why));
                try { // as a break does, so the block's records go with it
                    level.setBlock(at, Blocks.AIR.defaultBlockState(), 3);
                } catch (RuntimeException e) {
                    RawBlocks.set(level, RawBlocks.chunk(level, at), at, Blocks.AIR.defaultBlockState());
                }
                // what a refused block leaves behind once broken (Railcraft's token ring) is no part of the round's record
                BlockPos rel = at.subtract(from.min());
                String here = "@(" + rel.getX() + "," + rel.getY() + "," + rel.getZ() + ")";
                ExactCopy.take(level, from).entries.forEach((k, v) -> {
                    if (k.startsWith("record ") && v.contains(here)) {
                        baseFrom.entries.put(k, v);
                    }
                });
                if (!round.isEmpty()) {
                    step = Step.MOVE; // the rest of the round again
                    return;
                }
                step = Step.CLEAR;
                return;
            }
        }
        if (m.find(0)) {
            // RL-A9b (review A7.9): a place no block of the round stands on: a block the round placed beside itself (a second half, a
            // frame). The round's block nearest to it (within 2) is the one refused; the rest of the round is tried again
            BlockPos at = new BlockPos(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3)));
            // of the round's blocks within 2, one of the named block's own mod first (two can be as near), then the nearest
            String mod = String.valueOf(ForgeRegistries.BLOCKS.getKey(level.getBlockState(at).getBlock())).split(":")[0];
            Map.Entry<BlockPos, Block> near = round.entrySet().stream()
                    .filter(r -> Math.max(Math.abs(r.getKey().getX() - at.getX()), Math.max(Math.abs(r.getKey().getY() - at.getY()),
                            Math.abs(r.getKey().getZ() - at.getZ()))) <= 2)
                    .min(java.util.Comparator.<Map.Entry<BlockPos, Block>>comparingInt(r -> id(r.getValue()).startsWith(mod + ":") ? 0 : 1)
                            .thenComparingInt(r -> r.getKey().distManhattan(at))).orElse(null);
            if (near != null) {
                round.remove(near.getKey());
                results.add(new Result(id(near.getValue()), "refused: " + why + " (a block it placed beside itself)"));
                for (BlockPos p : new BlockPos[]{at, near.getKey()}) {
                    try {
                        level.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
                    } catch (RuntimeException e) {
                        RawBlocks.set(level, RawBlocks.chunk(level, p), p, Blocks.AIR.defaultBlockState());
                    }
                }
                step = round.isEmpty() ? Step.CLEAR : Step.MOVE;
                return;
            }
        }
        // RL-A9b: refused naming no block of the round: none of it moved, which is no pass
        all("not moved: the whole round was refused, naming no block of it: " + why);
        step = Step.CLEAR;
    }

    private void all(String outcome) {
        for (Block b : round.values()) {
            results.add(new Result(id(b), outcome));
        }
        round.clear();
    }

    private static final Pattern FLUID_TIMING = Pattern.compile("^changed: tick fluid @\\((-?\\d+),(-?\\d+),(-?\\d+)\\) \\S+: in \\d+ \\S+ -> in \\d+ \\S+$");

    /**
     * A flowing fluid at a face of the box whose next tick came sooner or later, nothing else: the wake's face updates give flowing
     * fluid at a face a tick, by design (RL-A2); the exact tests keep fluids off the faces, and a block here spilled water there.
     */
    private boolean faceFluidTiming(String line) {
        Matcher m = FLUID_TIMING.matcher(line);
        if (!m.matches()) {
            return false;
        }
        int x = Integer.parseInt(m.group(1)), y = Integer.parseInt(m.group(2)), z = Integer.parseInt(m.group(3));
        return x == 0 || z == 0 || y == 0 || x == from.sizeX() - 1 || y == from.sizeY() - 1 || z == from.sizeZ() - 1;
    }

    /** Each line goes to the block whose place it names (a line naming no place goes to every block of the round). */
    private void attribute(String what, List<String> lines) {
        lines.removeIf(this::faceFluidTiming);
        lines.removeIf(l -> gone.stream().anyMatch(l::contains));
        round.keySet().removeIf(p -> {
            BlockPos r = p.subtract(from.min());
            return gone.contains("@(" + r.getX() + "," + r.getY() + "," + r.getZ() + ")");
        });
        if (lines.isEmpty()) {
            return;
        }
        Map<String, List<String>> by = new LinkedHashMap<>();
        for (String line : lines) {
            Matcher m = REL.matcher(line);
            Block b = null;
            if (m.find()) {
                BlockPos at = from.min().offset(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3)));
                b = round.get(at);
            }
            String key = b == null ? "*" : id(b);
            by.computeIfAbsent(key, k -> new ArrayList<>()).add(line);
        }
        for (Map.Entry<String, List<String>> e : by.entrySet()) {
            String text = what + ": " + ExactCopy.summary(e.getValue(), 4);
            if (e.getKey().equals("*")) {
                for (Block b : round.values()) {
                    results.add(new Result(id(b), "in a round that differed (no place named): " + text));
                }
            } else {
                results.add(new Result(e.getKey(), text));
            }
        }
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || RUNNING.isEmpty()) {
            return;
        }
        for (Sweep s : List.copyOf(RUNNING)) {
            try {
                s.tick();
            } catch (RuntimeException e) {
                BSPCore.LOGGER.error("BSP-Core relocation sweep: a round failed", e);
                s.all("sweep error: " + e);
                s.step = Step.CLEAR;
            }
            if (s.finished()) {
                RUNNING.remove(s);
            }
        }
    }
}
