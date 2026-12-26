// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/tick/EntityTickEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.tick;

import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.event.entity.EntityEvent;
public abstract class EntityTickEvent extends EntityEvent {
    protected EntityTickEvent(net.minecraft.class_1297 entity) {
        super(entity);
    }

    
    public static class Pre extends EntityTickEvent implements ICancellableEvent {
        public Pre(net.minecraft.class_1297 entity) {
            super(entity);
        }
    }

    
    public static class Post extends EntityTickEvent {
        public Post(net.minecraft.class_1297 entity) {
            super(entity);
        }
    }
}
