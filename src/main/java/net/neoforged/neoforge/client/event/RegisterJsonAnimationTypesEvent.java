// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/client/event/RegisterJsonAnimationTypesEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.client.event;

import com.google.common.collect.ImmutableMap;
import java.util.HashMap;
import java.util.Map;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.event.IModBusEvent;
import net.neoforged.neoforge.client.entity.animation.AnimationTarget;
public class RegisterJsonAnimationTypesEvent extends Event implements IModBusEvent {
    private final ImmutableMap.Builder<net.minecraft.class_2960, AnimationTarget> targets;
    private final ImmutableMap.Builder<net.minecraft.class_2960, net.minecraft.class_7179.class_7180> interpolations;
    private final Map<net.minecraft.class_2960, AnimationTarget> registeredTargets = new HashMap<>();
    private final Map<net.minecraft.class_2960, net.minecraft.class_7179.class_7180> registeredInterpolations = new HashMap<>();

    
    public RegisterJsonAnimationTypesEvent(
            ImmutableMap.Builder<net.minecraft.class_2960, AnimationTarget> targets,
            ImmutableMap.Builder<net.minecraft.class_2960, net.minecraft.class_7179.class_7180> interpolations) {
        this.targets = targets;
        this.interpolations = interpolations;
    }

    
    public void registerTarget(net.minecraft.class_2960 key, AnimationTarget target) {
        checkDuplicate("target", key, registeredTargets, target);
        targets.put(key, target);
    }

    
    public void registerInterpolation(net.minecraft.class_2960 key, net.minecraft.class_7179.class_7180 interpolation) {
        checkDuplicate("interpolation", key, registeredInterpolations, interpolation);
        interpolations.put(key, interpolation);
    }

    private static <T> void checkDuplicate(String what, net.minecraft.class_2960 key, Map<net.minecraft.class_2960, T> by, T obj) {
        final var prevObj = by.putIfAbsent(key, obj);
        if (prevObj != null) {
            throw new IllegalStateException(
                    "Duplicate " + what + " registration for " + key + ". " +
                            obj + " tried to overwrite " + prevObj + ".");
        }
    }
}
