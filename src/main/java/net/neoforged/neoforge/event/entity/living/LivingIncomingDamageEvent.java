// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/living/LivingIncomingDamageEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity.living;

import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.common.damagesource.IReductionFunction;
public class LivingIncomingDamageEvent extends LivingEvent implements ICancellableEvent {
    private final DamageContainer container;

    public LivingIncomingDamageEvent(net.minecraft.class_1309 entity, DamageContainer container) {
        super(entity);
        this.container = container;
    }

    
    public DamageContainer getContainer() {
        return this.container;
    }

    
    public net.minecraft.class_1282 getSource() {
        return this.container.getSource();
    }

    
    public float getAmount() {
        return this.container.getNewDamage();
    }

    
    public float getOriginalAmount() {
        return this.container.getOriginalDamage();
    }

    
    public void setAmount(float newDamage) {
        this.container.setNewDamage(newDamage);
    }

    
    public void addReductionModifier(DamageContainer.Reduction type, IReductionFunction reductionFunc) {
        this.container.addModifier(type, reductionFunc);
    }

    
    public void setInvulnerabilityTicks(int ticks) {
        this.container.setPostAttackInvulnerabilityTicks(ticks);
    }
}
