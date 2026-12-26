// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/player/PlayerSetSpawnEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity.player;

import net.neoforged.bus.api.ICancellableEvent;
public class PlayerSetSpawnEvent extends PlayerEvent implements ICancellableEvent {
    private final net.minecraft.class_5321<net.minecraft.class_1937> spawnLevel;
    private final boolean forced;
    
    private final net.minecraft.class_2338 newSpawn;

    public PlayerSetSpawnEvent(net.minecraft.class_1657 player, net.minecraft.class_5321<net.minecraft.class_1937> spawnLevel,  net.minecraft.class_2338 newSpawn, boolean forced) {
        super(player);
        this.spawnLevel = spawnLevel;
        this.newSpawn = newSpawn;
        this.forced = forced;
    }

    public boolean isForced() {
        return forced;
    }

    
    
    public net.minecraft.class_2338 getNewSpawn() {
        return newSpawn;
    }

    public net.minecraft.class_5321<net.minecraft.class_1937> getSpawnLevel() {
        return spawnLevel;
    }
}
