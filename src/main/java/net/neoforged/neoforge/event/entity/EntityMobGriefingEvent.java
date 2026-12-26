// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/EntityMobGriefingEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity;

public class EntityMobGriefingEvent extends EntityEvent {
    private final boolean isMobGriefingEnabled;
    private boolean canGrief;

    public EntityMobGriefingEvent(net.minecraft.class_1937 level, net.minecraft.class_1297 entity) {
        super(entity);
        this.isMobGriefingEnabled = level.method_8450().method_8355(net.minecraft.class_1928.field_19388);
        this.canGrief = this.isMobGriefingEnabled;
    }

    
    public boolean isMobGriefingEnabled() {
        return this.isMobGriefingEnabled;
    }

    
    public void setCanGrief(boolean canGrief) {
        this.canGrief = canGrief;
    }

    
    public boolean canGrief() {
        return this.canGrief;
    }
}
