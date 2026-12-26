// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/EntityStruckByLightningEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity;

import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.EventHooks;
public class EntityStruckByLightningEvent extends EntityEvent implements ICancellableEvent {
    private final net.minecraft.class_1538 lightning;

    public EntityStruckByLightningEvent(net.minecraft.class_1297 entity, net.minecraft.class_1538 lightning) {
        super(entity);
        this.lightning = lightning;
    }

    public net.minecraft.class_1538 getLightning() {
        return lightning;
    }
}
