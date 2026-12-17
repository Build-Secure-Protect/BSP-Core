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
 * emptied into the tank (IN) or filled from it (OUT). Plasma rules come with task EC-7.
 */
public class RiftTank extends FluidTank {
    @Nullable
    private ResourceLocation locked;
    private boolean out;

    public RiftTank(int capacity) {
        super(capacity);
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
        return t;
    }

    public void load(CompoundTag t) {
        readFromNBT(t);
        locked = t.contains("Locked") ? ResourceLocation.tryParse(t.getString("Locked")) : null;
        out = t.getBoolean("Out");
    }
}
