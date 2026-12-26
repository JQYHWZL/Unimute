// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/village/VillageSiegeEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.village;

import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.common.NeoForge;
public class VillageSiegeEvent extends Event implements ICancellableEvent {
    private final net.minecraft.class_1419 siege;
    private final net.minecraft.class_1937 level;
    private final net.minecraft.class_1657 player;
    private final net.minecraft.class_243 attemptedSpawnPos;

    public VillageSiegeEvent(net.minecraft.class_1419 siege, net.minecraft.class_1937 level, net.minecraft.class_1657 player, net.minecraft.class_243 attemptedSpawnPos) {
        this.siege = siege;
        this.level = level;
        this.player = player;
        this.attemptedSpawnPos = attemptedSpawnPos;
    }

    public net.minecraft.class_1419 getSiege() {
        return siege;
    }

    public net.minecraft.class_1937 getLevel() {
        return level;
    }

    public net.minecraft.class_1657 getPlayer() {
        return player;
    }

    public net.minecraft.class_243 getAttemptedSpawnPos() {
        return attemptedSpawnPos;
    }
}
