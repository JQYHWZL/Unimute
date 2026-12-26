// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/living/LivingDrownEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity.living;

import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.NeoForge;
public class LivingDrownEvent extends LivingEvent implements ICancellableEvent {
    private boolean isDrowning;
    private float damageAmount;
    private int bubbleCount;

    
    public LivingDrownEvent(net.minecraft.class_1309 entity, boolean isDrowning, float damageAmount, int bubbleCount) {
        super(entity);
        this.isDrowning = isDrowning;
        this.damageAmount = damageAmount;
        this.bubbleCount = bubbleCount;
    }

    
    public LivingDrownEvent(net.minecraft.class_1309 entity) {
        this(entity, entity.getAirSupply() <= -20, 2.0F, 8);
    }

    
    public boolean isDrowning() {
        return isDrowning;
    }

    
    public void setDrowning(boolean isDrowning) {
        this.isDrowning = isDrowning;
    }

    
    public float getDamageAmount() {
        return damageAmount;
    }

    
    public void setDamageAmount(float damageAmount) {
        this.damageAmount = damageAmount;
    }

    
    public int getBubbleCount() {
        return bubbleCount;
    }

    
    public void setBubbleCount(int bubbleCount) {
        this.bubbleCount = bubbleCount;
    }

    
    @Override
    public void setCanceled(boolean cancel) {
        ICancellableEvent.super.setCanceled(cancel);
    }
}
