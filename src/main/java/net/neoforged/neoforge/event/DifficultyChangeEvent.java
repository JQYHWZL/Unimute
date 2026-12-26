// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/DifficultyChangeEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event;

import net.neoforged.bus.api.Event;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.NeoForge;
public class DifficultyChangeEvent extends Event {
    private final net.minecraft.class_1267 difficulty;
    private final net.minecraft.class_1267 oldDifficulty;

    public DifficultyChangeEvent(net.minecraft.class_1267 difficulty, net.minecraft.class_1267 oldDifficulty) {
        this.difficulty = difficulty;
        this.oldDifficulty = oldDifficulty;
    }

    public net.minecraft.class_1267 getDifficulty() {
        return difficulty;
    }

    public net.minecraft.class_1267 getOldDifficulty() {
        return oldDifficulty;
    }
}
