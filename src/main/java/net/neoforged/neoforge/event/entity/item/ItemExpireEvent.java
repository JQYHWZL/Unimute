// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/item/ItemExpireEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity.item;

public class ItemExpireEvent extends ItemEvent {
    private int extraLife = 0;

    
    public ItemExpireEvent(net.minecraft.class_1542 itemEntity) {
        super(itemEntity);
    }

    
    public int getExtraLife() {
        return extraLife;
    }

    
    public void setExtraLife(int extraLife) {
        this.extraLife = extraLife;
    }

    
    public void addExtraLife(int extraLife) {
        this.extraLife += extraLife;
    }
}
