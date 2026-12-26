// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/living/LivingDestroyBlockEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity.living;

import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.common.NeoForge;
public class LivingDestroyBlockEvent extends LivingEvent implements ICancellableEvent {
    private final net.minecraft.class_2338 pos;
    private final net.minecraft.class_2680 state;

    public LivingDestroyBlockEvent(net.minecraft.class_1309 entity, net.minecraft.class_2338 pos, net.minecraft.class_2680 state) {
        super(entity);
        this.pos = pos;
        this.state = state;
    }

    public net.minecraft.class_2680 getState() {
        return state;
    }

    public net.minecraft.class_2338 getPos() {
        return pos;
    }
}
