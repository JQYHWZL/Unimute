// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/client/event/RegisterDimensionTransitionScreenEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.client.event;

import com.mojang.datafixers.util.Pair;
import java.util.Map;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.fml.LogicalSide;
import net.neoforged.fml.event.IModBusEvent;
import net.neoforged.neoforge.client.DimensionTransitionScreenManager.ReceivingLevelScreenFactory;
public class RegisterDimensionTransitionScreenEvent extends Event implements IModBusEvent {
    private final Map<Pair<net.minecraft.class_5321<net.minecraft.class_1937>, net.minecraft.class_5321<net.minecraft.class_1937>>, ReceivingLevelScreenFactory> conditionalDimensionEffects;
    private final Map<net.minecraft.class_5321<net.minecraft.class_1937>, ReceivingLevelScreenFactory> toEffects;
    private final Map<net.minecraft.class_5321<net.minecraft.class_1937>, ReceivingLevelScreenFactory> fromEffects;

    
    public RegisterDimensionTransitionScreenEvent(Map<Pair<net.minecraft.class_5321<net.minecraft.class_1937>, net.minecraft.class_5321<net.minecraft.class_1937>>, ReceivingLevelScreenFactory> conditionalDimensionEffects,
            Map<net.minecraft.class_5321<net.minecraft.class_1937>, ReceivingLevelScreenFactory> toEffects,
            Map<net.minecraft.class_5321<net.minecraft.class_1937>, ReceivingLevelScreenFactory> fromEffects) {
        this.conditionalDimensionEffects = conditionalDimensionEffects;
        this.toEffects = toEffects;
        this.fromEffects = fromEffects;
    }

    
    public boolean registerIncomingEffect(net.minecraft.class_5321<net.minecraft.class_1937> dimension, ReceivingLevelScreenFactory screen) {
        return this.toEffects.putIfAbsent(dimension, screen) == null;
    }

    
    public boolean registerOutgoingEffect(net.minecraft.class_5321<net.minecraft.class_1937> dimension, ReceivingLevelScreenFactory screen) {
        return this.fromEffects.putIfAbsent(dimension, screen) == null;
    }

    
    public boolean registerConditionalEffect(net.minecraft.class_5321<net.minecraft.class_1937> toDimension, net.minecraft.class_5321<net.minecraft.class_1937> fromDimension, ReceivingLevelScreenFactory screen) {
        return this.conditionalDimensionEffects.putIfAbsent(Pair.of(toDimension, fromDimension), screen) == null;
    }
}
