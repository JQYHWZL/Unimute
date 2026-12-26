// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/living/MobSpawnEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity.living;

import net.neoforged.bus.api.Event;
import net.neoforged.fml.LogicalSide;
import net.neoforged.neoforge.event.entity.EntityEvent;
public abstract class MobSpawnEvent extends EntityEvent {
    private final net.minecraft.class_5425 level;
    private final double x;
    private final double y;
    private final double z;

    
    protected MobSpawnEvent(net.minecraft.class_1308 mob, net.minecraft.class_5425 level, double x, double y, double z) {
        super(mob);
        this.level = level;
        this.x = x;
        this.y = y;
        this.z = z;
    }

    @Override
    public net.minecraft.class_1308 getEntity() {
        return (net.minecraft.class_1308) super.getEntity();
    }

    
    public net.minecraft.class_5425 getLevel() {
        return this.level;
    }

    
    public double getX() {
        return this.x;
    }

    
    public double getY() {
        return this.y;
    }

    
    public double getZ() {
        return this.z;
    }

    
    public static class SpawnPlacementCheck extends Event {
        private final net.minecraft.class_1299<?> entityType;
        private final net.minecraft.class_5425 level;
        private final net.minecraft.class_3730 spawnType;
        private final net.minecraft.class_2338 pos;
        private final net.minecraft.class_5819 random;
        private final boolean defaultResult;
        private Result result = Result.DEFAULT;

        
        
        public SpawnPlacementCheck(net.minecraft.class_1299<?> entityType, net.minecraft.class_5425 level, net.minecraft.class_3730 spawnType, net.minecraft.class_2338 pos, net.minecraft.class_5819 random, boolean defaultResult) {
            this.entityType = entityType;
            this.level = level;
            this.spawnType = spawnType;
            this.pos = pos;
            this.random = random;
            this.defaultResult = defaultResult;
        }

        
        public net.minecraft.class_1299<?> getEntityType() {
            return this.entityType;
        }

        
        public net.minecraft.class_5425 getLevel() {
            return this.level;
        }

        
        public net.minecraft.class_3730 getSpawnType() {
            return this.spawnType;
        }

        
        public net.minecraft.class_2338 getPos() {
            return this.pos;
        }

        
        public net.minecraft.class_5819 getRandom() {
            return this.random;
        }

        
        public boolean getDefaultResult() {
            return this.defaultResult;
        }

        
        public void setResult(Result result) {
            this.result = result;
        }

        
        public Result getResult() {
            return this.result;
        }

        
        public boolean getPlacementCheckResult() {
            if (this.result == Result.SUCCEED) {
                return true;
            }
            return this.result == Result.DEFAULT && this.getDefaultResult();
        }

        public static enum Result {
            
            SUCCEED,

            
            DEFAULT,

            
            FAIL;
        }
    }

    
    public static class PositionCheck extends MobSpawnEvent {
        
        private final net.minecraft.class_1917 spawner;
        private final net.minecraft.class_3730 spawnType;
        private Result result = Result.DEFAULT;

        public PositionCheck(net.minecraft.class_1308 mob, net.minecraft.class_5425 level, net.minecraft.class_3730 spawnType,  net.minecraft.class_1917 spawner) {
            super(mob, level, mob.method_23317(), mob.method_23318(), mob.method_23321());
            this.spawnType = spawnType;
            this.spawner = spawner;
        }

        
        
        public net.minecraft.class_1917 getSpawner() {
            return spawner;
        }

        
        public net.minecraft.class_3730 getSpawnType() {
            return this.spawnType;
        }

        
        public void setResult(Result result) {
            this.result = result;
        }

        
        public Result getResult() {
            return this.result;
        }

        public static enum Result {
            
            SUCCEED,

            
            DEFAULT,

            
            FAIL;
        }
    }
}
