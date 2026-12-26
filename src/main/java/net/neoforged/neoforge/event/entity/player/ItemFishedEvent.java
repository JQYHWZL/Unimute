// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/player/ItemFishedEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity.player;

import com.google.common.base.Preconditions;
import java.util.List;
import net.neoforged.bus.api.ICancellableEvent;
public class ItemFishedEvent extends PlayerEvent implements ICancellableEvent {
    private final net.minecraft.class_2371<net.minecraft.class_1799> stacks = net.minecraft.class_2371.method_10211();
    private final net.minecraft.class_1536 hook;
    private int rodDamage;

    public ItemFishedEvent(List<net.minecraft.class_1799> stacks, int rodDamage, net.minecraft.class_1536 hook) {
        super(hook.method_6947());
        this.stacks.addAll(stacks);
        this.rodDamage = rodDamage;
        this.hook = hook;
    }

    
    public int getRodDamage() {
        return rodDamage;
    }

    
    public void damageRodBy(int rodDamage) {
        Preconditions.checkArgument(rodDamage >= 0);
        this.rodDamage = rodDamage;
    }

    
    public net.minecraft.class_2371<net.minecraft.class_1799> getDrops() {
        return stacks;
    }

    
    public net.minecraft.class_1536 getHookEntity() {
        return hook;
    }
}
