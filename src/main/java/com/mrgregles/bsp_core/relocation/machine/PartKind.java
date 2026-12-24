package com.mrgregles.bsp_core.relocation.machine;

import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;

/**
 * The parts of a Base Teleporter (RL-6) and how each joins its core (Q37): energy cells, plasma reservoirs, stability anchors and
 * upgrade bays join when they touch the core, a conduit line that reaches it, or a joined part of their own kind (so they bank up);
 * warp coils and triggers must touch the core; display panels touch the core or a joined panel; conduits carry the link; frames join
 * nothing.
 */
public enum PartKind {
    CORE, CELL, RESERVOIR, ANCHOR, BAY, COIL, TRIGGER, DISPLAY, CONDUIT, FRAME;

    /** Joins through a conduit line or a joined neighbour of its own kind. */
    public boolean banks() {
        return this == CELL || this == RESERVOIR || this == ANCHOR || this == BAY;
    }

    /** Joins only by touching the core. */
    public boolean touchesCore() {
        return this == COIL || this == TRIGGER;
    }

    @Nullable
    public static PartKind of(BlockState state) {
        if (state.getBlock() instanceof RelocationCoreBlock) {
            return CORE;
        }
        return state.getBlock() instanceof RelocationPartBlock p ? p.kind() : null;
    }
}
