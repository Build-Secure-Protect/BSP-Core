package com.mrgregles.bsp_core.material;

import com.mrgregles.bsp_core.BSPConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Block of Magnatite: a storage block that works like a weak magnet. Every {@link #PULL_TICKS} ticks it nudges
 * dropped items within {@code storage_blocks.magnatitePullRange} blocks (5 by default) towards its centre.
 *
 * <p>It runs on scheduled block ticks, not a block entity: the tick is saved with the chunk and comes back
 * after a reload, and a wall of these blocks stores nothing extra. A block written without {@link #onPlace}
 * (some world-editing tools) has no tick yet; its first random tick arms one. Items still collide with blocks
 * as usual, so the pull never carries an item through a wall. Items whose persistent data has
 * {@code PreventRemoteMovement} (the flag other mods set to keep magnets off their items) are left alone.
 * Dropped Shatter Totems are not item entities, so the pull never touches them.
 */
public class MagnatiteBlock extends Block {
    /** How often the block pulls, in ticks. */
    public static final int PULL_TICKS = 4;
    /** Speed added towards the block on each pull, in blocks per tick; ground friction keeps it slow (about half a block a second). */
    public static final double PULL_SPEED = 0.04;
    /** The fastest an item is pulled towards a block, so a wall of these blocks pulls no harder than one. */
    public static final double MAX_PULL_SPEED = 0.15;
    /** Items this close to the block's centre are left where they are. */
    private static final double REST_DISTANCE = 1.2;

    public MagnatiteBlock(Properties properties) {
        super(properties);
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moving) {
        super.onPlace(state, level, pos, old, moving);
        if (!level.isClientSide && !old.is(this)) {
            level.scheduleTick(pos, this, PULL_TICKS);
        }
    }

    @Override
    public boolean isRandomlyTicking(BlockState state) {
        return true;
    }

    /** Arms the pull for a block that has no scheduled tick, such as one pasted in by a world editor. */
    @Override
    public void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!level.getBlockTicks().hasScheduledTick(pos, this)) {
            level.scheduleTick(pos, this, PULL_TICKS);
        }
    }

    @Override
    public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        pull(level, pos);
        level.scheduleTick(pos, this, PULL_TICKS);
    }

    /** Nudges every dropped item in range towards the block. Returns how many items were pulled. */
    public static int pull(ServerLevel level, BlockPos pos) {
        int range = BSPConfig.MAGNATITE_BLOCK_PULL_RANGE.get();
        if (range <= 0) {
            return 0;
        }
        Vec3 centre = Vec3.atCenterOf(pos);
        double max = range + 0.5;
        int pulled = 0;
        for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(range), ItemEntity::isAlive)) {
            if (item.getPersistentData().getBoolean("PreventRemoteMovement")) {
                continue;
            }
            Vec3 to = centre.subtract(item.position());
            double distance = to.length();
            if (distance > max || distance < REST_DISTANCE) {
                continue;
            }
            Vec3 dir = to.scale(1 / distance);
            double along = item.getDeltaMovement().dot(dir);
            double add = Math.min(PULL_SPEED, MAX_PULL_SPEED - along);
            if (add <= 0) {
                continue;
            }
            item.setDeltaMovement(item.getDeltaMovement().add(dir.scale(add)));
            item.hasImpulse = true;
            pulled++;
        }
        return pulled;
    }
}
