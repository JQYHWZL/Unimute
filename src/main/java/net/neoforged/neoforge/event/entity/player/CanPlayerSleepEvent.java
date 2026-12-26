// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/player/CanPlayerSleepEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity.player;

public class CanPlayerSleepEvent extends PlayerEvent {
    private final net.minecraft.class_2338 pos;
    private final net.minecraft.class_2680 state;

    
    private final net.minecraft.class_1657.class_1658 vanillaProblem;

    
    private net.minecraft.class_1657.class_1658 problem;

    public CanPlayerSleepEvent(net.minecraft.class_3222 player, net.minecraft.class_2338 pos,  net.minecraft.class_1657.class_1658 problem) {
        super(player);
        this.pos = pos;
        this.state = player.method_37908().method_8320(pos);
        this.vanillaProblem = this.problem = problem;
    }

    @Override
    public net.minecraft.class_3222 getEntity() {
        return (net.minecraft.class_3222) super.getEntity();
    }

    public net.minecraft.class_1937 getLevel() {
        return this.getEntity().method_37908();
    }

    public net.minecraft.class_2338 getPos() {
        return pos;
    }

    public net.minecraft.class_2680 getState() {
        return state;
    }

    
    
    public net.minecraft.class_1657.class_1658 getProblem() {
        return this.problem;
    }

    
    public void setProblem( net.minecraft.class_1657.class_1658 problem) {
        this.problem = problem;
    }

    
    
    public net.minecraft.class_1657.class_1658 getVanillaProblem() {
        return vanillaProblem;
    }
}
