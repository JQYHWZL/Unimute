// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/level/ChunkDataEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.level;

import net.neoforged.bus.api.Event;
import net.neoforged.neoforge.common.NeoForge;
public abstract class ChunkDataEvent extends ChunkEvent {
    private final net.minecraft.class_2487 data;

    public ChunkDataEvent(net.minecraft.class_2791 chunk, net.minecraft.class_2487 data) {
        super(chunk);
        this.data = data;
    }

    public ChunkDataEvent(net.minecraft.class_2791 chunk, net.minecraft.class_1936 world, net.minecraft.class_2487 data) {
        super(chunk, world);
        this.data = data;
    }

    public net.minecraft.class_2487 getData() {
        return data;
    }

    
    public static class Load extends ChunkDataEvent {
        private net.minecraft.class_2808 status;

        public Load(net.minecraft.class_2791 chunk, net.minecraft.class_2487 data, net.minecraft.class_2808 type) {
            super(chunk, data);
            this.status = type;
        }

        public net.minecraft.class_2808 getType() {
            return this.status;
        }
    }

    
    public static class Save extends ChunkDataEvent {
        public Save(net.minecraft.class_2791 chunk, net.minecraft.class_1936 world, net.minecraft.class_2487 data) {
            super(chunk, world, data);
        }
    }
}
