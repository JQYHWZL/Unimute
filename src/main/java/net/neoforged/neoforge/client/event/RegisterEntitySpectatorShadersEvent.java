// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/client/event/RegisterEntitySpectatorShadersEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.client.event;

import java.util.Map;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.fml.LogicalSide;
import net.neoforged.fml.event.IModBusEvent;
public class RegisterEntitySpectatorShadersEvent extends Event implements IModBusEvent {
    private final Map<net.minecraft.class_1299<?>, net.minecraft.class_2960> shaders;

    
    public RegisterEntitySpectatorShadersEvent(Map<net.minecraft.class_1299<?>, net.minecraft.class_2960> shaders) {
        this.shaders = shaders;
    }

    
    public void register(net.minecraft.class_1299<?> entityType, net.minecraft.class_2960 shader) {
        shaders.put(entityType, shader);
    }
}
