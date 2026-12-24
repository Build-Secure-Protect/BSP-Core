package com.mrgregles.bsp_core.registry;

import com.mrgregles.bsp_core.BSPCore;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

public final class ModCreativeTabs {
    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, BSPCore.MODID);

    public static final RegistryObject<CreativeModeTab> BSP = TABS.register("bsp", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup." + BSPCore.MODID))
            .withTabsBefore(CreativeModeTabs.COMBAT)
            .icon(() -> new ItemStack(ModItems.SHATTER_TOTEM.get()))
            .displayItems((params, output) -> {
                output.accept(ModItems.SHATTER_TOTEM.get());
                output.accept(ModItems.DEMO_TOTEM.get()); // admins only: the command or this tab
                output.accept(ModItems.TOTEM_COMPASS.get());
                output.accept(ModItems.COMPASS_TUNER.get());
                output.accept(ModItems.MACHINE_TAGGER.get());
                output.accept(ModItems.REMOTE_TRANSMITTER.get());
                output.accept(ModItems.RANGE_CARD.get());
                output.accept(ModItems.COIN_FACTORY.get());
                ModItems.BLANKS.values().forEach(i -> output.accept(i.get()));
                ModItems.COINS.values().forEach(i -> output.accept(i.get()));
                ModItems.FACTORY_ITEMS.forEach(i -> output.accept(i.get()));
                output.accept(ModItems.DECOY_TOTEM.get());
                output.accept(ModItems.DECOY_POWER_BASE.get());
                output.accept(ModItems.MAGNET_CORE.get());
                ModItems.DECOY_UPGRADES.values().forEach(i -> output.accept(i.get()));
                ModItems.PROJECTOR_ITEMS.forEach(i -> output.accept(i.get()));
                output.accept(ModItems.WITHER_BONE.get());
                output.accept(ModItems.COIN_VAULT.get());
                output.accept(ModItems.LEAD_LINED_CHEST.get());
                output.accept(ModItems.RIFT_CHEST.get());
                ModItems.RIFT_SLOT_UPGRADES.forEach(i -> output.accept(i.get()));
                ModItems.RIFT_TANK_UPGRADES.forEach(i -> output.accept(i.get()));
                ModItems.RIFT_CAPACITY_UPGRADES.forEach(i -> output.accept(i.get()));
                output.accept(ModItems.RIFT_ITEM_ADAPTER.get());
                output.accept(ModItems.RIFT_FLUID_ADAPTER.get());
                ModItems.RELOCATION_ITEMS.forEach(i -> output.accept(i.get()));
                ModItems.UPGRADE_CHIPS.forEach(i -> output.accept(i.get()));
                output.accept(ModItems.RADIATION_SHIELDING_PANEL.get());
                output.accept(ModItems.RADIATION_SHIELDING_WINDOW.get());
                output.accept(ModItems.RADIATION_SHIELDING_DOOR.get());
                output.accept(ModItems.TOTEM_RADIATION_COATING.get());
                output.accept(ModItems.SCORE_SCREEN.get());
                output.accept(ModItems.ADMIN_RACK.get());
                output.accept(ModItems.ANTI_TOTEM.get());
                output.accept(ModItems.BANK_ATM.get());
                output.accept(ModItems.RAID_KIT_SHOP.get());
                output.accept(ModItems.TRADE_POST.get());
                output.accept(ModItems.BOUNTY_BOARD.get());
                output.accept(ModItems.PORTABLE_BANKER.get());
                output.accept(ModItems.SAFETY_DEPOSIT_BOX.get());
                output.accept(ModItems.VENDOR_POST.get());
                output.accept(ModItems.MARKET_STALL.get());
                output.accept(ModItems.LAND_OFFICE.get());
                output.accept(ModItems.STALL_DISPLAY.get());
                output.accept(ModItems.TETRIUM_CRUCIBLE.get());
                output.accept(ModItems.COMBINATION_FORGE.get());
                ModItems.MULTIBLOCK_ITEMS.forEach(i -> output.accept(i.get()));
                output.accept(ModItems.MOULD_SHELL.get());
                ModItems.MOULDS.values().forEach(i -> output.accept(i.get()));
                output.accept(ModItems.TOTEM_CORE.get());
                ModItems.RF_UPGRADES.forEach(i -> output.accept(i.get()));
                ModItems.ORE_ITEMS.forEach(i -> output.accept(i.get()));
                ModItems.STORAGE_ITEMS.forEach(i -> output.accept(i.get()));
                for (var item : java.util.List.of(ModItems.TETRIUM_SLAG, ModItems.TETRIUM_NUGGET, ModItems.TETRIUM_INGOT, ModItems.TETRIUM_DUST,
                        ModItems.DIRTY_ILLYRIUM_INGOT, ModItems.DIRTY_ILLYRIUM_NUGGET, ModItems.DIRTY_ILLYRIUM_DUST, ModItems.PURE_ILLYRIUM_DUST, ModItems.ILLYRIUM_NUGGET,
                        ModItems.ILLYRIUM_INGOT, ModItems.MAGNATITE_NUGGET, ModItems.MAGNATITE_INGOT, ModItems.CHARGED_MAGNATITE_INGOT, ModItems.CARBON_DUST,
                        ModItems.COPPER_TETRIUM_COIL, ModItems.SHATTER_BLANK, ModItems.ILLYRIUM_FORGE_UPGRADE, ModItems.CRUCIBLE_YIELD_UPGRADE,
                        ModItems.ALLOY_YIELD_MODULE, ModItems.REFINING_YIELD_MODULE)) {
                    output.accept(item.get());
                }
                com.mrgregles.bsp_core.material.MoltenMetals.ALL.values().forEach(m -> output.accept(m.bucket().get()));
                ModItems.FILTERS.values().forEach(i -> output.accept(i.get()));
                ModItems.COMPONENTS.values().forEach(i -> output.accept(i.get()));
            })
            .build());

    private ModCreativeTabs() {}
}
