package com.mrgregles.bsp_core.client;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;

/**
 * The game sorts a block entity into one of two lists when it builds the chunk section the block is in: drawn while that section is
 * in sight, or (when its renderer's {@code shouldRenderOffScreen} says so) drawn whenever its render box is in front of the camera,
 * even behind blocks. A renderer whose answer changes (a projector's aura coming on, an admin taking up the Anti Totem block, a tank
 * forming or changing size) asks for the section to be built again here, or it stays in the old list until something else rebuilds
 * it. A section that is out of sight is rebuilt only once it comes into sight.
 */
public final class RenderLists {
    private RenderLists() {}

    public static void recheck(BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        // with no world (on the way out to the title screen) the renderer has no sections to mark
        if (mc.level != null && mc.levelRenderer != null) {
            mc.levelRenderer.setSectionDirty(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getY()), SectionPos.blockToSectionCoord(pos.getZ()));
        }
    }
}
