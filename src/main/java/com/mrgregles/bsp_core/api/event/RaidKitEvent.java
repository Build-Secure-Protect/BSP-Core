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

    /** The player bought this kit or pack; it waits for their next raid. */
    public static class Bought extends RaidKitEvent {
        public Bought(MinecraftServer server, UUID player, Part part, String id, String name) {
            super(server, player, part, id, name);
        }
    }

    /** The player cancelled this waiting kit or pack and was paid back. */
    public static class Cancelled extends RaidKitEvent {
        public Cancelled(MinecraftServer server, UUID player, Part part, String id, String name) {
            super(server, player, part, id, name);
        }
    }
}
