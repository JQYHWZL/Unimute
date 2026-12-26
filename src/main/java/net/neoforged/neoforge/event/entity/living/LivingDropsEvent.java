// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/living/LivingDropsEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity.living;

import java.util.Collection;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.NeoForge;
public class LivingDropsEvent extends LivingEvent implements ICancellableEvent {
    private final net.minecraft.class_1282 source;
    private final Collection<net.minecraft.class_1542> drops;
    private final boolean recentlyHit;

    public LivingDropsEvent(net.minecraft.class_1309 entity, net.minecraft.class_1282 source, Collection<net.minecraft.class_1542> drops, boolean recentlyHit) {
        super(entity);
        this.source = source;
        this.drops = drops;
        this.recentlyHit = recentlyHit;
    }

    public net.minecraft.class_1282 getSource() {
        return source;
    }

    public Collection<net.minecraft.class_1542> getDrops() {
        return drops;
    }

    public boolean isRecentlyHit() {
        return recentlyHit;
    }
}
