// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/living/LivingEntityUseItemEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity.living;

import net.neoforged.bus.api.ICancellableEvent;
public class LivingEntityUseItemEvent extends LivingEvent {
    private final net.minecraft.class_1799 item;
    private final net.minecraft.class_1268 hand;
    private int duration;

    private LivingEntityUseItemEvent(net.minecraft.class_1309 entity, net.minecraft.class_1799 item, int duration) {
        this(entity, item, entity.getUsedItemHand(), duration);
    }

    private LivingEntityUseItemEvent(net.minecraft.class_1309 entity, net.minecraft.class_1799 item, net.minecraft.class_1268 hand, int duration) {
        super(entity);
        this.item = item;
        this.hand = hand;
        this.setDuration(duration);
    }

    public net.minecraft.class_1799 getItem() {
        return item;
    }

    public int getDuration() {
        return duration;
    }

    public void setDuration(int duration) {
        this.duration = duration;
    }

    
    public net.minecraft.class_1268 getHand() {
        return hand;
    }

    
    public static class Start extends LivingEntityUseItemEvent implements ICancellableEvent {
        
        @Deprecated(since = "1.21.5", forRemoval = true)
        public Start(net.minecraft.class_1309 entity, net.minecraft.class_1799 item, int duration) {
            super(entity, item, entity.getItemInHand(net.minecraft.class_1268.MAIN_HAND) == item ? net.minecraft.class_1268.MAIN_HAND : net.minecraft.class_1268.OFF_HAND, duration);
        }

        public Start(net.minecraft.class_1309 entity, net.minecraft.class_1799 item, net.minecraft.class_1268 hand, int duration) {
            super(entity, item, hand, duration);
        }
    }

    
    public static class Tick extends LivingEntityUseItemEvent implements ICancellableEvent {
        public Tick(net.minecraft.class_1309 entity, net.minecraft.class_1799 item, int duration) {
            super(entity, item, duration);
        }
    }

    
    public static class Stop extends LivingEntityUseItemEvent implements ICancellableEvent {
        public Stop(net.minecraft.class_1309 entity, net.minecraft.class_1799 item, int duration) {
            super(entity, item, duration);
        }
    }

    
    public static class Finish extends LivingEntityUseItemEvent {
        private net.minecraft.class_1799 result;

        public Finish(net.minecraft.class_1309 entity, net.minecraft.class_1799 item, int duration, net.minecraft.class_1799 result) {
            super(entity, item, duration);
            this.setResultStack(result);
        }

        public net.minecraft.class_1799 getResultStack() {
            return result;
        }

        public void setResultStack(net.minecraft.class_1799 result) {
            this.result = result;
        }
    }
}
