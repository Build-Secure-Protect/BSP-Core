package com.mrgregles.bsp_core.relocation.compat;

import com.mrgregles.bsp_core.api.event.RelocationEvent;
import com.mrgregles.bsp_core.relocation.Box;
import com.mrgregles.bsp_core.relocation.RelocationHandler;
import com.mrgregles.bsp_core.relocation.Shift;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The BSP sister mods (and any other mod) in a relocation (RL-5i, owner's Q78: they move their own data from an api event). Posts
 * {@link RelocationEvent.Check} before a move (a listener may refuse it) and {@link RelocationEvent.Moved} once the blocks stand at
 * their new place. Refuses blocks of the sister mods until each says it handles them ({@code BspRelocation.handlesBlocksOf}): until
 * then their data kept by position (BSP-Teleport's portal and shop rows, BSP-InventorySync's graves...) would be left behind.
 */
public final class SisterModsHandler implements RelocationHandler {
    /** The BSP sister mods' namespaces: their blocks are refused until the mod handles them. */
    public static final Set<String> SISTERS = Set.of("bsp_teleport", "bsp_region_guard", "bsp_server_utilities", "bsp_inventorysync", "bsp_mod_fixes");
    private static final Set<String> HANDLED = ConcurrentHashMap.newKeySet();

    /** A mod's blocks may move: it moves its own data ({@code BspRelocation.handlesBlocksOf}). */
    public static void handles(String namespace) {
        HANDLED.add(namespace);
    }

    /** For tests: the mod no longer handles its blocks. */
    public static void stopsHandlingForTest(String namespace) {
        HANDLED.remove(namespace);
    }

    /** Whether a block of this id is refused: a sister mod's that does not handle its blocks. */
    public static boolean refused(@Nullable ResourceLocation id) {
        return id != null && SISTERS.contains(id.getNamespace()) && !HANDLED.contains(id.getNamespace());
    }

    @Override
    public String name() {
        return "BSP sister mods";
    }

    private static boolean refused(Block b) {
        return refused(ForgeRegistries.BLOCKS.getKey(b));
    }

    @Nullable
    @Override
    public String refusal(ServerLevel level, Box from, Box to) {
        BlockPos at = com.mrgregles.bsp_core.relocation.RelocationHandlers.find(level, from, s -> refused(s.getBlock()));
        if (at != null) {
            return "The " + level.getBlockState(at).getBlock().getName().getString() + " at " + at.toShortString() + " belongs to "
                    + ForgeRegistries.BLOCKS.getKey(level.getBlockState(at).getBlock()).getNamespace() + ", which does not move its blocks yet.";
        }
        RelocationEvent.Check check = new RelocationEvent.Check(level.getServer(), from.dimension(), from.min(), from.max(),
                to.min().subtract(from.min()));
        check.landingIn(to.dimension());
        check.shaped(p -> com.mrgregles.bsp_core.relocation.RelocationHandlers.goes(from, BlockPos.of(p)));
        MinecraftForge.EVENT_BUS.post(check);
        return check.getRefusal();
    }

    @Override
    public void moved(ServerLevel level, Shift shift) {
        Box b = shift.from();
        java.util.function.LongPredicate went = shift.moved() == null ? p -> true : shift.moved();
        MinecraftForge.EVENT_BUS.post(new RelocationEvent.Moved(level.getServer(), b.dimension(), b.min(), b.max(), shift.offset(), went,
                shift.restore(), shift.carries()).landingIn(shift.toDimension()));
    }
}
