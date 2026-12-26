// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/level/BlockDropsEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.level;

import java.util.List;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.common.loot.LootModifier;
public class BlockDropsEvent extends BlockEvent implements ICancellableEvent {
    
    private final net.minecraft.class_2586 blockEntity;
    private final List<net.minecraft.class_1542> drops;
    
    private final net.minecraft.class_1297 breaker;
    private final net.minecraft.class_1799 tool;
    private int experience;

    
    public BlockDropsEvent(net.minecraft.class_3218 level, net.minecraft.class_2338 pos, net.minecraft.class_2680 state,  net.minecraft.class_2586 blockEntity, List<net.minecraft.class_1542> drops,  net.minecraft.class_1297 breaker, net.minecraft.class_1799 tool) {
        super(level, pos, state);
        this.blockEntity = blockEntity;
        this.drops = drops;
        this.breaker = breaker;
        this.tool = tool;

        this.experience = net.minecraft.class_1890.processBlockExperience(level, tool, state.getExpDrop(level, pos, blockEntity, breaker, tool));
    }

    
    public List<net.minecraft.class_1542> getDrops() {
        return this.drops;
    }

    
    
    public net.minecraft.class_2586 getBlockEntity() {
        return blockEntity;
    }

    
    
    public net.minecraft.class_1297 getBreaker() {
        return this.breaker;
    }

    
    public net.minecraft.class_1799 getTool() {
        return this.tool;
    }

    @Override
    public net.minecraft.class_3218 getLevel() {
        return (net.minecraft.class_3218) super.getLevel();
    }

    
    public int getDroppedExperience() {
        return experience;
    }

    
    public void setDroppedExperience(int experience) {
        Preconditions.checkArgument(experience >= 0, "May not set a negative experience drop.");
        this.experience = experience;
    }
}
