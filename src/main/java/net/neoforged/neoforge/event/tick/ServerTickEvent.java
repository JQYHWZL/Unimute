// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/tick/ServerTickEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.tick;

import java.util.function.BooleanSupplier;
import net.neoforged.bus.api.Event;
public abstract class ServerTickEvent extends Event {
    private final BooleanSupplier hasTime;
    private final net.minecraft.server.MinecraftServer server;

    protected ServerTickEvent(BooleanSupplier hasTime, net.minecraft.server.MinecraftServer server) {
        this.hasTime = hasTime;
        this.server = server;
    }

    
    public boolean hasTime() {
        return this.hasTime.getAsBoolean();
    }

    
    public net.minecraft.server.MinecraftServer getServer() {
        return server;
    }

    
    public static class Pre extends ServerTickEvent {
        public Pre(BooleanSupplier haveTime, net.minecraft.server.MinecraftServer server) {
            super(haveTime, server);
        }
    }

    
    public static class Post extends ServerTickEvent {
        public Post(BooleanSupplier haveTime, net.minecraft.server.MinecraftServer server) {
            super(haveTime, server);
        }
    }
}
