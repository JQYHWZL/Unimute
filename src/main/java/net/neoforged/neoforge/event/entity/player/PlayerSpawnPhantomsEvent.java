// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/player/PlayerSpawnPhantomsEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity.player;

public class PlayerSpawnPhantomsEvent extends PlayerEvent {
    private int phantomsToSpawn;
    private Result result = Result.DEFAULT;

    public PlayerSpawnPhantomsEvent(net.minecraft.class_1657 player, int phantomsToSpawn) {
        super(player);
        this.phantomsToSpawn = phantomsToSpawn;
    }

    
    public int getPhantomsToSpawn() {
        return phantomsToSpawn;
    }

    
    public void setPhantomsToSpawn(int phantomsToSpawn) {
        this.phantomsToSpawn = phantomsToSpawn;
    }

    
    public void setResult(Result result) {
        this.result = result;
    }

    
    public Result getResult() {
        return result;
    }

    
    public boolean shouldSpawnPhantoms(net.minecraft.class_3218 level, net.minecraft.class_2338 pos) {
        if (this.getResult() == Result.ALLOW) {
            return true;
        }
        return this.getResult() == Result.DEFAULT && (!level.method_8597().comp_642() || pos.method_10264() >= level.method_8615() && level.method_8311(pos));
    }

    
    public static enum Result {
        
        ALLOW,

        
        DEFAULT,

        
        DENY;
    }
}
