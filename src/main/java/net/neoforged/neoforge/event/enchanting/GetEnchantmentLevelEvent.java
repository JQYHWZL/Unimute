// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/enchanting/GetEnchantmentLevelEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.enchanting;

import java.util.Optional;
import net.neoforged.bus.api.Event;
import net.neoforged.neoforge.common.extensions.IItemStackExtension;
public class GetEnchantmentLevelEvent extends Event {
    protected final net.minecraft.class_1799 stack;
    protected final ItemEnchantments.Mutable enchantments;
    
    protected final net.minecraft.class_6880<net.minecraft.class_1887> targetEnchant;
    protected final RegistryLookup<net.minecraft.class_1887> lookup;

    public GetEnchantmentLevelEvent(net.minecraft.class_1799 stack, ItemEnchantments.Mutable enchantments,  net.minecraft.class_6880<net.minecraft.class_1887> targetEnchant, RegistryLookup<net.minecraft.class_1887> lookup) {
        this.stack = stack;
        this.enchantments = enchantments;
        this.targetEnchant = targetEnchant;
        this.lookup = lookup;
    }

    
    public net.minecraft.class_1799 getStack() {
        return this.stack;
    }

    
    public ItemEnchantments.Mutable getEnchantments() {
        return this.enchantments;
    }

    
    
    public net.minecraft.class_6880<net.minecraft.class_1887> getTargetEnchant() {
        return this.targetEnchant;
    }

    
    public boolean isTargetting(net.minecraft.class_6880<net.minecraft.class_1887> ench) {
        return this.targetEnchant == null || this.targetEnchant.is(ench);
    }

    
    public boolean isTargetting(net.minecraft.class_5321<net.minecraft.class_1887> ench) {
        return this.targetEnchant == null || this.targetEnchant.is(ench);
    }

    
    public Optional<net.minecraft.class_6880.class_6883<net.minecraft.class_1887>> getHolder(net.minecraft.class_5321<net.minecraft.class_1887> key) {
        return this.lookup.get(key);
    }

    
    public RegistryLookup<net.minecraft.class_1887> getLookup() {
        return lookup;
    }
}
