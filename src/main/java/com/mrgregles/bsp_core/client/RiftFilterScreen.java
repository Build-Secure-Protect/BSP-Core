package com.mrgregles.bsp_core.client;

import com.mrgregles.bsp_core.riftchest.RiftFilterMenu;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.level.material.Fluid;

import java.util.ArrayList;
import java.util.List;

/**
 * A Rift Fluid Adapter's filters (Q23): the Rift Chest's dark panel, six cells under the title, two lines saying what they do, and the
 * inventory. A set cell shows its fluid's own texture and tint. Clicking a cell sends its number ({@link RiftFilterMenu#clickMenuButton});
 * the server reads what the player carries. Drawn in code, no texture; text fitted with the Cash Machine helpers.
 */
public class RiftFilterScreen extends AbstractContainerScreen<RiftFilterMenu> {
    private static final int EDGE = RiftChestScreen.EDGE, PANEL = RiftChestScreen.PANEL, HI = RiftChestScreen.HI, SLOT = RiftChestScreen.SLOT,
            SLOT_HI = RiftChestScreen.SLOT_HI, DIM = RiftChestScreen.DIM, INK = RiftChestScreen.INK, BLUE = 0xFF6CC4FF;

    public RiftFilterScreen(RiftFilterMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        this.imageWidth = 176;
        this.imageHeight = RiftFilterMenu.INVENTORY_Y + 76 + 7;
        this.inventoryLabelY = RiftFilterMenu.INVENTORY_Y - 11;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        renderBackground(g);
        super.render(g, mouseX, mouseY, partial);
        renderTooltip(g, mouseX, mouseY);
    }

    private static boolean over(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    @Override
    protected void renderBg(GuiGraphics g, float partial, int mouseX, int mouseY) {
        int x = leftPos, y = topPos, w = imageWidth, h = imageHeight;
        g.fill(x, y, x + w, y + h, EDGE);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, PANEL);
        g.fill(x + 1, y + 1, x + w - 1, y + 2, HI);
        g.fill(x + 7, y + 13, x + w - 7, y + 14, BLUE); // the Fluid Adapter's blue, as the teal rule is the store's
        for (Slot s : menu.slots) {
            slotBox(g, x + s.x - 1, y + s.y - 1);
        }
        for (int i = 0; i < 6; i++) {
            int cx = x + RiftFilterMenu.cellX(i), cy = y + RiftFilterMenu.CELL_Y;
            slotBox(g, cx, cy);
            Fluid f = menu.shown(i);
            if (f != null) {
                drawFluid(g, f, cx + 1, cy + 1);
            }
        }
        CashMachine.wrap(g, font, Component.translatable("gui.bsp_core.rift.filter_hint"), x + 8, y + RiftFilterMenu.CELL_Y + 23, w - 16, DIM); // two lines, above the inventory's label
    }

    private static void slotBox(GuiGraphics g, int sx, int sy) {
        g.fill(sx, sy, sx + 18, sy + 18, SLOT);
        g.fill(sx + 1, sy + 17, sx + 18, sy + 18, SLOT_HI);
        g.fill(sx + 17, sy + 1, sx + 18, sy + 17, SLOT_HI);
    }

    /** A 16 by 16 square of the fluid's still texture in its tint. */
    private static void drawFluid(GuiGraphics g, Fluid f, int x, int y) {
        var stack = new net.minecraftforge.fluids.FluidStack(f, 1000);
        var ext = net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions.of(f);
        var sprite = Minecraft.getInstance().getTextureAtlas(net.minecraft.world.inventory.InventoryMenu.BLOCK_ATLAS).apply(ext.getStillTexture(stack));
        int tint = ext.getTintColor(stack);
        com.mojang.blaze3d.systems.RenderSystem.setShaderColor(((tint >> 16) & 0xFF) / 255f, ((tint >> 8) & 0xFF) / 255f, (tint & 0xFF) / 255f, 1f);
        g.blit(x, y, 0, 16, 16, sprite);
        com.mojang.blaze3d.systems.RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
    }

    /** The title in the chest's ink above the blue rule, the inventory label dimmed: vanilla's dark grey would vanish on this panel. */
    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        CashMachine.fit(g, font, title.getString(), 8, 4, imageWidth - 16, INK);
        g.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, DIM, false);
    }

    @Override
    protected void renderTooltip(GuiGraphics g, int mx, int my) {
        for (int i = 0; i < 6; i++) {
            if (over(mx, my, leftPos + RiftFilterMenu.cellX(i), topPos + RiftFilterMenu.CELL_Y, 18, 18)) {
                List<Component> lines = new ArrayList<>();
                Fluid f = menu.shown(i);
                lines.add(f == null ? Component.translatable("gui.bsp_core.rift.filter_empty")
                        : f.getFluidType().getDescription());
                lines.add(Component.translatable(f == null ? "gui.bsp_core.rift.filter_set" : "gui.bsp_core.rift.filter_clear")
                        .withStyle(net.minecraft.ChatFormatting.GRAY));
                List<net.minecraft.util.FormattedCharSequence> split = new ArrayList<>();
                for (Component line : lines) {
                    split.addAll(font.split(line, 180)); // as the chest's tank tooltips
                }
                g.renderTooltip(font, split, mx, my);
                return;
            }
        }
        super.renderTooltip(g, mx, my);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        for (int i = 0; i < 6 && button == 0; i++) {
            if (over(mx, my, leftPos + RiftFilterMenu.cellX(i), topPos + RiftFilterMenu.CELL_Y, 18, 18)) {
                if (Minecraft.getInstance().gameMode != null) {
                    Minecraft.getInstance().gameMode.handleInventoryButtonClick(menu.containerId, i);
                }
                return true;
            }
        }
        return super.mouseClicked(mx, my, button);
    }
}
