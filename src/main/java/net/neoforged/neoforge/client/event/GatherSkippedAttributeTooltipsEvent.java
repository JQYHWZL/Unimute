// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/client/event/GatherSkippedAttributeTooltipsEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.client.event;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;
import net.neoforged.bus.api.Event;
import net.neoforged.neoforge.common.util.AttributeTooltipContext;
public class GatherSkippedAttributeTooltipsEvent extends Event {
    protected final net.minecraft.class_1799 stack;
    protected final AttributeTooltipContext ctx;

    
    private Set<net.minecraft.class_2960> skippedIds = null;

    
    private Set<net.minecraft.class_9274> skippedGroups = null;

    private boolean skipAll = false;

    public GatherSkippedAttributeTooltipsEvent(net.minecraft.class_1799 stack, AttributeTooltipContext ctx) {
        this.stack = stack;
        this.ctx = ctx;

    }

    
    public AttributeTooltipContext getContext() {
        return this.ctx;
    }

    
    public net.minecraft.class_1799 getStack() {
        return this.stack;
    }

    
    public void skipId(net.minecraft.class_2960 id) {
        this.getSkippedIds().add(id);
    }

    
    public void skipGroup(net.minecraft.class_9274 group) {
        this.getSkippedGroups().add(group);
    }

    
    public boolean isSkipped(net.minecraft.class_2960 id) {
        return this.skipAll || (this.skippedIds != null && this.skippedIds.contains(id));
    }

    
    public boolean isSkipped(net.minecraft.class_9274 group) {
        return this.skipAll || (this.skippedGroups != null && this.skippedGroups.contains(group));
    }

    
    public void setSkipAll(boolean skip) {
        this.skipAll = skip;
    }

    
    public boolean isSkippingAll() {
        return this.skipAll;
    }

    
    protected Set<net.minecraft.class_2960> getSkippedIds() {
        if (this.skippedIds == null) {
            this.skippedIds = new HashSet<>();
        }
        return this.skippedIds;
    }

    
    protected Set<net.minecraft.class_9274> getSkippedGroups() {
        if (this.skippedGroups == null) {
            this.skippedGroups = EnumSet.noneOf(net.minecraft.class_9274.class);
        }
        return this.skippedGroups;
    }
}
