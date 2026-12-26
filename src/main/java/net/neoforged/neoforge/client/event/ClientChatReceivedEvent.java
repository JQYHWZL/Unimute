// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/client/event/ClientChatReceivedEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.client.event;

import java.util.UUID;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.fml.LogicalSide;
import net.neoforged.neoforge.common.NeoForge;
public class ClientChatReceivedEvent extends Event implements ICancellableEvent {
    private net.minecraft.class_2561 message;
    
    private final net.minecraft.class_2556.class_7602 boundChatType;
    private final UUID sender;

    
    public ClientChatReceivedEvent( net.minecraft.class_2556.class_7602 boundChatType, net.minecraft.class_2561 message, UUID sender) {
        this.boundChatType = boundChatType;
        this.message = message;
        this.sender = sender;
    }

    
    public net.minecraft.class_2561 getMessage() {
        return message;
    }

    
    public void setMessage(net.minecraft.class_2561 message) {
        this.message = message;
    }

    
    
    public net.minecraft.class_2556.class_7602 getBoundChatType() {
        return this.boundChatType;
    }

    
    public UUID getSender() {
        return this.sender;
    }

    
    public boolean isSystem() {
        return this.sender.equals(net.minecraft.class_156.field_25140);
    }

    
    public static class Player extends ClientChatReceivedEvent {
        private final net.minecraft.class_7471 playerChatMessage;

        
        public Player(net.minecraft.class_2556.class_7602 boundChatType, net.minecraft.class_2561 message, net.minecraft.class_7471 playerChatMessage, UUID sender) {
            super(boundChatType, message, sender);
            this.playerChatMessage = playerChatMessage;
        }

        
        public net.minecraft.class_7471 getPlayerChatMessage() {
            return this.playerChatMessage;
        }
    }

    
    public static class System extends ClientChatReceivedEvent {
        private final boolean overlay;

        
        public System(net.minecraft.class_2561 message, boolean overlay) {
            super(null, message, net.minecraft.class_156.field_25140);
            this.overlay = overlay;
        }

        
        public boolean isOverlay() {
            return this.overlay;
        }
    }
}
