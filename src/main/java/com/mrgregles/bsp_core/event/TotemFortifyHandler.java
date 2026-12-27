package com.mrgregles.bsp_core.event;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.totem.TotemAuras;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** The Fortify aura: blocks near a fortified totem are slower to mine and resist explosions. */
@Mod.EventBusSubscriber(modid = BSPCore.MODID)
public final class TotemFortifyHandler {
    private TotemFortifyHandler() {}

    @SubscribeEvent
    public static void onBreakSpeed(PlayerEvent.BreakSpeed event) {
        Player player = event.getEntity();
        if (!(player.level() instanceof ServerLevel level) || event.getPosition().isEmpty()) {
            return;
        }
        double speed = TotemAuras.breakSpeedMultiplier(level, event.getPosition().get(), player.getUUID(), player);
        if (speed != 1.0) {
            event.setNewSpeed((float) (event.getNewSpeed() * speed));
        }
    }

    @SubscribeEvent
    public static void onExplosion(ExplosionEvent.Detonate event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        // Explosions are resisted no matter who set them off, the totem's owner included. Only a raider under Siege gets theirs past
        // Fortify, on totems that are not their own, as with mining (BSP-Weapons request WP-R9).
        Player besieger = event.getExplosion().getIndirectSourceEntity() instanceof Player p && com.mrgregles.bsp_core.totem.Siege.active(p) ? p : null;
        var cubes = TotemAuras.fortifyCubes(level, besieger == null ? null : besieger.getUUID());
        if (cubes.isEmpty()) {
            return;
        }
        event.getAffectedBlocks().removeIf(pos -> {
            int lvl = TotemAuras.fortifyLevelAt(level, pos, cubes);
            return lvl > 0 && level.random.nextDouble() < TotemAuras.explosionProtection(lvl);
        });
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        TotemAuras.clear();
    }
}
