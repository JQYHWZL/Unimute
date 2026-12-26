// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/client/event/sound/PlaySoundEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.client.event.sound;

import net.neoforged.fml.LogicalSide;
import net.neoforged.neoforge.common.NeoForge;
public class PlaySoundEvent extends SoundEvent {
    private final String name;
    private final net.minecraft.class_1113 originalSound;
    
    private net.minecraft.class_1113 sound;

    
    public PlaySoundEvent(net.minecraft.class_1140 manager, net.minecraft.class_1113 sound) {
        super(manager);
        this.originalSound = sound;
        this.name = sound.method_4775().method_12832();
        this.setSound(sound);
    }

    
    public String getName() {
        return name;
    }

    
    public net.minecraft.class_1113 getOriginalSound() {
        return originalSound;
    }

    
    
    public net.minecraft.class_1113 getSound() {
        return sound;
    }

    
    public void setSound( net.minecraft.class_1113 newSound) {
        this.sound = newSound;
    }
}
