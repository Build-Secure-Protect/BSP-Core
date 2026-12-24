package com.mrgregles.bsp_core;

import net.minecraftforge.common.ForgeConfigSpec;

/** Client-side settings: what this player sees. Lives in {@code config/bsp_core-client.toml}. */
public final class BSPClientConfig {
    public static final ForgeConfigSpec SPEC;
    /** Whether aura cubes are drawn for this player. Also switched from the totem panel's header and a keybind. */
    public static final ForgeConfigSpec.BooleanValue SHOW_AURAS;
    /** Whether the Score Leader's totems give off sparks for this player. */
    public static final ForgeConfigSpec.BooleanValue LEADER_SPARKS;
    /** Whether the TEAM button is drawn above the inventory. */
    public static final ForgeConfigSpec.BooleanValue TEAM_BUTTON, KITS_BUTTON;
    /** How big the shop screens are drawn, in percent, where the window has room. */
    public static final ForgeConfigSpec.IntValue SHOP_SCREEN_PERCENT;
    /** Machine tracking: the HOLO button, the popout's frame rate, the pinned box. */
    public static final ForgeConfigSpec.BooleanValue HOLO_BUTTON, PIN_SHOWN;
    /** Whether JourneyMap's own buttons are drawn on the map in the Holo Grid and the popout. */
    public static final ForgeConfigSpec.BooleanValue HOLO_MAP_CONTROLS;
    public static final ForgeConfigSpec.IntValue POPOUT_FPS;
    public static final ForgeConfigSpec.IntValue MACHINE_DETAIL_DISTANCE;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        b.comment("What this player sees").push("auras");
        SHOW_AURAS = b.comment("Draw the aura cubes of totems and projectors. Hiding them changes nothing about what they do.").define("showAuras", true);
        b.pop();
        b.comment("Totem looks").push("looks");
        LEADER_SPARKS = b.comment("Show the gold sparks rising from the Score Leader's totems. The gold glow stays. Minecraft's own Particles setting also thins them out.").define("leaderSparks", true);
        b.pop();
        b.comment("Teams").push("team");
        TEAM_BUTTON = b.comment("Draw the TEAM button above the inventory, which opens the Team screen. Turn it off if another mod's button sits there; the key binding and the totem screens still open it.").define("teamButton", true);
        b.pop();
        b.comment("Kits").push("kit");
        KITS_BUTTON = b.comment("Draw the KITS button above the inventory, which opens the kit browser. The key binding and /kits still open it.").define("kitsButton", true);
        b.pop();
        b.comment("Shops").push("shop");
        SHOP_SCREEN_PERCENT = b.comment("How big the shop screens are drawn (the shop, Sell here, the Shopping Network, the Workbench and the vendor, stall and display settings), in percent of their own size.",
                "They are never drawn bigger than the window has room for, and shrink to fit a small window whatever this says.").defineInRange("screenPercent", 130, 100, 200);
        b.pop();
        b.comment("Drawing machines").push("render");
        MACHINE_DETAIL_DISTANCE = b.comment("Machines nearer than this many blocks are drawn in full; further off (and in a shader pack's shadow pass) only their outside is drawn,",
                "without the small moving parts inside. Lower it for more frames, raise it for more detail.").defineInRange("machineDetailDistance", 24, 8, 64);
        b.pop();
        b.comment("Machine tracking: the Holo Grid, its popout window and the pinned box").push("tracking");
        HOLO_BUTTON = b.comment("Draw the HOLO button above the inventory, which opens the Holo Grid. Its key binding opens it too.").define("holoButton", true);
        POPOUT_FPS = b.comment("Frames a second the popout window is drawn at: 30 or 60. It is redrawn only when something on it changes, and every frame while its page shows a map or a machine.").defineInRange("popoutFps", 30, 30, 60);
        PIN_SHOWN = b.comment("Show the pinned Holo Grid box on the game screen (also its key).").define("pinShown", true);
        HOLO_MAP_CONTROLS = b.comment("Show JourneyMap's own buttons (map types, day and night, mobs, waypoints, options, zoom) on the map box in the Holo Grid and the popout.",
                "Off leaves just the map: drag to pan, scroll to zoom, and JourneyMap's keys still work. JourneyMap's own \"Disable Fullscreen Buttons\" key over the box switches this too. The pinned box never shows them.").define("mapControls", true);
        b.pop();
        SPEC = b.build();
    }

    private BSPClientConfig() {}

    /** Machines nearer than this (blocks) are drawn in full. */
    public static int machineDetailDistance() {
        return BSPConfig.getOr(MACHINE_DETAIL_DISTANCE, 24);
    }

    public static boolean showAuras() {
        return BSPConfig.getOr(SHOW_AURAS, true);
    }

    public static boolean leaderSparks() {
        return BSPConfig.getOr(LEADER_SPARKS, true);
    }

    public static boolean teamButton() {
        return BSPConfig.getOr(TEAM_BUTTON, true);
    }

    public static boolean kitsButton() {
        return BSPConfig.getOr(KITS_BUTTON, true);
    }

    public static boolean holoButton() {
        return BSPConfig.getOr(HOLO_BUTTON, true);
    }

    public static int popoutFps() {
        return BSPConfig.getOr(POPOUT_FPS, 30) >= 45 ? 60 : 30;
    }

    public static boolean pinShown() {
        return BSPConfig.getOr(PIN_SHOWN, true);
    }

    public static boolean holoMapControls() {
        return BSPConfig.getOr(HOLO_MAP_CONTROLS, true);
    }

    /** Sets a client setting and saves the file. */
    public static <T> void set(ForgeConfigSpec.ConfigValue<T> value, T v) {
        value.set(v);
        value.save();
    }

    /** The shop screens' size as a factor (1.3 for 130 percent). */
    public static float shopScreenScale() {
        return BSPConfig.getOr(SHOP_SCREEN_PERCENT, 130) / 100f;
    }

    /** Flips the setting and writes it to the client config file. */
    public static void toggleAuras() {
        SHOW_AURAS.set(!showAuras());
        SHOW_AURAS.save();
    }
}
