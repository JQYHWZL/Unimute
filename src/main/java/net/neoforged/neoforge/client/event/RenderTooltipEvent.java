// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/client/event/RenderTooltipEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.client.event;

import com.mojang.datafixers.util.Either;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.fml.LogicalSide;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
public abstract class RenderTooltipEvent extends Event {
    protected final net.minecraft.class_1799 itemStack;
    protected final net.minecraft.class_332 graphics;
    protected int x;
    protected int y;
    protected net.minecraft.class_327 font;
    protected final List<net.minecraft.class_5684> components;

    
    protected RenderTooltipEvent(net.minecraft.class_1799 itemStack, net.minecraft.class_332 graphics, int x, int y, net.minecraft.class_327 font, List<net.minecraft.class_5684> components) {
        this.itemStack = itemStack;
        this.graphics = graphics;
        this.components = Collections.unmodifiableList(components);
        this.x = x;
        this.y = y;
        this.font = font;
    }

    
    public net.minecraft.class_1799 getItemStack() {
        return itemStack;
    }

    
    public net.minecraft.class_332 getGraphics() {
        return this.graphics;
    }

    
    public List<net.minecraft.class_5684> getComponents() {
        return components;
    }

    
    public int getX() {
        return x;
    }

    
    public int getY() {
        return y;
    }

    
    public net.minecraft.class_327 getFont() {
        return font;
    }

    
    public static class GatherComponents extends Event implements ICancellableEvent {
        private final net.minecraft.class_1799 itemStack;
        private final int screenWidth;
        private final int screenHeight;
        private final List<Either<net.minecraft.class_5348, net.minecraft.class_5632>> tooltipElements;
        private int maxWidth;

        
        public GatherComponents(net.minecraft.class_1799 itemStack, int screenWidth, int screenHeight, List<Either<net.minecraft.class_5348, net.minecraft.class_5632>> tooltipElements, int maxWidth) {
            this.itemStack = itemStack;
            this.screenWidth = screenWidth;
            this.screenHeight = screenHeight;
            this.tooltipElements = tooltipElements instanceof ArrayList<Either<net.minecraft.class_5348, net.minecraft.class_5632>> ? tooltipElements : new ArrayList<>(tooltipElements);
            this.maxWidth = maxWidth;
        }

        
        public net.minecraft.class_1799 getItemStack() {
            return itemStack;
        }

        
        public int getScreenWidth() {
            return screenWidth;
        }

        
        public int getScreenHeight() {
            return screenHeight;
        }

        
        public List<Either<net.minecraft.class_5348, net.minecraft.class_5632>> getTooltipElements() {
            return tooltipElements;
        }

        
        public int getMaxWidth() {
            return maxWidth;
        }

        
        public void setMaxWidth(int maxWidth) {
            this.maxWidth = maxWidth;
        }
    }

    
    public static class Pre extends RenderTooltipEvent implements ICancellableEvent {
        private final int screenWidth;
        private final int screenHeight;
        private final net.minecraft.class_8000 positioner;

        
        public Pre(net.minecraft.class_1799 stack, net.minecraft.class_332 graphics, int x, int y, int screenWidth, int screenHeight, net.minecraft.class_327 font, List<net.minecraft.class_5684> components, net.minecraft.class_8000 positioner) {
            super(stack, graphics, x, y, font, components);
            this.screenWidth = screenWidth;
            this.screenHeight = screenHeight;
            this.positioner = positioner;
        }

        
        public int getScreenWidth() {
            return screenWidth;
        }

        
        public int getScreenHeight() {
            return screenHeight;
        }

        public net.minecraft.class_8000 getTooltipPositioner() {
            return positioner;
        }

        
        public void setFont(net.minecraft.class_327 fr) {
            this.font = fr;
        }

        
        public void setX(int x) {
            this.x = x;
        }

        
        public void setY(int y) {
            this.y = y;
        }
    }

    
    public static class Color extends RenderTooltipEvent {
        private final int originalBackground;
        private final int originalBorderStart;
        private final int originalBorderEnd;
        private int backgroundStart;
        private int backgroundEnd;
        private int borderStart;
        private int borderEnd;

        
        public Color(net.minecraft.class_1799 stack, net.minecraft.class_332 graphics, int x, int y, net.minecraft.class_327 fr, int background, int borderStart, int borderEnd, List<net.minecraft.class_5684> components) {
            super(stack, graphics, x, y, fr, components);
            this.originalBackground = background;
            this.originalBorderStart = borderStart;
            this.originalBorderEnd = borderEnd;
            this.backgroundStart = background;
            this.backgroundEnd = background;
            this.borderStart = borderStart;
            this.borderEnd = borderEnd;
        }

        
        public int getBackgroundStart() {
            return backgroundStart;
        }

        
        public int getBackgroundEnd() {
            return backgroundEnd;
        }

        
        public void setBackground(int background) {
            this.backgroundStart = background;
            this.backgroundEnd = background;
        }

        
        public void setBackgroundStart(int backgroundStart) {
            this.backgroundStart = backgroundStart;
        }

        
        public void setBackgroundEnd(int backgroundEnd) {
            this.backgroundEnd = backgroundEnd;
        }

        
        public int getBorderStart() {
            return borderStart;
        }

        
        public void setBorderStart(int borderStart) {
            this.borderStart = borderStart;
        }

        
        public int getBorderEnd() {
            return borderEnd;
        }

        
        public void setBorderEnd(int borderEnd) {
            this.borderEnd = borderEnd;
        }

        
        public int getOriginalBackgroundStart() {
            return originalBackground;
        }

        
        public int getOriginalBackgroundEnd() {
            return originalBackground;
        }

        
        public int getOriginalBorderStart() {
            return originalBorderStart;
        }

        
        public int getOriginalBorderEnd() {
            return originalBorderEnd;
        }
    }
}
