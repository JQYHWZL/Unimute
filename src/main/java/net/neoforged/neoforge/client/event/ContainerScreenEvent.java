// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/client/event/ContainerScreenEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.client.event;

import net.neoforged.bus.api.Event;
import net.neoforged.fml.LogicalSide;
import net.neoforged.neoforge.common.NeoForge;
public abstract class ContainerScreenEvent extends Event {
    private final net.minecraft.class_465<?> containerScreen;

    
    protected ContainerScreenEvent(net.minecraft.class_465<?> containerScreen) {
        this.containerScreen = containerScreen;
    }

    
    public net.minecraft.class_465<?> getContainerScreen() {
        return containerScreen;
    }

    
    public static abstract class Render extends ContainerScreenEvent {
        private final net.minecraft.class_332 guiGraphics;
        private final int mouseX;
        private final int mouseY;

        
        protected Render(net.minecraft.class_465<?> guiContainer, net.minecraft.class_332 guiGraphics, int mouseX, int mouseY) {
            super(guiContainer);
            this.guiGraphics = guiGraphics;
            this.mouseX = mouseX;
            this.mouseY = mouseY;
        }

        
        public net.minecraft.class_332 getGuiGraphics() {
            return guiGraphics;
        }

        
        public int getMouseX() {
            return mouseX;
        }

        
        public int getMouseY() {
            return mouseY;
        }

        
        public static class Foreground extends Render {
            
            public Foreground(net.minecraft.class_465<?> guiContainer, net.minecraft.class_332 guiGraphics, int mouseX, int mouseY) {
                super(guiContainer, guiGraphics, mouseX, mouseY);
            }
        }

        
        public static class Background extends Render {
            
            public Background(net.minecraft.class_465<?> guiContainer, net.minecraft.class_332 guiGraphics, int mouseX, int mouseY) {
                super(guiContainer, guiGraphics, mouseX, mouseY);
            }
        }
    }
}
