// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/client/event/RegisterClientTooltipComponentFactoriesEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.client.event;

import java.util.Map;
import java.util.function.Function;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.fml.LogicalSide;
import net.neoforged.fml.event.IModBusEvent;
public class RegisterClientTooltipComponentFactoriesEvent extends Event implements IModBusEvent {
    private final Map<Class<? extends net.minecraft.class_5632>, Function<net.minecraft.class_5632, net.minecraft.class_5684>> factories;

    
    public RegisterClientTooltipComponentFactoriesEvent(Map<Class<? extends net.minecraft.class_5632>, Function<net.minecraft.class_5632, net.minecraft.class_5684>> factories) {
        this.factories = factories;
    }

    
    @SuppressWarnings("unchecked")
    public <T extends net.minecraft.class_5632> void register(Class<T> type, Function<? super T, ? extends net.minecraft.class_5684> factory) {
        factories.put(type, (Function<net.minecraft.class_5632, net.minecraft.class_5684>) factory);
    }
}
