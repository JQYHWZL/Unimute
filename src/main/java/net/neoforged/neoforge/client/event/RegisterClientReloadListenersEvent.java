// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/client/event/RegisterClientReloadListenersEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.client.event;

import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.fml.LogicalSide;
import net.neoforged.fml.event.IModBusEvent;
public class RegisterClientReloadListenersEvent extends Event implements IModBusEvent {
    private final net.minecraft.class_3304 resourceManager;

    
    public RegisterClientReloadListenersEvent(net.minecraft.class_3304 resourceManager) {
        this.resourceManager = resourceManager;
    }

    
    public void registerReloadListener(net.minecraft.class_3302 reloadListener) {
        resourceManager.method_14477(reloadListener);
    }
}
