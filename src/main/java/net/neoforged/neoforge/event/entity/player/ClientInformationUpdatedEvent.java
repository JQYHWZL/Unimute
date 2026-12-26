// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/player/ClientInformationUpdatedEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity.player;

import net.neoforged.neoforge.common.NeoForge;
public class ClientInformationUpdatedEvent extends PlayerEvent {
    private final ClientInformation oldInformation;
    private final ClientInformation updatedInformation;

    public ClientInformationUpdatedEvent(net.minecraft.class_3222 player, ClientInformation oldInfo, ClientInformation newInfo) {
        super(player);
        this.oldInformation = oldInfo;
        this.updatedInformation = newInfo;
    }

    @Override
    public net.minecraft.class_3222 getEntity() {
        return (net.minecraft.class_3222) super.getEntity();
    }

    
    public ClientInformation getUpdatedInformation() {
        return this.updatedInformation;
    }

    
    public ClientInformation getOldInformation() {
        return this.oldInformation;
    }
}
