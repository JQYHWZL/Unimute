// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/server/ServerStartingEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.server;

public class ServerStartingEvent extends ServerLifecycleEvent {
    public ServerStartingEvent(final net.minecraft.server.MinecraftServer server) {
        super(server);
    }
}
