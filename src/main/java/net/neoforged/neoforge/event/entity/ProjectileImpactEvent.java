// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/ProjectileImpactEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity;

import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.EventHooks;
public class ProjectileImpactEvent extends EntityEvent implements ICancellableEvent {
    private final net.minecraft.class_239 ray;
    private final net.minecraft.class_1676 projectile;

    public ProjectileImpactEvent(net.minecraft.class_1676 projectile, net.minecraft.class_239 ray) {
        super(projectile);
        this.ray = ray;
        this.projectile = projectile;
    }

    public net.minecraft.class_239 getRayTraceResult() {
        return ray;
    }

    public net.minecraft.class_1676 getProjectile() {
        return projectile;
    }
}
