// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/level/ChunkTicketLevelUpdatedEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.level;

import net.neoforged.bus.api.Event;
import net.neoforged.fml.LogicalSide;
import net.neoforged.neoforge.common.NeoForge;
public class ChunkTicketLevelUpdatedEvent extends Event {
    private final net.minecraft.class_3218 level;
    private final long chunkPos;
    private final int oldTicketLevel;
    private final int newTicketLevel;
    
    private final net.minecraft.class_3193 chunkHolder;

    public ChunkTicketLevelUpdatedEvent(net.minecraft.class_3218 level, long chunkPos, int oldTicketLevel, int newTicketLevel,  net.minecraft.class_3193 chunkHolder) {
        this.level = level;
        this.chunkPos = chunkPos;
        this.oldTicketLevel = oldTicketLevel;
        this.newTicketLevel = newTicketLevel;
        this.chunkHolder = chunkHolder;
    }

    
    public net.minecraft.class_3218 getLevel() {
        return this.level;
    }

    
    public long getChunkPos() {
        return this.chunkPos;
    }

    
    public int getOldTicketLevel() {
        return this.oldTicketLevel;
    }

    
    public int getNewTicketLevel() {
        return this.newTicketLevel;
    }

    
    
    public net.minecraft.class_3193 getChunkHolder() {
        return this.chunkHolder;
    }
}
