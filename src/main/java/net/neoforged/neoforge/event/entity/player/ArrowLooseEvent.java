// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/player/ArrowLooseEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity.player;

import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.common.NeoForge;
public class ArrowLooseEvent extends PlayerEvent implements ICancellableEvent {
    private final net.minecraft.class_1799 bow;
    private final net.minecraft.class_1937 level;
    private final boolean hasAmmo;
    private int charge;

    public ArrowLooseEvent(net.minecraft.class_1657 player, net.minecraft.class_1799 bow, net.minecraft.class_1937 level, int charge, boolean hasAmmo) {
        super(player);
        this.bow = bow;
        this.level = level;
        this.charge = charge;
        this.hasAmmo = hasAmmo;
    }

    public net.minecraft.class_1799 getBow() {
        return this.bow;
    }

    public net.minecraft.class_1937 getLevel() {
        return this.level;
    }

    public boolean hasAmmo() {
        return this.hasAmmo;
    }

    public int getCharge() {
        return this.charge;
    }

    public void setCharge(int charge) {
        this.charge = charge;
    }
}
