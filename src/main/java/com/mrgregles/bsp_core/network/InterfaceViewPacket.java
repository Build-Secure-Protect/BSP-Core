package com.mrgregles.bsp_core.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Server to client: the plasma line the block at {@code pos} is on, for the network map: every block with its kind, the mB/t passing it
 * and how much of that is to spare or missing. All networks on the line are added up.
 *
 * @param open    opens the map; false only refreshes one that is open
 * @param scan    asked for with the Plasma Network Scanner, not at an interface
 * @param supply  mB/t the line's sources push
 * @param cloak   mB/t the totems' Cloaking took before that
 * @param sources how many extractors, tank ports and such feed it
 * @param needed  mB/t its machines use while they run
 * @param spare   mB/t of the supply nothing on the line needs
 * @param blocked mB/t of the supply that can't get to the machines that are short: a cable, face or valve is full, or they are out of reach
 * @param lost    mB/t lost on the way, to repeaters and to whole figures
 * @param shortBy mB/t its machines miss
 * @param stored  mB/t going into tanks and other stores
 * @param members interfaces in the group at {@code pos}, or 0; {@code max} is the most allowed
 */
public record InterfaceViewPacket(BlockPos pos, boolean open, boolean scan, int supply, int cloak, int sources, int needed, int spare, int blocked, int lost, int shortBy, int stored,
                                  int members, int max, List<Entry> blocks) {
    public static final int INTERFACE = 0, REFUSED = 1, EXTRACTOR = 2, CABLE = 3, REPEATER = 4, RECEIVER = 5, VALVE = 6;
    public static final int MAX_BLOCKS = 2048;

    /**
     * One block: where, what, and the flow through it in mB/t (what a source pushes, what a cable carries, what a receiver takes).
     * {@code spare} is the part of a cable's flow nothing behind it takes, or what a receiver could have on top; {@code missing} is what
     * the machines behind a cable, or the machine itself, still lack. {@code need} is what a machine uses, -1 for one that fills a tank.
     * {@code off}: a valve that is shut, a receiver out of the cable's reach, a cable or repeater where a network too big to follow is cut.
     * {@code full}: it carries all it can, so no more gets to the machines behind it.
     */
    public record Entry(BlockPos pos, int kind, int flow, int spare, int missing, int need, boolean off, boolean full) {
    }

    public static void encode(InterfaceViewPacket msg, FriendlyByteBuf buf) {
        buf.writeBlockPos(msg.pos);
        buf.writeBoolean(msg.open);
        buf.writeBoolean(msg.scan);
        for (int v : new int[]{msg.supply, msg.cloak, msg.sources, msg.needed, msg.spare, msg.blocked, msg.lost, msg.shortBy, msg.stored, msg.members, msg.max}) {
            buf.writeVarInt(v);
        }
        int n = Math.min(msg.blocks.size(), MAX_BLOCKS);
        buf.writeVarInt(n);
        for (Entry e : msg.blocks.subList(0, n)) {
            buf.writeBlockPos(e.pos);
            buf.writeByte(e.kind);
            buf.writeVarInt(e.flow);
            buf.writeVarInt(e.spare);
            buf.writeVarInt(e.missing);
            buf.writeVarInt(e.need + 1);
            buf.writeBoolean(e.off);
            buf.writeBoolean(e.full);
        }
    }

    public static InterfaceViewPacket decode(FriendlyByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        boolean open = buf.readBoolean(), scan = buf.readBoolean();
        int[] v = new int[11];
        for (int i = 0; i < v.length; i++) {
            v[i] = buf.readVarInt();
        }
        int n = Math.min(buf.readVarInt(), MAX_BLOCKS);
        List<Entry> blocks = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            blocks.add(new Entry(buf.readBlockPos(), buf.readByte(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt() - 1, buf.readBoolean(), buf.readBoolean()));
        }
        return new InterfaceViewPacket(pos, open, scan, v[0], v[1], v[2], v[3], v[4], v[5], v[6], v[7], v[8], v[9], v[10], blocks);
    }

    public static void handle(InterfaceViewPacket msg, Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.mrgregles.bsp_core.client.InterfaceScreen.receive(msg));
        ctx.get().setPacketHandled(true);
    }
}
