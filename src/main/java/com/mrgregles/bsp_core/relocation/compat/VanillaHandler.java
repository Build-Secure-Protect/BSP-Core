package com.mrgregles.bsp_core.relocation.compat;

import com.mrgregles.bsp_core.relocation.PositionRewrite;
import com.mrgregles.bsp_core.relocation.RelocationHandler;
import com.mrgregles.bsp_core.relocation.Shift;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Set;

/**
 * Minecraft's own block entities in a move (Completion Plan RL-A3, gaps G3 and G5): every position they keep inside the box follows
 * the move (a beehive's flower and its bees' flowers, a sculk catalyst's cursors, lodestone compasses in a chest). In any other mod's
 * block entity only the items it holds are rewritten (RL-A4): what else its data keeps is its own handler's to judge.
 */
public final class VanillaHandler implements RelocationHandler {
    @Override
    public String name() {
        return "Minecraft";
    }

    @Override
    public void rewrite(ServerLevel level, BlockState state, CompoundTag tag, Shift shift) {
        if (tag.getString("id").startsWith("minecraft:") || tag.getString("id").startsWith("powah:")) { // RL-A5: Powah's rods keep their orb as OrbPos
            PositionRewrite.all(tag, shift, Set.of("x", "y", "z", "id"));
        } else {
            PositionRewrite.items(tag, shift); // the items in another mod's container: lodestone compasses, Link Cards, binders
        }
    }
}
