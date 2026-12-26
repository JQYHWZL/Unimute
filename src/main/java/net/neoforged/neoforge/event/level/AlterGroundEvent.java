// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/level/AlterGroundEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.level;

import java.util.Collections;
import java.util.ConcurrentModificationException;
import java.util.List;
import java.util.Objects;
import net.neoforged.bus.api.Event;
import net.neoforged.neoforge.common.NeoForge;
public class AlterGroundEvent extends Event {
    private final net.minecraft.class_4662.class_7402 ctx;
    private final List<net.minecraft.class_2338> positions;

    private StateProvider provider;

    
    
    public AlterGroundEvent(net.minecraft.class_4662.class_7402 ctx, List<net.minecraft.class_2338> positions, StateProvider provider) {
        this.ctx = ctx;
        this.positions = Collections.unmodifiableList(positions);
        this.provider = provider;
    }

    
    public net.minecraft.class_4662.class_7402 getContext() {
        return this.ctx;
    }

    
    public List<net.minecraft.class_2338> getPositions() {
        return positions;
    }

    
    public StateProvider getStateProvider() {
        return this.provider;
    }

    
    public void setStateProvider(StateProvider provider) {
        this.provider = Objects.requireNonNull(provider);
    }

    @FunctionalInterface
    public interface StateProvider {
        
        net.minecraft.class_2680 getState(net.minecraft.class_5819 random, net.minecraft.class_2338 state);
    }
}
