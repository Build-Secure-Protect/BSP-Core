package com.mrgregles.bsp_core.client.tracking;

import com.mrgregles.bsp_core.BSPCore;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.items.IItemHandler;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import static com.mrgregles.bsp_core.client.tracking.Hud.*;

/**
 * The Holo Grid's CURIOS box (owner pick 3A, "Curios' own column"): every Curios slot the player has, in Curios' grey style, one column in
 * a narrow box and more columns in a wide one, each empty slot with its faint slot icon. A small CURIOS tab sits on top, and "CLICK: CURIOS"
 * shows at the bottom while the mouse is over it. It is a picture: a click opens Curios' own screen (as its key does), and closing that
 * brings the player back to the Holo Grid. The mouse wheel scrolls when the slots do not all fit. Curios is read by reflection, as
 * nothing else here needs it; without Curios there is no CURIOS tile.
 */
@Mod.EventBusSubscriber(modid = BSPCore.MODID, value = Dist.CLIENT)
public final class CuriosBox {
    private static final int SLOT = 18, TAB_H = 10, FOOT = 10;
    private static final Map<GridModel.Box, Integer> SCROLL = new WeakHashMap<>();
    /** Waiting to bring the player back to the Holo Grid when Curios' screen closes: since when, and whether it has opened yet. */
    private static long returnSince = -1;
    private static boolean curiosSeen;

    /** One slot: its kind, what is in it, and its empty icon (a sprite in the block atlas). */
    record Curio(String id, ItemStack stack, ResourceLocation icon) {
    }

    private CuriosBox() {}

    public static boolean present() {
        return ModList.get().isLoaded("curios");
    }

    /** Curios' API, looked up once on its interfaces. */
    private static java.lang.reflect.Method getInventory, getPlayerSlots, getCurios, isVisible, getStacks, getIcon, getOrder;
    /** The list as last read, for which client tick and player (read at most once a tick, however many boxes show it). */
    private static List<Curio> cached = List.of();
    private static long cachedTick = Long.MIN_VALUE;
    private static Player cachedFor;
    /** After a failure, Curios is not asked again until then. */
    private static long retryAt;

    private static void lookUp() throws ReflectiveOperationException {
        if (getInventory != null) {
            return;
        }
        Class<?> api = Class.forName("top.theillusivec4.curios.api.CuriosApi");
        Class<?> handler = Class.forName("top.theillusivec4.curios.api.type.capability.ICuriosItemHandler");
        Class<?> stacks = Class.forName("top.theillusivec4.curios.api.type.inventory.ICurioStacksHandler");
        Class<?> type = Class.forName("top.theillusivec4.curios.api.type.ISlotType");
        getPlayerSlots = api.getMethod("getPlayerSlots", Player.class);
        getCurios = handler.getMethod("getCurios");
        isVisible = stacks.getMethod("isVisible");
        getStacks = stacks.getMethod("getStacks");
        getIcon = type.getMethod("getIcon");
        getOrder = type.getMethod("getOrder");
        getInventory = api.getMethod("getCuriosInventory", net.minecraft.world.entity.LivingEntity.class); // last: the others are found
    }

    /** The player's Curios slots in Curios' own order (visible kinds only); empty without Curios or when it cannot be read. */
    static List<Curio> curios(Player player) {
        if (!present() || player == null) {
            return List.of();
        }
        Minecraft mc = Minecraft.getInstance();
        long tick = mc.level == null ? 0 : mc.level.getGameTime();
        if (tick == cachedTick && player == cachedFor) {
            return cached;
        }
        long now = System.currentTimeMillis();
        if (now < retryAt) {
            return List.of();
        }
        List<Curio> out = new ArrayList<>();
        try {
            lookUp();
            Object handler = ((LazyOptional<?>) getInventory.invoke(null, player)).orElse(null);
            if (handler != null) {
                Map<?, ?> types = (Map<?, ?>) getPlayerSlots.invoke(null, player);
                Map<?, ?> curios = (Map<?, ?>) getCurios.invoke(handler);
                List<Map.Entry<?, ?>> kinds = new ArrayList<>(curios.entrySet());
                kinds.sort(Comparator.comparingInt((Map.Entry<?, ?> en) -> order(types.get(en.getKey()))).thenComparing(en -> String.valueOf(en.getKey())));
                for (Map.Entry<?, ?> en : kinds) {
                    Object stacks = en.getValue();
                    if (!(Boolean) isVisible.invoke(stacks)) {
                        continue;
                    }
                    IItemHandler items = (IItemHandler) getStacks.invoke(stacks);
                    Object type = types.get(en.getKey());
                    ResourceLocation icon = type == null ? new ResourceLocation("curios", "slot/empty_curio_slot") : (ResourceLocation) getIcon.invoke(type);
                    for (int i = 0; i < items.getSlots(); i++) {
                        out.add(new Curio(String.valueOf(en.getKey()), items.getStackInSlot(i), icon));
                    }
                }
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            if (retryAt == 0) {
                BSPCore.LOGGER.warn("Holo Grid: Curios' slots cannot be read ({}); the CURIOS box tries again every 30 seconds", e.toString());
            }
            retryAt = now + 30_000L;
            return List.of();
        }
        cached = out;
        cachedTick = tick;
        cachedFor = player;
        return out;
    }

    private static int order(Object type) {
        try {
            return type == null ? Integer.MAX_VALUE : (Integer) getOrder.invoke(type);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return Integer.MAX_VALUE;
        }
    }

    // ------------------------------------------------------------------ layout and drawing

    /** Where the slots go in a box: {px, py, cols, rows shown, first shown}, the panel at (px, py). */
    private static int[] layout(GridModel.Box b, int x, int y, int w, int h, int n) {
        int cols = Math.max(1, Math.min(n, (w - 12) / SLOT));
        int rows = (n + cols - 1) / cols;
        int fit = Math.max(1, (h - TAB_H - FOOT - 10) / SLOT);
        int shown = Math.min(rows, fit);
        int first = Math.max(0, Math.min(SCROLL.getOrDefault(b, 0), rows - shown));
        int pw = cols * SLOT + 8;
        return new int[] {x + Math.max(2, (w - pw) / 2), y + TAB_H + 2, cols, shown, first, rows};
    }

    public static void draw(GuiGraphics g, GridModel.Box b, int x, int y, int w, int h, int mx, int my, boolean live) {
        Minecraft mc = Minecraft.getInstance();
        rect(g, x, y, w, h, BLACK);
        boolean clip = !Popout.drawing; // the popout draws off-screen at its own size, where the game window's scissor would be wrong
        if (clip) {
            g.enableScissor(x, y, x + w, y + h);
        } else {
            g.flush();
            Popout.scissor(x, y, w, h);
        }
        try {
            // the CURIOS tab, as Curios' own button reads
            rect(g, x + 4, y + 1, 40, 9, 0xFFC6C6C6);
            outline(g, x + 3, y, 42, 11, 0xFF000000);
            String tab = tr("gui.bsp_core.tracking.curios").getString();
            small(g, tab, x + 24 - smallWidth(tab) / 2, y + 3, 0xFF404040);
            List<Curio> list = curios(mc.player);
            if (list.isEmpty()) {
                String s = fitSmall(tr("gui.bsp_core.tracking.curios_none").getString(), w - 8);
                small(g, s, x + w / 2f - smallWidth(s) / 2, y + h / 2f - 3, MUTED);
                return;
            }
            int[] l = layout(b, x, y, w, h, list.size());
            int px = l[0], py = l[1], cols = l[2], shown = l[3], first = l[4], rows = l[5];
            int pw = cols * SLOT + 8, ph = shown * SLOT + 8;
            panel(g, px, py, pw, ph);
            int hover = -1;
            for (int r = 0; r < shown; r++) {
                for (int c = 0; c < cols; c++) {
                    int i = (first + r) * cols + c;
                    if (i >= list.size()) {
                        break;
                    }
                    int sx = px + 4 + c * SLOT, sy = py + 4 + r * SLOT;
                    slot(g, sx, sy);
                    Curio cu = list.get(i);
                    if (cu.stack().isEmpty()) {
                        TextureAtlasSprite sprite = mc.getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(cu.icon());
                        g.blit(sx + 1, sy + 1, 0, 16, 16, sprite);
                    } else {
                        g.renderItem(cu.stack(), sx + 1, sy + 1);
                        g.renderItemDecorations(mc.font, cu.stack(), sx + 1, sy + 1);
                    }
                    if (live && mx >= sx && mx < sx + SLOT && my >= sy && my < sy + SLOT) {
                        hover = i;
                        g.pose().pushPose();
                        g.pose().translate(0, 0, 200);
                        rect(g, sx + 1, sy + 1, 16, 16, 0x80FFFFFF);
                        g.pose().popPose();
                    }
                }
            }
            if (shown < rows) {
                // the scroll bar, as a list in Minecraft's style: the track and where the shown rows sit in it
                int bx = px + pw + 1, track = ph - 4;
                rect(g, bx, py + 2, 3, track, 0xFF555555);
                int th = Math.max(4, track * shown / rows), ty = py + 2 + (track - th) * first / Math.max(1, rows - shown);
                rect(g, bx, ty, 3, th, 0xFFEEEEEE);
            }
            boolean over = live && mx >= x && mx < x + w && my >= y && my < y + h;
            if (over) {
                String s = fitSmall(tr("gui.bsp_core.tracking.curios_click").getString(), w - 8);
                small(g, s, x + w / 2f - smallWidth(s) / 2, y + h - 8, TQ);
            }
        } finally {
            if (clip) {
                g.disableScissor();
            } else {
                g.flush();
                com.mojang.blaze3d.systems.RenderSystem.disableScissor();
            }
        }
    }

    private static void panel(GuiGraphics g, int x, int y, int w, int h) {
        rect(g, x - 1, y - 1, w + 2, h + 2, 0xFF000000);
        rect(g, x, y, w, h, 0xFFC6C6C6);
        rect(g, x, y, w - 1, 1, 0xFFFFFFFF);
        rect(g, x, y, 1, h - 1, 0xFFFFFFFF);
        rect(g, x + 1, y + h - 1, w - 1, 1, 0xFF555555);
        rect(g, x + w - 1, y + 1, 1, h - 1, 0xFF555555);
    }

    private static void slot(GuiGraphics g, int x, int y) {
        rect(g, x, y, SLOT, SLOT, 0xFF8B8B8B);
        rect(g, x, y, SLOT - 1, 1, 0xFF373737);
        rect(g, x, y, 1, SLOT - 1, 0xFF373737);
        rect(g, x + 1, y + SLOT - 1, SLOT - 1, 1, 0xFFFFFFFF);
        rect(g, x + SLOT - 1, y + 1, 1, SLOT - 1, 0xFFFFFFFF);
    }

    /** The tooltip of the slot under the mouse: its item's, or the slot's kind when empty. */
    public static void drawTooltip(GuiGraphics g, GridView.Placed p, int mx, int my) {
        Minecraft mc = Minecraft.getInstance();
        List<Curio> list = curios(mc.player);
        if (list.isEmpty()) {
            return;
        }
        int[] l = layout(p.box(), p.x(), p.y(), p.w(), p.h(), list.size());
        int c = (mx - l[0] - 4) / SLOT, r = (my - l[1] - 4) / SLOT;
        if (mx < l[0] + 4 || my < l[1] + 4 || c >= l[2] || r >= l[3]) {
            return;
        }
        int i = (l[4] + r) * l[2] + c;
        if (i >= list.size()) {
            return;
        }
        Curio cu = list.get(i);
        g.pose().pushPose();
        g.pose().translate(0, 0, 500);
        if (cu.stack().isEmpty()) {
            g.renderTooltip(mc.font, Component.translatable("curios.identifier." + cu.id()), mx, my);
        } else {
            g.renderTooltip(mc.font, cu.stack(), mx, my);
        }
        g.pose().popPose();
    }

    /** The mouse wheel over the box: a row up or down when the slots do not all fit. */
    public static void scroll(GridView.Placed p, double delta) {
        int n = curios(Minecraft.getInstance().player).size();
        int[] l = layout(p.box(), p.x(), p.y(), p.w(), p.h(), n);
        int max = Math.max(0, l[5] - l[3]);
        SCROLL.put(p.box(), Math.max(0, Math.min(max, l[4] - (int) Math.signum(delta))));
    }

    // ------------------------------------------------------------------ Curios' own screen

    /** Opens Curios' own screen as its key does; the Holo Grid comes back when it closes. */
    public static void open() {
        if (!present()) {
            return;
        }
        try {
            InventoryBox.leaving(); // the cursor's item and the crafting grid go back into the inventory first
            Object packet = Class.forName("top.theillusivec4.curios.common.network.client.CPacketOpenCurios").getConstructor(ItemStack.class).newInstance(ItemStack.EMPTY);
            Object channel = Class.forName("top.theillusivec4.curios.common.network.NetworkHandler").getField("INSTANCE").get(null);
            ((net.minecraftforge.network.simple.SimpleChannel) channel).sendToServer(packet);
            returnSince = System.currentTimeMillis();
            curiosSeen = false;
        } catch (ReflectiveOperationException | RuntimeException e) {
            BSPCore.LOGGER.warn("Holo Grid: Curios' screen cannot be opened ({})", e.toString());
        }
    }

    private static boolean curiosScreen(Screen s) {
        return s != null && s.getClass().getName().startsWith("top.theillusivec4.curios.");
    }

    /**
     * Each client tick while waiting: once Curios' screen has opened and then closed to the game, the Holo Grid opens again. The wait ends
     * without it when any other screen takes over (a recipe viewer opened from Curios' screen and container screens excepted), when Curios
     * never opened within 5 seconds, or after 10 minutes.
     */
    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || returnSince < 0) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        Screen s = mc.screen;
        long waited = System.currentTimeMillis() - returnSince;
        if (mc.player == null || waited > 600_000L || (!curiosSeen && waited > 5000)) {
            returnSince = -1;
            return;
        }
        if (curiosScreen(s)) {
            curiosSeen = true;
        } else if (s == null) {
            if (curiosSeen) {
                returnSince = -1;
                HoloGridScreen.open();
            }
        } else if (curiosSeen && !(s instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) && !recipeViewer(s)) {
            returnSince = -1; // left Curios' screen for something else (death, another mod's screen): the grid stays closed
        }
    }

    /** JEI's and EMI's recipe screens, which go back to the screen they were opened from. */
    private static boolean recipeViewer(Screen s) {
        String n = s.getClass().getName();
        return n.startsWith("mezz.jei.") || n.startsWith("dev.emi.");
    }
}
