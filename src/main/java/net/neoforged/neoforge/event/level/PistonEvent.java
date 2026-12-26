// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/level/PistonEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.level;

import net.neoforged.bus.api.ICancellableEvent;
public abstract class PistonEvent extends BlockEvent {
    private final net.minecraft.class_2350 direction;
    private final PistonMoveType moveType;

    
    public PistonEvent(net.minecraft.class_1937 world, net.minecraft.class_2338 pos, net.minecraft.class_2350 direction, PistonMoveType moveType) {
        super(world, pos, world.method_8320(pos));
        this.direction = direction;
        this.moveType = moveType;
    }

    
    public net.minecraft.class_2350 getDirection() {
        return this.direction;
    }

    
    public net.minecraft.class_2338 getFaceOffsetPos() {
        return this.getPos().method_10093(direction);
    }

    
    public PistonMoveType getPistonMoveType() {
        return moveType;
    }

    
    
    public net.minecraft.class_2674 getStructureHelper() {
        if (this.getLevel() instanceof net.minecraft.class_1937) {
            return new net.minecraft.class_2674((net.minecraft.class_1937) this.getLevel(), this.getPos(), this.getDirection(), this.getPistonMoveType().isExtend);
        } else {
            return null;
        }
    }

    
    public static class Post extends PistonEvent {
        public Post(net.minecraft.class_1937 world, net.minecraft.class_2338 pos, net.minecraft.class_2350 direction, PistonMoveType moveType) {
            super(world, pos, direction, moveType);
        }
    }

    
    public static class Pre extends PistonEvent implements ICancellableEvent {
        public Pre(net.minecraft.class_1937 world, net.minecraft.class_2338 pos, net.minecraft.class_2350 direction, PistonMoveType moveType) {
            super(world, pos, direction, moveType);
        }
    }

    public static enum PistonMoveType {
        EXTEND(true), RETRACT(false);

        public final boolean isExtend;

        PistonMoveType(boolean isExtend) {
            this.isExtend = isExtend;
        }
    }
}
