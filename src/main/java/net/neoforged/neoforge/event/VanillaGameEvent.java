// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/VanillaGameEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event;

import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.common.NeoForge;
public class VanillaGameEvent extends Event implements ICancellableEvent {
    private final net.minecraft.class_1937 level;
    private final net.minecraft.class_6880<net.minecraft.class_5712> vanillaEvent;
    private final net.minecraft.class_243 position;
    private final net.minecraft.class_5712.class_7397 context;

    public VanillaGameEvent(net.minecraft.class_1937 level, net.minecraft.class_6880<net.minecraft.class_5712> vanillaEvent, net.minecraft.class_243 position, net.minecraft.class_5712.class_7397 context) {
        this.level = level;
        this.vanillaEvent = vanillaEvent;
        this.position = position;
        this.context = context;
    }

    
    public net.minecraft.class_1937 getLevel() {
        return level;
    }

    
    
    public net.minecraft.class_1297 getCause() {
        return context.comp_713();
    }

    
    public net.minecraft.class_6880<net.minecraft.class_5712> getVanillaEvent() {
        return vanillaEvent;
    }

    
    public net.minecraft.class_243 getEventPosition() {
        return position;
    }

    
    public net.minecraft.class_5712.class_7397 getContext() {
        return context;
    }
}
