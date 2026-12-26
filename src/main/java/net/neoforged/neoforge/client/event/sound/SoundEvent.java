// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/client/event/sound/SoundEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.client.event.sound;

import net.neoforged.bus.api.Event;
import net.neoforged.fml.LogicalSide;
import net.neoforged.neoforge.common.NeoForge;
public abstract class SoundEvent extends Event {
    private final net.minecraft.class_1140 engine;

    
    protected SoundEvent(net.minecraft.class_1140 engine) {
        this.engine = engine;
    }

    
    public net.minecraft.class_1140 getEngine() {
        return engine;
    }

    
    public static abstract class SoundSourceEvent extends SoundEvent {
        private final net.minecraft.class_1113 sound;
        private final net.minecraft.class_4224 channel;
        private final String name;

        
        protected SoundSourceEvent(net.minecraft.class_1140 engine, net.minecraft.class_1113 sound, net.minecraft.class_4224 channel) {
            super(engine);
            this.name = sound.method_4775().method_12832();
            this.sound = sound;
            this.channel = channel;
        }

        
        public net.minecraft.class_1113 getSound() {
            return sound;
        }

        
        public net.minecraft.class_4224 getChannel() {
            return channel;
        }

        
        public String getName() {
            return name;
        }
    }
}
