// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/living/LivingHealEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity.living;

import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.EventHooks;
public class LivingHealEvent extends LivingEvent implements ICancellableEvent {
    private float amount;

    public LivingHealEvent(net.minecraft.class_1309 entity, float amount) {
        super(entity);
        this.setAmount(amount);
    }

    public float getAmount() {
        return amount;
    }

    public void setAmount(float amount) {
        this.amount = amount;
    }
}
