// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/client/event/ClientPauseChangeEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.client.event;

import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.fml.LogicalSide;
import net.neoforged.neoforge.common.NeoForge;
public abstract class ClientPauseChangeEvent extends Event {
    private final boolean pause;

    public ClientPauseChangeEvent(boolean pause) {
        this.pause = pause;
    }

    
    public static class Pre extends ClientPauseChangeEvent implements ICancellableEvent {
        public Pre(boolean pause) {
            super(pause);
        }
    }

    
    public static class Post extends ClientPauseChangeEvent {
        public Post(boolean pause) {
            super(pause);
        }
    }

    
    public boolean isPaused() {
        return pause;
    }
}
