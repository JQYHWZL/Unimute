// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/client/event/RegisterMenuScreensEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.client.event;

import java.util.Map;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.event.IModBusEvent;
public class RegisterMenuScreensEvent extends Event implements IModBusEvent {
    private final Map<net.minecraft.class_3917<?>, net.minecraft.class_3929.class_3930<?, ?>> registeredScreens;

    
    public RegisterMenuScreensEvent(Map<net.minecraft.class_3917<?>, net.minecraft.class_3929.class_3930<?, ?>> registeredScreens) {
        this.registeredScreens = registeredScreens;
    }

    public <M extends net.minecraft.class_1703, U extends net.minecraft.class_437 & net.minecraft.class_3936<M>> void register(
            net.minecraft.class_3917<? extends M> menuType, net.minecraft.class_3929.class_3930<M, U> screenConstructor) {
        if (registeredScreens.containsKey(menuType)) {
            throw new IllegalStateException("Duplicate attempt to register screen: " + net.minecraft.class_7923.field_41187.method_10221(menuType));
        }
        registeredScreens.put(menuType, screenConstructor);
    }
}
