// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/living/LivingShieldBlockEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity.living;

import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
public class LivingShieldBlockEvent extends LivingEvent implements ICancellableEvent {
    private final DamageContainer container;
    private float dmgBlocked;
    private float shieldDamage = -1;
    private final boolean originalBlocked;
    private boolean newBlocked;

    public LivingShieldBlockEvent(net.minecraft.class_1309 blocker, DamageContainer container, boolean originalBlockedState) {
        super(blocker);
        this.container = container;
        this.dmgBlocked = container.getNewDamage();
        this.originalBlocked = originalBlockedState;
        this.newBlocked = originalBlockedState;
        this.shieldDamage = container.getNewDamage();
    }

    public DamageContainer getDamageContainer() {
        return this.container;
    }

    
    public net.minecraft.class_1282 getDamageSource() {
        return this.getDamageContainer().getSource();
    }

    
    public float getOriginalBlockedDamage() {
        return this.getDamageContainer().getNewDamage();
    }

    
    public float getBlockedDamage() {
        return Math.min(this.dmgBlocked, container.getNewDamage());
    }

    
    public float shieldDamage() {
        if (newBlocked)
            return shieldDamage >= 0 ? shieldDamage : getBlockedDamage();
        return 0;
    }

    
    public void setBlockedDamage(float blocked) {
        this.dmgBlocked = net.minecraft.class_3532.method_15363(blocked, 0, this.getOriginalBlockedDamage());
    }

    
    public void setShieldDamage(float damage) {
        this.shieldDamage = damage;
    }

    
    public boolean getOriginalBlock() {
        return originalBlocked;
    }

    
    public boolean getBlocked() {
        return newBlocked;
    }

    
    public void setBlocked(boolean isBlocked) {
        this.newBlocked = isBlocked;
    }
}
