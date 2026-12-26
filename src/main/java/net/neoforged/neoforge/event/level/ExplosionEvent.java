// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/level/ExplosionEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.level;

import java.util.List;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.common.NeoForge;
public abstract class ExplosionEvent extends Event {
    private final net.minecraft.class_1937 level;
    private final net.minecraft.class_1927 explosion;

    public ExplosionEvent(net.minecraft.class_1937 level, net.minecraft.class_1927 explosion) {
        this.level = level;
        this.explosion = explosion;
    }

    public net.minecraft.class_1937 getLevel() {
        return level;
    }

    public net.minecraft.class_1927 getExplosion() {
        return explosion;
    }

    
    public static class Start extends ExplosionEvent implements ICancellableEvent {
        public Start(net.minecraft.class_1937 level, net.minecraft.class_1927 explosion) {
            super(level, explosion);
        }
    }

    
    public static class Detonate extends ExplosionEvent {
        private final List<net.minecraft.class_1297> entityList;

        public Detonate(net.minecraft.class_1937 level, net.minecraft.class_1927 explosion, List<net.minecraft.class_1297> entityList) {
            super(level, explosion);
            this.entityList = entityList;
        }

        
        public List<net.minecraft.class_2338> getAffectedBlocks() {
            return getExplosion().method_8346();
        }

        
        public List<net.minecraft.class_1297> getAffectedEntities() {
            return entityList;
        }
    }
}
