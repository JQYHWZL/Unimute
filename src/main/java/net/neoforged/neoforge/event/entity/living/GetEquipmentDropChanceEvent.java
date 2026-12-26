// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/living/GetEquipmentDropChanceEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity.living;

import org.apache.commons.lang3.mutable.MutableFloat;
public class GetEquipmentDropChanceEvent extends LivingEvent {
    private final net.minecraft.class_3218 level;
    private final net.minecraft.class_1282 killingBlow;
    private final MutableFloat chance;
    private final float originalChance;
    
    private final net.minecraft.class_1304 slot;

    
    public GetEquipmentDropChanceEvent(net.minecraft.class_3218 level, net.minecraft.class_1309 entity, net.minecraft.class_1282 killingBlow, MutableFloat chance, float originalChance,  net.minecraft.class_1304 slot) {
        super(entity);
        this.level = level;
        this.killingBlow = killingBlow;
        this.chance = chance;
        this.originalChance = originalChance;
        this.slot = slot;
    }

    public net.minecraft.class_3218 getLevel() {
        return level;
    }

    
    public net.minecraft.class_1282 getKillingBlow() {
        return killingBlow;
    }

    
    public float getOriginalChance() {
        return originalChance;
    }

    
    public boolean isPreserved() {
        return originalChance > 1.0f;
    }

    
    public float getChance() {
        return chance.floatValue();
    }

    
    public void setChance(float chance) {
        this.chance.setValue(chance);
    }

    
    public  net.minecraft.class_1304 getSlot() {
        return slot;
    }

    
    public net.minecraft.class_1799 getStack() {
        return slot == null ? net.minecraft.class_1799.field_8037 : getEntity().method_6118(slot);
    }
}
