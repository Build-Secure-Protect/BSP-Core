package com.mrgregles.bsp_core.relocation.compat;

import com.mrgregles.bsp_core.admin.AdminBlockItem;
import com.mrgregles.bsp_core.api.BspTotems;
import com.mrgregles.bsp_core.api.event.TotemEvent;
import com.mrgregles.bsp_core.chunk.ChunkLoading;
import com.mrgregles.bsp_core.coin.CoinFactoryBlockEntity;
import com.mrgregles.bsp_core.coin.FactoryPortBlockEntity;
import com.mrgregles.bsp_core.compass.TunerLedger;
import com.mrgregles.bsp_core.data.FactoryLedger;
import com.mrgregles.bsp_core.data.TotemLedger;
import com.mrgregles.bsp_core.decoy.DecoyLedger;
import com.mrgregles.bsp_core.demo.DemoTotemBlockItem;
import com.mrgregles.bsp_core.link.AcceleratorBlockEntity;
import com.mrgregles.bsp_core.link.DeceleratorBlockEntity;
import com.mrgregles.bsp_core.link.LinkPartBlockEntity;
import com.mrgregles.bsp_core.machine.MachinePortBlockEntity;
import com.mrgregles.bsp_core.machine.MultiblockControllerBlockEntity;
import com.mrgregles.bsp_core.machine.TotemForgeBlockEntity;
import com.mrgregles.bsp_core.machine.TotemForgeLedger;
import com.mrgregles.bsp_core.plasma.RunChanges;
import com.mrgregles.bsp_core.relocation.Box;
import com.mrgregles.bsp_core.relocation.RelocationHandler;
import com.mrgregles.bsp_core.relocation.Shift;
import com.mrgregles.bsp_core.tank.TankLedger;
import com.mrgregles.bsp_core.tank.TankPartBlockEntity;
import com.mrgregles.bsp_core.totem.ShatterTotemBlockEntity;
import com.mrgregles.bsp_core.tracking.TrackerRules;
import com.mrgregles.bsp_core.tracking.TransmitterLedger;
import com.mrgregles.bsp_core.vault.VaultLedger;
import com.mrgregles.bsp_core.zone.AntiTotemBlockItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.MinecraftForge;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * BSP-Core's own blocks in a relocation (RL-3).
 *
 * <p><b>Refused:</b> admin-only blocks (shops, the bank, trade posts, anti totems, demo totems and the rest placed with an admin item),
 * a totem or Totem Forge being stolen in the box, any steal running within {@link #STEAL_DISTANCE} blocks of the box or the landing,
 * and a formed multiblock the box cuts in two (Plasma Tank, crucibles and other machines, Coin Factory, Plasma Accelerator, Plasma
 * Decelerator).
 *
 * <p><b>Rewritten</b> in the saved data of BSP-Core block entities, when they point inside the box: tank and interface masters, plasma
 * sources, machine, factory and link controllers, tank ports, Harvest spots, the cloak's centre, a vault's box, Rift Chest placers, and
 * every world position saved as a {@code Dim}/{@code Pos} pair (Accelerator links, a Decelerator's Link Card, Anchor totems, a
 * projector's adopted totem).
 *
 * <p><b>Moved after the blocks:</b> the totem ledger (owner, tier, upgrades, coating, network rows; score follows), chunk holds of
 * totems and projectors (with the chunks picked, laid out as before), decoys, Coin Factories (when placed), Totem Forge pours,
 * Compass Tuners, Coin Vaults, Remote Transmitters, dormant Plasma Tanks, machine tracker tags, and the far end of an Accelerator
 * link that stays behind. Plasma runs in every chunk of both places are walked afresh. Each moved totem posts
 * {@link TotemEvent.Moved}. A Rift Chest keeps nothing by position (its store is the team's).
 */
public final class BspCoreHandler implements RelocationHandler {
    /** No relocation starts within this many blocks of a running steal (brief question 44). */
    public static final int STEAL_DISTANCE = 150;

    @Override
    public String name() {
        return "BSP-Core";
    }

    // ------------------------------------------------------------------ refusals

    /** Whether a block is placed only by admins. */
    public static boolean adminOnly(BlockState state) {
        Item item = state.getBlock().asItem();
        return item instanceof AdminBlockItem || item instanceof AntiTotemBlockItem || item instanceof DemoTotemBlockItem;
    }

    @Nullable
    @Override
    public String refusal(ServerLevel level, Box from, Box to) {
        String why = adminBlock(level, from);
        if (why != null) {
            return why;
        }
        if (!from.dimension().equals(to.dimension())) {
            // a Plasma Tank's record is kept per world (TankLedger): it cannot cross yet (RL-9b)
            BlockPos tank = com.mrgregles.bsp_core.relocation.RelocationHandlers.find(level, from,
                    st -> st.getBlock() instanceof com.mrgregles.bsp_core.tank.TankBlock || st.getBlock() instanceof com.mrgregles.bsp_core.tank.TankExtractorBlock);
            if (tank != null) {
                return "The Plasma Tank at " + tank.toShortString() + " cannot move to another world yet.";
            }
        }
        for (BlockEntity be : blockEntities(level, from)) {
            why = blockEntity(be, from);
            if (why != null) {
                return why;
            }
        }
        BlockPos tank = TankLedger.get(level).cutBy(level, p -> com.mrgregles.bsp_core.relocation.RelocationHandlers.goes(from, p));
        if (tank != null) {
            return "The unformed Plasma Tank at " + tank.toShortString() + " is cut by the edge of the box: move all of it or none.";
        }
        for (BspTotems.StealAnywhere s : BspTotems.stealsAnywhere(level.getServer())) {
            if (s.local() && ((s.dimension().equals(from.dimension()) && distance(from, s.pos()) <= STEAL_DISTANCE)
                    || (s.dimension().equals(to.dimension()) && distance(to, s.pos()) <= STEAL_DISTANCE))) {
                return "A steal is running at " + s.pos().toShortString() + ", within " + STEAL_DISTANCE + " blocks.";
            }
        }
        return null;
    }

    @Nullable
    private static String adminBlock(ServerLevel level, Box box) {
        BlockPos at = com.mrgregles.bsp_core.relocation.RelocationHandlers.find(level, box, BspCoreHandler::adminOnly);
        if (at == null) {
            return null;
        }
        return "The " + level.getBlockState(at).getBlock().getName().getString() + " at " + at.getX() + " " + at.getY() + " " + at.getZ()
                + " is an admin block and is never moved.";
    }

    /** Why this block entity, standing in {@code box}, stops the move. */
    @Nullable
    private static String blockEntity(BlockEntity be, Box box) {
        BlockPos at = be.getBlockPos();
        if (be instanceof ShatterTotemBlockEntity t && t.getSteal().isPresent()) {
            return "The Shatter Totem at " + at.toShortString() + " is being stolen.";
        }
        if (be instanceof TotemForgeBlockEntity f && f.stealing()) {
            return "The Totem Forge at " + at.toShortString() + " is being stolen.";
        }
        String cut = "The %s at " + at.toShortString() + " is cut by the edge of the box: move all of it or none.";
        if (be instanceof TankPartBlockEntity p && p.master() != null) {
            BlockPos m = p.master();
            if (!com.mrgregles.bsp_core.relocation.RelocationHandlers.goes(box, m)) {
                return String.format(cut, "Plasma Tank");
            }
            if (p.isMaster()) { // RL-A9i: every block of the shell: a shape can hold two opposite corners and leave a side out
                for (BlockPos q : com.mrgregles.bsp_core.tank.TankStructure.shell(m, p.w(), p.h(), p.d())) {
                    if (!com.mrgregles.bsp_core.relocation.RelocationHandlers.goes(box, q)) {
                        return String.format(cut, "Plasma Tank");
                    }
                }
            }
        }
        if (be instanceof MultiblockControllerBlockEntity c && c.isFormed()) {
            for (MultiblockControllerBlockEntity.Part part : c.parts()) {
                if (!com.mrgregles.bsp_core.relocation.RelocationHandlers.goes(box, part.pos())) {
                    return String.format(cut, be.getBlockState().getBlock().getName().getString());
                }
            }
        }
        if (be instanceof MachinePortBlockEntity p && p.controller() != null && !com.mrgregles.bsp_core.relocation.RelocationHandlers.goes(box, p.controller())) {
            return String.format(cut, "machine");
        }
        if (be instanceof CoinFactoryBlockEntity f && f.isFormed()) {
            for (CoinFactoryBlockEntity.Part part : f.parts()) {
                if (!com.mrgregles.bsp_core.relocation.RelocationHandlers.goes(box, part.pos())) {
                    return String.format(cut, "Coin Factory");
                }
            }
        }
        if (be instanceof FactoryPortBlockEntity p && p.controller() != null && !com.mrgregles.bsp_core.relocation.RelocationHandlers.goes(box, p.controller())) {
            return String.format(cut, "Coin Factory");
        }
        if (be instanceof AcceleratorBlockEntity a && a.isFormed()) {
            for (BlockPos f : a.framePositions()) {
                if (!com.mrgregles.bsp_core.relocation.RelocationHandlers.goes(box, f)) {
                    return String.format(cut, "Plasma Accelerator");
                }
            }
        }
        if (be instanceof DeceleratorBlockEntity d && d.isFormed() && !com.mrgregles.bsp_core.relocation.RelocationHandlers.goes(box, d.portPos())) {
            return String.format(cut, "Plasma Decelerator");
        }
        if (be instanceof LinkPartBlockEntity p && p.controller() != null && !com.mrgregles.bsp_core.relocation.RelocationHandlers.goes(box, p.controller())) {
            return String.format(cut, "Plasma Accelerator or Decelerator");
        }
        return null;
    }

    /** Blocks between {@code pos} and the nearest block of {@code box} (straight line), 0 inside it. */
    static double distance(Box box, BlockPos pos) {
        double dx = Math.max(0, Math.max(box.min().getX() - pos.getX(), pos.getX() - box.max().getX()));
        double dy = Math.max(0, Math.max(box.min().getY() - pos.getY(), pos.getY() - box.max().getY()));
        double dz = Math.max(0, Math.max(box.min().getZ() - pos.getZ(), pos.getZ() - box.max().getZ()));
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /** The loaded block entities standing in {@code box}. */
    private static List<BlockEntity> blockEntities(ServerLevel level, Box box) {
        List<BlockEntity> out = new ArrayList<>();
        for (int cx = box.minChunkX(); cx <= box.maxChunkX(); cx++) {
            for (int cz = box.minChunkZ(); cz <= box.maxChunkZ(); cz++) {
                for (BlockEntity be : level.getChunk(cx, cz).getBlockEntities().values()) {
                    if (com.mrgregles.bsp_core.relocation.RelocationHandlers.goes(box, be.getBlockPos())) { // only what goes (RL-16 S5)
                        out.add(be);
                    }
                }
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ saved data

    @Override
    public void rewrite(ServerLevel level, BlockState state, CompoundTag tag, Shift shift) {
        if (!tag.getString("id").startsWith("bsp_core:")) {
            return;
        }
        for (String key : new String[] {"Master", "Source", "Origin", "BoxMin", "Controller"}) {
            shift.longPos(tag, key);
        }
        shift.xyzPos(tag, "Controller"); // the machine and factory ports write it as X, Y, Z
        shift.longPosInList(tag, "Ports", "Pos"); // a tank's ports
        harvest(tag, shift);
        shift.longPosInList(tag, "Placers", "At"); // who placed what beside a Rift Chest
        if (tag.contains("Cloak", Tag.TAG_COMPOUND)) {
            shift.longPos(tag.getCompound("Cloak"), "Origin"); // the cloak is drawn round the totem
        }
        shift.globalPairs(tag);
        if (tag.contains("Run", Tag.TAG_COMPOUND)) {
            shift.longArray(tag.getCompound("Run"), "P"); // RL-A4: the cells of a plasma run, as packed positions
        }
    }

    /** A totem's Harvest spots go with it; RL-A9i (review A3.3): one outside the base stays behind, and its ore does not grow back from afar. */
    private static void harvest(CompoundTag tag, Shift shift) {
        if (tag.contains("Harvest", Tag.TAG_LIST)) {
            tag.getList("Harvest", Tag.TAG_COMPOUND).removeIf(t -> !shift.covers(BlockPos.of(((CompoundTag) t).getLong("Pos"))));
            shift.longPosInList(tag, "Harvest", "Pos");
        }
    }

    // ------------------------------------------------------------------ after the move

    @Override
    public void moved(ServerLevel level, Shift shift) {
        MinecraftServer server = level.getServer();
        ServerLevel toLevel = server.getLevel(shift.to().dimension()) == null ? level : server.getLevel(shift.to().dimension());
        List<TotemLedger.Moved> totems = new ArrayList<>();
        // RL-A4 (gap G19), RL-A9i: each step on its own, so one that fails does not leave the others behind; the first error is still thrown
        List<Runnable> steps = new ArrayList<>(List.of(
                () -> totems.addAll(TotemLedger.get(server).relocate(shift)),
                () -> ChunkLoading.relocate(server, shift),
                () -> DecoyLedger.get(server).relocate(shift),
                () -> FactoryLedger.get(server).relocate(shift),
                () -> TotemForgeLedger.get(server).relocate(shift),
                () -> TunerLedger.get(server).relocate(shift),
                () -> VaultLedger.get(server).relocate(shift),
                () -> TransmitterLedger.get(server).relocate(shift),
                () -> TankLedger.get(level).relocate(shift, toLevel),
                () -> com.mrgregles.bsp_core.relocation.landing.BeaconLedger.get(server).relocate(shift), // RL-A4 G7
                () -> TrackerRules.relocated(level, shift),
                () -> bumpRuns(level, shift.from()),
                () -> bumpRuns(toLevel, shift.to()),
                () -> farLinks(toLevel, shift)));
        if (failStepForTest != null) {
            steps.add(0, failStepForTest);
        }
        RuntimeException first = null;
        for (Runnable step : steps) {
            first = attempt(step, first);
        }
        for (TotemLedger.Moved m : totems) {
            first = attempt(() -> MinecraftForge.EVENT_BUS.post(new TotemEvent.Moved(server, m.from(), m.to(), m.owner())), first);
        }
        if (first != null) {
            throw first;
        }
    }

    // ------------------------------------------------------------------ full rollback

    /**
     * FR-7: what our own lists keep of the place that its blocks do not: the chunks picked for a projector, when a Coin Factory was
     * placed (the team limit pauses the newest first), and the plasma of tanks that came apart. Never null: what is listed there now
     * has to go though the copy has nothing.
     */
    @Override
    public CompoundTag outside(ServerLevel level, Box box, java.util.function.Predicate<BlockPos> inside, List<Tag> data) {
        java.util.function.Predicate<BlockPos> in = p -> box.contains(p) && inside.test(p);
        java.util.function.Predicate<GlobalPos> here = g -> g.dimension().equals(level.dimension()) && in.test(g.pos());
        CompoundTag out = new CompoundTag();
        out.put("Projectors", ChunkLoading.projectorsAt(level.getServer(), here));
        out.put("Tanks", TankLedger.get(level).at(in));
        net.minecraft.nbt.ListTag placed = new net.minecraft.nbt.ListTag();
        FactoryLedger.get(level.getServer()).allWithTimes().forEach((owner, slices) -> slices.forEach((g, ms) -> {
            if (here.test(g)) {
                CompoundTag t = new CompoundTag();
                t.putLong("Pos", g.pos().asLong());
                t.putLong("Placed", ms);
                placed.add(t);
            }
        }));
        out.put("Factories", placed);
        return out;
    }

    @Override
    public void outsideBack(ServerLevel level, Box box, java.util.function.Predicate<BlockPos> inside, CompoundTag saved, @Nullable Shift shift) {
        TankLedger.get(level).back(p -> box.contains(p) && inside.test(p), saved.getCompound("Tanks"));
        ChunkLoading.projectorsBack(level.getServer(), saved.getCompound("Projectors"),
                g -> level.getBlockEntity(g.pos()) instanceof com.mrgregles.bsp_core.projector.TotemProjectorBlockEntity);
        for (Tag raw : saved.getList("Factories", Tag.TAG_COMPOUND)) {
            CompoundTag t = (CompoundTag) raw;
            BlockPos at = BlockPos.of(t.getLong("Pos"));
            if (level.getBlockEntity(at) instanceof CoinFactoryBlockEntity f && f.getOwner() != null) {
                FactoryLedger.get(level.getServer()).add(f.getOwner(), GlobalPos.of(level.dimension(), at), t.getLong("Placed"));
            }
        }
    }

    /** FR-2: a block a full rollback put back from the backup is in our lists again, as it stands now. */
    public static void listAgain(ServerLevel level, BlockPos pos) {
        net.minecraft.core.GlobalPos at = net.minecraft.core.GlobalPos.of(level.dimension(), pos);
        var be = level.getBlockEntity(pos);
        if (be instanceof com.mrgregles.bsp_core.vault.CoinVaultBlockEntity vault) {
            vault.recordInLedger();
        } else if (be instanceof com.mrgregles.bsp_core.machine.TotemForgeBlockEntity forge) {
            forge.claimAgain();
        } else if (be instanceof com.mrgregles.bsp_core.compass.CompassTunerBlockEntity tuner) {
            tuner.record();
        } else if (be instanceof com.mrgregles.bsp_core.coin.CoinFactoryBlockEntity f && f.getOwner() != null) {
            FactoryLedger ledger = FactoryLedger.get(level.getServer());
            if (!ledger.all().getOrDefault(f.getOwner(), java.util.Set.of()).contains(at)) {
                ledger.add(f.getOwner(), at);
            }
        } else if (be instanceof com.mrgregles.bsp_core.tracking.RemoteTransmitterBlockEntity t && t.getOwner() != null) {
            TransmitterLedger.get(level.getServer()).add(level, pos, t.getOwner());
        }
    }

    /** Test hook: a first step of {@link #moved} that fails. */
    @Nullable
    public static Runnable failStepForTest;

    /** Runs {@code step}; its error is logged, and the first one is returned. */
    @Nullable
    private static RuntimeException attempt(Runnable step, @Nullable RuntimeException first) {
        try {
            step.run();
            return first;
        } catch (RuntimeException e) {
            com.mrgregles.bsp_core.BSPCore.LOGGER.error("BSP-Core relocation: a ledger or link did not follow the move", e);
            return first == null ? e : first;
        }
    }

    /** Every plasma network walks the runs in {@code box}'s chunks afresh. */
    private static void bumpRuns(ServerLevel level, Box box) {
        for (int cx = box.minChunkX(); cx <= box.maxChunkX(); cx++) {
            for (int cz = box.minChunkZ(); cz <= box.maxChunkZ(); cz++) {
                RunChanges.bump(level, new BlockPos(cx << 4, 0, cz << 4));
            }
        }
    }

    /**
     * An Accelerator link with one end moved and the other left behind: the end left behind is told (its chunk loaded for a moment).
     * Ends that moved together were rewritten in their saved data already.
     */
    private static void farLinks(ServerLevel level, Shift shift) {
        Box to = shift.to();
        for (BlockEntity be : blockEntities(level, to)) {
            BlockPos was = be.getBlockPos().subtract(shift.offset());
            if (!shift.covers(was)) {
                continue;
            }
            GlobalPos oldHere = GlobalPos.of(shift.from().dimension(), was), here = GlobalPos.of(level.dimension(), be.getBlockPos());
            if (be instanceof AcceleratorBlockEntity a) {
                for (GlobalPos core : a.links()) {
                    if (!to.contains(core.dimension(), core.pos()) && load(level, core) instanceof DeceleratorBlockEntity d) {
                        d.retarget(oldHere, here);
                    }
                }
            } else if (be instanceof DeceleratorBlockEntity d) {
                GlobalPos at = d.accelerator();
                if (at != null && !to.contains(at.dimension(), at.pos()) && load(level, at) instanceof AcceleratorBlockEntity a) {
                    a.relink(oldHere, here);
                }
            }
        }
    }

    @Nullable
    private static BlockEntity load(ServerLevel level, GlobalPos at) {
        ServerLevel far = level.getServer().getLevel(at.dimension());
        if (far == null) {
            return null;
        }
        far.getChunk(at.pos()); // loads it if it is not loaded
        return far.getBlockEntity(at.pos());
    }
}
