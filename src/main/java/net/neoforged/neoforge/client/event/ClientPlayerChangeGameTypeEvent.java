// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/client/event/ClientPlayerChangeGameTypeEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.client.event;

import net.neoforged.bus.api.Event;
import net.neoforged.fml.LogicalSide;
import net.neoforged.neoforge.common.NeoForge;
public class ClientPlayerChangeGameTypeEvent extends Event {
    private final net.minecraft.class_640 info;
    private final net.minecraft.class_1934 currentGameType;
    private final net.minecraft.class_1934 newGameType;

    
    public ClientPlayerChangeGameTypeEvent(net.minecraft.class_640 info, net.minecraft.class_1934 currentGameType, net.minecraft.class_1934 newGameType) {
        this.info = info;
        this.currentGameType = currentGameType;
        this.newGameType = newGameType;
    }

    
    public net.minecraft.class_640 getInfo() {
        return info;
    }

    
    public net.minecraft.class_1934 getCurrentGameType() {
        return currentGameType;
    }

    
    public net.minecraft.class_1934 getNewGameType() {
        return newGameType;
    }
}
