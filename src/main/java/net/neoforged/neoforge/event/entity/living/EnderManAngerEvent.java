// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/living/EnderManAngerEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity.living;

import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.common.extensions.IItemExtension;
public class EnderManAngerEvent extends LivingEvent implements ICancellableEvent {
    private final net.minecraft.class_1657 player;

    public EnderManAngerEvent(net.minecraft.class_1560 enderman, net.minecraft.class_1657 player) {
        super(enderman);
        this.player = player;
    }

    
    public net.minecraft.class_1657 getPlayer() {
        return player;
    }

    @Override
    public net.minecraft.class_1560 getEntity() {
        return (net.minecraft.class_1560) super.getEntity();
    }
}
