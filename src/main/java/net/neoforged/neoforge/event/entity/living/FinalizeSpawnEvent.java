// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/living/FinalizeSpawnEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity.living;

import com.mojang.datafixers.util.Either;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.EventHooks;
public class FinalizeSpawnEvent extends MobSpawnEvent implements ICancellableEvent {
    private static final java.util.Map<Object, Boolean> SPAWN_CANCELLED =
            java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
    private final net.minecraft.class_3730 spawnType;

    
    private final Either<net.minecraft.class_2586, net.minecraft.class_1297> spawner;

    private net.minecraft.class_1266 difficulty;

    
    private net.minecraft.class_1315 spawnData;

    
    
    public FinalizeSpawnEvent(net.minecraft.class_1308 entity, net.minecraft.class_5425 level, double x, double y, double z, net.minecraft.class_1266 difficulty, net.minecraft.class_3730 spawnType,  net.minecraft.class_1315 spawnData,  Either<net.minecraft.class_2586, net.minecraft.class_1297> spawner) {
        super(entity, level, x, y, z);
        this.difficulty = difficulty;
        this.spawnType = spawnType;
        this.spawnData = spawnData;
        this.spawner = spawner;
    }

    
    public net.minecraft.class_1266 getDifficulty() {
        return this.difficulty;
    }

    
    public void setDifficulty(net.minecraft.class_1266 inst) {
        this.difficulty = inst;
    }

    
    public net.minecraft.class_3730 getSpawnType() {
        return this.spawnType;
    }

    
    
    public net.minecraft.class_1315 getSpawnData() {
        return this.spawnData;
    }

    
    public void setSpawnData( net.minecraft.class_1315 data) {
        this.spawnData = data;
    }

    
    
    public Either<net.minecraft.class_2586, net.minecraft.class_1297> getSpawner() {
        return this.spawner;
    }

    
    public void setSpawnCancelled(boolean cancel) {
        SPAWN_CANCELLED.put(this.getEntity(), cancel);
    }

    
    public boolean isSpawnCancelled() {
        return Boolean.TRUE.equals(SPAWN_CANCELLED.get(this.getEntity()));
    }
}
