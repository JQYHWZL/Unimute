// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/player/PlayerEnchantItemEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity.player;

import java.util.List;
import net.neoforged.neoforge.common.extensions.IItemExtension;
public class PlayerEnchantItemEvent extends PlayerEvent {
    private final net.minecraft.class_1799 enchantedItem;
    private final List<net.minecraft.class_1889> enchantments;

    public PlayerEnchantItemEvent(net.minecraft.class_1657 player, net.minecraft.class_1799 enchantedItem, List<net.minecraft.class_1889> enchantments) {
        super(player);
        this.enchantedItem = enchantedItem;
        this.enchantments = enchantments;
    }

    
    public net.minecraft.class_1799 getEnchantedItem() {
        return enchantedItem;
    }

    
    public List<net.minecraft.class_1889> getEnchantments() {
        return enchantments;
    }
}
