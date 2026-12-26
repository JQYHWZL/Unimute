// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/living/LivingEquipmentChangeEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity.living;

import net.neoforged.neoforge.common.NeoForge;
public class LivingEquipmentChangeEvent extends LivingEvent {
    private final net.minecraft.class_1304 slot;
    private final net.minecraft.class_1799 from;
    private final net.minecraft.class_1799 to;

    public LivingEquipmentChangeEvent(net.minecraft.class_1309 entity, net.minecraft.class_1304 slot, net.minecraft.class_1799 from, net.minecraft.class_1799 to) {
        super(entity);
        this.slot = slot;
        this.from = from;
        this.to = to;
    }

    public net.minecraft.class_1304 getSlot() {
        return this.slot;
    }

    public net.minecraft.class_1799 getFrom() {
        return this.from;
    }

    public net.minecraft.class_1799 getTo() {
        return this.to;
    }
}
