// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/level/SleepFinishedTimeEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.level;

public class SleepFinishedTimeEvent extends LevelEvent {
    private long newTime;
    private final long minTime;

    public SleepFinishedTimeEvent(net.minecraft.class_3218 level, long newTime, long minTime) {
        super(level);
        this.newTime = newTime;
        this.minTime = minTime;
    }

    
    public long getNewTime() {
        return newTime;
    }

    
    public boolean setTimeAddition(long newTimeIn) {
        if (minTime > newTimeIn)
            return false;
        this.newTime = newTimeIn;
        return true;
    }
}
