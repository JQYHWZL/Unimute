// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/living/MobSplitEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity.living;

import java.util.List;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.event.EventHooks;
public class MobSplitEvent extends Event implements ICancellableEvent {
    protected final net.minecraft.class_1308 parent;
    protected final List<net.minecraft.class_1308> children;

    
    
    public MobSplitEvent(net.minecraft.class_1308 parent, List<net.minecraft.class_1308> children) {
        this.parent = parent;
        this.children = children;
    }

    
    public net.minecraft.class_1308 getParent() {
        return parent;
    }

    
    public List<net.minecraft.class_1308> getChildren() {
        return children;
    }
}
