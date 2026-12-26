// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/client/event/ClientPlayerNetworkEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.client.event;

import net.neoforged.bus.api.Event;
import net.neoforged.fml.LogicalSide;
import net.neoforged.neoforge.common.NeoForge;
public abstract class ClientPlayerNetworkEvent extends Event {
    private final net.minecraft.class_636 multiPlayerGameMode;
    private final net.minecraft.class_746 player;
    private final net.minecraft.class_2535 connection;

    
    protected ClientPlayerNetworkEvent(final net.minecraft.class_636 multiPlayerGameMode, final net.minecraft.class_746 player, final net.minecraft.class_2535 connection) {
        this.multiPlayerGameMode = multiPlayerGameMode;
        this.player = player;
        this.connection = connection;
    }

    
    public net.minecraft.class_636 getMultiPlayerGameMode() {
        return multiPlayerGameMode;
    }

    
    public net.minecraft.class_746 getPlayer() {
        return player;
    }

    
    public net.minecraft.class_2535 getConnection() {
        return connection;
    }

    
    public static class LoggingIn extends ClientPlayerNetworkEvent {
        
        public LoggingIn(final net.minecraft.class_636 controller, final net.minecraft.class_746 player, final net.minecraft.class_2535 networkManager) {
            super(controller, player, networkManager);
        }
    }

    
    @SuppressWarnings("NullableProblems")

    public static class LoggingOut extends ClientPlayerNetworkEvent {
        
        public LoggingOut( final net.minecraft.class_636 controller,  final net.minecraft.class_746 player,  final net.minecraft.class_2535 networkManager) {

            super(controller, player, networkManager);
        }

        
        
        @Override
        public net.minecraft.class_636 getMultiPlayerGameMode() {
            return super.getMultiPlayerGameMode();
        }

        
        
        @Override
        public net.minecraft.class_746 getPlayer() {
            return super.getPlayer();
        }

        
        
        @Override
        public net.minecraft.class_2535 getConnection() {
            return super.getConnection();
        }
    }

    
    public static class Clone extends ClientPlayerNetworkEvent {
        private final net.minecraft.class_746 oldPlayer;

        
        public Clone(final net.minecraft.class_636 pc, final net.minecraft.class_746 oldPlayer, final net.minecraft.class_746 newPlayer, final net.minecraft.class_2535 networkManager) {
            super(pc, newPlayer, networkManager);
            this.oldPlayer = oldPlayer;
        }

        
        public net.minecraft.class_746 getOldPlayer() {
            return oldPlayer;
        }

        
        public net.minecraft.class_746 getNewPlayer() {
            return super.getPlayer();
        }

        
        @Override
        public net.minecraft.class_746 getPlayer() {
            return super.getPlayer();
        }
    }
}
