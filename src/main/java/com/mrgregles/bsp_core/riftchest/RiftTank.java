package com.mrgregles.bsp_core.riftchest;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.material.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.templates.FluidTank;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;

/**
 * One tank of a team's Rift Chest store (Q14 to Q18): one fluid at a time, 32 buckets and twice as much per Capacity Upgrade. LOCK keeps
 * the tank's fluid when it runs empty, so it takes only that fluid; the bucket slot's IN/OUT says whether a container put in it is
 * emptied into the tank (IN) or filled from it (OUT).
 *
 * <p>Wave Plasma (Q17, task EC-7) is kept beside the fluid in a {@link PlasmaStore}, so the totem powers and Mob Chamber plasma it
 * carries stay with it, merged as a Plasma Tank merges them. The fluid amount and the record always agree. Plasma never comes in or goes
 * out through {@link #fill} or {@link #drain} (pipes, buckets, other mods' tank items): only a Plasma Cable on a Fluid Adapter puts it in
 * ({@link #addPlasma}) and only a Power Cell in the tank's slot takes it out ({@link #takePlasma}).
 */
public class RiftTank extends FluidTank {
    @Nullable
    private ResourceLocation locked;
    private boolean out;
    private final com.mrgregles.bsp_core.plasma.PlasmaStore plasma = new com.mrgregles.bsp_core.plasma.PlasmaStore(this::getCapacity);

    public RiftTank(int capacity) {
        super(capacity);
    }

    public static boolean isPlasma(FluidStack stack) {
        return !stack.isEmpty() && stack.getFluid().isSame(com.mrgregles.bsp_core.plasma.ModFluids.WAVE_PLASMA.get());
    }

    public boolean holdsPlasma() {
        return isPlasma(getFluid());
    }

    /** Pipes and containers: any fluid but plasma. */
    @Override
    public int fill(FluidStack resource, FluidAction action) {
        return isPlasma(resource) ? 0 : super.fill(resource, action);
    }

    /** Pipes and containers never take plasma out. */
    @Override
    public FluidStack drain(FluidStack resource, FluidAction action) {
        return holdsPlasma() ? FluidStack.EMPTY : super.drain(resource, action);
    }

    @Override
    public FluidStack drain(int maxDrain, FluidAction action) {
        return holdsPlasma() ? FluidStack.EMPTY : super.drain(maxDrain, action);
    }

    /** mB of plasma this tank could take now: its room when it holds plasma, all of it when empty and not locked to another fluid, else 0. */
    public int plasmaRoom() {
        FluidStack p = new FluidStack(com.mrgregles.bsp_core.plasma.ModFluids.WAVE_PLASMA.get(), 1);
        if (getFluid().isEmpty()) {
            return isFluidValid(p) ? getCapacity() : 0;
        }
        return holdsPlasma() ? Math.max(0, getCapacity() - getFluidAmount()) : 0;
    }

    /**
     * Plasma from a cable: up to {@code mB}, carrying {@code offered} (levels by power, may be null) and {@code mob} (Mob Chamber plasma by
     * amount, may be null). Returns the mB taken.
     */
    public int addPlasma(int mB, @Nullable int[] offered, @Nullable long[][] mob) {
        int took = (int) Math.min(mB, plasmaRoom());
        if (took <= 0) {
            return 0;
        }
        if (getFluid().isEmpty()) {
            plasma.clear();
        }
        took = (int) plasma.add(took, offered, mob == null || took >= mB ? mob : com.mrgregles.bsp_core.plasma.MobPlasma.scaled(mob, took / (double) mB));
        fluid = new FluidStack(com.mrgregles.bsp_core.plasma.ModFluids.WAVE_PLASMA.get(), (int) plasma.stored());
        onContentsChanged();
        return took;
    }

    /** Takes up to {@code mB} of plasma (for a Power Cell): returns the mB taken. Each power's share leaves in proportion. */
    public int takePlasma(int mB) {
        if (!holdsPlasma() || mB <= 0) {
            return 0;
        }
        int took = (int) plasma.drain(mB);
        fluid = plasma.stored() > 0 ? new FluidStack(com.mrgregles.bsp_core.plasma.ModFluids.WAVE_PLASMA.get(), (int) plasma.stored()) : FluidStack.EMPTY;
        onContentsChanged();
        return took;
    }

    /** The totem powers the tank's plasma carries, by power (0 = none). */
    public int[] plasmaPowers() {
        return plasma.offered();
    }

    /** Mob Chamber plasma in the tank, all powers and levels. */
    public long plasmaMob() {
        return plasma.mobTotal();
    }

    /** Never more than {@code cap} mB (a tank loaded over its size), the plasma record cut with it. */
    public void cutTo(int cap) {
        if (getFluidAmount() > cap) {
            if (holdsPlasma()) {
                plasma.drain(getFluidAmount() - cap);
            }
            getFluid().setAmount(cap);
        }
    }

    @Override
    public boolean isFluidValid(FluidStack stack) {
        return locked == null || locked.equals(ForgeRegistries.FLUIDS.getKey(stack.getFluid()));
    }

    public boolean locked() {
        return locked != null;
    }

    /** LOCK on: the tank keeps its fluid's kind (nothing is kept for an empty tank with no fluid yet); off: any fluid once empty. */
    public void setLocked(boolean on) {
        locked = on && !getFluid().isEmpty() ? ForgeRegistries.FLUIDS.getKey(getFluid().getFluid()) : null;
    }

    @Nullable
    public Fluid lockedFluid() {
        return locked == null ? null : ForgeRegistries.FLUIDS.getValue(locked);
    }

    public boolean out() {
        return out;
    }

    public void setOut(boolean out) {
        this.out = out;
    }

    public CompoundTag save() {
        CompoundTag t = writeToNBT(new CompoundTag());
        if (locked != null) {
            t.putString("Locked", locked.toString());
        }
        t.putBoolean("Out", out);
        if (holdsPlasma()) {
            plasma.save(t, "Plasma");
        }
        return t;
    }

    public void load(CompoundTag t) {
        readFromNBT(t);
        locked = t.contains("Locked") ? ResourceLocation.tryParse(t.getString("Locked")) : null;
        out = t.getBoolean("Out");
        plasma.clear();
        if (holdsPlasma()) {
            plasma.load(t, "Plasma");
            // the record and the fluid agree: what the record lacks is plain plasma, what it has over is cut
            long have = plasma.stored(), amount = getFluidAmount();
            if (have > amount) {
                plasma.drain(have - amount);
            } else if (have < amount) {
                plasma.add(amount - have, null);
            }
        }
    }
}
