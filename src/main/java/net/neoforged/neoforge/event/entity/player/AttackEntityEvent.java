// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/player/AttackEntityEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity.player;

import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.common.NeoForge;
public class AttackEntityEvent extends PlayerEvent implements ICancellableEvent {
    private final net.minecraft.class_1297 target;

    public AttackEntityEvent(net.minecraft.class_1657 player, net.minecraft.class_1297 target) {
        super(player);
        this.target = target;
    }

    public net.minecraft.class_1297 getTarget() {
        return target;
    }
}
