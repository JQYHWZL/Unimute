// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/enchanting/GetEnchantmentLevelEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.enchanting;

import java.util.Optional;
import net.neoforged.bus.api.Event;
public class GetEnchantmentLevelEvent extends Event {
    protected final net.minecraft.class_1799 stack;
    protected final net.minecraft.class_9304.class_9305 enchantments;
    
    protected final net.minecraft.class_6880<net.minecraft.class_1887> targetEnchant;
    protected final net.minecraft.class_7225.class_7226<net.minecraft.class_1887> lookup;

    public GetEnchantmentLevelEvent(net.minecraft.class_1799 stack, net.minecraft.class_9304.class_9305 enchantments,  net.minecraft.class_6880<net.minecraft.class_1887> targetEnchant, net.minecraft.class_7225.class_7226<net.minecraft.class_1887> lookup) {
        this.stack = stack;
        this.enchantments = enchantments;
        this.targetEnchant = targetEnchant;
        this.lookup = lookup;
    }

    
    public net.minecraft.class_1799 getStack() {
        return this.stack;
    }

    
    public net.minecraft.class_9304.class_9305 getEnchantments() {
        return this.enchantments;
    }

    
    
    public net.minecraft.class_6880<net.minecraft.class_1887> getTargetEnchant() {
        return this.targetEnchant;
    }

    
    public boolean isTargetting(net.minecraft.class_6880<net.minecraft.class_1887> ench) {
        return this.targetEnchant == null || this.targetEnchant.method_55838(ench);
    }

    
    public boolean isTargetting(net.minecraft.class_5321<net.minecraft.class_1887> ench) {
        return this.targetEnchant == null || this.targetEnchant.method_40225(ench);
    }

    
    public Optional<net.minecraft.class_6880.class_6883<net.minecraft.class_1887>> getHolder(net.minecraft.class_5321<net.minecraft.class_1887> key) {
        return this.lookup.method_46746(key);
    }

    
    public net.minecraft.class_7225.class_7226<net.minecraft.class_1887> getLookup() {
        return lookup;
    }
}
