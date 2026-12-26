// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/AnvilUpdateEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event;

import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
public class AnvilUpdateEvent extends Event implements ICancellableEvent {
    private final net.minecraft.class_1799 left;
    private final net.minecraft.class_1799 right;
    private final String name;
    private net.minecraft.class_1799 output;
    private long cost;
    private int materialCost;
    private final net.minecraft.class_1657 player;

    public AnvilUpdateEvent(net.minecraft.class_1799 left, net.minecraft.class_1799 right, String name, long cost, net.minecraft.class_1657 player) {
        this.left = left;
        this.right = right;
        this.output = net.minecraft.class_1799.field_8037;
        this.name = name;
        this.player = player;
        this.setCost(cost);
        this.setMaterialCost(0);
    }

    
    public net.minecraft.class_1799 getLeft() {
        return left;
    }

    
    public net.minecraft.class_1799 getRight() {
        return right;
    }

    
    
    public String getName() {
        return name;
    }

    
    public net.minecraft.class_1799 getOutput() {
        return output;
    }

    
    public void setOutput(net.minecraft.class_1799 output) {
        this.output = output;
    }

    
    public long getCost() {
        return cost;
    }

    
    public void setCost(long cost) {
        this.cost = cost;
    }

    
    public int getMaterialCost() {
        return materialCost;
    }

    
    public void setMaterialCost(int materialCost) {
        this.materialCost = materialCost;
    }

    
    public net.minecraft.class_1657 getPlayer() {
        return this.player;
    }
}
