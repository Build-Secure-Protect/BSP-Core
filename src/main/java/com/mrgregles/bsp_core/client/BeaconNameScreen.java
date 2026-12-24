package com.mrgregles.bsp_core.client;

import com.mrgregles.bsp_core.network.BSPNetwork;
import com.mrgregles.bsp_core.network.BeaconNameOpenPacket;
import com.mrgregles.bsp_core.network.BeaconNamePacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** The Landing Beacon's name screen (RL-8): one line for the name, Done and Cancel. Enter is Done, Escape is Cancel. */
public class BeaconNameScreen extends Screen {
    private static final int W = 220, H = 84;
    private final BlockPos pos;
    private final String start;
    private EditBox name;

    private BeaconNameScreen(BlockPos pos, String name) {
        super(Component.translatable("gui.bsp_core.landing_beacon.title"));
        this.pos = pos;
        this.start = name;
    }

    public static void open(BlockPos pos, String name) {
        Minecraft.getInstance().setScreen(new BeaconNameScreen(pos, name));
    }

    private int left() {
        return (width - W) / 2;
    }

    private int top() {
        return (height - H) / 2;
    }

    @Override
    protected void init() {
        String typed = name == null ? start : name.getValue(); // a window resize keeps what was typed (RL-16)
        name = new EditBox(font, left() + 10, top() + 24, W - 20, 18, Component.translatable("gui.bsp_core.landing_beacon.name"));
        name.setMaxLength(BeaconNameOpenPacket.MAX);
        name.setValue(typed);
        addRenderableWidget(name);
        setInitialFocus(name);
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> done()).bounds(left() + 10, top() + 54, 96, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.cancel"), b -> onClose()).bounds(left() + W - 106, top() + 54, 96, 20).build());
    }

    private void done() {
        String v = name.getValue().trim();
        if (!v.isEmpty() && !v.equals(start)) {
            BSPNetwork.CHANNEL.sendToServer(new BeaconNamePacket(pos, v));
        }
        onClose();
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            done();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        renderBackground(g);
        g.fill(left(), top(), left() + W, top() + H, 0xF010151C);
        g.renderOutline(left(), top(), W, H, 0xFF19D3B0);
        g.drawString(font, title, left() + 10, top() + 9, 0x19D3B0, false);
        super.render(g, mx, my, pt);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
