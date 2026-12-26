// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/enchanting/EnchantedEntityLootEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.enchanting;

import com.google.common.base.Preconditions;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
public class EnchantedEntityLootEvent extends LivingEvent {
    private final net.minecraft.class_1282 damageSource;
    private final net.minecraft.class_6880<net.minecraft.class_1887> enchantment;
    private int enchantmentLevel;

    
    public EnchantedEntityLootEvent(net.minecraft.class_1309 entity, net.minecraft.class_1282 damageSource, net.minecraft.class_6880<net.minecraft.class_1887> enchantment, int enchantmentLevel) {
        super(entity);
        this.damageSource = damageSource;
        this.enchantment = enchantment;
        this.enchantmentLevel = enchantmentLevel;
    }

    
    @Override
    public net.minecraft.class_1309 getEntity() {
        return super.getEntity();
    }

    public net.minecraft.class_1282 getDamageSource() {
        return this.damageSource;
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

    
    public  net.minecraft.class_1297 getAttacker() {
        return this.damageSource.method_5529();
    }
}
