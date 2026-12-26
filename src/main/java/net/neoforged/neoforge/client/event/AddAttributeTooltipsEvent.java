// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/client/event/AddAttributeTooltipsEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.client.event;

import java.util.function.Consumer;
import net.neoforged.bus.api.Event;
import net.neoforged.neoforge.common.util.AttributeTooltipContext;
import net.neoforged.neoforge.common.util.AttributeUtil;
public class AddAttributeTooltipsEvent extends Event {
    protected final net.minecraft.class_1799 stack;
    protected final Consumer<net.minecraft.class_2561> tooltip;
    protected final AttributeTooltipContext ctx;

    public AddAttributeTooltipsEvent(net.minecraft.class_1799 stack, Consumer<net.minecraft.class_2561> tooltip, AttributeTooltipContext ctx) {
        this.stack = stack;
        this.tooltip = tooltip;
        this.ctx = ctx;
    }

    
    public AttributeTooltipContext getContext() {
        return this.ctx;
    }

    
    public net.minecraft.class_1799 getStack() {
        return this.stack;
    }

    
    public void addTooltipLines(net.minecraft.class_2561... comps) {
        for (net.minecraft.class_2561 comp : comps) {
            this.tooltip.accept(comp);
        }
    }

    
    public boolean shouldShow() {
        return this.stack.method_57379(net.minecraft.class_9334.field_49636, net.minecraft.class_9285.field_49326).comp_2394();
    }
}
