// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/OnDatapackSyncEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event;

import java.util.stream.Stream;
import net.neoforged.bus.api.Event;
public class OnDatapackSyncEvent extends Event {
    private final net.minecraft.class_3324 playerList;
    
    private final net.minecraft.class_3222 player;

    public OnDatapackSyncEvent(net.minecraft.class_3324 playerList,  net.minecraft.class_3222 player) {
        this.playerList = playerList;
        this.player = player;
    }

    
    public net.minecraft.class_3324 getPlayerList() {
        return this.playerList;
    }

    
    public Stream<net.minecraft.class_3222> getRelevantPlayers() {
        return this.player == null ? this.playerList.method_14571().stream() : Stream.of(this.player);
    }

    
    
    public net.minecraft.class_3222 getPlayer() {
        return this.player;
    }
}
