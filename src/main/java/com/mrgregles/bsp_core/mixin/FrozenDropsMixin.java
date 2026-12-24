package com.mrgregles.bsp_core.mixin;

import com.mrgregles.bsp_core.relocation.Freeze;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * RL-A9d (review A1.1): a block in a place a move holds drops nothing. Vanilla drops first and changes the block after (a block that
 * can no longer stand where a neighbour outside the place changed, redstone wire, rails, crops harvested); the freeze refuses the
 * change, so without this the block would stay and drop again at every such update. The move's and the restore's own work pass.
 */
@Mixin(Block.class)
public abstract class FrozenDropsMixin {
    @Inject(method = "dropResources(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)V",
            at = @At("HEAD"), cancellable = true)
    private static void bsp_core$frozenDrops(BlockState state, Level level, BlockPos pos, CallbackInfo ci) {
        if (Freeze.guards(level, pos)) {
            ci.cancel();
        }
    }

    @Inject(method = "dropResources(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/entity/BlockEntity;)V",
            at = @At("HEAD"), cancellable = true)
    private static void bsp_core$frozenDropsBe(BlockState state, LevelAccessor level, BlockPos pos, BlockEntity be, CallbackInfo ci) {
        if (Freeze.guards(level, pos)) {
            ci.cancel();
        }
    }

    @Inject(method = "dropResources(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/item/ItemStack;)V",
            at = @At("HEAD"), cancellable = true)
    private static void bsp_core$frozenDropsTool(BlockState state, Level level, BlockPos pos, BlockEntity be, Entity e, ItemStack tool, CallbackInfo ci) {
        if (Freeze.guards(level, pos)) {
            ci.cancel();
        }
    }

    @Inject(method = "dropResources(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/item/ItemStack;Z)V",
            at = @At("HEAD"), cancellable = true, remap = false)
    private static void bsp_core$frozenDropsXp(BlockState state, Level level, BlockPos pos, BlockEntity be, Entity e, ItemStack tool, boolean xp, CallbackInfo ci) {
        if (Freeze.guards(level, pos)) {
            ci.cancel();
        }
    }

    @Inject(method = "popResource(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/item/ItemStack;)V", at = @At("HEAD"), cancellable = true)
    private static void bsp_core$frozenPop(Level level, BlockPos pos, ItemStack stack, CallbackInfo ci) {
        if (Freeze.guards(level, pos)) {
            ci.cancel();
        }
    }

    @Inject(method = "popResourceFromFace", at = @At("HEAD"), cancellable = true)
    private static void bsp_core$frozenPopFace(Level level, BlockPos pos, Direction face, ItemStack stack, CallbackInfo ci) {
        if (Freeze.guards(level, pos)) {
            ci.cancel();
        }
    }
}
