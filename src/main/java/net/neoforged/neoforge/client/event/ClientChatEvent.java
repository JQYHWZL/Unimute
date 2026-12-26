// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/client/event/ClientChatEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.client.event;

import com.google.common.base.Strings;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.fml.LogicalSide;
import net.neoforged.neoforge.common.NeoForge;
public class ClientChatEvent extends Event implements ICancellableEvent {
    private String message;
    private final String originalMessage;

    
    public ClientChatEvent(String message) {
        this.setMessage(message);
        this.originalMessage = Strings.nullToEmpty(message);
        this.message = this.originalMessage;
    }

    
    public String getMessage() {
        return this.message;
    }

    
    public void setMessage(String message) {
        this.message = Strings.nullToEmpty(message);
    }

    
    public String getOriginalMessage() {
        return this.originalMessage;
    }
}
