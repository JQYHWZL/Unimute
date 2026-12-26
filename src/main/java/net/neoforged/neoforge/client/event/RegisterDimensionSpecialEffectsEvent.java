// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/client/event/RegisterDimensionSpecialEffectsEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.client.event;

import java.util.Map;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.fml.LogicalSide;
import net.neoforged.fml.event.IModBusEvent;
public class RegisterDimensionSpecialEffectsEvent extends Event implements IModBusEvent {
    private final Map<net.minecraft.class_2960, net.minecraft.class_5294> effects;

    
    public RegisterDimensionSpecialEffectsEvent(Map<net.minecraft.class_2960, net.minecraft.class_5294> effects) {
        this.effects = effects;
    }

    
    public void register(net.minecraft.class_2960 dimensionType, net.minecraft.class_5294 effects) {
        this.effects.put(dimensionType, effects);
    }
}
