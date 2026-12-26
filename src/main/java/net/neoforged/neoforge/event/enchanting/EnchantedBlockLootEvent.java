// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/enchanting/EnchantedBlockLootEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.enchanting;

import com.google.common.base.Preconditions;
import net.neoforged.neoforge.event.level.BlockEvent;
public class EnchantedBlockLootEvent extends BlockEvent {
    private final net.minecraft.class_1799 tool;
    private final net.minecraft.class_6880<net.minecraft.class_1887> enchantment;
    private int enchantmentLevel;
    private final  net.minecraft.class_1297 entity;

    
    public EnchantedBlockLootEvent(net.minecraft.class_3218 level, net.minecraft.class_2338 pos, net.minecraft.class_2680 state, net.minecraft.class_1799 tool, net.minecraft.class_6880<net.minecraft.class_1887> enchantment, int enchantmentLevel,  net.minecraft.class_1297 entity) {
        super(level, pos, state);
        this.tool = tool;
        this.enchantment = enchantment;
        this.enchantmentLevel = enchantmentLevel;
        this.entity = entity;
    }

    
    public net.minecraft.class_1799 getTool() {
        return tool;
    }

    public net.minecraft.class_6880<net.minecraft.class_1887> getEnchantment() {
        return this.enchantment;
    }

    public int getEnchantmentLevel() {
        return this.enchantmentLevel;
    }

    
    public void setEnchantmentLevel(int enchantmentLevel) {
        Preconditions.checkArgument(enchantmentLevel >= 0, "net.minecraft.class_1887 level cannot be negative");
        this.enchantmentLevel = enchantmentLevel;
    }

    
    
    public net.minecraft.class_1297 getEntity() {
        return entity;
    }
}
