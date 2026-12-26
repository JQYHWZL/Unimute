// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/player/AnvilRepairEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity.player;

public class AnvilRepairEvent extends PlayerEvent {
    private final net.minecraft.class_1799 left; 
    private final net.minecraft.class_1799 right; 
    private final net.minecraft.class_1799 output; 
    private float breakChance; 

    public AnvilRepairEvent(net.minecraft.class_1657 player, net.minecraft.class_1799 left, net.minecraft.class_1799 right, net.minecraft.class_1799 output) {
        super(player);
        this.output = output;
        this.left = left;
        this.right = right;
        this.setBreakChance(0.12f);
    }

    
    public net.minecraft.class_1799 getOutput() {
        return output;
    }

    
    public net.minecraft.class_1799 getLeft() {
        return left;
    }

    
    public net.minecraft.class_1799 getRight() {
        return right;
    }

    public float getBreakChance() {
        return breakChance;
    }

    public void setBreakChance(float breakChance) {
        this.breakChance = breakChance;
    }
}
