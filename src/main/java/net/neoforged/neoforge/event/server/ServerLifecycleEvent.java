// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/server/ServerLifecycleEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.server;

import net.neoforged.bus.api.Event;
public abstract class ServerLifecycleEvent extends Event {
    protected final net.minecraft.server.MinecraftServer server;

    public ServerLifecycleEvent(net.minecraft.server.MinecraftServer server) {
        this.server = server;
    }

    public net.minecraft.server.MinecraftServer getServer() {
        return server;
    }
}
