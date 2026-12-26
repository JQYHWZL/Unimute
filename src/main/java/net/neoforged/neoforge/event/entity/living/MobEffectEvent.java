// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/living/MobEffectEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity.living;

import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.common.EffectCure;
import net.neoforged.neoforge.common.NeoForge;
public abstract class MobEffectEvent extends LivingEvent {
    
    protected final net.minecraft.class_1293 effectInstance;

    protected MobEffectEvent(net.minecraft.class_1309 living, net.minecraft.class_1293 effectInstance) {
        super(living);
        this.effectInstance = effectInstance;
    }

    
    public net.minecraft.class_1293 getEffectInstance() {
        return effectInstance;
    }

    
    public static class Remove extends MobEffectEvent implements ICancellableEvent {
        private final net.minecraft.class_6880<net.minecraft.class_1291> effect;
        
        private final EffectCure cure;

        
        public Remove(net.minecraft.class_1309 living, net.minecraft.class_6880<net.minecraft.class_1291> effect,  EffectCure cure) {
            super(living, living.method_6112(effect));
            this.effect = effect;
            this.cure = cure;
        }

        
        public Remove(net.minecraft.class_1309 living, net.minecraft.class_1293 effectInstance,  EffectCure cure) {
            super(living, effectInstance);
            this.effect = effectInstance.method_5579();
            this.cure = cure;
        }

        
        public net.minecraft.class_6880<net.minecraft.class_1291> getEffect() {
            return this.effect;
        }

        
        
        public EffectCure getCure() {
            return cure;
        }

        
        @Override
        
        public net.minecraft.class_1293 getEffectInstance() {
            return super.getEffectInstance();
        }
    }

    
    public static class Applicable extends MobEffectEvent {
        protected Result result = Result.DEFAULT;
        
        private final net.minecraft.class_1297 source;

        
        public Applicable(net.minecraft.class_1309 living, net.minecraft.class_1293 effectInstance,  net.minecraft.class_1297 source) {
            super(living, effectInstance);
            this.source = source;
        }

        @Override
        public net.minecraft.class_1293 getEffectInstance() {
            return super.getEffectInstance();
        }

        
        public void setResult(Result result) {
            this.result = result;
        }

        
        public Result getResult() {
            return this.result;
        }

        
        
        public net.minecraft.class_1297 getEffectSource() {
            return source;
        }

        
        @SuppressWarnings("deprecation") 
        public boolean getApplicationResult() {
            if (this.result == Result.APPLY) {
                return true;
            }
            return this.result == Result.DEFAULT && this.getEntity().method_6049(this.getEffectInstance());
        }

        public static enum Result {
            
            APPLY,

            
            DEFAULT,

            
            DO_NOT_APPLY;
        }
    }

    
    public static class Added extends MobEffectEvent {
        private final net.minecraft.class_1293 oldEffectInstance;
        private final net.minecraft.class_1297 source;

        
        public Added(net.minecraft.class_1309 living, net.minecraft.class_1293 oldEffectInstance, net.minecraft.class_1293 newEffectInstance, net.minecraft.class_1297 source) {
            super(living, newEffectInstance);
            this.oldEffectInstance = oldEffectInstance;
            this.source = source;
        }

        
        @Override
        public net.minecraft.class_1293 getEffectInstance() {
            return super.getEffectInstance();
        }

        
        
        public net.minecraft.class_1293 getOldEffectInstance() {
            return oldEffectInstance;
        }

        
        
        public net.minecraft.class_1297 getEffectSource() {
            return source;
        }
    }

    
    public static class Expired extends MobEffectEvent implements ICancellableEvent {
        
        public Expired(net.minecraft.class_1309 living, net.minecraft.class_1293 effectInstance) {
            super(living, effectInstance);
        }
    }
}
