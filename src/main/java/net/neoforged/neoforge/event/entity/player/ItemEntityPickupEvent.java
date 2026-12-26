// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/player/ItemEntityPickupEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity.player;

import net.neoforged.bus.api.Event;
import net.neoforged.neoforge.common.util.TriState;
public abstract class ItemEntityPickupEvent extends Event {
    private final net.minecraft.class_1657 player;
    private final net.minecraft.class_1542 item;

    public ItemEntityPickupEvent(net.minecraft.class_1657 player, net.minecraft.class_1542 item) {
        this.player = player;
        this.item = item;
    }

    
    public net.minecraft.class_1657 getPlayer() {
        return this.player;
    }

    
    public net.minecraft.class_1542 getItemEntity() {
        return item;
    }

    
    public static class Pre extends ItemEntityPickupEvent {
        private TriState canPickup = TriState.DEFAULT;

        public Pre(net.minecraft.class_1657 player, net.minecraft.class_1542 item) {
            super(player, item);
        }

        
        public void setCanPickup(TriState state) {
            this.canPickup = state;
        }

        
        public TriState canPickup() {
            return this.canPickup;
        }
    }

    
    public static class Post extends ItemEntityPickupEvent {
        private final net.minecraft.class_1799 originalStack;

        public Post(net.minecraft.class_1657 player, net.minecraft.class_1542 item, net.minecraft.class_1799 originalStack) {
            super(player, item);
            this.originalStack = originalStack;
        }

        
        public net.minecraft.class_1799 getOriginalStack() {
            return this.originalStack.method_7972();
        }

        
        public net.minecraft.class_1799 getCurrentStack() {
            return this.getItemEntity().method_6983();
        }
    }
}
