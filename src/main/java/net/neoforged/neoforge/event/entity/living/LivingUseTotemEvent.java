// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/living/LivingUseTotemEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity.living;

import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.fml.LogicalSide;
import net.neoforged.neoforge.common.NeoForge;
public class LivingUseTotemEvent extends LivingEvent implements ICancellableEvent {
    private final net.minecraft.class_1282 source;
    private final net.minecraft.class_1799 totem;
    private final net.minecraft.class_1268 hand;

    public LivingUseTotemEvent(net.minecraft.class_1309 entity, net.minecraft.class_1282 source, net.minecraft.class_1799 totem, net.minecraft.class_1268 hand) {
        super(entity);
        this.source = source;
        this.totem = totem;
        this.hand = hand;
    }

    
    public net.minecraft.class_1282 getSource() {
        return source;
    }

    
    public net.minecraft.class_1799 getTotem() {
        return totem;
    }

    
    public net.minecraft.class_1268 getHandHolding() {
        return hand;
    }
}
