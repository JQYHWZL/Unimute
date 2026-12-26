// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/common/damagesource/DamageContainer.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.common.damagesource;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingShieldBlockEvent;
public class DamageContainer {
    public enum Reduction {
        
        INVULNERABILITY,
        
        ARMOR,
        
        ENCHANTMENTS,
        
        MOB_EFFECTS,
        
        ABSORPTION,
        
        INNATE_RESISTANCE
    }

    private final EnumMap<Reduction, List<IReductionFunction>> reductionFunctions = new EnumMap<>(Reduction.class);
    private final float originalDamage;
    private final net.minecraft.class_1282 source;
    private float newDamage;
    private final EnumMap<Reduction, Float> reductions = new EnumMap<>(Reduction.class);
    private float blockedDamage = 0f;
    private float shieldDamage = 0;
    private int invulnerabilityTicksAfterAttack = 20;

    public DamageContainer(net.minecraft.class_1282 source, float originalDamage) {
        this.source = source;
        this.originalDamage = originalDamage;
        this.newDamage = originalDamage;
    }

    
    public float getOriginalDamage() {
        return originalDamage;
    }

    
    public net.minecraft.class_1282 getSource() {
        return source;
    }

    
    public void setNewDamage(float damage) {
        this.newDamage = damage;
    }

    
    public float getNewDamage() {
        return newDamage;
    }

    

    public void addModifier(Reduction type, IReductionFunction reductionFunction) {
        this.reductionFunctions.computeIfAbsent(type, a -> new ArrayList<>()).add(reductionFunction);
    }

    
    public float getBlockedDamage() {
        return blockedDamage;
    }

    
    public float getShieldDamage() {
        return shieldDamage;
    }

    
    public void setPostAttackInvulnerabilityTicks(int ticks) {
        this.invulnerabilityTicksAfterAttack = ticks;
    }

    
    public int getPostAttackInvulnerabilityTicks() {
        return invulnerabilityTicksAfterAttack;
    }

    
    public float getReduction(Reduction type) {
        return reductions.getOrDefault(type, 0f);
    }


    
    public void setBlockedDamage(LivingShieldBlockEvent event) {
        if (event.getBlocked()) {
            this.blockedDamage = event.getBlockedDamage();
            this.shieldDamage = event.shieldDamage();
            this.newDamage -= this.blockedDamage;
        }
    }

    
    public void setReduction(Reduction reduction, float amount) {
        float modifiedReduction = modifyReduction(reduction, amount);
        this.reductions.put(reduction, modifiedReduction);
        this.newDamage -= modifiedReduction;
    }

    private float modifyReduction(Reduction type, float reduction) {
        for (var func : reductionFunctions.getOrDefault(type, List.of())) {
            reduction = func.modify(this, reduction);
        }
        return reduction;
    }
}
