// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/PlayLevelSoundEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event;

import java.util.Objects;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.common.NeoForge;
public class PlayLevelSoundEvent extends Event implements ICancellableEvent {
    private final net.minecraft.class_1937 level;
    private final float originalVolume;
    private final float originalPitch;
    private net.minecraft.class_6880<net.minecraft.class_3414> sound;
    private net.minecraft.class_3419 source;
    private float newVolume;
    private float newPitch;

    public PlayLevelSoundEvent(net.minecraft.class_1937 level, net.minecraft.class_6880<net.minecraft.class_3414> sound, net.minecraft.class_3419 source, float volume, float pitch) {
        this.level = level;
        this.sound = sound;
        this.source = source;
        this.originalVolume = volume;
        this.originalPitch = pitch;
        this.newVolume = volume;
        this.newPitch = pitch;
    }

    
    public net.minecraft.class_1937 getLevel() {
        return this.level;
    }

    
    
    public net.minecraft.class_6880<net.minecraft.class_3414> getSound() {
        return this.sound;
    }

    
    public void setSound( net.minecraft.class_6880<net.minecraft.class_3414> sound) {
        this.sound = sound;
    }

    
    public net.minecraft.class_3419 getSource() {
        return this.source;
    }

    
    public void setSource(net.minecraft.class_3419 source) {
        Objects.requireNonNull(source, "Sound source cannot be null");
        this.source = source;
    }

    
    public float getOriginalVolume() {
        return this.originalVolume;
    }

    
    public float getOriginalPitch() {
        return this.originalPitch;
    }

    
    public float getNewVolume() {
        return this.newVolume;
    }

    
    public void setNewVolume(float newVolume) {
        this.newVolume = newVolume;
    }

    
    public float getNewPitch() {
        return this.newPitch;
    }

    
    public void setNewPitch(float newPitch) {
        this.newPitch = newPitch;
    }

    
    public static class AtEntity extends PlayLevelSoundEvent {
        private final net.minecraft.class_1297 entity;

        public AtEntity(net.minecraft.class_1297 entity, net.minecraft.class_6880<net.minecraft.class_3414> sound, net.minecraft.class_3419 source, float volume, float pitch) {
            super(entity.method_37908(), sound, source, volume, pitch);
            this.entity = entity;
        }

        
        public net.minecraft.class_1297 getEntity() {
            return this.entity;
        }
    }

    
    public static class AtPosition extends PlayLevelSoundEvent {
        private final net.minecraft.class_243 position;

        public AtPosition(net.minecraft.class_1937 level, net.minecraft.class_243 position, net.minecraft.class_6880<net.minecraft.class_3414> sound, net.minecraft.class_3419 source, float volume, float pitch) {
            super(level, sound, source, volume, pitch);
            this.position = position;
        }

        
        public net.minecraft.class_243 getPosition() {
            return this.position;
        }
    }
}
