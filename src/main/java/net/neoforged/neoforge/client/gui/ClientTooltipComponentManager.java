// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/client/gui/ClientTooltipComponentManager.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.client.gui;

import com.google.common.collect.ImmutableMap;
import java.util.HashMap;
import java.util.function.Function;
import net.neoforged.fml.ModLoader;
import net.neoforged.neoforge.client.event.RegisterClientTooltipComponentFactoriesEvent;
public final class ClientTooltipComponentManager {
    private static ImmutableMap<Class<? extends net.minecraft.class_5632>, Function<net.minecraft.class_5632, net.minecraft.class_5684>> FACTORIES;

    
    
    public static net.minecraft.class_5684 createClientTooltipComponent(net.minecraft.class_5632 component) {
        var factory = FACTORIES.get(component.getClass());
        return factory != null ? factory.apply(component) : null;
    }

    
    public static void init() {
        var factories = new HashMap<Class<? extends net.minecraft.class_5632>, Function<net.minecraft.class_5632, net.minecraft.class_5684>>();
        var event = new RegisterClientTooltipComponentFactoriesEvent(factories);
        ModLoader.postEventWrapContainerInModOrder(event);
        FACTORIES = ImmutableMap.copyOf(factories);
    }

    private ClientTooltipComponentManager() {}
}
