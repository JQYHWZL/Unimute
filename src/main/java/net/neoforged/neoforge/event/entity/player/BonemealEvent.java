// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/player/BonemealEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity.player;

import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
public class BonemealEvent extends Event implements ICancellableEvent {
    
    private final net.minecraft.class_1657 player;
    private final net.minecraft.class_1937 level;
    private final net.minecraft.class_2338 pos;
    private final net.minecraft.class_2680 state;
    private final net.minecraft.class_1799 stack;
    private final boolean isValidBonemealTarget;
    private boolean isSuccess = false;

    public BonemealEvent( net.minecraft.class_1657 player, net.minecraft.class_1937 level, net.minecraft.class_2338 pos, net.minecraft.class_2680 state, net.minecraft.class_1799 stack) {
        this.player = player;
        this.level = level;
        this.pos = pos;
        this.state = state;
        this.stack = stack;
        this.isValidBonemealTarget = state.getBlock() instanceof net.minecraft.class_2256 bonemealable && bonemealable.isValidBonemealTarget(level, pos, state);
    }

    
    
    public net.minecraft.class_1657 getPlayer() {
        return this.player;
    }

    
    public net.minecraft.class_1937 getLevel() {
        return this.level;
    }

    
    public net.minecraft.class_2338 getPos() {
        return this.pos;
    }

    
    public net.minecraft.class_2680 getState() {
        return this.state;
    }

    
    public net.minecraft.class_1799 getStack() {
        return this.stack;
    }

    
    public boolean isValidBonemealTarget() {
        return this.isValidBonemealTarget;
    }

    
    public void setSuccessful(boolean success) {
        this.isSuccess = success;
        this.setCanceled(true);
    }

    
    public boolean isSuccessful() {
        return this.isSuccess;
    }
}
