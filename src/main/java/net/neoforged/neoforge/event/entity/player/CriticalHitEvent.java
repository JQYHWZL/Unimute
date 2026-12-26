// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/player/CriticalHitEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity.player;

import net.neoforged.neoforge.common.CommonHooks;
public class CriticalHitEvent extends PlayerEvent {
    private final net.minecraft.class_1297 target;
    private final float vanillaDmgMultiplier;
    private final boolean isVanillaCritical;

    private float dmgMultiplier;
    private boolean isCriticalHit;
    private boolean disableSweep = true;

    
    public CriticalHitEvent(net.minecraft.class_1657 player, net.minecraft.class_1297 target, float dmgMultiplier, boolean isCriticalHit) {
        super(player);
        this.target = target;
        this.dmgMultiplier = this.vanillaDmgMultiplier = dmgMultiplier;
        this.isCriticalHit = this.isVanillaCritical = isCriticalHit;
    }

    
    public net.minecraft.class_1297 getTarget() {
        return this.target;
    }

    
    public float getDamageMultiplier() {
        return this.dmgMultiplier;
    }

    
    public void setDamageMultiplier(float dmgMultiplier) {
        if (dmgMultiplier < 0) {
            throw new UnsupportedOperationException("Attempted to set a negative damage multiplier: " + dmgMultiplier);
        }
        this.dmgMultiplier = dmgMultiplier;
    }

    
    public boolean isCriticalHit() {
        return this.isCriticalHit;
    }

    
    public void setCriticalHit(boolean isCriticalHit) {
        this.isCriticalHit = isCriticalHit;
    }

    
    public float getVanillaMultiplier() {
        return this.vanillaDmgMultiplier;
    }

    
    public boolean isVanillaCritical() {
        return this.isVanillaCritical;
    }

    
    public void setDisableSweep(boolean disableSweep) {
        this.disableSweep = disableSweep;
    }

    
    public boolean disableSweep() {
        return disableSweep;
    }
}
