package com.mrgregles.bsp_core.mixin.compat;

import com.mrgregles.bsp_core.relocation.Freeze;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Other mods' machines that take a block or a fluid out of the world, keep it, and never look whether the world changed (Ender IO's
 * drain, Create's open pipe ends, Industrial Foregoing's fluid collector, Ranged Pumps, Refined Storage's and Cable Tiers' destructors,
 * RFTools' Builder pumping, Electrodynamics' canister), or move a row of blocks along (Tinkers' Construct's pushing and pulling fluids):
 * in the methods that do so, a place a move holds reads as bedrock with no fluid.
 */
@Pseudo
@Mixin(targets = {
        "com.enderio.machines.common.blockentity.DrainBlockEntity",
        "com.simibubi.create.content.fluids.OpenEndedPipe",
        "com.buuz135.industrial.block.resourceproduction.tile.FluidCollectorTile",
        "com.refinedmods.rangedpumps.blockentity.PumpBlockEntity",
        "com.refinedmods.refinedstorage.apiimpl.network.node.DestructorNetworkNode",
        "com.ultramega.cabletiers.node.TieredDestructorNetworkNode",
        "mcjty.rftoolsbuilder.modules.builder.blocks.BuilderTileEntity",
        "electrodynamics.common.item.gear.tools.ItemCanister",
        "slimeknights.tconstruct.library.modifiers.fluid.block.MoveBlocksFluidEffect"}, remap = false)
public abstract class FrozenReadsMixin {
    @Redirect(method = {"removeFluidFromSpace", "provideFluidToSpace", "work", "drainAt", "breakBlock", "breakFluid", "useCanister", "apply"}, require = 0,
            at = @At(value = "INVOKE", remap = true, target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState bsp_core$heldBlock(Level level, BlockPos pos) {
        return Freeze.guards(level, pos) ? Blocks.BEDROCK.defaultBlockState() : level.getBlockState(pos);
    }

    @Redirect(method = {"drainFluids", "work", "pumpBlock", "useCanister"}, require = 0,
            at = @At(value = "INVOKE", remap = true, target = "Lnet/minecraft/world/level/Level;getFluidState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/material/FluidState;"))
    private FluidState bsp_core$heldFluid(Level level, BlockPos pos) {
        return Freeze.guards(level, pos) ? Fluids.EMPTY.defaultFluidState() : level.getFluidState(pos);
    }
}
