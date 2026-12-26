// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/player/PlayerHeartTypeEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity.player;

public class PlayerHeartTypeEvent extends PlayerEvent {
    private final net.minecraft.class_329.class_6411 originalType;
    private net.minecraft.class_329.class_6411 type;

    public PlayerHeartTypeEvent(net.minecraft.class_1657 player, net.minecraft.class_329.class_6411 type) {
        super(player);
        this.type = type;
        this.originalType = type;
    }

    
    public net.minecraft.class_329.class_6411 getOriginalType() {
        return originalType;
    }

    
    public net.minecraft.class_329.class_6411 getType() {
        return type;
    }

    
    public void setType(net.minecraft.class_329.class_6411 type) {
        this.type = type;
    }
}
