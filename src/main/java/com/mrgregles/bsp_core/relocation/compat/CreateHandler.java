package com.mrgregles.bsp_core.relocation.compat;

import com.mrgregles.bsp_core.relocation.Box;
import com.mrgregles.bsp_core.relocation.Edges;
import com.mrgregles.bsp_core.relocation.RelocationHandler;
import com.mrgregles.bsp_core.relocation.RelocationHandlers;
import com.mrgregles.bsp_core.relocation.Shift;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Set;

/**
 * Create and its add-ons in a relocation (RL-5b). Nothing of Create is loaded: block ids, tag keys and one class by name.
 *
 * <p><b>Rewritten</b> in the saved data of Create's block entities (and Create Connected's, Create Crafts &amp; Additions', Create Big
 * Cannons', Slice and Dice's), when they point inside the box: {@code Controller} (fluid tanks, item vaults, belts, vessels and silos:
 * only the controller reads its contents, and only while the controller position is its own), {@code LastKnownPos} (a tank or vault
 * that finds itself elsewhere takes its multiblock apart), {@code Source} (where a kinetic block's rotation comes from: a stale one
 * stops it). All are written by {@code NbtUtils.writeBlockPos}. A powered shaft's {@code EnginePos} is counted from the shaft and stays.
 *
 * <p><b>Refused:</b> train and logistics blocks, whose data is a graph of the whole world (track, stations, signals, observers,
 * controls, stock links and tickers, requesters, factory gauges, frogports) and every Steam 'n' Rails block; and any Create
 * contraption (a bearing's sails, a piston's or a gantry's load, a cart, a train) touching the box, which is an entity tied to its
 * anchor by position: it must be stopped first. Also (RL-A9j, review A4.4) whatever the edge would cut: a kinetic block turned from
 * across the edge, a tank, vault or belt with blocks on both sides, a steam engine's shaft without its engine, a chain conveyor whose
 * chain reaches out.
 */
public final class CreateHandler implements RelocationHandler {
    private static final Set<String> NAMESPACES = Set.of("create", "create_connected", "createaddition", "createbigcannons", "sliceanddice");
    private static final String[] KEYS = {"Controller", "LastKnownPos", "Source"};
    private static final Set<String> REFUSED = Set.of("track", "fake_track", "track_station", "track_signal", "track_observer", "controls",
            "stock_link", "stock_ticker", "redstone_requester", "factory_gauge", "package_frogport");

    private final Set<Block> refused;
    @Nullable
    private final Class<?> contraption;
    // RL-A9j
    private final Class<?> kinetic, multi, belt, chain, poweredShaft;
    private final java.lang.reflect.Method multiController, beltController;
    private final java.lang.reflect.Field source, connections, engine;

    public CreateHandler() {
        java.util.HashSet<Block> blocks = new java.util.HashSet<>();
        for (String id : REFUSED) {
            Block b = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("create", id));
            if (b != null && !ForgeRegistries.BLOCKS.getKey(b).getPath().equals("air")) {
                blocks.add(b);
            }
        }
        for (var e : ForgeRegistries.BLOCKS.getEntries()) {
            if (e.getKey().location().getNamespace().equals("railways")) {
                blocks.add(e.getValue());
            }
        }
        refused = Set.copyOf(blocks);
        Class<?> c;
        try {
            c = Class.forName("com.simibubi.create.content.contraptions.AbstractContraptionEntity");
        } catch (ClassNotFoundException e) {
            c = null;
        }
        contraption = c;
        try {
            kinetic = Class.forName("com.simibubi.create.content.kinetics.base.KineticBlockEntity");
            source = kinetic.getField("source");
            multi = Class.forName("com.simibubi.create.foundation.blockEntity.IMultiBlockEntityContainer");
            multiController = multi.getMethod("getController");
            belt = Class.forName("com.simibubi.create.content.kinetics.belt.BeltBlockEntity");
            beltController = belt.getMethod("getController");
            chain = Class.forName("com.simibubi.create.content.kinetics.chainConveyor.ChainConveyorBlockEntity");
            connections = chain.getField("connections");
            poweredShaft = Class.forName("com.simibubi.create.content.kinetics.steamEngine.PoweredShaftBlockEntity");
            engine = poweredShaft.getField("enginePos");
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Create is not the version BSP-Core's relocation knows (6.0)", e);
        }
    }

    /** The place that {@code be} belongs to: a tank's, vault's or belt's controller; null for another block entity or none set. */
    @Nullable
    private BlockPos controller(@Nullable BlockEntity be) {
        return multi.isInstance(be) ? (BlockPos) Reflect.call(multiController, be) : belt.isInstance(be) ? (BlockPos) Reflect.call(beltController, be) : null;
    }

    /** RL-A9j: what of Create the edge would cut, in words, or null. */
    @Nullable
    private String cut(ServerLevel level, Box from) {
        for (BlockEntity be : Edges.going(level, from, BlockEntity.class)) {
            BlockPos at = be.getBlockPos(), whole = controller(be);
            boolean turns = kinetic.isInstance(be);
            if (whole == null && !turns) {
                continue;
            }
            String name = be.getBlockState().getBlock().getName().getString();
            if (whole != null && !RelocationHandlers.goes(from, whole)) {
                return Edges.cut(name, at);
            }
            if (turns && Reflect.get(source, be) instanceof BlockPos s && !RelocationHandlers.goes(from, s)) {
                return Edges.cut("line of turning blocks (" + name + ")", at);
            }
            if (chain.isInstance(be)) {
                for (Object to : (java.util.Collection<?>) Reflect.get(connections, be)) {
                    if (!RelocationHandlers.goes(from, at.offset((BlockPos) to))) {
                        return Edges.cut("chain of the " + name, at);
                    }
                }
            }
            if (poweredShaft.isInstance(be) && Reflect.get(engine, be) instanceof BlockPos e && !RelocationHandlers.goes(from, at.offset(e))) {
                return Edges.cut("steam engine's shaft", at);
            }
            for (BlockPos p : Edges.staying(from, at, true)) {
                BlockEntity other = Edges.at(level, p);
                if (other == null) {
                    continue;
                }
                if (whole != null && whole.equals(controller(other))) {
                    return Edges.cut(name, at);
                }
                if (turns && kinetic.isInstance(other) && at.equals(Reflect.get(source, other))) {
                    return Edges.cut("line of turning blocks (" + name + ")", at);
                }
            }
        }
        return null;
    }

    @Override
    public String name() {
        return "Create";
    }

    @Nullable
    @Override
    public String refusal(ServerLevel level, Box from, Box to) {
        BlockPos at = com.mrgregles.bsp_core.relocation.RelocationHandlers.find(level, from, s -> refused.contains(s.getBlock()));
        if (at != null) {
            return "The " + level.getBlockState(at).getBlock().getName().getString() + " at " + at.toShortString()
                    + " belongs to Create's trains or logistics, which span the world, and is never moved.";
        }
        if (contraption != null) {
            for (Box b : new Box[] {from, to}) {
                List<Entity> moving = level.getEntitiesOfClass(Entity.class, b.aabb().inflate(1), contraption::isInstance);
                if (!moving.isEmpty()) {
                    return "A Create contraption (" + moving.get(0).getName().getString() + ") is at " + moving.get(0).blockPosition().toShortString()
                            + ": stop it (disassemble it) before the move.";
                }
            }
        }
        return cut(level, from);
    }

    @Override
    public void rewrite(ServerLevel level, BlockState state, CompoundTag tag, Shift shift) {
        String id = tag.getString("id");
        int colon = id.indexOf(':');
        if (colon < 0 || !NAMESPACES.contains(id.substring(0, colon))) {
            return;
        }
        for (String key : KEYS) {
            shift.xyzPos(tag, key);
        }
        if (tag.contains("Network", net.minecraft.nbt.Tag.TAG_COMPOUND)) {
            shift.longPos(tag.getCompound("Network"), "Id"); // RL-A5: a kinetic network's id is its source's packed position
        }
    }
}
