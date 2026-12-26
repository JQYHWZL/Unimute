// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/client/event/CustomizeGuiOverlayEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.client.event;

import java.util.List;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.fml.LogicalSide;
import net.neoforged.neoforge.common.NeoForge;
public abstract class CustomizeGuiOverlayEvent extends Event {
    private final net.minecraft.class_1041 window;
    private final net.minecraft.class_332 guiGraphics;
    private final float partialTick;

    
    protected CustomizeGuiOverlayEvent(net.minecraft.class_1041 window, net.minecraft.class_332 guiGraphics, float partialTick) {
        this.window = window;
        this.guiGraphics = guiGraphics;
        this.partialTick = partialTick;
    }

    public net.minecraft.class_1041 getWindow() {
        return window;
    }

    public net.minecraft.class_332 getGuiGraphics() {
        return guiGraphics;
    }

    public float getPartialTick() {
        return partialTick;
    }

    
    public static class BossEventProgress extends CustomizeGuiOverlayEvent implements ICancellableEvent {
        private final net.minecraft.class_345 bossEvent;
        private final int x;
        private final int y;
        private int increment;

        
        public BossEventProgress(net.minecraft.class_1041 window, net.minecraft.class_332 guiGraphics, float partialTick, net.minecraft.class_345 bossEvent, int x, int y, int increment) {
            super(window, guiGraphics, partialTick);
            this.bossEvent = bossEvent;
            this.x = x;
            this.y = y;
            this.increment = increment;
        }

        
        public net.minecraft.class_345 getBossEvent() {
            return bossEvent;
        }

        
        public int getX() {
            return x;
        }

        
        public int getY() {
            return y;
        }

        
        public int getIncrement() {
            return increment;
        }

        
        public void setIncrement(int increment) {
            this.increment = increment;
        }
    }

    
    public static class DebugText extends CustomizeGuiOverlayEvent {
        private final List<String> left;
        private final List<String> right;

        
        public DebugText(net.minecraft.class_1041 window, net.minecraft.class_332 guiGraphics, float partialTick, List<String> left, List<String> right) {
            super(window, guiGraphics, partialTick);
            this.left = left;
            this.right = right;
        }

        
        public List<String> getLeft() {
            return left;
        }

        
        public List<String> getRight() {
            return right;
        }
    }

    
    public static class Chat extends CustomizeGuiOverlayEvent {
        private int posX;
        private int posY;

        
        public Chat(net.minecraft.class_1041 window, net.minecraft.class_332 guiGraphics, float partialTick, int posX, int posY) {
            super(window, guiGraphics, partialTick);
            this.setPosX(posX);
            this.setPosY(posY);
        }

        
        public int getPosX() {
            return posX;
        }

        
        public void setPosX(int posX) {
            this.posX = posX;
        }

        
        public int getPosY() {
            return posY;
        }

        
        public void setPosY(int posY) {
            this.posY = posY;
        }
    }
}
