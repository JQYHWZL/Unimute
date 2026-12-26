// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/player/ClientInformationUpdatedEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity.player;

import net.neoforged.neoforge.common.NeoForge;
public class ClientInformationUpdatedEvent extends PlayerEvent {
    private final net.minecraft.class_8791 oldInformation;
    private final net.minecraft.class_8791 updatedInformation;

    public ClientInformationUpdatedEvent(net.minecraft.class_3222 player, net.minecraft.class_8791 oldInfo, net.minecraft.class_8791 newInfo) {
        super(player);
        this.oldInformation = oldInfo;
        this.updatedInformation = newInfo;
    }

    @Override
    public net.minecraft.class_3222 getEntity() {
        return (net.minecraft.class_3222) super.getEntity();
    }

    
    public net.minecraft.class_8791 getUpdatedInformation() {
        return this.updatedInformation;
    }

    
    public net.minecraft.class_8791 getOldInformation() {
        return this.oldInformation;
    }
}
