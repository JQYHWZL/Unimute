// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/client/event/sound/PlaySoundSourceEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.client.event.sound;

import net.neoforged.fml.LogicalSide;
import net.neoforged.neoforge.client.event.sound.SoundEvent.SoundSourceEvent;
import net.neoforged.neoforge.common.NeoForge;
public class PlaySoundSourceEvent extends SoundSourceEvent {
    
    public PlaySoundSourceEvent(net.minecraft.class_1140 engine, net.minecraft.class_1113 sound, net.minecraft.class_4224 channel) {
        super(engine, sound, channel);
    }
}
