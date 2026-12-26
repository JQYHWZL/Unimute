// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/living/BabyEntitySpawnEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity.living;

import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.common.NeoForge;
public class BabyEntitySpawnEvent extends net.neoforged.bus.api.Event implements ICancellableEvent {
    private final net.minecraft.class_1308 parentA;
    private final net.minecraft.class_1308 parentB;
    private final net.minecraft.class_1657 causedByPlayer;
    private net.minecraft.class_1296 child;

    public BabyEntitySpawnEvent(net.minecraft.class_1308 parentA, net.minecraft.class_1308 parentB,  net.minecraft.class_1296 proposedChild) {

        net.minecraft.class_1657 causedByPlayer = null;
        if (parentA instanceof net.minecraft.class_1429) {
            causedByPlayer = ((net.minecraft.class_1429) parentA).getLoveCause();
        }

        if (causedByPlayer == null && parentB instanceof net.minecraft.class_1429) {
            causedByPlayer = ((net.minecraft.class_1429) parentB).getLoveCause();
        }

        this.parentA = parentA;
        this.parentB = parentB;
        this.causedByPlayer = causedByPlayer;
        this.child = proposedChild;
    }

    public net.minecraft.class_1308 getParentA() {
        return parentA;
    }

    public net.minecraft.class_1308 getParentB() {
        return parentB;
    }

    
    public net.minecraft.class_1657 getCausedByPlayer() {
        return causedByPlayer;
    }

    
    public net.minecraft.class_1296 getChild() {
        return child;
    }

    public void setChild(net.minecraft.class_1296 proposedChild) {
        child = proposedChild;
    }
}
