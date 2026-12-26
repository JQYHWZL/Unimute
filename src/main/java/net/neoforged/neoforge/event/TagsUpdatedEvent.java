// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/TagsUpdatedEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event;

import net.neoforged.bus.api.Event;
public class TagsUpdatedEvent extends Event {
    private final net.minecraft.class_5455 registryAccess;
    private final UpdateCause updateCause;
    private final boolean integratedServer;

    public TagsUpdatedEvent(net.minecraft.class_5455 registryAccess, boolean fromClientPacket, boolean isIntegratedServerConnection) {
        this.registryAccess = registryAccess;
        this.updateCause = fromClientPacket ? UpdateCause.CLIENT_PACKET_RECEIVED : UpdateCause.SERVER_DATA_LOAD;
        this.integratedServer = isIntegratedServerConnection;
    }

    
    public net.minecraft.class_5455 getRegistryAccess() {
        return registryAccess;
    }

    
    public UpdateCause getUpdateCause() {
        return updateCause;
    }

    
    public boolean shouldUpdateStaticData() {
        return updateCause == UpdateCause.SERVER_DATA_LOAD || !integratedServer;
    }

    
    public enum UpdateCause {
        
        SERVER_DATA_LOAD,
        
        CLIENT_PACKET_RECEIVED
    }
}
