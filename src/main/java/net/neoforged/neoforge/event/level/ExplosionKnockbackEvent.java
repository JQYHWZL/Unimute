// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/level/ExplosionKnockbackEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.level;

import java.util.List;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.common.NeoForge;
public class ExplosionKnockbackEvent extends ExplosionEvent {
    private final net.minecraft.class_1297 entity;
    private net.minecraft.class_243 knockbackVelocity;

    public ExplosionKnockbackEvent(net.minecraft.class_1937 level, net.minecraft.class_1927 explosion, net.minecraft.class_1297 entity, net.minecraft.class_243 knockbackVelocity) {
        super(level, explosion);
        this.entity = entity;
        this.knockbackVelocity = knockbackVelocity;
    }

    
    public List<net.minecraft.class_2338> getAffectedBlocks() {
        return getExplosion().method_8346();
    }

    
    public net.minecraft.class_1297 getAffectedEntity() {
        return entity;
    }

    
    public net.minecraft.class_243 getKnockbackVelocity() {
        return knockbackVelocity;
    }

    
    public void setKnockbackVelocity(net.minecraft.class_243 newKnockbackVelocity) {
        this.knockbackVelocity = newKnockbackVelocity;
    }
}
