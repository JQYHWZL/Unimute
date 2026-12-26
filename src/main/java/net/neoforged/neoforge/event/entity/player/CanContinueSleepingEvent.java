// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/player/CanContinueSleepingEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity.player;

import java.util.Optional;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
public class CanContinueSleepingEvent extends LivingEvent {
    
    protected final net.minecraft.class_1657.class_1658 problem;
    protected boolean mayContinueSleeping;

    public CanContinueSleepingEvent(net.minecraft.class_1309 entity,  net.minecraft.class_1657.class_1658 problem) {
        super(entity);
        this.problem = problem;
        this.mayContinueSleeping = (problem == null);
    }

    
    Optional<net.minecraft.class_2338> getSleepingPos() {
        return this.getEntity().method_18398();
    }

    
    
    public net.minecraft.class_1657.class_1658 getProblem() {
        return this.problem;
    }

    
    public boolean mayContinueSleeping() {
        return this.mayContinueSleeping;
    }

    
    public void setContinueSleeping(boolean sleeping) {
        this.mayContinueSleeping = sleeping;
    }
}
