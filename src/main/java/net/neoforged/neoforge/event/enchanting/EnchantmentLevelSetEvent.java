// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/enchanting/EnchantmentLevelSetEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.enchanting;

public class EnchantmentLevelSetEvent extends net.neoforged.bus.api.Event {
    private final net.minecraft.class_1937 level;
    private final net.minecraft.class_2338 pos;
    private final int enchantRow;
    private final int power;
    private final net.minecraft.class_1799 itemStack;
    private final int originalLevel;
    private int enchantLevel;

    public EnchantmentLevelSetEvent(net.minecraft.class_1937 level, net.minecraft.class_2338 pos, int enchantRow, int power, net.minecraft.class_1799 itemStack, int enchantLevel) {
        this.level = level;
        this.pos = pos;
        this.enchantRow = enchantRow;
        this.power = power;
        this.itemStack = itemStack;
        this.originalLevel = enchantLevel;
        this.enchantLevel = enchantLevel;
    }

    
    public net.minecraft.class_1937 getLevel() {
        return level;
    }

    
    public net.minecraft.class_2338 getPos() {
        return pos;
    }

    
    public int getEnchantRow() {
        return enchantRow;
    }

    
    public int getPower() {
        return power;
    }

    
    public net.minecraft.class_1799 getItem() {
        return itemStack;
    }

    
    public int getOriginalLevel() {
        return originalLevel;
    }

    
    public int getEnchantLevel() {
        return enchantLevel;
    }

    
    public void setEnchantLevel(int level) {
        this.enchantLevel = level;
    }
}
