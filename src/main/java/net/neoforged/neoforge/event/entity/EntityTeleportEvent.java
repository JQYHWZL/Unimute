// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/EntityTeleportEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity;

import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.fml.LogicalSide;
import net.neoforged.neoforge.common.NeoForge;
public class EntityTeleportEvent extends EntityEvent implements ICancellableEvent {
    protected double targetX;
    protected double targetY;
    protected double targetZ;

    public EntityTeleportEvent(net.minecraft.class_1297 entity, double targetX, double targetY, double targetZ) {
        super(entity);
        this.targetX = targetX;
        this.targetY = targetY;
        this.targetZ = targetZ;
    }

    public double getTargetX() {
        return targetX;
    }

    public void setTargetX(double targetX) {
        this.targetX = targetX;
    }

    public double getTargetY() {
        return targetY;
    }

    public void setTargetY(double targetY) {
        this.targetY = targetY;
    }

    public double getTargetZ() {
        return targetZ;
    }

    public void setTargetZ(double targetZ) {
        this.targetZ = targetZ;
    }

    public net.minecraft.class_243 getTarget() {
        return new net.minecraft.class_243(this.targetX, this.targetY, this.targetZ);
    }

    public double getPrevX() {
        return getEntity().method_23317();
    }

    public double getPrevY() {
        return getEntity().method_23318();
    }

    public double getPrevZ() {
        return getEntity().method_23321();
    }

    public net.minecraft.class_243 getPrev() {
        return getEntity().method_19538();
    }

    
    public static class TeleportCommand extends EntityTeleportEvent implements ICancellableEvent {
        public TeleportCommand(net.minecraft.class_1297 entity, double targetX, double targetY, double targetZ) {
            super(entity, targetX, targetY, targetZ);
        }
    }

    
    public static class SpreadPlayersCommand extends EntityTeleportEvent implements ICancellableEvent {
        public SpreadPlayersCommand(net.minecraft.class_1297 entity, double targetX, double targetY, double targetZ) {
            super(entity, targetX, targetY, targetZ);
        }
    }

    
    public static class EnderEntity extends EntityTeleportEvent implements ICancellableEvent {
        private final net.minecraft.class_1309 entityLiving;

        public EnderEntity(net.minecraft.class_1309 entity, double targetX, double targetY, double targetZ) {
            super(entity, targetX, targetY, targetZ);
            this.entityLiving = entity;
        }

        public net.minecraft.class_1309 getEntityLiving() {
            return entityLiving;
        }
    }

    
    public static class EnderPearl extends EntityTeleportEvent implements ICancellableEvent {
        private final net.minecraft.class_3222 player;
        private final net.minecraft.class_1684 pearlEntity;
        private float attackDamage;
        private final net.minecraft.class_239 hitResult;

        
        public EnderPearl(net.minecraft.class_3222 entity, double targetX, double targetY, double targetZ, net.minecraft.class_1684 pearlEntity, float attackDamage, net.minecraft.class_239 hitResult) {
            super(entity, targetX, targetY, targetZ);
            this.pearlEntity = pearlEntity;
            this.player = entity;
            this.attackDamage = attackDamage;
            this.hitResult = hitResult;
        }

        public net.minecraft.class_1684 getPearlEntity() {
            return pearlEntity;
        }

        public net.minecraft.class_3222 getPlayer() {
            return player;
        }

        
        public net.minecraft.class_239 getHitResult() {
            return this.hitResult;
        }

        public float getAttackDamage() {
            return attackDamage;
        }

        public void setAttackDamage(float attackDamage) {
            this.attackDamage = attackDamage;
        }
    }

    
    public static class ChorusFruit extends EntityTeleportEvent implements ICancellableEvent {
        private final net.minecraft.class_1309 entityLiving;

        public ChorusFruit(net.minecraft.class_1309 entity, double targetX, double targetY, double targetZ) {
            super(entity, targetX, targetY, targetZ);
            this.entityLiving = entity;
        }

        public net.minecraft.class_1309 getEntityLiving() {
            return entityLiving;
        }
    }
}
