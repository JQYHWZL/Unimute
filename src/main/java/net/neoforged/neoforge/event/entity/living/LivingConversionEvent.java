// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/living/LivingConversionEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity.living;

import java.util.function.Consumer;
import net.neoforged.bus.api.ICancellableEvent;
public abstract class LivingConversionEvent extends LivingEvent {
    public LivingConversionEvent(net.minecraft.class_1309 entity) {
        super(entity);
    }

    
    public static class Pre extends LivingConversionEvent implements ICancellableEvent {
        private final net.minecraft.class_1299<? extends net.minecraft.class_1309> outcome;
        private final Consumer<Integer> timer;

        public Pre(net.minecraft.class_1309 entity, net.minecraft.class_1299<? extends net.minecraft.class_1309> outcome, Consumer<Integer> timer) {
            super(entity);
            this.outcome = outcome;
            this.timer = timer;
        }

        
        public net.minecraft.class_1299<? extends net.minecraft.class_1309> getOutcome() {
            return outcome;
        }

        
        public void setConversionTimer(int ticks) {
            timer.accept(ticks);
        }
    }

    
    public static class Post extends LivingConversionEvent {
        private final net.minecraft.class_1309 outcome;

        public Post(net.minecraft.class_1309 entity, net.minecraft.class_1309 outcome) {
            super(entity);
            this.outcome = outcome;
        }

        
        public net.minecraft.class_1309 getOutcome() {
            return outcome;
        }
    }
}
