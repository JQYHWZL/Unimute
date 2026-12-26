// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/living/LivingDamageEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity.living;

import java.util.AbstractMap;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.stream.Collectors;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
public abstract class LivingDamageEvent extends LivingEvent {
    private LivingDamageEvent(net.minecraft.class_1309 entity) {
        super(entity);
    }

    
    public static class Pre extends LivingDamageEvent {
        private final DamageContainer container;

        public Pre(net.minecraft.class_1309 entity, DamageContainer container) {
            super(entity);
            this.container = container;
        }

        
        public DamageContainer getContainer() {
            return container;
        }

        
        public net.minecraft.class_1282 getSource() {
            return container.getSource();
        }

        
        public float getNewDamage() {
            return container.getNewDamage();
        }

        
        public float getOriginalDamage() {
            return container.getOriginalDamage();
        }

        
        public void setNewDamage(float newDamage) {
            container.setNewDamage(newDamage);
        }
    }

    
    public static class Post extends LivingDamageEvent {
        private final float originalDamage;
        private final net.minecraft.class_1282 source;
        private final float newDamage;
        private final float blockedDamage;
        private final float shieldDamage;
        private final int postAttackInvulnerabilityTicks;
        private final EnumMap<DamageContainer.Reduction, Float> reductions;

        public Post(net.minecraft.class_1309 entity, DamageContainer container) {
            super(entity);
            this.originalDamage = container.getOriginalDamage();
            this.source = container.getSource();
            this.newDamage = container.getNewDamage();
            this.blockedDamage = container.getBlockedDamage();
            this.shieldDamage = container.getShieldDamage();
            this.postAttackInvulnerabilityTicks = container.getPostAttackInvulnerabilityTicks();
            this.reductions = new EnumMap<DamageContainer.Reduction, Float>(Arrays.stream(DamageContainer.Reduction.values())
                    .map(type -> new AbstractMap.SimpleEntry<>(type, container.getReduction(type)))
                    .collect(Collectors.toMap(AbstractMap.SimpleEntry::getKey, AbstractMap.SimpleEntry::getValue)));
        }

        
        public float getOriginalDamage() {
            return originalDamage;
        }

        
        public net.minecraft.class_1282 getSource() {
            return source;
        }

        
        public float getNewDamage() {
            return newDamage;
        }

        
        public float getBlockedDamage() {
            return blockedDamage;
        }

        
        public float getShieldDamage() {
            return shieldDamage;
        }

        
        public int getPostAttackInvulnerabilityTicks() {
            return postAttackInvulnerabilityTicks;
        }

        
        public float getReduction(DamageContainer.Reduction reduction) {
            return reductions.getOrDefault(reduction, 0f);
        }
    }
}
