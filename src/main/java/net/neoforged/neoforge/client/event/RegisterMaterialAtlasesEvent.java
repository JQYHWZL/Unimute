// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/client/event/RegisterMaterialAtlasesEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.client.event;

import java.util.Map;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.fml.LogicalSide;
import net.neoforged.fml.event.IModBusEvent;
public class RegisterMaterialAtlasesEvent extends Event implements IModBusEvent {
    private final Map<net.minecraft.class_2960, net.minecraft.class_2960> atlases;

    
    public RegisterMaterialAtlasesEvent(Map<net.minecraft.class_2960, net.minecraft.class_2960> atlases) {
        this.atlases = atlases;
    }

    
    public void register(net.minecraft.class_2960 atlasLocation, net.minecraft.class_2960 atlasInfoLocation) {
        net.minecraft.class_2960 oldAtlasInfoLoc = this.atlases.putIfAbsent(atlasLocation, atlasInfoLocation);
        if (oldAtlasInfoLoc != null) {
            throw new IllegalStateException(String.format(
                    "Duplicate registration of atlas: %s (old info: %s, new info: %s)",
                    atlasLocation,
                    oldAtlasInfoLoc,
                    atlasInfoLocation));
        }
    }
}
