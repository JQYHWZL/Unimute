// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/player/PlayerWakeUpEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity.player;

public class PlayerWakeUpEvent extends PlayerEvent {
    private final boolean wakeImmediately;

    private final boolean updateLevel;

    public PlayerWakeUpEvent(net.minecraft.class_1657 player, boolean wakeImmediately, boolean updateLevel) {
        super(player);
        this.wakeImmediately = wakeImmediately;
        this.updateLevel = updateLevel;
    }

    
    public boolean wakeImmediately() {
        return wakeImmediately;
    }

    
    public boolean updateLevel() {
        return updateLevel;
    }
}
