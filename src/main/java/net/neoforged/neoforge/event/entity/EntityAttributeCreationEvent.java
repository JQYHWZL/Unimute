// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/EntityAttributeCreationEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity;

import java.util.Map;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.event.IModBusEvent;
public class EntityAttributeCreationEvent extends Event implements IModBusEvent {
    private final Map<net.minecraft.class_1299<? extends net.minecraft.class_1309>, net.minecraft.class_5132> map;

    public EntityAttributeCreationEvent(Map<net.minecraft.class_1299<? extends net.minecraft.class_1309>, net.minecraft.class_5132> map) {
        this.map = map;
    }

    public void put(net.minecraft.class_1299<? extends net.minecraft.class_1309> entity, net.minecraft.class_5132 map) {
        if (net.minecraft.class_5135.method_26875(entity))
            throw new IllegalStateException("Duplicate net.minecraft.class_5135 entry: " + entity);
        this.map.put(entity, map);
    }
}
