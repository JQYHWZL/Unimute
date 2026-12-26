// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/player/PlayerFlyableFallEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity.player;

public class PlayerFlyableFallEvent extends PlayerEvent {
    private float distance;
    private float multiplier;

    public PlayerFlyableFallEvent(net.minecraft.class_1657 player, float distance, float multiplier) {
        super(player);
        this.distance = distance;
        this.multiplier = multiplier;
    }

    public float getDistance() {
        return distance;
    }

    public void setDistance(float distance) {
        this.distance = distance;
    }

    public float getMultiplier() {
        return multiplier;
    }

    public void setMultiplier(float multiplier) {
        this.multiplier = multiplier;
    }
}
