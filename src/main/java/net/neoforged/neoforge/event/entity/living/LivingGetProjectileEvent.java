// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/living/LivingGetProjectileEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity.living;

import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ArrowLooseEvent;
public class LivingGetProjectileEvent extends LivingEvent {
    private final net.minecraft.class_1799 projectileWeaponItemStack;
    private net.minecraft.class_1799 projectileItemStack;

    public LivingGetProjectileEvent(net.minecraft.class_1309 livingEntity, net.minecraft.class_1799 projectileWeaponItemStack, net.minecraft.class_1799 ammo) {
        super(livingEntity);
        this.projectileWeaponItemStack = projectileWeaponItemStack;
        this.projectileItemStack = ammo;
    }

    
    public net.minecraft.class_1799 getProjectileWeaponItemStack() {
        return this.projectileWeaponItemStack;
    }

    
    public net.minecraft.class_1799 getProjectileItemStack() {
        return this.projectileItemStack;
    }

    
    public void setProjectileItemStack(net.minecraft.class_1799 projectileItemStack) {
        this.projectileItemStack = projectileItemStack;
    }
}
