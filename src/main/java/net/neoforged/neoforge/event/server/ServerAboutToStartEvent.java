// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/server/ServerAboutToStartEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.server;

public class ServerAboutToStartEvent extends ServerLifecycleEvent {
    public ServerAboutToStartEvent(net.minecraft.server.MinecraftServer server) {
        super(server);
    }
}
