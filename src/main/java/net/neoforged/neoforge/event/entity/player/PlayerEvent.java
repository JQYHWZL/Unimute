// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/player/PlayerEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity.player;

import java.io.File;
import java.util.Optional;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
public abstract class PlayerEvent extends LivingEvent {
    private final net.minecraft.class_1657 player;

    public PlayerEvent(net.minecraft.class_1657 player) {
        super(player);
        this.player = player;
    }

    @Override
    public net.minecraft.class_1657 getEntity() {
        return player;
    }

    
    public static class HarvestCheck extends PlayerEvent {
        private final net.minecraft.class_2680 state;
        private final net.minecraft.class_1922 level;
        private final net.minecraft.class_2338 pos;
        private boolean success;

        public HarvestCheck(net.minecraft.class_1657 player, net.minecraft.class_2680 state, net.minecraft.class_1922 level, net.minecraft.class_2338 pos, boolean success) {
            super(player);
            this.state = state;
            this.level = level;
            this.pos = pos;
            this.success = success;
        }

        public net.minecraft.class_2680 getTargetBlock() {
            return this.state;
        }

        public net.minecraft.class_1922 getLevel() {
            return level;
        }

        public net.minecraft.class_2338 getPos() {
            return pos;
        }

        public boolean canHarvest() {
            return this.success;
        }

        public void setCanHarvest(boolean success) {
            this.success = success;
        }
    }

    
    public static class BreakSpeed extends PlayerEvent implements ICancellableEvent {
        private static final net.minecraft.class_2338 LEGACY_UNKNOWN = new net.minecraft.class_2338(0, -1, 0);
        private final net.minecraft.class_2680 state;
        private final float originalSpeed;
        private float newSpeed = 0.0f;
        private final Optional<net.minecraft.class_2338> pos; 

        public BreakSpeed(net.minecraft.class_1657 player, net.minecraft.class_2680 state, float original,  net.minecraft.class_2338 pos) {
            super(player);
            this.state = state;
            this.originalSpeed = original;
            this.setNewSpeed(original);
            this.pos = Optional.ofNullable(pos);
        }

        public net.minecraft.class_2680 getState() {
            return state;
        }

        public float getOriginalSpeed() {
            return originalSpeed;
        }

        public float getNewSpeed() {
            return newSpeed;
        }

        public void setNewSpeed(float newSpeed) {
            this.newSpeed = newSpeed;
        }

        public Optional<net.minecraft.class_2338> getPosition() {
            return this.pos;
        }
    }

    
    public static class NameFormat extends PlayerEvent {
        private final net.minecraft.class_2561 username;
        private net.minecraft.class_2561 displayname;

        public NameFormat(net.minecraft.class_1657 player, net.minecraft.class_2561 username) {
            super(player);
            this.username = username;
            this.setDisplayname(username);
        }

        public net.minecraft.class_2561 getUsername() {
            return username;
        }

        public net.minecraft.class_2561 getDisplayname() {
            return displayname;
        }

        public void setDisplayname(net.minecraft.class_2561 displayname) {
            this.displayname = displayname;
        }
    }

    
    public static class TabListNameFormat extends PlayerEvent {
        
        private net.minecraft.class_2561 displayName;

        public TabListNameFormat(net.minecraft.class_1657 player) {
            super(player);
        }

        
        public net.minecraft.class_2561 getDisplayName() {
            return displayName;
        }

        public void setDisplayName( net.minecraft.class_2561 displayName) {
            this.displayName = displayName;
        }
    }

    
    public static class Clone extends PlayerEvent {
        private final net.minecraft.class_1657 original;
        private final boolean wasDeath;

        public Clone(net.minecraft.class_1657 _new, net.minecraft.class_1657 oldPlayer, boolean wasDeath) {
            super(_new);
            this.original = oldPlayer;
            this.wasDeath = wasDeath;
        }

        
        public net.minecraft.class_1657 getOriginal() {
            return original;
        }

        
        public boolean isWasDeath() {
            return wasDeath;
        }
    }

    
    public static class StartTracking extends PlayerEvent {
        private final net.minecraft.class_1297 target;

        public StartTracking(net.minecraft.class_1657 player, net.minecraft.class_1297 target) {
            super(player);
            this.target = target;
        }

        
        public net.minecraft.class_1297 getTarget() {
            return target;
        }
    }

    
    public static class StopTracking extends PlayerEvent {
        private final net.minecraft.class_1297 target;

        public StopTracking(net.minecraft.class_1657 player, net.minecraft.class_1297 target) {
            super(player);
            this.target = target;
        }

        
        public net.minecraft.class_1297 getTarget() {
            return target;
        }
    }

    
    public static class LoadFromFile extends PlayerEvent {
        private final File playerDirectory;
        private final String playerUUID;

        public LoadFromFile(net.minecraft.class_1657 player, File originDirectory, String playerUUID) {
            super(player);
            this.playerDirectory = originDirectory;
            this.playerUUID = playerUUID;
        }

        
        public File getPlayerFile(String suffix) {
            if ("dat".equals(suffix)) throw new IllegalArgumentException("The suffix 'dat' is reserved");
            return new File(this.getPlayerDirectory(), this.getPlayerUUID() + "." + suffix);
        }

        
        public File getPlayerDirectory() {
            return playerDirectory;
        }

        
        public String getPlayerUUID() {
            return playerUUID;
        }
    }

    
    public static class SaveToFile extends PlayerEvent {
        private final File playerDirectory;
        private final String playerUUID;

        public SaveToFile(net.minecraft.class_1657 player, File originDirectory, String playerUUID) {
            super(player);
            this.playerDirectory = originDirectory;
            this.playerUUID = playerUUID;
        }

        
        public File getPlayerFile(String suffix) {
            if ("dat".equals(suffix)) throw new IllegalArgumentException("The suffix 'dat' is reserved");
            return new File(this.getPlayerDirectory(), this.getPlayerUUID() + "." + suffix);
        }

        
        public File getPlayerDirectory() {
            return playerDirectory;
        }

        
        public String getPlayerUUID() {
            return playerUUID;
        }
    }

    public static class ItemCraftedEvent extends PlayerEvent {
        private final net.minecraft.class_1799 crafting;
        private final net.minecraft.class_1263 craftMatrix;

        public ItemCraftedEvent(net.minecraft.class_1657 player, net.minecraft.class_1799 crafting, net.minecraft.class_1263 craftMatrix) {
            super(player);
            this.crafting = crafting;
            this.craftMatrix = craftMatrix;
        }

        public net.minecraft.class_1799 getCrafting() {
            return this.crafting;
        }

        public net.minecraft.class_1263 getInventory() {
            return this.craftMatrix;
        }
    }

    public static class ItemSmeltedEvent extends PlayerEvent {
        private final net.minecraft.class_1799 smelting;

        public ItemSmeltedEvent(net.minecraft.class_1657 player, net.minecraft.class_1799 crafting) {
            super(player);
            this.smelting = crafting;
        }

        public net.minecraft.class_1799 getSmelting() {
            return this.smelting;
        }
    }

    public static class PlayerLoggedInEvent extends PlayerEvent {
        public PlayerLoggedInEvent(net.minecraft.class_1657 player) {
            super(player);
        }
    }

    public static class PlayerLoggedOutEvent extends PlayerEvent {
        public PlayerLoggedOutEvent(net.minecraft.class_1657 player) {
            super(player);
        }
    }

    public static class PlayerRespawnEvent extends PlayerEvent {
        private final boolean endConquered;

        public PlayerRespawnEvent(net.minecraft.class_1657 player, boolean endConquered) {
            super(player);
            this.endConquered = endConquered;
        }

        
        public boolean isEndConquered() {
            return this.endConquered;
        }
    }

    public static class PlayerChangedDimensionEvent extends PlayerEvent {
        private final net.minecraft.class_5321<net.minecraft.class_1937> fromDim;
        private final net.minecraft.class_5321<net.minecraft.class_1937> toDim;

        public PlayerChangedDimensionEvent(net.minecraft.class_1657 player, net.minecraft.class_5321<net.minecraft.class_1937> fromDim, net.minecraft.class_5321<net.minecraft.class_1937> toDim) {
            super(player);
            this.fromDim = fromDim;
            this.toDim = toDim;
        }

        public net.minecraft.class_5321<net.minecraft.class_1937> getFrom() {
            return this.fromDim;
        }

        public net.minecraft.class_5321<net.minecraft.class_1937> getTo() {
            return this.toDim;
        }
    }

    
    public static class PlayerChangeGameModeEvent extends PlayerEvent implements ICancellableEvent {
        private final net.minecraft.class_1934 currentGameMode;
        private net.minecraft.class_1934 newGameMode;

        public PlayerChangeGameModeEvent(net.minecraft.class_1657 player, net.minecraft.class_1934 currentGameMode, net.minecraft.class_1934 newGameMode) {
            super(player);
            this.currentGameMode = currentGameMode;
            this.newGameMode = newGameMode;
        }

        public net.minecraft.class_1934 getCurrentGameMode() {
            return currentGameMode;
        }

        public net.minecraft.class_1934 getNewGameMode() {
            return newGameMode;
        }

        
        public void setNewGameMode(net.minecraft.class_1934 newGameMode) {
            this.newGameMode = newGameMode;
        }
    }
}
