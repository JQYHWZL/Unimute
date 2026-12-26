// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/living/MobDespawnEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity.living;

import net.neoforged.neoforge.event.EventHooks;
public class MobDespawnEvent extends MobSpawnEvent {
    protected Result result = Result.DEFAULT;

    
    
    public MobDespawnEvent(net.minecraft.class_1308 mob, net.minecraft.class_5425 level) {
        super(mob, level, mob.method_23317(), mob.method_23318(), mob.method_23321());
    }

    
    public void setResult(Result result) {
        this.result = result;
    }

    
    public Result getResult() {
        return this.result;
    }

    public static enum Result {
        
        ALLOW,

        
        DEFAULT,

        
        DENY;
    }
}
