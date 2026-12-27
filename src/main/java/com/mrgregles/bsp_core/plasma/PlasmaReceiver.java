package com.mrgregles.bsp_core.plasma;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;

/** A block at the end of a cable run that a Plasma Interface feeds: a Projector or a Battery Charger. */
public interface PlasmaReceiver {
    /** mB this block would like this second, before pressure loss. */
    int wanted();

    /** Room for plasma that is all a Mob Chamber power's ({@link MobPlasma}): the same as {@link #wanted()} unless the receiver keeps it apart. */
    default int wantedMob() {
        return wanted();
    }

    /**
     * Whether the figure this block is told is the pressure it stands under (its even share of the supply) and not what is sent for it:
     * a projector works by pressure, however little its full base takes, and what it leaves goes to the others all the same.
     */
    default boolean readsPressure() {
        return false;
    }

    /** Whether this block only stores plasma (a tank, a Rift Chest): it gets what the machines on the run leave. */
    default boolean storesPlasma() {
        return false;
    }

    /** Whether a share under 1 mB/t is of use, so many mB a second into a store. Not to a block that works by the whole mB/t it is sent. */
    default boolean takesTrickle() {
        return true;
    }

    /** mB/t this block uses while it runs, for the network map; -1 when it only fills a tank of its own, so that it is never "short". */
    default int steadyNeed() {
        return -1;
    }

    /** Whether plasma may enter from a cable or interface that reaches this block by moving in direction {@code d}. */
    default boolean accepts(BlockPos from, BlockState state, net.minecraft.core.Direction d) {
        return true;
    }

    /**
     * Called once a second by the interface group at {@code master}. {@code pressurePerTick} is the pressure on the run after repeaters
     * (the extractors' share, whether or not this block had room for it); {@code movedMB} is what actually went into the tank this second.
     * {@code anchor} is the totem whose Anchor levels travel with the plasma, in whatever world it stands (a link may bring it from another),
     * with who owned it and could edit it when the plasma left it.
     */
    void feed(BlockPos master, int[] offeredByOrdinal, int repeaters, int pressurePerTick, int movedMB, PlasmaAccess access, @Nullable Anchor anchor);

    /**
     * The feed with the Mob Chamber powers' plasma among {@code movedMB}, by amount ({@link MobPlasma}); {@code offeredByOrdinal} then lists
     * no mob power. A receiver that keeps it apart (a tank port, a projector base, an accelerator) overrides this; any other takes it as
     * plain plasma.
     */
    default void feed(BlockPos master, int[] offeredByOrdinal, int repeaters, int pressurePerTick, int movedMB, PlasmaAccess access,
                      @Nullable Anchor anchor, long[][] mob) {
        feed(master, offeredByOrdinal, repeaters, pressurePerTick, movedMB, access, anchor);
    }
}
