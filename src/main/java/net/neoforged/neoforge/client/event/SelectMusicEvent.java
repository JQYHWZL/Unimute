// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/client/event/SelectMusicEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.client.event;

import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.LogicalSide;
import net.neoforged.neoforge.common.NeoForge;
public class SelectMusicEvent extends Event implements ICancellableEvent {
    private  net.minecraft.class_5195 music;
    private final net.minecraft.class_5195 originalMusic;
    private final  net.minecraft.class_1113 playingMusic;

    public SelectMusicEvent(net.minecraft.class_5195 music,  net.minecraft.class_1113 playingMusic) {
        this.music = music;
        this.originalMusic = music;
        this.playingMusic = playingMusic;
    }

    
    public net.minecraft.class_5195 getOriginalMusic() {
        return originalMusic;
    }

    
    
    public net.minecraft.class_1113 getPlayingMusic() {
        return playingMusic;
    }

    
    
    public net.minecraft.class_5195 getMusic() {
        return music;
    }

    
    public void setMusic( net.minecraft.class_5195 newMusic) {
        this.music = newMusic;
    }

    
    public void overrideMusic( net.minecraft.class_5195 newMusic) {
        this.music = newMusic;
        this.setCanceled(true);
    }
}
