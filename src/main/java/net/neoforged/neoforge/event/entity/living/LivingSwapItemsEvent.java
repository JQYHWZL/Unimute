// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/living/LivingSwapItemsEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity.living;

import net.neoforged.bus.api.ICancellableEvent;
public abstract class LivingSwapItemsEvent extends LivingEvent {
    
    public LivingSwapItemsEvent(net.minecraft.class_1309 entity) {
        super(entity);
    }

    
    public static class Hands extends LivingSwapItemsEvent implements ICancellableEvent {
        private net.minecraft.class_1799 toMainHand;
        private net.minecraft.class_1799 toOffHand;

        
        public Hands(net.minecraft.class_1309 entity) {
            super(entity);
            this.toMainHand = entity.method_6079(); 
            this.toOffHand = entity.method_6047(); 
        }

        
        public net.minecraft.class_1799 getItemSwappedToMainHand() {
            return toMainHand;
        }

        
        public net.minecraft.class_1799 getItemSwappedToOffHand() {
            return toOffHand;
        }

        
        public void setItemSwappedToMainHand(net.minecraft.class_1799 item) {
            this.toMainHand = item;
        }

        
        public void setItemSwappedToOffHand(net.minecraft.class_1799 item) {
            this.toOffHand = item;
        }
    }
}
