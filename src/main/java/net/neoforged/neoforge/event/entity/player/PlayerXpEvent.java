// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/player/PlayerXpEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity.player;

import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.common.NeoForge;
public abstract class PlayerXpEvent extends PlayerEvent {
    public PlayerXpEvent(net.minecraft.class_1657 player) {
        super(player);
    }

    
    public static class PickupXp extends PlayerXpEvent implements ICancellableEvent {
        private final net.minecraft.class_1303 orb;

        public PickupXp(net.minecraft.class_1657 player, net.minecraft.class_1303 orb) {
            super(player);
            this.orb = orb;
        }

        public net.minecraft.class_1303 getOrb() {
            return orb;
        }
    }

    
    public static class XpChange extends PlayerXpEvent implements ICancellableEvent {
        private int amount;

        public XpChange(net.minecraft.class_1657 player, int amount) {
            super(player);
            this.amount = amount;
        }

        public int getAmount() {
            return this.amount;
        }

        public void setAmount(int amount) {
            this.amount = amount;
        }
    }

    
    public static class LevelChange extends PlayerXpEvent implements ICancellableEvent {
        private int levels;

        public LevelChange(net.minecraft.class_1657 player, int levels) {
            super(player);
            this.levels = levels;
        }

        public int getLevels() {
            return this.levels;
        }

        public void setLevels(int levels) {
            this.levels = levels;
        }
    }
}
