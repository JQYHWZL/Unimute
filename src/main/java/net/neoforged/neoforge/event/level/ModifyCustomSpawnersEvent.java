// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/level/ModifyCustomSpawnersEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.level;

import java.util.List;
import net.neoforged.bus.api.Event;
public class ModifyCustomSpawnersEvent extends Event {
    private final net.minecraft.class_3218 serverLevel;
    private final List<net.minecraft.class_5304> customSpawners;

    
    public ModifyCustomSpawnersEvent(net.minecraft.class_3218 serverLevel, List<net.minecraft.class_5304> customSpawners) {
        this.serverLevel = serverLevel;
        this.customSpawners = customSpawners;
    }

    
    public net.minecraft.class_3218 getLevel() {
        return this.serverLevel;
    }

    
    public List<net.minecraft.class_5304> getCustomSpawners() {
        return this.customSpawners;
    }

    
    public void addCustomSpawner(net.minecraft.class_5304 customSpawner) {
        this.customSpawners.add(customSpawner);
    }
}
