package com.mrgregles.bsp_core.client;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.network.RelocationShimmerPacket;
import com.mrgregles.bsp_core.relocation.region.Region;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * The countdown's motes (RL-12, round 2 pick: Rising Motes): violet motes rise off the blocks of a charging region, more and faster
 * as the charge builds, gathering into a haze in the last seconds. Started and stopped by {@link RelocationShimmerPacket}.
 */
@Mod.EventBusSubscriber(modid = BSPCore.MODID, value = Dist.CLIENT)
public final class RelocationShimmer {
    private record Active(String world, BlockPos core, Direction facing, Region region, long end, int total) {}

    private static final List<Active> ACTIVE = new ArrayList<>();
    private static final DustParticleOptions HAZE = new DustParticleOptions(new Vector3f(0.71f, 0.55f, 1f), 2.2f);
    private static final RandomSource RANDOM = RandomSource.create();

    private RelocationShimmer() {}

    public static void receive(RelocationShimmerPacket m) {
        ACTIVE.removeIf(a -> a.world.equals(m.world()) && a.core.equals(m.core()));
        if (m.on()) {
            Direction f = Direction.byName(m.facing());
            ACTIVE.add(new Active(m.world(), m.core(), f == null ? Direction.NORTH : f, Region.load(m.region()), m.end(), Math.max(1, m.total())));
        }
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent e) {
        var mc = Minecraft.getInstance();
        if (e.phase != TickEvent.Phase.END || mc.level == null || mc.isPaused() || ACTIVE.isEmpty()) {
            return;
        }
        long now = mc.level.getGameTime();
        ACTIVE.removeIf(a -> now > a.end + 40);
        String world = mc.level.dimension().location().toString();
        for (Active a : ACTIVE) {
            if (!a.world.equals(world) || mc.player == null || mc.player.blockPosition().distSqr(a.core) > 160 * 160) {
                continue;
            }
            double p = Math.max(0, Math.min(1, 1 - (a.end - now) / (double) a.total));
            int motes = 1 + (int) (40 * p * p);
            Region r = a.region;
            for (int n = 0; n < motes; n++) {
                int i = RANDOM.nextInt(r.nx()), k = RANDOM.nextInt(r.nz());
                int[] run = r.run(i, k);
                if (run == null) {
                    continue;
                }
                BlockPos at = r.world(a.core, a.facing, i, run[0] + RANDOM.nextInt(run[1] - run[0] + 1), k);
                double x = at.getX() + RANDOM.nextDouble(), y = at.getY() + RANDOM.nextDouble(), z = at.getZ() + RANDOM.nextDouble();
                mc.level.addParticle(ParticleTypes.REVERSE_PORTAL, x, y, z, 0, 0.04 + 0.12 * p, 0);
                if (p > .75 && RANDOM.nextInt(3) == 0) {
                    mc.level.addParticle(HAZE, x, y, z, 0, 0.02, 0);
                }
            }
        }
    }
}
