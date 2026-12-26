// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/ServerChatEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event;

import java.util.Objects;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.fml.LogicalSide;
import net.neoforged.neoforge.common.NeoForge;
public class ServerChatEvent extends Event implements ICancellableEvent {
    private final net.minecraft.class_3222 player;
    private final String username;
    private final String rawText;
    private net.minecraft.class_2561 message;

    
    public ServerChatEvent(net.minecraft.class_3222 player, String rawText, net.minecraft.class_2561 message) {
        this.player = player;
        this.username = player.getGameProfile().getName();
        this.rawText = rawText;
        this.message = message;
    }

    
    public net.minecraft.class_3222 getPlayer() {
        return this.player;
    }

    
    public String getUsername() {
        return this.username;
    }

    
    public String getRawText() {
        return this.rawText;
    }

    
    public void setMessage(net.minecraft.class_2561 message) {
        this.message = Objects.requireNonNull(message);
    }

    
    public net.minecraft.class_2561 getMessage() {
        return this.message;
    }
}
