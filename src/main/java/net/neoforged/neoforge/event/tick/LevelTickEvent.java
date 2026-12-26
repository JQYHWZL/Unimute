// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/tick/LevelTickEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.tick;

import java.util.function.BooleanSupplier;
import net.neoforged.bus.api.Event;
public abstract class LevelTickEvent extends Event {
    private final BooleanSupplier hasTime;
    private final net.minecraft.class_1937 level;

    protected LevelTickEvent(BooleanSupplier hasTime, net.minecraft.class_1937 level) {
        this.hasTime = hasTime;
        this.level = level;
    }

    
    public boolean hasTime() {
        return this.hasTime.getAsBoolean();
    }

    
    public net.minecraft.class_1937 getLevel() {
        return level;
    }

    
    public static class Pre extends LevelTickEvent {
        public Pre(BooleanSupplier haveTime, net.minecraft.class_1937 level) {
            super(haveTime, level);
        }
    }

    
    public static class Post extends LevelTickEvent {
        public Post(BooleanSupplier haveTime, net.minecraft.class_1937 level) {
            super(haveTime, level);
        }
    }
}
