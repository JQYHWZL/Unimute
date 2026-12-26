// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/living/LivingDeathEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity.living;

import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.NeoForge;
public class LivingDeathEvent extends LivingEvent implements ICancellableEvent {
    private final net.minecraft.class_1282 source;

    public LivingDeathEvent(net.minecraft.class_1309 entity, net.minecraft.class_1282 source) {
        super(entity);
        this.source = source;
    }

    public net.minecraft.class_1282 getSource() {
        return source;
    }
}
