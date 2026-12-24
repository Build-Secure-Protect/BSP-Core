package com.mrgregles.bsp_core.relocation.compat;

import com.mrgregles.bsp_core.relocation.Box;
import com.mrgregles.bsp_core.relocation.RelocationHandler;
import com.mrgregles.bsp_core.relocation.Shift;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.registries.ForgeRegistries;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static com.mrgregles.bsp_core.relocation.compat.Reflect.call;
import static com.mrgregles.bsp_core.relocation.compat.Reflect.get;

/**
 * Railcraft Reborn in a relocation (RL-5l1), by reflection.
 *
 * <p><b>Charge:</b> each charge network ({@code ChargeNetworkImpl}, one per world and charge type) keeps its nodes by position, and a
 * battery's charge lives only in world data ({@code ChargeSavedData.chargeLevels}, by position), not in the block. Nodes are added by
 * the block's {@code onPlace} and dropped by its {@code onRemove}; a move runs neither, so the moved batteries arrived empty (the
 * network made a fresh node with the initial charge when first asked) and the old nodes stayed. {@link #moved} gives every node
 * standing where blocks went its charge at the new position, then has Railcraft drop the old node and add the new one (through its
 * own queue, run on the network's next tick).
 *
 * <p><b>Refused:</b> signals, signal boxes and switch motors and routers, which pair with each other by position (and token signals
 * with a world-wide ring), until a handler for them exists.
 */
public final class RailcraftHandler implements RelocationHandler {
    private final Object[] charges;
    private final Method network, addNode, removeNode;
    private final Field nodes, savedData, levels;

    public RailcraftHandler() {
        try {
            Class<?> charge = Class.forName("mods.railcraft.api.charge.Charge");
            Class<?> impl = Class.forName("mods.railcraft.charge.ChargeNetworkImpl");
            charges = (Object[]) charge.getMethod("values").invoke(null);
            network = charge.getMethod("network", ServerLevel.class);
            addNode = impl.getMethod("addNode", BlockPos.class, BlockState.class);
            removeNode = impl.getMethod("removeNode", BlockPos.class);
            nodes = Reflect.field(impl, "nodes");
            savedData = Reflect.field(impl, "chargeSavedData");
            levels = Reflect.field(Class.forName("mods.railcraft.charge.ChargeSavedData"), "chargeLevels");
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Railcraft Reborn is not the version BSP-Core's relocation knows (1.1)", e);
        }
    }

    @Override
    public String name() {
        return "Railcraft";
    }

    static boolean paired(BlockState s) {
        ResourceLocation id = ForgeRegistries.BLOCKS.getKey(s.getBlock());
        if (id == null || !id.getNamespace().equals("railcraft")) {
            return false;
        }
        String p = id.getPath();
        return p.contains("signal") || p.equals("switch_track_motor") || p.equals("switch_track_router");
    }

    @Override
    public String refusal(ServerLevel level, Box from, Box to) {
        BlockPos at = com.mrgregles.bsp_core.relocation.RelocationHandlers.find(level, from, RailcraftHandler::paired);
        return at == null ? null
                : "The Railcraft signal block at " + at.toShortString() + " is paired with others by position and is not moved yet.";
    }

    @Override
    @SuppressWarnings("unchecked")
    public void moved(ServerLevel level, Shift shift) {
        for (Object c : charges) {
            Object net = call(network, c, level);
            if (!nodes.getDeclaringClass().isInstance(net)) {
                continue;
            }
            Map<BlockPos, ?> all = (Map<BlockPos, ?>) get(nodes, net);
            Map<BlockPos, Integer> charge = (Map<BlockPos, Integer>) get(levels, get(savedData, net));
            List<BlockPos> covered = new ArrayList<>();
            for (BlockPos p : all.keySet()) {
                if (shift.covers(p)) {
                    covered.add(p);
                }
            }
            for (BlockPos p : covered) {
                BlockPos q = shift.apply(p);
                if (!shift.carries() && all.containsKey(q)) {
                    // RL-A7e: a restore of a move stopped before its handlers ran: the old place's node never left, and the one at the
                    // landing is the landing's fresh one (made as its battery was first asked): it goes, with its charge row
                    charge.remove(p);
                    call(removeNode, net, p);
                    continue;
                }
                Integer stored = charge.remove(p); // RL-A5: the old row goes now, not when the queued removal runs on the network's tick
                call(removeNode, net, p);
                if (stored != null) {
                    charge.put(q, stored);
                }
                call(addNode, net, q, level.getBlockState(q));
            }
        }
    }
}
