// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/GrindstoneEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event;

import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
public abstract class GrindstoneEvent extends Event {
    private final net.minecraft.class_1799 top;
    private final net.minecraft.class_1799 bottom;
    private int xp;

    protected GrindstoneEvent(net.minecraft.class_1799 top, net.minecraft.class_1799 bottom, int xp) {
        this.top = top;
        this.bottom = bottom;
        this.xp = xp;
    }

    
    public net.minecraft.class_1799 getTopItem() {
        return top;
    }

    
    public net.minecraft.class_1799 getBottomItem() {
        return bottom;
    }

    
    public int getXp() {
        return xp;
    }

    
    public void setXp(int xp) {
        this.xp = xp;
    }

    
    public static class OnPlaceItem extends GrindstoneEvent implements ICancellableEvent {
        private net.minecraft.class_1799 output;

        public OnPlaceItem(net.minecraft.class_1799 top, net.minecraft.class_1799 bottom, int xp) {
            super(top, bottom, xp);
            this.output = net.minecraft.class_1799.field_8037;
        }

        
        public net.minecraft.class_1799 getOutput() {
            return output;
        }

        
        public void setOutput(net.minecraft.class_1799 output) {
            this.output = output;
        }
    }

    
    public static class OnTakeItem extends GrindstoneEvent implements ICancellableEvent {
        private net.minecraft.class_1799 newTop = net.minecraft.class_1799.field_8037;
        private net.minecraft.class_1799 newBottom = net.minecraft.class_1799.field_8037;

        private final net.minecraft.class_3914 access;
        
        private final net.minecraft.class_1657 player;

        public OnTakeItem(net.minecraft.class_3914 access,  net.minecraft.class_1657 player, net.minecraft.class_1799 top, net.minecraft.class_1799 bottom, int xp) {
            super(top, bottom, xp);
            this.access = access;
            this.player = player;
        }

        @Deprecated(forRemoval = true, since = "1.21.8")
        public OnTakeItem(net.minecraft.class_1799 top, net.minecraft.class_1799 bottom, int xp) {
            this(null, null, top, bottom, xp);
        }

        
        public net.minecraft.class_1799 getNewTopItem() {
            return newTop;
        }

        
        public net.minecraft.class_1799 getNewBottomItem() {
            return newBottom;
        }

        
        public void setNewTopItem(net.minecraft.class_1799 newTop) {
            this.newTop = newTop;
        }

        
        public void setNewBottomItem(net.minecraft.class_1799 newBottom) {
            this.newBottom = newBottom;
        }

        
        public int getXp() {
            return super.getXp();
        }

        
        public net.minecraft.class_3914 getContainerAccess() {
            return this.access;
        }

        
        
        public net.minecraft.class_1657 getPlayer() {
            return this.player;
        }
    }
}
