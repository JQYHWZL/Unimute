// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/client/event/GatherEffectScreenTooltipsEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.client.event;

import java.util.ArrayList;
import java.util.List;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.Event;
public class GatherEffectScreenTooltipsEvent extends Event {
    protected final net.minecraft.class_485<?> screen;
    protected final net.minecraft.class_1293 effectInst;
    protected final List<net.minecraft.class_2561> tooltip;

    public GatherEffectScreenTooltipsEvent(net.minecraft.class_485<?> screen, net.minecraft.class_1293 effectInst, List<net.minecraft.class_2561> tooltip) {
        this.screen = screen;
        this.effectInst = effectInst;
        this.tooltip = new ArrayList<>(tooltip);
    }

    
    public net.minecraft.class_485<?> getScreen() {
        return this.screen;
    }

    
    public net.minecraft.class_1293 getEffectInstance() {
        return this.effectInst;
    }

    
    public List<net.minecraft.class_2561> getTooltip() {
        return this.tooltip;
    }
}
