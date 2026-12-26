// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/client/event/sound/SoundEngineLoadEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.client.event.sound;

import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.fml.LogicalSide;
import net.neoforged.fml.event.IModBusEvent;
public class SoundEngineLoadEvent extends SoundEvent implements IModBusEvent {
    
    public SoundEngineLoadEvent(net.minecraft.class_1140 manager) {
        super(manager);
    }
}
