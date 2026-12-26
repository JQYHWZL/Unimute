// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/brewing/RegisterBrewingRecipesEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.brewing;

import net.neoforged.bus.api.Event;
public class RegisterBrewingRecipesEvent extends Event {
    private final net.minecraft.class_1845.class_9665 builder;
    private final net.minecraft.class_5455 registryAccess;

    
    public RegisterBrewingRecipesEvent(net.minecraft.class_1845.class_9665 builder, net.minecraft.class_5455 registryAccess) {
        this.builder = builder;
        this.registryAccess = registryAccess;
    }

    public net.minecraft.class_1845.class_9665 getBuilder() {
        return builder;
    }

    public net.minecraft.class_5455 getRegistryAccess() {
        return registryAccess;
    }
}
