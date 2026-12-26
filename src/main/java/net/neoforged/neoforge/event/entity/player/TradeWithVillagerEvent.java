// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/player/TradeWithVillagerEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity.player;

import net.neoforged.neoforge.common.NeoForge;
public class TradeWithVillagerEvent extends PlayerEvent {
    private final net.minecraft.class_1914 offer;
    private final net.minecraft.class_3988 abstractVillager;

    
    public TradeWithVillagerEvent(net.minecraft.class_1657 player, net.minecraft.class_1914 offer, net.minecraft.class_3988 abstractVillager) {
        super(player);
        this.offer = offer;
        this.abstractVillager = abstractVillager;
    }

    
    public net.minecraft.class_1914 getMerchantOffer() {
        return offer;
    }

    
    public net.minecraft.class_3988 getAbstractVillager() {
        return abstractVillager;
    }
}
