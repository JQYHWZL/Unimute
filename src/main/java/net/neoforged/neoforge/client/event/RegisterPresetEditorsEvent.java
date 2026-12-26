// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/client/event/RegisterPresetEditorsEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.client.event;

import java.util.Map;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.fml.LogicalSide;
import net.neoforged.fml.ModLoadingContext;
import net.neoforged.fml.event.IModBusEvent;
public class RegisterPresetEditorsEvent extends Event implements IModBusEvent {
    private static final Logger LOGGER = LogManager.getLogger();

    private final Map<net.minecraft.class_5321<net.minecraft.class_7145>, net.minecraft.class_5293> editors;

    
    public RegisterPresetEditorsEvent(Map<net.minecraft.class_5321<net.minecraft.class_7145>, net.minecraft.class_5293> editors) {
        this.editors = editors;
    }

    
    public void register(net.minecraft.class_5321<net.minecraft.class_7145> key, net.minecraft.class_5293 editor) {
        net.minecraft.class_5293 old = this.editors.put(key, editor);
        if (old != null) {
            LOGGER.debug("net.minecraft.class_5293 {} overridden by mod {}", key.location(), ModLoadingContext.get().getActiveNamespace());
        }
    }
}
