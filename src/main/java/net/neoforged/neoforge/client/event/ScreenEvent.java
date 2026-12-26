// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/client/event/ScreenEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.client.event;

import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.fml.LogicalSide;
import net.neoforged.neoforge.client.event.ScreenEvent.CharacterTyped;
import net.neoforged.neoforge.client.event.ScreenEvent.Init;
import net.neoforged.neoforge.client.event.ScreenEvent.KeyPressed;
import net.neoforged.neoforge.client.event.ScreenEvent.KeyReleased;
import net.neoforged.neoforge.client.event.ScreenEvent.MouseButtonPressed;
import net.neoforged.neoforge.client.event.ScreenEvent.MouseButtonReleased;
import net.neoforged.neoforge.client.event.ScreenEvent.MouseDragged;
import net.neoforged.neoforge.client.event.ScreenEvent.MouseScrolled;
import net.neoforged.neoforge.common.NeoForge;
@OnlyIn(Dist.CLIENT)
public abstract class ScreenEvent extends Event {
    private final net.minecraft.class_437 screen;

    
    protected ScreenEvent(net.minecraft.class_437 screen) {
        this.screen = Objects.requireNonNull(screen);
    }

    
    public net.minecraft.class_437 getScreen() {
        return screen;
    }

    
    public static abstract class Init extends ScreenEvent {
        private final Consumer<net.minecraft.class_364> add;
        private final Consumer<net.minecraft.class_364> remove;

        private final List<net.minecraft.class_364> listenerList;

        
        protected Init(net.minecraft.class_437 screen, List<net.minecraft.class_364> listenerList, Consumer<net.minecraft.class_364> add, Consumer<net.minecraft.class_364> remove) {
            super(screen);
            this.listenerList = Collections.unmodifiableList(listenerList);
            this.add = add;
            this.remove = remove;
        }

        
        public List<net.minecraft.class_364> getListenersList() {
            return listenerList;
        }

        
        public void addListener(net.minecraft.class_364 listener) {
            add.accept(listener);
        }

        
        public void removeListener(net.minecraft.class_364 listener) {
            remove.accept(listener);
        }

        
        public static class Pre extends Init implements ICancellableEvent {
            
            public Pre(net.minecraft.class_437 screen, List<net.minecraft.class_364> list, Consumer<net.minecraft.class_364> add, Consumer<net.minecraft.class_364> remove) {
                super(screen, list, add, remove);
            }
        }

        
        public static class Post extends Init {
            
            public Post(net.minecraft.class_437 screen, List<net.minecraft.class_364> list, Consumer<net.minecraft.class_364> add, Consumer<net.minecraft.class_364> remove) {
                super(screen, list, add, remove);
            }
        }
    }

    
    public static abstract class Render extends ScreenEvent {
        private final net.minecraft.class_332 guiGraphics;
        private final int mouseX;
        private final int mouseY;
        private final float partialTick;

        
        protected Render(net.minecraft.class_437 screen, net.minecraft.class_332 guiGraphics, int mouseX, int mouseY, float partialTick) {
            super(screen);
            this.guiGraphics = guiGraphics;
            this.mouseX = mouseX;
            this.mouseY = mouseY;
            this.partialTick = partialTick;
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

        
        public float getPartialTick() {
            return partialTick;
        }

        
        public static class Pre extends Render implements ICancellableEvent {
            
            public Pre(net.minecraft.class_437 screen, net.minecraft.class_332 guiGraphics, int mouseX, int mouseY, float partialTick) {
                super(screen, guiGraphics, mouseX, mouseY, partialTick);
            }
        }

        
        public static class Post extends Render {
            
            public Post(net.minecraft.class_437 screen, net.minecraft.class_332 guiGraphics, int mouseX, int mouseY, float partialTick) {
                super(screen, guiGraphics, mouseX, mouseY, partialTick);
            }
        }
    }

    
    @Deprecated(forRemoval = true, since = "21.0")
    public static class BackgroundRendered extends ScreenEvent {
        private final net.minecraft.class_332 guiGraphics;

        
        public BackgroundRendered(net.minecraft.class_437 screen, net.minecraft.class_332 guiGraphics) {
            super(screen);
            this.guiGraphics = guiGraphics;
        }

        
        public net.minecraft.class_332 getGuiGraphics() {
            return guiGraphics;
        }
    }

    
    public static class RenderInventoryMobEffects extends ScreenEvent implements ICancellableEvent {
        private final int availableSpace;
        private boolean compact;
        private int horizontalOffset;

        
        public RenderInventoryMobEffects(net.minecraft.class_437 screen, int availableSpace, boolean compact, int horizontalOffset) {
            super(screen);
            this.availableSpace = availableSpace;
            this.compact = compact;
            this.horizontalOffset = horizontalOffset;
        }

        
        public int getAvailableSpace() {
            return availableSpace;
        }

        
        public boolean isCompact() {
            return compact;
        }

        
        public int getHorizontalOffset() {
            return horizontalOffset;
        }

        
        public void setHorizontalOffset(int offset) {
            horizontalOffset = offset;
        }

        
        public void addHorizontalOffset(int offset) {
            horizontalOffset += offset;
        }

        
        public void setCompact(boolean compact) {
            this.compact = compact;
        }
    }

    
    private static abstract class MouseInput extends ScreenEvent {
        private final double mouseX;
        private final double mouseY;

        
        protected MouseInput(net.minecraft.class_437 screen, double mouseX, double mouseY) {
            super(screen);
            this.mouseX = mouseX;
            this.mouseY = mouseY;
        }

        
        public double getMouseX() {
            return mouseX;
        }

        
        public double getMouseY() {
            return mouseY;
        }
    }

    
    public static abstract class MouseButtonPressed extends MouseInput {
        private final int button;

        
        public MouseButtonPressed(net.minecraft.class_437 screen, double mouseX, double mouseY, int button) {
            super(screen, mouseX, mouseY);
            this.button = button;
        }

        
        public int getButton() {
            return button;
        }

        
        public static class Pre extends MouseButtonPressed implements ICancellableEvent {
            
            public Pre(net.minecraft.class_437 screen, double mouseX, double mouseY, int button) {
                super(screen, mouseX, mouseY, button);
            }
        }

        
        public static class Post extends MouseButtonPressed {
            private final boolean handled;
            private Result result = Result.DEFAULT;

            
            public Post(net.minecraft.class_437 screen, double mouseX, double mouseY, int button, boolean handled) {
                super(screen, mouseX, mouseY, button);
                this.handled = handled;
            }

            
            public boolean wasClickHandled() {
                return this.handled;
            }

            
            public void setResult(Result result) {
                this.result = result;
            }

            
            public Result getResult() {
                return this.result;
            }

            
            public boolean getClickResult() {
                if (this.result == Result.FORCE_HANDLED) {
                    return true;
                }
                return this.result == Result.DEFAULT && this.wasClickHandled();
            }

            public static enum Result {
                
                FORCE_HANDLED,

                
                DEFAULT,

                
                FORCE_UNHANDLED;
            }
        }
    }

    
    public static abstract class MouseButtonReleased extends MouseInput {
        private final int button;

        
        public MouseButtonReleased(net.minecraft.class_437 screen, double mouseX, double mouseY, int button) {
            super(screen, mouseX, mouseY);
            this.button = button;
        }

        
        public int getButton() {
            return button;
        }

        
        public static class Pre extends MouseButtonReleased implements ICancellableEvent {
            
            public Pre(net.minecraft.class_437 screen, double mouseX, double mouseY, int button) {
                super(screen, mouseX, mouseY, button);
            }
        }

        
        public static class Post extends MouseButtonReleased {
            private final boolean handled;
            private Result result = Result.DEFAULT;

            
            public Post(net.minecraft.class_437 screen, double mouseX, double mouseY, int button, boolean handled) {
                super(screen, mouseX, mouseY, button);
                this.handled = handled;
            }

            
            public boolean wasReleaseHandled() {
                return handled;
            }

            
            public void setResult(Result result) {
                this.result = result;
            }

            
            public Result getResult() {
                return this.result;
            }

            
            public boolean getReleaseResult() {
                if (this.result == Result.FORCE_HANDLED) {
                    return true;
                }
                return this.result == Result.DEFAULT && this.wasReleaseHandled();
            }

            public static enum Result {
                
                FORCE_HANDLED,

                
                DEFAULT,

                
                FORCE_UNHANDLED;
            }
        }
    }

    
    public static abstract class MouseDragged extends MouseInput {
        private final int mouseButton;
        private final double dragX;
        private final double dragY;

        
        public MouseDragged(net.minecraft.class_437 screen, double mouseX, double mouseY, int mouseButton, double dragX, double dragY) {
            super(screen, mouseX, mouseY);
            this.mouseButton = mouseButton;
            this.dragX = dragX;
            this.dragY = dragY;
        }

        
        public int getMouseButton() {
            return mouseButton;
        }

        
        public double getDragX() {
            return dragX;
        }

        
        public double getDragY() {
            return dragY;
        }

        
        public static class Pre extends MouseDragged implements ICancellableEvent {
            
            public Pre(net.minecraft.class_437 screen, double mouseX, double mouseY, int mouseButton, double dragX, double dragY) {
                super(screen, mouseX, mouseY, mouseButton, dragX, dragY);
            }
        }

        
        public static class Post extends MouseDragged {
            
            public Post(net.minecraft.class_437 screen, double mouseX, double mouseY, int mouseButton, double dragX, double dragY) {
                super(screen, mouseX, mouseY, mouseButton, dragX, dragY);
            }
        }
    }

    
    public static abstract class MouseScrolled extends MouseInput {
        private final double scrollDeltaX;
        private final double scrollDeltaY;

        
        public MouseScrolled(net.minecraft.class_437 screen, double mouseX, double mouseY, double scrollDeltaX, double scrollDeltaY) {
            super(screen, mouseX, mouseY);
            this.scrollDeltaX = scrollDeltaX;
            this.scrollDeltaY = scrollDeltaY;
        }

        
        public double getScrollDeltaX() {
            return scrollDeltaX;
        }

        
        public double getScrollDeltaY() {
            return scrollDeltaY;
        }

        
        public static class Pre extends MouseScrolled implements ICancellableEvent {
            
            public Pre(net.minecraft.class_437 screen, double mouseX, double mouseY, double scrollDeltaX, double scrollDeltaY) {
                super(screen, mouseX, mouseY, scrollDeltaX, scrollDeltaY);
            }
        }

        
        public static class Post extends MouseScrolled {
            
            public Post(net.minecraft.class_437 screen, double mouseX, double mouseY, double scrollDeltaX, double scrollDeltaY) {
                super(screen, mouseX, mouseY, scrollDeltaX, scrollDeltaY);
            }
        }
    }

    
    private static abstract class KeyInput extends ScreenEvent {
        private final int keyCode;
        private final int scanCode;
        private final int modifiers;

        
        protected KeyInput(net.minecraft.class_437 screen, int keyCode, int scanCode, int modifiers) {
            super(screen);
            this.keyCode = keyCode;
            this.scanCode = scanCode;
            this.modifiers = modifiers;
        }

        
        public int getKeyCode() {
            return keyCode;
        }

        
        public int getScanCode() {
            return scanCode;
        }

        
        public int getModifiers() {
            return modifiers;
        }
    }

    
    public static abstract class KeyPressed extends KeyInput {
        
        public KeyPressed(net.minecraft.class_437 screen, int keyCode, int scanCode, int modifiers) {
            super(screen, keyCode, scanCode, modifiers);
        }

        
        public static class Pre extends KeyPressed implements ICancellableEvent {
            
            public Pre(net.minecraft.class_437 screen, int keyCode, int scanCode, int modifiers) {
                super(screen, keyCode, scanCode, modifiers);
            }
        }

        
        public static class Post extends KeyPressed implements ICancellableEvent {
            
            public Post(net.minecraft.class_437 screen, int keyCode, int scanCode, int modifiers) {
                super(screen, keyCode, scanCode, modifiers);
            }
        }
    }

    
    public static abstract class KeyReleased extends KeyInput {
        
        public KeyReleased(net.minecraft.class_437 screen, int keyCode, int scanCode, int modifiers) {
            super(screen, keyCode, scanCode, modifiers);
        }

        
        public static class Pre extends KeyReleased implements ICancellableEvent {
            
            public Pre(net.minecraft.class_437 screen, int keyCode, int scanCode, int modifiers) {
                super(screen, keyCode, scanCode, modifiers);
            }
        }

        
        public static class Post extends KeyReleased implements ICancellableEvent {
            
            public Post(net.minecraft.class_437 screen, int keyCode, int scanCode, int modifiers) {
                super(screen, keyCode, scanCode, modifiers);
            }
        }
    }

    
    public static abstract class CharacterTyped extends ScreenEvent {
        private final char codePoint;
        private final int modifiers;

        
        public CharacterTyped(net.minecraft.class_437 screen, char codePoint, int modifiers) {
            super(screen);
            this.codePoint = codePoint;
            this.modifiers = modifiers;
        }

        
        public char getCodePoint() {
            return codePoint;
        }

        
        public int getModifiers() {
            return modifiers;
        }

        
        public static class Pre extends CharacterTyped implements ICancellableEvent {
            
            public Pre(net.minecraft.class_437 screen, char codePoint, int modifiers) {
                super(screen, codePoint, modifiers);
            }
        }

        
        public static class Post extends CharacterTyped {
            
            public Post(net.minecraft.class_437 screen, char codePoint, int modifiers) {
                super(screen, codePoint, modifiers);
            }
        }
    }

    
    public static class Opening extends ScreenEvent implements ICancellableEvent {
        
        private final net.minecraft.class_437 currentScreen;
        
        private net.minecraft.class_437 newScreen;

        
        public Opening( net.minecraft.class_437 currentScreen, net.minecraft.class_437 screen) {
            super(screen);
            this.currentScreen = currentScreen;
            this.newScreen = screen;
        }

        
        
        public net.minecraft.class_437 getCurrentScreen() {
            return currentScreen;
        }

        
        
        public net.minecraft.class_437 getNewScreen() {
            return newScreen;
        }

        
        public void setNewScreen( net.minecraft.class_437 newScreen) {
            this.newScreen = newScreen;
        }
    }

    
    public static class Closing extends ScreenEvent {
        
        public Closing(net.minecraft.class_437 screen) {
            super(screen);
        }
    }
}
