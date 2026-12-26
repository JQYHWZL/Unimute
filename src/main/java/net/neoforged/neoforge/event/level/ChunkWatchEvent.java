// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/level/ChunkWatchEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.level;

import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.fml.LogicalSide;
import net.neoforged.neoforge.common.NeoForge;
public abstract class ChunkWatchEvent extends Event {
    private final net.minecraft.class_3218 level;
    private final net.minecraft.class_3222 player;
    private final net.minecraft.class_1923 pos;

    public ChunkWatchEvent(net.minecraft.class_3222 player, net.minecraft.class_1923 pos, net.minecraft.class_3218 level) {
        this.player = player;
        this.pos = pos;
        this.level = level;
    }

    
    public net.minecraft.class_3222 getPlayer() {
        return this.player;
    }

    
    public net.minecraft.class_1923 getPos() {
        return this.pos;
    }

    
    public net.minecraft.class_3218 getLevel() {
        return this.level;
    }

    
    public static class Watch extends ChunkWatchEvent {
        private final net.minecraft.class_2818 chunk;

        public Watch(net.minecraft.class_3222 player, net.minecraft.class_2818 chunk, net.minecraft.class_3218 level) {
            super(player, chunk.method_12004(), level);
            this.chunk = chunk;
        }

        public net.minecraft.class_2818 getChunk() {
            return this.chunk;
        }
    }

    
    public static class Sent extends ChunkWatchEvent {
        private final net.minecraft.class_2818 chunk;

        public Sent(net.minecraft.class_3222 player, net.minecraft.class_2818 chunk, net.minecraft.class_3218 level) {
            super(player, chunk.method_12004(), level);
            this.chunk = chunk;
        }

        public net.minecraft.class_2818 getChunk() {
            return this.chunk;
        }
    }

    
    public static class UnWatch extends ChunkWatchEvent {
        public UnWatch(net.minecraft.class_3222 player, net.minecraft.class_1923 pos, net.minecraft.class_3218 level) {
            super(player, pos, level);
        }
    }
}
