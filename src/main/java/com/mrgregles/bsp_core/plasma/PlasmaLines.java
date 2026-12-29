package com.mrgregles.bsp_core.plasma;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.network.BSPNetwork;
import com.mrgregles.bsp_core.network.InterfaceViewPacket;
import com.mrgregles.bsp_core.network.InterfaceViewPacket.Entry;
import com.mrgregles.bsp_core.tank.TankPartBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The plasma networks running now, by world, and what the network map shows of them. A line is every network that shares a cable or a
 * machine with another: two totems on one run are two networks and one line.
 */
@Mod.EventBusSubscriber(modid = BSPCore.MODID)
public final class PlasmaLines {
    /** Most networks joined into one map. */
    private static final int MOST = 16;
    private static final Map<ServerLevel, Map<BlockPos, PlasmaNetwork>> LIVE = new HashMap<>();

    private PlasmaLines() {}

    static void put(ServerLevel sl, BlockPos home, PlasmaNetwork network) {
        LIVE.computeIfAbsent(sl, l -> new LinkedHashMap<>()).put(home.immutable(), network);
    }

    static void remove(ServerLevel sl, BlockPos home, PlasmaNetwork network) {
        Map<BlockPos, PlasmaNetwork> here = LIVE.get(sl);
        if (here != null) {
            here.remove(home, network);
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        LIVE.clear();
    }

    /** The networks heard from lately in {@code sl}. */
    private static List<PlasmaNetwork> running(ServerLevel sl) {
        Map<BlockPos, PlasmaNetwork> here = LIVE.get(sl);
        if (here == null) {
            return List.of();
        }
        here.values().removeIf(n -> !n.running(sl.getGameTime()));
        return new ArrayList<>(here.values());
    }

    private static List<PlasmaNetwork> holding(List<PlasmaNetwork> running, Set<BlockPos> spots) {
        return running.stream().filter(n -> spots.stream().anyMatch(n::holds)).toList();
    }

    /** {@code start} and every network that shares a cable or a machine with one already in. */
    private static List<PlasmaNetwork> line(List<PlasmaNetwork> running, List<PlasmaNetwork> start) {
        List<PlasmaNetwork> in = new ArrayList<>(start), left = new ArrayList<>(running);
        left.removeAll(in);
        for (int i = 0; i < in.size() && in.size() < MOST; i++) {
            PlasmaNetwork n = in.get(i);
            for (var it = left.iterator(); it.hasNext() && in.size() < MOST; ) {
                PlasmaNetwork o = it.next();
                if (n.touches(o)) {
                    in.add(o);
                    it.remove();
                }
            }
        }
        return in;
    }

    // ------------------------------------------------------------------ what a click means

    /**
     * The spots of a network the block at {@code clicked} stands for: itself, the base under a projector, the extractors under a totem or
     * battery, the ports of a tank, the injectors on a machine.
     */
    private static Set<BlockPos> spots(ServerLevel sl, BlockPos clicked, List<PlasmaNetwork> running) {
        Set<BlockPos> out = new LinkedHashSet<>();
        out.add(clicked);
        if (!holding(running, out).isEmpty()) {
            return out;
        }
        if (sl.getBlockEntity(clicked) instanceof TankPartBlockEntity part && part.masterEntity() != null) {
            out.addAll(part.masterEntity().ports().keySet());
            return out;
        }
        if (sl.getBlockEntity(clicked) instanceof com.mrgregles.bsp_core.projector.TotemProjectorBlockEntity) {
            out.add(clicked.below());
            return out;
        }
        for (int dir = -1; dir <= 1; dir += 2) { // the stack of extractors the block is part of, or stands on
            for (BlockPos p = clicked.above(dir); sl.isLoaded(p) && sl.getBlockState(p).getBlock() instanceof PlasmaExtractorBlock; p = p.above(dir)) {
                if (dir < 0 || sl.getBlockState(clicked).getBlock() instanceof PlasmaExtractorBlock) {
                    out.add(p);
                } else {
                    break;
                }
            }
        }
        for (PlasmaNetwork n : running) {
            for (BlockPos r : n.receivers()) {
                if (r.distManhattan(clicked) <= 13 && sl.isLoaded(r) && sl.getBlockEntity(r) instanceof PlasmaInjectorBlockEntity injector && serves(sl, injector, clicked)) {
                    out.add(r);
                }
            }
        }
        return out;
    }

    /** Whether {@code injector} drives the machine the block at {@code clicked} is part of. */
    private static boolean serves(ServerLevel sl, PlasmaInjectorBlockEntity injector, BlockPos clicked) {
        BlockPos t = injector.target();
        if (t.equals(clicked)) {
            return true;
        }
        for (int cx = (t.getX() - 6) >> 4; cx <= (t.getX() + 6) >> 4; cx++) {
            for (int cz = (t.getZ() - 6) >> 4; cz <= (t.getZ() + 6) >> 4; cz++) {
                LevelChunk chunk = sl.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) {
                    continue;
                }
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    if (be.getBlockPos().distManhattan(t) > 12) {
                        continue;
                    }
                    if (be instanceof com.mrgregles.bsp_core.machine.MachineBlockEntity m && m.boostedAt(t) && (m.getBlockPos().equals(clicked) || m.boostedAt(clicked))) {
                        return true;
                    }
                    if (be instanceof com.mrgregles.bsp_core.coin.CoinFactoryBlockEntity slice && slice.hasCell(injector)
                            && (slice.getBlockPos().equals(clicked) || slice.parts().stream().anyMatch(p -> p.pos().equals(clicked)))) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ the map

    public enum Found { SHOWN, NONE, NOT_YOURS }

    /** The Plasma Network Scanner on the block at {@code clicked}: sends the map of its line, if there is one and the player may use it. */
    public static Found scan(ServerPlayer player, BlockPos clicked, boolean open) {
        ServerLevel sl = player.serverLevel();
        InterfaceViewPacket[] view = new InterfaceViewPacket[1];
        Found found = scan(sl, player, clicked, open, view);
        if (found == Found.SHOWN) {
            BSPNetwork.sendTo(player, view[0]);
        } else if (!open) { // the open map has nothing left to show: an empty one closes it
            BSPNetwork.sendTo(player, new InterfaceViewPacket(clicked, false, true, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, List.of()));
        }
        return found;
    }

    /** As {@link #scan(ServerPlayer, BlockPos, boolean)}, with the map put in {@code view} and nothing sent. */
    public static Found scan(ServerLevel sl, net.minecraft.world.entity.player.Player player, BlockPos clicked, boolean open, InterfaceViewPacket[] view) {
        List<PlasmaNetwork> running = running(sl), line = line(running, holding(running, spots(sl, clicked, running)));
        if (line.isEmpty()) {
            return Found.NONE;
        }
        List<PlasmaNetwork> mine = line.stream().filter(n -> n.mayUse(player)).toList();
        // a network nobody owns (an interface with no extractor) is open to all, but is no way in to one that somebody does own
        if (mine.isEmpty() || (mine.stream().allMatch(n -> n.access().users.isEmpty()) && mine.size() < line.size())) {
            return Found.NOT_YOURS;
        }
        view[0] = build(sl, mine, clicked.immutable(), open, true);
        return Found.SHOWN;
    }

    /** An interface's own screen: its network, and the others on the line that the player may use. */
    public static InterfaceViewPacket at(ServerLevel sl, ServerPlayer player, PlasmaNetwork own, BlockPos pos, boolean open) {
        List<PlasmaNetwork> line = new ArrayList<>(line(running(sl), List.of(own)));
        line.removeIf(n -> n != own && !n.mayUse(player));
        return build(sl, line, pos, open, false);
    }

    /** The map of {@code line}, figures added up. */
    static InterfaceViewPacket build(ServerLevel sl, List<PlasmaNetwork> line, BlockPos pos, boolean open, boolean scan) {
        Map<BlockPos, Entry> blocks = new LinkedHashMap<>();
        int supply = 0, cloak = 0, sources = 0, members = 0, max = 0;
        for (PlasmaNetwork n : line) {
            supply += n.pushed();
            cloak += n.cloak();
            sources += n.sources();
            if (members == 0 && n.holds(pos) && n.interfaces() > 0) {
                members = n.interfaces();
                max = PlasmaNetwork.maxBlocks();
            }
            for (Entry e : n.entries(sl)) {
                blocks.merge(e.pos(), e, (a, b) -> new Entry(a.pos(), a.kind(), a.flow() + b.flow(), a.spare() + b.spare(), 0, Math.max(a.need(), b.need()), a.off() && b.off(), a.full() || b.full()));
            }
        }
        // what each machine lacks once every network has fed it, and so what is lacking behind each cable
        int needed = 0, shortBy = 0, stored = 0, arrived = 0;
        for (Entry e : List.copyOf(blocks.values())) {
            if (e.kind() != InterfaceViewPacket.RECEIVER) {
                continue;
            }
            arrived += e.flow();
            if (e.need() < 0) {
                stored += e.flow();
                continue;
            }
            int missing = Math.max(0, e.need() - e.flow());
            needed += e.need();
            shortBy += missing;
            blocks.put(e.pos(), new Entry(e.pos(), e.kind(), e.flow(), missing > 0 ? 0 : e.spare(), missing, e.need(), e.off(), false));
        }
        // what a network has over is to spare only when its own machines lack nothing; else a full or too long run keeps it from them
        int spare = 0, blocked = 0;
        for (PlasmaNetwork n : line) {
            int lack = 0;
            for (BlockPos r : n.receivers()) {
                Entry e = blocks.get(r);
                lack += e == null ? 0 : e.missing();
            }
            int held = Math.min(n.unused(), lack);
            blocked += held;
            spare += n.unused() - held;
        }
        int lost = Math.max(0, supply - arrived - spare - blocked); // to the repeaters, and to whole figures
        Map<BlockPos, Set<BlockPos>> behind = new HashMap<>();
        for (PlasmaNetwork n : line) {
            n.runs().forEach((receiver, path) -> {
                Entry r = blocks.get(receiver);
                if (r != null && r.missing() > 0) {
                    for (BlockPos c : path) {
                        behind.computeIfAbsent(c, k -> new HashSet<>()).add(receiver);
                    }
                }
            });
        }
        behind.forEach((c, receivers) -> {
            Entry e = blocks.get(c);
            if (e != null && e.kind() != InterfaceViewPacket.RECEIVER) {
                int missing = receivers.stream().mapToInt(r -> blocks.get(r).missing()).sum();
                blocks.put(c, new Entry(c, e.kind(), e.flow(), e.spare(), missing, e.need(), e.off(), e.full()));
            }
        });
        return new InterfaceViewPacket(pos, open, scan, supply, cloak, sources, needed, spare, blocked, lost, shortBy, stored, members, max, new ArrayList<>(blocks.values()));
    }
}
