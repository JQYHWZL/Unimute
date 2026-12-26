// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/client/event/TextureAtlasStitchedEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.client.event;

import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.fml.LogicalSide;
import net.neoforged.fml.event.IModBusEvent;
public class TextureAtlasStitchedEvent extends Event implements IModBusEvent {
    private final net.minecraft.class_1059 atlas;

    
    public TextureAtlasStitchedEvent(net.minecraft.class_1059 atlas) {
        this.atlas = atlas;
    }

    
    public net.minecraft.class_1059 getAtlas() {
        return atlas;
    }
}
