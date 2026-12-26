// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/living/AnimalTameEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity.living;

import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.EventHooks;
public class AnimalTameEvent extends LivingEvent implements ICancellableEvent {
    private final net.minecraft.class_1429 animal;
    private final net.minecraft.class_1657 tamer;

    public AnimalTameEvent(net.minecraft.class_1429 animal, net.minecraft.class_1657 tamer) {
        super(animal);
        this.animal = animal;
        this.tamer = tamer;
    }

    public net.minecraft.class_1429 getAnimal() {
        return animal;
    }

    public net.minecraft.class_1657 getTamer() {
        return tamer;
    }
}
