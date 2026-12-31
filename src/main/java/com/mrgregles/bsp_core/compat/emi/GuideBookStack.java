package com.mrgregles.bsp_core.compat.emi;

import com.google.gson.JsonElement;
import com.mrgregles.bsp_core.BSPCore;
import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.stack.serializer.EmiIngredientSerializer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;

/**
 * One of BSP-Core's guide books in EMI's item list. The item is Patchouli's, and EMI's search by mod ("@bsp") goes by the item's id, where
 * JEI asks the item who made it. This stack is the same book in every way but that id, so both books are found under BSP-Core.
 */
final class GuideBookStack extends EmiStack {
    private static final ResourceLocation ITEM = new ResourceLocation("patchouli", "guide_book");
    private static final String TAG = "patchouli:book";

    private final EmiStack book;
    private final ResourceLocation id;

    private GuideBookStack(EmiStack book, ResourceLocation id) {
        this.book = book;
        this.id = id;
        this.amount = book.getAmount();
    }

    /** Puts these in place of EMI's own entries for BSP-Core's books; nothing happens without Patchouli. */
    static void register(EmiRegistry registry) {
        if (!ForgeRegistries.ITEMS.containsKey(ITEM)) {
            return;
        }
        registry.addIngredientSerializer(GuideBookStack.class, new Saved());
        for (String name : List.of("guide", "teleporter_guide")) {
            ItemStack stack = new ItemStack(ForgeRegistries.ITEMS.getValue(ITEM));
            stack.getOrCreateTag().putString(TAG, BSPCore.MODID + ":" + name);
            GuideBookStack ours = new GuideBookStack(EmiStack.of(stack), new ResourceLocation(BSPCore.MODID, name));
            registry.addEmiStackAfter(ours, s -> !(s instanceof GuideBookStack) && isBook(s, name));
            registry.removeEmiStacks(s -> !(s instanceof GuideBookStack) && isBook(s, name));
        }
    }

    private static boolean isBook(EmiStack s, String name) {
        return ITEM.equals(s.getId()) && s.getNbt() != null && (BSPCore.MODID + ":" + name).equals(s.getNbt().getString(TAG));
    }

    @Override
    public EmiStack copy() {
        GuideBookStack c = new GuideBookStack(book.copy(), id);
        c.setAmount(amount);
        c.setChance(chance);
        c.setRemainder(getRemainder().copy());
        c.comparison = comparison;
        return c;
    }

    @Override
    public void render(GuiGraphics draw, int x, int y, float delta, int flags) {
        book.copy().setAmount(amount).setChance(chance).render(draw, x, y, delta, flags);
    }

    @Override
    public boolean isEmpty() {
        return amount == 0;
    }

    @Override
    public CompoundTag getNbt() {
        return book.getNbt();
    }

    @Override
    public Object getKey() {
        return book.getKey();
    }

    @Override
    public ResourceLocation getId() {
        return id;
    }

    @Override
    public ItemStack getItemStack() {
        ItemStack s = book.getItemStack();
        s.setCount((int) amount);
        return s;
    }

    @Override
    public List<Component> getTooltipText() {
        return book.getTooltipText();
    }

    @Override
    public List<ClientTooltipComponent> getTooltip() {
        return book.getTooltip();
    }

    @Override
    public Component getName() {
        return book.getName();
    }

    /** Favourites are saved as the plain book, so they still load when BSP-Core or this class is gone. */
    private static final class Saved implements EmiIngredientSerializer<GuideBookStack> {
        @Override
        public String getType() {
            return "bsp_core_guide";
        }

        @Override
        public EmiIngredient deserialize(JsonElement element) {
            return EmiIngredientSerializer.getDeserialized(element);
        }

        @Override
        public JsonElement serialize(GuideBookStack stack) {
            return EmiIngredientSerializer.getSerialized(stack.book.copy().setAmount(stack.amount).setChance(stack.chance));
        }
    }
}
