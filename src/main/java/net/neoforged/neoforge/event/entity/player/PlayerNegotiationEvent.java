// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/player/PlayerNegotiationEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity.player;

import com.mojang.authlib.GameProfile;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Future;
import net.neoforged.bus.api.Event;
import net.neoforged.neoforge.common.NeoForge;
public class PlayerNegotiationEvent extends Event {
    private final net.minecraft.class_2535 connection;
    private final GameProfile profile;
    private final List<Future<Void>> futures;

    public PlayerNegotiationEvent(net.minecraft.class_2535 connection, GameProfile profile, List<Future<Void>> futures) {
        this.connection = connection;
        this.profile = profile;
        this.futures = futures;
    }

    
    public void enqueueWork(Runnable runnable) {
        enqueueWork(CompletableFuture.runAsync(runnable));
    }

    
    public void enqueueWork(Future<Void> future) {
        futures.add(future);
    }

    public net.minecraft.class_2535 getConnection() {
        return connection;
    }

    public GameProfile getProfile() {
        return profile;
    }
}
