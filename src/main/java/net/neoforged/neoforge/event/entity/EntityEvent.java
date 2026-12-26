// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/EntityEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity;

import net.neoforged.bus.api.Event;
import net.neoforged.neoforge.common.NeoForge;
public abstract class EntityEvent extends Event {
    private final net.minecraft.class_1297 entity;

    public EntityEvent(net.minecraft.class_1297 entity) {
        this.entity = entity;
    }

    public net.minecraft.class_1297 getEntity() {
        return entity;
    }

    
    public static class EntityConstructing extends EntityEvent {
        public EntityConstructing(net.minecraft.class_1297 entity) {
            super(entity);
        }
    }

    
    public static class EnteringSection extends EntityEvent {
        private final long packedOldPos;
        private final long packedNewPos;

        public EnteringSection(net.minecraft.class_1297 entity, long packedOldPos, long packedNewPos) {
            super(entity);
            this.packedOldPos = packedOldPos;
            this.packedNewPos = packedNewPos;
        }

        
        public long getPackedOldPos() {
            return packedOldPos;
        }

        
        public long getPackedNewPos() {
            return packedNewPos;
        }

        
        public net.minecraft.class_4076 getOldPos() {
            return net.minecraft.class_4076.method_18677(packedOldPos);
        }

        
        public net.minecraft.class_4076 getNewPos() {
            return net.minecraft.class_4076.method_18677(packedNewPos);
        }

        
        public boolean didChunkChange() {
            return net.minecraft.class_4076.method_18686(packedOldPos) != net.minecraft.class_4076.method_18686(packedNewPos) || net.minecraft.class_4076.method_18690(packedOldPos) != net.minecraft.class_4076.method_18690(packedNewPos);
        }
    }

    
    public static class Size extends EntityEvent {
        private final net.minecraft.class_4050 pose;
        private final net.minecraft.class_4048 oldSize;
        private net.minecraft.class_4048 newSize;

        public Size(net.minecraft.class_1297 entity, net.minecraft.class_4050 pose, net.minecraft.class_4048 size) {
            this(entity, pose, size, size);
        }

        public Size(net.minecraft.class_1297 entity, net.minecraft.class_4050 pose, net.minecraft.class_4048 oldSize, net.minecraft.class_4048 newSize) {
            super(entity);
            this.pose = pose;
            this.oldSize = oldSize;
            this.newSize = newSize;
        }

        public net.minecraft.class_4050 getPose() {
            return pose;
        }

        public net.minecraft.class_4048 getOldSize() {
            return oldSize;
        }

        public net.minecraft.class_4048 getNewSize() {
            return newSize;
        }

        public void setNewSize(net.minecraft.class_4048 size) {
            this.newSize = size;
        }
    }
}
