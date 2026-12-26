// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/living/LivingBreatheEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity.living;

import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.NeoForge;
public class LivingBreatheEvent extends LivingEvent {
    private boolean canBreathe;
    private int consumeAirAmount;
    private int refillAirAmount;

    public LivingBreatheEvent(net.minecraft.class_1309 entity, boolean canBreathe, int consumeAirAmount, int refillAirAmount) {
        super(entity);
        this.canBreathe = canBreathe;
        this.consumeAirAmount = Math.max(consumeAirAmount, 0);
        this.refillAirAmount = Math.max(refillAirAmount, 0);
    }

    
    public boolean canBreathe() {
        return canBreathe;
    }

    
    public void setCanBreathe(boolean canBreathe) {
        this.canBreathe = canBreathe;
    }

    
    public int getConsumeAirAmount() {
        return consumeAirAmount;
    }

    
    public void setConsumeAirAmount(int consumeAirAmount) {
        this.consumeAirAmount = Math.max(consumeAirAmount, 0);
    }

    
    public int getRefillAirAmount() {
        return refillAirAmount;
    }

    
    public void setRefillAirAmount(int refillAirAmount) {
        this.refillAirAmount = Math.max(refillAirAmount, 0);
    }
}
