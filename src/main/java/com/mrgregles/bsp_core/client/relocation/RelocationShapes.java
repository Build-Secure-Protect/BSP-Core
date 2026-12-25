package com.mrgregles.bsp_core.client.relocation;

import com.mrgregles.bsp_core.registry.ModBlocks;
import net.minecraft.world.level.block.Block;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BiConsumer;

/** Which shape draws which Base Teleporter block (RL-13b1; the Relocation Armour RL-13c). */
public final class RelocationShapes {
    private RelocationShapes() {}

    public static Map<Block, BiConsumer<Geo, PartShapes.Joins>> byBlock() {
        Map<Block, BiConsumer<Geo, PartShapes.Joins>> m = new LinkedHashMap<>();
        m.put(ModBlocks.RELOCATION_CORE.get(), PartShapes::core);
        m.put(ModBlocks.RELOCATION_ENERGY_CELL.get(), PartShapes::cell);
        m.put(ModBlocks.RELOCATION_PLASMA_RESERVOIR.get(), PartShapes::reservoir);
        m.put(ModBlocks.RELOCATION_INPUT_PORT.get(), PartShapes::port);
        m.put(ModBlocks.STABILITY_ANCHOR.get(), PartShapes::anchor);
        m.put(ModBlocks.WARP_COIL.get(), PartShapes::coil);
        m.put(ModBlocks.RELOCATION_TRIGGER.get(), PartShapes::trigger);
        m.put(ModBlocks.UPGRADE_BAY.get(), PartShapes::bay);
        m.put(ModBlocks.DISPLAY_PANEL.get(), PartShapes::display);
        m.put(ModBlocks.RELOCATION_CONDUIT.get(), PartShapes::conduit);
        m.put(ModBlocks.RELOCATION_FRAME.get(), PartShapes::frame);
        m.put(ModBlocks.RELOCATION_ARMOUR.get(), PartShapes::armour);
        m.put(ModBlocks.TELEPORT_PYLON.get(), PartShapes::pylon);
        m.put(ModBlocks.LANDING_BEACON.get(), PartShapes::beacon);
        return m;
    }
}
