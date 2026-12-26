// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/EntityAttributeModificationEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity;

import com.google.common.collect.ImmutableList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.event.IModBusEvent;
public class EntityAttributeModificationEvent extends Event implements IModBusEvent {
    private final Map<net.minecraft.class_1299<? extends net.minecraft.class_1309>, net.minecraft.class_5132.class_5133> entityAttributes;
    private final List<net.minecraft.class_1299<? extends net.minecraft.class_1309>> entityTypes;

    @SuppressWarnings("unchecked")
    public EntityAttributeModificationEvent(Map<net.minecraft.class_1299<? extends net.minecraft.class_1309>, net.minecraft.class_5132.class_5133> mapIn) {
        this.entityAttributes = mapIn;
        this.entityTypes = ImmutableList.copyOf(
                net.minecraft.class_7923.field_41177.method_10220()
                        .filter(net.minecraft.class_5135::method_26875)
                        .map(entityType -> (net.minecraft.class_1299<? extends net.minecraft.class_1309>) entityType)
                        .collect(Collectors.toList()));
    }

    public void add(net.minecraft.class_1299<? extends net.minecraft.class_1309> entityType, net.minecraft.class_6880<net.minecraft.class_1320> attribute, double value) {
        net.minecraft.class_5132.class_5133 attributes = entityAttributes.computeIfAbsent(entityType,
                (type) -> new net.minecraft.class_5132.class_5133());
        attributes.method_26868(attribute, value);
    }

    public void add(net.minecraft.class_1299<? extends net.minecraft.class_1309> entityType, net.minecraft.class_6880<net.minecraft.class_1320> attribute) {
        add(entityType, attribute, attribute.comp_349().method_6169());
    }

    public boolean has(net.minecraft.class_1299<? extends net.minecraft.class_1309> entityType, net.minecraft.class_6880<net.minecraft.class_1320> attribute) {
        net.minecraft.class_5132 globalMap = net.minecraft.class_5135.method_26873(entityType);
        return globalMap.method_27310(attribute) || entityAttributes.containsKey(entityType);
    }

    public List<net.minecraft.class_1299<? extends net.minecraft.class_1309>> getTypes() {
        return entityTypes;
    }
}
