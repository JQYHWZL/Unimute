// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/living/LivingChangeTargetEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity.living;

import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.NeoForge;
public class LivingChangeTargetEvent extends LivingEvent implements ICancellableEvent {
    private final ILivingTargetType targetType;
    
    private final net.minecraft.class_1309 originalAboutToBeSetTarget;
    
    private net.minecraft.class_1309 newAboutToBeSetTarget;

    public LivingChangeTargetEvent(net.minecraft.class_1309 entity,  net.minecraft.class_1309 aboutToBeSetTarget, ILivingTargetType targetType) {
        super(entity);
        this.originalAboutToBeSetTarget = aboutToBeSetTarget;
        this.newAboutToBeSetTarget = aboutToBeSetTarget;
        this.targetType = targetType;
    }

    
    
    public net.minecraft.class_1309 getNewAboutToBeSetTarget() {
        return newAboutToBeSetTarget;
    }

    
    public void setNewAboutToBeSetTarget( net.minecraft.class_1309 newAboutToBeSetTarget) {
        this.newAboutToBeSetTarget = newAboutToBeSetTarget;
    }

    
    public ILivingTargetType getTargetType() {
        return targetType;
    }

    
    
    public net.minecraft.class_1309 getOriginalAboutToBeSetTarget() {
        return originalAboutToBeSetTarget;
    }

    
    public interface ILivingTargetType {

    }

    
    public enum LivingTargetType implements ILivingTargetType {
        
        MOB_TARGET,
        
        BEHAVIOR_TARGET
    }
}
