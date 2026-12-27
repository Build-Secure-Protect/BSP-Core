package com.mrgregles.bsp_core.gametest;

import com.mrgregles.bsp_core.compat.BspMobileBridge;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * A construct for the GameTests, which run without BSP-Mobile and Valkyrien Skies. The blocks in a box of the test area count as
 * aboard (the box is the shipyard) and are drawn {@code offset} away; everything else is where it is. The two {@code toWorld} calls
 * have the names and signatures of BSP-Mobile's {@code MobilePositions}, and BSP-Core finds them by name just the same.
 */
public final class StandInConstruct implements AutoCloseable {
    private static final List<StandInConstruct> ALL = new CopyOnWriteArrayList<>();

    private final ResourceKey<Level> dimension;
    private final AABB box;
    private volatile BlockPos offset;

    private StandInConstruct(ResourceKey<Level> dimension, AABB box, BlockPos offset) {
        this.dimension = dimension;
        this.box = box;
        this.offset = offset;
    }

    /** Puts the blocks from {@code min} to {@code max} (test positions, both included) aboard a construct {@code offset} away. */
    public static StandInConstruct of(GameTestHelper h, BlockPos min, BlockPos max, BlockPos offset) {
        StandInConstruct c = new StandInConstruct(h.getLevel().dimension(), new AABB(h.absolutePos(min)).minmax(new AABB(h.absolutePos(max))), offset);
        ALL.add(c);
        BspMobileBridge.standIn(BspMobileBridge.find(StandInConstruct.class.getName()));
        return c;
    }

    /** The construct flies to {@code offset} away from its blocks. */
    public void fly(BlockPos offset) {
        this.offset = offset;
    }

    /** Where the block at the test position is drawn. */
    public BlockPos drawn(GameTestHelper h, BlockPos rel) {
        return h.absolutePos(rel).offset(offset);
    }

    @Override
    public void close() {
        ALL.remove(this);
        if (ALL.isEmpty()) {
            BspMobileBridge.standIn(null);
        }
    }

    public static Vec3 toWorld(Level level, Vec3 pos) {
        for (StandInConstruct c : ALL) {
            if (c.dimension.equals(level.dimension()) && c.box.contains(pos)) {
                return pos.add(Vec3.atLowerCornerOf(c.offset));
            }
        }
        return pos;
    }

    public static BlockPos toWorld(Level level, BlockPos pos) {
        Vec3 centre = Vec3.atCenterOf(pos), world = toWorld(level, centre);
        return world == centre ? pos : BlockPos.containing(world);
    }
}
