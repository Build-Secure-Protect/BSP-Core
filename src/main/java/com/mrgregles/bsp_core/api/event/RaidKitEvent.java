package com.mrgregles.bsp_core.api.event;

import net.minecraft.server.MinecraftServer;
import net.minecraftforge.eventbus.api.Event;

import java.util.UUID;

/**
 * Posted on the Forge bus ({@code MinecraftForge.EVENT_BUS}) on the server thread when a player's waiting raid gear changes on this
 * server: a raid kit or an extraction pack bought (a replaced one is paid back first) or cancelled. Notifications only: nothing can be
 * cancelled, and listeners must not buy, cancel or take gear from inside them. Read the gear with {@code BspRaidKits.waiting}.
 */
public abstract class RaidKitEvent extends Event {
    /** Which half of the waiting gear changed. */
    public enum Part { KIT, PACK }

    private final MinecraftServer server;
    private final UUID player;
    private final Part part;
    private final String id;
    private final String name;

    protected RaidKitEvent(MinecraftServer server, UUID player, Part part, String id, String name) {
        this.server = server;
        this.player = player;
        this.part = part;
        this.id = id;
        this.name = name;
    }

    public MinecraftServer getServer() {
        return server;
    }

    public UUID getPlayer() {
        return player;
    }

    public Part getPart() {
        return part;
    }

    /** The raid kit's or pack's id. */
    public String getId() {
        return id;
    }

    /** Its name at the time of the event. */
    public String getName() {
        return name;
    }

    /** The player bought this kit or pack, or staff gave it to them ({@link #isStaff}); it waits for their next raid. */
    public static class Bought extends RaidKitEvent {
        private final String by;

        public Bought(MinecraftServer server, UUID player, Part part, String id, String name) {
            this(server, player, part, id, name, "");
        }

        /** Since {@code BspRaidKits.VERSION} 2: {@code by} is the staff member who gave it ("" for a purchase). */
        public Bought(MinecraftServer server, UUID player, Part part, String id, String name, String by) {
            super(server, player, part, id, name);
            this.by = by == null ? "" : by;
        }

        /** True when staff gave it free through the staff api (since {@code BspRaidKits.VERSION} 2). */
        public boolean isStaff() {
            return !by.isEmpty();
        }

        /** The staff member who gave it, "" for a purchase (since {@code BspRaidKits.VERSION} 2). */
        public String getBy() {
            return by;
        }
    }

    /** The player cancelled this waiting kit or pack and was paid back, or staff cancelled it ({@link #isStaff}), with or without a refund. */
    public static class Cancelled extends RaidKitEvent {
        private final String by;

        public Cancelled(MinecraftServer server, UUID player, Part part, String id, String name) {
            this(server, player, part, id, name, "");
        }

        /** Since {@code BspRaidKits.VERSION} 2: {@code by} is the staff member who cancelled it ("" for the player). */
        public Cancelled(MinecraftServer server, UUID player, Part part, String id, String name, String by) {
            super(server, player, part, id, name);
            this.by = by == null ? "" : by;
        }

        /** True when staff cancelled it through the staff api (since {@code BspRaidKits.VERSION} 2). */
        public boolean isStaff() {
            return !by.isEmpty();
        }

        /** The staff member who cancelled it, "" for the player (since {@code BspRaidKits.VERSION} 2). */
        public String getBy() {
            return by;
        }
    }

    /**
     * A raid kit or extraction pack was created, edited or deleted (since {@code BspRaidKits.VERSION} 2): by the staff api, in the admin
     * panel's KITS tab, or on another server and read here ({@link #isHeard}). Posted on the Forge bus on the server thread, for staff
     * tools to refresh. Not a {@link RaidKitEvent}: no player. Notifications only.
     */
    public static final class ListChanged extends Event {
        /** What happened to the kit or pack. */
        public enum Change { CREATED, EDITED, DELETED }

        private final MinecraftServer server;
        private final Part part;
        private final String id, name, by;
        private final Change change;
        private final boolean heard;

        public ListChanged(MinecraftServer server, Part part, String id, String name, Change change, String by, boolean heard) {
            this.server = server;
            this.part = part;
            this.id = id;
            this.name = name;
            this.change = change;
            this.by = by == null ? "" : by;
            this.heard = heard;
        }

        public MinecraftServer getServer() {
            return server;
        }

        /** {@code KIT} for a raid kit, {@code PACK} for an extraction pack. */
        public Part getPart() {
            return part;
        }

        public String getId() {
            return id;
        }

        /** Its name (its last name for a deleted one). */
        public String getName() {
            return name;
        }

        public Change getChange() {
            return change;
        }

        /** Who changed it here: the staff member or admin; "" when heard from another server. */
        public String getBy() {
            return by;
        }

        /** The change was made on another server and read here. */
        public boolean isHeard() {
            return heard;
        }
    }

    /**
     * The raid kit settings changed (since {@code BspRaidKits.VERSION} 2): the network's base slots were set or put back to the config,
     * here or on another server ({@link #isHeard}). Read them with {@code BspRaidKits.settings}.
     */
    public static final class SettingsChanged extends Event {
        private final MinecraftServer server;
        private final String by;
        private final boolean heard;

        public SettingsChanged(MinecraftServer server, String by, boolean heard) {
            this.server = server;
            this.by = by == null ? "" : by;
            this.heard = heard;
        }

        public MinecraftServer getServer() {
            return server;
        }

        public String getBy() {
            return by;
        }

        public boolean isHeard() {
            return heard;
        }
    }
}
