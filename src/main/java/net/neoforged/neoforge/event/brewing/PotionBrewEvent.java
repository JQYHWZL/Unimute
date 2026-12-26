// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/brewing/PotionBrewEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.brewing;

import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.common.NeoForge;
public abstract class PotionBrewEvent extends Event {
    private net.minecraft.class_2371<net.minecraft.class_1799> stacks;

    protected PotionBrewEvent(net.minecraft.class_2371<net.minecraft.class_1799> stacks) {
        this.stacks = stacks;
    }

    public net.minecraft.class_1799 getItem(int index) {
        if (index < 0 || index >= stacks.size()) return net.minecraft.class_1799.field_8037;
        return stacks.get(index);
    }

    public void setItem(int index, net.minecraft.class_1799 stack) {
        if (index < stacks.size()) {
            stacks.set(index, stack);
        }
    }

    public int getLength() {
        return stacks.size();
    }

    
    public static class Pre extends PotionBrewEvent implements ICancellableEvent {
        public Pre(net.minecraft.class_2371<net.minecraft.class_1799> stacks) {
            super(stacks);
        }
    }

    
    public static class Post extends PotionBrewEvent {
        public Post(net.minecraft.class_2371<net.minecraft.class_1799> stacks) {
            super(stacks);
        }
    }
}
