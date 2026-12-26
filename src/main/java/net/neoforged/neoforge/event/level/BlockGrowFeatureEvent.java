// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/level/BlockGrowFeatureEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.level;

import net.neoforged.bus.api.ICancellableEvent;
public class BlockGrowFeatureEvent extends LevelEvent implements ICancellableEvent {
    private final net.minecraft.class_5819 rand;
    private final net.minecraft.class_2338 pos;
    
    private net.minecraft.class_6880<net.minecraft.class_2975<?, ?>> feature;

    public BlockGrowFeatureEvent(net.minecraft.class_1936 level, net.minecraft.class_5819 rand, net.minecraft.class_2338 pos,  net.minecraft.class_6880<net.minecraft.class_2975<?, ?>> feature) {
        super(level);
        this.rand = rand;
        this.pos = pos;
        this.feature = feature;
    }

    
    public net.minecraft.class_5819 getRandom() {
        return this.rand;
    }

    
    public net.minecraft.class_2338 getPos() {
        return pos;
    }

    
    
    public net.minecraft.class_6880<net.minecraft.class_2975<?, ?>> getFeature() {
        return feature;
    }

    
    public void setFeature( net.minecraft.class_6880<net.minecraft.class_2975<?, ?>> feature) {
        this.feature = feature;
    }

    
    public void setFeature(net.minecraft.class_5321<net.minecraft.class_2975<?, ?>> featureKey) {
        this.feature = ((net.minecraft.class_1937) this.getLevel()).method_30349().method_30530(net.minecraft.class_7924.field_41239).method_40264(featureKey).orElse(null);
    }
}
