package com.mrgregles.bsp_core.mixin;

import com.mrgregles.bsp_core.relocation.Freeze;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/**
 * A block in a place a move holds has no drops to work out. {@link FrozenDropsMixin} stops drops thrown into the world; a miner, quarry,
 * destructor or harvester of another mod asks for the list, keeps it, and then removes a block that stays.
 */
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class FrozenLootMixin {
    @Inject(method = "getDrops", at = @At("HEAD"), cancellable = true)
    private void bsp_core$frozenLoot(LootParams.Builder params, CallbackInfoReturnable<List<ItemStack>> cir) {
        var at = params.getOptionalParameter(LootContextParams.ORIGIN);
        if (at != null && Freeze.guards(params.getLevel(), BlockPos.containing(at))) {
            cir.setReturnValue(List.of());
        }
    }
}
