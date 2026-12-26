// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/client/event/RegisterRenderBuffersEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.client.event;

import java.util.SequencedMap;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.fml.LogicalSide;
import net.neoforged.fml.event.IModBusEvent;
public class RegisterRenderBuffersEvent extends Event implements IModBusEvent {
    private final SequencedMap<net.minecraft.class_1921, net.minecraft.class_9799> renderBuffers;

    
    public RegisterRenderBuffersEvent(SequencedMap<net.minecraft.class_1921, net.minecraft.class_9799> renderBuffers) {
        this.renderBuffers = renderBuffers;
    }

    
    public void registerRenderBuffer(net.minecraft.class_1921 renderType) {
        registerRenderBuffer(renderType, new net.minecraft.class_9799(renderType.method_22722()));
    }

    
    public void registerRenderBuffer(net.minecraft.class_1921 renderType, net.minecraft.class_9799 renderBuffer) {
        if (renderBuffers.containsKey(renderType)) {
            throw new IllegalStateException("Duplicate attempt to register render buffer: " + renderType);
        }

        renderBuffers.put(renderType, renderBuffer);
    }
}
