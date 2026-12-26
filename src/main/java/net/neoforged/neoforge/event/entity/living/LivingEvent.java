// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/living/LivingEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity.living;

import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityEvent;
public abstract class LivingEvent extends EntityEvent {
    private final net.minecraft.class_1309 livingEntity;

    public LivingEvent(net.minecraft.class_1309 entity) {
        super(entity);
        livingEntity = entity;
    }

    @Override
    public net.minecraft.class_1309 getEntity() {
        return livingEntity;
    }

    
    public static class LivingJumpEvent extends LivingEvent {
        public LivingJumpEvent(net.minecraft.class_1309 e) {
            super(e);
        }
    }

    public static class LivingVisibilityEvent extends LivingEvent {
        private double visibilityModifier;
        
        private final net.minecraft.class_1297 lookingEntity;

        public LivingVisibilityEvent(net.minecraft.class_1309 livingEntity,  net.minecraft.class_1297 lookingEntity, double originalMultiplier) {
            super(livingEntity);
            this.visibilityModifier = originalMultiplier;
            this.lookingEntity = lookingEntity;
        }

        
        public void modifyVisibility(double mod) {
            visibilityModifier *= mod;
        }

        
        public double getVisibilityModifier() {
            return visibilityModifier;
        }

        
        
        public net.minecraft.class_1297 getLookingEntity() {
            return lookingEntity;
        }
    }
}
