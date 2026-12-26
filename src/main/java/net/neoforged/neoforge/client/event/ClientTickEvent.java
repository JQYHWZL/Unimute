// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/client/event/ClientTickEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.client.event;

import net.neoforged.bus.api.Event;
public abstract class ClientTickEvent extends Event {
    
    public static class Pre extends ClientTickEvent {
        public Pre() {}
    }

    
    public static class Post extends ClientTickEvent {
        public Post() {}
    }
}
