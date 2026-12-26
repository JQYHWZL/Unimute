// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/living/ArmorHurtEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity.living;

import java.util.EnumMap;
import java.util.Map;
import net.neoforged.bus.api.ICancellableEvent;
public class ArmorHurtEvent extends LivingEvent implements ICancellableEvent {
    public static class ArmorEntry {
        public net.minecraft.class_1799 armorItemStack;
        public final float originalDamage;
        public float newDamage;

        public ArmorEntry(net.minecraft.class_1799 armorStack, float damageIn) {
            this.armorItemStack = armorStack;
            this.originalDamage = damageIn;
            this.newDamage = damageIn;
        }
    }

    private final net.minecraft.class_1282 source;
    private final EnumMap<net.minecraft.class_1304, ArmorEntry> armorEntries;

    
    public ArmorHurtEvent(EnumMap<net.minecraft.class_1304, ArmorEntry> armorMap, net.minecraft.class_1309 player, net.minecraft.class_1282 source) {
        super(player);
        this.armorEntries = armorMap;
        this.source = source;
    }

    
    public net.minecraft.class_1799 getArmorItemStack(net.minecraft.class_1304 slot) {
        return armorEntries.containsKey(slot) ? armorEntries.get(slot).armorItemStack : net.minecraft.class_1799.field_8037;
    }

    
    public Float getOriginalDamage(net.minecraft.class_1304 slot) {
        return armorEntries.containsKey(slot) ? armorEntries.get(slot).originalDamage : 0f;
    }

    
    public Float getNewDamage(net.minecraft.class_1304 slot) {
        return armorEntries.containsKey(slot) ? armorEntries.get(slot).newDamage : 0f;
    }

    
    public void setNewDamage(net.minecraft.class_1304 slot, float damage) {
        if (this.armorEntries.containsKey(slot)) this.armorEntries.get(slot).newDamage = damage;
    }

    
    public Map<net.minecraft.class_1304, ArmorEntry> getArmorMap() {
        return armorEntries;
    }

    
    public net.minecraft.class_1282 getDamageSource() {
        return source;
    }
}
