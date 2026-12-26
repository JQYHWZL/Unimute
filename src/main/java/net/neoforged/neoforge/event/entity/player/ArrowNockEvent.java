// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/player/ArrowNockEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity.player;

import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.common.NeoForge;
public class ArrowNockEvent extends PlayerEvent implements ICancellableEvent {
    private final net.minecraft.class_1799 bow;
    private final net.minecraft.class_1268 hand;
    private final net.minecraft.class_1937 level;
    private final boolean hasAmmo;
    private net.minecraft.class_1271<net.minecraft.class_1799> action;

    public ArrowNockEvent(net.minecraft.class_1657 player, net.minecraft.class_1799 item, net.minecraft.class_1268 hand, net.minecraft.class_1937 level, boolean hasAmmo) {
        super(player);
        this.bow = item;
        this.hand = hand;
        this.level = level;
        this.hasAmmo = hasAmmo;
    }

    public net.minecraft.class_1799 getBow() {
        return this.bow;
    }

    public net.minecraft.class_1937 getLevel() {
        return this.level;
    }

    public net.minecraft.class_1268 getHand() {
        return this.hand;
    }

    public boolean hasAmmo() {
        return this.hasAmmo;
    }

    public net.minecraft.class_1271<net.minecraft.class_1799> getAction() {
        return this.action;
    }

    public void setAction(net.minecraft.class_1271<net.minecraft.class_1799> action) {
        this.action = action;
    }
}
