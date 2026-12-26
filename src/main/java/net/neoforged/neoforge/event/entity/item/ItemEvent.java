// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/item/ItemEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity.item;

import net.neoforged.neoforge.event.entity.EntityEvent;
public abstract class ItemEvent extends EntityEvent {
    private final net.minecraft.class_1542 itemEntity;

    
    public ItemEvent(net.minecraft.class_1542 itemEntity) {
        super(itemEntity);
        this.itemEntity = itemEntity;
    }

    
    @Override
    public net.minecraft.class_1542 getEntity() {
        return itemEntity;
    }
}
