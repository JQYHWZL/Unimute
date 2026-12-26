// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/player/PlayerContainerEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity.player;

public class PlayerContainerEvent extends PlayerEvent {
    private final net.minecraft.class_1703 container;

    public PlayerContainerEvent(net.minecraft.class_1657 player, net.minecraft.class_1703 container) {
        super(player);
        this.container = container;
    }

    public static class Open extends PlayerContainerEvent {
        public Open(net.minecraft.class_1657 player, net.minecraft.class_1703 container) {
            super(player, container);
        }
    }

    public static class Close extends PlayerContainerEvent {
        public Close(net.minecraft.class_1657 player, net.minecraft.class_1703 container) {
            super(player, container);
        }
    }

    public net.minecraft.class_1703 getContainer() {
        return container;
    }
}
