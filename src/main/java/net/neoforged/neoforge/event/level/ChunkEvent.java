// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/level/ChunkEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.level;

import net.neoforged.bus.api.Event;
import net.neoforged.neoforge.common.NeoForge;
public abstract class ChunkEvent extends LevelEvent {
    private final net.minecraft.class_2791 chunk;

    public ChunkEvent(net.minecraft.class_2791 chunk) {
        super(((net.minecraft.class_2818) chunk).method_12200());
        this.chunk = chunk;
    }

    public ChunkEvent(net.minecraft.class_2791 chunk, net.minecraft.class_1936 level) {
        super(level);
        this.chunk = chunk;
    }

    public net.minecraft.class_2791 getChunk() {
        return chunk;
    }

    
    public static class Load extends ChunkEvent {
        private final boolean newChunk;

        
        public Load(net.minecraft.class_2791 chunk, boolean newChunk) {
            super(chunk);
            this.newChunk = newChunk;
        }

        
        public boolean isNewChunk() {
            return newChunk;
        }
    }

    
    public static class Unload extends ChunkEvent {
        public Unload(net.minecraft.class_2791 chunk) {
            super(chunk);
        }
    }
}
